# improvement-275: One way to write dates: auditing annotations driven by one clock

**Type:** improvement — consistency of how the application writes dates; needs a decision record.
**Module:** every starter that has a date column (`advertisement`, `attachment`, `auth`, `contact`, `feedback`, `provider-profile`, `taxon`, `user`, `promotion`, `audit`, `counter`), `marketplace-app` (`JdbcAuditingConfig`), `platform-commons` (`FeedbackDto`, `FeedbackCommentDto`).
**Priority:** medium — placed at the top of the open list by the owner.
**When:** independent; a research pass first, then a decision record, then the change in steps per starter.

## Current state

Counted in the code on 2026-12-12; dates are written in four ways:

1. **Spring Data auditing** (`@CreatedDate`, `@LastModifiedDate`, application clock, `Instant`, enabled in `JdbcAuditingConfig`): `Advertisement`, `Attachment`, `ApiKey`, `ContactInfo`, `ContactView`, `FeedbackContent`, `ProviderProfile`, `Taxon`, `User`, `UserEditableFields`.
2. **`DEFAULT NOW()` in the schema** (database clock): about 20 columns in 10 starters (`created_at`, and `updated_at` of taxon, `assigned_at`, `used_at`, `client_id_issued_at`). Most entities that have it also carry `@CreatedDate`, so the default only serves raw inserts.
3. **`NOW()` in SQL strings** (database clock): about 35 occurrences in 16 files (`CounterRepository` 7, `AttachmentRepository` 5, `softDelete` of an advertisement and others).
4. **A Java clock** (`Instant.now()` and alike, application clock): `FeedbackDto`, `FeedbackCommentDto`, `FeedbackService`, `AttachmentCleanupService`, `PublicClientRefreshTokenGenerator`.

So `created_at` and `updated_at` come from the JVM, `deleted_at` from the database, and a soft delete or a restore (raw SQL, not `save()`) does not move `updated_at`. All date columns are `TIMESTAMP WITH TIME ZONE`. No decision record names the clock source of record dates; the only one for a clock is the counters' (the window of a limit is fixed on the database clock in one statement).

## Why change

One entry carries dates of two clocks, tests cannot fix the time of the SQL ones, the schema hides a default the code may or may not use, and nobody can say which clock is the rule.

## Expected benefit

One rule a reader can apply without looking: the application writes every date from one injected `Clock`; one place to fix the time in tests; no hidden default in the schema.

## Approach

The owner's direction (2026-12-12): annotations, one approach.

1. **Decide first** (a research pass, then `/record-decision`): the annotations `@CreatedDate` and `@LastModifiedDate` give `created_at` and `updated_at` from a `DateTimeProvider` backed by one `Clock` bean; a date that has no annotation (`deleted_at`, `used_at`, `assigned_at`, `client_id_issued_at`, an expiry) takes the same `Clock` as a SQL parameter, never `NOW()`; the one exception is the counters of the limits (the database clock, kept on purpose).
2. **Decide what a soft delete and a restore do to `updated_at`:** today they do not move it (kept on purpose for the restore); state it as the rule, or make the SQL set it from the clock.
3. **Change in steps, one starter per step:** a new changeset that drops each `DEFAULT NOW()` (an applied changeset is never edited), the `NOW()` of the SQL strings replaced by a parameter, the five Java clock sites replaced by the injected `Clock`; each step with the tests of that starter and the suites at the end.
4. Check the cluster: the clocks of two instances differ by milliseconds, so the order of newest-first lists stays `created_at, id`; confirm this holds for every sorted list.

## Related

- [improvement-274](improvement-274-minor-review-fixes-mcp-challenge-taxon-locale-catalog-promotion-lint-count.md) — found next to it: after a restore the list does not move the entry because the restore keeps `updated_at`.
- The counters' decision (database clock, `counter-spring-boot-starter`) is the one clock decision on record; check the decision index before writing the new record.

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
