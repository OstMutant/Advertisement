#!/usr/bin/env bash
# ── Header ────────────────────────────────────────────────
# Description: Fails a test run that selected tests by name when a name matched nothing: Maven is run with
#   -Dsurefire.failIfNoSpecifiedTests=false, so a mistyped name would otherwise end as a pass.
# Usage: source scripts/utils/require-tests-ran.sh, then require_tests_ran <-Dtest value or '*'> <reports-dir>...
# Uses: bash, grep, head, tr.
# Env: None.
# Input: the TEST-*.xml Surefire reports of the given folders, which must hold this run's reports only.
# Outputs: an ERROR line on stderr for every name no test ran for.
# Returns: (via require_tests_ran) 0 when every name has a test that was not skipped, 1 otherwise.
# ────────────────────────────────────────────────────────

#######################################
# Whether one report holds at least one test that was not skipped.
# Arguments: $1 - the report file.
# Returns: 0 when it does, 1 otherwise.
#######################################
report_has_executed_test() {
  local suite tests skipped=0
  suite="$(tr '\n' ' ' < "$1" | grep -o '<testsuite [^>]*>' | head -1)"
  [[ "$suite" =~ \ tests=\"([0-9]+)\" ]] || return 1
  tests="${BASH_REMATCH[1]}"
  if [[ "$suite" =~ \ skipped=\"([0-9]+)\" ]]; then skipped="${BASH_REMATCH[1]}"; fi
  [ "$tests" -gt "$skipped" ]
}

#######################################
# Checks every name of a -Dtest value against the reports; method parts and exclusions are left out.
# Arguments: $1 - the -Dtest value, or '*' for any test; the rest - Surefire report folders.
# Outputs: an ERROR line on stderr per name without an executed test.
# Returns: 0 when every name has one, 1 otherwise.
#######################################
require_tests_ran() {
  local pattern="$1" name dir report class found missing=0 names
  shift
  IFS=',' read -ra names <<< "$pattern"
  for name in "${names[@]}"; do
    name="${name%%#*}"
    name="${name//\//.}"; name="${name%.java}"; name="${name%.class}"
    [[ "$name" == '!'* ]] && continue
    [ -n "$name" ] || name='*'
    found=""
    for dir in "$@"; do
      for report in "$dir"/TEST-*.xml; do
        [ -e "$report" ] || continue
        class="${report##*/TEST-}"; class="${class%.xml}"
        # Unquoted $name: its wildcards are meant; a nested class counts for its outer class.
        if [[ "$class" == $name || "$class" == *.$name || "$class" == $name\$* || "$class" == *.$name\$* ]] \
          && report_has_executed_test "$report"; then
          found=1; break 2
        fi
      done
    done
    if [ -z "$found" ]; then
      echo "ERROR: no test ran for '$name' -- check the name (a skipped test does not count)." >&2
      missing=1
    fi
  done
  return "$missing"
}
