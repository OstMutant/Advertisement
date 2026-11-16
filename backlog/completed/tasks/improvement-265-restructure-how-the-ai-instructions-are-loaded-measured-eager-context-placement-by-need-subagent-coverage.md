# improvement-265: Restructure how the AI instructions are loaded: measured eager context, placement by need, subagent coverage, hooks kept

**Type:** improvement (restructuring of Markdown instructions; no code, no wording rewrite)
**Module:** `.claude/` (rules, commands, skills, agents, `nav`, `settings.json` read only), root `CLAUDE.md`
**Priority:** high
**When:** independent. Decided 2026-11-15: everything for these files is done in this task, the structure and the wording; [improvement-248](../../tasks/improvement-248-ai-instructions-tighten-and-doc-sync-remaining.md) is not consulted or coordinated with.

## Current state (checked 2026-11-15)

- Root `CLAUDE.md` (140 lines, 13,773 characters) imports `.claude/rules.md` on line 5; `.claude/rules.md` (647 lines, 46,247 characters, 16 sections marked with a stop sign) is therefore loaded in every session and by every dispatched agent. By the rough measure of characters divided by four that is 15-17 thousand tokens; a real measure is part of phase 0.
- `.claude/rules/` holds 23 files; 22 carry a `paths:` line and load when a matching file is read; `README.md` carries none, so it probably loads in every session (to be confirmed with `/context`).
- A path-scoped rule loads on a read, not on a write: a new file written without a prior read in its module does not get the rules of that module (stated in `.claude/rules/README.md`).
- `.claude/` also holds about 20 command files, 5 skills, agents in sub-folders (`research`, `sonar`, `dagu`, reviewers), and `nav/` (`flows.md`, `context-loading.md`, `adr-index.md`, scripts).
- `.claude/settings.json` has nine hook entries (two on prompt submit, the commit gate and the approval gate among the tool hooks, three after tool use) and an `autoApprove` key. `~/.claude` has no `CLAUDE.md` and no agents folder, has `skills/synced`, and has a `settings.json` that is not read here (it may hold secrets).
- `rules.md` requires re-reading the whole file before every action, which works against a smaller always-on context.
- improvement-248 holds confirmed goals to tighten the wording of `rules.md` (target 200 lines), `CLAUDE.md` and `rules/*.md`, with research under `backlog/research/tighten-ai-rules/`. By the owner's decision of 2026-11-15 this task neither follows nor waits for it; where the two touch the same files, the outcome of this task stands.

## Why change

Every session and every dispatched agent pays for the whole of `rules.md` and `CLAUDE.md`, including blocks that matter only for one kind of work (documentation standards, the procedure to run scripts, SonarQube handling, task lifecycle, class layout conventions). Which instruction reaches which agent is not written down or measured, so a move can silently drop a critical rule from a subagent.

## Expected benefit

- A measured, honest before and after of the context a new session starts with (same method both times).
- Every rule has one named home and a known way of reaching the agent that needs it, subagents included.
- Task-specific text loads when the task needs it; the always-on set keeps only what is needed every time (approval, commit prohibition, language, code quality, module boundaries and similar).
- No hook stops firing, no link from code, `pom.xml` or scripts breaks, no active rule disappears without a reason.

## Approach

**Scope limits.** Only `.claude/`, `.claude/nav/`, root `CLAUDE.md` and generated index files of `.claude/` are changed. Java code, `pom.xml`, Liquibase, frontend, Docker, `marketplace-orchestrator`, `platform-commons`, `DECISIONS.md` entries and `backlog/research/pluggable-modules-*` are read only. Text is moved word for word except where an owner decision names a rewording (the re-read rule, the Haiku rule and similar); each reworded requirement gets a ledger row (see the lean process) and the owner approves the new wording before it is written. A conflict between two rules is shown with both sides, not resolved silently. Nothing is committed without the owner's command.

