package com.simplelingo.importer;

import static org.assertj.core.api.Assertions.assertThat;

import com.simplelingo.entry.TextPair;
import org.junit.jupiter.api.Test;

class RowParsersTest {

    @Test
    void parsesCsvWithHeaderAndCommas() {
        ParsedRows rows = RowParsers.parse("italiano,español\nciao,hola\nsbrigarsi,darse prisa\n", ImportFormat.CSV);
        assertThat(rows.pairs()).containsExactly(new TextPair("ciao", "hola"), new TextPair("sbrigarsi", "darse prisa"));
        assertThat(rows.skipped()).isEmpty();
    }

    @Test
    void parsesSemicolonAndTabSeparatedCsv() {
        assertThat(RowParsers.parse("ciao;hola\ngrazie;gracias", ImportFormat.CSV).pairs())
                .containsExactly(new TextPair("ciao", "hola"), new TextPair("grazie", "gracias"));
        assertThat(RowParsers.parse("ciao\thola\ngrazie\tgracias", ImportFormat.CSV).pairs())
                .containsExactly(new TextPair("ciao", "hola"), new TextPair("grazie", "gracias"));
    }

    @Test
    void csvHonoursQuotedFields() {
        ParsedRows rows = RowParsers.parse("\"ciao, amico\",\"hola, \"\"amigo\"\"\"\n", ImportFormat.CSV);
        assertThat(rows.pairs()).containsExactly(new TextPair("ciao, amico", "hola, \"amigo\""));
    }

    @Test
    void csvDoesNotTreatARegularFirstRowAsAHeader() {
        assertThat(RowParsers.parse("ciao,hola\ngrazie,gracias", ImportFormat.CSV).pairs()).hasSize(2);
    }

    @Test
    void csvReportsIncompleteRows() {
        ParsedRows rows = RowParsers.parse("ciao,hola\nsolo\n,vacío\n", ImportFormat.CSV);
        assertThat(rows.pairs()).hasSize(1);
        assertThat(rows.skipped()).hasSize(2);
    }

    @Test
    void parsesMarkdownTablesSkippingHeaderAndSeparator() {
        String markdown = """
                # Artículos

                | Italiano | Español |
                |----------|:-------:|
                | **il** libro | el libro |
                | la `casa` | la casa |

                texto suelto sin tabla

                | it | es | notas |
                | --- | --- | --- |
                | lo zaino | la mochila | masculino |
                """;
        ParsedRows rows = RowParsers.parse(markdown, ImportFormat.MARKDOWN);
        assertThat(rows.pairs()).containsExactly(
                new TextPair("il libro", "el libro"),
                new TextPair("la casa", "la casa"),
                new TextPair("lo zaino", "la mochila"));
        assertThat(rows.skipped()).isEmpty();
    }

    @Test
    void markdownKeepsEscapedPipes() {
        ParsedRows rows = RowParsers.parse("| a \\| b | c |\n", ImportFormat.MARKDOWN);
        assertThat(rows.pairs()).containsExactly(new TextPair("a | b", "c"));
    }

    @Test
    void parsesFreeTextLines() {
        String text = """
                ciao | hola
                grazie = gracias
                prego - de nada
                a presto\tnos vemos
                sin separador
                """;
        ParsedRows rows = RowParsers.parse(text, ImportFormat.TEXT);
        assertThat(rows.pairs()).containsExactly(
                new TextPair("ciao", "hola"),
                new TextPair("grazie", "gracias"),
                new TextPair("prego", "de nada"),
                new TextPair("a presto", "nos vemos"));
        assertThat(rows.skipped()).hasSize(1);
    }

    @Test
    void emptyInputYieldsNothing() {
        assertThat(RowParsers.parse("  \n ", ImportFormat.TEXT).pairs()).isEmpty();
        assertThat(RowParsers.parse(null, ImportFormat.CSV).pairs()).isEmpty();
    }

    @Test
    void detectsFormatFromNameOrContent() {
        assertThat(ImportFormat.detect("articulos.md", "| a | b |")).isEqualTo(ImportFormat.MARKDOWN);
        assertThat(ImportFormat.detect("lista.csv", "x")).isEqualTo(ImportFormat.CSV);
        assertThat(ImportFormat.detect(null, "| a | b |\n|---|---|\n| c | d |")).isEqualTo(ImportFormat.MARKDOWN);
        assertThat(ImportFormat.detect(null, "ciao | hola")).isEqualTo(ImportFormat.TEXT);
    }

    @Test
    void handlesWindowsLineEndingsAndAByteOrderMark() {
        ParsedRows rows = RowParsers.parse("\uFEFFciao;hola\r\ngrazie;gracias\r\n", ImportFormat.CSV);
        assertThat(rows.pairs()).containsExactly(new TextPair("ciao", "hola"), new TextPair("grazie", "gracias"));
    }

