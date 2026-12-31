# shellcheck shell=bash
# ── Header ──────────────────────────────────────────────────────────────────
# Description: The module list in pom.xml reactor order, the Liquibase changelog files to read, and the domain-to-module mapping with the bounded-context tables derived from each module's own pom.xml.
# Usage: sourced at top level by generate-architecture-model.sh in the order that script names, never run on its own.
# Uses: bash, sed, grep, find.
# Env: None (reads REPO_ROOT and the variables set by the fragments sourced before it).
# Input: Root pom.xml, each module's pom.xml and db/*/changes/ changelogs.
# Outputs: defines MODULES, MODULE_ROLE, STARTER_SRC_ROOTS, UI_SPI_DIRS, ORCH_SPI_DIRS, DB_ERD_CHANGELOG_FILES, the BC_* domain, label and category tables and bc_domain_of_entity_type.
# Returns: 0 on source, 1 when a module pom.xml has no architecture.boundedContext property or an unknown value; each function returns the status of its last command.
# ────────────────────────────────────────────────────────────────────────────

# ── Module list, in pom.xml reactor order ───────────────────────────────────────────────────
module_list="$(new_list_file)"
sed -n '/<modules>/,/<\/modules>/p' "$REPO_ROOT/pom.xml" \
  | grep -o '<module>[^<]*</module>' | sed 's/<module>\(.*\)<\/module>/\1/' > "$module_list" \
  || abort_generation "no module could be read from pom.xml"
mapfile -t MODULES < "$module_list"

# DB_ERD_CHANGELOG_FILES: every changelog under db/*/changes/ holding a createTable, discovered per module.
DB_ERD_CHANGELOG_FILES=()
for erd_mod in "${MODULES[@]}"; do
  [ -d "$REPO_ROOT/$erd_mod/src/main/resources/db" ] || continue
  erd_list="$(new_list_file)"
  find "$REPO_ROOT/$erd_mod/src/main/resources/db" -mindepth 3 -maxdepth 3 -name "*.xml" | sort > "$erd_list" \
    || abort_generation "could not list the changelogs of $erd_mod"
  while IFS= read -r erd_file; do
    [ -z "$erd_file" ] && continue
    grep -q '<createTable\|<setColumnRemarks' "$erd_file" && DB_ERD_CHANGELOG_FILES+=("${erd_file#"$REPO_ROOT/"}")
  done < "$erd_list"
done

# Domain-to-module mapping read from each pom.xml's architecture.boundedContext property; a module without it, or with an unknown value, stops the run.
declare -A BC_DOMAIN_MODULE=() BC_DOMAIN_LABEL=() MODULE_ROLE=()
BC_DOMAIN_ORDER=() BC_DOMAIN_ORDER_STARTERS=()
bc_shared_mod="" bc_ui_mod="" bc_orch_mod="" bc_restapi_mod="" bc_mcp_mod=""
for bc_mod in "${MODULES[@]}"; do
  bc_kind="$(sed -n '/<properties>/,/<\/properties>/p' "$REPO_ROOT/$bc_mod/pom.xml" 2>/dev/null \
    | grep -o '<architecture.boundedContext>[^<]*</architecture.boundedContext>' \
    | sed 's/<architecture.boundedContext>\(.*\)<\/architecture.boundedContext>/\1/')" || true
  if [ -z "$bc_kind" ]; then
    echo "ERROR: $bc_mod/pom.xml has no architecture.boundedContext property; every module declares its architectural role there" >&2
    exit 1
  fi
  MODULE_ROLE["$bc_mod"]="$bc_kind"
  case "$bc_kind" in
    shared) bc_shared_mod="$bc_mod" ;;
    ui) bc_ui_mod="$bc_mod" ;;
    orchestrator) bc_orch_mod="$bc_mod" ;;
    rest-api) bc_restapi_mod="$bc_mod" ;;
    mcp) bc_mcp_mod="$bc_mod" ;;
    starter)
      bc_word="${bc_mod%-spring-boot-starter}"
      bc_id="" bc_label_words=()
      IFS='-' read -ra bc_parts <<< "$bc_word"
      for bc_part in "${bc_parts[@]}"; do
        bc_id="$bc_id${bc_part^}"
        bc_label_words+=("${bc_part^}")
      done
      BC_DOMAIN_MODULE["$bc_id"]="$bc_mod"
      BC_DOMAIN_LABEL["$bc_id"]="$(IFS=' '; echo "${bc_label_words[*]}") Domain"
      BC_DOMAIN_ORDER+=("$bc_id")
      BC_DOMAIN_ORDER_STARTERS+=("$bc_id")
      ;;
    library|testing) ;;
    *)
      echo "ERROR: $bc_mod/pom.xml has unknown architecture.boundedContext value '$bc_kind'" >&2
      exit 1
      ;;
  esac
