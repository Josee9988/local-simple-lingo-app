package com.simplelingo.entry;

public enum EntrySort {
    /** The order set by hand (newest on top until you move things). */
    MANUAL,
    NEWEST,
    OLDEST,
    ALPHABETICAL,
    /** Most failures first. */
    FAILED,
    /** Highest difficulty first. */
    HARD,
    /** Least likely to be remembered right now first. */
    RECALL,
    /** Soonest due first. */
    DUE
}
