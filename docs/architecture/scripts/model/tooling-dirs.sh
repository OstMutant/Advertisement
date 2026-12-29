# shellcheck shell=bash
# ── Header ──────────────────────────────────────────────────────────────────
# Description: Which non-Maven tooling directories become script-group nodes, which trees are walked for the Tooling & Pipelines screen, and the helpers that read each one's DECISIONS.md, README and root markdown files, plus the local-services table.
# Usage: sourced at top level by generate-architecture-model.sh in the order that script names, never run on its own.
# Uses: bash, find, grep, run_node (host node, or the node container).
# Env: None (reads REPO_ROOT and the variables set by the fragments sourced before it).
# Input: Every module's and tooling directory's DECISIONS.md and README.md, the root markdown files, INFRASTRUCTURE.md.
# Outputs: defines the SCRIPT_GROUP_* / SCRIPT_TREE_* / FULL_DECISIONS_* configuration and script_group_files_list, decisions_json_for, readme_json_for, root_md_json_for, services_json.
# Returns: 0 on source; each function returns the status of its last command.
# ────────────────────────────────────────────────────────────────────────────

# Embeds each hand-authored DECISIONS.md into its module node, parsed by .claude/nav/scripts/md-to-decisions-json.js.
#
# FULL_DECISIONS_MODULES itself is computed dynamically further down (right after
# POINTER_DECISIONS_MODULES, which already detects "has real content" per Maven module) rather
# than hand-typed here, so a new module with a real DECISIONS.md is included automatically. Only
# the non-Maven tooling directories below stay a fixed list -- they aren't in pom.xml's <modules>,
# so there's no dynamic source to derive them from.
FULL_DECISIONS_NON_MODULE_DIRS=(scripts docs/architecture/scripts scripts/ci scripts/sonar playwright)
FULL_DECISIONS_MODULES=()

# Non-Maven tooling directories rendered as SCRIPT_GROUP nodes; "category" is each card's group heading.
# Directories without a DECISIONS.md degrade to a files-only node; scripts, playwright and .claude are
# SCRIPT_TREE_ROOTS below, so they are not listed here.
declare -A SCRIPT_GROUP_CATEGORY=(
  [docs/architecture]="Build architecture page"
  [docs/architecture/scripts]="Build architecture page"
  [docs/architecture/data]="Build architecture page"
)
SCRIPT_GROUP_DIRS=(docs/architecture docs/architecture/scripts docs/architecture/data)

# Top-level roots of the unified, arbitrary-depth drill-down tree (see emit_script_tree_node()
# below) -- each root carries its own display category, so the same recursive mechanism feeds both
# the "Scripts" card (scripts/, playwright/) and the "AI Tooling" card (.claude/) on the Tooling &
# Pipelines screen. playwright/ is a physically separate top-level directory, not nested under
# scripts/, but is treated as one child card of the root "Scripts" card
# (docs/architecture/scripts/DECISIONS.md).
declare -A SCRIPT_TREE_ROOT_CATEGORY=(
  [scripts]="Scripts"
  [playwright]="Scripts"
  [.claude]="AI Tooling"
)
SCRIPT_TREE_ROOTS=(scripts playwright .claude)

# Generated/report output and git worktree checkouts (full copies of the repo tree) never become their own card/tree node.
SCRIPT_TREE_EXCLUDE_DIRS=(reports pw-report report logs node_modules worktrees)

# Directories whose real subdirectories are never recursed into, even though they exist on disk --
# .claude/skills/<name>/ is never a folder-card of its own: each skill's own SKILL.md is already
# that unit's complete, self-contained description (see .claude/skills/infra-readme-standards's
# own ".claude/skills/" section), so drilling into one would show an empty card with no headers and
# no README. The .claude/skills card itself still renders normally (its own top-level README.md).
SCRIPT_TREE_LEAF_DIRS=(.claude/skills)

