/* ── Header ──────────────────────────────────────────────────────────────────
 * Description: Shared flow helpers for the Users tab -- navigating to it, filtering by email,
 *   opening a user's view/edit overlay (via the list row or via View), filling and saving the
 *   role/name edit form, closing the overlay from either mode, and the full role-promotion flow
 *   (edit + save + activity-list verification of the v1/v2 diff + role-badge color check in VIEW
 *   mode + grid badge check). Also verifies the outer breadcrumb link closes all the way to the list.
 * Usage: None -- a library only, required by spec files (see Input).
 * Uses: @playwright/test (expect), ./filter.flow (queryStatusBar), ../_helpers (screenshot, assertComputedColor, assertRightAligned,
 *   closeNotification, accountOverlay, notification, visibleOverlay), ./entity-activity.flow (openEntityActivity,
 *   closeEntityActivity, closeOpenEntityActivity, activityRow, activityMeta, activityVersion, activityUser,
 *   activityTime, activityChanges,
 *   activityChangesItemUnchanged, activityAction).
 * Env: None.
 * Input: required by 02-marketplace-authentication-flow.spec.js, 03-marketplace-promotion-flow.spec.js,
 *   04-provider-profile-flow.spec.js, 06-seed-filter-sort-pagination.spec.js (userGridRows),
 *   07-marketplace-delete-flow.spec.js, 08-accessibility.spec.js (userGridRows).
 * Outputs: exports closeUserOverlay, closeUserOverlayFromEdit, clearUserFilter, waitForFilteredUser,
 *   runNavigateToUsersTabFlow, runFilterUserByEmailFlow, runOpenUserViewDialogFlow,
 *   runOpenUserEditViaViewFlow, runOpenUserEditViaListFlow, runFillUserRoleFlow,
 *   runSaveUserEditFlow, runPromoteUserFlow, runVerifyOuterLinkClosesToListFlow, and the locators userGridRows, userGridRow and userGridButton.
 * Returns: N/A
 * ──────────────────────────────────────────────────────────────────────────── */
const { test, expect } = require('@playwright/test');
const { screenshot, assertComputedColor, assertRightAligned, accountOverlay, notification, breadcrumbBack, closeButton, cancelButton } = require('../_helpers');
const { closeNotification, visibleOverlay, overlayCardHeader } = require('../_helpers');
const { queryStatusBar } = require('./filter.flow');
const { openEntityActivity, closeEntityActivity, closeOpenEntityActivity, activityRow, activityMeta, activityVersion, activityUser, activityTime, activityChanges, activityChangesItemUnchanged, activityAction } = require('./entity-activity.flow');

// Expected computed colors per role -- must match user-grid.css's role badge colors exactly.
const ROLE_COLOR = {
  admin:     'oklch(0.488166 0.217197 264.381)',
  user:      'rgb(21, 128, 61)',
  moderator: 'rgb(194, 65, 12)',
};

/**
 * Closes the currently-open user overlay (view or edit mode) via its close (X) button.
 * @param {import('@playwright/test').Page} page
 * @returns {Promise<void>}
 */
async function closeUserOverlay(page) {
  await closeEntityActivity(page);
  await closeButton(accountOverlay(page)).or(cancelButton(accountOverlay(page))).click();
  await accountOverlay(page).waitFor({ state: 'hidden', timeout: 5000 });
}

/**
 * Clears the active filter on the Users grid via the query block's Clear button.
 * @param {import('@playwright/test').Page} page
 * @returns {Promise<void>}
 */
async function clearUserFilter(page) {
  await page.getByTestId('user-query-block').getByRole('button', { name: /clear changes|очистити зміни/i }).first().click();
  await queryStatusBar(page).click();
  await page.getByTestId('user-query-block').waitFor({ state: 'hidden', timeout: 3000 });
}

/**
 * Clicks the Users tab and waits for the user list layout to render.
 * @param {import('@playwright/test').Page} page
 * @param {import('@playwright/test').Expect} expect
 * @returns {Promise<void>}
 */
async function runNavigateToUsersTabFlow(page, expect) {
  await page.getByRole('tab', { name: /Users|Користувачі/i }).first().click();
  await expect(page.getByTestId('user-list')).toBeVisible();
  await screenshot(page, 'users-tab-opened');
}

/**
 * Opens the Users query panel, fills the Email filter, applies it, and waits until the status bar shows it.
 * @param {import('@playwright/test').Page} page
 * @param {string} email
 * @returns {Promise<void>}
 */
