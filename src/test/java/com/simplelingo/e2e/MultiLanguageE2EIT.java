package com.simplelingo.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.microsoft.playwright.options.AriaRole;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** SimpleLingo is not about one language: who you are, what you study and the language of the app are all yours to choose. */
class MultiLanguageE2EIT extends BrowserTest {

    private void studyAlso(String code, String level) {
        jdbc.update("INSERT INTO study_language (code, level, position, created_at) VALUES (?, ?, 2, now())", code, level);
    }

    // --- first run ---------------------------------------------------------------------------------------------------------

    @Test
    void aFirstTimeVisitorIsWelcomedAndPicksTheirLanguagesBeforeAnythingElse() throws InterruptedException {
        jdbc.update("UPDATE profile SET onboarded = FALSE");
        jdbc.update("DELETE FROM study_language");

        page.navigate(url("/"));
        assertThat(page.locator("h1")).hasText("Aprende idiomas con tus propias palabras"); // the landing, not a form
        assertThat(page.locator(".nav-links")).hasCount(0);
        page.locator("#landing-start").click();
        assertThat(page).hasURL(Pattern.compile(".*/welcome"));
        assertThat(page.locator("h1")).hasText("Antes de empezar");
        assertThat(page.locator("#base")).hasValue("es"); // guessed from the browser's language
        assertThat(page.locator("#study .lang-row")).hasCount(1);

        page.locator("#study .level-select").selectOption("B1");
        page.locator("#study .lang-select-row").selectOption("fr");
        page.getByRole(AriaRole.BUTTON, new com.microsoft.playwright.Page.GetByRoleOptions().setName(Pattern.compile("^Empezar"))).click();

        // Nothing studied yet: straight to the place where notes are written
        assertThat(page).hasURL(Pattern.compile(".*/entries"));
        eventually(() -> jdbc.queryForObject("SELECT onboarded FROM profile", Boolean.class), "profile saved");
        assertThat(jdbc.queryForObject("SELECT code || ':' || level FROM study_language", String.class)).isEqualTo("fr:B1");
        assertThat(page.locator("#add-front")).hasAttribute("placeholder", Pattern.compile("Francés.*"));
    }

    @Test
    void theWelcomeAsksForAtLeastOneLanguage() {
        jdbc.update("UPDATE profile SET onboarded = FALSE");
        page.navigate(url("/welcome"));
        page.locator("#study button[aria-label^='Quitar']").click();
        page.locator("#finish").click();
        assertThat(page.locator("#welcome-error")).containsText("al menos un idioma");
        assertThat(page).hasURL(Pattern.compile(".*/welcome"));
    }

    @Test
    void anEmptyHomeInvitesYouToWriteYourOwnNotesNotToDownloadSomeone_Elses() {
        page.navigate(url("/"));
        assertThat(page.locator("h1")).hasText("Empieza con tus propios apuntes");
        assertThat(page.getByRole(AriaRole.LINK, new com.microsoft.playwright.Page.GetByRoleOptions().setName(Pattern.compile("Escribir mis primeras entradas")))).isVisible();
        assertThat(page.getByRole(AriaRole.LINK, new com.microsoft.playwright.Page.GetByRoleOptions().setName(Pattern.compile("Subir una foto")))).isVisible();
        assertThat(page.locator("#ring")).hasCount(0); // no empty progress ring over nothing
    }

    // --- the language of the app --------------------------------------------------------------------------------------------

    @Test
    void changingMyLanguageTranslatesTheWholeInterface() {
        page.navigate(url("/settings"));
        assertThat(page.locator("h1")).hasText("Ajustes");
        page.locator("#base").selectOption("en");
        assertThat(page.locator("html")).hasAttribute("lang", "en");
        assertThat(page.locator("h1")).hasText("Settings");
        assertThat(page.locator(".nav-links")).containsText("Today");
        assertThat(page.locator(".nav-links")).containsText("Entries");

        page.navigate(url("/entries"));
        assertThat(page.locator("h1")).hasText("Entries");
        assertThat(page.locator("#search")).hasAttribute("placeholder", "Search in both languages…");
        assertThat(page.locator("#add-back")).hasAttribute("placeholder", "English");
    }