# Explicit "what matters first" ordering per directory -- entry points and generators before the
# CI gates that verify their output, dev-only tooling last. Falls back to alphabetical (find |
# sort) for any directory not listed here. Applies uniformly to SCRIPT_GROUP_DIRS's flat dirs and
# to every level of the SCRIPT_TREE_ROOTS tree (looked up by the node's own directory path).
declare -A SCRIPT_GROUP_FILE_ORDER=(
  [.claude/nav/scripts]="generate-adr-index.sh check-hardcoded-counts.sh check-flows-completeness.sh check-module-lists.sh check-rule-path-globs.sh md-to-decisions-json.js"
  [docs/architecture]="architecture-doc.sh architecture-doc.bat"
  [docs/architecture/scripts]="generate-architecture-model.sh liquibase-schema-to-json.js check-architecture-model-freshness.sh screenshot-architecture-map.sh Dockerfile"
  [docs/architecture/data]="arch-embed-index.md runtime-notes.md"
  [scripts]="build-and-test.sh deploy-and-run.sh ci.sh run-all-tests.sh playwright.sh sonar.sh reset.sh k8s.sh run-local.bat build-and-test.bat deploy-and-run.bat ci.bat run-all-tests.bat playwright.bat sonar.bat claude.bat clean.bat collect-code.bat"
  [scripts/sonar]="run.sh docker-compose.sonar.yml sonar-project.properties"
  [scripts/build-and-test]="run.sh build.sh build-and-test.properties Dockerfile"
  [scripts/deploy-and-run]="run.sh reset.sh docker-compose.db.yml docker-compose.seaweedfs.yml docker-compose.app.yml"
  [scripts/run-all-tests]="run.sh"
  [scripts/k8s]="run.sh kind-cluster.yaml"
  [scripts/k8s/services]="kustomization.yaml postgres.yaml seaweedfs.yaml seaweedfs-bucket-job.yaml"
  [scripts/k8s/base]="kustomization.yaml app-environment.yaml migration-job.yaml app.yaml ingress.yaml"
  [scripts/k8s/overlays/dev]="kustomization.yaml access.yaml"
  [scripts/ci]="run.sh Dockerfile docker-entrypoint.sh dagu-rest-run-monitor.py"
  [scripts/ci/dagu]="ci.yaml pipeline-metrics.py"
  [playwright/e2e]="_helpers.js 01-marketplace-empty-flow.spec.js 02-marketplace-authentication-flow.spec.js 03-marketplace-promotion-flow.spec.js 04-provider-profile-flow.spec.js 05-marketplace-advertisement-flow.spec.js 06-seed-filter-sort-pagination.spec.js 07-marketplace-delete-flow.spec.js 08-accessibility.spec.js 09-rest-api-swagger.spec.js 10-rest-api-flow.spec.js 11-api-flow-runner.spec.js 12-actuator.spec.js"
  [playwright/e2e/_flows]="auth.flow.js signup.flow.js advertisement.flow.js advertisement-filter.flow.js filter.flow.js category.flow.js city.flow.js attachment.flow.js audit.flow.js timeline.flow.js entity-activity.flow.js delete.flow.js user-management.flow.js settings.flow.js language-switch.flow.js seed.flow.js"
)
#######################################
# Lists the files of one script-group directory: those named in SCRIPT_GROUP_FILE_ORDER first, in that
# order, then every other matching file alphabetically; README.md is left out, other *.md files are
# listed so that a markdown-only directory is not an empty card.
# Globals: reads REPO_ROOT, SCRIPT_GROUP_FILE_ORDER.
# Arguments: $1 - the directory, relative to the repository root.
# Outputs: one file name per line.
# Returns: the status of its last command.
#######################################
script_group_files_list() {
  local d="$1" f ordered="" found
  found="$(find "$REPO_ROOT/$d" -maxdepth 1 \( -name '*.sh' -o -name '*.js' -o -name '*.py' -o -name '*.bat' -o -name '*.yml' -o -name '*.yaml' -o -name '*.properties' -o -name '*.md' -o -name 'Dockerfile' \) -printf '%f\n' 2>/dev/null | grep -v '^README\.md$' | sort)"
  if [ -z "${SCRIPT_GROUP_FILE_ORDER[$d]:-}" ]; then
    printf '%s\n' "$found"
    return 0
  fi
  for f in ${SCRIPT_GROUP_FILE_ORDER[$d]}; do
    [ -f "$REPO_ROOT/$d/$f" ] && ordered="$ordered$f"$'\n'
  done
  printf '%s' "$ordered"
  printf '%s\n' "$found" | grep -vxF -f <(printf '%s' "$ordered") || true
}
#######################################
# Gives a module's DECISIONS.md as JSON, or null without --with-adr-details, without the file or for a
# module not listed in FULL_DECISIONS_MODULES.
# Globals: reads REPO_ROOT, WITH_ADR_DETAILS, FULL_DECISIONS_MODULES.
# Arguments: $1 - the module directory.
# Outputs: the JSON or null on stdout.
# Returns: the status of its last command.
#######################################
decisions_json_for() {
  local module="$1"
  # Off by default (see --with-adr-details above) -- full ADR-body embedding accounts for
  # ~605KB/~72% of a with-flag architecture-model.json, baked in whether or not anyone opens the
  # popup. MODEL.allAdrs (built by all_adrs_json() from .claude/nav/adr-index.md) stays populated
  # either way -- it never carried full body text to begin with. openAdrPopupForAdr() still opens
  # the popup (id/title/status always available from MODEL.allAdrs) when a module's "decisions"
  # field is null, showing a source-file link instead of the full body.
  [ -n "$WITH_ADR_DETAILS" ] || { echo "null"; return; }
  [ -f "$REPO_ROOT/$module/DECISIONS.md" ] || { echo "null"; return; }
  local found=false
  for m in "${FULL_DECISIONS_MODULES[@]}"; do [ "$m" = "$module" ] && found=true; done
  $found || { echo "null"; return; }
  run_node "$REPO_ROOT/.claude/nav/scripts/md-to-decisions-json.js" --stdout "$module"
}

