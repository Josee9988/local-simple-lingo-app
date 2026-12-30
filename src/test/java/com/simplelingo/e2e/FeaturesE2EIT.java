package com.simplelingo.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.microsoft.playwright.Download;
import com.microsoft.playwright.options.RequestOptions;
import java.nio.file.Files;
import java.util.Map;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** Goals, labels, fill-in-the-blanks, backups, appearance, the tour and the statistics periods, through a real browser. */
class FeaturesE2EIT extends BrowserTest {

    // --- the guided tour -----------------------------------------------------------------------------------

    @Test
    void theTourVisitsFourPlacesThenStaysAwayUntilAskedForAgain() {
        tourSeen = false;
        openContext(1100, 800);
        page.navigate(url("/"));
        assertThat(page.locator("#tour")).isVisible();
        assertThat(page.locator("#tour h2")).hasText("Hoy");
        assertThat(page.locator(".nav-links a[href=\"/\"]")).hasClass(Pattern.compile(".*tour-spot.*"));
        for (int step = 0; step < 3; step++) {
            page.locator("#tour-next").click();
        }
        assertThat(page.locator("#tour h2")).hasText("Estadísticas");
        assertThat(page.locator(".nav-links a[href=\"/stats\"]")).hasClass(Pattern.compile(".*tour-spot.*"));
        page.locator("#tour-next").click();
        assertThat(page.locator("#tour")).hasCount(0);
        page.reload();
        assertThat(page.locator("#start, #empty-title").first()).isVisible();
        assertThat(page.locator("#tour")).hasCount(0);

        page.navigate(url("/settings"));
        page.locator("#restart-tour").click();
        assertThat(page.locator("#tour")).isVisible();
        page.locator("#tour-skip").click();
        assertThat(page.locator("#tour")).hasCount(0);
    }

    // --- goal, estimate and the memory objective ------------------------------------------------------------

    @Test
    void homeShowsTodaysGoalAndSettingsChangesIt() throws InterruptedException {
        long id = create("ciao", "hola");
        create("grazie", "gracias");
        review(id, "REMEMBERED");
        page.navigate(url("/"));
        assertThat(page.locator("#goal")).containsText("1 / 10");
        assertThat(page.locator("#estimate")).containsText("min");

        page.navigate(url("/settings"));
        page.locator("#daily-goal").selectOption("5");
        page.locator("#retention").selectOption("0.95");
        eventually(() -> jdbc.queryForObject("SELECT daily_goal FROM profile", Integer.class) == 5
                && jdbc.queryForObject("SELECT desired_retention FROM profile", Double.class) == 0.95, "the goal and the objective are saved");
        page.navigate(url("/"));
        assertThat(page.locator("#goal")).containsText("1 / 5");
        for (int i = 0; i < 4; i++) {
            review(id, "REMEMBERED");
        }
        page.reload();
        assertThat(page.locator("#goal")).hasClass(Pattern.compile(".*reached.*"));
        assertThat(page.locator("#goal")).containsText("¡Objetivo cumplido!");
    }

    // --- labels ---------------------------------------------------------------------------------------------

    @Test
    void entriesCanBeLabelledFilteredAndStudiedByLabel() {
        create("il biglietto", "el billete");
        create("la riunione", "la reunión");
        page.navigate(url("/entries"));
        page.locator(".entry:has(input[value=\"il biglietto\"]) .entry-menu-btn").click();
        page.locator("#entry-menu button:has-text(\"Etiquetas\")").click();
        page.locator("#tags-input").fill("Viaje, verano");
        page.locator("#tags-input").press("Enter");
        assertThat(page.locator(".entry:has(input[value=\"il biglietto\"]) .chip.tag")).hasCount(2);

        assertThat(page.locator("#tags button")).hasCount(2);
        page.locator("#tags button:has-text(\"viaje\")").click();
        assertThat(page.locator(".entry")).hasCount(1);
        assertThat(page.locator(".entry input[value=\"il biglietto\"]")).isVisible();

        page.locator("#study-tag").click();
        waitForCard();
        assertThat(page.locator("#prompt")).hasText("il biglietto");
        page.keyboard().press("Space");
        page.keyboard().press("ArrowRight");
        assertThat(page.locator("#screen-done")).isVisible();
    }

