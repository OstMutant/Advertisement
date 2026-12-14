# improvement-274: Minor review fixes: MCP sign-in challenge, taxon locale, catalog promotion, Playwright lint count

**Type:** improvement — small fixes found by reviews, no new feature.
**Module:** `marketplace-mcp` (`McpLazySignInFilter`, `McpBearerTokenResolver`), `marketplace-app` (`AbstractTaxonManagementView`, `AbstractTaxonFormOverlayModeHandler`, `ProviderProfileCatalogOverlay`), `marketplace-rest-api` and `marketplace-mcp` (`PassDecoderFactory`, `McpPassDecoderFactory`), `playwright/e2e/`, `.env`.
**Priority:** medium — placed at the top of the open list by the owner.
**When:** independent, no blockers.

## Current state

Checked against the code on 2026-12-12:

1. **MCP sign-in challenge.** `McpLazySignInFilter.shouldNotFilter` skips a request that has an `Authorization` header, and `McpBearerTokenResolver.resolve` returns `null` for a header that is not a Bearer token or a Bearer token without a dot. So `Authorization: Basic …` or a Bearer token without a dot on `POST /mcp` reaches the tool and the call goes on to the REST API. The answer the MCP client then gets is expected to be a tool error with HTTP 200 instead of an HTTP 401 challenge; this is not run yet. Security is not affected, the REST API refuses the call.
2. **Taxon locale.** `AbstractTaxonManagementView.refresh` (`getPageByType`) and `AbstractTaxonFormOverlayModeHandler.save` (`findById`) pass `Locale.ENGLISH`, while the advertisement and provider profile query blocks use the current locale. No comment or decision says whether the English names in the management table are intended.
3. **Catalog promotion.** `ProviderProfileCatalogOverlay.proceed` reloads the profile and calls `enrichWithActor` only; `ProviderProfileApiController` also calls `enrichWithPromotion`. Checked 2026-12-13: nothing in the overlay package reads a promotion field, and `ProviderProfileCatalogViewModeHandler` shows no badge. The badge is drawn by `ProviderProfileCardView` from the list item; the list is read by `ProviderProfileReadService`, which applies the promotion, and after a save the overlay runs `session.onListChanged()`, so the list is read again.
4. **The CI run failed on the Playwright lint count.** The run `ci-20261212T195210Z-6211-3062012826` of 2026-12-12 (27 minutes) ended `partially_succeeded`: eleven steps passed (`build`, `unit`, `integration`, `e2e`, `api_flows`, `sonar`, `archunit_metrics`, `shellcheck`, `manifests`, `pipeline_metrics`, `docs`) and only `lint` failed, with "ESLint found too many warnings (maximum: 870)": 893 warnings against the limit `PW_LINT_MAX_WARNINGS=870` in `.env` (set 2026-11-22). Measured on 2026-12-13: 874 of them are `playwright/no-raw-locators`, 19 are other rules (11 `consistent-spacing-between-blocks`, 7 `prefer-locator`, 1 `no-nested-step`). The commit before the work of improvement-262 (`12695e38`) already had 873 (864 raw locators), so the limit was exceeded before it; that work added 20, 15 of them in `07-marketplace-delete-flow.spec.js`.
   - Done 2026-12-13: nested step removed, 14 raw locators in that spec replaced, 11 blank lines added, the pager buttons of `04-provider-profile-flow.spec.js` named; the lint now reports 862 warnings and passes. Not yet run: the `07-marketplace-delete-flow` e2e spec against the application. Left: 2 `prefer-locator` (`pageSizeField(...).inputValue()` in `audit.flow.js` and `settings.flow.js`), 4 raw locators in the delete spec without a role (`.pagination-count`, the Timeline rows, `.user-grid-*`).
5. **Two copies to keep equal.** `PassDecoderFactory` (REST) and `McpPassDecoderFactory` (MCP) are a deliberate copy of the pass rules because the MCP module may depend on no project module; they differ only in package, visibility and the settings type.
6. **One lookup per opened entry, not per card.** Checked 2026-12-13: `CreationChannelBadgeService` is called only by the three view-mode handlers of single-entry overlays (`AdvertisementViewOverlayModeHandler`, `ProviderProfileCatalogViewModeHandler`, `ProviderProfileViewModeHandler`), once when an entry is opened; the cards of the lists do not call it (a search of every caller, and the e2e checks of the badge open the overlay first). So there is no lookup per card and no N+1 on a page.
7. **Stale lists and the advertisement tab shown again.** Moved to [improvement-276](improvement-276-stale-lists-after-changes-by-other-users.md) on 2026-12-13: the problem is larger than one refresh (deleted and restored entries, pagination, the three ways a tab refreshes); nothing of it was changed here.

## Why change

Each item is a small gap that stays harmless only while nobody relies on it: an MCP client cannot tell a missing sign-in from a tool failure, the management screens show English names whatever the interface language is, a later promotion badge in the catalog would be wrong after an edit, the CI is red, and the two pass decoders can drift apart.

## Expected benefit

A green lint step, an MCP answer a client can act on, one locale rule for the taxon screens, a promotion status that survives an edit, and a test that fails when the two pass decoders differ, and one creation-channel query per page instead of one per card.

## Approach

