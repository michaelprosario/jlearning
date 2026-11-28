# jlearning

Podcast learning platform. Specs: [userStories.md](userStories.md), [domainEntities.md](domainEntities.md), architecture rules in [claude.md](claude.md).

## Layout

| Path | What it is |
| :--- | :--- |
| `backend/jlearning-core` | Domain model, use cases (command/query handlers returning `Result`), and ports. Plain Java, no framework dependencies. |
| `backend/jlearning-infrastructure` | Port implementations: MongoDB repositories (MapStruct mappers), BCrypt, JWT issuing, SSRF-guarded feed fetching (Rome). |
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

## Tests

```bash
cd backend && mvn test           # core use cases, domain rules, feed parsing, SSRF policy
cd jlearningPortal && npx ng test --watch=false
```

## API (release slice 1)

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
