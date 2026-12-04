# jLearning: Ingestion console app (technical plan)

Status: implemented (2026-12-03) · Branch: `feat/ingestion-console-app` · Related: ING-01, ADM-03, ADM-05

## 1. Summary

Add a small Spring Boot **command-line app**, `jlearning-console`, that runs one ingestion
pass from a terminal and then exits. It reuses the existing ingestion use case
(`IngestContentSourcesHandler` → `IngestionRunner` → `SourceIngester`) and all infrastructure
adapters (MongoDB repositories, feed providers, ShedLock lock, ingestion log). It adds no new
ingestion logic.

An admin or a cron job can run it:

```bash
java -jar jlearning-ingest.jar                       # every active, ingestion-enabled source
java -jar jlearning-ingest.jar --source=<sourceId>   # one source
java -jar jlearning-ingest.jar status                # recent runs, then exit
```

As it runs, it prints one line per source to the console: which source it is working on, how
far through the run it is, the outcome and counts for each source, and a run summary at the end.
The exit code tells the scheduler how the run went.

The core needs two small additions: progress callbacks on `IngestionObserver` and a cooperative
cancellation signal, so that Ctrl-C ends the run cleanly instead of leaving the lock held.

## 2. Requirements → design

| Requirement | Design |
| :--- | :--- |
| Use existing core and infra libraries; reuse code | New Maven module that depends on `jlearning-core` and `jlearning-infrastructure` only. It calls `IngestContentSourcesHandler` and uses the existing Mongo, feed, lock and log adapters unchanged (§4). |
| Runnable from a terminal | Non-web Spring Boot app (`web-application-type: none`), packaged as an executable jar `jlearning-ingest.jar`. Runs one pass, then exits with a meaningful exit code (§5, §7). |
| Schedule a daily script (short term) | `scripts/ingest-daily.sh` wrapper plus cron / systemd-timer examples. The ShedLock lock already stops overlapping runs, including runs started from the web app (§9). |
| Console output gives the admin situational awareness | `ConsoleProgressObserver` prints a pre-flight header, one start line and one result line per source with position `[3/12]` and elapsed time, item failures, and a final summary. Framework logs go to a file so they don't clutter stdout (§6). |

## 3. Non-goals

- No new ingestion behaviour: same providers, retries, timeouts, upsert rules and log entries as the scheduled run.
- No interactive TUI or full-screen progress bars. Output stays line-oriented, so it reads the same in a terminal and in a cron log.
- No replacement of the in-app `IngestionScheduler`. The two can coexist (§9.3).
- No authentication. Running the jar needs shell access and the `MONGODB_URI`, which is the trust boundary (§10).

## 4. Module and wiring

### 4.1 New module `backend/jlearning-console`

```
backend/
  jlearning-core/            (unchanged layering)
  jlearning-infrastructure/
  jlearning-web/
  jlearning-console/         NEW: composition root for the CLI
    pom.xml                  depends on core + infrastructure; spring-boot-maven-plugin; finalName jlearning-ingest
    src/main/java/com/jlearning/console/
      IngestionConsoleApplication.java   non-web Spring Boot app, explicit scan (§4.2); answers --help/usage before Spring starts
      ConsoleConfiguration.java          wires SourceIngester, IngestionRunner, handlers, output and commands (§4.3)
      ConsoleRunner.java                 ApplicationRunner + ExitCodeGenerator: parses args, runs a command, keeps its exit code
      IngestCommand.java                 runs one pass: header, handler call, summary, exit code
      StatusCommand.java                 "status": prints recent runs via GetIngestionRunsHandler
      ConsoleArguments.java              record + parser over Spring's ApplicationArguments
      ConsoleProgressObserver.java       IngestionObserver → human-readable lines (§6)
      ConsolePrinter.java                stdout/stderr writer: timestamps, optional ANSI colour
      ExitCodes.java                     Result / RunStatus → process exit code (§7)
      GracefulShutdown.java              Ctrl-C / SIGTERM → cancel → wait → close context (§8)
    src/main/resources/application.yml       console defaults (§10)
    src/main/resources/application-prod.yml  MONGODB_URI required, log file in /tmp (the image's /app is read-only)
```

