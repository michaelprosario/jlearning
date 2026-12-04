# jLearning — Domain Entities and Data Model

This document turns the stories in `userStories.md` into:

1. **The domain model:** aggregates, entities, value objects and enums. These live in the **Core** project, with no framework dependencies.
2. **The persistence model:** the MongoDB collections (the "tables"), with their fields and indexes. These are implemented in **Infrastructure**.

It follows the Clean Architecture rules in `claude.md`. Domain types are plain Java (records or classes), and repositories are interfaces in Core. The persistence documents and MapStruct mappers live in Infrastructure.

### Domain entity design rules

| # | Rule | How it's applied |
| :--- | :--- | :--- |
| R1 | **Every domain entity uses a GUID for its identity.** | IDs are `java.util.UUID`. Foreign-key references to other entities (`userId`, `sourceId`, `contentItemId`, ...) are UUIDs too. No ObjectIds, sequences or natural keys are used as identity. |
| R2 | **Every domain entity's ID property is named `Id`.** | All entities extend a common `Entity` base type that declares `UUID Id`. |
| R3 | IDs are created in the domain, not by the database. | A core `IdGenerator` port produces the UUID when the entity is created, so the ID is known before saving. That makes commands idempotent and easy to unit test. The Infrastructure implementation uses time-ordered **UUIDv7**, which keeps index inserts sequential. UUIDv4 works too. |
| R4 | In MongoDB, `Id` is stored in the document's `_id` field. | MongoDB requires every document's primary key to be `_id`, and generates an ObjectId there if it's missing. The persistence mapping (`@Id` on `Id`) writes the GUID into `_id`, so there's exactly one key and it's a GUID. UUIDs are stored as BSON binary subtype 4, with `spring.data.mongodb.uuid-representation=standard`. |

Value objects such as `Playback`, `EmbeddingRunResult` and `SourceRunResult` are not entities, so they have no `Id`. `externalId` is the feed's own identifier for an item. It's a lookup key for de-duplication, not the item's identity.

---

## 1. Aggregates at a glance

| Aggregate (root) | Owns | Referenced by | Key stories |
| :--- | :--- | :--- | :--- |
| **User** | Credentials, roles, lockout state | Bookmark, Subscription, PasswordResetToken | LRN-01, LRN-02, LRN-13, NFR-07 |
| **PasswordResetToken** | Token hash, expiry | — | LRN-13 |
| **ContentSource** | Feed locator, ingestion settings, ingestion health | ContentItem, Subscription, IngestionRun | ADM-01, LRN-10 |
| **ContentItem** | Playback info, tags, overrides, the `needsEmbedding` flag | Bookmark, ContentItemEmbedding | LRN-03/04/08/09, ADM-02, ING-02 to ING-05 |
| **ContentItemEmbedding** | One vector per item per model | — | ING-05, ADM-06 (see `docs/semanticSearch.md`) |
| **Bookmark** | User–item link | — | LRN-06, LRN-07 |
| **Subscription** | User–source link | — | LRN-11, LRN-12 |
| **IngestionRun** | Per-source results | IngestionLogEntry | ING-01, ADM-03 |
| *IngestionLogEntry* | Nothing (write-once record, not an aggregate) | — | ADM-05 |

Aggregates refer to each other **only by ID**, never by object reference. Bookmark and Subscription are their own small aggregates, not lists inside User. That keeps User documents small, and lets "toggle bookmark" be a single idempotent upsert.

---

## 2. Domain model (Core)

