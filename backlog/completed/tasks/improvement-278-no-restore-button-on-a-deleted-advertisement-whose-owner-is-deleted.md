# improvement-278: No restore button on a deleted advertisement whose owner is deleted

**Type:** improvement — the screen offers an action the server always refuses; the button follows the rule the decision already states.
**Module:** `marketplace-orchestrator` (`AdvertisementRestoreService`), `marketplace-app` (`AuditTimelineListRenderer`, `AuditTimelineRowRenderer`, `TimelineView`), `platform-commons` (`AdvertisementPort`), `advertisement-spring-boot-starter` (the port implementation and its repository), `integration-tests`, `playwright/e2e`.
**Priority:** high — placed in the Top block by the owner.
**When:** independent, no blockers; how to read the owner ids of deleted advertisements in one call is settled first.

## Outcome

Decided on 2026-12-22 not to hide the button: the click already checks the owner and is refused with a message, and hiding it needs a new port read across four modules for a case that is rare to click. The decision record of the advertisement restore now states that the button does not check the owner. No code was changed; the sections below record the design that was considered.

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

## Approach (considered, not carried out)

1. **Owner ids in one call.** A port method returning the owner ids of the given advertisement ids including deleted ones (a new read in `AdvertisementPort` and its repository, one `WHERE id IN` query), or the same through an existing method if one fits; checked first.
2. **The third condition.** `restorableSnapshotIds` keeps a row only when its advertisement's owner is not in `findDeletedIds` of the owners; one call for the whole page, no query per row.
3. **Tests.** An integration test of the new port read; a unit test of `restorableSnapshotIds` with a deleted owner; an e2e scenario: delete an advertisement, delete its owner, the `Deleted` row has no restore button, an advertisement with a live owner still has it.
4. **Records.** The decision record of the advertisement restore is updated in place to name the owner as the third condition (`/record-decision change`).

## Structure and status

```text
278 No restore button on a deleted advertisement whose owner is deleted
├─ 1. Decide whether to hide the button   ✅ 2026-12-22 not hidden, the refusal message stays
├─ 2. The decision record of the advertisement restore changed in place (`/record-decision change`)   ✅ 2026-12-22 the record states that the button does not check the owner
└─ 3. Closing   ✅ 2026-12-22 closed without code changes
```

## Execution plan (considered, not carried out)

Checked against the code on 2026-12-22: the description above still holds (`AdvertisementRestoreService.restorableSnapshotIds` and `restoreInTransaction`, `AdvertisementRepository.restore` reads `created_by` only when it clears the mark, `AdvertisementPort` has `findOwnerIds(userIds)` that answers the other way round, `UserRepository.findDeletedIds` answers `deleted_at IS NOT NULL` for many ids in one query).
- **Node 1.** `AdvertisementPort.findOwnersOf(@NonNull Set<Long> advertisementIds)` returning `Map<Long, Long>` (advertisement id to `created_by`, soft-deleted rows included, an id without a row or without an owner is absent); `AdvertisementService`, `AdvertisementPortImpl` (pure delegation) and `AdvertisementRepository` (`SELECT id, created_by FROM advertisement WHERE id = ANY(:ids) AND created_by IS NOT NULL`, ids passed as an array like `findExistingIds`).
- **Node 2.** `restorableSnapshotIds` keeps the newest-entry rows as today, reads their owners in one port call, asks `ActorLookupService.findDeletedIds` once for the distinct owners and drops a row whose owner is deleted; a row whose advertisement has no owner entry is kept (the server then decides). No port call when no row is left; no query per row; the class keeps its two ports (`AdvertisementPort`, `AuditPort`).
- **Node 3.** `AdvertisementRestoreServiceTest`: a row with a deleted owner is omitted, a row with an active owner is kept, a row without an owner entry is kept; the existing `restorableSnapshotIds` tests get the new stubbing. Two rows of one owner give one `findOwnersOf` call and one `findDeletedIds` call with the distinct set; the existing no-row-left case verifies no interaction with the advertisement port and the actor lookup; `advertisementPortFactory.get()` is stubbed in the new tests. `integration-tests` `AdvertisementRepositoryTest`: the read returns the owner of a live and of a soft-deleted advertisement and omits an unknown id.
- **Node 4.** Spec 07: a new test (own setup: an owner and a second owner, each with an advertisement made and deleted through the REST API; the administrator deletes the first owner in the user grid) opens the Timeline with the entity type and the advertisement title and no actor filter (the user picker lists only non-deleted users, so a deleted owner cannot be picked, and one actor filter could not show both rows), through a small helper variant in `timeline.flow.js`; it asserts that the `Deleted` row of the deleted owner's advertisement has no restore button and that of the live owner's has it. The run confirms the owner's cascade adds no new `Deleted` entry for an already deleted advertisement. The title and the header list the new test; pictures per the step pattern.
- **Node 5.** `/record-decision change` on the advertisement restore record: the button is offered only on the newest `Deleted` entry of an advertisement whose owner's account is not deleted; the refusal message stays as the guard for the race. The Decision text is rewritten, `Changed` set to the date, a `History` line `was <old>; now <new>; reason <why>` appended, the Consequences sentence about an owner deleted at the same moment kept consistent with the guard, and the decision index regenerated.
- **Node 6.** `bash scripts/build-and-test.sh --unit --integration --sandbox`, `scripts/playwright.sh --lint`, `scripts/playwright.sh 07-marketplace-delete-flow --ux`; then `/sync-docs task improvement-278`, close per `.claude/rules/backlog-tasks.md`.

## Related

- The decision record of the advertisement restore (`marketplace-app/DECISIONS.md`, "A deleted advertisement is restored by a moderator from the history…").
- [improvement-276](../../tasks/improvement-276-stale-lists-after-changes-by-other-users.md) — the "already restored" messages share the message scheme of the Timeline restore button.

## Operational notes
- token_cost_review: 268279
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
- adrs_referenced: ADR-108 (marketplace-app)

### Agent calls
- plan review of the task plan | subagent_type=plan-approval-reviewer | tokens=175258 | tool_uses=44 | duration_s=164 | mode=background | batch=solo
- plan review of the decision record change | subagent_type=plan-approval-reviewer | tokens=93021 | tool_uses=17 | duration_s=88 | mode=background | batch=solo

### Commands used
- /record-decision | uses=1 | failed=0 | note=changed the restore record so it states that the button does not check the owner
- /review-plan | uses=2 | failed=0 | note=the first found that the e2e step could not pick a deleted owner in the actor picker; the second found a false half-sentence and a reason the rules do not allow

### Coverage
- review | scope=no restore button on a deleted advertisement whose owner is deleted | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=3 | rejected=0 | corrected=0 | level=n/a
- review | scope=ADR-108 in-place change for the restore button on a deleted owner | in_scope=6 | covered=4 | not_covered=2 | not_covered_list=check 2 decisions (only grepped adr-index.md, did not read it whole, no other ADR read); check 3 best practices (docs/best-practices.md not read, no web search) | confirmed=4 | rejected=0 | corrected=0 | level=n/a
