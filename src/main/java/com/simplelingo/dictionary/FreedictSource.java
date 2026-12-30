package com.simplelingo.dictionary;

import com.simplelingo.config.SimpleLingoProperties;
import com.simplelingo.dictionary.TeiParser.Entry;
import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import javax.xml.stream.XMLStreamException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.tukaani.xz.XZInputStream;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Finds and downloads FreeDict dictionaries (https://freedict.org, free bilingual dictionaries built from Wiktionary by
 * WikDict). The catalogue says where each pair is; the package is a {@code .tar.xz} holding one TEI file, which is
 * parsed as it streams in. Only the names of two languages are ever sent anywhere: nothing about the learner.
 */
@Component
class FreedictSource {

    private static final Logger LOG = LoggerFactory.getLogger(FreedictSource.class);
    private static final Duration CATALOG_FRESH = Duration.ofDays(7);
    /** A guard against a hostile or broken package: no dictionary comes anywhere near this much text. */
    private static final long MAX_TEI_BYTES = 800L * 1024 * 1024;

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).followRedirects(HttpClient.Redirect.NORMAL).build();
    private final String catalogUrl;
    private final DictionaryStore store;
    private final JsonMapper json;

    FreedictSource(SimpleLingoProperties properties, DictionaryStore store, JsonMapper json) {
        this.catalogUrl = properties.dictionary() == null ? "" : properties.dictionary().catalogUrl();
        this.store = store;
        this.json = json;
    }

    /** The entries of the dictionary {@code pair} ("ita-spa"), or nothing when FreeDict has none. */
    Optional<List<Entry>> entries(String pair) throws IOException, InterruptedException {
        Optional<String> url = locate(pair);
        if (url.isEmpty()) {
            return Optional.empty();
        }
        LOG.info("Downloading the {} dictionary from {}", pair, url.get());
        HttpResponse<InputStream> response = http.send(request(url.get(), Duration.ofMinutes(5)), HttpResponse.BodyHandlers.ofInputStream());
        try (InputStream body = response.body()) {
            if (response.statusCode() != 200) {
                throw new IOException("The " + pair + " dictionary answered HTTP " + response.statusCode());
            }
            return Optional.of(readTei(new XZInputStream(new BufferedInputStream(body))));
        }
    }

    private Optional<String> locate(String pair) throws IOException, InterruptedException {
        for (JsonNode dictionary : catalog()) {
            if (pair.equals(dictionary.path("name").asString())) {
                for (JsonNode release : dictionary.path("releases")) {
                    if ("src".equals(release.path("platform").asString())) {
                        return Optional.of(release.path("URL").asString());
                    }
                }
            }
        }
        return Optional.empty();
    }

    /** The catalogue, from disk while it is fresh; if it cannot be refreshed, an old copy is better than nothing. */
    private synchronized JsonNode catalog() throws IOException, InterruptedException {
        Path cached = store.directory().resolve("catalog.json");
        boolean fresh = Files.isRegularFile(cached) && Files.getLastModifiedTime(cached).toInstant().isAfter(Instant.now().minus(CATALOG_FRESH));
        if (!fresh) {
            try {
                HttpResponse<String> response = http.send(request(catalogUrl, Duration.ofSeconds(60)), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                if (response.statusCode() != 200) {
                    throw new IOException("The dictionary catalogue answered HTTP " + response.statusCode());
                }
                JsonNode catalog = parse(response.body()); // a network's login page also answers 200: only a real catalogue is kept
                Files.createDirectories(store.directory());
                Path partial = Files.createTempFile(store.directory(), "catalog", ".part");
                Files.writeString(partial, response.body(), StandardCharsets.UTF_8);
                Files.move(partial, cached, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                return catalog;
            } catch (IOException failure) {
                if (!Files.isRegularFile(cached)) {
                    throw failure;
                }
                LOG.warn("Could not refresh the dictionary catalogue, using the one on disk: {}", failure.getMessage());
            }
        }
        try {
            return parse(Files.readString(cached, StandardCharsets.UTF_8));
        } catch (IOException damaged) {
            Files.deleteIfExists(cached); // the next attempt downloads it again
            throw damaged;
        }
    }

    private JsonNode parse(String text) throws IOException {
        try {
            JsonNode catalog = json.readTree(text);
            if (catalog.isArray() && !catalog.isEmpty()) {
                return catalog;
            }
        } catch (JacksonException notJson) {
            // said below
        }
        throw new IOException("The dictionary catalogue is not what was expected");
    }

    private static HttpRequest request(String url, Duration timeout) {
        return HttpRequest.newBuilder(URI.create(url)).timeout(timeout).header("User-Agent", "SimpleLingo").GET().build();
    }

    /** Walks the tar archive until it finds the TEI file and parses it. */
    static List<Entry> readTei(InputStream tar) throws IOException {
        byte[] header = new byte[512];
        while (tar.readNBytes(header, 0, 512) == 512 && header[0] != 0) {
            String name = new String(header, 0, 100, StandardCharsets.UTF_8).strip().replace("\0", "");
            long size = Long.parseLong(new String(header, 124, 11, StandardCharsets.US_ASCII).strip().replace("\0", ""), 8);
            if (name.endsWith(".tei") && size <= MAX_TEI_BYTES) {
                try {
                    return TeiParser.parse(new BoundedStream(tar, size));
                } catch (XMLStreamException broken) {
                    throw new IOException("The dictionary file is not valid: " + broken.getMessage(), broken);
                }
            }
            tar.skipNBytes(size + (512 - size % 512) % 512);
        }
        throw new IOException("The dictionary package holds no .tei file");
    }

    /** Reads at most {@code left} bytes of the archive and never closes it. */
    private static final class BoundedStream extends InputStream {
        private final InputStream in;
        private long left;

        BoundedStream(InputStream in, long left) {
            this.in = in;
            this.left = left;
        }

        @Override
        public int read() throws IOException {
            if (left <= 0) {
                return -1;
            }
            int b = in.read();
            if (b >= 0) {
                left--;
            }
            return b;
        }

        @Override
        public int read(byte[] buffer, int offset, int length) throws IOException {
            if (left <= 0) {
                return -1;
            }
            int n = in.read(buffer, offset, (int) Math.min(length, left));
            if (n > 0) {
                left -= n;
            }
            return n;
        }
    }
}
