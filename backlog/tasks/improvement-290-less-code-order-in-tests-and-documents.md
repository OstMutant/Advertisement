# improvement-290: Less code, order in the tests and documents that match the code

**Type:** improvement
**Module:** `marketplace-app`, `marketplace-orchestrator`, `marketplace-rest-api`, `marketplace-mcp`, `integration-tests`, `platform-commons`, `query-lib`, `advertisement-spring-boot-starter`, `attachment-spring-boot-starter`, `audit-spring-boot-starter`, `auth-spring-boot-starter`, `contact-spring-boot-starter`, `feedback-spring-boot-starter`, `provider-profile-spring-boot-starter`, `taxon-spring-boot-starter`, `user-spring-boot-starter`, `docs`, `.claude`, `scripts` (documents only), `README.md`
**Priority:** Top
**When:** independent; the last of the series.

## Current state

A full-project review (2026-12-24 to 2026-12-26) recorded 232 findings in 14 groups that belong here. The owner
rejected 3 of them; 229 stand:

- main code that has no caller, cannot run, or says the same thing twice;
- tests that repeat their preparation, have a name or a setup that claims more than is checked, or hold dead
  lines; architecture rules with gaps;
- documents that differ from the code, and `docs/best-practices.md` with wrong facts and sources, missing
  practices and no web-application area.

The findings were reached mostly by reading.

## Why change

Unused and duplicated code still has to be read, tested and kept in step, and some copies have already diverged
(category controls, the refresh button, the edit-window boundary). A test whose name or preparation misleads hides
what is covered. A wrong document is followed by the next person or agent.

## Expected benefit

Less main and test code, one place for each repeated thing, tests whose name and preparation say what they prove,
a written standard for later tests, and documents that match the code.

## Approach

1. One group is one step, in the order of the tree. Nodes 15 and 16 are the extra items: node 15 (rules file and
   pilot) is done after step 5 and before steps 6-8; node 16 after step 9.
2. Before a fix, check that the finding still holds: tasks 285 to 289 run first and change the same code, tests
   and documents. The line numbers are those of commit `570b62e3`; `git show 570b62e3:<path>` shows the line as
   the review saw it.
3. A finding that needs a run is reproduced before it is fixed (for example 1.4, 1.45, 14.12-202, 14.12-919).
4. Choices the owner made (2026-12-26): every group here is fixed; 1.12, 9.1 and 9.2 are rejected. The test
   standard is accepted, with no new test libraries and no `@Nested`; the MCP tests are renamed.
   `docs/best-practices.md` gets the corrections, the additions and a new web-application area (G47, G48, G49),
   and decision records stay edited in place. Run-time null checks, choosing by type and the long browser
   scenarios stay as they are. All of 16.1 to 16.4 become work; the decision against a shared view/edit base of
   the overlays stays.
5. Not steps: the groups G60, G61, G62, G63, G64, G65 and G67 of the report. A test class is fixed by them when it
   is edited for another reason, this task included: before editing a test class, search the report for its name
   and fix its findings of those groups in the same pass.
6. Never grouped, to look at while there:
   - the side note of finding V73 (report section 18.3): sorting the moderation queue by type orders the entries
     of one type by row id before creation time, because the list default claims `createdAt` before the tiebreaker
     of the type field (`OrderByBuilder.java:33-36`, `FeedbackRepository.java:192-197`); look at it in step 2;
   - the report's "14.5 result, part 1" inventory (classes over 400 lines, identical helper bodies, inline SQL in
     tests; approximate, counted by script): use it in steps 6 to 9.
7. Work that another task of the series does: 16.1 (task 287) covers 9.3, 1.40 and most of 1.39; 16.2 (task 288)
   covers 9.5; 19.504 (task 288) is fixed together with 1.69. Here: confirm, and do only what is left.
8. On the way: a decision record changes through `/record-decision` and the ADR index is regenerated; a removed
   class or member is taken out of the documents that name it (`/sync-docs` at the end); the architecture map is
   regenerated once, after all edits.
9. The full test run and one code review close the task: `bash scripts/build-and-test.sh --unit --integration
   --sandbox`, the full Playwright `e2e --full --ux` run (steps 1 and 3 change the UI), then the review.

## Structure and status

```
1   Code that need not exist (G17, 16 findings) ⬜
2   Feedback domain clean-up (G18, 6 findings) ⬜
3   Duplication in the UI (G21, 14 findings, 1 of them rejected) ⬜
4   Small conventions (G22, 12 findings) ⬜
5   Suspicions (G25, 8 findings, 2 of them rejected) ⬜
6   Feedback and restore tests repeat themselves (G45, 17 findings) ⬜
7   REST tests copy the same helpers (G46, 11 findings) ⬜
8   Tests whose name or preparation misleads, or whose check proves less than it says (G59, 32 findings) ⬜
9   Dead test code (G66, 17 findings) ⬜
10  Architecture tests have gaps (G58, 6 findings) ⬜
11  Documentation that differs from the code (G16, 47 findings) ⬜
12  docs/best-practices.md: wrong facts, sources and wording (G47, 21 findings) ⬜
13  docs/best-practices.md: practices missing in the existing areas (G48, 19 findings) ⬜
14  docs/best-practices.md: a new area for web applications (G49, 6 findings) ⬜
15  Test standard as a rules file, tried on the pilot classes first (before nodes 6-8) ⬜
15.1  The rules file ⬜
15.2  Pilot baseline ⬜
15.3  Pilot: feedback tests ⬜
15.4  Pilot: restore test ⬜
15.5  Proof of the pilot and the owner's look ⬜
16  Rename the tests of the MCP module (after node 9) ⬜
```

## Findings

### Step 1: Code that need not exist (G17)

Decision: fix (2026-12-26).
Recorded decisions to watch: the orchestrator record that service-boundary rules live in `marketplace-orchestrator` names code of 1.1 and 1.26; the platform-commons record on `ComponentFactory` names a member of 1.46.
Related open task: 226.

