# improvement-268: Improvements found by external reviews

**Type:** improvement
**Module:** `scripts/deploy-and-run/docker-compose.app.yml`, `scripts/clean.bat`, `scripts/docker-clean.sh`, `query-lib`, `marketplace-rest-api`, `marketplace-mcp`, `marketplace-app`, `marketplace-orchestrator`, `platform-commons`, `audit-spring-boot-starter`
**Priority:** 🟡 medium
**When:** independent, no blockers

## Current state

Ten findings of external reviews of the code (2026-11-30 and 2026-12-02), each compared with the code.

1. `docker-compose.app.yml` has the build context `..`. With the documented `--project-directory .` it resolves to `/` (seen in `docker compose ... config`); without that option it would be `scripts/`.
2. `clean.bat` lists the `target` folders of 14 of the 18 modules: `html-sanitizer-lib`, `contact-spring-boot-starter`, `feedback-spring-boot-starter` and `promotion-spring-boot-starter` are missing.
3. `OrderByBuilder` appends `NULLS LAST` to every sort field and tiebreaker, while an index with a descending column, such as `idx_audit_created_at`, orders nulls first in PostgreSQL.
4. `createProviderProfileFeedback`, `updateFeedback`, `createFeedbackReply` and `updateFeedbackReply` of `FeedbackApiController` return the version only in the body, while the updates expect it back in `If-Match`; the advertisement, provider profile, taxon and user controllers send it as `ETag` through `ETagUtil`.
5. `ContactTools.getProviderProfileContactViews` wraps the answer in `ToolResults.object(...)`, but the REST operation returns a JSON array (`List<ContactViewCountDto>`), so the tool's `structuredContent` is an array, while the MCP specification wants an object and the other list tools use `ToolResults.list(...)`, which packs the array in `{items, totalCount, ...}`. `ContactToolsTest` answers the tool with `{"PHONE":3}`, a body the REST operation never returns, so the test does not show it.
6. `FeedbackService` throws `TooManyAttemptsException` over 10 feedback entries and 30 comments a day; `SignUpDialog` and `ContactRevealPanel` catch it (the sign-in page shows a blocked login as its own text), but `FeedbackErrorHandlingUtil` and `NotificationService.failure` do not, so a user over the limit reads the general "Could not save. Please try again." (the REST API answers 429).
7. `scripts/docker-clean.sh` does not list the volumes of the stage `api_flows` (`ci_api_advertisement_postgres_data`, `ci_api_advertisement_seaweedfs_data`, `ci-api-marketplace-app-jar`), which `ci.yaml` creates; the matching volumes of the stage `e2e` are listed.
8. Three comments say what is no longer true: `SnapshotRestoreService.restoreSettings` names six page-size settings (there are seven), `JdbcAuditingConfig` names `@CreatedDate` and `@LastModifiedDate` for an `AuditorAware` (it serves `@CreatedBy` and `@LastModifiedBy`), and the addendum to ADR-010 in `scripts/ci/DECISIONS.md` gives `teardown_e2e_after` the default `false` (it is `true` in `ci.yaml`).
9. `SettingsSnapshotDto` got the field `taxonPageSize` as a plain `int` with `SCHEMA_VERSION` left at 1, so a settings snapshot taken before the field reads it as 0 and its restore is refused by `@Min(PageSizeLimits.MIN_PAGE_SIZE)` of `UserSettingsDto`; the data is not damaged, the snapshot cannot be restored.
10. The write limit of `ApiWriteRateLimitFilter`, the contact reveals and the open entrances of the sign-in server count in one atomic step (`RateLimiter.acquire`). The daily limits of `FeedbackService` still call `checkAllowed` and `recordAttempt` one after the other, because they count only a saved entry, so concurrent submissions of one author can pass the check together and exceed the limit by up to the number of concurrent requests. The counters are also kept per instance; that part is the shared-counters phase of improvement-261.

## Why change

The documented compose start cannot build the application; a full clean on Windows leaves compiled files behind; a query ordered newest first may sort instead of reading its index (not measured); the REST API answers differently for feedback than for the other resources; a strict MCP client may reject the contact views answer; a user over the daily feedback limit is told nothing useful; a clean of the CI volumes leaves the stack of `api_flows`; comments mislead; an old settings snapshot cannot be restored; a limit can be exceeded by concurrent requests.

## Expected benefit

The compose start works, a clean removes every module's output, sorted lists on large tables use their indexes where that is shown to matter, every versioned resource gives its version the same way, the MCP answer has the shape the specification asks for, a user over a limit is told so in their language, the docker clean removes both CI stacks, the comments are true, an old settings snapshot restores with the default page size, and a quota is enforced exactly.

## Approach

1. Compose: context `.`, and both documented commands pass `--project-directory .`. Check: `config` shows the repository root and the image builds.
2. `clean.bat`: add the four folders; compare the list with the root `pom.xml`. It runs on Windows only.
3. Sorting: first measure the affected queries with their execution plans on enough rows; then choose between indexes declared `NULLS LAST` and adding the clause only for nullable fields.
4. Feedback: send `ETag` from the four operations, with a REST scenario test.
5. MCP contact views: `ToolResults.list(...)`; correct `ContactToolsTest` to the real body (an array of channel and count) and assert the packed answer; check the end-to-end MCP test of `integration-tests` for the same operation.
6. Daily limit in the UI: a `TooManyAttemptsException` case in `NotificationService.failure` with a translated message in English and Ukrainian (no exception text, as the rule of the application says); unit tests of `NotificationService` and of the feedback panels' handler; a browser check only if cheap.
7. `docker-clean.sh`: add the two data volumes and the jar volume of `api_flows` to the scopes where the `e2e` ones stand; check with `--dry-run --all`.
8. Comments: correct the two Javadocs, and the addendum of the CI decision in place (a name or value that drifted: fix the text and stamp `Verified`, no new history line), then regenerate the decision index.
9. Settings snapshot: a default of `PageSizeLimits.DEFAULT_PAGE_SIZE` for a missing `taxonPageSize` (no snapshot version system); tests that restore an old snapshot without the field and a new one; the documentation that still names six settings.
10. Limiter: the atomic step exists and the REST write limit uses it, with a concurrency test (many threads, exactly the maximum pass). What remains is the shape for the daily feedback limits: either keep the pair, or take the step before the save and give the attempt back when the save fails, which needs a counter operation to subtract one; decide with a concurrency test that sends more submissions than the limit at once.

## Related

- [improvement-021](improvement-021-attachment-concurrency-and-batching.md) already tracks the attachment snapshot version race the same reviews named.
- [improvement-267](../completed/tasks/improvement-267-use-kubernetes-for-the-project.md) keeps the findings about the cluster and its tooling.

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
