# improvement-287: Photos, form text and history are not lost

**Type:** improvement (fixes of review findings: lost or exposed photos, lost form text, wrong history, and the tests that should guard them)
**Module:** `attachment-spring-boot-starter`, `audit-spring-boot-starter`, `user-spring-boot-starter`, `advertisement-spring-boot-starter`, `contact-spring-boot-starter`, `counter-spring-boot-starter`, `auth-spring-boot-starter`, `taxon-spring-boot-starter`, `platform-commons`, `marketplace-orchestrator`, `marketplace-app`, `marketplace-rest-api`, `marketplace-mcp`, `integration-tests`, `scripts/utils/seaweedfs-s3-config.sh`, `scripts/deploy-and-run/docker-compose.seaweedfs.yml`, `scripts/k8s/run.sh`
**Priority:** Top
**When:** independent, no blockers; planned after improvement-285

## Current state

The full-project review left 78 findings to fix in ten groups. They were found by reading code and by searching
the tests; none was reproduced by a run.

- A change of the public storage address makes the nightly sweep delete every live photo.
- A photo replaced by one with the same file name records nothing, and a later restore brings the old one back.
- Photos are published with the camera metadata, and a deleted photo stays downloadable for up to 90 days.
- After a failed save, or a click on the breadcrumb link, an edit form closes without a question.
- History can show other people's changes as the user's own, and the age purge removes the earlier state of live
  entries.
- Tests of storage cleanup, restore, history and settings pass on a broken product.

## Why change

Users lose photos, typed text and history without any message. A published photo can show where a person lives. The
code that deletes files is not guarded by tests, so a later change can break it unnoticed.

## Expected benefit

No photo, text or history entry disappears or comes back wrong; a deleted photo is no longer public and published
files carry no place data; the tests fail when these guarantees break.

## Approach

1. One group is one step, in the order of the tree below.
2. Steps 1 and 2 are done together (the same code): a finding of step 1 gets its failing test before the fix.
3. A finding that needs a run is reproduced before it is fixed (8.18, the phone part of 19.101, the exception of
   19.108, the library behaviour behind 8.33). After a bug fix the affected flows are covered by tests.
4. A new test of steps 2 and 8 is shown to fail on the fault it names.
5. A step that changes a recorded decision updates the record through `/record-decision`.
6. Choices the owner already made: all ten groups are fixed; G1 goes together with G34; a deleted photo's file is
   kept for a restore but must not stay public; the new record of 16.1 goes to `core.model`; 1.22 and 1.47 are
   rejected; X1 goes to improvement-283.
7. Still open: in which zone the month of the contact-view count starts (19.503).
8. The task closes after the full test run and one code review.

## Structure and status

```text
287 Photos, form text and history are not lost
├─ 1. Media can be lost or restored wrongly (G1, 4 findings)   ⬜
├─ 2. Tests do not guard photo storage, its cleanup and its restore (G34, 12 findings)   ⬜
├─ 3. Stored photos keep camera metadata and stay public after deletion (G51, 2 findings)   ⬜
├─ 4. Uploads: limits, parallel calls, long links (G11, 7 findings)   ⬜
├─ 5. Edits that lose text or block the form (G5, 13 findings)   ⬜
├─ 6. UI display and small behaviour (G31, 14 findings)   ⬜
├─ 7. History shows wrong authors and loses its baseline (G27, 4 findings)   ⬜
├─ 8. Tests that would miss lost history, snapshots or settings (G40, 13 findings)   ⬜
├─ 9. One shared comparison for the seven audit snapshots (G44, 1 finding)   ⬜
└─ 10. Audit and attachment contracts, cleanup jobs (G19, 8 findings)   ⬜
```

## Findings

### Step 1: Media can be lost or restored wrongly (G1)

Decision: fix, together with step 2 (2026-12-26).
Recorded decisions to watch: a moderator restores a deleted advertisement from the history, and its photos are found by the moment of deletion.
Related open task: [improvement-021](improvement-021-attachment-concurrency-and-batching.md) (item D is wrong as written, see 8.5), [improvement-172](improvement-172-fault-injection-regression-tests-s3-db-sequencing.md).