    @Test
    void csvQuotedFieldsMayContainLineBreaks() {
        ParsedRows rows = RowParsers.parse("\"una frase\nen dos líneas\",traducción\n", ImportFormat.CSV);
        assertThat(rows.pairs()).containsExactly(new TextPair("una frase\nen dos líneas", "traducción"));
    }

    @Test
    void csvIgnoresBlankLinesAndExtraColumns() {
        ParsedRows rows = RowParsers.parse("\n\nciao,hola,saludo,nota extra\n\n", ImportFormat.CSV);
        assertThat(rows.pairs()).containsExactly(new TextPair("ciao", "hola"));
    }

    @Test
    void csvRecognisesSpanishAndEnglishHeaders() {
        assertThat(RowParsers.parse("Palabra,Traducción\nciao,hola", ImportFormat.CSV).pairs()).hasSize(1);
        assertThat(RowParsers.parse("front,back\nciao,hola", ImportFormat.CSV).pairs()).hasSize(1);
    }

    @Test
    void markdownIgnoresLinesThatAreNotTables() {
        ParsedRows rows = RowParsers.parse("# Título\n\nSolo texto, sin tablas.\n- una lista\n", ImportFormat.MARKDOWN);
        assertThat(rows.pairs()).isEmpty();
        assertThat(rows.skipped()).isEmpty();
    }

    @Test
    void markdownReportsRowsMissingACell() {
        ParsedRows rows = RowParsers.parse("| a | b |\n|---|---|\n| solo |  |\n| x | y |\n", ImportFormat.MARKDOWN);
        assertThat(rows.pairs()).containsExactly(new TextPair("x", "y"));
        assertThat(rows.skipped()).hasSize(1);
    }

    @Test
    void markdownTablesWithoutOuterPipesWork() {
        ParsedRows rows = RowParsers.parse("it | es\n--- | ---\nciao | hola\n", ImportFormat.MARKDOWN);
        assertThat(rows.pairs()).containsExactly(new TextPair("ciao", "hola"));
    }

    @Test
    void freeTextPicksTheFirstDelimiterFound() {
        ParsedRows rows = RowParsers.parse("il caffè - el café = bebida\ndue punti: ok", ImportFormat.TEXT);
        assertThat(rows.pairs()).containsExactly(new TextPair("il caffè - el café", "bebida"));
        assertThat(rows.skipped()).hasSize(1);
    }

    @Test
    void thousandsOfBlankLinesDoNotHangTheDetection() {
        org.junit.jupiter.api.Assertions.assertTimeoutPreemptively(java.time.Duration.ofSeconds(2),
                () -> assertThat(ImportFormat.detect(null, "\n \t".repeat(200_000) + "ciao - hola")).isEqualTo(ImportFormat.TEXT));
    }

    @Test
    void whatIsInsideQuotesDoesNotDecideTheDelimiter() {
        assertThat(RowParsers.parse("\"uno, due, tre\";\"a, b, c\"\nciao;hola", ImportFormat.CSV).pairs())
                .containsExactly(new TextPair("uno, due, tre", "a, b, c"), new TextPair("ciao", "hola"));
    }

    @Test
    void aTsvIsSeparatedByTabsWhateverItsTextsContain() {
        assertThat(RowParsers.parse("ciao, bello; caro\thola, guapo; cariño", ImportFormat.CSV, "lista.TSV").pairs())
                .containsExactly(new TextPair("ciao, bello; caro", "hola, guapo; cariño"));
    }

    @Test
    void aQuoteThatIsNeverClosedDoesNotSwallowTheRest() {
        assertThat(RowParsers.parse("\"ciao,hola\ngrazie,gracias\nprego,de nada", ImportFormat.CSV).pairs()).hasSize(3)
                .contains(new TextPair("grazie", "gracias"), new TextPair("prego", "de nada"));
        assertThat(RowParsers.parse("\"dolce\" vita,la buena vida\ngrazie,gracias", ImportFormat.CSV).pairs())
                .contains(new TextPair("grazie", "gracias"));
    }

    @Test
    void theLanguageAndTheLabelsOfAnExportedFileComeBack() {
        assertThat(RowParsers.parse("front,back,language,tags,type\n\"chien\",\"perro\",fr,\"animales,casa\",CARD\n\"cane\",\"perro\",it,\"\",CARD", ImportFormat.CSV).pairs())
                .containsExactly(new TextPair("chien", "perro", "fr", "animales,casa"), new TextPair("cane", "perro", "it", null));
    }

    @Test
    void rowsTooLongToBeSavedAreSkippedInThePreview() {
        ParsedRows rows = RowParsers.parse("x".repeat(2001) + " = y\nciao = hola", ImportFormat.TEXT);
        assertThat(rows.pairs()).containsExactly(new TextPair("ciao", "hola"));
        assertThat(rows.skipped()).containsExactly("line:1");
    }
}
