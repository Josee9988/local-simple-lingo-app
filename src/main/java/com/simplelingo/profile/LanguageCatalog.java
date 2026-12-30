package com.simplelingo.profile;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/** The languages a learner can pick: every ISO 639-1 code the JDK knows. Names are shown by the browser, in the UI language. */
public final class LanguageCatalog {

    private static final Set<String> CODES = Arrays.stream(Locale.getISOLanguages()).collect(Collectors.toUnmodifiableSet());

    private LanguageCatalog() {
    }

    public static List<String> codes() {
        return CODES.stream().sorted().toList();
    }

    /** Lower-case two-letter code, or {@code null} when it is not a known language. */
    public static String normalize(String code) {
        if (code == null) {
            return null;
        }
        String normalized = code.strip().toLowerCase(Locale.ROOT);
        int dash = normalized.indexOf('-');
        if (dash > 0) {
            normalized = normalized.substring(0, dash); // "es-ES" -> "es"
        }
        return CODES.contains(normalized) ? normalized : null;
    }
}
