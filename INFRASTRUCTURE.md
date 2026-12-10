# Infrastructure

Technical infrastructure overview for the Advertisement Platform — how to run it, the services it
depends on, and the environment it expects. See [README.md](README.md) for what the project is.

---

## AI Development Environment

This project is built and maintained with [Claude Code](https://claude.com/claude-code) as an
active part of the engineering process. Claude runs inside its own Docker container, isolated
from the host — normally the first thing to bring up.

### Claude Code

| | |
|---|---|
| Container | `claude-dev` |
| Image | `claude-j25-dev` (built from [`Dockerfile.claude`](Dockerfile.claude)) |
| Mounts | project directory, a per-login `.claude` auth config folder, the host's Maven cache (`~/.m2`), the Docker socket |

```bat
scripts\claude.bat your.email@gmail.com            REM start (or reuse) the container
scripts\claude.bat your.email@gmail.com --update   REM rebuild the image from Dockerfile.claude first
scripts\claude.bat your.email@gmail.com --recreate REM force a fresh container
```

`--update` always reinstalls the newest Claude Code; the Node and Claude Code versions are
`ARG` defaults in [`Dockerfile.claude`](Dockerfile.claude), so a Node/package mismatch fails the
build instead of silently installing an older release.

Chat history and project context are shared across accounts (same mounted project directory);
only the auth config folder is per-account, so switching accounts on rate limits keeps the
conversation going.

### opencode

A second, equally isolated container, `opencode-dev`, runs the open-source
[opencode](https://opencode.ai) CLI against the same mounted project directory — for work with
other model providers (Google AI Studio/Gemini, Groq, OpenRouter, etc., per
[models.dev](https://models.dev)'s provider list).

| | |
|---|---|
| Container | `opencode-dev` |
| Image | `opencode-j25-dev` (built from [`Dockerfile.opencode`](Dockerfile.opencode)) |
| Mounts | project directory, a per-login config folder (covering opencode's own XDG data/config directories), the host's Maven cache (`~/.m2`), the Docker socket |

```bat
scripts\opencode.bat your.email@gmail.com            REM start (or reuse) the container
scripts\opencode.bat your.email@gmail.com --update   REM rebuild the image from Dockerfile.opencode first
scripts\opencode.bat your.email@gmail.com --recreate REM force a fresh container
```

`--update` likewise reinstalls the newest opencode; its Node and opencode versions are `ARG`
defaults in [`Dockerfile.opencode`](Dockerfile.opencode).

Provider credentials are set up interactively on first use via `opencode auth login` inside the
container; the per-login config folder keeps credentials isolated across accounts the same way
`.claude-config-<login>` does for Claude.

Once inside, Claude drives every other block on this page via the scripts under `scripts/` and
the slash commands under `.claude/commands/` — see
[`docs/architecture/architecture-map.html`](docs/architecture/architecture-map.html)'s own Tooling
& Pipelines screen for the full, always-current command/skill/agent list with descriptions, not
restated here.

---

## Starting the Application

**Recommended path:** `bash scripts/deploy-and-run.sh` — reuses
[`scripts/build-and-test.sh`](scripts/build-and-test.sh)'s shared build, starts DB + SeaweedFS + the
app, and waits for a real startup signal before returning.

| | |
|---|---|
| Container | `marketplace-app` |
| App URL | [http://localhost:8081](http://localhost:8081) |
| REST API docs (Swagger UI) | [http://localhost:8081/swagger-ui/index.html](http://localhost:8081/swagger-ui/index.html) — spec JSON at `/v3/api-docs` |

An API key is issued once via `POST /api/api-keys` and cannot be shown again, because only its hash is stored. Swagger UI remembers the entered key in the browser, and a key is revoked via `DELETE /api/api-keys/{id}` (the row is kept, a revoked key no longer authenticates, and it is hidden from the list unless `includeRevoked=true`).

```bash
bash scripts/deploy-and-run.sh                  # reuse the shared build, start everything
bash scripts/deploy-and-run.sh --reset          # wipe DB/SeaweedFS volumes, then rebuild
bash scripts/deploy-and-run.sh --restart-infra  # restart DB + SeaweedFS only
bash scripts/deploy-and-run.sh --from-scratch   # build a real, separately tagged image
bash scripts/deploy-and-run.sh --dev-tools      # also serve the developer-only API flow runner pages at /dev-tools/api-flows/
```

Windows: `scripts\deploy-and-run.bat` (same flags, WSL under the hood).

**Dev mode (run from an IDE instead):** start only the infrastructure, then run the app from your
IDE with the `dev` Spring profile active — connects to `localhost:5432`/`localhost:9000`, app on
[http://localhost:8080](http://localhost:8080).

```bash
docker-compose -f scripts/deploy-and-run/docker-compose.db.yml -f scripts/deploy-and-run/docker-compose.seaweedfs.yml up -d
```

See [`scripts/README.md`](scripts/README.md) for every
flag and the raw
[`docker-compose.app.yml`](scripts/deploy-and-run/docker-compose.app.yml) alternative (port 8080,
no caching/pruning support).

**Local Kubernetes cluster (optional, for verification only):** `bash scripts/k8s.sh` creates or
starts a [`kind`](https://kind.sigs.k8s.io/) cluster, one Docker container, and deploys the
application with its own database and storage into it, beside the Docker Compose setup. It needs
`kubectl` and `kind`, which the Claude Code container image installs. The application runs without
it.

| | |
|---|---|
| Container | `advertisement-control-plane` |
| App URL | [http://localhost:8091](http://localhost:8091), and [https://localhost:8443](https://localhost:8443) with a self-signed certificate |
| Sign-in | works through the HTTP address only, which is the issuer of the cluster's sign-in server |

See [`scripts/k8s/README.md`](scripts/k8s/README.md) for what runs where and in which order.

---

## Local Services

### Docker

| Service | Container | Local link | Solves |
|---|---|---|---|
| Application | `marketplace-app` | [localhost:8081](http://localhost:8081) | the app itself |
| Swagger UI | `marketplace-app` | [localhost:8081/swagger-ui/index.html](http://localhost:8081/swagger-ui/index.html) | interactive REST API docs; the OpenAPI spec is at `/v3/api-docs` |
| API flow runner page | `marketplace-app` | [localhost:8081/dev-tools/api-flows/](http://localhost:8081/dev-tools/api-flows/) | developer-only page that runs API flows; served only after `bash scripts/deploy-and-run.sh --dev-tools` |
| MCP flow runner page | `marketplace-app` | [localhost:8081/dev-tools/api-flows/mcp.html](http://localhost:8081/dev-tools/api-flows/mcp.html) | developer-only page that lists the MCP tools and runs MCP flows; served together with the REST page after `bash scripts/deploy-and-run.sh --dev-tools` |
| SonarQube | `sonarqube` | [localhost:9099](http://localhost:9099) | static analysis / quality gate dashboard |
| Dagu (local CI) | `ci-runner` + `ci-runner-dagu-proxy` | [localhost:8082](http://localhost:8082) | isolated CI pipeline UI (unit/integration/e2e/sonar run history) |
| SeaweedFS master UI | `advertisement-seaweedfs` | [localhost:9333](http://localhost:9333) | SeaweedFS cluster status and volume overview |
| PostgreSQL | `advertisement-db` | `localhost:5432` | application database |
| SeaweedFS (S3-compatible storage) | `advertisement-seaweedfs` | API: `localhost:9000` | photo/attachment storage, emulates Supabase Storage |

### Kubernetes cluster

| Service | Container | Local link | Solves |
|---|---|---|---|
| Application | `advertisement-control-plane` | [localhost:8091](http://localhost:8091) | the app as deployed by `bash scripts/k8s.sh`; also `https://localhost:8443` with a self-signed certificate |
| Swagger UI | `advertisement-control-plane` | [localhost:8091/swagger-ui/index.html](http://localhost:8091/swagger-ui/index.html) | interactive REST API docs of the app in the cluster |
| API flow runner page | `advertisement-control-plane` | [localhost:8091/dev-tools/api-flows/](http://localhost:8091/dev-tools/api-flows/) | developer-only page that runs API flows against the cluster |
| MCP flow runner page | `advertisement-control-plane` | [localhost:8091/dev-tools/api-flows/mcp.html](http://localhost:8091/dev-tools/api-flows/mcp.html) | developer-only page that lists the MCP tools and runs MCP flows against the cluster |
| Headlamp | `advertisement-control-plane` | [localhost:8466](http://localhost:8466) | web interface to the local cluster, without a login: whoever opens it controls that cluster |
| SeaweedFS master UI | `advertisement-control-plane` | [s3-admin.localhost:8091](http://s3-admin.localhost:8091) | status and volumes of the cluster's storage, without a login |
| SeaweedFS (S3-compatible storage) | `advertisement-control-plane` | API: `localhost:9091` | the cluster's photo/attachment storage |

```mermaid
flowchart LR
  Claude["claude-dev (Claude Code CLI)"]
  Claude -->|scripts/deploy-and-run.sh| App["marketplace-app :8081"]
  App --> DB[("advertisement-db PostgreSQL")]
  App --> SeaweedFS[("advertisement-seaweedfs S3 gateway")]
  Claude -->|scripts/sonar.sh| Sonar["sonarqube :9099"]
  Claude -->|scripts/ci.sh| Dagu["ci-runner via proxy :8082"]
  Claude -->|scripts/k8s.sh| Cluster["advertisement-control-plane: app :8091 and :8443, Headlamp :8466"]
```

## Quickstart — start everything

| Step | Linux / WSL | Windows |
|---|---|---|
| 1. AI dev container | — | `scripts\claude.bat your.email@gmail.com` |
| 2. DB + SeaweedFS + app | `bash scripts/deploy-and-run.sh` | `scripts\deploy-and-run.bat` |
| 3. SonarQube analysis + dashboard | `bash scripts/sonar.sh` | `scripts\sonar.bat` |
| 4. Isolated CI pipeline + Dagu UI | `bash scripts/ci.sh` | `scripts\ci.bat` |
| 5. End-to-end tests against the running app | `bash scripts/playwright.sh` | `scripts\playwright.bat` |
| 6. Local Kubernetes cluster (optional) | `bash scripts/k8s.sh` | — |

Every `.bat` entry point delegates to the same `.sh` script via WSL — same flags, same behavior.

Running `deploy-and-run.sh`/`.bat` then `playwright.sh`/`.bat` is already a complete, working test
environment — real Postgres, real SeaweedFS, a real production-mode build, and a full browser-driven
end-to-end suite — with no extra setup.

To reset application data without restarting anything: `bash scripts/reset.sh` /
`scripts\reset.bat` (recreates the empty schema via `scripts/deploy-and-run/reset.sh`, the app applies every changelog again at its next start, doesn't touch
SeaweedFS volumes).

To bring the Docker host to a clean state before a full run: `bash scripts/docker-clean.sh` /
`scripts\docker-clean.bat` removes the project containers only; the volume and cache scopes are
opt-in flags, and `--dry-run --all` prints what each would remove without removing anything. The
working session's own container is never touched.

---

## Environment Variables

Key variables used by the application.
* For **local Docker testing**, configure them in `scripts/deploy-and-run/docker-compose.app.yml`.
* For **production**, set them directly in the hosting provider's dashboard/secrets manager.
* Behind a reverse proxy, the `prod` profile takes the client address and the scheme from its
  `X-Forwarded-*` headers only when the proxy has an internal address; a proxy with a public one must
  be added through `SERVER_TOMCAT_REMOTEIP_INTERNALPROXIES`, and the `Forwarded` header is not read.

| Variable | Description | Example |
|---|---|---|
| `DB_HOST` | PostgreSQL host | `db` / a managed Postgres hostname |
| `DB_PORT` | PostgreSQL port | `5432` |
| `DB_NAME` | Database name | `experiments` |
| `DB_USER` | Database user | `experiments_user` |
| `DB_PASSWORD` | Database password | — |
| `DB_SSL_PARAMS` | Optional SSL query params | `?sslmode=require` |
| `S3_ENDPOINT` | S3-compatible storage endpoint | `http://seaweedfs:9000` |
| `S3_BUCKET` | Bucket name | `advertisement` |
| `S3_ACCESS_KEY` | S3 access key | — |
| `S3_SECRET_KEY` | S3 secret key | — |
| `S3_REGION` | S3 region | `us-east-1` / `auto` |
| `S3_PUBLIC_URL` | Public base URL for file access | `http://localhost:9000/advertisement` |
| `APP_PUBLIC_URL` | Public base URL of the app itself — used to build absolute deep-link/OG/sitemap URLs; required in the `prod` profile (the app does not start without it) | `http://localhost:8080` |
| `ADMIN_EMAIL` | The address of the administrator the application creates once, on a database with no accounts, together with `ADMIN_PASSWORD_HASH`; required in the `prod` profile (the app does not start without it). Registration never creates an administrator, a further one is made by an administrator | `admin.en@example.com` |
| `ADMIN_PASSWORD_HASH` | The bcrypt hash of that administrator's password, never the password itself; required in the `prod` profile. Make it with `htpasswd -bnBC 10 "" '<password>' \| tr -d ':\n'`; in the repo-root `.env` put the hash in single quotes, in a Compose file write each `$` as `$$` | the bcrypt hash of the `.env` development password |
| `AUTH_ISSUER` | The public address of the application as seen by browsers and clients; it is the issuer of every sign-in pass, so it must not change once passes exist; required in the `prod` profile, `run.sh` defaults it to the public address | `http://localhost:8080` |
| `AUTH_INTERNAL_BASE_URL` | Optional; the address the application uses to reach its own sign-in endpoints, defaults to the issuer; `run.sh` sets the container's own port | `http://localhost:8080` |
| `AUTH_SIGNING_KEY` | The Base64 of the PKCS#8 RSA private key that signs the passes; required in the `prod` profile. Make it with `openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 \| openssl pkcs8 -topk8 -nocrypt -outform DER \| base64 -w0` | the development key of the repo-root `.env` |
| `AUTH_SIGNING_KEY_ID` | The `kid` that names that key in the published key set; required in the `prod` profile | `dev-signing-key-1` |
| `AUTH_SITE_CLIENT_SECRET` | The secret of the site's own client of the sign-in server; the server stores its hash at start and the site signs in with it; required in the `prod` profile | the development value of the repo-root `.env` |
| `AUTH_SERVER_ENABLED` | Optional; whether this application runs its own sign-in server (`true`, the default). Set `false` when `AUTH_ISSUER` names an external issuer, which the REST API then only trusts | `true` (default) |
| `AUTH_ACCESS_TOKEN_TTL` | Optional; lifetime of an access token | `15m` (default) |
| `AUTH_REFRESH_TOKEN_TTL` | Optional; lifetime of a refresh token | `30d` (default) |
| `MARKETPLACE_REGISTRATION_MAXPERHOUR` | Optional. Successful registrations allowed per client address per hour (`marketplace.registration.max-per-hour`); `run.sh` sets it to 100000 on the container it starts | `10` |
| `MARKETPLACE_RATELIMIT_SHARED` | Optional. `true` keeps the counters of the limits in the database, so a limit holds for every instance of the application; the application refuses to start when it is `true` and `counter-spring-boot-starter` is not installed; the cluster manifests set it | `false` |

---

## Running Without Docker

Requires a running PostgreSQL instance and a running SeaweedFS instance (or any S3-compatible storage)
matching the
[`application-dev.yml`](marketplace-app/src/main/resources/application-dev.yml) config.

```bash
git clone https://github.com/OstMutant/Advertisement.git
cd Advertisement
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```
