package com.simplelingo.review;

import com.simplelingo.common.LocalizedException;
import com.simplelingo.config.SimpleLingoProperties;
import com.simplelingo.entry.Entry;
import com.simplelingo.entry.EntryNotFoundException;
import com.simplelingo.entry.domain.Cloze;
import com.simplelingo.entry.domain.EntryType;
import com.simplelingo.review.domain.AnswerMatcher;
import com.simplelingo.review.domain.AnswerMatcher.Verdict;
import com.simplelingo.review.domain.CardSchedule;
import com.simplelingo.review.domain.CardState;
import com.simplelingo.review.domain.Direction;
import com.simplelingo.review.domain.ExerciseLevel;
import com.simplelingo.review.domain.LoadBalancer;
import com.simplelingo.review.domain.Result;
import com.simplelingo.review.domain.ReviewScheduler;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReviewService {

    /**
     * What the learner did: a {@code result} (the grade they gave themselves) or an {@code answer} they typed, which the
     * server compares and grades.
     *
     * @param clientRef makes a retried submission count only once
     * @param direction side of the card that was on screen, and {@code exercise} how it was asked; {@code null}: whatever the
     *                  schedule says now. The card may have moved on since it was shown (another tab, an answer that was
     *                  waiting for the network), and an answer must be judged against the question that was asked
     * @param agoMs     how long ago it was answered, when it is not just now (it was waiting for the network)
     */
    public record Submission(long entryId, Result result, String answer, UUID clientRef, Integer durationMs,
                             Direction direction, ExerciseLevel exercise, Long agoMs) {
    }

    /** Longer than anything an entry can hold: more than this is not an answer. */
    private static final int MAX_ANSWER = 2000;

    /**
     * What happened and what comes next for this card.
     *
     * @param nextCard the card as it will look the next time it is studied (new direction, new intervals),
     *                 so a client can put a failed card back in its queue without asking again
     */
    public record Outcome(
            long entryId,
            Result result,
            Verdict verdict,
            String expected,
            Direction direction,
            ExerciseLevel exercise,
            CardState state,
            Instant nextDueAt,
            ExerciseLevel nextExercise,
            StudyCard nextCard) {
    }

    private final ReviewStateRepository states;
    private final ReviewLogRepository logs;
    private final ReviewScheduler scheduler;
    private final Clock clock;
    private final SimpleLingoProperties properties;
    private final MeterRegistry meters;

    public ReviewService(ReviewStateRepository states, ReviewLogRepository logs, ReviewScheduler scheduler,
                         Clock clock, SimpleLingoProperties properties, MeterRegistry meters) {
        this.meters = meters;
        this.states = states;
        this.logs = logs;
        this.scheduler = scheduler;
        this.clock = clock;
        this.properties = properties;
    }

    @Transactional
    public Outcome submit(Submission submission) {
        // locked: two answers for the same card (two tabs, a retry) are applied one after the other, never over each other
        ReviewState state = states.findForUpdate(submission.entryId())
                .orElseThrow(() -> new EntryNotFoundException(submission.entryId()));
        Entry entry = state.getEntry();

        Optional<ReviewLog> alreadyRecorded = submission.clientRef() == null
                ? Optional.empty() : logs.findByClientRef(submission.clientRef());
        if (alreadyRecorded.isPresent()) {
            return replay(alreadyRecorded.get(), state);
        }

        CardSchedule before = state.toSchedule();

        Direction direction = shownDirection(entry, submission.direction() == null ? before.nextDirection() : submission.direction());
        ExerciseLevel exercise = submission.exercise() == null ? before.level() : submission.exercise();
        String expected = expected(entry, direction);

        Verdict verdict = null;
        Result result;
        String typed = null;
        // A typing card is answered by typing; a card to reveal can also be answered that way, by choice (the learner sent an
        // answer instead of a grade). Either way the server compares and grades it. A grade alone is always taken as it is.
        if (submission.answer() != null && (submission.result() == null || exercise == ExerciseLevel.TYPING)) {
            typed = cleanAnswer(submission.answer());
            // (the translation shown next to the hidden word is not part of the answer)
            verdict = AnswerMatcher.match(typed, isCloze(entry) ? Cloze.answer(entry.getFront()) : expected);
            // A clean answer is a plain success; a typo means it was recalled, but not cleanly.
            result = switch (verdict) {
                case EXACT -> Result.REMEMBERED;
                case TYPO -> Result.HARD;
                case WRONG -> Result.STRUGGLED;
            };
        } else {
            result = submission.result();
            if (result == null) {
                throw new LocalizedException("error.resultRequired");
            }
            if (result == Result.HARD && !entry.getType().gradedInThreeLevels()) {
                throw new LocalizedException("error.halfOnlyForNotes");
            }
        }

        Instant now = clock.instant();
        Instant at = answeredAt(submission.agoMs(), state, now);
        // the other side comes next: the other one of what was shown
        CardSchedule after = balance(scheduler.review(before.withNextDirection(direction), entry.getType(), result, at), entry.getId(), at);
        state.applyReview(after, result.isSuccess());
        logs.save(new ReviewLog(entry.getId(), at, direction, exercise, result, typed,
                before.state(), after.state(), after.stability(), submission.clientRef(), duration(submission.durationMs())));

        // Prometheus: simplelingo_reviews_total{result,exercise,direction}
        meters.counter("simplelingo.reviews",
                "result", result.name(), "exercise", exercise.name(), "direction", direction.name()).increment();

        return new Outcome(entry.getId(), result, verdict, expected, direction, exercise,
                after.state(), after.dueAt(), after.level(), card(state, now));
    }

    /** Pictures and sentences with a hole are only ever asked one way round. */
    private static Direction shownDirection(Entry entry, Direction asked) {
        return entry.getType() == EntryType.IMAGE || isCloze(entry) ? Direction.FORWARD : asked;
    }

    private static boolean isCloze(Entry entry) {
        return entry.getType() != EntryType.IMAGE && Cloze.is(entry.getFront());
    }

    private static String expected(Entry entry, Direction direction) {
        if (isCloze(entry)) {
            return Cloze.expected(entry.getFront(), entry.getBack());
        }
        return direction == Direction.FORWARD ? entry.getBack() : entry.getFront();
    }

    /** What was typed, without the character PostgreSQL cannot store and no longer than any entry. */
    private static String cleanAnswer(String answer) {
        String clean = answer.replace("\u0000", "");
        return clean.length() > MAX_ANSWER ? clean.substring(0, MAX_ANSWER) : clean;
    }

    /** When it was answered: an answer that waited for the network belongs to its own day, but never before the previous one. */
    private static Instant answeredAt(Long agoMs, ReviewState state, Instant now) {
        if (agoMs == null || agoMs <= 0) {
            return now;
        }
        Instant earliest = state.getLastReviewedAt() != null ? state.getLastReviewedAt() : state.getEntry().getCreatedAt();
        Instant at = agoMs > Duration.between(Instant.EPOCH, now).toMillis() ? Instant.EPOCH : now.minusMillis(agoMs);
        return at.isBefore(earliest) ? (earliest.isAfter(now) ? now : earliest) : at;
    }

    /** The time a review took, as long as it is believable: a card left open all night says nothing about how long it takes. */
    private static Integer duration(Integer millis) {
        return millis == null || millis < 0 ? null : Math.min(millis, 120_000);
    }

    /** A retried submission: nothing is applied twice, the client gets the same verdict and the current picture. */
    private Outcome replay(ReviewLog log, ReviewState state) {
        Instant now = clock.instant();
        String expected = expected(state.getEntry(), log.getDirection());
        Verdict verdict = log.getTypedAnswer() == null ? null : switch (log.getResult()) {
            case REMEMBERED, EASY -> Verdict.EXACT;
            case HARD -> Verdict.TYPO;
            case STRUGGLED -> Verdict.WRONG;
        };
        return new Outcome(log.getEntryId(), log.getResult(), verdict, expected, log.getDirection(), log.getExerciseLevel(),
                state.getState(), state.getDueAt(), state.getLevel(), card(state, now));
    }

    private StudyCard card(ReviewState state, Instant now) {
        return StudyCard.of(state, scheduler, now, clock.getZone());
    }

    /**
     * Moves a graduated card's due date, within a small tolerance, to the least busy day
     * so reviews do not pile up (see {@link LoadBalancer}).
     */
    private CardSchedule balance(CardSchedule schedule, long entryId, Instant now) {
        if (schedule.state() != CardState.REVIEW) {
            return schedule;
        }
        ZoneId zone = clock.getZone();
        LocalDate today = now.atZone(zone).toLocalDate();
        LocalDate ideal = schedule.dueAt().atZone(zone).toLocalDate();
        int tolerance = LoadBalancer.toleranceDays(ChronoUnit.DAYS.between(today, ideal));
        if (tolerance == 0) {
            return schedule;
        }
        LocalDate day = LoadBalancer.pick(ideal, tolerance, today.plusDays(1),
                today.plusDays(properties.scheduler().maxIntervalDays()),
                d -> states.countDueBetween(
                        d.atStartOfDay(zone).toInstant(), d.plusDays(1).atStartOfDay(zone).toInstant(), entryId));
        return schedule.withDueAt(day.atStartOfDay(zone).toInstant());
    }
}
