# improvement-269: Minor review fixes: empty-page enrichment in REST lists, `@Min(0)` on `page`, MCP reply-deletion description, tab switch on a deleted profile, gallery snapshot reload, redundant lookup in `UserProfileService.save`

**Type:** improvement
**Module:** `marketplace-rest-api/src/main/java/org/ost/restapi/api/` (`AdvertisementApiController`, `ProviderProfileApiController`, `UserApiController`, `FeedbackApiController`, `ModerationApiController`), `marketplace-mcp/src/main/java/org/ost/mcp/tools/FeedbackTools.java`, `marketplace-app/src/main/java/org/ost/marketplace/ui/views/main/MainView.java`, `marketplace-app/src/main/java/org/ost/marketplace/ui/views/components/attachment/AttachmentGallery.java`, `marketplace-orchestrator/src/main/java/org/ost/orchestrator/services/UserProfileService.java`, `marketplace-app/src/main/java/org/ost/marketplace/ui/query/sort/CustomSort.java` (open question only)
**Priority:** medium-high
**When:** independent, no blockers; the rename of an account in `AccountNameFormModeHandler` (stale name in the session) is not part of this task, it is covered by step 2.2 of [improvement-261](improvement-261-one-sign-in-system-for-the-site-ui-the-rest-api-and-web-chat-assistants.md)

## Current state

Found by a codebase review and checked against the code on 2026-11-23. Six items are real; item 7 is a design question.

1. **REST lists enrich an empty page.** `AdvertisementApiController.list` (`:113-115`) and `ProviderProfileApiController.list` (`:115-116`) pass `items` through `enrichmentService` without a check. `AdvertisementsView.java:206` and `ProvidersView.java:136` guard with `fetched.isEmpty() ? fetched : enrich(fetched)`. The project rule is that an empty collection is the caller's responsibility (`CLAUDE.md`, design by contract).
2. **`page` is validated in one place only.** `AuditApiController.java:51` has `@RequestParam(defaultValue = "0") @Min(0) int page`; `AdvertisementApiController.java:107`, `ProviderProfileApiController.java:109`, `UserApiController.java:106`, `FeedbackApiController.java:71` and `ModerationApiController.java:55` have no `@Min(0)`. What a negative page returns today was not checked.
3. **MCP description of `deleteFeedbackReply` is incomplete.** `FeedbackTools.java:111-114` says only the author may call it; `updateFeedbackReply` (`:96-100`) and the REST description (`FeedbackApiController.java:158-159`) say "within the edit window", and `FeedbackService` checks `checkWithinEditWindow` (`:98,189,231`).
4. **A tab switches before the profile is known to exist.** `MainView.java:121-125` calls `tabs.setSelectedTab(finalProvidersTab)` and then `providersView.openProfileOverlay(...)`, which returns `false` for a deleted profile (`ProvidersView.java:103-111`); the tab stays switched and nothing opens.
5. **A redundant refresh on a snapshot reload.** `AttachmentGallery.loadFromSnapshotId` (`:147-167`) calls `discardTempUploads()` (`:152`), which ends with `refresh()` (`:219`, a database read and a rebuild of the thumbnails), and then clears `currentAttachments` and `thumbnailsRow` itself.
6. **A second lookup only to throw.** `UserProfileService.save` (`:39-54`): when the actor is not found, `authorizationService.requireCanEditAccount(actingUserId, dto.id())` looks the actor up again (`AuthorizationService.java:90-94`) just to throw `AccessDeniedException`, and the `return;` after it never runs.
7. **Display and SQL disagree on `promoted` (design question).** `CustomSort.updateSort` appends the toggled property to the end of the order list, so the status bar shows `promoted` after `updatedAt` and `createdAt`; `PromotionCatalogService` (`:47-59`) removes `promoted` from the sort and turns it into pinned groups that `ProviderProfileRepository.buildOrderBy` (`:130-144`) always puts first in `ORDER BY`.

8. **A sign-in from a deep link returns to the main page.** `AdvertisementDeepLinkView` stores the id in the session and forwards to the root, so the sign-in entry gets the root as the return address and the person loses the open advertisement; `/providers/<id>` behaves the same. Needs the browser address as the return path and a Playwright spec.
9. **The settings are read seven times in one page load.** `loadSettings` is called from five places in `SettingsFormModeHandler` and `SettingsPaginationService`; a per-request memo like the current-user one would read them once.

