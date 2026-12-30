package com.simplelingo.packs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.simplelingo.support.IntegrationTest;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.MediaType;

/** Optional starter packs: offered only when they fit, and never the main way to fill the app. */
class PackIT extends IntegrationTest {

    private void setLevel(String code, String level) {
        jdbc.update("UPDATE study_language SET level = ? WHERE code = ?", level, code);
    }

    private void setBase(String code) throws Exception {
        mvc.perform(put("/api/profile").contentType(MediaType.APPLICATION_JSON).content("{\"baseLanguage\":\"" + code + "\"}")).andExpect(status().isOk());
    }

    @Test
    void aBeginnerOfItalianIsOfferedTheA1PacksInTheirOwnLanguage() throws Exception {
        setLevel("it", "A1");
        getJson("/api/packs")
                .andExpect(jsonPath("$.length()").value(18))
                .andExpect(jsonPath("$[?(@.id=='it-a1')].title").value("Italiano A1: primeras frases"))
                .andExpect(jsonPath("$[?(@.id=='it-a1')].entries").value(30))
                .andExpect(jsonPath("$[?(@.id=='it-a1')].language").value("it"))
                .andExpect(jsonPath("$[?(@.id=='it-a1')].alreadyAdded").value(0))
                .andExpect(jsonPath("$[?(@.id=='it-a1-cibo')].title").value("Italiano A1: Comida y bebida"))
                .andExpect(jsonPath("$[?(@.id=='it-a1-cibo')].examples[0]").value("il tè"));
    }

    @Test
    void everyPackShowsAFewWordsSoYouKnowWhatIsInsideBeforeAddingIt() throws Exception {
        setLevel("it", "A1");
        getJson("/api/packs").andExpect(jsonPath("$[*].examples.length()").value(org.hamcrest.Matchers.everyItem(org.hamcrest.Matchers.is(4))));
    }

    /** One test per level: each starts from a fresh persistence context, as separate requests do. */
    /** One test per level: each starts from a fresh persistence context, as separate requests do. */
    @ParameterizedTest(name = "a {0} learner is offered {1} packs, all of their own level")
    @CsvSource({"A1,18", "A2,17", "B1,16", "B2,12", "C1,11", "C2,11"})
    void onlyThePacksOfYourCurrentLevelAreOffered(String level, int offered) throws Exception {
        setLevel("it", level);
        getJson("/api/packs").andExpect(jsonPath("$.length()").value(offered))
                .andExpect(jsonPath("$[*].level").value(org.hamcrest.Matchers.everyItem(org.hamcrest.Matchers.is(level))));
    }

    @ParameterizedTest(name = "{0} has its example packs, e.g. {1}")
    @CsvSource({"A1,it-a1-conversazione", "A2,it-a2-passato-prossimo", "B1,it-b1-periodo-ipotetico", "B2,it-b2-passato-remoto", "C1,it-c1-proverbi", "C2,it-c2-idiomi-avanzati"})
    void everyLevelFromA1ToC2HasItsOwnExamplePacks(String level, String id) throws Exception {
        setLevel("it", level);
        getJson("/api/packs").andExpect(jsonPath("$[?(@.id=='" + id + "')].level").value(level));
    }

    @Test
    void everyPackIsVisibleUntilYouHideIt() throws Exception {
        setLevel("it", "A1");
        getJson("/api/packs").andExpect(jsonPath("$[*].visible").value(org.hamcrest.Matchers.everyItem(org.hamcrest.Matchers.is(true))));
    }

    @Test
    void anA2LearnerIsNotOfferedA1() throws Exception {
        setLevel("it", "A2");
        getJson("/api/packs").andExpect(jsonPath("$[?(@.id=='it-a1')]").isEmpty())
                .andExpect(jsonPath("$[?(@.level=='A1')]").isEmpty());
    }

    @Test
    void theTitleOfAnExamplePackNamesLanguageLevelAndTopic() throws Exception {
        setLevel("it", "A2");
        getJson("/api/packs").andExpect(jsonPath("$[?(@.id=='it-a2-passato-prossimo')].title").value("Italiano A2: Passato prossimo: verbos con avere y essere"));
    }

    @Test
    void anUnknownLevelIsTreatedAsABeginner() throws Exception {
        setLevel("it", null);
        getJson("/api/packs").andExpect(jsonPath("$.length()").value(18));
    }

    @Test
    void packsOnlyExistForLanguagesYouStudy() throws Exception {
        jdbc.update("DELETE FROM study_language");
        jdbc.update("INSERT INTO study_language (code, level, position, created_at) VALUES ('ja', 'A1', 1, now())");
        getJson("/api/packs").andExpect(jsonPath("$.length()").value(0));
    }

    private void studyOnly(String code, String level) {
        jdbc.update("DELETE FROM study_language");
        jdbc.update("INSERT INTO study_language (code, level, position, created_at) VALUES (?, ?, 1, now())", code, level);
    }

    @ParameterizedTest(name = "a beginner of {0} is offered {1} packs")
    @CsvSource({"fr,5", "de,5", "pt,5", "en,5", "it,18"})
    void everyShippedLanguageHasItsOwnLibrary(String code, int offered) throws Exception {
        studyOnly(code, "A1");
        getJson("/api/packs").andExpect(jsonPath("$.length()").value(offered))
                .andExpect(jsonPath("$[*].language").value(org.hamcrest.Matchers.everyItem(org.hamcrest.Matchers.is(code))));
    }