async function runFilterUserByEmailFlow(page, email) {
  await queryStatusBar(page).click();
  await page.getByTestId('user-query-block').waitFor({ timeout: 5000 });
  await page.getByTestId('user-query-block').getByRole('textbox').and(page.getByTestId('user-query-block').getByPlaceholder('Email', { exact: true })).fill(email);
  await page.getByTestId('user-query-block').getByRole('button', { name: /apply changes|застосувати зміни/i }).first().click();
  await expect(queryStatusBar(page)).toContainText(email);
}

/**
 * Filters the grid by email, then clicks the grid cell named by the email to open the user in VIEW mode.
 * @param {import('@playwright/test').Page} page
 * @param {string} email
 * @param {string} [name] when set, waits until the filtered grid shows exactly this one user.
 * @returns {Promise<void>}
 */
async function runOpenUserViewDialogFlow(page, email, name) {
  await runFilterUserByEmailFlow(page, email);
  await waitForFilteredUser(page, name);
  await userGridRows(page).first().getByRole('gridcell', { name: email }).click();
  await accountOverlay(page).waitFor({ timeout: 5000 });
  await screenshot(page, 'user-view-opened');
}

/**
 * Waits for the email-filtered grid to show a user, exactly one row when the name is known.
 * @param {import('@playwright/test').Page} page
 * @param {string} [name]
 * @returns {Promise<void>}
 */
async function waitForFilteredUser(page, name) {
  if (name == null) {
    await userGridRows(page).first().waitFor({ timeout: 5000 });
    return;
  }
  await expect(userGridRows(page)).toHaveCount(1);
  await expect(userGridRow(page, name)).toHaveCount(1);
}

/**
 * Opens a user in VIEW mode then clicks Edit, landing in EDIT mode with a 2-deep breadcrumb.
 * @param {import('@playwright/test').Page} page
 * @param {string} email
 * @param {string} [name] when set, waits until the filtered grid shows exactly this one user.
 * @returns {Promise<void>}
 */
async function runOpenUserEditViaViewFlow(page, email, name) {
  await runOpenUserViewDialogFlow(page, email, name);
  await accountOverlay(page).getByRole('button', { name: /Edit|Редагувати/ }).click();
  await accountOverlay(page).getByTestId('user-dialog-field-role-label').waitFor({ timeout: 5000 });
  await expect(breadcrumbBack(accountOverlay(page))).toHaveCount(2, { timeout: 3000 });
  await screenshot(page, 'user-edit-form-opened');
}

/**
 * Filters the grid by email, then clicks the row's own Edit action, landing directly in EDIT
 * mode with a 1-deep breadcrumb (no intermediate VIEW step).
 * @param {import('@playwright/test').Page} page
 * @param {string} email
 * @param {string} [name] when set, waits until the filtered grid shows exactly this one user.
 * @returns {Promise<void>}
 */
async function runOpenUserEditViaListFlow(page, email, name) {
  await runFilterUserByEmailFlow(page, email);
  await waitForFilteredUser(page, name);
  const editButton = userGridButton(page, /^(Edit|Редагувати)$/).first();
  await editButton.waitFor({ timeout: 5000 });
  await editButton.click();
  await accountOverlay(page).waitFor({ timeout: 5000 });
  await expect(breadcrumbBack(accountOverlay(page))).toHaveCount(1, { timeout: 3000 });
  await accountOverlay(page).getByTestId('user-dialog-field-role-label').waitFor({ timeout: 5000 });
  await screenshot(page, 'user-edit-form-opened');
}

/**
 * Fills the user edit form's name field and/or role combo-box, leaving either untouched if null.
 * @param {import('@playwright/test').Page} page
 * @param {{role?: string, name?: string}} options
 * @param {string} [options.role] role label to pick in the role combo-box; left untouched when null.
 * @param {string} [options.name] new value of the name field; left untouched when null.
 * @returns {Promise<void>}
 */
async function runFillUserRoleFlow(page, { role, name }) {
  if (name != null) {
    const nameField = accountOverlay(page).getByTestId('user-dialog-field-name-label').getByRole('textbox');
    await nameField.fill(name);
  }
  if (role != null) {
    const roleInput = accountOverlay(page).getByTestId('user-dialog-field-role-label').getByRole('combobox');
    await roleInput.click();
    await roleInput.fill(role);
    await page.keyboard.press('ArrowDown');
    await page.keyboard.press('Enter');
  }
  await screenshot(page, role != null ? 'user-role-chosen' : 'user-name-typed');
}


