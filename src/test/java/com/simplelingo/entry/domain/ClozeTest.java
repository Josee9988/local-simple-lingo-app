package com.simplelingo.entry.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ClozeTest {

    @Test
    void anEntryIsAFillInTheBlankWhenItsFrontHasWordsInDoubleBraces() {
        assertThat(Cloze.is("Il gatto {{mangia}} il pesce")).isTrue();
        assertThat(Cloze.is("Il gatto mangia il pesce")).isFalse();
        assertThat(Cloze.is("{{}}")).isFalse();
        assertThat(Cloze.is(null)).isFalse();
    }

    @Test
    void theHiddenWordsBecomeHolesAndTheAnswerIsTheWords() {
        String front = "Il {{gatto}} {{mangia}} il pesce";
        assertThat(Cloze.prompt(front)).isEqualTo("Il […] […] il pesce");
        assertThat(Cloze.hidden(front)).containsExactly("gatto", "mangia");
        assertThat(Cloze.sentence(front)).isEqualTo("Il gatto mangia il pesce");
    }

    @Test
    void theTranslationRidesAlongAsAnOptionalRemark() {
        assertThat(Cloze.expected("Il gatto {{mangia}}", "El gato come")).isEqualTo("mangia (El gato come)");
        assertThat(Cloze.expected("Il gatto {{mangia}}", " ")).isEqualTo("mangia");
        assertThat(Cloze.expected("Il {{gatto}} {{mangia}}", null)).isEqualTo("gatto mangia");
    }

    @Test
    void dollarsAndBackslashesInTheSentenceStayAsTheyAre() {
        assertThat(Cloze.prompt("Costa {{5$}} \\ ok")).isEqualTo("Costa […] \\ ok");
    }
}
