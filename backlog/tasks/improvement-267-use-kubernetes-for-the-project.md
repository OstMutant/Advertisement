# improvement-267: Use Kubernetes for the project

**Type:** improvement
**Module:** `Dockerfile`, `scripts/deploy-and-run/`
**Priority:** high
**When:** independent, no blockers

## Current state

The project is built into one image by the root `Dockerfile` and run with Docker Compose
(`scripts/deploy-and-run/`). No Kubernetes manifests exist in the repository.

## Why change

Kubernetes is not used by the project at all, so nothing in it is built to run, scale or be
restarted by a cluster.

## Expected benefit

- Load can be measured, also in tests, against one and several instances of the application.
- CPU load is spread across instances.
- The project is ready for a real cluster if one is ever needed; the hosting target is open and Render is dropped.
- Hands-on Kubernetes experience on the project's own stateful, session-based application.

## Approach

Phases of this one task, in this order. Each phase is small and has a result that can be checked;
a finished phase is marked done in this file with its date, and its new Kubernetes terms are added
to the handover notes.

Principle: Kubernetes is optional. The application runs unchanged without it (Docker Compose, a
plain jar) and with it. Every application change in these phases works in both modes, keeps today's
single-instance behaviour as the default and switches the cluster-oriented behaviour on by
configuration. Manifests are added next to the existing setup and replace nothing.

1. Cluster: a local cluster (the tool is chosen here by checking that `kubectl` reaches the cluster;
   the manifests do not depend on the tool), `kubectl`, namespaces.
2. Base services: PostgreSQL and the S3-compatible storage inside the cluster, for verification only.
3. First deployment: one replica of the project image, configured by the existing environment
   variables; the existing Playwright suite runs against it.
4. Configuration and network: config and secrets, a Service, an Ingress with TLS, access from the
   browser; resource requests and limits with the JVM sized to them; per-environment overlays.
