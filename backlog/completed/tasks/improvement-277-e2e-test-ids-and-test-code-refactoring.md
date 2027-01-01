# improvement-277: E2E tests: test ids for elements without a role, and a refactoring of the test code

**Type:** improvement — a convention decision first, then migration in batches and a refactoring of the test code, no change of behaviour.
**Module:** `playwright/e2e/` (specs, `_flows/`, `_helpers.js`), `playwright/playwright.config.js`, `marketplace-app` (the classes that set the CSS classes the tests find elements by: `AuditActivityRowRenderer`, `PaginationBar`, `AbstractTaxonManagementView`, `AttachmentThumbnail`, `UserGridConfigurator`, `BaseOverlay`, `LocaleTranslationForm`, `QuillEditor`), `.env` (`PW_LINT_MAX_WARNINGS`).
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
3. **Roles where a role exists**, each checked in the application first. The restore button of the activity list, the show-phone button and the provider kind radios are done (improvement-274). The close icon of an overlay in view mode and of the settings overlay is named Close (one i18n key); the one of a form stays Cancel, because it cancels the edit. The tests find both by role and name inside the overlay header, which carries the test id overlay-header-actions. Two ids on the edge of the id rule are removed: the card title (an H3) is found by the role heading named by the author's name, and the promoted filter (a Checkbox) by its label.
4. **Refactoring of the test code,** no change of what is checked: one way to create an entry (the local functions of `03` stay, the unused flow functions of the category and city files are removed), one place for the Timeline rows, long tests split by what they prove, the setup test made reliable without the retry hiding it, spec-specific helpers local and shared ones in the flow files as `.claude/rules/playwright.md` already requires; decide whether the hand-written `Input:` lines of the headers stay.
5. Moved to improvement-279, phase 3 (the scenario report).
6. **End.** `PW_LINT_MAX_WARNINGS` lowered to the new count (never raised), the rule `allowed` option not used to hide selectors, the decision record of the lint ratchet updated in place.
7. **Options to weigh in step 1:** (A) keep wrapping raw selectors in functions only (no change of the application, the raw selectors stay, the count falls but is not zero); (B) test ids as above; (C) B for elements without a role and the rule `allowed` list for the few selectors where an id is pointless. B or C is the intent; the choice is the decision record's.

## Structure and status

