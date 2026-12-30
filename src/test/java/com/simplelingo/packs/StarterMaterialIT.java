package com.simplelingo.packs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.simplelingo.review.ReviewStateRepository;
import com.simplelingo.review.domain.CardState;
import com.simplelingo.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;

/** The starter material is on by default: it follows the learner's language and level, can be hidden, and never replaces their own notes. */
@TestPropertySource(properties = "simplelingo.packs.auto-install=true")
class StarterMaterialIT extends IntegrationTest {

    @Autowired
    private PackService packs;

    @Autowired
    private ReviewStateRepository states;

    private void level(String level) throws Exception {
        mvc.perform(patch("/api/languages/it").contentType(MediaType.APPLICATION_JSON).content("{\"level\":\"" + level + "\"}")).andExpect(status().isOk());
    }

    private void starter(boolean on) throws Exception {
        mvc.perform(put("/api/profile").contentType(MediaType.APPLICATION_JSON).content("{\"starterMaterial\":" + on + "}")).andExpect(status().isOk());
    }

    private int count(String sql) {
        return jdbc.queryForObject(sql, Integer.class);
    }

    @Test
    void sayingYourLevelAddsTheMaterialOfThatLevelByItself() throws Exception {
        level("A2");
        assertThat(count("SELECT count(*) FROM entry WHERE pack_id LIKE 'it-a2-%'")).isGreaterThan(500);
        assertThat(count("SELECT count(*) FROM entry WHERE pack_id NOT LIKE 'it-a2-%'")).isZero();
        assertThat(count("SELECT count(*) FROM entry WHERE pack_id IS NULL")).isZero();
        assertThat(count("SELECT count(*) FROM installed_pack WHERE pack_id LIKE 'it-a2-%'")).isEqualTo(17);
    }

    @Test
    void movingUpAddsTheNextLevelAndKeepsEverythingYouHad() throws Exception {
        level("A2");
        int before = count("SELECT count(*) FROM entry");
        level("B1");
        assertThat(count("SELECT count(*) FROM entry WHERE pack_id LIKE 'it-a2-%'")).isEqualTo(before); // untouched
        assertThat(count("SELECT count(*) FROM entry WHERE pack_id LIKE 'it-b1-%'")).isGreaterThan(450);
        getJson("/api/packs").andExpect(jsonPath("$[*].level").value(org.hamcrest.Matchers.everyItem(org.hamcrest.Matchers.is("B1"))));
        assertThat(count("SELECT count(*) FROM review_state WHERE suspended")).isZero();
    }

    @Test
    void movingDownAddsTheEasierMaterialOnceAndKeepsWhatYouHad() throws Exception {
        level("B1");
        int b1 = count("SELECT count(*) FROM entry WHERE pack_id LIKE 'it-b1-%'");
        level("A2");
        assertThat(count("SELECT count(*) FROM entry WHERE pack_id LIKE 'it-b1-%'")).isEqualTo(b1); // kept
        assertThat(count("SELECT count(*) FROM entry WHERE pack_id LIKE 'it-a2-%'")).isGreaterThan(500);
        getJson("/api/packs").andExpect(jsonPath("$.length()").value(17))
                .andExpect(jsonPath("$[*].level").value(org.hamcrest.Matchers.everyItem(org.hamcrest.Matchers.is("A2"))));
        int a2 = count("SELECT count(*) FROM entry WHERE pack_id LIKE 'it-a2-%'");
        level("B1"); // and back up: nothing is duplicated
        level("A2");
        assertThat(count("SELECT count(*) FROM entry WHERE pack_id LIKE 'it-a2-%'")).isEqualTo(a2);
    }