| ID | Severity | Where | What to do |
|---|---|---|---|
| 1.1 | medium | `FeedbackRepository.java:429`, `FeedbackService.java:335`, `FeedbackPort.java:85`, `FeedbackAccessService.java:118` | Four old moderation lists (six repository reads) are dead through five layers, only tests call them (~120 lines). Delete them with their tests. |
| 1.4 | medium | `AttachmentGallery.java:339`, `:381`, `AttachmentMediaService.java:60` | The "upload into an existing entity" branch cannot run (~25 lines). Confirm, then delete. |
| 1.26 | low | `TaxonLookupService.java:43`, `ActorIdentityService.java:25`, `AuthorizationService.java:70`, `:100` | `TaxonLookupService.findById`, `ActorIdentityService.link` and `requireCanEditRole(id)` (the only caller of `canEditRole(id)`) have no production caller (~14 lines). Delete. |
| 1.38 | low | `pom.xml` of `marketplace-orchestrator`, `marketplace-rest-api` and the advertisement, attachment, audit, contact, feedback, provider-profile, taxon and user starters | Unused `org.jetbrains` dependency (~60 lines). Remove it and build. |
| 1.44 | low | eight DTOs, 14 entities, `FeedbackRating.java` | `@FieldNameConstants` whose `Fields` nobody uses; `FeedbackRating` is referenced nowhere (~70 lines). Remove. |
| 1.46 | low | `RateLimiter.java:46`, `TooManyAttemptsException.java:11`, `ComponentFactory.java:32` | Alias and test-only members (~15 lines). Delete. |
| 1.49 | low | `AttachmentMediaContentType.java:15`, `ProviderProfileSnapshotDto.java:41`, `TaxonFilterDto.java:43` | Members that only one module or only tests need sit in the shared kernel. Move to the user or delete. |
| 1.53 | low | `CustomSort.java:53` | Re-implements `Sort.equals` (~17 lines). Use `Sort.equals`. |
| 1.54 | low | `QueryStatusBar.java:34` | Configurable labels are always the default (~18 lines). Remove the configuration. |
| 1.55 | low | `MarketplaceUiConfiguration.java:25` | The component scan repeats the application's; `ValidationService` is declared as `@Service` and as `@Bean` (~8 lines). Keep one of each. |
| 1.56 | low | `I18nKey.java:37`, `:176`, `:345` | Unused keys. Delete them and their texts; keep the `login.*` texts, the HTML template uses them. |
| 1.57 | low | `AccessEvaluator.java:35`, `:49` | Methods kept alive only by tests. Delete them with those tests (same test class as 14.12-603). |
| 1.62 | low | `AttachmentRepository.java:215`, `AttachmentSnapshotService.java:37` | Methods used only by tests (~24 lines). Delete; move any check still wanted to the production path. |
| 1.65 | low | `001-taxon.xml:20`, `DefaultTaxonPort.java:147` | `Taxon.code` is never set in production. Check the REST clients first; if none needs it, remove it (the column by a new changelog). |
| 1.66 | low | `UserPrincipal.java:30` | Overrides four `UserDetails` defaults (~20 lines). Remove the overrides. |
| V16 | low | `FeedbackAccessService.java:118-145` | The four hidden and confirmed-violation list methods have no caller in any UI or REST path. They go with 1.1; no test to write. |

### Step 2: Feedback domain clean-up (G18)

Decision: fix (2026-12-26).
Recorded decisions to watch: the orchestrator record that the moderation queue filters, sorts and pages in SQL.
Related open task: none.

| ID | Severity | Where | What to do |
|---|---|---|---|
| 1.20 | medium | `FeedbackService.java:98`, `:192`, `FeedbackRepository.java:270` | Saving rebuilds objects only to pass an id and has a branch that only tests reach (~40 lines). Pass the id, delete the branch. |
| 1.21 | medium | `FeedbackService.java:245-328` | Moderation of reviews and of replies is written twice (~35 lines). One path for both. |
| 1.24 | medium | `FeedbackRepository.java:181`, `:194`, `:511` | The moderation filter and sort use raw strings against the query-lib rule (~20 lines). Use the typed `Fields` constants. |
| 1.25 | medium | `FeedbackRepository.java` | 563 lines hold three subjects over five tables. Split by subject. |
| 1.39 | low | `FeedbackSnapshotDto.java:22`, `FeedbackCommentSnapshotDto.java:22` | Identical snapshot records (~20 lines). Most is covered by 16.1 (task 287); do what is left, stable snapshot type names unchanged. |
| 1.45 | low | `FeedbackDto.java:26`, `FeedbackCommentDto.java:23`, `FeedbackService.java:407` | The edit window is computed three times and the boundary differs. One method (in `FeedbackEditPolicy`) used by all three. |

### Step 3: Duplication in the UI (G21)

Decision: fix, 1.12 rejected as a recorded decision (2026-12-26).
Recorded decisions to watch: separate City and Category edit classes stay (1.12); 1.7 and 1.8 follow the record on the providers public catalog; no shared view/edit base for the overlays; closed tasks 111, 200, 208.
Related open task: 055.

| ID | Severity | Where | What to do |
|---|---|---|---|
| 1.2 | medium | the six `*QueryBlock.java`, `I18nKey.java:183` | The same date-range row is built 10 times and 32 keys carry 4 texts (~110 lines). One builder, four keys. |
| 1.3 | medium | five form handlers, `AbstractFormOverlayModeHandler.java:16` | Save/discard buttons and dirty tracking are repeated (~75 lines). Move to the base; a `Binder` listener and `setReadOnly` cover it. |
| 1.5 | medium | `SettingsFormModeHandler.java:73` | Seven settings are written out by hand in about ten places, with dead null fallbacks (~55 lines). Drive them from one list. |
| 1.6 | medium | `AdvertisementFormOverlayModeHandler.java:164`, `ProviderProfileFormOverlayModeHandler.java:201`, both query blocks | Category and city controls are duplicated and diverged: only one limits the count (~55 lines). One control; settle the limit first. |
| 1.7 | medium | `AdvertisementOverlay.java:61`, `ProviderProfileCatalogOverlay.java:62` | Deep-link and history code is duplicated, with a copy of a private CSS class name (~40 lines). Share it without a base class; correct the outdated record (see 6.1, 6.2). |
| 1.8 | medium | `ProviderProfileViewModeHandler.java:216`, `ProviderProfileDeleteUtil.java:20` | The delete flow is implemented twice; the helper takes 6 positional parameters (~30 lines). One flow, together with 16.3. |
| 1.10 | medium | `MainView.java:81` | Six tabs are registered by hand into three parallel maps (~30 lines). One table. |
| 1.11 | medium | `AdvertisementsView.java:160`, `UserView.java:149`, `AbstractTaxonManagementView.java:118` | Refresh button and change check are repeated and already diverged (~25 lines). Share them; `refresh()` keeps the form the app rules require. |
| 1.52 | low | `FeedbackPanel.java:307` | 6 positional parameters and the same visibility switch three times (~20 lines). Reduce. |
| 1.58 | low | `DialogLayout.java:12`, `BaseDialog.java:8` | An empty slot and an empty method; the confirm footer is duplicated (~25 lines). Remove and share. |
| 1.59 | low | `ChipRowUtil.java:15`, `TaxonChipRowUtil.java` | Two builders of one chip row. Keep one. |
| 16.3 | optional | `AdvertisementCardView.java:267`, `UserView.java:190`, `ProviderProfileViewModeHandler.java:224`, `ProviderProfileDeleteUtil.java:30`, `AbstractTaxonManagementView.java:258`, `:274`, `ModerationView.java:255`, `:270` | Eight copies of one try/catch around a clicked action. One helper (report "Step 3. 16.3, failure helper"); the log line loses the record id, so say so in the review. |
| 16.4 | optional | `AccountOverlay.java:248` | Account tabs live in three parallel lists. One `EnumMap` (patch in report "Step 4. 16.4"); try tab switching with unsaved changes in a browser. |

