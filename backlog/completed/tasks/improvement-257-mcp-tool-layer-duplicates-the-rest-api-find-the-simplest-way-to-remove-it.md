# improvement-257: Web-chat assistants fill the catalogue through the MCP server (umbrella task)

**Type:** improvement (umbrella: it coordinates improvement-258, improvement-259, improvement-260 and improvement-261, and measures on this work whether three model tiers pay off)
**Module:** `marketplace-mcp/src/main/java/org/ost/mcp/tools/`, `marketplace-mcp/src/main/java/org/ost/mcp/rest/RestApiClient.java`, `marketplace-rest-api`, `.claude/rules.md`, `.claude/rules/backlog-tasks.md`, `.claude/commands/deep-research.md`, `.claude/commands/autopilot.md`, `.claude/commands/sync-docs.md`, `.claude/agents/research/deep-researcher.md`
**Priority:** high
**When:** independent, no blockers; it coordinates the tasks listed under "Work packages" below

## Outcome

The first research is done. Its decisions live in improvement-258 to improvement-262, and those tasks carry all further work. The model measurement of this task was not carried out and no task is filed for it. The walk-through acceptance moved into improvement-261.

## Goal

A person opens Claude, ChatGPT or Gemini in a browser, connects the site's MCP server from instructions published on the site, signs in once, and the assistant creates the person's profile and advertisements. The MCP server exists for AI assistants, while the REST API serves operations; the tool layer of the MCP server must therefore stay thin and must not duplicate the REST API.

Priority decided by the user on 2026-11-15. Tool names, parameter lists and descriptions exist twice today, once in the REST API and once in the MCP layer, so every REST change needs a manual MCP change and the descriptions drift from the real behaviour. The static API key does not serve web chats. Measured by: lines of tool code, places to change per REST contract change, drift findings per documentation audit, and model, tokens, duration and corrections per agent call (collected in Operational notes).

## Target scenario (the goal the work moves toward)

A non-technical person opens a web chat assistant (Claude, ChatGPT or Gemini in a browser), connects the site's MCP server from instructions published on the site, signs in once, and then says "make me a profile" or "make me an advertisement". The assistant asks for what is missing, looks up categories and cities (`listTaxons`), checks the data, calls `createProviderProfile` or `createAdvertisement`, receives validation errors (HTTP 400) as readable tool errors, fixes them and retries, and the profile or advertisement appears on the site.

What exists today (checked in the tool set on 2026-11-15): create, update, patch, delete and history tools for advertisements and provider profiles, taxon lookup, media upload and video link tools, registration, rate limits on writes (429 as a readable error), server-side validation and HTML sanitizing.

What is missing or unknown:

1. A connection and sign-in route that a web chat accepts without the user copying a key by hand (OAuth); the module accepts only a static bearer key.
2. Whether a web assistant can pass a photo attached in the chat into the upload tool (UNVERIFIED).
3. No moderation before publication for advertisements and profiles (the moderation queue covers feedback only), so mass filling by assistants opens the door to spam and to instructions hidden in pasted text; a decision is needed (limits on writes, a mark that an assistant created the entry, or a draft the person confirms).
4. The account must exist or be created (`registerUser`).
5. Published instructions or prompts on the site, and auto-discovery of the server from the site address (a server card under /.well-known); what the web clients actually read is UNVERIFIED.

Every phase and every option is judged by whether it brings this scenario closer without making the MCP layer heavier.

## Current state

- The MCP module has 71 tools in 12 classes, about 1810 lines in total.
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
- The first research (topic `mcp-simplify`) is finished; its findings are below.

## Work packages

