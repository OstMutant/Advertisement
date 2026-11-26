#!/usr/bin/env bash
# ── Header ──────────────────────────────────────────────────────────────────
# Description: Deploys the application with its base services (PostgreSQL and SeaweedFS) into the
#   local kind cluster, for verification only, then checks that PostgreSQL answers "SELECT 1", that the
#   SeaweedFS shell lists the bucket and that the application answers GET /health. Acts only on cluster
#   "advertisement" (context kind-advertisement, node container advertisement-control-plane), namespace
#   advertisement-dev, and first brings up whatever of these is missing or stopped.
# Usage: bash scripts/k8s.sh -- builds, deploys and checks; takes no arguments, safe to repeat.
# Uses: bash, kind, docker, docker buildx (through the shared helper that installs it when missing),
#   kubectl, curl, python3, sed, grep, the shared project-label, image-pull and Docker-plugin helpers.
# Env: the script reads none itself; KUBECONFIG, honoured by kind and kubectl, selects the kubeconfig
#   file that is written and used.
# Input: the repo-root .env (PROJECT_LABEL, POSTGRES_IMAGE, DB_NAME, DB_USER, DB_PASSWORD,
#   S3_ACCESS_KEY, S3_SECRET_KEY, S3_BUCKET, S3_REGION, ADMIN_EMAIL, ADMIN_PASSWORD_HASH), the
#   SeaweedFS image tag in the SeaweedFS Compose file, the cluster configuration beside this file, the
#   manifests in base/, the root Dockerfile with the repo source it builds.
# Outputs: the cluster created if missing, its node container started if stopped, its kubeconfig
#   entry written again and made the current context, the namespace created if missing; the image
#   "advertisement-marketplace-app" built (tags "k8s" and its image id) and loaded into the cluster;
#   Secrets "db", "seaweedfs" and "app" (values from .env, handed over through owner-only temporary
#   files removed on exit), StatefulSets "db" and "seaweedfs", Deployment "app", their Services, Job
#   "seaweedfs-bucket" (deleted and created again on every run); the application on
#   http://localhost:8091 and the S3 port on 9091; progress and check results on stdout, errors, the
#   log of a bucket Job that did not complete and of an application that did not start on stderr. Waits
#   up to 120 s for the cluster API, then up to 120 s for the node, and up to 300 s for each rollout
#   and for the Job. A changed database name, user or password is not applied to an existing database
#   volume. A changed Secret restarts no pod, so a running SeaweedFS or application keeps the previous
#   values until its pod restarts; a previous bucket stays.
# Returns: 0 when everything is deployed and passes its checks; 1 on a missing setting, arguments
#   given, an existing cluster without the port mappings, a cluster API not ready in time, an
#   incomplete bucket Job, an application that does not start or a failed check; otherwise the failing
#   command's status.
# ────────────────────────────────────────────────────────────────────────────
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
BASE="$ROOT/scripts/k8s/base"
source "$ROOT/scripts/utils/project-label.sh"
source "$ROOT/scripts/utils/docker-pull-retry.sh"
source "$ROOT/scripts/utils/ensure-docker-plugins.sh"
CLUSTER=advertisement
CONTEXT="kind-$CLUSTER"
NODE="$CLUSTER-control-plane"
NAMESPACE=advertisement-dev
ROLLOUT_TIMEOUT=300s
API_TIMEOUT_SECONDS=120
APP_IMAGE_NAME=advertisement-marketplace-app
APP_URL=http://localhost:8091

fail() { echo "ERROR: $*" >&2; exit 1; }
kc() { kubectl --context "$CONTEXT" --namespace "$NAMESPACE" "$@"; }

