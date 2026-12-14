# improvement-270: An administrator sees and changes the rate limits on a page

**Type:** improvement
**Module:** `counter-spring-boot-starter` (made by phase 9 of improvement-261), `platform-commons`, `marketplace-orchestrator`, `marketplace-app`, `audit-spring-boot-starter` (a new audited entity)
**Priority:** medium
**When:** independent; the rate limit module and the declaration of each limit that this task reads were built by phase 9 of [improvement-261](../completed/tasks/improvement-261-one-sign-in-system-for-the-site-ui-the-rest-api-and-web-chat-assistants.md)

## Current state

Twelve rate limits. Six values are constants in code (sign-in failures 5 in 15 min; Basic failures 5 in 15 min; failed registrations 5 in 15 min; reviews 10 a day; replies 30 a day; contact reveals 30 in 15 min), six are settings (registrations 10 an hour; API writes 60 a minute; client registrations 20 an hour; URL-client requests 60 a minute; and the daily limits of a delegated pass, advertisements created 20 a day and deleted 10 a day per account, `marketplace.assistant-limits.*`). The local stack and the cluster raise two of them by environment variables for the tests.

## Why change

Changing any of the six constants needs a release, a setting needs a restart, and nobody sees in one place which limits exist.

## Expected benefit

An administrator sees every limit with its current and default value and changes it without a release; the change reaches every instance within 30 seconds and is recorded.

## Approach

Variants for where a value lives:

| Variant | Verdict |
|---|---|
| The page only shows the values | No: changes still need a release |
| A table seeded with every value is the only source | No: a seed fights the environment variables the tests and environments rely on, and a new limit needs a data migration |
| **Defaults stay in code and settings; a table holds only what an administrator changed** | **Chosen by the owner (2026-12-08):** "reset" deletes the row, a new limit needs no migration, an environment keeps its own defaults |

Design:
- Each module declares its limits as beans of one record in `platform-commons` (name, default maximum, default window, allowed bounds); the rate limit module collects them, so it knows no consumer and the page needs no list kept by hand. Phase 9 of improvement-261 introduces the record.
- Table `rate_limit_setting` (`id`, `limiter_name` unique, `max_attempts`, `window_seconds`, `version`, `updated_by`, `updated_at`) beside the counter table; `id` is what the audit trail records against.
- A limit reads its value through a cache of 30 seconds. A new maximum applies at once, a new window to counters started after it.
- The bounds of a declaration keep an administrator from locking everybody out (a maximum of 0), the sign-in limit included.
- Administrators only, not moderators, through `AuthorizationService`, so a sign-in pass cannot; no REST or MCP operation.
- Every change and reset is audited and saved with the row version.
- A tab for administrators in English and Ukrainian by the established overlay pattern; `marketplace-app` calls one orchestrator service.

## Related

- [improvement-261](../completed/tasks/improvement-261-one-sign-in-system-for-the-site-ui-the-rest-api-and-web-chat-assistants.md): phase 9, the shared counters and the declarations.
- [improvement-262](../completed/tasks/improvement-262-assistant-created-content-is-limited-marked-and-reviewable-spam-and-abuse-protection.md): adds a limit of its own, which this page would list.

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
