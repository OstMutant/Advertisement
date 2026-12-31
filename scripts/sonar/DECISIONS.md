# Architecture & Technical Decisions — scripts/sonar

---

## ADR-011: The SonarQube server and the project `advertisement` are shared between the CI and manual runs by decision
**Status:** Accepted
**Applied:** 1

**Context:** Everything else in the local CI has its own volumes, container names and ports, so a CI run and a manual run can go in parallel. The SonarQube server (`localhost:9099`) and its one project `advertisement` stayed shared.

**Decision:** A CI Sonar stage and a manual `sonar.sh` upload their analysis into the same project, so the later one overwrites the result of the earlier one, and two Sonar runs at the same time are not supported. Separating them is left for later as an idea.

**Rejected alternatives:** a separate project key for the CI (a second project and a second quality gate to keep equal); a second SonarQube server (the same resources again).

---

## ADR-010: JaCoCo coverage wired reactor-wide; Sonar takes coverage only from real test runs
**Status:** Accepted

**Changed:** 2026-12-30

**Verified:** 2026-12-27

**Context:** `new_coverage` always read `0.0%` on every quality-gate run regardless of real test
quality — no JaCoCo agent was ever attached to any test JVM, so Sonar never received coverage data
for any module. Two compounding causes: (1) no `jacoco-maven-plugin` anywhere in the reactor, and
(2) `scripts/sonar/run.sh` built the reactor via `build-and-test.sh --no-unit --no-integration`
(deliberately skipping tests for scan speed), so even a JaCoCo agent would have had nothing to
record. This project's own test-placement convention (see `.claude/rules/integration-tests.md`)
adds a real wrinkle: the domain starters carry no repository tests of their own — their repository
coverage only exists via `integration-tests`' Testcontainers-based tests — so a naive per-module
`jacoco:report` would report `0%` for every starter regardless of real coverage, since `report`
only attributes exec hits to classes present in the *same* module's own `target/classes`.

**Decision:** `jacoco-maven-plugin` (0.8.16; 0.8.14 was the first version with official Java 25
support) added to root `pom.xml`'s `<build><plugins>` (inherited reactor-wide, not
`pluginManagement` — every module needs it applied, none opts in individually), `prepare-agent` (at
its default phase) and `report` (bound to `test`). The coverage of the `integration-tests` run is
attributed to the starters it exercises by the standalone JaCoCo CLI, which the scripts give the
exec data and each module's classes and sources. `integration-tests/pom.xml` still binds
`report-aggregate`, but in a scoped `-pl` run that goal sees no dependency modules and produces an
empty report. `build-and-test.sh` copies both report shapes (per-module reports and the aggregate)
into `$REPORTS_DIR/jacoco/`. `scripts/sonar/run.sh` takes coverage only from real test runs, the
first that applies: the finished runs `SONAR_JACOCO_FROM` names (see ADR-016 in `scripts/ci`); the
last unfiltered unit and integration run that passed and installed its own jars (not
`--no-install`), which `build.sh` keeps on the reports volume with its compiled classes and the hash
of the sources it was built from, when that hash equals the current one (`SONAR_REUSE_TESTS=false`
switches this off, as the CI does); otherwise `build-and-test.sh --unit --integration`, run by the
scan itself (not `--no-unit --no-integration`). Coverage data does not exist until tests run, so a
scan that skipped them for speed could never carry real numbers; a scan that has to run them is
noticeably slower, an accepted trade-off. `sonar.coverage.jacoco.xmlReportPaths` in
`sonar-project.properties` takes every report of that folder by one pattern (Sonar's XML importer safely merges
overlapping coverage per file+line when a class appears in more than one report).
`sonar.coverage.exclusions` widened from the narrow `ui/query/elements/**` carve-out to the whole
`marketplace-app/.../ui/**` tree — the Vaadin UI layer is deliberately verified via Playwright, so
it should never count against the coverage threshold in the first place.

**This revises ADR-001's "no pom.xml changes" constraint, narrowly.** `jacoco-maven-plugin` is a
general-purpose Java coverage tool, not Sonar-specific config — Sonar is one consumer of its
output, not the reason it exists. ADR-001's actual concern (keeping *Sonar-specific* plugins/
properties out of the shared `pom.xml`) still holds: no Sonar plugin or Sonar property was added to
`pom.xml`, only a standard coverage instrumentation plugin every module now carries regardless of
whether Sonar ever runs.

