# jLearning: Content item embeddings and semantic search (technical plan)

**Story:** ADM-06 (new), implements ING-05 and enables LRN-03 (semantic) and LRN-09 · **Area:** Admin → Search, Ingestion · **Status:** Implemented (§14 lists what changed from the plan and how it was verified)

## 1. Summary

Content items get **embedding records**: one 384-dimension vector per item, made by the open-source model **`BAAI/bge-small-en-v1.5`** from the text `title + "|" + description`. Embeddings live in a new `content_item_embeddings` collection. Each record links to its item by `contentItemId`.

Embeddings are created in three ways, all through one core service (`ContentEmbedder`):

1. **During every ingestion run.** After the sources are ingested, the run checks each pending content item. It embeds the items that have no current embedding and skips the ones that already have one (§6).
2. **By an admin, on demand.** A **Populate embeddings** button runs the same service in the background. It can process the pending backlog or check every item (§7).
3. **From the ingestion console:** `java -jar jlearning-ingest.jar embed [--all]` (§8.3).

Admins test the result on a new **Semantic search** page (`/admin/semantic-search`). It shows embedding coverage, the populate button, and a search box that returns the nearest items with their similarity scores (§7, §9).

The model runs **in-process** with ONNX Runtime and is **baked into the Docker image**, as `deploymentTechPlan.md` §10 already decided. Vector search uses **MongoDB Atlas Vector Search**. Local development switches to the `mongodb/mongodb-atlas-local` image so the same query path runs everywhere (§10).

---

## 2. Requirements → design

| # | Requirement | How it is met |
| :--- | :--- | :--- |
| R1 | Link an embedding to a content item | New `ContentItemEmbedding` entity in its own collection. It holds `contentItemId` (FK), `model` and the vector, with a unique index on `(contentItemId, model)` (§4, §5). |
| R2 | Use `bge-small-en-v1.5` | `OnnxBgeEmbeddingProvider` (infrastructure) implements the core `EmbeddingProvider` port. It uses CLS pooling and L2 normalisation, as the model card specifies (§8.1). |
| R3 | Embed `title + '\|' + description` | `EmbeddingText.of(item)` in core builds exactly `title.strip() + "\|" + descriptionText.strip()`, using the HTML-stripped description. It is unit tested (§4.2). |
| R4 | Don't embed again if the item already has an embedding | Before calling the model, `ContentEmbedder` looks up existing records for the batch. If a record exists for the configured model with the same `textHash`, the item is **skipped** and costs no model call (§6.2). See decision D1 for edited items. |
| R5 | Check each content item for an embedding during ingestion | `IngestionRunner.execute` gains an **embedding phase** after the source loop. It checks every item flagged `needsEmbedding`: new, changed and previously failed items, plus existing items that were never embedded. Results are recorded on the run (§6). |
| R6 | Deployable | Model baked into the image with a pinned revision and checksum, glibc runtime base, memory raised to 2 GB, vector index created at startup, feature flag, additive and rollback-safe data change (§10). |
| R7 | Admin can test semantic search | `SemanticSearchQuery` + `POST /api/v1/admin/semantic-search/query` + Angular page with scores (§7, §9). |
| R8 | Admin can populate embeddings | `PopulateEmbeddingsCommand` (background) + `POST /api/v1/admin/embeddings/populate` + status endpoint (§7). |

---

## 3. User story

### ADM-06: Populate embeddings and test semantic search · P1
**As an** admin
**I want to** create embedding records for content items and try semantic searches against them
**So that** I can confirm that semantic similarity search works before learners depend on it.

**Acceptance criteria**
- Each content item gets at most one embedding per model. The embedding is made with `bge-small-en-v1.5` from `title|description`.
- Every ingestion run embeds the new and changed items it finds, and any item still missing an embedding. Items that already have a current embedding are not embedded again.
- If embedding fails, the item is still saved and shown. It is retried on the next run or populate, and the failure is counted on the run and logged in the ingestion log with stage `EMBED`.
- On **Admin → Semantic search** I can see: the model, the number of items embedded and still pending, the vector index status, and whether a populate is running.
- I can press **Populate embeddings** to embed pending items, or every missing item, in the background.
- I can type a query and see up to 50 matching items, ranked by similarity, with each score. I can filter by source and choose whether to include hidden items.
- If embeddings are disabled or the model isn't loaded, the page says so and search returns a clear error, not a server error.

