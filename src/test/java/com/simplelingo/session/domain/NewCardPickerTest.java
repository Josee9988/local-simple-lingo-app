package com.simplelingo.session.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.simplelingo.entry.domain.EntryType;
import com.simplelingo.review.domain.Result;
import com.simplelingo.session.domain.NewCardPicker.Kind;
import com.simplelingo.session.domain.NewCardPicker.Mix;
import com.simplelingo.session.domain.NewCardPicker.Option;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;

class NewCardPickerTest {

    private static final Mix MIX = Mix.STANDARD;

    /** A pool of starter cards whose difficulty is spread evenly over every kind. */
    private static List<Option> pool(int words, int phrases, int images) {
        List<Option> pool = new ArrayList<>();
        long id = 1;
        for (int i = 0; i < words; i++) {
            pool.add(new Option(id++, Kind.WORD, false, (i % 100) / 100.0));
        }
        for (int i = 0; i < phrases; i++) {
            pool.add(new Option(id++, Kind.PHRASE, false, (i % 100) / 100.0));
        }
        for (int i = 0; i < images; i++) {
            pool.add(new Option(id++, Kind.IMAGE, false, (i % 100) / 100.0));
        }
        return pool;
    }

    private static Map<Long, Option> byId(List<Option> pool) {
        Map<Long, Option> map = new HashMap<>();
        pool.forEach(o -> map.put(o.id(), o));
        return map;
    }

    @Test
    void theLearnersOwnCardsComeFirstInTheirOrder() {
        List<Option> pool = new ArrayList<>();
        pool.add(new Option(7, Kind.WORD, true, 0.2));
        pool.add(new Option(3, Kind.PHRASE, true, 0.9));
        pool.addAll(pool(50, 50, 5));

        List<Long> picked = NewCardPicker.pick(pool, 6, 0.5, MIX, new Random(1));

        assertThat(picked).hasSize(6).startsWith(7L, 3L);
        assertThat(picked).doesNotHaveDuplicates();
    }

    @Test
    void onlyOwnCardsAreIntroducedWhenTheyFillTheSession() {
        List<Option> pool = new ArrayList<>();
        for (long id = 1; id <= 10; id++) {
            pool.add(new Option(id, Kind.WORD, true, 0.5));
        }
        pool.addAll(pool(20, 20, 3).stream().map(o -> new Option(o.id() + 100, o.kind(), false, o.difficulty())).toList());

        assertThat(NewCardPicker.pick(pool, 5, 0.5, MIX, new Random(2))).containsExactly(1L, 2L, 3L, 4L, 5L);
    }

    @Test
    void overManySessionsAboutAFifthArePicturesAndAThirdAndABitPhrases() {
        List<Option> pool = pool(400, 300, 40);
        Map<Long, Option> byId = byId(pool);
        Random random = new Random(42);
        Map<Kind, Integer> seen = new java.util.EnumMap<>(Kind.class);
        int total = 0;
        for (int session = 0; session < 1500; session++) {
            for (long id : NewCardPicker.pick(pool, 6, 0.5, MIX, random)) {
                seen.merge(byId.get(id).kind(), 1, Integer::sum);
                total++;
            }
        }
        assertThat(seen.get(Kind.IMAGE) / (double) total).isBetween(0.17, 0.24);
        assertThat(seen.get(Kind.PHRASE) / (double) total).isBetween(0.31, 0.39);
        assertThat(seen.get(Kind.WORD) / (double) total).isBetween(0.40, 0.50);
    }

    @Test
    void aBatchOfThreeOrMoreAlwaysHasAPictureWhenThereIsOne() {
        List<Option> pool = pool(300, 200, 4);
        Map<Long, Option> byId = byId(pool);
        Random random = new Random(8);
        for (int size : new int[] {3, 4, 5, 6, 8, 10}) {
            for (int i = 0; i < 300; i++) {
                assertThat(NewCardPicker.pick(pool, size, 0.5, MIX, random)).as("batch of " + size)
                        .anyMatch(id -> byId.get(id).kind() == Kind.IMAGE);
            }
        }
    }

