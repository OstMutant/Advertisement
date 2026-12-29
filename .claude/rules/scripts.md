---
paths: ["scripts/**"]
---

# Project scripts: how to run, deploy, test, analyse and run the local CI

## Scripts
Always use project scripts — never raw docker/mvn commands:
- `bash scripts/build-and-test.sh` — build the reactor (+ optional unit/integration tests), no local Java needed
- `bash scripts/deploy-and-run.sh` — build the jar and restart the application (a Docker image only with `--from-scratch`)
- `bash scripts/playwright.sh [scenario ...]` — Playwright tests
- `bash scripts/k8s.sh` — build and deploy the application with PostgreSQL, SeaweedFS and an HTTPS ingress into the local `kind` cluster (optional layer)

**Script-group directory structure:** when a script's own logic needs supporting files (a
Dockerfile, `.properties`, fixtures, multiple scenarios) and gets its own subdirectory under
`scripts/`, that subdirectory owns all of the logic — the corresponding top-level
`scripts/<name>.sh` is a thin entry point only, forwarding arguments to `scripts/<name>/run.sh`
with no logic of its own. A script that stays self-contained, with no subdirectory of its own,
carries its full logic directly in the top-level `scripts/<name>.sh` file — no artificial
subdirectory split for something that doesn't need one.

A script-group's own subdirectory may itself contain further nested subdirectories that group
related supporting/config/library content logically — not a new entry point, e.g. `scripts/ci/dagu/`'s
own workflow-definition folder, or `playwright/e2e/_flows/`'s shared helper files reused by
multiple spec files. Nested content like this stays purely organizational: only the script-group's
own top-level entry point (`scripts/<name>.sh`/`run.sh`, or `playwright/run.sh` for `playwright/`)
is a real entry point — a nested subfolder never gets its own root-level thin delegator.

A shared library sourced by multiple different script-groups, owned by none of them individually,
gets its own dedicated folder (e.g. `scripts/utils/`) — distinct from a script-group's own
subdirectory, which belongs to that one group alone.

