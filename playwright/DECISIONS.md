# Architecture & Technical Decisions — playwright

---

## ADR-006: Scenario report — a custom reporter beside the HTML report, pictures linked from its files
**Status:** Accepted
**Applied:** 1

**Context:** The Playwright HTML report lists a run by test and puts every screenshot in a flat list, so a reader cannot see which step a picture belongs to or what changes from one picture to the next.

**Decision:** A custom reporter (`playwright/scenario-reporter.js`) writes `scenarios.html` into the HTML report folder from the results of the same run, as a second view next to the HTML report.
- Rows are built by walking `result.steps` in order, so a picture lands in the step it was taken in; pictures outside any step, and the automatic failure screenshot, go into "Preparation and other actions" rows. A test's status comes from `test.outcome()`, so a flaky test is never shown as passed.
- Pictures are never copied: the page links to the files the HTML reporter already stores as `data/<sha1 of the content>.<ext>`. This file naming is not a documented interface of Playwright and is tied to the pinned version; a broken link is fixed when it is reported. The same holds for the per-test link `index.html#?testId=<id>` to the native report.
- A step has none, one or several pictures, taken at chosen places by `screenshot()` and only in a run with `--ux` (see ADR-003); no automatic picture per step.
- The naming of tests and steps and the picture rules are in `.claude/rules/playwright.md`.

**Consequences:**
- The HTML report stays: the traces and the error details are only there, and the page links to it.
- The reporter methods catch and print their own errors, because Playwright swallows them.
- A repeated picture is removed at its cause (a second shot of an unchanged screen), never merged on the page.

**Rejected alternatives:**
- An automatic screenshot at the end of every top-level step: a test with several accounts has no single page to capture, and the run gets more files and time.
- Copying the pictures next to the page: a second copy of every file that can drift from the report.
- Merging identical pictures on the page: hides the repeat instead of fixing the test that made it.

---

## ADR-005: Isolated parallel e2e suite — setup project, own data per test, per-worker accounts with saved sessions
**Status:** Accepted
**Changed:** 2026-12-21
**Verified:** 2026-12-17

**Applied:** 5

**Context:** The suite ran one worker, in file order, over one shared database: each spec used the
accounts, categories and cities the previous one left behind. A failed test could not be retried,
one spec could not run alone, nothing ran side by side, and the full run took 15.9 minutes. The
config comment blamed Vaadin; the real causes were shared database rows and shared test accounts.

**Decision:** Keep one shared database and make every test own its data.
- A `setup` project (`e2e/global.setup.js`) waits once for the rendered home page of a freshly started application, then logs in the administrator the application created at its start and checks its privileged settings; the setup project is never retried, so a failing first start of the application shows; the `e2e` project depends on it and runs fully parallel with one retry.
- Every test creates what it needs with unique names (`unique`, `createUser`, REST seeding through
  `_flows/seed.flow.js`) and checks only its own data: list, grid, timeline and count checks filter
  on the test's own title, e-mail or actor first.
