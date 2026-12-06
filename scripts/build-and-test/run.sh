#!/usr/bin/env bash
# ── Header ──────────────────────────────────────────────────────────────────
# Description: Builds the whole reactor (every library module + marketplace-app's own JAR) into a
#   container-isolated Maven repository, so later test suites find everything already fresh
#   instead of triggering a redundant install mid-suite. Runs inside the build-and-test container
#   so it works even without a local JDK. Optionally also runs unit and/or integration tests
#   inside that same container (defaults from scripts/build-and-test/build-and-test.properties).
#   Image: advertisement-build-env. Container (while running): advertisement-build-only by default
#   -- attach with `docker exec -it advertisement-build-only bash` to inspect a run in progress.
#   Override via BUILD_CONTAINER_NAME (see Env below) when a caller needs to run this script
#   concurrently with another invocation of itself -- e.g. scripts/deploy-and-run/run.sh's own
#   internal call, which must not collide with a caller-level direct build-and-test.sh invocation
#   running at the same time (see scripts/DECISIONS.md).
# Usage: bash scripts/build-and-test/run.sh [--reset-cache] [--rebuild-image] [--unit|--no-unit]
#   [--integration|--no-integration] [--unit-test <module-or-class>]
#   [--integration-test <scenario-or-class>] [--sandbox|--no-sandbox] [--archunit-metrics]
#   [--skip-vaadin] [--no-install]
#   (no flags)           build the full reactor, then run both unit and integration tests (the
#                         build-and-test.properties defaults, both true)
#   --reset-cache        wipe the Maven cache volume and the Vaadin cache volume (MAVEN_CACHE_VOLUME / VAADIN_CACHE_VOLUME,
#                         defaults maven-cache / vaadin-cache) before building; stops with an error if a running container still mounts one
#                         (re-downloads every Maven dependency and Vaadin's own Node.js install);
#                         first removes the Sonar scanner container (SONAR_SCANNER_CONTAINER, default sonar-scanner),
#                         because that container mounts the Maven volume, and every stopped container that mounts either volume
#   --rebuild-image      force-rebuild the build-and-test image even if one already exists -- the
#                         image also auto-rebuilds without this flag whenever the Dockerfile's own
#                         mtime is newer than the existing image's creation time
#   --unit/--no-unit                 override build-and-test.properties' unit= default for this run
#   --integration/--no-integration   override build-and-test.properties' integration= default for this run
#   --unit-test <arg>                narrow RUN_UNIT to one module (query-lib/marketplace-app/
#                                     marketplace-orchestrator/marketplace-rest-api/marketplace-mcp) or one test class by name
#   --integration-test <arg>         narrow RUN_INTEGRATION to one scenario (smoke) or one test
#                                     class by name
#   --no-sandbox                      disable the Docker nested-container Testcontainers
#                                     workarounds (Ryuk disabled, fixed Postgres port) that are ON
#                                     by default everywhere except GITHUB_ACTIONS -- confirmed
#                                     needed on a real Docker Desktop/WSL2 developer machine, not
#                                     just an isolated AI sandbox, whenever this container mounts
#                                     the host's docker.sock to run Testcontainers nested inside
#                                     itself; only skip it if your own setup doesn't hit this
#   --sandbox                        force the workarounds on even under GITHUB_ACTIONS (default
#                                     off there, since a real CI runner is not usually nested)
#   --archunit-metrics               off by default -- also runs marketplace-app's
#                                     ArchitectureMetricsExport (module-level coupling metrics for
#                                     architecture-map.html --with-archunit); several minutes even
#                                     on a warm build, run this occasionally, not on every call
#   --skip-vaadin                    off by default -- skips vaadin-maven-plugin's frontend bundle
#                                     (npm install + Vite, ~3-4 min) during the reactor install; use
#                                     for --unit/--integration/--archunit-metrics runs, never for a
#                                     plain cache-priming build or anything deploy-and-run.sh/e2e
#                                     relies on (see build.sh's own header for why)
#   --no-install                     off by default -- skips the reactor install and tests against the
#                                     jars an earlier build already put into the Maven cache volume;
#                                     only for callers that ran a full build in the same pipeline just before
# Uses: bash, docker, tar, grep, sed, scripts/utils/agentic-output.sh
#   (emit_agentic_success_block/emit_agentic_error_block), scripts/utils/project-label.sh,
#   scripts/utils/session-id.sh (write_session_info), scripts/utils/docker-pull-retry.sh
#   (docker_pull_missing_bases).
# Env: BUILD_CONTAINER_NAME (default advertisement-build-only) -- overridable so two invocations of
#   this script can run concurrently without a Docker container-name collision (Docker container
#   names must be unique; a fixed name means a second concurrent `docker run` with the same name
#   fails outright with "Conflict... name already in use", independent of and before the internal
#   flock below ever gets a chance to serialize anything). Also namespaces this run's own reports
#   under /reports/$BUILD_CONTAINER_NAME/ on the shared test-reports volume (forwarded into the
#   container as an env var too), so two concurrent invocations under different names -- e.g.
#   deploy-and-run.sh's own internal call, which already uses a distinct BUILD_CONTAINER_NAME for
#   the container-name reason above -- never collide wiping/writing each other's report data.
#   BUILD_CPU_SHARES (unset by default) -- the relative CPU weight (`docker run --cpu-shares`, Docker's own default is 1024) of the
#   build container; it matters only while the CPU is busy, so a caller that runs this beside timing-sensitive containers (the CI)
#   sets a low value and the build yields to them without being capped.
#   TESTCONTAINERS_RYUK_DISABLED /
#   INTEGRATION_TESTS_POSTGRES_FIXED_PORT are passed through into the container if already set in
#   the caller's own environment -- same effect as the default/--sandbox workarounds described
#   under Usage above. A port set by the caller also wins over the --sandbox default of 25432, so
#   two concurrent runs can use different ports. GITHUB_ACTIONS -- detected, never set by this
#   script -- flips the workarounds' own default from on to off (a real CI runner is not usually
#   nested the same way a local dev machine's Docker Desktop/WSL2 setup is); pass --sandbox
#   explicitly to force them on there too, if a given CI runner ever needs it.
#   MAVEN_CACHE_VOLUME (default maven-cache) -- name of the Docker volume mounted at /root/.m2; the CI sets its own so
#   manual builds cannot change the jars a CI run reuses.
#   VAADIN_CACHE_VOLUME (default vaadin-cache) -- name of the Docker volume mounted at /root/.vaadin.
#   TEST_REPORTS_VOLUME (default test-reports) -- name of the Docker volume mounted at /reports.
#   SONAR_SCANNER_CONTAINER (default sonar-scanner) -- name of the Sonar scanner container that --reset-cache removes even when running.
# Input: root build files (pom.xml, mvnw, .mvn, lombok.config, .env), scripts/build-and-test/build.sh
#   itself (the container's own entry point), each Maven module's own directory, per pom.xml's
#   <module> list, and docs/api-collections (the REST API module packs the flow runner page and
#   the Postman collection from it) -- not the whole repo
#   (sources go into the build container through a tar pipe and results come back through
#   `docker cp`, not a bind mount, because host-path mounts fail when the caller is itself a
#   container and hit the Docker Desktop/WSL bind-mount problem);
#   scripts/build-and-test/build-and-test.properties (unit=/integration= defaults, read on the host
#   side by this script, not tarred in).
# Outputs: fresh jars for the whole reactor in the Maven cache Docker volume (never the
#   host's own ~/.m2 -- see scripts/build-and-test/README.md); marketplace-app.jar refreshed at
#   /root/.m2/artifacts/marketplace-app.jar inside that same volume. Vaadin's own Node.js install
#   (unrelated to Maven) persists across runs in a second named volume, vaadin-cache:/root/.vaadin --
#   without it, every run without --skip-vaadin would re-download Node.js from scratch, since a
#   fresh build container has nothing outside its mounted volumes. With unit/integration enabled,
#   PASSED/FAILED summary on stdout plus Surefire reports copied to
#   scripts/build-and-test/reports/surefire/<module>/, and the full raw console log for whichever
#   phase ran copied to scripts/logs/build-and-test/ (unit-tests.log/integration-tests.log)
#   -- persists the real failure detail past this run's own terminal output. Also always writes
#   scripts/logs/build-and-test/build-info.txt (BUILD_CONTAINER_NAME, timestamp, which of
#   RUN_UNIT/RUN_INTEGRATION/ARCHUNIT_METRICS/SKIP_VAADIN were set), so it's clear which invocation
#   produced a given set of reports. With --archunit-metrics, also
#   scripts/build-and-test/reports/architecture-metrics.json and
#   scripts/logs/build-and-test/archunit-metrics.log. With --integration, also mirrors integration-tests/reports/
#   (surefire/ only) via its own separate `docker cp` -- keeps that directory fresh
#   regardless of whether integration tests ran through this script or integration-tests/run.sh's
#   own direct invocation. All of the above lands on the host via `docker cp` from a third named
#   volume, test-reports:/reports (wiped before every run, see the pre-run cleanup step below) --
#   build.sh writes reports directly there, never a WSL/Windows-drive path, so it's never subject
#   to the docker-desktop-bind-mounts issue documented in .claude/nav/adr-index.md; the same volume can
#   also be inspected directly at any time without waiting for a full run + copy-out cycle, e.g.
#   `docker run --rm -v test-reports:/reports alpine cat /reports/logs/unit-tests.log`. Prunes
#   dangling Docker images after every run.
# Returns: 0 on success, non-zero on install/test/precondition failure. Also prints a single-line
#   AGENTIC_SUCCESS_BLOCK JSON marker on a clean finish, or an AGENTIC_ERROR_BLOCK JSON marker
#   (errorCategory/isRetryable/currentStep/description/durationSeconds) on any failure path, for
#   an AI agent reading raw script output to parse machine-readable status instead of scraping
#   free text.
# ────────────────────────────────────────────────────────────────────────────
set -euo pipefail
SECONDS=0

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
source "$ROOT/scripts/utils/agentic-output.sh"
source "$ROOT/scripts/utils/project-label.sh"
source "$ROOT/scripts/utils/session-id.sh"
source "$ROOT/scripts/utils/docker-pull-retry.sh"
BUILD_IMAGE="advertisement-build-env"
BUILD_CONTAINER_NAME="${BUILD_CONTAINER_NAME:-advertisement-build-only}"
DOCKERFILE="$ROOT/scripts/build-and-test/Dockerfile"
PROPS_FILE="$ROOT/scripts/build-and-test/build-and-test.properties"
REPORT_DIR="$ROOT/scripts/build-and-test/reports"

