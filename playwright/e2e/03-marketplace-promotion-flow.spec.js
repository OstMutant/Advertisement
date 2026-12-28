/* ── Header ──────────────────────────────────────────────────────────────────
 * Description: Role promotion, user editing and Reference Data e2e coverage. An administrator
 *   promotes freshly registered users through the Users tab (activity diff, role badge in view and
 *   grid, outer breadcrumb), a user's first login in English switches to Ukrainian and keeps it on
 *   relogin, an administrator renames a user and restores the name from activity (a moderator sees
 *   that history without a restore button), the actor picker's search keeps 255 characters, and
 *   Reference Data category and city management is covered end to end: create, discard in create and edit,
 *   edit with activity diff, restore from activity, outer breadcrumb, and delete/restore with the
 *   deleted category struck through in an advertisement's view overlay and activity diff, and browsing a paged, filtered and sorted city list. A
 *   `PW_FULL`-gated block signs up two users with 100-character names. Every test is independent:
 *   it creates its own users, categories and cities with run-id names and filters grids, lists and
 *   the timeline to its own data before asserting.
 *   Per test:
 *   - "administrator promotes a user to moderator -- ...": edit via View -> activity (v2 updated role, v1
 *     created) -> role badge in view -> grid badge -> outer breadcrumb -> timeline check.
 *   - "administrator promotes a second user to moderator -- ...": same promotion on another user, timeline check.
 *   - "administrator promotes a user to administrator -- ...": same promotion to ADMIN, timeline check.
 *   - "English user signs in for the first time -- ...": login (EN) -> switch to Ukrainian -> logout
 *     -> relogin shows Ukrainian tabs.
 *   - "administrator renames a user -- ...": rename -> grid (new name) -> activity (updated, restore button)
 *     -> a moderator opens the same account from the grid: the history lists the new name and has no
 *     restore button -> restore -> activity (restore entry) -> grid (original name) -> timeline check
 *     -> the actor picker's search field keeps 255 of 300 typed characters -> the user logs in with
 *     the original password.
 *   - "administrator creates categories and cities -- ...": discard in create, discard after save, a second
 *     save updates the created category without a duplicate, two categories and two cities in their lists, blank name and description refused under the field.
 *   - "administrator edits a category -- ...": discard in edit, save with activity v2, restore from v1,
 *     outer breadcrumb, timeline created/updated entries with all 4 fields in the diff.
 *   - "administrator edits a city -- ...": save with activity v2, restore from v1, outer breadcrumb.
 *   - "administrator deletes and restores a category -- ...": delete, struck-through chip in an
 *     advertisement's view and activity diff, restore, deleted and restored events in activity.
 *   - "administrator opens an advertisement with markup in the title -- ...": the title is shown as text in the
 *     activity diff, no element is injected and no script runs.
 *   - "administrator browses cities -- ...": 21 cities in two pages sorted by name, delete the only entry of page
 *     two, state filter, a Ukrainian name, created period, name sort reversed, a refresh offer after another
 *     entry was added, and the own page size of 5.
 *   - "Ukrainian administrator browses categories -- ...": names in Ukrainian in the order of the Ukrainian
 *     alphabet, the reverse order, the name filter by an English part of a name, the API list in the same order.
 *   - "Ukrainian administrator creates and edits a city -- ...": create, then two saves in one edit form, each
 *     showing the Ukrainian name.
 *   - "administrator switches to Ukrainian on the Reference Data tab -- ...": the same categories in the English
 *     order, then in the Ukrainian order after the switch, and the filter by an English part still finding them.
 *   - boundary (PW_FULL): "a user with the longest values signs up (first/second account) -- 100-character name accepted, ...".
 * Usage: run via the Playwright test runner -- `bash playwright/run.sh 03-marketplace-
 *   promotion-flow --ux` (runs alone or with any other spec), or as part of the full e2e suite
 *   (`bash playwright/run.sh e2e --ux`). The boundary describe block additionally needs
 *   `--full` (sets PW_FULL) to run.
 * Uses: @playwright/test.
 * Env: PW_FULL -- when unset/falsy, the 'Max-boundary users' describe block is skipped entirely.
 * Input: ./_fixtures (test, expect, unique, runId, createUser, adminAccount, moderatorAccount, pageAs, request),
 *   ./_helpers (screenshot, closeNotification, notification, visibleOverlay, accountOverlay, breadcrumbBack, dismissNotification),
 *   ./_flows/auth.flow, ./_flows/language-switch.flow,
 *   ./_flows/user-management.flow, ./_flows/timeline.flow, ./_flows/filter.flow,
 *   ./_flows/signup.flow, ./_flows/seed.flow, ./_flows/advertisement.flow,
 *   ./_flows/advertisement-filter.flow, ./_flows/category.flow, ./_flows/city.flow,
 *   ./_flows/entity-activity.flow, ./_flows/settings.flow, ./_flows/delete.flow.
 * Outputs: Playwright HTML report entries (one per test/test.step), PNG screenshots attached to
 *   the report when PW_SCREENSHOTS is set. Creates only its own uniquely named users, categories,
 *   cities and advertisements.
 * Returns: exit code from the Playwright test runner -- 0 when every test in this file passes,
 *   non-zero otherwise.
 * ──────────────────────────────────────────────────────────────────────────── */
const { test, expect } = require('./_fixtures');
const { screenshot, closeNotification, notification, visibleOverlay, accountOverlay, breadcrumbBack, dismissNotification } = require('./_helpers');
const { runLoginFlow, runLogoutFlow } = require('./_flows/auth.flow');
const { runSwitchToUkrainianLoggedInFlow } = require('./_flows/language-switch.flow');
const { runNavigateToUsersTabFlow, runPromoteUserFlow, runOpenUserEditViaListFlow, runOpenUserEditViaViewFlow, runFillUserRoleFlow, runSaveUserEditFlow, clearUserFilter, closeUserOverlay, closeUserOverlayFromEdit, runVerifyOuterLinkClosesToListFlow, userGridRow } = require('./_flows/user-management.flow');
const { openTimelineTab, openTimelineFilter, closeTimelineFilter, fillEntityType, fillActorPicker, runVerifyActorSearchLengthLimitFlow, assertTimelineHasRows, timelineRows, feedChanges, TIMELINE_BLOCK } = require('./_flows/timeline.flow');
const { applyFilter, clickSort, goToNextPage, setDateRange } = require('./_flows/filter.flow');
const { setPageSize } = require('./_flows/settings.flow');
const { runSignUpFlow } = require('./_flows/signup.flow');
const { issueApiKeyViaApi, postViaApi, seedTaxonsViaApi } = require('./_flows/seed.flow');
const { cardByTitle, openCardOverlay, switchToEditMode, openActivityTab, closeOverlayToList, advertisementOverlay } = require('./_flows/advertisement.flow');
const { runOpenFilterPanelFlow, runFillTitleFilterFlow, runApplyFilterFlow } = require('./_flows/advertisement-filter.flow');
const { openReferenceDataTab, findTaxons, clearTaxonFilter, assertViewOverlayHasDeletedCategory, assertActivityDiffHasStruckThroughCategory, taxonLocaleContent, categoryOverlay, categoryManagementView } = require('./_flows/category.flow');
const { openCitiesSubTab, cityOverlay, cityManagementView } = require('./_flows/city.flow');
const { openEntityActivity, closeEntityActivity, closeOpenEntityActivity, activityListIn, activityRow, activityVersion, activityChanges, activityAction, activityOverlay, activityRestoreButton } = require('./_flows/entity-activity.flow');
const { confirmDeleteDialog } = require('./_flows/delete.flow');

const LONG_TEST_TIMEOUT = 2 * 60 * 1000;

/** Matches a text exactly, so a name never also matches a longer name that starts with it. */
function exactText(text) {
  return new RegExp(`^${text.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')}$`);
}

