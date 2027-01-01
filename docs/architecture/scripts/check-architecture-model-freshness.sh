#!/usr/bin/env bash
# ── Header ──────────────────────────────────────────────────────────────────
# Description: Manual check -- fails if the committed docs/architecture/data/architecture-model.json or
#   docs/architecture/architecture-map.html are stale (out of sync with what
#   generate-architecture-model.sh would produce from current repo state). Backs up every file the generator writes,
#   regenerates in place, diffs those two, then restores all of them -- the restore is guarded so an
#   interrupted run can never overwrite an intact committed file with a truncated backup.
# Usage: bash docs/architecture/scripts/check-architecture-model-freshness.sh
# Uses: bash, sed, diff, head, grep, mktemp; calls generate-architecture-model.sh as a subprocess, and
#   generated-files.sh for the files it writes.
# Env: None.
# Input: the committed architecture-model.json + architecture-map.html, plus everything
#   generate-architecture-model.sh itself reads.
# Outputs: an ERROR line naming which file is stale, or that the generator failed; every file generated-files.sh
#   lists is left as it was found, the restored ones with mode 644.
# Returns: 0 = up to date; 1 = stale (or the files don't exist yet); 2 = the generator failed, so freshness is unknown.
# ────────────────────────────────────────────────────────────────────────────
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../../.." && pwd)"
source "$REPO_ROOT/docs/architecture/scripts/generated-files.sh"
JSON="$REPO_ROOT/$GENERATED_JSON"
HTML="$REPO_ROOT/$GENERATED_MAP"

if [ ! -f "$JSON" ] || [ ! -f "$HTML" ]; then
  echo "ERROR: architecture-model.json / architecture-map.html don't exist yet."
  echo "Run: bash docs/architecture/scripts/generate-architecture-model.sh and commit the result."
  exit 1
fi

GENERATED_LIST="$(bash "$REPO_ROOT/docs/architecture/scripts/generated-files.sh")"
mapfile -t GENERATED <<< "$GENERATED_LIST"
BACKUP_DIR="$(mktemp -d)"
for f in "${GENERATED[@]}"; do
  mkdir -p "$BACKUP_DIR/$(dirname "$f")"
  if [ -f "$REPO_ROOT/$f" ]; then cp "$REPO_ROOT/$f" "$BACKUP_DIR/$f"; fi
done
declare -A HAD_DECISIONS=()
for f in "$REPO_ROOT"/*/DECISIONS.md; do HAD_DECISIONS["$f"]=1; done

# Restores a committed file only from a non-empty backup, so an interrupted check never corrupts it.
restore_committed() {
  local f
  for f in "${GENERATED[@]}"; do
    if [ -s "$BACKUP_DIR/$f" ]; then
      mv -f "$BACKUP_DIR/$f" "$REPO_ROOT/$f"
      chmod 644 "$REPO_ROOT/$f"  # the moved file must stay world-readable for the working-tree sync
    elif [ ! -e "$BACKUP_DIR/$f" ]; then
      rm -f "$REPO_ROOT/$f"  # it did not exist before the check
    fi
  done
  for f in "$REPO_ROOT"/*/DECISIONS.md; do
    if [ -z "${HAD_DECISIONS[$f]:-}" ] && is_pointer_file "$f"; then rm -f "$f"; fi
  done
  rm -rf "$BACKUP_DIR"
}
trap restore_committed EXIT
BACKUP_JSON="$BACKUP_DIR/$GENERATED_JSON"
BACKUP_HTML="$BACKUP_DIR/$GENERATED_MAP"

if ! bash "$REPO_ROOT/docs/architecture/scripts/generate-architecture-model.sh" > /dev/null; then
  echo "ERROR: the generator failed, so freshness is unknown -- see its output above." >&2
  exit 2
fi

# Normalizes sonarMetrics.analysisDate and drops the per-machine testReports and runLogs sections before diffing.
normalize() { sed -E -e 's/"analysisDate": ?"[^"]*"/"analysisDate": "NORMALIZED"/' -e '/^  "(testReports|runLogs)": /d' "$1"; }

stale=0
if ! diff -q <(normalize "$BACKUP_JSON") <(normalize "$JSON") > /dev/null 2>&1; then
  echo "ERROR: architecture-model.json is stale (out of sync with pom.xml/DECISIONS.md/backlog/.claude/nav/flows.md/.claude/commands/.claude/skills)."
  stale=1
fi
if ! diff -q <(normalize "$BACKUP_HTML") <(normalize "$HTML") > /dev/null 2>&1; then
  echo "ERROR: architecture-map.html is stale (out of sync with architecture-model.json)."
  stale=1
fi

if [ "$stale" -ne 0 ]; then
  echo "Run: bash docs/architecture/scripts/generate-architecture-model.sh, review the diff, and commit the result."
  exit 1
fi

echo "architecture-model.json / architecture-map.html are up to date."
exit 0
