/* ── Header ──────────────────────────────────────────────────────────────────
 * Description: Flow helper for the full sign-up scenario -- fills and submits the sign-up
 *   dialog, verifies the redirect to the sign-in server's /login page,
 *   then signs the new user in there (verifying their registered role) and logs back out.
 * Usage: None -- a library only, required by spec files (see Input).
 * Uses: @playwright/test (test), ../_helpers (screenshot, closeNotification), ./auth.flow (runLoginFlow,
 *   runLogoutFlow).
 * Env: None.
 * Input: required by 02-marketplace-authentication-flow.spec.js, 03-marketplace-promotion-flow.spec.js.
 * Outputs: exports runSignUpFlow.
 * Returns: N/A
 * ──────────────────────────────────────────────────────────────────────────── */
const { test } = require('@playwright/test');
const { screenshot, closeNotification } = require('../_helpers');
const { runLoginFlow, runLogoutFlow } = require('./auth.flow');

/**
 * Runs the full sign-up scenario: fills and submits the sign-up dialog, verifies the success
 * redirect to /login, signs the new user in there (verifying registeredRole and
 * sessionLocale), optionally runs afterLoginHook while still logged in, then logs out.
 * Globals: none.
 * Arguments: see the @param lines below.
 * Outputs: screenshots named signup-dialog-open, signup-form-filled and signup-redirected-to-sign-in, plus the
 *   screenshots of the auth.flow helpers it calls.
 * Returns: resolves after the logout is asserted; throws on a failed assertion or timeout.
 * @param {import('@playwright/test').Page} page
 * @param {import('@playwright/test').Expect} expect
 * @param {{name: string, email: string, password: string}} user
 * @param {string} [registeredRole='USER'] expected role after login.
 * @param {(() => Promise<void>)|null} [afterLoginHook] optional extra step run while logged in.
 * @param {string} [sessionLocale='en'] expected session locale after login.
 * @returns {Promise<void>}
 */
async function runSignUpFlow(page, expect, user, registeredRole = 'USER', afterLoginHook = null, sessionLocale = 'en') {
  await test.step('Open the sign-up dialog — the empty form is shown', async () => {
    await page.getByRole('button', { name: /sign up|зареєструватися/i }).first().click();
    await page.getByTestId('signup-name-label').waitFor({ timeout: 5000 });
    await screenshot(page, 'signup-dialog-open');
  });

  await test.step('Fill in name, e-mail and password — the form shows the values', async () => {
    await page.getByTestId('signup-name-label').getByRole('textbox').fill(user.name);
    await page.getByTestId('signup-email-label').getByRole('textbox').fill(user.email);
    await page.getByLabel(/^(Password|Пароль)$/i).fill(user.password);
    await screenshot(page, 'signup-form-filled');
  });

  await test.step('Press Sign up — the sign-in page opens', async () => {
    await page.getByRole('button', { name: /sign up|зареєструватися/i }).last().click();
    await page.waitForURL(url => url.pathname === '/login', { timeout: 15000 });
    await screenshot(page, 'signup-redirected-to-sign-in');
  });

  await runLoginFlow(page, expect, { ...user, role: registeredRole }, sessionLocale);
  await closeNotification(page);
  if (afterLoginHook) await afterLoginHook();
  await runLogoutFlow(page, expect);
}

module.exports = { runSignUpFlow };
