# improvement-285: Scripts, tests and AI rules can be trusted

**Type:** improvement — trustworthiness of the project's scripts, tests and AI instructions
**Module:** `scripts/`, `integration-tests/`, `playwright/`, `docs/architecture/`, `docs/api-collections/`, `.claude/`, `CLAUDE.md`, `backlog/research/tools/scripts/`, `marketplace-orchestrator/src/test/`, `marketplace-rest-api/src/test/`
**Priority:** Top
**When:** independent; first of the series

## Current state

The full-project review found problems in the tools that check and steer the work:

- some scripts can destroy data, or report success when nothing ran or something failed;
- some tests stay green while the product is broken;
- AI instruction files contradict each other or are stale, and a question can pass the approval hook;
- local checks are slower than they need to be.

## Why change

A green run or a "done" from these tools cannot be taken at its word. One reset can drop another project's database.
Every later task of the series relies on the same scripts, tests and rules.

## Expected benefit

- A script that fails says so, and a destructive step touches only this project's data.
- A green test means the behaviour it names works.
- The AI instructions give one answer per question, and only an approval opens the gate.
- A local Sonar run is up to about 20 minutes shorter.

## Approach

- One group is one step, in the order of the tree. Each step is planned and approved on its own.
- A finding that needs a run is reproduced before it is fixed: 20.213 and 20.214 (found by reading only), 2.1 (needs
  ShellCheck), X6 (needs one CI run), 5.2 (seen under low memory). Step 3 is measured before and after.
- A script fix is shown by the failing case now failing. A strengthened test is seen to fail on the broken behaviour.
- A test gap (steps 4 and 5) is closed at the lowest level that can see it; a browser test only for what only the
  browser shows.
- AI files (steps 6 to 8) follow `.claude/rules/ai-instructions.md`; a changed hook is verified in a new session. The
  open tasks 248, 273 and 215 are named per step; their text is not copied here.
- The full test run (`bash scripts/ci.sh`) and one code review close the task.

Choices the owner already made (2026-12-26): all eight groups are fixed; 3.21 stays the owner's rule; a thing is
checked at the lowest level that can see it; new shell scripts get a limit of about 100 lines; the `*.test.mjs` files
join CI.

## Structure and status

```text
285 Scripts, tests and AI rules can be trusted
├─ 1. Scripts that destroy data or report false success (G4, 21 findings)   ⬜
├─ 2. Shell script warnings and stray script issues (G23, 15 findings)   ⬜
├─ 3. Faster local checks (G24, 2 findings)   ⬜
├─ 4. Tests that pass while the product is broken (G3, 29 findings)   ⬜
├─ 5. Tests that pass because of how they are built (G43, 15 findings)   ⬜
├─ 6. AI rules that contradict each other or are stale (G13, 20 findings)   ⬜
├─ 7. AI context load and duplication (G15, 5 findings)   ⬜
├─ 8. AI hooks and approval gate (G14, 4 findings)   ⬜
├─ 9. The rule on test coverage after a bug fix: the lowest level that can see it   ⬜
├─ 10. A limit of about 100 lines for new shell scripts   ⬜
└─ 11. The six `*.test.mjs` files that nothing runs join CI   ⬜
```

## Findings

### Step 1: Scripts that destroy data or report false success (G4)

Decision: fix (2026-12-26).
Recorded decisions to watch: `--no-gate` is the opt-out of the quality gate only (`scripts/sonar/DECISIONS.md`); the rule "only newer `.java` files make a starter stale" is recorded in `integration-tests/DECISIONS.md:220-221`, so the fix of 20.404 changes that record.
Related open task: none.

