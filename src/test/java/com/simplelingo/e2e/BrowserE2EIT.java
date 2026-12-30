package com.simplelingo.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.microsoft.playwright.Page;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** The whole product through a real browser: the flows a learner actually follows. */
class BrowserE2EIT extends BrowserTest {

    // --- the core promise: a whole session without touching the mouse -----------------------------------

    @Test
    void addEntriesAndStudyThemUsingOnlyTheKeyboard() throws InterruptedException {
        page.navigate(url("/entries"));
        assertThat(page.locator("#add-front")).isFocused();

        for (String[] pair : new String[][] {{"sbrigarsi", "darse prisa"}, {"il libro", "el libro"}, {"la casa", "la casa"}}) {
            page.keyboard().type(pair[0]);
            page.keyboard().press("Enter");
            page.keyboard().type(pair[1]);
            page.keyboard().press("Enter");
            assertThat(page.locator(".entry input[value=\"" + pair[0] + "\"]").first()).isVisible();
        }
        assertThat(page.locator(".entry")).hasCount(3);

        page.navigate(url("/session"));
        for (int card = 0; card < 3; card++) {
            waitForCard();
            page.keyboard().press("Space");
            assertThat(page.locator("#grade")).isVisible();
            page.keyboard().press(card == 1 ? "ArrowLeft" : "ArrowRight");
        }

        // The daily quiz had three cards; the one that was failed came back once more in the same session
        waitForCard();
        page.keyboard().press("Space");
        page.keyboard().press("ArrowRight");
        assertThat(page.locator("#screen-done")).isVisible();
        assertThat(page.locator("#done-summary")).containsText("Has recordado 3 de 4");
        waitForSavedReviews(4);
        assertThat(stat("rememberedToday")).isEqualTo(3);
        assertThat(consoleErrors).isEmpty();
    }

    @Test
    void enterPassesCardsAsEasyAndTheUpArrowStillDoes() throws InterruptedException {
        create("ciao", "hola");
        create("grazie", "gracias");
        create("prego", "de nada");
        page.navigate(url("/session"));
        waitForCard();
        page.keyboard().press("Enter"); // reveals the answer
        assertThat(page.locator("#grade")).isVisible();
        page.keyboard().press("Enter"); // and the next Enter passes the card as easy
        waitForCard();
        page.keyboard().press("Enter");
        page.keyboard().press("Enter");
        waitForCard();
        page.keyboard().press("Space");
        page.keyboard().press("ArrowUp"); // the arrow is kept as an extra way
        waitForSavedReviews(3);
        assertThat(jdbc.queryForList("SELECT DISTINCT result FROM review_log", String.class)).containsExactly("EASY");
        assertThat(consoleErrors).isEmpty();
    }

    @Test
    void escapeLeavesTheReviewAtAnyMoment() throws InterruptedException {
        create("ciao", "hola");
        create("grazie", "gracias");
        page.navigate(url("/session"));
        waitForCard();
        page.keyboard().press("Escape"); // straight from the prompt
        assertThat(page).hasURL(Pattern.compile(".*/$"));

        page.navigate(url("/session"));
        waitForCard();
        page.keyboard().press("Space");
        page.keyboard().press("ArrowRight");
        waitForCard();
        page.keyboard().press("Space");
        page.keyboard().press("Escape"); // with the answer showing: nothing is lost, the first answer is already saved
        assertThat(page).hasURL(Pattern.compile(".*/$"));
        waitForSavedReviews(1);
    }

    @Test
    void escapeAlsoLeavesFromTheAnswerBoxOfATypingCard() {
        create("ciao", "hola");
        page.navigate(url("/session"));
        waitForCard();
        page.locator("#typed").focus();
        page.keyboard().press("Escape");
        assertThat(page).hasURL(Pattern.compile(".*/$"));
    }

    @Test
    void theGradeButtonsAnnounceWhenTheCardWillReturn() {
        create("ciao", "hola");
        page.navigate(url("/session"));
        waitForCard();
        page.keyboard().press("Space");
        assertThat(page.locator(".grade-bad .t")).hasText("10 min");
        assertThat(page.locator(".grade-good .t")).hasText("3 d");
        assertThat(page.locator(".grade-easy .t")).containsText("d");
        assertThat(page.locator(".grade-hard")).isHidden(); // "half" only exists for notes and photos
    }

