package com.simplelingo.dictionary;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simplelingo.dictionary.TeiParser.Entry;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

class TeiParserTest {

    private static List<Entry> parse(String xml) throws Exception {
        return TeiParser.parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
    }

    static final String SAMPLE = """
            <?xml version="1.0" encoding="UTF-8"?>
            <TEI xmlns="http://www.tei-c.org/ns/1.0"><teiHeader><fileDesc><titleStmt><title>Italian-Spanish</title></titleStmt></fileDesc></teiHeader>
            <text><body>
              <entry><form><orth>casa</orth><pron>/ˈkaza/</pron></form><gramGrp><pos>n</pos></gramGrp>
                <sense><cit type="trans" xml:lang="es"><quote>casa</quote></cit><cit type="trans" xml:lang="es"><quote>hogar</quote></cit>
                  <sense><def>edificio per abitare</def></sense></sense></entry>
              <entry><form><orth>formaggio</orth></form>
                <sense><cit type="trans"><quote>queso</quote></cit></sense></entry>
              <entry><form><orth>senzatraduzione</orth></form><sense><def>nothing to translate</def></sense></entry>
              <entry><form><orth>ancora</orth></form><sense><cit type="example"><quote>this is an example, not a translation</quote></cit>
                <cit type="trans"><quote>todavía</quote></cit></sense></entry>
            </body></text></TEI>
            """;

    @Test
    void readsEachHeadwordWithItsTranslationsInOrder() throws Exception {
        assertThat(parse(SAMPLE)).containsExactly(
                new Entry("casa", List.of("casa", "hogar")),
                new Entry("formaggio", List.of("queso")),
                new Entry("ancora", List.of("todavía")));
    }

    @Test
    void entriesWithoutATranslationAreLeftOut() throws Exception {
        assertThat(parse(SAMPLE)).extracting(Entry::headword).doesNotContain("senzatraduzione");
    }

    @Test
    void aFileFromTheNetworkCannotReachOutThroughAnExternalEntity() throws Exception {
        String hostile = """
                <?xml version="1.0"?><!DOCTYPE TEI [<!ENTITY secret SYSTEM "file:///etc/hostname">]>
                <TEI><entry><form><orth>casa</orth></form><sense><cit type="trans"><quote>&secret;</quote></cit></sense></entry></TEI>
                """;
        // with DTDs switched off the entity is never read: either the parser refuses the document or the text stays empty
        try {
            assertThat(parse(hostile)).noneMatch(entry -> entry.translations().stream().anyMatch(t -> !t.isBlank() && !t.contains("&")));
        } catch (javax.xml.stream.XMLStreamException refused) {
            assertThat(refused).isNotNull();
        }
    }

    @Test
    void brokenXmlIsReportedNotSwallowed() {
        assertThatThrownBy(() -> parse("<TEI><entry><form><orth>casa")).isInstanceOf(javax.xml.stream.XMLStreamException.class);
    }
}