| Work | What it does | Priority |
|---|---|---|
| [improvement-261](../../tasks/improvement-261-one-sign-in-system-for-the-site-ui-the-rest-api-and-web-chat-assistants.md) | One sign-in system for the site's UI, the REST API and web-chat assistants; holds the decisions on sign-in | high |
| [improvement-259](../../tasks/improvement-259-generic-openapi-mcp-engine-no-per-operation-code-serves-several-rest-apis.md) | Investigation first: a generic engine that builds the MCP tools from a catalog file, with no per-operation code, able to serve several REST APIs | medium-high |
| [improvement-260](../../tasks/improvement-260-rest-api-describes-itself-completely-and-writes-its-catalog-file-at-build.md) | The REST API describes itself completely and writes its catalog file during its own build | medium-high |
| [improvement-258](../../tasks/improvement-258-mcp-prompts-and-resources-carry-the-site-filters-and-the-creation-checklists-pilot.md) | Pilot of MCP prompts and resources that carry the site's filters and the creation checklists | low |
| [improvement-262](../../tasks/improvement-262-assistant-created-content-is-limited-marked-and-reviewable-spam-and-abuse-protection.md) | Protection against spam and abuse: a stricter limit, a mark on assistant-created entries, the chat client's confirmation of writes; depends on improvement-261 | medium-high |
| Model measurement | Records and compares models on the agent calls of this task and its sub-tasks (section below) | high (part of this task) |
| Acceptance walk-through | Walk through the target scenario with a real web chat client (section below) | after improvement-261 |

## Findings of the first research

Research topic `mcp-simplify`, done 2026-11-15; plan files in `backlog/research/mcp-simplify/`. Line counts after a change are estimates from reading the code, not measured.

**Why the duplication hurts.** Every one of the 71 REST operations is written twice: once as a controller method, once as a hand-written MCP tool (12 classes, 1515 lines in the tools package, 1810 in the module; about 2900 more lines of per-tool tests). A new REST operation touches 5 places by hand: the controller, a tool method, its tool test, the name list in `ToolNamesTest`, and an MCP Postman flow. Web chat assistants cannot use the site for writing at all: they do not send a pasted API key and expect a standard sign-in (OAuth).

**Options compared and ranking.** The research compared options A to G. A: build the tool list at startup from the live OpenAPI document with one generic handler and the wording in one text file (removes about 11 of 12 tool classes; Java in the module about 1810 to about 830 lines; per-tool tests about 2900 to about 400; places per REST change 5 to 2; all requirements met; left by hand: the multipart photo upload tool, about 10 hint overrides, the description text). A': the same from a committed OpenAPI snapshot regenerated by a script (5 to 3 places; risk of a stale snapshot). B: the springdoc MCP module plus an own wrapper (list filters sent empty, status, `ETag` and paging headers dropped, no file upload; module 3 weeks old). C: Infobip `openapi-mcp` (response headers never reach its filters, so paging and `etag` need a REST body change or a fork; arguments wrapped under `_params`/`_body`; released 6 days before). D: call the services in process (must rebuild key checks, write limits, `If-Match` checks and error mapping; adds project dependencies; the earlier rejection holds). E: build-time generation of Java tool classes (more machinery than A). F: one generic `callOperation` tool (fails "tool names equal `operationId`", worse agent accuracy). G: a contract test against `/v3/api-docs` (adds 100-200 lines, detects drift, removes none; fallback only). Ranking by simplification: A, A', B, E; G only as a fallback; C and F fail the requirements; D adds code. The proposal was A (about 1 day of agent work, no new dependency, every requirement kept through existing code). It beats the earlier estimate of 15-25 percent because the result shape, arguments and hints follow a rule read from the OpenAPI document and only the text stays, in one file (about 380 lines of text).

**Why the two ready-made libraries fall short.** The springdoc MCP module sends list filters (`categoryIds`, `adKinds`) empty (read in its source), drops status, `ETag` and paging headers, and has no file upload; fixing that means rewriting the request building, which is most of option A. Infobip `openapi-mcp` never passes response headers to its filters, so paging and `etag` would need a REST body change (excluded) or a fork; it wraps arguments under `_params`/`_body` and its own security filters overlap `/mcp`.

**Connection routes per client.**

| Route | Claude (web, desktop, mobile) | ChatGPT (web) | Gemini (web) | User effort | Site effort |
|---|---|---|---|---|---|
| Paste the API key into a header | Only an organisation Owner, in beta, one shared key for the whole organisation | Not supported ("cannot present custom API keys") | Not documented | Create a key, copy it, find a hidden setting | None |
| No sign-in (public reads only) | Supported | Supported | Not stated | Paste one address | None in principle: `/mcp` already lets a request without a key through and public REST reads need none (inferred from the code, not tried with a real client) |
| OAuth sign-in on the site (login and consent), client registers itself by DCR or CIMD | Supported (DCR and CIMD); one custom connector on the Free plan | Supported (CIMD preferred, DCR) in developer mode; plan limits for writes on Plus/Pro UNVERIFIED | DCR, or a client id typed by hand; US, 18+, personal account, English only; plan UNVERIFIED | Paste one address, click Connect, log in, approve | An authorization server, a consent page, two discovery documents, a sign-in gate on `/mcp` (estimate 3-6 days of agent work) |
| Auto-discovery from the site address (server card, domain catalogue, DNS record) | Not read | Not read | Not read | - | Drafts with competing paths; no client uses them (no source found) |
| Instruction page with a ready prompt | Works (user pastes it) | Works | Works | Copy and paste once | A page of text |

