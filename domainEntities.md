# jLearning — Domain Entities and Data Model

This document turns the stories in `userStories.md` into:

1. **The domain model:** aggregates, entities, value objects and enums. These live in the **Core** project, with no framework dependencies.
2. **The persistence model:** the MongoDB collections (the "tables"), with their fields and indexes. These are implemented in **Infrastructure**.

It follows the Clean Architecture rules in `claude.md`. Domain types are plain Java (records or classes), and repositories are interfaces in Core. The persistence documents and MapStruct mappers live in Infrastructure.

---

## 1. Aggregates at a glance

| Aggregate (root) | Owns | Referenced by | Key stories |
| :--- | :--- | :--- | :--- |
| **User** | Credentials, roles, lockout state | Bookmark, Subscription, PasswordResetToken | LRN-01, LRN-02, LRN-13, NFR-07 |
| **PasswordResetToken** | Token hash, expiry | — | LRN-13 |
| **ContentSource** | Feed locator, ingestion settings, ingestion health | ContentItem, Subscription, IngestionRun | ADM-01, LRN-10 |
| **ContentItem** | Playback info, tags, overrides, embedding | Bookmark | LRN-03/04/08/09, ADM-02, ING-02 to ING-05 |
| **Bookmark** | User–item link | — | LRN-06, LRN-07 |
| **Subscription** | User–source link | — | LRN-11, LRN-12 |
| **IngestionRun** | Per-source results | — | ING-01, ADM-03 |

Aggregates refer to each other **only by ID**, never by object reference. Bookmark and Subscription are their own small aggregates, not lists inside User. That keeps User documents small, and lets "toggle bookmark" be a single idempotent upsert.

---

## 2. Domain model (Core)

