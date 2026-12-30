package com.simplelingo.review.domain;

public enum CardState {
    /** Never reviewed. */
    NEW,
    /** Failed on its first review; waiting for a short re-test. */
    LEARNING,
    /** Graduated: scheduled in days. */
    REVIEW,
    /** Forgotten after graduating; waiting for a short re-test. */
    RELEARNING;

    public boolean isShortTerm() {
        return this == LEARNING || this == RELEARNING;
    }
}
