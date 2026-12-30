package com.simplelingo.entry.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A fill-in-the-blank: an entry whose front has words in double braces, {@code Il gatto {{mangia}} il pesce}. The card shows
 * {@code Il gatto […] il pesce} and the answer is {@code mangia}; the back (usually the translation of the whole sentence)
 * goes along as a hint once the answer is shown.
 */
public final class Cloze {

    private static final Pattern BLANK = Pattern.compile("\\{\\{(.+?)}}");
    public static final String HOLE = "[…]";

    private Cloze() {
    }

    public static boolean is(String front) {
        return front != null && BLANK.matcher(front).find();
    }

    /** The front with every hidden word replaced by a hole. */
    public static String prompt(String front) {
        return BLANK.matcher(front).replaceAll(Matcher.quoteReplacement(HOLE));
    }

    /** The hidden words, in order. */
    public static List<String> hidden(String front) {
        List<String> words = new ArrayList<>();
        Matcher matcher = BLANK.matcher(front);
        while (matcher.find()) {
            words.add(matcher.group(1).strip());
        }
        return words;
    }

    /** The front as a plain sentence, braces gone: what is shown in lists and read aloud. */
    public static String sentence(String front) {
        return BLANK.matcher(front).replaceAll("$1");
    }

    /** The front with its blanks marked in another way, for whoever needs to tell "Io {{vado}} a casa" from "Io vado {{a}} casa". */
    public static String mapped(String front, java.util.function.UnaryOperator<String> text) {
        StringBuilder out = new StringBuilder();
        Matcher matcher = BLANK.matcher(front);
        int at = 0;
        while (matcher.find()) {
            out.append(text.apply(front.substring(at, matcher.start()))).append('{').append(text.apply(matcher.group(1))).append('}');
            at = matcher.end();
        }
        return out.append(text.apply(front.substring(at))).toString();
    }

    /** What has to be typed: the hidden words, in order. */
    public static String answer(String front) {
        return String.join(" ", hidden(front));
    }

    /** What is shown as the answer: the hidden words and, in parentheses, the translation. */
    public static String expected(String front, String back) {
        String words = answer(front);
        return back == null || back.isBlank() ? words : words + " (" + back.strip() + ")";
    }
}
