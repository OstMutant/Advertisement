/* ── Header ──────────────────────────────────────────────────────────────────
 * Description: Query-bar behavior at scale for the advertisement and user grids, settings page
 *   sizes, and the Timeline filters. Every test seeds its own uniquely labelled data through the
 *   REST API first and scopes every count to that data (a run-scoped title, e-mail or name
 *   fragment, its own categories and cities, or the actor filter on its own users), so the totals
 *   stay exact while other workers write to the same database. Entirely skipped unless PW_FULL is
 *   set.
 *   Per test:
 *   - "administrator filters 60 advertisements of their own -- ...": seed 5 categories, 3 cities and
 *     60 ads -> title exact (1 card) and partial (60) -> category (12) -> city (20) -> listing type
 *     within own titles (20) -> date ranges within own titles (60, then 0 at the boundaries) ->
 *     title, created and updated sorts (first five rows in the API order) -> pagination of 60.
 *   - "administrator filters 60 users of their own -- ...": seed 60 users and one administrator ->
 *     e-mail exact (1), partial (60), missing (0) -> name (61) -> role USER (60) and ADMIN (1)
 *     within own names -> ID range of own first ten ids (10) -> fractional ID flagged invalid ->
 *     date ranges within own e-mails (60) -> name, e-mail, ID, role, created and updated sorts (first five
 *     rows in the API order) -> pagination of 60.
 *   - "new administrator changes the page sizes -- ...": seed 21 ads and 21 users so every grid page is
 *     full -> change all three sizes (5/6/7) -> worker user's own grid still shows 20 -> activity
 *     (all three fields, breadcrumb chain) -> ads grid (1-5) -> users grid (1-7) -> providers field
 *     round-trips (6) -> restore -> activity (3 rows) -> ads and users grids (1-20) -> providers
 *     field (20) -> an unsaved edit survives a trip into history and back ->
 *     a second save without closing the overlay succeeds.
 *   - "administrator filters the timeline by actors -- ...": seed 55 picker users, an actor with
 *     20 ads and one ad update, and a second actor with a 100-character name -> actor filter found
 *     by scrolling the narrowed picker grid (23 rows) -> ADVERTISEMENT (21) and USER (1) type
 *     filters -> CREATED (22) and UPDATED (1) action filters -> second actor chip (25) -> chip
 *     removal (23) -> pagination of 23.
 * Usage: run via the Playwright test runner -- `bash playwright/run.sh 06-seed-filter-sort-
 *   pagination --full --ux` (runs alone or with any other spec), or as part of the full e2e suite
 *   with the --full flag (`bash playwright/run.sh e2e --full --ux`); omitted from a plain
 *   `e2e --ux` run.
 * Uses: @playwright/test.
 * Env: PW_FULL -- when unset/falsy, this entire spec file's describe block is skipped. PW_SCREENSHOTS
 *   -- read by the screenshot helper to gate optional screenshots.
 * Input: ./_fixtures (test, expect, unique, adminKey, createUser, userAccount, adminAccount, pageAs),
 *   ./_helpers (screenshot, closeOverlay, closeNotification, notification, paginationCount, visibleOverlay), ./_flows/seed.flow,
 *   ./_flows/filter.flow, ./_flows/settings.flow, ./_flows/timeline.flow,
 *   ./_flows/entity-activity.flow (activityListIn, activityRow, activityChangesItem, activityOverlay),
 *   ./_flows/user-management.flow (userGridRows).
 * Outputs: Playwright HTML report entries (one per test), PNG screenshots attached to the report
 *   when PW_SCREENSHOTS is set. Creates only its own uniquely named data.
 * Returns: exit code from the Playwright test runner -- 0 when every test in this file passes,
 *   non-zero otherwise.
 * ──────────────────────────────────────────────────────────────────────────── */
const { test, expect } = require('./_fixtures');
const { screenshot, closeOverlay, closeNotification, notification, paginationCount, visibleOverlay, accountOverlay, breadcrumb, breadcrumbBack, closeButton } = require('./_helpers');

async function openSettings(page) {
  await page.getByRole('button', { name: /^(settings|налаштування)$/i }).click();
  await visibleOverlay(page).waitFor({ timeout: 10000 });
}

async function switchToTab(page, tabName, items) {
  await page.getByRole('tab', { name: tabName }).first().click();
  await items.first().waitFor({ timeout: 8000 });
}

const { issueApiKeyViaApi, postViaApi, getViaApi, seedUsersViaApi, seedTaxonsViaApi, seedAdvertisementsViaApi } = require('./_flows/seed.flow');
const {
  openQueryPanel, clearFilter, applyFilter,
  resetDefaultSorts,
  fillText, fillNumber, fillRole, fillCategory, fillCity, fillAdKind,
  getRow,
  verifyPagination, verifyDateRangeFilters, verifySortColumn, verifySortColumnOrder,
  assertSortStatusLine,
} = require('./_flows/filter.flow');
const { changePageSizes, saveAdsPageSizeAgain, openHistory, closeHistory, restoreLatestFromActivity, getPageSizes, pageSizeField } = require('./_flows/settings.flow');
const { openTimelineTab, openTimelineFilter, assertActorPickerVisible, assertAllRowsHaveType, assertAllRowsHaveAction, fillEntityType, fillActionType, fillActorPicker, removeActorChip, actorChipCount, TIMELINE_BLOCK } = require('./_flows/timeline.flow');
const { goToNextPage } = require('./_flows/filter.flow');
const { activityListIn, activityRow, activityChangesItem, activityOverlay } = require('./_flows/entity-activity.flow');
const { userGridRows } = require('./_flows/user-management.flow');

