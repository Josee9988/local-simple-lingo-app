package com.simplelingo.review.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.data.Offset.offset;

import org.junit.jupiter.api.Test;

class FsrsTest {

    private final Fsrs fsrs = new Fsrs(0.9);

    @Test
    void retrievabilityIsNinetyPercentWhenElapsedEqualsStability() {
        assertThat(fsrs.retrievability(5, 5)).isCloseTo(0.9, offset(1e-9));
        assertThat(fsrs.retrievability(0, 5)).isEqualTo(1.0);
    }

    @Test
    void retrievabilityDecaysWithTime() {
        assertThat(fsrs.retrievability(1, 5)).isGreaterThan(fsrs.retrievability(10, 5));
        assertThat(fsrs.retrievability(10, 5)).isGreaterThan(fsrs.retrievability(10, 2));
    }

    @Test
    void intervalEqualsStabilityAtNinetyPercentRetention() {
        assertThat(fsrs.intervalDays(7.5)).isCloseTo(7.5, offset(1e-9));
    }

    @Test
    void higherDesiredRetentionMeansShorterIntervals() {
        assertThat(new Fsrs(0.95).intervalDays(10)).isLessThan(new Fsrs(0.85).intervalDays(10));
    }

    @Test
    void initialStabilityFollowsTheDefaultWeights() {
        assertThat(fsrs.initial(Rating.AGAIN).stability()).isCloseTo(0.40255, offset(1e-9));
        assertThat(fsrs.initial(Rating.GOOD).stability()).isCloseTo(3.173, offset(1e-9));
    }

    @Test
    void failingFirstReviewIsHarderThanPassingIt() {
        assertThat(fsrs.initial(Rating.AGAIN).difficulty()).isGreaterThan(fsrs.initial(Rating.GOOD).difficulty());
    }

    @Test
    void difficultyStaysWithinBounds() {
        MemoryState state = fsrs.initial(Rating.AGAIN);
        for (int i = 0; i < 50; i++) {
            state = fsrs.next(state, 3, Rating.AGAIN);
            assertThat(state.difficulty()).isBetween(1.0, 10.0);
        }
        for (int i = 0; i < 50; i++) {
            state = fsrs.next(state, 3, Rating.EASY);
            assertThat(state.difficulty()).isBetween(1.0, 10.0);
        }
    }

    @Test
    void recallingOnTimeIncreasesStability() {
        MemoryState first = fsrs.initial(Rating.GOOD);
        MemoryState second = fsrs.next(first, first.stability(), Rating.GOOD);
        MemoryState third = fsrs.next(second, second.stability(), Rating.GOOD);
        assertThat(second.stability()).isGreaterThan(first.stability());
        assertThat(third.stability()).isGreaterThan(second.stability());
    }

    @Test
    void recallingLaterGrowsStabilityMoreThanRecallingEarlier() {
        MemoryState state = fsrs.initial(Rating.GOOD);
        MemoryState early = fsrs.next(state, 2, Rating.GOOD);
        MemoryState late = fsrs.next(state, 20, Rating.GOOD);
        assertThat(late.stability()).isGreaterThan(early.stability());
    }

    @Test
    void forgettingNeverIncreasesStability() {
        MemoryState state = fsrs.next(fsrs.initial(Rating.GOOD), 3, Rating.GOOD);
        MemoryState forgotten = fsrs.next(state, 10, Rating.AGAIN);
        assertThat(forgotten.stability()).isLessThanOrEqualTo(state.stability());
        assertThat(forgotten.difficulty()).isGreaterThan(state.difficulty());
    }

    @Test
    void easyGrowsMoreThanGoodAndHardLess() {
        MemoryState state = fsrs.next(fsrs.initial(Rating.GOOD), 3, Rating.GOOD);
        double hard = fsrs.next(state, 8, Rating.HARD).stability();
        double good = fsrs.next(state, 8, Rating.GOOD).stability();
        double easy = fsrs.next(state, 8, Rating.EASY).stability();
        assertThat(hard).isLessThan(good);
        assertThat(good).isLessThan(easy);
    }

    @Test
    void sameDayReviewUsesShortTermStability() {
        MemoryState state = new MemoryState(1.0, 5.0);
        assertThat(fsrs.next(state, 0.01, Rating.GOOD).stability()).isGreaterThanOrEqualTo(1.0);
        assertThat(fsrs.next(state, 0.01, Rating.AGAIN).stability()).isLessThan(1.0);
    }

    @Test
    void rejectsInvalidConfiguration() {
        assertThatThrownBy(() -> new Fsrs(1.0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Fsrs(new double[3], 0.9)).isInstanceOf(IllegalArgumentException.class);
    }
}
