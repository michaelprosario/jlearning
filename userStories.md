# jLearning — MVP User Stories

## Purpose

These stories define the minimum viable product (MVP) for a podcast learning platform. Learners find, bookmark and play podcast content from curated content sources. Admins manage those sources, and a daily ingestion process imports new episodes automatically.

The system supports three kinds of content source:

| Source type | Example | How episodes are played |
| :--- | :--- | :--- |
| **YouTube** (channel or playlist) | A tech talk channel | Embedded YouTube player |
| **RSS feed** | A standard podcast feed (RSS 2.0, including iTunes tags) | HTML5 audio or video player using the feed's media file (enclosure) |
| **Atom feed** | An Atom 1.0 feed | HTML5 audio or video player using the feed's enclosure link |

Stories follow the format **As a / I want / So that**, with acceptance criteria written as Given/When/Then where it helps. Each story lists the CQRS command or query it implies, to match the API conventions in `claude.md` (POST endpoints with named operations, `Result` objects returned from core services).

### Priority key

| Priority | Meaning |
| :--- | :--- |
| **P0** | Needed for the MVP to work end to end |
| **P1** | MVP, can follow once P0 is done |
| **P2** | After MVP |

---

## Domain glossary

| Term | Definition |
| :--- | :--- |
| **Learner** | A registered end user who consumes content. |
| **Admin** | A user who curates content sources and watches over ingestion. |
| **Content Source** | A publisher of podcasts. Has a name, description, **source type** (`YOUTUBE_CHANNEL`, `YOUTUBE_PLAYLIST`, `RSS`, `ATOM`), **feed locator** (a feed URL, or a YouTube channel or playlist ID), status (active/inactive), whether ingestion is enabled, and the result of its last ingestion. |
| **Podcast / Content Item** | One episode. Has a title, source, content date, description, **media type** (`VIDEO` or `AUDIO`), **playback info** (a YouTube video ID and embed URL, or a media enclosure URL and MIME type), a link to the original page, tags, and an **embedding**. |
| **External ID** | The source's own unique ID for an item: the YouTube video ID, the RSS `<guid>` or the Atom `<id>`. Used to avoid importing the same item twice. |
| **Ingestion Run** | One run of the ingestion process. Records when it started and finished, its trigger (scheduled or manual), and per-source counts of items added, updated, skipped and failed, with any errors. |
| **Embedding** | A vector of numbers representing a content item's meaning, produced by an **open-source embedding model**. Used for semantic search and to find similar content. |
| **Bookmark** | A learner's saved reference to a content item. |
| **Subscription** | A learner following a content source. |

---

## Common list item (shared by search, recent, bookmarks and source podcasts)

Every podcast list in the app uses the same row so the UI and API stay consistent.

**Each row shows:**
- Title
- Content source name
- Content date
- Media type indicator (video or audio)
- Actions:
  - **Bookmark** (toggles between bookmarked and not bookmarked, and shows which state it is in)
  - **Explore details** (opens the podcast details page, see LRN-08)

**Shared acceptance criteria:**
- Lists are paginated (default page size 20).
- Content from inactive sources, and items an admin has hidden, are never shown.
- An empty list shows a helpful empty-state message instead of a blank page.

---

## Epic 1: Account access (Learner)

### LRN-01 — Register for a learner account · P0
**As a** visitor
**I want to** register with a username, email and password
**So that** I can use the platform and keep my bookmarks and subscriptions.

**Acceptance criteria**
- Given a unique username and email and a valid password, when I submit registration, then a learner account is created and I am signed in (or sent to sign in).
- Username and email must be unique; a duplicate returns a validation error that names the field.
- Password rules: at least 12 characters. The password is stored only as a strong hash (e.g. BCrypt or Argon2), never as plain text.
- New accounts get the `LEARNER` role by default.
- Validation errors come back in the standard `Result` object, with field-level messages.

**Implied operations:** `RegisterLearnerCommand`

---

### LRN-02 — Log in with username and password · P0
**As a** learner
**I want to** log in with my username and password
**So that** I can reach my personalized content.

**Acceptance criteria**
- For the MVP, the platform checks credentials itself (local accounts) and issues its own JWT. An external identity provider is not used yet (see Decisions).
- Given valid credentials, when I log in, then I get a signed JWT access token that carries my user ID and roles.
- Given invalid credentials, I see a generic "invalid username or password" message that does not say which of the two was wrong.
- Repeated failed attempts are rate limited or temporarily locked (e.g. 5 failures leads to a 15-minute lockout).
- I can log out, which ends my session on the client.
- All learner features below require me to be signed in.