Add `<module>jlearning-console</module>` to `backend/pom.xml`, and
`jlearning-console` to its `dependencyManagement` if anything else will depend on it.

Dependencies: `jlearning-core`, `jlearning-infrastructure`, `spring-boot-starter` (no web, no
security), and `spring-boot-starter-test` for tests. **No new third-party libraries.** Spring's
`ApplicationArguments` is enough to parse `--source=…`. Add picocli only if the command set grows.

### 4.2 What the console loads from infrastructure

`JLearningApplication` sits in the root package and scans everything. The console must not do
that, because some infrastructure beans are web-only or would misbehave:

| Infra bean | In the console? | Why |
| :--- | :--- | :--- |
| `persistence.*` (Mongo repositories, MapStruct mappers, `MongoIndexInitializer`) | **Yes** | Runs, items, sources and the log are stored here. The index initializer is idempotent. |
| `feed.*` (RSS/Atom/YouTube providers, `SafeHttpFetcher`, SSRF `AddressPolicy`) | **Yes** | Feed fetching. |
| `ingestion.ShedLockIngestionLock`, `IngestionInfrastructureConfiguration`, `IngestionProperties` | **Yes** | The same lock (`content-ingestion`) as the web app, so the two never run at once. |
| `ingestion.MetricsIngestionObserver` | **Yes** (with a `SimpleMeterRegistry`) | Its WARN lines and run summary go to the log file. Metrics are kept in memory and discarded: a 1-minute OTLP step is pointless for a short-lived process. |
| `common.SystemClock`, `common.UuidV7IdGenerator` | **Yes** | |
| `ingestion.IngestionScheduler` | **No** | The console runs once on demand. Also disabled by `jlearning.ingestion.cron: "-"`. |
| `ingestion.ExecutorBackgroundTasks` | No (harmless) | Only `BackgroundIngestion` uses it, and the console doesn't wire that. |
| `security.*` (`JwtConfiguration`, `JwtTokenIssuer`, `BCryptPasswordHasher`) | **No** | `JwtProperties` throws without a 32-byte `JWT_SECRET`. The console must not need that secret. |
| `persistence.ContentItemSourceBackfill` (ApplicationRunner) | **Exclude** | A one-off web start-up migration. Not the console's job, and it would delay every run. |

```java
@SpringBootConfiguration
@EnableAutoConfiguration
@ComponentScan(basePackages = {"com.jlearning.console", "com.jlearning.infrastructure"},
               excludeFilters = { com.jlearning.infrastructure.security.* (regex),
                                  IngestionScheduler, ContentItemSourceBackfill })
@EnableMongoRepositories(basePackages = "com.jlearning.infrastructure.persistence")
@EntityScan("com.jlearning.infrastructure.persistence")
public class IngestionConsoleApplication {
    public static void main(String[] args) {
        SpringApplication app = new SpringApplication(IngestionConsoleApplication.class);
        app.setWebApplicationType(WebApplicationType.NONE);
        app.setRegisterShutdownHook(false);          // §8: we close the context ourselves
        System.exit(SpringApplication.exit(app.run(args)));
    }
}
```

`@EnableMongoRepositories` and `@EntityScan` are needed because Spring Data's default base package is
the application class's package (`com.jlearning.console`), not infrastructure. `@SpringBootApplication`
is not used, because its own `@ComponentScan` can't be combined with the exclude filters above.

### 4.3 Use-case wiring

The ingestion beans in `jlearning-web/.../UseCaseConfiguration` (`SourceIngester`,
`IngestionRunner`, `IngestContentSourcesHandler`, `GetIngestionRunsHandler`) are plain
`new` calls. **Decision:** declare the four beans again in `ConsoleConfiguration`.
That is about 25 lines and keeps each composition root self-contained, as Clean Architecture
expects. The alternative, moving them into a shared `@Configuration` in infrastructure, would put
use-case wiring in the adapter layer just to save that duplication.

