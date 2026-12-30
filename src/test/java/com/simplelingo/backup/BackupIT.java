package com.simplelingo.backup;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.simplelingo.support.IntegrationTest;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.GZIPOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;

class BackupIT extends IntegrationTest {

    private static final Path DIR = Path.of(System.getProperty("simplelingo.backup.dir", "target/test-backups"));

    @Autowired
    private BackupService backups;

    @Autowired
    private jakarta.persistence.EntityManager entityManager;

    @Autowired
    private tools.jackson.databind.json.JsonMapper mapper;

    @Autowired
    private org.springframework.transaction.PlatformTransactionManager transactions;

    @BeforeEach
    @AfterEach
    void clean() throws Exception {
        if (Files.isDirectory(DIR)) {
            try (var files = Files.list(DIR)) {
                for (Path file : files.toList()) {
                    Files.delete(file);
                }
            }
        }
    }

    private byte[] live() throws Exception {
        var out = new ByteArrayOutputStream();
        backups.write(out);
        return out.toByteArray();
    }

    @Test
    void aCopyRestoresEverythingTheWayItWas() throws Exception {
        long id = createEntry("sbrigarsi", "darse prisa");
        postJson("/api/reviews", "{\"entryId\":" + id + ",\"result\":\"REMEMBERED\",\"durationMs\":4200}").andExpect(status().isOk());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch("/api/entries/" + id)
                .contentType("application/json").content("{\"tags\":\"Viaje, trabajo\"}")).andExpect(status().isOk());
        postJson("/api/profiles", "{\"ids\":[\"steady\"]}").andExpect(status().isOk());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/profile")
                .contentType("application/json").content("{\"dailyGoal\":25,\"desiredRetention\":0.85}")).andExpect(status().isOk());
        byte[] copy = live();

        // the library changes after the copy: another entry and a different goal
        createEntry("ciao", "hola");
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/profile")
                .contentType("application/json").content("{\"dailyGoal\":5}")).andExpect(status().isOk());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM entry", Integer.class)).isEqualTo(2);

        mvc.perform(multipart("/api/backups/restore").file(new MockMultipartFile("file", "x.json.gz", "application/gzip", copy)).param("confirm", "true"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.entries").value(1)).andExpect(jsonPath("$.reviews").value(1));

        assertThat(jdbc.queryForObject("SELECT count(*) FROM entry", Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT tags FROM entry WHERE id = ?", String.class, id)).isEqualTo("viaje,trabajo");
        assertThat(jdbc.queryForObject("SELECT duration_ms FROM review_log", Integer.class)).isEqualTo(4200);
        assertThat(jdbc.queryForObject("SELECT daily_goal FROM profile", Integer.class)).isEqualTo(25);
        assertThat(jdbc.queryForObject("SELECT desired_retention FROM profile", Double.class)).isEqualTo(0.85);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM earned_persona WHERE id = 'steady'", Integer.class)).isEqualTo(1);
        // new entries keep numbering after the restored ones
        assertThat(createEntry("nuovo", "nuevo")).isGreaterThan(id);
    }

    @Test
    void picturesTravelInTheCopy() throws Exception {
        long id = createEntry("gatto", "gato");
        jdbc.update("INSERT INTO entry_image (entry_id, content_type, data, size_bytes, sha256) VALUES (?, 'image/png', ?, 3, 'abc')", id, new byte[] {1, 2, 3});
        byte[] copy = live();
        jdbc.update("DELETE FROM entry_image");
        try (var in = new java.io.ByteArrayInputStream(copy)) {
            backups.restore(in);
        }
        assertThat(jdbc.queryForObject("SELECT data FROM entry_image WHERE entry_id = ?", byte[].class, id)).containsExactly(1, 2, 3);
    }

    @Test
    void aCopyIsStoredListedDownloadedAndDeleted() throws Exception {
        createEntry("ciao", "hola");
        mvc.perform(post("/api/backups")).andExpect(status().isCreated()).andExpect(jsonPath("$.name").value(org.hamcrest.Matchers.matchesPattern("simplelingo-\\d{4}-\\d{2}-\\d{2}-\\d{6}\\.json\\.gz")));
        String name = path(read(getJson("/api/backups")), "$[0].name");
        assertThat(this.<Integer>path(read(getJson("/api/backups")), "$.length()")).isEqualTo(1);
        var download = mvc.perform(get("/api/backups/" + name)).andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        assertThat(download).isNotEmpty();
        mvc.perform(get("/api/backups/live")).andExpect(status().isOk());

        mvc.perform(post("/api/backups/" + name + "/restore")).andExpect(status().isBadRequest());
        mvc.perform(post("/api/backups/" + name + "/restore").param("confirm", "true")).andExpect(status().isOk()).andExpect(jsonPath("$.entries").value(1));

        mvc.perform(delete("/api/backups/" + name)).andExpect(status().isNoContent());
        getJson("/api/backups").andExpect(jsonPath("$.length()").value(1)); // the one made before restoring
    }

    @Test
    void onlyNamesTheServiceMadeCanBeAskedFor() throws Exception {
        mvc.perform(get("/api/backups/..%2Fpom.xml")).andExpect(status().is4xxClientError());
        getJson("/api/backups/simplelingo-2020-01-01.json.gz").andExpect(status().isNotFound());
        getJson("/api/backups/passwd").andExpect(status().isNotFound());
    }

    @Test
    void aFileThatIsNotACopyChangesNothing() throws Exception {
        createEntry("ciao", "hola");
        var junk = new MockMultipartFile("file", "x.json", "application/json", "{\"hello\":1}".getBytes(StandardCharsets.UTF_8));
        mvc.perform(multipart("/api/backups/restore").file(junk).param("confirm", "true")).andExpect(status().isBadRequest());
        var notJson = new MockMultipartFile("file", "x.gz", "application/gzip", gzip("no json here"));
        mvc.perform(multipart("/api/backups/restore").file(notJson).param("confirm", "true")).andExpect(status().isBadRequest());
        mvc.perform(multipart("/api/backups/restore").file(junk)).andExpect(status().isBadRequest());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM entry", Integer.class)).isEqualTo(1);
    }

    @Test
    void theDailyCopyIsMadeOnlyWhenThereIsSomethingToKeepAndNoneExistsToday() throws Exception {
        var automatic = new BackupService(jdbc, entityManager, mapper, clock, null, null, transactions, DIR.toString(), 2, true);
        automatic.daily();
        assertThat(automatic.list()).isEmpty();
        createEntry("ciao", "hola");
        automatic.daily();
        automatic.daily();
        assertThat(automatic.list()).hasSize(1);
    }

    @Test
    void onlyTheNewestCopiesAreKept() throws Exception {
        createEntry("ciao", "hola");
        var service = new BackupService(jdbc, entityManager, mapper, clock, null, null, transactions, DIR.toString(), 2, false);
        for (int i = 0; i < 4; i++) { // four days, two copies a day
            clock.advance(java.time.Duration.ofHours(12));
            service.create();
            clock.advance(java.time.Duration.ofHours(12));
            service.create();
        }
        // the last five whatever their day: the two newest days are among them
        assertThat(service.list()).hasSize(5);
    }

    @Test
    void copiesMadeByHandDoNotPushTheOlderDaysOut() throws Exception {
        createEntry("ciao", "hola");
        var service = new BackupService(jdbc, entityManager, mapper, clock, null, null, transactions, DIR.toString(), 3, false);
        String first = service.create().name();
        clock.advance(java.time.Duration.ofDays(1));
        for (int i = 0; i < 12; i++) {
            clock.advance(java.time.Duration.ofSeconds(2));
            service.create();
        }
        assertThat(service.list()).hasSize(6).anyMatch(copy -> copy.name().equals(first));
    }

    @Test
    void aCopyFromTheFutureDoesNotMakeNewOnesDisappear() throws Exception {
        createEntry("ciao", "hola");
        var service = new BackupService(jdbc, entityManager, mapper, clock, null, null, transactions, DIR.toString(), 1, false);
        Files.createDirectories(DIR);
        for (int day = 1; day <= 8; day++) { // the clock of the computer was wrong one day
            Path wrong = Files.writeString(DIR.resolve("simplelingo-2099-01-0" + day + "-000000.json.gz"), "x");
            Files.setLastModifiedTime(wrong, java.nio.file.attribute.FileTime.fromMillis(day * 1000L));
        }
        String made = service.create().name();
        assertThat(service.list()).anyMatch(copy -> copy.name().equals(made)).hasSizeLessThanOrEqualTo(6);
    }

    @Test
    void whatACutShortCopyLeftBehindIsTidiedUp() throws Exception {
        createEntry("ciao", "hola");
        Files.createDirectories(DIR);
        Path left = Files.writeString(DIR.resolve("simplelingo-2026-01-01-000000.json.gz.part"), "half");
        backups.create();
        assertThat(left).doesNotExist();
    }

    @Test
    void restoringOrErasingSavesWhatThereWasFirst() throws Exception {
        createEntry("ciao", "hola");
        byte[] copy = live();
        createEntry("grazie", "gracias");
        mvc.perform(multipart("/api/backups/restore").file(new MockMultipartFile("file", "x.gz", "application/gzip", copy)).param("confirm", "true")).andExpect(status().isOk());
        assertThat(backups.list()).hasSize(1);
        clock.advance(java.time.Duration.ofSeconds(1));
        mvc.perform(delete("/api/data").param("confirm", "true")).andExpect(status().isNoContent());
        assertThat(backups.list()).hasSize(2);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM entry", Integer.class)).isZero();
        // and it can be brought back
        mvc.perform(post("/api/backups/" + backups.list().getLast().name() + "/restore").param("confirm", "true"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.entries").value(2));
    }

    @Test
    void halfACopyIsRefusedBeforeTouchingAnything() throws Exception {
        createEntry("ciao", "hola");
        String profile = "\"profile\":{\"columns\":[\"id\"],\"types\":[\"int2\"],\"rows\":[[1]]}";
        for (String text : java.util.List.of("{\"app\":\"simplelingo\",\"tables\":{}}", "{\"app\":\"simplelingo\",\"format\":1,\"tables\":{}}",
                "{\"app\":\"simplelingo\",\"format\":99,\"tables\":{" + profile + "}}", "{\"app\":\"simplelingo\",\"format\":1,\"tables\":{" + profile + "}}")) {
            var file = new MockMultipartFile("file", "x.json", "application/json", text.getBytes(StandardCharsets.UTF_8));
            mvc.perform(multipart("/api/backups/restore").file(file).param("confirm", "true")).andExpect(status().isBadRequest());
        }
        byte[] copy = live();
        var cut = new MockMultipartFile("file", "x.gz", "application/gzip", java.util.Arrays.copyOf(copy, copy.length / 2));
        mvc.perform(multipart("/api/backups/restore").file(cut).param("confirm", "true")).andExpect(status().isBadRequest());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM entry", Integer.class)).isEqualTo(1);
    }

    /** Copies outlive versions: what the migrations did to the data has to happen to an older copy too. */
    @Test
    void aCopyFromAnOlderVersionIsBroughtUpToDate() throws Exception {
        long id = createEntry("Io {{vado}} a casa", "Voy a casa");
        byte[] copy = live();
        String text = new String(new java.util.zip.GZIPInputStream(new java.io.ByteArrayInputStream(copy)).readAllBytes(), StandardCharsets.UTF_8);
        String key = jdbc.queryForObject("SELECT dedup_key FROM entry WHERE id = ?", String.class, id);
        String old = text.replace(key, "io vado a casa|voy a casa").replace("\"hidden_with_pack\"", "\"column_nobody_knows\"");
        assertThat(old).isNotEqualTo(text);
        backups.restore(new java.io.ByteArrayInputStream(old.getBytes(StandardCharsets.UTF_8)));
        assertThat(jdbc.queryForObject("SELECT dedup_key FROM entry WHERE id = ?", String.class, id)).isEqualTo(key);
    }

    /** A table added one day and forgotten here would be missing from every copy, and nobody would know until it was needed. */
    @Test
    void everyTableIsInTheCopy() {
        var tables = jdbc.queryForList("SELECT table_name FROM information_schema.tables WHERE table_schema = current_schema() AND table_type = 'BASE TABLE' AND table_name <> 'flyway_schema_history'", String.class);
        assertThat(BackupService.TABLES).containsExactlyInAnyOrderElementsOf(tables);
    }

    private static byte[] gzip(String text) throws Exception {
        var out = new ByteArrayOutputStream();
        try (var gzip = new GZIPOutputStream(out)) {
            gzip.write(text.getBytes(StandardCharsets.UTF_8));
        }
        return out.toByteArray();
    }
}
