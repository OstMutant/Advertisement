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

## Plan for items 1, 2, 4-9 (2026-12-10, waiting for approval)

Items 3 and 10 are not part of this pass. Each finding was compared with the code again on 2026-12-10.

**Item 2 — already fixed (2026-12-10):** `scripts/clean.bat` lists all 19 modules of the root `pom.xml`. Nothing to change.

**Item 1 — compose build context.** `scripts/deploy-and-run/docker-compose.app.yml`: `context: ..` to `context: .`. Check: `docker compose ... config` shows the repository root, then `build` of the `app` service succeeds (no project script runs this file, so these two are direct `docker compose` calls).

**Item 7 — CI volumes.** `scripts/docker-clean.sh`, `SCOPE_VOLUMES`: add `ci-api-marketplace-app-jar` to `caches`; add `ci_api_advertisement_postgres_data` and `ci_api_advertisement_seaweedfs_data` to `data`. Check: `--dry-run --all`.

**Item 8 — stale comments.**
- `SnapshotRestoreService.restoreSettings` Javadoc: "Restores the page-size settings of the user whose settings the snapshot belongs to." (no count).
- `JdbcAuditingConfig` Javadoc: `@CreatedBy` and `@LastModifiedBy`.
- `scripts/ci/DECISIONS.md`, addendum of ADR-010: the default of `teardown_e2e_after` is `true` and the CLI flag is `--keep-e2e-stack` (changed on 2026-11-30, the decision itself is ADR-018); stamp `Verified`, no history line; run `.claude/nav/scripts/generate-adr-index.sh`.

**Item 4 — `ETag` for feedback.** `FeedbackApiController`: `createProviderProfileFeedback`, `updateFeedback`, `createFeedbackReply`, `updateFeedbackReply` return `ResponseEntity<...>` built with `ETagUtil.withVersion(...)`; the two creates keep `@ResponseStatus(CREATED)` for OpenAPI and answer `ResponseEntity.status(CREATED)`; each documents the `ETag` header with `@ApiResponse(headers = @Header(...))`. `FeedbackApiControllerTest`: assert the status and `ETag` of all four. The MCP tools pass the header on already (`ToolResults.written`).

**Item 5 — MCP contact views.** `ContactTools.getProviderProfileContactViews`: `ToolResults.list(...)`; the description says the result has `items` (channel, count) and `totalCount`. `ContactToolsTest`: the stub answers `[{"channel":"PHONE","count":3}]`, assert `items` and `totalCount`. `docs/api-collections/postman/marketplace-mcp.postman_collection.json`: the successful call also asserts that `structuredContent.items` is an array.

**Item 6 — daily limit message in the UI** (follows ADR-104: translated text only, the catch logs).
- `I18nKey.COMMON_NOTIFICATION_TOO_MANY_ATTEMPTS("common.notification.tooManyAttempts")`.
- `messages_en.properties`: "You have reached the limit for this action. Please try again later." `messages_uk.properties`: "Ви досягли ліміту для цієї дії. Спробуйте пізніше."
- `NotificationService.failure`: `case TooManyAttemptsException _`.
- `FeedbackErrorHandlingUtil`: own `catch (TooManyAttemptsException e)` that logs a warning, not an error, and calls `failure(...)`.
- Tests: a row in `NotificationServiceTest`, a case in `FeedbackErrorHandlingUtilTest`.
- Playwright (rule "Test Coverage After Bug Fixes"): a new spec that runs last, seeds 11 throwaway users with a provider profile each and one reviewer through the REST API, posts 10 reviews through the API, sends the 11th in the UI and expects the limit message.

