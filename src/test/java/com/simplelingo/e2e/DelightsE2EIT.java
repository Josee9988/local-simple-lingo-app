package com.simplelingo.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.microsoft.playwright.options.ColorScheme;
import com.microsoft.playwright.options.Position;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** The small delights: a mascot whose eyes follow you, a ring that leans and celebrates, magnetic buttons, ripples and more. */
class DelightsE2EIT extends BrowserTest {

    private double pupilX() {
        return ((Number) page.evaluate("parseFloat(getComputedStyle(document.querySelector('.sprout')).getPropertyValue('--px')) || 0")).doubleValue();
    }

    private void moveTo(double x, double y) {
        page.mouse().move(x, y, new com.microsoft.playwright.Mouse.MoveOptions().setSteps(6));
    }

    private void openEmptySession() {
        page.navigate(url("/session"));
        assertThat(page.locator("#screen-empty")).isVisible();
        assertThat(page.locator("#screen-empty .sprout")).isVisible();
    }

    // ---- Brote, the mascot ---------------------------------------------------------------------------------------------

    @Test
    void theMascotsEyesFollowThePointer() {
        openEmptySession();
        moveTo(1000, 400);
        waitUntil("parseFloat(getComputedStyle(document.querySelector('.sprout')).getPropertyValue('--px')) > 1");
        assertThat(pupilX()).isGreaterThan(1);
        moveTo(20, 400);
        waitUntil("parseFloat(getComputedStyle(document.querySelector('.sprout')).getPropertyValue('--px')) < -1");
        assertThat(pupilX()).isLessThan(-1);
    }

    @Test
    void aSleepingMascotWakesWhenYouComeNearAndDozesOffAgain() {
        openEmptySession(); // nothing to review: it is asleep
        assertThat(page.locator(".sprout")).hasClass(Pattern.compile(".*is-sleeping.*"));
        var box = page.locator(".sprout").boundingBox();
        moveTo(box.x + box.width / 2, box.y + box.height / 2);
        assertThat(page.locator(".sprout")).not().hasClass(Pattern.compile(".*is-sleeping.*"));
        moveTo(20, 700);
        assertThat(page.locator(".sprout")).hasClass(Pattern.compile(".*is-sleeping.*")); // after a moment
    }

    @Test
    void clickingTheMascotMakesItHopAndThrowLeavesWhichThenDisappear() {
        openEmptySession();
        page.locator(".sprout").click();
        assertThat(page.locator(".confetti-layer .p-leaf").first()).isVisible();
        assertThat(page.locator(".confetti-layer")).hasCount(0, new com.microsoft.playwright.assertions.LocatorAssertions.HasCountOptions().setTimeout(6000));
    }

    @Test
    void fiveQuickClicksMakeItBloomAndSaySo() {
        openEmptySession();
        for (int i = 0; i < 5; i++) {
            page.locator(".sprout").click(new com.microsoft.playwright.Locator.ClickOptions().setDelay(30));
        }
        assertThat(page.locator(".sprout")).hasClass(Pattern.compile(".*bloomed.*"));
        assertThat(page.locator(".toast")).containsText("florecer");
    }

    @Test
    void theMascotIsDecorationOnlyHiddenFromAssistiveTechnologyAndNotInTheTabOrder() {
        openEmptySession();
        assertThat(page.locator(".empty-art.mascot")).hasAttribute("aria-hidden", "true");
        assertThat(page.locator(".sprout")).hasAttribute("focusable", "false");
    }

    @Test
    void theEntriesPageHasASearchingMascotWhenNothingMatches() {
        create("ciao", "hola");
        page.navigate(url("/entries?q=zzzz"));
        assertThat(page.locator("#empty .sprout.mood-search")).isVisible();
        assertThat(page.locator("#empty-title")).hasText("Nada coincide");
    }

    // ---- the ring and the tiles ---------------------------------------------------------------------------------------

    private void everythingDoneToday() {
        review(create("ciao", "hola"), "REMEMBERED");
        page.navigate(url("/"));
        assertThat(page.locator(".ring-stage.is-done")).isVisible();
    }

