#!/usr/bin/env bash
# ── Header ──────────────────────────────────────────────────────────────────
# Description: Runs Playwright tests inside the reused `pw-runner` Docker container -- ensures
#   marketplace-app is running (starts it and waits if stopped), resets the DB schema only with
#   --reset-db-schema (stops the app around the reset, restarts it after), syncs spec/flow/helper
#   files, playwright.config.js and scenario-reporter.js into the container via `docker cp` (volume mounts don't work when
#   the caller is itself a container), runs the tests, then copies the HTML report and the scenarios page back out.
#   Reuses `pw-runner` across calls (recreated from the pinned image when it is not running) -- the `playwright`/`@playwright/test` npm packages are only
#   installed once (skipped on later runs if already present), and the pinned npm package version
#   must match the container's own pre-baked Playwright browser version (both hardcoded here as
#   PLAYWRIGHT_VERSION -- bump both together, never independently).
# Usage: bash playwright/run.sh [scenario ...] [--ux] [--full] [--lint] [--grep <pattern>] [--workers <n>] [--repeat-each <n>] [--reset-db-schema]
#   (no scenario)         run every *.spec.js file
#   e2e                   run all e2e specs (skips the --full blocks by default)
#   e2e --full            run e2e specs including the --full blocks
#   <spec-name> ...       run one or several spec files by name (with or without .spec.js) in one run; e2e cannot be combined with other names
#   --ux                  also take screenshots (embedded in the HTML report)
#   --lint                run ESLint over e2e/ and the architecture-map page script instead of running any tests -- skips the
#                         app and the database entirely; ignores scenario/--ux/--full/--grep (see Input, Outputs, Returns)
#   --shot <url>          save a full-page PNG of any web page (for example the Dagu UI at http://localhost:8082)
#                         instead of running any tests -- needs neither the app nor the database; the PNG lands in
#                         scripts/logs/playwright/shots/ (see Outputs). Ignores scenario/--ux/--full/--grep
#   --shot-name <name>    file name of that PNG without extension (default: shot; letters, digits, dot, dash, underscore; exit 2 otherwise, also for --shot without a URL)
#   --shot-click <text>   click the first button with this visible name before the PNG is taken, to capture a dialog
#   --grep <pattern>      forwarded to Playwright's own --grep, run only matching tests
#   --workers <n>         forwarded to Playwright's own --workers, overrides the config's worker count
#   --repeat-each <n>     forwarded to Playwright's own --repeat-each, runs every selected test n times
#   --reset-db-schema     recreate the database schema before the run (default: no reset); --lint and --shot ignore it
# Uses: bash, docker, curl, npx playwright (inside pw-runner), npx eslint (inside pw-runner, --lint
#   only), playwright/shot.js (inside pw-runner, --shot only), playwright/tcp-forward.js (inside pw-runner, only when PW_FORWARD is set), scripts/deploy-and-run/reset.sh (DB reset, only with --reset-db-schema),
#   scripts/utils/agentic-output.sh (emit_agentic_success_block/emit_agentic_error_block), scripts/utils/project-label.sh,
#   scripts/utils/env-file.sh (read_env_value),
#   scripts/utils/session-id.sh (write_session_info), scripts/utils/docker-pull-retry.sh (docker_pull_missing_retry),
#   scripts/utils/wait-for-app.sh (wait_for_app_ready).
# Env: APP_URL (default http://localhost:8081), APP_CONTAINER (marketplace-app), PW_CONTAINER
#   (pw-runner), DB_PORT (5432), DB_USER (experiments_user), DB_NAME (experiments) -- all
#   overridable, used by the CI runner's e2e step for its isolated e2e stack.
#   PW_NETWORK (default host) -- host keeps pw-runner on the network of the host; any other network gives it a network namespace of its own
#   with IPv6 switched off, joined to that network; PW_FORWARD (default empty) -- listen:host:port pairs that tcp-forward.js forwards
#   inside pw-runner for a PW_NETWORK other than host.
#   TEST_REPORTS_VOLUME (default test-reports) -- the Docker volume mounted at /reports of pw-runner.
#   ADMIN_EMAIL, ADMIN_PASSWORD (default: the repo-root .env values) -- forwarded into the
#   pw-runner container for the adminEn test user.
#   PW_WORKERS (default: the repo-root .env value) -- worker count forwarded into pw-runner for
#   playwright.config.js; the --workers flag overrides it for one run.
#   PW_LINT_MAX_WARNINGS (default: the repo-root .env value) -- --lint fails when ESLint reports more
#   warnings than this, so the count of raw locators can only go down.
# Input: playwright/e2e/*.js, playwright/e2e/_flows/*.js,
#   playwright/playwright.config.js, playwright/scenario-reporter.js. --lint instead reads the same spec/flow/helper files plus
#   playwright/scenario-reporter.js, playwright/eslint.config.js and package.json (ignores playwright.config.js), and for the page
#   lint docs/architecture/page/eslint.config.js, order.txt and the fragments order.txt names.
# Outputs: HTML report (a result) at playwright/pw-report/index.html, and beside it the scenarios page
#   playwright/pw-report/scenarios.html (its path is printed when the run wrote it). Full raw console log (same
#   content streamed live to stdout, a process log, not a result) at scripts/logs/playwright/run.log
#   -- kept in a separate host destination from pw-report/, same logs-vs-reports split
#   run-all-tests/build-and-test already use. Written inside pw-runner to two separate volume paths
#   -- /reports/playwright/ (HTML report) and /reports/playwright-log/ (run.log, plus this script's
#   own top-level progress messages in orchestrator.log alongside it) -- kept apart because
#   Playwright's own HTML reporter clears its outputFolder when it finalizes the report after the
#   run, which would silently delete run.log if it shared that same folder (confirmed directly:
#   run.log never survived when both used /reports/playwright/, even though the HTML report itself
#   always did). Both live in the shared test-reports named Docker volume (never a WSL/Windows-drive
#   path, so never subject to the docker-desktop-bind-mounts issue documented in
#   .claude/nav/adr-index.md) -- then copied out via `docker cp`; the same volume can also be inspected
#   directly at any time, e.g. `docker exec pw-runner cat /reports/playwright-log/orchestrator.log`.
#   The marketplace-app container's log of the run (docker logs --since the start of the run) at scripts/logs/playwright/app.log.
#   Restarts marketplace-app after a --reset-db-schema reset. --lint produces no HTML report/run.log --
#   ESLint output goes straight to stdout; it installs the package.json devDependencies and leaves
#   the scratch directories /lint (e2e lint) and /lint-page (page lint, the joined page script) in pw-runner. --shot produces no HTML report/run.log either -- only
#   scripts/logs/playwright/shots/<name>.png, a look-at-a-page image, not a test result.
#   Every test run first kills stale Playwright processes inside pw-runner and deletes /tmp/e2e,
#   /tmp/playwright.config.js, /tmp/scenario-reporter.js, /tmp/test-results, /tmp/*.spec.js and /reports/playwright there, so the
#   previous HTML report is gone before the new one is written.
# Returns: 0 if the Playwright run passes; non-zero if the app container isn't found/doesn't start,
#   a file the run or the lint needs cannot be copied into pw-runner, the DB reset fails, --reset-db-schema finds no Postgres container on DB_PORT, or any test fails. Also prints a single-line AGENTIC_SUCCESS_BLOCK JSON
#   marker on a clean finish, or an AGENTIC_ERROR_BLOCK JSON marker
#   (errorCategory/isRetryable/currentStep/description/durationSeconds) on any failure path, for
#   an AI agent reading raw script output to parse machine-readable status instead of scraping
#   free text. --lint: 0 if the e2e lint stays within PW_LINT_MAX_WARNINGS and, only then, the page
#   lint (fixed zero-warning limit) is clean, non-zero otherwise -- same two JSON markers.
#   --shot: 0 if the PNG was written, non-zero otherwise -- same two JSON markers.
# ────────────────────────────────────────────────────────────────────────────

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
SECONDS=0
source "$ROOT/scripts/utils/agentic-output.sh"
source "$ROOT/scripts/utils/project-label.sh"
source "$ROOT/scripts/utils/env-file.sh"
source "$ROOT/scripts/utils/session-id.sh"
source "$ROOT/scripts/utils/docker-pull-retry.sh"
source "$ROOT/scripts/utils/wait-for-app.sh"

