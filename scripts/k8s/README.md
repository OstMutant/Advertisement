# Kubernetes

Kubernetes runs containers on a cluster and restarts, connects and scales them. This project uses it
as an optional layer, to verify the application's base services on a local `kind` (Kubernetes in
Docker) cluster; the application runs without it.

## Flow

Entry point: [`scripts/k8s.sh`](../k8s.sh).

```bash
bash scripts/k8s.sh
```

The manifests are applied only through the script, never one by one.

```mermaid
flowchart TD
    A([k8s.sh]) --> B[run.sh]
    B --> C[/repo-root .env and<br/>SeaweedFS Compose file/]
    C --> D[create or start what is missing:<br/>cluster, node, namespace]
    D --> E[create or update<br/>Secrets]
    E --> F[apply base/postgres.yaml]
    F --> G[apply base/seaweedfs.yaml]
    G --> H[wait for both<br/>StatefulSets]
    H --> I[apply base/seaweedfs-bucket-job.yaml]
    I --> J[wait for the Job]
    J --> K[check database and bucket]
    K --> L([base services running<br/>in advertisement-dev])
```
