package com.simplelingo.dictionary;

import com.simplelingo.dictionary.TeiParser.Entry;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Turns dictionary entries into the small map used for suggestions: one word in, its translation out.
 *
 * <p>A wrong suggestion is worse than none, so a translation is only suggested when it can be trusted:
 * <ul>
 *   <li>it is <em>confirmed</em> by the dictionary of the opposite direction (the translation, looked up there, lists the
 *       word back), which picks the common meaning out of a word with many senses; or</li>
 *   <li>the word has few senses (at most {@value #FEW_SENSES}), so its first translation is its meaning.</li>
 * </ul>
 * A word with many senses and no confirmation ("house" listing a rare word first) is left without a suggestion.
 * Only single words are indexed as headwords: what you type before pressing Tab is a word, and a phrase would only add size.
 */
final class Lexicon {

    /** At most this many translations and a first one can be trusted without confirmation. */
    static final int FEW_SENSES = 3;

    private static final Pattern NOTES = Pattern.compile("\\([^)]*\\)|\\[[^]]*]|\\{[^}]*}");
    private static final int LONGEST = 40;

    private Lexicon() {
    }

    /** headword (lower case) -> translation, for a dictionary translating into {@code targetLanguage}. */
    static Map<String, String> forward(List<Entry> entries, List<Entry> opposite, String targetLanguage) {
        Map<String, String> map = new LinkedHashMap<>();
        pick(entries, opposite, targetLanguage).forEach((word, pick) -> map.put(word, pick.translation()));
        return map;
    }

    /**
     * The same dictionary read the other way round: translation (lower case, a single word) -> headword.
     * {@code entries} is the dictionary being read backwards and {@code opposite} the one that translates the other way;
     * {@code sourceLanguage} is the language of the words that become the keys.
     */
    static Map<String, String> inverted(List<Entry> entries, List<Entry> opposite, String sourceLanguage) {
        Map<String, String> map = new LinkedHashMap<>();
        pick(entries, opposite, sourceLanguage).forEach((headword, pick) -> {
            if (isWord(pick.translation())) {
                map.putIfAbsent(pick.translation().toLowerCase(Locale.ROOT), pick.headword());
            }
        });
        return map;
    }

    record Pick(String headword, String translation) {
    }

    /** For each usable headword, the translation that can be trusted (see the class comment), if there is one. */
    private static Map<String, Pick> pick(List<Entry> entries, List<Entry> opposite, String targetLanguage) {
        Map<String, Set<String>> confirms = confirmations(opposite, targetLanguage);
        Map<String, List<Entry>> byWord = new LinkedHashMap<>();
        for (Entry entry : entries) {
            if (isWord(entry.headword())) {
                byWord.computeIfAbsent(entry.headword().toLowerCase(Locale.ROOT), w -> new ArrayList<>()).add(entry);
            }
        }
        Map<String, Pick> picks = new LinkedHashMap<>();
        byWord.forEach((word, same) -> {
            // the entry with most translations first (the main word class), then the others
            List<Entry> ordered = new ArrayList<>(same);
            ordered.sort((a, b) -> Integer.compare(b.translations().size(), a.translations().size()));
            Set<String> candidates = new LinkedHashSet<>();
            for (Entry entry : ordered) {
                for (String raw : entry.translations()) {
                    String cleaned = clean(raw, targetLanguage);
                    if (!cleaned.isEmpty() && cleaned.length() <= LONGEST) {
                        candidates.add(cleaned);
                    }
                }
            }
            if (candidates.isEmpty()) {
                return;
            }
            Set<String> mutual = confirms.getOrDefault(word, Set.of());
            String chosen = candidates.stream().filter(c -> mutual.contains(c.toLowerCase(Locale.ROOT))).findFirst()
                    .orElse(candidates.size() <= FEW_SENSES ? candidates.iterator().next() : null);
            if (chosen != null) {
                picks.put(word, new Pick(ordered.get(0).headword(), chosen));
            }
        });
        return picks;
    }

    /**
     * For each word, the translations the opposite dictionary lists for it, lower case. A pair (word, translation) is confirmed
     * when the translation's own entry in the opposite dictionary lists the word.
     */
    private static Map<String, Set<String>> confirmations(List<Entry> opposite, String sourceOfOpposite) {
        Map<String, Set<String>> listed = new HashMap<>();
        for (Entry entry : opposite) {
            Set<String> set = listed.computeIfAbsent(entry.headword().toLowerCase(Locale.ROOT), h -> new HashSet<>());
            for (String raw : entry.translations()) {
                set.add(clean(raw, sourceOfOpposite).toLowerCase(Locale.ROOT));
            }
        }
        // listed.get(t) = the words that t translates to; confirmed(w, t) <=> listed.get(t) contains w. Index it by w instead.
        Map<String, Set<String>> byWord = new HashMap<>();
        listed.forEach((translation, words) -> words.forEach(word -> byWord.computeIfAbsent(word, w -> new HashSet<>()).add(translation)));
        return byWord;
    }

    /** "to run (fast)" -> "run": notes in brackets go, and so does the English infinitive marker. */
    static String clean(String translation, String targetLanguage) {
        String text = NOTES.matcher(translation).replaceAll(" ").replaceAll("\\s+", " ").strip();
        if ("en".equals(targetLanguage) && text.startsWith("to ") && text.length() > 3) {
            text = text.substring(3).strip();
        }
        return text;
    }

    /** A single word: letters (with hyphens or apostrophes inside), no spaces, at least two characters. */
    static boolean isWord(String text) {
        return text.length() >= 2 && text.codePoints().noneMatch(Character::isWhitespace)
                && text.codePoints().anyMatch(Character::isLetter) && text.codePoints().noneMatch(Character::isDigit);
    }
}