**Implied operations:** `PopulateEmbeddingsCommand { scope: PENDING | ALL }`, `GetEmbeddingStatusQuery {}`, `SemanticSearchQuery { query, limit, sourceId?, includeHidden }`

---

## 4. Domain model (Core)

### 4.1 New: `ContentItemEmbedding` (aggregate root, `core/embedding/domain`)

```text
ContentItemEmbedding
  UUID     Id              (rule R1/R3: GUID from IdGenerator)
  UUID     contentItemId   FK → content_items.Id
  UUID     sourceId        copied from the item (never changes), for filtered vector search
  String   model           "BAAI/bge-small-en-v1.5@<revision>"
  int      dimensions      384
  String   textHash        SHA-256 of the embedded text (Hashes.sha256Hex)
  float[]  vector          L2-normalised
  Instant  embeddedAt

  static create(id, item, EmbeddingText text, model, vector, now)   // checks vector length == dimensions
  boolean isCurrentFor(EmbeddingText text, String model)              // model equal && textHash equal
```

**Why a separate collection instead of a field on `content_items`** (`domainEntities.md` §2 planned it inline. This plan changes that):

- The requirement asks for embedding **records linked** to items.
- A 384-float vector adds about 3 KB to every item document. Every learner list, keyword search and bookmark page reads item documents. Keeping vectors out keeps those reads small without needing a projection everywhere.
- Writing an embedding doesn't change the item's optimistic-lock `version`. Embedding therefore never conflicts with an admin edit or a concurrent ingestion save.
- Keying records by `(contentItemId, model)` lets a future model change build new vectors beside the old ones and switch over cleanly.

Cost: a search needs a `$lookup` back to `content_items` (§8.2), and an embedding write is a second write. Both are cheap at this catalogue size.

### 4.2 New: `EmbeddingText` (value object)

```java
public record EmbeddingText(String text, String hash) {
    public static EmbeddingText of(ContentItem item) {
        String title = item.getTitle().strip();
        String description = item.getDescriptionText() == null ? "" : item.getDescriptionText().strip();
        String text = title + "|" + description;
        return new EmbeddingText(text, Hashes.sha256Hex(text));
    }
}
```

- `descriptionText` is the description with HTML already stripped by ingestion. Raw HTML would waste tokens on markup.
- The text is not truncated in core. The tokenizer truncates at the model's 512-token limit (§8.1), so the title, which comes first, is always embedded.
- This replaces the text rule in ING-05 ("title, source name, tags, description"). Update `userStories.md` and `domainEntities.md` to match.

### 4.3 `ContentItem`: no new fields

`needsEmbedding` stays on the item as the **backlog flag**. It is already set by `fromFeedEntry`, `applyFeedEntry` (when the content hash changes) and `overrideTags`, and it has the partial index `ix_content_items_needs_embedding`. Nothing clears it yet, so every item stored today is already in the backlog. That gives us the initial backfill without extra work.

The flag is cleared through a targeted repository update, `markEmbedded(itemId, contentHash)` (§5.2), not through `save`. The update only clears the flag if the item's `contentHash` hasn't changed since it was read. If ingestion changes the item in the meantime, the flag stays set and the item is embedded again on the next run.

### 4.4 Ingestion additions

- `FailureStage.EMBED`: an item stage, added to `ITEM_STAGES`.
- `EmbeddingRunResult` (value object on `IngestionRun`): `model, checked, embedded, alreadyEmbedded, failed, durationMs, skippedReason`. `skippedReason` is one of `DISABLED`, `CANCELLED`, `LOCK_HELD`, `ERROR` (the pass hit an unexpected error, e.g. the database was unreachable) or null. `IngestionRun.recordEmbedding(result)`. The run status still depends **only** on the sources: embedding failures never turn a run `FAILED`. The run history shows them in their own column.
- `IngestionLogEntry.itemFailed(...)` overload that takes `sourceId` and `sourceName` instead of a `ContentSource`. The embedding phase works from items, not sources.