## Why change

- Items 1 and 5 do needless database work; item 1 breaks a stated rule of the project.
- Item 2 lets the endpoints answer a negative page differently from the audit endpoint.
- Item 3 makes an agent read a tool description that is less exact than the REST contract.
- Item 4 loses the user's tab on a deleted profile without a message.
- Item 6 leaves dead code and a second database read.
- Item 7: the person sees an order in the status bar that the list does not follow.

## Expected benefit

- No SQL for an empty page in the two REST lists (a test proves the enrichment is not called).
- One validation rule for `page` on every paginated endpoint, answered with the same 400.
- The MCP description matches the REST contract.
- A deleted profile does not move the user to another tab silently.
- One database read less on a snapshot reload; one lookup less in a failed save.

## Approach

1. In both `list()` methods skip the three enrichment calls when `items.isEmpty()`, in the same form as the Vaadin views.
2. Add `@Min(0)` to `page` in the five controllers (the controller classes that already validate method parameters need no new annotation on the class; check that `@Min` is enforced the way it is in `AuditApiController`). Verify the Level 3 scenario tests (`AdvertisementPaginationScenarioTest`, `ProviderProfilePaginationScenarioTest`, `UserPaginationScenarioTest`) and the controller tests still pass with the 400 from method validation, and add one negative-page case per endpoint.
3. Add "only within the edit window, the REST API refuses a later deletion" to the description of `deleteFeedbackReply`, the wording of `updateFeedbackReply`; the tool-name test stays unchanged. Verify the HTTP status the REST API returns after the window before writing it into the description.
4. In `MainView`, call `openProfileOverlay` first and switch the tab only when it returns `true`; when it returns `false`, keep the current tab and show the same notification the project uses for a missing entity. The overlay's `onClose` still restores the previous tab.
5. Split `discardTempUploads` into the state reset (`pendingSnapshotRestore`, `changedInPlace`, `tempUploads`, `tempFileSet`, `pendingDeletions`) and the `refresh()`; `loadFromSnapshotId` uses the reset only. Care: this state changed in the gallery rework (`completeCommit`, `hasPendingChanges`), so `AttachmentGalleryTest` must cover the snapshot path.
6. In `UserProfileService.save` replace the lookup-then-throw with a direct `AccessDeniedException` carrying the same message as `requireCanEditAccount`, and delete the unreachable `return;`. Check `UserProfileServiceTest` (or add a case) for an unknown actor.
7. Open question for the owner, not planned: (a) keep `promoted` pinned first in `CustomSort` (the status bar then shows what the SQL does), (b) let the SQL follow the toggle position (a bigger change to the pinned-group design in `PromotionCatalogService`), or (c) leave it and mark the status bar entry as pinned. Check the intended behaviour in `ProviderProfileCatalogOverlay`, `PromotionCatalogService` and their tests first; no record of a decision about it exists in `.claude/nav/adr-index.md`.

Tests and runs: `bash scripts/build-and-test.sh --unit --integration --sandbox`; the full Playwright run when the tab or the gallery behaviour changes.

## Plan (approved and implemented 2026-12-11)

This section replaces the Approach above where they differ.

Not done:
- Item 2, `@Min(0)` on `page` (dropped by the owner): in the five controllers the value reaches `PageRequest.of`, which rejects a negative page, and the answer is already 400 with a message. `AuditApiController` needs its annotation because `AuditLogRepository` computes the offset as `page * size` itself. All six cases have a `*MatrixScenarioTest`. By Spring's method validation behaviour (not verified by a run), adding the annotation would change the error body of an invalid list filter from `fieldErrors` to `message`.
- Item 3: already fixed (commit `c5e82cbf`).
- Item 8, return after sign-in (dropped by the owner): the entity overlay is `position: fixed; inset: 0; z-index: 100` and covers the header, which holds the only sign-in and sign-up entries. Closing the overlay sets the address to the list, so the described sign-in from an open entity cannot be started. Read from CSS and code, not verified in a browser.
- Item 9, settings memo (dropped by the owner): a page load makes seven single-row settings reads, one per paginated view. A cache with its own invalidation costs more than it saves.