    @Test
    void aLanguageWithoutATranslationStillWorksInEnglishButTranslatesIntoYours() {
        page.navigate(url("/settings"));
        page.locator("#base").waitFor();
        page.locator("#base").selectOption("ja");
        assertThat(page.locator("#no-bundle")).isVisible();
        assertThat(page.locator("html")).hasAttribute("lang", "en"); // the app switches to English
        page.navigate(url("/entries"));
        assertThat(page.locator("#add-back")).hasAttribute("placeholder", "Japanese");
    }

    @Test
    void sessionsNameTheLanguagesInTheDirectionLabel() {
        create("ciao", "hola");
        page.navigate(url("/session"));
        waitForCard();
        assertThat(page.locator("#direction")).hasText("Italiano → Español");
    }

    // --- several languages at once ----------------------------------------------------------------------------------------------

    @Test
    void withSeveralLanguagesYouChooseWhichOneInFocusAndEverythingFollows() {
        studyAlso("fr", "B2");
        create("ciao", "hola");
        page.request().post(url("/api/entries"), com.microsoft.playwright.options.RequestOptions.create()
                .setHeader("Content-Type", "application/json").setData(java.util.Map.of("front", "bonjour", "back", "hola", "language", "fr")));

        page.navigate(url("/entries"));
        assertThat(page.locator("[data-scope]")).isVisible();
        assertThat(page.locator(".entry")).hasCount(2);

        page.locator("[data-scope]").selectOption("fr");
        assertThat(page.locator(".entry")).hasCount(1);
        assertThat(page.locator(".entry .col-a input")).hasValue("bonjour");
        assertThat(page.locator("#add-front")).hasAttribute("placeholder", Pattern.compile("Francés.*"));

        page.navigate(url("/session"));
        waitForCard();
        assertThat(page.locator("#prompt")).hasText("bonjour");
        assertThat(page.locator("#direction")).hasText("Francés → Español");

        page.locator("[data-scope]").selectOption("");
        assertThat(page.locator(".nav-links")).isVisible();
        page.navigate(url("/entries"));
        assertThat(page.locator(".entry")).hasCount(2);
    }

    @Test
    void theAddFormAsksForTheLanguageWhenSeveralAreStudiedAndNoneIsInFocus() {
        studyAlso("de", null);
        page.navigate(url("/entries"));
        assertThat(page.locator("#add select[name=language]")).isVisible();
        page.locator("#add select[name=language]").selectOption("de");
        assertThat(page.locator("#add-front")).hasAttribute("placeholder", Pattern.compile("Alemán.*"));
        page.locator("#add-front").fill("Haus");
        page.locator("#add-front").press("Enter");
        page.locator("#add-back").fill("casa");
        page.locator("#add-back").press("Enter");
        assertThat(page.locator(".entry")).hasCount(1);
        assertThat(jdbc.queryForObject("SELECT language FROM entry", String.class)).isEqualTo("de");
    }

    @Test
    void anEntryCanBeMovedToAnotherLanguageFromItsMenu() throws InterruptedException {
        studyAlso("fr", null);
        create("bonjour", "hola");
        page.navigate(url("/entries"));
        page.locator(".entry-menu-btn").click();
        page.getByText("Mover a Francés").click();
        eventually(() -> "fr".equals(jdbc.queryForObject("SELECT language FROM entry", String.class)), "entry moved");
    }

    @Test
    void settingsManageTheLanguagesYouStudyAndYourLevel() throws InterruptedException {
        page.navigate(url("/settings"));
        page.locator("#add-language").click();
        assertThat(page.locator("#study .lang-row")).hasCount(2);
        page.locator("#study .lang-row").last().locator(".level-select").selectOption("C1");
        eventually(() -> "C1".equals(jdbc.queryForObject("SELECT level FROM study_language WHERE position > 1", String.class)), "level saved");

        // A language that still has entries cannot be removed from here
        create("ciao", "hola");
        page.reload();
        assertThat(page.locator("#study .lang-row").first().locator("button[disabled]")).hasCount(1);
    }

    @Test
    void aLanguageWithoutEntriesCanBeRemovedAfterConfirming() throws InterruptedException {
        studyAlso("pt", null);
        page.navigate(url("/settings"));
        assertThat(page.locator("#study .lang-row")).hasCount(2);
        page.locator("#study .lang-row").last().locator("button").click();
        page.getByRole(AriaRole.BUTTON, new com.microsoft.playwright.Page.GetByRoleOptions().setName("Quitar").setExact(true)).click();
        assertThat(page.locator("#study .lang-row")).hasCount(1);
    }

