#!/usr/bin/env bash
# ── Header ──────────────────────────────────────────────────────────────────
# Description: Deploys the application with its base services (PostgreSQL and SeaweedFS) and an ingress
#   controller into the local kind cluster, for verification only. It checks that PostgreSQL answers
#   "SELECT 1" and that the SeaweedFS shell lists the bucket, then runs the database migrations in a
#   Job (after waiting for one still running) and changes the application only after it succeeded, and
#   checks that the application answers GET /readyz through the ingress over plain HTTP and over HTTPS
#   (with the certificate of the Secret "app-tls"), that the disruption budget allows one pod to be
#   taken down, that other pods are refused the database, the storage and the application's ports, that the ingress spreads new users over two pods and keeps each on one, that MCP calls without a session are answered, that the SeaweedFS master UI
#   answers on http://s3-admin.localhost:8091, that the session cookie over HTTPS is Secure, that the
#   plain-HTTP port gives no Prometheus metrics, that the plain-HTTP address is the issuer of the
#   sign-in server and the site's sign-in goes to it, and that the cluster accepts the production-like
#   overlay in a dry run. It also installs the metrics-server and the web interface Headlamp (no login,
#   full control of the cluster), and checks that node usage figures are served, that the autoscaler
#   reads the CPU and memory use of the application pods, that Headlamp lists
#   the namespaces and that a pod of the cluster cannot reach it. In Kubernetes it acts only on cluster
#   "advertisement" (context kind-advertisement, node container advertisement-control-plane):
#   namespaces advertisement-dev, traefik and headlamp, the metrics-server in "kube-system", the
#   cluster-wide access objects, IngressClass and APIService these components need, and a dry run in
#   "default"; first brings up whatever of the cluster, node and namespaces is missing or stopped.
#   After every check passed it removes the settings objects no workload reads and the application
#   images of earlier runs.
# Usage: bash scripts/k8s.sh -- builds, deploys and checks; takes no arguments, safe to repeat.
# Uses: scripts/utils/agentic-output.sh (the result blocks), scripts/utils/env-file.sh (read_env_value),
#   scripts/utils/seaweedfs-bucket.sh (run by the bucket Job), bash, kind, docker, docker buildx
#   (through the shared helper that installs it when missing), kubectl, curl, openssl, sed, awk, grep,
#   head, cut, tail, tr, base64, mktemp, the shared project-label, image-pull, Docker-plugin and
#   SeaweedFS-settings helpers.
# Env: the script reads none itself; KUBECONFIG, honoured by kind and kubectl, selects the kubeconfig
#   file that is written and used.
# Input: the repo-root .env (PROJECT_LABEL, POSTGRES_IMAGE, DB_NAME, DB_USER, DB_PASSWORD,
#   S3_ACCESS_KEY, S3_SECRET_KEY, S3_BUCKET, S3_REGION, ADMIN_EMAIL, ADMIN_PASSWORD_HASH,
#   AUTH_SIGNING_KEY, AUTH_SIGNING_KEY_ID, AUTH_SITE_CLIENT_SECRET), the
#   SeaweedFS image tag in the SeaweedFS Compose file, the cluster configuration beside this file, the
#   manifests in base/, overlays/, services/, ingress/, metrics-server/ and headlamp/, the pod network
#   in the ConfigMap "kubeadm-config" of "kube-system", the root Dockerfile with the repo source it
#   builds.
# Outputs: one AGENTIC_SUCCESS_BLOCK line on stdout after each step, or an AGENTIC_ERROR_BLOCK line for
#   the step that failed; the ConfigMap "seaweedfs-bucket-script"; the cluster created if missing, its
#   node container started if stopped, its kubeconfig entry written again and made the current context,
#   the namespaces created if missing; docker buildx installed into ~/.docker/cli-plugins/ and the
#   Dockerfile's base images pulled if missing; the image "advertisement-marketplace-app" built (tags
#   "k8s" and the first 12 characters of its image id) and loaded into the cluster; after every check
#   passed, the earlier tags of that image removed here and in the node; the ingress controller, the
#   metrics-server and Headlamp (on http://localhost:8466); Secrets "db", "storage" and "app" (values
#   from .env, handed over through owner-only temporary files removed on exit) and "app-tls" (a
#   self-signed certificate for localhost, created when missing or expiring within 30 days),
#   StatefulSets "db" and "seaweedfs", Deployment "app" with its PodDisruptionBudget and
#   HorizontalPodAutoscaler, the network policies of the application and the services, their Services, the Ingresses, a ConfigMap
#   "app-config-<hash>" (the ones neither workload reads are removed), Job "seaweedfs-bucket" and Job
#   "migrate" (both replaced by a new one on every run); the database schema brought up to date by the
#   Job "migrate", with the administrator account created while the user table is empty; the
#   application on http://localhost:8091 and https://localhost:8443, the S3 port on 9091, the SeaweedFS
#   master UI on http://s3-admin.localhost:8091; progress and check results on stdout, errors, the log
#   of a bucket or migration Job that did not complete and of an application or component that did not
#   start on stderr; the full log and description of a migration Job that did not complete in
#   scripts/logs/k8s/migrate-<time>.log. Waits up to 120 s for the cluster API, then up to 120 s for the node, up to 300 s
#   for each rollout and for the bucket Job, up to 1320 s for the migration Job and as long again for
#   one still running, up to 300 s for its removal, up to 120 s for the usage figures and as long for
#   the autoscaler's readings, up to 60 s for the disruption budget, and starts
#   retries of each checked address for up to 60 s (10 s per attempt), as long for pods to be refused
#   by Headlamp. A changed Secret "db", "storage" or "app" replaces the pods that read it; a changed
#   database name, user or password, or administrator email or password hash, is not applied to an
#   existing database volume; a previous bucket stays.
# Returns: 0 when everything is deployed and passes its checks; 1 on a missing setting or SeaweedFS
#   image tag, arguments given, an existing cluster without the port mappings, a cluster API not ready
#   in time, an incomplete bucket Job, a migration Job that fails or does not end in time (an earlier
#   one still running is left to run), an application or component that does not start, usage figures
#   or the autoscaler's readings not served in time or a failed check; otherwise the failing command's status.
# ────────────────────────────────────────────────────────────────────────────
set -euo pipefail
SECONDS=0

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
K8S="$ROOT/scripts/k8s"
source "$ROOT/scripts/utils/agentic-output.sh"
source "$ROOT/scripts/utils/env-file.sh"
source "$ROOT/scripts/utils/project-label.sh"
source "$ROOT/scripts/utils/docker-pull-retry.sh"
source "$ROOT/scripts/utils/ensure-docker-plugins.sh"
source "$ROOT/scripts/utils/seaweedfs-s3-config.sh"
CLUSTER=advertisement
CONTEXT="kind-$CLUSTER"
NODE="$CLUSTER-control-plane"
NAMESPACE=advertisement-dev
ROLLOUT_TIMEOUT=300s
API_TIMEOUT_SECONDS=120
APP_IMAGE_NAME=advertisement-marketplace-app
APP_PORT=8091
APP_HTTPS_PORT=8443
S3_PORT=9091
WEB_UI_PORT=8466
APP_URL=http://localhost:$APP_PORT
APP_HTTPS_URL=https://localhost:$APP_HTTPS_PORT
INSTANCE_COOKIE=advertisement-instance
INGRESS_NAMESPACE=traefik
WEB_UI_NAMESPACE=headlamp
WEB_UI_URL=http://localhost:$WEB_UI_PORT
S3_ADMIN_URL=http://s3-admin.localhost:$APP_PORT
METRICS_TIMEOUT_SECONDS=120
ANSWER_TIMEOUT_SECONDS=60
# Longer than both attempts of the migration Job together, so the Job reports its failure first.
MIGRATION_TIMEOUT_SECONDS=1320
TLS_RENEW_SECONDS=$((30 * 24 * 3600))

