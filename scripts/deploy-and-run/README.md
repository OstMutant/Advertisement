# deploy-and-run

The local prod-simulation deploy pipeline: starts the application alongside PostgreSQL and SeaweedFS,
so the full stack runs the same way locally as it would in a real deployment (production Vaadin
bundle, real Postgres, real S3-compatible storage) — without needing a hosted environment. Also
owns this project's shared local infrastructure (the raw `docker-compose*.yml` files for DB/SeaweedFS/
app, usable independently of the deploy pipeline itself) and the database-reset script
([`reset.sh`](reset.sh)).

## Administrator account for automation

The repo-root [`.env`](../../.env) holds `ADMIN_EMAIL` and `ADMIN_PASSWORD`: the account that automation (the Postman collection, the API flow runner, and in value the Playwright `adminEn` user) registers first after a database reset, which makes it `ADMIN`. They are development values: tooling reads both, and the prod profile of the application reads `ADMIN_EMAIL` (`run.sh` passes it to the container) to decide which address registers as administrator. Never use them on a real deployment.

## Flow

Two independent entry points: [`run.sh`](run.sh) (full deploy pipeline) and
[`reset.sh`](reset.sh) (standalone DB reset) — [`reset.sh`](reset.sh) is also invoked internally by
[`run.sh`](run.sh) itself (`--reset-only-db`) and by [`playwright/run.sh`](../../playwright/run.sh), but
it's a real, independently runnable entry point on its own too, not just an internal helper.

### Deploy pipeline ([`run.sh`](run.sh))

```mermaid
flowchart TD
    A[run.sh] --> B{mode?}
    B -->|--reset| B1[remove containers + volumes] --> C
    B -->|--restart-infra| B2[remove db+seaweedfs containers, volumes kept] --> C
    B -->|default| C[start infra: pull images, start db+seaweedfs, wait, configure SeaweedFS bucket]
    C --> D{--reset-only-db?}
    D -->|yes| D1[reset.sh --container DB_CONTAINER] --> E
    D -->|no| E{--from-scratch?}
    E -->|no| E3{--reuse-jar?}
    E3 -->|yes| G
    E3 -->|no| E2{--with-tests?}
    E2 -->|yes| E1a[build-and-test.sh --unit --integration] --> G
    E2 -->|no| E1b[build-and-test.sh --no-unit --no-integration] --> G
    E -->|yes| F2[build repo-root Dockerfile, full multi-stage, real tagged image] --> G
    G[start app container with MARKETPLACE_DEV_TOOLS_ENABLED=true when --dev-tools and Spring Security DEBUG logging when --security-debug, wait for Started Application]
    G --> H{Liquibase checksum mismatch?}
    H -->|yes| H1[reset infra, restart app, retry once] --> I[app ready on APP_PORT]
    H -->|no| H2{started in time?}
    H2 -->|yes| I
    H2 -->|no| Z[exit 1]
```

See [`run.sh`](run.sh)'s own header for the default-vs-`--from-scratch` behavior and
[`DECISIONS.md`](../DECISIONS.md) for the design rationale.

### Standalone DB reset ([`reset.sh`](reset.sh))

```mermaid
flowchart TD
    A[reset.sh] --> R1{DB container exists?}
    R1 -->|yes| P{carries the project label?}
    P -->|no| Z[exit 1, database not reset]
    P -->|yes| R2{running?}
    R2 -->|yes| R4[docker exec psql -f reset-clean.sql]
    R2 -->|no| R3a[docker start, wait pg_isready] --> R4
    R1 -->|no| D{default container name?}
    D -->|no| Z
    D -->|yes| R3b[docker compose up -d, wait pg_isready] --> R4
    R4 --> R5[public schema recreated empty]
```

### Raw docker-compose files (no script entry point)

[`docker-compose.db.yml`](docker-compose.db.yml) / [`docker-compose.seaweedfs.yml`](docker-compose.seaweedfs.yml) /
[`docker-compose.app.yml`](docker-compose.app.yml) aren't invoked by either script above — see each
file's own header for what it's for and its exact invocation.
