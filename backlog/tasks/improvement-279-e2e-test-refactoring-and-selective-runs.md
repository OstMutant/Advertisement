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

- **Research first** through `/deep-research`: best practices from the web and this project's own practice, the options compared, a plan for people and a plan for the executor.
- **Phase 1, the test code:** measure the duplicates in the code (not by eye), decide where the DAMP-over-DRY line of `docs/best-practices.md` falls, weigh page objects against the flow functions the suite uses now, then refactor in approved batches with the suite green after each.
- **Phase 2, runs in independent parts:** the tests are already independent of each other (own data per test). What is open is choosing what to run after a change. Options to weigh: a map from a changed file to the specs it affects; tags by area; a fast subset for iteration with the full run kept for closing a task, including a fast smoke subset as proposed in improvement-028; sharding of the full run. Whether each pays off is measured before it is built.
- **Phase 3, the scenario report (moved here from improvement-277, where it was added 2026-12-13 at the owner's request).** A second view of a run next to the Playwright HTML report: per test its title and under it a table of the logical steps (`test.step`) with the result, the time and the screenshots of each step (none, one or several); a click on a screenshot enlarges it. Parts:
   - **Decision first:** a step without a screenshot is a row without a picture today, because `screenshot()` in `_helpers.js` attaches to the test at chosen places only. Options: (A) with `--ux` every top-level step ends with an automatic screenshot, so every row has a picture (more files and time per run); (B) keep the chosen places and tie each screenshot to its step, rows without one stay text only; (C) A for top-level steps and B inside them. Chosen: B, because an automatic screenshot has no single page to capture when a test opens several accounts; the decision record writes it down when the reporter is built.
   - **Titles and steps first:** test titles and step titles follow one pattern (the test naming pattern of `playwright.md`, extended to steps), every test has logical steps, so the table reads as a scenario.
   - **Screenshots as captions:** the name of a screenshot is its caption in the report (dashes shown as spaces); a name that does not tell what the picture shows is renamed.
   - **Tie the screenshots to their step:** a step has none, one or several screenshots (a login dialog empty, filled in, the notification after it); the report finds each among the step it was taken in, and how the reporter reads that is investigated first.
   - **A custom Playwright reporter** (one JS file, `onTestEnd` and `onEnd`) that writes the scenario page from the results: test title, steps with status and duration, the screenshots as links to the original files, never copies; the page is a table, the step on the left (title, result, time) and its screenshots on the right (a dash when none, a thumbnail with its caption for each, a click enlarges it), plain HTML, CSS and a small script with an enlarge-on-click viewer, no library, light and dark theme.
   - **Wiring:** the reporter is added to `reporter` in `playwright/playwright.config.js` beside `list` and `html`; `playwright/run.sh` copies the page next to `pw-report/`; `playwright/README.md` and `.claude/rules/playwright.md` name it.
   - Checks: a run with `--ux` produces the page; a failed step is marked; a test with no screenshots still renders.
- **Phase 4, five tests close to the 60 s limit (moved here from improvement-277; investigated 2026-12-18, not done).** Spec 05 lines 282, 327, 364 and 451 and spec 04 line 1608 take 40 to 54 s in the CI against a limit of 60 s; the limit stays, the cause is removed.
   - **The CI is slower than a run alone** by 1.24 to 1.55 times: `e2e` and `integration` start together on 4 cores. The decision record of the CI gives the build, test and Sonar stages a low CPU weight and rejects running `e2e` after them (12 minutes longer). Open question: whether the Postgres container that the integration tests start themselves keeps the full weight; measure it with `docker stats` during one full CI run before any change.
   - **Spec 05 line 451** creates its advertisement through the form only as setup: prepare it through the REST API (about 10 s less) after checking that the edit flow does not depend on how the advertisement was created. Line 364 keeps the form creation, its claim is about an advertisement created in the UI.
   - **Spec 05 lines 282 and 327** hold three actors and four phases in one test (create 10 s, edit 10 to 16 s, administrator timeline 9 to 11 s, restore 8 s): split them like the delete test of spec 07; the version history and the rich-text edits must then be prepared through the REST API.
   - **Spec 04 line 1608** is not long (31 REST calls, 11 screenshots, 30 s alone), only slower in the CI: no rewrite, it follows the CI question above.
- The choice between the options is made from the research and the measured numbers, not before.

## Structure and status

```text
279 E2E tests: no duplicates, readable code, runs in independent parts, a scenario report
├─ 1. Research of both phases (/deep-research)   ⬜
│   ├─ 1.1 Duplicates and readability measured in the code   ⬜
│   └─ 1.2 Options for selective runs compared and measured   ⬜ owner choice after the research
├─ 2. Phase 1: refactoring of the test code      ⬜
├─ 3. Phase 2: runs in independent parts         ⬜
├─ 4. Phase 3: the scenario report (custom reporter), moved here from improvement-277                 ⬜ option B chosen: a step has none, one or several screenshots tied to it, a step without one shows a dash
│   ├─ 4.1 Test titles and step titles follow one pattern, tests without steps get steps   ⬜ measured 2026-12-17: 93 tests, 44 without a test.step (spec 02: 15, 03: 4, 04: 4, 05: 3, 06: 4, 08: 1, 09: 5, 10: 4, 11: 2, 12: 2, 01: 1), 4 step titles repeated inside one file; the step title pattern is not yet written in playwright.md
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
│   ├─ 5.2 Spec 05 line 451: prepare the advertisement through the REST API after checking that the edit flow does not depend on how it was created; line 364 keeps the form creation   ⬜
│   ├─ 5.3 Spec 05 lines 282 and 327: split into create and edit, administrator timeline, restore; the history prepared through the REST API   ⬜
│   └─ 5.4 Spec 04 line 1608: no rewrite planned, it follows 5.1   ⬜
└─ 6. Closing the task (Operational notes, full suite, move to completed, BACKLOG row, archive, counters)   ⬜
```

## Related

- [improvement-277](improvement-277-e2e-test-ids-and-test-code-refactoring.md): blocks this task; its step 4 already covers part of the test code.
- [improvement-198](../completed/tasks/improvement-198-playwright-test-isolation-and-parallel-workers.md): the isolation and parallel workers this task builds on.
- [improvement-028](improvement-028-minimal-ci-pipeline.md): proposes a fast smoke run on a pull request and the full run nightly.
- `docs/best-practices.md`, section "Playwright / End-to-End Testing".
- `.claude/rules/playwright.md`, "Helper organization rules".
- The decision records of the playwright module (find them through `.claude/nav/adr-index.md`): the isolated parallel suite and the lint ratchet.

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
