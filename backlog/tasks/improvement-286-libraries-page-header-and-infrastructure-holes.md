# improvement-286: Libraries, page security header and infrastructure holes

**Type:** improvement (security of the application, its deployment and the local tools)
**Module:** `pom.xml`, `marketplace-app`, `marketplace-mcp`, `auth-spring-boot-starter`, `attachment-spring-boot-starter`,
`html-sanitizer-lib`, `playwright`, `scripts/ci`, `scripts/sonar`, `scripts/deploy-and-run`, `scripts/k8s`,
`scripts/utils`, `scripts/build-and-test`, `scripts/run-all-tests`, `scripts/claude.bat`, `scripts/opencode.bat`,
`.claude/agents/sonar`, `Dockerfile`, `Dockerfile.claude`, `Dockerfile.opencode`, `.dockerignore`,
`Dockerfile.dockerignore`
**Priority:** Top
**When:** independent; planned after improvement-285, whose checks it relies on.

## Current state

- Shipped libraries have published advisories, among them Spring Boot, Spring Framework, Spring Security, Spring AI,
  Vaadin, Tomcat, Jackson, Netty, the PostgreSQL driver and the HTML sanitizer.
- The site sends no Content-Security-Policy. User HTML is sanitized on save and shown through `innerHTML`.
- The CI runner (without sign-in), SonarQube and the development database and storage are published on every
  network interface.
- Local tools: secret files are copied into image layers, the Sonar token is passed on command lines, the default
  deploy runs the application as root, the AI containers can write into the host's Maven folder.
- The JDK, PostgreSQL, storage, proxy, cluster and build tool versions are old; development keys are committed and
  `dev` is the default profile.
- Tools are downloaded without a checksum, images are named by movable tags (three by no tag), and the image built
  for shipping is not the tested build.
- Kubernetes: no pod security settings, a rolling change of the sign-in client secret breaks sign-in, a pod that ran
  out of heap is not restarted on purpose.

## Why change

- Some weaknesses are within reach of an outside caller: the upload size limit can be passed by, the MCP server
  limits neither idle sessions nor the body of a request with an `Authorization` header, and the JDK has flaws in
  Base64 decoding (on some server processors) and in its TLS client.
- Anyone on the same network may run commands as root on the developer's Docker host through the CI runner
  (whether the port is reachable needs a run).
- Most other library advisories have no path in this code today; an upgrade keeps a later change from opening one.

## Expected benefit

- Advisories that have a fixed version are closed; those without one are known and written down.
- A strict page policy is a second barrier if harmful text ever gets through the sanitizer.
- Development and CI services answer only the machine they run on.
- Secrets stay out of images and command lines, and the application runs without root.
- What gets installed is checked and repeatable, and the cluster pods pass the Restricted security profile.

## Approach

One group is one step, in the order below. The owner's choices (2026-12-26): every group here is fixed; G36 comes
after G2; the Docker access of the AI containers is an accepted risk and the rest of that finding is fixed. A finding
that needs a run is reproduced before it is fixed. One full test run (unit, integration and the browser suite, since
steps 1 and 2 change what the user sees) and one code review close the task.

1. **Libraries (G2).** Raise Spring Boot first, then read the dependency tree and override only the versions the new
   Boot does not bring up to the target in the table. The targets are those of the review and its scanner databases
   were incomplete: read the vendors' advisory pages again when the step starts. Reproduce the two MCP weaknesses
   (20.501, 20.502) before the upgrade and check them again after it.
2. **Page policy (G36).** It needs the Vaadin upgrade of step 1, and a patch of 25.3 is not enough: the strict mode
   is new in Flow 25.4.0. Without it Vaadin needs `'unsafe-inline'` and `'unsafe-eval'` for scripts, and such a
   policy does not stop an injected inline script. List what the pages load (stored files, embedded video, the API
   documentation page) before writing the policy, then check it with the browser suite.
3. **Open services (G33).** The configuration is proven by reading; whether the services are reachable from the
   network needs a run: read-only requests from another machine, before the change and after it.
