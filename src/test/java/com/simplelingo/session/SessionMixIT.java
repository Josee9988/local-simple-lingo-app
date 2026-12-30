package com.simplelingo.session;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.simplelingo.support.IntegrationTest;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;

/** The new cards of a session are a varied mix of words, phrases and pictures that follows how the learner is doing. */
@TestPropertySource(properties = "simplelingo.packs.auto-install=true")
class SessionMixIT extends IntegrationTest {

    private void level(String level) throws Exception {
        mvc.perform(patch("/api/languages/it").contentType(MediaType.APPLICATION_JSON).content("{\"level\":\"" + level + "\"}")).andExpect(status().isOk());
        // thousands of rows that only this transaction can see: PostgreSQL has to be told, or it plans as if there were none
        jdbc.execute("ANALYZE entry, review_state");
    }

    private void review(long id, String result) throws Exception {
        postJson("/api/reviews", "{\"entryId\":" + id + ",\"result\":\"" + result + "\"}").andExpect(status().isOk());
    }

    /** One batch of new cards: type and prompt of each, in the order they would be shown. */
    private List<String[]> batch(int size) throws Exception {
        String body = read(getJson("/api/session?mode=PRACTICE&size=" + size));
        List<String> types = path(body, "$[*].type");
        List<String> prompts = path(body, "$[*].prompt");
        List<Number> ids = path(body, "$[*].entryId");
        List<String[]> cards = new ArrayList<>();
        for (int i = 0; i < types.size(); i++) {
            cards.add(new String[] {types.get(i), prompts.get(i), String.valueOf(ids.get(i).longValue())});
        }
        return cards;
    }

    @Test
    void starterMaterialArrivesAsAMixOfWordsPhrasesAndPictures() throws Exception {
        level("A2");
        int words = 0;
        int phrases = 0;
        int pictures = 0;
        for (int i = 0; i < 40; i++) {
            for (String[] card : batch(10)) {
                switch (card[0]) {
                    case "IMAGE" -> pictures++;
                    case "NOTE" -> phrases++;
                    default -> words++;
                }
            }
        }
        int total = words + phrases + pictures;
        assertThat(total).isEqualTo(400);
        assertThat(pictures).as("pictures appear").isGreaterThan(total / 30);
        assertThat(phrases).as("phrases appear").isGreaterThan(total / 10);
        assertThat(words).as("words are the bulk").isGreaterThan(total / 3);
    }

    @Test
    void theSameBatchIsNotServedOverAndOverWhileNothingIsAnswered() throws Exception {
        level("A2");
        Set<List<String>> batches = new HashSet<>();
        for (int i = 0; i < 12; i++) {
            batches.add(batch(6).stream().map(c -> c[2]).toList());
        }
        assertThat(batches.size()).isGreaterThan(8);
    }

    @Test
    void theLearnersOwnEntriesAreStillIntroducedBeforeTheStarterOnes() throws Exception {
        level("A2");
        long mine = createEntry("la mia parola", "my own word");
        for (int i = 0; i < 8; i++) {
            assertThat(batch(5).get(0)[2]).isEqualTo(String.valueOf(mine));
        }
    }

    @Test
    void easyAnswersBringLongerHarderCardsAndMistakesBringShorterOnes() throws Exception {
        level("A2");
        double base = averagePromptLength(60);

        List<Long> practice = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            practice.add(createEntry("cosa" + i, "thing" + i));
        }
        for (long id : practice) {
            review(id, "EASY");
        }
        double afterEasy = averagePromptLength(60);

        for (long id : practice) {
            clock.advance(java.time.Duration.ofDays(30));
            review(id, "STRUGGLED");
            review(id, "STRUGGLED");
            review(id, "STRUGGLED");
        }
        double afterStruggling = averagePromptLength(60);