/**
 * Saves the user edit form, waits for the success notification, screenshots, and dismisses it.
 * @param {import('@playwright/test').Page} page
 * @param {import('@playwright/test').Expect} expect
 * @param {string} role used only for the default screenshot name.
 * @param {string} [screenshotName] name of the screenshot of the saved form.
 * @returns {Promise<void>}
 */
async function runSaveUserEditFlow(page, expect, role, screenshotName = `user-saved-as-${role.toLowerCase()}`) {
  const saveButton = accountOverlay(page).getByRole('button', { name: /Save|Зберегти/i });
  await expect(saveButton).toBeEnabled();
  await saveButton.click();
  await expect(notification(page).filter({ hasText: /User updated successfully|Користувача успішно оновлено/i }).first())
    .toBeVisible();
  await screenshot(page, screenshotName);
  await closeNotification(page);
}

/**
 * Closes the user overlay from EDIT mode, waiting for it to settle back to VIEW first.
 * @param {import('@playwright/test').Page} page
 * @returns {Promise<void>}
 */
async function closeUserOverlayFromEdit(page) {
  await closeEntityActivity(page);
  await cancelButton(accountOverlay(page)).click();
  await accountOverlay(page).getByRole('button', { name: /Edit|Редагувати/ }).waitFor({ state: 'visible', timeout: 5000 });
  await closeUserOverlay(page);
}

/**
 * End-to-end role-promotion flow: opens edit via View, fills role/name, saves, verifies the
 * activity list's v2 updated / v1 created rows (diff fields, actor/timestamp alignment), verifies
 * the role badge and its border color in VIEW mode, verifies the grid's role badge, then clears
 * the filter.
 * @param {import('@playwright/test').Page} page
 * @param {import('@playwright/test').Expect} expect
 * @param {{name: string, email: string}} user
 * @param {{role?: string|null, name?: string|null}} [options]
 * @param {string} [options.role] role to choose; also drives the expected badge and its color, so it must be set.
 * @param {string} [options.name] new name to type into the edit form; left untouched when null.
 * @returns {Promise<void>}
 */
async function runPromoteUserFlow(page, expect, user, { role = null, name = null } = {}) {
  const roleWord = role.toLowerCase();

  await test.step('Open the user from the Users list and press Edit — the edit form is shown', async () => {
    await runOpenUserEditViaViewFlow(page, user.email, user.name);
  });

  await test.step(`Choose the ${roleWord} role and save — the form is saved and a success message appears`, async () => {
    await runFillUserRoleFlow(page, { role, name });
    await runSaveUserEditFlow(page, expect, role);
  });

  await test.step('Open the activity — the role change is listed above the creation entry, with the actor and the time on the right', async () => {
    const activityList = await openEntityActivity(page);
    await expect(activityRow(activityList)).toHaveCount(2);

    const row0 = activityRow(activityList).nth(0);
    await expect(activityAction(row0)).toContainText(/updated/i);
    await expect(activityVersion(row0)).toContainText('v2');
    // The actor name and the timestamp must both sit flush against the row's right edge.
    const meta0 = activityMeta(row0);
    await assertRightAligned(expect, activityTime(meta0), meta0);
    const userBox = await activityUser(meta0).boundingBox();
    const timeBox = await activityTime(meta0).boundingBox();
    expect(userBox.x, 'actor name must sit to the left of the timestamp, both on the right side of the row').toBeLessThan(timeBox.x);
    expect(timeBox.x - (userBox.x + userBox.width), 'actor name and timestamp must be adjacent, not far apart').toBeLessThan(20);
    const changes0 = activityChanges(row0);
    await expect(changes0).toContainText(/Role/i);
    await expect(changes0).toContainText('USER');
    await expect(changes0).toContainText(role);
    await expect(changes0).toContainText(user.name);
    await expect(changes0).toContainText(user.email);
    await expect(activityChangesItemUnchanged(row0).first()).toBeVisible();

    const row1 = activityRow(activityList).nth(1);
    await expect(activityAction(row1)).toContainText(/created/i);
    await expect(activityVersion(row1)).toContainText('v1');
    const changes1 = activityChanges(row1);
    await expect(changes1).toContainText('USER');
    await expect(changes1).toContainText(user.name);
    await expect(changes1).toContainText(user.email);

    await screenshot(page, `user-activity-lists-${roleWord}-role-update`);
  });

  await test.step(`Go back to the user view — the ${roleWord} role badge and the matching card border are shown`, async () => {
    await closeEntityActivity(page);
    await cancelButton(accountOverlay(page)).click();
    await accountOverlay(page).getByRole('button', { name: /Edit|Редагувати/ }).waitFor({ state: 'visible', timeout: 5000 });

    await expect(accountOverlay(page).getByTestId('user-view-role')).toContainText(role);
    // The view-card's accent border must match the role badge color -- header text stays static.
    const roleClass = role.toLowerCase();
    const expectedColor = ROLE_COLOR[roleClass];
    const viewCard = accountOverlay(page).getByTestId('user-view-card');
    await expect(viewCard).toHaveClass(new RegExp(`user-view-card--${roleClass}`));
    await assertComputedColor(expect, viewCard, 'borderTopColor', expectedColor);
    await expect(overlayCardHeader(accountOverlay(page), /^(Profile|Профіль)$/)).toHaveCount(1);
    await screenshot(page, `user-view-shows-${roleClass}-role`);
  });

  await test.step(`Close the user view — the Users grid shows the ${roleWord} role badge`, async () => {
    await closeUserOverlay(page);
    await expect(page.getByTestId('user-list').getByTestId('user-grid-role').first()).toContainText(role);
    await screenshot(page, `users-grid-shows-${roleWord}-role`);
    await clearUserFilter(page);
  });
}

