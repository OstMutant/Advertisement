#!/usr/bin/env bash
# ── Header ──────────────────────────────────────────────────────────────────
# Description: Runs INSIDE the build-and-test Docker container (JDK 25). Always builds
#   the full reactor and refreshes marketplace-app's JAR in the shared volume, regardless of who
#   called it -- unless NO_INSTALL=true. Each container starts from sources without target/, so
#   every install compiles from scratch. Also optionally runs unit/integration tests and an
#   ArchUnit metrics export -- see Env below.
# Usage: not invoked directly -- tar-piped and run via `docker run` by an external caller.
# Uses: bash, mvn, flock, scripts/utils/require-tests-ran.sh, scripts/utils/source-fingerprint.sh.
# Env:
#   Set automatically by the caller (never exported directly by a user):
#     RUN_UNIT (true/false, default false) -- also runs plain unit tests after the build.
#     RUN_INTEGRATION (true/false, default false) -- also runs Testcontainers-based integration
#       tests (needs docker.sock mounted in -- Testcontainers itself creates a sibling Postgres
#       container).
#     ARCHUNIT_METRICS (true/false, default false) -- also runs marketplace-app's
#       ArchitectureMetricsExport (module-level coupling metrics for architecture-map.html
#       --with-archunit); several minutes even on a warm build, grouped sequentially with
#       RUN_UNIT (both touch marketplace-app's own target/), parallel-safe against
#       RUN_INTEGRATION only.
#     UNIT_TEST_ARG (default empty) -- narrows RUN_UNIT to one module (any with its own src/test/java)
#       or one test class by name; empty runs all modules that have tests.
#     INTEGRATION_TEST_ARG (default empty) -- narrows RUN_INTEGRATION to one scenario ("smoke") or
#       one test class by name; empty runs the whole integration-tests module.
#     SKIP_VAADIN (true/false, default false) -- adds -Dvaadin.skip=true to the reactor install,
#       skipping the frontend bundle (npm/Vite) for callers that only need compiled classes. Never
#       set when the resulting jar/target-classes need to be a real, runnable build (the plain
#       cache-priming build, or anything deploy-and-run.sh/e2e relies on) -- marketplace-app's own
#       jar/target-classes refresh into the shared volume is skipped whenever this is true, so a
#       partial build never overwrites what a real one produced.
#     NO_INSTALL (true/false, default false) -- skips the whole reactor install, the target-classes
#       refresh and the marketplace-app.jar copy, and tests against the jars an earlier build already
#       put into the shared volume; only for callers that ran a full build in the same pipeline just before.
#     BUILD_CONTAINER_NAME (default advertisement-build-only) -- namespaces this run's own reports
#       under /reports/$BUILD_CONTAINER_NAME/, so two concurrent invocations (e.g. run-all-tests.sh's
#       own direct call and deploy-and-run.sh's internal one, which already uses a distinct
#       BUILD_CONTAINER_NAME to avoid a Docker container-name collision) never collide writing into
#       the same shared test-reports volume at once.
#   May be exported directly in the calling shell if needed:
#     TESTCONTAINERS_RYUK_DISABLED / INTEGRATION_TESTS_POSTGRES_FIXED_PORT -- set by default by build-and-test.sh for nested Testcontainers; opt-in via --sandbox in integration-tests/run.sh
#       Testcontainers workarounds, passed through only if already set.
# Input: tar-piped repo source at /app; the shared maven-cache Docker volume at /root/.m2; the
#   shared test-reports Docker volume at /reports (RUN_UNIT/RUN_INTEGRATION/ARCHUNIT_METRICS=true
#   only -- see Outputs).
# Outputs: fresh jars for every module in the shared /root/.m2 (library modules installed;
#   marketplace-app's own JAR copied to /root/.m2/artifacts/marketplace-app.jar); each module's own
#   target/classes also refreshed under /root/.m2/target-classes/<module>/, for scripts/sonar/run.sh
#   to mount and read directly instead of compiling locally. RUN_UNIT/
#   RUN_INTEGRATION=true -- PASSED/FAILED summary on stdout, failing test files listed; Surefire
#   reports copied to $REPORTS_DIR/surefire/<module>/; RUN_UNIT=true also copies each module's JaCoCo
#   XML to $REPORTS_DIR/jacoco/<module>.xml and its HTML report to
#   $REPORTS_DIR/jacoco/<module>/index.html, and RUN_INTEGRATION=true writes the aggregate as
#   $REPORTS_DIR/jacoco/integration-tests-aggregate.xml plus HTML under
#   $REPORTS_DIR/jacoco/integration-tests-aggregate/; the full raw console log for whichever phase
#   actually ran (only that phase's own log file exists) also copied to $LOGS_DIR/
#   (unit-tests.log/integration-tests.log/archunit-metrics.log) -- never lost to terminal
#   scrollback, unlike the stdout copy alone. ARCHUNIT_METRICS=true -- architecture-
#   metrics.json moved to $REPORTS_DIR/architecture-metrics.json. A build-info.txt (BUILD_CONTAINER_NAME,
#   timestamp, which of RUN_UNIT/RUN_INTEGRATION/ARCHUNIT_METRICS/SKIP_VAADIN were set) is always
#   written to $LOGS_DIR/, so anyone looking at the volume can tell which invocation produced
#   what. $REPORTS_DIR (/reports/$BUILD_CONTAINER_NAME) lives on the shared test-reports named
#   Docker volume (never a WSL/Windows-drive path, so never subject to the docker-desktop-bind-mounts
#   issue documented in .claude/nav/adr-index.md), reaching the host via run.sh's own `docker cp` from
#   this container (while it's still running) after the build finishes. RUN_INTEGRATION=true also
#   mirrors run.log + surefire/ into $REPORTS_DIR/it-mirror/, copied out by run.sh's own second,
#   separate docker cp -- keeps integration-tests/reports/ fresh whenever integration tests run
#   through this script, not only via integration-tests/run.sh's own direct invocation.
#   $REPORTS_DIR/jacoco/tests.passed is written only when every requested test phase of an unfiltered run passed.
#   When unit and integration tests both ran unfiltered and passed, on jars this run installed, /reports/last-full-run/
#   on the same volume is replaced with that run's JaCoCo XML (jacoco/), each module's compiled classes (classes/),
#   the hash of the sources it was built from (source.sha1) and the finish time (finished-at); no other run changes it.
# Returns: 0 on success, non-zero on build/test failure, also when a narrowed run (UNIT_TEST_ARG, INTEGRATION_TEST_ARG)
#   ran no test.
# ────────────────────────────────────────────────────────────────────────────
set -euo pipefail

