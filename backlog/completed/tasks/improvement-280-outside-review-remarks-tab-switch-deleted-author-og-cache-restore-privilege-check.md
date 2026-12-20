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

- **Execution groups** (order B, E, D, C, A, F, then node 4; each group runs only its own tests, the full suite runs once at node 4):
  - **A. Account and form overlays (UI):** 1.1, 1.5, 2.7, 2.11, 2.12, 1.9; Playwright scenarios of the account and form overlays plus `marketplace-app` unit tests.
  - **B. REST and orchestrator (no UI):** 1.4, 1.6, 2.2, 2.3, 2.5, 2.8; unit tests of `marketplace-rest-api` and `marketplace-orchestrator`, a REST test for the 400 answer; no Playwright.
  - **C. Feedback author:** 1.2, 2.10; feedback unit and integration tests plus one Playwright feedback scenario.
  - **D. OG cache:** 1.3; `marketplace-app` unit tests; no Playwright.
  - **E. Starters:** 2.6, 2.9; unit and integration tests of `attachment-spring-boot-starter` and `audit-spring-boot-starter`.
  - **F. Script and trace:** 2.4 with the test of the script; 2.1 is a query trace only, no tests.
- **Group A plan (studied 2026-12-19, 1.1, 1.5, 2.7, 2.13 approved and written):**
  - 1.1: the tab listener of `AccountOverlay` asks with the existing unsaved-changes dialog when the form is dirty: it puts the selection back to the previous tab, then `EntityOverlaySupport.handleCancel(true, ...)` discards and switches. Keeping typed values per tab is rejected: it adds retained form state that closing the overlay does not have. Playwright step in the name-edit flow.
  - 1.5: the name field and its validator in `AccountNameFormModeHandler` use `SignUpDto.NAME_MAX_LENGTH` (the REST request already does); the length message takes the number as `{0}` in both languages. The field limit makes the message unreachable by typing, so Playwright checks the `maxlength` attribute.
  - 2.7, 2.11: close without change: the tests narrow by `filter`, `first` or the query block, and the locator decision asks to narrow before adding an id.
  - 2.12: reproduce first with a Playwright step (embedded video in the lightbox with the stubbed YouTube page); the fix is proposed after the measurement, since the trap also has to leave dialogs opened above the overlay alone.
  - 2.13: the four literals of `LocaleTranslationForm` become the `TaxonTranslationDto` constants.

## Structure and status

