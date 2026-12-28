/* ── Header ──────────────────────────────────────────────────────────────────
 * Description: Generic helpers for the shared EntityActivityOverlay (open/close/restore) --
 *   domain-agnostic, driven by a caller-supplied open-button selector and breadcrumb "via" mode.
 * Usage: None -- a library only, required by spec files (see Input).
 * Uses: @playwright/test (expect), ../_helpers (visibleOverlay).
 * Env: None.
 * Input: required directly by 02-marketplace-authentication-flow.spec.js, 03-marketplace-promotion-flow.spec.js,
 *   04-provider-profile-flow.spec.js, 05-marketplace-advertisement-flow.spec.js, and
 *   06-seed-filter-sort-pagination.spec.js, and
 *   indirectly by every other spec that goes through ./audit.flow, ./advertisement.flow,
 *   ./settings.flow, or ./user-management.flow, which each require this file internally.
 * Outputs: exports openEntityActivity, closeEntityActivity, closeOpenEntityActivity,
 *   restoreFromEntityActivity, and the locators activityListIn,
 *   activityRow, activityMeta, activityVersion, activityUser, activityTime, activityCurrentBadge, activityChanges, activityAction,
 *   activityChangesItem, activityChangesItemUnchanged, activityValueToggle, activityOverlay, activityRestoreButton.
 * Returns: N/A
 * ──────────────────────────────────────────────────────────────────────────── */
const { expect } = require('@playwright/test');
const { visibleOverlay, breadcrumbBack, closeButton } = require('../_helpers');

const ACTIVITY_BUTTON_NAME = /^(Activity|Активність)$/;

/**
 * Opens the shared nested history overlay (EntityActivityOverlay) with the Activity button of the
 * overlay on screen -- every domain names that button the same. Returns the history list
 * locator scoped inside the nested overlay -- always the same DOM location regardless of domain,
 * since the overlay is a single global singleton, not nested inside the domain's own overlay.
 * Globals: none.
 * Arguments: see the @param lines below.
 * Outputs: none; clicks the open button and waits for the overlay to become visible.
 * Returns: the Locator of the entity-activity list inside the overlay.
 * @param {import('@playwright/test').Page} page
 * @returns {Promise<import('@playwright/test').Locator>} the history list locator.
 */
async function openEntityActivity(page) {
  await visibleOverlay(page).getByRole('button', { name: ACTIVITY_BUTTON_NAME }).click();
  await activityOverlay(page).waitFor({ timeout: 8000 });
  return activityListIn(page);
}

/**
 * Closes the nested history overlay. `via: 'parent'` (default) and `via: 'x'` both go back to the
 * immediate opener (the still-open form underneath, never actually closed -- see
 * .claude/nav/adr-index.md). `via: 'outer'` clicks the first step in the breadcrumb
 * chain -- always the domain's list link, regardless of how many steps precede the immediate
 * parent -- and exits all the way out. Idempotent -- a no-op if the overlay is already closed, so
 * callers don't need to track whether an earlier step already closed it.
 * Globals: none.
 * Arguments: see the @param lines below.
 * Outputs: none; clicks the selected close control and waits for the overlay (and, for 'outer', the base overlay) to hide.
 * Returns: resolves when the overlay is closed or was already closed; throws on a timeout.
 * @param {import('@playwright/test').Page} page
 * @param {'parent'|'x'|'outer'} [via='parent']
 * @returns {Promise<void>}
 */
async function closeEntityActivity(page, via = 'parent') {
  const overlay = activityOverlay(page);
  if (!(await overlay.isVisible().catch(() => false))) return;
  const control = {
    x: closeButton(overlay),
    parent: breadcrumbBack(overlay).last(),
    outer: breadcrumbBack(overlay).first(),
  }[via];
  await control.click();
  await overlay.waitFor({ state: 'hidden', timeout: 8000 });
  if (via === 'outer') {
    await visibleOverlay(page).waitFor({ state: 'hidden', timeout: 8000 });
  }
}

/**
 * Closes the history overlay for a step that is about closing it: fails when the overlay is not open, then closes it.
 * Globals: none.
 * Arguments: see the @param lines below.
 * Outputs: none; clicks the selected close control and waits for the overlay to hide.
 * Returns: resolves when the overlay is closed; throws when it was not open or on a timeout.
 * @param {import('@playwright/test').Page} page
 * @param {'parent'|'x'|'outer'} [via='parent']
 * @returns {Promise<void>}
 */
