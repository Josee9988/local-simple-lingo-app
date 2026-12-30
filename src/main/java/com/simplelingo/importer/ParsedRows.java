package com.simplelingo.importer;

import com.simplelingo.entry.TextPair;
import java.util.List;

/** Pairs found in the input plus human-readable notes about the lines that were skipped. */
public record ParsedRows(List<TextPair> pairs, List<String> skipped) {
}