    @Test
    void swipingTheCardRightMarksItRemembered() throws InterruptedException {
        create("ciao", "hola");
        page.navigate(url("/session"));
        waitForCard();
        page.locator("#card").click(); // a tap reveals
        assertThat(page.locator("#grade")).isVisible();

        var box = page.locator("#card").boundingBox();
        page.mouse().move(box.x + box.width / 2, box.y + box.height / 2);
        page.mouse().down();
        page.mouse().move(box.x + box.width / 2 + 120, box.y + box.height / 2, new com.microsoft.playwright.Mouse.MoveOptions().setSteps(8));
        page.mouse().move(box.x + box.width / 2 + 260, box.y + box.height / 2, new com.microsoft.playwright.Mouse.MoveOptions().setSteps(8));
        page.mouse().up();

        assertThat(page.locator("#screen-done")).isVisible();
        waitForSavedReviews(1);
        assertThat(stat("rememberedToday")).isEqualTo(1);
    }

    @Test
    void aShortSwipeSpringsBackWithoutGrading() {
        create("ciao", "hola");
        page.navigate(url("/session"));
        waitForCard();
        page.keyboard().press("Space");
        assertThat(page.locator("#grade")).isVisible();
        var box = page.locator("#card").boundingBox();
        page.mouse().move(box.x + box.width / 2, box.y + box.height / 2);
        page.mouse().down();
        page.mouse().move(box.x + box.width / 2 + 40, box.y + box.height / 2, new com.microsoft.playwright.Mouse.MoveOptions().setSteps(5));
        page.mouse().up();
        assertThat(page.locator("#grade")).isVisible();
        assertThat(page.locator("#screen-done")).isHidden();
    }

    @Test
    void typingCardsAcceptATypoShowTheRightFormAndContinueWithEnter() {
        long id = create("il libro", "el libro");
        jdbc.update("""
                UPDATE review_state SET state='REVIEW', exercise_level='TYPING', stability=10, difficulty=5,
                    last_reviewed_at='2026-02-20T09:00:00Z', due_at='2026-03-01T00:00:00Z', next_direction='FORWARD'
                WHERE entry_id=?""", id);

        page.navigate(url("/session"));
        assertThat(page.locator("#typed")).isFocused();
        page.keyboard().type("El Libr");
        page.keyboard().press("Enter");
        assertThat(page.locator("#feedback")).containsText("Casi");
        assertThat(page.locator("#feedback")).containsText("el libro");
        page.keyboard().press("Enter");
        assertThat(page.locator("#screen-done")).isVisible();
        assertThat(page.locator("#done-summary")).containsText("Has recordado 1 de 1");
    }

    @Test
    void aWrongTypedAnswerRevealsTheCorrectOneAndFailsTheCard() throws InterruptedException {
        long id = create("il libro", "el libro");
        jdbc.update("""
                UPDATE review_state SET state='REVIEW', exercise_level='TYPING', stability=10, difficulty=5,
                    last_reviewed_at='2026-02-20T09:00:00Z', due_at='2026-03-01T00:00:00Z', next_direction='FORWARD'
                WHERE entry_id=?""", id);
        page.navigate(url("/session"));
        assertThat(page.locator("#typed")).isFocused();
        page.keyboard().type("la mesa");
        page.keyboard().press("Enter");
        assertThat(page.locator("#feedback")).containsText("Era");
        page.keyboard().press("Enter");

        // A failed card comes straight back, now the other way round and with the checkbox
        assertThat(page.locator("#prompt")).hasText("el libro");
        page.keyboard().press("Space");
        assertThat(page.locator("#answer")).hasText("il libro");
        page.keyboard().press("ArrowRight");
        assertThat(page.locator("#done-summary")).containsText("Has recordado 1 de 2");
        waitForSavedReviews(2);
    }

    // --- navigation helpers -----------------------------------------------------------------------------

