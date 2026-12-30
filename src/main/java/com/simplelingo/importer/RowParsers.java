package com.simplelingo.importer;

import com.simplelingo.common.text.TextNormalizer;
import com.simplelingo.entry.EntryService;
import com.simplelingo.entry.TextPair;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/** Pure parsers turning pasted or uploaded text into front/back pairs. */
public final class RowParsers {

    private static final Set<String> HEADER_WORDS = Set.of(
            "it", "es", "en", "italiano", "espanol", "castellano", "italian", "spanish", "front", "back",
            "izquierda", "derecha", "palabra", "traduccion", "termino", "term", "translation", "articulo",
            "frase", "significado", "meaning", "word", "phrase", "english", "ingles", "anglais", "englisch", "inglese",
            "french", "frances", "francais", "franzosisch", "francese", "german", "aleman", "allemand", "deutsch", "tedesco",
            "portuguese", "portugues", "portugais", "portugiesisch", "portoghese", "espagnol", "spanisch", "spagnolo",
            "italien", "italienisch", "mot", "traduction", "wort", "ubersetzung", "parola", "traduzione", "palavra", "traducao",
            "de", "fr", "pt");
    private static final Pattern DASHES = Pattern.compile("-{2,}|:-+:?|-+:");
    private static final Pattern TABLE_SEPARATOR_CELL = Pattern.compile(":?-+:?");
    private static final Pattern BOLD = Pattern.compile("(\\*\\*|__)(.+?)\\1");
    private static final Pattern CODE = Pattern.compile("`([^`]+)`");
    private static final String[] TEXT_DELIMITERS = {"\t", "|", " = ", " — ", " – ", " - "};

    private RowParsers() {
    }

    public static ParsedRows parse(String text, ImportFormat format) {
        return parse(text, format, null);
    }

    /** @param filename when known, a {@code .tsv} is separated by tabs whatever else its texts contain */
    public static ParsedRows parse(String text, ImportFormat format, String filename) {
        if (text == null || text.isBlank()) {
            return new ParsedRows(List.of(), List.of());
        }
        String normalised = text.replace("\r\n", "\n").replace('\r', '\n');
        if (normalised.startsWith("﻿")) {
            normalised = normalised.substring(1);
        }
        return switch (format) {
            case CSV -> parseCsv(normalised, filename != null && filename.toLowerCase(java.util.Locale.ROOT).endsWith(".tsv") ? '\t' : detectDelimiter(normalised));
            case MARKDOWN -> parseMarkdown(normalised);
            case TEXT -> parseText(normalised);
        };
    }

    // --- CSV -----------------------------------------------------------------------------------

    private static ParsedRows parseCsv(String text, char delimiter) {
        List<List<String>> records = splitCsv(text, delimiter);
        int language = -1;
        int tags = -1;
        List<TextPair> pairs = new ArrayList<>();
        List<String> skipped = new ArrayList<>();
        boolean first = true;
        for (int i = 0; i < records.size(); i++) {
            List<String> cells = records.get(i);
            if (cells.stream().allMatch(String::isBlank)) {
                continue;
            }
            if (first) {
                first = false;
                if (looksLikeHeader(cells)) {
                    language = column(cells, "language");
                    tags = column(cells, "tags");
                    continue;
                }
            }
            addRow(cells, cell(cells, language), cell(cells, tags), "row:" + (i + 1), pairs, skipped);
        }
        return new ParsedRows(pairs, skipped);
    }

    private static char detectDelimiter(String text) {
        String firstLine = "";
        for (String line : text.split("\n")) {
            if (!line.isBlank()) {
                firstLine = line;
                break;
            }
        }
        char best = ',';
        int bestCount = 0;
        // what is inside quotes is text, not columns
        String outside = firstLine.replaceAll("\"[^\"]*\"", "");
        for (char candidate : new char[] {'\t', ';', ','}) {
            int count = (int) outside.chars().filter(c -> c == candidate).count();
            if (count > bestCount) {
                best = candidate;
                bestCount = count;
            }
        }
        return best;
    }

