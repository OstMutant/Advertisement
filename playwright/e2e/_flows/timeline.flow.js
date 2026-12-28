/* ── Header ──────────────────────────────────────────────────────────────────
 * Description: Shared flow helpers for the Timeline tab -- opening the tab and its filter panel,
 *   asserting activity-feed rows (single-row presence, multi-row counts with title/actor/changes
 *   text checks, uniform entity-type/action across all visible rows), the actor-picker visibility
 *   toggle, and filling the entity-type/action-type/actor-picker filter controls (including chip
 *   removal and chip-count reads), and the length limit of the actor picker's search field;
 *   openTimelineOfActor opens the Timeline narrowed to one actor (and optionally one entity type) and waits for a matching row.
 * Usage: None -- a library only, required by spec files (see Input).
 * Uses: @playwright/test (expect), ./_helpers (screenshot, assertRightAligned), ./filter.flow (openQueryPanel, applyFilter, clearFilter, waitForVaadin).
 * Env: None.
 * Input: required by 03-marketplace-promotion-flow.spec.js, 05-marketplace-advertisement-flow.spec.js,
 *   06-seed-filter-sort-pagination.spec.js, 07-marketplace-delete-flow.spec.js, 08-accessibility.spec.js.
 * Outputs: exports timelineRows, openTimelineTab, openTimelineFilter, closeTimelineFilter,
 *   assertTimelineHasRows, assertAllRowsHaveType, assertAllRowsHaveAction, assertActorPickerVisible,
 *   fillEntityType, fillActionType, fillActorPicker, runVerifyActorSearchLengthLimitFlow, removeActorChip,
 *   actorChipCount, openTimelineOfActor, TIMELINE_BLOCK, feedChanges, feedChangesItem.
 * Returns: N/A
 * ──────────────────────────────────────────────────────────────────────────── */
const { screenshot, assertRightAligned } = require('../_helpers');
const { openQueryPanel, applyFilter, clearFilter, waitForVaadin, queryStatusBar, queryBlock, getRow } = require('./filter.flow');
const { expect } = require('@playwright/test');

const TIMELINE_BLOCK = 'timeline-query-block';

const actorSearchField = page => page.getByRole('textbox').and(page.getByPlaceholder(/actor|виконавець/i));

/**
 * Opens the Timeline tab and waits for the activity feed to render its first row.
 * @param {import('@playwright/test').Page} page
 * @returns {Promise<void>}
 */
async function openTimelineTab(page) {
  await page.getByRole('tab', { name: /timeline|таймлайн/i }).click();
  await feedList(page).waitFor({ timeout: 8000 });
  await timelineRows(page).first().waitFor({ timeout: 8000 });
}

/**
 * Opens the Timeline tab's own filter panel.
 * @param {import('@playwright/test').Page} page
 * @returns {Promise<void>}
 */
async function openTimelineFilter(page) {
  await openQueryPanel(page, TIMELINE_BLOCK);
}

/**
 * Closes the Timeline filter panel by clicking the visible query-status-bar.
 * @param {import('@playwright/test').Page} page
 * @returns {Promise<void>}
 */
async function closeTimelineFilter(page) {
  await queryStatusBar(page).click();
  await queryBlock(page, TIMELINE_BLOCK).waitFor({ state: 'hidden', timeout: 5000 });
}

/** Asserts at least one feed row matches the given action, entity type and editor text. */
async function assertFeedHasRow(page, expect, { action, entityType, editor, screenshotName } = {}) {
  await feedList(page).waitFor({ timeout: 8000 });
  const row = timelineRows(page, { action, entityType, text: editor });
  await expect(row.first()).toBeVisible({ timeout: 8000 });
  if (screenshotName) await screenshot(page, screenshotName);
}