    @Test
    void theCommandPaletteFindsAnEntryAndOpensItInTheList() {
        create("sbrigarsi", "darse prisa");
        create("ciao", "hola");
        page.navigate(url("/stats"));
        page.waitForLoadState();
        page.keyboard().press("Control+k");
        assertThat(page.locator("dialog.palette")).isVisible();
        assertThat(page.locator(".palette-input")).isFocused();
        page.keyboard().type("sbri");
        assertThat(page.locator(".palette-item").first()).containsText("sbrigarsi");
        page.keyboard().press("Enter");

        assertThat(page).hasURL(Pattern.compile(".*/entries\\?q=sbrigarsi"));
        assertThat(page.locator(".entry")).hasCount(1);
    }

    @Test
    void theCommandPaletteRunsActions() {
        page.navigate(url("/"));
        page.waitForLoadState();
        page.keyboard().press("Control+k");
        assertThat(page.locator(".palette-input")).isFocused();
        page.keyboard().type("estad");
        assertThat(page.locator(".palette-item")).hasCount(1);
        page.keyboard().press("Enter");
        assertThat(page).hasURL(Pattern.compile(".*/stats"));
    }

    @Test
    void goToShortcutsNavigateBetweenPages() {
        page.navigate(url("/"));
        page.waitForLoadState();
        page.keyboard().press("g");
        page.keyboard().press("e");
        assertThat(page).hasURL(Pattern.compile(".*/entries"));
    }

    @Test
    void enterOnTheHomePageStartsASession() {
        create("il libro", "el libro"); // with nothing to study the home page invites you to add notes instead
        page.navigate(url("/"));
        page.locator("#start").waitFor(); // the page draws what is waiting a moment after it loads
        page.keyboard().press("Enter");
        assertThat(page).hasURL(Pattern.compile(".*/session"));
    }

    // --- the list ----------------------------------------------------------------------------------------------

    @Test
    void searchAndFiltersNarrowTheList() {
        long failed = create("sbrigarsi", "darse prisa");
        create("il libro", "el libro");
        create("non vedo l'ora di vederti", "tengo ganas de verte");
        review(failed, "STRUGGLED");

        page.navigate(url("/entries"));
        assertThat(page.locator(".entry")).hasCount(3);

        page.getByRole(com.microsoft.playwright.options.AriaRole.BUTTON, new Page.GetByRoleOptions().setName(Pattern.compile("^Falladas"))).click();
        assertThat(page.locator(".entry")).hasCount(1);

        page.getByRole(com.microsoft.playwright.options.AriaRole.BUTTON, new Page.GetByRoleOptions().setName(Pattern.compile("^Todas"))).click();
        page.locator("#search").fill("LIBRO");
        assertThat(page.locator(".entry")).hasCount(1);
        page.locator("#search").fill("zzzz");
        assertThat(page.locator("#empty")).isVisible();
        assertThat(page.locator("#empty-title")).hasText("Nada coincide");

        page.locator("#search").fill("");
        page.locator("#sort").selectOption("ALPHABETICAL");
        assertThat(page.locator(".entry .col-a input").first()).hasValue("il libro");
    }

    @Test
    void theSlashKeyJumpsToTheSearchBox() {
        create("ciao", "hola");
        page.navigate(url("/entries"));
        page.locator("#add-front").blur();
        page.keyboard().press("/");
        assertThat(page.locator("#search")).isFocused();
    }

    @Test
    void editingATextInPlaceSavesWhenYouLeaveTheField() throws InterruptedException {
        long id = create("ciao", "hola");
        page.navigate(url("/entries"));
        var back = page.locator(".entry .col-b input");
        back.fill("hola amigo");
        back.press("Enter");
        assertThat(page.locator(".entry .col-b input")).hasValue("hola amigo");
        eventually(() -> JsonPath.<List<String>>read(page.request().get(url("/api/entries")).text(), "$[?(@.id==" + id + ")].back").contains("hola amigo"),
                "the edit reaches the server");
    }

    @Test
    void entriesCanBeReorderedFromTheKeyboardAndStayThatWay() {
        create("uno", "1");
        create("due", "2");
        create("tre", "3");   // list order: tre, due, uno
        page.navigate(url("/entries"));
        page.locator(".entry").first().locator(".handle").focus();
        page.keyboard().press("ArrowDown");
        assertThat(page.locator(".entry .col-a input").first()).hasValue("due");

        page.reload();
        assertThat(page.locator(".entry .col-a input").first()).hasValue("due");
    }

