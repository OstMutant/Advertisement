/* ── Header ──────────────────────────────────────────────────────────────────
 * Description: Provider Profile e2e coverage in independent tests -- the AccountOverlay
 *   self-service/admin tab (create/edit/moderator-readonly/admin-on-behalf, kind/about/categories/
 *   city/phone/telegram/viber fields, per-channel contact-views-this-month counters), the public
 *   Providers catalog (browsing/filtering/sorting, card Edit button, deep link + sitemap.xml +
 *   crawler meta tags, delete from the catalog card), feedback replies, and the moderation queue.
 *   Every test creates its own users, categories, cities and profiles with names carrying the run
 *   id, and looks only at that data. Per test:
 *   - "user creates a provider profile": empty state, contact field validation, saved view with kind
 *     badge, about text, category, city and contact view counters, field order, Providers tab refresh.
 *   - "user creates a minimal provider profile": no category and no city, the Providers tab
 *     refreshing on Settings close when it was already selected, then the profile is deleted.
 *   - "user edits a provider profile": pre-filled re-edit, second category, activity history, phone-only
 *     edit, outer breadcrumb closes the account window.
 *   - "provider owner sees their contacts in advertisements and settings": new advertisement contact
 *     preview, advertisement contact reveal, then the same contacts as the owner (view and edit),
 *     another user (catalog) and an administrator (Users grid, view and edit), each in its own session.
 *   - "moderator views a user's account": read-only Name, Settings and Provider Profile tabs; no API keys tab;
 *     the creation badge of the API-created profile on the Provider Profile tab.
 *   - "administrator creates a SUPPORT provider profile for a user in the Users list, then that user
 *     edits it": SUPPORT stays visible but disabled for the non-privileged owner, who can still save a change.
 *   - "visitor filters the public Providers catalog": four own profiles (SHOP, SUPPORT, MASTER, SHOP),
 *     own-category scope, card field order, kind/category/city filters.
 *   - "visitor sorts the public Providers catalog": default sort line, Updated/Created sort cycles,
 *     date-range filters.
 *   - "visitor sees promoted profiles in the Providers list": no badge before the fifth review,
 *     promoted profiles first with a badge after it, Promoted only, the Promotion sort turned off and on again.
 *   - "administrator edits other users' provider profiles from the catalog": card Edit button,
 *     overlay Edit button, the administrator's own review and its edit (an apostrophe stays an apostrophe and a line break stays a line break when the form is reopened), no reply trigger for a non-owner.
 *   - "user over the daily review limit submits one more review": the limit message, nothing saved.
 *   - "provider owner writes, edits and deletes the single reply to a review": no add-feedback form for
 *     the owner, no composer once a reply exists, the edit form, deleting brings the Reply button back.
 *   - "user without edit rights sees no Edit button on someone else's profile": someone else's card and overlay, own card.
 *   - "user opens a provider profile by its direct address": overlay, field order, contact reveal, the owner's
 *     view counters, anonymous feedback panel, share button, sitemap.xml, crawler meta tags, card click and
 *     browser Back; a deleted category stays listed struck through.
 *   - "user deletes their own provider profile from the public catalog": confirm dialog, only the own
 *     card removed from the scoped catalog, empty AccountOverlay state, its flagged review and reply
 *     removed from the moderation queue with it.
 *   - "moderator reports and moderates a review and a reply on a provider's profile": report popup, merged queue, profile
 *     link, approve restores both, a link to a deleted profile; the catalog overlay shows the creation badge.
 *   - "moderator pages through a provider's feedback": the scrollable feedback panel with the owner's replies and author names, the
 *     pager counting hidden entries over two pages.
 *   - "moderator works a seven-item moderation queue on a provider's profile": filters, pagination, confirm
 *     violation and the status filter.
 * Usage: run via the Playwright test runner -- `bash playwright/run.sh 04-provider-profile-
 *   flow --ux` (runs alone or with any other spec), or as part of the full e2e suite
 *   (`bash playwright/run.sh e2e --ux`).
 * Uses: @playwright/test (via ./_fixtures and ./_helpers).
 * Env: None.
 * Input: ./_fixtures (test, expect, pageAs, adminAccount, moderatorAccount, adminKey, createUser,
 *   unique), ./_helpers (screenshot, closeNotification, closeOverlay, assertAbsent,
 *   assertVerticalOrder, waitForOverlayClosed, assertRightAligned, accountOverlay, notification,
 *   paginationCount, visibleOverlay), ./_flows/audit.flow,
 *   ./_flows/entity-activity.flow, ./_flows/user-management.flow, ./_flows/delete.flow,
 *   ./_flows/advertisement.flow, ./_flows/advertisement-filter.flow, ./_flows/filter.flow,
 *   ./_flows/settings.flow, ./_flows/category.flow, ./_flows/seed.flow.
 * Outputs: Playwright HTML report entries (one per test). Creates only uniquely named users,
 *   categories, cities, provider profiles, an advertisement, reviews, replies and flags.
 * Returns: exit code from the Playwright test runner -- 0 when every test in this file passes,
 *   non-zero otherwise.
 * ──────────────────────────────────────────────────────────────────────────── */
const { test, expect } = require('./_fixtures');
const { screenshot, closeNotification, closeOverlay, assertAbsent, assertVerticalOrder, waitForOverlayClosed, assertRightAligned, accountOverlay, notification, paginationCount, visibleOverlay, breadcrumbBack, cancelButton, overlayCardHeader, categoryChips, cityChips, dismissNotification, assertInSitemap } = require('./_helpers');
const { runOpenSettingsFlow, runCloseSettingsFlow } = require('./_flows/audit.flow');
const { openEntityActivity, closeEntityActivity, closeOpenEntityActivity, activityRow, activityChanges } = require('./_flows/entity-activity.flow');
const { runNavigateToUsersTabFlow, runOpenUserEditViaListFlow, runOpenUserViewDialogFlow, closeUserOverlay } = require('./_flows/user-management.flow');
const { confirmDeleteDialog } = require('./_flows/delete.flow');
const { openCardOverlay, advertisementOverlay, contactPhoneButton } = require('./_flows/advertisement.flow');
const { runOpenFilterPanelFlow, runFillTitleFilterFlow, runApplyFilterFlow } = require('./_flows/advertisement-filter.flow');
const { verifyDateRangeFilters, openQueryPanel, queryStatusBar, queryBlock, getRow, sortIconOf, applyFilter, clearFilter, fillText, fillRole, goToNextPage, goToPrevPage, goToFirstPage, goToLastPage, assertSortStatusLine } = require('./_flows/filter.flow');
const { setPageSize, changePageSizes, getPageSizes } = require('./_flows/settings.flow');
const { selectInMultiSelectComboBox } = require('./_flows/category.flow');
const { issueApiKeyViaApi, postViaApi, createProviderProfileViaApi, createTaxon } = require('./_flows/seed.flow');

/**
 * The provider profile catalog overlay, inside the given scope.
 * @param {import('@playwright/test').Page | import('@playwright/test').Locator} scope
 * @returns {import('@playwright/test').Locator}
 */
function catalogOverlay(scope) {
  return scope.getByTestId('provider-profile-catalog-overlay');
}

/**
 * The radio button of one provider profile kind in the account overlay.
 * @param {import('@playwright/test').Page} page
 * @param {string} kind the visible label, for example 'MASTER'
 * @returns {import('@playwright/test').Locator}
 */
function providerKindRadio(page, kind) {
  return accountOverlay(page).getByRole('radio', { name: kind });
}

/** Clicks Save in the overlay and dismisses the "Provider profile saved" notification. */
async function saveProviderProfile(page, overlay = accountOverlay(page)) {
  await overlay.getByRole('button', { name: 'Save', exact: true }).click();
  await dismissNotification(page, /Provider profile saved/);
}

/**
 * The card of the notification that shows the given text; Vaadin gives every card the role alert and sets its aria-live.
 * @param {import('@playwright/test').Page} page
 * @param {string|RegExp} text
 * @returns {import('@playwright/test').Locator}
 */
function notificationCardWith(page, text) {
  return page.getByRole('alert').filter({ has: notification(page).filter({ hasText: text }) });
}

const CATALOG_BLOCK = 'provider-profile-query-block';
const MOD_BLOCK = 'moderation-query-block';

const bearer = key => ({ Authorization: `Bearer ${key}` });
const escapeRegExp = text => text.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
// Matches a unique name without matching a longer name that merely starts with it ("x-5" vs "x-50").
const named = name => new RegExp(`(?<![\\w-])${escapeRegExp(name)}(?![\\w-])`);

// Container selectors spelled out once; each takes the page or locator to search in.
function moderationCard(root) { return root.getByTestId('moderation-card'); }
function moderationView(page) { return page.getByTestId('moderation-view'); }
function feedbackPanelIn(root) { return root.getByTestId('feedback-panel'); }
function feedbackEntries(root) { return root.getByTestId('feedback-entry'); }
function replyPanelIn(root) { return root.getByTestId('feedback-reply'); }
function button(root, name) { return root.getByRole('button', { name, exact: true }); }
function providerProfileCard(root) { return root.getByTestId('provider-profile-card'); }
function kindBadge(root, kind) { return root.getByText(kind, { exact: true }); }
function providerProfileCardOfKind(page, kind) { return providerProfileCard(page).filter({ has: kindBadge(page, kind) }); }
function contactViews(root) { return root.getByTestId('provider-profile-contact-views'); }
function contactPreview(root) { return root.getByTestId('advertisement-contact-preview'); }
function contactRevealPanel(root) { return root.getByTestId('contact-reveal-panel'); }

const ANY_KIND = /^(Shop|Master|Support)$/;

// ── REST preconditions ───────────────────────────────────────────────────────

// Soft-deletes a taxon through the REST API, sending the version it was last read at.
async function softDeleteTaxon(request, adminKey, taxonId) {
  const headers = { Authorization: `Bearer ${adminKey}` };
  const current = await request.get(`/api/taxons/${taxonId}`, { headers });
  expect(current.ok()).toBeTruthy();
  const deleted = await request.delete(`/api/taxons/${taxonId}`, { headers: { ...headers, 'If-Match': current.headers()['etag'] } });
  expect(deleted.status()).toBe(204);
}

const seedCategory = (request, adminKey, unique, label) => createTaxon(request, adminKey, unique, 'CATEGORY', label);
const seedCity = (request, adminKey, unique, label) => createTaxon(request, adminKey, unique, 'CITY', label);

function profileBody({ kind, about, categories = [], city, phone, telegram, viber }) {
  return { kind, about, categoryIds: categories.map(c => c.id), cityTaxonId: city?.id, phone, telegram, viber };
}

// Registers an owner (createUser options as given) and creates its single profile through the REST API.
async function createOwnerWithProfile(request, createUser, body, userOptions) {
  const owner = await createUser(userOptions);
  const key = await issueApiKeyViaApi(request, owner);
  const profile = await createProviderProfileViaApi(request, key, body);
  return { owner, key, body, profileId: profile.id };
}

async function reviewViaApi(request, reviewer, profileId, rating, text) {
  const key = await issueApiKeyViaApi(request, reviewer);
  const feedback = await postViaApi(request, key, `/api/provider-profiles/${profileId}/feedback`, { rating, text });
  return { key, feedbackId: feedback.id };
}

async function replyViaApi(request, ownerKey, feedbackId, text) {
  return postViaApi(request, ownerKey, `/api/feedback/${feedbackId}/reply`, { text });
}

async function flagViaApi(request, key, path, reason) {
  const response = await request.post(path, { headers: bearer(key), data: { reason } });
  if (!response.ok()) throw new Error(`POST ${path} failed: ${response.status()} ${await response.text()}`);
}

async function approveViaApi(request, key, feedbackId) {
  const response = await request.post(`/api/moderation/feedback/${feedbackId}/approve`, { headers: bearer(key) });
  if (!response.ok()) throw new Error(`approve of feedback ${feedbackId} failed: ${response.status()} ${await response.text()}`);
}

// A MASTER profile with 4 reviews by distinct reviewers (returned too), the owner's reply to each, and a reporter's flags on reviews 1, 2 and 4.
async function seedFlaggedReviews(request, adminKey, createUser, unique) {
  const category = await seedCategory(request, adminKey, unique, 'Vehicles');
  const city = await seedCity(request, adminKey, unique, 'Kyiv');
  const master = await createOwnerWithProfile(request, createUser, profileBody({
    kind: 'MASTER', about: 'Master craftsman offering on-site vehicle repair.', categories: [category], city,
  }));
  const tag = unique('Queue');
  const feedbackTexts = [1, 2, 3, 4].map(n => `Scroll test feedback ${n}.`);
  const feedbackIds = [];
  const reviewers = [];
  for (let i = 0; i < feedbackTexts.length; i++) {
    const reviewer = await createUser();
    reviewers.push(reviewer);
    const { feedbackId } = await reviewViaApi(request, reviewer, master.profileId, (i % 5) + 1, feedbackTexts[i]);
    await replyViaApi(request, master.key, feedbackId, `Scroll test reply ${i + 1}.`);
    feedbackIds.push(feedbackId);
  }
  const reporterKey = await issueApiKeyViaApi(request, await createUser());
  for (const i of [0, 1, 3]) {
    await flagViaApi(request, reporterKey, `/api/feedback/${feedbackIds[i]}/flags`, `${tag}: flagged feedback ${i + 1}`);
  }
  return { master, tag, feedbackTexts, feedbackIds, reporterKey, reviewers };
}

