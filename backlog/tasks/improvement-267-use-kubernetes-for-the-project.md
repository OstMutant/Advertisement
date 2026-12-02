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

### Phase 2: Base services (done, 2026-11-26)

Files, all new, in the script-group layout of `scripts/`:
- `scripts/k8s.sh`: thin entry point forwarding to `scripts/k8s/run.sh`.
- `scripts/k8s/run.sh`: deploys the base services and checks them. Acts only on context `kind-advertisement`, namespace `advertisement-dev`. Reads the repo-root `.env`; reads the PostgreSQL image from `POSTGRES_IMAGE` and the SeaweedFS image tag from the SeaweedFS compose file, as the deploy script does, so no tag is copied into a manifest.
  - Creates or updates the Secret `db` (database name, user, password) and the Secret `seaweedfs` (access key, secret key, bucket, generated `s3.json`: admin identity plus anonymous read of the bucket) with `kubectl apply`; no secret value is written into the repository or passed on a command line.
  - Fills the image placeholders and applies the manifests, waits for both pods to be ready and for the bucket Job to complete.
  - Checks: a query through `psql` in the database pod; the bucket is listed by `weed shell`.
- `scripts/k8s/base/postgres.yaml`: StatefulSet `db` (one replica, 1Gi volume claim mounted at `/var/lib/postgresql`, readiness probe `pg_isready`) and a headless Service `db`, port 5432.
- `scripts/k8s/base/seaweedfs.yaml`: StatefulSet `seaweedfs` (one replica, 1Gi volume claim at `/data`, `s3.json` mounted from the Secret, same `weed server` command as the compose file, readiness probe that requires a registered volume server and an answering S3 port) and a headless Service `seaweedfs`, ports 9000, 9333, 19333.
- `scripts/k8s/base/seaweedfs-bucket-job.yaml`: Job that creates the bucket; "already exists" counts as success.
- `scripts/k8s/README.md`, and the new entry point added to `scripts/README.md` and the script list of `.claude/rules/scripts.md`.

Service names match the Compose ones, so the application's `DB_HOST` and `S3_ENDPOINT` need no new values in phase 3. Nothing is published outside the cluster. Resource requests and limits belong to phase 4, the manifest format decision to phase 7.

Check of the phase: `bash scripts/k8s.sh` passes on the cluster and passes again when repeated; the existing containers stay running.

Result (2026-11-26): both runs passed (102 s with the image downloads, then 8 s), the pods were not recreated by the second run, and the existing containers stayed running.

`scripts/k8s/run.sh` creates or starts the cluster and creates the namespace when missing, as `scripts/README.md` requires of every script (2026-11-26). Every one of these branches has run (see below).

Remaining verification (done, 2026-11-26):
1. ShellCheck 0.11.0: `scripts/k8s.sh` clean; `scripts/k8s/run.sh` one info-level SC2016, the single quotes are intended (the variables expand inside the pod); no error-level finding.
2. Markers written: one database row, one bucket file.
3. Pod restart: failed first. The TCP readiness probe marked SeaweedFS ready at 14:25:58 while its master elected a leader at 14:26:11 and the volume server registered at 14:26:12, so a read through S3 timed out; no data was lost. The probe now also requires a registered volume server; after that change three restarts in a row passed with a read right after readiness. Why the leader election takes that long is not established.
4. Stopped node: the script started it (61 s), both markers kept.
5. From nothing: the script created the cluster and the namespace and passed (135 s).
6. Independent documentation review: 10 findings, all applied (2026-11-26): headers and comments of `scripts/k8s/run.sh`, manifest headers, the README, a new `scripts/k8s/base/README.md`; no behaviour changed.

### Phase 3: First deployment (done, 2026-11-26)

Access: the application and the S3 port are published on the host's `127.0.0.1` only, through NodePort Services and `kind` port mappings: application 8091, storage 9091. Port mappings exist only from cluster creation, so the current cluster is deleted once (its data is test data). No background `port-forward` process.

- `scripts/k8s/kind-cluster.yaml` (new): one control-plane node with the two port mappings (node ports 30080 and 30090).
- `scripts/k8s/run.sh`: creates the cluster from that file; stops with instructions when an existing cluster lacks the mappings (it never deletes a cluster itself). Builds the image from the root `Dockerfile` under its own name `advertisement-marketplace-app` (the existing `marketplace-app` image is not touched), tags it with its image id so only a changed image restarts the pod, loads it into the cluster. Creates the Secret `app` (`ADMIN_EMAIL`, `ADMIN_PASSWORD_HASH`), applies the application after the base services, waits for the rollout, checks `/health` on port 8091.
- `scripts/k8s/base/app.yaml` (new): Deployment `app`, one replica, strategy `Recreate`, readiness probe `GET /health`, NodePort Service. Environment variables as the deploy script passes them to its container, including the raised REST write and registration limits and `MARKETPLACE_DEV_TOOLS_ENABLED=true` (the CI end-to-end stack uses it too, the API flow runner tests need it); database and storage values come from the existing Secrets.
- `scripts/k8s/base/seaweedfs.yaml`: a second, NodePort Service `seaweedfs-s3` for the S3 port.
- Headers, the two READMEs under `scripts/k8s/`, `.claude/rules/scripts.md`.

Check of the phase: `bash scripts/k8s.sh` passes from nothing and repeated; then the full Playwright suite passes against the cluster, with `playwright/run.sh` unchanged and its documented environment overrides:
`APP_URL=http://localhost:8091 APP_CONTAINER=advertisement-control-plane DB_PORT=1 bash scripts/playwright.sh e2e --full --ux`.
`APP_CONTAINER` names the cluster node container, which satisfies the runner's "application container is running" check; `DB_PORT=1` matches no container, so the runner skips its database reset and prints a warning. A failing test is first compared with the same test on the Compose stack.

Result (2026-11-26):
- `bash scripts/k8s.sh` passed from a deleted cluster (563 s, image build included) and repeated (186 s, the application pod unchanged).
- Playwright against the cluster: 68 passed, 1 flaky (passed on its retry), 21.6 min. The last CI end-to-end run on the Compose stack (2026-11-24) logged 69 passed in 18.4 min.
- Flaky: `11-api-flow-runner.spec.js:269`, `GET /v3/api-docs` exceeded the 10 s action timeout on the first attempt; the same request took 57-146 ms after the run.
- Cause (2026-11-26, from the application logs): springdoc builds the OpenAPI document on the first request; in the cluster that took 10583 ms, over the timeout. On the Compose stack the same generation took 6131 ms (and 6784 ms in the CI Compose log of 2026-11-23), under it. `springdoc.pre-loading-enabled` (springdoc 3.2.0, default false) generates it at start.
- Comparison under equal conditions (cluster node stopped, `deploy-and-run.sh --reset-only-db --dev-tools`): Compose 69 passed, 18.2 min, against 21.6 min in the cluster. The later cluster run below took 15.5 min, so the 21.6 min is not a constant property of the cluster; why that run was slow is not established.
- Fix step 1 (2026-11-26): `SPRINGDOC_PRELOADINGENABLED=true` in `app.yaml`. A generation runs at start without a request (3918 ms), but the document is cached per locale and the first request without `Accept-Language` generated it again (2.06 s; later ones 0.04 s; `en-US` reuses that entry, `uk` generates its own).
- Fix step 2 (2026-11-26): `en-US,uk` listed; a request without `Accept-Language` still generated one (1.45 s), because the application resolves it to `en` (`spring.web.locale: en`).
- Fix step 3 (2026-11-26): `SPRINGDOC_PRELOADINGLOCALES=en,en-US,uk`. Three generations at start; first requests without the header, with `en-US` and with `uk` answered in 0.02-0.10 s without a new one.
- Playwright against the cluster with the fix: 69 passed, none flaky, 15.5 min.
- A later `scripts/k8s.sh` run rebuilt the image (519 s) although no code had changed; cause not established.
- The two `StorageOrphanWarning` errors in the application log also appear twice in the log of the CI Compose application.
- Observed in the repeated run: sending the build context took 119 s, and `kind load` loaded the unchanged image again.

### Phase 4: Configuration and network (done, 2026-11-26)

Starting state, measured in the cluster (2026-11-26): no pod has requests or limits, so the JVM sizes its heap from the node's memory (`MaxRAMPercentage=50` of about 10 GB); peak memory since start: application 1.41 GiB, SeaweedFS 154 MiB, PostgreSQL 73 MiB. The `prod` profile already reads forwarded headers (`server.forward-headers-strategy: framework`).

Choices (confirmed with the plan):
- Manifest format: Kustomize (built into `kubectl`, v5.8.1 here, plain YAML). Overlays need a format now, so the decision moves from phase 7 to this phase.
- Ingress: an `Ingress` object served by Traefik, installed from plain manifests. The community ingress-nginx controller is retired (no releases or security fixes since March 2026). Gateway API is the alternative; the task asks for an Ingress, and the Ingress API is frozen but not removed.
- Environments: `dev` is deployed and tested; `prod` is rendered and checked by the API server (dry run) and not deployed, because no hosting target exists.

Steps:
1. Overlays: `scripts/k8s/base/` holds what every environment shares (no developer tools, default limits, no node ports); `scripts/k8s/overlays/dev/` adds the test settings and the NodePort access of phase 3; `scripts/k8s/overlays/prod/` holds public `https` URLs under the placeholder host `marketplace.example` and the Ingress, without PostgreSQL and SeaweedFS (both are for verification only). `run.sh` renders with `kubectl kustomize`, then fills the image and region placeholders as today.
2. Configuration and secrets: non-secret application settings move into a ConfigMap generated by Kustomize, so a changed setting replaces the pod; passwords and keys stay in Secrets built from `.env`; a changed Secret replaces the pods that read it (its resource version is written into the pod template).
3. Resources: application memory request and limit 2Gi, CPU request 500m; PostgreSQL 256Mi and 100m; SeaweedFS 512Mi and 100m; Traefik 128Mi and 50m; the bucket Job 128Mi and 50m; no CPU limits (they throttle the JVM). The heap stays at 50% of the memory limit through the existing `JAVA_TOOL_OPTIONS`. The values are corrected by the measurement of step 5.
4. Ingress with TLS: Traefik in its own namespace (the newest 3.7 patch at least two weeks old, checked at implementation); the script creates a self-signed certificate for `localhost` once and keeps it only in a Secret, so the browser warns once. Address: `https://localhost:8443`, a third port mapping, so the cluster is deleted and created again (its test data is lost). `http://localhost:8091` stays for the Playwright suite. Media stays on `http://localhost:9091`.
5. Check: `bash scripts/k8s.sh` passes from a deleted cluster and repeated; the `prod` overlay passes the server dry run; over `https://localhost:8443` the health check answers, the session cookie is `Secure` and redirects keep `https`; the full Playwright suite passes against the cluster; peak memory and restart counts are recorded.
6. Documentation: headers, READMEs, `.claude/rules/scripts.md`; the Kustomize and Traefik decisions recorded through `/record-decision`; an independent documentation review of `scripts/k8s` (also covers the unreviewed phase 3 text).

Not checked by this plan: whether a browser shows media from `http://localhost:9091` on the `https` page; it is checked by the user in their browser.

Progress (2026-11-26):
- Steps 1-4 are written. On the old cluster the script stopped with the missing-port message (that branch had never run); `bash scripts/k8s.sh` then passed from a deleted cluster (454 s). The `prod` overlay passed the server dry run. Heap maximum in the application pod: 1 GiB.
- Over `https://localhost:8443` the health check answers and `/swagger-ui.html` redirects with a relative address.
- Failed: the session cookie over HTTPS has no `Secure` attribute, although the response carries `Strict-Transport-Security`. The Compose application answers the same way to a request with `X-Forwarded-Proto: https`. Likely cause, not yet proven: `forward-headers-strategy: framework` wraps the request in a servlet filter, while Tomcat creates the session cookie from its own request, which stays insecure.
- Proposed fix, awaiting approval: `SERVER_FORWARD_HEADERS_STRATEGY=native` in the base ConfigMap, so Tomcat reads the proxy headers itself; no application change, plain HTTP on 8091 keeps a cookie without `Secure`.
- Remaining after the fix: repeated script run, HTTPS checks, Playwright, measurements, documentation, decision records, review.
- Cookie fix applied (approved) and proven: over `https://localhost:8443` the cookie is `Secure`, over `http://localhost:8091` it is not (a direct request that sends `X-Forwarded-Proto: https` also gets `Secure`); `/swagger-ui.html` redirects with a relative address. Run: 515 s.
- Repeated run with no change: passed in 176 s, no pod replaced.
- Run after touching the Secret `app`: only the application pod was replaced, then the script failed: `curl: (7) Failed to connect to localhost port 8091`, directly after the successful rollout; the application answered `/health` some seconds later. Cause: the HTTP check has no retry (unlike the HTTPS one), while the Service starts routing to a new pod shortly after the rollout reports success. Proposed fix, awaiting approval: one retrying check for both addresses.
- Retry fix applied (approved): after touching the Secret `app` again the script passed (485 s); one refused connection was retried, only the application pod was replaced.
- Playwright against the cluster: 69 passed, none flaky, 20.1 min (earlier cluster runs 15.5 and 21.6 min; the difference is not explained). No pod restarted, no out-of-memory event.
- Memory peaks against limits: application 1.06 GiB of 2 GiB, PostgreSQL 114 MiB of 256 MiB, SeaweedFS 82 MiB of 512 MiB (these three after the suite), Traefik 39 MiB of 128 MiB (after 200 extra HTTPS requests; the suite uses HTTP). The planned values stay.
- The application log has two `StorageOrphanWarning` errors, as in earlier runs.
- Explained: the image is rebuilt after a change with no code in it, because `.dockerignore` leaves `scripts/` and `backlog/` in the build context (`*.md` excludes only files in the root); an unchanged tree kept the `COPY . .` layer cached.
- Independent documentation review of `scripts/k8s` done: 14 documentation findings and 2 behaviour findings.
- Applied (approved): the 14 documentation findings; the HTTPS check now accepts only the certificate of the Secret `app-tls` (`--cacert` instead of `-k`); a request with another certificate is refused (curl exit 60). Left as it is: a failed bucket Job is reported only after 300 s.
- Decisions recorded: ADR-018 and ADR-019 in `scripts/DECISIONS.md`.
- Final `bash scripts/k8s.sh`: passed in 289 s. The browser suite was not repeated after it; since its run only comments, READMEs, decision records and the HTTPS check changed.

### Addition after phase 4: Headlamp, a web interface to the cluster, and usage figures (done, 2026-11-26)