/**
 * Verifies the outer breadcrumb link closes all the way to the Users list, even when the overlay
 * was entered via View (not directly via Edit).
 * @param {import('@playwright/test').Page} page
 * @param {import('@playwright/test').Expect} expect
 * @param {string} email
 * @param {string} [name] when set, waits until the filtered grid shows exactly this one user.
 * @returns {Promise<void>}
 */
async function runVerifyOuterLinkClosesToListFlow(page, expect, email, name) {
  await test.step('Open the same user from the Users list and press Edit — the edit form is shown', async () => {
    await runOpenUserEditViaViewFlow(page, email, name);
  });

  await test.step('Open the activity and press the first link of the breadcrumb — the dialog closes straight to the Users list', async () => {
    await openEntityActivity(page);
    await closeOpenEntityActivity(page, 'outer');
    await expect(visibleOverlay(page)).toHaveCount(0);
    await expect(page.getByTestId('user-list')).toBeVisible();
    await screenshot(page, 'users-list-after-outer-breadcrumb-link');
    await clearUserFilter(page);
  });
}

/**
 * The data rows of the user grid, inside the given scope; the header row holds no grid cell.
 * Globals: none.
 * Arguments: see the @param lines below.
 * Outputs: none; builds a locator without querying the page.
 * Returns: the Locator of the visible data rows.
 * @param {import('@playwright/test').Page | import('@playwright/test').Locator} scope
 * @returns {import('@playwright/test').Locator}
 */
function userGridRows(scope) {
  return scope.getByRole('row').filter({ has: scope.getByRole('gridcell') });
}

/**
 * The data row of the user grid that shows the given text (a name or an e-mail), inside the given scope.
 * Globals: none.
 * Arguments: see the @param lines below.
 * Outputs: none; builds a locator without querying the page.
 * Returns: the Locator of the row found through its grid cell, whose accessible name is its content.
 * @param {import('@playwright/test').Page | import('@playwright/test').Locator} scope
 * @param {string} text
 * @returns {import('@playwright/test').Locator}
 */
function userGridRow(scope, text) {
  return userGridRows(scope).filter({ has: scope.getByRole('gridcell', { name: text }) });
}

/**
 * The buttons of the user grid with the given name, inside the given scope.
 * Globals: none.
 * Arguments: see the @param lines below.
 * Outputs: none; builds a locator without querying the page.
 * Returns: the Locator of the buttons in the actions cell; the cell content sits in the light DOM of the grid, outside the row, so the cell carries an id.
 * @param {import('@playwright/test').Page | import('@playwright/test').Locator} scope
 * @param {string | RegExp} name
 * @returns {import('@playwright/test').Locator}
 */
function userGridButton(scope, name) {
  return scope.getByTestId('user-grid-actions').getByRole('button', { name });
}

module.exports = {
  closeUserOverlay,
  closeUserOverlayFromEdit,
  clearUserFilter,
  waitForFilteredUser,
  runNavigateToUsersTabFlow,
  runFilterUserByEmailFlow,
  runOpenUserViewDialogFlow,
  runOpenUserEditViaViewFlow,
  runOpenUserEditViaListFlow,
  runFillUserRoleFlow,
  runSaveUserEditFlow,
  runPromoteUserFlow,
  runVerifyOuterLinkClosesToListFlow,
  userGridRows, userGridRow, userGridButton,
};