4. **Local tools (G38).** Record the accepted Docker access with `/record-decision`, then fix the rest.
5. **Secrets and old versions (G10).** Upgrade images and tools and refresh the cached ones (no script does that
   today). The behaviour of the CI runner in steps 3 and 4 was read in the source of Dagu 2.26.0: check those fixes
   again after upgrading it.
6. **Pinning and checks (G37).** After step 5, so that the pins name the new versions.
7. **Kubernetes (G53).** Reproduce the out-of-heap case before changing it.

Choices to settle when their step starts:

- Netty (step 1): raise its version, or leave the unused asynchronous client out of the AWS SDK dependency. The
  second leaves less to keep up to date; check that file storage still works.
- Logback (step 1): no fix exists on the 1.5 line. Whether the Spring Boot in use accepts 1.6 is not known.
- SonarQube (step 3): publish on loopback only, or also give the administrator a random password kept in a
  git-ignored file. Without the second, hiding the token (17.16) gains nothing.
- Sign-in client secret (step 7): record that a change of it breaks site sign-in until the pods are replaced, or
  close the window (stop the pods before the migration Job, or accept two secrets).

## Structure and status

```
1  Vulnerable library versions (G2, 87 findings) ⬜
2  Content-Security-Policy (G36, 1 finding) ⬜
3  CI, SonarQube and development stacks open to the network (G33, 3 findings) ⬜
4  Rights and secrets of the local tools (G38, 5 findings) ⬜
5  Deployment secrets and old infrastructure versions (G10, 26 findings) ⬜
6  Tools and images not pinned or not checked (G37, 5 findings) ⬜
7  Rolling update, restart and pod security gaps of Kubernetes (G53, 4 findings) ⬜
```

## Findings

A row that lists several IDs shows the highest severity among them.

### Step 1: Vulnerable library versions (G2)

Decision: fix (2026-12-26).
Recorded decisions to watch: none.
Related open task: none.

