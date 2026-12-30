package com.simplelingo.common.text;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TextNormalizerTest {

    @Test
    void stripsCaseAccentsPunctuationAndExtraSpaces() {
        assertThat(TextNormalizer.normalize("  ¿Dónde  está? ")).isEqualTo("donde esta");
        assertThat(TextNormalizer.normalize("Perché")).isEqualTo("perche");
        assertThat(TextNormalizer.normalize("año")).isEqualTo("ano");
    }

    @Test
    void marksThatMakeAnotherLetterStay() {
        assertThat(TextNormalizer.normalize("がき")).isEqualTo("がき").isNotEqualTo(TextNormalizer.normalize("かき"));
        assertThat(TextNormalizer.normalize("हिन्दी")).isEqualTo("हिन्दी");
        assertThat(TextNormalizer.normalize("한국어")).isEqualTo("한국어");
        assertThat(TextNormalizer.normalize("ёлка")).isEqualTo("елка"); // in these scripts it is the same letter with an accent
    }

    @Test
    void emojiLeaveNothingBehind() {
        assertThat(TextNormalizer.normalize("casa ❤️")).isEqualTo("casa");
        assertThat(TextNormalizer.normalize("✈️")).isEmpty();
        assertThat(TextNormalizer.normalize("1️⃣ uno")).isEqualTo("1 uno");
    }

    @Test
    void wordsAreEstimatedWhereTheyAreNotSeparated() {
        assertThat(TextNormalizer.wordCount("猫")).isEqualTo(1);
        assertThat(TextNormalizer.wordCount("私は毎朝コーヒーを飲みます")).isGreaterThanOrEqualTo(5);
    }

    @Test
    void nullAndBlankBecomeEmpty() {
        assertThat(TextNormalizer.normalize(null)).isEmpty();
        assertThat(TextNormalizer.normalize("  ...  ")).isEmpty();
    }

    @Test
    void countsOnlyRealWords() {
        assertThat(TextNormalizer.wordCount("dare una mano")).isEqualTo(3);
        assertThat(TextNormalizer.wordCount("  ciao ")).isEqualTo(1);
        assertThat(TextNormalizer.wordCount("a - b")).isEqualTo(2);
        assertThat(TextNormalizer.wordCount("")).isZero();
        assertThat(TextNormalizer.wordCount(null)).isZero();
    }

    @Test
    void keepsDigitsAndNonLatinLetters() {
        assertThat(TextNormalizer.normalize("Capitolo 12: Привет!")).isEqualTo("capitolo 12 привет");
    }

    @Test
    void treatsPunctuationOnlyTokensAsNotWords() {
        assertThat(TextNormalizer.wordCount("... --- !!!")).isZero();
        assertThat(TextNormalizer.wordCount("ciao, come stai?")).isEqualTo(3);
    }

    @Test
    void wordCountIgnoresRepeatedWhitespaceAndNewlines() {
        assertThat(TextNormalizer.wordCount("uno\n\n due\t tre")).isEqualTo(3);
    }
}
