# `.claude/` — Architectural Decisions

## ADR-011: No hook stages files

**Status:** Accepted

**Applied:** 1

**Context:** `git add` after a file change relies on memory, which suggests running it from a hook.

**Decision:** No hook stages files. Staging stays the agent's own step, which can tell a deliberate temporary
break from a finished change.

**Consequences:** A forgotten `git add` shows in `git status` before a commit.

**Rejected alternatives:** A PostToolUse hook running `git add`: a deliberate temporary break would be staged,
and then restored as if it were the good state.

---

## ADR-010: The approval gate opens only on a reply made of known words, and Bash commands are read by their form

**Status:** Accepted

**Changed:** 2027-01-01

**Verified:** 2027-01-01

**Applied:** 1

**Context:** The hook that skips a second approval prompt opened on any message that began with an approval word,
so "yes, but explain first" opened it. A file changed through Bash never reached the gate.

**Decision:**
- A reply opens the gate when it starts with an approval word or with "do it" / "go ahead", has no question mark,
  and holds nothing else than approval words, joiners, action verbs of a closed list and words that name the work:
  object words of a closed list, step numbers, command names and code names. Such words follow only "do it" /
  "go ahead" or a verb listed as carrying proposed work out (run, write, continue), never the opening word itself
  and never another verb (rewrite, fix, add, delete, merge). A verb added later carries none until it is listed.
- A Bash command is read by its form (command position, redirects, write calls of inline code). A command
  recognised as writing into a marker folder is denied, as are `Write`, `Edit` and `NotebookEdit` naming a file
  there. Without an approval, a recognised write outside `/tmp` and `/dev` asks, and so does a project script run;
  with one the script run is allowed, which skips the permission prompt for the whole command line (deny and ask
  rules still apply).
- The block of raw `docker build|run` and Maven build goals, and the gate that wants the script rules read before a
  project script, use the same reading of a command.

**Consequences:** While the guard fails, its call asks the owner and these two denials do not apply. A reply that is not recognised costs a click per action. A new way of saying yes is added to the
word lists and to the samples of `test-hooks.py`. A write the guard does not recognise runs without its question,
and it does not see inside a script file or a started program: it is a reminder, not a security boundary. Claude
Code also runs the reply hook on turns it starts itself (an agent report, another session's message, a scheduled
prompt), and no field of the event names that origin: such a turn closes an open gate, and one whose text passes
the check would open it. Checked (2026-12-29), live and in past transcripts: a yes opens the gate and `так, але …`
closes it, the questions appear in auto permission mode too, and an agent report and a message typed while Claude is
working both run the reply hook. So does a scheduled prompt.

**Rejected alternatives:** Up to three free words after a verb, doubt words excluded ("yes, let's do another
variant" passed). Comparing the working tree around every command (`git status` takes about 8 seconds on this
Windows drive mount).

**History:**
- 2027-01-01: the raw-tool block and the reading gate were two text matches of their own in `settings.json`; now they
  are the guard's; reason: three readings of one command disagreed.

---

## ADR-009: The tables of the commands and scripts READMEs are written by scripts

**Status:** Accepted

**Changed:** 2026-12-31

**Verified:** 2026-12-31

**Applied:** 1

**Context:** The tables of `.claude/commands/README.md` were kept by hand: a row per command with a description its own file already held, and use counts added at every task closing, which had drifted from the task files. The owner wants the tables visible in the file and filled from their sources.

**Decision:** `.claude/nav/scripts/generate-command-tables.sh` writes both tables. A project command's row comes from its own file (`description` or first paragraph, `metadata.good_for`, `metadata.not_good_for`); counts come from the `Commands used` blocks of closed tasks. The text of a command with no file in the folder stays in the README, its only source. The script runs on the host; the CI `docs` stage only runs it with `--check`, after the architecture map is generated. `.claude/nav/scripts/generate-entry-point-table.sh` writes the entry-point table of `scripts/README.md` from the `Description` header of each script and of the script it delegates to; the first sentence is the row's text. It runs in the same places, except at task closing. A table of entry points is written from headers, although a table of classes is not (ADR-008): a newcomer looks for a script on the GitHub page of `scripts/`, where no command can be run.

