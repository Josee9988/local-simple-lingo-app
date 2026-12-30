package com.simplelingo.profile;

/** CEFR proficiency levels, in order. */
public enum Level {
    A1, A2, B1, B2, C1, C2;

    public boolean atMost(Level other) {
        return compareTo(other) <= 0;
    }

    public Level next() {
        return values()[Math.min(ordinal() + 1, values().length - 1)];
    }
}