Steps:
1. Done 2026-12-11. Empty page (item 1): `marketplace-rest-api/src/main/java/org/ost/restapi/api/AdvertisementApiController.java` and `marketplace-rest-api/src/main/java/org/ost/restapi/api/ProviderProfileApiController.java`, `list`: run the enrichment calls only when `!items.isEmpty()` (call-site guard, `CLAUDE.md` design by contract). One test each in the two controller tests: the enrichment service is not called.
2. Done 2026-12-11. Unknown actor (item 6): `marketplace-orchestrator/src/main/java/org/ost/orchestrator/services/UserProfileService.java`, `save`: `userPort.findActiveById(actingUserId).orElseThrow(() -> new AccessDeniedException("User " + actingUserId + " is not an active account"))`; no id-based second lookup. Update `UserProfileServiceTest.save_actorNotFound_failsClosedAndNeverSaves`.
3. Done 2026-12-11. Gallery (item 5): `marketplace-app/src/main/java/org/ost/marketplace/ui/views/components/attachment/AttachmentGallery.java`: private `resetPendingChanges()` holds everything in `discardTempUploads` except `refresh()`; `discardTempUploads` calls it, then `refresh()`; `loadFromSnapshotId` calls only the reset. `AttachmentGalleryTest`: a snapshot load never calls `getByEntityId`.
4. Done 2026-12-11. Deleted profile (item 4): `marketplace-app/src/main/java/org/ost/marketplace/ui/views/main/MainView.java`: switch the tab only when `openProfileOverlay` returns `true`, otherwise `NotificationService.error` with a new `I18nKey` (`messages_en.properties`, `messages_uk.properties`). Playwright case in `playwright/e2e/04-provider-profile-flow.spec.js`: the profile is deleted while the moderation queue is open.
5. Done 2026-12-11. `promoted` in the status bar (item 7): decided by ADR-035 (platform-commons): promoted entries come first, then the caller's own order. The SQL follows it, the status bar does not. `marketplace-app/src/main/java/org/ost/marketplace/ui/query/sort/SortFieldMeta.java` gets a pinned-first flag, set in `ProviderProfileSortMeta.PROMOTED`; `SortProcessor.loopSortDescriptions` lists pinned entries first. Unit test of the order; Playwright assertion after toggling the sort off and on.

Verification, 2026-12-11: 1412 unit and 1629 integration tests passed; full Playwright run 80 passed, 6 skipped, 0 failed.

## Related

- [improvement-261](improvement-261-one-sign-in-system-for-the-site-ui-the-rest-api-and-web-chat-assistants.md) step 2.2: removes the stale-principal refresh, so a renamed account shows its new name at once; the rename item of the review is covered there and gets a test.
- ADR-034 and ADR-035 of `marketplace-app`: enrichment is done at service level at read time (this task only skips it for an empty page).
- `CLAUDE.md`, "Design by contract — no defensive empty checks".

## Operational notes
- token_cost_review: n/a
- token_cost_research: n/a
- token_cost_verification: n/a
- review_signal_ratio: n/a
- context_loading_task_type: Bug fix, single module
- context_loading_consulted: yes
- context_loading_matched: no
- flows_situation: a scoped, already-agreed multi-step task
- flows_chosen: direct execution with one Haiku agent
- flows_matched: no
- haiku_decomposition_used: yes
- haiku_decomposition_dispatch_count: 1
- haiku_decomposition_rework_needed: 0 / 1
- adrs_referenced: ADR-035 (platform-commons), ADR-059 (marketplace-app)

### Agent calls
- implement five fixes with unit tests | subagent_type=general-purpose | tokens=163231 | tool_uses=38 | duration_s=138 | mode=background | batch=solo

### Script/command runs
- scripts/build-and-test.sh --unit --integration --sandbox | duration_s=645 | mode=background | result=pass
- scripts/deploy-and-run.sh | duration_s=n/a | mode=background | result=pass
- scripts/playwright.sh e2e --full --ux | duration_s=607 | mode=background | result=pass
