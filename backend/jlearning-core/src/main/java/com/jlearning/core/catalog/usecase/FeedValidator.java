package com.jlearning.core.catalog.usecase;

import com.jlearning.core.catalog.domain.FeedFormat;
import com.jlearning.core.catalog.domain.FeedLocatorParser;
import com.jlearning.core.catalog.domain.FeedLocatorParser.Invalid;
import com.jlearning.core.catalog.domain.FeedLocatorParser.NeedsChannelLookup;
import com.jlearning.core.catalog.domain.FeedLocatorParser.Parse;
import com.jlearning.core.catalog.domain.FeedLocatorParser.Parsed;
import com.jlearning.core.catalog.domain.SourceType;
import com.jlearning.core.catalog.port.FeedInspector;
import com.jlearning.core.catalog.port.FeedInspector.FeedEntryPreview;
import com.jlearning.core.catalog.port.FeedInspector.FeedInspection;
import com.jlearning.core.catalog.port.YouTubeChannelResolver;
import com.jlearning.core.shared.Result;
import com.jlearning.core.shared.Strings;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * ADM-01 "validate feed": resolves the locator for its source type, fetches the feed once, and
 * checks it parses as the declared type. With automatic detection, the type comes from the
 * locator (YouTube) or from what the feed URL returned (RSS or Atom).
 */
public class FeedValidator {

    public static final int PREVIEW_SIZE = 5;
    static final String FIELD_LOCATOR = "feedLocator";
    static final String FIELD_TYPE = "sourceType";

    private final FeedLocatorParser parser = new FeedLocatorParser();
    private final FeedInspector inspector;
    private final YouTubeChannelResolver channelResolver;

    public FeedValidator(FeedInspector inspector, YouTubeChannelResolver channelResolver) {
        this.inspector = inspector;
        this.channelResolver = channelResolver;
    }

    /**
     * @param rawType   the declared type name; may be null when {@code autoDetect} is true
     * @param autoDetect when true, the declared type is ignored and detected instead
     */
    public Result<ValidatedFeed> validate(String rawType, String rawLocator, boolean autoDetect) {
        String locator = Strings.trimToNull(rawLocator);
        if (locator == null) {
            return Result.invalid(FIELD_LOCATOR, "Feed locator is required.");
        }

        Optional<SourceType> declared = SourceType.parse(rawType);
        if (!autoDetect && declared.isEmpty()) {
            return Result.invalid(FIELD_TYPE, Strings.isBlank(rawType)
                    ? "Source type is required, or choose automatic detection."
                    : "Source type must be one of YOUTUBE_CHANNEL, YOUTUBE_PLAYLIST, RSS or ATOM.");
        }

        // 1. Work out which type to parse the locator as. Null means "a feed URL; detect RSS or Atom".
        SourceType parseAs;
        if (autoDetect) {
            parseAs = parser.detectYouTubeType(locator).orElse(null);
            if (parseAs == null && parser.parseFeedUrl(locator).isEmpty()) {
                return Result.invalid(FIELD_LOCATOR,
                        "Enter a feed URL, or a YouTube channel or playlist ID or URL.");
            }
        } else {
            parseAs = declared.get();
        }

        // 2. Resolve the locator to the URL to fetch.
        Result<Parsed> parsed = parseAs == null ? asFeedUrl(locator) : resolve(parseAs, locator);
        if (parsed.isFailure()) {
            return parsed.castFailure();
        }
        Parsed target = parsed.getValue();

        // 3. Fetch once and check the content matches.
        FeedInspection inspection = inspector.inspect(target.feedUrl());
        if (!inspection.reachable()) {
            return Result.invalid(FIELD_LOCATOR, "Couldn't fetch the feed: " + inspection.fetchError());
        }
        Result<SourceType> finalType = checkFormat(parseAs, inspection);
        if (finalType.isFailure()) {
            return finalType.castFailure();
        }

        SourceType type = finalType.getValue();
        boolean detected = autoDetect && declared.map(d -> d != type).orElse(true);
        return Result.ok(new ValidatedFeed(type, detected, target.toFeedLocator(),
                Strings.trimToNull(inspection.title()), Strings.trimToNull(inspection.description()),
                newest(inspection.entries())));
    }

    /** A plain feed URL whose type (RSS or Atom) is decided by what it returns. */
    private Result<Parsed> asFeedUrl(String locator) {
        return parser.parseFeedUrl(locator)
                .map(url -> Result.ok(new Parsed(SourceType.RSS, url, url)))
                .orElseGet(() -> Result.invalid(FIELD_LOCATOR, "Enter an absolute http(s) URL to the feed."));
    }

    private Result<Parsed> resolve(SourceType type, String locator) {
        Parse parse = parser.parse(type, locator);
        if (parse instanceof Parsed p) {
            return Result.ok(p);
        }
        if (parse instanceof Invalid invalid) {
            return Result.invalid(FIELD_LOCATOR, invalid.message());
        }
        NeedsChannelLookup lookup = (NeedsChannelLookup) parse;
        return channelResolver.resolveChannelId(lookup.url())
                .filter(FeedLocatorParser::isChannelId)
                .map(id -> Result.ok(FeedLocatorParser.youTubeChannel(id)))
                .orElseGet(() -> Result.invalid(FIELD_LOCATOR, "Couldn't find a YouTube channel at this URL."));
    }

    /** {@code expected} null means either RSS or Atom is acceptable. */
    private static Result<SourceType> checkFormat(SourceType expected, FeedInspection inspection) {
        FeedFormat format = inspection.format();
        if (format == FeedFormat.HTML) {
            return Result.invalid(FIELD_LOCATOR, "URL returned HTML, not an RSS or Atom feed.");
        }
        if (format == null || format == FeedFormat.UNKNOWN) {
            String detail = Strings.isBlank(inspection.parseError()) ? "" : " (" + inspection.parseError() + ")";
            return Result.invalid(FIELD_LOCATOR, "URL did not return a valid RSS or Atom feed" + detail + ".");
        }
        if (expected == null) {
            return Result.ok(format == FeedFormat.RSS ? SourceType.RSS : SourceType.ATOM);
        }
        return switch (expected) {
            case YOUTUBE_CHANNEL, YOUTUBE_PLAYLIST -> format == FeedFormat.ATOM
                    ? Result.ok(expected)
                    : Result.invalid(FIELD_LOCATOR, "YouTube returned an unexpected feed format.");
            case RSS -> format == FeedFormat.RSS
                    ? Result.ok(SourceType.RSS)
                    : Result.invalid(FIELD_TYPE, "RSS feed declared but Atom found.");
            case ATOM -> format == FeedFormat.ATOM
                    ? Result.ok(SourceType.ATOM)
                    : Result.invalid(FIELD_TYPE, "Atom feed declared but RSS found.");
        };
    }

    private static List<FeedEntryPreview> newest(List<FeedEntryPreview> entries) {
        return entries.stream()
                .sorted(Comparator.comparing(FeedEntryPreview::publishedAt,
                        Comparator.nullsLast(Comparator.<Instant>reverseOrder())))
                .limit(PREVIEW_SIZE)
                .toList();
    }
}
