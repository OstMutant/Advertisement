/* ── Header ──────────────────────────────────────────────────────────────────
 * Description: Shared Playwright test library -- test-user fixtures, media constants, overlay/
 *   notification wait helpers, a screenshot helper gated on PW_SCREENSHOTS, single-value field
 *   assertions for cards/overlays, field presence/absence/vertical-order assertions,
 *   computed-style/geometry assertions, and a writer and a buffer builder of small seeded PNG images. Required by most spec files
 *   and flow files of this suite.
 * Usage: None -- a library only, never run directly.
 * Uses: @playwright/test (test, expect), Node's fs and zlib modules.
 * Env: PW_SCREENSHOTS -- when unset/falsy, screenshot() is a no-op; when set, it attaches a
 *   full-page-false PNG screenshot to the current test's report. ADMIN_EMAIL, ADMIN_PASSWORD -- override
 *   the e-mail and password of TEST_USERS.adminEn.
 * Input: None.
 * Outputs: exports test, expect, TEST_USERS, YT_URL, stubYoutubeEmbed, accountOverlay, waitForOverlayClosed,
 *   closeOverlay, visibleOverlay, breadcrumb, breadcrumbBack, closeButton, cancelButton, notification, paginationCount, closeNotification, dismissNotification, assertInSitemap, screenshot, writeAvatarPng, avatarPngBuffer, assertCardHasText, assertOverlayHasText,
 *   assertComputedColor, assertRightAligned, assertAbsent, assertVerticalOrder, isBehindIngress, overlayCardHeader, categoryChips, cityChips, isoDayFromNow. TEST_USERS holds only
 *   adminEn -- admin.en@example.com, ADMIN, en, password "password" (ADMIN_EMAIL and ADMIN_PASSWORD
 *   override the e-mail and password) -- the administrator the application creates once on an empty
 *   database, logged in by the setup project; every other account is created by the fixtures in ./_fixtures.
 * Returns: N/A
 * ──────────────────────────────────────────────────────────────────────────── */
const fs   = require('fs');
const zlib = require('zlib');
const { test, expect } = require('@playwright/test');

// ── Test users ────────────────────────────────────────────────────────────────

const TEST_USERS = {
  adminEn: { name: 'Administrator', email: process.env.ADMIN_EMAIL || 'admin.en@example.com', role: 'ADMIN', locale: 'en', password: process.env.ADMIN_PASSWORD || 'password' },
};

// ── Date helpers ──────────────────────────────────────────────────────────────

// The ISO calendar date (UTC) the given number of days from now; a negative offset is in the past.
const isoDayFromNow = offset => new Date(Date.now() + offset * 86400000).toISOString().slice(0, 10);

// ── Media constants ───────────────────────────────────────────────────────────

const YT_URL = 'https://www.youtube.com/watch?v=dQw4w9WgXcQ';

/**
 * Routes the YouTube embed URL pattern to a minimal fixture response, so lightbox/video tests
 * don't depend on YouTube actually being reachable from wherever Playwright runs.
 * @param {import('@playwright/test').Page} page
 * @returns {Promise<void>}
 */
async function stubYoutubeEmbed(page) {
  await page.route('https://www.youtube.com/embed/**', route =>
    route.fulfill({ status: 200, contentType: 'text/html', body: '<!doctype html><html><body></body></html>' })
  );
}

// ── Overlay helpers ───────────────────────────────────────────────────────────

/**
 * Waits until the currently-visible base overlay is hidden.
 * @param {import('@playwright/test').Page} page
 * @param {number} [timeout=10000]
 * @returns {Promise<void>}
 */
async function waitForOverlayClosed(page, timeout = 10000) {
  await visibleOverlay(page).waitFor({ state: 'hidden', timeout });
}

/**
 * Clicks the breadcrumb back button on the currently-visible overlay and waits for it to close.
 * @param {import('@playwright/test').Page} page
 * @returns {Promise<void>}
 */
async function closeOverlay(page) {
  // Closes the overlay on screen and waits for that very overlay to hide, so the base overlay under a nested one may stay open.
  const overlay = visibleOverlay(page);
  const overlayId = await overlay.getAttribute('data-testid');
  await breadcrumbBack(overlay).click();
  await expect(page.getByTestId(overlayId)).toBeHidden();
}

// ── Notification helpers ──────────────────────────────────────────────────────

/**
 * The notifications shown by the application, one per toast, found by the test id of their content; not
 * getByRole('alert'), which Vaadin sets on every toast card and which also matches field error messages.
 * @param {import('@playwright/test').Page | import('@playwright/test').Locator} scope
 * @returns {import('@playwright/test').Locator}
 */
function notification(scope) {
  return scope.getByTestId(/^notification-(success|error)$/);
}

