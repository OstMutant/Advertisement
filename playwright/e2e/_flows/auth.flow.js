/* ── Header ──────────────────────────────────────────────────────────────────
 * Description: Flow helpers for the login/logout cycle -- going to the sign-in server's /login page
 *   through the header login button (unless the browser is already there) and filling the e-mail and
 *   password by their labels, submitting it and asserting the return to the site with the header/tabs
 *   matching the user's role and locale (the whole login is one report step naming the role),
 *   canceling a logout confirmation, and completing a full logout.
 * Usage: None -- a library only, required by spec files (see Input).
 * Uses: @playwright/test (test), ../_helpers (screenshot).
 * Env: None.
 * Input: required by 02-marketplace-authentication-flow.spec.js,
 *   03-marketplace-promotion-flow.spec.js, _fixtures.js, global.setup.js and _flows/signup.flow.js.
 * Outputs: exports roleLabel, runFillLoginFormFlow, runSubmitLoginFlow, runLoginFlow, runCancelLogoutFlow, runLogoutFlow.
 * Returns: N/A
 * ──────────────────────────────────────────────────────────────────────────── */
const { test } = require('@playwright/test');
const { screenshot } = require('../_helpers');

const LOG_IN_BUTTON = /log in|увійти/i;
const EMAIL_LABEL = /^(email|електронна пошта)$/i;
const PASSWORD_LABEL = /^(password|пароль)$/i;

/**
 * The account's role as the lower-case word used in report step titles ('user' when the account has no role).
 * @param {{role?: string}} user
 * @returns {string}
 */
const roleLabel = user => user.role?.toLowerCase() ?? 'user';

/**
 * Reaches the sign-in server's /login page (through the header login button unless the browser is
 * already on it) and fills in the given user's email and password.
 * Globals: none.
 * Arguments: see the @param lines below.
 * Outputs: a screenshot named auth-fill-credentials-entered.
 * Returns: resolves once both fields are filled; nothing is submitted here.
 * @param {import('@playwright/test').Page} page
 * @param {{email: string, password: string}} user
 * @returns {Promise<void>}
 */
async function runFillLoginFormFlow(page, user) {
  if (new URL(page.url()).pathname !== '/login') {
    await page.getByRole('button', { name: LOG_IN_BUTTON }).first().click();
    await page.waitForURL(url => url.pathname === '/login', { timeout: 15000 });
  }
  await page.getByLabel(EMAIL_LABEL).fill(user.email);
  await page.getByLabel(PASSWORD_LABEL).fill(user.password);
  await screenshot(page, 'auth-fill-credentials-entered');
}

const SETTINGS_BUTTON = /^(settings|налаштування)$/i;
const LOGOUT_BUTTON = /^(log out|вийти)$/i;

const TAB_LABELS = {
  en: { advertisements: 'Advertisements', users: 'Users' },
  uk: { advertisements: 'Оголошення',     users: 'Користувачі' },
};

/**
 * Submits the sign-in page and asserts the return to the site with the post-login header/tabs match the user's role and locale.
 * Globals: none.
 * Arguments: see the @param lines below.
 * Outputs: a screenshot named auth-submit-logged-in.
 * Returns: resolves when every assertion passes; throws on a failed assertion or timeout.
 * @param {import('@playwright/test').Page} page
 * @param {import('@playwright/test').Expect} expect
 * @param {{role: string, locale: string}} user
 * @param {string} [locale=user.locale] locale to resolve tab labels against.
 * @returns {Promise<void>}
 */
async function runSubmitLoginFlow(page, expect, user, locale = user.locale) {
  await page.getByRole('button', { name: LOG_IN_BUTTON }).click();
  await page.waitForURL(url => url.pathname !== '/login', { timeout: 15000 });
  await expect(page.getByRole('button', { name: SETTINGS_BUTTON })).toBeVisible({ timeout: 15000 });

  const labels = TAB_LABELS[locale];
  await expect(page.getByRole('tab', { name: labels.advertisements }).first()).toBeVisible({ timeout: 15000 });

  if (user.role === 'MODERATOR' || user.role === 'ADMIN') {
    await expect(page.getByRole('tab', { name: labels.users }).first()).toBeVisible({ timeout: 15000 });
  } else {
    await expect(page.getByRole('tab', { name: labels.users }).first()).toBeHidden();
  }

  await screenshot(page, 'auth-submit-logged-in');
}

/**
 * Fills the sign-in form and submits it; the account and the locale of the page it lands on are checked as in runSubmitLoginFlow.
 * @param {import('@playwright/test').Page} page
 * @param {import('@playwright/test').Expect} expect
 * @param {{email: string, password: string, role?: string, locale?: string}} user
 * @param {string} [locale] locale of the page the sign-in lands on; defaults to the user's.
 * @returns {Promise<void>}
 */
async function runLoginFlow(page, expect, user, locale = user.locale) {
  await test.step(`Sign in as ${roleLabel(user)} — the site shows the account`, async () => {
    await runFillLoginFormFlow(page, user);
    await runSubmitLoginFlow(page, expect, user, locale);
  });
}

/**
 * Opens the logout confirmation dialog and cancels it, asserting the user stays logged in.
 * Globals: none.
 * Arguments: see the @param lines below.
 * Outputs: a screenshot named auth-logout-cancelled-user-stays-logged-in.
 * Returns: resolves when the user is still logged in; throws on a failed assertion or timeout.
 * @param {import('@playwright/test').Page} page
 * @param {import('@playwright/test').Expect} expect
 * @returns {Promise<void>}
 */
async function runCancelLogoutFlow(page, expect) {
  await test.step('Start to log out and press Cancel in the dialog — the user stays signed in', async () => {
    await page.getByRole('button', { name: LOGOUT_BUTTON }).click();
    const cancel = page.getByRole('alertdialog').getByRole('button', { name: /cancel|скасувати/i });
    await expect(cancel).toBeVisible();

    await cancel.click();
    await expect(cancel).toBeHidden();
    await expect(page.getByRole('button', { name: SETTINGS_BUTTON })).toBeVisible();
    await screenshot(page, 'auth-logout-cancelled-user-stays-logged-in');
  });
}

/**
 * Opens the logout confirmation dialog, confirms it, and asserts the user is logged out.
 * Globals: none.
 * Arguments: see the @param lines below.
 * Outputs: screenshots named auth-logout-confirmation-dialog and auth-logout-logged-out.
 * Returns: resolves when the logged-out state is asserted; throws on a failed assertion or timeout.
 * @param {import('@playwright/test').Page} page
 * @param {import('@playwright/test').Expect} expect
 * @returns {Promise<void>}
 */
async function runLogoutFlow(page, expect) {
  await test.step('Log out and confirm in the dialog — the Log In button is back', async () => {
    await page.getByRole('button', { name: LOGOUT_BUTTON }).click();
    const confirm = page.getByRole('alertdialog').getByRole('button', { name: LOGOUT_BUTTON });
    await expect(confirm).toBeVisible();
    await screenshot(page, 'auth-logout-confirmation-dialog');

    await confirm.click();

    await expect(page.getByRole('button', { name: SETTINGS_BUTTON })).not.toBeVisible({ timeout: 8000 });
    await expect(page.getByRole('button', { name: /log in|увійти/i }).first()).toBeVisible();
    await screenshot(page, 'auth-logout-logged-out');
  });
}

module.exports = { roleLabel, runFillLoginFormFlow, runSubmitLoginFlow, runLoginFlow, runCancelLogoutFlow, runLogoutFlow };
