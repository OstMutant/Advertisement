# shellcheck shell=bash
# ── Header ──────────────────────────────────────────────────────────────────
# Description: Node.js runner (host node, else a disposable node:22-alpine container), the option flags the generator's argument loop fills, and the shared JSON/escaping and list helpers every other fragment uses.
# Usage: sourced at top level by generate-architecture-model.sh in the order that script names, never run on its own.
# Uses: node, mktemp, grep, find, docker (only when no host node), scripts/utils/docker-pull-retry.sh's docker_pull_missing_retry.
# Env: None (reads REPO_ROOT and the variables set by the fragments sourced before it).
# Input: None.
# Outputs: defines run_node, json_escape, LIST_DIR (a temp folder the generator removes), new_list_file, no_match_ok, abort_generation and the WITH_* option variables (WITH_SONAR, NO_SONAR_RESCAN, WITH_ARCHUNIT, WITH_CI_METRICS, WITH_ADR_DETAILS);
#   opens fd 9 (a copy of stderr) and replaces grep and find for the whole generator, so a failed one ends the run.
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

# A list is written to a file and checked before it is looped over: a loop fed straight from a command reads a failed search as an empty list.
LIST_DIR="$(mktemp -d)"
new_list_file() { mktemp "$LIST_DIR/XXXXXX"; }

# grep's status 1 only says nothing matched; anything above it is a failed search.
no_match_ok() {
  local status=0
  "$@" || status=$?
  [ "$status" -le 1 ] || return "$status"
}

# Ends the whole generation, also from inside a $(...) subshell, where set -e alone is swallowed.
abort_generation() {
  echo "ERROR: $1" >&2
  kill -TERM $$
  exit 1
}

exec 9>&2   # the generator's own error channel, also for calls that hide theirs
# grep and find are replaced for the whole generator: a failed search ends the run, grep's "nothing found" passes.
grep() { local s=0; command grep "$@" 2>&9 || s=$?; [ "$s" -le 1 ] || [ "$s" -eq 141 ] || abort_generation "grep failed: $*" 2>&9; return "$s"; }
find() { local s=0; command find "$@" 2>&9 || s=$?; [ "$s" -eq 0 ] || [ "$s" -eq 141 ] || abort_generation "find failed: $*" 2>&9; }


json_escape() {
  # Escapes backslash and double-quote, strips newlines/carriage-returns and other C0 control
  # bytes -- sufficient for the plain-text fields this script emits (file paths, short prose
  # lines); not a general-purpose JSON encoder. LC_ALL=C keeps tr from mangling multi-byte UTF-8
  # (em-dashes etc. in command descriptions) while still stripping 0x00-0x1F control bytes.
  printf '%s' "$1" | sed -e 's/\\/\\\\/g' -e 's/"/\\"/g' | LC_ALL=C tr -d '\000-\037'
}