# ── Defaults from build-and-test.properties ──────────────────────────────────────
RUN_UNIT="$(grep '^unit=' "$PROPS_FILE" | cut -d= -f2)"
RUN_INTEGRATION="$(grep '^integration=' "$PROPS_FILE" | cut -d= -f2)"

RESET_CACHE=false
REBUILD_IMAGE=false
# Default on everywhere except GITHUB_ACTIONS -- confirmed needed on a real Docker Desktop/WSL2
# developer machine (not just an isolated AI sandbox) whenever this container's own nested
# Testcontainers run needs docker.sock mounted in; --sandbox/--no-sandbox below can still override
# either way.
if [ -n "${GITHUB_ACTIONS:-}" ]; then
  SANDBOX=false
else
  SANDBOX=true
fi
ARCHUNIT_METRICS=false
SKIP_VAADIN=false
NO_INSTALL=false
UNIT_TEST_ARG=""
INTEGRATION_TEST_ARG=""
NEXT=""
for arg in "$@"; do
  case "$NEXT" in
    unit-test)        UNIT_TEST_ARG="$arg"; NEXT=""; continue ;;
    integration-test)  INTEGRATION_TEST_ARG="$arg"; NEXT=""; continue ;;
  esac
  case "$arg" in
    --reset-cache)      RESET_CACHE=true ;;
    --rebuild-image)    REBUILD_IMAGE=true ;;
    --unit)             RUN_UNIT=true ;;
    --no-unit)          RUN_UNIT=false ;;
    --integration)      RUN_INTEGRATION=true ;;
    --no-integration)   RUN_INTEGRATION=false ;;
    --unit-test)        NEXT=unit-test ;;
    --integration-test) NEXT=integration-test ;;
    --sandbox)          SANDBOX=true ;;
    --no-sandbox)       SANDBOX=false ;;
    --archunit-metrics) ARCHUNIT_METRICS=true ;;
    --skip-vaadin)       SKIP_VAADIN=true ;;
    --no-install)        NO_INSTALL=true ;;
  esac