---

## 5. Ports (Core) and persistence (Infrastructure)

### 5.1 Ports

```java
// core/embedding/port
public interface EmbeddingProvider {
    EmbeddingProvider DISABLED = ...;          // isEnabled() == false, embed* throw IllegalStateException
    boolean isEnabled();
    String model();                            // "BAAI/bge-small-en-v1.5@<revision>"
    int dimensions();                          // 384
    List<float[]> embedDocuments(List<String> texts);   // batch, same order
    float[] embedQuery(String query);          // adds the bge query instruction (§8.1)
}

public interface ContentItemEmbeddingRepository {
    Map<UUID, ContentItemEmbedding> findByContentItemIds(Collection<UUID> itemIds, String model);
    void upsert(ContentItemEmbedding embedding);        // replaces on (contentItemId, model)
    long countByModel(String model);
}

public interface VectorSearch {
    List<VectorMatch> nearest(float[] queryVector, String model, int limit, VectorFilter filter);
    VectorIndexStatus indexStatus();           // READY, BUILDING, MISSING, NOT_APPLICABLE
}
public record VectorMatch(UUID contentItemId, double score) {}
public record VectorFilter(UUID sourceId, boolean includeHidden) {}

public interface EmbeddingLock {                // like IngestionLock; ShedLock name "content-embedding"
    Optional<Lease> tryAcquire();
}
```

`ContentItemRepository` gains:

```java
List<ContentItem> findNeedingEmbedding(UUID afterId, int limit);   // needsEmbedding = true, ordered by _id (UUIDv7)
List<ContentItem> findPage(UUID afterId, int limit);               // every item, for scope ALL
void markEmbedded(UUID itemId, String contentHash);                // $set needsEmbedding=false where contentHash matches
long countNeedingEmbedding();
long countAll();
```

The keyset cursor (`afterId`) lets a long run move through the backlog without skipping or repeating items as flags are cleared.

### 5.2 Collection `content_item_embeddings`

| Field | Type | Notes |
| :--- | :--- | :--- |
| `_id` | UUID | rule R4 |
| `contentItemId` | UUID | FK to `content_items._id` |
| `sourceId` | UUID | vector-search filter field |
| `model` | string | vector-search filter field |
| `dimensions` | int | |
| `textHash` | string | |
| `vector` | array of 384 doubles | Atlas Vector Search reads BSON arrays. Stored as doubles, since the driver has no float array type. |
| `embeddedAt` | date | |

There is no `version` field: an embedding is only ever replaced whole, by an upsert on `(contentItemId, model)` that keeps the first record's `_id`.

**Indexes** (added to `MongoIndexInitializer` and to `domainEntities.md` §3):

| Index | Kind | Purpose |
| :--- | :--- | :--- |
| `ux_content_item_embeddings_item_model` on `{ contentItemId: 1, model: 1 }` | unique | One embedding per item per model. Makes `upsert` idempotent when two processes race. |
| `vx_content_item_embeddings` on `vector` (`numDimensions: 384`, `similarity: cosine`) + filter fields `model`, `sourceId` | Atlas vector search index | Semantic search |

The vector index is created with `createSearchIndexes` only when `jlearning.embedding.search.mode=atlas` (§8.2). At startup the initializer also checks that the existing index's `numDimensions` matches the provider. If it doesn't, startup fails with a clear message, so a model swap can't quietly break search.

Hiding an item or deactivating a source isn't copied onto embedding records. Search joins back to `content_items` and filters there (§8.2), so embeddings never go stale on visibility.

---

## 6. Embedding during ingestion

### 6.1 Where it runs

```text
IngestionRunner.execute
  ├─ for each source: SourceIngester.ingest  (unchanged: saves items, sets needsEmbedding on add/update)
  ├─ ★ embedding phase: ContentEmbedder.embedPending(context, cancellation, maxItems)
  │      └─ result recorded on the run; failures appended to the ingestion log (stage EMBED)
  └─ run.complete / save / release lock
```

The phase runs once per run, after all sources, not once per item:

- One phase can batch many items (32 per model call). Embedding item by item would be several times slower on CPU.
- It processes the **whole backlog**, not just this run's items. Items whose embedding failed last time, and items stored before this feature, get picked up with no extra trigger.
- A single-source run embeds the backlog too, capped by `max-items-per-run`.

