package com.simplelingo.session;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.simplelingo.support.IntegrationTest;
import java.time.Duration;
import org.junit.jupiter.api.Test;

/** Fill-in-the-blank cards, labels, the daily goal, memory objective, study time, streak freezes and the periods of the statistics. */
class StudyExtrasIT extends IntegrationTest {

    @org.springframework.beans.factory.annotation.Autowired
    private com.simplelingo.review.domain.ReviewScheduler scheduler;

    @org.springframework.beans.factory.annotation.Autowired
    private jakarta.persistence.EntityManager entityManager;

    private void patchEntry(long id, String body) throws Exception {
        mvc.perform(patch("/api/entries/" + id).contentType("application/json").content(body)).andExpect(status().isOk());
    }

    private void review(long id, String result, Integer millis) throws Exception {
        postJson("/api/reviews", "{\"entryId\":" + id + ",\"result\":\"" + result + "\"" + (millis == null ? "" : ",\"durationMs\":" + millis) + "}").andExpect(status().isOk());
    }

    // ---- fill-in-the-blank ----------------------------------------------------------------------------------

    @Test
    void aFillInTheBlankShowsTheHoleAndAsksForTheHiddenWord() throws Exception {
        long id = createEntry("Il gatto {{mangia}} il pesce", "El gato come el pescado");
        String batch = read(getJson("/api/session").andExpect(status().isOk()));
        assertThat(this.<String>path(batch, "$[0].prompt")).isEqualTo("Il gatto […] il pesce");
        assertThat(this.<String>path(batch, "$[0].answer")).isEqualTo("mangia (El gato come el pescado)");
        assertThat(this.<String>path(batch, "$[0].direction")).isEqualTo("FORWARD");

        // typed: the word alone is enough, the translation is an optional remark
        String outcome = read(postJson("/api/reviews", "{\"entryId\":" + id + ",\"answer\":\"Mangia\"}").andExpect(status().isOk()));
        assertThat(this.<String>path(outcome, "$.result")).isEqualTo("REMEMBERED");
        assertThat(this.<String>path(outcome, "$.nextCard.prompt")).isEqualTo("Il gatto […] il pesce");
        assertThat(this.<String>path(outcome, "$.nextCard.direction")).isEqualTo("FORWARD");
        String wrong = read(postJson("/api/reviews", "{\"entryId\":" + id + ",\"answer\":\"beve\"}").andExpect(status().isOk()));
        assertThat(this.<String>path(wrong, "$.result")).isEqualTo("STRUGGLED");
    }

    // ---- labels ---------------------------------------------------------------------------------------------

    @Test
    void entriesCanBeLabelledFilteredAndStudiedByLabel() throws Exception {
        long trip = createEntry("il biglietto", "el billete");
        long work = createEntry("la riunione", "la reunión");
        long none = createEntry("la casa", "la casa de uno");
        patchEntry(trip, "{\"tags\":\"  Viaje, #Verano ;viaje,, \"}");
        patchEntry(work, "{\"tags\":\"trabajo\"}");

        getJson("/api/entries").andExpect(jsonPath("$[?(@.id==" + trip + ")].tags[0]").value("viaje"));
        assertThat(this.<java.util.List<String>>path(read(getJson("/api/entries?tag=Viaje")), "$[*].id")).hasSize(1);
        assertThat(this.<java.util.List<Object>>path(read(getJson("/api/entries?tag=verano")), "$[*].id")).hasSize(1);
        assertThat(this.<Integer>path(read(getJson("/api/entries?tag=nada")), "$.length()")).isZero();
        assertThat(this.<Integer>path(read(getJson("/api/entries?tag=")), "$.length()")).isEqualTo(3);

        getJson("/api/entries/tags").andExpect(jsonPath("$.length()").value(3)).andExpect(jsonPath("$[0].tag").value("trabajo"));

        // a session about one label leaves everything else out
        String session = read(getJson("/api/session?tag=trabajo"));
        assertThat(this.<Integer>path(session, "$.length()")).isEqualTo(1);
        assertThat(((Number) path(session, "$[0].entryId")).longValue()).isEqualTo(work);
        assertThat(this.<Integer>path(read(getJson("/api/session")), "$.length()")).isEqualTo(3);

        patchEntry(trip, "{\"tags\":\"\"}");
        assertThat(this.<Integer>path(read(getJson("/api/entries?tag=viaje")), "$.length()")).isZero();
        assertThat(none).isPositive();
    }