| ID | Severity | Where | What to do |
|---|---|---|---|
| 2.3 | high | `scripts/ci/run.sh:432` (check at `:472`) | A second CI call wipes and re-copies the sources, may remove the container, and only then refuses because a run is active. Check first, change nothing if one is active. |
| 2.4 | high | `scripts/deploy-and-run/reset.sh:58` | Without a matching container it drops the schema of the first database published on 5432, with no project label check. Act only on this project's container, else stop. |
| 2.5 | high | `scripts/build-and-test/build.sh:164` | A mistyped test name runs no tests and reports PASSED. Fail when a named test matches nothing. |
| 2.7 | high | `scripts/sonar/run.sh:276`, `:356` | A failed issue fetch leaves the previous report to be copied out as current. Drop the old report first and fail on a failed fetch. |
| 2.13 | medium | `playwright/run.sh:202` | A spec that failed to copy is silently absent from a green run. Stop on a failed copy. |
| 2.14 | medium | `scripts/utils/ensure-sonar-token.sh:56` | The readiness loop has no time limit. Add one and fail with a message. |
| 2.15 | medium | `scripts/deploy-and-run/run.sh:141` and three more `run.sh` | Unknown flags are ignored, the defaults run and report success. Reject unknown flags; find the other three first. |
| 2.20 | medium | `scripts/ci/run.sh:507` | A background run reports success without knowing that the run started. Confirm the start first. |
| 5.2 | not rated | `docs/architecture/scripts/check-architecture-model-freshness.sh` | The check leaves `.claude/nav/adr-index.md` with reordered rows, and under low memory says "stale" instead of failing. Leave the tree unchanged; report a failed run as a failure. |
| 20.205 | low | `scripts/activity-monitor/run.sh:109-113` | The failure pointer of `api_flows`, and of `e2e` with the default teardown, names a removed container (the other test steps too once 20.213 is fixed). Point to something that survives; fix with 20.213. |
| 20.213 | medium | `scripts/build-and-test/run.sh:177`, `:254`, `:276-277` | `set +e` leaves the ERR trap on, so a failed build or test exits at once: no copy of logs and reports, container kept, error labelled retryable. Switch the trap off as `build.sh:146-147` does. |
| 20.214 | medium | `scripts/sonar/run.sh:58`, `:75`, `:245-251` | A failed gate or scanner fires the trap: old `report.html` stays, no `quality-gate` block, `--no-gate` exits non-zero. Fix, and keep a real scanner failure non-zero: removing the trap alone would make 2.6 true. |
| 20.301 | medium | `docs/architecture/scripts/model/metrics.sh:53-106` | With `--with-sonar` a failed request is published as zero lines, complexity and smells on Code Quality > Sonar Metrics, exit 0. Check every answer; fail or publish no metrics. |
| 20.403 | high | `integration-tests/run.sh:45`, `:75`, `:174-175` | A mistyped class name, or a mistyped flag with no valid class name, runs zero tests and prints PASSED. Reject unknown flags; fail when nothing matched. |
| 20.404 | medium | `integration-tests/run.sh:113` | A change of only a changelog, resource or `pom.xml`, or a deleted class, reinstalls nothing, so an old JAR is tested. Watch those too and update the record. |
| 20.405 | medium | `integration-tests/run.sh:142`, `:146` | Old Surefire reports and `jacoco.exec` are not cleaned, so earlier results pollute this run's reports and coverage. Remove them before the run. |
| 20.406 | medium | `integration-tests/run.sh:84` | `--sandbox` removes every Testcontainers container on the host, also the database of a running CI. Narrow by published port as `build.sh:205` does; update the header (`run.sh:13`). |
| 20.407 | low | `docs/architecture/architecture-doc.sh:87-97` | The result of the source upload is ignored: the model can be generated from a partial tree with exit 0. Check the upload. |
| 20.408 | low | `docs/architecture/architecture-doc.sh:103-109` | Copy-back failures are hidden, old files stay and the script exits 0. Fail on a failed copy. |
| 20.410 | low | `docs/api-collections/scripts/run-flows.mjs:214` | A run in which every step was skipped exits 0 and is reported as passed. Exit non-zero when nothing ran. |
| 20.416 | low | `.claude/commands/reduce-code/check-batch.sh:65`, `:91` | A mistyped batch path measures nothing and exits 0; an absolute or `./` path reports each file as not in the batch. Normalise paths; fail on a path that matches nothing. |

Rejected, not to be done: 2.6 (the ERR trap fires at the scanner pipeline even under `set +e`, so the exit 0 is not reached on a failure)