```mermaid
classDiagram
    direction LR

    %% ───────────── Base type ─────────────
    class Entity {
        <<abstract>>
        +UUID Id
    }
    Entity <|-- User
    Entity <|-- PasswordResetToken
    Entity <|-- ContentSource
    Entity <|-- ContentItem
    Entity <|-- Bookmark
    Entity <|-- Subscription
    Entity <|-- IngestionRun

    %% ───────────── Identity ─────────────
    class User {
        <<AggregateRoot>>
        +UUID Id
        +Username username
        +EmailAddress email
        +PasswordHash passwordHash
        +Set~Role~ roles
        +UserStatus status
        +int failedLoginCount
        +Instant lockedUntil
        +Instant createdAt
        +Instant passwordChangedAt
        +recordFailedLogin(Instant now)
        +recordSuccessfulLogin()
        +isLocked(Instant now) bool
        +changePassword(PasswordHash)
    }

    class PasswordResetToken {
        <<AggregateRoot>>
        +UUID Id
        +UUID userId
        +String tokenHash
        +Instant expiresAt
        +Instant usedAt
        +Instant createdAt
        +isUsable(Instant now) bool
        +markUsed(Instant now)
    }

    %% ───────────── Catalog ─────────────
    class ContentSource {
        <<AggregateRoot>>
        +UUID Id
        +String name
        +String description
        +SourceType type
        +FeedLocator feedLocator
        +SourceStatus status
        +bool ingestionEnabled
        +IngestionHealth health
        +HttpCacheHints cacheHints
        +long itemCount
        +Instant createdAt
        +Instant updatedAt
        +deactivate()
        +reactivate()
        +setIngestionEnabled(bool)
        +recordIngestionResult(SourceRunResult)
        +isIngestible() bool
    }

    class ContentItem {
        <<AggregateRoot>>
        +UUID Id
        +UUID sourceId
        +String externalId
        +String title
        +String description
        +Instant contentDate
        +MediaType mediaType
        +Playback playback
        +String originalUrl
        +String thumbnailUrl
        +Duration duration
        +Set~String~ tags
        +ItemVisibility visibility
        +Set~OverridableField~ adminOverrides
        +String contentHash
        +bool needsEmbedding
        +Instant firstIngestedAt
        +Instant lastIngestedAt
        +applyFeedEntry(FeedEntry) UpsertOutcome
        +adminEdit(tags)
        +hide()
        +unhide()
    }
    class ContentItemEmbedding {
        <<AggregateRoot>>
        +UUID Id
        +UUID contentItemId
        +UUID sourceId
        +String model
        +int dimensions
        +String textHash
        +float[] vector
        +Instant embeddedAt
        +create(ContentItem, EmbeddingText, model, vector)$
        +isCurrentFor(EmbeddingText, model) bool
    }

    %% ───────────── Learner activity ─────────────
    class Bookmark {
        <<AggregateRoot>>
        +UUID Id
        +UUID userId
        +UUID contentItemId
        +Instant createdAt
    }

    class Subscription {
        <<AggregateRoot>>
        +UUID Id
        +UUID userId
        +UUID sourceId
        +Instant createdAt
    }

    %% ───────────── Ingestion ─────────────
    class IngestionRun {
        <<AggregateRoot>>
        +UUID Id
        +IngestionTrigger trigger
        +UUID triggeredBy
        +UUID scopeSourceId
        +String scopeSourceName
        +RunStatus status
        +Instant startedAt
        +Instant finishedAt
        +RunTotals totals
        +List~SourceRunResult~ sourceResults
        +String failureReason
        +EmbeddingRunResult embedding
        +addSourceResult(SourceRunResult)
        +recordEmbedding(EmbeddingRunResult)
        +complete(Instant now)
        +abort(String reason, Instant now)
    }

    %% ───────────── Value objects ─────────────
    class FeedLocator {
        <<ValueObject>>
        +String value
        +String resolvedFeedUrl
    }
    class Playback {
        <<ValueObject>>
        +PlaybackKind kind
        +String youtubeVideoId
        +String embedUrl
        +String enclosureUrl
        +String mimeType
        +long lengthBytes
    }
    class EmbeddingText {
        <<ValueObject>>
        +String text "title + '|' + descriptionText"
        +String hash
    }
    class EmbeddingRunResult {
        <<ValueObject>>
        +String model
        +int checked
        +int embedded
        +int alreadyEmbedded
        +int failed
        +long durationMs
        +EmbeddingSkipReason skippedReason
    }
    class IngestionHealth {
        <<ValueObject>>
        +Instant lastRunAt
        +Instant lastSuccessAt
        +LastResult lastResult
        +String lastError
        +int consecutiveFailures
        +isUnhealthy() bool
    }
    class HttpCacheHints {
        <<ValueObject>>
        +String etag
        +String lastModified
    }
    class SourceRunResult {
        <<ValueObject>>
        +UUID sourceId
        +String sourceName
        +SourceRunStatus status
        +int added
        +int updated
        +int skipped
        +int failed
        +List~String~ errors
        +long durationMs
    }
    class RunTotals {
        <<ValueObject>>
        +int sourcesProcessed
        +int sourcesFailed
        +int added
        +int updated
        +int skipped
        +int failed
    }
    class FeedEntry {
        <<ValueObject>>
        +String externalId
        +String title
        +String description
        +Instant publishedAt
        +Playback playback
        +String originalUrl
        +String thumbnailUrl
        +Duration duration
        +Set~String~ tags
    }

    %% ───────────── Enums ─────────────
    class Role {
        <<enumeration>>
        LEARNER
        ADMIN
    }
    class UserStatus {
        <<enumeration>>
        ACTIVE
        DISABLED
    }
    class SourceType {
        <<enumeration>>
        YOUTUBE_CHANNEL
        YOUTUBE_PLAYLIST
        RSS
        ATOM
    }
    class SourceStatus {
        <<enumeration>>
        ACTIVE
        INACTIVE
    }
    class MediaType {
        <<enumeration>>
        VIDEO
        AUDIO
        NONE
    }
    class PlaybackKind {
        <<enumeration>>
        YOUTUBE_EMBED
        ENCLOSURE
        LINK_ONLY
    }
    class ItemVisibility {
        <<enumeration>>
        VISIBLE
        HIDDEN
    }
    class OverridableField {
        <<enumeration>>
        TAGS
    }
    class IngestionTrigger {
        <<enumeration>>
        SCHEDULED
        MANUAL
        SOURCE_ADDED
    }
    class RunStatus {
        <<enumeration>>
        RUNNING
        SUCCEEDED
        PARTIALLY_FAILED
        FAILED
    }
    class SourceRunStatus {
        <<enumeration>>
        SUCCEEDED
        NOT_MODIFIED
        FAILED
    }

    %% ───────────── Relationships (by ID) ─────────────
    User "1" <-- "0..*" PasswordResetToken : userId
    User "1" <-- "0..*" Bookmark : userId
    User "1" <-- "0..*" Subscription : userId
    ContentItem "1" <-- "0..*" Bookmark : contentItemId
    ContentSource "1" <-- "0..*" Subscription : sourceId
    ContentSource "1" <-- "0..*" ContentItem : sourceId
    ContentSource "1" <-- "0..*" IngestionRun : scopeSourceId (optional)

    ContentSource *-- FeedLocator
    ContentSource *-- IngestionHealth
    ContentSource *-- HttpCacheHints
    ContentItem *-- Playback
    ContentItem "1" <-- "0..*" ContentItemEmbedding : contentItemId
    IngestionRun *-- EmbeddingRunResult
    IngestionRun *-- RunTotals
    IngestionRun *-- "0..*" SourceRunResult
    FeedEntry *-- Playback
```

