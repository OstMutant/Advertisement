# improvement-279: E2E tests: no duplicates, readable code, runs in independent parts, a scenario report and five tests near the time limit

**Type:** improvement
**Module:** `playwright/e2e/` (specs, `_flows/`, `_helpers.js`, `_fixtures.js`), `playwright/run.sh`, `playwright/playwright.config.js`, `scripts/` (the entry points that run the suite) and a new reporter file (the scenario report of phase 3)
**Priority:** medium
**When:** independent, no blockers

## Current state

The suite is about 10,400 lines (12 specs, `_flows/*.flow.js`, `_helpers.js`, `_fixtures.js`). Every test creates its own data, so any spec, any single test (`--grep`) and the whole suite run in any order and in parallel, and the full run takes about 10 minutes. The isolation of tests and the parallel workers were done earlier ([improvement-198](improvement-198-playwright-test-isolation-and-parallel-workers.md)); a fast single-spec smoke run on a pull request is proposed in [improvement-028](../../tasks/improvement-028-minimal-ci-pipeline.md). After a change the owner picks by hand what to run: one spec, a `--grep`, or everything. Helpers are split between `_helpers.js`, the flow files and local functions of a spec by the rule in `.claude/rules/playwright.md`; how much code is still duplicated or hard to read has not been measured.

## Why change

After most changes the whole suite is run because nothing says which part a change touches; that costs most of the working time. Duplicated and hard-to-read test code makes both a new test and a change to an old one slower and riskier.

## Expected benefit

A change is verified by the part of the suite it can affect, in a fraction of the full run, and the full run stays the check before closing a task. Test code states what each scenario checks, with each repeated action written once.

## Approach

Three phases that depend on each other: how the tests are cut (phase 1) decides what a runnable part is (phase 2), so both are researched first, together; the scenario report (phase 3) starts with a pilot page, then the step titles. Phase 4 (five slow tests) does not depend on the others.