### Step 2: Shell script warnings and stray script issues (G23)

Decision: fix (2026-12-26).
Recorded decisions to watch: the script result envelope decision (`scripts/DECISIONS.md`) names `scripts/ci/run.sh`, `playwright/run.sh` and `run-all-tests` as scripts without `set -e`, the last on purpose; the CI metrics step (`scripts/ci/DECISIONS.md`) for X6; closed task 195 brought other scripts to strict mode.
Related open task: none.

| ID | Severity | Where | What to do |
|---|---|---|---|
| 2.1 | not rated | - (tracked `*.sh` files) | 68 unused (SC2034) and 15 unassigned-looking (SC2154) variables, probably set across sourced files. Not confirmed: run ShellCheck, then fix the real ones. |
| 2.2 | not rated | `integration-tests/run.sh:87`, `docs/architecture/scripts/model/script-headers.sh:103`, `scripts/utils/ensure-sonar-token.sh:51`, `:68`, `scripts/build-and-test/build.sh:122` | A failing `cd` goes on, an exit status is masked, unquoted substitutions, `ls` piped to `grep`. Fix each. |
| 2.21 | low | `scripts/ci/dagu/ci.yaml:261` | ShellCheck skips `integration-tests/`, `docs/api-collections/`, `docs/architecture/architecture-doc.sh`, `.claude/nav/scripts/` and `.claude/agents/`. Check every tracked `*.sh`. |
| 2.22 | low | `scripts/utils/wait-for-app.test.sh`, `scripts/utils/clock-jump.test.sh`, `scripts/activity-monitor/run.test.sh` | Tests of scripts that nothing calls. Run them in CI, in the same place as node 11. |
| 2.23 | low | `scripts/k8s/run.sh:272-274` | The network probe says "blocked" for any connect failure. Say blocked only for a real block, and report other failures as such. |
| 2.25 | low | `docs/architecture/scripts/screenshot-architecture-map.sh:38` | The container has no project label, so cleanup keeps it. Add the label. |
| 15.24 | not rated | `playwright/run.sh`, `scripts/ci/run.sh`, `integration-tests/run.sh`, `scripts/run-all-tests/run.sh` | Long scripts do not stop on an error. Add strict mode to the first three and update the record; `run-all-tests` stays as it is on purpose. |
| X6 | low | `scripts/ci/dagu/pipeline-metrics.py:29` | The time format has no fractional seconds; `durationSeconds` is `null` in the current report. Read what Dagu returns in a run, then parse it. |
| 20.203 | low | `scripts/activity-monitor/run.test.sh:347-367` | The history test unsets the real `ci.sh` step list instead of restoring it, so test 18 cannot fail. Restore it and mark the earlier steps done. |
| 20.215 | low | `scripts/activity-monitor/run.sh:282` | Points to a "Stall detection" section of the README that does not exist. Write it or drop the pointer. |
| 20.411 | low | `.claude/nav/scripts/check-flows-completeness.sh:27` | A name is matched as a substring of the whole section, so a missing row (`ci`, `sonar`, `sync-docs` and others) goes unseen. Match the command's own cell. |
| 20.415 | low | `backlog/research/tools/scripts/add-note.sh:34` | `awk -v` processes backslash escapes, so a Windows path or `\t`, `\n` in a note is written altered. Pass the text through the environment. |
| 20.417 | low | `.claude/agents/sonar/ensure-token-and-launch.sh:42` | A stdio MCP server wrapper prints progress to stdout (`ensure-sonar-token.sh:54`, `:74`), which the protocol forbids. Send it to stderr. |
| 20.419 | low | `integration-tests/run.sh:179`, `scripts/build-and-test/build.sh:196`, `:274` | "Failing tests" looks for `FAILED` or `ERROR`, but Surefire writes `<<< FAILURE!`, so assertion failures are missing. Match both Surefire markers. |
| 20.420 | low | `docs/architecture/architecture-doc.sh:36-41` | `--help` or a mistyped flag is ignored and a full regeneration rewrites the committed model and map. Reject unknown arguments. |