    @Test
    void clearingOtherLevelsRemovesWhatYouNeverStudiedAndKeepsTheRest() throws Exception {
        level("A2");
        level("B1");
        createEntry("la mia frase", "my own sentence");
        getJson("/api/entries?limit=1").andExpect(status().isOk()); // pending changes are written before plain SQL looks
        int a2 = count("SELECT count(*) FROM entry WHERE pack_id LIKE 'it-a2-%'");
        int b1 = count("SELECT count(*) FROM entry WHERE pack_id LIKE 'it-b1-%'");
        jdbc.update("UPDATE review_state SET reviews = 3 WHERE entry_id IN (SELECT id FROM entry WHERE pack_id LIKE 'it-a2-%' ORDER BY id LIMIT 5)");

        getJson("/api/packs/other-levels").andExpect(jsonPath("$.removable").value(a2 - 5)).andExpect(jsonPath("$.kept").value(5));
        mvc.perform(delete("/api/packs/other-levels")).andExpect(status().isOk())
                .andExpect(jsonPath("$.removed").value(a2 - 5)).andExpect(jsonPath("$.kept").value(5));

        assertThat(count("SELECT count(*) FROM entry WHERE pack_id LIKE 'it-a2-%'")).isEqualTo(5); // studied ones stay
        assertThat(count("SELECT count(*) FROM entry WHERE pack_id LIKE 'it-b1-%'")).isEqualTo(b1); // current level untouched
        assertThat(count("SELECT count(*) FROM entry WHERE pack_id IS NULL")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM installed_pack WHERE pack_id LIKE 'it-a2-%'")).isZero();
        getJson("/api/packs/other-levels").andExpect(jsonPath("$.removable").value(0)).andExpect(jsonPath("$.kept").value(5));

        level("A2"); // coming back to that level brings the rest of its material back, without duplicating what stayed
        assertThat(count("SELECT count(*) FROM entry WHERE pack_id LIKE 'it-a2-%'")).isEqualTo(a2);
    }

    @Test
    void whatYouMadeYoursAndWhatYouHidSurvivesTheClearing() throws Exception {
        level("A2");
        visibility("it-a2-viaggi", false);
        long edited = jdbc.queryForObject("SELECT min(id) FROM entry WHERE pack_id LIKE 'it-a2-%' AND type = 'CARD'", Long.class);
        clock.advance(java.time.Duration.ofMinutes(1));
        mvc.perform(patch("/api/entries/" + edited).contentType(MediaType.APPLICATION_JSON).content("{\"tags\":\"viaje\"}")).andExpect(status().isOk());
        level("B1");
        mvc.perform(delete("/api/packs/other-levels")).andExpect(status().isOk()).andExpect(jsonPath("$.kept").value(1));
        assertThat(jdbc.queryForList("SELECT id FROM entry WHERE pack_id LIKE 'it-a2-%'", Long.class)).containsExactly(edited);
        level("A2"); // the hidden pack is remembered as hidden: it does not come back by itself
        assertThat(count("SELECT count(*) FROM entry WHERE pack_id = 'it-a2-viaggi' AND id <> " + edited)).isZero();
    }

    @Test
    void changingYourLanguageDoesNotAddTheSamePackTwice() throws Exception {
        level("A1");
        int before = count("SELECT count(*) FROM entry");
        mvc.perform(put("/api/profile").contentType(MediaType.APPLICATION_JSON).content("{\"baseLanguage\":\"en\"}")).andExpect(status().isOk());
        postJson("/api/packs/it-a1-cibo/install", "{}").andExpect(status().isOk()).andExpect(jsonPath("$.created").value(0));
        assertThat(count("SELECT count(*) FROM entry")).isEqualTo(before);
    }

    @Test
    void clearingWithNothingToClearIsHarmless() throws Exception {
        level("A2");
        mvc.perform(delete("/api/packs/other-levels")).andExpect(status().isOk()).andExpect(jsonPath("$.removed").value(0));
        assertThat(count("SELECT count(*) FROM entry WHERE pack_id LIKE 'it-a2-%'")).isGreaterThan(500);
    }

    private void visibility(String id, boolean visible) throws Exception {
        mvc.perform(put("/api/packs/" + id + "/visibility").contentType(MediaType.APPLICATION_JSON).content("{\"visible\":" + visible + "}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.visible").value(visible));
    }

    @Test
    void hidingAPackPausesItsEntriesAndAnythingElseKeepsGoing() throws Exception {
        level("A1");
        int cibo = count("SELECT count(*) FROM entry WHERE pack_id = 'it-a1-cibo'");
        visibility("it-a1-cibo", false);
        assertThat(count("SELECT count(*) FROM review_state r JOIN entry e ON e.id = r.entry_id WHERE e.pack_id = 'it-a1-cibo' AND r.suspended")).isEqualTo(cibo);
        assertThat(count("SELECT count(*) FROM review_state WHERE suspended")).isEqualTo(cibo);
        assertThat(count("SELECT count(*) FROM installed_pack WHERE pack_id = 'it-a1-cibo' AND NOT visible")).isEqualTo(1);
        getJson("/api/packs").andExpect(jsonPath("$[?(@.id=='it-a1-cibo')].visible").value(false))
                .andExpect(jsonPath("$[?(@.id=='it-a1-verbi')].visible").value(true));
        visibility("it-a1-cibo", true);
        assertThat(count("SELECT count(*) FROM review_state WHERE suspended")).isZero();
    }

    @Test
    void theGlobalSwitchNeverBringsBackAPackYouHid() throws Exception {
        level("A1");
        int cibo = count("SELECT count(*) FROM entry WHERE pack_id = 'it-a1-cibo'");
        visibility("it-a1-cibo", false);
        starter(false);
        starter(true);
        assertThat(count("SELECT count(*) FROM review_state WHERE suspended")).isEqualTo(cibo);
        getJson("/api/packs").andExpect(jsonPath("$[?(@.id=='it-a1-cibo')].visible").value(false));
    }

    @Test
    void aPackYouHidBeforeItWasInstalledIsNeverAdded() throws Exception {
        jdbc.update("INSERT INTO installed_pack (pack_id, installed_at, visible) VALUES ('it-a2-viaggi', now(), FALSE)");
        level("A2");
        assertThat(count("SELECT count(*) FROM entry WHERE pack_id = 'it-a2-viaggi'")).isZero();
        assertThat(count("SELECT count(*) FROM entry WHERE pack_id LIKE 'it-a2-%'")).isGreaterThan(400);
        visibility("it-a2-viaggi", true); // showing it adds what was missing
        assertThat(count("SELECT count(*) FROM entry WHERE pack_id = 'it-a2-viaggi'")).isGreaterThan(30);
    }

    @Test
    void addingAHiddenPackByHandShowsItAgainAndAnUnknownPackIs404() throws Exception {
        level("A1");
        visibility("it-a1-cibo", false);
        postJson("/api/packs/it-a1-cibo/install", "{}").andExpect(status().isOk());
        assertThat(count("SELECT count(*) FROM installed_pack WHERE pack_id = 'it-a1-cibo' AND visible")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM review_state WHERE suspended")).isZero();
        mvc.perform(put("/api/packs/nope/visibility").contentType(MediaType.APPLICATION_JSON).content("{\"visible\":false}")).andExpect(status().isNotFound());
        mvc.perform(put("/api/packs/it-c2-proverbi-aforismi/visibility").contentType(MediaType.APPLICATION_JSON).content("{\"visible\":false}")).andExpect(status().isNotFound());
    }

    @Test
    void aLanguageYouJustAddedCanStillBeSwappedForAnotherEvenThoughItAlreadyHasStarterMaterial() throws Exception {
        postJson("/api/languages", "{\"code\":\"de\",\"level\":\"A1\"}").andExpect(status().isCreated())
                .andExpect(jsonPath("$.entries").value(org.hamcrest.Matchers.greaterThan(100))).andExpect(jsonPath("$.fixed").value(0));
        getJson("/api/languages").andExpect(jsonPath("$[?(@.code=='de')].fixed").value(0));

        mvc.perform(delete("/api/languages/de")).andExpect(status().isNoContent());
        assertThat(count("SELECT count(*) FROM entry WHERE language = 'de'")).isZero();
        assertThat(count("SELECT count(*) FROM installed_pack WHERE pack_id LIKE 'de-%'")).isZero();

        postJson("/api/languages", "{\"code\":\"fr\",\"level\":\"A1\"}").andExpect(status().isCreated());
        assertThat(count("SELECT count(*) FROM entry WHERE language = 'fr' AND pack_id LIKE 'fr-a1-%'")).isGreaterThan(100);
    }

    @Test
    void aLanguageWithYourOwnEntriesOrReviewedStarterEntriesStaysLocked() throws Exception {
        postJson("/api/languages", "{\"code\":\"de\",\"level\":\"A1\"}").andExpect(status().isCreated());
        jdbc.update("UPDATE review_state SET reviews = 1 WHERE entry_id = (SELECT min(id) FROM entry WHERE language = 'de')");
        getJson("/api/languages").andExpect(jsonPath("$[?(@.code=='de')].fixed").value(1));
        mvc.perform(delete("/api/languages/de")).andExpect(status().isConflict());
        assertThat(count("SELECT count(*) FROM entry WHERE language = 'de'")).isGreaterThan(100); // nothing was lost by trying

        getJson("/api/languages").andExpect(jsonPath("$[?(@.code=='it')].fixed").value(0));
        postJson("/api/entries", "{\"front\":\"la mia\",\"back\":\"mía\",\"language\":\"it\"}").andExpect(status().isCreated());
        getJson("/api/languages").andExpect(jsonPath("$[?(@.code=='it')].fixed").value(1));
        mvc.perform(delete("/api/languages/it")).andExpect(status().isConflict());
    }

    @Test
    void aLanguageWithoutPacksOrWithoutAGlossInYourLanguageAddsNothing() throws Exception {
        mvc.perform(put("/api/profile").contentType(MediaType.APPLICATION_JSON).content("{\"baseLanguage\":\"fr\"}")).andExpect(status().isOk());
        level("A2");
        assertThat(count("SELECT count(*) FROM entry")).isZero();
        postJson("/api/languages", "{\"code\":\"ja\",\"level\":\"A1\"}").andExpect(status().isCreated());
        assertThat(count("SELECT count(*) FROM entry")).isZero();
    }

    @Test
    void eachStudiedLanguageGetsItsOwnMaterial() throws Exception {
        postJson("/api/languages", "{\"code\":\"de\",\"level\":\"A1\"}").andExpect(status().isCreated());
        assertThat(count("SELECT count(*) FROM entry WHERE language = 'de' AND pack_id LIKE 'de-a1-%'")).isGreaterThan(150);
        assertThat(count("SELECT count(*) FROM entry WHERE language = 'it'")).isGreaterThan(300); // Italian without a level starts at A1
    }

    @Test
    void hidingPausesTheMaterialAndNothingElseAndShowingBringsItBack() throws Exception {
        level("A1");
        createEntry("la mia frase", "my own sentence");
        getJson("/api/entries?limit=1").andExpect(status().isOk()); // reading through the API writes pending changes first
        int total = count("SELECT count(*) FROM review_state");
        starter(false);
        assertThat(count("SELECT count(*) FROM review_state WHERE suspended")).isEqualTo(total - 1);
        assertThat(count("SELECT count(*) FROM review_state WHERE NOT suspended")).isEqualTo(1);
        getJson("/api/packs").andExpect(jsonPath("$.length()").value(0));
        getJson("/api/profile").andExpect(jsonPath("$.starterMaterial").value(false));
        starter(true);
        assertThat(count("SELECT count(*) FROM review_state WHERE suspended")).isZero();
        getJson("/api/packs").andExpect(jsonPath("$.length()").value(18));
    }

    @Test
    void nothingIsAddedWhileTheMaterialIsHidden() throws Exception {
        starter(false);
        level("A2");
        assertThat(count("SELECT count(*) FROM entry")).isZero();
        starter(true);
        assertThat(count("SELECT count(*) FROM entry WHERE pack_id LIKE 'it-a2-%'")).isGreaterThan(500);
    }

    @Test
    void yourOwnNotesAlwaysComeBeforeTheStarterMaterial() throws Exception {
        level("A1");
        createEntry("la mia frase", "my own sentence"); // written after hundreds of starter entries
        var first = states.findNewOwn(CardState.NEW, "it", PageRequest.of(0, 1)).get(0);
        assertThat(first.getEntry().getFront()).isEqualTo("la mia frase");
        assertThat(first.getEntry().getPackId()).isNull();
    }

    @Test
    void entriesYouDeleteAreNotAddedAgain() throws Exception {
        level("A1");
        int before = count("SELECT count(*) FROM entry");
        jdbc.update("DELETE FROM entry WHERE pack_id = 'it-a1-cibo'");
        assertThat(packs.sync()).isZero();
        assertThat(count("SELECT count(*) FROM entry")).isLessThan(before);
    }

    @Test
    void anUnknownLevelIsTreatedAsABeginnerWhenTheMaterialComesBack() throws Exception {
        starter(false);
        starter(true); // no level said: an A1 learner
        int packEntries = count("SELECT count(*) FROM entry WHERE pack_id = 'it-a1'");
        assertThat(packEntries).isEqualTo(30);
    }

    @Test
    void startingOverForgetsWhatWasInstalled() throws Exception {
        level("A1");
        assertThat(count("SELECT count(*) FROM installed_pack")).isGreaterThan(0);
        mvc.perform(delete("/api/data").param("confirm", "true")).andExpect(status().isNoContent());
        assertThat(count("SELECT count(*) FROM installed_pack")).isZero();
        assertThat(count("SELECT count(*) FROM entry")).isZero();
        getJson("/api/profile").andExpect(jsonPath("$.starterMaterial").value(true));
    }

    @Test
    void theLevelsPicturesArriveAsPictureCardsThatCanBeSeenAndStudied() throws Exception {
        level("A2");
        assertThat(count("SELECT count(*) FROM entry WHERE type = 'IMAGE' AND pack_id = 'it-a2-schemi'")).isEqualTo(7);
        assertThat(count("SELECT count(*) FROM entry_image")).isEqualTo(54);
        long picture = jdbc.queryForObject("SELECT id FROM entry WHERE pack_id = 'it-a2-schemi' ORDER BY id LIMIT 1", Long.class);
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/entries/" + picture + "/image"))
                .andExpect(status().isOk()).andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content().contentType("image/png"));
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/entries/" + picture + "/thumbnail"))
                .andExpect(status().isOk());
        getJson("/api/packs").andExpect(jsonPath("$[?(@.id == 'it-a2-schemi')].entries").value(7))
                .andExpect(jsonPath("$[?(@.id == 'it-a2-schemi')].alreadyAdded").value(7));
        // they take part in the review like any picture: shown with their image, graded in three levels
        boolean seen = false;
        for (int i = 0; i < 60 && !seen; i++) {
            seen = read(getJson("/api/session?mode=PRACTICE&size=10")).contains("\"imageUrl\":\"/api/entries/");
        }
        assertThat(seen).as("a picture card is offered").isTrue();
    }

    @Test
    void hidingAPicturePackPausesItsPicturesAndCleaningOtherLevelsRemovesThemWithTheirImage() throws Exception {
        level("A2");
        mvc.perform(put("/api/packs/it-a2-schemi/visibility").contentType(MediaType.APPLICATION_JSON).content("{\"visible\":false}")).andExpect(status().isOk());
        assertThat(count("SELECT count(*) FROM review_state s JOIN entry e ON e.id = s.entry_id WHERE e.pack_id = 'it-a2-schemi' AND NOT s.suspended")).isZero();
        level("B1");
        mvc.perform(delete("/api/packs/other-levels")).andExpect(status().isOk());
        assertThat(count("SELECT count(*) FROM entry WHERE pack_id = 'it-a2-schemi'")).isZero();
        assertThat(count("SELECT count(*) FROM entry_image WHERE entry_id NOT IN (SELECT id FROM entry)")).isZero();
        assertThat(count("SELECT count(*) FROM entry WHERE type = 'IMAGE' AND pack_id = 'it-b1-schemi'")).isEqualTo(7);
    }
}
