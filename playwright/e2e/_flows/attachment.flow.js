/* ── Header ──────────────────────────────────────────────────────────────────
 * Description: Locators of the media viewer -- the dialog named by its title and, inside it, the
 *   close and next buttons, the slide at a position, the thumbnail buttons of the strip, the play button of an embed, the embed iframe and the video.
 *   Every lookup starts at the dialog, so a closed viewer that is still in the page never matches. The dialog is a native dialog with a box, so a test checks that the viewer is open or closed on the dialog itself.
 * Usage: None -- a library only, required by spec files (see Input).
 * Uses: None.
 * Env: None.
 * Input: required directly by 05-marketplace-advertisement-flow.spec.js, and by
 *   advertisement.flow.js (lightboxClose, lightboxNext, lightboxThumb, lightboxVideo, lightboxSlide),
 *   which is itself required by that same spec file.
 * Outputs: exports lightbox, lightboxClose, lightboxNext, lightboxThumb, lightboxThumbs,
 *   lightboxIframe, lightboxVideo, lightboxPlay, lightboxSlide.
 * Returns: N/A
 * ──────────────────────────────────────────────────────────────────────────── */

const LIGHTBOX_NAME = /^(Media viewer|Перегляд медіа)$/;
const LIGHTBOX_STRIP_NAME = /^(Attachments|Вкладення)$/;

/**
 * The media viewer dialog.
 * @param {import('@playwright/test').Page} page
 * @returns {import('@playwright/test').Locator}
 */
const lightbox = (page) => page.getByRole('dialog', { name: LIGHTBOX_NAME });

/**
 * The close button of the viewer.
 * @param {import('@playwright/test').Page} page
 * @returns {import('@playwright/test').Locator}
 */
const lightboxClose = (page) => lightbox(page).getByRole('button', { name: /^(Close|Закрити)$/ });

/**
 * The next-item button of the viewer.
 * @param {import('@playwright/test').Page} page
 * @returns {import('@playwright/test').Locator}
 */
const lightboxNext = (page) => lightbox(page).getByRole('button', { name: /^(Next|Наступний)$/ });

/**
 * The thumbnail buttons of the viewer strip.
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
 * The embed iframe of the viewer.
 * @param {import('@playwright/test').Page} page
 * @returns {import('@playwright/test').Locator}
 */
const lightboxIframe = (page) => lightbox(page).getByTestId('lightbox-iframe');

/**
 * The video element of the viewer.
 * @param {import('@playwright/test').Page} page
 * @returns {import('@playwright/test').Locator}
 */
const lightboxVideo = (page) => lightbox(page).getByTestId('lightbox-video');

/**
 * The slide at the given position; hidden slides are inert but still found by role, so a control is looked up inside its slide.
 * @param {import('@playwright/test').Page} page
 * @param {number} n one-based position of the item.
 * @returns {import('@playwright/test').Locator}
 */
const lightboxSlide = (page, n) => lightbox(page).getByRole('group', { name: new RegExp(`^${n} (of|з) \\d+$`) });

/**
 * The play button of an embedded clip, shown until the clip is started.
 * @param {import('@playwright/test').Page} page
 * @param {number} n one-based position of the clip's slide.
 * @returns {import('@playwright/test').Locator}
 */
const lightboxPlay = (page, n) => lightboxSlide(page, n).getByRole('button', { name: /^(Play video|Відтворити відео): / });

module.exports = {
  lightbox, lightboxClose, lightboxNext, lightboxSlide,
  lightboxThumb, lightboxThumbs,
  lightboxIframe, lightboxVideo, lightboxPlay,
};