**Item 9 — old settings snapshot.** `SettingsSnapshotDto`: compact constructor that turns 0 into `PageSizeLimits.DEFAULT_PAGE_SIZE` for the five settings that have a default in `UserSettingsDto` (timeline, provider profiles, feedback, moderation, taxon), not only `taxonPageSize`; `SCHEMA_VERSION` stays 1 (ADR-024: no migration step). Test in `AuditableSnapshotSubtypesTest`: a JSON without those fields, read with `FAIL_ON_NULL_FOR_PRIMITIVES` disabled as the audit mapper does, gives the defaults.

**Decisions:** no new ADR is needed.

**Execution:** branch `feature/improvement-268-review-fixes` from the current HEAD. Items 1, 4, 5, 6 (without the Playwright spec), 7, 8, 9 are fully specified and go to Haiku agents; the Playwright spec is written in the main thread. Each diff is checked after.

**Verification:** `bash scripts/build-and-test.sh --unit --integration --sandbox`, deploy with a clean database, full Playwright `e2e --full --ux`, then `/code-review`. No commit without a request. The task stays open for items 3 and 10.

**Phase 1 progress (2026-12-10):** items 1, 4-9 done. Item 1 confirmed by an image build through compose.

## Phase 2: findings of a further review (2026-12-10)

Items 11-16 done 2026-12-10. Each finding was compared with the code on 2026-12-10.

**Verification of both phases (2026-12-10):** unit 1407 and integration 1622 passed; Playwright `e2e --full --ux` 79 passed, 6 skipped (spec 11, the flow runner page, needs dev tools, so the changed MCP collection assertion has not run). `/code-review` running.

### Plan of phase 2

**Items 11 and 12 — one limiter, counted before the password is checked.**
- Move `LoginAttemptLimiter` to `marketplace-orchestrator` (`org.ost.orchestrator.services`), counter name `login-failures`, 5 in 15 minutes. Methods: `key(remoteAddress, email)` (normalised e-mail cut to `SignUpDto.EMAIL_MAX_LENGTH`, as the filter does today), `acquire(key)` (over `RateLimiter.acquire`), `clear(key)`. `checkAllowed` and `recordFailure` go.
- `SubjectAuthenticationProvider`: `acquire` (a refusal stays `LockedException`), check the password, `clear` on success; the `recordFailure` catch goes.
- `BasicLoginRateLimitFilter`: takes the shared limiter, its own definition `basic-failures` goes; `acquire` before the chain; `clear` when the status is below 500 and not 401 (the password was accepted). `ApiSecurityConfig` injects `LoginAttemptLimiter`.
- Tests: move `LoginAttemptLimiterTest`; update `SubjectAuthenticationProviderTest`, `BasicLoginRateLimitFilterTest`, `SharedCountersWiringTest`; a concurrency test (50 threads, exactly 5 reach the password check); Playwright: 5 wrong Basic logins, then the sign-in page refuses the same e-mail.
- Behaviour accepted with this: a failure that is no wrong password (a 5xx, an unreachable database) stays counted, and more than 5 simultaneous logins of one e-mail from one address are refused even with the right password.
- Decisions, through `/record-decision`: ADR-026 and ADR-087 of `marketplace-app`, ADR-001 of `counter-spring-boot-starter` (one counter fewer; failed sign-ins use `acquire`). Documents: rules of `marketplace-app`, `marketplace-rest-api`, `marketplace-orchestrator`; READMEs of `marketplace-app`, `marketplace-rest-api`.

**Item 13.** `scripts/activity-monitor/run.sh`: add `ci.sh:lint`, `ci.sh:shellcheck`, `ci.sh:manifests` to `STEP_LABELS` and `STEP_DESCRIPTIONS`, and the three ids to `SCRIPT_STEP_SEQUENCE` and `SCRIPT_STEP_PARALLEL_GROUPS` of `ci.sh`.

**Item 14.** `FeedbackPanel`: `replyPanelsByFeedbackId.computeIfAbsent(entry.id(), _ -> feedbackReplyPanelFactory.get()).configure(replyParameters)`.