**Consequences:**
- A README that no longer matches its sources fails the CI `docs` stage.
- A script without a summary sentence of at most 100 characters stops it, and with it `architecture-doc.sh` before the map is built.
- A command file without `good_for` or `not_good_for` stops the script, and with it `architecture-doc.sh` before the map is built.
- A count line without both numbers stops the script with its file and line, and a mistyped name shows as a row of its own until it is fixed. A block under another heading, or never written, still counts as zero without a message.

**Rejected alternatives:**
- Printing the table on demand: the table would not be visible in the file; a stale generated table is caught by the CI check.
- Writing it from the architecture map generator and copying it back, as the ADR index is (ADR-013 in `scripts/ci`, which dropped a drift check for that): a partly hand-written README copied back from a container would overwrite hand edits, so the stage checks it.

**History:**
- 2026-12-31: was the two command tables only; now also the entry-point table; reason: it was a hand copy of what the script headers hold

---

## ADR-008: A module's classes are not listed by hand; each class comment says what it does

**Status:** Accepted

**Changed:** 2026-12-30

**Applied:** 1

**Context:** The rules file and the README of `marketplace-orchestrator` listed its classes by hand, each with a description. Every new class needed a second entry; classes went missing and a description contradicted the code, while each class already said what it does in its own comment. The READMEs of `integration-tests` and `query-lib` kept such lists too. Some starter rules files point to the architecture map instead of a list, but its module entry names only services, entities and contracts, not every type.

**Decision:** No module's rules file keeps a hand-written list of its classes, and neither do the READMEs of `marketplace-orchestrator`, `integration-tests`, `query-lib`, `platform-commons`, `marketplace-app` and `html-sanitizer-lib`: what a class does is its class comment. No script prints such a list either: a reader or an agent searches the sources. The rules files of the `advertisement`, `attachment`, `audit` and `user` starters point to the architecture map instead. The rules file keeps what spans several classes: constraints and patterns.

**Consequences:** Finding every type of a module, or who implements an interface, is a search of the sources.

**Rejected alternatives:** A hook that adds the listing whenever a module file is read (loads it on every touch). A listing file of its own generated into the repository (stale between runs). Class tables written into a README by a script from the class comments (a second copy of each comment). A script that prints the list on demand (the owner does not need it).

**History:**
- 2026-12-30: was only `marketplace-orchestrator` without a hand-written class list; now also the READMEs of `integration-tests` and `query-lib`, and the script lists test sources; reason: the `integration-tests` tables fell behind the code.
- 2026-12-30: was rules files of modules other than `marketplace-orchestrator` still listing classes by hand; now no rules file does; reason: each such list was a second copy of the class comments.
- 2026-12-30: was the type lists of the `platform-commons`, `marketplace-app` and `html-sanitizer-lib` READMEs still written by hand; now they point to the script; reason: the `platform-commons` one fell behind the code.
- 2026-12-30: was the files pointed to `list-classes.sh`; now the script and the pointers are gone; reason: the owner does not need the command.

---

## ADR-007: A plan review runs only on the owner's request, with a work table of evidence that the author spot-checks

**Status:** Accepted

**Changed:** 2027-01-01

**Applied:** 1

**Context:** A plan is shown to the owner with one question before anything is executed. The owner wants an independent check of a plan against the project rules, the decision records and best practices, run when the owner asks and not on every plan. The first version of the reviewing agent did not read the decision index or the best-practices file and searched no web source, yet reported a clean review, and a "not found" finding once rested on a truncated search. A first design also let the dispatch of the agent through the approval gate with a hook that matched text over the whole tool input, so any call containing that text passed.