    // --- fill-in-the-blank ----------------------------------------------------------------------------------

    @Test
    void aFillInTheBlankShowsAHoleAndAcceptsTheTypedWord() {
        create("Il gatto {{mangia}} il pesce", "El gato come el pescado");
        page.navigate(url("/session"));
        waitForCard();
        assertThat(page.locator("#prompt")).hasText("Il gatto […] il pesce");
        page.locator("#typed").fill("mangia");
        page.locator("#typed").press("Enter");
        assertThat(page.locator("#feedback, #screen-done").first()).isVisible();
    }

    // --- reading aloud ---------------------------------------------------------------------------------------

    @Test
    void thePronunciationButtonAppearsOnlyWhenThereIsAVoiceForTheLanguage() {
        create("ciao", "hola");
        page.addInitScript("""
                Object.defineProperty(window, 'speechSynthesis', {configurable: true, value: {getVoices: () => [{lang: 'it-IT'}], addEventListener() {}, removeEventListener() {}, cancel() {}, speak(u) { window.__spoken = u.text + '|' + u.lang; }}});
                window.SpeechSynthesisUtterance = function (text) { this.text = text; };
                """);
        page.navigate(url("/session"));
        waitForCard();
        assertThat(page.locator("#speak")).isVisible();
        page.locator("#speak").click();
        assertThat(page.locator("#prompt")).hasText("ciao");
        org.assertj.core.api.Assertions.assertThat((String) page.evaluate("window.__spoken")).isEqualTo("ciao|it-IT");
    }

    // --- appearance -----------------------------------------------------------------------------------------

    @Test
    void theAccentColourAndTheReadableFontAreRememberedOnThisDevice() {
        page.navigate(url("/settings"));
        page.locator("[data-accent-choice=\"violet\"]").click();
        page.locator("#font-toggle").check();
        assertThat(page.locator("html")).hasAttribute("data-accent", "violet");
        assertThat(page.locator("html")).hasAttribute("data-font", "readable");
        page.reload();
        assertThat(page.locator("html")).hasAttribute("data-accent", "violet");
        page.locator("[data-accent-choice=\"blue\"]").click();
        page.locator("#font-toggle").uncheck();
        assertThat(page.locator("html")).not().hasAttribute("data-accent", Pattern.compile(".+"));
        assertThat(page.locator("html")).not().hasAttribute("data-font", Pattern.compile(".+"));
    }

    // --- backups --------------------------------------------------------------------------------------------

    @Test
    void aBackupIsMadeListedDownloadedAndBroughtBack() throws Exception {
        try (var old = Files.list(java.nio.file.Path.of(System.getProperty("simplelingo.backup.dir", "target/test-backups")))) {
            for (var file : old.toList()) {
                Files.delete(file);
            }
        } catch (java.nio.file.NoSuchFileException none) {
            // nothing was ever saved
        }
        create("ciao", "hola");
        page.navigate(url("/settings"));
        assertThat(page.locator("#backup-none")).isVisible();
        page.locator("#backup-now").click();
        assertThat(page.locator("#backup-list li")).hasCount(1);

        Download download = page.waitForDownload(() -> page.locator("#backup-list a[download]").click());
        assertThat(Files.size(download.path())).isGreaterThan(100);

        create("grazie", "gracias");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM entry", Integer.class)).isEqualTo(2);
        page.locator("#backup-list button:has-text(\"Recuperar\")").click();
        page.locator("dialog[open] button:has-text(\"Recuperar\")").click();
        eventually(() -> jdbc.queryForObject("SELECT count(*) FROM entry", Integer.class) == 1, "the copy is back");
    }