    // --- starter packs: optional, never pushed ------------------------------------------------------------------------------------

    @Test
    void aBeginnerCanAddTheOptionalPackFromTheImportPage() throws InterruptedException {
        jdbc.update("UPDATE study_language SET level = 'A1'");
        page.navigate(url("/import"));
        assertThat(page.locator("#packs")).isVisible();
        assertThat(page.locator("#pack-list")).containsText("Italiano A1: primeras frases");
        page.locator("[data-pack='it-a1'] button:has-text('Añadir')").click();
        eventually(() -> jdbc.queryForObject("SELECT count(*) FROM entry", Integer.class) == 30, "pack installed");
        assertThat(page.locator("[data-pack='it-a1'] .pack-done")).hasText("Ya en tu lista");
        assertThat(page.locator("[data-pack='it-a1'] button:has-text('Añadir')")).hasCount(0);
    }

    @Test
    void thePackListShowsOnlyYourLevelWithWhatIsInsideAndNoDeveloperInstructions() {
        jdbc.update("UPDATE study_language SET level = 'A2'");
        page.navigate(url("/import"));
        assertThat(page.locator("[data-pack]")).hasCount(17);
        assertThat(page.locator("[data-pack^='it-a1']")).hasCount(0);
        assertThat(page.locator(".pack-language-title")).containsText("A2");
        assertThat(page.locator("[data-pack='it-a2-viaggi']")).containsText("il viaggio");
        assertThat(page.locator("#packs")).not().containsText("JSON");
        assertThat(page.locator("#packs")).not().containsText("documentation/packs.md");
    }

    @Test
    void aPackCanBeHiddenAndShownAgainFromTheImportPage() throws InterruptedException {
        jdbc.update("UPDATE study_language SET level = 'A1'");
        page.navigate(url("/import"));
        assertThat(page.locator("[data-pack='it-a1-cibo'] .pack-visibility")).hasText("Ocultar");
        page.locator("[data-pack='it-a1-cibo'] .pack-visibility").click();
        eventually(() -> jdbc.queryForList("SELECT visible FROM installed_pack WHERE pack_id = 'it-a1-cibo'", Boolean.class).equals(java.util.List.of(false)), "pack hidden in the database");
        assertThat(page.locator("[data-pack='it-a1-cibo']")).containsText("Oculto (en pausa)");
        assertThat(page.locator("[data-pack='it-a1-cibo'] .pack-visibility")).hasText("Mostrar");
        assertThat(page.locator("[data-pack='it-a1-cibo'] button:has-text('Añadir')")).hasCount(0);
        page.locator("[data-pack='it-a1-cibo'] .pack-visibility").click();
        eventually(() -> jdbc.queryForList("SELECT visible FROM installed_pack WHERE pack_id = 'it-a1-cibo'", Boolean.class).equals(java.util.List.of(true)), "pack visible again");
        assertThat(page.locator("[data-pack='it-a1-cibo'] .pack-visibility")).hasText("Ocultar");
    }

    @Test
    void anAdvancedLearnerOnlySeesTheirOwnLevel() {
        jdbc.update("UPDATE study_language SET level = 'C1'");
        page.navigate(url("/import"));
        assertThat(page.locator("[data-pack]")).hasCount(11);
        assertThat(page.locator("[data-pack='it-c1-proverbi']")).isVisible();
        assertThat(page.locator("[data-pack='it-b2-passato-remoto']")).hasCount(0);
    }

    @Test
    void movingUpALevelFromSettingsChangesTheMaterialAndKeepsYourEntries() throws InterruptedException {
        create("ciao", "hola");
        jdbc.update("UPDATE study_language SET level = 'A1'");
        page.navigate(url("/settings"));
        assertThat(page.locator("#level-up .level-row")).containsText("A1");
        page.locator("#level-up .level-up").click();
        eventually(() -> "A2".equals(jdbc.queryForObject("SELECT level FROM study_language WHERE code = 'it'", String.class)), "level A2 saved");
        assertThat(page.locator("#level-up .level-row")).containsText("A2");
        page.navigate(url("/import"));
        assertThat(page.locator("[data-pack^='it-a2']")).not().hasCount(0);
        assertThat(page.locator("[data-pack^='it-a1']")).hasCount(0);
        org.junit.jupiter.api.Assertions.assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM entry WHERE front = 'ciao'", Integer.class));
    }