**Implied operations:** `LoginCommand`, `LogoutCommand`

---

### LRN-13 — Reset a forgotten password · P1
**As a** learner
**I want to** reset my password if I forget it
**So that** I can get back into my account without contacting an admin.

**Acceptance criteria**
- From the login screen, I can request a reset by entering my email address.
- The response is always the same ("If an account exists, we've sent a reset link"), whether or not the email is registered, so the system doesn't reveal which accounts exist.
- The system emails a single-use reset link. The token in it is random, stored only as a hash, and expires after 30 minutes.
- Opening the link lets me set a new password that follows the LRN-01 password rules. Once it's used, the token is invalid.
- A successful reset invalidates my existing sessions or refresh tokens, and sends me an email confirming the password was changed.
- Reset requests are rate limited per email address and per IP address (e.g. 3 per hour).
- Email is sent through a core `EmailProvider` port, implemented in Infrastructure (e.g. SMTP).

**Implied operations:** `RequestPasswordResetCommand { email }`, `ResetPasswordCommand { token, newPassword }`

---

## Epic 2: Discover podcasts (Learner)

### LRN-03 — Search for podcasts · P0
**As a** learner
**I want to** search podcasts by keyword
**So that** I can find content on topics I want to learn about.

**Acceptance criteria**
- When I enter a keyword, the search covers title, description, source name and tags.
- Results use the **common list item** (title, source, date, media type, bookmark, explore details).
- Results are sorted by relevance, with newest first as the tie-breaker.
- I can optionally filter by content source and by media type (video or audio).
- A search with no matches shows "No podcasts found", with a suggestion to broaden the search.
- *(P1)* **Semantic search:** the query is embedded with the same open-source model used during ingestion (ING-05). Results combine keyword matches with vector matches, so a search for "dependency injection" also finds episodes about "inversion of control".

- *(P1)* The learner chooses **Keywords** or **Meaning** on the same search page. Search by meaning is offered only when it is turned on (`SEMANTIC_SEARCH_ENABLED=true`, which also needs `EMBEDDING_ENABLED=true`); the portal learns this from `GET /api/v1/portal-config` (`semanticSearch`). Both modes use the same endpoint, `POST /api/v1/podcasts/search`.

**Implied operations:** `SearchPodcastsQuery { keyword, sourceId?, mediaType?, mode? = KEYWORD | SEMANTIC, page, pageSize }`

---

### LRN-04 — View recent podcasts · P0
**As a** learner
**I want to** see the most recently published podcasts
**So that** I can keep up with new content.

**Acceptance criteria**
- The list shows podcasts sorted by content date, newest first.
- Results use the **common list item**.
- This is the learner's default landing view after login.
- Episodes imported by the daily ingestion (ING-01) show up here after the next run.
- *(P1)* A toggle limits the list to my subscribed sources only.

**Implied operations:** `GetRecentPodcastsQuery { subscribedOnly?, page, pageSize }`

---

## Epic 3: Bookmarks (Learner)

### LRN-06 — Bookmark a podcast · P0
**As a** learner
**I want to** bookmark a podcast from any list or from its details page
**So that** I can come back to it later.

**Acceptance criteria**
- Clicking bookmark on an item that isn't bookmarked adds it, and the icon changes to the bookmarked state.
- Clicking it again removes the bookmark.
- Bookmarking is idempotent: bookmarking the same item twice does not create duplicates.
- Bookmark state shows correctly on every list and on the details page.
- Bookmarks survive re-ingestion: when ingestion updates an item, its bookmarks stay attached.

**Implied operations:** `AddBookmarkCommand { podcastId }`, `RemoveBookmarkCommand { podcastId }`

---

### LRN-07 — View my bookmarks · P0
**As a** learner
**I want to** see all my bookmarked podcasts
**So that** I can pick up content I saved.

**Acceptance criteria**
- The list shows my bookmarks, most recently bookmarked first.
- Results use the **common list item**; removing a bookmark takes the item off the list.
- If I have no bookmarks, I see an empty state with a link to Recent podcasts.

**Implied operations:** `GetMyBookmarksQuery { page, pageSize }`

