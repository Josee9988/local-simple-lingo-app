package com.simplelingo.entry.domain;

/**
 * What an entry is. All kinds live in the same review system.
 * <ul>
 *   <li>{@link #CARD}: a word or short phrase (fewer than five words), graded remembered / struggled.</li>
 *   <li>{@link #NOTE}: a long phrase or paragraph, graded understood / half / not understood.</li>
 *   <li>{@link #IMAGE}: a photo or screenshot of notes, graded like a note.</li>
 * </ul>
 */
public enum EntryType {
    CARD,
    NOTE,
    IMAGE;

    /** Notes and images are understood to different degrees, so they get a middle grade between yes and no. */
    public boolean gradedInThreeLevels() {
        return this != CARD;
    }
}
