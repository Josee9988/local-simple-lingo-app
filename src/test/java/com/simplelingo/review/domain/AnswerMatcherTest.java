package com.simplelingo.review.domain;

import static com.simplelingo.review.domain.AnswerMatcher.Verdict.EXACT;
import static com.simplelingo.review.domain.AnswerMatcher.Verdict.TYPO;
import static com.simplelingo.review.domain.AnswerMatcher.Verdict.WRONG;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class AnswerMatcherTest {

    @Test
    void ignoresCaseAccentsAndPunctuation() {
        assertThat(AnswerMatcher.match("PERCHE", "perché")).isEqualTo(EXACT);
        assertThat(AnswerMatcher.match("donde esta", "¿Dónde está?")).isEqualTo(EXACT);
    }

    @Test
    void acceptsAnySlashOrSemicolonSeparatedAlternative() {
        assertThat(AnswerMatcher.match("hogar", "casa / hogar")).isEqualTo(EXACT);
        assertThat(AnswerMatcher.match("casa", "hogar; casa")).isEqualTo(EXACT);
    }

    @Test
    void parentheticalRemarkIsOptional() {
        assertThat(AnswerMatcher.match("casa", "casa (de campo)")).isEqualTo(EXACT);
        assertThat(AnswerMatcher.match("casa de campo", "casa (de campo)")).isEqualTo(EXACT);
    }

    @Test
    void toleratesSmallTyposProportionalToLength() {
        assertThat(AnswerMatcher.match("sbrigarse", "sbrigarsi")).isEqualTo(TYPO);
        assertThat(AnswerMatcher.match("settimanna", "settimana")).isEqualTo(TYPO);
        assertThat(AnswerMatcher.match("incomprensibile", "incomprensibele")).isEqualTo(TYPO);
    }

    @Test
    void shortWordsGetNoTolerance() {
        assertThat(AnswerMatcher.match("ca", "casa")).isEqualTo(WRONG);
        assertThat(AnswerMatcher.match("pie", "pan")).isEqualTo(WRONG);
        assertThat(AnswerMatcher.match("e", "è")).isEqualTo(EXACT);
    }

    @Test
    void rejectsWrongAndBlankAnswers() {
        assertThat(AnswerMatcher.match("gatto", "perro")).isEqualTo(WRONG);
        assertThat(AnswerMatcher.match("", "perro")).isEqualTo(WRONG);
        assertThat(AnswerMatcher.match("   ", "perro")).isEqualTo(WRONG);
        assertThat(AnswerMatcher.match(null, "perro")).isEqualTo(WRONG);
    }

    @Test
    void levenshteinDistance() {
        assertThat(AnswerMatcher.levenshtein("kitten", "sitting")).isEqualTo(3);
        assertThat(AnswerMatcher.levenshtein("", "abc")).isEqualTo(3);
        assertThat(AnswerMatcher.levenshtein("abc", "abc")).isZero();
    }

    @Test
    void typoToleranceAppliesToTheClosestAlternative() {
        assertThat(AnswerMatcher.match("incomprensibel", "chiaro / incomprensibile")).isEqualTo(TYPO);
        assertThat(AnswerMatcher.match("chiaro", "chiaro / incomprensibile")).isEqualTo(EXACT);
    }

    @Test
    void spanishLettersAreComparedWithoutAccentsOrTildes() {
        assertThat(AnswerMatcher.match("ano", "año")).isEqualTo(EXACT);
        assertThat(AnswerMatcher.match("canción", "cancion")).isEqualTo(EXACT);
    }

    @Test
    void extraWhitespaceAndPunctuationDoNotMatter() {
        assertThat(AnswerMatcher.match("  darse   prisa!! ", "darse prisa")).isEqualTo(EXACT);
        assertThat(AnswerMatcher.match("darse-prisa", "darse prisa")).isEqualTo(EXACT);
    }

    @Test
    void anAnswerThatIsOnlyAPrefixIsWrongForShortWords() {
        assertThat(AnswerMatcher.match("ca", "casa")).isEqualTo(WRONG);
    }

    @Test
    void emptyExpectedTextNeverMatchesAnything() {
        assertThat(AnswerMatcher.match("algo", "")).isEqualTo(WRONG);
        assertThat(AnswerMatcher.match("algo", null)).isEqualTo(WRONG);
    }

    @Test
    void longerTargetsAllowTwoTypos() {
        assertThat(AnswerMatcher.match("incompresibile", "incomprensibile")).isEqualTo(TYPO);
        assertThat(AnswerMatcher.match("inconpresibile", "incomprensibile")).isEqualTo(TYPO);
        assertThat(AnswerMatcher.match("inconpresibele", "incomprensibile")).isEqualTo(WRONG);
    }
}
