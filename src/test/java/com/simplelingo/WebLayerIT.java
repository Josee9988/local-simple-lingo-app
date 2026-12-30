package com.simplelingo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.simplelingo.support.IntegrationTest;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

/** Rendered pages, static assets (PWA), error format and operational endpoints. */
class WebLayerIT extends IntegrationTest {

    @Autowired
    private MeterRegistry meters;

    private String page(String url) throws Exception {
        return mvc.perform(get(url))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
                .andReturn().getResponse().getContentAsString();
    }

    // --- pages -------------------------------------------------------------------------------

    @Test
    void everyPageIsTheSameShellWithTheLearnersContextInside() throws Exception {
        for (String url : List.of("/", "/session", "/entries", "/stats", "/import", "/settings", "/offline")) {
            String html = page(url);
            assertThat(html).as(url).contains("<div id=\"root\">", "/app/app.js", "/app/app.css", "\"nav.home\":\"Hoy\"", "\"flag\":\"linear-gradient(");
        }
    }

    @Test
    void theOverviewStartsEmptyAndFollowsWhatIsStudied() throws Exception {
        getJson("/api/overview").andExpect(jsonPath("$.total").value(0)).andExpect(jsonPath("$.pending").value(0)).andExpect(jsonPath("$.failed").value(0));

        createEntry("ciao", "hola");
        createEntry("grazie", "gracias");
        getJson("/api/overview").andExpect(jsonPath("$.total").value(2)).andExpect(jsonPath("$.pending").value(2))
                .andExpect(jsonPath("$.newCards").value(2)).andExpect(jsonPath("$.progress").value(0.0));

        // After studying one card the ring has progress and the failed entry offers practice mode.
        long id = createEntry("scusa", "perdona");
        postJson("/api/reviews", "{\"entryId\":" + id + ",\"result\":\"STRUGGLED\"}").andExpect(status().isOk());
        getJson("/api/overview").andExpect(jsonPath("$.failed").value(1)).andExpect(jsonPath("$.progress").value(org.hamcrest.Matchers.greaterThan(0.0)))
                .andExpect(jsonPath("$.reviewedToday").value(1));
    }

    @Test
    void theOverviewCelebratesWhenEverythingIsDone() throws Exception {
        long id = createEntry("ciao", "hola");
        postJson("/api/reviews", "{\"entryId\":" + id + ",\"result\":\"REMEMBERED\"}").andExpect(status().isOk());
        getJson("/api/overview").andExpect(jsonPath("$.pending").value(0)).andExpect(jsonPath("$.reviewedToday").value(1))
                .andExpect(jsonPath("$.streak").value(1)).andExpect(jsonPath("$.progress").value(1.0));
    }

    @Test
    void whenNothingIsDueTheOverviewSaysWhenTheNextCardComes() throws Exception {
        assertThat(read(getJson("/api/overview"))).doesNotContain("\"nextDueAt\":\"");
        long id = createEntry("ciao", "hola");
        postJson("/api/reviews", "{\"entryId\":" + id + ",\"result\":\"STRUGGLED\"}").andExpect(status().isOk());
        assertThat(read(getJson("/api/overview"))).contains("\"nextDueAt\":\"");
    }

    @Test
    void theOverviewCanBeNarrowedToOneLanguage() throws Exception {
        jdbc.update("INSERT INTO study_language (code, level, position, created_at) VALUES ('fr', NULL, 2, now())");
        createEntry("ciao", "hola");
        postJson("/api/entries", "{\"front\":\"bonjour\",\"back\":\"hola\",\"language\":\"fr\"}").andExpect(status().isCreated());
        getJson("/api/overview").andExpect(jsonPath("$.total").value(2));
        getJson("/api/overview?language=fr").andExpect(jsonPath("$.total").value(1));
    }

    // --- the interface, served to the app ------------------------------------------------------------

    @Test
    void theAppCanFetchTheInterfaceTextsInTheLearnersLanguage() throws Exception {
        getJson("/api/ui/bundle").andExpect(jsonPath("$.locale").value("es")).andExpect(jsonPath("$.messages['nav.home']").value("Hoy"))
                .andExpect(jsonPath("$.messages['page.stats.title']").value("Estadísticas"))
                .andExpect(jsonPath("$.messages['error.duplicate']").doesNotExist());
        mvc.perform(put("/api/profile").contentType(MediaType.APPLICATION_JSON).content("{\"baseLanguage\":\"en\"}")).andExpect(status().isOk());
        getJson("/api/ui/bundle").andExpect(jsonPath("$.locale").value("en")).andExpect(jsonPath("$.messages['nav.home']").value("Today"));
    }

