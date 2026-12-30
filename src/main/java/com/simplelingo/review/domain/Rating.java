package com.simplelingo.review.domain;

/** FSRS grades; {@link Result} says which one each answer gives. */
public enum Rating {
    AGAIN(1),
    HARD(2),
    GOOD(3),
    EASY(4);

    private final int value;

    Rating(int value) {
        this.value = value;
    }

    public int value() {
        return value;
    }
}