1. **Lint first (the CI run failed on it; every other step passed).** Phased; each phase ends with `bash playwright/run.sh --lint` and, before the task closes, the affected e2e specs on the running application.
   - **Findings behind the phases (2026-12-13).**
     - The e2e files hold 887 literal `.locator('…')` calls over 288 distinct selectors; the repeats are the cheapest saving.
     - A shared function returns the same `Locator`, so behaviour is unchanged, and the raw selector then lives in one place. The lint count falls, the number of raw selectors does not: from the first phase on the count means distinct raw selectors, and the limit is lowered only after the last phase together with an in-place update of the Playwright ADR on the isolated suite, via `/record-decision`.
     - The Playwright ADR on the isolated suite allows a raw selector only where the element has no role or name. So a function is right for `.pagination-count` (no role); for `vaadin-notification-card` a role or text locator is tried first and the function is the fallback.
     - Placement follows `.claude/rules/playwright.md`: `e2e/_helpers.js` only for what several files use; a family used by flows of one area lives in that area's flow file. A function exported to two or more files gets its own JSDoc and the file header `Outputs` line is updated; comments stay one line.
     - The official Playwright best practices prefer role, text and test-id locators and chaining/filtering, mention no page-object requirement and accept a little duplication for readable tests; small functions returning a `Locator` agree with that, wrapping everything does not.
     - Playwright is pinned at 1.65.0 in `playwright/run.sh`; the npm `latest` tag is 1.66.0 (2026-12-10). It adds `locateOnlyVisible` (could replace the `:visible` selector) and changes aria snapshots and `locator.waitForFunction()`. The upgrade is its own phase so that a failure cannot be blamed on the refactoring.
   - **Phase 0 (done 2026-12-13).** Warnings 893 → 862: nested step removed, 14 raw locators in the delete spec replaced, 11 blank lines, the pager buttons named. Left: 2 `prefer-locator` (`pageSizeField(...).inputValue()` in `audit.flow.js` and `settings.flow.js`), 4 raw locators in the delete spec without a role.
   - **Phase 1.** `notification(scope)`, `notificationContainer(scope)`, `paginationCount(scope)`, `paginationCountVisible(scope)` in `_helpers.js`; 43 notification and 22 count call sites in specs 01, 03, 04, 05, 06, 07 and the flows `city`, `category`, `user-management`, `advertisement-filter`, `filter`; the three `.moderation-view-layout .pagination-count` calls stay.
   - **Phase 1 result (done 2026-12-13).** Warnings 862 → 801, lint passes. 64 call sites replaced (31 cards, 11 containers, 6 counts, 16 visible counts) plus the one in `closeNotification`. Checked in the running application: `vaadin-notification-card` has `role="alert"`, but Vaadin field error messages carry the same role, so `getByRole('alert')` is not a neutral replacement and the functions keep the selector. E2E on 2026-12-13 (`e2e --full --ux`): 79 passed, 2 failed, 6 skipped. The 2 failures were mine: in the delete spec `getByRole('dialog')` does not match the restore dialog (a Vaadin dialog overlay carries no dialog role), so the 5 dialog sites went back to `vaadin-dialog-overlay` and the 3 notification checks to `notification(...)`; the delete spec then passed alone (4 passed, 1 min 46 s). The 6 skips are all in `11-api-flow-runner.spec.js`: the spec skips itself when the developer tools page answers 404, and the application was restarted without `--dev-tools` (`MARKETPLACE_DEV_TOOLS_ENABLED` is not set in its environment); not caused by the test changes. Verified 2026-12-13: after the fixes and with the application started with `--dev-tools`, `e2e --full --ux` ran 87 passed, 0 failed, 0 skipped in 10.7 min.
   - **E2E attempt 2026-12-13 (no test ran).** `scripts/playwright.sh e2e --full --ux` stopped at "Restart app" after 39 min with `restart timed out`: the application log has no line between the end of Liquibase (08:58:15) and 09:37:03; the cause is not found. A restart with `scripts/deploy-and-run.sh --restart-infra` then succeeded (health check 1 min 22 s) but the script detected a Liquibase checksum mismatch ("a changeset was edited in place") and wiped the dev database, SeaweedFS and jar volumes before retrying; which changeset differs is not yet checked.
   - **The 39-minute application start (2026-12-13): the host was frozen.** The restart wait in `playwright/run.sh` allowed 120 s of wall clock but the step took 39 min 18 s, and the application logged `Started Application in 2360.621 seconds (process running for 44.467)`: the process clock advanced 44 s while the wall clock advanced 2360 s. Also `history.tsv` of the monitor holds a run of -2594 s, a clock that jumped back. So the whole environment stood still (the monitor "falls asleep" with it), and on resume the wall-clock deadline had already passed. What suspends it (Windows sleep, hibernation, WSL) is not established; the kernel suspend counter showed 0 s. Done 2026-12-13: the three application-start waits (`playwright/run.sh` twice, `scripts/deploy-and-run/run.sh` `wait_for_app`) count iterations instead of reading the clock, and `scripts/utils/clock-jump.sh` (with `clock-jump.test.sh`) prints a warning when the clock moved far past one iteration. Not changed: the other deadline loops (SeaweedFS wait, `wait-for-db.sh`, `scripts/k8s/run.sh`) still read the clock. Outside the repository: keep the host awake during long runs.
   - **Phase 2 (owner confirmed 2026-12-13 that phases 2 to 7 are part of the task; plan checked against the rules and awaiting approval).** Six `entity-activity` selectors become functions in `playwright/e2e/_flows/entity-activity.flow.js` (the flow file of that feature; imports only `@playwright/test`, no cycle): `activityRow` (45 calls), `activityVersion` (19), `activityChanges` (17), `activityAction` (9), `activityChangesItem` (7) and `activityOverlay` for `.entity-activity-overlay.overlay--visible` (8); 105 calls in all. `activityRestoreButton` is left out: the restore control is a real button (`AuditActivityRowRenderer`), so the role-first rule of the Playwright decision wants a role locator, which is phase 5 with a check in the application. A call `<scope>.locator('<selector>')` becomes `<function>(<scope>)`: 94 calls have a plain receiver (a name or a member) and are replaced mechanically; 9 calls follow a chain (`activityList.locator(...).nth(0).locator('.entity-activity-changes')`) and are written by hand (`activityChanges(activityRow(activityList).nth(0))`). Compound and rare selectors stay. Files: `03`, `04`, `05` and `06` specs (06 gets the import), `_flows/advertisement.flow.js`, `audit.flow.js`, `user-management.flow.js`, `entity-activity.flow.js`. Each new function gets the per-function header block the file's own functions have (Globals, Arguments, Outputs, Returns, `@param`, `@returns`); the `Outputs` line of the file header names the exports; the `Input:` lines of the edited files list the new imports, and those of the phase 1 files are corrected (they name `./_helpers (screenshot, closeNotification)` and miss four functions). Expected: about 98 fewer warnings. Checks: lint, then `e2e --full --ux` (spec 06 runs only with `--full`).
   - **Phase 3.** Overlay containers (one shared `overlay(page, name)` next to `visibleOverlay` of `settings.flow.js`), the attachment gallery, taxon and category rows, `.ql-editor`, `.user-grid-name`. Done 2026-12-13: 13 functions (the shared `visibleOverlay` lives in `_helpers.js`), 584 warnings; the first full run had one failure caused by the codemod (a local variable named like its function), fixed; full e2e then 89 passed plus the fixed spec.
   - **Phase 4.** One `timelineRows(page, { action, text })` in `timeline.flow.js`; `rowsOf` of the delete spec is removed. Done 2026-12-13: `timelineRows(page, { action, entityType, text })` replaces 7 internal builders and the local `rowsOf`; 573 warnings; full e2e 90 passed.
   - **Phase 5 (checked 2026-12-13 against the Java code and, as a scratch copy, against the running application: specs 03, 04 and 05 passed 43 of 43; done 2026-12-13).** Role locators for the three groups that have a role and a name; 19 call sites. `activityRestoreButton(scope)` in `_flows/entity-activity.flow.js` (`getByRole('button', { name: /restore this version|відновити цю версію/i })`, 10 sites in `03`, `05`, `advertisement.flow.js`, `entity-activity.flow.js`); `contactPhoneButton(scope)` in `_flows/advertisement.flow.js` (`/show phone|показати телефон/i`, 4 sites in `04`); `providerKindRadio(page, kind)` local to `04` (`.account-overlay` + `getByRole('radio', { name })`, 5 sites). Replaced by a syntax-tree script as in phase 3; imports and file headers updated; then lint and the full `e2e --full --ux`.
     - Not role candidates, checked: `vaadin-dialog-overlay` (the role locator broke two tests), the close icon (the button name is the label of its overlay: Cancel, Users, Home; forms also hold a real Cancel button), `.overlay__breadcrumb-back` (tests count breadcrumb segments, and a role locator matches every button), `input`/`textarea` (the inner field of a Vaadin component, the documented way to fill it). The names "Home" and "Users" on the close buttons are an accessibility defect of the application, to be decided by the owner.
   - **Phase 6 (done 2026-12-13).** `PLAYWRIGHT_VERSION` in `playwright/run.sh` is 1.66.0; the running `pw-runner` container is removed so that `run.sh` recreates it from the 1.66.0 image (a running container is reused and keeps the old image and npm packages, so the variable alone does nothing). `locateOnlyVisible` not applied. Results: lint 555 warnings, 0 errors; full `e2e --full --ux` 89 passed, 1 flaky (the native-client sign-in test of spec 02 timed out once on the redirect to `/oauth2/consent`, passed on retry; not shown to depend on the version, one run only), 0 failed. Before it, on 1.65.0 with phase 5: one full run failed once in spec 07 (`verifyCardInList`, the new card not visible in 5 s), did not repeat alone or in the next full run (90 passed); recorded as a single unexplained failure.
   - **Phase 7 (done 2026-12-13).** `PW_LINT_MAX_WARNINGS` 870 → 555 in `.env`; checked both ways (passes at 555, fails at 554). The Playwright decision record on the isolated suite is changed in place (`Changed`, `History`): the lint limit now counts the raw locators left after repeated selectors were moved into one named function. Lint over the phases: 893 → 862 → 801 → 714 → 584 → 573 → 555.
   - **Phase 8: the readiness wait of `playwright/run.sh` (done 2026-12-13).** Cause found: `docker logs --since <time>` returns lines up to about ten minutes older than the time (the earliest line returned for `--since 18:51:47Z` was from 18:41:47), and a container that was started before keeps every old `Started Application` line, so the wait printed `App ready.` at once whenever the previous start was less than about ten minutes earlier, and always on the path that starts a stopped application (7 matches at second 0 right after `docker start`, readiness answered 22 s later). Fix: `scripts/utils/wait-for-app.sh` (`wait_for_app_ready`, a counted loop on `/actuator/health/readiness` with status UP; the cause is stated in its header) used at both places of `run.sh`; `scripts/utils/wait-for-app.test.sh` has 5 checks and all 5 fail on a library that returns success at once. Verified on the running application: start from a stopped container (4 tests passed), the reset-and-restart two minutes after the previous start, the case that failed twice (4 tests passed, 47 s), and a full `e2e --full --ux` (90 passed, 10.7 min). `deploy-and-run.sh` keeps its own wait on a fresh container, as its decision record says.
   - **Phase 9: two failures that did not repeat (deferred by the owner 2026-12-13: investigated when a failure repeats, not before).** Spec 07, `verifyCardInList` after creating an advertisement: the new card was not visible in 5 s, once, on Playwright 1.65.0, not on a rerun of the spec alone or of the full suite. Spec 02, the native-client sign-in test: `waitForURL('/oauth2/consent')` timed out after 15 s once on 1.66.0 and passed on its retry. Steps: `--repeat-each 10` of each test alone and in the full suite, on 1.66.0 and, for spec 02, on 1.65.0 to tell the upgrade from the test; read the trace of each failed attempt; either fix the wait on its real cause or record that it did not repeat in N runs. Not to be hidden by raising a timeout.
   - **Phase 10: verification gaps (a done 2026-12-13, b and c not taken by the owner).** (a) Mutation check of `PassParityTest`, each mutation made in the source, run with `build-and-test.sh --no-unit --integration --integration-test PassParityTest`, and reverted with `git checkout`: the audience check of `McpPassDecoderFactory` changed to accept any audience is caught (1 of 22 fails: `/mcp answer for: audience of the API`, expected 401); the same change in the audience check of the REST `PassDecoderFactory` is **not caught** (22 of 22 pass), because the table has no row with an audience that neither endpoint accepts. Fixed: the row `audience of another service` (an audience that neither endpoint accepts, both false) is in the table, 23 checks pass on the real source, and the second mutation now fails it (1 of 23, `REST answer for: audience of another service`, expected 401). (b) The wait loops outside the scripts already changed that still read the wall clock (`scripts/ci/run.sh` extended wait, `scripts/deploy-and-run/run.sh`, the SeaweedFS and database waits) are left as they are; (c) the cause of the host sleep that froze a run for 39 minutes stays unknown.
   - **Phase 11: findings decided by the owner (done 2026-12-13).** (a) The sorting of the category and city selectors by id is done in this task, phase 12 below. (b) The readiness defect of the runner was fixed in phase 8, no task needed. (c) The names of the close buttons: noted in step 3 of the test ids and test code task, the owner decides there. (d) Generated files (the architecture map and its model data) are left out of a diff review and included in a full review (`all`, `module`, `path`, `paths`), in the definition of the review agent.
   - **Phase 12: sort the category and city selectors by name (done 2026-12-14).** `DefaultTaxonPort.getAllByType` now sorts by `TaxonDto.Fields.name` (the ICU collation of the requested language of the taxon starter, no new SQL) and its Javadoc in `TaxonPort` says so; the order of `GET /api/taxons` and of the MCP tool changes with it, from the order of creation to the order by name of the requested locale. Tests: `TaxonPortManagementPageTest` has the order test (Ukrainian and English alphabets, seven entries created out of order) and a test of the name filter in either language with the names and order of the requested locale (5 tests pass; with the old sort by id the order test fails, the others pass); the Ukrainian categories test of spec 03 has a step on the API list order and the language switch test a step on the filter by an English part after the switch, both with their names updated. Unit tests all pass, lint 555, full `e2e --full --ux` 90 passed (10.8 min).
   - **Phase 13: close the task (open, last).** Operational notes completed from the real calls of the session (every Haiku call of phases 1, A, B, D and 2, the review agent change and its two reviews with their tokens, every script run after phase 1, `### Coverage` of the two reviews, `### Commands used`); `Applied` plus 1 for the records listed in `adrs_referenced` except the one this task created; the counts in `.claude/commands/README.md`; the file moved to `backlog/completed/tasks/`, its row removed from `BACKLOG.md`, a `✅ Done` entry in `BACKLOG-ARCHIVE.md`; the ADR index and the architecture map regenerated; one `/sync-docs`. Only after phases 8 to 12 are done or the owner moves them out.
