package com.simplelingo.i18n;

import java.io.IOException;
import java.io.InputStream;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * The interface translations: one flat JSON file per language in {@code static/i18n/} ({@code es.json},
 * {@code en.json}...). Adding a language to the app is adding one file there. English is the fallback for any
 * key a bundle lacks, so a half-finished translation still works.
 */
@Component
public class UiBundles {

    public static final String FALLBACK = "en";

    private final Map<String, Map<String, String>> bundles = new TreeMap<>();

    public UiBundles(JsonMapper mapper) throws IOException {
        for (Resource resource : new PathMatchingResourcePatternResolver().getResources("classpath*:static/i18n/*.json")) {
            String file = resource.getFilename();
            if (file == null) {
                continue;
            }
            try (InputStream in = resource.getInputStream()) {
                bundles.put(file.substring(0, file.length() - ".json".length()),
                        mapper.readValue(in, new TypeReference<Map<String, String>>() { }));
            }
        }
        if (!bundles.containsKey(FALLBACK)) {
            throw new IllegalStateException("static/i18n/" + FALLBACK + ".json is required: it is the fallback language");
        }
    }

    /** Languages the interface is available in. */
    public Set<String> supported() {
        return Collections.unmodifiableSet(bundles.keySet());
    }

    public boolean supports(String language) {
        return bundles.containsKey(language);
    }

    /** The language the interface will use for a learner whose base language is {@code language}. */
    public String resolve(String language) {
        return supports(language) ? language : FALLBACK;
    }

    /** Every key of the language, falling back to English for the missing ones. */
    public Map<String, String> bundle(String language) {
        Map<String, String> merged = new LinkedHashMap<>(bundles.get(FALLBACK));
        merged.putAll(bundles.getOrDefault(language, Map.of()));
        return merged;
    }

    /**
     * What the browser needs: the texts of the interface. The ones only the server uses (error details, the notification,
     * the manifest) stay home, so the page does not carry them.
     */
    public Map<String, String> browser(String language) {
        Map<String, String> messages = bundle(language);
        messages.keySet().removeIf(key -> key.startsWith("error.") || key.startsWith("problem.")
                || key.startsWith("notification.") || key.startsWith("pwa.") || key.startsWith("desktop."));
        return messages;
    }

    /** The raw bundle exactly as written, for tests that compare translations. */
    public Map<String, String> raw(String language) {
        return bundles.get(language);
    }
}
