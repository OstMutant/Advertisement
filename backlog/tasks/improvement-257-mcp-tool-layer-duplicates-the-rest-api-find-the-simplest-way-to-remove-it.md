# improvement-257: Simplify the MCP tool layer, and measure on it whether three model tiers pay off

**Type:** improvement (research first, then one implementation task chosen from its result; plus a measurement of model tiers on this same work)
**Module:** `marketplace-mcp/src/main/java/org/ost/mcp/tools/`, `marketplace-mcp/src/main/java/org/ost/mcp/rest/RestApiClient.java`, `marketplace-rest-api`, `.claude/rules.md`, `.claude/rules/backlog-tasks.md`, `.claude/commands/deep-research.md`, `.claude/commands/autopilot.md`, `.claude/commands/sync-docs.md`, `.claude/agents/research/deep-researcher.md`
**Priority:** low
**When:** independent, no blockers; line A (MCP) and line B (measurement) run in parallel

## Current state

- The MCP module has 71 tools in 12 classes, about 1800 lines in total.
- Each tool is a hand-written wrapper: its name equals the REST `operationId`, it carries an agent-facing description, a parameter list with descriptions, one REST call through `RestApiClient` with the caller's own API key, and result shaping in `ToolResults` (paging as `items`/`totalCount`/`page`/`hasMore`/`nextPage`, the ETag, readable 401/429/412 errors).
- The module depends on no project module and calls the REST API over HTTP.
- The decision record "The MCP server is a separate module with no project dependencies that wraps the REST API over HTTP" (in `marketplace-app/DECISIONS.md`) rejected three alternatives: tools generated from the OpenAPI specification (generated tools cannot carry the paging and error shaping), a module on top of `marketplace-orchestrator` (it would repeat authorization and rate limiting), and a separate service.
- Consequence: a REST contract change is also an MCP change, made by hand.
- Drift already found by the documentation sweep: five tool descriptions where two sentences were joined without a space; descriptions that state REST behaviour nobody verified (what `deleteUser` cascades, the feedback edit window, which 401 an API-key call returns).
- Quick read-only check on 2026-11-15 (estimates, not measured):
  - springdoc has an MCP module (`springdoc-openapi-starter-webmvc-mcp` 3.2.0, released 2026-10-24). It scans controllers rather than the OpenAPI document; its forwarding of the caller's key is unverified.
  - Infobip `openapi-mcp` (MIT, Spring Boot 4.1 and Spring AI 2.0, version 1.1.1 released 2026-11-09, under two weeks old) reads a live OpenAPI URL and forwards the inbound Authorization header. Its README does not cover If-Match taken from an argument, the 429/412 mapping, or list reshaping.
  - Spring AI itself has no OpenAPI-to-tool support.
  - A hybrid (generated tools plus hand-written shaping) would remove about 15-25% of the lines.
  - A contract test would be about 100-200 lines.
- The written rule in `.claude/rules.md` sends well-specified mechanical work to a Haiku agent. Its decision record is "`/autopilot` step 2 and `/sync-docs` diff-mode apply the standing per-unit Haiku-dispatch rule, with rework-rate metrics to validate it" in `.claude/DECISIONS.md`.
- The deep-researcher agent is defined to run on Opus.
- The review pipeline verifies findings in a separate step.
- In practice Sonnet is used for tests and for rewrites that need design or verification, but no written rule says so.
- Operational notes record tokens per agent call, `haiku_decomposition_dispatch_count` and `haiku_decomposition_rework_needed`. They record no model per agent call and no rework per model.
- Data from the documentation sweep of [improvement-256](../completed/tasks/improvement-256-unfinished-checks-rules-that-cannot-fail-test-helpers-dead-pointers-full-doc-sync.md) (83 agent calls):
  - 70 Haiku calls: 10.3 million tokens, 147 thousand on average, 8 corrections needed after verification, several false findings in read-only audits;
  - 13 Sonnet calls: 1.3 million tokens, 103 thousand on average.
  The two groups did different work, so the figures are not comparable.
