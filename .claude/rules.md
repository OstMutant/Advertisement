The rules of this project that hold in every session.

## Re-read the rules at every command, skill and major phase
- At the start of every `/command` or Skill invocation, and before each major phase of a long task
  (implementation, verification, documentation, final report), `Read` this file and `/app/CLAUDE.md` again,
  not from memory. No exceptions at these moments; not needed before every tool call.
- A module rule file in `.claude/rules/` loads by itself when a file it covers is read, written or edited, so
  it is not re-read before every action. When a task will cross, or turns out to cross, into a module whose
  files are not touched yet, read its rule file before planning the work there.
- Re-`Read` any rule file changed during this session, by anyone.
- Before the session's first script run read `.claude/rules/scripts.md`, `.claude/nav/context-loading.md` and
  `.claude/nav/flows.md` (a hook blocks `scripts/*.sh` until then), and before a Playwright run
  `.claude/rules/playwright.md` (no hook checks this).
- When the task touches `DECISIONS.md`, the backlog or a choice between commands or skills, re-`Read`
  `context-loading.md` (what to read) and `flows.md` (which command or skill handles it) at those same moments
  of a command, skill or phase.
- Every direct `scripts/*.sh` call is one of these choices: check the mechanism table of `flows.md` first, every
  single time, not only when it feels ambiguous.
- Before dispatching a subagent to read or classify `DECISIONS.md` content, check the routing table of
  `context-loading.md`: when a command, skill or agent already owns that task, use it.

## One fact, one canonical home
The single rule governing all documentation.
- Every fact (a statement of what is true now: a dependency, an SPI implementation, a class's existence, a count,
  a list) is written in one file, its canonical home, and only referenced elsewhere, never restated or reworded.
- A constraint (how to change code safely) is not a fact and may repeat local context.
- **Atomic unit first, then directory-level index.** A fact fully describable within one unit (a script's header,
  a class's or method's Javadoc, a `pom.xml` comment) lives in that unit, never in a directory or module
  `README.md`.
- A directory README or index holds only facts that span units (order between files, why one blocks another, what
  the set produces). Document every unit in scope first; only then write or touch the README, with only what no
  single unit answers.
- Every format that can carry a comment carries one (script, Java class, `pom.xml`, Liquibase changelog), with no
  "self-explanatory" exemption.
- Only for a format without comments (JSON) does the directory README or index carry the fact instead, never
  both: no empty heading next to a README that already says it.
- Both principles are declared only here; a skill or command references them by name and adds only its own
  mechanics (`module-doc-standards`, `module-readme-standards` for Java and `pom.xml`; `infra-doc-standards`,
  `infra-readme-standards` for scripts and tooling).
- In documents, instructions, scripts and settings, a list, count or table that only repeats a source in the
  repository is produced from that source or is not written; a check that compares a hand copy with the source does
  not replace this.
- Exception: a tally of past events is kept by hand where a decision record says why it is not computed and names
  the steps that write it.
- The root `README.md` is the showcase of the project and is the exception.

## ⛔ NEVER commit without explicit user request
- `git commit` is forbidden unless the user says "зроби коміт", "commit" or equivalent. No exceptions.
- `git add` is your own step after every finished file change, never for a deliberate temporary break; no hook does
  it. It never includes a commit.
- Before every commit, however routine, read `git status --short` and `git diff --cached --stat` (or the full
  `git diff --cached` of a small change). Never trust `git add -A` or `git add .` blindly: "no untracked files"
  does not show that only what you meant is staged.
- Only the owner's own commit request may open the commit hook; never create its marker by hand.

## Code quality is the highest-priority goal — surface adjacent quality issues unprompted
- Quality outranks a small diff, the literal scope of a written batch and precedent for its own sake.
- When a design your task touches has an adjacent, obviously related quality issue (inconsistent layering, a
  field or method most consumers never use, a misleading name, an interface mixing unrelated concerns), surface
  it and propose the fix in the same review, unasked. Look for this on every change to a DTO, entity or
  interface.
