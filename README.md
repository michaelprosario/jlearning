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
# 1. MongoDB
docker compose -f localDevDocker/docker-compose.yml up -d

# 2. API on http://localhost:8080 (Swagger UI: /swagger-ui.html)
cd backend
mvn install
java -jar jlearning-web/target/jlearning-web-0.1.0-SNAPSHOT.jar --spring.profiles.active=local

# 3. Portal on http://localhost:4200 (proxies /api to :8080)
cd ../jlearningPortal
npm install
npm start
```

The `local` profile seeds an admin account (`admin` / `change-me-admin-password`) and uses a development JWT secret, so none of the variables below are needed for local development.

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
| `JAVA_TOOL_OPTIONS` | `-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError` in the image | JVM flags, without rebuilding. |

More ingestion settings (per-source timeout, retries, YouTube Shorts filtering) are under `jlearning.ingestion` in `backend/jlearning-infrastructure/src/main/resources/jlearning-infrastructure.yml`. The web app and the ingestion console both import that file.

**MongoDB Atlas network access:** add the hosting platform's outbound IPs to the cluster's IP access list, or use private networking. Ingestion also needs outbound HTTPS to the public internet, to fetch RSS and YouTube feeds.

## Run the production image locally

One container serves both the portal and the API on port 8080 (see [docs/deploymentTechPlan.md](docs/deploymentTechPlan.md)):

```bash
docker build -t jlearning .
docker run --rm -p 8080:8080 \
  -e MONGODB_URI=mongodb://host.docker.internal:27017/jlearning \
  -e JWT_SECRET="$(openssl rand -base64 48)" \
  -e SEED_ADMIN_EMAIL=admin@example.com -e SEED_ADMIN_PASSWORD='choose-a-password' \
  --add-host=host.docker.internal:host-gateway \
  jlearning
```

Then open http://localhost:8080. Health probes are at `/actuator/health/liveness` and `/actuator/health/readiness` (readiness includes MongoDB). CI ([.github/workflows/ci.yml](.github/workflows/ci.yml)) runs the tests, builds and scans the image, and on `main` pushes it to GitHub Container Registry as `ghcr.io/<owner>/<repo>:<git-sha>`.

**Trying ingestion against a feed on your own machine:** feed fetching blocks private and loopback addresses (SSRF protection). For local testing only, start the API with `--jlearning.feed.fetch.allow-private-networks=true`.

## Tests

```bash
cd backend && mvn test           # core use cases, domain rules, feed parsing, SSRF policy, console output
cd jlearningPortal && npx ng test --watch=false
```

## API (release slices 1 to 3)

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

## Ingestion (release slice 2)

Every day at 02:00 UTC, and whenever an admin presses **Run now** or adds a source, the API imports new episodes from every active, ingestion-enabled source:

1. The run takes a ShedLock lock in MongoDB, so only one run executes across all instances.
2. Each source's feed is fetched with `If-None-Match` and `If-Modified-Since`; an unchanged feed is skipped. Network errors, HTTP 429 and HTTP 5xx are retried with backoff within a 60-second budget per source.
3. Entries are upserted by `(sourceId, externalId)`. Unchanged entries are skipped, items that leave the feed are kept, hidden items stay hidden, and feed HTML is sanitized.
4. Each source's health (last result, consecutive failures) and item count are updated. Three failures in a row mark it **unhealthy** on the Content sources page.
5. The run's per-source counts and errors appear on the portal's **Ingestion** page.

Embeddings (ING-05) come in slice 4. Until then, imported items are flagged `needsEmbedding`.

### Running ingestion from the command line

`jlearning-ingest.jar` runs the same ingestion as the API, from a terminal or a scheduler, then exits. It needs only `MONGODB_URI`, not `JWT_SECRET`. Its runs show up on the portal's **Ingestion** page like any other run. Design: [docs/ingestionConsoleApp.md](docs/ingestionConsoleApp.md).

```bash
cd backend && mvn install -DskipTests
java -jar jlearning-console/target/jlearning-ingest.jar                      # every active, ingestion-enabled source
java -jar jlearning-console/target/jlearning-ingest.jar --source=<sourceId>  # one source
java -jar jlearning-console/target/jlearning-ingest.jar status               # recent runs, and whether one is running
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
- Keyword search uses a MongoDB text index over title (weighted highest), tags, source name and description, so it works on the local `mongo:7` image as well as Atlas. Words are stemmed, so "testing" also finds "tests"; results are sorted by relevance, then newest first. Semantic search arrives with embeddings in slice 4.
- Each content item stores a copy of its source's name, type and active flag, so lists don't need a join. Saving a source (rename, deactivate, reactivate) updates its items straight away, and the API re-checks every item at startup, which also fills these fields in on items imported before slice 3.
- Bookmarks are kept when an item is hidden or its source is deactivated, and reappear if it comes back.

