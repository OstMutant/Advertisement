# Kubernetes

Kubernetes runs containers on a cluster and restarts, connects and scales them. This project uses it
as an optional layer, to verify the application and its base services on a local `kind` (Kubernetes in
Docker) cluster; the application runs without it.

## Where it runs

The whole cluster is one Docker container, `advertisement-control-plane`: a Kubernetes node that
`kind` runs inside Docker. The application, its services and the cluster components are pods inside it, so
Docker lists only that container.

`kubectl`, `kind` and the script run outside it and send requests to the cluster's API; nothing is
typed into the node. To list the pods:

```bash
kubectl --context kind-advertisement get pods -A
```

Without `kubectl` on your machine, the node has its own: in Docker Desktop open the container's
**Exec** tab and run `kubectl --kubeconfig /etc/kubernetes/admin.conf get pods -A`.

## Choosing between Docker Compose and the cluster

There is no switch in the application: the script you run decides. Both can run side by side, each
with its own database and storage. Addresses: [`INFRASTRUCTURE.md`](../../INFRASTRUCTURE.md).

| | Docker Compose | Cluster |
|---|---|---|
| Start | `bash scripts/deploy-and-run.sh` | `bash scripts/k8s.sh` |
| In Docker | one container per service | one node container holding everything |
| Requests reach the application | directly | through the ingress controller |
| Application instances | one | two, three under load |
| Database migrations | run by the application at start | run by a Job before the application |
| Limits | counted in the memory of each instance | counted in one table of the database, so one limit for every instance |
| MCP server | keeps sessions | keeps no sessions |

## Browser tests against the cluster

```bash
APP_URL=http://localhost:8091 APP_CONTAINER=advertisement-control-plane DB_PORT=1 \
  bash scripts/playwright.sh e2e --full --ux
```

`APP_CONTAINER` names the node container, which passes the runner's check for a running
application. `DB_PORT=1` matches no container, so the runner skips its database reset and prints a
warning: the cluster database keeps its data between runs.

The run writes the same report and run log as a run against Docker Compose (see the `Outputs` of
[`playwright/run.sh`](../../playwright/run.sh)), so each run overwrites the previous one. Both use
the same test container by default: do not run them at the same time.

The application logs are not copied. Read them right after the run, as they are gone once a pod is
replaced:

```bash
kubectl --context kind-advertisement -n advertisement-dev logs <pod>
```

Unit tests, integration tests, Sonar and the run history belong to the local CI, which does not use
the cluster.

## Checking the manifests without a cluster

```bash
bash scripts/k8s/check-manifests.sh
```

It renders the Kustomize folders and validates every object strictly against the Kubernetes schemas
of the node image's version, so an unknown field or a wrong type is found before a deployment. It
needs no cluster and installs `kubectl` and `kubeconform` on first use. The local CI runs it as the
stage `manifests`.

## Stopping the cluster

```bash
docker stop advertisement-control-plane
```

The data stays, and the next `bash scripts/k8s.sh` starts the node again.

## Flow

Entry point: [`scripts/k8s.sh`](../k8s.sh).

```bash
bash scripts/k8s.sh
```

The manifests are applied only through the script, never one by one: some are
[Kustomize](https://kustomize.io/) folders it renders first, the others are plain files.

```mermaid
flowchart TD
    A([k8s.sh]) --> B[run.sh]
    B --> C[/repo-root .env and<br/>SeaweedFS Compose file/]
    C --> E0{cluster exists?}
    E0 -->|no| M[/kind-cluster.yaml/]
    M --> M2[create the cluster]
    M2 --> D
    E0 -->|yes| D[start the node if stopped,<br/>create missing namespaces]
    D --> N[/root Dockerfile/]
    N --> O[build the image and<br/>load it into the cluster]
    O --> T[apply ingress/traefik.yaml<br/>and wait for it]
    T --> E[create or update Secrets<br/>and the certificate]
    E --> F[apply services/]
    F --> H[wait for both<br/>StatefulSets]
    H --> I[apply services/seaweedfs-bucket-job.yaml]
    I --> J[wait for the Job]
    J --> K[check database and bucket]
    K --> R[/base//]
    R --> M1{a migration Job exists?}
    M1 -->|yes| M1w{ended within<br/>the wait?}
    M1w -->|no| M1s([stop: the Job is<br/>left to run])
    M1w -->|yes| M2b[delete it]
    M1 -->|no| M3
    M2b --> M3[apply the settings and the migration<br/>Job of overlays/dev/]
    M3 --> M4{Job succeeded?}
    M4 -->|no| M5([stop: the application<br/>is not changed])
    M4 -->|yes| P[apply overlays/dev/]
    P --> Q[wait for the rollout, check the budget,<br/>refused callers, the application over HTTP and HTTPS]
    Q --> V[apply metrics-server/, wait for usage<br/>figures and the autoscaler's readings]
    V --> W[apply headlamp/ and check it]
    W --> S[/base/ with overlays/prod//]
    S --> U[dry run on the cluster]
    U --> L([application running<br/>in advertisement-dev])
```

## A migration stopped halfway

A migration that does not complete stops the script and saves the full log of the Job in `scripts/logs/k8s/migrate-<time>.log`.

If a later migration fails with `Could not acquire change log lock` and no Job is running, release the
lock and run the script again:

```bash
kubectl --context kind-advertisement -n advertisement-dev exec db-0 -- sh -c \
  'psql -h 127.0.0.1 -U "$POSTGRES_USER" -d "$POSTGRES_DB" -c "UPDATE databasechangeloglock SET locked = false, lockgranted = NULL, lockedby = NULL"'
```