    @Test
    void entriesCanBeReorderedByDragging() {
        openContext(1100, 1100); // tall enough that the rows are not near the edge, which would trigger auto-scroll
        create("uno", "1");
        create("due", "2");
        create("tre", "3");   // tre, due, uno
        page.navigate(url("/entries"));
        assertThat(page.locator(".entry")).hasCount(3);
        settle();
        var handle = page.locator(".entry").last().locator(".handle").boundingBox();
        var top = page.locator(".entry").first().boundingBox();
        page.mouse().move(handle.x + handle.width / 2, handle.y + handle.height / 2);
        page.mouse().down();
        page.mouse().move(handle.x + 5, top.y + 4, new com.microsoft.playwright.Mouse.MoveOptions().setSteps(12));
        page.mouse().up();
        assertThat(page.locator(".entry .col-a input").first()).hasValue("uno");
        page.reload();
        assertThat(page.locator(".entry .col-a input").first()).hasValue("uno");
    }

    @Test
    void swappingTheColumnsIsRememberedAcrossReloads() {
        create("ciao", "hola");
        page.navigate(url("/entries"));
        assertThat(page.locator(".entry .col-a input")).hasValue("ciao");
        page.locator("#columns button").click();
        assertThat(page.locator(".entry .col-a input")).hasValue("hola");
        assertThat(page.locator("#add input").first()).hasAttribute("name", "back");
        page.reload();
        assertThat(page.locator(".entry .col-a input")).hasValue("hola");
    }

    @Test
    void theRowMenuPausesAnEntryAndTheSessionSkipsIt() {
        create("ciao", "hola");
        page.navigate(url("/entries"));
        page.locator(".entry-menu-btn").click();
        page.getByText("Pausar (no sale en sesiones)").click();
        assertThat(page.locator(".entry.paused")).hasCount(1);
        page.navigate(url("/session"));
        assertThat(page.locator("#screen-empty")).isVisible();
    }

    // --- look and feel -------------------------------------------------------------------------------------------

    @Test
    void theThemeToggleIsRememberedAcrossReloads() {
        page.navigate(url("/"));
        page.emulateMedia(new Page.EmulateMediaOptions().setColorScheme(com.microsoft.playwright.options.ColorScheme.LIGHT));
        page.locator("[data-toggle-theme]").click();
        assertThat(page.locator("html")).hasAttribute("data-theme", "dark");
        page.reload();
        assertThat(page.locator("html")).hasAttribute("data-theme", "dark");
        page.locator("[data-toggle-theme]").click();
        assertThat(page.locator("html")).hasAttribute("data-theme", "light");
    }

    @Test
    void onAPhoneTheTabBarSitsAtTheBottomAndTheGradeButtonsAboveIt() {
        openContext(375, 812);
        create("ciao", "hola");
        page.navigate(url("/session"));
        waitForCard();
        var tabs = page.locator(".nav-links").boundingBox();
        assertThat(tabs.y).as("tab bar must be at the bottom, not under the header").isGreaterThan(700);

        page.locator("#card").click(); // tapping reveals
        assertThat(page.locator("#grade")).isVisible();
        var grade = page.locator("#grade").boundingBox();
        assertThat(grade.y + grade.height).as("grade buttons stay above the tab bar").isLessThanOrEqualTo(tabs.y + 1);
        assertThat(page.locator(".nav-links a").first()).isVisible();
    }

    @Test
    void onAPhoneEntriesBecomeCardsWithoutHorizontalScroll() {
        openContext(375, 812);
        create("ciao", "hola");
        page.navigate(url("/entries"));
        assertThat(page.locator(".entry")).hasCount(1);
        Boolean overflows = (Boolean) page.evaluate("document.documentElement.scrollWidth > document.documentElement.clientWidth");
        assertThat(overflows).isFalse();
    }

    @Test
    void noPageLogsAnErrorToTheConsole() {
        long id = create("ciao", "hola");
        review(id, "STRUGGLED");
        for (String path : List.of("/", "/session", "/entries", "/stats", "/import")) {
            page.navigate(url(path));
            page.waitForLoadState(com.microsoft.playwright.options.LoadState.NETWORKIDLE);
        }
        assertThat(consoleErrors).isEmpty();
    }

