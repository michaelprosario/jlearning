# jlearning

Podcast learning platform. Specs: [userStories.md](userStories.md), [domainEntities.md](docs/architecture/domainEntities.md), architecture rules in [claude.md](claude.md).

## Layout

| Path | What it is |
| :--- | :--- |
| `backend/jlearning-core` | Domain model, use cases (command/query handlers returning `Result`), and ports. Plain Java, no framework dependencies. |
| `backend/jlearning-infrastructure` | Port implementations: MongoDB repositories (MapStruct mappers), BCrypt, JWT issuing, SSRF-guarded feed fetching and parsing (Rome), the ingestion scheduler and its ShedLock lock. |
| `backend/jlearning-web` | Spring Boot composition root: REST controllers, security, OpenAPI, admin seeding. No business logic. |
| `backend/jlearning-console` | Command-line composition root: `jlearning-ingest.jar` runs one ingestion pass and exits ([plan](docs/ingestionConsoleApp.md)). |
| `scripts/` | `ingest-daily.sh` and systemd units for scheduling the ingestion console. |
| `jlearningPortal` | Angular front end (signals, Signal Forms). |
| `localDevDocker/docker-compose.yml` | Local MongoDB (and mongo-express on :8081) for development. |
| `Dockerfile` | Production image: the API also serves the built portal, in one container ([deployment plan](docs/deploymentTechPlan.md)). |

Dependencies point inward: `web → infrastructure → core`, and `web → core`. The console has the same dependencies as web: `console → infrastructure → core`.

## Run locally

```bash
# 1. MongoDB (Atlas local: MongoDB with Atlas Vector Search)
docker compose -f localDevDocker/docker-compose.yml up -d

# Optional, for semantic search: download the embedding model (~130 MB) once,
# then start the API below with EMBEDDING_ENABLED=true EMBEDDING_MODEL_DIR=~/.cache/jlearning/models/bge-small-en-v1.5
scripts/download-embedding-model.sh

# 2. API on http://localhost:8080 (Swagger UI: /swagger-ui.html)
cd backend
mvn install
java -jar jlearning-web/target/jlearning-web-0.1.0-SNAPSHOT.jar --spring.profiles.active=local

# 3. Portal on http://localhost:4200 (proxies /api to :8080)
cd ../jlearningPortal
npm install
npm start
```

The `local` profile seeds an admin account (`admin` / `change-me-admin-password`) and uses a development JWT secret, so none of the variables below are needed for local development. Embeddings stay off unless you turn them on; everything else works without the model.

The local MongoDB is the `mongodb/mongodb-atlas-local` image, a one-node replica set, so connection strings to it need `?directConnection=true` (the built-in default has it). It uses new Docker volumes: data from the old `mongo:7` volume isn't carried over, so add your sources again or re-import your OPML.

## Environment variables

Outside the `local` profile, the system is configured through these environment variables. Keep the secrets (`MONGODB_URI`, `JWT_SECRET`, `SEED_ADMIN_PASSWORD`) in your platform's secret store, never in the image or the repo.

### Required

| Variable | Purpose | Example |
| :--- | :--- | :--- |
| `MONGODB_URI` | MongoDB connection string, **including the database name**. Atlas uses `mongodb+srv://`, and the user needs read/write on that database (the app creates its own collections and indexes at startup). In the `prod` profile there is no default, and startup fails without it. | `mongodb+srv://jlearning-app:<password>@cluster0.abcde.mongodb.net/jlearning?retryWrites=true&w=majority` |
| `JWT_SECRET` | HMAC-SHA256 key that signs access tokens. At least 32 bytes, or startup fails. Changing it signs everyone out. | output of `openssl rand -base64 48` |

### First deployment only

| Variable | Purpose |
| :--- | :--- |
| `SEED_ADMIN_USERNAME` | Username of the first admin account. Default `admin`. |
| `SEED_ADMIN_EMAIL` | Email of the first admin account. |
| `SEED_ADMIN_PASSWORD` | Password of the first admin account. |

The admin is created at startup only while no admin exists (NFR-07). After the first successful start, remove `SEED_ADMIN_PASSWORD` from the environment.

### Optional

