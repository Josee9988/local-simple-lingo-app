package com.simplelingo.session;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.simplelingo.support.IntegrationTest;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

/** How the daily plan is put together, beyond the happy path. */
class SessionPlanningIT extends IntegrationTest {

    private void review(long id, String result) throws Exception {
        postJson("/api/reviews", "{\"entryId\":" + id + ",\"result\":\"" + result + "\"}").andExpect(status().isOk());
    }

    private List<Number> ids(String url) throws Exception {
        return path(read(getJson(url)), "$[*].entryId");
    }

    @Test
    void dueCardsFillTheSessionBeforeNewOnesAndWeakOnesComeLast() throws Exception {
        long overdue = createEntry("scaduta", "vencida");
        review(overdue, "REMEMBERED");
        long weak = createEntry("debole", "débil");
        review(weak, "STRUGGLED");
        clock.advance(Duration.ofMinutes(11));
        review(weak, "REMEMBERED");
        createEntry("nuova", "nueva");

        clock.advance(Duration.ofDays(5)); // both reviewed cards are now due
        List<Number> plan = ids("/api/session?size=5");
        assertThat(plan).hasSize(3);
        assertThat(plan.get(2).longValue()).as("new cards come after the due ones").isNotIn(overdue, weak);
    }

    @Test
    void failedModeRanksByFailureRateThenByCount() throws Exception {
        long rare = createEntry("raro", "raro");     // 1 failure out of 5 reviews
        long awful = createEntry("pessimo", "pésimo"); // 3 failures out of 3 reviews
        review(rare, "STRUGGLED");
        for (int i = 0; i < 4; i++) {
            clock.advance(Duration.ofDays(1));
            review(rare, "REMEMBERED");
        }
        for (int i = 0; i < 3; i++) {
            clock.advance(Duration.ofMinutes(11));
            review(awful, "STRUGGLED");
        }
        assertThat(ids("/api/session?mode=FAILED")).extracting(Number::longValue).containsExactly(awful, rare);
    }

    @Test
    void pausedEntriesAreSkippedInFailedMode() throws Exception {
        long id = createEntry("ciao", "hola");
        review(id, "STRUGGLED");
        getJson("/api/session?mode=FAILED").andExpect(jsonPath("$.length()").value(1));
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch("/api/entries/" + id)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content("{\"suspended\":true}")).andExpect(status().isOk());
        getJson("/api/session?mode=FAILED").andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void theDailyQuotaOfNewCardsCountsFirstReviewsNotCreations() throws Exception {
        for (int i = 0; i < 12; i++) {
            createEntry("parola" + i, "palabra" + i);
        }
        // Creating twelve entries does not use the quota; studying five new ones does.
        getJson("/api/session/summary").andExpect(jsonPath("$.newAvailable").value(5));
        for (Number id : ids("/api/session?size=5")) {
            review(id.longValue(), "REMEMBERED");
        }
        getJson("/api/session/summary").andExpect(jsonPath("$.newAvailable").value(0)).andExpect(jsonPath("$.pending").value(0));
        clock.advance(Duration.ofDays(1));
        getJson("/api/session/summary").andExpect(jsonPath("$.newAvailable").value(5));
    }

    @Test
    void aTypedAnswerRepeatedOnTheSameDayStillWorks() throws Exception {
        long id = createEntry("sbrigarsi", "darse prisa");
        review(id, "STRUGGLED");
        clock.advance(Duration.ofMinutes(11));
        review(id, "STRUGGLED");
        clock.advance(Duration.ofMinutes(11));
        review(id, "REMEMBERED");
        getJson("/api/entries").andExpect(jsonPath("$[0].reviews").value(3)).andExpect(jsonPath("$[0].failures").value(2));
    }
}
