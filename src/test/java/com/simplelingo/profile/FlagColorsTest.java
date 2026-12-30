package com.simplelingo.profile;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class FlagColorsTest {

    @Test
    void theLanguageInFocusWins() {
        assertThat(FlagColors.languageFor("fr", List.of("it", "fr"), "es")).isEqualTo("fr");
    }

    @Test
    void withNothingInFocusAndASingleLanguageThatLanguageIsUsed() {
        assertThat(FlagColors.languageFor(null, List.of("it"), "es")).isEqualTo("it");
    }

    @Test
    void withNothingInFocusAmongSeveralLanguagesTheLearnersOwnIsUsed() {
        assertThat(FlagColors.languageFor(null, List.of("it", "fr"), "de")).isEqualTo("de");
        assertThat(FlagColors.languageFor(null, List.of(), "en")).isEqualTo("en");
    }

    @Test
    void aLanguageWithoutColoursFallsBackToTheLearnersOwnAndThenToSpain() {
        assertThat(FlagColors.languageFor("xx", List.of("xx", "it"), "fr")).isEqualTo("fr");
        assertThat(FlagColors.languageFor("xx", List.of("xx"), "yy")).isEqualTo("es");
        assertThat(FlagColors.languageFor(null, List.of("xx"), null)).isEqualTo("es");
        assertThat(FlagColors.languageFor(null, List.of("xx"), "yy")).isEqualTo("es");
    }

    @Test
    void theGradientHasOneHardEdgedStripePerColour() {
        assertThat(FlagColors.gradient("it")).isEqualTo(
                "linear-gradient(90deg, #009246 0% 33.33%, #f4f4f0 33.33% 66.67%, #ce2b37 66.67% 100%)");
        assertThat(FlagColors.gradient("pt")).startsWith("linear-gradient(90deg, #006600 0% 20%, #006600 20% 40%, #ff0000 40% 60%");
        assertThat(FlagColors.gradient("zz")).isEqualTo(FlagColors.gradient("es")); // unknown: Spain
    }

    @Test
    void everyListedFlagProducesAValidGradient() {
        for (String language : List.of("es", "it", "fr", "de", "en", "pt", "nl", "ca", "gl", "eu", "ja", "zh", "ko", "ru", "uk", "pl", "cs", "sv",
                "da", "no", "nb", "fi", "el", "tr", "ar", "he", "hi", "ro", "hu", "ga", "id", "vi", "th")) {
            assertThat(FlagColors.gradient(language)).as(language).matches("linear-gradient\\(90deg(, #[0-9a-f]{6} [\\d.]+% [\\d.]+%)+\\)")
                    .endsWith("100%)");
        }
    }
}