const ADV_BLOCK  = 'advertisement-query-block';
const USER_BLOCK = 'user-query-block';
const adCards = page => page.getByTestId('advertisement-card');
const adTitles = page => adCards(page).getByRole('heading');
const userNames = page => page.getByTestId('user-grid-name');
const userEmails = page => page.getByTestId('user-grid-email');
const userRoles = page => page.getByTestId('user-grid-role');

const SEED_COUNT = 60;
// One row more than the default page size, so every grid page in the page-size test is full.
const PAGE_FILL = 21;
// More picker users than the picker grid's first data-provider page of 50 rows.
const PICKER_FILLER = 55;
const TIMELINE_ADS = 20;
// Registration writes a USER and a USER_SETTINGS creation entry with the new user as actor.
const REGISTRATION_ROWS = 2;
const ACTOR_ROWS = REGISTRATION_ROWS + TIMELINE_ADS + 1;
const AD_KINDS = ['Offer', 'Request', 'Product'];
const AD_KIND_ENUM = ['OFFER', 'REQUEST', 'PRODUCT'];
const CATEGORIES = [
  { en: 'Clothing',  descriptionEn: 'Clothes, fashion and apparel.',    uk: 'Одяг',    descriptionUk: 'Одяг, мода та аксесуари.' },
  { en: 'Books',     descriptionEn: 'Books, magazines and literature.',  uk: 'Книги',   descriptionUk: 'Книги, журнали та література.' },
  { en: 'Furniture', descriptionEn: 'Home and office furniture.',        uk: 'Меблі',   descriptionUk: 'Домашні та офісні меблі.' },
  { en: 'Sports',    descriptionEn: 'Sports equipment and accessories.', uk: 'Спорт',   descriptionUk: 'Спортивне обладнання та аксесуари.' },
  { en: 'Toys',      descriptionEn: 'Toys, games and hobbies.',          uk: 'Іграшки', descriptionUk: 'Іграшки, ігри та хобі.' },
];
const CITIES = [
  { en: 'Kharkiv', descriptionEn: 'Major city in eastern Ukraine.',  uk: 'Харків', descriptionUk: 'Велике місто на сході України.' },
  { en: 'Odesa',   descriptionEn: 'Port city on the Black Sea.',     uk: 'Одеса',  descriptionUk: 'Портове місто на Чорному морі.' },
  { en: 'Dnipro',  descriptionEn: 'Major city on the Dnipro river.', uk: 'Дніпро', descriptionUk: 'Велике місто на річці Дніпро.' },
];
const MAX_NAME_BASE = 'MaxBoundaryUserNameForValidationTest'.repeat(3);

const pad = i => String(i).padStart(2, '0');

// Run-scoped label; the trailing word keeps one label from being a substring of a later one.
function seedLabel(unique) {
  const label = `${unique('Seed')} Set`;
  return { label, slug: label.toLowerCase().replace(/ /g, '.') };
}

async function expectTotal(page, total) {
  await expect(paginationCount(page)).toHaveText(new RegExp(`of ${total}\\b`), { timeout: 8000 });
}

const SORTED_ROWS = 5;

// The first values the API returns for the same filter and sort, in its order.
async function apiOrder(request, apiKey, path, sort, field) {
  const response = await getViaApi(request, apiKey, `${path}&sort=${sort}`);
  const values = (await response.json()).slice(0, SORTED_ROWS).map(row => row[field]);
  expect(values).toHaveLength(SORTED_ROWS);
  return values;
}

const settingsSaved = page => notification(page).filter({ hasText: /Settings saved|Налаштування збережено/ }).first();

async function registerUsers(request, users) {
  const ids = [];
  for (const user of users) ids.push((await postViaApi(request, null, '/api/users', user)).id);
  return ids;
}

async function createPlainAds(request, apiKey, titlePrefix, count) {
  const ids = [];
  for (let i = 1; i <= count; i++) {
    const body = { title: `${titlePrefix} ${pad(i)}`, description: `Description for ${titlePrefix} ${i}.`, adKind: 'OFFER' };
    ids.push((await postViaApi(request, apiKey, '/api/advertisements', body)).id);
  }
  return ids;
}

const seedUser = (label, slug, word, i) => ({
  name: `${label} ${word} ${pad(i)}`,
  email: `${slug}.${word.toLowerCase()}${pad(i)}@example.com`,
  password: 'password',
});

