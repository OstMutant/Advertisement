# improvement-278: No restore button on a deleted advertisement whose owner is deleted

**Type:** improvement — the screen offers an action the server always refuses; the button follows the rule the decision already states.
**Module:** `marketplace-orchestrator` (`AdvertisementRestoreService`), `marketplace-app` (`AuditTimelineListRenderer`, `AuditTimelineRowRenderer`, `TimelineView`), `platform-commons` (`AdvertisementPort`), `advertisement-spring-boot-starter` (the port implementation and its repository), `integration-tests`, `playwright/e2e`.
**Priority:** high — placed in the Top block by the owner.
**When:** independent, no blockers; how to read the owner ids of deleted advertisements in one call is settled first.

## Current state

Checked against the code on 2026-12-13:

1. **The button is decided without the owner.** `AdvertisementRestoreService.restorableSnapshotIds` keeps a `Deleted` row when its history entry is the newest of the advertisement and has data; `AuditTimelineListRenderer` passes that set to `AuditTimelineRowRenderer`, which shows the button for those rows.
2. **The server refuses later.** `restoreInTransaction` clears the deletion mark, then looks the owner up with `ActorLookupService.findActiveById`; a deleted owner raises `AdvertisementOwnerDeletedException`, the transaction rolls back and `TimelineView` shows "The advertisement cannot be restored: its author's account is deleted." The row stays and the button stays.
3. **The decision says otherwise.** The decision record of the advertisement restore states that the button is offered only where the server would accept the restore, and that the restore is refused when the owner's account is deleted; the two statements disagree for this case.
4. **No test covers it.** No e2e scenario and no test of the list renderer deletes an advertisement, then its owner, and looks at the row.
5. **What the lookups offer.** `ActorLookupService.findDeletedIds(Set<Long>)` answers for many users in one call. The owner of a deleted advertisement is not in its history snapshot (`AdvertisementSnapshotDto`) and not in the Timeline row (which holds the actor); `AdvertisementPort.restore` returns it only after the deletion mark is cleared. A batch read of the owner ids of deleted advertisements is not in the port yet (to verify).

## Why change

A moderator presses a button that cannot work and learns it only from the message. The button should appear exactly where the server would accept the action, as the decision already says.

## Expected benefit

No restore button on a row whose owner is deleted; the message stays as the guard for the race where the owner is deleted between the list and the click; the decision and the screen agree.

## Approach

1. **Owner ids in one call.** A port method returning the owner ids of the given advertisement ids including deleted ones (a new read in `AdvertisementPort` and its repository, one `WHERE id IN` query), or the same through an existing method if one fits; checked first.
2. **The third condition.** `restorableSnapshotIds` keeps a row only when its advertisement's owner is not in `findDeletedIds` of the owners; one call for the whole page, no query per row.
3. **Tests.** An integration test of the new port read; a unit test of `restorableSnapshotIds` with a deleted owner; an e2e scenario: delete an advertisement, delete its owner, the `Deleted` row has no restore button, an advertisement with a live owner still has it.
4. **Records.** The decision record of the advertisement restore is updated in place to name the owner as the third condition (`/record-decision change`).

## Related

- The decision record of the advertisement restore (`marketplace-app/DECISIONS.md`, "A deleted advertisement is restored by a moderator from the history…").
- [improvement-276](improvement-276-stale-lists-after-changes-by-other-users.md) — the "already restored" messages share the message scheme of the Timeline restore button.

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