    @Test
    void starterEntriesAreMarkedInTheListAndCanBeShownOrHiddenWithTheQuickFilters() {
        create("ciao", "hola");
        create("la mia frase", "mi frase");
        jdbc.update("UPDATE entry SET pack_id = 'it-a1' WHERE front = 'ciao'");
        page.navigate(url("/entries"));
        assertThat(page.locator(".entry")).hasCount(2);
        assertThat(page.locator(".entry.starter")).hasCount(1);
        assertThat(page.locator(".entry.starter .chip.starter")).containsText("Ejemplo");
        page.locator(".fchip", new com.microsoft.playwright.Page.LocatorOptions().setHasText("Solo mías")).click();
        assertThat(page.locator(".entry")).hasCount(1);
        assertThat(page.locator(".entry input").first()).hasValue("la mia frase");
        page.locator(".fchip", new com.microsoft.playwright.Page.LocatorOptions().setHasText("De ejemplo")).click();
        assertThat(page.locator(".entry")).hasCount(1);
        assertThat(page.locator(".entry input").first()).hasValue("ciao");
        page.locator(".fchip", new com.microsoft.playwright.Page.LocatorOptions().setHasText("Todas")).click();
        assertThat(page.locator(".entry")).hasCount(2);
    }

    @Test
    void thereIsNoOnlyMineChipWhileThereIsNoStarterMaterial() {
        create("ciao", "hola");
        page.navigate(url("/entries"));
        assertThat(page.locator(".fchip", new com.microsoft.playwright.Page.LocatorOptions().setHasText("Solo mías"))).hasCount(0);
        assertThat(page.locator(".fchip", new com.microsoft.playwright.Page.LocatorOptions().setHasText("De ejemplo"))).hasCount(0);
    }

    @Test
    void settingsCanClearTheStarterMaterialOfOtherLevels() throws InterruptedException {
        jdbc.update("UPDATE study_language SET level = 'A2'");
        create("ciao", "hola");
        create("buongiorno", "buenos días");
        create("la casa", "la casa");
        create("mia", "mía");
        jdbc.update("UPDATE entry SET pack_id = 'it-b1-lavoro' WHERE front IN ('ciao', 'buongiorno')");
        jdbc.update("UPDATE entry SET pack_id = 'it-a2-viaggi' WHERE front = 'la casa'");
        jdbc.update("UPDATE review_state SET reviews = 2 WHERE entry_id = (SELECT id FROM entry WHERE front = 'buongiorno')");
        page.navigate(url("/settings"));
        assertThat(page.locator("#clean-starter")).containsText("Quitar otros niveles (1)");
        page.locator("#clean-starter").click();
        assertThat(page.locator("dialog[open]")).containsText("(entradas: 1)");
        page.locator("dialog[open] button.btn-danger").click();
        eventually(() -> jdbc.queryForObject("SELECT count(*) FROM entry", Integer.class) == 3, "the unstudied entry from another level is gone");
        org.junit.jupiter.api.Assertions.assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM entry WHERE front = 'ciao'", Integer.class));
        org.junit.jupiter.api.Assertions.assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM entry WHERE front = 'buongiorno'", Integer.class));
        assertThat(page.locator("#clean-starter")).isDisabled();
        assertThat(page.locator("#clean-starter")).containsText("No hay material de otros niveles que quitar");
    }

