# shellcheck shell=bash
# ── Header ──────────────────────────────────────────────────────────────────
# Description: Per-module signals read from real source: ArchUnit coupling metrics, module domain grouping, entities, key services, contracts, owned tables and the one-line module descriptions taken from the root project instructions.
# Usage: sourced at top level by generate-architecture-model.sh in the order that script names, never run on its own.
# Uses: bash, grep, find, awk, python3, run_node.
# Env: None (reads REPO_ROOT and the variables set by the fragments sourced before it).
# Input: Java sources and Javadoc, Liquibase changelogs, root CLAUDE.md, the ArchUnit metrics JSON.
# Outputs: defines ARCHUNIT_METRICS_FILE(_FALLBACK), spi_owns_iface, javadoc_purpose_for and the MODULE_DOMAIN / MODULE_KEYSERVICES / MODULE_CONTRACT / MODULE_ENTITY / MODULE_TABLES / MODULE_DESCRIPTION tables.
# Returns: 0 on source; each function returns the status of its last command.
# ────────────────────────────────────────────────────────────────────────────

# Optional ArchUnit metrics from a prior run's output; never triggered here.
ARCHUNIT_METRICS_FILE="$REPO_ROOT/marketplace-app/target/architecture-metrics.json"
ARCHUNIT_METRICS_FILE_FALLBACK="$REPO_ROOT/scripts/build-and-test/reports/architecture-metrics.json"

# Exit 0 = ArchUnit spiEdges confirm module $1 owns SPI $2, 1 = confirm it does not, 2 = no data (callers fall back).
spi_owns_iface() {
  local mod="$1" iface="$2" archunit_file=""
  [ -f "$ARCHUNIT_METRICS_FILE" ] && archunit_file="$ARCHUNIT_METRICS_FILE"
  [ -z "$archunit_file" ] && [ -f "$ARCHUNIT_METRICS_FILE_FALLBACK" ] && archunit_file="$ARCHUNIT_METRICS_FILE_FALLBACK"
  [ -z "$archunit_file" ] && return 2
  python3 -c "
import json, sys
data = json.load(open(sys.argv[1]))
edges = data.get('spiEdges', {}).get(sys.argv[3])
if edges is None:
    sys.exit(2)
owns = any(m['module'] == sys.argv[2] for m in edges.get('implementations', [])) or any(c['module'] == sys.argv[2] for c in edges.get('callers', []))
sys.exit(0 if owns else 1)
" "$archunit_file" "$mod" "$iface"
}

# Javadoc text above a type declaration, markup stripped; empty when the type has none.
javadoc_purpose_for() {
  local file="$1"
  awk '
    /^[[:space:]]*(public[[:space:]]+)?(final[[:space:]]+)?(abstract[[:space:]]+)?(static[[:space:]]+)?(class|interface|record|enum)[[:space:]]+/ && !found { target=NR; found=1 }
    { lines[NR] = $0 }
    END {
      if (!found) { exit }
      i = target - 1
      while (i > 0 && (lines[i] ~ /^[[:space:]]*$/ || lines[i] ~ /^[[:space:]]*@/)) i--
      if (lines[i] !~ /\*\/[[:space:]]*$/) exit
      end = i
      while (i > 0 && lines[i] !~ /^[[:space:]]*\/\*\*/) i--
      start = i
      if (lines[start] !~ /^[[:space:]]*\/\*\*/) exit
      out = ""
      for (j = start; j <= end; j++) {
        line = lines[j]
        gsub(/^[[:space:]]*\/\*\*[[:space:]]*/, "", line)
        gsub(/[[:space:]]*\*\/[[:space:]]*$/, "", line)
        gsub(/^[[:space:]]*\*[[:space:]]?/, "", line)
        if (line != "") {
          out = (out == "" ? line : out " " line)
        }
      }
      gsub(/\{@code /, "", out); gsub(/\{@link /, "", out); gsub(/\}/, "", out)
      print out
    }
  ' "$file"
}

# ── Domain grouping + Entities/Key Services/Contract lists per module -- live, same real signals
# bounded_contexts_json() uses further down (real @Table classes, real *Service classes, real SPI
# interface `implements` relationships), just keyed by module instead of by domain. Each line is
# "name<TAB>file<TAB>description" (json_named_file_array()'s 3-column shape) -- file/description
# feed the Module screen's real file links + Javadoc one-liners.
declare -A MODULE_DOMAIN MODULE_KEYSERVICES MODULE_CONTRACT MODULE_ENTITY
for bc_d in "${BC_DOMAIN_ORDER[@]}"; do
  bc_m="${BC_DOMAIN_MODULE[$bc_d]}"
  MODULE_DOMAIN["$bc_m"]="${BC_DOMAIN_LABEL[$bc_d]}"
  [ "$bc_d" = "Shared" ] || [ "$bc_d" = "UI" ] && continue
  MODULE_ENTITY["$bc_m"]="$( (grep -rl '^@Table\|@Table(' "$REPO_ROOT/$bc_m/src/main/java" --include='*.java' 2>/dev/null || true) | sort | while read -r ef; do
    printf '%s\t%s\t%s\n' "$(basename "$ef" .java)" "${ef#"$REPO_ROOT"/}" "$(javadoc_purpose_for "$ef")"
  done)"$'\n'
  MODULE_KEYSERVICES["$bc_m"]="$(find "$REPO_ROOT/$bc_m/src/main/java" -name '*Service.java' 2>/dev/null | sort | while read -r sf; do
    printf '%s\t%s\t%s\n' "$(basename "$sf" .java)" "${sf#"$REPO_ROOT"/}" "$(javadoc_purpose_for "$sf")"
  done)"$'\n'
  MODULE_CONTRACT["$bc_m"]="$( (find "$REPO_ROOT/platform-commons/src/main/java" -path '*/spi/*.java' | sort | while read -r ifile; do
    iface="$(basename "$ifile" .java)"
    owns=2
    spi_owns_iface "$bc_m" "$iface" && owns=0 || owns=$?
    if [ "$owns" = 2 ]; then
      grep -qlP "implements\s+.*\b${iface}\b" -r --include='*.java' "$REPO_ROOT/$bc_m/src/main/java" 2>/dev/null && owns=0
    fi
    [ "$owns" = 0 ] && printf '%s\t%s\t%s\n' "$iface" "${ifile#"$REPO_ROOT"/}" "$(javadoc_purpose_for "$ifile")"
    true
  done) || true)"$'\n'
