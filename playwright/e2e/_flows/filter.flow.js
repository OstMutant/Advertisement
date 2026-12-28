/* ── Header ──────────────────────────────────────────────────────────────────
 * Description: Shared query-bar helpers for the filter/sort/pagination panels used by both the
 *   advertisement and user list views -- opening the panel, applying/clearing filters,
 *   waiting for Vaadin server round-trips, filling every filter field type (text, number, role
 *   by the test id of the combo, category, city,
 *   ad-kind, date range), sort-icon cycling, pagination navigation, and higher-level verification
 *   helpers that assert a full sort/date-range/pagination scenario end to end.
 * Usage: None -- a library only, required by spec files (see Input).
 * Uses: @playwright/test (expect), ../_helpers (screenshot, paginationCount).
 * Env: None.
 * Input: required by 01-marketplace-empty-flow.spec.js (setDateRange),
 *   03-marketplace-promotion-flow.spec.js (applyFilter, clickSort, goToNextPage, setDateRange),
 *   04-provider-profile-flow.spec.js (verifyDateRangeFilters, openQueryPanel, applyFilter, clearFilter,
 *   fillText, fillRole, goToNextPage, goToPrevPage, goToFirstPage, goToLastPage, assertSortStatusLine),
 *   05-marketplace-advertisement-flow.spec.js (waitForVaadin),
 *   06-seed-filter-sort-pagination.spec.js (the query-panel, filter-field, sort and pagination helpers), category.flow.js
 *   (applyFilter, clearFilter, waitForVaadin, queryStatusBar), timeline.flow.js (openQueryPanel, applyFilter,
 *   clearFilter, waitForVaadin, queryStatusBar, queryBlock, getRow), advertisement-filter.flow.js and
 *   user-management.flow.js (queryStatusBar).
 * Outputs: exports openQueryPanel, queryStatusBar, queryBlock, sortIconOf, applyFilter, clearFilter, waitForVaadin,
 *   clickSort, resetDefaultSorts, fillText, fillNumber, fillRole, fillCategory, fillCity,
 *   fillAdKind, setDateRange, getRow, goToNextPage, goToPrevPage, goToFirstPage,
 *   goToLastPage, verifyPagination, verifyDateRangeFilters, verifySortColumn, verifySortColumnOrder,
 *   assertSortStatusLine.
 * Returns: N/A
 * ──────────────────────────────────────────────────────────────────────────── */
const { expect } = require('@playwright/test');
const { screenshot, paginationCount } = require('../_helpers');

// ── panel helpers ─────────────────────────────────────────────────────────────

const STATUS_BAR_NAME = /Filters:|Фільтри:/;
const SORT_ICON_NAME = /^(No sorting|Ascending|Descending|Без сортування|За зростанням|За спаданням)$/;

/**
 * The status bar that toggles a query panel; a role query matches only the bar of the tab on screen.
 * @param {import('@playwright/test').Page | import('@playwright/test').Locator} scope
 * @returns {import('@playwright/test').Locator}
 */
function queryStatusBar(scope) {
  return scope.getByRole('button', { name: STATUS_BAR_NAME });
}

/**
 * A query panel by its test id.
 * @param {import('@playwright/test').Page} page
 * @param {string} block test id of the panel, e.g. 'user-query-block'.
 * @returns {import('@playwright/test').Locator}
 */
function queryBlock(page, block) {
  return page.getByTestId(block);
}

/**
 * Opens the query filter/sort panel by clicking the status bar on screen.
 * @param {import('@playwright/test').Page} page
 * @param {string} block test id of the panel expected to become visible.
 * @returns {Promise<void>}
 */
async function openQueryPanel(page, block) {
  await queryStatusBar(page).click();
  await queryBlock(page, block).waitFor({ state: 'visible', timeout: 5000 });
}

// ── action helpers ────────────────────────────────────────────────────────────

/**
 * Waits for Vaadin to finish the server round-trip triggered by a button click. setTimeout(0)
 * yields so Vaadin can enqueue its WebSocket message before isActive() is checked. No locator expresses "the request finished", so this polls the Flow clients, as Vaadin TestBench does.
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
 * Clicks the Apply button of the panel and waits for Vaadin to settle.
 * @param {import('@playwright/test').Page} page
 * @param {string} block
 * @returns {Promise<void>}
 */
async function applyFilter(page, block) {
  await queryBlock(page, block).getByRole('button', { name: /apply changes|застосувати зміни/i }).click();
  await waitForVaadin(page);
}

