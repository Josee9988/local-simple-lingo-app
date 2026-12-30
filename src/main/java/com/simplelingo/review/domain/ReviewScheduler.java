package com.simplelingo.review.domain;

import com.simplelingo.entry.domain.EntryType;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

/**
 * Turns "what happened in this review" into the next {@link CardSchedule}.
 *
 * <p>Rules, all deliberate learning choices:
 * <ul>
 *   <li><b>Direction alternates after every review</b>, so a failed card always comes back the other
 *       way round. New cards start recognising (front to back), which is the easier direction.</li>
 *   <li><b>Failures re-test the same day</b> after a short learning step; successes are scheduled for
 *       the start of a future day.</li>
 *   <li><b>Typing is earned</b>: only short cards, only once stable and remembered repeatedly, and any
 *       failure sends the card back to the checkbox.</li>
 * </ul>
 */
public final class ReviewScheduler {

    private static final double SECONDS_PER_DAY = 86_400.0;

    private volatile Fsrs fsrs;
    private volatile double desiredRetention;
    private final SchedulerSettings settings;
    private final ZoneId zone;

    public ReviewScheduler(SchedulerSettings settings, ZoneId zone) {
        desiredRetention(settings.desiredRetention());
        this.settings = settings;
        this.zone = zone;
    }

    /** Changes how likely you want to be to remember a card when it comes back; it applies to the next reviews. */
    public void desiredRetention(double retention) {
        this.fsrs = new Fsrs(retention);
        this.desiredRetention = retention;
    }

    public double desiredRetention() {
        return desiredRetention;
    }

    public CardSchedule review(CardSchedule current, EntryType type, Result result, Instant now) {
        Rating rating = result.rating();
        MemoryState memory = current.state() == CardState.NEW
                ? fsrs.initial(rating)
                : fsrs.next(current.memory(), elapsedForUpdate(current, now), rating);

        CardState state = nextState(current.state(), result);
        int lapses = current.lapses() + (current.state() == CardState.REVIEW && !result.isSuccess() ? 1 : 0);
        int streak = result.isSuccess() ? current.streak() + 1 : 0;

        return new CardSchedule(
                state,
                memory.stability(),
                memory.difficulty(),
                lapses,
                streak,
                now,
                dueAt(state, memory, now),
                nextDirection(current, type),
                nextLevel(type, state, memory, streak, result));
    }

    /** Words and notes alternate sides; a picture only makes sense one way round (picture, then what it says). */
    private static Direction nextDirection(CardSchedule current, EntryType type) {
        return type == EntryType.IMAGE ? Direction.FORWARD : current.nextDirection().opposite();
    }

    /** Probability of recalling the card right now; {@code 1.0} for cards that were never reviewed. */
    public double retrievability(CardSchedule schedule, Instant now) {
        if (schedule.state() == CardState.NEW) {
            return 1.0;
        }
        return fsrs.retrievability(elapsedDays(schedule.lastReviewedAt(), now), schedule.stability());
    }

    private CardState nextState(CardState current, Result result) {
        if (result.isSuccess()) {
            return CardState.REVIEW;
        }
        return current == CardState.REVIEW || current == CardState.RELEARNING
                ? CardState.RELEARNING
                : CardState.LEARNING;
    }

    private Instant dueAt(CardState state, MemoryState memory, Instant now) {
        if (state.isShortTerm()) {
            return now.plus(settings.learningStep());
        }
        long days = Math.round(fsrs.intervalDays(memory.stability()));
        days = Math.min(Math.max(days, 1), settings.maxIntervalDays());
        return now.atZone(zone).toLocalDate().plusDays(days).atStartOfDay(zone).toInstant();
    }

    private ExerciseLevel nextLevel(EntryType type, CardState state, MemoryState memory, int streak, Result result) {
        boolean earned = type == EntryType.CARD
                && result.isSuccess()
                && state == CardState.REVIEW
                && streak >= settings.typingMinStreak()
                && memory.stability() >= settings.typingMinStabilityDays();
        return earned ? ExerciseLevel.TYPING : ExerciseLevel.CHECKBOX;
    }

    /**
     * Graduated cards are due at the start of a day, so they count whole calendar days and never take
     * FSRS's same-day path by accident (reviewed at 23:00, due at midnight). A genuine second review on
     * the same day (practice mode) and cards in a learning step use the real fractional time.
     */
    private double elapsedForUpdate(CardSchedule current, Instant now) {
        double elapsed = elapsedDays(current.lastReviewedAt(), now);
        if (current.state().isShortTerm()) {
            return elapsed;
        }
        LocalDate last = current.lastReviewedAt().atZone(zone).toLocalDate();
        LocalDate today = now.atZone(zone).toLocalDate();
        return last.equals(today) ? elapsed : Math.max(ChronoUnit.DAYS.between(last, today), 1);
    }

    private static double elapsedDays(Instant from, Instant to) {
        return Duration.between(from, to).toMillis() / 1000.0 / SECONDS_PER_DAY;
    }
}
