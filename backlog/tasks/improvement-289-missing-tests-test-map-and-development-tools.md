# improvement-289: Missing tests, a test map and development tools that show the right state

**Type:** improvement (test gaps, a generated view of the tests, defects of development tools)
**Module:** `marketplace-app/`, `marketplace-orchestrator/`, `marketplace-rest-api/`, `integration-tests/`, `query-lib/`, `playwright/`, `docs/architecture/`, `docs/api-collections/`, `.claude/nav/scripts/`, `scripts/activity-monitor/`, `scripts/ci/`, `scripts/deploy-and-run/`, `scripts/build-and-test/`, `pom.xml`
**Priority:** Top
**When:** independent; planned after improvement-287 and 288, which change the code under test.

## Current state

The full-project review found 78 places of two kinds. No test proves certain site behaviour, refusals, filters and sort orders. The architecture map, the API collection runner and its page, the live monitor and the CI metrics show wrong or lost information.

No page shows which tests reach which operation or rule. Browser tests run in Chromium only, and the accessibility spec checks only the names of icon-only buttons.

## Why change

A rule that no test proves can break unseen. A tool that shows a wrong state makes a person or an agent act on false information.

## Expected benefit

A broken rule fails a test. The map, the runner page and the monitor show the real state. Untested and doubly tested places are read from a generated page instead of being found by new review runs. Engine differences and unnamed controls are caught by the run.

## Approach

One group is one step, in the order of the tree; the test map and the browser checks follow.

Choices the owner already made (2026-12-26):

- All six groups are fixed.
- A thing is checked at the lowest level that can see it; a browser test only for what only the browser shows (the rule is in `.claude/rules.md`). "Playwright gap" in the report names where a gap was found, not where its test must go.
- A new refusal that no test reaches is shown first and fails the build later.
- The readable page of all tests is made by an own script.
- A few WebKit scenarios and an automatic accessibility check are added.
- A limit of about 100 lines for new shell scripts.

How the work goes:

- Test gaps (steps 1-3): each new check is proven by breaking the rule in the product for one run, seeing the test fail and reverting. A test that shows the product is wrong is a bug: report it before changing the product.
- Tool defects (steps 4-6): a finding that needs a run is reproduced before it is fixed (20.201 and 20.202 were read from the code only). After step 4 the map is regenerated and its freshness check run.
- File and line numbers are those of the reviewed state and earlier tasks of the series move them: find the place by name and check that the finding still holds.
- The full test run and one code review close the task.

## Structure and status

```text
289 Missing tests, a test map and development tools that show the right state
├─ 1. Site behaviour that no test of any level checks (G39, 15 findings)   ⬜
├─ 2. Refusals and cross-domain rules that no test proves (G41, 9 findings)   ⬜
├─ 3. Filters, sorting and paging that could be ignored unseen (G42, 18 findings)   ⬜
├─ 4. The architecture map and its indexes show wrong or lost information (G55, 22 findings)   ⬜
├─ 5. The API collection runner and its page mislead (G56, 5 findings)   ⬜
├─ 6. The live monitor and CI metrics show a wrong state (G57, 9 findings)   ⬜
├─ 7. The test map and a readable page of all tests   ⬜
└─ 8. WebKit scenarios and an automatic accessibility check   ⬜
```

## Findings

### Step 1: Site behaviour that no test of any level checks (G39)

Decision: fix.
Recorded decisions to watch: the recorded decision on deep links, the Share button and the sitemap (`marketplace-app`) for P12, P13 and P19; the e2e suite is isolated and parallel, so a new check makes its own data; the closed task 279 only named and split the e2e steps.
Related open task: 283 (collector of e2e findings); P10 touches the forms that task 287 changes.

Here a bare `Pnn` is a browser-test gap of the report; its findings written `14.2-Pnn` are other findings and not part of this task.

