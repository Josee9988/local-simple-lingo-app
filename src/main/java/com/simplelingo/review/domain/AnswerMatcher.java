package com.simplelingo.review.domain;

import com.simplelingo.common.text.TextNormalizer;
import java.util.ArrayList;
import java.util.List;

/**
 * Tolerant comparison of a typed answer with the expected one.
 *
 * <ul>
 *   <li>Case, accents and punctuation are ignored.</li>
 *   <li>Small typos are accepted, proportionally to the word length.</li>
 *   <li>The expected text may list alternatives separated by {@code /} or {@code ;} (not inside a remark).</li>
 *   <li>A remark in brackets is optional: "casa (hogar)" accepts "casa", and "hablar (con/de)" accepts "hablar".</li>
 * </ul>
 */
public final class AnswerMatcher {

    public enum Verdict {
        /** Equal after normalisation. */
        EXACT,
        /** Accepted with a small typo. */
        TYPO,
        WRONG
    }

    private AnswerMatcher() {
    }

    public static Verdict match(String typed, String expected) {
        String candidate = TextNormalizer.normalize(typed);
        if (candidate.isEmpty()) {
            return Verdict.WRONG;
        }
        Verdict best = Verdict.WRONG;
        for (String target : acceptedForms(expected)) {
            int distance = levenshtein(candidate, target);
            if (distance == 0) {
                return Verdict.EXACT;
            }
            if (distance <= allowedTypos(target.length())) { // each alternative has its own margin: the order they are written in is no matter
                best = Verdict.TYPO;
            }
        }
        return best;
    }

    /** Maximum edit distance tolerated for a target of the given (normalised) length. */
    static int allowedTypos(int length) {
        if (length <= 3) {
            return 0;
        }
        return length <= 7 ? 1 : 2;
    }

    private static List<String> acceptedForms(String expected) {
        List<String> forms = new ArrayList<>();
        StringBuilder whole = new StringBuilder();
        StringBuilder withoutRemarks = new StringBuilder();
        String text = expected == null ? "" : expected;
        int depth = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (depth == 0 && (c == '/' || c == ';')) {
                addForms(forms, whole, withoutRemarks);
                continue;
            }
            whole.append(c);
            if ((c == '(' || c == '[') && closes(text, i)) {
                depth++;
                withoutRemarks.append(' ');
            } else if (depth > 0 && (c == ')' || c == ']')) {
                depth--;
            } else if (depth == 0) {
                withoutRemarks.append(c);
            }
        }
        addForms(forms, whole, withoutRemarks);
        return forms;
    }

    /** Is the bracket opened at {@code open} closed later on? One left open is just a character: "a) casa ( hogar". */
    private static boolean closes(String text, int open) {
        int depth = 0;
        for (int i = open; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '(' || c == '[') {
                depth++;
            } else if ((c == ')' || c == ']') && --depth == 0) {
                return true;
            }
        }
        return false;
    }

    private static void addForms(List<String> forms, StringBuilder whole, StringBuilder withoutRemarks) {
        addIfPresent(forms, TextNormalizer.normalize(whole.toString()));
        addIfPresent(forms, TextNormalizer.normalize(withoutRemarks.toString()));
        whole.setLength(0);
        withoutRemarks.setLength(0);
    }

    private static void addIfPresent(List<String> forms, String form) {
        if (!form.isEmpty() && !forms.contains(form)) {
            forms.add(form);
        }
    }

    static int levenshtein(String a, String b) {
        int[] previous = new int[b.length() + 1];
        int[] current = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) {
            previous[j] = j;
        }
        for (int i = 1; i <= a.length(); i++) {
            current[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int substitution = previous[j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1);
                current[j] = Math.min(substitution, Math.min(previous[j] + 1, current[j - 1] + 1));
            }
            int[] swap = previous;
            previous = current;
            current = swap;
        }
        return previous[b.length()];
    }
}