test.describe('Seed data and query validation', () => {
  test.skip(!process.env.PW_FULL, 'Skipped by default — run with --full to generate seed data');

  // ── advertisement filters, sort, pagination ───────────────────────────────

  test('administrator filters 60 advertisements of their own — title, category, city, listing type and date filters, sorting by title, creation and update, pagination', async ({ request, adminKey, adminAccount, pageAs, unique }) => {
    test.setTimeout(5 * 60 * 1000);
    const { label } = seedLabel(unique);
    const titlePrefix = `${label} Advertisement`;
    const toTaxon = t => ({ nameEn: `${label} ${t.en}`, descriptionEn: t.descriptionEn, nameUk: `${label} ${t.uk}`, descriptionUk: t.descriptionUk });
    const categoryIds = await seedTaxonsViaApi(request, adminKey, 'CATEGORY', CATEGORIES.map(toTaxon));
    const cityIds = await seedTaxonsViaApi(request, adminKey, 'CITY', CITIES.map(toTaxon));
    const ads = Array.from({ length: SEED_COUNT }, (_, idx) => ({
      title: `${titlePrefix} ${pad(idx + 1)}`,
      description: `Description for seed advertisement ${idx + 1}.`,
      adKind: AD_KIND_ENUM[idx % AD_KIND_ENUM.length],
      categoryId: categoryIds[idx % categoryIds.length],
      cityTaxonId: cityIds[idx % cityIds.length],
    }));
    const adIds = await seedAdvertisementsViaApi(request, adminKey, ads);
    // A later change of the second advertisement makes the update order differ from the creation order.
    const second = await getViaApi(request, adminKey, `/api/advertisements/${adIds[1]}`);
    const changed = await request.patch(`/api/advertisements/${adIds[1]}`, {
      headers: { Authorization: `Bearer ${adminKey}`, 'If-Match': second.headers()['etag'], 'Content-Type': 'application/merge-patch+json' },
      data: { description: 'Changed after the seeding, for the sort by update date.' },
    });
    expect(changed.ok()).toBe(true);

    const page = await pageAs(adminAccount);

    await test.step('Open the Advertisements tab and the filter panel — the list is sorted by last update and the panel is open', async () => {
      await page.getByRole('tab', { name: /Advertisements|Оголошення/i }).click();
      await adCards(page).first().waitFor({ timeout: 8000 });
      await assertSortStatusLine(page, '↕️ Sort: Updated At (Descending), Created At (Descending)');
      await openQueryPanel(page, ADV_BLOCK);
      await screenshot(page, 'advertisements-filter-panel-open');
    });

    await test.step('Filter by the full title of one advertisement — exactly one card is shown', async () => {
      await fillText(page, ADV_BLOCK, 'Title', `${titlePrefix} 01`);
      await applyFilter(page, ADV_BLOCK);
      await expect(adCards(page)).toHaveCount(1, { timeout: 8000 });
      await screenshot(page, 'advertisements-filtered-by-full-title');
      await clearFilter(page, ADV_BLOCK);
    });

    await test.step('Filter by the common start of the titles — all 60 advertisements are found', async () => {
      await fillText(page, ADV_BLOCK, 'Title', titlePrefix);
      await applyFilter(page, ADV_BLOCK);
      await expectTotal(page, SEED_COUNT);
      await screenshot(page, 'advertisements-filtered-by-title-start');
      await clearFilter(page, ADV_BLOCK);
    });

    await test.step('Filter by one category — a fifth of the advertisements is found', async () => {
      await fillCategory(page, ADV_BLOCK, `${label} ${CATEGORIES[0].en}`);
      await applyFilter(page, ADV_BLOCK);
      await expectTotal(page, SEED_COUNT / CATEGORIES.length);
      await screenshot(page, 'advertisements-filtered-by-category');
      await clearFilter(page, ADV_BLOCK);
    });

    await test.step('Filter by one city — a third of the advertisements is found', async () => {
      await fillCity(page, ADV_BLOCK, `${label} ${CITIES[0].en}`);
      await applyFilter(page, ADV_BLOCK);
      await expectTotal(page, SEED_COUNT / CITIES.length);
      await screenshot(page, 'advertisements-filtered-by-city');
      await clearFilter(page, ADV_BLOCK);
    });

    await test.step('Filter by the listing type among the own titles — a third of the advertisements is found', async () => {
      await fillText(page, ADV_BLOCK, 'Title', titlePrefix);
      await fillAdKind(page, ADV_BLOCK, AD_KINDS[0]);
      await applyFilter(page, ADV_BLOCK);
      await expectTotal(page, SEED_COUNT / AD_KINDS.length);
      await screenshot(page, 'advertisements-filtered-by-listing-type');
      await clearFilter(page, ADV_BLOCK);
    });

    await test.step('Filter by creation and update date — all 60 advertisements between yesterday and tomorrow, none for a future start or a past end', async () => {
      await verifyDateRangeFilters(page, ADV_BLOCK, 'advertisements', SEED_COUNT, { scopeFilter: { field: 'Title', value: titlePrefix } });
    });

    await test.step('Sort by title — ascending starts with advertisement 01, descending with advertisement 60', async () => {
      await verifySortColumn(page, {
        block: ADV_BLOCK, sortCol: 'Title', items: adCards(page),
        values: adTitles(page),
        setup: { reset: 'all', filter: { field: 'Title', value: titlePrefix } },
        firstAsc: `${titlePrefix} 01`, firstDesc: `${titlePrefix} ${SEED_COUNT}`, prefix: 'advertisements',
      });
    });

    // The expected order is read from the API, so a host clock that jumps between inserts cannot decide the first row.
    const listPath = `/api/advertisements?title=${encodeURIComponent(titlePrefix)}`;

    await test.step('Sort by creation date — the first five advertisements follow the API order, newest and then oldest first', async () => {
      await verifySortColumnOrder(page, {
        block: ADV_BLOCK, sortCol: 'Created At', items: adCards(page),
        values: adTitles(page),
        setup: { reset: 'Updated At', filter: { field: 'Title', value: titlePrefix } },
        expectedDesc: await apiOrder(request, adminKey, listPath, 'createdAt,desc', 'title'),
        expectedAsc: await apiOrder(request, adminKey, listPath, 'createdAt,asc', 'title'),
        prefix: 'advertisements',
      });
    });

    await test.step('Sort by update date — the first five advertisements follow the API order, newest and then oldest first', async () => {
      await verifySortColumnOrder(page, {
        block: ADV_BLOCK, sortCol: 'Updated At', items: adCards(page),
        values: adTitles(page),
        setup: { reset: 'Created At', filter: { field: 'Title', value: titlePrefix } },
        expectedDesc: await apiOrder(request, adminKey, listPath, 'updatedAt,desc', 'title'),
        expectedAsc: await apiOrder(request, adminKey, listPath, 'updatedAt,asc', 'title'),
        prefix: 'advertisements',
      });
    });

    await test.step('Page through the 60 advertisements — three pages of 20, back to the first, the last and the one before it', async () => {
      await clearFilter(page, ADV_BLOCK);
      await resetDefaultSorts(page, ADV_BLOCK);
      await fillText(page, ADV_BLOCK, 'Title', titlePrefix);
      await applyFilter(page, ADV_BLOCK);
      await verifyPagination(page, 'advertisements', SEED_COUNT);
    });
  });

  // ── user filters, sort, pagination ────────────────────────────────────────

  test('administrator filters 60 users of their own — email, name, role and date filters, ID range, a fractional ID refused, sorting by every column, pagination', async ({ request, adminKey, adminAccount, createUser, pageAs, unique }) => {
    test.setTimeout(5 * 60 * 1000);
    const { label, slug } = seedLabel(unique);
    const emailPrefix = `${slug}.user`;
    // Sequential registration keeps created_at and id in seed order for the sort checks.
    const ids = await registerUsers(request, Array.from({ length: SEED_COUNT }, (_, i) => seedUser(label, slug, 'User', i + 1)));
    await createUser({ role: 'ADMIN', name: `${label} Admin` });
    // A later change of the second user makes the update order differ from the creation order.
    const second = await getViaApi(request, adminKey, `/api/users/${ids[1]}`);
    const renamed = await request.put(`/api/users/${ids[1]}`, {
      headers: { Authorization: `Bearer ${adminKey}`, 'If-Match': second.headers()['etag'] },
      data: { name: `${label} User 02 edited`, role: 'USER' },
    });
    expect(renamed.ok()).toBe(true);

    const page = await pageAs(adminAccount);
    const ownUsers = { field: 'Email', value: emailPrefix };

    await test.step('Open the Users tab and the filter panel — the list is sorted by last update and the panel is open', async () => {
      await page.getByRole('tab', { name: /Users|Користувачі/i }).click();
      await userGridRows(page).first().waitFor({ timeout: 8000 });
      await assertSortStatusLine(page, '↕️ Sort: Updated At (Descending), Created At (Descending)');
      await openQueryPanel(page, USER_BLOCK);
      await screenshot(page, 'users-filter-panel-open');
    });

    await test.step('Filter by the full email of one user — exactly one user is shown', async () => {
      await fillText(page, USER_BLOCK, 'Email', `${emailPrefix}01@example.com`);
      await applyFilter(page, USER_BLOCK);
      await expect(paginationCount(page)).toContainText('1–1 of 1', { timeout: 8000 });
      await screenshot(page, 'users-filtered-by-full-email');
      await clearFilter(page, USER_BLOCK);
    });

    await test.step('Filter by the common start of the emails — all 60 users are found', async () => {
      await fillText(page, USER_BLOCK, 'Email', emailPrefix);
      await applyFilter(page, USER_BLOCK);
      await expectTotal(page, SEED_COUNT);
      await screenshot(page, 'users-filtered-by-email-start');
      await clearFilter(page, USER_BLOCK);
    });

    await test.step('Filter by an email nobody has — no user is found', async () => {
      await fillText(page, USER_BLOCK, 'Email', `${slug}.nobody@example.com`);
      await applyFilter(page, USER_BLOCK);
      await expectTotal(page, 0);
      await screenshot(page, 'users-filtered-by-unknown-email-nothing-found');
      await clearFilter(page, USER_BLOCK);
    });

    await test.step('Filter by the common part of the names — the 60 users and the own administrator are found', async () => {
      await fillText(page, USER_BLOCK, 'Name', label);
      await applyFilter(page, USER_BLOCK);
      await expectTotal(page, SEED_COUNT + 1);
      await screenshot(page, 'users-filtered-by-name');
      await clearFilter(page, USER_BLOCK);
    });

    await test.step('Filter by the role user among the own names — the 60 users are found', async () => {
      await fillText(page, USER_BLOCK, 'Name', label);
      await fillRole(page, USER_BLOCK, 'USER', 'user-filter-role');
      await applyFilter(page, USER_BLOCK);
      await expectTotal(page, SEED_COUNT);
      await screenshot(page, 'users-filtered-by-role-user');
      await clearFilter(page, USER_BLOCK);
    });

    await test.step('Filter by the role administrator among the own names — only the own administrator is found', async () => {
      await fillText(page, USER_BLOCK, 'Name', label);
      await fillRole(page, USER_BLOCK, 'ADMIN', 'user-filter-role');
      await applyFilter(page, USER_BLOCK);
      await expectTotal(page, 1);
      await screenshot(page, 'users-filtered-by-role-administrator');
      await clearFilter(page, USER_BLOCK);
    });

    await test.step('Filter by the ID range of the first ten users — ten users are found', async () => {
      await fillText(page, USER_BLOCK, 'Email', emailPrefix);
      await fillNumber(page, USER_BLOCK, 'ID', ids[0], ids[9]);
      await applyFilter(page, USER_BLOCK);
      await expectTotal(page, 10);
      await screenshot(page, 'users-filtered-by-id-range');
      await clearFilter(page, USER_BLOCK);
    });

    await test.step('Type a fractional ID — the field is marked invalid, and valid again once a whole number is typed', async () => {
      const idMinInput = getRow(page, USER_BLOCK, 'ID').getByRole('textbox').first();
      const idMinField = page.getByTestId(USER_BLOCK).getByTestId('user-filter-id-min');
      await idMinInput.fill('1.5');
      await expect(idMinField).toHaveAttribute('invalid', '');
      await screenshot(page, 'users-filter-fractional-id-marked-invalid');
      await idMinInput.fill('1');
      await expect(idMinField).not.toHaveAttribute('invalid', '');
      await screenshot(page, 'users-filter-whole-id-accepted');
      await clearFilter(page, USER_BLOCK);
    });

    await test.step('Filter by creation and update date — all 60 users between yesterday and tomorrow, none for a future start or a past end', async () => {
      await verifyDateRangeFilters(page, USER_BLOCK, 'users', SEED_COUNT, { scopeFilter: ownUsers });
    });

    await test.step('Sort by name — ascending starts with user 01, descending with user 60', async () => {
      await verifySortColumn(page, {
        block: USER_BLOCK, sortCol: 'Name', items: userGridRows(page),
        values: userNames(page),
        setup: { reset: 'all', filter: ownUsers },
        firstAsc: `${label} User 01`, firstDesc: `${label} User ${SEED_COUNT}`, prefix: 'users',
      });
    });

    await test.step('Sort by email — ascending starts with email 01, descending with email 60', async () => {
      await verifySortColumn(page, {
        block: USER_BLOCK, sortCol: 'Email', items: userGridRows(page),
        values: userEmails(page),
        setup: { reset: 'clearAll', filter: ownUsers },
        firstAsc: `${emailPrefix}01@example.com`, firstDesc: `${emailPrefix}${SEED_COUNT}@example.com`, prefix: 'users',
      });
    });

    await test.step('Sort by ID — ascending starts with user 01, descending with user 60', async () => {
      await verifySortColumn(page, {
        block: USER_BLOCK, sortCol: 'ID', items: userGridRows(page),
        values: userNames(page),
        setup: { reset: 'clearAll', filter: ownUsers },
        firstAsc: `${label} User 01`, firstDesc: `${label} User ${SEED_COUNT}`, prefix: 'users',
      });
    });

    // ADMIN < USER alphabetically: ASC → own administrator first; DESC → own seeded users first.
    await test.step('Sort by role — ascending starts with the administrator, descending with a user', async () => {
      await verifySortColumn(page, {
        block: USER_BLOCK, sortCol: 'Role', items: userGridRows(page),
        values: userRoles(page),
        setup: { reset: 'clearAll', filter: { field: 'Name', value: label } },
        firstAsc: 'ADMIN', firstDesc: 'USER', prefix: 'users',
      });
    });

    // The expected order is read from the API, so a host clock that jumps between inserts cannot decide the first row.
    const listPath = `/api/users?email=${encodeURIComponent(emailPrefix)}`;

    await test.step('Sort by creation date — the first five users follow the API order, newest and then oldest first', async () => {
      await verifySortColumnOrder(page, {
        block: USER_BLOCK, sortCol: 'Created At', items: userGridRows(page),
        values: userNames(page),
        setup: { reset: 'Updated At', filter: ownUsers },
        expectedDesc: await apiOrder(request, adminKey, listPath, 'createdAt,desc', 'name'),
        expectedAsc: await apiOrder(request, adminKey, listPath, 'createdAt,asc', 'name'),
        prefix: 'users',
      });
    });

    await test.step('Sort by update date — the first five users follow the API order, newest and then oldest first', async () => {
      await verifySortColumnOrder(page, {
        block: USER_BLOCK, sortCol: 'Updated At', items: userGridRows(page),
        values: userNames(page),
        setup: { reset: 'Created At', filter: ownUsers },
        expectedDesc: await apiOrder(request, adminKey, listPath, 'updatedAt,desc', 'name'),
        expectedAsc: await apiOrder(request, adminKey, listPath, 'updatedAt,asc', 'name'),
        prefix: 'users',
      });
    });

    await test.step('Page through the 60 users — three pages of 20, back to the first, the last and the one before it', async () => {
      await clearFilter(page, USER_BLOCK);
      await resetDefaultSorts(page, USER_BLOCK);
      await fillText(page, USER_BLOCK, 'Email', emailPrefix);
      await applyFilter(page, USER_BLOCK);
      await verifyPagination(page, 'users', SEED_COUNT);
    });
  });

  // ── settings page sizes, activity verification, restore ───────────────────

  test('new administrator changes the page sizes — activity diff, advertisement and user lists follow the sizes, provider profile size kept, restore of the defaults, unsaved edit survives the history, second save, another user unaffected', async ({ request, adminKey, createUser, userAccount, pageAs, unique }) => {
    test.setTimeout(3 * 60 * 1000);
    const { label, slug } = seedLabel(unique);
    await createPlainAds(request, adminKey, `${label} Page Ad`, PAGE_FILL);
    await seedUsersViaApi(request, Array.from({ length: PAGE_FILL }, (_, i) => seedUser(label, slug, 'Page', i + 1)));
    const owner = await createUser({ role: 'ADMIN' });
    const page = await pageAs(owner);

    await test.step('Open the settings — all three page sizes are 20 before any change', async () => {
      const { adsPageSize, providerProfilesPageSize, usersPageSize } = await getPageSizes(page);
      expect(adsPageSize).toBe(20);
      expect(providerProfilesPageSize).toBe(20);
      expect(usersPageSize).toBe(20);
    });

    await test.step('Change the three page sizes to 5, 6 and 7 and save — a success message is shown', async () => {
      await changePageSizes(page, 5, 6, 7);
      await expect(settingsSaved(page)).toBeVisible({ timeout: 8000 });
      await screenshot(page, 'settings-page-sizes-saved');
      await closeNotification(page);
    });

    await test.step('Another user opens the advertisements — the list still shows 20 per page', async () => {
      const userPage = await pageAs(userAccount);
      await userPage.getByRole('tab', { name: /Advertisements|Оголошення/i }).click();
      await adCards(userPage).first().waitFor({ timeout: 8000 });
      await expect(paginationCount(userPage))
        .toContainText('1–20 of');
    });

    await test.step('Open the activity history of the settings — it is a nested screen with the path Home, Settings, Activity and one entry naming all three sizes', async () => {
      await openHistory(page);
      await expect(breadcrumbBack(activityOverlay(page))).toHaveCount(2);
      await expect(closeButton(activityOverlay(page))).toBeVisible();
      // exactly one separator between each of the 3 segments, no doubled "›"
      await expect(breadcrumb(activityOverlay(page))).toHaveText(/^[^›]+›[^›]+›[^›]+$/);
      await expect(activityRow(activityListIn(page)).first())
        .toBeVisible();
      const firstActivityRow = activityRow(activityListIn(page)).first();
      await expect(activityChangesItem(firstActivityRow).filter({ hasText: /Ads per page|Оголошень/i }).first()).toBeVisible();
      await expect(activityChangesItem(firstActivityRow).filter({ hasText: /Users per page|Користувач/i }).first()).toBeVisible();
      await expect(activityChangesItem(firstActivityRow).filter({ hasText: /Provider profiles per page|Постачальників/i }).first()).toBeVisible();
      await screenshot(page, 'settings-activity-after-change');
    });

    await test.step('Close the history with the cross — the settings are shown again', async () => {
      await closeHistory(page, 'x');
      await expect(page.getByTestId('settings-overlay-content')).toBeVisible();
      await screenshot(page, 'settings-shown-after-closing-history-with-cross');
    });

    await test.step('Open the history again and leave through the Home link — everything is closed', async () => {
      await openHistory(page);
      await closeHistory(page, 'home');
      await expect(visibleOverlay(page)).toBeHidden();
      await screenshot(page, 'everything-closed-after-leaving-through-home-link');
    });

    await test.step('Open the Advertisements tab — the list shows 5 per page', async () => {
      await switchToTab(page, 'Advertisements', adCards(page));
      await expect(paginationCount(page))
        .toContainText('1–5 of');
      await screenshot(page, 'settings-advertisements-5-per-page');
    });

    await test.step('Open the Users tab — the list shows 7 per page', async () => {
      await switchToTab(page, 'Users', userGridRows(page));
      await expect(paginationCount(page))
        .toContainText('1–7 of');
      await screenshot(page, 'settings-users-7-per-page');
    });

    // Provider Profiles has too few seeded rows for a page-boundary check (covered by ProviderProfilePaginationScenarioTest); this asserts the field round-trips through save and reload.
    await test.step('Open the settings again — the provider profile size is still 6', async () => {
      const { providerProfilesPageSize } = await getPageSizes(page);
      expect(providerProfilesPageSize).toBe(6);
    });

    await test.step('Open the settings — the path shows only Home and Settings', async () => {
      await openSettings(page);
      // single-link breadcrumb case (Settings itself), one separator only
      await expect(breadcrumb(accountOverlay(page))).toHaveText(/^[^›]+›[^›]+$/);
      await screenshot(page, 'settings-opened-with-short-path');
    });

    await test.step('Restore the latest history entry and save — the settings are shown again with a success message', async () => {
      await openHistory(page);
      await restoreLatestFromActivity(page);
      await expect(activityOverlay(page)).toBeHidden();
      await expect(page.getByTestId('settings-overlay-content')).toBeVisible();
      await expect(settingsSaved(page)).toBeVisible({ timeout: 8000 });
      await screenshot(page, 'settings-restored');
      await closeNotification(page);
    });

    await test.step('Open the history again — it holds three entries: the creation, the change and the restore', async () => {
      await openHistory(page);
      await expect(activityRow(activityListIn(page))).toHaveCount(3);
      await screenshot(page, 'settings-activity-after-restore');
    });

    await test.step('Close the history with the path link and the settings — the Users list is shown again', async () => {
      // closing via the breadcrumb back-link uncovers Settings again (other path than the cross above)
      await closeHistory(page);
      await closeOverlay(page);
      await screenshot(page, 'users-list-after-closing-settings');
    });

    await test.step('Open the Advertisements tab — the list is back to 20 per page', async () => {
      await switchToTab(page, 'Advertisements', adCards(page));
      await expect(paginationCount(page))
        .toContainText('1–20 of');
      await screenshot(page, 'settings-advertisements-restored-20-per-page');
    });

    await test.step('Open the Users tab — the list is back to 20 per page', async () => {
      await switchToTab(page, 'Users', userGridRows(page));
      await expect(paginationCount(page))
        .toContainText('1–20 of');
      await screenshot(page, 'settings-users-restored-20-per-page');
    });

    await test.step('Open the settings again — the provider profile size is back to 20', async () => {
      const { providerProfilesPageSize } = await getPageSizes(page);
      expect(providerProfilesPageSize).toBe(20);
    });

    const tabSizeInput = pageSizeField(page, 'ads');

    await test.step('Type 15 as the advertisements size without saving — the settings show the unsaved value', async () => {
      await openSettings(page);
      await tabSizeInput.click({ clickCount: 3 });
      await tabSizeInput.fill('15');
      await screenshot(page, 'settings-unsaved-size-15-typed');
    });

    await test.step('Open the history and close it again — the unsaved value 15 is still in the settings', async () => {
      await openHistory(page);
      await closeHistory(page);
      await expect(page.getByRole('group', { name: /preferences|налаштування/i })).toBeVisible();
      await expect(tabSizeInput).toHaveValue('15');
      await screenshot(page, 'settings-unsaved-size-15-kept-after-history');
    });

    await test.step('Save the value 15 — a success message is shown', async () => {
      await visibleOverlay(page).getByRole('button', { name: /зберегти|save/i }).click();
      await expect(settingsSaved(page)).toBeVisible({ timeout: 8000 });
      await screenshot(page, 'settings-size-15-saved');
      await closeNotification(page);
    });

    // A second save without closing the overlay must not hit a stale version.
    await test.step('Change the size to 16 and save again without closing the settings — the save is accepted', async () => {
      await saveAdsPageSizeAgain(page, 16);
      await screenshot(page, 'settings-size-16-saved-again');
      await closeNotification(page);
    });
  });

  // ── timeline filter and pagination ────────────────────────────────────────

  test('administrator filters the timeline by actors — advertisement and user entity types, created and updated actions, two actors and removing one, pagination', async ({ request, adminAccount, createUser, pageAs, unique }) => {
    test.setTimeout(3 * 60 * 1000);
    const { label, slug } = seedLabel(unique);
    const pickerPrefix = `${label} Picker`;
    await seedUsersViaApi(request, Array.from({ length: PICKER_FILLER }, (_, i) => seedUser(label, slug, 'Picker', i + 1)));
    // Sorts after every filler name, so the scroll path reaches the picker grid's second page.
    const actor = await createUser({ name: `${pickerPrefix} zz Actor` });
    // A real 100-character name exercises the actor chip's own truncation.
    const maxActor = await createUser({ name: `${unique('Max')} ${MAX_NAME_BASE}`.substring(0, 100) });

    const actorKey = await issueApiKeyViaApi(request, actor);
    const [firstAdId] = await createPlainAds(request, actorKey, `${label} Timeline Ad`, TIMELINE_ADS);
    const current = await request.get(`/api/advertisements/${firstAdId}`);
    const update = await request.put(`/api/advertisements/${firstAdId}`, {
      headers: { Authorization: `Bearer ${actorKey}`, 'If-Match': current.headers()['etag'] },
      data: { title: `${label} Timeline Ad 01 updated`, description: 'Updated for the timeline check.', adKind: 'OFFER' },
    });
    expect(update.ok()).toBe(true);

    const page = await pageAs(adminAccount);

    await test.step('Open the Timeline tab and its filter — the list is sorted by date and the actor picker is visible', async () => {
      await openTimelineTab(page);
      await assertSortStatusLine(page, '↕️ Sort: Date (Descending)');
      await openTimelineFilter(page);
      await assertActorPickerVisible(page, expect, true);
      await screenshot(page, 'timeline-filter-panel-open');
    });

    await test.step('Pick the actor in the narrowed picker list and filter — all 23 entries of that actor, one actor chip', async () => {
      await fillActorPicker(page, actor.name, { narrowTo: pickerPrefix });
      await applyFilter(page, TIMELINE_BLOCK);
      await expectTotal(page, ACTOR_ROWS);
      await expect.poll(() => actorChipCount(page)).toBe(1);
      await screenshot(page, 'timeline-filtered-by-actor');
    });

    await test.step('Add the entity type advertisement to the actor filter — 21 entries, all of them advertisements', async () => {
      await clearFilter(page, TIMELINE_BLOCK);
      await fillActorPicker(page, actor.name, { useSearch: true });
      await fillEntityType(page, 'ADVERTISEMENT');
      await applyFilter(page, TIMELINE_BLOCK);
      await expectTotal(page, TIMELINE_ADS + 1);
      await assertAllRowsHaveType(page, expect, 'advertisement', 'timeline-filtered-by-actor-and-advertisement-type');
    });

    await test.step('Switch the entity type to user — one entry, the registration of the actor', async () => {
      await clearFilter(page, TIMELINE_BLOCK);
      await fillActorPicker(page, actor.name, { useSearch: true });
      await fillEntityType(page, 'USER');
      await applyFilter(page, TIMELINE_BLOCK);
      await expectTotal(page, 1);
      await assertAllRowsHaveType(page, expect, 'user', 'timeline-filtered-by-actor-and-user-type');
    });

    await test.step('Filter the actor by the action created — 22 entries, the registration entries and every created advertisement', async () => {
      await clearFilter(page, TIMELINE_BLOCK);
      await fillActorPicker(page, actor.name, { useSearch: true });
      await fillActionType(page, 'CREATED');
      await applyFilter(page, TIMELINE_BLOCK);
      await expectTotal(page, REGISTRATION_ROWS + TIMELINE_ADS);
      await assertAllRowsHaveAction(page, expect, 'created', 'timeline-filtered-by-actor-and-created-action');
    });

    await test.step('Filter the actor by the action updated — one entry, the one advertisement update', async () => {
      await clearFilter(page, TIMELINE_BLOCK);
      await fillActorPicker(page, actor.name, { useSearch: true });
      await fillActionType(page, 'UPDATED');
      await applyFilter(page, TIMELINE_BLOCK);
      await expectTotal(page, 1);
      await assertAllRowsHaveAction(page, expect, 'updated', 'timeline-filtered-by-actor-and-updated-action');
    });

    await test.step('Add a second actor to the selection — two actor chips and the entries of both actors', async () => {
      await clearFilter(page, TIMELINE_BLOCK);
      await fillActorPicker(page, actor.name, { useSearch: true });
      await fillActorPicker(page, maxActor.name, { useSearch: true });
      await expect.poll(() => actorChipCount(page)).toBe(2);
      await applyFilter(page, TIMELINE_BLOCK);
      await expectTotal(page, ACTOR_ROWS + REGISTRATION_ROWS);
      await screenshot(page, 'timeline-filtered-by-two-actors');
    });

    await test.step('Remove the second actor chip — one chip and the entries of the first actor only', async () => {
      await removeActorChip(page, maxActor.name);
      await expect.poll(() => actorChipCount(page)).toBe(1);
      await applyFilter(page, TIMELINE_BLOCK);
      await expectTotal(page, ACTOR_ROWS);
      await screenshot(page, 'timeline-second-actor-chip-removed');
    });

    await test.step('Go to the next page of the actor entries — the first page shows 1–20, the second page the rest', async () => {
      await expect(paginationCount(page)).toContainText(`1–20 of ${ACTOR_ROWS}`, { timeout: 8000 });
      await goToNextPage(page);
      await expect(paginationCount(page)).toContainText(`21–${ACTOR_ROWS} of ${ACTOR_ROWS}`, { timeout: 8000 });
      await screenshot(page, 'timeline-second-page-of-actor-entries');
    });
  });
});
