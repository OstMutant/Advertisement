#!/usr/bin/env bash
# ── Header ────────────────────────────────────────────────
# Description: Checks wait_for_app_ready with a fake curl and a fake sleep: it returns at once when the
#   probe is UP, keeps waiting while the application does not answer or answers a status other than UP,
#   and fails at the time limit with the reason on stderr.
# Usage: bash scripts/utils/wait-for-app.test.sh
# Uses: bash, scripts/utils/wait-for-app.sh.
# Env: WAIT_FOR_APP_LIB (default: wait-for-app.sh next to this file) -- may be exported directly in the calling shell to run the
#   checks against a modified copy of the library, for a mutation check.
# Input: None.
# Outputs: one PASS or FAIL line per check and a summary line.
# Returns: 0 when every check passes, 1 otherwise.
# ────────────────────────────────────────────────────────
set -u
HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
source "${WAIT_FOR_APP_LIB:-$HERE/wait-for-app.sh}"

ANSWER_FROM=0
BODY='{"status":"UP"}'
COUNT_FILE="$(mktemp)"
sleep() { :; }
curl() {
  local calls
  calls=$(( $(cat "$COUNT_FILE") + 1 ))
  echo "$calls" > "$COUNT_FILE"
  if [ "$ANSWER_FROM" -gt 0 ] && [ "$calls" -ge "$ANSWER_FROM" ]; then echo "$BODY"; return 0; fi
  return 7
}

pass=0; fail=0
ERR="$(mktemp)"
trap 'rm -f "$ERR" "$COUNT_FILE"' EXIT
check() {
  if eval "$2"; then echo "PASS: $1"; pass=$((pass + 1)); else echo "FAIL: $1"; fail=$((fail + 1)); fi
}
reset() { echo 0 > "$COUNT_FILE"; ANSWER_FROM=$1; BODY="${2:-{\"status\":\"UP\"}}"; }
calls() { cat "$COUNT_FILE"; }

reset 1
wait_for_app_ready http://app 20 2> "$ERR"; rc=$?
check "an application that is up at once returns 0 after one probe" '[[ $rc -eq 0 && $(calls) -eq 1 ]]'

reset 4
wait_for_app_ready http://app 20 2> "$ERR"; rc=$?
check "an application that answers on the fourth probe returns 0 after four probes" '[[ $rc -eq 0 && $(calls) -eq 4 ]]'

reset 0
wait_for_app_ready http://app 20 2> "$ERR"; rc=$?; err="$(cat "$ERR")"
check "an application that never answers returns 1 at the time limit" '[[ $rc -eq 1 && $(calls) -eq 11 ]]'
check "the failure names the url and the time limit on stderr" '[[ "$err" == *"http://app"*"20s"* ]]'

reset 1 '{"status":"OUT_OF_SERVICE"}'
wait_for_app_ready http://app 10 2> "$ERR"; rc=$?
check "a status other than UP does not count as ready" '[[ $rc -eq 1 && $(calls) -eq 6 ]]'

echo "passed=$pass failed=$fail"
[[ $fail -eq 0 ]]