---

## Epic 4: Podcast details (Learner)

### LRN-08 — View podcast details · P0
**As a** learner
**I want to** open a podcast's details page
**So that** I can decide whether to play it, and then play it.

**Acceptance criteria**
- The details page shows:
  - Content name (title)
  - Content source name (links to the source)
  - Content date
  - Description (HTML from feeds is sanitized before display)
  - **A player that matches the item's media:**
    - YouTube items: an embedded YouTube player (`https://www.youtube.com/embed/{videoId}`)
    - RSS or Atom audio items: an HTML5 `<audio>` player using the enclosure URL
    - RSS or Atom video items: an HTML5 `<video>` player using the enclosure URL
    - Always: a fallback link that opens the episode's original page
  - **Similar content items** (see LRN-09)
  - Bookmark action
- If an item has no playable media (no enclosure and not YouTube), only the "open original" link is shown.
- Requesting a podcast that doesn't exist, belongs to an inactive source, or has been hidden returns a "not found" result.

**Implied operations:** `GetPodcastDetailsQuery { podcastId }`

---

### LRN-09 — See similar content on the details page · P1
**As a** learner
**I want to** see podcasts similar to the one I'm viewing
**So that** I can keep learning about the same topic.

**Acceptance criteria**
- Shows up to 5 similar items, using the **common list item**.
- Similarity uses **vector search** over the item embeddings created during ingestion (MongoDB Atlas Vector Search). The current item is excluded.
- If an item has no embedding yet, fall back to items with the same tags, then items from the same source.
- Results can come from any active source, not only the current item's source.

**Implied operations:** included in `GetPodcastDetailsQuery`, or a separate `GetSimilarPodcastsQuery { podcastId, limit }`

---

## Epic 5: Content sources and subscriptions (Learner)

### LRN-10 — Search content sources · P1
**As a** learner
**I want to** search and browse content sources
**So that** I can find publishers worth following.

**Acceptance criteria**
- The list shows active sources: name, short description, source type (YouTube, RSS or Atom), number of podcasts, and whether I'm subscribed.
- Keyword search matches source name and description.
- Each source has a **Subscribe / Unsubscribe** action.
- Selecting a source opens its podcast list (newest first, using the **common list item**).

**Implied operations:** `SearchContentSourcesQuery { keyword?, sourceType?, page, pageSize }`, `GetSourcePodcastsQuery { sourceId, page, pageSize }`

---

### LRN-11 — Subscribe to or unsubscribe from a content source · P1
**As a** learner
**I want to** subscribe to a content source
**So that** its content shows up in my subscribed view of recent podcasts.

**Acceptance criteria**
- Subscribing is idempotent, and the button switches to "Subscribed".
- Unsubscribing removes the source from my subscriptions.
- Subscriptions feed into the subscribed-only filter in LRN-04.

**Implied operations:** `SubscribeToSourceCommand { sourceId }`, `UnsubscribeFromSourceCommand { sourceId }`

---

### LRN-12 — View my subscriptions · P1
**As a** learner
**I want to** see the sources I'm subscribed to
**So that** I can manage what I follow.

**Acceptance criteria**
- The list shows my subscribed sources, with an unsubscribe action on each.
- If I have no subscriptions, I see an empty state with a link to search sources.

**Implied operations:** `GetMySubscriptionsQuery { page, pageSize }`

---

## Epic 6: Administration (Admin)

### ADM-01 — Manage content sources · P0
**As an** admin
**I want to** add, edit, deactivate and list YouTube, RSS and Atom content sources
**So that** learners only see curated, trustworthy publishers, and ingestion knows where to import from.

**Acceptance criteria**
- Only users with the `ADMIN` role can use these operations; anyone else gets a "forbidden" result.
- **Add:** name (required, unique), description, source type (required: `YOUTUBE_CHANNEL`, `YOUTUBE_PLAYLIST`, `RSS` or `ATOM`), feed locator (required), and "ingestion enabled" (default on). Validation depends on the type:
  - `YOUTUBE_CHANNEL`: a channel ID (`UC…`) or a channel URL, which the system resolves to a channel ID.
  - `YOUTUBE_PLAYLIST`: a playlist ID or a playlist URL.
  - `RSS` or `ATOM`: an absolute `http(s)` URL to the feed.
  - The same feed locator can't be registered twice.