### Domain rules carried by the entities

| Entity | Rule | Story |
| :--- | :--- | :--- |
| `User` | Locked for 15 minutes after 5 failed logins in a row. `isLocked(now)` checks `lockedUntil`. | LRN-02 |
| `User` | `changePassword` sets `passwordChangedAt`. JWTs issued before that time are rejected, which is how sessions are invalidated after a reset. | LRN-13 |
| `PasswordResetToken` | Only a hash of the token is stored. It's usable only if `usedAt` is null and `now < expiresAt` (30 minutes). It's single use. | LRN-13 |
| `ContentSource` | `isIngestible()` means `status == ACTIVE` and `ingestionEnabled`. | ING-01 |
| `ContentSource` | `recordIngestionResult` updates `health`. Three failures in a row make the source unhealthy. | ADM-03 |
| `ContentSource` | The `feedLocator` format must match `type` (a channel ID `UC…`, a playlist ID, or an http(s) URL). | ADM-01 |
| `ContentItem` | `applyFeedEntry` compares `contentHash` (a hash of title, description, date and playback). If nothing changed, it returns `SKIPPED`. If something changed, it updates the fields that aren't in `adminOverrides` and sets `needsEmbedding = true`. | ING-04 |
| `ContentItem` | Re-ingestion never changes `visibility`. Hidden items stay hidden. | ADM-02, ING-04 |
| `ContentItem` | `mediaType` comes from `playback`: a YouTube embed is `VIDEO`; an enclosure with an `audio/*` or `video/*` MIME type is `AUDIO` or `VIDEO`; anything else is `NONE` (link only). | ING-03, LRN-08 |
| `EmbeddingText` | The embedded text is `title + "\|" + descriptionText` (description with HTML stripped), both trimmed. | ING-05 |
| `ContentItemEmbedding` | An item is **not embedded again** while it has an embedding for the configured model made from the same text (`textHash`). A changed title or description, or a new model, gets a new embedding; changes to other fields don't. | ING-05, ADM-06 |
| `ContentItem` | `needsEmbedding` is the embedding backlog. It's set on add, on change and on admin tag edits, and cleared (only if `contentHash` is unchanged) after the embedding is stored. | ING-05 |
| `IngestionRun` | The embedding phase's result is recorded on the run but never changes its status. | ING-05 |
| `IngestionRun` | `complete()` sets the status to `SUCCEEDED` if every source succeeded or was not modified, `FAILED` if every source failed, and `PARTIALLY_FAILED` otherwise. | ING-01 |
| `IngestionRun` | When a run takes the ingestion lock, any run still marked `RUNNING` came from a process that stopped, so it is closed as `FAILED` with an "interrupted" reason. | ING-01, ADM-03 |

