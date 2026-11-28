# jLearning: OPML import wizard (technical plan)

**Story:** ADM-04 (new) · **Area:** Admin → Content sources · **Status:** Implemented. Decisions from review: at most 100 feeds per import, no ingestion run after import, folder names not stored (see §11).

## 1. Summary

Admins can bring many content sources in at once by pasting an OPML file into a three-step wizard on the Content sources screen:

1. **Paste.** The admin pastes OPML into a text box.
2. **Review.** The system parses it and lists one row per feed. Each row shows whether it is ready, already registered, a duplicate inside the file, or invalid. The admin removes the rows they don't want (and can fix a name that clashes).
3. **Import.** After the admin confirms, the system creates the remaining sources. It shows live progress and a result for each row, and failed rows can be retried.

The plan reuses the existing **add content source** use case (`AddContentSourceHandler`) for every write. Each imported source therefore gets exactly the same checks as a hand-added one: it must be a valid locator, the feed must be reachable and of the right format, its name and feed must be unique, and it gets SSRF protection. The only new backend logic is parsing the OPML and classifying its rows.

---

## 2. User story

### ADM-04: Import content sources from an OPML file · P1
**As an** admin
**I want to** paste an OPML file, review the feeds it contains, remove the ones I don't want, and import the rest
**So that** I can move a podcast app's subscriptions or a curated list into jLearning without adding each source by hand.

**Acceptance criteria**
- An **Import OPML** button on the Content sources screen opens the wizard at `/admin/content-sources/import`.
- **Step 1, Paste:** a large text box accepts OPML 1.0, 1.1 or 2.0 text up to 1 MB. **Review entries** parses it. If parsing fails, the step shows a plain-language error ("This isn't valid OPML: no `<body>` element was found.") and keeps the text so it can be corrected.
- **Step 2, Review:** one row per `<outline>` with an `xmlUrl`, nested folders included. Each row shows a name, the feed URL, the detected type (YouTube channel, YouTube playlist, or RSS/Atom feed) and a status:

  | Status | Meaning | Included by default |
  | :--- | :--- | :--- |
  | Ready | Looks importable | Yes |
  | Name already used | The feed is new, but its name clashes with an existing source or with an earlier row | Yes, but the admin must rename it before importing |
  | Already registered | A source with this feed already exists | No |
  | Duplicate in file | The same feed appears earlier in this file | No |
  | Invalid | No usable feed URL (missing, or not http/https) | No, and it can't be selected |

- The admin can **remove** any row and **restore** a removed one. Removed rows stay visible, struck through, until the import starts. The admin can also **edit a row's name**.
- A toggle, **Enable ingestion for imported sources**, is on by default. A second option, **Start an ingestion run when the import finishes**, is also on by default.
- The step's main button says **Import N sources**, where N is the number of included rows. It is disabled while N is 0 or any included row has a name problem.
- **Step 3, Import:** sources are created with the same validation as **Add source**, including one fetch of each feed. A progress bar and a status for each row (Waiting, Importing, Imported, Failed with the reason) update live. A **Stop** button cancels the rows that haven't started.
- At the end, a summary says how many sources were imported, failed or skipped. **Retry failed** retries only the failed rows. **View content sources** returns to the list.
- Re-importing the same file creates no duplicates: rows that were imported earlier come back as *Already registered*.
- If ingestion was requested, one run is started after the last row finishes. If a run is already in progress, the summary says so, and the next daily run picks the new sources up.
- Only admins can use the wizard and its API (NFR-04). The screen meets WCAG 2.1 AA (NFR-06).

**Implied operations:** `PreviewOpmlImportCommand { opml }` (new). `AddContentSourceCommand { …, startIngestion? }` (existing, plus one new optional field). `TriggerIngestionCommand { sourceId? }` (existing).

---

## 3. Key decisions