The console's `IngestionRunner` gets a **composite observer** (§5.1) made of
`MetricsIngestionObserver` and `ConsoleProgressObserver`.

## 5. Core changes (small, backwards compatible)

### 5.1 Progress callbacks on `IngestionObserver`

Today the observer only hears `runFinished` and `entriesProduced`, so nothing can report live
progress. Add **default no-op** methods, so `MetricsIngestionObserver` and the test fakes
compile unchanged:

```java
/** The run is about to ingest {@code sourceCount} sources (known after the scope is resolved). */
default void runStarted(IngestionRun run, int sourceCount) { }

/** Source {@code position} of {@code total} (1-based) is about to be fetched. */
default void sourceStarted(IngestionRun run, ContentSource source, int position, int total) { }

/** A source was skipped because it was paused or deactivated after the run began. */
default void sourceSkipped(IngestionRun run, UUID sourceId, int position, int total) { }

/** A source finished, with its counts, status and errors. */
default void sourceFinished(IngestionRun run, SourceRunResult result, int position, int total) { }

/** Calls each observer in turn; one observer throwing never stops the others. */
static IngestionObserver composite(IngestionObserver... observers) { ... }
```

In `IngestionRunner.execute`, resolve `targets(run)` once, call `runStarted`, and in the loop call
`sourceStarted`, `sourceSkipped` or `sourceFinished`. Wrap every call in the same
"observers never change the outcome" `try/catch` the runner already uses for `runFinished`. Add a
small private `notify(Runnable)` helper so the loop stays readable. `runFinished` now goes through the
same helper.

### 5.2 Cooperative cancellation

Today, killing the process mid-run leaves the run `RUNNING` and the ShedLock lease held until
`lock-at-most-for` (2h). Every later run, scheduled or "Run now", fails with "Ingestion already
running" until then. A terminal app will be Ctrl-C'd, so v1 handles this:

```java
// core/ingestion/port
@FunctionalInterface
public interface CancellationSignal {
    CancellationSignal NONE = () -> false;
    boolean isCancellationRequested();
}
```

- `CancellationSignal` lives in `core/ingestion/port`.
- `IngestionRunner.execute(StartedRun, CancellationSignal)` checks the signal **between sources**,
  never in the middle of one, so a source's upserts and health update stay consistent. When it
  is set, the runner aborts the run with `"Cancelled by operator after N of M sources."` (status
  `FAILED`, results so far kept). The existing `finally` saves the run and releases the lock.
  The current `execute(StartedRun)` delegates with `CancellationSignal.NONE`. The reason text comes from
  `IngestionRunner.cancelledReason(done, total)`.
- `IngestContentSourcesHandler.handle(command, CancellationSignal)` overload. The single-argument
  `handle` keeps its behaviour, so `IngestionScheduler` doesn't change.
- No new `RunStatus` value. The UI already shows `FAILED` runs with their reason. A `CANCELLED`
  status can come later if admins want to filter on it (§12).

### 5.3 Command input

The console sends the existing `IngestContentSourcesCommand(trigger, sourceId, triggeredBy = null)`.
Trigger mapping:

| How the console was started | `IngestionTrigger` |
| :--- | :--- |
| `--trigger=scheduled` (what `ingest-daily.sh` passes) | `SCHEDULED` |
| default (an admin typing the command) | `MANUAL` |

Both values already exist, so the run history and ingestion log filters (ADM-03, ADM-05) work
unchanged. Console runs show up in the portal like any other run.

## 6. Console output (situational awareness)

### 6.1 Example: interactive run

This is a real run against the local dev database, in the plain output used for pipes and cron, with
the heartbeat set to 2s to show it. In a terminal, `>`/`OK`/`304`/`FAIL`/`WARN`/`SKIP`/`...` become
coloured `▶ ✔ ↺ ✖ ⚠ – …`.

