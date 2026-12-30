package com.simplelingo.importer;

import java.util.Locale;

public enum ImportFormat {
    CSV,
    MARKDOWN,
    /** One pair per line: "palabra | traducción", "palabra = traducción", "palabra - traducción" or tab-separated. */
    TEXT;

    /** Guesses the format from the file name and, failing that, the content. */
    public static ImportFormat detect(String filename, String content) {
        String name = filename == null ? "" : filename.toLowerCase(Locale.ROOT);
        if (name.endsWith(".csv") || name.endsWith(".tsv")) {
            return CSV;
        }
        if (name.endsWith(".md") || name.endsWith(".markdown")) {
            return content == null || content.contains("|") ? MARKDOWN : TEXT; // no table in it: one pair per line, then
        }
        return content != null && content.lines().anyMatch(RowParsers::isTableSeparator) ? MARKDOWN : TEXT;
    }
}