### Step 3: Faster local checks (G24)

Decision: fix (2026-12-26).
Recorded decisions to watch: CI already imports the coverage of its own unit and integration runs (`scripts/ci/DECISIONS.md`); no closed task covers 4.2.
Related open task: none.

| ID | Severity | Where | What to do |
|---|---|---|---|
| 4.1 | not rated | - | A standalone Sonar run took 23m48s, 21m43s of it rebuilding and re-running tests. Reuse a finished run's coverage through `SONAR_JACOCO_FROM`, as CI does; the reports must be newer than the code. |
| 4.2 | not rated | - | Integration tests take 10m25s with 46 context starts; 10 classes use `@DirtiesContext`. Share Spring contexts and drop it where not needed; try one class first, the gain is unknown. |

### Step 4: Tests that pass while the product is broken (G3)

Decision: fix (2026-12-26).
Recorded decisions to watch: un-awaited calls are linted with the Playwright plugin, its option for page and locator calls is off (`playwright/DECISIONS.md`); closed tasks 195 and 279 (279 refactored no test code).
Related open task: [improvement-283](improvement-283-e2e-and-scenario-page-findings-collector.md).

Paths in this table are under `playwright/`.

| ID | Severity | Where | What to do |
|---|---|---|---|
| 2.8 | high | `e2e/11-api-flow-runner.spec.js:67` | A broken runner page skips the tests. Make it fail them. |
| 2.9 | high | `e2e/08-accessibility.spec.js:46` | The tab content is scanned without waiting, so an empty view passes. Wait for the content first. |
| 2.10 | high | `e2e/_flows/advertisement.flow.js:556` | The media count is read once and never asserted above zero. Assert the expected count with retry. |
| 2.11 | high | `e2e/_flows/filter.flow.js:446` | The sort check only asks the first row to differ. Assert the order. |
| 2.12 | high | `e2e/_helpers.js:100`, `e2e/06-seed-filter-sort-pagination.spec.js:434` | "A success message is shown" only closes messages and passes with none. Assert the message. |
| 2.16 | medium | `e2e/12-actuator.spec.js:31` | Any non-JSON health answer skips the administrator test. Skip only for the expected reason, else fail. |
| 2.17 | medium | `e2e/_flows/filter.flow.js:314` | Unrecognised pagination text counts as zero. Fail on it. |
| 2.18 | medium | `e2e/_flows/filter.flow.js:470` | A count read once with no retry, and a UTC date that fails around midnight. Retry; make the date safe at midnight. |
| 2.19 | medium | `e2e/_flows/entity-activity.flow.js:57` | "Close the history" passes when it never opened. Assert it is open first. |
| 2.24 | low | `shot.js:24` | A dialog that never opens is swallowed. Report it. |
| P20 | low | `e2e/10-rest-api-flow.spec.js:174`, `:367`, `:415` | Restores check only 200; advertisement and settings are re-read by Java scenarios. Add the missing read-back of the provider-profile restore there. |
| P22 | low | `e2e/_flows/audit.flow.js:57-86` | Signup defaults are compared with whatever the fields show, so empty values pass (other tests assert the value). Require the expected values here. |
| P23 | low | `e2e/04-provider-profile-flow.spec.js:650-652`, `:708`, `:1452` | Counters accept any number and step 1452 checks none; counting is covered server-side. Assert a non-zero counter on screen after a reveal. |
| P26 | low | `e2e/10-rest-api-flow.spec.js:375`, `:386` | Media delete is covered by a Java scenario. REST timeline content is asserted only with a mocked service: assert it in a scenario. |
| P27 | low | `e2e/05-marketplace-advertisement-flow.spec.js:793-798` | "Truncated card" checks only visibility, so a missing three-line clamp passes. Assert the clamp. |
| P28 | low | `e2e/01-marketplace-empty-flow.spec.js:41-42`, `:55-56` | The hidden Edit and Delete checks are empty when no card exists, and the spec creates none. Have a card first. |
| 15.23 | not rated | `e2e/04-provider-profile-flow.spec.js:961`, `:984`, `:994`, `:1011`, `:1020`; `e2e/06-seed-filter-sort-pagination.spec.js:609`, `:653`, `:661`; `e2e/_flows/filter.flow.js:496`, `:503`; `e2e/05-marketplace-advertisement-flow.spec.js:688`, `:699`; `e2e/11-api-flow-runner.spec.js:280`; `e2e/03-marketplace-promotion-flow.spec.js:785` | 14 checks read the page once; each follows a wait, but the read does not retry. Use retrying assertions (2.18 is the same class). |
| 15.54 | not rated | `eslint.config.js:39` | Lint passes an un-awaited click. Turn on `includePageLocatorMethods` for `missing-playwright-await` and fix what it reports. |
| 20.101 | low | `e2e/01-marketplace-empty-flow.spec.js:59` | The Ukrainian tab label in the check differs from `main.tab.referenceData` (`messages_uk.properties:300`), so it cannot fail. Correct the label. |
| 20.102 | low | `e2e/03-marketplace-promotion-flow.spec.js:952`, `:1040` | `toContainText` with an array accepts a subset the previous result already holds, so an unapplied filter passes. Assert the exact list. |
| 20.103 | low | `e2e/03-marketplace-promotion-flow.spec.js:345-346` | "The newest entry shows the original name" is true before the restore is saved. Assert the entry of the restore. |
| 20.104 | low | `e2e/11-api-flow-runner.spec.js:449` | The text checked for is also in the request block of the card. Look in the response block only. |
| 20.105 | low | `e2e/05-marketplace-advertisement-flow.spec.js:916` | A list is looked up by its English name on a Ukrainian page, so count 0 always holds. Use the page's name or delete the line. |
| 20.106 | low | `e2e/06-seed-filter-sort-pagination.spec.js:561` | The wait also matches an error notification, so a first failed save goes unseen. Wait for the success one. |
| 20.107 | low | `e2e/06-seed-filter-sort-pagination.spec.js:512` | Creation and change already make 2 entries, so a restore that records nothing passes. Require one more than before. |
| 20.108 | low | `e2e/07-marketplace-delete-flow.spec.js:320` (also `:305`, `:325`, `:332`) | Delete is clicked after only checking that some row exists, so another account can be deleted. Guard with `waitForFilteredUser`. |
| 20.109 | low | `e2e/04-provider-profile-flow.spec.js:1444-1448`, `e2e/_helpers.js:257` | The order check skips what matches nothing, so an overlay with no city chip and date line passes. Require them. |
| 20.110 | low | `e2e/04-provider-profile-flow.spec.js:875-878` | Same cause on the catalog card: category chips, city chip and date line are asserted nowhere else. Require them. |
| 20.211 | low | `e2e/_flows/advertisement-filter.flow.js:63`, `:80` | Apply and clear wait for what was already visible, so a dead Clear passes. Assert the changed and the restored count. |