    @Test
    void theTopBarStaysOnOneLineAtEveryWidthEvenWithSeveralLanguages() {
        jdbc.update("INSERT INTO study_language (code, level, position, created_at) VALUES ('fr', 'A1', 2, now())");
        for (int width : new int[] {1600, 1280, 1180, 1100, 1000, 900, 780, 730}) {
            page.setViewportSize(width, 800);
            page.navigate(url("/entries"));
            assertThat(page.locator(".nav-tools")).isVisible();
            @SuppressWarnings("unchecked")
            java.util.Map<String, Object> m = (java.util.Map<String, Object>) page.evaluate("""
                () => {
                  const top = (s) => document.querySelector(s).getBoundingClientRect();
                  const nav = top('.nav');
                  const links = [...document.querySelectorAll('.nav-links a')].map((a) => a.getBoundingClientRect().top);
                  return {navHeight: nav.height, brand: top('.brand').top + top('.brand').height / 2, tools: top('.nav-tools').top + top('.nav-tools').height / 2,
                          linkSpread: Math.max(...links) - Math.min(...links), overflow: document.documentElement.scrollWidth - innerWidth};
                }""");
            org.assertj.core.api.Assertions.assertThat(((Number) m.get("navHeight")).doubleValue()).as("nav height at " + width).isLessThan(75);
            org.assertj.core.api.Assertions.assertThat(Math.abs(((Number) m.get("brand")).doubleValue() - ((Number) m.get("tools")).doubleValue())).as("same row at " + width).isLessThan(12);
            org.assertj.core.api.Assertions.assertThat(((Number) m.get("linkSpread")).doubleValue()).as("links on one row at " + width).isLessThan(4);
            org.assertj.core.api.Assertions.assertThat(((Number) m.get("overflow")).doubleValue()).as("no sideways scroll at " + width).isLessThanOrEqualTo(1);
        }
    }

    @Test
    void youCanAlsoMoveDownALevelFromSettings() throws InterruptedException {
        jdbc.update("UPDATE study_language SET level = 'B1'");
        page.navigate(url("/settings"));
        assertThat(page.locator("#level-up .level-down")).containsText("A2");
        page.locator("#level-up .level-down").click();
        eventually(() -> "A2".equals(jdbc.queryForObject("SELECT level FROM study_language WHERE code = 'it'", String.class)), "level A2 saved");
        assertThat(page.locator("#level-up .level-row")).containsText("A2");
        assertThat(page.locator("#level-up .level-up")).containsText("B1");
    }

    @Test
    void noLevelDownFromA1AndNoLevelUpFromC2() {
        jdbc.update("UPDATE study_language SET level = 'A1'");
        page.navigate(url("/settings"));
        assertThat(page.locator("#level-up .level-down")).hasCount(0);
        jdbc.update("UPDATE study_language SET level = 'C2'");
        page.navigate(url("/settings"));
        assertThat(page.locator("#level-up .level-up")).hasCount(0);
        assertThat(page.locator("#level-up .level-down")).containsText("C1");
    }

    @Test
    void theStarterMaterialCanBeHiddenFromSettings() throws InterruptedException {
        jdbc.update("UPDATE study_language SET level = 'A1'");
        page.navigate(url("/settings"));
        assertThat(page.locator("#starter-toggle")).isChecked();
        page.locator("#starter-toggle").click();
        eventually(() -> Boolean.FALSE.equals(jdbc.queryForObject("SELECT starter_material FROM profile", Boolean.class)), "hidden");
        page.navigate(url("/import"));
        assertThat(page.locator("#packs")).isHidden();
    }

    @Test
    void whenThereIsNothingLeftToStudyMoreMaterialAndLevelUpAreOneClickAway() {
        jdbc.update("UPDATE study_language SET level = 'A1'");
        page.navigate(url("/session"));
        assertThat(page.locator("#screen-empty")).isVisible();
        page.locator("#more-packs").click();
        com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat(page).hasURL(java.util.regex.Pattern.compile(".*/settings#starter"));
        assertThat(page.locator("#starter")).isVisible();
    }

    @Test
    void aLanguageWithoutStarterPacksShowsNoPackSectionAtAll() {
        jdbc.update("DELETE FROM study_language");
        jdbc.update("INSERT INTO study_language (code, level, position, created_at) VALUES ('ja', 'A1', 1, now())");
        page.navigate(url("/import"));
        assertThat(page.locator("#packs")).isHidden();
    }

    @Test
    void theHomeTipSuitsTheLevelOfTheLanguageInFocus() {
        create("ciao", "hola");
        jdbc.update("UPDATE study_language SET level = 'C2'");
        page.navigate(url("/"));
        assertThat(page.locator("#tip")).isVisible();
        String tip = page.locator("#tip").textContent();
        assertThat(tip).doesNotContain("5–10 palabras").doesNotContain("dentro de una frase tuya");
    }