// ── Pagination helpers ────────────────────────────────────────────────────────

/**
 * The pagination count text ("1–5 of 7") inside the scope, found by its "Record count" name; hidden copies of stacked views are not matched.
 * @param {import('@playwright/test').Page | import('@playwright/test').Locator} scope
 * @returns {import('@playwright/test').Locator}
 */
function paginationCount(scope) {
  return scope.getByRole('status', { name: /^(Record count|Кількість записів)$/ });
}

/**
 * Dismisses every currently-stacked Vaadin notification card, one at a time.
 * @param {import('@playwright/test').Page} page
 * @returns {Promise<void>}
 */
async function closeNotification(page) {
  const cards = notification(page);
  const closeButtons = cards.getByRole('button', { name: /^(Close|Закрити)$/ });
  // a card in its exit animation is still counted but has no button, so a short click timeout lets the block retry instead of hanging
  await expect(async () => {
    while (await closeButtons.count() > 0) {
      const remaining = await cards.count();
      await closeButtons.first().click({ timeout: 2000 });
      await expect(cards).not.toHaveCount(remaining, { timeout: 2000 });
    }
    await expect(cards).toHaveCount(0, { timeout: 1000 });
  }).toPass({ timeout: 15_000 });
}

/**
 * Waits for a notification (the first one containing the text, when given) and dismisses every notification on screen.
 * @param {import('@playwright/test').Page} page
 * @param {string | RegExp} [text] text the notification must contain.
 * @returns {Promise<void>}
 */
async function dismissNotification(page, text) {
  const toasts = text ? notification(page).filter({ hasText: text }) : notification(page);
  await expect(toasts.first()).toBeVisible();
  await closeNotification(page);
}

/**
 * Asserts the application's sitemap.xml is valid XML and lists the given path.
 * @param {import('@playwright/test').Page} page
 * @param {string} path the path of the entity, e.g. /ads/12.
 * @returns {Promise<void>}
 */
async function assertInSitemap(page, path) {
  const response = await page.request.get('/sitemap.xml');
  expect(response.ok()).toBeTruthy();
  expect(response.headers()['content-type']).toContain('xml');
  const body = await response.text();
  expect(body).toContain('<urlset');
  expect(body).toContain(`${path}</loc>`);
}

// ── Screenshot helper ─────────────────────────────────────────────────────────

/**
 * Attaches a full-page-false PNG screenshot to the current test's report, gated on PW_SCREENSHOTS.
 * @param {import('@playwright/test').Page} page
 * @param {string} name attachment name shown in the HTML report.
 * @param {import('@playwright/test').Locator} [locator] single element scrolled into view before the shot.
 * @returns {Promise<void>}
 */
async function screenshot(page, name, locator) {
  if (!process.env.PW_SCREENSHOTS) return;
  if (locator) await locator.scrollIntoViewIfNeeded();
  const buffer = await page.screenshot({ fullPage: false, animations: 'disabled' });
  await test.info().attach(name, { body: buffer, contentType: 'image/png' });
}

// ── Single-value field assertions (card / view overlay) ───────────────────────

/**
 * Asserts a card's child element is visible and contains (or equals) the expected text.
 * @param {import('@playwright/test').Page} page
 * @param {import('@playwright/test').Expect} expect
 * @param {import('@playwright/test').Locator} el the card's child element to check.
 * @param {string} expectedText
 * @param {string} [screenshotName] when set, takes a screenshot after the assertion passes.
 * @param {boolean} [exact=false] use toHaveText (exact) instead of toContainText.
 * @returns {Promise<void>}
 */
async function assertCardHasText(page, expect, el, expectedText, screenshotName, exact = false) {
  await expect(el).toBeVisible();
  if (exact) await expect(el).toHaveText(expectedText);
  else await expect(el).toContainText(expectedText);
  if (screenshotName) await screenshot(page, screenshotName, el);
}

/**
 * Asserts an overlay's child element is visible and contains (or equals) the expected text.
 * @param {import('@playwright/test').Page} page
 * @param {import('@playwright/test').Expect} expect
 * @param {import('@playwright/test').Locator} target the overlay's child element to check.
 * @param {string} expectedText
 * @param {string} [screenshotName] when set, takes a screenshot after the assertion passes.
 * @param {boolean} [exact=false] use toHaveText + a non-filtered locator instead of hasText-filtered.
 * @returns {Promise<void>}
 */
async function assertOverlayHasText(page, expect, target, expectedText, screenshotName, exact = false) {
  const el = exact ? target : target.filter({ hasText: expectedText });
  if (exact) await expect(el).toHaveText(expectedText);
  else await expect(el).toBeVisible();
  if (screenshotName) await screenshot(page, screenshotName, el);
}

