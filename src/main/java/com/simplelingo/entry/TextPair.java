package com.simplelingo.entry;

/**
 * An entry about to be created.
 *
 * @param language its language when the source says so (an exported file does); {@code null}: the one chosen for the whole batch
 * @param tags     its labels, separated by commas; {@code null}: none
 */
public record TextPair(String front, String back, String language, String tags) {

    public TextPair(String front, String back) {
        this(front, back, null, null);
    }
}