It is skipped (with a recorded `skippedReason`) when the run is cancelled, when embeddings are disabled, or when an admin populate already holds the embedding lock. In that last case the populate covers the same items.

### 6.2 `ContentEmbedder` algorithm (core use case, fully unit tested)

```text
embedPending(maxItems):
  acquire EmbeddingLock (else return skipped LOCK_HELD)
  cursor = null
  loop until maxItems reached or backlog empty or cancelled:
    page = items.findNeedingEmbedding(cursor, batchSize)            // 32
    texts = page → EmbeddingText.of(item)
    existing = embeddings.findByContentItemIds(page ids, provider.model())
    for each item:
      if existing[item].isCurrentFor(text, model):                  // R4: already embedded
          items.markEmbedded(item.id, item.contentHash); alreadyEmbedded++
      else toEmbed += item
    vectors = provider.embedDocuments(toEmbed texts)                // one model call per batch
      on exception → retry each item alone, so one bad item doesn't fail its 31 neighbours
    for each embedded item:
      embeddings.upsert(ContentItemEmbedding.create(...))           // replaces an old record for this model
      items.markEmbedded(item.id, item.contentHash); embedded++
    failures → failed++, IngestionLogEntry.itemFailed(stage EMBED), flag left set (retry next run)
    cursor = last id in page
```

The order is **record first, then clear the flag**. If the process stops between the two writes, the next run finds a current record and only clears the flag. It never embeds twice and never loses an embedding.

`embedAll` (scope `ALL`, for admins) does the same over `findPage`, every item, ignoring the flag. It repairs items whose flag was cleared but whose record is missing, and it backfills after a model change.

### 6.3 Observer, metrics, console output

`IngestionObserver` gains `embeddingStarted(run, pendingCount)` and `embeddingFinished(run, EmbeddingRunResult)`. `MetricsIngestionObserver` adds the counter `jlearning.embedding.items{outcome=embedded|already_embedded|failed}` and the timer `jlearning.embedding.duration`. `ConsoleProgressObserver` prints one summary line: `Embeddings: 120 embedded, 4,310 already current, 2 failed (bge-small-en-v1.5, 41 s)`.

---

## 7. Admin use cases and API

All endpoints are `ROLE_ADMIN`, use POST with named operations (claude.md), and return `Result`/`ApiResult`.

| Endpoint | Command / query | Returns |
| :--- | :--- | :--- |
| `POST /api/v1/admin/embeddings/status` | `GetEmbeddingStatusQuery {}` | `{ enabled, model, dimensions, totalItems, embeddedItems, pendingItems, indexStatus, populateRunning }` |
| `POST /api/v1/admin/embeddings/populate` | `PopulateEmbeddingsCommand { scope: PENDING \| ALL }` | `200` with `{ scope, model, pendingItems }` once the background pass has started. `409 CONFLICT` "Embedding already running" if the lock is held. `503 UNAVAILABLE` if embeddings are off. |
| `POST /api/v1/admin/semantic-search/query` | `SemanticSearchQuery { query, limit = 10, sourceId?, includeHidden = false }` | `{ model, tookMs, results: [{ contentItemId, title, sourceName, contentDate, mediaType, visibility, score, descriptionSnippet }] }` |

- **Populate** runs on the existing `BackgroundTasks` port, like **Run now**, and holds the `EmbeddingLock` for its whole run. The status endpoint reports progress through the falling `pendingItems` count. The page polls it every 3 s while `populateRunning` is true. Populate isn't recorded as an ingestion run. Its failures go to the application log and stay counted as pending.
- **Semantic search validation:** `query` is required, at most 500 characters, and trimmed. `limit` must be 1–50. An unknown `sourceId` returns `NOT_FOUND`. When disabled, or the index isn't `READY`, the response is `Result.failure(UNAVAILABLE, "…")` with a plain-language message, which the web layer maps to `503`, not a 500. `UNAVAILABLE` is a new `ErrorType`.
- `SemanticSearchHandler` embeds the query with `embedQuery`, calls `VectorSearch.nearest`, then loads the matching items and source names in one round trip. It returns them in score order.

