# improvement-264: Follow-up review fixes: stored XSS in the audit timeline, hidden feedback, moderation N+1, Open Graph data, taxon restore, batch upload proof, small consistency fixes

**Type:** improvement (a group of fixes, one task, five phases)
**Module:** `marketplace-app`, `marketplace-orchestrator`, `platform-commons`, `feedback-spring-boot-starter`, `provider-profile-spring-boot-starter`, `taxon-spring-boot-starter`, `user-spring-boot-starter`, `marketplace-rest-api`, `integration-tests`
**Priority:** high
**When:** independent, no blockers. It takes over the first-user administrator race of [improvement-052](improvement-052-first-admin-registration-toctou-race.md) (decided 2026-11-15); that task is closed together with this one.

## Current state

Items 1-3 and 10 come from a read-only follow-up review of the previous task's changes; items 4-9 and 11 come from a second review whose claims were checked against the code on 2026-11-15. Every item below is a statement about the code, not yet reproduced at run time unless it says so.

| Phase | Items | Content |
|---|---|---|
| 1 | 1 | Stored XSS in the audit timeline |
| 2 | 4, 5, 6 | Hidden feedback and replies, the author lookup sort, the moderation N+1 |
| 3 | 2, 3, 7 | Taxon restore, batch upload proof and orphan warning, first-user administrator race |
| 4 | 8 | Open Graph data of provider profiles and video advertisements |
| 5 | 9, 10, 11 | Deleted taxon chips, promotion badge colours, outdated CSS comment |

### Item 1. Stored XSS in the audit timeline (code-confirmed, no proof of concept run yet)

- Where: `marketplace-app/src/main/java/org/ost/marketplace/ui/views/components/audit/AuditChangeFormatter.java`, `addValueSection` (lines 78-95: `setProperty("innerHTML", trunc(value))`) and the `MediaChange` branch (line 70); `AuditTimelineRowRenderer.addSpan` (line 246).
- What is wrong: a changed field value from a snapshot goes into `innerHTML` unescaped. `AdvertisementSnapshotDto` writes `FieldChange(Fields.title, null, title())`, and an advertisement title is validated only by `@NotBlank @Size`; only the description is sanitized. No escaping function exists in `marketplace-app`, the orchestrator, `platform-commons` or the audit starter. The same shape applies to user names, taxon names and uploaded file names. The history is opened by moderators and administrators, so a title such as an `img` tag with an `onerror` handler is a stored attack on a privileged user.
- Trap: some values are HTML on purpose. `UiLabelHookImpl.markDeleted` returns `"<s>" + name + "</s>"` with the raw name, and a description is sanitized HTML. Escaping the whole value in the formatter would show tags literally or escape twice.
- Fix: a policy per field. Rich-text fields (description, about) go through the `HtmlSanitizer` policy; plain fields (titles, user and taxon names, file names) are escaped before they reach the HTML; `markDeleted` escapes the name inside its own markup. Cover every path that sets `innerHTML` from history data; do not trust a snapshot because its data once passed validation.
- Test: a proof of concept first (a title with an `img` `onerror` through each of the three paths, before the fix); then a unit test per path (no raw tag in the element, no double escaping, a deleted name still struck through, a description still formatted) and one Playwright scenario that opens the history of such an advertisement.

### Item 2. Taxon restore is not a conditional update

- Where: `taxon-spring-boot-starter/src/main/java/org/ost/taxon/repository/TaxonRepository.java`, `restore`; caller `TaxonService.restore`, which reads the row, throws `TaxonNotDeletedException` when it is not deleted, then calls the repository.
- What is wrong: two concurrent restores both pass the read, both run the `UPDATE`, the version grows twice and two restore audit entries are written. The end state is the same, so this is low severity.
- Fix: `AND deleted_at IS NOT NULL` in the `UPDATE`, and a count of zero throws `TaxonNotDeletedException`. No lock.
- Test: at repository level the first restore changes one row and the second zero; at service level the read is stubbed to still show the row deleted and the repository answers zero, which pins the exception. A sequential "restore twice" test is not enough: the read in the service throws before the `UPDATE`. A real two-thread test is not planned (unstable, and the conditional update guards the race by itself).

### Item 3. The batch upload fix is proven only with mocks; failure leaves objects in storage

- Where: `marketplace-orchestrator/src/main/java/org/ost/orchestrator/services/AdvertisementMediaService.java`, `uploadAll`.
- What is wrong: the tests verify calls (`uploadWithoutSnapshot` per file, one `captureSnapshot`), but nothing shows that the history of a three-file batch lists three names. When the k-th file fails, the database rolls back and the stored objects of files 1..k-1 stay in storage (the same as before the change; the gallery save path logs an error on rollback through `registerOrphanWarningOnRollback`, a private method tied to the gallery snapshot id, and deletes nothing).
- Fix: an integration test (three files, one snapshot, a diff with three names; a failing second file leaves no rows); a log-only orphan warning on rollback, by extracting the existing mechanism or repeating its few lines. No compensation architecture.

### Item 4. Hidden feedback and replies can still be edited and deleted

- Where: `feedback-spring-boot-starter/src/main/java/org/ost/feedback/services/FeedbackService.java` (`save` edit path, `saveComment` edit path, `deleteComment`: only `checkWithinEditWindow`, no check of `moderationStatus().isHidden()`); `marketplace-rest-api/src/main/java/org/ost/restapi/api/FeedbackApiController.java` (`toEntry` line 207 and `toReply` line 215 set `editable` without `hidden`); `marketplace-app` `FeedbackPanel` (line 228-230, controls at line 267) and `FeedbackReplyPanel` (line 177).
- Fix: reject the mutation in the service when the existing entry is hidden; follow the existing exception and 409 mapping of `ApiExceptionHandler` and `FeedbackErrorHandlingUtil`; `editable` is false when `hidden`; the panels render no edit or delete controls for a hidden entry.
- Test: service (all three paths, both hidden statuses), REST (409, and `editable=false` in the response), panels (no controls).