### Core ports (interfaces defined in Core, implemented in Infrastructure)

```mermaid
classDiagram
    direction TB
    class UserRepository {
        <<interface>>
    }
    class PasswordResetTokenRepository {
        <<interface>>
    }
    class ContentSourceRepository {
        <<interface>>
    }
    class ContentItemRepository {
        <<interface>>
    }
    class BookmarkRepository {
        <<interface>>
    }
    class SubscriptionRepository {
        <<interface>>
    }
    class IngestionRunRepository {
        <<interface>>
    }
    class IngestionLogRepository {
        <<interface>>
        +appendAll(List~IngestionLogEntry~)
        +search(IngestionLogFilter, PageRequest) Page~IngestionLogEntry~
        +existsForRun(UUID) bool
    }

    class ContentFeedProvider {
        <<interface>>
        +supports(SourceType) bool
        +fetch(ContentSource) FeedFetchResult
    }
    class EmbeddingProvider {
        <<interface>>
        +isEnabled() bool
        +model() String
        +dimensions() int
        +embedDocuments(List~String~ texts) List~float[]~
        +embedQuery(String query) float[]
    }
    class ContentItemEmbeddingRepository {
        <<interface>>
        +findByContentItemIds(ids, model) Map
        +upsert(ContentItemEmbedding)
        +countByModel(model) long
    }
    class VectorSearch {
        <<interface>>
        +nearest(float[] vector, model, limit, VectorFilter) List~VectorMatch~
        +indexStatus() VectorIndexStatus
    }
    class EmbeddingLock {
        <<interface>>
    }
    class PasswordHasher {
        <<interface>>
    }
    class TokenIssuer {
        <<interface>>
    }
    class EmailProvider {
        <<interface>>
    }
    class IngestionLock {
        <<interface>>
    }
    class Clock {
        <<interface>>
    }
    class IdGenerator {
        <<interface>>
        +newId() UUID
    }
    IdGenerator <|.. UuidV7IdGenerator : infra

    ContentFeedProvider <|.. YouTubeFeedProvider : infra
    ContentFeedProvider <|.. RssFeedProvider : infra
    ContentFeedProvider <|.. AtomFeedProvider : infra
    EmbeddingProvider <|.. OnnxBgeEmbeddingProvider : infra (bge-small-en-v1.5, in-process)
    ContentItemEmbeddingRepository <|.. MongoContentItemEmbeddingRepository : infra
    VectorSearch <|.. AtlasVectorSearch : infra (default)
    VectorSearch <|.. ExactVectorSearch : infra (plain MongoDB)
    EmbeddingLock <|.. ShedLockEmbeddingLock : infra
    IngestionLock <|.. ShedLockIngestionLock : infra
```

