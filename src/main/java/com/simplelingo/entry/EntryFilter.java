package com.simplelingo.entry;

/** Quick views of the list. */
public enum EntryFilter {
    ALL,
    /** Graduated or relearning entries whose time has come. */
    DUE,
    NEW,
    /** First failed, or forgotten after graduating. */
    LEARNING,
    /** Graduated. */
    REVIEW,
    /** Failed at least once. */
    FAILED,
    /** High FSRS difficulty. */
    HARD,
    /** Forgotten many times: probably worth rewording. */
    LEECH,
    SUSPENDED,
    /** Written or imported by the learner: hides the starter material. */
    OWN,
    /** Only the starter material. */
    STARTER
}