- Fixtures live in `e2e/_fixtures.js`: one account per worker and role with a saved login session
  (`pageAs`, state kept in the container's output folder), a fresh account for any test that changes
  its own actor (locale, page sizes, profile, logout, deletion).
- The worker count is `PW_WORKERS` in the repo-root `.env`; more than 2 workers did not shorten the run
  on a 4-core machine (measured: 14.1 min on 1 worker, 10.5 on 2, 10.4 on 3, about 10.5 on 4).
- A test that passes only on its retry fails the run (`failOnFlakyTests`): the retry tells a flaky test from a failing one and never
  turns a failure green; each flaky case is explained from its trace and the server log of the run.

**Consequences:**
- Any spec, any single test and the whole suite run in any order and in parallel; a spec passes when
  run twice in a row on the same database (`--repeat-each 2`). The full run takes about 10.4 minutes.
- `run.sh` resets the database only on request (`--reset-db-schema`); no test depends on it. A run without it skips the reset and the application restart, and data accumulates, so tests get slower (sum of test times 1223, 1317, 1362 s over three runs in a row).
- Some checks became narrower: "exactly 4 profiles in the whole catalog" is "the test's own 4".
- Heavy tests set their own timeout.

**Rejected alternatives:**
- A database and app copy per worker: strongest isolation, but a second full stack per worker and
  changes to the deploy, run and CI scripts.
- Keep the order and only add retries: a retry would start on the data its failed attempt left behind.
- Reset the database before every spec: needs an app restart around each reset (the login limiter and
  caches survive a truncate) and still runs one file at a time.
- One shared account for every worker: tests change their own account, and parallel tests would wait on
  one Vaadin session.

**History:**
- 2026-11-23: was a setup project that signed up the first administrator on an empty database; now it logs in the administrator the application creates at its start, after waiting for the rendered home page; reason: registration never promotes anyone, and a freshly started application answers its first pages slowly.
- 2026-12-13: was a lint limit that counted every raw locator call; now a selector used in several places lives in one named function and the limit counts the raw locators left that way; reason: repeated selectors were collected into functions, so the count shows what stays raw and the limit was lowered to it.
- 2026-12-15: was a setup project retried once like every other test; now it is never retried; reason: a first attempt that failed at application start passed on the retry and the run stayed green, so the failure stayed unseen.
- 2026-12-15: was a bullet restating the locator order and the lint limit; now removed, ADR-001 holds them; reason: a rule lives in one record.
- 2026-12-17: was one retry of every test, with a pass on the retry counted as a green run; now a pass only on the retry fails the run; reason: the sign-in failures of two flaky tests were caused by a stale session id and stayed hidden behind green runs, and every flaky case now leaves a trace and a server log.
- 2026-12-21: was a database reset before every run that held data; now a reset only on request; reason: no test depends on the database state (three full runs passed, two of them on accumulated data), and skipping the reset and the restart shortens a short run.

---

## ADR-004: ESLint via eslint-plugin-playwright, delegated to pw-runner not ci-runner
**Status:** Accepted

**Applied:** 2

**Context:** `playwright/e2e` had no static-analysis gate at all — nothing catches an un-awaited
Playwright API call (a real, silent test-failure mode: the test continues past an action that
never actually happened, producing hard-to-diagnose flakiness instead of a hard failure at the
mistake itself).

**Decision:** Add `eslint-plugin-playwright` (not a generic floating-promise rule) — its
`playwright/missing-playwright-await` rule is purpose-built for this exact API surface. Wired as a
new `--lint` mode on `playwright/run.sh` (this script-group's single entry point), not a new
sibling script — reuses `run.sh`'s own `pw-runner` container/lifecycle instead of a second Docker
orchestration path. `scripts/ci/dagu/ci.yaml`'s new `lint` stage calls `playwright/run.sh --lint`
directly rather than installing Node.js into the `ci-runner` image itself — `pw-runner` already
owns the Node/npm runtime this suite needs, the same delegation shape the existing `e2e` stage
already uses.

**Rejected alternatives:**
- `@typescript-eslint/no-floating-promises` — requires TypeScript type information; this suite is
  plain JS.
- Installing Node.js/ESLint directly inside `ci-runner` — would duplicate a runtime `pw-runner`
  already provides and couples an unrelated image to Node.js version churn.

---

## ADR-001: data-testid convention for elements the tests find without a role
**Status:** Accepted

**Changed:** 2026-12-15

**Verified:** 2026-12-17

**Applied:** 3

**Context:** Vaadin's Shadow DOM makes CSS-class selectors fragile and theme-dependent.
A CSS class is styling, not a contract: renaming one breaks tests that never cared about
styling. Playwright's own locator order is role and accessible name, then label or visible
text, then a test id, with CSS and XPath last.

**Decision:** Elements are found in this order: role and accessible name; label or visible
text; a test id; a raw selector only where none of these fits.
- Accessibility first: before a test id is added, the element is checked for a role it
  should have. A missing or misleading role or accessible name is fixed in the application
  (a close button named after its overlay, a `role="alert"` shared by a notification and a
  field error), never hidden behind a test id.
- A test id is allowed on two kinds of element: a structural, non-interactive element with
  no role or name (container, feed row, gallery item, pagination count), and a form field
  whose inner control sits behind a Shadow DOM (every `Ui*` field and the combo boxes and
  selects built beside them). Any other interactive element is found by role and name.
  Narrowing a locator by chaining or `filter` is tried before a new id.
- Naming: the `Ui*` field components keep the `I18nKey` name converted to kebab-case
  (`SIGNUP_EMAIL_LABEL` becomes `"signup-email-label"`); every other element, fields
  included, uses `<area>-<element>` in kebab case, never an `I18nKey` and never derived
  from user data.
- Setting: only through `Component.setTestId`, at the moment the component is created; a
  `Ui*` field sets it in its constructor, never in `init()`. A hand-written
  `setAttribute("data-testid", …)` or a local constant for the attribute name is not used.
- A raw selector that stays is only one where an id adds nothing; a selector used in several places lives in one named function; the raw selectors left are counted by the lint ratchet (`PW_LINT_MAX_WARNINGS` in `.env`), which fails when the count grows and is lowered whenever raw locators are replaced, and none is hidden from it.

**Consequences:**
- Playwright selects via `page.getByTestId('signup-email-label').getByRole('textbox')` for a
  `Ui*` text field — the control sits behind a Shadow DOM and is reached through its role; a
  password input has no role and is found by its label — and via
  `page.getByTestId('<area>-<element>')` for a structural element.
- The existing hand-set ids move to `setTestId`; the Java tests that read the
  `data-testid` attribute keep working because the attribute is the same.
- The raw-selector count of the lint falls with each migrated family and its limit is only
  lowered, never raised.

**Rejected alternatives:**
- Wrapping raw selectors in functions only: the count falls, the CSS class stays the
  contract.
- A test id on every element, no raw selector left: ids added for their own sake, and a
  test id can hide an element with a missing role.
- `setId` (an `#id` selector): an id must be unique on the page, rows and cards repeat.

**History:**
- 2026-12-14: was a convention for the `Ui*` form fields only, set by hand on their root
  element; now covers every element found without a role, with the order of preference,
  the naming scheme and `Component.setTestId`; reason: a CSS class is styling, not a
  contract.
- 2026-12-15: was a record that left the named function and the limit variable to the suite record; now it holds both; reason: the locator rules live in one record.

---

## ADR-002: No waitForTimeout — wait on a visible control or a Vaadin state attribute
**Status:** Accepted
**Changed:** 2026-12-16
**Verified:** 2026-12-23
**Applied:** 2

**Context:** Fixed timeouts are fragile — too short causes flaky tests, too long wastes time.
Vaadin sets DOM attributes (`[opened]`, `[opening]`) to signal animation state.

**Decision:** Never use `page.waitForTimeout()`. Always wait on a deterministic DOM condition.

**Consequences:**

Pattern for a Vaadin dialog:
```js
const cancel = page.getByRole('dialog', { name: /<title>/ }).getByRole('button', { name: /cancel/i });
await expect(cancel).toBeVisible();
await screenshot(page, 'some-dialog');
```

The dialog is found by role and title (`alertdialog` for the logout dialog, which has no title).
The container of a Vaadin dialog (the confirm dialog) has no box and is never visible, so a visible button inside it
is the signal that the dialog is open; the same button turning hidden is the signal that it is
closed. The media viewer is a native dialog with a box and is checked on the dialog itself. The screenshot helper takes every screenshot with `animations: 'disabled'`, so the opening
animation of a dialog never shows in a screenshot.

No `page.waitForTimeout()` call is left in `e2e/` (verified 2026-12-16).

**History:**
- 2026-12-16: was a wait on vaadin-confirm-dialog-overlay[opened]:not([opening]) before the screenshot; now the dialog is found by role and title, the wait is on a visible button in it and the screenshot helper disables animations; reason: the dialog container has no box, so the old selector no longer identifies the open dialog and a screenshot must not depend on a Vaadin attribute

---

## ADR-003: --ux flag controls screenshots
**Status:** Accepted

**Applied:** 1

**Context:** Screenshots slow CI runs and add noise to reports when not needed for UX analysis.

**Decision:** Named screenshots are taken and attached to the HTML report only when `--ux` is
passed to `run.sh`. Without `--ux`, `screenshot()` calls are no-ops.

**Consequences:**
- `run.sh` sets `PW_SCREENSHOTS=1` when `--ux` is present.
- `e2e/_helpers.js` `screenshot()` guards on `process.env.PW_SCREENSHOTS`.
- Screenshots are attached to the HTML report via `test.info().attach()`.
- Always pass `--ux` when running tests for UX analysis or debugging.
