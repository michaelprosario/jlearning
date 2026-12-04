# jLearning: single-container deployment (technical plan)

**Area:** DevOps · **Status:** Implemented, except choosing a host (§11 step 7). Decisions from review: Swagger off in production; the embedding model is baked into the image (§10, done in slice 4: docs/semanticSearch.md §10).

## 1. Summary

Ship jLearning as **one Docker image that runs one process**: the Spring Boot API, which also serves the built Angular portal as static files. MongoDB stays outside the container (MongoDB Atlas in every hosted environment).

```text
             HTTPS (TLS ends at the platform's load balancer / ingress)
                                   │
                    ┌──────────────▼───────────────┐
                    │  jlearning container :8080    │
                    │  java -jar jlearning-web.jar  │
                    │                               │
                    │  /api/v1/**      REST API     │
                    │  /actuator/health probes      │
                    │  /assets, *.js   portal files │
                    │  everything else index.html   │
                    │  @Scheduled ingestion (02:00) │
                    └──────┬─────────────────┬──────┘
                           │                 │
               MongoDB Atlas (TLS)     Public internet
               data + ShedLock lock    (RSS / YouTube feeds)
```

Why this shape:

- **Same origin.** The portal already calls relative `/api/...` URLs ([auth.interceptor.ts](../jlearningPortal/src/app/core/auth/auth.interceptor.ts)), so serving both from one origin needs no front-end environment config and makes CORS unnecessary in production.
- **One thing to build, version, deploy and roll back.** The portal and the API it was built against always ship together, so they can't drift apart.
- **No extra web server.** Spring Boot's embedded Tomcat serves static files well enough for this app's traffic. Nginx in the same container would mean two processes and a supervisor, for little gain.
- **The data store stays managed.** Putting MongoDB in the same container would make the container stateful, tie data to its lifecycle and rule out ever running two instances. The architecture already names Atlas as the data platform.

## 2. Goals and non-goals

**Goals**
- One image, built from the repo root with one `docker build`, that runs the whole app given a MongoDB URI and secrets.
- Deep links (`/podcasts/<id>`, `/admin/ingestion/runs/<id>`) load correctly on refresh.
- Runs as a non-root user, reads all secrets from environment variables, logs to stdout.
- Works on any container platform (Azure Container Apps, Google Cloud Run, AWS App Runner or ECS, Fly.io, Render, a plain VM with Docker).

**Non-goals**
- Running MongoDB inside the app container.
- Horizontal scaling or high availability. It stays possible (see §8), but isn't required yet.
- Choosing a hosting provider. §9 lists what the chosen platform must support.
- Replacing the local development setup. `localDevDocker/docker-compose.yml` and `ng serve` with its proxy stay as they are.

## 3. Image build

A multi-stage `Dockerfile` at the repo root. The build context is the root, so both `jlearningPortal/` and `backend/` are visible.

| Stage | Base image | Does |
| :--- | :--- | :--- |
| `model` | `alpine:3` | Downloads bge-small-en-v1.5 (`model.onnx`, `tokenizer.json`) at a pinned revision and checks both SHA-256 sums. Cached until the pinned values change. |
| `portal` | `node:24-alpine` (in Angular 22's supported Node range, and the version used locally) | `npm ci`, then `npx ng build` (production is the default configuration). Output: `dist/jlearningPortal/browser/` |
| `api` | `maven:3.9-eclipse-temurin-21` | `mvn -B -DskipTests package` (tests run in CI before the image is built, see §7). Output: `jlearning-web/target/jlearning-web-*.jar` |
| `runtime` | `eclipse-temurin:21-jre-jammy` (glibc, for ONNX Runtime) | Copies the jars, the portal files and the model, creates a non-root user, sets JVM flags and `EMBEDDING_ENABLED=true`, exposes 8080 |

See [Dockerfile](../Dockerfile). Pom files are copied before the sources, so Maven dependency downloads stay cached until a pom changes, and npm and Maven use BuildKit cache mounts.

A [.dockerignore](../.dockerignore) keeps the context small and the build reproducible: `**/node_modules`, `**/target`, `jlearningPortal/dist`, `.git`, `.angular`, `*.log`.

**Where the portal files live.** They are copied to `/app/static/` in the image and served with `spring.web.resources.static-locations=file:/app/static/`, rather than being packed into the jar's `classpath:/static`. That keeps the Maven build free of any Node step, so `mvn install` and the backend tests work exactly as today. (Alternative: a `frontend-maven-plugin` step that builds the portal into `jlearning-web`'s resources. It gives a single runnable jar outside Docker, but slows every backend build and couples Maven to Node. Not recommended now.)