Requested by the user: the cluster is visible in a graphical interface and comes up with the system, from nothing too, with no manual installation.

1. `scripts/k8s/headlamp/headlamp.yaml` (new, with a README): namespace `headlamp`; Deployment with the image `ghcr.io/headlamp-k8s/headlamp:v0.46.0` (released 15 October 2026), 256Mi of memory (request and limit), a 50m CPU request, a readiness probe; no login: the flag that makes every visitor act as the pod's account (`unsafe-use-service-account-token`, its presence in 0.46.0 checked at implementation), and that account bound to `cluster-admin`; NodePort Service.
2. Access: `http://localhost:8466`, published on `127.0.0.1` only by a new port mapping in `kind-cluster.yaml`, so the cluster is deleted and created once more (its test data is lost).
3. `run.sh`: applies Headlamp, waits for it and checks that the address answers.
   - Decision (user, 2026-11-26): no login is acceptable for local use; nothing is decided for a real environment, and Headlamp is in no environment overlay.
   - Accepted risk: anyone who can open the address controls the local cluster, and an open report says a web page in the same browser could reach it through a WebSocket (kubernetes-sigs/headlamp issue 6796, reported, not verified here; its fix is not merged as far as found).
   - `scripts/k8s/metrics-server/metrics-server.yaml` (new, with a README): the upstream manifest of v0.9.1 (released 29 October 2026) with `--kubelet-insecure-tls`, needed because the `kind` kubelet certificate is self-signed (local cluster only); the script applies it and waits until node usage is readable. It gives current CPU and memory usage, no history.
4. Check: from a deleted cluster and repeated; the page answers; through Headlamp the namespaces are listed without a login; usage figures of nodes and pods are readable; memory peak recorded. The browser suite is not repeated, as the application's manifests do not change.
5. Documentation: headers, the group README.

Results (2026-11-26):
- The flag exists in 0.46.0; Headlamp names the cluster `advertisement`.
- The first run from nothing failed at the new check (`clusters/main` answered 404); corrected to the cluster name (approved), and a retried check now prints only its last error.
- From a deleted cluster: passed (462 s). Repeated: passed (107 s), no pod replaced. Namespaces are listed through Headlamp without a login; node and pod usage is readable.
- Memory peaks: Headlamp 47 MiB of 256 MiB; metrics-server 19 MiB, with the upstream request of 200Mi and no limit. No out-of-memory event.
- The browser suite was not repeated; the application's manifests did not change. The Headlamp page was not checked in a browser.

### Phase 5: Application changes the cluster needs (steps 5.1, 5.2 and 5.4 done 2026-11-28; 5.3 moved to improvement-261)

Found in the code (2026-11-27):
- `/health` always answers `ok`; there is no actuator and no metrics library. `application.yml` already says to expose every actuator endpoint, which does nothing only because actuator is absent (improvement-036 has an approved plan for it; its notes about Render no longer apply).
- Graceful shutdown: nothing is configured, but the Spring Boot reference says it is on by default; to be confirmed at implementation.
- State per instance: Vaadin sessions; six users of the in-memory `FailureRateLimiter` (login, registration, feedback, contact reveal, REST login, REST writes); five cron cleanups with no lock; the Open Graph and sitemap caches (stale until expiry, harmless).
- Cleanups run twice: the audit, contact and advertisement ones are single deletes by age; the attachment one deletes rows first and removes only the files of rows it deleted; the user purge selects and then deletes, so a race is not ruled out.
- Ten starters run `SpringLiquibase` at every start; Liquibase takes a database lock.

Quality check of the proposals (2026-11-27), facts behind the changes:
- Spring Boot reference: liveness must not check external systems; a shared external system goes into readiness only after careful consideration, as its outage makes every instance unready; with a separate management port the probes belong on the main port. A custom `SecurityFilterChain` exists, so every actuator rule has to be written, and the `*` exposure in `application.yml` narrowed.
- `UserService.register`, `FeedbackService.save` and `saveComment` are transactional. A shared counter must record a registration failure outside that (already failed) transaction, while a feedback quota belongs inside it. Limiter check and record are two calls today, which the write-limit decision already names as not atomic.
- The attachment cleanup commits its row deletes before it deletes files, so a lock held by a transaction around a cleanup would break that order and hold a connection during storage calls.
- `SettingsPaginationService` refreshes open screens of the same user only inside one instance.
- Vaadin documentation: sticky sessions are the usual start; session replication (Kubernetes Kit, an external session store) is needed to keep sessions on failover and scale-down.
- ShedLock 7.x is tested with Spring Boot 4; Liquibase session-lock extensions were not confirmed for Liquibase 5.

