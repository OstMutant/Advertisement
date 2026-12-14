/* ── Header ──────────────────────────────────────────────────────────────────
 * Description: Shared flow helpers for the Timeline tab -- opening the tab and its filter panel,
 *   asserting activity-feed rows (single-row presence, multi-row counts with title/actor/changes
 *   text checks, uniform entity-type/action across all visible rows), the actor-picker visibility
 *   toggle, and filling the entity-type/action-type/actor-picker filter controls (including chip
 *   removal and chip-count reads), and the length limit of the actor picker's search field;
 *   openTimelineOfActor opens the Timeline narrowed to one actor (and optionally one entity type) and waits for a matching row.
 * Usage: None -- a library only, required by spec files (see Input).
 * Uses: ./_helpers (screenshot, assertRightAligned), ./filter.flow (openQueryPanel, applyFilter, clearFilter, waitForVaadin).
 * Env: None.
 * Input: required by 03-marketplace-promotion-flow.spec.js, 05-marketplace-advertisement-flow.spec.js,
 *   06-seed-filter-sort-pagination.spec.js, 07-marketplace-delete-flow.spec.js.
 * Outputs: exports timelineRows, openTimelineTab, openTimelineFilter, closeTimelineFilter, assertFeedHasRow,
 *   assertTimelineHasRows, assertAllRowsHaveType, assertAllRowsHaveAction, assertActorPickerVisible,
 *   fillEntityType, fillActionType, fillActorPicker, runVerifyActorSearchLengthLimitFlow, removeActorChip,
 *   actorChipCount, openTimelineOfActor, TIMELINE_BLOCK, feedList, feedChanges, feedChangesItem, feedEditor,
 *   feedTime, feedRightGroup, feedAction, feedType.
 * Returns: N/A
 * ──────────────────────────────────────────────────────────────────────────── */
const { screenshot, assertRightAligned } = require('../_helpers');
const { openQueryPanel, applyFilter, clearFilter, waitForVaadin } = require('./filter.flow');

const TIMELINE_BLOCK = '.timeline-query-block';

/**
 * Opens the Timeline tab and waits for the activity feed to render its first row.
 * Arguments: page.
 * Outputs: none (waits only).
 * Returns: Promise<void>.
 */
async function openTimelineTab(page) {
  await page.getByRole('tab', { name: /timeline|таймлайн/i }).click();
  await feedList(page).waitFor({ timeout: 8000 });
  await timelineRows(page).first().waitFor({ timeout: 8000 });
}

/**
 * Opens the Timeline tab's own filter panel.
 * Arguments: page.
 * Outputs: none.
 * Returns: Promise<void>.
 */
async function openTimelineFilter(page) {
  await openQueryPanel(page, TIMELINE_BLOCK);
}

/**
 * Closes the Timeline filter panel by clicking the visible query-status-bar.
 * Arguments: page.
 * Outputs: none.
 * Returns: Promise<void>.
 */
async function closeTimelineFilter(page) {
  await page.locator('.query-status-bar:visible').click();
  await page.locator(TIMELINE_BLOCK).waitFor({ state: 'hidden', timeout: 5000 });
}

/**
 * Asserts at least one feed row matches the given criteria (action/entityType/editor text).
 * Arguments: page, expect, { action, entityType, editor, screenshotName }.
 * Outputs: optional screenshot if screenshotName is given.
 * Returns: Promise<void>.
 */
async function assertFeedHasRow(page, expect, { action, entityType, editor, screenshotName } = {}) {
  await feedList(page).waitFor({ timeout: 8000 });
  const row = timelineRows(page, { action, entityType, text: editor });
  await expect(row.first()).toBeVisible({ timeout: 8000 });
  if (screenshotName) await screenshot(page, screenshotName);
}

