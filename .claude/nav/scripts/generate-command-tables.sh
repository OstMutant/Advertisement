#!/usr/bin/env bash
# ── Header ──────────────────────────────────────────────────────
# Description: Writes the two command tables of .claude/commands/README.md: the project commands from their own files,
#   and in both tables how often each ran and failed, summed from the "Commands used" block of the closed tasks.
# Usage: bash .claude/nav/scripts/generate-command-tables.sh [--check]
#   (no flags)  rewrite the tables
#   --check     write nothing; fail when the README differs from what would be written
# Uses: bash, awk, sed, sort, cut, head, tail, diff, mktemp, chmod, mv, scripts/utils/agentic-output.sh, scripts/utils/usage-error.sh (usage_error).
# Env: None.
# Input: .claude/commands/*.md (frontmatter "description" or the first paragraph, "metadata" good_for and
#   not_good_for), backlog/completed/tasks/*.md, and the text cells of the README's built-in rows.
# Outputs: rewrites the README between its "project-commands" and "built-in-commands" markers, rows by Uses then name;
#   on stderr what cannot be read, and with --check the difference.
# Returns: 0 = written (or current, with --check); 1 = a marker, a command's two comments or a block entry's counts
#   are missing, or with --check the README is not current (nothing is written); 2 = unknown flag; else the status of
#   the failed command.
# ─────────────────────────────────────────────────────────────────
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../../.." && pwd)"
README="$REPO_ROOT/.claude/commands/README.md"
source "$REPO_ROOT/scripts/utils/agentic-output.sh"
source "$REPO_ROOT/scripts/utils/usage-error.sh"
CHECK=false
for arg in "$@"; do
  case "$arg" in
    --check) CHECK=true ;;
    *) usage_error .claude/nav/scripts/generate-command-tables.sh "Unknown flag: $arg" ;;
  esac
done

