# jLearning: Content ingestion logging (technical spec)

**Story:** ADM-05 · **Area:** Admin → Ingestion · **Status:** Implemented

## 1. Summary

Today an ingestion run (ING-01, ADM-03) records **counts** per source: added, updated, skipped and failed. It also keeps at most 10 error strings per source. An admin can see that "3 items failed" but not *which* items, and cannot see which items were added at all.

This spec adds an **ingestion log**: one persisted row for each content item that ingestion adds, updates or fails to ingest, and one row for each source whose feed could not be read. A failure row records the stage at which it failed and a readable reason. The log is shown in a filterable, paged table:

- on a new **Ingestion log** screen (`/admin/ingestion/log`), across all runs;
- on the existing **run detail** screen, filtered to that run;
- from a source, filtered to that source.

Every kind of ingestion runs through `IngestionRunner.execute`: the scheduled daily run, **Run now** for all sources, **Run now** for one source, the first ingestion of a newly added source, and the run that follows an OPML import. Logging hooks in there once, so it works the same for single-source and bulk ingestion, with no extra code per trigger.

---

## 2. Requirements → design

| # | Requirement | How it is met |
| :--- | :--- | :--- |
| R1 | Log the successful ingestion of a content item | `SourceIngester` emits an `ADDED` or `UPDATED` log entry for each item it saves (§5.2). |
| R2 | Log a content item that fails, with the reason | An `ITEM_FAILED` entry with a `failureStage` and `reason` for every entry that can't be read (`PARSE`) or saved (`SAVE`, `SAVE_CONFLICT`). A feed that can't be read at all gives one `SOURCE_FAILED` entry (§5.2). |
| R3 | The log can be viewed in a table | `SearchIngestionLogQuery` + `POST /api/v1/admin/ingestion/log` + an Angular table with filters and paging (§7, §8). |
| R4 | Works for single-source and bulk ingestion | Entries are written by `IngestionRunner`, which every trigger uses. Each entry carries `runId`, `trigger` and `runScope` (`SINGLE_SOURCE` / `ALL_SOURCES`), so the table can filter on any of them (§5.3). |

---

## 3. User story

### ADM-05: View the ingestion log · P1
**As an** admin
**I want to** see which content items each ingestion run added, updated or failed to ingest, and why
**So that** I can confirm new episodes arrived and fix the feeds or items that keep failing.

**Acceptance criteria**
- Each content item that ingestion **adds** or **updates** is logged with its source, title, external ID, run and time.
- Each content item that ingestion **fails** to read or save is logged with its source, title (when known), external ID (when known), the stage it failed at, and a plain-language reason.
- A source whose feed can't be fetched or parsed is logged once per run as **Source failed**, with the reason.
- Unchanged items (**skipped**) and feeds that answered "not modified" are **not** logged. They still appear in the run's counts.
- **Ingestion log** screen (`/admin/ingestion/log`, reached from a **Log** tab next to **Runs**). It is a table, newest first, with the columns Time, Source, Item, Outcome, Reason and Run. It can be filtered by outcome, source, trigger, run scope (single source / all sources) and date range, and is paged with 20 rows per page by default.
- The **run detail** screen gains an **Items** section showing the log for that run, with a **Failures only** toggle. While the run is `RUNNING`, it refreshes on the same poll as the rest of the page.
- The content source list and edit screens link to the log filtered to that source.
- Entries are kept for 90 days by default (configurable). After that, a run's detail page says no item log is available for it.
- Logging never changes the outcome of ingestion. If writing log entries fails, ingestion carries on and the failure is reported in the application log.
- Only admins can view the log (NFR-04). The screen meets WCAG 2.1 AA (NFR-06).

**Implied operations:** `SearchIngestionLogQuery { runId?, sourceId?, outcomes?, trigger?, runScope?, from?, to?, page, pageSize }`

---

## 4. Key decisions

