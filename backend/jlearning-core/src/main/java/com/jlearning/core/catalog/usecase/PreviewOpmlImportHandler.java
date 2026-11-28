package com.jlearning.core.catalog.usecase;

import com.jlearning.core.catalog.domain.ContentSource;
import com.jlearning.core.catalog.domain.FeedLocatorParser;
import com.jlearning.core.catalog.domain.FeedLocatorParser.Invalid;
import com.jlearning.core.catalog.domain.FeedLocatorParser.Parse;
import com.jlearning.core.catalog.domain.FeedLocatorParser.Parsed;
import com.jlearning.core.catalog.domain.SourceType;
import com.jlearning.core.catalog.port.ContentSourceRepository;
import com.jlearning.core.catalog.port.OpmlParser;
import com.jlearning.core.catalog.port.OpmlParser.OpmlDocument;
import com.jlearning.core.catalog.port.OpmlParser.OpmlOutline;
import com.jlearning.core.catalog.port.OpmlParser.OpmlParseException;
import com.jlearning.core.shared.Result;
import com.jlearning.core.shared.Strings;

import java.net.URI;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * ADM-04 step 2: parses pasted OPML and classifies each feed against the registered sources. It
 * never fetches a feed or saves anything; the wizard imports the chosen rows one by one through
 * {@link AddContentSourceHandler}, which does the full validation.
 */
public class PreviewOpmlImportHandler {

    public static final int MAX_OPML_CHARS = 1_000_000;
    public static final int MAX_ROWS = 100;
    static final String FIELD_OPML = "opml";

    private final OpmlParser parser;
    private final ContentSourceRepository sources;
    private final FeedLocatorParser locators = new FeedLocatorParser();

    public PreviewOpmlImportHandler(OpmlParser parser, ContentSourceRepository sources) {
        this.parser = parser;
        this.sources = sources;
    }

    public Result<OpmlImportPreview> handle(PreviewOpmlImportCommand command) {
        String opml = command == null ? null : command.opml();
        if (Strings.isBlank(opml)) {
            return Result.invalid(FIELD_OPML, "Paste the contents of an OPML file.");
        }
        if (opml.length() > MAX_OPML_CHARS) {
            return Result.invalid(FIELD_OPML, "The OPML is too large. Paste at most 1 MB at a time.");
        }

        OpmlDocument document;
        try {
            document = parser.parse(opml);
        } catch (OpmlParseException e) {
            return Result.invalid(FIELD_OPML, "This isn't valid OPML: " + e.getMessage());
        }

        List<OpmlOutline> outlines = document.outlines();
        if (outlines.isEmpty()) {
            return Result.invalid(FIELD_OPML, "This OPML file doesn't contain any feeds.");
        }
        if (outlines.size() > MAX_ROWS) {
            return Result.invalid(FIELD_OPML, "This file has " + outlines.size()
                    + " feeds; import at most " + MAX_ROWS + " at a time.");
        }

        List<OpmlImportRow> rows = classify(outlines);
        OpmlImportPreview preview = new OpmlImportPreview(Strings.trimToNull(document.title()), rows,
                OpmlImportPreview.Counts.of(rows));
        return Result.ok(preview, summary(preview.counts()));
    }

