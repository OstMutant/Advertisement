#!/bin/bash
# ── Header ──────────────────────────────────────────────────────────
# Description: Runs the Testcontainers-backed integration-tests module (real Postgres) with live
#   Maven output. Before testing it compares a fingerprint of every org.ost module integration-tests
#   depends on, directly or through another one (src/main, pom.xml and any resource folder outside the
#   module that its pom.xml names, the root pom.xml, lombok.config, .mvn and the installed JARs), with the
#   one of its last install, and runs `clean install` for those modules when they differ, so it never
#   tests against a stale JAR and never walks the whole reactor when nothing changed; --no-check bypasses
#   that check. Standalone entry point with capabilities build-and-test.sh does not replicate.
# Usage: bash integration-tests/run.sh [--sandbox] [--no-check] [smoke | <TestClass> [<TestClass> ...]]
#   (no arguments)  every test in the module
#   smoke           PostgresContainerSmokeTest only
#   <TestClass> ... one or more test classes by name (several are joined into one -Dtest list)
#   --sandbox       apply this sandbox's Docker workarounds (Ryuk disabled, fixed Postgres port 25436 unless
#                   the caller set one) and first remove the containers labelled org.testcontainers=true that
#                   publish that port; not needed on a normal developer machine
#   --no-check      skip the staleness check and test against whatever is already in ~/.m2
#   Flags can be combined in any order, e.g. --sandbox smoke.
# Uses: bash, docker (a reachable daemon), ./mvnw, java, awk, sed, find, sort, xargs, sha1sum,
#   scripts/utils/require-tests-ran.sh, scripts/utils/source-fingerprint.sh (hash_files).
# Env: TESTCONTAINERS_RYUK_DISABLED and INTEGRATION_TESTS_POSTGRES_FIXED_PORT (set by --sandbox; a port the
#   caller set wins over 25436);
#   GITHUB_ACTIONS (when set, --sandbox and those two variables are refused).
# Input: the org.ost <dependency> entries of integration-tests/pom.xml (aggregated into the coverage report)
#   and of the modules they lead to (checked for staleness), each module's source and installed JAR.
# Outputs: scripts/logs/integration-tests/run.log (full streamed output, replaced every run),
#   integration-tests/reports/surefire/ (one report per test class, replaced every run),
#   integration-tests/reports/jacoco/integration-tests-aggregate.xml; fresh JARs for the modules
#   when their fingerprint changed, kept in ~/.m2/integration-tests.fingerprint; the JaCoCo CLI jar is
#   downloaded into ~/.m2 when missing. Old Surefire reports and jacoco.exec are removed before the run.
# Returns: 0 when every selected test passed; the failing step's exit code otherwise (starter
#   install, Maven test run); 1 when a named test did not run, or when --sandbox or its variables are used
#   under GITHUB_ACTIONS; 2 on an unknown flag.
# ─────────────────────────────────────────────────────────────────

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
REPORT_DIR="$ROOT/integration-tests/reports"
# Separate from $REPORT_DIR -- a process log (run.log), not a test result, same logs-vs-reports
# split every other script in this repo now uses.
LOG_FILE="$ROOT/scripts/logs/integration-tests/run.log"
source "$ROOT/scripts/utils/source-fingerprint.sh"

SCENARIO=""
SANDBOX=""
NO_CHECK=""
for arg in "$@"; do
  if [ "$arg" = "--sandbox" ]; then
    SANDBOX=1
  elif [ "$arg" = "--no-check" ]; then
    NO_CHECK=1
  elif [[ "$arg" == -* ]]; then
    echo "Unknown flag: $arg -- see usage at the top of integration-tests/run.sh" >&2
    exit 2
  else
    SCENARIO="${SCENARIO:+$SCENARIO,}$arg"
  fi
done

# CI-environment guard: --sandbox and the sandbox-only env vars it sets are
# workarounds for this specific claude-dev sandbox's Docker networking limitations (see
# .claude/rules/scripts.md "Unit / Integration Tests") -- never needed, and never correct, on a real
# CI runner with normal Docker networking. Fail fast instead of letting someone copy-paste a
# --sandbox invocation into a future CI config without realizing why it's there.
if [ -n "$GITHUB_ACTIONS" ] && { [ -n "$SANDBOX" ] || [ -n "$TESTCONTAINERS_RYUK_DISABLED" ] || [ -n "$INTEGRATION_TESTS_POSTGRES_FIXED_PORT" ]; }; then
  echo "ERROR: --sandbox / TESTCONTAINERS_RYUK_DISABLED / INTEGRATION_TESTS_POSTGRES_FIXED_PORT" \
       "detected under GITHUB_ACTIONS. These are workarounds for this project's claude-dev sandbox" \
       "only -- a real CI runner has normal Docker networking and must never set them. Remove the" \
       "flag/env var from the CI config."
  exit 1
