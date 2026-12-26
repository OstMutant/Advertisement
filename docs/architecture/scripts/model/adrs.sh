# shellcheck shell=bash
# ── Header ──────────────────────────────────────────────────────────────────
# Description: ADR links per module read from the generated ADR index, and the thin pointer-only DECISIONS.md files for Maven modules that have no decision file of their own.
# Usage: sourced at top level by generate-architecture-model.sh in the order that script names, never run on its own.
# Uses: bash, sed, awk, grep.
# Env: None (reads REPO_ROOT and the variables set by the fragments sourced before it).
# Input: The ADR index and every module's DECISIONS.md.
# Outputs: defines adr_intent_for_module, all_adrs_json, json_adr_array, generate_pointer_decisions_md and the POINTER_DECISIONS_MODULES list; generate_pointer_decisions_md rewrites the pointer-only DECISIONS.md files in place.
# Returns: 0 on source; each function returns the status of its last command.
# ────────────────────────────────────────────────────────────────────────────

# ADR id and title per module from adr-index.md; links to the home DECISIONS.md, never restates ADR text.
adr_intent_for_module() {
  local module="$1"
  if [ -f "$ADR_INDEX" ]; then
    awk -F' \\| ' -v m="$module" '
      /^\| ADR-/ && $2 == m { sub(/^\| /, "", $1); sub(/ *\|$/, "", $6); print $1 "\x1f" $6 }
    ' "$ADR_INDEX"
  fi
}

# Flat, deduplicated list of every ADR across every module's DECISIONS.md, for the System screen's
# ADRs card/list -- reads .claude/nav/adr-index.md (same file adr_intent_for_module reads above), but
# keeps only each ADR's home-module row, skipping the extra "Also affects" cross-reference rows
# that table carries (same id string repeated once per affected module) so an ADR is counted once.
all_adrs_json() {
  local items_json="" first_i=true id module status applied title home
  if [ -f "$ADR_INDEX" ]; then
    local list
    list="$(new_list_file)"
    awk -F' \\| ' '/^\| ADR-/ { sub(/^\| /, "", $1); sub(/ *\|$/, "", $6); print $1 "\x1f" $2 "\x1f" $3 "\x1f" $5 "\x1f" $6 }' "$ADR_INDEX" > "$list" \
      || abort_generation "could not read $ADR_INDEX"
    while IFS=$'\x1f' read -r id module status applied title; do
      [ -z "$id" ] && continue
      home="$(echo "$id" | sed -n 's/^ADR-[0-9]\+ (\(.*\))$/\1/p')"
      [ -z "$home" ] && home="$module"
      [ "$module" != "$home" ] && continue
      $first_i || items_json="$items_json,"$'\n'
      first_i=false
      items_json="$items_json    {\"id\": \"$(json_escape "$id")\", \"module\": \"$(json_escape "$home")\", \"status\": \"$(json_escape "$status")\", \"applied\": ${applied:-null}, \"title\": \"$(json_escape "$title")\"}"
    done < "$list"
  fi
  echo "[$items_json"$'\n'"  ]"
}

# "file" is the home module from the id's "(home-module)" suffix, not $module (cross-listed ADRs live elsewhere).
json_adr_array() {
  local module="$1" items="$2" out="" first=true home
  while IFS=$'\x1f' read -r id title; do
    [ -z "$id" ] && continue
    home="$(echo "$id" | sed -n 's/^ADR-[0-9]\+ (\(.*\))$/\1/p')"
    [ -z "$home" ] && home="$module"
    $first || out="$out, "
    first=false
    out="$out{\"id\": \"$(json_escape "$id")\", \"title\": \"$(json_escape "$title")\", \"file\": \"$(json_escape "$home/DECISIONS.md")\"}"
  done <<< "$items"
  echo "[$out]"
}

# Generated pointer-only DECISIONS.md for modules with no file of their own; never hand-edited.
POINTER_DECISIONS_MODULES=()
for m in "${MODULES[@]}"; do
  f="$REPO_ROOT/$m/DECISIONS.md"
  # Regenerate when the file is missing or is a previous generated pointer (marker on line 1).
  if [ ! -f "$f" ] || head -1 "$f" | grep -q '(generated index)$'; then
    POINTER_DECISIONS_MODULES+=("$m")
  fi
done

# FULL_DECISIONS_MODULES: Maven modules not in POINTER_DECISIONS_MODULES, plus the non-Maven tooling dirs.
for m in "${MODULES[@]}"; do
  is_pointer=false
  for p in "${POINTER_DECISIONS_MODULES[@]}"; do [ "$p" = "$m" ] && is_pointer=true; done
  $is_pointer || FULL_DECISIONS_MODULES+=("$m")
done
FULL_DECISIONS_MODULES+=("${FULL_DECISIONS_NON_MODULE_DIRS[@]}")

generate_pointer_decisions_md() {
  local module="$1" items home id title content
  items="$(adr_intent_for_module "$module")"
  content="$(
    echo "# $module — Decisions (generated index)"
    echo
    echo "This module has no \`DECISIONS.md\` of its own — decisions about it are recorded in"
    echo "other modules' files and cross-listed here via their own \`**Also affects:**\` tag."
    echo "Do not hand-edit this file — add \`**Also affects:** $module\` to the real ADR in its"
    echo "home file instead, then regenerate via \`bash docs/architecture/scripts/generate-architecture-model.sh\`."
    echo
    if [ -z "$items" ]; then
      echo "No ADRs currently cross-reference this module."
    else
      while IFS=$'\x1f' read -r id title; do
        [ -z "$id" ] && continue
        home="$(echo "$id" | sed -n 's/^ADR-[0-9]\+ (\(.*\))$/\1/p')"
        [ -z "$home" ] && home="$module"
        echo "- [$id](../$home/DECISIONS.md) — $title"
      done <<< "$items"
    fi
  )"
  # A write failure warns and continues instead of aborting the whole model generation.
  if ! printf '%s\n' "$content" > "$REPO_ROOT/$module/DECISIONS.md" 2>/dev/null; then
    echo "WARNING: could not write $module/DECISIONS.md (write-permission issue in this" \
         "environment) -- leaving the existing file as-is, skipping this module's pointer refresh." >&2
  fi
}
for m in "${POINTER_DECISIONS_MODULES[@]}"; do generate_pointer_decisions_md "$m"; done