Recommendation (proposal): one pasted address plus one sign-in through OAuth on the site, with public reads allowed before sign-in ("lazy" sign-in, documented by Claude and ChatGPT), plus an instruction page on the site with the address and a ready prompt. The pasted-key route does not reach non-technical users in any of the three clients. Cost against the current static key: the key costs nothing more but only serves Claude Code and scripts. OAuth adds an authorization server (Spring Security 7 has one: its client registration endpoint is opt-in; CIMD is not supported yet and needs own code), a consent page, discovery documents, and a gate that answers a protected call without a key with HTTP 401 before the MCP layer runs; the server must also be reachable from the internet over HTTPS.

**Safety of letting assistants write.** The REST API checks ownership on every write, but an API key carries all rights of its owner, so an administrator who connects an assistant hands it administrator rights. Write limits exist (HTTP 429 per key). There is no moderation before publication for advertisements and profiles; mass creation and instructions hidden in pasted text remain open. All three clients ask the user to confirm write actions by default (Claude, ChatGPT and Gemini docs).

**Prompts and resources per client.** Claude documents tools, prompts and resources from remote servers; how a web user starts a prompt is UNVERIFIED. ChatGPT documents tools and the server's "instructions" text only. Gemini states only "standard MCP" (UNVERIFIED). A resource is read when the client or user chooses, so an assistant cannot rely on it; `listTaxons` stays the reliable way to turn a city or category name into a number. The cheapest portable carriers are the instruction page with a ready prompt and the server's instructions text (one setting, `spring.ai.mcp.server.instructions`, which exists in the installed Spring AI 2.0.2). Prompts and resources are worth only what the pilot in improvement-258 measures.

**Costs (estimates, not measured).** Option A: about 1 day, about 1.5-2 million tokens with the planned mix (mostly Sonnet, two Haiku steps); all on Haiku not advised because two steps need judgment on edge cases. Web-chat sign-in: 3-6 days, about 2.5-3.5 million tokens (one Opus design step, then Sonnet). Upkeep after A: one optional description line per new operation; the generic handler changes only when the REST API introduces a new kind of answer.

**Risks.** Startup depends on reading `/v3/api-docs` (fail fast). How springdoc 3.2.0 renders the filter objects of the list operations (`@ModelAttribute`) was not checked. Small visible changes for agents where today's result key differs from the rule (for example `getMySettings` returns `settings`, the rule says `item`). Ten POST operations are marked idempotent or destructive by hand and stay as override lines. A photo attached in a web chat may not reach the upload tool as base64 (UNVERIFIED). Gemini's custom apps are new and restricted (US, 18+, personal account); one developer reports its OAuth flow stopping after the callback.

**Five differences between the project's practice and best practice.**

1. Forwarding the caller's token unchanged: the MCP authorization specification (2025-11-25) says an MCP server must accept only tokens issued for itself and must not pass the received token on to an upstream API. The module forwards the `Authorization` header unchanged by design. With the static key this is outside the OAuth flow; once OAuth is added it is the forbidden pattern unless the MCP endpoint and the REST API are treated as one resource of one first-party authorization server. Following the specification costs a second token or a token exchange.
2. One tool per REST operation: Anthropic's guidance on writing tools for agents (2025-09-11) calls tools that merely wrap API endpoints a common error and recommends fewer, task-shaped tools. The project rule requires one tool per `operationId`, which also makes generation possible; task-shaped tools for the web-chat scenario would be hand-written.
3. Client registration: the draft MCP specification deprecates dynamic client registration in favour of client metadata documents, but Google documents only dynamic registration for Gemini; supporting all three clients needs both.
4. A readable 401 against the HTTP 401 that web chats need: the project keeps a REST 401 as a readable tool error, but for web chats to show a sign-in button a protected call without a key must be answered with an HTTP 401 by the `/mcp` layer before the MCP library runs. Both can hold: the gate only answers calls that carry no key.
5. The accepted decision record "The MCP server is a separate module with no project dependencies that wraps the REST API over HTTP" rejected generating tools from the OpenAPI document. Option A answers both recorded reasons, so choosing A supersedes that part of the record through `/record-decision`.

