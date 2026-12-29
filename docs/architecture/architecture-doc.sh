#!/bin/bash
# ── Header ──────────────────────────────────────────────────────────────────
# Description: Regenerates the architecture documentation model in a fresh, disposable container built
#   from docs/architecture/scripts/Dockerfile, then screenshots architecture-map.html unless --no-screenshot.
#   Repo source is tar-piped in and results are docker-cp'd out, so the host needs no Node/Python.
#   The generator's own output files are excluded from the upload and chmod'd 644 afterward.
# Usage: bash docs/architecture/architecture-doc.sh [--no-screenshot] [--rebuild-image]
#   (no flags)        regenerate the architecture model, then screenshot every screen of
#                      architecture-map.html
#   --no-screenshot   skip screenshotting architecture-map.html
#   --rebuild-image   force-rebuild the arch-doc-tools image even if one already exists and the
#                      Dockerfile hasn't changed -- picks up new base-image/package versions
#                      (e.g. a newer node:22-bookworm-slim or python3 patch release)
# Uses: bash, docker, tar, docs/architecture/scripts/Dockerfile's own arch-doc-tools image (built once,
#   rebuilt only when the Dockerfile itself changes or --rebuild-image is passed), docs/architecture/scripts/
#   screenshot-architecture-map.sh (own separate Playwright container), scripts/utils/docker-pull-retry.sh's
#   docker_pull_missing_bases, scripts/utils/usage-error.sh (usage_error), scripts/utils/agentic-output.sh,
#   .claude/nav/scripts/generate-command-tables.sh.
# Env: None.
# Input: repo source (every Java module, Liquibase changelog, ADR, backlog file the generator
#   scans).
# Outputs: docs/architecture/data/architecture-model.json and arch-embed-index.md,
#   docs/architecture/architecture-map.html, .claude/nav/adr-index.md and every generated pointer DECISIONS.md, all
#   chmod'd 644 on the host after copy-back; with screenshots enabled, PNG files under the screenshot script's own
#   output directory. All files are copied out of the container before any of them replaces its host file, so a failed
#   upload, generation or copy leaves the host files as they were. The command tables of .claude/commands/README.md
#   are rewritten first, on the host, and stay rewritten if a later step fails. Progress echoes to stdout bracket every
#   phase (image build/reuse, container start, upload, generation, copy-back, screenshots). The generation container
#   itself never persists past this script's own exit.
# Returns: 0 on success; non-zero if the command tables, the upload, the generation, a copy back or the screenshot step
#   fails; 2 on an unknown flag.
# ────────────────────────────────────────────────────────────────────────────
set -euo pipefail
SECONDS=0

DIR="$(cd "$(dirname "$0")" && pwd)"
ROOT="$(cd "$DIR/../.." && pwd)"
source "$ROOT/scripts/utils/docker-pull-retry.sh"
source "$ROOT/scripts/utils/agentic-output.sh"
source "$ROOT/scripts/utils/usage-error.sh"
NO_SCREENSHOT=false
REBUILD_IMAGE=false
for arg in "$@"; do
  case "$arg" in
    --no-screenshot) NO_SCREENSHOT=true ;;
    --rebuild-image) REBUILD_IMAGE=true ;;
    *) usage_error docs/architecture/architecture-doc.sh "Unknown flag: $arg" ;;
  esac
done
echo "Options: no-screenshot=$NO_SCREENSHOT rebuild-image=$REBUILD_IMAGE"
# The command tables of the commands README are written here, on the host, before the sources are uploaded.
bash "$ROOT/.claude/nav/scripts/generate-command-tables.sh"

GEN_CONTAINER="arch-doc-gen"
GEN_IMAGE="arch-doc-tools"
DOCKERFILE="$DIR/scripts/Dockerfile"

# ── Ensure the generation image exists and is current (rebuilds if Dockerfile changed since last
# build, or unconditionally with --rebuild-image) -- same staleness check
# scripts/build-and-test/run.sh's own image build uses. --rebuild-image passes --no-cache too --
# without it, Docker's own layer cache would just reproduce the identical image (the Dockerfile
# itself hasn't changed), defeating the point of picking up newer base-image/package versions. ──
if $REBUILD_IMAGE; then
  echo "Rebuilding $GEN_IMAGE image (--rebuild-image, ignoring Docker layer cache)..."
  docker_pull_missing_bases "$DOCKERFILE"
  docker build --no-cache -f "$DOCKERFILE" -t "$GEN_IMAGE" "$ROOT" >/dev/null