**Item 15.** `AuthServerAddresses` (`platform-commons`) gets the constant of the site's callback path. `redirect-uri` becomes optional: unset, it is the trimmed issuer plus that path (`SiteLoginProperties` fills it; `SiteClientRegistrar` computes it from `AuthServerProperties`). The two lines leave `application-dev.yml` and `application-prod.yml`. Test: an issuer with a trailing slash gives one slash.

**Item 16.** `application.yml`: `marketplace.mcp.rest-base-url: http://localhost:${server.port}`; an environment variable still overrides it.

**Execution:** items 13, 14, 16 go to a Haiku agent; 11, 12 and 15 are done in the main thread. Then one verification for both phases: unit and integration tests, image build of item 1, deploy, full Playwright, `/code-review`.

### Findings

11. **Two password budgets instead of one.** `LoginAttemptLimiter` (counter `login-failures`, sign-in page) says in its Javadoc that every entrance that checks a password shares it, and ADR-026 says the same; `BasicLoginRateLimitFilter` (`POST /api/api-keys`) keeps its own counter `basic-failures`, as ADR-087 records. One address and e-mail get 5 failures on each, 10 in 15 minutes. Direction: one limiter that both use (`marketplace-rest-api` cannot see `marketplace-app`, so it belongs in `marketplace-orchestrator`); the ADRs are brought in line through `/record-decision`.
12. **Parallel failed logins pass the limit.** Both entrances call `checkAllowed`, check the password, then `recordFailure`, so requests sent at once all pass the check. Same shape as item 10; ADR-001 of `counter-spring-boot-starter` records the split but not this effect. Direction: `acquire` before the password check; a success already clears the key, so nothing has to be subtracted. To settle: an answer that is neither a success nor a wrong password would stay counted, against ADR-026. Needs a concurrency test. Do together with item 11.
13. **The activity monitor does not know three CI stages.** `lint`, `shellcheck` and `manifests` of `scripts/ci/dagu/ci.yaml` are missing from `STEP_LABELS`, `STEP_DESCRIPTIONS`, `SCRIPT_STEP_SEQUENCE` and `SCRIPT_STEP_PARALLEL_GROUPS` of `scripts/activity-monitor/run.sh`.
14. **A new reply panel is configured twice.** `FeedbackPanel` builds it with `feedbackReplyPanelFactory.build(...)`, which configures it, and calls `configure` again right after.
15. **A trailing slash in the issuer breaks the redirect address.** `application-dev.yml` and `application-prod.yml` join `${marketplace.auth.issuer}/login/oauth2/code/site`, while `AuthServerProperties` and `SiteLoginProperties` trim the slash, so `AUTH_ISSUER=https://host/` gives `//login/...`.
16. **The MCP server ignores a changed port.** `McpProperties.restBaseUrl` defaults to `http://localhost:8080`, while `internal-base-url` of the dev profile follows `server.port`.

**Checked and not taken:**
- Compose context should be `../..`: wrong. With `--project-directory .`, `config` resolves `context: .` to the repository root (item 1).
- Unkeyed SHA-256 for counter keys: decided and recorded with its consequence in ADR-001 of `counter-spring-boot-starter`.
- `InMemoryCounter` keeps at most 10 000 keys: the intended bound of the single-instance fallback.
- The user changelog was edited without a new changeset: the project's practice while no production database exists (ADR-029 of `marketplace-app`).
- An edited taxon row does not move to its new sort place: the advertisement and user lists update in place the same way.
- `AuthPagesController.consent` and `LocaleContextHolder`: the page renders in the right language; the problem is hypothetical.
- `SettingsSnapshotDto` without a new schema version: item 9.
- `sync_source_into()` hiding a `mkdir` error: the review itself reports it fixed.

## Findings of `/code-review` (2026-12-10)

No blocking regression in the uncommitted changes. 1 and 3 done 2026-12-10: the test for 1 failed before the fix; unit 1408 and integration 1622 passed; Playwright `e2e --full --ux` 79 passed, 6 skipped.

