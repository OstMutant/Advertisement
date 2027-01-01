#!/usr/bin/env bash
# ── Header ──────────────────────────────────────────────────────────────────
# Description: Runs the SonarQube code analysis.
#   Runs SonarQube static analysis against the whole Maven reactor -- ensures the
#   SonarQube server and scanner containers run the pinned images, gets compiled classes and JaCoCo
#   coverage, uploads the analysis, and generates a local HTML report. Classes and coverage come from, in
#   this order: the runs SONAR_JACOCO_FROM names; the stored full run, when it was built from the current
#   sources (no tests run); otherwise scripts/build-and-test.sh --unit --integration, run here (no local
#   Java needed -- tests run for real, since coverage data only exists as a side effect of the test phase).
# Usage: bash scripts/sonar/run.sh [--no-gate] [--pull-latest]. --no-gate skips quality-gate
#   blocking (exits 0 whatever the gate result, but every other failure -- build, token, scanner,
#   report -- still exits non-zero); default blocks on a gate result of ERROR.
#   --pull-latest forces a Docker Hub pull check for both the SonarQube server and scanner images
#   even if already present locally; default skips the pull once an image exists locally (checking
#   Docker Hub on every run cost real time -- ~170s observed -- for no benefit on the common path).
# Uses: bash, docker (SonarQube server + scanner containers), scripts/build-and-test.sh,
#   scripts/utils/ensure-docker-plugins.sh's ensure_docker_compose, python3 (HTML report),
#   scripts/utils/agentic-output.sh (emit_agentic_success_block/emit_agentic_error_block), scripts/utils/project-label.sh,
#   scripts/utils/ensure-sonar-token.sh's ensure_sonar_token and read_sonar_token, scripts/utils/session-id.sh
#   (write_session_info), scripts/utils/docker-pull-retry.sh (docker_pull_retry), scripts/utils/usage-error.sh
#   (usage_error), scripts/utils/source-fingerprint.sh (source_paths, hash_files), grep.
# Env: SONAR_JACOCO_FROM (unset by default) -- space-separated BUILD_CONTAINER_NAMEs whose JaCoCo
#   XML reports in /reports/<name>/jacoco/ (test-reports volume) are imported instead of running
#   the build and tests; the compiled classes must already be in the Maven cache volume from an
#   earlier build, a name without XML files stops the run with an error, and when two names hold a
#   file of the same name the later name wins. Each listed folder also needs the tests.passed marker.
#   SONAR_REUSE_TESTS (default true) -- false always runs the tests instead of reusing the stored full run; the CI sets it.
#   MAVEN_CACHE_VOLUME (default maven-cache) -- the Docker volume mounted at /root/.m2 of the scanner container.
#   SONAR_SCANNER_CONTAINER (default sonar-scanner) -- name of the long-lived scanner container; a caller that uses a
#   different MAVEN_CACHE_VOLUME needs its own name, because the mount is fixed when the container is created.
#   TEST_REPORTS_VOLUME (default test-reports) -- the Docker volume mounted at /reports of the scanner container and of the build container.
#   SONAR_CPU_SHARES (unset by default) -- the relative CPU weight (Docker's own default is 1024) applied to the scanner container with
#   `docker update --cpu-shares`; it matters only while the CPU is busy, so a caller that runs the scan beside timing-sensitive
#   containers (the CI) sets a low value and the scan yields to them without being capped.
#   SONAR_BUILD_CONTAINER_NAME (default advertisement-build-only-sonar) -- name of the build container this script starts when it runs its own tests.
#   SONAR_BUILD_ARGS (default empty) -- extra flags for the build-and-test.sh call that runs this stage's own tests; the CI passes --no-install so the reactor built once by the build step is not installed again.
#   SONARQUBE_VERSION (default set in docker-compose.sonar.yml) -- the SonarQube server image tag
#   the compose file starts; the scanner image tag is fixed by SCANNER_IMAGE in this script.
# Input: sonar-project.properties, the root pom.xml (module list), the git-ignored token file
#   scripts/sonar/.sonar-token, each module's src/main/java (copied from the host into the
#   scanner container with `docker cp`, because volume mounts do not work when the caller is
#   itself a container), the Maven cache Docker volume's target-classes/<module> (mounted into
#   the scanner container), the stored full run in /reports/last-full-run/ of the test-reports volume and,
#   to compare with it, every file source_paths names, the running SonarQube server's own API.
# Outputs: analysis uploaded to http://localhost:9099/dashboard?id=advertisement (anonymous
#   browsing enabled every run -- see .claude/nav/adr-index.md); local report at
#   scripts/sonar/report/report.html, removed when the run starts so a failed run leaves none. Self-heals two things every run: the sonar token in the
#   git-ignored scripts/sonar/.sonar-token (regenerated via local admin/admin credentials and written back if
#   invalid/missing), and a stale-image DB_MIGRATION_NEEDED dead-end on the embedded database (not
#   supported -- local scan history is wiped via `docker compose down -v` and the server restarts
#   fresh on the new image) -- see .claude/nav/adr-index.md. Every run also rewrites sonar.sources and
#   sonar.java.binaries in sonar-project.properties from pom.xml when they differ from it, logs to
#   /tmp/sonar.log, and copies its run log to scripts/logs/sonar/.
# Returns: 0 on success, and with --no-gate whatever the quality gate result; non-zero if the quality gate result
#   is ERROR (the scanner log holds "QUALITY GATE STATUS: FAILED") and on every other failure, among them a scanner
#   that ended without a gate result and issues that could not be fetched for the report; 2 on an unknown flag.
#   Also prints a single-line AGENTIC_SUCCESS_BLOCK JSON marker on a clean finish, or an
#   AGENTIC_ERROR_BLOCK JSON marker (errorCategory/isRetryable/currentStep/description/
#   durationSeconds) on any failure path (script error, token generation, quality gate), for an
#   AI agent reading raw script output to parse machine-readable status instead of scraping free
#   text.
# ────────────────────────────────────────────────────────────────────────────
set -euo pipefail
SECONDS=0

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
source "$ROOT/scripts/utils/session-id.sh"