---

## 8. Infrastructure

### 8.1 `OnnxBgeEmbeddingProvider`

- **Libraries:** `com.microsoft.onnxruntime:onnxruntime` (CPU) and `ai.djl.huggingface:tokenizers`, used only in `jlearning-infrastructure`, so core stays framework-free.
- **Why not Spring AI's `TransformersEmbeddingModel`:** `claude.md` names Spring AI, but that class **mean-pools** token outputs. bge models are trained for **CLS pooling** and documented that way, so mean pooling gives noticeably worse retrieval. Our adapter is about 120 lines: tokenize with truncation at 512 tokens → run the session → take the `[CLS]` row of `last_hidden_state` → L2-normalise. Re-check this choice if a later Spring AI release adds a pooling option.
- **Queries vs documents:** following the bge model card, `embedQuery` puts `"Represent this sentence for searching relevant passages: "` in front of short queries. Documents get no prefix. This is the main reason the port has two methods.
- **Files:** `model.onnx` and `tokenizer.json` from `BAAI/bge-small-en-v1.5` (`onnx/model.onnx` in the repository), pinned to one revision. `model()` returns `BAAI/bge-small-en-v1.5@<revision short sha>`. A new revision is therefore a new model, and `embedAll` rebuilds the vectors.
- **Lifecycle:** loaded once at startup (about 1 s), with one `OrtSession` shared across threads (ONNX Runtime sessions are thread-safe). Intra-op threads are capped by `jlearning.embedding.threads` (default: available processors / 2), so a populate run can't starve web requests.
- **Offline:** set DJL to offline mode (`-Doffline=true`) and check that the tokenizers native library comes from the jar. The container must never download anything at runtime.

### 8.2 Vector search adapters

| `jlearning.embedding.search.mode` | Adapter | Used by |
| :--- | :--- | :--- |
| `atlas` (default) | `AtlasVectorSearch`: aggregation `$vectorSearch { index: vx_content_item_embeddings, path: vector, queryVector, numCandidates: limit×20 (max 1000), limit: limit×3, filter: { model, sourceId? } }` → `$project score: {$meta: "vectorSearchScore"}` → `$lookup content_items` → `$match { visibility: VISIBLE, sourceActive: true }` (unless `includeHidden`) → `$limit` | Atlas (prod), `mongodb-atlas-local` (dev, Compose) |
| `exact` | `ExactVectorSearch`: streams the model's vectors and computes cosine in Java with a top-k heap | Unit tests, plain `mongo:7`. About 20 ms for 10k items, so also a fallback if Atlas Search is unavailable. |

The `limit×3` over-fetch leaves room for items removed by the visibility filter after the join. Spring Data MongoDB 4.5 (Boot 3.5) supports `$vectorSearch` and search-index creation. Use it, and fall back to raw `Document` stages where it is missing something.

### 8.3 Console

`ConsoleArguments` gains `embed [--all]`, which runs the same pass as Populate embeddings in the foreground, with a progress line per batch, and exits: `0` ok, `3` some items failed, `4` the embedding lock is held, `6` embeddings are off, `130` cancelled. `ingest` already gets the embedding phase through `IngestionRunner`.

### 8.4 Configuration (`jlearning-infrastructure.yml`, shared by web and console)

```yaml
jlearning:
  embedding:
    enabled: ${EMBEDDING_ENABLED:false}            # prod profile sets true
    model-dir: ${EMBEDDING_MODEL_DIR:/app/models/bge-small-en-v1.5}
    model-name: BAAI/bge-small-en-v1.5@5c38ec7     # stored on every embedding; change with the revision
    batch-size: 32
    max-items-per-run: ${EMBEDDING_MAX_ITEMS_PER_RUN:5000}
    threads: ${EMBEDDING_THREADS:0}                # 0 = processors / 2
    lock-at-most-for: 2h
    search:
      mode: ${VECTOR_SEARCH_MODE:atlas}            # atlas | exact
      index-name: vx_content_item_embeddings
```