**Superseded by later decisions.** The tool layer is now to be built by a generic engine that reads a catalog file produced at the REST build (improvement-259 and improvement-260). This replaces the research's option A (live document read over HTTP at startup), its option A' (committed snapshot), its proposal to keep the agent-facing wording in one text file inside the MCP module. The research's own decisions 1 and 2 are answered by that direction; the sign-in decisions 5 to 8 are tracked in improvement-261; decision 3 (result keys that differ from the rule: keep today's keys through override lines, or accept the rule's keys) and decision 4 (one tool per operation or task-shaped tools) stay open or are working directions; decision 9 (protection against spam and abuse) is now its own task, improvement-262.

Rules every option must meet (from the brief): the caller's own API key is forwarded; the ETag is sent as `If-Match`; the paging shape stays as it is; 401, 429 and 412 stay readable; tool names equal the `operationId`; no dependency on project modules, unless a decision changes that. Every option states what gets simpler (lines of code, places to change per REST change), the cost of the first implementation and of upkeep, its risks, and a ranking by simplification.

## Decisions

Dated log, newest last.

- 2026-11-15: the target is web chats: assistants in a browser fill the catalogue for people.
- 2026-11-15: each module is for itself: the REST API knows nothing about AI, and the MCP module depends on no project module.
- 2026-11-15: the tool list comes from a catalog file produced during the REST build and read by the MCP module from the classpath by name at startup (a file read, no HTTP, no running REST); open question: how to produce it without a database and without starting the whole application (for example a test that starts only the controllers with springdoc and writes the file; the REST module has no such test today, UNVERIFIED); fallbacks: an interface for the catalog in a shared contract module, or reading the live document at startup.
- 2026-11-15: descriptions of operations and parameters live in the REST descriptions, written for any reader; the MCP side derives result-shape sentences by rule.
- 2026-11-15: a missing catalog never crashes the MCP server; a failed generation fails the REST build.
- 2026-11-15: sign-in decisions agreed with the user: the login works like a "log in with ..." button and the site's UI uses the same system; the pass is short-lived and for this site only; for a start the assistant reaches only the person's own content (tracked in improvement-261).
- 2026-11-15: where passes are issued is a working direction tracked in improvement-261; which actions the assistant sees is a working direction tracked in improvement-258.
- 2026-11-15: the decision "which actions the assistant sees" (small actions plus prompts, measure, add a large action only where assistants get lost) moved from improvement-261 to improvement-258, with the user's yes.
- 2026-11-15: protection against spam and abuse is filed as its own task, improvement-262; it depends on improvement-261 and holds the former decision 9 of the first research.

## Model measurement

Not carried out.

- For every agent call of this task and its sub-tasks, its line in Operational notes also names the model and records tokens, duration, the number of corrections needed after verification, and a one-line usefulness verdict. Today the notes record tokens per agent call but no model per call and no rework per model.
- Optionally run the same research brief on a second model (Fable) for comparison; its cost is decided after the cost of the first run is known. The public prices and capabilities of the models (what Fable 5.2 is, where it wins) are collected as part of this step, not as a separate research. The environment lists Haiku 5.5, Sonnet 5.5, Opus 5.5 and Fable 5.2; the capabilities and prices of Fable are not known to the project.
- At the end, compare the data and decide whether to write a rule for three tiers: Haiku for exact edits and mechanical search; Sonnet for checks against code, tests and migrations; Opus or Fable for research with a design choice, final verification and new decisions. If yes, file that rule change as its own small task.
- Change no rule in `.claude` from this task before that decision.
- Background: no written rule says which tier does which kind of work. The written rule in `.claude/rules.md` sends well-specified mechanical work to a Haiku agent (its decision record is "`/autopilot` step 2 and `/sync-docs` diff-mode apply the standing per-unit Haiku-dispatch rule, with rework-rate metrics to validate it" in `.claude/DECISIONS.md`). The deep-researcher agent is defined to run on Opus, the review pipeline verifies findings in a separate step, and in practice Sonnet is used for tests and for rewrites that need design or verification.
- Data from the documentation sweep of [improvement-256](../completed/tasks/improvement-256-unfinished-checks-rules-that-cannot-fail-test-helpers-dead-pointers-full-doc-sync.md) (83 agent calls): 70 Haiku calls used 10.3 million tokens (147 thousand on average) and needed 8 corrections after verification, with several false findings in read-only audits; 13 Sonnet calls used 1.3 million tokens (103 thousand on average). The two groups did different work, so the figures are not comparable.
- Expected benefit: data to decide whether the model tiers pay off; lower cost where a cheaper tier is enough; fewer corrections where judgment is needed.