done

trap '_rc=$?; echo ""; echo "=== FAILED (exit $_rc) ==="; emit_agentic_error_block "transient" "true" "build-and-test" "build-and-test.sh failed with exit code $_rc -- see log above."; exit $_rc' ERR

if $SANDBOX; then
  TESTCONTAINERS_RYUK_DISABLED=true
  INTEGRATION_TESTS_POSTGRES_FIXED_PORT="${INTEGRATION_TESTS_POSTGRES_FIXED_PORT:-25432}"
  echo "Applying Docker nested-container workarounds (Ryuk disabled, fixed Postgres port $INTEGRATION_TESTS_POSTGRES_FIXED_PORT)." \
       "Pass --no-sandbox if your Docker setup doesn't need this."
fi

# ── Clear build caches if requested ──────────────────────────────────────────
if $RESET_CACHE; then
  echo "=== Clearing build caches (${MAVEN_CACHE_VOLUME:-maven-cache}, ${VAADIN_CACHE_VOLUME:-vaadin-cache}) ==="
  docker rm -f "${SONAR_SCANNER_CONTAINER:-sonar-scanner}" >/dev/null 2>&1 || true
  for volume in "${MAVEN_CACHE_VOLUME:-maven-cache}" "${VAADIN_CACHE_VOLUME:-vaadin-cache}"; do
    docker ps -aq --filter "volume=$volume" --filter status=exited --filter status=created --filter status=dead | xargs -r docker rm >/dev/null
  done
  docker volume rm "${MAVEN_CACHE_VOLUME:-maven-cache}" "${VAADIN_CACHE_VOLUME:-vaadin-cache}" 2>/dev/null || true
  for volume in "${MAVEN_CACHE_VOLUME:-maven-cache}" "${VAADIN_CACHE_VOLUME:-vaadin-cache}"; do
    if docker volume inspect "$volume" >/dev/null 2>&1; then
      echo "ERROR: volume $volume is still in use -- remove the containers that mount it and retry" >&2
      docker ps -a --filter "volume=$volume" --format "  {{.Names}} ({{.Status}})" >&2
      exit 1
    fi
  done