| # | Decision | Why | Alternatives considered |
| :--- | :--- | :--- | :--- |
| L1 | **Log entries are stored in their own collection, `ingestion_log_entries`, and not inside the `IngestionRun` document.** | A first ingestion of a large back catalogue can add thousands of items. Embedding them would bloat the run document, which is rewritten after every source, and could approach MongoDB's 16 MB document limit. A separate collection can be paged, indexed, and expired on its own schedule. | Uncapping `SourceRunResult.errors`: it covers failures only, not successes, and has the same growth problem. |
| L2 | **Log only state changes and failures (`ADDED`, `UPDATED`, `ITEM_FAILED`, `SOURCE_FAILED`). Don't log `SKIPPED` or `NOT_MODIFIED`.** | Most items in a daily run are unchanged. Logging them would multiply the volume about 10–50× and drown the useful rows. Their counts are already on the run. | Logging everything behind a config flag: possible later (§12) if someone needs it. |
| L3 | **`SourceIngester` builds the entries and `IngestionRunner` writes them.** `ingest` returns the entries alongside the `SourceRunResult`, and the runner saves them in one batch after each source, before it saves run progress. | The ingester stays free of I/O for logging and easy to unit test. One `insertMany` per source keeps the write cost small. Entries show up as each source finishes, which matches how run detail already updates. | Writing each entry as it happens: one write per item, more round trips. Writing everything at the end of the run: nothing would be visible during a long run, and everything is lost if the process stops. |
| L4 | **Logging is best effort.** A failed log write is caught, reported through `IngestionObserver`, and ingestion continues. | The log is diagnostic. It must never fail or roll back ingestion that already succeeded (the same rule as the observer in ING-01). | Failing the source: the content would be fine, but the run would wrongly show a failure. |
| L5 | **Rejected feed entries become structured.** `FeedFetchResult.Fetched.rejectedEntries` changes from `List<String>` to `List<RejectedEntry(externalId?, title?, reason)>`. | A failure row needs an item title and ID wherever the feed provided them. Today that data is folded into a sentence and lost. | Parsing the title back out of the message string: fragile. |
| L6 | **Context from the run and source is copied onto each entry** (`sourceName`, `trigger`, `runScope`). | The table can then filter and render without joins. The source name stays as it was at the time, even if the source is later renamed or deleted, which is right for a log. | Joining to `content_sources` and `ingestion_runs` on read: MongoDB lookups across paged queries are slower and more complex. |
| L7 | **Retention uses a MongoDB TTL index on `occurredAt`.** The default is 90 days, set by `jlearning.ingestion.log.retention`. | No cleanup job to write or schedule. Storage stays bounded (see §6.3). | A scheduled purge job: more code for the same result. |
| L8 | **Run history (`ingestion_runs`) is unchanged and keeps its own counts and capped errors.** | ADM-03 screens and metrics keep working. The log adds detail; it doesn't replace anything. | Deriving run totals from the log: it breaks once entries expire and costs an aggregation for every list. |

---

## 5. Core design

Following `claude.md`: the domain types, port and use case live in **Core** (`com.jlearning.core.ingestion`). Persistence lives in **Infrastructure**. The API controller lives in **Web**.

### 5.1 Domain types (`ingestion/domain`)

