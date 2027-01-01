#!/usr/bin/env bash
# ── Header ──────────────────────────────────────────────────────────────────
# Description: Ensures the local SonarQube server container is up (waiting through a
#   DB_MIGRATION_NEEDED cycle if needed) and that the stored auth token authenticates against it,
#   regenerating via admin/admin if not. The token lives in a git-ignored file, so a missing file
#   counts as an invalid token. Shared by scripts/sonar/run.sh, the sonar-analyst agent's
#   MCP-launch wrapper and the architecture-model metrics, so this logic exists in exactly one place. Source this file, call
#   ensure_sonar_token and read_sonar_token.
# Usage: source scripts/utils/ensure-sonar-token.sh; then call
#   ensure_sonar_token <compose_file> <token_file> <sonar_url>, or read_sonar_token <token_file>.
# Uses: bash, docker, curl, scripts/utils/docker-pull-retry.sh (docker_pull_missing_retry).
# Env: SONAR_READY_TIMEOUT_SECONDS (default 600) -- how long to wait for the server to report UP.
# Input: the token file passed as an argument (read; absent counts as invalid); other paths passed as arguments.
# Outputs: starts/migrates the SonarQube server container if needed (wiping its local scan history
#   with `docker compose down -v` when the embedded database cannot migrate); sets
#   sonar.forceAuthentication=false on every call; writes a regenerated token into <token_file> if
#   the existing one was invalid or missing; progress messages to stdout; read_sonar_token prints
#   the token read from <token_file>.
# Returns: 0 on success; 1 if admin/admin token generation itself failed; 2 if the server did not report UP in time;
#   3 if the images could not be listed or pulled.
# ────────────────────────────────────────────────────────────────────────────
source "$(dirname "${BASH_SOURCE[0]}")/docker-pull-retry.sh"

#######################################
# Prints the first line of a token file without carriage returns; prints nothing if the file is missing.
# Arguments:
#   $1 - token_file: path to the git-ignored token file.
# Outputs: the token to stdout (empty when the file does not exist).
# Returns: 0.
#######################################
read_sonar_token() {
  [ -f "$1" ] && tr -d '\r' < "$1" | head -1
  return 0
}

#######################################
# Pulls the images of a compose file that are missing locally.
# Arguments:
#   $1 - compose_file: path to the compose file.
# Outputs: what docker_pull_missing_retry prints.
# Returns: 0 on success, non-zero when the images cannot be listed or a pull fails.
#######################################
pull_compose_images() {
  local image_list
  local -a images
  image_list="$(docker compose -f "$1" config --images)" || return 1
  mapfile -t images <<< "$image_list"
  docker_pull_missing_retry "${images[@]}"
}

#######################################
# Ensures the SonarQube server at $3 is reachable and the token stored in $2 authenticates
# against it, regenerating via admin/admin if not.
# Arguments:
#   $1 - compose_file: path to docker-compose.sonar.yml.
#   $2 - token_file: path to the git-ignored token file (read and written for the token).
#   $3 - sonar_url: e.g. http://localhost:9099.
# Outputs: progress messages to stdout; starts the compose containers; wipes the server's volumes with
#   `down -v` when the embedded database cannot migrate; sets sonar.forceAuthentication=false; writes
#   a regenerated token into $2; "ERROR: failed to generate SonarQube token..." if admin/admin
#   token generation itself fails.
# Returns: 0 on success, 1 if a token could not be had, 2 if the server did not report UP in time,
#   3 if the images could not be listed or pulled.
#######################################
ensure_sonar_token() {
  local compose_file="$1" token_file="$2" sonar_url="$3"

  pull_compose_images "$compose_file" || return 3
  docker compose -f "$compose_file" up -d

  echo "Waiting for SonarQube to be ready..."
  local migration_triggered="" limit="${SONAR_READY_TIMEOUT_SECONDS:-600}" deadline
  deadline=$(( $(date +%s) + limit ))
  while true; do
    local status
    status=$(curl -s --max-time 10 "$sonar_url/api/system/status" | grep -o '"status":"[^"]*"' | cut -d'"' -f4)
    [ "$status" = "UP" ] && break
    if [ "$(date +%s)" -ge "$deadline" ]; then
      echo "ERROR: SonarQube at $sonar_url did not report UP within ${limit} s (last status: ${status:-no answer})." >&2
      return 2
    fi
    if [ "$status" = "DB_MIGRATION_NEEDED" ] && [ -z "$migration_triggered" ]; then
      migration_triggered=1
      echo "SonarQube schema needs migrating after the image update — triggering..."
      local migrate_result
      migrate_result=$(curl -s --max-time 30 -X POST "$sonar_url/api/system/migrate_db")
      if echo "$migrate_result" | grep -q '"state":"NOT_SUPPORTED"'; then
        echo "Migration not supported on the embedded database — wiping local scan history and starting fresh on the new image..."
        docker compose -f "$compose_file" down -v
        pull_compose_images "$compose_file" || return 3
        docker compose -f "$compose_file" up -d
      fi
    fi
    sleep 5
  done
  echo "SonarQube ready."

  curl -s --max-time 30 -u admin:admin -X POST "$sonar_url/api/settings/set" \
    -d "key=sonar.forceAuthentication&value=false" >/dev/null

  local current_token
  current_token=$(read_sonar_token "$token_file")
  if ! curl -s --max-time 30 -u "$current_token:" "$sonar_url/api/authentication/validate" | grep -q '"valid":true'; then
    echo "Sonar token invalid or missing — generating new token..."
    local new_token
    new_token=$(curl -s --max-time 30 -u admin:admin -X POST "$sonar_url/api/user_tokens/generate" \
      -d "name=claude-$(date +%s)" | grep -o '"token":"[^"]*"' | cut -d'"' -f4)
    if [ -z "$new_token" ]; then
      echo "ERROR: failed to generate SonarQube token. Check admin credentials."
      return 1
    fi
    printf '%s\n' "$new_token" > "$token_file"
    echo "New token saved to $token_file."
  fi
}