| ID | Severity | Where | What to do |
|---|---|---|---|
| 8.1 | high | `attachment/.../AttachmentCleanupService.java:107`, `S3StorageService.java:64` | A changed public storage URL makes the nightly sweep delete every live file as an orphan. Make the sweep independent of the public address, or stop it when addresses do not match. |
| 8.2 | high | `attachment/.../AttachmentSnapshotService.java:105` | The media diff compares file names: a replacement of the same name records nothing and a later restore brings the old photo back. Compare the files themselves, not the names. |
| 8.5 | medium | `attachment/.../AttachmentRepository.java:114` | A restore revives every row with the same URL, so a re-added video appears twice. Revive one; correct the unique-URL item of 021 before it is taken. |
| 8.6 | medium | `attachment/.../AttachmentSnapshotRepository.java:98` | The age purge removes the newest snapshot of a live gallery, and later history is wrong. Keep it. |

### Step 2: Tests do not guard photo storage, its cleanup and its restore (G34)

Decision: fix, together with step 1 (2026-12-26).
Recorded decisions to watch: the gallery is committed to storage just before the database transaction commits; a deleted advertisement is restored with its photos; closed tasks 069, 090 and 266 fixed this code.
Related open task: [improvement-172](improvement-172-fault-injection-regression-tests-s3-db-sequencing.md), [improvement-021](improvement-021-attachment-concurrency-and-batching.md) (both near).

The cleanup job starts only on its schedule, so no browser scenario reaches it: cover it in Java tests.

| ID | Severity | Where | What to do |
|---|---|---|---|
| V4 | high | `AttachmentCleanupServiceTest.java:131` | `findExistingUrls` (`AttachmentRepository.java:208`) never runs against SQL; skipping soft-deleted rows would delete restorable files. Test it on the database. |
| V5 | high | `AttachmentCleanupServiceTest.java:49` | Any cutoff is accepted, so sweeping with "now" would delete uploads in progress (`AttachmentCleanupService.java:44`, `:102`). Assert the cutoff. |
| V6 | high | `S3StorageServiceTest.java:22` | `listByPrefix` (`S3StorageService.java:54-62`) is never tested; ignoring `uploadedBefore` would delete fresh uploads. Test the filter. |
| V7 | high | `AttachmentServiceTest.java:138` | Saved rows are never inspected: rows keeping temporary URLs would pass (`AttachmentService.java:160`). Assert the saved URLs. |
| V21 | medium | `AttachmentCleanupServiceTest.java:49` | The `temp/` listing is always empty, so never deleting stale temporary uploads goes unnoticed. Return old objects and assert their deletion. |
| V22 | low | `S3StorageServiceTest.java:59` | `delete()` is never verified, so wrong URL-to-key extraction would leave files (`S3StorageService.java:40-51`). Test `delete`. |
| V26 | medium | `AttachmentSnapshotServiceTest.java:56` | Previous URLs are always empty: swapped or wrong before and after lists, or a snapshot without a change, pass (`AttachmentSnapshotService.java:102-108`). Test the diff with previous URLs. |
| V53 | medium | `AttachmentGalleryTest.java:100` | Restore followed by new files could skip `restoreToUrls`, leaving removed photos (`AttachmentGallery.java:220-231`). Verify both calls. |
| V58 | low | `AdvertisementMediaToolsTest.java:42` | Upload bytes are not compared; a corruption that keeps a valid file header passes. Assert the bytes. |
| V66 | medium | `SnapshotRestoreServiceTest.java:113` | The gallery restore's returned snapshot id is discarded; null or an old id would pass (`SnapshotRestoreService.java:77-88`, reached through REST only). Assert it. |
| V76 | low | `AttachmentServiceTransactionTest.java:97` | Deletion of the stored file after a failed upload is never verified (`AttachmentService.java:98`). Verify it; a file name over 255 characters is one way to fail the insert (not run). |
| V119 | low | `AdvertisementSaveServiceTest.java:235` | On the form-save path the orphan warning on rollback is never verified (`AdvertisementSaveService.java:83`). Verify `registerOnRollback`. |

### Step 3: Stored photos keep camera metadata and stay public after deletion (G51)

