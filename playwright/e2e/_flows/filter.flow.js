/* ── Header ──────────────────────────────────────────────────────────────────
 * Description: Shared query-bar helpers for the filter/sort/pagination panels used by both the
 *   advertisement and user list views -- opening the panel, applying/clearing filters,
 *   waiting for Vaadin server round-trips, filling every filter field type (text, number, role
 *   with optional testId for disambiguation when a block has multiple combos, category, city,
 *   ad-kind, date range), sort-icon cycling, pagination navigation, and higher-level verification
 *   helpers that assert a full sort/date-range/pagination scenario end to end.
 * Usage: None -- a library only, required by spec files (see Input).
 * Uses: @playwright/test (expect), ../_helpers (screenshot).
 * Env: None.
 * Input: required by 01-marketplace-empty-flow.spec.js (setDateRange),
 *   03-marketplace-promotion-flow.spec.js (applyFilter, clickSort, goToNextPage, setDateRange),
 *   04-provider-profile-flow.spec.js (verifyDateRangeFilters, openQueryPanel, applyFilter, clearFilter,
 *   fillText, fillRole, goToNextPage, goToPrevPage, goToFirstPage, goToLastPage, assertSortStatusLine),
 *   06-seed-filter-sort-pagination.spec.js (the query-panel, filter-field, sort and pagination helpers), category.flow.js
 *   (applyFilter, clearFilter, waitForVaadin) and timeline.flow.js (openQueryPanel, applyFilter,
 *   clearFilter, waitForVaadin).
 * Outputs: exports openQueryPanel, applyFilter, clearFilter, waitForVaadin,
 *   clickSort, resetDefaultSorts, fillText, fillNumber, fillRole, fillCategory, fillCity,
 *   fillAdKind, setDateRange, getRow, getTotalCount, goToNextPage, goToPrevPage, goToFirstPage,
 *   goToLastPage, verifyPagination, verifyDateRangeFilters, verifySortColumn, verifySortColumnChanges,
 *   assertSortStatusLine.
 * Returns: N/A
 * ──────────────────────────────────────────────────────────────────────────── */
const { expect } = require('@playwright/test');
const { screenshot } = require('../_helpers');

// ── panel helpers ─────────────────────────────────────────────────────────────

/**
 * Opens the query filter/sort panel by clicking the visible query-status-bar. Both views (ads +
 * users) have a .query-status-bar; only the active tab's bar is visible, so :visible scopes the
 * click to whichever one is currently on screen.
 * @param {import('@playwright/test').Page} page
 * @param {string} blockSelector CSS selector for the panel expected to become visible.
 * @returns {Promise<void>}
 */
async function openQueryPanel(page, blockSelector) {
  await page.locator('.query-status-bar:visible').click();
  await page.locator(blockSelector).waitFor({ state: 'visible', timeout: 5000 });
}

// ── action helpers ────────────────────────────────────────────────────────────

/**
 * Waits for Vaadin to finish the server round-trip triggered by a button click. setTimeout(0)
 * yields so Vaadin can enqueue its WebSocket message before isActive() is checked.
 * @param {import('@playwright/test').Page} page
 * @returns {Promise<void>}
 */
