#!/usr/bin/env bash
# ── Header ──────────────────────────────────────────────────────────────────
# Description: Builds the application and restarts it locally with its database and file storage.
#   Full local deploy -- reuses scripts/build-and-test.sh's shared Maven-cache jar by
#   default: no Docker image is built at all, the jar is copied out of the Maven cache volume into
#   a volume of its own and `java -jar` runs it from there inside a plain eclipse-temurin:25-jre
#   container, so a later build cannot replace the jar of the running application. Starts all services on port
#   8081. A Liquibase checksum mismatch (a changeset edited in place instead of a new one added,
#   e.g. a removed FK constraint, while the local dev DB still has the old version applied) is
#   detected automatically and self-heals: wipes dev DB/SeaweedFS volumes and retries once, same as
#   --reset, no re-run needed -- dev-only, a real deployed database needs a proper migration, not a
#   wipe. See .claude/nav/adr-index.md for the reuse-jar rationale.
# Usage: bash scripts/deploy-and-run.sh [--reset] [--restart-infra] [--file] [--no-cache]
#   [--reset-only-db] [--with-tests] [--from-scratch] [--prune-all] [--dev-tools] [--security-debug] [--reuse-jar]
#   (no flags)       reuse scripts/build-and-test.sh's shared jar -- no Docker image built, no
#                    tests run, no data wipe -- start all services on port 8081
#   --reset          wipe DB/SeaweedFS volumes, then rebuild
#   --restart-infra  recreate the DB and SeaweedFS containers (volumes kept), then continue the normal deploy
#   --file           on failure print the app logs and the log path; with --from-scratch the image build
#                    output is filtered and written in full to /tmp/deploy.log
#   --no-cache       with --from-scratch: force rebuild ignoring Docker layer cache
#   --reset-only-db  recreate the empty public schema (reset-clean.sql) before starting the app, via reset.sh; the app then applies every changelog again
#   --with-tests     also run unit+integration tests as part of the build-and-test.sh reuse step
#                    (default: build only, no tests, for deploy speed)
#   --from-scratch   skip the build-and-test.sh reuse step; instead build a real, tagged image from
#                    the full multi-stage root Dockerfile in complete isolation (the old, pre-reuse
#                    behavior) -- needed when an actual portable image is required, not just a
#                    running local container
#   --dev-tools      start the app with MARKETPLACE_DEV_TOOLS_ENABLED=true so the developer-only API flow
#                    runner pages (REST and MCP) are served at /dev-tools/api-flows/ (off by default, never set in compose)
#   --security-debug start the app with LOGGING_LEVEL_ORG_SPRINGFRAMEWORK_SECURITY=DEBUG so every sign-in leaves a
#                    server trace (test stacks only, off by default, never set in compose)
#   --reuse-jar      skip the internal build and start from the marketplace-app.jar a build in the same
#                    pipeline already put into the Maven cache volume (for the CI's e2e stage);
#                    incompatible with --from-scratch and --with-tests
#   --prune-all      ALSO run `docker container prune -f` and `docker volume prune -f` after the
#                    build -- HOST-WIDE, not scoped to this app, will remove any other stopped
#                    container / unused volume on the machine. Opt-in only, never automatic -- see
#                    .claude/nav/adr-index.md for the incident that made this explicit.
# Uses: bash, docker, curl, docker buildx (--from-scratch only, via
#   scripts/utils/ensure-docker-plugins.sh's ensure_buildx), scripts/build-and-test.sh (unless
#   --from-scratch), scripts/deploy-and-run/reset.sh (with --reset-only-db),
#   scripts/utils/agentic-output.sh (emit_agentic_success_block/emit_agentic_error_block),
#   scripts/utils/session-id.sh, scripts/utils/project-label.sh, scripts/utils/docker-pull-retry.sh
#   (docker_pull_retry, docker_pull_missing_bases), scripts/utils/wait-for-db.sh (wait_for_db_ready), scripts/utils/clock-jump.sh
#   (clock_tick_start/clock_tick_check),
#   scripts/utils/seaweedfs-s3-config.sh and scripts/utils/seaweedfs-bucket.sh (their text runs inside
#   a SeaweedFS container), scripts/utils/env-file.sh (load_env_defaults), scripts/utils/usage-error.sh (usage_error).
# Env: NETWORK (default advertisement), DB_CONTAINER (advertisement-db), SEAWEEDFS_CONTAINER
#   (advertisement-seaweedfs), APP_CONTAINER (marketplace-app), APP_IMAGE (marketplace-app), DB_PORT
#   (5432), SEAWEEDFS_PORT (9000), SEAWEEDFS_CONSOLE_PORT (9333), APP_PORT (8081), DB_VOLUME
#   (advertisement_postgres_data), SEAWEEDFS_VOLUME (advertisement_seaweedfs_data), APP_JAR_VOLUME
#   (<APP_CONTAINER>-jar), SEAWEEDFS_IMAGE (default: the tag in docker-compose.seaweedfs.yml) -- all overridable;
#   scripts/ci/dagu/ci.yaml's e2e and api_flows steps set every one of them except APP_JAR_VOLUME and SEAWEEDFS_IMAGE for
#   their isolated stacks, a person running the script by hand sets none and gets the defaults shown. DB_NAME/DB_USER/DB_PASSWORD/
#   S3_ACCESS_KEY/S3_SECRET_KEY/S3_BUCKET/S3_REGION fall back to the repo-root .env, then a
#   hardcoded default. ADMIN_EMAIL and ADMIN_PASSWORD_HASH (the administrator the app creates once on an empty database) have no default: they come from the environment or the repo-root .env, like POSTGRES_IMAGE below. AUTH_SIGNING_KEY, AUTH_SIGNING_KEY_ID and AUTH_SITE_CLIENT_SECRET likewise have no default; AUTH_ISSUER defaults to the public address http://localhost:<APP_PORT>. POSTGRES_IMAGE has no default: it comes from the environment or the repo-root
#   .env, and the script stops with an error when neither has it.
#   MAVEN_CACHE_VOLUME (default maven-cache) -- name of the Docker volume the app jar is copied from.
# Input: repo source, .env (POSTGRES_IMAGE, ADMIN_EMAIL, ADMIN_PASSWORD_HASH, AUTH_SIGNING_KEY, AUTH_SIGNING_KEY_ID, AUTH_SITE_CLIENT_SECRET and the DB_*/S3_* fallback defaults, as the docker-compose
#   files read them),
#   the Maven cache Docker volume (its jar is copied into the app container's own <APP_CONTAINER>-jar volume
#   unless --from-scratch).
# Outputs: running marketplace-app container on APP_PORT (its REST write limit raised to 100000 per
#   minute and its registration limit to 100000 per hour, since e2e seeding and API flows exceed the production defaults) -- a real, separately
#   built and tagged "marketplace-app" image only with --from-scratch; the default path runs
#   `java -jar` inside a plain eclipse-temurin:25-jre container with no image of its own. Also
#   prints an AGENTIC_SUCCESS_BLOCK JSON marker at each of 4 step boundaries (infra, build,
#   start-container, start-application), or an AGENTIC_ERROR_BLOCK JSON marker
#   (errorCategory/isRetryable/currentStep/description/durationSeconds) on any failure path, for
#   an AI agent reading raw script output to parse machine-readable per-step status instead of
#   scraping free text.
#   An existing advertisement-db container is reused as-is, so a changed POSTGRES_IMAGE takes
#   effect only when the container is created again (--reset or --restart-infra); its volume
#   is mounted at /var/lib/postgresql, so a volume written by another PostgreSQL major version
#   needs --reset: before creating the DB container the run reads the volume's PostgreSQL major
#   version (a throw-away container of POSTGRES_IMAGE) and stops when it differs from the image's
#   (skipped for a tag that does not start with a number); a container that still exits at start
#   stops the run within seconds with its last log lines instead of waiting for it.
# Returns: 0 on success, non-zero on build/startup failure, a missing POSTGRES_IMAGE, ADMIN_EMAIL, ADMIN_PASSWORD_HASH, AUTH_SIGNING_KEY, AUTH_SIGNING_KEY_ID or AUTH_SITE_CLIENT_SECRET, a DB volume of
#   another PostgreSQL major version, or a DB container that is not running or not ready within 120 s; 2 on an
#   unknown flag, or when --reuse-jar is combined with --from-scratch or --with-tests.
# ────────────────────────────────────────────────────────────────────────────
set -euo pipefail
SECONDS=0

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
source "$ROOT/scripts/utils/session-id.sh"
LOG=/tmp/deploy.log

