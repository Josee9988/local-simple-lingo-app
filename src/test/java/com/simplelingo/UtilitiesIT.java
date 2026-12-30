package com.simplelingo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.simplelingo.support.IntegrationTest;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

/** Search, filters, sorting, pausing, resetting, statistics, export and the API documentation. */
class UtilitiesIT extends IntegrationTest {

    private String review(long id, String result) throws Exception {
        return read(postJson("/api/reviews", "{\"entryId\":" + id + ",\"result\":\"" + result + "\"}").andExpect(status().isOk()));
    }

    private List<String> fronts(String query) throws Exception {
        return path(read(getJson("/api/entries" + query)), "$[*].front");
    }

    private void patchJson(long id, String json) throws Exception {
        mvc.perform(patch("/api/entries/" + id).contentType(MediaType.APPLICATION_JSON).content(json)).andExpect(status().isOk());
    }

    // --- search and filters ---------------------------------------------------------------------

    @Test
    void searchIgnoresCaseAndAccentsAndLooksAtBothSides() throws Exception {
        createEntry("perché", "porque");
        createEntry("la casa", "el hogar");
        createEntry("grazie", "gracias");

        assertThat(fronts("?q=PERCHE")).containsExactly("perché");
        assertThat(fronts("?q=hogar")).containsExactly("la casa");
        assertThat(fronts("?q=gra")).containsExactly("grazie");
        assertThat(fronts("?q=xyz")).isEmpty();
    }

    @Test
    void filtersByTypeAndByStudyState() throws Exception {
        long a = createEntry("ciao", "hola");
        createEntry("non vedo l'ora di vederti", "tengo ganas de verte");
        long c = createEntry("grazie", "gracias");
        review(a, "REMEMBERED");
        review(c, "STRUGGLED");

        assertThat(fronts("?type=NOTE")).containsExactly("non vedo l'ora di vederti");
        assertThat(fronts("?filter=NEW")).containsExactly("non vedo l'ora di vederti");
        assertThat(fronts("?filter=REVIEW")).containsExactly("ciao");
        assertThat(fronts("?filter=LEARNING")).containsExactly("grazie");
        assertThat(fronts("?filter=FAILED")).containsExactly("grazie");
        assertThat(fronts("?type=CARD&filter=REVIEW")).containsExactly("ciao");
    }

    @Test
    void dueFilterShowsOnlyEntriesWhoseTimeHasCome() throws Exception {
        long a = createEntry("ciao", "hola");
        review(a, "REMEMBERED");
        assertThat(fronts("?filter=DUE")).isEmpty();
        clock.advance(Duration.ofDays(5));
        assertThat(fronts("?filter=DUE")).containsExactly("ciao");
    }

    @Test
    void mostFailedSortPutsTheWorstOffendersFirst() throws Exception {
        long rarely = createEntry("raro", "rare");
        long often = createEntry("spesso", "a menudo");
        long never = createEntry("mai", "nunca");
        review(rarely, "STRUGGLED");
        for (int i = 0; i < 3; i++) {
            review(often, "STRUGGLED");
        }
        review(never, "REMEMBERED");

        assertThat(fronts("?sort=FAILED&filter=FAILED")).containsExactly("spesso", "raro");
        assertThat(fronts("?sort=FAILED")).startsWith("spesso", "raro");
    }

    @Test
    void sortsAlphabeticallyAndByDueDate() throws Exception {
        long b = createEntry("bello", "bonito");
        long a = createEntry("amico", "amigo");
        review(b, "REMEMBERED");
        review(a, "EASY");

        assertThat(fronts("?sort=ALPHABETICAL")).containsExactly("amico", "bello");
        assertThat(fronts("?sort=DUE")).containsExactly("bello", "amico");
    }

    @Test
    void facetsCountEveryQuickFilter() throws Exception {
        long a = createEntry("ciao", "hola");
        createEntry("non vedo l'ora di vederti", "tengo ganas de verte");
        long c = createEntry("grazie", "gracias");
        review(a, "REMEMBERED");
        review(c, "STRUGGLED");
        patchJson(a, "{\"suspended\":true}");

        getJson("/api/entries/facets")
                .andExpect(jsonPath("$.all").value(3))
                .andExpect(jsonPath("$.cards").value(2))
                .andExpect(jsonPath("$.notes").value(1))
                .andExpect(jsonPath("$.newEntries").value(1))
                .andExpect(jsonPath("$.learning").value(1))
                .andExpect(jsonPath("$.graduated").value(1))
                .andExpect(jsonPath("$.failed").value(1))
                .andExpect(jsonPath("$.suspended").value(1));
    }

