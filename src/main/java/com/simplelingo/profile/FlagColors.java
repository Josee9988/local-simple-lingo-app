package com.simplelingo.profile;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * The colours of the thin bar at the top of every page: the flag of the language being studied right now.
 * A language is not a country, so each one gets the flag most people would picture for it.
 *
 * <p>Which language decides: the one in focus; with none in focus, the only one studied if there is just one;
 * otherwise the learner's own language; and if nothing of that is known, Spain's colours.
 */
public final class FlagColors {

    /** Colours from left to right; a colour repeated is a wider stripe (Portugal is two parts green, three red). */
    private static final Map<String, List<String>> FLAGS = Map.ofEntries(
            Map.entry("es", List.of("#aa151b", "#f1bf00", "#aa151b")),
            Map.entry("it", List.of("#009246", "#f4f4f0", "#ce2b37")),
            Map.entry("fr", List.of("#0055a4", "#f4f4f0", "#ef4135")),
            Map.entry("de", List.of("#1a1a1a", "#dd0000", "#ffce00")),
            Map.entry("en", List.of("#012169", "#f4f4f0", "#c8102e")),
            Map.entry("pt", List.of("#006600", "#006600", "#ff0000", "#ff0000", "#ff0000")),
            Map.entry("nl", List.of("#ae1c28", "#f4f4f0", "#21468b")),
            Map.entry("ca", List.of("#fcdd09", "#da121a", "#fcdd09", "#da121a", "#fcdd09")),
            Map.entry("gl", List.of("#f4f4f0", "#009ee0", "#f4f4f0")),
            Map.entry("eu", List.of("#d52b1e", "#009543", "#f4f4f0")),
            Map.entry("ja", List.of("#f4f4f0", "#bc002d", "#f4f4f0")),
            Map.entry("zh", List.of("#de2910", "#de2910", "#ffde00")),
            Map.entry("ko", List.of("#f4f4f0", "#cd2e3a", "#0047a0")),
            Map.entry("ru", List.of("#f4f4f0", "#0039a6", "#d52b1e")),
            Map.entry("uk", List.of("#0057b7", "#ffd700")),
            Map.entry("pl", List.of("#f4f4f0", "#dc143c")),
            Map.entry("cs", List.of("#f4f4f0", "#d7141a", "#11457e")),
            Map.entry("sv", List.of("#006aa7", "#fecc00", "#006aa7")),
            Map.entry("da", List.of("#c60c30", "#f4f4f0", "#c60c30")),
            Map.entry("no", List.of("#ba0c2f", "#f4f4f0", "#00205b")),
            Map.entry("nb", List.of("#ba0c2f", "#f4f4f0", "#00205b")),
            Map.entry("fi", List.of("#f4f4f0", "#003580", "#f4f4f0")),
            Map.entry("el", List.of("#0d5eaf", "#f4f4f0", "#0d5eaf")),
            Map.entry("tr", List.of("#e30a17", "#f4f4f0", "#e30a17")),
            Map.entry("ar", List.of("#1a1a1a", "#f4f4f0", "#007a3d", "#ce1126")),
            Map.entry("he", List.of("#f4f4f0", "#0038b8", "#f4f4f0")),
            Map.entry("hi", List.of("#ff9933", "#f4f4f0", "#138808")),
            Map.entry("ro", List.of("#002b7f", "#fcd116", "#ce1126")),
            Map.entry("hu", List.of("#ce2939", "#f4f4f0", "#477050")),
            Map.entry("ga", List.of("#169b62", "#f4f4f0", "#ff883e")),
            Map.entry("id", List.of("#e70011", "#f4f4f0")),
            Map.entry("vi", List.of("#da251d", "#da251d", "#ffcd00")),
            Map.entry("th", List.of("#a51931", "#f4f4f0", "#2d2a4a", "#f4f4f0", "#a51931")));

    private static final String FALLBACK = "es";

    private FlagColors() {
    }

    /** The language whose flag to show, following the order described on the class. */
    public static String languageFor(String scope, List<String> studied, String base) {
        if (known(scope)) {
            return scope;
        }
        if (scope == null && studied.size() == 1 && known(studied.get(0))) {
            return studied.get(0);
        }
        return known(base) ? base : FALLBACK;
    }

    /** Every language that has colours, with its gradient: for the little toy on the flag bar. */
    public static java.util.List<java.util.Map.Entry<String, String>> all() {
        return FLAGS.keySet().stream().sorted().map(language -> java.util.Map.entry(language, gradient(language))).toList();
    }

    /** A CSS gradient with hard stops, one stripe per colour. */
    public static String gradient(String language) {
        List<String> colours = FLAGS.getOrDefault(language, FLAGS.get(FALLBACK));
        double width = 100.0 / colours.size();
        return "linear-gradient(90deg, " + IntStream.range(0, colours.size())
                .mapToObj(i -> "%s %s%% %s%%".formatted(colours.get(i), trim(i * width), trim((i + 1) * width)))
                .collect(Collectors.joining(", ")) + ")";
    }

    private static boolean known(String language) {
        return language != null && FLAGS.containsKey(language);
    }

    private static String trim(double value) {
        return String.format(java.util.Locale.ROOT, "%.2f", value).replaceAll("\\.?0+$", "");
    }
}