    @Test
    void theFlagFollowsTheLanguageInFocusAndIgnoresOnesThatAreNotStudied() throws Exception {
        assertThat(read(getJson("/api/ui/flag"))).contains("#009246"); // only Italian is studied
        jdbc.update("INSERT INTO study_language (code, level, position, created_at) VALUES ('fr', NULL, 2, now())");
        assertThat(read(getJson("/api/ui/flag?scope=fr"))).contains("#0055a4");
        assertThat(read(getJson("/api/ui/flag"))).contains("#aa151b");      // several, none in focus: the learner's own
        assertThat(read(getJson("/api/ui/flag?scope=de"))).contains("#aa151b"); // not studied: ignored
    }

    // --- the flag bar ---------------------------------------------------------------------------------

    private String flagOf(String url, String scope) throws Exception {
        var request = get(url);
        if (scope != null) request = request.cookie(new jakarta.servlet.http.Cookie("sl_scope", scope));
        String html = mvc.perform(request).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        var bar = java.util.regex.Pattern.compile("\"flag\":\"([^\"]*)\"").matcher(html);
        assertThat(bar.find()).as("flag in " + url).isTrue();
        return bar.group(1);
    }

    @Test
    void theBarOnTopWearsTheFlagOfTheLanguageBeingStudied() throws Exception {
        assertThat(flagOf("/entries", null)).contains("#009246", "#ce2b37"); // only Italian is studied
        jdbc.update("INSERT INTO study_language (code, level, position, created_at) VALUES ('fr', NULL, 2, now())");
        assertThat(flagOf("/entries", "fr")).contains("#0055a4", "#ef4135");     // French in focus
        assertThat(flagOf("/entries", "it")).contains("#009246");                // Italian in focus
        assertThat(flagOf("/entries", null)).contains("#aa151b", "#f1bf00");     // several, none in focus: the learner's own (Spanish)
        assertThat(flagOf("/entries", "xx")).contains("#aa151b");                // a focus that means nothing is ignored
        assertThat(flagOf("/offline", null)).contains("#aa151b");
    }

    @Test
    void whenNoColoursAreKnownTheBarFallsBackToSpain() throws Exception {
        jdbc.update("UPDATE profile SET base_language = 'xx'");
        jdbc.update("DELETE FROM study_language");
        jdbc.update("INSERT INTO study_language (code, level, position, created_at) VALUES ('yy', NULL, 1, now())");
        assertThat(flagOf("/stats", null)).contains("#aa151b", "#f1bf00");
    }

    // --- static assets: PWA ------------------------------------------------------------------------