fail() { echo "ERROR: $*" >&2; exit 1; }
kc() { kubectl --context "$CONTEXT" --namespace "$NAMESPACE" "$@"; }

# Prints the .env value of a key; fails if it is missing or empty.
env_value() {
  local value
  value="$(read_env_value "$1")"
  [ -n "$value" ] || fail "$1 is missing in the repo-root .env"
  printf '%s' "$value"
}

# Removes the temporary folder and reports the run's result for the step it reached.
finish() {
  local status=$? retryable=true
  [ -z "${SECRETS_DIR:-}" ] || rm -rf "$SECRETS_DIR"
  if [ "$status" -eq 0 ]; then
    emit_agentic_success_block "$CURRENT_STEP"
  else
    [ "$ERROR_CATEGORY" != validation ] || retryable=false
    emit_agentic_error_block "$ERROR_CATEGORY" "$retryable" "$CURRENT_STEP" "Step $CURRENT_STEP failed -- see the error above."
  fi
  exit "$status"
}
# Reports the current step done and starts the next one.
step() {
  emit_agentic_success_block "$CURRENT_STEP"
  CURRENT_STEP="$1"
}
CURRENT_STEP=settings
ERROR_CATEGORY=validation
trap finish EXIT

# Fails unless the node container publishes the node port on the expected loopback port.
require_port() {
  local published
  published="$(docker port "$NODE" "$1/tcp" 2>/dev/null || true)"
  [ "$published" = "127.0.0.1:$2" ] ||
    fail "cluster $CLUSTER does not publish node port $1 on 127.0.0.1:$2; delete it (kind delete cluster --name $CLUSTER, its data is lost) and run this script again"
}