```
jLearning ingestion · 2026-12-03 12:13:00 UTC
  Database   mongodb://localhost:27017/jlearning
  Scope      all active, ingestion-enabled sources
  Trigger    SCHEDULED
  Log file   logs/ingestion-console.log

12:13:01  Run 01a23bd2-7fe6-73da-9d0e-bbb2ed28bab7 started: 38 sources to ingest
12:13:01  [ 1/38] > .NET Rocks! (RSS)
12:13:03  [ 1/38] ... still working on .NET Rocks! (2s)
12:13:10  [ 1/38] OK .NET Rocks! · 2025 skipped · 9.3s
12:13:10  [ 2/38] > 10 Minute Teacher Podcast with Cool Cat Teacher (RSS)
12:13:18  [ 2/38] OK 10 Minute Teacher Podcast with Cool Cat Teacher · +3 added · 1037 skipped · 7.5s
12:13:18  [ 3/38] > Agile Mentors Podcast (RSS)
12:13:18  [ 3/38] 304 Agile Mentors Podcast · not modified (304) · 710ms
12:13:22  [ 7/38] > CodeNewbie (RSS)
12:13:23  [ 7/38] OK CodeNewbie · +1 added · 2 updated · 365 skipped · 642ms
...
```

The summary, as in the unit tests, for a run with failures:

```
WARN Run 01a23bd2-… PARTIALLY_FAILED in 2m 36s
  Sources    2 processed · 1 failed
  Items      14 added · 6 updated · 388 skipped · 2 failed
  Failures   Kotlin Weekly: item "Ep. 41": missing enclosure URL
             Inside Java: HTTP 503
  Details    portal: Admin › Ingestion › Runs, run 01a23bd2-…
             log file: logs/ingestion-console.log
Exit code 3 (partially failed)
```

"Skipped" items are unchanged entries, the same word the portal's run pages use.

### 6.2 Rules

- **One line per event, each with a timestamp.** It reads the same live in a terminal and in a cron log file.
- **Position `[n/total]` on every source line**, so the admin always knows how far the run is.
- **Heartbeat:** if a source takes longer than 30s (`jlearning.console.heartbeat`), print
  `… still working on <source> (Ns)` every 30s. A single daemon `ScheduledExecutorService` inside
  `ConsoleProgressObserver` does this, started in `sourceStarted` and cancelled when the source's
  entries or result arrive. It says "working on" because a big feed spends time saving as well as fetching. Sources can take up to
  `source-timeout` (60s) plus retries, and this tells the admin the process isn't hung.
- **Item-level failures** come from `entriesProduced` and are printed indented under their source.
  Added and updated items are printed only with `--verbose`.
- **Colour and glyphs only on a TTY** (`System.console() != null`) and only when `NO_COLOR` is unset.
  Otherwise plain ASCII (`OK`, `FAIL`, `304`, `SKIP`), which is safe for cron mail and log files.
- **stdout** carries progress and the summary. **stderr** carries usage errors, "already running"
  and fatal start-up errors.
- **Credentials are never printed:** user and password are masked in the Mongo URI.
- **Framework logging goes to a file:** `logging.threshold.console: OFF` and
  `logging.file.name: ${INGEST_LOG_FILE:logs/ingestion-console.log}`. The Spring banner is off.
  `--verbose` sets the console threshold back to `INFO` for troubleshooting.
- **Start-up failures** (MongoDB unreachable, bad configuration) would otherwise be silent, because
  console logging is off. `main` catches them and prints the root cause and the log file path to stderr.
- **When another run holds the lock,** the console also prints which run that is and when it started.

### 6.3 Flags

| Flag | Meaning |
| :--- | :--- |
| `--source=<uuid>` | Ingest one source (same validation as "Run now": it must exist, be active and be enabled). |
| `--trigger=scheduled\|manual` | Run trigger recorded on the run (default `manual`). |
| `--verbose` | Also print added and updated items, and framework INFO logs. |
| `--quiet` | Print only the final summary and errors (good for cron mail). |
| `status [--limit=N]` | Print the last N runs (default 5) with status, totals and duration via `GetIngestionRunsHandler`, then exit 0. Shows whether a run is in progress right now. |
| `--help` | Usage text, then exit 0. Answered, like usage errors, before Spring starts, so it needs no database. |
| `--<spring.property>=…` | Any option with a dot in its name (`--logging.file.name=…`, `--jlearning.console.heartbeat=5s`) is passed to Spring, and the console's own parser ignores it. |

