# improvement-263: Verified defects found in a review of the feedback panel, moderation view, user lookup, taxon restore, the taxon filter without the Taxon starter and SqlPredicate

**Type:** improvement (a group of small bug fixes, one task, six phases)
**Module:** `advertisement-spring-boot-starter`, `provider-profile-spring-boot-starter`, `platform-commons`, `marketplace-app`, `feedback-spring-boot-starter`, `user-spring-boot-starter`, `taxon-spring-boot-starter`, `marketplace-orchestrator`, `marketplace-rest-api`, `integration-tests`
**Priority:** high
**When:** independent, no blockers

## Current state (all items checked against the code on 2026-11-15)

Phases and items:

| Phase | Items | Content |
|---|---|---|
| 1 | 3, 6, 9 (confirmation part) | Confirm or reject the unverified claims with evidence, before any fix |
| 2 | 1 | Taxon filter set but the Taxon starter absent returns every record |
| 3 | 8 | `SqlPredicate` contract and how it is applied |
| 4 | 2, 3, 4, 5 | User-facing defects in the app (moderation view, feedback panel) |
| 5 | 6, 7, and 9 if confirmed | Data defects in the starters (soft-deleted users, taxon restore) |
| 6 | all | Full test run and the performance note |

### Item 1. Taxon filter set but the Taxon starter absent returns every record

- Where: `advertisement-spring-boot-starter/src/main/java/org/ost/advertisement/services/AdvertisementService.java`, `resolveTaxonPredicate` (line 47); `provider-profile-spring-boot-starter/src/main/java/org/ost/provider/services/ProviderProfileService.java`, `resolveTaxonPredicate` (line 49). Verified 2026-11-15.
- What is wrong: both use `taxonPortFactory.findIfAvailable().flatMap(...)`, so a requested category or city filter silently becomes no filter when the Taxon starter is absent; the UI hides the filter rows without the starter, the REST API does not.
- Fix: separate the states. No filter requested and no Taxon: plain query. Filter requested and Taxon present: apply it. Filter requested and Taxon absent: a typed unavailable error (`OptionalComponentUnavailableException` already exists in `platform-commons` and the REST error handler already maps it) or an empty result, whichever matches the current API conventions. Never all records. No new general mechanism.
- Test: for both services, no filter, category, city and category plus city without the starter; with the starter and valid filters, same page and count semantics; plus a REST-level test.

### Item 2. Moderation view shows the reported date as raw UTC text

- Where: `marketplace-app/src/main/java/org/ost/marketplace/ui/views/main/tabs/moderation/ModerationView.java`, line about 151. Verified 2026-11-15.
- What is wrong: the date is shown as `String.valueOf(item.getCreatedAt())`.
- Fix: use the project's human format. `TimeZoneUtil.formatInstantHuman(Instant)` exists in `marketplace-app/src/main/java/org/ost/marketplace/ui/query/utils/TimeZoneUtil.java` (line 41); an `InstantFormatter.formatInstantHuman` also exists in `marketplace-app/.../services/i18n/InstantFormatter.java`. Use the one the neighbouring views use.
- Test: UI or unit check of the shown text.

### Item 3. Moderation view may show HTML entities raw (UNVERIFIED)

- Where: same view, `buildContentValue` (lines about 165-169): `item.getContentText()` goes into `new Span(text)`. Verified 2026-11-15 that the line exists; the effect is UNVERIFIED.
- What is wrong: the text went through `HtmlSanitizer` at save time, so entities such as `&#39;` or `&amp;` may show raw.
- Fix: after Phase 1 confirms what is stored, render the text the same way `FeedbackPanel` and `FeedbackReplyPanel` render the same text. Keep the star prefix separate.
- Test: a feedback text with an apostrophe and an ampersand shows as typed.

### Item 4. Feedback panel offers "add" again when the own entry is on another page