Rejected, not to be done: 1.12 (identical City and Category edit classes are a recorded decision).

### Step 4: Small conventions (G22)

Decision: fix (2026-12-26).
Recorded decisions to watch: none.
Related open task: none.

| ID | Severity | Where | What to do |
|---|---|---|---|
| 1.37 | low | the REST controllers, `TaxonCatalogService.java:55`, `AccountOverlay.java:130`, `AdvertisementOverlay.java:109` | Missing `@NonNull` on public parameters and missing section headers. Add them. |
| 1.40 | low | `AdvertisementSnapshotDto.java:58`, `ProviderProfileSnapshotDto.java:63` | Category and city diff code is copied (~18 lines). Covered by 16.1 (task 287); confirm only. |
| 1.41 | low | `ValidRangeValidator.java:67`, eleven `@ValidRange` uses | The validator builds its own message and ignores every `message`; its logger is declared by hand. Honour or remove `message`; use `@Slf4j`. |
| 1.42 | low | `integration-tests` `*ServiceTestSupport`, nine utility classes | Wrappers of a constructor and hand-written private constructors (~53 lines). Remove the wrappers, use Lombok. |
| 1.43 | low | `platform-commons/core/AuthServer*.java` | Six auth constant holders sit in `core`, five with one constant (~30 lines). Join them in an auth package. |
| 1.48 | low | `JsonScenarioUtils.java:9`, `ExercisedOperations.java:16` | Small duplication in test helpers. Join. |
| 1.50 | low | `UserSettingsDto.java:21`, `:51` | Five of seven page sizes are stated twice. State each once; stored JSON must still read the same. |
| 1.60 | low | `RoleChecker.java`, `OwnershipChecker.java` | Two beans for field comparisons (~35 lines). Replace with plain comparisons where used. |
| 1.64 | low | `DefaultTaxonPort.java:225`, `TaxonService.java:171` | A private copy of a shared DTO, hand-built snapshots, raw locale literals (~30 lines). Use the shared type, mapper and constants. |
| 1.69 | low | `UserRepository.java:91`, `ProviderProfileRepository.java:131` | Column lists are repeated and a finished ORDER BY clause is edited as text. One list; build the order properly. With 19.504 (task 288). |
| 1.70 | low | `AuthServerProperties.java:28`, `CimdRegisteredClientRepository.java:80` | Repetition; `ApiKeyHasher` also hashes refresh tokens. Remove the repetition, fix the name; stored hashes must not change. |
| 1.71 | low | taxon and feedback `*CrudRepository`, `UserPreferencesRepository.java:45` | Public `CrudRepository` interfaces and a nullable `findLocaleByActorId`. Follow the convention (`Optional`). The `Default*Port` name is allowed, leave it. |

### Step 5: Suspicions (G25)

Decision: fix with G17 and G20 (G20 is in task 288); 9.1 and 9.2 rejected (2026-12-26).
Recorded decisions to watch: one typed factory bean per UI component type stays (9.1).
Related open task: none.

| ID | Severity | Where | What to do |
|---|---|---|---|
| 9.3 | - | the snapshot DTOs | A field table per snapshot instead of `diff` plus `allFields` (~40 lines). Covered by 16.1 (task 287); confirm only. |
| 9.4 | - | `JdbcAuditingConfig.java:16` (located when this task was written) | `@EnableJdbcRepositories` points at `org.ost.marketplace.repository`, which does not exist. Remove the annotation, keep the auditing. |
| 9.5 | - | the REST controllers | 30 repeated 429 responses could be one annotation. Covered by 16.2 (task 288); confirm only. |
| 9.6 | - | `SqlFilterBinding.java`, `OffsetPageable.java`, `AttachmentGalleryService.FormHandle` | Three abstractions with one use. Keep `OffsetPageable` (offsets `PageRequest` cannot give, `UserService.java:91`); inline the other two if the result reads better. |
| 9.7 | - | 24 places | The timestamp conversion is copied 24 times. One helper. |
| 9.8 | - | `AdvertisementFormOverlayModeHandler.java` | 17 dependencies in one form handler. Reduce after 1.3 and 1.6, split by subject if still too many. |

Rejected, not to be done: 9.1 (a recorded decision rejects one generic factory for the UI beans), 9.2 (`McpOriginFilter` already uses the SDK validator; an own provider bean is rejected by record).

### Step 6: Feedback and restore tests repeat themselves (G45)

Decision: fix, by the test standard of 14.1, pilot first (2026-12-26).
Recorded decisions to watch: no decision on JUnit tests; closed task 279 measured the same question for Playwright and refactored nothing.
Related open task: 133 (entry 7, near).

The pilot (node 15) already splits `FeedbackServiceTest` and shortens the restore test; this step does what it leaves.

| ID | Severity | Where | What to do |
|---|---|---|---|
| 14.2-K2 | - | `FeedbackServiceTest.java:163`, `:436` | Six copies of "read the aggregate, assert count and average". One `assertAggregate`, as `FeedbackAggregateRaceTest` has. |
| 14.2-K3 | - | `FeedbackServiceTest.java:514` | Row-count queries are written inline five times there and twice in `FeedbackRepositoryTest`, which has `countByIds`. One helper. |
| 14.2-P5 | - | `FeedbackServiceTest.java:514` | Raw row-count SQL sits in test bodies. Same helper as K3. |
| 14.2-K5 | - | `FeedbackRepositoryTest.java:189` | Three paging tests repeat the collect-three-pages-of-two loop. One helper. |
| 14.2-K6 | - | `FeedbackRepositoryTest.java:603` | The moderation-queue tests repeat the full `findModerationQueuePage` call. One `queue(filter)` helper. |
| 14.2-P6 | - | `FeedbackRepositoryTest.java:564` | Two `deleteByEntity` tests repeat five "rows are still there" checks. One check helper. |
| 14.2-K4 | - | `FeedbackServiceTest.java:312` | Backdating `created_at` is implemented three times. One method. |
| 14.2-K7 | - | `FeedbackServiceTest.java:670` | Two hand-built concurrent-start harnesses. Keep one. |
| 14.2-K8 | - | `FeedbackServiceTest.java:66` | Service test (823 lines) and repository test (780) each mix topics. Split by topic (about 400 lines is the signal). |
| 14.2-P2 | - | `FeedbackRepositoryTest.java:50` | One class covers persistence, constraints, paging, aggregates, deletion and the queue. Split by topic. |
| 14.2-P8 | - | `FeedbackServiceTest.java:137` | Tests that differ only in input or expected value. Named parameterized cases. |
| 14.2-C2 | - | `FeedbackServiceTest.java:514` | Inline count chains: one `countRows(sql, id)` helper; `countByIds` in the repository test (~22 lines). |
| 14.2-C3 | - | `FeedbackRepositoryTest.java:635` | The same queue call six times: `queue(filter)` helper (~7 lines). |
| 14.2-C4 | - | `FeedbackRepositoryTest.java:189` | The same paging loop three times: `pagedIds` helper (~3 lines). |
| 14.2-K13 | - | `RestAdvertisementRestoreTest.java:333` | The `deletedAdvertisement` overload with a separate `deleter` has one caller, which passes the owner. Remove it. |
| 14.2-P13 | - | `RestAdvertisementRestoreTest.java:259` | Raw SQL and full PUT chains sit in test bodies. Named helpers. |
| 14.2-C8 | - | `RestAdvertisementRestoreTest.java:327` | Unused overload, and `listedIds()` and `mediaIds` are one "read the ids at this URL" helper (~14 lines). |

