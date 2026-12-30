package com.simplelingo.packs;

import static org.assertj.core.api.Assertions.assertThat;

import com.simplelingo.profile.Level;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import tools.jackson.databind.json.JsonMapper;

/** The shipped starter library is content, so it is tested like code: organised, complete in every gloss, and free of duplicates. */
class PackFilesTest {

    private static final Map<String, PackService.PackFile> PACKS = new HashMap<>();
    private static final Map<String, String> FILE_OF = new HashMap<>();

    @BeforeAll
    static void load() throws IOException {
        JsonMapper mapper = JsonMapper.builder().build();
        for (Resource resource : new PathMatchingResourcePatternResolver().getResources("classpath*:packs/*.json")) {
            try (InputStream in = resource.getInputStream()) {
                PackService.PackFile pack = mapper.readValue(in, PackService.PackFile.class);
                PACKS.put(pack.id(), pack);
                FILE_OF.put(pack.id(), resource.getFilename());
            }
        }
    }

    @Test
    void theItalianLibraryCoversEveryLevelFromBeginnerToUpperIntermediate() {
        for (Level level : Level.values()) {
            assertThat(PACKS.values()).filteredOn(p -> p.language().equals("it") && p.level() == level)
                    .as("Italian packs at " + level).hasSizeGreaterThanOrEqualTo(6);
            assertThat(PACKS.values().stream().filter(p -> p.language().equals("it") && p.level() == level).mapToInt(p -> p.entries().size()).sum())
                    .as("Italian entries at " + level).isGreaterThanOrEqualTo(300);
        }
        assertThat(PACKS.values()).filteredOn(p -> p.level() == Level.A1).hasSizeGreaterThanOrEqualTo(5);
        assertThat(PACKS.values().stream().mapToInt(p -> p.entries().size()).sum()).isGreaterThanOrEqualTo(3500);
    }

    @Test
    void everyShippedLanguageCoversBeginnerToIntermediate() {
        for (String language : List.of("fr", "de", "pt", "en")) {
            for (Level level : List.of(Level.A1, Level.A2, Level.B1)) {
                assertThat(PACKS.values()).filteredOn(p -> p.language().equals(language) && p.level() == level)
                        .as(language + " packs at " + level).isNotEmpty();
            }
            assertThat(PACKS.values()).filteredOn(p -> p.language().equals(language)).hasSizeGreaterThanOrEqualTo(8);
        }
    }

    @Test
    void everyPackIsNamedAfterItsLanguageLevelAndTheme() {
        Pattern shape = Pattern.compile("[a-z]{2}-[a-c][12](-[a-z0-9-]+)?");
        PACKS.values().forEach(p -> {
            assertThat(p.id()).as("id").matches(shape);
            assertThat(p.id()).startsWith(p.language() + "-" + p.level().name().toLowerCase() + (p.id().length() == 5 ? "" : "-"));
            assertThat(FILE_OF.get(p.id())).as("file of " + p.id()).isEqualTo(p.id() + ".json");
        });
    }

    @Test
    void everyPackHasATitleAndEveryEntryBothGlosses() {
        PACKS.values().forEach(p -> {
            assertThat(p.title()).as(p.id() + " title").containsKeys("es", "en");
            assertThat(p.title().get("es")).contains(p.level().name());
            assertThat(p.about()).as(p.id() + " about").isNotBlank();
            boolean pictures = p.entries().stream().allMatch(e -> e.image() != null);
            assertThat(p.entries()).as(p.id() + " entries").hasSizeBetween(pictures ? 5 : 25, 60);
            p.entries().forEach(e -> {
                assertThat(e.front()).as(p.id() + " front").isNotBlank().hasSizeLessThanOrEqualTo(100);
                // English is only taught to Spanish speakers; every other language also carries an English gloss
                assertThat(e.back()).as(p.id() + " / " + e.front()).containsKey("es");
                if (!p.language().equals("en")) assertThat(e.back()).as(p.id() + " / " + e.front()).containsKey("en");
                e.back().values().forEach(gloss -> assertThat(gloss).as(p.id() + " / " + e.front()).isNotBlank().hasSizeLessThanOrEqualTo(220)
                        .isEqualTo(gloss.strip()));
                assertThat(e.front()).isEqualTo(e.front().strip());
            });
        });
    }

    @Test
    void noWordIsRepeatedInsideOrAcrossPacksOfTheSameLanguage() {
        Map<String, String> firstSeen = new HashMap<>();
        List<String> repeats = new ArrayList<>();
        PACKS.values().stream().sorted((a, b) -> a.id().compareTo(b.id())).forEach(p -> p.entries().forEach(e -> {
            String key = p.language() + ":" + e.front().toLowerCase();
            String earlier = firstSeen.putIfAbsent(key, p.id());
            if (earlier != null) repeats.add(e.front() + " (" + earlier + ", " + p.id() + ")");
        }));
        assertThat(repeats).isEmpty();
    }

    @Test
    void everyItalianLevelHasPicturesAboutItsGrammarAndVocabulary() {
        for (Level level : Level.values()) {
            long pictures = PACKS.values().stream().filter(p -> p.language().equals("it") && p.level() == level)
                    .flatMap(p -> p.entries().stream()).filter(e -> e.image() != null).count();
            assertThat(pictures).as("Italian pictures at " + level).isGreaterThanOrEqualTo(50);
        }
    }

    @Test
    void everyPictureIsARealImageWithItsThumbnailAndBothGlosses() throws IOException {
        List<String> seen = new ArrayList<>();
        for (PackService.PackFile pack : PACKS.values()) {
            for (PackService.PackEntry e : pack.entries()) {
                if (e.image() == null) {
                    continue;
                }
                assertThat(seen).as("picture used twice: " + e.image()).doesNotContain(e.image());
                seen.add(e.image());
                byte[] data = read("packs/" + e.image());
                assertThat(com.simplelingo.entry.domain.ImageFormats.detect(data)).as(e.image()).isEqualTo("image/png");
                assertThat(data.length).as(e.image() + " size").isBetween(2_000, 400_000);
                byte[] thumb = read("packs/" + e.image().replace(".png", ".thumb.png"));
                assertThat(com.simplelingo.entry.domain.ImageFormats.detect(thumb)).as(e.image() + " thumbnail").isEqualTo("image/png");
                assertThat(thumb.length).as(e.image() + " thumbnail size").isLessThan(data.length).isLessThanOrEqualTo(512 * 1024);
                assertThat(e.back()).as(pack.id() + " / " + e.front()).containsKeys("es", "en");
                assertThat(e.back().get("es").length()).as(e.front() + " explanation").isGreaterThan(20);
            }
        }
        assertThat(seen).hasSizeGreaterThanOrEqualTo(310);
    }

    private static byte[] read(String path) throws IOException {
        try (InputStream in = new org.springframework.core.io.ClassPathResource(path).getInputStream()) {
            return in.readAllBytes();
        }
    }
}
