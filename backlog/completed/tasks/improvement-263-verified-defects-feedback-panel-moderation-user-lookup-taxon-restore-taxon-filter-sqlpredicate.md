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

## Phase 1 findings (2026-11-15)

- Item 3 CONFIRMED: `HtmlSanitizer.sanitize` (OWASP policy) stores HTML (entities such as `&#39;`, tags such as `<b>`); `FeedbackPanel` renders it through the element property `innerHTML`, `ModerationView.buildContentValue` puts it into `new Span(text)` as plain text, so entities and tags show raw. Fix: render the text part as HTML like `FeedbackPanel`, keep the star prefix a separate plain-text element.
- Item 6 CONFIRMED: `UserRepository.findById` is `crud.findById` with no `deleted_at` filter. Callers of `repository.findById` in `UserService`: `save` (two calls), `delete`, `findById`, `refreshSecurityContext`. `softDelete` has `deleted_at IS NULL` in its WHERE, so a second delete updates 0 rows, yet `UserService.delete` still calls `captureDeletion` afterwards: the duplicate DELETED audit entry is real. Decision: add `UserRepository.findActiveById` (SQL with `deleted_at IS NULL`), used by `save`, `delete` and `findById`; `refreshSecurityContext` keeps `findById`; `softDelete` returns the updated row count and `delete` throws `NoSuchElementException` on 0 before the audit capture.
- Item 9 CONFIRMED: every `AttachmentService.upload` captures its own snapshot whose stored diff covers only that file; `AdvertisementSaveService.recordMediaChange` points the audit entry at the latest snapshot id, and the timeline reads the diff of exactly that snapshot (`getChangesBySnapshotId`), so a batch of N files shows only the last file. Decision: a batch upload that captures one snapshot for the whole batch (new `AttachmentPort` batch method; the `AttachmentPort` contract change is recorded as an ADR in step 4c).

## Decisions made while implementing (2026-11-15)

- Item 1: a filter counts as requested when `categoryIds` or `cityTaxonId` is non-null (an empty category set stays "requested", matching the port contract); requested and no Taxon starter throws `OptionalComponentUnavailableException` (REST answers 503, the existing handler); nothing requested never touches the factory. The old REST test that expected ignored filters is rewritten to expect 503.
- Item 6, deviation from the task's test line: GET of a soft-deleted user stays as it is. `UserPort.findById` is also what the advertisement and provider-profile display enrichment uses to name an author whose account was deleted while the listing remains (the purge is blocked while such a listing exists), so filtering it would blank author names. Only the mutation paths (`UserService.save`, `delete`) use `findActiveById`, so PUT and DELETE of a deleted user end in `NoSuchElementException` (404) and the deletion is audited once. GET of a deleted user is an open question for the owner.
- Item 8: no collision guard in the repositories: predicate parameter names must start with an underscore and no statement of the consuming repositories uses that prefix, so a collision cannot happen; the contract is stated in the `SqlPredicate` Javadoc. Both repositories now join the predicate through `SqlPredicate.asCondition()`.
- Item 9: new `AttachmentPort.uploadWithoutSnapshot`; the batch calls it per file and `captureSnapshot` once, so the history entry carries the whole batch. A boolean-flag private method in `AttachmentService` keeps the storage compensation (delete of the stored file when the save fails) in one place.
- Item 4: `FeedbackPort.existsByAuthor` through `FeedbackPortImpl`, `FeedbackService` (reuses `FeedbackRepository.findByAuthorAndEntity`) and `FeedbackAccessService.hasFeedbackBy` (false without the feedback starter).

## Autopilot plan (2026-11-15)

**Plain-language:** Nine small bugs from a review: a category filter that silently shows everything when the taxonomy module is missing, a deleted user that can still be read and edited, a restored category that keeps traces of its deletion, a feedback form that offers "add" when the user already left feedback, and some wrong text and dates on the moderation screen. Three claims are not yet proven, so they are checked first and fixed only if real. Result: each bug fixed with a test, nothing committed.