/** Opens the Timeline tab narrowed to one actor and one entity type and waits for the first row. */
async function openTimelineOf(page, actorName, entityType) {
  await openTimelineTab(page);
  await openTimelineFilter(page);
  await fillActorPicker(page, actorName, { useSearch: true });
  await fillEntityType(page, entityType);
  await applyFilter(page, TIMELINE_BLOCK);
  await closeTimelineFilter(page);
  await expect(timelineRows(page).first()).toBeVisible({ timeout: 8000 });
}

/** Builds a category or city with run-id names in both locales. */
function taxonData(unique, labelEn, labelUk, descEn, descUk) {
  return { nameEn: unique(labelEn), descEn, nameUk: unique(labelUk), descUk };
}

/** Creates one category or city through the REST API as the given administrator and returns its id. */
async function seedTaxon(request, admin, type, { nameEn, descEn, nameUk, descUk }) {
  const key = await issueApiKeyViaApi(request, admin);
  const [id] = await seedTaxonsViaApi(request, key, type, [{ nameEn, descriptionEn: descEn, nameUk, descriptionUk: descUk }]);
  return id;
}

/** Fills the name and the description of a locale block with spaces and expects the required message under each field. */
async function expectBlankTranslationRefused(content) {
  await content.getByRole('textbox', { name: /name|назва/i }).fill('   ');
  await expect(content.getByText('Name is required')).toBeVisible();
  await content.getByRole('textbox', { name: /description|опис/i }).fill('   ');
  await expect(content.getByText('Description is required')).toBeVisible();
}

// Section 3 helpers — taxon management
async function waitForTaxonOverlay(page) {
  await categoryOverlay(page).waitFor({ timeout: 8000 });
}

async function closeTaxonOverlay(page) {
  await closeEntityActivity(page);
  await categoryOverlay(page).getByRole('button', { name: /cancel|скасувати/i }).click();
  await categoryOverlay(page).waitFor({ state: 'hidden', timeout: 8000 });
}

async function fillTaxonLocale(page, locale, name, desc) {
  const overlay = categoryOverlay(page);
  const idx     = locale === 'EN' ? 0 : 1;
  const content = taxonLocaleContent(overlay).nth(idx);
  await content.getByRole('textbox', { name: /name|назва/i }).fill(name);
  await content.getByRole('textbox', { name: /description|опис/i }).fill(desc);
}

async function createCategory(page, { nameEn, descEn, nameUk, descUk }) {
  await categoryManagementView(page).getByRole('button', { name: /add new|додати/i }).click();
  await waitForTaxonOverlay(page);
  await fillTaxonLocale(page, 'EN', nameEn, descEn);
  await fillTaxonLocale(page, 'UK', nameUk, descUk);
  await categoryOverlay(page).getByRole('button', { name: /зберегти|save/i }).click();
  await dismissNotification(page);
  await closeTaxonOverlay(page);
}

/** The rows of the category or city list that is on screen; the list is named by its sub-tab. */
function taxonRows(scope) {
  return scope.getByRole('list', { name: /^(Categories|Категорії|Cities|Міста)$/ }).getByRole('listitem');
}

function taxonRow(page, name) {
  return taxonRows(page).filter({ has: page.getByText(name, { exact: true }) });
}

/** The button that opens the view of an active row, found by the exact name of the entry. */
function taxonRowName(page, name) {
  return taxonRow(page, name).getByRole('button', { name: exactText(name) });
}

/** The visible deleted badge of the rows inside the scope. */
function taxonDeletedBadge(scope) {
  return scope.getByText(/^\((deleted|видалено)\)$/).filter({ visible: true });
}

async function openTaxonEdit(page, name) {
  await taxonRow(page, name).getByRole('button', { name: /^(edit|редагувати)$/i }).click();
  await waitForTaxonOverlay(page);
  await expect(breadcrumbBack(categoryOverlay(page))).toHaveCount(1, { timeout: 3000 });
}

// Section 3 helpers — city management (mirrors taxon helpers above, scoped to the Cities sub-tab)
async function waitForCityOverlay(page) {
  await cityOverlay(page).waitFor({ timeout: 8000 });
}

async function closeCityOverlay(page) {
  await closeEntityActivity(page);
  await cityOverlay(page).getByRole('button', { name: /cancel|скасувати/i }).click();
  await cityOverlay(page).waitFor({ state: 'hidden', timeout: 8000 });
}

async function fillCityLocale(page, locale, name, desc) {
  const overlay = cityOverlay(page);
  const idx     = locale === 'EN' ? 0 : 1;
  const content = taxonLocaleContent(overlay).nth(idx);
  await content.getByRole('textbox', { name: /name|назва/i }).fill(name);
  await content.getByRole('textbox', { name: /description|опис/i }).fill(desc);
}

async function saveCityForm(page) {
  await cityOverlay(page).getByRole('button', { name: /зберегти|save/i }).click();
  await dismissNotification(page);
}

async function createCity(page, { nameEn, descEn, nameUk, descUk }) {
  await cityManagementView(page).getByRole('button', { name: /add new|додати/i }).click();
  await waitForCityOverlay(page);
  await fillCityLocale(page, 'EN', nameEn, descEn);
  await fillCityLocale(page, 'UK', nameUk, descUk);
  await saveCityForm(page);
  await closeCityOverlay(page);
}

async function openCityEdit(page, name) {
  await taxonRow(page, name).getByRole('button', { name: /^(edit|редагувати)$/i }).click();
  await waitForCityOverlay(page);
  await expect(breadcrumbBack(cityOverlay(page))).toHaveCount(1, { timeout: 3000 });
}