ROOT=/app
source "$ROOT/scripts/utils/require-tests-ran.sh"
source "$ROOT/scripts/utils/source-fingerprint.sh"
cd "$ROOT"
# Hashed before the build, which writes generated files into the tree.
SOURCE_PATHS=$(source_paths .)
SOURCE_HASH=$(hash_files $SOURCE_PATHS)

# Namespaced by BUILD_CONTAINER_NAME, so concurrent invocations never write into the same test-reports folder.
REPORTS_DIR="/reports/${BUILD_CONTAINER_NAME:-advertisement-build-only}"
# A marker left by an earlier run of the same container name must never count for this run.
rm -f "$REPORTS_DIR/jacoco/tests.passed"
# Raw process logs live apart from REPORTS_DIR (test results only), so each goes to its own host folder with one docker cp.
LOGS_DIR="/reports/logs/${BUILD_CONTAINER_NAME:-advertisement-build-only}"

trap '_rc=$?; echo ""; echo "=== FAILED (exit $_rc) ==="; exit $_rc' ERR

# ── Serialize concurrent mvn invocations against the shared .m2 volume ────────
# The lock lives in the shared .m2 volume, so every container running this script sees it; a second caller waits for the first.
MVN_LOCK=/root/.m2/.build.lock
ARTIFACT_DIR=/root/.m2/artifacts
ARTIFACT="$ARTIFACT_DIR/marketplace-app.jar"