# ── Parse args ───────────────────────────────────────────────────────────────
UX=""
FULL=""
LINT=""
SHOT_URL=""
SHOT_NAME=""
SHOT_CLICK=""
SHOT_REQUESTED=""
RESET_DB_SCHEMA=""
SCENARIOS=()
GREP=""
WORKERS=""
REPEAT_EACH=""
NEXT_VAR=""
for arg in "$@"; do
  if [ -n "$NEXT_VAR" ]; then printf -v "$NEXT_VAR" '%s' "$arg"; NEXT_VAR=""; continue; fi
  if [ "$arg" = "--ux" ]; then UX=1;
  elif [ "$arg" = "--full" ]; then FULL=1;
  elif [ "$arg" = "--reset-db-schema" ]; then RESET_DB_SCHEMA=1;
  elif [ "$arg" = "--lint" ]; then LINT=1;
  elif [ "$arg" = "--shot" ]; then SHOT_REQUESTED=true; NEXT_VAR=SHOT_URL;
  elif [ "$arg" = "--shot-name" ]; then NEXT_VAR=SHOT_NAME;
  elif [ "$arg" = "--shot-click" ]; then NEXT_VAR=SHOT_CLICK;
  elif [ "$arg" = "--grep" ]; then NEXT_VAR=GREP;
  elif [ "$arg" = "--workers" ]; then NEXT_VAR=WORKERS;
  elif [ "$arg" = "--repeat-each" ]; then NEXT_VAR=REPEAT_EACH;
  else SCENARIOS+=("$arg"); fi
