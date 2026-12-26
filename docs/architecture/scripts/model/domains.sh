# shellcheck shell=bash
# ── Header ──────────────────────────────────────────────────────────────────
# Description: The module list in pom.xml reactor order, the Liquibase changelog files to read, and the domain-to-module mapping with the bounded-context tables derived from each module's own pom.xml.
# Usage: sourced at top level by generate-architecture-model.sh in the order that script names, never run on its own.
# Uses: bash, sed, grep, find.
# Env: None (reads REPO_ROOT and the variables set by the fragments sourced before it).
# Input: Root pom.xml, each module's pom.xml and db/*/changes/ changelogs.
# Outputs: defines MODULES, MODULE_ROLE, STARTER_SRC_ROOTS, UI_SPI_DIRS, ORCH_SPI_DIRS, DB_ERD_CHANGELOG_FILES and the BC_* domain, entity, label, hook and category tables.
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
declare -A BC_DOMAIN_MODULE=() BC_DOMAIN_LABEL=() BC_DOMAIN_KIND=() MODULE_ROLE=()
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
      BC_DOMAIN_KIND["$bc_id"]="starter"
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
  BC_DOMAIN_KIND[Shared]="shared"; BC_DOMAIN_ORDER=(Shared "${BC_DOMAIN_ORDER[@]}")
fi
if [ -n "$bc_orch_mod" ]; then
  BC_DOMAIN_MODULE[Orchestrator]="$bc_orch_mod"; BC_DOMAIN_LABEL[Orchestrator]="Application/BFF Layer"
  BC_DOMAIN_KIND[Orchestrator]="orchestrator"; BC_DOMAIN_ORDER+=(Orchestrator)
fi
if [ -n "$bc_restapi_mod" ]; then
  BC_DOMAIN_MODULE[RestApi]="$bc_restapi_mod"; BC_DOMAIN_LABEL[RestApi]="External REST API"
  BC_DOMAIN_KIND[RestApi]="rest-api"; BC_DOMAIN_ORDER+=(RestApi)
fi
if [ -n "$bc_mcp_mod" ]; then
  BC_DOMAIN_MODULE[Mcp]="$bc_mcp_mod"; BC_DOMAIN_LABEL[Mcp]="MCP Server Adapter"
  BC_DOMAIN_KIND[Mcp]="mcp"; BC_DOMAIN_ORDER+=(Mcp)
fi
if [ -n "$bc_ui_mod" ]; then
  BC_DOMAIN_MODULE[UI]="$bc_ui_mod"; BC_DOMAIN_LABEL[UI]="UI/Application Layer"
  BC_DOMAIN_KIND[UI]="ui"; BC_DOMAIN_ORDER+=(UI)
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
# EntityType enum value -> the bounded-context domain it belongs to (platform-commons/core/model/EntityType.java).
declare -A BC_ENTITY_TYPE_DOMAIN=(
  [ADVERTISEMENT]=Advertisement [USER]=User [USER_SETTINGS]=User [TAXON]=Taxon [PROVIDER_PROFILE]=ProviderProfile
  [FEEDBACK]=Feedback [FEEDBACK_COMMENT]=Feedback
)
# What actually crosses each relationship, keyed by the relationship label -- checked directly
# against the real Port method signatures, not guessed (AuditPort.capture*() all take
# AuditableSnapshot; AttachmentPort.getMediaSummaries() returns AttachmentMediaSummaryDto;
# TaxonPort.replaceAssignments() takes the taxon ids per TaxonType). "calls back via Hook
# implementations" has no single fixed payload -- see BC_HOOK_PAYLOAD below, which is looked up
# per real Hook interface instead; the text here is only the fallback for the rare case a
# hook-callback edge is found with no matching BC_HOOK_PAYLOAD entry (should not happen in
# practice -- every *Hook.java under platform-commons/marketplace-orchestrator's spi/ packages has
# one).
declare -A BC_LABEL_PAYLOAD=(
  ["decouples"]="Compile-time dependency only -- no runtime payload"
  ["audited via"]="AuditableSnapshot (AuditPort.captureCreation/Update/Deletion/Restore)"
  ["can have"]="AttachmentMediaSummaryDto (AttachmentPort.getMediaSummaries)"
  ["calls"]="Whatever DTO that domain's own Port methods return -- varies per call, see SPI Map for the real per-method types"
  ["calls back via Hook implementations"]="Varies by which Hook interface backs this edge -- see BC_HOOK_PAYLOAD"
)

# Real per-method return/parameter types for every *Hook interface that can produce a "calls back
# via Hook implementations" edge -- checked directly against each interface's own method
# signatures (see the interfaces themselves under platform-commons/*/spi and
# marketplace-orchestrator/spi), not a single reused text across all 4 hook-callback edges (that
# was the bug: the old generic BC_LABEL_PAYLOAD entry above cited AuditActivityFieldsHook, an
# interface removed from the codebase entirely, and was wrong for 3 of the 4 real edges since they
# each carry a completely different payload). Keyed by simple interface name so the hook-callback
# loop below can look it up per real `hook_iface` it discovers.
declare -A BC_HOOK_PAYLOAD=(
  [AuditDomainHook]="Map<Long,String> (resolveNames), Set<Long> (findExisting), Optional<AuditSnapshotContentDto<T>> (castIfKnown)"
  [AuditActivityEnrichHook]="List<AuditTimelineItemDto<T>> (merge), List<AuditActivityItemDto<T>> (enrichActivity), String media state (getMediaStateForSnapshot)"
  [CurrentActorHook]="Optional<Long> (getCurrentActorId)"
  [UiLabelHook]="String (translateActorDeletedSuffix)"
  [SessionActorHook]="Optional<Long> (getCurrentActorId)"
  [UserSettingsChangedHook]="UserSettingsDto (onSettingsChanged, after a settings save)"
)

# One diagram tab per relationship category, mirroring SPI_SUBSYSTEM_ORDER's per-subsystem split.
# BC_LABEL_CATEGORY maps every BC_LABEL_PAYLOAD key except "decouples" (never drawn) to one of the 3 categories below.
# Starter-to-starter Port bypasses are rejected at build time by ArchitectureRulesTest, so no category exists for them.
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