### Step 7: REST tests copy the same helpers (G46)

Decision: fix, by the test standard of 14.1, pilot first (2026-12-26).
Recorded decisions to watch: closed task 256 moved the taxon helpers of the REST tests to one place.
Related open task: 133 (entry 31, the level 3 copies); update that entry for what is gone.

Step 4.1 of the report's 14.1 plan gives the exact shared `etagOf`, `historyEntries` and `snapshotIdOf` for `AbstractRestApiScenarioTest`.

| ID | Severity | Where | What to do |
|---|---|---|---|
| 14.2-K9 | - | `DelegatedPassRightsTest.java:299`, `RestJwtAuthenticationTest.java:116` | Reading an ETag is re-implemented (three named helpers, three inline copies; 16 level 3 files hold `etagOf`). One helper in the base class. |
| 14.2-K10 | - | `DelegatedPassRightsTest.java:279` | `perform(request, bearerValue)` is identical in three classes; `RestCreationChannelTest` writes the header by hand. One helper. |
| 14.2-K11 | - | `DelegatedPassRightsTest.java:275` | Minting a signed pass for a registered user is written in all four pass-based classes. One helper. |
| 14.2-P10 | - | `RestAssistantLimitTest.java:248` | The same HTTP helpers are copied between classes of `level2/restapi`. One shared place. |
| 14.2-K14 | - | `OptionalStarterRestAbsenceTest.java:98` | The two taxon-absence tests spell out the whole request chain for every call. A helper. |
| 14.2-K15 | - | `OptionalStarterRestAbsenceTest.java:85` | The same context preparation is written three times. One method. |
| 14.2-P11 | - | `OptionalStarterRestAbsenceTest.java:93` | Request building and MockMvc setup inline bury what each call checks. Move to helpers. |
| 14.2-P14 | - | `RestJwtAuthenticationTest.java:165` | Refused passes run as unnamed loop entries or a chain of asserts. Named parameterized cases. |
| 14.2-P15 | - | `RestCreationChannelTest.java:75` | Four tests repeat one rule and differ in resource and credential. One parameterized test. |
| 14.2-P16 | - | `RestAssistantLimitTest.java:89`, `RestJwtAuthenticationTest.java:144` | 429 with Retry-After and 403 with `insufficient_scope` are spelled out each time. `assertX` helpers. |
| 14.2-C5 | - | `DelegatedPassRightsTest.java:279` | Bearer request, ETag read and create-and-return-id are re-typed: three protected methods of the base class (~33 lines). |

### Step 8: Tests whose name or preparation misleads, or whose check proves less than it says (G59)

Decision: fix, by the test standard of 14.1, pilot first (2026-12-26).
Recorded decisions to watch: the test standard of 14.1 (node 15).
Related open task: none.

Long lists of places are in the report under each ID. 14.12-101 with 14.12-202, 14.12-102 with 14.12-201, and 14.12-107 with 14.12-216 are one pass each.

