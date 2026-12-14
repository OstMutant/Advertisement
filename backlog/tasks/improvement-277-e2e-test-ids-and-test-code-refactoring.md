# improvement-277: E2E tests: test ids for elements without a role, and a refactoring of the test code

**Type:** improvement — a convention decision first, then migration in batches and a refactoring of the test code, no change of behaviour.
**Module:** `playwright/e2e/` (specs, `_flows/`, `_helpers.js`), `playwright/playwright.config.js` and a new reporter file (the scenario report of step 5), `marketplace-app` (the classes that set the CSS classes the tests find elements by: `AuditActivityRowRenderer`, `PaginationBar`, `AbstractTaxonManagementView`, `AttachmentThumbnail`, `UserGridConfigurator`, `BaseOverlay`, `LocaleTranslationForm`, `QuillEditor`), `.env` (`PW_LINT_MAX_WARNINGS`).
**Priority:** high — placed at the top of the open list by the owner.
**When:** after the function phases of [improvement-274](improvement-274-minor-review-fixes-mcp-challenge-taxon-locale-catalog-promotion-lint-count.md) (they leave one place per repeated selector, so a migration changes one function and no spec); the convention decision can start earlier.

## Current state

Checked on 2026-12-13:

1. **Raw CSS in the tests.** Before the work of improvement-274 the e2e files held 887 literal `.locator('…')` calls over 288 distinct selectors; the lint reports the raw ones as warnings against the limit `PW_LINT_MAX_WARNINGS` (870; 714 after phase 2 of improvement-274). The biggest families: `.entity-activity-*` (148 calls), the notification card and container (43), `.attachment-gallery__item` (28), the pagination count (22), the overlay containers `.base-overlay.overlay--visible` (16) and the taxon rows and locale blocks (`.taxon-row-name`, `.taxon-locale-content`), `.user-grid-name`.
2. **The convention today.** `.claude/rules/playwright.md`: role, label and visible text first, `getByTestId` for `Ui*` form fields, raw CSS for an element with no role or name (containers, cards, feed rows). The decision on `data-testid` covers only the `Ui*` form fields: the id is the `I18nKey` name in kebab case, set in the constructor. The lint ratchet counts what stays raw.
3. **A precedent outside that decision.** `DATA_TESTID` is a constant in five application classes (for example the promotion badge of `ProviderProfileCardView`, found in the tests by `getByTestId('provider-profile-promotion-badge')`), and the tests call `getByTestId` 72 times; no record extends the form field convention to these elements.
4. **A library creates one of the elements.** `.ql-editor` is made by Quill, not by application code, so its id goes on the wrapper `QuillEditor`; the notification card has `role="alert"`, but so has a field error message, so a role locator is not neutral there.
5. **The test code itself, seen on 2026-12-13:**
   - `03-marketplace-promotion-flow.spec.js` keeps its own `createCategory`, `createCity`, `openCityEdit` and row helpers next to `runCreateCategoryFlow` and `runCreateCityFlow` of the flow files: two ways to create the same entry.
   - `07-marketplace-delete-flow.spec.js` builds the Timeline rows in its own `rowsOf`, which `timeline.flow.js` also builds.
   - One long test is kept alive with `test.setTimeout` instead of being split, and the first attempt of the setup test fails now and then and is hidden by the retry (entries 27 and 47 of [improvement-133](improvement-133-deferred-oversized-review-findings.md)).
   - The `Input:` and `Uses:` lines of the file headers are written by hand and had drifted (fixed once in improvement-274).

## Why change

A CSS class is styling, not a contract: renaming one breaks tests that never cared about styling. The lint count falls when a selector is wrapped in a function, but the raw selector is still there. The official Playwright guidance and the project's own best practices put test ids after roles and before CSS for exactly the elements that have no role. The test code has grown two ways of doing the same thing in places, which costs every later change.

## Expected benefit

Elements without a role are found by an explicit test id that the application owns; the raw selectors that remain are the few that are allowed on purpose, and `PW_LINT_MAX_WARNINGS` can fall to that number; one way to create and read each entry in the tests; shorter, single-purpose tests.

## Approach

