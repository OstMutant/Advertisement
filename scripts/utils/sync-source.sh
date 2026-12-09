#!/usr/bin/env bash
# ── Header ──────────────────────────────────────────────────────────────────
# Description: Streams the current git working tree (tracked + untracked-not-gitignored files)
#   into a running container's /app, wiping it first so a file deleted from the working tree since
#   the last sync doesn't linger stale inside the container and break a build. File set comes from
#   git ls-files (not a tar tree-walk) -- git already excludes .git, */target, node_modules, and
#   report/log dirs, and never trips over sockets/FIFOs or IDE-locked artifacts. Shared by every
#   container that needs a live working tree (ci-runner, dev-shell). Also recreates gitignored output
#   directories (scripts/logs/, playwright/pw-report/, scripts/build-and-test/reports/,
#   scripts/sonar/report/) removed by the wipe (git can never restore them since they track no
#   files) -- recreated via a container-internal `mkdir -p`
#   because `docker cp` can only auto-create one missing leaf directory, not a multi-level missing
#   path, so a script writing two or more levels into a freshly-wiped root would otherwise fail
#   silently instead of producing its own output.
# Usage: source this file, then call: sync_source_into <container-name>
# Uses: git, tar, docker.
# Env: None.
# Input: the caller's own working tree (git ls-files' tracked + untracked-not-ignored set).
# Outputs: none on the host; wipes and repopulates /app inside the named container.
# Returns: (via sync_source_into) 0 on success; 1 if any of git ls-files/tar/container-side
#   extraction failed, or the container-side mkdir of the output directories failed, printing which stage failed to stderr.
# ────────────────────────────────────────────────────────────────────────────

#######################################
# Wipes /app in the named container and repopulates it from the caller's git working tree.
# Globals: none.
# Arguments: the container name.
# Outputs: an ERROR line on stderr naming the failed stage; no stdout on the host.
# Returns: 0 on success; 1 when git ls-files, tar, the extraction or the container-side mkdir
#   fails, with the error on stderr.
#######################################
sync_source_into() {
  local container="$1"
  local root
  root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"

  git -C "$root" ls-files -z --cached --others --exclude-standard \
    | tar -C "$root" --null --no-recursion -T - -cf - \
    | docker exec -i "$container" sh -c 'find /app -mindepth 1 -delete 2>/dev/null; exec tar -C /app -xf -'
  local rc=("${PIPESTATUS[@]}")

  if [ "${rc[0]}" -ne 0 ] || [ "${rc[1]}" -ne 0 ] || [ "${rc[2]}" -ne 0 ]; then
    echo "ERROR: working-tree sync into $container failed (ls-files=${rc[0]} tar=${rc[1]} extract=${rc[2]})" >&2
    return 1
  fi

  # Container-internal mkdir, not a raw host-side one -- never touches a real WSL/Windows-drive
  # bind-mount path, so the "raw mkdir -p is unsafe here" finding this project already has on
  # record for host paths doesn't apply.
  docker exec "$container" mkdir -p \
    /app/scripts/logs \
    /app/playwright/pw-report \
    /app/scripts/build-and-test/reports \
    /app/scripts/sonar/report || {
    echo "ERROR: creating the output directories in $container failed" >&2
    return 1
  }

  return 0
}