    @Test
    void entryViewCarriesTheCountersAndRecallProbability() throws Exception {
        long id = createEntry("ciao", "hola");
        getJson("/api/entries").andExpect(jsonPath("$[0].recall").doesNotExist());
        review(id, "STRUGGLED");
        review(id, "REMEMBERED");
        getJson("/api/entries")
                .andExpect(jsonPath("$[0].reviews").value(2))
                .andExpect(jsonPath("$[0].failures").value(1))
                .andExpect(jsonPath("$[0].recall").isNumber())
                .andExpect(jsonPath("$[0].difficulty").isNumber());
    }

    @Test
    void theSummaryTellsWhenTheNextCardComesDue() throws Exception {
        long id = createEntry("ciao", "hola");
        assertThat(read(getJson("/api/session/summary"))).doesNotContain("\"nextDueAt\":\"");
        postJson("/api/reviews", "{\"entryId\":" + id + ",\"result\":\"STRUGGLED\"}").andExpect(status().isOk());
        assertThat(read(getJson("/api/session/summary"))).contains("\"nextDueAt\":\"");
        clock.advance(Duration.ofMinutes(11)); // now it is due, not "next"
        assertThat(read(getJson("/api/session/summary"))).doesNotContain("\"nextDueAt\":\"");
    }

    // --- pause, reset -------------------------------------------------------------------------

    @Test
    void pausedEntriesNeverAppearInSessionsOrCounts() throws Exception {
        long a = createEntry("ciao", "hola");
        createEntry("grazie", "gracias");
        patchJson(a, "{\"suspended\":true}");

        getJson("/api/session").andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].prompt").value("grazie"));
        getJson("/api/session/summary").andExpect(jsonPath("$.pending").value(1));
        assertThat(fronts("?filter=SUSPENDED")).containsExactly("ciao");

        patchJson(a, "{\"suspended\":false}");
        getJson("/api/session").andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void resetMakesAnEntryNewAgain() throws Exception {
        long id = createEntry("ciao", "hola");
        review(id, "STRUGGLED");
        review(id, "REMEMBERED");

        mvc.perform(post("/api/entries/" + id + "/reset"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("NEW"))
                .andExpect(jsonPath("$.reviews").value(0))
                .andExpect(jsonPath("$.failures").value(0));
        mvc.perform(post("/api/entries/999999/reset")).andExpect(status().isNotFound());
    }

    // --- sessions ----------------------------------------------------------------------------

    @Test
    void failedModePracticesWhatYouFailEvenWhenItIsNotDue() throws Exception {
        long bad = createEntry("difficile", "difícil");
        long good = createEntry("facile", "fácil");
        review(bad, "STRUGGLED");
        clock.advance(Duration.ofMinutes(11));
        review(bad, "REMEMBERED"); // graduated, due in days
        review(good, "REMEMBERED");

        getJson("/api/session?mode=SMART").andExpect(jsonPath("$.length()").value(0));
        getJson("/api/session?mode=FAILED")
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].entryId").value(bad))
                .andExpect(jsonPath("$[0].failures").value(1));
        getJson("/api/session/summary").andExpect(jsonPath("$.failed").value(1));
    }

    @Test
    void cardsAnnounceHowSoonTheyReturnForEachAnswer() throws Exception {
        createEntry("ciao", "hola");
        String card = read(getJson("/api/session"));
        long struggled = ((Number) path(card, "$[0].intervals.struggled.seconds")).longValue();
        long remembered = ((Number) path(card, "$[0].intervals.remembered.seconds")).longValue();
        long easy = ((Number) path(card, "$[0].intervals.easy.seconds")).longValue();
        assertThat(struggled).isEqualTo(600);
        assertThat(remembered).isGreaterThan(struggled);
        assertThat(easy).isGreaterThan(remembered);
        // A failure comes back later today; a first success is a few days away; "easy" is more than a week
        assertThat(this.<Integer>path(card, "$[0].intervals.struggled.days")).isZero();
        assertThat(this.<Integer>path(card, "$[0].intervals.remembered.days")).isEqualTo(3);
        assertThat(this.<Integer>path(card, "$[0].intervals.easy.days")).isGreaterThan(7);
    }