---

## 3. Persistence model (MongoDB collections)

```mermaid
erDiagram
    users ||--o{ password_reset_tokens : "userId"
    users ||--o{ bookmarks : "userId"
    users ||--o{ subscriptions : "userId"
    content_sources ||--o{ content_items : "sourceId"
    content_sources ||--o{ subscriptions : "sourceId"
    content_sources ||--o{ ingestion_runs : "sourceResults.sourceId"
    ingestion_runs ||--o{ ingestion_log_entries : "runId"
    content_items ||--o{ bookmarks : "contentItemId"

    users {
        uuid Id PK "stored in _id"
        string username UK "stored lowercase"
        string email UK "stored lowercase"
        string passwordHash "BCrypt or Argon2"
        array roles "LEARNER, ADMIN"
        string status "ACTIVE, DISABLED"
        int failedLoginCount
        date lockedUntil
        date passwordChangedAt "JWTs issued earlier are rejected"
        date createdAt
        date updatedAt
        long version "optimistic lock"
    }

    password_reset_tokens {
        uuid Id PK "stored in _id"
        uuid userId FK
        string tokenHash UK "SHA-256 of the token"
        date expiresAt "TTL index"
        date usedAt
        string requestIp
        date createdAt
    }

    content_sources {
        uuid Id PK "stored in _id"
        string name UK
        string nameLower "for case-insensitive uniqueness"
        string description
        string type "YOUTUBE_CHANNEL, YOUTUBE_PLAYLIST, RSS, ATOM"
        string feedLocator UK "normalized"
        string resolvedFeedUrl
        string status "ACTIVE, INACTIVE"
        bool ingestionEnabled
        object health "lastRunAt, lastSuccessAt, lastResult, lastError, consecutiveFailures"
        object cacheHints "etag, lastModified"
        long itemCount "denormalized"
        date createdAt
        date updatedAt
        long version
    }

    content_items {
        uuid Id PK "stored in _id"
        uuid sourceId FK
        string externalId "unique with sourceId"
        string sourceName "denormalized for lists"
        string sourceType "denormalized"
        bool sourceActive "denormalized, flipped on deactivate"
        string title
        string description "sanitized HTML"
        string descriptionText "plain text, for search"
        date contentDate
        string mediaType "VIDEO, AUDIO, NONE"
        object playback "kind, youtubeVideoId, embedUrl, enclosureUrl, mimeType, lengthBytes"
        string originalUrl
        string thumbnailUrl
        int durationSeconds
        array tags
        string visibility "VISIBLE, HIDDEN"
        array adminOverrides "TAGS"
        string contentHash "change detection"
        bool needsEmbedding "embedding backlog"
        long bookmarkCount "denormalized, optional"
        date firstIngestedAt
        date lastIngestedAt
        date updatedAt
        long version
    }

    content_item_embeddings {
        uuid Id PK "stored in _id"
        uuid contentItemId FK "content_items.Id"
        uuid sourceId FK "vector filter field"
        string model "e.g. BAAI/bge-small-en-v1.5@5c38ec7; vector filter field"
        int dimensions "384"
        string textHash "SHA-256 of title|description"
        array vector "384 doubles, L2-normalised"
        date embeddedAt
    }

    bookmarks {
        uuid Id PK "stored in _id"
        uuid userId FK
        uuid contentItemId FK
        date createdAt
    }

    subscriptions {
        uuid Id PK "stored in _id"
        uuid userId FK
        uuid sourceId FK
        date createdAt
    }

    ingestion_runs {
        uuid Id PK "stored in _id"
        string trigger "SCHEDULED, MANUAL, SOURCE_ADDED"
        uuid triggeredBy FK "users.Id, null when scheduled"
        uuid scopeSourceId FK "null means all sources"
        string scopeSourceName "denormalized for the run history"
        string status "RUNNING, SUCCEEDED, PARTIALLY_FAILED, FAILED"
        date startedAt
        date finishedAt
        object totals "sourcesProcessed, sourcesFailed, added, updated, skipped, failed"
        array sourceResults "embedded SourceRunResult list"
        string failureReason "set when the run stopped early"
        object embedding "EmbeddingRunResult of the embedding phase"
    }

    ingestion_log_entries {
        uuid Id PK "stored in _id"
        uuid runId FK "ingestion_runs.Id"
        string trigger "copied from the run"
        string runScope "SINGLE_SOURCE, ALL_SOURCES"
        uuid sourceId FK "content_sources.Id"
        string sourceName "as it was at the time"
        uuid contentItemId FK "null for source failures and unsaved items"
        string externalId "null when the feed gave none"
        string itemTitle
        string outcome "ADDED, UPDATED, ITEM_FAILED, SOURCE_FAILED"
        string failureStage "FETCH, PARSE, SAVE, SAVE_CONFLICT, EMBED, UNEXPECTED; failures only"
        string reason "failures only, one line, at most 500 characters"
        date occurredAt "TTL field"
    }

    shedlock {
        string _id PK "ShedLock library table, not a domain entity"
        date lockUntil
        date lockedAt
        string lockedBy
    }
```