    @Test
    void statisticsRenderChartsWithTooltipsAndTables() {
        long id = create("ciao", "hola");
        review(id, "REMEMBERED");
        page.navigate(url("/stats"));
        assertThat(page.locator("#daily svg .bar").first()).isVisible();
        assertThat(page.locator("#forecast svg .bar").first()).isVisible();
        page.locator("#daily .hit").last().hover();
        assertThat(page.locator("#daily .tooltip")).hasClass(Pattern.compile(".*\\bon\\b.*"));
        assertThat(page.locator("#daily .tooltip")).containsText("Recordadas");
        page.locator("details.table-view:has(#daily-table) summary").click();
        assertThat(page.locator("#daily-table table")).isVisible();
    }

    @Test
    void statisticsAlsoShowTheCalendarTheAnswersTheMemoryAndTheStudyTimes() {
        long id = create("ciao", "hola");
        review(id, "REMEMBERED");
        review(id, "STRUGGLED");
        page.navigate(url("/stats"));
        assertThat(page.locator("#records .stat")).hasCount(4);
        // the calendar: one square per day, today's is the last and carries the day's reviews in its tooltip
        assertThat(page.locator("#activity .cell")).hasCount(182);
        page.locator("#activity .cell").last().scrollIntoViewIfNeeded();
        page.waitForTimeout(900); // the page glides there: a square on the move slips from under the mouse
        page.locator("#activity .cell").last().hover();
        assertThat(page.locator("#activity .tooltip")).hasClass(Pattern.compile(".*\\bon\\b.*"));
        assertThat(page.locator("#activity .tooltip")).containsText("2 repasos");
        // the ring lists every kind of answer and the memory chart has a column per group
        assertThat(page.locator("#answers .donut-legend li")).hasCount(4);
        assertThat(page.locator("#answers .slice").first()).isVisible();
        assertThat(page.locator("#memory .hit")).hasCount(7);
        assertThat(page.locator("#hours .hit")).hasCount(24);
        assertThat(page.locator("#weekdays .hit")).hasCount(7);
        assertThat(page.locator("#weekdays-best")).containsText("Tu día más activo es");
        assertThat(page.locator("#kinds-by-type li")).hasCount(1);
        assertThat(page.locator("#trend")).containsText("Aún no hay suficientes repasos");
    }

    @Test
    void statisticsNameTheKindOfStudentYouAreAndListEveryProfile() {
        long id = create("ciao", "hola");
        review(id, "REMEMBERED");
        page.navigate(url("/stats"));
        // two reviews so far: the newcomer, with the three figures that explain it
        assertThat(page.locator("#persona-title")).hasText("El recién llegado");
        assertThat(page.locator("#persona-desc")).containsText("Acabas de empezar");
        assertThat(page.locator("#persona-signals li")).hasCount(3);
        page.locator("#persona summary").click();
        assertThat(page.locator("#persona-list li")).hasCount(91);
        assertThat(page.locator("#persona-list li.is-main")).hasCount(1);
        assertThat(page.locator("#persona-list li.is-main")).containsText("El recién llegado");
    }

    @Test
    void importingAMarkdownTableShowsAPreviewAndCreatesTheEntries() {
        page.navigate(url("/import"));
        page.locator("#text").fill("| Italiano | Español |\n|---|---|\n| il libro | el libro |\n| lo zaino | la mochila |");
        assertThat(page.locator("#summary")).containsText("Nuevas: 2");
        assertThat(page.locator("#preview-rows tr")).hasCount(2);
        page.locator("#commit").click();
        assertThat(page.locator("#result")).containsText("Entradas importadas: 2");
        page.navigate(url("/entries"));
        assertThat(page.locator(".entry")).hasCount(2);
    }

    // --- photos, three-level grading, continuous practice and instant saving --------------------------------