/**
 * Asserts at least minCount feed rows match the given criteria (titleText/allFieldsText check the
 * row body; actorText also verifies the editor-badge/timestamp layout is right-aligned).
 * @param {import('@playwright/test').Page} page
 * @param {import('@playwright/test').Expect} expect
 * @param {object} [options]
 * @param {string} [options.action] action type the rows must have.
 * @param {string} [options.entityType] entity type the rows must have.
 * @param {number} [options.minCount=1] minimum number of matching rows.
 * @param {string|RegExp} [options.titleText] text a row's changes block must contain.
 * @param {string[]} [options.allFieldsText] texts that one row's changes block must all contain.
 * @param {string} [options.actorText] editor badge text of a row, which is also checked for right alignment next to the timestamp.
 * @param {string|RegExp} [options.changesText] text a row's changes block must contain.
 * @param {string} [options.screenshotName] when set, takes a screenshot after the assertions.
 * @returns {Promise<void>}
 */
async function assertTimelineHasRows(page, expect, { action, entityType, minCount = 1, titleText, allFieldsText, actorText, changesText, screenshotName } = {}) {
  await feedList(page).waitFor({ timeout: 8000 });
  const rows = timelineRows(page, { action, entityType });
  await expect(rows.first()).toBeVisible({ timeout: 8000 });
  const count = await rows.count();
  expect(count).toBeGreaterThanOrEqual(minCount);
  if (titleText) {
    await expect(
      rows.filter({ has: feedChanges(page).filter({ hasText: titleText }) }).first()
    ).toBeVisible();
  }
  if (allFieldsText) {
    const row = rows.filter({ has: feedChanges(page).filter({ hasText: allFieldsText[0] }) }).first();
    await expect(row).toBeVisible();
    const changes = feedChanges(row);
    for (const text of allFieldsText) {
      await expect(changes, `expected the full field dump to contain "${text}"`).toContainText(text);
    }
  }
  if (actorText) {
    const row = rows.filter({ has: feedEditor(page).filter({ hasText: actorText }) }).first();
    await expect(row).toBeVisible();
    // Badge and timestamp sit flush right as one group; 12px tolerance covers the row's 10px right padding.
    await assertRightAligned(expect, feedRightGroup(row), row, 12);
    const editorBox = await feedEditor(row).boundingBox();
    const timeBox = await feedTime(row).boundingBox();
    expect(editorBox.x, 'editor badge must sit to the left of the timestamp').toBeLessThan(timeBox.x);
    expect(timeBox.x - (editorBox.x + editorBox.width), 'editor and timestamp must be adjacent, not far apart').toBeLessThan(20);
  }
  if (changesText) {
    await expect(
      rows.filter({ has: feedChanges(page).filter({ hasText: changesText }) }).first()
    ).toBeVisible();
  }
  if (screenshotName) await screenshot(page, screenshotName);
}

/**
 * Asserts all visible feed rows have the given entity type.
 * @param {import('@playwright/test').Page} page
 * @param {import('@playwright/test').Expect} expect
 * @param {string} entityType
 * @param {string} [screenshotName] when set, takes a screenshot after the assertions.
 * @returns {Promise<void>}
 */
async function assertAllRowsHaveType(page, expect, entityType, screenshotName) {
  const rows = timelineRows(page);
  // Wait for the feed to show the filtered results — first row must already have the correct type
  await expect(feedType(rows.first(), entityType)).toBeVisible({ timeout: 8000 });
  const count = await rows.count();
  expect(count).toBeGreaterThan(0);
  for (let i = 0; i < count; i++) {
    await expect(feedType(rows.nth(i), entityType)).toBeVisible({ timeout: 3000 });
  }
  if (screenshotName) await screenshot(page, screenshotName);
}

/**
 * Asserts all visible feed rows have the given action.
 * @param {import('@playwright/test').Page} page
 * @param {import('@playwright/test').Expect} expect
 * @param {string} action created, updated, restored or deleted.
 * @param {string} [screenshotName] when set, takes a screenshot after the assertions.
 * @returns {Promise<void>}
 */
async function assertAllRowsHaveAction(page, expect, action, screenshotName) {
  const rows = timelineRows(page);
  // Wait for filter to take effect — first row must have the correct action class
  await expect(feedAction(rows.first(), action)).toBeVisible({ timeout: 8000 });
  const count = await rows.count();
  expect(count).toBeGreaterThan(0);
  for (let i = 0; i < count; i++) {
    await expect(feedAction(rows.nth(i), action)).toBeVisible({ timeout: 3000 });
  }
  if (screenshotName) await screenshot(page, screenshotName);
}