- `enabled=false` → `EmbeddingProvider.DISABLED`. Ingestion records `skippedReason=DISABLED`, and the admin page shows "Embeddings are turned off". Tests and developers who haven't downloaded the model keep working.
- `enabled=true` with missing or invalid model files → **startup fails** with the path in the message. A prod deploy can't silently run without embeddings.

---

## 9. Portal (Angular)

- New route `admin/semantic-search` → `SemanticSearchPageComponent`, plus a nav tab next to **Ingestion**.
- **Status card:** model, `embedded / total`, pending, a vector index status chip (`READY` / `BUILDING` / `MISSING`), and **Populate embeddings** with a "Pending only / Check every item" choice. The button is disabled while a populate runs, and the card polls status.
- **Search panel:** query input (500 max), source select (reuses the admin sources list), "Include hidden items" checkbox, limit select (10/25/50). Results table: rank, score (3 decimals), title (links to `/podcasts/:id`), source, date, description snippet. An empty result shows "No similar items. Are embeddings populated?"
- Signals for state, and the existing `ApiResult` error banner for `UNAVAILABLE` / `CONFLICT`. Component tests cover the status card states and the search form validation.

---

## 10. Deployment

### 10.1 Docker image (`Dockerfile`)

```dockerfile
# ---- 0. Embedding model, pinned (deploymentTechPlan.md §10) ----
FROM alpine:3 AS model
ARG BGE_REVISION=5c38ec7c405ec4b44b94cc5a9bb96e735b38267a
ARG BGE_ONNX_SHA256=828e1496d7fabb79cfa4dcd84fa38625c0d3d21da474a00f08db0f559940cf35
ARG BGE_TOKENIZER_SHA256=d241a60d5e8f04cc1b2b3e9ef7a4921b27bf526d9f6050ab90f9267a1f9e5c66
RUN apk add --no-cache curl \
 && mkdir -p /model \
 && curl -fsSL -o /model/model.onnx     https://huggingface.co/BAAI/bge-small-en-v1.5/resolve/${BGE_REVISION}/onnx/model.onnx \
 && curl -fsSL -o /model/tokenizer.json https://huggingface.co/BAAI/bge-small-en-v1.5/resolve/${BGE_REVISION}/tokenizer.json \
 && echo "${BGE_ONNX_SHA256}  /model/model.onnx" | sha256sum -c - \
 && echo "${BGE_TOKENIZER_SHA256}  /model/tokenizer.json" | sha256sum -c -

# ---- 3. Runtime: glibc, needed by the ONNX Runtime and tokenizer native libraries ----
FROM eclipse-temurin:21-jre-jammy AS runtime
RUN groupadd --system app && useradd --system --gid app --no-create-home --shell /usr/sbin/nologin app
...
COPY --from=model --chown=app:app /model/ models/bge-small-en-v1.5/
ENV EMBEDDING_ENABLED=true EMBEDDING_MODEL_DIR=/app/models/bge-small-en-v1.5 \
    DJL_CACHE_DIR=/tmp/djl \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=60 -XX:+ExitOnOutOfMemoryError -Doffline=true"
```

- The model stage changes only when the pinned revision changes, so the build cache (GitHub Actions cache) keeps CI from downloading 130 MB on every build.
- `DJL_CACHE_DIR`: the tokenizer's native library ships inside its jar and is unpacked there at startup. The `app` user has no home directory, so the default (`~/.djl.ai`) isn't writable.
- `MaxRAMPercentage` drops from 75 to 60. ONNX Runtime allocates outside the Java heap (about 150–250 MB for this model), and the heap needs to leave room for it.
- The ingestion console (`/app/ingest.jar`) runs from the same image, so it gets the same model and settings.
- Image size grows by about 130 MB (model) plus the native libraries and the larger jammy base. That is fine for a single-container deploy. The Trivy scan in CI covers the new base image.

### 10.2 Runtime requirements (update `deploymentTechPlan.md` §5 and §10)

- **Memory:** 2 GB container (was 1 GB). **CPU:** 1 vCPU works. Measured on one core: about 6–7 podcast episodes a second (their descriptions are long, often near the 512-token limit), so 5,000 items take about 12 minutes, well inside the nightly run's 2 h lock. Later runs only embed new and changed items.
- **MongoDB:** Atlas with Vector Search. M0/Flex tiers are fine for testing (they limit the number of search indexes, and we use one). `MONGODB_URI` is unchanged.
- **New environment variables:** `EMBEDDING_ENABLED`, `EMBEDDING_MODEL_DIR`, `EMBEDDING_MAX_ITEMS_PER_RUN`, `EMBEDDING_THREADS`, `VECTOR_SEARCH_MODE` (in the README table).