source "$ROOT/scripts/utils/agentic-output.sh"
source "$ROOT/scripts/utils/usage-error.sh"
source "$ROOT/scripts/utils/source-fingerprint.sh"

NO_GATE=""
PULL_LATEST=""
for arg in "$@"; do
  case "$arg" in
    --no-gate)     NO_GATE=1 ;;
    --pull-latest) PULL_LATEST=1 ;;
    *) usage_error scripts/sonar/run.sh "Unknown flag: $arg" ;;
  esac
done

LOG=/tmp/sonar.log
REPORT_DIR="$ROOT/scripts/sonar/report"
REPORT_FILE="$REPORT_DIR/report.html"
# The report of an earlier run must not pass for this one's.
rm -f "$REPORT_FILE"
source "$ROOT/scripts/utils/project-label.sh"
source "$ROOT/scripts/utils/docker-pull-retry.sh"
trap '_rc=$?; echo ""; echo "=== FAILED (exit $_rc) ==="; echo "Last output:"; tail -20 "$LOG" 2>/dev/null; echo "Full log: $LOG"; emit_agentic_error_block "transient" "true" "sonar-analysis" "Sonar script failed with exit code $_rc -- see log above (full log: $LOG)."; exit $_rc' ERR

SONAR_URL="http://localhost:9099"
COMPOSE_FILE="$ROOT/scripts/sonar/docker-compose.sonar.yml"
SCANNER_CONTAINER="${SONAR_SCANNER_CONTAINER:-sonar-scanner}"
PROPS_FILE="$ROOT/scripts/sonar/sonar-project.properties"
TOKEN_FILE="$ROOT/scripts/sonar/.sonar-token"