```java
/** One row of the ingestion log (ADM-05). Immutable; written once, never updated. */
public record IngestionLogEntry(
        UUID id,
        UUID runId,
        IngestionTrigger trigger,       // SCHEDULED | MANUAL | SOURCE_ADDED
        RunScope runScope,              // SINGLE_SOURCE | ALL_SOURCES
        UUID sourceId,
        String sourceName,
        UUID contentItemId,             // null for SOURCE_FAILED, and for ITEM_FAILED on a new item
        String externalId,              // null for SOURCE_FAILED, or when the feed entry had none
        String itemTitle,               // null for SOURCE_FAILED; may be null for unreadable entries
        IngestionLogOutcome outcome,
        FailureStage failureStage,      // null unless outcome is ITEM_FAILED or SOURCE_FAILED
        String reason,                  // null unless failed; one line, at most 500 characters
        Instant occurredAt) {

    // Compact constructor enforces:
    //  - id, runId, trigger, runScope, sourceId, outcome, occurredAt are required
    //  - ADDED/UPDATED        ⇒ contentItemId and externalId required; failureStage and reason null
    //  - ITEM_FAILED          ⇒ failureStage ∈ {PARSE, SAVE, SAVE_CONFLICT}, reason required
    //  - SOURCE_FAILED        ⇒ failureStage ∈ {FETCH, UNEXPECTED}, reason required, item fields null
    //  - reason and itemTitle are collapsed to one line and truncated
    //    (same rule as SourceRunResult.shorten)

    public static IngestionLogEntry added(UUID id, RunContext run, ContentSource source, ContentItem item, Instant at) { … }
    public static IngestionLogEntry updated(UUID id, RunContext run, ContentSource source, ContentItem item, Instant at) { … }
    public static IngestionLogEntry itemFailed(UUID id, RunContext run, ContentSource source, UUID itemId,
                                               String externalId, String title, FailureStage stage, String reason, Instant at) { … }
    public static IngestionLogEntry sourceFailed(UUID id, RunContext run, ContentSource source,
                                                 FailureStage stage, String reason, Instant at) { … }
}

public enum IngestionLogOutcome { ADDED, UPDATED, ITEM_FAILED, SOURCE_FAILED }

public enum FailureStage {
    /** The feed could not be fetched or parsed at all (network, HTTP status, malformed XML, SSRF block, timeout). */
    FETCH,
    /** One entry in the feed could not be read (e.g. no usable ID, bad enclosure). */
    PARSE,
    /** The item could not be saved. */
    SAVE,
    /** The item was changed by another process while it was being saved; it is retried next run. */
    SAVE_CONFLICT,
    /** An unexpected exception escaped the ingester for this source. */
    UNEXPECTED
}

public enum RunScope { SINGLE_SOURCE, ALL_SOURCES }

/** What every entry in one run shares. Built once by IngestionRunner from the IngestionRun. */
public record RunContext(UUID runId, IngestionTrigger trigger, RunScope runScope) {
    public static RunContext of(IngestionRun run) { … }   // runScope = scopeSourceId == null ? ALL_SOURCES : SINGLE_SOURCE
}
```

`IngestionLogEntry` extends nothing. It is a write-once record, not an aggregate, but it still has a GUID `id`, following the entity rule in `claude.md`.

### 5.2 Where each entry is produced (`SourceIngester`)

`ingest` changes signature and return type:

```java
public record SourceIngestion(SourceRunResult result, List<IngestionLogEntry> logEntries) { }

public SourceIngestion ingest(ContentSource source, RunContext run)
```

| Point in `SourceIngester` | Today | Log entry added |
| :--- | :--- | :--- |
| `fetch` returns `Failed` (includes no provider, provider threw, provider returned null) | `SourceRunResult.failed` | 1 × `SOURCE_FAILED`, stage `FETCH`, reason = `failed.error()` |
| `fetch` returns `NotModified` | `notModified` | none |
| each `feed.rejectedEntries()` item | `counts.failed++`, message added to errors | 1 × `ITEM_FAILED`, stage `PARSE`, with `externalId` and `title` when the provider had them |
| duplicate `externalId` inside the feed | `counts.skipped++` | none |
| new item saved | `counts.added++` | 1 × `ADDED` with the new item's id |
| existing item, `applyFeedEntry` = `UPDATED`, saved | `counts.updated++` | 1 × `UPDATED` |
| existing item unchanged | `counts.skipped++` | none |
| `UniqueConstraintViolationException` / `StaleEntityException` on save | `counts.failed++`, error message | 1 × `ITEM_FAILED`, stage `SAVE_CONFLICT`, `contentItemId` = existing item's id or null |
| other `RuntimeException` on save | `counts.failed++`, error message | 1 × `ITEM_FAILED`, stage `SAVE`, reason = `"Could not be saved: " + describe(e)` |