/**
 * Clicks the Clear button and waits for Vaadin to settle. Same scoping rationale as applyFilter.
 * @param {import('@playwright/test').Page} page
 * @param {string} block
 * @returns {Promise<void>}
 */
async function clearFilter(page, block) {
  await queryBlock(page, block).getByRole('button', { name: /clear changes|очистити зміни/i }).click();
  await waitForVaadin(page);
}

// ── row locator ───────────────────────────────────────────────────────────────

/**
 * Locates the filter row of a query panel by its label.
 * @param {import('@playwright/test').Page} page
 * @param {string} block
 * @param {string} labelText
 * @returns {import('@playwright/test').Locator}
 */
function getRow(page, block, labelText) {
  return queryBlock(page, block).getByRole('group', { name: labelText });
}

/**
 * The sort icon of a filter row.
 * @param {import('@playwright/test').Locator} row
 * @returns {import('@playwright/test').Locator}
 */
function sortIconOf(row) {
  return row.getByRole('button', { name: SORT_ICON_NAME });
}

// ── sort helpers ──────────────────────────────────────────────────────────────

/**
 * Clicks a column's sort icon and applies. Cycles NEUTRAL → ASC → DESC → NEUTRAL on each call.
 * After apply, waits for the first of resultItems to be visible (data refresh confirmation).
 * @param {import('@playwright/test').Page} page
 * @param {string} block
 * @param {string} labelText sort column label.
 * @param {import('@playwright/test').Locator} [resultItems] when set, its first match is waited on for visibility after apply.
 * @returns {Promise<void>}
 */
async function clickSort(page, block, labelText, resultItems) {
  await sortIconOf(getRow(page, block, labelText)).click();
  await applyFilter(page, block);
  if (resultItems) {
    await resultItems.first().waitFor({ state: 'visible', timeout: 8000 });
  }
}

/**
 * Resets both default sort columns (Updated At, Created At -- both DESC by default) to NEUTRAL.
 * Both blocks default to "Updated At DESC, Created At DESC"; clearFilter() resets to that default,
 * not to NEUTRAL, so this helper clicks each default sort icon once (DESC → NEUTRAL) and applies,
 * yielding a fully neutral sort state so individual sort tests can run in isolation.
 * @param {import('@playwright/test').Page} page
 * @param {string} block
 * @returns {Promise<void>}
 */
async function resetDefaultSorts(page, block) {
  await sortIconOf(getRow(page, block, 'Updated At')).click();
  await applyFilter(page, block);
  await sortIconOf(getRow(page, block, 'Created At')).click();
  await applyFilter(page, block);
}

/**
 * Asserts the visible query status bar's sort summary text equals the expected string.
 * @param {import('@playwright/test').Page} page
 * @param {string} expected exact text of the sort summary line.
 * @returns {Promise<void>}
 */
async function assertSortStatusLine(page, expected) {
  await expect(queryStatusBar(page).getByText(expected, { exact: true })).toBeVisible();
}

// ── field fill helpers ────────────────────────────────────────────────────────

/**
 * Fills a text filter field identified by its row label.
 * @param {import('@playwright/test').Page} page
 * @param {string} block
 * @param {string} labelText
 * @param {string} value
 * @returns {Promise<void>}
 */
async function fillText(page, block, labelText, value) {
  await getRow(page, block, labelText).getByRole('textbox').fill(value);
}

/**
 * Fills a min/max number range filter identified by its row label. Either bound may be omitted.
 * @param {import('@playwright/test').Page} page
 * @param {string} block
 * @param {string} labelText
 * @param {number} [minVal]
 * @param {number} [maxVal]
 * @returns {Promise<void>}
 */
async function fillNumber(page, block, labelText, minVal, maxVal) {
  const inputs = getRow(page, block, labelText).getByRole('textbox');
  if (minVal !== undefined) await inputs.nth(0).fill(String(minVal));
  if (maxVal !== undefined) await inputs.nth(1).fill(String(maxVal));
}

/**
 * Selects one role value from the multi-select combo in the block. Overlay item elements are
 * inside shadow DOM -- uses keyboard navigation instead of a locator click.
 * @param {import('@playwright/test').Page} page
 * @param {string} block
 * @param {string} role
 * @param {string} testId test id of the multi-select combo.
 * @returns {Promise<void>}
 */