| ID | Severity | Where | What to do |
|----|----------|-------|------------|
| 10.1, 20.565, 20.566, 20.567, 20.568, 20.569, 20.570, 20.571, 20.599 | Critical | `pom.xml:12` | Spring Boot 4.1.2 → 4.1.3 or a newer 4.1 patch. 10.1 concerns the matchers that guard actuator (`SecurityConfig`; exploitability not tested); no path found for the others. |
| 20.545, 20.546, 20.547, 20.548, 20.549, 20.551, 20.552, 20.553, 20.554, 20.555, 20.556, 20.557, 20.558, 20.559 | High | - | Spring Framework 7.0.10 → 7.0.12. No path found. |
| 19.602, 20.560, 20.561, 20.562, 20.563, 20.564 | High | - | Spring Security 7.1.2 → 7.1.4. No path found; the class of 20.562 is used, no logging of its object found. |
| 20.501, 20.502, 20.503 | High | `marketplace-app/src/main/resources/application.yml:32`; `marketplace-mcp/src/main/java/org/ost/mcp/config/McpLazySignInFilter.java:41`, `:58` | Spring AI 2.0.2 → 2.0.4 (`pom.xml:55`). Idle MCP sessions are not limited (default setup, not the stateless cluster); a request with any `Authorization` header skips the 64 KiB limit. Both read in code, not run. Same weaknesses as findings 7.3 and 7.4 of the review (its group of limits at the anonymous edge). 20.503 is not used. |
| 10.2, 19.605, 19.606 | High | `pom.xml:66`; `marketplace-app/src/main/java/org/ost/marketplace/ui/views/components/attachment/AttachmentGallery.java:313`, `:421-422` | Vaadin 25.3.5 → 25.4 or newer (`pom.xml:46`), holding at least `flow-server` and `flow-client` 25.3.11 and `vaadin-icons-flow` 25.3.6 or their 25.4 equivalents. 10.2: upload size limits are not enforced on raw requests, and the gallery relies on them. No path for the others. |
| 19.601 | Low | - | Tomcat (`tomcat-embed-core`) 11.0.27 → 11.0.30 or newer: the scanned advisory is not used, and the database lacks 25 more that affect 11.0.27. |
| 20.515, 20.516, 20.518, 20.519 | Critical | - | `jackson-databind` 2.21.7 → 2.21.10 and 3.1.7 → 3.1.10. 20.515 (code execution): no attacker path found, not tested; 20.516: not determined for the MCP SDK types. |
| 20.517 | Medium | `marketplace-rest-api/src/main/java/org/ost/restapi/config/ApiSecurityConfig.java:66`; `marketplace-mcp/src/main/java/org/ost/mcp/config/McpSecurityConfig.java:30` | `jackson-core` 2.21.7 → 2.21.10 and 3.1.7 → 3.1.10. Anonymous JSON bodies can burn processor time. |
| 20.521, 20.522, 20.523, 20.524, 20.525, 20.526, 20.527, 20.528 | High | `html-sanitizer-lib/src/main/java/org/ost/sanitizer/HtmlSanitizer.java:14` | OWASP Java HTML Sanitizer 20260313.1 (`html-sanitizer-lib/pom.xml:33`) → 20261223.1; the earlier fixed versions fall under a newer advisory, GHSA-3473-5gxv-83qc. Only 20.521 applies (processor time, input capped at 20,000 characters). |
| 20.530, 20.531, 20.532, 20.533, 20.534, 20.535, 20.536, 20.537, 20.538, 20.539, 20.540, 20.541, 20.542, 20.543, 20.544 | High | `marketplace-app/src/main/resources/application-prod.yml:7` | PostgreSQL JDBC 42.7.14 → 42.7.15. 20.544 has no fixed version listed (not used). 20.534 depends on the operator's `ssl` setting; 20.538, 20.539, 20.540 need a hostile server or network path, and TLS is not required by default. |
| 20.573, 20.574, 20.575, 20.576, 20.577, 20.578, 20.579, 20.580, 20.581, 20.582, 20.583, 20.584, 20.585, 20.586, 20.587 | Critical | `attachment-spring-boot-starter/src/main/java/org/ost/attachment/config/AttachmentS3Config.java:27` | Netty 4.2.19 → 4.2.22. Not used: it comes only with the asynchronous AWS client, and the code builds a synchronous one. See the choice in Approach (`attachment-spring-boot-starter/pom.xml:48`). |
| 20.594, 20.595 | Medium | `marketplace-app/src/main/java/org/ost/marketplace/config/RequestCorrelationFilter.java:24` | Logback 1.5.38 → 1.6.5; no 1.5 fix. Not used. See the choice in Approach. |
| 19.603 | Low | - | DOMPurify 3.4.17 in the frontend bundle (CVE-2026-144292, fixed 3.5.0; CVE-2026-140391, fixed 3.4.18) and 3.4.16 inside the `swagger-ui` 5.34.0 webjar (the same two, and CVE-2026-116802, CVE-2026-116803, CVE-2026-116804, fixed 3.4.17) → 3.5.0 or newer, by way of Vaadin and Swagger UI. No path found. |
| 20.596 | High | `marketplace-app/src/main/resources/application.yml:76-78` | `js-yaml` 4.3.2 inside the `swagger-ui` 5.34.0 webjar → 4.3.3, by a newer Swagger UI. No practical path. |
| 19.604 | Low | `advertisement-spring-boot-starter/src/main/java/org/ost/advertisement/services/AdvertisementService.java:119` | Quill 2.0.3: no patched version exists. The export it concerns is sanitized on every save; keep that and look for a patch at the upgrade. |
| 20.597 | Medium | - | Liquibase 5.0.4 → 5.0.5. Not used. |
| 20.598 | not rated | - | Nimbus OAuth 2.0 SDK 11.38.2 → 11.39. Not used. |
| 19.612 | High | - | The scan is incomplete: newer Tomcat and Spring advisories are missing from its databases; PostgreSQL, the JDK and JavaScript inside webjars are never matched; OS packages of `sonar-scanner-cli` and `docker/dockerfile` were not read. Choose versions from the vendors' pages. |