fi

# ── Ensure build image exists and is current (rebuilds if Dockerfile changed since last build,
# or unconditionally with --rebuild-image) ────────────────────────────────────
if $REBUILD_IMAGE || ! docker image inspect "$BUILD_IMAGE" >/dev/null 2>&1; then
  echo "Building $BUILD_IMAGE image..."
  docker_pull_missing_bases "$DOCKERFILE"
  docker build -f "$DOCKERFILE" -t "$BUILD_IMAGE" "$ROOT"
else
  IMAGE_CREATED_EPOCH=$(date -d "$(docker image inspect -f '{{.Created}}' "$BUILD_IMAGE")" +%s)
  DOCKERFILE_EPOCH=$(date -r "$DOCKERFILE" +%s)
  if [ "$DOCKERFILE_EPOCH" -gt "$IMAGE_CREATED_EPOCH" ]; then
    echo "Dockerfile changed since last build — rebuilding $BUILD_IMAGE image..."
    docker_pull_missing_bases "$DOCKERFILE"
    docker build -f "$DOCKERFILE" -t "$BUILD_IMAGE" "$ROOT"
  fi
fi

# ── docker.sock only when integration tests need Testcontainers to reach the Docker daemon --
# least privilege: never mounted for a build/unit-only run ────────────────────
DOCKER_SOCK_MOUNT=()
if [ "$RUN_INTEGRATION" = "true" ]; then
  DOCKER_SOCK_MOUNT=(-v /var/run/docker.sock:/var/run/docker.sock)

  # Docker-daemon precheck: fail with a clear message here instead of letting the failure surface
  # deep inside Testcontainers' own (slower, less clear) connection probing.
  if ! docker info >/dev/null 2>&1; then
    echo "ERROR: Docker daemon not reachable. RUN_INTEGRATION requires a running Docker daemon" \
         "(Testcontainers starts a real Postgres container). Start Docker Desktop / dockerd and retry."
    emit_agentic_error_block "validation" "false" "precondition-check" "Docker daemon not reachable -- RUN_INTEGRATION requires a running Docker daemon. Not retryable until the daemon is started."
    exit 1
  fi