```mermaid
classDiagram
    direction LR

    %% ───────────── Identity ─────────────
    class User {
        <<AggregateRoot>>
        +UserId id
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
        +TokenId id
        +UserId userId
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
        +SourceId id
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
        +ContentItemId id
        +SourceId sourceId
        +ExternalId externalId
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
        +Embedding embedding
        +bool needsEmbedding
        +Instant firstIngestedAt
        +Instant lastIngestedAt
        +applyFeedEntry(FeedEntry) UpsertOutcome
        +adminEdit(tags)
        +hide()
        +unhide()
        +attachEmbedding(Embedding)
        +textForEmbedding(String sourceName) String
    }

    %% ───────────── Learner activity ─────────────
    class Bookmark {
        <<AggregateRoot>>
        +BookmarkId id
        +UserId userId
        +ContentItemId contentItemId
        +Instant createdAt
    }

    class Subscription {
        <<AggregateRoot>>
        +SubscriptionId id
        +UserId userId
        +SourceId sourceId
        +Instant createdAt
    }

    %% ───────────── Ingestion ─────────────
    class IngestionRun {
        <<AggregateRoot>>
        +RunId id
        +IngestionTrigger trigger
        +UserId triggeredBy
        +SourceId scopeSourceId
        +RunStatus status
        +Instant startedAt
        +Instant finishedAt
        +RunTotals totals
        +List~SourceRunResult~ sourceResults
        +String embeddingModel
        +addSourceResult(SourceRunResult)
        +complete(Instant now)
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
    class Embedding {
        <<ValueObject>>
        +float[] vector
        +String model
        +String modelVersion
        +int dimensions
        +Instant embeddedAt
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
        +SourceId sourceId
        +String sourceName
        +SourceRunStatus status
        +int added
        +int updated
        +int skipped
        +int failed
        +int embedded
        +int embeddingFailures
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
        +ExternalId externalId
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
    ContentItem *-- Embedding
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
| `ContentItem` | `textForEmbedding` joins title, source name, tags, and the description with HTML stripped. | ING-05 |
| `ContentItem` | The item needs re-embedding when `embedding == null`, when `needsEmbedding` is set, or when `embedding.model` differs from the configured model. | ING-05 |
| `IngestionRun` | `complete()` sets the status to `SUCCEEDED` if every source succeeded or was not modified, `FAILED` if every source failed, and `PARTIALLY_FAILED` otherwise. | ING-01 |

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

    class ContentFeedProvider {
        <<interface>>
        +supports(SourceType) bool
        +fetch(ContentSource) FeedFetchResult
    }
    class EmbeddingProvider {
        <<interface>>
        +modelName() String
        +dimensions() int
        +embed(List~String~ texts) List~float[]~
    }
    class ContentSearchProvider {
        <<interface>>
        +keywordSearch(SearchPodcastsQuery) Page~ContentItem~
        +vectorSearch(float[] vector, int limit, filters) List~ContentItem~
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

    ContentFeedProvider <|.. YouTubeFeedProvider : infra
    ContentFeedProvider <|.. RssFeedProvider : infra
    ContentFeedProvider <|.. AtomFeedProvider : infra
    EmbeddingProvider <|.. TransformersOnnxEmbeddingProvider : infra (default all-MiniLM-L6-v2)
    EmbeddingProvider <|.. OllamaEmbeddingProvider : infra (alternative)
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
    content_items ||--o{ bookmarks : "contentItemId"

    users {
        ObjectId _id PK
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
        ObjectId _id PK
        ObjectId userId FK
        string tokenHash UK "SHA-256 of the token"
        date expiresAt "TTL index"
        date usedAt
        string requestIp
        date createdAt
    }

    content_sources {
        ObjectId _id PK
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
        ObjectId _id PK
        ObjectId sourceId FK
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
        array embedding "384 floats with default model"
        object embeddingMeta "model, modelVersion, dimensions, embeddedAt"
        bool needsEmbedding
        long bookmarkCount "denormalized, optional"
        date firstIngestedAt
        date lastIngestedAt
        date updatedAt
        long version
    }

    bookmarks {
        ObjectId _id PK
        ObjectId userId FK
        ObjectId contentItemId FK
        date createdAt
    }

    subscriptions {
        ObjectId _id PK
        ObjectId userId FK
        ObjectId sourceId FK
        date createdAt
    }

    ingestion_runs {
        ObjectId _id PK
        string trigger "SCHEDULED, MANUAL, SOURCE_ADDED"
        ObjectId triggeredBy FK "users._id, null when scheduled"
        ObjectId scopeSourceId FK "null means all sources"
        string status "RUNNING, SUCCEEDED, PARTIALLY_FAILED, FAILED"
        date startedAt
        date finishedAt
        object totals "sourcesProcessed, sourcesFailed, added, updated, skipped, failed"
        array sourceResults "embedded SourceRunResult list"
        string embeddingModel
    }

    shedlock {
        string _id PK "lock name, e.g. content-ingestion"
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
| `content_items` | `{ sourceActive: 1, visibility: 1, contentDate: -1 }` | compound | Recent list (LRN-04) |
| `content_items` | `{ sourceId: 1, contentDate: -1 }` | compound | Source podcast list, subscribed-only filter (LRN-10, LRN-04) |
| `content_items` | `{ needsEmbedding: 1 }` | partial (`needsEmbedding: true`) | Embedding backlog (ING-05) |
| `content_items` | Atlas Search on `title`, `descriptionText`, `sourceName`, `tags` | search | Keyword search (LRN-03) |
| `content_items` | **Atlas Vector Search** on `embedding` (`numDimensions: 384`, `similarity: cosine`), with filter fields `sourceActive`, `visibility`, `mediaType`, `sourceId` | vector | Similar content (LRN-09), semantic search (LRN-03) |
| `bookmarks` | `{ userId: 1, contentItemId: 1 }` | **unique** | Idempotent bookmark, "is bookmarked?" lookups (LRN-06) |
| `bookmarks` | `{ userId: 1, createdAt: -1 }` | compound | My bookmarks, newest first (LRN-07) |
| `subscriptions` | `{ userId: 1, sourceId: 1 }` | **unique** | Idempotent subscribe (LRN-11) |
| `subscriptions` | `{ userId: 1, createdAt: -1 }` | compound | My subscriptions (LRN-12) |
| `ingestion_runs` | `{ startedAt: -1 }` | standard | Run history (ADM-03) |
| `ingestion_runs` | `{ status: 1 }` | partial (`status: "RUNNING"`) | Detecting a run already in progress |

---

## 4. Design decisions

| # | Decision | Why |
| :--- | :--- | :--- |
| DM-1 | Bookmarks and subscriptions are separate collections, not arrays inside `users`. | Unbounded arrays make documents grow without limit, and toggles become race-prone. Separate collections with unique compound indexes make the commands idempotent upserts. |
| DM-2 | The embedding vector is stored **in `content_items`**, not in a separate collection. | Atlas Vector Search indexes a field in the same collection and can pre-filter on other fields in that document (`sourceActive`, `visibility`). A 384-float vector is about 1.5 KB per item, which is acceptable. |
| DM-3 | `sourceName`, `sourceType` and `sourceActive` are copied onto `content_items` (denormalized). | Every list view needs the source name and must leave out inactive sources. Copying them avoids a `$lookup` on every list query. Renaming, deactivating or reactivating a source runs one `updateMany` on that source's items. |
| DM-4 | `contentHash` is used for change detection. | ING-04 needs a cheap check for "did this entry change?" so a re-run reports zero updates. |
| DM-5 | `adminOverrides` lists the fields an admin has edited. | Ingestion skips those fields, so admin edits survive re-ingestion (ADM-02). |
| DM-6 | `ingestion_runs.sourceResults` are embedded in the run document. | They're bounded (one per source, about 200 in the MVP) and always read together with the run. |
| DM-7 | Expired password reset tokens are removed by a TTL index. | Cleanup happens automatically and no extra job is needed. |
| DM-8 | Items are never hard-deleted; `visibility` and the source `status` act as soft deletes. | Keeps bookmarks valid and follows the "items that drop out of a feed are kept" rule (ING-04). |
| DM-9 | `version` fields on the mutable aggregates, for optimistic locking with Spring Data `@Version`. | Prevents an admin edit and an ingestion update to the same item from overwriting each other. |
| DM-10 | Vector dimensions depend on the configured model. | Changing the model means rebuilding the vector index and running `ReembedContentItemsCommand`. `embeddingMeta.model` shows which items are stale. |

---

## 5. Example documents

**`content_sources`**
```json
{
  "_id": "6650f1...a1",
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
  "_id": "6650f2...b7",
  "sourceId": "6650f1...c3",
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
  "embedding": [0.0123, -0.0456, "… 384 values …"],
  "embeddingMeta": { "model": "sentence-transformers/all-MiniLM-L6-v2", "modelVersion": "1", "dimensions": 384, "embeddedAt": "2026-11-21T02:03:44Z" },
  "needsEmbedding": false,
  "firstIngestedAt": "2026-11-21T02:03:40Z",
  "lastIngestedAt": "2026-11-27T02:01:05Z",
  "version": 3
}
```

**`ingestion_runs`**
```json
{
  "_id": "6651aa...01",
  "trigger": "SCHEDULED",
  "triggeredBy": null,
  "scopeSourceId": null,
  "status": "PARTIALLY_FAILED",
  "startedAt": "2026-11-27T02:00:00Z",
  "finishedAt": "2026-11-27T02:04:31Z",
  "totals": { "sourcesProcessed": 3, "sourcesFailed": 1, "added": 2, "updated": 0, "skipped": 13, "failed": 0 },
  "sourceResults": [
    { "sourceId": "6650f1...a1", "sourceName": "Java Talks", "status": "SUCCEEDED", "added": 2, "updated": 0, "skipped": 13, "failed": 0, "embedded": 2, "embeddingFailures": 0, "errors": [], "durationMs": 2140 },
    { "sourceId": "6650f1...c3", "sourceName": "Software Engineering Radio", "status": "NOT_MODIFIED", "added": 0, "updated": 0, "skipped": 0, "failed": 0, "embedded": 0, "embeddingFailures": 0, "errors": [], "durationMs": 180 },
    { "sourceId": "6650f1...d9", "sourceName": "Broken Feed", "status": "FAILED", "added": 0, "updated": 0, "skipped": 0, "failed": 0, "embedded": 0, "embeddingFailures": 0, "errors": ["HTTP 404 fetching feed"], "durationMs": 950 }
  ],
  "embeddingModel": "sentence-transformers/all-MiniLM-L6-v2"
}
```
