# Architecture & Technical Decisions — scripts/ci

---

## ADR-019: The e2e browser runs in a network namespace of its own, with the application and storage addresses forwarded to it

**Status:** Accepted

**Applied:** 2

**Context:** In the CI run the Playwright container shared the host network, so Chromium took the creation and the removal of Docker containers and networks by the other stages as a change of the network and aborted loads with `net::ERR_NETWORK_CHANGED`; one e2e test lost its stylesheet and failed on its click (the trace shows three aborted loads, the retry passed). Chromium has no switch for this: its network change watcher is built with an empty ignore list.

**Decision:** The `e2e` step uses a runner container of its own, `ci-e2e-pw-runner`, created in the default network with IPv6 switched off, which joins the network of the e2e stack before the run and leaves it at the end of the step; `playwright/tcp-forward.js` forwards `localhost:18081` to the application and `localhost:19000` to the storage, so every address the application hands out and every test stay as they were. `ci-pw-runner` stays on the host network for the lint stage and a local run keeps the host network. The runner is created with IPv6 switched off, so that joining the network raises no address event in its own namespace.

**Rejected alternatives:** Running `e2e` after the other stages (deterministic, about 12 minutes longer, rejected in ADR-017); reloading the page when a load fails (hides the cause); a Chromium launch option (none exists); an `LD_PRELOAD` shim that refuses netlink sockets (needs a compiler and a binary in the repository); a sysctl on the Docker host (outside the repository).

---

## ADR-018: The CI run is sized to fit the Docker machine beside the other local stacks

**Status:** Accepted

**Applied:** 1

**Context:** With every heavy stage at once and the local cluster running, the Docker machine (about 10 GiB) ran out of memory and the unit and integration stages ended without a test result.

**Decision:** The DAG runs at most two steps at once; the e2e stack is removed after the run unless `--keep-e2e-stack` asks to keep it; the SonarQube server does not start with Docker, and a run that found it stopped stops it at its end.

**Rejected alternatives:** lower memory limits per container (the processes would fail instead of fitting); stopping the local cluster for the time of a run (both are wanted side by side).

---

## ADR-017: The build, test and Sonar stages run at a low CPU weight so the e2e and api_flows stacks are served first

**Status:** Accepted

**Applied:** 2

**Context:** The DAG starts `unit`, `integration`, `archunit_metrics`, `api_flows` and `e2e` together on one 4-core host. The application started in 21 s alone, 71 s beside one other stage and 128 to 143 s beside the whole set, and the first page loads of `e2e` (8 s and 10 s expectations) failed in three full runs. A warm-up in the setup test did not remove it: the setup test passed and the next tests still failed.

**Decision:** `scripts/ci/dagu/ci.yaml` sets `CI_LOW_PRIORITY_CPU_SHARES=128` and passes it as `BUILD_CPU_SHARES` to the `build`, `unit`, `integration` and `archunit_metrics` steps and as `BUILD_CPU_SHARES` and `SONAR_CPU_SHARES` to `sonar`; `scripts/build-and-test/run.sh` adds `--cpu-shares` to its build container and `scripts/sonar/run.sh` runs `docker update --cpu-shares` on the scanner container. The e2e and api_flows stacks keep Docker's default of 1024 (on cgroup v2 the weights become `cpu.weight` 21 against 100). A weight acts only while the CPU is busy, so a stage that runs alone is not capped.

**Consequences:** The application start in the e2e stage fell to 57 s and two full runs were green on every stage (the first took 1453 s against 1490 to 1744 s before); `unit` and `integration` take about a third longer while `e2e` runs. Two runs are a small sample. A new CPU-heavy stage that runs beside `e2e` takes the same weight.

**Rejected alternatives:** Ordering `e2e` after `unit`, `integration` and `sonar` (deterministic, about 12 minutes longer); `--cpuset-cpus` (exclusive cores cannot be given to every stage on 4 cores, and it was not measured); a cheaper application start through class data sharing (not measured here); raising the test timeouts (hides the cause).

---

## ADR-016: The DAG builds the reactor once; Sonar runs after unit and integration and imports their JaCoCo reports

**Status:** Accepted
**Applied:** 1

**Context:** Every stage installed the whole reactor again, and the Sonar stage ran the unit and integration tests a second time to get coverage (about 19 minutes of CPU on 4 cores), so a full run took about 66 minutes.

**Decision:** The `build` step compiles and installs the reactor once. `unit`, `integration` and `archunit_metrics` run with `--no-install`. `sonar` depends on `unit` and `integration`: when both are selected it imports their JaCoCo reports (`SONAR_JACOCO_FROM`) and runs no tests; otherwise it runs its own unit and integration tests first. A listed stage without any JaCoCo XML stops the Sonar stage with an error instead of showing lower coverage. The `docs` step skips the Sonar rescan only when this run's Sonar stage passed.

**Measured:** a full default run took 23 min 4 s, against about 66 min before.

**Rejected alternatives:** leaving the Sonar stage with its own tests (the duplicated work stays); running the integration and Sonar stages one after the other without importing reports (the tests still run twice).

---

## ADR-015: The CI uses only its own volumes, container names and ports; one `reset_ci_cache` parameter wipes its build cache

**Status:** Accepted
**Applied:** 1

**Context:** The CI and manual runs shared the volumes `maven-cache`, `vaadin-cache` and `test-reports`, the build container name `advertisement-build-only` and the Postgres port 25432, so a manual build could replace jars a CI run reuses or remove its container. The wish was to run both at the same time and to wipe the whole CI cache with one switch.

**Decision:** `scripts/ci/dagu/ci.yaml` sets for every step `MAVEN_CACHE_VOLUME=ci-maven-cache`, `VAADIN_CACHE_VOLUME=ci-vaadin-cache`, `TEST_REPORTS_VOLUME=ci-test-reports`, `SONAR_SCANNER_CONTAINER=sonar-scanner-ci` and `SONAR_BUILD_CONTAINER_NAME=advertisement-build-only-ci-sonar`; the `build` step runs as `advertisement-build-only-ci-build`. The Postgres fixed ports are 25433 for the `integration` stage and 25434 for the Sonar stage's own tests; 25432 stays for manual runs. The `api_flows` stage runs the REST and MCP collection flows once per role on a second isolated stack of its own (`ci-api-advertisement` network, `ci-api-*` containers and volumes, ports 25435, 29001, 29334 and 28081), in parallel with the `e2e` stage, because both need an empty database; it removes that stack when it ends, and its failure fails the run. One boolean parameter `reset_ci_cache` (`ci.sh --reset-ci-cache`, a checkbox in the Dagu "Start" dialog, off by default) calls `build-and-test.sh --reset-cache`, which removes the Sonar scanner container, wipes the two cache volumes named by the variables and stops with an error when another container still mounts one. It does not wipe `ci-test-reports` (results) or `ci-dagu-home` (run history). The SonarQube server and the project `advertisement` stay shared with manual runs by decision.

**Consequences:** the first run after a wipe downloads every dependency (about 46 s more on the build). Two limits remain: CPU and RAM contention when a full dev stack, SonarQube and the e2e stage run together, and two CI runs at once, which `ci.sh` refuses.

**Rejected alternatives:** a Maven-only wipe flag (the person wanted one switch for the whole CI cache); wiping the manual volumes from the CI; a second SonarQube server (the resources twice, see the decision in `scripts/sonar`).

---

## ADR-014: `ci.sh` refuses concurrent runs and assigns its own Dagu run id, so `--foreground` always watches the run it started

**Status:** Accepted

**Changed:** 2027-01-01

**Verified:** 2027-01-01