done
if [ -n "$bc_shared_mod" ]; then
  BC_DOMAIN_MODULE[Shared]="$bc_shared_mod"; BC_DOMAIN_LABEL[Shared]="Shared Kernel"
  BC_DOMAIN_ORDER=(Shared "${BC_DOMAIN_ORDER[@]}")
fi
if [ -n "$bc_orch_mod" ]; then
  BC_DOMAIN_MODULE[Orchestrator]="$bc_orch_mod"; BC_DOMAIN_LABEL[Orchestrator]="Application/BFF Layer"
  BC_DOMAIN_ORDER+=(Orchestrator)
fi
if [ -n "$bc_restapi_mod" ]; then
  BC_DOMAIN_MODULE[RestApi]="$bc_restapi_mod"; BC_DOMAIN_LABEL[RestApi]="External REST API"
  BC_DOMAIN_ORDER+=(RestApi)
fi
if [ -n "$bc_mcp_mod" ]; then
  BC_DOMAIN_MODULE[Mcp]="$bc_mcp_mod"; BC_DOMAIN_LABEL[Mcp]="MCP Server Adapter"
  BC_DOMAIN_ORDER+=(Mcp)
fi
if [ -n "$bc_ui_mod" ]; then
  BC_DOMAIN_MODULE[UI]="$bc_ui_mod"; BC_DOMAIN_LABEL[UI]="UI/Application Layer"
  BC_DOMAIN_ORDER+=(UI)
fi
# Source roots of every starter, and the spi package directories of the UI and orchestrator modules, found from the roles above.
STARTER_SRC_ROOTS=()
for bc_d in "${BC_DOMAIN_ORDER_STARTERS[@]}"; do
  STARTER_SRC_ROOTS+=("$REPO_ROOT/${BC_DOMAIN_MODULE[$bc_d]}/src/main/java")
done
UI_SPI_DIRS=() ORCH_SPI_DIRS=()
spi_dir_list="$(new_list_file)"
if [ -n "$bc_ui_mod" ]; then
  find "$REPO_ROOT/$bc_ui_mod/src/main/java" -type d -name spi | sort > "$spi_dir_list" || abort_generation "could not list the spi folders of $bc_ui_mod"
  mapfile -t UI_SPI_DIRS < "$spi_dir_list"
fi
if [ -n "$bc_orch_mod" ]; then
  find "$REPO_ROOT/$bc_orch_mod/src/main/java" -type d -name spi | sort > "$spi_dir_list" || abort_generation "could not list the spi folders of $bc_orch_mod"
  mapfile -t ORCH_SPI_DIRS < "$spi_dir_list"
fi
#######################################
# Gives the domain an EntityType value belongs to: the longest starter domain its name starts with.
# Globals: reads BC_DOMAIN_ORDER_STARTERS.
# Arguments: $1 - the enum value, e.g. USER_SETTINGS.
# Outputs: the domain id on stdout.
# Returns: non-zero when no domain matches.
#######################################
bc_domain_of_entity_type() {
  local part name="" d best=""
  local -a parts
  IFS=_ read -ra parts <<< "${1,,}"
  for part in "${parts[@]}"; do name="$name${part^}"; done
  for d in "${BC_DOMAIN_ORDER_STARTERS[@]}"; do
    [[ "$name" == "$d"* ]] && [ "${#d}" -gt "${#best}" ] && best="$d"
  done
  [ -n "$best" ] && echo "$best"
}

# What crosses a relationship with no single signature; the other labels are read from the sources.
declare -A BC_LABEL_PAYLOAD=(
  ["decouples"]="Compile-time dependency only -- no runtime payload"
  ["calls"]="Whatever DTO that domain's own Port methods return -- varies per call, see SPI Map for the real per-method types"
)

# One diagram tab per relationship category; BC_LABEL_CATEGORY maps every drawn relationship label to one of them.
declare -a BC_CATEGORY_ORDER=(orchestration hooks derived)
declare -A BC_CATEGORY_LABEL=(
  [orchestration]="Service Calls (BFF)"
  [hooks]="Hook Callbacks"
  [derived]="Derived Facts"
)
declare -A BC_CATEGORY_DESC=(
  [orchestration]="Forward-direction real Port calls -- Orchestrator composing each domain, UI and the REST API calling Orchestrator. The BFF pattern working as intended."
  [hooks]="Reverse-direction calls -- a starter or Orchestrator calls a *Hook interface it depends on; marketplace-app/marketplace-orchestrator supplies the real implementation. Dependency inversion, not orchestration -- does not violate the BFF principle."
  [derived]="Not code calls at all -- classification/composition facts derived from data (which EntityTypes get audited, which domains can carry attachments)."
)
declare -A BC_LABEL_CATEGORY=(
  ["calls"]="orchestration"
  ["calls back via Hook implementations"]="hooks"
  ["audited via"]="derived"
  ["can have"]="derived"
)

