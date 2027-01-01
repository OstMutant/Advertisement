# Local CI Runner

Dagu (https://github.com/dagucloud/dagu) is a single-binary, no-database DAG/workflow engine with a
built-in web UI — clickable "Start", live per-stage status/logs, run history. This project runs it
in one persistent `ci-runner` container to orchestrate the same checks a hosted CI would (compile,
tests, SonarQube and static checks; the full stage list is in the header of [`ci.yaml`](dagu/ci.yaml)),
isolated from the normal dev stack and safe to run alongside it.

## Requirements

- Docker Engine with a reachable daemon (this tool mounts `/var/run/docker.sock` into its own
  container — Docker-outside-of-Docker, not Docker-in-Docker; see
  [`.claude/nav/adr-index.md`](../../.claude/nav/adr-index.md))
- Everything else (Maven, Node, Playwright browsers, Dagu itself) is already inside the built
  image or downloaded on first container start — nothing extra to install locally

## Flow

Entry point: [`run.sh`](run.sh). Once `ci-runner` is running, a DAG run can also be triggered
directly from Dagu's own web UI, bypassing [`run.sh`](run.sh) entirely for that one step.

```mermaid
flowchart TD
    B[run.sh]
    B --> B1{flags recognized?}
    B1 -->|no| Z0[usage error, exit 2]
    B1 -->|yes| C{--sync-artifacts only?}
    C -->|yes| LK{no other ci.sh call running?}
    C -->|no| D{Dockerfile/entrypoint changed, image missing, or --rebuild?}
    D -->|yes| E[docker build Dockerfile] --> E1{build succeeded?}
    E1 -->|no| Z4[exit non-zero]
    E1 -->|yes| LK
    D -->|no| LK
    LK -->|no| Z9[exit 1, refuse to start]
    LK -->|yes| A1{a ci DAG run already active?}
    A1 -->|yes| Z7[exit 1, refuse to start]
    A1 -->|no| SY{--sync-artifacts only?}
    SY -->|yes| C1[sync_artifacts: docker cp metrics, docs files, adr-index, test reports and sonar report onto host] --> C2{sync succeeded?}
    C2 -->|yes| Z1[exit 0]
    C2 -->|no| Z6[exit 1]
    SY -->|no| H{image rebuilt, or ci-runner or proxy not running?}
    H -->|yes| F[recreate ci-runner container]
    F --> F1[wait for Dagu's web UI, typical 120s then extended while the container is busy]
    F1 --> F2{web UI came up?}
    F2 -->|no| Z5[exit 1]
    F2 -->|yes| G[start ci-runner-dagu-proxy sidecar]
    H -->|no| S
    G --> S[wipe ci-runner:/app, re-extract git ls-files set]
    S --> S2[copy ci.yaml into the Dagu DAG directory outside /app] --> R{a ci DAG run started meanwhile from the web UI?}
    R -->|yes| Z7
    R -->|no| J{--foreground?}
    J -->|yes| K[dagu start ci.yaml, stream output, block until done] --> L[sync_artifacts] --> L1{DAG passed and artifact sync succeeded?}
    L1 -->|yes| Z2[exit 0]
    L1 -->|no| Z8[exit non-zero]
    J -->|no| M[dagu start ci.yaml detached] --> M1{Dagu registered the run?}
    M1 -->|no| Z10[exit 1]
    M1 -->|yes| Z3[exit 0 -- watch progress at :8082]
```

One [`run.sh`](run.sh) call runs at a time: it holds a lock in a container that lives only as long as the call, so a
killed call frees it. A call made while a DAG run is active is refused, because syncing the source wipes `/app`.

Once `ci-runner` is up, the same DAG run can be triggered a second way, entirely independent of
[`run.sh`](run.sh):

```mermaid
flowchart LR
    U[open http://localhost:8082] --> S["Start" button on the ci DAG] --> P[fill in params dialog] --> T[dagu executes ci.yaml]
```

[`run.sh`](run.sh) replaces `ci-runner:/app` with the working tree before every run — it wipes `/app` and
re-extracts the `git ls-files` set (tracked + untracked-not-`.gitignored`), piped through `tar`
(wiping first, so a file *deleted* from the working tree doesn't linger in the container and break
the compile) — and rebuilds the image only when
[`Dockerfile`](Dockerfile)/[`docker-entrypoint.sh`](docker-entrypoint.sh) changed — the image's
own baked-in `COPY . .` is not trusted, since Docker's layer cache can serve a stale copy of it.
**The UI "Start" path does not stream the working tree** — it runs against whatever source [`run.sh`](run.sh)
last synced in; a bind mount isn't used instead (it doesn't work when the caller invoking
`docker run` is itself inside a container — see [`DECISIONS.md`](DECISIONS.md)).

## Running

```bash
bash scripts/ci/run.sh                # default: most extensive run
bash scripts/ci/run.sh --unit         # one stage only
bash scripts/ci/run.sh --all --sonar  # everything, spelled out explicitly
```

Every flag and its exact behavior is documented in [`run.sh`](run.sh)'s own header — not restated
here.

## Live status, logs, and run history