- Where: `marketplace-app/src/main/java/org/ost/marketplace/ui/views/components/FeedbackPanel.java`, line about 201 (`hasOwnEntry` in `refreshList`). Verified 2026-11-15.
- What is wrong: `hasOwnEntry` comes only from the current page of entries, so a user whose own feedback is on another page sees the add button and the save fails with a duplicate key. `FeedbackRepository.findByAuthorAndEntity` (feedback starter) exists but is not exposed through the service, the port or the app's access service.
- Fix: expose a read through the existing layers (starter service, `FeedbackPort`, the port implementation, the app's access service, returning false when the starter is absent) and use it in `refreshList`. Module rules: no starter-to-starter dependency, the orchestrator compiles only against `platform-commons`.
- Test: own feedback on page 2.

### Item 5. Feedback create is not wrapped in the error handler

- Where: same panel, `buildForm` (line about 377); the edit and report paths (lines about 282 and 309) use `FeedbackErrorHandlingUtil.runCatchingFeedbackErrors`. Verified 2026-11-15.
- What is wrong: the submit calls `feedbackWriteService.create(...)` without the wrapper, so a duplicate key, a rate-limit exception or a length error from the sanitizer is an unhandled Vaadin error.
- Fix: wrap it like the other two paths.
- Test: each error surfaces as a notification.

### Item 6. A soft-deleted user is still found by id

- Where: `user-spring-boot-starter/src/main/java/org/ost/user/repository/UserRepository.java`, `findById` (line 83) delegates to `crud.findById`. Verified 2026-11-15.
- What is wrong: soft-deleted users are returned, so `UserService.findById`, `save` and `delete` work on them (REST GET and PUT of a deleted user; a second delete may write a duplicate DELETED audit entry, UNVERIFIED: read `softDelete` and `UserService.delete`).
- Caution: other callers rely on seeing the row (for example `refreshSecurityContext` at line about 147, the snapshot restore, the nightly cleanup). List every caller of `repository.findById` before changing anything.
- Fix: probably a `findActiveById` used only where an active user is meant, plus checking the updated row count of `softDelete` before the audit event is captured. The exact change is decided after Phase 1.
- Test: 404 on GET, PUT and DELETE after a soft delete, one audit entry.

### Item 7. Taxon restore does not undo everything the soft delete wrote

- Where: `taxon-spring-boot-starter/src/main/java/org/ost/taxon/repository/TaxonRepository.java`, `restore` (line about 110). Verified 2026-11-15.
- What is wrong: `restore` only sets `deleted_at = NULL`; `softDelete` also sets `deleted_by` and bumps `version`.
- Fix: `restore` clears `deleted_by`, bumps `version` and sets the updated columns the table has. Verify the column names in the Liquibase changelog first; the actor argument may need to be passed down.
- Test: after a restore `deleted_by` is null and the version increased.

### Item 8. `SqlPredicate` accepts text it should reject, and shares mutable values

- Where: `platform-commons/src/main/java/org/ost/platform/core/model/SqlPredicate.java`; `advertisement-spring-boot-starter/src/main/java/org/ost/advertisement/repository/AdvertisementRepository.java`, `buildTaxonClause` (line about 116); `provider-profile-spring-boot-starter/src/main/java/org/ost/provider/repository/ProviderProfileRepository.java`. Verified 2026-11-15.
- What is wrong: the constructor already rejects `;`, `--`, `/*`, bad parameter names and a parameter missing from the text. Missing: the reverse check (a `:placeholder` in the text without a parameter, taking care of `::` casts and string literals; if reliable checking needs a parser, state the minimal contract and document it instead), blank sql, and mutable values (`Map.copyOf` keeps the same `Long[]`, so arrays must be copied defensively). `buildTaxonClause` puts the predicate parameters into the statement's parameter source with `addValues`, which overwrites an equal key silently; the names start with an underscore, so a collision is unlikely.
- Fix: add the three checks or document the contract; decide whether a collision guard is warranted; check how `ProviderProfileRepository` applies the predicate and use one way in both repositories (the `asAndClause` use and a direct clause are unified).
- Test: a unit test for each point listed.

### Item 9. Batch upload may leave only the last file in the audit entry (UNVERIFIED, may be rejected)

- Where: `marketplace-orchestrator/src/main/java/org/ost/orchestrator/services/AdvertisementMediaService.java`, `uploadAll` (lines about 37-53) calls `attachmentMediaService.upload` per file and then `AdvertisementSaveService.recordMediaChange` (line about 100) in `marketplace-orchestrator/src/main/java/org/ost/orchestrator/services/AdvertisementSaveService.java`, which builds the current snapshot through `getLatestSnapshotId`. Verified 2026-11-15 that these lines exist; the effect is UNVERIFIED.
- Question: batch upload creates one attachment snapshot per file, so the audit entry may show only the last file.
- Check: read `AttachmentService.upload` and the snapshot repository and state whether intermediate snapshots are lost from the audit view. Fix only if confirmed.

## Why change

Items 1, 4, 5 and 6 let a user or a client see wrong results or hit an unhandled error: all records returned for a category filter, a duplicate-key failure on feedback, a deleted user readable and writable. Items 2, 3 and 7 show wrong or incomplete data. Item 8 leaves a small gap in the guard that protects a SQL fragment built outside the owning repository.

## Expected benefit

- A filter that cannot be applied never returns every record.
- Feedback and moderation show correct text and dates; errors surface as notifications.
- A deleted user is not found, changed or deleted again, and has one audit entry.
- A restored taxon carries the same state as a never-deleted one.
- `SqlPredicate` has a documented, tested contract.

## Approach

Six phases, each finishable and verifiable on its own and in this order. Each phase ends with the tests of its own items; the full suite runs once at the end (Phase 6).

1. **Phase 1, confirm the unverified items (items 3, 6, 9).** Item 3: check what is stored and how `FeedbackPanel` and `FeedbackReplyPanel` render it. Item 6: list every caller of `repository.findById` and read `softDelete` and `UserService.delete` for the duplicate audit entry. Item 9: read `AttachmentService.upload` and the snapshot repository. Each is confirmed or rejected with evidence, recorded in this file, before any fix.
2. **Phase 2, dangerous behaviour (item 1).** The service change in both starters with its tests, including the REST-level test and the PostgreSQL integration cases (see Verification).
3. **Phase 3, `SqlPredicate` (item 8).** The contract checks and the single way of applying the predicate in both repositories, with unit tests.
4. **Phase 4, user-facing defects in the app (items 2, 3, 4, 5).** Moderation view date and text; feedback panel own-entry check across pages and the error handling on create.
5. **Phase 5, data defects in the starters (items 6, 7, and 9 if Phase 1 confirmed it).** Soft-deleted users on lookup, taxon restore.
6. **Phase 6, verification.** The full test run and the performance note.

Choice inside item 1: a typed error keeps a failing request visible to the caller; an empty result is quieter but can look like "no matches". Pick the one that matches the current API conventions, the Phase 2 reading decides.

## Verification

- Unit tests for every item.
- PostgreSQL integration tests for the taxon filter: no filter, one category, several categories, city, category plus city, empty category set, scope with ids plus predicate, and absence of the Taxon starter.
- The architecture tests (`ArchitectureRulesTest`).
- The project script `bash scripts/build-and-test.sh --unit --integration --sandbox`.
- Performance: no claim that the EXISTS filter is faster without `EXPLAIN (ANALYZE, BUFFERS)` on representative data; if none exists, that is recorded here as a limit of the result.

## Checked and rejected (2026-11-15), not to be done

- "An empty category set becomes no filter": rejected, the predicate uses `ANY('{}')`, which matches no rows.
- "`OptionalComponentUnavailableException` is dead code": rejected, it is used by `ComponentFactory` and the REST error handler.
- "A missing ArchUnit rule for constructing `SqlPredicate`": rejected, the rule exists in `ArchitectureRulesTest`.
- "Google Fonts import": rejected, none found.
- "`static void main` in `Application` is not public": rejected, the application is deployed regularly; not shown to be a defect.

## Related

- The decision records on the category and city filter as a Taxon-built SQL predicate the owner splices into its own statement (taxon starter), on `TaxonPort` exposing a typed SQL predicate (platform-commons), and on the REST list filter and sort binding onto the domain filter (marketplace-app); found through `.claude/nav/adr-index.md`. None is re-opened: item 1 closes a gap in how they are applied when the Taxon starter is absent, item 8 hardens the predicate type they introduced.
- The decision record on `TaxonRepository.findByIds()` returning soft-deleted rows is the reason item 7 touches only `restore`.
- [improvement-133](improvement-133-deferred-oversized-review-findings.md): the bucket for findings too large for a batch; nothing here is deferred to it.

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