**Optional later:** Spring Boot layered jars (`java -Djarmode=tools -jar app.jar extract --layers`) so a code-only change pushes a small layer instead of the ~45 MB jar.

## 4. Backend changes

All in `jlearning-web`, the composition root. No changes to core or infrastructure.

### 4.1 Serve the portal and let it through security

[SecurityConfiguration.java](../backend/jlearning-web/src/main/java/com/jlearning/web/config/SecurityConfiguration.java) ends with `.anyRequest().denyAll()`, so without a change every portal file would get a 401. A rule **before** `denyAll()` permits `GET` and `HEAD` requests outside the server paths, and only while the portal is enabled:

```java
.requestMatchers("/api/v1/**").hasAnyRole(Role.LEARNER.name(), Role.ADMIN.name())
.requestMatchers(request -> portal.enabled() && PortalRoutes.isPortalRequest(request)).permitAll()
.anyRequest().denyAll()
```

[PortalRoutes](../backend/jlearning-web/src/main/java/com/jlearning/web/portal/PortalRoutes.java) holds the one list of server paths (`api`, `actuator`, `v3/api-docs`, `swagger-ui`, `error`), shared by security, the fallback and the cache headers. Anything under `/api/` that isn't matched above still falls to `denyAll()`, so an unknown API path keeps returning 401/403, not the portal.

### 4.2 Deep-link fallback (SPA routing)

Angular routes such as `/search`, `/bookmarks`, `/podcasts/<id>` and `/admin/content-sources/<id>/edit` only exist in the browser. On refresh the server must answer them with `index.html`. Add a small `WebMvcConfigurer` (e.g. `PortalConfiguration`) that:

- serves files from `file:/app/static/` when the path matches a real file, and
- for any other `GET` whose path is not under `/api/`, `/actuator/`, `/v3/api-docs` or `/swagger-ui`, and whose last segment has no file extension, forwards to `/index.html`.

Implemented as [PortalResourceResolver](../backend/jlearning-web/src/main/java/com/jlearning/web/portal/PortalResourceResolver.java), a `PathResourceResolver` subclass that returns `index.html` when the requested file doesn't exist and the path is an Angular route. A request for a missing file like `/chunk-gone.js` gets a 404, not `index.html`, so a stale browser tab fails visibly instead of trying to run HTML as JavaScript. The resolver also checks that a file stays inside the portal directory. The resource chain's cache is off, because it never evicts and every distinct deep link would add an entry.

[PortalConfiguration](../backend/jlearning-web/src/main/java/com/jlearning/web/portal/PortalConfiguration.java) is conditional on `jlearning.portal.enabled` (only `true` in the `prod` profile), so the local `java -jar` + `ng serve` workflow is unaffected. The `prod` profile also sets `spring.web.resources.add-mappings: false`, so Spring Boot's own `/**` static handler doesn't compete with it.

### 4.3 Caching headers

The production build uses `outputHashing: all`, so:

| Path | `Cache-Control` |
| :--- | :--- |
| `index.html` (including every fallback response) | `no-cache` (always revalidate, so a deploy is picked up immediately) |
| Hashed files (`chunk-*.js`, `main-*.js`, `styles-*.css`, `media/*`) | `public, max-age=31536000, immutable` |
| `/api/**` | unchanged (no caching) |

The headers are set by [PortalCacheControlFilter](../backend/jlearning-web/src/main/java/com/jlearning/web/portal/PortalCacheControlFilter.java), which runs before Spring Security so Security's default `no-store` steps aside.

Response compression is on for text types, including `text/javascript`, which is how Tomcat labels the bundles.

### 4.4 A `prod` profile

[application-prod.yml](../backend/jlearning-web/src/main/resources/application-prod.yml) holds production defaults, so environment variables only carry secrets and per-environment values. It turns on the portal, trusts the platform proxy's forwarded headers, shuts down gracefully, compresses responses, empties the CORS list by default, turns Swagger off (`API_DOCS_ENABLED=true` turns it back on), and enables the liveness and readiness probes (readiness includes MongoDB). `PORT` overrides 8080.

