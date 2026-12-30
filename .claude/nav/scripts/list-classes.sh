#!/usr/bin/env bash
# ── Header ──────────────────────────────────────────────────────
# Description: Prints every type of one Java module with its class comment, read from the sources on each run and
#   grouped by package (main sources, with --tests the test sources); under an interface of a spi package also the
#   classes of any module that implement it and those that hold it.
# Usage: bash .claude/nav/scripts/list-classes.sh <module> [--tests]
# Uses: bash, find, grep, sed, sort, paste, basename, dirname, scripts/utils/javadoc-purpose.sh (sourced).
# Env: None.
# Input: <module>/src/main/java (src/test/java with --tests), and for the interfaces of its spi packages every
#   */src/main/java.
# Outputs: the listing on stdout; the usage line on stderr.
# Returns: 0 = printed, 2 = no module, an unknown second argument or no such source folder, else the status of the
#   failed command.
# ─────────────────────────────────────────────────────────────────
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../../.." && pwd)"
source "$REPO_ROOT/scripts/utils/javadoc-purpose.sh"

MODULE="${1:-}"
case "${2:-}" in
  "") SOURCES=main ;;
  --tests) SOURCES=test ;;
  *) SOURCES="" ;;
esac
SRC="$REPO_ROOT/$MODULE/src/$SOURCES/java"
if [ -z "$MODULE" ] || [ -z "$SOURCES" ] || [ ! -d "$SRC" ]; then
  echo "Usage: bash .claude/nav/scripts/list-classes.sh <module> [--tests]" >&2
  exit 2
fi

#######################################
# Names of the classes of any module that have a line matching a pattern.
# Globals: MENTIONS (read).
# Arguments: $1 - an extended regular expression.
# Outputs: the names on one line, space separated; an empty line when none.
# Returns: 0 also when nothing matches, 1 when the search fails.
#######################################
classes_matching() {
  { grep -E "$1" <<< "$MENTIONS" || [ $? -eq 1 ]; } | sed 's#:.*##; s#.*/##; s#\.java$##' | sort -u | paste -sd' ' -
}

FILES="$(find "$SRC" -name '*.java' ! -name 'package-info.java' | sort)"
SPI_NAMES="$(sed -nE 's#.*/spi/([^/]+)\.java$#\1#p' <<< "$FILES" | paste -sd'|' -)"
MENTIONS=""
if [ "$SOURCES" = main ] && [ -n "$SPI_NAMES" ]; then
  MENTIONS="$(grep -rE --include='*.java' "\b($SPI_NAMES)\b" "$REPO_ROOT"/*/src/main/java)"
fi
last_dir=""
while IFS= read -r file; do
  path="${file#"$SRC"/}"
  dir="${path%/*}"
  name="$(basename "$file" .java)"
  [ "$dir" = "$last_dir" ] || { printf '\n%s\n' "${dir//\//.}"; last_dir="$dir"; }
  purpose="$(javadoc_purpose_for "$file")"
  printf -- '- %s — %s\n' "$name" "$purpose"
  if [[ "$dir" == */spi ]] && grep -qE "\binterface $name\b" "$file"; then
    impls="$(classes_matching "implements [^{]*\b$name\b")"
    users="$(classes_matching "(ComponentFactory|List)<[[:space:]]*${name}[[:space:]]*>|\b$name +[a-z][A-Za-z0-9_]* *[;,)=]")"
    printf '    implemented by: %s; used by: %s\n' "$impls" "$users"
  fi
done <<< "$FILES"