Rejected, not to be done: 20.504 (the affected Spring AI modules are not shipped), 20.520 (`jackson-dataformat-yaml`
2.21.7 and 3.1.7 already hold the fix), 20.550 (`spring-webflux` is not shipped), 20.572 (only the WebFlux artifact
is affected, not shipped).

### Step 2: Content-Security-Policy (G36)

Decision: fix, after G2 (2026-12-26).
Recorded decisions to watch: none found; closed task 281 names the policy only when it compares viewer libraries.
Related open task: none.

| ID | Severity | Where | What to do |
|----|----------|-------|------------|
| 15.22 | not rated | `marketplace-app/src/main/java/org/ost/marketplace/config/SecurityConfig.java:56-90` | The site sends no Content-Security-Policy, and Spring Security adds none by default. Set a strict one once Vaadin is at 25.4 or newer; user HTML is shown through `innerHTML` in six views. |

### Step 3: CI, SonarQube and development stacks open to the network (G33)

Decision: fix (2026-12-26).
Recorded decisions to watch: the CI runner decision (`scripts/ci`) accepts the Docker socket; the Dagu server
decision (`scripts/ci`) and closed task 153 assume a local-only tool; anonymous SonarQube browsing (`scripts/sonar`)
is accepted for a purely local instance; none says the ports are open to the network. Closed task 267 publishes the
cluster on 127.0.0.1 only.
Related open task: none.

| ID | Severity | Where | What to do |
|----|----------|-------|------------|
| 17.10 | High | `scripts/ci/run.sh:358-359`, `:419`; `scripts/ci/Dockerfile:45`; `scripts/ci/docker-entrypoint.sh:54` | Dagu has no sign-in and listens on every interface: the network and other containers may run commands as root on the Docker host. Publish on 127.0.0.1; put the proxy on its own network with a fixed subnet and address, forward to that network's gateway, allow only loopback and that address (`DAGU_IP_ACCESS_ALLOWED_IPS`). Correct the Dockerfile comment; check the run monitor still reaches `localhost:8082` from the AI container. Before Docker Engine 28.0 a loopback port is still reachable from the same network segment. |
| 17.11 | Medium | `scripts/sonar/docker-compose.sonar.yml:31`; `scripts/utils/ensure-sonar-token.sh:76`, `:84` | SonarQube listens on every interface, the administrator keeps the default password, a new project is public. Publish as `127.0.0.1:9099:9000`; see the password choice in Approach. |
| 17.12 | Medium | `scripts/deploy-and-run/run.sh:273`, `:283`, `:371`; `scripts/deploy-and-run/docker-compose.db.yml:31`; `scripts/deploy-and-run/docker-compose.seaweedfs.yml:38-39`; `scripts/deploy-and-run/docker-compose.app.yml:71` | Database, storage, storage master (no credentials at all) and application are published on every interface with known passwords. Put `127.0.0.1:` before each port and drop 9333 where unused, then run `--restart-infra` once: existing containers keep the old bindings, volumes stay. Needs a run: tool containers on the host network still reach loopback ports on Docker Desktop. The fixed-port test database (25432-25434) needs its own look. |

### Step 4: Rights and secrets of the local tools (G38)

Decision: fix; the Docker access of the AI containers is an accepted risk (2026-12-26).
Recorded decisions to watch: the CI runner decision (`scripts/ci`) covers the socket of `ci-runner` only; the AI
container decision (`scripts`) covers the installation of the CLI only; closed task 205 chose the mounts; the runner
image is rebuilt only on a Dockerfile change (`scripts/ci`), so old layers stay; closed task 261 moved the Sonar token
to a git-ignored file.
Related open task: none.