done
# Orchestrator calls Ports via ComponentFactory<XPort> rather than implementing them -- the
# generic "implements XPort" grep above finds nothing for it, so override with the real signal:
# which *Port types it actually injects.
if [ -n "$bc_orch_mod" ]; then
  MODULE_CONTRACT["$bc_orch_mod"]="$( (find "$REPO_ROOT/platform-commons/src/main/java" -path '*/spi/*.java' | sort | while read -r ifile; do
    iface="$(basename "$ifile" .java)"
    owns=2
    spi_owns_iface "$bc_orch_mod" "$iface" && owns=0 || owns=$?
    if [ "$owns" = 2 ]; then
      grep -qlP "ComponentFactory<\s*${iface}\s*>|\b${iface}\s+\w+\s*;" -r --include='*.java' "$REPO_ROOT/$bc_orch_mod/src/main/java" 2>/dev/null && owns=0
    fi
    [ "$owns" = 0 ] && printf '%s\t%s\t%s\n' "$iface" "${ifile#"$REPO_ROOT"/}" "$(javadoc_purpose_for "$ifile")"
    true
  done) || true)"$'\n'
fi
# Structural modules the domain map above doesn't cover -- fallback labels, confidence: manual
# either way (both paths are heuristic, not extracted).
MODULE_DOMAIN["marketplace-app"]="${MODULE_DOMAIN[marketplace-app]:-UI/Application Layer}"
MODULE_DOMAIN["query-lib"]="${MODULE_DOMAIN[query-lib]:-Shared Kernel}"
MODULE_DOMAIN["html-sanitizer-lib"]="${MODULE_DOMAIN[html-sanitizer-lib]:-Shared Kernel}"
MODULE_DOMAIN["integration-tests"]="${MODULE_DOMAIN[integration-tests]:-Testing}"

# ── Table ownership per module, live from the real Liquibase changelogs (table name + module are
# both derivable straight from liquibase-schema-to-json.js's output -- no markdown parsing needed).
declare -A MODULE_TABLES
while IFS=$'\t' read -r tbl_module tbl_name; do
  [ -z "$tbl_name" ] && continue
  MODULE_TABLES["$tbl_module"]="${MODULE_TABLES[$tbl_module]:-}$tbl_name"$'\n'
done < <(
  files=()
  for f in "${DB_ERD_CHANGELOG_FILES[@]}"; do files+=("$REPO_ROOT/$f"); done
  run_node "$REPO_ROOT/docs/architecture/scripts/liquibase-schema-to-json.js" "$REPO_ROOT" "${files[@]}" \
    | run_node -e 'let d="";process.stdin.on("data",c=>d+=c);process.stdin.on("end",()=>JSON.parse(d).forEach(t=>console.log(t.module+"\t"+t.name)))'
)

# ── One-line module descriptions, reused from root CLAUDE.md's "Module Layout" ASCII tree ──────
# (already a clean, one-line-per-module, consistently-formatted description -- no need to write a
# second copy).
declare -A MODULE_DESCRIPTION
if [ -f "$ROOT_CLAUDE_MD" ]; then
  while IFS= read -r line; do
    line="${line%$'\r'}"
    if [[ "$line" =~ ^[├└]──\ ([a-z0-9-]+)[[:space:]]+—\ (.+)$ ]]; then
      MODULE_DESCRIPTION["${BASH_REMATCH[1]}"]="${BASH_REMATCH[2]}"
    fi
  done < "$ROOT_CLAUDE_MD"
fi