**Decision:**
1. The author shows the plan and asks whether the owner approves it. A review runs only when the owner asks for it, in words or with `/review-plan`, as often as the owner asks. The owner's request is the approval of the dispatch; no hook exempts it from the approval gate.
2. The reviewing agent gets the request and the plan only, never the author's conclusions, and edits nothing. It runs six mandatory checks: rules, decision precedent (the decision index), best practices (the project file and at least one fetched web source), completeness, side effects and claims.
3. Its report opens with a work table with evidence for each check. A check without evidence is reported as not done and counts as not covered. A claim that something is not found counts only after a search that was not truncated.
4. The author spot-checks the quoted lines, shows the table, and sends the agent back for any mandatory check that is not done or whose evidence does not hold. Then the author shows the findings with the checks of the plan, the corrected plan and one question. A changed plan is reviewed again only when the owner asks.

**Consequences:** Each requested review costs one agent run, plus a second run when the agent is sent back. The harness may ask for permission once per dispatch, because a request for a review does not set the approval marker.

**Rejected alternatives:** A review of every plan without being asked (cost on plans nobody doubts). A hook exception that lets the dispatch through without a prompt (not needed once the owner's request is the approval; the text match over the tool input let any call carrying the phrase through; and a hook change is only proved in a new session). Accepting the agent's summary without its evidence (the first version reported clean reviews with checks skipped).

**History:**
- 2027-01-01: was findings shown in the checks table; now shown with the checks of the plan; reason: the owner wants
  each check under the plan item it concerns, so there is no separate checks table.

---

## ADR-006: Decision records are edited in place with a dated History; one rules file holds the policy

**Status:** Accepted

**Applied:** 1

**Context:** Two commands disagreed about changing an old decision record: one forbade appending an `Update` section, the other let a stale record be annotated, and a documentation sweep followed the second and layered dozens of notes over old text. Dates existed only in ad hoc forms (a suffix in `Status`, `Update (date)`, the optional `Verified`). A reader had to read the old text and every note after it to learn what is true today.

**Decision:** A record is edited in place to the current truth. A drifted name, path, version or count is fixed in the main text and `Verified` is stamped. A change of what is decided rewrites the main text, sets `Changed` and appends a dated `History` line (old, new, a reason only when the record, the code or a commit states it). A new record exists only for a genuinely new decision; a record another one takes over is marked `Superseded by ADR-NNN (module)`; a record nobody needs is removed only in an approved review and its number is never reused. The whole policy lives in one path-scoped rules file; the commands keep only their procedures and point to it.

**Rejected alternatives:** layering `Update` notes under the old text (the state that prompted this); a new record for every change (multiplies records and leaves the old ones wrong); a `Changed` column in the generated index (no consumer needs it yet; the entry itself carries the date).

---

## ADR-005: `/reduce-code` reuses `deep-review-orchestrator` with a selectable lens instead of its own review pipeline

**Status:** Accepted

**Verified:** 2026-12-28

**Applied:** 1

**Context:** Nothing in the project looks for code that need not be maintained, measures what removing it would save, or keeps the results between sessions. `/deep-review` finds design problems and verifies each one, but it never edits code, does not measure and only prepares an entry per finding for the standing list of deferred findings. The built-in `simplify` skill and `/code-review --fix` look only at the latest diff and apply fixes at once, with no ranking, no measurement and no approval per batch. Removable code found so far sits in the deferred-findings collection without an estimate of what each entry would save.

**Decision:** One command, `/reduce-code` (a command file with its helper script in the folder of the same name), with four modes chosen by its first argument: discover (read-only), report, apply and verify. Discovery adds one read-only lens, `code-reduction-reviewer`, that estimates the saving of each finding and lists the ideas it rejected; it runs through `deep-review-orchestrator`, which gets three optional prompt inputs (`lenses:`, `exclude:`, `output: json`) and a `path <dir>` scope, so the orchestrator's Haiku verification, cross-file pass and backlog cross-check are reused unchanged and `/deep-review` behaves as before when no option is given. Findings, rejected ideas and the log of what each run inspected live in one standing backlog inventory. Measuring a batch and checking its hard rules (nothing under `marketplace-orchestrator/`, no new dependency, no reflection) is done by a plain script without a model call; applying a batch uses the Approval Rule, the per-unit Haiku dispatch of `/autopilot` and the smallest tests first, and stops after every batch. The command carries `disable-model-invocation: true` so only the user starts it.

**Rejected alternatives:** A separate review pipeline for `/reduce-code` (duplicates the verification, the cross-file pass and the backlog check the orchestrator already has). A mode of `/deep-review` (mixes a read-only design review with a measure-and-apply workflow, and `/deep-review` is meant to stay a thin wrapper). Extending the DRY, KISS and YAGNI lens (that lens gives a design verdict, while this work needs estimates and a different output). OpenRewrite as a standing part (Lombok is already used in about 176 files, so the yield is small, and it ties the command to the build; kept as a possible one-off experiment). SonarQube duplication data as a starting point (a Java duplicate is counted only from 10 repeated statements, and it needs one more toolset of the Sonar agent). PMD CPD (the same coarse token-based duplication, plus a new tool).

---

## ADR-003: `/autopilot` step 2 and `/sync-docs` diff-mode apply the standing per-unit Haiku-dispatch rule, with rework-rate metrics to validate it

**Status:** Accepted

**Verified:** 2026-11-15

**Context:** `/deep-review`'s step-4 verification and `/sync-docs --full-audit`'s Step A3 research
agents already dispatch on `model: "haiku"`, but neither `/autopilot`'s own implementation phase
(step 2) nor `/sync-docs`'s default diff-mode had any Haiku-dispatch guidance at all — step 2
always implements directly on the inherited model, and diff-mode's Javadoc/pom.xml/infra-header
checks (the same mechanical per-file shape full-audit's Step A3 already proved cheap to
parallelize) were never split out. An earlier draft of this decision gated both behind an invented
numeric threshold (3+ independent units for autopilot, 8+ files for sync-docs) — re-checking
against this project's own standing "Well-specified mechanical implementation work defaults to a
Haiku-model agent" rule (`.claude/rules.md`) found that rule carries no count or size threshold at
all: it applies per-unit, to even a single fully-specified change, as soon as the exact before/after
is known with no open judgment call. The invented thresholds contradicted that existing rule rather
than extending it, so they were dropped before this ADR was finalized. No real operational data
existed yet either way for the general case (checked `backlog/completed/tasks/` for prior
`## Operational notes` blocks from autopilot runs — none exist, the convention is too new) —
settling the threshold question with real evidence, rather than an invented number, is exactly
what this decision's own new metrics (below) are for.

**Decision:**
1. `/autopilot` step 2 applies the standing Haiku-dispatch rule to each unit of step 1's plan
   individually, with no count or size gate: if a given file-level fix's exact before/after is
   already known with no open judgment call, it's dispatched to Haiku — true even for a single
   such unit. When multiple exist, group dispatches by file/module (same-file fusion, mirroring
   `deep-review-orchestrator`'s step 4) as a batching optimization, never as a precondition for
   using Haiku at all. A single cohesive design requiring continuous judgment across files (the
   common single-feature `/autopilot` case) is still implemented directly — that case was never
   Haiku-eligible under the standing rule either, threshold or not.
2. `/sync-docs` diff-mode applies the same per-file dispatch, no file-count gate — mirrors Full
   Audit Mode's own Step A3, which likewise never gated its own Haiku dispatch on volume.
3. Three new fields added to the standing `## Operational notes` block (defined in `.claude/rules/backlog-tasks.md`) —
   `haiku_decomposition_used`, `haiku_decomposition_dispatch_count`,
   `haiku_decomposition_rework_needed` — so real evidence accumulates over time on whether
   per-unit dispatch (no threshold) is actually safe in practice (a high rework rate would be
   evidence *for* reintroducing a real, data-backed threshold) rather than relying on intuition or
   an invented number. Aggregated by `/sync-docs --full-audit`'s existing Step A5, same as
   `review_signal_ratio`.

**Rejected alternatives:** An invented numeric threshold (3+ units / 8+ files) gating whether Haiku
gets used at all — rejected because it contradicted the existing standing Haiku-dispatch rule's
own, already-settled criterion (fully specified → Haiku, no threshold), and because no real data
justified picking those specific numbers over any other. If a real threshold turns out to be
warranted, this decision's own new metrics are what should justify it later — not another guess.

## ADR-004: Per-task ADR usage tracking, counted in each ADR's own `**Applied:**` line

**Status:** Accepted

**Changed:** 2026-12-31

**Verified:** 2026-12-31

**Applied:** 2

**Context:** `.claude/nav/adr-index.md` already tracks each ADR's existence, module, status, and
an opportunistically-stamped `Verified:` date — but nothing tracked whether an ADR is actually
*used* in real work. Without that it is impossible to tell which ADRs are load-bearing (worth
keeping precise and current) from ones nobody has applied since they were written. The first
attempt tallied a free-form `adrs_referenced:` field from every task file at generation time; it
never produced a non-zero count, because the `## Operational notes` block was written once, at
task end, from memory, and a blank field read the same as an unused ADR.

**Decision:**
1. The `## Operational notes` block (`.claude/rules/backlog-tasks.md`) exists from the moment a task is created
   and is updated during the work. Its `adrs_referenced: <ADR-NNN (module), ... or none>` line lists
   every ADR that actually shaped a decision in that task (merely reading one does not count), in
   the exact key shape `adr-index.md`'s first column uses. A record the task itself creates is followed
   by the word `new`.
2. The counter lives in the ADR: an optional `**Applied:** N` line after `**Status:**`.
   `/record-decision` writes `**Applied:** 1` into a new ADR (its creating task is the first to
   apply it). Whoever closes a task adds 1 to the `**Applied:**` of every ADR in its
   `adrs_referenced`, except one marked `new`; where the line is absent it is added as
   `**Applied:** 1`. One count per task, however often the ADR is cited. Nothing else writes or raises
   the number.
3. `generate-adr-index.sh` only collects `**Applied:**` into the index's `Applied` column — blank
   when the line is absent, never 0 — and the architecture-map generator shows the same value, so
   the map fills in gradually and truthfully. Tasks closed before this decision are not backfilled.

**Rejected alternatives:** Tallying `adrs_referenced` across task files inside
`generate-adr-index.sh` — depends on a free-form field being filled in correctly, and a typo
silently counts as zero. Counting by script from the task files also misses a record created outside
any task. A separate usage log or second index file — a second source of truth next to the existing
index.

**History:**
- 2026-12-31: was the close skipping the records the task created, which had to be recalled; now the list marks them `new` and nothing else writes the number; reason: three records counted one task twice.

## ADR-002: Formalize `/deep-review`'s reasoning layer as real, isolated `.claude/agents/*.md` subagents

**Status:** Accepted

**Changed:** 2026-12-28

**Verified:** 2026-12-28

**Context:** A much larger "Hybrid Agentic Review Factory" proposal (a mechanical
Semgrep/ArchUnit/SonarQube-MCP detection layer feeding a 4-lens reasoning layer) was investigated
and the mechanical layer rejected outright — two of its proposed rules directly contradicted this
project's own documented architecture. The narrowest surviving candidate — formalizing
`.claude/skills/deep-review/references/diff-mode.md`'s already-working 4-lens parallel-review
pattern as real, named `.claude/agents/review/*.md` files instead of inline prompt text — was picked up
as this decision.

**Decision:**
1. Built `deep-review-orchestrator` as a self-contained coordinator subagent (no dependency on any
   skill) with selectable scopes, from the current uncommitted changes to the whole repo (listed in
   the agent's own input table). It dispatches specialized reviewer lenses, verifies every candidate
   independently, and returns a structured result — never runs inline in the main conversation,
   keeping review reasoning and full-file reads out of that context entirely.
2. Three reviewer lenses run by default: `solid-reviewer` (SRP/ISP/DIP/LSP),
   `dry-kiss-yagni-reviewer` (DRY/KISS/YAGNI merged into one lens, not split further — DRY and
   YAGNI pull in opposite directions, so one lens weighing both in a single judgment avoids two
   lenses producing contradictory findings on the same code) and `precedent-reviewer` (this
   project's own rules and recorded decisions). A further lens runs only when the dispatch names it.
   `security-boundary-reviewer` and
   `data-integrity-reviewer` were drafted, then deleted before use — their real concerns turned out
   to be better covered elsewhere: a targeted `ArchitectureRulesTest` rule for the security case,
   fault-injection integration tests for the data-integrity case, both cheaper and more reliable
   than an LLM guessing at
   diff-review time for already-identified risk classes.
3. Inter-agent data format is structured JSON (`{"findings": [...]}`, content fields like `claim`/
   `failure_scenario` separated from metadata fields like `file`/`line`/`confidence`), not free
   text — verified against independent, non-project sources (real production agent protocols —
   Google A2A, MCP, IBM/BeeAI ACP — all use structured JSON for agent-to-agent messages) before
   adopting it, not taken on a single source's word alone.
4. Verification, cross-file integration, and confidence-routing are three distinct steps, not one:
   candidates are grouped by file and each group gets a fresh, independent verification subagent
   (no prior reasoning context, confirms against the real current file); a second pass then checks all survivors together for
   cross-file contradictions (guards against the "attention dilution" failure mode a single bulk
   pass suffers); a third step routes by confidence (`high` → automatic path, `medium`/`low` →
   listed as a self-contained human-review item, never auto-filed) since raw self-reported
   confidence is not reliable enough to drive an automated decision on its own.
5. `ReportFindings` (a real tool, but main-thread-only — confirmed against Claude Code's own docs,
   always filtered from a subagent's tool list regardless of `tools:` frontmatter) and adding an
   entry to the standing list of deferred review findings (an action the standing Approval Rule
   requires a human to approve first) are both handled the same way: the orchestrator prepares the
   exact payload or entry and returns it in its result; the dispatcher is responsible for calling
   `ReportFindings` and for presenting the prepared entry to the user before appending it. The
   orchestrator has no `Write` tool at all.
6. `.claude/skills/deep-review/` (the old `SKILL.md`/`diff-mode.md`/`full-mode.md`) was deleted
   entirely, not left alongside the new agents — a live test run showed the orchestrator falling
   back to the old skill's stale logic (diff-only scope instead of a real file-set module sweep)
   despite explicit instructions not to depend on it; deleting the skill was the fix, since a
   subagent can see the full skill listing by default and nothing short of the file's absence
   reliably prevented the fallback.

**Rejected alternatives:**
- Keep all 4 originally-scoped lenses (`security-boundary-reviewer`, `data-integrity-reviewer`
  included) — rejected once each was checked against what actually catches its concern: a
  mechanical `ArchitectureRulesTest` rule and dedicated integration tests both outperform an LLM
  lens for an already-identified risk pattern in already-existing code; an LLM lens still earns its
  keep for genuinely new code no test covers yet, which neither deleted lens's concern class was.
- Split `dry-reviewer`/`kiss-reviewer`/`yagni-reviewer` into three separate lenses — rejected: DRY
  and YAGNI are in direct tension by design, and two independent lenses would produce contradictory
  findings on the same duplication instead of one coherent judgment.
- Have the orchestrator write the backlog entry directly (it originally had `Write` in
  `tools:`) — rejected once traced through: an isolated subagent silently creating tracked backlog
  entries bypasses the Approval Rule with no human ever in the loop before the entry lands.
- Keep `.claude/skills/deep-review/` alongside the new agents "just in case" — rejected after a
  live run demonstrated it actively causing incorrect behavior (the orchestrator falling back to
  its stale logic), not just sitting inert.
- A new task file per finding: it scatters oversized findings across many one-off files instead of
  one list that can be triaged.

**History:**
- 2026-12-28: was two reviewer lenses, one verifier per candidate and a new `backlog/tasks/*.md`
  file prepared per finding; now three default lenses (`precedent-reviewer` added), one verifier per
  file group and an entry prepared for the standing list of deferred findings; reason for the last: a
  task file per finding scatters oversized findings instead of keeping one list to triage.


## ADR-001: Split module-specific AI guidance into path-scoped `.claude/rules/*.md`; deduplicate memory against canonical rules

**Status:** Accepted

**Changed:** 2027-01-01

**Context:** Root `CLAUDE.md`'s `@import` mechanism loads every `@`-imported file
(`.claude/rules.md` plus 13 module `CLAUDE.md` files) unconditionally into every session's
context regardless of which module the task actually touches — confirmed directly, not assumed:
this session's own opening context contained all of it before any module-specific work started,
measuring ~2293 lines / ~155KB baseline every session. Separately, the auto-memory system
(`/root/.claude/projects/-app/memory/`) had accumulated real, demonstrated duplication against
these same canonical files — of 55 memory files, roughly a third restated a rule already present
near-verbatim in `.claude/rules.md`/`CLAUDE.md`, several with stale or actively contradictory
detail.

**Decision:**
1. Investigated Claude Code's `.claude/rules/*.md` + `paths:` frontmatter mechanism directly, not
   from documentation alone — confirmed live with a real probe rule + matching file that the
   mechanism works, that a subagent (`Agent` tool call) inherits the same eager-loaded content the
   main thread gets, and that a `paths:` glob is not anchored to the repo root (it matches any
   path containing that segment, not only a path starting with it).
2. Moved all 13 module `CLAUDE.md` files to `.claude/rules/<module>.md`, each carrying its own
   `paths: ["<module>/**"]` glob. Three of them (`platform-commons`, `scripts`, `playwright`) are
   also read by literal path inside `docs/architecture/scripts/generate-architecture-model.sh`
   (arch-embed markers, Scripts/Playwright card descriptions) — fixed in the same change, verified
   via a full regeneration + a node-by-node description diff against the last real run showing
   zero unintended differences.
3. Root `CLAUDE.md` keeps no list of modules or rule files: the root `pom.xml` lists the modules,
   each module's `pom.xml` header says what it is, and its rule file loads by path.
4. Rules with no natural file-path trigger (the Approval Rule, the commit-permission rule, the
   re-read-before-action rule, and a further set of investigation/review-discipline rules migrated
   from memory) stay in the eager `.claude/rules.md` — a path-scoped file would silently not load
   for a decision that never touches a matching file, an empirically confirmed real risk, not a
   hypothetical one. The form of the plan and what counts as approval live in
   `.claude/rules/plan-approval.md`, which has no `paths:` line and so loads in every session too.
5. Memory deduplicated in parallel: 55 → 16 files. Each file individually classified (duplicate /
   partial-nuance / unique / stale) against the full canonical text and disposed of accordingly
   (deleted, migrated with nuance preserved, rewritten, or kept as genuinely personal/session-
   scoped) — no bulk assumption.

**Rejected alternatives:**
- Do nothing (status quo) — real duplication/staleness was demonstrated, not just suspected, once
  actually audited file-by-file.
- Move all guidance, including path-independent behavioral rules, into path-scoped files —
  rejected: the empirical glob test showed a rule with no natural file trigger would silently stop
  loading when it mattered.
- Migrate the stale `private/claude/memory/` mirror instead of the real, live memory path —
  rejected: that mirror is gitignored/untracked and unrelated to what the harness actually loads.

**History:**
- 2026-12-30: was a one-line-per-module pointer in `CLAUDE.md`; now none; reason: the list was kept by hand and the
  owner does not need it.
- 2027-01-01: was the whole Approval Rule in `.claude/rules.md`; now the requirement stays there and the plan form
  and what counts as approval are in `.claude/rules/plan-approval.md`; reason: the owner wants the form apart, an
  empty form first and the filling rules under it.