## Acceptance

Moved into improvement-261 as its completion criterion.

Walk through the target scenario with at least one real web chat client: connect, sign in, create a profile, create an advertisement, hit one validation error and recover. Not before improvement-261 is done. Locally only Claude Code against a local app can be driven (see "Testing locally" in [improvement-258](../../tasks/improvement-258-mcp-prompts-and-resources-carry-the-site-filters-and-the-creation-checklists-pilot.md)).

## Status of the first research

Done. The plan's decisions 1 to 3 are answered, decisions 5 to 7 are agreed with the user (tracked in improvement-261), and decisions 4 and 8 are working directions; decision 9 is its own task. Left to do: an entry in `backlog/research/tools/observations.md` (23 minutes, 19 steps, 27 sources, no warnings, about 285 thousand agent tokens), and removing the folder `backlog/research/mcp-simplify/` only with the user's explicit approval after the investigation of improvement-259 stops referring to it.

## Related

- [improvement-258](../../tasks/improvement-258-mcp-prompts-and-resources-carry-the-site-filters-and-the-creation-checklists-pilot.md), [improvement-259](../../tasks/improvement-259-generic-openapi-mcp-engine-no-per-operation-code-serves-several-rest-apis.md), [improvement-260](../../tasks/improvement-260-rest-api-describes-itself-completely-and-writes-its-catalog-file-at-build.md), [improvement-261](../../tasks/improvement-261-one-sign-in-system-for-the-site-ui-the-rest-api-and-web-chat-assistants.md), [improvement-262](../../tasks/improvement-262-assistant-created-content-is-limited-marked-and-reviewable-spam-and-abuse-protection.md).
- Decision record "The MCP server is a separate module with no project dependencies that wraps the REST API over HTTP" in [`marketplace-app/DECISIONS.md`](../../marketplace-app/DECISIONS.md).
- Cross-listed MCP decisions in [`docs/api-collections/DECISIONS.md`](../../docs/api-collections/DECISIONS.md).
- [`.claude/DECISIONS.md`](../../.claude/DECISIONS.md): the Haiku-dispatch record and the usage tracking record ("Per-task ADR usage tracking, counted in each ADR's own `**Applied:**` line").
- [`.claude/rules.md`](../../.claude/rules.md): the rule "Well-specified mechanical implementation work defaults to a Haiku-model agent".
- [`.claude/commands/deep-research.md`](../../.claude/commands/deep-research.md).
- [`.claude/rules/marketplace-mcp.md`](../../.claude/rules/marketplace-mcp.md), [`.claude/rules/marketplace-rest-api.md`](../../.claude/rules/marketplace-rest-api.md) and [`.claude/rules/backlog-tasks.md`](../../.claude/rules/backlog-tasks.md) (the Operational notes block).

## Operational notes
- token_cost_review: n/a
- token_cost_research: ~285000 (the mcp-simplify research run, 23 minutes, 19 steps, 27 sources; approximate, from the run's own summary)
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

### Agent calls
- research mcp-simplify | subagent_type=deep-researcher | tokens=~285000 | tool_uses=n/a | duration_s=~1380 | mode=background | batch=solo
- rewrite 257 as umbrella | subagent_type=general-purpose (sonnet) | tokens=90070 | tool_uses=9 | duration_s=103 | mode=background | batch=solo

### Commands used
- deep-research | uses=1 | failed=0 | note=the researcher produced a finished plan (PLAN READY) in one run
