/* ── Header ──────────────────────────────────────────────────────────────────
 * Description: Flow helpers for the advertisement list's filter panel -- opening/closing the
 *   query block, filling the title filter, applying/clearing filters, and asserting the
 *   query-status-bar text reflects the active filter.
 * Usage: None -- a library only, required by spec files (see Input).
 * Uses: ../_helpers (screenshot, paginationCount), ./filter.flow (queryStatusBar).
 * Env: None.
 * Input: required by 01-marketplace-empty-flow.spec.js (runOpenFilterPanelFlow, runFillTitleFilterFlow,
 *   runApplyFilterFlow, runVerifyFilterStatusFlow, runClearFilterFlow, runCloseFilterPanelFlow),
 *   03-marketplace-promotion-flow.spec.js, 04-provider-profile-flow.spec.js,
 *   05-marketplace-advertisement-flow.spec.js and 07-marketplace-delete-flow.spec.js (runOpenFilterPanelFlow,
 *   runFillTitleFilterFlow, runApplyFilterFlow).
 *   Also required by _flows/advertisement.flow.js (runOpenFilterPanelFlow, runFillTitleFilterFlow,
 *   runApplyFilterFlow, runClearFilterFlow, runCloseFilterPanelFlow).
 * Outputs: exports runOpenFilterPanelFlow, runFillTitleFilterFlow, runApplyFilterFlow,
 *   runVerifyFilterStatusFlow, runClearFilterFlow, runCloseFilterPanelFlow.
 * Returns: N/A
 * ──────────────────────────────────────────────────────────────────────────── */
const { screenshot, paginationCount } = require('../_helpers');
const { queryStatusBar } = require('./filter.flow');

/**
 * Opens the advertisement query/filter panel by clicking the query status bar.
 * @param {import('@playwright/test').Page} page
 * @param {import('@playwright/test').Expect} expect
 * @returns {Promise<void>}
 */
async function runOpenFilterPanelFlow(page, expect) {
  await queryStatusBar(page).first().click();
  await expect(page.getByTestId('advertisement-query-block')).toBeVisible();
  await screenshot(page, 'filter-panel-open');
}

/**
 * Fills the title filter input inside the open query block.
 * @param {import('@playwright/test').Page} page
 * @param {string} text
 * @returns {Promise<void>}
 */
async function runFillTitleFilterFlow(page, text) {
  await page.getByTestId('advertisement-query-block').getByRole('textbox').and(page.getByTestId('advertisement-query-block').getByPlaceholder(/title|заголовок/i)).fill(text);
  await screenshot(page, 'filter-title-filled');
}

/**
 * Clicks the query block's Apply button and waits for the filtered result to render -- either at
 * least one matching card (default), or an explicit zero-result pagination count when the filter
 * is genuinely expected to match nothing.
 * @param {import('@playwright/test').Page} page
 * @param {import('@playwright/test').Expect} expect
 * @param {boolean} [expectResults=true] set false only when the filter is expected to match zero ads.
 * @returns {Promise<void>}
 */
async function runApplyFilterFlow(page, expect, expectResults = true) {
  await page.getByTestId('advertisement-query-block').getByRole('button', { name: /apply changes|застосувати зміни/i }).first().click();
  if (expectResults) {
    await expect(page.getByTestId('advertisement-card').first()).toBeVisible({ timeout: 8000 });
  } else {
    await expect(paginationCount(page)).toContainText('0–0', { timeout: 8000 });
  }
  await screenshot(page, 'filter-applied');
}

/**
 * Clicks the query block's Clear button and waits for the pagination count to reappear.
 * @param {import('@playwright/test').Page} page
 * @param {import('@playwright/test').Expect} expect
 * @returns {Promise<void>}
 */
async function runClearFilterFlow(page, expect) {
  await page.getByTestId('advertisement-query-block').getByRole('button', { name: /clear changes|очистити зміни/i }).first().click();
  await expect(paginationCount(page)).toBeVisible({ timeout: 8000 });
  await screenshot(page, 'filter-cleared');
}

/**
 * Asserts the query-status-bar text contains the expected active-filter summary.
 * @param {import('@playwright/test').Page} page
 * @param {import('@playwright/test').Expect} expect
 * @param {string} text expected substring of the status bar text.
 * @returns {Promise<void>}
 */
async function runVerifyFilterStatusFlow(page, expect, text) {
  await expect(queryStatusBar(page)).toContainText(text);
  await screenshot(page, 'filter-status-active');
}

/**
 * Closes the advertisement query/filter panel by clicking the query status bar again.
 * @param {import('@playwright/test').Page} page
 * @param {import('@playwright/test').Expect} expect
 * @returns {Promise<void>}
 */
async function runCloseFilterPanelFlow(page, expect) {
  await queryStatusBar(page).first().click();
  await expect(page.getByTestId('advertisement-query-block')).toBeHidden();
  await screenshot(page, 'filter-panel-closed');
}

module.exports = {
  runOpenFilterPanelFlow,
  runFillTitleFilterFlow,
  runApplyFilterFlow,
  runVerifyFilterStatusFlow,
  runClearFilterFlow,
  runCloseFilterPanelFlow,
};
