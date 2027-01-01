#!/usr/bin/env bash
# ── Header ──────────────────────────────────────────────────────────────────
# Description: Empties the database by recreating the application's public schema.
#   A faster, narrower alternative to `deploy-and-run.sh --reset`: containers and volumes stay (seconds,
#   against about 7-10 minutes for a full wipe and rebuild).
#   Resets the application database via the DB container's own psql (docker exec): drops and recreates the public schema, so the application's next start applies every Liquibase changelog again, the configured administrator included.
#   Called by scripts/deploy-and-run/run.sh (--reset-only-db) and playwright/run.sh instead of each
#   keeping its own inline copy of this reset logic; also runnable standalone. Neither caller's
#   own orchestration (deploy timing, stop/restart around the reset) lives here -- this script
#   only does the reset itself; the application must be stopped while it runs. Auto-starts the DB container (via docker start, or docker
#   compose when the default one does not exist) if it isn't already running. Only a container that carries the
#   project label is reset, and it is chosen by name, never by the port it publishes.
# Usage: bash scripts/deploy-and-run/reset.sh [--container <name>]
#   --container <name>   DB container to exec into (default: $DB_CONTAINER env var, or advertisement-db
#                         if neither is set)
# Uses: bash, docker, docker compose (only if the default DB container does not exist, via
#   scripts/utils/ensure-docker-plugins.sh's ensure_docker_compose),
#   scripts/utils/agentic-output.sh (emit_agentic_success_block/emit_agentic_error_block),
#   scripts/utils/usage-error.sh (usage_error),
#   scripts/utils/docker-pull-retry.sh (docker_pull_missing_retry), scripts/utils/wait-for-db.sh
#   (wait_for_db_ready), scripts/utils/env-file.sh (load_env_defaults), scripts/utils/project-label.sh.
# Env: DB_CONTAINER (see Usage above), DB_NAME (experiments), DB_USER
#   (experiments_user) -- all may be exported directly by a caller, falling back to the repo-root
#   .env, then a hardcoded default.
# Input: repo source, .env (PROJECT_LABEL; DB_NAME/DB_USER fallback defaults), scripts/deploy-and-run/reset-clean.sql.
# Outputs: the public schema of the target DB container dropped and recreated empty (every table, with the Liquibase history).
#   Also prints a single-line AGENTIC_SUCCESS_BLOCK JSON marker on a clean finish, or an
#   AGENTIC_ERROR_BLOCK JSON marker (errorCategory/isRetryable/currentStep/description/
#   durationSeconds) on failure, for an AI agent reading raw script output to parse
#   machine-readable status instead of scraping free text.
# Returns: 0 on success; 2 on an unknown flag or --container without a value; 1 when the container lacks the
#   project label or a named one does not exist; non-zero on other errors (DB container not running or not ready
#   within 120 s, with its last log lines on stderr; psql failure).
# ────────────────────────────────────────────────────────────────────────────
set -euo pipefail
SECONDS=0

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT="$(cd "$SCRIPT_DIR/../.." && pwd)"
source "$ROOT/scripts/utils/agentic-output.sh"
source "$ROOT/scripts/utils/usage-error.sh"
source "$ROOT/scripts/utils/docker-pull-retry.sh"
source "$ROOT/scripts/utils/wait-for-db.sh"

trap '_rc=$?; echo ""; echo "=== FAILED (exit $_rc): database reset error ==="; emit_agentic_error_block "transient" "true" "reset" "Database reset failed with exit code $_rc -- DB container may not have become ready, or psql failed."; exit $_rc' ERR

# The repo-root .env defaults as ENV_<key>, so an already-exported override is never replaced.
source "$ROOT/scripts/utils/env-file.sh"
load_env_defaults
source "$ROOT/scripts/utils/project-label.sh"

DB_NAME="${DB_NAME:-${ENV_DB_NAME:-experiments}}"
DB_USER="${DB_USER:-${ENV_DB_USER:-experiments_user}}"

DEFAULT_CONTAINER=advertisement-db

refuse() {
  echo "ERROR: $2" >&2
  emit_agentic_error_block "validation" "false" "reset" "${2//\"/}"
  exit "$1"
}

CONTAINER="${DB_CONTAINER:-$DEFAULT_CONTAINER}"
while [ $# -gt 0 ]; do
  case "$1" in
    --container)
      [ -n "${2:-}" ] || usage_error scripts/deploy-and-run/reset.sh "--container needs a container name."
      CONTAINER="$2"
      shift 2
      ;;
    *) usage_error scripts/deploy-and-run/reset.sh "Unknown flag: $1" ;;
  esac
done

if docker container inspect "$CONTAINER" >/dev/null 2>&1; then
  [ -n "$(docker ps -aq --filter "name=^${CONTAINER}$" --filter "label=$PROJECT_LABEL")" ] \
    || refuse 1 "Container $CONTAINER does not carry the project label ($PROJECT_LABEL), so its database is not reset. If it is this project's, recreate it with the volumes kept: bash scripts/deploy-and-run.sh --restart-infra"
  if [ "$(docker inspect -f '{{.State.Status}}' "$CONTAINER")" != "running" ]; then
    echo "Starting $CONTAINER..."
    docker start "$CONTAINER"
    wait_for_db_ready "$CONTAINER" "$DB_USER" "$DB_NAME"
  fi
elif [ "$CONTAINER" != "$DEFAULT_CONTAINER" ]; then
  refuse 1 "DB container $CONTAINER does not exist."
else
  echo "No DB container found — starting via docker compose..."
  source "$ROOT/scripts/utils/ensure-docker-plugins.sh"
  ensure_docker_compose
  DB_IMAGE="$(docker compose --project-directory "$ROOT" -f "$ROOT/scripts/deploy-and-run/docker-compose.db.yml" config --images | head -1)"
  [ -n "$DB_IMAGE" ] || { echo "ERROR: DB image not resolved from docker-compose.db.yml (POSTGRES_IMAGE unset?)" >&2; exit 1; }
  docker_pull_missing_retry "$DB_IMAGE"
  docker compose --project-directory "$ROOT" -f "$ROOT/scripts/deploy-and-run/docker-compose.db.yml" up -d
  wait_for_db_ready "$CONTAINER" "$DB_USER" "$DB_NAME"
fi

docker cp "$SCRIPT_DIR/reset-clean.sql" "$CONTAINER:/tmp/reset-clean.sql"
docker exec "$CONTAINER" psql -U "$DB_USER" -d "$DB_NAME" -f /tmp/reset-clean.sql -q

echo "Database reset complete — schema recreated empty."
emit_agentic_success_block "reset"