### Indexes

| Collection | Index | Type | Supports |
| :--- | :--- | :--- | :--- |
| `users` | `{ username: 1 }` | unique | Login, registration uniqueness (LRN-01, LRN-02) |
| `users` | `{ email: 1 }` | unique | Registration, password reset lookup (LRN-13) |
| `password_reset_tokens` | `{ tokenHash: 1 }` | unique | Reset link lookup |
| `password_reset_tokens` | `{ expiresAt: 1 }` | TTL (`expireAfterSeconds: 0`) | Expired tokens are cleaned up automatically |
| `password_reset_tokens` | `{ userId: 1, createdAt: -1 }` | standard | Rate limiting, and invalidating older tokens |
| `content_sources` | `{ nameLower: 1 }` | unique | Name uniqueness (ADM-01) |
| `content_sources` | `{ feedLocator: 1 }` | unique | Same feed can't be registered twice (ADM-01) |
| `content_sources` | `{ status: 1, ingestionEnabled: 1 }` | standard | Choosing which sources to ingest (ING-01) |
| `content_sources` | Atlas Search on `name`, `description` | search | Source search (LRN-10) |
| `content_items` | `{ sourceId: 1, externalId: 1 }` | **unique** | Idempotent upsert (ING-04) |
| `content_items` | `{ sourceActive: 1, visibility: 1, contentDate: -1 }` (`ix_content_items_listing`) | compound | Recent list (LRN-04) |
| `content_items` | `{ sourceId: 1, contentDate: -1 }` | compound | Source podcast list, subscribed-only filter (LRN-10, LRN-04) |
| `content_items` | `{ needsEmbedding: 1 }` | partial (`needsEmbedding: true`) | Embedding backlog (ING-05) |
| `content_items` | Text index `ix_content_items_text` on `title` (weight 10), `tags` (5), `sourceName` (3), `descriptionText` (1) | text | Keyword search (LRN-03). Used instead of Atlas Search so it also runs on plain MongoDB (decision D8) |
| `content_item_embeddings` | `ux_content_item_embeddings_item_model` on `{ contentItemId: 1, model: 1 }` | **unique** | One embedding per item per model (ING-05) |
| `content_item_embeddings` | **Atlas Vector Search** `vx_content_item_embeddings` on `vector` (`numDimensions: 384`, `similarity: cosine`), with filter fields `model`, `sourceId`. Created at startup in `atlas` search mode. | vector | Semantic search (ADM-06, later LRN-03 and LRN-09). Visibility and source status are checked by joining back to `content_items`. |
| `bookmarks` | `{ userId: 1, contentItemId: 1 }` | **unique** | Idempotent bookmark, "is bookmarked?" lookups (LRN-06) |
| `bookmarks` | `{ userId: 1, createdAt: -1 }` | compound | My bookmarks, newest first (LRN-07) |
| `subscriptions` | `{ userId: 1, sourceId: 1 }` | **unique** | Idempotent subscribe (LRN-11) |
| `subscriptions` | `{ userId: 1, createdAt: -1 }` | compound | My subscriptions (LRN-12) |
| `ingestion_runs` | `{ startedAt: -1 }` | standard | Run history (ADM-03) |
| `ingestion_runs` | `{ status: 1 }` | partial (`status: "RUNNING"`) | Detecting a run already in progress |
| `ingestion_log_entries` | `{ runId: 1, occurredAt: -1 }` | compound | Run detail item log (ADM-05) |
| `ingestion_log_entries` | `{ sourceId: 1, occurredAt: -1 }` | compound | Log filtered by source (ADM-05) |
| `ingestion_log_entries` | `{ outcome: 1, occurredAt: -1 }` | compound | Failures across all runs (ADM-05) |
| `ingestion_log_entries` | `{ occurredAt: -1 }` | TTL (`jlearning.ingestion.log.retention`, default 90 days) | Newest-first log, and expiry (DM-12) |