| ID | Severity | Where | What to do |
|---|---|---|---|
| V57 | low | `CategoryManagementViewTest.java:129`, `AbstractTaxonManagementView.java:188` | Row names are checked by e2e, the usage count ("{0} ads") nowhere: return a non-empty page and assert the counts. |
| P1 | medium | `AdvertisementCardView.java:224-233`, `AdvertisementViewOverlayModeHandler.java:145` | Nothing shows that a signed-in ordinary user gets no Edit/Delete on another's card and overlay (the server refusal is tested): check that wiring. |
| P10 | medium | `AdvertisementFormOverlayModeHandler.java:390`, `EntityOverlaySupport.java:41` | "Unsaved Changes" is tested only for the account name: test advertisement, profile, category and settings forms, and the browser's leave-page warning. |
| P11 | medium | `SignUpDialog.java:92-129` | The site's sign-up dialog is only filled with valid data: test its validators and refusal messages (REST refusals are covered). |
| P12 | low | `AdvertisementsView.java:125-135` | No address of a deleted or unknown advertisement or profile is visited on the site (today the list shows silently): visit both and assert the outcome. |
| P13 | low | `SitemapController.java:18`, `OgMetaRequestListenerTest.java` | A deleted advertisement leaving the sitemap is tested; add the sitemap after a profile delete and crawler meta tags of a deleted entity. |
| P14 | low | `AttachmentGallery.java:420-424` | Rules and messages are covered by JUnit: add a browser upload of a wrong-type or oversized file. |
| P15 | low | `ContactRevealPanel.java:123-125` | The reveal limit is tested; the site's message on a refused reveal is not. |
| P16 | low | `FeedbackPanel.java:282`, `FeedbackReplyPanel.java:180` | Limits and the self-report refusal are tested: add "no Report button on one's own review or reply" and the reply limit on the screen. |
| P18 | low | `SettingsFormModeHandler.java:246-250` | The page-size range (5-100) has no test, and the site's save path checks no bounds: test the form's refusal. |
| P19 | low | `AdvertisementCardView.java:237-242` | No scenario checks the address a Share button copies, and a card Share that does nothing passes: assert the copied address. |
| V109 | low | `TimelineQueryBlockTest.java:51`, `QueryBlock.java:49-51` | The actor row's handler could do nothing: assert that Apply is highlighted, not only "not the action block". |
| V112 | low | `AbstractEntityOverlaySaveTest.java:62`, `AbstractEntityOverlay.java:90` | After a stale write only the notification is verified: verify `afterSave(false)` / the Save button state. |
| V113 | low | `ApiKeysViewModeHandler.java:170-172`, `ApiKeysViewModeHandlerTest.java:126` | Only already-revoked and not-found are exercised: add an unexpected revoke failure (unit level, not reachable from the screen). |
| V127 | low | `PublicContentCache.java:19`, `PublicContentCacheTest.java:26` | Lifetime and maximum size of public content are untested: add unit tests for both. |

### Step 2: Refusals and cross-domain rules that no test proves (G41)

Decision: fix.
Recorded decisions to watch: a not-deleted advertisement is not restored (V15); the last administrator stays and REST answers 409 (V70); one starter owns promotion placements (V64).
Related open task: none.

| ID | Severity | Where | What to do |
|---|---|---|---|
| V15 | low | `AdvertisementRestoreService.java:80` | The "is not deleted" refusal is exercised by no test (the deleted-owner half is covered): test it through the service. |
| V36 | medium | `TaxonAssignmentRepository.java:54-60`, `TaxonAssignmentRepositoryTest.java:70-79` | Unassign ignoring the entity type would pass: give two entity types the same id and check the other keeps its taxon. |
| V47 | low | `SignUpDto.java:23`, `UserMatrixScenarioTest.java:60` | The 254-character e-mail limit could go unseen (the test value already fails the format check): submit a well-formed address over 254 characters. |
| V63 | medium | `EntityExistenceService.java:28-45`, `EntityExistenceServiceTest.java:49-78` | Every port answers the same set, so a type routed to another domain's port passes: give each port its own answer. |
| V64 | low | `PromotionRefreshService.java:47-54` | Loss of the start-up trigger of the recount would pass: test that the application-ready event runs it. |
| V70 | medium | `ApiExceptionHandler.java:65-69, 83-87`, `ApiExceptionHandlerTest.java:78-82, 174-178` | Only messages are asserted: assert 409 for the deleted-taxon refusal (reachable by one PUT) and the last-administrator one (handler test). |
| V89 | low | `PromotionPlacementRepositoryTest.java:123`, `PromotionPlacementRepository.java:68-71` | Removing a placement could ignore the entity type: add a row of another type with the same id and check it stays. |
| V116 | low | `ProviderProfileSaveServiceTest.java:360-368`, `ProviderProfileSaveService.java:135-137` | No failing profile delete checks the daily deletion limit: assert that a refused delete (stale version) is not counted. |
| V136 | low | `UserPurgeEligibilityServiceTest.java:39-50, 68-74` | The two owner ports are never stubbed together, so profile owners could be purged when both modules are present: stub both. |

### Step 3: Filters, sorting and paging that could be ignored unseen (G42)