    @Test
    void noPictureIsInventedWhenThereAreNoneOrTheBatchIsTiny() {
        Random random = new Random(9);
        List<Option> without = pool(100, 100, 0);
        assertThat(NewCardPicker.pick(without, 6, 0.5, MIX, random)).hasSize(6);
        List<Option> few = pool(100, 100, 5);
        Map<Long, Option> byId = byId(few);
        int withPicture = 0;
        for (int i = 0; i < 400; i++) {
            if (NewCardPicker.pick(few, 2, 0.5, MIX, random).stream().anyMatch(id -> byId.get(id).kind() == Kind.IMAGE)) {
                withPicture++;
            }
        }
        assertThat(withPicture).as("a batch of two is not forced").isLessThan(400);
    }

    @Test
    void neverMoreCardsThanPlacesEvenForSmallBatches() {
        List<Option> pool = pool(100, 100, 20);
        Random random = new Random(10);
        for (int size = 1; size <= 8; size++) {
            for (int i = 0; i < 200; i++) {
                assertThat(NewCardPicker.pick(pool, size, 0.5, MIX, random)).hasSize(size).doesNotHaveDuplicates();
            }
        }
    }

    @Test
    void aKindThatRanOutHandsItsShareToTheOthers() {
        List<Option> pool = pool(30, 2, 0);

        List<Long> picked = NewCardPicker.pick(pool, 10, 0.5, MIX, new Random(3));

        assertThat(picked).hasSize(10).doesNotHaveDuplicates();
        assertThat(picked.stream().filter(id -> byId(pool).get(id).kind() == Kind.PHRASE)).hasSize(2);
    }

    @Test
    void neverMoreCardsThanThereAre() {
        assertThat(NewCardPicker.pick(pool(2, 1, 0), 10, 0.5, MIX, new Random(4))).hasSize(3);
        assertThat(NewCardPicker.pick(List.of(), 10, 0.5, MIX, new Random(4))).isEmpty();
    }

    @Test
    void goodAnswersBringHarderCardsAndMistakesBringEasierOnes() {
        List<Option> pool = pool(300, 200, 20);
        Map<Long, Option> byId = byId(pool);
        double easy = meanDifficulty(pool, byId, NewCardPicker.skill(List.of(Result.EASY, Result.EASY, Result.EASY, Result.EASY, Result.EASY, Result.EASY)));
        double middle = meanDifficulty(pool, byId, NewCardPicker.skill(List.of()));
        double struggling = meanDifficulty(pool, byId, NewCardPicker.skill(List.of(Result.STRUGGLED, Result.STRUGGLED, Result.STRUGGLED, Result.STRUGGLED, Result.HARD)));

        assertThat(easy).isGreaterThan(middle + 0.1);
        assertThat(middle).isGreaterThan(struggling + 0.1);
    }

    private static double meanDifficulty(List<Option> pool, Map<Long, Option> byId, double skill) {
        Random random = new Random(11);
        double sum = 0;
        int count = 0;
        for (int i = 0; i < 400; i++) {
            for (long id : NewCardPicker.pick(pool, 6, skill, MIX, random)) {
                sum += byId.get(id).difficulty();
                count++;
            }
        }
        return sum / count;
    }

    @Test
    void theSameSessionIsNotRepeatedEveryTime() {
        List<Option> pool = pool(300, 200, 20);
        Random random = new Random(5);
        java.util.Set<List<Long>> distinct = new java.util.HashSet<>();
        for (int i = 0; i < 30; i++) {
            distinct.add(NewCardPicker.pick(pool, 6, 0.5, MIX, random));
        }
        assertThat(distinct.size()).isGreaterThan(25);
    }

    @Test
    void noKindRepeatsMoreThanTwiceInARow() {
        List<Option> pool = pool(300, 100, 30);
        Map<Long, Option> byId = byId(pool);
        Random random = new Random(6);
        for (int i = 0; i < 200; i++) {
            List<Long> picked = NewCardPicker.pick(pool, 10, 0.5, MIX, random);
            for (int j = 2; j < picked.size(); j++) {
                Kind a = byId.get(picked.get(j - 2)).kind();
                Kind b = byId.get(picked.get(j - 1)).kind();
                Kind c = byId.get(picked.get(j)).kind();
                // only impossible when nothing else is left to put in between
                if (a == b && b == c) {
                    long others = picked.subList(j, picked.size()).stream().filter(id -> byId.get(id).kind() != c).count();
                    assertThat(others).as("a different kind was still available").isZero();
                }
            }
        }
    }

