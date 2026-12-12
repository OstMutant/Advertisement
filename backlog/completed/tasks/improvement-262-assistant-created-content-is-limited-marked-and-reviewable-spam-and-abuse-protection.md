# improvement-262: Content created by assistants is limited, marked and reviewable (protection against spam and abuse)

**Type:** improvement
**Module:** `marketplace-orchestrator` (the limits and the source of an entry), `advertisement-spring-boot-starter`, `provider-profile-spring-boot-starter` (a source column each), `platform-commons` (DTOs), `marketplace-rest-api`, `marketplace-app` (the mark for moderators), `marketplace-mcp` (tool descriptions)
**Priority:** medium-high
**When:** independent; the sign-in system and the assistant's pass of [improvement-261](improvement-261-one-sign-in-system-for-the-site-ui-the-rest-api-and-web-chat-assistants.md) exist

## Current state (checked on 2026-12-11)

- One write limit per account covers keys and passes together: 60 `POST`/`PUT`/`PATCH`/`DELETE` a minute (`ApiWriteRateLimitFilter`), so one account can create 3600 advertisements an hour.
- A pass is limited to the person's own content, holds no administrator or moderator right, deletes no account and manages no API key. It lasts 15 minutes and carries the claim `client_id` (`ResourceAudienceTokenCustomizer`).
- An API key carries every right of its owner. The MCP module forwards it unchanged, so an assistant connected with a key is not bound by any pass rule.
- One account has at most one provider profile (unique index on `actor_id`), so mass creation concerns advertisements. Reviews (10 a day) and replies (30 a day) are limited already, counted in the service after the row is written (`FeedbackService`).
- Clients register themselves; client registration is limited per address, so a limit keyed by `client_id` can be passed by registering a new client.
- A deleted advertisement is soft-deleted and erased after 90 days (`app.cleanup.retention-days`). The REST API has no operation that restores it; the UI was not checked.
- No field says how an advertisement or a provider profile was created.
- The moderation queue covers feedback only; advertisements and profiles appear immediately.
- The MCP write tools carry the annotations such as `destructiveHint`; whether a chat client then asks the person to confirm is not tested.

## Why change

- The person says "make 500 advertisements", or text they pasted hides such an instruction, and the assistant does it.
- The same hidden instruction can make the assistant delete the person's advertisements, and the person cannot get them back through the API.
- Nothing shows a moderator that an assistant created an entry.

## Expected benefit

- One account creates at most the daily number of advertisements with a pass, instead of 3600 an hour.
- A hidden instruction deletes at most the daily number of advertisements.
- A moderator sees which entries came through an assistant.

## Design (approved by the owner on 2026-12-11)

| Question | Decision | Reason |
|---|---|---|
| What is counted | Advertisements actually created, and separately advertisements deleted | A refused request costs nothing, as for reviews |
| Keyed by | The account | A pass lives 15 minutes; a new `client_id` is free to register |
| Which callers | Passes only. The site UI is not limited; API keys are not covered, they are removed by improvement-271 | No work spent on a credential that is going away |
| Creation limit | 20 a day | No industry number exists; reviews here are 10 a day |
| Deletion limit | 10 a day | Bounds the damage until restore exists |
| Where it lives | `marketplace-orchestrator`, in the advertisement save and delete, in the same transaction, through `RateLimiterFactory` | Shared counters work across instances; the REST filter counts requests, not entries |
| Configurable | A setting for each, raised in the local stack and in CI for seeding | Same as the existing write limit; improvement-270 lists them |
| Answer over the limit | HTTP 429 with `Retry-After` | Existing handling; the MCP module already shows it to the agent |
| The mark | A column (`SITE`, `API`, empty for older rows) set on creation of an advertisement and a profile; the starters receive the value and know nothing about passes | Shows whether an entry came from outside the site |
| Who sees the mark | Moderators and administrators only | It is a moderation signal |
| Confirmation in the chat client | Not counted as protection | Tool annotations are hints a client may ignore |

Accepted limits of the design:
- Until improvement-271 removes API keys, a caller with a key is not counted; its entries are still marked `API`.
- A fixed window lets up to twice the number through at its edge.
- Many accounts mean many budgets; the registration limit is the only bound.
- A bad entry appears before any review and is removed afterwards.

Out of scope: a moderation queue for advertisements and profiles; removing API keys (improvement-271).

## Phases (checked against the code, rules and decisions on 2026-12-11; phases 1, 2 and 3 implemented)

Order: limits (no schema, no UI change), then the mark (schema, one small UI element), then restore (the largest). Each step is approved on its own. A phase is done when `bash scripts/build-and-test.sh --unit --integration --sandbox` and the full Playwright run are green; the next phase starts only then.

### What must not break (checked in every phase)

- The site UI is never limited: both limits act only for a delegated pass.
- `AdvertisementSaveDto`, `ProviderProfileSaveDto` and `AdvertisementFilterDto` do not change, so the forms, the filters, the snapshot mapper and the public REST list stay as they are. A deleted-state field in the public filter would let anyone request deleted rows.
- The public advertisements list, its query bar, cards and deep links do not change.
- No existing REST field changes or disappears.
- Existing Playwright specs pass unchanged; `05` (advertisements), `07` (delete) and `04` (provider profiles) cover the touched flows.

### Findings that shape the plan

1. `CrudRepository.save` writes every column, so a new source column must be carried over from the existing row on update, in both `buildEntity` methods, or the first edit erases it.
2. `AdvertisementInfoDto` and `ProviderProfileDto` are returned by public REST operations, so the source must not be a field of them.
3. The attachment cleanup erases gallery snapshots by their own age (90 days), not by the deletion date. An advertisement deleted today may already have lost the snapshot of its photos.
4. The history tab is visible to moderators and administrators only.
5. Deleting an advertisement removes its category and city assignments; only the audit deletion entry keeps them.
6. A soft-deleted category or city can be assigned again, so restore needs no special case for it.
7. The gallery commit moves files in storage and is the last step of a save: a limit refusal must come before it.
8. In-memory counters do not roll back with the transaction; shared counters do.

### Verified in the existing code (second pass, 2026-12-11)

- All writes of a delete run in one transaction of one transaction manager, with no `REQUIRES_NEW`; both `deleted_at` columns are `TIMESTAMP WITH TIME ZONE`.
- `getLastSnapshot` returns the newest history entry, which after a delete is the deletion entry.
- The `Advertisement` entity has no `deletedAt` field, so an update never touches the deletion mark.
- `TooManyAttemptsException` already answers 429 with `Retry-After`.
- A new dependency of `AdvertisementSaveService` has to be wired into `AdvertisementSaveServiceTest`, `AbstractOrchestratorTransactionTest` and `OptionalStarterAbsenceTest`; their mocked hook answers "not a pass".
- Tests that create advertisements with a pass: `RestJwtAuthenticationTest`, `WebChatScenarioTest`, `McpLazySignInTest`; to confirm by a run that none passes the daily numbers.
- The badge of phase 2 goes into `AdvertisementViewOverlayModeHandler`, `ProviderProfileViewModeHandler` and `ProviderProfileCatalogViewModeHandler`.

### Phase 1: daily limits for passes (done 2026-12-11)

| Step | What | Where |
|---|---|---|
| 1.1 | Done 2026-12-11. A settings record `marketplace.assistant-limits` (`created-per-day` 20, `deleted-per-day` 10) and a component `AssistantWriteLimits` with two limiters from `RateLimiterFactory`; it counts only when `CredentialScopeHook.isDelegatedPass()` | `marketplace-orchestrator/src/main/java/org/ost/orchestrator/config`, `marketplace-orchestrator/src/main/java/org/ost/orchestrator/services` |
| 1.2 | Done 2026-12-11. `AdvertisementSaveService.save`: for a new advertisement, count after the row is written and before the gallery commit | `marketplace-orchestrator/src/main/java/org/ost/orchestrator/services/AdvertisementSaveService.java` |
| 1.3 | Done 2026-12-11. `AdvertisementSaveService.delete`: count after the port delete succeeded, so a stale version costs nothing | same |
| 1.4 | Done 2026-12-11. The create and delete tool and operation descriptions name the daily limit | `marketplace-mcp`, `marketplace-rest-api` |
| 1.5 | Done 2026-12-11. Tests | below |
| 1.6 | Done 2026-12-11. Rules text (the hook now has a second caller), `/record-decision` for the limits | `.claude/rules/marketplace-orchestrator.md`, the hook's Javadoc |