    @Test
    void aPhotoIsUploadedAppearsInTheListAndIsStudiedWithThreeGrades() throws InterruptedException {
        page.navigate(url("/entries"));
        page.locator("#photo-input").setInputFiles(new com.microsoft.playwright.options.FilePayload("apuntes.png", "image/png", PNG));
        assertThat(page.locator("dialog[open] h2")).hasText("Añadir foto");
        page.locator("dialog[open] input[name=title]").fill("Pizarra del martes");
        page.locator("dialog[open] textarea[name=notes]").fill("Passato prossimo = avere/essere + participio");
        page.keyboard().press("Control+Enter");

        assertThat(page.locator(".entry .thumb")).isVisible();
        assertThat(page.locator(".entry .col-a input")).hasValue("Pizarra del martes");

        page.navigate(url("/session"));
        waitForCard();
        assertThat(page.locator("#picture")).isVisible();
        assertThat(page.locator("#prompt")).hasText("Pizarra del martes");
        page.keyboard().press("Space");
        assertThat(page.locator("#answer")).containsText("Passato prossimo");
        assertThat(page.locator(".grade-hard")).isVisible();   // yes / half / no
        assertThat(page.locator(".grade-easy")).isHidden();
        assertThat(page.locator(".grade-bad .grade-label")).hasText("No entendido");
        page.keyboard().press("ArrowDown");                     // "half"

        assertThat(page.locator("#screen-done")).isVisible();
        eventually(() -> reviewsInDatabase() == 1, "the answer is saved");
        assertThat(jdbc.queryForObject("SELECT result FROM review_log", String.class)).isEqualTo("HARD");
    }

    @Test
    void aPhotoWithoutNotesGoesStraightToTheGradeButtons() {
        page.navigate(url("/entries"));
        page.locator("#photo-input").setInputFiles(new com.microsoft.playwright.options.FilePayload("foto.png", "image/png", PNG));
        page.locator("dialog[open] button[value=save]").click();
        assertThat(page.locator(".entry .thumb")).isVisible();
        page.navigate(url("/session"));
        waitForCard();
        assertThat(page.locator("#grade")).isVisible(); // nothing to reveal: no extra keypress
    }

    @Test
    void aPastedImageOpensTheUploadDialog() {
        page.navigate(url("/entries"));
        page.evaluate("""
                () => {
                  const bytes = Uint8Array.from(atob('iVBORw0KGgoAAAANSUhEUgAAAAQAAAADCAIAAAA7ljmRAAAAFElEQVR4nGOU64ligAEmBiSAwgEAJfQBCrnsP8kAAAAASUVORK5CYII='), c => c.charCodeAt(0));
                  const data = new DataTransfer();
                  data.items.add(new File([bytes], 'captura.png', {type: 'image/png'}));
                  document.dispatchEvent(new ClipboardEvent('paste', {clipboardData: data, bubbles: true, cancelable: true}));
                }""");
        assertThat(page.locator("dialog[open] h2")).hasText("Añadir foto");
    }

    @Test
    void afterTheDailyQuizYouCanKeepPracticingForAsLongAsYouLike() {
        for (int i = 0; i < 8; i++) {
            create("parola" + i, "palabra" + i);
        }
        page.navigate(url("/session"));
        for (int card = 0; card < 5; card++) {
            waitForCard();
            page.keyboard().press("Space");
            page.keyboard().press("ArrowRight");
        }
        assertThat(page.locator("#screen-done")).isVisible();
        assertThat(page.locator("#done-title")).hasText("Quiz perfecto".replace("Quiz perfecto", "¡Quiz perfecto!"));

        page.keyboard().press("Enter");                      // one keypress to carry on
        waitForCard();
        assertThat(page.locator("#counter")).containsText("5 repasadas");
        page.keyboard().press("Space");
        page.keyboard().press("ArrowRight");
        assertThat(page.locator("#counter")).containsText("6 repasadas");
    }