elif ! docker image inspect "$GEN_IMAGE" >/dev/null 2>&1; then
  echo "Building $GEN_IMAGE image..."
  docker_pull_missing_bases "$DOCKERFILE"
  docker build -f "$DOCKERFILE" -t "$GEN_IMAGE" "$ROOT" >/dev/null
else
  IMAGE_CREATED_EPOCH=$(date -d "$(docker image inspect -f '{{.Created}}' "$GEN_IMAGE")" +%s)
  DOCKERFILE_EPOCH=$(date -r "$DOCKERFILE" +%s)
  if [ "$DOCKERFILE_EPOCH" -gt "$IMAGE_CREATED_EPOCH" ]; then
    echo "Dockerfile changed since last build -- rebuilding $GEN_IMAGE image..."
    docker_pull_missing_bases "$DOCKERFILE"
    docker build -f "$DOCKERFILE" -t "$GEN_IMAGE" "$ROOT" >/dev/null
  else
    echo "$GEN_IMAGE image is up to date -- skipping rebuild."
  fi
fi

GEN_CMD="bash docs/architecture/scripts/generate-architecture-model.sh"

# ── Kill any leftover container from a prior run, start fresh, work, close ──────────────────────
echo "Removing any leftover $GEN_CONTAINER container from a previous run..."
docker rm -f "$GEN_CONTAINER" >/dev/null 2>&1 || true
echo "Starting fresh $GEN_CONTAINER container..."
docker run -d --name "$GEN_CONTAINER" "$GEN_IMAGE" sleep infinity >/dev/null
STAGE="$(mktemp -d)"
cleanup() {
  echo "Removing $GEN_CONTAINER container..."
  docker rm -f "$GEN_CONTAINER" >/dev/null 2>&1 || true
  rm -rf "$STAGE"
}
trap cleanup EXIT
docker exec "$GEN_CONTAINER" mkdir -p /repo

echo "Uploading repo source into $GEN_CONTAINER..."
UPLOAD_STATUS=(0 0)
tar -czf - --exclude='*/target' --exclude='.git' \
  --exclude='marketplace-app/src/main/frontend/generated' \
  --exclude='docs/architecture/architecture-map.html' \
  --exclude='docs/architecture/data/architecture-model.json' \
  -C "$ROOT" . \
  | docker exec -i "$GEN_CONTAINER" bash -c "cd /repo && tar -xzf -" \
  || UPLOAD_STATUS=("${PIPESTATUS[@]}")
# tar's status 1 only says that a file changed while it was read.
if [ "${UPLOAD_STATUS[0]}" -gt 1 ] || [ "${UPLOAD_STATUS[1]}" -ne 0 ]; then
  echo "ERROR: uploading the repo source failed (tar ${UPLOAD_STATUS[0]}, unpack ${UPLOAD_STATUS[1]})."
  exit 1
fi

echo "Upload complete. Running generation pipeline: $GEN_CMD"
GEN_EXIT=0
docker exec "$GEN_CONTAINER" bash -c "cd /repo && $GEN_CMD" || GEN_EXIT=$?
echo "Generation pipeline exited with code $GEN_EXIT."
[ "$GEN_EXIT" -eq 0 ] || exit "$GEN_EXIT"

echo "Copying generated files back to host..."
# A pointer DECISIONS.md is one whose first line carries the generator's own marker.
POINTER_LIST="$(docker exec "$GEN_CONTAINER" bash -c \
  'cd /repo && for f in */DECISIONS.md; do if head -1 "$f" | grep -q "(generated index)$"; then echo "$f"; fi; done')"
POINTERS=()
[ -z "$POINTER_LIST" ] || mapfile -t POINTERS <<< "$POINTER_LIST"
OUTPUT_FILES=(docs/architecture/data/architecture-model.json docs/architecture/data/arch-embed-index.md
  docs/architecture/architecture-map.html .claude/nav/adr-index.md "${POINTERS[@]}")
for f in "${OUTPUT_FILES[@]}"; do
  mkdir -p "$STAGE/$(dirname "$f")"
  docker cp "$GEN_CONTAINER:/repo/$f" "$STAGE/$f" || { echo "ERROR: could not copy $f out of $GEN_CONTAINER; no host file was changed."; exit 1; }
done
for f in "${OUTPUT_FILES[@]}"; do
  mkdir -p "$ROOT/$(dirname "$f")"
  cp "$STAGE/$f" "$ROOT/$f"
  chmod 644 "$ROOT/$f" 2>/dev/null || true
done
echo "Copied ${#OUTPUT_FILES[@]} files back."

if [ "$NO_SCREENSHOT" = false ]; then
  echo "Running screenshot pass (screenshot-architecture-map.sh)..."
  bash "$DIR/scripts/screenshot-architecture-map.sh"
fi