# Creates the namespace when it is missing.
ensure_namespace() {
  local found
  found="$(kc get namespace "$1" --ignore-not-found -o name)"
  [ -n "$found" ] || kc create namespace "$1"
}

# Creates or starts the cluster if needed, fails without its port mappings, exports its kubeconfig, waits for the API and node (fails on timeout), creates missing namespaces.
ensure_cluster() {
  local clusters running end
  clusters="$(kind get clusters)"
  grep -qx "$CLUSTER" <<<"$clusters" || kind create cluster --name "$CLUSTER" --config "$K8S/kind-cluster.yaml"
  running="$(docker inspect -f '{{.State.Running}}' "$NODE")"
  [ "$running" = "true" ] || docker start "$NODE"
  require_port 30080 "$APP_PORT"
  require_port 30090 "$S3_PORT"
  require_port 30443 "$APP_HTTPS_PORT"
  require_port 30466 "$WEB_UI_PORT"
  kind export kubeconfig --name "$CLUSTER"
  end=$((SECONDS + API_TIMEOUT_SECONDS))
  until kc get --raw=/readyz >/dev/null 2>&1; do
    [ $SECONDS -lt $end ] || fail "the cluster API is not ready within ${API_TIMEOUT_SECONDS}s"
    sleep 1
  done
  kc wait --for=condition=Ready "node/$NODE" --timeout="${API_TIMEOUT_SECONDS}s"
  ensure_namespace "$NAMESPACE"
  ensure_namespace "$INGRESS_NAMESPACE"
  ensure_namespace "$WEB_UI_NAMESPACE"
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
AUTH_SIGNING_KEY="$(env_value AUTH_SIGNING_KEY)"
AUTH_SIGNING_KEY_ID="$(env_value AUTH_SIGNING_KEY_ID)"
AUTH_SITE_CLIENT_SECRET="$(env_value AUTH_SITE_CLIENT_SECRET)"
SEAWEEDFS_IMAGE="$(sed -n 's/^x-seaweedfs-image: &seaweedfs_image //p' "$ROOT/scripts/deploy-and-run/docker-compose.seaweedfs.yml" | tr -d '\r')"
[ -n "$SEAWEEDFS_IMAGE" ] || fail "SeaweedFS image tag not found in the SeaweedFS Compose file"

step cluster
ERROR_CATEGORY=transient
echo "=== Cluster ==="
ensure_cluster

umask 077
SECRETS_DIR="$(mktemp -d)"

# Creates or updates one Secret with one key per file (name = key, content = value), so no value appears on a command line.
apply_secret() {
  local name="$1" file args=()
  for file in "$SECRETS_DIR/$name"/*; do
    args+=("--from-file=$file")
  done
  kc create secret generic "$name" "${args[@]}" --dry-run=client -o yaml | kc apply --server-side -f -
}

# Prints the resource version of a Secret, which changes only when the Secret does.
secret_version() { kc get secret "$1" -o jsonpath='{.metadata.resourceVersion}'; }

# Replaces the manifest placeholders in standard input.
fill() {
  sed -e "s|\${POSTGRES_IMAGE}|$POSTGRES_IMAGE|g" -e "s|\${SEAWEEDFS_IMAGE}|$SEAWEEDFS_IMAGE|g" \
    -e "s|\${APP_IMAGE}|$APP_IMAGE|g" -e "s|\${DB_SECRET_VERSION}|${DB_SECRET_VERSION:-}|g" \
    -e "s|\${STORAGE_SECRET_VERSION}|${STORAGE_SECRET_VERSION:-}|g" -e "s|\${APP_SECRET_VERSIONS}|${APP_SECRET_VERSIONS:-}|g" \
    -e "s|\${POD_SUBNET}|${POD_SUBNET:-}|g"
}

# Creates or replaces the Secret "app-tls" with a self-signed certificate for localhost unless the existing one stays valid for 30 more days.
ensure_certificate() {
  local current
  current="$(kc get secret app-tls --ignore-not-found -o jsonpath='{.data.tls\.crt}')"
  if [ -n "$current" ] && base64 -d <<<"$current" | openssl x509 -noout -checkend "$TLS_RENEW_SECONDS" >/dev/null; then
    return 0
  fi
  openssl req -x509 -newkey rsa:2048 -nodes -days 365 -subj /CN=localhost \
    -addext "subjectAltName=DNS:localhost,IP:127.0.0.1" \
    -keyout "$SECRETS_DIR/tls.key" -out "$SECRETS_DIR/tls.crt" 2>/dev/null
  kc create secret tls app-tls --cert="$SECRETS_DIR/tls.crt" --key="$SECRETS_DIR/tls.key" \
    --dry-run=client -o yaml | kc apply --server-side -f -
}

# Retries the request (last argument: the address) until it succeeds, as routing to a new pod follows the rollout with a delay; fails after the time limit.
require_answer() {
  local url="${!#}"
  if ! curl -sS --fail --max-time 10 --retry "$ANSWER_TIMEOUT_SECONDS" --retry-delay 1 --retry-all-errors \
    --retry-max-time "$ANSWER_TIMEOUT_SECONDS" -o /dev/null "$@" 2>"$SECRETS_DIR/curl.err"; then
    tail -n 1 "$SECRETS_DIR/curl.err" >&2
    fail "no answer from $url"
  fi
  echo "$url answers."
}

# Applies a component's manifest into its namespace and waits for its Deployment, printing the log when it does not start.
deploy_component() {
  local namespace="$1" manifest="$2" deployment="$3"
  fill < "$K8S/$manifest" | kc --namespace "$namespace" apply -f -
  if ! kc --namespace "$namespace" rollout status "deployment/$deployment" --timeout="$ROLLOUT_TIMEOUT"; then
    kc --namespace "$namespace" logs "deployment/$deployment" --tail=60 >&2 || true
    fail "$deployment did not start"
  fi
}

# Waits until the Job "migrate" ends; returns 0 when it completed, 1 when it failed and 2 when the time is up.
await_migrations() {
  local end=$((SECONDS + MIGRATION_TIMEOUT_SECONDS)) state
  while [ $SECONDS -lt $end ]; do
    state="$(kc get job migrate -o jsonpath='{.status.conditions[?(@.status=="True")].type}')"
    case " $state " in
      *" Complete "*) return 0 ;;
      *" Failed "*) return 1 ;;
    esac
    sleep 2
  done
  return 2
}

# Checks that a pod is refused a TCP connection to an address and port (retrying, as a policy takes a moment to apply); an unresolvable name is an error.
require_refused() {
  local from="$1" address="$2" port="$3" end=$((SECONDS + ANSWER_TIMEOUT_SECONDS)) result
  while :; do
    result="$(kc exec "$from" -- sh -c "case '$address' in *[!0-9.]*) getent hosts '$address' >/dev/null || exit 1;; esac
      if command -v bash >/dev/null; then timeout 5 bash -c 'exec 3<>/dev/tcp/$address/$port' 2>/dev/null
      else timeout 5 nc -z '$address' '$port' 2>/dev/null; fi && echo reached || echo blocked")"
    [ "$result" != blocked ] || break
    [ $SECONDS -lt $end ] || fail "$from still reaches $address:$port after ${ANSWER_TIMEOUT_SECONDS}s"
    sleep 2
  done
  echo "$from is refused $address:$port."
}

# Removes the generated ConfigMaps "app-config-<hash>" that neither the Deployment nor the Job reads.
remove_old_config_maps() {
  local used name
  used="$(kc get deployment/app job/migrate -o jsonpath='{.items[*].spec.template.spec.containers[*].envFrom[*].configMapRef.name}')"
  [ -n "$used" ] || fail "the application and the migration Job name no ConfigMap"
  for name in $(kc get configmap -o name | sed -n 's|^configmap/\(app-config-[a-z0-9]*\)$|\1|p'); do
    case " $used " in
      *" $name "*) ;;
      *) kc delete configmap "$name" ;;
    esac
  done
}

# Removes the application images of earlier runs, here and in the node; one that cannot be removed is kept.
remove_old_images() {
  local current="${APP_IMAGE##*:}" node_name="docker.io/library/$APP_IMAGE_NAME" tag
  for tag in $(docker image ls "$APP_IMAGE_NAME" --format '{{.Tag}}'); do
    case "$tag" in
      k8s | "$current" | '<none>') ;;
      *) docker rmi "$APP_IMAGE_NAME:$tag" >/dev/null || echo "kept $APP_IMAGE_NAME:$tag" ;;
    esac
  done
  # By image id, as removing one tag in the node removes the whole image.
  for tag in $(docker exec "$NODE" crictl images | awk -v name="$node_name" -v current="$current" \
    '$1 == name { id[$2] = $3 } END { for (t in id) if (id[t] != id[current]) print t }'); do
    docker exec "$NODE" crictl rmi "$node_name:$tag" >/dev/null || echo "kept $node_name:$tag in the node"
  done
}

# Checks that the ingress spreads new users over both pods, which it may learn of with a delay, and keeps a user with the cookie on one.
require_sticky_instances() {
  local url="$1" cookie="" value values="" i end=$((SECONDS + ANSWER_TIMEOUT_SECONDS))
  shift
  while :; do
    curl -sS --fail --max-time 10 "$@" -D "$SECRETS_DIR/sticky.headers" -o /dev/null "$url" || fail "no answer from $url"
    value="$(sed -n 's/^[Ss]et-[Cc]ookie: '"$INSTANCE_COOKIE"'=\([^;]*\).*/\1/p' "$SECRETS_DIR/sticky.headers")"
    [ -n "$value" ] || fail "$url sets no instance cookie"
    cookie="$value"
    values+="$value"$'\n'
    [ "$(printf '%s' "$values" | sort -u | grep -c .)" -lt 2 ] || break
    [ $SECONDS -lt $end ] || fail "$url does not spread new users over two pods"
    sleep 1
  done
  for i in 1 2 3 4 5 6 7 8; do
    curl -sS --fail --max-time 10 "$@" -H "Cookie: $INSTANCE_COOKIE=$cookie" -D "$SECRETS_DIR/sticky.headers" \
      -o /dev/null "$url" || fail "no answer from $url"
    # A new instance cookie would mean the request went to another pod than the one asked for
    ! grep -qi "^set-cookie: $INSTANCE_COOKIE=" "$SECRETS_DIR/sticky.headers" || fail "$url moves a user to another pod"
  done
  echo "$url spreads new users over two pods and keeps each on one."
}

# Checks that the disruption budget allows one pod to be taken down, which it does once two pods are ready.
require_disruption_budget() {
  local allowed end=$((SECONDS + ANSWER_TIMEOUT_SECONDS))
  until allowed="$(kc get poddisruptionbudget app -o jsonpath='{.status.disruptionsAllowed}')" && [ "$allowed" = "1" ]; do
    [ $SECONDS -lt $end ] || fail "the disruption budget allows $allowed pods to be taken down, not 1"
    sleep 2
  done
  echo "The disruption budget allows one pod to be taken down."
}

# Checks that the autoscaler reads both the CPU and the memory use of the application pods.
require_autoscaler_reads() {
  local read end=$((SECONDS + METRICS_TIMEOUT_SECONDS))
  until read="$(kc get horizontalpodautoscaler app -o jsonpath='{.status.currentMetrics[*].resource.name}')" &&
    [[ $read == *cpu* && $read == *memory* ]]; do
    [ $SECONDS -lt $end ] || fail "the autoscaler does not read CPU and memory within ${METRICS_TIMEOUT_SECONDS}s (reads: ${read:-nothing})"
    sleep 5
  done
  echo "The autoscaler reads the CPU and memory use of the application pods."
}

# Checks that the sign-in server names this address as its issuer and that the site's sign-in entry sends the browser to it.
require_site_sign_in() {
  local url="$1" target
  curl -sS --fail --max-time 10 -o "$SECRETS_DIR/issuer.json" "$url/.well-known/oauth-authorization-server" ||
    fail "$url has no sign-in server"
  grep -q "\"issuer\":\"$url\"" "$SECRETS_DIR/issuer.json" || fail "$url is not the issuer of its sign-in server"
  target="$(curl -sS --max-time 10 -o /dev/null -w '%{redirect_url}' "$url/oauth2/authorization/site")" ||
    fail "no answer from $url/oauth2/authorization/site"
  [[ $target == "$url/oauth2/authorize?"* ]] || fail "$url does not send a sign-in to its sign-in server (sent to: ${target:-nowhere})"
  echo "$url is its own sign-in server."
}

# Checks that MCP calls with no session and no cookie are answered, one after another.
require_stateless_mcp() {
  local url="$1" i
  for i in 1 2 3 4 5 6; do
    curl -sS --fail --max-time 10 -H 'Content-Type: application/json' -H 'Accept: application/json, text/event-stream' \
      --data '{"jsonrpc":"2.0","id":1,"method":"tools/list"}' -o "$SECRETS_DIR/mcp.out" "$url" || fail "$url refuses a call without a session"
    grep -q '"tools"' "$SECRETS_DIR/mcp.out" || fail "$url gives no tool list"
  done
  echo "$url answers calls without a session."
}

step image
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

step ingress-controller
echo "=== Ingress controller ==="
deploy_component "$INGRESS_NAMESPACE" ingress/traefik.yaml traefik

step secrets
echo "=== Secrets ==="
mkdir "$SECRETS_DIR/db" "$SECRETS_DIR/storage" "$SECRETS_DIR/app"
printf '%s' "$ADMIN_EMAIL" > "$SECRETS_DIR/app/ADMIN_EMAIL"
printf '%s' "$ADMIN_PASSWORD_HASH" > "$SECRETS_DIR/app/ADMIN_PASSWORD_HASH"
printf '%s' "$AUTH_SIGNING_KEY" > "$SECRETS_DIR/app/AUTH_SIGNING_KEY"
printf '%s' "$AUTH_SIGNING_KEY_ID" > "$SECRETS_DIR/app/AUTH_SIGNING_KEY_ID"
printf '%s' "$AUTH_SITE_CLIENT_SECRET" > "$SECRETS_DIR/app/AUTH_SITE_CLIENT_SECRET"
printf '%s' "$DB_NAME" > "$SECRETS_DIR/db/POSTGRES_DB"
printf '%s' "$DB_USER" > "$SECRETS_DIR/db/POSTGRES_USER"
printf '%s' "$DB_PASSWORD" > "$SECRETS_DIR/db/POSTGRES_PASSWORD"
printf '%s' "$S3_ACCESS_KEY" > "$SECRETS_DIR/storage/S3_ACCESS_KEY"
printf '%s' "$S3_SECRET_KEY" > "$SECRETS_DIR/storage/S3_SECRET_KEY"
printf '%s' "$S3_BUCKET" > "$SECRETS_DIR/storage/S3_BUCKET"
printf '%s' "$S3_REGION" > "$SECRETS_DIR/storage/S3_REGION"
S3_ACCESS_KEY="$S3_ACCESS_KEY" S3_SECRET_KEY="$S3_SECRET_KEY" S3_BUCKET="$S3_BUCKET" write_s3_config "$SECRETS_DIR/storage/s3.json"
apply_secret db
apply_secret storage
apply_secret app
ensure_certificate
DB_SECRET_VERSION="$(secret_version db)"
STORAGE_SECRET_VERSION="$(secret_version storage)"
APP_SECRET_VERSIONS="$DB_SECRET_VERSION-$STORAGE_SECRET_VERSION-$(secret_version app)"

step services
echo "=== Services ==="
# Read from the cluster, so the network rule fits whatever pod network it was created with.
POD_SUBNET="$(kc --namespace kube-system get configmap kubeadm-config -o jsonpath='{.data.ClusterConfiguration}' |
  sed -n 's/^ *podSubnet: *//p')"