fi

# ── Sandbox-only Testcontainers workarounds, passed through only if already set ──
CPU_ARGS=()
[ -n "${BUILD_CPU_SHARES:-}" ] && CPU_ARGS+=(--cpu-shares "$BUILD_CPU_SHARES")
SANDBOX_ENV=()
[ -n "${TESTCONTAINERS_RYUK_DISABLED:-}" ] && SANDBOX_ENV+=(-e "TESTCONTAINERS_RYUK_DISABLED=$TESTCONTAINERS_RYUK_DISABLED")
[ -n "${INTEGRATION_TESTS_POSTGRES_FIXED_PORT:-}" ] && SANDBOX_ENV+=(-e "INTEGRATION_TESTS_POSTGRES_FIXED_PORT=$INTEGRATION_TESTS_POSTGRES_FIXED_PORT")

# No mkdir -p here -- the later `docker cp` (see below) creates its destination directory itself,
# so a raw bash `mkdir -p` this early against a WSL/Windows-drive host path was pure redundancy,
# vulnerable to the docker-desktop-bind-mounts issue documented in .claude/nav/adr-index.md.

# ── Pipe sources + build (+ optional unit/integration tests) ─────────────────
# Tars only what this run actually needs inside the container: build.sh itself (the entry point
# the container executes below, via bash -c), the root build files, each module's own directory,
# and docs/api-collections (the REST API module packs the flow runner page and the Postman
# collection from it) -- never the whole repo.
# .env is included even though `mvn install` itself never reads it --
# integration-tests' own SharedEnvConfig reads it at test-runtime (POSTGRES_IMAGE for
# Testcontainers), walking up from the JVM's working directory; missing it doesn't fail the build,
# it fails every single integration test at startup with a hard-to-read NoClassDefFoundError/
# IllegalStateException (confirmed directly -- this was left out once, and it broke exactly this
# way). An include-list instead of an ever-growing exclude-list also
# structurally avoids a real, confirmed Windows/WSL failure: tar (via WSL) has been observed unable
# to read a file that another process (e.g. a `docker cp` from an unrelated script) still holds a
# lock on (Permission denied) -- a file outside this include-list simply never gets read, whatever
# it is. Module list is derived from the root pom.xml's own <module> entries so it can never drift
# out of sync with the real reactor (matching build.sh's own per-module loop for target-classes).
MODULES=$(grep -oE '<module>[^<]+</module>' "$ROOT/pom.xml" | sed -E 's#</?module>##g')