1. **The password limit of `POST /api/api-keys` can be bypassed** (already on `main`): `BasicLoginRateLimitFilter` counts only a header starting with `Basic ` with a space, while Spring's `BasicAuthenticationConverter` accepts any header starting with `Basic`, so `BasicX<base64>` is checked but never counted. Plan: the filter takes the user name from `BasicAuthenticationConverter` instead of parsing the header itself; a test for `BasicX<base64>` and `Basic<TAB><base64>`, written first and seen failing.
2. **Daily review and reply limits can be exceeded by parallel requests:** item 10, already open.
3. **More than five simultaneous sign-ins of one key are refused even with the right password:** accepted with the plan of item 12, but ADR-026 does not say it. Plan: add that sentence to ADR-026 (`marketplace-app`).

### Compliance check against the rules and decisions (2026-12-10)

The staged changes have no ticket or ADR numbers in code and no multi-line comments; the Playwright lint has 0 errors; finding 1 is confirmed in `BasicAuthenticationConverter` of spring-security-web 7.1.2 (it trims the header, matches the prefix `Basic` and decodes from index 6).

Added to the plan:
- Finding 1 also gets a Playwright step (rule "Test Coverage After Bug Fixes"): the existing shared-limit test of spec 02 sends one `BasicX` attempt that must count.
- The ADR-026 change goes through `/record-decision` with `Changed` and `History`, and renames its title, which still says only failures are counted: "A successful attempt never stays counted against a rate limit".
- The `Operational notes` of this file are filled with the agent calls, script runs and commands of this work.
- `/check-architecture-map` before any commit (decisions changed, a class moved).

Found beside the task, not in the plan: `.claude/rules/java-class-patterns.md` says `@CreatedDate`/`@LastModifiedDate` rely on the `AuditorAware` bean; it serves `@CreatedBy`/`@LastModifiedBy`.

## Plan for items 3 and 10 (2026-12-10, approved)

Checked against the code on 2026-12-10.

### Item 10 — daily review and reply limits

No counter operation to subtract one is needed. `FeedbackService.save` and `saveComment` are transactions: replace `checkAllowed` before the write and `recordAttempt` after it with one `RateLimiter.acquire` placed right after the link row is inserted.
- Only a saved entry is counted: a refused write (a second review of one profile, a missing profile) fails before the step.
- Over the limit, `acquire` throws and the transaction takes the inserted rows back.
- With the database counter the step joins the transaction, so a later failure takes the count back too, and parallel writes of one author wait on the counter row. With the memory counter a failure after the insert stays counted, as ADR-001 of `counter-spring-boot-starter` records for registrations.
- No deadlock with the advisory lock of `upsertAggregate`: the counter row is always taken before it, and only writes of one author share a counter row.

Tests, written first and seen failing: race tests of `integration-tests` with its overlapping-transactions helper, as ADR-095 of `marketplace-app` asks of a counter rule: an author with one review left, a first transaction held open, a second one blocked and then refused; the same for replies; both with the database counter, and a parallel test with the memory counter. Playwright: the existing daily-limit test sends its API reviews in parallel, one more than the limit.
Documents: ADR-001 of `counter-spring-boot-starter` through `/record-decision` (reviews and replies use `acquire`); the rules file of `feedback-spring-boot-starter`.

### Item 3 — descending sorts against their indexes

Checked in the PostgreSQL documentation ("Indexes and ORDER BY"): a default index gives `ASC NULLS LAST` or, read backward, `DESC NULLS FIRST`, so it cannot serve the `DESC NULLS LAST` the application asks for; an index declared with that order can.

**Step 1, measure, no code change.** In a throw-away database of the local PostgreSQL with the real table definitions: 1 000 000 rows of `audit_log`, 100 000 of `advertisement`; `EXPLAIN (ANALYZE, BUFFERS)` of the first page of the timeline (`created_at DESC NULLS LAST, id DESC NULLS LAST`) and of the advertisement list sorted by `created_at` descending, before and after an index `(created_at DESC NULLS LAST, id DESC NULLS LAST)`. The database is dropped afterwards.