[ -n "$POD_SUBNET" ] || fail "the cluster does not tell its pod network"
kubectl kustomize "$K8S/services" | fill | kc apply -f -
kc rollout status statefulset/db --timeout="$ROLLOUT_TIMEOUT"
kc rollout status statefulset/seaweedfs --timeout="$ROLLOUT_TIMEOUT"

step bucket
echo "=== Bucket ==="
kc delete job seaweedfs-bucket --ignore-not-found
# Without CR, as the pod's shell reads the file.
tr -d '\r' < "$ROOT/scripts/utils/seaweedfs-bucket.sh" > "$SECRETS_DIR/seaweedfs-bucket.sh"
kc create configmap seaweedfs-bucket-script --from-file="$SECRETS_DIR/seaweedfs-bucket.sh" --dry-run=client -o yaml |
  kc apply --server-side -f -
fill < "$K8S/services/seaweedfs-bucket-job.yaml" | kc apply -f -
if ! kc wait --for=condition=complete job/seaweedfs-bucket --timeout="$ROLLOUT_TIMEOUT"; then
  kc logs job/seaweedfs-bucket >&2 || true
  fail "the bucket Job did not complete"
fi

step checks
echo "=== Checks ==="
ANSWER="$(kc exec db-0 -- sh -c 'psql -h 127.0.0.1 -U "$POSTGRES_USER" -d "$POSTGRES_DB" -tAc "SELECT 1"')"
[ "$ANSWER" = "1" ] || fail "PostgreSQL query returned: $ANSWER"
echo "PostgreSQL answers a query."
BUCKETS="$(kc exec seaweedfs-0 -- sh -c 'echo s3.bucket.list | weed shell -master=seaweedfs:9333' 2>&1)"
grep -qE "(^|[[:space:]])${S3_BUCKET}([[:space:]]|$)" <<<"$BUCKETS" || fail "bucket $S3_BUCKET is not listed: $BUCKETS"
echo "SeaweedFS lists bucket $S3_BUCKET."

