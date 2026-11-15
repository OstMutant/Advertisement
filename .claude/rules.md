## ⛔ RE-READ ALL RULES BEFORE EVERY ACTION
Before executing any tool call — re-read this entire file. No exceptions. This explicitly includes
the start of every `/command` or Skill invocation (`/autopilot`, `/code-review`, `/new-task`, etc.)
— re-`Read` this file fresh at that point, not just once at the top of a long session.

Not rules.md alone: re-`Read` the root `/app/CLAUDE.md` plus every `.claude/rules/<module>.md` the task
actually touches (e.g. the marketplace-app rules file for UI work, the platform-commons rules file for
SPI work) at that same starting point, so the full picture — conventions and module-specific
constraints together — is fresh before any implementation begins, not assembled piecemeal from
memory partway through.

Same discipline before **every individual script run**, not only once per command/skill
invocation: before `deploy-and-run.sh`/`playwright.sh`/`build-and-test.sh` etc., re-Read
the relevant `.claude/rules/<module>.md` (the scripts and playwright rules files) for that script's current
documented behavior/flags/constraints rather than acting on what was true earlier in the same
session — those files get updated mid-session precisely because a run just revealed a gap.

Same requirement extends to `.claude/nav/context-loading.md` (what to read, by task type) and
`.claude/nav/flows.md` (which command/skill handles it) whenever the task touches `DECISIONS.md`,
backlog, or a choice between multiple possible commands/skills — re-`Read` both at that same
starting point, not from memory of what they said earlier in the session. Before dispatching any
subagent to read or classify `DECISIONS.md` content, check `context-loading.md`'s own routing
table first — it may already name a specific command/skill/agent (e.g. the `deep-review-orchestrator`
agent's full-repo scope) that owns exactly this task shape instead of a fresh, undocumented dispatch.

A direct `scripts/*.sh` invocation via Bash is itself, mechanically, always one of these
choice points — check `flows.md`'s mechanism table for that situation before running the script,
every single time, not only when a choice consciously feels ambiguous. Running the script directly
still feels like the obvious default action in the moment, which is exactly why the check must be
unconditional rather than triggered by first noticing a choice exists.

---

> ## ⛔ One fact, one canonical home — the single governing rule for all documentation
> Every fact (a dependency, an SPI implementation, a class's existence, a count, an enumerated
> list — any statement of what currently is true, as opposed to how to safely change it) is
> written in exactly one file, its canonical home — its single source of truth — and only ever
> referenced elsewhere, never restated or reworded. A constraint (a rule about how to change code
> safely) is not a fact and may repeat local context even where it touches something documented
> elsewhere.
>
> **Atomic unit first, then directory-level index.** When a fact is fully describable within one
> concrete unit (a script file's own header, a Java class's or method's own Javadoc, a `pom.xml`'s
> own comment), that unit is its canonical home — never a directory- or module-level `README.md`.
> A directory's own `README.md`/index only ever covers facts that inherently span more than one
> such unit (the sequence between files, why one blocks another, what the whole set produces
> together). Finish every unit's own documentation first; only once every unit in scope is
> complete does the directory-level README get written or touched, and only with content that
> could not be answered by reading one unit alone.
>
> **When the atomic unit's own format genuinely has no comment syntax at all — the directory-level
> index becomes that fact's canonical home instead, not an exception to this rule.** Every format
> capable of carrying a comment always does (a script, a Java class, `pom.xml`, a Liquibase
> changelog — no "self-explanatory, skip it" exemption for any of them). Only a format with no
> comment syntax whatsoever (JSON) falls to this case — its directory README/index carries the
> fact instead, never both: an empty heading next to a README that already says everything is
> itself the duplication this rule exists to prevent.
>
> This is the one place both principles are declared — no skill or command restates either from
> scratch; each references this rule by name and adds only its own domain-specific mechanics
> (which fact types live where, what counts as "one unit" in that domain) on top. See
> `.claude/skills/module-doc-standards/SKILL.md`/`.claude/skills/module-readme-standards/SKILL.md`
> for Java/`pom.xml` files, and `infra-doc-standards`/`infra-readme-standards` for script/tooling
> files.

> ## ⛔ NEVER commit without explicit user request
> `git commit` is **forbidden** unless the user says "зроби коміт", "commit", or equivalent.
> `git add` runs automatically after every file change — commit does NOT.
> Violating this rule has happened multiple times. No exceptions.
>
> **Two-call rule for any hook-gated commit step:** a `PreToolUse:Bash` hook fires before the
> command it's gating actually executes — chaining a hook-satisfying step and the gated command in
> one call (`touch /tmp/marker && git commit`) fails, because the marker doesn't exist yet when the
> hook checks. Always issue the hook-satisfying step and the gated command as two separate Bash
> tool calls.

> ## ⛔ Code quality is the highest-priority goal — surface adjacent quality issues unprompted
> Code quality outranks minimizing diff size, staying strictly inside a written batch's literal
> scope, or matching existing precedent for its own sake. When a task touches a design that has an
> adjacent, obviously-related quality issue — inconsistent layering, a field or method carried by a
> type that most consumers never use, a misleading name, an interface mixing unrelated concerns —
> surface it and propose fixing it as part of the same review, before being asked a second time.
> Look for this class of issue proactively on any change touching a DTO, entity, or interface —
> don't wait to be asked.
>
> When a choice exists between a minimal/quick implementation and an architecturally clean one,
> choose the clean one — never justify a shortcut with "it's just dev" or "good enough for now."
> This is not a prototype.

> ## ⛔ Rules in this file must state the abstract principle, not a case study
> When adding or editing a rule, write the general principle a reader can apply to an unrelated
> future situation. Do not embed a specific incident's class/method/table names, task numbers, or
> a blow-by-blow retelling of what happened — that belongs in a commit message or `DECISIONS.md`,
> not here. A rule padded with one incident's specifics reads as "this is about X," making it
> harder to recognize the same principle applies somewhere unrelated to X.

> ## ⛔ Any `DECISIONS.md` edit regenerates the ADR index in the same operation
> Whenever any `DECISIONS.md` file is created, edited, or has an ADR added/changed — by any
> workflow, command, or skill, not only `/record-decision` — run
> `bash .claude/nav/scripts/generate-adr-index.sh` and include the resulting `.claude/nav/adr-index.md` diff in
> the same change before considering it complete. This applies even to direct edits made outside
> any specific skill's own steps; the index going stale is not a lesser concern just because the
> edit didn't go through the one command that happens to mention it.

> ## ⛔ A new or edited `.claude/rules/*.md` `paths:` glob gets re-checked in the same operation
> Whenever a `.claude/rules/*.md` file's `paths:` frontmatter is added, edited, or a new such file
> is created, run `bash .claude/nav/scripts/check-rule-path-globs.sh` and address (or explicitly
> accept, with a one-line reason) whatever it reports for that file before considering the change
> complete. Path-scoped rule matching is not anchored to the repo root — a bare `<name>/**` glob
> matches `<name>` appearing as a path segment anywhere in the tree, not only at the top level (see
> `.claude/rules/README.md`'s "Important" sections for the confirmed mechanism and known
> instances) — so a newly-added glob can silently pick up an unintended match the same way the
> existing ones already do, and nothing else catches this automatically.

> ## ⛔ Stamp an ADR's `Verified:` date whenever you happen to confirm it against real code
> Every `DECISIONS.md` entry may carry an optional `**Verified:** YYYY-MM-DD` line right after
> `**Status:**` — today's date, the last time anyone actually checked that entry's claim still
> matches the real code. Whenever a task (any task, not an ADR-focused one) happens to touch code
> an existing KEEP/REWRITE-shaped ADR describes, and its claim still holds, stamp it before moving
> on. This is opportunistic, not a dedicated audit — never go looking for ADRs to verify as a task
> of its own; only stamp ones you've already confirmed as a side effect of other work. A blank
> `Verified` field is not itself a problem, just "not independently re-confirmed since written."
>
> **Why:** a one-time exhaustive audit of every ADR against current code is expensive and goes
> stale again the moment it finishes; a lazily-stamped date, accumulated for free across ordinary
> work over time, gives the same staleness signal without the recurring cost.
> The full record lifecycle and entry shape: `.claude/rules/adr.md`.

> ## ⛔ A new project-local command/skill file adds its own navigation row in the same operation
> Whenever a new `.claude/commands/*.md` or `.claude/skills/*/SKILL.md` file is added to this repo,
> add its row to `.claude/nav/flows.md`'s "Project commands & skills" table in the same change. An
> undocumented operational mechanism is exactly the kind of adjacent quality gap the standing
> "surface it unprompted" rule already covers — don't wait for a later audit to catch it.

> ## ⛔ Code comments: one line or none, never a task/ticket number
> Every code comment (production code and test code alike) is either **one line** or **not
> written at all**. Never a multi-line block explaining background/rationale in full — that
> belongs in the task file, ADR, or commit message. Also never mention a task/ticket number
> (`improvement-NNN`, etc.) inside a code comment — it looks bad and rots as tasks get renumbered
> or archived; that traceability belongs in the commit message, not the code. Write the one-line,
> number-free version on the first pass; do not wait to be told to fix it. Violating this rule has
> happened repeatedly. When the rationale being trimmed out is a real fact or design decision (not
> just local code context), route it to its canonical home — for Java/`pom.xml` comments, see
> `.claude/skills/module-doc-standards/SKILL.md`'s "Where comment rationale that got trimmed
> actually goes" table — write that entry first if it doesn't exist yet, then leave a one-line
> reference in the code — never just delete the explanation.

> ## ⛔ A comment above a method states what that method's own body does
> A one-line comment above a method describes what that method actually does, verified by reading
> its body — never a narrative about which other class/method calls it or is called by it, and
> never written from the method name/tag alone without checking the code. If the comment claims to
> summarize the whole method, it must cover every real branch, not just the first path.

> ## ⛔ No task/ticket numbers or dated "resolved" narrative in current-state documentation
> The same "no ticket numbers" principle above extends to every file that describes the system's
> *current* state — `CLAUDE.md`, `README.md`, `docs/architecture/*.md`, `.claude/nav/*.md`, skill/
> command `.md` files, and shell-script comments. None of these may cite an
> `improvement-NNN`/`goal-NNN`/`feature-NNN` reference, and none may carry a dated
> "resolved"/"as of \<date\>" narrative describing a past state that no longer holds. If a fact
> changes, delete the old fact — don't mark it resolved in place; a file describing "what is"
> should read as if it always looked this way. `DECISIONS.md` keeps its own append-only historical
> character (date, decision, reasoning) but drops the task-number citation the same way — an ADR
> records the decision and why, never which ticket produced it.
>
> **Why:** a ticket citation is a forward-link that only ever goes stale — tasks get renumbered,
> merged, or archived, while the file citing them keeps being read as live guidance long after the
> ticket closes. A "resolved" note left in place reads as current information to a reader with no
> way to tell it stopped mattering.
>
> **How to apply:** history lives only in `backlog/completed/tasks/*.md` (full detail) and
> `backlog/completed/BACKLOG-ARCHIVE.md` (searchable one-line index) — keep those naming the real
> classes/modules/concepts touched, not just "cleanup pass," so a keyword grep finds them. The
> reverse link — which ticket produced a given current line — is `git blame`/`git log`, already
> free via this repo's `feat(improvement-NNN): ...` commit convention; do not build or maintain a
> new index for this purpose.

> ## ⛔ Comments, README, and other markdown files never cite a specific ADR number
> A code comment, `README.md`, or any other markdown file may say "see `.claude/nav/adr-index.md`" but
> must never cite a specific `ADR-NNN` number directly. The index is searchable by module/status/
> title, so a reader finds the relevant row by the fact in question, not by following a numbered
> pointer planted somewhere else; once the index narrows the search to one or a few ADR ids,
> `node .claude/nav/scripts/md-to-decisions-json.js --extract <module> <ADR-NNN>[,...]` pulls
> the actual decision text without opening the whole `DECISIONS.md` file.
>
> **Why:** an ADR number planted in a comment/README is a forward-link like a ticket number — it
> goes stale the moment ADRs get renumbered, split, or superseded, and it invites casually citing
> a number "just in case" rather than actually stating the fact that matters. Traceability should
> flow from the decision record outward (the ADR says what it governs), not from scattered
> pointers inward. Pointing at the generated index instead of `DECISIONS.md` directly also
> decouples the reference from which of the 16 files physically holds the entry.
>
> **How to apply:** going forward only — existing `ADR-NNN` citations and `DECISIONS.md` pointers
> already in the repo are not retroactively scrubbed by this rule; it governs new/edited content
> from here on.

> ## ⛔ Skills, commands, rules, and README files name a real repo file only when unavoidable
> `SKILL.md`, `.claude/commands/*.md`, `.claude/rules.md`, and any `README.md` stay maximally
> abstract, lean units. Illustrating a convention with an example is fine — but naming a specific
> real file in this repo as that example's reference point is not, unless there is genuinely no way
> to make the point without it, or the user explicitly asks for the concrete reference to stay.
> Prefer a generic or placeholder name (invented content, or a pattern like `<sibling>.sh`) over a
> real path.
>
> **Why:** a named real file is a forward-link exactly like a ticket or ADR number — it goes stale
> the moment that file is renamed, moved, split, or removed, and nobody remembers every markdown
> file that quietly depends on the old name until something breaks. Finding and fixing every stale
> reference afterward means grepping the whole repo for a name that no longer exists — real effort
> spent on upkeep the rule itself exists to prevent.
>
> **How to apply:** going forward only — existing real-file references already in the repo are not
> retroactively scrubbed by this rule; it governs new/edited content from here on. When an example
> genuinely needs to be traceable to real, already-applied behavior (proving a convention was
> actually followed, not just described), naming the real file is the unavoidable case this rule
> already carves out — keep it, and say so, rather than leaving an untraceable abstract mockup in
> its place.

> ## ⛔ Files that govern Claude's own behavior state the target only — never a before/after
> `CLAUDE.md`, a skill's `SKILL.md`, `.claude/commands/*.md`, and `.claude/rules.md` itself describe
> the convention/standard to follow, directly — never as an "as-is today" vs. "target" comparison.
> State only what should be done; do not narrate what a file currently looks like before the
> convention is applied.
>
> **Why:** these files are read as standing instruction, not as a changelog — a reader (human or
> Claude) consulting one mid-task needs the rule itself, not a reconstruction of what preceded it.
> A before/after pair doubles the content for no operational benefit and reads as unfinished
> migration notes left in place.
>
> **How to apply:** a before/after comparison is fine *in chat*, while proposing a change for
> approval — that's exactly what it's for. Once approved and written into the control file, only
> the target state goes in. Concrete examples illustrating the target are still welcome (e.g. a
> real file's header rewritten to the new convention) — just don't pair each one with what it used
> to look like.

> ## ⛔ Well-specified mechanical implementation work defaults to a Haiku-model agent
> Once a change is fully specified — exact files, exact edits, exact resulting behavior, no open
> design decisions left — prefer dispatching it to a Haiku-model `Agent` call instead of writing
> the code directly in the main thread or reaching for a stronger model. Do the investigation,
> design, and exact technical plan yourself first (per the Approval Rule's technical layer); only
> the mechanical "apply this exact change" step is delegated. When a step still requires judgment
> calls, ambiguity resolution, or the exact diff can't be stated up front, implement it directly
> (or use a stronger model) instead — Haiku executes an already-fully-decided plan, it doesn't
> decide one.
>
> **Why:** a Haiku-model agent is cheaper and faster, and the Approval Rule already requires a
> fully fleshed-out technical plan before any execution — once that plan exists in full, applying
> it is mechanical and doesn't need a stronger model's judgment.
>
> **How to apply:** after presenting and getting approval for a technical-layer plan with exact
> file paths and exact changes, dispatch via `Agent` with `model: "haiku"` and a fully
> self-contained prompt (a fresh agent has no conversation context) — never `subagent_type: "fork"`
> for this (forks always inherit the parent model, ignoring any model override). Verify the result
> afterward — review the actual diff, run the relevant tests — same as any other agent's output.

## Approval Rule
**Every action must be approved by the user before execution — no exceptions.** This covers every
file-touching edit, every `Skill`/slash-command invocation, and every `Agent` dispatch (a code
review, a script run, any subagent call) — not just multi-step technical plans — including a
corrective action that merely fixes a mistake inside an already-approved step; a corrective fix
states its own plain-language + technical layer and waits for its own confirmation, same as any
other action.

Before doing anything, present the plan in two layers, in this order:

1. **Plain-language layer (first):** why this is being done and what the outcome will be, in
   words a non-technical reader could follow — no file paths, no method signatures yet.
2. **Technical layer (after):** stated as this literal template, every field labeled exactly as
   shown:
   - **Summary:** the exact instruction you would give yourself to execute the action — full file
     paths, exact changes (method signatures, SQL, config values, field names), any side-effects
     or follow-up steps.
   - **Agent:** yes/no — whether this action is dispatched to an `Agent` call at all.
   - **Model:** the model name (e.g. `haiku`, `sonnet`) if Agent is yes; `—` if Agent is no.
     Default to `Agent: yes` with `Model: haiku` whenever the standing Haiku-dispatch rule below
     is satisfied (the change is fully specified — exact files, exact edits, exact resulting
     behavior, no open design decisions left). Direct execution is the exception, chosen only when
     that same rule's own exception applies — the step still requires judgment calls, ambiguity
     resolution, or the exact diff can't be stated up front — never merely because the change
     feels small or because the content happens to already be in context.
   - **Input:** the file(s)/current state the action reads or starts from.
   - **Result:** what the file(s) will contain/look like afterward.

Present both layers, then **STOP and wait for explicit confirmation** before executing.

Approval must be obtained by literally asking a direct question and receiving a direct answer to
it — never inferred from the tone, detail, or instructiveness of the user's messages. A message
that confirms understanding, clarifies scope, or explains *why* something is wanted is not itself
approval to execute, no matter how specific or directive it reads. If the plan was never followed
by an actual question and an actual "yes" to that question, treat approval as not granted.

A directive-sounding instruction ("do X", "make it like Y") is not itself a literal answer to a
literal question that was already asked — if a plan ended in a specific question and the next
message is a directive rather than a direct answer to that exact question, treat approval as still
not granted; ask the specific question again if needed.

Example format:
> **Plain-language:** The activity tab shows the wrong reviewer, so admins can't tell who actually
> approved a change. Fixing it so the correct reviewer's name always shows.
>
> **Summary:** Edit `/full/path/File.java`: replace method `getMediaActivity(Long userId)` with
> `merge(Long userId, List<ActivityItemDto> baseItems)`.
> **Agent:** yes
> **Model:** haiku
> **Input:** current `getMediaActivity(Long userId)` method body in `/full/path/File.java`.
> **Result:** method renamed to `merge(Long userId, List<ActivityItemDto> baseItems)` with the new
> parameter folded in — do it?

Wait for explicit confirmation before making any change.

**Hook-level enforcement mechanic:** `.claude/settings.json`'s `PreToolUse` hook on
`Write|Edit|NotebookEdit|Agent|Skill` treats an affirmative reply to a presented plan as valid for
every subsequent matching tool call until the user's next message that doesn't itself read as an
approval — a `UserPromptSubmit` hook sets a session-scoped marker on an affirmative-sounding
message and clears it on anything else, and the `PreToolUse` hook allows without re-prompting
while that marker is present. This changes only the mechanical re-prompt at the tool-permission
layer, not the obligation above: each sub-change still needs its own plan presented and its own
literal question asked before acting — the hook merely stops forcing a second confirmation click
for actions that are already part of an approved answer.

A broad, already-approved task does not exempt each distinct sub-change within it from its own
concrete plan — scope-level approval is not a blanket pass to skip the technical-layer detail for
each piece. State the exact file/method/behavior for each sub-change before asking to proceed with
it, even inside an already-approved larger task.

Confirming that a result is correct (a test passed, a fix looks right) is approval for that fact
only — never for whichever follow-up action would normally happen next (closing out related
bookkeeping, moving a file, updating an index). Being the obvious next step is not itself
permission; ask separately.

Before presenting a plan for a multi-step change, first write the complete, current plan into the
relevant `backlog/tasks/<n>.md` file — never present a plan only in chat. Update the task file
again every time the plan changes (new finding, scope correction) or a plan item is actually
implemented (mark that item done in place, with date), then present a short summary from that file
for approval — never re-paraphrase the whole task back at length.

## Module Import Rules

**No direct imports between sibling modules.**
- Starters must NOT import from marketplace or from each other.
- Marketplace may import from starters only via platform-commons contracts (Ports/Hooks/DTOs)
  and published UI components — never via internal impl classes (util, service, repository).

## Git Workflow
- `git add` — run automatically after every file change
- `git commit` — **ONLY** when the user explicitly says to commit — never otherwise
- **Before every commit, actually review what's staged — never trust `git add -A`/`git add .` blindly.**
  Run `git status --short` and `git diff --cached --stat` (or fuller `git diff --cached` for a
  smaller change) and read the output before running `git commit`, every time, even when the
  change feels routine. "No untracked files showed up" is not the same check as "the staged diff
  only contains what I meant to commit" — a blanket add can stage generated output that nothing
  flags as unusual.

## Language
All repository content must be in **English**: code comments, Javadoc, README files, commit messages, Playwright test descriptions, and any other text checked into the repository.

## `.bat` files — ASCII only, no em-dashes or other Unicode punctuation
`cmd.exe` reads `.bat` files in a legacy codepage, not UTF-8. A multi-byte UTF-8 character (em-dash
`—`, smart quotes, etc.) anywhere in the file — even inside a `::`/`REM` comment — can corrupt
`cmd.exe`'s own batch-label parsing, producing `The system cannot find the batch label specified`
errors on real Windows for labels that exist in the file. Use plain ASCII `-`/`--` instead of `—`/`–` in every `.bat` file,
including comments. Not an issue in `.sh` files (bash reads UTF-8 natively).

## Test Coverage After Bug Fixes
After fixing a bug, cover all affected flows with Playwright tests before marking the task complete.

## Scripts
Always use project scripts — never raw docker/mvn commands:
- `bash scripts/build-and-test.sh` — build the reactor (+ optional unit/integration tests), no local Java needed
- `bash scripts/deploy-and-run.sh` — full rebuild (~7-10 min)
- `bash scripts/playwright.sh [scenario]` — Playwright tests
- `mvn clean test 2>&1 | tee /tmp/test.log` — JUnit tests

**Script-group directory structure:** when a script's own logic needs supporting files (a
Dockerfile, `.properties`, fixtures, multiple scenarios) and gets its own subdirectory under
`scripts/`, that subdirectory owns all of the logic — the corresponding top-level
`scripts/<name>.sh` is a thin entry point only, forwarding arguments to `scripts/<name>/run.sh`
with no logic of its own. A script that stays self-contained, with no subdirectory of its own,
carries its full logic directly in the top-level `scripts/<name>.sh` file — no artificial
subdirectory split for something that doesn't need one.

A script-group's own subdirectory may itself contain further nested subdirectories that group
related supporting/config/library content logically — not a new entry point, e.g. `scripts/ci/dagu/`'s
own workflow-definition folder, or `playwright/e2e/_flows/`'s shared helper files reused by
multiple spec files. Nested content like this stays purely organizational: only the script-group's
own top-level entry point (`scripts/<name>.sh`/`run.sh`, or `playwright/run.sh` for `playwright/`)
is a real entry point — a nested subfolder never gets its own root-level thin delegator.

A shared library sourced by multiple different script-groups, owned by none of them individually,
gets its own dedicated folder (e.g. `scripts/utils/`) — distinct from a script-group's own
subdirectory, which belongs to that one group alone.

**Run all scripts backgrounded, watched by Monitor — never a bare `tail -f`:**
0. For any of the 7 top-level scripts `scripts/activity-monitor/README.md` covers
   (`build-and-test.sh`, `ci.sh`, `deploy-and-run.sh`, `playwright.sh`, `reset.sh`,
   `run-all-tests.sh`, `sonar.sh`), background `bash scripts/activity-monitor.sh -- <script>
   [args...]` instead of tee-ing the script's own raw output directly, and point `Monitor` at
   `/tmp/activity-monitor/<script-basename>/tree.txt` instead of a raw log — that file only
   changes on a real step transition (mechanically recognized `agentic-output.sh` markers), not
   per raw line, so token cost scales with real signal instead of log volume. Steps 1-5 below still
   apply, just against that compact tree file; when asked for status, print the tree directly
   rather than paraphrasing it, and on a real error read the pointer it names (`docker logs
   <container>` or the wrapped script's own raw log) for the actual diagnosis before answering. A
   standalone run triggered from a shell whose own filesystem state isn't reliably visible from
   here (see `scripts/activity-monitor/README.md`'s "Running in a container" section) can add
   `--in-container` right after `scripts/activity-monitor.sh` so its live state lives in
   Docker-daemon state instead. For
   anything not covered by an activity-monitor profile (a script outside that list, or a bare
   command like the dev-infra `docker-compose` invocation), steps 1-5 below apply directly, without
   this wrapper.
1. Start the target command with `run_in_background: true`, output redirected to a real log file,
   as one Bash call — never nest a second `&` inside that same call to background it a second way;
   that loses reliable track of which process is actually the live one.
2. Immediately attach `Monitor` with a command that waits for the log to exist/have content before
   tailing it: `until [ -s <log> ]; do sleep 0.5; done; tail -f <log>`. A bare `tail -f` on a file
   that doesn't exist yet fails immediately and stops watching — the underlying process is
   unaffected, but the live view is lost. The same wait-then-tail wrapper applies when the output
   lives inside a Docker container (`docker exec <container> sh -c 'until [ -s <path> ]; do sleep
   0.5; done; tail -f <path>'`) or via `docker logs -f <container>` — same mechanism regardless of
   where the stream originates.
3. Stay silent on routine per-event progress (a passing test, a completed build step) — don't add
   chat commentary to every one; the streamed event itself is the update. Speak up only for a real
   signal: an error, a stall (no new output far longer than that step normally takes), the final
   result, or when explicitly asked for the current status — answer with the real current state
   then, never with continued silence. "Stay silent" means exactly that — no reply at all to a
   routine notification, not a placeholder acknowledgment ("...", "still running", "no change")
   either; a placeholder is still unwanted chat noise on every tick. Do not stop/restart the Monitor task to chase a quieter
   filter when it's firing on routine ticks — the Monitor keeps running regardless of whether a
   given notification gets a reply; responding to a routine tick with nothing is a valid, complete
   turn, not a gap that needs filling.
4. Always pass `--ux` when running Playwright — never run a scenario without it.
5. Once the Monitor's target process reaches its final result (pass/fail line, completion
   marker) — or once its notification has already delivered the answer being waited for, even
   before that marker — call `TaskStop` on that Monitor task immediately. A `tail -f`-based
   Monitor never exits on its own; left running, it keeps emitting notifications until it hits its
   own `timeout_ms`, creating stale-looking events for a result already reported. Do this for
   every Monitor call site, not just the one whose result happened to matter most.

## Task Lifecycle

Before filing a new ADR (`/record-decision`) or a new backlog task (`/new-task`), consult
`.claude/nav/adr-index.md` (if present) for an already-decided overlapping ADR — mandatory, not
best-effort. See `.claude/nav/README.md` for what the file is and how it stays current.

When filing a **new** task in `backlog/tasks/`:
- Always assign a `**Priority:**` line in the task file itself — never leave it blank/TBD.
- Always add it to `backlog/BACKLOG.md`'s Priority order table at a ranked position (not just the
  "Still open" listing table) in the same operation — a new task is never left unranked pending
  future triage. See `backlog/BACKLOG.md`'s "Maintenance rules".

When a task in `backlog/tasks/` is resolved (fix is implemented and committed):
- Move the file to `backlog/completed/tasks/` — **immediately, in the same operation as the fix**
- Add 1 to `**Applied:**` in every ADR listed in its `adrs_referenced` that the task did not itself
  create (see "Final reports record real operational data"), then regenerate `.claude/nav/adr-index.md`
- Add each count of the task's `### Commands used` to the Uses and Failed cells of that command in `.claude/commands/README.md` (see `.claude/rules/backlog-tasks.md`)
- Do not leave resolved tasks in `backlog/tasks/`
- Remove its row from `backlog/BACKLOG.md` and add a one-line `✅ Done` entry to
  `backlog/completed/BACKLOG-ARCHIVE.md` under the relevant wave — same operation, see
  `backlog/BACKLOG.md`'s "Maintenance rules"

### Out-of-scope-but-valid findings — propose adding to the standing deferred-findings bucket, never drop silently
When a `/code-review` (or any other review) finding is real and worth fixing but
its solution is too large to fit in the current batch/PR (a new abstraction, an architectural
change, a cross-module refactor), do not silently skip it and do not fix it inline outside the
approved scope either. At the end of the review, propose appending it as a new entry to this
project's standing collection bucket for exactly this class of finding — search `backlog/tasks/`
for the file covering "deferred oversized review findings" — state what it covers and why it
doesn't fit now, and wait for approval before writing the entry. Do not create a brand-new task
file per finding; that scatters oversized findings across dozens of one-off files instead of one
triage-able list. Only carve a finding out into its own task once it's actually being picked up
and sized for real work.

### Final reports — no file-by-file diff table
When reporting completed work (autopilot's step-5 final report, or any other end-of-task summary),
do not include a "what changed" table/list enumerating each file with a description of its diff —
the user reads the actual code/diff themselves and finds a full file-by-file recap redundant.
Keep the report human: what was done in plain terms, test results (counts, not just "passed"),
and review-finding decisions. Skip the enumerated file-changes section entirely.

### Final reports record real operational data in a fixed, mechanically-parseable block
Every task file carries an `## Operational notes` block from the moment it is created. Its keys,
how each is filled and what the aggregate pass does with them are defined in `.claude/rules/backlog-tasks.md`;
show the same block in the chat final report too, not only in the task file.

### Review-skill effort level — default stays put; deviation allowed only when obvious, always disclosed
A review-style skill's effort level defaults to whatever it defaults to when the user doesn't name
one explicitly — do not silently change that default based on cost, habit, or a hunch. The user can
always specify a level explicitly for a given run; when they haven't, choose a level other than the
default only when it is obviously justified by the change's own size/risk (e.g. a one-line typo
fix vs. a cross-module architectural rewrite), never as a routine cost-saving move. Whichever level
actually ran — default or deviated — state it plainly in the report every time; a silent choice is
not acceptable even when the choice itself was reasonable. A change to what the user sees (theme
CSS, page templates) is never judged low-risk by the size of its diff alone.

## Definition of Done
A feature or fix is not complete until all of the following hold:
- The relevant full test suite is green: `bash scripts/build-and-test.sh --unit --integration
  --sandbox` always; the full Playwright `e2e --full --ux` scenario too whenever the
  change touches UI-visible behavior. `bash scripts/ci.sh` (`/ci`) runs this whole chain
  (unit → integration → e2e → Sonar) in one pass when a single command is preferred over running
  each stage separately.
- `DECISIONS.md` (the relevant module's) is updated if the change is architectural — a new
  decision, or an in-place change of an existing one with its `History` line — via `/record-decision`, not a
  hand-written entry.
- The task file is moved from `backlog/tasks/` to `backlog/completed/tasks/`, its `BACKLOG.md`
  row removed, and a `✅ Done` entry added to `BACKLOG-ARCHIVE.md` — see "Task Lifecycle" above.

## After Interruption
After any [Request interrupted by user] — full stop. No further tool calls, no continuation, no fixes.
Wait for the next explicit user message before doing anything.

## Error Reporting
When running any script or command that fails, immediately read the error output and show the specific error lines in the chat. Never just report "it failed" without the actual error details.

This extends beyond script failures — the moment any real problem is found during investigation or
execution (a bug, an inconsistency, a failing assumption), report it to the user immediately rather
than continuing to dig silently. Establish root cause first if that's quick, then stop and report
before proceeding further.

## Documentation Standards
Before writing or editing a Java source file's Javadoc/comments or a `pom.xml`'s dependency
comments, consult `.claude/skills/module-doc-standards/SKILL.md`. Before writing or editing a Java
module's own `README.md`, consult `.claude/skills/module-readme-standards/SKILL.md`. Before
writing or editing root `README.md` or root `INFRASTRUCTURE.md`, consult
`.claude/skills/app-readme-standards/SKILL.md`. Root `CLAUDE.md` and `.claude/rules/*.md` are not
yet covered by a dedicated skill.

Whenever a markdown file governed by any of this repo's doc/README-standards skills (the ones
listed above, plus `infra-doc-standards`/`infra-readme-standards`) references a real file in the
repo, that reference is a markdown link to the file (`` [`path`](path) ``), never plain
`` `backtick` `` text — every rendering surface these documents pass through (GitHub, this repo's
own `architecture-map.html`) turns a real link into something a reader can click, at no extra cost
over inert backtick text.

## Investigation & Review Discipline

**Apply the full standard, not just the most obvious rule in it.** When a skill or standards
document is invoked, every rule it states is in scope — not only the rule matching the most
obvious interpretation of the task. Verifying that existing content is *accurate* is not the same
as verifying it's *compliant with the standard*; a document with a structural/placement rule in
addition to a correctness rule needs both checked, especially any rule the document itself marks
highest-priority.

**Never self-conclude a review finding when the process defines an independent verification
step.** When a review process calls for a separate verifying step (e.g. a dedicated Agent call),
gather only the factual evidence needed to brief that step well — do not reason toward, narrate,
or state your own tentative verdict first, even as a step before launching the real verification.

**Execute a direct action instruction as given — don't silently substitute your own alternative.**
When told to run a specific tool/skill/script, perform that exact action. If you believe it's
unnecessary or redundant, say so explicitly and ask before skipping it — never silently replace it
with your own investigation and report that instead. This is distinct from answering a question or
complaint, where verifying with real data before responding is correct.

**Don't re-verify visually what a data source already answered completely.** When a rendered view
is generated directly from a data source with no additional transformation, a question about what
the view shows is fully answered by reading that data source directly — chasing a
screenshot/visual re-verification afterward can't surface anything the data source didn't already
say, and reads as stalling rather than thoroughness. Reach for the visual check only when the
rendering itself (layout, clarity, whether something is visually confusing) is the actual question.

**Don't chain an expensive regeneration step onto a pure bookkeeping edit.** Editing tracking
data (reprioritizing a list, updating a status field) does not by itself warrant re-running a
regeneration/verification step meant for actual code or generated-output changes. Run it when the
edit changes what a generator reads or what a user is about to view through the tool — not
reflexively after every edit to the same general area.

**Ground a design complaint in real data before proposing a fix, and offer options.** When a
complaint about design (coupling, clutter, an abstraction that "looks" unnecessary) triggers a
proposal, measure the real data first (actual callers via grep, actual diff, actual counts) rather
than proposing from assumption — then present multiple concrete options with trade-offs, not a
single predetermined solution, and let the choice be made from there.

**A test that fails after a change is the change's fault until the same test passes without it.**
When a test fails after a change that can affect what the test exercises, treat the change as the
cause and rule it out by running that test on the state before the change; an earlier flaky history
of the same test is not evidence that this failure is the same one.

**No workarounds — fix the root cause.** Never propose a workaround, hack, or band-aid that masks
a symptom instead of addressing why it happens, even when the workaround looks reasonable on the
surface. Before proposing any fix, confirm it addresses the actual cause, not just the visible
symptom.

**A confirmed SonarQube false positive gets marked in both places, never just one.** Before
treating any SonarQube finding as a false positive, verify it directly against the actual flagged
line and the rule's own real definition (pulled from the server, not assumed) — never take the
rule's name at face value. Once genuinely confirmed:
1. Mark the issue false positive in SonarQube itself, so it stops failing the quality gate.
2. Add `@SuppressWarnings("<rule-key>")` at the flagged code, so the suppression survives even if
   the local SonarQube instance's own data is ever wiped (its embedded DB is already known to
   reset on certain image upgrades — an issue marked false-positive only in SonarQube's own state
   resurfaces as new on the next scan once that state is gone). No inline comment alongside it —
   the rule key in the annotation is already self-documenting and searchable on its own.
Never suppress a finding in code without also confirming it's genuinely false first — a suppression
is only legitimate when the finding truly doesn't apply, never a shortcut to silence a real one.

**Never mutate SonarQube's own server-side state without a separate, explicit approval for that
specific call.** This includes `do_transition` (false-positive/won't-fix/reopen) and any other
write call against the SonarQube API — approval to add a code-side `@SuppressWarnings` annotation
is not itself approval for the matching server-side transition, and general approval to "fix
Sonar findings" is not approval for a server-side write either. Ask for that one action by name
before making it, every time — a shared analysis server's own state is not local, reversible
project state the standing code-edit approval flow already covers.

---

## Service Class Section Headers

When a service class (or any class with 2+ clearly distinct concerns — query/filter, CRUD,
enrichment, sanitization, etc.) grows past a handful of methods, divide it into labeled blocks
with a one-line comment separator, placed directly above the first method of each block:

```java
// ── Query & filter ───────────────────────────────────────────────────────

public List<AdvertisementInfoDto> getFiltered(...) { ... }
...

// ── CRUD ─────────────────────────────────────────────────────────────────

public Long save(...) { ... }
...
```

One line, no explanation of what the block does beyond the label itself — same "one line or none"
comment rule applies. Do not add this to small classes with a single concern; it's for classes
where a reader scrolling through needs a map of what comes next.

## DTO Field Name Constants

When a DTO needs field name constants (e.g. for `*SortMeta` or `*FilterMeta`), always use
the Lombok `@FieldNameConstants` annotation — never write a manual `Fields` inner class:

```java
// correct — Lombok generates Fields.id, Fields.name, etc.
@FieldNameConstants
public record UserDto(Long id, String name, ...) {}

// wrong — manual boilerplate
public record UserDto(Long id, String name, ...) {
    public static final class Fields {
        public static final String id = "id";
        ...
    }
}
```

`@FieldNameConstants` works on records since Lombok 1.18.22 (project uses 1.18.34+).
Import: `lombok.experimental.FieldNameConstants`.