#######################################
# Gives a directory's README.md as a JSON string, or null without the file; read through Node, as
# json_escape strips newlines, and embedded without any option, as a README is small.
# Globals: reads REPO_ROOT.
# Arguments: $1 - the directory, relative to the repository root.
# Outputs: the JSON string or null on stdout.
# Returns: the status of its last command.
#######################################
readme_json_for() {
  local dir="$1"
  [ -f "$REPO_ROOT/$dir/README.md" ] || { echo "null"; return; }
  run_node -e 'let d="";process.stdin.on("data",c=>d+=c);process.stdin.on("end",()=>process.stdout.write(JSON.stringify(d)))' < "$REPO_ROOT/$dir/README.md"
}

#######################################
# Gives a markdown file of the repository root as a JSON string, or null without the file.
# Globals: reads REPO_ROOT.
# Arguments: $1 - the file name.
# Outputs: the JSON string or null on stdout.
# Returns: the status of its last command.
#######################################
root_md_json_for() {
  local file="$1"
  [ -f "$REPO_ROOT/$file" ] || { echo "null"; return; }
  run_node -e 'let d="";process.stdin.on("data",c=>d+=c);process.stdin.on("end",()=>process.stdout.write(JSON.stringify(d)))' < "$REPO_ROOT/$file"
}

#######################################
# Gives the web-page rows (an http:// link in the link cell) of INFRASTRUCTURE.md's "Local Services" table
# as a JSON array, each with the "###" subsection it stands under as its group.
# Globals: reads REPO_ROOT.
# Arguments: none.
# Outputs: the JSON array on stdout; the reason on stderr on failure.
# Returns: non-zero without the file, the section or a web-page row.
#######################################
services_json() {
  [ -f "$REPO_ROOT/INFRASTRUCTURE.md" ] || { echo "services_json: INFRASTRUCTURE.md not found" >&2; return 1; }
  run_node -e '
    const lines = require("fs").readFileSync(process.argv[1], "utf8").split(/\r?\n/);
    const start = lines.findIndex(l => /^##\s+Local Services\s*$/.test(l));
    if (start < 0) { console.error("services_json: Local Services section not found"); process.exit(1); }
    const out = [];
    let group = "";
    for (let i = start + 1; i < lines.length && !/^##\s/.test(lines[i]); i++) {
      const heading = lines[i].match(/^###\s+(.+?)\s*$/);
      if (heading) group = heading[1];
      if (!lines[i].startsWith("|")) continue;
      const c = lines[i].split("|").slice(1, -1).map(s => s.trim());
      if (c.length < 4) continue;
      const m = c[2].match(/\[([^\]]+)\]\((http:\/\/[^)]+)\)/);
      if (!m) continue;
      out.push({ group, name: c[0], container: c[1].replace(/`/g, ""), label: m[1], url: m[2], solves: c[3] });
    }
    if (!out.length) { console.error("services_json: no web-page rows in Local Services"); process.exit(1); }
    process.stdout.write(JSON.stringify(out));
  ' "$REPO_ROOT/INFRASTRUCTURE.md"
}

