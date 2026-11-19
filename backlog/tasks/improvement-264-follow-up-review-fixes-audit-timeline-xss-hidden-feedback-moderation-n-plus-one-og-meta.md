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

Five phases in the order of the table; each ends with the tests of its items and the full suite runs once at the end. Phase 1 starts with the proof of concept so the fix is measured against a failing test. Each phase gets its exact diffs presented and approved before it runs; mechanical steps with a fully stated diff go to a Haiku agent, the main thread reviews the diff and runs the tests.

### Decisions (2026-11-16)

- **Item 1:** no trust flag on `FieldChange`. Every history value is plain text and reaches the page through `setText`, never `innerHTML` (the four sites: `AuditChangeFormatter.addValueSection` twice, its `MediaChange` branch, `AuditTimelineRowRenderer.addSpan`). Deleted taxons keep their strikethrough through a new sealed variant `ChangeEntry.ListChange(field, from, to)` whose items are `Item(text, struck)`; the orchestrator sends names and the flag, the UI draws the strikethrough. `UiLabelHook.markDeleted` and `nameOrStrikethrough` go away. A description in the history becomes plain text (this also ends `trunc` cutting HTML mid-tag). First step before code: check whether `ChangeEntry` is stored in the database (it has a Jackson type discriminator) so old rows stay readable.
- **Item 3:** the private `registerOrphanWarningOnRollback` of `AdvertisementSaveService` is extracted into one shared component and used by both save paths (no copied lines).
- **Item 4:** a new `FeedbackHiddenException` in `platform-commons` (`feedback/model`), mapped to 409 like the sibling exceptions.
- **Item 6:** `ProviderProfilePort.findByIds(Set<Long>)` and `findByActorIds(Set<Long>)` returning maps; `ProviderProfileReadService` exposes them with one enrichment per page; `ModerationView` makes one call per page.
- **Item 7:** `pg_advisory_xact_lock` in the user repository, taken at the start of `register`; the options of improvement-052 are read and weighed before this step runs.
- **Item 9:** if `ProviderProfileDto` carries no deleted flag for category and city, it is added to the DTO and passed to `ProviderProfileViewModeHandler`, not worked around in the UI.
- **Item 1, decision records:** the orchestrator decision that moved the advertisement audit enrichment behind the forwarder SPIs made `UiLabelHook.markDeleted` return strikethrough markup; this task reverses that part, so that decision is changed in place through `/record-decision` (with its `History` line) in the same change, and the `markDeleted` mention in `.claude/rules/marketplace-app.md` is removed. Found through `.claude/nav/adr-index.md`.
- **Item 1, closed tasks:** improvement-008 chose a strikethrough over a textual "(deleted)" suffix by explicit user direction, which this task keeps; improvement-005 already replaced `innerHTML` by visible text (`HtmlExcerptUtil.plainText`) for the card excerpt, the precedent for showing a rich-text field as text in the history.
- **Item 1, tests:** the existing Playwright scenario of the deleted-category strikethrough (`playwright/e2e/03-marketplace-promotion-flow.spec.js`, helper `assertActivityDiffHasStruckThroughCategory` in `playwright/e2e/_flows/category.flow.js`, which looks for an `s` element) is extended with an advertisement whose title is a script payload, instead of writing a new scenario; a JSON round-trip test of `ListChange` is added next to the existing Jackson configuration test, since REST and MCP serialize `ChangeEntry`.
- **Item 1, REST:** `ListChange` is flattened to a plain `FieldChange` (names joined by a comma, no markup) in `ActivityHistorySupport`, so the public JSON contract stays as it is and the HTML that deleted names carry today leaves the API.
- **Item 3:** a log-only warning on rollback is the minimum already chosen in improvement-069; the shared component replaces the private method of the gallery save path.
- **Item 5:** the author lookup keeps the behaviour fixed in improvement-254 (no user starter returns an empty queue when an author name is given) and the optional-starter rule of improvement-252.
- **Item 6:** the new `ProviderProfilePort` methods carry no `Locale` (the port decision that dropped it), and the contract change is recorded as a decision in `platform-commons` like the earlier port additions; the moderation queue decision already limits author-name resolution to the current page, and the batch methods follow the same principle.
- **Item 7 (decided 2026-11-16):** an advisory transaction lock in the registration, because the owner chose to fix the race and not to change the policy of the first administrator; the three options of improvement-052 were weighed: removing the automatic administrator changes the onboarding policy, a flag column with a partial index costs a schema change for the same guarantee. The description of the first-user behaviour in the user starter documentation is checked in the same change.
- **Items 10 and 11:** the badge colours follow the decisions on relative-colour-syntax accent derivation and on verifying Shadow DOM colours by real colour swaps; the theme stylesheet test checks only the order of `@import` and `@layer` statements, so the comment fix does not touch it.

### Execution plan

| Phase | Main thread | Haiku (exact diff stated first) |
|---|---|---|
| 1 | proof-of-concept tests, persistence check, Playwright scenario | `ListChange`, producers, `setText` rendering, unit tests |
| 2 | locate the REST exception handler | hidden checks in `FeedbackService`, `editable && !hidden` in REST, panels without controls, author sort, batch port methods and the moderation view |
| 3 | weigh the options of improvement-052 | conditional taxon restore, orphan-warning component, integration test, advisory lock |
| 4 | none | enrich the cached profile, no image for an uploaded video, `updatedAt` guard, three tests |
| 5 | check the DTO for the deleted flag | `--deleted` class and style, colour tokens, comment fix |

Every Haiku result is checked by reading the real diff and running the relevant tests.

### Progress

- Phase 1, item 1: code, unit and integration tests, decision records and the rule against type branching done 2026-11-16; the Playwright scenario (the existing deleted-category scenario extended with a payload title) is still open.
- Phase 2, items 4, 5, 6: done 2026-11-16. Hidden entries are immutable (`FeedbackHiddenException`, 409; `isEditable()` false for a hidden entry in both DTOs), the author lookup sorts by user id, `ProviderProfilePort.findByIds`/`findByActorIds` and one page-level read in the moderation view. No decision record for the two additive read methods (bar not met).
- Phase 3, items 2, 3, 7: done 2026-11-16. Taxon restore is a conditional update (zero rows throws `TaxonNotDeletedException`), `StorageOrphanWarning` is the one shared rollback warning used by the form save and by the batch upload, registrations take a transaction-scoped advisory lock (`UserRepository.lockRegistrations`). Open: the race test has not been run against code without the lock to prove it fails there.
- Phase 4, item 8: done 2026-11-16. The profile page title is the actor name, no preview image for an uploaded video file, no `?v=` when `updatedAt` is unknown; the Open Graph decision record was refined and stamped.
- Phase 5, items 9, 10, 11: code and unit tests done 2026-11-16 (shared `TaxonChipRowUtil`, promoted-colour tokens, layer-order comment and three more ticket-number comments), build verification and the Playwright steps still open.

- Phase 10: done 2026-11-16. The account view reads the plain profile through `ProviderProfileReadService`; contract on `uploadAll`; hardened tests (XSS text cases, `plain()`, REST history with a deleted category, restore version and single audit entry, concurrent taxon restore).
- Phase 8a: done 2026-11-16. Provider profile save, delete and restore require the owner or an administrator (`AuthorizationService.requireCanEditAccount`); REST and MCP descriptions, two rule files and two decision wordings corrected; the moderator matrix tests now expect 403 and an unchanged profile, an administrator case added.
- Phase 11: done 2026-11-16. API key revoke is one conditional update with the row count deciding (`NoSuchElementException` or `ApiKeyAlreadyRevokedException`), a deterministic concurrent test; the unneeded `@DependsOn("userLiquibase")` removed from the advertisement and provider profile starters, with two starter-independence tests.
- Phase 6: done 2026-11-16. The settings form and its restore follow `isStrictOwner`; `UserView` and the taxon management views fail closed through `canView()`; account decision sentence corrected; tests for both views, Playwright step for an administrator on another user's settings (not run yet).
- Phase 7: done 2026-11-16. `FeedbackPort.findExistingFeedbackIds/findExistingCommentIds`, wired into `EntityExistenceService`; labels and type styles for both feedback types in the timeline; tests for existence per type, the two queries and the renderer.
- Phase 8: done 2026-11-16. Unknown taxon on update answers 404, taxon delete and restore answer 503 without the starter, promotion data on every profile write response, creation tool wording, trimmed registration email, preview path accepts a slug, `UserPort.findActiveById` for a 404 on a deleted user (display callers keep `findById`).
- Phase 9: done 2026-11-16. After a gallery restore without new files a snapshot is captured and its id recorded (the unused pending-id field removed), `recordAttempt` in the contact reveal, seven unused imports removed, gallery unit test.