Tests: the 20th creation passes and the 21st gets 429 with `Retry-After`, leaving no row and no stored file; the same for the 10th and 11th deletion; an edit, a stale delete and a rolled back save (shared counters) are not counted; the site UI and an API key are not limited; two clients of one account share the budget, another account has its own; parallel creations never exceed it (shared counters); the MCP tool returns a readable error.

Verification, 2026-12-11: 1421 unit and 1636 integration tests passed; full Playwright run 79 passed, 1 flaky (a provider profile deep link not shown within 10 s, passed on retry), 6 skipped.

### Phase 2: the source mark (done 2026-12-11)

The column is not a property of the entities and no save signature or DTO changes: an update through `CrudRepository.save` writes only mapped properties, so it cannot erase the mark (this replaces finding 1), and `ProviderProfilePort.save` already has four parameters. The owner decided to add the column to the existing `01` change file of each starter, as the project is not in production: an existing database fails the checksum and is recreated (`--reset-only-db`).

| Step | What | Where | Who |
|---|---|---|---|
| 2.1 | Done 2026-12-11. Nullable column `created_via VARCHAR(10)` with `remarks` on `advertisement` and `provider_profile`; older rows stay empty | `01-advertisement-schema.xml`, `01-provider-profile-schema.xml` | Haiku |
| 2.2 | Done 2026-12-11. Enum `CreationChannel { SITE, API }`; both ports get `recordCreationChannel(id, channel)` and `Optional<CreationChannel> findCreationChannel(id)`; repository statements | `platform-commons`, both starters | Haiku |
| 2.3 | Done 2026-12-11. `CredentialScopeHook.isApiRequest()`: true for a pass or an API key; the key provider grants a marker authority `API_KEY` | `CredentialScopeHook`, `DelegatedPassCredentialScope`, `ApiKeyAuthenticationProvider` | main thread |
| 2.4 | Done 2026-12-11. Both save services record the channel on a create, in the same transaction; new `CreationChannelService` answers only a moderator or an administrator, one method per domain | `marketplace-orchestrator` | main thread |
| 2.5 | Done 2026-12-11. A badge "Created through the API" for moderators and administrators, English and Ukrainian | `AdvertisementViewOverlayModeHandler`, `ProviderProfileViewModeHandler`, `ProviderProfileCatalogViewModeHandler` | Haiku |
| 2.6 | Done 2026-12-11. Tests (below) | | Haiku from this list |
| 2.7 | Done 2026-12-11. Module rules, `/sync-docs`, full test run and Playwright | | main thread |

Not added to REST or MCP answers; `/record-decision` is not needed unless the design changes.

Tests: a create in the UI records `SITE`, with a pass and with a key `API`; an edit through the other way and a snapshot restore keep the value; an older row has none; `CreationChannelService` answers a moderator and an administrator and nobody else, a moderator's pass included; no public REST answer contains the field; Playwright, as steps of existing scenarios: spec 05 (a moderator sees the badge on an advertisement created with a key, its owner and an anonymous visitor do not, an advertisement created in the UI has none) and spec 04 (the badge on both provider profile screens, the account view and the catalog overlay).

Verification, 2026-12-11: 1440 unit and 1645 integration tests passed; full Playwright run 80 passed, 6 skipped.

### Phase 3: restore a deleted advertisement (done 2026-12-11)

Decided by the owner (2026-12-11): a "Restore" button in the history (Timeline) tab, for moderators and administrators only. No new window, no list of deleted rows, no REST or MCP operation. A person whose advertisement was deleted asks a moderator.

The moderator's path, checked against the code:

| Risk | Fact | What the step does |
|---|---|---|
| The photos are gone | Photo rows are soft-deleted and kept 90 days from the deletion; the storage sweep keeps files that still have a row | Nothing to protect |
| Which photos to bring back (finding 3: the gallery snapshot may be erased) | The delete marks the advertisement and its photos with `NOW()` in one transaction, so their `deleted_at` are equal | Restore the photos whose `deleted_at` equals the advertisement's; no snapshot needed, older deletions work too |
| Categories and city are lost | The assignments are removed; the audit deletion entry keeps their ids; categories and cities are never erased | Assign them from that entry |
| The text is lost | A soft delete does not touch the row | Nothing to restore |
| The owner's account was deleted too | Deleting an account deletes its advertisements | Refuse with a message |
| The button on a row already restored or erased | The Timeline already knows which entities exist | Show it only on a `DELETED` advertisement row whose advertisement does not exist now |
| Two moderators click at once | | The second gets "already restored" |
| The audit starter is absent | There is no history tab | Nothing to do |
| The owner's account is deleted at the same moment | A very narrow window, the same one a creation has | Accepted, not guarded |
| The advertisement starter is absent | The existence check then answers "nothing exists", so every row looks deleted | No button without the starter |

Checked against the code, rules and decisions on 2026-12-11: no schema change; the restore of a deleted advertisement is a server action like the restore of a deleted category (the recorded restore-from-history decision is about loading a snapshot into a form and does not cover it), so it gets a record of its own.

| Step | What | Where | Who |
|---|---|---|---|
| 3.1 | Done 2026-12-11. `AdvertisementPort.restore(id)`: in one statement clear the deletion mark of a deleted advertisement and return its owner and former `deleted_at` (`DeletedAdvertisementDto`); empty when it is not deleted, so a second restore finds nothing. `RETURNING` gives new values, so the old ones come from a `SELECT ... FOR UPDATE` in the same statement; like the category restore it clears `deleted_at` and `deleted_by`, raises `version` and leaves `updated_at`; the time is read without losing microseconds (step 3.2 compares it) | `platform-commons`, advertisement starter | Haiku |
| 3.2 | Done 2026-12-11. `AttachmentPort.restoreDeletedAt(entity, deletedAt)`: undelete the photos deleted at exactly that moment | `platform-commons`, attachment starter | Haiku |
| 3.3 | Done 2026-12-11. `AdvertisementRestoreService` (ports: advertisement and audit), one transaction: moderator or administrator only; restore (3.1); refuse a deleted owner with an exception of its own; photos (3.2); categories and city from the clicked deletion entry (its snapshot id is a parameter, read typed through `getSnapshotContent`), refused when it differs from the newest snapshot; not from `getEntityActivity`, whose list is enriched with media entries; capture a new gallery snapshot and put its id into the audit `RESTORED` entry, so a later restore from history finds the photos; refresh the sitemap | `marketplace-orchestrator` | Haiku |
| 3.4 | Done 2026-12-11. A "Restore" button, passing the row's snapshot id, on a `DELETED` advertisement row of the history tab whose advertisement does not exist now, a confirmation, result messages, English and Ukrainian. The button reuses the history restore button (label key `AUDIT_HISTORY_RESTORE`, tertiary small). A deleted row is faded and struck through as a whole, so a row with the button gets a modifier class that fades only its other content | `AuditTimelineListRenderer`, `AuditTimelineRowRenderer`, `TimelineView`, `NotificationService` | Haiku |
| 3.5 | Done 2026-12-11; the test of an older deletion changes the advertisement between the restore and the second deletion; since phase 7 the guard compares the history entry ids, so the change is no longer needed and a separate test covers two deletions without a change. Tests (below), in the classes the project already has where the check fits: `AdvertisementRepositoryTest` and `AttachmentRepositoryTest` for the two statements, a `AdvertisementRestoreRaceTest` for the overlapping restores (the project keeps race tests in their own classes, with `OverlappingTransactions`), `RestAdvertisementRestoreTest` for the whole restore, and a step of the first test of the delete browser spec; also merge the two equal blocks of `activity-feed.css` into one selector list | | Haiku |
| 3.6 | Done 2026-12-11. `/record-decision`, `/sync-docs`, full test run and Playwright | | main thread |