test.describe('Promotion flow', () => {

  // === Section 1: Role promotion ===

  test('administrator promotes a user to moderator — activity shows the updated role, role badge in the view and in the grid, the first breadcrumb link closes straight to the list, timeline check', async ({ pageAs, adminAccount, createUser }) => {
    const target = await createUser();
    const page = await pageAs(adminAccount);

    await test.step('Open the Users tab — the list of users is shown', async () => {
      await runNavigateToUsersTabFlow(page, expect);
    });

    await runPromoteUserFlow(page, expect, target, { role: 'MODERATOR' });
    await runVerifyOuterLinkClosesToListFlow(page, expect, target.email, target.name);

    await test.step('Open the Timeline of this administrator for users — the update of the user is listed', async () => {
      await openTimelineOf(page, adminAccount.name, 'USER');
      await assertTimelineHasRows(page, expect, { action: 'updated', entityType: 'user', titleText: target.email, screenshotName: 'timeline-user-promoted-to-moderator' });
    });
  });

  test('administrator promotes a second user to moderator — activity shows the updated role, role badge in the view and in the grid, timeline check', async ({ pageAs, adminAccount, createUser }) => {
    const target = await createUser();
    const page = await pageAs(adminAccount);

    await test.step('Open the Users tab — the list of users is shown', async () => {
      await runNavigateToUsersTabFlow(page, expect);
    });

    await runPromoteUserFlow(page, expect, target, { role: 'MODERATOR' });

    await test.step('Open the Timeline of this administrator for users — the update of the user is listed', async () => {
      await openTimelineOf(page, adminAccount.name, 'USER');
      await assertTimelineHasRows(page, expect, { action: 'updated', entityType: 'user', titleText: target.email, screenshotName: 'timeline-second-user-promoted-to-moderator' });
    });
  });

  test('administrator promotes a user to administrator — activity shows the updated role, role badge in the view and in the grid, timeline check', async ({ pageAs, adminAccount, createUser }) => {
    const target = await createUser();
    const page = await pageAs(adminAccount);

    await test.step('Open the Users tab — the list of users is shown', async () => {
      await runNavigateToUsersTabFlow(page, expect);
    });

    await runPromoteUserFlow(page, expect, target, { role: 'ADMIN' });

    await test.step('Open the Timeline of this administrator for users — the update of the user is listed', async () => {
      await openTimelineOf(page, adminAccount.name, 'USER');
      await assertTimelineHasRows(page, expect, { action: 'updated', entityType: 'user', titleText: target.email, screenshotName: 'timeline-user-promoted-to-administrator' });
    });
  });

  // === Section 2: User locale ===

  test('English user signs in for the first time — switches to Ukrainian, logs out, the next sign-in stays Ukrainian', async ({ page, createUser }) => {
    const user = await createUser();
    await page.goto('/');

    await test.step('Sign in with the English interface, switch to Ukrainian and log out — the site shows the Ukrainian tabs and then the login page', async () => {
      await runLoginFlow(page, expect, user);
      await runSwitchToUkrainianLoggedInFlow(page, expect);
      await runLogoutFlow(page, expect);
    });

    await test.step('Sign in again and log out — the site shows the Ukrainian tabs right away', async () => {
      await runLoginFlow(page, expect, { ...user, locale: 'uk' });
      await runLogoutFlow(page, expect);
    });
  });

  // === Section 2b: Cross-actor user edit ===

  test('administrator renames a user — activity diff, grid updated, a moderator sees the history with no restore button, restore brings back the name, timeline check, actor search keeps 255 characters, the user still signs in', async ({ pageAs, adminAccount, moderatorAccount, createUser, unique }) => {
    test.setTimeout(LONG_TEST_TIMEOUT);
    const target = await createUser();
    const originalName = target.name;
    const editedName = unique('AdminCrossEdit');
    const page = await pageAs(adminAccount);

    await test.step('Open the Users tab — the list of users is shown', async () => {
      await runNavigateToUsersTabFlow(page, expect);
    });

    await test.step('Open the user from the Users list — the edit form is shown', async () => {
      await runOpenUserEditViaListFlow(page, target.email, originalName);
    });

    await test.step('Type a new name and save — a success message appears', async () => {
      await runFillUserRoleFlow(page, { name: editedName });
      await runSaveUserEditFlow(page, expect, 'rename', 'user-saved-with-new-name');
    });

    await test.step('Close the form — the Users grid shows the user under the new name', async () => {
      await closeUserOverlay(page);
      await expect(userGridRow(page, editedName)).toHaveCount(1);
      await screenshot(page, 'users-grid-shows-new-name', userGridRow(page, editedName));
      await clearUserFilter(page);
    });

    await test.step('Open the user and its activity — the rename is listed with a restore button', async () => {
      await runOpenUserEditViaViewFlow(page, target.email, editedName);
      const activityList = await openEntityActivity(page);
      const latestRow = activityRow(activityList).nth(0);
      await expect(activityAction(latestRow)).toContainText(/updated|оновлено/i);
      await expect(activityChanges(latestRow)).toContainText(editedName);
      await expect(activityRestoreButton(activityList).first()).toBeVisible();
      await expect(activityList.getByRole('button', { name: /restore this version|відновити цю версію/i }).first()).toBeVisible();
      await screenshot(page, 'user-activity-lists-rename-with-restore-button');
    });

    await test.step('A moderator opens the same user from the Users list and its activity — the history lists the new name and offers no restore', async () => {
      const moderatorPage = await pageAs(moderatorAccount);
      await runNavigateToUsersTabFlow(moderatorPage, expect);
      await runOpenUserEditViaListFlow(moderatorPage, target.email, editedName);
      const moderatorActivity = await openEntityActivity(moderatorPage);
      await expect(moderatorActivity.getByText(editedName).first()).toBeVisible();
      await expect(moderatorActivity.getByRole('button', { name: /restore this version|відновити цю версію/i })).toHaveCount(0);
      await screenshot(moderatorPage, 'moderator-sees-history-without-restore-button');
    });

    await test.step('Restore the first version from the activity — the form shows the original name again', async () => {
      await activityRestoreButton(activityListIn(page)).first().click();
      await activityOverlay(page).waitFor({ state: 'hidden', timeout: 8000 });
      await screenshot(page, 'user-form-with-original-name-restored');
    });

    await test.step('Save the restored form — a success message appears', async () => {
      await runSaveUserEditFlow(page, expect, 'restore', 'user-saved-after-restore');
    });

    await test.step('Open the activity again — it holds three entries and the newest shows the original name', async () => {
      const activityList = await openEntityActivity(page);
      await expect(activityRow(activityList)).toHaveCount(3);
      await expect(activityChanges(activityRow(activityList).nth(0))).toContainText(originalName);
      await screenshot(page, 'user-activity-lists-restore-entry');
      await closeUserOverlayFromEdit(page);
    });

    await test.step('Look at the Users grid — it shows the original name and no longer the new one', async () => {
      await expect(userGridRow(page, editedName)).toHaveCount(0);
      await expect(userGridRow(page, originalName)).toHaveCount(1);
      await screenshot(page, 'users-grid-shows-original-name-again', userGridRow(page, originalName));
      await clearUserFilter(page);
    });

    await test.step('Open the Timeline of this administrator for users — the updates of the user are listed', async () => {
      await openTimelineOf(page, adminAccount.name, 'USER');
      await assertTimelineHasRows(page, expect, { action: 'updated', entityType: 'user', titleText: target.email, screenshotName: 'timeline-user-renamed-and-restored' });
    });

    await test.step('Type 300 characters in the actor search field — it keeps only 255', async () => {
      await openTimelineFilter(page);
      await runVerifyActorSearchLengthLimitFlow(page, expect);
      await closeTimelineFilter(page);
    });

    await test.step('The renamed user signs in with the original password — the Settings button is shown', async () => {
      const userPage = await pageAs(target);
      await expect(userPage.getByRole('button', { name: /^(settings|налаштування)$/i })).toBeVisible();
    });
  });

  // === Section 3: Reference Data — Category and city management ===

  test('administrator creates categories and cities — discard in the create form clears it, discard after a save returns to the saved values, a second save updates the category without a duplicate, both categories and both cities are listed, blank name and description are refused under the field', async ({ pageAs, adminAccount, unique, runId }) => {
    const cat1 = taxonData(unique, 'Electronics', 'Електроніка', 'Electronic devices and accessories', 'Електронні пристрої та аксесуари');
    const cat2 = taxonData(unique, 'Vehicles', 'Транспорт', 'Cars, motorcycles and other vehicles', 'Автомобілі, мотоцикли та інший транспорт');
    const city1 = taxonData(unique, 'Lviv', 'Львів', 'Western Ukraine cultural hub', 'Культурний центр Західної України');
    const city2 = taxonData(unique, 'Kyiv', 'Київ', 'Capital of Ukraine', 'Столиця України');
    const tempName = unique('TempCat');
    const page = await pageAs(adminAccount);

    await test.step('Open the Reference Data tab — the list of categories is shown', async () => {
      await openReferenceDataTab(page);
      await screenshot(page, 'reference-data-tab-with-categories');
    });

    await test.step('Fill in the new category form and press discard — the fields clear and Save is disabled', async () => {
      await categoryManagementView(page).getByRole('button', { name: /add new|додати/i }).click();
      await waitForTaxonOverlay(page);
      await fillTaxonLocale(page, 'EN', 'Temp Name', 'Temp description long enough to be valid here');
      const overlay    = categoryOverlay(page);
      const saveBtn    = overlay.getByRole('button', { name: /зберегти|save/i });
      const discardBtn = overlay.getByRole('button', { name: /скинути зміни|discard changes/i });
      await expect(saveBtn).toBeEnabled();
      await expect(discardBtn).toBeEnabled();
      await screenshot(page, 'new-category-form-filled-before-discard');
      await discardBtn.click();
      await expect(saveBtn).toBeDisabled({ timeout: 3000 });
      await expect(taxonLocaleContent(overlay).nth(0).getByRole('textbox', { name: /name|назва/i })).toHaveValue('', { timeout: 3000 });
      await screenshot(page, 'new-category-form-cleared-after-discard');
      await closeTaxonOverlay(page);
    });

    await test.step('Type only spaces in the category name and description — each field says it is required', async () => {
      await categoryManagementView(page).getByRole('button', { name: /add new|додати/i }).click();
      await waitForTaxonOverlay(page);
      const overlay = categoryOverlay(page);
      await expectBlankTranslationRefused(taxonLocaleContent(overlay).nth(0));
      await screenshot(page, 'category-form-blank-name-and-description-refused', taxonLocaleContent(overlay).nth(0).getByText('Description is required'));
      await overlay.getByRole('button', { name: /скинути зміни|discard changes/i }).click();
      await closeTaxonOverlay(page);
    });

    await test.step('Fill in a new category and save it — the form keeps the saved values and Save is disabled', async () => {
      await categoryManagementView(page).getByRole('button', { name: /add new|додати/i }).click();
      await waitForTaxonOverlay(page);
      await fillTaxonLocale(page, 'EN', tempName, 'Temporary category for discard test');
      await fillTaxonLocale(page, 'UK', unique('ТимчасCat'), 'Тимчасова категорія для тесту');
      const saveBtn = categoryOverlay(page).getByRole('button', { name: /зберегти|save/i });
      await saveBtn.click();
      await dismissNotification(page);
      await expect(saveBtn).toBeDisabled({ timeout: 3000 });
      await screenshot(page, 'new-category-form-saved');
    });

    await test.step('Change the saved name and press discard — the saved name comes back and Save is disabled again', async () => {
      const overlay    = categoryOverlay(page);
      const saveBtn    = overlay.getByRole('button', { name: /зберегти|save/i });
      const discardBtn = overlay.getByRole('button', { name: /скинути зміни|discard changes/i });
      // modify after save — then discard must revert to saved values, not empty
      await taxonLocaleContent(overlay).nth(0).getByRole('textbox', { name: /name|назва/i }).fill(`${tempName} MODIFIED`);
      await expect(saveBtn).toBeEnabled({ timeout: 3000 });
      await screenshot(page, 'saved-category-name-changed-before-discard');
      await discardBtn.click();
      await expect(taxonLocaleContent(overlay).nth(0).getByRole('textbox', { name: /name|назва/i }))
        .toHaveValue(tempName, { timeout: 3000 });
      await expect(saveBtn).toBeDisabled({ timeout: 3000 });
      await screenshot(page, 'saved-category-name-back-after-discard');
    });

    await test.step('Change the name again and save — the list shows the updated name and not the old one', async () => {
      const overlay = categoryOverlay(page);
      const saveBtn = overlay.getByRole('button', { name: /зберегти|save/i });
      await taxonLocaleContent(overlay).nth(0).getByRole('textbox', { name: /name|назва/i }).fill(`${tempName} UPDATED`);
      await expect(saveBtn).toBeEnabled({ timeout: 3000 });
      await saveBtn.click();
      await dismissNotification(page);
      await closeTaxonOverlay(page);
      await findTaxons(page, 'category', tempName);
      await expect(taxonRow(page, `${tempName} UPDATED`)).toHaveCount(1);
      await expect(taxonRow(page, tempName)).toHaveCount(0);
      await screenshot(page, 'list-shows-updated-category-name', taxonRow(page, `${tempName} UPDATED`));
    });

    await test.step('Create the first category and search for it — it is listed', async () => {
      await createCategory(page, cat1);
      await findTaxons(page, 'category', cat1.nameEn);
      await expect(taxonRowName(page, cat1.nameEn)).toBeVisible();
      await screenshot(page, 'list-shows-first-category', taxonRowName(page, cat1.nameEn));
    });

    await test.step('Create the second category and search for it — it is listed', async () => {
      await createCategory(page, cat2);
      await findTaxons(page, 'category', cat2.nameEn);
      await expect(taxonRowName(page, cat2.nameEn)).toBeVisible();
      await screenshot(page, 'list-shows-second-category', taxonRowName(page, cat2.nameEn));
    });

    await test.step('Search by the tag of this run — both new categories are listed', async () => {
      await findTaxons(page, 'category', runId);
      await expect(taxonRowName(page, cat1.nameEn)).toBeVisible();
      await expect(taxonRowName(page, cat2.nameEn)).toBeVisible();
      await screenshot(page, 'two-categories-in-list', taxonRowName(page, cat2.nameEn));
    });

    await test.step('Open the Cities list and create two cities — both are listed', async () => {
      await openCitiesSubTab(page);
      await createCity(page, city1);
      await createCity(page, city2);
      await findTaxons(page, 'city', runId);
      await expect(taxonRowName(page, city1.nameEn)).toBeVisible();
      await expect(taxonRowName(page, city2.nameEn)).toBeVisible();
      await screenshot(page, 'two-cities-in-list', taxonRowName(page, city2.nameEn));
    });

    await test.step('Type only spaces in the city name and description — each field says it is required', async () => {
      await cityManagementView(page).getByRole('button', { name: /add new|додати/i }).click();
      await waitForCityOverlay(page);
      const overlay = cityOverlay(page);
      await expectBlankTranslationRefused(taxonLocaleContent(overlay).nth(0));
      await screenshot(page, 'city-form-blank-name-and-description-refused', taxonLocaleContent(overlay).nth(0).getByText('Description is required'));
      await overlay.getByRole('button', { name: /скинути зміни|discard changes/i }).click();
      await closeCityOverlay(page);
    });
  });

  test('administrator edits a category — discard in the edit form, save with activity, restore of the first version, the first breadcrumb link closes straight to the list, timeline shows created and updated entries with all fields', async ({ pageAs, adminAccount, request, unique }) => {
    const cat = taxonData(unique, 'Electronics', 'Електроніка', 'Electronic devices and accessories', 'Електронні пристрої та аксесуари');
    await seedTaxon(request, adminAccount, 'CATEGORY', cat);
    const page = await pageAs(adminAccount);

    await test.step('Open the Reference Data tab and search for the category — it is listed', async () => {
      await openReferenceDataTab(page);
      await findTaxons(page, 'category', cat.nameEn);
      await screenshot(page, 'category-found-in-list', taxonRowName(page, cat.nameEn));
    });

    await test.step('Change the name in the edit form and press discard — the original name comes back and Save is disabled', async () => {
      await openTaxonEdit(page, cat.nameEn);
      const overlay = categoryOverlay(page);
      await expect(taxonLocaleContent(overlay).nth(0).getByRole('textbox', { name: /name|назва/i })).toHaveValue(cat.nameEn);
      await taxonLocaleContent(overlay).nth(0).getByRole('textbox', { name: /name|назва/i }).fill(`${cat.nameEn} MODIFIED`);
      const saveBtn    = overlay.getByRole('button', { name: /зберегти|save/i });
      const discardBtn = overlay.getByRole('button', { name: /скинути зміни|discard changes/i });
      await expect(saveBtn).toBeEnabled();
      await screenshot(page, 'category-name-changed-before-discard');
      await discardBtn.click();
      await expect(taxonLocaleContent(overlay).nth(0).getByRole('textbox', { name: /name|назва/i })).toHaveValue(cat.nameEn);
      await expect(saveBtn).toBeDisabled({ timeout: 3000 });
      await screenshot(page, 'category-name-back-after-discard');
      await closeTaxonOverlay(page);
    });

    await test.step('Change the name and save — the form is saved', async () => {
      await openTaxonEdit(page, cat.nameEn);
      const overlay = categoryOverlay(page);
      await taxonLocaleContent(overlay).nth(0).getByRole('textbox', { name: /name|назва/i }).fill(`${cat.nameEn} v2`);
      const saveBtn = overlay.getByRole('button', { name: /зберегти|save/i });
      await expect(saveBtn).toBeEnabled();
      await saveBtn.click();
      await dismissNotification(page);
      await screenshot(page, 'category-saved-with-new-name');
    });

    await test.step('Open the activity — the update is listed above the creation entry', async () => {
      const activityList = await openEntityActivity(page);
      await expect(activityRow(activityList)).toHaveCount(2, { timeout: 8000 });
      await expect(activityAction(activityRow(activityList).nth(0))).toContainText(/updated|оновлено/i);
      await expect(activityVersion(activityRow(activityList).nth(0))).toContainText('v2');
      await expect(activityVersion(activityRow(activityList).nth(1))).toContainText('v1');
      await screenshot(page, 'category-activity-lists-update-above-creation');
    });

    await test.step('Restore the first version from the activity — the form shows the original name again', async () => {
      const overlay = categoryOverlay(page);
      const v1Row   = activityRow(activityListIn(page)).nth(1);
      await activityRestoreButton(v1Row).click();
      await activityOverlay(page).waitFor({ state: 'hidden', timeout: 8000 });
      await dismissNotification(page);
      // history overlay closes itself, revealing the edit form with the original name
      await expect(taxonLocaleContent(overlay).nth(0).getByRole('textbox', { name: /name|назва/i })).toHaveValue(cat.nameEn);
      await screenshot(page, 'category-form-with-original-name-restored');
    });

    await test.step('Save the restored form — the list shows the original name', async () => {
      const overlay = categoryOverlay(page);
      const saveBtn = overlay.getByRole('button', { name: /зберегти|save/i });
      await expect(saveBtn).toBeEnabled();
      await saveBtn.click();
      await dismissNotification(page);
      await closeTaxonOverlay(page);
      await expect(taxonRowName(page, cat.nameEn)).toBeVisible();
      await screenshot(page, 'list-shows-original-category-name-after-restore', taxonRowName(page, cat.nameEn));
    });

    await test.step('Open the category, press Edit, open the activity and press the first breadcrumb link — the dialog closes straight to the list', async () => {
      await taxonRowName(page, cat.nameEn).click();
      await waitForTaxonOverlay(page);
      await categoryOverlay(page).getByRole('button', { name: /edit|редагувати/i }).first().click();
      await taxonLocaleContent(categoryOverlay(page)).nth(0).getByRole('textbox', { name: /name|назва/i }).waitFor({ timeout: 5000 });
      await expect(breadcrumbBack(categoryOverlay(page))).toHaveCount(2, { timeout: 3000 });
      await openEntityActivity(page);
      await closeOpenEntityActivity(page, 'outer');
      await expect(visibleOverlay(page)).toHaveCount(0);
      await expect(categoryManagementView(page)).toBeVisible();
      await screenshot(page, 'category-list-after-outer-breadcrumb-link');
    });

    await test.step('Open the Timeline of this administrator for categories — the created and updated entries are listed, the update shows all four fields', async () => {
      await openTimelineOf(page, adminAccount.name, 'Category');
      await assertTimelineHasRows(page, expect, { entityType: 'taxon', action: 'created', titleText: cat.nameEn });
      await assertTimelineHasRows(page, expect, { entityType: 'taxon', action: 'updated', titleText: cat.nameEn });

      // all 4 fields are expanded in the diff even when only one changed
      const taxonUpdateRow = timelineRows(page, { action: 'updated', entityType: 'taxon' })
        .filter({ has: feedChanges(page).filter({ hasText: `${cat.nameEn} v2` }) })
        .first();
      const changesDiv = feedChanges(taxonUpdateRow);
      await expect(changesDiv).toContainText('Name (EN)');
      await expect(changesDiv).toContainText('Description (EN)');
      await expect(changesDiv).toContainText('Name (UK)');
      await expect(changesDiv).toContainText('Description (UK)');
      await screenshot(page, 'timeline-lists-created-and-updated-category-with-all-four-fields', changesDiv);
    });
  });

  test('administrator edits a city — save with activity, restore of the first version, the first breadcrumb link closes straight to the list', async ({ pageAs, adminAccount, request, unique }) => {
    const city = taxonData(unique, 'Lviv', 'Львів', 'Western Ukraine cultural hub', 'Культурний центр Західної України');
    await seedTaxon(request, adminAccount, 'CITY', city);
    const page = await pageAs(adminAccount);

    await test.step('Open the Cities list and search for the city — it is listed', async () => {
      await openCitiesSubTab(page);
      await findTaxons(page, 'city', city.nameEn);
      await screenshot(page, 'city-found-in-list', taxonRowName(page, city.nameEn));
    });

    await test.step('Change the city name and save — the form is saved', async () => {
      await openCityEdit(page, city.nameEn);
      const overlay = cityOverlay(page);
      await taxonLocaleContent(overlay).nth(0).getByRole('textbox', { name: /name|назва/i }).fill(`${city.nameEn} v2`);
      const saveBtn = overlay.getByRole('button', { name: /зберегти|save/i });
      await expect(saveBtn).toBeEnabled();
      await saveBtn.click();
      await dismissNotification(page);
      await screenshot(page, 'city-saved-with-new-name');
    });

    await test.step('Open the activity — the update is listed above the creation entry', async () => {
      const activityList = await openEntityActivity(page);
      await expect(activityRow(activityList)).toHaveCount(2, { timeout: 8000 });
      await expect(activityVersion(activityRow(activityList).nth(0))).toContainText('v2');
      await screenshot(page, 'city-activity-lists-update-above-creation');
    });

    await test.step('Restore the first version from the activity — the form shows the original name again', async () => {
      const v1Row = activityRow(activityListIn(page)).nth(1);
      await activityRestoreButton(v1Row).click();
      await activityOverlay(page).waitFor({ state: 'hidden', timeout: 8000 });
      await dismissNotification(page);
      await expect(taxonLocaleContent(cityOverlay(page)).nth(0).getByRole('textbox', { name: /name|назва/i })).toHaveValue(city.nameEn);
      await screenshot(page, 'city-form-with-original-name-restored');
    });

    await test.step('Save the restored form — the list shows the original name', async () => {
      await cityOverlay(page).getByRole('button', { name: /зберегти|save/i }).click();
      await dismissNotification(page);
      await closeCityOverlay(page);
      await expect(taxonRowName(page, city.nameEn)).toBeVisible();
      await screenshot(page, 'list-shows-original-city-name-after-restore', taxonRowName(page, city.nameEn));
    });

    await test.step('Open the city, press Edit, open the activity and press the first breadcrumb link — the dialog closes straight to the list', async () => {
      await taxonRowName(page, city.nameEn).click();
      await waitForCityOverlay(page);
      await cityOverlay(page).getByRole('button', { name: /edit|редагувати/i }).first().click();
      await taxonLocaleContent(cityOverlay(page)).nth(0).getByRole('textbox', { name: /name|назва/i }).waitFor({ timeout: 5000 });
      await expect(breadcrumbBack(cityOverlay(page))).toHaveCount(2, { timeout: 3000 });
      await openEntityActivity(page);
      await closeOpenEntityActivity(page, 'outer');
      await expect(visibleOverlay(page)).toHaveCount(0);
      await expect(cityManagementView(page)).toBeVisible();
      await screenshot(page, 'city-list-after-outer-breadcrumb-link');
    });
  });

  test('administrator deletes and restores a category — advertisement view and activity show it struck through while deleted, deleted and restored entries in the activity', async ({ pageAs, adminAccount, createUser, request, unique }) => {
    const cat = taxonData(unique, 'Electronics', 'Електроніка', 'Electronic devices and accessories', 'Електронні пристрої та аксесуари');
    const categoryId = await seedTaxon(request, adminAccount, 'CATEGORY', cat);
    const owner = await createUser();
    const adTitle = unique('Strikethrough Test Ad');
    const ownerKey = await issueApiKeyViaApi(request, owner);
    await postViaApi(request, ownerKey, '/api/advertisements', {
      title: adTitle,
      description: 'Category strikethrough test advertisement.',
      adKind: 'OFFER',
      categoryIds: [categoryId],
    });
    const page = await pageAs(adminAccount);

    await test.step('Open the Reference Data tab and search for the category — it is listed', async () => {
      await openReferenceDataTab(page);
      await findTaxons(page, 'category', cat.nameEn);
      await screenshot(page, 'category-found-in-list', taxonRowName(page, cat.nameEn));
    });

    await test.step('Delete the category and confirm — it is gone from the active list', async () => {
      const activeRow = taxonRow(page, cat.nameEn).filter({ hasNot: taxonDeletedBadge(page) });
      await activeRow.getByRole('button', { name: /^(delete|видалити)$/i }).click();
      await confirmDeleteDialog(page);
      await dismissNotification(page);
      await expect(page.getByText('Nothing found', { exact: true })).toBeVisible();
      await screenshot(page, 'active-list-empty-after-delete', page.getByText('Nothing found', { exact: true }));
    });

    await test.step('Search under the Deleted state — the category is shown with the deleted badge', async () => {
      await findTaxons(page, 'category', cat.nameEn, 'Deleted');
      await expect(taxonRow(page, cat.nameEn).filter({ has: taxonDeletedBadge(page) })).toBeVisible();
      await screenshot(page, 'deleted-category-shown-with-deleted-badge', taxonRow(page, cat.nameEn));
    });

    await test.step('Find the advertisement in the Advertisements list — its card is shown', async () => {
      await page.getByRole('tab', { name: /Advertisements|Оголошення/i }).first().click();
      await runOpenFilterPanelFlow(page, expect);
      await runFillTitleFilterFlow(page, adTitle);
      await runApplyFilterFlow(page, expect);
    });

    await test.step('Open the advertisement — the deleted category is shown struck through, not dropped or shown as a bare number', async () => {
      const adOverlay = await openCardOverlay(page, cardByTitle(page, adTitle));
      await assertViewOverlayHasDeletedCategory(page, expect, adOverlay, cat.nameEn);
      await screenshot(page, 'advertisement-view-shows-deleted-category-struck-through', adOverlay.getByRole('list', { name: /^(categories|категорії)$/i }).getByRole('listitem').filter({ hasText: cat.nameEn }));
    });

    await test.step('Open the advertisement activity — the change shows the deleted category struck through', async () => {
      const adOverlay = advertisementOverlay(page);
      await switchToEditMode(page, adOverlay);
      const adActivityList = await openActivityTab(adOverlay);
      const catChangeRow = activityRow(adActivityList).filter({ hasText: cat.nameEn }).first();
      await assertActivityDiffHasStruckThroughCategory(page, expect, activityChanges(catChangeRow), cat.nameEn);
      await screenshot(page, 'advertisement-activity-shows-deleted-category-struck-through', activityChanges(catChangeRow).getByRole('deletion').filter({ hasText: cat.nameEn }));
      await closeOverlayToList(page, adOverlay);
    });

    await test.step('Restore the category from the Deleted state — it leaves the deleted list', async () => {
      await openReferenceDataTab(page);
      await findTaxons(page, 'category', cat.nameEn, 'Deleted');
      await taxonRow(page, cat.nameEn).getByRole('button', { name: /^(restore|відновити)$/i }).click();
      await dismissNotification(page);
      await expect(taxonRow(page, cat.nameEn)).toHaveCount(0);
      await screenshot(page, 'deleted-list-empty-after-restore');
    });

    await test.step('Search among the active categories — the restored category is listed without the deleted badge', async () => {
      await clearTaxonFilter(page, 'category');
      await findTaxons(page, 'category', cat.nameEn);
      await expect(taxonRow(page, cat.nameEn)).toBeVisible();
      await expect(taxonDeletedBadge(taxonRow(page, cat.nameEn))).toHaveCount(0);
      await screenshot(page, 'restored-category-listed-without-deleted-badge', taxonRow(page, cat.nameEn));
    });

    await test.step('Open the category and its activity — the deleted and restored entries are listed', async () => {
      await openTaxonEdit(page, cat.nameEn);
      const activityList = await openEntityActivity(page);
      await expect(
        activityRow(activityList)
          .filter({ has: activityAction(page, 'deleted') })
          .first()
      ).toBeVisible();
      await expect(
        activityRow(activityList)
          .filter({ has: activityAction(page, 'restored') })
          .first()
      ).toBeVisible();
      await screenshot(page, 'category-activity-lists-deleted-and-restored-entries');
      await closeTaxonOverlay(page);
    });
  });

  test('administrator opens an advertisement with markup in the title — the title is shown as text in the activity, no element is added, no script runs', async ({ pageAs, adminAccount, createUser, request, unique }) => {
    const cat = taxonData(unique, 'Electronics', 'Електроніка', 'Electronic devices and accessories', 'Електронні пристрої та аксесуари');
    const categoryId = await seedTaxon(request, adminAccount, 'CATEGORY', cat);
    const owner = await createUser();
    const ownerKey = await issueApiKeyViaApi(request, owner);
    const page = await pageAs(adminAccount);
    const markupTitle = `${unique('Markup Title')} <img src=x onerror=window.__xssFired=true>`;
    await postViaApi(request, ownerKey, '/api/advertisements', {
      title: markupTitle,
      description: 'Markup title advertisement.',
      adKind: 'OFFER',
      categoryIds: [categoryId],
    });

    await test.step('Reload the site and search the advertisement list by the title with markup — the card is found', async () => {
      await page.reload();
      await page.getByRole('tab', { name: /Advertisements|Оголошення/i }).first().click();
      await runOpenFilterPanelFlow(page, expect);
      await runFillTitleFilterFlow(page, markupTitle);
      await runApplyFilterFlow(page, expect);
    });

    await test.step('Open the advertisement — its view is shown', async () => {
      await openCardOverlay(page, cardByTitle(page, markupTitle), 'advertisement-with-markup-title');
    });

    await test.step('Open the advertisement activity — the markup is shown as plain text, no picture element is added and no script runs', async () => {
      const markupOverlay = advertisementOverlay(page);
      await switchToEditMode(page, markupOverlay);
      const markupActivityList = await openActivityTab(markupOverlay);
      await expect(markupActivityList.getByText('<img src=x onerror=').first()).toBeVisible();
      await expect(markupActivityList.getByRole('img')).toHaveCount(0);
      expect(await page.evaluate(() => window.__xssFired)).toBeUndefined();
      await screenshot(page, 'activity-shows-markup-title-as-plain-text', markupActivityList.getByText('<img src=x onerror=').first());
      await closeOverlayToList(page, markupOverlay);
    });
  });

  test('administrator browses cities — pages, name filter in either language, state filter, created period, name sort, filter kept after a delete empties a page, refresh offer, own page size', async ({ pageAs, createUser, request, unique }) => {
    const admin = await createUser({ role: 'ADMIN' });
    const prefix = unique('Paged');
    const ukPrefix = unique('Сторінка');
    const cities = Array.from({ length: 21 }, (_, i) => String(i + 1).padStart(2, '0')).map(n => ({
      nameEn: `${prefix} ${n}`, descriptionEn: 'Paged city', nameUk: `${ukPrefix} ${n}`, descriptionUk: 'Місто для сторінок',
    }));
    const key = await issueApiKeyViaApi(request, admin);
    await seedTaxonsViaApi(request, key, 'CITY', cities);
    const page = await pageAs(admin);
    let view;
    const rowName = n => view.getByText(`${prefix} ${n}`, { exact: true });

    await test.step('Open the Cities list and search for the new cities — the first page shows 20 of 21', async () => {
      await openCitiesSubTab(page);
      view = await findTaxons(page, 'city', prefix);
      await expect(view.getByText('1–20 of 21 records')).toBeVisible({ timeout: 8000 });
      await expect(rowName('21')).toHaveCount(0);
      await screenshot(page, 'cities-first-page', view.getByText('1–20 of 21 records'));
    });

    await test.step('Go to the next page — the last city is on the second page', async () => {
      await goToNextPage(page);
      await expect(view.getByText('21–21 of 21 records')).toBeVisible();
      await expect(rowName('21')).toBeVisible();
      await screenshot(page, 'cities-second-page-with-last-city', rowName('21'));
    });

    await test.step('Delete the only city of the second page — the first page is shown and the filter is kept', async () => {
      await taxonRow(page, `${prefix} 21`).getByRole('button', { name: /^delete$/i }).click();
      await page.getByRole('alertdialog').or(page.getByRole('dialog')).getByRole('button', { name: /^delete$/i }).click();
      await closeNotification(page);
      await expect(view.getByText('1–20 of 20 records')).toBeVisible({ timeout: 8000 });
      await expect(rowName('01')).toBeVisible();
      await screenshot(page, 'cities-first-page-after-delete', view.getByText('1–20 of 20 records'));
    });

    await test.step('Search under the Deleted state — only the deleted city is shown', async () => {
      await findTaxons(page, 'city', prefix, 'Deleted');
      await expect(view.getByText('1–1 of 1 records')).toBeVisible();
      await expect(rowName('21')).toBeVisible();
      await screenshot(page, 'deleted-state-shows-only-deleted-city', rowName('21'));
    });

    await test.step('Search under the All state — every city is shown', async () => {
      await findTaxons(page, 'city', prefix, 'All');
      await expect(view.getByText('1–20 of 21 records')).toBeVisible();
      await screenshot(page, 'all-state-shows-every-city', view.getByText('1–20 of 21 records'));
    });

    await test.step('Search by a Ukrainian name — the city is found', async () => {
      await clearTaxonFilter(page, 'city');
      await findTaxons(page, 'city', `${ukPrefix} 07`);
      await expect(view.getByText('1–1 of 1 records')).toBeVisible();
      await expect(rowName('07')).toBeVisible();
      await screenshot(page, 'ukrainian-name-finds-one-city', rowName('07'));
    });

    await test.step('Search by a name nothing has — the list says nothing was found', async () => {
      await findTaxons(page, 'city', `${prefix} missing`);
      await expect(view.getByText('Nothing found', { exact: true })).toBeVisible();
      await screenshot(page, 'unknown-name-finds-nothing', view.getByText('Nothing found', { exact: true }));
    });

    await test.step('Set a created period in the past — nothing is found', async () => {
      await findTaxons(page, 'city', prefix);
      const block = 'city-query-block';
      const day = offset => new Date(Date.now() + offset * 86400000).toISOString().slice(0, 10);
      await setDateRange(page, block, 'created', day(-30), day(-20));
      await applyFilter(page, block);
      await expect(view.getByText('Nothing found', { exact: true })).toBeVisible();
      await screenshot(page, 'past-created-period-finds-nothing', view.getByText('Nothing found', { exact: true }));
    });

    await test.step('Set a created period around today — all 20 active cities are found', async () => {
      const block = 'city-query-block';
      const day = offset => new Date(Date.now() + offset * 86400000).toISOString().slice(0, 10);
      await setDateRange(page, block, 'created', day(-1), day(1));
      await applyFilter(page, block);
      await expect(view.getByText('1–20 of 20 records')).toBeVisible();
      await screenshot(page, 'created-period-around-today-finds-all-cities', view.getByText('1–20 of 20 records'));
    });

    await test.step('Set a created period that starts after it ends — it is not applied and all 20 cities stay', async () => {
      const block = 'city-query-block';
      const day = offset => new Date(Date.now() + offset * 86400000).toISOString().slice(0, 10);
      await setDateRange(page, block, 'created', day(1), day(-5));
      await applyFilter(page, block);
      await expect(view.getByText('1–20 of 20 records')).toBeVisible();
      await screenshot(page, 'created-period-start-after-end-is-not-applied', view.getByText('1–20 of 20 records'));
      await clearTaxonFilter(page, 'city');
    });

    await test.step('Sort by name in reverse — the last name comes first', async () => {
      await findTaxons(page, 'city', prefix);
      await clickSort(page, 'city-query-block', 'Name');
      const firstCity = view.getByRole('button', { name: new RegExp(`^${prefix} \\d\\d$`) }).first();
      await expect(firstCity).toHaveText(`${prefix} 20`);
      await screenshot(page, 'cities-sorted-by-name-in-reverse', firstCity);
    });

    await test.step('Add a city from outside while a form is open and close the form — a refresh offer appears and the list is unchanged', async () => {
      await findTaxons(page, 'city', prefix);
      await taxonRow(page, `${prefix} 01`).getByRole('button', { name: /^edit$/i }).click();
      await waitForCityOverlay(page);
      await seedTaxonsViaApi(request, key, 'CITY', [{ nameEn: `${prefix} 22`, descriptionEn: 'Added meanwhile', nameUk: `${ukPrefix} 22`, descriptionUk: 'Додане тим часом' }]);
      await closeCityOverlay(page);
      const refresh = view.getByRole('button', { name: /new changes available/i });
      await expect(refresh).toBeVisible();
      await expect(view.getByText('1–20 of 20 records')).toBeVisible();
      await screenshot(page, 'refresh-offer-shown-after-closing-the-form', refresh);
    });

    await test.step('Press the refresh offer — the list returns to the first page with the new city counted', async () => {
      const refresh = view.getByRole('button', { name: /new changes available/i });
      await refresh.click();
      await expect(view.getByText('1–20 of 21 records')).toBeVisible();
      await expect(refresh).toBeHidden();
      await screenshot(page, 'list-refreshed-with-new-city', view.getByText('1–20 of 21 records'));
    });

    await test.step('Set the own page size to 5 — the list shows five cities a page', async () => {
      await setPageSize(page, 'taxon', 5);
      await expect(view.getByText('1–5 of 21 records')).toBeVisible({ timeout: 8000 });
      await screenshot(page, 'cities-with-own-page-size-of-five', view.getByText('1–5 of 21 records'));
    });
  });

  test('Ukrainian administrator browses categories — names in Ukrainian alphabet order, reverse order, name filter by an English part, the API list in the same order', async ({ pageAs, createUser, request, unique }) => {
    const admin = await createUser({ role: 'ADMIN', locale: 'uk' });
    const ukToken = unique('Алфавіт');
    const enToken = unique('Alphabet');
    const entries = [
      { uk: 'Яблуко', en: 'Apple' }, { uk: 'Їжа', en: 'Food' }, { uk: 'Ґанок', en: 'Garden' }, { uk: 'Авто', en: 'Auto' },
      { uk: 'Інструменти', en: 'Tools' }, { uk: 'Єдиноріг', en: 'Unicorn' }, { uk: 'Гараж', en: 'Garage' },
    ];
    const key = await issueApiKeyViaApi(request, admin);
    await seedTaxonsViaApi(request, key, 'CATEGORY', entries.map(entry => ({
      nameEn: `${enToken} ${entry.en}`, descriptionEn: 'Alphabet category',
      nameUk: `${ukToken} ${entry.uk}`, descriptionUk: 'Категорія для алфавіту',
    })));
    const ukrainianOrder = ['Авто', 'Гараж', 'Ґанок', 'Єдиноріг', 'Інструменти', 'Їжа', 'Яблуко'].map(word => `${ukToken} ${word}`);
    const page = await pageAs(admin);
    let names;

    await test.step('Open the Reference Data tab and search for the categories — the names are in the order of the Ukrainian alphabet', async () => {
      await openReferenceDataTab(page);
      const view = await findTaxons(page, 'category', ukToken);
      names = taxonRows(view);
      await expect(names).toContainText(ukrainianOrder, { timeout: 8000 });
      await screenshot(page, 'categories-in-ukrainian-alphabet-order', names.first());
    });

    await test.step('Sort by name in reverse — the names are in the reverse order', async () => {
      await clickSort(page, 'category-query-block', /Name|Назва/);
      await expect(names).toContainText([...ukrainianOrder].reverse(), { timeout: 8000 });
      await screenshot(page, 'categories-in-reverse-order', names.first());
    });

    await test.step('Filter by an English part of a name — the entry is found and shown in Ukrainian', async () => {
      await findTaxons(page, 'category', `${enToken} Auto`);
      await expect(names).toHaveCount(1, { timeout: 8000 });
      await expect(names).toContainText([`${ukToken} Авто`], { timeout: 8000 });
      await screenshot(page, 'english-part-finds-category-shown-in-ukrainian', names.first());
    });

    await test.step('Ask the API for the list of categories — it shows the same order', async () => {
      const response = await request.get('/api/taxons?type=CATEGORY&locale=uk');
      expect(response.status()).toBe(200);
      const own = (await response.json()).map(taxon => taxon.name).filter(name => name.startsWith(ukToken));
      expect(own).toEqual(ukrainianOrder);
    });
  });

  test('Ukrainian administrator creates and edits a city — create, then two saves in one edit form, each showing the Ukrainian name', async ({ pageAs, createUser, unique }) => {
    const admin = await createUser({ role: 'ADMIN', locale: 'uk' });
    const nameUk = unique('Місто');
    const nameEn = unique('City');
    const editedUk = `${nameUk} змінене`;
    const editedAgainUk = `${nameUk} змінене ще раз`;
    const page = await pageAs(admin);

    await test.step('Open the Cities list, create a city and search for it — the row shows the Ukrainian name', async () => {
      await openCitiesSubTab(page);
      await createCity(page, { nameEn, descEn: 'Created in Ukrainian', nameUk, descUk: 'Створено українською' });
      await findTaxons(page, 'city', nameUk);
      await expect(taxonRowName(page, nameUk)).toBeVisible({ timeout: 8000 });
      await screenshot(page, 'new-city-listed-with-ukrainian-name', taxonRowName(page, nameUk));
    });

    await test.step('Open the city, change the Ukrainian name and save — the form is saved', async () => {
      await openCityEdit(page, nameUk);
      await fillCityLocale(page, 'UK', editedUk, 'Змінено один раз');
      await saveCityForm(page);
      await screenshot(page, 'city-form-after-first-save');
    });

    await test.step('Change the Ukrainian name again and save — the second save succeeds too', async () => {
      await fillCityLocale(page, 'UK', editedAgainUk, 'Змінено двічі');
      await saveCityForm(page);
      await screenshot(page, 'city-form-after-second-save');
    });

    await test.step('Close the form and search again — the row shows the last name and not the first', async () => {
      await closeCityOverlay(page);
      await findTaxons(page, 'city', nameUk);
      await expect(taxonRowName(page, editedAgainUk)).toBeVisible({ timeout: 8000 });
      await expect(taxonRowName(page, nameUk)).toHaveCount(0);
      await screenshot(page, 'city-listed-with-last-ukrainian-name', taxonRowName(page, editedAgainUk));
    });
  });

  test('administrator switches to Ukrainian on the Reference Data tab — the same categories in English order, then in Ukrainian order, the filter by an English part finds the entries shown in Ukrainian', async ({ pageAs, createUser, request, unique }) => {
    const admin = await createUser({ role: 'ADMIN' });
    const ukToken = unique('Порядок');
    const enToken = unique('Order');
    const key = await issueApiKeyViaApi(request, admin);
    await seedTaxonsViaApi(request, key, 'CATEGORY', [
      { nameEn: `${enToken} Apple`, descriptionEn: 'Order category', nameUk: `${ukToken} Яблуко`, descriptionUk: 'Категорія для порядку' },
      { nameEn: `${enToken} Zebra`, descriptionEn: 'Order category', nameUk: `${ukToken} Авто`, descriptionUk: 'Категорія для порядку' },
      { nameEn: `${enToken} Mango`, descriptionEn: 'Order category', nameUk: `${ukToken} Гараж`, descriptionUk: 'Категорія для порядку' },
    ]);
    const page = await pageAs(admin);

    await test.step('Open the Reference Data tab with the English interface — the English names are in the English order', async () => {
      await openReferenceDataTab(page);
      const view = await findTaxons(page, 'category', enToken);
      await expect(taxonRows(view)).toContainText([`${enToken} Apple`, `${enToken} Mango`, `${enToken} Zebra`], { timeout: 8000 });
      await screenshot(page, 'categories-in-english-order', taxonRows(view).first());
    });

    await test.step('Switch the interface to Ukrainian — the tabs are in Ukrainian', async () => {
      await runSwitchToUkrainianLoggedInFlow(page, expect);
    });

    await test.step('Open the Reference Data tab and search for the categories — the Ukrainian names are in the Ukrainian order', async () => {
      await openReferenceDataTab(page);
      const view = await findTaxons(page, 'category', ukToken);
      await expect(taxonRows(view)).toContainText([`${ukToken} Авто`, `${ukToken} Гараж`, `${ukToken} Яблуко`], { timeout: 8000 });
      await screenshot(page, 'categories-in-ukrainian-order-after-switch', taxonRows(view).first());
    });

    await test.step('Filter by an English part shared by all three — all three are found and shown in Ukrainian', async () => {
      const all = await findTaxons(page, 'category', enToken);
      await expect(taxonRows(all)).toContainText([`${ukToken} Авто`, `${ukToken} Гараж`, `${ukToken} Яблуко`], { timeout: 8000 });
      await screenshot(page, 'english-part-finds-three-categories-shown-in-ukrainian', taxonRows(all).first());
    });

    await test.step('Filter by the full English name of one category — only that one is found, shown in Ukrainian', async () => {
      const one = await findTaxons(page, 'category', `${enToken} Zebra`);
      await expect(taxonRows(one)).toHaveCount(1, { timeout: 8000 });
      await expect(taxonRows(one)).toContainText([`${ukToken} Авто`], { timeout: 8000 });
      await screenshot(page, 'english-name-finds-one-category-shown-in-ukrainian', taxonRows(one).first());
    });
  });
});