**Run all scripts backgrounded, watched by Monitor — never a bare `tail -f`:**
0. For any of the top-level scripts `scripts/activity-monitor/README.md` covers
   (`build-and-test.sh`, `ci.sh`, `deploy-and-run.sh`, `playwright.sh`, `reset.sh`,
   `run-all-tests.sh`, `sonar.sh`, `k8s.sh`), background `bash scripts/activity-monitor.sh -- <script>
   [args...]` instead of tee-ing the script's own raw output directly, and point `Monitor` at
   `/tmp/activity-monitor/<script-basename>/tree.txt` instead of a raw log — that file only
   changes on a real step transition (mechanically recognized `agentic-output.sh` markers), not
   per raw line, so token cost scales with real signal instead of log volume. Steps 1-5 below still
   apply, just against that compact tree file; when asked for status, print the tree directly
   rather than paraphrasing it, and on a real error read the pointer it names (`docker logs
   <container>` or the wrapped script's own raw log) for the actual diagnosis before answering. A
   standalone run triggered from a shell whose own filesystem state isn't reliably visible from
   here (see `scripts/activity-monitor/README.md`'s "Running in a container" section) can add
   `--in-container` right after `scripts/activity-monitor.sh` so its live state lives in
   Docker-daemon state instead. For
   anything not covered by an activity-monitor profile (a script outside that list, or a bare
   command like the dev-infra `docker-compose` invocation), steps 1-5 below apply directly, without
   this wrapper.
1. Start the target command with `run_in_background: true`, output redirected to a real log file,
   as one Bash call — never nest a second `&` inside that same call to background it a second way;
   that loses reliable track of which process is actually the live one.
2. Immediately attach `Monitor` with a command that waits for the log to exist/have content before
   tailing it: `until [ -s <log> ]; do sleep 0.5; done; tail -f <log>`. A bare `tail -f` on a file
   that doesn't exist yet fails immediately and stops watching — the underlying process is
   unaffected, but the live view is lost. The same wait-then-tail wrapper applies when the output
   lives inside a Docker container (`docker exec <container> sh -c 'until [ -s <path> ]; do sleep
   0.5; done; tail -f <path>'`) or via `docker logs -f <container>` — same mechanism regardless of
   where the stream originates.
3. Stay silent on routine per-event progress (a passing test, a completed build step) — don't add
   chat commentary to every one; the streamed event itself is the update. Speak up only for a real
   signal: an error, a stall (no new output far longer than that step normally takes), the final
   result, or when explicitly asked for the current status — answer with the real current state
   then, never with continued silence. "Stay silent" means exactly that — no reply at all to a
   routine notification, not a placeholder acknowledgment ("...", "still running", "no change")
   either; a placeholder is still unwanted chat noise on every tick. Do not stop/restart the Monitor task to chase a quieter
   filter when it's firing on routine ticks — the Monitor keeps running regardless of whether a
   given notification gets a reply; responding to a routine tick with nothing is a valid, complete
   turn, not a gap that needs filling.
4. Always pass `--ux` when running Playwright — never run a scenario without it.
5. Once the Monitor's target process reaches its final result (pass/fail line, completion
   marker) — or once its notification has already delivered the answer being waited for, even
   before that marker — call `TaskStop` on that Monitor task immediately. A `tail -f`-based
   Monitor never exits on its own; left running, it keeps emitting notifications until it hits its
   own `timeout_ms`, creating stale-looking events for a result already reported. Do this for
   every Monitor call site, not just the one whose result happened to matter most.

## Deployment

### Prod deploy (local dev-loop, no image build by default)
```bash
bash scripts/deploy-and-run.sh        # Linux / WSL
scripts\deploy-and-run.bat            # Windows
```
By default, no Docker image is built at all — the jar is copied out of the shared `maven-cache`
volume (already refreshed by an internal `scripts/build-and-test.sh` call) into a volume of the app
container's own, `<container>-jar`, and the container runs `java -jar` from there, so a later build
on the host cannot replace the jar of the running application (Vaadin's production bundle included; `SPRING_PROFILES_ACTIVE=prod` at runtime sets
`vaadin.productionMode=true`), starts all infra + app on **port 8081** (8080 reserved for local
IntelliJ dev server). `--from-scratch` builds a real, separately tagged image instead, from the
full multi-stage root `Dockerfile` — needed when an actual portable/deployable image is genuinely
required, not just a running local container. With `--from-scratch`, dangling (untagged) Docker
images are pruned automatically after the build (`docker image prune -f` only — scoped by
definition to unreferenced images, so it can never touch another stack's resources).
`docker container prune -f`/`docker volume prune -f` are opt-in only, via `--prune-all` — both act
host-wide, not scoped to this app's own containers/volumes, so they will remove any other stopped
container / unused volume on the machine too (see `.claude/nav/adr-index.md` for the incident that
made this explicit instead of automatic).

Use `--reset` to wipe DB/SeaweedFS volumes. Use `--restart-infra` to restart containers only. Use `--reset-only-db` to recreate the empty `public` schema (`reset-clean.sql`) before starting the app, without touching volumes; the app then applies every Liquibase changelog again, the configured administrator included. Use `--no-cache` to force a rebuild ignoring the Docker layer cache (only meaningful with `--from-scratch`). Use `--prune-all` for a deliberate, whole-machine deep clean (see warning above).

**Streaming output requirement — BuildKit + buildx:**
Docker Engine must have BuildKit enabled AND the `buildx` CLI plugin must be installed at
`~/.docker/cli-plugins/docker-buildx` — without it, plain `docker build` fails outright on this
sandbox's Docker version whenever the Dockerfile uses `--mount=type=cache` (confirmed directly:
`ERROR: BuildKit is enabled but the buildx component is missing`, not just a silent legacy-builder
fallback). The `--progress=plain` flag in `deploy-and-run.sh` then enables line-by-line streaming once
BuildKit is active.

**`docker compose` CLI plugin** — needed by `scripts/deploy-and-run/reset.sh` (starting dev DB when no
container exists yet) and `scripts/sonar/run.sh` (starting the SonarQube stack). The sandbox image
built from `Dockerfile.claude` installs both through the script below; an older image lacks them.

**Both plugins are installed automatically, not manually — `scripts/utils/ensure-docker-plugins.sh`.**
`deploy-and-run.sh` (`ensure_buildx`, before its build step), `scripts/deploy-and-run/reset.sh` and
`scripts/sonar/run.sh` (`ensure_docker_compose`, before their respective `docker compose` calls)
all source this shared script and call the relevant function; each function checks `docker buildx
version` / `docker compose version` first and only downloads+installs if missing, so it's a no-op
on a normal developer machine where these already ship with Docker Desktop. Manual install (e.g.
to pre-warm a fresh sandbox, or troubleshoot outside any script) is still possible by running the
file directly — it installs both when not sourced:
```bash
bash scripts/utils/ensure-docker-plugins.sh
```
Verify: `docker buildx version` / `docker compose version`.

**`--project-directory` is required whenever `-f` points outside the repo root.**
`scripts/deploy-and-run/docker-compose.db.yml`/`docker-compose.app.yml`/`docker-compose.seaweedfs.yml` live in
`scripts/deploy-and-run/`, not the repo root, but read `${POSTGRES_IMAGE}`/`${DB_NAME}`/`${DB_USER}`/
`${DB_PASSWORD}`/`${DB_PORT}`/`${S3_ACCESS_KEY}`/`${S3_SECRET_KEY}`/`${S3_BUCKET}`/`${S3_REGION}`/
`${S3_PORT}` from the repo-root `.env` — the single source of truth for these values, also read as
fallback defaults by `deploy-and-run.sh`/`scripts/deploy-and-run/reset.sh` and as `${VAR:default}` Spring
placeholders by `application-dev.yml` (see `.claude/nav/adr-index.md`). Compose's default project
directory — where it looks for `.env` — is the directory containing the first `-f` file, **not**
the invoking shell's working directory. Always pass `--project-directory .` (run from the repo
root) or `--project-directory "$ROOT"` (absolute path), e.g.:
```bash
docker compose --project-directory . -f scripts/deploy-and-run/docker-compose.db.yml up -d
```
Omitting it silently resolves `${POSTGRES_IMAGE}` to an empty string and fails with "service db
has neither an image nor a build context specified" — confirmed by direct testing, not assumption.
This is documented, version-independent Compose behavior — the same fix applies on any machine,
not just this sandbox.

