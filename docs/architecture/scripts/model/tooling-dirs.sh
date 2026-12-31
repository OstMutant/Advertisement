# shellcheck shell=bash
# ── Header ──────────────────────────────────────────────────────────────────
# Description: Which folder trees are walked for the Tooling & Pipelines screen, and the helpers that read each folder's DECISIONS.md, README and root markdown files.
# Usage: sourced at top level by generate-architecture-model.sh in the order that script names, never run on its own.
# Uses: bash, find, grep, run_node (host node, or the node container).
# Env: None (reads REPO_ROOT and the variables set by the fragments sourced before it).
# Input: Every module's and tooling directory's DECISIONS.md and README.md, the root markdown files, INFRASTRUCTURE.md.
# Outputs: defines the SCRIPT_TREE_* configuration and script_group_files_list, decisions_json_for, readme_json_for, root_md_json_for, services_json.
# Returns: 0 on source; each function returns the status of its last command.
# ────────────────────────────────────────────────────────────────────────────

# Embeds each hand-written DECISIONS.md into its node, parsed by .claude/nav/scripts/md-to-decisions-json.js.

# Folder trees of the Tooling & Pipelines screen: each root carries the category of its pipeline group.
declare -A SCRIPT_TREE_ROOT_CATEGORY=(
  [scripts]="Scripts"
  [playwright]="Scripts"
  [docs/api-collections]="Scripts"
  [.claude]="AI Tooling"
  [docs/architecture]="Build architecture page"
)
SCRIPT_TREE_ROOTS=(scripts playwright docs/api-collections .claude docs/architecture)

# Report output, third-party files and git worktree checkouts never become a tree node.
SCRIPT_TREE_EXCLUDE_DIRS=(reports pw-report report logs node_modules worktrees vendor architecture-map-screenshots)

# Directories whose real subdirectories are never recursed into, even though they exist on disk --
# .claude/skills/<name>/ is never a folder-card of its own: each skill's own SKILL.md is already
# that unit's complete, self-contained description (see .claude/skills/infra-readme-standards's
# own ".claude/skills/" section), so drilling into one would show an empty card with no headers and
# no README. The .claude/skills card itself still renders normally (its own top-level README.md).
SCRIPT_TREE_LEAF_DIRS=(.claude/skills)

#######################################
# Lists the files of one script-group directory: `run.sh` first, then every other matching file by name;
# README.md is left out, other *.md files are listed so that a markdown-only directory is not an empty card.
# Globals: reads REPO_ROOT, GENERATED_MAP.
# Arguments: $1 - the directory, relative to the repository root.
# Outputs: one file name per line.
# Returns: the status of its last command.
#######################################
script_group_files_list() {
  local d="$1" found
  found="$(find "$REPO_ROOT/$d" -maxdepth 1 \( -name '*.sh' -o -name '*.js' -o -name '*.mjs' -o -name '*.css' -o -name '*.html' -o -name '*.py' -o -name '*.bat' -o -name '*.yml' -o -name '*.yaml' -o -name '*.properties' -o -name '*.md' -o -name 'Dockerfile' \) ! -path "$REPO_ROOT/$GENERATED_MAP" -printf '%f\n' 2>/dev/null | grep -v '^README\.md$' | sort)"
  printf '%s\n' "$found" | grep -x 'run\.sh' || true
  printf '%s\n' "$found" | grep -vx 'run\.sh' || true
}
#######################################
# Gives a module's DECISIONS.md as JSON, or null without --with-adr-details, without the file or for a
# generated pointer file.
# Globals: reads REPO_ROOT, WITH_ADR_DETAILS.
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
  ! is_pointer_file "$REPO_ROOT/$module/DECISIONS.md" || { echo "null"; return; }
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