fi

# Docker daemon precheck: fail with a clear message here instead of letting the
# failure surface deep inside Testcontainers' own (slower, less clear) connection probing.
if ! docker info >/dev/null 2>&1; then
  echo "ERROR: Docker daemon not reachable. integration-tests requires a running Docker daemon" \
       "(Testcontainers starts a real Postgres container). Start Docker Desktop / dockerd and retry."
  exit 1
fi

TEST_PATTERN="$SCENARIO"
[ "$SCENARIO" = "smoke" ] && TEST_PATTERN=PostgresContainerSmokeTest
TEST_ARG=""
[ -z "$TEST_PATTERN" ] || TEST_ARG="-Dtest=${TEST_PATTERN} -Dsurefire.failIfNoSpecifiedTests=false"

ENV_PREFIX=()
if [ -n "$SANDBOX" ]; then
  # An own default port, so the database of a running build-and-test.sh is never taken for a leftover of this script.
  FIXED_PORT="${INTEGRATION_TESTS_POSTGRES_FIXED_PORT:-25436}"
  ENV_PREFIX+=("TESTCONTAINERS_RYUK_DISABLED=true" "INTEGRATION_TESTS_POSTGRES_FIXED_PORT=$FIXED_PORT")
  echo "Applying sandbox Docker workarounds (--sandbox): Ryuk disabled, fixed Postgres port $FIXED_PORT."
  # Ryuk is disabled above, so remove a Testcontainers container leaked on this port by a prior crashed run.
  docker ps -aq --filter "label=org.testcontainers=true" --filter "publish=$FIXED_PORT" | xargs -r docker rm -f
fi

cd "$ROOT" || exit 1

# The org.ost modules one pom.xml declares as dependencies.
org_ost_dependencies() {
  awk '/<groupId>org\.ost<\/groupId>/{getline; print}' "$1" \
    | sed -E 's#.*<artifactId>([^<]+)</artifactId>.*#\1#' \
    | grep -vE '^(advertisement-parent|integration-tests)$'
}