Startup fails fast without the required secrets: `JWT_SECRET` is checked by [JwtProperties](../backend/jlearning-infrastructure/src/main/java/com/jlearning/infrastructure/security/JwtProperties.java) (at least 32 bytes), and the `prod` profile gives `MONGODB_URI` no default, so an unset URI is an unresolved placeholder instead of a quiet fallback to `localhost`.

### 4.5 Security headers

Spring Security's defaults already send `X-Content-Type-Options`, `X-Frame-Options` and HSTS (over HTTPS). Now that the API serves HTML, it also sends a `Content-Security-Policy-Report-Only` header: browsers log violations without blocking anything. The embedded YouTube player needs `frame-src https://www.youtube.com https://www.youtube-nocookie.com`, and feed artwork and enclosures load from arbitrary hosts (`img-src https:`, `media-src https:`). The build inlines one script (the critical-CSS loader in `index.html`), allowed by its SHA-256 hash, and inline styles are allowed for the critical CSS and the component styles Angular injects. Before enforcing it, check the browser console against real feeds, and recompute the hash if an Angular upgrade changes that inline script.

## 5. Configuration and secrets

The image holds no secrets and no per-environment values. The platform injects these:

| Variable | Required | Notes |
| :--- | :--- | :--- |
| `MONGODB_URI` | yes | Atlas `mongodb+srv://` URI with a database name, from the platform's secret store |
| `JWT_SECRET` | yes | ≥ 32 random bytes, from the secret store. Rotating it signs everyone out |
| `SEED_ADMIN_USERNAME`, `SEED_ADMIN_EMAIL`, `SEED_ADMIN_PASSWORD` | first deploy only | Skipped once any admin exists. Remove the password from the environment after first boot |
| `PORT` | no | Default 8080 |
| `INGESTION_CRON` | no | Default `0 0 2 * * *` UTC. `-` turns ingestion off (useful for a staging copy of production data) |
| `CORS_ALLOWED_ORIGINS` | no | Only if another origin (e.g. a future mobile web shell) calls the API |
| `API_DOCS_ENABLED` | no | `true` to expose Swagger UI in non-production environments |
| `OTEL_METRICS_EXPORT_ENABLED`, `OTEL_EXPORTER_OTLP_METRICS_ENDPOINT` | no | Ingestion metrics to a collector |
| `JAVA_TOOL_OPTIONS` | no | Override JVM flags without rebuilding |

## 6. Runtime behaviour

- **Port:** 8080, plain HTTP. TLS ends at the platform's ingress. `forward-headers-strategy` makes redirects and HSTS see the original `https` scheme.
- **Health probes:** liveness `GET /actuator/health/liveness`, readiness `GET /actuator/health/readiness` (readiness includes MongoDB). Both are already permitted in security. Use the platform's probes rather than a Dockerfile `HEALTHCHECK`, since the JRE image has no `curl`.
- **Startup:** the app builds Mongo indexes ([MongoIndexInitializer](../backend/jlearning-infrastructure/src/main/java/com/jlearning/infrastructure/persistence/MongoIndexInitializer.java)) and re-checks content items' copied source fields at startup. On a large catalogue that may take a while, so give the startup probe a generous timeout (e.g. 120 s).
- **Shutdown:** graceful, on SIGTERM. If ingestion is running, the ShedLock lock is released when the run ends, or expires after `lock-at-most-for` (2 h) if the container is killed. Platforms should allow ~30 s for graceful shutdown.
- **Memory:** 2 GB for the container. `MaxRAMPercentage=60` sizes the heap from the container limit and leaves room for the embedding model, which ONNX Runtime keeps outside the heap (about 300 MB).
- **CPU:** the embedding model uses half the CPUs by default (`EMBEDDING_THREADS`). One core embeds about 6–7 podcast episodes a second, so the first backfill of an existing catalogue takes minutes; later runs only embed new and changed items.
- **MongoDB:** Atlas with Vector Search (any tier, including M0/Flex). The app creates the `vx_content_item_embeddings` search index at startup. On plain MongoDB set `VECTOR_SEARCH_MODE=exact`.
- **Outbound network:** ingestion and feed validation fetch public RSS and YouTube URLs, so the container needs unrestricted outbound HTTPS. SSRF protection stays on (`allow-private-networks: false`). MongoDB Atlas needs either the platform's static egress IPs on its access list or private networking/peering.
- **Logs:** Logback to stdout as today. Optionally switch to JSON (Spring Boot 3.4+ `logging.structured.format.console=ecs`) so the platform's log search can filter by field.