- **Validate feed (on add or edit):** the system fetches the feed once and checks it parses as the declared type. If it doesn't, I see a clear error (e.g. "URL returned HTML, not an RSS or Atom feed", "Atom feed declared but RSS found"). I can choose to have the type detected automatically.
- **Preview:** after validation, I see the feed's title and its 5 most recent entries before saving. The name and description can be pre-filled from the feed.
- **Edit:** any field except the ID. Changing the feed locator or type re-runs validation.
- **Deactivate/reactivate:** a soft delete. Deactivating a source hides it and all its podcasts from learners and skips it during ingestion. Learners' bookmarks and subscriptions are kept in case the source comes back.
- **Enable/disable ingestion:** pause importing for a source without hiding the content it already has.
- **List/search:** shows all sources, including inactive ones, with their type, status, last ingestion time, last ingestion result (success or failure) and item count.

**Implied operations:** `AddContentSourceCommand`, `UpdateContentSourceCommand`, `ValidateContentSourceFeedCommand`, `DeactivateContentSourceCommand`, `ReactivateContentSourceCommand`, `SetSourceIngestionEnabledCommand`, `SearchContentSourcesAdminQuery`

---

### ADM-02 — Curate ingested content items · P1
**As an** admin
**I want to** review, edit and hide content items that ingestion imported
**So that** I can fix bad metadata and remove content that doesn't belong.

**Acceptance criteria**
- List and search items by source, date and status (visible or hidden).
- **Edit:** tags. Edited fields are marked as admin-overridden, so the next ingestion run doesn't overwrite them.
- **Hide/unhide:** a soft delete that hides the item from learners. Hidden items are not brought back by re-ingestion.
- Only users with the `ADMIN` role can use these operations.

**Implied operations:** `UpdatePodcastCommand`, `HidePodcastCommand`, `UnhidePodcastCommand`, `SearchPodcastsAdminQuery`

---

### ADM-03 — Trigger and monitor ingestion · P0
**As an** admin
**I want to** run ingestion on demand and see the history of runs
**So that** a new source gets content right away, and I can spot failing feeds.

**Acceptance criteria**
- **Run now:** I can start ingestion for one source or for all active sources. If a run is already in progress, the request is rejected with "Ingestion already running" instead of starting a second run at the same time.
- Adding a new source starts ingestion for that source automatically. If another run is in progress, the source is still added and the admin is told to use **Run now** when that run finishes (see D6).
- **Run history:** a list of runs showing trigger (scheduled or manual), start and end times, status (`RUNNING`, `SUCCEEDED`, `PARTIALLY_FAILED` or `FAILED`), and totals.
- **Run detail:** per-source counts of items added, updated, skipped and failed, with error messages for failed sources. The items behind those counts are listed in the run's item log (ADM-05).
- Sources that fail 3 runs in a row are flagged as **unhealthy** in the source list (ADM-01).

**Implied operations:** `TriggerIngestionCommand { sourceId? }`, `GetIngestionRunsQuery { page, pageSize }`, `GetIngestionRunDetailsQuery { runId }`

---

### ADM-04 — Import content sources from an OPML file · P1
**As an** admin
**I want to** paste an OPML file, review the feeds it contains, remove the ones I don't want, and import the rest
**So that** I can bring a podcast app's subscriptions or a curated list into jLearning without adding each source by hand.

**Acceptance criteria**
- An **Import OPML** button on the Content sources screen opens a three-step wizard (Paste, Review, Import) at `/admin/content-sources/import`.
- **Paste:** a text box accepts OPML 1.0, 1.1 or 2.0, up to 1 MB and **100 feeds** per import. Invalid OPML gives a plain-language error with the line and column, and the text is kept.
- **Review:** one row per feed (nested folders are flattened; folder names are not stored). Each row shows its name, feed URL, detected type and a status: *Ready*, *Name already used*, *Already registered*, *Duplicate in file* or *Invalid*. Ready and name-clash rows are included by default; the admin can remove or restore any valid row and rename included rows. **Import N sources** stays disabled until every included row has a unique name.
- **Import:** each row is added with the same validation as ADM-01 (one fetch of the feed, type detected automatically), three at a time, with live progress, **Stop**, **Import remaining** and **Retry failed**. Failures are per row and don't stop the rest. Going back to Review keeps imported rows locked, so a failed row can be renamed and imported again.
- Imported sources don't start an ingestion run each; their content arrives in the next daily run, or the admin can start one from the Ingestion page.
- Re-importing the same file creates no duplicates.
- The OPML is parsed with DTDs and external entities disabled; a DOCTYPE is rejected.

