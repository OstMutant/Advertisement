# improvement-273: AI development workflow: four ideas (acceptance by plan criteria, measurement, JSON handoff, progress check)

**Type:** improvement — ideas only, working process; nothing is designed or approved yet.
**Module:** `.claude/commands/` (`autopilot.md`, `deep-review.md`, `sync-docs.md`), `.claude/agents/`, `backlog/research/<topic>/progress.md`, `.claude/rules/backlog-tasks.md` (Operational notes); a script for the measurement.
**Priority:** idea — not designed or approved; kept near the top of the list by the owner.
**When:** independent; the approval-gate idea of [improvement-215](improvement-215-approval-gate-requires-template.md) is related but stays its own task.

## Current state

Planning is done by `deep-researcher` (`plan-human.md`, `plan-machine.md`, `progress.md`), implementation by `/autopilot`, review by `/deep-review` with a separate verification step. Agent results are free text: the `Coverage:` line and the `file:line -- VERDICT -- evidence` lines are read back by pattern, and the token counts of a task were collected from the session record. Closed tasks carry an `## Operational notes` block (tokens, `review_signal_ratio`, Haiku dispatches).

## Why change

The parts work but are joined by hand: acceptance is not tied to criteria written in the plan, the data of the notes blocks is not aggregated outside `/sync-docs --full-audit`, results of agents are scraped from text, and it is not verified that `/autopilot` keeps `progress.md` current for a restart after a context loss.

## Expected benefit

An acceptance gate that checks the plan's own criteria; measured instead of felt cost and quality of the workflow; fewer parsing errors between agents and commands; a verified way to resume a long task.

## Approach

Four independent ideas, each small and to be sized before it is taken:

1. **Acceptance by the plan's criteria.** `/deep-review` (or its verification step) checks the result against the acceptance criteria recorded in the plan (the step table), not only for defects; no new agent.
2. **Measurement on existing data.** A script aggregates the `Operational notes` of the closed tasks (tokens by purpose, `review_signal_ratio`, rework of Haiku dispatches); no benchmark is invented.
3. **JSON handoff, narrowly.** Findings and coverage only, as two shared schemas for `/deep-review` and `/sync-docs`, written to a file next to the human report and validated by a small `python3` script (`jq` is not installed here); reports, plans and decision records stay text.
4. **`progress.md` check.** Verify that `/autopilot` updates `progress.md` after every step so a new session can tell what is done, tested and active; fix the gap if there is one.

## Related

- [improvement-215](improvement-215-approval-gate-requires-template.md) — approval bound to the plan; a file write through `Bash` against the approval hook.
- [improvement-223](improvement-223-improvement-ideas-collection.md) — the collection bucket for ideas; this one was filed as its own task at the owner's request.
- The agentic JSON output envelope of the scripts is recorded in the decisions of `scripts` (check it before designing the schemas).

## Operational notes
- token_cost_review: n/a
- token_cost_research: n/a
- token_cost_verification: n/a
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