    @Test
    void theAllDoneRingSpellsItsWordLetterByLetterAndLeansTowardThePointer() {
        everythingDoneToday();
        assertThat(page.locator(".done-word span")).hasCount("¡Al día!".length());
        assertThat(page.locator(".done-word")).hasText("¡Al día!");
        var box = page.locator(".ring-stage").boundingBox();
        moveTo(box.x + box.width * 0.9, box.y + box.height * 0.2);
        waitUntil("document.querySelector('.ring-stage').classList.contains('is-tilting')");
        double ry = ((Number) page.evaluate("parseFloat(document.querySelector('.ring-stage').style.getPropertyValue('--ry'))")).doubleValue();
        assertThat(ry).isGreaterThan(2);
        moveTo(20, 700);
        assertThat(page.locator(".ring-stage")).not().hasClass(Pattern.compile(".*is-tilting.*"));
    }

    @Test
    void clickingTheDoneRingCelebratesWithConfetti() {
        everythingDoneToday();
        page.locator(".ring-stage").click();
        assertThat(page.locator(".confetti-layer .p-confetti").first()).isVisible();
    }

    @Test
    void fiveTapsOnTheRingUnlockAMessageAndFireworks() {
        everythingDoneToday();
        var box = page.locator(".ring-stage").boundingBox();
        for (int i = 0; i < 5; i++) {
            page.mouse().click(box.x + box.width / 2, box.y + box.height / 2);
        }
        assertThat(page.locator(".toast")).containsText("Imparable");
    }

    @Test
    void statTilesLeanTowardThePointerAndCountTheirNumberAgain() {
        create("ciao", "hola");
        page.navigate(url("/"));
        var tile = page.locator(".stats-grid .stat").first();
        tile.waitFor();
        var box = tile.boundingBox();
        moveTo(box.x + box.width * 0.85, box.y + box.height * 0.8);
        assertThat(tile).hasClass(Pattern.compile(".*is-tilting.*"));
        assertThat(tile.locator("strong")).hasText("1");
    }

    // ---- buttons and the logo ------------------------------------------------------------------------------------------

    @Test
    void theMainButtonIsDrawnTowardThePointerWhenItComesNear() {
        create("ciao", "hola");
        page.navigate(url("/"));
        var start = page.locator("#start");
        start.waitFor();
        var box = start.boundingBox();
        moveTo(box.x + box.width + 30, box.y + box.height / 2); // a little outside it
        waitUntil("document.querySelector('#start').style.translate !== ''");
        assertThat(page.locator("#start")).hasAttribute("style", Pattern.compile(".*translate.*"));
        moveTo(20, 700);
        waitUntil("document.querySelector('#start').style.translate === ''");
    }

    @Test
    void pressingAButtonSendsARippleFromWhereYouPressed() {
        page.navigate(url("/settings"));
        page.locator("#reset").click(new com.microsoft.playwright.Locator.ClickOptions().setPosition(new Position(12, 12)));
        assertThat(page.locator("dialog[open]")).isVisible();
        assertThat(page.locator("#reset .ripple")).hasCount(1, new com.microsoft.playwright.assertions.LocatorAssertions.HasCountOptions().setTimeout(1500));
        page.keyboard().press("Escape");
    }

    @Test
    void theLogoSwingsLikeAHangingRibbonWhenYouPointAtIt() {
        page.navigate(url("/"));
        page.locator(".brand").hover();
        assertThat(page.evaluate("getComputedStyle(document.querySelector('.brand-mark')).animationName")).isEqualTo("swing");
    }

    // ---- the flag bar, the theme, the secret code ------------------------------------------------------------------------