- **Research first** through `/deep-research`: best practices from the web and this project's own practice, the options compared, a plan for people and a plan for the executor. The researcher reads the code and the existing reports and runs no e2e suite; a measurement that needs a run becomes a step of the executor plan.
- **Phase 1, the test code:** measure the duplicates in the code (not by eye), decide where the DAMP-over-DRY line of `docs/best-practices.md` falls, weigh page objects against the flow functions the suite uses now, then refactor in approved batches with the suite green after each.
- **Phase 2, runs in independent parts (direction chosen 2026-12-21 after the research and a plan review):** the tests are already independent of each other (own data per test). Built: `playwright/run.sh` accepts several specs in one run. Not built: a script selecting the specs from the `require()` graph of the test code (dropped by the owner: a changed spec is visible in the diff, application code would always mean ALL, and the users of a flow file are one search away). Measured first: the fixed cost of a run (database reset and application restart), which decides whether the selection is built. Rejected for now: a table of application paths per spec (it has to be maintained by hand), tags by area (static), a smoke tag, a replay of the git history, sharding on one host. They can return after the measurement. The database reset plus the application restart costs about 27 to 36 s of a 40 to 60 s fixed cost (measured 2026-12-21: reset 8 s and 4 s, Spring start 28.41 s and 22.56 s). Decided by the owner 2026-12-21: `playwright/run.sh` resets nothing by default and has one opt-in flag, `--reset-db-schema`; it is passed by hand when a clean database is wanted, and the CI and `run-all-tests` are already clean because they reset through `deploy-and-run.sh`. A data-only reset was rejected: the administrator is inserted by a Liquibase changeset, so it would not come back, and the application would still need a restart to drop its caches.
- **Phase 3, the scenario report (moved here from improvement-277, where it was added 2026-12-13 at the owner's request).** A second view of a run next to the Playwright HTML report: per test its title and under it a table of the logical steps (`test.step`) with the result, the time and the screenshots of each step (none, one or several); a click on a screenshot enlarges it. Parts:
   - **Decision first:** a step without a screenshot is a row without a picture today, because `screenshot()` in `_helpers.js` attaches to the test at chosen places only. Options: (A) with `--ux` every top-level step ends with an automatic screenshot, so every row has a picture (more files and time per run); (B) keep the chosen places and tie each screenshot to its step, rows without one stay text only; (C) A for top-level steps and B inside them. Chosen: B, because an automatic screenshot has no single page to capture when a test opens several accounts; the decision record writes it down when the reporter is built.
   - **Titles and steps first:** test titles and step titles follow one pattern (the test naming pattern of `playwright.md`, extended to steps), every test has logical steps, so the table reads as a scenario.
   - **Screenshots as captions:** the name of a screenshot is its caption in the report (dashes shown as spaces); a name that does not tell what the picture shows is renamed.
   - **Tie the screenshots to their step:** a step has none, one or several screenshots (a login dialog empty, filled in, the notification after it); the report finds each among the step it was taken in, and how the reporter reads that is investigated first.
   - **A custom Playwright reporter** (one JS file, `onTestEnd` and `onEnd`) that writes the scenario page from the results: test title, steps with status and duration, the screenshots as links to the files of the HTML report, never copies; the page is a table, the step on the left (title, result, time) and its screenshots on the right (a dash when none, a thumbnail with its caption for each, a click enlarges it), plain HTML, CSS and a small script with an enlarge-on-click viewer, no library, light and dark theme.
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
├─ 3. Phase 2: runs in independent parts         ✅ 2026-12-21 several specs per run, database reset only on request; no selection script, no table and no tags
│   ├─ 3.1 Measure the fixed cost of a run (database reset and application restart); the result decides whether 3.3 and 3.4 are built   ✅ 2026-12-21 run A: wall 83s, Playwright 21.7s, fixed cost 61.3s, reset yes; run B: wall 53s, Playwright 13.8s, fixed cost 39.2s, reset yes; split: reset step 8 s and 4 s, Spring start 28.41 s and 22.56 s, docker calls about 5 s
│   ├─ 3.2 `playwright/run.sh` accepts several specs in one run, checks the names before any container is touched   ✅ 2026-12-21 done; --lint green, two specs in one run 6 passed, bad names exit 1 before any container; full suite not run (3.6)
│   ├─ 3.3 `playwright/affected-specs.sh` and its test: the specs that depend on a changed test file, ALL for any other file   ✅ 2026-12-21 dropped by the owner: a changed spec is visible in the diff, application code would always mean ALL, and the users of a flow file are one search away
│   ├─ 3.4 `run.sh --changed <ref>`, the `--lint` check, documentation, the decision record   ✅ 2026-12-21 dropped by the owner: a changed spec is visible in the diff, application code would always mean ALL, and the users of a flow file are one search away
│   ├─ 3.5 `run.sh` resets the database only with `--reset-db-schema`   ✅ 2026-12-21 done; without the flag no restart and the data stays, with it the schema is recreated, no database container exits 1
│   ├─ 3.6 Proof: the full suite three times, the first run with the flag, the next two without it on the same database   ✅ 2026-12-21 three runs, each 93 passed, 6 skipped, 0 flaky; sum of test times 1223, 1317, 1362 s as data accumulates
│   ├─ 3.7 Rename of `--reset-only-db`   ✅ 2026-12-21 dropped by the owner, a cosmetic change
│   ├─ 3.8 The decision record of the isolated parallel suite updated (`/record-decision`)   ✅ 2026-12-21 the record says the reset is on request; index and map regenerated
│   └─ 3.9 `--reset-db-schema` in the command and the full-run instructions   ✅ 2026-12-21 dropped by the owner, the flag is passed by hand when needed
├─ 4. Phase 3: the scenario report (custom reporter), moved here from improvement-277   ✅ 2026-12-22 page built, read and accepted by the owner, decision record written
│   ├─ 4.1 Test titles and step titles follow one pattern, tests without steps get steps   ✅ 2026-12-22 every test with several visible parts has named steps in plain sentences (specs 01 to 08 and the API specs 09 to 12); 12 API-only tests of one part have none; the last full run: 0 unnamed picture rows (were 44)
│   │   ├─ 4.1.1 The step title pattern written in playwright.md ("{what is done} — {what must be seen}", unique inside a test)   ✅ 2026-12-22 section "Step naming pattern" added
│   │   ├─ 4.1.2 Spec 02: tests without steps, repeated titles   ✅ 2026-12-21 named steps, 32 passed with spec 05, 2 skipped
│   │   ├─ 4.1.3 Specs 03, 04 and 05   ✅ 2026-12-22 batches A to C: 17, 19 and 34 passed (02 and 05 together)
│   │   ├─ 4.1.4 Specs 01 and 06   ✅ 2026-12-22 batch D, in the full run
│   │   └─ 4.1.5 Specs 08 to 12 (API tests, the actuator, the runner page)   ✅ 2026-12-22 steps where a test has several parts; spec 11 run with dev tools (4.5)
│   ├─ 4.2 Screenshot names read as captions   ✅ 2026-12-22 names renamed to read as captions; one picture per visible change; 999 pictures, 37 repeats left (were 52), most of them a screen that returns to an earlier look or the same action in a later step; notifications closed after their picture
│   ├─ 4.3 Which step a screenshot belongs to: how the reporter reads it   ✅ 2026-12-21 `TestStep.attachments` read in order by walking `result.steps`; the failure screenshot is not tied to a step and gets its own row
│   │   └─ 4.3.1 Pilot page for specs 02 and 05   ✅ 2026-12-21 two rounds, accepted by the owner
│   ├─ 4.4 The reporter, wiring, documents and the decision record   ✅ 2026-12-22 reporter, config and run.sh wiring, tabs and per-test native-report link, map card, README and playwright.md, decision record written
│   └─ 4.5 Proof of spec 11 on a stack with dev tools   ✅ 2026-12-22 `deploy-and-run.sh --dev-tools`, then `scripts/playwright.sh 11-api-flow-runner --ux`: 7 passed (6 tests and the setup), none skipped, 53 s
├─ 5. Phase 4: five tests close to the 60 s limit, moved here from improvement-277   ◐ 0 of 4  deferred by the owner 2026-12-21 until CI shows timeouts on these tests; investigated 2026-12-18
│   ├─ 5.1 CI slower than a run alone (1.24 to 1.55 times): measure with `docker stats` whether the Postgres of the integration tests keeps the full CPU weight; the order of the stages is not changed   ⬜
│   ├─ 5.2 Spec 05 line 456: prepare the advertisement through the REST API after checking that the edit flow does not depend on how it was created; line 369 keeps the form creation   ⬜
│   ├─ 5.3 Spec 05 lines 287 and 332: split into create and edit, administrator timeline, restore; the history prepared through the REST API   ⬜
│   └─ 5.4 Spec 04 line 1613: no rewrite planned, it follows 5.1   ⬜
├─ 6. Phase 5: logical analysis of the tests, down to their logical steps   ✅ 2026-12-21 researched, no refactoring executed
│   ├─ 6.1 The map: area, test, logical step (derived steps marked as derived)   ✅ 2026-12-21 98 tests, 455 steps, 266 distinct
│   ├─ 6.2 Logical repeats and steps rebuilt through the UI   ✅ 2026-12-21 20 findings, about 114 test-seconds (9%) saved if all recommended ones were taken
│   ├─ 6.3 Tests that mix unrelated claims   ✅ 2026-12-21 five tests, splitting costs seconds and conflicts with the extend-an-existing-test rule
│   └─ 6.4 Decisions per finding and the plan of batches   ✅ 2026-12-21 decision: not executed, the gain does not justify the effort
└─ 7. Closing the task (Operational notes, full suite, move to completed, BACKLOG row, archive, counters)   ✅ 2026-12-22 unit and integration tests 3265 passed, 0 failed, 0 skipped; the file moved, the row removed, the archive line written
```

## Execution plan

Each step is shown to the owner and approved before it runs; `git add` after each file change, never `git commit` unless asked. Runs go through `scripts/activity-monitor.sh` with `--ux` (`.claude/rules/scripts.md`); `.claude/rules/scripts.md`, `.claude/nav/flows.md` and `.claude/nav/context-loading.md` are read before the first run. Code comments are one line or none, no task number. A new bash file gets the 7-field header of `infra-doc-standards`. The executor of each step is named in its title; a step marked haiku is applied from the exact change written here.

Not built, by the owner's decision of 2026-12-21: a table of application paths per spec, area tags, a smoke tag, the replay of the git history, a data-only database reset. The first four can come back after the measurement of 3.1.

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

### 4.3 Pilot: a first scenario page (sonnet, reviewed 2026-12-21, approved)
Order of phase 3: the pilot first, then the owner looks at it, then titles and steps (4.1), captions (4.2), the finished reporter and its documents (4.4).
- New `playwright/scenario-reporter.js` (custom reporter, 7-field header): per test its title, status and duration; the status comes from `test.outcome()`, so a flaky test is marked and never shown as passed; steps and pictures come from the last attempt. One table row per top-level `test.step` (title, result, time) with the pictures taken in it, nested steps included; pictures outside any step, and a test without steps, get their own row; a click enlarges; plain HTML, CSS, small script, light and dark.
- Pictures are not copied (the owner: one file is enough): the HTML report already stores every attachment as `data/<sha1 of the content>.png`, the failure screenshot included; the reporter computes the same name and links to it. The attachment name is the caption. This naming is not a documented interface; a broken link is fixed when the owner reports it.
- The reporter methods catch and print their errors, because Playwright swallows them.
- Wiring: the page is `scenarios.html` inside the HTML report folder, so every existing copy step (run.sh, CI, dev-shell) and every ignore entry already covers it; `playwright.config.js` lists the reporter after `html`, which clears the folder before it writes; `run.sh` copies the reporter into `pw-runner` and into the `/lint` copy; headers of the changed files; the architecture map is regenerated.
- Check: `--lint`; then `scripts/playwright.sh 02-marketplace-authentication-flow 05-marketplace-advertisement-flow --ux` (spec 05 is there for the nested steps): the page is produced. The owner looks at it and reports what is wrong. `git add`, no commit. README and the decision record wait for 4.4.

### 4.3.2 Pilot, second round after the owner's look (sonnet, done 2026-12-21)
The owner's feedback: the page works; too many tests show "no test steps"; descriptions should read easier; groups, tests and steps are hard to tell apart; an enlarged picture should name its test and step and have previous and next buttons.
- `scenario-reporter.js`: three distinct levels (spec file with its totals, test as a collapsible card, numbered steps); failed and flaky tests open by themselves; a test title is shown as a headline (before the dash) and a list of checks (after it), the title in the code unchanged; the enlarged view shows test title, step, caption and "n of m", with previous and next buttons, arrow keys and Esc, over all pictures of that test.
- Specs 02 and 05: every test without a step gets `test.step` blocks; titles of new and existing steps are one plain sentence, action and expected result; no action or assertion changes, only the wrapping (and moving a variable out of a block where a later step needs it). The pattern goes to `playwright.md` (4.1.1) after the owner accepts it on the page.
- Check: `--lint`, one run of specs 02 and 05 with `--ux`. `git add`, no commit.

### 4.2.1 Screenshots of specs 02 and 05: repeated and misleading pictures, by cause (sonnet, done 2026-12-21)
Measured on the pilot page: 469 pictures, 54 byte-identical repeats inside a test. The owner: remove the cause, do not merge the pictures on the page.
- Several checks of one unchanged screen, a shot after each (card: categories, city, kind, card; view overlay: chips, city, kind, field order; minimal and administrator-fields views; timeline rows and rich text; wrong password submitted and not logged in): one shot after the last check, with the checked element scrolled into view first (`screenshot()` gets an optional element).
- A shot repeated right after the flow helper's own shot (`auth-submit-logged-in` followed by the spec's "returned" and "after relogin" shots): the extra one is removed.
- A shot of a state that looks like an earlier one by design (lightbox back on the picture, value collapsed again): removed.
- The same action done again in a later step (log in and log out several times): kept, each step shows its own pictures.
- Pictures that do not show their caption (checked element below the visible part, `signup-success` on an empty sign-in form): scrolled into view, moved or renamed.
- No assertion changes. Check: `--lint`, one run of specs 02 and 05 with `--ux`, the repeats counted again. `git add`, no commit.
- Done: 32 passed, 2 skipped; 486 pictures, repeats 34 (were 54), the rest are screens that return to an earlier look or the same action in a later step. Added by the owner: a shot for every visible change. Left: the large view shows an empty frame for the stubbed YouTube clip, and `lightbox-next` is taken before the next item is drawn (cause not verified). Seen in a picture, not investigated: after "Discard changes" on a new advertisement the description is empty but its counter still shows 33 / 2000.

### 4.3.3 Logic review of the page, full run 2026-12-21 (93 passed, 6 skipped), by step names and picture counts
- Sign-in rows stay unnamed (login in fixtures and before the first step); one `test.step` in the login flow would name them everywhere.
- Steps far too big: the create, edit and restore steps of spec 05 hold 11 to 23 pictures.
- Test name and content differ: spec 07 "user deletes advertisement" starts with create-discard and blank-title checks.
- Headlines that say nothing after the split at the dash: "user", "wrong password", "administrator".
- Without steps: specs 03 (5 tests), 04 (4), 06 (4), 08, 01 (1), setup, and the API specs 09, 10 (4), 12; step titles of specs 03, 04, 07 are developer language.
- In a few tests of specs 03 and 04 a step stands before the actions that lead to it (cause not verified).

### 4.3.4 Sign-in rows, headlines and row order (sonnet, done 2026-12-21: full run 93 passed, 6 skipped, no reporter warning; 44 preparation rows left, from actions of specs not yet cut into steps)
- Cause of the order (read in the reporter): a step without pictures has no place in time, so pictures taken before it are put after it. The reporter builds rows by walking `result.steps` in their order: a `test.step` is a row (also one inside a fixture or a hook step), pictures of anything else make a preparation row at that place, consecutive ones share it. An image of `result.attachments` not reached by the walk (the automatic failure screenshot) still gets a row. The reporter prints a warning when a test's page pictures differ from its image attachments.
- Sign-in: `runLoginFlow` (`_flows/auth.flow.js`, `test` imported from `@playwright/test`) wraps its work in `test.step` "Sign in as {role} — the site shows the account"; it gets its own row only where no step encloses it, elsewhere the enclosing step's title covers it. The `pageAs` fixture wraps its work in `test.step` "Open the site as {role}", so every card shows who acts, also when a saved sign-in is reused and no sign-in pictures exist.
- Titles renamed, the text after the dash unchanged: "user …" (spec 02) to "user switches the language …", "wrong password …" to "user enters a wrong password …", "administrator …" (spec 08) to "administrator walks through the main tabs …".
- The headers of the changed files are updated and the architecture map is regenerated. No assertion changes.
- Check: `--lint`, a full `e2e --full --ux` run, no reporter warning, row order and headlines read from the page. `git add`, no commit.

### 4.3.5 Readable scenarios for the other specs, closed notifications, remaining repeats (sonnet, done 2026-12-22: batches A to D, full run 93 passed, 6 skipped; 999 pictures, 37 repeats left (were 52), no unnamed rows (were 44), 12 API-only tests without steps)
Measured on the page of the full run 2026-12-21: 953 pictures, 52 repeats, 44 unnamed "Preparation and other actions" rows; notifications ("Advertisement saved", "User updated successfully") stay on screen over the next pictures (seen in pictures of specs 04 and 05).
- Per spec, the rules of 4.2.1 and 4.3.2: every part of a test in a named step (plain sentence, action and what is seen), every visible change one picture, an unchanged screen no second picture, the checked element scrolled into view.
- Notifications: a notification is asserted, shown on one picture, then closed (`dismissNotification`) before the next action, so it does not pile up under later pictures; no change to what is asserted.
- Names in plain human language, tests and steps alike: the actor codes (`userEn`, `adminEn`, `moderatorEn`, `userUk`, `maxEn`) become words ("English user", "administrator"), the checks after the dash and the step titles lose developer words (class and helper names, `og:type`, "regression guard"); a title that does not match the content is renamed (spec 07 "user deletes advertisement"). The example and the pattern line of "Test naming pattern" in `.claude/rules/playwright.md` are updated to match; references to old titles in docs and spec headers are searched and fixed.
- Batches, each with its own `--lint` and run of its specs, shown and approved one by one: (A) spec 03; (B) spec 04; (C) specs 02 and 05 (repeats and notifications only); (D) specs 06, 07, 01 and 08. API-only specs 09 to 12 get step titles only where a test has several parts.
- A last full `e2e --full --ux` run, the page read again. `git add`, no commit.

### 4.4.1 Scenario page and the native report side by side, map card, docs (sonnet, reviewed 2026-12-22, done 2026-12-22: `--lint` green, specs 12 and 01 6 passed, the page holds the tabs and one link per test; the link was not opened, as the owner asked)
- `playwright/scenario-reporter.js`: tabs at the top of the page, "Scenarios" (current) and "Playwright report" (`index.html`, same window); beside every test a link "Native report" to `index.html#?testId=<test id>` (errors and steps of that test; no promise of traces, which do not open from a file). The link format is not a documented interface and is tied to the pinned Playwright version; the header says so (and its Description and Outputs name the tabs and the link); the owner reports a broken link, the fallback is `#?q=<test title>`.
- `docs/architecture/page/module.js`: a card "Scenario report" beside "Playwright report", description "Last e2e run as scenarios: steps with their pictures, a link to the native report", href `../../playwright/pw-report/scenarios.html`; the map is regenerated.
- `playwright/README.md` ("After run:" list, as a markdown link) and `.claude/rules/playwright.md` (step 5 of the UI workflow) name `scenarios.html`.
- Check: `--lint`, one run of two spec files so the page is rewritten, map regeneration. `git add`, no commit.

### 3.6 Proof that the suite does not depend on the database state (haiku runs)
`scripts/playwright.sh e2e --full --ux --reset-db-schema`, then `scripts/playwright.sh e2e --full --ux` twice. About 11 min each, run in the background. Record per run the wall time and the numbers of passed, skipped and flaky tests. Expected: every test passed except the 6 skipped of spec 11 on the local stack, nothing flaky. If a run fails, stop and name the failing tests with their trace: that is a dependence on the database state, and the default of 3.5 is not kept until it is removed.

### 3.8 The decision record (main thread)
In `playwright/DECISIONS.md`, in the decision on the isolated parallel suite, the Consequences line "The database is still reset before a run (`run.sh`), but no test depends on it." becomes "`run.sh` resets the database only on request (`--reset-db-schema`); no test depends on it." with `**Changed:**` and a `History` line, through `/record-decision`, then `bash .claude/nav/scripts/generate-adr-index.sh`.

### 7 Closing the task (main thread, done 2026-12-22)
1. Test suites: `bash scripts/build-and-test.sh --unit --integration --sandbox` (Definition of Done; no Java file changed, the run proves the rest of the tree is untouched); the last full `e2e --full --ux` run (93 passed, 6 skipped) came before the tabs, the native-report link and the step rule, spec 11 ran alone (7 passed).
2. This file: Operational notes completed (review tokens of this session added, the three `### Coverage` lines of the reviews copied from their reports, script runs of the last steps), nodes 7 and the status line marked done with the date, links of the file corrected for the new folder, then the file moved with `git mv` to `backlog/completed/tasks/`.
3. `backlog/BACKLOG.md`: the row of this task removed. `backlog/completed/BACKLOG-ARCHIVE.md`: one line `✅ Done (2026-12-22): ...` at the end, naming the real parts (several specs per run, reset on request, the scenario reporter, plain step and test titles, closed notifications, tabs and card in the architecture map, the step naming rule, the decision record).
4. ADR `Applied`: the playwright record of the isolated suite 4 to 5 and the taxon record of `adrs_referenced` 1 to 2 (the new record of the reporter was created here and is not counted); `.claude/nav/adr-index.md` regenerated.
5. `.claude/commands/README.md`: Uses and Failed of `/record-decision` 42 to 44 (failed 0), `/review-plan` 13 to 24 (0), `/deep-research` 2 to 4 (failed 0 to 1); the note of `/review-plan` merged only if it teaches something new.
6. Architecture map regenerated (it lists the backlog and the command counts), staged. Then `git status --short` and `git diff --cached --stat` read before any commit; the commit only when the owner says so.

### Side findings (outside the phases, not decided)
- The large view of the scenario page shows an empty frame for the stubbed YouTube clip; `lightbox-next` is taken before the next item is drawn (cause not verified).
- After "Discard changes" on a new advertisement the description is empty but its counter shows 33 / 2000 (seen in a picture, possibly an application bug, not investigated).
- `--ux` costs about 141 s (11%) of a full run: 941 screenshots (measured by the logical analysis of 2026-12-21).
- `.claude/rules/playwright.md` says spec 06 takes about 2 min to seed; the logical analysis found its 214 s are UI round trips, not seeding, so that sentence is probably stale.
- Spec 11 is skipped on the local stack (6 tests, no dev tools); only the CI stack runs it.
- The e2e application starts with the REST write limit and the registration limit raised to 100000 (`scripts/deploy-and-run/run.sh`), so no e2e test meets the real per-account write budget; the 429 tests of spec 02 cover the sign-in limits only.
- Of the 40 to 60 s fixed cost of a run, 27 to 36 s are the reset and the restart and about 5 s are docker calls (a `docker exec` 0.12 s, a `docker cp` 0.07 s, 31 files copied one by one); the remaining 5 to 20 s (start of `npx playwright`, copy of the report, the application log) are not broken down.
- `playwright/pw-report/` holds 64 MB on disk against 800 KB in the container after the last run; the copy merges into the folder; not examined.

### Where it stopped (2026-12-22)
- Done: phases 1, 2 and 5 (closed); phase 3 built and accepted by the owner: the full run `e2e --full --ux` 93 passed, 6 skipped, 13 min; the page `playwright/pw-report/scenarios.html` with tabs, a native-report link per test and a card in the architecture map.
- Committed: phase 2 (9bdc581d). Staged, not committed: all of phase 3 (32 files).
- Open: node 7 (closing the task). Spec 11 was run on a dev-tools stack: 7 passed (4.5); the app now runs with dev tools, the next e2e run skips nothing of spec 11. Side findings below are not decided: `lightbox-next` is shot before the next item is drawn, the counter 33 / 2000 after "Discard changes" on a new advertisement, the scenario page not yet seen in a CI run. Phase 4 is deferred until CI shows timeouts on its tests.

## Related

- [improvement-277](improvement-277-e2e-test-ids-and-test-code-refactoring.md): done; its step 4 already covered part of the test code.
- [improvement-198](improvement-198-playwright-test-isolation-and-parallel-workers.md): the isolation and parallel workers this task builds on.
- [improvement-028](../../tasks/improvement-028-minimal-ci-pipeline.md): proposes a fast smoke run on a pull request and the full run nightly.
- `docs/best-practices.md`, section "Playwright / End-to-End Testing".
- `.claude/rules/playwright.md`, "Helper organization rules".
- The decision records of the playwright module (find them through `.claude/nav/adr-index.md`): the isolated parallel suite and the lint ratchet.

## Operational notes
- token_cost_review: 1438688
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
- adrs_referenced: ADR-005 (playwright), ADR-006 (playwright), ADR-007 (taxon-spring-boot-starter)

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
- screenshots, steps and readable names of specs 06, 07, 01, 08 and step titles of 09 to 12 (batch D) | subagent_type=general-purpose (model sonnet) | tokens=205870 | tool_uses=35 | duration_s=798 | mode=foreground | batch=solo
- review of the plan of the tabs, the native-report link and the map card | subagent_type=plan-approval-reviewer | tokens=108571 | tool_uses=20 | duration_s=98 | mode=foreground | batch=solo
- review of the plan of the step naming rule | subagent_type=plan-approval-reviewer | tokens=94114 | tool_uses=19 | duration_s=77 | mode=foreground | batch=solo
- review of the draft of the decision record of the scenario reporter | subagent_type=plan-approval-reviewer | tokens=118152 | tool_uses=18 | duration_s=96 | mode=foreground | batch=solo
- header audit of the changed playwright files for the documentation sync | subagent_type=general-purpose (model haiku) | tokens=195294 | tool_uses=27 | duration_s=n/a | mode=background | batch=solo
- review of the correction plan of the documentation sync | subagent_type=plan-approval-reviewer | tokens=126411 | tool_uses=28 | duration_s=112 | mode=foreground | batch=solo
- JSDoc of the exported flow functions for the documentation sync | subagent_type=general-purpose (model sonnet) | tokens=95768 | tool_uses=15 | duration_s=129 | mode=background | batch=solo
- tabs, native-report link, map card and docs of the scenario page | subagent_type=general-purpose (model sonnet) | tokens=84549 | tool_uses=12 | duration_s=413 | mode=foreground | batch=solo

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
- scripts/playwright.sh e2e --full --ux (after batches A to D) | duration_s=811 | mode=background | result=pass
- scripts/playwright.sh 12-actuator 01-marketplace-empty-flow --ux (page with tabs) | duration_s=32 | mode=foreground | result=pass
- scripts/deploy-and-run.sh --dev-tools | duration_s=60 | mode=background | result=pass
- scripts/playwright.sh 11-api-flow-runner --ux | duration_s=65 | mode=foreground | result=pass
- scripts/build-and-test.sh --unit --integration --sandbox | duration_s=705 | mode=background | result=pass

### Commands used
- /deep-research | uses=2 | failed=1 | note=the first run was stopped by an API rate limit and resumed from its saved files
- /record-decision | uses=2 | failed=0 | note=changed the isolated-suite record; wrote the record of the scenario reporter
- /sync-docs | uses=1 | failed=0 | note=ran after the task was closed; found stale test names, a stale serial-mode claim, seven stale spec and flow headers and a stale command file, all corrected
- /review-plan | uses=12 | failed=0 | note=each run found real gaps: lost claims in a merge plan, gaps in the selective-run plans, unquoted paths and missed docs in 3.2, a missed k8s README and verification that could pass with the old code in 3.5, a missing trade-off in the decision record of 3.8

### Coverage
- review | scope=e2e spec 03 steps 1 and 2 (test removals and merges, logic-loss comparison) | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=4 | rejected=0 | corrected=0 | level=n/a
- review | scope=task 279 node 3 rewrite and the four-step plan for selective e2e runs | in_scope=6 | covered=5 | not_covered=1 | not_covered_list=hooks of .claude/settings.json | confirmed=10 | rejected=0 | corrected=0 | level=n/a
- review | scope=task 279 node 3 steps 3.5-3.7 (the reset flags, a proof run, skipping the database reset by default for selective e2e runs) | in_scope=6 | covered=5 | not_covered=1 | not_covered_list=hooks of .claude/settings.json | confirmed=5 | rejected=0 | corrected=0 | level=n/a
- review | scope=several specs in one e2e run (step 3.2) | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=4 | rejected=1 | corrected=4 | level=n/a
- review | scope=task 279 step 3.5, database reset only on request | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=5 | rejected=0 | corrected=5 | level=n/a
- review | scope=task 279 step 3.8, decision record on the database reset on request | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=3 | rejected=0 | corrected=3 | level=n/a
- review | scope=scenarios page tabs, per-test native-report link, architecture-map card, docs | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=4 | rejected=0 | corrected=4 | level=n/a
- review | scope=step naming pattern in playwright rules file | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=2 | rejected=0 | corrected=2 | level=n/a
- review | scope=decision record of the scenario reporter | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=4 | rejected=0 | corrected=4 | level=n/a
- sync-docs | scope=task improvement-279 (four commits, 50 files) | in_scope=50 | covered=47 | not_covered=3 | not_covered_list=body of playwright/run.sh beyond its header (the lint and shot paths not traced); step and count claims in the headers of specs 03 to 06 (checked by test title only); @returns of the locator functions | confirmed=n/a | rejected=n/a | corrected=15 | level=n/a