// ── Computed style assertion (proves a CSS rule actually resolved, not just that a class is present) ──

/**
 * Asserts an element's computed CSS property value equals the expected value.
 * @param {import('@playwright/test').Expect} expect
 * @param {import('@playwright/test').Locator} locator
 * @param {string} cssProperty getComputedStyle property name (e.g. 'color').
 * @param {string} expectedRgb expected resolved value (e.g. an 'rgb(...)' string).
 * @returns {Promise<void>}
 */
async function assertComputedColor(expect, locator, cssProperty, expectedRgb) {
  const actual = await locator.evaluate((el, prop) => getComputedStyle(el)[prop], cssProperty);
  expect(actual, `expected ${cssProperty} to be ${expectedRgb}, got ${actual}`).toBe(expectedRgb);
}

// ── Geometry assertion (proves an element is actually flush against its container's right edge) ──

/**
 * Asserts an element's right edge sits within tolerance of its container's right edge.
 * @param {import('@playwright/test').Expect} expect
 * @param {import('@playwright/test').Locator} elementLocator
 * @param {import('@playwright/test').Locator} containerLocator
 * @param {number} [toleranceInPx=3]
 * @returns {Promise<void>}
 */
async function assertRightAligned(expect, elementLocator, containerLocator, toleranceInPx = 3) {
  const elBox = await elementLocator.boundingBox();
  const containerBox = await containerLocator.boundingBox();
  expect(elBox, 'element must have a bounding box').not.toBeNull();
  expect(containerBox, 'container must have a bounding box').not.toBeNull();
  const gap = containerBox.x + containerBox.width - (elBox.x + elBox.width);
  expect(gap, `expected element's right edge within ${toleranceInPx}px of container's right edge, gap was ${gap}px`).toBeLessThanOrEqual(toleranceInPx);
}

// ── Field presence / absence / vertical-order assertions ──────────────────────

/**
 * Asserts `field` matches no element -- for optional fields that must not render at all when
 * they have no value.
 * @param {import('@playwright/test').Expect} expect
 * @param {import('@playwright/test').Locator} field
 * @returns {Promise<void>}
 */
async function assertAbsent(expect, field) {
  await expect(field).toHaveCount(0);
}

/**
 * Asserts the given fields render top-to-bottom, in the given order.
 * Every field must be visible; each must start at or below the previous one.
 * @param {import('@playwright/test').Page} page
 * @param {import('@playwright/test').Expect} expect
 * @param {import('@playwright/test').Locator[]} fields in expected top-to-bottom order.
 * @param {string} [screenshotName] when set, takes a screenshot of the last field once every field checks out.
 * @returns {Promise<void>}
 */
async function assertVerticalOrder(page, expect, fields, screenshotName) {
  let prevTop = -Infinity;
  let prevName = 'top of container';
  let last;
  for (const field of fields) {
    const loc = field.first();
    const name = String(field);
    await expect(loc, `${name} is visible`).toBeVisible();
    const box = await loc.boundingBox();
    expect(box, `${name} has a bounding box`).not.toBeNull();
    expect(box.y, `${name} renders below ${prevName}`).toBeGreaterThanOrEqual(prevTop - 1);
    prevTop = box.y;
    prevName = name;
    last = loc;
  }
  if (screenshotName) await screenshot(page, screenshotName, last);
}

// ── Image helper ──────────────────────────────────────────────────────────────

function pngChunk(type, data) {
  const length = Buffer.alloc(4);
  length.writeUInt32BE(data.length);
  const body = Buffer.concat([Buffer.from(type, 'ascii'), data]);
  const crc = Buffer.alloc(4);
  crc.writeUInt32BE(zlib.crc32(body));
  return Buffer.concat([length, body, crc]);
}

/**
 * A small valid PNG whose colour is derived from the seed, so different seeds give different images
 * and no test depends on an image service being reachable.
 * @param {string} seed any text; the same seed always gives the same image.
 * @returns {Buffer}
 */
function avatarPngBuffer(seed) {
  const size = 64;
  let hash = 0;
  for (const ch of seed) hash = (hash * 31 + ch.charCodeAt(0)) >>> 0;
  const pixel = Buffer.from([hash & 0xff, (hash >>> 8) & 0xff, (hash >>> 16) & 0xff]);
  const header = Buffer.alloc(13);
  header.writeUInt32BE(size, 0);
  header.writeUInt32BE(size, 4);
  header[8] = 8; // bit depth
  header[9] = 2; // colour type: RGB
  // eslint-disable-next-line playwright/missing-playwright-await -- Array.fill, not a locator
  const row = Buffer.concat([Buffer.from([0]), ...Array(size).fill(pixel)]);
  // eslint-disable-next-line playwright/missing-playwright-await -- Array.fill, not a locator
  const pixels = zlib.deflateSync(Buffer.concat(Array(size).fill(row)));
  const signature = Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]);
  return Buffer.concat([signature, pngChunk('IHDR', header), pngChunk('IDAT', pixels), pngChunk('IEND', Buffer.alloc(0))]);
}