**Technical layer (order: phases 1 to 6, direct implementation in the main thread because items 1, 4, 6 and 8 still carry design choices; items 2, 5 and 7 are mechanical once Phase 1 reading is done and go to Haiku):**

- **Summary, Phase 1 (read only):** item 3 read what `HtmlSanitizer` stores and how `FeedbackPanel` renders it; item 6 callers of `repository.findById` in `UserService` (lines 78, 80, 89, 138, 147 found so far) and `softDelete` (returns void, no row count) with `UserService.delete` (line 87); item 9 read `AttachmentService.upload` and the snapshot repository. Each verdict (confirmed or rejected, with evidence) is written into this file. A rejected item is dropped.
- **Summary, Phase 2 (item 1):** in `AdvertisementService.resolveTaxonPredicate` and `ProviderProfileService.resolveTaxonPredicate`, when a category or city filter is requested and `taxonPortFactory.findIfAvailable()` is empty, throw `OptionalComponentUnavailableException` (the choice is confirmed against the REST error handler first); no filter requested: plain query. Unit tests in both services, one REST-level test, PostgreSQL integration cases from Verification.
- **Summary, Phase 3 (item 8):** `SqlPredicate` compact constructor: reject blank `sql`, reject a `:name` placeholder in the text that has no parameter (skipping `::` casts and quoted literals; contract documented in the Javadoc if a parser would be needed), copy array values defensively. Unify how `AdvertisementRepository.buildTaxonClause` and `ProviderProfileRepository` apply the predicate (one way, `asAndClause`). Collision guard only if the reading shows a real risk. A unit test per point.
- **Summary, Phase 4 (items 2, 3, 4, 5):** `ModerationView` shows the date with the helper the neighbouring views use; item 3 only if confirmed; `FeedbackPanel.buildForm` wraps `feedbackWriteService.create(...)` in `FeedbackErrorHandlingUtil.runCatchingFeedbackErrors`; own-entry check across pages exposed through starter service, `FeedbackPort`, port implementation and the app's access service (false when the starter is absent) and used in `refreshList`. Tests for each.
- **Summary, Phase 5 (items 6, 7, 9 if confirmed):** `UserRepository` gets an active-only lookup used where an active user is meant (REST GET, PUT, DELETE paths), `softDelete` checks the updated row count before the audit event; `TaxonRepository.restore` clears `deleted_by` and bumps `version` (column names checked in the Liquibase changelog first). Integration tests for both.
- **Summary, Phase 6:** `ArchitectureRulesTest`, then step 4 of autopilot (Sonar, sync-docs, full `scripts/ci.sh`; Playwright only if the UI tests need it). A performance note is recorded as "no EXPLAIN data, no claim".
- **Haiku batch (exact diffs known, no open judgment, three independent files, three parallel Haiku calls):**
  1. Item 5, `marketplace-app/src/main/java/org/ost/marketplace/ui/views/components/FeedbackPanel.java`, `buildForm` submit listener: replace the three lines `feedbackWriteService.create(access.getCurrentUserId(), entityRef.entityId(), ratingField.getValue(), textField.getValue());` / `notificationService.success(FEEDBACK_NOTIFICATION_SAVED);` / `addFormOpen = false;` / `refresh(entityRef);` (the four statements after the blank-check `return;`) by one `FeedbackErrorHandlingUtil.runCatchingFeedbackErrors(notificationService, () -> { ...the same four statements... });`, the same shape as the report path.
  2. Item 2, `marketplace-app/src/main/java/org/ost/marketplace/ui/views/main/tabs/moderation/ModerationView.java` line 151: `new Span(String.valueOf(item.getCreatedAt()))` becomes `new Span(TimeZoneUtil.formatInstantHuman(item.getCreatedAt()))`, plus `import org.ost.marketplace.ui.query.utils.TimeZoneUtil;` (the static helper is what `EntityMetaPanel` and `ApiKeysViewModeHandler` use; no new field).
  3. Item 7, `taxon-spring-boot-starter/src/main/java/org/ost/taxon/repository/TaxonRepository.java` `restore`: SQL `UPDATE taxon SET deleted_at = NULL WHERE id = :id` becomes `UPDATE taxon SET deleted_at = NULL, deleted_by = NULL, version = version + 1 WHERE id = :id` (columns checked in `001-taxon.xml`; `softDelete` writes only `deleted_at`, `deleted_by`, `version`, so nothing else is undone).
  Tests for these three, all other items, the Phase 1 reading and the review stay with the main thread: they need judgment or the existing test shape is not yet known.