kubectl kustomize "$K8S/overlays/dev" | fill > "$SECRETS_DIR/application.yaml"

step migrations
echo "=== Migrations ==="
# A migration still running is waited for, as deleting it would cut it off and leave the lock taken.
if [ -n "$(kc get job migrate --ignore-not-found -o name)" ]; then
  status=0
  await_migrations || status=$?
  [ "$status" -ne 2 ] ||
    fail "the earlier migration Job is still running after ${MIGRATION_TIMEOUT_SECONDS}s and was left to run"
  kc delete job migrate --cascade=foreground --timeout="$ROLLOUT_TIMEOUT"
fi
kc apply -f "$SECRETS_DIR/application.yaml" -l advertisement/before-app=true
if ! await_migrations; then
  # Kept apart, as the log of the run is replaced by the next run
  MIGRATION_LOG="$ROOT/scripts/logs/k8s/migrate-$(date -u +%Y%m%dT%H%M%SZ).log"
  mkdir -p "$(dirname "$MIGRATION_LOG")"
  { kc logs -l batch.kubernetes.io/job-name=migrate --prefix --tail=-1; kc describe job migrate; } > "$MIGRATION_LOG" 2>&1 || true
  tail -40 "$MIGRATION_LOG" >&2
  fail "the database migration did not complete; the application was not changed (full log: $MIGRATION_LOG)"
