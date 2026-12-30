package com.simplelingo.common.text;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/** Pure text helpers shared by the matcher, the classifier and the importer. */
public final class TextNormalizer {

    /** Accents and the like, only in the scripts where a letter without them is still that letter (not か / が, nor the vowels of Hindi or Thai). */
    private static final Pattern MARKS = Pattern.compile("(?<=[\\p{IsLatin}\\p{IsGreek}\\p{IsCyrillic}\\p{IsArabic}\\p{IsHebrew}])\\p{M}+");
    /** Marks on nothing (an emoji's variation selector, a keycap): they are not part of any letter. */
    private static final Pattern LOOSE_MARKS = Pattern.compile("[\\uFE00-\\uFE0F\\u20E3]|(?<![\\p{L}\\p{N}\\p{M}])\\p{M}+");
    private static final Pattern NON_ALNUM = Pattern.compile("[^\\p{L}\\p{N}\\p{M}]+");
    /** Scripts written without spaces between words. */
    private static final Pattern UNSPACED = Pattern.compile("[\\p{IsHan}\\p{IsHiragana}\\p{IsKatakana}\\p{IsThai}\\p{IsLao}\\p{IsKhmer}\\p{IsMyanmar}]");
    /** About how many characters make a word in them. */
    private static final int UNSPACED_WORD = 2;
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    private TextNormalizer() {
    }

    /**
     * Lower-cases, strips diacritics and punctuation and collapses whitespace.
     * "  ¿Dónde  está? " becomes "donde esta".
     */
    public static String normalize(String text) {
        if (text == null) {
            return "";
        }
        String decomposed = Normalizer.normalize(text.toLowerCase(Locale.ROOT), Normalizer.Form.NFD);
        String withoutMarks = MARKS.matcher(LOOSE_MARKS.matcher(decomposed).replaceAll("")).replaceAll("");
        return Normalizer.normalize(NON_ALNUM.matcher(withoutMarks).replaceAll(" ").trim(), Normalizer.Form.NFC);
    }

    /** The text without the null character, the only one PostgreSQL cannot store. */
    public static String storable(String text) {
        return text == null ? null : text.replace("\u0000", "");
    }

    /**
     * Number of words: whitespace-separated tokens that contain at least one letter or digit. Chinese, Japanese, Thai and
     * others do not separate them, so there it is an estimate from the number of characters.
     */
    public static int wordCount(String text) {
        if (text == null || text.isBlank()) {
            return 0;
        }
        int count = 0;
        for (String token : WHITESPACE.split(text.trim())) {
            if (token.codePoints().anyMatch(Character::isLetterOrDigit)) {
                int unspaced = (int) UNSPACED.matcher(token).results().count();
                count += Math.max(1, (unspaced + UNSPACED_WORD - 1) / UNSPACED_WORD);
            }
        }
        return count;
    }
}
