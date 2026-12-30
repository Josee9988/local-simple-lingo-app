package com.simplelingo.review.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.simplelingo.entry.domain.EntryType;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

/**
 * Runs a virtual learner for a year against the real scheduler. The learner remembers a card with
 * exactly the probability FSRS predicts, so if the scheduling is sound the retention it measures must
 * land close to the 90% target, the workload must fall as cards mature, and intervals must keep growing.
 */
class LearnerSimulationTest {

    private static final ZoneId ZONE = ZoneId.of("Europe/Madrid");
    private static final LocalDate DAY_ONE = LocalDate.of(2026, 1, 1);
    private static final int CARDS = 150;
    private static final int DAYS = 365;

    private record Run(double retention, int firstQuarterReviews, int lastQuarterReviews, double meanStabilityDays,
                       long longestIntervalDays) {
    }

    private Run simulate(double desiredRetention, long seed) {
        ReviewScheduler scheduler = new ReviewScheduler(
                new SchedulerSettings(desiredRetention, 365, java.time.Duration.ofMinutes(10), 7, 2), ZONE);
        Random random = new Random(seed);
        List<CardSchedule> cards = new ArrayList<>();
        for (int i = 0; i < CARDS; i++) {
            cards.add(CardSchedule.fresh(DAY_ONE.atStartOfDay(ZONE).toInstant()));
        }

        int graduatedReviews = 0;
        int graduatedRemembered = 0;
        int first = 0;
        int last = 0;
        long longest = 0;
        for (int day = 0; day < DAYS; day++) {
            for (int hour : new int[] {9, 20}) { // twice a day so 10-minute relearning steps come round
                Instant now = DAY_ONE.plusDays(day).atTime(hour, 0).atZone(ZONE).toInstant();
                for (int i = 0; i < cards.size(); i++) {
                    CardSchedule card = cards.get(i);
                    if (card.dueAt().isAfter(now)) {
                        continue;
                    }
                    double chance = scheduler.retrievability(card, now);
                    boolean remembered = card.state() == CardState.NEW || random.nextDouble() < chance;
                    CardSchedule next = scheduler.review(card, EntryType.CARD,
                            remembered ? Result.REMEMBERED : Result.STRUGGLED, now);
                    if (card.state() == CardState.REVIEW) {
                        graduatedReviews++;
                        if (remembered) {
                            graduatedRemembered++;
                        }
                    }
                    if (day < 90) {
                        first++;
                    } else if (day >= DAYS - 90) {
                        last++;
                    }
                    longest = Math.max(longest, java.time.Duration.between(now, next.dueAt()).toDays());
                    cards.set(i, next);
                }
            }
        }
        double meanStability = cards.stream().mapToDouble(c -> c.stability() == null ? 0 : c.stability()).average().orElse(0);
        return new Run((double) graduatedRemembered / graduatedReviews, first, last, meanStability, longest);
    }

    @Test
    void measuredRetentionLandsNearTheTarget() {
        Run run = simulate(0.90, 1);
        assertThat(run.retention()).as("retention of graduated cards").isBetween(0.86, 0.95);
    }

    @Test
    void aHigherTargetBuysHigherRetentionAtTheCostOfMoreReviews() {
        Run relaxed = simulate(0.80, 2);
        Run strict = simulate(0.95, 2);
        assertThat(strict.retention()).isGreaterThan(relaxed.retention());
        assertThat(strict.firstQuarterReviews() + strict.lastQuarterReviews())
                .isGreaterThan(relaxed.firstQuarterReviews() + relaxed.lastQuarterReviews());
    }

    @Test
    void theWorkloadFallsAsCardsMatureAndIntervalsKeepGrowing() {
        Run run = simulate(0.90, 3);
        assertThat(run.lastQuarterReviews()).as("reviews in the last 90 days vs the first 90")
                .isLessThan(run.firstQuarterReviews() / 2);
        assertThat(run.meanStabilityDays()).isGreaterThan(60);
        assertThat(run.longestIntervalDays()).isGreaterThan(90);
    }
}
