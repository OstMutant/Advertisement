/* ── Header ──────────────────────────────────────────────────────────────────
 * Description: Flow helpers for the Settings overlay -- changing/reading pagination page sizes
 *   (one saved and the overlay closed, or several with an optional moderation size), a thin Settings-specific wrapper around
 *   the shared entity-activity history overlay helpers, and a by-label locator for each page size field.
 * Usage: None -- a library only, required by spec files (see Input).
 * Uses: @playwright/test (expect), ../_helpers (closeNotification), ./entity-activity.flow (openEntityActivity, closeEntityActivity,
 *   restoreFromEntityActivity).
 * Env: None.
 * Input: required directly by 03-marketplace-promotion-flow.spec.js, 04-provider-profile-flow.spec.js
 *   and 06-seed-filter-sort-pagination.spec.js, and indirectly by every spec that goes through ./audit.flow.
 * Outputs: exports setPageSize, changePageSizes, saveAdsPageSizeAgain, openHistory, closeHistory,
 *   restoreLatestFromActivity, getPageSizes, pageSizeField, PAGE_SIZE_LABELS.
 * Returns: N/A
 * ──────────────────────────────────────────────────────────────────────────── */
const { expect } = require('@playwright/test');
const { closeNotification } = require('../_helpers');
const { openEntityActivity, closeEntityActivity, restoreFromEntityActivity } = require('./entity-activity.flow');

const PAGE_SIZE_LABELS = {
  ads:              /ads per page|оголошень на сторінці/i,
  providerProfiles: /provider profiles per page|постачальників на сторінку/i,
  feedback:         /feedback entries per page|відгуків на сторінці/i,
  users:            /users per page|користувачів на сторінці/i,
  timeline:         /timeline entries per page|подій на сторінці/i,
  moderation:       /moderation queue items per page|елементів черги модерації на сторінці/i,
  taxon:            /categories and cities per page|категорій і міст на сторінці/i,
};

/**
 * The currently visible overlay of the page.
 * @param {import('@playwright/test').Page} page
 * @returns {import('@playwright/test').Locator}
 */
function visibleOverlay(page) {
  return page.locator('.base-overlay.overlay--visible');
}

/**
 * Locates one page size field of the open Settings overlay by its label. The users, timeline, moderation and
 * categories-and-cities fields exist only for privileged actors.
 * @param {import('@playwright/test').Page} page
 * @param {'ads'|'providerProfiles'|'feedback'|'users'|'timeline'|'moderation'|'taxon'} key
 * @returns {import('@playwright/test').Locator} the field's number input.
 */
function pageSizeField(page, key) {
  return page.locator('.settings-overlay-content').getByRole('spinbutton', { name: PAGE_SIZE_LABELS[key] });
}

/**
 * Opens the Settings overlay, sets the ads, provider profiles and users page sizes (and the moderation size when given), and saves.
 * @param {import('@playwright/test').Page} page
 * @param {number} adsSize advertisements page size.
 * @param {number} providerProfilesSize provider profiles page size.
 * @param {number} usersSize users page size.
 * @param {number} [moderationSize] moderation queue page size (privileged actors only).
 * @returns {Promise<void>}
 */
async function changePageSizes(page, adsSize, providerProfilesSize, usersSize, moderationSize) {
  await page.getByRole('button', { name: /^(settings|налаштування)$/i }).click();
  await visibleOverlay(page).waitFor({ timeout: 5000 });
  const adsInput        = pageSizeField(page, 'ads');
  const providersInput  = pageSizeField(page, 'providerProfiles');
  const usersInput      = pageSizeField(page, 'users');
  const moderationInput = pageSizeField(page, 'moderation');
  await adsInput.click({ clickCount: 3 });
  await adsInput.fill(String(adsSize));
  await providersInput.click({ clickCount: 3 });
  await providersInput.fill(String(providerProfilesSize));
  await usersInput.click({ clickCount: 3 });
  await usersInput.fill(String(usersSize));
  if (moderationSize !== undefined) {
    await moderationInput.click({ clickCount: 3 });
    await moderationInput.fill(String(moderationSize));
  }
  await visibleOverlay(page).getByRole('button', { name: /зберегти|save/i }).click();
}

/**
 * Opens the Settings overlay, saves one page size and closes the overlay again.
 * @param {import('@playwright/test').Page} page
 * @param {'ads'|'providerProfiles'|'feedback'|'users'|'timeline'|'moderation'|'taxon'} key
 * @param {number} size
 * @returns {Promise<number>} the size the field held before.
 */
