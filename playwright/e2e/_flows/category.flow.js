/* ── Header ──────────────────────────────────────────────────────────────────
 * Description: Flow helpers for the Category reference-data domain -- switching to the
 *   Reference Data / Categories tab, creating a category through its overlay form, selecting an
 *   item in any vaadin-multi-select-combo-box by typing its label (also reused outside the
 *   advertisement form, e.g. the provider-profile overlay's own category combo box), and
 *   asserting category names/chips (including deleted/struck-through state) appear on a card,
 *   view overlay, or activity diff.
 * Usage: None -- a library only, required by spec files (see Input).
 * Uses: ../_helpers (screenshot), ./filter.flow (applyFilter, clearFilter, waitForVaadin).
 * Env: None.
 * Input: required by 03-marketplace-promotion-flow.spec.js (selectCategoryInAdForm,
 *   assertViewOverlayHasDeletedCategory, assertActivityDiffHasStruckThroughCategory),
 *   04-provider-profile-flow.spec.js (selectInMultiSelectComboBox),
 *   05-marketplace-advertisement-flow.spec.js (assertViewOverlayHasCategories),
 *   06-seed-filter-sort-pagination.spec.js (runCreateCategoryFlow); also required internally by
 *   advertisement.flow.js, city.flow.js, delete.flow.js, and seed.flow.js.
 * Outputs: exports openReferenceDataTab, findTaxons, clearTaxonFilter, runCreateCategoryFlow, selectInMultiSelectComboBox,
 *   selectCategoryInAdForm, assertCardHasCategories, assertViewOverlayHasCategories,
 *   assertViewOverlayHasDeletedCategory, assertActivityDiffHasStruckThroughCategory.
 * Returns: N/A
 * ──────────────────────────────────────────────────────────────────────────── */
const { screenshot } = require('../_helpers');
const { applyFilter, clearFilter, waitForVaadin } = require('./filter.flow');

const TAXON_NAME_PLACEHOLDER = /name\.\.\.|назва\.\.\./i;

/**
 * Navigates to the Reference Data tab, then (re-)selects the Categories sub-tab.
 * @param {import('@playwright/test').Page} page
 * @returns {Promise<void>}
 */
async function openReferenceDataTab(page) {
  await page.locator('.main-tabs').getByRole('tab', { name: /Reference Data|Довідникові дані/i }).click();
  // Sub-tabs retain their last selection across visibility toggles — reselect Categories explicitly.
  await page.locator('.reference-data-sub-tabs').getByRole('tab', { name: /Categories|Категорії/i }).click();
  await page.locator('.category-management-view').waitFor({ timeout: 5000 });
}

/**
 * Opens the category or city list's query panel when it is closed and returns the list's view.
 * @param {import('@playwright/test').Page} page
 * @param {'category'|'city'} domain
 * @returns {Promise<import('@playwright/test').Locator>}
 */
async function openTaxonQuery(page, domain) {
  const view = page.locator(`.${domain}-management-view`);
  const nameField = view.getByPlaceholder(TAXON_NAME_PLACEHOLDER).first();
  if (!await nameField.isVisible()) await view.locator('.query-status-bar').click();
  await nameField.waitFor({ state: 'visible', timeout: 5000 });
  return view;
}

/**
 * Narrows a category or city list to the entries whose name contains the text, so an entry is found
 * whatever page it would otherwise be on.
 * @param {import('@playwright/test').Page} page
 * @param {'category'|'city'} domain
 * @param {string} name part of a name in any language.
 * @param {'Deleted'|'All'} [state] when left out, the state filter stays as it is.
 * @returns {Promise<import('@playwright/test').Locator>} the list's view.
 */
async function findTaxons(page, domain, name, state) {
  const view = await openTaxonQuery(page, domain);
  // The placeholder matches the field host as well as its input, so only the textbox is filled.
  await view.getByRole('textbox').and(view.getByPlaceholder(TAXON_NAME_PLACEHOLDER)).fill(name);
  if (state) {
    await view.getByRole('combobox').and(view.getByPlaceholder(/^(active|активні)$/i)).click();
    await page.getByRole('option', { name: state, exact: true }).click();
  }
  await waitForVaadin(page);
  await applyFilter(page, `.${domain}-management-view .taxon-query-block`);
  return view;
}