**History:**
- 2026-12-27: was every scan without `SONAR_JACOCO_FROM` building the reactor and running the tests itself,
  with the starters' coverage attributed by `report-aggregate`; now the last passed run of the same sources is reused
  and the JaCoCo CLI attributes the coverage; reason: the scan repeated a test run that had just passed (146 s with
  reuse, 565 s without), and `report-aggregate` produced an empty report in a scoped `-pl` run.
- 2026-12-30: was six reports named one by one; now one pattern over the report folder; reason: three modules'
  own test reports were not imported.

---

## ADR-001: SonarQube setup via Docker, no pom.xml changes

**Status:** Accepted — the "no pom.xml changes" constraint is partially revised by ADR-010
(`jacoco-maven-plugin` added to root `pom.xml`); every other decision in this entry (Docker-based
scanner, no Sonar-specific plugin/properties in `pom.xml`) still holds.

**Changed:** 2026-12-27

**Context:** Decided 2026-05-15. Needed a way to run SonarQube analysis against the project without
adding dev-only infrastructure (plugins, properties) to the shared `pom.xml`.

**Decision:** SonarQube analysis is configured entirely in `scripts/sonar/` — no plugin or
properties added to `pom.xml`. The scanner runs in a `sonarsource/sonar-scanner-cli` container via
`docker cp` (same pattern as Playwright). The SonarQube server runs separately in Docker
(`scripts/sonar/docker-compose.sonar.yml`, port 9099). The scanner takes compiled classes inside its
own container: from the shared `maven-cache` volume it mounts (`-v maven-cache:/root/.m2`), or from
the reused full run on the reports volume (where classes and coverage come from: ADR-010).
`scripts/sonar/run.sh` copies them into `/tmp/sonar-src/<module>/target/classes`, referenced via
`sonar.java.binaries` — SonarQube's Java sensor requires compiled bytecode (`AnalysisException:
please provide compiled classes` otherwise; source-only analysis is not supported for Java
projects), and this way no local compile is ever required. `run.sh` starts the server automatically
if not running, copies source files, runs analysis, and prints the dashboard URL. ```bash bash
scripts/sonar.sh # Linux / WSL scripts\sonar.bat # Windows ```

**Token:** kept in the git-ignored `scripts/sonar/.sonar-token`, created by `ensure_sonar_token` when the file is missing or
its token no longer authenticates (local dev instance, admin:admin); `sonar-project.properties` carries no token.

**History:**
- 2026-12-05: was the token stored in the tracked `scripts/sonar/sonar-project.properties`; now the git-ignored `scripts/sonar/.sonar-token`; reason: every regeneration changed a tracked file and was committed.
- 2026-12-27: was `run.sh`, without `SONAR_JACOCO_FROM`, running `build-and-test.sh` first and taking the classes
  from the `maven-cache` volume; now the classes come from that volume or from the reused full run; reason: the scan
  repeated a test run that had just passed.

---

## ADR-003: `sonar.java.libraries` intentionally left empty

**Status:** Accepted

**Context:** Decided 2026-05-15. Copying the full Maven local repository (~hundreds of MB) into the
scanner container via `docker cp` is impractical.

**Decision:** `sonar.java.libraries` is not set (third-party jars not copied to the scanner
container). Accepted consequence: unresolved imports during analysis and slightly less precise
results for rules that require type resolution across library boundaries — acceptable for local
code quality checks.

---

## ADR-004: Quality gate blocking by default, opt-out via `--no-gate`

**Status:** Accepted

**Changed:** 2026-12-26

**Verified:** 2026-12-26

**Context:** Decided 2026-07-16. The scanner invocation was piped through `tee "$LOG"` for live +
saved output, and the script's own `EXIT_CODE=$?` was reading `tee`'s exit status (always 0), never
the scanner's — so manually adding `-Dsonar.qualitygate.wait=true` alone would not have blocked
anything.

