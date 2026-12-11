# improvement-262: Content created by assistants is limited, marked and reviewable (protection against spam and abuse)

**Type:** improvement
**Module:** `marketplace-orchestrator` (the limits and the source of an entry), `advertisement-spring-boot-starter`, `provider-profile-spring-boot-starter` (a source column each), `platform-commons` (DTOs), `marketplace-rest-api`, `marketplace-app` (the mark for moderators), `marketplace-mcp` (tool descriptions)
**Priority:** medium-high
**When:** independent; the sign-in system and the assistant's pass of [improvement-261](../completed/tasks/improvement-261-one-sign-in-system-for-the-site-ui-the-rest-api-and-web-chat-assistants.md) exist

## Current state (checked on 2026-12-11)

- One write limit per account covers keys and passes together: 60 `POST`/`PUT`/`PATCH`/`DELETE` a minute (`ApiWriteRateLimitFilter`), so one account can create 3600 advertisements an hour.
- A pass is limited to the person's own content, holds no administrator or moderator right, deletes no account and manages no API key. It lasts 15 minutes and carries the claim `client_id` (`ResourceAudienceTokenCustomizer`).
- An API key carries every right of its owner. The MCP module forwards it unchanged, so an assistant connected with a key is not bound by any pass rule.
- One account has at most one provider profile (unique index on `actor_id`), so mass creation concerns advertisements. Reviews (10 a day) and replies (30 a day) are limited already, counted in the service after the row is written (`FeedbackService`).
- Clients register themselves; client registration is limited per address, so a limit keyed by `client_id` can be passed by registering a new client.
- A deleted advertisement is soft-deleted and erased after 90 days (`app.cleanup.retention-days`). The REST API has no operation that restores it; the UI was not checked.
- No field says how an advertisement or a provider profile was created.
- The moderation queue covers feedback only; advertisements and profiles appear immediately.
- The MCP write tools carry the annotations such as `destructiveHint`; whether a chat client then asks the person to confirm is not tested.

## Why change

- The person says "make 500 advertisements", or text they pasted hides such an instruction, and the assistant does it.
- The same hidden instruction can make the assistant delete the person's advertisements, and the person cannot get them back through the API.
- Nothing shows a moderator that an assistant created an entry.

## Expected benefit

- One account creates at most the daily number of advertisements with a pass, instead of 3600 an hour.
- A hidden instruction deletes at most the daily number of advertisements.
- A moderator sees which entries came through an assistant.

## Proposed design (awaiting the owner's approval)

| Question | Proposal | Reason |
|---|---|---|
| What is counted | Advertisements actually created, and separately advertisements deleted | A refused request costs nothing, as for reviews |
| Keyed by | The account | A pass lives 15 minutes; a new `client_id` is free to register |
| Which callers | Passes only. The site UI is not limited; API keys are not covered, they are removed by improvement-271 | No work spent on a credential that is going away |
| Creation limit | 20 a day (owner decides) | No industry number exists; reviews here are 10 a day |
| Deletion limit | 10 a day (owner decides) | Bounds the damage until restore exists |
| Where it lives | `marketplace-orchestrator`, in the advertisement save and delete, in the same transaction, through `RateLimiterFactory` | Shared counters work across instances; the REST filter counts requests, not entries |
| Configurable | A setting for each, raised in the local stack and in CI for seeding | Same as the existing write limit; improvement-270 lists them |
| Answer over the limit | HTTP 429 with `Retry-After` | Existing handling; the MCP module already shows it to the agent |
| The mark | A source column (`SITE`, `API`) set on creation of an advertisement and a profile; the starters receive the value and know nothing about passes | Shows whether an entry came from outside the site |
| Who sees the mark | Moderators and administrators only | It is a moderation signal |
| Confirmation in the chat client | Not counted as protection | Tool annotations are hints a client may ignore |

Accepted limits of the design:
- Until improvement-271 removes API keys, a caller with a key is not counted; its entries are still marked `API`.
- A fixed window lets up to twice the number through at its edge.
- Many accounts mean many budgets; the registration limit is the only bound.
- A bad entry appears before any review and is removed afterwards.

Out of scope: restoring a deleted advertisement (a task of its own: the attachments, categories and city must come back with it); a moderation queue for advertisements and profiles; removing API keys (improvement-271).

## Sources (read on 2026-12-11)

- OWASP, Excessive Agency (https://genai.owasp.org/llm2026/llm032026-excessive-agency/): thresholds on tool use, human approval for irreversible actions, authorization in the downstream system, logging.
- OWASP API6, Unrestricted Access to Sensitive Business Flows (https://api-security.owasp.org/editions/2023/en/0xa6-unrestricted-access-to-sensitive-business-flows): name the flows that hurt when overused, content creation among them, and limit them.
- GitHub REST rate limits (https://docs.github.com/en/rest/using-the-rest-api/rate-limits-for-the-rest-api): a separate limit for content creation (80 a minute, 500 an hour), one budget for app and personal tokens, `Retry-After`.
- MCP blog, Tool Annotations (https://blog.modelcontextprotocol.io/posts/2026-03-16-tool-annotations/): annotations are hints, not enforcement.

## Related

- [improvement-261](../completed/tasks/improvement-261-one-sign-in-system-for-the-site-ui-the-rest-api-and-web-chat-assistants.md): introduces the assistant's short-lived pass and its limited rights (decision 6).
- [improvement-257](../completed/tasks/improvement-257-mcp-tool-layer-duplicates-the-rest-api-find-the-simplest-way-to-remove-it.md): the web-chat scenario; the umbrella task.
- Decision record "The MCP server is a separate module with no project dependencies that wraps the REST API over HTTP" in [`marketplace-app/DECISIONS.md`](../../marketplace-app/DECISIONS.md).
- [`backlog/research/mcp-simplify/plan-human.md`](../research/mcp-simplify/plan-human.md): the first research plan.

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
