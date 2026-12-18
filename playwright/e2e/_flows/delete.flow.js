/* ── Header ──────────────────────────────────────────────────────────────────
 * Description: Flow helpers for the delete confirm dialog (cancel/confirm), used for advertisements, provider profiles, users, categories, cities and review replies.
 * Usage: None -- a library only, required by spec files (see Input).
 * Uses: @playwright/test (expect), ../_helpers (screenshot).
 * Env: None.
 * Input: required by 03-marketplace-promotion-flow.spec.js, 04-provider-profile-flow.spec.js,
 *   05-marketplace-advertisement-flow.spec.js, 07-marketplace-delete-flow.spec.js.
 * Outputs: exports cancelDeleteDialog, confirmDeleteDialog; each takes a screenshot of the open dialog before clicking.
 * Returns: N/A
 * ──────────────────────────────────────────────────────────────────────────── */
const { expect } = require('@playwright/test');
const { screenshot } = require('../_helpers');

const DELETE_DIALOG_NAME = /^(Confirm deletion|Delete .+\?|Підтвердіть видалення|Підтвердження видалення|Видалити .+\?)$/;

/**
 * Clicks Cancel in the open delete confirm dialog and waits for the dialog to close.
 * @param {import('@playwright/test').Page} page
 * @returns {Promise<void>}
 */
async function cancelDeleteDialog(page) {
  const cancel = page.getByRole('dialog', { name: DELETE_DIALOG_NAME }).getByRole('button', { name: /cancel|скасувати/i });
  await expect(cancel).toBeVisible();
  await screenshot(page, 'delete-dialog-cancel-open');
  await cancel.click();
  await expect(cancel).toBeHidden();
}

/**
 * Clicks Delete in the open delete confirm dialog and waits for the dialog to close.
 * @param {import('@playwright/test').Page} page
 * @returns {Promise<void>}
 */
async function confirmDeleteDialog(page) {
  const confirm = page.getByRole('dialog', { name: DELETE_DIALOG_NAME }).getByRole('button', { name: /^delete$|^видалити$/i });
  await expect(confirm).toBeVisible();
  await screenshot(page, 'delete-dialog-confirm-open');
  await confirm.click();
  await expect(confirm).toBeHidden();
}

module.exports = { cancelDeleteDialog, confirmDeleteDialog };
