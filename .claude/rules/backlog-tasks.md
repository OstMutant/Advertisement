---
paths: ["backlog/tasks/**", "backlog/completed/tasks/**", "backlog/BACKLOG.md", "backlog/completed/BACKLOG-ARCHIVE.md"]
---

## Task Lifecycle

### Filing a new task

Before filing a new ADR (`/record-decision`) or a new backlog task (`/new-task`), consult
`.claude/nav/adr-index.md` (if present) for an already-decided overlapping ADR — mandatory, not
best-effort. See `.claude/nav/README.md` for what the file is and how it stays current.

When filing a **new** task in `backlog/tasks/`:
- Always assign a `**Priority:**` and a `**When:**` line in the task file itself — never leave either blank/TBD.
- Always add it to `backlog/BACKLOG.md`'s Priority order table at a ranked position in the same
  operation, the tier following the legend at the top of that file — a new task is never left
  unranked pending future triage.

### Closing a task

When a task in `backlog/tasks/` is resolved (the fix is implemented and verified) and closing it is
approved, as part of the approved plan or asked separately, close it in one operation; until then the
report names it as waiting to be closed.
- Move the file to `backlog/completed/tasks/`.
- Remove its row from `backlog/BACKLOG.md` and add a one-line `✅ Done (date): ...` entry to
  `backlog/completed/BACKLOG-ARCHIVE.md` under the relevant wave, in the same operation.
- Add 1 to `**Applied:**` in every ADR of its `adrs_referenced` line not marked `new` (a `new` one got its 1 when it
  was created), one count per task however many times the ADR is cited (adding `**Applied:** 1` right after
  `**Status:**` where the line is absent), then regenerate `.claude/nav/adr-index.md`. Only creation writes the number
  and only this step raises it.
- Merge a note of the task's `### Commands used` that teaches something new into `good_for` or `not_good_for` in the `metadata` of that command's file, or into its row of
  [`.claude/commands/README.md`](../commands/README.md) for a command with no file there; then, with the task file
  already moved, run `bash .claude/nav/scripts/generate-command-tables.sh`, which sums the counts.

## Task structure tree

Every task file carries a `## Structure and status` section right after `## Approach`: the task
as a tree, from the whole to the specific, one node per line, numbered `1`, `2.1`, `2.3.2`. It is
the single source of the task's structure and status, so `## Approach` carries the design (how,
why, options) and no status or log of done work. The numbers are the tree's own; plan items
elsewhere in the file are cited as "Approach item N".

A status mark ends each node: `✅` done with its date and a one-line result, `◐` partly done with
the count (`4 of 9`), `⬜` not started. Every unit of work belongs to a node: work that fits none
gets a new node first, in the right place; a name invented during a working session never replaces
a node. A node is marked in place in the same operation as the work it records.

When the user asks where a task stands (what is done, what is left, what comes next), answer with
this tree: the whole tree or the branch the question concerns, each node with its number and
status mark. Add side findings or open decisions only when they block the next node.

## Task file operational notes

Every task file carries an `## Operational notes` block from the moment it is created (`/new-task`
writes it with `n/a`/`none` values). Update its lines during the work as each fact becomes known
— an ADR that shaped a decision, an Agent call, a script run — never reconstructed from memory at
the end. Entries are real observations from the real task, not a synthetic exercise, and not free-form prose (a
later aggregate pass greps/parses this across many task files, the same way `## ADR-NNN:` +
`**Status:**` makes `DECISIONS.md` mechanically indexable — inconsistent formatting defeats that).
Fixed key: value lines, one key per line, `n/a` for anything that doesn't apply to this task:

```
## Operational notes
- token_cost_review: <tokens summed from Agent-tool review-purpose calls, or n/a>
- token_cost_research: <tokens summed from Agent-tool research/investigation calls, or n/a>
- token_cost_verification: <tokens summed from Agent-tool verification/testing calls, or n/a>
- review_signal_ratio: <CONFIRMED/PLAUSIBLE findings that survived verification> / <total candidate findings raised across all finder angles>, or n/a if no /code-review ran this task
- context_loading_task_type: <the matching .claude/nav/context-loading.md row, or n/a>
- context_loading_consulted: <yes/no/n/a>
- context_loading_matched: <yes/no/n/a — did the actual read pattern match that row's guidance>
- flows_situation: <short phrase describing the situation, or n/a>
- flows_chosen: <the command/skill actually used, or n/a>
- flows_matched: <yes/no/n/a — did it match .claude/nav/flows.md's recommendation for that situation>
- haiku_decomposition_used: <yes/no/n/a — did this run's implementation phase (autopilot step 2) or /sync-docs diff-mode's parallelization dispatch Haiku per the eligibility criteria in those commands, or n/a if neither applies>
- haiku_decomposition_dispatch_count: <N Haiku dispatches used for this purpose, or n/a>
- haiku_decomposition_rework_needed: <N dispatches whose output needed a correction after verification> / <N total such dispatches>, or n/a
- adrs_referenced: <ADR-NNN (module), ADR-MMM (module) new, ... every ADR that actually shaped a decision or was followed in this task, in that exact key shape, `new` after one this task created, or none — merely reading an ADR does not count>

### Agent calls
- <purpose> | subagent_type=<X> | tokens=<N> | tool_uses=<N> | duration_s=<N> | mode=<foreground|background> | batch=<parallel-group-id or solo>
(one line per Agent-tool invocation this task made; omit the whole subsection, not empty, if none)

### Script/command runs
- <script + args> | duration_s=<N> | mode=<foreground|background> | result=<pass|fail|n/a>
(one line per scripts/*.sh invocation this task made; omit the whole subsection, not empty, if none)

### Commands used
- <command> | uses=<N> | failed=<N> | note=<one line: where it helped or failed, or n/a>
(one line per slash command, project or built-in, run on this task's work: its slash name without arguments, how many times it ran, how many runs failed (errored, were blocked or gave nothing usable) and a one-line note; the counts are real observations, not estimates; omit the whole subsection, not empty, if none)

### Review angle yield
- <finder angle name> | survived=<N> | total_candidates=<N> | tokens=<N>
(one line per finder angle from that /code-review run — this is what review_signal_ratio's
aggregate is computed from; omit the whole subsection, not empty, if no /code-review ran)

### Coverage
- <review|sync-docs> | scope=<scope> | in_scope=<N> | covered=<N> | not_covered=<N> | not_covered_list=<item (reason); ..., or none> | confirmed=<N> | rejected=<N> | corrected=<N> | level=<effort level or n/a>
(one line per review or documentation-sync run on this task's work, copied from that run's own agent report, never reconstructed; omit the whole subsection, not empty, if none)
```