    @Test
    void easyIsAvailableOnCheckboxCardsButHardIsNot() throws Exception {
        long id = createEntry("ciao", "hola");
        postJson("/api/reviews", "{\"entryId\":" + id + ",\"result\":\"HARD\"}").andExpect(status().isBadRequest());
        String easy = review(id, "EASY");
        assertThat(this.<String>path(easy, "$.result")).isEqualTo("EASY");
    }

    @Test
    void reviewsOnTheSameDayAreSpreadOverNeighbouringDays() throws Exception {
        for (int i = 0; i < 6; i++) {
            long id = createEntry("parola" + i, "palabra" + i);
            review(id, "REMEMBERED"); // every one would be due in exactly 3 days
        }
        List<String> days = path(read(getJson("/api/entries")), "$[*].dueAt");
        assertThat(days.stream().distinct().count()).isGreaterThanOrEqualTo(3);
    }

    // --- statistics --------------------------------------------------------------------------

    @Test
    void statsSummariseTheLast30DaysTheForecastAndTheHardestEntries() throws Exception {
        long a = createEntry("ciao", "hola");
        long b = createEntry("grazie", "gracias");
        review(a, "REMEMBERED");
        review(b, "STRUGGLED");
        review(b, "STRUGGLED");

        String stats = read(getJson("/api/stats").andExpect(status().isOk()));
        assertThat(this.<Integer>path(stats, "$.entries")).isEqualTo(2);
        assertThat(this.<Integer>path(stats, "$.cards")).isEqualTo(2);
        assertThat(this.<Integer>path(stats, "$.notes")).isZero();
        assertThat(this.<Integer>path(stats, "$.images")).isZero();
        assertThat(this.<Integer>path(stats, "$.daily.length()")).isEqualTo(30);
        assertThat(this.<Integer>path(stats, "$.forecast.length()")).isEqualTo(14);
        assertThat(this.<Integer>path(stats, "$.reviewedToday")).isEqualTo(3);
        assertThat(this.<Integer>path(stats, "$.rememberedToday")).isEqualTo(1);
        assertThat(this.<Integer>path(stats, "$.streakDays")).isEqualTo(1);
        assertThat(this.<String>path(stats, "$.hardest[0].front")).isEqualTo("grazie");
        assertThat(this.<Integer>path(stats, "$.hardest[0].failures")).isEqualTo(2);
        assertThat(this.<Object>path(stats, "$.retention30")).isNull();
        // The last day of the chart is today.
        assertThat(this.<Integer>path(stats, "$.daily[29].reviews")).isEqualTo(3);
    }

    @Test
    void statsAlsoDrawTheCalendarTheAnswersTheHoursTheMemoryAndTheGrowth() throws Exception {
        long a = createEntry("ciao", "hola");
        long b = createEntry("grazie", "gracias");
        review(a, "EASY");
        review(b, "STRUGGLED");
        clock.advance(Duration.ofDays(4));
        review(a, "REMEMBERED");

        String stats = read(getJson("/api/stats").andExpect(status().isOk()));
        assertThat(this.<Integer>path(stats, "$.totalReviews")).isEqualTo(3);
        assertThat(this.<Integer>path(stats, "$.activeDays")).isEqualTo(2);
        assertThat(this.<Integer>path(stats, "$.bestDay")).isEqualTo(2);
        assertThat(this.<Integer>path(stats, "$.longestStreak")).isEqualTo(1);
        assertThat(this.<Integer>path(stats, "$.activity.length()")).isEqualTo(182);
        assertThat(this.<Integer>path(stats, "$.activity[181].reviews")).isEqualTo(1);
        assertThat(this.<Integer>path(stats, "$.answers.EASY")).isEqualTo(1);
        assertThat(this.<Integer>path(stats, "$.answers.STRUGGLED")).isEqualTo(1);
        assertThat(this.<Integer>path(stats, "$.answers.REMEMBERED")).isEqualTo(1);
        assertThat(this.<Integer>path(stats, "$.answers.HARD")).isZero();
        assertThat(this.<Integer>path(stats, "$.byHour.length()")).isEqualTo(24);
        assertThat(this.<Integer>path(stats, "$.byWeekday.length()")).isEqualTo(7);
        assertThat(this.<List<Integer>>path(stats, "$.byHour[*].reviews").stream().mapToInt(Integer::intValue).sum()).isEqualTo(3);
        assertThat(this.<List<Integer>>path(stats, "$.byWeekday[*].reviews").stream().mapToInt(Integer::intValue).sum()).isEqualTo(3);
        assertThat(this.<Integer>path(stats, "$.memory.length()")).isEqualTo(7);
        assertThat(this.<List<Integer>>path(stats, "$.memory[*]").stream().mapToInt(Integer::intValue).sum()).isEqualTo(2);
        assertThat(this.<Integer>path(stats, "$.growth.length()")).isEqualTo(60);
        assertThat(this.<Integer>path(stats, "$.growth[0].value")).isZero();
        assertThat(this.<Integer>path(stats, "$.growth[59].value")).isEqualTo(2);
        assertThat(this.<String>path(stats, "$.byKind[0].type")).isEqualTo("CARD");
        assertThat(this.<Integer>path(stats, "$.byKind[0].reviews")).isEqualTo(3);
        assertThat(this.<Integer>path(stats, "$.byKind[0].remembered")).isEqualTo(2);
    }