# ── Validate the sonar-project.properties module list against pom.xml and auto-fix drift (newline='' keeps the CRLF working tree intact) ──
echo "Validating sonar-project.properties module list against pom.xml..."
python3 - "$PROPS_FILE" "$ROOT" << 'PYEOF'
import re, sys

props_file = sys.argv[1]
pom_file = sys.argv[2] + "/pom.xml"

with open(pom_file) as f:
    pom = f.read()
modules_block = re.search(r"<modules>(.*?)</modules>", pom, re.S).group(1)
real_modules = re.findall(r"<module>([^<]+)</module>", modules_block)
real_modules = [m for m in real_modules if m != "integration-tests"]

with open(props_file, newline='') as f:
    lines = f.readlines()

def line_ending(l):
    return "\r\n" if l.endswith("\r\n") else "\n"

def rewrite_block(lines, key, suffix):
    start = None
    for i, l in enumerate(lines):
        if l.startswith(key + "="):
            start = i
            break
    if start is None:
        return lines, False
    nl = line_ending(lines[start])
    end = start
    while lines[end].rstrip("\r\n").endswith("\\"):
        end += 1
    new_lines = [f"{key}=\\{nl}"]
    for j, mod in enumerate(real_modules):
        suffix_line = f"  {mod}/{suffix}"
        if j < len(real_modules) - 1:
            new_lines.append(f"{suffix_line},\\{nl}")
        else:
            new_lines.append(f"{suffix_line}{nl}")
    old_block = lines[start:end + 1]
    if old_block == new_lines:
        return lines, False
    return lines[:start] + new_lines + lines[end + 1:], True

lines, changed1 = rewrite_block(lines, "sonar.sources", "src/main/java")
lines, changed2 = rewrite_block(lines, "sonar.java.binaries", "target/classes")

if changed1 or changed2:
    with open(props_file, "w", newline='') as f:
        f.writelines(lines)
    print("  sonar-project.properties module list updated to match pom.xml.")
else:
    print("  sonar-project.properties module list already matches pom.xml.")
PYEOF

# ── Ensure docker compose plugin is available ────────────────────────────────
source "$ROOT/scripts/utils/ensure-docker-plugins.sh"
ensure_docker_compose

# ── Ensure the SonarQube server image and container are up; the pull is skipped when the image exists locally, --pull-latest forces it (see .claude/nav/adr-index.md) ──
SERVER_IMAGE=$(docker compose -f "$COMPOSE_FILE" config --images)
if [ -n "$PULL_LATEST" ] || ! docker image inspect "$SERVER_IMAGE" >/dev/null 2>&1; then
  echo "Pulling SonarQube server image..."
  docker_pull_retry docker compose -f "$COMPOSE_FILE" pull -q
else
  echo "SonarQube server image already present locally -- skipping pull (use --pull-latest to force)."
fi
# ── Ensure server is up and the stored token is valid (shared with the sonar-analyst agent's MCP launcher) ──
source "$ROOT/scripts/utils/ensure-sonar-token.sh"
TOKEN_STATUS=0
ensure_sonar_token "$COMPOSE_FILE" "$TOKEN_FILE" "$SONAR_URL" || TOKEN_STATUS=$?
if [ "$TOKEN_STATUS" -eq 2 ]; then
  emit_agentic_error_block "transient" "true" "sonar-server" "The SonarQube server did not report UP in time -- see the message above."
  exit 1
elif [ "$TOKEN_STATUS" -eq 3 ]; then
  emit_agentic_error_block "transient" "true" "sonar-images" "The SonarQube images could not be listed or pulled -- see the message above."
  exit 1
elif [ "$TOKEN_STATUS" -ne 0 ]; then
  emit_agentic_error_block "permission" "false" "token-generation" "Failed to generate a new SonarQube token via admin/admin credentials -- an authorisation problem, not a transient one."
  exit 1
fi
SONAR_TOKEN=$(read_sonar_token "$TOKEN_FILE")