| ID | Severity | Where | What to do |
|---|---|---|---|
| 14.12-101 | medium | `level3/restapi`, 110 places in 9 classes, from `AdvertisementMediaScenarioTest:57` | `registerAdministratorAndIssueApiKey(...)` whose result is discarded; no test needs an administrator. Delete the calls. |
| 14.12-102 | medium | `AdvertisementMatrixScenarioTest:175` and other matrix, authorization and rate-limit classes | The "owner" is registered as an administrator. Register a plain user; an administrator only where the role is the condition. |
| 14.12-107 | medium | `AdvertisementPaginationScenarioTest:102-118`, `:199-219`, `FeedbackScenarioTest:209-230` | The result depends on insert-time order the preparation does not set. Move the SQL time pinning into a helper and use it; read the range boundary after pinning. |
| 14.12-108 | medium | `ModerationScenarioTest:157-237`, `ModerationMatrixScenarioTest:16` | The confirm-reply-violation matrix sits outside the class that claims every moderation operation. Move it there. |
| 14.12-201 | medium | `ProviderProfileMatrixScenarioTest.java:185` (43 lines), `RequestValidationScenarioTest:43`, `UserAdminScenarioTest:105`, `UserApiKeyAdvertisementScenarioTest:34`, `PublicEndpointsScenarioTest:34` | `owner_...` tests show an administrator acting. Register the owner as a plain user; an administrator only where the result depends on it. |
| 14.12-202 | medium | `TaxonAdminScenarioTest.java:21-22` and 50 places in `level3/restapi` | Preparation no result depends on (registration always creates a plain user). Delete the calls, in TaxonAdmin with their comment; run the classes. |
| 14.12-203 | medium | `ProviderProfilePaginationScenarioTest.java:72`, `:148`, `:193`, `UserPaginationScenarioTest.java:25`, `:89`, `:132` | Names and a class comment claim more than is checked. Rename to what is asserted, correct the comment. |
| 14.12-206 | medium | `ProviderProfileMatrixScenarioTest.java:24`, `TaxonMatrixScenarioTest.java:18`, `SnapshotRestoreScenarioTest.java:30-101` | A resource's matrix is split over classes while the matrix comment claims everything. One class per resource and topic, comments that say what each holds (with 14.12-120). |
| 14.12-216 | medium | `ProviderProfilePaginationScenarioTest.java:71-83`, `PromotedProviderProfileScenarioTest.java:108-119` | Expected count and order assume creation order equals time order. Derive them from `TimestampObservations`. |
| 14.12-301 | medium | `level1/user/AdministratorSetRaceTest.java:132` | `aRoleChangeThatKeepsAnAdministrator_isAllowed` changes no role. Rename: renaming the only administrator is allowed. |
| 14.12-302 | medium | `level1/user/SettingsSnapshotDtoTest.java:108` | "All fields changed" changes six of seven. Change the seventh too, or name it after six. |
| 14.12-303 | medium | `level1/user/UserSettingsDtoTest.java:38` | "All keys present" gives 4 of 7 page sizes. Give all seven or rename. |
| 14.12-304 | medium | `level1/user/UserServiceTest.java:251` | Name says attempts are counted, only the exception is checked; the threshold test already does it. Delete or rename. |
| 14.12-305 | medium | `level2/orchestrator/FeedbackAccessServiceTest.java:257`, `:157`, `:194`, `:316` | A "full lifecycle" name lists reject, which is never called; three names state no condition and result. Rename. |
| 14.12-401 | medium | `ApiKeyServiceTest.java:92`, `ApiKeyRepositoryTest.java:128`, `CimdDocumentFetcherTest.java:53`, `CimdRegisteredClientRepositoryTest.java:273`, `ProviderProfileStarterIndependenceTest.java:13` | Five names or comments say what the body does not check or what is not so. Rename, or add the check (compare `revokedAt`, catch `CimdBusyException`). |
| 14.12-403 | medium | `level1/auth/AuthorizationServerSchemaTest.java:132-142` | The test runs a re-typed copy of the claim SQL. Call `RefreshTokenUseRepository.claim` twice and assert `true`, then `false`. |
| 14.12-503 | medium | `level1/attachment/AttachmentServiceTransactionTest.java:113`, `:127`, `:141` | Tests named `commitTempUploads_` call `commitTempUploadsQuiet`. Rename. |
| 14.12-504 | medium | `level1/advertisement/AdvertisementRepositoryTest.java:296` | Name says the row is excluded from the filter; no filter is called. Rename, or assert through `findByFilter`. |
| 14.12-505 | medium | `level1/audit/AuditLogRepositoryTest.java:350` | Name claims ties broken by id; no order by id is checked. Assert the id order or drop the claim. |
| 14.12-506 | medium | `level1/attachment/AttachmentCleanupServiceTest.java:72-85` | The only check is a call made before the stubbed failure. Verify the second object is still deleted; rename to that. |
| 14.12-601 | medium | `I18nKeyTest.java:56-63` | "Every entity type" asserts 5 of 7. One parameterized test with all seven; same shape for the three sibling mappers. |
| 14.12-602 | medium | `I18nServiceImplTest.java:39-48` | Shows no fallback and repeats another test. Delete. |
| 14.12-603 | medium | `AccessEvaluatorTest.java:21-283` | Names promise a role matrix; all users have no role and results are stubs. Keep "returns the service's answer" and "logged out is false"; keep the `canNotEdit` and `canView` checks (~100 lines). |
| 14.12-604 | medium | `QueryDateTimeFieldTest.java:22-28`, `AttachmentGalleryTest.java:130-137` | Names claim a result the body never checks (time picker, snapshot capture). Add the assert or shorten the name. |
| 14.12-605 | medium | `AdvertisementFormOverlayModeHandlerChangesTest.java:117-138` | The test clears the change itself, then asserts it. Rename to the button result, drop the `hasChanges` asserts. |
| 14.12-701 | medium | `UserDeleteServiceTest.java:115-173` | Three "X starter absent" tests run with all three absent. Do not merge; make the other starters present in each. |
| 14.12-702 | medium | `UserPurgeEligibilityServiceTest.java:90-96`, `FeedbackAccessServiceTest.java:69-74` | `never()` verified on a mock the service never gets. Assert no exception over an absent factory; drop the check. |
| 14.12-703 | medium | `AdvertisementAuditEnrichServiceTest.java:211-238` | `..._addsNoMediaEntry` asserts that an entry is added. Rename to the "no media" placeholder entry. |
| 14.12-705 | medium | `ContactAccessServiceTest.java:50-55`, `:104`, `:120` and seven more orchestrator test classes | `ComponentFactory` is mocked, allowing half-absent states. A helper returning a real one; move `never().ifAvailable` checks to the port mocks. |
| 14.12-802 | medium | `ApiWriteRateLimitFilterTest.java:62`, `TaxonApiControllerTest.java:189`, `ApiExceptionHandlerTest.java:211` | Names promise what the body does not do. Send the POST or drop `WithPost`; rename the other two. |
| 14.12-803 | medium | `ProviderProfileApiControllerTest.java:290-387`, `AdvertisementApiControllerTest.java:357-385` | `patch_..._changesOnlyIt` tests read two or three fields. One parameterized test per class that compares the whole record. |
| 14.12-901 | medium | `AdvertisementToolsTest.java:272`, `ProviderProfileToolsTest.java:262`, `TaxonToolsTest.java:234`, `:273` | Four "WithoutBody" tests never check the body. Assert it empty or drop the words; one matcher everywhere. |

### Step 9: Dead test code (G66)

Decision: fix (2026-12-26).
Recorded decisions to watch: no decision on JUnit tests.
Related open task: none.

| ID | Severity | Where | What to do |
|---|---|---|---|
| 14.12-215 | low | `ProviderProfilePaginationScenarioTest.java:231-242`, `UserPaginationScenarioTest.java:233-244` | `collectField` parameters that only ever have one value. Keep those in use when the copies are merged. |
| 14.12-331 | low | `level2/orchestrator/OptionalStarterAbsenceTest.java:123-126` | `startsWithEveryStarterPresent` adds nothing to the parameterized case. Delete. |
| 14.12-344 | low | `level3/mcp/PassParityTest.java:83-85` | `claims(Consumer)` returns its argument. Delete, pass the lambdas directly. |
| 14.12-425 | low | `level1/auth/CimdDocumentFetcherTest.java:120-129`, `level1/taxon/TaxonRepositoryTest.java:148-156` | Both tests are contained in others. Delete. |
| 14.12-426 | low | `level1/auth/RefreshRotationIntegrationTest.java:111-114` | `@AfterEach` that does nothing. Delete. |
| 14.12-521 | low | `AttachmentRepositoryTest.java:258`, `:264`, `AuditLogRepositoryTest.java:135`, `:149` | Checks that add nothing. Delete them and the unused variable. |
| 14.12-522 | low | `AttachmentCleanupServiceTest.java:127`, `:140`, `AttachmentServiceTransactionTest.java:93-143` | Repeated stubs and `lenient()` with no strictness on. Delete. |
| 14.12-523 | low | `level1/advertisement/AdvertisementTitleSearchIndexTest.java:60-66` | Runs a literal `ILIKE`, no project code. Delete, or search through `findByFilter`. |
| 14.12-524 | low | `level1/contact/ContactRepositoryTest.java:237-240` | No check. `assertThatCode(...).doesNotThrowAnyException()`. |
| 14.12-634 | low | `AttachmentGalleryTest.java:201`, `AuthPagesControllerTest.java:40`, `UserViewTest.java:30`, `SettingsPaginationServiceTest.java:15` | Empty `clearInvocations`, a stub of the default, unused imports. Remove; keep the `% 1000` assert of `QueryDateTimeFieldTest`. |
| 14.12-729 | low | orchestrator tests, from `EntityExistenceServiceTest.java:71-75` | Stubs with no effect. Delete, except the two that are the only statement of a precondition (`EntityExistenceServiceTest.java:71-75`, `UserDeleteServiceTest.java:149`). |
| 14.12-730 | low | `AdvertisementAuditEnrichServiceTest.java:14`, `:23`, `FeedbackWriteServiceTest.java:23`, `SnapshotRestoreServiceTest.java:286` | Unused imports and an empty section heading. Delete. |
| 14.12-801 | low | `AdvertisementApiControllerTest.java:82-84` | Three `lenient()` stubs for methods the controller never calls. Delete. |
| 14.12-822 | low | `ProviderProfileApiControllerTest.java:41`, `MergePatchSupportTest.java:3` | Unused imports. Delete. |
| 14.12-917 | low | `mcptest/TestPassIssuer.java:45-47` | `key()` has no caller. Delete. |
| 14.12-918 | low | `mcp/rest/JsonBodyTest.java:37-41` | Compares constants with their literals, already checked on real requests. Delete, shorten the class comment. |
| 14.12-919 | low | `mcp/tools/AdvertisementMediaToolsTest.java:69`, `:78` | `server.verify()` with no expectation. Declare `expect(never(), anything())` or drop the call; read the Spring source first. |