/**
 * Returns a category or city list to its default filter and sort: active entries by name.
 * @param {import('@playwright/test').Page} page
 * @param {'category'|'city'} domain
 * @returns {Promise<void>}
 */
async function clearTaxonFilter(page, domain) {
  await openTaxonQuery(page, domain);
  await clearFilter(page, `.${domain}-management-view .taxon-query-block`);
}

/**
 * Creates a category with EN/UK name and description through the taxon overlay form, then
 * verifies it appears in the category management list.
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
async function runCreateCategoryFlow(page, expect, { nameEn, descriptionEn, nameUk, descriptionUk, screenshotPrefix }) {
  await openReferenceDataTab(page);
  await page.locator('.category-management-view').getByRole('button', { name: /add new|додати/i }).click();
  const overlay = page.locator('.category-overlay');
  await overlay.waitFor({ timeout: 5000 });

  const localeContents = overlay.locator('.taxon-locale-content');
  await localeContents.nth(0).getByRole('textbox', { name: /name|назва/i }).fill(nameEn);
  await localeContents.nth(0).getByRole('textbox', { name: /description|опис/i }).fill(descriptionEn);
  await localeContents.nth(1).getByRole('textbox', { name: /name|назва/i }).fill(nameUk);
  await localeContents.nth(1).getByRole('textbox', { name: /description|опис/i }).fill(descriptionUk);

  if (screenshotPrefix) await screenshot(page, `${screenshotPrefix}-form`);

  await overlay.getByRole('button', { name: /зберегти|save/i }).click();
  await expect(page.locator('vaadin-notification-card')).toBeVisible({ timeout: 5000 });
  await page.locator('vaadin-notification-card').getByRole('button').click();
  await overlay.getByRole('button', { name: /cancel|скасувати/i }).click();
  await overlay.waitFor({ state: 'hidden', timeout: 8000 });
  const view = await findTaxons(page, 'category', nameEn);
  await expect(view.getByText(nameEn, { exact: true })).toBeVisible({ timeout: 5000 });

  if (screenshotPrefix) await screenshot(page, `${screenshotPrefix}-created`);
}

// Waits for Vaadin server round-trips to settle (same pattern as waitForVaadin in filter.flow.js).
async function waitForVaadinIdle(page) {
  await page.evaluate(() => new Promise(r => setTimeout(r, 0)));
  await page.waitForFunction(() => {
    if (window.Vaadin?.Flow?.clients) {
      const clients = Object.values(window.Vaadin.Flow.clients);
      if (clients.some(c => typeof c.isActive === 'function' && c.isActive())) return false;
    }
    return true;
  }, { timeout: 8000 });
}

/**
 * Toggles an item of any vaadin-multi-select-combo-box: a selected one is removed with its chip's
 * button, another one is selected by typing its label and clicking the suggestion with exactly that label.
 * @param {import('@playwright/test').Page} page
 * @param {import('@playwright/test').Locator} comboBox the vaadin-multi-select-combo-box itself.
 * @param {string} itemLabel exact item label.
 * @returns {Promise<void>}
 */
async function selectInMultiSelectComboBox(page, comboBox, itemLabel) {
  // Focusing the input blurs title/description, so Vaadin syncs their values before the change.
  const input = comboBox.getByRole('combobox');
  await input.click();
  await waitForVaadinIdle(page);
  const selected = await comboBox.evaluate((el, label) => (el.selectedItems || []).some(i => i.label === label), itemLabel);
  if (selected) {
    // Clicking a selected suggestion found by its typed label leaves it selected.
    await page.keyboard.press('Escape');
    await comboBox.locator(`vaadin-multi-select-combo-box-chip[title="${itemLabel}"] [part="remove-button"]`).click();
  } else {
    await input.fill(itemLabel);
    await page.getByRole('option', { name: itemLabel, exact: true }).click();
    await waitForVaadinIdle(page);
    await page.keyboard.press('Escape');
  }
  await page.locator('vaadin-multi-select-combo-box-overlay[opened]').first().waitFor({ state: 'hidden', timeout: 5000 });
  await waitForVaadinIdle(page);
}