/**
 * Asserts the actor-picker row's visibility in the filter panel. Requires the filter panel to
 * already be open (call openTimelineFilter first).
 * @param {import('@playwright/test').Page} page
 * @param {import('@playwright/test').Expect} expect
 * @param {boolean} visible whether the row is expected to be shown or hidden.
 * @returns {Promise<void>}
 */
async function assertActorPickerVisible(page, expect, visible) {
  const actorRow = getRow(page, TIMELINE_BLOCK, /actor|виконавець/i);
  if (visible) {
    await expect(actorRow).toBeVisible();
  } else {
    await expect(actorRow).toBeHidden();
  }
}

/** Selects one value from a multi-select combo of the Timeline filter, found by its test id. */
async function pickTimelineComboValue(page, testId, value) {
  const combo = queryBlock(page, TIMELINE_BLOCK).getByTestId(testId);
  await combo.getByRole('combobox').click();
  await expect(page.getByRole('listbox')).toBeVisible({ timeout: 8000 });
  // Do NOT type to filter — typing empties the Vaadin overlay. Click the item by text directly.
  await page.getByRole('option', { name: value }).first().waitFor({ timeout: 5000 });
  await page.getByRole('option', { name: value }).first().click();
  await page.keyboard.press('Escape');
  await expect(page.getByRole('listbox')).toBeHidden();
}

/**
 * Selects one value from the Timeline filter's entity-type multi-select combo.
 * @param {import('@playwright/test').Page} page
 * @param {string} value option label to select.
 * @returns {Promise<void>}
 */
async function fillEntityType(page, value) {
  await pickTimelineComboValue(page, 'timeline-filter-entity-type', value);
}

/**
 * Selects one value from the Timeline filter's action-type multi-select combo.
 * @param {import('@playwright/test').Page} page
 * @param {string} value option label to select.
 * @returns {Promise<void>}
 */
async function fillActionType(page, value) {
  await pickTimelineComboValue(page, 'timeline-filter-action-type', value);
}

/** Types text into the open actor picker dialog's search field and waits for the filtered grid. */
async function searchActorPicker(page, text) {
  await actorSearchField(page).fill(text);
  await page.getByRole('button', { name: /^(search|пошук)$/i }).click();
  await waitForVaadin(page);
}

/**
 * Opens the actor picker dialog and selects the given user by name, either by scrolling the
 * virtualized grid to find the row (default) or via the dialog's own server-side search field.
 * `narrowTo` first searches that text and then scrolls the narrowed grid to the row.
 * @param {import('@playwright/test').Page} page
 * @param {string} userName exact name of the user to select.
 * @param {object} [options]
 * @param {boolean} [options.useSearch=false] find the row through the dialog's search field instead of scrolling.
 * @param {string} [options.narrowTo] text to search first, before the row is scrolled to.
 * @returns {Promise<void>}
 */
async function fillActorPicker(page, userName, { useSearch = false, narrowTo } = {}) {
  await page.getByRole('button', { name: /search user|знайти користувача/i }).click();
  await expect(actorSearchField(page)).toBeVisible();
  const cell =page.getByRole('gridcell', { name: new RegExp(`^${userName}$`) });

  if (narrowTo) await searchActorPicker(page, narrowTo);

  if (useSearch) {
    // Narrow the picker grid with its search field so the target row renders without scrolling; found globally because Vaadin renders dialog content outside the overlay's subtree.
    await searchActorPicker(page, userName);
  } else {
    // The grid virtualizes rows, so scroll its virtual scroller until the target row appears; found globally for the same dialog-subtree reason.
    const grid = page.getByTestId('user-picker-grid');
    for (let index = 10; index <= 200 && (await cell.count()) === 0; index += 10) {
      await grid.evaluate((el, idx) => {
        el.scrollToIndex(idx);
        return new Promise(resolve => requestAnimationFrame(() => requestAnimationFrame(resolve)));
      }, index);
    }
  }

  await cell.first().waitFor({ timeout: 8000 });
  await cell.first().scrollIntoViewIfNeeded();
  await cell.first().click();
  await expect(actorSearchField(page)).toBeHidden();
}