### Step 10: Architecture tests have gaps (G58)

Decision: fix (2026-12-26).
Recorded decisions to watch: the record that the ArchUnit rules live in `marketplace-app` tests, not in a module of their own.
Related open task: none.

| ID | Severity | Where | What to do |
|---|---|---|---|
| A1 | - | `ArchitectureRulesBehaviourTest.java:24`, `ArchitectureRulesTest.java:297`, `:318`, `:432` | The comment says every custom-condition rule is proven to fail; both `operationId` rules and the component-factory rule are not. Add the failing cases. |
| A2 | low | `ArchitectureRulesTest.java:272` | The import rule covers only `util`, `services`, `repository`. Today the build fails anyway (no compile access); widen it so that a wider scope cannot open a gap. |
| A3 | - | `ArchitectureRulesTest.java:102-106` | Largely repeats the rule of A2; its only extra is third-party `..repository..` packages. Join them or state the difference. |
| A4 | - | `ArchitectureMetricsExport.java:29-48` | Hand-kept module list, complete today. Fail when a module of the root `pom.xml` is missing. |
| A5 | - | `ArchitectureRulesTest.java:184`, `:483-485`, `:532` | The `Optional` rule skips constructors, the persistence rule misses `JdbcTemplate`, the `@Primary` rule misses `JsonMapper`. Extend each. |
| A6 | - | `ArchitectureRulesTest.java` | 551 lines, one class with large anonymous conditions. Split by topic. |

### Step 11: Documentation that differs from the code (G16)

Decision: fix (2026-12-26).
Recorded decisions to watch: `.claude/rules/adr.md` governs record edits (a drifted name is corrected and stamped `Verified`; a changed decision gets a `History` line).
Related open task: none.

For 6.17 to 6.46 the report keeps only the document, the line numbers and the count of claims, not the claims themselves: read each line as of `570b62e3`, compare it with the code, correct it where it now stands.

