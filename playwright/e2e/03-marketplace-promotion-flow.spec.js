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
 *   - "adminEn promotes a user to MODERATOR -- ...": edit via View -> activity (v2 updated role, v1
 *     created) -> role badge in view -> grid badge -> outer breadcrumb -> timeline check.
 *   - "adminEn promotes a second user to MODERATOR -- ...": same promotion on another user, timeline check.
 *   - "adminEn promotes a user to ADMIN -- ...": same promotion to ADMIN, timeline check.
 *   - "user logs in for the first time in English -- ...": login (EN) -> switch to Ukrainian -> logout
 *     -> relogin shows Ukrainian tabs.
 *   - "adminEn renames a user -- ...": rename -> grid (new name) -> activity (updated, restore button)
 *     -> a moderator opens the same account from the grid: the history lists the new name and has no
 *     restore button -> restore -> activity (restore entry) -> grid (original name) -> timeline check
 *     -> the actor picker's search field keeps 255 of 300 typed characters -> the user logs in with
 *     the original password.
 *   - "adminEn creates categories and cities -- ...": discard in create, discard after save, a second
 *     save updates the created category without a duplicate, two categories and two cities in their lists.
 *   - "adminEn edits a category -- ...": discard in edit, save with activity v2, restore from v1,
 *     outer breadcrumb, timeline created/updated entries with all 4 fields in the diff.
 *   - "adminEn edits a city -- ...": save with activity v2, restore from v1, outer breadcrumb.
 *   - "adminEn deletes and restores a category -- ...": delete, struck-through chip in an
 *     advertisement's view and activity diff, restore, deleted and restored events in activity, a title
 *     with markup shown as text in the activity diff.
 *   - "adminEn browses cities -- ...": 21 cities in two pages sorted by name, delete the only entry of page
 *     two, state filter, a Ukrainian name, created period, name sort reversed, a refresh offer after another
 *     entry was added, and the own page size of 5.
 *   - "Ukrainian administrator browses categories -- ...": names in Ukrainian in the order of the Ukrainian
 *     alphabet, the reverse order, the name filter by an English part of a name, the API list in the same order.
 *   - "Ukrainian administrator creates and edits a city -- ...": create, then two saves in one edit form, each
 *     showing the Ukrainian name.
 *   - "administrator switches to Ukrainian on the Reference Data tab -- ...": the same categories in the English
 *     order, then in the Ukrainian order after the switch, and the filter by an English part still finding them.
 *   - boundary (PW_FULL): "maxEn/maxUk signs up -- 100-char name accepted, ...".
 * Usage: run via the Playwright test runner -- `bash playwright/run.sh 03-marketplace-
 *   promotion-flow --ux` (runs alone or with any other spec), or as part of the full e2e suite
 *   (`bash playwright/run.sh e2e --ux`). The boundary describe block additionally needs
 *   `--full` (sets PW_FULL) to run.
 * Uses: @playwright/test.
 * Env: PW_FULL -- when unset/falsy, the 'Max-boundary users' describe block is skipped entirely.
 * Input: ./_fixtures (test, expect, unique, createUser, adminAccount, pageAs, request),
 *   ./_helpers (screenshot, closeNotification, notification, visibleOverlay), ./_flows/auth.flow, ./_flows/language-switch.flow,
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
const { screenshot, closeNotification, notification, visibleOverlay } = require('./_helpers');
const { runFillLoginFormFlow, runSubmitLoginFlow, runLogoutFlow } = require('./_flows/auth.flow');
const { runSwitchToUkrainianLoggedInFlow } = require('./_flows/language-switch.flow');
const { runNavigateToUsersTabFlow, runPromoteUserFlow, runOpenUserEditViaListFlow, runOpenUserEditViaViewFlow, runFillUserRoleFlow, runSaveUserEditFlow, clearUserFilter, closeUserOverlay, closeUserOverlayFromEdit, runVerifyOuterLinkClosesToListFlow, userGridName } = require('./_flows/user-management.flow');
const { openTimelineTab, openTimelineFilter, closeTimelineFilter, fillEntityType, fillActorPicker, runVerifyActorSearchLengthLimitFlow, assertTimelineHasRows, timelineRows, TIMELINE_BLOCK } = require('./_flows/timeline.flow');
const { applyFilter, clickSort, goToNextPage, setDateRange } = require('./_flows/filter.flow');
const { setPageSize } = require('./_flows/settings.flow');
const { runSignUpFlow } = require('./_flows/signup.flow');
const { issueApiKeyViaApi, postViaApi, seedTaxonsViaApi } = require('./_flows/seed.flow');
const { cardByTitle, openCardOverlay, switchToEditMode, openActivityTab, closeOverlayToList } = require('./_flows/advertisement.flow');
const { runOpenFilterPanelFlow, runFillTitleFilterFlow, runApplyFilterFlow } = require('./_flows/advertisement-filter.flow');
const { openReferenceDataTab, findTaxons, clearTaxonFilter, assertViewOverlayHasDeletedCategory, assertActivityDiffHasStruckThroughCategory, taxonLocaleContent, taxonRowName, categoryOverlay, categoryManagementView } = require('./_flows/category.flow');
const { openCitiesSubTab, cityOverlay, cityManagementView } = require('./_flows/city.flow');
const { openEntityActivity, closeEntityActivity, activityRow, activityVersion, activityChanges, activityAction, activityOverlay, activityRestoreButton } = require('./_flows/entity-activity.flow');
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

// Section 3 helpers — taxon management
async function waitForTaxonOverlay(page) {
  await page.locator('.category-overlay.overlay--visible').waitFor({ timeout: 8000 });
}

async function closeTaxonOverlay(page) {
  await closeEntityActivity(page);
  await categoryOverlay(page).getByRole('button', { name: /cancel|скасувати/i }).click();
  await page.locator('.category-overlay.overlay--visible').waitFor({ state: 'hidden', timeout: 8000 });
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
  await expect(notification(page)).toBeVisible({ timeout: 5000 });
  await closeNotification(page);
  await closeTaxonOverlay(page);
}

