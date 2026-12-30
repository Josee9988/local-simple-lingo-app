package com.simplelingo.entry;

import com.simplelingo.entry.domain.EntryType;

/**
 * Search criteria for the list; every field is optional.
 *
 * @param language ISO 639-1 code: only entries of that language
 * @param text   words to find in either side, ignoring case and accents
 * @param type   only cards or only notes
 * @param filter a quick view
 * @param sort   ordering (manual by default)
 * @param tag    only entries with this label
 */
public record EntryQuery(String language, String text, EntryType type, EntryFilter filter, EntrySort sort, String tag) {

    public EntryQuery(String language, String text, EntryType type, EntryFilter filter, EntrySort sort) {
        this(language, text, type, filter, sort, null);
    }

    public EntryQuery {
        filter = filter == null ? EntryFilter.ALL : filter;
        sort = sort == null ? EntrySort.MANUAL : sort;
        tag = tag == null || tag.isBlank() ? null : tag.strip().toLowerCase(java.util.Locale.ROOT);
    }

    public static EntryQuery all() {
        return new EntryQuery(null, null, null, null, null);
    }
}
