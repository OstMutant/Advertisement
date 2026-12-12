/* ── Header ──────────────────────────────────────────────────────────────────
 * Description: Flow helpers for the delete confirm dialog (cancel/confirm), used for advertisements, provider profiles and users.
 * Usage: None -- a library only, required by spec files (see Input).
 * Uses: ../_helpers (screenshot, clickDialogButton).
 * Env: None.
 * Input: required by 03-marketplace-promotion-flow.spec.js, 04-provider-profile-flow.spec.js,
 *   05-marketplace-advertisement-flow.spec.js, 07-marketplace-delete-flow.spec.js.
 * Outputs: exports cancelDeleteDialog, confirmDeleteDialog; each takes a screenshot of the open dialog before clicking.
 * Returns: N/A
 * ──────────────────────────────────────────────────────────────────────────── */
const { screenshot, clickDialogButton } = require('../_helpers');

/**
 * Clicks Cancel in the open delete confirm dialog and waits for the dialog to close.
 * @param {import('@playwright/test').Page} page
 * @returns {Promise<void>}
 */
async function cancelDeleteDialog(page) {
  await page.locator('vaadin-dialog-overlay').waitFor({ timeout: 5000 });
  await screenshot(page, 'delete-dialog-cancel-open');
  await clickDialogButton(page, /cancel|скасувати/i);
  await page.locator('vaadin-dialog-overlay').waitFor({ state: 'hidden', timeout: 5000 });
}

/**
 * Clicks Delete in the open delete confirm dialog and waits for the dialog to close.
 * @param {import('@playwright/test').Page} page
 * @returns {Promise<void>}
 */
async function confirmDeleteDialog(page) {
  await page.locator('vaadin-dialog-overlay').waitFor({ timeout: 5000 });
  await screenshot(page, 'delete-dialog-confirm-open');
  await clickDialogButton(page, /^delete$|^видалити$/i);
  await page.locator('vaadin-dialog-overlay').waitFor({ state: 'hidden', timeout: 5000 });
}

module.exports = { cancelDeleteDialog, confirmDeleteDialog };