- Between a minimal or quick implementation and an architecturally clean one choose the clean one; "it's just
  dev" and "good enough for now" justify nothing: this is not a prototype.

## Code comments: one line or none, never a task/ticket number
- Every code comment, in production and test code, is one line (one statement, which may wrap) or none. The only
  exception: the headers `infra-doc-standards` and `module-doc-standards` require.
- No task or ticket number in any comment, those headers included: it rots, and the commit message carries that
  traceability.
- Background and rationale go to the task file, an ADR or the commit message. Write the one-line, number-free
  version on the first pass.
- Trimmed rationale that is a real fact or design decision goes to its canonical home first, written there if it
  does not exist yet (for Java and `pom.xml`: the table "Where comment rationale that got trimmed actually goes"
  in `module-doc-standards`), then gets a one-line reference in the code; it is never just deleted.

## A new shell script stays within about 100 lines
One that would be longer is split by purpose into smaller files or written in Python or JavaScript. An existing
script is not rewritten for its length.

## Well-specified mechanical implementation work defaults to a Haiku-model agent
- Once a change is fully specified (exact files, edits and resulting behavior, no open design decision), prefer
  dispatching it to `haiku-worker` (cheaper and faster) instead of writing it in the main thread or with a
  stronger model.
- Do the investigation, design and exact technical plan yourself first; the agent only applies it. A step that
  needs judgment, has an ambiguity or whose diff cannot be stated up front is done directly or with a stronger
  model.
- For a fully specified change, once its technical-layer plan with exact file paths and changes is approved, call
  `Agent` with `subagent_type: "haiku-worker"` and a self-contained prompt (it has no conversation context and no
  `CLAUDE.md` files); never `"fork"`, which runs on the parent's model.
- Verify the result as any agent's output: read the diff, run the relevant tests.

## Approval Rule
**Every action except reading and searching must be approved by the user before execution; the two exceptions are
writing the plan into an existing task file and `git add` of a finished file change.** This covers every edit that
touches a file, every `Skill` or slash command, every `Agent` dispatch (a code review, a script run, any subagent
call), not only multi-step plans, and also a corrective action that fixes a mistake inside an approved step: it
states its own plain-language and technical layers and waits for its own confirmation.

`/autopilot` replaces, for one run, the per-step approvals, the stop of "Error Reporting" and the full-suite line of
the Definition of Done with what its command file says.

For a multi-step change, first write the complete current plan into its `backlog/tasks/` file (a new one through
`/new-task`), never only in chat; update it whenever the plan changes; then present a short summary from that
file, not the whole task told again. Marking work done follows `.claude/rules/backlog-tasks.md` "Task structure
tree".

Before any action that needs approval, present the plan in this order:
1. **Plain-language layer:** why, and what the outcome will be, in words a non-technical reader can follow; no
   file paths or method signatures.
2. **Technical layer**, as this literal template, every field labeled exactly:
   - **Topic:** one line, what is done and where: the file or place in plain words, with its full path.
   - **Agent:** yes or no, whether the action is dispatched to an `Agent` call at all.
   - **Model:** the model name (e.g. `haiku`, `sonnet`) when Agent is yes, otherwise `—`. Default to yes and
     `haiku` whenever the Haiku rule above is satisfied; direct execution only under its exception, never because
     the change feels small or its content is already in context.
   - **Input:** what the action starts from, in words a non-technical person can follow: what the file or place
     is for and holds now, with its full path.
   - **As it was:** how things are now, in such words; the exact current text only where it helps; any side
     effect or follow-up step is named here.
   - **Result:** what will be there afterwards, in such words, with the exact new text, value, method signature
     or SQL.