Tests: restore brings back text, categories, city and exactly the photos present at deletion (a photo removed earlier stays removed), also when the gallery had not changed for more than 90 days; the advertisement is public and in the sitemap; the history shows `RESTORED`. A regular user and a pass of a moderator are refused; a deleted owner, a second restore and an unknown id are refused without a change; a failure rolls everything back. Playwright: a moderator deletes, restores from the history and sees the photos; the button disappears; other history rows are unchanged.

### Phase 4: fixes from the reviews (done 2026-12-12)

Reviews of 2026-12-11, every finding was verified against the real code by three independent read-only Haiku verifiers; verdicts are in the table: four `/code-review` runs at the default level (per commit `3b841376`, per commit `aae24d0b`, the uncommitted changes; a first run on `12695e38` reviewed task 269 and is listed under "Outside this task") and one `/deep-review task improvement-262` (57 files, default level, lens depth uneven, docs, css and Playwright not covered). The deep review found 1 confirmed and 1 rejected finding; the code reviews found the rest. Nothing was filed anywhere else.

| ID | Location | Claim | Found by | Severity | Verdict | Outcome |
|---|---|---|---|---|---|---|
| R1 | `AdvertisementSaveService:66` | a failed create can keep its count: the counter may commit outside the save transaction | code review | important | confirmed for the in-memory counter store only (rejected for the database store) | fixed 2026-12-12: the counters count in the database in every run (phase 6); the existing test of a failed creation now runs on the database counter and passes |
| R2 | `AdvertisementSaveService:136` | the deletion is counted after the writes | code review | important | rejected: the deletion and its count are in one transaction | none |
| R3 | `UserDeleteService:34` | a cascade delete under a pass is limited and can stop half-way | code review | important | rejected: a pass cannot delete an account | none |
| R4 | `AssistantLimitProperties:9` | zero or negative limits are not validated | code review | nit | rejected: the claimed outcome is wrong | none |
| R5 | `AssistantWriteLimits:33` | the key is the acting account, the message says "of this account" | code review | nit | rejected: a pass holds no role, the actor is the account | none |
| R6 | `AdvertisementSaveService:64` | the comment says "before the gallery commit", the call sits after the save | code review | nit | rejected: the comment is accurate | none |
| R7 | `01-advertisement-schema.xml:34` and the provider profile file | `created_via` added to an applied changeSet: checksum failure on a deployed database (the owner decided on 2026-12-11 to edit `01-*` in place, not in production) | code review | important | owner decision: edit in place, decided 2026-12-11 | kept |
| R8 | `AdvertisementRepository:165` | `updateCreationChannel` ignores the update count; second statement after the insert | code review | nit | rejected for the call path (same transaction) | hardened anyway: a zero update count throws, tests in both repository test classes |
| R9 | `ProviderProfileRepository:204` | `findCreationChannel` does not exclude deleted profiles, the advertisement one does | code review | nit | rejected: provider profiles are deleted physically | none |
| R10 = D1 | three view handlers, e.g. `ProviderProfileViewModeHandler:136` | the same five-line badge block copied three times (confirmed by the deep review) | both | nit | confirmed (duplication only) | fixed: CreationChannelBadgeService used by the three handlers, with tests |
| R11 | `CreationChannelService:342` | the channel comes from the thread's security context | code review | nit | rejected for current code | none |
| R12 | `ApiKeyAuthenticationProvider:25` | the new `API_KEY` authority may change matchers that relied on none | code review | nit | rejected: the authority is already in an earlier commit and no matcher depends on none | none |
| R13 | `AdvertisementRestoreService:504` | the guard compares content, so an older `DELETED` row with equal content restores | code review | nit | rejected: the guard is value equality over all seven components | none |
| R14 | `AuditTimelineRowRenderer:306` | every `DELETED` row of a deleted advertisement has the button, not only the newest | code review | nit | confirmed | fixed: AdvertisementRestoreService.isRestorable decides per row, the row renderer gets a set of restorable snapshot ids, with tests |
| R15 | `AdvertisementRestoreService:515` | `categoryIds()` may be null | code review | nit | rejected: the compact constructor never leaves null | none |
| R16 | `AdvertisementRestoreService:510` | a restore does not refund the deletion count | code review | nit | owner decision | recorded in the decision record of the restore: the daily count is not given back |
| R17 | `AttachmentRepository:100` | the photo restore depends on equal `deleted_at` of every delete path | code review | nit | rejected: every delete path uses the transaction's NOW() | none |
| D2 | `RestAdvertisementRestoreTest:61` | `PNG_BYTES` exists in three tests (the deep review rejected its wording: 67 bytes, not 60; the duplication is real) | deep review | nit | confirmed | fixed: shared TestImages.PNG_BYTES in the integration-tests support package |
| P1 | `AdvertisementRepository` delete and restore SQL | neither changes `updated_at`, so a restored advertisement does not move in lists sorted by "Updated At" | own check | observation | owner decision | recorded in the decision record: the restored advertisement keeps its old update date |
| P2 | `07-marketplace-delete-flow.spec.js` | the restore step uses an advertisement without category, city and photos and an administrator; no check of the "Restored" row in the Timeline, the cancel path or the deleted-owner message | own check | coverage gap | confirmed | fixed: the first test of 07-marketplace-delete-flow.spec.js now uses category, city and three media, cancels the dialog and checks the Restored row and the card |
| P3 | `AuditReadService.getEntityActivity` | the owner of an advertisement does not see the moderator's `RESTORED` entry (non-privileged users see only entries they authored) | own check | observation | owner decision | recorded in the decision record: the restore entry is visible to moderators and administrators only |

Outside this task (first run, reviewed task 269): `MainView:126` opens the profile overlay before the Providers tab is selected; the empty-list guard in the two REST controllers is repeated.

| Step | What | Who |
|---|---|---|
| 4.1 | Done 2026-12-11. Verify every row above against the real code with independent read-only verifiers, classify each confirmed, rejected or a decision for the owner | Haiku |
| 4.2 | Done 2026-12-12; R1 fixed by phase 6. Plan and fix each confirmed row, one approved step at a time; a decision that changes rewrites its record in place | main thread, Haiku for exact edits |
| 4.3 | Tests and the three suites done 2026-12-11 (unit, integration 1662, Playwright 80 passed); `/sync-docs` still open. Tests for each fix, the three suites, `/sync-docs` | main thread |

### Phase 5: check the restore flows one by one (done 2026-12-12)

Every flow below is run end to end and the state after it is checked: the row, the categories and city, the photos and their order, the list, the sitemap, the history, the counters and the creation mark. Checks go into the test classes that already exist; a defect found is shown to the owner at once and fixed under its own approved plan.

| Flow | What must hold afterwards | Covered today | Where the check goes |
|---|---|---|---|
| delete, restore | text, categories, city, photos back; listed, in the sitemap, `GET` answers 200; history Created, Deleted, Restored | yes; the list filtered by category and city added 2026-12-12 | `RestAdvertisementRestoreTest` (`assertRestored`) |
| delete, restore, delete, restore | both cycles succeed, no doubled categories or photos, version grows, five history entries | added 2026-12-12 | `RestAdvertisementRestoreTest.deleteRestoreDeleteRestore_bothCyclesSucceedWithoutDoubles` |
| a photo removed before the deletion | it stays removed | yes | none |
| restore, edit, delete, restore | the older entry is refused, the newest one restores; in the Timeline only the newest `Deleted` row has the restore button | added 2026-12-12 | `RestAdvertisementRestoreTest.snapshotOfTheNewestDeletion_afterAnEdit_restoresTheEditedContent`, and the new test of `07-marketplace-delete-flow.spec.js` (two `Deleted` rows, only the newest has the button) |
| deleted by a moderator, not the owner, and restored by a moderator | same owner, same creation mark, success for the moderator role | added 2026-12-12 | `RestAdvertisementRestoreTest.moderatorDeletesAndRestores_ownerAndCreationMarkStayTheSame`, and the new test of `07-marketplace-delete-flow.spec.js` (a moderator restores from the Timeline) |
| deleted through a pass, restored by a moderator | the daily deletion counter is unchanged, the creation mark stays | added 2026-12-12 | `RestAssistantLimitTest.restoreByAModerator_doesNotGiveTheDeletionBack_andKeepsTheCreationMark` |
| owner deleted before the restore | refused, nothing changes | yes | none |
| a category or city deleted between the deletion and the restore | behaviour defined first (read the taxon delete rules), then refused or restored without it, nothing half done | added 2026-12-12; read in the code: a soft-deleted taxon may be assigned again, so the restore succeeds with it and nothing is refused | `RestAdvertisementRestoreTest.restore_afterCategoryAndCityWereSoftDeleted_bringsThemBackAssigned` |
| two moderators restore at once | exactly one succeeds | yes | none (`AdvertisementRestoreRaceTest`) |
| restore, then the owner account is deleted | the advertisement is deleted with the account | added 2026-12-12 | `RestAdvertisementRestoreTest.ownerAccountDeletedAfterTheRestore_deletesTheRestoredAdvertisementToo` (`UserDeleteTransactionTest` mocks the audit, so it cannot restore) |
| restore, then the retention purge of old deleted rows | the restored row is not purged | added 2026-12-12 | `AdvertisementRepositoryTest.deleteOlderThan_removesAnOldDeletedAdvertisement_butNotARestoredOne` |
| video link and several photos | all come back in the same order | added 2026-12-12; the gallery order is `created_at, id` and a restore touches neither | `RestAdvertisementRestoreTest.restore_bringsBackAVideoLinkAndPhotosInTheirOrder` |
| the restore dialog in Ukrainian | texts and the success message in Ukrainian, the feed refreshes | added 2026-12-12 | the new test of `07-marketplace-delete-flow.spec.js` |

