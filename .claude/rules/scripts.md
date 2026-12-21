---
paths: ["scripts/**"]
---

# Project scripts: how to run, deploy, test, analyse and run the local CI

## Scripts
Always use project scripts — never raw docker/mvn commands:
- `bash scripts/build-and-test.sh` — build the reactor (+ optional unit/integration tests), no local Java needed
- `bash scripts/deploy-and-run.sh` — full rebuild (~7-10 min)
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
bash scripts/sonar.sh --no-gate    # informational only, always exits 0
```

The script starts SonarQube automatically if not running, builds all modules and runs the unit and integration tests via `scripts/build-and-test.sh` (no local Java needed) unless `SONAR_JACOCO_FROM` names finished test runs whose JaCoCo reports it imports instead (a report folder without XML, or without the `tests.passed` marker a fully passed test run writes, stops it with an error), copies source files into the scanner container via `docker cp`, mounts the Maven cache volume (`maven-cache`, or the one `MAVEN_CACHE_VOLUME` names) directly into the scanner container for compiled classes, and runs `sonar-scanner-cli`. Results: `http://localhost:9099/dashboard?id=advertisement`. The scanner always waits for server-side report processing (`-Dsonar.qualitygate.wait=true`, unconditional — needed so the HTML-report step below doesn't query the issues API before the server finishes indexing); `--no-gate` only changes whether a failed gate makes the script itself exit non-zero, not whether it waits. See `scripts/sonar/DECISIONS.md` for the quality-gate-blocking history.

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

### Via direct Maven/module scripts (need a local Java install)

Plain unit tests, no Docker: `mvn -pl query-lib,marketplace-app,marketplace-orchestrator test`.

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

`run.sh` auto-detects which modules `integration-tests` depends on changed since their last `~/.m2`
install (comparing each module's newest `.java` file's mtime against its installed JAR; the module
list and detection rule are in `.claude/rules/integration-tests.md`) and only reinstalls those before
testing, instead of rebuilding every reactor module every run (measured
~1:47-3:35 total when nothing needed
reinstalling vs. 3-7 min walking the full reactor, dominated by ~100s of "nothing to compile"
Maven overhead across those modules in this sandbox). No manual flag needed — confirmed the
detection correctly triggers a reinstall when a starter file actually changes, not just when
nothing changed. `--no-check` bypasses the detection entirely (test against whatever's in `~/.m2`
right now) — only for deliberately reproducing behavior against an older build. See
`.claude/rules/integration-tests.md` and `.claude/nav/adr-index.md` for the full rule.

Raw `mvn`, no reports folder: `mvn -pl integration-tests -am test` (or, in this sandbox only,
prefixed with `TESTCONTAINERS_RYUK_DISABLED=true INTEGRATION_TESTS_POSTGRES_FIXED_PORT=25432`).
`-am` also builds whichever starters `integration-tests` currently depends on (required — they
are not otherwise built by a scoped `-pl integration-tests` alone).

### Never run integration tests via `deploy-and-run.sh`

`deploy-and-run.sh` runs Maven with `-DskipTests` inside a `docker build` stage with no access to the
outer Docker socket — standard Docker-in-Docker isolation, no socket mount configured for the
`builder` stage. Testcontainers-based tests need a real reachable Docker daemon, which only exists
when `mvn test` is run directly, never inside this build path.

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