## 7. Build and release pipeline

GitHub Actions, in [.github/workflows/ci.yml](../.github/workflows/ci.yml) (steps 1 and 2; deploy and rollback depend on the host):

1. **On every pull request:** `mvn -B verify` in `backend/`, and `npx ng test --watch=false` plus `npx ng build` in `jlearningPortal/`. Build the image without pushing, to catch Dockerfile breakage.
2. **On merge to `main`:** build the image and push it to GitHub Container Registry as `ghcr.io/<owner>/jlearning:<git-sha>` and `:main`. Scan it (e.g. Trivy) and fail on critical vulnerabilities.
3. **Deploy:** point the environment at the new `<git-sha>` tag. Staging first, then production by promotion of the same tag; never rebuild for production.
4. **Rollback:** redeploy the previous tag. Schema changes must therefore be backward compatible for one release (MongoDB makes this mostly natural: add fields, don't rename them in place).

Renovate (already in the stack) keeps the base images and the GitHub Actions versions current.

## 8. Scaling later

The image already supports more than one instance:

- Authentication is stateless JWT, so any instance can serve any request.
- Ingestion takes a ShedLock lock in MongoDB, so only one instance runs it even if every instance's scheduler fires.

One thing to fix before scaling out: the OPML import and **Run now** report progress per request, and anything held in memory between requests (if any) would break across instances. Check that before setting more than one replica.

## 9. Hosting requirements

Whatever platform is chosen must:

- run a Linux/amd64 container (add arm64 to the build if the platform needs it),
- keep **at least one instance running at all times**. The 02:00 ingestion runs in-process, so scale-to-zero (the Cloud Run and Container Apps default) would skip it. Either set minimum instances to 1, or keep scale-to-zero and have the platform's scheduler call `POST /api/v1/admin/ingestion/trigger` (which needs an admin token, so the in-process schedule is simpler),
- provide a secret store mapped to environment variables,
- terminate TLS with a custom domain,
- allow outbound internet access and a stable egress IP (or private link) for Atlas.

Azure Container Apps, Cloud Run, App Runner, Fly.io and Render all meet these. Pick based on where the Atlas cluster runs, to keep the database in the same region.

## 10. Risks and open questions

| # | Topic | Notes |
| :--- | :--- | :--- |
| 1 | **Embeddings (slice 4)** | **Done.** `bge-small-en-v1.5` runs in-process (ONNX Runtime with an own CLS-pooling adapter, not Spring AI's mean-pooling one), adds ~130 MB of model plus native libraries, uses the glibc `eclipse-temurin:21-jre-jammy` base and 2 GB of memory. The `model` stage downloads it at build time, pinned by revision and SHA-256, so containers never reach a model hub. See [semanticSearch.md](semanticSearch.md) §10. |
| 2 | **Swagger in production** | **Decided: off by default** (`API_DOCS_ENABLED=true` turns it on). |
| 3 | **Seed admin password** | It sits in the environment until removed. Alternative: a one-off `docker run ... --jlearning.seed-admin.only=true` job. |

## 11. Work breakdown

1. ✅ `Dockerfile` and `.dockerignore` at the repo root (§3).
2. ✅ `PortalConfiguration`: static files, deep-link fallback, cache headers (§4.2, §4.3). Unit tests: `PortalRoutesTest`, `PortalResourceResolverTest`, `PortalCacheControlFilterTest`.
3. ✅ Security rule for portal requests (§4.1). Checked against the running image: `/api/unknown` returns 401, `/podcasts/<id>` returns `index.html`, a missing chunk returns 404.
4. ✅ `application-prod.yml`; startup fails without `MONGODB_URI` or `JWT_SECRET` (§4.4).
5. ✅ CI workflow: test, build, scan, push (§7). Not yet run on GitHub.
6. ✅ README: environment variables and "Run the production image locally".
7. ⬜ Choose a host and write its deployment config (§9).
8. 🟡 CSP in report-only mode (done), then enforced (§4.5).