2. **MCP challenge.** Checked 2026-12-13 against the code and the tests: not a defect, no code change.
   - A request with any `Authorization` header is deliberately not read by `McpLazySignInFilter`; the REST API decides. `McpLazySignInChainTest` pins this with `writeWithBasicCredentials_isNotChallenged` and `writeWithApiKey_isNotChallenged`.
   - HTTP Basic must pass because the `issueApiKey` tool authenticates with Basic (the REST API accepts Basic only on key issuance).
   - A Bearer value without a dot is an API key by design (`McpBearerTokenResolver`), so challenging it would break every API key; the module holds no key store to check it against.
   - What the client gets for a refused credential is the REST answer as a readable tool result: `ToolResults` says "HTTP 401: sign in, or connect with the header Authorization: Bearer <your API key>.".
   - Open only if the owner wants a client-visible 401 challenge for a bad API key: it needs the key checked in the MCP module, which its no-project-dependency rule excludes; not planned.
3. **Taxon locale.** Decided 2026-12-13 without asking the owner: the code and the existing records make it a bug, not a choice (see the plan below). Every screen shows names in the locale of the user, and the name sort follows the shown name.
4. **Catalog promotion.** Closed 2026-12-13, no code change: a promotion lookup in `proceed` would cost one query per save for a value no consumer of the overlay reads. Add `enrichWithPromotion` there, with a test, when the catalog overlay itself shows a promotion badge.
5. **Decoder parity.** Done 2026-12-13: `PassParityTest` (`integration-tests`, `level3.mcp`) sends the same passes to `GET /api/users/me` and to `/mcp` of one running application and compares the two answers with a table: 12 passes (the two audiences, both audiences, audience, expiry or subject missing or empty, foreign issuer, key-bound, another key, RS384, unsigned) plus one test that five unknown key ids cause at most two key requests over both chains. The two chains differ only in the audiences: REST takes `<issuer>/api` and `<issuer>/mcp`, the MCP chain only `<issuer>/mcp`. It runs in the integration-tests module, not as a unit test beside the factories: the REST factory is package-private and a test in its package would break the package convention of that module. The cases follow RFC 8725: algorithm verification, issuer and subject, audience, mutually exclusive rules for different kinds of passes. Rule lines: `marketplace-mcp.md` (the guard) and `integration-tests.md` (the consumers of `PassIssuerStub`).
6. **Badge lookups.** Closed 2026-12-13, no code change: there is one lookup per opened entry, so a batch read (ids in, a map out) would have no consumer. Add one, in the pattern of the batch methods of the audit read, when a list card starts to show the badge.
7. **Stale lists and the advertisement tab shown again.** Moved to [improvement-276](improvement-276-stale-lists-after-changes-by-other-users.md); no code of this item was changed in this task.

