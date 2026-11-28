package com.jlearning.infrastructure.opml;

import com.jlearning.core.catalog.port.OpmlParser;
import org.springframework.stereotype.Component;

import javax.xml.XMLConstants;
import javax.xml.stream.Location;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * ADM-04: reads OPML 1.0, 1.1 and 2.0 with the JDK's StAX parser. DTDs and external entities are
 * disabled and any DOCTYPE is rejected (XXE and entity-expansion safe). Nesting depth and outline
 * count are capped so a hostile paste can't exhaust memory.
 */
@Component
public class StaxOpmlParser implements OpmlParser {

    static final int MAX_DEPTH = 20;
    static final int MAX_OUTLINES = 5_000;

    private final XMLInputFactory factory;

    public StaxOpmlParser() {
        factory = XMLInputFactory.newDefaultFactory();
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        factory.setProperty(XMLInputFactory.IS_NAMESPACE_AWARE, false);
        factory.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        factory.setProperty(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
    }

    @Override
    public OpmlDocument parse(String opml) {
        if (opml == null || opml.isBlank()) {
            throw new OpmlParseException("the text is empty.");
        }
        XMLStreamReader reader = null;
        try {
            reader = factory.createXMLStreamReader(new StringReader(opml.strip()));
            return read(reader);
        } catch (XMLStreamException e) {
            throw new OpmlParseException(describe(e), e);
        } finally {
            close(reader);
        }
    }

    private OpmlDocument read(XMLStreamReader reader) throws XMLStreamException {
        List<OpmlOutline> outlines = new ArrayList<>();
        StringBuilder title = null;
        String documentTitle = null;
        boolean sawRoot = false;
        boolean sawBody = false;
        int elementDepth = 0;
        int bodyDepth = -1;
        int outlineDepth = 0;
        int outlineCount = 0;

        while (reader.hasNext()) {
            int event = reader.next();
            switch (event) {
                case XMLStreamConstants.DTD ->
                        throw new OpmlParseException("DOCTYPE declarations are not allowed.");
                case XMLStreamConstants.START_ELEMENT -> {
                    elementDepth++;
                    String name = reader.getLocalName().toLowerCase(Locale.ROOT);
                    if (elementDepth == 1) {
                        if (!name.equals("opml")) {
                            throw new OpmlParseException("the root element is <" + reader.getLocalName()
                                    + ">, not <opml>.");
                        }
                        sawRoot = true;
                    } else if (elementDepth == 2 && name.equals("body")) {
                        sawBody = true;
                        bodyDepth = elementDepth;
                    } else if (elementDepth == 3 && name.equals("title") && bodyDepth < 0 && documentTitle == null) {
                        title = new StringBuilder();
                    } else if (name.equals("outline") && bodyDepth > 0) {
                        outlineDepth++;
                        if (outlineDepth > MAX_DEPTH) {
                            throw new OpmlParseException("outlines are nested more than " + MAX_DEPTH + " levels deep.");
                        }
                        if (++outlineCount > MAX_OUTLINES) {
                            throw new OpmlParseException("the file has more than " + MAX_OUTLINES + " outlines.");
                        }
                        outlineFrom(reader).ifPresent(outlines::add);
                    }
                }
                case XMLStreamConstants.CHARACTERS, XMLStreamConstants.CDATA -> {
                    if (title != null) {
                        title.append(reader.getText());
                    }
                }
                case XMLStreamConstants.END_ELEMENT -> {
                    String name = reader.getLocalName().toLowerCase(Locale.ROOT);
                    if (title != null && name.equals("title")) {
                        documentTitle = trimToNull(title.toString());
                        title = null;
                    } else if (name.equals("outline") && bodyDepth > 0) {
                        outlineDepth--;
                    } else if (elementDepth == bodyDepth && name.equals("body")) {
                        bodyDepth = -1;
                    }
                    elementDepth--;
                }
                default -> {
                    // Comments, processing instructions and whitespace are ignored.
                }
            }
        }
        if (!sawRoot) {
            throw new OpmlParseException("no <opml> element was found.");
        }
        if (!sawBody) {
            throw new OpmlParseException("no <body> element was found.");
        }
        return new OpmlDocument(documentTitle, outlines);
    }

    /** An outline is a feed when it has an {@code xmlUrl} attribute; other outlines are folders. */
    private static Optional<OpmlOutline> outlineFrom(XMLStreamReader reader) {
        String text = null;
        String title = null;
        String xmlUrl = null;
        String htmlUrl = null;
        String type = null;
        String description = null;
        boolean isFeed = false;
        for (int i = 0; i < reader.getAttributeCount(); i++) {
            String value = trimToNull(reader.getAttributeValue(i));
            switch (reader.getAttributeLocalName(i).toLowerCase(Locale.ROOT)) {
                case "text" -> text = value;
                case "title" -> title = value;
                case "xmlurl" -> {
                    isFeed = true;
                    xmlUrl = value;
                }
                case "htmlurl" -> htmlUrl = value;
                case "type" -> type = value;
                case "description" -> description = value;
                default -> {
                    // Other attributes (version, language, category...) aren't used.
                }
            }
        }
        return isFeed
                ? Optional.of(new OpmlOutline(text, title, xmlUrl, htmlUrl, type, description))
                : Optional.empty();
    }

    /** "Line 3, column 7: unexpected end of file." rather than the parser's internal wording. */
    private static String describe(XMLStreamException e) {
        String message = e.getMessage() == null ? "the XML is malformed" : e.getMessage();
        int detail = message.indexOf("Message: ");
        if (detail >= 0) {
            message = message.substring(detail + "Message: ".length());
        }
        message = message.strip();
        if (!message.endsWith(".")) {
            message += ".";
        }
        Location location = e.getLocation();
        return location == null || location.getLineNumber() < 0
                ? message
                : "Line " + location.getLineNumber() + ", column " + location.getColumnNumber() + ": " + message;
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.strip();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static void close(XMLStreamReader reader) {
        if (reader != null) {
            try {
                reader.close();
            } catch (XMLStreamException ignored) {
                // Nothing to release for an in-memory reader.
            }
        }
    }
}
