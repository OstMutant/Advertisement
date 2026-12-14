# improvement-277: E2E tests: test ids for elements without a role, and a refactoring of the test code

**Type:** improvement — a convention decision first, then migration in batches and a refactoring of the test code, no change of behaviour.
**Module:** `playwright/e2e/` (specs, `_flows/`, `_helpers.js`), `playwright/playwright.config.js` and a new reporter file (the scenario report of step 5), `marketplace-app` (the classes that set the CSS classes the tests find elements by: `AuditActivityRowRenderer`, `PaginationBar`, `AbstractTaxonManagementView`, `AttachmentThumbnail`, `UserGridConfigurator`, `BaseOverlay`, `LocaleTranslationForm`, `QuillEditor`), `.env` (`PW_LINT_MAX_WARNINGS`).
**Priority:** high — placed at the top of the open list by the owner.
**When:** after the function phases of [improvement-274](improvement-274-minor-review-fixes-mcp-challenge-taxon-locale-catalog-promotion-lint-count.md) (they leave one place per repeated selector, so a migration changes one function and no spec); the convention decision can start earlier.

## Current state

Checked on 2026-12-13:

1. **Raw CSS in the tests.** Before the work of improvement-274 the e2e files held 887 literal `.locator('…')` calls over 288 distinct selectors; the lint reports the raw ones as warnings against the limit `PW_LINT_MAX_WARNINGS` (870 at the start; 555 on 2026-12-14). The biggest families: `.entity-activity-*` (148 calls), the notification card and container (43), `.attachment-gallery__item` (28), the pagination count (22), the overlay containers `.base-overlay.overlay--visible` (16) and the taxon rows and locale blocks (`.taxon-row-name`, `.taxon-locale-content`), `.user-grid-name`.
2. **The convention today.** `.claude/rules/playwright.md`: role, label and visible text first, `getByTestId` for `Ui*` form fields, raw CSS for an element with no role or name (containers, cards, feed rows). The decision on `data-testid` covers only the `Ui*` form fields: the id is the `I18nKey` name in kebab case, set in the constructor. The lint ratchet counts what stays raw.
3. **A precedent outside that decision.** `DATA_TESTID` is a constant in five application classes (for example the promotion badge of `ProviderProfileCardView`, found in the tests by `getByTestId('provider-profile-promotion-badge')`), and the tests call `getByTestId` 72 times; no record extends the form field convention to these elements.
4. **A library creates one of the elements.** `.ql-editor` is made by Quill, not by application code, so its id goes on the wrapper `QuillEditor`; the notification card has `role="alert"`, but so has a field error message, so a role locator is not neutral there.
5. **The test code itself, seen on 2026-12-13:**
   - `03-marketplace-promotion-flow.spec.js` keeps its own `createCategory`, `createCity`, `openCityEdit` and row helpers next to `runCreateCategoryFlow` and `runCreateCityFlow` of the flow files: two ways to create the same entry.
   - `07-marketplace-delete-flow.spec.js` builds the Timeline rows in its own `rowsOf`, which `timeline.flow.js` also builds.
   - One long test is kept alive with `test.setTimeout` instead of being split, and the first attempt of the setup test fails now and then and is hidden by the retry (entries 27 and 47 of [improvement-133](improvement-133-deferred-oversized-review-findings.md)).
   - The `Input:` and `Uses:` lines of the file headers are written by hand and had drifted (fixed once in improvement-274).

6. **Verified on 2026-12-14:**
   - Vaadin 25.3.5 has `Component.setTestId(String)` and `getTestId()`, which write the `data-testid` attribute (read from the bytecode of flow-server 25.1.5 to 25.3.7); the existing Java tests read the same attribute with `getElement().getAttribute("data-testid")`, so they keep working.
   - Every test id in the application (over 30 places in 10 classes) is set by hand with `getElement().setAttribute("data-testid", …)`: the five `Ui*` fields in their constructors, five other classes through a local `DATA_TESTID` constant or a literal. All of them move to `setTestId`.
   - The lint already uses `eslint-plugin-playwright` and its `no-raw-locators` rule (`playwright/eslint.config.js`); no new library is needed.
   - The decision on `data-testid` is ADR-001 of `playwright/DECISIONS.md`; it covers only the `Ui*` form fields, so the extension edits that record in place (`Changed` and `History`), not a new record.
   - `setTestId` writes the same host attribute the hand-set calls write, so it is expected to behave as they do on a shadow-DOM component; the end-to-end proof is the batch that moves the existing field ids.