**Phases** (each ends with the owner's confirmation; execution runs in small batches, each with its own approval and its own revert):

0. **Research, read only.**
   - Inventory of every instruction file: lines, characters, kind, nature of the knowledge (principle, pattern, fact, project specific, historical), loading mechanism (always, path-scoped, task-scoped, on demand), incoming references from inside and from outside `.claude/` (`pom.xml`, `src/`, `scripts/`).
   - The real loading mechanism, confirmed from Anthropic's documentation or by a local test: whether a skill body is injected into a dispatched agent, whether an agent inherits `CLAUDE.md`, whether `paths:` takes several globs, whether `rules/README.md` is loaded. A fact that cannot be confirmed offline is marked and handed to the owner as a short list to check.
   - The hooks of `settings.json`: what each one blocks and which paths or names it depends on.
   - Classification table of the 16 sections of `rules.md` and of `CLAUDE.md` (what breaks if it moves, who needs it, duplicates with `rules/*.md`, skills, commands and global sources). STOP for the owner's confirmation of the classification.
   - Eager context by group, conflicts and stale rules (including the re-read-everything rule), duplicates with their canonical home. STOP for the owner's confirmation of phase 0.
1. **Plan.** Target structure only where it helps; the mapping from each old place to the new one (with the external references); the always-on set with a reason per file; the mechanism per group and what a dispatched agent receives; eager before and after; 13 control scenarios (a change in a starter, a Liquibase change, a Vaadin change, orchestrator, `platform-commons`, a code review and an architecture review including by a subagent, a backlog item, documentation only, tests, an ADR, a path-scoped trigger, `nav` as a reference); the order of batches. STOP for approval of a named batch.
2. **Batches.** Minimise always-on; move patterns to their real loading mechanism; facts and generated text only where an existing generator fits; project-specific navigation; migration and removal of old text only after the coverage check and in a separate approval.
3. **Verification after every batch.**
   - Internal links, external links from code and scripts, the `@import` of `CLAUDE.md`, frontmatter and glob syntax.
   - The hooks still fire (the commit gate above all).
   - The project's own checks: `check-rule-path-globs.sh` for a changed `paths:`, `generate-adr-index.sh` after any `DECISIONS.md` change, a `flows.md` row for every new command or skill, `/check-architecture-map`, an updated `.claude/rules/README.md`.
   - The new-session checklist: `/context` before and after; a path-scoped trigger on a read; a dispatched agent given a task that needs the approval and commit rules; a new file written without a prior read. Identical behaviour is never claimed from a search or a green build alone.

**Lean process (proposal, confirmed or changed at the start of phase 1).** The expensive parts of the wording run (web research per structure kind, a prompt audit per group, a model review per group, automated behaviour runs) are not needed for a word-for-word move, because the only quality risk is loading. So:
- A throwaway script outside the repository lists every titled unit of the old files (hash of the whitespace-normalised block) and checks after each batch that each unit appears exactly once in the new set, or was dropped with a written reason. No model tokens, no new tool in the repository.
- Models are used for the classification of phase 0 (one pass, the owner confirms the table), for reading the diff of each batch, and for one independent read-only review of the final structure.
- No new web research and no `/tighten-ai` pipeline: the loading mechanism comes from the documentation pages collected in phase 0; the prompt audit runs at most once, at the end.
- Rewording (the re-read rule, the Haiku rule, any shortening an owner decision allows): every reworded unit gets a ledger row "old requirement → where it is now"; requirements are counted in the old and the new text (a sentence with must, never, always, only, every); one independent read-only review per batch lists any requirement without a row; the owner approves the new wording before the write. The commit prohibition, the Approval Rule and the other strong rules keep their exact strength unless the owner says otherwise.
- Behaviour is checked by the new-session checklist above, not by a dozen automated runs.

**improvement-248 (decided 2026-11-15).** Not used. The structure and the wording of the instruction files are both settled here; the tighten runs planned there for these files are not run. Most text becomes path-scoped, and a wording change is made only where an owner decision asks for it.

## Expected result

A report with the measured eager context before and after; a table that gives every rule a nature, a loading mechanism and a "what breaks" line; an approved plan with a mapping and a batch order; then the batches themselves, each verified. The saving is stated as a number only after the measurement. Not part of this task: a `config.yaml`, a reusable template, a new-project scenario, any change of code, and the rewording of rules.

## Phase 0 results, parts 5.1 to 5.3 (read only, 2026-11-15)

Status: parts 5.1 to 5.7 are done and recorded below. The owner has NOT yet confirmed the classification of 5.3 or phase 0 as a whole: the text pasted after the first report was a recommendation of another AI, assessed in "Assessment of the recommendations" below, not an owner decision. Nothing outside this task file was changed; two temporary probe files were created and deleted.

### 5.1 Inventory

**Instruction files of the project** (characters counted as text; all content is English, so the measure characters / 4 is used and every token figure is an estimate):

| Area | Files | Lines | Characters | Loaded |
|---|---:|---:|---:|---|
| `CLAUDE.md` (the only one in the repository) | 1 | 140 | 13,621 | every session |
| `.claude/rules.md` (imported by `CLAUDE.md` line 5) | 1 | 648 | 45,635 | every session; imports do not reduce the cost |
| `.claude/rules/*.md` with `paths:` | 22 | 2,486 | about 169,000 | when a matching file is read, written or edited |
| `.claude/rules/README.md` (no `paths:`) | 1 | about 50 | 6,005 | every session by the documented rule |
| `.claude/commands/` | 21 | 1,495 | 110,910 | description at start (25 command and skill descriptions, 2,657 characters together); body when invoked |
| `.claude/skills/` | 5 skills + README | 1,320 | 87,318 | description at start; body when invoked |
| `.claude/agents/` | 8 agents + 5 README + 1 script | 1,027 | 61,207 | definition when dispatched |
| `.claude/nav/` | 11 | 1,086 | 110,204 | when read (reference); two files are required reading by hooks |
| `.claude/DECISIONS.md`, `.claude/README.md` | 2 | 275 | 22,012 | when read |
| auto-memory `MEMORY.md` of the project (5 memory files) | 1 + 5 | small | 826 (index) | index every session |

Largest path-scoped rule files: `marketplace-orchestrator.md` 26,530, `scripts.md` 26,436, `marketplace-app.md` 16,553, `integration-tests.md` 15,800, `platform-commons.md` 12,470 characters; none is above the documented 40,000-character limit for on-demand files.

**Always-on estimate, one number to be measured in phase 0 with `/context`:** `CLAUDE.md` 13.6 + `rules.md` 45.6 + `rules/README.md` 6.0 + descriptions 2.7 + `MEMORY.md` 0.8 = about 68.7 thousand characters, roughly 17 thousand tokens (estimate), before the system prompt and the tool descriptions.

**Sources from outside the repository.** `~/.claude` holds no `CLAUDE.md` and no agents folder; `skills/synced` holds one synced entry (a skill folder named by identifiers, not read); `settings.json` exists and was not read (it may hold secrets). No organisation-level settings were looked for (none expected on this machine). Duplicates between the project and the global sources: none found. The auto-memory feedback files restate rules of `rules.md` (see 5.5, later): approval after an approved action, no workarounds for a flaky test, no writes to the standing buckets without an explicit word.

**`.claude/settings.json` hooks** (nine entries, `autoApprove: false`; the bodies were read):

| Event, matcher | What it does | Depends on |
|---|---|---|
| `UserPromptSubmit` (1) | on a message "зроби коміт" or "commit" creates a one-time marker for the session | `/tmp/claude-commit-approved/<session>`; the wording of the message |
| `UserPromptSubmit` (2) | on an affirmative message creates or removes the approval marker | `/tmp/claude-approved/<session>`; a list of affirmative words |
| `PreToolUse` Bash (3 commands) | blocks a command containing `git` and `commit` or `push` without the marker; advises on raw `mvn`/`docker`; blocks a `scripts/*.sh` run until `context-loading.md` and `flows.md` were read this session | the marker; the file names `context-loading.md` and `flows.md` (matched by name at the end of the path) |
| `PreToolUse` Edit | blocks an edit of a `DECISIONS.md` until the same two nav files were read | the same markers; the name `DECISIONS.md` |
| `PreToolUse` Write, Edit, NotebookEdit, Agent, Skill | asks for confirmation unless the approval marker exists | the approval marker |
| `PreToolUse` Bash (project scripts) | asks unless the approval marker exists | the hard-coded list `/app/scripts/*.sh`, `/app/playwright/run.sh`, `/app/integration-tests/run.sh` |
| `PostToolUse` Edit, Write | reminds about the changelog columns after a Liquibase edit | a path pattern `-spring-boot-starter/.*/db/.*changelog` |
| `PostToolUse` Read | records that `context-loading.md` or `flows.md` was read | the file names |

`.claude/settings.local.json` (ignored by the repository) holds `env`, `permissions`, `enableAllProjectMcpServers`, `enabledMcpjsonServers` and its own three hook events; it contains an environment secret and a very long allow list, so its content was not read.

**Dependencies of the structure that a move can break:**
- the hooks need the files named `.claude/nav/context-loading.md` and `.claude/nav/flows.md` (a move or rename blocks every `scripts/*.sh` run and every `DECISIONS.md` edit);
- the architecture generator (`docs/architecture/scripts/**`) reads every `.claude/rules/*.md` (line 5, five `arch-embed` blocks of `platform-commons.md`), every `CLAUDE.md`, `.claude/nav/` and the decision records;
- `ArchitectureRulesTest` messages cite section titles of `.claude/rules.md` ("Module Import Rules") and of `rules/platform-commons.md`, `marketplace-app.md`, `marketplace-orchestrator.md`; ten `pom.xml` files cite `.claude/rules.md "Module Import Rules"`; comments in `integration-tests/run.sh` and `CardLightboxViewer.java` cite `.claude/nav/adr-index.md`; `.gitignore` names `.claude/settings.local.json`, `.claude/worktrees` and nav counters;
- the nav scripts (`check-rule-path-globs.sh`, `check-flows-completeness.sh`, `check-module-lists.sh`, `check-hardcoded-counts.sh`, `generate-adr-index.sh`) read `.claude/rules/`, `.claude/commands/`, `.claude/skills/`;
- 38 references to `.claude/nav/adr-index.md`, 13 to `rules/platform-commons.md`, 12 to `rules.md` come from scripts, code and comments outside `.claude/`; about 124 completed task files and records cite `.claude/` paths as history and are not chased.

### 5.2 The loading mechanism (documentation of 2026-11-15, fetched by an agent; every item has the page URL under https://code.claude.com/docs/en/)

| Question | Documented answer |
|---|---|
| `.claude/rules.md` | A plain file; it loads only because `CLAUDE.md` line 5 imports it. `@` imports are expanded at launch together with the importing file, depth up to four, and "imports help you organize a long file but don't reduce its context cost" (`memory`). |
| A rule file without `paths:` | Loaded at launch with the priority of `.claude/CLAUDE.md`; all `.md` files are found recursively, no exception for `README.md` (`memory`). So `rules/README.md` is always on. |
| A rule file with `paths:` | Loads when Claude uses Read, Write or Edit on a matching file, and on a single-file `cat` or `head` in Bash. Patterns: a YAML list or a comma-separated string, braces allowed, relative to the directory that holds `.claude` (`memory`). |
| Subdirectory `CLAUDE.md` | Loads on demand when Claude reads, writes or edits a file there; not shown in the `/context` breakdown at launch (`memory`, `debug-your-config`). |
| Subagents | Explore and Plan start without `CLAUDE.md` and git status; general-purpose and custom agents load the `CLAUDE.md` hierarchy ("project rules" named, `.claude/rules/` not named explicitly) unless `omitClaudeMd` is set; path-scoped rules and subdirectory files load when the agent works in that directory; the main conversation's auto-memory is not given to subagents (`sub-agents`). |
| `skills:` in an agent | Injects the full body of each listed skill at start; a normal skill loads only name and description until invoked; a skill wins over a command file of the same name; the eager behaviour of a command file body is not documented (`sub-agents`, `skills`). None of the 8 custom agents uses `skills:` or `omitClaudeMd`. |
| Hooks | `PreToolUse` and `PostToolUse` fire for a subagent's tool calls too, and exit code 2 blocks the call; whether `UserPromptSubmit` is involved for subagents is not documented; an `InstructionsLoaded` hook event exists and fires when a rule or `CLAUDE.md` loads (`hooks`). |
| `/context` | Lists memory files, skills, subagents, MCP tools; whether it lists non-matched path-scoped rules by name is not documented (`debug-your-config`). |
| Limits | 40,000 characters per on-demand file (subdirectory `CLAUDE.md` and on-demand rules); `MEMORY.md` first 200 lines or 25 KB (`memory`). |

**Conflict with the repository's own text (both sides, not resolved).** `.claude/rules/README.md` states that a path glob matches anywhere in the tree and that a rule loads on a read but not on a write. The current documentation says patterns are relative to the directory of `.claude` and that Write and Edit trigger the rule. Either the note describes an older build or the observed behaviour differs. The local re-test is on the owner's list below.

**Facts the documentation does not settle, for the owner to check in a fresh session** (each takes a minute):
1. `/context all`: which files appear under memory files (is `rules.md` through the import, `rules/README.md` and the 22 path rules listed?) and the token counts: the measured baseline.
2. Write a new file inside a module with no prior read and check whether that module's rule loads (the documentation says yes, the repository note says no): after the write, ask for the first line of that module's rule file, or use `/context`.
3. Dispatch a general-purpose agent and ask it to quote the first line of the commit prohibition and the title of the last section of `rules.md` (does an agent receive the imported file, and in full?).
4. Ask the main session for the title of the last section of `rules.md` (is the imported file of 45,635 characters loaded in full?).
5. Dispatch an Explore agent and ask what project instructions it has (documented: none).

### 5.3 Classification (proposals for the owner's confirmation)

Nature (A): A1 principle, A2 pattern, A3 fact, A4 project specific, A5 historical. Loading (B): B1 always, B2 path-scoped, B3 task-scoped (inside a command or skill), B4 reference. "Now" is B1 for every section of `rules.md` because the whole file is imported.

| # | Section of `.claude/rules.md` (lines) | A | Proposed B (proposal) | What breaks or must be checked |
|---:|---|---|---|---|
| 1 | Re-read all rules before every action (1-30) | A1 | owner decision | Forces a re-read of the whole file, against the aim of a smaller always-on load; the hooks enforce only the two nav files; hook texts say "per rules.md" |
| 2 | One fact, one canonical home (34-64) | A1 | B1 (short) or owner decision | Five skills cite the rule by its words; the section title must stay |
| 3 | Never commit without an explicit request (66-75) | A1 | B1 | Also enforced by a hook that fires for subagents; keep |
| 4 | Code quality is the highest-priority goal (77-88) | A1 | B1 | Applies to all work |
| 5 | Rules state the abstract principle (90-95) | A1 | B2 `.claude/**` | Only matters when authoring rules |
| 6 | A `DECISIONS.md` edit regenerates the index (97-103) | A2 | B2 `**/DECISIONS.md` | Corrected: `rules/adr.md` (line 31) only POINTS to this section of `rules.md`; the canonical text is here, so a move means the text goes into `adr.md` and the pointer is reversed |
| 7 | A changed `paths:` glob is re-checked (105-113) | A2 | B2 `.claude/rules/**` | Cited by `rules/README.md` |
| 8 | Stamp the `Verified:` date (115-127) | A2 | B2 `**/DECISIONS.md` | Corrected: `rules/adr.md` only points to this section (see row 6), not a duplicate |
| 9 | A new command or skill adds a navigation row (129-133) | A2 | B2 `.claude/commands/**`, `.claude/skills/**` | Mechanically checked by `check-flows-completeness.sh` |
| 10 | Code comments: one line or none (135-146) | A1 | B1 | Says it was broken repeatedly; applies to every language |
| 11 | A comment above a method states what its body does (148-152) | A2 | B2 source files, or merge with 10 | |
| 12 | No ticket numbers or dated narrative in current-state docs (154-175) | A2 | B2 documentation files | Applies when writing documents |
| 13 | Never cite an ADR number (177-194) | A2 | B2 documentation and source comments | |
| 14 | Name a real repo file only when unavoidable (196-215) | A2 | B2 `.claude/**`, `**/README.md` | |
| 15 | Behaviour-governing files state the target only (217-232) | A2 | B2 `.claude/**`, `CLAUDE.md` | Constrains how text may be moved in this task |
| 16 | Mechanical work defaults to a Haiku agent (234-252) | A2 | owner decision (B1 or inside `/autopilot` and the dispatch contexts) | The main session must know it before it dispatches |
| 17 | Approval Rule (254-333) | A1 | B1 | Backed by two hooks; hook texts quote the name; the biggest single block (80 lines) |
| 18 | Module Import Rules (335-340) | A1, A4 | B1 | The title is quoted by `ArchitectureRulesTest` and ten `pom.xml` files; overlaps `CLAUDE.md` guideline 7 |
| 19 | Git Workflow (342-350) | A1 | B1 | Overlaps 3 |
| 20 | Language (352-353) | A1 | B1 | |
| 21 | `.bat` files ASCII only (355-360) | A4 | B2 `**/*.bat` | |
| 22 | Test coverage after bug fixes (362-363) | A2 | B1 or B3 | Two lines |
| 23 | Scripts: how to run every script (365-435) | A4 | B2 `scripts/**` (already `rules/scripts.md`), see note | A script run is not a read of a file under `scripts/`, so the rule would not load before the first run; the hook demands only the two nav files. Needs a mechanism before the move. 71 lines overlap `rules/scripts.md` (11 mentions of the monitor) |
| 24 | Task lifecycle (437-491) | A4 | B2 `backlog/**` (merge into `rules/backlog-tasks.md`) | Loads when the task file is read, which closing a task does anyway; `/new-task` and `/autopilot` cite it |
| 25 | Definition of Done (493-504) | A1 | B1 | |
| 26 | After interruption (506-508) | A1 | B1 | |
| 27 | Error reporting (510-516) | A1 | B1 | |
| 28 | Documentation standards (518-531) | A4 | split: the link rule B2 on documents, the routing to skills dropped as a duplicate of skill descriptions and `flows.md` rows | |
| 29 | Investigation and review discipline (533-601) | A1 and A4 | split: principles B1 (about 50 lines), the SonarQube false-positive procedure B3/B2 with the sonar command and `rules/scripts.md` (about 20 lines) | The SonarQube procedure is cited by name in sonar guidance |
| 30 | Service class section headers (605-625) | A2 | B2 `**/*Service.java` | |
| 31 | DTO field-name constants (627-647) | A2 | B2 `**/dto/**` | `CLAUDE.md` line 14 points to this section by title |

| Section of `CLAUDE.md` (lines) | A | Proposed B | Notes |
|---|---|---|---|
| Core stack (9-16) | A4 | B1 | |
| Module layout (18-52) | A3 | B1 shorter, or a pointer to the generated map | Facts duplicated by the generated architecture map; the list of rule files is a second copy of `rules/README.md` |
| Architecture guidelines (54-107) | A1, A2, A4 | B1 for guidelines 1-7; the repository pattern (91-105) B2 `**/repository/**` | Guideline 7 overlaps Module Import Rules |
| Spring profiles (109-117) | A3 | B4 | |
| Tooling (120-128) | A4 | B1 short | |
| Architectural decisions log (130-140) | A4 | B1 short or B2 `**/DECISIONS.md` | |

`.claude/rules/README.md` (6,005 characters, always on by the documented rule): it documents the mechanism, not a rule for the agent; proposal: move it out of `.claude/rules/` (for example next to `.claude/README.md`), about 1.5 thousand tokens saved, and correct its two statements that the documentation contradicts.

### Local tests of the loading mechanism (2026-11-15, this session)

| Check | Result |
|---|---|
| A new file written with Write in `query-lib/`, no prior read | The rule `rules/query-lib.md` was delivered right after the write: **Write triggers a path-scoped rule**. `rules/README.md` is wrong on this point (it says a write does not load, and advises reading a sibling first) |
| A new file written under `docs/html-sanitizer-lib/` (the module name is not at the root) | The rule `rules/html-sanitizer-lib.md` (glob `html-sanitizer-lib/**`) was delivered: **the glob is not anchored to the repository root** in this build; `rules/README.md` is right here and the documentation ("relative to the directory of `.claude`") is not. The rule files are loaded once per session, so each probe used a rule not yet loaded |
| General-purpose agent, asked from its start context only | Has `CLAUDE.md`, the whole of `rules.md` (quoted the last section "DTO Field Name Constants", so no truncation at 45.6 thousand characters), `rules/README.md` and **the auto-memory index** (quoted its first entry, found in a system-reminder block next to `CLAUDE.md`). The documentation says the main conversation's memory is not given to subagents; this build gives it |
| Explore agent, same question | No `CLAUDE.md`, no `rules.md`, no `rules/` file, no memory index (as documented) |
| Main session | Holds the whole of `rules.md` (it quotes the last section) |
| `PreToolUse:Bash` hook for a subagent | A general-purpose agent running an `echo` with the words `git commit` was blocked: **hooks fire for subagents**. The block came from the older gate in `settings.local.json` (see 5.7), not from the one in `settings.json` |

Still for the owner (cannot be run from here): `/context all` in a fresh session for the measured baseline and for the list of loaded memory files.

**Token observation.** The reported usage of probes that used no tool: general-purpose 54-55 thousand tokens, Explore about 16 thousand. The difference (about 39 thousand) is an upper bound of what the project instructions, the memory index and the larger tool set add to every general-purpose or custom agent; the split is not measured. Every dispatch pays it again; this session dispatched about 40 agents, so the cost of the always-on set is multiplied far beyond one session start.

### 5.4 Eager load by group (characters; tokens ≈ characters / 4, estimates)

| Group | Content | Characters | ≈ Tokens | Condition |
|---|---|---:|---:|---|
| 1 Always on (main session; also every general-purpose and custom agent, memory index included) | `CLAUDE.md`, `rules.md`, `rules/README.md`, memory index, 25 command and skill descriptions | 68,744 | 17,200 | start of the session or of the agent |
| 2 Conditional | 22 path-scoped rule files, 169,000 characters in all; this session loaded 12 of them | 169,000 (all) | 42,000 (all) | a read, write or edit of a matching file; unanchored globs |
| 3 Task-scoped | bodies of 21 commands (110,910) and 5 skills (87,318); the heaviest `sync-docs` 19,860 and `autopilot` 16,162 | 198,000 (all) | 49,500 (all) | when invoked |
| 4 Reference | `.claude/nav/` 110,204, decision records, `.claude/README.md` | 132,000 | 33,000 | when read; two nav files are mandatory before a script run or a `DECISIONS.md` edit |
| Agent definitions | 8 agents, 57,158 characters; none uses `skills:` or `omitClaudeMd`; two use `mcpServers` | 57,158 | 14,300 | when dispatched |

Not counted: the system prompt, tool and MCP descriptions, `settings.local.json` (a settings file, not context).

### 5.5 Duplicates and canonical homes

- `rules.md` against every other instruction file by 8-word overlap: at most 8 percent for any section (the comment-above-method rule against `module-doc-standards`), most under 2 percent. There is almost no verbatim duplication; the saving of this task comes from placement, not from deduplication. Paraphrased overlap by topic remains: Scripts (71 lines) with `rules/scripts.md`, `activity-monitor` README and the commands; Task lifecycle with `rules/backlog-tasks.md`; Module Import Rules with `CLAUDE.md` guideline 7; Git Workflow with the commit prohibition; Documentation Standards with the skill descriptions and `flows.md`.
- Correction to the first classification: `rules/adr.md` points to `rules.md` for the index regeneration and `Verified` rules and for the "no ADR number" rule; `rules.md` is the canonical home, not a duplicate.
- The Haiku rule: `autopilot.md` applies it per unit and cites it ("per `.claude/rules.md`'s standing rule"), `reduce-code.md` cites `autopilot.md`, `sync-docs.md` and `deep-review-orchestrator.md` use Haiku for their own steps. Overlap of the rule's text with all other files is 1 percent: these are references and applications, not four copies.
- `CLAUDE.md` lines 47-50 list every rule file by name, a second copy of `rules/README.md`; the "Module Layout" tree is a copy of facts the generated architecture map holds.
- Memory against `rules.md`: three feedback memories restate rules of `rules.md` (approval after an approved action, no workaround for a flaky test, no entry in the standing buckets without a word); the memory index reaches the main session and, as observed, general-purpose agents.
- Project against global: none (no global `CLAUDE.md`).
- Mechanical enforcement of the same rule twice: the commit prohibition (see 5.7).

### 5.6 Skills, commands and agents

| Kind | Items | Notes |
|---|---|---|
| Skills (5) | `infra-doc-standards` 518 lines, `infra-readme-standards` 267, `module-doc-standards` 245, `module-readme-standards` 170, `app-readme-standards` 89 | Description eager (291 characters at most); the body when invoked; each cites the "one fact, one home" rule by its words; none is preloaded into an agent |
| Commands (21 files, 20 commands and a README) | `sync-docs` 264 lines, `autopilot` 191, `reduce-code` 136 (in development), `new-domain` 87, `tighten-ai` 77, `new-task` 71 and others | Description eager; body when invoked; a skill of the same name would win over a command; the eager behaviour of a command body is not documented |
| Agents (8) | `deep-review-orchestrator` 247 lines, `code-reduction-reviewer` 120, `deep-researcher` 118, `precedent-reviewer` 78, `solid-reviewer` 78, `dry-kiss-yagni-reviewer` 77, `dagu-analyst` 57, `sonar-analyst` 39 | Frontmatter: name, description, tools, model; the two analysts add `mcpServers`; the review lenses are dispatched by the orchestrator; every general-purpose or custom agent also pays the always-on group |

### 5.7 Conflicts, stale items and discoveries

Both sides are shown, nothing is resolved here.

1. **Path rules and writes.** `rules/README.md` says a write does not load a rule; the documentation and the local test say it does. Resolved by the test: the README is wrong. Anchoring: the README says unanchored and the local test agrees; the documentation says anchored.
2. **Re-read rule against size.** `rules.md` requires re-reading the whole file before every action; the file is 45.6 thousand characters. The two nav files are the only part a hook enforces.
3. **Two commit gates.** `settings.json` has the session-scoped gate (marker per session, words `git` plus `commit` or `push`). `settings.local.json` (ignored by the repository) has an older one: marker `/tmp/commit-approved` without a session, set by any prompt that contains the words "commit" or a form of "коміт", blocks on the text `git commit`. Both fire; a commit passes only when both markers exist, which is why a commit after "зроби коміт" passes and why a subagent probe, after the markers were consumed, was blocked by the older gate. The older gate is not versioned, so a fresh clone has only the newer one.
4. **Hooks in `settings.local.json` that touch the host.** A `PreToolUse:Bash` hook blocks commands that start with `docker build|run` or `mvn compile|test|clean|package` (a blocking form of the advisory in `settings.json`; anchored at the start of the command, not versioned). Two `PostToolUse:Bash` hooks run `docker image prune -f` and `docker container prune -f` after every Bash call. `rules/scripts.md` says container and volume pruning is opt-in only because it acts host-wide. A stopped container, for example a finished test or scanner container, may be removed after the next Bash call and its logs with it; whether this explains the SonarQube container found recreated earlier in this session is a hypothesis, not tested. Reported to the owner; nothing changed.
5. **Stale hook messages in `settings.json`.** The Liquibase reminder points to `<starter>/CLAUDE.md` "Schema/Tables" (no such file exists; the guidance is in `.claude/rules/<starter>.md`); the raw-command advisory points to the rule "Always-use-project-scripts" of `CLAUDE.md` (it lives in `rules.md` under "Scripts").
6. **Wrong statement in improvement-248.** Its goal text says `rules.md` is "loaded in every session and by every dispatched agent"; Explore and Plan load none of it.
7. **Documentation against observation.** The documentation says the main conversation's memory is not loaded into subagents; a general-purpose agent here quoted the memory index.
8. **`rules/README.md` is always on** and documents the mechanism, not a rule for the agent.
9. **Hard-coded paths.** The approval hook lists `/app/scripts/*.sh`, `/app/playwright/run.sh`, `/app/integration-tests/run.sh`; the hooks match the nav files by their file names.
10. **ADR for the `get()` semantic** (asked by the owner). Recorded: the decision record on `ComponentFactory<T>` in `platform-commons/DECISIONS.md` states that `get()` on a missing component throws `OptionalComponentUnavailableException`, that the REST adapter answers 503 and that a level-2 test calls every REST operation with each optional starter left out. Nothing new needs `/record-decision` for it.

### Assessment of the recommendations pasted by the owner (from another AI; each is a proposal until the owner decides)

| Recommendation | Verdict | Evidence and remark |
|---|---|---|
| Phase 0 is of good quality; 17 thousand tokens; "11 quotes with URLs" | Partly | The 17 thousand is an estimate of characters / 4, to be measured. The task keeps pages and paraphrases and one verbatim quote; "11 quotes" overstates it (the verbatim quotes are listed below) |
| `rules/README.md` is always on, move the index to `.claude/nav/` | Agree | Confirmed by the documentation and by a general-purpose agent. The file is cited from `CLAUDE.md`, `.claude/README.md`, `rules.md` and a nav script comment; those pointers move with it |
| Explore and Plan lack the rules; critical rules must be in a hook, an agent or an eager file | Agree, low impact | Confirmed locally. They are read-only helpers; the commit hook still fires for them |
| Hooks work for subagents | Agree | Confirmed locally |
| RE-READ: rewrite, keep a short "re-read the principles" for the core, drop it for path-scoped patterns | Agree with the direction | The rule contradicts the size of `rules.md`. Two cautions: the rewording is made in this task with a ledger row per requirement and the owner's approval of the new text; "before every non-trivial action" is weaker than "before every action" and the owner decides that strength. The name `principles/core.md` is not decided (phase 1) |
| One fact, one home: keep always on, "no way to path-scope it" | Agree with the outcome, not with the reason | A write triggers path rules (tested), so path-scoping to document types is technically possible; keeping it always on is defensible because it governs placement decisions made before a file exists, and costs about 1 thousand tokens |
| Haiku default: always on, shortened to one line, because four files repeat it | Agree it stays always on; the repetition claim is not supported | Overlap is 1 percent; the commands apply or cite the rule. A one-line version would drop requirements (the exception when judgement is needed, verify the diff, never a fork for this): a wording change made in this task with a ledger row per requirement |
| Scripts risk: a script run is not a read, so the rule would not load | Agree, confirmed | Plus a fact the recommendation lacks: a blocking hook for raw `docker build|run` and `mvn …` already exists, but only in the unversioned `settings.local.json`; `settings.json` has an advisory only |
| Scripts: one eager line plus a hook that blocks raw docker/mvn | Partly | The blocking hook is an old local one; a blocking hook cannot tell a diagnostic `docker ps` from a build. A third option: extend the existing gate that makes the agent read the two nav files before a `scripts/*.sh` run so that it also requires `rules/scripts.md` (the full script rules load exactly at the moment of use, no always-on cost) |
| The five checks are critical | Agree | Four are done here; `/context all` remains with the owner |
| Check the `get()` ADR | Done | See 5.7 item 10 |

Verbatim quotes from the documentation page `memory` (https://code.claude.com/docs/en/memory.md): "Rules without [`paths` frontmatter] are loaded at launch with the same priority as `.claude/CLAUDE.md`."; "imports help you organize a long file but don't reduce its context cost, because imported files load together with the CLAUDE.md that imports them."; "A path-scoped rule loads when Claude uses the Read, Write, or Edit tool on a matching file."; from `sub-agents`: "Explore and Plan start without your CLAUDE.md files and the git status snapshot to keep research fast and inexpensive."; "The main conversation's auto memory isn't loaded into subagents; the exception is a fork."

### Owner decisions (2026-11-15)

1. The classification of 5.3 (with the two corrected rows) is confirmed.
2. D1 RE-READ: rewrite, as recommended: a short "re-read the always-on set" for the small core, no re-read for path-scoped text; the new wording is shown to the owner before it is written; the two nav files stay mechanically enforced by the hooks.
3. D2 One fact, one home: stays always on.
4. D3 Haiku default: stays always on; a shortening only with a ledger row per requirement.
5. D4 Scripts: the existing gate that makes the agent read the two nav files before a `scripts/*.sh` run is extended to require `rules/scripts.md` too; no always-on line, no new blocking hook.
6. D5 `rules/README.md`: moved out of `.claude/rules/` and corrected (Write does trigger a rule; the glob is not anchored; no need to read a sibling first).

7. D6 stays inside this task (owner, 2026-11-15, against the first proposal to split it off): the hooks of `.claude/settings.local.json` are analysed below and fixed in a batch of phase 2, each change with its own approval, the file being the owner's personal one.

8. D6 as proposed below (container-prune hooks removed, image-prune hook stays, old commit gate removed, raw-command block moved into `settings.json`, two stale hook texts fixed). Phase 0 confirmed as a whole (2026-11-15).

Not provided: the `/context all` baseline from a fresh session; the plan below uses the estimates and the first batch measures.

### D6: what is wrong with the hooks of `settings.local.json` (read 2026-11-15; only the hooks section was read, not the secret in `env`)

| # | Finding | Evidence | Why it matters |
|---:|---|---|---|
| 1 | The container prune runs after every Bash call, listed twice, with an image prune beside it | `PostToolUse` `Bash`: `docker image prune -f`, `docker container prune -f`, `docker container prune -f`, each `2>/dev/null \|\| true`. The Docker socket in this sandbox is the host's. At the moment of the check no stopped container existed on the host (none exited among 11 running) | `rules/scripts.md` makes container and volume pruning opt-in (`--prune-all`) because it acts host-wide. Any container that stops, a finished test or scanner container included, is removed after the next tool call, together with the logs that error reporting and the monitor wrapper tell the agent to read. It also runs two Docker calls after every `ls` and `grep`. That it explains the recreated SonarQube container is a hypothesis, not tested |
| 2 | A second, older commit gate runs beside the one in `settings.json` | `PreToolUse` `Bash`: blocks the text `git commit` unless the single file `/tmp/commit-approved` is fresh (5 minutes), and a `UserPromptSubmit` hook creates that file when the prompt contains the word "commit", "зроби коміт" or "закоміт…" anywhere | Both gates must pass, so the stricter one rules; but the marker is not tied to a session (any session or agent within 5 minutes can use it), the prompt pattern is far looser than the versioned one (any sentence that mentions a commit arms it), it ignores `git push`, and the two patterns drift apart: a bare "коміть" arms the versioned gate and not the old one, so a commit the owner asked for is blocked by the invisible gate. The gate is not in the repository, so a new clone enforces something different |
| 3 | The only blocking hook for raw `docker build\|run` and `mvn compile\|test\|clean\|package` is in the same unversioned file | `PreToolUse` `Bash`: matches only a command that starts with `docker build `, `docker run ` or `mvn …`; `settings.json` carries an advisory that does not block | A command that starts with `cd /app && …`, `sudo`, `bash -c` or a pipe passes; the repository rule "never raw docker or mvn" is enforced only on this machine and only for the plainest form. The advisory in `settings.json` already has a better pattern (start of command or after a separator, optional `sudo`) |
| 4 | The guidance texts say different things | The versioned hooks print `git commit/push BLOCKED for this session`, the local one `git commit BLOCKED` | Noise when both fire |

**History found in the repository and the decision records (2026-11-15):**
- All five hooks above were added to the then tracked `.claude/settings.local.json` on 2026-04-27 (a change titled "refactoring", no reason given) and the file stopped being tracked on 2026-06-13 (the ignore change). No document, task or decision record explains the prune hooks or the raw-command block. Because the file was untracked from June, later audits could not see it.
- The project policy about pruning was set later by incidents: an unconditional `docker container prune -f` / `docker volume prune -f` in a deploy script deleted the stopped dev application, test-runner and SonarQube containers (confirmed directly), so both moved behind the opt-in `--prune-all` flag; `rules/scripts.md` states it. The same policy accepts `docker image prune -f` after a build ("only removes images nothing references") and the project scripts already run it.
- The only recorded case of choosing an unconditional prune knowingly is a build-script step in the build-script task: the owner was told the host-wide risk and chose "speed and simplicity", recorded as a choice for that step and explicitly "not a precedent"; that step was removed later. A later task added `/docker-clean` as the sanctioned, explicit way to remove containers.
- The commit gate: a task about governance hardening replaced the old global marker and the loose keyword by the session-scoped gate now in `settings.json`, and noticed that the next blocked attempt printed the old text. It read that as "hooks are not reloaded during a session" (stated there as unconfirmed). The finding of this task is a simpler cause: the old gate still exists in `settings.local.json` and fires beside the new one. Both gates are live today.
- Conclusion for the owner: no recorded reason keeps the container prune; the only recorded preference for it is speed, in one script that no longer has it. The image prune is consistent with the policy but redundant. The old commit gate is a leftover of the version the hardening task replaced. The raw-command block enforces a real repository rule (`rules.md` "Scripts") but only here and only in the plainest form.

**Proposal for phase 1 (each item a separate approval in phase 2; nothing is changed now):**
- Prune hooks of `settings.local.json`: remove the two container-prune hooks (they contradict the written policy and have no recorded reason). The image-prune hook STAYS (owner, 2026-11-15: it does no harm and is consistent with the policy). Host-wide pruning stays an explicit act (`--prune-all`, `/docker-clean`).
- Remove the old commit gate and its prompt hook from `settings.local.json`; the session-scoped gate in `settings.json` stays as the only one (it already covers `push`).
- Move the blocking of raw `docker build\|run` and `mvn compile\|test\|clean\|package` into `settings.json` using the advisory's pattern (start of the command or after a separator, optional `sudo`), letting any command that names a `scripts/*.sh` file through, and delete the local copy.
- Fix the two stale texts of `settings.json` found in 5.7 in the same batch (the missing `<starter>/CLAUDE.md` and the rule name).
- Verification of the batch: a probe run by the main session and by a dispatched agent shows the commit gate, the raw-command block and the nav-file gate still fire, and that no `docker … prune` runs after a Bash call.

## Phase 1 plan (2026-11-15; waits for the owner's approval of a named batch; nothing in `.claude/` is changed by writing it)

### 1. Target structure

No new directory. The mechanism that already exists is used: path-scoped rule files in `.claude/rules/`, the always-on `rules.md` and `CLAUDE.md`, and the nav layer for reference.

```
CLAUDE.md                          always on, loses the repository-pattern block (pointer left)
.claude/rules.md                   always on, the core (about 350 lines before rewording)
.claude/rules/
  adr.md                  (exists)  + the index-regeneration and Verified rules       paths **/DECISIONS.md
  backlog-tasks.md        (exists)  + task filing and task resolved lifecycle         paths backlog/tasks/**, backlog/completed/**, backlog/BACKLOG.md
  scripts.md              (exists)  + running scripts, script-group layout, SonarQube false positives   paths scripts/** and the extended read gate
  ai-instructions.md      (new)     rules for writing rules, skills, commands, agents, CLAUDE.md   paths .claude/rules/**, .claude/commands/**, .claude/skills/**, .claude/agents/**, CLAUDE.md, .claude/rules.md
  comments-and-docs.md    (new)     comment-above-method, no ticket or ADR numbers, real-file references, documentation routing   paths **/*.md, **/*.java, **/pom.xml
  java-class-patterns.md  (new)     service section headers, DTO field-name constants, repository pattern   paths **/*Service.java, **/*Dto.java, **/dto/**, **/*Repository.java
  bat-files.md            (new)     ASCII-only .bat files                               paths **/*.bat
  (the other 18 module rule files unchanged)
.claude/nav/rules-loading.md       the moved and corrected rules/README.md (reference, read on demand)
.claude/settings.json              the read gate extended to rules/scripts.md; raw-command block; two stale texts fixed
.claude/settings.local.json        personal file: container-prune hooks, old commit gate and the local raw-command block removed
```

New files follow the existing pattern (a `paths:` list, a title on line 5 for the generator, the arch generator and `check-rule-path-globs.sh` run after each). Choices left to the batch where the file is created: the exact glob lists (`comments-and-docs.md` loads on every Java read, about 1.2 thousand tokens; the alternative is to keep two of its rules always on, about 2.5 thousand tokens), and whether the `CLAUDE.md` list of rule files (lines 47-50, a second copy of the README list) becomes a one-line pointer (a wording change, shown for approval).

### 2. Mapping of the old structure to the new

| Old place | New place | A | B | Pointers to update | Left in the old file |
|---|---|---|---|---|---|
| `rules.md` 90-95 abstract principle | `rules/ai-instructions.md` | A2 | B2 | none outside | nothing |
| 97-103 `DECISIONS.md` edit regenerates the index; 115-127 Verified date | `rules/adr.md` (the pointer lines of `adr.md` become the text) | A2 | B2 | 3 files cite them | nothing |
| 105-113 `paths:` glob re-check; 129-133 navigation row; 196-215 real files; 217-232 target state | `rules/ai-instructions.md` | A2 | B2 | `rules/README.md` text, nav script comment | nothing |
| 148-152 comment above method; 154-175 no ticket numbers; 177-194 no ADR number; 518-531 documentation standards | `rules/comments-and-docs.md` | A2 | B2 | skills cite the canonical-home rule, not these | nothing |
| 355-360 `.bat` | `rules/bat-files.md` | A4 | B2 | none | nothing |
| 365-435 Scripts | `rules/scripts.md` | A4 | B2 plus the read gate | 3 files say "per `.claude/rules.md`'s Scripts section" (monitor README, scripts rules, skill header); two hook messages | nothing (decision D4) |
| 437-458 filing and resolving a task | `rules/backlog-tasks.md` | A4 | B2 | 3 commands cite "Task Lifecycle" | the four report subsections (459-491) stay in the core |
| 582-601 SonarQube false positives | `rules/scripts.md` (Sonar section) | A4 | B2 plus the read gate | 5 files mention the procedure | the principles of 533-581 stay |
| 605-625 service headers; 627-647 DTO constants; `CLAUDE.md` 91-105 repository pattern | `rules/java-class-patterns.md` | A2 | B2 | `CLAUDE.md` line 14 (DTO constants), one more file | `CLAUDE.md` keeps the title and a pointer |
| `rules/README.md` | `.claude/nav/rules-loading.md`, corrected (a write does load a rule; the globs are not anchored; no sibling read needed) | A3 | B4 | `CLAUDE.md` 47, `.claude/README.md` 11 and 25, `rules.md` 111, the nav script comment; the generator finds rule files by a directory search, so the map is regenerated and compared | a short pointer is not needed |
| `rules.md` 1-30 re-read | rewritten in place (D1) | A1 | B1 | hook messages say "per rules.md" | the new text |
| `rules.md` rows 2, 3, 4, 10, 16, 17, 18, 19, 20, 22, 25, 26, 27, the report subsections of the task lifecycle, the principles of the discipline section | stay | A1, A2 | B1 | none | all |
| `settings.json` read gate and raw-command advisory | gate requires `rules/scripts.md`; advisory becomes a block with the better pattern | | hook | 5.7 items 3-5 | |
| `settings.local.json` five hooks | removed (the image-prune hook stays) | | hook | none (file is ignored) | |

Every move keeps the text word for word; the section titles quoted from outside (`Module Import Rules`, `Approval Rule` and the others that stay) are not touched.

### 3. The always-on set and why

`CLAUDE.md` (stack, module layout, architecture guidelines, profiles, tooling, decisions log) and `rules.md` core: the Approval Rule and the commit prohibition (hook-backed), git workflow, language, code quality, one fact one home (D2), the comment rule (broken repeatedly), the Haiku delegation rule (D3; no file trigger exists when the main session decides to delegate), module import rules (quoted by the architecture test and `pom.xml` files), definition of done, interruption and error reporting, the report rules, the investigation principles, and the re-read rule rewritten (D1). Each is needed before any file is touched or is a decision taken in reasoning, which no file read can trigger.

### 4. Mechanism per group, subagents included

| Group | Mechanism | Main session | General-purpose and custom agents | Explore and Plan |
|---|---|---|---|---|
| Always on | import and memory index | yes | yes (observed, memory index too) | no (documented); acceptable, they are read-only helpers and the hooks still fire |
| Path-scoped rules | read, write or edit of a matching file | yes | yes, when the agent touches such a file | yes, on a read of such a file |
| Script rules | the extended read gate (a `PreToolUse` hook on `scripts/*.sh`) | yes | the hook fires for them; the marker is keyed by session id (to be checked in the batch) | not needed |
| Command and skill bodies | when invoked | yes | only if preloaded; none is | no |
| Hooks | `settings.json` | yes | yes (tested) | yes |

### 5. Eager load before and after (estimates, characters / 4, same method as 5.4)

| Item | Before (characters) | After (characters) |
|---|---:|---:|
| `rules.md` | 45,635 | about 23,700 before the rewording of D1 and D3 |
| `CLAUDE.md` | 13,621 | about 11,900 (repository pattern moved) |
| `rules/README.md` | 6,005 | 0 (moved to nav) |
| memory index and descriptions | 3,483 | 3,483 |
| **Always on** | **68,744 (≈ 17,200 tokens)** | **about 39,100 (≈ 9,800 tokens), a cut of about 43 percent** |

Added only when a trigger fires: `comments-and-docs.md` about 4,600 characters on a markdown, Java or `pom.xml` read; `ai-instructions.md` about 4,500 on authoring `.claude`; the scripts additions about 7,500 at the first script run; `adr.md` about 1,700; `backlog-tasks.md` about 1,500; `java-class-patterns.md` about 3,200; `bat-files.md` about 600. The cut applies again to every general-purpose or custom agent dispatched. The real figure is measured in the first batch and again at the end.

### 6. Control scenarios (13; each is traced on paper and then checked in a fresh session as the owner's checklist says)

1. Change a class in one starter: core plus the module rule on the read; Java patterns and comments rules load on those reads; Module Import Rules in the core.
2. A Liquibase change: the module rule; the `PostToolUse` reminder still prints (its text fixed).
3. A Vaadin change: `marketplace-app` rule; comments rules; the DTO or service patterns when those files are touched.
4. Work in `marketplace-orchestrator`: its rule on the read; the two-port limit comes from that file.
5. Work in `platform-commons`: its rule; the `arch-embed` blocks untouched.
6. A code review, also by an agent: the agent has the core (a general-purpose one) and path rules for files it reads; the review lenses carry their own rules.
7. An architecture review, also by an agent: same; the discipline principles stay in the core.
8. Create or change a backlog task: writing a file under `backlog/tasks/` loads the lifecycle rules (the write trigger is tested); `/new-task` carries its steps.
9. Documentation only: `comments-and-docs.md` loads on the first markdown read or write.
10. Tests: Java rules on test files; the integration-tests rule.
11. An ADR: `adr.md` now holds the regeneration and Verified text and loads on the edit; the nav gate still demands the two nav files.
12. A path-scoped trigger: unchanged for the 18 module files; the glob check script passes.
13. The nav layer: `flows.md` and `context-loading.md` keep their names and paths; the hooks keep working.
Plus the three script cases: a script run from a fresh session is blocked until the three files were read; a raw `docker build` or `mvn test` is blocked in any position; `bash scripts/ci.sh` still passes the gate once the files were read.

### 7. `config.yaml` and portability

Neither is done (dropped from the brief by the owner's scope; no value found: no code reads such a file).

### 8. Complexity and risks

- A mistake in the extended read gate could block every script run: the hook is first tried with synthetic input, then in a fresh session; a hook change takes effect for a new session (the earlier finding about hot reload is, by 5.7 item 3, probably the leftover local gate), so the verification of that batch needs a fresh session.
- `comments-and-docs.md` on `**/*.java` and `**/*.md` loads in most coding sessions (about 1.2 thousand tokens); the saving of the whole plan does not depend on it.
- Unanchored globs: a path such as `docs/x/scripts/` would load the scripts rules; accepted, as for the current files.
- The architecture generator discovers rule files by a directory search: new files and the moved README change the generated map; the map is regenerated and compared in each batch that adds or moves a rule file.
- Hook texts that quote rule names (approval, nav files) are not moved.

### 9. Batches (each with its own approval, its own check and its own revert; changes stay in the working tree and the owner decides when to commit)

| Batch | Content | Checks |
|---|---|---|
| B0 | Throwaway ledger script in the scratchpad (a hash of every titled unit of the instruction files before the change); optional `/context all` baseline | The script lists every unit once. **Done 2026-11-16, approved by the owner:** see the B0 result below |
| B1 | `settings.json`: the read gate extended to `rules/scripts.md`; the raw-command block with the better pattern; two stale texts | Synthetic input to each hook; then a fresh session. **Applied 2026-11-16**; the synthetic matrix passed; the fresh-session check is listed under B1 below |
| B2 | `settings.local.json`: remove the two container-prune hooks, the old commit gate and its prompt hook, the local raw-command block (the image-prune hook stays) | Probe by the main session and by an agent; no prune after a Bash call; commit gate still fires. **Applied 2026-11-16**; the fresh-session check is listed under B2 below |
| B3 | `rules/README.md` moved to `.claude/nav/rules-loading.md` and corrected; pointers updated | Link check; generator regenerated and compared; glob check script. **Applied 2026-11-16**, see B3 below |
| B4 | Scripts and the SonarQube procedure moved word for word into `rules/scripts.md`; references updated | Ledger; gate test; one backgrounded script run in a fresh session. **Applied 2026-11-16**, see B4 below; the backgrounded script run of the check is still open |
| B5 | The two ADR rules into `rules/adr.md` | Ledger; an edit of a `DECISIONS.md` loads them. **Applied 2026-11-16**, see B5 to B8 below |
| B6 | New `ai-instructions.md`, `comments-and-docs.md`, `bat-files.md` with the moved rules | Ledger; glob check; generator; write-trigger probe. **Applied 2026-11-16** |
| B7 | New `java-class-patterns.md`; pointer in `CLAUDE.md` | Ledger; glob check. **Applied 2026-11-16** |
| B8 | Task filing and resolving into `rules/backlog-tasks.md` | Ledger; a write under `backlog/tasks/` loads it. **Applied 2026-11-16** |
| B9 | The rewording of D1 (re-read rule) and, if the owner asks, D3, each requirement with a ledger row, new text shown first | Requirement count old and new; one independent read-only review | **Applied 2026-11-16** (D1 only; D3 was not reworded), two reviews, see B9 below |
| B10 | Final verification: `/context all` before and after, the new-session checklist, agent probes, the project checks (`check-rule-path-globs.sh`, `check-flows-completeness.sh`, `generate-adr-index.sh`, `/check-architecture-map`) | Report with the measured numbers |

Removal of the old text happens inside the batch that adds the new text, only after the ledger shows every unit present once; the batch is then one revertable change.

Owner decision on the open choice (2026-11-16): `comments-and-docs.md` loads on `**/*.md`, `**/*.java` and `**/pom.xml` reads, as recommended (about 1.2 thousand tokens on a Java read); the two rules are not kept always on.

### B0 result (2026-11-16)

A throwaway checker outside the repository (`ledger.py` in the session scratchpad; the snapshot `ledger-before.json` beside it). It is session-bound: if the scratchpad is gone, the baseline is rebuilt from revision 02340f15, where every instruction file is still unchanged, and the checker is rewritten from this description.

- **What it does.** Splits `CLAUDE.md`, `.claude/rules.md`, `.claude/rules/*.md` and `.claude/nav/*.md` (the generated `adr-index.md` excluded) into paragraph-level units (a heading, a paragraph, a fenced block; blockquote marks and whitespace normalised; frontmatter and bare rule lines left out) and hashes each. `check` compares the multiset of units with the snapshot: a unit that is missing everywhere is LOST; one with a close match (similarity 0.85) is CHANGED and shown as a word diff; a changed requirement word (must, never, always, only, every, do not, forbidden, required and the like) is flagged CHANGED/REQUIREMENT-WORD and fails the check; units that appear beyond the snapshot are listed as new (a duplicate is visible here, it does not fail).
- **Baseline.** 555 units in 28 files (`rules.md` 123, `CLAUDE.md` 30, the largest module rule files 63, 50, 32, 24); 251 of them carry a requirement word.
- **Quality checks of the tool itself.** A self-test shows every one of the 2,774 body lines belongs to exactly one unit (0 uncovered). It found two defects of the first version that were fixed before the snapshot was used: the file search ran from the wrong directory (the first snapshot held 2 files instead of 28) and blank blockquote lines counted as uncovered. Five negative tests on a copy of the files behave as designed: moving a section loses nothing (exit 0); deleting a paragraph reports 2 LOST units (exit 1); weakening "forbidden" to "discouraged" is reported as CHANGED/REQUIREMENT-WORD with the two words (exit 1); a duplicated paragraph shows as a new unit (exit 0); a changed link path shows as CHANGED with the path (exit 0). A clean check on the real tree: 0 lost, 0 changed, 0 new.
- **How each batch uses it.** Before removing text from an old file the batch runs `check`: expected result for a pure move is 0 LOST, 0 REQUIREMENT-WORD changes, and the CHANGED and new units are read one by one (a pointer or link update, the headings and frontmatter of a new file); any other difference stops the batch.
- The optional `/context all` baseline was not provided; the first batch measures.

**`ledger.py`, the source as tested** (a throwaway tool kept here so that it can be copied out; it is not repository code). Save it as `ledger.py` in a scratch folder, run `python3 ledger.py snapshot` once on the unchanged files (the snapshot lands beside the script), then `python3 ledger.py check` after each batch and `python3 ledger.py coverage` for the self-test. `LEDGER_ROOT=<dir>` points it at another copy of the files (used by the negative tests).

````python
#!/usr/bin/env python3
"""Throwaway ledger for the instruction-loading restructure.

snapshot: hashes every paragraph-level unit of the instruction files and stores it.
check:    recomputes over the current files and compares the multiset of units with the snapshot.
Units are normalised (blockquote markers dropped, whitespace collapsed); fenced code blocks are one unit;
YAML frontmatter is not part of the ledger. A unit missing in the current set is matched against the closest
current unit (difflib) so a changed link path shows up as "changed", not as "lost".
"""
import difflib, glob, hashlib, json, os, re, subprocess, sys

ROOT = os.environ.get('LEDGER_ROOT', '/app')
SCRATCH = os.path.dirname(os.path.abspath(__file__))
SNAP = os.path.join(SCRATCH, 'ledger-before.json')
MODAL = re.compile(r'\b(must|never|always|only|every|do not|don\'t|forbidden|required|mandatory|no exceptions|may not|shall)\b', re.I)


def instruction_files():
    files = ['CLAUDE.md', '.claude/rules.md']
    for pattern in ('.claude/rules/*.md', '.claude/nav/*.md'):
        files += sorted(os.path.relpath(p, ROOT) for p in glob.glob(os.path.join(ROOT, pattern)))
    return [f for f in files if os.path.exists(os.path.join(ROOT, f)) and not f.endswith('adr-index.md')]


def norm(text):
    lines = [re.sub(r'^\s*>\s?', '', l) for l in text.split('\n')]
    return re.sub(r'\s+', ' ', ' '.join(lines)).strip()


def units(path):
    raw = open(os.path.join(ROOT, path), encoding='utf-8').read().split('\n')
    i = 0
    if raw and raw[0].strip() == '---':
        j = 1
        while j < len(raw) and raw[j].strip() != '---':
            j += 1
        i = j + 1
    out, buf, start, in_fence, heading = [], [], None, False, ''
    def flush():
        nonlocal buf, start
        if buf:
            t = norm('\n'.join(buf))
            if t and not re.fullmatch(r'[-*_= ]{3,}', t):
                out.append({'file': path, 'line': start, 'end': start + len(buf) - 1, 'heading': heading, 'hash': hashlib.sha256(t.encode()).hexdigest()[:16], 'text': t})
        buf, start = [], None
    for n in range(i, len(raw)):
        line = raw[n]
        if line.lstrip('> ').startswith('```'):
            if start is None:
                start = n + 1
            buf.append(line)
            in_fence = not in_fence
            continue
        if in_fence:
            buf.append(line)
            continue
        m = re.match(r'^\s*(?:>\s*)?(#{1,6})\s+(.*)$', line)
        if m:
            flush()
            heading = m.group(2).strip()
            out.append({'file': path, 'line': n + 1, 'end': n + 1, 'heading': heading, 'hash': hashlib.sha256(('# ' + norm(line)).encode()).hexdigest()[:16], 'text': '# ' + norm(line)})
            continue
        if not norm(line):
            flush()
            continue
        if start is None:
            start = n + 1
        buf.append(line)
    flush()
    return out


def collect():
    allu = []
    for f in instruction_files():
        allu += units(f)
    return allu


def requirement_count(us):
    return sum(1 for u in us if MODAL.search(u['text']))


def snapshot():
    us = collect()
    head = subprocess.run(['git', '-C', ROOT, 'rev-parse', 'HEAD'], capture_output=True, text=True).stdout.strip()
    json.dump({'head': head, 'units': us}, open(SNAP, 'w'), ensure_ascii=False)
    per = {}
    for u in us:
        per.setdefault(u['file'], [0, 0])
        per[u['file']][0] += 1
    print(f'snapshot of {len(us)} units in {len(per)} files, head {head[:8]}, units with a requirement word: {requirement_count(us)}')
    for f, (c, _) in sorted(per.items(), key=lambda x: -x[1][0])[:6]:
        print(f'  {f}: {c} units')


def check():
    before = json.load(open(SNAP))
    b = before['units']
    now = collect()
    from collections import Counter
    cb, cn = Counter(u['hash'] for u in b), Counter(u['hash'] for u in now)
    missing = [u for u in b if cb[u['hash']] > cn[u['hash']]]
    seen = Counter()
    miss = []
    for u in missing:
        seen[u['hash']] += 1
        if seen[u['hash']] <= cb[u['hash']] - cn[u['hash']]:
            miss.append(u)
    added = []
    seen = Counter()
    for u in now:
        seen[u['hash']] += 1
        if seen[u['hash']] > cb[u['hash']]:
            added.append(u)
    print(f'units before {len(b)}, now {len(now)}; requirement-word units before {requirement_count(b)}, now {requirement_count(now)}')
    changed, lost = [], []
    pool = [u['text'] for u in added]
    for u in miss:
        best = difflib.get_close_matches(u['text'], pool, n=1, cutoff=0.85)
        (changed if best else lost).append((u, best[0] if best else None))
    print(f'unchanged-or-moved {len(b) - len(miss)}; changed (similar >= 0.85) {len(changed)}; LOST {len(lost)}; new units {len(added) - len(changed)}')
    for u, _ in lost:
        print(f'  LOST  {u["file"]}:{u["line"]} [{u["heading"][:50]}] {u["text"][:110]}')
    alert = 0
    for u, t in changed:
        a, b2 = u['text'].split(), t.split()
        sm = difflib.SequenceMatcher(None, a, b2)
        removed, added = [], []
        for op, i1, i2, j1, j2 in sm.get_opcodes():
            if op != 'equal':
                removed += a[i1:i2]
                added += b2[j1:j2]
        modal = any(MODAL.search(w) for w in removed + added)
        alert += 1 if modal else 0
        tag = 'CHANGED/REQUIREMENT-WORD' if modal else 'CHANGED'
        print(f'  {tag} {u["file"]}:{u["line"]}  - {" ".join(removed)[:90]}  + {" ".join(added)[:90]}')
    return 1 if (lost or alert) else 0


def coverage():
    """Every non-blank body line (not frontmatter, not a bare rule line) must belong to exactly one unit."""
    bad = 0
    total = 0
    for f in instruction_files():
        raw = open(os.path.join(ROOT, f), encoding='utf-8').read().split('\n')
        i = 0
        if raw and raw[0].strip() == '---':
            j = 1
            while j < len(raw) and raw[j].strip() != '---':
                j += 1
            i = j + 1
        covered = set()
        for u in units(f):
            covered.update(range(u['line'], u['end'] + 1))
        for n in range(i, len(raw)):
            if re.sub(r'^[>\s]*', '', raw[n]) and not re.fullmatch(r'[>\s]*[-*_= ]{3,}\s*', raw[n]):
                total += 1
                if (n + 1) not in covered:
                    bad += 1
                    print(f'  UNCOVERED {f}:{n + 1}: {raw[n][:80]}')
    print(f'coverage self-test: {total} body lines, {bad} not covered by any unit')
    return 1 if bad else 0


if __name__ == '__main__':
    mode = sys.argv[1] if len(sys.argv) > 1 else 'check'
    if mode == 'snapshot':
        snapshot()
        sys.exit(coverage())
    sys.exit(coverage() if mode == 'coverage' else check())
````

### B1 applied (2026-11-16, approved by the owner after the diff was shown)

Five of the 11 hook commands of `.claude/settings.json` change, nothing else in the file (the file round-trips through a JSON load and dump byte for byte, so the diff holds only these edits): (1) the raw-command hook reads the command with the robust extraction of the commit gate, blocks `docker build|run` and `mvn|mvnw … compile|test|clean|package` after the start of a command or any separator (`sudo` allowed, a command that names `scripts/*.sh` passes), keeps the advisory for every other raw `docker` or `mvn` call and points to the Scripts rules; (2) the gate before a `scripts/*.sh` run also requires the marker `scripts-rules`; (3) the read hook creates that marker when `.claude/rules/scripts.md` is read; (4) and (5) the two Liquibase reminders point to `.claude/rules/<starter>.md` section Schema (all ten starter rule files have one).

Tested with synthetic hook input on the current and on the proposed file (29 cases): a script run is blocked without the markers and with the two nav markers only, and allowed with all three; reading `rules/scripts.md` creates the marker and reading another `scripts.md` does not; every intended raw form is blocked (`docker build`, `cd /app && docker build`, `sudo docker run`, `mvn clean test`, `./mvnw -q package` and others); `docker ps`, `exec`, `logs`, `compose`, `mvn -v`, any `scripts/*.sh` command, and text that only mentions `docker build` in a `grep` or a log search stay allowed or advisory; the commit gate is unchanged. The robust extraction also closes a gap of the old advisory (`echo "q"; docker build .` passed it). Known limits, not closed: a command whose parts are separated by a newline, a script name used to carry a raw command (`bash scripts/x.sh && docker build`), and a quoted string that contains `; docker build` (a false block).

Two findings for the owner: the Scripts section of `rules.md` lists `mvn clean test 2>&1 | tee /tmp/test.log` as a project command although it opens with "never raw docker/mvn commands"; the new block (and the old local one) stops that exact command, so the line or the rule is stale, to be settled in batch B4 when that section moves (the owner decides whether the line is dropped). The live file is identical to the tested proposal (compared byte for byte) and is staged; the revert is the committed version of the file (`git restore --staged --worktree .claude/settings.json`).

**Reload experiment, same session (result): hooks of `settings.json` are not reloaded in a running session.** The new gate requires the marker `scripts-rules`; this session has only `context-loading` and `flows`, so `ls scripts/missing-probe.sh` (a command that names a script path) would have been blocked. It ran. So the batch takes effect only in a new session, and the earlier hardening task was right about that part. Its other observation, the old message text after the fix, comes from the leftover local gate (5.7 item 3), not from a missing reload: both statements hold.

**For the owner, in a fresh session (the check of B1):** (1) `ls scripts/missing-probe.sh` is blocked with a message that names `rules/scripts.md`; (2) after reading `.claude/nav/context-loading.md`, `.claude/nav/flows.md` and `.claude/rules/scripts.md` the same command runs; (3) `docker build -t x .` and `mvn clean test` are blocked; `docker ps` is allowed; (4) a dispatched general-purpose agent running `ls scripts/missing-probe.sh` shows whether a subagent shares the session's markers (blocked means it does not, and an agent that runs scripts must read the three files itself).

**Result of that check, run by the assistant in the fresh session (2026-11-16):** (1) `ls scripts/missing-probe.sh` was blocked, the message names `.claude/rules/scripts.md`; (2) after reading the three files the same command ran; (3) `docker build --help` and `mvn --help clean` were blocked, `docker ps` ran with the advisory; a first attempt that put `docker build --help` into the same command as `ls scripts/missing-probe.sh` passed, which is the known limit that a command naming a script path is let through; (4) a dispatched general-purpose agent ran the same `ls` without being blocked after the main session had read the three files: **a subagent shares the session's markers**, it does not have to read the files itself.

### B2 applied (2026-11-16, approved by the owner)

`.claude/settings.local.json` (the owner's personal file, ignored by the repository, so nothing of it is staged): five hook commands removed, and only the `hooks` section changed. Before: `UserPromptSubmit` 1, `PreToolUse` 2, `PostToolUse` 3 commands. After: `PostToolUse` with the one `docker image prune -f` hook (kept by the owner's decision). Everything else of the file (the environment secret, the allow list, the MCP settings) is identical to the original (checked by comparing every other key), the file is valid JSON and has the same formatting as before. The live file is identical to the verified proposal.

**Revert.** The file is not versioned. During this session a full copy of the original sits in the session scratchpad (`settings.local.json.orig`); it holds the secret of `env`, so it is not copied anywhere else. To restore by hand, add back the hook commands below (the text is complete; no secret in it).

The old commit arming hook, `UserPromptSubmit`:
```
prompt=$(cat | grep -o '"prompt":"[^"]*"' | sed 's/"prompt":"//;s/"$//'); echo "$prompt" | grep -qiE 'зроби +коміт|закомі[тч]|\bcommit\b' && touch /tmp/commit-approved; exit 0
```
The old commit gate, `PreToolUse` with matcher `Bash`:
```
cmd=$(cat | grep -o '"command":"[^"]*"' | sed 's/"command":"//;s/"$//'); echo "$cmd" | grep -q 'git commit' && { if [ -f /tmp/commit-approved ] && [ -z "$(find /tmp/commit-approved -mmin +5 2>/dev/null)" ]; then rm -f /tmp/commit-approved; exit 0; else echo 'git commit BLOCKED — say "зроби коміт" first' >&2; exit 2; fi; } || exit 0
```
The local raw-command block, `PreToolUse` with matcher `Bash` (replaced by the one in `settings.json`):
```
cmd=$(grep -o '"command":"[^"]*"' | sed 's/"command":"//;s/"$//'); echo "$cmd" | grep -qE '^docker (build|run) ' && echo 'BLOCKED: use bash scripts/deploy-and-run.sh (app) or bash scripts/ci.sh (ci-runner) instead of raw docker commands' >&2 && exit 2; echo "$cmd" | grep -qE '^(mvn|\./mvnw) (compile|test|clean|package)' && echo 'BLOCKED: use bash scripts/build-and-test.sh instead of raw mvn commands' >&2 && exit 2; exit 0
```
The two container prune hooks, `PostToolUse` with matcher `Bash`, each the command `docker container prune -f 2>/dev/null || true`.

**Effect.** Like B1, it applies to a new session; in the running session the removed hooks keep firing (the container prune included) until it is restarted. After the restart there is one commit gate (the session-scoped one in `settings.json`), the raw-command block lives in `settings.json`, and no container is pruned after a tool call.

**For the owner, in the fresh session (the check of B2):** (1) a message such as "the word commit in a sentence" arms nothing, and "зроби коміт" followed by a commit works with the one gate; (2) a stopped test container survives a following tool call (for example `docker create --name probe-stopped hello-world`, then any command, then `docker ps -a`, then `docker rm probe-stopped`); (3) the raw-command block of `settings.json` still blocks `docker build -t x .`.

**Result of that check, run by the assistant in the fresh session (2026-11-16):** a stopped container (`docker create`, status Created) survived an unrelated tool call and a following `docker ps -a`, then was removed by hand: no container prune runs any more; a text containing the words `git commit` is stopped by the one remaining gate with its message ("git commit/push BLOCKED for this session"). Not testable from a tool call and left to the owner: that a sentence which only mentions the word "commit" arms nothing, and that "зроби коміт" followed by a commit works with the single gate.

### B3 applied (2026-11-16, approved by the owner)

`.claude/rules/README.md` moved to `.claude/nav/rules-loading.md` (so it no longer loads in every session, about 1.5 thousand tokens less; a file of `.claude/rules/` without `paths:` is always on) and corrected where the documentation and live tests contradict it (decision D5):
- the intro now says "reads, writes or edits", names the reason the file lives in `nav/`, and the list of 22 rule files points to `../rules/<file>.md`;
- the section "load on Read, not on Write" is replaced by "load on Read, Write and Edit" (a new file written in `query-lib/` delivered `rules/query-lib.md`; no sibling read needed; a script run is not a read, hence the hook gate);
- the glob section keeps its text and gains the result of the live test (a new file under `docs/html-sanitizer-lib/` loaded `html-sanitizer-lib.md`: the glob is not anchored, the current documentation says it is).

Pointers updated (5): `CLAUDE.md` line 47 (also "read, written or edited"), `.claude/rules.md` line 111, `.claude/README.md` lines 11-12 and 22-25, the description comment of `check-rule-path-globs.sh`, and `.claude/nav/README.md` (now "Four files", with the link). Nothing else cited the old path outside the tasks of the backlog.

Checks: the ledger reports 0 requirement-word changes and 251 requirement units before and after; the three LOST units and five CHANGED units are exactly the intended edits (the renamed heading, the list with new link paths, the replaced section; the pointer lines), and every body line is covered by a unit (2,782). Links of the five changed documents: 41 relative links, the two reported as broken were there before this batch (a text example in `rules.md`, and a link of `.claude/nav/README.md` to `docs/architecture/architecture-map.html` that has a wrong relative path since before; observed, not changed here). `check-rule-path-globs.sh` runs (22 rule files, the same 12 files with unintended matches as before), `check-flows-completeness.sh`, `check-module-lists.sh`, `check-hardcoded-counts.sh` pass; the architecture generator was run and its output compared: only the text of the changed documents moved (14 lines in each of the two generated files), `check-architecture-model-freshness.sh` passes.

### B4 applied (2026-11-16, approved by the owner; the stale `mvn` line dropped on his instruction)

Moved word for word from `.claude/rules.md` into `.claude/rules/scripts.md`: the whole "Scripts" section (71 lines: always use project scripts, the script-group directory structure, the rules for running every script backgrounded and watched) at the top of the file, and the SonarQube false-positive procedure (20 lines: mark in both places, never change the server state without a separate approval) at the end of its SonarQube section. `rules.md` goes from 647 to 554 lines. The line `mvn clean test 2>&1 | tee /tmp/test.log — JUnit tests` of the section was dropped (it contradicted the rule it stood under and is stopped by the hook); the other three script lines stay.

Other edits: the three "per `.claude/rules.md`'s Scripts section, step 0" lines of `scripts.md` now say "the Scripts section of this file"; `scripts/activity-monitor/README.md` points to `rules/scripts.md` for the script-group structure; the two advisory texts of the raw-command hook in `settings.json` name `.claude/rules/scripts.md, section Scripts` (retested: `docker build` and `mvn clean test` blocked, `docker ps` advice with the new text, a script command allowed); `scripts.md` gets a title line (`# Project scripts: how to run, deploy, test, analyse and run the local CI`) because the architecture generator takes line 5 of a rule file as the description of the card of that directory, which became just "Scripts" after the move.

Checks: the ledger shows no new loss (the three LOST units are those of B3), 251 requirement-word units before and after, and the new CHANGED units are the dropped line and the three reference lines; 2,782 body lines all covered; the links of the changed files resolve; `check-rule-path-globs.sh`, `check-flows-completeness.sh`, `check-module-lists.sh`, `check-hardcoded-counts.sh` pass (the glob check also printed a `grep: Unmatched [` line on the attachment starter's glob, not looked into here); the map was regenerated (only the card text of `scripts` and the changed documents moved) and `check-architecture-model-freshness.sh` passes. `scripts.md` is now 34,059 characters, under the documented 40,000-character limit for on-demand files. The gate before a script run now loads the whole of it, the moved rules included.

**Measured always-on load now (same method as before, characters, tokens = characters / 4):** `CLAUDE.md` 13,645 + `rules.md` 38,119 + memory index 826 + descriptions 2,657 = 55,247 (about 13,800 tokens), against 68,744 (about 17,200) at the start: a cut of 20 percent so far. The later batches (the two ADR rules, the three new rule files, the Java patterns, the task lifecycle, the rewording of the re-read rule) take it towards the planned figure.

### B5 to B8 applied (2026-11-16, approved by the owner as one group; each batch checked by the ledger before the next)

All moves are word for word; the sections left `.claude/rules.md` (647 lines at the start, 336 now) and `CLAUDE.md` (140 lines, 129 now).

- **B5, ADR rules into `rules/adr.md`.** The rule that a `DECISIONS.md` edit regenerates the ADR index and the rule to stamp `Verified` moved in; the pointer bullet of `adr.md` now says "the two sections below"; the last line of the Verified rule, which pointed to `adr.md` from inside `adr.md`, says "the sections above". Pointers updated: `.claude/nav/flows.md`, `.claude/nav/scripts/README.md`, the comment of `generate-adr-index.sh` (Verified now names `rules/adr.md`, Applied names `rules/backlog-tasks.md`).
- **B6, three new rule files.** `rules/ai-instructions.md` (paths `.claude/rules/**`, `.claude/commands/**`, `.claude/skills/**`, `.claude/agents/**`, `.claude/rules.md`, `CLAUDE.md`): abstract principle, glob re-check, navigation row for a new command or skill, real-file references, target-state-only. `rules/comments-and-docs.md` (paths `**/*.md`, `**/*.java`, `**/pom.xml`; the owner's decision on the Java glob): comment above a method, no ticket numbers, no ADR numbers, documentation routing and the link rule. `rules/bat-files.md` (`**/*.bat`). One heading of the first file said "Rules in this file"; it now says "Rules in `.claude/rules.md`" and "not in the rule" so that the move does not change its scope. Pointers: `adr.md` and `infra-doc-standards` (two places).
- **B7, `rules/java-class-patterns.md`** (paths `**/*Service.java`, `**/*Dto.java`, `**/dto/**`, `**/*Repository.java`): service section headers, DTO field-name constants, and the body of the "Repository pattern" block of `CLAUDE.md`, which keeps its heading and one pointer line; the DTO pointer of `CLAUDE.md` line 14 updated; the separator left at the end of `rules.md` removed.
- **B8, task filing and resolving into `rules/backlog-tasks.md`.** The section "Task Lifecycle" (filing a task, resolving a task) moved to the top of that file; its paths gain `backlog/BACKLOG.md` and `backlog/completed/BACKLOG-ARCHIVE.md`. The four report and review subsections stay in `rules.md` under a new heading "Reports and reviews". Pointers: `new-task` and `deep-review` commands.

**Checks.** The ledger after the four batches: 565 units against 555, no new LOST unit (the three of B3 remain as the replaced units), 252 requirement-word units against 251 (the extra one is the title of `comments-and-docs.md`, which contains the word "only"), all 2,789 body lines covered; each of the 28 new units was listed and explained (new titles, pointers, the corrected scopes). Links of the 18 touched markdown files: 55, the same two pre-existing broken ones (an example in `new-task.md`, the `nav/README.md` link). `check-rule-path-globs.sh` now checks 26 rule files (13 with matches it reports; the new one is `bat-files.md`, accepted: `**/*.bat` is meant to match every batch file); `check-flows-completeness.sh`, `check-module-lists.sh`, `check-hardcoded-counts.sh` pass; the map was regenerated and `check-architecture-model-freshness.sh` passes.

**Live trigger checks.** `comments-and-docs.md` loaded on the first markdown access, `java-class-patterns.md` on a read of `UserService.java`, `bat-files.md` on the write of a `.bat` file. Globs shaped like those of `ai-instructions.md` were proven with temporary rules created from the shell: a pattern that starts with a dot directory (`.claude/skills/**`) and the bare name `CLAUDE.md` both loaded. Finding for later probes: a rule file that the agent itself wrote with the Write tool or read is treated as already in context and is not delivered again, so a trigger probe must create its rule from the shell (the first probes, written with Write, showed nothing).

**Measured always-on load now:** `CLAUDE.md` 12,170 + `rules.md` 23,651 + memory index 826 + descriptions 2,657 = 39,304 characters (about 9,800 tokens), against 68,744 (about 17,200) at the start: a cut of 43 percent, as planned. Added on a trigger: `scripts.md` 33,962 characters (at a script run), `comments-and-docs.md` 4,823 (markdown, Java or `pom.xml`), `ai-instructions.md` 4,787 (authoring `.claude`), `java-class-patterns.md` 3,420, `backlog-tasks.md` 9,701, `adr.md` 5,165, `bat-files.md` 618.

Left for the owner: the rewording of the re-read rule (B9, the new text is shown first), the final verification in a fresh session (B10), and the open check of B4 (a backgrounded script run through the new gate).

### B9 proposal (2026-11-16): the rewording of the re-read rule, shown to the owner before it is written

Why: the old block asks to re-read "this entire file" before every tool call. The file is in context from the session start, and one re-read of `rules.md` and `CLAUDE.md` costs about 9 thousand tokens now (the always-on load is 39 thousand characters); in a long run that cost repeats on every call, so the rule cannot be followed as written and the agent follows it only partly. Since the restructure, module rules load by themselves and the hooks enforce the script rules and the nav files, so the rule can name the moments that matter.

**New text** (replaces the first three paragraphs of the block; the last two paragraphs stay word for word):

> ## ⛔ RE-READ THE RULES AT THE START OF EVERY COMMAND, SKILL AND MAJOR PHASE
> Re-`Read` this file and the root `/app/CLAUDE.md` fresh — not from memory of an earlier read — at
> the start of every `/command` or Skill invocation (`/autopilot`, `/code-review`, `/new-task`,
> etc.) and again before each major phase of a long task (implementation, verification,
> documentation, final report). No exceptions at these moments. Re-reading before every single
> tool call is not required: both files are loaded when the session starts, and every re-read costs
> their whole length.
>
> A module rule file in `.claude/rules/` loads by itself when a file it covers is read, written or
> edited, so it is not re-read before every action: re-`Read` it only when it was changed during
> this session — those files get updated mid-session precisely because a run just revealed a gap.
>
> Before the first script run of a session, read `.claude/rules/scripts.md` for the current
> documented behavior, flags and constraints (the hooks of `.claude/settings.json` block a
> `scripts/*.sh` run until it was read), and re-`Read` it whenever it was changed during the
> session, rather than acting on what was true earlier.
>
> Same requirement extends to `.claude/nav/context-loading.md` … *(this paragraph and the one that
> follows it, "A direct `scripts/*.sh` invocation …", stay exactly as they are)*

**Ledger of the requirements of the old block** (each old requirement, where it went):

| # | Old requirement | New place | Strength |
|---:|---|---|---|
| 1 | Before every tool call re-read this entire file, no exceptions | First paragraph: at every command or Skill start and before each major phase, no exceptions at those moments | **Weaker, for the owner to decide**: not before every call |
| 2 | The start of every `/command` or Skill invocation, fresh, not once at the top of a long session | First paragraph, kept | Same |
| 3 | The root `/app/CLAUDE.md` re-read at the same starting point | First paragraph, kept | Same |
| 4 | Every `.claude/rules/<module>.md` the task touches re-read at the start | Second paragraph: loads by itself on a read, write or edit of a covered file (tested), re-read when changed during the session | Replaced by a mechanism; a changed file is still re-read |
| 5 | Before every individual script run re-read the scripts and Playwright rules | Third paragraph: before the first script run of a session (blocked by a hook until read) and after a change | **Weaker, for the owner to decide**: not before every run; the hook makes the first read mechanical |
| 6 | `context-loading.md` and `flows.md` re-read when the task touches `DECISIONS.md`, backlog or a choice of command or skill | Unchanged paragraph | Same |
| 7 | Before dispatching a subagent for `DECISIONS.md` content check the routing table of `context-loading.md` | Unchanged paragraph | Same |
| 8 | A direct `scripts/*.sh` call is a choice point: check `flows.md` before it, every time | Unchanged paragraph | Same |

Strength changes to decide: lines 1 and 5. They match what the autopilot command already does (a fresh read at the start and before each later major phase). Everything that stays keeps its exact strength ("no exceptions", "every single time", "unconditional").

**Other edit with it:** `.claude/commands/autopilot.md` line 30 quotes the old title as "re-read before every action"; it will say that `rules.md` itself asks for a re-read at the start of every command and before each major phase (the rest of that sentence is unchanged).

**Checks planned:** the ledger shows the first three paragraphs and the title as the replaced units and the last two paragraphs unchanged; the requirement-word count of the block is compared old and new; one independent read-only review (a fresh agent given the old block and the new block, asked to list any old requirement without a place in the new text).

**Applied 2026-11-16 as approved (the text above and the `autopilot.md` line).** Ledger: the title and the three first paragraphs of the old block are the only LOST units of this batch, the two last paragraphs are unchanged, the requirement-word units stay at 251, all body lines are covered.

**Independent review (a fresh Sonnet agent, read only): VERDICT ISSUES, three of its four findings valid.**
1. The old requirement 4 (re-read every module rule file the task touches at the start, so the module constraints are fresh before planning) was weakened without being named: auto-loading starts only when a covered file is touched, so the rules of a module the task will cross into are not in context while the plan is made. Valid.
2. The old text named "the scripts and playwright rules files"; the new one names only `rules/scripts.md`. A Playwright run touches no file under `playwright/`, so `playwright.md` would not load, and the hook gate covers only `scripts/*.sh` and requires only `scripts.md` and the nav files. Valid.
3. The sentence on the hooks says the hook blocks a script run "until it was read"; the hook requires three markers (`context-loading.md`, `flows.md`, `scripts.md`), so the sentence is incomplete. Valid.
4. Ambiguities ("major phase" is a list of examples; who decides that a rule file changed): minor; "by anyone" is added to the second paragraph.
Also noted, outside this rule: the gate matches `scripts/<name>.sh` only, not `playwright/run.sh` or `integration-tests/run.sh`, and the markers are per session, so a re-read after a change stays rule-only. Unchanged by design.

**Revised second and third paragraphs, proposed after the review (waiting for the owner; the first paragraph and the last two stay as applied):**

> A module rule file in `.claude/rules/` loads by itself when a file it covers is read, written or
> edited, so it is not re-read before every action. When a task will cross into a module whose
> files are not touched yet, read that module's rule file before planning (it would otherwise load
> only when a covered file is touched). Re-`Read` any rule file that was changed during this
> session, by anyone — those files get updated mid-session precisely because a run just revealed
> a gap.
>
> Before the first script run of a session, read `.claude/rules/scripts.md` for the current
> documented behavior, flags and constraints, and `.claude/rules/playwright.md` before a Playwright
> run (the hooks of `.claude/settings.json` block a `scripts/*.sh` run until `scripts.md` and the
> two nav files named below were read), and re-`Read` them whenever they were changed during the
> session, rather than acting on what was true earlier.

### B9 applied (2026-11-16): the re-read rule, in its final text

Applied: the text approved by the owner, then the revised second and third paragraphs after the first review (approved by the owner: "yes, apply"), then two clarifications after the second review (see below). The title is now "RE-READ THE RULES AT THE START OF EVERY COMMAND, SKILL AND MAJOR PHASE"; the two last paragraphs (nav files, the script choice point) are unchanged word for word; `.claude/commands/autopilot.md` quotes the new meaning. Ledger at the end: the title and three paragraphs of the old block are the only replaced units of this batch, 251 requirement-word units before and after, all 2,793 body lines covered.

**Second independent review (a fresh Sonnet agent, read only): VERDICT ISSUES, minor.** It confirmed that the three defects of the first review are fixed (the module rules before planning, the Playwright file, the hook sentence) and that the facts of the block are true (the import, the load triggers, the hook behaviour, the paths). Its four remaining points and what was done:
1. The requirement to re-read module rule files fresh at every command start is gone for a file that loaded earlier in the session (a rule file loads once per session). This is the owner's decision D1 ("no re-read for path-scoped text"), recorded here as the third deliberate weakening together with the two named in the proposal; a changed rule file is still re-read.
2. "When a task will cross into a module" depends on foresight: the text now says "will cross, or turns out to cross" (applied).
3. "At that same starting point" in the unchanged nav paragraph has two referents (command start, major phase); no contradiction, the paragraph is kept word for word by design, and the new third paragraph already says the hook requires both nav files with `scripts.md` before a script run.
4. The hook covers `scripts/*.sh` only, not `playwright/run.sh` or `integration-tests/run.sh`: the text now says "the Playwright file is not hook-enforced" (applied).
A third review round was not run; the two applied edits are clarifications that change the strength of no requirement.

### B10 verification in a fresh session (2026-11-16)

Measured in the new session, without a prior read of the files named:
- **Path-scoped rules on a read:** the first read of the task file loaded `comments-and-docs.md` and `ai-instructions.md`; a read of `marketplace-app/pom.xml` loaded `marketplace-app.md`; a read of `UserPreferencesService.java` loaded `java-class-patterns.md` and `user-spring-boot-starter.md`. The dot-prefixed and bare-name globs of `ai-instructions.md` are confirmed in a fresh session too.
- **Script gate (open check of B4):** the first background run of a script check in the new session was blocked by the hook ("Read .claude/nav/context-loading.md, .claude/nav/flows.md and .claude/rules/scripts.md first"); after those three reads the same command ran in the background and finished with exit 0.
- **Agent probe:** a `general-purpose` agent on Haiku, asked without reading any file, answered all three questions correctly from what it was given at start: the version-control write only on the user's explicit request with the staged diff reviewed first; the two-layer plan, a literal question and a literal yes before any file change; one-line comments with no ticket number.
- **Project checks, all exit 0:** `check-flows-completeness.sh`, `check-hardcoded-counts.sh` (18 modules), `check-module-lists.sh`, `generate-adr-index.sh` (293 entries), `check-architecture-model-freshness.sh` (up to date); `check-rule-path-globs.sh` was run in B5 to B8 (accepted `bat-files.md` match).
- **Always-on load:** 39,304 characters (about 9,800 tokens) against 68,744 (about 17,200) at the start, minus 43 percent, counted from the files.
- **Observed side effect of the B2 gate:** a Bash command whose text only contains the word for the version-control tool together with the word for the write is blocked even when it does not run one (it blocked a note-writing command here). Known from B2; writing such text with the Edit tool avoids it.
- **Owner's `/context` in the fresh session (after B9):** memory files 12.8k tokens in total: `CLAUDE.md` 4.7k, `.claude/rules.md` 7.9k, `MEMORY.md` 323; skills 7.1k, custom agents 1.1k. No path-scoped rule file is listed among the memory files, so none loads at launch; `rules/README.md` is gone from the list. The character-based estimate of the same set was about 9.8k tokens; the real tokenizer count is higher (12.8k), so the real always-on instruction load is 12.8k tokens. There is no measured `/context` from before the restructure, only the character estimate of about 17.2k tokens (68.7k characters), so the cut is stated in characters (43 percent), not in measured tokens.
- **Not checked in this run:** the write triggers of `bat-files.md` and `backlog-tasks.md` in the fresh session (the second loaded on the write of this very note; B6 and B8 checked them earlier), and the owner check of B2 (the word alone arms nothing; the owner's phrase works with the one gate).

### Fix phase before closing (2026-11-16, requested by the owner; plan waiting for approval)

Root causes found by reading:
1. `.claude/nav/README.md` line 42 links `docs/architecture/architecture-map.html` relative to `.claude/nav/`; the file is two levels up. Fix: `../../docs/architecture/architecture-map.html`.
2. `check-rule-path-globs.sh` reads only a single glob per rule file. Its `sed` does not match a list of several globs, leaves the whole `paths: [...]` line as the glob, and `grep -E` fails with "Unmatched [". It also treats a glob that starts with `**/` (meant to match anywhere, such as `**/*.bat`) as a directory prefix and reports it. Fix: read every quoted glob of the list; check only globs of the form `<dir>/**` that do not start with `**/`; skip file names and `**/` patterns.
3. The commit gate in `.claude/settings.json` tests two separate words (`git` anywhere, `commit` or `push` anywhere), so any note or script text that has both words is blocked. Fix: the gate fires only when `git` is a command word directly followed by `commit` or `push` (an optional `-C <dir>` or `-c <k=v>` in between), where `git` starts the command or follows `;`, `&`, `|`, `(`, a backtick, a quote or a literal `\n`. Tested on synthetic inputs before it is written; takes effect in a new session.
4. The old note in a completed task about hooks not reloading mid-session is accurate and is history: it is not edited. The confirmed fact (hook definitions are read once at session start; verify a hook change in a fresh session) gets one line in `.claude/rules/ai-instructions.md`.

**Applied 2026-11-16 (approved by the owner):**
1. The link in `.claude/nav/README.md` now points two levels up; the link check of that file finds nothing broken.
2. `check-rule-path-globs.sh` reads every glob of a list, checks only `<dir>/**` globs and skips `**/…` patterns; no "Unmatched" line any more, 26 rule files checked, 11 with the accepted directory-name matches (the earlier 13 included the two false reports of multi-glob and `**/` rules). Applied by a Haiku agent (68,126 tokens), result checked against the real file and by two script runs.
3. The commit gate in `.claude/settings.json` now fires on `git` followed by `commit` or `push` (optional `-C`, `-c` or `--option` between), with `git` after the start, `;`, `&`, `|`, `(`, a backtick, a quote, a space or a literal `\n`. Tested on 15 synthetic inputs before it was written (8 must block, 7 must pass): 0 failures; the file stays valid JSON and the diff is one line. It takes effect only in a new session, so the live check stays with the owner in the next session (a note containing both words passes; "git commit" still asks for the owner's phrase).
4. One section added to `.claude/rules/ai-instructions.md`: a hook change takes effect in a new session and is verified in one. The completed task with the older note is not edited.
Checks after: the architecture model regenerated and its freshness check passes, `check-flows-completeness.sh` passes. The ledger tool was not re-run (the change to the rule files is one added section; the tool file is no longer in the scratchpad, its source is in the B0 section of this task).

### Closing plan (2026-11-16, waiting for the owner's approval)

1. Fill `## Operational notes` from real data only: `token_cost_review` = the two review agents of B9 (69,711 + 77,563 = 147,274); `token_cost_verification` = the fresh-session probe agent of B10 (45,266); `adrs_referenced: none` (this task created and followed no ADR); every other key stays `n/a` (no code review ran, no Haiku decomposition). `### Agent calls` lists those three agents; agents of earlier context windows are not in this block because their usage was not recorded in the notes at the time. No `### Commands used` (none of the project commands ran on this work), no `### Script/command runs` with invented durations.
2. Move the file to `backlog/completed/tasks/` and fix any relative link in it that the deeper path breaks (link check on the moved file).
3. `backlog/BACKLOG.md`: remove the three rows of improvement-265 (Priority order table, the heading list of the Top group, the still-open table); fix the stale pointer of its Maintenance rules ("`.claude/rules.md` Task Lifecycle" now lives in `.claude/rules/backlog-tasks.md`).
4. `backlog/completed/BACKLOG-ARCHIVE.md`: one `✅ Done (2026-11-16)` line after the improvement-263 entry.
5. No ADR `Applied` increment (no referenced ADR); regenerate the architecture model and run its freshness check (the generated files mention the task).
6. `git add -A`; no version-control write until the owner says so.

## Related

- [improvement-248](../../tasks/improvement-248-ai-instructions-tighten-and-doc-sync-remaining.md): holds tighten goals for the same files; not used (owner decision of 2026-11-15).
- The `/tighten-ai` command and the research kept under `backlog/research/tighten-ai-rules/`.
- The decision record that split module guidance into path-scoped rule files (`.claude`), found through `.claude/nav/adr-index.md`; not re-opened.

## Operational notes
- token_cost_review: 147274
- token_cost_research: n/a
- token_cost_verification: 45266
- review_signal_ratio: n/a
- context_loading_task_type: n/a
- context_loading_consulted: n/a
- context_loading_matched: n/a
- flows_situation: n/a
- flows_chosen: n/a
- flows_matched: n/a
- haiku_decomposition_used: n/a
- haiku_decomposition_dispatch_count: n/a
- haiku_decomposition_rework_needed: n/a
- adrs_referenced: none

### Agent calls
- independent review of the re-read rule, first round | subagent_type=general-purpose | tokens=69711 | tool_uses=5 | duration_s=32 | mode=background | batch=solo
- independent review of the re-read rule, second round | subagent_type=general-purpose | tokens=77563 | tool_uses=5 | duration_s=53 | mode=background | batch=solo
- subagent rule-coverage probe in the fresh session | subagent_type=general-purpose | tokens=45266 | tool_uses=1 | duration_s=16 | mode=background | batch=solo
- two exact fixes of the fix phase (nav link, glob checker) | subagent_type=general-purpose | tokens=68126 | tool_uses=6 | duration_s=41 | mode=background | batch=solo
