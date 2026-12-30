package com.simplelingo.session;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.simplelingo.support.IntegrationTest;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class StudyFlowIT extends IntegrationTest {

    private String review(long id, String result) throws Exception {
        return read(postJson("/api/reviews", "{\"entryId\":" + id + ",\"result\":\"" + result + "\"}")
                .andExpect(status().isOk()));
    }

    private String type(long id, String answer) throws Exception {
        return read(postJson("/api/reviews", json("answer", answer).replace("{", "{\"entryId\":" + id + ","))
                .andExpect(status().isOk()));
    }

    private String sessionJson() throws Exception {
        return read(getJson("/api/session").andExpect(status().isOk()));
    }

    @Test
    void emptyCollectionGivesEmptySession() throws Exception {
        getJson("/api/session").andExpect(jsonPath("$.length()").value(0));
        getJson("/api/session/summary").andExpect(jsonPath("$.pending").value(0));
    }

    @Test
    void newCardsAreLimitedToTheDailyQuotaAndResetTomorrow() throws Exception {
        for (int i = 1; i <= 8; i++) {
            createEntry("parola" + i, "palabra" + i);
        }
        getJson("/api/session/summary").andExpect(jsonPath("$.newAvailable").value(5));

        String batch = sessionJson();
        assertThat(this.<Integer>path(batch, "$.length()")).isEqualTo(5);
        for (int i = 0; i < 5; i++) {
            assertThat(this.<String>path(batch, "$[" + i + "].direction")).isEqualTo("FORWARD");
            assertThat(this.<String>path(batch, "$[" + i + "].exercise")).isEqualTo("CHECKBOX");
            assertThat(this.<String>path(batch, "$[" + i + "].answer")).isNotBlank();
            review(((Number) path(batch, "$[" + i + "].entryId")).longValue(), "REMEMBERED");
        }

        getJson("/api/session").andExpect(jsonPath("$.length()").value(0));
        getJson("/api/session/summary").andExpect(jsonPath("$.pending").value(0));

        clock.advance(Duration.ofDays(1));
        getJson("/api/session").andExpect(jsonPath("$.length()").value(3));
    }

    @Test
    void aFailedCardComesBackAfterTheLearningStepFromTheOtherSide() throws Exception {
        long id = createEntry("sbrigarsi", "darse prisa");

        String outcome = review(id, "STRUGGLED");
        assertThat(this.<String>path(outcome, "$.state")).isEqualTo("LEARNING");
        assertThat(Instant.parse(path(outcome, "$.nextDueAt"))).isEqualTo(clock.instant().plus(Duration.ofMinutes(10)));

        getJson("/api/session").andExpect(jsonPath("$.length()").value(0));

        clock.advance(Duration.ofMinutes(11));
        getJson("/api/session")
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].direction").value("BACKWARD"))
                .andExpect(jsonPath("$[0].prompt").value("darse prisa"))
                .andExpect(jsonPath("$[0].answer").value("sbrigarsi"));
    }

    @Test
    void dueCardsComeBeforeNewOnesAndLeastRememberedFirst() throws Exception {
        long older = createEntry("vecchio", "viejo");
        long newer = createEntry("recente", "reciente");
        review(older, "REMEMBERED");
        clock.advance(Duration.ofDays(2));
        review(newer, "REMEMBERED");
        createEntry("nuovo", "nuevo");
        // Both reviewed cards are now due; "vecchio" has been waiting longer so it is less remembered.
        clock.advance(Duration.ofDays(5));

        String batch = sessionJson();
        assertThat(this.<Integer>path(batch, "$.length()")).isEqualTo(3);
        assertThat(this.<Number>path(batch, "$[0].entryId").longValue()).isEqualTo(older);
        assertThat(this.<Number>path(batch, "$[1].entryId").longValue()).isEqualTo(newer);
        assertThat(this.<String>path(batch, "$[2].state")).isEqualTo("NEW");
    }

    @Test
    void sessionHonoursTheRequestedSize() throws Exception {
        for (int i = 1; i <= 4; i++) {
            createEntry("parola" + i, "palabra" + i);
        }
        getJson("/api/session?size=2").andExpect(jsonPath("$.length()").value(2));
    }

    /** Reviews the card as remembered and travels to just after its next due date. */
    private void rememberAndWaitUntilDue(long id) throws Exception {
        String outcome = review(id, "REMEMBERED");
        clock.set(Instant.parse(path(outcome, "$.nextDueAt")).plus(Duration.ofHours(1)));
    }

    @Test
    void weakCardsFillTheSessionWhenNothingIsDue() throws Exception {
        long id = createEntry("sbrigarsi", "darse prisa");
        rememberAndWaitUntilDue(id);
        // Forget it once, then consolidate it with several good reviews.
        review(id, "STRUGGLED");
        clock.advance(Duration.ofMinutes(11));
        for (int i = 0; i < 4; i++) {
            rememberAndWaitUntilDue(id);
        }
        String last = review(id, "REMEMBERED");
        Instant due = Instant.parse(path(last, "$.nextDueAt"));
        assertThat(Duration.between(clock.instant(), due)).isGreaterThan(Duration.ofDays(2));

        // A day before it is due nothing is pending, yet the card that once lapsed is still offered.
        clock.set(due.minus(Duration.ofHours(12)));
        getJson("/api/session/summary").andExpect(jsonPath("$.pending").value(0));
        getJson("/api/session")
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].entryId").value(id));
    }

    @Test
    void easyCardsThatAreNotDueAreLeftAlone() throws Exception {
        long id = createEntry("ciao", "hola");
        review(id, "REMEMBERED");
        clock.advance(Duration.ofDays(1));
        getJson("/api/session").andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void masteredShortCardsSwitchToTypingAndFailingGoesBackToCheckbox() throws Exception {
        long id = createEntry("sbrigarsi", "darse prisa");

        // Remember it whenever it comes due until the system asks to type.
        String card = sessionJson();
        for (int round = 0; round < 12 && !"TYPING".equals(path(card, "$[0].exercise")); round++) {
            rememberAndWaitUntilDue(id);
            card = sessionJson();
        }
        assertThat(this.<String>path(card, "$[0].exercise")).isEqualTo("TYPING");
        assertThat(this.<Object>path(card, "$[0].answer")).isNull();

        // A typo is accepted; the card stays in typing mode.
        String expected = "FORWARD".equals(path(card, "$[0].direction")) ? "darse prisa" : "sbrigarsi";
        String ok = type(id, expected.substring(0, expected.length() - 1) + "x");
        assertThat(this.<String>path(ok, "$.verdict")).isEqualTo("TYPO");
        assertThat(this.<String>path(ok, "$.result")).isEqualTo("HARD");
        assertThat(this.<String>path(ok, "$.nextExercise")).isEqualTo("TYPING");

        // A wrong answer fails the card, reveals the expected text and drops it back to the checkbox.
        clock.set(Instant.parse(path(ok, "$.nextDueAt")).plus(Duration.ofHours(1)));
        assertThat(this.<String>path(sessionJson(), "$[0].exercise")).isEqualTo("TYPING");
        String wrong = type(id, "completamente otra cosa");
        assertThat(this.<String>path(wrong, "$.verdict")).isEqualTo("WRONG");
        assertThat(this.<String>path(wrong, "$.result")).isEqualTo("STRUGGLED");
        assertThat(this.<String>path(wrong, "$.expected")).isNotBlank();
        assertThat(this.<String>path(wrong, "$.nextExercise")).isEqualTo("CHECKBOX");
    }

    @Test
    void aCardToRevealCanBeAnsweredByTypingInsteadAndTheServerGradesIt() throws Exception {
        long clean = createEntry("ciao", "hola");
        long typo = createEntry("grazie", "gracias");
        long wrong = createEntry("scusa", "perdona");
        assertThat(this.<String>path(sessionJson(), "$[0].exercise")).isEqualTo("CHECKBOX");

        String right = type(clean, "Hola"); // case does not matter
        assertThat(this.<String>path(right, "$.verdict")).isEqualTo("EXACT");
        assertThat(this.<String>path(right, "$.result")).isEqualTo("REMEMBERED");
        assertThat(this.<String>path(right, "$.exercise")).isEqualTo("CHECKBOX");

        String almost = type(typo, "gracas");
        assertThat(this.<String>path(almost, "$.verdict")).isEqualTo("TYPO");
        assertThat(this.<String>path(almost, "$.result")).isEqualTo("HARD");

        String miss = type(wrong, "otra cosa");
        assertThat(this.<String>path(miss, "$.verdict")).isEqualTo("WRONG");
        assertThat(this.<String>path(miss, "$.result")).isEqualTo("STRUGGLED");
        assertThat(this.<String>path(miss, "$.expected")).isEqualTo("perdona");
        getJson("/api/entries").andExpect(jsonPath("$[?(@.id==" + wrong + ")].failures").value(1));
    }

    @Test
    void anExplicitGradeWinsOverATypedAnswerAndAReviewNeedsOneOfThem() throws Exception {
        long id = createEntry("ciao", "hola");
        String graded = read(postJson("/api/reviews", "{\"entryId\":" + id + ",\"result\":\"STRUGGLED\",\"answer\":\"hola\"}").andExpect(status().isOk()));
        assertThat(this.<String>path(graded, "$.result")).isEqualTo("STRUGGLED");
        assertThat(this.<Object>path(graded, "$.verdict")).isNull();

        long other = createEntry("grazie", "gracias");
        postJson("/api/reviews", "{\"entryId\":" + other + "}").andExpect(status().isBadRequest());
    }

    @Test
    void notesStayInCheckboxForever() throws Exception {
        long id = createEntry("non vedo l'ora di vederti", "tengo ganas de verte");
        for (int round = 0; round < 10; round++) {
            assertThat(this.<String>path(sessionJson(), "$[0].exercise")).isEqualTo("CHECKBOX");
            rememberAndWaitUntilDue(id);
        }
    }

    @Test
    void checkboxReviewNeedsAResultAndUnknownEntriesAre404() throws Exception {
        long id = createEntry("ciao", "hola");
        postJson("/api/reviews", "{\"entryId\":" + id + "}").andExpect(status().isBadRequest());
        postJson("/api/reviews", "{\"entryId\":999999,\"result\":\"REMEMBERED\"}").andExpect(status().isNotFound());
    }

    @Test
    void statsCountCardsByStateAndTodaysReviews() throws Exception {
        long a = createEntry("ciao", "hola");
        createEntry("grazie", "gracias");
        review(a, "REMEMBERED");

        getJson("/api/stats")
                .andExpect(jsonPath("$.byState.NEW").value(1))
                .andExpect(jsonPath("$.byState.REVIEW").value(1))
                .andExpect(jsonPath("$.reviewedToday").value(1))
                .andExpect(jsonPath("$.rememberedToday").value(1));
    }
}