### Item 5. The author lookup of the moderation queue has no stable order

- Where: `FeedbackService.resolveAllMatchingAuthorIds` (line 353: `Sort.unsorted()` in a paged loop).
- Fix: `Sort.by(Sort.Order.asc(UserDto.Fields.id))`. Test: more than one page of matching users returns every id once.

### Item 6. Moderation view asks for the profile twice per card

- Where: `ModerationView.buildReportedProfileValue` (`providerProfileReadService.findById` and `enrichWithActor`) and `buildAuthorValue` (`findByActorId`), once per card.
- What is wrong: `ProviderProfilePort` has no batch read (only `findById`, `findByActorId`, `findExistingIds`, `findOwnerIds`).
- Fix: batch methods on `ProviderProfilePort` (by profile ids and by actor ids), exposed through `ProviderProfileReadService`, and one enrichment per page; the view keeps the maps for its cards. A contract change of `platform-commons`, to be recorded as a decision if it follows the usual bar.
- Test: the number of port calls for a page of N cards does not depend on N; the card content is unchanged.

### Item 7. First registered user and the administrator role

- Where: `UserService.register`, line 118: `countByFilter(...).equals(0L)` and then the save, with no protection against two concurrent registrations on an empty table.
- Decision: improvement-052 tracked this as an accepted risk; the owner decided to fix it here. When this item is done, improvement-052 is closed with this task (moved to the completed tasks, its row removed from the backlog, an archive entry added), and its listed options are weighed there before choosing one.
- Check the existing registration tests and fixtures first so their behaviour stays; a test for two concurrent registrations on an empty table.

### Item 8. Open Graph data

- Where: `marketplace-app/src/main/java/org/ost/marketplace/config/seo/OgMetaRequestListener.java`.
- What is wrong: for `/providers/{id}` the cached profile comes from `providerProfileReadService::findById`, which does not fill `actorName`, so `og:title` and the JSON-LD `name` fall back to the kind; `versionedImageUrl` emits an image for a lead attachment that is an uploaded video (`AttachmentMediaContentType.isUploadedVideo`) and calls `ad.getUpdatedAt().getEpochSecond()` without a null guard.
- Fix: enrich the cached profile with `ProviderProfileDisplayEnrichmentService.enrichWithActor`; no `og:image` and no JSON-LD `image` for an uploaded video; guard `updatedAt == null`.
- Test: OG metadata of a provider (name from the actor), of a video advertisement (no image), of an advertisement without `updatedAt`.

### Item 9. Deleted taxon chips of provider profiles

- Where: `ProviderProfileCatalogViewModeHandler` (`buildChipRow`) and `ProviderProfileViewModeHandler` have no `--deleted` class; `AdvertisementViewOverlayModeHandler` adds it for `taxon.isDeleted()`. Fix: the same class in both handlers and the style in `provider-profile-overlay.css`.

### Item 10. Promotion badge colours are hard-coded

- Where: `provider-profile-card.css`, `.provider-profile-promotion-badge` (`#7a4b00`, `#fff1cf`, `#f0c56b`). Fix: tokens in the `@layer tokens` block of `styles.css`, used by the badge.

### Item 11. Outdated CSS comment

- Where: `styles.css`, lines 2-4 ("the 29 imported component files still unlayered"). All 33 component files now sit in `@layer components`; the comment states the layer order only.

## Why change

Item 1 lets a user run a script in the session of a moderator or administrator. Items 4 and 5 let a hidden review change after moderation and make a multi-page author search unreliable. Items 6 and 8 cost needless queries and wrong shared-link previews. Items 2 and 3 are small integrity gaps and a missing end-to-end proof. Items 9-11 are visible inconsistencies.

## Expected benefit

- History values can no longer carry markup into a privileged user's page.
- A moderated entry stays as moderated; the queue costs a fixed number of queries per page.
- Shared links show the real name and no broken video image.
- The batch-upload history is proven by a database test.

## Approach

Five phases in the order of the table; each ends with the tests of its items and the full suite runs once at the end. Phase 1 starts with the proof of concept so the fix is measured against a failing test. Choices left to the phase: where exactly a field is classified as rich text or plain (a small set of field names in the formatter versus a flag on the change entry); the exception type for a hidden mutation (a new type in `platform-commons` mapped to 409, or an existing one); the shape of the batch read methods.

## Observed, not planned

- `AttachmentRepository.softDelete(id)` has no `deleted_at IS NULL` condition and ignores the row count, so a repeated delete overwrites the first deleter; whether a second history entry follows was not checked.
- A user update racing a delete can still update a row that was just soft-deleted, since a soft delete does not change the version; the window is tiny.
- `SqlPredicate` does not recognise `E'…'` strings, dollar quoting or quoted identifiers; it fails at construction (the safe direction) and no current predicate uses them.
- `SELECT EXISTS` instead of the review lookup is not worth it: the query matches the unique index.

## Related

- [improvement-052](improvement-052-first-admin-registration-toctou-race.md): the registration race of item 7; closed together with this task.
- [improvement-263](../completed/tasks/improvement-263-verified-defects-feedback-panel-moderation-user-lookup-taxon-restore-taxon-filter-sqlpredicate.md): the task whose changes this follow-up reviews (batch upload, taxon restore, moderation view).
- The decision records on Open Graph tags and deep links (marketplace-app) and on the moderation queue filtered, sorted and paged in SQL (orchestrator); found through `.claude/nav/adr-index.md`. None is re-opened.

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