**Step 2, only where the index saves more than 10 ms on a page:** declare that index in the owning starter's changelog (an `<sql>` change, edited in place as the project does before production), in place of the single-column one it covers. `query-lib` stays as it is: its decision ADR-003 freezes its API. If nothing reaches the threshold, item 3 is closed with the numbers and no change.

Rejected: a "column can be null" flag on `SortField` so that `OrderByBuilder` drops the clause (extends a frozen API and touches every repository).

### Order and verification
Item 10, then the measurement of item 3. Unit and integration tests, full Playwright, `/code-review`, the `Operational notes` kept up to date, `/check-architecture-map` before a commit.

### Progress (2026-12-10)

**Item 10:** code, tests, the Playwright step and the feedback rules file done. The two race tests failed before the fix; the feedback tests pass after it (63). ADR-001 of `counter-spring-boot-starter` updated.

**Item 3, step 1 measured** (1 000 000 audit rows, 100 000 advertisements, first page of 20; the throw-away database is dropped):

| Query | now | with an added index |
|---|---|---|
| timeline, newest first | 141 ms | 0.14 ms |
| advertisements by `created_at`, newest first | 34 ms | 0.14 ms |
| advertisements, default order (`updated_at`, `created_at` descending) | 31 ms | 0.28 ms |

The existing indexes must stay: they serve the ascending sorts (0.3 ms), which the new ones cannot.

**Step 2, approved and added 2026-12-10** (in the `01` changelogs, no new changeset): three added indexes — `audit_log (created_at DESC NULLS LAST, id DESC NULLS LAST)`, the same on `advertisement`, and `advertisement (updated_at DESC NULLS LAST, id DESC NULLS LAST)` — as `<sql>` changes in the changelogs of `audit-spring-boot-starter` and `advertisement-spring-boot-starter`. The third was not in the approved plan: it serves the default order of the list.

**Items 3 and 10 done (2026-12-10).** Verification: unit 1408 and integration 1626 passed; Playwright `e2e --full --ux` 79 passed, 6 skipped. `/code-review` (default level) found no defect in these changes. Its findings are all older than them: item 17, and three edge cases of the sign-in server, not yet checked: a client id address with a port above 65535 likely answers 500 (`CimdDocumentFetcher`); a slow metadata host may delay other lookups, because the fetch runs inside the cache loader (`CimdRegisteredClientRepository`); the cleanup may delete a client that is still cached (`AuthorizationServerCleanupRepository`).

## Item 17: the failed-registration limit can be exceeded by parallel requests (2026-12-10)

Done 2026-12-11. `UserService.register` called `registerLimiter.checkAllowed` before the registration and `recordFailure` after a duplicate e-mail, outside the lock that guards the hourly limit of successful registrations, so attempts sent at once all pass the check. Same shape as items 10 and 12.

### Plan of item 17

