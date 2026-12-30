package com.simplelingo.review.domain;

import java.time.Duration;

/**
 * Tunable study parameters.
 *
 * @param desiredRetention       FSRS target probability of recall at the due date
 * @param maxIntervalDays        upper bound for any interval
 * @param learningStep           delay before re-testing a card that was just failed
 * @param typingMinStabilityDays stability a short card needs before it is asked in typing mode
 * @param typingMinStreak        consecutive successes a short card needs before typing mode
 */
public record SchedulerSettings(
        double desiredRetention,
        int maxIntervalDays,
        Duration learningStep,
        double typingMinStabilityDays,
        int typingMinStreak) {

    public static SchedulerSettings defaults() {
        return new SchedulerSettings(0.90, 365, Duration.ofMinutes(10), 7.0, 2);
    }
}