source "$ROOT/scripts/utils/agentic-output.sh"
source "$ROOT/scripts/utils/project-label.sh"
source "$ROOT/scripts/utils/docker-pull-retry.sh"
source "$ROOT/scripts/utils/wait-for-db.sh"
source "$ROOT/scripts/utils/clock-jump.sh"
source "$ROOT/scripts/utils/usage-error.sh"

# The repo-root .env defaults as ENV_<key>, so an already-exported override is never replaced.
source "$ROOT/scripts/utils/env-file.sh"
load_env_defaults

NETWORK="${NETWORK:-advertisement}"
DB_CONTAINER="${DB_CONTAINER:-advertisement-db}"
SEAWEEDFS_CONTAINER="${SEAWEEDFS_CONTAINER:-advertisement-seaweedfs}"
APP_CONTAINER="${APP_CONTAINER:-marketplace-app}"
APP_JAR_VOLUME="${APP_JAR_VOLUME:-${APP_CONTAINER}-jar}"
APP_IMAGE="${APP_IMAGE:-marketplace-app}"
DB_PORT="${DB_PORT:-${ENV_DB_PORT:-5432}}"
SEAWEEDFS_PORT="${SEAWEEDFS_PORT:-${ENV_S3_PORT:-9000}}"
SEAWEEDFS_CONSOLE_PORT="${SEAWEEDFS_CONSOLE_PORT:-9333}"
SEAWEEDFS_IMAGE="${SEAWEEDFS_IMAGE:-$(sed -n 's/^x-seaweedfs-image: &seaweedfs_image //p' "$ROOT/scripts/deploy-and-run/docker-compose.seaweedfs.yml" | tr -d '\r')}"
[ -n "$SEAWEEDFS_IMAGE" ] || { echo "ERROR: SeaweedFS image tag not found in docker-compose.seaweedfs.yml" >&2; exit 1; }
APP_PORT="${APP_PORT:-8081}"
AUTH_ISSUER="${AUTH_ISSUER:-http://localhost:$APP_PORT}"
DB_VOLUME="${DB_VOLUME:-advertisement_postgres_data}"
POSTGRES_IMAGE="${POSTGRES_IMAGE:-${ENV_POSTGRES_IMAGE:?POSTGRES_IMAGE is set neither in the environment nor in the repo-root .env}}"
SEAWEEDFS_VOLUME="${SEAWEEDFS_VOLUME:-advertisement_seaweedfs_data}"
DB_NAME="${DB_NAME:-${ENV_DB_NAME:-experiments}}"
DB_USER="${DB_USER:-${ENV_DB_USER:-experiments_user}}"
DB_PASSWORD="${DB_PASSWORD:-${ENV_DB_PASSWORD:-experiments_user_password}}"
S3_ACCESS_KEY="${S3_ACCESS_KEY:-${ENV_S3_ACCESS_KEY:-admin}}"
S3_SECRET_KEY="${S3_SECRET_KEY:-${ENV_S3_SECRET_KEY:-admin12345}}"
S3_BUCKET="${S3_BUCKET:-${ENV_S3_BUCKET:-advertisement}}"
S3_REGION="${S3_REGION:-${ENV_S3_REGION:-us-east-1}}"
ADMIN_EMAIL="${ADMIN_EMAIL:-${ENV_ADMIN_EMAIL:?ADMIN_EMAIL is set neither in the environment nor in the repo-root .env}}"
ADMIN_PASSWORD_HASH="${ADMIN_PASSWORD_HASH:-${ENV_ADMIN_PASSWORD_HASH:?ADMIN_PASSWORD_HASH is set neither in the environment nor in the repo-root .env}}"
AUTH_SIGNING_KEY="${AUTH_SIGNING_KEY:-${ENV_AUTH_SIGNING_KEY:?AUTH_SIGNING_KEY is set neither in the environment nor in the repo-root .env}}"
AUTH_SIGNING_KEY_ID="${AUTH_SIGNING_KEY_ID:-${ENV_AUTH_SIGNING_KEY_ID:?AUTH_SIGNING_KEY_ID is set neither in the environment nor in the repo-root .env}}"
AUTH_SITE_CLIENT_SECRET="${AUTH_SITE_CLIENT_SECRET:-${ENV_AUTH_SITE_CLIENT_SECRET:?AUTH_SITE_CLIENT_SECRET is set neither in the environment nor in the repo-root .env}}"

