package com.jlearning.infrastructure.feed;

import org.jdom2.Element;
import org.jdom2.Namespace;

import java.util.List;
import java.util.Optional;

/** Reads extension elements (iTunes, YouTube, Media RSS) that Rome keeps as foreign markup. */
final class ForeignMarkup {

    static final Namespace ITUNES = Namespace.getNamespace("itunes", "http://www.itunes.com/dtds/podcast-1.0.dtd");
    static final Namespace YOUTUBE = Namespace.getNamespace("yt", "http://www.youtube.com/xml/schemas/2015");
    static final Namespace MEDIA = Namespace.getNamespace("media", "http://search.yahoo.com/mrss/");

    private ForeignMarkup() {
    }

    static Optional<Element> find(List<Element> markup, Namespace ns, String name) {
        if (markup == null) {
            return Optional.empty();
        }
        return markup.stream()
                .filter(e -> e.getName().equals(name) && ns.getURI().equals(e.getNamespaceURI()))
                .findFirst();
    }

    static Optional<String> text(List<Element> markup, Namespace ns, String name) {
        return find(markup, ns, name).map(Element::getTextTrim).filter(t -> !t.isEmpty());
    }

    static Optional<String> attribute(List<Element> markup, Namespace ns, String name, String attribute) {
        return find(markup, ns, name).map(e -> e.getAttributeValue(attribute)).filter(v -> v != null && !v.isBlank());
    }

    /** A child of {@code parent}, which may itself be missing. */
    static Optional<Element> child(Optional<Element> parent, Namespace ns, String name) {
        return parent.map(p -> p.getChild(name, ns));
    }
}