Decision: fix.
Recorded decisions to watch: REST filters bind onto the domain DTOs; the moderation queue is filtered and sorted in SQL; level 3 tests take the expected order from recorded timestamps.
Related open task: 283 (near P21).

V19, V42, V50, V51 and P21 are one gap (the updated-date range) seen at several levels: plan them together.

| ID | Severity | Where | What to do |
|---|---|---|---|
| V19 | low | `AdvertisementRepository.java:60-61` | An ignored updated-date filter, or one bound to `created_at`, passes: assert an updated range that leaves rows out. |
| V27 | low | `AuditLogRepository.java:132-157`, `AuditLogRepositoryTest.java:349-369` | Only an inverted default order is caught: assert ascending and user-chosen sort at repository and REST level. |
| V30 | low | `FeedbackRepository.java:192-197, 533` | Type sorting of the moderation queue is covered; ordering by `createdAt` is asserted nowhere: assert it. |
| V42 | low | `AdvertisementRepository.java:58-61` | Ignored `updatedAtStart`/`updatedAtEnd` and an unbound REST `createdAtEnd` pass: add cases that exclude rows over REST. |
| V44 | low | `AuditApiControllerTest.java:67`, `AuditHistoryScenarioTest.java:68-70` | Nothing shows that REST filter and page parameters of the audit timeline reach the query: assert them. |
| V50 | low | `UserRepository.java:61-64` | No test expects users to be left out by `updatedAtStart`/`updatedAtEnd`: add one. |
| V51 | medium | `ProviderProfileRepository.java:58-61` | An ignored `updatedAtStart`/`updatedAtEnd` for provider profiles passes: add cases that leave rows out. |
| V56 | low | `AbstractTaxonManagementView.java:161-163` | A page size fixed at 20 instead of the pagination bar's passes: set size 5 and count the rows. |
| V67 | low | `ModerationApiController.java:55-63` | The controller could hand the service another filter than the bound one: capture and assert it. |
| V68 | low | `AuditApiController.java:56` | The bound audit filter may not be passed to the service and no test would see it: assert it arrives. |
| V73 | low | `OrderByBuilder.java:33-36`, `OrderByBuilderTest.java:105-126` | Default directional fields are tested only with an empty `Sort`: test with a caller sort. The report notes that a type sort orders by id before date. |
| V88 | low | `TaxonRepositoryTest.java:405` | `updatedAtStart` is only tested expecting nothing: add a case that keeps rows. |
| V90 | low | `QueryDateTimeField.java:61` | The end-of-day constant is tested, its use in the field is not: assert the value the field produces. |
| V102 | low | `ProviderProfilePaginationScenarioTest.java:187`, `ProviderProfileApiController.java:74` | Only `updatedAt,desc`, equal to the default, is requested: request `asc`. |
| V103 | low | `UserPaginationScenarioTest.java:150-153`, `UserRepository.java:100` | Names and e-mails sort alike, so sort by e-mail could sort by name: seed data that orders differently. |
| V135 | low | `PageLinkHeaderBuilder.java:21-22`, `PageLinkHeaderBuilderTest.java:35-48` | A swap of the `first` and `prev` links would pass: assert each URL together with its rel. |
| T5 | low | `FeedbackRepository.java:219`, `FeedbackRepositoryTest.java:166-177` | Dates rise with ids, so newest-first by date is unproven for reviews and the queue's date sort: seed dates out of id order. |
| P21 | medium | `playwright/e2e/_flows/filter.flow.js:486-503` | The updated-date filter has no zero-result case (advertisements, users, providers), so an ignored filter passes: add one. |

### Step 4: The architecture map and its indexes show wrong or lost information (G55)

Decision: fix.
Recorded decisions to watch: none named by the report; the map's recorded search decision keeps data out of inline handlers (follow it for 20.302).
Related open task: 142 (same generator and map).

Paths are under `docs/architecture/` unless they start with `.claude/`.

