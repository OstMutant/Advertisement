#!/usr/bin/env bash
# ── Header ──────────────────────────────────────────────────────────────────
# Description: Names what the build is made from and gives one hash of a set of files, so a caller can tell
#   whether the code is still the one an earlier run built and tested. Source this file and call the functions.
# Usage: source scripts/utils/source-fingerprint.sh; then source_paths <root> or hash_files <path>...
# Uses: bash, find, sort, xargs, sha1sum, cut, grep, sed.
# Env: None.
# Input: <root>/pom.xml (its <module> list) and the files under the paths given to hash_files.
# Outputs: the paths, or the hash, on stdout; nothing is written.
# Returns: per function; see below.
# ────────────────────────────────────────────────────────────────────────────

#######################################
# Echoes what the build container is given to build from: the root build files, the build script and what it
# sources, docs/api-collections (packed into a module's jar) and every module of the root pom.xml.
# Arguments: $1 - the repository root.
# Outputs: one path per line, relative to the root.
# Returns: 0, non-zero when pom.xml cannot be read or names no module.
#######################################
source_paths() {
  printf '%s\n' pom.xml mvnw .mvn lombok.config .env scripts/build-and-test/build.sh \
    scripts/utils/require-tests-ran.sh scripts/utils/source-fingerprint.sh docs/api-collections
  grep -oE '<module>[^<]+</module>' "$1/pom.xml" | sed -E 's#</?module>##g'
}

#######################################
# One hash over the name and content of every file under the paths, without build output, installed packages and test reports.
# Arguments: files or folders, relative to the current folder, so that two copies of one tree give one hash.
# Outputs: a 40 character hash.
# Returns: 0; under `set -o pipefail` non-zero when a path is missing or unreadable.
#######################################
hash_files() {
  find "$@" \( -name target -o -name node_modules -o -path '*/src/main/frontend/generated' \
    -o -path integration-tests/reports \) -prune \
    -o -type f -print0 | LC_ALL=C sort -z | xargs -0 sha1sum | sha1sum | cut -d' ' -f1
}