| ID | Severity | Where | What to do |
|----|----------|-------|------------|
| 17.13 | Medium | `scripts/claude.bat:96-98`; `scripts/opencode.bat:100-102` | Docker socket (accepted), host network and the host's Maven folder, writable. Replace the folder with a named volume and remove host networking where nothing needs it (the Dagu monitor uses `localhost`). While the socket stays, the volume does not close the way to the host folder. `scripts/utils/ensure-dev-shell.sh:66`, `:68` has the socket, root and host network too, named by no record. |
| 17.14 | Low | `scripts/ci/dagu/ci.yaml:73-75`, `:175`; `playwright/run.sh:385`, `:392` | `e2e_args` is put into the step script as text and can run code; reproduce with `e2e; id`. Give the parameter an anchored pattern (`^...$`: letters, digits, a literal space, quotes, `._/=-`) and quote the two values at `playwright/run.sh:385` with `%q`. The pattern will refuse `--grep` expressions with brackets, `*` or alternation. |
| 17.15 | Low | `.dockerignore:1-14`; `Dockerfile.dockerignore:1-20`; `scripts/ci/Dockerfile:35`; `Dockerfile:21` | Secret files are copied into image layers (reproduce by listing the built image). Add `.env`, `scripts/sonar/.sonar-token`, `.claude/settings.local.json`, `.claude/worktrees/` to `.dockerignore` and `.env` to `Dockerfile.dockerignore`; then run `ci.sh --rebuild` and prune the old image and build cache, or nothing is removed. The real leak is the token and the local settings; `.env` is committed. |
| 17.16 | Low | `scripts/sonar/run.sh:249`, `:355`; `scripts/utils/ensure-sonar-token.sh:81`, `:84-90`; `.claude/agents/sonar/ensure-token-and-launch.sh:51` | The administrator's Sonar token is on command lines and in a file every local user reads. `export` it and pass a bare `-e SONAR_TOKEN`, drop `-Dsonar.token`, fix the other two places, create the file with mode 600 (not checked on a Windows-mounted repository). A project analysis token would cut the rights, but the report and the MCP server then need their own. |
| 19.613 | Low | `scripts/deploy-and-run/run.sh:396-407` | The default deploy runs the application as root in the stock runtime image. Run it as an unprivileged user, as the image from `Dockerfile` does. |

### Step 5: Deployment secrets and old infrastructure versions (G10)

Decision: fix (2026-12-26).
Recorded decisions to watch: none.
Related open task: none.