/**
 * Selects a category in the advertisement form's multi-select combo box.
 * @param {import('@playwright/test').Page} page
 * @param {import('@playwright/test').Locator} overlay the advertisement overlay.
 * @param {string} categoryName exact category label to select.
 * @returns {Promise<void>}
 */
async function selectCategoryInAdForm(page, overlay, categoryName) {
  const comboBox = overlay.getByTestId('advertisement-overlay-field-categories');
  await selectInMultiSelectComboBox(page, comboBox, categoryName);
}

/**
 * Asserts an advertisement card's "Categories:" chip row holds exactly the expected category chips.
 * @param {import('@playwright/test').Page} page
 * @param {import('@playwright/test').Expect} expect
 * @param {import('@playwright/test').Locator} card
 * @param {string[]} categoryNames
 * @param {string} [screenshotName] when set, takes a screenshot after the assertion passes.
 * @returns {Promise<void>}
 */
async function assertCardHasCategories(page, expect, card, categoryNames, screenshotName) {
  const row = card.getByRole('list', { name: 'Categories:' });
  await expect(row).toBeVisible({ timeout: 5000 });
  await expect(row.getByRole('listitem')).toHaveCount(categoryNames.length, { timeout: 5000 });
  for (const name of categoryNames) {
    await expect(row.getByRole('listitem').filter({ hasText: name })).toBeVisible({ timeout: 5000 });
  }
  if (screenshotName) await screenshot(page, screenshotName);
}

/**
 * Asserts the advertisement view overlay shows exactly the expected set of category chips.
 * @param {import('@playwright/test').Page} page
 * @param {import('@playwright/test').Expect} expect
 * @param {import('@playwright/test').Locator} overlay
 * @param {string[]} categoryNames
 * @param {string} [screenshotName] when set, takes a screenshot after the assertion passes.
 * @returns {Promise<void>}
 */
async function assertViewOverlayHasCategories(page, expect, overlay, categoryNames, screenshotName) {
  const chips = overlay.getByRole('list', { name: /^(categories|категорії)$/i }).getByRole('listitem');
  await expect(chips).toHaveCount(categoryNames.length, { timeout: 5000 });
  for (const name of categoryNames) {
    await expect(chips.filter({ hasText: name })).toBeVisible({ timeout: 5000 });
  }
  if (screenshotName) await screenshot(page, screenshotName);
}

/**
 * Asserts the advertisement view overlay's category chip for a soft-deleted category is visible
 * and carries the deleted (struck-through) styling class.
 * @param {import('@playwright/test').Page} page
 * @param {import('@playwright/test').Expect} expect
 * @param {import('@playwright/test').Locator} overlay
 * @param {string} categoryName
 * @param {string} [screenshotName] when set, takes a screenshot after the assertion passes.
 * @returns {Promise<void>}
 */
async function assertViewOverlayHasDeletedCategory(page, expect, overlay, categoryName, screenshotName) {
  const chip = overlay.getByRole('list', { name: /^(categories|категорії)$/i }).getByRole('listitem').filter({ hasText: categoryName });
  await expect(chip).toBeVisible({ timeout: 5000 });
  await expect(chip).toHaveClass(/advertisement-category-chip--deleted/);
  if (screenshotName) await screenshot(page, screenshotName);
}

/**
 * Asserts an activity diff's changes element shows the category name inside a struck-through
 * (`<s>`) element.
 * @param {import('@playwright/test').Page} page
 * @param {import('@playwright/test').Expect} expect
 * @param {import('@playwright/test').Locator} changes the `.entity-activity-changes` locator.
 * @param {string} categoryName
 * @param {string} [screenshotName] when set, takes a screenshot after the assertion passes.
 * @returns {Promise<void>}
 */
async function assertActivityDiffHasStruckThroughCategory(page, expect, changes, categoryName, screenshotName) {
  await expect(changes.locator('s').filter({ hasText: categoryName })).toBeVisible({ timeout: 5000 });
  if (screenshotName) await screenshot(page, screenshotName);
}

module.exports = {
  openReferenceDataTab,
  findTaxons,
  clearTaxonFilter,
  runCreateCategoryFlow,
  selectInMultiSelectComboBox,
  selectCategoryInAdForm,
  assertCardHasCategories,
  assertViewOverlayHasCategories,
  assertViewOverlayHasDeletedCategory,
  assertActivityDiffHasStruckThroughCategory,
};