    @Test
    void breakRunsMovesADifferentKindForwardAndKeepsEverythingElse() {
        List<Kind> kinds = List.of(Kind.WORD, Kind.WORD, Kind.WORD, Kind.WORD, Kind.PHRASE, Kind.IMAGE, Kind.WORD);
        List<Integer> order = List.of(0, 1, 2, 3, 4, 5, 6);

        List<Integer> result = NewCardPicker.breakRuns(order, kinds::get);

        assertThat(result).containsExactlyInAnyOrderElementsOf(order);
        assertThat(result.subList(0, 2)).containsExactly(0, 1); // the most valuable cards keep their place
        assertThat(kinds.get(result.get(2))).isNotEqualTo(Kind.WORD);
    }

    @Test
    void breakRunsLeavesAlreadyVariedOrdersAlone() {
        List<Integer> order = List.of(0, 1, 2, 3);
        List<Kind> kinds = List.of(Kind.WORD, Kind.PHRASE, Kind.WORD, Kind.IMAGE);
        assertThat(NewCardPicker.breakRuns(order, kinds::get)).isEqualTo(order);
    }

    @Test
    void skillRisesWithEasyAnswersAndFallsWithMistakes() {
        assertThat(NewCardPicker.skill(List.of())).isEqualTo(0.5);
        assertThat(NewCardPicker.skill(List.of(Result.EASY))).isGreaterThan(0.5);
        assertThat(NewCardPicker.skill(List.of(Result.STRUGGLED))).isLessThan(0.5);
        assertThat(NewCardPicker.skill(List.of(Result.REMEMBERED, Result.REMEMBERED)))
                .isBetween(0.5, 0.7);
    }

    @Test
    void recentAnswersCountMoreThanOldOnes() {
        double recentlyEasy = NewCardPicker.skill(List.of(Result.EASY, Result.EASY, Result.STRUGGLED, Result.STRUGGLED));
        double recentlyHard = NewCardPicker.skill(List.of(Result.STRUGGLED, Result.STRUGGLED, Result.EASY, Result.EASY));
        assertThat(recentlyEasy).isGreaterThan(recentlyHard);
    }

    @Test
    void targetStaysWithinBounds() {
        assertThat(NewCardPicker.target(-1)).isEqualTo(0.1);
        assertThat(NewCardPicker.target(0)).isEqualTo(0.1);
        assertThat(NewCardPicker.target(1)).isEqualTo(0.9);
        assertThat(NewCardPicker.target(5)).isEqualTo(0.9);
    }

    @Test
    void kindsAreTold() {
        assertThat(NewCardPicker.kindOf(EntryType.IMAGE, 0)).isEqualTo(Kind.IMAGE);
        assertThat(NewCardPicker.kindOf(EntryType.NOTE, 6)).isEqualTo(Kind.PHRASE);
        assertThat(NewCardPicker.kindOf(EntryType.CARD, 3)).isEqualTo(Kind.PHRASE);
        assertThat(NewCardPicker.kindOf(EntryType.CARD, 2)).isEqualTo(Kind.WORD);
        assertThat(NewCardPicker.kindOf(EntryType.CARD, 1)).isEqualTo(Kind.WORD);
    }

    @Test
    void difficultyGrowsWithLengthWordsAndLevel() {
        double shortWord = NewCardPicker.difficulty(Kind.WORD, 0, 1, 5);
        double longWord = NewCardPicker.difficulty(Kind.WORD, 0, 1, 18);
        double sentence = NewCardPicker.difficulty(Kind.PHRASE, 0, 7, 45);
        double sameSentenceAdvanced = NewCardPicker.difficulty(Kind.PHRASE, 5, 7, 45);
        assertThat(shortWord).isLessThan(longWord);
        assertThat(longWord).isLessThan(sentence);
        assertThat(sentence).isLessThan(sameSentenceAdvanced);
        assertThat(sameSentenceAdvanced).isBetween(0.0, 1.0);
        assertThat(NewCardPicker.difficulty(Kind.IMAGE, 0, 0, 0)).isLessThan(NewCardPicker.difficulty(Kind.IMAGE, 5, 0, 0));
    }

    @Test
    void mixSharesAddUp() {
        assertThat(Mix.STANDARD.image() + Mix.STANDARD.phrase() + Mix.STANDARD.word()).isCloseTo(1.0, org.assertj.core.data.Offset.offset(1e-9));
        assertThat(Mix.STANDARD.word()).isCloseTo(0.45, org.assertj.core.data.Offset.offset(1e-9));
    }
}