- Phase 12: done 2026-11-17. `UserView.refresh` also empties the grid, the known total and the refresh button without rights; a grid-level test; two more gallery cases (the removal after loading restores exactly the remaining URLs, two restores in a row record their own ids).
- Phase 13: done 2026-11-17. The JSON-LD of the preview page writes every `<` as `\u003c`; parameterized tests with a closing script tag, a comment opener and plain angle brackets in an advertisement title and a profile actor name, read back from the served HTML.
- Phase 14: done 2026-11-17. `FailureRateLimiter.checkAllowed` reads the counter with `getIfPresent`, so a check creates no entry (and the window starts at the first failure, as documented); tests of the unchanged behaviour stay in the kernel's own test class, the new behaviour is in an integration test.
- Phase 15: done 2026-11-17. `softDelete` of advertisements and taxa states `deleted_at IS NULL`; a repeated delete with the current version is refused and keeps the first deleter.
- Coverage of the first Sonar gate (new coverage 78.6 percent below 80): tests for the batch profile reads through the port, the existence lookups of reviews and replies, `hasPrevious` and `SqlColumn`; the next scan gave 87.8 percent and a passing gate.

- Phase 16: done 2026-11-17. The two moderation tool descriptions and their parameters name the reply's own id as listed by the queue, not the id of its review.
- Phase 17: done 2026-11-17. The advertisement form handler keeps a gallery-changed flag; `hasChanges()` is the binder or the flag, so Save stays enabled and the unsaved-changes question is asked after a gallery-only change; cleared on save and discard; a unit test with mocked collaborators.
- Phase 18: done 2026-11-17. The filter and sort registered through `QueryBlock` report through one handler that recomputes the highlight from both; a parameterized test.
- Phase 19: done 2026-11-17. `TaxonAssignmentService.replaceAssignments` refuses an unknown taxon id with a 400 naming it (one existence query, nothing assigned); `ApiExceptionHandler` answers a missing required header in the error format; a service test and a Level 3 scenario (unknown category and city on both resources, a missing `If-Match`).
- Phase 20: done 2026-11-17. `UserPort.findIdsByName` (additive, deleted accounts included) replaces the paging loop of the moderation author search; repository, lookup and feedback service tests.
- Phase 21: done 2026-11-17. A status change back to new clears the moderation reason, a change to confirmed-hidden keeps it; two repository tests.