### 10.3 Local development and Compose

- `localDevDocker/docker-compose.yml` and the root `docker-compose.yml`: `mongo:7` → `mongodb/mongodb-atlas-local:8`, which supports `$vectorSearch` and search indexes. It ships its own healthcheck, so the compose one is gone. It is a one-node replica set, so connection strings need `?directConnection=true` (now also the built-in default URI). It uses **new volumes** (`jlearning-atlas-data`, `jlearning-atlas-config`): the old `mongo:7` volume is left alone rather than risk opening it as a replica set, so local data has to be re-imported.
- `scripts/download-embedding-model.sh`: downloads the same pinned files, with the same checksums, to `~/.cache/jlearning/models/bge-small-en-v1.5`. Developers then set `EMBEDDING_ENABLED=true EMBEDDING_MODEL_DIR=...` in the `local` profile.
- Developers who skip both steps run with embeddings disabled, or with `VECTOR_SEARCH_MODE=exact` on plain Mongo.

### 10.4 Rollout and rollback

1. Deploy the image. On startup the initializer creates the unique index and the vector search index (Atlas builds it in the background, usually in seconds to minutes). The admin page shows `BUILDING` until it is `READY`.
2. The existing items are already flagged `needsEmbedding`. Press **Populate embeddings** on the admin page (or wait for the 02:00 run) to embed them. More than 5,000 items may take more than one run or populate.
3. Check the result on **Admin → Semantic search**.

**Rollback:** the data change only adds things. The new collection and index are ignored by the previous image, and `needsEmbedding` flags that were cleared mean nothing to it. Redeploying the previous tag is enough. Setting `EMBEDDING_ENABLED=false` turns the feature off without a redeploy of new code.

---

## 11. Testing (per claude.md: core unit tests first, few integration tests)

| Layer | Tests |
| :--- | :--- |
| Core (JUnit 5, AssertJ, in-memory fakes) | `EmbeddingTextTest`: exact `title\|description` format, null and blank description, whitespace stripping, stable hash. `ContentItemEmbeddingTest`: dimension check, `isCurrentFor`. `ContentEmbedderTest`: skips current records **without calling the provider**; embeds missing ones; re-embeds when the text hash or model differs; batches of 32; a failing batch falls back to single items; flag cleared only after the record is saved; max-items cap; cancellation; lock held → skipped. `IngestionRunnerTest`: phase runs after sources, result recorded, embedding failure doesn't change run status, disabled → `DISABLED`, log entries with stage `EMBED`. `SemanticSearchHandlerTest`: validation, query uses `embedQuery`, order kept, disabled → `UNAVAILABLE`. `PopulateEmbeddingsHandlerTest`, `GetEmbeddingStatusHandlerTest`. |
| Infrastructure | `EmbeddingAdaptersTest`: cosine and Atlas score, normalisation, the `$vectorSearch` pipeline (pre-filter, join, over-fetch, candidate cap), the index definition and dimension check, defaults, the missing-model message. `ContentItemEmbeddingPersistenceTest`: document round trip and the upsert key/update. `OnnxBgeEmbeddingProviderTest` runs only when `EMBEDDING_MODEL_DIR` is set; it checks 384 dimensions, unit length, batching doesn't change a vector, truncation, and **matches reference values computed from the same files with Python onnxruntime + tokenizers** (CLS pooling verified to 4 decimals). The project has no Testcontainers, so instead of a container test the Mongo adapters were run against `mongodb-atlas-local` by hand (§14). |
| CI | `mvn verify` runs without the model (the model test is skipped). Optional follow-up: a CI step that downloads the model and runs the model test with the env var set. The image build runs the checksum check. |
| Manual / smoke | `docker compose up --build` with the atlas-local image → populate → semantic search from the admin page. |

---

## 12. Work breakdown

All steps are done.

