#!/usr/bin/env bash
# ── Header ──────────────────────────────────────────────────────────────────
# Description: The one list of the files the architecture generator writes, and the test for a generated pointer file.
# Usage: source docs/architecture/scripts/generated-files.sh, or bash docs/architecture/scripts/generated-files.sh
#   (sourced)   defines the four path variables, prints nothing
#   (run)       prints the four paths and every generated pointer DECISIONS.md, one per line
# Uses: bash, head, grep.
# Env: None.
# Input: the first line of each top-level folder's DECISIONS.md (only when run).
# Outputs: GENERATED_JSON, GENERATED_MAP, GENERATED_EMBED_INDEX, GENERATED_ADR_INDEX, is_pointer_file, paths relative to the
#   repository root; when run, the list on stdout.
# Returns: 0.
# ────────────────────────────────────────────────────────────────────────────
GENERATED_JSON="docs/architecture/data/architecture-model.json"
GENERATED_MAP="docs/architecture/architecture-map.html"
GENERATED_EMBED_INDEX="docs/architecture/data/arch-embed-index.md"
GENERATED_ADR_INDEX=".claude/nav/adr-index.md"

# A generated pointer DECISIONS.md carries the generator's marker on its first line.
is_pointer_file() { [ -f "$1" ] && head -1 "$1" | grep -q '(generated index)$'; }

if [ "${BASH_SOURCE[0]}" = "$0" ]; then
  cd "$(dirname "${BASH_SOURCE[0]}")/../../.." || exit 1
  printf '%s\n' "$GENERATED_JSON" "$GENERATED_MAP" "$GENERATED_EMBED_INDEX" "$GENERATED_ADR_INDEX"
  for f in */DECISIONS.md; do
    if is_pointer_file "$f"; then echo "$f"; fi
  done
fi
