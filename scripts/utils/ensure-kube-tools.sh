#!/usr/bin/env bash
# ── Header ──────────────────────────────────────────────────────────────────
# Description: Idempotent check-and-install for the two command-line tools the manifest check needs:
#   kubectl (renders the Kustomize folders; no cluster is involved) and kubeconform (validates
#   rendered objects against the Kubernetes schemas). A tool already on the PATH is left alone;
#   otherwise a pinned release is downloaded and its SHA-256 checked against the one the release
#   publishes. The kubectl version is the one Dockerfile.claude installs; the kubeconform version is
#   pinned here. Source this file, call the function you need.
# Usage: source scripts/utils/ensure-kube-tools.sh; then call ensure_kubectl / ensure_kubeconform.
# Uses: bash, curl, sed, sha256sum, tar, uname, mktemp, grep, dirname, mkdir, chmod, rm.
# Env: KUBE_TOOLS_DIR -- the folder a tool is installed into (default /usr/local/bin); when a tool
#   is installed there, the folder is put at the front of the PATH of the sourcing shell.
# Input: Dockerfile.claude (ARG KUBECTL_VERSION), the release downloads of dl.k8s.io and of the
#   kubeconform GitHub release.
# Outputs: kubectl and kubeconform in KUBE_TOOLS_DIR when they were missing; progress messages on
#   stdout.
# Returns: 0 when the tool is present after the call; 1 when the version is unknown, a download
#   fails or a checksum does not match.
# ────────────────────────────────────────────────────────────────────────────

KUBECONFORM_VERSION=v0.8.0
KUBE_TOOLS_DIR="${KUBE_TOOLS_DIR:-/usr/local/bin}"
KUBE_TOOLS_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"

# Prints the CPU architecture in the spelling the release downloads use (amd64 or arm64).
kube_tools_arch() {
  case "$(uname -m)" in
    aarch64|arm64) echo arm64 ;;
    *) echo amd64 ;;
  esac
}

#######################################
# Ensures kubectl is on the PATH, installing the version of Dockerfile.claude into KUBE_TOOLS_DIR if missing.
# Globals: KUBE_TOOLS_ROOT and KUBE_TOOLS_DIR (read); PATH (KUBE_TOOLS_DIR put at its front after an install).
# Arguments: None.
# Outputs: progress messages to stdout, errors to stderr.
# Returns: 0 when kubectl is present afterwards; 1 on an unknown version, a failed download or a checksum mismatch.
#######################################
ensure_kubectl() {
  command -v kubectl >/dev/null 2>&1 && return 0
  local version arch
  version="$(sed -n 's/^ARG KUBECTL_VERSION=//p' "$KUBE_TOOLS_ROOT/Dockerfile.claude")"
  [ -n "$version" ] || { echo "ERROR: no KUBECTL_VERSION in Dockerfile.claude" >&2; return 1; }
  arch="$(kube_tools_arch)"
  echo "kubectl not found — installing $version..."
  mkdir -p "$KUBE_TOOLS_DIR"
  curl -fsSLo "$KUBE_TOOLS_DIR/kubectl" "https://dl.k8s.io/release/${version}/bin/linux/${arch}/kubectl" || return 1
  echo "$(curl -fsSL "https://dl.k8s.io/release/${version}/bin/linux/${arch}/kubectl.sha256")  $KUBE_TOOLS_DIR/kubectl" |
    sha256sum -c - >/dev/null || { echo "ERROR: kubectl checksum mismatch" >&2; rm -f "$KUBE_TOOLS_DIR/kubectl"; return 1; }
  chmod +x "$KUBE_TOOLS_DIR/kubectl"
  export PATH="$KUBE_TOOLS_DIR:$PATH"
  echo "kubectl installed."
}

#######################################
# Ensures kubeconform is on the PATH, installing the pinned release into KUBE_TOOLS_DIR if missing.
# Globals: KUBECONFORM_VERSION and KUBE_TOOLS_DIR (read); PATH (KUBE_TOOLS_DIR put at its front after an install).
# Arguments: None.
# Outputs: progress messages to stdout, errors to stderr.
# Returns: 0 when kubeconform is present afterwards; 1 on a failed download or a checksum mismatch.
#######################################
ensure_kubeconform() {
  command -v kubeconform >/dev/null 2>&1 && return 0
  local arch asset base tmp
  arch="$(kube_tools_arch)"
  asset="kubeconform-linux-${arch}.tar.gz"
  base="https://github.com/yannh/kubeconform/releases/download/${KUBECONFORM_VERSION}"
  tmp="$(mktemp -d)"
  echo "kubeconform not found — installing $KUBECONFORM_VERSION..."
  if ! { curl -fsSLo "$tmp/$asset" "$base/$asset" && curl -fsSLo "$tmp/CHECKSUMS" "$base/CHECKSUMS" &&
    (cd "$tmp" && grep " $asset\$" CHECKSUMS | sha256sum -c - >/dev/null) &&
    mkdir -p "$KUBE_TOOLS_DIR" && tar -xzf "$tmp/$asset" -C "$KUBE_TOOLS_DIR" kubeconform; }; then
    rm -rf "$tmp"
    echo "ERROR: kubeconform $KUBECONFORM_VERSION could not be downloaded and verified" >&2
    return 1
  fi
  rm -rf "$tmp"
  export PATH="$KUBE_TOOLS_DIR:$PATH"
  echo "kubeconform installed."
}