Decision: fix (2026-12-26); the stored file is kept for a restore but must not stay public.
Recorded decisions to watch: the restore of a deleted advertisement with its photos needs the file kept, not public; the content-type validation decision (attachment) covers the content type only.
Related open task: [improvement-172](improvement-172-fault-injection-regression-tests-s3-db-sequencing.md) (near).

| ID | Severity | Where | What to do |
|---|---|---|---|
| 19.101 | high | `attachment/.../S3StorageService.java:32`, `:43`; `AttachmentService.java:78-95` | Photos and videos are published with the camera metadata, the place included. Remove it between validation and upload, keep orientation, recompute the length sent to storage and saved as `size`. No pass over stored files (never run in production). Check by a run whether a phone browser already strips the place. |
| 19.102 | medium | `attachment/.../AttachmentRepository.java:83,90`, `AttachmentCleanupService.java:62-92`, `scripts/utils/seaweedfs-s3-config.sh:25` | A deleted photo stays downloadable for up to 90 days. A private prefix does not work (public read covers the whole bucket): use a second, private bucket with the same key (move after commit, copy back on restore), covered by cleanup and sweep; URLs and `attachment_snapshot` stay. Also `docker-compose.seaweedfs.yml:34`, `scripts/k8s/run.sh:409`, `application-prod.yml:15`. |

### Step 4: Uploads: limits, parallel calls, long links (G11)

Decision: fix (2026-12-26).
Recorded decisions to watch: an invariant that a statement snapshot cannot protect is guarded by a transaction-scoped advisory lock (the pattern for 8.4); the gallery is committed just before the database transaction commits; closed task 196 set the size caps, closed tasks 069 and 266 the order of storage and database steps.
Related open task: [improvement-017](improvement-017-sync-s3-upload-in-request-thread.md) (take with this step), [improvement-021](improvement-021-attachment-concurrency-and-batching.md) (item F is X3), [improvement-172](improvement-172-fault-injection-regression-tests-s3-db-sequencing.md) (near X3).

| ID | Severity | Where | What to do |
|---|---|---|---|
| 7.10 | low | `marketplace-app/.../attachment/AttachmentGallery.java:322` | UI uploads have no rate or storage limit and the file is stored before the item count is checked. Check the count first; the storage cap goes to 017 (not written there yet). |
| 8.4 | medium | `orchestrator/.../AdvertisementMediaService.java:43`, `:65`, `:100` | Parallel REST media calls pass the 10-item limit, can store a wrong snapshot and leave a file on a deleted advertisement. Serialize them per advertisement. |
| 8.8 | medium | `app/.../AttachmentGallery.java:328` | Saving while a file still uploads loses it without a message. Block the save or tell the user. |
| 8.16 | low | `attachment/.../AttachmentVideoUtil.java:41` | A long Vimeo link is accepted, then the save fails. Accept and save it, or refuse it at input with a message. |
| 8.18 | low | `app/.../MediaItemUtil.java:17` | A `vimeo.com/<id>` page link is used as the frame address and probably does not play. Reproduce in a browser first, then use the player address. |
| 8.27 | medium | `SnapshotRestoreService.java:85`, `AdvertisementMediaService.java:55` | A gallery change does not raise the version, so a restore with `If-Match` deletes a photo added meanwhile. Raise it. |
| X3 | medium | `attachment/.../AttachmentService.java:168-171` | A failing storage delete during rollback stops the rest and hides the first error. Guard each delete and rethrow the first error; close the same item F in 021. |

### Step 5: Edits that lose text or block the form (G5)

Decision: fix (2026-12-26).
Recorded decisions to watch: after an edit the list replaces the one row in place instead of a full refresh (closed task 046); deleted categories stay visible on an entity, which X4 must keep.
Related open task: [improvement-276](improvement-276-stale-lists-after-changes-by-other-users.md) (near 8.17 and X2; X2 is fixed here).

