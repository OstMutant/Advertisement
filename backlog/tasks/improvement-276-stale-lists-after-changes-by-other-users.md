# improvement-276: Stale lists after changes by other users: "already deleted" and "already restored" messages, pagination under concurrent changes, refresh on tab show

**Type:** improvement — a design decision first, then three steps.
**Module:** `marketplace-app` (`AbstractEntityOverlay`, `NotificationService`, `AdvertisementCardView`, `AdvertisementsView`, `UserView`, `ProvidersView`, `TimelineView`, `ModerationView`, `PaginationBar`, `MainView`), `marketplace-orchestrator` (`AdvertisementSaveService`, `AdvertisementRestoreService`), `advertisement-spring-boot-starter` (`AdvertisementRepository`), `platform-commons` (the exceptions of `core` and `taxon.model`).
**Priority:** medium — larger design work, nothing is broken for one user alone.
**When:** independent, no blockers; the scheme of the messages is decided first.

## Current state

Checked against the code on 2026-12-13:

1. **An entry deleted meanwhile is shown as alive.** A card of a list opens the overlay with the data already loaded and does not read the entry again by its id (the decision record of the locale fix of `findById` says so for the advertisement card). Another user's delete is not seen until the list is refreshed.
2. **One message for two causes.** A save, a delete or a restore of an entry that was changed or deleted by another user ends in a `StaleWriteException` ("changed by another session"): a delete bumps the version, and `softDelete` and the restore SQL filter on `deleted_at`. Only taxons have their own exceptions (`TaxonDeletedException`, `TaxonNotDeletedException`) and messages. A post-save re-read that races a concurrent delete has a defined fallback (`onPostSaveRefetchMissing`).
3. **Three ways a list reacts when its tab is shown again.** `TimelineView` overrides `setVisible` and refreshes when shown (the lesson of its decision record). `ProvidersView` and `ModerationView` have a public `refreshOnTabSelect()` that the tab listener of `MainView` calls; `ModerationView` copied it from `ProvidersView`, and no record chose between the two ways. The advertisement, user and taxon lists do nothing on show: after an own action they refresh or splice a row, and after an overlay closes a count-only check shows a refresh button (the list stability record: a rendered page is a frozen working set until the user acts, no polling).
4. **Pagination reads the page before the total.** `AdvertisementsView`, `UserView`, `ProvidersView`, `TimelineView` and `ModerationView` read the page first; `PaginationBar.setTotalCount` then moves a page that no longer exists to the last one and fires no listener, so the list can be empty under a valid page indicator. The category and city pages set the total first and are right, with a unit test. The owner judged this minor on 2026-12-13.
5. **`OFFSET` pagination** shifts when other users insert or delete rows. Keyset pagination is the known cure and was deferred on purpose (`improvement-046`, `improvement-003` item E).

## Why change

A second user acts on a screen that has long been out of date: opens an advertisement that is already deleted and sees it alive, saves an edit and learns only that "another session changed it", presses restore on an entry that is restored already. The user needs a clear answer for each case on every screen, and the screens should not disagree about how and when a list refreshes.

## Expected benefit

One clear message for a deleted or a restored entry on every screen (advertisements, provider profiles, users, taxons); no deleted entry shown as alive; one rule for what a list does when its tab is shown again.

## Approach

1. **"Already deleted".** The server tells deleted from changed (the taxon exceptions as the pattern, one per entry kind or a shared one in `platform-commons`); one shared handling in `AbstractEntityOverlay` and `NotificationService` shows "the entry is already deleted", closes the overlay and offers the refresh; a card is read by id before its overlay opens, and an empty answer gives the same message. Advertisements first, then the other entries.
2. **Restore.** The mirror of step 1 ("already restored"), one scheme for the Timeline restore button and the activity overlay; the owner-deleted case (`AdvertisementOwnerDeletedException`) keeps its own message.
3. **Tab show, to decide.** Options: (A) refresh through `setVisible` as `TimelineView` does, no listener; simple, but it changes the stability record (a rendered page is frozen) and costs a full page query on every switch; (B) the existing count-only check on show, the refresh button decides; keeps the working set, does not see a change that leaves the total equal; (C) nothing. The category and city pages are shown by two switches (sub-tabs and the main tab), so an override on the page alone is not enough there. The listener of `MainView` is not repeated.
4. **Pagination order, optional.** Count first and then read the page in the five lists, the moderation queue reading again when its page was moved; unit tests of the vanished page.
5. **Not planned:** keyset pagination (stays deferred until changes by other users become a real complaint), polling.

Records to update in place when a step changes what they state: the list stability record, and a new record only if its gate passes.

## Related

- [improvement-046](../completed/tasks/improvement-046-list-stability-under-concurrent-edits.md) — the earlier investigation and the options A to E.
- [improvement-003](improvement-003-deferred-performance.md) — item E, keyset pagination.
- [improvement-112](improvement-112-enrichment-failure-blanks-entire-list.md) — a failing enrichment blanks the whole advertisement list.
- [improvement-133](improvement-133-deferred-oversized-review-findings.md) — entry 52, a history restore keeping the current photos.
- [improvement-274](improvement-274-minor-review-fixes-mcp-challenge-taxon-locale-catalog-promotion-lint-count.md) — item 7, moved here.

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
