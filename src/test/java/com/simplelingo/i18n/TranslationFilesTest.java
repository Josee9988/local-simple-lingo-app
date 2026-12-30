package com.simplelingo.i18n;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Guards the translation files, so adding a language (or a string) cannot silently break the interface:
 * every language has exactly the same keys and placeholders, and every key the code uses exists.
 */
class TranslationFilesTest {

    private static final Path I18N = Path.of("src/main/resources/static/i18n");
    private static final Path SOURCES = Path.of("src/main");
    private static final Path WEB = Path.of("frontend/src");
    private static final JsonMapper MAPPER = JsonMapper.builder().build();
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{(\\d+)}");

    private static Map<String, String> load(Path file) throws IOException {
        return MAPPER.readValue(Files.readString(file), new TypeReference<>() { });
    }

    private static Stream<Path> bundles() throws IOException {
        return Files.list(I18N).filter(p -> p.toString().endsWith(".json")).sorted();
    }

    private static Set<String> placeholders(String text) {
        Set<String> found = new TreeSet<>();
        Matcher matcher = PLACEHOLDER.matcher(text);
        while (matcher.find()) {
            found.add(matcher.group(1));
        }
        return found;
    }

    @Test
    void englishIsAlwaysThereBecauseItIsTheFallback() {
        assertThat(I18N.resolve("en.json")).exists();
        assertThat(I18N.resolve("es.json")).exists();
    }

    @Test
    void everyLanguageHasExactlyTheKeysOfEnglish() throws IOException {
        Set<String> english = load(I18N.resolve("en.json")).keySet();
        for (Path file : bundles().toList()) {
            Set<String> keys = load(file).keySet();
            assertThat(keys).as("keys missing from " + file.getFileName()).containsAll(english);
            assertThat(english).as("keys in " + file.getFileName() + " that English lacks").containsAll(keys);
        }
    }

    @Test
    void translationsKeepTheSamePlaceholdersAsEnglish() throws IOException {
        Map<String, String> english = load(I18N.resolve("en.json"));
        for (Path file : bundles().toList()) {
            Map<String, String> translated = load(file);
            for (var entry : english.entrySet()) {
                assertThat(placeholders(translated.get(entry.getKey())))
                        .as("%s: placeholders of %s", file.getFileName(), entry.getKey())
                        .isEqualTo(placeholders(entry.getValue()));
            }
        }
    }

    @Test
    void noTranslationIsEmpty() throws IOException {
        for (Path file : bundles().toList()) {
            load(file).forEach((key, value) -> assertThat(value).as("%s in %s", key, file.getFileName()).isNotBlank());
        }
    }

    @Test
    void pluralFormsAlwaysComeWithAnOtherForm() throws IOException {
        for (Path file : bundles().toList()) {
            Set<String> keys = load(file).keySet();
            for (String key : keys) {
                if (key.endsWith("_one")) {
                    assertThat(keys).as("%s needs %s", file.getFileName(), key.replace("_one", "_other")).contains(key.replace("_one", "_other"));
                }
            }
        }
    }

    /** Every {@code t('key')}, {@code tn('key')}, {@code #{key}} or {@code LocalizedException("key")} in the code names a real key. */
    @Test
    void everyKeyTheCodeUsesExists() throws IOException {
        Set<String> keys = load(I18N.resolve("en.json")).keySet();
        Pattern js = Pattern.compile("\\b(?:t|tn)\\(\\s*['`]([a-zA-Z][\\w.]*)['`]");
        Pattern thymeleaf = Pattern.compile("#\\{([a-zA-Z][\\w.]*)[(}]");
        Pattern java = Pattern.compile("(?:LocalizedException\\(\\s*(?:\\d+,\\s*)?|MessageSource.*?getMessage\\(|problem\\([^\"]*)\"((?:error|problem|notification)\\.[\\w.]+)\"");
        Pattern titles = Pattern.compile("head\\('([\\w.]+)',\\s*'([\\w.]+)'\\)");

        java.util.List<String> missing = new ArrayList<>();
        try (Stream<Path> files = Stream.concat(Files.walk(SOURCES), Files.walk(WEB))) {
            for (Path file : files.filter(f -> f.toString().matches(".*\\.(ts|tsx|html|java)$") && !f.toString().matches(".*\\.test\\.[jt]sx?$")).toList()) {
                String name = file.toString();
                String text = Files.readString(file);
                Set<String> used = new TreeSet<>();
                if ((name.endsWith(".ts") || name.endsWith(".tsx")) && !name.contains("/i18n/")) {
                    collect(js, text, used);
                } else if (name.endsWith(".html")) {
                    collect(thymeleaf, text, used);
                    Matcher head = titles.matcher(text);
                    while (head.find()) {
                        used.add(head.group(1));
                        used.add(head.group(2));
                    }
                } else if (name.endsWith(".java")) {
                    collect(java, text, used);
                }
                for (String key : used) {
                    // plural keys are written without their suffix
                    if (!keys.contains(key) && !keys.contains(key + "_other") && !key.endsWith(".")) {
                        missing.add(file.getFileName() + " -> " + key);
                    }
                }
            }
        }
        assertThat(missing).as("keys used in code but missing from en.json").isEmpty();
    }

    private static void collect(Pattern pattern, String text, Set<String> into) {
        Matcher matcher = pattern.matcher(text);
        while (matcher.find()) {
            into.add(matcher.group(1));
        }
    }

    /** No interface text may be left hard-coded in the web app or its page: accented Spanish characters outside comments give it away. */
    @Test
    void noSpanishTextIsLeftInTemplatesOrScripts() throws IOException {
        Pattern spanish = Pattern.compile("[áéíóúñ¿¡«»]");
        java.util.List<String> offenders = new ArrayList<>();
        try (Stream<Path> files = Stream.concat(Files.walk(SOURCES.resolve("resources/templates")), Files.walk(WEB))) {
            for (Path file : files.filter(p -> p.toString().matches(".*\\.(tsx?|html)$") && !p.toString().matches(".*\\.test\\.[jt]sx?$")).toList()) {
                int number = 0;
                for (String line : Files.readAllLines(file)) {
                    number++;
                    String code = line.replaceAll("<!--.*?-->", "").replaceAll("^\\s*(//|\\*|/\\*).*", "").replaceAll("\\s//\\s.*$", "");
                    // template placeholders (th:text="...") hold only fallback text for designers; the real text is the key
                    if (spanish.matcher(code).find() && !code.contains("th:")) {
                        offenders.add(file.getFileName() + ":" + number + " " + line.strip());
                    }
                }
            }
        }
        assertThat(offenders).as("hard-coded Spanish").isEmpty();
    }
}