| Step | What | Who |
|---|---|---|
| 5.1 | Done 2026-12-12; Read the taxon delete rules and the gallery order, settle the two open behaviours | main thread |
| 5.2 | Done 2026-12-12; also the counter and absence tests of phase 6 and the shared acting-as helper of the REST scenario base class. Add the missing checks in the classes named above | Haiku, exact test lists |
| 5.3 | Done 2026-12-12: unit 0 failures, integration 1670 passed, Playwright 80 passed and 6 skipped in the full run plus 1 failure in the new test (two mistakes of the test itself, fixed) and the delete flow spec 4 of 4 after the fix; the full suite was not run again after that fix, and no defect of the restore itself was found. Run the three suites; every defect is shown to the owner at once and fixed under its own plan | main thread |

### Phase 6: the limits count in the database in every run; the switch is removed (done 2026-12-12, `/sync-docs` and the architecture map follow after phase 5)

Owner's intent (2026-12-11): the counters live in the database, because that is what makes one limit hold for several or parallel copies of the application and lets a failed save give its count back; memory is only the fallback when the counter module is not on the classpath. Today the database counter is on only when `marketplace.rate-limit.shared` is `true` (set in the cluster base and in eight tests), so in Docker Compose and in a plain jar the limits count in memory: a failed create keeps its count (finding R1), a restart resets the day. `marketplace-orchestrator` already depends on `counter-spring-boot-starter` at runtime, so the module is present in every build of the application. The fix is to remove the switch, not to change its default.

| Part | Today | After |
|---|---|---|
| `ConditionalOnRateLimitShared` (`counter-spring-boot-starter`), `SharedCounterConfig` | the port, the database counter and the cleanup exist only when the property is `true` | the annotation and `SharedCounterConfig` are deleted (the class would only hold the condition); its scan, settings and cleanup scheduler move into `CounterAutoConfiguration` |
| `RateLimitSwitch` (`platform-commons`) | holds the property name | deleted |
| `SharedCounterRequirement` and its bean in `OrchestratorAutoConfiguration` | stops the start when the property is `true` and no module exists | deleted, with its imports; with no module the limiter falls back to memory through `RateLimiter.of`, as today |
| `properties = "marketplace.rate-limit.shared=true"` | in `DatabaseCounterContractTest`, `DatabaseCounterTest`, `FeedbackDailyLimitRaceTest`, `SharedRegistrationTest`, `ConcurrentCleanupTest`, `RestAssistantLimitTest`, `SharedCountersWiringTest` and `OptionalStarterAbsenceTest` | removed; `OptionalStarterAbsenceTest` keeps the case "module absent, limits count in memory" and drops the cases about the switch |
| `MARKETPLACE_RATELIMIT_SHARED=true` | `scripts/k8s/base/kustomization.yaml` (literal and header comment) and the table row of `INFRASTRUCTURE.md` | removed |
| Records | the counter ADR says the default stays single-instance behaviour; its README, the two rule files, the READMEs of `marketplace-orchestrator` and `platform-commons` name the switch; the limits ADR of the marketplace app says a failed save keeps its count without shared counters; the deployment-neutrality ADR of the marketplace app names shared failure counters as cluster-only behaviour that is off by default | the counter ADR, the deployment-neutrality ADR and the limits ADR are each rewritten in place (decision, consequences, `Changed`, `History`); the texts that name the switch are corrected |

| Step | What | Who |
|---|---|---|
| 6.1 | Done 2026-12-12. Delete `ConditionalOnRateLimitShared`, `RateLimitSwitch`, `SharedCounterRequirement` and `SharedCounterConfig`; move the scan, the settings and the cleanup scheduler of `SharedCounterConfig` into `CounterAutoConfiguration` (no `@Import`); remove the requirement bean and its imports from `OrchestratorAutoConfiguration`; one-line Javadoc corrections | Haiku, exact edit list |
| 6.2 | Done 2026-12-12; no new test was needed, `aFailedCreationAndAnEdit_costNothing` already covers a save that fails after its count and now runs on the default configuration. Remove the property from the eight test classes; rewrite the absence test; a test that a save that fails after its count leaves the count unchanged (REST assistant limit test, default configuration) | Haiku for the property removal, main thread for the absence test and the new test |
| 6.3 | Done 2026-12-12. Rewrite the counter ADR, the deployment-neutrality ADR and the limits ADR in place through `/record-decision change`, text shown first; correct the READMEs, rules, `INFRASTRUCTURE.md` and the cluster file | main thread for the ADRs, Haiku for the other texts |
| 6.4 | Suites done 2026-12-12 (unit 0 failures, integration 1660 passed, Playwright 80 passed, 6 skipped); `/sync-docs` and the map after phase 5. Run the three suites, then `/sync-docs` and the architecture map; tests that counted in memory now count in the table, so any test that fails is shown at once and fixed under its own plan | main thread |
| 6.5 | Done 2026-12-12. Mark finding R1 fixed in Phase 4 | main thread |

### Phase 7: second review of the whole task and its fixes (done 2026-12-12)

Reviews of 2026-12-12, run after phases 1-6; raw results first, verified in step 7.3 (verdicts below); nothing was passed anywhere else. The first `/code-review` of this phase ran at the default level on the uncommitted changes (its report does not name the files it read). The first `/deep-review` run of this phase was given all 95 files of the task as an explicit list; it read 65 of them with three lenses (chunk 6 without the precedent lens), no verifier ran, and 30 files were not read because a call of a lens agent was refused by the permission system.