fi
echo "Database migrations ran."

step application
echo "=== Application ==="
kc apply -f "$SECRETS_DIR/application.yaml"
if ! kc rollout status deployment/app --timeout="$ROLLOUT_TIMEOUT"; then
  kc logs deployment/app --tail=60 >&2 || true
  fail "the application did not start"
fi
require_answer "$APP_URL/readyz"
require_disruption_budget
APP_POD_IP="$(kc get pod -l app.kubernetes.io/name=app -o jsonpath='{.items[0].status.podIP}')"
require_refused seaweedfs-0 db 5432
require_refused db-0 seaweedfs 9000
require_refused db-0 seaweedfs 9333
require_refused db-0 seaweedfs 19333
require_refused db-0 app 8080
require_refused db-0 "$APP_POD_IP" 8081
# Saved first: with pipefail, grep closing a pipe early would turn a match into a failed command.
curl -sS --max-time 10 -o "$SECRETS_DIR/metrics.txt" "$APP_URL/actuator/prometheus" ||
  fail "no answer from $APP_URL/actuator/prometheus"
if grep -q '^jvm_' "$SECRETS_DIR/metrics.txt"; then
  fail "$APP_URL/actuator/prometheus gives metrics on the application port"
fi
# The certificate is self-signed, so it is its own authority: only the one in the Secret is accepted.
kc get secret app-tls -o jsonpath='{.data.tls\.crt}' | base64 -d > "$SECRETS_DIR/served.crt"
require_answer --cacert "$SECRETS_DIR/served.crt" "$APP_HTTPS_URL/readyz"
require_sticky_instances "$APP_URL/readyz"
require_sticky_instances "$APP_HTTPS_URL/readyz" --cacert "$SECRETS_DIR/served.crt"
require_stateless_mcp "$APP_URL/mcp"
require_site_sign_in "$APP_URL"
# The address is given, as not every resolver knows names under "localhost".
require_answer --resolve "s3-admin.localhost:$APP_PORT:127.0.0.1" "$S3_ADMIN_URL/"
curl -sS --fail --max-time 10 --cacert "$SECRETS_DIR/served.crt" -D "$SECRETS_DIR/page.headers" -o /dev/null "$APP_HTTPS_URL/" ||
  fail "no answer from $APP_HTTPS_URL/"
