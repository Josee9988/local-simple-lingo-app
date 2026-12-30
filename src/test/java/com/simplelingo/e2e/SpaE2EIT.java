package com.simplelingo.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.microsoft.playwright.options.AriaRole;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** SimpleLingo is a single-page app: moving around, going back, changing language or focus never reloads the page. */
class SpaE2EIT extends BrowserTest {

    /** Marks the loaded page; if anything reloads it, the mark is gone. */
    private void markPage() {
        page.evaluate("window.__loadedOnce = 'yes'");
    }

    private boolean samePage() {
        return "yes".equals(page.evaluate("window.__loadedOnce"));
    }

    private void goTo(String name) {
        page.locator(".nav-links").getByRole(AriaRole.LINK, new com.microsoft.playwright.Locator.GetByRoleOptions().setName(Pattern.compile("^" + name))).click();
    }

    @Test
    void movingAroundNeverReloadsThePage() {
        create("ciao", "hola");
        page.navigate(url("/"));
        page.locator("#start").waitFor();
        markPage();

        goTo("Entradas");
        assertThat(page).hasURL(Pattern.compile(".*/entries"));
        assertThat(page.locator(".entry")).hasCount(1);
        goTo("Estadísticas");
        assertThat(page).hasURL(Pattern.compile(".*/stats"));
        assertThat(page.locator("#tiles .stat")).hasCount(4);
        goTo("Importar");
        assertThat(page).hasURL(Pattern.compile(".*/import"));
        assertThat(page.locator("#drop")).isVisible();
        page.getByRole(AriaRole.LINK, new com.microsoft.playwright.Page.GetByRoleOptions().setName("Ajustes")).click();
        assertThat(page).hasURL(Pattern.compile(".*/settings"));
        assertThat(page.locator("#base")).isVisible();
        goTo("Repasar");
        assertThat(page).hasURL(Pattern.compile(".*/session"));
        assertThat(page.locator("#prompt")).hasText("ciao");
        goTo("Hoy");
        assertThat(page.locator("#start")).isVisible();

        assertThat(samePage()).as("the page was never reloaded").isTrue();
    }

    @Test
    void theBackAndForwardButtonsWorkInsideTheApp() {
        create("ciao", "hola");
        page.navigate(url("/"));
        page.locator("#start").waitFor();
        markPage();
        goTo("Entradas");
        goTo("Estadísticas");

        page.goBack();
        assertThat(page).hasURL(Pattern.compile(".*/entries"));
        assertThat(page.locator(".entry")).hasCount(1);
        page.goBack();
        assertThat(page.locator("#start")).isVisible();
        page.goForward();
        assertThat(page).hasURL(Pattern.compile(".*/entries"));
        assertThat(samePage()).isTrue();
    }

    @Test
    void anAddressYouReloadOrBookmarkOpensTheSamePage() {
        create("ciao", "hola");
        create("grazie", "gracias");
        page.navigate(url("/entries?q=grazie"));
        assertThat(page.locator("#search")).hasValue("grazie");
        assertThat(page.locator(".entry")).hasCount(1);
        page.reload();
        assertThat(page.locator("#search")).hasValue("grazie");
        assertThat(page.locator(".entry")).hasCount(1);
        page.navigate(url("/stats"));
        assertThat(page.locator("h1")).hasText("Estadísticas");
        assertThat(page.title()).isEqualTo("Estadísticas · SimpleLingo");
    }

    @Test
    void theTitleFollowsThePageYouAreOn() {
        page.navigate(url("/"));
        page.locator("#quick-add").waitFor();
        assertThat(page.title()).startsWith("Hoy");
        goTo("Entradas");
        assertThat(page.locator("h1")).hasText("Entradas");
        assertThat(page.title()).isEqualTo("Entradas · SimpleLingo");
    }

    @Test
    void anAddressThatDoesNotExistIsReportedAsNotFound() {
        // only the app's own addresses serve the page: a mistyped one is a 404, not a blank app
        assertThat(page.navigate(url("/nowhere")).status()).isEqualTo(404);
    }

    @Test
    void changingYourLanguageSwitchesTheWholeInterfaceOnTheSpot() {
        page.navigate(url("/settings"));
        page.locator("#base").waitFor();
        markPage();
        page.locator("#base").selectOption("en");
        assertThat(page.locator("h1")).hasText("Settings");
        assertThat(page.locator(".nav-links")).containsText("Today");
        assertThat(page.locator("html")).hasAttribute("lang", "en");
        assertThat(samePage()).isTrue();
        page.locator("#base").selectOption("es");
        assertThat(page.locator("h1")).hasText("Ajustes");
    }

