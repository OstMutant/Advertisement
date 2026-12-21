# improvement-279: E2E tests: no duplicates, readable code, runs in independent parts, a scenario report and five tests near the time limit

**Type:** improvement
**Module:** `playwright/e2e/` (specs, `_flows/`, `_helpers.js`, `_fixtures.js`), `playwright/run.sh`, `playwright/playwright.config.js`, `scripts/` (the entry points that run the suite) and a new reporter file (the scenario report of phase 3)
**Priority:** medium
**When:** independent, no blockers

## Current state

The suite is about 10,400 lines (12 specs, `_flows/*.flow.js`, `_helpers.js`, `_fixtures.js`). Every test creates its own data, so any spec, any single test (`--grep`) and the whole suite run in any order and in parallel, and the full run takes about 10 minutes. The isolation of tests and the parallel workers were done earlier ([improvement-198](../completed/tasks/improvement-198-playwright-test-isolation-and-parallel-workers.md)); a fast single-spec smoke run on a pull request is proposed in [improvement-028](improvement-028-minimal-ci-pipeline.md). After a change the owner picks by hand what to run: one spec, a `--grep`, or everything. Helpers are split between `_helpers.js`, the flow files and local functions of a spec by the rule in `.claude/rules/playwright.md`; how much code is still duplicated or hard to read has not been measured.

## Why change

After most changes the whole suite is run because nothing says which part a change touches; that costs most of the working time. Duplicated and hard-to-read test code makes both a new test and a change to an old one slower and riskier.

## Expected benefit

A change is verified by the part of the suite it can affect, in a fraction of the full run, and the full run stays the check before closing a task. Test code states what each scenario checks, with each repeated action written once.

## Approach

Three phases that depend on each other: how the tests are cut (phase 1) decides what a runnable part is (phase 2), so both are researched first, together; the scenario report (phase 3) needs the step titles of phase 1 in order, so it comes after phase 1. Phase 4 (five slow tests) does not depend on the others.