**Implied operations:** `PreviewOpmlImportCommand { opml }`, `AddContentSourceCommand { …, startIngestion? }`

---

### ADM-05 — View the ingestion log · P1
**As an** admin
**I want to** see which content items each ingestion run added, updated or failed to ingest, and why
**So that** I can confirm new episodes arrived and fix the feeds or items that keep failing.

**Acceptance criteria**
- Each content item that ingestion **adds** or **updates** is logged with its source, title, external ID, run and time.
- Each content item that ingestion **fails** to read or save is logged with its source, title and external ID (when known), the stage it failed at, and a plain-language reason. A feed that can't be read is logged once per run as **Source failed**.
- Unchanged items and "not modified" feeds are not logged; they remain counts on the run.
- Logging works the same for every trigger (scheduled, Run now for one or all sources, a newly added source) and records whether the run covered one source or all of them.
- **Ingestion log** screen (`/admin/ingestion/log`, the **Log** tab next to **Runs**): a table, newest first, filterable by outcome, source, trigger, run scope and date range, 20 rows per page. Run detail has an **Items** section with a **Failures only** toggle; the source list and edit screens link to the log for that source.
- Entries are kept for 90 days by default (configurable). Logging never changes the outcome of ingestion.

**Implied operations:** `SearchIngestionLogQuery { runId?, sourceId?, outcomes?, trigger?, runScope?, from?, to?, page, pageSize }`

See `docs/contentIngestionLogging.md`.

---

### ADM-06 — Populate embeddings and test semantic search · P1
**As an** admin
**I want to** create embedding records for content items and try semantic searches against them
**So that** I can confirm that semantic similarity search works before learners depend on it.

**Acceptance criteria**
- Each content item gets at most one embedding per model, made with `bge-small-en-v1.5` from `title|description` (ING-05).
- On **Admin → Semantic search** I can see the model, how many items are embedded and still waiting, whether the vector index is ready, and the last embedding pass.
- I can press **Populate embeddings** to embed the waiting items, or check every item, in the background. A second request while one is running says "Embedding already running."
- I can type a query and see up to 50 matching items, best first, each with its similarity score. I can filter by source and choose whether to include hidden items.
- If embeddings are turned off or the index isn't ready, the page says so; search returns a clear message, not a server error.

**Implied operations:** `GetEmbeddingStatusQuery {}`, `PopulateEmbeddingsCommand { scope: PENDING | ALL }`, `SemanticSearchQuery { query, limit, sourceId?, includeHidden }`. Design: `docs/semanticSearch.md`.

---

## Epic 7: Content ingestion (System)

The ingestion process imports content items from every active, ingestion-enabled source, keeps them up to date, and creates embeddings for each item.

```
Scheduler (daily) or admin "Run now"
        │
        ▼
IngestContentSourcesCommand  ── for each active, ingestion-enabled source ──┐
                                                                            ▼
                              ContentFeedProvider (chosen by source type)
                              ├─ YouTubeFeedProvider
                              ├─ RssFeedProvider
                              └─ AtomFeedProvider
                                            │  normalized FeedEntry list
                                            ▼
                              Map to content item → upsert by (sourceId, externalId)
                                            │  new or changed items only
                                            ▼
                              EmbeddingProvider (open-source model) → store vector
                                            │
                                            ▼
                              Record per-source results in the IngestionRun
```

Following the Clean Architecture rules in `claude.md`: **Core** defines the use case (`IngestContentSourcesCommand` handler) and the ports `ContentFeedProvider`, `EmbeddingProvider`, `ContentItemRepository`, `ContentSourceRepository` and `IngestionRunRepository`. **Infrastructure** implements the feed parsers, the embedding model adapter, the MongoDB repositories and the scheduler.

### ING-01 — Run ingestion daily · P0
**As the** platform
**I want to** ingest all active, ingestion-enabled content sources once a day
**So that** learners see new episodes without anyone doing manual work.