The whole decision moves under the lock the registration already takes, so check and count are one critical section; no new counter operation.
- `existsByEmail` as a derived query of `UserCrudRepository`, exposed by `UserRepository` (the repository rule: a trivial find is not hand-written SQL): over every row, soft-deleted ones too, as the unique constraint counts them (`findByEmail` skips them).
- `UserService.createAccount`, after `lockRegistrations`: check the failure limit, then the hourly limit, then `existsByEmail`; a taken e-mail is counted with `recordFailure` and the method returns without writing, so the transaction commits the count. `register` throws `DuplicateKeyException` after the commit, so the REST answer (409) and the dialog stay as they are. The `try`/`catch` around the transaction goes.
- The check before the password is hashed stays: it refuses a blocked address cheaply.
- Tests, written first and seen failing. `SharedRegistrationTest` (database counter): a race test with the overlapping-transactions helper, as ADR-095 asks of a lock-guarded rule: after 4 failures a first failed registration is held open, a second is seen blocked and then refused; the e-mail of a soft-deleted account counts as taken; the test and class texts that say "counted after the rollback" are corrected. `UserServiceTest`: the tests that make `save` throw `DuplicateKeyException` stub `existsByEmail` instead and verify nothing is saved. Playwright, a new test of spec 02: parallel `POST /api/users` with a taken e-mail from an address of its own (`X-Forwarded-For`, trusted from the test runner's internal address), exactly five answered 409, the rest 429.
- Decisions, through `/record-decision`: ADR-026 of `marketplace-app` (a failed registration is a taken e-mail found under the lock, not an exception of `save`; its note that no end-to-end test exists) and ADR-001 of `counter-spring-boot-starter` (counted inside the registration transaction, no longer after a rollback; both registration limits are guarded by the lock). Rules file of `user-spring-boot-starter`.
- Execution: a Haiku agent writes the new tests first; the main thread runs them and sees them fail; a Haiku agent applies the code change, the `UserServiceTest` updates, the Playwright test and the rules file. The main thread reviews each diff, writes the decisions through `/record-decision` and runs the verification.
- Rejected: `acquire` before the registration and clear on success (a successful registration would reset the failures of that address); `acquire` with a new "give one back" operation (a new method of the counter contract for one caller).

### Result of item 17 (2026-12-11)

Implemented as planned: tests (the parallel one answered 10 of 10 as taken before the fix), code, rules file, ADR-026 and ADR-001. Unit 1408 and integration 1629 passed; Playwright `e2e --full --ux` 80 passed, 6 skipped. `/code-review` found no defect in the production code and two in the new browser test.

Both fixed 2026-12-11: the ingress check of spec 09 moved to `e2e/_helpers.js` and the new test of spec 02 skips behind an ingress; its address is drawn from `198.18.0.0/15`. Spec 02 with `--repeat-each 2` passed 37, spec 09 passed 6, the lint has 0 errors. The skip itself was not run against the cluster.

## Related

- [improvement-021](../../tasks/improvement-021-attachment-concurrency-and-batching.md) already tracks the attachment snapshot version race the same reviews named.
- [improvement-267](improvement-267-use-kubernetes-for-the-project.md) keeps the findings about the cluster and its tooling.

## Operational notes
- token_cost_review: 546418
- token_cost_research: n/a
- token_cost_verification: n/a
- review_signal_ratio: 10 / 10
- context_loading_task_type: Cross-module feature
- context_loading_consulted: yes
- context_loading_matched: yes
- flows_situation: review findings fixed across modules, decisions changed
- flows_chosen: /record-decision, /code-review, /check-architecture-map
- flows_matched: yes
- haiku_decomposition_used: yes
- haiku_decomposition_dispatch_count: 9
- haiku_decomposition_rework_needed: 5 / 9
- adrs_referenced: ADR-026 (marketplace-app), ADR-087 (marketplace-app), ADR-001 (counter-spring-boot-starter), ADR-104 (marketplace-app), ADR-024 (platform-commons), ADR-095 (marketplace-app), ADR-003 (query-lib)

### Agent calls
- compose context, docker-clean volumes, stale comments | subagent_type=general-purpose | tokens=111608 | tool_uses=18 | duration_s=176 | mode=background | batch=phase1
- ETag of feedback writes | subagent_type=general-purpose | tokens=86177 | tool_uses=12 | duration_s=79 | mode=background | batch=phase1
- MCP contact views shape | subagent_type=general-purpose | tokens=67470 | tool_uses=9 | duration_s=72 | mode=background | batch=phase1
- daily limit message | subagent_type=general-purpose | tokens=127229 | tool_uses=18 | duration_s=138 | mode=background | batch=phase1
- settings snapshot defaults | subagent_type=general-purpose | tokens=74892 | tool_uses=7 | duration_s=58 | mode=background | batch=phase1
- monitor stages, reply panel, MCP address | subagent_type=general-purpose | tokens=97400 | tool_uses=19 | duration_s=89 | mode=background | batch=solo
- code review | subagent_type=code-review | tokens=165300 | tool_uses=22 | duration_s=203 | mode=background | batch=solo
- code review of items 3 and 10 | subagent_type=code-review | tokens=217170 | tool_uses=28 | duration_s=5763 | mode=background | batch=solo
- item 17 tests written first | subagent_type=general-purpose | tokens=72481 | tool_uses=10 | duration_s=1299 | mode=background | batch=solo
- item 17 code, tests, browser test, rules | subagent_type=general-purpose | tokens=100689 | tool_uses=24 | duration_s=363 | mode=background | batch=solo
- review fixes of the browser test | subagent_type=general-purpose | tokens=82327 | tool_uses=12 | duration_s=44 | mode=background | batch=solo
- code review of item 17 | subagent_type=code-review | tokens=163948 | tool_uses=24 | duration_s=289 | mode=background | batch=solo

### Script/command runs
- build-and-test.sh --unit --integration --sandbox | duration_s=804 | mode=background | result=pass
- build-and-test.sh --unit --integration --sandbox | duration_s=n/a | mode=background | result=pass
- build-and-test.sh --unit-test BasicLoginRateLimitFilterTest --no-integration | duration_s=147 | mode=foreground | result=fail
- build-and-test.sh --unit --integration --sandbox | duration_s=n/a | mode=background | result=pass
- deploy-and-run.sh --reset-only-db | duration_s=185 | mode=background | result=pass
- deploy-and-run.sh --reset-only-db | duration_s=153 | mode=foreground | result=pass
- playwright.sh e2e --full --ux | duration_s=630 | mode=background | result=pass
- playwright.sh e2e --full --ux | duration_s=648 | mode=background | result=pass
- playwright.sh --lint | duration_s=12 | mode=foreground | result=pass
- docker-clean.sh --dry-run --all | duration_s=n/a | mode=foreground | result=pass
- build-and-test.sh --no-unit --integration-test FeedbackDailyLimitRaceTest --sandbox | duration_s=n/a | mode=foreground | result=fail
- build-and-test.sh --no-unit --integration-test FeedbackDailyLimitRaceTest,FeedbackServiceTest,FeedbackAggregateRaceTest --sandbox | duration_s=n/a | mode=foreground | result=pass
- build-and-test.sh --unit --integration --sandbox | duration_s=n/a | mode=background | result=pass
- deploy-and-run.sh --reset-only-db | duration_s=n/a | mode=foreground | result=pass
- playwright.sh e2e --full --ux | duration_s=606 | mode=background | result=pass
- build-and-test.sh --no-unit --integration-test SharedRegistrationTest --sandbox (twice, before the fix) | duration_s=n/a | mode=foreground | result=fail
- build-and-test.sh --unit --integration --sandbox | duration_s=n/a | mode=background | result=pass
- deploy-and-run.sh --reset-only-db | duration_s=186 | mode=background | result=pass
- playwright.sh e2e --full --ux | duration_s=714 | mode=background | result=pass
- playwright.sh 02-marketplace-authentication-flow --repeat-each 2 --ux | duration_s=156 | mode=foreground | result=pass
- playwright.sh 09-rest-api-swagger --ux | duration_s=16 | mode=foreground | result=pass
- playwright.sh --lint | duration_s=12 | mode=foreground | result=pass

### Commands used
- /new-task | uses=1 | failed=0 | note=n/a
- /record-decision | uses=5 | failed=0 | note=n/a
- /check-architecture-map | uses=4 | failed=0 | note=n/a
- /code-review | uses=3 | failed=0 | note=found a bypass of the password limit that was already on main
