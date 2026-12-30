package com.simplelingo.dictionary;

import com.simplelingo.config.SimpleLingoProperties;
import com.simplelingo.dictionary.TeiParser.Entry;
import com.simplelingo.profile.LanguageCatalog;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Translation suggestions: a dictionary from one language to another, as a plain word -> translation map.
 *
 * <p>The first time a pair is asked for it is built from FreeDict (the direct dictionary, filled in with the other
 * direction read backwards) and saved; from then on it is a file on disk, and no network is involved. If it cannot be
 * built (no such dictionary, no connection, downloads switched off) the answer is "none", and the app simply does not
 * suggest anything: suggestions are a convenience, never a requirement.
 */
@Service
public class DictionaryService {

    private static final Logger LOG = LoggerFactory.getLogger(DictionaryService.class);
    private static final Duration RETRY_AFTER = Duration.ofMinutes(10);

    private final DictionaryStore store;
    private final FreedictSource source;
    private final boolean download;
    private final Map<String, Object> locks = new ConcurrentHashMap<>();
    private final Map<String, Instant> failed = new ConcurrentHashMap<>();

    DictionaryService(DictionaryStore store, FreedictSource source, SimpleLingoProperties properties) {
        this.store = store;
        this.source = source;
        this.download = properties.dictionary() == null || properties.dictionary().download();
    }

    /** The file holding the dictionary from {@code from} to {@code to}, building it first if needed. */
    public Optional<Path> dictionary(String from, String to) {
        String source = LanguageCatalog.normalize(from);
        String target = LanguageCatalog.normalize(to);
        if (source == null || target == null || source.equals(target)) {
            return Optional.empty();
        }
        if (store.exists(source, target)) {
            return Optional.of(store.file(source, target));
        }
        String key = source + "-" + target;
        if (!download || recentlyFailed(key)) {
            return Optional.empty();
        }
        // two requests for one pair (either way round: both need the same downloads) download it once
        String pair = source.compareTo(target) < 0 ? key : target + "-" + source;
        synchronized (locks.computeIfAbsent(pair, k -> new Object())) {
            if (store.exists(source, target)) {
                return Optional.of(store.file(source, target));
            }
            if (recentlyFailed(key)) {
                return Optional.empty(); // whoever was here first has just tried
            }
            try {
                Map<String, String> words = build(source, target);
                if (words.isEmpty()) {
                    failed.put(key, Instant.now());
                    return Optional.empty();
                }
                store.write(source, target, words);
                LOG.info("Built the {} -> {} dictionary: {} words", source, target, words.size());
                return Optional.of(store.file(source, target));
            } catch (IOException | RuntimeException problem) {
                LOG.warn("Could not build the {} -> {} dictionary: {}", source, target, problem.toString());
                failed.put(key, Instant.now());
                return Optional.empty();
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                return Optional.empty();
            }
        }
    }

    private boolean recentlyFailed(String key) {
        Instant when = failed.get(key);
        return when != null && when.isAfter(Instant.now().minus(RETRY_AFTER));
    }

    /** The direct dictionary first; whatever the opposite direction knows that it does not is added. */
    private Map<String, String> build(String from, String to) throws IOException, InterruptedException {
        String fromCode = iso3(from);
        String toCode = iso3(to);
        List<Entry> direct = source.entries(fromCode + "-" + toCode).orElse(List.of());
        List<Entry> reverse = source.entries(toCode + "-" + fromCode).orElse(List.of());
        // each direction vouches for the other: a translation is only suggested when it can be trusted (see Lexicon)
        Map<String, String> words = new LinkedHashMap<>(Lexicon.forward(direct, reverse, to));
        Lexicon.inverted(reverse, direct, from).forEach(words::putIfAbsent);
        if (!store.exists(to, from)) { // the other way round comes from the same two downloads
            Map<String, String> back = new LinkedHashMap<>(Lexicon.forward(reverse, direct, from));
            Lexicon.inverted(direct, reverse, to).forEach(back::putIfAbsent);
            if (!back.isEmpty()) {
                store.write(to, from, back);
            }
        }
        return words;
    }

    /** "it" -> "ita": FreeDict names its dictionaries with three-letter codes. */
    static String iso3(String language) {
        try {
            return Locale.forLanguageTag(language).getISO3Language();
        } catch (java.util.MissingResourceException unknown) {
            return language;
        }
    }
}
