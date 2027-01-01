---
metadata:
  good_for: 'Filing a new request without leaving it unranked.'
  not_good_for: 'Re-opening a settled decision; the ADR index is checked first.'
---

Scaffold a new tracked task in `backlog/tasks/` from the standard template, then rank it in
`backlog/BACKLOG.md`'s priority table.

Usage: /new-task <short description or title>
Example: /new-task UserPickerField pagination bug with CallbackDataProvider offset math

Steps:
0. Check `.claude/nav/adr-index.md` (if present) for an already-decided ADR overlapping this request —
   mandatory, before drafting. Do not file a task that re-opens a settled decision without
   noting it.
1. Determine the prefix (default `improvement` — the dominant convention; use `goal` only if the
   user explicitly frames this as a new capability/epic rather than a fix/improvement, or `feature`
   only if the user explicitly says "feature"). Determine the next available number by scanning
   both `backlog/tasks/*.md` and `backlog/completed/tasks/*.md` for the highest `<prefix>-NNN`
   across all prefixes seen (numbers are a single shared sequence, not per-prefix) and incrementing.
2. Slugify the title into a filename: `backlog/tasks/<prefix>-NNN-<kebab-case-slug>.md`.
3. Fill the template using what you already know from the current conversation — do not leave
   placeholder text for fields you can reasonably infer:
   ```
   # <prefix>-NNN: <title>

   **Type:** <improvement|bug|feature — one line, inferred from context>
   **Module:** <module(s) affected, as file paths — verify these exist before writing them, per
     the general "verify before recommending" rule>
   **Priority:** <low|medium|medium-high|high — see step 5, must not be left blank>
   **When:** <independent, no blockers — OR — blocked on [other-task](path.md) — explain why>

   ## Current state

   <what exists today, stated neutrally as fact — no judgment yet. Grounded in specifics already
     discussed: file/line references, verified against actual source if this session has already
     read the relevant files>

   ## Why change

   <what's wrong with the current state, or what need it fails to meet — the motivation>

   ## Expected benefit

   <the concrete, ideally measurable improvement to the system if this is done — not a restatement
     of "why change", but what actually gets better and for whom/what>

   ## Approach

   <concrete way(s) to get there — more than one option with trade-offs where a real choice
     exists, not just a single unexamined path>

   ## Structure and status

   <the task's tree per `.claude/rules/backlog-tasks.md` "Task structure tree"; every node `⬜` at creation>

   ## Related

   <cross-references to related tasks/ADRs/CLAUDE.md sections already surfaced in conversation>

   <the empty `## Operational notes` block exactly as `.claude/rules/backlog-tasks.md` defines it (`Read` it first: on a `Write` the path rule loads only afterwards), every key at
     `n/a` and `adrs_referenced: none` — updated during the work, never left for the end>
   ```
   If the conversation so far doesn't have enough concrete detail for these sections (e.g. the
   user just said a short title with no discussion), read the relevant source first (per this
   project's established pattern in every task filed so far this session) rather than writing a
   vague placeholder — verify claims against actual code before committing them to the task file.
4. Present the drafted file content and wait for confirmation before writing (per the Approval
   Rule in `.claude/rules.md`) — unless the user's `/new-task` invocation already came after an
   explicit "so, roby"/"yes, do it" for this exact content in the current conversation, in which
   case write directly.
5. Assign a Priority (mandatory — see `.claude/rules/backlog-tasks.md` "Task Lifecycle": every new task needs
   both a `**Priority:**` line and a ranked row in `BACKLOG.md` in the same change, never left for
   later triage). Judge the tier by the legend at the top of `backlog/BACKLOG.md`.
6. Insert a new row into `backlog/BACKLOG.md`'s Priority order table at the position matching that
   tier (near similarly-tiered existing rows).
7. Report the created file path and its assigned position in the priority table.
