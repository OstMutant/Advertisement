#!/usr/bin/env bash
# ── Header ──────────────────────────────────────────────────────────────────
# Description: Checks the Kubernetes manifests without a cluster: renders the Kustomize folders
#   services/, overlays/dev/ and overlays/prod/ (a broken kustomization fails here), then validates
#   the rendered objects and the plain manifests of ingress/, metrics-server/ and headlamp/ strictly
#   against the Kubernetes schemas of the cluster's version (an unknown field, a wrong type or a
#   missing required field is an error). The placeholders the deploy script fills stay as they are:
#   they stand in string fields.
# Usage: bash scripts/k8s/check-manifests.sh -- takes no arguments, safe to repeat; the local CI
#   runs it as the stage "manifests".
# Uses: scripts/utils/ensure-kube-tools.sh (kubectl, kubeconform), bash, sed, mktemp, dirname, rm.
# Env: None the script reads itself; KUBE_TOOLS_DIR of the helper selects where a missing tool is
#   installed.
# Input: the manifests in services/, base/, overlays/, ingress/, metrics-server/ and headlamp/, the
#   node image version in kind-cluster.yaml, and the schemas of the repository
#   yannh/kubernetes-json-schema, fetched by kubeconform when it runs.
# Outputs: on stdout the invalid objects with their errors and kubeconform's summary of the valid,
#   invalid and skipped objects over all files; errors of the script itself on stderr; the rendered
#   folders in a temporary directory removed on exit.
# Returns: 0 when every object is valid; 1 on a given argument, an unreadable node image version, a
#   Kustomize folder that does not render or a tool that cannot be installed; kubeconform's own exit
#   status (1 for an invalid object) otherwise.
# ────────────────────────────────────────────────────────────────────────────
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
K8S="$ROOT/scripts/k8s"
source "$ROOT/scripts/utils/ensure-kube-tools.sh"

fail() { echo "ERROR: $*" >&2; exit 1; }

[ $# -eq 0 ] || fail "takes no arguments"
ensure_kubectl
ensure_kubeconform

# The schemas must be those of the cluster the manifests are applied to.
VERSION="$(sed -n 's|^ *image: kindest/node:v\([0-9][0-9.]*\).*|\1|p' "$K8S/kind-cluster.yaml")"
[ -n "$VERSION" ] || fail "no node image version in kind-cluster.yaml"

RENDERED="$(mktemp -d)"
trap 'rm -rf "$RENDERED"' EXIT
for folder in services overlays/dev overlays/prod; do
  kubectl kustomize "$K8S/$folder" > "$RENDERED/${folder//\//-}.yaml" || fail "$folder does not render"
done

echo "Validating against Kubernetes $VERSION."
kubeconform -strict -summary -kubernetes-version "$VERSION" "$RENDERED"/*.yaml \
  "$K8S/ingress/traefik.yaml" "$K8S/metrics-server/metrics-server.yaml" "$K8S/headlamp/headlamp.yaml"
