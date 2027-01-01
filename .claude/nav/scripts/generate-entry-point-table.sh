#!/usr/bin/env bash
# ── Header ──────────────────────────────────────────────────────
# Description: Writes the entry-point table of scripts/README.md from the headers of the scripts.
# Usage: bash .claude/nav/scripts/generate-entry-point-table.sh [--check]
#   (no flags)  rewrite the table
#   --check     write nothing; fail when the README differs from what would be written
# Uses: bash, awk, sed, grep, sort, diff, mktemp, chmod, mv, scripts/utils/agentic-output.sh,
#   scripts/utils/usage-error.sh (usage_error).
# Env: None.
# Input: the "Description:" header of every scripts/*.sh and scripts/*.bat; for a script whose body hands over to
#   another one (bash "$ROOT/<path>" "$@"), the header of that one.
# Outputs: rewrites the README between its "entry-points" markers, one row per script name; on stderr what cannot
#   be read, and with --check the difference.
# Returns: 0 = written (or current, with --check); 1 = a marker or a summary sentence of at most 100 characters is
#   missing, or with --check the README is not current (nothing is written); 2 = unknown flag; else the status of
#   the failed command.
# ─────────────────────────────────────────────────────────────────
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../../.." && pwd)"
README="$REPO_ROOT/scripts/README.md"
source "$REPO_ROOT/scripts/utils/agentic-output.sh"
source "$REPO_ROOT/scripts/utils/usage-error.sh"
CHECK=false
for arg in "$@"; do
  case "$arg" in
    --check) CHECK=true ;;
    *) usage_error .claude/nav/scripts/generate-entry-point-table.sh "Unknown flag: $arg" ;;
  esac
done

# Prints the "Description:" header of the script $1 as one line.
description() {
  awk '
    { sub(/\r$/, ""); comment = /^[[:space:]]*(#|REM|::)/; sub(/^[[:space:]]*(#|REM|::)[[:space:]]*/, "") }
    /^Description:/ { on = 1; sub(/^Description:[[:space:]]*/, "") }
    on && (!comment || /^(Usage|Uses|Env|Input|Outputs|Returns|Notes):/ || /^──/) { exit }
    on { text = text (text == "" ? "" : " ") $0 }
    END { print text }
  ' "$1"
}

grep -qx '<!-- entry-points:begin -->' "$README" && grep -qx '<!-- entry-points:end -->' "$README" ||
  { echo "$README: no <!-- entry-points:begin --> and <!-- entry-points:end --> pair" >&2; exit 1; }

names="$(for file in "$REPO_ROOT"/scripts/*.sh "$REPO_ROOT"/scripts/*.bat; do
  file="${file##*/}"
  echo "${file%.*}"
done | LC_ALL=C sort -u)"

broken=0
table="| Entry point | What it does | Real logic lives in |"$'\n'"|---|---|---|"
for name in $names; do
  entry="$name.sh"
  [ -f "$REPO_ROOT/scripts/$entry" ] || entry="$name.bat"
  link="[\`$entry\`]($entry)"
  if [ "$entry" = "$name.sh" ] && [ -f "$REPO_ROOT/scripts/$name.bat" ]; then link+=" / [\`.bat\`]($name.bat)"; fi
  logic="$(sed -nE 's#^bash "\$ROOT/([^"]+)" "\$@"\r?$#\1#p' "$REPO_ROOT/scripts/$entry")"
  where="the script itself"
  if [ -n "$logic" ]; then
    target="${logic#scripts/}"
    [ "$target" != "$logic" ] || target="../$logic"
    where="[\`$logic\`]($target)"
    for doc in README DECISIONS; do
      if [ "${logic%/*}" != scripts ] && [ -f "$REPO_ROOT/${logic%/*}/$doc.md" ]; then
        where+=" · [$doc](${target%/*}/$doc.md)"
      fi
    done
  fi
  source_file="${logic:-scripts/$entry}"
  what="$(description "$REPO_ROOT/$source_file")"
  what="${what%%. *}"
  what="${what%.}"
  if [ -z "$what" ] || [ "${#what}" -gt 100 ]; then
    echo "$source_file: its Description must start with a summary sentence of at most 100 characters" >&2
    broken=1
  fi
  table+=$'\n'"| $link | ${what//|/\\|} | $where |"
done
[ "$broken" -eq 0 ] || exit 1

tmp="$(mktemp "$README.XXXXXX.tmp")"
trap 'rm -f "$tmp"' EXIT
TABLE="$table" awk '
  /^<!-- entry-points:end -->$/ { inside = 0 }
  !inside { print }
  /^<!-- entry-points:begin -->$/ { print ENVIRON["TABLE"]; inside = 1 }
' "$README" > "$tmp"
if $CHECK; then
  if ! diff "$README" "$tmp" >&2; then
    echo "$README is not current: run bash .claude/nav/scripts/generate-entry-point-table.sh" >&2
    exit 1
  fi
  exit 0
fi
chmod 644 "$tmp"
mv "$tmp" "$README"