Token totals are never a full accounting — the main thread's own token usage is not collected into
this block, state that as context if asked, not inside the block itself (keep the block just the key: value lines, nothing
else, so parsing stays trivial). See `.claude/commands/sync-docs.md`'s Full Audit Mode for where
this data gets aggregated and acted on.

**`review_signal_ratio`** exists to answer, over time and across many tasks, whether a given
`/code-review` effort level actually pays for itself — a low ratio sustained across many runs is
evidence a lower effort level (fewer finder angles, less exhaustive verification) would have found
the same real bugs for less cost; a high ratio is evidence the current level is well-calibrated.
Compute it honestly from the real counts of that run, not a rounded guess. The per-angle
**Review angle yield** breakdown exists specifically so this decision can be made per-angle, not
just for the review process as a whole — an angle that's consistently expensive and low-yield
across many tasks is a candidate to drop or narrow; an angle that keeps finding real bugs
regardless of cost stays. Never drop an angle from one run's data alone.

**`haiku_decomposition_rework_needed`** exists to answer, over time, whether dispatching Haiku
per-unit for autopilot's step 2 (or `/sync-docs` diff-mode's parallelization) — no count or size
threshold, per the standing Haiku-dispatch rule — is actually safe to keep doing with no gate at
all: a high rework rate (corrections needed after verification) would be real evidence that a
threshold is needed after all (some dispatches are getting work that still needed judgment); a
low/zero rate confirms per-unit dispatch with no threshold is working as intended. Compute honestly
per run, same discipline as `review_signal_ratio` — never skip recording a rework event just
because it was caught and fixed quickly.

**`adrs_referenced`** exists to answer, over time, which ADRs are actually load-bearing — applied
in real work — versus ones nobody has used since they were written. `/record-decision` appends the
ADR it creates, marked `new`, to the current task's line itself and writes `**Applied:** 1` into that new ADR;
closing a task adds the other counts, see "Closing a task". `.claude/nav/scripts/generate-adr-index.sh` only
collects that line into an `Applied` column on the generated index (blank when absent, never 0); a consistently-zero count across many tasks is a
signal that ADR is a candidate for lower-priority upkeep (not automatic deletion — some decisions
are rarely touched specifically because they're settled), while a high count marks one worth
keeping especially precise and current.

**`Commands used`** is what `.claude/nav/scripts/generate-command-tables.sh` sums, over closed tasks, into the **Uses** and **Failed** columns of [`.claude/commands/README.md`](../commands/README.md); the fixed key=value form keeps the lines readable by it and by the audit step of `/sync-docs`.

**Agent calls vs. Script/command runs — different metrics, don't conflate them.** Every Agent-tool
task-notification carries real `<usage>` data (`subagent_tokens`/`tool_uses`/`duration_ms`) — use
it verbatim, don't estimate. Scripts (`build-and-test.sh`, `deploy-and-run.sh`, `playwright.sh`, etc.) are not
LLM calls and have no token cost of their own — never invent one; only record their real wall-clock
duration and pass/fail result. Main-thread (this conversation's own) token usage is recorded per
request in the session transcript (`message.usage` in `~/.claude/projects/<project>/<session>.jsonl`)
and in Claude Code's opt-in OpenTelemetry export, but nothing sums it per task — do not estimate
it; the `token_cost_*` fields above stay Agent-only for this reason.

**Coverage** exists to answer, over time and across tasks, how much each review or documentation-sync run checked and how much it left out. Every agent that reviews, audits or syncs ends its report with exactly one `Coverage:` line in the shape of the template above, naming each item it did not cover and why; the main thread copies that line into the task file's `### Coverage` subsection when the run ends. `confirmed` and `rejected` count review findings (`n/a` for a documentation sync); `corrected` counts the documents or code lines changed because of the run (0 until the corrections are applied). The audit step of `/sync-docs` sums `covered` and `not_covered` per kind of run across tasks, the same way it computes `review_signal_ratio`.