# ── Build: full reactor install and shared-artifact refresh; skipped when NO_INSTALL=true ─────
if [ "${NO_INSTALL:-false}" = "true" ]; then
  echo "=== Install skipped (--no-install): using the jars already in the shared maven-cache ==="
else
  echo ""
  echo "=== Building (full reactor) ==="
  mkdir -p "$ARTIFACT_DIR"
  # SKIP_VAADIN=true skips the frontend bundle (about 3-4 min) for callers that need only compiled classes; never set for a jar that must run.
  MVN_INSTALL_FLAGS="-DskipTests"
  [ "$SKIP_VAADIN" = "true" ] && MVN_INSTALL_FLAGS="$MVN_INSTALL_FLAGS -Dvaadin.skip=true"
  flock "$MVN_LOCK" -c "./mvnw install $MVN_INSTALL_FLAGS"

  # ── Also refresh each module's target/classes in the shared volume for sonar.java.binaries; marketplace-app only without SKIP_VAADIN (its output would lack the frontend bundle) ──
  # The module list comes from the root pom.xml, without the test-only integration-tests.
  TARGET_CLASSES_DIR=/root/.m2/target-classes
  mkdir -p "$TARGET_CLASSES_DIR"
  # Pure grep/sed, not python3: the build container has only a JDK.
  TARGET_CLASSES_MODULES=$(sed -n '/<modules>/,/<\/modules>/p' "$ROOT/pom.xml" \
    | grep -oE '<module>[^<]+</module>' | sed -E 's#</?module>##g' | grep -v '^integration-tests$')
  for module in $TARGET_CLASSES_MODULES; do
    if [ "$module" = "marketplace-app" ] && [ "$SKIP_VAADIN" = "true" ]; then
      continue
    fi
    if [ -d "$ROOT/$module/target/classes" ]; then
      rm -rf "${TARGET_CLASSES_DIR:?}/${module:?module must be set}"
      mkdir -p "$TARGET_CLASSES_DIR/$module"
      cp -r "$ROOT/$module/target/classes/." "$TARGET_CLASSES_DIR/$module/"
    fi
  done

  if [ "$SKIP_VAADIN" != "true" ]; then
    JARS=("$ROOT/marketplace-app/target/"*.jar)
    if [ -f "${JARS[0]}" ]; then
      cp "${JARS[0]}" "$ARTIFACT"
      echo "marketplace-app.jar refreshed in the shared volume."
    fi
  fi
  echo ""
  echo "=== Build done ==="
fi

# ── build-info.txt: always written to $LOGS_DIR (process metadata, not a test result), so anyone can tell which invocation and flags produced the folder ──
mkdir -p "$LOGS_DIR"
cat > "$LOGS_DIR/build-info.txt" <<EOF
BUILD_CONTAINER_NAME=${BUILD_CONTAINER_NAME:-advertisement-build-only}
timestamp=$(date -u +%Y-%m-%dT%H:%M:%SZ)
RUN_UNIT=${RUN_UNIT:-false}
RUN_INTEGRATION=${RUN_INTEGRATION:-false}
ARCHUNIT_METRICS=${ARCHUNIT_METRICS:-false}
SKIP_VAADIN=${SKIP_VAADIN:-false}
NO_INSTALL=${NO_INSTALL:-false}
UNIT_TEST_ARG=${UNIT_TEST_ARG:-}
INTEGRATION_TEST_ARG=${INTEGRATION_TEST_ARG:-}
EOF

# ── From here on test failures are read from $? and summarized, never aborting: the ERR trap above would exit on the first failed job and hide the real cause ──
trap - ERR