**Context:** Investigating (2026-09-10) odd behavior while running `ci.sh --foreground` a second
time during a verification run, with an earlier `ci` DAG run still in its e2e stage, surfaced
three separate defects. First, `dagu-rest-run-monitor.py`'s `await_fresh_run_id()` starts polling
only after `run.sh`'s detached `dagu start`, then picks "the newest run that isn't terminal"; a
several-second registration lag meant a still-in-flight earlier run was the newest non-terminal
one, so the monitor watched the wrong run — its already-succeeded early stages all reported done
in one poll, and `scripts/activity-monitor/run.sh`'s `mark_step` timestamps a step's completion
with `date +%s` when it sees the marker rather than Dagu's real finish time, so several stages
showed `(0s)` each, a display artifact on top of the real wrong-run bug. Second, the e2e stage's
`ci-advertisement-db`/`ci-marketplace-app`/... containers have fixed, non-per-run names, and
Dagu's own `maxActiveRuns` does not gate a manually triggered `dagu start`, so a second run's e2e
stage redeployed/reset the shared stack out from under the first run's still-executing Playwright
tests, cascading unrelated spec failures. Third, when every DAG stage passed but `run.sh`'s
post-run `sync_artifacts()` (host-side `docker cp` of the regenerated docs/adr-index) failed, the
tree still reported "CI DAG run failed — one or more stages did not pass," the opposite of what
happened.

**Decision:** `run.sh` now owns run identity and concurrency instead of leaving both to guesswork:
- Only one call prepares at a time: after the image build and before anything destructive, `run.sh` takes
  a lock, a container `ci-runner-lock` whose input the script holds, so it disappears when the script ends or
  is killed. Under that lock the active-run check runs before the container removal and the source sync, and
  again before `dagu start`. `--sync-artifacts` takes the same lock and the same active-run check, and never
  builds the image.
- Refuses to start while a run is genuinely alive, checked via `docker exec "$CONTAINER" dagu ps
  -d ci` (the live process store) rather than the REST `statusLabel` — a run killed together with
  its container is left showing `running` in persisted history until Dagu reconciles it, and
  `dagu ps` never shows that zombie.
- Assigns the run's id itself before triggering: `DAGU_RUN_ID="ci-$(date -u
  +%Y%m%dT%H%M%SZ)-$$-${RANDOM}${RANDOM}"`, passed both to `dagu start -r "$DAGU_RUN_ID"` and as
  an env var to `dagu-rest-run-monitor.py`. The monitor's `wait_for_run(run_id)` waits for that
  exact id to register, then watches only it — no more "newest non-terminal" guessing;
  `await_fresh_run_id()` stays as the fallback for a monitor run by hand against a UI-triggered
  run, where no id is passed.
- `--foreground` distinguishes a real DAG-stage failure ("A ci DAG stage failed") from an
  artifact-sync-only failure ("Every ci DAG stage passed, but ... sync ... failed — re-run ...
  --sync-artifacts") as two different outcomes, never conflated. The run id is surfaced on every
  outcome via a generic `AGENTIC_CONTEXT:` marker the monitor emits, prepended by `render_tree()`
  as `tree.txt`'s first line, and echoed again in the PASSED/FAILED line.

**Rejected alternatives:**
- Retrying/polling harder on `await_fresh_run_id()` until the guess matches — still a guess under
  registration lag; a self-assigned, passed-through id removes the guess entirely.
- Letting Dagu's `maxActiveRuns` gate concurrency — confirmed it does not apply to a manually
  triggered `dagu start`; the gate has to live in `run.sh` itself.
- A file lock: the repository is a Windows drive, and `ci.bat` runs from WSL while other callers run in
  a container.
- Per-run container names for the e2e stack (would remove the collision without a concurrency
  guard) — larger change, rejected in favor of the simpler "don't allow a second run" gate, since
  two CI runs racing was never an intended use case.

Incidental to this fix: `scripts/ci/Dockerfile`'s `DAGU_VERSION` bumped 2.16.2 → 2.16.3.

**History:**
- 2026-12-26: was the active-run check alone; now also a lock around the preparation, with that check before
  anything destructive; reason: a second call wiped and re-copied the sources, and could remove the
  container, before refusing.
- 2027-01-01: `--sync-artifacts` took no lock; now it takes the lock and the active-run check; reason: it copied
  reports while a run was still writing them.

---

## ADR-013: The `docs` stage regenerates the ADR index and hands it back, rather than gating the run on drift
**Status:** Accepted

**Verified:** 2026-09-10

**Context:** The `docs` DAG step ran `check-adr-index-freshness.sh` — regenerate `.claude/nav/adr-index.md`
into a temp, `diff` against the committed copy, `exit 1` on any difference — added by a later
navigation-layer follow-up, not by the ADR (`docs/architecture/scripts` ADR-001) that established
the index itself, which explicitly preferred `/decision`/`/sync-docs` regeneration "rather than
inventing a separate drift-detection mechanism". Three consecutive CI runs then failed this check
with `adr-index.md is stale` while the committed file was byte-identical to a fresh regeneration
on the host. Root cause: `generate-adr-index.sh` builds via `mktemp` + `mv` and never `chmod`s, so
every local run left the committed file mode `0600` (owner-only); when `run.sh`'s `sync-source`
`tar` ran as a different uid it could not read it, `--ignore-failed-read` silently dropped it, and
the container's `/app` had no `adr-index.md` at all — the check then diffed a fresh regeneration
against a missing file.

**Decision:** Stop gating on drift; regenerate and return the file.
- `check-adr-index-freshness.sh` is removed from the `docs` stage and deleted.
- `docs/architecture/scripts/generate-architecture-model.sh` regenerates `.claude/nav/adr-index.md`
  in place as its first step (it then reads the index to fold ADRs into each module's intent
  list), so the one "regenerate the architecture docs" run the `docs` stage already makes now
  refreshes the index too.
- `run.sh`'s `sync_artifacts()` copies `ci-runner:/app/.claude/nav/adr-index.md` back to the host
  alongside `architecture-model.json`/`architecture-map.html` -- `docker cp`'s own exit code is
  the check (a failed copy fails the sync); no extra size/content comparison, which only added a
  flaky `docker exec` round-trip for no coverage `docker cp` doesn't already give.
- `generate-adr-index.sh` `chmod 644`s its output after the atomic `mv`, so the committed file is
  always world-readable regardless of who ran it; `run.sh`'s `sync-source` drops
  `--ignore-failed-read` so a future unreadable file fails loudly instead (see ADR-012).
- The standing `.claude/rules.md` rule — regenerate and commit the index in the same operation as
  any `DECISIONS.md` edit — is unchanged and remains the primary defense; realigns with
  `docs/architecture/scripts` ADR-001's stated preference.

**Rejected alternative — keep the check, just fix the `0600` permission:** the permission fix is
kept regardless, but a purely mechanical generated file is more usefully *rebuilt and handed back*
by the run than used to fail it — "here is the fresh file, commit it" beats "stale, go run the
generator yourself" when the run already had everything it needed to produce it.

---

## ADR-012: ci-runner source is streamed into the running container each run; the image is rebuilt only on a real Dockerfile change
**Status:** Accepted

**Verified:** 2026-12-02

**Context:** `run.sh` rebuilt the ci-runner image on every invocation and baked the repo in via
`COPY . .` (ADR-001); `--no-rebuild` (ADR-009) let a run reuse the previous image/container as-is.
Both paths trust the image as the source of truth for the working tree. Docker's layer cache broke
that trust: across three consecutive CI runs the `docs` stage failed on
`.claude/nav/adr-index.md is stale`, and the file pulled straight from the ci-runner image was
0 bytes while the host working-tree copy was correct and git-clean. A `COPY . .` layer had been
cached at a moment when that generated file was briefly 0 bytes on disk (an unrelated
interrupted-script bug, fixed separately), and the cache key never reflected the file's later
return to full content, so `ci.sh` kept snapshotting the empty file into the image. A fresh
`--no-cache` build always produced the correct image; the staleness was purely Docker's build
cache.

**Decision:** The ci-runner image is no longer trusted as the working-tree source.
`scripts/ci/run.sh` now:
- Builds the image only when `scripts/ci/Dockerfile` or `scripts/ci/docker-entrypoint.sh` is
  newer than the image's own creation timestamp, when the image is missing, or when `--rebuild`
  is passed (a new flag). buildx/compose/dagu live in the `ci-tools-cache` volume, so a skipped
  build costs nothing there.
- (Re)creates the `ci-runner` + `ci-runner-dagu-proxy` containers only when a build just happened
  or when either is not running; otherwise the running container is kept across runs.
- Before every DAG trigger, replaces `/app` inside the running container with the current working
  tree: `git -C "$ROOT" ls-files -z --cached --others --exclude-standard | tar -C "$ROOT" --null
  --no-recursion -T - -cf - | docker exec -i ci-runner sh -c 'find /app -mindepth 1 -delete; exec
  tar -C /app -xf -'`. The file set is `git ls-files` (tracked + untracked-not-`.gitignored`),
  **not** a tar tree-walk: git already excludes `.git`, every `*/target`, `node_modules`, the
  report/log dirs, and sockets/FIFOs. `/app` is wiped first, not just overlaid -- a plain `tar -x`
  leaves behind a file that was *deleted* from the working tree since the last sync, and a stale
  copy of a since-removed `.java` then breaks the compile. `tar` runs **without**
  `--ignore-failed-read` on purpose: an unreadable listed file (a generator that left the
  committed file mode `0600`, say) must fail the whole sync loudly, not be silently dropped and
  surface later as a confusing downstream failure -- any non-zero tar exit is fatal. Everything
  under `/app` is regenerated by the build; the durable caches are in separate volumes
  (`/root/.m2`, `/root/.ci-tools`, `/root/.dagu`), untouched.
  `*.md` is kept (the sync is not filtered by an ignore file) — the `docs` stage needs `DECISIONS.md` / `flows.md` /
  `adr-index.md`. `tar -x` overlays files in place (unlike `docker cp -`, fussier about the target
  directory's ownership/perms). Same host↔container transfer pattern `sync_artifacts()` already
  uses in the reverse direction. A new `sync-source` step marker is emitted so
  `scripts/activity-monitor.sh` renders it in the `ci.sh` step tree.

Dagu run history is unaffected: it lives in the `ci-dagu-home` named volume, independent of the
image and the container filesystem.

**Rejected alternatives:**
- **Host bind mount `-v "$ROOT:/app"`** — does not work when the process invoking `docker run` is
  itself inside a container (this sandbox), the same constraint that already forces `docker cp`
  everywhere else in this repo (ADR-001 notes it for the e2e stack).
- **`--no-cache` on the ci-runner build, or a `CACHEBUST` build-arg** — would rebuild the
  `apt-get` layer (or everything after `CACHEBUST`) on every run for no benefit once the image is
  only rebuilt on a real Dockerfile change and the source is streamed in separately.
- **Always rebuild + recreate the container each run** — wasteful (image export/unpack, container
  restart, Dagu server re-warm) for what a few-second `tar` stream achieves.
- **Keeping both `--rebuild` and `--no-rebuild`** — the pair reads as contradictory and invites
  the "which one do I want?" confusion the smart default removes. `--no-rebuild` (ADR-009) is
  dropped; `--rebuild` stays as the single manual override.

---

## ADR-011: `run.sh`'s ci-runner startup wait checks the container's own ID, not its mutable name
**Status:** Accepted

**Context:** `run.sh`'s post-start wait loop (waiting for Dagu's web UI to come up) checked
liveness and CPU activity via `docker inspect -f '{{.State.Running}}' "$CONTAINER"` / `docker stats
... "$CONTAINER"`, where `$CONTAINER` is the fixed name `"ci-runner"`, not the specific container
instance this invocation just started. A container name is a mutable pointer, not an identity: if
that specific container is killed by anything external (confirmed directly — `docker events` showed
`ci-runner` receiving `docker kill` with `signal=9`/`exitCode=137` and being replaced by a
freshly-created container reusing the same name, with no `ci.sh`/`run.sh` process running at the
time, so the trigger was outside this script entirely and remains unidentified) and something else
creates a new container under that same name before the next poll, the name-based checks
immediately start reporting on the *new* container — "Running: true", real CPU activity from its
own fresh startup — with no way to tell that the original instance this loop was actually waiting
on had died. The loop never detects the death; it just keeps printing "Still working" indefinitely
against whatever currently holds the name.

An earlier version of this entry attributed a specific failed DAG run's cause to `run.sh`'s own
`docker rm -f` (a concurrent invocation) and added a guard against that one scenario. That guard
was removed: it assumed the *mechanism* it could reproduce was the *confirmed cause* of the
specific incident investigated, without ruling out this same unidentified external kill source —
which was later observed producing the identical kill signature with no `ci.sh`/`run.sh` process
active at all. The guard didn't address (and couldn't have addressed) the live "stuck on Start
ci-runner: running Nm" symptom this ADR actually fixes, since that symptom is caused by the
name-vs-ID gap below, not by a concurrent script invocation.

