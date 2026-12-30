package com.simplelingo.profile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.simplelingo.support.IntegrationTest;
import jakarta.servlet.http.Cookie;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

/** The learner's profile and the multi-language behaviour that hangs from it. */
class ProfileIT extends IntegrationTest {

    private void json(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request, String body, int status) throws Exception {
        mvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().is(status));
    }

    private void addLanguage(String code, String level) throws Exception {
        postJson("/api/languages", "{\"code\":\"" + code + "\"" + (level == null ? "" : ",\"level\":\"" + level + "\"") + "}").andExpect(status().isCreated());
    }

    private String entry(String front, String back, String language) throws Exception {
        return read(postJson("/api/entries", "{\"front\":\"" + front + "\",\"back\":\"" + back + "\",\"language\":\"" + language + "\"}").andExpect(status().isCreated()));
    }

    // --- the profile --------------------------------------------------------------------------------------

    @Test
    void theProfileSaysWhoIsLearningWhat() throws Exception {
        getJson("/api/profile")
                .andExpect(jsonPath("$.baseLanguage").value("es"))
                .andExpect(jsonPath("$.uiLanguage").value("es"))
                .andExpect(jsonPath("$.onboarded").value(true))
                .andExpect(jsonPath("$.languages[0].code").value("it"))
                .andExpect(jsonPath("$.supportedUi").isArray());
    }

    @Test
    void theBaseLanguageCanBeAnyKnownLanguage() throws Exception {
        json(put("/api/profile"), "{\"baseLanguage\":\"fr\"}", 200);
        getJson("/api/profile").andExpect(jsonPath("$.baseLanguage").value("fr"));
        json(put("/api/profile"), "{\"baseLanguage\":\"ES-es\"}", 200);
        getJson("/api/profile").andExpect(jsonPath("$.baseLanguage").value("es"));
    }

    @Test
    void anUnknownLanguageIsRejectedInTheLearnersLanguage() throws Exception {
        mvc.perform(put("/api/profile").contentType(MediaType.APPLICATION_JSON).content("{\"baseLanguage\":\"xx\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value("urn:simplelingo:problem:unknown-language"))
                .andExpect(jsonPath("$.detail").value("Idioma desconocido: xx"));
    }

    @Test
    void theInterfaceFollowsTheBaseLanguageAndFallsBackToEnglish() throws Exception {
        json(put("/api/profile"), "{\"baseLanguage\":\"en\"}", 200);
        getJson("/api/profile").andExpect(jsonPath("$.uiLanguage").value("en"));
        assertThat(mvc.perform(get("/entries")).andReturn().getResponse().getContentAsString()).contains("<html lang=\"en\"", "Vocabulary");

        // Japanese has no translation yet: the app speaks English, but translations still go into Japanese
        json(put("/api/profile"), "{\"baseLanguage\":\"ja\"}", 200);
        getJson("/api/profile").andExpect(jsonPath("$.uiLanguage").value("en")).andExpect(jsonPath("$.baseLanguage").value("ja"));
        assertThat(mvc.perform(get("/entries")).andReturn().getResponse().getContentAsString()).contains("<html lang=\"en\"");
    }

    @Test
    void theInterfaceSpeaksSixLanguagesAndEachOneIsUsedWhenItIsTheLearnersOwn() throws Exception {
        getJson("/api/profile").andExpect(jsonPath("$.supportedUi", org.hamcrest.Matchers.containsInAnyOrder("de", "en", "es", "fr", "it", "pt")));
        java.util.Map<String, String> home = java.util.Map.of("es", "Hoy", "en", "Today", "it", "Oggi", "de", "Heute", "pt", "Hoje", "fr", "Aujourd'hui");
        for (var language : home.entrySet()) {
            json(put("/api/profile"), "{\"baseLanguage\":\"" + language.getKey() + "\"}", 200);
            getJson("/api/profile").andExpect(jsonPath("$.uiLanguage").value(language.getKey()));
            getJson("/api/ui/bundle").andExpect(jsonPath("$.locale").value(language.getKey())).andExpect(jsonPath("$.messages['nav.home']").value(language.getValue()));
            assertThat(mvc.perform(get("/entries")).andReturn().getResponse().getContentAsString())
                    .contains("<html lang=\"" + language.getKey() + "\"", "\"nav.home\":\"" + language.getValue() + "\"");
        }
    }

    @Test
    void theServerSpeaksEachLanguageToo() throws Exception {
        createEntry("ciao", "hola");
        java.util.Map<String, String> notification = java.util.Map.of("it", "Hai 1 scheda. Pochi minuti e hai finito.", "de", "Du hast 1 Karte. Ein paar Minuten und du bist fertig.",
                "pt", "Tens 1 cartão. Uns minutos e está feito.", "fr", "Tu as 1 carte. Quelques minutes et c'est fini.");
        for (var language : notification.entrySet()) {
            json(put("/api/profile"), "{\"baseLanguage\":\"" + language.getKey() + "\"}", 200);
            getJson("/api/session/notification").andExpect(jsonPath("$.body").value(language.getValue()));
        }
        // and the errors the API returns
        json(put("/api/profile"), "{\"baseLanguage\":\"de\"}", 200);
        postJson("/api/entries", json("front", "ciao", "back", "hola")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Den Eintrag \"ciao\" = \"hola\" gibt es schon"));
    }

    @Test
    void errorsAreWrittenInTheLearnersLanguage() throws Exception {
        json(put("/api/profile"), "{\"baseLanguage\":\"en\"}", 200);
        postJson("/api/entries", "{\"front\":\"\",\"back\":\"\"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Invalid data"))
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.startsWith("Missing or invalid")));
        createEntry("ciao", "hola");
        postJson("/api/entries", "{\"front\":\"ciao\",\"back\":\"hola\"}").andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("The entry \"ciao\" = \"hola\" already exists"));
    }

    // --- languages and levels ----------------------------------------------------------------------------------

    @Test
    void languagesCanBeAddedWithALevelAndChangedLater() throws Exception {
        addLanguage("fr", "B2");
        getJson("/api/languages").andExpect(jsonPath("$.length()").value(2)).andExpect(jsonPath("$[1].code").value("fr")).andExpect(jsonPath("$[1].level").value("B2"));

        json(patch("/api/languages/fr"), "{\"level\":\"C1\"}", 200);
        getJson("/api/languages").andExpect(jsonPath("$[1].level").value("C1"));
        json(patch("/api/languages/fr"), "{}", 200);
        getJson("/api/languages").andExpect(jsonPath("$[1].level").doesNotExist());
        json(patch("/api/languages/de"), "{\"level\":\"A1\"}", 404);
    }

    @Test
    void addingTheSameLanguageTwiceJustUpdatesItsLevel() throws Exception {
        addLanguage("fr", "A1");
        addLanguage("FR", "B1");
        getJson("/api/languages").andExpect(jsonPath("$.length()").value(2)).andExpect(jsonPath("$[1].level").value("B1"));
    }

    @Test
    void aLanguageWithEntriesCannotBeRemovedButAnEmptyOneCan() throws Exception {
        addLanguage("fr", null);
        entry("bonjour", "hola", "fr");
        mvc.perform(delete("/api/languages/fr")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("No se puede quitar fr: tiene 1 entradas"));
        addLanguage("de", null);
        mvc.perform(delete("/api/languages/de")).andExpect(status().isNoContent());
        getJson("/api/languages").andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void theCatalogOffersEveryIsoLanguage() throws Exception {
        List<String> codes = path(read(getJson("/api/languages/catalog")), "$");
        assertThat(codes).contains("it", "es", "en", "fr", "de", "pt", "ja", "zh", "ar", "eu", "ca").hasSizeGreaterThan(150);
    }

    @Test
    void languageCodesAreNormalised() {
        assertThat(LanguageCatalog.normalize(" IT ")).isEqualTo("it");
        assertThat(LanguageCatalog.normalize("pt-BR")).isEqualTo("pt");
        assertThat(LanguageCatalog.normalize("xx")).isNull();
        assertThat(LanguageCatalog.normalize(null)).isNull();
    }

    @Test
    void levelsAreOrderedAndTheNextOneSaturates() {
        assertThat(Level.A2.atMost(Level.B1)).isTrue();
        assertThat(Level.C1.atMost(Level.B2)).isFalse();
        assertThat(Level.A1.next()).isEqualTo(Level.A2);
        assertThat(Level.C2.next()).isEqualTo(Level.C2);
    }

    // --- entries belong to a language -------------------------------------------------------------------------------

    @Test
    void entriesGoToTheLanguageTheyAreSentInOrToTheFirstStudied() throws Exception {
        addLanguage("fr", null);
        entry("bonjour", "hola", "fr");
        createEntry("ciao", "hola");
        assertThat(this.<List<String>>path(read(getJson("/api/entries")), "$[?(@.front=='bonjour')].language")).containsExactly("fr");
        assertThat(this.<List<String>>path(read(getJson("/api/entries")), "$[?(@.front=='ciao')].language")).containsExactly("it");
    }

    @Test
    void sendingANewValidLanguageRegistersItOnTheSpot() throws Exception {
        entry("hallo", "hola", "de");
        getJson("/api/languages").andExpect(jsonPath("$[?(@.code=='de')]").isNotEmpty());
    }

    @Test
    void withoutAnyStudyLanguageAnEntryAsksForOne() throws Exception {
        jdbc.update("DELETE FROM study_language");
        postJson("/api/entries", "{\"front\":\"ciao\",\"back\":\"hola\"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value("urn:simplelingo:problem:no-study-language"));
    }

    @Test
    void theSameTextCanExistInTwoLanguages() throws Exception {
        addLanguage("pt", null);
        entry("casa", "hogar", "it");
        entry("casa", "hogar", "pt");
        getJson("/api/entries").andExpect(jsonPath("$.length()").value(2));
        postJson("/api/entries", "{\"front\":\"casa\",\"back\":\"hogar\",\"language\":\"pt\"}").andExpect(status().isConflict());
    }

    @Test
    void listsFacetsAndSessionsCanBeNarrowedToOneLanguage() throws Exception {
        addLanguage("fr", null);
        entry("bonjour", "hola", "fr");
        entry("merci", "gracias", "fr");
        createEntry("ciao", "hola");

        assertThat(this.<List<String>>path(read(getJson("/api/entries?language=fr")), "$[*].front")).containsExactlyInAnyOrder("bonjour", "merci");
        getJson("/api/entries/facets?language=it").andExpect(jsonPath("$.all").value(1));
        getJson("/api/entries/facets").andExpect(jsonPath("$.all").value(3));

        getJson("/api/session?language=fr").andExpect(jsonPath("$.length()").value(2)).andExpect(jsonPath("$[0].language").value("fr"));
        getJson("/api/session/summary?language=it").andExpect(jsonPath("$.pending").value(1));
        getJson("/api/session/summary").andExpect(jsonPath("$.pending").value(3));
        getJson("/api/session?mode=PRACTICE&language=it").andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void anEntryCanBeMovedToAnotherLanguage() throws Exception {
        addLanguage("fr", null);
        long id = createEntry("bonjour", "hola");
        json(patch("/api/entries/" + id), "{\"language\":\"fr\"}", 200);
        getJson("/api/entries?language=fr").andExpect(jsonPath("$.length()").value(1));
        // moving onto an existing identical entry is refused
        entry("salut", "hola", "fr");
        long other = createEntry("salut", "hola");
        json(patch("/api/entries/" + other), "{\"language\":\"fr\"}", 409);
    }

    @Test
    void importsGoToTheChosenLanguage() throws Exception {
        addLanguage("de", null);
        postJson("/api/import/commit", "{\"rows\":[{\"front\":\"Haus\",\"back\":\"casa\"}],\"language\":\"de\"}").andExpect(status().isOk());
        getJson("/api/entries?language=de").andExpect(jsonPath("$[0].front").value("Haus"));
        postJson("/api/import/preview", "{\"text\":\"Haus | casa\",\"language\":\"de\"}")
                .andExpect(jsonPath("$.duplicateCount").value(1));
        postJson("/api/import/preview", "{\"text\":\"Haus | casa\"}").andExpect(jsonPath("$.duplicateCount").value(0));
    }

    // --- pages ----------------------------------------------------------------------------------------------------------------

    @Test
    void theLandingIsForWhoHasNothingToStudyAndTodayForWhoIsLearning() throws Exception {
        mvc.perform(get("/")).andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("<title>Hoy · SimpleLingo</title>")));
        jdbc.update("DELETE FROM study_language");
        mvc.perform(get("/")).andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("<title>Aprende idiomas con tus palabras · SimpleLingo</title>")));
        jdbc.update("INSERT INTO study_language (code, level, position, created_at) VALUES ('it', NULL, 1, now())");
        mvc.perform(get("/")).andExpect(content().string(org.hamcrest.Matchers.containsString("<title>Hoy · SimpleLingo</title>")));
        mvc.perform(get("/landing")).andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("<title>Aprende idiomas con tus palabras · SimpleLingo</title>")));
    }

    @Test
    void aLearnerWhoHasNotFinishedTheWelcomeSeesTheLandingAndCannotStartAReview() throws Exception {
        jdbc.update("UPDATE profile SET onboarded = FALSE");
        mvc.perform(get("/")).andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("<title>Aprende idiomas con tus palabras · SimpleLingo</title>")));
        mvc.perform(get("/session")).andExpect(status().is3xxRedirection()).andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl("/"));
        mvc.perform(get("/welcome")).andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("<title>Bienvenida · SimpleLingo</title>")));
    }

    @Test
    void settingsAndWelcomeAlwaysRender() throws Exception {
        mvc.perform(get("/settings")).andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("<title>Ajustes · SimpleLingo</title>")));
        mvc.perform(get("/welcome")).andExpect(status().isOk());
    }

    @Test
    void theLanguageInFocusComesFromACookieAndOnlyIfItIsStudied() throws Exception {
        addLanguage("fr", null);
        entry("bonjour", "hola", "fr");
        createEntry("ciao", "hola");
        String focused = mvc.perform(get("/").cookie(new Cookie("sl_scope", "fr"))).andReturn().getResponse().getContentAsString();
        assertThat(focused).contains("\"scope\":\"fr\"");
        String bogus = mvc.perform(get("/").cookie(new Cookie("sl_scope", "zz"))).andReturn().getResponse().getContentAsString();
        assertThat(bogus).contains("\"scope\":null");
    }

    @Test
    void theEmbeddedContextDescribesTheLearnerWithoutServerOnlyMessages() throws Exception {
        String html = mvc.perform(get("/entries")).andReturn().getResponse().getContentAsString();
        assertThat(html).contains("id=\"app-context\"", "\"base\":\"es\"", "id=\"i18n-bundle\"", "\"nav.home\":\"Hoy\"");
        assertThat(html).doesNotContain("\"error.duplicate\"", "\"notification.title\"");
    }

    // --- erasing everything -----------------------------------------------------------------------------------

    @Test
    void erasingNeedsAnExplicitConfirmation() throws Exception {
        createEntry("ciao", "hola");
        mvc.perform(delete("/api/data")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Esta acción borra todo para siempre: hay que confirmarla."));
        mvc.perform(delete("/api/data").param("confirm", "false")).andExpect(status().isBadRequest());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM entry", Integer.class)).isEqualTo(1);
    }

    @Test
    void erasingDeletesEverythingAndBringsTheWelcomeBack() throws Exception {
        addLanguage("fr", "B1");
        long id = createEntry("ciao", "hola");
        entry("bonjour", "hola", "fr");
        postJson("/api/reviews", "{\"entryId\":" + id + ",\"result\":\"REMEMBERED\"}").andExpect(status().isOk());
        jdbc.update("INSERT INTO entry_image (entry_id, content_type, data, thumb_type, thumbnail, size_bytes, sha256) VALUES (?, 'image/png', ?, 'image/png', ?, ?, ?)",
                id, PNG, PNG, PNG.length, "0".repeat(64));
        json(put("/api/profile"), "{\"baseLanguage\":\"fr\"}", 200);

        mvc.perform(delete("/api/data").param("confirm", "true")).andExpect(status().isNoContent());

        for (String table : List.of("entry", "review_state", "review_log", "entry_image", "study_language")) {
            assertThat(jdbc.queryForObject("SELECT count(*) FROM " + table, Integer.class)).as(table).isZero();
        }
        getJson("/api/profile").andExpect(jsonPath("$.onboarded").value(false)).andExpect(jsonPath("$.baseLanguage").value("es"))
                .andExpect(jsonPath("$.languages.length()").value(0));
        mvc.perform(get("/")).andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("Aprende idiomas con tus palabras")));
        // and it can all be started again
        addLanguage("de", "A1");
        createEntry("hallo", "hola");
        getJson("/api/entries").andExpect(jsonPath("$.length()").value(1));
    }

    private static final byte[] PNG = java.util.Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAQAAAADCAIAAAA7ljmRAAAAFElEQVR4nGOU64ligAEmBiSAwgEAJfQBCrnsP8kAAAAASUVORK5CYII=");
}