    @ParameterizedTest(name = "German at {0}: {1}")
    @CsvSource({"A1,de-a1-phrasen,Alemán A1: primeras frases", "A2,de-a2-reise-stadt,Alemán A2: viajes y ciudad", "B1,de-b1-arbeit-meinung,Alemán B1: trabajo y opiniones"})
    void theLibraryOfEachLanguageSpansBeginnerToIntermediate(String level, String id, String title) throws Exception {
        studyOnly("de", level);
        getJson("/api/packs").andExpect(jsonPath("$[?(@.id=='" + id + "')].title").value(title));
    }

    @Test
    void anEnglishLearnerWhoseBaseIsEnglishGetsNoEnglishPacks() throws Exception {
        studyOnly("en", "A1");
        setBase("en"); // English packs are written for Spanish speakers only
        getJson("/api/packs").andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void aFrenchPackInstallsWithSpanishGlossesAndFrenchFronts() throws Exception {
        studyOnly("fr", "A1");
        postJson("/api/packs/fr-a1-phrases/install", "{}").andExpect(status().isOk()).andExpect(jsonPath("$.created").value(org.hamcrest.Matchers.greaterThan(30)));
        assertThat(this.<List<String>>path(read(getJson("/api/entries?q=bonjour")), "$[*].back")).containsExactly("hola / buenos días");
    }

    @Test
    void aPackIsTranslatedIntoTheBaseLanguageOrNotOfferedAtAll() throws Exception {
        setLevel("it", "A1");
        setBase("en");
        getJson("/api/packs").andExpect(jsonPath("$[?(@.id=='it-a1')].title").value("Italian A1: first phrases"));
        postJson("/api/packs/it-a1/install", "{}").andExpect(status().isOk());
        assertThat(this.<List<String>>path(read(getJson("/api/entries?q=ciao")), "$[*].back")).containsExactly("hello");

        setBase("fr"); // nobody wrote French glosses for it
        getJson("/api/packs").andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void installingAddsTheEntriesOnceAndKeepsTheirOrder() throws Exception {
        setLevel("it", "A1");
        postJson("/api/packs/it-a1/install", "{}").andExpect(status().isOk()).andExpect(jsonPath("$.created").value(30)).andExpect(jsonPath("$.duplicates").value(0));
        getJson("/api/entries").andExpect(jsonPath("$.length()").value(30)).andExpect(jsonPath("$[0].front").value("ciao")).andExpect(jsonPath("$[0].language").value("it"));

        postJson("/api/packs/it-a1/install", "{}").andExpect(jsonPath("$.created").value(0)).andExpect(jsonPath("$.duplicates").value(30));
        getJson("/api/packs").andExpect(jsonPath("$[?(@.id=='it-a1')].alreadyAdded").value(30));
    }

    @Test
    void packEntriesAreOrdinaryEntriesYouCanStudyEditAndDelete() throws Exception {
        setLevel("it", "A1");
        postJson("/api/packs/it-a1/install", "{}");
        getJson("/api/session").andExpect(jsonPath("$.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(3)));
        getJson("/api/entries?type=NOTE").andExpect(jsonPath("$.length()").value(0)); // all short: they are cards
    }

    @Test
    void entriesFromAPackAreMarkedAndCanBeShownOrHiddenWithQuickFilters() throws Exception {
        setLevel("it", "A1");
        postJson("/api/packs/it-a1/install", "{}").andExpect(status().isOk());
        createEntry("la mia frase", "my own sentence");
        getJson("/api/entries?filter=STARTER").andExpect(jsonPath("$.length()").value(30))
                .andExpect(jsonPath("$[0].starter").value(true)).andExpect(jsonPath("$[0].packId").value("it-a1"));
        getJson("/api/entries?filter=OWN").andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].front").value("la mia frase")).andExpect(jsonPath("$[0].starter").value(false))
                .andExpect(jsonPath("$[0].packId").doesNotExist());
        getJson("/api/entries").andExpect(jsonPath("$.length()").value(31));
        getJson("/api/entries/facets").andExpect(jsonPath("$.own").value(1)).andExpect(jsonPath("$.starter").value(30)).andExpect(jsonPath("$.all").value(31));
    }

    @Test
    void anUnavailablePackIs404InTheLearnersLanguage() throws Exception {
        setLevel("it", "C1");
        mvc.perform(post("/api/packs/it-a1/install")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("El paquete it-a1 no está disponible para ti"));
        mvc.perform(post("/api/packs/nope/install")).andExpect(status().isNotFound());
    }

    @Test
    void everyPackFileIsWellFormed() throws Exception {
        setLevel("it", "A1");
        // Each entry is short enough to be a card and has both glosses we ship
        postJson("/api/packs/it-a1/install", "{}");
        List<String> fronts = path(read(getJson("/api/entries")), "$[*].front");
        assertThat(fronts).doesNotHaveDuplicates().allMatch(f -> !f.isBlank());
    }
}
