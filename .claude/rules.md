## ⛔ RE-READ THE RULES AT THE START OF EVERY COMMAND, SKILL AND MAJOR PHASE
Re-`Read` this file and the root `/app/CLAUDE.md` fresh — not from memory of an earlier read — at
the start of every `/command` or Skill invocation (`/autopilot`, `/code-review`, `/new-task`,
etc.) and again before each major phase of a long task (implementation, verification,
documentation, final report). No exceptions at these moments. Re-reading before every single
tool call is not required: both files are loaded when the session starts, and every re-read costs
their whole length.

A module rule file in `.claude/rules/` loads by itself when a file it covers is read, written or
edited, so it is not re-read before every action. When a task will cross, or turns out to cross,
into a module whose files are not touched yet, read that module's rule file before planning the
work there (it would otherwise load only when a covered file is touched). Re-`Read` any rule file that was changed during this
session, by anyone — those files get updated mid-session precisely because a run just revealed
a gap.

Before the first script run of a session, read `.claude/rules/scripts.md` for the current
documented behavior, flags and constraints, and `.claude/rules/playwright.md` before a Playwright
run (the hooks of `.claude/settings.json` block a `scripts/*.sh` run until `scripts.md` and the
two nav files named below were read; the Playwright file is not hook-enforced), and re-`Read` them whenever they were changed during the
session, rather than acting on what was true earlier.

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

> ## ⛔ Code comments: one line or none, never a task/ticket number
> Every code comment (production code and test code alike) is either **one line** or **not
> written at all**. The file and function headers that `infra-doc-standards` requires are the one
> exception to the one-line limit; the ban on task numbers holds for them too. Never a multi-line block explaining background/rationale in full — that
> belongs in the task file, ADR, or commit message. Also never mention a task/ticket number
> (`improvement-NNN`, etc.) inside a code comment — it looks bad and rots as tasks get renumbered
> or archived; that traceability belongs in the commit message, not the code. Write the one-line,
> number-free version on the first pass; do not wait to be told to fix it. Violating this rule has
> happened repeatedly. When the rationale being trimmed out is a real fact or design decision (not
> just local code context), route it to its canonical home — for Java/`pom.xml` comments, see
> `.claude/skills/module-doc-standards/SKILL.md`'s "Where comment rationale that got trimmed
> actually goes" table — write that entry first if it doesn't exist yet, then leave a one-line
> reference in the code — never just delete the explanation.

> ## ⛔ Well-specified mechanical implementation work defaults to a Haiku-model agent
> Once a change is fully specified — exact files, exact edits, exact resulting behavior, no open
> design decisions left — prefer dispatching it to the `haiku-worker` agent instead of writing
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
> file paths and exact changes, dispatch via `Agent` with `subagent_type: "haiku-worker"` and a fully
> self-contained prompt (it has no conversation context and none of the `CLAUDE.md` files) — never
> `subagent_type: "fork"` for this (forks always inherit the parent model, ignoring any model
> override). Verify the result afterward — review the actual diff, run the relevant tests — same as
> any other agent's output.

## Approval Rule
**Every action must be approved by the user before execution; the one exception is writing the plan
into an existing task file.** This covers every
file-touching edit, every `Skill`/slash-command invocation, and every `Agent` dispatch (a code
review, a script run, any subagent call) — not just multi-step technical plans — including a
corrective action that merely fixes a mistake inside an already-approved step; a corrective fix
states its own plain-language + technical layer and waits for its own confirmation, same as any
other action.

Before doing anything, present the plan in two layers and a checks table, in this order:

1. **Plain-language layer (first):** why this is being done and what the outcome will be, in
   words a non-technical reader could follow — no file paths, no method signatures yet.
2. **Technical layer (after):** stated as this literal template, every field labeled exactly as
   shown:
   - **Topic:** one line saying what is done and where: the file or place named in plain words, with its full path.
   - **Agent:** yes/no — whether this action is dispatched to an `Agent` call at all.
   - **Model:** the model name (e.g. `haiku`, `sonnet`) if Agent is yes; `—` if Agent is no.
     Default to `Agent: yes` with `Model: haiku` whenever the standing Haiku-dispatch rule below
     is satisfied (the change is fully specified — exact files, exact edits, exact resulting
     behavior, no open design decisions left). Direct execution is the exception, chosen only when
     that same rule's own exception applies — the step still requires judgment calls, ambiguity
     resolution, or the exact diff can't be stated up front — never merely because the change
     feels small or because the content happens to already be in context.
   - **Input:** what the action starts from, in words a non-technical person can follow: what the file or place is for and what it holds now, with its full path.
   - **As it was:** how things are now, described in words a non-technical person can follow, so the owner sees the before; the exact current text is added only where it helps; any side-effect or follow-up step is named here too.
   - **Result:** what will be there afterward, in words a non-technical person can follow, with the exact new text, value, method signature or SQL shown.