| ID | Location | Claim | Found by | Severity | Verdict | Outcome |
|---|---|---|---|---|---|---|
| S1 | `AuditTimelineListRenderer:65` | the Restore button is offered to every timeline viewer, but only a privileged user can restore; a regular user gets the button and an error on confirm | code review | important | rejected: a non-privileged viewer never gets `Deleted` rows (`TimelineView` returns before any query without access, and it is the only caller of `buildRows`) | none |
| S2 | `AdvertisementRestoreService:50` | the guard compares content, not the history entry id; after delete, restore, delete with no edit, the older `Deleted` row also passes and a second `Restored` entry is written | code review | nit | confirmed by the owner 2026-12-12: the agreement was that only the newest `Deleted` row has the button; the check by content misses the case of no edit between two deletions (reachable, since a delete and a restore capture no gallery snapshot) | fixed 2026-12-12 (7.4h) |
| S3 | `AuditTimelineListRenderer:68` and `CreationChannelBadgeService` | one `getLastSnapshot` query per deleted row, one lookup per card | code review | nit | confirmed: one audit query per deleted row, up to 100 rows per page, on the Vaadin thread; the loop is new; the badge part is not a list cost | open |
| S4 | `AdvertisementRepository:182` and `ProviderProfileRepository` | `updateCreationChannel` throws when no row is updated, with no `deleted_at` filter | code review | nit | rejected: the update runs in the same transaction as the insert, an uncommitted row cannot be purged by another transaction | none |
| S5 | `integration-tests/README.md:171` | the `SharedCountersWiringTest` row still says "With the shared switch on" | code review | nit | confirmed: the row still describes the removed switch | open |
| S6 | five REST scenario test classes | their own copies of `etagOf`, `historyEntries`, `snapshotIdOf` and the upload helper next to the shared base class | deep review, unverified | nit | rejected: the duplication is real but older than this work (the same counts at `HEAD`), and the base class has only `bearer()` | none |
| S7 | four test classes of `marketplace-app` | the same recursive `descendants(...)` element walk | deep review, unverified | nit | confirmed: four identical copies, the fourth added by this work | open |
| S8 | `marketplace-app/DECISIONS.md:427` and `:1704` | two decision records still describe the database counters as depending on a shared switch that no longer exists | deep review, unverified | nit | confirmed: two sentences (Consequences line 427, Context line 1704) depend on the removed switch | open |
| S9 | `07-marketplace-delete-flow.spec.js:54` and `05-marketplace-advertisement-flow.spec.js:101` | `openTimelineOfActor` has an identical body in both specs, and a step of spec 07 inlines the same sequence again; two files need it, so it belongs in `_flows/timeline.flow.js` | deep review (DRY lens and precedent lens), unverified | important | confirmed: identical in specs 05 and 07, the spec 07 copy is new | open |
| S10 | `07-marketplace-delete-flow.spec.js:68` | `clickRestoreDialogButton` is the fifth copy of the `vaadin-dialog[opened]` click snippet (also in `delete.flow.js` twice, spec 03 and spec 04) and uses raw selectors where a role locator could do | deep review (DRY lens and precedent lens), unverified | nit | confirmed: five snippets in four files, not all the same operation; the spec 03 copy duplicates `confirmDeleteDialog`, the spec 07 copy is new | open |
| S11 | `_flows/timeline.flow.js:10` and `_flows/city.flow.js:9` | the header `Input` lines do not name spec 07, which now requires both files | deep review (precedent lens), unverified | important | confirmed: the `timeline.flow.js` header omits spec 07 and names spec 02, which does not require it; the `city.flow.js` header omits spec 07 | open |
| S12 | `_flows/filter.flow.js:11` | the header says the file is required directly by spec 06 only, spec 07 now requires `applyFilter` too | deep review (precedent lens), unverified | nit | confirmed: direct requirers are specs 01, 03, 04, 05, 06 and 07 | open |
| S13 | `ProviderProfilePort` and `AdvertisementPort` Javadoc of `recordCreationChannel` | does not say it throws when the row is missing | deep review (SOLID lens), noted by the lens as not worth a finding | observation | confirmed: accurate but omits the exception both repositories throw; the port of the other domain already states it | open |
| S14 | `AuditTimelineListRenderer:72` | one `isRestorable` audit query per deleted row on the Vaadin thread (same as S3) | second code review | nit | confirmed (same as S3) | open |
| S15 | `AdvertisementRestoreService` (`isRestorable`) | content equality instead of snapshot identity, so two equal `Deleted` rows both pass (same as S2) | second code review | nit | confirmed (same as S2) | fixed 2026-12-12 (7.4h) |
| S16 | `AdvertisementRestoreService` (`restoreDeletedAt`) | photos come back only when `attachment.deleted_at` equals the advertisement's `deleted_at` exactly; a delete path that stamps them in separate transactions would restore the advertisement with no photos and no error | second code review | nit | rejected: every delete path stamps the advertisement and its photos with the same `NOW()` in one transaction | none |
| S17 | `AdvertisementRepository:27` (`restore` SQL) | the CTE is named `old` and the statement reads `RETURNING old.created_by, old.deleted_at`; newer PostgreSQL reserves `old` and `new` as row aliases in `RETURNING`; the pinned version was not looked up | second code review | nit | rejected: PostgreSQL 18 binds `old` either way to the same pre-update values; the exact name rules were not verified offline | none |
| S18 | `AdvertisementRepository:142` (`restore`) | leaves `updated_at` and `updated_by` unchanged, so a restored advertisement keeps its old position in the default list (the owner decided this in the restore decision record) | second code review | nit | owner decision: the restore decision record accepts the kept update date; `updated_by` is not named in it | closed 2026-12-12 by the owner without a change: `updated_by` is read by nothing, and who restored is kept in the `Restored` history entry; whether the column is needed at all is a separate observation |
| S19 | `ProviderProfileSaveService:49` | a pass is limited per day on advertisements, but provider profile creation counts nothing against it | second code review | nit | confirmed by the owner 2026-12-12: a pass can loop create and delete of its own profile, bounded only by the write limit of 60 a minute; one profile per account does not prevent it | fixed 2026-12-12 (7.4i) |
| S20 | `TimelineView:145` | `restore` logs every exception at error level with a stack trace, expected refusals included (owner deleted, newer history entry, not deleted, access denied) | second code review | nit | confirmed: logs expected refusals at error with a stack trace; other views log access denial at warn and do not log a stale write | open |
| S21 | the `Restored` row of the Timeline | a history row drew an unchanged category or city as `X → X`, not greyed, unlike an unchanged title; the enrichment filled the previous items; it affected every row with an earlier entry | own check | observation | confirmed in the code and on a screenshot; the existing test of the enrichment pinned it | fixed 2026-12-12 (7.4j) |

Coverage of the deep review, run by hand in four chunks because the orchestrator stopped twice: 95 files in scope, three lenses (DRY/KISS/YAGNI, SOLID, precedents) per chunk, except chunk D (Playwright and Kubernetes files), which had no SOLID lens because SOLID does not apply to it. Most lenses read the diff and only some files in full: chunk A all lenses diff-first (one file in full), chunk B two files in full, chunk C one to six files in full, chunk D six to eight files. The lenses of chunks A, B and C found nothing; the findings S9 to S13 come from chunk D, S6 to S8 from the earlier partial run. No verifier ran for any of them.

Coverage of the second code review (`--max-findings all`, default level, the explicit list of 93 files without decision records): it read no file in full line by line; it worked from the diff, printed some files whole (`AssistantWriteLimits`, `CreationChannelService`, `AdvertisementSaveService`, `DelegatedPassCredentialScope` and its neighbours, the counter classes, `CreationChannelBadgeService` and others) and did not open the two README files, the CSS files, the two i18n property files, the Playwright files, `AbstractRestApiScenarioTest`, `TestImages`, most test classes, `I18nKey`, `ProviderProfilePort`, `ProviderProfilePortImpl` and `ProviderProfileService`. It did not repeat finding S1 of the first run, so the two runs of the same level do not give the same findings.

| Step | What | Who |
|---|---|---|
| 7.1 | Record the results above | main thread |
| 7.2 | Done 2026-12-12 (the deep review was finished by hand in four chunks, the second code review ran on the explicit list). Finish the reviews: the deep review for the 30 files it did not read and for the precedent lens of the orchestrator main sources, then a second `/code-review` over the explicit list of the 95 files that names the files it read; add their findings to the table | review agents |
| 7.3 | Done 2026-12-12 by three read-only Haiku verifiers: 11 confirmed, 5 rejected and 4 owner decisions of the 20 rows (repeated findings count once per row). Verify every row against the real code, the rules and the recorded decisions with independent read-only verifiers: confirmed, rejected or a decision for the owner | Haiku |
| 7.4 | Plan and fix each confirmed row, one approved step at a time | main thread, Haiku for exact edits |
| 7.5 | Suites done 2026-12-12 after the last code change: unit 0 failures (orchestrator 350, `marketplace-app` 339), integration 1674 passed, browser 81 passed and 6 skipped; `/sync-docs` (diff mode) and one regeneration of the architecture map done 2026-12-12. Tests for each fix, the three suites including the full browser suite once, `/sync-docs` and one regeneration of the architecture map | main thread |

Fixes of the confirmed rows of phase 7 (step 7.4), in the order they are done, each as its own approved step; a row that repeats another is fixed with it:

| Fix | Rows | What | Who |
|---|---|---|---|
| 7.4a | S3, S14 | Done 2026-12-12 (one batched `getLastSnapshots` read of the audit contract per page, unit 345 and 337 in the two changed modules, integration 1672, all green). the Timeline decides which `Deleted` rows may be restored with one batched read of the newest audit entries of all the advertisements of the page, instead of one query per row; the design (a batch method of the audit contract, or another way) is settled and recorded first because it crosses modules | main thread, Haiku for exact edits |
| 7.4b | S20 | Done 2026-12-12 (the handler is private and reached only through a dialog built with `new`, so no unit seam exists and the two branches have no unit test; a log level cannot be seen in the browser). `TimelineView.restore` logs expected refusals (owner deleted, newer history entry, not deleted, access denied) at warn without a stack trace and keeps error for an unexpected failure, as the other views do | Haiku |
| 7.4c | S7 | Done 2026-12-12 (`ElementTree` in the new test package `ui.support` of `marketplace-app`; four tests use it; the two query-block tests walk components, not elements, and keep their own). one shared test helper for the recursive element walk replaces the four copies; the home follows the placement rule of the module | Haiku |
| 7.4d | S9, S10 | Done 2026-12-12 (`clickDialogButton` in `_helpers.js`, `openTimelineOfActor` in `_flows/timeline.flow.js`, the `timeline.flow.js` header corrected with it; the two helper calls of the Ukrainian moderator now also wait for a row with the title, a small added wait; spec 03 now uses `confirmDeleteDialog`, which adds one screenshot; not run in a browser yet). `openTimelineOfActor` moves to `_flows/timeline.flow.js` and is used by specs 05 and 07 (the moderator step of spec 07 too); one helper clicks a button of the open dialog by its label and is used by `delete.flow.js` and the specs that copy it | Haiku |
| 7.4e | S11, S12 | Done 2026-12-12 (the `Input` lines of `city.flow.js` and `filter.flow.js` list their real requirers; checked against every `require`). the header `Input` lines of `city.flow.js` and `filter.flow.js` (`timeline.flow.js` was done in 7.4d) name their real requirers | Haiku |
| 7.4f | S5, S13 | Done 2026-12-12 (the README row names neither the switch nor a count of limits, since the test holds the list of names; both `recordCreationChannel` Javadocs name the exception). the row of `integration-tests/README.md` no longer names the removed switch; the Javadoc of `recordCreationChannel` in both ports says that the repository refuses a missing row | Haiku |
| 7.4g | S8 | Done 2026-12-12 (the consequence of the REST write limit record rewritten with `Changed` and a `History` line; the context of the record on successful attempts fixed in place with `Verified`). the two older decision records are corrected in place with a `History` line, text shown first, through `/record-decision change` | main thread |
| 7.4h | S2, S15 | Done 2026-12-12 (code, tests and the restore decision record; unit 350 in the orchestrator, integration 1674, browser 81 passed; the browser shows the button on the newest `Deleted` row only, also for three deleted rows). the restore guard compares the history entry id with the id of the newest history entry of the advertisement instead of the content, in the server check and in the Timeline: only the newest `Deleted` row has the button; the batch read `getLastSnapshots` of 7.4a becomes `getLastSnapshotIds` (id per advertisement), the single `getLastSnapshot` stays for the activity panel; the restore decision record is rewritten in place (Decision, `History`); tests of the audit repository, the restore service, the Timeline renderer, the REST restore test and one browser check without an edit between the deletions | main thread, Haiku for exact edits |
| 7.4i | S19 | Done 2026-12-12 (limiters `assistant-profile-creations` and `assistant-profile-deletions`, 5 and 5 a day, the limits decision record rewritten; unit 350, integration 1674). a pass is limited per day on creating and deleting its provider profile, as it is on advertisements: two more limiters in `AssistantWriteLimits`, two settings under `marketplace.assistant-limits`, counted in the save and delete of `ProviderProfileSaveService`; the limits decision record is rewritten in place; tests of the limiter, the save service, a REST test over the limit and the list of limit names of the wiring test | main thread, Haiku for exact edits |
| 7.4j | own check | Done 2026-12-12 (the unchanged field is added with an empty previous list; the browser shows the restore row without the arrow; two tests of the formatter added in a new test class, since no test of it existed; unit 339 in `marketplace-app`). a history row shows an unchanged category or city as `X → X` (the enrichment adds the field with the previous items filled, so the formatter draws an arrow and does not grey it, unlike an unchanged title); it affects every row with an earlier entry and a non-empty category or city, the restore row only shows it first; the unchanged field is added with an empty previous list so it is drawn as an unchanged value; a test of the enrichment | Haiku |

Open for the owner: none.

Rejected after verification and left as they are: S1, S4, S6 (the duplicated REST test helpers are older than this work and are not part of it), S16, S17.

## Sources (read on 2026-12-11)