async function fillRole(page, block, role, testId) {
  const combo = queryBlock(page, block).getByTestId(testId);
  await combo.getByRole('combobox').click();
  // A closed list is hidden, so only the open one matches the role.
  await expect(page.getByRole('listbox')).toBeVisible();
  await page.keyboard.type(role);
  // Same race as fillCategory -- wait for a matching item to actually render before selecting it.
  await page.getByRole('option', { name: role }).first()
    .waitFor({ state: 'visible', timeout: 5000 });
  await page.keyboard.press('ArrowDown');
  await page.keyboard.press('Enter');
  await combo.evaluate(el => { el.opened = false; });
  await expect(page.getByRole('listbox')).toBeHidden();
}

/**
 * Selects one category value from the multi-select combo. Scoped by data-testid and waits on the
 * combo's own `opened` property -- avoids colliding with the other multi-select combo on this block.
 * @param {import('@playwright/test').Page} page
 * @param {string} block
 * @param {string} categoryName
 * @returns {Promise<void>}
 */
async function fillCategory(page, block, categoryName) {
  const combo = queryBlock(page, block).getByTestId('advertisement-filter-categories');
  await combo.getByRole('combobox').click();
  await expect(combo).toHaveJSProperty('opened', true);
  await page.keyboard.type(categoryName);
  // Wait for a matching item to render after filtering, or ArrowDown/Enter can race an empty or stale overlay.
  await page.getByRole('option', { name: categoryName }).first()
    .waitFor({ state: 'visible', timeout: 5000 });
  await page.keyboard.press('ArrowDown');
  await page.keyboard.press('Enter');
  await combo.evaluate(el => { el.opened = false; });
  await expect(combo).toHaveJSProperty('opened', false);
}

/**
 * Selects one value from the single-select city combo in the advertisement query block.
 * @param {import('@playwright/test').Page} page
 * @param {string} block
 * @param {string} cityName
 * @returns {Promise<void>}
 */
