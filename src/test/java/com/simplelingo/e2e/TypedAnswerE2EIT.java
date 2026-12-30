package com.simplelingo.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** A card to reveal can also be answered by typing it: Enter checks it; right is remembered, wrong is not. */
class TypedAnswerE2EIT extends BrowserTest {

    private List<String> results() {
        return jdbc.queryForList("SELECT result FROM review_log ORDER BY id", String.class);
    }

    @Test
    void justStartTypingAndEnterChecksTheAnswerWithoutRevealingAnything() throws InterruptedException {
        create("ciao", "hola");
        page.navigate(url("/session"));
        waitForCard();
        assertThat(page.locator("#hint")).containsText("escribe y pulsa Enter");

        page.keyboard().type("Hola"); // no need to click anywhere: the first letter finds the box
        assertThat(page.locator("#typed")).hasValue("Hola");
        assertThat(page.locator("#grade")).isHidden();
        page.keyboard().press("Enter");

        assertThat(page.locator("#screen-done")).isVisible(); // the only card of the quiz: done, with no further click
        waitForSavedReviews(1);
        assertThat(results()).containsExactly("REMEMBERED");
        assertThat(consoleErrors).isEmpty();
    }

    @Test
    void aWrongAnswerIsNotRememberedAndShowsTheRightOne() throws InterruptedException {
        create("ciao", "hola");
        page.navigate(url("/session"));
        waitForCard();
        page.keyboard().type("adios");
        page.keyboard().press("Enter");

        assertThat(page.locator("#feedback")).containsText("hola");
        assertThat(page.locator("#feedback")).hasClass(Pattern.compile(".*bad.*"));
        assertThat(page.locator("#main")).hasAttribute("data-phase", "feedback");
        page.keyboard().press("Enter"); // continue
        waitForSavedReviews(1);
        assertThat(results()).containsExactly("STRUGGLED");
        // and, as always, the card you missed comes back in the same session
        waitForCard();
        assertThat(page.locator("#prompt")).hasText("hola");
    }

    @Test
    void aSmallTypoIsAcceptedButNotAsCleanAsAPerfectAnswer() throws InterruptedException {
        create("grazie", "gracias");
        page.navigate(url("/session"));
        waitForCard();
        page.keyboard().type("gracas");
        page.keyboard().press("Enter");
        assertThat(page.locator("#feedback")).containsText("gracias");
        assertThat(page.locator("#feedback")).hasClass(Pattern.compile(".*good.*"));
        page.keyboard().press("Enter");
        waitForSavedReviews(1);
        assertThat(results()).containsExactly("HARD");
    }

    @Test
    void spaceInsideTheBoxIsASpaceAndEnterOnAnEmptyBoxRevealsLikeBefore() {
        create("la finestra", "la ventana");
        page.navigate(url("/session"));
        waitForCard();
        page.locator("#typed").click();
        page.keyboard().type("la ven");
        assertThat(page.locator("#typed")).hasValue("la ven");
        assertThat(page.locator("#grade")).isHidden(); // the space did not reveal

        page.locator("#typed").fill("");
        page.keyboard().press("Enter");
        assertThat(page.locator("#grade")).isVisible();
        assertThat(page.locator("#typing")).isHidden(); // revealed: grading it yourself from here on
        assertThat(page.locator("#answer")).hasText("la ventana");
    }

    @Test
    void spaceStillRevealsWhenTheBoxIsNotInUse() {
        create("ciao", "hola");
        page.navigate(url("/session"));
        waitForCard();
        page.keyboard().press("Space");
        assertThat(page.locator("#grade")).isVisible();
        assertThat(page.locator("#typing")).isHidden();
    }

    @Test
    void longNotesAndPhotosAreStillRevealedAndGradedByYou() {
        create("non vedo l'ora di vederti", "tengo muchas ganas de verte");
        page.navigate(url("/session"));
        waitForCard();
        assertThat(page.locator("#typing")).isHidden();
        assertThat(page.locator("#hint")).not().containsText("escribe");
    }

    @Test
    void theBoxIsAccessibleAndNamed() {
        create("ciao", "hola");
        page.navigate(url("/session"));
        waitForCard();
        assertThat(page.getByLabel("Tu respuesta")).isVisible();
        assertThat(page.locator("#typed")).hasAttribute("placeholder", "o escribe la respuesta…");
    }
}