**How to run deploy-and-run.sh:** per the "Scripts" section of this file, step 0 — background
`bash scripts/activity-monitor.sh -- scripts/deploy-and-run.sh [args]`, then attach `Monitor`
against `/tmp/activity-monitor/deploy-and-run.sh/tree.txt`; stay quiet on routine step transitions,
surface a real error (with its named pointer's detail) or a stall well past normal build time.

### Local run (Maven, no Docker image rebuild)
```bat
scripts\run-local.bat           REM dev profile — Vaadin dev mode, port 8080
scripts\run-local.bat --prod    REM production Vaadin build, prod profile, port 8080
```
Windows-only (native Maven + Java — no WSL). Requires DB and SeaweedFS already running. Use when you need to compare local vs Docker behaviour.

---

## SonarQube Analysis

All config lives in `/app/scripts/sonar/`. SonarQube server runs in Docker on `localhost:9099`.

### Start server manually (if needed)
```bash
docker compose -f scripts/sonar/docker-compose.sonar.yml up -d
```

### Run analysis
```bash
bash scripts/sonar.sh              # Linux / WSL -- blocking: exits non-zero if the quality gate fails
scripts\sonar.bat                  # Windows -- same
bash scripts/sonar.sh --no-gate    # the gate result is informational; any other failure still exits non-zero
```

The script starts SonarQube automatically if not running, builds all modules and runs the unit and integration tests via `scripts/build-and-test.sh` (no local Java needed). It runs no tests in two cases: `SONAR_JACOCO_FROM` names finished test runs whose JaCoCo reports it imports (a report folder without XML, or without the `tests.passed` marker a fully passed test run writes, stops it with an error); or the last fully passed unit and integration run (unfiltered, without `--no-install`) was built from the current sources, and it takes that run's coverage and classes (`SONAR_REUSE_TESTS=false` switches this off). Its output says which way it went. It copies source files into the scanner container via `docker cp`, takes compiled classes from the Maven cache volume (`maven-cache`, or the one `MAVEN_CACHE_VOLUME` names), mounted into the scanner container, or from the reused run, and runs `sonar-scanner-cli`. Results: `http://localhost:9099/dashboard?id=advertisement`. The scanner always waits for server-side report processing (`-Dsonar.qualitygate.wait=true`, unconditional — needed so the HTML-report step below doesn't query the issues API before the server finishes indexing); `--no-gate` only changes whether a failed gate makes the script itself exit non-zero, not whether it waits. See `scripts/sonar/DECISIONS.md` for the quality-gate-blocking history.

**IMPORTANT:** Same Docker socket constraint as Playwright for host-path bind mounts (`-v /host/path:/container/path`) — never use those, the script uses `docker cp` for host-to-container file transfer instead. This does NOT apply to named-volume mounts (`-v maven-cache:/root/.m2`), which the scanner container itself now uses directly — those aren't host paths and don't hit the same bug.