- The environment lists Haiku 5.5, Sonnet 5.5, Opus 5.5 and Fable 5.2. The capabilities and prices of Fable are not known to the project.

## Why change

Tool names, parameter lists and descriptions exist twice, once in the REST API and once in the MCP layer. Every REST change needs a manual MCP change, and the descriptions drift from the real behaviour.

No written rule says which model tier does which kind of work, and no data exists to decide.

## Expected benefit

- Fewer places to edit per REST change, and parameters and descriptions that cannot drift from the REST contract.
- Data to decide whether the model tiers pay off, and whether to write a rule for them.
- Lower cost where a cheaper tier is enough; fewer corrections where judgment is needed.

Measured by: lines of tool code, places to change per REST contract change, drift findings per documentation audit, and model, tokens, duration and corrections per agent call (collected in Operational notes).

## Approach

- **Line A, MCP:** A1 deep research, topic `mcp-simplify`, run with `/deep-research` on Opus as the command defines, answering four questions: whether the MCP layer should stop going through REST and call the services in process (the rejections of the decision record are re-tested); whether something standard avoids the duplication (the springdoc MCP module, Infobip `openapi-mcp`, Spring AI features, others); regeneration instead of checking (a build step that regenerates the tool metadata from the OpenAPI document, with the descriptions and result shaping kept in one small hand-written table, and its cost); any other option the researcher finds. Every option states what gets simpler (lines of code, places to change per REST change), the cost of the first implementation and of upkeep, its risks, and a ranking by simplification. Every option must meet: the caller's own API key is forwarded; the ETag is sent as `If-Match`; the paging shape stays as it is; 401, 429 and 412 stay readable; tool names equal the `operationId`; no dependency on project modules, unless the research justifies changing that. A2 choose from the human-readable plan of the research and file the implementation as its own task. A3 implement the chosen option; a contract test that only checks the tools against `/v3/api-docs` is protection and a fallback, not the goal. A4 close with the measured gain (lines of tool code, places to change per REST change).
- **Line B, measurement on this work:** B1 every agent-call line in this task's Operational notes also names the model and records tokens, duration, the number of corrections needed after verification, and a one-line usefulness verdict. B2 if worthwhile, run the same research brief from A1 on a second model (Fable) for comparison; its cost is decided after the Opus run's cost is known; the public prices and capabilities of the models (what Fable 5.2 is, where it wins) are collected as part of B2, not as a separate research. B3 at the end, compare the data and decide whether to write a rule for three tiers: Haiku for exact edits and mechanical search; Sonnet for checks against code, tests and migrations; Opus or Fable for research with a design choice, final verification and new decisions. If yes, file that rule change as its own small task. B4 change no rule in `.claude` from this task before B3.

## Related

- Decision record "The MCP server is a separate module with no project dependencies that wraps the REST API over HTTP" in [`marketplace-app/DECISIONS.md`](../../marketplace-app/DECISIONS.md).
- Cross-listed MCP decisions in [`docs/api-collections/DECISIONS.md`](../../docs/api-collections/DECISIONS.md).
- [`.claude/DECISIONS.md`](../../.claude/DECISIONS.md): the Haiku-dispatch record ("`/autopilot` step 2 and `/sync-docs` diff-mode apply the standing per-unit Haiku-dispatch rule, with rework-rate metrics to validate it") and the usage tracking record ("Per-task ADR usage tracking, counted in each ADR's own `**Applied:**` line").
- [`.claude/rules.md`](../../.claude/rules.md): the rule "Well-specified mechanical implementation work defaults to a Haiku-model agent".
- [`.claude/commands/deep-research.md`](../../.claude/commands/deep-research.md).
- [`.claude/rules/marketplace-mcp.md`](../../.claude/rules/marketplace-mcp.md), [`.claude/rules/marketplace-rest-api.md`](../../.claude/rules/marketplace-rest-api.md) and [`.claude/rules/backlog-tasks.md`](../../.claude/rules/backlog-tasks.md) (the Operational notes block).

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