5. Application changes the cluster needs, each switchable by configuration with today's
   single-instance behaviour as the default: a readiness check that tests the database, graceful
   shutdown, and the state held in one instance's memory (sessions, failure counters, cleanup
   schedulers without a lock); metrics for the load measurements and the autoscaler (see
   improvement-036); how database migrations run (at every replica's start, or as one Job) and
   how the cleanups run (in the application with a lock, or as CronJobs) are decided here.
6. Replicas and reliability: two or more replicas, pod restart, rolling update, database and storage
   unavailable, PodDisruptionBudget, HorizontalPodAutoscaler (by CPU, then by active sessions once
   metrics exist); load measured against one and several replicas, CPU use per pod.
7. Automation: Kubernetes deployment tests as a fourth test level, covering only what depends on
   Kubernetes, run only when a cluster is available (the three existing levels run without one); a throw-away namespace per CI run; pod hardening (read-only root filesystem with a
   writable temp volume, network policy); the manifest format (plain YAML with Kustomize or Helm)
   is decided and recorded here.

All phases are in scope. Canary and blue-green releases are out of scope: no requirement for them.
The hosting target beyond the local cluster is open; Render is dropped as a target.
Testcontainers and Playwright stay as they are.

## Progress

### Phase 1: Cluster (done, 2026-11-26)

Done:
- Tool chosen: `kind`. The working container `claude-dev` has Docker (client and server 29.1.3, socket mounted) but no `kubectl`, no `kind`, no `~/.kube`; a Docker Desktop cluster on the host is not reachable from it without a kubeconfig.
- `Dockerfile.claude` installs `kubectl` v1.37.2 and `kind` v0.33.0 (checksum-verified, pinned at least two weeks old, kind v0.33.0 defaults to Kubernetes v1.37.0).
- Image rebuilt, both versions confirmed in `claude-dev` (2026-11-26).
- Cluster created with `kind create cluster --name advertisement`: one node `advertisement-control-plane`, Kubernetes v1.37.0, state `Ready` (2026-11-26).
- `kubectl` reaches the cluster at the `127.0.0.1` address `kind` writes to `~/.kube/config`, because `claude-dev` runs in the `host` network; no network connection or address rewrite is needed (2026-11-26). `kind export kubeconfig --name advertisement` writes the kubeconfig again if it is lost.
- Namespace `advertisement-dev` created for local verification (2026-11-26).

Constraint for every step: nothing in the existing application, its image, Docker Compose files or running containers changes; the cluster lives in its own containers and its own network.

## Related

None yet.

## Handover notes (temporary)

Before the task is closed: give these notes to the user in chat, then delete this whole section; until then it stays in the branch and grows with each phase.

### Terms

- pod: the smallest unit Kubernetes runs, one or more containers sharing a network address; here, one running copy of the app.
- node: a machine (or a container in `kind`) that runs pods.
- cluster: the set of nodes plus the control plane that decides which pod runs where.
- liveness probe: a periodic check that tells Kubernetes the process is alive; a failure restarts the container.
- readiness probe: a periodic check that tells Kubernetes the pod can take traffic; a failure removes it from the Service without a restart.
- PodDisruptionBudget (PDB): a limit on how many pods of one app may be down at once during voluntary disruptions such as a node drain.
- HorizontalPodAutoscaler (HPA): changes the number of pods from a measured metric such as CPU.
- sticky session: the load balancer sends one user to the same pod every time, so in-memory session state keeps working.
- `kind`: Kubernetes in Docker, a throw-away local cluster for verification.
- Kustomize vs Helm: Kustomize patches plain YAML files; Helm renders templates. Kustomize is proposed here because the project prefers explicit files over hidden template logic; not yet decided.
- Job: runs a task once to completion, for example one database migration.
- CronJob: runs a Job on a schedule, for example a periodic cleanup.
- Ingress: the rules that route outside HTTP(S) traffic to Services, and the place where TLS ends.
- resource requests and limits: the CPU and memory a pod is guaranteed (request) and may not exceed (limit); the scheduler and the autoscaler rely on requests.
- namespace: a named partition of a cluster that keeps one environment or test run apart from another.
- NetworkPolicy: a rule that says which pods may talk to which.
- securityContext: per-pod or per-container security settings, such as a read-only root filesystem and running as a non-root user.
- `kubectl`: the command-line tool that sends requests to the cluster.
- kubeconfig: the file (`~/.kube/config`) with the cluster address and the credentials `kubectl` uses.
- context: a named choice of cluster and user in the kubeconfig; `kubectl` works with the current one.
- control plane: the cluster components that store the desired state and drive the nodes towards it; in the one-node `kind` cluster they run on the same node as the pods.

### Key moments

- State tied to one instance, verified in code: Vaadin sessions live in the instance's memory (no Spring Session); the in-memory failure counter `FailureRateLimiter` backs the login, registration, contact reveal, feedback and REST limits, so with N replicas each counts separately; five cleanup schedulers (advertisement, attachment, audit, contact, user) have no lock between instances (whether they are safe to run in parallel is not yet read); the Open Graph and sitemap caches are per instance and harmless.
- `/health` only reports the process is up and checks no dependency, so it fits liveness, not readiness; no graceful shutdown is configured.
- Decision (user, 2026-11-25): all phases are done. The hosting target is open and Render is dropped. The reasons: load measurement (also in tests), CPU load spread across instances, and readiness for a possible future cluster.
- Decision (user, 2026-11-25): Kubernetes is optional, the application must work with and without it; the code changes of phase 5 are allowed under that rule; the task starts now.
- Checked in code: each of the 10 starters registers its own `SpringLiquibase`, and all run at every application start; the audit cleanup is a delete by age and safe to repeat, the attachment cleanup tolerates a repeat (a second run finds no rows, repeated S3 deletes only log warnings), the user purge selects candidates and then deletes so a race is not ruled out, and the advertisement and contact cleanups are not read; there is no Micrometer or Prometheus dependency; the application code writes no files itself, but Tomcat and Vaadin need a writable temp directory.
- Decision (user, 2026-11-26): the tools go into the image of the working container (`Dockerfile.claude`), not into the running container, so they survive a container recreate; the existing application must stay unaffected.

## Operational notes
- token_cost_review: n/a
- token_cost_research: n/a
- token_cost_verification: n/a
- review_signal_ratio: n/a
- context_loading_task_type: Cross-module feature
- context_loading_consulted: yes
- context_loading_matched: no — the ADR index, the backlog and the matching ADRs were read; the SPI interfaces were not, as the work so far is planning
- flows_situation: a new task not yet tracked, then an architectural decision
- flows_chosen: the steps of /new-task followed by hand, /record-decision invoked
- flows_matched: no — /new-task was not invoked as a command, /record-decision matched
- haiku_decomposition_used: n/a
- haiku_decomposition_dispatch_count: n/a
- haiku_decomposition_rework_needed: n/a
- adrs_referenced: ADR-097 (marketplace-app)

### Script/command runs
- bash .claude/nav/scripts/generate-adr-index.sh | duration_s=n/a | mode=foreground | result=pass
- bash .claude/nav/scripts/generate-adr-index.sh | duration_s=n/a | mode=foreground | result=pass

### Commands used
- /record-decision | uses=1 | failed=0 | note=wrote the new record from a draft the user had already approved; the index script was blocked once by the hook until the scripts rules were read
