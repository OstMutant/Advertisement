#!/usr/bin/env bash
# ── Header ──────────────────────────────────────────────────────────────────
# Description: Checks the "paths:" frontmatter globs of the .claude/rules/*.md files against the
#   repo's folders and reports any directory elsewhere in the tree sharing the same basename --
#   Claude Code's path-scoped rule matcher is not anchored to the repo root (see .claude/nav/rules-loading.md), so a bare "name/**" pattern also matches "name" appearing as a
#   path segment anywhere, not only at the top level.
# Usage: bash .claude/nav/scripts/check-rule-path-globs.sh [RULE_FILE]
#   (no argument)  every .claude/rules/*.md file
#   RULE_FILE      that file only
# Uses: bash, git, awk, grep, sed, sort.
# Env: None.
# Input: the "paths:" frontmatter line of each checked file; the folders of the tracked and new
#   files (git ignore rules apply, so build, report and log output is left out, as are
#   .claude/worktrees).
# Outputs: one report line per unintended match to stdout; a summary count at the end.
# Returns: 0 after a check, whatever it found -- informational, not a CI gate; 2 when RULE_FILE is
#   not a file; non-zero when the files cannot be listed.
# ────────────────────────────────────────────────────────────────────────────
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../../.." && pwd)"
cd "$REPO_ROOT"

if [ "$#" -gt 0 ]; then
    [ -f "$1" ] || { echo "Not a file: $1" >&2; exit 2; }
    rule_files=("$1")
else
    rule_files=(.claude/rules/*.md)
fi

# Every folder of every tracked or new file, listed once for all rule files.
ALL_DIRS="$(git ls-files --cached --others --exclude-standard \
    | awk -F/ '!/^\.claude\/worktrees\// { p = ""; for (i = 1; i < NF; i++) { p = (i == 1) ? $i : p "/" $i; print p } }' \
    | sort -u)"

total_findings=0

for rule_file in "${rule_files[@]}"; do
    [ -f "$rule_file" ] || continue
    grep -q '^paths:' "$rule_file" || continue   # README.md and any future non-scoped file
    globs=$(grep -m1 '^paths:' "$rule_file" | grep -oE '"[^"]+"' | tr -d '"')

    while IFS= read -r glob; do
        [ -z "$glob" ] && continue
        case "$glob" in \*\*/*) continue ;; esac   # a pattern meant to match anywhere
        case "$glob" in */\*\*) ;; *) continue ;; esac   # only "<dir>/**" is checked
        base="${glob%/\*\*}"

        matches=$(echo "$ALL_DIRS" | grep -E "(^|/)${base}\$" || true)
        match_count=$(echo "$matches" | grep -c . || true)

        if [ "$match_count" -gt 1 ]; then
            echo "UNINTENDED MATCH — $rule_file (paths: \"$glob\"):"
            echo "$matches" | grep -v "^${base}\$" | sed 's/^/    /'
            total_findings=$((total_findings + 1))
        fi
    done <<< "$globs"
done

echo ""
echo "Checked ${#rule_files[@]} rule files, $total_findings with unintended path matches."
exit 0