# ── Parse args ────────────────────────────────────────────────────────────────
MODE="default"
FILE_MODE=false
NO_CACHE=false
RESET_ONLY_DB=false
PRUNE_ALL=false
WITH_TESTS=false
FROM_SCRATCH=false
DEV_TOOLS=false
SECURITY_DEBUG=false
REUSE_JAR=false
for arg in "$@"; do
  case "$arg" in
    --reset)         MODE="reset" ;;
    --restart-infra) MODE="restart-infra" ;;
    --file)          FILE_MODE=true ;;
    --no-cache)      NO_CACHE=true ;;
    --reset-only-db) RESET_ONLY_DB=true ;;
    --prune-all)     PRUNE_ALL=true ;;
    --with-tests)    WITH_TESTS=true ;;
    --from-scratch)  FROM_SCRATCH=true ;;
    --dev-tools)     DEV_TOOLS=true ;;
    --security-debug) SECURITY_DEBUG=true ;;
    --reuse-jar)     REUSE_JAR=true ;;
    *) usage_error scripts/deploy-and-run/run.sh "Unknown flag: $arg" ;;
  esac
done

if $REUSE_JAR && { $FROM_SCRATCH || $WITH_TESTS; }; then
  echo "--reuse-jar cannot be combined with --from-scratch or --with-tests (it starts from a jar built earlier)." >&2
  exit 2
