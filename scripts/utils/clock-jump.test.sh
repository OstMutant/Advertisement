#!/usr/bin/env bash
# ── Header ────────────────────────────────────────────────
# Description: Checks clock-jump.sh with a fake clock: a tick on time stays silent, a tick that runs
#   past the expected gap by more than the threshold warns once and the next normal tick is silent.
# Usage: bash scripts/utils/clock-jump.test.sh
# Uses: bash, scripts/utils/clock-jump.sh.
# Env: None.
# Input: None.
# Outputs: one PASS or FAIL line per check and a summary line.
# Returns: 0 when every check passes, 1 otherwise.
# ────────────────────────────────────────────────────────────────────────────
set -u
HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
source "$HERE/clock-jump.sh"

FAKE_NOW=1000
date() { echo "$FAKE_NOW"; }

pass=0; fail=0
ERR="$(mktemp)"
trap 'rm -f "$ERR"' EXIT
check() {
  if eval "$2"; then echo "PASS: $1"; pass=$((pass + 1)); else echo "FAIL: $1"; fail=$((fail + 1)); fi
}

clock_tick_start
FAKE_NOW=1003
clock_tick_check 2 2> "$ERR"; out="$(cat "$ERR")"
check "a tick a little past the expected gap is silent" '[[ -z "$out" ]]'

FAKE_NOW=3300
clock_tick_check 2 2> "$ERR"; out="$(cat "$ERR")"
check "a tick that ran 2297 s past the gap warns" '[[ "$out" == *"WARNING"*"2297s"* ]]'

FAKE_NOW=3302
clock_tick_check 2 > /dev/null 2>&1
FAKE_NOW=3304
clock_tick_check 2 2> "$ERR"; out="$(cat "$ERR")"
check "the tick after a jump is silent again" '[[ -z "$out" ]]'

FAKE_NOW=3400
CLOCK_JUMP_THRESHOLD_SECONDS=200
clock_tick_check 2 2> "$ERR"; out="$(cat "$ERR")"
check "a gap inside a raised threshold is silent" '[[ -z "$out" ]]'

echo "passed: $pass, failed: $fail"
(( fail == 0 ))