Not in this task: the inline SeaweedFS setup in the compose file next to `scripts/utils/seaweedfs-*.sh` (the stated reason is not confirmed) and the size of the Docker/WSL2 tooling (an opinion, not a defect).

## Plan for item 3: taxon names in the language of the interface (2026-12-13, verified against the code, not yet applied)

### Decision and evidence

- **One rule for every screen: a name is shown in the locale of the signed-in user.** The two hardcoded `Locale.ENGLISH` calls (`AbstractTaxonManagementView.refresh`, `AbstractTaxonFormOverlayModeHandler.save`) are the only ones in `marketplace-app/src/main`; 24 other places use `LocaleProvider.getCurrentLocale()`.
- The marketplace-app ADR on the city dictionary (its Consequences) calls the hardcoded `Locale.ENGLISH` in the `getPageByType()` and `findById()` calls of `AbstractTaxonManagementView` and `AbstractTaxonOverlay` a pre-existing bug left as-is. Those are the two calls of today's code: `getPageByType` in `AbstractTaxonManagementView.refresh`, and `findById`, which sat in `AbstractTaxonOverlay` until 2026-11-19 and has been in `AbstractTaxonFormOverlayModeHandler.save` since 2026-09-23 (git history). The record names the calls and the old classes, not the handler; the mapping to the handler is from the history. No rule or ADR makes the English intended. The line came with the first management screen of 2026-06-25 and moved through refactorings.
- Changing the locale alone would break the sort: `TaxonRepository.SORT_NAME` orders by the English name only (`ORDER BY (tn.locale = 'en') DESC`), so a Ukrainian user would see Ukrainian names in English order.
- The database collation is no help: the dev and test image `postgres:18-alpine` (musl) has `en_US.utf8` as default collation, which orders Cyrillic by code point: `Є, І, Ї, А, К, Я, Ґ` (checked in the running database). The ICU collations of the same image give the right order (checked): `Авто, Гараж, Ґанок, Єдиноріг, Інструменти, Їжа, Київ, Яблуко` with `uk-x-icu`.
- The display name already falls back (`DefaultTaxonPort.resolveTranslation`: the requested language, then `TaxonProperties.defaultLocale()`, then any translation); the sort must use the same chain so the order matches what is shown. The name filter matches a name in any language and is not affected.
- **Records searched in full text on 2026-12-13** (every `DECISIONS.md`, for `Locale.ENGLISH`, collation, ICU, sort by name, `getPageByType`, `LocaleProvider`, `defaultLocale`): three bear on this plan and agree with it.
  - The earlier locale-fix record of `marketplace-app` (the `findById` review) fixed the same kind of bug and set the rule: a caller in the UI passes `localeProvider.getCurrentLocale()`; `Locale.ENGLISH` stays only where no user session exists (Open Graph tags, audit snapshots, the sitemap). The management screens have a session.
  - The taxon record says the locale fallback chain belongs to `DefaultTaxonPort` and the SQL, sorting and filtering to the repository and services: the plan keeps the default language chosen in the port and passes it down, and the collation stays in `TaxonRepository`.
  - Nothing exists on collation, ICU or the name sort, so the new record of Phase D is not a duplicate.