# No --rm here (unlike before) -- Surefire reports are pulled out via `docker cp` after this
# container exits, the same workaround playwright/run.sh already uses, since a host-path bind
# mount (-v host:container) resolves against the wrong filesystem when the caller is itself a
# Docker container (e.g. this claude-dev sandbox) -- confirmed directly: an earlier -v attempt
# here left the mount empty. The container is removed explicitly right after the copy instead.
# Defensive rm before create -- a prior run that was interrupted or failed before reaching its own
# cleanup below (e.g. the container-name conflict this same variable was introduced to prevent)
# would otherwise leave a stale container behind that blocks every subsequent run with the same
# name, requiring manual `docker rm` to recover.
# test-reports is a shared named Docker volume (never a WSL/Windows-drive path) that build.sh
# writes its reports into directly at /reports/$BUILD_CONTAINER_NAME -- wiped before every run so
# nothing stale from a previous run under this same container name lingers; everything under it
# gets freshly regenerated by whichever of RUN_UNIT/RUN_INTEGRATION/ARCHUNIT_METRICS is actually
# set this time, same "wipe the whole thing, simpler than tracking per-category overlap" choice
# clean.bat already makes for the host-side copies. Scoped to this run's own
# /reports/$BUILD_CONTAINER_NAME/ subfolder, never the whole volume -- a second, concurrent
# invocation under a different BUILD_CONTAINER_NAME (e.g. deploy-and-run.sh's own internal call,
# which already uses a distinct name to avoid a Docker container-name collision) writes to its own
# separate namespace in the same volume and must never wipe this one's in-progress data.
docker run --rm -v "${TEST_REPORTS_VOLUME:-test-reports}:/reports" "$BUILD_IMAGE" bash -c "rm -rf /reports/$BUILD_CONTAINER_NAME" 2>/dev/null || true

docker rm -f "$BUILD_CONTAINER_NAME" 2>/dev/null || true
set +e
tar -czf - --exclude='*/target' --exclude='marketplace-app/src/main/frontend/generated' \
  -C "$ROOT" pom.xml mvnw .mvn lombok.config .env scripts/build-and-test/build.sh docs/api-collections $MODULES \
  | docker run -i \
      --name "$BUILD_CONTAINER_NAME" \
      --label "$PROJECT_LABEL" \
      "${CPU_ARGS[@]}" \
      -v "${MAVEN_CACHE_VOLUME:-maven-cache}:/root/.m2" \
      -v "${VAADIN_CACHE_VOLUME:-vaadin-cache}:/root/.vaadin" \
      -v "${TEST_REPORTS_VOLUME:-test-reports}:/reports" \
      "${DOCKER_SOCK_MOUNT[@]}" \
      -e BUILD_CONTAINER_NAME="$BUILD_CONTAINER_NAME" \
      -e RUN_UNIT="$RUN_UNIT" \
      -e RUN_INTEGRATION="$RUN_INTEGRATION" \
      -e ARCHUNIT_METRICS="$ARCHUNIT_METRICS" \
      -e SKIP_VAADIN="$SKIP_VAADIN" \
      -e NO_INSTALL="$NO_INSTALL" \
      -e UNIT_TEST_ARG="$UNIT_TEST_ARG" \
      -e INTEGRATION_TEST_ARG="$INTEGRATION_TEST_ARG" \
      "${SANDBOX_ENV[@]}" \
      "$BUILD_IMAGE" \
      bash -c "tar -xzf - -C /app && bash /app/scripts/build-and-test/build.sh"
BUILD_EXIT=$?
set -e

