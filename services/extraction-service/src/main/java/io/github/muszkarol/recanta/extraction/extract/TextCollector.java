package io.github.muszkarol.recanta.extraction.extract;

import java.util.Set;
import org.xml.sax.Attributes;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.DefaultHandler;

/**
 * Collects plain text from Tika's XHTML stream. Table rows become lines with tab-separated cells so chunking
 * and PII detection keep cells apart.
 */
class TextCollector extends DefaultHandler {

    static final class LimitReached extends SAXException {
        LimitReached() {
            super("Text limit reached");
        }
    }

    private static final Set<String> BLOCKS = Set.of("p", "div", "li", "dt", "dd", "pre", "blockquote", "br",
            "h1", "h2", "h3", "h4", "h5", "h6", "caption", "tr");
    private static final Set<String> CELLS = Set.of("td", "th");

    private final StringBuilder text = new StringBuilder();
    private final int maxCharacters;
    private int tables;
    private boolean truncated;

    TextCollector(int maxCharacters) {
        this.maxCharacters = maxCharacters;
    }

    @Override
    public void startElement(String uri, String localName, String qName, Attributes atts) {
        if ("table".equals(localName)) {
            tables++;
        }
    }

    @Override
    public void endElement(String uri, String localName, String qName) throws SAXException {
        if (CELLS.contains(localName)) {
            append("\t", 0, 1);
        } else if (BLOCKS.contains(localName)) {
            append("\n", 0, 1);
        }
    }

    @Override
    public void characters(char[] ch, int start, int length) throws SAXException {
        append(new String(ch, start, length), 0, length);
    }

    private void append(String s, int start, int length) throws SAXException {
        int room = maxCharacters - text.length();
        if (length > room) {
            text.append(s, start, start + room);
            truncated = true;
            throw new LimitReached();
        }
        text.append(s, start, start + length);
    }

    String text() {
        return text.toString();
    }

    int tables() {
        return tables;
    }

    boolean truncated() {
        return truncated;
    }
}