- **Known duplication:** the fallback chain exists in Java (the shown name) and in SQL (the sort). Sorting in Java after loading would break paging; the integration test `getPageByType_sortedByName_followsTheRequestedLocale` keeps the two equal.
- A language switch reloads the page (`LocaleSelectorComponent.handleLocaleChange`), so the table is never shown in a stale locale.
- `getAllByType` (selectors of the advertisement and profile query blocks) is sorted by id, not by name, and is out of scope; to be proposed for the deferred findings of improvement-133.

### Edge cases and their answers

| Case | Behaviour | Pinned by |
|---|---|---|
| Locale with a region (`uk-UA`) | `getLanguage()` is `uk`: same as `uk` | integration test |
| Language without a collation of its own (`de`, `Locale.ROOT` with language `""`) | root ICU collation `und-x-icu`; no translation of that language, so the fallback name is shown and ordered | integration test |
| Entry without a name in the requested language | ordered by its name in the default language, then by any name | integration test |
| Entry with no translation at all | name is `NULL`, ordered last (`NULLS LAST` of `OrderByBuilder`) as before | integration test |
| Latin names among Cyrillic ones in `uk` | after the Cyrillic ones (ICU `uk` tailoring) | integration test |
| Case | `LOWER` first, so `гараж` and `Гараж` are equal | integration test |
| Descending sort, equal names | reversed order; equal names ordered by id (existing tiebreaker) | integration test |
| Injection | the collation name comes from a fixed map keyed by language, never from the locale text; the languages are bound parameters | code review, `de` test |
| Database without ICU collations | the name sort fails and the screen shows its load error; the image of `.env` has them; documented as a constraint | rule line, ADR |
| Managed Postgres in production (`INFRASTRUCTURE.md` names it as an option) | must provide `uk-x-icu` and `und-x-icu`; stated in the rule and the ADR | rule line, ADR |
| Existing English tests (`Paged NN`, `Alpha/beta/Gamma`) | same order under `und-x-icu` | integration and e2e runs |

### Phase A: taxon starter (Haiku, exact edits)

1. `taxon-spring-boot-starter/src/main/java/org/ost/taxon/repository/TaxonRepository.java`
   - Imports: add `org.ost.platform.core.model.SupportedLocales` and `java.util.Locale`.
   - Replace the constants `SORT_NAME` and `SORT_FIELDS` with:
     ```java
     private static final String ROOT_COLLATION = "und-x-icu";
     private static final Map<String, String> NAME_COLLATIONS = Map.of(SupportedLocales.UKRAINIAN_TAG, "uk-x-icu");

     /** The sort fields of a page; the name is ordered as the given locale reads it, by the ICU collation of its language and the root one for a language without its own. */
     private static List<SortField> sortFields(Locale locale) {
         SortField byId = SortField.of(Taxon.Fields.id, "t.id");
         String nameOrder = """
                 LOWER((SELECT tn.name FROM taxon_translation tn WHERE tn.taxon_id = t.id
                        ORDER BY (tn.locale = :nameLanguage) DESC, (tn.locale = :fallbackLanguage) DESC, tn.locale LIMIT 1))
                        COLLATE "%s"
                 """.formatted(NAME_COLLATIONS.getOrDefault(locale.getLanguage(), ROOT_COLLATION));
         return List.of(
                 byId,
                 SortField.of(TaxonDto.Fields.name,   nameOrder,      byId),
                 SortField.of(Taxon.Fields.createdAt, "t.created_at", byId),
                 SortField.of(Taxon.Fields.updatedAt, "t.updated_at", byId));
     }
     ```
     The two constants stay where `SORT_NAME` was; `sortFields` goes right after the private static `where(...)` method. The SQL fragment is used by one method only, so it is inlined there (the repository rule), not a constant.
   - `findAllByType` becomes (one-line Javadoc above it: `/** One page of the entries of a type; a sort by name orders the names as {@code locale} shows them, falling back to {@code fallbackLocale} and then to any name. */`):
     ```java
     public List<Taxon> findAllByType(@NonNull TaxonType type, @NonNull TaxonFilterDto filter, @NonNull Pageable pageable,
                                      @NonNull Locale locale, @NonNull Locale fallbackLocale) {
         var    params  = new MapSqlParameterSource()
                 .addValue("nameLanguage", locale.getLanguage())
                 .addValue("fallbackLanguage", fallbackLocale.getLanguage());
         String where   = where(params, type, filter);
         String orderBy = OrderByBuilder.build(pageable.getSort(), sortFields(locale));
     ```
     the rest of the method unchanged. No other use of `SORT_NAME` or `SORT_FIELDS` exists.
2. `.../services/TaxonService.java` `listByType`: add `@NonNull Locale locale, @NonNull Locale fallbackLocale` and pass both to `taxonRepository.findAllByType(type, filter, pageable, locale, fallbackLocale)`; add `import java.util.Locale;` when absent.
3. `.../services/DefaultTaxonPort.java` `getPageByType`: `taxonService.listByType(type, filter, pageable, locale, properties.defaultLocale())`.
4. `platform-commons/src/main/java/org/ost/platform/taxon/spi/TaxonPort.java`: the Javadoc of `getPageByType` becomes `/** One page of the entries of a type matching the filter, localised in {@code locale} and sorted as the page asks; a sort by name orders the names as {@code locale} shows them. */`.

### Phase B: marketplace-app (Haiku, exact edits)

1. `AbstractTaxonManagementView`: add `protected abstract LocaleProvider getLocaleProvider();` beside the other abstract getters; line with `getPageByType(getTaxonType(), Locale.ENGLISH, filter, page)` uses `getLocaleProvider().getCurrentLocale()`; import `org.ost.marketplace.services.i18n.LocaleProvider`; remove `import java.util.Locale;` when nothing else in the file uses it.
2. `CategoryManagementView` and `CityManagementView`: add as the last field `private final transient LocaleProvider localeProvider;` and `@Override protected LocaleProvider getLocaleProvider() { return localeProvider; }`; import it (the last field is the last constructor argument).
3. `AbstractTaxonFormOverlayModeHandler`: add `protected abstract LocaleProvider getLocaleProvider();`; in `save()` the call `findById(savedEntityId, Locale.ENGLISH)` uses `getLocaleProvider().getCurrentLocale()`; keep `import java.util.Locale;` (used by `Map<Locale, ...>`).
4. `CategoryFormOverlayModeHandler` and `CityFormOverlayModeHandler`: add as the last field `@Getter private final LocaleProvider localeProvider;` and import it.

