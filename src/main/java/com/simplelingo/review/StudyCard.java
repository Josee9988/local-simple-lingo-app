package com.simplelingo.review;

import com.simplelingo.entry.EntryView;
import com.simplelingo.entry.domain.Cloze;
import com.simplelingo.entry.domain.EntryType;
import com.simplelingo.review.domain.CardSchedule;
import com.simplelingo.review.domain.CardState;
import com.simplelingo.review.domain.Direction;
import com.simplelingo.review.domain.ExerciseLevel;
import com.simplelingo.review.domain.Result;
import com.simplelingo.review.domain.ReviewScheduler;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

/**
 * One card of a session, ready to show.
 *
 * @param answer the text to reveal for checkbox cards; {@code null} for typing cards, whose
 *               answer is checked on the server and only returned with the verdict
 */
@Schema(description = "A card ready to study")
public record StudyCard(
        long entryId,
        @Schema(description = "ISO 639-1 code of the language being studied", example = "it") String language,
        Direction direction,
        ExerciseLevel exercise,
        EntryType type,
        CardState state,
        String prompt,
        @Schema(description = "Text to reveal; null for typing cards (checked by the server)") String answer,
        @Schema(description = "Times this entry has been failed so far") int failures,
        @Schema(description = "Picture to show; only for IMAGE entries") String imageUrl,
        @Schema(description = "How long until the next review for each possible answer") Intervals intervals) {

    /**
     * When the card would come back for one particular answer.
     *
     * @param seconds time from now (approximate: ignores load balancing)
     * @param days    calendar days from today; 0 means later today, 1 means tomorrow
     */
    public record Next(long seconds, long days) {
    }

    /** Where the card would go for each possible answer. */
    public record Intervals(Next struggled, Next hard, Next remembered, Next easy) {
    }

    public static StudyCard of(ReviewState state, ReviewScheduler scheduler, Instant now, ZoneId zone) {
        var entry = state.getEntry();
        // A fill-in-the-blank is always asked the same way: the sentence with its hole, and the hidden word as the answer
        boolean cloze = entry.getType() != EntryType.IMAGE && Cloze.is(entry.getFront());
        boolean forward = cloze || state.getNextDirection() == Direction.FORWARD;
        boolean typing = state.getLevel() == ExerciseLevel.TYPING;
        String answer = cloze ? Cloze.expected(entry.getFront(), entry.getBack()) : forward ? entry.getBack() : entry.getFront();
        CardSchedule schedule = state.toSchedule();
        // Grades offered: two (plus "easy") for words, three for notes and pictures
        return new StudyCard(
                entry.getId(),
                entry.getLanguage(),
                forward ? Direction.FORWARD : Direction.BACKWARD,
                state.getLevel(),
                entry.getType(),
                state.getState(),
                cloze ? Cloze.prompt(entry.getFront()) : forward ? entry.getFront() : entry.getBack(),
                typing ? null : answer,
                state.getFailures(),
                EntryView.imageUrl(entry, "image"),
                new Intervals(
                        next(scheduler, schedule, entry.getType(), Result.STRUGGLED, now, zone),
                        next(scheduler, schedule, entry.getType(), Result.HARD, now, zone),
                        next(scheduler, schedule, entry.getType(), Result.REMEMBERED, now, zone),
                        next(scheduler, schedule, entry.getType(), Result.EASY, now, zone)));
    }

    private static Next next(ReviewScheduler scheduler, CardSchedule schedule, EntryType type, Result result,
                             Instant now, ZoneId zone) {
        Instant due = scheduler.review(schedule, type, result, now).dueAt();
        long days = ChronoUnit.DAYS.between(now.atZone(zone).toLocalDate(), due.atZone(zone).toLocalDate());
        return new Next(Math.max(0, Duration.between(now, due).toSeconds()), days);
    }
}