| ID | Severity | Where | What to do |
|---|---|---|---|
| 8.7 | medium | `app/.../AdvertisementFormOverlayModeHandler.java:375` | After a save conflict "Discard changes" keeps the old version, so every next save is refused. Take the current version on discard. |
| 8.10 | medium | `orchestrator/.../AdvertisementSaveService.java:76` | Any edit removes a soft-deleted category or city from the advertisement for good. Keep it. |
| 8.17 | low | `app/.../ModerationView.java:138` | The queue shows "empty" after the last entry of the last page is decided. Fix with X2. |
| 8.19 | low | `app/.../ModerationView.java:181` | "Reported" shows when the text was written. Show the report time or correct the label. |
| 8.33 | high | `OverlayFormBinder.java:71` | After a failed save the form no longer counts as changed; closing it loses the text without a question. Keep it changed. |
| 8.34 | high | `AbstractEntityOverlay.java:59` | The breadcrumb link closes an edit form without asking and keeps the temporary uploads. Use the same check as closing. |
| 8.35 | medium | `BaseOverlay.java:41`, `:68` | Esc in the history overlay also cancels the form below. Only the top overlay reacts. |
| 8.36 | medium | - | 8.7 in three more forms: account (`AccountNameFormModeHandler`), provider profile (`ProviderProfileFormOverlayModeHandler`), category and city (`AbstractTaxonFormOverlayModeHandler`). Fix together with 8.7. |
| 8.37 | medium | `FeedbackPanel.java:203`, `FeedbackReplyPanel.java:113` | A review or reply edit in progress is lost when the list rebuilds. Keep the editor and its text. |
| 8.42 | low | `FeedbackPanel.java:323` | A version conflict on a review edit cannot be resolved in place. Give a way to take the current version. |
| X2 | low | `AdvertisementsView:203`, `ProvidersView:131`, `UserView:126`, `TimelineView:116`, `ModerationView:138` | Five views set the total after fetching the page, so a vanished last page stays empty. Count first or read again (the category and city pages are right). |
| X4 | low | `TaxonAssignmentService.java:58-64` | Soft-deleted categories can be assigned on create and update. Refuse there; a snapshot restore must still assign them. |
| 19.109 | low | `user/.../UserPreferencesRepository.java:84-98` | Unreadable settings give version 0, so each later save is refused. There is no version column: read `settings->>'version'` by its own query, or let the save replace an unreadable value. |

### Step 6: UI display and small behaviour (G31)

Decision: fix (2026-12-26); X1 goes to improvement-283.
Recorded decisions to watch: deep links and the stacked history overlay (8.38 and the other overlay findings).
Related open task: [improvement-276](improvement-276-stale-lists-after-changes-by-other-users.md), [improvement-283](improvement-283-e2e-and-scenario-page-findings-collector.md) (its node 1 is probably the symptom of X1).

| ID | Severity | Where | What to do |
|---|---|---|---|
| 8.38 | medium | `MainView.java:165`, `BaseOverlay.java:29` | An overlay opened from a direct link has no Esc and no scroll lock. Give it both. |
| 8.39 | medium | `TimeZoneUtil.java:21` | The first page of a session shows times in the server zone. Use the browser zone there too. |
| 8.40 | medium | `TimeZoneUtil.java:52` | After sign-in dates can be in another language than the page. Format with the page's locale. |
| 8.41 | medium | `FilterProcessor.java:76`, `SortProcessor.java:66` | The filter bar describes filters and sorting not applied yet. Describe the applied ones. |
| 8.43 | low | `AdvertisementsView.java:171` | A failed count keeps the overlay from closing. Close it and handle the failure. |
| 8.44 | low | `ModerationView.java:253` | An entry another moderator already handled stays on screen. Refresh the queue. |
| 8.45 | low | `TimelineView.java:120` | A failed load looks like an empty Timeline. Show the failure. |
| 8.46 | low | `SignUpDialog.java:86` | The dialog keeps the typed password after Cancel. Clear it. |
| 8.47 | low | `AbstractTaxonManagementView.java:282` | A failed restore shows the delete error text. Give restore its own text. |
| 8.48 | low | - | New or renamed categories and cities appear in the filters of both query blocks only after a reload. Refresh the options. |
| 8.49 | low | `QueryDateTimeField.java:56` | Clearing only the date filters by today. It may be intended: confirm the meaning before changing. |
| 8.50 | low | `AccountNameFormModeHandler.java:96` | A purged user row throws. Show a message. |
| 19.502 | low | `marketplace-app/.../QueryDateTimeField.java:60-61` | A "to" filter with a chosen time drops rows of that minute. Widen the end bound to the last microsecond of the minute. |
| 19.503 | low | `contact-spring-boot-starter/.../ContactRepository.java:90` | "Contact views (this month)" starts the month in the session zone (the JVM's). Name the zone in `date_trunc` (the cleanup zone or the viewer's, open) and test near a month start. |

