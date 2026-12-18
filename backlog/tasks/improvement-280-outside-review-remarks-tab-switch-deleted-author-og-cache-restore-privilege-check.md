# improvement-280: Outside review remarks: unsaved changes on a tab switch, deleted author label, OG cache, privilege check in restore

**Type:** improvement
**Module:** `marketplace-app` (`ui/views/main/header/account/AccountOverlay.java`, `ui/views/components/FeedbackPanel.java`, `config/seo/OgMetaRequestListener.java`), `marketplace-rest-api` (`api/FeedbackApiController.java`), `marketplace-orchestrator` (`services/AdvertisementRestoreService.java`, `services/AssistantWriteLimits.java`), `scripts/utils/wait-for-app.sh`, and from the second review `ui/views/main/header/account/AccountNameFormModeHandler.java`, `marketplace-rest-api` (`api/TaxonApiController.java`, the page parameter of the list controllers), `attachment-spring-boot-starter` (`services/S3StorageService.java`), `audit-spring-boot-starter` (`services/DefaultAuditPort.java`), `feedback-spring-boot-starter` (`services/FeedbackService.java`), the form overlays of `marketplace-app`
**Priority:** medium
**When:** independent, no blockers

## Current state

An outside review of the project listed small points. Each was checked against the code on 2026-12-15; what holds and what was not confirmed is in the tree below.

- Confirmed: `AccountOverlay` discards unsaved changes when another tab is selected, without asking (line 275; the Javadoc of the tab builder says so); closing the overlay asks.
- Confirmed: `FeedbackPanel` (line 261) and `FeedbackApiController` (line 229) read the author name with an empty default, and `author_id` of a feedback entry has no foreign key, so an author removed for good leaves an id with no name.
- Confirmed: the two caches of `OgMetaRequestListener` expire 5 minutes after a write and are never cleared, while the sitemap cache is cleared on every save and delete.
- Confirmed: `AdvertisementRestoreService.restore` checks the privilege before the transaction starts, not inside it.
- Not confirmed: the first load of the inactive tabs at start, the wording "today, try again tomorrow" of the assistant limits against a one-day window, a restore after the attachments were cleaned up, the time budget and the match of `"status":"UP"` in `wait-for-app.sh`, a very long client id as a key of the refused cache (the id is already limited to 2048 characters).
- A second outside review was checked against the code on 2026-12-18. Two real defects hold: the account name field accepts up to 255 characters while the database column and the REST request allow 100, and the REST request of a taxon translation has no length limit while the database allows 255 for the name and 2000 for the description. The other points are small and are listed in nodes 2.6 to 2.10. Not verified: what a user and an API client see when a too long value reaches the database.

## Why change

A user who edits a profile and clicks another tab loses the text without a warning. A review whose author was removed shows an empty name. A changed advertisement shows its old title in a shared link for up to 5 minutes. A privilege revoked in the moment between the check and the restore does not stop that restore.

## Expected benefit

No silent loss of typed text; a readable label for a removed author; shared links that follow a change at once; the restore decides on the privilege inside its own transaction.

## Approach

- **Tab switch:** ask as the close button does, or keep the typed values per tab; the choice is made against the confirm dialog the overlay already uses.
- **Deleted author:** one fallback label shared by the panel and the REST response, translated in both languages.
- **OG cache:** clear the two caches on save and delete of an advertisement or provider profile, the way the sitemap cache is cleared.
- **Restore privilege:** check inside the transaction callback; whether a strict guarantee against a concurrent role change is needed is decided separately.
- Each remark marked "check first" is verified by reading or by a measurement before any change; a remark that does not hold is closed with that result.

## Structure and status

```text
280 Outside review remarks
├─ 1. Confirmed in the code
│   ├─ 1.1 Unsaved changes survive a tab switch of the account overlay   ⬜
│   ├─ 1.2 A removed author shows a label, not an empty name (panel and REST response)   ⬜
│   ├─ 1.3 The OG caches are cleared when an advertisement or a provider profile changes   ⬜
│   ├─ 1.4 The privilege check of the restore runs inside the transaction   ⬜
│   ├─ 1.5 The account name field of the UI takes at most the 100 characters the database and the REST request allow, message in both languages, covered by a Playwright check   ⬜
│   └─ 1.6 The REST request of a taxon translation limits the name to 255 and the description to 2000 characters and answers 400 beyond them, covered by a REST test   ⬜
├─ 2. To verify first, change only if it holds
│   ├─ 2.1 Inactive tabs load their data only when first shown (trace the queries at the first load of an administrator)   ⬜
│   ├─ 2.2 The wording of the assistant limits matches the window of the limiter (rolling or calendar)   ⬜
│   ├─ 2.3 A restore after the attachment cleanup: the rule or the message   ⬜
│   ├─ 2.4 `wait-for-app.sh`: real time budget and a match on the top-level status only; the helper is called by nothing but its own test, so decide whether the deploy pipeline uses it or it is removed   ⬜
│   ├─ 2.5 Key of the refused client-id cache   ⬜
│   ├─ 2.6 The extension taken from the uploaded file name in the S3 key: whether a name with a slash or dots can reach another folder of the storage, then limit it to letters and digits   ⬜
│   ├─ 2.7 Two cards of one form overlay carry the same test id `overlay-form-card` (advertisement and provider profile forms): whether a test meets it, then one id per card   ⬜
│   ├─ 2.8 The page parameter has `@Min(0)` only in the audit controller: the same limit in every list controller, so the schema shows it   ⬜
│   ├─ 2.9 `DefaultAuditPort.resolveActor` falls back to the current actor although every capture method takes a non-null actor: check all capture methods, then remove the fallback   ⬜
│   ├─ 2.10 `FeedbackService` looks the author name up twice for one moderation queue page (list and count): check the body of the lookup, then share the result   ⬜
│   ├─ 2.11 The date fields of the query blocks carry the same test ids (`query-created-start` and the three others) in every tab, and all tabs are in the page at once: whether an area prefix on the ids is worth it, as the tests already narrow by the query block   ⬜
│   └─ 2.12 The Tab trap of the overlays (`FocusTrapUtil`) does not see key presses inside a cross-origin iframe: reproduce it with an embedded YouTube video, then fix it (focus guards or a document-level focus check) and cover it with a Playwright step   ⬜
├─ 3. Not taken: the duplicated pass decoder (deliberate, covered by the parity test), the factory boilerplate (accepted cost), `updated_at` without a default in the advertisement and provider profile tables (the recently-changed index sorts nulls last, so the column is nullable on purpose)
└─ 4. Closing the task (Operational notes, full suite, move to completed, BACKLOG row, archive, counters)   ⬜
```

## Related

- [improvement-279](improvement-279-e2e-test-refactoring-and-selective-runs.md): the tests this task adds or changes follow it.
- The decision records of the marketplace-app module (find them through `.claude/nav/adr-index.md`): the account overlay and the cache of the sitemap.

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
