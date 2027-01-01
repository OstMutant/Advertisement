#!/usr/bin/env bash
# ── Header ────────────────────────────────────────────────
# Description: The one answer of a project script to a wrong invocation: an unknown flag or a flag without its
#   value stops the script instead of being ignored.
# Usage: source scripts/utils/agentic-output.sh and this file, then usage_error <script path> <message>.
# Uses: bash, scripts/utils/agentic-output.sh (emit_agentic_error_block), sourced by the caller.
# Env: None.
# Input: None.
# Outputs: an ERROR line on stderr naming the script's header as the usage, and an AGENTIC_ERROR_BLOCK line.
# Returns: does not return; exits the caller with 2.
# ────────────────────────────────────────────────────────

#######################################
# Reports a wrong invocation and ends the script.
# Arguments: $1 - the script's path from the repo root; $2 - what is wrong.
# Outputs: see the header.
# Returns: exits 2.
#######################################
usage_error() {
  echo "ERROR: $2 -- see the usage at the top of $1" >&2
  emit_agentic_error_block "validation" "false" "arg-parsing" "${2//\"/}"
  exit 2
}