### Step 5: Tests that pass because of how they are built (G43)

Decision: fix (2026-12-26).
Recorded decisions to watch: the advisory lock decision (`marketplace-app/DECISIONS.md`) asks for a race test that holds one transaction open, which T4 does not; one shared database container (`integration-tests/DECISIONS.md`) is the cause of V20 and V41; closed task 252 wrote the absent-starter tests.
Related open task: none.

`level…` paths are under `integration-tests/src/test/java/org/ost/integrationtests/`; `…ApiControllerTest` files are in `marketplace-rest-api/src/test/java/org/ost/restapi/api/`; `AdvertisementAuditEnrichServiceTest` is in `marketplace-orchestrator/src/test/java/org/ost/orchestrator/services/`.

| ID | Severity | Where | What to do |
|---|---|---|---|
| V20 | low | `level1/advertisement/AdvertisementStarterIndependenceTest.java:23-26` | The shared database already holds user tables, so a new join or foreign key to them can pass. Check against a database without other starters' tables. |
| V40 | low | `level1/core/InMemoryCounterTest.java:19` | Window expiry is never tested (this counter is only the fallback). Test it with a controlled clock. |
| V41 | medium | `level1/providerprofile/ProviderProfileStarterIndependenceTest.java:23-26` | A provider-to-user schema dependency can pass for the same reason as V20. Same remedy. |
| T1 | low | `level2/restapi/OptionalStarterRestAbsenceTest.java:167-168` | The write sweep sends `{}` without `If-Match`, so most writes are refused before reaching a missing port. Send requests that get that far. |
| T2 | not rated | `level2/restapi/OptionalStarterRestAbsenceTest.java:212-225` | A failed registration is swallowed and 401/403 count as healthy. Fail on both whenever the auth starter is present. |
| T4 | low | `level1/feedback/FeedbackServiceTest.java:785`, `level2/restapi/RestAssistantLimitTest.java:185-200` | Race tests pass when the calls run one after another. Hold one transaction open with `OverlappingTransactions.run`. |
| V75 | low | `level1/advertisement/AdvertisementTitleSearchIndexTest.java:53` | The test explains its own SQL, not the repository's title clause (`AdvertisementRepository.java:57`). Explain the repository's expression. |
| V79 | low | `level1/auth/CimdRegisteredClientRepositoryTest.java:291` | The stub answers at once, so missing single-flight fetching is caught only by chance. Hold the answer until all reads wait. |
| V95 | low | `level3/restapi/AdvertisementMatrixScenarioTest.java:591` | A 415 without `Accept-Patch` passes: the header is asserted only when present. Assert it always. |
| V98 | low | `level2/orchestrator/OptionalStarterAbsenceTest.java:96`, `AdvertisementReadService.java:36` | An always-false `AdvertisementReadService.isAvailable()` passes every test (the advertisement refresh offer disappears). Assert the present case. |
| V105 | low | `level3/restapi/ProviderProfileMatrixScenarioTest.java:688` | Same as V95 for provider profiles. |
| V125 | low | `AdvertisementAuditEnrichServiceTest.java:279-284` | The "hook absent" case never simulates absence; the handling is in `AttachmentMediaService.java:104-108`, also untested. Add the absent case there. |
| V131 | low | `AdvertisementApiControllerTest.java:82-88`, `:156` | No list item is asserted to carry categories, city, author or media. Assert them. |
| V132 | low | `ProviderProfileApiControllerTest.java:145-153` | No list item is asserted to carry categories, city or author. Assert them. |
| V133 | low | `AdvertisementMediaApiControllerTest.java:90` | Only a lost file size stays unseen (a swapped name and type is caught elsewhere). Assert the size. |

