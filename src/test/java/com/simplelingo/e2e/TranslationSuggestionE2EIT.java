package com.simplelingo.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Typing a single word fills in its translation in the other box, selected: Tab and type to replace it, or Enter to keep it.
 * The dictionary is a small file written for the test (tests never download anything).
 */
class TranslationSuggestionE2EIT extends BrowserTest {

    private static final Path DIR = Path.of(System.getProperty("simplelingo.dictionary.dir", "target/test-dictionaries"));

    @BeforeEach
    void aDictionaryIsOnDisk() throws IOException {
        Files.createDirectories(DIR);
        Files.writeString(DIR.resolve("it-es.json"), "{\"formaggio\":\"queso\",\"casa\":\"casa\",\"perché\":\"porque\",\"scusa\":\"disculpa\"}", StandardCharsets.UTF_8);
        Files.writeString(DIR.resolve("es-it.json"), "{\"queso\":\"formaggio\"}", StandardCharsets.UTF_8);
    }

    @AfterEach
    void cleanUp() throws IOException {
        Files.deleteIfExists(DIR.resolve("it-es.json"));
        Files.deleteIfExists(DIR.resolve("es-it.json"));
    }

    private void openEntries() {
        page.waitForResponse("**/api/dictionary/it/es", () -> page.navigate(url("/entries")));
        assertThat(page.locator("#add-front")).isFocused();
    }

    private List<String> backsInDatabase() {
        return jdbc.queryForList("SELECT back FROM entry ORDER BY id", String.class);
    }

    @Test
    void tabLandsOnTheSuggestionSelectedAndEnterKeepsIt() throws InterruptedException {
        openEntries();
        page.keyboard().type("formaggio");
        page.keyboard().press("Tab");
        assertThat(page.locator("#add-back")).isFocused();
        assertThat(page.locator("#add-back")).hasValue("queso");
        assertThat(page.locator("#add-back")).hasClass(java.util.regex.Pattern.compile(".*suggested.*"));
        assertThat(page.evaluate("[document.activeElement.selectionStart, document.activeElement.selectionEnd].join('-')")).isEqualTo("0-5");

        page.keyboard().press("Enter"); // liked it
        eventually(() -> backsInDatabase().equals(List.of("queso")), "the suggestion was saved");
        assertThat(page.locator("#add-front")).isFocused(); // ready for the next one
        assertThat(page.locator("#add-back")).hasValue("");
    }

    @Test
    void typingOverTheSuggestionReplacesItAndTheFlowIsUnchanged() throws InterruptedException {
        openEntries();
        page.keyboard().type("formaggio");
        page.keyboard().press("Tab");
        page.keyboard().type("requesón");
        page.keyboard().press("Enter");
        eventually(() -> backsInDatabase().equals(List.of("requesón")), "what was typed over it was saved");
    }

    @Test
    void enterOnTheFirstBoxJumpsToTheSuggestionJustLikeTab() throws InterruptedException {
        openEntries();
        page.keyboard().type("perche"); // no accent needed
        page.keyboard().press("Enter");
        assertThat(page.locator("#add-back")).isFocused();
        assertThat(page.locator("#add-back")).hasValue("porque");
        page.keyboard().press("Enter");
        eventually(() -> backsInDatabase().equals(List.of("porque")), "saved");
    }

    @Test
    void theSuggestionAppearsOnItsOwnJustAfterYouStopTyping() {
        openEntries();
        page.keyboard().type("casa");
        assertThat(page.locator("#add-back")).hasValue("casa"); // before touching Tab
    }

    @Test
    void anUnknownWordOrAPhraseLeavesTheOtherBoxEmpty() {
        openEntries();
        page.keyboard().type("sbrigarsi");
        page.keyboard().press("Tab");
        assertThat(page.locator("#add-back")).hasValue("");
        page.locator("#add-front").fill("il formaggio");
        page.keyboard().press("Tab");
        assertThat(page.locator("#add-back")).hasValue("");
    }

    @Test
    void theHomeQuickAddSuggestsTooAndAnnouncesItToScreenReaders() {
        page.waitForResponse("**/api/dictionary/it/es", () -> page.navigate(url("/")));
        page.locator("#quick-front").fill("scusa");
        page.keyboard().press("Tab");
        assertThat(page.locator("#quick-back")).hasValue("disculpa");
        assertThat(page.locator("#quick-add .sr-only")).hasText("Sugerencia de traducción: disculpa");
    }

    @Test
    void theColumnsSwappedMeansTheLeftBoxIsTheOneYouTypeFirst() throws InterruptedException {
        page.navigate(url("/entries"));
        page.evaluate("localStorage.setItem('simplelingo.swapColumns', '1')");
        page.waitForResponse("**/api/dictionary/es/it", () -> page.navigate(url("/entries")));
        page.locator("#add-back").fill("queso"); // Spanish is on the left now
        page.keyboard().press("Tab");
        assertThat(page.locator("#add-front")).isFocused();
        assertThat(page.locator("#add-front")).hasValue("formaggio");
    }

    @Test
    void itCanBeSwitchedOffInSettingsAndThenNothingIsAskedFor() {
        page.navigate(url("/settings"));
        page.locator("#suggest").uncheck();
        java.util.concurrent.atomic.AtomicInteger asked = new java.util.concurrent.atomic.AtomicInteger();
        page.onRequest(request -> { if (request.url().contains("/api/dictionary/")) asked.incrementAndGet(); });
        page.navigate(url("/entries"));
        page.locator("#add-front").fill("formaggio");
        page.keyboard().press("Tab");
        assertThat(page.locator("#add-back")).hasValue("");
        assertThat(asked.get()).isZero();
        page.navigate(url("/settings"));
        page.locator("#suggest").check();
        assertThat(page.locator("#suggest")).isChecked();
    }

    @Test
    void theDictionaryIsOneSmallFilePerDirectionAndAMissingOneIsJustEmpty() {
        var found = page.request().get(url("/api/dictionary/it/es"));
        assertThat(found.status()).isEqualTo(200);
        assertThat(found.headers().get("etag")).isNotBlank();
        assertThat(found.text()).contains("\"formaggio\":\"queso\"");
        var missing = page.request().get(url("/api/dictionary/it/ja"));
        assertThat(missing.status()).isEqualTo(204); // no error: nothing to suggest, and nothing for the console to complain about
    }
}
