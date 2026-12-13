#!/usr/bin/env bash
# ── Header ────────────────────────────────────────────────
# Description: Tells a wait loop that the wall clock jumped forward while it slept, which happens
#   when the host was suspended and resumed. A loop that counts its own iterations instead of reading
#   the clock then gives the waited-for process its full budget, and this library prints the reason
#   for the jump so it is not mistaken for a hang or a slow start.
# Usage: source scripts/utils/clock-jump.sh; call clock_tick_start before the loop and
#   clock_tick_check <expected_seconds> once per iteration, right after the sleep.
# Uses: bash, date.
# Env: CLOCK_JUMP_THRESHOLD_SECONDS (default 30 -- how far past the expected gap a tick may run
#   before it counts as a jump).
# Input: the wall clock.
# Outputs: on a jump, one warning line to stderr naming the extra seconds; nothing otherwise.
# Returns: 0 always.
# ────────────────────────────────────────────────────────────────────────────

CLOCK_TICK_LAST=0

#######################################
# Records the wall clock as the start of the first tick.
# Globals: sets CLOCK_TICK_LAST.
# Arguments: none.
# Returns: 0 always.
#######################################
clock_tick_start() {
  CLOCK_TICK_LAST=$(date +%s)
}

#######################################
# Compares the seconds since the previous tick with the expected gap and warns on a jump.
# Globals: reads CLOCK_JUMP_THRESHOLD_SECONDS, updates CLOCK_TICK_LAST.
# Arguments: $1 - the seconds one iteration is expected to take at most, without a jump.
# Outputs: a warning to stderr when the gap exceeds the expected one by more than the threshold.
# Returns: 0 always.
#######################################
clock_tick_check() {
  local now gap
  now=$(date +%s)
  gap=$((now - CLOCK_TICK_LAST))
  CLOCK_TICK_LAST=$now
  if (( gap > $1 + ${CLOCK_JUMP_THRESHOLD_SECONDS:-30} )); then
    echo "WARNING: the wall clock moved ${gap}s during a wait of about ${1}s -- the host was probably suspended; this wait counts its iterations, not clock time." >&2
  fi
  return 0
}