**Decision:** `run.sh` always passes `-Dsonar.qualitygate.wait=true` to `sonar-scanner` (the HTML report
needs the server's results) and exits non-zero when the gate result is `ERROR`. `run.sh --no-gate`
(forwarded through `scripts/sonar.sh`) makes only the gate result informational. `scripts/ci/dagu/ci.yaml`'s
`sonar` step takes the default (blocking): the gate is there to fail a CI run, not to produce a report
nobody has to look at. The script runs with `set -euo pipefail` and an `ERR` trap, so the scanner's status
is read on the failing line itself (`| tee "$LOG" || EXIT_CODE=${PIPESTATUS[0]}`, never `$?`). A non-zero
scanner counts as a gate result only when its log holds `QUALITY GATE STATUS: FAILED`, and the HTML report
is still generated. Any other scanner failure, or issues that could not be fetched, exits non-zero also with
`--no-gate` and leaves no report; the report of an earlier run is removed at the start.

**Rejected alternatives:**
- A `set +e` / `set -e` bracket around the scanner pipe: the `ERR` trap still fires.
- A trailing `|| true` on the pipe: it overwrites `PIPESTATUS` before it is read.

**History:**
- 2026-12-26: was a `set +e` bracket around the scanner pipe, documented as letting `--no-gate` always exit
  0, with `pipefail` described as not on; now the status is read with `||` and only a logged gate failure
  counts as a gate result, which is all `--no-gate` ignores; reason: the `ERR` trap fired despite the
  bracket, so a failed gate made no new report and left the old one.

---

## ADR-006: SonarQube server and scanner containers get a pull-then-up freshness check, not just an API health check

**Status:** Accepted

**Applied:** 1

**Context:** `run.sh`'s server-container logic only acted when the API health check
(`curl .../api/system/status`) failed — if the container was already running, `run.sh` never
checked whether its image was current, and never explicitly handled "container doesn't exist" as
its own case. The scanner container (`sonarsource/sonar-scanner-cli`, a second Docker-pulled image this same
script manages) had the same gap: it only got recreated on "missing or not running," never checked
whether its image differed from the one the container was created from, so a version change could
go unnoticed indefinitely.

**Decision:**
- Server container: `docker compose pull -q` (only when the image is absent locally or
  `--pull-latest` is passed) followed by an unconditional `docker compose up -d` on every
  invocation. `pull` only downloads when the registry image digest differs from
  what's cached locally — a near-instant no-op on every run where nothing changed upstream. `up -d`
  then covers all three real container states in one call: creates the container from scratch if
  it doesn't exist yet, recreates it in place if `pull` just fetched a newer image, or leaves an
  already-current, already-running container untouched — no hand-rolled `docker inspect` branching
  needed, Compose's own reconciliation already does this correctly. The existing
  `until curl ... "status":"UP"` wait loop runs unconditionally afterward too. If the server lands
  in `DB_MIGRATION_NEEDED` after an image upgrade, the wait loop calls `POST
  /api/system/migrate_db` once; SonarQube Community Edition runs on its bundled H2 database, which
  cannot be schema-migrated across versions via the API (`"state":"NOT_SUPPORTED"`) — on that
  response the loop runs `docker compose down -v` (wipes this container's own three named volumes)
  followed by `up -d` to start fresh on the new image, then keeps polling. Accepted data loss:
  local scan history/dashboards only — a fresh baseline analysis re-establishes them within the
  same `run.sh` invocation.
- Scanner container: the image is pinned to an explicit version tag (`SCANNER_IMAGE` in `run.sh`),
  bumped on purpose. It isn't Compose-managed, so there's no `up -d` reconciliation to lean on —
  `docker pull -q` (only when the image is absent locally or `--pull-latest` is passed) followed by
  comparing `docker image inspect -f '{{.Id}}'` (the local image) against `docker inspect -f '{{.Image}}'`
  (the running container's actual image id) decides by hand whether a recreate is needed, recreating
  only on an actual mismatch (or a missing/non-running container), so a version bump replaces the container. Both pulls retry up to three times (`scripts/utils/docker-pull-retry.sh`), so one transient Docker layer-extraction failure does not abort the run.
- Both freshness checks can leave a now-untagged image behind (the replaced server or scanner image) — `docker image prune -f` runs once after both checks, same
  reasoning `deploy.sh` documents for its own post-build prune: only dangling (untagged) images are
  removed, by definition unreferenced by any tag/container, so this can never touch another
  stack's active image.

`docker-compose.sonar.yml` carries a header comment stating this container's lifecycle is fully
owned by `run.sh` — starting/stopping it by hand bypasses the freshness check the next `run.sh`
invocation expects to have already happened.

**Consequences:** Verified end to end against a real stale local container: the `DB_MIGRATION_NEEDED`
wipe-and-restart path recovered cleanly (`STARTING` → `UP`), followed by a full `sonar-scanner` run
reaching `ANALYSIS SUCCESSFUL`. The dangling-image prune was confirmed against a real stray 2.52GB
leftover `sonarqube:community` image, cleaned up after a full end-to-end `run.sh` run
(`docker images -f dangling=true` empty afterward, exactly 2 named `sonar*` containers, both on
current images).

---

## ADR-008: `sonar.sources`/`sonar.java.binaries` module list auto-validated against `pom.xml` before every run, not hand-maintained

**Status:** Accepted

**Verified:** 2026-12-05

**Context:** `sonar-project.properties`'s `sonar.sources`/`sonar.java.binaries` lists every module's
`src/main/java`/`target/classes` path by hand, one line per module. A module added to (or removed
from) `pom.xml`'s `<modules>` has no mechanism forcing a matching edit here — the list can silently
drift stale, meaning Sonar quietly stops scanning a real module (or scans a path that no longer
exists) with no error, since a missing/extra source directory isn't itself invalid config.

**Decision:** `run.sh` validates this list against `pom.xml` on every invocation, before touching
Docker — parses `pom.xml`'s real `<modules>` (excluding `integration-tests`, which is deliberately
never scanned — test-only tooling, never shipped, same exclusion the module already had), compares
against the module names currently listed in `sonar.sources`, and rewrites both the `sonar.sources`
and `sonar.java.binaries` blocks in place if they don't match — adding missing modules, dropping
stale ones. A no-op (no file write, single log line) when already in sync, which is the common
case. Implemented as a small inline Python step (block-boundary detection via the trailing `\`
continuation character, same shape the file already uses) rather than `sed`, since correctly
rewriting a multi-line backslash-continued block is not realistically expressible as a `sed`
one-liner without real risk of corrupting the file.

**CRLF bug found and fixed while verifying.** This repo's working tree is CRLF (`core.autocrlf`) —
the same root cause `read_sonar_token` already strips from the stored token before Basic Auth (`tr -d '\r'`
on every read). Python's default text-mode `open()`
does universal-newline translation on read but writes plain `\n` on write unless told otherwise —
an initial version of this script silently rewrote the *entire* file from CRLF to LF on its very
first run, which would have produced a spurious full-file diff (every line touched) on the next
`git diff`, even though the module list itself was already correct and unchanged. Fixed by opening
both the read and the write with `newline=''` (disables the translation, `\r\n` round-trips
byte-for-byte) and detecting each block's real line ending from its own first line rather than
assuming `\n`. Verified directly: ran the validation against the real file with `newline=''` and
confirmed `git diff` shows no changes when the module list already matches (only the two
independent, real header-text edits made this same session show up), then against a deliberately
corrupted copy (one module's lines removed) and confirmed it restores byte-for-byte identical
output to the real file. Also ran a full end-to-end `bash scripts/sonar/run.sh --no-gate` afterward
— validation logs "already matches pom.xml," analysis reaches `ANALYSIS SUCCESSFUL`.

---

## ADR-009: dashboard browsable anonymously — `sonar.forceAuthentication` set to `false` every run, not once by hand

**Status:** Accepted

**Verified:** 2026-11-15

**Context:** SonarQube requires logging in (default `admin`/`admin`, which itself forces a
password-change prompt on first UI login) before the dashboard is viewable at all, out of the box.
For a purely local, single-user dev instance this is friction with no real security benefit.
`sonar.forceAuthentication=false` is the setting that allows anonymous browsing — but it stopped
being settable via `sonar.properties`/environment variable as of SonarQube 9.0 (confirmed via web
search); on a current version (this instance runs 26.11.0) it's a database-persisted setting,
changeable only through the web UI or the REST API (`POST /api/settings/set`).

**Decision:** `run.sh` calls `ensure_sonar_token` (`scripts/utils/ensure-sonar-token.sh`), which calls `POST /api/settings/set -d "key=sonar.forceAuthentication&value=false"`
(via `admin:admin` Basic Auth, same credentials the token-generation step already uses) once per
run, right after the server is confirmed `UP`. Deliberately every run, not a one-time manual API
call: this setting lives in the server's own database, which `docker-compose.sonar.yml down -v`
(the DB-migration-failure recovery path, ADR-006) wipes along with everything else — a one-time
fix would silently revert to requiring authentication again after the next such wipe. Verified
directly: reset the setting via `POST /api/settings/reset`, confirmed anonymous access then returns
`401`, ran `run.sh`, confirmed it returns `200` again afterward — then loaded the real dashboard in
a headless browser (via `host.docker.internal`, reusing the existing screenshot-container tooling)
and confirmed the Overview page renders directly, no login redirect, only a non-blocking "Log in"
button in the corner. The separate "change the default admin password" prompt SonarQube shows on
an actual interactive login with `admin`/`admin` is a different mechanism (tied to using the
factory-default admin credentials for a real authenticated session) — unaffected by this setting
and not something this change addresses; it only matters if someone deliberately logs in as admin,
which normal anonymous dashboard viewing never needs to do.