// Four profiles in two own categories and cities; the master is edited again so its update time is the latest.
async function seedCatalogProfiles(request, adminKey, createUser, unique) {
  const vehicles = await seedCategory(request, adminKey, unique, 'Vehicles');
  const electronics = await seedCategory(request, adminKey, unique, 'Electronics');
  const lviv = await seedCity(request, adminKey, unique, 'Lviv');
  const kyiv = await seedCity(request, adminKey, unique, 'Kyiv');
  const marker = unique('Catalog');

  const shopOne = await createOwnerWithProfile(request, createUser, profileBody({
    kind: 'SHOP', about: 'Retail shop for electronics and vehicle accessories.', categories: [electronics, vehicles], city: lviv,
  }), { name: `${marker} shop one` });
  const support = await createOwnerWithProfile(request, createUser, profileBody({
    kind: 'SUPPORT', about: 'Support profile for vehicles.', categories: [vehicles], city: kyiv,
  }), { name: `${marker} support`, role: 'MODERATOR' });
  const master = await createOwnerWithProfile(request, createUser, profileBody({
    kind: 'MASTER', about: 'Master craftsman offering on-site vehicle repair.', categories: [vehicles], city: lviv,
  }), { name: `${marker} master` });
  const shopTwo = await createOwnerWithProfile(request, createUser, profileBody({
    kind: 'SHOP', about: 'Retail shop for electronics and accessories.', categories: [electronics], city: kyiv,
  }), { name: `${marker} shop two` });

  const current = await request.get(`/api/provider-profiles/${master.profileId}`);
  const reEdit = await request.put(`/api/provider-profiles/${master.profileId}`, {
    headers: { ...bearer(master.key), 'If-Match': current.headers()['etag'] },
    data: { ...master.body, about: 'Master craftsman offering on-site vehicle repair, now also on weekends.' },
  });
  expect(reEdit.status()).toBe(200);
  return { vehicles, electronics, kyiv, shopOne, support, master, shopTwo };
}

// ── UI helpers ───────────────────────────────────────────────────────────────

// Routes the Telegram link host to an empty page, so the new tab opens at once and the test only checks its address.
async function stubTelegramLink(page) {
  await page.context().route('https://t.me/**', route =>
    route.fulfill({ status: 200, contentType: 'text/html', body: '<!doctype html><html><body></body></html>' })
  );
}

async function assertContactReveal(page, panel, screenshotPrefix) {
  await expect(overlayCardHeader(panel, /contacts/i)).toBeVisible();
  await expect(contactPhoneButton(panel)).toBeVisible();
  await expect(panel.getByRole('button', { name: /telegram/i })).toBeVisible();
  await expect(panel.getByRole('button', { name: /viber/i })).toBeVisible();
  await screenshot(page, `${screenshotPrefix}-contact-reveal-panel`);

  await contactPhoneButton(panel).click();
  await expect(panel.getByText('+380507654321', { exact: true })).toBeVisible();
  await screenshot(page, `${screenshotPrefix}-contact-reveal-phone-revealed`);

  await stubTelegramLink(page);
  const [telegramTab] = await Promise.all([
    page.context().waitForEvent('page'),
    panel.getByRole('button', { name: /telegram/i }).click(),
  ]);
  await telegramTab.waitForURL('**/t.me/electro_master', { waitUntil: 'commit', timeout: 10000 });
  expect(telegramTab.url()).toContain('t.me/electro_master');
  await telegramTab.close();
}

async function openProviderProfileTab(page) {
  await accountOverlay(page).getByRole('tab', { name: /provider profile|профіль провайдера/i }).click();
}

function aboutField(overlay) {
  return overlay.getByRole('textbox', { name: /^(About|Про себе)$/ });
}

async function fillAbout(page, text, overlay = accountOverlay(page)) {
  await aboutField(overlay).fill(text);
}

async function selectCategory(page, name) {
  const box = accountOverlay(page).getByTestId('provider-profile-categories-field');
  await selectInMultiSelectComboBox(page, box, name);
}

async function selectedCategoryNames(page) {
  return accountOverlay(page).getByTestId('provider-profile-categories-field')
    .evaluate(el => (el.selectedItems || []).map(i => i.label));
}

const cityCombo = page => accountOverlay(page).getByRole('combobox', { name: /city|місто/i });