- **Research first** through `/deep-research`: best practices from the web and this project's own practice, the options compared, a plan for people and a plan for the executor. The researcher reads the code and the existing reports and runs no e2e suite; a measurement that needs a run becomes a step of the executor plan.
- **Phase 1, the test code:** measure the duplicates in the code (not by eye), decide where the DAMP-over-DRY line of `docs/best-practices.md` falls, weigh page objects against the flow functions the suite uses now, then refactor in approved batches with the suite green after each.
- **Phase 2, runs in independent parts (direction chosen 2026-12-21 after the research and a plan review):** the tests are already independent of each other (own data per test); what is built is a way to choose what to run after a change. Two parts: `playwright/run.sh` accepts several specs in one run; `playwright/affected-specs.sh` selects the specs that depend on a changed test file by following the `require()` graph of the test code, and any other changed file (application code, the shared test files) means the full run. Measured first: the fixed cost of a run (database reset and application restart), which decides whether the selection is built. Rejected for now: a table of application paths per spec (it has to be maintained by hand), tags by area (static), a smoke tag, a replay of the git history, sharding on one host. They can return after the measurement. The database reset plus the application restart costs about 27 to 36 s of a 40 to 60 s fixed cost (measured 2026-12-21: reset 8 s and 4 s, Spring start 28.41 s and 22.56 s). Decided by the owner 2026-12-21: `playwright/run.sh` resets nothing by default and has one opt-in flag, `--reset-db-schema`; it is passed by hand when a clean database is wanted, and the CI and `run-all-tests` are already clean because they reset through `deploy-and-run.sh`. A data-only reset was rejected: the administrator is inserted by a Liquibase changeset, so it would not come back, and the application would still need a restart to drop its caches.
- **Phase 3, the scenario report (moved here from improvement-277, where it was added 2026-12-13 at the owner's request).** A second view of a run next to the Playwright HTML report: per test its title and under it a table of the logical steps (`test.step`) with the result, the time and the screenshots of each step (none, one or several); a click on a screenshot enlarges it. Parts:
   - **Decision first:** a step without a screenshot is a row without a picture today, because `screenshot()` in `_helpers.js` attaches to the test at chosen places only. Options: (A) with `--ux` every top-level step ends with an automatic screenshot, so every row has a picture (more files and time per run); (B) keep the chosen places and tie each screenshot to its step, rows without one stay text only; (C) A for top-level steps and B inside them. Chosen: B, because an automatic screenshot has no single page to capture when a test opens several accounts; the decision record writes it down when the reporter is built.
   - **Titles and steps first:** test titles and step titles follow one pattern (the test naming pattern of `playwright.md`, extended to steps), every test has logical steps, so the table reads as a scenario.
   - **Screenshots as captions:** the name of a screenshot is its caption in the report (dashes shown as spaces); a name that does not tell what the picture shows is renamed.
   - **Tie the screenshots to their step:** a step has none, one or several screenshots (a login dialog empty, filled in, the notification after it); the report finds each among the step it was taken in, and how the reporter reads that is investigated first.
   - **A custom Playwright reporter** (one JS file, `onTestEnd` and `onEnd`) that writes the scenario page from the results: test title, steps with status and duration, the screenshots as links to the original files, never copies; the page is a table, the step on the left (title, result, time) and its screenshots on the right (a dash when none, a thumbnail with its caption for each, a click enlarges it), plain HTML, CSS and a small script with an enlarge-on-click viewer, no library, light and dark theme.
   - **Wiring:** the reporter is added to `reporter` in `playwright/playwright.config.js` beside `list` and `html`; `playwright/run.sh` copies the page next to `pw-report/`; `playwright/README.md` and `.claude/rules/playwright.md` name it.
   - Checks: a run with `--ux` produces the page; a failed step is marked; a test with no screenshots still renders.
- **Phase 4, five tests close to the 60 s limit (moved here from improvement-277; investigated 2026-12-18, not done).** Spec 05 lines 287, 332, 369 and 456 and spec 04 line 1613 take 40 to 54 s in the CI against a limit of 60 s; the limit stays, the cause is removed.
   - **The CI is slower than a run alone** by 1.24 to 1.55 times: `e2e` and `integration` start together on 4 cores. The decision record of the CI gives the build, test and Sonar stages a low CPU weight and rejects running `e2e` after them (12 minutes longer). Open question: whether the Postgres container that the integration tests start themselves keeps the full weight; measure it with `docker stats` during one full CI run before any change.
   - **Spec 05 line 456** creates its advertisement through the form only as setup: prepare it through the REST API (about 10 s less) after checking that the edit flow does not depend on how the advertisement was created. Line 369 keeps the form creation, its claim is about an advertisement created in the UI.
   - **Spec 05 lines 287 and 332** hold three actors and four phases in one test (create 10 s, edit 10 to 16 s, administrator timeline 9 to 11 s, restore 8 s): split them like the delete test of spec 07; the version history and the rich-text edits must then be prepared through the REST API.
   - **Spec 04 line 1613** is not long (31 REST calls, 11 screenshots, 30 s alone), only slower in the CI: no rewrite, it follows the CI question above.
- **Phase 5, the logical analysis of the tests: what each test verifies, down to its logical steps.** A separate research that does not change phase 1. Parts:
   - **A map by meaning:** area, then test, then logical step; the step titles of the code are reduced to one vocabulary (action and object) so that repeats can be counted; a test without `test.step` gets derived steps, marked as derived.
   - **Repeats:** the same behaviour verified in several tests; the same step rebuilt through the UI in many tests where one flow or the REST API would serve; tests that mix unrelated claims. Per finding the options are merge, move the setup to the REST API, split, or keep (a claim that differs in its actor, role or rule is not a duplicate); the refactoring itself runs only after the owner's choice.
   - **Result form:** a summary, a matrix of step by spec and a table of optimizations; the research files are removed after the decision, this task keeps the outcome.
   - **Outcome (researched 2026-12-21):** 98 tests, 455 logical steps, 20 findings; the recommendations would save about 114 test-seconds (9%). Decision: no refactoring is executed. Every test already runs alone with its own data, and the repeated setup costs about 47 test-seconds (estimate), not enough to change the isolated-suite decision. Isolation check: 12 specs and the setup project; the e2e project runs fully parallel on 2 workers with one retry and failOnFlakyTests; there are no serial blocks, hooks or file-level mutable state; tests that change their own actor use createUser; no seeded data has a literal name; the sign-in limiter is keyed by address and e-mail. The e2e application starts with the REST write limit and the registration limit raised to 100000 (`scripts/deploy-and-run/run.sh`), so no test is bound by the per-account write budget; the last full run (2026-12-20) had no rejected seed write.
- The choice between the options is made from the research and the measured numbers, not before.

## Structure and status

```text
279 E2E tests: no duplicates, readable code, runs in independent parts, a scenario report
├─ 1. Research of both phases (/deep-research)   ✅ 2026-12-20 researched; direction chosen 2026-12-21, see node 3
│   ├─ 1.1 Duplicates and readability measured in the code   ✅ 2026-12-20 1.8% exact copies, 8.4% same shape, three line-level batches planned; the logical analysis of node 6 found the by-meaning gain not worth executing
│   └─ 1.2 Options for selective runs compared and measured   ✅ 2026-12-20 options compared; 2026-12-21 chosen: several specs per run and a selection by the require graph; a table, tags and a smoke tag deferred
├─ 2. Phase 1: refactoring of the test code      ✅ 2026-12-21 decision: the line-level batches are not executed; readability is handled by step titles and names in phase 3
├─ 3. Phase 2: runs in independent parts         ◐ 7 of 9  direction chosen 2026-12-21: several specs per run, selection from the require graph of the test code, no database reset by default, no table and no tags
│   ├─ 3.1 Measure the fixed cost of a run (database reset and application restart); the result decides whether 3.3 and 3.4 are built   ✅ 2026-12-21 run A: wall 83s, Playwright 21.7s, fixed cost 61.3s, reset yes; run B: wall 53s, Playwright 13.8s, fixed cost 39.2s, reset yes; split: reset step 8 s and 4 s, Spring start 28.41 s and 22.56 s, docker calls about 5 s
│   ├─ 3.2 `playwright/run.sh` accepts several specs in one run, checks the names before any container is touched   ✅ 2026-12-21 done; --lint green, two specs in one run 6 passed, bad names exit 1 before any container; full suite not run (3.6)
│   ├─ 3.3 `playwright/affected-specs.sh` and its test: the specs that depend on a changed test file, ALL for any other file   ⬜
│   ├─ 3.4 `run.sh --changed <ref>`, the `--lint` check, documentation, the decision record   ⬜
│   ├─ 3.5 `run.sh` resets the database only with `--reset-db-schema`   ✅ 2026-12-21 done; without the flag no restart and the data stays, with it the schema is recreated, no database container exits 1
│   ├─ 3.6 Proof: the full suite three times, the first run with the flag, the next two without it on the same database   ✅ 2026-12-21 three runs, each 93 passed, 6 skipped, 0 flaky; sum of test times 1223, 1317, 1362 s as data accumulates
│   ├─ 3.7 Rename of `--reset-only-db`   ✅ 2026-12-21 dropped by the owner, a cosmetic change
│   ├─ 3.8 The decision record of the isolated parallel suite updated (`/record-decision`)   ✅ 2026-12-21 the record says the reset is on request; index and map regenerated
│   └─ 3.9 `--reset-db-schema` in the command and the full-run instructions   ✅ 2026-12-21 dropped by the owner, the flag is passed by hand when needed
├─ 4. Phase 3: the scenario report (custom reporter), moved here from improvement-277                 ⬜ option B chosen: a step has none, one or several screenshots tied to it, a step without one shows a dash
│   ├─ 4.1 Test titles and step titles follow one pattern, tests without steps get steps   ⬜ measured 2026-12-17: 93 tests, 44 without a test.step (spec 02: 15, 03: 4, 04: 4, 05: 3, 06: 4, 08: 1, 09: 5, 10: 4, 11: 2, 12: 2, 01: 1), 4 step titles repeated inside one file; the step title pattern is not yet written in playwright.md; recount needed: the last full run (2026-12-20) had 93 passed and 6 skipped
│   │   ├─ 4.1.1 The step title pattern written in playwright.md ("{area} — {what is verified}", unique inside a test)   ⬜
│   │   ├─ 4.1.2 Spec 02: 15 tests without steps, repeated titles   ⬜
│   │   ├─ 4.1.3 Specs 03, 04 and 05: 11 tests without steps, 4 repeated step titles   ⬜
│   │   ├─ 4.1.4 Specs 01 and 06: 5 tests without steps   ⬜
│   │   └─ 4.1.5 Specs 08 to 12 (API tests, the actuator, the runner page): 14 tests without steps   ⬜
│   ├─ 4.2 Screenshot names read as captions   ⬜
│   ├─ 4.3 Which step a screenshot belongs to: how the reporter reads it, investigated first   ◐ 2026-12-16 documentation read: TestStep.attachments (since 1.50) ties an attachment made by testInfo.attach to its step, TestResult.steps and TestResult.attachments carry body or path; still open for a live probe with a throwaway reporter on one spec: screenshots of nested steps, body or path inside the reporter, the categories of steps (test.step, expect, pw:api), screenshots taken outside any step
│   └─ 4.4 The reporter: the table with the step on the left and the screenshots on the right, wiring in the config and run.sh, README and playwright.md, the decision record   ⬜
├─ 5. Phase 4: five tests close to the 60 s limit, moved here from improvement-277   ◐ 0 of 4  investigated 2026-12-18, not done
│   ├─ 5.1 CI slower than a run alone (1.24 to 1.55 times): measure with `docker stats` whether the Postgres of the integration tests keeps the full CPU weight; the order of the stages is not changed   ⬜
│   ├─ 5.2 Spec 05 line 456: prepare the advertisement through the REST API after checking that the edit flow does not depend on how it was created; line 369 keeps the form creation   ⬜
│   ├─ 5.3 Spec 05 lines 287 and 332: split into create and edit, administrator timeline, restore; the history prepared through the REST API   ⬜
│   └─ 5.4 Spec 04 line 1613: no rewrite planned, it follows 5.1   ⬜
├─ 6. Phase 5: logical analysis of the tests, down to their logical steps   ✅ 2026-12-21 researched, no refactoring executed
│   ├─ 6.1 The map: area, test, logical step (derived steps marked as derived)   ✅ 2026-12-21 98 tests, 455 steps, 266 distinct
│   ├─ 6.2 Logical repeats and steps rebuilt through the UI   ✅ 2026-12-21 20 findings, about 114 test-seconds (9%) saved if all recommended ones were taken
│   ├─ 6.3 Tests that mix unrelated claims   ✅ 2026-12-21 five tests, splitting costs seconds and conflicts with the extend-an-existing-test rule
│   └─ 6.4 Decisions per finding and the plan of batches   ✅ 2026-12-21 decision: not executed, the gain does not justify the effort
└─ 7. Closing the task (Operational notes, full suite, move to completed, BACKLOG row, archive, counters)   ⬜
```

## Execution plan

Each step is shown to the owner and approved before it runs; `git add` after each file change, never `git commit` unless asked. Runs go through `scripts/activity-monitor.sh` with `--ux` (`.claude/rules/scripts.md`); `.claude/rules/scripts.md`, `.claude/nav/flows.md` and `.claude/nav/context-loading.md` are read before the first run. Code comments are one line or none, no task number. A new bash file gets the 7-field header of `infra-doc-standards`. The executor of each step is named in its title; a step marked haiku is applied from the exact change written here.

Not built, by the owner's decision of 2026-12-21: a table of application paths per spec, area tags, a smoke tag, the replay of the git history, a data-only database reset. The first four can come back after the measurement of 3.1.
Order: 3.3, then 3.4.

### 3.1 Measure the fixed cost of a run (haiku)
Run `scripts/playwright.sh 12-actuator --ux` twice in a row (the first finds data and resets it, the second finds the database as the first left it). `orchestrator.log` only grows, so before each run note its line count and read only the lines added by that run ("Database has data — stopping app, resetting, restarting..." or "Database already clean — skipping reset."). Record per run the wall time of the whole script, the Playwright time (the `passed (...)` line of `scripts/logs/playwright/run.log`) and whether the reset happened. Fixed cost = wall time minus Playwright time. No code changes; only node 3.1 of this task is edited, with the two numbers and the two script runs under Operational notes.

### 3.2 Several specs in one run (haiku)
Files: `playwright/run.sh`, `.claude/rules/playwright.md`, `playwright/README.md`, `.claude/rules/scripts.md` (the two `playwright.sh [scenario]` mentions become `[scenario ...]`), and the `run.sh` header (`Usage` and the scenario description). Exact change in `run.sh`:
1. `SCENARIO=""` becomes `SCENARIOS=()`; `else SCENARIO="$arg"; fi` becomes `else SCENARIOS+=("$arg"); fi`.
2. Directly after the argument loop, a block that runs only when neither `--lint` nor `--shot` is given and `SCENARIOS` is not empty: when `e2e` is among the scenarios and there is more than one, print an error, `emit_agentic_error_block "validation" "false" "arg-parsing" "e2e cannot be combined with other scenarios -- pass e2e alone or a list of specs."` and `exit 1`; when `e2e` is not among them, for every name resolve the spec file exactly as the branch on the old lines 364-367 does (a name with a slash is a path, otherwise `find` by name), print the same "spec not found" message and available list and `exit 1` for a missing file, and append the relative path to `SPEC_RELS`.
3. The run block (old lines 360-381): the three copies of the `docker exec ... npx playwright test` command become one, with `TARGET` set before it: the list from `SPEC_RELS`, each path quoted as the grep pattern is (`printf '%q ' "${SPEC_RELS[@]}"`), else `e2e/` when a scenario was given (only `e2e` remains then), else empty.
Also fixed here: a name ending in `.spec.js` is reported as not found, although the header says "with or without .spec.js" (only a `.spec` suffix is stripped), so both suffixes are stripped. `[scenario]` also becomes `[scenario ...]` in `.claude/nav/flows.md`, `.claude/commands/playwright.md` and `scripts/activity-monitor/README.md`. After the header change `docs/architecture/scripts/generate-architecture-model.sh` regenerates the architecture map (it holds the header), the diff is reviewed and staged. `.claude/rules/scripts.md` line 307 has the same `[scenario]` mention as line 11. ShellCheck is not installed in this environment; the CI `shellcheck` stage covers `playwright/`.
The unknown-spec exit code stays 1. One example line in `playwright.md` and `README.md`: `bash playwright/run.sh 04-provider-profile-flow 10-rest-api-flow --ux  # several specs in one run`.
Verification (haiku runs it): `bash -n playwright/run.sh` and `--lint` pass (`--lint` does not check `run.sh`); `scripts/playwright.sh 12-actuator 01-marketplace-empty-flow --ux` runs both specs once with the setup project; an unknown name exits 1 before the application is touched (check that no container was stopped or started); `e2e` with another name exits 1; a name ending in `.spec.js` is found; `e2e --grep <actuator test>` and the same `--grep` with no scenario both run.

### 3.3 The selection script and its test (sonnet)
Files: new `playwright/affected-specs.sh <base> [<head>]` with `--check`, and new `playwright/affected-specs.test.sh` (a header, a `mktemp` fixture tree, after the pattern of `scripts/utils/*.test.sh`).
- Changed files: `git diff --name-only <base> <head>` when `<head>` is given, otherwise `git diff --name-only <base>` plus untracked files; a deleted file never selects a spec (a spec is selected only when its file exists).
- Rules in order for each changed file: (1) ignored when it matches `*.md`, `backlog/*`, `docs/*` except `docs/api-collections/*`, `.claude/*`, `*/src/test/*`, `integration-tests/*`; (2) a spec file selects itself; (3) a file reachable by `require()` from `_fixtures.js`, `global.setup.js` or `playwright.config.js` (today `_helpers.js`, `seed.flow.js`, `auth.flow.js`, `audit.flow.js`, `settings.flow.js`, `entity-activity.flow.js`) selects ALL, because the setup project and the fixtures serve every spec; (4) any other `_flows/<x>.flow.js` selects every spec that requires it directly or through other flow files, to a fixed point; (5) any other file, under `playwright/` or outside it, selects ALL.
- Output: `ALL`, or one spec path per line relative to `playwright/` (`e2e/04-provider-profile-flow.spec.js`), sorted, or nothing; the files that caused ALL go to stderr.
- `--check`: only specifiers that start with `./` or `../` are resolved (`.js` is appended when absent); bare module names such as `fs` and `@playwright/test` are skipped; it fails when a resolved `require()` is not a literal path or points to a missing file. File system only, never git (the CI tree has no `.git`).
- Bash, `set -euo pipefail`, shellcheck clean (the CI stage already covers `playwright/`).
- The test covers: an ignored file; a spec; a narrow flow; transitive flows; a file reachable from `_fixtures.js` or `global.setup.js` (`seed.flow.js` gives ALL); `_helpers.js`; an unknown file; a deleted spec; `docs/api-collections/*` gives ALL; `--check` with a broken `require`.
Verification: the test passes; on the real tree a changed `.md` prints nothing, `_flows/delete.flow.js` prints specs 03, 04, 05, 07, `_helpers.js` and `seed.flow.js` print ALL; `--check` exits 0.

### 3.4 `--changed`, the lint check, documentation, the decision record
`run.sh` (sonnet): new flag `--changed <ref>` parsed like `--grep`. With a scenario it is a usage error (exit 1, `emit_agentic_error_block "validation"`). Otherwise, after the checks of 3.2 and before any container is touched, it runs `affected-specs.sh <ref>`; on its failure it exits 1 with an error block; it prints the selection; an empty selection prints `No e2e spec is affected by the changes since <ref>.`, emits the success block and exits 0; `ALL` runs scenario `e2e`; a list runs through 3.2. When the selection (or any explicit list) contains `06-seed-filter-sort-pagination` and `--full` is not given, one warning line says that spec is entirely skipped without `--full`. `--lint` runs `affected-specs.sh --check` first and fails with it (`emit_agentic_error_block "business" "false" "affected-specs-check" ...`), and runs `affected-specs.test.sh` when it exists.
Documentation (haiku): the `run.sh` header (`Usage`, `Uses`: `git` and `playwright/affected-specs.sh`, the `--lint` description), one example line `bash playwright/run.sh --changed HEAD --ux  # only the specs the uncommitted changes can affect; the full run still closes a task` in `.claude/rules/playwright.md` and `playwright/README.md` (with a link to the script next to the existing links).
Verification: `--lint` passes; `scripts/playwright.sh --changed HEAD --ux` with only a `.md` changed starts no application; a one-line change in `_flows/delete.flow.js` runs specs 03, 04, 05, 07 with the setup project first; `--changed HEAD 04-provider-profile-flow` exits 1.
Decision record (main thread, through `/record-decision`, never hand-written): a selective run picks specs by the require graph of the test code, an unknown file means the full run, the check is part of `--lint`; rejected: a table of paths, area tags, sharding on one host, Playwright `--only-changed` (sees test imports only and needs git in the container). Final check: `scripts/playwright.sh e2e --full --ux` green and `bash scripts/build-and-test.sh --unit --integration --sandbox`.

### 3.6 Proof that the suite does not depend on the database state (haiku runs)
`scripts/playwright.sh e2e --full --ux --reset-db-schema`, then `scripts/playwright.sh e2e --full --ux` twice. About 11 min each, run in the background. Record per run the wall time and the numbers of passed, skipped and flaky tests. Expected: every test passed except the 6 skipped of spec 11 on the local stack, nothing flaky. If a run fails, stop and name the failing tests with their trace: that is a dependence on the database state, and the default of 3.5 is not kept until it is removed.

### 3.8 The decision record (main thread)
In `playwright/DECISIONS.md`, in the decision on the isolated parallel suite, the Consequences line "The database is still reset before a run (`run.sh`), but no test depends on it." becomes "`run.sh` resets the database only on request (`--reset-db-schema`); no test depends on it." with `**Changed:**` and a `History` line, through `/record-decision`, then `bash .claude/nav/scripts/generate-adr-index.sh`.

### Side findings (outside the phases, not decided)
- `--ux` costs about 141 s (11%) of a full run: 941 screenshots (measured by the logical analysis of 2026-12-21).
- `.claude/rules/playwright.md` says spec 06 takes about 2 min to seed; the logical analysis found its 214 s are UI round trips, not seeding, so that sentence is probably stale.
- Spec 11 is skipped on the local stack (6 tests, no dev tools); only the CI stack runs it.
- The e2e application starts with the REST write limit and the registration limit raised to 100000 (`scripts/deploy-and-run/run.sh`), so no e2e test meets the real per-account write budget; the 429 tests of spec 02 cover the sign-in limits only.
- Of the 40 to 60 s fixed cost of a run, 27 to 36 s are the reset and the restart and about 5 s are docker calls (a `docker exec` 0.12 s, a `docker cp` 0.07 s, 31 files copied one by one); the remaining 5 to 20 s (start of `npx playwright`, copy of the report, the application log) are not broken down.
- `playwright/pw-report/` holds 64 MB on disk against 800 KB in the container after the last run; the copy merges into the folder; not examined.

### Where it stopped (2026-12-21)
- Done: both researches, the logical analysis, the isolation check, the measurement of the fixed cost (3.1), the plan of node 3 reviewed twice.
- Next: 3.3, then 3.4. Each step is shown and approved first.
- Nothing is committed; the task file and `backlog/research/tools/observations.md` are staged. Both research topics of this task are removed.
- Phases 3 and 4 (the scenario report, the slow tests) and the closing node 7 are not started; the task stays open.

## Related

- [improvement-277](../completed/tasks/improvement-277-e2e-test-ids-and-test-code-refactoring.md): done; its step 4 already covered part of the test code.
- [improvement-198](../completed/tasks/improvement-198-playwright-test-isolation-and-parallel-workers.md): the isolation and parallel workers this task builds on.
- [improvement-028](improvement-028-minimal-ci-pipeline.md): proposes a fast smoke run on a pull request and the full run nightly.
- `docs/best-practices.md`, section "Playwright / End-to-End Testing".
- `.claude/rules/playwright.md`, "Helper organization rules".
- The decision records of the playwright module (find them through `.claude/nav/adr-index.md`): the isolated parallel suite and the lint ratchet.

## Operational notes
- token_cost_review: 991440
- token_cost_research: 441204
- token_cost_verification: n/a
- review_signal_ratio: n/a
- context_loading_task_type: n/a
- context_loading_consulted: n/a
- context_loading_matched: n/a
- flows_situation: deep research of an e2e test plan
- flows_chosen: /deep-research
- flows_matched: yes
- haiku_decomposition_used: yes
- haiku_decomposition_dispatch_count: 6
- haiku_decomposition_rework_needed: 0 / 6
- adrs_referenced: ADR-005 (playwright), ADR-007 (taxon-spring-boot-starter)

### Agent calls
- deep research of selective e2e runs and test code refactoring (phases 1 and 2) | subagent_type=deep-researcher | tokens=203482 | tool_uses=43 | duration_s=1305 | mode=background | batch=solo
- deep research of the logical analysis of the e2e tests (phase 5) | subagent_type=deep-researcher | tokens=237722 | tool_uses=83 | duration_s=28518 | mode=background | batch=solo
- review of the plan for steps 1 and 2 of the spec 03 merges | subagent_type=plan-approval-reviewer | tokens=172219 | tool_uses=46 | duration_s=240 | mode=foreground | batch=solo
- update of stale facts in this task file | subagent_type=general-purpose (model haiku) | tokens=73971 | tool_uses=16 | duration_s=48 | mode=foreground | batch=solo
- add phase 5 to this task file | subagent_type=general-purpose (model haiku) | tokens=67785 | tool_uses=5 | duration_s=32 | mode=foreground | batch=solo
- review of the selective-run plan of node 3 | subagent_type=plan-approval-reviewer | tokens=173508 | tool_uses=33 | duration_s=235 | mode=foreground | batch=solo
- close node 2 in the status tree | subagent_type=general-purpose (model haiku) | tokens=63345 | tool_uses=3 | duration_s=27 | mode=foreground | batch=solo
- review of the skip-reset plan of node 3 | subagent_type=plan-approval-reviewer | tokens=172669 | tool_uses=35 | duration_s=184 | mode=foreground | batch=solo
- rewrite of node 3 and the execution plan | subagent_type=general-purpose (model haiku) | tokens=76595 | tool_uses=11 | duration_s=56 | mode=foreground | batch=solo
- measure the fixed cost of a run | subagent_type=general-purpose (model haiku) | tokens=86100 | tool_uses=15 | duration_s=176 | mode=foreground | batch=solo
- review of the plan of step 3.2 | subagent_type=plan-approval-reviewer | tokens=158951 | tool_uses=31 | duration_s=131 | mode=foreground | batch=solo
- implementation and verification of step 3.2 | subagent_type=general-purpose (model haiku) | tokens=131490 | tool_uses=31 | duration_s=692 | mode=foreground | batch=solo
- review of the plan of step 3.5 | subagent_type=plan-approval-reviewer | tokens=180680 | tool_uses=27 | duration_s=102 | mode=foreground | batch=solo
- implementation and verification of step 3.5 | subagent_type=general-purpose (model haiku) | tokens=161752 | tool_uses=41 | duration_s=679 | mode=foreground | batch=solo
- proof runs of step 3.6 | subagent_type=general-purpose (model haiku) | tokens=97517 | tool_uses=25 | duration_s=2018 | mode=background | batch=solo
- review of the plan of step 3.8 | subagent_type=plan-approval-reviewer | tokens=133413 | tool_uses=16 | duration_s=86 | mode=foreground | batch=solo

### Script/command runs
- scripts/playwright.sh 12-actuator --ux (run A) | duration_s=83 | mode=foreground | result=pass
- scripts/playwright.sh 12-actuator --ux (run B) | duration_s=53 | mode=foreground | result=pass
- scripts/playwright.sh --lint --ux | duration_s=17 | mode=foreground | result=pass
- scripts/playwright.sh 12-actuator no-such-spec (expected exit 1) | duration_s=4 | mode=foreground | result=pass
- scripts/playwright.sh e2e 12-actuator (expected exit 1) | duration_s=4 | mode=foreground | result=pass
- scripts/playwright.sh 12-actuator 01-marketplace-empty-flow --ux | duration_s=70 | mode=foreground | result=pass
- scripts/playwright.sh 12-actuator.spec.js --ux | duration_s=49 | mode=foreground | result=pass
- scripts/playwright.sh e2e --grep <actuator test> --ux | duration_s=41 | mode=foreground | result=pass
- scripts/playwright.sh --grep <actuator test> --ux | duration_s=12 | mode=foreground | result=pass
- docs/architecture/scripts/generate-architecture-model.sh | duration_s=377 | mode=foreground | result=pass
- scripts/playwright.sh --lint | duration_s=12 | mode=foreground | result=pass
- scripts/playwright.sh 02-marketplace-authentication-flow --ux | duration_s=61 | mode=foreground | result=pass
- scripts/playwright.sh 12-actuator --ux | duration_s=17 | mode=foreground | result=pass
- scripts/playwright.sh 12-actuator --ux --reset-db-schema | duration_s=53 | mode=foreground | result=pass
- DB_PORT=1 scripts/playwright.sh 12-actuator --reset-db-schema --ux (expected exit 1) | duration_s=5 | mode=foreground | result=pass
- docs/architecture/scripts/generate-architecture-model.sh | duration_s=376 | mode=foreground | result=pass
- scripts/playwright.sh e2e --full --ux --reset-db-schema | duration_s=673 | mode=background | result=pass
- scripts/playwright.sh e2e --full --ux (second run) | duration_s=689 | mode=background | result=pass
- scripts/playwright.sh e2e --full --ux (third run; wall clock unreliable, Playwright reports 11.4m) | duration_s=424 | mode=background | result=pass
- docs/architecture/scripts/generate-architecture-model.sh (step 3.8) | duration_s=360 | mode=foreground | result=pass

### Commands used
- /deep-research | uses=2 | failed=1 | note=the first run was stopped by an API rate limit and resumed from its saved files
- /record-decision | uses=1 | failed=0 | note=changed the isolated-suite record
- /review-plan | uses=6 | failed=0 | note=each run found real gaps: lost claims in a merge plan, gaps in the selective-run plans, unquoted paths and missed docs in 3.2, a missed k8s README and verification that could pass with the old code in 3.5, a missing trade-off in the decision record of 3.8

### Coverage
- review | scope=e2e spec 03 steps 1 and 2 (test removals and merges, logic-loss comparison) | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=4 | rejected=0 | corrected=0 | level=n/a
- review | scope=task 279 node 3 rewrite and the four-step plan for selective e2e runs | in_scope=6 | covered=5 | not_covered=1 | not_covered_list=hooks of .claude/settings.json | confirmed=10 | rejected=0 | corrected=0 | level=n/a
- review | scope=task 279 node 3 steps 3.5-3.7 (the reset flags, a proof run, skipping the database reset by default for selective e2e runs) | in_scope=6 | covered=5 | not_covered=1 | not_covered_list=hooks of .claude/settings.json | confirmed=5 | rejected=0 | corrected=0 | level=n/a
- review | scope=several specs in one e2e run (step 3.2) | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=4 | rejected=1 | corrected=4 | level=n/a
- review | scope=task 279 step 3.5, database reset only on request | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=5 | rejected=0 | corrected=5 | level=n/a
- review | scope=task 279 step 3.8, decision record on the database reset on request | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=3 | rejected=0 | corrected=3 | level=n/a
