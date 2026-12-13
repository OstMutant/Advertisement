/* ── Header ──────────────────────────────────────────────────────────────────
 * Description: Flow helpers for the City reference-data domain -- switching to the Cities sub-tab,
 *   creating a city through its overlay form, selecting a city in the advertisement form, and
 *   asserting a city name is shown on a card / view overlay.
 * Usage: None -- a library only, required by spec files (see Input).
 * Uses: ../_helpers (screenshot, assertOverlayHasText, notification), ./category.flow
 *   (openReferenceDataTab and findTaxons, shared with the Categories sub-tab since both live under Reference Data).
 * Env: None.
 * Input: required by 03-marketplace-promotion-flow.spec.js (openCitiesSubTab),
 *   07-marketplace-delete-flow.spec.js (assertCardHasCity) and advertisement.flow.js
 *   (selectCityInAdForm, assertCardHasCity, assertViewOverlayHasCity).
 * Outputs: exports openCitiesSubTab, runCreateCityFlow, selectCityInAdForm, assertCardHasCity,
 *   assertViewOverlayHasCity, and the locators cityOverlay, cityManagementView.
 * Returns: N/A
 * ──────────────────────────────────────────────────────────────────────────── */
const { screenshot, assertOverlayHasText, notification } = require('../_helpers');
const { openReferenceDataTab, findTaxons, taxonLocaleContent } = require('./category.flow');

/**
 * Navigates to Reference Data, then switches to the Cities sub-tab.
 * @param {import('@playwright/test').Page} page
 * @returns {Promise<void>}
 */
async function openCitiesSubTab(page) {
  await openReferenceDataTab(page);
  await page.locator('.reference-data-sub-tabs').getByRole('tab', { name: /Cities|Міста/i }).click();
  await cityManagementView(page).waitFor({ timeout: 5000 });
}

/**
 * Creates a city with EN/UK name and description through the city overlay form, then verifies it
 * appears in the city management list.
 * @param {import('@playwright/test').Page} page
 * @param {import('@playwright/test').Expect} expect
 * @param {object} params
 * @param {string} params.nameEn
 * @param {string} params.descriptionEn
 * @param {string} params.nameUk
 * @param {string} params.descriptionUk
 * @param {string} [params.screenshotPrefix] when set, screenshots are taken before/after save.
 * @returns {Promise<void>}
 */
async function runCreateCityFlow(page, expect, { nameEn, descriptionEn, nameUk, descriptionUk, screenshotPrefix }) {
  await openCitiesSubTab(page);
  await cityManagementView(page).getByRole('button', { name: /add new|додати/i }).click();
  const overlay = cityOverlay(page);
  await overlay.waitFor({ timeout: 5000 });

  const localeContents = taxonLocaleContent(overlay);
  await localeContents.nth(0).getByRole('textbox', { name: /name|назва/i }).fill(nameEn);
  await localeContents.nth(0).getByRole('textbox', { name: /description|опис/i }).fill(descriptionEn);
  await localeContents.nth(1).getByRole('textbox', { name: /name|назва/i }).fill(nameUk);
  await localeContents.nth(1).getByRole('textbox', { name: /description|опис/i }).fill(descriptionUk);

  if (screenshotPrefix) await screenshot(page, `${screenshotPrefix}-form`);

  await overlay.getByRole('button', { name: /зберегти|save/i }).click();
  await expect(notification(page)).toBeVisible({ timeout: 5000 });
  await notification(page).getByRole('button').click();
  await overlay.getByRole('button', { name: /cancel|скасувати/i }).click();
  await overlay.waitFor({ state: 'hidden', timeout: 8000 });
  const view = await findTaxons(page, 'city', nameEn);
  await expect(view.getByText(nameEn, { exact: true })).toBeVisible({ timeout: 5000 });

  if (screenshotPrefix) await screenshot(page, `${screenshotPrefix}-created`);
}

/**
 * Selects a city in the advertisement form's city combo box by typing its name and clicking the
 * suggestion with exactly that name, once it is listed.
 * @param {import('@playwright/test').Page} page
 * @param {import('@playwright/test').Locator} overlay the advertisement overlay.
 * @param {string} cityName
 * @returns {Promise<void>}
 */
async function selectCityInAdForm(page, overlay, cityName) {
  const comboBox = overlay.getByTestId('advertisement-overlay-field-city').getByRole('combobox');
  await comboBox.click();
  await comboBox.fill(cityName);
  await page.getByRole('option', { name: cityName, exact: true }).click();
}

/**
 * Asserts an advertisement card shows the expected city name.
 * @param {import('@playwright/test').Page} page
 * @param {import('@playwright/test').Expect} expect
 * @param {import('@playwright/test').Locator} card
 * @param {string} cityName
 * @param {string} [screenshotName] when set, takes a screenshot after the assertion passes.
 * @returns {Promise<void>}
 */
async function assertCardHasCity(page, expect, card, cityName, screenshotName) {
  const row = card.getByRole('list', { name: 'City:' });
  await expect(row).toBeVisible({ timeout: 5000 });
  await expect(row.getByRole('listitem').filter({ hasText: cityName })).toBeVisible({ timeout: 5000 });
  if (screenshotName) await screenshot(page, screenshotName);
}

/**
 * Asserts the advertisement view overlay shows the expected city chip.
 * @param {import('@playwright/test').Page} page
 * @param {import('@playwright/test').Expect} expect
 * @param {import('@playwright/test').Locator} overlay
 * @param {string} cityName
 * @param {string} [screenshotName] when set, takes a screenshot after the assertion passes.
 * @returns {Promise<void>}
 */
async function assertViewOverlayHasCity(page, expect, overlay, cityName, screenshotName) {
  const chips = overlay.getByRole('list', { name: /^(city|місто)$/i }).getByRole('listitem');
  return assertOverlayHasText(page, expect, chips, cityName, screenshotName);
}

/**
 * The city form overlay, inside the given scope.
 * Globals: none.
 * Arguments: see the @param lines below.
 * Outputs: none; builds a locator without querying the page.
 * Returns: the Locator of the '.city-overlay' elements inside the scope.
 * @param {import('@playwright/test').Page | import('@playwright/test').Locator} scope
 * @returns {import('@playwright/test').Locator}
 */
function cityOverlay(scope) {
  return scope.locator('.city-overlay');
}

/**
 * The city management page of the Reference Data tab, inside the given scope.
 * Globals: none.
 * Arguments: see the @param lines below.
 * Outputs: none; builds a locator without querying the page.
 * Returns: the Locator of the '.city-management-view' elements inside the scope.
 * @param {import('@playwright/test').Page | import('@playwright/test').Locator} scope
 * @returns {import('@playwright/test').Locator}
 */
function cityManagementView(scope) {
  return scope.locator('.city-management-view');
}

module.exports = {
  openCitiesSubTab,
  runCreateCityFlow,
  selectCityInAdForm,
  assertCardHasCity,
  assertViewOverlayHasCity,
  cityOverlay, cityManagementView,
};