const emptyProfileText = page => accountOverlay(page).getByText(/haven't created a provider profile yet|ще не створили профіль/i);

async function selectCity(page, name) {
  const box = cityCombo(page);
  await box.click();
  await box.fill(name);
  await page.getByRole('option', { name: named(name) }).first().click();
}

async function openProvidersTab(page) {
  await page.getByRole('tab', { name: 'Providers' }).click();
  await expect(page.getByTestId('providers-view')).toBeVisible();
}

async function openCatalogQuery(page) {
  if (await queryBlock(page, CATALOG_BLOCK).isVisible()) return;
  await queryStatusBar(page).click();
  await expect(queryBlock(page, CATALOG_BLOCK)).toBeVisible();
}

// Types the text into a catalog multi-select filter and picks the one matching item.
async function pickCatalogMultiSelect(page, testId, text) {
  const combo = queryBlock(page, CATALOG_BLOCK).getByTestId(testId);
  await combo.getByRole('combobox').click();
  await page.keyboard.type(text);
  const item = page.getByRole('option', { name: named(text) }).first();
  await item.waitFor({ state: 'visible', timeout: 5000 });
  await item.click();
  await page.keyboard.press('Escape');
}

async function pickCatalogCity(page, name) {
  const input = queryBlock(page, CATALOG_BLOCK).getByTestId('provider-profile-filter-city').getByRole('combobox');
  await input.click();
  await input.fill(name);
  await page.getByRole('option', { name: named(name) }).first().click();
}

// Clears the catalog filter, applies the given categories/kind/city and waits for the result.
async function applyCatalogFilter(page, { categories, kind, city }) {
  await openCatalogQuery(page);
  await clearFilter(page, CATALOG_BLOCK);
  for (const category of categories) {
    await pickCatalogMultiSelect(page, 'provider-profile-filter-categories', category.name);
  }
  if (kind) await pickCatalogMultiSelect(page, 'provider-profile-filter-kind', kind);
  if (city) await pickCatalogCity(page, city.name);
  await applyFilter(page, CATALOG_BLOCK);
}

const catalogCard = (page, owner) => providerProfileCard(page)
  .filter({ has: page.getByRole('heading', { name: named(owner.name) }) });

async function reportDialogSubmit(page, reasonText) {
  const dialog = page.getByRole('dialog', { name: /^(Report this content\?|Поскаржитися на цей контент\?)$/ });
  const confirm = dialog.getByRole('button', { name: /^(Report|Поскаржитися)$/ });
  await expect(confirm).toBeVisible();
  await dialog.getByTestId('report-reason-field-text').getByRole('textbox').fill(reasonText);
  await confirm.click();
  await expect(confirm).toBeHidden();
}

// Opens the Moderation tab's query panel if needed and shows only the queue items whose reason starts with the given text.
async function scopeModerationQueue(page, reasonText, fillExtra) {
  await queryStatusBar(moderationView(page)).waitFor({ state: 'visible', timeout: 10000 });
  if (!(await queryBlock(page, MOD_BLOCK).isVisible())) await openQueryPanel(page, MOD_BLOCK);
  await clearFilter(page, MOD_BLOCK);
  await fillText(page, MOD_BLOCK, 'Reason', reasonText);
  if (fillExtra) await fillExtra();
  await applyFilter(page, MOD_BLOCK);
}

const deepLink = profileId => `/providers/${profileId}-profile`;

test.describe('Provider Profile flow', () => {

  test('user creates a provider profile — empty state, contact field validation, saved view with kind badge, about text, category, city and contact view counters, field order, Providers tab refresh without a page reload', async ({ pageAs, createUser, adminKey, request, unique }) => {
    const user = await createUser();
    const category = await seedCategory(request, adminKey, unique, 'Electronics');
    const city = await seedCity(request, adminKey, unique, 'Lviv');
    const page = await pageAs(user);

    const phoneField = page.getByTestId('provider-profile-phone-field').getByRole('textbox');
    const telegramField = page.getByTestId('provider-profile-telegram-field').getByRole('textbox');
    const viberField = page.getByTestId('provider-profile-viber-field').getByRole('textbox');

    await test.step('Open the Provider Profile tab in the account settings — a message says no profile exists yet', async () => {
      await runOpenSettingsFlow(page);
      await openProviderProfileTab(page);
      await expect(emptyProfileText(page)).toBeVisible();
      await screenshot(page, 'provider-profile-tab-empty');
    });

    await test.step('Start a new profile and fill in kind, about text, category and city — the contacts have their own titled card below the main card', async () => {
      await accountOverlay(page).getByRole('button', { name: 'Create Profile' }).click();

      await accountOverlay(page).getByRole('radio', { name: 'MASTER' }).first().click();
      await fillAbout(page, 'Professional electronics repair and installation services.');
      await selectCategory(page, category.name);
      await selectCity(page, city.name);

      await expect(accountOverlay(page).getByRole('group', { name: /provider profile/i })).toBeVisible();
      const contactsCard = accountOverlay(page).getByRole('group', { name: /contacts/i });
      await expect(contactsCard).toBeVisible();
      await expect(contactsCard.getByTestId('provider-profile-telegram-field')).toBeVisible();
      await expect(contactsCard.getByTestId('provider-profile-viber-field')).toBeVisible();
    });

    await test.step('Save with a wrong phone, Telegram and Viber — a "Validation failed" message appears and nothing is saved', async () => {
      await phoneField.fill('not-a-phone');
      await telegramField.fill('a');
      await viberField.fill('123');
      await accountOverlay(page).getByRole('button', { name: 'Save', exact: true }).click();
      await expect(notification(page).filter({ hasText: /Validation failed/ }).first()).toBeVisible();
      await expect(notificationCardWith(page, /Validation failed/).first()).toHaveAttribute('aria-live', 'assertive');
      await closeNotification(page);
      await screenshot(page, 'provider-profile-contact-validation-error');
    });

    await test.step('Enter a valid phone, Telegram name and Viber number — the form shows the new values', async () => {
      await phoneField.fill('+380501234567');
      await telegramField.fill('electro_master');
      await viberField.fill('+380509876543');
      await screenshot(page, 'provider-profile-create-form-filled');
    });

    await test.step('Save the profile — a "saved" message appears and the view shows the Master badge, the category and the city', async () => {
      await accountOverlay(page).getByRole('button', { name: 'Save', exact: true }).click();
      await expect(notification(page).filter({ hasText: /Provider profile saved/ }).first()).toBeVisible();
      await expect(notificationCardWith(page, /Provider profile saved/).first()).toHaveAttribute('aria-live', 'polite');
      await closeNotification(page);

      // Save now switches straight to View -- no Cancel click needed (Tabs never re-fires a click on an already-selected tab).
      await expect(kindBadge(accountOverlay(page), 'Master')).toBeVisible();
      await expect(categoryChips(accountOverlay(page)).getByRole('listitem')).toContainText(category.name);
      await expect(cityChips(accountOverlay(page)).getByRole('listitem')).toContainText(city.name);
    });

    await test.step('Look at the contact view counters — phone, Telegram and Viber show the saved values with 0 views, and the caption names the profile page', async () => {
      const counters = contactViews(accountOverlay(page));
      await expect(counters).toBeVisible();
      await expect(counters.getByText(/profile page/)).toBeVisible();
      await expect(counters.getByText('Phone: +380501234567 (0)', { exact: true })).toBeVisible();
      await expect(counters.getByText('Telegram: electro_master (0)', { exact: true })).toBeVisible();
      await expect(counters.getByText('Viber: +380509876543 (0)', { exact: true })).toBeVisible();
    });

    await test.step('Check the order of the saved view — title, about text, categories, city, kind badge and dates follow each other from top to bottom', async () => {
      await assertVerticalOrder(page, expect, [
        overlayCardHeader(accountOverlay(page), 'Provider Profile'),
        accountOverlay(page).getByTestId('overlay-view-description'),
        categoryChips(accountOverlay(page)),
        cityChips(accountOverlay(page)),
        kindBadge(accountOverlay(page), 'Master'),
        accountOverlay(page).getByTestId('entity-meta'),
      ], 'provider-profile-saved-view-with-counters-in-order');
    });

    await test.step('Close the settings and open the Providers tab — the new profile is listed without a page reload', async () => {
      await runCloseSettingsFlow(page);
      await openProvidersTab(page);
      await expect(catalogCard(page, user).filter({ hasText: 'MASTER' })).toBeVisible();
      await screenshot(page, 'providers-tab-lists-new-profile');
    });
  });

  test('user creates a minimal provider profile — no category and no city so those rows are absent, field order of the account view, the already selected Providers tab refreshes when Settings closes, profile deleted at the end', async ({ pageAs, createUser }) => {
    const user = await createUser();
    const page = await pageAs(user);

    await test.step('Open the Providers tab — no card of this user is listed yet', async () => {
      // Settings is a modal overlay, not a tab, so closing it fires no tab selection change; the tab must still refresh.
      await openProvidersTab(page);
      await expect(catalogCard(page, user)).toHaveCount(0);
      await screenshot(page, 'providers-tab-without-own-card');
    });

    await test.step('Create a profile with only a kind and an about text — it is saved', async () => {
      await runOpenSettingsFlow(page);
      await openProviderProfileTab(page);

      await accountOverlay(page).getByRole('button', { name: 'Create Profile' }).click();
      await accountOverlay(page).getByRole('radio', { name: 'MASTER' }).first().click();
      await fillAbout(page, 'Minimal profile: kind and about only, no category, no city.');
      await saveProviderProfile(page);
    });

    await test.step('Close the settings without switching tabs — the Providers tab now lists the new card', async () => {
      await runCloseSettingsFlow(page);
      await expect(catalogCard(page, user)).toBeVisible();
      await screenshot(page, 'providers-tab-lists-card-after-settings-closed');
    });

    await test.step('Reopen the profile in the settings — no category or city rows, and the remaining fields keep their order', async () => {
      await runOpenSettingsFlow(page);
      await openProviderProfileTab(page);

      const profileView = accountOverlay(page);
      await expect(kindBadge(profileView, 'Master')).toBeVisible();
      await assertAbsent(expect, categoryChips(profileView));
      await assertAbsent(expect, cityChips(profileView));
      await assertVerticalOrder(page, expect, [
        overlayCardHeader(profileView, 'Provider Profile'),
        profileView.getByTestId('overlay-view-description'),
        kindBadge(profileView, 'Master'),
        profileView.getByTestId('entity-meta'),
      ], 'provider-profile-minimal-view-in-order');
    });

    await test.step('Delete the profile and confirm — the empty-profile message is shown again', async () => {
      await accountOverlay(page).getByRole('button', { name: 'Delete', exact: true }).click();
      await confirmDeleteDialog(page);
      await expect(emptyProfileText(page)).toBeVisible();
      await screenshot(page, 'provider-profile-tab-empty-after-delete');
    });
  });

  test('user edits a provider profile — saved values pre-filled when editing again, second category added, activity history with changes, phone-only edit with its own history entry, history closed by the outer breadcrumb', async ({ pageAs, createUser, adminKey, request, unique }) => {
    const electronics = await seedCategory(request, adminKey, unique, 'Electronics');
    const vehicles = await seedCategory(request, adminKey, unique, 'Vehicles');
    const city = await seedCity(request, adminKey, unique, 'Lviv');
    const { owner } = await createOwnerWithProfile(request, createUser, profileBody({
      kind: 'MASTER',
      about: 'Professional electronics repair and installation services.',
      categories: [electronics],
      city,
      phone: '+380501234567',
      telegram: 'electro_master',
      viber: '+380509876543',
    }));
    const page = await pageAs(owner);

    await test.step('Open the saved profile after a fresh sign-in — the category from the earlier save is shown', async () => {
      await runOpenSettingsFlow(page);
      await openProviderProfileTab(page);

      // Re-fetched from the server on this fresh login -- proves the saved data actually persisted.
      await expect(categoryChips(accountOverlay(page)).getByRole('listitem')).toContainText(electronics.name);
      await screenshot(page, 'provider-profile-saved-view-before-edit');
    });

    await test.step('Click Edit — the form is pre-filled with the saved category, about text and city', async () => {
      await accountOverlay(page).getByRole('button', { name: 'Edit', exact: true }).click();

      // The category box must show the previously saved category, not stay empty.
      await expect(async () => {
        const names = await selectedCategoryNames(page);
        expect(names).toContain(electronics.name);
      }).toPass();
      await expect(aboutField(accountOverlay(page))).toContainText('Professional electronics');
      await expect(cityCombo(page)).toHaveValue(city.name);
      await screenshot(page, 'provider-profile-edit-form-prefilled');
    });

    await test.step('Change the kind to Shop, add a second category and save — the view shows the Shop badge and both categories', async () => {
      await accountOverlay(page).getByRole('radio', { name: 'SHOP' }).first().click();
      await selectCategory(page, vehicles.name);

      await saveProviderProfile(page);

      // Save now switches straight to View -- assert the rendered chips/badge instead of raw form fields.
      await expect(kindBadge(accountOverlay(page), 'Shop')).toBeVisible();
      await expect(categoryChips(accountOverlay(page)).getByRole('listitem')).toContainText([electronics.name, vehicles.name]);
      await screenshot(page, 'provider-profile-saved-view-after-edit');
    });

    await test.step('Open the activity history — two entries are listed with what changed', async () => {
      const activityList = await openEntityActivity(page);
      await expect(activityRow(activityList)).toHaveCount(2);
      await screenshot(page, 'provider-profile-activity-two-entries');
    });

    await test.step('Change only the phone number and save — the view is shown again', async () => {
      await closeEntityActivity(page, 'parent');
      await accountOverlay(page).getByRole('button', { name: 'Edit', exact: true }).click();
      const phoneField = page.getByTestId('provider-profile-phone-field').getByRole('textbox');
      await phoneField.fill('+380507654321');
      await phoneField.blur(); // TextField syncs on blur, not per keystroke -- no other field to blur into here
      await saveProviderProfile(page);
      await screenshot(page, 'provider-profile-saved-view-after-phone-edit');
    });

    await test.step('Open the activity history again — a third entry shows only the phone number as changed', async () => {
      const phoneActivityList = await openEntityActivity(page);
      await expect(activityRow(phoneActivityList)).toHaveCount(3);
      // The row shows every field's current value; only actually-changed fields get the "old → new" arrow.
      const latestChanges = activityChanges(activityRow(phoneActivityList).nth(0));
      await expect(latestChanges).toContainText('Phone: +380501234567 → +380507654321');
      await expect(latestChanges).not.toContainText(/Category:[^•]*→/);
      await screenshot(page, 'provider-profile-activity-phone-change-only');
    });

    await test.step('Close the history with the outer breadcrumb — the whole account window closes', async () => {
      await closeOpenEntityActivity(page, 'outer');
      await expect(visibleOverlay(page)).toHaveCount(0);
      await screenshot(page, 'account-window-closed-from-history');
    });
  });

  test('provider owner sees their contacts in advertisements and settings — read-only contact preview in a new advertisement, contact reveal on the advertisement, contacts in the owner\'s profile view and edit form, another user\'s view with reveal buttons only, administrator\'s view and edit form', async ({ pageAs, adminAccount, createUser, adminKey, request, unique }) => {
    const electronics = await seedCategory(request, adminKey, unique, 'Electronics');
    const city = await seedCity(request, adminKey, unique, 'Lviv');
    const { owner, key } = await createOwnerWithProfile(request, createUser, profileBody({
      kind: 'MASTER',
      about: 'Professional electronics repair and installation services.',
      categories: [electronics],
      city,
      phone: '+380507654321',
      telegram: 'electro_master',
      viber: '+380509876543',
    }));
    const adTitle = unique('Contact Reveal Fixture Ad');
    await postViaApi(request, key, '/api/advertisements', {
      title: adTitle,
      description: 'Fixture ad for the advertisement-side contact reveal test.',
      adKind: 'OFFER',
      categoryIds: [electronics.id],
      cityTaxonId: city.id,
    });
    const page = await pageAs(owner);

    await test.step('Open the new advertisement form — the contacts of the own provider profile are shown read-only', async () => {
      await page.getByRole('tab', { name: 'Advertisements' }).first().click();
      await page.getByRole('button', { name: /add advertisement|додати оголошення/i }).click();
      const overlay = advertisementOverlay(page);
      await overlay.waitFor({ timeout: 5000 });

      const preview = contactPreview(overlay);
      await expect(preview).toBeVisible();
      await expect(overlay.getByRole('group', { name: /contacts/i })).toBeVisible();
      await expect(preview.getByTitle(/profile/i).filter({ hasText: '+380507654321' })).toBeVisible();
      await expect(preview.getByTitle(/profile/i).filter({ hasText: 'electro_master' })).toBeVisible();
      await expect(preview.getByTitle(/profile/i).filter({ hasText: '+380509876543' })).toBeVisible();
      await screenshot(page, 'advertisement-create-contact-preview');
    });

    await test.step('Cancel the new advertisement — the form closes', async () => {
      await cancelButton(advertisementOverlay(page)).click();
      await waitForOverlayClosed(page);
    });

    await test.step('Open the existing advertisement and reveal its contacts — the phone shows in place and Telegram opens its link, using the owner\'s profile contacts', async () => {
      await runOpenFilterPanelFlow(page, expect);
      await runFillTitleFilterFlow(page, adTitle);
      await runApplyFilterFlow(page, expect);

      const card = page.getByTestId('advertisement-card').filter({ has: page.getByRole('heading', { name: named(adTitle) }) }).first();
      const overlay = await openCardOverlay(page, card, 'contact-reveal-fixture');

      await assertContactReveal(page, contactRevealPanel(overlay), 'advertisement');
    });

    const contactsHeader = /contacts|контакти/i;

    await test.step('Open the own profile in the settings — a Contacts header sits above the saved values, each with zero views', async () => {
      await closeOverlay(page);
      await runOpenSettingsFlow(page);
      await openProviderProfileTab(page);

      const counters = contactViews(accountOverlay(page));
      await expect(overlayCardHeader(counters)).toHaveText(contactsHeader);
      await expect(counters.getByText('Phone: +380507654321 (0)', { exact: true })).toBeVisible();
      await expect(counters.getByText('Telegram: electro_master (0)', { exact: true })).toBeVisible();
      await expect(counters.getByText('Viber: +380509876543 (0)', { exact: true })).toBeVisible();
      await screenshot(page, 'provider-profile-contacts-owner-view');
    });

    await test.step('Click Edit — the same values are shown in a Contacts card with input fields', async () => {
      await accountOverlay(page).getByRole('button', { name: 'Edit', exact: true }).click();
      await expect(accountOverlay(page).getByRole('group', { name: contactsHeader })).toBeVisible();
      await expect(page.getByTestId('provider-profile-phone-field').getByRole('textbox')).toHaveValue('+380507654321');
      await expect(page.getByTestId('provider-profile-telegram-field').getByRole('textbox')).toHaveValue('electro_master');
      await expect(page.getByTestId('provider-profile-viber-field').getByRole('textbox')).toHaveValue('+380509876543');
      await screenshot(page, 'provider-profile-contacts-owner-edit');
    });

    await test.step('Cancel the edit and close the settings — the account window closes', async () => {
      await accountOverlay(page).getByRole('button', { name: 'Cancel', exact: true }).click();
      await runCloseSettingsFlow(page);
    });

    const visitor = await createUser();
    const visitorPage = await pageAs(visitor);

    await test.step('Another signed-in user opens the profile card — a Contacts header with reveal buttons only, no stored values and no Edit button', async () => {
      await openProvidersTab(visitorPage);
      await applyCatalogFilter(visitorPage, { categories: [electronics] });

      await catalogCard(visitorPage, owner).click();
      const overlay = catalogOverlay(visitorPage);
      await overlay.waitFor({ timeout: 5000 });
      const panel = contactRevealPanel(overlay);
      await expect(overlayCardHeader(panel)).toHaveText(contactsHeader);
      await expect(contactPhoneButton(panel)).toBeVisible();
      await expect(panel.getByRole('button', { name: /telegram/i })).toBeVisible();
      await expect(panel.getByRole('button', { name: /viber/i })).toBeVisible();
      await expect(overlay).not.toContainText('+380507654321');
      await assertAbsent(expect, overlay.getByTestId('overlay-header-actions').getByRole('button', { name: 'Edit', exact: true }));
      await screenshot(visitorPage, 'provider-profile-contacts-visitor-view');
    });

    await test.step('The other user reveals the phone — the number is shown in place', async () => {
      const panel = contactRevealPanel(catalogOverlay(visitorPage));
      await contactPhoneButton(panel).click();
      await expect(panel.getByText('+380507654321', { exact: true })).toBeVisible();
      await screenshot(visitorPage, 'provider-profile-contacts-visitor-phone-revealed');
      await closeOverlay(visitorPage);
    });

    const adminPage = await pageAs(adminAccount);

    await test.step('The administrator opens the owner\'s account from the Users list — the Provider Profile view shows the Contacts header with values and one view of the phone', async () => {
      await runNavigateToUsersTabFlow(adminPage, expect);
      await runOpenUserViewDialogFlow(adminPage, owner.email);
      await openProviderProfileTab(adminPage);

      const counters = contactViews(accountOverlay(adminPage));
      await expect(overlayCardHeader(counters)).toHaveText(contactsHeader);
      await expect(counters.getByText('Phone: +380507654321 (1)', { exact: true })).toBeVisible();
      await screenshot(adminPage, 'provider-profile-contacts-admin-view');
    });

    await test.step('The administrator clicks Edit — the form shows the same phone and Telegram values', async () => {
      await accountOverlay(adminPage).getByRole('button', { name: 'Edit', exact: true }).click();
      await expect(adminPage.getByTestId('provider-profile-phone-field').getByRole('textbox')).toHaveValue('+380507654321');
      await expect(adminPage.getByTestId('provider-profile-telegram-field').getByRole('textbox')).toHaveValue('electro_master');
      await screenshot(adminPage, 'provider-profile-contacts-admin-edit');
    });

    await test.step('The administrator cancels and opens the Settings tab of the owner — no Save button and the page size field cannot be edited', async () => {
      await accountOverlay(adminPage).getByRole('button', { name: 'Cancel', exact: true }).click();

      await accountOverlay(adminPage).getByRole('tab', { name: 'Settings' }).click();
      await expect(accountOverlay(adminPage).getByRole('button', { name: 'Save' })).toHaveCount(0);
      await expect(accountOverlay(adminPage).getByRole('spinbutton').first()).not.toBeEditable();
      await screenshot(adminPage, 'provider-profile-admin-foreign-settings-readonly');
      await closeUserOverlay(adminPage);
    });
  });

  test('moderator views a user\'s account — Name, Settings and Provider Profile tabs are read-only, both saved categories visible, no Edit, Create or Save button, no API keys tab on another user\'s account, creation badge on the profile created through the API', async ({ pageAs, moderatorAccount, createUser, adminKey, request, unique }) => {
    const electronics = await seedCategory(request, adminKey, unique, 'Electronics');
    const vehicles = await seedCategory(request, adminKey, unique, 'Vehicles');
    const city = await seedCity(request, adminKey, unique, 'Lviv');
    const { owner } = await createOwnerWithProfile(request, createUser, profileBody({
      kind: 'SHOP',
      about: 'Professional electronics repair and installation services.',
      categories: [electronics, vehicles],
      city,
    }));
    const page = await pageAs(moderatorAccount);

    await test.step('Open the user\'s account from the Users list — the Name tab has no Edit button', async () => {
      await runNavigateToUsersTabFlow(page, expect);
      await runOpenUserViewDialogFlow(page, owner.email);

      await expect(accountOverlay(page).getByRole('button', { name: 'Edit' })).toHaveCount(0);
      await screenshot(page, 'moderator-account-name-tab-readonly');
    });

    await test.step('Open the Settings tab — no Save or Discard button, the page size field is read-only, and there is no API keys tab', async () => {
      await accountOverlay(page).getByRole('tab', { name: 'Settings' }).click();
      await expect(accountOverlay(page).getByRole('button', { name: 'Save' })).toHaveCount(0);
      await expect(accountOverlay(page).getByRole('button', { name: 'Discard changes' })).toHaveCount(0);
      await expect(accountOverlay(page).getByTestId('settings-ads-page-size-field')).toHaveJSProperty('readonly', true);
      await screenshot(page, 'moderator-account-settings-tab-readonly');
      await expect(page.getByRole('tab', { name: 'API keys' })).toHaveCount(0);
    });

    await test.step('Open the Provider Profile tab — both categories and the creation badge are shown, and there is no Edit button', async () => {
      await openProviderProfileTab(page);
      const moderatorChips = categoryChips(accountOverlay(page)).getByRole('listitem');
      await expect(moderatorChips).toHaveCount(2);
      await expect(moderatorChips).toContainText([electronics.name, vehicles.name]);
      await expect(accountOverlay(page).getByRole('button', { name: 'Edit' })).toHaveCount(0);
      await expect(accountOverlay(page).getByText('Created through the API')).toBeVisible();
      await screenshot(page, 'moderator-account-provider-profile-tab-readonly-with-creation-badge');
    });

    await test.step('Close the account window — the Users list is shown again', async () => {
      await closeUserOverlay(page);
    });
  });

  test('administrator creates a SUPPORT provider profile for a user in the Users list, then that user edits it — create and edit through the Users list, SUPPORT visible but disabled for the owner, MASTER and SHOP enabled, owner can still save a change', async ({ pageAs, adminAccount, createUser, adminKey, request, unique }) => {
    const target = await createUser();
    const vehicles = await seedCategory(request, adminKey, unique, 'Vehicles');
    const city = await seedCity(request, adminKey, unique, 'Kyiv');
    const adminPage = await pageAs(adminAccount);

    await test.step('Open the user from the Users list and go to the Provider Profile tab — a message says no profile exists yet', async () => {
      await runNavigateToUsersTabFlow(adminPage, expect);
      await runOpenUserEditViaListFlow(adminPage, target.email);
      await openProviderProfileTab(adminPage);

      await expect(emptyProfileText(adminPage)).toBeVisible();
      await screenshot(adminPage, 'user-provider-profile-tab-empty');
    });

    await test.step('Create a SUPPORT profile with about text, category and city and save — the view shows the Support badge and the city', async () => {
      await accountOverlay(adminPage).getByRole('button', { name: 'Create Profile' }).click();
      // SUPPORT is only offered to a privileged actor -- exercises that branch, untouched elsewhere in this file.
      await accountOverlay(adminPage).getByRole('radio', { name: 'SUPPORT' }).first().click();
      await fillAbout(adminPage, 'Admin-managed support profile for the user.');
      await selectCategory(adminPage, vehicles.name);
      await selectCity(adminPage, city.name);

      await saveProviderProfile(adminPage);

      // Save now switches straight to View -- no Cancel click needed.
      await expect(kindBadge(accountOverlay(adminPage), 'Support')).toBeVisible();
      await expect(cityChips(accountOverlay(adminPage)).getByRole('listitem')).toContainText(city.name);
      await screenshot(adminPage, 'provider-profile-admin-via-users-list-view');
    });

    await test.step('Click Edit and cancel — the form is pre-filled with the saved category and city, and the account window closes', async () => {
      await accountOverlay(adminPage).getByRole('button', { name: 'Edit', exact: true }).click();
      await expect(async () => {
        const names = await selectedCategoryNames(adminPage);
        expect(names).toContain(vehicles.name);
      }).toPass();
      await expect(cityCombo(adminPage)).toHaveValue(city.name);
      await screenshot(adminPage, 'provider-profile-admin-edit-form-prefilled');

      // Cancel from Provider Profile Edit returns to View first (the overlay stays open); closeUserOverlay exits only from View.
      await accountOverlay(adminPage).getByRole('button', { name: 'Cancel', exact: true }).click();
      await closeUserOverlay(adminPage);
    });

    const page = await pageAs(target);

    await test.step('The user opens their own profile for editing — SUPPORT stays visible but disabled, MASTER and SHOP are enabled', async () => {
      await runOpenSettingsFlow(page);
      await openProviderProfileTab(page);

      // SUPPORT stays selectable but disabled, so the Binder can still represent the actor's current value.
      await accountOverlay(page).getByRole('button', { name: 'Edit', exact: true }).click();

      await expect(providerKindRadio(page, 'MASTER')).toHaveCount(1);
      await expect(providerKindRadio(page, 'SHOP')).toHaveCount(1);
      await expect(providerKindRadio(page, 'MASTER')).not.toHaveJSProperty('disabled', true);
      await expect(providerKindRadio(page, 'SHOP')).not.toHaveJSProperty('disabled', true);
      const supportRadio = providerKindRadio(page, 'SUPPORT');
      await expect(supportRadio).toHaveCount(1);
      await expect(supportRadio).toHaveJSProperty('disabled', true);
      await screenshot(page, 'owner-edit-form-support-kind-disabled');
    });

    await test.step('The user changes the about text and saves — the view still shows the Support badge', async () => {
      // the owner can still save a change: the kind sent back is SUPPORT, which is allowed for a profile that already is one
      await fillAbout(page, 'Support profile text changed by its owner.');
      await saveProviderProfile(page);
      await expect(kindBadge(accountOverlay(page), 'Support')).toBeVisible();
      await screenshot(page, 'owner-saved-view-support-after-change');
    });

    await test.step('The user opens the form again and cancels — the view is shown again', async () => {
      await accountOverlay(page).getByRole('button', { name: 'Edit', exact: true }).click();
      await accountOverlay(page).getByRole('button', { name: 'Cancel', exact: true }).click();
    });
  });

  test('visitor filters the public Providers catalog — four own profiles (SHOP, SUPPORT, MASTER, SHOP) limited to the own categories, field order of a card, filters by kind, category and city', async ({ page, adminKey, createUser, request, unique }) => {
    const { vehicles, electronics, kyiv } = await seedCatalogProfiles(request, adminKey, createUser, unique);
    const bothCategories = [vehicles, electronics];
    const container = page.getByTestId('provider-profile-container');
    const cards = providerProfileCard(container);

    await test.step('Open the Providers tab and limit the list to the own categories — four cards: two Shop, one Support, one Master, each with a Share button', async () => {
      await page.goto('/');
      await openProvidersTab(page);
      await openCatalogQuery(page);
      await applyCatalogFilter(page, { categories: bothCategories });

      await expect(cards).toHaveCount(4, { timeout: 10000 });
      await expect(kindBadge(container, 'Shop')).toHaveCount(2);
      await expect(kindBadge(container, 'Support')).toHaveCount(1);
      await expect(kindBadge(container, 'Master')).toHaveCount(1);
      await expect(container.getByRole('button', { name: 'Share' }).first()).toBeVisible();
    });

    await test.step('Look at the first card — title, about text, categories, city, kind badge and dates follow each other from top to bottom', async () => {
      const cardContent = cards.first();
      await assertVerticalOrder(page, expect, [
        cardContent.getByRole('heading'),
        cardContent.getByTestId('provider-profile-card-about'),
        cardContent.getByRole('list', { name: 'Categories:' }),
        cardContent.getByRole('list', { name: 'City:' }),
        kindBadge(cardContent, ANY_KIND),
        cardContent.getByTestId('entity-meta'),
      ], 'providers-catalog-four-own-profiles-first-card-in-order');
    });

    await test.step('Filter by kind Shop — the two shops are listed', async () => {
      await applyCatalogFilter(page, { categories: bothCategories, kind: 'Shop' });
      await expect(cards).toHaveCount(2, { timeout: 10000 });
      await expect(kindBadge(container, 'Shop')).toHaveCount(2);
      await screenshot(page, 'provider-catalog-filter-kind-shop');
    });

    await test.step('Filter by kind Support — only the support profile is listed', async () => {
      await applyCatalogFilter(page, { categories: bothCategories, kind: 'Support' });
      await expect(cards).toHaveCount(1, { timeout: 10000 });
      await expect(kindBadge(container, 'Support')).toBeVisible();
      await screenshot(page, 'provider-catalog-filter-kind-support');
    });

    await test.step('Filter by kind Master — only the master profile is listed', async () => {
      await applyCatalogFilter(page, { categories: bothCategories, kind: 'Master' });
      await expect(cards).toHaveCount(1, { timeout: 10000 });
      await expect(kindBadge(container, 'Master')).toBeVisible();
      await screenshot(page, 'provider-catalog-filter-kind-master');
    });

    await test.step('Filter by category Vehicles — three profiles are listed: one shop, the support and the master', async () => {
      await applyCatalogFilter(page, { categories: [vehicles] });
      await expect(cards).toHaveCount(3, { timeout: 10000 });
      await expect(kindBadge(container, 'Shop')).toHaveCount(1);
      await expect(kindBadge(container, 'Support')).toBeVisible();
      await expect(kindBadge(container, 'Master')).toBeVisible();
      await screenshot(page, 'provider-catalog-filter-category-vehicles');
    });

    await test.step('Filter by category Electronics — the two shops are listed', async () => {
      await applyCatalogFilter(page, { categories: [electronics] });
      await expect(cards).toHaveCount(2, { timeout: 10000 });
      await expect(kindBadge(container, 'Shop')).toHaveCount(2);
      await screenshot(page, 'provider-catalog-filter-category-electronics');
    });

    await test.step('Filter by city Kyiv — the support profile and the second shop are listed', async () => {
      await applyCatalogFilter(page, { categories: bothCategories, city: kyiv });
      await expect(cards).toHaveCount(2, { timeout: 10000 });
      await expect(kindBadge(container, 'Support')).toBeVisible();
      await expect(kindBadge(container, 'Shop')).toBeVisible();
      await screenshot(page, 'provider-catalog-filter-city-kyiv');
    });
  });

  test('visitor sorts the public Providers catalog — default sort line, no sort icon on Kind, Updated and Created sort cycles on four own profiles, created and updated date-range filters', async ({ page, adminKey, createUser, request, unique }) => {
    const { vehicles, electronics, shopOne, support, master, shopTwo } = await seedCatalogProfiles(request, adminKey, createUser, unique);
    const container = page.getByTestId('provider-profile-container');
    const cards = providerProfileCard(container);

    const cardOrder = () => cards.evaluateAll(els => els.map(el => el.getAttribute('data-provider-id')));
    const shopOneId = String(shopOne.profileId);
    const supportId = String(support.profileId);
    const masterId = String(master.profileId);
    const shopTwoId = String(shopTwo.profileId);

    await test.step('Open the Providers tab — the sort line shows Promotion, Updated and Created, all descending', async () => {
      await page.goto('/');
      await openProvidersTab(page);
      await assertSortStatusLine(page, '↕️ Sort: Promotion (Descending), Updated (Descending), Created (Descending)');
    });

    await test.step('Limit the list to the own categories — four cards are listed', async () => {
      await openCatalogQuery(page);
      await applyCatalogFilter(page, { categories: [vehicles, electronics] });
      await expect(cards).toHaveCount(4, { timeout: 10000 });
    });

    await test.step('Look at the Kind row of the filter — it has no sort icon', async () => {
      await expect(sortIconOf(getRow(page, CATALOG_BLOCK, 'Kind'))).toHaveCount(0);
    });

    const createdIcon = sortIconOf(getRow(page, CATALOG_BLOCK, 'Created'));
    const updatedIcon = sortIconOf(getRow(page, CATALOG_BLOCK, 'Updated'));

    await test.step('Sort by updated date, newest first — the re-edited master leads the four cards', async () => {
      // The default sort is updatedAt DESC, createdAt DESC, so the re-edited master is first without a click.
      await expect(updatedIcon).toHaveAttribute('aria-label', 'Descending');
      await expect.poll(() => cardOrder(), { timeout: 10000 }).toEqual([masterId, shopTwoId, supportId, shopOneId]);
      await screenshot(page, 'provider-catalog-sort-updated-desc');
    });

    await test.step('Turn the Created sort off and then the Updated sort off — four cards stay listed', async () => {
      // Neutralize createdAt first: it precedes updatedAt in the multi-field sort and would mask updatedAt's direction changes.
      await createdIcon.click();
      await expect(createdIcon).toHaveAttribute('aria-label', 'No sorting');
      await applyFilter(page, CATALOG_BLOCK);

      // DESC -> NEUTRAL leaves no ORDER BY, so row order is not a contract: assert only the count and the icon state.
      await updatedIcon.click();
      await expect(updatedIcon).toHaveAttribute('aria-label', 'No sorting');
      await applyFilter(page, CATALOG_BLOCK);
      await expect(cards).toHaveCount(4, { timeout: 10000 });
    });

    await test.step('Sort by updated date, oldest first — the cards are in the reverse order', async () => {
      // NEUTRAL -> ASC gives a real ORDER BY on updated_at, the proof that this row's sort drives the result.
      await updatedIcon.click();
      await expect(updatedIcon).toHaveAttribute('aria-label', 'Ascending');
      await applyFilter(page, CATALOG_BLOCK);
      await expect(cards).toHaveCount(4, { timeout: 10000 });
      await expect.poll(() => cardOrder(), { timeout: 10000 }).toEqual([shopOneId, supportId, shopTwoId, masterId]);
      await screenshot(page, 'provider-catalog-sort-updated-asc');
    });

    await test.step('Sort by updated date, newest first again — the first order is back', async () => {
      // ASC -> DESC, back to the default state.
      await updatedIcon.click();
      await expect(updatedIcon).toHaveAttribute('aria-label', 'Descending');
      await applyFilter(page, CATALOG_BLOCK);
      await expect(cards).toHaveCount(4, { timeout: 10000 });
      await expect.poll(() => cardOrder(), { timeout: 10000 }).toEqual([masterId, shopTwoId, supportId, shopOneId]);
    });

    await test.step('Turn the Updated sort off and sort by created date, oldest first — the cards follow the creation order and the Updated icon stays off', async () => {
      // Neutralize Updated (default DESC) first so Created's own direction drives the visible order.
      await updatedIcon.click();
      await expect(updatedIcon).toHaveAttribute('aria-label', 'No sorting');
      await applyFilter(page, CATALOG_BLOCK);

      // Created is NEUTRAL here; clicking it leaves Updated's icon untouched, so the two rows are tracked independently.
      await expect(createdIcon).toHaveAttribute('aria-label', 'No sorting');
      await createdIcon.click();
      await expect(createdIcon).toHaveAttribute('aria-label', 'Ascending');
      await expect(updatedIcon).toHaveAttribute('aria-label', 'No sorting');
      await applyFilter(page, CATALOG_BLOCK);
      await expect(cards).toHaveCount(4, { timeout: 10000 });
      // createdAt ASC reproduces the creation order (shop one, support, master, shop two); master's later re-edit does not move it.
      await expect.poll(() => cardOrder(), { timeout: 10000 }).toEqual([shopOneId, supportId, masterId, shopTwoId]);
      await screenshot(page, 'provider-catalog-sort-created-asc');
    });

    await test.step('Sort by created date, newest first — the cards are in the reverse creation order', async () => {
      await createdIcon.click();
      await expect(createdIcon).toHaveAttribute('aria-label', 'Descending');
      await applyFilter(page, CATALOG_BLOCK);
      await expect(cards).toHaveCount(4, { timeout: 10000 });
      await expect.poll(() => cardOrder(), { timeout: 10000 }).toEqual([shopTwoId, masterId, supportId, shopOneId]);
      await screenshot(page, 'provider-catalog-sort-created-desc');
    });

    await test.step('Turn the Created sort off — the list stays filled', async () => {
      await createdIcon.click();
      await expect(createdIcon).toHaveAttribute('aria-label', 'No sorting');
      await applyFilter(page, CATALOG_BLOCK);
    });

    await test.step('Filter by created and updated date ranges — the range from yesterday to tomorrow holds at least the own four profiles', async () => {
      await verifyDateRangeFilters(page, CATALOG_BLOCK, 'provider', 4);
    });
  });

  test('visitor sees promoted profiles in the Providers list — no badge and the plain order before the fifth review, after it the top-rated profiles lead with a badge in the promoted colours, Promoted only keeps just them, Promotion sort turned off and on again', async ({ page, request, createUser, adminKey, unique }) => {
    const category = await seedCategory(request, adminKey, unique, 'Promo');
    const rated = await createOwnerWithProfile(request, createUser, profileBody({
      kind: 'MASTER', about: 'Master with the top rating.', categories: [category],
    }), { name: unique('Rated') });
    const few = await createOwnerWithProfile(request, createUser, profileBody({
      kind: 'MASTER', about: 'Master with too few reviews.', categories: [category],
    }), { name: unique('Few') });
    const alsoRated = await createOwnerWithProfile(request, createUser, profileBody({
      kind: 'MASTER', about: 'Second master with the top rating.', categories: [category],
    }), { name: unique('AlsoRated') });
    for (let i = 0; i < 3; i++) await reviewViaApi(request, await createUser(), few.profileId, 5, 'Great work.');
    for (let i = 0; i < 4; i++) await reviewViaApi(request, await createUser(), rated.profileId, 5, 'Great work.');

    const container = page.getByTestId('provider-profile-container');
    const titles = container.getByRole('heading');
    const badges = container.getByTestId('provider-profile-promotion-badge');
    const promotionIcon = sortIconOf(getRow(page, CATALOG_BLOCK, 'Promotion'));

    await test.step('Open the Providers tab limited to the category before the fifth review — no badge is shown and the newest profile comes first', async () => {
      await page.goto('/');
      await openProvidersTab(page);
      await applyCatalogFilter(page, { categories: [category] });

      await expect(providerProfileCard(container)).toHaveCount(3, { timeout: 10000 });
      await expect(badges).toHaveCount(0);
      await expect(titles).toHaveText([named(alsoRated.owner.name), named(few.owner.name), named(rated.owner.name)]);
      await screenshot(page, 'providers-without-promotion-badges');
    });

    await test.step('Reload after more reviews arrived — the two top-rated profiles lead, each with a badge, and the third follows without one', async () => {
      await reviewViaApi(request, await createUser(), rated.profileId, 4, 'Good work.');
      for (let i = 0; i < 5; i++) await reviewViaApi(request, await createUser(), alsoRated.profileId, 5, 'Great work.');
      await page.reload();
      await openProvidersTab(page);
      await applyCatalogFilter(page, { categories: [category] });

      await expect(providerProfileCard(container)).toHaveCount(3, { timeout: 10000 });
      await expect(titles).toHaveText([named(alsoRated.owner.name), named(rated.owner.name), named(few.owner.name)]);
      await expect(badges).toHaveCount(2);
      await expect(badges.first()).toHaveText('Top rated');
      await expect(badges.first()).toHaveCSS('color', 'rgb(122, 75, 0)');
      await expect(badges.first()).toHaveCSS('background-color', 'rgb(255, 241, 207)');
      await expect(providerProfileCard(container).nth(2).getByTestId('provider-profile-promotion-badge')).toHaveCount(0);
      await expect(badges.first()).not.toHaveAttribute('title', /.+/);
      await screenshot(page, 'providers-promoted-first-with-badge');
    });

    await test.step('Tick "Promoted only" — just the two promoted profiles are listed', async () => {
      await openCatalogQuery(page);
      await page.getByRole('checkbox', { name: 'Promoted only' }).check();
      await applyFilter(page, CATALOG_BLOCK);
      await expect(providerProfileCard(container)).toHaveCount(2, { timeout: 10000 });
      await expect(titles).toHaveText([named(alsoRated.owner.name), named(rated.owner.name)]);
      await screenshot(page, 'providers-promoted-only');
    });

    await test.step('Untick "Promoted only" — all three profiles are listed again', async () => {
      await page.getByRole('checkbox', { name: 'Promoted only' }).uncheck();
      await applyFilter(page, CATALOG_BLOCK);
      await expect(providerProfileCard(container)).toHaveCount(3, { timeout: 10000 });
    });

    await test.step('Turn the Promotion sort off — the promoted profiles merge back into the ordinary order', async () => {
      await expect(promotionIcon).toHaveAttribute('aria-label', 'Descending');
      await promotionIcon.click();
      await expect(promotionIcon).toHaveAttribute('aria-label', 'No sorting');
      await applyFilter(page, CATALOG_BLOCK);
      await expect(titles).toHaveText([named(alsoRated.owner.name), named(few.owner.name), named(rated.owner.name)], { timeout: 10000 });
      await expect(badges).toHaveCount(2);
      await screenshot(page, 'providers-promotion-sort-off');
    });

    await test.step('Turn the Promotion sort on again — the promoted profiles lead and the sort line lists Promotion first', async () => {
      await promotionIcon.click();
      await promotionIcon.click();
      await expect(promotionIcon).toHaveAttribute('aria-label', 'Descending');
      await applyFilter(page, CATALOG_BLOCK);
      await expect(titles).toHaveText([named(alsoRated.owner.name), named(rated.owner.name), named(few.owner.name)], { timeout: 10000 });
      await assertSortStatusLine(page, '↕️ Sort: Promotion (Descending), Updated (Descending), Created (Descending)');
      await screenshot(page, 'providers-promotion-sort-on-again');
    });
  });

  test('administrator edits other users\' provider profiles from the catalog — card Edit button opens the edit form without account tabs, overlay Edit button does the same, own review and its edits (apostrophe and line break kept when reopened), no reply button for a non-owner', async ({ pageAs, adminAccount, createUser, adminKey, request, unique }) => {
    const category = await seedCategory(request, adminKey, unique, 'Vehicles');
    const city = await seedCity(request, adminKey, unique, 'Kyiv');
    const support = await createOwnerWithProfile(request, createUser, profileBody({
      kind: 'SUPPORT', about: 'Support profile for vehicles.', categories: [category], city,
    }), { role: 'MODERATOR' });
    const master = await createOwnerWithProfile(request, createUser, profileBody({
      kind: 'MASTER', about: 'Master craftsman offering on-site vehicle repair.', categories: [category], city,
    }));
    const page = await pageAs(adminAccount);
    const overlay = catalogOverlay(page);
    const supportCard = providerProfileCardOfKind(page, 'Support').filter({ has: page.getByRole('heading', { name: named(support.owner.name) }) });
    const masterCard = providerProfileCardOfKind(page, 'Master').filter({ has: page.getByRole('heading', { name: named(master.owner.name) }) });
    const feedbackPanel = feedbackPanelIn(overlay);
    const entry = feedbackEntries(feedbackPanel).first();
    const inlineTextArea = entry.getByTestId('feedback-entry-edit-field-text').getByRole('textbox');
    const star = rating => feedbackPanel.getByRole('radio', { name: `Rating ${rating} of 5` });

    await test.step('Open the Providers tab limited to the category — the cards of the Support and Master profiles are listed', async () => {
      await openProvidersTab(page);
      await applyCatalogFilter(page, { categories: [category] });
      await supportCard.waitFor({ timeout: 5000 });
      await screenshot(page, 'providers-catalog-support-and-master-cards');
    });

    await test.step('Click Edit on the Support card — the form opens straight away, without Name and Settings tabs', async () => {
      await supportCard.getByRole('button', { name: 'Edit', exact: true }).click();

      await overlay.waitFor({ timeout: 5000 });
      // Single-purpose overlay -- no Name/Settings tabs, unlike the old AccountOverlay-based flow.
      await assertAbsent(expect, overlay.getByRole('tablist'));
      await screenshot(page, 'support-profile-edit-form-opened-from-card');
    });

    await test.step('Change the about text and save — the overlay shows the new text, and the card shows it after closing the overlay', async () => {
      await fillAbout(page, 'Edited by adminEn from the public catalog card.', catalogOverlay(page));
      await saveProviderProfile(page, overlay);

      // Save switches this same overlay straight back to View, same as AdvertisementOverlay.
      await expect(overlay.getByTestId('overlay-view-description')).toContainText('Edited by adminEn from the public catalog card.');
      await screenshot(page, 'support-profile-view-after-card-edit');
      await closeOverlay(page);

      await expect(supportCard.getByTestId('provider-profile-card-about')).toContainText('Edited by adminEn from the public catalog card.');
      await screenshot(page, 'providers-catalog-support-card-with-new-text');
    });

    await test.step('Open the Master card — the feedback panel says there is no feedback yet', async () => {
      await masterCard.waitFor({ timeout: 5000 });
      await masterCard.click();
      await overlay.waitFor({ timeout: 5000 });

      await expect(feedbackPanel.getByText('No feedback yet')).toBeVisible();
      await screenshot(page, 'master-profile-without-feedback');
    });

    await test.step('Open the review form — five stars are selected by default and the arrow keys move the selection with wrap-around', async () => {
      await feedbackPanel.getByRole('button', { name: 'Add feedback' }).click();

      // the rating stars are a radio group: the fifth is selected by default, the arrow keys move and select with wrap-around
      await expect(feedbackPanel.getByRole('radiogroup', { name: 'Rating' })).toBeVisible();
      await expect(star(5)).toHaveAttribute('aria-checked', 'true');
      await star(5).focus();
      await page.keyboard.press('ArrowRight');
      await expect(star(1)).toHaveAttribute('aria-checked', 'true');
      await page.keyboard.press('ArrowLeft');
      await expect(star(5)).toHaveAttribute('aria-checked', 'true');
      await page.keyboard.press('ArrowLeft');
      await expect(star(4)).toHaveAttribute('aria-checked', 'true');
      await screenshot(page, 'review-form-four-stars-selected');
    });

    await test.step('Send a four-star review — a thanks message appears, and the entry shows four stars, the text, one rating and the average 4.0', async () => {
      await star(4).click();
      await feedbackPanel.getByTestId('feedback-form-field-text').getByRole('textbox').fill('Great master, highly recommend!');
      await expect(feedbackPanel.getByTestId('feedback-form-field-text').getByRole('textbox')).toHaveAttribute('maxlength', '2000');
      await feedbackPanel.getByRole('button', { name: 'Leave feedback' }).click();
      await dismissNotification(page, /thanks for your feedback/i);

      await expect(entry.getByText('★★★★☆', { exact: true })).toBeVisible();
      await expect(entry.getByText('Great master, highly recommend!')).toBeVisible();
      await expect(feedbackPanel.getByTitle(/^Ratings: /)).toContainText('(1)');
      await expect(feedbackPanel.getByTitle(/^Ratings: /)).toHaveAttribute('title', 'Ratings: 1');
      await expect(feedbackPanel.getByText('4.0', { exact: true })).toBeVisible();
      await screenshot(page, 'provider-catalog-feedback-panel-submitted');
    });

    await test.step('Edit the review to five stars with an apostrophe in the text — the entry shows five stars, the new text and the average 5.0', async () => {
      const editButton = button(entry, 'Edit');
      await expect(editButton).toBeVisible();
      await editButton.click();

      await expect(inlineTextArea).toHaveValue('Great master, highly recommend!');

      await entry.getByRole('radio', { name: 'Rating 5 of 5' }).click();
      await inlineTextArea.fill("Updated: it's even better than I thought!");
      await button(entry, 'Leave feedback').click();
      await dismissNotification(page, /thanks for your feedback/i);

      await expect(entry.getByText('★★★★★', { exact: true })).toBeVisible();
      await expect(entry.getByText("Updated: it's even better than I thought!")).toBeVisible();
      await expect(feedbackPanel.getByTitle(/^Ratings: /)).toContainText('(1)');
      await expect(feedbackPanel.getByText('5.0', { exact: true })).toBeVisible();
      await screenshot(page, 'provider-catalog-feedback-panel-edited');
    });

    await test.step('Reopen the edit form and discard — the typed characters (not stored markup) are shown and the entry stays unchanged', async () => {
      await button(entry, 'Edit').click();
      await expect(inlineTextArea).toHaveValue("Updated: it's even better than I thought!");
      await screenshot(page, 'review-edit-form-reopened-with-apostrophe');
      await button(entry, 'Discard').click();
      await expect(entry.getByText("Updated: it's even better than I thought!")).toBeVisible();
    });

    await test.step('Save a two-line review text — the line break stays in the entry and in the reopened edit form', async () => {
      const entryText = entry.getByText(/First line/);
      await entry.getByRole('button', { name: 'Edit' }).click();
      await inlineTextArea.fill('First line\nSecond line');
      await entry.getByRole('button', { name: 'Leave feedback' }).click();
      await dismissNotification(page, /thanks for your feedback/i);
      await expect(entryText).toHaveCSS('white-space', 'pre-line');
      await entry.getByRole('button', { name: 'Edit' }).click();
      await expect(inlineTextArea).toHaveValue('First line\nSecond line');
      await entry.getByRole('button', { name: 'Discard' }).click();
      await expect(entryText).toBeVisible();
    });

    await test.step('Look at the reply area as a non-owner — the entry actions sit at the right edge and there is no Reply button or text box', async () => {
      await assertRightAligned(expect, feedbackPanel.getByTestId('feedback-entry-actions').first(), feedbackEntries(feedbackPanel).first(), 20);

      const replyPanel = replyPanelIn(feedbackPanel).first();
      await assertAbsent(expect, button(replyPanel, 'Reply'));
      await assertAbsent(expect, replyPanel.getByRole('textbox'));
      await screenshot(page, 'provider-catalog-review-with-two-lines-and-no-reply-button', entry);
    });

    await test.step('Click Edit in the overlay header of the Master profile — the form opens without tabs, and after saving the overlay and then the card show the new about text', async () => {
      await overlay.getByTestId('overlay-header-actions').getByRole('button', { name: 'Edit', exact: true }).click();
      await assertAbsent(expect, overlay.getByRole('tablist'));
      await screenshot(page, 'master-profile-edit-form-opened-from-overlay');
      await fillAbout(page, 'Edited by adminEn from the catalog overlay.', catalogOverlay(page));
      await saveProviderProfile(page, overlay);

      await expect(overlay.getByTestId('overlay-view-description')).toContainText('Edited by adminEn from the catalog overlay.');
      await screenshot(page, 'providers-catalog-overlay-edit');
      await closeOverlay(page);

      await expect(masterCard.getByTestId('provider-profile-card-about')).toContainText('Edited by adminEn from the catalog overlay.');
    });
  });

  test('user over the daily review limit submits one more review — eleven reviews sent at once through the API save ten, one more review in the screen shows the limit message and saves nothing', async ({ pageAs, createUser, request }) => {
    const dailyReviewLimit = 10;
    const reviewer = await createUser();
    const reviewerKey = await issueApiKeyViaApi(request, reviewer);
    const profileIds = [];
    for (let i = 0; i <= dailyReviewLimit; i++) {
      const { profileId } = await createOwnerWithProfile(request, createUser, profileBody({ kind: 'MASTER', about: `Review limit master ${i}` }));
      profileIds.push(profileId);
    }
    const oneOverLimit = profileIds.pop();
    const { profileId: sentAtOnce } = await createOwnerWithProfile(request, createUser, profileBody({ kind: 'MASTER', about: 'Review limit master sent at once' }));
    const answers = await Promise.all([...profileIds, sentAtOnce].map(profileId => request.post(`/api/provider-profiles/${profileId}/feedback`, {
      headers: bearer(reviewerKey),
      data: { rating: 5, text: 'Sent at once' },
    })));
    const statuses = answers.map(answer => answer.status()).sort();
    // eslint-disable-next-line playwright/missing-playwright-await -- Array.fill, not a locator
    expect(statuses).toEqual([...Array(dailyReviewLimit).fill(201), 429]);

    const page = await pageAs(reviewer);
    const overlay = catalogOverlay(page);
    const feedbackPanel = feedbackPanelIn(overlay);

    await test.step('Open a profile that has no review yet and click Add feedback — the review form appears', async () => {
      await page.goto(deepLink(oneOverLimit));
      await overlay.waitFor({ timeout: 10000 });

      await feedbackPanel.getByRole('button', { name: 'Add feedback' }).click();
      await screenshot(page, 'review-form-opened-on-profile-without-reviews');
    });

    await test.step('Send a review with four stars and a text — a message says the limit was reached and nothing is saved', async () => {
      await feedbackPanel.getByRole('radio', { name: 'Rating 4 of 5' }).click();
      await feedbackPanel.getByTestId('feedback-form-field-text').getByRole('textbox').fill('One review too many');
      await feedbackPanel.getByRole('button', { name: 'Leave feedback' }).click();

      await expect(notification(page).filter({ hasText: /you have reached the limit for this action/i }).first()).toBeVisible();
      await screenshot(page, 'provider-feedback-daily-limit');
      await closeNotification(page);
      const aggregate = await request.get(`/api/provider-profiles/${oneOverLimit}/feedback/aggregate`);
      expect((await aggregate.json()).reviewCount).toBe(0);
    });
  });

  test('provider owner writes, edits and deletes the single reply to a review — no add-feedback form on the owner\'s own profile, no composer once a reply exists, edit form with the saved text, deleting the reply brings the Reply button back', async ({ pageAs, createUser, adminKey, request, unique }) => {
    const category = await seedCategory(request, adminKey, unique, 'Vehicles');
    const city = await seedCity(request, adminKey, unique, 'Lviv');
    const master = await createOwnerWithProfile(request, createUser, profileBody({
      kind: 'MASTER', about: 'Master craftsman offering on-site vehicle repair.', categories: [category], city,
    }));
    const reviewer = await createUser();
    await reviewViaApi(request, reviewer, master.profileId, 5, 'Updated: even better than I thought!');
    const page = await pageAs(master.owner);

    const ownOverlay = catalogOverlay(page);
    const feedbackPanel = feedbackPanelIn(ownOverlay);
    const replyPanel = replyPanelIn(feedbackPanel).first();

    await test.step('Open the own profile page — the review is listed and the owner cannot add a review of their own', async () => {
      await page.goto(deepLink(master.profileId));
      await ownOverlay.waitFor({ timeout: 10000 });

      // The owner cannot review their own profile -- no add-feedback trigger or form.
      await expect(feedbackEntries(feedbackPanel).first()).toBeVisible();
      await assertAbsent(expect, feedbackPanel.getByRole('button', { name: 'Add feedback' }));
      await assertAbsent(expect, button(feedbackPanel, 'Add feedback'));
      await screenshot(page, 'own-profile-review-without-add-feedback-button');
    });

    await test.step('Write a reply to the review — the reply appears, and the Reply button and the text box are gone', async () => {
      await replyPanel.getByRole('button', { name: 'Reply', exact: true }).click();
      const replyField = replyPanel.getByTestId('feedback-reply-field-text').getByRole('textbox');
      await replyField.fill('Thanks for the kind words!');
      await expect(replyField).toHaveAttribute('maxlength', '2000');
      await button(replyPanel, 'Leave feedback').click();
      await expect(replyPanel.getByText('Thanks for the kind words!')).toBeVisible();
      await screenshot(page, 'provider-catalog-reply-panel-owner-replied');

      // Once a reply exists, the composer/trigger are both gone -- the only way to leave another one.
      await assertAbsent(expect, button(replyPanel, 'Reply'));
      await assertAbsent(expect, replyPanel.getByRole('textbox'));
    });

    await test.step('Click Edit on the reply — the text box holds the saved reply', async () => {
      await button(replyPanel, 'Edit').click();
      const editField = replyPanel.getByTestId('feedback-reply-field-text').getByRole('textbox');
      await expect(editField).toHaveValue('Thanks for the kind words!');
      await screenshot(page, 'provider-catalog-reply-panel-owner-editing');
    });

    await test.step('Save a changed reply — the new reply text is shown', async () => {
      const editField = replyPanel.getByTestId('feedback-reply-field-text').getByRole('textbox');
      await editField.fill('Thanks for the kind words, edited!');
      await button(replyPanel, 'Leave feedback').click();
      await expect(replyPanel.getByText('Thanks for the kind words, edited!')).toBeVisible();
      await screenshot(page, 'provider-catalog-reply-panel-owner-edited');
    });

    await test.step('Delete the reply and confirm — the reply text and the Delete button are gone and the Reply button is back', async () => {
      await button(replyPanel, 'Delete').click();
      await confirmDeleteDialog(page);
      await expect(button(replyPanel, 'Delete')).toHaveCount(0);
      await expect(replyPanel.getByText('Thanks for the kind words, edited!')).toHaveCount(0);
      await expect(button(replyPanel, 'Reply')).toBeVisible();
      await screenshot(page, 'provider-catalog-reply-panel-owner-deleted');
    });
  });

  test('user without edit rights sees no Edit button on someone else\'s profile — none on the other user\'s card or overlay, the own card still has it', async ({ pageAs, createUser, adminKey, request, unique }) => {
    const category = await seedCategory(request, adminKey, unique, 'Vehicles');
    const city = await seedCity(request, adminKey, unique, 'Kyiv');
    const support = await createOwnerWithProfile(request, createUser, profileBody({
      kind: 'SUPPORT', about: 'Support profile for vehicles.', categories: [category], city,
    }), { role: 'MODERATOR' });
    const viewer = await createOwnerWithProfile(request, createUser, profileBody({
      kind: 'SHOP', about: 'Retail shop for electronics and accessories.', categories: [category], city,
    }));
    const page = await pageAs(viewer.owner);
    const overlay = catalogOverlay(page);
    const othersCard = providerProfileCardOfKind(page, 'Support').filter({ has: page.getByRole('heading', { name: named(support.owner.name) }) });
    const ownCard = providerProfileCardOfKind(page, 'Shop').filter({ has: page.getByRole('heading', { name: named(viewer.owner.name) }) });

    await test.step('Open the Providers tab limited to the category — the other user\'s card has no Edit button', async () => {
      await openProvidersTab(page);
      await applyCatalogFilter(page, { categories: [category] });

      await othersCard.waitFor({ timeout: 5000 });
      await assertAbsent(expect, othersCard.getByRole('button', { name: 'Edit', exact: true }));
    });

    await test.step('Open the other user\'s card — the overlay has no Edit button', async () => {
      await othersCard.click();
      await overlay.waitFor({ timeout: 5000 });
      await assertAbsent(expect, overlay.getByTestId('overlay-header-actions').getByRole('button', { name: 'Edit', exact: true }));
      await screenshot(page, 'others-profile-overlay-without-edit-button');
    });

    await test.step('Close the overlay — the own card has an Edit button and the other user\'s card has none', async () => {
      await closeOverlay(page);

      await expect(ownCard.getByRole('button', { name: 'Edit', exact: true })).toBeVisible();
      await screenshot(page, 'providers-own-card-with-edit-button');
    });
  });

  test('user opens a provider profile by its direct address — the overlay opens with the field order, contact reveal with phone and Telegram counted for the owner, empty feedback panel without a form for an anonymous visitor, share button, sitemap entry, page source for search engines, card click and browser Back, a deleted category stays listed struck through', async ({ page: anonymousPage, pageAs, createUser, adminKey, request, unique }) => {
    const category = await seedCategory(request, adminKey, unique, 'Electronics');
    const city = await seedCity(request, adminKey, unique, 'Lviv');
    const shop = await createOwnerWithProfile(request, createUser, profileBody({
      kind: 'SHOP',
      about: 'Retail shop for electronics and accessories.',
      categories: [category],
      city,
      phone: '+380507654321',
      telegram: 'electro_master',
      viber: '+380509876543',
    }));
    const providerId = String(shop.profileId);
    const viewer = await createUser();
    // Signed in, because the contact reveal limiter is keyed per viewer when signed in and shared across anonymous visitors.
    const page = await pageAs(viewer);
    const overlay = catalogOverlay(page);

    await test.step('Open the profile address directly — the profile overlay opens with the Shop badge and the address stays', async () => {
      await page.goto(deepLink(providerId));
      await overlay.waitFor({ timeout: 10000 });
      await expect(kindBadge(overlay, 'Shop')).toBeVisible();
      await expect(page).toHaveURL(new RegExp(`/providers/${providerId}(-profile)?$`));
    });

    await test.step('Look at the overlay — title, about text, categories, city, kind badge, contacts, feedback and dates follow each other from top to bottom', async () => {
      await assertVerticalOrder(page, expect, [
        overlayCardHeader(overlay, 'Provider Profile'),
        overlay.getByTestId('overlay-view-description'),
        categoryChips(overlay),
        cityChips(overlay),
        kindBadge(overlay, 'Shop'),
        contactRevealPanel(overlay),
        feedbackPanelIn(overlay),
        overlay.getByTestId('entity-meta'),
      ], 'provider-catalog-overlay-opened-by-address-in-order');
    });

    await test.step('Reveal the contacts — the phone shows in place and Telegram opens its link, each counted as a view', async () => {
      await assertContactReveal(page, contactRevealPanel(overlay), 'provider-catalog');
    });

    await test.step('The owner opens the own profile in the settings — the phone and Telegram counters show one view each', async () => {
      const ownerPage = await pageAs(shop.owner);
      await runOpenSettingsFlow(ownerPage);
      await openProviderProfileTab(ownerPage);
      const counters = contactViews(accountOverlay(ownerPage));
      await expect(counters.getByText('Phone: +380507654321 (1)', { exact: true })).toBeVisible();
      await expect(counters.getByText('Telegram: electro_master (1)', { exact: true })).toBeVisible();
      await screenshot(ownerPage, 'provider-catalog-owner-counts-after-reveal');
    });

    await test.step('Open the same profile as an anonymous visitor — the feedback list is empty and there is no review form', async () => {
      await anonymousPage.goto(deepLink(providerId));
      const anonymousOverlay = catalogOverlay(anonymousPage);
      await anonymousOverlay.waitFor({ timeout: 10000 });
      const feedbackPanel = feedbackPanelIn(anonymousOverlay);
      await expect(feedbackPanel.getByText('No feedback yet')).toBeVisible();
      await expect(feedbackPanel.getByTitle(/^Ratings: /)).toHaveCount(0);
      await assertAbsent(expect, button(feedbackPanel, 'Add feedback'));
      await screenshot(anonymousPage, 'provider-catalog-feedback-panel-empty');
    });

    await test.step('Click Share — a "link copied" message appears', async () => {
      await page.evaluate(() => {
        navigator.clipboard.writeText = () => Promise.resolve();
      });
      await overlay.getByRole('button', { name: 'Share', exact: true }).click();
      await expect(notification(page).filter({ hasText: /link copied/i }).first()).toBeVisible();
      await screenshot(page, 'provider-catalog-share-link-copied');
      await closeNotification(page);
    });

    await test.step('Close the overlay — the page behind it is shown', async () => {
      await closeOverlay(page);
    });

    await test.step('Open the sitemap — it is valid XML and lists the profile address', async () => {
      await assertInSitemap(page, `/providers/${providerId}`);
    });

    await test.step('Read the page source meant for search engines — the title is the owner\'s name, the page is typed as a profile, the sharing card is large and a structured profile block is present', async () => {
      const response = await page.request.get(`/providers/${providerId}`);
      expect(response.ok()).toBeTruthy();
      const html = await response.text();
      expect(html).toContain(`<meta property="og:title" content="${shop.owner.name}">`);
      expect(html).toContain('<meta property="og:type" content="profile">');
      expect(html).toContain('<meta name="twitter:card" content="summary_large_image">');
      expect(html).not.toContain('property="twitter:card"');
      expect(html).toMatch(/<script type="application\/ld\+json">\{.*"@type":"ProfilePage".*\}<\/script>/);
    });

    await test.step('Click the profile card — the profile address is shown in the browser', async () => {
      await openProvidersTab(page);
      await applyCatalogFilter(page, { categories: [category] });
      await catalogCard(page, shop.owner).click();
      await overlay.waitFor({ timeout: 10000 });
      await expect(page).toHaveURL(new RegExp(`/providers/${providerId}$`));
      await screenshot(page, 'provider-catalog-overlay-opened-by-card-click');
    });

    await test.step('Press the browser Back button — the overlay closes and the main address returns', async () => {
      await page.goBack();
      await overlay.waitFor({ state: 'hidden', timeout: 10000 });
      await expect(page).toHaveURL(/\/$/);
      await screenshot(page, 'providers-list-after-browser-back');
    });

    await test.step('Press Enter on the card title — the profile overlay opens, and Back closes it', async () => {
      await openProvidersTab(page);
      await applyCatalogFilter(page, { categories: [category] });
      await catalogCard(page, shop.owner).getByRole('heading').getByRole('button').focus();
      await page.keyboard.press('Enter');
      await overlay.waitFor({ timeout: 10000 });
      await page.goBack();
      await overlay.waitFor({ state: 'hidden', timeout: 10000 });
    });

    await test.step('Delete the category and open the profile again — the category is still listed, struck through', async () => {
      await softDeleteTaxon(request, adminKey, category.id);
      await page.goto(deepLink(providerId));
      const deletedChip = overlay.getByText(category.name, { exact: true });
      await expect(deletedChip).toBeVisible({ timeout: 10000 });
      await expect(deletedChip).toHaveClass(/provider-profile-category-chip--deleted/);
      await expect(deletedChip).toHaveCSS('text-decoration-line', 'line-through');
      await screenshot(page, 'provider-catalog-deleted-category-chip');
    });
  });

  test('user deletes their own provider profile from the public catalog — confirm dialog, only the own card removed from the limited catalog, empty profile tab in Settings, its flagged review and reply gone from the moderation queue', async ({ pageAs, createUser, adminKey, request, unique }) => {
    const category = await seedCategory(request, adminKey, unique, 'Electronics');
    const city = await seedCity(request, adminKey, unique, 'Kyiv');
    const own = await createOwnerWithProfile(request, createUser, profileBody({
      kind: 'SHOP', about: 'Retail shop for electronics and accessories.', categories: [category], city,
    }));
    await createOwnerWithProfile(request, createUser, profileBody({
      kind: 'SHOP', about: 'Another retail shop for electronics.', categories: [category], city,
    }));
    const reason = unique('Cascade');
    const reviewer = await createUser();
    const { feedbackId } = await reviewViaApi(request, reviewer, own.profileId, 4, 'Review removed together with its profile.');
    await replyViaApi(request, own.key, feedbackId, 'Reply removed together with its profile.');
    const reporter = await createUser();
    const reporterKey = await issueApiKeyViaApi(request, reporter);
    await flagViaApi(request, reporterKey, `/api/feedback/${feedbackId}/flags`, `${reason}: flagged review`);
    await flagViaApi(request, reporterKey, `/api/feedback/${feedbackId}/reply/flags`, `${reason}: flagged reply`);
    const queueBefore = await request.get('/api/moderation/queue', { headers: bearer(adminKey), params: { reasonText: reason } });
    expect(queueBefore.ok()).toBeTruthy();
    expect((await queueBefore.json()).filter(entry => entry.profileId === own.profileId)).toHaveLength(2);
    const page = await pageAs(own.owner);
    const card = providerProfileCardOfKind(page, 'Shop').filter({ has: page.getByRole('heading', { name: named(own.owner.name) }) });

    await test.step('Open the Providers tab limited to the category — two cards are listed', async () => {
      await openProvidersTab(page);
      await applyCatalogFilter(page, { categories: [category] });

      await expect(providerProfileCard(page)).toHaveCount(2, { timeout: 10000 });
      await screenshot(page, 'providers-catalog-two-cards-before-delete');
    });

    await test.step('Delete the own card and confirm — a "deleted" message appears, the own card disappears and one Shop card remains', async () => {
      await card.waitFor({ timeout: 5000 });
      await card.hover();
      await card.getByRole('button', { name: 'Delete', exact: true }).click();
      await confirmDeleteDialog(page);

      await dismissNotification(page, /deleted/);
      await expect(card).toHaveCount(0);
      // Only the own card is gone: the scoped catalog drops from 2 to 1 and one SHOP card survives.
      await applyCatalogFilter(page, { categories: [category] });
      await expect(providerProfileCard(page)).toHaveCount(1);
      await expect(providerProfileCardOfKind(page, 'Shop')).toHaveCount(1);
      await screenshot(page, 'provider-catalog-deleted');
    });

    await test.step('Open the Provider Profile tab in the settings — the empty-profile message is shown', async () => {
      await runOpenSettingsFlow(page);
      await openProviderProfileTab(page);
      await expect(emptyProfileText(page)).toBeVisible();
      await screenshot(page, 'provider-profile-tab-empty-after-catalog-delete');
      await runCloseSettingsFlow(page);
    });

    await test.step('Ask the moderation queue for this test\'s items — the flagged review and reply left the queue with the profile', async () => {
      const queueAfter = await request.get('/api/moderation/queue', { headers: bearer(adminKey), params: { reasonText: reason } });
      expect(queueAfter.ok()).toBeTruthy();
      expect(await queueAfter.json()).toHaveLength(0);
    });
  });

  test('moderator reports and moderates a review and a reply on a provider\'s profile — creation badge in the profile overlay, report popup with a reason, merged moderation queue with both, working profile link, approving restores both, a link to a deleted profile shows a message and stays on the Moderation tab', async ({ pageAs, moderatorAccount, createUser, adminKey, request, unique }) => {
    const category = await seedCategory(request, adminKey, unique, 'Vehicles');
    const city = await seedCity(request, adminKey, unique, 'Kyiv');
    const master = await createOwnerWithProfile(request, createUser, profileBody({
      kind: 'MASTER', about: 'Master craftsman offering on-site vehicle repair.', categories: [category], city,
    }));
    const reviewer = await createUser();
    const { feedbackId } = await reviewViaApi(request, reviewer, master.profileId, 3, 'Reportable feedback text.');
    await replyViaApi(request, master.key, feedbackId, 'Reportable reply text.');
    const tag = unique('Moderation');
    const page = await pageAs(moderatorAccount);

    const overlay = catalogOverlay(page);
    const feedbackPanel = feedbackPanelIn(overlay);
    const replyPanel = replyPanelIn(feedbackPanel).first();
    const list = moderationView(page);
    const feedbackCard = moderationCard(list).filter({ hasText: 'Reportable feedback text.' });
    const replyCard = moderationCard(list).filter({ hasText: 'Reportable reply text.' });

    await test.step('Open the profile page as a moderator — the overlay shows the creation badge', async () => {
      await page.goto(deepLink(master.profileId));
      await overlay.waitFor({ timeout: 10000 });

      await expect(overlay.getByText('Created through the API')).toBeVisible();
      await screenshot(page, 'provider-overlay-with-creation-badge');
    });

    await test.step('Report the reply with a reason — the reply text is replaced by [censored] and its Report button is disabled', async () => {
      await button(replyPanel, 'Report').click();
      await reportDialogSubmit(page, `${tag}: rude reply`);
      await expect(replyPanel.getByText('[censored]', { exact: true })).toBeVisible();
      await expect(button(replyPanel, 'Report')).toBeDisabled();
      await screenshot(page, 'moderation-reply-reported-and-hidden');
    });

    await test.step('Report the review with a reason — both the review and the reply are hidden and cannot be reported again', async () => {
      const reportableEntry = feedbackEntries(feedbackPanel).filter({ hasText: 'Reportable feedback text.' });
      await button(reportableEntry, 'Report').click();
      await reportDialogSubmit(page, `${tag}: fake review`);
      await dismissNotification(page);
      await expect(feedbackEntries(feedbackPanel).getByText('[censored]', { exact: true })).toBeVisible();
      await expect(button(feedbackEntries(feedbackPanel), 'Report')).toBeDisabled();
      await screenshot(page, 'moderation-both-reported-and-hidden');
    });

    await test.step('Open the Moderation tab for these items — the queue lists both the review and the reply with their reasons', async () => {
      await closeOverlay(page);

      await page.getByRole('tab', { name: /moderation/i }).click();
      await scopeModerationQueue(page, `${tag}:`);
      await assertSortStatusLine(page, '↕️ Sort: Reported (Descending)');
      await expect(moderationCard(list)).toHaveCount(2);
      await expect(feedbackCard).toBeVisible();
      await expect(replyCard).toBeVisible();
      await expect(moderationCard(list).filter({ hasText: 'fake review' })).toBeVisible();
      await expect(moderationCard(list).filter({ hasText: 'rude reply' })).toBeVisible();
      await screenshot(page, 'moderation-queue-shows-both-merged');
    });

    await test.step('Click the profile link on a card — the profile opens in place', async () => {
      // Clicking a card's profile link opens the overlay in place (switches to Providers tab); closing it returns to Moderation.
      await feedbackCard.getByRole('button', { name: master.owner.name }).first().click();
      await overlay.waitFor({ timeout: 5000 });
      await screenshot(page, 'moderation-profile-link-opened-profile');
    });

    await test.step('Close the profile — the Moderation tab is shown again', async () => {
      await closeOverlay(page);
      await expect(moderationView(page)).toBeVisible();
      await screenshot(page, 'moderation-tab-after-closing-profile');
      await scopeModerationQueue(page, `${tag}:`);
    });

    await test.step('Approve the review and the reply, then reload — the queue holds none of them', async () => {
      await feedbackCard.getByRole('button', { name: 'Approve', exact: true }).click();
      await dismissNotification(page);

      await replyCard.getByRole('button', { name: 'Approve', exact: true }).click();
      await dismissNotification(page);

      await page.reload();
      await page.getByRole('tab', { name: /moderation/i }).click();
      await scopeModerationQueue(page, `${tag}:`);

      await expect(moderationCard(page)).toHaveCount(0);
      await screenshot(page, 'moderation-both-approved');
    });

    await test.step('Open the profile page again — the approved review and reply are visible again', async () => {
      await page.goto(deepLink(master.profileId));
      await overlay.waitFor({ timeout: 10000 });
      await expect(feedbackEntries(feedbackPanel).filter({ hasText: 'Reportable feedback text.' })).toBeVisible();
      await expect(replyPanel.getByText('Reportable reply text.')).toBeVisible();
      await screenshot(page, 'provider-overlay-review-and-reply-restored');
    });

    await test.step('Click the profile link of a card whose profile was deleted — a message says it no longer exists and the Moderation tab stays', async () => {
      const reporterKey = await issueApiKeyViaApi(request, await createUser());
      await flagViaApi(request, reporterKey, `/api/feedback/${feedbackId}/flags`, `${tag}: flagged again`);
      await page.goto('/');
      await page.getByRole('tab', { name: /moderation/i }).click();
      await scopeModerationQueue(page, `${tag}:`);
      await expect(feedbackCard).toBeVisible();

      const profilePath = `/api/provider-profiles/${master.profileId}`;
      const current = await request.get(profilePath);
      const deleted = await request.delete(profilePath, { headers: { ...bearer(master.key), 'If-Match': current.headers()['etag'] } });
      expect(deleted.status()).toBe(204);

      await feedbackCard.getByRole('button', { name: master.owner.name }).first().click();
      await expect(notification(page).first()).toContainText('This provider profile no longer exists.');
      await expect(moderationView(page)).toBeVisible();
      await expect(overlay).toBeHidden();
      await screenshot(page, 'moderation-link-to-deleted-profile');
      await closeNotification(page);
    });
  });

  test('moderator pages through a provider\'s feedback — four reviews with the owner\'s replies and author names in a scrollable panel, two more reviews make six entries of which three flagged ones are hidden, the pager counts all six over two pages with next, previous, first and last', async ({ pageAs, createUser, adminKey, request, unique }) => {
    const { master, feedbackIds, reviewers } = await seedFlaggedReviews(request, adminKey, createUser, unique);
    const moderator = await createUser({ role: 'MODERATOR' });
    const moderatorKey = await issueApiKeyViaApi(request, moderator);
    const page = await pageAs(moderator);

    const overlay = catalogOverlay(page);
    const panel = feedbackPanelIn(overlay);
    const entries = feedbackEntries(panel);
    const count = paginationCount(panel);
    const nextButton = panel.getByRole('button', { name: /next|наступна/i });
    const previousButton = panel.getByRole('button', { name: /prev|попередня/i });
    const firstButton = panel.getByRole('button', { name: /first|перша/i });
    const lastButton = panel.getByRole('button', { name: /last|остання/i });
    let feedbackDefault;

    await test.step('Open the profile as a moderator — four reviews with the owner\'s replies are listed, each with its author name', async () => {
      await page.goto(deepLink(master.profileId));
      await overlay.waitFor({ timeout: 10000 });
      await expect(entries).toHaveCount(4);

      for (const reviewer of reviewers) {
        await expect(panel.getByText(reviewer.name, { exact: true })).toHaveCount(1);
      }
    });

    await test.step('Scroll the overlay to the end — the last reviews and replies are visible in the panel', async () => {
      await overlay.getByTestId('overlay-content').evaluate(el => el.scrollTo(0, el.scrollHeight));
      await screenshot(page, 'provider-catalog-feedback-panel-scrolled-many-items');
      await closeOverlay(page);
    });

    await test.step('Add two more reviews and set the feedback page size to five — the setting is saved', async () => {
      for (const n of [5, 6]) {
        await reviewViaApi(request, await createUser(), master.profileId, n % 5 + 1, `Pager test feedback ${n}.`);
      }
      feedbackDefault = await setPageSize(page, 'feedback', 5);
    });

    await test.step('Open the profile again — the first page lists five entries and the counter reads "1–5 of 6", counting the hidden ones too', async () => {
      // the feedback pager counts hidden entries: 2 more unflagged reviews make 6 entries (3 hidden), page size 5 means 2 pages
      await page.goto(deepLink(master.profileId));
      await overlay.waitFor({ timeout: 10000 });
      await expect(entries).toHaveCount(5, { timeout: 8000 });
      await expect(count).toContainText('1–5 of 6');
      await count.scrollIntoViewIfNeeded();
      await screenshot(page, 'provider-feedback-pager-page1');
    });

    await test.step('Click Next — the second page lists one entry and the counter reads "6–6 of 6"', async () => {
      await nextButton.click();
      await expect(entries).toHaveCount(1, { timeout: 8000 });
      await expect(count).toContainText('6–6 of 6');
      await screenshot(page, 'provider-feedback-pager-page2');
    });

    await test.step('Click Previous, then Next and First — the first page lists five entries again', async () => {
      await previousButton.click();
      await expect(entries).toHaveCount(5, { timeout: 8000 });
      await expect(count).toContainText('1–5 of 6');

      // "First"/"Last" are only enabled from a non-boundary page -- go forward once more before testing First.
      await nextButton.click();
      await expect(entries).toHaveCount(1, { timeout: 8000 });
      await firstButton.click();
      await expect(entries).toHaveCount(5, { timeout: 8000 });
      await expect(count).toContainText('1–5 of 6');
    });

    await test.step('Click Last — the last page lists one entry and the counter reads "6–6 of 6"', async () => {
      await lastButton.click();
      await expect(entries).toHaveCount(1, { timeout: 8000 });
      await expect(count).toContainText('6–6 of 6');
      await screenshot(page, 'provider-feedback-pager-last-page');
    });

    await test.step('Close the profile and put the feedback page size back', async () => {
      await closeOverlay(page);
      await setPageSize(page, 'feedback', feedbackDefault);
    });

    // Approve the flagged reviews so the shared moderation queue holds none of this test's items.
    for (const i of [0, 1, 3]) {
      await approveViaApi(request, moderatorKey, feedbackIds[i]);
    }
  });

  test('moderator works a seven-item moderation queue on a provider\'s profile — four reviews and the owner\'s four replies with one reporter flagging seven of the eight, scrollable card list, counter with the real total, filters by type, author, reason and status, real pagination, a confirmed violation leaves the default list and the status filter shows it again', async ({ pageAs, createUser, adminKey, request, unique }) => {
    const { master, tag, feedbackTexts, feedbackIds, reporterKey } = await seedFlaggedReviews(request, adminKey, createUser, unique);
    for (let i = 0; i < feedbackIds.length; i++) {
      await flagViaApi(request, reporterKey, `/api/feedback/${feedbackIds[i]}/reply/flags`, `${tag}: flagged reply ${i + 1}`);
    }
    const otherReviewerTexts = feedbackTexts.filter(t => t !== 'Scroll test feedback 3.');

    // A moderator of its own, because this test changes the account's page sizes.
    const moderator = await createUser({ role: 'MODERATOR' });
    const page = await pageAs(moderator);
    const list = moderationView(page);
    let pageSizes;

    await test.step('Open the Moderation tab for these items — seven cards are listed, sorted by Reported, and the counter shows 7', async () => {
      await page.getByRole('tab', { name: /moderation/i }).click();
      await scopeModerationQueue(page, `${tag}:`);
      await assertSortStatusLine(page, '↕️ Sort: Reported (Descending)');
      await expect(moderationCard(list)).toHaveCount(7, { timeout: 8000 });
      for (const text of otherReviewerTexts) {
        await expect(moderationCard(list).filter({ hasText: text })).toBeVisible();
      }
      for (let i = 1; i <= feedbackTexts.length; i++) {
        await expect(moderationCard(list).filter({ hasText: `Scroll test reply ${i}.` })).toBeVisible();
      }
      await expect(paginationCount(moderationView(page))).toContainText('7');
      await screenshot(page, 'moderation-queue-seven-items');
    });

    await test.step('Filter by type Comment — four cards are listed', async () => {
      await scopeModerationQueue(page, `${tag}:`, () => fillRole(page, MOD_BLOCK, 'COMMENT', 'moderation-filter-type'));
      await expect(moderationCard(list)).toHaveCount(4, { timeout: 8000 });
      await screenshot(page, 'moderation-filter-type-comment');
    });

    await test.step('Filter by the author name of the profile owner — four cards are listed', async () => {
      await scopeModerationQueue(page, `${tag}:`, () => fillText(page, MOD_BLOCK, 'Author', master.owner.name));
      await expect(moderationCard(list)).toHaveCount(4, { timeout: 8000 });
      await screenshot(page, 'moderation-filter-author');
    });

    await test.step('Filter by the reason text "flagged reply" — four cards are listed', async () => {
      await scopeModerationQueue(page, `${tag}: flagged reply`);
      await expect(moderationCard(list)).toHaveCount(4, { timeout: 8000 });
      await screenshot(page, 'moderation-filter-reason');
    });

    await test.step('Go back to the plain list — all seven cards are listed again', async () => {
      await scopeModerationQueue(page, `${tag}:`);
      await expect(moderationCard(list)).toHaveCount(7, { timeout: 8000 });
    });

    await test.step('Set the moderation page size to five — the first page lists five cards and the counter reads "1–5 of 7"', async () => {
      pageSizes = await getPageSizes(page);
      const { adsPageSize, providerProfilesPageSize, usersPageSize } = pageSizes;
      await changePageSizes(page, adsPageSize, providerProfilesPageSize, usersPageSize, 5);
      // changePageSizes only clicks Save -- it deliberately doesn't close Settings, so close it explicitly here.
      await breadcrumbBack(visibleOverlay(page)).click();
      await visibleOverlay(page).waitFor({ state: 'hidden', timeout: 5000 });
      await scopeModerationQueue(page, `${tag}:`);

      await expect(moderationCard(list)).toHaveCount(5, { timeout: 8000 });
      await expect(paginationCount(moderationView(page))).toContainText('1–5 of 7');
      await screenshot(page, 'moderation-pagination-page1');
    });

    await test.step('Go to the next page — two cards are listed and the counter reads "6–7 of 7"', async () => {
      await goToNextPage(page);
      await expect(moderationCard(list)).toHaveCount(2, { timeout: 8000 });
      await expect(paginationCount(moderationView(page))).toContainText('6–7 of 7');
      await screenshot(page, 'moderation-pagination-page2');
    });

    await test.step('Go to the previous page, forward again, then to the first page — five cards are listed', async () => {
      await goToPrevPage(page);
      await expect(moderationCard(list)).toHaveCount(5, { timeout: 8000 });

      // First and Last are enabled only from a non-boundary page, so go forward once more before testing each.
      await goToNextPage(page);
      await expect(moderationCard(list)).toHaveCount(2, { timeout: 8000 });

      await goToFirstPage(page);
      await expect(moderationCard(list)).toHaveCount(5, { timeout: 8000 });
    });

    await test.step('Go to the last page — two cards are listed', async () => {
      await goToLastPage(page);
      await expect(moderationCard(list)).toHaveCount(2, { timeout: 8000 });
      await screenshot(page, 'moderation-pagination-last-page');
    });

    await test.step('Go to the first page again — five cards are listed', async () => {
      await goToFirstPage(page);
      await expect(moderationCard(list)).toHaveCount(5, { timeout: 8000 });
    });

    await test.step('Put the default page size back — all seven cards fit on one page, shown scrolled to the end of the list', async () => {
      const { adsPageSize, providerProfilesPageSize, usersPageSize, moderationPageSize: moderationDefault } = pageSizes;
      await changePageSizes(page, adsPageSize, providerProfilesPageSize, usersPageSize, moderationDefault);
      await breadcrumbBack(visibleOverlay(page)).click();
      await visibleOverlay(page).waitFor({ state: 'hidden', timeout: 5000 });
      await scopeModerationQueue(page, `${tag}:`);
      // Restoring the default page size means all 7 items fit on a single page again.
      await expect(moderationCard(list)).toHaveCount(7, { timeout: 8000 });

      await list.evaluate(el => el.scrollIntoView({ block: 'end' }));
      await screenshot(page, 'moderation-queue-scrolled-many-items');
    });

    const statusTarget = moderationCard(list).filter({ hasText: 'Scroll test feedback 1.' });

    await test.step('Confirm the violation of the first review — it leaves the default list and six cards remain', async () => {
      await expect(statusTarget.getByRole('button', { name: 'Confirm violation', exact: true })).toBeVisible();
      await statusTarget.getByRole('button', { name: 'Confirm violation', exact: true }).click();
      await dismissNotification(page);

      await expect(moderationCard(list)).toHaveCount(6, { timeout: 8000 });
      await screenshot(page, 'moderation-confirmed-item-hidden-by-default');
    });

    await test.step('Filter by status Confirmed hidden — only that review is listed, with an Approve button and no Confirm violation button', async () => {
      await scopeModerationQueue(page, `${tag}:`, () => fillRole(page, MOD_BLOCK, 'CONFIRMED_HIDDEN', 'moderation-filter-status'));
      await expect(moderationCard(list)).toHaveCount(1, { timeout: 8000 });
      const confirmedCard = moderationCard(list).filter({ hasText: 'Scroll test feedback 1.' });
      await expect(confirmedCard).toContainText('CONFIRMED_HIDDEN');
      await expect(confirmedCard.getByRole('button', { name: 'Confirm violation', exact: true })).toHaveCount(0);
      await expect(confirmedCard.getByRole('button', { name: 'Approve', exact: true })).toBeVisible();
      await screenshot(page, 'moderation-confirmed-item-status-filter');
    });

    await test.step('Approve the confirmed review and go back to the plain list — six cards are listed', async () => {
      const confirmedCard = moderationCard(list).filter({ hasText: 'Scroll test feedback 1.' });
      await confirmedCard.getByRole('button', { name: 'Approve', exact: true }).click();
      await dismissNotification(page);
      await scopeModerationQueue(page, `${tag}:`);
      await expect(moderationCard(list)).toHaveCount(6, { timeout: 8000 });
    });

    await test.step('Approve every remaining card — the list is empty, so the shared queue holds none of this test\'s items', async () => {
      let remaining = await list.getByRole('button', { name: 'Approve', exact: true }).count();
      while (remaining > 0) {
        await list.getByRole('button', { name: 'Approve', exact: true }).first().click();
        await dismissNotification(page);
        remaining = await list.getByRole('button', { name: 'Approve', exact: true }).count();
      }
      await expect(moderationCard(list)).toHaveCount(0);
      await screenshot(page, 'moderation-queue-empty-after-cleanup');
    });
  });
});
