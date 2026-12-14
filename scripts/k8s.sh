#!/usr/bin/env bash
# ── Header ──────────────────────────────────────────────────────────────────
# Description: Thin entry point -- delegates to scripts/k8s/run.sh, where the real logic lives.
# Usage: same as scripts/k8s/run.sh.
# Uses: bash.
# Env: same as scripts/k8s/run.sh.
# Input: same as scripts/k8s/run.sh.
# Outputs: same as scripts/k8s/run.sh.
# Returns: same as scripts/k8s/run.sh.
# ────────────────────────────────────────────────────────────────────────────
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
bash "$ROOT/scripts/k8s/run.sh" "$@"