# ── Ensure the scanner image and container are up; same pull-skip rule, --pull-latest forces it (see .claude/nav/adr-index.md) ──
SCANNER_IMAGE="sonarsource/sonar-scanner-cli:12.4"
if [ -n "$PULL_LATEST" ] || ! docker image inspect "$SCANNER_IMAGE" >/dev/null 2>&1; then
  echo "Pulling scanner image..."
  docker_pull_retry docker pull -q "$SCANNER_IMAGE" >/dev/null
else
  echo "Scanner image already present locally -- skipping pull (use --pull-latest to force)."
fi
SCANNER_IMAGE_ID=$(docker image inspect -f '{{.Id}}' "$SCANNER_IMAGE")
CONTAINER_IMAGE_ID=$(docker inspect -f '{{.Image}}' "$SCANNER_CONTAINER" 2>/dev/null || true)
CONTAINER_STATUS=$(docker inspect -f '{{.State.Status}}' "$SCANNER_CONTAINER" 2>/dev/null || true)
if [ "$CONTAINER_IMAGE_ID" != "$SCANNER_IMAGE_ID" ] || [ "$CONTAINER_STATUS" != "running" ]; then
  [ -n "$CONTAINER_STATUS" ] && docker rm -f "$SCANNER_CONTAINER" >/dev/null
  docker run -d --name "$SCANNER_CONTAINER" --network host \
    --label "$PROJECT_LABEL" \
    -v "${MAVEN_CACHE_VOLUME:-maven-cache}:/root/.m2" -v "${TEST_REPORTS_VOLUME:-test-reports}:/reports" \
    "$SCANNER_IMAGE" sleep 86400 >/dev/null
fi
[ -n "${SONAR_CPU_SHARES:-}" ] && docker update --cpu-shares "$SONAR_CPU_SHARES" "$SCANNER_CONTAINER" >/dev/null
# --user root: the scanner image runs as a non-root user, so the root-owned /reports volume rejects mkdir otherwise.
docker exec --user root "$SCANNER_CONTAINER" mkdir -p /reports/sonar >/dev/null 2>&1 || true

# Prune any now-dangling image left by either freshness check above (same as deploy-and-run.sh, see .claude/nav/adr-index.md).
docker image prune -f >/dev/null

# ── Coverage and classes: named finished runs, else the stored full run of the same sources, else a test run here; the distinct container name allows a parallel Dagu branch ──
SONAR_BUILD_CONTAINER_NAME="${SONAR_BUILD_CONTAINER_NAME:-advertisement-build-only-sonar}"
SONAR_JACOCO_FROM="${SONAR_JACOCO_FROM:-}"
CLASSES_DIR=/root/.m2/target-classes
JACOCO_DIR="/reports/$SONAR_BUILD_CONTAINER_NAME/jacoco"
if [ -n "${SONAR_JACOCO_FROM// /}" ]; then
  echo "Skipping the test run: importing JaCoCo reports from: $SONAR_JACOCO_FROM"