| # | Decision | Why | Alternatives considered |
| :--- | :--- | :--- | :--- |
| O1 | **The server parses and classifies; the browser holds the batch.** `preview-opml` is stateless: OPML goes in, rows come out. The wizard keeps the reviewed list in signals until the import. | The server can check rows against existing sources (duplicates, name clashes), and the logic is unit tested in Core (NFR-02). No server-side batch storage is needed, so there is nothing to expire or clean up. | Parsing in the browser with `DOMParser`: lighter, but duplicate checks would need a second call and the rules would live in TypeScript. A server-side batch entity with an id: more moving parts for no user benefit at MVP sizes. |
| O2 | **Imports reuse the existing `add` endpoint, one row at a time, with up to 3 requests in flight.** The browser drives the loop. | Adding a source fetches its feed, which can take up to 40 s (10 s connect + 30 s request). A single synchronous "import 100" request could run for many minutes and hit HTTP timeouts. Calling `add` per row gives live progress, a result per row, Stop and Retry for free, and identical validation to manual adds. | A synchronous batch endpoint: risk of timeouts and no progress. An asynchronous batch job with polling (like ingestion runs): robust but needs a new aggregate, repository, executor and screen. Worth it only if imports regularly exceed a few hundred rows (see §10). |
| O3 | **Writes are not atomic across the batch.** Each row succeeds or fails on its own. | MongoDB has no multi-document transaction here, and a failed fetch for one feed shouldn't block the rest. Duplicate detection makes re-running safe (idempotent). | All-or-nothing: one dead feed would block the whole import. |
| O4 | **The import starts one ingestion run at the end, not one per source.** `AddContentSourceCommand` gains an optional `startIngestion` (default `true`). The wizard sends `false`, then calls the existing `POST /admin/ingestion/trigger` once. | Today every add asks for a first ingestion. In a batch, the first request would take the ingestion lock and every later row would report "Another ingestion run is in progress" (D6). | Leaving ingestion to the nightly run: simpler, but new sources look empty until tomorrow. A trigger scoped to a list of source IDs: cleaner, but it changes the ingestion use cases. Worth considering later. |
| O5 | **Type detection uses automatic detection** (`autoDetectType: true`), exactly like the add form's "Detect automatically" option. | OPML's `type` attribute is unreliable (often `rss` for Atom feeds). The existing `FeedLocatorParser` recognises YouTube feed URLs (`/feeds/videos.xml?channel_id=` or `playlist_id=`), and `FeedValidator` tells RSS from Atom by fetching. | Trusting the OPML `type` attribute: it would cause "Atom feed declared but RSS found" failures. |
| O6 | **OPML parsing sits behind a Core port with a hardened StAX adapter in Infrastructure.** | This matches how feed parsing is split today (Core port, `RomeFeedParser` in Infrastructure). Core stays free of XML APIs and is tested with a stub parser. | Parsing in Core with the JDK's `java.xml`: possible, but it breaks the existing split. |

---

## 4. Wizard flow and screens

```
Content sources ──[Import OPML]──▶ /admin/content-sources/import

 ┌─ 1 Paste ──────────────┐   ┌─ 2 Review ─────────────────────────────┐   ┌─ 3 Import ────────────────────────┐
 │ <textarea> OPML        │   │ 42 entries · 37 included · 3 skipped    │   │ ████████░░░░ 24 / 37             │
 │                        │──▶│ ☑ Ready    Java Pub House   RSS/Atom  [Remove] │──▶│ ✓ Java Pub House   Imported      │
 │ [Review entries]       │   │ ☐ Already  Foojay Podcast   (exists)   │   │ ✗ Old Feed  Couldn't fetch: 404 │
 │                        │   │ ⚠ Name used [Spring Office Hours__]    │   │ … Waiting                        │
 └────────────────────────┘   │ ☑ Enable ingestion  ☑ Run when done    │   │ [Stop]   → [Retry failed] [Done] │
                              │ [Back]          [Import 37 sources]    │   └───────────────────────────────────┘
                              └─────────────────────────────────────────┘
```

**Layout.** On wide screens, rows use the existing `.table` pattern. Below 48rem they become stacked cards, like `.podcast-row`. Each row has a **Remove**/**Restore** toggle button whose accessible name includes the row's name ("Remove Java Pub House").

**Step indicator.** An ordered list with `aria-current="step"`. After each step change, focus moves to that step's heading, the same pattern the app shell uses after navigation.

**Live updates.** Progress and per-row results are announced through one `aria-live="polite"` region, which reads only the counts ("24 of 37 imported, 1 failed") so screen readers aren't flooded.

**Leaving mid-import.** A `canDeactivate` guard and a `beforeunload` handler warn while requests are in flight. Rows already imported stay imported, and re-running the file skips them.

**Back from Review.** Going back to Paste keeps the text. Parsing again replaces the rows, after a confirmation if any rows were edited.

---

## 5. Backend design

### 5.1 Core (`com.jlearning.core.catalog`)

**Port: `port/OpmlParser`**
```java
public interface OpmlParser {
    /** Flattens every outline with an xmlUrl, depth-first, in document order. */
    OpmlDocument parse(String opml) throws OpmlParseException;

    record OpmlDocument(String title, List<OpmlOutline> outlines) {}
    /** Attribute values as written in the file, trimmed; {@code folderPath} is the parent outlines' text, e.g. "Tech/Java". */
    record OpmlOutline(String text, String title, String xmlUrl, String htmlUrl,
                       String type, String description, String folderPath) {}
}
```

**Use case: `usecase/PreviewOpmlImportCommand` and `PreviewOpmlImportHandler`.** This handler is pure: it makes no network calls and no writes.

```java
public record PreviewOpmlImportCommand(String opml) {}