Lives in `scripts/ci/` (own `DECISIONS.md`/`README.md`, matching `scripts/sonar/`'s nested-module
shape, not `playwright/`'s root-level one — this is a tool wrapping other scripts, not a separate
test-authoring ecosystem). One persistent `ci-runner` container (`scripts/ci/Dockerfile`), built
from the current source tree and run with the host's `/var/run/docker.sock` mounted
(Docker-outside-of-Docker) — it creates and tears down its own isolated `ci-*`-named sibling
containers, never touching the persistent dev stack. `ci-runner` runs Dagu
(https://github.com/dagucloud/dagu), a single-binary DAG engine with a built-in web UI, orchestrating
the stage sequence defined in `scripts/ci/dagu/ci.yaml` (`build` once, then `unit`/`integration` in parallel with `e2e`/`api_flows`/`archunit_metrics`/`lint`/`shellcheck`/`manifests`, `sonar` after `unit`+`integration` → `pipeline_metrics` → `docs`; a failed `build` stops the run) — each
step calls the same existing scripts (`build-and-test.sh`/`deploy-and-run.sh`+`playwright/run.sh`/
`sonar.sh`) directly, no stage logic reimplemented (`lint` calls `playwright/run.sh --lint`, which
manages its own `pw-runner`/Node.js environment — `ci-runner` itself never installs Node;
`shellcheck` runs directly inside `ci-runner`, since the binary is baked into that image's own
Dockerfile, `--severity=error` only — a warning/info/style finding never fails this gate; `manifests` runs `scripts/k8s/check-manifests.sh`, which installs `kubectl` and `kubeconform` on first use and needs no cluster). `unit`/
`integration`/`archunit_metrics` pass `--skip-vaadin` and `--no-install` to
`build-and-test.sh` (skip the Vaadin frontend bundle none of them need and the reactor install, testing against the jars `build` left in the CI's own Maven volume `ci-maven-cache`; `e2e` starts from that jar via `deploy-and-run.sh --reuse-jar` — see
`.claude/nav/adr-index.md`). See `.claude/nav/adr-index.md` for the DooD (Docker-outside-of-Docker)
design, the Dagu migration, and the pipeline-metrics/ArchUnit-export follow-up.

```bash
bash scripts/ci.sh                                        # build the image, start the persistent
                                                            # container, trigger the most extensive
                                                            # run (unit+integration+e2e+sonar+
                                                            # archunit_metrics+lint+shellcheck+manifests+docs)
bash scripts/ci.sh --unit --integration --e2e              # chosen stages only
bash scripts/ci.sh --all --sonar                            # everything, explicit
bash scripts/ci.sh --no-docs                                 # skip the doc-freshness stage
bash scripts/ci.sh --playwright-args "e2e --ux"                # override the e2e stage's
                                                                 # Playwright args
bash scripts/ci.sh --keep-e2e-stack                               # leave the isolated e2e stack
                                                                   # up after the run, for
                                                                   # debugging (torn down by
                                                                   # default)
bash scripts/ci.sh --reset-e2e-stack                                # full --reset (volume wipe)
                                                                    # before e2e's deploy instead
                                                                    # of the default --reset-only-db
                                                                    # -- only needed when the DB
                                                                    # schema itself changed
bash scripts/ci.sh --reset-ci-cache                                    # wipe the CI's own build caches
                                                                        # (ci-maven-cache, ci-vaadin-cache)
                                                                        # before the build -- off by default;
                                                                        # the next run downloads them again
bash scripts/ci.sh --foreground                                     # block and stream this run's
                                                                      # output instead of firing it
                                                                      # and returning immediately
bash scripts/ci.sh --rebuild                                         # force an image rebuild +
                                                                       # container recreation even
                                                                       # when the Dockerfile is
                                                                       # unchanged
bash scripts/ci.sh --no-archunit-metrics                                # skip ArchUnit's
                                                                          # module-coupling export
                                                                          # (on by default)
bash scripts/ci.sh --no-lint                                              # skip the ESLint stage
                                                                            # (on by default)
bash scripts/ci.sh --no-shellcheck                                          # skip the ShellCheck
                                                                              # stage (on by default)
bash scripts/ci.sh --no-manifests                                             # skip the manifest check
                                                                                # (on by default)
bash scripts/ci.sh --sync-artifacts                                      # pull architecture-metrics.json/
                                                                           # pipeline-metrics.json onto
                                                                           # the host without
                                                                           # triggering a new run
                                                                           # (automatic after
                                                                           # --foreground; manual
                                                                           # after a backgrounded run)
```

**Live status, logs, and run history: `http://localhost:8082`** — Dagu's own web UI, reached
through a small `alpine/socat` proxy sidecar (`ci-runner-dagu-proxy`) rather than directly, since a
`--network host` container's bound ports (needed so `ci-runner`'s own DAG steps reach sibling
`ci-*` containers at plain `localhost:PORT`) aren't reachable from a real browser in this sandbox —
see `.claude/nav/adr-index.md`. Run status and history live in Dagu's UI (backed by the
`ci-dagu-home` named volume). `scripts/ci/reports/` holds only
`pipeline-metrics.json` (synced after a run) and, after `/ci --metrics`, `dagu-metrics.md`. Once the container is running, a DAG run can also
be triggered directly from that UI ("Start" on the `ci` DAG opens a dialog with a field per
`scripts/ci/dagu/ci.yaml` param). `bash scripts/ci.sh` replaces `/app` in the
running container with the current working tree before every run — it wipes `/app` and re-extracts
the `git ls-files` set (tracked + untracked-not-`.gitignored`), piped through `tar` (wiping first,
so a file deleted from the working tree doesn't linger and break the compile) — and rebuilds the
image only when `scripts/ci/Dockerfile` or `scripts/ci/docker-entrypoint.sh`
changed since the image was built (`--rebuild` forces a rebuild + container recreation anyway) —
the image's own baked-in `COPY . .` is never trusted as the source of truth, since Docker's layer
cache can silently serve a stale copy of it. **Triggering a run from the Dagu web UI directly does NOT sync the working
tree** — it runs against whatever source `bash scripts/ci.sh` last streamed in; a bind mount
isn't used instead (see `.claude/nav/adr-index.md`). Every CI step gets its own volumes (`ci-maven-cache`, `ci-vaadin-cache`, `ci-test-reports`), build and scanner container names and Postgres port from the top-level `env:` and steps of `scripts/ci/dagu/ci.yaml`, so Maven dependencies, built jars, Node.js and test reports are cached across runs in volumes that manual runs never write to (the volumes start empty, so the first run downloads every dependency) and a manual run can go beside a CI run; buildx/compose/Dagu's own binaries are
cached via `ci-tools-cache` (downloaded once, reused across image rebuilds — see
`scripts/ci/docker-entrypoint.sh`). `deploy-and-run.sh` and `playwright/run.sh` accept env-var
overrides (container/network names, ports, volume names — default to the exact values already in
use, so normal dev usage is unaffected) for the isolated e2e stack.

**How to run it — `ci.sh` is wrapped by `activity-monitor.sh` like the other covered
scripts:**

```bash
bash scripts/activity-monitor.sh -- bash scripts/ci.sh --foreground
```

One command, one terminal, real per-step `tree.txt` — identical UX to
`bash scripts/activity-monitor.sh -- bash scripts/deploy-and-run.sh`. Mechanically:
`--foreground` triggers the Dagu run in the background, then runs
`scripts/ci/dagu-rest-run-monitor.py` (the one thing in this repo that knows how to poll Dagu's own
REST API — JSON-over-HTTP is a Python job, not a bash one) and blocks on it; every time a Dagu step
reaches `succeeded`/a failure-shaped terminal status, that script prints a real
`AGENTIC_SUCCESS_BLOCK`/`AGENTIC_ERROR_BLOCK` marker to `run.sh`'s own stdout — the exact contract
`scripts/activity-monitor.sh`'s existing marker parser already reads for every other wrapped script,
so it renders the checklist itself, no separate tree-drawing code of its own for `ci.sh`.
`unit`/`integration`/`e2e`/`api_flows`/`archunit_metrics` genuinely run in parallel in Dagu (all depend
only on `build`; `sonar` follows `unit`+`integration`) — `scripts/activity-monitor/run.sh`'s `SCRIPT_STEP_PARALLEL_GROUPS` renders the parallel ones and `sonar` as `⏳ running` simultaneously while any is still in flight, instead of the normal
one-step-at-a-time sequence view. Steps backed by one well-known container
(`unit`/`integration`/`e2e`/`api_flows`/`archunit_metrics`) get the same live `docker inspect`-based
container-state warning `deploy-and-run.sh`/`playwright.sh` already have.

`bash scripts/ci.sh` (default, no `--foreground`) triggers in the background
and returns immediately; check on it later via Dagu's own web UI
(`http://localhost:8082`) or by running `python3 -u scripts/ci/dagu-rest-run-monitor.py` directly
(prints the same real per-step transitions, as raw `AGENTIC_*_BLOCK` marker lines rather than a
rendered tree, when nothing is wrapping it).

Use `--foreground` + Monitor+`tee` on `ci.sh` itself only when a single blocking call with a
definite end is actually needed (e.g. scripted verification inside a larger multi-step check) —
`--no-docs` keeps that call short when only a specific stage's pass/fail matters.
