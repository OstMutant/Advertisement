# improvement-036: Console logs of the prod profile are plain text, not structured

**Type:** improvement — observability. Migrated from `backlog/process-improvements.md` Part 3,
item 17.
**Module:** `marketplace-app` (`application-prod.yml`)
**Priority:** the very bottom of the backlog, at the user's request (2026-11-04).
**When:** independent, no blockers. The actuator part of the original task is delivered (health and
metrics, their security rules, readiness with the database, a Playwright spec and the decision
record); only the structured logs below are left.

## Problem

Logs of the `prod` profile are coloured plain text. A log service cannot search them by field (level,
logger, request id), so a production incident is debugged by searching text.

## Plan

Decided (user, 2026-11-04): JSON logs in the `prod` profile only, in the Elastic Common Schema (ECS)
format, with Spring Boot's own switch and no hand-written logging XML. The `dev` profile keeps the
coloured line with the 8-character request id; JSON lines carry the whole request id.

1. `application-prod.yml`: `logging.structured.format.console: ecs` and
   `logging.structured.ecs.service.name: marketplace`; the file header names it.
2. Check that the scripts which wait for or search the application log still work with JSON lines
   (the text "Started Application" stays inside the `message` field).
3. Record through `/record-decision`; the record of the request-id decision is changed to say that JSON
   lines carry the whole id.
4. Verify: unit and integration tests, the full browser suite, one log line with `@timestamp`,
   `log.level`, `service.name` and `requestId`.

## Related

- `backlog/process-improvements.md` Part 3, item 17 — source item, superseded by this issue.
- `backlog/completed/tasks/improvement-023-request-correlation-id-via-mdc.md` — added the request id.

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
- adrs_referenced: ADR-032 (marketplace-app), ADR-098 (marketplace-app)