| ID | Severity | Where | What to do |
|---|---|---|---|
| 6.1 | high | `marketplace-app/DECISIONS.md:3761` | The catalog overlay extends `AbstractEntityOverlay`, not `BaseOverlay`. Correct. |
| 6.2 | high | `marketplace-app/DECISIONS.md:3764` | The catalog overlay is not view-only: it has an Edit button and a form handler. Correct (with 1.7, 1.8). |
| 6.3 | medium | `.claude/rules/java-class-patterns.md:59` | The signature is `OrderByBuilder.build(Sort, List<SortField>)`, no alias map. Correct. |
| 6.4 | medium | `.claude/rules/taxon-spring-boot-starter.md:48` | `replaceAssignments` is also reached from profile save/delete and advertisement restore. Correct. |
| 6.5 | medium | `audit-spring-boot-starter/DECISIONS.md:87` | Wrong `getSnapshotContent` signature; the port takes `(EntityType, entityId, snapshotId, Class)`. Correct. |
| 6.6 | medium | `docs/architecture/scripts/DECISIONS.md:1112`, `:1181` | Says `bounded-contexts.md` is kept; it was deleted. Correct. |
| 6.7 | medium | `docs/architecture/scripts/DECISIONS.md:1228` | `unit-tests.sh` is gone; metrics export runs only with `build-and-test --archunit-metrics`. Correct. |
| 6.8 | medium | `docs/architecture/scripts/DECISIONS.md:766` | Status calls decisions about a deleted file current. Correct. |
| 6.9 | medium | `integration-tests/DECISIONS.md:288` | Two `UserService` restore methods do not exist; restore is the orchestrator `SnapshotRestoreService`. Correct. |
| 6.10 | medium | `integration-tests/DECISIONS.md:76` | Says level 2 is a placeholder; it holds many tests. Correct. |
| 6.11 | medium | `integration-tests/README.md:374` | Test renamed; an absent taxon starter now throws and queries nothing. Correct. |
| 6.12 | medium | `integration-tests/README.md:377` | `count()` also refuses with an exception; the listed test does not exist. Correct. |
| 6.13 | medium | `marketplace-app/DECISIONS.md:1935` | `handleSave` catches `StaleWriteException`. Correct. |
| 6.14 | medium | `marketplace-app/DECISIONS.md:2406` | `UserPickerField` calls the orchestrator `UserProfileService.getFilteredByOffset`. Correct. |
| 6.15 | medium | `marketplace-app/DECISIONS.md:2684` | `delete(userId, actingUserId)` is on `UserAccountPort`. Correct. |
| 6.16 | medium | `marketplace-app/DECISIONS.md:3541` | No changelog has `validCheckSum`. Correct. |
| 6.17 | low | `.claude/rules/audit-spring-boot-starter.md:29` | 1 claim. Correct. |
| 6.18 | low | `.claude/rules/taxon-spring-boot-starter.md:56` | 1 claim. Correct. |
| 6.19 | low | `docs/architecture/scripts/DECISIONS.md`: 273, 308, 727, 780, 168, 933, 923, 1306, 1317, 1350, 1673, 1663, 617, 715, 84, 941, 1747 | 17 claims. Correct. |
| 6.20 | low | `integration-tests/README.md:375` | 1 claim. Correct. |
| 6.21 | low | `marketplace-app/DECISIONS.md`: 974, 2831, 826, 1177, 2751, 2291, 3504 | 7 claims. Correct. |
| 6.22 | low | `platform-commons/DECISIONS.md`: 339, 823 | 2 claims. Correct. |
| 6.23 | low | `query-lib/DECISIONS.md:100` | 1 claim. Correct. |
| 6.24 | low | `scripts/DECISIONS.md:13` | 1 claim. Correct. |
| 6.25 | low | `scripts/activity-monitor/README.md:26` | 1 claim. Correct. |
| 6.26 | low | `scripts/sonar/DECISIONS.md:44` | 1 claim. Correct. |
| 6.27 | low | `taxon-spring-boot-starter/DECISIONS.md:139` | 1 claim. Correct. |
| 6.28 | low | `.claude/DECISIONS.md:152` | Correct this line; line 78 of the same finding is rejected. |
| 6.29 | low | `.claude/rules/comments-and-docs.md:48-49` | 1 claim. Correct. |
| 6.30 | low | `.claude/rules/marketplace-app.md:126` | 1 claim. Correct. |
| 6.31 | low | `README.md:9` | 1 claim. Correct. |
| 6.32 | low | `audit-spring-boot-starter/DECISIONS.md`: 416, 96 | 2 claims. Correct. |
| 6.33 | low | `scripts/ci/DECISIONS.md:189-208` | Correct the Decision section there; the claim at line 403 is rejected. |
| 6.34 | low | `docs/architecture/scripts/DECISIONS.md`: 274, 304, 356, 447, 451, 453, 481, 496, 560, 620, 730, 751, 792-793, 168, 816-819, 83-84, 920, 915, 927, 993, 1208, 1247, 1254, 1342, 1658-1659, 1694-1697, 1531-1533 | 27 claims. At 920 the function is `javadoc_purpose_for` in `model/code-signals.sh:34`. |
| 6.35 | low | `integration-tests/DECISIONS.md:20` | The path of the `support` classes is under `integration-tests/src/main/java`. Correct. |
| 6.36 | low | `integration-tests/README.md:378` | 1 claim. Correct. |
| 6.37 | low | `marketplace-app/DECISIONS.md`: 966-967, 897, 1037-1040, 1559, 1679, 1776, 1247, 1329-1330, 909, 2408, 2581, 2744, 2349, 1863, 2434, 2561, 2610, 2637, 2848-2849, 2816, 2935-2937, 3674-3679 | 22 claims. At 966-967: there is no `SORT_FIELDS`, and the taxon sort list also includes `name`. |
| 6.38 | low | `marketplace-app/DECISIONS.md`: 2590, 2595 | 1 claim. Correct. |
| 6.39 | low | `marketplace-orchestrator/DECISIONS.md:458` | 1 claim. Correct. |
| 6.40 | low | `platform-commons/DECISIONS.md`: 868-869, 708, 438, 477, 546, 849 | 6 claims. At 708 only the list of four snapshot DTOs is stale (there are seven). |
| 6.41 | low | `query-lib/DECISIONS.md:13` | 1 claim. Correct. |
| 6.42 | low | `scripts/DECISIONS.md`: 307-309, 401-412 | 2 claims. Correct. |
| 6.43 | low | `scripts/DECISIONS.md`: 225, 260 | 1 claim. Correct. |
| 6.44 | low | `scripts/ci/DECISIONS.md`: 700, 702, 705, 481, 496, 550 | 6 claims. Correct. |
| 6.45 | low | `scripts/sonar/DECISIONS.md`: 39, 173 | 2 claims. Correct. |
| 6.46 | low | `taxon-spring-boot-starter/DECISIONS.md`: 67, 114 | 2 claims. Correct. |
| 5.1 | - | `docs/architecture/data/architecture-model.json`, `docs/architecture/architecture-map.html` | The generated map is behind the backlog and the records. Run `bash docs/architecture/scripts/generate-architecture-model.sh` once, after all edits. |

Rejected, not to be done: line 78 of 6.28 and line 403 of 6.33 (both claims are true); also rejected by the re-check and not to be edited: `platform-commons/DECISIONS.md:907`, `INFRASTRUCTURE.md:224`, `.claude/rules/taxon-spring-boot-starter.md:43`, `audit-spring-boot-starter/DECISIONS.md:56`.

### Step 12: `docs/best-practices.md`: wrong facts, sources and wording (G47)

Decision: fix (2026-12-26).
Recorded decisions to watch: closed task 195 wrote the file; it holds no project facts, paths or decision numbers.
Related open task: none.

Old and new text of each entry: report, "15 result", "Step 1. Correct the existing entries" (blocks E1 to E21, in the order of this table). The 18.1 verification corrected E5, E7, E10 and E15: apply its wording on top.

| ID | Severity | Where | What to do |
|---|---|---|---|
| 15.1 | - | SOLID intro (E1) | The acronym is credited to the wrong person. Replace. |
| 15.2 | - | Fail fast (E2) | Source named only as "widely attributed". Name the article. |
| 15.3 | - | FIRST intro (E3) | FIRST was not coined by Robert C. Martin. Replace. |
| 15.4 | - | Test behavior (E4) | The London school is no source for this practice. Replace sources and wording. |
| 15.5 | - | One test level (E5) | A unit test need not mock collaborators. Say it "exercises one small unit, with real collaborators where they are fast and deterministic"; no "in memory". |
| 15.6 | - | No logic in a test (E6) | The JUnit guide gives no such advice. Replace. |
| 15.7 | - | Non-determinism (E7) | Named source does not advise tolerant comparisons. Give "order by an explicit column" its own source or take it out of the Fowler list; add "where the time cannot be set, derive the expected result from the recorded values". |
| 15.8 | - | storageState (E8) | Add the rule for tests that change server data and the warning about the saved file. |
| 15.9 | - | Trace (E9) | `retain-on-failure` records every run and keeps the failed ones. Correct. |
| 15.10 | - | Lint for lost await (E10) | Say the Playwright plugin rule covers async matchers, `test.step` and `waitFor*`, page and locator actions only with `includePageLocatorMethods: true`; only `no-floating-promises` is the Playwright guide's. |
| 15.11 | - | Runner version (E11) | It is an official Playwright recommendation. Cite it. |
| 15.12 | - | Strict mode intro (E12) | Wrong fact: the exceptions belong to `-e` only. Correct. |
| 15.13 | - | pipefail (E13) | Wrong fact: the status is that of the last failing stage. Correct. |
| 15.14 | - | trap (E14) | An `ERR` trap does not run on a clean exit. Correct. |
| 15.15 | - | mktemp (E15) | Wrong source. Cite the GNU Coreutils manual, "mktemp invocation" (not the man page). |
| 15.16 | - | ADR Status (E16) | The original format has a Status part. Add it. |
| 15.17 | - | Docs-as-code (E17) | Add reviews and automated tests; cite the primary source. |
| 15.18 | - | Progressive disclosure (E18) | Cite the primary source. |
| 15.19 | - | Ephemeral state (E19) | Cite the primary source. |
| 15.20 | - | Reproducibility (E20) | A tag can move; `npm ci` needs a lockfile. Add. |
| 15.21 | - | Keep the build fast (E21) | DORA does not measure build duration. Replace the source. |