async function closeOpenEntityActivity(page, via = 'parent') {
  await expect(activityOverlay(page)).toBeVisible();
  await closeEntityActivity(page, via);
}

/**
 * Clicks the nth (default first) restore button inside the open history overlay. Restoring only
 * stages the values into the parent form and closes the history overlay by itself -- callers still
 * need to click Save afterward, same two-step contract as before the tab-to-overlay redesign.
 * Globals: none.
 * Arguments: see the @param lines below.
 * Outputs: none; clicks the nth restore button and waits for the history overlay to hide.
 * Returns: resolves once the overlay is hidden; throws on a timeout.
 * @param {import('@playwright/test').Page} page
 * @param {number} [index=0]
 * @returns {Promise<void>}
 */
async function restoreFromEntityActivity(page, index = 0) {
  await activityRestoreButton(activityListIn(page)).nth(index).click();
  await activityOverlay(page).waitFor({ state: 'hidden', timeout: 8000 });
}

/**
 * The rows of the nested history overlay, one per recorded change, inside the given scope.
 * Globals: none.
 * Arguments: see the @param lines below.
 * Outputs: none; builds a locator without querying the page.
 * Returns: the Locator of the history rows (list items) inside the scope.
 * @param {import('@playwright/test').Page | import('@playwright/test').Locator} scope
 * @returns {import('@playwright/test').Locator}
 */
function activityRow(scope) {
  return scope.getByRole('listitem');
}

/**
 * The version badge (for example v2) of the rows, inside the given scope.
 * Globals: none.
 * Arguments: see the @param lines below.
 * Outputs: none; builds a locator without querying the page.
 * Returns: the Locator of the version labels ("v3") inside the scope.
 * @param {import('@playwright/test').Page | import('@playwright/test').Locator} scope
 * @returns {import('@playwright/test').Locator}
 */
function activityVersion(scope) {
  return scope.getByTestId('entity-activity-version');
}

/**
 * The block of changed fields of the rows, inside the given scope.
 * Globals: none.
 * Arguments: see the @param lines below.
 * Outputs: none; builds a locator without querying the page.
 * Returns: the Locator of the change blocks inside the scope.
 * @param {import('@playwright/test').Page | import('@playwright/test').Locator} scope
 * @returns {import('@playwright/test').Locator}
 */
function activityChanges(scope) {
  return scope.getByTestId('entity-activity-changes');
}

/**
 * The action label (created, updated, deleted, restored) of the rows, inside the given scope.
 * Globals: none.
 * Arguments: see the @param lines below.
 * Outputs: none; builds a locator without querying the page.
 * Returns: the Locator of the action labels inside the scope, only those of the given type when one is passed.
 * @param {import('@playwright/test').Page | import('@playwright/test').Locator} scope
 * @param {'created'|'updated'|'restored'|'deleted'} [type] the action type; every type when omitted.
 * @returns {import('@playwright/test').Locator}
 */
function activityAction(scope, type) {
  return scope.getByTestId(type ? `entity-activity-action-${type}` : /^entity-activity-action-/);
}

/**
 * One changed field inside the change block of a row, inside the given scope.
 * Globals: none.
 * Arguments: see the @param lines below.
 * Outputs: none; builds a locator without querying the page.
 * Returns: the Locator of the changed fields, unchanged ones included, inside the scope.
 * @param {import('@playwright/test').Page | import('@playwright/test').Locator} scope
 * @returns {import('@playwright/test').Locator}
 */
function activityChangesItem(scope) {
  return scope.getByTestId(/^entity-activity-changes-item/);
}

/**
 * The unchanged fields shown for context inside the change block of a row, inside the given scope.
 * Globals: none.
 * Arguments: see the @param lines below.
 * Outputs: none; builds a locator without querying the page.
 * Returns: the Locator of the unchanged fields inside the scope.
 * @param {import('@playwright/test').Page | import('@playwright/test').Locator} scope
 * @returns {import('@playwright/test').Locator}
 */
function activityChangesItemUnchanged(scope) {
  return scope.getByTestId('entity-activity-changes-item-unchanged');
}