    private List<OpmlImportRow> classify(List<OpmlOutline> outlines) {
        List<OpmlImportRow> rows = new ArrayList<>(outlines.size());
        Map<String, String> firstNameByLocator = new HashMap<>();
        Set<String> includedNames = new HashSet<>();

        for (int i = 0; i < outlines.size(); i++) {
            OpmlOutline outline = outlines.get(i);
            String feedUrl = Strings.trimToNull(outline.xmlUrl());
            String name = nameFor(outline, feedUrl);
            String description = truncate(Strings.trimToNull(outline.description()), ContentSource.MAX_DESCRIPTION_LENGTH);

            Locator locator = locate(feedUrl);
            OpmlRowStatus status;
            String message = null;
            if (locator.problem() != null) {
                status = OpmlRowStatus.INVALID;
                message = locator.problem();
            } else if (locator.key() != null && firstNameByLocator.containsKey(locator.key())) {
                status = OpmlRowStatus.DUPLICATE_IN_FILE;
                message = "The same feed appears earlier in this file as \"" + firstNameByLocator.get(locator.key()) + "\".";
            } else if (locator.key() != null && sources.existsByFeedLocator(locator.key(), null)) {
                status = OpmlRowStatus.ALREADY_REGISTERED;
                message = "This feed is already registered as a content source.";
            } else if (sources.existsByNameKey(ContentSource.nameKey(name), null)) {
                status = OpmlRowStatus.NAME_TAKEN;
                message = SourceDetailsRules.DUPLICATE_NAME;
            } else if (includedNames.contains(ContentSource.nameKey(name))) {
                status = OpmlRowStatus.NAME_TAKEN;
                message = "An earlier feed in this file has the same name.";
            } else {
                status = OpmlRowStatus.READY;
            }

            if (locator.key() != null) {
                firstNameByLocator.putIfAbsent(locator.key(), name);
            }
            if (status.includedByDefault()) {
                includedNames.add(ContentSource.nameKey(name));
            }
            rows.add(new OpmlImportRow(i, name, description, feedUrl, locator.type(), status, message));
        }
        return rows;
    }

    /**
     * The normalized locator that {@link ContentSourceRepository#existsByFeedLocator} compares, as
     * {@link FeedValidator} would store it. {@code key} is null when only a fetch can tell (a YouTube
     * URL that needs a channel lookup).
     */
    private Locator locate(String feedUrl) {
        if (feedUrl == null) {
            return Locator.invalid("This entry has no feed URL.");
        }
        Optional<SourceType> youTube = locators.detectYouTubeType(feedUrl);
        if (youTube.isPresent()) {
            Parse parse = locators.parse(youTube.get(), feedUrl);
            if (parse instanceof Parsed parsed) {
                return new Locator(parsed.value(), youTube.get(), null);
            }
            if (parse instanceof Invalid invalid) {
                return Locator.invalid(invalid.message());
            }
            return new Locator(null, youTube.get(), null);
        }
        return locators.parseFeedUrl(feedUrl)
                .map(url -> new Locator(url, null, null))
                .orElseGet(() -> Locator.invalid("The feed URL must be an absolute http(s) URL."));
    }

    /** {@code title}, else {@code text}, else the feed's host name. */
    private static String nameFor(OpmlOutline outline, String feedUrl) {
        String name = Strings.trimToNull(outline.title());
        if (name == null) {
            name = Strings.trimToNull(outline.text());
        }
        if (name == null) {
            name = hostOf(feedUrl);
        }
        return name == null ? "Untitled feed" : truncate(name, ContentSource.MAX_NAME_LENGTH);
    }

    private static String hostOf(String url) {
        if (url == null) {
            return null;
        }
        try {
            String host = new URI(url).getHost();
            return host == null ? null : host.toLowerCase(Locale.ROOT);
        } catch (Exception e) {
            return null;
        }
    }

    private static String truncate(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max).trim();
    }

    private static String summary(OpmlImportPreview.Counts counts) {
        StringBuilder message = new StringBuilder("Found ").append(plural(counts.total(), "feed"))
                .append(": ").append(counts.ready()).append(" ready to import");
        if (counts.nameTaken() > 0) {
            message.append(", ").append(counts.nameTaken()).append(counts.nameTaken() == 1 ? " needs" : " need")
                    .append(" a new name");
        }
        return message.append('.').toString();
    }

    private static String plural(int count, String noun) {
        return count + " " + noun + (count == 1 ? "" : "s");
    }

    private record Locator(String key, SourceType type, String problem) {

        static Locator invalid(String problem) {
            return new Locator(null, null, problem);
        }
    }
}