`http://localhost:8082` — Dagu's own web UI; see [`run.sh`](run.sh)'s own header for how it's
exposed and the full list of test/metrics artifacts `sync_artifacts()` pulls onto the host (every
stage's Surefire/JaCoCo/Playwright/Sonar output, not just the architecture-metrics files). Run
history is backed by the `ci-dagu-home` named volume.

For a scripted/automated watch instead of the browser,
`python3 -u` [`dagu-rest-run-monitor.py`](dagu-rest-run-monitor.py) polls the same API for whichever
`ci` run is newest and prints an `AGENTIC_SUCCESS_BLOCK`/`AGENTIC_ERROR_BLOCK` marker per
step-status change, exiting once the run reaches a terminal state — `run.sh --foreground` invokes
this itself, which is what lets `bash scripts/activity-monitor.sh -- bash scripts/ci.sh --foreground`
render a real per-step checklist the same way it already does for every other wrapped script; see
the script's own header for the exact output/exit-code contract.

## Isolation

The e2e stage runs its own `ci-advertisement-db`/`ci-advertisement-seaweedfs`/`ci-marketplace-app`
containers on different host ports (15432/19000/19333/18081) and a separate Docker network
(`ci-advertisement`) from the persistent dev stack — safe to run concurrently with normal dev work.
They're torn down after the run by default (`--keep-e2e-stack` leaves them for debugging). Since the
containers (and their DB/SeaweedFS volumes) can then persist across runs, the
stage's own deploy always applies `--reset-only-db` first (recreates the empty schema — clears leftover data
from a prior run, and the next app start applies every changelog again, the administrator included) unless `--reset-e2e-stack` asks for a
full `--reset` instead (only needed when the DB schema itself changed since the stack was last
brought up). The stage deploys with `--dev-tools`, so the API flow runner page spec runs there instead of
skipping itself. The API collection flows for every role (REST and MCP) run in their own `api_flows` stage on a second isolated stack
(`ci-api-*` containers and network, ports 25435/29001/29334/28081), in parallel with e2e and every other stage; the stage always removes that stack when it ends, and a failure of it fails the run. The
`integration` stage always applies the Testcontainers sandbox workaround internally (not a
toggleable flag) — `ci-runner`'s own Docker-outside-of-Docker nature hits the same
dynamically-assigned-port problem regardless of host machine.

`--reset-ci-cache` (Dagu parameter `reset_ci_cache`, a checkbox in the "Start" dialog) wipes the CI's own build caches, the volumes `ci-maven-cache` (Maven dependencies and built jars) and `ci-vaadin-cache` (Node.js for the Vaadin build), and removes the `sonar-scanner-ci` container that mounts the first one and every stopped container that mounts either volume, before the build. It does not wipe `ci-test-reports` (test results) or `ci-dagu-home` (run history). It is off by default, and the next run then downloads the dependencies and Node.js again.

## Can I develop and run the app/tests myself while this runs?

Yes — genuinely, not just "probably fine":
- The `build`/`unit`/`integration`/`sonar` steps' own Maven builds run through [`scripts/build-and-test.sh`](../build-and-test.sh), which — via `ci-runner`'s Docker-outside-of-Docker access to the host socket — spins up a separate nested build container. [`scripts/ci/dagu/ci.yaml`](dagu/ci.yaml) gives every step the CI's own volumes (`ci-maven-cache`, `ci-vaadin-cache`, `ci-test-reports`), its own build and scanner container names (`advertisement-build-only-ci-build`, `advertisement-build-only-ci-sonar`, `sonar-scanner-ci`) and, for the Sonar stage's own tests, its own Postgres port (25434; the `integration` stage uses 25433, manual runs 25432). The `ci-m2-cache` volume mounted into `ci-runner` itself is not touched by these steps. A manual build or test run can therefore go beside a CI run: it cannot replace the jars or reports of the CI run and cannot remove its containers. The one thing both share is the SonarQube server and its project `advertisement`: do not run the CI Sonar stage and a manual [`sonar.sh`](../sonar.sh) at the same time. The first run after a cache volume is created downloads every dependency. Inside the CI, parallel steps still share the CI's volumes: [`scripts/build-and-test/build.sh`](../build-and-test/build.sh) takes a lock file inside `/root/.m2` to serialize concurrent `mvn` invocations, so two builds queue rather than race. `integration-tests` always spins up its own ephemeral Postgres via Testcontainers regardless.
- The `build`, `unit`, `integration`, `archunit_metrics` and `sonar` stages run their containers with a low relative CPU weight (`--cpu-shares`, 128 against Docker's default of 1024; `CI_LOW_PRIORITY_CPU_SHARES` in the DAG), so while the CPU is busy the timing-sensitive e2e and api_flows stacks are served first; the weight does not cap a stage that runs alone.
- The e2e stage's `ci-*` stack (see "Isolation" above) never touches the persistent dev stack's
  containers, ports, network, or database.

**The one real, observed limit is CPU/RAM contention, not data isolation.** Running the e2e stage
alongside a full dev stack (app + db + seaweedfs + `pw-runner`) *and* SonarQube simultaneously caused
genuine Playwright timeout flakiness on this project's own constrained sandbox — confirmed
directly, not theoretical. On a normal, less constrained dev machine this is much less likely to
bite, but it's a real resource limit, not a design flaw to "fix" — see
[`DECISIONS.md`](DECISIONS.md) for the full writeup.

**Two `--e2e` runs at once, or two `--api-flows` runs at once, will collide with each other** — the isolated stack's container/network
names (`ci-advertisement-db`, etc.) are fixed, not unique per run. Sequential CI runs, or one CI
run alongside normal dev work, are both fine; two concurrent e2e stages (or two api_flows stages) are not.

See [`DECISIONS.md`](DECISIONS.md) for the full design rationale.