## 7. Exit codes

| Code | When | Cron or ops reaction |
| :--- | :--- | :--- |
| `0` | Run `SUCCEEDED` (includes all sources `NOT_MODIFIED`), or `status` / `--help` | none |
| `1` | Run `FAILED` (aborted unexpectedly), or a fatal start-up error (Mongo unreachable, bad config) | alert |
| `2` | Usage error: unknown flag, malformed UUID | fix the script |
| `3` | Run `PARTIALLY_FAILED`: some sources or items failed | warn, check the ingestion log |
| `4` | Lock busy: "Ingestion already running" (`ErrorType.CONFLICT`) | usually fine, another instance is running it |
| `5` | `--source` not found, inactive or paused (`NOT_FOUND` / `INVALID`) | fix the script or the source |
| `6` | `embed`: embeddings are turned off (`ErrorType.UNAVAILABLE`) | set `EMBEDDING_ENABLED` / `EMBEDDING_MODEL_DIR` |
| `130` | Cancelled by Ctrl-C / SIGTERM (§8) | none if intended |

`ExitCodes` is a pure function `(Result<IngestionRunView>) → int`, so it is trivially unit-tested.
`IngestCommand` implements `ExitCodeGenerator`, and `main` passes the code to `System.exit`.

### 7.1 Embeddings (slice 4)

Every `ingest` pass ends with the embedding phase (docs/semanticSearch.md §6) and prints one line for it, e.g. `✔ Embeddings: 120 embedded, 4,310 already current, 0 failed (BAAI/bge-small-en-v1.5@5c38ec7, 41s)`. `embed [--all]` runs only that step, over the waiting items or (`--all`) every item, with a progress line per batch; it exits `0`, `3` (some items failed), `4` (another embedding pass holds the lock), `6` (embeddings off) or `130` (cancelled). Its counts are not recorded as an ingestion run.

## 8. Shutdown and cancellation

1. `main` turns off Spring's own shutdown hook (`setRegisterShutdownHook(false)`). Otherwise the
   JVM could close the Mongo client before the runner saves the aborted run and releases the lock.
2. `GracefulShutdown` registers a JVM shutdown hook, which handles both SIGINT (Ctrl-C) and SIGTERM.
   The hook:
   - sets the `AtomicBoolean` behind the `CancellationSignal` and prints `Cancelling after the current source…`;
   - waits for the run to finish, up to `source-timeout + 30s` (90s by default). `source-timeout` is
     already the per-source budget including retries, and the 30s covers saving the items;
   - closes the Spring context.
3. The runner finishes the current source, aborts the run, saves it and releases the lock, so the
   next run can start at once.
4. If the wait times out, or SIGKILL is used, we are back to today's behaviour: the lock expires after
   `lock-at-most-for`, and the next run's `closeAbandonedRuns` marks the run `INTERRUPTED`. The
   README will document this.

## 9. Scheduling (short term)

### 9.1 Wrapper script `scripts/ingest-daily.sh`

```bash
#!/usr/bin/env bash
# Daily ingestion. Env: MONGODB_URI (required), INGEST_JAR, INGEST_LOG_DIR.
set -euo pipefail
JAR="${INGEST_JAR:-/opt/jlearning/jlearning-ingest.jar}"
LOG_DIR="${INGEST_LOG_DIR:-/var/log/jlearning}"
mkdir -p "$LOG_DIR"
OUT="$LOG_DIR/ingest-$(date -u +%Y%m%d).log"

# flock: never two runs on this host. The ShedLock lock covers other hosts and the web app.
exec 9>"$LOG_DIR/.ingest.lock"
flock -n 9 || { echo "ingest already running on this host" >&2; exit 4; }

set +e
java -XX:+ExitOnOutOfMemoryError -jar "$JAR" --trigger=scheduled \
  --logging.file.name="$LOG_DIR/ingestion-console.log" 2>&1 | tee -a "$OUT"
code=${PIPESTATUS[0]}
set -e
find "$LOG_DIR" -name 'ingest-*.log' -mtime +30 -delete   # keep 30 days
exit "$code"
```