/**
 * Opens the actor picker dialog, fills its search field with 300 characters, checks the field keeps only the 255 a name filter allows, then closes the dialog.
 * @param {import('@playwright/test').Page} page
 * @param {import('@playwright/test').Expect} expect
 * @returns {Promise<void>}
 */
async function runVerifyActorSearchLengthLimitFlow(page, expect) {
  await page.getByRole('button', { name: /search user|знайти користувача/i }).click();
  await expect(actorSearchField(page)).toBeVisible();
  const searchField = actorSearchField(page);
  await searchField.fill('a'.repeat(300));
  await expect(searchField).toHaveValue('a'.repeat(255));
  await screenshot(page, 'actor-search-field-keeps-255-characters', searchField);
  // The first Escape clears the field (its clear button is on), the second closes the dialog.
  await page.keyboard.press('Escape');
  await expect(searchField).toHaveValue('');
  await page.keyboard.press('Escape');
  await expect(searchField).toBeHidden();
}

/**
 * Removes one selected-actor chip by user name and waits for the server round-trip to settle.
 * @param {import('@playwright/test').Page} page
 * @param {string} userName name shown on the chip to remove.
 * @returns {Promise<void>}
 */
async function removeActorChip(page, userName) {
  const chip = page.getByTestId('user-picker-chip').filter({ hasText: userName });
  await chip.getByRole('button', { name: /^(remove|видалити)$/i }).click();
  // Removal is a server round-trip, so the chip count is read only after it settles.
  await waitForVaadin(page);
}

/**
 * Returns the current count of selected-actor chips.
 * @param {import('@playwright/test').Page} page
 * @returns {Promise<number>}
 */
function actorChipCount(page) {
  return page.getByTestId('user-picker-chip').count();
}

/**
 * Opens the Timeline tab narrowed to one actor and to one entity type (default 'ADVERTISEMENT'; null skips it), then waits for a row with the given title.
 * @param {import('@playwright/test').Page} page
 * @param {import('@playwright/test').Expect} expect
 * @param {string} actorName exact name of the actor to filter by.
 * @param {string} title text a visible feed row must contain.
 * @param {object} [options]
 * @param {string|null} [options.entityType='ADVERTISEMENT'] entity type to filter by; null skips the entity-type filter.
 * @returns {Promise<void>}
 */
async function openTimelineOfActor(page, expect, actorName, title, { entityType = 'ADVERTISEMENT' } = {}) {
  await openTimelineTab(page);
  await openTimelineFilter(page);
  await fillActorPicker(page, actorName, { useSearch: true });
  if (entityType) await fillEntityType(page, entityType);
  await applyFilter(page, TIMELINE_BLOCK);
  await closeTimelineFilter(page);
  await expect(timelineRows(page, { text: title }).first()).toBeVisible({ timeout: 8000 });
}

/**
 * The list of the Timeline tab, found by its accessible name.
 * Globals: none.
 * Arguments: see the @param lines below.
 * Outputs: none; builds a locator without querying the page.
 * Returns: the Locator of the feed list.
 * @param {import('@playwright/test').Page} page
 * @returns {import('@playwright/test').Locator}
 */
function feedList(page) {
  return page.getByRole('list', { name: /^(Timeline|Таймлайн)$/ });
}

/**
 * The changed-fields block of the feed rows, inside the given scope.
 * Globals: none.
 * Arguments: see the @param lines below.
 * Outputs: none; builds a locator without querying the page.
 * Returns: the Locator of the change blocks inside the scope.
 * @param {import('@playwright/test').Page | import('@playwright/test').Locator} scope
 * @returns {import('@playwright/test').Locator}
 */
function feedChanges(scope) {
  return scope.getByTestId('activity-feed-changes');
}

/**
 * The changed fields of the feed rows, unchanged ones included, inside the given scope.
 * Globals: none.
 * Arguments: see the @param lines below.
 * Outputs: none; builds a locator without querying the page.
 * Returns: the Locator of the changed fields inside the scope.
 * @param {import('@playwright/test').Page | import('@playwright/test').Locator} scope
 * @returns {import('@playwright/test').Locator}
 */
function feedChangesItem(scope) {
  return scope.getByTestId(/^activity-feed-changes-item/);
}