# Prints the first .env value of a key without trailing CR or surrounding single quotes; fails if it is missing or empty.
env_value() {
  local value
  value="$(grep -E "^$1=" "$ROOT/.env" | head -1 | cut -d= -f2- || true)"
  value="${value%$'\r'}"
  [[ "$value" =~ ^\'(.*)\'$ ]] && value="${BASH_REMATCH[1]}"
  [ -n "$value" ] || fail "$1 is missing in the repo-root .env"
  printf '%s' "$value"
}

# Fails unless the node container publishes the node port on the expected loopback port.
require_port() {
  local published
  published="$(docker port "$NODE" "$1/tcp" 2>/dev/null || true)"
  [ "$published" = "127.0.0.1:$2" ] ||
    fail "cluster $CLUSTER does not publish node port $1 on 127.0.0.1:$2; delete it (kind delete cluster --name $CLUSTER, its data is lost) and run this script again"
}

# Creates or starts the cluster if needed, exports its kubeconfig, waits for the API and node (fails on timeout), creates a missing namespace.
ensure_cluster() {
  local clusters running namespace end
  clusters="$(kind get clusters)"
  grep -qx "$CLUSTER" <<<"$clusters" || kind create cluster --name "$CLUSTER" --config "$ROOT/scripts/k8s/kind-cluster.yaml"
  running="$(docker inspect -f '{{.State.Running}}' "$NODE")"
  [ "$running" = "true" ] || docker start "$NODE"
  require_port 30080 8091
  require_port 30090 9091
  kind export kubeconfig --name "$CLUSTER"
  end=$((SECONDS + API_TIMEOUT_SECONDS))
  until kc get --raw=/readyz >/dev/null 2>&1; do
    [ $SECONDS -lt $end ] || fail "the cluster API is not ready within ${API_TIMEOUT_SECONDS}s"
    sleep 1
  done
  kc wait --for=condition=Ready "node/$NODE" --timeout="${API_TIMEOUT_SECONDS}s"
  namespace="$(kc get namespace "$NAMESPACE" --ignore-not-found -o name)"
  [ -n "$namespace" ] || kc create namespace "$NAMESPACE"
}

[ $# -eq 0 ] || fail "this script takes no arguments"

POSTGRES_IMAGE="$(env_value POSTGRES_IMAGE)"
DB_NAME="$(env_value DB_NAME)"
DB_USER="$(env_value DB_USER)"
DB_PASSWORD="$(env_value DB_PASSWORD)"
S3_ACCESS_KEY="$(env_value S3_ACCESS_KEY)"
S3_SECRET_KEY="$(env_value S3_SECRET_KEY)"
S3_BUCKET="$(env_value S3_BUCKET)"
S3_REGION="$(env_value S3_REGION)"
ADMIN_EMAIL="$(env_value ADMIN_EMAIL)"
ADMIN_PASSWORD_HASH="$(env_value ADMIN_PASSWORD_HASH)"
SEAWEEDFS_IMAGE="$(sed -n 's/^x-seaweedfs-image: &seaweedfs_image //p' "$ROOT/scripts/deploy-and-run/docker-compose.seaweedfs.yml" | tr -d '\r')"
[ -n "$SEAWEEDFS_IMAGE" ] || fail "SeaweedFS image tag not found in the SeaweedFS Compose file"

echo "=== Cluster ==="
ensure_cluster

umask 077
SECRETS_DIR="$(mktemp -d)"
trap 'rm -rf "$SECRETS_DIR"' EXIT

# Creates or updates one Secret with one key per file (name = key, content = value), so no value appears on a command line.
apply_secret() {
  local name="$1" file args=()
  for file in "$SECRETS_DIR/$name"/*; do
    args+=("--from-file=$file")
  done
  kc create secret generic "$name" "${args[@]}" --dry-run=client -o yaml | kc apply --server-side -f -
}

apply_manifest() {
  sed -e "s|\${POSTGRES_IMAGE}|$POSTGRES_IMAGE|g" -e "s|\${SEAWEEDFS_IMAGE}|$SEAWEEDFS_IMAGE|g" \
    -e "s|\${APP_IMAGE}|${APP_IMAGE:-}|g" -e "s|\${S3_REGION}|$S3_REGION|g" "$BASE/$1" | kc apply -f -
}

echo "=== Image ==="
ensure_buildx
docker_pull_missing_bases "$ROOT/Dockerfile"
# Without provenance data an unchanged build keeps its image id, so the pod is not restarted.
docker build --provenance=false --label "$PROJECT_LABEL" -f "$ROOT/Dockerfile" -t "$APP_IMAGE_NAME:k8s" "$ROOT"
IMAGE_ID="$(docker image inspect -f '{{.Id}}' "$APP_IMAGE_NAME:k8s")"
IMAGE_ID="${IMAGE_ID#sha256:}"
APP_IMAGE="$APP_IMAGE_NAME:${IMAGE_ID:0:12}"
docker tag "$APP_IMAGE_NAME:k8s" "$APP_IMAGE"
kind load docker-image "$APP_IMAGE" --name "$CLUSTER"

echo "=== Secrets ==="
mkdir "$SECRETS_DIR/db" "$SECRETS_DIR/seaweedfs" "$SECRETS_DIR/app"
printf '%s' "$ADMIN_EMAIL" > "$SECRETS_DIR/app/ADMIN_EMAIL"
printf '%s' "$ADMIN_PASSWORD_HASH" > "$SECRETS_DIR/app/ADMIN_PASSWORD_HASH"
printf '%s' "$DB_NAME" > "$SECRETS_DIR/db/POSTGRES_DB"
printf '%s' "$DB_USER" > "$SECRETS_DIR/db/POSTGRES_USER"
printf '%s' "$DB_PASSWORD" > "$SECRETS_DIR/db/POSTGRES_PASSWORD"
printf '%s' "$S3_ACCESS_KEY" > "$SECRETS_DIR/seaweedfs/S3_ACCESS_KEY"
printf '%s' "$S3_SECRET_KEY" > "$SECRETS_DIR/seaweedfs/S3_SECRET_KEY"
printf '%s' "$S3_BUCKET" > "$SECRETS_DIR/seaweedfs/S3_BUCKET"
# SeaweedFS identities: an admin with the configured keys, anonymous read of the bucket.
AK="$S3_ACCESS_KEY" SK="$S3_SECRET_KEY" BK="$S3_BUCKET" python3 -I -c '
import json, os
admin = {"name": "admin", "credentials": [{"accessKey": os.environ["AK"], "secretKey": os.environ["SK"]}],
         "actions": ["Admin", "Read", "Write", "List", "Tagging"]}
anonymous = {"name": "anonymous", "actions": ["Read:" + os.environ["BK"]]}
print(json.dumps({"identities": [admin, anonymous]}))
' > "$SECRETS_DIR/seaweedfs/s3.json"
apply_secret db
apply_secret seaweedfs
apply_secret app

echo "=== Services ==="
apply_manifest postgres.yaml
apply_manifest seaweedfs.yaml
kc rollout status statefulset/db --timeout="$ROLLOUT_TIMEOUT"
kc rollout status statefulset/seaweedfs --timeout="$ROLLOUT_TIMEOUT"

echo "=== Bucket ==="
kc delete job seaweedfs-bucket --ignore-not-found
apply_manifest seaweedfs-bucket-job.yaml
if ! kc wait --for=condition=complete job/seaweedfs-bucket --timeout="$ROLLOUT_TIMEOUT"; then
  kc logs job/seaweedfs-bucket >&2 || true
  fail "the bucket Job did not complete"
fi

echo "=== Checks ==="
ANSWER="$(kc exec db-0 -- sh -c 'psql -h 127.0.0.1 -U "$POSTGRES_USER" -d "$POSTGRES_DB" -tAc "SELECT 1"')"
[ "$ANSWER" = "1" ] || fail "PostgreSQL query returned: $ANSWER"
echo "PostgreSQL answers a query."
BUCKETS="$(kc exec seaweedfs-0 -- sh -c 'echo s3.bucket.list | weed shell -master=seaweedfs:9333' 2>&1)"
grep -qE "(^|[[:space:]])${S3_BUCKET}([[:space:]]|$)" <<<"$BUCKETS" || fail "bucket $S3_BUCKET is not listed: $BUCKETS"
echo "SeaweedFS lists bucket $S3_BUCKET."

echo "=== Application ==="
apply_manifest app.yaml
if ! kc rollout status deployment/app --timeout="$ROLLOUT_TIMEOUT"; then
  kc logs deployment/app --tail=60 >&2 || true
  fail "the application did not start"
fi
curl -sS --fail --max-time 10 -o /dev/null "$APP_URL/health" || fail "the application does not answer $APP_URL/health"
echo "The application answers $APP_URL/health."