`SourceRunResult` is built exactly as it is today, so the counts and the capped `errors` don't change.

In `IngestionRunner.ingestOne`, the catch for an unexpected exception also produces one `SOURCE_FAILED` entry with stage `UNEXPECTED`.

**Rejected-entry change (L5).** `FeedFetchResult.Fetched` gets a structured rejection type:

```java
public record RejectedEntry(String externalId, String title, String reason) {
    public String message() { … }   // the sentence used in SourceRunResult.errors today
}
```

`FeedEntryMapper.mapAll` fills `title` (it already reads it) and, where it can, `externalId` from the raw guid/id/videoId before the mapping step that failed. `SourceIngester` uses `message()` for the existing `errors` list, so ADM-03 text is unchanged.

### 5.3 Writing entries (`IngestionRunner.execute`)

```text
for each sourceId in targets(run):
    source ← reload; skip if no longer ingestible
    SourceIngestion r ← ingestOne(source, RunContext.of(run))
    appendLog(run, source, r.logEntries())     ← new; best effort (L4)
    run.addSourceResult(r.result())
    runs.save(run)
```

```java
private void appendLog(IngestionRun run, ContentSource source, List<IngestionLogEntry> entries) {
    if (entries.isEmpty()) return;
    try {
        log.appendAll(entries);
    } catch (RuntimeException e) {
        safely(() -> observer.logWriteFailed(run, source.getId(), entries.size(), e));
    }
}
```

Log entries are written **before** the run's progress, so when run detail shows a source as finished, its log rows are already there.