/**
 * Asserts at least minCount feed rows match the given criteria (titleText/allFieldsText check the
 * row body; actorText also verifies the editor-badge/timestamp layout is right-aligned).
 * Arguments: page, expect, { action, entityType, minCount, titleText, allFieldsText, actorText,
 *   changesText, screenshotName }.
 * Outputs: optional screenshot if screenshotName is given.
 * Returns: Promise<void>.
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
    ).toBeVisible({ timeout: 5000 });
  }
  if (allFieldsText) {
    const row = rows.filter({ has: feedChanges(page).filter({ hasText: allFieldsText[0] }) }).first();
    await expect(row).toBeVisible({ timeout: 5000 });
    const changes = feedChanges(row);
    for (const text of allFieldsText) {
      await expect(changes, `expected the full field dump to contain "${text}"`).toContainText(text);
    }
  }
  if (actorText) {
    const row = rows.filter({ has: feedEditor(page).filter({ hasText: actorText }) }).first();
    await expect(row).toBeVisible({ timeout: 5000 });
    // Editor badge + timestamp are wrapped together and pushed flush right as one group.
    // 12px tolerance covers .activity-feed-row's own 10px right padding.
    await assertRightAligned(expect, feedRightGroup(row), row, 12);
    const editorBox = await feedEditor(row).boundingBox();
    const timeBox = await feedTime(row).boundingBox();
    expect(editorBox.x, 'editor badge must sit to the left of the timestamp').toBeLessThan(timeBox.x);
    expect(timeBox.x - (editorBox.x + editorBox.width), 'editor and timestamp must be adjacent, not far apart').toBeLessThan(20);
  }
  if (changesText) {
    await expect(
      rows.filter({ has: feedChanges(page).filter({ hasText: changesText }) }).first()
    ).toBeVisible({ timeout: 5000 });
  }
  if (screenshotName) await screenshot(page, screenshotName);
}

/**
 * Asserts all visible feed rows have the given entity type.
 * Arguments: page, expect, entityType, screenshotName.
 * Outputs: optional screenshot if screenshotName is given.
 * Returns: Promise<void>.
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
 * Arguments: page, expect, action, screenshotName.
 * Outputs: optional screenshot if screenshotName is given.
 * Returns: Promise<void>.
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
 * Arguments: page, expect, visible.
 * Outputs: none.
 * Returns: Promise<void>.
 */
async function assertActorPickerVisible(page, expect, visible) {
  const actorRow = page.locator(`${TIMELINE_BLOCK} .query-inline-row`)
    .filter({ has: page.locator('.query-inline-label-sort', { hasText: /actor|виконавець/i }) });
  if (visible) {
    await expect(actorRow).toBeVisible({ timeout: 5000 });
  } else {
    await expect(actorRow).not.toBeVisible({ timeout: 5000 });
  }
}

/**
 * Selects one value from the Timeline filter's entity-type multi-select combo.
 * Arguments: page, value.
 * Outputs: none.
 * Returns: Promise<void>.
 */
async function fillEntityType(page, value) {
  const combo = page.locator(`${TIMELINE_BLOCK} vaadin-multi-select-combo-box`).nth(0);
  await combo.getByRole('combobox').click();
  const overlay = page.locator('vaadin-multi-select-combo-box-overlay[opened]');
  await overlay.waitFor({ state: 'visible', timeout: 8000 });
  // Do NOT type to filter — typing empties the Vaadin overlay. Click the item by text directly.
  await page.getByRole('option', { name: value }).first().waitFor({ timeout: 5000 });
  await page.getByRole('option', { name: value }).first().click();
  await page.keyboard.press('Escape');
  await overlay.waitFor({ state: 'hidden', timeout: 5000 });
}

/**
 * Selects one value from the Timeline filter's action-type multi-select combo.
 * Arguments: page, value.
 * Outputs: none.
 * Returns: Promise<void>.
 */
async function fillActionType(page, value) {
  const combo = page.locator(`${TIMELINE_BLOCK} vaadin-multi-select-combo-box`).nth(1);
  await combo.getByRole('combobox').click();
  const overlay = page.locator('vaadin-multi-select-combo-box-overlay[opened]');
  await overlay.waitFor({ state: 'visible', timeout: 8000 });
  await page.getByRole('option', { name: value }).first().waitFor({ timeout: 5000 });
  await page.getByRole('option', { name: value }).first().click();
  await page.keyboard.press('Escape');
  await overlay.waitFor({ state: 'hidden', timeout: 5000 });
}

/**
 * Types text into the open actor picker dialog's search field and waits for the filtered grid.
 * Arguments: page, text.
 * Outputs: none.
 * Returns: Promise<void>.
 */
async function searchActorPicker(page, text) {
  await page.getByPlaceholder(/actor|виконавець/i).locator('input').fill(text);
  await page.getByRole('button', { name: /^(search|пошук)$/i }).click();
  await waitForVaadin(page);
}

/**
 * Opens the actor picker dialog and selects the given user by name, either by scrolling the
 * virtualized grid to find the row (default) or via the dialog's own server-side search field.
 * `narrowTo` first searches that text and then scrolls the narrowed grid to the row.
 * Arguments: page, userName, { useSearch, narrowTo }.
 * Outputs: none.
 * Returns: Promise<void>.
 */