---

## 4. Design decisions

| # | Decision | Why |
| :--- | :--- | :--- |
| DM-1 | Bookmarks and subscriptions are separate collections, not arrays inside `users`. | Unbounded arrays make documents grow without limit, and toggles become race-prone. Separate collections with unique compound indexes make the commands idempotent upserts. |
| DM-2 | Embeddings are stored in **their own collection**, `content_item_embeddings`, linked by `contentItemId` (changed from the first design, which kept the vector inside `content_items`). | Item documents, read by every list and search, stay about 3 KB smaller. Writing an embedding never touches the item's `version`, so it can't conflict with edits. Keying by `(contentItemId, model)` lets a new model's vectors sit beside the old ones. Search pre-filters on `model`/`sourceId` and joins back to `content_items` for visibility, so nothing about visibility is copied. See `docs/semanticSearch.md` §4.1. |
| DM-3 | `sourceName`, `sourceType` and `sourceActive` are copied onto `content_items` (denormalized). | Every list view needs the source name and must leave out inactive sources. Copying them avoids a `$lookup` on every list query. Renaming, deactivating or reactivating a source runs one `updateMany` on that source's items. |
| DM-4 | `contentHash` is used for change detection. | ING-04 needs a cheap check for "did this entry change?" so a re-run reports zero updates. |
| DM-5 | `adminOverrides` lists the fields an admin has edited. | Ingestion skips those fields, so admin edits survive re-ingestion (ADM-02). |
| DM-6 | `ingestion_runs.sourceResults` are embedded in the run document. | They're bounded (one per source, about 200 in the MVP) and always read together with the run. |
| DM-7 | Expired password reset tokens are removed by a TTL index. | Cleanup happens automatically and no extra job is needed. |
| DM-8 | Items are never hard-deleted; `visibility` and the source `status` act as soft deletes. | Keeps bookmarks valid and follows the "items that drop out of a feed are kept" rule (ING-04). |
| DM-9 | `version` fields on the mutable aggregates, for optimistic locking with Spring Data `@Version`. | Prevents an admin edit and an ingestion update to the same item from overwriting each other. |
| DM-10 | Vector dimensions depend on the configured model. | Changing the model (or its revision, which is part of `model`) means dropping the vector index (recreated at startup; startup fails on a dimension mismatch) and running **Populate embeddings → Every item** or `ingest embed --all`. |
| DM-11 | GUIDs (UUIDv7) are used for all entity IDs, generated in the domain (rules R1 to R4). | IDs don't depend on the database. They can be created before saving, which makes retried commands idempotent. Time-ordered UUIDv7 avoids the random index writes of UUIDv4. |
| DM-12 | The ingestion log (ADM-05) is its own collection, `ingestion_log_entries`, not embedded in `ingestion_runs`, and expires through a TTL index. | Unlike source results, item entries are unbounded (a back-catalogue import can add thousands), so they are paged and indexed on their own. Only added, updated and failed items are logged; unchanged items stay as counts on the run. Changing the retention updates the index with `collMod` at startup. See `docs/contentIngestionLogging.md`. |

---

## 5. Example documents

UUIDs are shown as strings for readability. In MongoDB they're stored as BSON binary subtype 4 in `_id` (rule R4), which `mongosh` displays as `UUID("…")`.