fi

CURRENT_STEP="deploy"

if $FILE_MODE; then
  trap '_rc=$?; echo ""; echo "=== FAILED (exit $_rc) ==="; echo "App logs:"; docker logs --tail=40 "$APP_CONTAINER" 2>/dev/null; echo "Full log: $LOG"; emit_agentic_error_block "transient" "true" "$CURRENT_STEP" "Deploy script failed with exit code $_rc -- see log above (full log: $LOG)."; exit $_rc' ERR
else
  trap '_rc=$?; echo ""; echo "=== FAILED (exit $_rc) ==="; docker logs --tail=20 "$APP_CONTAINER" 2>/dev/null; emit_agentic_error_block "transient" "true" "$CURRENT_STEP" "Deploy script failed with exit code $_rc -- see log above."; exit $_rc' ERR
fi

# ── Helper: pull image if not present locally ─────────────────────────────────
pull_if_missing() {
  local image="$1"
  if ! docker image inspect "$image" >/dev/null 2>&1; then
    echo "Pulling $image..."
    docker_pull_retry docker pull "$image"
  else
    echo "Image $image already present."
  fi
}

# ── Helper: ensure container is running ──────────────────────────────────────
ensure_running() {
  local name="$1"; shift
  local run_cmd=("$@")

  if docker container inspect "$name" >/dev/null 2>&1; then
    local status
    status=$(docker container inspect -f '{{.State.Status}}' "$name")
    if [ "$status" = "running" ]; then
      echo "Container $name already running."
    else
      echo "Starting $name..."
      docker start "$name"
    fi
  else
    echo "Creating $name..."
    "${run_cmd[@]}"
  fi
}

# ── Helper: wait for DB ───────────────────────────────────────────────────────
wait_for_db() {
  echo "Waiting for DB..."
  wait_for_db_ready "$DB_CONTAINER" "$DB_USER" "$DB_NAME"
  echo "DB ready."
}

# ── Helper: wait for SeaweedFS ────────────────────────────────────────────────
wait_for_seaweedfs() {
  echo "Waiting for SeaweedFS..."
  local end=$((SECONDS + 60))
  until curl -s --max-time 3 "http://localhost:$SEAWEEDFS_PORT/" >/dev/null 2>&1; do
    if [ $SECONDS -ge $end ]; then
      echo "SeaweedFS did not become ready within 60s." >&2
      return 1
    fi
    sleep 1
  done
  echo "SeaweedFS ready."
}

