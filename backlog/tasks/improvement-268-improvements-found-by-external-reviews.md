# improvement-268: Improvements found by external reviews

**Type:** improvement
**Module:** `scripts/deploy-and-run/docker-compose.app.yml`, `scripts/clean.bat`, `query-lib`, `marketplace-rest-api`
**Priority:** 🟡 medium
**When:** independent, no blockers

## Current state

Four findings of external reviews of the code (2026-11-30), each compared with the code.

1. `docker-compose.app.yml` has the build context `..`. With the documented `--project-directory .` it resolves to `/` (seen in `docker compose ... config`); without that option it would be `scripts/`.
2. `clean.bat` lists the `target` folders of 14 of the 18 modules: `html-sanitizer-lib`, `contact-spring-boot-starter`, `feedback-spring-boot-starter` and `promotion-spring-boot-starter` are missing.
3. `OrderByBuilder` appends `NULLS LAST` to every sort field and tiebreaker, while an index with a descending column, such as `idx_audit_created_at`, orders nulls first in PostgreSQL.
4. `createProviderProfileFeedback`, `updateFeedback`, `createFeedbackReply` and `updateFeedbackReply` of `FeedbackApiController` return the version only in the body, while the updates expect it back in `If-Match`; the advertisement, provider profile, taxon and user controllers send it as `ETag` through `ETagUtil`.

## Why change

The documented compose start cannot build the application; a full clean on Windows leaves compiled files behind; a query ordered newest first may sort instead of reading its index (not measured); the REST API answers differently for feedback than for the other resources.

## Expected benefit

The compose start works, a clean removes every module's output, sorted lists on large tables use their indexes where that is shown to matter, and every versioned resource gives its version the same way.

## Approach

1. Compose: context `.`, and both documented commands pass `--project-directory .`. Check: `config` shows the repository root and the image builds.
2. `clean.bat`: add the four folders; compare the list with the root `pom.xml`. It runs on Windows only.
3. Sorting: first measure the affected queries with their execution plans on enough rows; then choose between indexes declared `NULLS LAST` and adding the clause only for nullable fields.
4. Feedback: send `ETag` from the four operations, with a REST scenario test.

## Related

- [improvement-021](improvement-021-attachment-concurrency-and-batching.md) already tracks the attachment snapshot version race the same reviews named.
- [improvement-267](improvement-267-use-kubernetes-for-the-project.md) keeps the findings about the cluster and its tooling.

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

### Commands used
- /new-task | uses=1 | failed=0 | note=n/a