    /**
     * RFC 4180 style: quoted fields may contain delimiters, quotes ("") and line breaks. A quote that is never closed is
     * just a character, or it would swallow the rest of the file.
     */
    private static List<List<String>> splitCsv(String text, char delimiter) {
        List<List<String>> records = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean quoted = false;
        int lastQuote = text.lastIndexOf('"') - 1;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quoted) {
                if (c == '"') {
                    if (i + 1 < text.length() && text.charAt(i + 1) == '"') {
                        cell.append('"');
                        i++;
                    } else {
                        quoted = false;
                    }
                } else {
                    cell.append(c);
                }
            } else if (c == '"' && cell.toString().isBlank() && i <= lastQuote && closes(text, i, delimiter)) {
                quoted = true;
                cell.setLength(0);
            } else if (c == delimiter) {
                row.add(cell.toString());
                cell.setLength(0);
            } else if (c == '\n') {
                row.add(cell.toString());
                records.add(row);
                row = new ArrayList<>();
                cell.setLength(0);
            } else {
                cell.append(c);
            }
        }
        if (!cell.isEmpty() || !row.isEmpty()) {
            row.add(cell.toString());
            records.add(row);
        }
        return records;
    }

    /** Is the quote opened at {@code open} closed properly, that is, right before a delimiter, a line break or the end? */
    private static boolean closes(String text, int open, char delimiter) {
        for (int i = open + 1; i < text.length(); i++) {
            if (text.charAt(i) != '"') {
                continue;
            }
            if (i + 1 < text.length() && text.charAt(i + 1) == '"') {
                i++;
                continue;
            }
            int after = i + 1;
            while (after < text.length() && text.charAt(after) == ' ') {
                after++;
            }
            return after == text.length() || text.charAt(after) == delimiter || text.charAt(after) == '\n';
        }
        return false;
    }

    private static int column(List<String> header, String name) {
        for (int i = 2; i < header.size(); i++) {
            if (TextNormalizer.normalize(header.get(i)).equals(name)) {
                return i;
            }
        }
        return -1;
    }

    private static String cell(List<String> cells, int column) {
        return column >= 0 && column < cells.size() && !cells.get(column).isBlank() ? cells.get(column).strip() : null;
    }

    // --- Markdown tables -----------------------------------------------------------------------

    static ParsedRows parseMarkdown(String text) {
        String[] lines = text.split("\n");
        List<TextPair> pairs = new ArrayList<>();
        List<String> skipped = new ArrayList<>();
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].strip();
            if (!line.contains("|")) {
                continue;
            }
            List<String> cells = splitTableRow(line);
            if (isSeparatorRow(cells)) {
                continue;
            }
            boolean isHeader = i + 1 < lines.length
                    && lines[i + 1].contains("|")
                    && isSeparatorRow(splitTableRow(lines[i + 1].strip()));
            if (isHeader) {
                continue;
            }
            addRow(cells.stream().map(RowParsers::stripMarkdown).toList(), "line:" + (i + 1), pairs, skipped);
        }
        return new ParsedRows(pairs, skipped);
    }

    private static List<String> splitTableRow(String line) {
        String body = line;
        if (body.startsWith("|")) {
            body = body.substring(1);
        }
        if (body.endsWith("|") && !body.endsWith("\\|")) {
            body = body.substring(0, body.length() - 1);
        }
        List<String> cells = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        for (int i = 0; i < body.length(); i++) {
            char c = body.charAt(i);
            if (c == '\\' && i + 1 < body.length() && body.charAt(i + 1) == '|') {
                cell.append('|');
                i++;
            } else if (c == '|') {
                cells.add(cell.toString().strip());
                cell.setLength(0);
            } else {
                cell.append(c);
            }
        }
        cells.add(cell.toString().strip());
        return cells;
    }

    private static boolean isSeparatorRow(List<String> cells) {
        return cells.size() >= 2 && cells.stream().allMatch(c -> TABLE_SEPARATOR_CELL.matcher(c).matches());
    }

    /** "| --- | :---: |": the line under the header of a Markdown table. */
    static boolean isTableSeparator(String line) {
        String row = line.strip();
        if (row.indexOf('|') < 0 || row.indexOf('-') < 0) {
            return false;
        }
        List<String> cells = splitTableRow(row);
        return cells.size() >= 2 && cells.stream().allMatch(c -> DASHES.matcher(c).matches());
    }

    private static String stripMarkdown(String cell) {
        String withoutBold = BOLD.matcher(cell).replaceAll("$2");
        return CODE.matcher(withoutBold).replaceAll("$1").strip();
    }

    // --- Free text -----------------------------------------------------------------------------

    static ParsedRows parseText(String text) {
        List<TextPair> pairs = new ArrayList<>();
        List<String> skipped = new ArrayList<>();
        String[] lines = text.split("\n");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            if (line.isBlank()) {
                continue;
            }
            List<String> cells = splitOnFirstDelimiter(line);
            addRow(cells, "line:" + (i + 1), pairs, skipped);
        }
        return new ParsedRows(pairs, skipped);
    }

    private static List<String> splitOnFirstDelimiter(String line) {
        for (String delimiter : TEXT_DELIMITERS) {
            int at = line.indexOf(delimiter);
            if (at > 0) {
                return List.of(line.substring(0, at), line.substring(at + delimiter.length()));
            }
        }
        return List.of(line);
    }

    // --- Shared --------------------------------------------------------------------------------

    private static boolean looksLikeHeader(List<String> cells) {
        if (cells.size() < 2) {
            return false;
        }
        return HEADER_WORDS.contains(TextNormalizer.normalize(cells.get(0)))
                && HEADER_WORDS.contains(TextNormalizer.normalize(cells.get(1)));
    }

    private static void addRow(List<String> cells, String where, List<TextPair> pairs, List<String> skipped) {
        addRow(cells, null, null, where, pairs, skipped);
    }

    /** Uses the first two cells; anything beyond is ignored. */
    private static void addRow(List<String> cells, String language, String tags, String where, List<TextPair> pairs, List<String> skipped) {
        String front = cells.size() > 0 ? cells.get(0).strip() : "";
        String back = cells.size() > 1 ? cells.get(1).strip() : "";
        if (front.isEmpty() || back.isEmpty() || front.length() > EntryService.MAX_LENGTH || back.length() > EntryService.MAX_LENGTH) {
            skipped.add(where); // "row:3" / "line:5": the browser words it in the learner's language
        } else {
            pairs.add(new TextPair(front, back, language, tags));
        }
    }
}