### Step 6: AI rules that contradict each other or are stale (G13)

Decision: fix (2026-12-26).
Recorded decisions to watch: none
Related open task: [improvement-248](improvement-248-ai-instructions-tighten-and-doc-sync-remaining.md).

| ID | Severity | Where | What to do |
|---|---|---|---|
| 3.1 | not rated | `.claude/rules/scripts.md:33`; `.claude/commands/build-and-test.md:14`, `deploy-and-run.md:8`, `playwright.md:22`, `sonar.md:17` | Rules say run scripts in the background, commands say synchronously. State one way, in one home. |
| 3.2 | not rated | `.claude/commands/new-domain.md:79` | A new UI domain is told to use a domain Port, which the architecture test forbids. Send it through an orchestrator service. |
| 3.3 | not rated | `.claude/commands/autopilot.md:60` | Autopilot chains record-decision and sync-docs without asking; both require a yes. Say which holds. |
| 3.4 | not rated | `.claude/rules/scripts.md:241`; `.claude/commands/new-domain.md:87` | Raw Maven commands are documented and the hook blocks them. Name project scripts. |
| 3.10 | not rated | `.claude/agents/dagu/dagu-analyst.md:19` | A read-only status agent starts the runner with the script that runs the full CI. Start without a run, or report it is down. |
| 3.12 | not rated | `.claude/rules.md:261`; `.claude/agents/review/deep-review-orchestrator.md:192` | The rule forbids a task file per finding, the agent prepares one per finding. Align the agent with the rule. |
| 3.13 | not rated | `.claude/commands/autopilot.md:158`; `.claude/rules/playwright.md:32` | Database reset before Playwright: always, or not needed. Align autopilot with the Playwright rule. |
| 3.14 | not rated | `.claude/rules.md:291`; `.claude/commands/run-all-tests.md:21` | `--sandbox` is required in one place and forbidden on a developer machine in the other. Correct to what the build script does. |
| 3.15 | not rated | `.claude/commands/autopilot.md:75`, `:116` | An old approval marker path and two review lenses instead of three. Update both. |
| 3.16 | not rated | `.claude/rules/comments-and-docs.md:20`; `.claude/rules/adr.md:16` | Records "append-only" against "edited in place". Edited in place stands; fix the first. |
| 3.17 | not rated | `.claude/rules.md:95`; `.claude/skills/infra-doc-standards/SKILL.md:89` | "One line or none" has no exception for the required multi-line script headers. Add it. |
| 3.18 | not rated | `.claude/commands/new-task.md:56` | Says a path rule does not load on a Write; `.claude/nav/rules-loading.md` says it does. Correct the sentence. |
| 3.19 | not rated | `.claude/rules/platform-commons.md:129` | Port implementations are said to live with the interface; they live in the starters. Correct it, keep the embed markers. |
| 3.24 | not rated | `.claude/rules/scripts.md:86`; `.claude/nav/flows.md:23`; `.claude/commands/autopilot.md:144` | Deploy, test loop and Sonar stage are described differently. Describe each as the script does. |
| 3.25 | not rated | `.claude/rules/backlog-tasks.md:21`; `.claude/rules.md:223` | When a task is closed and where a plan is first written cannot both be followed literally. Reword. |
| 3.26 | not rated | `.claude/commands/autopilot.md:79`; `.claude/commands/run-all-tests.md:17` | They cite `CLAUDE.md` files that do not exist (autopilot also further down). Cite the rules files. |
| 3.27 | not rated | `.claude/commands/new-domain.md:8` | Names `UserFormOverlayModeHandler`, which does not exist. Name an existing class or none. |
| 3.28 | not rated | `.claude/commands/ci.md:8`; `.claude/nav/flows.md:24` | The default CI run is listed with fewer stages than it has. List all or point to the script header. |
| 3.29 | not rated | `.claude/skills/infra-doc-standards/SKILL.md:111` | The sample header says the deploy builds an image; by default it does not. Fix the sample. |
| 3.32 | not rated | `.claude/nav/rules-loading.md:64-69` | The accepted unintended `scripts/**` matches miss `backlog/research/tools/scripts` and `docs/api-collections/scripts`. Add them. |

