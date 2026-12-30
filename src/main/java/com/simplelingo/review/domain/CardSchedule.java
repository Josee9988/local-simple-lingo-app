package com.simplelingo.review.domain;

import java.time.Instant;

/**
 * Everything the scheduler knows about one entry: FSRS memory plus the study plan
 * (when it is due, in which direction and with which exercise it comes next).
 * Stability and difficulty are {@code null} while the card is NEW.
 */
public record CardSchedule(
        CardState state,
        Double stability,
        Double difficulty,
        int lapses,
        int streak,
        Instant lastReviewedAt,
        Instant dueAt,
        Direction nextDirection,
        ExerciseLevel level) {

    /** Schedule of a freshly created entry: due immediately, forward, checkbox. */
    public static CardSchedule fresh(Instant now) {
        return new CardSchedule(CardState.NEW, null, null, 0, 0, null, now, Direction.FORWARD, ExerciseLevel.CHECKBOX);
    }

    public CardSchedule withDueAt(Instant newDueAt) {
        return new CardSchedule(state, stability, difficulty, lapses, streak, lastReviewedAt, newDueAt, nextDirection, level);
    }

    public CardSchedule withNextDirection(Direction direction) {
        return new CardSchedule(state, stability, difficulty, lapses, streak, lastReviewedAt, dueAt, direction, level);
    }

    public MemoryState memory() {
        return stability == null ? null : new MemoryState(stability, difficulty);
    }
}