### Step 13: `docs/best-practices.md`: practices missing in the existing areas (G48)

Decision: fix (2026-12-26).
Recorded decisions to watch: closed task 195 wrote the file; the project's run-time `@NonNull` rule (`CLAUDE.md`) differs from 15.31 and stays.
Related open task: none.

Blocks and places of insertion: report, "Step 2. Add the missing practices to the six areas" (N1, N2, N3, N5), with the 18.1 corrections. The report's check "grows by 20" becomes 19 without N4.

| ID | Severity | Where | What to do |
|---|---|---|---|
| 15.29 | - | Java (N1) | Add "Constructor injection". |
| 15.30 | - | Java (N1) | Add "`Optional` is meant primarily as a return type"; drop "it is not a parameter type" or mark it as a convention. |
| 15.31 | - | Java (N1) | Add "State nullness in the type". |
| 15.32 | - | Java (N1) | Add "Virtual threads are not pooled". |
| 15.33 | - | Java (N1) | Add "Know where a transaction starts". |
| 15.34 | - | Java (N1) | Add bind and index: "index the referencing column of a foreign key that deletes, key updates or joins go through; PostgreSQL does not create that index itself". |
| 15.35 | - | Java (N1) | Add "A timeout on every remote call, a retry only when it is safe". |
| 15.36 | - | Java (N1) | Add "Change a schema or contract in steps": old and new run side by side, code can be released in any phase; no "rolling back". |
| 15.37 | - | Playwright official practices (N2) | Add "Narrow down by chaining and filtering"; change "The following seven practices" to "The following practices". |
| 15.38 | - | Playwright official practices (N2) | Add "Test in every browser engine you support". |
| 15.39 | - | Playwright official practices (N2) | Add "Scan for accessibility, and test by hand too", with the "Accessibility testing" guide as its source. |
| 15.40 | - | Bash (N3) | Add "Declare and assign separately". |
| 15.41 | - | Bash (N3) | Add "Arrays for argument lists, no `eval`". |
| 15.42 | - | Bash (N3) | Add "Errors go to standard error". |
| 15.43 | - | Bash (N3) | Add "Leave the shell when a script grows". |
| 15.44 | - | Bash (N3) | Add "Make a download fail and check it": curl manual for `--fail` only; Docker best practices for the checksum; a checksum "checks", it does not "prove". |
| 15.45 | - | CI/CD (N5) | Add "Know what is inside an artifact". |
| 15.46 | - | CI/CD (N5) | Add "Fix a broken build first, integrate daily": everyone integrates into the main line at least daily; work does not stay unintegrated for more than a few hours. |
| 15.47 | - | CI/CD (N5) | Add "Small image, unprivileged user". |

Rejected, not to be done: N4 "Test the documentation" (already covered by the staleness entry, and the named source does not say it).

### Step 14: `docs/best-practices.md`: a new area for web applications (G49)

Decision: fix (2026-12-26).
Recorded decisions to watch: closed task 195 wrote the file with six areas; REST errors use the project's own body and passwords the framework's default encoder (task 288 moves them to RFC 9457 and Argon2id).
Related open task: none.

Section text and the new first paragraph (seven areas): report, "Step 3. Add the seventh area", with the 18.1 corrections.

| ID | Severity | Where | What to do |
|---|---|---|---|
| 15.48 | - | new web area | Add "Verify against a named standard" (OWASP Top 10, ASVS). |
| 15.49 | - | new web area | Add "Sanitize HTML, then set a Content-Security-Policy", saying that a policy allowing `'unsafe-inline'` does not stop an injected inline script. |
| 15.50 | - | new web area | Add "Store a password with a slow, memory-hard hash". |
| 15.51 | - | new web area | Add "Respect the meaning of HTTP methods". |
| 15.52 | - | new web area | Add "One standard error body" (RFC 9457). |
| 15.53 | - | new web area | Add "WCAG 2.2, level AA" in the corrected wording: a focus never entirely hidden, targets of at least 24 by 24 CSS pixels or spaced apart (with exceptions), no memory or puzzle test at sign-in without an alternative or helper. |

### Step 15: Test standard as a rules file, tried on the pilot classes first

Owner (2026-12-26): the standard is accepted; no new test libraries; no `@Nested`; the pilot comes first. Done
before steps 6, 7 and 8.

- **Rules file (15.1):** `.claude/rules/java-tests.md`, new. Its text is in the report under "The standard (content
  for step 1.2)"; follow step "1.2 Write the rules file" there, including the path-glob check, and show the owner
  the `CLAUDE.md` line first. Look at what task 285 wrote about the lowest test level, so that no rule is stated
  twice.
- **Pilot (15.2 to 15.5):** report, "Stage 2: pilot", steps 2.1 to 2.4. Its test counts and line numbers are of
  2026-12-24: measure the baseline again.
- **Success:** the same tests pass; a deliberately broken product rule (reverted at once) still fails a test; no
  more lines than before; the owner finds three randomly picked tests easier to read. Stop there until the owner
  decides; if the answer is no, ask how G45, G46 and G59 are done.
- **Elsewhere:** the readable page of the tests (stage 3 of the same plan) is in task 289; step 4.1 serves step 7;
  steps 4.2 to 4.4 are not steps of this task.

### Step 16: Rename the tests of the MCP module

Owner (2026-12-26): the MCP tests are renamed.

- `marketplace-mcp/src/test`: 292 test methods in 29 classes, 243 of them with no underscore (counted 2026-12-26).
  Rename to `method_condition_result` of the rules file of node 15, the actor inside the condition.
- Change names only: each class runs the same number of tests before and after.
- Do it after steps 8 and 9, which edit some of the same classes; the rename edits them for another reason, so the
  MCP findings of the postponed groups (Approach item 5) are done in the same pass.
- Search documents and scripts for the old names.

## Related

- [review report](../completed/tasks/improvement-284-full-project-review-and-documentation-audit.md): the full
  evidence of every finding ID is there.
- Near open tasks, sources to read and not a second place of work:
  [226](improvement-226-query-lib-reductions-from-optimize-run.md),
  [055](improvement-055-ui-vaadin-template-consistency-audit.md),
  [133](improvement-133-deferred-oversized-review-findings.md).
- Neighbour tasks of this series: 285 scripts, tests and AI rules; 286 libraries and infrastructure; 287 photos,
  forms and history; 288 protection before launch; 289 missing tests and tools; 290 cleanup (this task).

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