```text
280 Outside review remarks
├─ 1. Confirmed in the code
│   ├─ 1.1 Unsaved changes survive a tab switch of the account overlay   ✅ 2026-12-19 the tab switch with an unsaved name asks first (Keep editing keeps the form, Discard opens the tab); the step of spec 02 passes, 19 of 19
│   ├─ 1.2 A removed author shows a label, not an empty name (panel and REST response)   ✅ 2026-12-19 an author without a resolved name (account purged, or no user module) has a null authorName in the moderation queue and the REST response; the panel and the moderation view show "Unknown user"; the label itself is covered by the moderation view unit test only, since e2e cannot produce a purged account
│   ├─ 1.3 The OG caches are cleared when an advertisement or a provider profile changes   ✅ 2026-12-18 both caches are cleared after every change that touches an advertisement or a provider profile
│   │   ├─ 1.3.1 the generic `OgMetadataCache<T>` in the orchestrator's `util` package holding only the cache, with two named instances (`advertisementOgCache`, `providerProfileOgCache`) declared in the autoconfiguration and taken by their generic type in the consumers   ✅ 2026-12-18 `util/OgMetadataCache<T>` with no dependencies (`find(id, loader)`, `invalidate`, `invalidateAll`), two `@Bean` instances taken by their generic type; 6 unit tests, and the application context starts with both (22 start-up tests)
│   │   ├─ 1.3.2 `OgMetaRequestListener` reads through it and the application drops its Caffeine dependency   ✅ 2026-12-18 the listener reads through both caches; the Caffeine dependency is gone from the application pom; 21 listener tests
│   │   ├─ 1.3.3 Save, delete and restore services and the REST advertisement gallery reset the entry after the transaction   ✅ 2026-12-18 `save`, `delete`, `restore` and the three gallery methods reset the entry after the transaction; the tests verify each reset and none on refusal
│   │   ├─ 1.3.4 The user profile save resets the provider profile entries   ✅ 2026-12-18 `UserProfileService.save` resets all provider profile entries after the account save; the test verifies it and no reset on refusal
│   │   ├─ 1.3.5 `marketplace-orchestrator.md` describes the cache class, its two named instances and the `util` package   ✅ 2026-12-18 the rules file of the module describes the cache class, its two instances and the packages
│   │   └─ 1.3.6 The deep-link decision record is updated through the decision command   ✅ 2026-12-19 item 2 of the deep-link decision record names the generic cache and its resets, written through the decision command
│   ├─ 1.4 The privilege check of the restore runs inside the transaction   ✅ 2026-12-18 inside `tx.executeWithoutResult`; test checks the order and that nothing else is touched on refusal
│   ├─ 1.5 The account name field of the UI takes at most the 100 characters the database and the REST request allow, message in both languages, covered by a Playwright check   ✅ 2026-12-19 the field takes `SignUpDto.NAME_MAX_LENGTH` (100), the step of spec 02 checks `maxlength="100"`; passes
│   ├─ 1.6 The REST request of a taxon translation limits the name to 255 and the description to 2000 characters and answers 400 beyond them, covered by a REST test   ✅ 2026-12-18 `TaxonTranslationDto.NAME_MAX_LENGTH`/`DESCRIPTION_MAX_LENGTH` and `@Size` on the request; 4 REST tests (255/2000 pass, 256/2001 give 400)
│   ├─ 1.7 The exceptions of the orchestrator services (`AccessDeniedException`, `AdvertisementOwnerDeletedException`) move from `services` to their own package `org.ost.orchestrator.exception`   ✅ 2026-12-18 `AccessDeniedException` and `AdvertisementOwnerDeletedException` live in `org.ost.orchestrator.exception`; all three sub-steps done
│   │   ├─ 1.7.1 The two classes move with `git mv`, their package line changes, and every use is fixed: 24 files import them from `services` today (`marketplace-app` 8, `marketplace-rest-api` 11, `integration-tests` 5) and 22 files of the orchestrator use them without an import because they share the package   ✅ 2026-12-18 both classes moved with `git mv` to `org.ost.orchestrator.exception`; 24 import lines in 21 files of the other modules fixed, and 20 orchestrator files that shared the package got an import
│   │   ├─ 1.7.2 `marketplace-orchestrator.md` names the package beside `services`, `spi` and `util`   ✅ 2026-12-18 the rules file of the module names four packages: `services`, `spi`, `util` and `exception`
│   │   └─ 1.7.3 Compilation of the reactor and the unit tests of the orchestrator and `ArchitectureRulesTest` pass; the Spring `AccessDeniedException` is never replaced   ✅ 2026-12-18 26 test classes pass (204 orchestrator, 256 REST adapter, 58 application tests, 0 failures); the module of the integration tests compiled and its 22 start-up tests ran; the Spring `AccessDeniedException` is untouched
│   ├─ 1.8 Decide whether every in-memory cache of the application moves to the Spring cache abstraction (`@Cacheable` and `@CacheEvict` over one `CaffeineCacheManager`); study only, nothing is changed before the decision   ✅ 2026-12-20 6 of 6
│   │   ├─ 1.8.1 The measured sketch for the two Open Graph caches is the starting point: the cache class and its test (149 lines), 6 cache fields and 8 explicit `invalidate` calls go; 9 annotations, 2 lookup services, a cache manager, a constants class and a dependency come; the unit tests of the reset become Spring-context tests   ✅ 2026-12-20 answered: the annotations were shown as a draft and not taken
│   │   ├─ 1.8.2 The other in-memory caches checked against it: the sitemap (15 minutes, one entry, explicit reset), the three client-document caches of the sign-in server (different lifetimes, in a starter that cannot see the orchestrator) and the in-memory counter (window taken from each limit definition)   ✅ 2026-12-20 checked: the sign-in caches and the counter stay as they are, the sitemap moves to the shared class
│   │   ├─ 1.8.3 Open points: the project rule "explicit over implicit" against a reset that lives in an annotation, the explicit reset of the sitemap cache as precedent, one lifetime per cache in a single manager, where each module would get the abstraction from; the outcome is a decision record or a closed note   ✅ 2026-12-20 decided by the owner: no Spring cache annotations; recorded in the decision record of the Open Graph lookup
│   │   ├─ 1.8.4 The public content caches in the orchestrator package `cache`: `PublicContentCache`, `PublicContentCacheConfig` and `PublicContentCacheInvalidator`, with their tests; a photo change now also rebuilds the sitemap   ✅ 2026-12-20 unit and integration tests and the full Playwright run (92, 6 skipped) passed
│   │   ├─ 1.8.5 After the plan review: the caches are told after the commit, the sitemap entry is dropped by its key; the dependency comment of the orchestrator brought up to date   ✅ 2026-12-20 unit, integration and the full Playwright run pass
│   │   └─ 1.8.6 The two decision records and the orchestrator rule file describe the new caches; an older gap stays: a profile preview loading while its user is saved can keep the old name for up to 5 minutes   ✅ 2026-12-20
│   ├─ 1.9 The name edit form of the account refuses a name made only of spaces, as sign-up and the REST request do (@NotBlank); found while checking 1.5; group A, covered by a Playwright check   ✅ 2026-12-19 reproduced first (the step of spec 02 failed on a name of spaces), then an `isBlank` validator after `asRequired`; the step passes
│   ├─ 1.10 The message `user.dialog.validation.name.length` takes its limit as `{0,number,#}` in both languages, as the category and city messages do (code review finding)   ✅ 2026-12-19 `{0,number,#}` in both files; spec 02 passes
│   ├─ 1.11 The tab listener of `AccountOverlay` carries a one-line comment naming why the revert of the tab ends at the equal-section check (code review finding)   ✅ 2026-12-19 one comment line above the revert; no flag added; spec 02 passes
│   ├─ 1.12 The category and city forms refuse a name or a description made only of spaces under the field, as the account name does (`LocaleTranslationForm.bindValidation`: required and length only today; the server already refuses a blank one after Save); group A, covered by a Playwright check   ✅ 2026-12-20 `isBlank` validators for the name and the description, the messages are the existing required ones; two steps of spec 03 (category and city form) pass, 15 passed; the gap was not reproduced on the old code first, as it was for 1.9
│   ├─ 1.13 A single-line text (a name, a title, a label, a pasted address) is stored with the whitespace at its ends stripped, through one utility in `marketplace-orchestrator` called at the entry of its services, as the checks of rights are placed there (improvement-111); a password, a description and any multi-line text stay as typed (a password is hashed as typed by an earlier decision); a field with a strict pattern keeps refusing a padded value   ✅ 2026-12-20 10 of 10
│   │   ├─ 1.13.1 The utility `TextNormalizationUtil` in `org.ost.orchestrator.util`: `stripEdges` for a required text and `stripEdgesOrNull` for an optional one, both with `strip()`; its unit test beside `OgMetadataCacheTest`   ✅ 2026-12-20 `TextNormalizationUtil` in `org.ost.orchestrator.util`, 6 unit tests pass
│   │   ├─ 1.13.2 User: `UserProfileService.save` and `register` strip the name; the `trim()` of `UserService.register` in the starter goes, so one place holds the rule; unit tests, the registration tests of the starter checked   ✅ 2026-12-20 the name is stripped in `UserProfileService.save` and `register`; the `trim()` of the user starter is gone; 2 unit tests; the 1720 integration tests pass
│   │   ├─ 1.13.3 Taxon: `TaxonCatalogService.create` and `update` strip the name of every locale, the description stays as typed; unit tests   ✅ 2026-12-20 the name of every locale is stripped in `TaxonCatalogService.create` and `update`, the description stays as typed; 2 unit tests
│   │   ├─ 1.13.4 Advertisement: `AdvertisementSaveService.save` strips the title; unit test   ✅ 2026-12-20 the title is stripped in `AdvertisementSaveService.save`; unit test
│   │   ├─ 1.13.5 API key: `ApiKeyManagementService.create` strips the label through the optional method; unit test   ✅ 2026-12-20 the label is stripped through the optional method; unit test
│   │   ├─ 1.13.6 Attachment: `AttachmentMediaService.addVideo` and `addVideoTemp` strip the address (a pasted address with a space at the end is refused today); unit test   ✅ 2026-12-20 the address is stripped in `AttachmentMediaService.addVideo` and `addVideoTemp`; 2 unit tests (the class had none)
│   │   ├─ 1.13.7 Not changed, checked: a password (as typed), descriptions, the `about` text, a comment, the contact fields of the provider profile and the contact (phone, Telegram, Viber) which keep refusing a padded value by their patterns   ✅ 2026-12-20 checked: a password is hashed as typed (covered by its own test), the phone, Telegram and Viber fields have anchored patterns, the other texts are left as typed
│   │   ├─ 1.13.8 In `.claude/rules/marketplace-orchestrator.md` the sentence about the `util` package says the instances, if any, are declared in the autoconfiguration, and a new item names `TextNormalizationUtil` and the services that call it; no line in the class-patterns rules, the rule has one home   ✅ 2026-12-20
│   │   ├─ 1.13.9 The decision recorded by changing the orchestrator's record on the rules of the service boundary, not by a new record: its title names text normalization, its Decision is a list without the enumerations of services, a new `Text` item, a Context sentence, a rejected alternative, a History line; the architecture files and the index regenerated   ✅ 2026-12-20
│   │   └─ 1.13.10 The advertisement title field shows the required-title message under the field for a title of only spaces; today the save is refused by the port's validation and shown as a notification. One validator as on the profile name field, and a Playwright step. Nothing else changes: `@NotBlank` already refuses every text that `strip` would empty (checked in the validator's code), so the code review finding about wide whitespace does not hold. Approved by the owner   ✅ 2026-12-20 full Playwright passed
│   └─ 1.14 A list request with a wrong filter is answered with the errors per field again (code review finding: the limit on the page number sends these errors to another handler, which joins them into one message). Approved by the owner   ✅ 2026-12-20 5 of 5
│       ├─ 1.14.1 `ApiExceptionHandler.handleMethodValidation`: when the failed parameters include an object with field errors, answer `ValidationErrorResponse` (a failed plain parameter under its name), otherwise the joined message as now; the field map is built by one private method shared with `handleValidation`; both answer types named for the 400 in the API description   ✅ 2026-12-20 unit, integration and Playwright tests passed
│       ├─ 1.14.2 Tests: the handler unit test, one integration request with a title filter of 256 characters on the advertisement list, the same request as a Playwright test in `09-rest-api-swagger.spec.js`   ✅ 2026-12-20 all three pass
│       ├─ 1.14.3 The decision record of the list filters names both validation exceptions, through `/record-decision`   ✅ 2026-12-20
│       ├─ 1.14.4 Not changed, checked: an author without a name cannot have a provider profile (a user who owns a profile is never removed), a name over 100 characters was never storable, the raised meta line of a card keeps the e-mail hint of the author   ✅ 2026-12-20
│       └─ 1.14.5 Documentation sync of the uncommitted changes: the invalidator class comment, the `cache` package in the orchestrator README, the headers of the two changed Playwright files; with it the import order of `ApiExceptionHandler`. Approved by the owner   ✅ 2026-12-20 approved by the owner and applied
├─ 2. To verify first, change only if it holds
│   ├─ 2.1 Inactive tabs load their data only when first shown (trace the queries at the first load of an administrator)   ✅ 2026-12-20 3 of 3
│   │   ├─ 2.1.1 Measure: the statement log of the database is turned on for one run of the setup test (administrator sign-in and first page), then turned off   ✅ 2026-12-20 measured with the setup test; the statement log is off again
│   │   ├─ 2.1.2 Count the statements of the first page by the view they serve and compare with the views that build at start (they are injected into the main view and load in their init)   ✅ 2026-12-20 holds: the first page of an administrator runs the list or count queries of Providers, Users, Timeline, Moderation and Reference Data besides the visible Advertisements; an anonymous visitor runs those of the hidden Providers tab
│   │   └─ 2.1.3 A view behind a tab loads when its tab is selected, not in `init()` (owner's choice: in this task): `MainView` runs one action per tab from a map; every view behind a tab reloads on each selection of its tab through `refreshOnTabSelect` (Timeline by an explicit method instead of its `setVisible` override), with no load-once flag; `TimelineViewTest` follows, the Users and taxon lists get a test each; the View Pattern of the module rules, the `new-domain` command and the decision record of the Timeline tab follow; the filter options of a hidden tab still load at page build (out of this node); proved by the unit and integration tests, the same measurement and the full Playwright run   ✅ 2026-12-20 unit and 1720 integration tests pass, the full Playwright run passes (92, 6 skipped); measured again: the first page of an administrator runs only the Advertisements list and count and the filter options of Advertisements and of the hidden Providers tab (6 statements instead of 16)
│   ├─ 2.2 The wording of the assistant limits matches the window of the limiter (rolling or calendar)   ✅ 2026-12-18 does not hold: the window is a fixed 24 hours from the first count, so "try again tomorrow" is right; Retry-After is the whole window by design (upper bound); no change
│   ├─ 2.3 A restore after the attachment cleanup: the rule or the message   ✅ 2026-12-18 does not hold: attachment and advertisement cleanup share one cron and one retention counted from the same deletion moment, and the attachment delete re-checks the retention; a restore after the purge fails as a stale write; no change
│   ├─ 2.4 `wait-for-app.sh`: real time budget and a match on the top-level status only; the helper is called by nothing but its own test, so decide whether the deploy pipeline uses it or it is removed   ✅ 2026-12-20 no change (the test of the helper passes, 5 of 5): the Playwright runner calls the helper in two places (since improvement-274); the anonymous readiness probe answers only the top-level status and `curl -f` refuses a 503; the time limit counts iterations on purpose (clock jumps), so a hanging probe can double it; the deploy removes the container before it starts one, so its wait on the log line is sound
│   ├─ 2.5 Key of the refused client-id cache   ✅ 2026-12-18 `CimdClientIdUrl.isTooLong`; `findByClientId` refuses an id over 2048 characters with a warning before any cache, fetch permit or store lookup; integration test added; the two negative caches against the draft are entry 53 of improvement-133
│   ├─ 2.6 The extension taken from the uploaded file name in the S3 key: whether a name with a slash or dots can reach another folder of the storage, then limit it to letters and digits   ✅ 2026-12-18 `extractExtension` keeps only a dot and up to 10 letters or digits, else no extension; a name with a slash or dots could not leave its folder, the defect was the unfiltered extension in the key and the public URL; unit test added
│   ├─ 2.7 Two cards of one form overlay carry the same test id `overlay-form-card` (advertisement and provider profile forms): whether a test meets it, then one id per card   ✅ 2026-12-19 the form cards are named groups (`OverlayFormCard`), tests find them by role and name, the shared test id is gone; build green, specs 02, 04 and 06 pass in the full run
│   ├─ 2.8 The page parameter has `@Min(0)` only in the audit controller: the same limit in every list controller, so the schema shows it   ✅ 2026-12-18 `@Min(0)` on `page` in the 5 remaining list controllers; REST test `page=-1` gives 400; negative page was already 400 through `PageRequest`, the gain is the schema bound and one message
│   ├─ 2.9 `DefaultAuditPort.resolveActor` falls back to the current actor although every capture method takes a non-null actor: check all capture methods, then remove the fallback   ✅ 2026-12-18 the fallback and the `CurrentActorHook` dependency of `DefaultAuditPort` removed; the hook stays for the attachment starter; the audit decision record and the two rules lines that named actor resolution are corrected (2026-12-19)
│   ├─ 2.10 `FeedbackService` looks the author name up twice for one moderation queue page (list and count): check the body of the lookup, then share the result   ✅ 2026-12-18 holds as measured, no change: the lookup is one query on the account table, run once for the list and once for the count and only when the author name filter is set; the list-and-count pair mirrors the advertisement port by a recorded decision of the module, so sharing the result would mean one port method for both, against that convention
│   ├─ 2.11 The date fields of the query blocks carry the same test ids (`query-created-start` and the three others) in every tab, and all tabs are in the page at once: whether an area prefix on the ids is worth it, as the tests already narrow by the query block   ✅ 2026-12-19 no change: every use of the ids goes through `setDateRange`, which narrows by the query block; duplicate test ids are allowed by the recorded convention and chaining comes before a new id
│   ├─ 2.12 The Tab trap of the overlays (`FocusTrapUtil`) does not see key presses inside a cross-origin iframe: reproduce it with an embedded YouTube video, then fix it (focus guards or a document-level focus check) and cover it with a Playwright step   ✅ 2026-12-20 moved to [improvement-281](../../tasks/improvement-281-replace-the-custom-attachment-gallery-and-lightbox-with-a-maintained-component-or-drop-the-embedded-iframe.md) (node 3.7) with the other gallery work; the reproduction is kept there
│   │   ├─ 2.12.1 Reproduce: the Tab and Shift+Tab loop that spec 05 runs on the video lightbox (one local helper, shared) runs on the YouTube lightbox too; expected to fail with the focus outside the lightbox, the measured element is recorded   ✅ 2026-12-19 reproduced: with focus on a button inside the cross-origin embed (an empty embed page has nothing to focus, so the test serves one button), the next Tab leaves the lightbox, `document.activeElement` is the `BODY` (`focus after Tab`, expected inside, received `outside: BODY`); fails on both attempts; the video lightbox step with the extracted helper passes; the red step was taken out of spec 05 afterwards so that the suite stays green, its code and result are in improvement-281
│   │   ├─ 2.12.2 Fix by the measurement, after the options are put to the owner (focus guards, a document-level focus check, an inert background, the iframe taken out of the tab order)   ✅ 2026-12-20 moved to improvement-281 (node 3.7)
│   │   └─ 2.12.3 The same step passes after the fix; spec 05 and the other specs that open a lightbox pass   ✅ 2026-12-20 moved to improvement-281 (node 3.3)
│   └─ 2.13 The name and description fields of `LocaleTranslationForm` take their limits from `TaxonTranslationDto.NAME_MAX_LENGTH` and `DESCRIPTION_MAX_LENGTH` (added by 1.6) instead of the numbers 255 and 2000; group A, no behaviour change   ✅ 2026-12-19 the fields and the four messages take the limits of the DTO constants; the full Playwright run passes (90 passed, spec 03 included in the green rerun)
├─ 3. Not taken: the duplicated pass decoder (deliberate, covered by the parity test), the factory boilerplate (accepted cost), `updated_at` without a default in the advertisement and provider profile tables (the recently-changed index sorts nulls last, so the column is nullable on purpose)
├─ 4. Closing the task (Operational notes, full suite, move to completed, BACKLOG row, archive, counters)   ✅ 2026-12-20 unit, integration and full Playwright runs pass; the two leftovers are in the deferred list
└─ 5 Plan review on the owner's request ✅ 2026-12-19 5 of 5
    ├─ 5.1 Rule "Plan review on request", `plan-approval-reviewer` agent (reading by Haiku helpers), `/review-plan` command, index rows, regenerated architecture map   ✅ 2026-12-19 written, the plan is shown with one question and the review runs only when the owner asks
    ├─ 5.2 Verify in a new session that the hook lets the `plan-approval-reviewer` dispatch through without a prompt and still asks for any other   ✅ 2026-12-19 dropped: the hook exception is removed, the owner's request for the review is the approval of the dispatch
    ├─ 5.3 Record the decision with /record-decision, describing the flow the owner chooses   ✅ 2026-12-19 recorded as a new decision of the tooling folder: a plan review runs on the owner's request, with a work table of evidence that the author spot-checks
    ├─ 5.4 The plan review proves its work: mandatory checks, a work table with evidence, a spot-check of the quotes by the author (agent, `/review-plan`, command README row, Approval Rule paragraph)   ✅ 2026-12-19 two later plan reviews showed the work table with evidence and the author's spot-check of the quotes; the agent was sent back once for two checks it had done in part (ADR index, best practices) and then did them in full; the rule of a search without truncation was not exercised in these runs
    └─ 5.5 The hook exception for the `plan-approval-reviewer` dispatch matched text over the whole input (code review finding)   ✅ 2026-12-19 dropped with the exception: `settings.json` is back to its committed state and the four sentences saying the dispatch needs no approval now say the owner's request is the approval
```

## Related

- [improvement-279](../../tasks/improvement-279-e2e-test-refactoring-and-selective-runs.md): the tests this task adds or changes follow it.
- The decision records of the marketplace-app module (find them through `.claude/nav/adr-index.md`): the account overlay and the cache of the sitemap.

## Operational notes
- token_cost_review: 2819261
- token_cost_research: n/a
- token_cost_verification: 381286
- review_signal_ratio: 3 / 6
- context_loading_task_type: n/a
- context_loading_consulted: n/a
- context_loading_matched: n/a
- flows_situation: n/a
- flows_chosen: n/a
- flows_matched: n/a
- haiku_decomposition_used: yes
- haiku_decomposition_dispatch_count: 74
- haiku_decomposition_rework_needed: 7 / 74
- adrs_referenced: ADR-108 (marketplace-app), ADR-080 (marketplace-app), ADR-076 (marketplace-app), ADR-059 (marketplace-app), ADR-011 (marketplace-orchestrator), ADR-007 (.claude), ADR-001 (audit-spring-boot-starter), ADR-007 (marketplace-orchestrator), ADR-018 (marketplace-app)

### Agent calls
- taxon translation length limits | subagent_type=general-purpose model=haiku | tokens=82253 | tool_uses=8 | duration_s=54 | mode=background | batch=B1
- Min(0) on page parameters | subagent_type=general-purpose model=haiku | tokens=84461 | tool_uses=18 | duration_s=69 | mode=background | batch=B1
- client id length guard, first attempt (stopped to ask for approval, no edit made) | subagent_type=general-purpose model=haiku | tokens=73603 | tool_uses=4 | duration_s=39 | mode=background | batch=solo
- warning line for the over-long client id refusal | subagent_type=general-purpose model=haiku | tokens=55989 | tool_uses=3 | duration_s=42 | mode=background | batch=solo
- node 2.5 status and notes update | subagent_type=general-purpose model=haiku | tokens=65305 | tool_uses=6 | duration_s=74 | mode=background | batch=solo
- wording fix of node 2.5 | subagent_type=general-purpose model=haiku | tokens=59012 | tool_uses=3 | duration_s=17 | mode=background | batch=solo
- audit actor fallback removal | subagent_type=general-purpose model=haiku | tokens=87719 | tool_uses=21 | duration_s=49 | mode=background | batch=B2
- extension limit and its test | subagent_type=general-purpose model=haiku | tokens=67337 | tool_uses=7 | duration_s=41 | mode=background | batch=B2
- class Javadoc of the audit port | subagent_type=general-purpose model=haiku | tokens=50691 | tool_uses=3 | duration_s=25 | mode=background | batch=solo
- group E test-run note | subagent_type=general-purpose model=haiku | tokens=54113 | tool_uses=3 | duration_s=27 | mode=background | batch=solo
- cache constants in the Open Graph service | subagent_type=general-purpose model=haiku | tokens=66193 | tool_uses=5 | duration_s=48 | mode=background | batch=B3
- split two absent-entry tests | subagent_type=general-purpose model=haiku | tokens=71191 | tool_uses=4 | duration_s=52 | mode=background | batch=B3
- real user record in the restore test | subagent_type=general-purpose model=haiku | tokens=71043 | tool_uses=7 | duration_s=68 | mode=background | batch=B3
- abstract cache class and two components | subagent_type=general-purpose model=haiku | tokens=76344 | tool_uses=7 | duration_s=65 | mode=background | batch=B4
- rules line and node 1.3.1 | subagent_type=general-purpose model=haiku | tokens=81099 | tool_uses=5 | duration_s=55 | mode=background | batch=B4
- provider profile consumers of the cache | subagent_type=general-purpose model=haiku | tokens=104232 | tool_uses=21 | duration_s=212 | mode=background | batch=B4
- advertisement consumers of the cache | subagent_type=general-purpose model=haiku | tokens=115681 | tool_uses=24 | duration_s=224 | mode=background | batch=B4
- listener reads through the caches | subagent_type=general-purpose model=haiku | tokens=92382 | tool_uses=19 | duration_s=234 | mode=background | batch=B4
- cache class moved to the util package, two named beans | subagent_type=general-purpose model=haiku | tokens=78599 | tool_uses=18 | duration_s=176 | mode=background | batch=B5
- advertisement consumers take the named bean | subagent_type=general-purpose model=haiku | tokens=109857 | tool_uses=24 | duration_s=166 | mode=background | batch=B5
- provider profile consumers take the named bean | subagent_type=general-purpose model=haiku | tokens=102165 | tool_uses=17 | duration_s=130 | mode=background | batch=B5
- listener takes the named beans | subagent_type=general-purpose model=haiku | tokens=72353 | tool_uses=7 | duration_s=87 | mode=background | batch=B5
- rules for three packages | subagent_type=general-purpose model=haiku | tokens=84160 | tool_uses=11 | duration_s=107 | mode=background | batch=B5
- node 1.7 written to the task | subagent_type=general-purpose model=haiku | tokens=59142 | tool_uses=6 | duration_s=47 | mode=background | batch=solo
- exceptions moved inside the orchestrator | subagent_type=general-purpose model=haiku | tokens=106664 | tool_uses=55 | duration_s=160 | mode=background | batch=B6
- exception imports in the other modules | subagent_type=general-purpose model=haiku | tokens=104944 | tool_uses=47 | duration_s=155 | mode=background | batch=B6
- qualifier removal on the cache fields | subagent_type=general-purpose model=haiku | tokens=103931 | tool_uses=23 | duration_s=122 | mode=background | batch=B7
- rules and node text for the generic type | subagent_type=general-purpose model=haiku | tokens=61022 | tool_uses=7 | duration_s=57 | mode=background | batch=B7
- orchestrator label and names (stopped and reverted, the owner rejected the design) | subagent_type=general-purpose model=haiku | tokens=n/a | tool_uses=n/a | duration_s=n/a | mode=unrecorded | batch=unrecorded
- app label, i18n, test hooks, REST test (stopped and reverted, the owner rejected the design) | subagent_type=general-purpose model=haiku | tokens=n/a | tool_uses=n/a | duration_s=n/a | mode=unrecorded | batch=unrecorded
- close node 2.10 (done, reverted with them) | subagent_type=general-purpose model=haiku | tokens=62157 | tool_uses=3 | duration_s=28 | mode=unrecorded | batch=unrecorded
- orchestrator queue name stays null (done) | subagent_type=general-purpose model=haiku | tokens=87229 | tool_uses=13 | duration_s=97 | mode=unrecorded | batch=unrecorded
- REST authorName nullable (done) | subagent_type=general-purpose model=haiku | tokens=78855 | tool_uses=10 | duration_s=68 | mode=unrecorded | batch=unrecorded
- app unknown-user label (done) | subagent_type=general-purpose model=haiku | tokens=80099 | tool_uses=17 | duration_s=107 | mode=unrecorded | batch=unrecorded
- close node 2.10 again (refused to edit, the main thread edited) | subagent_type=general-purpose model=haiku | tokens=54493 | tool_uses=7 | duration_s=56 | mode=unrecorded | batch=unrecorded
- Playwright author-names step (done, then failed lint on two missing blank lines) | subagent_type=general-purpose model=haiku | tokens=63116 | tool_uses=11 | duration_s=49 | mode=unrecorded | batch=unrecorded
- 1.1 tab switch asks first | subagent_type=general-purpose | tokens=104464 | tool_uses=13 | duration_s=104 | mode=foreground | batch=solo
- 1.5 name limit and node 1.9 | subagent_type=general-purpose | tokens=102808 | tool_uses=19 | duration_s=76 | mode=foreground | batch=solo
- 2.13 taxon length constants | subagent_type=general-purpose | tokens=82801 | tool_uses=25 | duration_s=79 | mode=background | batch=solo
- 2.7 OverlayFormCard | subagent_type=general-purpose | tokens=140096 | tool_uses=34 | duration_s=210 | mode=background | batch=solo
- plan-reviewer rule, agent, hook | subagent_type=general-purpose | tokens=109222 | tool_uses=22 | duration_s=133 | mode=foreground | batch=solo
- review of the approval hook plan | subagent_type=plan-reviewer | tokens=41391 | tool_uses=5 | duration_s=82 | mode=background | batch=solo
- second review of the approval hook plan | subagent_type=plan-reviewer | tokens=43353 | tool_uses=10 | duration_s=91 | mode=background | batch=solo
- review of the owner-chosen review plan | subagent_type=plan-reviewer | tokens=32028 | tool_uses=5 | duration_s=74 | mode=background | batch=solo
- review of the rename and command plan | subagent_type=plan-reviewer | tokens=45195 | tool_uses=13 | duration_s=6136 | mode=background | batch=solo
- hook exception rename | subagent_type=general-purpose model=haiku | tokens=59552 | tool_uses=5 | duration_s=67 | mode=background | batch=B8
- README rows for the review agent and command | subagent_type=general-purpose model=haiku | tokens=68361 | tool_uses=7 | duration_s=61 | mode=background | batch=B8
- flows rows for the review agent and command | subagent_type=general-purpose model=haiku | tokens=67353 | tool_uses=4 | duration_s=74 | mode=background | batch=B8
- verification of the rename | subagent_type=general-purpose model=haiku | tokens=69079 | tool_uses=6 | duration_s=35 | mode=background | batch=solo
- Review the fix plan | subagent_type=plan-approval-reviewer | tokens=52998 | tool_uses=12 | duration_s=58 | mode=foreground | batch=solo
- Fix name length message format | subagent_type=general-purpose model=haiku | tokens=67035 | tool_uses=5 | duration_s=27 | mode=background | batch=solo
- Add tab revert comment | subagent_type=general-purpose model=haiku | tokens=69059 | tool_uses=3 | duration_s=26 | mode=background | batch=solo
- Reword the review dispatch approval | subagent_type=general-purpose model=haiku | tokens=80883 | tool_uses=8 | duration_s=32 | mode=background | batch=solo
- Review the ADR record plan | subagent_type=plan-approval-reviewer | tokens=57855 | tool_uses=17 | duration_s=69 | mode=foreground | batch=solo
- Write the plan review decision record | subagent_type=general-purpose model=haiku | tokens=83740 | tool_uses=6 | duration_s=43 | mode=background | batch=solo
- Review the ADR-059 change plan | subagent_type=plan-approval-reviewer | tokens=78613 | tool_uses=17 | duration_s=94 | mode=foreground | batch=solo
- Apply the ADR-059 change and mark node 1.3.6 | subagent_type=general-purpose model=haiku | tokens=98255 | tool_uses=11 | duration_s=66 | mode=background | batch=solo
- Review the audit ADR-001 change plan | subagent_type=plan-approval-reviewer | tokens=46559 | tool_uses=13 | duration_s=71 | mode=foreground | batch=solo
- Apply the audit ADR-001 change and rule lines | subagent_type=general-purpose model=haiku | tokens=96492 | tool_uses=12 | duration_s=72 | mode=background | batch=solo
- Tighten the reviewer's mandatory reads | subagent_type=general-purpose model=haiku | tokens=67936 | tool_uses=5 | duration_s=49 | mode=background | batch=solo
- Review the lightbox reproduction plan | subagent_type=plan-approval-reviewer | tokens=90719 | tool_uses=16 | duration_s=86 | mode=foreground | batch=solo
- Add the YouTube lightbox focus step | subagent_type=general-purpose model=haiku | tokens=89624 | tool_uses=6 | duration_s=41 | mode=background | batch=solo
- Review the focus trap fix options | subagent_type=plan-approval-reviewer | tokens=102771 | tool_uses=17 | duration_s=100 | mode=foreground | batch=solo
- Remove the red YouTube focus step from spec 05 | subagent_type=general-purpose model=haiku | tokens=86061 | tool_uses=6 | duration_s=30 | mode=background | batch=solo
- Review the 1.12 blank translation plan | subagent_type=plan-approval-reviewer | tokens=131831 | tool_uses=25 | duration_s=92 | mode=foreground | batch=solo
- Add blank validators to the taxon locale form | subagent_type=general-purpose model=haiku | tokens=73081 | tool_uses=4 | duration_s=32 | mode=background | batch=solo
- Add blank translation checks to spec 03 | subagent_type=general-purpose model=haiku | tokens=89285 | tool_uses=7 | duration_s=32 | mode=background | batch=solo
- Review the 1.13 trim plan | subagent_type=plan-approval-reviewer | tokens=117942 | tool_uses=25 | duration_s=93 | mode=foreground | batch=solo
- Review the 1.13 orchestrator plan | subagent_type=plan-approval-reviewer | tokens=112796 | tool_uses=26 | duration_s=128 | mode=foreground | batch=solo
- Add InputTextUtil and its test | subagent_type=general-purpose model=haiku | tokens=76587 | tool_uses=4 | duration_s=38 | mode=background | batch=solo
- Add API key label stripping tests | subagent_type=general-purpose model=haiku | tokens=74952 | tool_uses=4 | duration_s=32 | mode=background | batch=solo
- Add advertisement title stripping test | subagent_type=general-purpose model=haiku | tokens=83720 | tool_uses=2 | duration_s=37 | mode=background | batch=solo
- Add attachment media service tests | subagent_type=general-purpose model=haiku | tokens=81106 | tool_uses=6 | duration_s=53 | mode=background | batch=solo
- Add user profile stripping tests | subagent_type=general-purpose model=haiku | tokens=88759 | tool_uses=8 | duration_s=67 | mode=background | batch=solo
- Add taxon stripping tests | subagent_type=general-purpose model=haiku | tokens=87853 | tool_uses=8 | duration_s=65 | mode=background | batch=solo
- Rename the utility and add its calls in the orchestrator | subagent_type=general-purpose model=haiku | tokens=112192 | tool_uses=31 | duration_s=240 | mode=background | batch=solo
- Review the ADR-007 amendment plan | subagent_type=plan-approval-reviewer | tokens=103188 | tool_uses=17 | duration_s=83 | mode=foreground | batch=solo
- Apply the ADR-007 change and regenerate the index | subagent_type=general-purpose model=haiku | tokens=105658 | tool_uses=28 | duration_s=544 | mode=background | batch=solo
- Name the normalization utility in orchestrator rules | subagent_type=general-purpose model=haiku | tokens=84181 | tool_uses=6 | duration_s=36 | mode=foreground | batch=solo
- Review the lazy tab loading plan | subagent_type=plan-approval-reviewer | tokens=160750 | tool_uses=31 | duration_s=134 | mode=foreground | batch=solo
- Update view pattern docs and ADR-018 | subagent_type=general-purpose model=haiku | tokens=71757 | tool_uses=11 | duration_s=105 | mode=background | batch=solo
- Adjust the view unit tests | subagent_type=general-purpose model=haiku | tokens=86768 | tool_uses=12 | duration_s=146 | mode=background | batch=solo
- Load tab lists when the tab is selected | subagent_type=general-purpose model=haiku | tokens=105616 | tool_uses=27 | duration_s=183 | mode=background | batch=solo
- Remove the loaded flag from the tab views | subagent_type=general-purpose model=haiku | tokens=92366 | tool_uses=23 | duration_s=183 | mode=foreground | batch=solo
- Review the ADR-059 change | subagent_type=plan-approval-reviewer | tokens=185802 | tool_uses=37 | duration_s=218 | mode=background | batch=solo
- Code review | subagent_type=deep-review-orchestrator | tokens=92519 | tool_uses=13 | duration_s=405 | mode=background | batch=solo
- Review the blank names plan | subagent_type=plan-approval-reviewer | tokens=192652 | tool_uses=41 | duration_s=3208 | mode=background | batch=solo
- Add blank title check and test | subagent_type=claude model=haiku | tokens=66915 | tool_uses=6 | duration_s=46 | mode=foreground | batch=solo
- Return field errors for list filters | subagent_type=claude model=haiku | tokens=85181 | tool_uses=13 | duration_s=63 | mode=foreground | batch=solo
- Check orchestrator javadoc and pom | subagent_type=claude model=haiku | tokens=149778 | tool_uses=23 | duration_s=90 | mode=background | batch=solo
- Check app, REST and test javadoc | subagent_type=claude model=haiku | tokens=82443 | tool_uses=10 | duration_s=1316 | mode=background | batch=solo
- Apply five comment and import fixes | subagent_type=claude model=haiku | tokens=88937 | tool_uses=14 | duration_s=57 | mode=foreground | batch=solo
- deep review lenses and verification (dispatched by deep-review-orchestrator, seven calls) | subagent_type=mixed | tokens=1209285 | tool_uses=151 | duration_s=522 | mode=foreground | batch=1,2,solo

### Script/command runs
- build-and-test.sh --no-unit --no-integration | duration_s=110 | mode=foreground | result=pass
- build-and-test.sh --no-unit --no-integration | duration_s=101 | mode=foreground | result=pass
- build-and-test.sh --no-unit --no-integration | duration_s=106 | mode=foreground | result=pass
- build-and-test.sh --no-unit --no-integration | duration_s=101 | mode=foreground | result=pass
- scripts/build-and-test.sh --unit --no-integration --unit-test AdvertisementRestoreServiceTest,TaxonApiControllerTest,AdvertisementApiControllerTest | duration_s=200 | mode=background | result=pass
- scripts/build-and-test.sh --no-unit --integration --integration-test CimdRegisteredClientRepositoryTest | duration_s=191 | mode=background | result=pass
- scripts/build-and-test.sh --unit --integration --unit-test AdvertisementRestoreServiceTest,TaxonApiControllerTest,AdvertisementApiControllerTest --integration-test CimdRegisteredClientRepositoryTest+CimdClientIdUrlTest | duration_s=183 | mode=background | result=pass (unit 82 tests; the integration part ran no test, the class list was joined with + instead of a comma)
- scripts/build-and-test.sh --no-unit --integration --integration-test CimdRegisteredClientRepositoryTest,CimdClientIdUrlTest | duration_s=195 | mode=background | result=pass (35 tests)
- scripts/build-and-test.sh --no-unit --integration --integration-test CimdRegisteredClientRepositoryTest,CimdClientIdUrlTest | duration_s=1043 | mode=background | result=pass (35 tests; one mock-only test measured 1543 s and the system clock moved during the run)
- scripts/build-and-test.sh --no-unit --integration --integration-test AuditLogRepositoryTest,ConcurrentCleanupTest,S3StorageServiceTest | duration_s=212 | mode=background | result=pass (34 tests: 16 + 7 + 11)
- scripts/build-and-test.sh --unit --no-integration --unit-test OgMetadataServiceTest,OgMetaRequestListenerTest,AdvertisementSaveServiceTest,AdvertisementRestoreServiceTest,ProviderProfileSaveServiceTest,AdvertisementMediaServiceTest,UserProfileServiceTest,ArchitectureRulesTest | duration_s=312 | mode=background | result=pass (86 orchestrator + 50 application tests)
- scripts/build-and-test.sh --unit --no-integration --unit-test OgMetadataCacheTest,OgMetaRequestListenerTest,AdvertisementSaveServiceTest,AdvertisementRestoreServiceTest,ProviderProfileSaveServiceTest,AdvertisementMediaServiceTest,UserProfileServiceTest,ArchitectureRulesTest | duration_s=315 | mode=background | result=pass (82 + 50 tests)
- scripts/build-and-test.sh --unit --no-integration --unit-test (the same 8 classes, cache class in the util package, named beans) | duration_s=265 | mode=background | result=pass (82 + 50 tests)
- scripts/build-and-test.sh --unit --no-integration --unit-test (26 classes: orchestrator, REST adapter, notification service, architecture rules; after the exception package move) | duration_s=1594 | mode=background | result=pass (204 orchestrator + 256 REST + 58 application tests)
- scripts/build-and-test.sh --unit --integration --unit-test (the 8 classes) --integration-test OptionalStarterAbsenceTest | duration_s=268 | mode=background | result=pass (82 + 50 unit tests, 22 start-up tests)
- scripts/build-and-test.sh --unit --no-integration --unit-test FeedbackAccessServiceTest,FeedbackApiControllerTest,ModerationViewTest,I18nKeyTest,ArchitectureRulesTest | duration_s=211 | mode=unrecorded | result=pass (7 + 30 + 7 + 7 + 28 + 1 tests)
- scripts/deploy-and-run.sh | duration_s=157 | mode=unrecorded | result=pass
- scripts/playwright.sh spec 04-provider-profile-flow.spec.js, first run | duration_s=n/a | mode=unrecorded | result=fail (stopped on the owner's word with 9 of 19 done; two tests failed on the first attempt and passed on retry)
- scripts/playwright.sh spec 04-provider-profile-flow.spec.js, second run | duration_s=221 | mode=unrecorded | result=pass (19 of 19)
- scripts/ci.sh (run ci-20261219T110957Z-200008-1896315384) | duration_s=1408 | mode=unrecorded | result=fail (partially succeeded, only lint failed; build, unit, integration, e2e, api_flows, sonar, archunit_metrics, shellcheck, manifests, docs passed)
- scripts/playwright.sh lint after the fix | duration_s=12 | mode=unrecorded | result=pass
- docs/architecture/scripts/generate-architecture-model.sh | duration_s=n/a (over 300, moved to the background) | mode=background | result=pass
- docs/architecture/scripts/check-architecture-model-freshness.sh | duration_s=n/a | mode=foreground | result=pass
- scripts/build-and-test.sh --unit --integration --sandbox (final run) | duration_s=716 | mode=background | result=pass (1420 unit, 1721 integration)
- scripts/deploy-and-run.sh (final run) | duration_s=137 | mode=background | result=pass
- scripts/playwright.sh e2e --full --ux (final run) | duration_s=709 | mode=background | result=pass (93 passed, 6 skipped)

### Commands used
- /check-architecture-map | uses=1 | failed=0 | note=confirmed the regenerated map matches the generator
- /deep-review | uses=2 | failed=0 | note=found the unmarked task nodes; no code defect in the cache work
- /code-review | uses=2 | failed=0 | note=found real defects, one claim about blank names did not hold
- /review-plan | uses=13 | failed=0 | note=disproved the premise of the blank-name plan; one run took 53 minutes
- /record-decision | uses=8 | failed=0 | note=n/a
- /sync-docs | uses=2 | failed=0 | note=found four stale comments and descriptions
- /new-task | uses=1 | failed=0 | note=n/a

### Coverage
- review | scope=blank wide-whitespace title and sign-up name | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=5 | rejected=0 | corrected=0 | level=n/a
- review | scope=ADR-059 update for the public content cache | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=7 | rejected=0 | corrected=0 | level=n/a
- review | scope=uncommitted changes (git diff HEAD) | in_scope=23 | covered=23 | not_covered=0 | not_covered_list=none | confirmed=1 | rejected=0 | corrected=0 | level=n/a
- sync-docs | scope=uncommitted changes | in_scope=28 | covered=27 | not_covered=1 | not_covered_list=per-function headers of the other functions of advertisement.flow.js (outside the change) | confirmed=n/a | rejected=n/a | corrected=4 | level=n/a

### Review angle yield
- dry-kiss-yagni | survived=0 | total_candidates=0 | tokens=348075
- solid | survived=0 | total_candidates=0 | tokens=344817
- precedent | survived=1 | total_candidates=1 | tokens=436407