| ID | Severity | Where | What to do |
|---|---|---|---|
| 20.302 | medium | `page/adrs.js:49`, `page/core.js:39` | A quote in a decision's title or status breaks its `onclick` (51 of 270 entries): keep the data out of the inline handler. |
| 20.303 | medium | `page/system.js:193` | README links containing `/` are resolved from the repository root (110 open the wrong place): resolve against the README's folder. |
| 20.304 | medium | `scripts/model/pipelines-backlog.sh:103` | The backlog order is silently lost: the header is now `Priority, Tier, Task` with titled links, parse that. |
| 20.305 | medium | `scripts/model/pipelines-backlog.sh:82-85` | Task descriptions are printed twice (awk `exit` still runs `END`): print once. |
| 20.306 | medium | `scripts/generate-architecture-model.sh:190` | Agents sit in subfolders and the search stops at depth 1, so the map shows 0 agents: search the subfolders. |
| 20.307 | medium | `scripts/model/metrics.sh:28, :36`, `scripts/generate-architecture-model.sh:83` | With no Sonar analysis the run exits 1 with no message, and `head -1` can end it by SIGPIPE: handle both so the messages and the rescan are reached. |
| 20.308 | low | `scripts/liquibase-schema-to-json.js:28-100` | `addUniqueConstraint` is not parsed, so two composite constraints are missing from the ERD: parse it. |
| 20.309 | medium | `scripts/model/bounded-contexts.sh:204-208` | Hook implementations are searched only in `spi` folders (five hooks missed): search wider and add the REST API case. |
| 20.310 | medium | `scripts/model/spi-map.sh:211`, `page/spi-map.js:109` | The grep fallback counts factory-bean declarations as callers while the page says "bytecode analysis": exclude them and name the real source. |
| 20.311 | medium | `page/diagram-engine.js:16` | The `([...])` shape is not parsed (edges dropped) and `[/.../]` keeps its slashes: add both shapes. |
| 20.312 | low | `scripts/model/pipelines-backlog.sh:80` | A multi-line `**Status:**` block leaks into the description: skip the whole block. |
| 20.313 | low | `scripts/generate-architecture-model.sh:171-175` | `README.md` is counted as a command: skip it as the agent loop does. |
| 20.314 | low | `page/system.js:202-270` | `---` rules print as text and escaped pipes split table cells (cut commands in `INFRASTRUCTURE.md`): render both. |
| 20.315 | low | `page/backlog.js:12-13` | "low-medium" is ranked as medium: test it first. |
| 20.316 | low | `page/system.js:169, :177` | The orchestrator text prints an empty compile-scope list: handle the empty case. |
| 20.317 | low | `page/core.js:33-36` | 8 colours serve 17 domains while the legend says colour means domain: give each domain its own or change the legend. |
| 20.318 | low | `scripts/generate-architecture-model.sh:328` | JSON is inlined into `<script>` without escaping `</`: escape it (latent). |
| 20.319 | low | `scripts/model/code-signals.sh:22-29` | A corrupt ArchUnit metrics file reads as "not owned", so lists come out empty with tracebacks: return "unknown" so grep takes over. |
| 20.320 | low | `page/search.js:85, :93` | Enter on an emptied search box opens the previous first hit: clear the hits. |
| 20.321 | low | `page/system.js:192` | In-page anchor links of the root README print as literal markdown on the first screen: render them. |
| 20.401 | medium | `.claude/nav/scripts/generate-adr-index.sh:102` | Metadata lines right after `**Status:**` are read as part of it (51 broken rows, a lost cross-listing, also in the map's model): stop the status there. |
| 20.409 | low | `architecture-doc.sh:51` | Only 3 of the 8 pointer `DECISIONS.md` files are copied back from the container: take the list the generator builds. |

### Step 5: The API collection runner and its page mislead (G56)

Decision: fix.
Recorded decisions to watch: none.
Related open task: none.

Paths are under `docs/api-collections/`.

| ID | Severity | Where | What to do |
|---|---|---|---|
| 20.402 | medium | `scripts/run-node.sh:38` | `API_BASE_URL` is not passed into the container, so the variable form runs against the default application and reports success: pass it. |
| 20.412 | low | `scripts/run-flows.mjs:208` | The non-administrator note names flows that `--role` had excluded: list only the selected ones. |
| 20.413 | low | `flow-runner/page/js/mcp-catalog.js:94` | The `default <word>` guess prefills `sort: "is"` for the audit timeline, and the call fails: take no default from running prose. |
| 20.414 | low | `flow-runner/page/js/flow-detail.js:97` | Removing a key from the settings JSON and applying keeps the old override: replace the values instead of merging. |
| 20.418 | low | `flow-runner/page/js/pm-shim.js:39` | `to.be.a("object")` accepts `null` and arrays, unlike Postman: match Chai. |

### Step 6: The live monitor and CI metrics show a wrong state (G57)

Decision: fix.
Recorded decisions to watch: the script result envelope (every script ends with one machine-readable success or error block).
Related open task: none.

20.212 produces the case of 20.202: fix them together.

| ID | Severity | Where | What to do |
|---|---|---|---|
| 20.201 | medium | `scripts/ci/dagu-rest-run-monitor.py:56, :115, :211-212, :220` | A stopped run is labelled `aborted`; neither it nor `rejected` counts as finished, so the monitor polls forever: add both, also for steps. |
| 20.202 | medium | `scripts/activity-monitor/run.sh:839-849` | On a non-zero exit with no error block and all seen steps `ok`, the tree shows no failure (also on the auto-reset retry): mark it failed. |
| 20.204 | low | `scripts/activity-monitor/profiles/agentic.sh:38` | Field extraction stops at an escaped quote, so a failed CI step's reason is cut: read the whole value. |
| 20.206 | low | `scripts/activity-monitor/run.sh:321, :393` | Steps not yet started show "container not found" as a stall warning while at most 2 run: do not warn before the container exists. |
| 20.207 | low | `scripts/activity-monitor/run.sh:810-814` | Lines appended between `wc` and `tail` are processed twice and tallies can exceed the total: read exactly to the measured size. |
| 20.208 | low | `scripts/activity-monitor/run.sh:555, :697, :853-854` | `--watch` can read an empty or stale tree: write the tree atomically and write `exit_code` after the last flush. |
| 20.209 | low | `scripts/ci/dagu-rest-run-monitor.py:107-116` | If the baseline request fails, an old finished run is reported as this one: do not take an old result without a baseline. |
| 20.210 | low | `scripts/ci/dagu/pipeline-metrics.py:55` | `generatedAt` is always empty, the run being unfinished when it is read: record another time (the empty step durations are X6, task 285). |
| 20.212 | low | `scripts/deploy-and-run/run.sh:83, :166` | The ERR trap is not inherited by functions, so their failures print no banner, log tail or error block: fix; `set -E` alone would break the `set +e` block of `configure_seaweedfs`. |

### Step 7: The test map and a readable page of all tests

Decision: build both; a new refusal that no test reaches is shown first and fails the build later. Owner's condition of the research: everything is collected from code and reports, no hand-kept mapping.
Recorded decisions to watch: the architecture map is the one documentation site; its Code Quality screen links real reports as plain relative links, and the freshness check ignores data of local runs.
Related open task: none.

Where the plans are, in the review report (not copied here):

- Readable page of all tests: "14.1 result", "Stage 3: page". Its step 3.1 depends on step "1.1 Check the report behaviour" of the same plan: run that trial first if no earlier task has.
- Test map (which tests reach each REST operation and each refusal): "14.10 Coverage screen: research" and "14.11 result", five stages, each needing its own yes; stages 3-5 are trials.

Open, to ask when this node is planned:

1. Start stage 1 of the test map, or stages 1 and 2 together? The report recommends both together.
2. Rules visible only in the interface: no row (the report's recommendation), or a short tag in Playwright tests?

To settle at planning:

- The page script of "14.1 result" is planned as about 120 lines of bash with embedded Python, above the limit of about 100 lines decided later.
- The same research proposed the page after the pilot of the test standard; the pilot is in task 290, after this one.
- Its counts are of 2026-12-24: measure again. Of the two refusals its trial found reached by no test, one is V15; the other (a reply to a review outside a provider profile) is in no step of this task.

### Step 8: WebKit scenarios and an automatic accessibility check

Decision: add a few browser scenarios on WebKit and an automatic accessibility check.
Recorded decisions to watch: the e2e suite is isolated and parallel with own data per test; a missing role or accessible name is fixed in the application.
Related open task: 283 (same suite).

- Today `playwright/playwright.config.js` names no browser, so only Chromium runs, and `playwright/e2e/08-accessibility.spec.js` checks only the names of icon-only buttons.
- A wider scan needs a new dependency (report, decision D5 of node 15): library, version and rule set are chosen and shown at planning, as are the scenarios that run on WebKit; check that the pinned Playwright image runs WebKit.
- The scan waits for the tab content before it reads it; today's spec does not (finding 2.9, fixed in task 285).
- An automated scan finds only part of the problems; say so where the check is described.
- Measure the added run time.

## Related

- [review report](../completed/tasks/improvement-284-full-project-review-and-documentation-audit.md): the full evidence of every finding ID is there.
- [improvement-283](improvement-283-e2e-and-scenario-page-findings-collector.md): near steps 1, 3 and 8.
- [improvement-142](improvement-142-architecture-map-bounded-contexts-follow-ups.md): near step 4.
- Neighbour tasks of this series: 285 scripts/tests/AI rules, 286 libraries/infrastructure, 287 photos/forms/history, 288 protection before launch, 289 missing tests/tools (this one), 290 cleanup.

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