**Decision:** `docker run -d ...` output (the real container ID, printed to stdout) is captured
into `CONTAINER_ID` instead of being discarded. Every liveness/CPU/logs check in the wait loop
queries `$CONTAINER_ID`, not `$CONTAINER`. If that specific ID is no longer running — regardless of
whether a same-named replacement already exists — the loop now reports a real failure immediately
instead of continuing to poll a container it never actually started.

**Second gap found in the same wait loop, same session — network-namespace mismatch mistaken for
"still starting up":** even with the ID-based checks above, a live case showed `ci-runner`
genuinely healthy (`docker logs` showed Dagu's scheduler fully initialized, DAGs loaded, locks
acquired) and its HTTP port answering `200` when queried directly against the Docker host — yet the
wait loop kept reporting "Still working" for 4+ minutes past that point, and `docker top ci-runner`
confirmed the actual DAG-triggering `docker exec ... dagu start ci.yaml` had never been issued. The
outer `curl localhost:$DAGU_PORT` this loop polls only succeeds when the process running `run.sh`
shares `ci-runner`'s network namespace (`ci-runner` runs `--network host`; this script is meant to
run directly on the host for exactly that reason). When the caller itself lacks host networking
(e.g. running inside another, non-host-networked container), that curl fails forever even after
Dagu is fully healthy — and the CPU-activity fallback below it (added to distinguish "still
downloading tools" from "genuinely dead") kept mistaking Dagu's own idle background housekeeping
(zombie detector every 45s, retry scanner every 30s) for real startup progress, looping all the way
to the 600s deadline instead of ever reporting the actual cause.

**Decision (continued), first pass:** an initial fix added a *diagnostic* `docker exec
"$CONTAINER_ID" curl -sf http://localhost:$DAGU_PORT/` check inside the extended-wait loop, run
before the CPU-activity fallback — if that inside curl succeeded while the outer, direct curl kept
failing, the script would fail immediately with an explicit "network-namespace mismatch" diagnosis
instead of waiting out the rest of the deadline. Confirmed working exactly as designed on a live
run: the script now failed fast with that precise message instead of hanging silently.

**Decision (final):** rather than leaving two different readiness-check mechanisms in place (a
direct outer curl that only works on a bare host, plus an inner exec-based curl used only for
diagnosis after the outer one had already failed for the whole typical-wait window), both the
typical-wait and extended-wait loops now call a single `dagu_ready()` helper —
`docker exec "$CONTAINER_ID" curl -sf http://localhost:$DAGU_PORT/` — as their *only* readiness
check. `docker exec` goes through the docker socket, not the caller's own network stack, so it
works identically whether this script runs directly on the host or inside another,
non-host-networked container. This removes the network-namespace mismatch as a failure mode
entirely, rather than merely diagnosing it faster.

**Still open:** what actually kills `ci-runner` periodically (observed independent of any
`ci.sh`/`run.sh` invocation) remains unidentified — this ADR fixes the wait loop's blindness to
container replacement and to network-namespace mismatches, not the kill itself.

---

## ADR-001: ci-runner container via Docker-outside-of-Docker, not Docker-in-Docker
**Status:** Accepted

**Changed:** 2026-11-15

**Verified:** 2026-11-15

**Context:** This project needed a single, isolated, parameterized way to run
unit/integration/e2e/sonar stages without colliding with the persistent dev stack
(`marketplace-app`/`advertisement-db`/`advertisement-seaweedfs`/`pw-runner`), while staying migratable
to GitHub Actions later. Two mechanisms were considered for "one container, nothing leaks out":
- **DinD** (nested `dockerd` inside the CI-runner container, `--privileged`): rejected. GitHub
  Actions itself does not run jobs this way — its `services:` mechanism spins up *sibling*
  containers on the runner VM's own daemon, not a nested one — so building on DinD now would be
  throwaway work at GitHub-migration time. It also adds a second layer of network indirection on
  top of an already-fragile one: this sandbox's Testcontainers/Ryuk already need
  `TESTCONTAINERS_RYUK_DISABLED`/a fixed port to reach dynamically-published ports at all, and nesting another daemon inside that was assessed as more
  likely to make this worse, not better.
- **DooD** (host's `/var/run/docker.sock` mounted into the one CI-runner container): accepted.
  Matches how GitHub Actions' own `services:` model actually works, so the migration path stays
  straightforward (local `ci-*` env-var overrides → GitHub `services:`, named volume →
  `actions/cache`, no rewrite of stage logic). "Nothing leaks out" is
  satisfied in the sense that matters: sibling containers created during a run are named uniquely
  (`ci-*`) so they never collide with the dev stack, and are torn down via a `trap ... EXIT` in
  the e2e step of `scripts/ci/dagu/ci.yaml` regardless of success/failure — not that zero sibling containers ever
  transiently exist.

**Decision:** `scripts/ci.sh` (thin wrapper) → `scripts/ci/run.sh` (host-side entry point) builds
`scripts/ci/Dockerfile` (only when the Dockerfile or its entrypoint changed) and runs it with `/var/run/docker.sock`
mounted, `--network host` (so ports its own sibling containers publish are reachable at
`localhost:PORT` exactly like a non-containerized run — no bridge-network DNS indirection to design
around), and a `ci-m2-cache` named volume at `/root/.m2`. Before every run it replaces `/app` inside
the running container with the current working tree. Dagu's DAG (`scripts/ci/dagu/ci.yaml`) runs inside
that container and, per requested stage, calls the **existing** `scripts/build-and-test.sh` /
(`scripts/deploy-and-run.sh` + `playwright/run.sh`, both env-overridable — see below) /
`scripts/sonar.sh` — no stage logic is reimplemented, only wrapped.

**e2e isolation reuses `deploy-and-run.sh`'s own env-var overrides, not a new compose file.** An earlier
draft of this design planned a dedicated `scripts/infra/docker-compose.ci.yml` for isolated
Postgres/SeaweedFS. Rejected once it became clear `deploy-and-run.sh` doesn't use `docker-compose.*.yml` at
all (those exist only for IDE-only dev-mode infra) — it already does raw `docker run` for
everything. So instead, `NETWORK`/`DB_CONTAINER`/`SEAWEEDFS_CONTAINER`/`APP_CONTAINER`/`APP_IMAGE`/
`DB_PORT`/`SEAWEEDFS_PORT`/`SEAWEEDFS_CONSOLE_PORT`/`APP_PORT`/`DB_VOLUME`/`SEAWEEDFS_VOLUME` in
`scripts/deploy-and-run/run.sh`, and `APP_CONTAINER`/`PW_CONTAINER`/`DB_PORT`/`DB_USER`/`DB_NAME` in
`playwright/run.sh`, were all made overridable via the already-established `"${VAR:-default}"`
idiom (`playwright/run.sh`'s own `APP_URL` already used this). the e2e step of `scripts/ci/dagu/ci.yaml` calls both scripts
with a `ci-*`-prefixed set of overrides (distinct network/container names, host ports
15432/19000/19333/18081, distinct volume names) — zero duplicated e2e orchestration logic, and the
normal dev workflow (`bash scripts/deploy-and-run.sh`, no env vars set) is byte-for-byte unchanged, verified
directly (full `deploy-and-run.sh` + `playwright.sh e2e --ux` run, 35/48 passed, matching the pre-change
baseline exactly).

**`ci-pw-runner` is deliberately excluded from the post-run teardown.** Unlike `ci-advertisement-db`/`ci-advertisement-seaweedfs`/
`ci-marketplace-app` (which hold run-specific state and must be torn down for isolation), the Playwright runner
container is stateless tooling — it only caches its own `npm install`. Removing it every run would
defeat the "cached artifacts, not re-fetched" goal for no isolation benefit, so it persists across
`ci/run.sh` runs exactly like the dev `pw-runner` already does.

**Consequences / verified directly:**
- `--unit`, `--integration --sandbox`, and `--e2e` were each run standalone through
  `scripts/ci.sh` and passed (unit: 22/22 across all modules; integration: 83/83 Testcontainers
  tests including the highest-risk DooD-inside-DooD path; e2e: 35/48 first pass, 48/48 with
  `--full`, matching the non-containerized baseline exactly).
- Surfaced three real, pre-existing bugs neither smoke test had ever exercised before: (1) an
  Enforcer `dependencyConvergence` conflict in `integration-tests` between `testcontainers`'s
  transitive `commons-io:2.20.0` and `liquibase-core`'s transitive `commons-io:2.21.0` — nothing
  had run `mvn -pl integration-tests test` since the Enforcer `dependencyConvergence` rule was
  introduced, since `Dockerfile` never builds that module. Fixed by bumping the root
  `dependencyManagement`-pinned `liquibase-core` to 5.0.3 (pulls `commons-io:2.22.0`, newer than
  5.0.2's 2.21.0) and pinning `commons-io` to match; upgrading `liquibase-core` alone does not
  eliminate the need for the pin — `testcontainers` is already on its latest release (2.0.5) and
  will never converge with any liquibase-core release on its own. (2) `playwright/run.sh` computed
  `APP_URL` locally but never forwarded it into the `docker exec pw-runner ...` environment
  (`PW_ENV` carried only `PLAYWRIGHT_BROWSERS_PATH`/`PW_SCREENSHOTS`/`PW_FULL`) — invisible in
  normal dev use because the script's own default (`http://localhost:8081`) already matched
  `playwright.config.js`'s hardcoded fallback, but broke outright the first time a non-default
  `APP_URL` (the isolated stack's `18081`) was actually needed. Fixed by adding `APP_URL=$APP_URL`
  to `PW_ENV`. (3) `scripts/sonar/run.sh` called the system `mvn` binary directly, which doesn't
  exist inside the minimal `ci-runner` image (only the Maven wrapper `./mvnw` is copied in) —
  invisible on a normal dev machine where `mvn` is installed system-wide. Fixed by routing the
  build through `scripts/build-and-test.sh`, matching every other script in the project.
- Surfaced a real, unrelated latent bug in `scripts/deploy-and-run.sh` during this verification: its
  post-build `docker container prune -f` / `docker volume prune -f` act host-wide, not scoped to
  this app's own resources. Running `deploy-and-run.sh` from inside `scripts/ci/run.sh` (via the mounted
  `docker.sock`) while the dev `marketplace-app`/`pw-runner`/`sonarqube` containers happened to be
  stopped (for an unrelated diagnostic) deleted all three outright — confirmed directly, not
  theoretical. Underlying data survived (Postgres/SeaweedFS/SonarQube state all live in named volumes
  that were never touched, since `advertisement-db`/`advertisement-seaweedfs` were never stopped), but
  the containers themselves had to be manually recreated. Fixed by making both prune calls opt-in
  via a new `deploy-and-run.sh --prune-all` flag (explicit host-wide-effect warning printed before running),
  no longer part of the automatic post-build step. Explicit, scoped cleanup of this app's own
  containers/volumes already exists via `deploy-and-run.sh --reset`; `--prune-all` is for a deliberate,
  whole-machine deep clean when that's actually wanted.

**History:**
- 2026-11-15: was an in-container `scripts/ci/entrypoint.sh` orchestrating the stages, with the image built from the source tree on every run; now Dagu's DAG orchestrates them and the image is rebuilt only on a Dockerfile change, with the working tree synced in per run; reason: Dagu replaced the `progress.txt`-polled orchestrator, and a cached `COPY . .` layer served a stale source tree

---

## ADR-002: Background by default, live progress via `docker cp`-polled `progress.txt`
**Status:** Superseded by ADR-009 — the `progress.txt`-polling mechanism no longer exists in code

**Context:** The initial implementation blocked the caller until the whole run finished (10+
minutes for a full `--all --sonar` run). The user wanted the opposite default: kick off the run and
get the shell back immediately, then check in on progress whenever convenient — start it, walk
away, come back and see what's done, what's running, what failed, and decide whether to wait, stop,
or restart.

**Decision:** `scripts/ci/run.sh` builds the image in the foreground (fast, fails loudly if
something's wrong with the Dockerfile itself), then detaches: `docker run -d` starts the container,
a background subshell (`&` + `disown`) polls `docker inspect .State.Running` and copies out the
whole report tree (not just `progress.txt` — see the report-tree note below) via `docker cp` every
5 seconds — bind mounts don't work from inside this sandbox, so periodic `docker cp` is the only way to surface live progress on the host while the
container is still running. The script itself returns control (prints the background PID, the
`progress.txt` path, and the full `run.log` path) within seconds, not minutes. `--foreground` opts
back into the old blocking, streaming behavior — this is what an AI-driven Monitor+tee-style
verification invocation should use instead, since it needs a definite, single point where the run
has finished.

`scripts/ci/entrypoint.sh` (inside the container) rewrites the whole `progress.txt` file on every
stage transition (registered as `PENDING` up front for every requested stage, flipped to
`RUNNING` when it starts, `DONE`/`FAILED` with elapsed seconds when it ends) — a full rewrite each
time, not an append, so the file is always a complete, current snapshot rather than a growing log
that needs to be read from the bottom. A background heartbeat (a forked subshell, started in
`start_stage()`, killed in `end_stage()`) also re-writes it every 5s *during* a running stage —
without this, `Elapsed`/`Last updated`/the running stage's `so far` counter would stay frozen at
whatever they were the instant the stage started, for however long that stage takes (confirmed
directly: e2e alone runs ~10 minutes, and without the heartbeat the file looked stale/dead for that
whole time even though the host-side copy loop was faithfully re-copying it every 5s — it just had
nothing new to copy).

**Incremental report collection, not just a final copy.** The host-side polling loop originally
copied only `progress.txt` out on each cycle, deferring the actual report subdirectories
(`unit-tests/`, `integration-tests/`, ...) to a single `docker cp` after the container exits — so a
completed stage's reports weren't visible on the host until the *entire* run finished, even though
that stage's own results had been ready for many minutes (confirmed directly, then corrected):
`entrypoint.sh` already writes each stage's report subdirectory into the container's
`/app/ci-reports/<id>/` the moment that stage ends, so the polling loop now `docker cp`s the whole
tree every cycle instead of just the one file — negligible extra cost (the report tree is at most a
few MB of text/XML at any point mid-run), and completed stages' reports now appear on the host
within one 5s cycle of that stage finishing, not after the whole run.

**Consequences:**
- The most-extensive default (see ADR-003) makes this default background behavior matter in
  practice — a full `--all --sonar` run is genuinely long enough (~15-20 minutes) that blocking by
  default would be the wrong choice for how this tool is actually used.
- Container names are now unique per run (`ci-runner-<timestamp>`, not a fixed `ci-runner`), so two
  runs can be started back-to-back (or even overlapping) without a name collision — a real
  consideration once backgrounding makes concurrent invocation easy to reach for by accident.

---

## ADR-003: Default stage selection is the most extensive run, not the narrowest
**Status:** Accepted

**Changed:** 2026-12-29

**Verified:** 2026-12-29

**Applied:** 1

**Context:** The original design required at least one explicit stage flag (`--unit`, `--e2e`,
etc.) and errored with no flags at all ("No stage selected"). In practice, the most useful default
for "just run the CI checks" is the most thorough one, not an error — mirroring how
`playwright.sh e2e --full --ux` (not the bare, narrower default) is what actually gets reached for
when someone wants a real answer to "did I break anything."

**Decision:** No stage flag at all means every stage, listed in the header of `scripts/ci/run.sh`, and the e2e
stage's own Playwright invocation defaults to `"e2e --full --ux"` (overridable via
`--playwright-args "..."`) rather than Playwright's own bare default. Explicit stage flags (e.g.
`bash scripts/ci.sh --unit`) still scope the run to only what's asked, unchanged.
`api_flows_runner_tests` runs by default like the rest and is switched on by its own flag, not off by a `--no-` one.

**Consequences:** A bare `bash scripts/ci.sh` invocation is now a genuinely long run (~15-20
minutes including the full Playwright suite and a SonarQube pass) — acceptable specifically because
of ADR-002's background-by-default behavior; this default would be a poor choice if the tool still
blocked the caller.

**History:**
- 2026-12-29: was flags by name for the test, e2e and Sonar stages only; now also for `api_flows_runner_tests`; reason: the owner finds a switch-on flag clearer than a `--no-` one

---

## ADR-004: Report retention — keep the last N runs, prune the rest
**Status:** Superseded by ADR-009 — the `--keep-reports`/report-retention mechanism no longer
exists in code

**Context:** Each run creates a full `scripts/ci/reports/<timestamp>/` tree (Playwright HTML
report with screenshots, surefire XML/txt, Sonar HTML) — left unmanaged, this grows unbounded
across repeated runs, especially now that runs are cheap to kick off (backgrounded, most-extensive
default).

**Decision:** `scripts/ci/run.sh --keep-reports N` (default `3`) prunes `scripts/ci/reports/*`
down to the N most recent directories (sorted by the timestamp-based directory name) after each
run completes. `--keep-reports 0` disables pruning entirely.

---

## ADR-005: Concurrency with normal dev work — genuine isolation, one real resource caveat
**Status:** Superseded by ADR-015 -- the volumes, container names and ports are now the CI's own; the two remaining limits are restated there
**Applied:** 1

**Context:** With background-by-default (ADR-002) making it cheap to kick off a run and keep
working, the natural next question is whether it's actually safe to develop and run the app/tests
manually while a `scripts/ci.sh` run is in progress — not just "probably fine" but verified.

**Findings, verified directly:**
- The `ci-runner` image is built from a **frozen snapshot** of the source tree (`COPY . .` at
  `docker build` time, which happens once at the start of `scripts/ci/run.sh`). Editing files on
  the host after a run has started has zero effect on that run — `unit`/`integration` stages
  execute `./mvnw` against the container's own copied filesystem, not a live bind mount, so there
  is nothing to race with concurrent host-side edits or a concurrent local `mvn`/IDE build.
- `ci-m2-cache` (Maven dependency cache) is a Docker-managed named volume mounted only inside the
  container — a completely different filesystem location from the host's own `~/.m2`. No shared
  state between container-side and host-side Maven activity.
- The e2e stage's isolated stack (see ADR-001) never touches the persistent dev stack's container
  names, ports, network, or database.
- **The one real limit is CPU/RAM contention, not data isolation.** Running the e2e stage
  concurrently with a full dev stack (`marketplace-app`+`advertisement-db`+`advertisement-minio`+
  `pw-runner`) *and* a running SonarQube container caused genuine Playwright timeout flakiness on
  this project's own sandbox (6.7 GB RAM total) — 5 tests failed with `Timed out ... waiting for`/
  `locator.click: Timeout ... exceeded` errors that disappeared entirely on an immediate re-run
  after stopping the unrelated dev containers. Confirmed directly, not theoretical. Likely much
  less of a problem on a normal, less constrained dev machine, but a genuine resource limit, not
  something to silently paper over.
- **Two `--e2e` runs at once collide with each other.** Unlike the `ci-runner-<timestamp>`
  container itself (unique per run, see ADR-002), the isolated e2e stack's own container/network
  names (`ci-advertisement-db`, `ci-advertisement-minio`, `ci-marketplace-app`, `ci-advertisement`
  network) are fixed, not templated with the run's timestamp — a second concurrent `--e2e` run
  would fail trying to create containers/a network that already exist.
- **The e2e application container runs its own copy of the jar.** It used to run
  `java -jar /root/.m2/artifacts/marketplace-app.jar` straight from the `maven-cache` volume that
  `scripts/build-and-test.sh` writes on the host, so a host build during an e2e stage replaced the
  jar under the running application and the Swagger endpoints answered `500` with
  `ClassNotFoundException` for lazily loaded framework classes (two tests failed and passed on the
  rerun). `deploy-and-run.sh` now copies the jar into the container's own `<container>-jar` volume
  before starting it, so a host build can run at any time.

**Decision:** Document this as-is rather than engineering it away. Templating the e2e stack's
container/network names with `$REPORT_ID` (mirroring `ci-runner-<timestamp>`) would fix the
concurrent-e2e-runs limit, but wasn't done — no real use case surfaced for running two e2e stages
at once (as opposed to one e2e stage alongside normal dev work, which already works today), and it
would need a second `--playwright-args`-style mechanism to also stop `deploy.sh --restart-infra`,
`--reset`, etc. from targeting the wrong instance by accident.

**Consequences:** Safe defaults for the common case (one CI run + normal dev work), with the two
real limits (resource contention under load, no double e2e) called out explicitly in `README.md`
rather than left for someone to discover the hard way.

---

## ADR-008: `unit`/`integration` stages merged into one `build_and_test` stage

**Status:** Superseded by ADR-009 -- the DAG has separate `unit` and `integration` steps; the reactor is installed once in the `build` step (ADR-016)

**Context:** `entrypoint.sh` ran `unit`/`integration` as two separate, sequential stages, each
calling `scripts/unit-tests.sh`/`scripts/integration-tests.sh` directly. `scripts/build-and-test.sh`
now installs the whole reactor once and runs unit and integration tests as
parallel jobs internally, reaching feature parity with both standalone scripts (module/test
selection, host-copied reports, PASSED/FAILED summaries, `--sandbox`). Keeping `entrypoint.sh` on
the two standalone scripts would mean CI duplicates a full reactor install/compile cycle that
`build-and-test.sh` already does once, and blocks retiring the standalone scripts.

**Decision:** `STAGE_UNIT`/`STAGE_INTEGRATION` (still two separate env vars, still independently
toggleable) now drive a single `build_and_test` stage that calls `bash scripts/build-and-test.sh`
with `--unit`/`--no-unit` and `--integration`/`--no-integration` set accordingly, forwarding
`--sandbox` only when integration is requested. Reports move from two sources
(`scripts/unit-tests/reports/`, `integration-tests/reports/`) to one
(`scripts/build-and-test/reports/` → `$REPORT_DIR/build-and-test/`).

**Consequences:**
- `progress.txt` shows one `build_and_test` line instead of separate `unit`/`integration` lines
  when either or both are requested — matches this repo's own CI-vocabulary grounding (a stage is
  a sequential step; what were two sequential stages are now one stage with two parallel jobs
  inside it, the same shape `build-and-test.sh` already uses standalone).
- Requesting only one of `--unit`/`--integration` still works exactly as before (the other side
  gets `--no-unit`/`--no-integration`) — no change in what a caller can select, only in how the
  single resulting Maven invocation is organized internally.
- Unblocked retiring `scripts/unit-tests.sh`/`.bat`/`scripts/unit-tests/` and
  `scripts/integration-tests.sh`/`.bat` — this was the last real code dependency on either script
  outside `run-all-tests.sh` (already migrated). **Done:** both scripts and the `scripts/unit-tests/`
  directory have since been deleted entirely.

---

## ADR-009: `progress.txt` polling replaced by a persistent Dagu server; problems only found by running it for real

**Status:** Accepted

**Changed:** 2026-12-02

**Verified:** 2026-12-29

**Applied:** 2

**Context:** ADR-002's `docker cp`-polled `progress.txt` gives no live per-stage view, no clickable
trigger, and no run history beyond one text file per run. Dagu (https://github.com/dagucloud/dagu)
is a single-binary DAG engine with a built-in web UI — clickable "Start", live per-stage status/
logs, run history — evaluated against Jenkins/Woodpecker/`act`/`gitlab-ci-local` and chosen as
materially lighter (no persistent server+DB+agent architecture to operate) and closer-fitting to
this project's existing container model.

**Decision:** `ci-runner` stops being a one-shot "build image, run once, exit" container (ADR-002's
shape) and becomes persistent, with Dagu's own web server (`dagu start-all`) as its long-running
process — `scripts/ci/run.sh` rebuilds the image only when the Dockerfile or its entrypoint changed (or `--rebuild`
is passed) and keeps the running container otherwise, then syncs the working tree into it and fires a DAG run
inside it via `docker exec`, instead of waiting on the whole container to exit. `scripts/ci/entrypoint.sh` (the
in-container orchestrator `progress.txt` polling depended on) is deleted; `scripts/ci/dagu/ci.yaml`
defines the same stage sequence as a real DAG (`build` first; then the check stages in parallel, each depending on `build`; `sonar` depends on `unit` and
`integration`; `pipeline_metrics` depends on all of those; `docs` depends on `pipeline_metrics`), each step calling the exact same existing scripts
(`build-and-test.sh`/`deploy-and-run.sh`+`playwright/run.sh`/`sonar.sh`) `entrypoint.sh` used to —
Dagu replaces only the orchestration/UI layer, none of the actual build/test logic.

**Why `ci-runner` receives the source by a per-run sync instead of a live bind mount of the source tree:** a host-path
bind mount doesn't work reliably when the caller invoking `docker run` is itself running inside a
container (this project's claude-dev sandbox) — the same root cause `scripts/build-and-test/run.sh`'s
own comment already documents (confirmed directly there: an earlier `-v` attempt left the mount
empty). `ci-runner` follows the same already-established pattern for the identical reason, not a
separate decision: `bash scripts/ci.sh` replaces `/app` in the running container with the current working
tree before every run; the container never sees a live-edited file without that sync — including changes made
*after* `ci-runner` is already running and its Dagu web UI's own "Start" button is used directly (that
button only re-triggers a run against whatever code was last synced, it never syncs).

**Three problems only surfaced by actually running it, not by reading Dagu's docs:**
1. **`dagu start <name>` resolves against `$DAGU_HOME/dags`, not the `--dags` directory the server
   was started with.** `dagu start-all --dags <dir>` makes the web UI/scheduler watch that
   directory, but a *separate* `dagu start ci` CLI invocation (used to trigger a run) looks for a
   DAG named `ci` under `$DAGU_HOME/dags` instead — confirmed directly (`Error: failed to load DAG
   from ci: ... no such file or directory`). Fixed by triggering via the DAG's file path
   (`dagu start <dir>/ci.yaml -- ...`) instead of its bare name.
2. **Each step runs in an isolated `DAG_RUN_WORK_DIR` by default, not the process's own cwd.**
   `bash scripts/build-and-test.sh` inside a step failed with `No such file or directory` even
   though the server itself was launched from `/app` (the image's `WORKDIR`) — Dagu's own docs
   confirm relative paths are resolved from a per-run working directory it manages, not inherited
   from the launching process. Fixed with `working_dir: /app` at the DAG's top level.
3. **A `--network host` container's bound ports are not reachable from a real browser in this
   sandbox, unlike an explicit `docker run -p` publish.** `ci-runner` needs `--network host` so its
   own DAG steps can reach sibling `ci-*` containers at plain `localhost:PORT` (ADR-001's original
   reasoning) — but Dagu's web UI, now a first-class requirement this container never had before,
   turned out unreachable from an actual browser even though `curl` from inside the sandbox itself
   reached it fine. Confirmed by comparison: `marketplace-app`, published the ordinary way
   (bridge network + `-p 8081:8080`), *is* browser-reachable. Fixed with a small `alpine/socat`
   sidecar (`ci-runner-dagu-proxy`) on the default bridge network, published via a normal `-p`,
   forwarding to Dagu's real host-network-bound port. `host.docker.internal` (the documented,
   portable way to reach the host from a bridge container) was tried first but resolved to an
   address that refused the connection in this specific sandbox — confirmed directly, not assumed
   — so the sidecar instead reads the default bridge network's actual gateway IP from Docker itself
   (`docker network inspect bridge --format '{{(index .IPAM.Config 0).Gateway}}'`) rather than
   hardcoding a guessed address, keeping the fix portable across environments where the gateway IP
   differs.

**A fourth problem, found afterward, not Dagu-specific:** the ci-runner image's own build-time
`RUN` steps for installing the buildx/compose CLI plugins and the Dagu binary (~190MB total)
re-executed on every rebuild whenever an earlier Docker layer's cache didn't hit — which happened
often in this sandbox, for reasons independent of Dagu (repeated `apt-get`-layer cache misses were
observed too, not fully root-caused, but a known instance of this sandbox's general
build-cache-flakiness rather than anything wrong with the Dockerfile itself). Fixed by moving these
three installs out of the Dockerfile entirely, into `scripts/ci/docker-entrypoint.sh` (the
container's real `ENTRYPOINT` now) — it downloads each binary only if missing from the
`ci-tools-cache` named volume (mounted at `/root/.ci-tools`), the same pattern already used for
`ci-m2-cache`/`ci-dagu-home`. Since this volume survives independently of image rebuilds, a rebuild
never re-triggers these downloads regardless of what else invalidated the image's layer cache.
The Dagu binary is installed into a folder named after `DAGU_VERSION` and linked into the tools directory, so a version change downloads the new binary at the next container start; buildx and compose stay cached until the `ci-tools-cache` volume is removed.

**A fifth problem, found when Dagu moved to 2.26: the watched DAG directory must live outside `/app`.** `run.sh` wipes and re-extracts `/app`
before every run; Dagu 2.26's scheduler stops with `failed to watch directory ... no such file
or directory` when its watched directory disappears, which ends the container mid-sync (Dagu
2.16 did not). `DAGU_DAGS_DIR` (`/dagu-dags`, set in the Dockerfile) holds a copy of `ci.yaml`:
the entrypoint creates it at container start, `run.sh` refreshes it after every sync, and the
run starts from that path. The steps still run in `/app` (`working_dir`) and call
`scripts/ci/dagu/pipeline-metrics.py` from there.

**Consequences:**
- `scripts/ci/run.sh` no longer produces a `scripts/ci/reports/<timestamp>/` tree at all — Dagu's
  own run history (backed by the `ci-dagu-home` volume) and web UI replace ADR-002 through ADR-004
  in full. `--keep-reports`/`--report-dir` are gone; `--rebuild` (force an image rebuild and
  container recreation) is new.
- The container name is fixed (`ci-runner`, `ci-runner-dagu-proxy`), not templated per run
  (ADR-002's `ci-runner-<timestamp>`) — concurrent invocations now queue through Dagu's own
  scheduler rather than through separate containers; no new isolation problem observed, but not
  independently stress-tested either.
- Verified end to end: image build → container start → Dagu web UI reachable from a real browser
  (not just `curl` inside the sandbox) → DAG trigger → `unit` stage genuinely passing (53/53).

**History:**
- 2026-11-15: was an image rebuilt and a container started fresh on every run, with `--no-rebuild` to reuse them; now the image is rebuilt only on a Dockerfile change and the working tree is synced into the running container before each run; reason: a cached `COPY . .` layer served a stale source tree
- 2026-11-15: was `build` → `unit`/`integration`/`e2e`/`sonar` in parallel → `docs`; now `build` → `unit`/`integration`/`e2e`/`api_flows`/`archunit_metrics`/`lint`/`shellcheck` in parallel, `sonar` after `unit` and `integration`, then `pipeline_metrics`, then `docs`; reason: `sonar` imports the JaCoCo reports of `unit` and `integration` instead of running the tests again
- 2026-12-02: was `build` → `unit`/`integration`/`e2e`/`api_flows`/`archunit_metrics`/`lint`/`shellcheck` in parallel, `sonar` after `unit` and `integration`, then `pipeline_metrics`, then `docs`; now the same with `manifests` in parallel and before `pipeline_metrics`; reason: the CI did not check the Kubernetes manifests at all, and rendering them and validating them against the Kubernetes schemas needs no cluster

---

## ADR-010: CI pipeline metrics + ArchUnit export as DAG steps; three more real bugs; a genuine
build-speed fix along the way

**Status:** Accepted -- the statement that every stage writes into one shared `maven-cache` volume is revised by ADR-015

**Verified:** 2026-12-29

**Context:** Follow-up to ADR-009, same day. Wanted real CI-run data (per-step status/duration)
and the existing ArchUnit module-coupling export both feeding into
`docs/architecture/scripts/generate-architecture-model.sh`, matching the existing `--with-sonar`/
`--with-archunit` opt-in-file pattern, wired as on-demand DAG steps instead of a separate manual
command.

**Decision:** `scripts/ci/dagu/ci.yaml` gets a new `archunit_metrics` param (default `false`) +
step, parallel to `unit`/`integration`/`e2e`/`sonar`, and a new `pipeline_metrics` step that runs
after all check stages and before `docs`. `scripts/ci/dagu/pipeline-metrics.py` (a real file, not inline
YAML) queries Dagu's own local API (`GET /api/v1/dag-runs/{name}/{run-id}`, `$DAG_NAME`/
`$DAG_RUN_ID` auto-injected into every step) for the run's own per-step data.
`generate-architecture-model.sh` gets `--with-ci-metrics` + `ci_pipeline_metrics_json()` (passive
file read, same shape as `archunit_metrics_json()` — no live Dagu API call from the generator
itself), rendered as a "Last CI run" table on the `scripts/ci` Tooling & Pipelines card.

**Three more problems found only by running this, none of them assumption:**
1. **Embedding multi-line Python inside a YAML `run: |` block scalar is structurally
   incompatible, not just risky.** YAML block scalars require every line indented at least as much
   as the block's base; Python top-level statements must have zero indentation — no indentation
   satisfies both at once. First attempt (`python3 -c '...'` inline) failed immediately:
   `could not find end character of single-quoted text`. Fixed by moving the parser to a real
   `.py` file, called as `python3 <path>` — a one-line `run:` entry.
2. **`docker cp`'s "local" side resolves in the *caller's* filesystem, not the real host — even
   from a container with `docker.sock` mounted.** The daemon-socket mount gives *control* over the
   real daemon (start/stop/inspect containers, stream a container's files as a tar archive); the
   actual local-filesystem write for `docker cp CONTAINER:SRC LOCAL_DEST` is performed by the
   *client process issuing the command*. A step-side `docker cp` (with an `HOST_REPO_ROOT` env var
   pointing at the real host path) ran without error and silently did nothing useful — the file
   landed inside `ci-runner`'s own filesystem regardless of the path string passed, confirmed
   directly by comparing file timestamps inside vs. outside the container at the identical nominal
   path. Fixed by moving both `docker cp` calls into `scripts/ci/run.sh` (a real host-side
   process) as `sync_artifacts()`, run automatically after every `--foreground` DAG trigger and
   available on demand via `--sync-artifacts` (needed manually after a backgrounded trigger, which
   has no natural "the run is done" moment to hook into).
3. **A step whose only `depends:` are `skipped` (not `succeeded`) is itself silently `skipped`,
   with no error.** `pipeline_metrics` (`depends: [unit, integration, e2e, sonar,
   archunit_metrics]`) came back `skipped` in a run where 3 of those 5 legitimately skipped via
   their own `${params.X}` precondition — found only by inspecting the run's real per-step JSON
   via Dagu's API, not documented as a dependency rule anywhere obvious in Dagu's own docs. Fixed
   by adding `continue_on: {skipped: true}` alongside each of those five steps' existing
   `continue_on: {failure: true}` — tells Dagu their own `skipped` outcome should still satisfy a
   downstream `depends:`. Every ADR-009 verification run happened to also skip `docs` for an
   unrelated reason (`docs=false` in every test invocation), so this exact failure mode was never
   actually exercised until this follow-up.

**A genuine build-speed fix, found and fixed the same session (not deferred):** confirmed directly
that `mvn install` on the full reactor triggers `marketplace-app`'s Vaadin `build-frontend` goal
(npm install + Vite bundle, ~3-4 min) regardless of which stage is running — `unit`, `integration`,
and `archunit_metrics` all paid this cost even though none of them touch UI code, since each uses
its own `BUILD_CONTAINER_NAME` (a separate container filesystem, so none of them share the
previous stage's already-built frontend bundle) and Maven runs the full reactor's lifecycle either
way. Fixed with a new `SKIP_VAADIN` env var / `--skip-vaadin` flag
(`scripts/build-and-test/build.sh`/`run.sh`) adding `-Dvaadin.skip=true` to the reactor install.
**Guarded so a vaadin-skipped build never overwrites the shared `maven-cache` volume's real
jar/`target-classes`** — both refreshes are skipped whenever `SKIP_VAADIN=true`, since
`deploy-and-run.sh`/`e2e` and `scripts/sonar/run.sh` read that same shared volume and need the
real, fully-bundled build, and all of `build`/`unit`/`integration`/`e2e`/`sonar`/`archunit_metrics`
write into the *same* shared volume regardless of `BUILD_CONTAINER_NAME` (only the container name
differs, not the mounted volume). Applied to `ci.yaml`'s `unit`/`integration`/`archunit_metrics`
steps only — never `build` (primes the cache `e2e` needs) or `sonar`/`e2e` themselves.

**Consequences:**
- Verified end to end, real numbers not estimates: `unit` 209s → 124s (-41%), `archunit_metrics`
  298s → 132s (-56%) on an otherwise-identical warm-cache run. Both
  `scripts/build-and-test/reports/architecture-metrics.json` and
  `scripts/ci/reports/pipeline-metrics.json` confirmed fresh on the host with real content;
  `marketplace-app` confirmed healthy throughout.
- `.claude/rules/scripts.md`'s Local CI Runner section, `scripts/ci/run.sh`'s own usage comment, and
  `scripts/build-and-test/run.sh`'s own usage comment all updated with the new flags in the same
  change.

**Addendum: `sandbox` param removed, `--sandbox` always applied to `integration`.** Same day — a
Dagu-UI-triggered `integration` run failed because the "Start" dialog's `sandbox` checkbox defaults
unchecked and nothing catches a forgotten one. Since `ci-runner` is itself a Docker-outside-of-Docker
container regardless of the host it runs on, its `integration` step hits the same
dynamically-assigned-Testcontainers-port problem `--sandbox` works around on every host, not just
this specific claude-dev sandbox — there is no real "don't need it" case for this one step. Removed
`sandbox` from `ci.yaml`'s `params` entirely; the `integration` step now passes `--sandbox`
unconditionally. `scripts/ci/run.sh`'s own `--sandbox` CLI flag and `SANDBOX` variable removed to
match — nothing reads it anymore.

**Addendum: `archunit_metrics` on by default.** With `--skip-vaadin`, this step's own measured
cost (132s warm-cache) is small next to `e2e`'s (~17 min), so keeping it opt-in bought nothing —
flipped `ci.yaml`'s `archunit_metrics` param default and `scripts/ci/run.sh`'s own
`ARCHUNIT_METRICS` default to `true`; the CLI flag became the opt-out `--no-archunit-metrics`,
matching the existing `--no-docs` shape rather than a new positive flag.

**Addendum: `scripts/ci/dagu-rest-run-monitor.py`, a Monitor-backed replacement for manual API polling.**
`ci.sh` (backgrounded, the default) returns as soon as a run is triggered — there's no single
streaming log file the way `deploy.sh`/`playwright.sh` have, so the Monitor+log-tail pattern used
for those doesn't apply directly. This script polls Dagu's REST API instead and prints one line per
step-status transition, exiting once the run reaches a terminal state — the shape Monitor expects
for "one notification per occurrence, until a known end." Two real bugs found running it for real,
not assumed:
1. **Python buffers stdout when it isn't a TTY.** A first version produced zero visible output for
   several minutes of a real run despite the run itself progressing normally — `print()` calls sat
   in a buffer instead of flushing per line. Fixed by requiring `python3 -u` (documented in the
   script's own header and every place that invokes it).
2. **A silent stall (a step hung without any status change) would look identical to a healthy long
   step, with zero output either way** — unlike a `tail -f`'d log, which at least keeps producing
   *some* line during normal progress. Added a ~60s heartbeat line listing currently-running steps
   whenever nothing has transitioned in that window, so the watcher itself staying alive is always
   visible, even though this script has no notion of any one step's own normal duration and so
   cannot itself distinguish a genuine hang from a slow-but-fine step.

**Addendum: `keep_infra` renamed `keep_e2e_infra`, then `teardown_e2e_after`; new
`reset_e2e_db` param, later renamed `reset_e2e_stack`.** `--keep-infra` didn't say what it kept at
a glance (the whole CI runner? the persistent dev stack?) — renamed to `keep_e2e_infra`, scoping it
to what it actually governs (the isolated e2e stack's containers/network/volumes). Default flipped
`false` → `true`: leaving the stack up after a run (browsable at `localhost:18081`, inspectable via
`docker logs`/`exec`) is far more useful after a failure than a clean teardown, and the CLI flag
became the opt-out `--no-keep-e2e-infra`, matching the `--no-docs`/`--no-archunit-metrics` shape.
Renamed again to `teardown_e2e_after` (default `true`; the CLI flag `--keep-e2e-stack` keeps the stack) once it became clear `keep_e2e_infra` was easy to conflate with
`reset_e2e_db` below despite governing a different lifecycle moment (end-of-run teardown vs.
start-of-run reset-before-deploy) — surfaced while investigating a real e2e CI crash (Dagu run
`ci-20261016T181316Z-91406-1051124828`).

Flipping the default surfaced a real, pre-existing gap it exposed rather than caused: the `e2e`
step's own `deploy-and-run.sh` call passed **no reset flag at all**, unlike `run-all-tests.sh`
(which always applies `--reset-only-db` before Playwright, per `.claude/rules/playwright.md`'s "Always
deploy with a clean database" rule). With the stack's containers/volumes now persisting by default
across runs, a stale prior run's leftover data could bleed into the next one — confirmed live: a
run right after this change failed `05-seed-filter-sort-pagination.spec.js`'s category-filter
assertion (`expected "of 12", got "1–20 of 69 records"`, i.e. more rows in the grid than that run's
own 60-ad seed accounts for). Fixed by adding a `reset_e2e_db` param (default `false`): the `e2e`
step now always passes `--reset-only-db` to its `deploy-and-run.sh` call by default (fast, clears
leftover data, matches `run-all-tests.sh`'s own precedent), or `--reset` (full volume wipe, full
Liquibase replay) when `reset_e2e_db=true` — needed only when the DB schema itself changed since
the stack was last brought up. CLI: `--reset-e2e-db`. Renamed `reset_e2e_stack` (same behavior,
CLI `--reset-e2e-stack`) once the SeaweedFS-too scope above made the `_db` suffix misleading.