else
  RUN_TESTS=1
  if [ "${SONAR_REUSE_TESTS:-true}" = "false" ]; then
    echo "Running the tests: reuse is switched off (SONAR_REUSE_TESTS=false)."
  else
    CURRENT_HASH=$(cd "$ROOT" && paths=$(source_paths .) && hash_files $paths)
    # Copied first and read from the copy, so a run that replaces the stored one meanwhile cannot mix two runs.
    docker exec --user root "$SCANNER_CONTAINER" bash -c 'rm -rf /tmp/sonar-reuse && { [ ! -d /reports/last-full-run ] || cp -r /reports/last-full-run /tmp/sonar-reuse; }'
    STORED_HASH=$(docker exec --user root "$SCANNER_CONTAINER" bash -c '[ ! -f /tmp/sonar-reuse/source.sha1 ] || cat /tmp/sonar-reuse/source.sha1')
    if [ -z "$STORED_HASH" ]; then
      echo "Running the tests: no stored full run (unit and integration, unfiltered, without --no-install)."
    elif [ "$STORED_HASH" != "$CURRENT_HASH" ]; then
      echo "Running the tests: the sources differ from those of the stored full run."
    else
      RUN_TESTS=""
      CLASSES_DIR=/tmp/sonar-reuse/classes
      JACOCO_DIR=/tmp/sonar-reuse/jacoco
      FINISHED_AT=$(docker exec --user root "$SCANNER_CONTAINER" cat /tmp/sonar-reuse/finished-at)
      echo "Reusing the full run finished at $FINISHED_AT: sources unchanged, no tests run."
    fi
  fi
  if [ -n "$RUN_TESTS" ]; then
    echo "Building and testing modules via build-and-test.sh..."
    BUILD_CONTAINER_NAME="$SONAR_BUILD_CONTAINER_NAME" bash "$ROOT/scripts/build-and-test.sh" --unit --integration ${SONAR_BUILD_ARGS:-}
  fi
fi

# ── Copy source files from host; compiled classes come from $CLASSES_DIR inside the scanner container ────
echo "Copying source files..."
docker exec --user root "$SCANNER_CONTAINER" rm -rf /tmp/sonar-src
docker exec "$SCANNER_CONTAINER" mkdir -p /tmp/sonar-src