## Why change

A CSS class is styling, not a contract: renaming one breaks tests that never cared about styling. The lint count falls when a selector is wrapped in a function, but the raw selector is still there. The official Playwright guidance and the project's own best practices put test ids after roles and before CSS for exactly the elements that have no role. The test code has grown two ways of doing the same thing in places, which costs every later change.

## Expected benefit

Elements without a role are found by an explicit test id that the application owns; the raw selectors that remain are the few that are allowed on purpose, and `PW_LINT_MAX_WARNINGS` can fall to that number; one way to create and read each entry in the tests; shorter, single-purpose tests.

## Approach

1. **Decision first.** Direction agreed with the owner on 2026-12-14: option C of step 7, in this order of preference: role and accessible name, then label or visible text, then a test id, then a short allowed list of raw selectors. Content of the record, written as an in-place change of ADR-001 of `playwright/DECISIONS.md` (`Changed` and `History`):
   - Accessibility first: for each raw selector check whether the element has a role that is merely not named well. A test id never hides an accessibility defect (the close buttons whose accessible name is the label of their overlay, the `role="alert"` shared by a notification card and a field error are fixed or told apart in the application, not worked around).
   - A test id only for a structural, non-interactive element with no role (container, feed row, gallery item, pagination count); interactive elements are found by role and name. Narrowing by chaining and `filter` is tried before a new id.
   - Naming: `<area>-<element>` in kebab case, never an `I18nKey` for these elements and never derived from user data; the `Ui*` fields keep the `I18nKey` name.
   - Setting: only through `Component.setTestId`; the hand-written `setAttribute("data-testid", …)` and the local `DATA_TESTID` constants go.
   - `.claude/rules/playwright.md` and the lint decision updated in the same change; `/record-decision` after the worthiness gate.