    @Test
    void theFlagBarSwellsUnderThePointerAndAClickSweepsInAnotherLanguagesColours() {
        page.navigate(url("/entries"));
        var bar = page.locator(".flag-bar");
        String before = bar.evaluate("e => getComputedStyle(e).backgroundImage").toString();
        bar.hover(new com.microsoft.playwright.Locator.HoverOptions().setForce(true));
        assertThat(page.evaluate("getComputedStyle(document.querySelector('.flag-bar')).transform")).isNotEqualTo("none");
        page.mouse().down();
        page.mouse().up();
        assertThat(page.locator(".flag-party")).isVisible();
        assertThat(page.locator(".toast")).containsText("Colores:");
        assertThat(bar.locator(".flag-party").evaluate("e => getComputedStyle(e).backgroundImage").toString()).isNotEqualTo(before).contains("linear-gradient");
    }

    @Test
    void theColoursFromAClickAreNeverSavedAndGoBackToTheOriginalOnReload() {
        page.navigate(url("/entries"));
        var bar = page.locator(".flag-bar");
        String original = bar.evaluate("e => e.style.background").toString();
        page.locator(".flag-bar").hover(new com.microsoft.playwright.Locator.HoverOptions().setForce(true));
        page.mouse().down();
        page.mouse().up();
        assertThat(page.locator(".flag-party")).isVisible();
        page.reload();
        assertThat(page.locator(".flag-party")).hasCount(0);
        assertThat(page.locator(".flag-bar")).isVisible();
        org.assertj.core.api.Assertions.assertThat(page.locator(".flag-bar").evaluate("e => e.style.background").toString()).isEqualTo(original);
        org.assertj.core.api.Assertions.assertThat(page.evaluate("JSON.stringify(Object.keys(localStorage)) + document.cookie").toString().toLowerCase()).doesNotContain("flag");
    }

    @Test
    void theVisitingColoursLeaveOnTheirOwnAfterAFewSeconds() {
        page.navigate(url("/entries"));
        page.locator(".flag-bar").hover(new com.microsoft.playwright.Locator.HoverOptions().setForce(true));
        page.mouse().down();
        page.mouse().up();
        assertThat(page.locator(".flag-party")).isVisible();
        assertThat(page.locator(".flag-party")).hasCount(0, new com.microsoft.playwright.assertions.LocatorAssertions.HasCountOptions().setTimeout(10_000));
    }

    @Test
    void switchingTheThemeSpreadsFromTheButtonAndEndsInTheNewTheme() {
        page.navigate(url("/"));
        String was = (String) page.evaluate("document.documentElement.dataset.theme || ''");
        page.locator("[data-toggle-theme]").click();
        waitUntil("!document.documentElement.dataset.vt");
        String now = (String) page.evaluate("document.documentElement.dataset.theme");
        assertThat(now).isIn("light", "dark").isNotEqualTo(was);
        assertThat(page.evaluate("localStorage.getItem('simplelingo.theme')")).isEqualTo(now);
    }

    @Test
    void theSecretCodeRainsConfettiAndSpinsTheLogo() {
        page.navigate(url("/"));
        page.locator("#quick-add").waitFor();
        for (String key : new String[] {"ArrowUp", "ArrowUp", "ArrowDown", "ArrowDown", "ArrowLeft", "ArrowRight", "ArrowLeft", "ArrowRight", "b", "a"}) {
            page.keyboard().press(key);
        }
        assertThat(page.locator(".toast")).containsText("Código secreto");
        assertThat(page.locator(".brand-mark")).hasClass(Pattern.compile(".*spin.*"));
        assertThat(page.locator(".confetti-layer .p-confetti").first()).isVisible();
    }

    @Test
    void theSecretCodeDoesNotFireWhileYouAreTypingInABox() {
        page.navigate(url("/"));
        page.locator("#quick-front").click();
        for (String key : new String[] {"ArrowUp", "ArrowUp", "ArrowDown", "ArrowDown", "ArrowLeft", "ArrowRight", "ArrowLeft", "ArrowRight", "b", "a"}) {
            page.keyboard().press(key);
        }
        assertThat(page.locator(".toast")).hasCount(0);
    }

    // ---- the review -------------------------------------------------------------------------------------------------------

