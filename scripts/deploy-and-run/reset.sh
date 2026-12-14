#!/usr/bin/env bash
# ── Header ──────────────────────────────────────────────────────────────────
# Description: Resets the application database via the DB container's own psql (docker exec): drops and recreates the public schema, so the application's next start applies every Liquibase changelog again, the configured administrator included.
#   Called by scripts/deploy-and-run/run.sh (--reset-only-db) and playwright/run.sh instead of each
#   keeping its own inline copy of this reset logic; also runnable standalone. Neither caller's
#   own orchestration (deploy timing, stop/restart around the reset) lives here -- this script
#   only does the reset itself; the application must be stopped while it runs. Auto-starts the DB container (via docker start, or docker
#   compose if none exists at all) if it isn't already running.
# Usage: bash scripts/deploy-and-run/reset.sh [--container <name>]
#   --container <name>   DB container to exec into (default: $DB_CONTAINER env var, or the first
#                         container publishing port 5432 if neither is set)
# Uses: bash, docker, docker compose (only if no DB container exists at all, via
#   scripts/utils/ensure-docker-plugins.sh's ensure_docker_compose),
#   scripts/utils/agentic-output.sh (emit_agentic_success_block/emit_agentic_error_block),
#   scripts/utils/docker-pull-retry.sh (docker_pull_missing_retry), scripts/utils/wait-for-db.sh
#   (wait_for_db_ready).
# Env: DB_CONTAINER (no default -- see Usage above), DB_NAME (experiments), DB_USER
#   (experiments_user) -- all may be exported directly by a caller, falling back to the repo-root
#   .env, then a hardcoded default.
# Input: repo source, .env (DB_NAME/DB_USER fallback defaults), scripts/deploy-and-run/reset-clean.sql.
# Outputs: the public schema of the target DB container dropped and recreated empty (every table, with the Liquibase history).
#   Also prints a single-line AGENTIC_SUCCESS_BLOCK JSON marker on a clean finish, or an
#   AGENTIC_ERROR_BLOCK JSON marker (errorCategory/isRetryable/currentStep/description/
#   durationSeconds) on failure, for an AI agent reading raw script output to parse
#   machine-readable status instead of scraping free text.
# Returns: 0 on success, non-zero on error (DB container not running or not ready within 120 s,
#   with its last log lines on stderr; psql failure).
# ────────────────────────────────────────────────────────────────────────────
set -euo pipefail
SECONDS=0

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT="$(cd "$SCRIPT_DIR/../.." && pwd)"
source "$ROOT/scripts/utils/agentic-output.sh"
source "$ROOT/scripts/utils/docker-pull-retry.sh"
source "$ROOT/scripts/utils/wait-for-db.sh"

trap '_rc=$?; echo ""; echo "=== FAILED (exit $_rc): database reset error ==="; emit_agentic_error_block "transient" "true" "reset" "Database reset failed with exit code $_rc -- DB container may not have become ready, or psql failed."; exit $_rc' ERR

# Load shared credential defaults from the repo-root .env into ENV_*-prefixed vars -- not
# exported/sourced directly, so an already-exported override is never clobbered (same pattern as
# scripts/deploy-and-run/run.sh).
if [ -f "$ROOT/.env" ]; then
  while IFS='=' read -r _env_key _env_value; do
    [[ "$_env_key" =~ ^[A-Za-z_][A-Za-z0-9_]*$ ]] || continue
    printf -v "ENV_$_env_key" '%s' "${_env_value%$'\r'}"
  done < <(grep -v '^\s*#' "$ROOT/.env" | grep -v '^\s*$')
fi

DB_NAME="${DB_NAME:-${ENV_DB_NAME:-experiments}}"
DB_USER="${DB_USER:-${ENV_DB_USER:-experiments_user}}"

CONTAINER="${DB_CONTAINER:-}"
NEXT=""
for arg in "$@"; do
  case "$NEXT" in
    container) CONTAINER="$arg"; NEXT=""; continue ;;
  esac
  case "$arg" in
    --container) NEXT=container ;;
  esac
done

[ -z "$CONTAINER" ] && CONTAINER=$(docker ps -a --filter "publish=5432" --format "{{.Names}}" | head -1)

if [ -n "$CONTAINER" ] && docker container inspect "$CONTAINER" >/dev/null 2>&1; then
  if [ "$(docker inspect -f '{{.State.Status}}' "$CONTAINER")" != "running" ]; then
    echo "Starting $CONTAINER..."
    docker start "$CONTAINER"
    wait_for_db_ready "$CONTAINER" "$DB_USER" "$DB_NAME"
  fi
else
  echo "No DB container found — starting via docker compose..."
  source "$ROOT/scripts/utils/ensure-docker-plugins.sh"
  ensure_docker_compose
  DB_IMAGE="$(docker compose --project-directory "$ROOT" -f "$ROOT/scripts/deploy-and-run/docker-compose.db.yml" config --images | head -1)"
  [ -n "$DB_IMAGE" ] || { echo "ERROR: DB image not resolved from docker-compose.db.yml (POSTGRES_IMAGE unset?)" >&2; exit 1; }
  docker_pull_missing_retry "$DB_IMAGE"
  docker compose --project-directory "$ROOT" -f "$ROOT/scripts/deploy-and-run/docker-compose.db.yml" up -d
  CONTAINER=$(docker ps -a --filter "publish=5432" --format "{{.Names}}" | head -1)
  wait_for_db_ready "$CONTAINER" "$DB_USER" "$DB_NAME"
fi

docker cp "$SCRIPT_DIR/reset-clean.sql" "$CONTAINER:/tmp/reset-clean.sql"
docker exec "$CONTAINER" psql -U "$DB_USER" -d "$DB_NAME" -f /tmp/reset-clean.sql -q

echo "Database reset complete — schema recreated empty."
emit_agentic_success_block "reset"