async function fillActorPicker(page, userName, { useSearch = false, narrowTo } = {}) {
  await page.getByRole('button', { name: /search user|знайти користувача/i }).click();
  const dialog = page.locator('vaadin-dialog-overlay[opened]');
  await dialog.waitFor({ state: 'visible', timeout: 5000 });
  const cell = page.getByRole('gridcell', { name: new RegExp(`^${userName}$`) });

  if (narrowTo) await searchActorPicker(page, narrowTo);

  if (useSearch) {
    // Server-side filter via the dialog's own search field narrows the grid to a handful of
    // rows, all rendered without scrolling — needed when the target name isn't guaranteed to be
    // alone in the virtualized grid (e.g. two boundary-test users sharing an identical 100-char
    // name), where a row that's only partially scrolled into view can still report as "visible"
    // to Playwright's actionability check while clipped by the grid's own overflow, silently
    // missing the click. Selected globally rather than scoped through `dialog` — same reasoning
    // as the grid below: Vaadin renders dialog content outside the overlay element's own subtree,
    // so a `dialog.locator(...)`-scoped search times out even though the field is on screen.
    // Only one `vaadin-text-field` exists on screen while the picker dialog is open (the rest of
    // the query panel behind it uses combo-boxes/date fields, not a plain text field).
    // The search is a server-side filter round-trip, so the helper waits for the re-render before the lookup below.
    await searchActorPicker(page, userName);
  } else {
    // The grid virtualizes rows and lazy-loads beyond its first data-provider page (Vaadin's
    // default page size is 50) — a target further down the name-sorted list won't be in the DOM
    // yet. Scroll the grid's virtual scroller in increasing steps until the row appears or a
    // reasonable number of attempts is exhausted. Each scroll step waits on the grid's own
    // rendering completion (a frame + microtask flush) rather than a fixed timer.
    // Only one grid exists on screen while the picker dialog is open — select it directly rather
    // than scoping through `vaadin-dialog-overlay[opened]`: the grid is not a CSS descendant of
    // the overlay element itself (Vaadin renders dialog content outside that direct subtree),
    // confirmed by a scoped-vs-global locator count check.
    const grid = page.locator('vaadin-grid');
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
  await dialog.waitFor({ state: 'hidden', timeout: 5000 });
}

/**
 * Opens the actor picker dialog, fills its search field with 300 characters, checks the field keeps only the 255 a name filter allows, then closes the dialog.
 * Arguments: page, expect.
 * Outputs: none.
 * Returns: Promise<void>.
 */
async function runVerifyActorSearchLengthLimitFlow(page, expect) {
  await page.getByRole('button', { name: /search user|знайти користувача/i }).click();
  const dialog = page.locator('vaadin-dialog-overlay[opened]');
  await dialog.waitFor({ state: 'visible', timeout: 5000 });
  const searchField = page.getByPlaceholder(/actor|виконавець/i).locator('input');
  await searchField.fill('a'.repeat(300));
  await expect(searchField).toHaveValue('a'.repeat(255));
  // The first Escape clears the field (its clear button is on), the second closes the dialog.
  await page.keyboard.press('Escape');
  await expect(searchField).toHaveValue('');
  await page.keyboard.press('Escape');
  await dialog.waitFor({ state: 'hidden', timeout: 5000 });
}

/**
 * Removes one selected-actor chip by user name and waits for the server round-trip to settle.
 * Arguments: page, userName.
 * Outputs: none.
 * Returns: Promise<void>.
 */
async function removeActorChip(page, userName) {
  const chip = page.locator('.user-picker-chip').filter({ hasText: userName });
  await chip.getByRole('button', { name: /^(remove|видалити)$/i }).click();
  // Removal is a server round-trip (CustomField.setModelValue -> re-render), same as any other
  // Vaadin button click -- without this the immediately-following chip-count read can observe
  // stale DOM, unlike fillActorPicker's selection which already waits on the dialog closing.
  await waitForVaadin(page);
}

/**
 * Returns the current count of selected-actor chips.
 * Arguments: page.
 * Outputs: none.
 * Returns: Promise<number>.
 */
function actorChipCount(page) {
  return page.locator('.user-picker-chip').count();
}

/**
 * Opens the Timeline tab narrowed to one actor and to one entity type (default 'ADVERTISEMENT'; null skips it), then waits for a row with the given title.
 * Arguments: page, expect, actorName, title, { entityType }.
 * Outputs: none.
 * Returns: Promise<void>.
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
 * The entity-type labels of the given type (lower case, underscores as hyphens), inside the given scope.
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
  feedList,
  feedChanges,
  feedChangesItem,
  feedEditor,
  feedTime,
  feedRightGroup,
  feedAction,
  feedType,
  openTimelineTab,
  openTimelineFilter,
  closeTimelineFilter,
  assertFeedHasRow,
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