/**
 * The editor badges of the feed rows, inside the given scope.
 * Globals: none.
 * Arguments: see the @param lines below.
 * Outputs: none; builds a locator without querying the page.
 * Returns: the Locator of the editor badges inside the scope.
 * @param {import('@playwright/test').Page | import('@playwright/test').Locator} scope
 * @returns {import('@playwright/test').Locator}
 */
function feedEditor(scope) {
  return scope.getByTestId('activity-feed-editor');
}

/**
 * The time labels of the feed rows, inside the given scope.
 * Globals: none.
 * Arguments: see the @param lines below.
 * Outputs: none; builds a locator without querying the page.
 * Returns: the Locator of the time labels inside the scope.
 * @param {import('@playwright/test').Page | import('@playwright/test').Locator} scope
 * @returns {import('@playwright/test').Locator}
 */
function feedTime(scope) {
  return scope.getByTestId('activity-feed-time');
}

/**
 * The group that holds the editor badge and the time of a feed row, inside the given scope.
 * Globals: none.
 * Arguments: see the @param lines below.
 * Outputs: none; builds a locator without querying the page.
 * Returns: the Locator of the right groups inside the scope.
 * @param {import('@playwright/test').Page | import('@playwright/test').Locator} scope
 * @returns {import('@playwright/test').Locator}
 */
function feedRightGroup(scope) {
  return scope.getByTestId('activity-feed-right-group');
}

/**
 * The action labels of the given type (created, updated, restored or deleted), inside the given scope.
 * Globals: none.
 * Arguments: see the @param lines below.
 * Outputs: none; builds a locator without querying the page.
 * Returns: the Locator of the action labels of that type inside the scope.
 * @param {import('@playwright/test').Page | import('@playwright/test').Locator} scope
 * @param {'created'|'updated'|'restored'|'deleted'} type
 * @returns {import('@playwright/test').Locator}
 */
function feedAction(scope, type) {
  return scope.getByTestId(`activity-feed-action-${type}`);
}

/**
 * The entity-type labels of the given type (underscores as hyphens), inside the given scope.
 * Globals: none.
 * Arguments: see the @param lines below.
 * Outputs: none; builds a locator without querying the page.
 * Returns: the Locator of the entity-type labels of that type inside the scope.
 * @param {import('@playwright/test').Page | import('@playwright/test').Locator} scope
 * @param {string} entityType e.g. 'advertisement', 'taxon', 'user'.
 * @returns {import('@playwright/test').Locator}
 */
function feedType(scope, entityType) {
  return scope.getByTestId(`activity-feed-type-${entityType.replace(/_/g, '-')}`);
}

/**
 * The rows of the Timeline feed, narrowed by action, entity type and text when they are given.
 * Globals: none.
 * Arguments: see the @param lines below.
 * Outputs: none; builds a locator without querying the page.
 * Returns: the Locator of the feed rows that match.
 * @param {import('@playwright/test').Page} page
 * @param {{action?: string, entityType?: string, text?: string|RegExp}} [filters]
 * @param {string} [filters.action] keeps only rows with this action type.
 * @param {string} [filters.entityType] keeps only rows of this entity type.
 * @param {string|RegExp} [filters.text] keeps only rows containing this text.
 * @returns {import('@playwright/test').Locator}
 */
function timelineRows(page, { action, entityType, text } = {}) {
  let rows = feedList(page).getByRole('listitem');
  if (action)     rows = rows.filter({ has: feedAction(page, action) });
  if (entityType) rows = rows.filter({ has: feedType(page, entityType) });
  if (text)       rows = rows.filter({ hasText: text });
  return rows;
}

module.exports = {
  timelineRows,
  feedChanges,
  feedChangesItem,
  openTimelineTab,
  openTimelineFilter,
  closeTimelineFilter,
  assertTimelineHasRows,
  assertAllRowsHaveType,
  assertAllRowsHaveAction,
  assertActorPickerVisible,
  fillEntityType,
  fillActionType,
  fillActorPicker,
  runVerifyActorSearchLengthLimitFlow,
  removeActorChip,
  actorChipCount,
  openTimelineOfActor,
  TIMELINE_BLOCK,
};
