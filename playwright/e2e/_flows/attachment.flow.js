/* ── Header ──────────────────────────────────────────────────────────────────
 * Description: Locators of the card lightbox -- the dialog named by its title and, inside it, the
 *   close and next buttons, the thumbnail buttons of the strip, the embed iframe and the video.
 *   Every lookup starts at the dialog, so a closed lightbox that is still in the page never matches. The full-screen lightbox of a single attachment is a dialog with the same name, so the same locators serve it. The dialog host has no box, so a test checks that the lightbox is open or closed through the visible close button inside it.
 * Usage: None -- a library only, required by spec files (see Input).
 * Uses: None.
 * Env: None.
 * Input: required directly by 05-marketplace-advertisement-flow.spec.js, and by
 *   advertisement.flow.js (lightboxClose, lightboxNext, lightboxThumb, lightboxVideo, lightboxVideoWrapper),
 *   which is itself required by that same spec file.
 * Outputs: exports lightbox, lightboxClose, lightboxNext, lightboxThumb, lightboxThumbs,
 *   lightboxIframe, lightboxVideo, lightboxVideoWrapper.
 * Returns: N/A
 * ──────────────────────────────────────────────────────────────────────────── */

const LIGHTBOX_NAME = /^(Media viewer|Перегляд медіа)$/;
const LIGHTBOX_STRIP_NAME = /^(Attachments|Вкладення)$/;

/**
 * The open lightbox dialog.
 * @param {import('@playwright/test').Page} page
 * @returns {import('@playwright/test').Locator}
 */
const lightbox = (page) => page.getByRole('dialog', { name: LIGHTBOX_NAME });

/**
 * The close button of the lightbox.
 * @param {import('@playwright/test').Page} page
 * @returns {import('@playwright/test').Locator}
 */
const lightboxClose = (page) => lightbox(page).getByRole('button', { name: /^(Close|Закрити)$/ });

/**
 * The next-item button of the lightbox.
 * @param {import('@playwright/test').Page} page
 * @returns {import('@playwright/test').Locator}
 */
const lightboxNext = (page) => lightbox(page).getByRole('button', { name: /^(Next|Наступний)$/ });

/**
 * The thumbnail buttons of the lightbox strip.
 * @param {import('@playwright/test').Page} page
 * @returns {import('@playwright/test').Locator}
 */
const lightboxThumbs = (page) => lightbox(page).getByRole('group', { name: LIGHTBOX_STRIP_NAME }).getByRole('button');

/**
 * The thumbnail button at the given index of the strip.
 * @param {import('@playwright/test').Page} page
 * @param {number} index zero-based position in the strip.
 * @returns {import('@playwright/test').Locator}
 */
const lightboxThumb = (page, index) => lightboxThumbs(page).nth(index);

/**
 * The embed iframe of the lightbox.
 * @param {import('@playwright/test').Page} page
 * @returns {import('@playwright/test').Locator}
 */
const lightboxIframe = (page) => lightbox(page).getByTestId('lightbox-iframe');

/**
 * The video element of the lightbox.
 * @param {import('@playwright/test').Page} page
 * @returns {import('@playwright/test').Locator}
 */
const lightboxVideo = (page) => lightbox(page).getByTestId('lightbox-video');

/**
 * The wrapper of the video element, visible only while an uploaded video is shown.
 * @param {import('@playwright/test').Page} page
 * @returns {import('@playwright/test').Locator}
 */
const lightboxVideoWrapper = (page) => lightbox(page).getByTestId('card-lightbox-video-wrapper');

module.exports = {
  lightbox, lightboxClose, lightboxNext,
  lightboxThumb, lightboxThumbs,
  lightboxIframe, lightboxVideo, lightboxVideoWrapper,
};
