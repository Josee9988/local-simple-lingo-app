package com.simplelingo.importer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.simplelingo.support.IntegrationTest;
import org.junit.jupiter.api.Test;

class ImportApiIT extends IntegrationTest {

    private static final String TABLE = "| Italiano | Español |\\n|---|---|\\n| il libro | el libro |\\n| la casa | la casa |\\n| IL LIBRO | El Libro |";

    @Test
    void previewFlagsExistingAndRepeatedRowsWithoutSaving() throws Exception {
        createEntry("la casa", "la casa");

        postJson("/api/import/preview", "{\"filename\":\"articulos.md\",\"text\":\"" + TABLE + "\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.format").value("MARKDOWN"))
                .andExpect(jsonPath("$.rows.length()").value(3))
                .andExpect(jsonPath("$.rows[0].duplicate").value(false))
                .andExpect(jsonPath("$.rows[1].duplicate").value(true))
                .andExpect(jsonPath("$.rows[2].duplicate").value(true))
                .andExpect(jsonPath("$.newCount").value(1))
                .andExpect(jsonPath("$.duplicateCount").value(2));

        getJson("/api/entries").andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void commitCreatesOnlyNewEntries() throws Exception {
        createEntry("la casa", "la casa");

        postJson("/api/import/commit", """
                {"rows":[{"front":"il libro","back":"el libro"},{"front":"la casa","back":"la casa"},{"front":"il libro","back":"el libro"}]}
                """)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.created").value(1))
                .andExpect(jsonPath("$.duplicates").value(2));

        getJson("/api/entries").andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void importedEntriesAreClassifiedAndReadyToStudy() throws Exception {
        postJson("/api/import/commit", """
                {"rows":[{"front":"ciao","back":"hola"},{"front":"non vedo l'ora di vederti","back":"tengo ganas de verte"}]}
                """).andExpect(status().isOk());

        String entries = read(getJson("/api/entries"));
        assertThat(this.<java.util.List<String>>path(entries, "$[?(@.type=='CARD')].front")).containsExactly("ciao");
        assertThat(this.<java.util.List<String>>path(entries, "$[?(@.type=='NOTE')].front"))
                .containsExactly("non vedo l'ora di vederti");
        getJson("/api/session/summary").andExpect(jsonPath("$.pending").value(2));
    }

    @Test
    void importedEntriesKeepTheOrderOfTheInputAtTheTopOfTheList() throws Exception {
        createEntry("vecchio", "viejo");
        postJson("/api/import/commit", """
                {"rows":[{"front":"uno","back":"1"},{"front":"due","back":"2"},{"front":"tre","back":"3"}]}
                """).andExpect(status().isOk());

        assertThat(this.<java.util.List<String>>path(read(getJson("/api/entries")), "$[*].front"))
                .containsExactly("uno", "due", "tre", "vecchio");
    }

    @Test
    void autodetectsCsvByFilename() throws Exception {
        postJson("/api/import/preview", "{\"filename\":\"lista.csv\",\"text\":\"it,es\\nciao,hola\\n\"}")
                .andExpect(jsonPath("$.format").value("CSV"))
                .andExpect(jsonPath("$.rows.length()").value(1));
    }
}