- **Agent:** yes for the Haiku batch above; no for the rest. Plus the `deep-review-orchestrator` review of step 3.
- **Model:** haiku for the batch; `—` for direct work.
- **Input:** the files named per item above.
- **Result:** items fixed or rejected with evidence, tests green, task moved to `backlog/completed/tasks/`, left staged and uncommitted.

## Operational notes
- token_cost_review: 177053
- token_cost_research: 70101
- token_cost_verification: 876645
- review_signal_ratio: 1 / 1
- context_loading_task_type: Cross-module feature
- context_loading_consulted: yes
- context_loading_matched: no
- flows_situation: a scoped, already-agreed multi-step task that just needs building
- flows_chosen: /autopilot
- flows_matched: yes
- haiku_decomposition_used: yes
- haiku_decomposition_dispatch_count: 13
- haiku_decomposition_rework_needed: 0 / 13
- adrs_referenced: none

### Agent calls
- Mechanical edits: feedback create wrapped in the error handler | subagent_type=general-purpose (haiku) | tokens=66436 | tool_uses=6 | duration_s=45 | mode=background | batch=haiku-edits
- Mechanical edits: moderation reported date in the human format | subagent_type=general-purpose (haiku) | tokens=66717 | tool_uses=8 | duration_s=44 | mode=background | batch=haiku-edits
- Mechanical edits: taxon restore clears deleted_by and bumps version | subagent_type=general-purpose (haiku) | tokens=61762 | tool_uses=5 | duration_s=38 | mode=background | batch=haiku-edits
- Self-review of the uncommitted diff | subagent_type=deep-review-orchestrator | tokens=177053 | tool_uses=39 | duration_s=764 | mode=background | batch=solo
- Javadoc audit, ten modules | subagent_type=general-purpose (haiku) | tokens=876645 | tool_uses=84 | duration_s=1580 | mode=background | batch=sync-docs-javadoc
- Why the Sonar step failed | subagent_type=dagu-analyst | tokens=40980 | tool_uses=5 | duration_s=36 | mode=background | batch=solo
- New violation and coverage gaps (no SonarQube tool was available, returned nothing) | subagent_type=sonar-analyst | tokens=29121 | tool_uses=1 | duration_s=46 | mode=background | batch=solo

### Script/command runs
- scripts/activity-monitor.sh -- build-and-test.sh --unit --integration --sandbox | duration_s=76 | mode=background | result=fail (compile error in a new test)
- scripts/activity-monitor.sh -- build-and-test.sh --unit --integration --sandbox | duration_s=526 | mode=background | result=fail (one new unit test needed a Vaadin session)
- scripts/activity-monitor.sh -- build-and-test.sh --unit-test ModerationViewTest --no-integration | duration_s=189 | mode=background | result=pass
- scripts/activity-monitor.sh -- ci.sh --foreground --sonar | duration_s=805 | mode=background | result=fail (quality gate: one regex issue, new-code coverage 72.1)
- scripts/activity-monitor.sh -- ci.sh --foreground --sonar | duration_s=997 | mode=background | result=pass
- scripts/activity-monitor.sh -- ci.sh --foreground | duration_s=1582 | mode=background | result=pass
- docs/architecture/scripts/generate-architecture-model.sh | duration_s=n/a | mode=background | result=pass

### Commands used
- /autopilot | uses=1 | failed=0 | note=six phases of nine small fixes planned once, built, reviewed, verified and documented in one run
- /sync-docs | uses=1 | failed=0 | note=ten parallel Haiku Javadoc audits found one stale class comment of this change and several older ones left for a full audit