3. **Checks**, before the question: one short table `Checked | Result`, one line per source (OK, or what was
   found and what changed). It holds the author's own check and the findings of a review the owner asked for.
   - Before a plan, patch or proposal is put up, check it against the module rules and this file, the decision
     records (through the ADR index), the project's best practices and, where the topic has established external
     guidance, named external sources; fix what fails.
   - Investigate every point marked unknown until it is answered before the plan is put up; one only the owner
     can answer is named, with why.
   - List only sources read or searched in this work, never from memory; leave out one that does not apply;
     state a check that could not be done as not done. Applying an already approved and checked patch needs no
     new table.

Example:
> **Plain-language:** The activity tab shows the wrong reviewer, so admins can't tell who approved a change.
> The correct name will show.
>
> **Topic:** In `/full/path/File.java`, the method that loads the media activity gets a new name and one more input.
> **Agent:** yes
> **Model:** haiku
> **Input:** `/full/path/File.java`, the class that builds the activity tab; it loads one user's activity items.
> **As it was:** the method is called `getMediaActivity` and takes only the user's id.
> **Result:** `merge(Long userId, List<ActivityItemDto> baseItems)`, the same method renamed, with the base items
> passed in.
>
> | Checked | Result |
> |---|---|
> | (one row per source actually read or searched) | OK, or what was found and changed |
>
> Do you approve this plan?

**Plan review on request.**
- A plan is shown with the question whether the owner approves it; a literal "yes" approves it as it stands.
- When the owner asks for a review ("do the review", `/review-plan`; the request approves the dispatch), the
  `plan-approval-reviewer` agent gets the request and the plan, not the author's conclusions.
- Its report has a work table with evidence (a quoted line or file line, or the web query and URLs): spot-check
  the quoted lines and show the table.
- Fix the plan by the findings, show them in the checks table (a rejected one with its reason), then the corrected
  plan and one question: whether the owner approves it.
- A materially changed plan is reviewed again only when the owner asks.

Present the layers and the checks table, then **STOP and wait for explicit confirmation** before executing.

**What counts as approval.**
- Only a direct answer to a direct question you literally asked; never inferred from tone, detail or
  instructiveness. Without a question and a "yes" to it, approval is not granted.
- A message that confirms understanding, clarifies scope or explains why is not approval, however specific or
  directive.
- A directive ("do X", "make it like Y") in reply to your question is not a "yes": ask it again if needed.
- A broad approved task does not approve its sub-changes: each needs its own plan with the technical layer (exact
  file, method, behavior) and its own question.
- Confirming a result (a test passed, a fix looks right) approves that fact only, never the follow-up step
  (bookkeeping, moving a file, updating an index): ask separately.
- The approval hook of `.claude/settings.json` only skips a re-prompt; it changes no rule here.

## Module Import Rules
**No direct imports between sibling modules.** `platform-commons` and the shared libraries are not siblings; a
module's own rules may still restrict them.
- Starters must not import from marketplace or from each other.
- Marketplace may import from starters only through `platform-commons` contracts (Ports, Hooks, DTOs), never
  their internal impl classes (util, service, repository).

## Language
All repository content must be in **English**: code comments, Javadoc, README files, commit messages,
Playwright test descriptions and any other checked-in text.

## Tests: the lowest level that can see it
- A thing is checked at the lowest test level that can see it; a browser test is only for what only the browser shows.
- After fixing a bug, cover every affected flow this way before marking the task complete; each test fails without
  the fix.
- Tooling (a script, a hook, a CI definition) with no test file of its own is shown fixed by the failing case now
  passing; a test written only for that proof is not kept.

## Reports and reviews

### Out-of-scope-but-valid findings — propose adding to the standing deferred-findings bucket, never drop silently
- A finding that is real and worth fixing but too large for the current batch or PR (a new abstraction, an
  architectural or cross-module change) is neither silently skipped nor fixed outside the approved scope.
- At the end of the review, propose it as a new entry of the `backlog/tasks/` file that covers
  "deferred oversized review findings", saying what it covers and why it does not fit, and write it only after
  approval.