# ── Unit tests: plain JUnit, no Docker needed ─────────────────────────────────
# No flock here: once ~/.m2 is installed this block only reads it and uses other target/ folders than the integration block, so both can run at once.
run_unit_tests() {
  # Module list derived from root pom.xml (modules with their own src/test/java), never hand-maintained.
  ALL_UNIT_MODULES=$(sed -n '/<modules>/,/<\/modules>/p' "$ROOT/pom.xml" \
    | grep -oE '<module>[^<]+</module>' | sed -E 's#</?module>##g' \
    | grep -v '^integration-tests$' \
    | while read -r m; do
        [ -n "$(find "$ROOT/$m/src/test/java" -name '*.java' 2>/dev/null | head -1)" ] && echo "$m"
      done | paste -sd,)
  UNIT_MODULES="$ALL_UNIT_MODULES"
  UNIT_TEST_FLAG=""
  if echo ",$ALL_UNIT_MODULES," | grep -q ",$UNIT_TEST_ARG,"; then
    UNIT_MODULES="$UNIT_TEST_ARG"
  elif [ -n "$UNIT_TEST_ARG" ]; then
    UNIT_TEST_FLAG="-Dtest=${UNIT_TEST_ARG} -Dsurefire.failIfNoSpecifiedTests=false"
  fi

  ./mvnw -pl "$UNIT_MODULES" test $UNIT_TEST_FLAG > /tmp/unit-tests.log 2>&1
  UNIT_EXIT=$?
  # A narrowed run that matched no test ends 0, so the reports are checked; a module name asks for any test of it.
  if [ "$UNIT_EXIT" -eq 0 ] && [ -n "$UNIT_TEST_ARG" ]; then
    local pattern='*' report_dirs=()
    [ -z "$UNIT_TEST_FLAG" ] || pattern="$UNIT_TEST_ARG"
    for m in ${UNIT_MODULES//,/ }; do report_dirs+=("$ROOT/$m/target/surefire-reports"); done
    require_tests_ran "$pattern" "${report_dirs[@]}" >> /tmp/unit-tests.log 2>&1 || UNIT_EXIT=1
  fi

  mkdir -p "$LOGS_DIR"
  cp /tmp/unit-tests.log "$LOGS_DIR/unit-tests.log"

  mkdir -p "$REPORTS_DIR/surefire" "$REPORTS_DIR/jacoco"
  for m in $(echo "$ALL_UNIT_MODULES" | tr ',' ' '); do
    if [ -d "$ROOT/$m/target/surefire-reports" ]; then
      mkdir -p "$REPORTS_DIR/surefire/$m"
      cp -r "$ROOT/$m"/target/surefire-reports/* "$REPORTS_DIR/surefire/$m/" 2>/dev/null || true
    fi
    if [ -f "$ROOT/$m/target/site/jacoco/jacoco.xml" ]; then
      cp "$ROOT/$m/target/site/jacoco/jacoco.xml" "$REPORTS_DIR/jacoco/$m.xml"
      mkdir -p "$REPORTS_DIR/jacoco/$m"
      cp -r "$ROOT/$m"/target/site/jacoco/. "$REPORTS_DIR/jacoco/$m/"
    fi
  done
  return $UNIT_EXIT
}

print_unit_summary() {
  cat /tmp/unit-tests.log
  echo ""
  if [ "$UNIT_EXIT" -eq 0 ]; then
    echo "===== UNIT TESTS PASSED ====="
  else
    echo "===== UNIT TESTS FAILED (exit $UNIT_EXIT) ====="
    echo "Failing tests, if any:"
    grep -rl '<<< FAILURE!\|<<< ERROR!' "$REPORTS_DIR"/surefire/*/*.txt 2>/dev/null | sed 's|.*/||' || true
  fi
}

# ── Integration tests: Testcontainers spins up its own Postgres via docker.sock ──
# -Dsurefire.excludedGroups= (empty) overrides the pom's "testcontainers" exclusion; without it every @Tag("testcontainers") test is skipped.
run_integration_tests() {
  # Ryuk is disabled here, so remove a Testcontainers container a crashed earlier run left on this run's own fixed port.
  if [ -n "${TESTCONTAINERS_RYUK_DISABLED:-}" ] && [ -n "${INTEGRATION_TESTS_POSTGRES_FIXED_PORT:-}" ]; then
    docker ps -aq --filter "label=org.testcontainers=true" --filter "publish=$INTEGRATION_TESTS_POSTGRES_FIXED_PORT" | xargs -r docker rm -f
  fi

  INTEGRATION_TEST_PATTERN="$INTEGRATION_TEST_ARG"
  [ "$INTEGRATION_TEST_ARG" = "smoke" ] && INTEGRATION_TEST_PATTERN=PostgresContainerSmokeTest
  if [ -n "$INTEGRATION_TEST_PATTERN" ]; then
    INTEGRATION_TEST_FLAG="-Dtest=${INTEGRATION_TEST_PATTERN} -Dsurefire.failIfNoSpecifiedTests=false"
  else
    # A whole-module run must fail, not skip, OperationCoverageTest when a Level 3 scenario class did not run.
    INTEGRATION_TEST_FLAG="-Dlevel3.requireCoverage=true"
  fi

  # JaCoCo's append-mode default would otherwise mix in a stale exec file from reused container state.
  rm -f "$ROOT/integration-tests/target/jacoco.exec"
  ./mvnw -pl integration-tests test -Dsurefire.excludedGroups= $INTEGRATION_TEST_FLAG > /tmp/integration-tests.log 2>&1
  INTEGRATION_EXIT=$?
  if [ "$INTEGRATION_EXIT" -eq 0 ] && [ -n "$INTEGRATION_TEST_PATTERN" ]; then
    require_tests_ran "$INTEGRATION_TEST_PATTERN" "$ROOT/integration-tests/target/surefire-reports" >> /tmp/integration-tests.log 2>&1 || INTEGRATION_EXIT=1
  fi

  mkdir -p "$LOGS_DIR"
  cp /tmp/integration-tests.log "$LOGS_DIR/integration-tests.log"

  mkdir -p "$REPORTS_DIR/surefire/integration-tests"
  cp -r "$ROOT"/integration-tests/target/surefire-reports/* "$REPORTS_DIR/surefire/integration-tests/" 2>/dev/null || true

  # Mirrors integration-tests/reports/ (surefire/ only, no run.log); run.sh copies it out separately so that folder stays fresh when tests run through this script.
  mkdir -p "$REPORTS_DIR/it-mirror/surefire"
  cp -r "$ROOT"/integration-tests/target/surefire-reports/* "$REPORTS_DIR/it-mirror/surefire/" 2>/dev/null || true

  # Coverage per starter comes from the standalone JaCoCo CLI: the Maven report-aggregate goal sees no dependency modules in a scoped -pl run and produced an empty report.
  mkdir -p "$REPORTS_DIR/jacoco"
  JACOCO_VERSION=$(grep -m1 '<jacoco.version>' "$ROOT/pom.xml" | sed -E 's#.*<jacoco.version>([^<]+)</jacoco.version>.*#\1#')
  JACOCO_CLI_JAR="/root/.m2/repository/org/jacoco/org.jacoco.cli/$JACOCO_VERSION/org.jacoco.cli-$JACOCO_VERSION-nodeps.jar"
  [ -f "$JACOCO_CLI_JAR" ] || ./mvnw -q dependency:get -Dartifact=org.jacoco:org.jacoco.cli:"$JACOCO_VERSION":jar:nodeps
  # Same module set integration-tests/pom.xml declares as <dependency> -- derived from its own
  # <dependencies> block (every org.ost artifactId) so this can't go stale like a hand-copied list.
  JACOCO_AGGREGATE_MODULES=$(python3 -c "
import re
with open('$ROOT/integration-tests/pom.xml') as f:
    pom = f.read()
deps_block = re.search(r'<dependencies>(.*?)</dependencies>', pom, re.S).group(1)
deps = re.findall(r'<dependency>\s*<groupId>org\.ost</groupId>\s*<artifactId>([^<]+)</artifactId>', deps_block)
print(' '.join(deps))
")
  # Reads each dependency's installed .m2 jar, not its target/classes, which the parallel unit job may still be compiling.
  PROJECT_VERSION=$(grep -A2 '<artifactId>advertisement-parent</artifactId>' "$ROOT/pom.xml" | grep -m1 '<version>' | sed -E 's#.*<version>([^<]+)</version>.*#\1#')
  CLI_REPORT_ARGS=()
  for m in $JACOCO_AGGREGATE_MODULES; do
    MODULE_JAR="/root/.m2/repository/org/ost/$m/$PROJECT_VERSION/$m-$PROJECT_VERSION.jar"
    [ -f "$MODULE_JAR" ] && CLI_REPORT_ARGS+=(--classfiles "$MODULE_JAR")
    [ -d "$ROOT/$m/src/main/java" ] && CLI_REPORT_ARGS+=(--sourcefiles "$ROOT/$m/src/main/java")
  done
  if [ -f "$JACOCO_CLI_JAR" ] && [ -f "$ROOT/integration-tests/target/jacoco.exec" ]; then
    java -jar "$JACOCO_CLI_JAR" report "$ROOT/integration-tests/target/jacoco.exec" \
      "${CLI_REPORT_ARGS[@]}" --xml "$REPORTS_DIR/jacoco/integration-tests-aggregate.xml" \
      --html "$REPORTS_DIR/jacoco/integration-tests-aggregate" \
      --name "integration-tests aggregate"
  fi

  return $INTEGRATION_EXIT
}

print_integration_summary() {
  cat /tmp/integration-tests.log
  echo ""
  if [ "$INTEGRATION_EXIT" -eq 0 ]; then
    echo "===== INTEGRATION TESTS PASSED ====="
  else
    echo "===== INTEGRATION TESTS FAILED (exit $INTEGRATION_EXIT) ====="
    echo "Failing tests, if any:"
    grep -l '<<< FAILURE!\|<<< ERROR!' "$REPORTS_DIR"/surefire/integration-tests/*.txt 2>/dev/null | sed 's|.*/||' || true
  fi
}

# ── ArchUnit metrics export: needs the full reactor installed and shares marketplace-app's target/ with the unit tests, so it runs in their group; off by default, as a cold run takes minutes ──
run_archunit_metrics() {
  ./mvnw -pl marketplace-app test -Dtest=ArchitectureMetricsExport -Dsurefire.failIfNoSpecifiedTests=false > /tmp/archunit-metrics.log 2>&1
  ARCHUNIT_METRICS_EXIT=$?

  mkdir -p "$LOGS_DIR"
  cp /tmp/archunit-metrics.log "$LOGS_DIR/archunit-metrics.log"

  mkdir -p "$REPORTS_DIR"
  if [ -f "$ROOT/marketplace-app/target/architecture-metrics.json" ]; then
    mv "$ROOT/marketplace-app/target/architecture-metrics.json" "$REPORTS_DIR/architecture-metrics.json"
  fi
  return $ARCHUNIT_METRICS_EXIT
}

print_archunit_metrics_summary() {
  cat /tmp/archunit-metrics.log
  echo ""
  if [ "$ARCHUNIT_METRICS_EXIT" -eq 0 ]; then
    echo "===== ARCHUNIT METRICS EXPORT PASSED ====="
  else
    echo "===== ARCHUNIT METRICS EXPORT FAILED (exit $ARCHUNIT_METRICS_EXIT) ====="
  fi
}

# ── Everything touching marketplace-app's target/ (unit tests, ArchUnit export) runs in sequence in one group; only the integration tests, with their own target/, run beside it; the group prints itself, because a backgrounded subshell's variables are lost ──
run_marketplace_app_group() {
  GROUP_EXIT=0
  if [ "$RUN_UNIT" = "true" ]; then
    run_unit_tests
    UNIT_EXIT=$?
    print_unit_summary
    [ "$UNIT_EXIT" -eq 0 ] || GROUP_EXIT=$UNIT_EXIT
  fi
  if [ "$ARCHUNIT_METRICS" = "true" ]; then
    run_archunit_metrics
    ARCHUNIT_METRICS_EXIT=$?
    print_archunit_metrics_summary
    [ "$ARCHUNIT_METRICS_EXIT" -eq 0 ] || GROUP_EXIT=$ARCHUNIT_METRICS_EXIT
  fi
  return $GROUP_EXIT
}

NEED_MARKETPLACE_APP_GROUP=false
if [ "$RUN_UNIT" = "true" ] || [ "$ARCHUNIT_METRICS" = "true" ]; then
  NEED_MARKETPLACE_APP_GROUP=true
fi

FINAL_EXIT=0
if $NEED_MARKETPLACE_APP_GROUP && [ "$RUN_INTEGRATION" = "true" ]; then
  echo ""
  echo "=== Running marketplace-app tests + integration tests in parallel ==="
  set +e
  run_marketplace_app_group & GROUP_PID=$!
  run_integration_tests & INTEGRATION_PID=$!
  wait $GROUP_PID; GROUP_EXIT=$?
  wait $INTEGRATION_PID; INTEGRATION_EXIT=$?
  set -e
  print_integration_summary
  echo "Surefire reports: scripts/build-and-test/reports/surefire/"
  [ "$GROUP_EXIT" -eq 0 ] || FINAL_EXIT=$GROUP_EXIT
  [ "$INTEGRATION_EXIT" -eq 0 ] || FINAL_EXIT=$INTEGRATION_EXIT
elif $NEED_MARKETPLACE_APP_GROUP; then
  echo ""
  echo "=== Running marketplace-app tests ==="
  set +e
  run_marketplace_app_group
  GROUP_EXIT=$?
  set -e
  echo "Surefire reports: scripts/build-and-test/reports/surefire/"
  FINAL_EXIT=$GROUP_EXIT
elif [ "$RUN_INTEGRATION" = "true" ]; then
  echo ""
  echo "=== Running integration tests ==="
  set +e
  run_integration_tests
  INTEGRATION_EXIT=$?
  set -e
  print_integration_summary
  echo "Surefire reports: scripts/build-and-test/reports/surefire/"
  FINAL_EXIT=$INTEGRATION_EXIT
fi
# Keeps what Sonar needs from a fully passed run; swapped in by rename, so a reader never sees a half-written folder.
store_full_run() {
  local store=/reports/last-full-run path
  local new="$store.new-${BUILD_CONTAINER_NAME:-advertisement-build-only}"
  rm -rf "$new" "$new.old"
  mkdir -p "$new/jacoco" "$new/classes"
  cp "$REPORTS_DIR"/jacoco/*.xml "$new/jacoco/"
  for path in $SOURCE_PATHS; do
    [ -d "$ROOT/$path/target/classes" ] || continue
    mkdir -p "$new/classes/$path"
    cp -r "$ROOT/$path/target/classes/." "$new/classes/$path/"
  done
  echo "$SOURCE_HASH" > "$new/source.sha1"
  date -u +%Y-%m-%dT%H:%M:%SZ > "$new/finished-at"
  [ ! -d "$store" ] || mv "$store" "$new.old"
  mv "$new" "$store"
  rm -rf "$new.old"
  echo "Full run stored for Sonar reuse (/reports/last-full-run)."
}

# Marks a run of the whole suite whose every requested test phase passed, so a coverage import can tell it from a failed or filtered run.
if [ "$FINAL_EXIT" -eq 0 ] && [ -z "$UNIT_TEST_ARG" ] && [ -z "$INTEGRATION_TEST_ARG" ] && { [ "$RUN_UNIT" = "true" ] || [ "$RUN_INTEGRATION" = "true" ]; }; then
  mkdir -p "$REPORTS_DIR/jacoco"
  touch "$REPORTS_DIR/jacoco/tests.passed"
fi
if [ "$FINAL_EXIT" -eq 0 ] && [ -z "$UNIT_TEST_ARG$INTEGRATION_TEST_ARG" ] && [ "$RUN_UNIT" = "true" ] \
  && [ "$RUN_INTEGRATION" = "true" ] && [ "${NO_INSTALL:-false}" != "true" ]; then
  store_full_run
fi
[ "$FINAL_EXIT" -eq 0 ] || exit $FINAL_EXIT
