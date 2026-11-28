# jlearning

Podcast learning platform. Specs: [userStories.md](userStories.md), [domainEntities.md](docs/architecture/domainEntities.md), architecture rules in [claude.md](claude.md).

## Layout

| Path | What it is |
| :--- | :--- |
| `backend/jlearning-core` | Domain model, use cases (command/query handlers returning `Result`), and ports. Plain Java, no framework dependencies. |
| `backend/jlearning-infrastructure` | Port implementations: MongoDB repositories (MapStruct mappers), BCrypt, JWT issuing, SSRF-guarded feed fetching and parsing (Rome), the ingestion scheduler and its ShedLock lock. |
| `backend/jlearning-web` | Spring Boot composition root: REST controllers, security, OpenAPI, admin seeding. No business logic. |
| `jlearningPortal` | Angular front end (signals, Signal Forms). |
| `docker/docker-compose.yml` | Local MongoDB. |

Dependencies point inward: `web → infrastructure → core`, and `web → core`.

## Run locally

```bash
# 1. MongoDB
docker compose -f docker/docker-compose.yml up -d

# 2. API on http://localhost:8080 (Swagger UI: /swagger-ui.html)
cd backend
mvn install
java -jar jlearning-web/target/jlearning-web-0.1.0-SNAPSHOT.jar --spring.profiles.active=local

# 3. Portal on http://localhost:4200 (proxies /api to :8080)
cd ../jlearningPortal
npm install
npm start
```

The `local` profile seeds an admin account (`admin` / `change-me-admin-password`) and uses a development JWT secret. Outside that profile, set:

| Variable | Purpose |
| :--- | :--- |
| `MONGODB_URI` | MongoDB connection string |
| `JWT_SECRET` | HMAC key for access tokens, at least 32 bytes |
| `SEED_ADMIN_USERNAME`, `SEED_ADMIN_EMAIL`, `SEED_ADMIN_PASSWORD` | First admin account (NFR-07); skipped once any admin exists |
| `CORS_ALLOWED_ORIGINS` | Front-end origins allowed to call the API |
| `INGESTION_CRON` | When the daily ingestion runs (Spring cron, UTC). Default `0 0 2 * * *`; `-` turns it off |
| `OTEL_METRICS_EXPORT_ENABLED`, `OTEL_EXPORTER_OTLP_METRICS_ENDPOINT` | Send ingestion metrics to an OpenTelemetry collector (off by default) |

More ingestion settings (per-source timeout, retries, YouTube Shorts filtering) are under `jlearning.ingestion` in `application.yml`.

**Trying ingestion against a feed on your own machine:** feed fetching blocks private and loopback addresses (SSRF protection). For local testing only, start the API with `--jlearning.feed.fetch.allow-private-networks=true`.

## Tests

```bash
cd backend && mvn test           # core use cases, domain rules, feed parsing, SSRF policy
cd jlearningPortal && npx ng test --watch=false
```

## API (release slices 1 and 2)

Every operation is a `POST` of a named command or query, returning `{ success, data, errorType, messages, validationErrors }`.

| Endpoint | Operation | Access |
| :--- | :--- | :--- |
| `/api/v1/auth/register` | `RegisterLearnerCommand` | public |
| `/api/v1/auth/login` | `LoginCommand` | public |
| `/api/v1/auth/logout` | `LogoutCommand` | signed in |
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