    @Test
    void theAppIsInstallable() throws Exception {
        var response = mvc.perform(get("/manifest.webmanifest")).andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("application/manifest+json")).andReturn().getResponse();
        String manifest = response.getContentAsString();
        assertThat(this.<String>path(manifest, "$.name")).isEqualTo("SimpleLingo");
        assertThat(this.<String>path(manifest, "$.id")).isEqualTo("/");
        assertThat(this.<String>path(manifest, "$.display")).isEqualTo("standalone");
        assertThat(this.<String>path(manifest, "$.start_url")).startsWith("/session");
        assertThat(this.<String>path(manifest, "$.lang")).isEqualTo("es");
        // Chrome wants a 192 and a 512 icon, and a maskable one drawn with a safe zone, kept apart from the plain ones
        List<String> purposes = this.<List<String>>path(manifest, "$.icons[*].purpose");
        assertThat(purposes).contains("any", "maskable").doesNotContain("any maskable");
        assertThat(this.<List<String>>path(manifest, "$.icons[*].sizes")).contains("192x192", "512x512");
        assertThat(this.<List<String>>path(manifest, "$.screenshots[*].form_factor")).contains("wide", "narrow");
        // every file the manifest points to is really served
        for (String src : this.<List<String>>path(manifest, "$..src")) {
            mvc.perform(get(src)).andExpect(status().isOk());
        }
        for (String url : this.<List<String>>path(manifest, "$.shortcuts[*].url")) {
            assertThat(url).startsWith("/");
        }
        mvc.perform(get("/sw.js")).andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("fetch")));
    }

    @Test
    void theManifestSpeaksTheLearnersLanguage() throws Exception {
        assertThat(this.<List<String>>path(read(mvc.perform(get("/manifest.webmanifest"))), "$.shortcuts[*].name")).contains("Repasar ahora");
        mvc.perform(put("/api/profile").contentType("application/json").content("{\"baseLanguage\":\"en\"}")).andExpect(status().isOk());
        String english = read(mvc.perform(get("/manifest.webmanifest")));
        assertThat(this.<String>path(english, "$.lang")).isEqualTo("en");
        assertThat(this.<List<String>>path(english, "$.shortcuts[*].name")).contains("Review now");
        assertThat(this.<String>path(english, "$.description")).startsWith("Vocabulary");
    }

    @Test
    void theServiceWorkerOnlyPrecachesFilesThatExist() throws Exception {
        String worker = read(mvc.perform(get("/sw.js")));
        var shell = java.util.regex.Pattern.compile("const SHELL = \\[(.*?)\\];", java.util.regex.Pattern.DOTALL).matcher(worker);
        assertThat(shell.find()).isTrue();
        var files = java.util.regex.Pattern.compile("'(/[^']*)'").matcher(shell.group(1));
        int count = 0;
        while (files.find()) {
            // addAll() fails as a whole if any one request fails, which would leave the app without a worker
            mvc.perform(get(files.group(1))).andExpect(status().isOk());
            count++;
        }
        assertThat(count).isGreaterThanOrEqualTo(4); // the offline page is referenced by name
        mvc.perform(get("/offline")).andExpect(status().isOk());
    }

    @Test
    void theOfflinePageNeedsNoDataAndIsTranslated() throws Exception {
        assertThat(page("/offline")).contains("<title>Sin conexión · SimpleLingo</title>");
    }

    @Test
    void theWebAppBundleAndItsStylesAreServedWithFixedNames() throws Exception {
        assertThat(read(mvc.perform(get("/app/app.js")).andExpect(status().isOk())).length()).as("the whole app is in this file").isGreaterThan(100_000);
        mvc.perform(get("/app/app.css")).andExpect(status().isOk());
    }

    // --- errors as RFC 9457 problem details ----------------------------------------------------------

    @Test
    void duplicateEntriesAreReportedAsAProblemDetail() throws Exception {
        createEntry("ciao", "hola");
        postJson("/api/entries", json("front", "CIAO", "back", "Hola"))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.type").value("urn:simplelingo:problem:duplicate-entry"))
                .andExpect(jsonPath("$.title").value("Entrada duplicada"))
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("CIAO")));
    }

    @Test
    void unknownEntriesAre404ProblemDetails() throws Exception {
        mvc.perform(delete("/api/entries/424242"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.type").value("urn:simplelingo:problem:entry-not-found"));
    }

    @Test
    void malformedJsonIsABadRequest() throws Exception {
        postJson("/api/entries", "{not json")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value("urn:simplelingo:problem:malformed-body"));
    }

    @Test
    void validationErrorsNameTheOffendingFields() throws Exception {
        postJson("/api/entries", "{\"front\":\"\",\"back\":\"\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value("urn:simplelingo:problem:validation-failed"))
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.allOf(
                        org.hamcrest.Matchers.containsString("front"), org.hamcrest.Matchers.containsString("back"))));
        postJson("/api/reviews", "{}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("entryId")));
    }

    @Test
    void textsThatAreTooLongAreRejected() throws Exception {
        postJson("/api/entries", json("front", "x".repeat(2001), "back", "y"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("2000")));
    }

    @Test
    void unknownEnumValuesInQueriesAreBadRequests() throws Exception {
        mvc.perform(get("/api/entries?filter=BOGUS")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/session?mode=NOPE")).andExpect(status().isBadRequest());
    }

    @Test
    void unsupportedMethodsAre405() throws Exception {
        mvc.perform(put("/api/entries")).andExpect(status().isMethodNotAllowed());
    }

    // --- sessions edge cases ------------------------------------------------------------------------

    @Test
    void sessionSizeIsClampedToASaneRange() throws Exception {
        for (int i = 0; i < 3; i++) {
            createEntry("parola" + i, "palabra" + i);
        }
        getJson("/api/session?size=0").andExpect(jsonPath("$.length()").value(1));
        getJson("/api/session?size=-5").andExpect(jsonPath("$.length()").value(1));
        getJson("/api/session?size=999").andExpect(jsonPath("$.length()").value(3));
    }

    // --- operations ------------------------------------------------------------------------------------

    @Test
    void healthAndPrometheusAreExposed() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UP"));
        long id = createEntry("ciao", "hola");
        postJson("/api/reviews", "{\"entryId\":" + id + ",\"result\":\"REMEMBERED\"}").andExpect(status().isOk());
        String metrics = mvc.perform(get("/actuator/prometheus")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(metrics).contains("simplelingo_reviews_total", "result=\"REMEMBERED\"", "exercise=\"CHECKBOX\"", "direction=\"FORWARD\"");
    }

    @Test
    void everyReviewIsCountedByResultExerciseAndDirection() throws Exception {
        double before = meters.counter("simplelingo.reviews", "result", "STRUGGLED", "exercise", "CHECKBOX", "direction", "FORWARD").count();
        long id = createEntry("ciao", "hola");
        postJson("/api/reviews", "{\"entryId\":" + id + ",\"result\":\"STRUGGLED\"}").andExpect(status().isOk());
        double after = meters.counter("simplelingo.reviews", "result", "STRUGGLED", "exercise", "CHECKBOX", "direction", "FORWARD").count();
        assertThat(after - before).isEqualTo(1.0);
    }

    @Test
    void theApiAdvertisesItselfInSwagger() throws Exception {
        mvc.perform(get("/v3/api-docs.yaml")).andExpect(status().isOk());
    }
}