```text
277 E2E test ids and test-code refactoring
├─ 1. Decision on test ids                                   ✅ 2026-12-14  ADR-001 rewritten, locator line of playwright.md updated
├─ 2. Migration by family                                    ✅ 2026-12-17 20 of 20  counts of raw locators measured 2026-12-15 at 419; all nodes done
│   ├─ 2.1 Pagination count                                  ✅ 2026-12-14  role status named "Record count", one helper; lint 555→553
│   ├─ 2.2 Form fields: hand-set ids to setTestId            ✅ 2026-12-14  11 classes, 5 constants gone, ids unchanged
│   ├─ 2.3 Activity
│   │   ├─ 2.3.1 History list in the overlay                 ✅ 2026-12-14  native ul/li with explicit role list, ids on meta, version, action, author, time; lint 553→523
│   │   ├─ 2.3.2 Changes block and show-more toggle          ✅ 2026-12-14  shared newContainer/newItem, button "Full value" with aria-expanded; lint 523→517
│   │   └─ 2.3.3 Timeline feed                               ✅ 2026-12-14  native ul/li, list named by the tab label, ids on action, type, time, editor, group; lint 517→501
│   ├─ 2.4 Notifications                                     ✅ 2026-12-14  except the manual check 2.4.2.1
│   │   ├─ 2.4.1 Toasts found by an id of ours; drop notificationContainer (11 assertions)   ✅ 2026-12-14  notification-success/-error on the toast content, one helper, no raw locator left
│   │   ├─ 2.4.2 Error toasts announced at once (setAssertive)           ✅ 2026-12-14  NotificationType.assertive; the test confirms aria-live assertive on the error card, polite on the success card
│   │   │   └─ 2.4.2.1 Manual check with a real screen reader (NVDA or VoiceOver): one error toast, one success toast   ⬜ owner
│   │   └─ 2.4.3 Gallery toast through NotificationService               ✅ 2026-12-14  the four gallery errors use failure/error of the service: bottom end, until dismissed, icon and close button
│   │       └─ 2.4.3.1 Tests: invalid video URL and a full gallery show the error toast   ✅ 2026-12-14  two steps in existing tests; the upload and generic video failures are not reachable from the UI
│   ├─ 2.5 Taxon rows and locale blocks                      ✅ 2026-12-14  except the manual check 2.5.5.1; unit 1708, e2e 83 + spec 03 14 passed, lint 501→491
│   │   ├─ 2.5.1 Row list as native ul/li, named by the tab label   ✅ 2026-12-14  rows found by role list and listitem; empty state is a list item
│   │   ├─ 2.5.2 Row name as a button                        ✅ 2026-12-14  UiTertiaryButton(label, inline) for active rows; deleted rows stay plain text
│   │   ├─ 2.5.3 Deleted badge found by its text             ✅ 2026-12-14  no id, no CSS
│   │   ├─ 2.5.4 EN/UK locale blocks as fieldset with legend ✅ 2026-12-14  found by role group and its name; one TaxonLocaleGroupUtil for form and view
│   │   └─ 2.5.5 Accessibility tree confirmed by the tests   ✅ 2026-12-14  list "Categories" > listitem > button, group EN/UK
│   │       └─ 2.5.5.1 Manual check with a real screen reader (NVDA or VoiceOver)   ⬜ owner, a known debt that does not block closing
│   ├─ 2.6 Attachment gallery                                ✅ 2026-12-15  unit 1708, e2e 84 passed, lint 491→448
│   │   ├─ 2.6.1 Thumbnail row as native ul/li, named "Gallery"   ✅ 2026-12-14  items found by role list and listitem
│   │   ├─ 2.6.2 View-mode thumbnail as a native button named by the file name   ✅ 2026-12-14  the lightbox opens through the role button; the image inside is decorative
│   │   ├─ 2.6.3 Video link field with an accessible name, one helper addGalleryVideo   ✅ 2026-12-14  six repeated fill-and-click pairs gone; one id attachment-gallery on the container for the border colour check
│   │   └─ 2.6.4 Visible keyboard focus on the thumbnail button   ✅ 2026-12-15  a test step moves focus with Shift+Tab and checks a solid 2px outline
│   ├─ 2.7 Overlays (container, breadcrumb)                  ✅ 2026-12-15  unit 1708, e2e 84 passed, lint 483→448; the close button belongs to 3.1
│   │   ├─ 2.7.1 Container: dialog role named by its current-page title, test id on the outer element   ✅ 2026-12-15  visibleOverlay and accountOverlay through the id
│   │   └─ 2.7.2 Breadcrumb: navigation landmark named Breadcrumb, buttons by role   ✅ 2026-12-15  new i18n key in both languages
│   ├─ 2.8 User grid (rows by role, row buttons by the actions-cell id)   ✅ 2026-12-15  unit 1708, spec 03 14 passed, spec 07 4 passed, lint 448→445
│   │   ├─ 2.8.1 Rows by role row, found through the accessible name of their grid cell   ✅ 2026-12-15  a row has no accessible name and its text hides slotted content, the cell has the name
│   │   └─ 2.8.2 Row buttons through a test id on the actions cell   ✅ 2026-12-15  the cell content sits in the light DOM outside the row, so no role chain reaches it
│   ├─ 2.9 Quill wrapper (role and name on the editor, tests find it by role)   ✅ 2026-12-15  spec 04 16 passed, spec 05 11 passed, lint 445→442
│   │   ├─ 2.9.1 Accessibility tree of the editor captured once (role, name)   ✅ 2026-12-15  a contenteditable div with no role and no name; the label was not linked
│   │   └─ 2.9.2 Role textbox, aria-multiline and aria-labelledby set in quill-editor.js   ✅ 2026-12-15  quillEditor and the "About" field found through getByRole('textbox')
│   ├─ 2.10 Provider profile and contacts (.provider-profile-*, .contact-*; 77 raw locators, all in spec 04)   ✅ 2026-12-15  the family is read first: a role where one exists, a test id for an element without a role; spec 04 green, lint 414 -> 344
│   ├─ 2.11 Feedback and moderation (.feedback-*, .moderation-*; 68, of them 64 in spec 04)   ✅ 2026-12-16  specs 04 and 05 green, lint 344 -> 281; the profile link of the moderation queue is a tertiary button, styled underlined
│   ├─ 2.12 Overlay structure and filter blocks (.overlay__*, lightbox, .*-query-block, .sort-*, .query-*; 90 together)   ✅ 2026-12-16  3 of 3  includes the block selectors the filter flow functions still take as strings; the vertical-order checks of spec 04 pass selector strings the lint does not count (.overlay__*, .entity-meta, .feedback-panel), to become locators
│   │   ├─ 2.12.1 Query blocks, filter rows and status bar (test id per block, row group, status bar as a button; filter.flow takes a test id)   ✅ 2026-12-16  full e2e green (91 passed), lint 281 -> 243; the Providers view got a test id and openProvidersTab waits for it, after a race with the status bar of the hidden Advertisements view
│   │   ├─ 2.12.2 Overlay view and form cards (.overlay__*, .entity-meta, the vertical-order checks of spec 04)   ✅ 2026-12-16  full e2e green (91 passed), lint 243 -> 203; card headers are divs with the heading role (an h3 lost the card styles to the theme's heading rules); in view mode titles are found by name because the rich-text description can hold headings
│   │   └─ 2.12.3 Dialog overlays (vaadin-dialog-overlay, vaadin-confirm-dialog-overlay)   ✅ 2026-12-16  full e2e green (91 passed), lint 171 -> 156; dialogs found by role and title and operated through their buttons (the container of a confirm dialog has no box, so a visible button is the open signal); clickDialogButton removed; the screenshot helper disables animations, checked on six dialog screenshots
│   ├─ 2.13 Advertisement card and view (.advertisement-*; 28)   ✅ 2026-12-16  full e2e green (91 passed), lint 203 -> 180; ad kind badge found by text, chips by list role, thumbnail and description by test id, the title by its heading role
│   ├─ 2.14 API flow runner page (.step.*, #diagram, .tool-*; 57, spec 11)   ✅ 2026-12-16  full e2e green (97 passed, spec 11 included on a stack started with --dev-tools), lint 152 -> 76; steps found by role and name, flow rows are named regions, flow cards named groups, test ids only on the status-code badge, response head, template label, tool card and detail and four containers, the administrator note has an accessible name; no raw locator left in spec 11
│   ├─ 2.15 Vaadin inner controls (input, textarea, vaadin-*; 56 measured 2026-12-16 as 56 of 78 raw calls left)   ✅ 2026-12-17 5 of 5  split by what the control is; ADR-001 order applies, so role first, the exception only where the Shadow DOM exposes no role
│   │   ├─ 2.15.1 Inner text inputs by role: getByTestId(...).locator(input|textarea) and getByPlaceholder(...).locator(input) become getByRole(textbox)   ✅ 2026-12-17  full e2e 96 passed and 1 flaky that passed on retry (see 4.7), lint 76 -> 51; 25 sites replaced, the password input of signup.flow stays as the first entry of the allowed list (no role); playwright.md bullet updated; the how-to sentence of ADR-001 still to be corrected
│   │   ├─ 2.15.2 Overlay waits by role: vaadin-multi-select-combo-box-overlay[opened|:visible] becomes the listbox (role set by the scroller), vaadin-dialog-overlay[opened] becomes the visible search field of the picker   ✅ 2026-12-17  full e2e green (97 passed, 0 flaky), lint 51 -> 45; six sites in three flow files; the dialog host has no box, so the wait is on the search field inside it
│   │   ├─ 2.15.3 Component hosts read for a JS property or a tag: test ids on the category field of the provider profile, the page size field of the settings, the role field of the user filter, the city field of the advertisement filter, the two multi-select fields of the Timeline filter and the grid of the actor picker   ✅ 2026-12-17  unit tests green, full e2e green (97 passed, 0 flaky), lint 45 -> 38; fillRole now takes the test id of the combo; the four date pickers of the query blocks stay by index and move to 2.15.5
│   │   ├─ 2.15.4 What no role reaches: the file input of vaadin-upload, the chip remove button   ✅ 2026-12-17  full e2e green (97 passed, 0 flaky), lint 38 -> 37; the upload goes through the add button and the file chooser (the button has a role; the gallery limit disables it exactly when full); the chip remove button is an inert div with no role and stays raw in one named function, the first exception together with the password input
│   │   └─ 2.15.5 Date pickers of the query blocks: ids tied to the row, not to the position   ✅ 2026-12-17  unit tests green, full e2e green (97 passed, 0 flaky), lint 37 -> 35; QueryDateTimeField takes a required test id for its date picker (20 constructions in six blocks), setDateRange takes the row (created or updated) and finds the start and end pickers by id, the raw .query-datetime-date of spec 01 is gone too
│   ├─ 2.16 Stars of the rating field named and usable from the keyboard   ✅ 2026-12-16  full e2e green (91 passed), lint 174 -> 171; the stars are a radio group (radiogroup, radio, aria-checked, arrow keys and Space through Shortcuts); the keyboard of the filter status bar is tested in spec 01
│   ├─ 2.17 History buttons found by role in one place (the selector strings passed to openEntityActivity by specs 02, 03, 04, 05, 06)   ✅ 2026-12-16  full e2e green (91 passed), lint 180 -> 176; the Activity button found by role in the overlay on screen, the close controls of the history overlay by the shared helpers
│   ├─ 2.18 Ad and provider cards and the thumbnail of an ad card are buttons usable from the keyboard   ✅ 2026-12-17  unit tests and full e2e green (97 passed, 0 flaky), lint stays 35; the title is a button stretched over the whole card (one tab stop, a click anywhere on the card still opens the view), the thumbnail is its own named button, Edit, Delete and Share no longer open the view from the keyboard (a live probe showed Space on Share opened it), the action buttons show on focus-within, no test id on interactive elements; checked by screenshots of a short and a 255-character title
│   ├─ 2.19 Lightbox: dialog, viewer, thumbnails and navigation by role or test id; the Shadow DOM walkers of attachment.flow (eight functions, evaluate and waitForFunction) replaced by locators   ✅ 2026-12-16  full e2e green (91 passed), lint 156 -> 152; the dialog is named (aria-label), the thumbnails are native buttons in a named group with aria-current on the current one, the iframe, video and video wrapper carry test ids, the eight walkers are gone; the dialog host has no box, so open and closed are read from the close button inside it
│   └─ 2.20 The last raw locators down to the one exception (the chip remove button of a multi-select, an inert div of Vaadin with no role)   ✅ 2026-12-17  lint 35 -> 1 over six sub-nodes; the one warning left is that button, found by the title of its chip and then the part of the remove button; the limit is 1, not 0, because the decision record says no raw selector is hidden from the ratchet
│       ├─ 2.20.1 The older lightbox of the gallery: dialog with a name, iframe and video by test id, the close button by role   ✅ 2026-12-17  unit tests and full e2e green (97 passed, 0 flaky, service workers blocked in the tests), lint 35 -> 27; AttachmentLightbox is a dialog named like the card lightbox, one shared LightboxVideo component and neutral ids lightbox-iframe and lightbox-video serve both lightboxes, the spec uses the shared locators
│       ├─ 2.20.2 body checks and the consent page: text and role instead of the body element, strong by role, the checkbox by its label   ✅ 2026-12-17  the font check reads the font of the document, because a tab keeps the font of the theme, not the one of the page; the text checks count the elements with the word
│       ├─ 2.20.3 Reference data: tabs by role and name without their containers, the category and city views by test id   ✅ 2026-12-17  test ids category-management-view and city-management-view set where the view takes its style class
│       ├─ 2.20.4 Users, actor chips, the action column of a feedback entry: test ids   ✅ 2026-12-17  user-list, user-view-card, user-view-role, user-picker-chip, feedback-entry-actions; the name of the user in the overview is found as a heading
│       ├─ 2.20.5 Query text and number fields, the language selector (a name in the application), strong in the editor, the struck-through category as a del element, the password by its label   ✅ 2026-12-17  ids advertisement-filter-title and user-filter-id-min, the selector of the language has an accessible name Language or Мова, strikethrough is a del element (role deletion), the sign-up password is found by its label
│       └─ 2.20.6 The lint limit lowered to the measured value and the one exception named in the decision record   ✅ 2026-12-17  limit 1; the how-to sentence of ADR-001 and the locator bullet of playwright.md say the password is found by its label; two prefer-locator warnings were false positives of the rule on the name pageSizeField and are gone by keeping the locator in a variable
├─ 3. Roles where a role exists                              ✅ 2026-12-15  3.1, 3.2 and 3.3 done
│   ├─ 3.1 Close buttons named by their action (Close in view, Cancel in a form)   ✅ 2026-12-15  one key, header id, 8 icon locators replaced by role; unit 1708, e2e 84 passed incl. spec 03 --full, lint 442→419
│   ├─ 3.2 role="alert" shared by notification and field error   ✅ 2026-12-15  nothing left to change: toasts are found by their own id since 2.4.1, no test looks up a field error by this role, the sign-in pages have a single alert
│   └─ 3.3 Two edge ids (card title H3, "promoted" Checkbox)   ✅ 2026-12-15  both ids removed; the heading found by role in 7 places, the checkbox was already found by label
├─ 4. Test-code refactoring                                  ✅ 2026-12-18 16 of 16
│   ├─ 4.1 Two ways to create a category or city: the unused flow functions removed   ✅ 2026-12-15  the local functions of spec 03 are the only ones; spec 03 14 passed, lint 419
│   ├─ 4.2 Timeline rows built in one place   ✅ 2026-12-15  nothing left to change: spec 07 and the other specs use timelineRows of the timeline flow, the local copy went with the earlier locator work
│   ├─ 4.3 Long moderation test split in two, no setTimeout   ✅ 2026-12-15  panel and pager 17.4 s, moderation queue 33.1 s (was one test of 55.1 s); spec 04 17 passed, lint 419
│   ├─ 4.4 Setup project is not retried, so a failing start shows   ✅ 2026-12-15  retries 0 on the setup project, proven by a deliberate failure that ran once with no retry; spec 08 passed, lint 419; the flakiness itself is not shown to be gone, entry 47 stays
│   ├─ 4.5 Sort helper takes locators, not selector strings   ✅ 2026-12-15  items and values are locators; user name, email and role and the ad card found by test ids (the grid text is not readable from a row); spec 06 5 passed, spec 03 14 passed, lint 419
│   ├─ 4.6 Time limit of a test only where the test is long by nature   ✅ 2026-12-15, measured 2026-12-15 in two full runs (the worse of the two): 15 tests take 30 s or less, 9 take 30-45 s, 4 take 45-60 s, spec 06 seeding (72 s) keeps its budget; the same test differs by up to 10 s between the runs
│   │   ├─ 4.6.1 Remove the explicit limit from the 15 tests that take 30 s or less   ✅ 2026-12-15  16 limit lines removed with 4.6.2.2; specs 03, 04, 05 passed with no retry
│   │   ├─ 4.6.2 The 9 tests of 30-45 s, each read on 2026-12-15: two split, one loses its limit, six keep it   ✅ 2026-12-15
│   │   │   ├─ 4.6.2.1 Split into two tests: the category delete test and the markup title test of spec 03, the profile edit test and the contact test of spec 04   ✅ 2026-12-15  22.8 s and 9.1 s, 16.8 s and 42.3 s, all on the default limit
│   │   │   ├─ 4.6.2.2 Remove the limit from the cities browsing test of spec 03   ✅ 2026-12-15  42.3 s in the slowest run so far
│   │   │   └─ 4.6.2.3 Keep the limit where the test is long by nature: the user rename test of spec 03, spec 05:257 and 05:302 (the same scenario in English and Ukrainian, noted for the duplicates task), spec 06:153, 379, 501 (seeded data dominates the time; these tests have no steps, which belongs to 5.1)   ✅ 2026-12-15  nothing to change
│   │   └─ 4.6.3 Split the four tests of 45-60 s that the default 60 s would not hold: spec 04:755, spec 05: 339, 432, 694; the split of the catalog test (spec 04) also updates the line about its 180 s in playwright/DECISIONS.md   ✅ 2026-12-15  catalog test split (40.5 s, 23.1 s); the edit tests of spec 05 split into edit (41.2 s, 40.1 s), fields (25.0 s) and media tests (22.8 s, 22.8 s); the max-content tests keep the limit, long by nature
│   ├─ 4.7 Flaky tests of the CI run: gather the data, then decide on failOnFlakyTests   ✅ 2026-12-17 decision: failOnFlakyTests is on (a test that passes only on its retry fails the run, recorded in the decision record of the isolated suite) and retries stays at 1 to tell a flaky test from a failing one; the open list is spec 03 (promote a user to MODERATOR), unexplained, and every new flaky case is explained from the trace and scripts/logs/playwright/app.log; cause proven for the sign-in case of spec 02 line 505: the trace shows the response of manifest.webmanifest, sent with the session id that the sign-in had just replaced, setting a new anonymous JSESSIONID that overwrote the signed-in one (the service worker of the PWA precaches in the first seconds); consistent with spec 02 line 102, not explained for spec 03; the product cause is open (a request for a PWA resource with a stale session id must not create a session) and the trigger is switched off in the tests with serviceWorkers block; diagnostics: deploy-and-run with --security-debug and scripts/logs/playwright/app.log after every run; failOnFlakyTests stays off and retries stays at 1 until no unexplained flaky occurrence is left; every new flaky occurrence is analysed with app.log and written here; observed 2026-12-16: spec 03 lines 206 and 217 (promote a user to MODERATOR) flaky once each, fillActorPicker waited 8 s for the cell ADMIN <name> and the page navigated to the start URL during the wait, both passed on retry; 2026-12-16 the state choice of findTaxons flaked once (the option click, category.flow.js) and is now idempotent: the list is opened through its opened property and the pick and the chosen value are checked in one repeatable block; observed 2026-12-17: spec 02 line 102 (new user signs up in Ukrainian) flaky once, after the login with the e-mail in capitals the page returned to the start page signed out and the settings button was not found for 15 s (auth.flow line 64), passed on retry; the trace shows the sign-in chain finished (login 302, authorize 302, code callback 302 with a new session cookie, start page 200); cause not found; observed 2026-12-17: spec 07 line 180 (owner deletes, administrator restores, owner edits and deletes again) flaky once in the full run of 22:37: three Deleted rows were shown but the newest had no restore button, passed on retry; the code reading shows the button is deterministic (entity soft-deleted, snapshot present, newest audit id, same transaction as the delete, no cache) and the test calls none of the code changed by node 7; a repeat of 8 runs of this test on 2026-12-18 passed 8 of 8; cause not found; the moderation queue test of spec 04 failed once on 2026-12-18 and passed on its retry: cause proven from the trace, see node 4.14
│   ├─ 4.8 Remaining raw ad card selectors (spec 04, advertisement.flow, advertisement-filter.flow) moved to the card test id   ✅ 2026-12-15  card found by test id and heading; specs 01, 03, 04, 05, 07 passed, lint 414
│   ├─ 4.9 Redundant 5000 ms timeout of web-first assertions removed (expect only; waitFor and longer values stay)   ✅ 2026-12-16  full e2e green (91 passed); 267 lines in 18 files, 98 timeouts left beside waitFor; lint 176 -> 178 because two not.toBeVisible() calls lost their options and the no-useless-not rule now sees them
│   ├─ 4.10 Repeated notification and profile-save steps behind two helpers (dismissNotification in _helpers.js, saveProviderProfile local to spec 04)   ✅ 2026-12-16  full e2e green (91 passed), lint 178 -> 176; dismissNotification in _helpers.js (30 pairs), saveProviderProfile in spec 04 (7 sequences), two not.toBeVisible() calls turned into toBeHidden()
│   ├─ 4.11 One taxon seeding helper (seed.flow.js; spec 04 helpers renamed seedCategory and seedCity), unused exports removed, login in one call (runLoginFlow)   ✅ 2026-12-16  full e2e green (91 passed), lint 176 -> 176; createTaxon in seed.flow.js, seedCategory and seedCity in spec 04, runLoginFlow in auth.flow.js (14 pairs), 14 unused exports removed
│   ├─ 4.12 Duplicated blocks behind functions (contact reveal, sort setup, sitemap, timeline combo box)   ✅ 2026-12-16  full e2e green (91 passed), lint 176 -> 174; assertContactReveal and applySortSetup and pickTimelineComboValue local, assertInSitemap in _helpers.js; the Shadow DOM walking moved to 2.19
│   ├─ 4.13 No DOM clicks and no swallowed waits: clickDialogButton replaced by role clicks, close waits that fail, waitForFunction replaced by locator assertions   ✅ 2026-12-16 clickDialogButton replaced by role clicks; closeOverlay waits for the very overlay it closes with no swallowed timeout (measured 21 calls, max 132 ms, none unclosed); the lightbox waits are gone with 2.19, closeNotification closes the cards one by one and waits for the count to change, with no swallowed failure; waitForVaadin stays, as no locator expresses that a request finished
│   ├─ 4.14 closeNotification counts cards that are in their exit animation and then waits for a button that never returns: the count is taken, the card leaves the DOM, the click waits 10 s (trace of the failed attempt of the moderation queue test of spec 04, 2026-12-18)   ✅ 2026-12-18  closeNotification counts the Close buttons that exist now and retries the whole close loop with a 2 s click timeout inside toPass (15 s); the failed test passed 5 of 5 with --repeat-each 5, specs 02 (19 passed) and 03 (15 passed, 2 skipped) passed, lint 0 errors; the full CI of 2026-12-18 (98 passed, no flaky) ran with it
│   ├─ 4.15 The delete test of spec 07 ran 42 to 59 s against the 60 s limit (177 calls, 37 screenshots, two extra logins) and timed out in two CI runs: split into two independent tests, the second prepared through the REST API, no change of any limit   ✅ 2026-12-18 the two tests take 22 to 24 s each, 9 passed twice in a row, spec 05 14 passed; full CI ran 2026-12-18: 98 passed, no flaky, 14.7 min
│   └─ 4.16 Moved to improvement-279, phase 4 (five tests close to the 60 s limit: investigated 2026-12-18, not done)   ✅ 2026-12-18  moved, the owner keeps it open there
├─ 6. End   ✅ 2026-12-18  2 of 2
│   ├─ 6.1 Lint limit lowered to the measured count          ✅ 2026-12-15  now 414
│   └─ 6.2 Decision record for the lint limit                ✅ 2026-12-18  no change needed: the record of the test id convention already states the lint ratchet (limit in .env, fails when the count grows, only lowered, nothing hidden from it), checked against playwright/run.sh, .env and the lint run of 2026-12-18; its History line of 2026-12-15 already records that it holds both the named-function rule and the limit
├─ 7. Fixes of the code review remarks (code review of 2026-12-17 at the default level: no correctness bug, six remarks)   ✅ 2026-12-18  7 of 7 (7.7 added); full e2e 91 passed, 6 skipped (spec 11 needs --dev-tools), 0 flaky; unit and integration 1708 passed, 0 failed; lint 1 warning (the one allowed exception)
│   ├─ 7.1 StarRatingField: with no rating, ArrowRight and ArrowDown select star 1 and ArrowLeft and ArrowUp select star 5, not star 2   ✅ 2026-12-17  the step arithmetic is a package-private static nextRating(Integer value, int step) that move() calls; StarRatingFieldTest covers null and every value (six parameterized cases)
│   ├─ 7.2 QueryStatusBar: aria-expanded and the toggle icon follow the visibility of the query block, not only toggleVisibility()   ✅ 2026-12-17  private syncExpanded() reads queryBlock.isVisible() and is called in the constructor and after the toggle; the steps of spec 01 (aria-expanded false then true) cover it
│   ├─ 7.3 The stretched ::after of the card title button covers the meta panel, so the author tooltip and the text selection do not work   ✅ 2026-12-17  .entity-meta--card has position relative and z-index 1 in styles.css; a step of spec 05 hovers the author line of the card and expects the e-mail in its title attribute; spec 05 passed
│   ├─ 7.4 Focus of the modal dialogs: Tab leaves the attachment lightbox   ✅ 2026-12-17  one FocusTrapUtil (ui/views/utils) with install(Component) and remove(Component), a keydown listener that wraps Tab and Shift+Tab between the first and the last focusable element, used by BaseOverlay and AttachmentLightbox; the plan with a focusin listener was dropped because the focus then landed on BODY; a step of spec 05 presses Tab three times and Shift+Tab three times and expects the focus to stay inside the lightbox; spec 05 passed
│   ├─ 7.5 ModerationView: Component imported instead of the fully qualified name   ✅ 2026-12-17  four fully qualified uses replaced
│   ├─ 7.6 NotificationService: errors of AttachmentGallery stay until dismissed   ✅ 2026-12-17  decided, no code change: ERROR already has duration 0 and is announced at once, the gallery errors follow that convention (WCAG 2.2.1 reading: a persistent error is the safe one); the check exists in 2.4.3.1
│   └─ 7.7 The create flow finds the new card by its title: the full run failed on spec 07 line 79 because the new card was not on the first page of the unfiltered list   ✅ 2026-12-17  runCreateAdvertisementFlow filters the list by the title first, as ADR-005 of playwright/DECISIONS.md asks; spec 07 passed afterwards
├─ 8. Fixes of the review remarks of 2026-12-18 (/code-review at the default level: 1 important, 4 nits; /deep-review of the whole uncommitted diff done)   ✅ 2026-12-18  10 of 10; the first full CI run after these fixes had one e2e failure (the new Timeline step) and a SonarQube validation failure caused by a backward jump of the system clock between two runs, not by the code
│   ├─ 8.1 activity-feed.css: the value toggle of the Timeline is now a button but keeps the old text-span styling (font size, colour, underline on hover) that entity-activity.css already dropped   ✅ 2026-12-18  the toggle rule of activity-feed.css keeps only display, margin-top and font-style, like entity-activity.css; the hover rule is gone; confirmed by the screenshots of the Timeline in a 700 px window: the button is plain blue text under the value, inside its field, and does not cover the next field
│   ├─ 8.2 AuditChangeFormatter: the toggle label stays "Full value" in both states, only the icon changes   ✅ 2026-12-18  no change needed: the label of a disclosure button stays the same, aria-expanded carries the state
│   ├─ 8.3 PaginationBar: the accessible name of the count region is set once and not refreshed when the language changes   ✅ 2026-12-18  no change needed: a language change reloads the page, so the name is built again
│   ├─ 8.4 TimelineView and AuditActivityPanel: the accessible name of the list is set once and can go stale after a language change   ✅ 2026-12-18  no change needed: a language change reloads the page, so the name is built again
│   ├─ 8.5 AuditChangeFormatter: the same test ids on every audit row, so a locator not scoped to a row matches many   ✅ 2026-12-18  no change needed: ADR-001 of playwright/DECISIONS.md rejects setId because rows repeat, the same ids on repeated structural rows are intended and the tests scope to a row
│   ├─ 8.6 audit.flow.js: runVerifyEntityActivityFlow and runVerifyUserAuditActivityFlow are dead code (no export, no caller) and the file header still describes them   ✅ 2026-12-18  both functions, their JSDoc and the unused imports removed, header updated
│   ├─ 8.7 04-provider-profile-flow.spec.js:93: the JSDoc of notificationCardWith sits above saveProviderProfile; move it and give saveProviderProfile a one-line comment of its own   ✅ 2026-12-18  the JSDoc moved above notificationCardWith, saveProviderProfile has its own one-line doc
│   ├─ 8.8 _helpers.js:311: the breadcrumb JSDoc sits above categoryChips and breadcrumb has none; same defect as 8.7   ✅ 2026-12-18  the breadcrumb JSDoc moved above breadcrumb
│   ├─ 8.9 /deep-review of the whole uncommitted diff   ✅ 2026-12-18  130 of 130 files covered, 2 confirmed findings (8.6, 8.7) and 1 for human review (8.8), 0 rejected
│   └─ 8.10 Timeline: the test expands the long description value in a 700 px window (a wide window fits the value, cut at 600 characters, in three lines, so the toggle never shows there) and checks that the toggle sits inside its field, the field grows and the next field is not covered   ✅ 2026-12-18  spec 05 test passed on its own (22.9 s); full CI ran 2026-12-18: the Timeline step passed first time, the one failure was the moderation queue test of spec 04, node 4.14
└─ 9. Closing the task (Operational notes, full suite, move to completed, BACKLOG row, archive, counters)   ✅ 2026-12-18  full CI 98 passed, task moved to completed
```