/**
 * The expand toggles of the long values of a change block, inside the given scope; the state is its aria-expanded.
 * Globals: none.
 * Arguments: see the @param lines below.
 * Outputs: none; builds a locator without querying the page.
 * Returns: the Locator of the toggles inside the scope.
 * @param {import('@playwright/test').Page | import('@playwright/test').Locator} scope
 * @returns {import('@playwright/test').Locator}
 */
function activityValueToggle(scope) {
  return scope.getByRole('button', { name: /^(Full value|Повне значення)$/ });
}

/**
 * The nested history overlay while it is visible, inside the given scope.
 * Globals: none.
 * Arguments: see the @param lines below.
 * Outputs: none; builds a locator without querying the page.
 * Returns: the Locator of the visible entity activity overlay elements inside the scope.
 * @param {import('@playwright/test').Page | import('@playwright/test').Locator} scope
 * @returns {import('@playwright/test').Locator}
 */
function activityOverlay(scope) {
  return scope.getByTestId('entity-activity-overlay').filter({ visible: true });
}

/**
 * The history list of the open nested history overlay, found from a scope that contains the overlay.
 * Globals: none.
 * Arguments: see the @param lines below.
 * Outputs: none; builds a locator without querying the page.
 * Returns: the Locator of the history list.
 * @param {import('@playwright/test').Page | import('@playwright/test').Locator} scope
 * @returns {import('@playwright/test').Locator}
 */
function activityListIn(scope) {
  return activityOverlay(scope).getByRole('list');
}

/**
 * The meta line (version, action, author, time) of a history row, inside the given scope.
 * Globals: none.
 * Arguments: see the @param lines below.
 * Outputs: none; builds a locator without querying the page.
 * Returns: the Locator of the meta line.
 * @param {import('@playwright/test').Page | import('@playwright/test').Locator} scope
 * @returns {import('@playwright/test').Locator}
 */
function activityMeta(scope) {
  return scope.getByTestId('entity-activity-meta');
}

/**
 * The author labels of the history rows, inside the given scope.
 * Globals: none.
 * Arguments: see the @param lines below.
 * Outputs: none; builds a locator without querying the page.
 * Returns: the Locator of the author labels.
 * @param {import('@playwright/test').Page | import('@playwright/test').Locator} scope
 * @returns {import('@playwright/test').Locator}
 */
function activityUser(scope) {
  return scope.getByTestId('entity-activity-user');
}

/**
 * The time labels of the history rows, inside the given scope.
 * Globals: none.
 * Arguments: see the @param lines below.
 * Outputs: none; builds a locator without querying the page.
 * Returns: the Locator of the time labels.
 * @param {import('@playwright/test').Page | import('@playwright/test').Locator} scope
 * @returns {import('@playwright/test').Locator}
 */
function activityTime(scope) {
  return scope.getByTestId('entity-activity-time');
}

/**
 * The "current state" badge of the history row that matches the live entity, inside the given scope.
 * Globals: none.
 * Arguments: see the @param lines below.
 * Outputs: none; builds a locator without querying the page.
 * Returns: the Locator of the badge.
 * @param {import('@playwright/test').Page | import('@playwright/test').Locator} scope
 * @returns {import('@playwright/test').Locator}
 */
function activityCurrentBadge(scope) {
  return scope.getByText(/^(Current state|Поточний стан)$/);
}

/**
 * The restore buttons of the version rows of an entity-activity list, inside the given scope.
 * Globals: none.
 * Arguments: see the @param lines below.
 * Outputs: none; builds a locator without querying the page.
 * Returns: the Locator of the restore buttons of the rows inside the scope.
 * @param {import('@playwright/test').Page | import('@playwright/test').Locator} scope
 * @returns {import('@playwright/test').Locator}
 */
function activityRestoreButton(scope) {
  return scope.getByRole('button', { name: /restore this version|відновити цю версію/i });
}

module.exports = { openEntityActivity, closeEntityActivity, closeOpenEntityActivity, restoreFromEntityActivity, activityListIn, activityRow, activityMeta, activityVersion, activityUser, activityTime, activityCurrentBadge, activityChanges, activityAction, activityChangesItem, activityChangesItemUnchanged, activityValueToggle, activityOverlay, activityRestoreButton };