### Phase C: tests

Existing tests (Haiku): `TaxonRepositoryTest`, each of the 7 `findAllByType(...)` calls gets `, Locale.ENGLISH, Locale.ENGLISH` and `import java.util.Locale;`; `CategoryManagementViewTest` gets `@Mock private LocaleProvider localeProvider;` and passes it as the last constructor argument (no stubbing in the other tests: `any()` matches the null a mock returns).

New tests (main thread; Haiku does not write them):
- `integration-tests/.../level1/taxon/TaxonRepositoryTest`:
  - `findAllByType_sortByName_inUkrainian_followsTheUkrainianAlphabet`: `Авто, Гараж, Ґанок, Єдиноріг, Інструменти, Їжа, Яблуко` created in a shuffled order, expected in this order.
  - `..._descending_reversesTheOrder`.
  - `..._withoutTheRequestedTranslation_usesTheFallbackNameThenAnyName`: an entry with only `en`, one with only `uk`, requested `uk` and `en`.
  - `..._withoutAnyTranslation_isLast`.
  - `..._regionLocale_isTheSameAsItsLanguage` (`uk-UA`) and `..._languageWithoutOwnCollation_usesTheRootOrder` (`de` and `Locale.ROOT`).
  - `..._equalNames_areOrderedById`.
  - `..._latinNamesAmongCyrillicOnes_comeAfterThem` (in `uk`).
- `TaxonPortManagementPageTest`: `getPageByType_sortedByName_followsTheRequestedLocale`, two cities whose English and Ukrainian orders are opposite, `en` and `uk` requested, names in the page equal the order.
- `CategoryManagementViewTest`: `refresh_asksForThePageInTheLocaleOfTheUser` (`uk` stubbed, `getPageByType` verified with that locale).
- Gap found 2026-12-13, closed here: the first version of this plan covered the Ukrainian locale in one e2e test only (the table order). The code paths that change under a Ukrainian user are also the table's name filter, the descending sort, the create and edit of an entry (the `save()` reload with the user's locale) and the language switch; the existing e2e flows run as `adminEn`, so none of them exercises `uk`. Added to the Playwright tests of Phase C (all in `03-marketplace-promotion-flow.spec.js`, helpers already accept Ukrainian labels):
  - `Ukrainian administrator browses categories`: names in Ukrainian, ascending order by the Ukrainian alphabet, then the same order reversed (`clickSort` with the Ukrainian label of the column), the name filter by a Ukrainian and by an English part.
  - `Ukrainian administrator creates and edits a city`: after each save the row shows the Ukrainian name and no error (the `save()` path under `uk`).
  - `Administrator switches the language on the Reference Data tab`: the same entries are shown in English and in the Ukrainian order after the switch and a reload.
  - An entry with a name in one language only, shown in the other language's session: at integration level for sure; at e2e level only if the API accepts a single translation (the seeding helper always sends both; to check).
- Not unit-tested: the handler `save()` (no unit test exists for the handlers; covered by the e2e flows that create and edit a category and a city).

Playwright (main thread): in `03-marketplace-promotion-flow.spec.js` one new test `Ukrainian administrator browses categories — names shown in Ukrainian, order by the Ukrainian alphabet`: `createUser({ role: 'ADMIN', locale: 'uk' })`, five categories with a shared unique prefix in the Ukrainian names beginning with `Г`, `Ґ`, `І`, `Ї`, `Я` and English names in the opposite order, `findTaxons` by the prefix, `expect(view.locator('.taxon-row-name')).toHaveText([...])`. The helpers already accept Ukrainian labels. A separate test, not a step of an existing one, because it needs another actor.

### Phase D: documentation (revised twice on 2026-12-13, checked against the Javadoc, README and INFRASTRUCTURE standards and `.claude/rules/adr.md`)