- Phase 22: done 2026-11-18. The REST restore description and the MCP restore tool say the gallery returns to the recorded gallery when the snapshot has one; the four history tool descriptions say an unknown or deleted id answers an empty list.
- Phase 23: done 2026-11-18. `HtmlSanitizer.sanitizeRequired` refuses a result with no visible characters; the advertisement description, the review text and the reply text use it; parameterized tests in the library and in the three services.
- Phase 24: done 2026-11-18. The multi-select style of the advertisement filter, the localized provider kind in the account view (the text assertions of the Playwright spec follow), a blank review, reply or report submit flags the field invalid until the next input (`UiTextArea.flagIfBlank`), the two unused settings removed from `application.yml`.
- Phase 25: done 2026-11-18. The feedback aggregate of an unknown provider profile answers 404 like the list; unit and scenario tests.
- Phase 26: done 2026-11-18. The browser assertion proved the finding: after a direct visit to `/providers/{id}` the address was `/`. The call that replaced the history entry after the overlay opened was removed (the overlay's own push already syncs the address and the base); the deep link tests of both specs assert the address and pass.
- Phase 27: done 2026-11-18. Tests for the discard of a create form, the soft-deleted taxon in the existence lookup and the cleared reason for a review and a reply; the rule for soft-deleted taxa is stated in one line.

- Phase 28: done 2026-11-18. The settings form takes the stored version after each save, so a second save without closing the overlay no longer fails; the API key filter is created by the security configuration instead of being a Spring component, so it joins only the API chains (pinned by a level 3 test that no servlet filter bean of that type exists); an upload is stored under the content type detected from its bytes and a file of a type outside the whitelist is refused with a message naming the detected type; browser steps: an upload after a direct visit to `/ads/{id}` and a repeated settings save; a text area case for a second empty submit.
- Phase 29: done 2026-11-18, committed. A taxon created in the overlay stays open as an edit of the created entity, so a second save updates instead of duplicating; the owner of a SUPPORT profile can save (the kind check looks at the stored kind); the upload stream is closed when the storage upload throws; the moderation view unregisters its pagination bar when destroyed; a reply shows its action row only when it has a button.
- Phase 30: done 2026-11-18. Confirming a violation records the stored reason in the audit snapshot (review and reply); the Telegram placeholder no longer suggests an `@`; the timeline actor row goes through the shared row method, so the apply highlight also follows the sort (unit test); the edit forms of a review and a reply show and compare the visible text of the stored markup, so an apostrophe survives an edit (browser step); the timeline page keeps its `@Min(0)` (the only guard on that path, which reaches SQL directly) and the API error handler answers it with the standard error body (test asserts the body); a level 2 test pins the snapshot reason, and a browser step covers an owner saving a SUPPORT profile.
- Phase 31: done 2026-11-19. The user delete runs advertisements, provider profile, API keys and the account in one transaction (level 2 test fails when the transaction is removed); the interactive login limiter key is trimmed and lower-cased like the REST one; a taxon save reads the saved entity once and the overlay uses it; a test pins that a file declared as one image type is stored under the detected type. The account name refresh was dropped: nothing shows the principal's name.
- Phase 32: done 2026-11-19. The REST upload closes every opened stream when a check or the service rejects the batch; advertisement title and description and user name, email and role sorts have an id tiebreaker; the timeline's "Show more" starts hidden; a date filter ends its day at microsecond precision (Postgres rounds nanoseconds to the next midnight, pinned by a level 1 test); the review and reply edit forms keep line breaks and both texts show them; the contact channel lists answer 404 for an unknown advertisement or profile; the MCP upload tool answers a tool error for a missing file field; two fields became locals.
- Phase 33 and 35: done 2026-11-19. Emails are stored and compared in lower case: the value type `EmailAddress` (shared kernel) trims and lower-cases, and registration, the lookup and both login limiter keys use it, so the rule is written once; the first user change file carries a check constraint that forbids ASCII capitals; tests for the type, registration, lookup and the constraint (including a Greek address that Java and the database fold differently); the decision is recorded; browser steps sign in with a capitalised address and count wrong attempts of mixed letter case against one limit.
- Phase 34: done 2026-11-19. The browser suite writes its test images locally instead of downloading them from an outside service (two full runs had failed on dropped connections), and the deep link test waits for the view mode before closing the overlay (it failed alone, also on the last commit's tree). Full run `ci-20261119T103531Z-639887-14684873` succeeded on every stage.

### Third review: findings verified against the code (2026-11-16)

Each finding was checked against the code, the tests and the decision records. Nothing below is edited yet.

| # | Finding | Verdict | Evidence |
|---|---|---|---|
| 1 | Feedback and reply entries of the audit timeline are all drawn as deleted; no labels, no type style | **Real.** The existence lookup answers an empty set for both entity types, and the moderation path writes audit entries for them, so they do reach the timeline | `EntityExistenceService.findExisting` (empty set for `FEEDBACK`, `FEEDBACK_COMMENT`); `FeedbackAccessService` captures an update per moderation action; the renderer's labelled types and `activity-feed.css` list neither type |
| 2 | An administrator sees the settings of another user as editable, save is refused | **Real mismatch; the intended rule is own settings only** | `UserProfileService.saveSettings` says page-size settings are personal and throws for any other actor; the REST side only has `/me/settings`; `SettingsFormModeHandler` gates on `canEditUserAccount` (administrator or self), and its history button restores through the same own-only service |
| 3 | `UserView` and the taxon management views query on construction for every session | **Real, low impact.** The tabs are added only for a privileged caller, so no data is shown, but the queries run for everyone and the pattern differs from the two views that fail closed | `TimelineView` and `ModerationView` check `canView()` first; `UserView.refresh` and `AbstractTaxonManagementView.refresh` do not |
| 4 | `GET /api/users/{id}` answers 200 for a soft-deleted user, `PUT`/`DELETE` answer 404 | **Real for the REST read; the display callers need the deleted users.** The authorization risk does not exist: deleting a user also deletes the user's API keys | `UserService.findById` uses the unfiltered lookup, `UserDeleteService` deletes the keys; the author-name enrichment relies on seeing deleted users |
| 5 | Moderators can edit and delete a provider profile through REST but not in the UI | **Real mismatch; the owner decided (2026-11-16): the UI is right, the service and REST are corrected.** The UI is read-only for a moderator by design (a Playwright scenario pins it and the account-overlay decision describes it). From now on only the owner and an administrator write or delete a provider profile, in every channel. A moderator still reads the profile and its history, and still creates a SUPPORT profile for their own account | `ProviderProfileSaveService` (`requireCanOperate` twice, becomes the account-edit rule `requireCanEditAccount`), the REST and MCP descriptions, the Level 3 matrix, `04-provider-profile-flow.spec.js` |
| 6 | Gallery commit after a snapshot restore | **Partly real.** The claim that pending deletions are dropped is wrong (a deleted thumbnail is removed from the list the restore targets, and the restore marks everything outside it deleted). What is real: with no new upload the old snapshot id is returned without capturing a snapshot, so the recorded id is stale when the user removed items after loading the snapshot; the service path captures one | `AttachmentGallery.commitTempUploads` against `SnapshotRestoreService.restoreGallery` |
| 7a | `TaxonService.update` answers 400 for an unknown id | **Real.** Restore and reads answer 404, no test pins the update case | `IllegalArgumentException("Taxon not found")` |
| 7b | `TaxonCatalogService.softDelete`/`restore` do nothing when the taxon starter is absent | **Real.** The REST rule maps a write to an absent starter to 503, create and update do, these two answer 204; the absence test requires no 503 for the taxon starter at all, so it never caught it | `ifAvailable` against `get()`; `new Starter("taxon", ..., List.of())` |
| 8a | Write endpoints of provider profiles skip the promotion data | **Real, minor:** the response says not promoted for a promoted profile | `getById` calls `enrichWithPromotion`, the four writes do not |
| 8b | The profile creation tool says a location is returned | **Real, wording only:** no endpoint sets a `Location` header, and every sibling tool says none is returned | `ProviderProfileTools` against the other tool descriptions |
| 8c | Contact reveal counts the attempt before looking for the channel, with `recordFailure` | **Intentional** (the method documents counting every attempt, so probing is limited); only the name is odd, `recordAttempt` is the alias made for this use | `ContactRevealService.reveal` and its Javadoc |
| 8d | The REST registration looks the user up by the untrimmed email | **Latent only:** the `@Email` constraint rejects padded input before it gets there; still an asymmetry with the service | `UserApiController.register`, `SignUpDto` |
| 8e | The preview metadata does not match `/providers/42-some-slug` | **Real, latent:** the route accepts and documents the slug, nothing in the app produces such a link yet | `PROVIDER_PATH` against `ProviderProfileDeepLinkView` |
| 8f | Dead code | **Split.** The unused `Consumer` import in `MainView` and the unused `I18nKey` import in five `*QueryConfig` classes are confirmed. The reject chain (`FeedbackAccessService.reject*`, `FeedbackPort.reject*`, service and tests) is called by no UI, REST or MCP path, but it is **recorded on purpose**: the authorization decision says permanent deletion of a flagged entry exists in the service and is not exposed. It stays, no change | greps; the authorization decision of the orchestrator |

### Phases added by this review

- **Phase 6, authorization and fail-closed consistency (findings 2, 3).** Settings form editable only for the user's own settings (`isStrictOwner`), the history restore offered under the same rule (the overlay's `canOperate` flag now follows it instead of being `true`); `canView()` guard in `UserView` and the taxon management views. The account-overlay decision names `canEditUserAccount` for the settings form, so its sentence is corrected in place with a new `Verified` date (the decision itself does not change). Tests: an administrator and a moderator on another user's settings form (fields read-only, no Save, no restore) and the owner on their own, in the existing Playwright account scenario. Finding 5 changes nothing.
- **Phase 7, feedback in the audit timeline (finding 1).** An existence lookup for reviews and replies (a new additive `FeedbackPort` method, wired into `EntityExistenceService`, which is already the allow-listed class with more than two ports), field labels for the feedback snapshots, the two type styles. Tests: existence per type, the renderer marks only a really deleted entry, labels.
- **Phase 8a, provider profile writes become owner and administrator only (finding 5), everything in step.** Code: `ProviderProfileSaveService.save` and `delete` use `requireCanEditAccount` (the rule the UI already uses). Descriptions that state who may call: the REST operations of update, patch, delete (and the restore description if it names roles), the MCP class comment and the update, patch and delete tool descriptions. Tests: in the Level 3 matrix the four moderator write cases (update, patch, restore, delete) become "403 and nothing changed", with new cases for a moderator on their own profile and an administrator on another user's (both succeed); the orchestrator unit test for the save service gets owner, administrator, moderator-on-other. Rules: the sentences in the provider-profile starter and the orchestrator rule files that say an administrator or moderator edits another user's profile. Decision records: the profile-save decision and the account-overlay decision carry the same phrase and are changed in place through `/record-decision` (a content change with its history line for the first, a wording fix for the second), then the index is regenerated. The Postman collections and the flow runner carry no such statement (checked), nothing to change there.
- **Phase 8, REST and MCP alignment (findings 4, 7a, 7b, 8a, 8b, 8d, 8e).** A 404 for an unknown taxon on update; `softDelete`/`restore` of the catalog service fail with the same 503 as create and update, and the absence test lists the taxon writes; the promotion data on every profile write response; the creation tool wording; the trimmed email lookup; the preview path accepts the slug; the REST user read answers 404 for a soft-deleted user (the display callers keep their lookup). Tests: unknown taxon update, the taxon absence operations, a promoted profile after a write, a slugged preview path, a deleted user read.
- **Phase 9, gallery and dead code (findings 6, 8c, 8f).** After a restore without new uploads the gallery captures a snapshot and records its id; the unused imports; `recordAttempt` in the contact reveal. The reject chain stays (recorded decision). Tests: the gallery id after a restore with an extra removal.

Open decision for the owner: only finding 4, whether the REST read of a deleted user answers 404 (recommended, as `PUT` and `DELETE` do) or stays as it is. Findings 5 and 8f were settled by the recorded decisions (no change). The authorization decisions to respect while changing code: authorization is checked at the service boundary and the UI only chooses which controls to show; a REST operation's description must state the rule the orchestrator enforces; the REST API carries no hypermedia, so no `Location` header is added; restore is form population in the UI and an ordinary update in the service.

### Fourth review: findings verified against the code (2026-11-16)

Nothing is committed: the review compared two exported snapshots, this repository's working tree holds all changes of this task uncommitted, so there is no separate HEAD to compare against. Nothing below is edited yet.

| # | Finding | Verdict | Evidence |
|---|---|---|---|
| 1 | The account view of a provider profile loads the taxon assignments twice | **Real, and a regression of phase 5.** The enriched lookup (`ProviderProfileSaveService.findByActorId`) already loads them, and the view now loads them again for the chips | `enrichWithCategoryAndCity` calls `getForEntity`; the view needs no enriched name any more, only the profile's id, kind, text, dates and version |
| 2 | An empty batch to `uploadAll` could record a snapshot and a history entry | **By design.** The project rule is that a method trusts its input and the caller skips the call for an empty collection; the only caller rejects an empty list with a 400, and the REST matrix pins the missing-part case. No guard is added to the service, the contract goes into its Javadoc. The requested tests for one file, three files and a failing second file mostly exist at the REST level (one history entry, three names, rollback with the warning); an exact single-file case and the empty-list controller branch are missing | `AdvertisementMediaApiController` (`files.isEmpty()`), `AdvertisementMediaScenarioTest`, `AdvertisementMediaMatrixScenarioTest` |
| 3 | The new `ListChange` might leak into the API | **Confirmed safe.** Both places that expose a change list (the history of every resource and the global timeline) go through `plainChanges`, the schema declares only the field and media variants, nothing else (MCP included) reads the entries. The shape is unchanged; the one visible difference is the value of a category or city field, which no longer carries the strikethrough markup. Test coverage is thin: one case | `AuditApiController`, `ActivityHistorySupport` |
| 4 | Stored XSS: other display paths | **Confirmed closed.** No `innerHTML` is left in the audit and history components, the usernames, taxon names and file names all reach the page through the three entry types already tested. Missing test cases: quotes with an attribute, plain text with `<`, `>` and `&`, a value over the truncation limit, a rich-text field through the renderer | `AuditChangeFormatterXssTest`, `AuditTimelineRowRenderer` |
| 5 | Taxon restore under concurrency | **No defect.** The conditional update is in place. Missing tests: the version grows once, an audit entry only for the successful restore, and a deterministic two-session restore on the real database | `TaxonRepository.restore`, `TaxonServiceTest` has no audit port |
| 6 | `expandWithChanges` re-scans the list | **No practical problem.** A snapshot has about five fields and a change list about as many, so the scan is a few dozen comparisons; no field can have two entries (the diff gives one, the enrichment adds one only when none exists), so first-match and last-match agree. The code stays as it is. The other listed side changes already have green tests | `AuditableSnapshot.expandWithChanges` |

### Phase 10, review hardening (findings 1, 2, 3, 4, 5)

- **Finding 1, the one code fix:** the account view reads the plain profile through `ProviderProfileReadService.findByActorId` (it keeps its own single taxon lookup for the chips); the edit form keeps the enriched call. Test: the lookup runs once and the chips still show deleted taxons and a profile without assignments.
- **Finding 2:** a one-line contract on `uploadAll`, a controller test for an empty list, an exact single-file case (one more history entry). No guard in the service.
- **Finding 3:** parameterized `plain()` cases (item added, item removed, list changed, an already deleted taxon, both sides empty) and a REST history scenario of an advertisement whose category was deleted, asserting plain names without markup.
- **Finding 4:** more cases in the parameterized XSS test (quote and attribute payload, `<`, `>`, `&` shown literally, a value over the truncation limit, the file name as the previous value) and a renderer test that a rich-text field becomes plain text with no element created; the Playwright step already in the plan covers the real browser.
- **Finding 5:** the version assertion in the repository test, an audit-only-on-success service test with a recording audit port, and a deterministic concurrent restore on the real database (a second session blocked on the row lock of the first, which then commits).

### Phase 11, review findings of the third batch (verified against code and decisions)

- **Real, planned:** (a) revoking an API key becomes one conditional update whose row count decides the outcome: `ApiKeyRepository.revoke` returns the changed rows, `ApiKeyService.revoke` throws `NoSuchElementException` for an unknown or foreign key and `ApiKeyAlreadyRevokedException` for a revoked one, and logs success only for one changed row; a deterministic concurrent test proves one success and one conflict. (b) the `@DependsOn("userLiquibase")` of the advertisement and provider profile starters is removed (no foreign key to the user table exists in their changelogs; it couples starters); `OptionalStarterAbsenceTest` proves both start without the user starter.
- **Noted, not done:** `touchLastUsed` writes on every authenticated request; a possible later change writes it at most every few minutes in one conditional SQL update (the UI would then show the last use with that precision).
- **Rejected after checking:** component scan in autoconfigurations (the pattern of every module), the repository suppression of the duplicate-literal warning (a documented decision of the inline SQL pattern), entity-to-DTO method (`Attachment.toDto` precedent), soft delete without `updated_at` (every starter), array parameters (the repo-wide convention), `findOwnerIds` ignoring deleted rows (needed so a purge sees every reference), manual Liquibase beans (one changelog per starter), the exception location (the REST and UI modules cannot import a starter), `delete` already transactional, unnamed lambda parameter valid on Java 25, the filter of revoked keys in Java (a few rows per user), hard delete of keys (removed with the account).

### Fifth review: findings verified against the code (2026-11-17)

| # | Finding | Verdict | Evidence |
|---|---|---|---|
| 1 | `UserView.refresh()` with lost rights keeps the old rows in the grid | **Real, low impact.** The guard empties the internal list and the page count but never calls `grid.setItems`, nor hides the refresh button or resets the known total; the sibling guards of the timeline and the taxon screens clear what they show; my test only proved that no query runs | `UserView.refresh`, `TimelineView.refresh`, `AbstractTaxonManagementView.refresh`, `UserViewTest` |
| 2 | New abstract methods on `FeedbackPort` and `UserPort` change a public contract | **No change needed.** Both ports have exactly one implementor, each in a starter of this repository that ships and versions with the platform kernel; no external implementor exists. A default `findActiveById` over `findById` would be wrong (it returns deleted users), so none is added | `FeedbackPortImpl`, `UserPortImpl`; no other `implements` in the repository |
| 3 | A concurrent API key revoke test is needed | **Already covered.** Two concurrent revokes (one success, one `ApiKeyAlreadyRevokedException`), a foreign key, an unknown key and an already revoked key each have a test | `ApiKeyServiceTest` |
| 4 | Gallery restore needs five scenarios | **Mostly covered.** Without new files, with new files, an emptied gallery and no restore have tests; missing: the removal after loading a snapshot (the restore targets exactly the remaining URLs) and two restores in a row, each recording its own fresh id | `AttachmentGalleryTest` |
| 5 | Section on added complexity | **Nothing to do.** The five-port existence router, the read service for the account view, `findActiveById`, the removed gallery field and the atomic revoke were already recorded as deliberate | tasks above |

### Phase 12, review hardening (finding 1 and the missing cases of finding 4)

- `UserView.refresh()`: the guard also clears the grid (`grid.setItems(List.of())`), the known total, the refresh button and the page count, like the sibling guards.
- Tests: `UserViewTest` pre-fills the grid and proves it is emptied after rights are lost (a real `Grid` set into the view); `AttachmentGalleryTest` gets the removal after loading (the restore call carries exactly the remaining URLs, checked by a captor) and two restores in a row (each returns its own latest id).

### Sixth review: findings verified against the code (2026-11-17)

| # | Finding | Verdict | Evidence |
|---|---|---|---|
| 1 | The JSON-LD of a page can close its script element | **Real, a stored XSS on a public page.** The preview listener writes the serialized map into a script element as raw data; the serializer does not escape `<` or `/`, so an advertisement title or a user name holding a closing script tag ends the element and the rest is parsed as markup. The page is served to browsers, not only to crawlers | `OgMetaRequestListener.appendJsonLdScript` (`new DataNode(json)`), `JSON = new ObjectMapper()` |
| 2 | Two Jackson generations in one project | **Intentional, no change.** The audit snapshot subtypes and the preview listener use the older packages, the kernel and the MCP module the newer; recorded and working; unifying is a separate migration | audit decision on subtype registration |
| 3 | `FailureRateLimiter.checkAllowed` creates a counter for every key it only checks | **Real, low.** A pure check allocates a cache entry; many distinct keys can push entries of real offenders out of the bounded cache. The in-memory limiter per instance is the recorded design for one container (noted, not changed) | `FailureRateLimiter.checkAllowed` |
| 4 | ETag and locale differ between the read and write endpoints of advertisements and provider profiles | **Minor, not changed.** The write responses carry the new `version` in the body, so no extra read is needed; the write endpoints have no `locale` parameter and answer in the default language. An `ETag` header on those responses would be additive and is left to the owner | `AdvertisementApiController`, `ProviderProfileApiController`, `UserApiController` |
| 5 | `softDelete` of advertisements and taxa has no `deleted_at IS NULL` | **Real, low, an asymmetry.** The version check already refuses a stale second delete, the user repository states the condition, these two do not; a repeated delete with the current version would overwrite the first deleter | `AdvertisementRepository.softDelete`, `TaxonRepository.softDelete`, `UserRepository` |
| 6 | The activity window of 100 rows gives the oldest row no previous snapshot | **Intentional.** The bounded window and the same-type previous snapshot are the recorded design; the privacy effect (a plain user's diff skips moderator edits) is wanted | audit decisions on the bounded window and the in-memory previous snapshot |
| 7 | The category and city lists of the filters are loaded once per session | **Real, low.** A category created in the same session shows in the edit form but not in the filter until the page reloads; a fix would reload the two lists when the tab is selected; left to the owner | `AdvertisementQueryBlock`, `ProviderProfileQueryBlock` |

### Phase 13, JSON-LD escaping (finding 1)

- `OgMetaRequestListener.appendJsonLdScript` writes the JSON with every `<` as the escape `\u003c` (a valid JSON escape, so a closing script tag or a comment opener can never appear in the data).
- Tests: parameterized `OgMetaRequestListenerTest` cases for an advertisement title and a profile actor name holding a closing script tag plus markup; the rendered head holds exactly one script element, the parsed JSON-LD still equals the original text.

### Phase 14, the limiter check allocates nothing (finding 3)

- `FailureRateLimiter.checkAllowed` reads the counter with `getIfPresent`; no entry is created by a check.
- Tests (`integration-tests`, level 1, core): after many checks of distinct keys the cache holds no entry; a key at the limit is refused, a key below it is allowed, an unknown key is allowed.

### Phase 15, soft delete states its own condition (finding 5)

- `AdvertisementRepository.softDelete` and `TaxonRepository.softDelete` add `AND deleted_at IS NULL`; zero changed rows still throws `StaleWriteException`.
- Tests: repository cases for both: a repeated delete with the current version changes nothing and keeps the first deleter.

### Seventh review: findings verified against the code (2026-11-17)

| # | Finding | Verdict | Evidence |
|---|---|---|---|
| 1 | The MCP tools approving and confirming a reply name the wrong id | **Real.** The moderation queue lists a reply with its own id, the REST endpoints look that id up as the reply, the two tool descriptions and parameters say "review id" | `FeedbackRepository` queue select (`fc.id`), `ModerationApiController`, `ModerationTools` |
| 2 | The advertisement form forgets a changed gallery when a field changes | **Real.** The gallery enables Save, every field recomputes it from the binder alone, and `hasChanges()` looks only at the binder, so a gallery-only change closes without the unsaved-changes question | `AdvertisementFormOverlayModeHandler`, `AbstractFormOverlayModeHandler.hasChanges` |
| 3 | The filter and the sort overwrite each other's Apply highlight | **Real.** Each processor passes only its own state; the combined test exists only in `QueryBlock` | `FilterProcessor`, `SortProcessor`, `QueryBlock` |
| 4 | The author search of the moderation queue misses deleted users | **Real, low.** The search pages through active users only, the filter has no way to include deleted ones, their reviews stay | `FeedbackService.resolveAllMatchingAuthorIds`, `UserRepository.findByFilter` |
| 5 | An unknown category or city id answers 500; a missing `If-Match` answers outside the error format | **Real.** The assignment table has a foreign key, nothing checks the ids, the violation is not handled; a missing required header has no handler | `TaxonAssignmentService.replaceAssignments`, `ApiExceptionHandler` |
| 6 | The timeline query numbers every row of the audit table before it filters and pages | **Real, performance at scale; deferred.** The window functions run over all rows, a fix computes them for the page only and rewrites the query and the version semantics | `AuditLogRepository.findTimeline` |
| 7a | Approving a hidden entry leaves its moderation reason in the database | **Real, small.** The status goes back to new, the audit records no reason, the row keeps the old one | `FeedbackRepository.transitionModerationStatus` |
| 7b | The default response language of the write endpoints | **Already recorded** (observed, not planned) | |
| 7c | The reply panel checks the profile owner, the service the reply author | **No change.** A profile never changes owner, so both are the same person | `FeedbackReplyPanel`, `FeedbackCommentWriteService` |

### Phases 16 to 21, hardening from the seventh review

- **Phase 16 (finding 1):** the two tool descriptions and the two parameter descriptions say the reply's own id as listed by the moderation queue.
- **Phase 17 (finding 2):** the form handler keeps a gallery-changed flag; `hasChanges()` is the binder or the flag; every field listener and the gallery listener use it; the flag is cleared on save and discard. Tests: a gallery change followed by a field change and revert keeps Save enabled and `hasChanges()` true.
- **Phase 18 (finding 3):** the filter and sort processors report through one shared dirty test (filter changed or sort changed). Tests: a changed filter plus a sort toggled back keeps Apply highlighted.
- **Phase 19 (finding 5):** `replaceAssignments` refuses an unknown taxon id with `IllegalArgumentException` (400); `ApiExceptionHandler` answers a missing required header with a 400 in the error format. Tests: REST cases for an unknown category and city on create and update of an advertisement and a provider profile, and for a missing `If-Match`.
- **Phase 20 (finding 4):** an additive `UserPort` lookup of user ids by name including deleted users, used by the author search. Tests: a deleted author is found by name.
- **Phase 21 (finding 7a):** `transitionModerationStatus` clears the reason when the new status is NEW. Tests: approve clears it, confirm keeps it.

### Eighth review: findings verified against the code (2026-11-17)

| # | Finding | Verdict | Evidence |
|---|---|---|---|
| 1 | The REST description of the advertisement restore says the gallery is left unchanged | **Real, a description that contradicts the rule.** The restore returns the gallery to the recorded gallery and leaves it unchanged only when the snapshot recorded none | `AdvertisementApiController` restore description, `SnapshotRestoreService.restoreGallery` |
| 2 | The history tools say an unknown id answers an error, the REST history answers an empty list | **Real mismatch; the description is corrected, not the behaviour.** The history of a deleted entity must stay readable, so an existence check would remove that; the four tool descriptions state the empty list | `ActivityHistorySupport.history`, the four `get*History` tools |
| 3 | The deep link address is overwritten right after the overlay opens | **Plausible, unproven.** The overlay pushes `/ads/{id}` and the next call replaces the history entry with an empty address; the deep link test asserts the address only after a card click, never after direct navigation. To be proven by a browser assertion first | `MainView.init`, the deep link test of the advertisement spec |
| 4 | A required text that sanitizes to nothing is stored as empty | **Real.** The not-blank rule runs on the raw value, the sanitizer then removes every tag and the empty result is saved without an error | `AdvertisementService`, `FeedbackService` (review and reply), `HtmlSanitizer.sanitize` |
| 5 | The multi-select style is missing for the advertisement filter | **Real, small.** The rules for the input part and its focus state exist for the other four filter blocks, not for `.advertisement-query-block`, which has two multi-select fields | `advertisement-query-block.css`, `AdvertisementQueryBlock` |
| 6 | The paging minimum is declared on one controller; the aggregate of an unknown profile answers 200 | **Split.** A negative page already answers 400 through the page request (no change). The aggregate of an unknown profile answers 200 with zeros while the list answers 404: real | `AuditApiController`, `FeedbackApiController` |
| 7a | The account view shows the provider kind as the raw enum name | **Real, small.** The two catalog views show the localized name | `ProviderProfileViewModeHandler.buildProfileCard`, `I18nKey.forProviderKind` |
| 7b | The type sort of the moderation queue has a redundant tiebreaker | **Cosmetic, no change.** The statement is correct and stable; the duplicate clause is harmless | `FeedbackRepository` sort fields |
| 7c | An empty submit of a review, reply or report does nothing visible | **Real, small.** The submit returns silently with no invalid state on the field | `FeedbackPanel`, `FeedbackReplyPanel`, `ReportReasonDialog` |
| 7d | Leftover settings: a JPA mode and a Vaadin scan package of a module without Vaadin classes | **Real, trivial.** Neither is used; the starters hold no UI code | `application.yml` |
| 7e | The SQL default of the user settings holds the first four fields only | **No change.** The insert path and the builder defaults supply the rest; an applied changeset is not edited and a new one for no runtime effect is not worth it | user changelog |

### Phases 22 to 26, hardening from the eighth review

- **Phase 22 (findings 1, 2):** the restore description states that the gallery returns to the recorded gallery when the snapshot has one; the four history tool descriptions say an unknown id answers an empty list.
- **Phase 23 (finding 4):** one sanitizer entry point for a required text refuses a result with no visible text (a 400 with a clear message); the advertisement description, the review text and the reply text use it. Tests: parameterized cases (a script only, an empty paragraph, plain text, a text with markup that keeps visible words) for each of the three.
- **Phase 24 (findings 5, 7a, 7c, 7d):** the two missing CSS selectors; the localized kind in the account view (the Playwright text assertions follow); an empty review, reply or report submit marks the field invalid and clears the mark on the next input; the two unused settings are removed from `application.yml`.
- **Phase 25 (finding 6):** the feedback aggregate of an unknown provider profile answers 404 like the list; a REST test.
- **Phase 26 (finding 3):** first a Playwright assertion that the address is `/ads/{id}` and `/providers/{id}` after a direct visit; the call that overwrites it is changed only if the assertion fails.

### Ninth review: points to verify, checked against the code (2026-11-17)

| # | Point | Verdict | Evidence |
|---|---|---|---|
| 1 | Gallery change, cancel, successful and failed save of the advertisement form | **Tests complete now.** Gallery change, successful save, failed save and the discard of a create form each have a case | `AdvertisementFormOverlayModeHandlerChangesTest` |
| 2 | The taxon existence check accepts a soft-deleted taxon | **A conscious rule, now stated and pinned.** The check refuses an id with no row; a soft-deleted taxon still exists and a snapshot restore may assign it again, so refusing it would break restores. The rule has a one-line statement and a repository test | `TaxonAssignmentService`, `TaxonRepositoryTest` |
| 3 | The moderation reason is cleared for the review and for the reply | **Pinned.** Both paths use the same transition on the shared content row; a service test now covers the review and the reply | `FeedbackServiceTest`, `FeedbackRepositoryTest` |
| 4 | A check and a record of the limiter are not one atomic step | **Known design, no change.** Failures are counted only after the real attempt, so a burst of parallel requests can pass the check together and exceed the limit by the burst size; the limiter is best effort per instance. An atomic reservation would be needed for a hard quota | `FailureRateLimiter`, `ContactRevealService` |
| 5 | The new `UserPort` method for external implementors | **No change.** The one implementor lives in this repository and ships with the kernel; answered in the fifth review | `UserPortImpl` |

### Tenth review: findings and points verified against the code (2026-11-18)

| # | Point | Verdict | Evidence |
|---|---|---|---|
| 1 | The settings form keeps a stale version after a save, so a second save without closing the overlay fails with a stale write | **Real defect.** The repository stores version + 1 and updates only `WHERE version = expected`; the form binder re-reads the unchanged dto, and the name form (unlike this one) refreshes the version after the save; the overlay keeps the Settings tab open after a save | `SettingsFormModeHandler.save`, `AccountNameFormModeHandler.save`, `OverlayFormBinder.save`, `UserPreferencesRepository.saveSettings` |
| 2 | The API key filter is a Spring component and therefore also joins the global servlet chain | **Real, low severity.** It is the only one of the three REST filters created by Spring; no registration override exists; on a non-API route it is a no-op when the request is already authenticated (anonymous counts), so the effect is a needless lookup, not a bypass | `ApiKeyAuthenticationFilter`, `ApiSecurityConfig` |
| 3 | The timeline query numbers the whole audit table before filtering | **Known, already analysed in the sixth and seventh reviews; no change here.** Moving it to the deferred oversized findings needs an explicit instruction | `AuditLogRepository.findTimeline` |
| 4 | A file whose detected type differs from the declared type is accepted and stored under the declared type | **Real defect.** Both types are checked only against the whitelist, never against each other, and the error text says they must match | `AttachmentContentTypeValidator.validate`, `AttachmentService.store` |
| 5 | `AdvertisementService.delete` has no `@Transactional` | **Not a defect.** It is one update statement; the surrounding unit is opened by the port and the save service | `AdvertisementRepository.softDelete` |
| 6 | A PATCH with a bad body answers 400 before the access check answers 403 | **No change.** The merge needs the current record, which is public through GET, so nothing leaks; the access rule stays at the service boundary | `AdvertisementApiController`, `ProviderProfileApiController` |
| 7 | The removed history call of the main view may break relative resource URLs (uploads) after a deep link | **Not proven, not covered.** The browser assertion showed that call turned `/providers/{id}` into `/`; the full browser run passes with normal uploads; an upload after opening a deep link has no test | `MainView`, `BrowserHistoryUtil` |
| 8 | The two removed `application.yml` settings | **Verified dead.** No module has JPA or Hibernate on its classpath and no Vaadin class exists in the attachment starter; the app starts and the whole browser run passes without them | every `pom.xml`, `attachment-spring-boot-starter/src/main` |
| 9 | Test points: aggregate of an unknown or soft-deleted profile, sanitizer cases, text area cases | **Mostly covered.** Unknown id is covered; provider profiles are deleted for good, so a soft-deleted case does not exist; the six sanitizer cases are parameterized; the text area lacks the case "a second empty submit flags again" | `FeedbackApiControllerTest`, `HtmlSanitizerTest`, `UiTextAreaTest`, `ProviderProfileDeleteTransactionTest` |

### Phase 28, hardening from the tenth review (findings 1, 2, 4, 7, 9)

Plan (written before approval, nothing executed):

1. Settings save: after `saveSettings`, reload the settings and set the dto version from them (the same shape as the name form); unit test: two saves in a row both succeed, the second with the version of the first.
2. API key filter: stop Spring from registering it globally by creating it in the security configuration like the two other filters (the filter keeps its own class, loses `@Component`); the test support and the filter test follow; a test that a bearer header on a non-API route leaves the security context untouched.
3. Attachment content type: the stored type is the detected one and the declared type must only be on the whitelist (no valid file is rejected because a browser labels it differently, and no wrong label is stored); the error text states what is checked; tests for matching, differing-but-allowed and not-allowed detected types. Alternative: refuse any difference (stricter, rejects mislabelled valid files).
4. Browser: in the deep link test of the advertisement spec, after the overlay opens, open edit and upload an image; fix the base address sync only if this fails.
5. Text area test: a second empty submit flags the field again.

### Eleventh review: findings verified against the code (2026-11-18)

| # | Point | Verdict | Evidence |
|---|---|---|---|
| 1 | A taxon created in the overlay stays open in CREATE mode, so a second Save creates a duplicate | **Real defect.** The advertisement overlay closes to the list after a create; the taxon overlay only refreshes the list and the form keeps `Mode.CREATE`, whose save always calls `create` | `AbstractTaxonOverlay.proceed`, `AbstractTaxonFormOverlayModeHandler.save`, `AdvertisementOverlay.proceed` |
| 2 | `ModerationView` has no `@PreDestroy`, so its pagination bar stays registered in the singleton | **Real defect.** The four sibling views unregister on destroy; this one registers in `@PostConstruct` for every session, and the detach listener never fires for a session without rights because the view is never attached | `ModerationView`, `MainView`, `SettingsPaginationService.register` |
| 3 | The upload stream is not closed when the storage upload throws | **Real, low severity.** The close sits after the upload call without `finally` | `AttachmentService.store`, `uploadTemp` |
| 4 | The owner of a SUPPORT profile cannot save any change | **Real defect.** The form lists SUPPORT as the current, disabled choice and sends it back; the service refuses `kind=SUPPORT` for a non-privileged actor without looking at the stored kind | `ProviderProfileFormOverlayModeHandler.activate`, `ProviderProfileService.save` |
| 5 | An empty `entity-actions-column` block is added to a reply for an anonymous reader | **Real, cosmetic.** The block is always added, even when it has no button | `FeedbackReplyPanel.buildReplyNode` |
| 6 | Write endpoints return no `ETag` and answer in the default language | **Already recorded** in "Observed, not planned"; additive, no change here | `AdvertisementApiController`, `ProviderProfileApiController` |
| 7 | The moderation queue accepts any status filter through REST | **No change.** Only administrators and moderators reach it, the description states the default, and the same people can read those entries elsewhere | `ModerationApiController`, `FeedbackRepository.findModerationQueue` |
| 8 | The queue query does not project the entity type | **No change.** Speculative until a second reviewed entity type exists | `FeedbackRepository.MODERATION_QUEUE_CTE` |
| 9 | A blank `?title=%20` becomes a `% %` pattern in REST filters | **Not changed.** Harmless result (matches text with a space); a trim at the bind point would be additive | `SqlCondition.like` |
| 10 | The MCP base URL defaults to port 8080 | **No change.** Documented and overridable; the deployment sets the same port | `McpProperties`, `marketplace-mcp/README.md` |
| 11 | The share button uses the about text as title; an unparsable id filter is silently dropped | **No change.** Both are display and input details with no wrong result: an invalid id field is marked invalid on the client | `ProviderProfileCardView`, `UserFilterMeta.ID_MIN` |

### Phase 29, hardening from the eleventh review (findings 1 to 5)

Plan (approved 2026-11-18 by the instruction to fix new phases):

1. Taxon overlay: after a create, refresh the list and close to the list, like the advertisement overlay; unit test through the overlay that a create leaves no open CREATE form.
2. `ModerationView`: a `@PreDestroy` that unregisters the pagination bar, like the sibling views.
3. `AttachmentService`: close the stream in `finally` in `store` and `uploadTemp`; unit tests that the stream is closed when the storage upload throws.
4. `ProviderProfileService.save`: SUPPORT stays allowed for a non-privileged actor only when the stored profile is already SUPPORT; unit tests for owner with stored SUPPORT (allowed), owner switching a non-SUPPORT profile to SUPPORT (refused), create with SUPPORT (refused).
5. `FeedbackReplyPanel`: add the actions block only when it has a button.

### Twelfth review: findings verified against the code (2026-11-18)

| # | Point | Verdict | Evidence |
|---|---|---|---|
| 1 | Confirming a violation writes an audit snapshot with a null reason, although the stored reason stays | **Real defect.** The status change keeps the reason for every target except NEW, while the audit snapshot of the confirm methods passes null; the reject methods read the stored reason first, and the flag methods pass it | `FeedbackAccessService.confirmFeedbackViolation`, `confirmCommentViolation`, `FeedbackRepository.transitionModerationStatus` |
| 2 | The Telegram field placeholder is `@username`, the validation refuses an `@` | **Real, small.** The pattern is `^[A-Za-z0-9_]{5,32}$` | `ProviderProfileFormOverlayModeHandler.activate`, `ContactInfoDto.TELEGRAM_PATTERN` |
| 3 | The timeline actor field registers the action block directly, so the apply highlight ignores a changed sort | **Real, small.** Every other row goes through the shared row method whose handler checks the filter and the sort together | `TimelineQueryBlock`, `QueryBlock.filterRow`, `QueryBlock.dirtyHandler` |
| 4 | The edit forms of a review and a reply show the stored HTML in a plain text area | **Real defect, wider than described.** The sanitizer escapes `'`, `&` and `<` even for text typed in the UI, and the form puts the stored markup back into the field, so an apostrophe shows as `&#39;` on edit and grows on every further save; the panels compare the field with the stored markup for the unchanged check too | `FeedbackPanel` (edit field and unchanged check), `FeedbackReplyPanel.buildComposer`, `HtmlSanitizer`, `HtmlExcerptUtil.plainText` |
| 5 | `@Min(0)` on the timeline page is not handled by the API error handler | **Real, small.** The handler has no case for the method validation exception; the other list endpoints get their 400 from the page request in their services, the timeline path does not, so the minimum must stay and the handler needs the case; the old test checked only the status | `AuditApiController.timeline`, `ApiExceptionHandler`, `AuditTimelineMatrixScenarioTest` |
| 6 | The queue query carries no entity type | **Already decided** in the eleventh review: no change | `FeedbackRepository.MODERATION_QUEUE_CTE` |
| 7 | Six feedback port methods have no production caller (hidden and confirmed lists, reject) | **True, larger than a fix.** Only tests call them, and rejecting is a feature (delete a flagged entry) that no screen offers; removing or exposing it is a product decision; a candidate for the deferred oversized findings | `FeedbackPort`, `FeedbackService`, `FeedbackAccessService` |
| 8 | A promoted-first order overrides a requested sort | **Deliberate.** The pinned rows are placed first by design and the filter's `promoted` field is documented as ignored; the sort icon states nothing about the grouping | `ProviderProfileRepository.buildOrderBy` |
| 9 | ETag and locale on write endpoints | **Already recorded** in "Observed, not planned" | |
| 10 | The cleanup clears advertisement references before checking what is still referenced | **Not a defect.** The order is required: references held only by advertisements must be cleared first, or such a user would always count as referenced | `UserCleanupService.cleanup` |

### Phase 30, hardening from the twelfth review (findings 1 to 5)

Plan (approved 2026-11-18, executed):

1. Confirm violation: read the stored entry first and put its reason into the audit snapshot, in the same transaction, for the review and the reply; level 2 test that the captured snapshot carries the reason.
2. Telegram placeholder: `username` instead of `@username`.
3. Timeline actor row: create it through the shared row method of the base class so the highlight covers the sort too; unit test that a changed sort keeps the apply highlight after the actor is chosen and cleared.
4. Edit forms of a review and a reply: the field holds the visible text of the stored markup (`HtmlExcerptUtil.plainText`), and the unchanged check compares the same; unit test or browser step that an apostrophe stays an apostrophe after an edit and a save, and that a second save does not change the stored text.
5. Timeline page: keep `@Min(0)` and add a case for the method validation exception to the API error handler, so the standard error body answers; the matrix test also asserts the error body. (First attempt removed the minimum; the timeline query has no page request check of its own, so a negative page reached SQL and the level 3 test failed: corrected.)
6. The oversized finding 7 is proposed for the standing deferred-findings bucket, written only on explicit instruction.

### Thirteenth review: findings verified against the code (2026-11-18)

| # | Point | Verdict | Evidence |
|---|---|---|---|
| 1 | The user delete is not one transaction | **Real defect.** Advertisements and the provider profile are deleted in their own transactions, then the keys and the account; a stale profile version after the advertisements are gone leaves a live user without advertisements | `UserDeleteService.delete`, `AdvertisementSaveService.delete`, `ProviderProfileSaveService.delete` (both use `TransactionTemplate`) |
| 2 | The timeline runs the window functions over the whole audit log | **Real, larger than a fix.** A filter on actor or date cannot move into the window without changing the version and the previous snapshot; moved to its own collection task, improvement-266 | `AuditLogRepository.findTimeline`, `NUMBERED_SELECT` |
| 3 | A delete of an unknown id answers 412, not 404 | **Deliberate, no change.** A delete carries `If-Match`; for a missing or already deleted resource a failed precondition is the correct answer, and the matrix tests pin it for advertisements, profiles and taxa | `AdvertisementMatrixScenarioTest.unknownAd_onDelete_isPreconditionFailed`, `ProviderProfileMatrixScenarioTest.unknownProfile_onDelete_isPreconditionFailed`, `TaxonMatrixScenarioTest.unknownTaxon_onDelete_isPreconditionFailed` |
| 4 | No ETag on the other write responses | **Already recorded** in "Observed, not planned" | |
| 5 | The Vaadin login limiter key is not normalized | **Real, small.** The REST filter trims and lower-cases the email for its key, the UI login does not, so letter case or spaces give separate counters and widen the attempts allowed | `AuthService.login`, `BasicLoginRateLimitFilter` |
| 6 | The account name edit leaves the session's user stale | **No visible effect, not changed (corrected during phase 31).** The principal does hold the old name until the next sign-in, but nothing shows or uses it: the header shows the email, the account card reads the name from the database, and authorization uses the id and the role (a user cannot change their own role) | `AccountNameFormModeHandler.save`, `HeaderBar.initUserInfoRow`, `AccountNameViewModeHandler.activate` |
| 7 | The reply panel checks the profile owner, the backend checks the comment author | **No behaviour difference.** Only the profile owner can write a reply, so the two are the same person; a cosmetic change only | `FeedbackReplyPanel.buildReplyNode`, `FeedbackCommentWriteService.requireOwner` |

| 8 | A taxon save reads the entity twice | **Real, small.** The form handler refetches the saved taxon after the save and keeps it in its parameters, then the overlay's `proceed` fetches the same taxon again by id, for create and for edit alike | `AbstractTaxonFormOverlayModeHandler.save`, `AbstractTaxonOverlay.proceed` |
| 9 | The confirm methods read the entity after the status change; read it before | **No gain.** Either order is one read, so no query is saved; the reason stays stored for every confirmed target, so both orders give the same snapshot. The reject methods read first, which is only a matter of symmetry | `FeedbackAccessService.confirmFeedbackViolation`, `rejectFeedback` |
| 10 | Coverage of the seven listed flows | **Six covered, one gap.** Covered: stream closed on a failed upload (`AttachmentServiceTest`), owner of a SUPPORT profile and the refusal for others (`ProviderProfileServiceTest`, matrix test), edit of a review and reply with an apostrophe (`04-provider-profile-flow`), repeated settings save (`06-seed-filter-sort-pagination`), taxon create then second save (`03-marketplace-promotion-flow`), audit snapshot with the stored reason (`FeedbackAccessServiceTest`). Gap: every upload test declares `image/jpeg` for JPEG bytes, so nothing proves that a wrong declared type is stored under the detected one | `AttachmentService.store`, `AttachmentServiceTest` |

### Phase 31, hardening from the thirteenth review (findings 1, 5, 8, 10)

Plan (approved 2026-11-18, executed; targeted tests green, the transaction test fails when the transaction is removed):

1. User delete: run the whole cascade (advertisements, provider profile, API keys, account) in one `TransactionTemplate`, like the two save services; the inner transactions join it. Level 2 test next to the provider profile delete test: a stale profile version makes the delete fail and the user, its advertisements and its keys are all still there.
2. Login limiter key of the UI: build it from the trimmed, lower-cased email, as the REST filter does; unit test in `AuthServiceTest` that two spellings of one email share a counter.
3. Account name: dropped (see finding 6): a refresh would add code with no visible effect.
4. Taxon save: the form handler already holds the refetched entity, so it exposes it (replacing the saved-id getter) and the overlay's `proceed` uses it for create and edit instead of a second `findById`; a missing entity keeps the current fallback. The existing browser steps (create then second save, edit) cover the behaviour; no new layer.
5. Upload type: unit test in `AttachmentServiceTest` that a file declared as one allowed type (`image/png`) whose bytes are a JPEG is uploaded and saved under the detected `image/jpeg`.

### Fourteenth review: findings verified against the code (2026-11-18)

| # | Point | Verdict | Evidence |
|---|---|---|---|
| 1 | Email is case-sensitive at registration and sign-in | **Real defect.** Registration stores the email trimmed only, the column has a plain unique constraint and the lookup is an exact comparison, so two spellings make two accounts and a user cannot sign in with another letter case | `UserService.register`, `UserRepository.findByEmail`, user schema changelog |
| 2 | The REST upload opens every file stream before the checks run | **Real, small.** The controller opens all streams in a loop, then `uploadAll` checks rights, the item limit and the content; a failed check leaves the streams of the files not reached open | `AdvertisementMediaApiController.upload` |
| 3 | Sort by a text or enum column has no id tiebreaker | **Real, small.** Advertisement title and description, and user name, email and role have no tiebreaker (only the date columns have), and no default sort claims the id, so equal values may change places between pages; the provider profile list adds the id | `AdvertisementRepository.SORT_FIELDS`, `UserRepository.SORT_FIELDS`, `OrderByBuilder.build` |
| 4 | The timeline's "Show more" is visible for every long value | **Real, cosmetic.** The script reveals the toggle only when the text is cut, so it must start hidden; the history overlay's style hides it, the timeline's style shows it | `activity-feed.css`, `entity-activity.css`, `AuditChangeFormatter.addValueSection` |
| 5 | The end of a day filter uses `LocalTime.MAX` | **To prove first.** Nanoseconds beyond the database's microsecond precision may round to the next midnight; a level 1 test with a row exactly at the next midnight decides | `QueryDateTimeField.generateModelValue` |
| 6 | Editing a multi-line review or reply joins the lines | **Real, caused by phase 30.** The visible-text conversion collapses every line break; the view shows the stored text as HTML, where line breaks are collapsed too, so a multi-line text never shows its lines | `HtmlExcerptUtil.plainText`, `FeedbackPanel`, `FeedbackReplyPanel` |
| 7 | The contact channel lists answer 200 with no channels for an unknown id | **Real, small.** The advertisement and profile reads answer 404; the reveal path already does | `ContactApiController`, `ContactRevealService.availableChannels` |
| 8 | A null file field in the MCP upload tool raises a null pointer | **Real, small.** Only invalid base64 is handled | `AdvertisementMediaTools.uploadAdvertisementMedia` |
| 9 | Committing temp uploads deletes each temp file at once, so a later failure loses them | **True, larger than a fix.** Needs a copy-then-delete storage contract; moved to improvement-266 | `AttachmentService.commitTempUploadsQuiet`, `S3StorageService.move` |
| 10 | A taxon request with `en-US` is refused | **Correct behaviour.** The service demands the configured languages and answers 400 naming the missing one | `TaxonService.validateTranslations` |
| 11 | `TimeZoneUtil.getClientTimeZoneId` outside a Vaadin session | **No change.** Every caller is UI code | |
| 12 | The pagination binding may register one bar twice; the gallery may keep a removed temp file in the upload count | **Not verified.** No second `configure` of one panel was found; the gallery claim needs a browser | `FeedbackPanel.configure`, `AttachmentGallery` |
| 13 | `FeedbackPanel.authorNamesById` is a field used by one build pass; `AdvertisementFormOverlayModeHandler.savedId` is a field used in one method | **Real, small.** The saved advertisement dto is read by the overlay and stays | `FeedbackPanel.refreshList`, `AdvertisementFormOverlayModeHandler.save` |

### Phase 32, small fixes from the fourteenth review (findings 2, 3, 4, 5, 6, 7, 8, 13)

Plan (awaiting approval):

1. Upload streams: the controller closes every opened stream when the upload fails; unit test that a failed check closes all of them.
2. Sort tiebreakers: the id as tiebreaker for advertisement title and description and for user name, email and role.
3. Timeline toggle: hidden by default in the timeline's style, as in the history overlay.
4. Day end: a level 1 test with a row at the next midnight; if it is found, the filter uses an exclusive upper bound of the next day's start.
5. Line breaks: the edit field keeps the stored line breaks, and the review and reply texts show their line breaks; browser step with a two-line review.
6. Contact lists: 404 for an unknown advertisement or profile, same as the reveal path; matrix test.
7. MCP upload: a missing file name, type or content returns the tool error; unit test.
8. Local fields: `authorNamesById` becomes a local passed to `buildEntryRow`; `savedId` becomes a local of `save`.

### Phase 33, email case (finding 1)

Plan (approved 2026-11-19, executed; the schema rule went into the first user change file because the schema is not in production): emails are stored and compared in lower case. A value type `EmailAddress` in the shared kernel trims and lower-cases, registration, the lookup and both login limiter keys use it; the first change file carries a check constraint that forbids ASCII capitals; the decision is recorded through `/record-decision`; tests for the type, registration with two spellings, a lookup with another case and the constraint.

### Phase 34, the end-to-end suite does not depend on an outside image service or a missing wait (found while running phases 32 and 33)

Findings (2026-11-19): two full runs failed in the advertisement flow spec with `Client network socket disconnected before secure TLS connection was established`, raised by the helper that downloaded test images from an outside image service over HTTPS (different tests each run; the same spec run alone passed them); and the deep link test failed in isolation with a strict mode violation in `closeOverlay`, identically on the tree of the last commit (so not caused by phases 31 to 33): after the click on the View breadcrumb the test looked for the back button before the overlay had switched to view mode.

Plan (approved 2026-11-19, executed):

1. Test images are generated locally: `writeAvatarPng(seed, dest)` writes a small valid PNG whose colour depends on the seed (different seeds give different files); the download helper and the avatar URLs are removed; the spec and flow call sites use it.
2. Deep link test: after the click on View it waits for the overview title of the advertisement before it closes the overlay.

### Remaining before the task can close

1. Full run: `bash scripts/build-and-test.sh --unit --integration --sandbox`.
2. Playwright `e2e --full --ux`, covering the new steps (markup title in the activity diff, deleted category chip, promoted badge colours, owner name as `og:title`).
3. Review of all changes of this task through `/deep-review` (scope: the uncommitted changes), its findings checked and decided one by one; the effort level that ran is stated in the final report.
4. `/sync-docs` on the same changes, its report kept with the final report.
5. Closing as the lifecycle rule says: the task moves to the completed tasks, its backlog row is removed, an archive entry is added, `improvement-052` is closed with it, the `Applied` counts of the referenced decision records and the command counters are added, and the operational notes are filled.

## Observed, not planned

- The `setup` project of the end-to-end suite signs up the first administrator in one test with the default 60 second limit; alone it takes about 17 seconds, inside the parallel CI (the unit, integration and archunit stages run beside it) 53 to 72 seconds, so it fails the run whenever the machine is a little slower. The cause is the load of the parallel stages on one machine, not the code (proven by the isolated run); a lasting fix is to split the test into smaller steps or to run the stage alone, not to raise the limit.

- `AuditLogRepository.findTimeline` computes the version and the previous snapshot with window functions over the whole audit table before the filter and the page limit apply; a possible fix computes them for the selected page only (a rewrite of the query and of the version meaning), worth doing when the table is large.

- The category and city lists of the advertisement and provider filters are loaded once per UI session, so a category created in the same session needs a page reload to appear there; reloading them on tab selection is the possible fix.
- The write endpoints of advertisements and provider profiles return no `ETag` header and answer in the default language; the `version` is in the body, an `ETag` header would be additive.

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
- adrs_referenced: ADR-005 (marketplace-orchestrator), ADR-021 (platform-commons), ADR-094 (marketplace-app)
