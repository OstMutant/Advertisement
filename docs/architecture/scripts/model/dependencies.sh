# shellcheck shell=bash
# ── Header ──────────────────────────────────────────────────────────────────
# Description: Per-module dependency extraction from each module's own pom.xml, the root project's own artifactId/version and the reverse ("who depends on me") lookup.
# Usage: sourced at top level by generate-architecture-model.sh in the order that script names, never run on its own.
# Uses: bash, awk.
# Env: None (reads REPO_ROOT and the variables set by the fragments sourced before it).
# Input: Root pom.xml and each module's pom.xml.
# Outputs: defines module_deps, reverse_deps_for_module, MODULES_JOINED, ROOT_ARTIFACT_ID, ROOT_VERSION.
# Returns: 0 on source; each function returns the status of its last command.
# ────────────────────────────────────────────────────────────────────────────

# Per-module reactor dependencies from pom.xml; parses one-line-per-tag blocks, not a general XML parser.
module_deps() {
  local module="$1"
  local pom="$REPO_ROOT/$module/pom.xml"
  [ -f "$pom" ] || return 0
  awk -v mods="${MODULES_JOINED}" '
    BEGIN { split(mods, modarr, ",") }
    /<dependency>/ { artifact=""; scope="compile"; optional="false"; next }
    /<artifactId>/ {
      gsub(/.*<artifactId>|<\/artifactId>.*/, "", $0)
      artifact = $0
      next
    }
    /<scope>/ {
      gsub(/.*<scope>|<\/scope>.*/, "", $0)
      scope = $0
      next
    }
    /<optional>true<\/optional>/ { optional = "true"; next }
    /<\/dependency>/ {
      is_module = 0
      for (i in modarr) if (modarr[i] == artifact) is_module = 1
      if (is_module) print artifact "|" scope "|" optional
    }
  ' "$pom"
}
MODULES_JOINED="$(IFS=,; echo "${MODULES[*]}")"

# Root pom.xml artifactId and version (the lines after </parent>), feeding the Module Versions line.
ROOT_ARTIFACT_ID="$(awk '/<\/parent>/{f=1;next} f && /<artifactId>/{gsub(/.*<artifactId>|<\/artifactId>.*/,""); print; exit}' "$REPO_ROOT/pom.xml")"
ROOT_VERSION="$(awk '/<\/parent>/{f=1;next} f && /<version>/{gsub(/.*<version>|<\/version>.*/,""); print; exit}' "$REPO_ROOT/pom.xml")"

# Reverse dependency lookup: which modules depend on the given module.
reverse_deps_for_module() {
  local target="$1"
  for m in "${MODULES[@]}"; do
    [ "$m" = "$target" ] && continue
    if module_deps "$m" | awk -F'|' -v t="$target" '$1==t{found=1} END{exit !found}'; then
      echo "$m"
    fi
  done
}

