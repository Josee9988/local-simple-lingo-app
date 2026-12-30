package com.simplelingo.session;

public enum SessionMode {
    /** The daily quiz: about a minute and a half of the cards that matter most right now. */
    SMART,
    /** "Keep going": due cards, then new ones beyond the daily allowance, weak spots and cards about to be due. */
    PRACTICE,
    /** Practice what you fail most, due or not. */
    FAILED
}