        assertThat(afterEasy).as("longer after easy answers (base %s)", base).isGreaterThan(afterStruggling + 2);
        assertThat(afterStruggling).as("shorter after mistakes (base %s)", base).isLessThan(base);
    }

    @Test
    void everyBatchOfStudyHasAtLeastOnePicture() throws Exception {
        level("A2");
        for (int size : new int[] {4, 6, 10}) {
            for (int i = 0; i < 25; i++) {
                assertThat(batch(size).stream().anyMatch(c -> "IMAGE".equals(c[0]))).as("batch of " + size + " #" + i).isTrue();
            }
        }
        // and the daily quiz too
        for (int i = 0; i < 15; i++) {
            String body = read(getJson("/api/session"));
            assertThat((List<String>) path(body, "$[*].type")).contains("IMAGE");
        }
    }

    @Test
    void evenAQuizOfOnlyDueCardsGetsAPictureWhenTodaysNewCardsAreUsedUp() throws Exception {
        level("A2");
        List<Long> own = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            own.add(createEntry("gia" + i, "already" + i));
        }
        for (long id : own) {
            review(id, "STRUGGLED"); // five new cards a day: they are all used up now, and these are due again soon
        }
        clock.advance(java.time.Duration.ofHours(1));
        for (int i = 0; i < 12; i++) {
            String body = read(getJson("/api/session"));
            assertThat((List<String>) path(body, "$[*].type")).as("quiz #" + i).contains("IMAGE");
        }
    }

    @Test
    void aPileOfDueCardsDoesNotStopNewOnesFromArriving() throws Exception {
        level("A2");
        List<Long> own = new ArrayList<>();
        for (int i = 0; i < 24; i++) {
            own.add(createEntry("mia" + i, "mine" + i));
        }
        for (long id : own) {
            review(id, "REMEMBERED");
        }
        clock.advance(java.time.Duration.ofDays(30)); // all of them are due, and a new day has begun
        for (int i = 0; i < 10; i++) {
            String body = read(getJson("/api/session"));
            List<String> states = path(body, "$[*].state");
            assertThat(states.stream().filter("NEW"::equals).count()).as("new cards in the quiz").isGreaterThanOrEqualTo(3);
            assertThat(states.size()).isLessThanOrEqualTo(12);
        }
    }

    @Test
    void wordsYouFailedAreSpreadOverSeveralQuizzesInsteadOfFillingEachOne() throws Exception {
        level("A2");
        List<Long> failed = new ArrayList<>();
        for (int i = 0; i < 14; i++) {
            failed.add(createEntry("fallita" + i, "failed" + i));
        }
        for (long id : failed) {
            review(id, "STRUGGLED");
        }
        clock.advance(java.time.Duration.ofHours(1)); // every one of them is due again
        Set<Number> seenAcrossQuizzes = new HashSet<>();
        for (int i = 0; i < 12; i++) {
            String body = read(getJson("/api/session"));
            List<String> states = path(body, "$[*].state");
            assertThat(states.stream().filter(st -> st.equals("LEARNING") || st.equals("RELEARNING")).count()).as("cards in a learning step per quiz").isLessThanOrEqualTo(5);
            seenAcrossQuizzes.addAll(path(body, "$[?(@.state == 'LEARNING')].entryId"));
        }
        assertThat(seenAcrossQuizzes.size()).as("over several quizzes, many different failed words get a turn").isGreaterThan(8);
    }

    private double averagePromptLength(int batches) throws Exception {
        int length = 0;
        int count = 0;
        for (int i = 0; i < batches; i++) {
            for (String[] card : batch(8)) {
                if (!"IMAGE".equals(card[0])) {
                    length += card[1].length();
                    count++;
                }
            }
        }
        return length / (double) count;
    }

    @Test
    void picturesStillComeUpWhenThousandsOfWordsAreWaiting() throws Exception {
        for (String level : new String[] {"A1", "A2", "B1", "B2", "C1", "C2"}) {
            level(level);
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM entry", Integer.class)).isGreaterThan(2500);
        int pictures = 0;
        for (int i = 0; i < 40; i++) {
            pictures += (int) batch(10).stream().filter(c -> "IMAGE".equals(c[0])).count();
        }
        assertThat(pictures).as("about one card in ten").isGreaterThan(15);
    }
}