async function setPageSize(page, key, size) {
  await page.getByRole('button', { name: /^(settings|налаштування)$/i }).click();
  const settings = visibleOverlay(page);
  await settings.waitFor({ timeout: 5000 });
  const field = pageSizeField(page, key);
  const previous = parseInt(await field.inputValue(), 10);
  await field.click({ clickCount: 3 });
  await field.fill(String(size));
  await settings.getByRole('button', { name: /зберегти|save/i }).click();
  await closeNotification(page);
  await settings.locator('.overlay__breadcrumb-back').click();
  await settings.waitFor({ state: 'hidden', timeout: 5000 });
  return previous;
}

/**
 * Saves a new advertisements page size in the already open Settings overlay and waits until the save settled
 * (the Save button turns disabled again), so a repeated save without closing the overlay is exercised.
 * @param {import('@playwright/test').Page} page
 * @param {number} adsSize advertisements page size.
 * @returns {Promise<void>}
 */
async function saveAdsPageSizeAgain(page, adsSize) {
  const adsInput = pageSizeField(page, 'ads');
  await adsInput.click({ clickCount: 3 });
  await adsInput.fill(String(adsSize));
  const saveButton = visibleOverlay(page).getByRole('button', { name: /зберегти|save/i });
  await expect(saveButton).toBeEnabled({ timeout: 5000 });
  await saveButton.click();
  await expect(saveButton).toBeDisabled({ timeout: 5000 });
}

/**
 * Opens the Settings history overlay -- thin Settings-specific wrapper over the shared
 * entity-activity helper (Settings uses the same EntityActivityOverlay as every other domain now).
 * @param {import('@playwright/test').Page} page
 * @returns {Promise<import('@playwright/test').Locator>} the entity-activity-list locator.
 */
async function openHistory(page) {
  return openEntityActivity(page, '.settings-history-button');
}

/**
 * Closes the history overlay. `via: 'settings'` (default) and `via: 'x'` both go back to
 * Settings; `via: 'home'` exits all the way out. Maps onto the shared helper's generic
 * 'parent'/'x'/'outer'.
 * @param {import('@playwright/test').Page} page
 * @param {'settings'|'x'|'home'} [via='settings']
 * @returns {Promise<void>}
 */
async function closeHistory(page, via = 'settings') {
  const mapped = { settings: 'parent', x: 'x', home: 'outer' }[via];
  await closeEntityActivity(page, mapped);
}

/**
 * Restores the first history entry, then saves the staged values -- same two-step contract as
 * the underlying shared helper.
 * @param {import('@playwright/test').Page} page
 * @returns {Promise<void>}
 */
async function restoreLatestFromActivity(page) {
  await restoreFromEntityActivity(page);
  const saveButton = visibleOverlay(page).getByRole('button', { name: /зберегти|save/i });
  await expect(saveButton).toBeEnabled({ timeout: 5000 });
  await saveButton.click();
}

/**
 * Opens the Settings overlay, reads the ads, provider profiles, users and moderation page size fields, closes the overlay, and returns them.
 * @param {import('@playwright/test').Page} page
 * @returns {Promise<{adsPageSize: number, providerProfilesPageSize: number, usersPageSize: number, moderationPageSize: number}>}
 */
async function getPageSizes(page) {
  await page.getByRole('button', { name: /^(settings|налаштування)$/i }).click();
  await visibleOverlay(page).waitFor({ timeout: 5000 });
  const sizeOf = key => pageSizeField(page, key).inputValue();
  const adsPageSize             = parseInt(await sizeOf('ads'), 10);
  const providerProfilesPageSize = parseInt(await sizeOf('providerProfiles'), 10);
  const usersPageSize            = parseInt(await sizeOf('users'), 10);
  const moderationPageSize       = parseInt(await sizeOf('moderation'), 10);
  await page.locator('.base-overlay.overlay--visible .overlay__breadcrumb-back').click();
  await visibleOverlay(page).waitFor({ state: 'hidden', timeout: 5000 });
  return { adsPageSize, providerProfilesPageSize, usersPageSize, moderationPageSize };
}

module.exports = { setPageSize, changePageSizes, saveAdsPageSizeAgain, openHistory, closeHistory, restoreLatestFromActivity, getPageSizes, pageSizeField, PAGE_SIZE_LABELS };