1. **Decision first.** A record that extends the form field convention to other elements: where a test id is allowed (an element with no role or name that a test must find), the naming scheme (`<area>-<element>` in kebab case, never an `I18nKey`, never derived from user data), where it is set (one small helper or constant in `marketplace-app`, not a string per class), and that the existing `DATA_TESTID` uses follow it. `/record-decision` after the worthiness gate; `.claude/rules/playwright.md` and the lint decision updated in the same change.
2. **Migration in batches by family** (activity, pagination, taxon rows, gallery, overlays, user grid, the Quill wrapper): the Java side sets the ids, the one function of the family in the test code switches to `getByTestId`, the lint count falls; each batch ends with the unit tests, the lint and the e2e specs that use the family. Never one commit that changes the application and every spec at once.
3. **Roles where a role exists**, each checked in the application first. The restore button of the activity list, the show-phone button and the provider kind radios are done (improvement-274). The close icon is not a role candidate yet: the accessible name of a close button is the label of its overlay (`Home` for the settings and keys overlays, `Users` for the account view, `Cancel` for the forms), so a screen reader announces a close action under a name that says something else, and a form also holds a real Cancel button. For the owner to decide: give the close buttons their own name (a change to the application and to the tests that find them), or keep them found by their icon.
4. **Refactoring of the test code,** no change of what is checked: one way to create an entry (the flow functions; the local copies in `03` go), one place for the Timeline rows, long tests split by what they prove, the setup test made reliable without the retry hiding it, spec-specific helpers local and shared ones in the flow files as `.claude/rules/playwright.md` already requires; decide whether the hand-written `Input:` lines of the headers stay.
5. **Scenario report, a separate phase (added 2026-12-13 at the owner's request).** A second view of a run next to the Playwright HTML report: per test its title and under it a table of the logical steps (`test.step`) with the result, the time and the screenshot of each step; a click on a screenshot enlarges it. Parts:
   - **Decision first:** a step without a screenshot is a row without a picture today, because `screenshot()` in `_helpers.js` attaches to the test at chosen places only. Options: (A) with `--ux` every top-level step ends with an automatic screenshot, so every row has a picture (more files and time per run); (B) keep the chosen places and tie each screenshot to its step, rows without one stay text only; (C) A for top-level steps and B inside them. The choice is the decision record's.
   - **Tie the screenshot to its step:** `screenshot()` records the name of the step it runs in, so the report can place it.
   - **A custom Playwright reporter** (one JS file, `onTestEnd` and `onEnd`) that writes the scenario page from the results: test title, steps with status and duration, the screenshots as files; the page is plain HTML, CSS and a small script with an enlarge-on-click viewer, no library, light and dark theme.
   - **Wiring:** the reporter is added to `reporter` in `playwright/playwright.config.js` beside `list` and `html`; `playwright/run.sh` copies the page next to `pw-report/`; `playwright/README.md` and `.claude/rules/playwright.md` name it.
   - Checks: a run with `--ux` produces the page; a failed step is marked; a test with no screenshots still renders.
6. **End.** `PW_LINT_MAX_WARNINGS` lowered to the new count (never raised), the rule `allowed` option not used to hide selectors, the decision record of the lint ratchet updated in place.
7. **Options to weigh in step 1:** (A) keep wrapping raw selectors in functions only (no change of the application, the raw selectors stay, the count falls but is not zero); (B) test ids as above; (C) B for elements without a role and the rule `allowed` list for the few selectors where an id is pointless. B or C is the intent; the choice is the decision record's.

## Related

- [improvement-274](improvement-274-minor-review-fixes-mcp-challenge-taxon-locale-catalog-promotion-lint-count.md) — phases 2 to 7 wrap the raw selectors in functions (the interim step) and lower the limit; this task replaces what the functions hold.
- [improvement-133](improvement-133-deferred-oversized-review-findings.md) — entries 27 (a test kept alive by `test.setTimeout`) and 47 (the retry hides a failing first attempt of the setup test).
- `docs/best-practices.md`, section "Playwright / End-to-End Testing" — locator priority, page objects and flow helpers, DAMP over strict DRY in tests.
- `.claude/rules/playwright.md`, "Vaadin-specific notes" and "Helper organization rules".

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