## Related

- [improvement-274](improvement-274-minor-review-fixes-mcp-challenge-taxon-locale-catalog-promotion-lint-count.md) — phases 2 to 7 wrap the raw selectors in functions (the interim step) and lower the limit; this task replaces what the functions hold.
- [improvement-133](improvement-133-deferred-oversized-review-findings.md) — entry 47 (the retry hides a failing first attempt of the setup test).
- [improvement-279](improvement-279-e2e-test-refactoring-and-selective-runs.md) — phase 3 holds the scenario report (the custom reporter) that was step 5 of this task.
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
- haiku_decomposition_used: yes
- haiku_decomposition_dispatch_count: 20
- haiku_decomposition_rework_needed: 1 / 20
- adrs_referenced: ADR-001 (playwright), ADR-002 (playwright), ADR-005 (playwright), ADR-019 (scripts/ci), ADR-017 (scripts/ci)

### Agent calls
- deep review of the uncommitted diff | subagent_type=deep-review-orchestrator | tokens=216056 | tool_uses=112 | duration_s=1201 | mode=background | batch=solo
- edit task 277 file | subagent_type=general-purpose (model haiku) | tokens=n/a | tool_uses=n/a | duration_s=n/a | mode=n/a | batch=n/a
- apply review fixes | subagent_type=general-purpose (model haiku) | tokens=n/a | tool_uses=n/a | duration_s=n/a | mode=n/a | batch=n/a
- add timeline toggle step | subagent_type=general-purpose (model haiku) | tokens=n/a | tool_uses=n/a | duration_s=n/a | mode=n/a | batch=n/a
- add timeline toggle step | subagent_type=general-purpose (model haiku) | tokens=n/a | tool_uses=n/a | duration_s=n/a | mode=n/a | batch=n/a
- rewrite timeline toggle step | subagent_type=general-purpose (model haiku) | tokens=n/a | tool_uses=n/a | duration_s=n/a | mode=n/a | batch=n/a
- narrow viewport for timeline step | subagent_type=general-purpose (model haiku) | tokens=n/a | tool_uses=n/a | duration_s=n/a | mode=n/a | batch=n/a
- update task 277 node 8 | subagent_type=general-purpose (model haiku) | tokens=n/a | tool_uses=n/a | duration_s=n/a | mode=n/a | batch=n/a
- update task 277 node 8 | subagent_type=general-purpose (model haiku) | tokens=n/a | tool_uses=n/a | duration_s=n/a | mode=n/a | batch=n/a
- narrow viewport for timeline step | subagent_type=general-purpose (model haiku) | tokens=n/a | tool_uses=n/a | duration_s=n/a | mode=n/a | batch=n/a
- update task 277 node 8 | subagent_type=general-purpose (model haiku) | tokens=n/a | tool_uses=n/a | duration_s=n/a | mode=n/a | batch=n/a
- add node 4.14 to task 277 | subagent_type=general-purpose (model haiku) | tokens=n/a | tool_uses=n/a | duration_s=n/a | mode=n/a | batch=n/a
- fix closenotification race | subagent_type=general-purpose (model haiku) | tokens=n/a | tool_uses=n/a | duration_s=n/a | mode=n/a | batch=n/a
- mark nodes 4.14 and 8.10 done | subagent_type=general-purpose (model haiku) | tokens=n/a | tool_uses=n/a | duration_s=n/a | mode=n/a | batch=n/a
- move scenario report node to 279 | subagent_type=general-purpose (model haiku) | tokens=n/a | tool_uses=n/a | duration_s=n/a | mode=n/a | batch=n/a
- mark nodes 6 and 6.2 done | subagent_type=general-purpose (model haiku) | tokens=n/a | tool_uses=n/a | duration_s=n/a | mode=n/a | batch=n/a
- audit javadoc of marketplace-app files | subagent_type=general-purpose (model haiku) | tokens=n/a | tool_uses=n/a | duration_s=n/a | mode=n/a | batch=n/a
- audit headers of tooling files | subagent_type=general-purpose (model haiku) | tokens=n/a | tool_uses=n/a | duration_s=n/a | mode=n/a | batch=n/a
- audit javadoc of marketplace-app files | subagent_type=general-purpose (model haiku) | tokens=n/a | tool_uses=n/a | duration_s=n/a | mode=n/a | batch=n/a
- audit headers of tooling files | subagent_type=general-purpose (model haiku) | tokens=n/a | tool_uses=n/a | duration_s=n/a | mode=n/a | batch=n/a

