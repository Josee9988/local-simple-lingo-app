package com.simplelingo.importer;

import com.simplelingo.common.text.TextNormalizer;
import com.simplelingo.entry.Entry;
import com.simplelingo.entry.EntryRepository;
import com.simplelingo.entry.EntryService;
import com.simplelingo.entry.TextPair;
import com.simplelingo.entry.domain.EntryClassifier;
import com.simplelingo.entry.domain.EntryType;
import com.simplelingo.profile.LanguageCatalog;
import com.simplelingo.profile.ProfileService;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ImportService {

    /** @param language, tags as the file gives them (an exported one does); null when it does not say */
    public record PreviewRow(String front, String back, EntryType type, boolean duplicate, String language, String tags) {
    }

    public record Preview(ImportFormat format, List<PreviewRow> rows, int newCount, int duplicateCount,
                          List<String> skipped) {
    }

    private final EntryRepository entries;
    private final EntryService entryService;
    private final ProfileService profile;

    public ImportService(EntryRepository entries, EntryService entryService, ProfileService profile) {
        this.profile = profile;
        this.entries = entries;
        this.entryService = entryService;
    }

    /** Parses without saving anything and flags rows that already exist (or repeat within the input). */
    @Transactional(readOnly = true)
    public Preview preview(String filename, String text, ImportFormat requested, String language) {
        String code = profile.resolveLanguage(language);
        ImportFormat format = requested != null ? requested : ImportFormat.detect(filename, text);
        ParsedRows parsed = RowParsers.parse(TextNormalizer.storable(text), format, filename);

        Map<String, List<String>> keys = new HashMap<>();
        for (TextPair pair : parsed.pairs()) {
            keys.computeIfAbsent(languageOf(pair, code), l -> new ArrayList<>()).add(Entry.dedupKey(pair.front(), pair.back()));
        }
        Map<String, Set<String>> known = new HashMap<>();
        keys.forEach((l, list) -> known.put(l, entries.findExistingKeys(l, list)));
        List<PreviewRow> rows = new ArrayList<>();
        int duplicates = 0;
        for (TextPair pair : parsed.pairs()) {
            boolean duplicate = !known.get(languageOf(pair, code)).add(Entry.dedupKey(pair.front(), pair.back()));
            if (duplicate) {
                duplicates++;
            }
            rows.add(new PreviewRow(pair.front(), pair.back(),
                    EntryClassifier.classify(pair.front(), pair.back()), duplicate, LanguageCatalog.normalize(pair.language()), pair.tags()));
        }
        return new Preview(format, rows, rows.size() - duplicates, duplicates, parsed.skipped());
    }

    /** The language a row says it is in, if it says one; otherwise the one chosen for the whole import. */
    private static String languageOf(TextPair pair, String chosen) {
        String own = LanguageCatalog.normalize(pair.language());
        return own == null ? chosen : own;
    }

    @Transactional
    public EntryService.BulkResult commit(List<TextPair> pairs, String language) {
        return entryService.createAll(pairs, language);
    }
}
