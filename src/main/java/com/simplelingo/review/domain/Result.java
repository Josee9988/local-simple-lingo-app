package com.simplelingo.review.domain;

/**
 * Outcome of one review, whichever exercise produced it. The two checkbox buttons give
 * {@link #REMEMBERED} and {@link #STRUGGLED}; {@link #EASY} is an optional extra key, and
 * {@link #HARD} comes from a typed answer that was right apart from a typo.
 */
public enum Result {
    /** "Me ha costado recordar" (or a wrong typed answer). */
    STRUGGLED(Rating.AGAIN),
    /** Typed with a small typo: recalled, but not cleanly. */
    HARD(Rating.HARD),
    /** "Recordado". */
    REMEMBERED(Rating.GOOD),
    /** "Fácil": recalled instantly; pushes the next review much further away. */
    EASY(Rating.EASY);

    private final Rating rating;

    Result(Rating rating) {
        this.rating = rating;
    }

    public Rating rating() {
        return rating;
    }

    public boolean isSuccess() {
        return this != STRUGGLED;
    }
}