# Only the default-named invocation (the one run-all-tests.sh/a plain caller triggers directly,
# which actually runs tests) lands in the shared scripts/build-and-test/reports/ -- a second,
# concurrent invocation under a different name (e.g. deploy-and-run.sh's own internal
# --no-unit --no-integration build) gets its own namespaced subfolder instead, so it never
# overwrites the real invocation's build-info.txt/reports with its own empty ones (confirmed
# real: exactly this collision happened before this fix, deploy's own no-op build-info.txt landed
# on top of the real test run's).
if [ "$BUILD_CONTAINER_NAME" = "advertisement-build-only" ]; then
  HOST_REPORT_DEST="$REPORT_DIR"
  HOST_LOGS_DEST="$ROOT/scripts/logs/build-and-test"
else
  HOST_REPORT_DEST="$REPORT_DIR/$BUILD_CONTAINER_NAME"
  HOST_LOGS_DEST="$ROOT/scripts/logs/build-and-test/$BUILD_CONTAINER_NAME"
fi
# No `mkdir -p` here -- `docker cp` creates the destination directory (and any missing
# intermediates) itself when it doesn't exist, so the raw bash `mkdir -p` was pure redundancy that
# cost every caller a real filesystem write against a WSL/Windows-drive host path -- confirmed
# directly to fail with "Permission denied" on a real Docker Desktop/WSL2 machine due to the
# docker-desktop-bind-mounts issue (see .claude/nav/adr-index.md), which crashed the whole build under
# `set -e`. `docker cp` itself is daemon-mediated and not subject to that bug.
# Two separate copies -- LOGS_DIR (build-info.txt, logs/*.log -- raw process narration) and
# REPORTS_DIR (surefire/, it-mirror/, architecture-metrics.json -- actual test results) are
# separate top-level paths inside the container specifically so each can go to its own separate
# host destination here, without any exclusion logic.
docker cp "$BUILD_CONTAINER_NAME":/reports/logs/"$BUILD_CONTAINER_NAME"/. "$HOST_LOGS_DEST/" 2>/dev/null || true
write_session_info "$HOST_LOGS_DEST" build-and-test
docker cp "$BUILD_CONTAINER_NAME":/reports/"$BUILD_CONTAINER_NAME"/. "$HOST_REPORT_DEST/" 2>/dev/null || true
# Only attempted when integration tests actually ran -- otherwise there's nothing in the
# container's it-mirror to copy. Same reasoning as above -- no `mkdir -p` before this `docker cp`
# either. integration-tests/reports/ gets only the surefire/ result (it-mirror no longer contains a
# run.log of its own -- see build.sh); its matching log is not duplicated under a third location --
# it's already at $HOST_LOGS_DEST/integration-tests.log (copied above), no separate
# integration-tests-specific logs folder needed for one file.
if [ "$RUN_INTEGRATION" = "true" ]; then
  docker cp "$BUILD_CONTAINER_NAME":/reports/"$BUILD_CONTAINER_NAME"/it-mirror/. "$ROOT/integration-tests/reports/" 2>/dev/null || true
fi

# Always remove the container after the copies above -- no post-copy verification (removed per
# direct instruction: a timing-sensitive check was producing false failures under load even when
# the copy had genuinely succeeded, just slightly later than an arbitrary timeout allowed).
docker rm -f "$BUILD_CONTAINER_NAME" >/dev/null 2>&1 || true

# ── Keep the build environment clean: prune dangling images (never containers/volumes --
# those are host-wide operations, opt-in only, see scripts/CLAUDE.md) ─────────
docker image prune -f >/dev/null

if [ "$BUILD_EXIT" -ne 0 ]; then
  emit_agentic_error_block "business" "false" "build-and-test" "Build/test run failed with exit code $BUILD_EXIT (unit/integration test or build failure inside the container) -- see Surefire reports / logs, not retryable as-is."
  exit $BUILD_EXIT
fi
emit_agentic_success_block "build-and-test"