### Commands used
- /deep-review | uses=1 | failed=0 | note=130 of 130 files covered, two earlier runs had ended early
- /sync-docs | uses=1 | failed=0 | note=133 files in scope, 29 places corrected, the Haiku audits found the stale claims after the move to test ids
- /screenshots | uses=2 | failed=0 | note=read the Timeline toggle screenshots to confirm the layout

### Coverage
- review | scope=git diff HEAD | in_scope=130 | covered=130 | not_covered=0 | not_covered_list=none | confirmed=3 | rejected=0 | corrected=0 | level=default
- sync-docs | scope=uncommitted changes | in_scope=133 files | covered=133 | not_covered=0 | not_covered_list=none | confirmed=n/a | rejected=n/a | corrected=29 | level=n/a

### Script/command runs
- scripts/build-and-test.sh --unit --integration | duration_s=1501 | mode=background | result=pass
- scripts/build-and-test.sh --unit | duration_s=376 | mode=background | result=pass
- scripts/build-and-test.sh --unit | duration_s=308 | mode=background | result=pass
- scripts/build-and-test.sh --unit --integration --sandbox | duration_s=667 | mode=background | result=pass
- scripts/deploy-and-run.sh | duration_s=152 | mode=background | result=pass
- scripts/deploy-and-run.sh | duration_s=137 | mode=background | result=pass
- scripts/playwright.sh 05-marketplace-advertisement-flow | duration_s=253 | mode=background | result=fail
- scripts/playwright.sh 05-marketplace-advertisement-flow | duration_s=86 | mode=background | result=fail
- scripts/playwright.sh 05-marketplace-advertisement-flow --repeat-each 5 | duration_s=208 | mode=background | result=fail
- scripts/playwright.sh 05-marketplace-advertisement-flow | duration_s=106 | mode=background | result=fail
- scripts/playwright.sh 05-marketplace-advertisement-flow (diagnostic probe) | duration_s=106 | mode=background | result=fail
- scripts/playwright.sh 05-marketplace-advertisement-flow | duration_s=207 | mode=background | result=pass
- scripts/playwright.sh e2e --full --ux | duration_s=344 | mode=background | result=fail
- scripts/playwright.sh 07-marketplace-delete-flow | duration_s=90 | mode=background | result=pass
- scripts/playwright.sh 07-marketplace-delete-flow | duration_s=94 | mode=background | result=pass
- scripts/playwright.sh e2e --full --ux | duration_s=421 | mode=background | result=fail
- scripts/playwright.sh 07-marketplace-delete-flow --grep "owner deletes, administrator restores" --repeat-each 8 | duration_s=213 | mode=background | result=pass
- scripts/playwright.sh e2e --full --ux | duration_s=676 | mode=background | result=pass
- scripts/ci.sh (full CI, run of 13:03 UTC) | duration_s=1350 | mode=background | result=fail
- scripts/ci.sh (full CI, run of 15:25 UTC) | duration_s=1297 | mode=background | result=fail
- scripts/ci.sh (full CI, run of 16:15 UTC) | duration_s=1083 | mode=background | result=fail
- scripts/ci.sh (full CI, run of 16:48 UTC) | duration_s=1516 | mode=background | result=fail
- scripts/ci.sh (full CI, run of 17:28 UTC) | duration_s=1412 | mode=background | result=pass
