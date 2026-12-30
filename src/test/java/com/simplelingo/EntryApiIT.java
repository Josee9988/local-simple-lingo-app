package com.simplelingo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.simplelingo.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class EntryApiIT extends IntegrationTest {

    @org.springframework.beans.factory.annotation.Autowired
    private com.simplelingo.entry.EntryRepository entryRepository;

    @Test
    void shortEntriesAreCardsAndLongOnesAreNotes() throws Exception {
        postJson("/api/entries", json("front", "sbrigarsi", "back", "darse prisa"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("CARD"))
                .andExpect(jsonPath("$.state").value("NEW"))
                .andExpect(jsonPath("$.level").value("CHECKBOX"));

        postJson("/api/entries", json("front", "non vedo l'ora di vederti", "back", "tengo ganas de verte"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("NOTE"));
    }

    @Test
    void textIsTrimmedAndBlankSidesAreRejected() throws Exception {
        postJson("/api/entries", json("front", "  ciao  ", "back", " hola "))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.front").value("ciao"))
                .andExpect(jsonPath("$.back").value("hola"));
        postJson("/api/entries", json("front", "ciao", "back", "   ")).andExpect(status().isBadRequest());
        postJson("/api/entries", json("front", "ciao", "back", null)).andExpect(status().isBadRequest());
    }

    @Test
    void duplicatesIgnoreCaseAndAccents() throws Exception {
        createEntry("perché", "porque");
        postJson("/api/entries", json("front", "PERCHE", "back", "Porqué"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").exists());
    }

    @Test
    void typeCanBeOverriddenAndReset() throws Exception {
        long id = createEntry("sbrigarsi", "darse prisa");

        mvc.perform(patch("/api/entries/" + id).contentType(MediaType.APPLICATION_JSON).content(json("type", "NOTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("NOTE"))
                .andExpect(jsonPath("$.typeOverridden").value(true));

        // Editing the text no longer reclassifies a pinned entry...
        mvc.perform(patch("/api/entries/" + id).contentType(MediaType.APPLICATION_JSON).content(json("back", "apresurarse")))
                .andExpect(jsonPath("$.type").value("NOTE"));

        // ...until it goes back to automatic.
        mvc.perform(patch("/api/entries/" + id).contentType(MediaType.APPLICATION_JSON).content(json("type", "AUTO")))
                .andExpect(jsonPath("$.type").value("CARD"))
                .andExpect(jsonPath("$.typeOverridden").value(false));
    }

    @Test
    void editingTextReclassifiesAutomaticEntries() throws Exception {
        long id = createEntry("ciao", "hola");
        mvc.perform(patch("/api/entries/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content(json("front", "ciao, come stai oggi amico mio")))
                .andExpect(jsonPath("$.type").value("NOTE"));
    }

    @Test
    void editingIntoAnExistingEntryConflicts() throws Exception {
        createEntry("ciao", "hola");
        long other = createEntry("grazie", "gracias");
        mvc.perform(patch("/api/entries/" + other).contentType(MediaType.APPLICATION_JSON)
                        .content(json("front", "ciao", "back", "hola")))
                .andExpect(status().isConflict());
    }

    @Test
    void invalidTypeIsRejected() throws Exception {
        long id = createEntry("ciao", "hola");
        mvc.perform(patch("/api/entries/" + id).contentType(MediaType.APPLICATION_JSON).content(json("type", "BANANA")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void deleteRemovesTheEntryAndItsSchedule() throws Exception {
        long id = createEntry("ciao", "hola");
        mvc.perform(delete("/api/entries/" + id)).andExpect(status().isNoContent());
        mvc.perform(delete("/api/entries/" + id)).andExpect(status().isNotFound());
        assertThat(read(getJson("/api/entries"))).isEqualTo("[]");
    }

    private java.util.List<String> fronts() throws Exception {
        return path(read(getJson("/api/entries")), "$[*].front");
    }

    private void move(long id, Long beforeId) throws Exception {
        postJson("/api/entries/" + id + "/move", "{\"beforeId\":" + beforeId + "}").andExpect(status().isNoContent());
    }

    @Test
    void entriesCanBeMovedBeforeAnotherOne() throws Exception {
        long a = createEntry("a", "1");
        long b = createEntry("b", "2");
        long c = createEntry("c", "3");
        assertThat(fronts()).containsExactly("c", "b", "a");

        move(a, c);
        assertThat(fronts()).containsExactly("a", "c", "b");

        move(a, b); // between c and b
        assertThat(fronts()).containsExactly("c", "a", "b");
    }

    @Test
    void entriesCanBeMovedToTheEnd() throws Exception {
        createEntry("a", "1");
        createEntry("b", "2");
        long c = createEntry("c", "3");
        move(c, null);
        assertThat(fronts()).containsExactly("b", "a", "c");
    }

    @Test
    void movingNextToItselfChangesNothing() throws Exception {
        createEntry("a", "1");
        long b = createEntry("b", "2");
        move(b, b);
        assertThat(fronts()).containsExactly("b", "a");
    }

    @Test
    void positionsAreRenumberedWhenNeighboursHaveNoRoomLeft() throws Exception {
        long a = createEntry("a", "1");
        long b = createEntry("b", "2");
        long c = createEntry("c", "3");
        entryRepository.findById(a).orElseThrow().setPosition(5);
        entryRepository.findById(b).orElseThrow().setPosition(6);
        entryRepository.findById(c).orElseThrow().setPosition(100);
        assertThat(fronts()).containsExactly("a", "b", "c");

        move(c, b);

        assertThat(fronts()).containsExactly("a", "c", "b");
        move(a, null);
        assertThat(fronts()).containsExactly("c", "b", "a");
    }

    @Test
    void movingUnknownEntriesIs404() throws Exception {
        long a = createEntry("a", "1");
        postJson("/api/entries/999999/move", "{\"beforeId\":" + a + "}").andExpect(status().isNotFound());
        postJson("/api/entries/" + a + "/move", "{\"beforeId\":999999}").andExpect(status().isNotFound());
    }

    @Test
    void newEntriesGoToTheTopOfAManuallyOrderedList() throws Exception {
        long a = createEntry("a", "1");
        createEntry("b", "2");
        move(a, null);
        createEntry("c", "3");
        assertThat(fronts()).containsExactly("c", "b", "a");
    }

    @Test
    void listIsNewestFirst() throws Exception {
        createEntry("uno", "one");
        clock.advance(java.time.Duration.ofMinutes(1));
        createEntry("due", "two");
        getJson("/api/entries")
                .andExpect(jsonPath("$[0].front").value("due"))
                .andExpect(jsonPath("$[1].front").value("uno"));
    }

    @Test
    void whichWordsAreHiddenAndTheSignsOfOtherScriptsTellEntriesApart() throws Exception {
        createEntry("Io {{vado}} a casa", "Voy a casa");
        createEntry("Io vado a {{casa}}", "Voy a casa");
        createEntry("かき", "caqui");
        createEntry("がき", "caqui"); // another word: the marks are part of the letter
        createEntry("?", "interrogación");
        createEntry("!", "interrogación");
        postJson("/api/entries", json("front", "IO {{Vado}} a casa!", "back", "voy a casa")).andExpect(status().isConflict());
    }

    @Test
    void aLongNoteInChineseCanBeSaved() throws Exception {
        StringBuilder note = new StringBuilder();
        for (int i = 0; i < 1900; i++) {
            note.append((char) (0x4e00 + (i * 37) % 20000));
        }
        createEntry(note.toString(), "nota");
        postJson("/api/entries", json("front", note.toString(), "back", "nota")).andExpect(status().isConflict());
    }

    @Test
    void theCharacterTheDatabaseCannotStoreIsLeftOut() throws Exception {
        String body = read(postJson("/api/entries", "{\"front\":\"ci\\u0000ao\",\"back\":\"hola\"}").andExpect(status().isCreated()));
        assertThat(this.<String>path(body, "$.front")).isEqualTo("ciao");
    }

    @Test
    void aLabelMayHoldTheSignsThatMeanSomethingToTheDatabase() throws Exception {
        long a = createEntry("uno", "one");
        long b = createEntry("due", "two");
        mvc.perform(patch("/api/entries/" + a).contentType(org.springframework.http.MediaType.APPLICATION_JSON).content("{\"tags\":\"# 100%, a_b\"}")).andExpect(jsonPath("$.tags[0]").value("100%"));
        mvc.perform(patch("/api/entries/" + b).contentType(org.springframework.http.MediaType.APPLICATION_JSON).content("{\"tags\":\"100 ways, axb\"}")).andExpect(status().isOk());
        for (String tag : new String[] {"100%25", "a_b"}) {
            String batch = read(mvc.perform(get(java.net.URI.create("/api/session?mode=PRACTICE&tag=" + tag))));
            assertThat(this.<Integer>path(batch, "$.length()")).as(tag).isEqualTo(1);
        }
    }
}
