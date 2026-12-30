package com.simplelingo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.simplelingo.backup.BackupService;
import com.simplelingo.review.domain.ReviewScheduler;
import com.simplelingo.support.IntegrationTest;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * What only shows when requests are really saved, or happen at the same time. The other tests run inside one transaction
 * that is undone at the end, which hides both: here every request has its own, as in the application.
 */
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class CommittedChangesIT extends IntegrationTest {

    @Autowired
    private ReviewScheduler scheduler;

    @Autowired
    private BackupService backups;

    @AfterEach
    void leaveNothingBehind() {
        jdbc.execute("TRUNCATE entry, study_language, installed_pack, earned_persona, entry_image, review_state, review_log");
        jdbc.update("UPDATE profile SET onboarded = FALSE, base_language = 'es', starter_material = TRUE, daily_goal = 10, desired_retention = 0.90");
        scheduler.desiredRetention(0.90);
    }

    private int count(String sql) {
        return jdbc.queryForObject(sql, Integer.class);
    }

    /** The same request from several places at once; the status each one got. */
    private static List<Integer> atOnce(int times, Callable<MvcResult> request) throws Exception {
        try (var threads = Executors.newFixedThreadPool(times)) {
            var go = new CountDownLatch(1);
            List<Future<Integer>> answers = new ArrayList<>();
            for (int i = 0; i < times; i++) {
                answers.add(threads.submit(() -> {
                    go.await();
                    return request.call().getResponse().getStatus();
                }));
            }
            go.countDown();
            List<Integer> statuses = new ArrayList<>();
            for (var answer : answers) {
                statuses.add(answer.get());
            }
            return statuses;
        }
    }

    @Test
    void aPackWithPicturesCanBeHiddenAndShownAgain() throws Exception {
        mvc.perform(patch("/api/languages/it").contentType(MediaType.APPLICATION_JSON).content("{\"level\":\"A1\"}")).andExpect(status().isOk());
        String packs = read(getJson("/api/packs"));
        List<String> ids = path(packs, "$[*].id");
        String pictures = ids.stream().filter(id -> id.contains("immagini") || id.contains("pictures") || id.contains("foto")).findFirst().orElse(null);
        for (String id : pictures == null ? ids : List.of(pictures)) {
            postJson("/api/packs/" + id + "/install", "{}").andExpect(status().isOk());
        }
        assertThat(count("SELECT count(*) FROM entry WHERE type = 'IMAGE'")).isPositive();
        String pack = jdbc.queryForObject("SELECT min(pack_id) FROM entry WHERE type = 'IMAGE'", String.class);
        long paused = jdbc.queryForObject("SELECT min(id) FROM entry WHERE pack_id = ?", Long.class, pack);
        mvc.perform(patch("/api/entries/" + paused).contentType(MediaType.APPLICATION_JSON).content("{\"suspended\":true}")).andExpect(status().isOk());

        int before = count("SELECT count(*) FROM entry");
        for (boolean visible : new boolean[] {false, true}) {
            mvc.perform(put("/api/packs/" + pack + "/visibility").contentType(MediaType.APPLICATION_JSON).content("{\"visible\":" + visible + "}")).andExpect(status().isOk());
        }
        assertThat(count("SELECT count(*) FROM entry")).isEqualTo(before);
        // what was paused one by one stays that way; everything else is back
        assertThat(jdbc.queryForList("SELECT entry_id FROM review_state WHERE suspended", Long.class)).containsExactly(paused);
    }

    @Test
    void theMemoryObjectiveTakesEffectOnceItIsSaved() throws Exception {
        mvc.perform(put("/api/profile").contentType(MediaType.APPLICATION_JSON).content("{\"desiredRetention\":0.95}")).andExpect(status().isOk());
        assertThat(scheduler.desiredRetention()).isEqualTo(0.95);
        // refused as a whole: the objective that came with the unknown language must not stay behind
        mvc.perform(put("/api/profile").contentType(MediaType.APPLICATION_JSON).content("{\"desiredRetention\":0.80,\"baseLanguage\":\"xx\"}")).andExpect(status().isBadRequest());
        assertThat(scheduler.desiredRetention()).isEqualTo(0.95);
        mvc.perform(put("/api/profile").contentType(MediaType.APPLICATION_JSON).content("{\"desiredRetention\":\"NaN\"}")).andExpect(status().isBadRequest());
        assertThat(scheduler.desiredRetention()).isEqualTo(0.95);
    }

    @Test
    void anAnswerSentTwiceAtOnceCountsOnce() throws Exception {
        long id = createEntry("ciao", "hola");
        String answer = "{\"entryId\":" + id + ",\"result\":\"REMEMBERED\",\"clientRef\":\"" + UUID.randomUUID() + "\"}";
        assertThat(atOnce(6, () -> postJson("/api/reviews", answer).andReturn())).containsOnly(200);
        assertThat(count("SELECT count(*) FROM review_log")).isEqualTo(1);
        assertThat(count("SELECT reviews FROM review_state WHERE entry_id = " + id)).isEqualTo(1);
    }

    @Test
    void answersFromSeveralTabsAreAllCounted() throws Exception {
        long id = createEntry("ciao", "hola");
        assertThat(atOnce(6, () -> postJson("/api/reviews", "{\"entryId\":" + id + ",\"result\":\"REMEMBERED\",\"clientRef\":\"" + UUID.randomUUID() + "\"}").andReturn())).containsOnly(200);
        assertThat(count("SELECT count(*) FROM review_log")).isEqualTo(6);
        assertThat(count("SELECT reviews FROM review_state WHERE entry_id = " + id)).isEqualTo(6);
    }

    @Test
    void addingTheSameEntrySeveralTimesAtOnceAddsOneAndSaysSo() throws Exception {
        List<Integer> statuses = atOnce(6, () -> postJson("/api/entries", "{\"front\":\"ciao\",\"back\":\"hola\"}").andReturn());
        assertThat(statuses).containsOnly(201, 409).containsOnlyOnce(201);
        assertThat(count("SELECT count(*) FROM entry")).isEqualTo(1);
    }

    @Test
    void aCopyMadeWhileThingsAreBeingAddedCanBeRestored() throws Exception {
        for (int i = 0; i < 40; i++) {
            createEntry("prima" + i, "antes" + i);
        }
        var stop = new AtomicBoolean();
        List<byte[]> copies = new ArrayList<>();
        try (var threads = Executors.newSingleThreadExecutor()) {
            var writer = threads.submit(() -> {
                for (int i = 0; !stop.get(); i++) {
                    createEntry("dopo" + i, "despues" + i);
                }
                return null;
            });
            for (int i = 0; i < 8; i++) {
                var out = new ByteArrayOutputStream();
                backups.write(out);
                copies.add(out.toByteArray());
            }
            stop.set(true);
            writer.get();
        }
        jdbc.execute("TRUNCATE entry CASCADE");
        for (byte[] copy : copies) {
            var restored = backups.restore(new ByteArrayInputStream(copy));
            assertThat(restored.entries()).isGreaterThanOrEqualTo(40);
        }
    }

    /** The limit for uploads is about copies: a library with pictures weighs more than any photo may. */
    @Test
    void aPhotoThatIsTooBigIsRefusedInPlainWords() throws Exception {
        var photo = new MockMultipartFile("file", "x.png", "image/png", new byte[9 * 1024 * 1024]);
        mvc.perform(multipart("/api/entries/image").file(photo)).andExpect(status().isBadRequest())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("8 MB")));
    }
}