async function fillCity(page, block, cityName) {
  const combo = queryBlock(page, block).getByTestId('advertisement-filter-city');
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
 * @param {string} block
 * @param {string} adKindName
 * @returns {Promise<void>}
 */
async function fillAdKind(page, block, adKindName) {
  const combo = queryBlock(page, block).getByTestId('advertisement-filter-ad-kind');
  await combo.getByRole('combobox').click();
  await expect(combo).toHaveJSProperty('opened', true);
  await page.keyboard.type(adKindName);
  // Same race as fillCategory -- wait for a matching item to actually render before selecting it.
  await page.getByRole('option', { name: adKindName }).first()
    .waitFor({ state: 'visible', timeout: 5000 });
  await page.keyboard.press('ArrowDown');
  await page.keyboard.press('Enter');
  await combo.evaluate(el => { el.opened = false; });
  await expect(combo).toHaveJSProperty('opened', false);
}

/**
 * Sets a date range using the Vaadin date-picker JS API.
 * @param {import('@playwright/test').Page} page
 * @param {string} block
 * @param {'created'|'updated'} row the date row of the block.
 * @param {string} [startDate] ISO date string.
 * @param {string} [endDate] ISO date string.
 * @returns {Promise<void>}
 */
async function setDateRange(page, block, row, startDate, endDate) {
  const pickerOf = side => queryBlock(page, block).getByTestId(`query-${row}-${side}`);
  const dispatch = (picker, date) => picker.evaluate((el, value) => {
    el.value = value;
    // eslint-disable-next-line playwright/missing-playwright-await -- DOM call inside page code
    el.dispatchEvent(new Event('change', { bubbles: true }));
    // eslint-disable-next-line playwright/missing-playwright-await -- DOM call inside page code
    el.dispatchEvent(new CustomEvent('value-changed', { bubbles: true, detail: { value } }));
  }, date);
  if (startDate) await dispatch(pickerOf('start'), startDate);
  if (endDate) await dispatch(pickerOf('end'), endDate);
}

// ── count helper ──────────────────────────────────────────────────────────────

/** Parses the total from the pagination count text, format "{from}-{to} of {total} records". */
async function getTotalCount(page) {
  const text = await paginationCount(page).textContent({ timeout: 5000 });
  const m = text.match(/of\s+(\d+)/);
  if (!m) throw new Error(`unrecognised pagination text: "${text}"`);
  return parseInt(m[1], 10);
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

/** Brings a query panel to the starting state of a sort check: the sort reset and the filter named by verifySortColumn's setup. */
async function applySortSetup(page, block, setup, items) {
  if (setup?.reset === 'all') {
    await resetDefaultSorts(page, block);
  } else if (setup?.reset === 'clearAll') {
    await clearFilter(page, block);
    await resetDefaultSorts(page, block);
  } else if (setup?.reset) {
    await clearFilter(page, block);
    await clickSort(page, block, setup.reset, items);
  }
  if (setup?.filter) {
    await fillText(page, block, setup.filter.field, setup.filter.value);
    await applyFilter(page, block);
  }
}

/**
 * Verifies ASC/DESC sort for one column including setup, assertions and screenshots.
 * @param {import('@playwright/test').Page} page
 * @param {Object} params
 * @param {string} params.block test id of the query panel.
 * @param {string} params.sortCol sort column label.
 * @param {import('@playwright/test').Locator} params.items result items, the first one waited on after each sort click.
 * @param {import('@playwright/test').Locator} params.values locator whose first match has its text asserted against firstAsc/firstDesc.
 * @param {Object} [params.setup] setup.reset:
 *   'all'        -> resetDefaultSorts only (clearFilter already done by caller)
 *   'clearAll'   -> clearFilter + resetDefaultSorts
 *   '<column>'   -> clearFilter + clickSort(column) to neutralise one default sort,
 *                   leaving the other default active at DESC (use with startDesc: true)
 *   setup.filter, when set, is applied via fillText + applyFilter before sort assertions.
 * @param {boolean} [params.startDesc=false] true when the column starts at DESC after setup
 *   (Created At / Updated At); asserts DESC first, then clicks -> ASC.
 * @param {string} params.firstAsc expected text of the first value when sorted ASC.
 * @param {string} params.firstDesc expected text of the first value when sorted DESC.
 * @param {string} params.prefix screenshot name prefix.
 * @returns {Promise<void>}
 */
async function verifySortColumn(page, {
  block, sortCol, items, values,
  setup,
  startDesc = false,
  firstAsc, firstDesc,
  prefix,
}) {
  await applySortSetup(page, block, setup, items);

  const slug = sortCol.toLowerCase().replace(/ /g, '-');
  if (startDesc) {
    await expect(values.first()).toContainText(firstDesc, { timeout: 8000 });
    await screenshot(page, `${prefix}-sorted-by-${slug}-descending`);
    // Sort cycle is NEUTRAL→ASC→DESC→NEUTRAL; from DESC two clicks reach ASC.
    await clickSort(page, block, sortCol, items); // DESC → NEUTRAL
    await clickSort(page, block, sortCol, items); // NEUTRAL → ASC
    await expect(values.first()).toContainText(firstAsc, { timeout: 8000 });
    await screenshot(page, `${prefix}-sorted-by-${slug}-ascending`);
  } else {
    await clickSort(page, block, sortCol, items);
    await expect(values.first()).toContainText(firstAsc, { timeout: 8000 });
    await screenshot(page, `${prefix}-sorted-by-${slug}-ascending`);
    await clickSort(page, block, sortCol, items);
    await expect(values.first()).toContainText(firstDesc, { timeout: 8000 });
    await screenshot(page, `${prefix}-sorted-by-${slug}-descending`);
  }
}

/**
 * Same setup as verifySortColumn for a column whose order the caller reads elsewhere: with the column descending the
 * first rows must equal expectedDesc, and after two sort clicks expectedAsc.
 * @param {import('@playwright/test').Page} page
 * @param {Object} params same shape as verifySortColumn, with the two expected lists instead of firstAsc/firstDesc.
 * @param {string} params.block
 * @param {string} params.sortCol
 * @param {import('@playwright/test').Locator} params.items
 * @param {import('@playwright/test').Locator} params.values
 * @param {Object} [params.setup]
 * @param {string[]} params.expectedDesc texts of the first values when sorted descending, in order.
 * @param {string[]} params.expectedAsc texts of the first values when sorted ascending, in order.
 * @param {string} params.prefix
 * @returns {Promise<void>}
 */
async function verifySortColumnOrder(page, { block, sortCol, items, values, setup, expectedDesc, expectedAsc, prefix }) {
  await applySortSetup(page, block, setup, items);

  const slug = sortCol.toLowerCase().replace(/ /g, '-');
  await assertFirstValues(values, expectedDesc);
  await screenshot(page, `${prefix}-sorted-by-${slug}-descending`);
  await clickSort(page, block, sortCol, items); // DESC → NEUTRAL
  await clickSort(page, block, sortCol, items); // NEUTRAL → ASC
  await assertFirstValues(values, expectedAsc);
  await screenshot(page, `${prefix}-sorted-by-${slug}-ascending`);
}

/** Asserts the first matches of the locator have exactly the expected texts, one by one. */
async function assertFirstValues(values, expected) {
  for (const [index, text] of expected.entries()) {
    await expect(values.nth(index)).toHaveText(text, { timeout: 8000 });
  }
}

// ── date range filter verification ───────────────────────────────────────────

/**
 * Verifies created-at and updated-at date range filters for a given query block. Expects at
 * least `minCount` results for the range from yesterday to tomorrow and 0 for boundary dates. With
 * `scopeFilter`, every step first fills that text filter and that range must yield exactly `minCount` results.
 * @param {import('@playwright/test').Page} page
 * @param {string} block test id of the query panel.
 * @param {string} prefix screenshot name prefix.
 * @param {number} minCount minimum expected result count for that range, exact when scoped.
 * @param {Object} [options]
 * @param {{field: string, value: string}} [options.scopeFilter] text filter limiting the results to the caller's own rows.
 * @returns {Promise<void>}
 */
async function verifyDateRangeFilters(page, block, prefix, minCount, { scopeFilter } = {}) {
  const dayFromNow = offset => new Date(Date.now() + offset * 24 * 60 * 60 * 1000).toISOString().slice(0, 10);
  // A day on each side keeps rows seeded around midnight inside the range.
  const from = dayFromNow(-1);
  const to = dayFromNow(1);
  const scope = async () => {
    if (scopeFilter) await fillText(page, block, scopeFilter.field, scopeFilter.value);
  };
  const expectRecentCount = async () => {
    if (scopeFilter) await expect.poll(() => getTotalCount(page), { timeout: 8000 }).toBe(minCount);
    else await expect.poll(() => getTotalCount(page), { timeout: 8000 }).toBeGreaterThanOrEqual(minCount);
  };

  await scope();
  await setDateRange(page, block, 'created', from, to);
  await applyFilter(page, block);
  await expectRecentCount();
  await screenshot(page, `${prefix}-filter-created-range`);
  await clearFilter(page, block);

  await scope();
  await setDateRange(page, block, 'updated', from, to);
  await applyFilter(page, block);
  await expectRecentCount();
  await screenshot(page, `${prefix}-filter-updated-range`);
  await clearFilter(page, block);

  await scope();
  await setDateRange(page, block, 'created', '2099-12-31', undefined);
  await applyFilter(page, block);
  await expect.poll(() => getTotalCount(page), { timeout: 8000 }).toBe(0);
  await screenshot(page, `${prefix}-filter-created-future-start`);
  await clearFilter(page, block);

  await scope();
  await setDateRange(page, block, 'created', undefined, '2000-01-01');
  await applyFilter(page, block);
  await expect.poll(() => getTotalCount(page), { timeout: 8000 }).toBe(0);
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

  await expect(paginationCount(page))
    .toContainText(`1\u201320 of ${total}`, { timeout: 8000 });
  await screenshot(page, `${prefix}-pagination-page-1`);

  await goToNextPage(page);
  await expect(paginationCount(page))
    .toContainText(`21\u201340 of ${total}`);
  await screenshot(page, `${prefix}-pagination-page-2`);

  await goToNextPage(page);
  await expect(paginationCount(page))
    .toContainText(`41\u2013${last} of ${total}`);

  await goToFirstPage(page);
  await expect(paginationCount(page))
    .toContainText(`1\u201320 of ${total}`);
  await screenshot(page, `${prefix}-pagination-back-on-page-1`);

  await goToLastPage(page);
  await expect(paginationCount(page))
    .toContainText(`41\u2013${last} of ${total}`);
  await screenshot(page, `${prefix}-pagination-last-page-3`);

  await goToPrevPage(page);
  await expect(paginationCount(page))
    .toContainText(`21\u201340 of ${total}`);
  await screenshot(page, `${prefix}-pagination-previous-page-2`);
}

module.exports = {
  openQueryPanel, queryStatusBar, queryBlock, sortIconOf,
  applyFilter, clearFilter, waitForVaadin,
  clickSort, resetDefaultSorts,
  fillText, fillNumber, fillRole, fillCategory, fillCity, fillAdKind, setDateRange,
  getRow,
  goToNextPage, goToPrevPage, goToFirstPage, goToLastPage,
  verifyPagination, verifyDateRangeFilters, verifySortColumn, verifySortColumnOrder,
  assertSortStatusLine,
};