    // --- the statistics -------------------------------------------------------------------------------------

    @Test
    void theStatisticsCompareThePeriodAndDrawTheStudyTime() {
        long id = create("ciao", "hola");
        page.request().post(url("/api/reviews"), RequestOptions.create().setHeader("Content-Type", "application/json")
                .setData(Map.of("entryId", id, "result", "REMEMBERED", "durationMs", 30_000)));
        page.navigate(url("/stats"));
        assertThat(page.locator("#range button[aria-pressed=\"true\"]")).hasText("30 días");
        assertThat(page.locator("#compare-reviews strong")).hasText("1");
        assertThat(page.locator("#time-sub")).containsText("min");
        assertThat(page.locator("#time .hit")).hasCount(30);

        page.locator("#range button:has-text(\"90 días\")").click();
        assertThat(page.locator("#daily .hit")).hasCount(90);
        assertThat(page.locator("#daily-sub")).containsText("90 días");
        page.locator("#range button:has-text(\"1 año\")").click();
        assertThat(page.locator("#daily .hit")).hasCount(53);
        page.reload();
        assertThat(page.locator("#range button[aria-pressed=\"true\"]")).hasText("1 año");

        page.locator("#range button:has-text(\"30 días\")").click();
        Download picture = page.waitForDownload(() -> page.locator("#daily-title").locator("xpath=ancestor::section//button[@aria-label=\"Descargar como imagen\"]").click());
        assertThat(picture.suggestedFilename()).endsWith(".png");
    }

    @Test
    void theProfileCardCanBeSharedAsAPictureAndTheCollectionRemembersEarnedProfiles() {
        create("ciao", "hola");
        page.navigate(url("/stats"));
        assertThat(page.locator("#persona-title")).hasText("El recién llegado");
        Download picture = page.waitForDownload(() -> page.locator("#persona-share").click());
        assertThat(picture.suggestedFilename()).isEqualTo("simplelingo-profile.png");

        page.locator("#persona summary").click();
        assertThat(page.locator("#persona-earned")).containsText("1 de 91");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM earned_persona WHERE id = 'newcomer'", Integer.class)).isEqualTo(1);
        // later: another profile is the main one, and the first stays earned, with its date
        jdbc.update("INSERT INTO earned_persona (id, earned_on) VALUES ('owl', current_date - 3)");
        page.reload();
        page.locator("#persona summary").click();
        assertThat(page.locator("#persona-list li.is-earned")).hasCount(1);
        assertThat(page.locator("#persona-list li.is-earned .since")).containsText("Desde el");
    }

    // --- about, and ways to help --------------------------------------------------------------------------------

    @Test
    void settingsSayWhatThisInstallationIsAndHowToSupportIt() {
        page.navigate(url("/settings"));
        assertThat(page.locator("#about [data-about=\"version\"] dd")).not().isEmpty();
        assertThat(page.locator("#about [data-about=\"database\"] dd")).containsText("PostgreSQL");
        assertThat(page.locator("#about [data-about=\"buildId\"] dd")).hasText(Pattern.compile("[0-9a-f]{7,8}"));
        assertThat(page.locator("#about [data-about=\"buildDate\"] dd")).containsText("2026");
        assertThat(page.locator("#about-support")).hasAttribute("href", "https://github.com/sponsors/Josee9988");
    }

    @Test
    void theLandingExplainsTheInstallWithoutCommandsAndInvitesToHelp() {
        page.navigate(url("/landing"));
        assertThat(page.locator("#easy-install h3")).containsText("experimental");
        assertThat(page.locator("#easy-install [data-installer]")).hasCount(4);
        assertThat(page.locator("#support-sponsors")).hasAttribute("href", "https://github.com/sponsors/Josee9988");
        assertThat(page.locator("#support-paypal")).hasAttribute("href", "https://www.paypal.me/josee9988");
        assertThat(page.locator("#safe .lp-trust")).hasCount(4);
    }
}
