package com.simplelingo.review.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.data.Offset.offset;

import java.util.Random;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/** Invariants that must hold for any review history, checked on thousands of seeded random ones. */
class FsrsPropertyTest {

    private static final Rating[] RATINGS = Rating.values();

    @Test
    void memoryStaysSaneOverRandomReviewHistories() {
        Random random = new Random(20260310);
        Fsrs fsrs = new Fsrs(0.9);
        for (int history = 0; history < 3000; history++) {
            MemoryState memory = fsrs.initial(RATINGS[random.nextInt(4)]);
            for (int step = 0; step < 40; step++) {
                double elapsed = random.nextDouble() < 0.2 ? random.nextDouble() * 0.9 : 1 + random.nextDouble() * 90;
                Rating rating = RATINGS[random.nextInt(4)];
                MemoryState next = fsrs.next(memory, elapsed, rating);

                assertThat(next.stability()).isFinite().isPositive().isLessThan(1e7);
                assertThat(next.difficulty()).isBetween(1.0, 10.0);
                if (rating == Rating.AGAIN) {
                    assertThat(next.stability()).as("forgetting never makes a memory stronger")
                            .isLessThanOrEqualTo(memory.stability() + 1e-9);
                }
                if (rating != Rating.AGAIN && elapsed >= 1) {
                    assertThat(next.stability()).as("remembering never makes it weaker")
                            .isGreaterThanOrEqualTo(memory.stability() - 1e-9);
                }
                memory = next;
            }
        }
    }

    @Test
    void failingAlwaysRaisesDifficultyAndSucceedingEasilyLowersIt() {
        Fsrs fsrs = new Fsrs(0.9);
        for (double difficulty = 1.5; difficulty < 10; difficulty += 0.7) {
            MemoryState memory = new MemoryState(10, difficulty);
            assertThat(fsrs.next(memory, 10, Rating.AGAIN).difficulty()).isGreaterThan(difficulty);
            assertThat(fsrs.next(memory, 10, Rating.EASY).difficulty()).isLessThan(difficulty);
        }
    }

    @Test
    void harderCardsGrowMoreSlowly() {
        Fsrs fsrs = new Fsrs(0.9);
        double previous = Double.MAX_VALUE;
        for (double difficulty = 1; difficulty <= 10; difficulty += 1) {
            double grown = fsrs.next(new MemoryState(8, difficulty), 8, Rating.GOOD).stability();
            assertThat(grown).isLessThan(previous);
            previous = grown;
        }
    }

    static Stream<Double> retentions() {
        return Stream.of(0.7, 0.8, 0.85, 0.9, 0.95, 0.97);
    }

    @ParameterizedTest
    @MethodSource("retentions")
    void theIntervalIsExactlyWhenRecallDropsToTheDesiredRetention(double retention) {
        Fsrs fsrs = new Fsrs(retention);
        for (double stability : new double[] {0.4, 1, 3.2, 17, 120, 900}) {
            assertThat(fsrs.retrievability(fsrs.intervalDays(stability), stability)).isCloseTo(retention, offset(1e-9));
        }
    }

    @Test
    void recallDecaysMonotonicallyWithTimeAndImprovesWithStability() {
        Fsrs fsrs = new Fsrs(0.9);
        double last = 1.0;
        for (double days = 0; days <= 365; days += 5) {
            double r = fsrs.retrievability(days, 20);
            assertThat(r).isLessThanOrEqualTo(last);
            assertThat(r).isBetween(0.0, 1.0);
            last = r;
        }
        assertThat(fsrs.retrievability(30, 100)).isGreaterThan(fsrs.retrievability(30, 10));
    }

    @Test
    void negativeElapsedTimeIsTreatedAsZero() {
        assertThat(new Fsrs(0.9).retrievability(-3, 5)).isEqualTo(1.0);
    }
}
