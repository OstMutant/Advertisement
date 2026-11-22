/* ── Header ──────────────────────────────────────────────────────────────────
 * Description: Setup project that runs before every other test -- logs adminEn in, the administrator
 *   the application creates once on an empty database from its configured address and password
 *   hash, and checks that the account is an ADMIN and opens the privileged settings.
 * Usage: run by the Playwright test runner as the "setup" project, never directly -- every other
 *   project depends on it.
 * Uses: @playwright/test (test, expect) via ./_helpers.
 * Env: ADMIN_EMAIL, ADMIN_PASSWORD (through TEST_USERS.adminEn).
 * Input: ./_helpers (test, expect, screenshot, TEST_USERS), ./_flows/auth.flow
 *   (runFillLoginFormFlow, runSubmitLoginFlow, runLogoutFlow), ./_flows/audit.flow
 *   (runOpenSettingsFlow, runCloseSettingsFlow).
 * Outputs: Playwright HTML report entry.
 * Returns: Playwright's own pass/fail exit code convention.
 * ──────────────────────────────────────────────────────────────────────────── */
const { test, expect, screenshot, TEST_USERS } = require('./_helpers');
const { runFillLoginFormFlow, runSubmitLoginFlow, runLogoutFlow } = require('./_flows/auth.flow');
const { runOpenSettingsFlow, runCloseSettingsFlow } = require('./_flows/audit.flow');

test('adminEn logs in — the administrator created at start has the ADMIN role and the six privileged settings', async ({ page }) => {
  await page.goto('/');
  await runFillLoginFormFlow(page, TEST_USERS.adminEn);
  await runSubmitLoginFlow(page, expect, TEST_USERS.adminEn);

  await runOpenSettingsFlow(page);
  await expect(page.locator('.settings-overlay-content').getByRole('spinbutton')).toHaveCount(6, { timeout: 5000 });
  await screenshot(page, 'admin-login-settings');
  await runCloseSettingsFlow(page);

  await runLogoutFlow(page, expect);
});