// ─── Boundary: max-content users (PW_FULL only) ──────────────────────────────

/** Builds a user whose name is exactly 100 characters and whose e-mail is at its maximum length, both unique to this run. */
function maxBoundaryUser(unique, kind) {
  const token = unique('m').replace(/\W/g, '').toLowerCase();
  const name = `${unique('MaxBoundary')} ${'BoundaryUserNameForValidationTest'.repeat(3)}`.substring(0, 100);
  const domain = [`max-domain-seg1-${'0'.repeat(47)}`, `max-domain-seg2-${'0'.repeat(47)}`, `max-domain-seg3-${'0'.repeat(45)}`].join('.');
  return { name, email: `max-boundary-${kind}-${token.padEnd(48, '0')}@${domain}`, password: 'password' };
}

test.describe('Max-boundary users', () => {
  test.skip(!process.env.PW_FULL, 'Skipped by default — run with --full for boundary tests');

  for (const [kind, label] of [['en', 'first'], ['uk', 'second']]) {
    test(`a user with the longest values signs up (${label} account) — 100-character name accepted, the administrator finds the user with the full name and a creation entry in the activity`, async ({ page, pageAs, adminAccount, unique }) => {
      const user = maxBoundaryUser(unique, kind);
      expect(user.name).toHaveLength(100);

      await test.step('Sign up with the 100-character name and the longest e-mail, sign in and log out — each page is shown', async () => {
        await page.goto('/');
        await runSignUpFlow(page, expect, user);
      });

      const adminPage = await pageAs(adminAccount);

      await test.step('Open the Users tab — the list of users is shown', async () => {
        await runNavigateToUsersTabFlow(adminPage, expect);
      });

      await test.step('Open the new user from the Users list — the edit form shows the full 100-character name', async () => {
        await runOpenUserEditViaListFlow(adminPage, user.email, user.name);
        const nameInput = accountOverlay(adminPage).getByRole('textbox').first();
        await expect(nameInput).toHaveValue(user.name);
      });

      await test.step('Open the activity — the creation entry is listed', async () => {
        const activityList = await openEntityActivity(adminPage);
        await expect(activityAction(activityList, 'created').first()).toBeVisible();
        await screenshot(adminPage, 'user-activity-lists-creation-entry', activityAction(activityList, 'created').first());
        await closeUserOverlay(adminPage);
        await clearUserFilter(adminPage);
      });
    });
  }
});
