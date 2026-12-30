package com.simplelingo.dictionary;

import static org.assertj.core.api.Assertions.assertThat;

import com.simplelingo.dictionary.TeiParser.Entry;
import java.util.List;
import org.junit.jupiter.api.Test;

class LexiconTest {

    private static Entry entry(String headword, String... translations) {
        return new Entry(headword, List.of(translations));
    }

    private static final List<Entry> NONE = List.of();

    @Test
    void aWordMapsToItsMainTranslationInLowerCase() {
        var words = Lexicon.forward(List.of(entry("Casa", "casa", "hogar"), entry("formaggio", "queso")), NONE, "es");
        assertThat(words).containsEntry("casa", "casa").containsEntry("formaggio", "queso").hasSize(2);
    }

    @Test
    void aWordWithSeveralEntriesAndManySensesGetsNoGuess() {
        // "essere" is a noun with two translations and a verb with four: the verb's come first, and "haber" is the first of them
        var words = Lexicon.forward(List.of(entry("essere", "existir", "estar"), entry("essere", "haber", "ser", "estar", "haber")), List.of(entry("haber", "avere")), "es");
        assertThat(words.get("essere")).isNull(); // many senses and nothing confirms any: no suggestion rather than a guess
    }

    @Test
    void aWordWithManySensesTakesTheTranslationTheOtherDirectionConfirms() {
        // "house" lists a rare word first; the Spanish side says casa -> house, which picks the common meaning
        var direct = List.of(entry("house", "casalicio", "hogar", "vivienda", "casa", "morada"));
        var back = List.of(entry("casa", "house", "home"));
        assertThat(Lexicon.forward(direct, back, "es")).containsEntry("house", "casa");
    }

    @Test
    void aWordWithManySensesAndNoConfirmationGetsNoSuggestion() {
        var direct = List.of(entry("cheese", "patata", "queso", "importante", "jefe"));
        assertThat(Lexicon.forward(direct, NONE, "es")).isEmpty();
        assertThat(Lexicon.forward(direct, List.of(entry("queso", "cheese")), "es")).containsEntry("cheese", "queso");
    }

    @Test
    void aWordWithFewSensesIsTrustedWithoutConfirmation() {
        assertThat(Lexicon.forward(List.of(entry("ancora", "todavía", "aún", "ancla")), NONE, "es")).containsEntry("ancora", "todavía");
        assertThat(Lexicon.forward(List.of(entry("ancora", "todavía", "aún", "ancla", "áncora")), NONE, "es")).isEmpty();
    }

    @Test
    void repeatedTranslationsCountOnce() {
        var words = Lexicon.forward(List.of(entry("essere", "ser", "ser", "ser", "ser", "estar")), NONE, "es");
        assertThat(words).containsEntry("essere", "ser");
    }

    @Test
    void phrasesAreNotIndexedBecauseYouTypeASingleWord() {
        var words = Lexicon.forward(List.of(entry("a presto", "hasta pronto"), entry("a", "a"), entry("123", "x"), entry("Alto Adige", "Alto Adigio")), NONE, "es");
        assertThat(words).isEmpty();
    }

    @Test
    void notesInBracketsAreDroppedAndSoIsTheEnglishInfinitiveMarker() {
        assertThat(Lexicon.clean("to run (fast)", "en")).isEqualTo("run");
        assertThat(Lexicon.clean("correr [verbo]", "es")).isEqualTo("correr");
        assertThat(Lexicon.clean("to be", "es")).isEqualTo("to be"); // only into English
        assertThat(Lexicon.clean("to", "en")).isEqualTo("to");
        assertThat(Lexicon.clean("  casa   grande ", "es")).isEqualTo("casa grande");
    }

    @Test
    void aTranslationThatIsOnlyANoteIsSkippedForTheNextOne() {
        var words = Lexicon.forward(List.of(entry("bello", "(adjetivo)", "bonito")), NONE, "es");
        assertThat(words).containsEntry("bello", "bonito");
    }

    @Test
    void absurdlyLongTranslationsAreNotSuggested() {
        var words = Lexicon.forward(List.of(entry("bello", "x".repeat(60))), NONE, "es");
        assertThat(words).isEmpty();
    }

    @Test
    void readingADictionaryBackwardsKeysItByTheTranslationAndKeepsTheHeadwordsCase() {
        var words = Lexicon.inverted(List.of(entry("Haus", "casa"), entry("Heim", "hogar", "casa"), entry("Gleichgewicht", "equilibrio de cuerpos")), NONE, "es");
        assertThat(words).containsEntry("casa", "Haus").containsEntry("hogar", "Heim");
        assertThat(words).doesNotContainKey("equilibrio de cuerpos"); // a phrase cannot be looked up by a single word
    }

    @Test
    void readingBackwardsAlsoNeedsTheTranslationToBeTrustworthy() {
        // spa-eng says "casa" has seven English senses; only "house" is confirmed by the English-to-Spanish side
        var spanish = List.of(entry("casa", "household", "firm", "house", "home", "dynasty", "chamber", "family"));
        var english = List.of(entry("house", "casa"));
        assertThat(Lexicon.inverted(spanish, english, "en")).containsEntry("house", "casa");
        assertThat(Lexicon.inverted(spanish, NONE, "en")).isEmpty();
    }

    @Test
    void whatCountsAsAWord() {
        assertThat(Lexicon.isWord("perché")).isTrue();
        assertThat(Lexicon.isWord("l'acqua")).isTrue();
        assertThat(Lexicon.isWord("Haus-tür")).isTrue();
        assertThat(Lexicon.isWord("a")).isFalse();
        assertThat(Lexicon.isWord("dos palabras")).isFalse();
        assertThat(Lexicon.isWord("abc1")).isFalse();
        assertThat(Lexicon.isWord("--")).isFalse();
    }
}