**Acceptance criteria**
- A scheduled job runs daily at a configurable time (default 02:00 UTC, set through a cron expression in config).
- Only one ingestion run executes at a time, even with several application instances. This uses a distributed lock, e.g. ShedLock with a MongoDB lock provider.
- Each source is processed on its own: one source failing doesn't stop the others. The run finishes as `PARTIALLY_FAILED` and the failure is recorded.
- Each source has a configurable timeout (default 60 s), and network errors are retried with backoff (default 3 attempts).
- Each run creates an **Ingestion Run** record (see the glossary) that ADM-03 can view.
- The job logs a summary and emits OpenTelemetry metrics: run duration, items added and updated, and failures per source.

**Implied operations:** `IngestContentSourcesCommand { trigger: SCHEDULED | MANUAL, sourceId? }` returns `Result<IngestionRunSummary>`

---

### ING-02 — Ingest YouTube sources · P0
**As the** platform
**I want to** import videos from YouTube channels and playlists
**So that** YouTube podcasts are available to learners.

**Acceptance criteria**
- The YouTube provider is used for `YOUTUBE_CHANNEL` and `YOUTUBE_PLAYLIST` sources.
- **Default approach (no API key needed):** read YouTube's public Atom feeds:
  - Channel: `https://www.youtube.com/feeds/videos.xml?channel_id={id}`
  - Playlist: `https://www.youtube.com/feeds/videos.xml?playlist_id={id}`
- These feeds only return the 15 most recent videos. That's enough for a daily refresh, but not for importing a channel's back catalog. *(P1)* If a YouTube Data API v3 key is configured, use it instead, to backfill the full history of a newly added source and to read video duration.
- Fields mapped: video ID becomes the external ID; title; published date becomes the content date; description; thumbnail; media type is `VIDEO`; embed URL is `https://www.youtube.com/embed/{videoId}`; original link is the watch URL.
- YouTube Shorts and live streams that haven't started yet are skipped (configurable).

---

### ING-03 — Ingest RSS and Atom feeds · P0
**As the** platform
**I want to** import episodes from RSS 2.0 and Atom 1.0 feeds
**So that** podcasts from standard podcast directories and publishers are available to learners.

