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

### Remaining before the task can close

1. Full run: `bash scripts/build-and-test.sh --unit --integration --sandbox`.
2. Playwright `e2e --full --ux`, covering the new steps (markup title in the activity diff, deleted category chip, promoted badge colours, owner name as `og:title`).
3. Review of all changes of this task through `/deep-review` (scope: the uncommitted changes), its findings checked and decided one by one; the effort level that ran is stated in the final report.
4. `/sync-docs` on the same changes, its report kept with the final report.
5. Closing as the lifecycle rule says: the task moves to the completed tasks, its backlog row is removed, an archive entry is added, `improvement-052` is closed with it, the `Applied` counts of the referenced decision records and the command counters are added, and the operational notes are filled.

## Observed, not planned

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
- adrs_referenced: ADR-005 (marketplace-orchestrator), ADR-021 (platform-commons)