### 9.2 Schedulers

- **cron** (host in UTC): `15 2 * * * MONGODB_URI=... /opt/jlearning/scripts/ingest-daily.sh`.
  Cron mails the stdout. Use `--quiet` in the script if the mail is too long.
- **systemd timer** (preferred on Linux hosts): `jlearning-ingest.service` (`Type=oneshot`,
  `EnvironmentFile=/etc/jlearning/ingest.env`, `SuccessExitStatus=3 4` so partial and busy runs
  don't mark the unit failed) and `jlearning-ingest.timer` (`OnCalendar=*-*-* 02:15:00 UTC`,
  `Persistent=true` so a missed run catches up after a reboot). Output goes to the journal
  (`journalctl -u jlearning-ingest`).
- **Docker** (matches `docs/deploymentTechPlan.md`): copy `jlearning-ingest.jar` into the same
  runtime image at `/app/ingest.jar`. Run it with
  `docker run --rm -e MONGODB_URI=... --entrypoint java jlearning -jar /app/ingest.jar --trigger=scheduled`,
  or with a `docker-compose.yml` service under `profiles: [tools]` started by `docker compose run --rm ingest`.

### 9.3 Coexisting with the in-app schedule

The web app already ingests daily at 02:00 UTC (`INGESTION_CRON`). If both are left on, the lock
makes the second one skip (exit 4), so nothing breaks, but the result is confusing.
**Recommendation:** when the external schedule is in use, set `INGESTION_CRON=-` on the web app
and schedule the console at the same time. "Run now" and first ingestion of new sources still
work in the web app.

## 10. Configuration and security

- **Configuration:** the console needs `spring.data.mongodb.*`, `jlearning.feed.fetch.*` and
  `jlearning.ingestion.*`, which today live only in the web module's `application.yml`.
  **Recommendation:** move those three blocks into
  `jlearning-infrastructure/src/main/resources/jlearning-infrastructure.yml`, and add
  `spring.config.import: classpath:jlearning-infrastructure.yml` to both apps. This gives one
  source of truth for timeouts, retries and the SSRF policy. The console's own `application.yml`
  then adds only: `spring.main.web-application-type: none`, `spring.main.banner-mode: off`,
  `jlearning.ingestion.cron: "-"`, the logging settings from §6.2, and `jlearning.console.heartbeat: 30s`.
- **Environment:** `MONGODB_URI` (required), plus optional `INGESTION_LOG_ENABLED` and `INGEST_LOG_FILE`.
  `JWT_SECRET` and the seed-admin variables are **not** needed.
- **Security:** the console bypasses the API's ADMIN role check by design. Whoever has
  `MONGODB_URI` can already change all data, so the jar grants nothing new. The SSRF guard
  (`allow-private-networks: false`) stays on, so the console can't be used to reach internal hosts
  any more than the web app can. Keep `MONGODB_URI` in a root-readable env file
  (`/etc/jlearning/ingest.env`, mode 600), not on the command line, where `ps` would show it.

## 11. Testing

Per the project rules, unit tests cover the core logic, with only light integration testing.

**Core (`jlearning-core`, JUnit, existing in-memory fakes):**
- `IngestionRunnerTest`: `runStarted` reports the right total. `sourceStarted` and
  `sourceFinished` fire in order with positions 1..n. A source paused mid-run triggers
  `sourceSkipped`. An observer that throws in any callback changes neither the run nor its saved state.
- `IngestionRunnerTest`: cancellation requested after source 2 of 4 → 2 results, run `FAILED` with
  the "Cancelled by operator after 2 of 4 sources." reason, lock released (`FakeIngestionLock`), and
  log entries for the first two sources stored.