    @Test
    void gradingACardLeavesAMarkOfItsOwn() {
        create("ciao", "hola");
        create("grazie", "gracias");
        page.navigate(url("/session"));
        waitForCard();
        page.keyboard().press("Space");
        page.keyboard().press("ArrowRight");
        assertThat(page.locator(".confetti-layer .p-leaf").first()).isVisible(); // remembered: leaves
        waitForCard();
        page.keyboard().press("Space");
        page.keyboard().press("ArrowLeft");
        assertThat(page.locator(".confetti-layer .p-poof").first()).isVisible(); // missed: a puff
    }

    @Test
    void everySectionHasItsOwnCompanionThatReactsToAClick() {
        for (String[] section : new String[][] {{"/", "sun"}, {"/entries", "book"}, {"/import", "mailbox"}, {"/stats", "bars"}, {"/settings", "gear"}}) {
            page.navigate(url(section[0]));
            var pet = page.locator("svg.pet-" + section[1]);
            assertThat(pet).isVisible();
            assertThat(pet).hasAttribute("aria-hidden", "true");
            pet.click();
            assertThat(pet).hasClass(Pattern.compile(".*\\bact\\b.*"));
        }
        assertThat(consoleErrors).isEmpty();
    }

    @Test
    void fiveQuickClicksMakeACompanionDoSomethingSpecial() {
        page.navigate(url("/settings"));
        var gear = page.locator("svg.pet-gear");
        for (int i = 0; i < 5; i++) {
            gear.click();
        }
        assertThat(gear).hasClass(Pattern.compile(".*\\bspecial\\b.*"));
        assertThat(page.locator(".toast")).containsText("tuerca");
    }

    @Test
    void everyPageHasItsOwnSceneOfDriftingGlyphsThatRunAwayFromThePointer() {
        String[][] pages = {{"/", "home"}, {"/entries", "entries"}, {"/import", "import"}, {"/stats", "stats"}, {"/settings", "settings"}, {"/session", "session"}};
        for (String[] item : pages) {
            page.navigate(url(item[0]));
            assertThat(page.locator(".scene[data-scene='" + item[1] + "']")).hasCount(1);
            assertThat(page.locator(".scene")).hasAttribute("aria-hidden", "true");
            assertThat(page.locator(".scene .glyph")).hasCount(7);
        }
        page.navigate(url("/entries"));
        var glyph = page.locator(".scene .glyph").first();
        var box = glyph.boundingBox();
        page.mouse().move(box.x + box.width / 2 - 30, box.y + box.height / 2, new com.microsoft.playwright.Mouse.MoveOptions().setSteps(6));
        page.mouse().move(box.x + box.width / 2 - 10, box.y + box.height / 2, new com.microsoft.playwright.Mouse.MoveOptions().setSteps(6));
        assertThat(glyph).hasClass(Pattern.compile(".*\\bscared\\b.*"));
        assertThat(consoleErrors).isEmpty();
    }

    @Test
    void tenQuickClicksOnAQuietPartOfAnyPageMakeItRain() {
        for (String path : new String[] {"/", "/stats"}) {
            page.navigate(url(path));
            page.locator("main").waitFor();
            for (int i = 0; i < 10; i++) {
                page.mouse().click(6, 420);
            }
            assertThat(page.locator(".toast")).containsText("Lluvia de sorpresas");
            assertThat(page.locator(".glyph-layer .p-glyph").first()).isVisible();
            page.reload();
        }
    }

    @Test
    void strokingACompanionMakesHeartsFloatUp() {
        page.navigate(url("/entries"));
        var pet = page.locator("svg.pet-book");
        pet.waitFor();
        settle();
        var box = pet.boundingBox();
        double y = box.y + box.height / 2;
        page.mouse().move(box.x + 8, y);
        for (int i = 0; i < 8; i++) {
            page.mouse().move(box.x + box.width - 8, y, new com.microsoft.playwright.Mouse.MoveOptions().setSteps(4));
            page.mouse().move(box.x + 8, y, new com.microsoft.playwright.Mouse.MoveOptions().setSteps(4));
        }
        assertThat(page.locator(".glyph-layer .p-glyph").first()).isVisible();
        assertThat(pet).hasClass(Pattern.compile(".*\\bloved\\b.*"));
    }