# Module list derived from pom.xml, same as the sonar-project.properties validator above.
MODULES_LIST=$(python3 -c "
import re
with open('$ROOT/pom.xml') as f:
    pom = f.read()
modules_block = re.search(r'<modules>(.*?)</modules>', pom, re.S).group(1)
real_modules = re.findall(r'<module>([^<]+)</module>', modules_block)
print(' '.join(m for m in real_modules if m != 'integration-tests'))
")

for module in $MODULES_LIST; do
  if [ -d "$ROOT/$module/src/main/java" ]; then
    docker exec "$SCANNER_CONTAINER" mkdir -p "/tmp/sonar-src/$module/src/main/java"
    docker cp "$ROOT/$module/src/main/java/." "$SCANNER_CONTAINER:/tmp/sonar-src/$module/src/main/java/"
  fi
  if docker exec --user root "$SCANNER_CONTAINER" test -d "$CLASSES_DIR/$module"; then
    docker exec --user root "$SCANNER_CONTAINER" mkdir -p "/tmp/sonar-src/$module/target/classes"
    docker exec --user root "$SCANNER_CONTAINER" bash -c "cp -r $CLASSES_DIR/$module/. /tmp/sonar-src/$module/target/classes/"
  fi
done

# ── Carry JaCoCo XML reports into /tmp/sonar-src (already on the mounted test-reports volume) ──
docker exec --user root "$SCANNER_CONTAINER" mkdir -p /tmp/sonar-src/jacoco-reports
if [ -n "${SONAR_JACOCO_FROM// /}" ]; then
  for jacoco_src in $SONAR_JACOCO_FROM; do
    if ! docker exec --user root "$SCANNER_CONTAINER" test -f "/reports/$jacoco_src/jacoco/tests.passed"; then
      echo "ERROR: $jacoco_src did not pass its tests (no tests.passed marker) -- its reports are kept but not imported" >&2
      exit 1
    fi
    docker exec --user root "$SCANNER_CONTAINER" bash -c \
      "cp /reports/$jacoco_src/jacoco/*.xml /tmp/sonar-src/jacoco-reports/ 2>/dev/null || true"
    if ! docker exec --user root "$SCANNER_CONTAINER" bash -c "ls /reports/$jacoco_src/jacoco/*.xml >/dev/null 2>&1"; then
      echo "ERROR: no JaCoCo XML in /reports/$jacoco_src/jacoco -- run that test stage first" >&2
      exit 1
    fi
  done
else
  docker exec --user root "$SCANNER_CONTAINER" bash -c \
    "cp $JACOCO_DIR/*.xml /tmp/sonar-src/jacoco-reports/ 2>/dev/null || true"
fi

docker cp "$PROPS_FILE" "$SCANNER_CONTAINER:/tmp/sonar-src/sonar-project.properties"

# ── Run analysis: exit code read via PIPESTATUS (see .claude/nav/adr-index.md); qualitygate.wait stays on even with --no-gate so the HTML report finds server-side results ──
GATE_FLAG="-Dsonar.qualitygate.wait=true"

echo "Running SonarQube analysis..."
EXIT_CODE=0
docker exec "$SCANNER_CONTAINER" sonar-scanner \
  -Dproject.settings=/tmp/sonar-src/sonar-project.properties \
  -Dsonar.projectBaseDir=/tmp/sonar-src \
  -Dsonar.token="$SONAR_TOKEN" \
  $GATE_FLAG 2>&1 | tee "$LOG" || EXIT_CODE=${PIPESTATUS[0]}

# run.log goes into the reports volume (inspectable via docker exec) and to scripts/logs/sonar/, apart from the reports.
copy_run_log() {
  cat "$LOG" | docker exec --user root -i "$SCANNER_CONTAINER" sh -c "cat > /reports/sonar/run.log" 2>/dev/null || true
  # docker cp creates the destination directory when missing.
  docker cp "$SCANNER_CONTAINER":/reports/sonar/. "$ROOT/scripts/logs/sonar/" 2>/dev/null || true
  write_session_info "$ROOT/scripts/logs/sonar" sonar
}
copy_run_log

# A non-zero scanner is a gate result only when it says so; otherwise nothing was analysed and there is no report.
GATE_FAILED=""
if [ "$EXIT_CODE" -ne 0 ]; then
  if grep -q 'QUALITY GATE STATUS: FAILED' "$LOG"; then
    GATE_FAILED=1
  else
    echo ""
    echo "=== FAILED (scanner exit $EXIT_CODE, no quality gate result) === log: $ROOT/scripts/logs/sonar/run.log"
    emit_agentic_error_block "transient" "true" "sonar-analysis" "The Sonar scanner failed with exit code $EXIT_CODE before a quality gate result -- see the log above."
    exit "$EXIT_CODE"
  fi
fi

# ── Generate HTML report (runs inside sonar-scanner container) ────────────────
mkdir -p "$REPORT_DIR"

echo "Generating HTML report..."

cat > /tmp/sonar-gen-report.py << 'PYEOF'
import urllib.request, urllib.error, json, datetime, os, base64

token = os.environ.get("SONAR_TOKEN", "")
url = "http://localhost:9099/api/issues/search?projectKeys=advertisement&ps=500&resolved=false&s=SEVERITY&asc=false"
req = urllib.request.Request(url)
if token:
    creds = base64.b64encode(f"{token}:".encode()).decode()
    req.add_header("Authorization", f"Basic {creds}")
try:
    with urllib.request.urlopen(req, timeout=10) as r:
        data = json.loads(r.read())
except Exception as e:
    print(f"  ERROR: could not fetch issues from SonarQube API: {e}")
    raise SystemExit(1)

issues = data.get("issues", [])
total  = data.get("total", len(issues))
now    = datetime.datetime.now().strftime("%Y-%m-%d %H:%M")

SEV_COLOR = {
    "BLOCKER":  ("#c0392b", "#fff"),
    "CRITICAL": ("#e67e22", "#fff"),
    "MAJOR":    ("#f39c12", "#000"),
    "MINOR":    ("#2980b9", "#fff"),
    "INFO":     ("#7f8c8d", "#fff"),
}
TYPE_ICON = {"BUG": "🐛", "VULNERABILITY": "🔒", "CODE_SMELL": "👃"}

counts = {}
for i in issues:
    counts[i.get("severity","?")] = counts.get(i.get("severity","?"), 0) + 1

summary_cells = ""
for sev in ["BLOCKER","CRITICAL","MAJOR","MINOR","INFO"]:
    if sev in counts:
        bg, fg = SEV_COLOR[sev]
        summary_cells += f'<span style="background:{bg};color:{fg};padding:4px 10px;border-radius:4px;font-size:13px;font-weight:bold">{sev}: {counts[sev]}</span> '

rows = ""
for i in issues:
    sev  = i.get("severity", "")
    typ  = i.get("type", "")
    comp = i.get("component", "").split(":")[-1]
    line = i.get("line", "")
    msg  = i.get("message", "").replace("<","&lt;").replace(">","&gt;")
    rule = i.get("rule", "")
    bg, fg = SEV_COLOR.get(sev, ("#eee","#000"))
    icon = TYPE_ICON.get(typ, "")
    rows += f"""<tr>
      <td><span style="background:{bg};color:{fg};padding:2px 7px;border-radius:3px;font-size:12px;white-space:nowrap">{sev}</span></td>
      <td style="text-align:center">{icon}</td>
      <td style="font-family:monospace;font-size:12px;word-break:break-all">{comp}</td>
      <td style="text-align:center">{line}</td>
      <td>{msg}</td>
      <td style="font-size:11px;color:#777">{rule}</td>
    </tr>"""

html = f"""<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="UTF-8">
<title>SonarQube Report — advertisement</title>
<style>
  body  {{ font-family: -apple-system,BlinkMacSystemFont,"Segoe UI",sans-serif; margin: 32px; color: #222; }}
  h1    {{ font-size: 22px; margin-bottom: 4px; }}
  .meta {{ color: #777; font-size: 13px; margin-bottom: 20px; }}
  .summary {{ margin-bottom: 20px; display: flex; gap: 8px; flex-wrap: wrap; }}
  table {{ border-collapse: collapse; width: 100%; font-size: 13px; }}
  th    {{ background: #f4f4f4; border-bottom: 2px solid #ddd; padding: 8px 10px; text-align: left; white-space: nowrap; }}
  td    {{ border-bottom: 1px solid #eee; padding: 7px 10px; vertical-align: top; }}
  tr:hover td {{ background: #fafafa; }}
</style>
</head>
<body>
<h1>SonarQube — advertisement</h1>
<div class="meta">Generated: {now} &nbsp;|&nbsp; Total issues: {total}</div>
<div class="summary">{summary_cells}</div>
<table>
  <thead><tr><th>Severity</th><th>Type</th><th>File</th><th>Line</th><th>Message</th><th>Rule</th></tr></thead>
  <tbody>{rows}</tbody>
</table>
</body>
</html>"""

with open("/tmp/sonar-report.html", "w") as f:
    f.write(html)
print(f"  {len(issues)} issues shown, {total} total")
PYEOF

docker cp /tmp/sonar-gen-report.py "$SCANNER_CONTAINER":/tmp/sonar-gen-report.py
docker exec -e SONAR_TOKEN="$SONAR_TOKEN" "$SCANNER_CONTAINER" python3 /tmp/sonar-gen-report.py
docker cp "$SCANNER_CONTAINER":/tmp/sonar-report.html "$REPORT_FILE"

echo ""
echo "Analysis complete: $SONAR_URL/dashboard?id=advertisement"
echo "Local report:      $REPORT_FILE"
echo "Local log:         $ROOT/scripts/logs/sonar/run.log"

if [ -n "$GATE_FAILED" ] && [ -z "$NO_GATE" ]; then
  echo ""
  echo "=== QUALITY GATE FAILED (exit $EXIT_CODE) === (--no-gate to make this informational only)"
  emit_agentic_error_block "business" "false" "quality-gate" "SonarQube quality gate failed (scanner exit code $EXIT_CODE) -- a policy/quality-rule violation, not retryable as-is."
  exit "$EXIT_CODE"
fi
emit_agentic_success_block "sonar-analysis"