function taxonRow(page, name) {
  return page.locator('.taxon-row-wrapper')
    .filter({ has: taxonRowName(page, { hasText: exactText(name) }) });
}

async function openTaxonEdit(page, name) {
  await taxonRow(page, name).getByRole('button', { name: /^(edit|редагувати)$/i }).click();
  await waitForTaxonOverlay(page);
  await expect(page.locator('.category-overlay .overlay__breadcrumb-back')).toHaveCount(1, { timeout: 3000 });
}

// Section 3 helpers — city management (mirrors taxon helpers above, scoped to the Cities sub-tab)
async function waitForCityOverlay(page) {
  await page.locator('.city-overlay.overlay--visible').waitFor({ timeout: 8000 });
}

async function closeCityOverlay(page) {
  await closeEntityActivity(page);
  await cityOverlay(page).getByRole('button', { name: /cancel|скасувати/i }).click();
  await page.locator('.city-overlay.overlay--visible').waitFor({ state: 'hidden', timeout: 8000 });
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
  await expect(notification(page)).toBeVisible({ timeout: 5000 });
  await closeNotification(page);
}

async function createCity(page, { nameEn, descEn, nameUk, descUk }) {
  await cityManagementView(page).getByRole('button', { name: /add new|додати/i }).click();
  await waitForCityOverlay(page);
  await fillCityLocale(page, 'EN', nameEn, descEn);
  await fillCityLocale(page, 'UK', nameUk, descUk);
  await saveCityForm(page);
  await closeCityOverlay(page);
}

function cityRowName(page, name) {
  return page.locator('.city-management-view .taxon-row-name', { hasText: exactText(name) });
}

async function openCityEdit(page, name) {
  await page.locator('.city-management-view .taxon-row-wrapper')
    .filter({ has: taxonRowName(page, { hasText: exactText(name) }) })
    .getByRole('button', { name: /^(edit|редагувати)$/i })
    .click();
  await waitForCityOverlay(page);
  await expect(page.locator('.city-overlay .overlay__breadcrumb-back')).toHaveCount(1, { timeout: 3000 });
}