- No new task file per finding, which would scatter them; a finding gets its own task only when it is picked up
  and sized.

### Final reports — no file-by-file diff table
In autopilot's final report and every end-of-task summary, say in plain words what was done, give test results
with counts and the decisions on review findings. No table or list of changed files: the user reads the diff.

### Final reports record real operational data in a fixed, mechanically-parseable block
Show the task file's `## Operational notes` block in the chat final report too; its keys and how to fill them are
in `.claude/rules/backlog-tasks.md`. A review or documentation-sync run adds its `### Coverage` line to that
block, copied from its agent's report.

### Review-skill effort level
- A review skill runs at its default level unless the user names one; never change it silently for cost, habit or
  a hunch. Deviate only when the change's own size or risk obviously justifies it (a one-line typo fix, a
  cross-module rewrite), never as a routine cost-saving move.
- A change to what the user sees (theme CSS, page templates) is never low-risk by the size of its diff alone.
- State the level that ran in every report.

## Definition of Done
A feature or fix is complete only when all of these hold:
- The relevant full suite is green: `bash scripts/build-and-test.sh --unit --integration` always, and the full
  Playwright `e2e --full --ux` scenario too when the change touches UI-visible behavior. `/ci`
  (`bash scripts/ci.sh`) runs the whole chain in one pass; its stages are listed in the header of
  `scripts/ci/run.sh`.
- An architectural change has its decision record (`CLAUDE.md` "Architectural Decisions Log"): a new one, or a
  change in place with its `History` line, written through `/record-decision`, never by hand.
- The task is closed as `.claude/rules/backlog-tasks.md` "Task Lifecycle" defines.

## After Interruption
After [Request interrupted by user], full stop: nothing more (no tool call, continuation or fix) until the user's
next explicit message.

## Error Reporting
- When a script or command fails, read its output at once and show the actual error lines in chat.
- Report any real problem (a bug, an inconsistency, a failed assumption) as soon as you find it; establish the
  root cause first only if that is quick, then stop and report before going on.

## Investigation & Review Discipline
- **Apply the whole standard.** An invoked skill or standard brings every rule into scope, not only the obvious
  one. Accurate is not compliant: check structure and placement rules too, above all the highest-priority ones.
- **No verdict of your own before independent verification.** When a review process has a separate verifying step,
  gather only the facts that brief it; do not reason toward, narrate or state your own tentative verdict first.
- **Do the action you are told to do.** Told to run a tool, skill or script, run exactly that one; if it seems
  unnecessary, say so and ask before skipping it, never silently substitute your own alternative. A question or
  complaint is different: verify with real data before answering. While the owner complains or says they did not
  understand, answer and start no further change until you have asked and got a yes.
- **For what a view shows, read its data source,** when the view is generated directly from it with no additional
  transformation; check visually only when the rendering itself (layout, clarity) is the question.
- **No expensive regeneration or verification after a pure bookkeeping edit** (a list's priority, a status
  field); run it when the edit changes what a generator reads or what the user is about to view through the tool.
- **Ground a design complaint in data.** Measure (callers by grep, the diff, counts) before proposing, then offer
  several concrete options with trade-offs, not one predetermined solution, mark the one you recommend and name the
  record that bears on it, if one does; the choice is the owner's.
- **Check recorded decisions before offering options:** search the decision records (through the ADR index, only
  the matching entries), the module rules and closed tasks for a decision already made on the same question.
  Outside a design complaint of the owner, apply it instead of asking again, rank the rest against the code-quality
  goal, recommend one with the reason, and ask only when the alternatives differ in something records and quality
  cannot settle, such as a product or policy choice, and name that difference.
- **A test that fails after a change that can affect what it exercises is the change's fault** until the same test
  also fails without it: run it on the state before the change. Earlier flakiness of that test proves nothing.
- **No workarounds: fix the root cause.** Never propose a hack that masks a symptom, however reasonable it looks;
  before proposing a fix, confirm it addresses the cause.