grep -qi '^set-cookie: JSESSIONID=.*; *secure' "$SECRETS_DIR/page.headers" ||
  fail "the session cookie of $APP_HTTPS_URL is not Secure"
echo "The session cookie over HTTPS is Secure."

step usage-figures
echo "=== Usage figures ==="
deploy_component kube-system metrics-server/metrics-server.yaml metrics-server
end=$((SECONDS + METRICS_TIMEOUT_SECONDS))
until usage="$(kc get --raw=/apis/metrics.k8s.io/v1beta1/nodes 2>/dev/null || true)" && [[ $usage == *'"usage"'* ]]; do
  [ $SECONDS -lt $end ] || fail "node usage figures are not served within ${METRICS_TIMEOUT_SECONDS}s"
  sleep 2
done
echo "Node usage figures are served."
require_autoscaler_reads

step web-interface
echo "=== Web interface ==="
deploy_component "$WEB_UI_NAMESPACE" headlamp/headlamp.yaml headlamp
require_answer "$WEB_UI_URL/"
require_answer "$WEB_UI_URL/clusters/$CLUSTER/api/v1/namespaces"
require_refused db-0 "headlamp.$WEB_UI_NAMESPACE" 80

step production-overlay
echo "=== Production-like overlay ==="
# In a namespace without the application, so the dry run checks new objects instead of changes to these.
kubectl kustomize "$K8S/overlays/prod" | fill | kc --namespace default apply --dry-run=server -f -

# Only after every check passed.
step cleanup
echo "=== Cleanup ==="
remove_old_config_maps
remove_old_images
