/* ── Header ──────────────────────────────────────────────────────────────────
 * Description: Flow helpers for verifying audit/activity behavior -- opening/closing the Settings
 *   overlay and verifying the Settings audit trail right after signup.
 * Usage: None -- a library only, required by spec files (see Input).
 * Uses: ../_helpers (screenshot), ./settings.flow, ./entity-activity.flow.
 * Env: None.
 * Input: required by 02-marketplace-authentication-flow.spec.js (runVerifySettingsAfterSignupFlow),
 *   and by 04-provider-profile-flow.spec.js and global.setup.js (runOpenSettingsFlow,
 *   runCloseSettingsFlow).
 * Outputs: exports runOpenSettingsFlow, runCloseSettingsFlow,
 *   runVerifySettingsAfterSignupFlow.
 * Returns: N/A
 * ──────────────────────────────────────────────────────────────────────────── */
const { screenshot, accountOverlay, closeButton } = require('../_helpers');
const { openHistory, closeHistory, pageSizeField } = require('./settings.flow');
const { activityRow, activityVersion, activityAction } = require('./entity-activity.flow');

/**
 * Opens the Settings overlay and waits until it is shown.
 * @param {import('@playwright/test').Page} page
 * @returns {Promise<void>}
 */
async function runOpenSettingsFlow(page) {
  await page.getByRole('button', { name: /^(settings|налаштування)$/i }).click();
  await accountOverlay(page).waitFor({ timeout: 5000 });
}

/**
 * Closes the Settings overlay with its close icon and waits until it is hidden.
 * @param {import('@playwright/test').Page} page
 * @returns {Promise<void>}
 */
async function runCloseSettingsFlow(page) {
  await closeButton(accountOverlay(page)).click();
  await accountOverlay(page).waitFor({ state: 'hidden', timeout: 5000 });
}

/**
 * Verifies the Settings overlay's default values right after signup, then opens its nested
 * history overlay and asserts the single "created" activity row reflects those same values.
 * @param {import('@playwright/test').Page} page
 * @param {import('@playwright/test').Expect} expect
 * @param {object} params
 * @param {string} params.screenshotName base name for the screenshots taken along the flow.
 * @param {boolean} [params.privileged=false] whether the actor sees moderator/admin-only settings.
 * @returns {Promise<void>}
 */
async function runVerifySettingsAfterSignupFlow(page, expect, { screenshotName, privileged = false }) {
  await runOpenSettingsFlow(page);

  // ads, providerProfiles, feedback are ungated (every role); users, timeline, moderation, taxon are privileged-only.
  const content = page.getByTestId('settings-overlay-content');
  const sizeOf = key => { const field = pageSizeField(page, key); return field.inputValue(); };
  await expect(content.getByRole('spinbutton')).toHaveCount(privileged ? 7 : 3);
  const adsValue = await sizeOf('ads');
  const providersValue = await sizeOf('providerProfiles');
  const feedbackValue = await sizeOf('feedback');
  let usersValue, timelineValue, moderationValue, taxonValue;
  if (privileged) {
    usersValue = await sizeOf('users');
    timelineValue = await sizeOf('timeline');
    moderationValue = await sizeOf('moderation');
    taxonValue = await sizeOf('taxon');
  }
  await screenshot(page, `${screenshotName}-defaults`);

  // history is a nested overlay stacked over Settings now, not a tab inside it
  const activityList = await openHistory(page);
  await expect(activityRow(activityList)).toHaveCount(1);
  const row = activityRow(activityList).nth(0);
  await expect(activityAction(row)).toContainText(/created|створено/i);
  await expect(activityVersion(row)).toContainText('v1');
  await expect(row).toContainText(adsValue);
  await expect(row).toContainText(providersValue);
  await expect(row).toContainText(feedbackValue);
  if (privileged) {
    await expect(row).toContainText(usersValue);
    await expect(row).toContainText(timelineValue);
    await expect(row).toContainText(moderationValue);
    await expect(row).toContainText(taxonValue);
  }
  await screenshot(page, `${screenshotName}-activity`);
  await closeHistory(page);

  await runCloseSettingsFlow(page);
}

module.exports = {
  runOpenSettingsFlow,
  runCloseSettingsFlow,
  runVerifySettingsAfterSignupFlow,
};
