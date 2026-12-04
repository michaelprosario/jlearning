#!/usr/bin/env bash
# Daily content ingestion with the jLearning ingestion console (docs/ingestionConsoleApp.md §9).
#
#   MONGODB_URI=... scripts/ingest-daily.sh [extra console options, e.g. --quiet]
#
# Environment:
#   MONGODB_URI      required: the same connection string the web app uses
#   INGEST_JAR       path to jlearning-ingest.jar   (default /opt/jlearning/jlearning-ingest.jar)
#   INGEST_LOG_DIR   where output and logs are kept (default /var/log/jlearning)
#   INGEST_KEEP_DAYS days of daily output to keep    (default 30)
#   JAVA             java binary                     (default java)
#
# Exit code is the console's: 0 ok, 1 failed, 2 usage, 3 partially failed, 4 already running,
# 5 source not ingestible, 6 embeddings turned off, 130 cancelled.
set -euo pipefail

: "${MONGODB_URI:?MONGODB_URI must be set}"
export MONGODB_URI
JAR="${INGEST_JAR:-/opt/jlearning/jlearning-ingest.jar}"
LOG_DIR="${INGEST_LOG_DIR:-/var/log/jlearning}"
KEEP_DAYS="${INGEST_KEEP_DAYS:-30}"
JAVA_BIN="${JAVA:-java}"

[[ -f "$JAR" ]] || { echo "ingest-daily: jar not found: $JAR" >&2; exit 1; }
mkdir -p "$LOG_DIR"
OUT="$LOG_DIR/ingest-$(date -u +%Y%m%d).log"

# Never two runs on this host. The ShedLock lock in MongoDB also covers other hosts and the web app.
exec 9>"$LOG_DIR/.ingest.lock"
if ! flock -n 9; then
  echo "ingest-daily: another run is already in progress on this host" >&2
  exit 4
fi

set +e
"$JAVA_BIN" -XX:+ExitOnOutOfMemoryError -jar "$JAR" --trigger=scheduled \
  --logging.file.name="$LOG_DIR/ingestion-console.log" "$@" 2>&1 | tee -a "$OUT"
code=${PIPESTATUS[0]}
set -e

find "$LOG_DIR" -maxdepth 1 -name 'ingest-*.log' -mtime +"$KEEP_DAYS" -delete 2>/dev/null || true
exit "$code"