    @Test
    void labelsAreLimitedInNumberAndLength() {
        String tags = com.simplelingo.entry.Entry.cleanTags("a,b,c,d,e,f,g,h,i,j,k,l,m,n," + "x".repeat(40));
        assertThat(tags.split(",")).hasSize(12);
        assertThat(com.simplelingo.entry.Entry.cleanTags("x".repeat(40))).hasSize(24);
        assertThat(com.simplelingo.entry.Entry.cleanTags(null)).isEmpty();
    }

    // ---- goal and memory objective --------------------------------------------------------------------------

    @Test
    void theDailyGoalAndTheMemoryObjectiveAreSavedAndChecked() throws Exception {
        getJson("/api/profile").andExpect(jsonPath("$.dailyGoal").value(10)).andExpect(jsonPath("$.desiredRetention").value(0.9));
        mvc.perform(put("/api/profile").contentType("application/json").content("{\"dailyGoal\":30,\"desiredRetention\":0.8}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.dailyGoal").value(30)).andExpect(jsonPath("$.desiredRetention").value(0.8));
        getJson("/api/overview").andExpect(jsonPath("$.goal").value(30));
        mvc.perform(put("/api/profile").contentType("application/json").content("{\"dailyGoal\":0}")).andExpect(status().isBadRequest());
        mvc.perform(put("/api/profile").contentType("application/json").content("{\"dailyGoal\":501}")).andExpect(status().isBadRequest());
        mvc.perform(put("/api/profile").contentType("application/json").content("{\"desiredRetention\":0.5}")).andExpect(status().isBadRequest());
        mvc.perform(put("/api/profile").contentType("application/json").content("{\"desiredRetention\":0.99}")).andExpect(status().isBadRequest());
    }

    @Test
    void aHigherMemoryObjectiveBringsCardsBackSooner() throws Exception {
        long a = createEntry("uno", "one");
        review(a, "REMEMBERED", null);
        review(a, "REMEMBERED", null); // a graduated card
        clock.advance(Duration.ofDays(2));
        review(a, "REMEMBERED", null);
        String relaxed = read(getJson("/api/entries"));
        mvc.perform(put("/api/profile").contentType("application/json").content("{\"desiredRetention\":0.95}")).andExpect(status().isOk());
        scheduler.desiredRetention(0.95); // in the app this happens once the change is saved for good, which a test undoes (see CommittedChangesIT)
        long b = createEntry("due", "two");
        review(b, "REMEMBERED", null);
        review(b, "REMEMBERED", null);
        clock.advance(Duration.ofDays(2));
        review(b, "REMEMBERED", null);
        entityManager.flush(); // the reviews are only written when something needs them
        assertThat(relaxed).contains("uno");
        double stabilityRelaxed = jdbc.queryForObject("SELECT stability FROM review_state WHERE entry_id = ?", Double.class, a);
        double stabilityStrict = jdbc.queryForObject("SELECT stability FROM review_state WHERE entry_id = ?", Double.class, b);
        assertThat(stabilityStrict).isEqualTo(stabilityRelaxed); // stability is the memory itself...
        long daysRelaxed = jdbc.queryForObject("SELECT (due_at::date - last_reviewed_at::date) FROM review_state WHERE entry_id = ?", Long.class, a);
        long daysStrict = jdbc.queryForObject("SELECT (due_at::date - last_reviewed_at::date) FROM review_state WHERE entry_id = ?", Long.class, b);
        assertThat(daysStrict).isLessThan(daysRelaxed); // ...the objective only decides when to ask again
    }

    // ---- study time, streak, periods ------------------------------------------------------------------------

    @Test
    void reviewsRememberHowLongTheyTookWithinReason() throws Exception {
        long id = createEntry("uno", "one");
        review(id, "REMEMBERED", 4000);
        review(id, "REMEMBERED", 9_999_999);
        review(id, "REMEMBERED", -5);
        review(id, "REMEMBERED", null);
        var durations = jdbc.queryForList("SELECT duration_ms FROM review_log ORDER BY id", Integer.class);
        assertThat(durations).containsExactly(4000, 120_000, null, null);

        getJson("/api/stats").andExpect(jsonPath("$.secondsToday").value(124)).andExpect(jsonPath("$.avgSeconds").value(62.0));
        getJson("/api/overview").andExpect(jsonPath("$.secondsToday").value(124)).andExpect(jsonPath("$.avgSeconds").value(62.0));
    }

    @Test
    void withoutTimedReviewsThereIsNoAverage() throws Exception {
        getJson("/api/stats").andExpect(jsonPath("$.avgSeconds").doesNotExist()).andExpect(jsonPath("$.secondsToday").value(0));
    }