Rejected, not to be done: 3.11 (one rule is about answering a pending approval question, the other forbids substituting another action; neither waives approval)

### Step 7: AI context load and duplication (G15)

Decision: fix; 3.21 stays the owner's rule (2026-12-26).
Recorded decisions to watch: 3.21 is the owner's deliberate rule.
Related open task: [improvement-248](improvement-248-ai-instructions-tighten-and-doc-sync-remaining.md), [improvement-273](improvement-273-ai-workflow-ideas-acceptance-by-plan-criteria-measurement-json-handoff-progress-check.md).

| ID | Severity | Where | What to do |
|---|---|---|---|
| 3.7 | not rated | `.claude/settings.json:39` | About 55 KB must be read before any `*.sh` path under a `scripts/` folder, nested ones included. Narrow the gate. |
| 3.8 | not rated | `CLAUDE.md`, `.claude/rules.md` | About 40 KB loads in every session and most subagents. Load parts on demand (see 4.3). |
| 3.9 | not rated | `.claude/rules.md:107` | Small Haiku subagents pay for the same context. Define agents that do not load it. |
| 3.20 | not rated | `.claude/rules/marketplace-orchestrator.md:15-248` | About 30 KB beyond what the classes document; drift not checked. Move what is worth keeping into Javadoc, then slim. |
| 3.30 | not rated | four review agents; the contact and feedback rules files; three starter rules files; the doc-standards skills | Text repeated between files (15 blocks reported, 5 found on re-check). Keep one home and point to it. |

