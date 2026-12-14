#!/usr/bin/env bash
# ── Header ────────────────────────────────────────────────
# Description: Waits until the application answers its readiness probe with status UP, so a caller
#   that has just started or restarted the application container goes on only when it can serve.
#   The wait is on the application's own answer and never on a line of `docker logs`: the log of a
#   container that was started before keeps its old "Started Application" lines, and `docker logs
#   --since <time>` also returned lines up to about ten minutes older than <time> (observed with the
#   Docker of this machine), so a wait on that line returned at once while the application was
#   still starting. A loop that counts its own
#   iterations, with the clock-jump warning library, bounds the wait.
# Usage: source scripts/utils/wait-for-app.sh; wait_for_app_ready <base_url> [timeout_seconds]
#   timeout_seconds defaults to 120; one iteration takes two seconds.
# Uses: bash, curl, grep, scripts/utils/clock-jump.sh.
# Env: None.
# Input: <base_url>/actuator/health/readiness of the application.
# Outputs: on failure, one line to stderr naming the url and the time limit; nothing on success.
# Returns: 0 as soon as the probe answers with status UP, 1 when the time limit passes.
# ────────────────────────────────────────────────────────

source "$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)/clock-jump.sh"

#######################################
# Waits for the readiness probe of the application to report UP.
# Globals: none.
# Arguments: $1 - base url of the application, without a trailing slash; $2 - time limit in seconds (default 120).
# Outputs: failure reason to stderr.
# Returns: 0 when the probe reports UP, 1 when the time limit passes first.
#######################################
wait_for_app_ready() {
  local url="$1" timeout="${2:-120}" ticks=0 max_ticks
  max_ticks=$((timeout / 2))
  clock_tick_start
  while true; do
    if curl -sf -m 2 "$url/actuator/health/readiness" 2>/dev/null | grep -q '"status":"UP"'; then
      return 0
    fi
    if [ "$ticks" -ge "$max_ticks" ]; then
      echo "ERROR: $url did not report readiness UP within ${timeout}s" >&2
      return 1
    fi
    sleep 2
    ticks=$((ticks + 1))
    clock_tick_check 2
  done
}
