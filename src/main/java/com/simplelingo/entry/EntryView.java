package com.simplelingo.entry;

import com.simplelingo.entry.domain.EntryType;
import com.simplelingo.review.ReviewState;
import com.simplelingo.review.domain.CardState;
import com.simplelingo.review.domain.ExerciseLevel;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

/** Entry plus its study state, as shown in the list. */
@Schema(description = "An entry with its study state")
public record EntryView(
        long id,
        @Schema(description = "ISO 639-1 code of the language this entry belongs to", example = "it") String language,
        String front,
        String back,
        EntryType type,
        @Schema(description = "True when the type was set by hand instead of by length") boolean typeOverridden,
        CardState state,
        @Schema(description = "Exercise the next review will use") ExerciseLevel level,
        Instant dueAt,
        Instant lastReviewedAt,
        @Schema(description = "Times it was forgotten after graduating") int lapses,
        @Schema(description = "Total reviews") int reviews,
        @Schema(description = "Reviews that were failed") int failures,
        @Schema(description = "FSRS difficulty, 1 to 10; null while new") Double difficulty,
        @Schema(description = "FSRS stability in days; null while new") Double stability,
        @Schema(description = "Probability of remembering it right now, 0 to 1; null while new") Double recall,
        @Schema(description = "Forgotten so often that it probably needs rewording") boolean leech,
        @Schema(description = "Paused: never offered in sessions") boolean suspended,
        Instant createdAt,
        @Schema(description = "Where the picture is served; only for IMAGE entries") String imageUrl,
        @Schema(description = "Small preview of the picture; only for IMAGE entries") String thumbnailUrl,
        @Schema(description = "True when it comes from the starter material instead of being written or imported by you") boolean starter,
        @Schema(description = "The starter pack it comes from; null when it is yours") String packId,
        @Schema(description = "Your labels for it, lower case") java.util.List<String> tags) {

    /** Where a picture is served. The address changes with the picture: ids are used again after restoring a backup, and browsers keep pictures for a year. */
    public static String imageUrl(Entry entry, String kind) {
        return entry.getType() == EntryType.IMAGE ? "/api/entries/" + entry.getId() + "/" + kind + "?v=" + entry.getImageVersion() : null;
    }

    public static EntryView of(ReviewState state, Double recall, boolean leech) {
        Entry entry = state.getEntry();
        return new EntryView(
                entry.getId(),
                entry.getLanguage(),
                entry.getFront(),
                entry.getBack(),
                entry.getType(),
                entry.isTypeOverridden(),
                state.getState(),
                state.getLevel(),
                state.getDueAt(),
                state.getLastReviewedAt(),
                state.getLapses(),
                state.getReviews(),
                state.getFailures(),
                state.getDifficulty(),
                state.getStability(),
                recall,
                leech,
                state.isSuspended(),
                entry.getCreatedAt(),
                imageUrl(entry, "image"),
                imageUrl(entry, "thumbnail"),
                entry.getPackId() != null,
                entry.getPackId(),
                entry.getTags());
    }
}