Rejected, not to be done: 3.21 (the re-read rule is the owner's deliberate choice and stays)

The report's proposals on the same subject, part of this step and not counted as findings: 4.3 (shorten the
always-loaded instructions), 4.4 (shorten the two largest path-loaded rules files, `scripts.md` and
`marketplace-orchestrator.md`), 4.5 (bulk reading on `haiku`, re-check on `sonnet`, judgment only on `opus`).

### Step 8: AI hooks and approval gate (G14)

Decision: fix (2026-12-26).
Recorded decisions to watch: none
Related open task: [improvement-215](improvement-215-approval-gate-requires-template.md).

| ID | Severity | Where | What to do |
|---|---|---|---|
| 3.5 | not rated | `.claude/settings.json:77`, `:86` | The Liquibase reminders print to stderr and exit 0, so they never reach the model. Return them as added context, as the hook at `:35` does. |
| 3.6 | not rated | `.claude/settings.json:20` | A refusal or question starting with "sure" or "ok" counts as approval, and file writes through Bash skip the gate. Tighten the match and close the Bash gap (also in 215). |
| 3.22 | not rated | `.claude/commands/` | Manual-only commands are so only by prose. Set `disable-model-invocation: true` on them, as `reduce-code.md` has. |
| 3.23 | not rated | `.claude/rules/adr.md:34`, `.claude/rules.md:237` | Index regeneration, `git add` and the glob check rely on memory. Do them by hook. |

### Step 9: The rule on test coverage after a bug fix

`.claude/rules.md`, section "Test Coverage After Bug Fixes" (lines 249-250), requires Playwright tests for all affected
flows after every bug fix. Owner's decision (2026-12-26): a thing is checked at the lowest level that can see it, a
browser test only for what only the browser shows. Rewrite the rule to say that. The "Definition of Done" full browser
run for UI-visible changes is a run of existing tests, a different rule, and is not part of this change.

### Step 10: A limit of about 100 lines for new shell scripts

Owner's choice: new shell scripts stay at about 100 lines; existing ones are not touched (30 of 80 tracked `*.sh` files
are longer today). Write the rule in one home. `.claude/rules/scripts.md` loads for any folder named `scripts`, but not
for a script such as `integration-tests/run.sh` or `playwright/run.sh`; the other candidate is
`.claude/skills/infra-doc-standards/SKILL.md`. A mechanical check was not asked for.

### Step 11: The `*.test.mjs` files join CI

Six files in `docs/api-collections/scripts/`: `mcp-client.test.mjs`, `pm-shim.test.mjs`, `roles.test.mjs`,
`runner-429.test.mjs`, `runner-when.test.mjs`, `templates.test.mjs`. No script or CI step runs them; only the folder's
`README.md` says how to run one by hand: `bash docs/api-collections/scripts/run-node.sh <file>`. It needs Docker only,
no running API, and exits 1 on a failed case.

Add the run to `scripts/ci/dagu/ci.yaml`, inside an existing stage or as its own. A new stage also needs a param and a
flag in `scripts/ci/run.sh`, the `depends` list of `pipeline_metrics`, a step label in `scripts/activity-monitor/run.sh`
and the flag lists of `.claude/rules/scripts.md` and `scripts/ci/README.md`. The shell tests of 2.22 can use the same
place.

## Related

- [review report](../completed/tasks/improvement-284-full-project-review-and-documentation-audit.md): the full evidence
  of every finding ID is there.
- Near open tasks: [improvement-283](improvement-283-e2e-and-scenario-page-findings-collector.md),
  [improvement-248](improvement-248-ai-instructions-tighten-and-doc-sync-remaining.md),
  [improvement-273](improvement-273-ai-workflow-ideas-acceptance-by-plan-criteria-measurement-json-handoff-progress-check.md),
  [improvement-215](improvement-215-approval-gate-requires-template.md).
- Neighbour tasks of this series: 286 libraries and infrastructure, 287 photos, forms and history, 288 protection before
  launch, 289 missing tests and tools, 290 cleanup.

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
