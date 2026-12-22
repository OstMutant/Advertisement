/* ── Header ──────────────────────────────────────────────────────────────────
 * Description: Setup project that runs before every other test -- waits once for the application to
 *   render its home page (a freshly started application answers its first pages slowly), then logs
 *   adminEn in, the administrator the application creates once on an empty database from its
 *   configured address and password hash, and opens the Settings overlay to check that it shows the seven page-size
 *   fields of the privileged settings.
 * Usage: run by the Playwright test runner as the "setup" project, never directly -- every other
 *   project depends on it.
 * Uses: @playwright/test (test, expect) via ./_helpers.
 * Env: ADMIN_EMAIL, ADMIN_PASSWORD (through TEST_USERS.adminEn).
 * Input: ./_helpers (test, expect, screenshot, TEST_USERS), ./_flows/auth.flow
 *   (runLoginFlow, runLogoutFlow), ./_flows/audit.flow
 *   (runOpenSettingsFlow, runCloseSettingsFlow).
 * Outputs: Playwright HTML report entry.
 * Returns: Playwright's own pass/fail exit code convention.
 * ──────────────────────────────────────────────────────────────────────────── */
const { test, expect, screenshot, TEST_USERS } = require('./_helpers');
const { runLoginFlow, runLogoutFlow } = require('./_flows/auth.flow');
const { runOpenSettingsFlow, runCloseSettingsFlow } = require('./_flows/audit.flow');

const COLD_START_TIMEOUT = 180_000;

test('administrator signs in after a cold start — the home page renders, the administrator created at start has administrator rights and the seven privileged page-size settings, then signs out', async ({ page }) => {
  test.setTimeout(COLD_START_TIMEOUT + 60_000);

  await test.step('Open the home page of a freshly started application — it renders with its sign-in button', async () => {
    await page.goto('/');
    await expect(page.getByRole('button', { name: /log in|увійти/i }).first()).toBeVisible({ timeout: COLD_START_TIMEOUT });
  });

  await runLoginFlow(page, expect, TEST_USERS.adminEn);

  await test.step('Open the settings — the seven page-size fields of the privileged settings are shown', async () => {
    await runOpenSettingsFlow(page);
    await expect(page.getByTestId('settings-overlay-content').getByRole('spinbutton')).toHaveCount(7);
    await screenshot(page, 'admin-login-settings');
    await runCloseSettingsFlow(page);
  });

  await runLogoutFlow(page, expect);
});
