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
    M1 -->|yes| M2b[wait for it to end,<br/>delete it]
    M1 -->|no| M3
    M2b --> M3[apply the settings and the migration<br/>Job of overlays/dev/]
    M3 --> M4{Job succeeded?}
    M4 -->|no| M5([stop: the application<br/>is not changed])
    M4 -->|yes| P[apply overlays/dev/]
    P --> Q[wait for the rollout, check the<br/>application over HTTP and HTTPS]
    Q --> V[apply metrics-server/ and wait<br/>for usage figures]
    V --> W[apply headlamp/ and check it]
    W --> S[/base/ with overlays/prod//]
    S --> U[dry run on the cluster]
    U --> L([application running<br/>in advertisement-dev])
```

## A migration stopped halfway

A migration Job that is killed while it changes the schema can leave the migration lock taken. This
can stay unnoticed until a later Job has a change to apply and fails; its log names the holder
(`Could not acquire change log lock`). After making sure no Job is running, release the lock and run
the script again:

```bash
kubectl --context kind-advertisement -n advertisement-dev exec db-0 -- sh -c \
  'psql -h 127.0.0.1 -U "$POSTGRES_USER" -d "$POSTGRES_DB" -c "UPDATE databasechangeloglock SET locked = false, lockgranted = NULL, lockedby = NULL"'
```
