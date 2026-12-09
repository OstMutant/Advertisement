/* ── Header ──────────────────────────────────────────────────────────────────
 * Description: Generic helpers for the shared EntityActivityOverlay (open/close/restore) --
 *   domain-agnostic, driven by a caller-supplied open-button selector and breadcrumb "via" mode.
 * Usage: None -- a library only, required by spec files (see Input).
 * Uses: @playwright/test (expect).
 * Env: None.
 * Input: required directly by 02-marketplace-authentication-flow.spec.js, 03-marketplace-promotion-flow.spec.js,
 *   04-provider-profile-flow.spec.js, and 05-marketplace-advertisement-flow.spec.js, and
 *   indirectly by every other spec that goes through ./audit.flow, ./advertisement.flow,
 *   ./settings.flow, or ./user-management.flow, which each require this file internally.
 * Outputs: exports openEntityActivity, closeEntityActivity, restoreFromEntityActivity.
 * Returns: N/A
 * ──────────────────────────────────────────────────────────────────────────── */
const { expect } = require('@playwright/test');

/**
 * Opens the shared nested history overlay (EntityActivityOverlay) via a domain-specific icon
 * button selector (e.g. '.advertisement-history-button'). Returns the .entity-activity-list
 * locator scoped inside the nested overlay -- always the same DOM location regardless of domain,
 * since the overlay is a single global singleton, not nested inside the domain's own overlay.
 * Globals: none.
 * Arguments: see the @param lines below.
 * Outputs: none; clicks the open button and waits for the overlay to become visible.
 * Returns: the Locator of the entity-activity list inside the overlay.
 * @param {import('@playwright/test').Page} page
 * @param {string} openButtonSelector CSS selector for the domain-specific history icon button.
 * @returns {Promise<import('@playwright/test').Locator>} the entity-activity-list locator.
 */
async function openEntityActivity(page, openButtonSelector) {
  await page.locator(openButtonSelector).click();
  await page.locator('.entity-activity-overlay.overlay--visible').waitFor({ timeout: 8000 });
  return page.locator('.entity-activity-overlay .entity-activity-list');
}

/**
 * Closes the nested history overlay. `via: 'parent'` (default) and `via: 'x'` both go back to the
 * immediate opener (the still-open form underneath, never actually closed -- see
 * .claude/nav/adr-index.md). `via: 'outer'` clicks the first step in the breadcrumb
 * chain -- always the domain's list link, regardless of how many steps precede the immediate
 * parent -- and exits all the way out. Idempotent -- a no-op if the overlay is already closed, so
 * callers don't need to track whether an earlier step already closed it.
 * Globals: none.
 * Arguments: see the @param lines below.
 * Outputs: none; clicks the selected close control and waits for the overlay (and, for 'outer', the base overlay) to hide.
 * Returns: resolves when the overlay is closed or was already closed; throws on a timeout.
 * @param {import('@playwright/test').Page} page
 * @param {'parent'|'x'|'outer'} [via='parent']
 * @returns {Promise<void>}
 */
async function closeEntityActivity(page, via = 'parent') {
  const overlay = page.locator('.entity-activity-overlay.overlay--visible');
  if (!(await overlay.isVisible().catch(() => false))) return;
  const selector = {
    x: '.entity-activity-close-button',
    parent: '.entity-activity-breadcrumb-parent',
    outer: '.entity-activity-breadcrumb-step:first-child',
  }[via];
  await page.locator(selector).click();
  await overlay.waitFor({ state: 'hidden', timeout: 8000 });
  if (via === 'outer') {
    await page.locator('.base-overlay.overlay--visible').waitFor({ state: 'hidden', timeout: 8000 });
  }
}

/**
 * Clicks the nth (default first) restore button inside the open history overlay. Restoring only
 * stages the values into the parent form and closes the history overlay by itself -- callers still
 * need to click Save afterward, same two-step contract as before the tab-to-overlay redesign.
 * Globals: none.
 * Arguments: see the @param lines below.
 * Outputs: none; clicks the nth restore button and waits for the history overlay to hide.
 * Returns: resolves once the overlay is hidden; throws on a timeout.
 * @param {import('@playwright/test').Page} page
 * @param {number} [index=0]
 * @returns {Promise<void>}
 */
async function restoreFromEntityActivity(page, index = 0) {
  await page.locator('.entity-activity-overlay .entity-activity-list .entity-activity-restore-btn').nth(index).click();
  await page.locator('.entity-activity-overlay.overlay--visible').waitFor({ state: 'hidden', timeout: 8000 });
}

module.exports = { openEntityActivity, closeEntityActivity, restoreFromEntityActivity };
