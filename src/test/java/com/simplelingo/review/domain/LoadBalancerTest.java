package com.simplelingo.review.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.Map;
import org.junit.jupiter.api.Test;

class LoadBalancerTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 3, 10);

    @Test
    void shortIntervalsAreNeverMoved() {
        assertThat(LoadBalancer.toleranceDays(1)).isZero();
        assertThat(LoadBalancer.toleranceDays(2)).isZero();
    }

    @Test
    void toleranceGrowsWithTheIntervalButIsCapped() {
        assertThat(LoadBalancer.toleranceDays(3)).isEqualTo(1);
        assertThat(LoadBalancer.toleranceDays(10)).isEqualTo(2);
        assertThat(LoadBalancer.toleranceDays(30)).isEqualTo(3);
        assertThat(LoadBalancer.toleranceDays(100)).isEqualTo(5);
        assertThat(LoadBalancer.toleranceDays(365)).isEqualTo(7);
    }

    @Test
    void keepsTheIdealDayWhenEveryDayIsEquallyBusy() {
        LocalDate ideal = TODAY.plusDays(10);
        assertThat(LoadBalancer.pick(ideal, 2, TODAY.plusDays(1), TODAY.plusDays(365), d -> 4)).isEqualTo(ideal);
    }

    @Test
    void movesToTheQuietestDayInTheWindow() {
        LocalDate ideal = TODAY.plusDays(10);
        Map<LocalDate, Integer> load = Map.of(
                ideal.minusDays(2), 9, ideal.minusDays(1), 7, ideal, 8, ideal.plusDays(1), 2, ideal.plusDays(2), 5);
        assertThat(LoadBalancer.pick(ideal, 2, TODAY.plusDays(1), TODAY.plusDays(365), d -> load.getOrDefault(d, 0)))
                .isEqualTo(ideal.plusDays(1));
    }

    @Test
    void onATieTheClosestThenTheEarlierDayWins() {
        LocalDate ideal = TODAY.plusDays(10);
        Map<LocalDate, Integer> load = Map.of(ideal, 5, ideal.minusDays(1), 1, ideal.plusDays(1), 1);
        assertThat(LoadBalancer.pick(ideal, 1, TODAY.plusDays(1), TODAY.plusDays(365), d -> load.getOrDefault(d, 5)))
                .isEqualTo(ideal.minusDays(1));
    }

    @Test
    void neverGoesBeforeTomorrowOrAfterTheMaximum() {
        LocalDate ideal = TODAY.plusDays(2);
        // Today (ideal - 2) is empty but not allowed; days beyond the cap are empty too.
        Map<LocalDate, Integer> load = Map.of(TODAY, 0, TODAY.plusDays(1), 3, ideal, 3, ideal.plusDays(1), 3, ideal.plusDays(2), 0);
        LocalDate picked = LoadBalancer.pick(ideal, 2, TODAY.plusDays(1), TODAY.plusDays(3), d -> load.getOrDefault(d, 0));
        assertThat(picked).isBetween(TODAY.plusDays(1), TODAY.plusDays(3));
        assertThat(picked).isNotEqualTo(TODAY);
    }

    @Test
    void fallsBackToTheIdealDayWhenNothingFitsTheRange() {
        LocalDate ideal = TODAY.plusDays(5);
        assertThat(LoadBalancer.pick(ideal, 1, TODAY.plusDays(20), TODAY.plusDays(30), d -> 0)).isEqualTo(ideal);
    }
}