    @Test
    void streakCountsConsecutiveDaysAndBreaksOnAGap() throws Exception {
        long id = createEntry("ciao", "hola");
        review(id, "REMEMBERED");
        for (int day = 0; day < 3; day++) {
            clock.advance(Duration.ofDays(1));
            review(id, "REMEMBERED");
        }
        getJson("/api/stats").andExpect(jsonPath("$.streakDays").value(4));
        clock.advance(Duration.ofDays(3));
        getJson("/api/stats").andExpect(jsonPath("$.streakDays").value(0));
    }

    @Test
    void retentionMeasuresReviewsOfGraduatedCards() throws Exception {
        long id = createEntry("ciao", "hola");
        review(id, "REMEMBERED");
        clock.advance(Duration.ofDays(4));
        review(id, "REMEMBERED");
        getJson("/api/stats").andExpect(jsonPath("$.retention30").value(1.0));
    }

    // --- export and API docs ----------------------------------------------------------------------

    @Test
    void exportProducesACsvThatCanBeImportedAgain() throws Exception {
        createEntry("ciao", "hola");
        createEntry("dire \"basta\"", "decir basta, ya");

        String csv = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/export.csv"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("simplelingo.csv")))
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertThat(csv).startsWith("\uFEFFfront,back,language,tags,type,state,reviews,failures\n");
        assertThat(csv).contains("\"ciao\",\"hola\",it,\"\",CARD,NEW,0,0");
        assertThat(csv).contains("\"dire \"\"basta\"\"\",\"decir basta, ya\"");

        String body = "{\"filename\":\"simplelingo.csv\",\"text\":" + new tools.jackson.databind.json.JsonMapper().writeValueAsString(csv) + "}";
        postJson("/api/import/preview", body)
                .andExpect(jsonPath("$.format").value("CSV"))
                .andExpect(jsonPath("$.rows.length()").value(2))
                .andExpect(jsonPath("$.duplicateCount").value(2));
    }

    @Test
    void openApiDocumentDescribesTheWholeApi() throws Exception {
        String doc = read(getJson("/v3/api-docs").andExpect(status().isOk()));
        assertThat(this.<String>path(doc, "$.openapi")).startsWith("3.");
        assertThat(this.<String>path(doc, "$.info.title")).isEqualTo("SimpleLingo API");
        for (String route : List.of("/api/entries", "/api/entries/{id}", "/api/entries/{id}/move", "/api/entries/{id}/reset",
                "/api/entries/facets", "/api/session", "/api/session/summary", "/api/reviews", "/api/stats",
                "/api/import/preview", "/api/import/commit", "/api/export.csv")) {
            assertThat(this.<Object>path(doc, "$.paths['" + route + "']")).as(route).isNotNull();
        }
        // Pages are not part of the API.
        assertThat(this.<java.util.Map<String, Object>>path(doc, "$.paths").keySet()).allMatch(p -> p.startsWith("/api/"));
        assertThat(this.<String>path(doc, "$.paths['/api/entries'].get.summary")).isEqualTo("List and search entries");
    }

    @Test
    void swaggerUiIsServed() throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/swagger-ui.html"))
                .andExpect(status().is3xxRedirection());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/swagger-ui/index.html"))
                .andExpect(status().isOk());
    }
}