**A confirmed SonarQube false positive gets marked in both places, never just one.** Before
treating any SonarQube finding as a false positive, verify it directly against the actual flagged
line and the rule's own real definition (pulled from the server, not assumed) — never take the
rule's name at face value. Once genuinely confirmed:
1. Mark the issue false positive in SonarQube itself, so it stops failing the quality gate.
2. Add `@SuppressWarnings("<rule-key>")` at the flagged code, so the suppression survives even if
   the local SonarQube instance's own data is ever wiped (its embedded DB is already known to
   reset on certain image upgrades — an issue marked false-positive only in SonarQube's own state
   resurfaces as new on the next scan once that state is gone). No inline comment alongside it —
   the rule key in the annotation is already self-documenting and searchable on its own.
Never suppress a finding in code without also confirming it's genuinely false first — a suppression
is only legitimate when the finding truly doesn't apply, never a shortcut to silence a real one.

**Never mutate SonarQube's own server-side state without a separate, explicit approval for that
specific call.** This includes `do_transition` (false-positive/won't-fix/reopen) and any other
write call against the SonarQube API — approval to add a code-side `@SuppressWarnings` annotation
is not itself approval for the matching server-side transition, and general approval to "fix
Sonar findings" is not approval for a server-side write either. Ask for that one action by name
before making it, every time — a shared analysis server's own state is not local, reversible
project state the standing code-edit approval flow already covers.

---

## Unit / Integration Tests

Two ways to run these, covering the same tests either way:

### Via `build-and-test.sh` (preferred — no local Java needed, unit + integration in parallel)

```bash
bash scripts/build-and-test.sh --unit --integration      # both, in parallel
bash scripts/build-and-test.sh --unit --no-integration              # unit only
bash scripts/build-and-test.sh --no-unit --integration    # integration only
bash scripts/build-and-test.sh --unit-test AccessEvaluatorTest --no-integration  # one class
bash scripts/build-and-test.sh --no-unit --integration-test AdvertisementRepositoryTest
```

Builds the whole reactor into a container-isolated `~/.m2` first, then runs unit
(`query-lib`/`marketplace-app`/`marketplace-orchestrator`/`marketplace-rest-api`) and integration (`integration-tests`
module — Testcontainers-based repository tests, real Postgres) as parallel jobs inside that same
container. See `scripts/build-and-test/README.md` for the full flow and
`scripts/build-and-test/build.sh`'s own header for every flag. `TESTCONTAINERS_RYUK_DISABLED=true
INTEGRATION_TESTS_POSTGRES_FIXED_PORT=25432` is applied **by default** everywhere except
`GITHUB_ACTIONS` — confirmed needed on a real Docker Desktop/WSL2 developer machine too, not just
an AI sandbox, whenever `--integration` is used: this script's own build container mounts the
host's `docker.sock` so Testcontainers can run nested inside it, and that nesting is what triggers
the port-reachability/Ryuk-connectivity issue, independent of which machine hosts it. Pass
`--no-sandbox` to disable the workaround if your own setup doesn't need it. A port already set in the caller's environment wins over the 25432 default; the local CI runner's `integration` stage sets 25433 so it does not share a database with the integration run inside the Sonar stage.

Reports: `scripts/build-and-test/reports/surefire/<module>/` (Surefire pass/fail per test class)
and `scripts/logs/build-and-test/` (the full raw console log for whichever phase ran —
`unit-tests.log`/`integration-tests.log`/`archunit-metrics.log` — persists the real failure detail
past this run's own terminal output/scrollback).

**How to run it:** per the "Scripts" section of this file, step 0 — background
`bash scripts/activity-monitor.sh -- scripts/build-and-test.sh --unit --integration`, then attach
`Monitor` against `/tmp/activity-monitor/build-and-test.sh/tree.txt`; stay quiet on routine step
transitions, surface a real error (with its named pointer's detail) or a stall.

### Via `integration-tests/run.sh` (needs a local Java install)

Integration tests (Testcontainers, real Postgres) — `integration-tests/run.sh` still exists as its
own standalone entry point, with capabilities `build-and-test.sh` deliberately doesn't replicate
(a targeted per-starter staleness check instead of always installing the whole reactor,
`--no-check` to bypass it entirely):

```bash
bash integration-tests/run.sh                          # every test
bash integration-tests/run.sh smoke                     # just PostgresContainerSmokeTest
bash integration-tests/run.sh AdvertisementRepositoryTest  # one class by name
bash integration-tests/run.sh --sandbox smoke            # + this sandbox's Docker workarounds
bash integration-tests/run.sh --no-check TaxonRepositoryTest  # skip the staleness check
```

Streams full Maven/Testcontainers output live via `tee`. After the run:
- `scripts/logs/integration-tests/run.log` — full streamed output
- `integration-tests/reports/surefire/` — one `.txt`/`.xml` pass/fail report per test class
  (copied from Maven's own `target/surefire-reports/`)

`run.sh` reinstalls the modules the tests compile against only when something they are built from changed since the
last install, so no manual flag is needed; `--no-check` skips that check and tests against whatever is in `~/.m2`,
only to reproduce the behavior of an older build. The rule is in `.claude/rules/integration-tests.md`.

A test named to `build-and-test.sh` or `integration-tests/run.sh` that ran no test fails the run.

### Tests and `deploy-and-run.sh`

`deploy-and-run.sh` runs no tests by default; `--with-tests` runs them through `build-and-test.sh`.
The image build of `--from-scratch` skips tests and has no Docker socket.

### Why `INTEGRATION_TESTS_POSTGRES_FIXED_PORT` / `TESTCONTAINERS_RYUK_DISABLED` are needed

Confirmed: Testcontainers can create a container, but the test JVM cannot always reach a
dynamically-assigned published port (only statically-published ones, e.g. `advertisement-db`'s
`5432`, are reliably reachable) — a Docker Desktop/WSL2 nested-container networking quirk, not a
code bug (same class of issue as the volume-mount limitation noted under Playwright below). Ryuk
(the container reaper) can likewise fail to connect back to the test JVM. Confirmed present both in
this AI sandbox and on a real Docker Desktop/WSL2 developer machine when `build-and-test.sh`'s own
build container mounts the host's `docker.sock` to run Testcontainers nested inside itself — the
nesting itself is what triggers it, not which machine hosts the container. `build-and-test.sh`
applies both variables by default for this reason (see above); pass `--no-sandbox` if a given
setup doesn't hit this. `integration-tests/run.sh`'s own direct (non-nested) invocation stays
opt-in via its own `--sandbox` flag — not yet confirmed needed outside this AI sandbox for that
simpler, single-level case.

---

## Running Playwright Tests

**How to run playwright.sh:** per the "Scripts" section of this file, step 0. `playwright/run.sh`
already kills any stale Playwright process left inside `pw-runner` itself, so no manual step is
needed here.
1. Background `bash scripts/activity-monitor.sh -- scripts/playwright.sh [scenario ...]`, then attach
   `Monitor` against `/tmp/activity-monitor/playwright.sh/tree.txt`.
2. Stay quiet on routine step transitions; surface a real error (with its named pointer's detail)
   or a stall.

---

## Cleaning the Docker host

```bash
bash scripts/docker-clean.sh --dry-run --all     # plan only, nothing removed
bash scripts/docker-clean.sh --caches            # containers + rebuildable caches
```
Containers only by default; every volume or cache scope is a flag named by what it loses, and a scope that is not a pure cache asks for the typed word `DELETE` (or `--yes`). The working session's container is recognised by a host-bound `/app` together with the host-bound Docker socket and is never removed, nor is a volume a surviving container still mounts. Nothing calls it automatically; `/docker-clean` wraps it with a plan and a question. The flags and the exact lists are in the script's own header.

---

## Local CI Runner (isolated, parameterized, Dagu-backed)

What it is, how a run flows, what it isolates and how to watch it: `scripts/ci/README.md`. Every flag: the header of
`scripts/ci/run.sh`. Stage order and the volumes of each stage: `scripts/ci/dagu/ci.yaml`.

- `bash scripts/ci.sh` starts a run and returns once Dagu has registered it; follow it in Dagu's UI
  (`http://localhost:8082`) or with `python3 -u scripts/ci/dagu-rest-run-monitor.py`.
- To block on a run with a live step list: `bash scripts/activity-monitor.sh -- bash scripts/ci.sh --foreground`. Use
  `--foreground` with Monitor and `tee` only when one blocking call with a definite end is needed; `--no-docs` keeps it
  short when the result of one stage is what matters.
- A run started from the Dagu UI does not copy the working tree into the CI container; it runs what `bash scripts/ci.sh`
  last copied.
- One `ci.sh` call runs at a time: a second is refused while the first is preparing and while a DAG run is active.
