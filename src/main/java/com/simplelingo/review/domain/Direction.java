package com.simplelingo.review.domain;

/** FORWARD shows the front (Italian) and asks for the back; BACKWARD is the reverse. */
public enum Direction {
    FORWARD,
    BACKWARD;

    public Direction opposite() {
        return this == FORWARD ? BACKWARD : FORWARD;
    }
}