| ID | Severity | Where | What to do |
|----|----------|-------|------------|
| 7.11 | Low | `.env`; `marketplace-app/src/main/resources/application-dev.yml:48` | Development keys are committed and `dev` is the default profile (`application.yml:19`), so a start without a profile runs with known secrets. Make `dev` an explicit choice and check the scripts and IDE starts that rely on the default. |
| 20.505, 20.506, 20.507, 20.508, 20.509, 20.510, 20.511, 20.512, 20.513, 20.514 | High (Red Hat rates 20.505 Critical) | `Dockerfile:16`, `:35`; `marketplace-rest-api/src/main/java/org/ost/restapi/config/ApiSecurityConfig.java:46`; `auth-spring-boot-starter/src/main/java/org/ost/auth/server/cimd/CimdDocumentFetcher.java:77` | OpenJDK 25.0.5 → 25.0.5.1 (Temurin 25.0.5.1+2), in every image built on it. 20.505: before sign-in, if the server processor has AVX-512 VBMI (production unknown). 20.507: the sign-in server connects to an address a caller chooses. The others are not used or not determinable. `-XX:-UseBASE64Intrinsics` is only a stopgap for 20.505. |
| 19.607 | Low | `Dockerfile:35` | OS packages of the runtime base image `eclipse-temurin:25-jre` are old and no script refreshes a cached image: pull the current one. The one critical of the scan is not in the image. |
| 19.608 | Medium | - | `postgres:18-alpine` holds PostgreSQL 18.6 → 18.7 (52 advisories, which need a database session; the application's account is a superuser). The tag comes from `POSTGRES_IMAGE`, which the integration tests read too; recreate the container (`--restart-infra`, volume kept). `postgres:15-alpine` is named nowhere: nothing to do. |
| 10.3 | Medium | `scripts/k8s/ingress/traefik.yaml:97` | Traefik v3.7.18 → 3.7.23 (ten advisories). |
| 10.4, 19.609 | High | `scripts/deploy-and-run/docker-compose.seaweedfs.yml:16` | SeaweedFS 4.53: its own advisories have no patched version listed, two Critical (taken to be GHSA-25hp-4mw7-9c75 and GHSA-p983-2j86-34vj, with GHSA-whp2-qr7v-7cf3 and GHSA-f27v-hgj3-g9xg below them; an inference). Take a newer release if one fixes them, else write down what stays. Its 24 High OS package advisories have a fix but the Go program does not use those libraries. |
| 10.5, 20.588, 20.589, 20.590, 20.591, 20.592, 20.593 | Medium | `scripts/k8s/kind-cluster.yaml:12` | Local cluster node 1.37.0 → 1.37.4 (tag and digest). 20.590, 20.591, 20.592, 20.593 are design issues without a fixed version and not used here. `kubectl` is not affected by 10.5. |
| 10.6 | Medium | `scripts/utils/ensure-docker-plugins.sh:31`, `:49`; `scripts/ci/Dockerfile:30` | buildx 0.21.0, Docker Compose 2.32.4 and Dagu 2.26.0 have published advisories. The review names no fixed version: take current releases after reading their advisories. |
| 19.610 | Low | - | Local cluster images (Traefik, Headlamp, metrics-server, the kind node) carry OS package advisories: take newer images. Counted only, not checked one by one. |
| 19.611 | Low | - | Development and CI images (Playwright, Node, SonarQube and its tools, Alpine, socat, Temurin JDK and others) carry package advisories: take newer tags. None ships with the product. |

Rejected, not to be done: 20.529 (SeaweedFS 4.53 already guards `weed admin`, and only `weed server` is started).

### Step 6: Tools and images not pinned or not checked (G37)

Decision: fix (2026-12-26).
Recorded decisions to watch: the AI container decision (`scripts`) rejects digests for those containers; SonarQube
server and scanner are pinned by tag (`scripts/sonar`); ESLint runs in `pw-runner` (`playwright`); closed task 253
pinned floating versions; closed task 267 checks the Kubernetes tools by checksum; closed task 154: the deploy reuses
the tested jar.
Related open task: [improvement-028](improvement-028-minimal-ci-pipeline.md) (near).

| ID | Severity | Where | What to do |
|----|----------|-------|------------|
| 15.25 | not rated | `scripts/utils/ensure-docker-plugins.sh:30`, `:48`; `scripts/ci/docker-entrypoint.sh:40` | Docker plugins and Dagu are downloaded without failing on an HTTP error and without a checksum; a bad file stays in a volume and runs beside the Docker socket. Add `--fail` and verify the published checksum, as `scripts/utils/ensure-kube-tools.sh:48-50` does. Same class: `Dockerfile.claude:33` and `Dockerfile.opencode:30` run a script straight from the network as root. |
| 15.26 | not rated | `playwright/package.json`; `playwright/run.sh:220` | The lint tools have no lockfile: commit one and install from it. |
| 15.27 | not rated | - | Almost all images are named by a movable tag: pin exact versions; a digest is optional. |
| 15.28 | not rated | `Dockerfile:33` | The shipping image builds the application again with tests skipped, so it is not the tested build: build it from the tested jar. |
| 17.17 | Low | `scripts/ci/run.sh:416-420`; `.claude/agents/sonar/ensure-token-and-launch.sh:47-54`; `scripts/ci/dagu/ci.yaml:121` | `alpine/socat`, `sonarsource/sonarqube-mcp` and `alpine` have no tag and are pulled only when missing: give each a version. The `alpine` tag must also reach `scripts/ci/run.sh:167`, `:186`, `:207`, `scripts/ci/dagu/ci.yaml:122`, `:156` and `scripts/run-all-tests/run.sh:125-126`. |

### Step 7: Rolling update, restart and pod security gaps of Kubernetes (G53)

Decision: fix (2026-12-26).
Recorded decisions to watch: the rolling-replacement and session-in-one-instance decisions (`marketplace-app`) accept
old and new pods side by side and name only schema changes.
Related open task: none.

| ID | Severity | Where | What to do |
|----|----------|-------|------------|
| 19.402 | Low | `auth-spring-boot-starter/src/main/java/org/ost/auth/server/services/SiteClientRegistrar.java:33`; `auth-spring-boot-starter/src/main/java/org/ost/auth/server/config/AuthorizationServerBeans.java:59-64`; `scripts/k8s/base/migration-job.yaml:46` | The migration Job stores a changed site client secret before any pod is replaced, so sign-in fails on the old pods (`Recreate` only shortens this); a new signing key makes old and new pods refuse each other's tokens and needs all pods replaced at once. See the choice in Approach. |
| 19.403 | Low | `scripts/k8s/base/app.yaml:56-103`; `scripts/k8s/base/migration-job.yaml:36-52` | Application and migration pods have no `securityContext`. On both set `runAsNonRoot`, `runAsUser: 10001` (the image names its user, which cannot be verified as non-root), `seccompProfile: RuntimeDefault`, `allowPrivilegeEscalation: false`, drop all capabilities. |
| 19.404 | Low | `scripts/k8s/services/postgres.yaml:44-67`; `scripts/k8s/services/seaweedfs.yaml:70-113`; `scripts/k8s/services/seaweedfs-bucket-job.yaml:26-53`; `scripts/k8s/ingress/traefik.yaml:93-125`; `scripts/k8s/headlamp/headlamp.yaml:63-87` | The same settings, with each image's own user (look at the images). Start with `warn` on `advertisement-dev`. An existing data volume may need new ownership (not proven). |
| 19.405 | Low | `scripts/k8s/base/kustomization.yaml:69`; `scripts/k8s/base/app.yaml:90-103` | A pod out of heap goes on running and passes the liveness check. Reproduce first, then add `-XX:+ExitOnOutOfMemoryError` to `JAVA_TOOL_OPTIONS`; the restart signs out that pod's users. |

## Related

- [review report](../completed/tasks/improvement-284-full-project-review-and-documentation-audit.md): the full
  evidence of every finding ID is there.
- Near open tasks: [improvement-028](improvement-028-minimal-ci-pipeline.md) (CI pipeline, step 6);
  [improvement-282](improvement-282-one-place-for-text-normalization-sanitizer-and-e-mail-in-the-orchestrator-and-the-sanitizer-module-removed.md)
  (moves the sanitizer and removes its module, so the version line of step 1 moves);
  [improvement-116](improvement-116-vaadin-theme-annotation-migration.md) (a deprecated Vaadin theme annotation,
  worth a look at the Vaadin upgrade).
- Neighbour tasks of this series: [285](improvement-285-scripts-tests-and-ai-rules-can-be-trusted.md) (scripts, tests,
  AI rules), [287](improvement-287-photos-form-text-and-history-are-not-lost.md) (photos, forms, history), 288
  (protection before launch), [289](improvement-289-missing-tests-test-map-and-development-tools.md) (missing tests and
  tools), 290 (cleanup).

## Operational notes
- token_cost_review: n/a
- token_cost_research: n/a
- token_cost_verification: n/a
- review_signal_ratio: n/a
- context_loading_task_type: n/a
- context_loading_consulted: n/a
- context_loading_matched: n/a
- flows_situation: n/a
- flows_chosen: n/a
- flows_matched: n/a
- haiku_decomposition_used: n/a
- haiku_decomposition_dispatch_count: n/a
- haiku_decomposition_rework_needed: n/a
- adrs_referenced: none