test.describe('Promotion flow', () => {

  // === Section 1: Role promotion ===

  test('adminEn promotes a user to MODERATOR — activity shows updated role, role badge in view and grid, outer breadcrumb link closes directly to list, timeline check', async ({ pageAs, adminAccount, createUser }) => {
    test.setTimeout(LONG_TEST_TIMEOUT);
    const target = await createUser();
    const page = await pageAs(adminAccount);

    await runNavigateToUsersTabFlow(page, expect);
    await runPromoteUserFlow(page, expect, target, { role: 'MODERATOR' });
    await runVerifyOuterLinkClosesToListFlow(page, expect, target.email, target.name);
    await openTimelineOf(page, adminAccount.name, 'USER');
    await assertTimelineHasRows(page, expect, { action: 'updated', entityType: 'user', titleText: target.email, screenshotName: 'timeline-moderatoruk-promoted' });
  });

  test('adminEn promotes a second user to MODERATOR — activity shows updated role, role badge in view and grid, timeline check', async ({ pageAs, adminAccount, createUser }) => {
    test.setTimeout(LONG_TEST_TIMEOUT);
    const target = await createUser();
    const page = await pageAs(adminAccount);

    await runNavigateToUsersTabFlow(page, expect);
    await runPromoteUserFlow(page, expect, target, { role: 'MODERATOR' });
    await openTimelineOf(page, adminAccount.name, 'USER');
    await assertTimelineHasRows(page, expect, { action: 'updated', entityType: 'user', titleText: target.email, screenshotName: 'timeline-moderatoren-promoted' });
  });

  test('adminEn promotes a user to ADMIN — activity shows updated role, role badge in view and grid, timeline check', async ({ pageAs, adminAccount, createUser }) => {
    test.setTimeout(LONG_TEST_TIMEOUT);
    const target = await createUser();
    const page = await pageAs(adminAccount);

    await runNavigateToUsersTabFlow(page, expect);
    await runPromoteUserFlow(page, expect, target, { role: 'ADMIN' });
    await openTimelineOf(page, adminAccount.name, 'USER');
    await assertTimelineHasRows(page, expect, { action: 'updated', entityType: 'user', titleText: target.email, screenshotName: 'timeline-adminuk-promoted' });
  });

  // === Section 2: User locale ===

  test('user logs in for the first time in English — switches to Ukrainian, logs out, relogin keeps Ukrainian', async ({ page, createUser }) => {
    const user = await createUser();
    await page.goto('/');

    await test.step('first login in English, switch to Ukrainian, logout', async () => {
      await runFillLoginFormFlow(page, user);
      await runSubmitLoginFlow(page, expect, user);
      await runSwitchToUkrainianLoggedInFlow(page, expect);
      await runLogoutFlow(page, expect);
    });

    await test.step('relogin shows the Ukrainian locale', async () => {
      await runFillLoginFormFlow(page, user);
      await runSubmitLoginFlow(page, expect, { ...user, locale: 'uk' });
      await runLogoutFlow(page, expect);
    });
  });

  // === Section 2b: Cross-actor user edit ===

  test('adminEn renames a user — activity diff, grid updated, a moderator sees the history with no restore button, restore reverts name, timeline check, actor search keeps 255 characters, user relogin after edit', async ({ pageAs, adminAccount, moderatorAccount, createUser, unique }) => {
    test.setTimeout(LONG_TEST_TIMEOUT);
    const target = await createUser();
    const originalName = target.name;
    const editedName = unique('AdminCrossEdit');
    const page = await pageAs(adminAccount);

    await runNavigateToUsersTabFlow(page, expect);

    await test.step('admin renames the user — grid reflects new name', async () => {
      await runOpenUserEditViaListFlow(page, target.email, originalName);
      await runFillUserRoleFlow(page, { name: editedName });
      await runSaveUserEditFlow(page, expect, 'cross-actor');
      await closeUserOverlay(page);
      await expect(userGridName(page).filter({ hasText: editedName })).toHaveCount(1, { timeout: 5000 });
      await screenshot(page, 'cross-actor-01-user-renamed');
      await clearUserFilter(page);
    });

    await test.step('cross-actor edit visible in the user profile activity', async () => {
      await runOpenUserEditViaViewFlow(page, target.email, editedName);
      const activityList = await openEntityActivity(page, '.user-history-button');
      const latestRow = activityRow(activityList).nth(0);
      await expect(activityAction(latestRow)).toContainText(/updated|оновлено/i);
      await expect(activityChanges(latestRow)).toContainText(editedName);
      await expect(activityRestoreButton(activityList).first()).toBeVisible({ timeout: 5000 });
      await expect(activityList.getByRole('button', { name: /restore this version|відновити цю версію/i }).first()).toBeVisible();
      await screenshot(page, 'cross-actor-02-profile-activity');
    });

    await test.step('a moderator opens the same account from the Users grid — the history lists the new name and offers no restore', async () => {
      const moderatorPage = await pageAs(moderatorAccount);
      await runNavigateToUsersTabFlow(moderatorPage, expect);
      await runOpenUserEditViaListFlow(moderatorPage, target.email, editedName);
      const moderatorActivity = await openEntityActivity(moderatorPage, '.user-history-button');
      await expect(moderatorActivity.getByText(editedName).first()).toBeVisible({ timeout: 5000 });
      await expect(moderatorActivity.getByRole('button', { name: /restore this version|відновити цю версію/i })).toHaveCount(0);
      await screenshot(moderatorPage, 'cross-actor-02b-moderator-activity-no-restore');
    });

    await test.step('restore reverts name — activity records restore entry', async () => {
      await activityRestoreButton(page.locator('.entity-activity-overlay .entity-activity-list')).first().click();
      await activityOverlay(page).waitFor({ state: 'hidden', timeout: 8000 });
      await runSaveUserEditFlow(page, expect, 'cross-actor-restore');
      const activityList = await openEntityActivity(page, '.user-history-button');
      const rowCount = await activityRow(activityList).count();
      expect(rowCount).toBeGreaterThanOrEqual(2);
      await expect(activityChanges(activityRow(activityList).nth(0))).toContainText(originalName);
      await screenshot(page, 'cross-actor-03-activity-after-restore');
      await closeUserOverlayFromEdit(page);
    });

    await test.step('grid shows original name after restore', async () => {
      await expect(userGridName(page).filter({ hasText: editedName })).toHaveCount(0, { timeout: 5000 });
      await expect(userGridName(page).filter({ hasText: originalName })).toHaveCount(1, { timeout: 5000 });
      await screenshot(page, 'cross-actor-04-name-reverted');
      await clearUserFilter(page);
    });

    await openTimelineOf(page, adminAccount.name, 'USER');
    await assertTimelineHasRows(page, expect, { action: 'updated', entityType: 'user', titleText: target.email, screenshotName: 'timeline-cross-actor-restore' });

    await test.step('the actor picker search field keeps at most 255 characters', async () => {
      await openTimelineFilter(page);
      await runVerifyActorSearchLengthLimitFlow(page, expect);
      await closeTimelineFilter(page);
    });

    await test.step('the user logs in with the original password — profile edit and restore did not touch the password hash', async () => {
      const userPage = await pageAs(target);
      await expect(userPage.getByRole('button', { name: /^(settings|налаштування)$/i })).toBeVisible();
    });
  });

  // === Section 3: Reference Data — Category and city management ===

  test('adminEn creates categories and cities — discard in create clears form, discard after save reverts to saved values, a second save updates the created category without a duplicate, both categories and both cities in their lists', async ({ pageAs, adminAccount, unique, runId }) => {
    test.setTimeout(LONG_TEST_TIMEOUT);
    const cat1 = taxonData(unique, 'Electronics', 'Електроніка', 'Electronic devices and accessories', 'Електронні пристрої та аксесуари');
    const cat2 = taxonData(unique, 'Vehicles', 'Транспорт', 'Cars, motorcycles and other vehicles', 'Автомобілі, мотоцикли та інший транспорт');
    const city1 = taxonData(unique, 'Lviv', 'Львів', 'Western Ukraine cultural hub', 'Культурний центр Західної України');
    const city2 = taxonData(unique, 'Kyiv', 'Київ', 'Capital of Ukraine', 'Столиця України');
    const tempName = unique('TempCat');
    const page = await pageAs(adminAccount);

    await openReferenceDataTab(page);
    await screenshot(page, 'taxon-00-ref-data-tab');

    await test.step('discard in CREATE mode — fields clear, save button disabled', async () => {
      await categoryManagementView(page).getByRole('button', { name: /add new|додати/i }).click();
      await waitForTaxonOverlay(page);
      await fillTaxonLocale(page, 'EN', 'Temp Name', 'Temp description long enough to be valid here');
      const overlay    = categoryOverlay(page);
      const saveBtn    = overlay.getByRole('button', { name: /зберегти|save/i });
      const discardBtn = overlay.getByRole('button', { name: /скинути зміни|discard changes/i });
      await expect(saveBtn).toBeEnabled({ timeout: 5000 });
      await expect(discardBtn).toBeEnabled();
      await screenshot(page, 'taxon-01-create-discard-filled');
      await discardBtn.click();
      await expect(saveBtn).toBeDisabled({ timeout: 3000 });
      await expect(taxonLocaleContent(overlay).nth(0).getByRole('textbox', { name: /name|назва/i })).toHaveValue('', { timeout: 3000 });
      await screenshot(page, 'taxon-01-create-discard-cleared');
      await closeTaxonOverlay(page);
    });

    await test.step('discard after CREATE save — fields revert to saved values, not empty', async () => {
      await categoryManagementView(page).getByRole('button', { name: /add new|додати/i }).click();
      await waitForTaxonOverlay(page);
      await fillTaxonLocale(page, 'EN', tempName, 'Temporary category for discard test');
      await fillTaxonLocale(page, 'UK', unique('ТимчасCat'), 'Тимчасова категорія для тесту');
      const overlay    = categoryOverlay(page);
      const saveBtn    = overlay.getByRole('button', { name: /зберегти|save/i });
      const discardBtn = overlay.getByRole('button', { name: /скинути зміни|discard changes/i });
      await saveBtn.click();
      await expect(notification(page)).toBeVisible({ timeout: 5000 });
      await closeNotification(page);
      await expect(saveBtn).toBeDisabled({ timeout: 3000 });
      // modify after save — then discard must revert to saved values, not empty
      await taxonLocaleContent(overlay).nth(0).getByRole('textbox', { name: /name|назва/i }).fill(`${tempName} MODIFIED`);
      await expect(saveBtn).toBeEnabled({ timeout: 3000 });
      await discardBtn.click();
      await expect(taxonLocaleContent(overlay).nth(0).getByRole('textbox', { name: /name|назва/i }))
        .toHaveValue(tempName, { timeout: 3000 });
      await expect(saveBtn).toBeDisabled({ timeout: 3000 });
      await taxonLocaleContent(overlay).nth(0).getByRole('textbox', { name: /name|назва/i }).fill(`${tempName} UPDATED`);
      await expect(saveBtn).toBeEnabled({ timeout: 3000 });
      await saveBtn.click();
      await expect(notification(page)).toBeVisible({ timeout: 5000 });
      await closeNotification(page);
      await closeTaxonOverlay(page);
      await findTaxons(page, 'category', tempName);
      await expect(taxonRow(page, `${tempName} UPDATED`)).toHaveCount(1, { timeout: 5000 });
      await expect(taxonRow(page, tempName)).toHaveCount(0);
    });

    await test.step('create the first category', async () => {
      await createCategory(page, cat1);
      await findTaxons(page, 'category', cat1.nameEn);
      await expect(taxonRowName(page, { hasText: exactText(cat1.nameEn) })).toBeVisible({ timeout: 5000 });
    });

    await test.step('create the second category', async () => {
      await createCategory(page, cat2);
      await findTaxons(page, 'category', cat2.nameEn);
      await expect(taxonRowName(page, { hasText: exactText(cat2.nameEn) })).toBeVisible({ timeout: 5000 });
    });

    await findTaxons(page, 'category', runId);
    await expect(taxonRowName(page, { hasText: exactText(cat1.nameEn) })).toBeVisible();
    await expect(taxonRowName(page, { hasText: exactText(cat2.nameEn) })).toBeVisible();
    await screenshot(page, 'taxon-02-two-categories-in-list');

    await test.step('create two cities — both in Cities sub-tab list', async () => {
      await openCitiesSubTab(page);
      await createCity(page, city1);
      await createCity(page, city2);
      await findTaxons(page, 'city', runId);
      await expect(cityRowName(page, city1.nameEn)).toBeVisible({ timeout: 5000 });
      await expect(cityRowName(page, city2.nameEn)).toBeVisible({ timeout: 5000 });
      await screenshot(page, 'city-01-two-cities-in-list');
    });
  });

  test('adminEn edits a category — edit discard reverts, save records activity, restore reverts name, outer breadcrumb link closes directly to list, timeline shows created and updated entries with all fields in the diff', async ({ pageAs, adminAccount, request, unique }) => {
    test.setTimeout(LONG_TEST_TIMEOUT);
    const cat = taxonData(unique, 'Electronics', 'Електроніка', 'Electronic devices and accessories', 'Електронні пристрої та аксесуари');
    await seedTaxon(request, adminAccount, 'CATEGORY', cat);
    const page = await pageAs(adminAccount);
    await openReferenceDataTab(page);

    await findTaxons(page, 'category', cat.nameEn);

    await test.step('discard in EDIT mode — modified name reverts to original', async () => {
      await openTaxonEdit(page, cat.nameEn);
      const overlay = categoryOverlay(page);
      await expect(taxonLocaleContent(overlay).nth(0).getByRole('textbox', { name: /name|назва/i })).toHaveValue(cat.nameEn, { timeout: 5000 });
      await taxonLocaleContent(overlay).nth(0).getByRole('textbox', { name: /name|назва/i }).fill(`${cat.nameEn} MODIFIED`);
      const saveBtn    = overlay.getByRole('button', { name: /зберегти|save/i });
      const discardBtn = overlay.getByRole('button', { name: /скинути зміни|discard changes/i });
      await expect(saveBtn).toBeEnabled({ timeout: 5000 });
      await screenshot(page, 'taxon-03-edit-discard-modified');
      await discardBtn.click();
      await expect(taxonLocaleContent(overlay).nth(0).getByRole('textbox', { name: /name|назва/i })).toHaveValue(cat.nameEn, { timeout: 5000 });
      await expect(saveBtn).toBeDisabled({ timeout: 3000 });
      await screenshot(page, 'taxon-03-edit-discard-reverted');
      await closeTaxonOverlay(page);
    });

    await test.step('edit the name and save — activity shows v2 update row', async () => {
      await openTaxonEdit(page, cat.nameEn);
      const overlay = categoryOverlay(page);
      await taxonLocaleContent(overlay).nth(0).getByRole('textbox', { name: /name|назва/i }).fill(`${cat.nameEn} v2`);
      const saveBtn = overlay.getByRole('button', { name: /зберегти|save/i });
      await expect(saveBtn).toBeEnabled({ timeout: 5000 });
      await saveBtn.click();
      await expect(notification(page)).toBeVisible({ timeout: 5000 });
      await closeNotification(page);
      await screenshot(page, 'taxon-04-edit-saved');

      const activityList = await openEntityActivity(page, '.category-history-button');
      await expect(activityRow(activityList)).toHaveCount(2, { timeout: 8000 });
      await expect(activityAction(activityRow(activityList).nth(0))).toContainText(/updated|оновлено/i);
      await expect(activityVersion(activityRow(activityList).nth(0))).toContainText('v2');
      await expect(activityVersion(activityRow(activityList).nth(1))).toContainText('v1');
      await screenshot(page, 'taxon-04-activity-two-rows');
    });

    await test.step('restore from activity v1 — form reverts to original name, save applies restore', async () => {
      const overlay      = categoryOverlay(page);
      const activityList = page.locator('.entity-activity-overlay .entity-activity-list');
      const v1Row        = activityRow(activityList).nth(1);
      await activityRestoreButton(v1Row).click();
      await activityOverlay(page).waitFor({ state: 'hidden', timeout: 8000 });
      await expect(notification(page)).toBeVisible({ timeout: 5000 });
      await closeNotification(page);
      // history overlay closes itself, revealing the edit form with the original name
      await expect(taxonLocaleContent(overlay).nth(0).getByRole('textbox', { name: /name|назва/i })).toHaveValue(cat.nameEn, { timeout: 5000 });
      await screenshot(page, 'taxon-05-restored-form');
      const saveBtn = overlay.getByRole('button', { name: /зберегти|save/i });
      await expect(saveBtn).toBeEnabled();
      await saveBtn.click();
      await expect(notification(page)).toBeVisible({ timeout: 5000 });
      await closeNotification(page);
      await closeTaxonOverlay(page);
      await expect(taxonRowName(page, { hasText: exactText(cat.nameEn) })).toBeVisible({ timeout: 5000 });
      await screenshot(page, 'taxon-05-restored-in-list');
    });

    await test.step('outer breadcrumb link in nested history closes directly to list, even after View→Edit', async () => {
      await taxonRowName(page, { hasText: exactText(cat.nameEn) }).click();
      await waitForTaxonOverlay(page);
      await categoryOverlay(page).getByRole('button', { name: /edit|редагувати/i }).first().click();
      await page.locator('.category-overlay .taxon-locale-content').nth(0).getByRole('textbox', { name: /name|назва/i }).waitFor({ timeout: 5000 });
      await expect(page.locator('.category-overlay .overlay__breadcrumb-back')).toHaveCount(2, { timeout: 3000 });
      await openEntityActivity(page, '.category-history-button');
      await closeEntityActivity(page, 'outer');
      await expect(visibleOverlay(page)).toHaveCount(0, { timeout: 5000 });
      await expect(categoryManagementView(page)).toBeVisible({ timeout: 5000 });
      await screenshot(page, 'taxon-05b-outer-link-to-list');
    });

    await test.step('timeline — taxon created and updated entries visible, single-field edit shows all 4 fields in diff', async () => {
      await openTimelineOf(page, adminAccount.name, 'Category');
      await assertTimelineHasRows(page, expect, { entityType: 'taxon', action: 'created', titleText: cat.nameEn, screenshotName: 'taxon-06-timeline-created' });
      await assertTimelineHasRows(page, expect, { entityType: 'taxon', action: 'updated', titleText: cat.nameEn, screenshotName: 'taxon-06-timeline-updated' });

      // all 4 fields are expanded in the diff even when only one changed
      const taxonUpdateRow = timelineRows(page, { action: 'updated', entityType: 'taxon' })
        .filter({ has: page.locator('.activity-feed-changes', { hasText: `${cat.nameEn} v2` }) })
        .first();
      const changesDiv = taxonUpdateRow.locator('.activity-feed-changes');
      await expect(changesDiv).toContainText('Name (EN)', { timeout: 5000 });
      await expect(changesDiv).toContainText('Description (EN)');
      await expect(changesDiv).toContainText('Name (UK)');
      await expect(changesDiv).toContainText('Description (UK)');
      await screenshot(page, 'taxon-06-timeline-all-fields-in-diff');
    });
  });

  test('adminEn edits a city — save records activity v2, restore from v1 reverts name, outer breadcrumb link closes directly to list', async ({ pageAs, adminAccount, request, unique }) => {
    test.setTimeout(LONG_TEST_TIMEOUT);
    const city = taxonData(unique, 'Lviv', 'Львів', 'Western Ukraine cultural hub', 'Культурний центр Західної України');
    await seedTaxon(request, adminAccount, 'CITY', city);
    const page = await pageAs(adminAccount);
    await openCitiesSubTab(page);
    await findTaxons(page, 'city', city.nameEn);

    await test.step('edit the city name and save — activity shows v2 update row, restore reverts to v1', async () => {
      await openCityEdit(page, city.nameEn);
      const overlay = cityOverlay(page);
      await taxonLocaleContent(overlay).nth(0).getByRole('textbox', { name: /name|назва/i }).fill(`${city.nameEn} v2`);
      const saveBtn = overlay.getByRole('button', { name: /зберегти|save/i });
      await expect(saveBtn).toBeEnabled({ timeout: 5000 });
      await saveBtn.click();
      await expect(notification(page)).toBeVisible({ timeout: 5000 });
      await closeNotification(page);
      await screenshot(page, 'city-02-edit-saved');

      const activityList = await openEntityActivity(page, '.city-history-button');
      await expect(activityRow(activityList)).toHaveCount(2, { timeout: 8000 });
      await expect(activityVersion(activityRow(activityList).nth(0))).toContainText('v2');
      await screenshot(page, 'city-02-activity-two-rows');

      const v1Row = activityRow(activityList).nth(1);
      await activityRestoreButton(v1Row).click();
      await activityOverlay(page).waitFor({ state: 'hidden', timeout: 8000 });
      await expect(notification(page)).toBeVisible({ timeout: 5000 });
      await closeNotification(page);
      await expect(taxonLocaleContent(overlay).nth(0).getByRole('textbox', { name: /name|назва/i })).toHaveValue(city.nameEn, { timeout: 5000 });
      await saveBtn.click();
      await expect(notification(page)).toBeVisible({ timeout: 5000 });
      await closeNotification(page);
      await closeCityOverlay(page);
      await expect(cityRowName(page, city.nameEn)).toBeVisible({ timeout: 5000 });
      await screenshot(page, 'city-02-restored-in-list');
    });

    await test.step('outer breadcrumb link in nested history closes directly to list, even after View→Edit', async () => {
      await cityRowName(page, city.nameEn).click();
      await waitForCityOverlay(page);
      await cityOverlay(page).getByRole('button', { name: /edit|редагувати/i }).first().click();
      await page.locator('.city-overlay .taxon-locale-content').nth(0).getByRole('textbox', { name: /name|назва/i }).waitFor({ timeout: 5000 });
      await expect(page.locator('.city-overlay .overlay__breadcrumb-back')).toHaveCount(2, { timeout: 3000 });
      await openEntityActivity(page, '.city-history-button');
      await closeEntityActivity(page, 'outer');
      await expect(visibleOverlay(page)).toHaveCount(0, { timeout: 5000 });
      await expect(cityManagementView(page)).toBeVisible({ timeout: 5000 });
      await screenshot(page, 'city-02b-outer-link-to-list');
    });
  });

  test('adminEn deletes and restores a category — advertisement view and activity diff show the category struck through while deleted, a title with markup is shown as text in the activity diff, deleted and restored events recorded in activity', async ({ pageAs, adminAccount, createUser, request, unique }) => {
    test.setTimeout(LONG_TEST_TIMEOUT);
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
    await openReferenceDataTab(page);
    await findTaxons(page, 'category', cat.nameEn);

    await test.step('delete the category — gone from the active list, shown with the deleted badge under the Deleted state', async () => {
      const activeRow = taxonRow(page, cat.nameEn).filter({ hasNot: page.locator('.taxon-deleted-badge:visible') });
      await activeRow.getByRole('button', { name: /^(delete|видалити)$/i }).click();
      await confirmDeleteDialog(page);
      await expect(notification(page)).toBeVisible({ timeout: 5000 });
      await closeNotification(page);
      await expect(page.getByText('Nothing found', { exact: true })).toBeVisible({ timeout: 5000 });
      await findTaxons(page, 'category', cat.nameEn, 'Deleted');
      await expect(taxonRow(page, cat.nameEn).filter({ has: page.locator('.taxon-deleted-badge') })).toBeVisible({ timeout: 5000 });
      await screenshot(page, 'taxon-07-electronics-deleted');
    });

    await test.step('advertisement view and activity diff render the deleted category struck through, not dropped or shown as a bare id', async () => {
      await page.getByRole('tab', { name: /Advertisements|Оголошення/i }).first().click();
      await runOpenFilterPanelFlow(page, expect);
      await runFillTitleFilterFlow(page, adTitle);
      await runApplyFilterFlow(page, expect);
      const adOverlay = await openCardOverlay(page, cardByTitle(page, adTitle), 'taxon-07-strike-ad-view');
      await assertViewOverlayHasDeletedCategory(page, expect, adOverlay, cat.nameEn, 'taxon-07-strike-ad-view-chip-deleted');
      await switchToEditMode(page, adOverlay);
      const adActivityList = await openActivityTab(adOverlay);
      const catChangeRow = activityRow(adActivityList).filter({ hasText: cat.nameEn }).first();
      await assertActivityDiffHasStruckThroughCategory(page, expect, activityChanges(catChangeRow), cat.nameEn, 'taxon-07-strike-ad-activity-diff-deleted');
      await closeOverlayToList(page, adOverlay);
    });

    await test.step('a title with markup is shown as text in the activity diff — no element injected, no script run', async () => {
      const markupTitle = `${unique('Markup Title')} <img src=x onerror=window.__xssFired=true>`;
      await postViaApi(request, ownerKey, '/api/advertisements', {
        title: markupTitle,
        description: 'Markup title advertisement.',
        adKind: 'OFFER',
        categoryIds: [categoryId],
      });
      await page.reload();
      await page.getByRole('tab', { name: /Advertisements|Оголошення/i }).first().click();
      await runOpenFilterPanelFlow(page, expect);
      await runFillTitleFilterFlow(page, markupTitle);
      await runApplyFilterFlow(page, expect);
      const markupOverlay = await openCardOverlay(page, cardByTitle(page, markupTitle), 'taxon-07-markup-title-view');
      await switchToEditMode(page, markupOverlay);
      const markupActivityList = await openActivityTab(markupOverlay);
      await expect(markupActivityList.getByText('<img src=x onerror=').first()).toBeVisible();
      await expect(markupActivityList.getByRole('img')).toHaveCount(0);
      expect(await page.evaluate(() => window.__xssFired)).toBeUndefined();
      await screenshot(page, 'taxon-07-markup-title-activity-diff');
      await closeOverlayToList(page, markupOverlay);
    });

    await test.step('restore the category — back in the list, deleted and restored events recorded in activity', async () => {
      await openReferenceDataTab(page);
      await findTaxons(page, 'category', cat.nameEn, 'Deleted');
      await taxonRow(page, cat.nameEn).getByRole('button', { name: /^(restore|відновити)$/i }).click();
      await expect(notification(page)).toBeVisible({ timeout: 5000 });
      await closeNotification(page);
      await expect(taxonRow(page, cat.nameEn)).toHaveCount(0, { timeout: 5000 });
      await clearTaxonFilter(page, 'category');
      await findTaxons(page, 'category', cat.nameEn);
      await expect(taxonRow(page, cat.nameEn)).toBeVisible({ timeout: 5000 });
      await expect(taxonRow(page, cat.nameEn).locator('.taxon-deleted-badge:visible')).toHaveCount(0, { timeout: 5000 });
      await screenshot(page, 'taxon-07-electronics-restored');

      await openTaxonEdit(page, cat.nameEn);
      const activityList = await openEntityActivity(page, '.category-history-button');
      await expect(
        activityRow(activityList)
          .filter({ has: page.locator('.entity-activity-action--deleted') })
          .first()
      ).toBeVisible({ timeout: 5000 });
      await expect(
        activityRow(activityList)
          .filter({ has: page.locator('.entity-activity-action--restored') })
          .first()
      ).toBeVisible({ timeout: 5000 });
      await screenshot(page, 'taxon-07-activity-shows-deleted-and-restored');
      await closeTaxonOverlay(page);
    });
  });

  test('adminEn browses cities — pages, name filter in either language, state filter, name sort, filter kept and an emptied page left after a delete, own page size', async ({ pageAs, createUser, request, unique }) => {
    test.setTimeout(LONG_TEST_TIMEOUT);
    const admin = await createUser({ role: 'ADMIN' });
    const prefix = unique('Paged');
    const ukPrefix = unique('Сторінка');
    const cities = Array.from({ length: 21 }, (_, i) => String(i + 1).padStart(2, '0')).map(n => ({
      nameEn: `${prefix} ${n}`, descriptionEn: 'Paged city', nameUk: `${ukPrefix} ${n}`, descriptionUk: 'Місто для сторінок',
    }));
    const key = await issueApiKeyViaApi(request, admin);
    await seedTaxonsViaApi(request, key, 'CITY', cities);
    const page = await pageAs(admin);
    await openCitiesSubTab(page);
    const view = await findTaxons(page, 'city', prefix);
    const rowName = n => view.getByText(`${prefix} ${n}`, { exact: true });

    await test.step('two pages sorted by name — the last entry is on the second page', async () => {
      await expect(view.getByText('1–20 of 21 records')).toBeVisible({ timeout: 8000 });
      await expect(rowName('21')).toHaveCount(0);
      await goToNextPage(page);
      await expect(view.getByText('21–21 of 21 records')).toBeVisible({ timeout: 5000 });
      await expect(rowName('21')).toBeVisible();
      await screenshot(page, 'city-03-second-page');
    });

    await test.step('delete the only entry of the second page — the first page is shown and the filter is kept', async () => {
      await taxonRow(page, `${prefix} 21`).getByRole('button', { name: /^delete$/i }).click();
      await page.getByRole('alertdialog').or(page.getByRole('dialog')).getByRole('button', { name: /^delete$/i }).click();
      await closeNotification(page);
      await expect(view.getByText('1–20 of 20 records')).toBeVisible({ timeout: 8000 });
      await expect(rowName('01')).toBeVisible();
    });

    await test.step('state filter — Deleted shows only the deleted entry, All shows every entry', async () => {
      await findTaxons(page, 'city', prefix, 'Deleted');
      await expect(view.getByText('1–1 of 1 records')).toBeVisible({ timeout: 5000 });
      await expect(rowName('21')).toBeVisible();
      await findTaxons(page, 'city', prefix, 'All');
      await expect(view.getByText('1–20 of 21 records')).toBeVisible({ timeout: 5000 });
      await screenshot(page, 'city-03-state-all');
    });

    await test.step('Ukrainian name finds the entry, a name nothing has says nothing was found', async () => {
      await clearTaxonFilter(page, 'city');
      await findTaxons(page, 'city', `${ukPrefix} 07`);
      await expect(view.getByText('1–1 of 1 records')).toBeVisible({ timeout: 5000 });
      await expect(rowName('07')).toBeVisible();
      await findTaxons(page, 'city', `${prefix} missing`);
      await expect(view.getByText('Nothing found', { exact: true })).toBeVisible({ timeout: 5000 });
      await screenshot(page, 'city-03-nothing-found');
    });

    await test.step('created period — a past period finds none, a period around today finds the entries, a start after the end is not applied', async () => {
      await findTaxons(page, 'city', prefix);
      const block = '.city-management-view .taxon-query-block';
      const day = offset => new Date(Date.now() + offset * 86400000).toISOString().slice(0, 10);
      await setDateRange(page, block, 0, day(-30), day(-20));
      await applyFilter(page, block);
      await expect(view.getByText('Nothing found', { exact: true })).toBeVisible({ timeout: 5000 });
      await setDateRange(page, block, 0, day(-1), day(1));
      await applyFilter(page, block);
      await expect(view.getByText('1–20 of 20 records')).toBeVisible({ timeout: 5000 });
      await setDateRange(page, block, 0, day(1), day(-5));
      await applyFilter(page, block);
      await expect(view.getByText('1–20 of 20 records')).toBeVisible();
      await screenshot(page, 'city-03-invalid-period');
      await clearTaxonFilter(page, 'city');
    });

    await test.step('name sort reversed — the last name comes first', async () => {
      await findTaxons(page, 'city', prefix);
      await clickSort(page, '.city-management-view .taxon-query-block', 'Name');
      await expect(view.getByText(new RegExp(`^${prefix} \\d\\d$`)).first()).toHaveText(`${prefix} 20`, { timeout: 5000 });
    });

    await test.step('another entry added while a form was open — closing it offers a refresh that returns to the first page', async () => {
      await findTaxons(page, 'city', prefix);
      await taxonRow(page, `${prefix} 01`).getByRole('button', { name: /^edit$/i }).click();
      await waitForCityOverlay(page);
      await seedTaxonsViaApi(request, key, 'CITY', [{ nameEn: `${prefix} 22`, descriptionEn: 'Added meanwhile', nameUk: `${ukPrefix} 22`, descriptionUk: 'Додане тим часом' }]);
      await closeCityOverlay(page);
      const refresh = view.getByRole('button', { name: /new changes available/i });
      await expect(refresh).toBeVisible({ timeout: 5000 });
      await expect(view.getByText('1–20 of 20 records')).toBeVisible();
      await refresh.click();
      await expect(view.getByText('1–20 of 21 records')).toBeVisible({ timeout: 5000 });
      await expect(refresh).toBeHidden();
      await screenshot(page, 'city-03-refreshed');
    });

    await test.step('own page size of 5 — the list shows five entries a page', async () => {
      await setPageSize(page, 'taxon', 5);
      await expect(view.getByText('1–5 of 21 records')).toBeVisible({ timeout: 8000 });
      await screenshot(page, 'city-03-page-size');
    });
  });

  test('Ukrainian administrator browses categories — names in Ukrainian in the order of the Ukrainian alphabet, the reverse order, name filter by an English part, the API list in the same order', async ({ pageAs, createUser, request, unique }) => {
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
    await openReferenceDataTab(page);
    const view = await findTaxons(page, 'category', ukToken);
    const names = taxonRowName(view);

    await test.step('names in Ukrainian in the order of the Ukrainian alphabet', async () => {
      await expect(names).toHaveText(ukrainianOrder, { timeout: 8000 });
      await screenshot(page, 'taxon-uk-01-alphabet-order');
    });

    await test.step('name sort reversed — the reverse order', async () => {
      await clickSort(page, '.category-management-view .taxon-query-block', /Name|Назва/);
      await expect(names).toHaveText([...ukrainianOrder].reverse(), { timeout: 8000 });
    });

    await test.step('name filter by an English part finds the entry shown in Ukrainian', async () => {
      await findTaxons(page, 'category', `${enToken} Auto`);
      await expect(names).toHaveText([`${ukToken} Авто`], { timeout: 8000 });
    });

    await test.step('the API list of categories shows the same order', async () => {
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
    await openCitiesSubTab(page);

    await test.step('create — the row shows the Ukrainian name', async () => {
      await createCity(page, { nameEn, descEn: 'Created in Ukrainian', nameUk, descUk: 'Створено українською' });
      await findTaxons(page, 'city', nameUk);
      await expect(cityRowName(page, nameUk)).toBeVisible({ timeout: 8000 });
    });

    await test.step('two saves in one edit form — the second save succeeds and the row shows the last name', async () => {
      await openCityEdit(page, nameUk);
      await fillCityLocale(page, 'UK', editedUk, 'Змінено один раз');
      await saveCityForm(page);
      await fillCityLocale(page, 'UK', editedAgainUk, 'Змінено двічі');
      await saveCityForm(page);
      await closeCityOverlay(page);
      await findTaxons(page, 'city', nameUk);
      await expect(cityRowName(page, editedAgainUk)).toBeVisible({ timeout: 8000 });
      await expect(cityRowName(page, nameUk)).toHaveCount(0);
      await screenshot(page, 'city-uk-01-edited');
    });
  });

  test('administrator switches to Ukrainian on the Reference Data tab — the same categories in the English order, then in the Ukrainian order, the filter by an English part finds the entries shown in Ukrainian', async ({ pageAs, createUser, request, unique }) => {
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

    await test.step('English interface — the English names in the English order', async () => {
      await openReferenceDataTab(page);
      const view = await findTaxons(page, 'category', enToken);
      await expect(taxonRowName(view)).toHaveText([`${enToken} Apple`, `${enToken} Mango`, `${enToken} Zebra`], { timeout: 8000 });
    });

    await test.step('after the switch to Ukrainian — the Ukrainian names in the Ukrainian order', async () => {
      await runSwitchToUkrainianLoggedInFlow(page, expect);
      await openReferenceDataTab(page);
      const view = await findTaxons(page, 'category', ukToken);
      await expect(taxonRowName(view)).toHaveText([`${ukToken} Авто`, `${ukToken} Гараж`, `${ukToken} Яблуко`], { timeout: 8000 });
      await screenshot(page, 'taxon-uk-02-after-switch');
    });

    await test.step('after the switch the filter by an English part finds the same entries, shown in Ukrainian', async () => {
      const all = await findTaxons(page, 'category', enToken);
      await expect(taxonRowName(all)).toHaveText([`${ukToken} Авто`, `${ukToken} Гараж`, `${ukToken} Яблуко`], { timeout: 8000 });
      const one = await findTaxons(page, 'category', `${enToken} Zebra`);
      await expect(taxonRowName(one)).toHaveText([`${ukToken} Авто`], { timeout: 8000 });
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

  for (const [kind, prefix, label] of [['en', 'max-01', 'maxEn'], ['uk', 'max-03', 'maxUk']]) {
    test(`${label} signs up — 100-char name accepted, admin verifies user created with a created activity entry`, async ({ page, pageAs, adminAccount, unique }) => {
      test.setTimeout(LONG_TEST_TIMEOUT);
      const user = maxBoundaryUser(unique, kind);
      expect(user.name).toHaveLength(100);
      await page.goto('/');
      await runSignUpFlow(page, expect, user);

      const adminPage = await pageAs(adminAccount);
      await runNavigateToUsersTabFlow(adminPage, expect);
      await runOpenUserEditViaListFlow(adminPage, user.email, user.name);
      const nameInput = adminPage.locator('.account-overlay').getByRole('textbox').first();
      await expect(nameInput).toHaveValue(user.name, { timeout: 5000 });
      await screenshot(adminPage, `${prefix}-${kind}-user-name-100`);
      const activityList = await openEntityActivity(adminPage, '.user-history-button');
      await expect(activityList.locator('.entity-activity-action--created').first()).toBeVisible({ timeout: 5000 });
      await screenshot(adminPage, `${prefix}-${kind}-user-activity-created`);
      await closeUserOverlay(adminPage);
      await clearUserFilter(adminPage);
    });
  }
});