    @Test
    void aWeekOfStudyEarnsAFreezeThatCoversAMissedDay() throws Exception {
        long id = createEntry("uno", "one");
        for (int day = 0; day < 7; day++) {
            review(id, "REMEMBERED", null);
            clock.advance(Duration.ofDays(1));
        }
        // day 8 is missed; then back on day 9
        clock.advance(Duration.ofDays(1));
        getJson("/api/overview").andExpect(jsonPath("$.streak").value(7)).andExpect(jsonPath("$.streakFreezes").value(0));
        review(id, "REMEMBERED", null);
        getJson("/api/stats").andExpect(jsonPath("$.streakDays").value(8)).andExpect(jsonPath("$.longestStreak").value(8)).andExpect(jsonPath("$.streakFreezes").value(0));
    }

    @Test
    void theRangeChangesTheChartsAndComparesWithThePeriodBefore() throws Exception {
        long id = createEntry("uno", "one");
        review(id, "REMEMBERED", 2000);
        clock.advance(Duration.ofDays(40));
        review(id, "STRUGGLED", 3000);
        review(id, "REMEMBERED", 5000);

        String month = read(getJson("/api/stats?range=30"));
        assertThat(this.<Integer>path(month, "$.range")).isEqualTo(30);
        assertThat(this.<Integer>path(month, "$.daily.length()")).isEqualTo(30);
        assertThat(this.<Integer>path(month, "$.time.length()")).isEqualTo(30);
        assertThat(this.<Integer>path(month, "$.period.reviews")).isEqualTo(2);
        assertThat(this.<Integer>path(month, "$.period.remembered")).isEqualTo(1);
        assertThat(this.<Integer>path(month, "$.period.seconds")).isEqualTo(8);
        // the first review is 40 days old: inside days 31 to 60 back, the period before
        assertThat(this.<Integer>path(month, "$.previous.reviews")).isEqualTo(1);
        assertThat(this.<Integer>path(month, "$.previous.activeDays")).isEqualTo(1);
        assertThat(this.<Integer>path(month, "$.previous.seconds")).isEqualTo(2);

        String quarter = read(getJson("/api/stats?range=90"));
        assertThat(this.<Integer>path(quarter, "$.daily.length()")).isEqualTo(90);
        assertThat(this.<Integer>path(quarter, "$.period.reviews")).isEqualTo(3);
        assertThat(this.<Integer>path(quarter, "$.previous.reviews")).isEqualTo(0);

        assertThat(this.<Integer>path(read(getJson("/api/stats?range=365")), "$.daily.length()")).isEqualTo(365);
        assertThat(this.<Integer>path(read(getJson("/api/stats?range=7")), "$.daily.length()")).isEqualTo(30);
    }

    // ---- profiles earned ------------------------------------------------------------------------------------