done

# Resolves each named spec to its file under playwright/ before any docker command runs.
SPEC_RELS=()
if [ -z "$LINT" ] && [ -z "$SHOT_REQUESTED" ] && [ "${#SCENARIOS[@]}" -gt 0 ]; then
  if [[ " ${SCENARIOS[*]} " == *" e2e "* ]]; then
    if [ "${#SCENARIOS[@]}" -gt 1 ]; then
      echo "Error: e2e cannot be combined with other scenarios"
      emit_agentic_error_block "validation" "false" "arg-parsing" "e2e cannot be combined with other scenarios -- pass e2e alone or a list of specs."
      exit 1
    fi
  else
    for SCENARIO in "${SCENARIOS[@]}"; do
      SPEC_NAME="${SCENARIO%.js}"; SPEC_NAME="${SPEC_NAME%.spec}"
      if [[ "$SPEC_NAME" == */* ]]; then
        SPEC_FILE="$ROOT/playwright/$SPEC_NAME.spec.js"
      else
        SPEC_FILE=$(find "$ROOT/playwright" -name "$SPEC_NAME.spec.js" -not -path "*/node_modules/*" | head -1)
      fi
      if [ ! -f "$SPEC_FILE" ]; then
        echo "Error: spec not found: $SCENARIO"
        echo "Available:"
        find "$ROOT/playwright" -name "*.spec.js" -not -path "*/node_modules/*" | sort | sed "s|$ROOT/playwright/||"
        emit_agentic_error_block "validation" "false" "arg-parsing" "Spec not found: $SCENARIO -- fix the scenario name and retry."
        exit 1
      fi
      SPEC_RELS+=("${SPEC_FILE#"$ROOT"/playwright/}")
    done
  fi
fi

# ── Ensure marketplace-app is running (names and ports are env-overridable so an isolated second stack can run beside the dev stack) ──
APP_URL="${APP_URL:-http://localhost:8081}"
APP_CONTAINER="${APP_CONTAINER:-marketplace-app}"
PW_CONTAINER="${PW_CONTAINER:-pw-runner}"
DB_PORT="${DB_PORT:-5432}"
DB_USER="${DB_USER:-experiments_user}"
DB_NAME="${DB_NAME:-experiments}"

# One pinned version drives both the npm packages and the image tag, which must match (see .claude/rules/playwright.md).
PLAYWRIGHT_VERSION="1.66.0"
PLAYWRIGHT_IMAGE="mcr.microsoft.com/playwright:v${PLAYWRIGHT_VERSION}-jammy"

PW_NETWORK="${PW_NETWORK:-host}"
PW_HOST_MODE=$([ "$PW_NETWORK" = host ] && echo true || echo false)
PW_NETWORK_ARG="--sysctl net.ipv6.conf.all.disable_ipv6=1 --sysctl net.ipv6.conf.default.disable_ipv6=1"
$PW_HOST_MODE && PW_NETWORK_ARG="--network host"
if docker inspect "$PW_CONTAINER" &>/dev/null && [ "$(docker inspect -f '{{eq .HostConfig.NetworkMode "host"}}' "$PW_CONTAINER")" != "$PW_HOST_MODE" ]; then
  docker rm -f "$PW_CONTAINER"
fi

# ── Reuse pw-runner if running, else start it, before the app/DB checks so log_orchestrator can write from the first message ──
docker_pull_missing_retry "$PLAYWRIGHT_IMAGE"
if ! docker inspect "$PW_CONTAINER" &>/dev/null; then
  docker run -d --name "$PW_CONTAINER" --label "$PROJECT_LABEL" $PW_NETWORK_ARG -v "${TEST_REPORTS_VOLUME:-test-reports}:/reports" "$PLAYWRIGHT_IMAGE" sleep 86400
else
  PW_STATUS=$(docker inspect -f '{{.State.Status}}' "$PW_CONTAINER" 2>/dev/null)
  if [ "$PW_STATUS" != "running" ]; then
    docker rm -f "$PW_CONTAINER"
    docker run -d --name "$PW_CONTAINER" --label "$PROJECT_LABEL" $PW_NETWORK_ARG -v "${TEST_REPORTS_VOLUME:-test-reports}:/reports" "$PLAYWRIGHT_IMAGE" sleep 86400
  fi
fi
docker exec "$PW_CONTAINER" sh -c "mkdir -p /reports/playwright-log" >/dev/null 2>&1 || true

# A runner outside the host network joins the network of the stack; joining an attached network again is harmless.
if ! $PW_HOST_MODE; then docker network connect "$PW_NETWORK" "$PW_CONTAINER" 2>/dev/null || true; fi

#######################################
# Appends one progress message to orchestrator.log in the test-reports volume, so it outlives the terminal.
# The write is a synchronous docker exec per message, not a background pipe: messages are short and infrequent.
# Arguments: $1 the message.
# Returns: 0 always (a failed write is ignored).
#######################################
log_orchestrator() {
  echo "$1" | docker exec -i "$PW_CONTAINER" sh -c "cat >> /reports/playwright-log/orchestrator.log" 2>/dev/null || true
}

# A file that did not reach pw-runner would be silently left out of the run, so a failed copy stops it.
copy_failed() {
  echo "ERROR: could not copy $1 into $PW_CONTAINER"
  log_orchestrator "ERROR: could not copy $1 into $PW_CONTAINER"
  emit_agentic_error_block "transient" "true" "sync-files" "Copying $1 into $PW_CONTAINER failed -- the run would test only part of the files."
  exit 1
}

copy_in() {
  docker cp "$1" "$PW_CONTAINER":"$2" || copy_failed "$1"
}

# Copies e2e/*.js and e2e/_flows/*.js into pw-runner's <dest>/e2e; the lint and test paths pass different dests to keep separate node_modules.
sync_e2e_files() {
  local dest="$1"
  docker exec "$PW_CONTAINER" bash -c "mkdir -p $dest/e2e"
  for f in "$ROOT"/playwright/e2e/*.js; do
    [ -f "$f" ] && copy_in "$f" $dest/e2e/
  done
  if [ -d "$ROOT/playwright/e2e/_flows" ]; then
    docker exec "$PW_CONTAINER" bash -c "mkdir -p $dest/e2e/_flows"
    for f in "$ROOT"/playwright/e2e/_flows/*.js; do
      [ -f "$f" ] && copy_in "$f" $dest/e2e/_flows/
    done
  fi
}

# ── Lint mode (no app/DB needed): own /lint directory, never /tmp, because a shared /tmp/node_modules let the lint install pass the test run's install check ──
if [ -n "$LINT" ]; then
  echo "Running ESLint..."
  docker exec "$PW_CONTAINER" bash -c "rm -rf /lint && mkdir -p /lint"
  sync_e2e_files /lint
  copy_in "$ROOT/playwright/scenario-reporter.js" /lint/
  copy_in "$ROOT/playwright/eslint.config.js" /lint/
  copy_in "$ROOT/playwright/package.json" /lint/
  docker exec "$PW_CONTAINER" bash -c "cd /lint && npm install --no-save -q 2>&1 | grep -v '^npm notice'"
  PW_LINT_MAX_WARNINGS="${PW_LINT_MAX_WARNINGS:-$(read_env_value PW_LINT_MAX_WARNINGS)}"
  docker exec "$PW_CONTAINER" bash -c "cd /lint && npx eslint . ${PW_LINT_MAX_WARNINGS:+--max-warnings $PW_LINT_MAX_WARNINGS}"
  EXIT_CODE=$?
  if [ "$EXIT_CODE" -eq 0 ]; then
    # Page script of the architecture map: fragments joined in page/order.txt order, linted with its own config and a zero warning limit
    docker exec "$PW_CONTAINER" bash -c "rm -rf /lint-page && mkdir -p /lint-page && ln -s /lint/node_modules /lint-page/node_modules"
    copy_in "$ROOT/docs/architecture/page/eslint.config.js" /lint-page/
    (
      set -o pipefail
      while IFS= read -r page_file; do cat "$ROOT/docs/architecture/page/$page_file.js" || exit 1; done < "$ROOT/docs/architecture/page/order.txt" \
        | docker exec -i "$PW_CONTAINER" bash -c "cat > /lint-page/page.js"
    ) || copy_failed "the joined page script"
    docker exec "$PW_CONTAINER" bash -c "cd /lint-page && npx eslint . --max-warnings 0"
    EXIT_CODE=$?
  fi
  if [ "$EXIT_CODE" -ne 0 ]; then
    emit_agentic_error_block "business" "false" "eslint-lint" "ESLint found lint errors (exit $EXIT_CODE) -- see output above."
  else
    emit_agentic_success_block "eslint-lint"
  fi
  exit $EXIT_CODE
fi

# ── Shot mode (no app/DB needed): own /shot directory with its own node_modules, same reason as /lint ──
if [ -n "$SHOT_REQUESTED" ] && [ -z "$SHOT_URL" ]; then
  echo "ERROR: --shot needs a URL" >&2
  emit_agentic_error_block "validation" "false" "arg-parsing" "--shot needs a URL -- pass it as the next argument."
  exit 2
fi

if [ -n "$SHOT_URL" ]; then
  SHOT_NAME="${SHOT_NAME:-shot}"
  case "$SHOT_NAME" in
    *[!A-Za-z0-9._-]*|.*) emit_agentic_error_block "validation" "false" "arg-parsing" "--shot-name may hold only letters, digits, dot, dash and underscore, and may not start with a dot."; exit 2 ;;
  esac
  SHOT_DIR="$ROOT/scripts/logs/playwright/shots"
  echo "Saving a screenshot of $SHOT_URL..."
  docker exec "$PW_CONTAINER" bash -c "mkdir -p /shot/out && rm -f /shot/out/$SHOT_NAME.png"
  docker cp "$ROOT/playwright/shot.js" "$PW_CONTAINER":/shot/ || { emit_agentic_error_block "transient" "true" "playwright-shot" "Could not copy shot.js into $PW_CONTAINER."; exit 1; }
  docker exec "$PW_CONTAINER" bash -c "cd /shot && { [ -d node_modules/playwright ] || npm install --no-save -q playwright@$PLAYWRIGHT_VERSION; }" || { emit_agentic_error_block "transient" "true" "playwright-shot" "npm install of playwright failed inside $PW_CONTAINER -- see output above."; exit 1; }
  docker exec -w /shot "$PW_CONTAINER" node shot.js "$SHOT_URL" "/shot/out/$SHOT_NAME.png" ${SHOT_CLICK:+"$SHOT_CLICK"}
  EXIT_CODE=$?
  if [ "$EXIT_CODE" -eq 0 ]; then
    mkdir -p "$SHOT_DIR"
    docker cp "$PW_CONTAINER":"/shot/out/$SHOT_NAME.png" "$SHOT_DIR/$SHOT_NAME.png" || EXIT_CODE=$?
  fi
  if [ "$EXIT_CODE" -ne 0 ]; then
    emit_agentic_error_block "business" "false" "playwright-shot" "Could not save a screenshot of $SHOT_URL (exit $EXIT_CODE) -- see output above."
  else
    echo "Screenshot: $SHOT_DIR/$SHOT_NAME.png"
    emit_agentic_success_block "playwright-shot"
  fi
  exit $EXIT_CODE
fi

# Kills a Playwright process left running in pw-runner by an interrupted run; only a test run does, as a lint or screenshot may run beside tests.
docker exec "$PW_CONTAINER" pkill -f "node.*playwright" 2>/dev/null || true

if ! docker inspect "$APP_CONTAINER" &>/dev/null; then
  echo "ERROR: Container '$APP_CONTAINER' not found. Build and start it:"
  echo "  docker build -f Dockerfile -t marketplace-app ."
  echo "  docker-compose -f scripts/deploy-and-run/docker-compose.db.yml -f scripts/deploy-and-run/docker-compose.seaweedfs.yml up -d"
  echo "  docker run -d --name marketplace-app --label $PROJECT_LABEL --network host \\"
  echo "    -e SPRING_PROFILES_ACTIVE=prod -e DB_HOST=localhost -e DB_PORT=5432 \\"
  echo "    -e DB_NAME=experiments -e DB_USER=experiments_user \\"
  echo "    -e DB_PASSWORD=experiments_user_password \\"
  echo "    -e S3_ENDPOINT=http://localhost:9000 -e S3_BUCKET=advertisement \\"
  echo "    -e S3_ACCESS_KEY=admin -e S3_SECRET_KEY=admin12345 \\"
  echo "    -e S3_REGION=us-east-1 \\"
  echo "    -e S3_PUBLIC_URL=http://localhost:9000/advertisement marketplace-app"
  emit_agentic_error_block "validation" "false" "check-app-container" "Container '$APP_CONTAINER' not found -- build and start it first, per the commands printed above."
  exit 1
fi

STATUS=$(docker inspect -f '{{.State.Status}}' "$APP_CONTAINER")
if [ "$STATUS" != "running" ]; then
  echo "Starting $APP_CONTAINER..."
  log_orchestrator "Starting $APP_CONTAINER..."
  docker start "$APP_CONTAINER"
  echo "Waiting for startup (readiness probe)..."
  if wait_for_app_ready "$APP_URL"; then
    echo "App ready."
    log_orchestrator "App ready."
  else
    echo "ERROR: startup timed out"
    log_orchestrator "ERROR: startup timed out"
    docker logs --tail=40 "$APP_CONTAINER"
    emit_agentic_error_block "transient" "true" "start-app" "$APP_CONTAINER did not report readiness UP within the startup timeout."
    exit 1
  fi
else
  curl -s --max-time 5 "$APP_URL" >/dev/null 2>&1 \
    || { echo "ERROR: $APP_CONTAINER running but not responding"; log_orchestrator "ERROR: $APP_CONTAINER running but not responding"; docker logs --tail=30 "$APP_CONTAINER"; emit_agentic_error_block "transient" "true" "check-app-container" "$APP_CONTAINER is running but not responding on $APP_URL."; exit 1; }
fi

ADMIN_EMAIL="${ADMIN_EMAIL:-$(read_env_value ADMIN_EMAIL)}"

# ── Reset database (--reset-db-schema only): the schema is recreated while the app is stopped ──
if [ -n "$RESET_DB_SCHEMA" ]; then
  DB_CONTAINER=$(docker ps --filter "publish=$DB_PORT" --format "{{.Names}}" | head -1)
  if [ -z "$DB_CONTAINER" ]; then
    echo "ERROR: No Postgres container publishes port $DB_PORT -- --reset-db-schema cannot reset the database."
    log_orchestrator "ERROR: No Postgres container publishes port $DB_PORT -- --reset-db-schema cannot reset the database."
    emit_agentic_error_block "validation" "false" "reset-db" "No Postgres container publishes port $DB_PORT -- --reset-db-schema cannot reset the database."
    exit 1
  fi
  echo "Resetting database schema — stopping app, resetting, restarting..."
  log_orchestrator "Resetting database schema — stopping app, resetting, restarting..."
  docker stop "$APP_CONTAINER" >/dev/null
  if ! DB_NAME="$DB_NAME" DB_USER="$DB_USER" bash "$ROOT/scripts/deploy-and-run/reset.sh" --container "$DB_CONTAINER"; then
    echo "ERROR: database reset failed"
    log_orchestrator "ERROR: database reset failed"
    docker start "$APP_CONTAINER" >/dev/null
    emit_agentic_error_block "transient" "true" "reset-db" "The database reset failed; $APP_CONTAINER was started again without waiting, the database may be partly reset."
    exit 1
  fi
  docker start "$APP_CONTAINER" >/dev/null
  echo "Waiting for application to restart..."
  if wait_for_app_ready "$APP_URL"; then
    echo "App ready."
    log_orchestrator "App ready."
  else
    echo "ERROR: restart timed out"
    log_orchestrator "ERROR: restart timed out"
    docker logs --tail=40 "$APP_CONTAINER"
    emit_agentic_error_block "transient" "true" "restart-app" "$APP_CONTAINER did not report readiness UP within the restart timeout after the DB reset."
    exit 1
  fi
fi

INSTALL_CMD="if [ ! -d /tmp/node_modules ]; then cd /tmp && PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD=1 npm install playwright@${PLAYWRIGHT_VERSION} @playwright/test@${PLAYWRIGHT_VERSION} -q 2>&1 | grep -v '^npm notice'; fi"

# ── Clean stale artifacts in container and volume ─────────────────────────────
docker exec "$PW_CONTAINER" bash -c "rm -rf /tmp/e2e /tmp/playwright.config.js /tmp/scenario-reporter.js /tmp/test-results /reports/playwright && rm -f /tmp/*.spec.js"

# ── Sync spec files ───────────────────────────────────────────────────────────
sync_e2e_files /tmp
copy_in "$ROOT/playwright/playwright.config.js" /tmp/
copy_in "$ROOT/playwright/scenario-reporter.js" /tmp/

# ── Forward the application and storage addresses into a pw-runner that has a network namespace of its own ──
if [ -n "${PW_FORWARD:-}" ]; then
  copy_in "$ROOT/playwright/tcp-forward.js" /tmp/
  docker exec "$PW_CONTAINER" bash -c 'pkill -f tcp-forward.js || true'
  docker exec -d "$PW_CONTAINER" node /tmp/tcp-forward.js $PW_FORWARD
  for FORWARD_SPEC in $PW_FORWARD; do
    FORWARD_PORT="${FORWARD_SPEC%%:*}"
    for _ in $(seq 1 20); do
      docker exec "$PW_CONTAINER" bash -c "exec 3<>/dev/tcp/127.0.0.1/$FORWARD_PORT" 2>/dev/null && break
      sleep 1
    done
  done
fi

# ── Build run command (APP_URL is forwarded explicitly because playwright.config.js reads the container's env, not this shell's) ──
ADMIN_PASSWORD="${ADMIN_PASSWORD:-$(read_env_value ADMIN_PASSWORD)}"
PW_WORKERS="${PW_WORKERS:-$(read_env_value PW_WORKERS)}"
PW_ENV="PLAYWRIGHT_BROWSERS_PATH=/ms-playwright APP_URL=$(printf '%q' "$APP_URL") ADMIN_EMAIL=$(printf '%q' "$ADMIN_EMAIL") ADMIN_PASSWORD=$(printf '%q' "$ADMIN_PASSWORD") PW_WORKERS=$(printf '%q' "$PW_WORKERS")"
[ -n "$UX" ]   && PW_ENV="$PW_ENV PW_SCREENSHOTS=1"
[ -n "$FULL" ] && PW_ENV="$PW_ENV PW_FULL=1"

RUN_STARTED="$(date -u +%Y-%m-%dT%H:%M:%SZ)"

# run.log is written to /reports/playwright-log, not /reports/playwright, whose folder the HTML reporter clears on finalize.
RUN_LOG="$ROOT/scripts/logs/playwright/run.log"

# In the docker exec strings below, \${PIPESTATUS[0]} is escaped to evaluate in the container and keep playwright's exit code through tee.
EXTRA_ARGS="${WORKERS:+--workers $WORKERS} ${REPEAT_EACH:+--repeat-each $REPEAT_EACH}"
# printf %q keeps a pattern with spaces or shell characters one argument inside the bash -c string below.
GREP_ARG=""
[ -n "$GREP" ] && GREP_ARG="--grep $(printf '%q' "$GREP")"
if [ "${#SPEC_RELS[@]}" -gt 0 ]; then TARGET="$(printf '%q ' "${SPEC_RELS[@]}")"
elif [ "${#SCENARIOS[@]}" -gt 0 ]; then TARGET="e2e/"
else TARGET=""; fi
docker exec "$PW_CONTAINER" bash -c "$INSTALL_CMD && mkdir -p /reports/playwright /reports/playwright-log && cd /tmp && ($PW_ENV npx playwright test $TARGET $GREP_ARG $EXTRA_ARGS --config playwright.config.js 2>&1 | tee /reports/playwright-log/run.log; exit \${PIPESTATUS[0]})"
EXIT_CODE=$?

# ── Copy HTML report and run log back from the test-reports volume to playwright/pw-report/ and scripts/logs/playwright/ ──
docker cp "$PW_CONTAINER":/reports/playwright/. "$ROOT/playwright/pw-report/" 2>/dev/null && \
  echo "HTML report: $ROOT/playwright/pw-report/index.html"
# Checked in the container, whose folder is cleared each run, so a page left on the host by an earlier run is not announced.
docker exec "$PW_CONTAINER" test -f /reports/playwright/scenarios.html 2>/dev/null && \
  echo "Scenarios page: $ROOT/playwright/pw-report/scenarios.html"
docker cp "$PW_CONTAINER":/reports/playwright-log/. "$ROOT/scripts/logs/playwright/" 2>/dev/null
docker logs --since "$RUN_STARTED" "$APP_CONTAINER" > "$ROOT/scripts/logs/playwright/app.log" 2>&1 || true
write_session_info "$ROOT/scripts/logs/playwright" playwright

if [ "$EXIT_CODE" -ne 0 ]; then
  emit_agentic_error_block "business" "false" "playwright-run" "Playwright run failed (exit $EXIT_CODE) -- one or more tests did not pass, not retryable as-is."
else
  emit_agentic_success_block "playwright-run"
fi
exit $EXIT_CODE
