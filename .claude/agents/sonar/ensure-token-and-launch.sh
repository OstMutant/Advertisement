#!/bin/bash
# ── Header ──────────────────────────────────────────────────────────────────
# Description: Ensures the local SonarQube server is up and its auth token is valid, then execs
#   into the real sonarqube-mcp Docker container -- this is the sonar-analyst agent's own
#   mcpServers `command`, re-run fresh on every agent dispatch (per Claude Code's own inline-MCP-
#   server lifecycle: connects when the subagent starts, disconnects when it finishes), so the
#   token is guaranteed current every single time, never a stale copy from whenever the Claude
#   Code process itself first started. The official distribution is a Docker image
#   (sonarsource/sonarqube-mcp) -- the npm package of the same name is deprecated/no longer
#   supported, not a viable alternative.
# Usage: invoked by Claude Code itself as sonar-analyst.md's mcpServers command -- never run
#   directly.
# Uses: bash, docker, curl, scripts/utils/ensure-sonar-token.sh's ensure_sonar_token and read_sonar_token,
#   scripts/utils/ensure-docker-plugins.sh's ensure_docker_compose, scripts/utils/docker-pull-retry.sh's
#   docker_pull_missing_retry.
# Env: SONARQUBE_URL, SONARQUBE_TOOLSETS -- set by the agent's own mcpServers env block, forwarded
#   through unchanged (SONARQUBE_TOOLSETS scopes the MCP server to only the tools sonar-analyst
#   actually needs -- quality-gates/issues/measures, keeping it within the ~4-5-tools-per-agent
#   range instead of the server's full ~20-tool default). SONARQUBE_TOKEN -- set by this script
#   itself (computed fresh below), not by the agent's env block -- never export this yourself.
# Input: scripts/sonar/docker-compose.sonar.yml, scripts/sonar/.sonar-token (git-ignored).
# Outputs: progress messages go to stderr, stdout carries only the protocol of the server; starts the
#   SonarQube server container if not already running (wiping its local scan history with `docker compose
#   down -v` when the embedded database cannot migrate); sets sonar.forceAuthentication=false; regenerates
#   scripts/sonar/.sonar-token if its token is invalid or missing; pulls the sonarsource/sonarqube-mcp image
#   if not already present locally.
# Returns: non-zero (set -e) when the token check or the image pull fails, before the exec;
#   otherwise whatever the real sonarqube-mcp container process returns -- exec replaces this
#   script's own process.
# ────────────────────────────────────────────────────────────────────────────
set -e

# stdout is the channel of the MCP protocol: everything printed before the server starts goes to stderr.
exec 3>&1 >&2

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../../.." && pwd)"
source "$ROOT/scripts/utils/ensure-sonar-token.sh"
source "$ROOT/scripts/utils/ensure-docker-plugins.sh"
source "$ROOT/scripts/utils/docker-pull-retry.sh"
ensure_docker_compose

COMPOSE_FILE="$ROOT/scripts/sonar/docker-compose.sonar.yml"
TOKEN_FILE="$ROOT/scripts/sonar/.sonar-token"
SONAR_URL="${SONARQUBE_URL:-http://localhost:9099}"

ensure_sonar_token "$COMPOSE_FILE" "$TOKEN_FILE" "$SONAR_URL"

SONARQUBE_TOKEN=$(read_sonar_token "$TOKEN_FILE")

# Pulls only when missing locally: this wrapper runs on every agent dispatch, too often for a Hub check.
docker_pull_missing_retry sonarsource/sonarqube-mcp

# --network host: reaches the SonarQube server's published localhost:9099 port.
exec >&3 3>&-
exec docker run --init -i --rm --network host \
  -e SONARQUBE_TOKEN="$SONARQUBE_TOKEN" \
  -e SONARQUBE_URL="$SONAR_URL" \
  -e SONARQUBE_TOOLSETS="${SONARQUBE_TOOLSETS:-}" \
  sonarsource/sonarqube-mcp