| Variable | Default | Purpose |
| :--- | :--- | :--- |
| `INGESTION_CRON` | `0 0 2 * * *` | When the daily ingestion runs (Spring cron, UTC). `-` turns it off, for example on a staging copy of production data. |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:4200` (empty in `prod`) | Comma-separated front-end origins allowed to call the API from another origin. The production image serves the portal from the same origin, so it needs none. |
| `API_DOCS_ENABLED` | `false` in `prod` | `true` exposes Swagger UI (`/swagger-ui.html`) and `/v3/api-docs`. Always on outside `prod`. |
| `PORT` | `8080` | HTTP port, in the `prod` profile. |
| `PORTAL_NAME` | `jLearning` | Brand name shown on the splash page, in the header and footer, and in the browser title bar. |
| `PORTAL_LOCATION` | `file:/app/static/` | Where the built portal is, in the `prod` profile. The image puts it there. |
| `OTEL_METRICS_EXPORT_ENABLED`, `OTEL_EXPORTER_OTLP_METRICS_ENDPOINT` | off, `http://localhost:4318/v1/metrics` | Send ingestion metrics to an OpenTelemetry collector. |
| `SPRING_PROFILES_ACTIVE` | `prod` in the image | `local` for development, `prod` for the container. |
| `EMBEDDING_ENABLED` | `true` in the image, `false` otherwise | Content item embeddings and semantic search ([docs/semanticSearch.md](docs/semanticSearch.md)). When `true`, startup fails if the model files are missing. |
| `EMBEDDING_MODEL_DIR` | `/app/models/bge-small-en-v1.5` (the image ships it there) | Directory with the bge-small-en-v1.5 `model.onnx` and `tokenizer.json`. `scripts/download-embedding-model.sh` fetches them. |
| `EMBEDDING_MAX_ITEMS_PER_RUN` | `5000` | Most items an ingestion run embeds; the rest wait for the next run or **Populate embeddings**. |
| `EMBEDDING_THREADS` | half the CPUs | Threads the embedding model may use. |
| `VECTOR_SEARCH_MODE` | `atlas` | `atlas` uses Atlas Vector Search (Atlas, or the `mongodb-atlas-local` image); the app creates the index at startup. `exact` scores every vector in Java, for plain MongoDB. |
| `JAVA_TOOL_OPTIONS` | `-XX:MaxRAMPercentage=60 -XX:+ExitOnOutOfMemoryError -Doffline=true` in the image | JVM flags, without rebuilding. The heap is kept to 60% because the embedding model lives outside it. |

More ingestion settings (per-source timeout, retries, YouTube Shorts filtering) are under `jlearning.ingestion` in `backend/jlearning-infrastructure/src/main/resources/jlearning-infrastructure.yml`. The web app and the ingestion console both import that file.

**MongoDB Atlas network access:** add the hosting platform's outbound IPs to the cluster's IP access list, or use private networking. Ingestion also needs outbound HTTPS to the public internet, to fetch RSS and YouTube feeds.

## Run the production image locally

One container serves both the portal and the API on port 8080 (see [docs/deploymentTechPlan.md](docs/deploymentTechPlan.md)):

```bash
docker build -t jlearning .
docker run --rm -p 8080:8080 --memory=2g \
  -e MONGODB_URI='mongodb://host.docker.internal:27017/jlearning?directConnection=true' \
  -e JWT_SECRET="$(openssl rand -base64 48)" \
  -e SEED_ADMIN_EMAIL=admin@example.com -e SEED_ADMIN_PASSWORD='choose-a-password' \
  --add-host=host.docker.internal:host-gateway \
  jlearning
```

Then open http://localhost:8080. Give the container 2 GB: the embedding model needs about 300 MB outside the Java heap. Health probes are at `/actuator/health/liveness` and `/actuator/health/readiness` (readiness includes MongoDB). CI ([.github/workflows/ci.yml](.github/workflows/ci.yml)) runs the tests, builds and scans the image, and on `main` pushes it to GitHub Container Registry as `ghcr.io/<owner>/<repo>:<git-sha>`.

**Trying ingestion against a feed on your own machine:** feed fetching blocks private and loopback addresses (SSRF protection). For local testing only, start the API with `--jlearning.feed.fetch.allow-private-networks=true`.

## Tests

```bash
cd backend && mvn test           # core use cases, domain rules, feed parsing, SSRF policy, console output
cd jlearningPortal && npx ng test --watch=false
```

The tests that run the real embedding model are skipped unless `EMBEDDING_MODEL_DIR` points at it: `EMBEDDING_MODEL_DIR=~/.cache/jlearning/models/bge-small-en-v1.5 mvn test`.

## API (release slices 1 to 4)

Every operation is a `POST` of a named command or query, returning `{ success, data, errorType, messages, validationErrors }`. Learner operations take the user from the access token, never from the request body.