Decisions (accepted by the user, 2026-11-27, with the new starter):
1. Probes and metrics: actuator (health, readiness, metrics part of improvement-036; JSON logs stay there); only listed endpoints exposed, with explicit security rules; probes on the main port (`/livez`, `/readyz`), `GET /health` unchanged; in the cluster a Prometheus endpoint on a management port that no outside route reaches. Liveness checks no external system; the cluster adds the database to readiness by configuration, with a tolerant failure threshold, and phase 6 tests a database outage and load against it. Shutdown: the default graceful stop plus a pre-stop pause and a longer grace period in the manifest.
2. Sessions: sticky sessions at the ingress (phase 6, configuration). Accepted limits: a stopped or scaled-down pod signs its users out; settings changed on one device do not refresh screens open through another pod. Alternative: session replication.
3. Failure counters: one interface in `platform-commons`, in memory by default; a PostgreSQL implementation switched on by a setting, with one atomic statement per count, expired rows removed, the registration failure counted outside the failed transaction without taking a second connection inside it. Alternatives: per instance; Redis.
4. Cleanups: stay in the application, guarded by ShedLock on a database table (no connection held while a job runs, a crashed holder's lock expires), switched on by a setting. Replaces the earlier advisory-lock proposal. Alternatives: advisory locks; CronJobs.
5. Migrations: at every start under the Liquibase lock, with a startup probe long enough that a migrating pod is not killed, and migrations that stay compatible with the previous version (needed for rolling updates). Alternative: one Job and migrations off in the application.

Decisions 3 and 4 need a home for two shared tables and their code: a new starter that owns them, as every starter owns its changelog.

Order of work, each step planned and approved on its own: 5.1 actuator, probes and shutdown; 5.2 cleanups in several instances (the lock of decision 4 was dropped); 5.3 shared failure counters; 5.4 records of the session and migration decisions. Every step: unit and integration tests, the full browser suite on Compose and on the cluster.

#### Step 5.1: actuator, probes and shutdown (done, 2026-11-27)

1. `marketplace-app/pom.xml`: `spring-boot-starter-actuator` and `micrometer-registry-prometheus`, versions from the Spring Boot parent.
2. `application.yml`: exposure `health,metrics` instead of `*`; health details for `ADMIN` only; liveness and readiness groups on, readiness with no external check. `application-prod.yml`: its `health`-only override removed.
3. `SecurityConfig`, ahead of the catch-all: health, `/livez` and `/readyz` public; every other actuator endpoint `ADMIN`; on a separate management port, and only there, the Prometheus endpoint public. `GET /health` unchanged.
4. Cluster configuration: base ConfigMap with management port 8081, exposure `health,metrics,prometheus`, `/livez` and `/readyz` on the main port, readiness `readinessState,db`, Tomcat session metrics. `base/app.yaml`: management container port with no Service; startup probe `/livez` (up to 5 minutes), liveness `/livez`, readiness `/readyz` (6 failures of 5 s before unready); pre-stop pause 5 s and termination grace period 45 s. The script's application check uses `/readyz` and checks that the main port gives no metrics.
5. Playwright spec `12-actuator.spec.js`: an anonymous caller gets no metrics, environment or Prometheus data in any setup; where actuator is on the main port, health shows only the status to everyone and metrics and details to the administrator (skipped with its reason in the cluster).
6. Documentation: `.claude/rules/marketplace-app.md` security bullet, module README dependency line, headers of the changed manifests; the decision recorded through `/record-decision`; improvement-036 updated to what is left (JSON logs).
7. Verification: unit and integration tests; the application redeployed on Compose and on the cluster; full browser suite on both; in the cluster the probes, the Prometheus data on the management port, a graceful stop in the log of a replaced pod, and readiness going down and back while the database pod is stopped.

Results (2026-11-27):
- Unit and integration tests passed (1234 integration tests, no failure); dependency convergence passed.
- Compose: `/health` and `/actuator/health` answer, `/actuator/metrics` is 403 for an anonymous caller, `/actuator/env` and `/actuator/prometheus` give no data; full browser suite 71 passed (21.7 min).
- Cluster: `/livez` and `/readyz` answer on the application port, which gives no actuator data; Prometheus data (JVM, Tomcat sessions, connection pool, requests) on port 8081, where `metrics` is refused and `env` is not exposed; full browser suite 70 passed, 1 skipped as planned (23.5 min).
- A deleted pod logged a graceful shutdown and was gone after 8 s.
- Database stopped: the pod became unready after 32 s and stayed alive, ready again 11 s after the database came back, no application restart. While unready the node port refused connections and the ingress answered 404, not the 503 assumed in the decision.
- Fix after the results (2026-11-27, approved): Prometheus is public only when the management port is set and differs from `server.port`, so no port setting opens it on the application port; `SecurityConfigTest` covers the three cases. Unit tests passed; redeployed to the cluster: metrics on port 8081, none on the application port. The browser suite and the Compose deployment were not repeated after this change.

#### Architecture map update for phases 1-5.1 (done, 2026-11-27)

State: no commit of this task regenerated the map; it lacks the decisions of this task and the cluster folder. A new file shows up by itself, but the order inside a folder is configured, and `INFRASTRUCTURE.md` (rendered inside the map) does not mention the cluster.

1. `docs/architecture/scripts/model/tooling-dirs.sh`: `k8s.sh` in the order of `scripts`, orders for `scripts/k8s` and its subfolders (in the order the script applies them), `12-actuator.spec.js` in the order of `playwright/e2e`.
2. `INFRASTRUCTURE.md`, by the root-document rules: the local cluster in the application startup section, service rows with links (application over HTTP and HTTPS, Headlamp), a quickstart row, the diagram edge.
3. `docs/architecture/data/runtime-notes.md`: the cluster node container among the sibling containers.
4. Regenerate with `bash docs/architecture/scripts/generate-architecture-model.sh` (no flags, as the committed model carries no Sonar, ArchUnit or CI metrics), review the diff, run the freshness check, stage.

Results (2026-11-27): the order configuration, `INFRASTRUCTURE.md` and the runtime notes updated; the map regenerated. It now holds the cluster folders with their file headers, ADR-018 and ADR-019 (scripts), ADR-097 and ADR-098, and the cluster services. After each later step the map has to be regenerated again.

#### Step 5.2: cleanups in several instances (done, 2026-11-27; the planned lock was dropped)

Question raised by the user (2026-11-27): why this and why a new module. Code read again: all five cleanups delete or update by a condition, so a second parallel run finds nothing or repeats a harmless file delete; the user purge removes ids in the same order in every instance. No data harm found (not tested with two instances); the effects are duplicated work and log lines.

Decision (user, 2026-11-27): no lock and no new module; the planned lock and module were not built. `ConcurrentCleanupTest` (integration tests) runs each of the five cleanups twice with the second run overlapping the first one's uncommitted work: 5 of 5 passed, no run failed, expired rows gone, recent ones kept, the expired file deleted once. Decision recorded: ADR-099 in `marketplace-app/DECISIONS.md`. Step 5.2 is done (2026-11-27).

#### Step 5.3: shared failure counters (moved to improvement-261 as its last phase, 2026-12-02)

The decision, the reasoning and the overlaps of the two branches are now in [improvement-261](improvement-261-one-sign-in-system-for-the-site-ui-the-rest-api-and-web-chat-assistants.md), whose branch (`feature/improvement-261-sign-in-server`) reworks sign-in and is where the counters are built. Until then every instance counts on its own, so with two instances a limit is up to twice as high.

#### Step 5.4: records of the session and migration decisions; migrations in a Job (done, 2026-11-28)

Found while preparing: while no production database exists the schema change files are edited in place and databases are recreated (recorded decisions and the plan of improvement-266), so a new instance does not start on a database created before such an edit; the compatibility rule of decision 5 can only start with the first production database.

1. Integration test: two instances run every starter's migration at the same time on an empty database; on a failure stop and report.
2. Two records through `/record-decision` in `marketplace-app` (text shown before writing): sessions stay in one instance with sticky sessions at the ingress; migrations run at every start, as described above.
3. Task file updated, the architecture map regenerated and checked.

Test result (2026-11-27): `ConcurrentMigrationTest` failed in 3 of 5 rounds, all with one cause: two instances create the table `databasechangelog` at the same moment on an empty database and one fails (`duplicate key ... pg_type_typname_nsp_index`), because the Liquibase lock cannot protect the creation of its own tables. Not yet checked: whether the failed instance succeeds when started again, and a concurrent start on an already migrated database. Stopped here as planned; the way to handle it awaits a decision.

Decision (user, 2026-11-27): the migrations get their own step before the application, the highest-quality option; a restart of the failed instance and a lock of the application's own were not chosen.

Plan (2026-11-27, awaiting approval):
1. No application code (found while starting, awaiting approval): Liquibase 5.0.4 itself skips every `SpringLiquibase` when its setting `liquibase.shouldRun` is false (environment variable `LIQUIBASE_SHOULD_RUN`, read in `SpringLiquibase.afterPropertiesSet`), so no property, post-processor or unit test is added; a post-processor would also have branched on a bean's type.
2. Migration run: the same image and settings with `spring.context.exit=onRefresh` (Spring Framework): every bean is created, the migrations run, and the process ends with status 0 before any server, schedule or start-up listener starts; a failed migration ends it with a failure status.
3. Cluster: Job `migrate` with that property and migrations on; the application Deployment gets `LIQUIBASE_SHOULD_RUN=false`. Database, storage and settings of both come from one shared patch, so no variable is written twice. `run.sh` renders the overlay once, applies the settings and the Job, waits for the Job, and applies the application only after it succeeded; a failed Job stops the script with its log and leaves the running application untouched.
4. `ConcurrentMigrationTest` is removed: it showed the failure that this step avoids in the cluster; outside a cluster the application runs as one instance and migrates at start as today.
5. Verification: unit and integration tests; Compose redeploy and the full browser suite (default behaviour); cluster from an empty database: the Job's log shows the change sets, the application's log shows none run, the full browser suite; a repeated script run; a run with a database address the Job cannot reach (temporary, not committed) stops before the application changes.
6. Records through `/record-decision` (texts shown before writing): sessions stay in one instance with sticky sessions at the ingress; migrations as above, with schema files edited in place until the first production database and only compatible new change sets after it. Headers, READMEs, task file, architecture map.

Progress (2026-11-27): the Job, the shared environment patch, the script and the README are written (no application code); `ConcurrentMigrationTest` removed. From an empty database: the Job completed in 31 s with 12 change sets, no server or start-up work; the application logged 11 skipped Liquibase runs and ran none; one administrator; one memory sample of the Job 253 MiB of 1 GiB. The script then failed at the Headlamp check: Headlamp derives the cluster name at its start and fell back to `main` after a restart of the machine, when the cluster API was not yet answering. Proposed fix, awaiting approval: `-in-cluster-context-name` in the Headlamp manifest. Remaining: repeated run, the unreachable-database run, browser suite, records, map.

- Headlamp name fixed (approved). The repeated run then failed in the new check: on an up-to-date database Liquibase logs `Database is up to date` and no `Update command completed successfully`, so the script reported that no migration ran although the Job had checked all 11 change logs. Proposed fix, awaiting approval: require `UPDATE SUMMARY`, which both cases log. The unreachable-database run has not started.
- Fixes approved and verified: with `UPDATE SUMMARY` the repeated run passed (271 s); with a database name the Job cannot resolve, the Job failed after 3 attempts, the script exited 1 (278 s) and the application kept the same pod and deployment generation and answered `/readyz`.
- Quality change (approved): the log check was replaced by `LIQUIBASE_SHOULD_RUN="true"` set on the Job. Deployment passed (254 s); the Job checked 11 change logs, the application skipped 11.
- Browser suite on the cluster: 69 passed, 1 skipped as planned, 1 flaky (11.9 min): `04-provider-profile-flow.spec.js:1129` failed once because the login form did not appear within 5 s after the click, while the page was navigating, and passed on retry. The application log showed no related error. Cause not established.
- The failed test repeated 10 times on the cluster (`--repeat-each 10`, 2 workers): it failed once on its first attempt and passed on retry, so the failure repeats. Stopped as planned; the cause is not established.
- Comparison (approved), the same test 30 times in the cluster: on the state before step 5.4 (commit `cc0d9f41`, from a temporary worktree) 30 passed, 1 flaky; on the current state 29 passed, 2 flaky. All three failures show the page navigating to `/` again while the test acts on it (login form, login button, catalogue query). The failure exists without step 5.4; one run each does not show whether the rates differ, and the cause is not established.

#### The unstable system clock (solved 2026-11-28) and the end of step 5.4

Browser test investigation (`04-provider-profile-flow.spec.js:1129`, "non-privileged non-owner sees no Edit button"):
- Full suite on the cluster: 1 flaky. Repeated 10 times: 1 flaky. Repeated 30 times: 1 flaky on the state before step 5.4 (commit `cc0d9f41`) and 2 on the current state, one of them in the setup test; so the failure does not come from step 5.4.
- Browser traces of the two failures of the last run: right after a page load the server answered a framework request with `sessionExpired`, so the page reloaded while the test acted on it. In one of them the request before it answered "Internal error"; the application log has the matching `NullPointerException` in Vaadin `MetadataWriter.createMetadata` (`UI.getSession()` is null).
- The system clock of the Docker virtual machine steps. Measured in the working container: in 100 s, four jumps of 2.7 s forward (about every 33 s) and one of 9066 s back followed by 9069 s forward. A browser trace also holds a request stamped 20:44 among requests of 22:05. No running container has a time service. The time on the host laptop had been wrong the day before.
- Likely chain, not yet proven for these failures: a large step makes a new session look idle for hours, the server expires it, the page reloads.
- No change to the code or the tests: a work-around there would hide the cause.

Clock check used (run in the working container; a stable clock reports no step):
```bash
python3 -I -c 'import time
p = time.time() - time.monotonic(); end = time.monotonic() + 100; steps = []
while time.monotonic() < end:
    time.sleep(0.2); o = time.time() - time.monotonic()
    if abs(o - p) > 0.3: steps.append((time.strftime("%H:%M:%S", time.gmtime()), round(o - p, 3)))
    p = o
print(len(steps), steps)'
```

Solved (2026-11-28): after the host time was synchronised and the laptop restarted, 100 s measurements before and after the test showed no clock step, the test passed 30 of 30 without a retry (31 with the setup test), and the application logged no error. `bash scripts/k8s.sh` passed first (259 s) and restored the cluster access. The cause is taken as confirmed; steps 3 to 5 below remain.

Done on the host (user): synchronised the Windows time (`w32tm`, run as administrator) and restarted the laptop. If the clock steps again: look for another time synchronisation program.

Step 5.4 closed (2026-11-28): the lock check and the documentation review are above; ADR-100 and ADR-101 written to `marketplace-app/DECISIONS.md`. Their numbers can collide with the branch of improvement-261, see step 5.3. Phase 5 is done except step 5.3, which waits for improvement-261. Next, as agreed: code review, security review and documentation sync over the whole task before phase 6, each planned and approved on its own.

#### Reviews of the whole task before phase 6 (2026-11-28): findings, nothing fixed yet

`/code-review feature/backlog-work...HEAD` (high effort, no verification pass), `/security-review` (narrowed to this task's commits; one finding, verified by a second agent) and `/deep-review task improvement-267` (medium; no high-confidence finding, 5 confirmed medium).

| Id | Source | Finding |
|---|---|---|
| S1 | security | Headlamp without a login: confirmed in its 0.46.0 source (no Host check in the pod, the pod's `cluster-admin` token used for every request, `/wsMultiplexer` accepts any origin). Certain for any pod of the cluster and for pages served from this machine's loopback addresses; a public web page needs a browser without Local Network Access protection or the user's permission. Verifier confidence 7 of 10, below the command's threshold of 8 |
| C1 | code | `run.sh`: the check that the application port gives no metrics can pass while they are exposed (`grep -q` closes the pipe, `pipefail` reads it as no match); the usage-figures loop uses the same pattern |
| C2 | code | `run.sh`: a migration Job still running when the wait times out is deleted anyway |
| C3 | code | `docker-clean.sh` leaves the cluster node running, as it has no project label |
| C4 | code | outside the cluster, behind an HTTPS proxy, the `prod` session cookie has no `Secure` (existed before this task) |
| D1 | design | a third hand-written copy of the SeaweedFS identities document in `scripts/k8s/run.sh`; the recorded decision accepts two |
| D2 | rules | `scripts/k8s/README.md` repeats lock facts of the migration Job's header |
| D3 | rules | `ConcurrentCleanupTest` is missing from the integration-tests README table |
| D4 | rules | improvement-036 and its `BACKLOG.md` rows still describe the delivered actuator work as to be done |

##### Fix plan for the review findings (planned 2026-11-28, awaiting approval)

Decisions (user, 2026-11-28): all nine are fixed in this task, S1 and C4 included, after the effect on runs without Kubernetes was checked.

1. S1: Headlamp loses the no-login flag; its pod account gets no rights; a separate account `headlamp-admin` bound to `cluster-admin` and a token Secret for it are used to sign in; `run.sh` writes the token to `private/headlamp-token.txt` (owner-only, never printed, passed to `curl` through a file) and checks that the namespaces are refused without it and listed with it.
2. C1: `run.sh` saves a response to a file before searching it, in the application-port metrics check and in the usage-figures loop.
3. C2: `await_migrations` tells a timeout apart; the script stops on it and deletes only a Job that completed or failed.
4. C3: `scripts/docker-clean.sh` removes the cluster node container and its volume only under `--data`, listed and confirmed like the other data scopes; without a cluster nothing changes.
5. C4: `application-prod.yml` sets `server.forward-headers-strategy: native`; the override in the cluster configuration is removed; `09-rest-api-swagger.spec.js` gets a test (the session cookie is `Secure` for a forwarded `https` request and not without the header); ADR-027 and ADR-019 changed through `/record-decision`; the rules file bullet and `INFRASTRUCTURE.md` name the two limits (a proxy with a public address needs `server.tomcat.remoteip.internal-proxies`; the `Forwarded` header is not read).
6. D1: the shell text that writes the SeaweedFS `s3.json` moves unchanged in behaviour into `scripts/utils/`, used by `deploy-and-run` inside the container and by `run.sh` locally; the copy in the Compose file stays, as the recorded decision allows; ADR-016 (scripts) updated to the new place.
7. D2: the lock facts that the migration Job's header states leave `scripts/k8s/README.md`.
8. D3: `ConcurrentCleanupTest` added to the integration-tests README table.
9. D4: improvement-036 keeps only the remaining JSON-logging work (priority, status, plan) and its `BACKLOG.md` rows say so.

Verification, in this order: unit and integration tests; before the change the `s3.json` of the running Compose storage is saved, then `deploy-and-run.sh --restart-infra --reset-only-db --dev-tools` and the new file compared byte for byte; full browser suite on Compose; `docker-clean.sh --dry-run --data` and `--dry-run --all` (nothing removed); `bash scripts/k8s.sh` and a repeated run, the Headlamp checks, a run started while a migration waits for the lock with a temporary short wait limit (the script stops and keeps the Job), full browser suite on the cluster. Then `/sync-docs task improvement-267`, the architecture map regenerated and checked. Commit only on request.

Fix verification, runs without Kubernetes (2026-11-28): the nine fixes are written and staged. Unit and integration tests passed (1239 integration tests). `deploy-and-run.sh --restart-infra --reset-only-db --dev-tools` passed and the storage container's `s3.json` is byte for byte the one saved before the change. The Compose application sets a `Secure` session cookie for a forwarded `https` request and none without the header. `docker-clean.sh --dry-run`: the cluster node is kept without `--data`, planned for removal with its volume with `--data` and `--all`; nothing was removed. Browser suite on Compose: 68 passed, 4 flaky (12.9 min). The system clock steps again (in 100 s: 4529 s back and 4532 s forward, then 2.7 s and 0.7 s), the cause confirmed earlier today, so the run does not count; the two application errors are the known `StorageOrphanWarning`. Not yet run: the cluster checks, the browser suite on the cluster, a repeated Compose suite with a stable clock.

System clock, further findings (2026-11-28): the Windows event log shows the time taken from the hardware clock after each resume from sleep (S3 is the only sleep state of the laptop), with that clock wrong by minutes to hours; the manual resynchronisation corrected almost two hours. The user disabled sleep and will live with the faulty clock (BIOS update or clock battery not done). Disabling sleep did not end the steps: during the cluster browser suite the Docker machine's clock jumped 2720 s back and forth again.

Repeated verification (2026-11-28). Compose: 72 passed, no clock step, no application error besides the known one. Cluster: two deployments passed; Headlamp refuses the namespaces without a token (403) and lists them with it, the token file is owner-only, ignored by git and absent from the logs; a migration outlasting a temporary 60 s wait left its Job running, the next run stopped with "was left to run" and kept the same Job, the application unchanged; after the lock release the deployment passed. Cluster browser suite: 69 passed, 1 skipped, 2 failed (`05-marketplace-advertisement-flow.spec.js:131` and `:405`), both before the first clock step of the run, so the clock does not explain them; the first screenshot shows the city list still open over the control to be clicked. Cause not yet found.

At that point the existing cluster still had the earlier ClusterRoleBinding `headlamp` (applying a manifest does not remove it; a new cluster does not get it; the branch was never pushed).

Two cluster test failures explained (2026-11-28). The earlier ClusterRoleBinding `headlamp` was deleted once: the pod account may no longer list pods, sign-in with the token answers 200 and 403 without it. `05-marketplace-advertisement-flow` run three times on the cluster failed the same two tests (`:131`, `:405`) each time, with no clock step; the same spec on the state of the last commit, deployed to the cluster (web interface left as it was), failed the same two tests, so the fixes did not cause them. Cause: `selectCityInAdForm` (`playwright/e2e/_flows/city.flow.js`) presses ArrowDown and Enter right after typing; both traces show the filtered list arriving about 0.5 s after the typing, later than the Enter, so the list stays open over the next control. The cluster database is never reset and holds 154 cities, more than the list's page of 50, so the server filters with that delay; the reset Compose database holds 24 and the client filters at once. The current state was deployed again afterwards.

City selection fixed in the browser tests (done, 2026-11-28): `selectCityInAdForm` clicks the suggestion with exactly the typed name. Full browser suite on the cluster: 71 passed, 1 skipped, no application error (log read after the access entry was restored; Docker had restarted just before the run, which removed it). Full browser suite on a fresh Compose stack: 72 passed, no application error besides the known one. The clock watcher counted 98 steps of up to a minute during these two runs; both suites passed in spite of them. All nine fixes are verified. Left: `/sync-docs task improvement-267`, the architecture map regenerated and checked.

##### Documentation sync corrections (done 2026-11-29)

Records, changed through `/record-decision change` (each gets `Changed` and a `History` line):

- ADR-027 (marketplace-app), new Decision text: "`application-prod.yml` sets `server.forward-headers-strategy: native`: Tomcat takes the client address and the scheme from the `X-Forwarded-*` headers only when the request comes from an internal address, so the registration limiter sees the real client and an HTTPS request gets a `Secure` session cookie. A proxy with a public address needs `server.tomcat.remoteip.internal-proxies`, and the `Forwarded` header is not read. That the proxy in front sends these headers is an assumption that cannot be verified from this development environment." History: was `framework` (Spring's `ForwardedHeaderFilter`); now `native`; reason: with `framework` the session cookie of an HTTPS request had no `Secure` attribute, and the headers were taken from any client.
- ADR-019 (scripts): the sentence about the cluster configuration and the unchanged application default becomes "Tomcat reads the proxy headers there (`server.forward-headers-strategy: native`, set by the application's `prod` profile), because with `framework` the session cookie of an HTTPS request had no `Secure` attribute." History: was set by the cluster configuration only; now by the `prod` profile.
- ADR-016 (scripts): the `s3.json` identities are written at container start by `scripts/utils/seaweedfs-s3-config.sh`, shared by the deploy script (its text runs in front of the container command) and the cluster script; the Compose file keeps its own copy, as a host-path bind mount does not work here. History: was two inline copies in the deploy paths; now one shared writer plus the Compose copy.

Documents and headers:

- improvement-142 task: `framework` to `native` in its security paragraph.
- `scripts/k8s/README.md` flow: an earlier migration Job still running after the wait stops the script.
- Headers: `application.yml` gets one; `application-prod.yml` description names the bootstrap administrator; `Dockerfile.claude` loses the `Returns` field; `city.flow.js` `Input` names its real importers; per-function blocks for `write_s3_config` and the five functions of `tooling-dirs.sh` called from other files.
- Then the ADR index and the architecture map regenerated and checked.

Audit findings not applied: four `pom.xml` comments (the lines explain themselves and the change did not touch them); "`PROJECT_LABEL` is not in `.env`" (it is); the deploy script's `Description` (the standard allows the longer form); the `ConcurrentCleanupTest` README row (accurate).

Found, outside this change: multi-line comment blocks above the settings in `tooling-dirs.sh`; `runCreateCityFlow` in `city.flow.js` is exported and used nowhere else.

Applied as listed; the ADR index and the architecture map were regenerated and the map check reports them up to date. The two findings outside this change are entries 50 and 51 of improvement-133. The edits after the last test runs are comments, headers and documents only. The nine review fixes and the browser-test fix are done and verified; nothing is committed.

### Headlamp without a sign-in again (done, 2026-11-29)

Decision (user, 2026-11-29): locally nothing is typed or clicked to open Headlamp; the token sign-in of review finding S1 is withdrawn, and so is the proposed sign-in helper. Nothing is decided for a real environment.

1. `headlamp.yaml`: back to the no-login flag, the pod account bound to `cluster-admin`; the account `headlamp-admin`, its Secret and binding removed, in the cluster too.
2. New: a NetworkPolicy that lets no pod of the cluster reach Headlamp, so only the published local port does; first checked that the cluster enforces it and that the page still answers.
3. `run.sh`: no token file; it checks that the namespaces are listed without a sign-in and that a pod cannot reach Headlamp; `private/headlamp-token.txt` is deleted.
4. Headers, `INFRASTRUCTURE.md`, the web-interface README; the accepted risk written there: a web page open in the same browser may reach the address (not verified here).
5. Check: two deployments, the page opened without a sign-in, a request from a pod refused.

Done as listed, with one addition requested by the user: the pod network in the rule is not written into the manifest; the script reads it from the cluster and fills it in, so another machine needs no change. The Service keeps the caller's address (`externalTrafficPolicy: Local`), which the rule needs. The objects of the token sign-in were removed from the cluster and the token file deleted. Verified: two deployments passed; the page and the namespaces answer from the host without a sign-in; a pod is refused through the Service, the pod address and the node port; with the rule removed the same probe reaches the page, so the script check can fail. The scripts and manifests were checked only by these runs; the browser suite was not repeated, as the application did not change.

### Phase 6: Replicas and reliability (steps 6.1-6.5 done)

Found (2026-11-29):
- The node has 4 CPUs and 9.7Gi allocatable memory; 2.7Gi is used now, one application pod uses 1.5Gi of its 2Gi.
- Port 8091 is a node port of the Service `app`, so it passes the ingress by; with two pods a browser session would jump between them.
- The MCP server runs with `protocol: STREAMABLE`, which keeps a session in one instance's memory; a command-line client keeps no cookie. The 71 `@McpTool` methods use no session object.
- Failure counters stay per instance until step 5.3, so with N pods every limit is up to N times higher.

Steps, each planned and approved on its own:
- 6.1 two replicas with sticky sessions, and an MCP endpoint that works with them.
- 6.2 pod restart and rolling update.
- 6.3 database and storage unavailable; the answer while no pod is ready (404 or 503).
- 6.4 PodDisruptionBudget and HorizontalPodAutoscaler by CPU.
- 6.5 load measured against one and several replicas; scaling by sessions is decided here, as it needs more cluster components.

#### Step 6.1: two replicas and sticky sessions

1. Both local ports go through the ingress: Traefik gets a plain-HTTP entry point and takes node port 30080 (host port 8091, so the cluster is not created again); the Service `app` becomes cluster-internal; the dev overlay routes the plain-HTTP entry point to the application with a second Ingress, and the HTTPS one is bound to the HTTPS entry point.
2. Sticky cookie on the Service `app` through the Traefik annotations: HttpOnly, SameSite Lax, Secure in the base; the dev overlay turns Secure off for plain HTTP.
3. Replicas: 2 in the dev overlay only; base and production-like overlay stay at 1 until the failure counters are shared (step 5.3).
4. MCP in the cluster runs stateless (`SPRING_AI_MCP_SERVER_PROTOCOL=STATELESS` in the base settings; outside the cluster unchanged). First checked: that every tool is registered and answers in this mode; if it needs code changes, the step stops and the plan comes back.
5. Browser test of the forwarded `https` header: the ingress replaces a client's header, so the test is skipped with its reason behind the ingress, and the script checks the `Secure` session cookie on port 8443 instead.
6. Script checks: both pods ready; requests with one sticky cookie reach one pod; requests without it reach both; MCP calls succeed one after another without a cookie.
7. Tests: an MCP end-to-end test in stateless mode; unit and integration tests; the full browser suite on the cluster and on Compose.
8. Documentation: headers, the group README, ADR-100 open goal marked done and ADR-019 if its text changes, through `/record-decision`; the MCP mode recorded.

Step 6.1, first full run (2026-11-29): unit and integration tests passed (1249, both MCP server modes; the origin test first failed as it expected a session in the stateless mode, corrected). Two cluster deployments passed with two pods: new users spread over both and stay on one, MCP answers without a session, the session cookie over HTTPS is Secure; the pods use 1.3-1.6Gi each; no restart, no application error. Cluster browser suite: 64 passed, 2 skipped, 3 flaky, 3 failed (27.6 min). Compose browser suite: 72 passed (18.8 min). Both runs had clock steps (up to 2240 s, then 925 s): the traces of `03:184` and `03:656` show the session closed right after a forward step, every request of those tests on one pod; `04:955` and `05:405` passed on retry and are not explained. Both tests of `11-api-flow-runner` failed twice: the MCP collection (`docs/api-collections/postman/marketplace-mcp.postman_collection.json`, step `initialize`) requires a session id, which the stateless mode does not give (not yet confirmed by a rerun).

Fix plan (approved and done, 2026-11-29): the collection requires a session id only when the server gives one; the API collections README and the page client test cover the case; then the MCP page, `11-api-flow-runner`, the other failed tests and the whole browser suite on the cluster with a stable clock.

Clock, findings (2026-11-29): the Docker virtual machine takes the Windows time through Hyper-V and something sets it back about every 32 s (1226 backward jumps in 11 hours in the kernel log), so a wrong Windows time makes it alternate; the Windows time service was found stopped and was started by the user.

Step 6.1, after the collection fix (2026-11-29; fix done): the MCP collection passed on the cluster (156 of 156 steps) and on Compose (155 passed, 1 skipped), its page client tests 7 of 7, `11-api-flow-runner` 7 passed in both. With no clock step, the earlier failed tests passed on the cluster with two pods: `03` three times over, `04:955` five times, the `05` selection once. The full cluster suite does not count: from 10:56 UTC Windows was 2091 s behind (34 large steps in the run); 64 passed, 2 skipped, 3 flaky, 3 failed (`05:256`, `05:664`, `07:42`); one application error, the known `NullPointerException` of a session closed under a request, at 10:57:25. Left: one full cluster suite with a stable clock.

Step 6.1, repeated deployment (2026-11-29, clock stable: no step in 100 s): `bash scripts/k8s.sh` stopped with "does not spread new users over two pods"; both pods were ready and 10 new users spread 5 and 5 shortly after. Plan (approved 2026-11-29): reproduce right after a rollout restart and read the Traefik log; if the ingress is confirmed to see the second pod late, `require_sticky_instances` repeats cookie-less requests for up to 60 s until two pods appear, then fails as before; then the deployment, the clock check and the full cluster browser suite. If not confirmed, stop and report.

Step 6.1, full cluster suite with a stable clock (done, 2026-11-29): the late second pod was confirmed (after a rollout restart one 404, then one pod only for about 2.4 s, then both); `require_sticky_instances` now waits up to 60 s for two pods, and `bash scripts/k8s.sh` passed. Full browser suite on the cluster with two pods: 70 passed, 2 skipped, none failed or flaky (18.3 min). Clock: no step in 100 s before the deployment and after the suite (not watched during the run). Application errors in the pod logs for the run: two, both the known `StorageOrphanWarning`. This closes the one verification left above.

Step 6.1, documentation plan (item 8; planned 2026-11-29, awaiting approval):
1. `/record-decision change` ADR-100: "Open goal: the ingress setting." becomes "Goal done 2026-11-29: the ingress setting."
2. `/record-decision new` in `marketplace-app`: the MCP server runs without sessions in a cluster (draft shown before writing). ADR-019 stays: its text still holds.
3. `/sync-docs` over the uncommitted changes: headers and the READMEs of `scripts/k8s/`; the ADR index and the architecture map regenerated and checked.

Step 6.1, `/sync-docs` corrections (found 2026-11-29, awaiting approval): `scripts/k8s/ingress/README.md` (plain HTTP too), `marketplace-mcp/README.md` (the tool-list check is in `AbstractMcpEndToEndTest`), `docs/api-collections/postman/README.md` (no session id from a server without sessions, three places), `scripts/k8s/run.sh` (port of Headlamp only, Jobs replaced on every run, `require_stateless_mcp` comment without "over both pods"). Rejected agent findings: the order of checks in the script description (none is claimed), "Tomcat session metrics" (the setting's purpose). Then the architecture map regenerated and checked.

Step 6.1, documentation (item 8; done 2026-11-29): ADR-100 goal marked done, ADR-102 written, ADR-019 unchanged; the `/sync-docs` corrections above applied; the ADR index and the architecture map regenerated, the map check reports them up to date. `generate-adr-index.sh` orders rows by the shell's locale, so the index was generated with `LC_ALL=C` (script not changed). The header and comment edits in `run.sh` were checked for syntax only. Nothing is committed.

Architecture map, services by way of running (planned 2026-11-29, awaiting approval): the "Local Services" table of `INFRASTRUCTURE.md` is split into "Docker" and "Kubernetes cluster" subsections; the cluster one gains Swagger UI, both flow runner pages and the S3 port (a row without a card); `services_json` records the subsection as the group and the Tooling & Pipelines page draws one headed card grid per group. The SeaweedFS master UI is not published by the cluster and is left out.

Addition to that plan (2026-11-29, awaiting approval): the SeaweedFS master UI of the cluster is published through the ingress by a host rule `s3-admin.localhost` on port 8091 (dev overlay only), so no new node port and no cluster re-creation. Dagu in the cluster is not planned: the runner needs a Docker daemon, which a cluster pod does not have.

Architecture map services and the storage master UI (done, 2026-11-29): both plans above applied; Dagu stays in Docker. Verified: `bash scripts/k8s.sh` passed, `http://s3-admin.localhost:8091/` answers 200, the page lint has no errors, the screenshot script passed and the page shows the two groups, the map check reports it up to date. The browser test suite was not repeated. Not committed.

Fix plan for the second deep review (2026-11-29, five medium findings; awaiting approval):
1. One `.env` reader: new `scripts/utils/env-file.sh` (`read_env_value <key>`: first value, no trailing CR, no surrounding single quotes, empty when the key or file is missing; `load_env_defaults`: every key into `ENV_<key>` through it). Used by `scripts/utils/project-label.sh`, `scripts/k8s/run.sh` (`env_value` keeps its failure on empty), `scripts/deploy-and-run/run.sh`, `scripts/deploy-and-run/reset.sh`, `playwright/run.sh`.
2. `scripts/k8s/run.sh` emits the agentic result block: `SECONDS=0` first, the current step recorded at each heading, one EXIT trap that removes the temporary folder and emits success or error (category `validation` before the cluster step, `transient` after).
3. One bucket creation: new POSIX `scripts/utils/seaweedfs-bucket.sh` (`create_seaweedfs_bucket <master>`), used by the deploy script (text in front of the container command) and by the cluster Job (a ConfigMap made by the script, without CR, mounted into the Job); the Compose copy stays, ADR-016 (scripts) changed to say so through `/record-decision`.
4. `scripts/k8s/headlamp/README.md`: the login and access sentence goes; "for local use only" and the accepted risk stay.
5. Task file: every script-run line holds one run; an unknown value is `n/a`.
Verification: syntax checks; the old and new readers give the same value for every `.env` key except the quoted one (values not printed); `deploy-and-run.sh --restart-infra --reset-only-db --dev-tools`; full browser suite on Compose; `scripts/k8s.sh` (success block, and an error block with an argument passed); full browser suite on the cluster; headers, ADR index and architecture map updated and checked. No commit.

Fix plan for the second deep review, applied 2026-11-29: items 1-5 done, ADR-016 (scripts) changed on 2026-11-30. Verified: the old and new `.env` readers give the same value for all 16 keys (the quoted one differs from the former plain readers, as intended); the Docker deployment passed and created the bucket; browser suite on Compose 72 passed; the cluster deployment passed with a success block, an extra argument gave an error block, the bucket Job accepted the existing bucket; browser suite on the cluster 70 passed, 2 skipped; in both suites the only application errors were the two known `StorageOrphanWarning`; no clock step in 100 s before the Compose suite and after the cluster suite.

Local CI (2026-11-30): the first run failed: `shellcheck` found no shell directive in the two POSIX helpers (fixed by `# shellcheck shell=sh`), and `unit` and `integration` ended with exit 125 after 37 minutes while the machine had almost no free memory and the cluster was running beside the run (cause likely, not proven); the run was cut off by a Docker restart. The second run, with the cluster stopped (`ci-20261130T104557Z-533-113124734`), succeeded in every step: unit and integration (1249) with no failure, browser suite 72 passed, API flows with no failure, Sonar quality gate passed, lint, shellcheck, ArchUnit metrics and docs.

Memory plan (2026-11-30, awaiting approval): the Docker machine has 9.7 GiB; measured idle use: cluster 3.6 GiB, SonarQube 1.9 GiB, the CI application left running 1 GiB. 1. `scripts/ci/dagu/ci.yaml`: at most 2 steps at once (`max_active_steps: 2`). 2. `teardown_e2e_after` defaults to true. 3. SonarQube is not started with Docker (`restart: "no"`); the sonar script starts it, and the CI stops it after the sonar step when that run started it. 4. Verification: a full CI run with the cluster and the Compose application running, memory sampled every 15 s, peak per container reported.

Memory settings, verified (2026-11-30): the first run with them failed `e2e` (exit 143): `lint`, now starting during the tests, ran the Playwright runner, which killed every Playwright process in the shared container; the kill moved to test runs only. The second full run (`ci-20261130T113023Z-4516-138706874`) with the cluster and the Compose application running succeeded in every step in 19.7 min: browser suite 72, integration 1249, Sonar gate passed; lowest free memory 1721 MB, highest swap use 638 MB; the CI stacks were removed and the Sonar server stopped at the end. Decision recorded in `scripts/ci` (2026-11-30).

#### Step 6.2: pod restart and rolling update (done, 2026-11-30)

Found: the Deployment replaces pods with `Recreate`, so every update stops both pods before a new one starts.

1. `scripts/k8s/overlays/dev/access.yaml`: strategy `RollingUpdate` with `maxSurge: 0`, `maxUnavailable: 1`: one pod is replaced at a time, the other serves, and no extra pod needs memory. The base and the production-like overlay keep `Recreate` with their one replica.
2. Headers of the changed files.
3. Measured with requests every 0.2 s through the ingress, each failed request counted: a rollout restart; one pod deleted; a changed setting deployed by `bash scripts/k8s.sh`. A user held to the replaced pod must reach the other one. A failed request stops the step for its cause to be reported.
4. Full browser suite on the cluster after the deployment.
5. Decision record (text shown before writing): pods are replaced one at a time; accepted: the users of a replaced pod sign in again, and old and new versions run side by side, so a schema change must suit both once a production database exists.

Step 6.2, measured (2026-11-30): with one pod replaced at a time, new users lost no request, but a user held to the replaced pod got 502 and a 10 s timeout (10 of 238 on a rollout restart, 4 of 232 on a pod deletion). Cause, observed: a terminating pod stays `serving=True` in the EndpointSlice, also after the application stopped accepting requests, and Traefik keeps sticky users on a serving pod. Experiment (temporary readiness probe, undone): a pod marked not ready lost its held user to the other pod after about 1.2 s, and deleting it then failed no request.

Step 6.2, fix plan (chosen: not ready first, then stop; awaiting approval):
1. `marketplace-app`: a health indicator `drain` that reports out of service while a marker file exists; the file's path is a setting, empty by default (never out of service). Unit test.
2. Cluster base: readiness group `readinessState,db,drain`, the setting, `preStop` that creates the file and waits 40 s (more than 6 failed checks 5 s apart), `terminationGracePeriodSeconds` raised to 80. The readiness thresholds stay.
3. Verification: unit and integration tests; `bash scripts/k8s.sh`; the three measurements with no failed request; the full browser suite on the cluster and on Compose.
4. Headers, rules file, decision record (text shown before writing).

Step 6.2, fix applied and verified (2026-11-30): unit and integration tests passed (1249 integration tests, the new test 3 of 3). With requests every 0.2 s on `/health` and `/`, new users and users held to each pod: no failed request on a rollout restart, a pod deletion and a changed setting deployed by the script; held users moved to the other pod. (A first measurement asked held users for `/readyz`, which answers 503 while draining by design, so it showed nothing.) One deployment with a changed setting stopped because the migration Job did not complete; its log was overwritten, the repeat passed, the cause is not known. Browser suite: cluster 69 passed, 2 skipped, 1 flaky (`04-provider-profile-flow.spec.js:236`, passed on retry, not examined); Compose 72 passed; application errors only the two known `StorageOrphanWarning`. Decision recorded in `marketplace-app` (2026-11-30).

Step 6.2, category picker of the browser tests (2026-11-30): the old helper scrolled the list without waiting for later pages, so `04-provider-profile-flow.spec.js:236` failed with 768 categories (7 failures in 10 runs, also on the state before step 6.2). The helper now types the label and clicks the exact suggestion, and removes a selected item with its chip button: that test then passed 10 of 10 on the cluster (one retried), `05:405` passes. Full suites after it: Compose 66 passed, 1 failed, 5 flaky, and cluster 52 passed, 8 failed, 9 flaky, with `OutOfMemoryError` in both pods; Compose again with the cluster stopped 68 passed, 1 failed, 3 flaky, with 4 clock steps in 100 s before it. Whether the helper plays a part in these failures is not established. Not committed.

#### Step 6.3: database and storage unavailable (done, 2026-12-01)

Found in the code and manifests (not yet measured):
- `/readyz` includes the database and `/livez` no external system, so a database outage should take every pod out of the Service without a restart; the storage is checked by no health component.
- No ready pod: the ingress answers 404 (seen 2026-11-26), which reads as a missing page.
- The S3 client sets no timeout of its own, so the SDK defaults decide how long an upload waits for an absent storage.
- Database connections wait for the pool's default time; not set in the project.

Part A, measurement on the local cluster, no file changes. Each case: requests every second to `/`, `/health`, a REST list and MCP through the ingress, pod states and restarts, application log errors, an already open signed-in browser page, and the time to recover. The service is switched off by scaling its StatefulSet to 0 and back; its volume and data stay.
1. Database off for about 3 minutes.
2. Storage off: open a page with photos, upload a photo, save an advertisement with it; look for rows or files left behind.
3. A pod deleted while the database is off (start without a database), and one while the storage is off.

Part A, measured (2026-12-01, two pods; probes every second through the ingress and one signed-in browser):

| Case | Observed |
|---|---|
| Database off | pods not ready after about 30 s, no restart of a running pod; before that a REST read answers 500 after 30 s, an MCP call a tool error after 30 s or a client timeout at 40 s, a save in the open page fails after 32 s with "Save error: Could not open JDBC Connection for transaction" |
| No ready pod | every address answers 404 with the text "404 page not found"; an open page keeps its loading bar and says nothing about the connection |
| Database on again | answers return within 2-7 s; the signed-in session survived a 100 s outage |
| Storage off | readiness and all probes stay 200 (284 of 284 each); photos do not load from the storage address; an upload fails after 5 s with "Failed to upload file. Please try again."; a save without a new photo works |
| Save with a staged photo, storage off | fails after 2 s, shows the internal storage address and the SDK text to the user; the text change and the attachment row are not written; the same save works once the storage is back |
| Pod started, storage off | starts and gets ready in about 30 s |
| Pod started, database off | the application does not start and the pod restarts in a growing back-off (5 restarts in 6 minutes); the other pod stays running; after the database is back the service answers in 7 s, the restarting pod is ready after about 80 s |

Not checked: whether a staged file of the failed save stays in the storage until the cleanup.

Part B (chosen by the user 2026-12-01: items 1 and 2, item 4 investigated; quality first).

Item 4, investigated (2026-12-01; failures faked in the browser against the Compose application: 404, 503, refused connection, all three alike):
- The framework's indicator says "Connection lost, trying to reconnect..." for 2 s and then shrinks to the thin striped bar; the bar is what the 6.3 screenshot showed.
- After the server answered again, the one retried request succeeded but the state stayed "reconnecting" for 60 s; the next click set it back to connected.
- Possible change, not planned yet: keep the message visible while reconnecting, translated.

Plan for items 1 and 2 (awaiting approval):
1. 503 instead of 404: `scripts/k8s/ingress/traefik.yaml` gets `--providers.kubernetesingress.allowemptyservices=true`; header updated. Check: `bash scripts/k8s.sh`; database off, pods not ready: both ports answer 503; database on again: 200.
2. No technical text reaches a user (found: 12 calls in `marketplace-app` pass an exception's message to a notification):
   - `NotificationService` offers no way to show free text: `error(I18nKey)` without arguments, `validationFailed(I18nKey, ConstraintViolationException)`, and `failure(I18nKey fallback, Exception)`, which shows the translated reason of a known refusal (stale write, last administrator, taxon deleted or not deleted, item not awaiting moderation) and the fallback otherwise; `error(String)` is removed.
   - Every catch that showed a message logs the exception and calls `failure` or `validationFailed`; `AbstractEntityOverlay` logs a failed save (today it logs nothing) and handles a validation error apart.
   - `SaveConfig` keys become required; the settings section gets its own, so no branch falls back to the exception text.
   - Error texts lose `{0}` and say what to do, in English and Ukrainian; new keys for the refusals that have none.
3. Tests: unit tests of `NotificationService` (each refusal, the fallback, validation) and of a failed save (logged, translated text, no exception text); existing view tests adjusted; unit and integration tests; lint; full browser suite on Compose and on the cluster; the 6.3 storage and database cases repeated for the messages.
4. Records: rules file of `marketplace-app` states the rule; a decision record only if the text is approved (draft shown first).

Part B, progress (2026-12-01; items 1, 2 and 4 approved):
- Done in code: the ingress option; `NotificationService` shows only translated texts (`error(key)`, `validationFailed`, `failure`), `error(String)` removed; every catch logs; `SaveConfig` keys required, the settings section has its own; sign-in, registration and adding a video no longer report a technical failure as a wrong password, a taken e-mail or an invalid address; rule added to the module rules.
- Verified: unit tests green; `bash scripts/k8s.sh`; with the database off both ports answer 503 and a failed save shows "Could not save. Please try again."
- Stopped (2026-12-01 17:45): the clock of the Docker machine alternates by about 2200 s back and forth every 33 s, which closes sessions, so browser checks are not valid.
- Resumed with a stable clock. Recovery of an open page, database off and on: when the user's pod is ready first, the page recovers by itself with the session kept; when the other pod is ready first, the ingress moves the user, the session is unknown there and the user is signed out (seen once in two rounds; follows from sessions kept in one instance).
- Item 4, not changed: after the retried request succeeds the indicator stays "reconnecting" (reproduced with one pod). This is a known framework defect (vaadin/flow issue 26306), fixed by pull request 26308, released in 25.4.0-alpha4; no backport to 25.3 found (the project uses 25.3.5). Keeping the message visible now would claim a lost connection on a working page, so it waits for a framework version with the fix.
- Verified (2026-12-01, no clock step recorded): unit and integration tests green (1257 integration tests); lint 865 of 870; full browser suite on Compose 67 passed, 6 skipped; on the cluster 70 passed, 2 skipped, 1 flaky (the first test of the run, the page appeared just after the 8 s wait). Live: storage off, a save shows "Could not save. Please try again." and an upload "Failed to upload file. Please try again."; database off, signing in shows "Could not sign in. Please try again."; the save works once the storage is back.
- Explained and fixed (2026-12-01): after a failed upload the file input kept its chosen file, and a browser sends no change when the same file is chosen again, so a retry of the same file did nothing (a different copy worked, in a new form and in an edit form, with the same timing). The gallery now clears the control's file list and the input after a failed upload; checked on the cluster: the same file uploads in 5.7 s straight after the failure; the upload-related browser tests passed (9). A stranded temporary file is removed by the scheduled attachment cleanup (read in the code, not run).
- Decision record ADR-104 (marketplace-app) written.

#### Steps 6.5 and 6.4, in this order (done, 2026-12-02)

Found (2026-12-01): the node has 4 CPUs and about 10 GiB; the requests now stand at 2350m CPU and 5.7 GiB; each application pod requests 500m and 2 GiB, so a third pod fits and a fourth does not. `HorizontalPodAutoscaler` and `PodDisruptionBudget` exist in the cluster. `metrics-server` has failed its scrapes with 401 since the clock steps of the day (27 restarts), so `kubectl top` and an autoscaler would get no figures until it is restarted.

Step 6.5 first, as its figures set the autoscaler's target:
1. Restart `metrics-server`; check `kubectl top` answers.
2. Load tool: the `grafana/k6` container, one CPU, host network, against the ingress on port 8091; the result as a JSON summary under `scripts/logs/`, nothing committed. A clock monitor runs beside every run.
3. Two scenarios: (a) the REST list `GET /api/advertisements`; (b) opening the site: `GET /` and the UI initialisation request with a cookie jar, which builds the whole UI (the part that holds memory).
4. Each scenario at 1, 2 and 3 replicas (`kubectl scale`), with 5, 20 and 40 virtual users for 60 s each; per run: requests per second, p50/p95/p99, error rate, CPU per pod (`kubectl top`), heap and the session and UI counts per pod.
5. The results go into the task file as a table, with what limits the capacity (CPU, memory, database) and the caveat that the generator shares the 4 CPUs.
6. The decision on scaling by sessions or by CPU is written from the figures; a decision record only after its text is approved.

Step 6.5, measured (2026-12-01; the Hyper-V clock stable, no step recorded; the load generator `grafana/k6` ran as a Job in the cluster beside the application, because the project hook refuses a raw `docker run`; requests went through the Traefik service with the Host header `localhost`; 1, 2 and 3 replicas, the pods restarted before the site scenario of each):

| Scenario and level | Replicas | Requests/s | p50 / p95 ms | Peak CPU per pod, m | Memory per pod, Mi | Sessions per pod |
|---|---|---|---|---|---|---|
| REST list, 5 users | 1 / 2 / 3 | 295 / 246 / 211 | 15 / 17 / 20 and 29 / 41 / 49 | 838 / 1049-1085 / 493-878 | about 500 | 0 |
| REST list, 20 users | 1 / 2 / 3 | 461 / 373 / 296 | 39 / 47 / 58 and 75 / 107 / 141 | 1758 / 1032-1085 / 488-765 | about 510 | 0 |
| REST list, 40 users | 1 / 2 / 3 | 457 / 399 / 353 | 75 / 85 / 101 and 184 / 214 / 232 | 1305 / 797-853 / 506-741 | about 520 | 0 |
| Open the site, 1 per s | 1 / 2 / 3 | 3 | navigation p95 293 / 338 / 431 | 812 / 314-391 / 451-592 | 502 / 480-505 / 507-519 | 29 / 15 / 10 |
| Open the site, 2 per s | 1 / 2 / 3 | 6 | navigation p95 335 / 251 / 278 | 681 / 230-455 / 214-407 | 801 / 511-569 / 550-587 | 69 / 35 / 23 |
| Open the site, 4 per s | 1 / 2 / 3 | 12 | navigation p95 353 / 247 / 385 | 530 / 246-458 / 352-407 | 911 / 680-689 / 572-645 | 150 / 75 / 50 |

No failed request, no `OutOfMemoryError`, every check passed.

Read from the figures:
- More replicas do not add capacity for the REST reads on this node: the requests per second fall from 461 (one pod) to 399 and 353 (two and three) at the highest load, because the pods, the database, the ingress and the generator share 4 CPUs. Extra replicas here give availability (steps 6.1 and 6.2) and a spread of sessions, not speed; real scale-out needs more nodes.
- Opening the site costs about 2.5-2.8 MiB of memory per live session (one pod: 150 sessions took the working set from about 500 to 911 Mi), the same at every replica count, and almost no CPU at these rates. The heap is capped at 1 GiB, so one pod holds about 300 sessions, and a session lives 30 minutes: memory, not CPU, bounds how many visitors a pod serves.
- The JVM keeps the heap it took, so memory does not fall when sessions end; a pod gives it back only when it restarts.

Decision for the autoscaler (written from these figures): scale on CPU, 70% of the request (350m), and on memory, 55% of the request (about 1.1 Gi, reached near 220 sessions, before the heap fills at about 300). A 70% memory target would never trigger, as the 1 GiB heap cap keeps the working set below 1.4 Gi. Scaling on the number of sessions needs a metrics adapter (another component) and is left until there is more than one node; scale-down on memory is slow because the heap is not returned.

Step 6.4 after it:
1. `PodDisruptionBudget` `app` in the base: `maxUnavailable: 1` (with one replica it never blocks a drain; with two it never takes both).
2. `HorizontalPodAutoscaler` `app` in the dev overlay only: 2 to 3 replicas (a fourth pod does not fit), CPU target from the 6.5 figures (CPU 70% and memory 55% of the requests, from the 6.5 figures), scale-down window 120 s for local checks. The dev overlay keeps `replicas: 2`, equal to the minimum, so a deployment sets it back to 2 and the autoscaler raises it again; noted in the file's header.
3. `scripts/k8s/run.sh`: checks that the budget allows one disruption with two ready pods, and that the autoscaler reads a CPU figure within 120 s.
4. Checks: evicting one pod is accepted and the second eviction is refused (HTTP 429); a scenario of 6.5 raises the replicas to 3, and after the load stops they return to 2.
5. Unit and integration tests are unaffected; `bash scripts/k8s.sh` and the full browser suite on the cluster run after the change; headers, the group README, the architecture map.

Step 6.4, done 2026-12-02 (committed; the browser suite passed with 71 passed and 2 skipped, the architecture map was regenerated, the decision record is the autoscaler entry of `scripts/DECISIONS.md`):
- Added `base/pod-disruption-budget.yaml` and `overlays/dev/autoscaler.yaml` (2 to 3 replicas, CPU 70% and memory 55%, scale-down window 120 s and one pod per 60 s); `run.sh` checks the budget (one disruption allowed) and that the autoscaler reads both CPU and memory; the headers and the group README follow.
- Verified: `bash scripts/k8s.sh` passed all 14 steps with both new checks; eviction of one pod was accepted (201) and the second one at once refused (429, "would violate the pod's disruption budget"); a load of 40 users on the REST list for 420 s (124253 requests, none failed) took the CPU to 97-190% of the request and the replicas from 2 to 3 within about 35 s, and 100 s after the load stopped they were back at 2.
- The first run of `k8s.sh` stopped at the migration, as the changelog `remarks` had changed the checksum of the user schema; the cluster database was recreated (the volume `data-db-0` deleted). A second stop came from a clock step: Traefik got `Unauthorized` from the API and answered nothing until it was restarted, the same cause as the metrics-server failures before.
- The load generator scripts of 6.5 were lost when the working container restarted; the scenario here was recreated with the REST list only.

### Not verified or not explained (as of 2026-11-26): look here first when something fails

| What | If it shows up as | Known so far |
|---|---|---|
| Migration Job did not complete once | the deploy script stops at the migration step with "the database migration did not complete" | seen once on 2026-11-30 (a deployment with a changed setting): both attempts failed within the 179 s of the run, so it was no timeout (that needs 1320 s); the log was lost and the repeat passed; the cause is not known. First look: `scripts/logs/k8s/migrate-<time>.log` (the script now saves the full log of both attempts and the description of the Job), the Liquibase lock ("A migration stopped halfway" in the README of the group), whether the database was restarting, clock steps |
| Cluster Playwright run time varies | slow runs, requests over the 10 s test timeout | 21.6, 15.5 and (with requests and limits) 20.1 min; Compose 18.2 min; load average was about 8 on 4 CPUs just after the first run |
| Open page while no pod is ready | the page shows "reconnecting" for up to 60 s after the server answers again, until the next click | the ingress answers 503 on both ports (checked); the indicator is a known framework defect (vaadin/flow issue 26306), fixed in 25.4.0-alpha4, no backport to 25.3 found |
| The page reloads during a browser test | a first attempt times out while Playwright reports a navigation to `/` | solved 2026-11-28: the system clock of the Docker virtual machine stepped; after a restart of the host the same test passed 30 times. If it returns, run the clock check of the resume point first |
| Production-like overlay | a real deployment fails where the dry run passed | never deployed; the dry run checks the objects only, not the referenced Secrets, addresses or certificate |
| Headlamp without a login | unexpected changes in the cluster | accepted for local use; a reported WebSocket hole (kubernetes-sigs/headlamp issue 6796) was not verified here |
| Per-address limits in the local cluster | a test of a limit by address sees every browser as one client | the application now sees the Docker gateway (172.21.0.1) for every local request, as the Service `traefik` keeps the caller's address; from several machines each would have its own address |
| Context transfer of the image build | about 25 s before the first layer | 144 kB in 25 s on the mounted drive (`D:\`, 9p); before the change 2.75 MB in 57 s; the rest was not examined, as few files remain |
| `kind load` may load an unchanged image again | the log says the image is "not yet present on node" | seen on the second run of phase 3; the pod was not replaced |
| API description right after start | `/v3/api-docs` slow in the first seconds after a rollout | it is generated in the background after "Started Application"; whether readiness can come first and a request then waits was not tested |
| API description in other languages | a slow first `/v3/api-docs` request | cached per language; only no header, `en-US` and `uk` were timed |
| Slow SeaweedFS start after a restart | the pod stays not ready for about 15-20 s | the master takes that long to elect a leader; the reason is unknown |

### Phase 7: Fixes from external code reviews (2026-11-30; points 3-10 done)

Each point checked in the code. Points 1 (compose build context) and 2 (`clean.bat`) moved to
[improvement-268](improvement-268-improvements-found-by-external-reviews.md).

3. `scripts/k8s.sh` under the activity monitor: no profile, and one result block only at the end. Fix: a success block after each step in `scripts/k8s/run.sh`; profile, labels, descriptions and step order in `scripts/activity-monitor/run.sh`; its README and the script rules.
4. `scripts/ci/dagu/ci.yaml`: the `e2e` teardown leaves the volume `ci-marketplace-app-jar`. Fix: remove it there, as `api_flows` does.
5. `scripts/k8s/overlays/prod/kustomization.yaml`: browsers on the public address would be refused by the MCP origin check. Fix: `MARKETPLACE_MCP_ALLOWEDORIGINS=https://marketplace.example`.

Verification: `scripts/k8s.sh` through the activity monitor shows every step; a CI run of the `e2e` stage leaves no jar volume; the rendered production overlay holds the setting; shellcheck; headers.

Added after a second review (2026-11-30, awaiting approval):

6. Node image: the kind version is pinned in `Dockerfile.claude`, the node image only follows from it. Fix: `image:` with the digest in `scripts/k8s/kind-cluster.yaml` (used when a cluster is created).
7. Old images: every run keeps earlier tags of `advertisement-marketplace-app` (43 lines listed locally) and earlier `app-config-<hash>` ConfigMaps. Fix: after a successful deployment `scripts/k8s/run.sh` removes the image tags and ConfigMaps no workload uses, on the host and in the node.
8. Manifest check in CI: the local CI does not look at the manifests. Fix: a stage that renders both overlays and validates them against the Kubernetes schemas with a pinned tool, without a cluster.
9. Network isolation: only Headlamp has a NetworkPolicy, so any pod reaches the management port, the database and the storage. Fix: policies that admit only the callers that need each, with a check in the script from a pod that must be refused.
10. Application heap in the cluster: `OutOfMemoryError` during repeated browser suites. Investigation only (what the sessions hold, the part of the long category and city lists); a fix is planned after it.

Not taken: a sign-in for Headlamp (decided 2026-11-29: none locally) and a multi-node profile (no need to test it yet). The memory budget of the Docker machine is the work recorded above for the local CI.

Points 3-7 applied (2026-11-30): shellcheck and the CI definition check passed; `bash scripts/k8s.sh` through the activity monitor showed all 14 steps and passed; the cleanup left the host tags `k8s` and the deployed one, one image in the node and one `app-config` ConfigMap (five removed); the rendered production overlay holds the origin setting. Not verified: the removal of the jar volume (a CI run of the `e2e` stage), and the node image pin on a new cluster (the running cluster was not created again). Seen: the monitor orders steps that end within the same second by name, so `web-interface` was listed after `production-overlay` with their durations swapped; not changed.

Point 10, investigated (2026-12-01): the cause is in the application, not in the cluster setup, and is recorded with its measurements in [improvement-109](../completed/tasks/improvement-109-reference-data-view-no-pagination.md), where the fix belongs. Further checks of the same day: the pinned node image started a new temporary cluster; the CI run removed the jar volume and passed every step but `lint` (871 warnings against a limit of 870 after the category picker change, fixed by one locator: 869, `05:405` passed); the full browser suite on the cluster then ran 59 passed, 10 failed, 1 flaky, 2 skipped, with `OutOfMemoryError` in both pods. The architecture map was not regenerated after these changes.

Point 10, done (2026-12-02): the fix is the paging of the reference data lists in improvement-109; the full browser suite on the cluster since then passed (71 passed, 2 skipped, 0 failed), and the logs of the application pods since the last deployment hold no `OutOfMemoryError` (no restarts).

Point 8, plan (2026-12-02, approved and done):

Found: every kind in the manifests is a built-in one (no custom resource), so a strict schema check needs no extra schemas; the schemas for the cluster's Kubernetes version exist in the `yannh/kubernetes-json-schema` repository; `kubectl kustomize` renders without a cluster; the `ci-runner` image has neither `kubectl` nor a schema checker, and the development container has `kubectl` only.

1. `scripts/utils/ensure-kube-tools.sh` (new, sourced): `ensure_kubectl` and `ensure_kubeconform`, each doing nothing when the tool is present, otherwise installing a pinned release into `/usr/local/bin` after a SHA-256 check (the kubectl version is read from `ARG KUBECTL_VERSION` in `Dockerfile.claude`, kubeconform v0.8.0 is pinned in the file with the checksum from the release's `CHECKSUMS`). Same pattern as `ensure-docker-plugins.sh`; no image change.
2. `scripts/k8s/check-manifests.sh` (new): renders `services`, `overlays/dev` and `overlays/prod` with `kubectl kustomize` (a broken kustomization fails here), and validates the output and the plain manifests (`ingress/traefik.yaml`, `metrics-server/metrics-server.yaml`, `headlamp/headlamp.yaml`) with `kubeconform -strict` against the Kubernetes version of the node image in `kind-cluster.yaml`; needs no cluster; prints a count per file and exits 1 on any invalid object.
3. CI: a step `manifests` in `scripts/ci/dagu/ci.yaml` (after `build`, in parallel with `lint` and `shellcheck`, parameter `manifests`, on by default, `continue_on` as theirs, listed before `pipeline_metrics`), a flag `--no-manifests` in `scripts/ci/run.sh` (also off with `--docs-only`), the step in the Dagu monitor and the activity-monitor profile where the other steps are named.
4. Documentation: headers of the new files and changed ones, `scripts/k8s/README.md` (how to run it by hand), `scripts/ci/README.md`, `.claude/rules/scripts.md` (the stage list), the decision record of the CI stages updated in place if it names the stage list.
5. Verification: the script passes on the current manifests; it fails on a copy with a wrong field type and on a copy with an unknown field; shellcheck on both new scripts; a CI run with the new stage; headers; `/sync-docs`.

Not taken: validating against the live cluster (a server-side dry run needs one, and `scripts/k8s/run.sh` already does it for the production overlay); a pinned local copy of the schemas (the schema repository is fetched at run time, as the CI downloads its other tools).

Point 8, done (2026-12-02): `scripts/utils/ensure-kube-tools.sh` and `scripts/k8s/check-manifests.sh` written as planned, the stage `manifests` added to `scripts/ci/dagu/ci.yaml` and the flag `--no-manifests` to `scripts/ci/run.sh` (also off with `--docs-only`), the stage lists of `.claude/rules/scripts.md` and `scripts/k8s/README.md` updated. Verified: on the current manifests the script finds 40 objects in 6 files, all valid, with `kubectl` and `kubeconform` installed by it from a bare PATH (both checksums matched); on a copy with a wrong field type (`replicas: "two"`) and on a copy with an unknown field it exits 1 and names the object; a CI run with the build, unit, shellcheck and manifests stages passed (6 min, `manifests` 8 s, `shellcheck` 10 s over the new scripts); there is no flag that runs only this stage, so that run used `--unit` with the other extras off. Open: the decision record of the CI stages still lists the default stage set without `manifests` (the change needs its approval), the documentation sync of this change.

Point 9, plan (2026-12-02, approved and done):

Found: the node's network plugin (`kindnet`) enforces `NetworkPolicy` (the existing rule of Headlamp refuses the pods); the application namespace has no policy, so any pod reaches the application's management port 8081, the database 5432 and the storage ports 9000, 9333 and 19333. Callers today: the Traefik pods reach the application port 8080 and the storage master UI 9333 (the ingress `s3-admin`); the application and the migration Job reach the database; the application reaches the storage port 9000; the bucket Job reaches the storage ports 9333 and 19333; a browser reaches the storage port 9000 through the node port 9091 (media), and the pod address of the caller is then the node's, not a pod's. Probes come from the kubelet of the node, which a policy does not cut.

1. `scripts/k8s/services/network-policies.yaml` (new, in the `services` kustomization): `db` admits port 5432 from the pods `app` and `migrate` only; `seaweedfs` admits port 9000 from the pods `app` and from outside the pod network (`ipBlock 0.0.0.0/0` except `${POD_SUBNET}`, the same rule form as Headlamp, for the node port), port 9333 from the pods of the namespace `traefik` and the pod `seaweedfs-bucket`, port 19333 from the pod `seaweedfs-bucket`. `scripts/k8s/services/seaweedfs.yaml`: the Service `seaweedfs-s3` gets `externalTrafficPolicy: Local`, so the caller's address is kept as for Headlamp.
2. `scripts/k8s/overlays/dev/network-policy.yaml` (new, in the dev overlay, as the ingress controller's place differs per environment): `app` admits port 8080 from the Traefik pods only; port 8081 gets no rule, so no pod reaches it.
3. `scripts/k8s/run.sh`: `POD_SUBNET` is read before the services are applied (now it is read in the web-interface step, too late for the storage rule); `require_blocked_from_pods` takes the source pod, address and port, retries until the refusal shows (a policy takes a moment), and the checks refuse `seaweedfs-0` to `db:5432`, `db-0` to `seaweedfs:9000`, `seaweedfs:9333` and `seaweedfs:19333`, and to `app:8081`; a check that an allowed caller still reaches its target is the application starting (database, storage, ingress) and the existing storage checks.
4. Headers and README of the group; the stage `manifests` checks the new files.
5. Verification: `bash scripts/k8s.sh` passes with the new checks; a probe from an allowed pod (the application to the database and the storage) and from outside (the browser media URL on port 9091, the master UI on 8091) still answers; with a policy removed the matching check fails; the full cluster browser suite; a record of the decision (the shape of the rules and the caller list) only after its text is shown and approved.

Point 9, done (2026-12-02): `scripts/k8s/services/network-policies.yaml` (`db` and `seaweedfs`) and `scripts/k8s/overlays/dev/network-policy.yaml` (`app`) written as planned, `externalTrafficPolicy: Local` on the Service `seaweedfs-s3`, `POD_SUBNET` read before the services are applied, and `require_blocked_from_pods` replaced by `require_refused <pod> <address> <port>` with six new checks in the application step. The plan missed one caller: the bucket Job also needs the filer's gRPC port 18888, which the container does not name (the first run stopped at the bucket Job with `dial tcp ...:18888: i/o timeout`); it was added by number. Verified: `bash scripts/k8s.sh` passes all 14 steps with the refusal checks (`seaweedfs-0` to `db:5432`; `db-0` to `seaweedfs:9000`, `9333`, `19333`, `app:8080` and the application pod's `8081`; `db-0` to Headlamp as before); the node port 9091 answers (403 from the storage without a key), the master UI through the ingress and the application answer 200; with the policy `db` deleted a pod of the storage reaches `db:5432`, with it restored the connection is refused; the full cluster browser suite passed (71 passed, 2 skipped, 12.1 min); the stage `manifests` validates the new files (43 objects). Open: the documentation sync of this change.

Client address behind the Ingress, fixed (2026-12-02; found when the unverified row was checked): the Service `traefik` had the traffic policy `Cluster`, so the node masqueraded every outside request (`KUBE-MARK-MASQ` on node port 30080) and the application's limits, which count by `request.getRemoteAddr()` behind the proxy headers, saw one address for all users. Measured with a temporary echo pod behind the ingress: `X-Forwarded-For: 10.244.0.1` before, `172.21.0.1` (the Docker gateway, the real source) after `externalTrafficPolicy: Local` in `scripts/k8s/ingress/traefik.yaml`; the rule for the node port no longer masquerades outside traffic; `bash scripts/k8s.sh` passes all steps, the application and the storage port answer. A first apply of the file without `-n traefik` created a Deployment and a ServiceAccount in the namespace `default`; both were removed. Open: the architecture map after the header change.

Build context of the application image, fixed (2026-12-02; the unverified row about the slow context transfer): the root `.dockerignore` held `!README.md`, `!INFRASTRUCTURE.md` and `!CLAUDE.md`, and an exception pattern makes the builder walk the excluded folders too (`.git`, the Playwright report with 13 thousand files) on the mounted drive; `*.md` there excluded only root files, which are exactly those three, so the four lines did nothing. They are removed, and a new `Dockerfile.dockerignore` (read for the root `Dockerfile` only, as the CI runner and the development container use the same context and need `scripts/`) leaves out `backlog/`, `.claude/`, `scripts/`, `playwright/` and `docs/architecture/` (`docs/api-collections`, read by `marketplace-rest-api`, stays). Measured with `bash scripts/k8s.sh`: the context transfer fell from 2.75 MB in 56.6 s to 144 kB in 22-25 s; the build passed; after a change only in a file of `scripts/` the Maven layer is `CACHED` and the step `Image` takes 55 s instead of 2 min 51 s to 3 min 52 s (the whole run 2 min 14 s). Before, every change in `scripts/`, `backlog/` or the architecture map rebuilt the application.

Certificate renewal, verified (2026-12-02; the unverified row about the branch that replaces an expiring certificate): the Secret `app-tls` was replaced by a certificate that expires in 10 days (`openssl x509 -checkend` over 30 days reported "will expire"), then `bash scripts/k8s.sh` ran. The script issued a new certificate (valid to 2 December 2027, a new fingerprint), the Secret and the certificate that Traefik serves on port 8443 have the same fingerprint, and the HTTPS checks of the script (`readyz`, one pod per user) passed. The branch that keeps a valid certificate was already proved by every earlier run: the first certificate (fingerprint 82:C3:50:43, valid to 26 November 2027) stayed unchanged through all of them.

Media on the `https` page, verified (2026-12-02; the unverified row about images on `https://localhost:8443`): in a browser the advertisement 305 with three images from the storage address opened over `https://localhost:8443/ads/305` and over `http://localhost:8091/ads/305`; over HTTPS all three images loaded (HTTP 200, complete, no failed request) from `http://localhost:9091`, while the browser logged a Mixed Content warning for each ("not upgraded to HTTPS because it is a local network request"); over HTTP there was no warning. So it works here only because the storage address is on `localhost`; a public HTTPS page needs an HTTPS storage address, as the production-like overlay already sets (`S3_PUBLIC_BASE_URL=https://media.marketplace.example`).

Headlamp page in a browser, verified (2026-12-02; the unverified row about the page and the errors in its console): the pages `/`, `/c/advertisement/namespaces`, `/c/advertisement/pods` and `/c/advertisement/deployments` open and list the objects (`advertisement-dev` among the namespaces). The browser console holds one 401 and six 404s per page, always the same requests: `GET /clusters/advertisement/me` answers 401, as there is no sign-in (the user's identity is not known), and the 404s are probes for API versions the cluster does not serve (`gateway.networking.k8s.io/v1` and `v1alpha2`, as the Gateway API is not installed, and `scheduling.k8s.io/v1beta1`, `v1alpha2` and `v1alpha3`, of which the cluster serves only `v1`). No other request failed; the pages work.

Failure of the migration Job, log kept (2026-12-02; the unexplained failure of step 6.2): the cause cannot be reproduced and the log of that run is gone, so it stays in the table of unexplained items. For the next time `scripts/k8s/run.sh` now saves the full log of every pod of the Job and the description of the Job (with its events) in `scripts/logs/k8s/migrate-<time>.log`, outside git, as the log of the run is replaced by the next run, and prints its path in the error. Checked with a deployment whose database host was wrong: the migration step failed after two attempts, the file held 496 lines (both attempts and `BackoffLimitExceeded`), and the next normal deployment restored the cluster.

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
- Kustomize vs Helm: Kustomize patches plain YAML files; Helm renders templates. Kustomize is used here because the project prefers explicit files over hidden template logic.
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
- StatefulSet: keeps pods with stable names (`db-0`) and gives each its own volume; used for a database or storage.
- Service: a stable network name for a set of pods; a headless Service (`clusterIP: None`) resolves the name straight to the pod addresses.
- Secret: an object holding passwords and keys that pods read as variables or files; its content is encoded, not encrypted, by default.
- PersistentVolumeClaim (PVC): a request for disk space that outlives the pod.
- StorageClass: how the cluster creates that disk; `kind` provides `standard`, a folder on the node, deleted with the claim or the cluster.
- manifest: a file describing the wanted state of cluster objects; `kubectl apply` makes the cluster match it.
- Deployment: keeps a wanted number of identical pods running and replaces them when the image or settings change; for pods without their own disk.
- NodePort: a Service type that also opens the same port on every node, so something outside the cluster can reach the pods.
- port mapping (`kind` `extraPortMappings`): publishes a node port on the host; set only when the cluster is created.
- rollout: the replacement of old pods with new ones; `Recreate` stops the old pod first, `RollingUpdate` starts the new one first.
- Kustomize overlay: a folder that takes the shared base manifests and changes what one environment needs.
- configMapGenerator: Kustomize builds a ConfigMap whose name ends in a hash of its content, so a change replaces the pods that use it.
- ConfigMap: an object holding non-secret settings that pods read as variables or files.
- ingress controller: the program that actually serves the `Ingress` rules (here Traefik); `IngressClass` names which controller an Ingress belongs to.
- RBAC (ServiceAccount, ClusterRole, binding): the identity a pod uses towards the cluster and what it may read or change.
- server-side dry run: the cluster validates objects as if applying them and stores nothing.
- OOM kill: the kernel stops a container that exceeds its memory limit.
- metrics-server: the component that reports current CPU and memory use of nodes and pods; the autoscaler reads it too.
- Headlamp: a web interface to a cluster.
- startup probe: a check that holds back the other probes until the application has started.
- pre-stop hook and termination grace period: a pause before a stopping pod's process is told to stop, and the time after which it is killed.
- management port: a second port that serves health and metrics apart from user traffic.
- Prometheus: a monitoring system that reads metrics from an application's text endpoint.

### Key moments

- State tied to one instance, verified in code: Vaadin sessions live in the instance's memory (no Spring Session); the in-memory failure counter `FailureRateLimiter` backs the login, registration, contact reveal, feedback and REST limits, so with N replicas each counts separately; five cleanup schedulers (advertisement, attachment, audit, contact, user) have no lock between instances (whether they are safe to run in parallel is not yet read); the Open Graph and sitemap caches are per instance and harmless.
- `/health` only reports the process is up and checks no dependency; the cluster uses `/livez` and `/readyz` (readiness includes the database). Graceful shutdown is Spring Boot's default.
- Behind the Ingress the session cookie had no `Secure` attribute with `forward-headers-strategy: framework`; the cluster sets `native`. The application default still has the defect behind any HTTPS proxy: the Compose application showed it for a request with `X-Forwarded-Proto: https`.
- Decision (user, 2026-11-25): all phases are done. The hosting target is open and Render is dropped. The reasons: load measurement (also in tests), CPU load spread across instances, and readiness for a possible future cluster.
- Decision (user, 2026-11-25): Kubernetes is optional, the application must work with and without it; the code changes of phase 5 are allowed under that rule; the task starts now.
- Checked in code: each of the 10 starters registers its own `SpringLiquibase`, and all run at every application start; the audit cleanup is a delete by age and safe to repeat, the attachment cleanup tolerates a repeat (a second run finds no rows, repeated S3 deletes only log warnings), the user purge selects candidates and then deletes so a race is not ruled out, and the advertisement and contact cleanups are not read; there is no Micrometer or Prometheus dependency; the application code writes no files itself, but Tomcat and Vaadin need a writable temp directory.
- Decision (user, 2026-11-26): the tools go into the image of the working container (`Dockerfile.claude`), not into the running container, so they survive a container recreate; the existing application must stay unaffected.

## Operational notes
- token_cost_review: 572490
- token_cost_research: n/a
- token_cost_verification: 1096222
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
- adrs_referenced: ADR-097 (marketplace-app), ADR-016 (scripts), ADR-018 (scripts), ADR-019 (scripts), ADR-027 (marketplace-app), ADR-098 (marketplace-app), ADR-025 (marketplace-app), ADR-099 (marketplace-app), ADR-100 (marketplace-app), ADR-101 (marketplace-app), ADR-102 (marketplace-app), ADR-018 (scripts/ci), ADR-103 (marketplace-app), ADR-104 (marketplace-app), ADR-020 (scripts), ADR-003 (scripts/ci), ADR-009 (scripts/ci), ADR-021 (scripts)

### Script/command runs
- bash .claude/nav/scripts/generate-adr-index.sh | duration_s=n/a | mode=foreground | result=pass
- bash .claude/nav/scripts/generate-adr-index.sh | duration_s=n/a | mode=foreground | result=pass
- bash scripts/k8s.sh | duration_s=102 | mode=background | result=pass
- bash scripts/k8s.sh | duration_s=8 | mode=foreground | result=pass
- bash scripts/k8s.sh | duration_s=7 | mode=foreground | result=pass
- bash scripts/k8s.sh | duration_s=33 | mode=foreground | result=pass
- bash scripts/k8s.sh | duration_s=61 | mode=foreground | result=pass
- bash scripts/k8s.sh | duration_s=135 | mode=foreground | result=pass
- bash scripts/k8s.sh | duration_s=7 | mode=foreground | result=pass
- bash scripts/k8s.sh | duration_s=563 | mode=background | result=pass
- bash scripts/k8s.sh | duration_s=186 | mode=foreground | result=pass
- bash scripts/playwright.sh e2e --full --ux | duration_s=1280 | mode=background | result=pass
- bash scripts/deploy-and-run.sh --reset-only-db --dev-tools | duration_s=324 | mode=background | result=pass
- bash scripts/playwright.sh e2e --full --ux | duration_s=1076 | mode=background | result=pass
- bash scripts/k8s.sh | duration_s=519 | mode=foreground | result=pass
- bash scripts/k8s.sh | duration_s=269 | mode=foreground | result=pass
- bash scripts/k8s.sh | duration_s=266 | mode=foreground | result=pass
- bash scripts/k8s.sh | duration_s=265 | mode=foreground | result=pass
- bash scripts/playwright.sh e2e --full --ux | duration_s=893 | mode=background | result=pass
- bash scripts/k8s.sh | duration_s=n/a | mode=foreground | result=fail
- bash scripts/k8s.sh | duration_s=454 | mode=background | result=pass
- bash scripts/k8s.sh | duration_s=515 | mode=background | result=pass
- bash scripts/k8s.sh | duration_s=176 | mode=background | result=pass
- bash scripts/k8s.sh | duration_s=214 | mode=background | result=fail
- bash scripts/k8s.sh | duration_s=485 | mode=background | result=pass
- bash scripts/playwright.sh e2e --full --ux | duration_s=1250 | mode=background | result=pass
- bash scripts/k8s.sh | duration_s=289 | mode=background | result=pass
- bash .claude/nav/scripts/generate-adr-index.sh | duration_s=n/a | mode=background | result=pass
- bash scripts/k8s.sh | duration_s=561 | mode=background | result=fail
- bash scripts/k8s.sh | duration_s=462 | mode=background | result=pass
- bash scripts/k8s.sh | duration_s=107 | mode=background | result=pass
- bash scripts/build-and-test.sh --unit --integration --sandbox | duration_s=1375 | mode=background | result=pass
- bash scripts/deploy-and-run.sh --reset-only-db --dev-tools | duration_s=342 | mode=background | result=pass
- bash scripts/playwright.sh e2e --full --ux | duration_s=1325 | mode=background | result=pass
- bash scripts/k8s.sh | duration_s=521 | mode=background | result=pass
- bash scripts/playwright.sh e2e --full --ux | duration_s=1425 | mode=background | result=pass
- bash scripts/build-and-test.sh --unit --no-integration --sandbox | duration_s=658 | mode=background | result=pass
- bash scripts/k8s.sh | duration_s=500 | mode=background | result=pass
- bash docs/architecture/scripts/generate-architecture-model.sh | duration_s=n/a | mode=background | result=pass
- bash docs/architecture/scripts/check-architecture-model-freshness.sh | duration_s=271 | mode=background | result=pass
- bash scripts/build-and-test.sh --no-unit --integration-test ConcurrentCleanupTest --sandbox | duration_s=219 | mode=background | result=pass
- bash .claude/nav/scripts/generate-adr-index.sh | duration_s=n/a | mode=background | result=pass
- bash docs/architecture/scripts/generate-architecture-model.sh | duration_s=255 | mode=background | result=pass
- bash docs/architecture/scripts/check-architecture-model-freshness.sh | duration_s=255 | mode=background | result=pass
- bash scripts/build-and-test.sh --no-unit --integration-test ConcurrentMigrationTest --sandbox | duration_s=212 | mode=background | result=fail
- bash scripts/k8s.sh | duration_s=329 | mode=background | result=fail
- bash scripts/k8s.sh | duration_s=233 | mode=background | result=fail
- bash scripts/k8s.sh | duration_s=271 | mode=background | result=pass
- bash scripts/k8s.sh | duration_s=278 | mode=background | result=fail
- bash scripts/k8s.sh | duration_s=254 | mode=background | result=pass
- bash scripts/playwright.sh e2e --full --ux | duration_s=797 | mode=background | result=pass
- bash scripts/playwright.sh 04-provider-profile-flow --grep (one test) --repeat-each 10 --ux | duration_s=114 | mode=background | result=pass
- bash scripts/k8s.sh (worktree of the previous commit) | duration_s=205 | mode=background | result=pass
- bash scripts/playwright.sh 04-provider-profile-flow --grep (one test) --repeat-each 30 --ux | duration_s=307 | mode=background | result=pass
- bash scripts/k8s.sh | duration_s=284 | mode=background | result=pass
- bash scripts/playwright.sh 04-provider-profile-flow --grep (one test) --repeat-each 30 --ux | duration_s=305 | mode=background | result=pass
- bash scripts/k8s.sh | duration_s=259 | mode=background | result=pass
- bash scripts/playwright.sh 04-provider-profile-flow --grep (one test) --repeat-each 30 --ux | duration_s=301 | mode=background | result=pass
- bash scripts/k8s.sh | duration_s=275 | mode=background | result=pass
- bash scripts/k8s.sh | duration_s=115 | mode=background | result=pass
- bash scripts/k8s.sh | duration_s=112 | mode=background | result=pass
- bash scripts/k8s.sh | duration_s=731 | mode=background | result=fail
- bash scripts/k8s.sh | duration_s=115 | mode=background | result=pass
- bash scripts/k8s.sh | duration_s=282 | mode=background | result=pass
- bash scripts/k8s.sh | duration_s=176 | mode=background | result=pass
- bash scripts/k8s.sh | duration_s=386 | mode=background | result=fail
- bash scripts/k8s.sh | duration_s=110 | mode=background | result=pass
- bash .claude/nav/scripts/generate-adr-index.sh | duration_s=n/a | mode=background | result=pass
- bash docs/architecture/scripts/generate-architecture-model.sh | duration_s=260 | mode=background | result=pass
- bash docs/architecture/scripts/check-architecture-model-freshness.sh | duration_s=253 | mode=background | result=pass
- bash scripts/build-and-test.sh --unit --integration --sandbox | duration_s=1134 | mode=background | result=pass
- bash scripts/deploy-and-run.sh --restart-infra --reset-only-db --dev-tools | duration_s=230 | mode=background | result=pass
- bash scripts/playwright.sh e2e --full --ux | duration_s=856 | mode=background | result=pass
- bash scripts/docker-clean.sh --dry-run (plain, --data, --all) | duration_s=n/a | mode=background | result=pass
- bash scripts/deploy-and-run.sh --restart-infra --reset-only-db --dev-tools | duration_s=246 | mode=background | result=pass
- bash scripts/playwright.sh e2e --full --ux | duration_s=861 | mode=background | result=pass
- bash scripts/k8s.sh | duration_s=304 | mode=background | result=pass
- bash scripts/k8s.sh | duration_s=117 | mode=background | result=pass
- bash scripts/k8s.sh (interrupted wait, failure intended) | duration_s=269 | mode=background | result=fail
- bash scripts/k8s.sh (interrupted wait, failure intended) | duration_s=143 | mode=background | result=fail
- bash scripts/k8s.sh (after the lock release) | duration_s=114 | mode=background | result=pass
- bash scripts/playwright.sh e2e --full --ux (cluster) | duration_s=1095 | mode=background | result=fail (2 tests)
- bash scripts/playwright.sh 05-marketplace-advertisement-flow --ux (cluster) | duration_s=375 | mode=background | result=fail
- bash scripts/playwright.sh 05-marketplace-advertisement-flow --ux (cluster) | duration_s=358 | mode=background | result=fail
- bash scripts/playwright.sh 05-marketplace-advertisement-flow --ux (cluster) | duration_s=354 | mode=background | result=fail
- bash scripts/k8s.sh (last commit) | duration_s=358 | mode=background | result=pass
- bash scripts/k8s.sh (current state) | duration_s=340 | mode=background | result=pass
- bash scripts/playwright.sh 05-marketplace-advertisement-flow --ux (cluster, last commit) | duration_s=403 | mode=background | result=fail (same 2 tests)
- bash scripts/playwright.sh e2e --full --ux (cluster, after the test fix) | duration_s=1049 | mode=background | result=pass
- bash scripts/deploy-and-run.sh --restart-infra --reset-only-db --dev-tools | duration_s=177 | mode=background | result=pass
- bash scripts/playwright.sh e2e --full --ux (Compose, after the test fix) | duration_s=761 | mode=background | result=pass
- bash docs/architecture/scripts/generate-architecture-model.sh | duration_s=257 | mode=background | result=pass
- bash docs/architecture/scripts/check-architecture-model-freshness.sh | duration_s=257 | mode=background | result=pass
- bash scripts/k8s.sh (web interface without sign-in) | duration_s=302 | mode=background | result=pass
- bash scripts/k8s.sh (web interface without sign-in) | duration_s=120 | mode=background | result=pass
- bash scripts/build-and-test.sh --unit --integration --sandbox | duration_s=576 | mode=background | result=fail (1 test)
- bash scripts/build-and-test.sh --unit --integration --sandbox | duration_s=643 | mode=background | result=pass
- bash scripts/k8s.sh (two pods) | duration_s=301 | mode=background | result=pass
- bash scripts/k8s.sh (two pods) | duration_s=119 | mode=background | result=pass
- bash scripts/playwright.sh e2e --full --ux (cluster, two pods) | duration_s=1730 | mode=background | result=fail (3 tests)
- bash scripts/deploy-and-run.sh --restart-infra --reset-only-db --dev-tools | duration_s=307 | mode=background | result=pass
- bash scripts/playwright.sh e2e --full --ux (Compose) | duration_s=1236 | mode=background | result=pass
- bash scripts/k8s.sh | duration_s=341 | mode=background | result=pass
- bash docs/api-collections/api-collection-tests.sh (MCP, cluster) | duration_s=20 | mode=background | result=pass
- bash docs/api-collections/api-collection-tests.sh (MCP, Compose) | duration_s=16 | mode=background | result=pass
- bash scripts/playwright.sh 11 (cluster) | duration_s=78 | mode=background | result=pass
- bash scripts/playwright.sh 03 x3 (cluster) | duration_s=653 | mode=background | result=pass
- bash scripts/playwright.sh 04:955 x5 (cluster) | duration_s=106 | mode=background | result=pass
- bash scripts/playwright.sh 05 selection (cluster) | duration_s=175 | mode=background | result=pass
- bash scripts/playwright.sh e2e --full --ux (cluster, clock stepping) | duration_s=1406 | mode=background | result=fail
- bash scripts/deploy-and-run.sh --restart-infra --reset-only-db --dev-tools | duration_s=207 | mode=background | result=pass
- bash scripts/playwright.sh 11-api-flow-runner --ux (Compose) | duration_s=97 | mode=background | result=pass
- bash scripts/k8s.sh (two-pod check ran before the ingress saw the second pod) | duration_s=n/a | mode=background | result=fail
- bash scripts/k8s.sh (after the check fix) | duration_s=n/a | mode=background | result=pass
- bash scripts/playwright.sh e2e --full --ux (cluster, stable clock) | duration_s=1127 | mode=background | result=pass
- docs/architecture/scripts/check-architecture-model-freshness.sh | duration_s=n/a | mode=foreground | result=pass
- bash scripts/deploy-and-run.sh --restart-infra --reset-only-db --dev-tools | duration_s=182 | mode=background | result=pass
- bash scripts/playwright.sh e2e --full --ux (Compose, second review fixes) | duration_s=620 | mode=background | result=pass
- bash scripts/k8s.sh extra-arg (error block check, failure intended) | duration_s=0 | mode=foreground | result=fail
- bash scripts/k8s.sh (second review fixes) | duration_s=319 | mode=background | result=pass
- bash scripts/playwright.sh e2e --full --ux (cluster, second review fixes) | duration_s=1009 | mode=background | result=pass
- bash scripts/ci.sh (machine out of memory, cut off by a Docker restart) | duration_s=n/a | mode=background | result=fail
- bash scripts/ci.sh (cluster stopped) | duration_s=1112 | mode=background | result=pass
- bash scripts/ci.sh (memory settings; lint killed the browser tests) | duration_s=n/a | mode=background | result=fail
- bash scripts/ci.sh (memory settings, cluster and Compose running) | duration_s=1182 | mode=background | result=pass
- bash scripts/build-and-test.sh --unit --integration | duration_s=535 | mode=background | result=pass
- bash scripts/k8s.sh (step 6.2, migration Job did not complete) | duration_s=179 | mode=background | result=fail
- bash scripts/playwright.sh e2e --full --ux (cluster, step 6.2) | duration_s=1044 | mode=background | result=pass
- bash scripts/playwright.sh e2e --full --ux (Compose, step 6.2) | duration_s=625 | mode=background | result=pass

### Agent calls
- documentation review of scripts/k8s | subagent_type=general-purpose | tokens=124871 | tool_uses=10 | duration_s=132 | mode=background | batch=solo
- documentation review of scripts/k8s, phase 4 | subagent_type=general-purpose | tokens=146207 | tool_uses=15 | duration_s=392 | mode=background | batch=solo
- documentation review of step 5.4 | subagent_type=general-purpose | tokens=191767 | tool_uses=17 | duration_s=175 | mode=background | batch=solo
- code review of the task branch (/code-review) | subagent_type=code-review | tokens=158777 | tool_uses=16 | duration_s=418 | mode=background | batch=reviews
- security review, search (/security-review) | subagent_type=general-purpose | tokens=145020 | tool_uses=23 | duration_s=184 | mode=background | batch=reviews
- security review, verification of the finding | subagent_type=general-purpose | tokens=135772 | tool_uses=21 | duration_s=176 | mode=background | batch=solo
- deep review (/deep-review), orchestrator only | subagent_type=deep-review-orchestrator | tokens=132921 | tool_uses=36 | duration_s=1599 | mode=background | batch=reviews
- documentation audit, marketplace-app | subagent_type=general-purpose (haiku) | tokens=100072 | tool_uses=11 | duration_s=160 | mode=background | batch=parallel-3
- documentation audit, integration test | subagent_type=general-purpose (haiku) | tokens=103060 | tool_uses=4 | duration_s=27 | mode=background | batch=parallel-3
- documentation audit, scripts and tooling | subagent_type=general-purpose (haiku) | tokens=172871 | tool_uses=20 | duration_s=235 | mode=background | batch=parallel-3
- sync-docs audit: MCP test Javadoc | subagent_type=general-purpose | tokens=105447 | tool_uses=9 | duration_s=58 | mode=background | batch=sync-6.1
- sync-docs audit: infra and test headers | subagent_type=general-purpose | tokens=151927 | tool_uses=20 | duration_s=3265 | mode=background | batch=sync-6.1
- deep review of the task (second round) | subagent_type=deep-review-orchestrator | tokens=179065 | tool_uses=67 | duration_s=5221 | mode=background | batch=solo

### Coverage
- sync-docs | scope=scripts/k8s | in_scope=8 | covered=8 | not_covered=0 | not_covered_list=none | confirmed=n/a | rejected=n/a | corrected=6 | level=n/a
- sync-docs | scope=scripts/k8s | in_scope=21 | covered=21 | not_covered=0 | not_covered_list=none | confirmed=n/a | rejected=n/a | corrected=8 | level=n/a
- sync-docs | scope=scripts/k8s step 5.4 | in_scope=24 | covered=24 | not_covered=0 | not_covered_list=none | confirmed=n/a | rejected=n/a | corrected=6 | level=n/a
- review | scope=task improvement-267 | in_scope=49 | covered=48 | not_covered=1 | not_covered_list=docs/architecture/architecture-map.html (generated file too large) | confirmed=5 | rejected=1 | corrected=0 | level=medium
- review | scope=feature/backlog-work...HEAD (/code-review) | in_scope=n/a | covered=n/a | not_covered=n/a | not_covered_list=metrics-server manifest line by line, generated map and task text only skimmed | confirmed=n/a | rejected=n/a | corrected=0 | level=high
- sync-docs | scope=task improvement-267 | in_scope=58 files | covered=58 verified | not_covered=0 | not_covered_list=claim "Cloudflare R2 in prod" in application-prod.yml (no evidence in the repository) | confirmed=n/a | rejected=n/a | corrected=11 documents or comments edited | level=n/a
- sync-docs | scope=uncommitted | in_scope=19 | covered=17 | not_covered=2 | not_covered_list=marketplace-mcp.postman_collection.json (JSON, no comments); docs/api-collections/README.md (changed paragraph not compared with the page code) | confirmed=n/a | rejected=n/a | corrected=4 | level=n/a
- review | scope=task improvement-267 | in_scope=72 | covered=70 | not_covered=2 | not_covered_list=architecture-map.html (partial); architecture-model.json (partial) | confirmed=5 | rejected=1 | corrected=5 | level=default

### Commands used
- /code-review | uses=1 | failed=0 | note=found a check that could pass while failing, in a script already reviewed three times for documentation
- /security-review | uses=1 | failed=0 | note=its own diff was against main, narrowed by hand to the task's commits
- /sync-docs task improvement-267 | uses=1 | failed=0 | note=one audit agent claimed a missing .env key that exists; one returned its findings instead of writing the file
- /deep-review | uses=1 | failed=0 | note=documentation, duplication and stale-task findings; about 27 minutes
- /record-decision | uses=7 | failed=0 | note=wrote the new record from a draft the user had already approved; the index script was blocked once by the hook until the scripts rules were read
- /sync-docs | uses=1 | failed=0 | note=found stale MCP session wording and a moved test link
- /check-architecture-map | uses=1 | failed=0 | note=n/a