    @Test
    void focusingALanguageNarrowsTheAppAndRepaintsTheFlagWithoutReloading() {
        jdbc.update("INSERT INTO study_language (code, level, position, created_at) VALUES ('fr', NULL, 2, now())");
        create("ciao", "hola");
        page.request().post(url("/api/entries"), com.microsoft.playwright.options.RequestOptions.create()
                .setHeader("Content-Type", "application/json").setData(java.util.Map.of("front", "bonjour", "back", "hola", "language", "fr")));
        page.navigate(url("/"));
        page.locator("#start").waitFor();
        markPage();
        assertThat(page.locator(".stats-grid .stat").first().locator("strong")).hasText("2");

        page.locator("[data-scope]").selectOption("fr");
        assertThat(page.locator(".stats-grid .stat").first().locator("strong")).hasText("1");
        waitUntil("getComputedStyle(document.querySelector('.flag-bar')).backgroundImage.includes('rgb(0, 85, 164)')");
        assertThat(samePage()).isTrue();

        goTo("Entradas");
        assertThat(page.locator(".entry")).hasCount(1);
        assertThat(page.locator(".entry input").first()).hasValue("bonjour");
    }

    @Test
    void afterTheWelcomeYouLandOnYourFirstNotesWithoutAReload() {
        jdbc.update("UPDATE profile SET onboarded = FALSE");
        jdbc.update("DELETE FROM study_language");
        page.navigate(url("/welcome"));
        page.locator("#finish").waitFor();
        markPage();
        page.locator("#study .lang-select-row").selectOption("fr");
        page.locator("#finish").click();
        assertThat(page).hasURL(Pattern.compile(".*/entries"));
        assertThat(page.locator("#add-front")).hasAttribute("placeholder", Pattern.compile("Francés.*"));
        assertThat(samePage()).isTrue();
    }

    @Test
    void erasingEverythingTakesYouBackToTheWelcomeWithoutReloading() {
        create("ciao", "hola");
        page.navigate(url("/settings"));
        page.locator("#reset").waitFor();
        markPage();
        page.locator("#reset").click();
        page.locator("#erase-word").fill("borrar");
        page.locator("dialog[open] button.btn-danger").click();
        assertThat(page.locator("h1")).hasText("Aprende idiomas con tus propias palabras");
        assertThat(samePage()).isTrue();
    }

    @Test
    void settingsHasAButtonToSeeTheLandingAndTheLandingLeadsBackToLearning() {
        create("ciao", "hola");
        page.navigate(url("/settings"));
        page.locator("#see-landing").click();
        assertThat(page).hasURL(Pattern.compile(".*/landing"));
        assertThat(page.locator("h1")).hasText("Aprende idiomas con tus propias palabras");
        assertThat(page.locator(".nav-links")).isVisible(); // someone who is learning keeps the menu
        assertThat(page.locator("#landing-start")).containsText("Seguir aprendiendo");
        page.locator("#landing-start").click();
        assertThat(page).hasURL(Pattern.compile(".*/$"));
        assertThat(page.locator("#start")).isVisible(); // Today
    }

    @Test
    void theLandingLetsYouTryACardWithoutSavingAnything() {
        jdbc.update("UPDATE profile SET onboarded = FALSE");
        jdbc.update("DELETE FROM study_language");
        page.navigate(url("/"));
        assertThat(page.locator("#try-card")).containsText("the cat"); // English, the most common language to learn
        page.locator("#try-card").click();
        assertThat(page.locator("#try-card")).containsText("el gato"); // the answer is in the learner's language
        page.locator("[data-result='remembered']").click();
        assertThat(page.locator(".lp-next")).containsText("Volvería en");
        assertThat(page.locator("#try-card")).containsText("How are you?");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM review_log", Integer.class)).isZero();
        assertThat(page.locator(".lp-pets svg.pet")).hasCount(7);
        assertThat(page.locator(".lp-feature")).hasCount(8);
    }

    @Test
    void anEnglishSpeakerIsShownSpanishOnTheLandingInstead() {
        jdbc.update("UPDATE profile SET onboarded = FALSE, base_language = 'en'");
        jdbc.update("DELETE FROM study_language");
        page.navigate(url("/"));
        assertThat(page.locator("h1")).hasText("Learn languages with your own words");
        assertThat(page.locator("#try-card")).containsText("el gato");
        page.locator("#try-card").click();
        assertThat(page.locator("#try-card")).containsText("the cat");
        assertThat(page.locator(".lp-shot img").first()).hasAttribute("src", Pattern.compile(".*landing-es-fruit.webp"));
        waitUntil("[...document.querySelectorAll('.lp-shot img')].every(i => i.complete && i.naturalWidth > 0 || i.loading === 'lazy')");
    }

    @Test
    void theLandingExplainsHowToInstallWithCommandsThatCanBeCopied() {
        jdbc.update("UPDATE profile SET onboarded = FALSE");
        jdbc.update("DELETE FROM study_language");
        page.navigate(url("/"));
        assertThat(page.locator("#install .lp-install-steps > li")).hasCount(3);
        assertThat(page.locator("#cmd-download")).containsText("git clone https://github.com/josee9988/local-simple-lingo-app.git");
        assertThat(page.locator("#cmd-start")).containsText("make autostart-install");
        page.locator("[data-copy='cmd-download']").click();
        assertThat(page.locator("[data-copy='cmd-download']")).containsText("¡Copiado!");
    }
}