    @Test
    void earnedProfilesKeepTheirFirstDay() throws Exception {
        getJson("/api/profiles").andExpect(jsonPath("$.length()").value(0));
        postJson("/api/profiles", "{\"ids\":[\"steady\",\"owl\",\"steady\",\"../x\",\"a b\"]}").andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));
        String steady = jdbc.queryForObject("SELECT earned_on::text FROM earned_persona WHERE id = 'steady'", String.class);
        clock.advance(Duration.ofDays(3));
        postJson("/api/profiles", "{\"ids\":[\"steady\",\"sniper\"]}").andExpect(jsonPath("$.length()").value(3));
        assertThat(jdbc.queryForObject("SELECT earned_on::text FROM earned_persona WHERE id = 'steady'", String.class)).isEqualTo(steady);
        assertThat(jdbc.queryForObject("SELECT earned_on::text FROM earned_persona WHERE id = 'sniper'", String.class)).isNotEqualTo(steady);
        postJson("/api/profiles", "{}").andExpect(status().isOk());
    }

    // ---- answers that arrive late, twice, or from a card that has moved on ---------------------------------

    private String answer(long id, String fields) throws Exception {
        return read(postJson("/api/reviews", "{\"entryId\":" + id + "," + fields + "}").andExpect(status().isOk()));
    }

    @Test
    void anAnswerIsJudgedAgainstTheQuestionThatWasOnScreen() throws Exception {
        long id = createEntry("cane", "perro");
        review(id, "REMEMBERED", null); // in another tab: the next one asks the other way round
        String outcome = answer(id, "\"answer\":\"perro\",\"direction\":\"FORWARD\",\"exercise\":\"CHECKBOX\"");
        assertThat(this.<String>path(outcome, "$.verdict")).isEqualTo("EXACT");
        assertThat(this.<String>path(outcome, "$.expected")).isEqualTo("perro");
        assertThat(this.<String>path(outcome, "$.nextCard.direction")).isEqualTo("BACKWARD");
    }

    @Test
    void aSentenceWithAHoleIsGradedByTheHiddenWordsOnly() throws Exception {
        long id = createEntry("Io {{vado}} a casa", "Voy a casa / me voy");
        assertThat(this.<String>path(answer(id, "\"answer\":\"vado\""), "$.verdict")).isEqualTo("EXACT");
        assertThat(this.<String>path(answer(id, "\"answer\":\"me voy\""), "$.verdict")).isEqualTo("WRONG");
    }

    @Test
    void aRepeatedAnswerGetsTheSameVerdictAgain() throws Exception {
        long id = createEntry("cane", "perro");
        String same = "\"answer\":\"gato\",\"clientRef\":\"3d5b6f0e-7a1c-4c8e-9b57-0a4f1f6b2c11\"";
        String first = answer(id, same);
        String again = answer(id, same);
        assertThat(this.<String>path(again, "$.verdict")).isEqualTo(this.<String>path(first, "$.verdict")).isEqualTo("WRONG");
        assertThat(this.<String>path(again, "$.expected")).isEqualTo("perro");
        entityManager.flush();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM review_log", Integer.class)).isEqualTo(1);
    }

    @Test
    void anAnswerThatWaitedForTheNetworkBelongsToItsOwnDay() throws Exception {
        long id = createEntry("cane", "perro");
        clock.advance(Duration.ofDays(3));
        answer(id, "\"result\":\"REMEMBERED\",\"agoMs\":" + Duration.ofDays(2).toMillis());
        entityManager.flush();
        assertThat(jdbc.queryForObject("SELECT reviewed_at FROM review_log", java.time.OffsetDateTime.class).toInstant()).isEqualTo(clock.instant().minus(Duration.ofDays(2)));
        // never before the previous one, however wrong the clock of the phone
        answer(id, "\"result\":\"REMEMBERED\",\"agoMs\":" + Long.MAX_VALUE);
        entityManager.flush();
        assertThat(jdbc.queryForObject("SELECT count(DISTINCT reviewed_at) FROM review_log", Integer.class)).isEqualTo(1);
    }

    @Test
    void statisticsAndLabelsFollowTheLanguageInFocus() throws Exception {
        long italian = createEntry("cane", "perro");
        long french = ((Number) path(read(postJson("/api/entries", json("front", "chien", "back", "perro", "language", "fr"))), "$.id")).longValue();
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch("/api/entries/" + french).contentType("application/json").content("{\"tags\":\"animaux\"}")).andExpect(status().isOk());
        review(italian, "REMEMBERED", null);
        review(italian, "STRUGGLED", null);
        review(french, "STRUGGLED", null);
        String all = read(getJson("/api/stats"));
        String it = read(getJson("/api/stats?language=it"));
        assertThat(this.<Integer>path(all, "$.totalReviews")).isEqualTo(3);
        assertThat(this.<Integer>path(it, "$.totalReviews")).isEqualTo(2);
        assertThat(this.<Integer>path(it, "$.entries")).isEqualTo(1);
        assertThat(this.<Integer>path(it, "$.hardest.length()")).isEqualTo(1);
        assertThat(this.<Integer>path(it, "$.streakDays")).isEqualTo(1);
        assertThat(this.<Integer>path(read(getJson("/api/entries/tags?language=it")), "$.length()")).isZero();
        assertThat(this.<Integer>path(read(getJson("/api/entries/tags?language=fr")), "$.length()")).isEqualTo(1);
    }

    @Test
    void theStreakCountsBeyondAYear() throws Exception {
        long id = createEntry("cane", "perro");
        entityManager.flush();
        for (int day = 0; day < 400; day++) {
            jdbc.update("INSERT INTO review_log (entry_id, reviewed_at, direction, exercise_level, result, state_before, state_after, stability_after) VALUES (?, ?, 'FORWARD', 'CHECKBOX', 'REMEMBERED', 'REVIEW', 'REVIEW', 9)",
                    id, java.sql.Timestamp.from(clock.instant().minus(Duration.ofDays(day))));
        }
        getJson("/api/stats").andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.streakDays").value(400));
        getJson("/api/overview").andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.streak").value(400));
    }
}