# ── Helper: ensure SeaweedFS bucket exists ───────────────────────────────────
configure_seaweedfs() {
  echo "Configuring SeaweedFS bucket..."
  docker rm -f seaweedfs-init 2>/dev/null || true
  set +e
  OUTPUT=$(docker run --rm --network "$NETWORK" -e S3_BUCKET="$S3_BUCKET" --entrypoint /bin/sh "$SEAWEEDFS_IMAGE" \
    -c "$(tr -d '\r' < "$ROOT/scripts/utils/seaweedfs-bucket.sh")
create_seaweedfs_bucket $SEAWEEDFS_CONTAINER:9333" 2>&1)
  RC=$?
  set -e
  if [ $RC -ne 0 ]; then
    echo "$OUTPUT" >&2
    echo "Bucket configuration failed." >&2
    return 1
  fi
  echo "Bucket OK."
}

# ── Helper: wipe DB/SeaweedFS/app containers and volumes ─────────────────────
reset_infra() {
  echo "Resetting all containers and volumes..."
  docker rm -f "$DB_CONTAINER" "$SEAWEEDFS_CONTAINER" "$APP_CONTAINER" 2>/dev/null || true
  docker volume rm "$DB_VOLUME" "$SEAWEEDFS_VOLUME" "$APP_JAR_VOLUME" 2>/dev/null || true
}

# ── Helper: stop when the DB volume holds another PostgreSQL major version than POSTGRES_IMAGE ──
check_db_volume_version() {
  local tag_part="${POSTGRES_IMAGE##*/}" image_major volume_major
  image_major=$(sed -nE 's/^[^:]*:([0-9]+).*/\1/p' <<<"$tag_part")
  [ -n "$image_major" ] || return 0
  volume_major=$(docker run --rm --entrypoint sh -v "$DB_VOLUME":/v "$POSTGRES_IMAGE" -c \
    'v=$(cat /v/PG_VERSION 2>/dev/null); [ -n "$v" ] || v=$(for d in /v/[0-9]*/docker; do [ -f "$d/PG_VERSION" ] && cat "$d/PG_VERSION"; done | sort -n | tail -1); echo "$v"')
  if [ -n "$volume_major" ] && [ "$volume_major" != "$image_major" ]; then
    echo "Volume $DB_VOLUME holds PostgreSQL $volume_major data but $POSTGRES_IMAGE needs major $image_major: run with --reset (this deletes the dev database)." >&2
    return 1
  fi
}

# ── Helper: bring up DB + SeaweedFS and wait until both are ready ───────────
start_infra() {
  docker network create "$NETWORK" 2>/dev/null || true

  pull_if_missing "$POSTGRES_IMAGE"
  pull_if_missing "$SEAWEEDFS_IMAGE"

  if docker volume inspect "$DB_VOLUME" >/dev/null 2>&1 && ! docker container inspect "$DB_CONTAINER" >/dev/null 2>&1; then
    check_db_volume_version
  fi

  ensure_running "$DB_CONTAINER" \
    docker run -d --name "$DB_CONTAINER" --network "$NETWORK" \
      --label "$PROJECT_LABEL" \
      -p "$DB_PORT":5432 \
      -e POSTGRES_DB="$DB_NAME" \
      -e POSTGRES_USER="$DB_USER" \
      -e POSTGRES_PASSWORD="$DB_PASSWORD" \
      -v "$DB_VOLUME":/var/lib/postgresql \
      "$POSTGRES_IMAGE"

  ensure_running "$SEAWEEDFS_CONTAINER" \
    docker run -d --name "$SEAWEEDFS_CONTAINER" --network "$NETWORK" \
      --label "$PROJECT_LABEL" \
      -p "$SEAWEEDFS_PORT":9000 -p "$SEAWEEDFS_CONSOLE_PORT":9333 \
      -v "$SEAWEEDFS_VOLUME":/data \
      -e S3_ACCESS_KEY="$S3_ACCESS_KEY" -e S3_SECRET_KEY="$S3_SECRET_KEY" -e S3_BUCKET="$S3_BUCKET" \
      --entrypoint /bin/sh "$SEAWEEDFS_IMAGE" -c "$(tr -d '\r' < "$ROOT/scripts/utils/seaweedfs-s3-config.sh")
        mkdir -p /etc/seaweedfs &&
        write_s3_config /etc/seaweedfs/s3.json &&
        weed server -dir=/data -s3 -s3.port=9000 -s3.config=/etc/seaweedfs/s3.json -ip.bind=0.0.0.0
      "

  wait_for_db
  wait_for_seaweedfs
  configure_seaweedfs
}

# ── Step 1: Infra ─────────────────────────────────────────────────────────────
CURRENT_STEP="infra"
echo ""
echo "=== Step 1: Infrastructure ==="

if [ "$MODE" = "reset" ]; then
  reset_infra
fi

if [ "$MODE" = "restart-infra" ]; then
  echo "Restarting infra containers (volumes preserved)..."
  docker rm -f "$DB_CONTAINER" "$SEAWEEDFS_CONTAINER" 2>/dev/null || true
fi

start_infra
emit_agentic_success_block "infra"

if $RESET_ONLY_DB; then
  echo "Resetting database (reset-clean.sql)..."
  DB_NAME="$DB_NAME" DB_USER="$DB_USER" bash "$ROOT/scripts/deploy-and-run/reset.sh" --container "$DB_CONTAINER"
fi

# ── Step 1.5: reuse build-and-test.sh's shared jar (skipped with --from-scratch) ──────────────
CURRENT_STEP="build"
if ! $FROM_SCRATCH && ! $REUSE_JAR; then
  echo ""
  echo "=== Step 1.5: Build via build-and-test.sh (shared maven-cache jar) ==="
  BUILD_AND_TEST_FLAGS=(--no-unit --no-integration)
  $WITH_TESTS && BUILD_AND_TEST_FLAGS=(--unit --integration)
  # Distinct container name so this call can run beside a direct build-and-test.sh run (see its Env doc).
  BUILD_CONTAINER_NAME="advertisement-build-only-deploy" bash "$ROOT/scripts/build-and-test.sh" "${BUILD_AND_TEST_FLAGS[@]}"
elif $REUSE_JAR; then
  echo "=== Step 1.5 skipped (--reuse-jar): starting from the marketplace-app.jar already in the shared maven-cache ==="
fi

# ── Step 2: Build (--from-scratch only; the default path needs no image build) ──
if $FROM_SCRATCH; then
  echo ""
  echo "=== Step 2: Build image ==="
  source "$ROOT/scripts/utils/ensure-docker-plugins.sh"
  ensure_buildx
  docker rm -f "$APP_CONTAINER" 2>/dev/null || true
  docker_pull_missing_bases "$ROOT/Dockerfile"

  BUILD_FLAGS=""
  $NO_CACHE && BUILD_FLAGS="--no-cache"

  if $FILE_MODE; then
    docker build --progress=plain $BUILD_FLAGS -f "$ROOT/Dockerfile" -t "$APP_IMAGE" "$ROOT" 2>&1 \
      | tee "$LOG" \
      | grep --line-buffered -E "^Step [0-9]+|^#[0-9]+ |Building .+\[[0-9]+/[0-9]+\]|BUILD (SUCCESS|FAILURE)|=== |ERROR|Successfully built"
  else
    docker build $BUILD_FLAGS -f "$ROOT/Dockerfile" -t "$APP_IMAGE" "$ROOT"
  fi

  # Only dangling images are pruned, so another stack's active image is never touched.
  docker image prune -f
fi

if $PRUNE_ALL; then
  echo ""
  echo "--prune-all: also removing every OTHER stopped container and unused volume on this" \
       "machine, not just this app's own (confirmed directly to affect an unrelated dev stack" \
       "if it happened to be stopped at the time -- see .claude/nav/adr-index.md)."
  docker container prune -f
  docker volume prune -f
fi

emit_agentic_success_block "build"

# ── Helper: start the app container ───────────────────────────────────────────
start_app_container() {
  docker rm -f "$APP_CONTAINER" 2>/dev/null || true
  RUN_FLAGS=(-d --name "$APP_CONTAINER" --network "$NETWORK" --label "$PROJECT_LABEL"
    -p "$APP_PORT":8080
    -e SPRING_PROFILES_ACTIVE=prod
    -e DB_HOST="$DB_CONTAINER" -e DB_PORT=5432 -e DB_NAME="$DB_NAME"
    -e DB_USER="$DB_USER" -e DB_PASSWORD="$DB_PASSWORD"
    -e S3_ENDPOINT="http://$SEAWEEDFS_CONTAINER:9000" -e S3_BUCKET="$S3_BUCKET"
    -e S3_ACCESS_KEY="$S3_ACCESS_KEY" -e S3_SECRET_KEY="$S3_SECRET_KEY"
    -e S3_REGION="$S3_REGION"
    -e S3_PUBLIC_URL="http://localhost:$SEAWEEDFS_PORT/$S3_BUCKET"
    -e APP_PUBLIC_URL="http://localhost:$APP_PORT"
    -e ADMIN_EMAIL="$ADMIN_EMAIL" -e ADMIN_PASSWORD_HASH="$ADMIN_PASSWORD_HASH"
    -e AUTH_ISSUER="$AUTH_ISSUER" -e AUTH_INTERNAL_BASE_URL=http://localhost:8080 -e AUTH_SIGNING_KEY="$AUTH_SIGNING_KEY" -e AUTH_SIGNING_KEY_ID="$AUTH_SIGNING_KEY_ID" -e AUTH_SITE_CLIENT_SECRET="$AUTH_SITE_CLIENT_SECRET"
    -e MARKETPLACE_RESTAPI_WRITELIMIT_MAXREQUESTS=100000
    -e MARKETPLACE_REGISTRATION_MAXPERHOUR=100000
    -e JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=50.0 -XX:+UseG1GC")
  if $DEV_TOOLS; then
    RUN_FLAGS+=(-e MARKETPLACE_DEV_TOOLS_ENABLED=true)
  fi

  if $SECURITY_DEBUG; then
    RUN_FLAGS+=(-e LOGGING_LEVEL_ORG_SPRINGFRAMEWORK_SECURITY=DEBUG)
  fi

  if $FROM_SCRATCH; then
    docker run "${RUN_FLAGS[@]}" "$APP_IMAGE"
  else
    # Copy the jar into a volume of this container's own so a later build cannot replace the running jar.
    docker volume rm "$APP_JAR_VOLUME" 2>/dev/null || true
    docker volume create "$APP_JAR_VOLUME" >/dev/null
    docker run --rm -v "${MAVEN_CACHE_VOLUME:-maven-cache}":/src:ro -v "$APP_JAR_VOLUME":/dst --entrypoint cp \
      eclipse-temurin:25-jre /src/artifacts/marketplace-app.jar /dst/marketplace-app.jar
    docker run "${RUN_FLAGS[@]}" \
      -v "$APP_JAR_VOLUME":/app \
      --entrypoint java \
      eclipse-temurin:25-jre \
      -jar /app/marketplace-app.jar
  fi
}

# ── Helper: wait for the app to start; returns 0 = started, 1 = Liquibase checksum mismatch, 2 = other failure ──
wait_for_app() {
  echo "Waiting for application to start..."
  local ticks=0
  clock_tick_start
  while true; do
    local logs
    logs=$(docker logs "$APP_CONTAINER" 2>&1)
    if grep -q "Started Application" <<<"$logs"; then
      return 0
    fi
    if grep -q "changesets check sum\|ValidationFailedException" <<<"$logs"; then
      return 1
    fi
    if [ "$(docker container inspect -f '{{.State.Running}}' "$APP_CONTAINER" 2>/dev/null)" != "true" ]; then
      return 2
    fi
    if [ "$ticks" -ge 90 ]; then
      return 2
    fi
    sleep 2
    ticks=$((ticks + 1))
    clock_tick_check 2
  done
}

# ── Step 3: Start application ─────────────────────────────────────────────────
echo ""
echo "=== Step 3: Start application ==="
CURRENT_STEP="start-container"
$FROM_SCRATCH || pull_if_missing "eclipse-temurin:25-jre"
start_app_container
emit_agentic_success_block "start-container"
CURRENT_STEP="start-application"

status=0
wait_for_app && status=0 || status=$?

if [ $status -eq 1 ]; then
  echo ""
  echo "Liquibase checksum mismatch detected -- a changeset was edited in place and the local" \
       "dev DB still has the old version applied (e.g. a removed FK constraint). This is" \
       "dev-only and always safe to auto-recover from: wiping DB/SeaweedFS volumes and retrying once."
  reset_infra
  start_infra
  start_app_container
  status=0
  wait_for_app && status=0 || status=$?
  if [ $status -ne 0 ]; then
    echo "=== FAILED: startup failed again after auto-reset ==="
    docker logs --tail=50 "$APP_CONTAINER"
    emit_agentic_error_block "validation" "false" "start-application" "Liquibase checksum mismatch persisted after automatic DB/SeaweedFS reset and retry -- requires manual investigation, not a transient failure."
    exit 1
  fi
elif [ $status -ne 0 ]; then
  echo "=== FAILED: startup timed out ==="
  docker logs --tail=50 "$APP_CONTAINER"
  emit_agentic_error_block "transient" "true" "start-application" "Application did not report 'Started Application' within the startup timeout."
  exit 1
fi

echo ""
echo "=== Application is ready at http://localhost:$APP_PORT ==="
emit_agentic_success_block "start-application"