Canonical home of the database requirement: the `Dependencies` section of `taxon-spring-boot-starter/README.md` (a module-level fact about what the module needs; the Javadoc table sends usage and prerequisite context that is not about a method's own logic to the module README). Nothing else restates it.

- `taxon-spring-boot-starter/README.md`, `Dependencies`: one bullet, PostgreSQL ICU collations `uk-x-icu` and `und-x-icu`: the name sort of the page query needs them, the image of `.env` has them (checked), a managed database must be checked. The "Catalog/assignment read" sentence "the page also sorts by name or time" stays.
- `TaxonRepository.sortFields` Javadoc: **unchanged.** It already says the name is ordered by the ICU collation of the language; a second point in the same Javadoc would break the one-statement rule.
- `.claude/rules/taxon-spring-boot-starter.md`, "Key constraints": one bullet, a constraint only: the collation name comes from a fixed map in `TaxonRepository`, never from the locale text or any user input, and a name sort in a database without the collations fails (the requirement itself is in the README).
- `INFRASTRUCTURE.md`, `DB_HOST` row: a reference, not a restatement: the database must provide the ICU collations the taxon starter's README lists under its dependencies (a markdown link to that section). The other sections are untouched.
- ADR records, each through `/record-decision` after its own draft is approved:
  1. The city dictionary record of `marketplace-app/DECISIONS.md`: its Consequences bullet says the hardcoded English is left as-is, which is no longer true. The decision of that record did not change, so this is **drift**, not a change of content: fix the bullet in place and stamp `**Verified:**` with the day, no `Changed`, no `History` (`adr.md`, "Changing a record").
  2. New record in `taxon-spring-boot-starter/DECISIONS.md`: names are ordered by the fallback chain of the shown name and by ICU collations chosen from a fixed list, and the database must provide them; rejected: the database default collation (misorders `Є І Ї Ґ`, checked), sorting in Java after loading (breaks paging), the English-only order. The worthiness gate of `adr.md` is borderline (a sort order alone does not qualify; a database prerequisite that constrains the choice of the production database and every later locale-sensitive sort does), `/record-decision` decides.
- After the ADR edits: `/check-architecture-map` (the root rules require it for a change that can touch the map: an ADR), and `bash docs/architecture/scripts/generate-architecture-model.sh` when it reports drift; `/record-decision` regenerates `.claude/nav/adr-index.md`.
- At the end of the task: `adrs_referenced` gets the records that shaped decisions (the city dictionary record, the earlier locale-fix record of `marketplace-app`, the taxon locale-fallback record, the REST Basic-on-issuance record used for the MCP finding, and the two playwright ones), and `/sync-docs` is proposed once.

### Phase E: verification (in this order)

1. `bash scripts/build-and-test.sh --unit --no-integration --unit-test CategoryManagementViewTest` and `bash scripts/build-and-test.sh --unit --integration --sandbox` (the whole unit and integration set, so the ArchUnit rules run too).
2. `bash playwright/run.sh --lint`.
3. `bash scripts/deploy-and-run.sh --dev-tools --restart-infra`, then `bash scripts/playwright.sh 03-marketplace-promotion-flow --ux`, then the full `e2e --full --ux`.
4. Each result goes into the Operational notes of this task.

### Status (2026-12-13)

- **Phase A done.** Starter, service, port and its Javadoc changed as specified; `TaxonRepositoryTest` 17 and `TaxonPortManagementPageTest` 2 passed on the changed code.
- **Phase B done.** All seven files as specified; `CategoryManagementViewTest` 6 passed.
- **Phase C done.** New: 8 repository tests, 1 port test, 1 view test (25, 3 and 7 tests, 0 failures) and 3 e2e tests (`03-marketplace-promotion-flow`: 14 passed, 2 skipped by design, exit 0). A mutation check (the Ukrainian collation switched off for one run, file restored afterwards) made 4 of the 8 new repository tests fail with a wrong order, so they test the change.
- **Found while writing the e2e tests:** the helper that opens the Reference Data tab (`category.flow.js`) and the accessibility spec searched for `Довідникові дані`, the real Ukrainian label is `Довідник`; no test had ever run that helper in a Ukrainian interface. Both fixed. The API and the forms require a name in both languages, so an entry with one language only cannot be made in e2e; that edge stays at integration level.
- **Phase D done.** README `Dependencies` (the one home of the database requirement), the rule bullet, the `DB_HOST` row of `INFRASTRUCTURE.md`; the city dictionary record fixed in place as drift (`Verified` 2026-12-13) and a new taxon record on the ICU collations; `adr-index.md` regenerated; the architecture map regenerated and `check-architecture-model-freshness.sh` exits 0.
- **Phase E done (2026-12-13).** Full unit and integration set with `--sandbox`: 3169 tests, 0 failures, 0 errors, 0 skipped (11 min 40 s). Playwright lint: 809 warnings, 0 errors, limit 870 not raised. Full `e2e --full --ux` on the rebuilt application with `--dev-tools`: 90 passed, 0 failed, 0 flaky, 0 skipped (12 min). Item 3 is finished; items 6 and 7 and the optional lint phases 2 to 7 are open.

### Agents

Phases A, B, the existing-test edits of C and the documentation of D are fully specified: one Haiku `Agent` call each for A+existing C tests, B, and D (disjoint files); the main thread reviews each diff. The new tests, the e2e test, the ADR commands and all verification runs stay in the main thread.

## Related

- [improvement-262](../completed/tasks/improvement-262-assistant-created-content-is-limited-marked-and-reviewable-spam-and-abuse-protection.md) — the work after which the lint count was found over its limit.
- [improvement-271](improvement-271-rest-swagger-postman-and-the-runner-page-sign-in-with-passes-instead-of-api-keys.md) — sign-in with passes instead of API keys, touches the same MCP and REST authentication.

## Operational notes
- token_cost_review: 166569
- token_cost_research: n/a
- token_cost_verification: n/a
- review_signal_ratio: n/a
- context_loading_task_type: Bug fix, single module
- context_loading_consulted: yes
- context_loading_matched: yes
- flows_situation: Playwright lint run and e2e locator refactoring
- flows_chosen: playwright/run.sh --lint
- flows_matched: no
- haiku_decomposition_used: yes
- haiku_decomposition_dispatch_count: 9
- haiku_decomposition_rework_needed: 0 / 9
- adrs_referenced: ADR-005 (playwright), ADR-004 (playwright), ADR-087 (marketplace-app), ADR-068 (marketplace-app), ADR-065 (marketplace-app), ADR-002 (taxon-spring-boot-starter), ADR-007 (taxon-spring-boot-starter), ADR-081 (marketplace-app), ADR-003 (scripts)

### Agent calls
- phase 1 call-site replacement in 11 files | subagent_type=general-purpose (model haiku) | tokens=76140 | tool_uses=2 | duration_s=61 | mode=background | batch=solo

- phase A taxon starter edits | subagent_type=general-purpose (model haiku) | tokens=108851 | tool_uses=23 | duration_s=75 | mode=background | batch=solo
- phase B UI locale edits (first run refused without the user's approval, resumed after it was relayed) | subagent_type=general-purpose (model haiku) | tokens=177584 | tool_uses=35 | duration_s=287 | mode=background | batch=solo
- phase D documentation edits | subagent_type=general-purpose (model haiku) | tokens=72907 | tool_uses=7 | duration_s=29 | mode=background | batch=solo
- setVisible override of AdvertisementsView (denied before the plan was approved, code unchanged) | subagent_type=general-purpose (model haiku) | tokens=71604 | tool_uses=4 | duration_s=116 | mode=background | batch=solo
- phase 2 entity-activity selector functions | subagent_type=general-purpose (model haiku) | tokens=87486 | tool_uses=21 | duration_s=110 | mode=background | batch=solo
- code review of all uncommitted changes, 59 files; reviewed 10 files only (the agent stopped after one chunk) | subagent_type=deep-review-orchestrator | tokens=68260 | tool_uses=13 | duration_s=190 | mode=background | batch=solo
- fix of the scope rules of the review agent | subagent_type=general-purpose (model haiku) | tokens=75078 | tool_uses=8 | duration_s=n/a | mode=background | batch=solo
- code review of all uncommitted changes, 60 files in 6 chunks | subagent_type=deep-review-orchestrator | tokens=98309 | tool_uses=28 | duration_s=587 | mode=background | batch=solo
- generated files left out of a diff review | subagent_type=general-purpose (model haiku) | tokens=70860 | tool_uses=5 | duration_s=48 | mode=background | batch=solo
- getAllByType sorted by name | subagent_type=general-purpose (model haiku) | tokens=72923 | tool_uses=6 | duration_s=35 | mode=background | batch=solo

### Script/command runs
- playwright/run.sh --lint (5b648632, 893 warnings) | duration_s=16 | mode=background | result=fail
- playwright/run.sh --lint (12695e38, 873 warnings) | duration_s=n/a | mode=background | result=fail
- playwright/run.sh --lint (phase 0, 867 warnings) | duration_s=11 | mode=background | result=pass
- playwright/run.sh --lint (phase 0, 862 warnings) | duration_s=n/a | mode=background | result=pass
- playwright/run.sh --lint (phase 1, 801 warnings) | duration_s=n/a | mode=foreground | result=pass
- playwright.sh e2e --full --ux | duration_s=2366 | mode=background | result=fail
- deploy-and-run.sh --restart-infra | duration_s=331 | mode=background | result=pass
- scripts/utils/clock-jump.test.sh | duration_s=1 | mode=foreground | result=pass
- scripts/activity-monitor/run.test.sh (48 checks) | duration_s=n/a | mode=foreground | result=pass
- playwright.sh 07-marketplace-delete-flow --ux | duration_s=106 | mode=background | result=pass
- playwright.sh e2e --full --ux | duration_s=910 | mode=background | result=fail
- playwright.sh e2e --full --ux (--dev-tools stack) | duration_s=688 | mode=background | result=pass
- deploy-and-run.sh --dev-tools --restart-infra | duration_s=155 | mode=background | result=pass
- build-and-test.sh --no-unit --integration --integration-test PassParityTest | duration_s=203 | mode=background | result=pass
- build-and-test.sh taxon integration tests (phase A, 19 tests) | duration_s=184 | mode=background | result=pass
- build-and-test.sh CategoryManagementViewTest (phase B) | duration_s=159 | mode=background | result=pass
- build-and-test.sh new taxon tests (phase C, 35 tests) | duration_s=211 | mode=background | result=pass
- build-and-test.sh TaxonRepositoryTest with the collation switched off (mutation check) | duration_s=134 | mode=background | result=fail (4 expected failures)
- deploy-and-run.sh --dev-tools --restart-infra (new UI code) | duration_s=161 | mode=background | result=pass
- playwright.sh 03-marketplace-promotion-flow (4 runs; the first hit a host freeze, two failed on test helpers, the last passed) | duration_s=155 | mode=background | result=pass
- build-and-test.sh --unit --integration --sandbox (full set) | duration_s=700 | mode=background | result=pass
- playwright.sh e2e --full --ux (full set, final) | duration_s=728 | mode=background | result=pass
- playwright/run.sh --lint (phases 2 to 7: 714, 584, 573, 555 warnings; limit lowered to 555 and checked at 555 and 554) | duration_s=n/a | mode=foreground | result=pass
- playwright.sh e2e --full --ux (phase 2, 90 passed) | duration_s=715 | mode=background | result=pass
- playwright.sh e2e --full --ux (phase 3: 89 passed, 1 failed on a local variable named like its function, fixed; spec 04 then 16 passed) | duration_s=690 | mode=background | result=fail
- playwright.sh e2e --full --ux (phase 4, 90 passed) | duration_s=678 | mode=background | result=pass
- playwright.sh e2e --full --ux (phase 5: 89 passed, 1 failed once in spec 07, not repeated; spec 07 alone 4 passed) | duration_s=714 | mode=background | result=fail
- playwright.sh e2e --full --ux (two runs failed at once because the readiness wait returned before the application was up; the third, 90 passed) | duration_s=12 | mode=background | result=fail
- playwright.sh e2e --full --ux (Playwright 1.66.0: 89 passed, 1 flaky in spec 02) | duration_s=666 | mode=background | result=pass
- scripts/utils/wait-for-app.test.sh (5 checks; 0 of 5 pass on a library that returns at once) | duration_s=1 | mode=foreground | result=pass
- playwright/run.sh readiness scenarios: stopped application (spec 01), reset and restart two minutes after a start (spec 01) | duration_s=47 | mode=foreground | result=pass
- playwright.sh e2e --full --ux (readiness wait, 90 passed) | duration_s=642 | mode=background | result=pass
- build-and-test.sh --no-unit --integration --integration-test PassParityTest (two mutations, then the new row: 22 tests, 1 failed; 22 passed; 23, 1 failed; 23 passed) | duration_s=n/a | mode=background | result=pass
- build-and-test.sh --no-unit --integration --integration-test TaxonPortManagementPageTest (order test; with the old sort the order test fails; 5 tests pass) | duration_s=n/a | mode=background | result=pass
- build-and-test.sh --unit --integration --integration-test TaxonPortManagementPageTest (all unit tests, 5 port tests) | duration_s=344 | mode=background | result=pass
- deploy-and-run.sh --dev-tools (three times) | duration_s=n/a | mode=background | result=pass
- playwright.sh e2e --full --ux (getAllByType order, language switch, 90 passed) | duration_s=648 | mode=background | result=pass
- docs/architecture/scripts/generate-architecture-model.sh and check-architecture-model-freshness.sh | duration_s=n/a | mode=background | result=pass

### Coverage
- review | scope=all uncommitted changes (git diff HEAD) | in_scope=59 | covered=10 | not_covered=49 | not_covered_list=the 4 test files, the playwright files, the scripts, docs/rules/DECISIONS/README/INFRASTRUCTURE, generated architecture and adr-index files, .env and the backlog files (the agent limited the review itself; the agent definition was changed afterwards) | confirmed=0 | rejected=0 | corrected=0 | level=default
- review | scope=all uncommitted changes (git diff HEAD) | in_scope=60 | covered=58 | not_covered=2 | not_covered_list=docs/architecture/architecture-map.html (generated, lenses could not read it in full), docs/architecture/data/architecture-model.json (generated, lenses could not read it in full) | confirmed=0 | rejected=0 | corrected=0 | level=default

### Commands used
- /record-decision | uses=2 | failed=0 | note=a new record for the taxon name collation and an in-place change of the Playwright lint record
- /check-architecture-map | uses=1 | failed=0 | note=reported the map stale after the record and backlog changes, regenerated
- /new-task | uses=2 | failed=0 | note=the tasks for the stale lists and for the test ids and test code
- /deep-review | uses=1 | failed=1 | note=the first review stopped after one chunk of 10 of 59 files; the agent definition was fixed and the second review was dispatched to the agent directly and covered 58 of 60