    @Test
    void aCompanionCanBePickedUpAndSpringsBackWhenReleased() {
        page.navigate(url("/settings"));
        var pet = page.locator("svg.pet-gear");
        pet.waitFor();
        settle();
        var box = pet.boundingBox();
        page.mouse().move(box.x + box.width / 2, box.y + box.height / 2);
        page.mouse().down();
        page.mouse().move(box.x + box.width / 2 + 60, box.y + box.height / 2 + 30, new com.microsoft.playwright.Mouse.MoveOptions().setSteps(8));
        assertThat(pet).hasClass(Pattern.compile(".*\\bheld\\b.*"));
        assertThat(pet).hasAttribute("style", Pattern.compile(".*translate.*"));
        page.mouse().up();
        assertThat(pet).not().hasClass(Pattern.compile(".*\\bheld\\b.*"));
        waitUntil("!document.querySelector('svg.pet-gear').style.translate");
        assertThat(pet).hasClass(Pattern.compile(".*\\bact\\b.*")); // and it is not mistaken for a click
        assertThat(page.locator(".toast")).hasCount(0);
    }

    @Test
    void aCompanionThinksOfSomethingWhenThePointerRestsOnIt() {
        page.navigate(url("/"));
        var pet = page.locator("svg.pet-sun");
        pet.waitFor();
        settle();
        var box = pet.boundingBox();
        page.mouse().move(box.x + box.width / 2 - 20, box.y + box.height / 2);
        page.mouse().move(box.x + box.width / 2, box.y + box.height / 2);
        assertThat(page.locator("svg.pet-sun .thought")).isVisible(new com.microsoft.playwright.assertions.LocatorAssertions.IsVisibleOptions().setTimeout(3000));
        page.mouse().move(600, 700);
        assertThat(page.locator("svg.pet-sun .thought")).hasCount(0);
    }

    @Test
    void theOwlOfTheReviewReactsToEveryAnswer() {
        create("ciao", "hola");
        create("grazie", "gracias");
        page.navigate(url("/session"));
        waitForCard();
        var owl = page.locator("svg.pet-owl");
        assertThat(owl).isVisible();
        page.keyboard().press("Space");
        page.keyboard().press("ArrowLeft");
        assertThat(owl).hasClass(Pattern.compile(".*\\boops\\b.*"));
        waitForCard();
        page.keyboard().press("Space");
        page.keyboard().press("ArrowRight");
        assertThat(owl).hasClass(Pattern.compile(".*\\bact\\b.*"));
    }

    // ---- less motion --------------------------------------------------------------------------------------------------------

    @Test
    void whenMotionIsReducedNothingLeansHopsOrThrowsAnything() {
        openContext(1100, 800, true, ColorScheme.LIGHT);
        review(create("ciao", "hola"), "REMEMBERED");
        page.navigate(url("/"));
        assertThat(page.locator(".ring-stage.is-done")).isVisible();
        var box = page.locator(".ring-stage").boundingBox();
        moveTo(box.x + box.width * 0.9, box.y + box.height * 0.2);
        page.locator(".ring-stage").click();
        assertThat(page.locator(".confetti-layer")).hasCount(0);
        assertThat(page.locator(".ring-stage")).not().hasClass(Pattern.compile(".*is-tilting.*"));
        assertThat(page.evaluate("document.querySelector('#start').style.translate")).isEqualTo("");

        page.navigate(url("/entries?q=zzzz"));
        page.locator("#empty .sprout").click();
        assertThat(page.locator(".confetti-layer")).hasCount(0);
    }

    @Test
    void theMascotAndTheRingDoNotBreakAccessibility() {
        everythingDoneToday();
        assertThat(page.locator("#ring")).hasAttribute("role", "img");
        assertThat(consoleErrors).isEmpty();
    }
}
