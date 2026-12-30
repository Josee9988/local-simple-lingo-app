package com.simplelingo.entry.domain;

import com.simplelingo.common.text.TextNormalizer;

/**
 * An entry is a short card when neither side reaches {@value #NOTE_MIN_WORDS} words,
 * and a long note otherwise. Languages are irrelevant: both sides are counted.
 */
public final class EntryClassifier {

    public static final int NOTE_MIN_WORDS = 5;

    private EntryClassifier() {
    }

    public static EntryType classify(String front, String back) {
        int longest = Math.max(TextNormalizer.wordCount(front), TextNormalizer.wordCount(back));
        return longest >= NOTE_MIN_WORDS ? EntryType.NOTE : EntryType.CARD;
    }
}
