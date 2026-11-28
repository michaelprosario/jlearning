package com.jlearning.core.ingestion.usecase;

import com.jlearning.core.catalog.domain.ContentItem;
import com.jlearning.core.catalog.domain.ContentSource;
import com.jlearning.core.catalog.domain.FeedEntry;
import com.jlearning.core.catalog.domain.HttpCacheHints;
import com.jlearning.core.catalog.domain.LastResult;
import com.jlearning.core.catalog.domain.UpsertOutcome;
import com.jlearning.core.catalog.port.ContentItemRepository;
import com.jlearning.core.catalog.port.ContentSourceRepository;
import com.jlearning.core.ingestion.domain.SourceRunResult;
import com.jlearning.core.ingestion.domain.SourceRunStatus;
import com.jlearning.core.ingestion.port.ContentFeedProvider;
import com.jlearning.core.ingestion.port.FeedFetchResult;
import com.jlearning.core.shared.StaleEntityException;
import com.jlearning.core.shared.UniqueConstraintViolationException;
import com.jlearning.core.shared.port.Clock;
import com.jlearning.core.shared.port.IdGenerator;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiConsumer;

/**
 * Ingests one source: reads its feed with the matching provider, upserts the entries by
 * {@code (sourceId, externalId)} (ING-04), and records the outcome on the source's ingestion health.
 * Never throws for an expected failure; it returns a {@code FAILED} result instead.
 */
public class SourceIngester {

    private final List<ContentFeedProvider> providers;
    private final ContentSourceRepository sources;
    private final ContentItemRepository items;
    private final IdGenerator ids;
    private final Clock clock;

    public SourceIngester(List<ContentFeedProvider> providers, ContentSourceRepository sources,
                          ContentItemRepository items, IdGenerator ids, Clock clock) {
        this.providers = List.copyOf(providers);
        this.sources = sources;
        this.items = items;
        this.ids = ids;
        this.clock = clock;
    }

    public SourceRunResult ingest(ContentSource source) {
        Instant started = clock.now();
        FeedFetchResult fetched = fetch(source);

        if (fetched instanceof FeedFetchResult.Failed failed) {
            recordHealth(source, null, (s, hints) -> s.recordIngestionFailure(failed.error(), clock.now()));
            return SourceRunResult.failed(source.getId(), source.getName(), failed.error(), elapsed(started));
        }
        if (fetched instanceof FeedFetchResult.NotModified notModified) {
            recordHealth(source, notModified.cacheHints(),
                    (s, hints) -> s.recordIngestionSuccess(LastResult.NOT_MODIFIED, hints, clock.now()));
            return SourceRunResult.notModified(source.getId(), source.getName(), elapsed(started));
        }

        FeedFetchResult.Fetched feed = (FeedFetchResult.Fetched) fetched;
        Counts counts = upsert(source, feed);
        long itemCount = items.countBySourceId(source.getId());
        recordHealth(source, feed.cacheHints(), (s, hints) -> {
            s.recordIngestionSuccess(LastResult.SUCCEEDED, hints, clock.now());
            s.recordItemCount(itemCount);
        });
        return new SourceRunResult(source.getId(), source.getName(), SourceRunStatus.SUCCEEDED, counts.added,
                counts.updated, counts.skipped, counts.failed, counts.errors, elapsed(started));
    }

    private FeedFetchResult fetch(ContentSource source) {
        Optional<ContentFeedProvider> provider = providers.stream()
                .filter(p -> p.supports(source.getType()))
                .findFirst();
        if (provider.isEmpty()) {
            return new FeedFetchResult.Failed("No feed reader is configured for " + source.getType() + " sources.");
        }
        try {
            FeedFetchResult result = provider.get().fetch(source);
            return result == null ? new FeedFetchResult.Failed("The feed reader returned nothing.") : result;
        } catch (RuntimeException e) {
            return new FeedFetchResult.Failed("Unexpected error reading the feed: " + describe(e));
        }
    }

    private Counts upsert(ContentSource source, FeedFetchResult.Fetched feed) {
        Counts counts = new Counts();
        counts.failed = feed.rejectedEntries().size();
        counts.errors.addAll(feed.rejectedEntries());

        // A feed can repeat an entry; only the first copy counts.
        Map<String, FeedEntry> unique = new LinkedHashMap<>();
        for (FeedEntry entry : feed.entries()) {
            if (unique.putIfAbsent(entry.externalId(), entry) != null) {
                counts.skipped++;
            }
        }
        if (unique.isEmpty()) {
            return counts;
        }

        Map<String, ContentItem> existing = items.findBySourceIdAndExternalIds(source.getId(), unique.keySet());
        for (FeedEntry entry : unique.values()) {
            try {
                ContentItem item = existing.get(entry.externalId());
                if (item == null) {
                    items.save(ContentItem.fromFeedEntry(ids.newId(), source.getId(), entry, clock.now()));
                    counts.added++;
                } else if (item.applyFeedEntry(entry, clock.now()) == UpsertOutcome.UPDATED) {
                    items.save(item);
                    counts.updated++;
                } else {
                    counts.skipped++;
                }
            } catch (UniqueConstraintViolationException | StaleEntityException e) {
                counts.failed++;
                counts.errors.add("\"" + entry.title() + "\" was changed by another process; it will be retried next run.");
            } catch (RuntimeException e) {
                counts.failed++;
                counts.errors.add("\"" + entry.title() + "\" could not be saved: " + describe(e));
            }
        }
        return counts;
    }

    /**
     * Saves the source's ingestion health. An admin may have edited the source during the run; on a
     * version conflict the source is reloaded and the change applied once more. Cache hints are
     * dropped if the admin pointed the source at a different feed, because they belong to the old one.
     */
    private void recordHealth(ContentSource source, HttpCacheHints hints,
                              BiConsumer<ContentSource, HttpCacheHints> change) {
        change.accept(source, hints);
        try {
            sources.save(source);
            return;
        } catch (StaleEntityException e) {
            // fall through to one retry on fresh state
        }
        Optional<ContentSource> fresh = sources.findById(source.getId());
        if (fresh.isEmpty()) {
            return;
        }
        ContentSource reloaded = fresh.get();
        boolean sameFeed = reloaded.getType() == source.getType()
                && reloaded.getFeedLocator().equals(source.getFeedLocator());
        change.accept(reloaded, sameFeed ? hints : null);
        try {
            sources.save(reloaded);
        } catch (StaleEntityException ignored) {
            // Changed again; the next run records health. Item data is already saved.
        }
    }

    private long elapsed(Instant started) {
        return Duration.between(started, clock.now()).toMillis();
    }

    static String describe(RuntimeException e) {
        return e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
    }

    private static final class Counts {
        int added;
        int updated;
        int skipped;
        int failed;
        final List<String> errors = new ArrayList<>();
    }
}