    @Test
    void noPageLogsConsoleErrorsInEitherLanguage() {
        create("ciao", "hola");
        for (String base : List.of("es", "en")) {
            jdbc.update("UPDATE profile SET base_language = ?", base);
            for (String path : List.of("/", "/session", "/entries", "/stats", "/import", "/settings")) {
                page.navigate(url(path));
                page.waitForLoadState(com.microsoft.playwright.options.LoadState.NETWORKIDLE);
            }
        }
        assertThat(consoleErrors).isEmpty();
    }

    @Test
    void theBarOnTopChangesToTheFlagOfTheLanguageYouFocus() {
        studyAlso("fr", "A2");
        page.navigate(url("/"));
        String all = page.locator(".flag-bar").evaluate("e => getComputedStyle(e).backgroundImage").toString();
        assertThat(all).contains("rgb(170, 21, 27)"); // several languages, none in focus: your own (Spanish) colours

        page.locator("[data-scope]").selectOption("fr");
        // the app repaints the bar by itself, without reloading: wait for it
        waitUntil("getComputedStyle(document.querySelector('.flag-bar')).backgroundImage.includes('rgb(0, 85, 164)')");
        String french = page.locator(".flag-bar").evaluate("e => getComputedStyle(e).backgroundImage").toString();
        assertThat(french).contains("rgb(0, 85, 164)", "rgb(239, 65, 53)");

        page.locator("[data-scope]").selectOption("it");
        waitUntil("getComputedStyle(document.querySelector('.flag-bar')).backgroundImage.includes('rgb(0, 146, 70)')");
    }

    // --- erasing everything -----------------------------------------------------------------------------------------------

    @Test
    void erasingEverythingAsksYouToTypeAWordAndThenStartsFromTheWelcome() throws InterruptedException {
        create("ciao", "hola");
        create("grazie", "gracias");
        page.navigate(url("/settings"));
        page.evaluate("localStorage.setItem('simplelingo.draft.entries', '{\"front\":\"borrador\"}')");
        page.locator("#reset").click();

        assertThat(page.locator("dialog[open]")).containsText("Se borrarán 2 entradas");
        var confirm = page.locator("dialog[open] button.btn-danger");
        assertThat(confirm).isDisabled();
        page.locator("#erase-word").fill("borrar algo");
        assertThat(confirm).isDisabled();
        page.locator("#erase-word").fill("borrar"); // any capitalisation
        assertThat(confirm).isEnabled();
        confirm.click();

        assertThat(page.locator("h1")).hasText("Aprende idiomas con tus propias palabras"); // nothing left: the landing
        eventually(() -> jdbc.queryForObject("SELECT count(*) FROM entry", Integer.class) == 0, "entries erased");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM study_language", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT onboarded FROM profile", Boolean.class)).isFalse();
        assertThat(page.evaluate("localStorage.getItem('simplelingo.draft.entries')")).isNull();
    }

    @Test
    void cancellingTheEraseDialogChangesNothing() {
        create("ciao", "hola");
        page.navigate(url("/settings"));
        page.locator("#reset").click();
        page.keyboard().press("Escape");
        assertThat(page.locator("dialog[open]")).hasCount(0);
        assertThat(page).hasURL(Pattern.compile(".*/settings"));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM entry", Integer.class)).isEqualTo(1);
    }

    @Test
    void theInterfaceCanBeSwitchedToAnyOfTheSixLanguagesOnTheSpot() {
        page.navigate(url("/settings"));
        page.locator("#base").waitFor();
        assertThat(page.locator("#supported .chip")).hasCount(6);
        for (String[] language : new String[][] {{"it", "Impostazioni", "Oggi"}, {"de", "Einstellungen", "Heute"}, {"pt", "Definições", "Hoje"}, {"fr", "Réglages", "Aujourd'hui"}}) {
            page.locator("#base").selectOption(language[0]);
            assertThat(page.locator("h1")).hasText(language[1]);
            assertThat(page.locator(".nav-links")).containsText(language[2]);
            assertThat(page.locator("html")).hasAttribute("lang", language[0]);
            assertThat(page.locator("#no-bundle")).isHidden();
        }
        // each language is written in itself, and the one in use stands out; nothing here talks about files or READMEs
        assertThat(page.locator("#supported")).containsText("Deutsch");
        assertThat(page.locator("#supported")).containsText("Português");
        assertThat(page.locator("#supported")).containsText("Français");
        assertThat(page.locator("#supported [aria-current]")).hasText("Français");
        assertThat(page.locator("#ui-title + p")).not().containsText("JSON");
    }
}
