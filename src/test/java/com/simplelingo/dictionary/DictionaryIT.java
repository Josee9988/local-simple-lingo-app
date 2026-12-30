package com.simplelingo.dictionary;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.simplelingo.support.IntegrationTest;
import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.tukaani.xz.LZMA2Options;
import org.tukaani.xz.XZOutputStream;

/**
 * The whole path of a suggestion dictionary against a stand-in FreeDict: a catalogue and real {@code .tar.xz} packages served
 * from this machine, so nothing touches the internet. The first request builds the pair; later ones are files.
 */
class DictionaryIT extends IntegrationTest {

    private static final AtomicInteger CATALOG = new AtomicInteger();
    private static final AtomicInteger ITA_SPA = new AtomicInteger();
    private static final AtomicInteger SPA_ITA = new AtomicInteger();
    private static final HttpServer SERVER;
    private static final Path DIR;

    static {
        try {
            DIR = Files.createTempDirectory("simplelingo-dictionaries");
            SERVER = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            String base = "http://localhost:" + SERVER.getAddress().getPort();
            SERVER.createContext("/catalog.json", exchange -> {
                CATALOG.incrementAndGet();
                String json = "[" + release("ita-spa", base) + "," + release("spa-ita", base) + "," + release("ita-deu", base) + "]";
                reply(exchange, 200, json.getBytes(StandardCharsets.UTF_8));
            });
            SERVER.createContext("/ita-spa.tar.xz", exchange -> {
                ITA_SPA.incrementAndGet();
                reply(exchange, 200, tarXz("ita-spa/ita-spa.tei", tei(
                        entry("casa", "casa", "hogar"), entry("formaggio", "queso"), entry("perché", "por qué", "porque"))));
            });
            SERVER.createContext("/spa-ita.tar.xz", exchange -> {
                SPA_ITA.incrementAndGet();
                reply(exchange, 200, tarXz("spa-ita/spa-ita.tei", tei(entry("agua", "acqua"), entry("casa", "casa"))));
            });
            SERVER.createContext("/ita-deu.tar.xz", exchange -> reply(exchange, 500, new byte[0]));
            SERVER.start();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @DynamicPropertySource
    static void dictionaries(DynamicPropertyRegistry registry) {
        registry.add("simplelingo.dictionary.dir", DIR::toString);
        registry.add("simplelingo.dictionary.download", () -> "true");
        registry.add("simplelingo.dictionary.catalog-url", () -> "http://localhost:" + SERVER.getAddress().getPort() + "/catalog.json");
    }

    @AfterAll
    static void stop() {
        SERVER.stop(0);
    }

    // ---- the stand-in server ------------------------------------------------------------------------------------

    private static String release(String name, String base) {
        return "{\"name\":\"" + name + "\",\"releases\":[{\"platform\":\"slob\",\"URL\":\"" + base + "/x.slob\"},{\"platform\":\"src\",\"URL\":\"" + base + "/" + name + ".tar.xz\"}]}";
    }

    private static void reply(com.sun.net.httpserver.HttpExchange exchange, int status, byte[] body) throws IOException {
        exchange.sendResponseHeaders(status, body.length == 0 ? -1 : body.length);
        if (body.length > 0) {
            exchange.getResponseBody().write(body);
        }
        exchange.close();
    }

    private static String entry(String headword, String... translations) {
        StringBuilder quotes = new StringBuilder();
        for (String translation : translations) {
            quotes.append("<cit type=\"trans\"><quote>").append(translation).append("</quote></cit>");
        }
        return "<entry><form><orth>" + headword + "</orth></form><sense>" + quotes + "</sense></entry>";
    }

    private static String tei(String... entries) {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?><TEI xmlns=\"http://www.tei-c.org/ns/1.0\"><text><body>" + String.join("", entries) + "</body></text></TEI>";
    }

    /** A real tar archive (one README first, then the TEI file) compressed with xz, like the FreeDict packages. */
    private static byte[] tarXz(String name, String content) throws IOException {
        ByteArrayOutputStream tar = new ByteArrayOutputStream();
        tarEntry(tar, "pair/README", "hello".getBytes(StandardCharsets.UTF_8));
        tarEntry(tar, name, content.getBytes(StandardCharsets.UTF_8));
        tar.write(new byte[1024]);
        ByteArrayOutputStream xz = new ByteArrayOutputStream();
        try (XZOutputStream out = new XZOutputStream(xz, new LZMA2Options())) {
            out.write(tar.toByteArray());
        }
        return xz.toByteArray();
    }

    private static void tarEntry(ByteArrayOutputStream tar, String name, byte[] data) throws IOException {
        byte[] header = new byte[512];
        System.arraycopy(name.getBytes(StandardCharsets.UTF_8), 0, header, 0, name.length());
        System.arraycopy("0000644\0".getBytes(StandardCharsets.US_ASCII), 0, header, 100, 8);
        System.arraycopy(String.format("%011o\0", data.length).getBytes(StandardCharsets.US_ASCII), 0, header, 124, 12);
        header[156] = '0';
        java.util.Arrays.fill(header, 148, 156, (byte) ' ');
        int sum = 0;
        for (byte b : header) {
            sum += b & 0xff;
        }
        System.arraycopy(String.format("%06o\0 ", sum).getBytes(StandardCharsets.US_ASCII), 0, header, 148, 8);
        tar.write(header);
        tar.write(data);
        tar.write(new byte[(512 - data.length % 512) % 512]);
    }

    // ---- tests ---------------------------------------------------------------------------------------------------

    @Test
    void theFirstRequestBuildsThePairFromTheDirectDictionaryAndTheOtherOneReadBackwards() throws Exception {
        String body = read(mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/dictionary/it/es"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/json"))
                .andExpect(header().exists("ETag"))
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("max-age=86400"))));
        var words = new tools.jackson.databind.json.JsonMapper().readTree(body);
        assertThat(words.path("casa").asString()).isEqualTo("casa");
        assertThat(words.path("formaggio").asString()).isEqualTo("queso");
        assertThat(words.path("perché").asString()).isEqualTo("por qué");
        // spa-ita says agua -> acqua: read backwards it adds acqua -> agua, which ita-spa did not know
        assertThat(words.path("acqua").asString()).isEqualTo("agua");
        assertThat(words.size()).isEqualTo(4);
    }

    @Test
    void afterTheFirstTimeItIsAFileAndNothingIsDownloadedAgain() throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/dictionary/it/es")).andExpect(status().isOk());
        int catalog = CATALOG.get();
        int direct = ITA_SPA.get();
        int backwards = SPA_ITA.get();
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/dictionary/it/es")).andExpect(status().isOk());
        assertThat(CATALOG.get()).isEqualTo(catalog);
        assertThat(ITA_SPA.get()).isEqualTo(direct).isEqualTo(1);
        assertThat(SPA_ITA.get()).isEqualTo(backwards).isEqualTo(1);
        assertThat(Files.isRegularFile(DIR.resolve("it-es.json"))).isTrue();
    }

    @Test
    void theOtherDirectionIsBuiltFromTheSamePackagesInReverse() throws Exception {
        String body = read(mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/dictionary/es/it")).andExpect(status().isOk()));
        var words = new tools.jackson.databind.json.JsonMapper().readTree(body);
        assertThat(words.path("agua").asString()).isEqualTo("acqua");
        assertThat(words.path("queso").asString()).isEqualTo("formaggio");
    }

    @Test
    void twoRequestsAtOnceDownloadThePairOnlyOnce() throws Exception {
        Files.deleteIfExists(DIR.resolve("it-es.json"));
        int before = ITA_SPA.get();
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            Callable<Integer> ask = () -> mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/dictionary/it/es")).andReturn().getResponse().getStatus();
            Future<Integer> a = pool.submit(ask);
            Future<Integer> b = pool.submit(ask);
            assertThat(List.of(a.get(), b.get())).containsExactly(200, 200);
        }
        assertThat(ITA_SPA.get() - before).isLessThanOrEqualTo(1);
    }

    @Test
    void aPairThatDoesNotExistIsNoContentNotAnError() throws Exception {
        // not a 404: the browser would print it in the console every time, and nothing is wrong
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/dictionary/it/ja")).andExpect(status().isNoContent());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/dictionary/it/it")).andExpect(status().isNoContent());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/dictionary/xx/yy")).andExpect(status().isNoContent());
    }

    @Test
    void aDownloadThatFailsIsNotACrashAndIsNotRetriedStraightAway() throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/dictionary/it/de")).andExpect(status().isNoContent());
        int catalog = CATALOG.get();
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/dictionary/it/de")).andExpect(status().isNoContent());
        assertThat(CATALOG.get()).isEqualTo(catalog);
        assertThat(Files.exists(DIR.resolve("it-de.json"))).isFalse();
    }

    @Test
    void languagesAreNamedTheWayFreeDictNamesThem() {
        assertThat(DictionaryService.iso3("it")).isEqualTo("ita");
        assertThat(DictionaryService.iso3("de")).isEqualTo("deu");
        assertThat(DictionaryService.iso3("fr")).isEqualTo("fra");
        assertThat(DictionaryService.iso3("pt")).isEqualTo("por");
    }
}