### Step 7: History shows wrong authors and loses its baseline (G27)

Decision: fix (2026-12-26).
Recorded decisions to watch: the previous snapshot of the same type is picked in Java after the query and the history SQL stays domain-free (the fix changes this decision); history rows are ordered by row id; a snapshot schema version mismatch is logged and reading goes on; the attachment snapshot mapper decision lists only the unknown-properties setting.
Related open task: none.

| ID | Severity | Where | What to do |
|---|---|---|---|
| 13.1 | medium | `AuditReadService.java:105`, `AuditLogRepository.java:118` | A non-privileged user's history shows other people's changes as their own; the 100-row cap does the same for everyone. Take the previous state before the actor filter and the cap. |
| 13.2 | medium | `AuditLogRepository.java:99` | The age purge removes the only or previous state of a live entity: versions renumber and a later diff shows everything as new. Keep that baseline. |
| 8.29 | low | `AuditReadService.java:34`, `AuditQueryService.java:47` | History stops at 100 rows silently; an owner gets 403 for an older own snapshot. Show or page the rest and allow the own snapshot. |
| 19.108 | low | `attachment/.../AttachmentAutoConfiguration.java:44`, `AttachmentSnapshotRepository.java:87` | One attachment summary without `schemaVersion` fails the whole history tab or Timeline. Disable `FAIL_ON_NULL_FOR_PRIMITIVES` as the audit mapper does, with a test as in `AuditLogRepositoryTest`. |

### Step 8: Tests that would miss lost history, snapshots or settings (G40)

Decision: fix (2026-12-26).
Recorded decisions to watch: snapshot schema version; cleanups run in every instance and each has its case in one test; rejecting a review exists and is deliberately not exposed (T3).
Related open task: none.

| ID | Severity | Where | What to do |
|---|---|---|---|
| V31 | medium | `ConcurrentCleanupTest.java:133` | Audit cleanup could delete the recent entry and keep the expired one; only the count is asserted. Assert which row remains. |
| V33 | low | `integration-tests` `UserServiceTest.java:135`, `:145` | `never()` is empty: the audit provider is not stubbed. Stub it as available (`stubAuditPortAvailable`). |
| V34 | low | `UserPreferencesRepositoryTest.java:99-102` | Legacy settings are asserted with values equal to the fallback defaults. Use values that differ. |
| V35 | medium | `UserSettingsDtoTest.java:16` | A lost default for `feedbackPageSize` or `moderationPageSize` would load page size 0. Test both missing keys. |
| V52 | medium | `AuditableSnapshotSubtypesTest.java:28-32` | The round trip compares only the class, not the values. Compare values (before step 9). |
| V61 | medium | `marketplace-orchestrator` `FeedbackAccessServiceTest.java:37` | The history entries of flagging (review, reply) and of approving or rejecting a reply are unverified; approving or rejecting a review is checked for presence only. Assert the content. |
| V69 | low | `UserApiControllerTest.java:412` | A settings PATCH could drop `taxonPageSize` unseen (`UserApiController.java:234`). Assert it. |
| T3 | low | `FeedbackServiceTest.java:506-531` | Rejecting a review is not checked to delete its text (`FeedbackRepository.java:478`); reply text only indirectly. Assert both. |
| V86 | low | `UserRepositoryTest.java:153` | Soft delete could store no or a wrong `deleted_by`. Assert the column. |
| V87 | low | `TaxonServiceTest.java:119` | Restore's handling of `deleted_by` is unasserted and the comment says it is kept, while the repository clears it. Assert it and correct the comment. |
| V115 | low | `ProviderProfileSaveServiceTest.java:339` | Deletion history could lose contact channels or read them after deletion (`ProviderProfileSaveService.java:129-130`). Stub channels and assert them. |
| V126 | low | `SnapshotRestoreServiceTest.java:247` | Restoring settings could lose the taxon page size. Assert it. |
| V137 | low | `UserProfileServiceTest.java:273` | The feedback and moderation page size resolvers could read the wrong setting (`UserProfileService.java:96-103`). Test both. |