# Every module integration-tests compiles against, directly or through another module.
module_closure() {
  local found="" queue=(integration-tests) module dependency
  while [ ${#queue[@]} -gt 0 ]; do
    module="${queue[0]}"
    queue=("${queue[@]:1}")
    [ -f "$ROOT/$module/pom.xml" ] || { echo "ERROR: no pom.xml for module $module" >&2; return 1; }
    for dependency in $(org_ost_dependencies "$ROOT/$module/pom.xml"); do
      [[ " $found " == *" $dependency "* ]] && continue
      found+=" $dependency"
      queue+=("$dependency")
    done
  done
  tr ' ' '\n' <<< "$found" | sed '/^$/d' | sort
}

# Changes whenever a compile input of those modules or one of their installed JARs changes.
build_fingerprint() {
  local module dir paths=(pom.xml lombok.config .mvn)
  for module in $STARTER_MODULES; do
    paths+=("$module/pom.xml" "$module/src/main")
    # A module can also pack resources from outside its own folder.
    for dir in $(sed -n 's#.*<directory>\(\.\./[^<]*\)</directory>.*#\1#p' "$module/pom.xml"); do paths+=("$module/$dir"); done
  done
  {
    hash_files "${paths[@]}"
    for module in $STARTER_MODULES; do
      find "$HOME/.m2/repository/org/ost/$module" -name '*.jar' -printf '%p %s %T@\n' 2>/dev/null | LC_ALL=C sort
    done
  } | sha1sum | cut -d' ' -f1
}

if [ -n "$NO_CHECK" ]; then
  echo "Applying --no-check: skipping the staleness check — testing against whatever is already" \
       "in ~/.m2, even if stale."
else
  STARTER_MODULES="$(module_closure)" || exit 1
  STARTER_MODULES="$(paste -sd' ' <<< "$STARTER_MODULES")"
  STAMP="$HOME/.m2/integration-tests.fingerprint"
  if [ "$(cat "$STAMP" 2>/dev/null)" = "$(build_fingerprint)" ]; then
    echo "Sources and installed JARs are unchanged since the last install — skipping reactor rebuild."
  else
    echo "Sources or installed JARs differ from the last install — installing: $STARTER_MODULES"
    # clean, so a class deleted from the sources also leaves the JAR.
    ./mvnw clean install -pl "$(tr ' ' , <<< "$STARTER_MODULES")" -am -DskipTests
    INSTALL_EXIT=$?
    if [ "$INSTALL_EXIT" -ne 0 ]; then
      echo "===== FAILED (starter install exit $INSTALL_EXIT) ====="
      exit $INSTALL_EXIT
    fi
    build_fingerprint > "$STAMP"
  fi
fi

mkdir -p "$REPORT_DIR"
mkdir -p "$(dirname "$LOG_FILE")"
rm -f "$LOG_FILE"
rm -rf "$REPORT_DIR/surefire"
# Maven keeps both between runs: an old report would be copied out again, and the agent appends to jacoco.exec.
rm -rf "$ROOT/integration-tests/target/surefire-reports" "$ROOT/integration-tests/target/jacoco.exec"

# -Dsurefire.excludedGroups= (empty) overrides the pom's default "testcontainers" exclusion --
# this script's whole purpose is running these Docker-backed tests deliberately.
echo "Running: env ${ENV_PREFIX[*]} ./mvnw -pl integration-tests test -Dsurefire.excludedGroups= $TEST_ARG"
env "${ENV_PREFIX[@]}" ./mvnw -pl integration-tests test -Dsurefire.excludedGroups= $TEST_ARG 2>&1 | tee "$LOG_FILE"
EXIT_CODE=${PIPESTATUS[0]}

source "$ROOT/scripts/utils/require-tests-ran.sh"
if [ "$EXIT_CODE" -eq 0 ] && [ -n "$TEST_PATTERN" ]; then
  require_tests_ran "$TEST_PATTERN" "$ROOT/integration-tests/target/surefire-reports" || EXIT_CODE=1
fi

mkdir -p "$REPORT_DIR/surefire"
cp -r "$ROOT"/integration-tests/target/surefire-reports/* "$REPORT_DIR/surefire/" 2>/dev/null || true

# Attributes coverage back to the starters this run exercised, via the standalone JaCoCo CLI jar
# reading target/classes+src/main/java straight off disk -- not jacoco:report-aggregate (the Maven
# goal), which only sees dependency modules present in the *same reactor session* and this script's
# scoped `-pl integration-tests test` above never provides that, so it silently produces an empty
# report instead (see .claude/nav/adr-index.md).
JACOCO_VERSION="$(grep -m1 '<jacoco.version>' "$ROOT/pom.xml" | sed -E 's#.*<jacoco.version>([^<]+)</jacoco.version>.*#\1#')"
JACOCO_CLI_JAR="$HOME/.m2/repository/org/jacoco/org.jacoco.cli/$JACOCO_VERSION/org.jacoco.cli-$JACOCO_VERSION-nodeps.jar"
[ -f "$JACOCO_CLI_JAR" ] || ./mvnw -q dependency:get -Dartifact=org.jacoco:org.jacoco.cli:"$JACOCO_VERSION":jar:nodeps
# Every org.ost module integration-tests/pom.xml declares as a dependency, so a new module is covered without editing this list
JACOCO_AGGREGATE_MODULES="$(org_ost_dependencies "$ROOT/integration-tests/pom.xml" | sort -u)"
CLI_REPORT_ARGS=()
for m in $JACOCO_AGGREGATE_MODULES; do
  [ -d "$ROOT/$m/target/classes" ] && CLI_REPORT_ARGS+=(--classfiles "$ROOT/$m/target/classes")
  [ -d "$ROOT/$m/src/main/java" ] && CLI_REPORT_ARGS+=(--sourcefiles "$ROOT/$m/src/main/java")
done
if [ -f "$JACOCO_CLI_JAR" ] && [ -f "$ROOT/integration-tests/target/jacoco.exec" ]; then
  mkdir -p "$REPORT_DIR/jacoco"
  java -jar "$JACOCO_CLI_JAR" report "$ROOT/integration-tests/target/jacoco.exec" \
    "${CLI_REPORT_ARGS[@]}" --xml "$REPORT_DIR/jacoco/integration-tests-aggregate.xml" \
    --name "integration-tests aggregate"
fi

echo ""
if [ "$EXIT_CODE" -eq 0 ]; then
  echo "===== PASSED ====="
else
  echo "===== FAILED (exit $EXIT_CODE) ====="
  echo "Failing tests, if any:"
  grep -l '<<< FAILURE!\|<<< ERROR!' "$REPORT_DIR"/surefire/*.txt 2>/dev/null | sed 's|.*/||'
fi
echo "Full log:        $LOG_FILE"
echo "Surefire reports: $REPORT_DIR/surefire/"

exit $EXIT_CODE
