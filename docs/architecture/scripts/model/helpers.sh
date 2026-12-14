# shellcheck shell=bash
# ── Header ──────────────────────────────────────────────────────────────────
# Description: Node.js runner (host node, else a disposable node:22-alpine container), the option flags the generator's argument loop fills, and shared JSON/escaping helpers every other fragment uses.
# Usage: sourced at top level by generate-architecture-model.sh in the order that script names, never run on its own.
# Uses: node, docker (only when no host node), scripts/utils/docker-pull-retry.sh's docker_pull_missing_retry.
# Env: None (reads REPO_ROOT and the variables set by the fragments sourced before it).
# Input: None.
# Outputs: defines run_node, json_escape and the WITH_* option variables (WITH_SONAR, NO_SONAR_RESCAN, WITH_ARCHUNIT, WITH_CI_METRICS, WITH_ADR_DETAILS).
# Returns: 0 on source; each function returns the status of its last command.
# ────────────────────────────────────────────────────────────────────────────

# Node runner: host node if present, else a disposable node:22-alpine container.
source "$REPO_ROOT/scripts/utils/docker-pull-retry.sh"
if command -v node >/dev/null 2>&1; then
  NODE_MODE=host
else
  NODE_MODE=docker
  NODE_IMAGE="node:22-alpine"
  docker_pull_missing_retry "$NODE_IMAGE"
fi
run_node() {
  if [ "$NODE_MODE" = host ]; then
    node "$@"
  else
    docker run --rm -i -v "$REPO_ROOT:$REPO_ROOT" -w "$REPO_ROOT" "$NODE_IMAGE" node "$@"
  fi
}

# Sonar, ArchUnit, CI-metrics and ADR-details inputs are opt-in flags, off by default.
WITH_SONAR=""
NO_SONAR_RESCAN=""
WITH_ARCHUNIT=""
WITH_CI_METRICS=""
WITH_ADR_DETAILS=""
for arg in "$@"; do
  case "$arg" in
    --with-sonar) WITH_SONAR=1 ;;
    --no-sonar-rescan) NO_SONAR_RESCAN=1 ;;
    --with-archunit) WITH_ARCHUNIT=1 ;;
    --with-ci-metrics) WITH_CI_METRICS=1 ;;
    --with-adr-details) WITH_ADR_DETAILS=1 ;;
  esac
done

# Every Liquibase changelog holding a createTable, discovered per module from the MODULES list.

json_escape() {
  # Escapes backslash and double-quote, strips newlines/carriage-returns and other C0 control
  # bytes -- sufficient for the plain-text fields this script emits (file paths, short prose
  # lines); not a general-purpose JSON encoder. LC_ALL=C keeps tr from mangling multi-byte UTF-8
  # (em-dashes etc. in command descriptions) while still stripping 0x00-0x1F control bytes.
  printf '%s' "$1" | sed -e 's/\\/\\\\/g' -e 's/"/\\"/g' | LC_ALL=C tr -d '\000-\037'
}