public record OpmlImportPreview(String documentTitle, List<OpmlImportRow> rows, Counts counts) {
    public record Counts(int total, int ready, int needsRename, int alreadyRegistered, int duplicateInFile, int invalid) {}
}

public record OpmlImportRow(int index, String name, String description, String feedUrl,
                            SourceType detectedType,      // null when the type is decided at import (RSS vs Atom)
                            String folderPath, OpmlRowStatus status, String message) {}

public enum OpmlRowStatus { READY, NAME_TAKEN, ALREADY_REGISTERED, DUPLICATE_IN_FILE, INVALID }
```

What the handler does, in order:
1. **Check limits.** The text is required and at most `MAX_OPML_CHARS` (1,000,000), which fails with field `opml`. The file may contain at most `MAX_ROWS` (500) feed outlines, which fails with "This file has 812 feeds; import at most 500 at a time."
2. **Parse.** It calls `OpmlParser`. An `OpmlParseException` becomes `Result.invalid("opml", "This isn't valid OPML: …")`.
3. **Build each row:**
   - **Name:** `title`, else `text`, else the feed URL's host. It is trimmed and cut to `ContentSource.MAX_NAME_LENGTH` (120).
   - **Description:** the `description` attribute, cut to 2000 characters.
   - **Locator key:** the same normalised value that `ContentSourceRepository.existsByFeedLocator` compares against. It comes from `FeedLocatorParser`: `detectYouTubeType(xmlUrl)`, then `parse(type, xmlUrl)` gives `Parsed.value()` (for example, the channel ID). For everything else, `parseFeedUrl(xmlUrl)` gives the normalised URL. When the result is `NeedsChannelLookup` or `Invalid`, the row is not an exact-duplicate candidate.
4. **Classify each row**, taking the first rule that matches:
   1. No `xmlUrl`, or not an absolute http(s) URL → `INVALID`.
   2. The locator key was already seen in this file → `DUPLICATE_IN_FILE`. The message names the earlier row.
   3. `sources.existsByFeedLocator(key, null)` → `ALREADY_REGISTERED`.
   4. `sources.existsByNameKey(ContentSource.nameKey(name), null)`, or the name key was already used by an earlier included row → `NAME_TAKEN`.
   5. Otherwise → `READY`.
5. **Return** `Result.ok(preview, "Found 42 feeds: 37 ready to import.")`.

Lookups against existing sources run once per row against existing unique indexes (`nameLower` and `feedLocator` on `content_sources`). For 500 rows that is at most 1,000 indexed `exists` queries. If profiling shows that is too slow, add `findExistingKeys(Collection<String> locators, Collection<String> nameKeys)` to the repository and do it in two `$in` queries.

**Change to `AddContentSourceCommand`.** Add `Boolean startIngestion` (null means `true`). `AddContentSourceHandler.addedMessage` skips `firstIngestion.requestFirstIngestion` when it is `false`, and returns "Content source added." That is the only behaviour change to existing code. Existing callers and tests pass `null`, or use a convenience constructor.

### 5.2 Infrastructure (`com.jlearning.infrastructure.opml`)

**`StaxOpmlParser implements OpmlParser`** uses the JDK's `XMLInputFactory`. It needs no new dependency.
- **XXE-safe settings:**
  - `XMLInputFactory.SUPPORT_DTD = false`
  - `IS_SUPPORTING_EXTERNAL_ENTITIES = false`
  - `XMLConstants.ACCESS_EXTERNAL_DTD = ""`
  - `XMLConstants.ACCESS_EXTERNAL_SCHEMA = ""`

  A document with a `<!DOCTYPE` is rejected, matching how `RomeFeedParser` handles feeds.
- **What it reads:**
  - It requires the root element `<opml>` and a `<body>`.
  - It walks `<outline>` elements recursively, keeping a stack of parent `text` values for `folderPath`.
  - Attribute names are matched case-insensitively, because real files use both `xmlUrl` and `xmlurl`.
  - It caps nesting depth at 20 and the number of outlines at 5,000, as defence against oversized input.
- **Errors:** a `XMLStreamException` becomes an `OpmlParseException` with the line and column ("Line 12, column 5: unexpected end of file").
- **Spring wiring:** `UseCaseConfiguration` registers the parser bean and `PreviewOpmlImportHandler`.

### 5.3 Web (`AdminContentSourceController`)

| Endpoint | Body | Returns |
| :--- | :--- | :--- |
| `POST /api/v1/admin/content-sources/preview-opml` (new) | `PreviewOpmlImportCommand { opml }` | `ApiResult<OpmlImportPreview>` |
| `POST /api/v1/admin/content-sources/add` (existing) | `AddContentSourceCommand { name, description, sourceType: null, feedLocator, ingestionEnabled, autoDetectType: true, startIngestion: false }` | `ApiResult<ContentSourceView>` |
| `POST /api/v1/admin/ingestion/trigger` (existing) | `TriggerIngestionCommand { sourceId: null }` | `ApiResult<IngestionRunView>`; a failure means "Ingestion already running" |

- **Access:** all three require `ADMIN`, through the existing security rule for `/api/v1/admin/**`.
- **Request size:** set a request-size cap of about 1.5 MB for `preview-opml` with `server.tomcat.max-swallow-size` and `spring.servlet` settings, or check `Content-Length` in a filter, so oversized pastes are refused before deserialising.
- **OpenAPI:** annotate the new endpoint like the others (NFR-03).

---

## 6. Frontend design (`features/admin/content-sources/opml-import/`)

| File | Responsibility |
| :--- | :--- |
| `opml-import.models.ts` | `OpmlImportPreview`, `OpmlImportRow` and `OpmlRowStatus` (mirroring Core). Also `WizardRow` = the server row + `{ included: boolean; name: string; importState: 'waiting' \| 'importing' \| 'imported' \| 'failed'; error?: string; sourceId?: string }`. |
| `opml-import.store.ts` | A small `@Service()` scoped to the route (in the route's `providers`). It holds signals for `step`, `opmlText`, `rows` and `options`. Its computed signals give `includedRows`, `blockingProblems` and `progress`. Its actions are `preview()`, `toggle(index)`, `rename(index, name)`, `startImport()`, `stop()` and `retryFailed()`. |
| `opml-import-runner.ts` | A pure function `runWithConcurrency(items, limit, worker, signal: AbortSignal)`. Unit tested on its own. |
| `opml-import-page.ts` | The route component. It renders the step indicator and switches between the three step components. |
| `opml-paste-step.ts`, `opml-review-step.ts`, `opml-import-step.ts` | One small presentational component per step, using `input()`/`output()`. The review step uses Signal Forms for the inline name fields. Name validation runs on the client: required, at most 120 characters, and unique among included rows. The server re-checks on `add`. |
| `content-sources.api.ts` | Adds `previewOpml(opml)`. `add()` gains an optional `startIngestion`. |

Rules for the import loop:
- **Concurrency:** 3 requests at a time (a constant), so feed fetches don't pile up on the server.
- **Validation failures:** a `VALIDATION` result marks the row failed with `firstMessage(result)`. A `name` field error (a race with another admin) puts the row back into review as `NAME_TAKEN`.
- **Unexpected failures:** a network error or `UNEXPECTED` marks the row failed. The loop continues with the other rows.
- **Stop:** aborts pending rows, which stay *Waiting* and can be resumed with **Import remaining**.
- **Ingestion at the end:** after the last row, if any row was imported and "Start an ingestion run" is on, the wizard calls `IngestionApi.trigger()`. The summary shows either "Ingestion started" or the API's "already running" message, with a link to the run.

---

## 7. Security and limits

| Concern | Mitigation |
| :--- | :--- |
| XXE and entity expansion (billion laughs) | DTDs disabled, and documents with a DOCTYPE rejected (§5.2). |
| Oversized input | 1 MB of text, at most 500 feed rows, at most 5,000 outlines, nesting depth at most 20. The HTTP request-size cap rejects anything larger early. |
| SSRF through `xmlUrl` | The preview makes no network calls. Imports go through `add`, so `HttpFeedInspector`/`SafeHttpFetcher` and `AddressPolicy` apply: private, loopback and link-local addresses are blocked, with size and redirect caps. |
| Script injection in OPML text | Angular interpolation escapes every value. Names and descriptions are stored as plain text, as on the add form. |
| Authorisation | The admin-only endpoints are unchanged (NFR-04). The UI route uses `authGuard` + `adminGuard`. |
| Abuse or hammering | A concurrency limit of 3 per wizard. No new unauthenticated surface. |

---

## 8. Testing

**Core (JUnit 5, AssertJ; `InMemoryContentSourceRepository`, stub `OpmlParser`). `PreviewOpmlImportHandlerTest` covers:**
- the name fallback order (title → text → host) and truncation
- each status rule, including precedence (for example, duplicate-in-file wins over already-registered)
- a YouTube channel or playlist URL normalised to the same key as an existing source
- the RSS URL normalisation (scheme and host case, fragment)
- a name clash within the file
- the limits (empty text, too large, too many rows)
- a parse error mapped to an `opml` field error

**`AddContentSourceHandlerTest`:** `startIngestion=false` never calls `NewSourceIngestion`, and `null` keeps today's behaviour.

**Infrastructure. `StaxOpmlParserTest` uses saved samples in `src/test/resources/opml/`:**
- OPML 1.0 flat and 2.0 nested folders
- an export from a typical podcast app
- YouTube subscriptions
- mixed-case attributes
- a missing `<body>`
- malformed XML, which must report the line and column
- an XXE payload, which must be rejected without any file or network access

**Web.** A `@WebMvcTest` checks that `preview-opml` needs `ADMIN` (401 when signed out, 403 for `LEARNER`) and maps validation errors to 400.

**Frontend (Vitest):**
- **The store:** toggling rows, rename validation, the `Import N` count and disabled state, and the import loop with a fake API. That loop test covers success, a validation failure, an unexpected error, Stop, Retry failed, and the single ingestion trigger.
- **The runner:** never more than `limit` workers in flight, and it honours abort.
- **The step components:** headings, focus moved to the step heading, live-region text, and accessible names on the Remove buttons.
- **Accessibility:** axe run against all three steps at 390px and 1280px wide.

---

## 9. Delivery plan

| # | Task | Size |
| :--- | :--- | :--- |
| 1 | Core: `OpmlParser` port, preview command, handler, view records and tests | M |
| 2 | Core: `startIngestion` on `AddContentSourceCommand`, plus tests | S |
| 3 | Infrastructure: `StaxOpmlParser`, sample OPML files and tests | S |
| 4 | Web: `preview-opml` endpoint, wiring, OpenAPI, request-size cap and MVC tests | S |
| 5 | Portal: models, API, store and runner, plus tests | M |
| 6 | Portal: route, page, the three step components, styles and the Import OPML button, plus tests | M |
| 7 | Docs: add ADM-04 to `userStories.md`. Record decisions O1–O6 in the Decisions table (as D10–D15). Note the new command in the ADM-01 operations list. | S |

Tasks 1–4 and 5 can proceed in parallel once the `OpmlImportPreview` shape (§5.1) is agreed.

---

## 10. Later (out of scope)

- **Upload a file.** **Choose file…** reads an `.opml` file into the same text box with `FileReader`, entirely in the browser. Cheap to add.
- **Check feeds during review.** Checking each feed before confirming (via the existing `validate-feed` endpoint) would surface dead feeds earlier, at the cost of fetching every feed twice.
- **Server-side batch jobs.** For imports in the thousands: an `OpmlImportJob` aggregate processed in the background, with a progress page, like ingestion runs.
- **Folders as tags or categories.** Keep the OPML folder (`folderPath`) as a category once sources support categories.
- **OPML export.** An OPML export of the current sources is the natural counterpart.

---

## 11. Open questions

1. **Row limit:** is 500 feeds per import enough, or do you expect larger files (for example, full YouTube subscription exports)?
  - let's set the limit to 100

2. **Ingestion after import:** should it be on by default? A run covers *all* active sources, so on a large catalogue it can take up to 30 minutes (NFR-08).
- no need 

3. **Folders:** should an OPML folder name be stored now, for example in the description, or dropped until categories exist? no