| Endpoint | Operation | Access |
| :--- | :--- | :--- |
| `/api/v1/auth/register` | `RegisterLearnerCommand` | public |
| `/api/v1/auth/login` | `LoginCommand` | public |
| `/api/v1/auth/logout` | `LogoutCommand` | signed in |
| `/api/v1/podcasts/recent` | `GetRecentPodcastsQuery` | signed in |
| `/api/v1/podcasts/search` | `SearchPodcastsQuery` (`keyword`, optional `sourceId`, `mediaType` `VIDEO`/`AUDIO`) | signed in |
| `/api/v1/podcasts/details` | `GetPodcastDetailsQuery` | signed in |
| `/api/v1/bookmarks/add` | `AddBookmarkCommand` (idempotent) | signed in |
| `/api/v1/bookmarks/remove` | `RemoveBookmarkCommand` (idempotent) | signed in |
| `/api/v1/bookmarks/mine` | `GetMyBookmarksQuery` | signed in |
| `/api/v1/admin/content-sources/search` | `SearchContentSourcesAdminQuery` | ADMIN |
| `/api/v1/admin/content-sources/get` | `GetContentSourceAdminQuery` | ADMIN |
| `/api/v1/admin/content-sources/validate-feed` | `ValidateContentSourceFeedCommand` | ADMIN |
| `/api/v1/admin/content-sources/add` | `AddContentSourceCommand` | ADMIN |
| `/api/v1/admin/content-sources/update` | `UpdateContentSourceCommand` | ADMIN |
| `/api/v1/admin/content-sources/deactivate` | `DeactivateContentSourceCommand` | ADMIN |
| `/api/v1/admin/content-sources/reactivate` | `ReactivateContentSourceCommand` | ADMIN |
| `/api/v1/admin/content-sources/set-ingestion-enabled` | `SetSourceIngestionEnabledCommand` | ADMIN |
| `/api/v1/admin/ingestion/trigger` | `TriggerIngestionCommand` (`sourceId` optional; 409 while a run is in progress) | ADMIN |
| `/api/v1/admin/ingestion/runs` | `GetIngestionRunsQuery` | ADMIN |
| `/api/v1/admin/ingestion/run-details` | `GetIngestionRunDetailsQuery` | ADMIN |
| `/api/v1/admin/embeddings/status` | `GetEmbeddingStatusQuery` | ADMIN |
| `/api/v1/admin/embeddings/populate` | `PopulateEmbeddingsCommand` (`scope` `PENDING`/`ALL`; 409 while a pass runs, 503 when embeddings are off) | ADMIN |
| `/api/v1/admin/semantic-search/query` | `SemanticSearchQuery` (`query`, `limit` 1–50, optional `sourceId`, `includeHidden`; 503 when off or the index isn't ready) | ADMIN |

## Ingestion (release slice 2)

Every day at 02:00 UTC, and whenever an admin presses **Run now** or adds a source, the API imports new episodes from every active, ingestion-enabled source:

1. The run takes a ShedLock lock in MongoDB, so only one run executes across all instances.
2. Each source's feed is fetched with `If-None-Match` and `If-Modified-Since`; an unchanged feed is skipped. Network errors, HTTP 429 and HTTP 5xx are retried with backoff within a 60-second budget per source.
3. Entries are upserted by `(sourceId, externalId)`. Unchanged entries are skipped, items that leave the feed are kept, hidden items stay hidden, and feed HTML is sanitized.
4. Each source's health (last result, consecutive failures) and item count are updated. Three failures in a row mark it **unhealthy** on the Content sources page.
5. The run's per-source counts and errors appear on the portal's **Ingestion** page.

Every run ends by embedding new and changed items (ING-05); see [Semantic search](#semantic-search-release-slice-4).

### Running ingestion from the command line

`jlearning-ingest.jar` runs the same ingestion as the API, from a terminal or a scheduler, then exits. It needs only `MONGODB_URI`, not `JWT_SECRET`. Its runs show up on the portal's **Ingestion** page like any other run. Design: [docs/ingestionConsoleApp.md](docs/ingestionConsoleApp.md).

```bash
cd backend && mvn install -DskipTests
java -jar jlearning-console/target/jlearning-ingest.jar                      # every active, ingestion-enabled source
java -jar jlearning-console/target/jlearning-ingest.jar --source=<sourceId>  # one source
java -jar jlearning-console/target/jlearning-ingest.jar status               # recent runs, and whether one is running
java -jar jlearning-console/target/jlearning-ingest.jar embed [--all]        # create missing embeddings, then exit
java -jar jlearning-console/target/jlearning-ingest.jar --help
```

It prints one line as each source starts and another when it finishes, with its position (`[3/12]`), counts and time, and any item failures. A source that takes more than 30 s gets a "still working on …" line every 30 s, and a summary prints at the end. `--quiet` prints only the summary, and `--verbose` also lists added and updated items and echoes framework logs. Framework logs otherwise go to `logs/ingestion-console.log` (`INGEST_LOG_FILE`).

| Exit code | Meaning |
| :--- | :--- |
| `0` | Run succeeded (or `status` / `--help`) |
| `1` | Run failed, or the console could not start (e.g. MongoDB unreachable) |
| `2` | Usage error |
| `3` | Partially failed: some sources or items failed |
| `4` | Another run holds the ingestion lock |
| `5` | `--source` not found, inactive or paused |
| `6` | `embed`: embeddings are turned off (`EMBEDDING_ENABLED`) |
| `130` | Cancelled with Ctrl-C or SIGTERM |

**Ctrl-C** finishes the current source, saves the run as failed ("Cancelled by operator after N of M sources.") and releases the lock, so the next run can start at once. A `kill -9` leaves the lock held until `lock-at-most-for` (2 h) runs out.

**Daily schedule.** `scripts/ingest-daily.sh` wraps the jar for cron or systemd. It passes `--trigger=scheduled`, keeps a dated output file per day and prevents overlapping runs on the host:

```bash
# cron (UTC host)
15 2 * * * MONGODB_URI=... INGEST_JAR=/opt/jlearning/jlearning-ingest.jar /opt/jlearning/scripts/ingest-daily.sh --quiet
# or systemd: scripts/systemd/jlearning-ingest.{service,timer}
# or the production image / compose:
docker run --rm -e MONGODB_URI=... --entrypoint java jlearning -jar /app/ingest.jar --trigger=scheduled
docker compose run --rm ingest
```

When an external schedule is in use, set `INGESTION_CRON=-` on the API so ingestion doesn't also run in-process at 02:00. Running both is safe, because the lock makes one of them exit with code 4, but the run history is clearer with one. This also lets the API scale to zero, since nothing then depends on an instance being up at 02:00.

## Core learning loop (release slice 3)

Learners land on **Recent podcasts** after signing in, and can **Search**, keep **Bookmarks**, and open a podcast's **details page** to play it: an embedded YouTube player, an HTML5 audio or video player for feed enclosures, or just a link to the original page when there's nothing playable.

- Every list uses the same row (title, source, date, media type, bookmark toggle, Explore details), 20 per page. Hidden items and items from inactive sources never appear, and a hidden or inactive podcast's details page is "not found".
- Keyword search uses a MongoDB text index over title (weighted highest), tags, source name and description, so it works on the local `mongo:7` image as well as Atlas. Words are stemmed, so "testing" also finds "tests"; results are sorted by relevance, then newest first.
- Each content item stores a copy of its source's name, type and active flag, so lists don't need a join. Saving a source (rename, deactivate, reactivate) updates its items straight away, and the API re-checks every item at startup, which also fills these fields in on items imported before slice 3.
- Bookmarks are kept when an item is hidden or its source is deactivated, and reappear if it comes back.


## Semantic search (release slice 4)

Each content item gets an **embedding**: a 384-number vector made by the open-source model [`BAAI/bge-small-en-v1.5`](https://huggingface.co/BAAI/bge-small-en-v1.5) from `title|description`. It runs inside the API (ONNX Runtime) and ships in the image, so no external AI service is involved. Design: [docs/semanticSearch.md](docs/semanticSearch.md).

- Embeddings live in their own collection, `content_item_embeddings`, one per item per model, linked by `contentItemId`.
- **Every ingestion run** ends by checking the items waiting for an embedding and embedding the ones that don't have a current one. An item that already has an embedding for the same model and the same text is never embedded again. The run detail page shows the counts; failures appear in the ingestion log as "Could not be embedded" and are retried next run. They never fail the run.
- **Admin → Semantic search** shows how many items are embedded and waiting, lets an admin **Populate embeddings** in the background (waiting items, or check every item), and has a search box that lists the closest items with their similarity scores (0 to 1).
- Search uses Atlas Vector Search; the API creates the `vx_content_item_embeddings` index at startup. On plain MongoDB, set `VECTOR_SEARCH_MODE=exact`.
- Speed on one CPU core: about 6–7 podcast episodes a second (long descriptions), so a first backfill of 5,000 items takes about 12 minutes. Searches take tens of milliseconds.







### setup env with semantic search...

- run scripts/download-embedding-model.sh

```
export EMBEDDING_ENABLED=true 
export EMBEDDING_MODEL_DIR="/home/codespace/.cache/jlearning/models/bge-small-en-v1.5"
export VECTOR_SEARCH_MODE="EXACT"
export EMBEDDING_MAX_ITEMS_PER_RUN=5000
```