# Prints first sentence of the description, good_for and not_good_for of the command file $1, one per line.
command_texts() {
  awk -v q="'" '
    function value(line) {
      sub(/^[^:]*:[[:space:]]*/, "", line)
      if (line ~ "^" q ".*" q "$") { line = substr(line, 2, length(line) - 2); gsub(q q, q, line) }
      else if (line ~ /^".*"$/) line = substr(line, 2, length(line) - 2)
      return line
    }
    # A bare <word> outside code would be read as an HTML tag and vanish from the rendered table.
    function code(text,   part, n, i, out) {
      n = split(text, part, "`")
      for (i = 1; i <= n; i++) {
        if (i % 2) gsub(/<[A-Za-z][^<>]*>/, "`&`", part[i])
        out = out (i > 1 ? "`" : "") part[i]
      }
      return out
    }
    NR == 1 && /^---[[:space:]]*$/ { front = 1; next }
    front && /^---[[:space:]]*$/ { front = 0; next }
    front && /^description:/ { description = value($0); next }
    front && /^  good_for:/ { good = value($0); next }
    front && /^  not_good_for:/ { bad = value($0); next }
    front { next }
    !done && /^#/ { next }
    !done && NF { paragraph = paragraph (paragraph == "" ? "" : " ") $0; next }
    paragraph != "" { done = 1 }
    END {
      what = (description != "" ? description : paragraph)
      if (match(what, /\.( [A-Z(`]|$)/)) what = substr(what, 1, RSTART)
      gsub(/\|/, "\\\\|", what)
      print code(what); print code(good); print code(bad)
    }
  ' "$1"
}

# Prints the README lines between the markers named $1; fails, naming them, when one is missing.
between() {
  awk -v name="$1" '
    $0 == "<!-- " name ":end -->" { inside = 0; closed = 1 }
    inside { print }
    $0 == "<!-- " name ":begin -->" { inside = 1; opened = 1 }
    END { exit !(opened && closed) }
  ' "$README" || { echo "$README: no <!-- $1:begin --> and <!-- $1:end --> pair" >&2; return 1; }
}

files=() known=""
for file in "$REPO_ROOT"/.claude/commands/*.md; do
  name="${file##*/}"
  [ "$name" = README.md ] && continue
  files+=("$file")
  known+="${name%.md}"$'\n'
done
project="$(between project-commands)"
built_in="$(between built-in-commands)"
known+="$(sed -nE 's#^\| `/([^`[]*[^`[ ]).*#\1#p' <<< "$built_in")"

counts="$(awk -v known="$known" '
  BEGIN { total = split(known, names, "\n") }
  FNR == 1 { block = 0 }
  /^##/ { block = ($0 == "### Commands used"); next }
  block && (/^- / || /uses=/) {
    if (!match($0, / \| uses=[0-9]+ \| failed=[0-9]+( |$)/)) { print FILENAME ":" FNR ": " $0 > "/dev/stderr"; broken = 1; next }
    split(substr($0, RSTART), field, /[=| ]+/)
    text = substr($0, 3, RSTART - 3); gsub(/`/, "", text); sub(/^\//, "", text)
    name = ""
    for (i = 1; i <= total; i++)
      if (length(names[i]) > length(name) && index(text " ", names[i] " ") == 1) name = names[i]
    if (name == "") { split(text, word, " "); name = word[1] }
    uses[name] += field[3]; failed[name] += field[5]
  }
  END { for (name in uses) printf "%s\t%d\t%d\n", name, uses[name], failed[name]; exit broken }
' "$REPO_ROOT"/backlog/completed/tasks/*.md)"

declare -A uses=() failed=()
while IFS=$'\t' read -r name used fails; do
  [ -n "$name" ] || continue
  uses[$name]=$used
  failed[$name]=$fails
done <<< "$counts"

# Orders "uses<TAB>name<TAB>row" lines by uses, highest first, then name, and prints the rows.
ordered() {
  LC_ALL=C sort -t$'\t' -k1,1nr -k2,2 | cut -f3-
}

broken=0 rows=""
for file in "${files[@]}"; do
  name="${file##*/}"
  name="${name%.md}"
  { IFS= read -r what; IFS= read -r good; IFS= read -r bad; } <<< "$(command_texts "$file")"
  if [ -z "$good" ] || [ -z "$bad" ]; then
    echo "$file: no metadata good_for and not_good_for" >&2
    broken=1
  fi
  rows+="${uses[$name]:-0}"$'\t'"$name"$'\t'"| [\`/$name\`]($name.md) | $what | $good | $bad | ${uses[$name]:-0} | ${failed[$name]:-0} |"$'\n'
  unset "uses[$name]"
done
[ "$broken" -eq 0 ] || exit 1
project_table="$(head -n 2 <<< "$project")"$'\n'"$(printf '%s' "$rows" | ordered)"

rows=""
while IFS= read -r row; do
  name="$(sed -nE 's#^\| `/([^`[]*[^`[ ]).*#\1#p' <<< "$row")"
  text="${row% | * | * |}"
  # A row with no text and no counts left is one the script added for a name that is gone.
  if [[ ${text#*\` |} =~ ^[\|\ ]*$ ]] && [ -z "${uses[$name]:-}" ]; then continue; fi
  rows+="${uses[$name]:-0}"$'\t'"$name"$'\t'"$text | ${uses[$name]:-0} | ${failed[$name]:-0} |"$'\n'
  unset "uses[$name]"
done <<< "$(tail -n +3 <<< "$built_in")"
for name in "${!uses[@]}"; do
  rows+="${uses[$name]}"$'\t'"$name"$'\t'"| \`/$name\` | | | | ${uses[$name]} | ${failed[$name]} |"$'\n'
done
built_in_table="$(head -n 2 <<< "$built_in")"$'\n'"$(printf '%s' "$rows" | ordered)"

tmp="$(mktemp "$README.XXXXXX.tmp")"
trap 'rm -f "$tmp"' EXIT
PROJECT_TABLE="$project_table" BUILT_IN_TABLE="$built_in_table" awk '
  /^<!-- (project|built-in)-commands:end -->$/ { inside = 0 }
  !inside { print }
  $0 == "<!-- project-commands:begin -->" { print ENVIRON["PROJECT_TABLE"]; inside = 1 }
  $0 == "<!-- built-in-commands:begin -->" { print ENVIRON["BUILT_IN_TABLE"]; inside = 1 }
' "$README" > "$tmp"
if $CHECK; then
  if ! diff "$README" "$tmp" >&2; then
    echo "$README is not current: run bash .claude/nav/scripts/generate-command-tables.sh" >&2
    exit 1
  fi
  exit 0
fi
chmod 644 "$tmp"
mv "$tmp" "$README"