Because the runner is shared by `IngestContentSourcesHandler` (scheduled, synchronous) and `BackgroundIngestion` (manual, source added, and OPML's post-import trigger), all triggers and both scopes are covered with no per-trigger code.

```mermaid
sequenceDiagram
    participant T as Trigger (schedule / Run now / add source / OPML)
    participant R as IngestionRunner
    participant I as SourceIngester
    participant L as IngestionLogRepository
    participant H as IngestionRunRepository
    T->>R: start(trigger, sourceId?)
    R->>H: save(RUNNING run)
    loop each source in scope
        R->>I: ingest(source, RunContext)
        I-->>R: SourceIngestion(result, logEntries)
        R->>L: appendAll(logEntries)  (best effort)
        R->>H: save(run + result)
    end
    R->>H: save(completed run)
```

### 5.4 Ports (`ingestion/port`)

```java
public interface IngestionLogRepository {
    /** Inserts entries in one batch. Never updates. */
    void appendAll(List<IngestionLogEntry> entries);

    /** Filtered page, newest first (occurredAt desc, then id). */
    PageResult<IngestionLogEntry> search(IngestionLogFilter filter, PageRequest page);

    /** True if any entry exists for the run. Lets run detail tell "none logged" apart from "expired". */
    boolean existsForRun(UUID runId);
}

public record IngestionLogFilter(UUID runId, UUID sourceId, Set<IngestionLogOutcome> outcomes,
                                 IngestionTrigger trigger, RunScope runScope, Instant from, Instant to) { }
```

`IngestionObserver` gains one default method, so existing implementations still compile:

```java
default void logWriteFailed(IngestionRun run, UUID sourceId, int entryCount, RuntimeException error) { }
```

### 5.5 Query use case (`ingestion/usecase`)

```java
public record SearchIngestionLogQuery(UUID runId, UUID sourceId, Set<IngestionLogOutcome> outcomes,
                                      IngestionTrigger trigger, RunScope runScope,
                                      Instant from, Instant to, Integer page, Integer pageSize) { }

public record IngestionLogEntryView(UUID id, UUID runId, IngestionTrigger trigger, RunScope runScope,
                                    UUID sourceId, String sourceName, UUID contentItemId, String externalId,
                                    String itemTitle, IngestionLogOutcome outcome, FailureStage failureStage,
                                    String reason, Instant occurredAt) {
    static IngestionLogEntryView from(IngestionLogEntry e) { … }
}

public class SearchIngestionLogHandler {
    public Result<PageResult<IngestionLogEntryView>> handle(SearchIngestionLogQuery query) { … }
}
```

Validation (it returns `Result.invalid`; it doesn't throw):
- `from` must not be after `to` → `"from"`: "Start date must be on or before end date."
- The range can't exceed 366 days when neither `runId` nor `sourceId` is given (it keeps scans bounded).
- `page` and `pageSize` are normalised by `PageRequest.of` (default 20, max 100).
- A null query means "everything, first page".

`GetIngestionRunDetailsHandler` / `IngestionRunView` gains `boolean itemLogAvailable` (from `existsForRun`). For a finished run with no entries, the run detail page shows "No item log is available for this run. It may have expired, or the run may predate item logging." rather than an empty table. `existsForRun` is one indexed lookup (`ix_ingestion_log_run`) and is skipped while the run is `RUNNING`.

---

## 6. Persistence (Infrastructure)

### 6.1 Collection `ingestion_log_entries`

```json
{
  "_id": "8d0f…",                 // UUID (string, like other collections)
  "runId": "1a2b…",
  "trigger": "SCHEDULED",
  "runScope": "ALL_SOURCES",
  "sourceId": "c3d4…",
  "sourceName": "Software Engineering Radio",
  "contentItemId": "e5f6…",       // optional
  "externalId": "urn:uuid:…",      // optional
  "itemTitle": "Episode 612: …",   // optional
  "outcome": "ADDED",
  "failureStage": null,
  "reason": null,
  "occurredAt": ISODate("2026-12-03T02:00:14Z")
}
```

New types: `IngestionLogEntryDocument`, `IngestionLogEntryDocumentMapper` and `MongoIngestionLogRepository`, in `infrastructure/persistence/ingestionlog/`, following the pattern of `ingestionrun/`. `appendAll` uses `MongoTemplate.insert(Collection, IngestionLogEntryDocument.class)` (unordered bulk insert).

### 6.2 Indexes (added to `MongoIndexInitializer`)

| Name | Keys | Serves |
| :--- | :--- | :--- |
| `ix_ingestion_log_run` | `runId ↑, occurredAt ↓` | Run detail's Items section, `existsForRun` |
| `ix_ingestion_log_source` | `sourceId ↑, occurredAt ↓` | Log filtered by source |
| `ix_ingestion_log_outcome` | `outcome ↑, occurredAt ↓` | "Failures only" across all runs |
| `ttl_ingestion_log_occurred` | `occurredAt ↓`, `expireAfterSeconds = retention` | Newest-first list without filters, and expiry (L7) |

If the retention setting changes, the TTL index's `expireAfterSeconds` must be updated with `collMod`. `MongoIndexInitializer` compares the existing value at startup and runs `collMod` when it differs; `ensureIndex` alone would fail on the options conflict.

### 6.3 Volume estimate

For about 200 sources with a typical 1–5 new or changed items per source per day, that's roughly 1,000 entries a day at ~400 bytes each, or ≈ 0.4 MB/day and ≈ 36 MB at 90 days, plus indexes. A one-off back-catalogue import of a large feed adds its item count once. No cap per source is needed. Feed size is already capped at 10 MB (ING-03).

---

## 7. API (Web)

Added to `AdminIngestionController` (`/api/v1/admin/ingestion`, `ADMIN` role, already enforced by the security configuration):

```http
POST /api/v1/admin/ingestion/log
Content-Type: application/json

{
  "runId": null,
  "sourceId": "c3d4…",
  "outcomes": ["ITEM_FAILED", "SOURCE_FAILED"],
  "trigger": null,
  "runScope": null,
  "from": "2026-11-01T00:00:00Z",
  "to": null,
  "page": 0,
  "pageSize": 20
}
```

The response is `ApiResult<PageResult<IngestionLogEntryView>>`, with the same envelope and error mapping as `/runs` (`ResultResponses.toResponse`). The OpenAPI summary is `SearchIngestionLogQuery`.

The `/run-details` response gains `itemLogAvailable` (§5.5).

---

## 8. Admin UI (Angular)

Files go in `jlearningPortal/src/app/features/admin/ingestion/`.

| File | Change |
| :--- | :--- |
| `ingestion.models.ts` | `IngestionLogEntry`, `IngestionLogOutcome`, `FailureStage`, `RunScope`, `IngestionLogQuery` types |
| `ingestion.api.ts` | `searchLog(query)` → `POST /admin/ingestion/log` |
| `ingestion-log-table.ts` (new) | A presentational table component: takes `entries` and `showRunColumn`/`showSourceColumn` inputs. Reused by the log page and run detail. |
| `ingestion-log-page.ts/.html` (new) | Route `admin/ingestion/log`. Filter bar and table with a pager. Filters are kept in the URL query string, so links like "log for this source" and the browser's back button work. |
| `log-outcome-badge.ts` (new) | Badge like `run-status-badge`: Added (success), Updated (info), Item failed and Source failed (danger) |
| `ingestion-run-page.html/.ts` | New **Items** section: `ingestion-log-table` filtered by `runId`, a **Failures only** toggle, paged. It refreshes with the page's existing poll while `RUNNING`. Shows the expired message when `itemLogAvailable` is false. |
| `ingestion-runs-page.html` | **Runs / Log** tab links under the page header |
| `app.routes.ts` | Add `ingestion/log` before `ingestion/runs/:id` |
| content-sources list and edit | A **View ingestion log** link → `/admin/ingestion/log?sourceId=…` |

**Table columns**

| Column | Content |
| :--- | :--- |
| Time | `occurredAt`, as `medium` date |
| Source | `sourceName` |
| Item | `itemTitle` (or "Unknown entry"), with `externalId` underneath in muted text. It links to `/podcasts/:contentItemId` when an item ID is present. |
| Outcome | Badge |
| Reason | `reason`, prefixed by a readable stage ("Feed could not be read", "Entry could not be read", "Could not be saved", "Changed by another process", "Unexpected error"). Empty for successes. |
| Run | "Scheduled", "Manual (all)", "Manual (one source)" or "Source added", linking to `/admin/ingestion/runs/:runId`. Hidden on run detail. |

**Filters:** Outcome (All, Added, Updated, Failures), Source (select, from the existing admin content-sources list), Trigger, Scope (All, Single source, All sources), and From/To dates.

**Accessibility:** the table follows the run detail table's markup: a `table-wrap` region with an `aria-label`, a visually hidden `<caption>`, `scope` on headers, and row headers on the Item column. Filter changes announce the result count in an `aria-live="polite"` region. Badges include their text and don't rely on colour alone.

Feed titles and reasons are untrusted text. They are rendered only through Angular interpolation, never `[innerHTML]`.

---

## 9. Configuration

```yaml
jlearning:
  ingestion:
    log:
      enabled: true      # false wires a no-op IngestionLogRepository (writes nothing; search returns empty)
      retention: 90d     # TTL for ingestion_log_entries
```

These are bound into `IngestionProperties` and wired in `IngestionInfrastructureConfiguration` and `UseCaseConfiguration`.

---

## 10. Observability

The persisted log is the record admins use. The application log and metrics also get:

- `MetricsIngestionObserver.logWriteFailed` → `WARN "Could not write {n} ingestion log entries for run {runId}, source {sourceId}: {message}"`, and counter `jlearning.ingestion.log.write.failures`.
- Each `ITEM_FAILED` / `SOURCE_FAILED` entry is also written at `WARN` through SLF4J, with MDC keys `runId`, `sourceId` and `externalId`. That way failures reach whatever log pipeline is configured even if the Mongo write fails. `ADDED` / `UPDATED` go to `DEBUG` only. This needs one more observer hook, `entriesProduced(List<IngestionLogEntry>)`, with a no-op default, called before `appendAll`.
- The existing run summary line and `jlearning.ingestion.items` counters are unchanged.

---

## 11. Testing

Core unit tests (JUnit 5, AssertJ, existing fakes in `core/support`), following `claude.md`:

| Test | Covers |
| :--- | :--- |
| `IngestionLogEntryTest` | Invariants per outcome; truncation and single-line reason; factories copy run and source context |
| `SourceIngesterTest` (extend) | One `ADDED` per new item with the correct `contentItemId`; `UPDATED` only when the content changed; **no** entry for unchanged or in-feed duplicates; `PARSE` failure carries title and external ID from `RejectedEntry`; `SAVE_CONFLICT` and `SAVE` failures; `SOURCE_FAILED/FETCH` for `Failed`; nothing for `NotModified`; `SourceRunResult` unchanged from today |
| `IngestionRunnerTest` (extend) | Entries appended once per source, before the run is saved; `RunContext` scope is `SINGLE_SOURCE` for a scoped run and `ALL_SOURCES` otherwise, for every trigger; a throwing `IngestionLogRepository` leaves the run's status and results unchanged and calls `observer.logWriteFailed`; an unexpected exception from the ingester yields `SOURCE_FAILED/UNEXPECTED` |
| `SearchIngestionLogHandlerTest` | Filters passed through; date-range validation; the 366-day bound without runId/sourceId; paging defaults; mapping to view |
| `GetIngestionRunDetailsHandlerTest` (extend) | `itemLogAvailable` false only when no entries exist |

New fake: `InMemoryIngestionLogRepository` (filters, sorting and paging in memory), plus a `FailingIngestionLogRepository` stub.

Infrastructure: `FeedEntryMapperTest` checks that `RejectedEntry` gets the title and ID. A small mapper round-trip test covers `IngestionLogEntryDocumentMapper`. Per `claude.md`, Mongo integration tests are optional; if one is added, it should cover filter and sort plus TTL index creation.

Frontend (`ingestion-pages.spec.ts`): the log page sends filters from the query string; the table renders each outcome badge and reason; run detail shows the Items section, the Failures only toggle, and the expired message.

---

## 12. Rollout and compatibility

- **Additive:** a new collection, endpoint, page and fields. There's no migration. Runs from before this feature have no entries and show the neutral "no item log available" message (§5.5).
- **Internal signature changes:** `SourceIngester.ingest` and `FeedFetchResult.Fetched.rejectedEntries`. Update their callers and the `StubFeedProvider` test helper.
- **Docs to update with the implementation:** `userStories.md` (add ADM-05, note under ADM-03 that run detail links to the item log), `docs/architecture/domainEntities.md` (`IngestionLogEntry` and the `IngestionLogRepository` port), and the decision log (L1, L2).

## 13. Open questions

1. **Log `SKIPPED` items behind a flag?** It's off in this design (L2). Worth adding only if admins need proof that an item was seen. Suggested flag: `jlearning.ingestion.log.include-skipped`.
2. **Text search on item title** in the log table: left out for now. Add a case-insensitive prefix match on a stored `itemTitleLower` if needed.
3. **Item link target:** the learner page `/podcasts/:id` doesn't show hidden items. When ADM-02's admin item screen exists, link there instead.
4. **Retention for runs:** `ingestion_runs` has no TTL, so runs outlive their item log. That's acceptable (the counts stay) but should be a deliberate choice.