3. **Checks (one short table, before the question):** the author's own check; findings of a review
   the owner asked for are added to the same table. Before a plan, patch or proposal is put up
   for approval, check it against the module rules and `.claude/rules.md`, the decision records
   (through the ADR index), the project's own best practices and — where the topic has
   established external guidance — external best practices from named sources; fix the plan
   wherever a check fails. Investigate every point marked unknown until it is answered before the
   plan is put up; a plan that still has an open unknown names it and says why only the owner can
   answer it. Show one row per source actually checked: `Checked | Result`, one
   line each (OK, or what was found and what changed). List a source only if it was read or
   searched in this work, never from memory; leave out one that does not apply; state a check
   that could not be done as not done. Applying an already approved and checked patch carries no
   new table.

**Plan review on request.** A plan is shown with the question whether the owner approves it; a
literal "yes" approves it as it stands. When the owner asks for a review ("do the review",
`/review-plan`), the `plan-approval-reviewer` agent gets the request and the plan, not the author's
conclusions; the owner's request is the approval of that dispatch. The agent's report carries a work table with its
evidence (a quoted line or file line, or the web query and URLs); the author spot-checks the quoted
lines and shows the table. The author fixes the plan by its findings and shows
the findings in the checks table (a rejected finding with its reason) with the corrected plan and
one question: whether the owner approves it. A materially changed plan is reviewed again only when
the owner asks.

Present the layers and the checks table, then **STOP and wait for explicit confirmation** before executing.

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
> **Topic:** In `/full/path/File.java`, the method that loads the media activity gets a new name and one more input.
> **Agent:** yes
> **Model:** haiku
> **Input:** the class that builds the activity tab, `/full/path/File.java`; it loads the activity items of one user.
> **As it was:** the method that loads the media activity of one user is called `getMediaActivity` and takes only the user's id.
> **Result:** `merge(Long userId, List<ActivityItemDto> baseItems)`: the same method, renamed, with the base items passed in — do it?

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
relevant `backlog/tasks/<n>.md` file — never present a plan only in chat. A new task file goes
through `/new-task`. Update the task file
again every time the plan changes (new finding, scope correction), then present a short summary
from that file for approval — never re-paraphrase the whole task back at length. Marking work done
follows `.claude/rules/backlog-tasks.md` "Task structure tree".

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

## Test Coverage After Bug Fixes
After fixing a bug, cover all affected flows with Playwright tests before marking the task complete.

## Reports and reviews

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
A review or documentation-sync run adds its `### Coverage` line to that block the same way, copied from its agent's report.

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
- The relevant full test suite is green: `bash scripts/build-and-test.sh --unit --integration`
  always; the full Playwright `e2e --full --ux` scenario too whenever the
  change touches UI-visible behavior. `bash scripts/ci.sh` (`/ci`) runs this whole chain (every
  stage, listed in the header of `scripts/ci/run.sh`) in one pass when a single command is preferred
  over running each stage separately.
- `DECISIONS.md` (the relevant module's) is updated if the change is architectural — a new
  decision, or an in-place change of an existing one with its `History` line — via `/record-decision`, not a
  hand-written entry.
- The task is closed as defined in `.claude/rules/backlog-tasks.md` "Task Lifecycle".

## After Interruption
After any [Request interrupted by user] — full stop. No further tool calls, no continuation, no fixes.
Wait for the next explicit user message before doing anything.

## Error Reporting
When running any script or command that fails, immediately read the error output and show the specific error lines in the chat. Never just report "it failed" without the actual error details.

This extends beyond script failures — the moment any real problem is found during investigation or
execution (a bug, an inconsistency, a failing assumption), report it to the user immediately rather
than continuing to dig silently. Establish root cause first if that's quick, then stop and report
before proceeding further.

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

**Check the recorded decisions before offering options, then judge by quality.** Before a choice between alternatives is put to the user, search the decision records (through the ADR index, extracting only the matching entries), the module rules and the closed tasks for a decision already made on the same question; an answered question is applied, not asked again. Rank what remains against the code-quality goal above and state one recommendation with its reason. Ask only when the alternatives differ in something those records and the quality criteria cannot settle, such as a product or policy choice, and name that difference in the question.

**A test that fails after a change is the change's fault until the same test passes without it.**
When a test fails after a change that can affect what the test exercises, treat the change as the
cause and rule it out by running that test on the state before the change; an earlier flaky history
of the same test is not evidence that this failure is the same one.

**No workarounds — fix the root cause.** Never propose a workaround, hack, or band-aid that masks
a symptom instead of addressing why it happens, even when the workaround looks reasonable on the
surface. Before proposing any fix, confirm it addresses the actual cause, not just the visible
symptom.