    @Test
    void aCardYouFailComesBackLaterInTheSameSession() {
        for (String front : List.of("uno", "due", "tre", "quattro", "cinque")) {
            create(front, front.toUpperCase());
        }
        page.navigate(url("/session"));
        waitForCard();
        String failed = page.locator("#prompt").textContent();
        page.keyboard().press("Space");
        page.keyboard().press("ArrowLeft");

        List<String> seen = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            waitForCard();
            seen.add(page.locator("#prompt").textContent());
            page.keyboard().press("Space");
            page.keyboard().press("ArrowRight");
        }
        // The failed card is back, flipped (its translation), a few cards later (never straight away)
        assertThat(seen).contains(failed.toUpperCase());
    }

    @Test
    void closingTheTabRightAfterAnsweringLosesNothing() throws InterruptedException {
        create("ciao", "hola");
        create("grazie", "gracias");
        page.navigate(url("/session"));
        waitForCard();
        page.keyboard().press("Space");
        page.keyboard().press("ArrowRight");
        page.close(); // no save button, no waiting
        eventually(() -> reviewsInDatabase() == 1, "the answer was saved although the page was closed");
        page = context.newPage();
    }

    @Test
    void answersGivenOfflineAreKeptAndSentWhenTheConnectionReturns() throws InterruptedException {
        create("ciao", "hola");
        create("grazie", "gracias");
        page.navigate(url("/session"));
        waitForCard();
        context.setOffline(true);
        page.keyboard().press("Space");
        page.keyboard().press("ArrowRight");
        assertThat(page.locator("#sync")).containsText("pendiente");
        assertThat(reviewsInDatabase()).isZero();

        context.setOffline(false);
        page.evaluate("window.dispatchEvent(new Event('online'))");
        assertThat(page.locator("#sync")).containsText("Guardado");
        eventually(() -> reviewsInDatabase() == 1, "the parked answer was delivered");
    }

    @Test
    void whatYouTypeInTheAddFormSurvivesAReload() {
        page.navigate(url("/entries"));
        page.locator("#add-front").fill("sbrigarsi");
        page.locator("#add-back").fill("darse pri");
        page.reload();
        assertThat(page.locator("#add-front")).hasValue("sbrigarsi");
        assertThat(page.locator("#add-back")).hasValue("darse pri");
    }

    @Test
    void editsAreSavedWhileTypingWithoutLeavingTheField() throws InterruptedException {
        long id = create("ciao", "hola");
        page.navigate(url("/entries"));
        var back = page.locator(".entry .col-b input");
        back.click();
        page.keyboard().press("End");
        page.keyboard().type(" amigo");   // no Enter, no blur
        eventually(() -> JsonPath.<List<String>>read(page.request().get(url("/api/entries")).text(), "$[?(@.id==" + id + ")].back").contains("hola amigo"),
                "autosave after a short pause");
    }

    // --- long lists --------------------------------------------------------------------------------------------------

    @Test
    void longListsAreDrawnInBatchesAndMoreLoadsWhileScrolling() throws InterruptedException {
        jdbc.update("""
                INSERT INTO entry (language, front, back, type, type_overridden, dedup_key, created_at, updated_at, position)
                SELECT 'it', 'parola ' || i, 'palabra ' || i, 'CARD', false, 'parola ' || i || '|palabra ' || i, now(), now(), i * 1024
                FROM generate_series(1, 250) i""");
        jdbc.update("""
                INSERT INTO review_state (entry_id, state, lapses, streak, due_at, next_direction, exercise_level, reviews, failures, suspended)
                SELECT id, 'NEW', 0, 0, now(), 'FORWARD', 'CHECKBOX', 0, 0, false FROM entry""");
        page.navigate(url("/entries"));
        assertThat(page.locator(".entry")).hasCount(100);            // only the first batch is drawn
        assertThat(page.locator("#count")).containsText("250 de 250");
        assertThat(page.locator("#more")).containsText("150");

        for (int i = 0; i < 6 && page.locator(".entry").count() < 250; i++) {
            page.evaluate("window.scrollTo(0, document.body.scrollHeight)");
            Thread.sleep(300);
        }
        eventually(() -> page.locator(".entry").count() == 250, "the rest loads by itself while scrolling");
        assertThat(page.locator("#more-wrap")).isHidden();
    }

    @Test
    void searchFindsEntriesThatAreNotDrawnYet() {
        jdbc.update("""
                INSERT INTO entry (language, front, back, type, type_overridden, dedup_key, created_at, updated_at, position)
                SELECT 'it', 'parola ' || i, 'palabra ' || i, 'CARD', false, 'parola ' || i || '|palabra ' || i, now(), now(), i * 1024
                FROM generate_series(1, 250) i""");
        jdbc.update("""
                INSERT INTO review_state (entry_id, state, lapses, streak, due_at, next_direction, exercise_level, reviews, failures, suspended)
                SELECT id, 'NEW', 0, 0, now(), 'FORWARD', 'CHECKBOX', 0, 0, false FROM entry""");
        page.navigate(url("/entries"));
        page.locator("#search").fill("palabra 249");
        assertThat(page.locator(".entry")).hasCount(1);
        assertThat(page.locator(".entry .col-b input")).hasValue("palabra 249");
    }
}