**Acceptance criteria**
- RSS 2.0 (including iTunes podcast extensions) and Atom 1.0 are both supported, using a proven parser library (e.g. Rome).
- **RSS mapping:** `<guid>` becomes the external ID (if there's no guid, use a hash of the link plus the publish date); `<title>`; `<pubDate>` becomes the content date; `<description>` or `<content:encoded>`; `<enclosure url type length>` becomes the playback info (the first audio or video enclosure); `<itunes:duration>` becomes the duration; `<itunes:keywords>` and `<category>` become tags.
- **Atom mapping:** `<id>` becomes the external ID; `<title>`; `<published>` (or `<updated>`) becomes the content date; `<summary>` or `<content>`; `<link rel="enclosure">` becomes the playback info; `<link rel="alternate">` becomes the original link; `<category term>` becomes tags.
- Media type comes from the enclosure's MIME type: `audio/*` is `AUDIO` and `video/*` is `VIDEO`. An entry with no enclosure is still imported, as link-only.
- Conditional HTTP requests (`ETag` and `If-Modified-Since`) are sent, so a feed that hasn't changed is skipped cheaply.
- Malformed feeds fail only that source, with a readable error message.
- Feed HTML is sanitized before it's stored or displayed.
- Fetches are protected against server-side request forgery (SSRF): private, loopback and link-local addresses are blocked; response size is capped (e.g. 10 MB); and redirects are limited.

---

### ING-04 — Upsert items without duplicates · P0
**As the** platform
**I want to** insert new items and update changed ones idempotently
**So that** re-running ingestion never creates duplicates or loses learner data.

**Acceptance criteria**
- Items are matched on **(sourceId, externalId)**, which has a unique index.
- A new external ID creates a new item.
- For an existing item, if the title, description, date or playback info changed, the item is updated and flagged for re-embedding. Fields an admin has overridden (ADM-02) are left alone.
- Unchanged items are counted as skipped.
- Items that drop out of a feed are **not** deleted, because feeds only show recent entries. Bookmarks and history stay intact.
- Hidden items stay hidden.
- Running the same ingestion twice in a row gives zero added and zero updated on the second run.

---

### ING-05 — Embed content items with an open-source model · P0
**As the** platform
**I want to** create an embedding for every content item using an open-source embedding model
**So that** semantic search (LRN-03) and similar content (LRN-09) work without relying on a paid, proprietary embedding API.

**Acceptance criteria**
- The embedding model is **open source** and runs in our own infrastructure: **`BAAI/bge-small-en-v1.5`** (MIT, 384 dimensions), run in-process with ONNX Runtime (CLS pooling, L2-normalised). It is baked into the Docker image; no external service is needed.
- The core `EmbeddingProvider` port hides which model is used; switching models only changes configuration and the infrastructure adapter.
- **Text that gets embedded:** `title + "|" + description`, with the description's HTML stripped. Long text is truncated to the model's 512-token limit.
- Embeddings are **separate records** (`content_item_embeddings`), linked to their item by `contentItemId`, one per item per model. Each stores the vector, the **model name and revision**, a hash of the embedded text, and the time it was embedded.
- **Every ingestion run** ends with an embedding phase that checks the items waiting for an embedding (new, changed, never embedded, or failed before) in batches of 32. An item that already has an embedding for the same model and the same text is **not embedded again**.
- A **MongoDB Atlas Vector Search index** is defined on the vector field. Its dimension count matches the model, and it uses cosine similarity.
- If embedding fails for an item, the item is still saved (and shown to learners) without an embedding. It's retried on the next run, the failure is counted on the run, and it's logged in the ingestion log (stage `EMBED`). It never fails the run.
- **Model change:** a new model or revision means new embeddings; an admin runs **Populate embeddings → Every item** (ADM-06) or `ingest embed --all`.
- Unit tests cover the selection of what text to embed and the re-embed decision, with `EmbeddingProvider` faked. Design: `docs/semanticSearch.md`.

---

## Epic 8: Experience (Learner)

### UX-01 — Responsive, dark-mode experience with a splash page · P1
**As a** software developer visiting jLearning
**I want** a responsive, intuitive dark-mode experience that works well on my phone, and a splash page that explains what jLearning offers
**So that** I understand why to sign up and can learn comfortably on any device.

**Acceptance criteria**
- **Splash page:** signed-out visitors at `/` see a splash page that explains the benefits for software developers (one library across YouTube, RSS and Atom; curated sources; daily updates; search; bookmarks; in-page playback), how to get started, and links to create an account or sign in. Signed-in learners at `/` see Recent podcasts instead.
- **Dark mode only:** the whole portal uses a dark theme, and native controls (inputs, audio player, scrollbars) render dark too.
- **Palette:** colors come from Tea Green `#d6ffb7`, Lime Cream `#f5ff90`, Sunflower Gold `#ffc15e`, Amber Glow `#ff9f1c` and Deep Twilight `#080357`, defined once as CSS custom properties. Every text and background pair meets WCAG AA contrast (NFR-06).
- **Mobile:** no horizontal scrolling at 320 px wide. Below 768 px the signed-in navigation folds into a "Menu" disclosure button (`aria-expanded`, closes on navigation or Escape). List actions become full-width buttons that are easy to tap.

---

## Cross-cutting stories / non-functional requirements

| ID | Story | Priority |
| :--- | :--- | :--- |
| NFR-01 | Every core service takes a command or query object and returns a `Result` with success or failure, messages and validation errors. | P0 |
| NFR-02 | Every core use case has unit tests (JUnit 5, Mockito, AssertJ). This includes ingestion: feed-entry mapping, upsert decisions, partial failures and embedding selection. | P0 |
| NFR-03 | APIs are versioned (`/api/v1/...`) and documented with OpenAPI/Swagger. | P0 |
| NFR-04 | Role-based authorization (`LEARNER`, `ADMIN`) is enforced on every endpoint. | P0 |
| NFR-05 | List and search endpoints respond in under 500 ms at p95 with MVP data volumes. | P1 |
| NFR-06 | The UI meets the WCAG 2.1 AA baseline (for the future Angular front end). | P1 |
| NFR-07 | One admin account is seeded at deployment, so the first admin can sign in (there is no public admin registration). | P0 |
| NFR-08 | A daily ingestion run of 200 sources finishes within 30 minutes. | P1 |
| NFR-09 | Feed parsers are unit-tested against saved sample feeds: YouTube Atom, RSS 2.0 with iTunes tags, plain Atom, and malformed feeds. | P0 |
| NFR-10 | No paid third-party API is required for ingestion or embeddings. A YouTube Data API key is optional. | P0 |

---

## Suggested MVP release slices

1. **Slice 1: Foundations.** LRN-01, LRN-02, NFR-07, ADM-01 — *implemented*
   - Follow-up in the MVP: LRN-13 (password reset)
2. **Slice 2: Ingestion.** ING-01, ING-02, ING-03, ING-04, ADM-03 — *implemented*. Items are stored with `needsEmbedding = true`; ING-05 embeds them in slice 4.
3. **Slice 3: Core learning loop.** LRN-03 (keyword search), LRN-04, LRN-06, LRN-07, LRN-08 — *implemented*. Similar content on the details page (LRN-09) and the subscribed-only toggle (LRN-04, P1) come in slice 4.
4. **Slice 4: Embeddings and personalization.** ING-05, LRN-09, LRN-03 semantic search, LRN-10, LRN-11, LRN-12, ADM-02
5. **Post-MVP.** YouTube API backfill, recommendations, email verification at registration, an external identity provider through OAuth2/OIDC

---

## Decisions

| # | Decision | Notes |
| :--- | :--- | :--- |
| D1 | Content arrives through automated ingestion from YouTube, RSS and Atom sources, refreshed daily. | Admins manage the sources. They don't enter episodes by hand. |
| D2 | Content items are embedded with a self-hosted, open-source embedding model. | See ING-05. |
| D3 | The MVP uses local username and password accounts, and the platform issues its own JWTs. | Answered: "yes. this feels like a good place to start". Moving to OAuth2/OIDC is post-MVP. |
| D4 | Password reset is part of the MVP. | See LRN-13. |
| D5 | Email verification at registration is deferred until after the MVP. | Answered: "email verification can be implemented later". |
| D6 | A new source's first ingestion is not queued when another run holds the ingestion lock. | Slice 2 choice. The admin sees a message and can use Run now; queuing can be added if this proves annoying. |
| D7 | YouTube Shorts are recognised by their `/shorts/` link; "upcoming" videos are those dated in the future. | The public feed has no explicit live or premiere flag. Both filters can be turned off in config. |
| D8 | Keyword search (LRN-03) uses a MongoDB text index rather than Atlas Search. | Slice 3 choice. It runs on the local `mongo:7` image as well as Atlas, and ranks by relevance with stemming. It matches whole words, not partial ones ("kube" doesn't find "kubernetes"); Atlas Search can replace it behind the same `PodcastCatalog` port if that matters. |
| D9 | A search with no keyword lists the filtered podcasts newest first, instead of returning a validation error. | Slice 3 choice. It lets a source's name on the details page link to that source's podcasts before the source pages (LRN-10) exist. |
| D10 | The OPML import (ADM-04) parses on the server but adds sources one by one from the browser through the ADM-01 add command. | Each add fetches its feed (up to 40 s), so one batch request could time out. Per-row adds give live progress, per-row failures and retries, and identical validation. Writes are not atomic across the batch; duplicate checks make re-running safe. |
| D11 | OPML imports are capped at 100 feeds, don't trigger ingestion per source, and don't store folder names. | Answered in the OPML plan review: limit "100"; ingestion after import "no need"; folders "no". The new sources are picked up by the next daily run. |
| D12 | The ingestion log (ADM-05) records only added, updated and failed items, in its own collection that expires after 90 days by default. | Logging unchanged items would multiply the volume 10–50× and bury useful rows. Writing the log is best effort: a failed write is reported but never fails ingestion. |
| D13 | Embeddings are their own collection, made with `bge-small-en-v1.5` from `title\|description`; an item is embedded again only when that text or the model changes (ADM-06, ING-05). | Keeps item reads small and avoids edit conflicts; not re-embedding unchanged text saves CPU on every run. See `docs/semanticSearch.md`. |

---

## Open questions

1. **YouTube back catalog:** Is importing only the 15 most recent videos per channel enough at launch, or do we need a YouTube Data API key to import full history from day one?
2. **Embedding model:** Is the in-process model (`bge-small-en-v1.5`, English-focused) acceptable, or is multilingual content expected? If so, consider a model such as `multilingual-e5-small`.
3. **Ingestion frequency:** Is daily enough for every source, or should admins be able to set a refresh interval per source?
4. **Learner-suggested sources:** Should learners be able to propose a feed for an admin to approve, or are sources added by admins only?