- OWASP, Excessive Agency (https://genai.owasp.org/llm2026/llm032026-excessive-agency/): thresholds on tool use, human approval for irreversible actions, authorization in the downstream system, logging.
- OWASP API6, Unrestricted Access to Sensitive Business Flows (https://api-security.owasp.org/editions/2023/en/0xa6-unrestricted-access-to-sensitive-business-flows): name the flows that hurt when overused, content creation among them, and limit them.
- GitHub REST rate limits (https://docs.github.com/en/rest/using-the-rest-api/rate-limits-for-the-rest-api): a separate limit for content creation (80 a minute, 500 an hour), one budget for app and personal tokens, `Retry-After`.
- MCP blog, Tool Annotations (https://blog.modelcontextprotocol.io/posts/2026-03-16-tool-annotations/): annotations are hints, not enforcement.

## Related

- [improvement-261](improvement-261-one-sign-in-system-for-the-site-ui-the-rest-api-and-web-chat-assistants.md): introduces the assistant's short-lived pass and its limited rights (decision 6).
- [improvement-257](improvement-257-mcp-tool-layer-duplicates-the-rest-api-find-the-simplest-way-to-remove-it.md): the web-chat scenario; the umbrella task.
- Decision record "The MCP server is a separate module with no project dependencies that wraps the REST API over HTTP" in [`marketplace-app/DECISIONS.md`](../../../marketplace-app/DECISIONS.md).
- [improvement-257](improvement-257-mcp-tool-layer-duplicates-the-rest-api-find-the-simplest-way-to-remove-it.md): holds the findings of the first research.

## Operational notes
- token_cost_review: 913674
- token_cost_research: n/a
- token_cost_verification: 3633632
- review_signal_ratio: 15 / 21
- context_loading_task_type: n/a
- context_loading_consulted: n/a
- context_loading_matched: n/a
- flows_situation: n/a
- flows_chosen: n/a
- flows_matched: n/a
- haiku_decomposition_used: yes
- haiku_decomposition_dispatch_count: 49
- haiku_decomposition_rework_needed: n/a
- adrs_referenced: ADR-106 (marketplace-app), ADR-107 (marketplace-app), ADR-108 (marketplace-app), ADR-097 (marketplace-app), ADR-001 (counter-spring-boot-starter), ADR-091 (marketplace-app), ADR-026 (marketplace-app)

### Agent calls
- implementation: Apply five small fixes with tests | subagent_type=general-purpose | tokens=163231 | tool_uses=38 | duration_s=138 | mode=background | batch=solo
- implementation: Add two limit names to test | subagent_type=general-purpose | tokens=65565 | tool_uses=2 | duration_s=41 | mode=background | batch=solo
- implementation: Document assistant limits in README | subagent_type=general-purpose | tokens=62911 | tool_uses=2 | duration_s=27 | mode=background | batch=solo
- implementation: Mark phase 1 done in task | subagent_type=general-purpose | tokens=66703 | tool_uses=11 | duration_s=25 | mode=background | batch=solo
- implementation: Add created_via column to schemas | subagent_type=general-purpose | tokens=60380 | tool_uses=6 | duration_s=22 | mode=background | batch=solo
- implementation: Add creation channel port methods | subagent_type=general-purpose | tokens=121201 | tool_uses=39 | duration_s=121 | mode=background | batch=solo
- implementation: Add API request marker to hook | subagent_type=general-purpose | tokens=93029 | tool_uses=15 | duration_s=44 | mode=background | batch=solo
- implementation: Record and read creation channel | subagent_type=general-purpose | tokens=111385 | tool_uses=26 | duration_s=97 | mode=background | batch=solo
- implementation: Add API badge to view screens | subagent_type=general-purpose | tokens=127949 | tool_uses=36 | duration_s=130 | mode=background | batch=solo
- implementation: Write creation channel tests | subagent_type=general-purpose | tokens=169341 | tool_uses=37 | duration_s=170 | mode=background | batch=solo
- implementation: Fix anonymous page navigation in test | subagent_type=general-purpose | tokens=58677 | tool_uses=4 | duration_s=24 | mode=background | batch=solo
- implementation: Sign in user in site-save test | subagent_type=general-purpose | tokens=70352 | tool_uses=3 | duration_s=22 | mode=background | batch=solo
- verification: Check Javadoc: platform-commons, starters | subagent_type=general-purpose | tokens=106872 | tool_uses=14 | duration_s=68 | mode=background | batch=solo
- verification: Check Javadoc: orchestrator, REST | subagent_type=general-purpose | tokens=128532 | tool_uses=14 | duration_s=71 | mode=background | batch=solo
- verification: Check Javadoc: app and tests | subagent_type=general-purpose | tokens=224524 | tool_uses=14 | duration_s=98 | mode=background | batch=solo
- implementation: Apply documentation corrections | subagent_type=general-purpose | tokens=122599 | tool_uses=11 | duration_s=110 | mode=background | batch=solo
- implementation: Add advertisement restore to port | subagent_type=general-purpose | tokens=81617 | tool_uses=15 | duration_s=43 | mode=background | batch=solo
- implementation: Add photo restore to attachment port | subagent_type=general-purpose | tokens=79864 | tool_uses=15 | duration_s=56 | mode=background | batch=solo
- implementation: Write advertisement restore service | subagent_type=general-purpose | tokens=93488 | tool_uses=11 | duration_s=64 | mode=background | batch=solo
- implementation: Add restore button to history tab | subagent_type=general-purpose | tokens=142888 | tool_uses=40 | duration_s=151 | mode=background | batch=solo
- implementation: Write restore tests | subagent_type=general-purpose | tokens=223996 | tool_uses=41 | duration_s=367 | mode=background | batch=solo
- implementation: Fix older deletion test premise | subagent_type=general-purpose | tokens=78642 | tool_uses=8 | duration_s=37 | mode=background | batch=solo
- implementation: Fix dialog button click in spec | subagent_type=general-purpose | tokens=61421 | tool_uses=4 | duration_s=22 | mode=background | batch=solo
- verification: Check Javadoc: orchestrator and level 2 test | subagent_type=general-purpose | tokens=103695 | tool_uses=9 | duration_s=55 | mode=background | batch=solo
- verification: Check Javadoc: app and browser spec | subagent_type=general-purpose | tokens=123823 | tool_uses=12 | duration_s=77 | mode=background | batch=solo
- verification: Check Javadoc: starters and commons | subagent_type=general-purpose | tokens=140088 | tool_uses=15 | duration_s=94 | mode=background | batch=solo
- implementation: Apply four documentation corrections | subagent_type=general-purpose | tokens=88979 | tool_uses=12 | duration_s=31 | mode=background | batch=solo
- review: Code review | subagent_type=deep-review-orchestrator | tokens=103870 | tool_uses=29 | duration_s=29085 | mode=background | batch=solo
- verification: Verify review findings: limits | subagent_type=general-purpose | tokens=123178 | tool_uses=14 | duration_s=110 | mode=background | batch=solo
- verification: Verify review findings: creation channel | subagent_type=general-purpose | tokens=116330 | tool_uses=23 | duration_s=184 | mode=background | batch=solo
- verification: Verify review findings: restore | subagent_type=general-purpose | tokens=156321 | tool_uses=22 | duration_s=239 | mode=background | batch=solo
- implementation: Step 1: restore button only when restorable | subagent_type=general-purpose | tokens=111274 | tool_uses=15 | duration_s=87 | mode=background | batch=solo
- implementation: Step 2: shared badge service | subagent_type=general-purpose | tokens=101001 | tool_uses=29 | duration_s=90 | mode=background | batch=solo
- implementation: Step 3: shared TestImages constant | subagent_type=general-purpose | tokens=80057 | tool_uses=15 | duration_s=47 | mode=background | batch=solo
- implementation: Step 4: extend the restore browser test | subagent_type=general-purpose | tokens=99407 | tool_uses=16 | duration_s=97 | mode=background | batch=solo
- implementation: Step 5: fail when the creation mark is not stored | subagent_type=general-purpose | tokens=93951 | tool_uses=21 | duration_s=84 | mode=background | batch=solo
- implementation: Record Phase 4 verdicts | subagent_type=general-purpose | tokens=71715 | tool_uses=6 | duration_s=38 | mode=background | batch=solo
- implementation: Remove the shared counter switch | subagent_type=general-purpose | tokens=84282 | tool_uses=14 | duration_s=64 | mode=background | batch=solo
- implementation: Remove switch from tests | subagent_type=general-purpose | tokens=111015 | tool_uses=20 | duration_s=11764 | mode=background | batch=solo
- implementation: Remove switch from docs and cluster files | subagent_type=general-purpose | tokens=60778 | tool_uses=2 | duration_s=34 | mode=background | batch=solo
- implementation: Remove dead Playwright flow helper | subagent_type=general-purpose | tokens=69677 | tool_uses=6 | duration_s=39 | mode=background | batch=solo
- implementation: Add two counter tests | subagent_type=general-purpose | tokens=77325 | tool_uses=11 | duration_s=41 | mode=background | batch=solo
- implementation: Add restore flow tests | subagent_type=general-purpose | tokens=92860 | tool_uses=13 | duration_s=99 | mode=background | batch=solo
- implementation: Shared callAs helper and restore limit test | subagent_type=general-purpose | tokens=103049 | tool_uses=21 | duration_s=86 | mode=background | batch=solo
- implementation: Add account delete and purge tests | subagent_type=general-purpose | tokens=90742 | tool_uses=10 | duration_s=50 | mode=background | batch=solo
- implementation: Add Playwright delete-restore scenario | subagent_type=general-purpose | tokens=76174 | tool_uses=11 | duration_s=58 | mode=background | batch=solo
- implementation: Add list filters to assertRestored | subagent_type=general-purpose | tokens=77443 | tool_uses=6 | duration_s=30 | mode=background | batch=solo
- verification: Sync-docs Javadoc audit app | subagent_type=general-purpose | tokens=150363 | tool_uses=20 | duration_s=100 | mode=background | batch=solo
- verification: Sync-docs Javadoc audit orchestrator | subagent_type=general-purpose | tokens=110018 | tool_uses=15 | duration_s=98 | mode=background | batch=solo
- verification: Sync-docs Javadoc audit kernel | subagent_type=general-purpose | tokens=129361 | tool_uses=18 | duration_s=151 | mode=background | batch=solo
- verification: Sync-docs audit integration tests | subagent_type=general-purpose | tokens=151929 | tool_uses=27 | duration_s=188 | mode=background | batch=solo
- verification: Sync-docs audit starters | subagent_type=general-purpose | tokens=131451 | tool_uses=18 | duration_s=200 | mode=background | batch=solo
- verification: Sync-docs audit infra headers | subagent_type=general-purpose | tokens=155353 | tool_uses=15 | duration_s=208 | mode=background | batch=solo
- verification: Sync-docs audit module docs | subagent_type=general-purpose | tokens=171327 | tool_uses=24 | duration_s=297 | mode=background | batch=solo
- implementation: Apply sync-docs header corrections | subagent_type=general-purpose | tokens=88184 | tool_uses=17 | duration_s=53 | mode=background | batch=solo
- review: Code review | subagent_type=deep-review-orchestrator | tokens=51454 | tool_uses=9 | duration_s=185 | mode=background | batch=solo
- review: Code review | subagent_type=deep-review-orchestrator | tokens=95090 | tool_uses=21 | duration_s=846 | mode=background | batch=solo
- review: Code review | subagent_type=deep-review-orchestrator | tokens=41718 | tool_uses=4 | duration_s=93 | mode=background | batch=solo
- review: SOLID lens chunk B | subagent_type=solid-reviewer | tokens=42422 | tool_uses=5 | duration_s=47 | mode=background | batch=solo
- review: DRY lens chunk B | subagent_type=dry-kiss-yagni-reviewer | tokens=49714 | tool_uses=4 | duration_s=48 | mode=background | batch=solo
- review: DRY lens chunk A | subagent_type=dry-kiss-yagni-reviewer | tokens=54321 | tool_uses=6 | duration_s=52 | mode=background | batch=solo
- review: DRY lens chunk C | subagent_type=dry-kiss-yagni-reviewer | tokens=37894 | tool_uses=4 | duration_s=50 | mode=background | batch=solo
- review: Precedent lens chunk B | subagent_type=precedent-reviewer | tokens=64282 | tool_uses=8 | duration_s=55 | mode=background | batch=solo
- review: SOLID lens chunk A | subagent_type=solid-reviewer | tokens=66935 | tool_uses=7 | duration_s=63 | mode=background | batch=solo
- review: DRY lens chunk D | subagent_type=dry-kiss-yagni-reviewer | tokens=56621 | tool_uses=9 | duration_s=65 | mode=background | batch=solo
- review: SOLID lens chunk C | subagent_type=solid-reviewer | tokens=66102 | tool_uses=11 | duration_s=68 | mode=background | batch=solo
- review: Precedent lens chunk C | subagent_type=precedent-reviewer | tokens=58710 | tool_uses=11 | duration_s=69 | mode=background | batch=solo
- review: Precedent lens chunk D | subagent_type=precedent-reviewer | tokens=58147 | tool_uses=9 | duration_s=76 | mode=background | batch=solo
- review: Precedent lens chunk A | subagent_type=precedent-reviewer | tokens=66394 | tool_uses=9 | duration_s=81 | mode=background | batch=solo
- verification: Verify findings S14-S20 | subagent_type=general-purpose | tokens=116178 | tool_uses=20 | duration_s=12932 | mode=background | batch=solo
- verification: Verify findings S1-S7 | subagent_type=general-purpose | tokens=135607 | tool_uses=33 | duration_s=13015 | mode=background | batch=solo
- verification: Verify findings S8-S13 | subagent_type=general-purpose | tokens=128555 | tool_uses=17 | duration_s=13017 | mode=background | batch=solo
- implementation: Batch last-snapshot read for timeline | subagent_type=general-purpose | tokens=148699 | tool_uses=33 | duration_s=141 | mode=background | batch=solo
- implementation: Log expected restore refusals as warn | subagent_type=general-purpose | tokens=76001 | tool_uses=6 | duration_s=40 | mode=background | batch=solo
- implementation: Share the element walk test helper | subagent_type=general-purpose | tokens=91561 | tool_uses=31 | duration_s=80 | mode=background | batch=solo
- implementation: Share Playwright dialog click and timeline helper | subagent_type=general-purpose | tokens=228890 | tool_uses=48 | duration_s=166 | mode=background | batch=solo
- implementation: Correct two flow file headers | subagent_type=general-purpose | tokens=94664 | tool_uses=9 | duration_s=108 | mode=background | batch=solo
- implementation: Fix README row and two port Javadocs | subagent_type=general-purpose | tokens=72889 | tool_uses=8 | duration_s=35 | mode=background | batch=solo
- implementation: Restore guard by history entry id | subagent_type=general-purpose | tokens=147085 | tool_uses=28 | duration_s=159 | mode=background | batch=solo
- implementation: Daily pass limits for provider profiles | subagent_type=general-purpose | tokens=141338 | tool_uses=37 | duration_s=n/a | mode=background | batch=solo
- implementation: Draw an unchanged category as a plain value | subagent_type=general-purpose | tokens=111572 | tool_uses=10 | duration_s=198 | mode=background | batch=solo
- verification: Sync-docs Javadoc audit orchestrator | subagent_type=general-purpose | tokens=127286 | tool_uses=15 | duration_s=70 | mode=background | batch=solo
- verification: Sync-docs Javadoc audit app | subagent_type=general-purpose | tokens=160866 | tool_uses=21 | duration_s=109 | mode=background | batch=solo
- verification: Sync-docs Javadoc audit kernel and audit | subagent_type=general-purpose | tokens=123770 | tool_uses=18 | duration_s=179 | mode=background | batch=solo
- verification: Sync-docs audit starters | subagent_type=general-purpose | tokens=108499 | tool_uses=11 | duration_s=n/a | mode=background | batch=solo
- verification: Sync-docs audit integration tests | subagent_type=general-purpose | tokens=186504 | tool_uses=23 | duration_s=n/a | mode=background | batch=solo
- verification: Sync-docs audit module docs | subagent_type=general-purpose | tokens=187645 | tool_uses=37 | duration_s=n/a | mode=background | batch=solo
- verification: Sync-docs audit infra headers | subagent_type=general-purpose | tokens=135557 | tool_uses=15 | duration_s=n/a | mode=background | batch=solo
- implementation: Fix Playwright and k8s file headers | subagent_type=general-purpose | tokens=131223 | tool_uses=19 | duration_s=96 | mode=background | batch=solo
- implementation: Apply sync-docs documentation corrections | subagent_type=general-purpose | tokens=135974 | tool_uses=27 | duration_s=133 | mode=background | batch=solo

### Script/command runs
- scripts/build-and-test.sh --unit --integration --sandbox | duration_s=n/a | mode=background | result=n/a | runs=24
- scripts/build-and-test.sh --unit --no-integration | duration_s=n/a | mode=background | result=n/a | runs=10
- scripts/build-and-test.sh --no-unit --integration --sandbox | duration_s=n/a | mode=background | result=n/a | runs=9
- scripts/build-and-test.sh --unit | duration_s=n/a | mode=background | result=n/a | runs=8
- scripts/playwright.sh e2e --full --ux | duration_s=n/a | mode=background | result=n/a | runs=20
- scripts/playwright.sh 07-marketplace-delete-flow --ux | duration_s=n/a | mode=background | result=n/a | runs=5
- scripts/deploy-and-run.sh --reset-only-db | duration_s=n/a | mode=background | result=n/a | runs=10
- scripts/deploy-and-run.sh | duration_s=n/a | mode=background | result=n/a | runs=9
- docs/architecture/scripts/generate-architecture-model.sh | duration_s=346 | mode=background | result=pass | runs=3

### Commands used
- /code-review | uses=6 | failed=0 | note=first and second whole-task reviews; the raw findings were verified one by one, 5 of 21 rejected
- /deep-review | uses=3 | failed=2 | note=the orchestrator stopped early twice, the DRY, SOLID and precedent lens agents were run by hand per chunk
- /sync-docs | uses=7 | failed=0 | note=diff mode, the agents audit and the main thread applies the approved corrections
- /record-decision | uses=5 | failed=0 | note=ADR rewritten in place with the text shown first
- /new-task | uses=2 | failed=0 | note=n/a
- /screenshots | uses=1 | failed=0 | note=n/a

### Coverage
- review | scope=task improvement-262 (3 commits + working tree) | in_scope=57 | covered=57 (lens-reported; chunk 00 precedent and chunk 03 precedent were partly diff-hunk-only, see item 5) | not_covered=0 | not_covered_list=none | confirmed=1 | rejected=1 | corrected=0 | level=default
- sync-docs | scope=task improvement-262 | in_scope=107 | covered=100 | not_covered=4 | not_covered_list=ProviderProfileSaveService 403 claim (not traced); ProviderProfilePort findByIds/findByActorIds (not traced); s3-admin.localhost:8091 (not checked); ADR-001 historical measurements (not provable from code) | confirmed=n/a | rejected=n/a | corrected=11 | level=n/a
- sync-docs | scope=uncommitted changes (second run, after phase 7) | in_scope=101 | covered=88 | not_covered=13 | not_covered_list=RepositoryTestSupport PortFactory names (class not in the list); AuditLogRepositoryTest save() claim (class not in the list); 11 documentation claims left UNKNOWN (historical measurements, history visibility of the owner, LoginAttemptLimiter, HookImpl delegation, snapshot categoryIds, completeness of the Key classes table) | confirmed=n/a | rejected=n/a | corrected=14 | level=n/a