async function waitForVaadin(page) {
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
 * Clicks the Apply button and waits for Vaadin to settle. Scoped to .query-action-block (the
 * Apply/Clear button wrapper QueryActionBlock adds around itself) rather than the whole
 * blockSelector -- fields inside the block (e.g. UserPickerField's own clear button) can carry a
 * title containing "Apply"/"Clear" too, which would otherwise match.
 * @param {import('@playwright/test').Page} page
 * @param {string} blockSelector
 * @returns {Promise<void>}
 */
async function applyFilter(page, blockSelector) {
  await page.locator(`${blockSelector} .query-action-block`).getByRole('button', { name: /apply changes|застосувати зміни/i }).click();
  await waitForVaadin(page);
}

/**
 * Clicks the Clear button and waits for Vaadin to settle. Same scoping rationale as applyFilter.
 * @param {import('@playwright/test').Page} page
 * @param {string} blockSelector
 * @returns {Promise<void>}
 */
async function clearFilter(page, blockSelector) {
  await page.locator(`${blockSelector} .query-action-block`).getByRole('button', { name: /clear changes|очистити зміни/i }).click();
  await waitForVaadin(page);
}

// ── row locator ───────────────────────────────────────────────────────────────

/**
 * Locates the query-inline-row whose sort label matches labelText, scoped inside blockSelector.
 * @param {import('@playwright/test').Page} page
 * @param {string} blockSelector
 * @param {string} labelText
 * @returns {import('@playwright/test').Locator}
 */
function getRow(page, blockSelector, labelText) {
  return page.locator(`${blockSelector} .query-inline-row`)
    .filter({ has: page.locator('.query-inline-label-sort', { hasText: labelText }) });
}

// ── sort helpers ──────────────────────────────────────────────────────────────

/**
 * Clicks a column's sort icon and applies. Cycles NEUTRAL → ASC → DESC → NEUTRAL on each call.
 * After apply, waits for resultItemSelector to be visible (data refresh confirmation).
 * @param {import('@playwright/test').Page} page
 * @param {string} blockSelector
 * @param {string} labelText sort column label.
 * @param {string} [resultItemSelector] when set, waited on for visibility after apply.
 * @returns {Promise<void>}
 */
async function clickSort(page, blockSelector, labelText, resultItemSelector) {
  await getRow(page, blockSelector, labelText).locator('.sort-icon').click();
  await applyFilter(page, blockSelector);
  if (resultItemSelector) {
    await page.locator(resultItemSelector).first().waitFor({ state: 'visible', timeout: 8000 });
  }
}

/**
 * Resets both default sort columns (Updated At, Created At -- both DESC by default) to NEUTRAL.
 * Both blocks default to "Updated At DESC, Created At DESC"; clearFilter() resets to that default,
 * not to NEUTRAL, so this helper clicks each default sort icon once (DESC → NEUTRAL) and applies,
 * yielding a fully neutral sort state so individual sort tests can run in isolation.
 * @param {import('@playwright/test').Page} page
 * @param {string} blockSelector
 * @returns {Promise<void>}
 */
async function resetDefaultSorts(page, blockSelector) {
  await getRow(page, blockSelector, 'Updated At').locator('.sort-icon').click();
  await applyFilter(page, blockSelector);
  await getRow(page, blockSelector, 'Created At').locator('.sort-icon').click();
  await applyFilter(page, blockSelector);
}

/**
 * Asserts the visible query status bar's sort summary text equals the expected string.
 * @param {import('@playwright/test').Page} page
 * @param {string} expected exact text of the sort summary line.
 * @returns {Promise<void>}
 */
async function assertSortStatusLine(page, expected) {
  await expect(page.locator('.query-status-bar:visible .query-status-bar-sort-info')).toHaveText(expected);
}

// ── field fill helpers ────────────────────────────────────────────────────────

/**
 * Fills a text filter field identified by its row label.
 * @param {import('@playwright/test').Page} page
 * @param {string} blockSelector
 * @param {string} labelText
 * @param {string} value
 * @returns {Promise<void>}
 */
async function fillText(page, blockSelector, labelText, value) {
  await getRow(page, blockSelector, labelText).locator('.query-text input').fill(value);
}

/**
 * Fills a min/max number range filter identified by its row label. Either bound may be omitted.
 * @param {import('@playwright/test').Page} page
 * @param {string} blockSelector
 * @param {string} labelText
 * @param {number} [minVal]
 * @param {number} [maxVal]
 * @returns {Promise<void>}
 */
async function fillNumber(page, blockSelector, labelText, minVal, maxVal) {
  const inputs = getRow(page, blockSelector, labelText).locator('.query-number input');
  if (minVal !== undefined) await inputs.nth(0).fill(String(minVal));
  if (maxVal !== undefined) await inputs.nth(1).fill(String(maxVal));
}

/**
 * Selects one role value from the multi-select combo in the block. Overlay item elements are
 * inside shadow DOM -- uses keyboard navigation instead of a locator click.
 * @param {import('@playwright/test').Page} page
 * @param {string} blockSelector
 * @param {string} role
 * @param {string} [testId] when a block has more than one multi-select combo (e.g. Moderation's
 *   Type and Status fields), scopes the selector to `[data-testid="${testId}"]` instead of the
 *   bare tag -- same disambiguation `fillCategory`/`fillAdKind` already use.
 * @returns {Promise<void>}
 */
async function fillRole(page, blockSelector, role, testId) {
  const scopedSelector = testId ? `${blockSelector} [data-testid="${testId}"]` : `${blockSelector} vaadin-multi-select-combo-box`;
  const combo = testId ? page.locator(blockSelector).getByTestId(testId) : page.locator(scopedSelector);
  await combo.getByRole('combobox').click();
  // :visible (not just .first()) -- a block with 2+ multi-select combos (e.g. Moderation's Type
  // and Status) leaves each one's own overlay element in the DOM in a hidden state once closed, so
  // a bare .first() can keep resolving to an earlier field's stale closed overlay instead of the
  // one actually opened just now.
  await page.locator('vaadin-multi-select-combo-box-overlay:visible').first().waitFor({ state: 'visible', timeout: 5000 });
  await page.keyboard.type(role);
  // Same race as fillCategory -- wait for a matching item to actually render before selecting it.
  await page.getByRole('option', { name: role }).first()
    .waitFor({ state: 'visible', timeout: 5000 });
  await page.keyboard.press('ArrowDown');
  await page.keyboard.press('Enter');
  await page.evaluate((sel) => {
    const combo = document.querySelector(sel);
    if (combo) combo.opened = false;
  }, scopedSelector);
  await page.locator('vaadin-multi-select-combo-box-overlay:visible').first().waitFor({ state: 'hidden', timeout: 5000 });
}

/**
 * Selects one category value from the multi-select combo. Scoped by data-testid and waits on the
 * combo's own `opened` property -- avoids colliding with the other multi-select combo on this block.
 * @param {import('@playwright/test').Page} page
 * @param {string} blockSelector
 * @param {string} categoryName
 * @returns {Promise<void>}
 */
async function fillCategory(page, blockSelector, categoryName) {
  const selector = `${blockSelector} [data-testid="advertisement-filter-categories"]`;
  const combo = page.locator(blockSelector).getByTestId('advertisement-filter-categories');
  await combo.getByRole('combobox').click();
  await page.waitForFunction((sel) => document.querySelector(sel)?.opened === true, selector, { timeout: 5000 });
  await page.keyboard.type(categoryName);
  // Filtering re-renders asynchronously -- wait for a matching item to actually render before
  // selecting it, or ArrowDown/Enter can race an empty/stale overlay.
  await page.getByRole('option', { name: categoryName }).first()
    .waitFor({ state: 'visible', timeout: 5000 });
  await page.keyboard.press('ArrowDown');
  await page.keyboard.press('Enter');
  await page.evaluate((sel) => {
    const el = document.querySelector(sel);
    if (el) el.opened = false;
  }, selector);
  await page.waitForFunction((sel) => document.querySelector(sel)?.opened === false, selector, { timeout: 5000 });
}

/**
 * Selects one value from the single-select city combo in the advertisement query block.
 * @param {import('@playwright/test').Page} page
 * @param {string} blockSelector
 * @param {string} cityName
 * @returns {Promise<void>}
 */
async function fillCity(page, blockSelector, cityName) {
  const combo = page.locator(`${blockSelector} vaadin-combo-box`);
  await combo.getByRole('combobox').click();
  await combo.getByRole('combobox').fill(cityName);
  // Same race as fillCategory -- wait for a matching item to actually render before selecting it.
  await page.getByRole('option', { name: cityName }).first()
    .waitFor({ state: 'visible', timeout: 5000 });
  await page.keyboard.press('ArrowDown');
  await page.keyboard.press('Enter');
}

/**
 * Selects one ad-kind value from the multi-select combo -- see fillCategory's own doc for the
 * same shadow-DOM/opened-property rationale.
 * @param {import('@playwright/test').Page} page
 * @param {string} blockSelector
 * @param {string} adKindName
 * @returns {Promise<void>}
 */
async function fillAdKind(page, blockSelector, adKindName) {
  const selector = `${blockSelector} [data-testid="advertisement-filter-ad-kind"]`;
  const combo = page.locator(blockSelector).getByTestId('advertisement-filter-ad-kind');
  await combo.getByRole('combobox').click();
  await page.waitForFunction((sel) => document.querySelector(sel)?.opened === true, selector, { timeout: 5000 });
  await page.keyboard.type(adKindName);
  // Same race as fillCategory -- wait for a matching item to actually render before selecting it.
  await page.getByRole('option', { name: adKindName }).first()
    .waitFor({ state: 'visible', timeout: 5000 });
  await page.keyboard.press('ArrowDown');
  await page.keyboard.press('Enter');
  await page.evaluate((sel) => {
    const el = document.querySelector(sel);
    if (el) el.opened = false;
  }, selector);
  await page.waitForFunction((sel) => document.querySelector(sel)?.opened === false, selector, { timeout: 5000 });
}

/**
 * Sets a date range using the Vaadin date-picker JS API.
 * @param {import('@playwright/test').Page} page
 * @param {string} blockSelector
 * @param {number} pickerStartIndex 0 = first date-pair (created), 2 = second date-pair (updated).
 * @param {string} [startDate] ISO date string.
 * @param {string} [endDate] ISO date string.
 * @returns {Promise<void>}
 */
async function setDateRange(page, blockSelector, pickerStartIndex, startDate, endDate) {
  await page.evaluate(({ selector, idx, start, end }) => {
    const pickers = document.querySelectorAll(`${selector} vaadin-date-picker`);
    const dispatch = (el, date) => {
      el.value = date;
      el.dispatchEvent(new Event('change', { bubbles: true }));
      el.dispatchEvent(new CustomEvent('value-changed', { bubbles: true, detail: { value: date } }));
    };
    if (start && pickers[idx])     dispatch(pickers[idx],     start);
    if (end   && pickers[idx + 1]) dispatch(pickers[idx + 1], end);
  }, { selector: blockSelector, idx: pickerStartIndex, start: startDate, end: endDate });
}

// ── count helper ──────────────────────────────────────────────────────────────

/**
 * Parses total count from ".pagination-count" -- format "{from}-{to} of {total} records".
 * @param {import('@playwright/test').Page} page
 * @returns {Promise<number>}
 */
async function getTotalCount(page) {
  const text = await page.locator('.pagination-count:visible').textContent({ timeout: 5000 });
  const m = text.match(/of\s+(\d+)/);
  return m ? parseInt(m[1], 10) : 0;
}

// ── pagination helpers ────────────────────────────────────────────────────────

/**
 * Clicks the Next page button and waits for Vaadin to settle.
 * @param {import('@playwright/test').Page} page
 * @returns {Promise<void>}
 */
async function goToNextPage(page) {
  await page.getByRole('button', { name: /next|наступна/i }).click();
  await waitForVaadin(page);
}

/**
 * Clicks the Previous page button and waits for Vaadin to settle.
 * @param {import('@playwright/test').Page} page
 * @returns {Promise<void>}
 */
async function goToPrevPage(page) {
  await page.getByRole('button', { name: /prev|попередня/i }).click();
  await waitForVaadin(page);
}

/**
 * Clicks the First page button and waits for Vaadin to settle.
 * @param {import('@playwright/test').Page} page
 * @returns {Promise<void>}
 */
async function goToFirstPage(page) {
  await page.getByRole('button', { name: /first|перша/i }).click();
  await waitForVaadin(page);
}

/**
 * Clicks the Last page button and waits for Vaadin to settle.
 * @param {import('@playwright/test').Page} page
 * @returns {Promise<void>}
 */
async function goToLastPage(page) {
  await page.getByRole('button', { name: /last|остання/i }).click();
  await waitForVaadin(page);
}

// ── sort verification ─────────────────────────────────────────────────────────

/**
 * Verifies ASC/DESC sort for one column including setup, assertions and screenshots.
 * @param {import('@playwright/test').Page} page
 * @param {Object} params
 * @param {string} params.block blockSelector.
 * @param {string} params.sortCol sort column label.
 * @param {string} params.itemSelector result-item selector waited on after each sort click.
 * @param {string} params.assertSelector selector whose text is asserted against firstAsc/firstDesc.
 * @param {Object} [params.setup] setup.reset:
 *   'all'        -> resetDefaultSorts only (clearFilter already done by caller)
 *   'clearAll'   -> clearFilter + resetDefaultSorts
 *   '<column>'   -> clearFilter + clickSort(column) to neutralise one default sort,
 *                   leaving the other default active at DESC (use with startDesc: true)
 *   setup.filter, when set, is applied via fillText + applyFilter before sort assertions.
 * @param {boolean} [params.startDesc=false] true when the column starts at DESC after setup
 *   (Created At / Updated At); asserts DESC first, then clicks -> ASC.
 * @param {string} params.firstAsc expected assertSelector text when sorted ASC.
 * @param {string} params.firstDesc expected assertSelector text when sorted DESC.
 * @param {string} params.prefix screenshot name prefix.
 * @returns {Promise<void>}
 */
async function verifySortColumn(page, {
  block, sortCol, itemSelector, assertSelector,
  setup,
  startDesc = false,
  firstAsc, firstDesc,
  prefix,
}) {
  if (setup?.reset === 'all') {
    await resetDefaultSorts(page, block);
  } else if (setup?.reset === 'clearAll') {
    await clearFilter(page, block);
    await resetDefaultSorts(page, block);
  } else if (setup?.reset) {
    await clearFilter(page, block);
    await clickSort(page, block, setup.reset, itemSelector);
  }
  if (setup?.filter) {
    await fillText(page, block, setup.filter.field, setup.filter.value);
    await applyFilter(page, block);
  }

  const slug = sortCol.toLowerCase().replace(/ /g, '-');
  if (startDesc) {
    await expect(page.locator(assertSelector).first()).toContainText(firstDesc, { timeout: 8000 });
    await screenshot(page, `${prefix}-sort-${slug}-desc`);
    // Sort cycle is NEUTRAL→ASC→DESC→NEUTRAL; from DESC two clicks reach ASC.
    await clickSort(page, block, sortCol, itemSelector); // DESC → NEUTRAL
    await clickSort(page, block, sortCol, itemSelector); // NEUTRAL → ASC
    await expect(page.locator(assertSelector).first()).toContainText(firstAsc, { timeout: 8000 });
    await screenshot(page, `${prefix}-sort-${slug}-asc`);
  } else {
    await clickSort(page, block, sortCol, itemSelector);
    await expect(page.locator(assertSelector).first()).toContainText(firstAsc, { timeout: 8000 });
    await screenshot(page, `${prefix}-sort-${slug}-asc`);
    await clickSort(page, block, sortCol, itemSelector);
    await expect(page.locator(assertSelector).first()).toContainText(firstDesc, { timeout: 8000 });
    await screenshot(page, `${prefix}-sort-${slug}-desc`);
  }
}

/**
 * Same setup/click cycle as verifySortColumn, but for a column whose real values can be
 * non-monotonic in this environment (created_at, host clock not guaranteed monotonic between
 * near-simultaneous inserts) -- asserts only that toggling the direction actually changes the
 * first row (the sort control works), not which row ends up first.
 * @param {import('@playwright/test').Page} page
 * @param {Object} params same shape as verifySortColumn, minus firstAsc/firstDesc.
 * @param {string} params.block
 * @param {string} params.sortCol
 * @param {string} params.itemSelector
 * @param {string} params.assertSelector
 * @param {Object} [params.setup]
 * @param {string} params.prefix
 * @returns {Promise<void>}
 */
async function verifySortColumnChanges(page, { block, sortCol, itemSelector, assertSelector, setup, prefix }) {
  if (setup?.reset === 'all') {
    await resetDefaultSorts(page, block);
  } else if (setup?.reset === 'clearAll') {
    await clearFilter(page, block);
    await resetDefaultSorts(page, block);
  } else if (setup?.reset) {
    await clearFilter(page, block);
    await clickSort(page, block, setup.reset, itemSelector);
  }
  if (setup?.filter) {
    await fillText(page, block, setup.filter.field, setup.filter.value);
    await applyFilter(page, block);
  }

  const slug = sortCol.toLowerCase().replace(/ /g, '-');
  const descFirst = await page.locator(assertSelector).first().textContent();
  await screenshot(page, `${prefix}-sort-${slug}-desc`);
  await clickSort(page, block, sortCol, itemSelector); // DESC → NEUTRAL
  await clickSort(page, block, sortCol, itemSelector); // NEUTRAL → ASC
  const ascFirst = page.locator(assertSelector).first();
  await screenshot(page, `${prefix}-sort-${slug}-asc`);
  await expect(ascFirst).not.toHaveText(descFirst);
}

// ── date range filter verification ───────────────────────────────────────────

/**
 * Verifies created-at and updated-at date range filters for a given query block. Expects at
 * least `minCount` results for today's range and 0 for boundary dates. With `scopeFilter`, every
 * step first fills that text filter and today's range must yield exactly `minCount` results.
 * @param {import('@playwright/test').Page} page
 * @param {string} block blockSelector.
 * @param {string} prefix screenshot name prefix.
 * @param {number} minCount minimum expected result count for today's date range, exact when scoped.
 * @param {Object} [options]
 * @param {{field: string, value: string}} [options.scopeFilter] text filter limiting the results to the caller's own rows.
 * @returns {Promise<void>}
 */
async function verifyDateRangeFilters(page, block, prefix, minCount, { scopeFilter } = {}) {
  const today = new Date().toISOString().slice(0, 10);
  const scope = async () => {
    if (scopeFilter) await fillText(page, block, scopeFilter.field, scopeFilter.value);
  };
  const expectTodayCount = async () => {
    if (scopeFilter) await expect.poll(() => getTotalCount(page), { timeout: 8000 }).toBe(minCount);
    else expect(await getTotalCount(page)).toBeGreaterThanOrEqual(minCount);
  };

  await scope();
  await setDateRange(page, block, 0, today, today);
  await applyFilter(page, block);
  await expectTodayCount();
  await screenshot(page, `${prefix}-filter-created-range`);
  await clearFilter(page, block);

  await scope();
  await setDateRange(page, block, 2, today, today);
  await applyFilter(page, block);
  await expectTodayCount();
  await screenshot(page, `${prefix}-filter-updated-range`);
  await clearFilter(page, block);

  await scope();
  await setDateRange(page, block, 0, '2099-12-31', undefined);
  await applyFilter(page, block);
  expect(await getTotalCount(page)).toBe(0);
  await screenshot(page, `${prefix}-filter-created-future-start`);
  await clearFilter(page, block);

  await scope();
  await setDateRange(page, block, 0, undefined, '2000-01-01');
  await applyFilter(page, block);
  expect(await getTotalCount(page)).toBe(0);
  await screenshot(page, `${prefix}-filter-created-past-end`);
  await clearFilter(page, block);
}

// ── pagination verification ───────────────────────────────────────────────────

/**
 * Verifies 3-page navigation (next x2, first, last, prev) against a 20-per-page default with
 * `total` records. Assumes the caller has already applied a filter that yields exactly `total`
 * results and is on page 1.
 * @param {import('@playwright/test').Page} page
 * @param {string} prefix screenshot name prefix.
 * @param {number} total total record count.
 * @returns {Promise<void>}
 */
async function verifyPagination(page, prefix, total) {
  const last = total;

  await expect(page.locator('.pagination-count:visible'))
    .toContainText(`1\u201320 of ${total}`, { timeout: 8000 });
  await screenshot(page, `${prefix}-pagination-page1`);

  await goToNextPage(page);
  await expect(page.locator('.pagination-count:visible'))
    .toContainText(`21\u201340 of ${total}`, { timeout: 5000 });
  await screenshot(page, `${prefix}-pagination-page2`);

  await goToNextPage(page);
  await expect(page.locator('.pagination-count:visible'))
    .toContainText(`41\u2013${last} of ${total}`, { timeout: 5000 });
  await screenshot(page, `${prefix}-pagination-page3`);

  await goToFirstPage(page);
  await expect(page.locator('.pagination-count:visible'))
    .toContainText(`1\u201320 of ${total}`, { timeout: 5000 });

  await goToLastPage(page);
  await expect(page.locator('.pagination-count:visible'))
    .toContainText(`41\u2013${last} of ${total}`, { timeout: 5000 });
  await screenshot(page, `${prefix}-pagination-last`);

  await goToPrevPage(page);
  await expect(page.locator('.pagination-count:visible'))
    .toContainText(`21\u201340 of ${total}`, { timeout: 5000 });
  await screenshot(page, `${prefix}-pagination-prev`);
}

module.exports = {
  openQueryPanel,
  applyFilter, clearFilter, waitForVaadin,
  clickSort, resetDefaultSorts,
  fillText, fillNumber, fillRole, fillCategory, fillCity, fillAdKind, setDateRange,
  getRow,
  getTotalCount,
  goToNextPage, goToPrevPage, goToFirstPage, goToLastPage,
  verifyPagination, verifyDateRangeFilters, verifySortColumn, verifySortColumnChanges,
  assertSortStatusLine,
};
