package com.simplelingo.dictionary;

import com.simplelingo.config.SimpleLingoProperties;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** The dictionaries already built, one small JSON file per direction ({@code it-es.json}), kept on this machine. */
@Component
class DictionaryStore {

    private final Path dir;
    private final JsonMapper json;

    DictionaryStore(SimpleLingoProperties properties, JsonMapper json) {
        String configured = properties.dictionary() == null ? "" : properties.dictionary().dir();
        this.dir = configured == null || configured.isBlank()
                ? Path.of(System.getProperty("user.home"), ".simplelingo", "dictionaries")
                : Path.of(configured);
        this.json = json;
    }

    Path directory() {
        return dir;
    }

    Path file(String from, String to) {
        return dir.resolve(from + "-" + to + ".json");
    }

    boolean exists(String from, String to) {
        return Files.isRegularFile(file(from, to));
    }

    /** Writes the map next to its final name first, so a reader never sees half a file. */
    void write(String from, String to, Map<String, String> words) throws IOException {
        Files.createDirectories(dir);
        Path target = file(from, to);
        Path temp = Files.createTempFile(dir, from + "-" + to, ".part");
        try {
            try (OutputStream out = Files.newOutputStream(temp)) {
                json.writeValue(out, words);
            }
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(temp); // only still there when something failed
        }
    }
}