### Step 9: One shared comparison for the seven audit snapshots (G44)

Decision: fix, the new record goes to `core.model` (2026-12-26).
Recorded decisions to watch: the `api` package holds markers only (why the record is not put there); stable type names of snapshots stay true; the listing-types decision names the old helpers and needs an edit; closed tasks 084 and 207 made the present helpers.
Related open task: none.

| ID | Severity | Where | What to do |
|---|---|---|---|
| 16.1 | - | `platform-commons/.../audit/api/AuditableSnapshot.java:49-64` and the seven `*SnapshotDto` records | Each record compares its fields by hand. Each lists them once in `auditedFields()`; `diff` and `allFields` become default methods over a new `AuditedField` record next to `ChangeEntry`. Add `UserSnapshotDtoTest` and its row in `integration-tests/README.md`. Texts and order must not change. |

The report holds the code of this change under 16.1; it places `AuditedField` in `audit.api`, which the decision
above overrides. The change replaces findings 9.3 and 1.40 and most of 1.39, which sit in groups of improvement-290.

### Step 10: Audit and attachment contracts, cleanup jobs (G19)

Decision: fix (2026-12-26); 1.22 and 1.47 rejected as recorded audit decisions.
Recorded decisions to watch: the typed read of snapshot content through the audit port and domain hook; one starter offering several port interfaces; cleanups run in every instance and each has its case in one test; the merged activity hooks and the same-type previous snapshot (audit).
Related open task: none.

| ID | Severity | Where | What to do |
|---|---|---|---|
| 1.18 | medium | `AuditDomainHook.java:20`, `AuditDomainHookImpl.java:27` | Two hook methods are never called and the third needs no hook (about 65 lines). Remove, and update the audit records that describe the hook. |
| 1.19 | medium | `AttachmentAuditPort.java:15` | A second port with one consumer that already holds `AttachmentPort` (about 45 lines). Merge them. |
| 1.23 | medium | `AuditAutoConfiguration.java:50`, `AttachmentAutoConfiguration.java:57` | A scheduled cleanup is registered without `@EnableScheduling` and runs only because another module enables it. Enable it where registered. |
| 1.51 | low | `AuditDomainHook.java:16`, `CurrentActorHook.java:8` | Javadoc contradicts the wiring and is published into the SPI map. Correct it. |
| 1.61 | low | - | The same cleanup registration seven times, three jobs log twice (advertisement, contact, user at `UserCleanupService.java:34`). Share the registration, log once. |
| 1.63 | low | - | Repeated delete loops and `closeQuietly` in attachment cleanup, service and validator (about 33 lines). Share them. |
| 1.67 | low | `DefaultAuditPort.java:36`, `AuditReadService.java:57` | Four identical methods and uneven layering (about 22 lines). Fold them. |
| 1.68 | low | `AttachmentSnapshotRepository.java:117` | Hand-written array and set handling, also set reads in six repositories (about 25 lines). Use one shared way. |

Rejected, not to be done: 1.22 (computing the previous snapshot in SQL and again in Java is a recorded audit decision), 1.47 (the place of the enrich hook is a recorded audit decision)

## Related

- [review report](../completed/tasks/improvement-284-full-project-review-and-documentation-audit.md): the full
  evidence of every finding ID is there.
- Near open tasks: [improvement-021](improvement-021-attachment-concurrency-and-batching.md),
  [improvement-172](improvement-172-fault-injection-regression-tests-s3-db-sequencing.md),
  [improvement-017](improvement-017-sync-s3-upload-in-request-thread.md),
  [improvement-276](improvement-276-stale-lists-after-changes-by-other-users.md),
  [improvement-283](improvement-283-e2e-and-scenario-page-findings-collector.md) (takes X1).
- Tasks of the same series: 285 (scripts, tests, AI rules), 286 (libraries, infrastructure), 288 (protection before
  launch), 289 (missing tests and tools), 290 (cleanup).
- The review proposed to take test gap P10 (the unsaved-changes dialog of the advertisement, profile, category and
  settings forms, a group of 289) together with step 5.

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
