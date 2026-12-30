package com.simplelingo.dictionary;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

/**
 * Reads the TEI files the FreeDict dictionaries are written in: for each {@code <entry>}, its headword
 * ({@code <orth>}) and its translations in order ({@code <cit type="trans"><quote>}). Streaming, so even a very large
 * dictionary never sits in memory as a tree. External entities and DTDs are switched off: the file comes from the network.
 */
final class TeiParser {

    /** One headword and its translations, most important first. */
    record Entry(String headword, List<String> translations) {
    }

    private TeiParser() {
    }

    static List<Entry> parse(InputStream tei) throws XMLStreamException {
        XMLInputFactory factory = XMLInputFactory.newFactory();
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        factory.setProperty(XMLInputFactory.IS_COALESCING, true);
        XMLStreamReader xml = factory.createXMLStreamReader(tei);
        List<Entry> entries = new ArrayList<>();
        String headword = null;
        List<String> translations = new ArrayList<>();
        boolean inEntry = false;
        boolean inOrth = false;
        boolean inTranslation = false;
        boolean inQuote = false;
        StringBuilder text = new StringBuilder();
        try {
            while (xml.hasNext()) {
                switch (xml.next()) {
                    case XMLStreamConstants.START_ELEMENT -> {
                        switch (xml.getLocalName()) {
                            case "entry" -> {
                                inEntry = true;
                                headword = null;
                                translations = new ArrayList<>();
                            }
                            case "orth" -> {
                                inOrth = inEntry && headword == null;
                                text.setLength(0);
                            }
                            case "cit" -> inTranslation = inEntry && "trans".equals(xml.getAttributeValue(null, "type"));
                            case "quote" -> {
                                inQuote = inTranslation;
                                text.setLength(0);
                            }
                            default -> { }
                        }
                    }
                    case XMLStreamConstants.CHARACTERS -> {
                        if (inOrth || inQuote) {
                            text.append(xml.getText());
                        }
                    }
                    case XMLStreamConstants.END_ELEMENT -> {
                        switch (xml.getLocalName()) {
                            case "orth" -> {
                                if (inOrth) {
                                    headword = text.toString().strip();
                                }
                                inOrth = false;
                            }
                            case "quote" -> {
                                if (inQuote && !text.toString().isBlank()) {
                                    translations.add(text.toString().strip());
                                }
                                inQuote = false;
                            }
                            case "cit" -> inTranslation = false;
                            case "entry" -> {
                                if (headword != null && !headword.isEmpty() && !translations.isEmpty()) {
                                    entries.add(new Entry(headword, translations));
                                }
                                inEntry = false;
                            }
                            default -> { }
                        }
                    }
                    default -> { }
                }
            }
        } finally {
            xml.close();
        }
        return entries;
    }
}
