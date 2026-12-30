package com.simplelingo.entry.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class EntryClassifierTest {

    @Test
    void fewerThanFiveWordsIsACard() {
        assertThat(EntryClassifier.classify("sbrigarsi", "darse prisa")).isEqualTo(EntryType.CARD);
        assertThat(EntryClassifier.classify("dare una mano", "ayudar a alguien")).isEqualTo(EntryType.CARD);
    }

    @Test
    void fiveWordsOrMoreOnEitherSideIsANote() {
        assertThat(EntryClassifier.classify("non vedo l'ora di vederti", "tengo ganas de verte"))
                .isEqualTo(EntryType.NOTE);
        assertThat(EntryClassifier.classify("ciao", "uno dos tres cuatro cinco")).isEqualTo(EntryType.NOTE);
    }

    @Test
    void thresholdIsExactlyFive() {
        assertThat(EntryClassifier.classify("uno due tre quattro", "x")).isEqualTo(EntryType.CARD);
        assertThat(EntryClassifier.classify("uno due tre quattro cinque", "x")).isEqualTo(EntryType.NOTE);
    }
}
