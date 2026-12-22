/* ── Header ──────────────────────────────────────────────────────────────────
 * Description: Flow helpers for switching the app's UI locale via the header combobox, both
 *   unauthenticated (default-locale check, EN<->UK toggle) and logged-in.
 * Usage: None -- a library only, required by spec files (see Input).
 * Uses: @playwright/test (test), ../_helpers (screenshot).
 * Env: None.
 * Input: required by 01-marketplace-empty-flow.spec.js, 02-marketplace-authentication-flow.spec.js,
 *   03-marketplace-promotion-flow.spec.js.
 * Outputs: exports runOpenDefaultLocaleFlow, runSwitchToUkrainianFlow, runSwitchToEnglishFlow,
 *   runSwitchToUkrainianLoggedInFlow, runSwitchToEnglishLoggedInFlow.
 * Returns: N/A
 * ──────────────────────────────────────────────────────────────────────────── */
const { test } = require('@playwright/test');
const { screenshot } = require('../_helpers');

const LOCALE_SELECTOR_NAME = /^(Language|Мова)$/;

// Default locale: the Vaadin session locale, then the browser Accept-Language (headless Chromium sends en-US, so English).

async function switchLocale(page, expect, localeText, expectedTab) {
  await page.getByRole('combobox', { name: LOCALE_SELECTOR_NAME }).click();
  await page.getByRole('option', { name: localeText }).first().click();
  await expect(page.getByRole('tab', { name: expectedTab }).first()).toBeVisible({ timeout: 8000 });
}

/**
 * Verifies the app's default (unauthenticated) locale resolves to English and takes a screenshot.
 * @param {import('@playwright/test').Page} page
 * @param {import('@playwright/test').Expect} expect
 * @returns {Promise<void>}
 */
async function runOpenDefaultLocaleFlow(page, expect) {
  await test.step('Open the site as a visitor — the header and tabs are in English by default', async () => {
    await page.goto('/');
    await expect(page.getByRole('combobox', { name: LOCALE_SELECTOR_NAME })).toBeVisible({ timeout: 8000 });
    await expect(page.getByRole('tab', { name: 'Advertisements' }).first()).toBeVisible({ timeout: 8000 });
    await expect(page.getByRole('button', { name: 'Log In' }).first()).toBeVisible();
    await screenshot(page, 'lang-default-english');
  });
}

/**
 * Switches the UI locale from English to Ukrainian (unauthenticated) and takes a screenshot.
 * @param {import('@playwright/test').Page} page
 * @param {import('@playwright/test').Expect} expect
 * @returns {Promise<void>}
 */
async function runSwitchToUkrainianFlow(page, expect) {
  await test.step('Switch the site to Ukrainian — the header and tabs are in Ukrainian', async () => {
    await switchLocale(page, expect, /ukrainian|укр/i, 'Оголошення');
    await expect(page.getByRole('button', { name: 'Увійти' }).first()).toBeVisible();
    await screenshot(page, 'lang-switched-to-ukrainian');
  });
}

/**
 * Switches the UI locale from Ukrainian back to English (unauthenticated) and takes a screenshot.
 * @param {import('@playwright/test').Page} page
 * @param {import('@playwright/test').Expect} expect
 * @returns {Promise<void>}
 */
async function runSwitchToEnglishFlow(page, expect) {
  await test.step('Switch the site back to English — the header and tabs are in English', async () => {
    await switchLocale(page, expect, /english|англійська/i, 'Advertisements');
    await expect(page.getByRole('button', { name: 'Log In' }).first()).toBeVisible();
    await screenshot(page, 'lang-switched-back-to-english');
  });
}

/**
 * Switches the UI locale to Ukrainian while logged in and takes a screenshot.
 * @param {import('@playwright/test').Page} page
 * @param {import('@playwright/test').Expect} expect
 * @returns {Promise<void>}
 */
async function runSwitchToUkrainianLoggedInFlow(page, expect) {
  await test.step('Switch the signed-in site to Ukrainian — the tabs are in Ukrainian', async () => {
    await switchLocale(page, expect, /ukrainian|укр/i, 'Оголошення');
    await screenshot(page, 'lang-signed-in-switched-to-ukrainian');
  });
}

/**
 * Switches the UI locale to English while logged in and takes a screenshot.
 * @param {import('@playwright/test').Page} page
 * @param {import('@playwright/test').Expect} expect
 * @returns {Promise<void>}
 */
async function runSwitchToEnglishLoggedInFlow(page, expect) {
  await test.step('Switch the signed-in site to English — the tabs are in English', async () => {
    await switchLocale(page, expect, /english|англійська/i, 'Advertisements');
    await screenshot(page, 'lang-signed-in-switched-to-english');
  });
}

module.exports = { runOpenDefaultLocaleFlow, runSwitchToUkrainianFlow, runSwitchToEnglishFlow, runSwitchToUkrainianLoggedInFlow, runSwitchToEnglishLoggedInFlow };
