#!/usr/bin/env bash
# ── Header ──────────────────────────────────────────────────────────────────
# Description: The one reader of the repo-root .env: a key's value is the first line that sets it,
#   without a trailing CR and without surrounding single quotes.
# Usage: source scripts/utils/env-file.sh, then call read_env_value <key> or load_env_defaults.
# Uses: bash, grep, head, cut, sed.
# Env: None.
# Input: the .env at the repo root (two levels above this file).
# Outputs: read_env_value prints the value; load_env_defaults sets ENV_<key> variables.
# Returns: 0, also when the file or the key is missing.
# ────────────────────────────────────────────────────────────────────────────

ENV_FILE="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)/.env"

#######################################
# Prints the value of one key.
# Globals: reads ENV_FILE.
# Arguments: $1 - the key.
# Outputs: the value on stdout, nothing when the file or the key is missing.
# Returns: 0 always.
#######################################
read_env_value() {
  local value=""
  if [ -f "$ENV_FILE" ]; then
    value="$(grep -E "^$1=" "$ENV_FILE" | head -1 | cut -d= -f2- || true)"
  fi
  value="${value%$'\r'}"
  if [[ "$value" =~ ^\'(.*)\'$ ]]; then
    value="${BASH_REMATCH[1]}"
  fi
  printf '%s' "$value"
}

#######################################
# Loads every key as ENV_<key>, not exported, so a variable the caller already has is never replaced.
# Globals: reads ENV_FILE; sets ENV_<key>.
# Arguments: none.
# Outputs: none.
# Returns: 0 always.
#######################################
load_env_defaults() {
  local key
  [ -f "$ENV_FILE" ] || return 0
  while IFS= read -r key; do
    printf -v "ENV_$key" '%s' "$(read_env_value "$key")"
  done < <(sed -n 's/^\([A-Za-z_][A-Za-z0-9_]*\)=.*/\1/p' "$ENV_FILE")
}