**`content_sources`**
```json
{
  "_id": "0193a1c2-7e4b-7c10-9a1e-3f2b8d6c1a01",
  "name": "Java Talks",
  "nameLower": "java talks",
  "description": "Conference talks about the JVM",
  "type": "YOUTUBE_CHANNEL",
  "feedLocator": "UCxxxxxxxxxxxxxxxxxxxxxx",
  "resolvedFeedUrl": "https://www.youtube.com/feeds/videos.xml?channel_id=UCxxxxxxxxxxxxxxxxxxxxxx",
  "status": "ACTIVE",
  "ingestionEnabled": true,
  "health": { "lastRunAt": "2026-11-27T02:00:12Z", "lastSuccessAt": "2026-11-27T02:00:12Z", "lastResult": "SUCCEEDED", "lastError": null, "consecutiveFailures": 0 },
  "cacheHints": { "etag": "\"abc123\"", "lastModified": null },
  "itemCount": 42,
  "version": 7
}
```

**`content_items`** (an RSS audio episode)
```json
{
  "_id": "0193a1c3-0f5a-7d22-8b3c-5e6f7a8b9b07",
  "sourceId": "0193a1c2-7e4b-7c10-9a1e-3f2b8d6c1c03",
  "externalId": "urn:uuid:4b1f...",
  "sourceName": "Software Engineering Radio",
  "sourceType": "RSS",
  "sourceActive": true,
  "title": "Episode 600: Clean Architecture in Practice",
  "description": "<p>We discuss ...</p>",
  "descriptionText": "We discuss ...",
  "contentDate": "2026-11-20T10:00:00Z",
  "mediaType": "AUDIO",
  "playback": { "kind": "ENCLOSURE", "enclosureUrl": "https://cdn.example.com/ep600.mp3", "mimeType": "audio/mpeg", "lengthBytes": 58212345 },
  "originalUrl": "https://example.com/episodes/600",
  "durationSeconds": 3540,
  "tags": ["architecture", "clean-architecture", "java"],
  "visibility": "VISIBLE",
  "adminOverrides": [],
  "contentHash": "sha256:9f2c...",
  "needsEmbedding": false,
  "firstIngestedAt": "2026-11-21T02:03:40Z",
  "lastIngestedAt": "2026-11-27T02:01:05Z",
  "version": 3
}
```

**`ingestion_runs`**
```json
{
  "_id": "0193a6f0-2a00-7e31-a4d2-1c2b3d4e5f01",
  "trigger": "SCHEDULED",
  "triggeredBy": null,
  "scopeSourceId": null,
  "status": "PARTIALLY_FAILED",
  "startedAt": "2026-11-27T02:00:00Z",
  "finishedAt": "2026-11-27T02:04:31Z",
  "totals": { "sourcesProcessed": 3, "sourcesFailed": 1, "added": 2, "updated": 0, "skipped": 13, "failed": 0 },
  "sourceResults": [
    { "sourceId": "0193a1c2-7e4b-7c10-9a1e-3f2b8d6c1a01", "sourceName": "Java Talks", "status": "SUCCEEDED", "added": 2, "updated": 0, "skipped": 13, "failed": 0, "errors": [], "durationMs": 2140 },
    { "sourceId": "0193a1c2-7e4b-7c10-9a1e-3f2b8d6c1c03", "sourceName": "Software Engineering Radio", "status": "NOT_MODIFIED", "added": 0, "updated": 0, "skipped": 0, "failed": 0, "errors": [], "durationMs": 180 },
    { "sourceId": "0193a1c2-7e4b-7c10-9a1e-3f2b8d6c1d09", "sourceName": "Broken Feed", "status": "FAILED", "added": 0, "updated": 0, "skipped": 0, "failed": 0, "errors": ["HTTP 404 fetching feed"], "durationMs": 950 }
  ],
  "embedding": { "model": "BAAI/bge-small-en-v1.5@5c38ec7", "checked": 2, "embedded": 2, "alreadyEmbedded": 0, "failed": 0, "durationMs": 310, "skippedReason": null }
}
```