/**
 * Writes the PNG of avatarPngBuffer to a local file.
 * @param {string} seed any text; the same seed always gives the same file.
 * @param {string} dest local file path to write to.
 * @returns {void}
 */
function writeAvatarPng(seed, dest) {
  fs.writeFileSync(dest, avatarPngBuffer(seed));
}

/**
 * The account overlay container; the one place its test id is spelled out.
 * @param {import('@playwright/test').Page} page
 * @returns {import('@playwright/test').Locator}
 */
function accountOverlay(page) {
  return page.getByTestId('account-overlay');
}

/**
 * Whether a response came through the cluster's ingress, which marks its answers with the advertisement-instance cookie and replaces the forwarded headers a client sends.
 * @param {import('@playwright/test').APIResponse} response
 * @returns {boolean}
 */
function isBehindIngress(response) {
  return response.headersArray().some(header => header.value.startsWith('advertisement-instance='));
}

/**
 * The overlay that is currently visible, inside the given scope; the test id of every overlay ends with -overlay.
 * @param {import('@playwright/test').Page | import('@playwright/test').Locator} scope
 * @returns {import('@playwright/test').Locator}
 */
function visibleOverlay(scope) {
  return scope.getByTestId(/-overlay$/).filter({ visible: true });
}

/**
 * The category chip list, inside the given scope.
 * @param {import('@playwright/test').Page | import('@playwright/test').Locator} scope
 * @returns {import('@playwright/test').Locator}
 */
function categoryChips(scope) {
  return scope.getByRole('list', { name: 'Categories' });
}

/**
 * The city chip list, inside the given scope.
 * @param {import('@playwright/test').Page | import('@playwright/test').Locator} scope
 * @returns {import('@playwright/test').Locator}
 */
function cityChips(scope) {
  return scope.getByRole('list', { name: 'City' });
}

/**
 * The level-3 heading of an overlay card with the given name, inside the given scope.
 * @param {import('@playwright/test').Page | import('@playwright/test').Locator} scope
 * @param {string | RegExp} name accessible name of the heading.
 * @returns {import('@playwright/test').Locator}
 */
function overlayCardHeader(scope, name) {
  return scope.getByRole('heading', { level: 3, name });
}

/**
 * The breadcrumb navigation of an overlay, inside the given scope.
 * @param {import('@playwright/test').Page | import('@playwright/test').Locator} scope
 * @returns {import('@playwright/test').Locator}
 */
function breadcrumb(scope) {
  return scope.getByRole('navigation', { name: /^(Breadcrumb|Навігаційний ланцюжок)$/ });
}

/**
 * The clickable breadcrumb segments of an overlay (not the current page), inside the given scope.
 * @param {import('@playwright/test').Page | import('@playwright/test').Locator} scope
 * @returns {import('@playwright/test').Locator}
 */
function breadcrumbBack(scope) {
  return breadcrumb(scope).getByRole('button');
}

/**
 * The header button that closes an overlay in view mode, inside the given scope.
 * @param {import('@playwright/test').Page | import('@playwright/test').Locator} scope
 * @returns {import('@playwright/test').Locator}
 */
function closeButton(scope) {
  return scope.getByTestId('overlay-header-actions').getByRole('button', { name: /^(Close|Закрити)$/ });
}

/**
 * The header button that cancels editing in an overlay form, inside the given scope.
 * @param {import('@playwright/test').Page | import('@playwright/test').Locator} scope
 * @returns {import('@playwright/test').Locator}
 */
function cancelButton(scope) {
  return scope.getByTestId('overlay-header-actions').getByRole('button', { name: /^(Cancel|Скасувати)$/ });
}

module.exports = {
  test, expect,
  TEST_USERS, YT_URL, stubYoutubeEmbed,
  accountOverlay,
  waitForOverlayClosed, closeOverlay,
  closeButton, cancelButton,
  notification, paginationCount,
  closeNotification, dismissNotification, assertInSitemap,
  screenshot, writeAvatarPng, avatarPngBuffer,
  assertCardHasText, assertOverlayHasText, assertComputedColor, assertRightAligned,
  assertAbsent, assertVerticalOrder,
  isBehindIngress,
  visibleOverlay, breadcrumb, breadcrumbBack, overlayCardHeader, categoryChips, cityChips,
  isoDayFromNow,
};