- `IngestionObserverTest`: `composite` calls every observer even when one throws.
- `IngestContentSourcesHandler`: the overload passes the signal through, and the single-argument form is unchanged.

**Console (`jlearning-console`, plain JUnit, no Spring context):**
- `ConsoleArgumentsTest`: flags, defaults, bad UUID → usage error.
- `ExitCodesTest`: every row of §7.
- `ConsoleProgressObserverTest`: writes to a `StringWriter`-backed `ConsolePrinter` with a fixed
  clock. Checks plain vs. ANSI output, `--quiet`/`--verbose`, the summary block, and that the Mongo URI is masked.

**Manual smoke test (documented in README):** `docker compose up mongodb`, add two sources in the
portal, run the jar, and check the run appears in Admin › Ingestion with trigger `MANUAL`. Then
press Ctrl-C mid-run and confirm an immediate re-run is not blocked.

## 12. Risks and open questions

| Item | Note / proposal |
| :--- | :--- |
| Config drift between web and console | Fixed by the shared `jlearning-infrastructure.yml` (§10). If we defer that, add a test that compares the two YAML trees. |
| Infra beans added later break the console (e.g. a new web-only `@Component`) | The explicit exclude list in §4.2. A start-up smoke test of `IngestionConsoleApplication` against an embedded or Testcontainers Mongo would catch it. That's optional, because the team prefers fewer integration tests. |
| Long runs and the 2h `lock-at-most-for` | Unchanged from today. The console's summary shows the run's duration, so the trend is visible. |
| `CANCELLED` as its own `RunStatus`? | Not in v1 (reuses `FAILED` + reason). Revisit if admins want to filter on it. |
| `--source` by name instead of UUID? | Nice to have. Could reuse `SearchContentSourcesAdminHandler`. Deferred. |
| Metrics from console runs | Discarded in v1 (in-memory registry). If needed, push once at exit through the OTLP registry, with `step` set to flush on close. |

## 13. Verification (done)

- `mvn install` in `backend/`: 420 tests pass (core 273, of which 7 are new; infrastructure 74; web 55; console 18).
- Against the local dev MongoDB, which holds 38 real RSS sources:
  - a single-source run exits 0;
  - a full run interrupted with SIGINT ends "Cancelled by operator after 1 of 38 sources." with exit 130, and an immediate re-run starts without waiting for the lock;
  - a second console started during a run exits 4 and names the run holding the lock;
  - `status` shows the in-progress run;
  - `--help` and usage errors exit 0 and 2 without connecting to MongoDB;
  - `ingest-daily.sh` writes its dated output file and the framework log, and fails fast without `MONGODB_URI`.
- The web app starts on the shared `jlearning-infrastructure.yml` and connects to MongoDB. With the
  `prod` profile, `application-prod.yml` still overrides the imported `MONGODB_URI` default.

## 14. Work breakdown (all done)

1. **Core:** observer progress callbacks + `composite` + runner calls + tests (§5.1).
2. **Core:** `CancellationSignal`, `execute`/`handle` overloads + tests (§5.2).
3. **Infra/web:** move shared config into `jlearning-infrastructure.yml` and import it from web. Check the web app still starts (§10).
4. **Console module:** pom, application class with scan exclusions, use-case wiring, `IngestCommand`, `ExitCodes`, `ConsoleArguments` + tests (§4, §7).
5. **Console output:** `ConsolePrinter`, `ConsoleProgressObserver` (heartbeat, TTY detection, quiet/verbose) + tests (§6).
6. **Shutdown:** `GracefulShutdown` and manual Ctrl-C check (§8).
7. **`status` command** (§6.3).
8. **Scheduling:** `scripts/ingest-daily.sh`, systemd unit and timer examples, Dockerfile copy of the jar, compose `tools` profile (§9).
9. **Docs:** README section "Running ingestion from the command line", env variables, exit codes, the `INGESTION_CRON=-` recommendation.