1. Core: `EmbeddingText`, `ContentItemEmbedding`, ports, `FailureStage.EMBED`, `EmbeddingRunResult` on `IngestionRun`, `IngestionLogEntry` overload. Unit tests.
2. Core: `ContentEmbedder` and the embedding phase in `IngestionRunner`, observer methods. Unit tests.
3. Infrastructure: Mongo repository and indexes, `markEmbedded`/`findNeedingEmbedding`, `ExactVectorSearch`, `AtlasVectorSearch`, `ShedLockEmbeddingLock`, config properties, metrics.
4. Infrastructure: `OnnxBgeEmbeddingProvider`, model test, download script.
5. Core + web: `GetEmbeddingStatus`, `PopulateEmbeddings`, `SemanticSearch` handlers and `AdminEmbeddingController` / `AdminSemanticSearchController`, wired in `UseCaseConfiguration` and the console config.
6. Console: `embed [--all]` command and progress line.
7. Portal: semantic search admin page, route and nav tab.
8. Deploy: Dockerfile model stage and jammy base, Compose to atlas-local, README env table, `deploymentTechPlan.md` §5/§10 update.
9. Docs: `domainEntities.md` (new aggregate, collection, indexes; remove the inline `embedding` on `content_items`), `userStories.md` ING-05 (model and text rule) and new ADM-06.

Slices 1–3 can merge on their own (embedding off by default). Slice 8 must ship with or before the first release that sets `EMBEDDING_ENABLED=true`.

---

## 13. Decisions to confirm

| # | Decision | Proposed | Alternative |
| :--- | :--- | :--- | :--- |
| D1 | "Don't repeat if it has an embedding" when the item's **title or description later changes** | Re-embed. The check is "has an embedding **for this exact text and model**". Unchanged items, and changes to fields that aren't embedded (tags, playback, date), are never embedded again. | Strict: never re-embed once any record exists. Search would then return items by their old wording. |
| D2 | Where vectors live | Separate `content_item_embeddings` collection (§4.1) | Inline field on `content_items`, as in the current `domainEntities.md` |
| D3 | Description field | `descriptionText` (HTML stripped) | Raw `description` |
| D4 | Local Mongo image | `mongodb/mongodb-atlas-local:8` so vector search works locally | Keep `mongo:7` and use `VECTOR_SEARCH_MODE=exact` locally |
| D5 | Embedding adapter | Own ONNX adapter with CLS pooling (§8.1) | Spring AI `TransformersEmbeddingModel` (mean pooling, lower bge quality) |
| D6 | Out of scope here | Learner-facing semantic search (LRN-03 P1) and similar items (LRN-09). Both reuse `VectorSearch` and `embedQuery` later. | — |

All decisions are confirmed.

---

## 14. Implementation notes

**What changed from the plan**

- Populate returns `200` (like Run now), not `202`; disabled is `503` via a new `ErrorType.UNAVAILABLE`, not `400`.
- No `version` field on embedding records (§5.2). `EmbeddingSkipReason.ERROR` added (§4.4). Console exit code `6` added for "embeddings off".
- No Testcontainers test (the project has none); see §11 and below.
- The model revision is pinned to `5c38ec7c405ec4b44b94cc5a9bb96e735b38267a`; checksums are in the Dockerfile and `scripts/download-embedding-model.sh`.

**How it was verified**

- `mvn install`: core 316, infrastructure 88 (93 with the model), web 55, console 20 tests pass. Portal: 82 tests pass and `ng build` succeeds.
- The API ran against `mongodb/mongodb-atlas-local:8` with the real model. The vector index was created and was `READY` within seconds. Adding two real feeds (SE Radio, Changelog) and running ingestion stored 1,776 items and embedded all 1,776 in 283 s on one core. A second run embedded none (`checked: 0`). **Populate → Every item** found all 1,776 current in 372 ms without calling the model, and a second populate while it ran got `409`.
- Sample searches (scores on Atlas's 0–1 cosine scale): "rust memory safety" → *Tim McNamara on Error Handling in Rust* 0.870, *Rust for Safety-Critical Systems* 0.865; "burnout and mental health for developers" → *Capistrano and Burnout* 0.847. They took 27–58 ms.