2. **Migration in batches by family** (activity, pagination, taxon rows, gallery, overlays, user grid, the Quill wrapper); the batch that moves the existing hand-set field ids proves that `setTestId` lands on the intended node of a shadow-DOM component (see Current state, item 6): the Java side sets the ids with `setTestId`, the one function of the family in the test code switches to `getByTestId`, the lint count falls; each batch ends with the unit tests, the lint and the e2e specs that use the family. Never one commit that changes the application and every spec at once.
3. **Roles where a role exists**, each checked in the application first. The restore button of the activity list, the show-phone button and the provider kind radios are done (improvement-274). The close icon is not a role candidate yet: the accessible name of a close button is the label of its overlay (`Home` for the settings and keys overlays, `Users` for the account view, `Cancel` for the forms), so a screen reader announces a close action under a name that says something else, and a form also holds a real Cancel button. For the owner to decide: give the close buttons their own name (a change to the application and to the tests that find them), or keep them found by their icon. Two existing ids sit on the edge of the id rule and are re-checked here, not in the mechanical move to `setTestId`: `provider-profile-card-title` (an `H3`, which already has the role heading, named by the author's name, i.e. user data) and `provider-profile-filter-promoted` (a `Checkbox`, which has a role and a label).
4. **Refactoring of the test code,** no change of what is checked: one way to create an entry (the flow functions; the local copies in `03` go), one place for the Timeline rows, long tests split by what they prove, the setup test made reliable without the retry hiding it, spec-specific helpers local and shared ones in the flow files as `.claude/rules/playwright.md` already requires; decide whether the hand-written `Input:` lines of the headers stay.
5. **Scenario report, a separate phase (added 2026-12-13 at the owner's request).** A second view of a run next to the Playwright HTML report: per test its title and under it a table of the logical steps (`test.step`) with the result, the time and the screenshot of each step; a click on a screenshot enlarges it. Parts:
   - **Decision first:** a step without a screenshot is a row without a picture today, because `screenshot()` in `_helpers.js` attaches to the test at chosen places only. Options: (A) with `--ux` every top-level step ends with an automatic screenshot, so every row has a picture (more files and time per run); (B) keep the chosen places and tie each screenshot to its step, rows without one stay text only; (C) A for top-level steps and B inside them. The choice is the decision record's.
   - **Tie the screenshot to its step:** `screenshot()` records the name of the step it runs in, so the report can place it.
   - **A custom Playwright reporter** (one JS file, `onTestEnd` and `onEnd`) that writes the scenario page from the results: test title, steps with status and duration, the screenshots as files; the page is plain HTML, CSS and a small script with an enlarge-on-click viewer, no library, light and dark theme.
   - **Wiring:** the reporter is added to `reporter` in `playwright/playwright.config.js` beside `list` and `html`; `playwright/run.sh` copies the page next to `pw-report/`; `playwright/README.md` and `.claude/rules/playwright.md` name it.
   - Checks: a run with `--ux` produces the page; a failed step is marked; a test with no screenshots still renders.
6. **End.** `PW_LINT_MAX_WARNINGS` lowered to the new count (never raised), the rule `allowed` option not used to hide selectors, the decision record of the lint ratchet updated in place.
7. **Options to weigh in step 1:** (A) keep wrapping raw selectors in functions only (no change of the application, the raw selectors stay, the count falls but is not zero); (B) test ids as above; (C) B for elements without a role and the rule `allowed` list for the few selectors where an id is pointless. B or C is the intent; the choice is the decision record's.

## Structure and status

```text
277 E2E test ids and test-code refactoring
├─ 1. Decision on test ids                                   ✅ 2026-12-14  ADR-001 rewritten, locator line of playwright.md updated
├─ 2. Migration by family                                    ◐ 4 of 9
│   ├─ 2.1 Pagination count                                  ✅ 2026-12-14  role status named "Record count", one helper; lint 555→553
│   ├─ 2.2 Form fields: hand-set ids to setTestId            ✅ 2026-12-14  11 classes, 5 constants gone, ids unchanged
│   ├─ 2.3 Activity
│   │   ├─ 2.3.1 History list in the overlay                 ✅ 2026-12-14  native ul/li with explicit role list, ids on meta, version, action, author, time; lint 553→523
│   │   ├─ 2.3.2 Changes block and show-more toggle          ✅ 2026-12-14  shared newContainer/newItem, button "Full value" with aria-expanded; lint 523→517
│   │   └─ 2.3.3 Timeline feed                               ✅ 2026-12-14  native ul/li, list named by the tab label, ids on action, type, time, editor, group; lint 517→501
│   ├─ 2.4 Notifications                                     ⬜
│   │   ├─ 2.4.1 Drop the notificationContainer helper (11 assertions)   ⬜
│   │   ├─ 2.4.2 Error toasts announced at once (setAssertive)           ⬜ side finding, not in the task
│   │   └─ 2.4.3 Gallery toast through NotificationService               ⬜ side finding, not in the task
│   ├─ 2.5 Taxon rows and locale blocks                      ⬜
│   ├─ 2.6 Attachment gallery                                ⬜
│   ├─ 2.7 Overlays (container, breadcrumb, close button)    ⬜
│   ├─ 2.8 User grid name                                    ⬜
│   └─ 2.9 Quill wrapper                                     ⬜
├─ 3. Roles where a role exists                              ⬜
│   ├─ 3.1 Close buttons (name is the overlay label)         ⬜ owner decision pending
│   ├─ 3.2 role="alert" shared by notification and field error   ⬜
│   └─ 3.3 Two edge ids (card title H3, "promoted" Checkbox) ⬜
├─ 4. Test-code refactoring                                  ⬜
│   ├─ 4.1 Duplicate category and city creation in spec 03   ⬜
│   ├─ 4.2 Own rowsOf in spec 07                             ⬜
│   ├─ 4.3 Long test kept alive by setTimeout                ⬜
│   └─ 4.4 Setup test whose retry hides a failure            ⬜
├─ 5. Scenario report (custom reporter)                      ⬜ owner choice A, B or C pending
├─ 6. End
│   ├─ 6.1 Lint limit lowered to the measured count          ✅ 2026-12-14  now 501
│   └─ 6.2 Decision record for the lint limit                ⬜
└─ 7. Closing the task (Operational notes, full suite, move to completed, BACKLOG row, archive, counters)   ⬜
```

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
- adrs_referenced: ADR-001 (playwright)
