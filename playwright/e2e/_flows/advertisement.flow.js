/* ── Header ──────────────────────────────────────────────────────────────────
 * Description: The main advertisement CRUD/lifecycle flow library -- card and overlay lookups,
 *   ad-kind selection and its badge/border-color assertions, gallery/lightbox helpers, rich-text
 *   (Quill) formatting helpers, and the five top-level flows this suite runs against an
 *   advertisement: create (with discard, a title of only spaces refused under the field, media
 *   upload, category/city/ad-kind, and a single history entry with no restore button),
 *   edit (discard, text and media edits with activity-diff assertions, rich-text formatting),
 *   field edit (category, city and ad-kind, each with its activity diff), restore from a past
 *   version, and a cross-user media replace scenario.
 * Usage: None -- a library only, required by spec files (see Input).
 * Uses: Node's fs module; ../_helpers (test, screenshot, writeAvatarPng, closeNotification,
 *   assertCardHasText, assertOverlayHasText, assertComputedColor, assertRightAligned, YT_URL, visibleOverlay,
 *   breadcrumbBack, cancelButton, overlayCardHeader);
 *   ./attachment.flow, ./category.flow, ./city.flow, ./entity-activity.flow, ./advertisement-filter.flow.
 * Env: None.
 * Input: required by 03-marketplace-promotion-flow.spec.js (cardByTitle, openCardOverlay,
 *   switchToEditMode, openActivityTab, closeOverlayToList, advertisementOverlay), 04-provider-profile-flow.spec.js
 *   (openCardOverlay, advertisementOverlay, contactPhoneButton), 05-marketplace-advertisement-flow.spec.js (setUploadFiles, MINIMAL_WEBM,
 *   assertRichTextShownAsPlainText, runCreateAdvertisementFlow, runEditAdvertisementFlow, runEditAdvertisementFieldsFlow,
 *   runRestoreAdvertisementFlow, runCrossUserMediaReplaceFlow, cardByTitle, cardThumbnail, openCardOverlay,
 *   switchToEditMode, openActivityTab, saveAndWaitForIdle, closeOverlayToList, deleteAllGalleryItems, galleryItem,
 *   galleryOpenButton, uploadButton, addGalleryVideo, advertisementOverlay, quillEditor, adKindBadge)
 *   and 07-marketplace-delete-flow.spec.js (runCreateAdvertisementFlow, cardByTitle, verifyCardInList).
 * Outputs: exports setUploadFiles, MINIMAL_WEBM, assertRichTextShownAsPlainText,
 *   runCreateAdvertisementFlow, runEditAdvertisementFlow, runEditAdvertisementFieldsFlow, runRestoreAdvertisementFlow, runCrossUserMediaReplaceFlow,
 *   cardByTitle, cardThumbnail, verifyCardInList, openCardOverlay, switchToEditMode, openActivityTab, saveAndWaitForIdle,
 *   closeOverlayToList, deleteAllGalleryItems, addGalleryVideo, and the locators galleryItem, galleryOpenButton, uploadButton,
 *   advertisementOverlay, quillEditor, contactPhoneButton, adKindBadge.
 * Returns: N/A
 * ──────────────────────────────────────────────────────────────────────────── */
const fs = require('fs');
const { test, screenshot, writeAvatarPng, closeNotification, assertCardHasText, assertOverlayHasText, assertComputedColor, assertRightAligned, YT_URL, visibleOverlay, breadcrumbBack, cancelButton, overlayCardHeader } = require('../_helpers');
const { lightboxClose, lightboxNext, lightboxSlide, lightboxThumb, lightboxVideo } = require('./attachment.flow');
const { selectCategoryInAdForm, assertCardHasCategories, assertViewOverlayHasCategories } = require('./category.flow');
const { selectCityInAdForm, assertCardHasCity, assertViewOverlayHasCity } = require('./city.flow');
const { closeEntityActivity, closeOpenEntityActivity, activityListIn, activityRow, activityMeta, activityVersion, activityUser, activityTime, activityCurrentBadge, activityChanges, activityAction, activityChangesItem, activityOverlay, activityRestoreButton } = require('./entity-activity.flow');
const { runOpenFilterPanelFlow, runFillTitleFilterFlow, runApplyFilterFlow, runClearFilterFlow, runCloseFilterPanelFlow } = require('./advertisement-filter.flow');

/**
 * Selects an ad-kind radio button in the advertisement form by its label text.
 * @param {import('@playwright/test').Page} page
 * @param {import('@playwright/test').Locator} overlay the advertisement overlay.
 * @param {string} labelText the radio button's visible label (e.g. 'Offer', 'Пропозиція').
 * @returns {Promise<void>}
 */
async function selectAdKind(page, overlay, labelText) {
  const group = overlay.getByTestId('advertisement-overlay-field-ad-kind');
  await group.getByRole('radio', { name: labelText }).click();
}

const DEFAULT_AD_KIND_LABEL = { en: 'Offer', uk: 'Пропозиція' };

// Media items runCreateAdvertisementFlow adds to an advertisement.
const CREATED_MEDIA_COUNT = 3;

const AD_KIND_LABEL_TO_CLASS = {
  Offer: 'offer', 'Пропозиція': 'offer',
  Request: 'request', 'Запит': 'request',
  Product: 'product', 'Товар': 'product',
};

// Expected computed colors per AdKind -- must match advertisement-card.css's badge colors exactly.
const AD_KIND_COLOR = {
  offer:   { text: 'rgb(22, 101, 52)' },
  request: { text: 'rgb(30, 64, 175)' },
  product: { text: 'rgb(146, 64, 14)' },
};

const AD_KIND_LABELS = /^(Offer|Request|Product|Пропозиція|Запит|Товар)$/;

/**
 * The ad-kind badge with the given label (any kind by default), inside the given scope.
 * @param {import('@playwright/test').Page | import('@playwright/test').Locator} scope
 * @param {string | RegExp} [label]
 * @returns {import('@playwright/test').Locator}
 */
function adKindBadge(scope, label = AD_KIND_LABELS) {
  return scope.getByText(label, { exact: true });
}

async function assertCardHasAdKind(page, expect, card, labelText, screenshotName) {
  return assertCardHasText(page, expect, adKindBadge(card, labelText), labelText, screenshotName, true);
}

async function assertViewOverlayHasAdKind(page, expect, overlay, labelText, screenshotName) {
  await assertOverlayHasText(page, expect, adKindBadge(overlay.getByTestId('advertisement-view-card'), labelText), labelText, screenshotName, true);
  // The view-card's accent border must match the AdKind badge color -- header text stays static.
  const kindClass = AD_KIND_LABEL_TO_CLASS[labelText];
  const expectedTextColor = AD_KIND_COLOR[kindClass].text;
  const viewCard = overlay.getByTestId('advertisement-view-card');
  await assertComputedColor(expect, viewCard, 'borderTopColor', expectedTextColor);
  await expect(overlayCardHeader(overlay, /^(Advertisement|Оголошення)$/)).toHaveCount(1);
  // Gallery only renders when the ad has media -- skip the check when it's absent.
  const gallery = overlay.getByTestId('attachment-gallery');
  if (await gallery.count() > 0) {
    await assertComputedColor(expect, gallery, 'borderTopColor', expectedTextColor);
  }
}

// Minimal valid WebM container — passes MIME type check and uploads without validation errors
const MINIMAL_WEBM = Buffer.from([
  0x1A, 0x45, 0xDF, 0xA3, 0x9F,
  0x42, 0x86, 0x81, 0x01,
  0x42, 0xF7, 0x81, 0x01,
  0x42, 0xF2, 0x81, 0x04,
  0x42, 0xF3, 0x81, 0x08,
  0x42, 0x82, 0x84, 0x77, 0x65, 0x62, 0x6D,
  0x42, 0x87, 0x81, 0x04,
  0x42, 0x85, 0x81, 0x02,
  0x18, 0x53, 0x80, 0x67, 0xFF, 0xFF, 0xFF, 0xFF, 0xFF, 0xFF, 0xFF, 0xFF,
  0x1F, 0x43, 0xB6, 0x75, 0x81, 0x00,
]);

// ── helpers ───────────────────────────────────────────────────────────────────

/**
 * Locates the advertisement card whose title exactly matches the given text.
 * @param {import('@playwright/test').Page} page
 * @param {string} title exact advertisement title.
 * @returns {import('@playwright/test').Locator}
 */
function cardByTitle(page, title) {
  return page.getByTestId('advertisement-card')
    .filter({ has: page.getByRole('heading', { name: title, exact: true }) });
}

const THUMBNAIL_NAME = /^(Open media|Відкрити медіа)$/;

/**
 * The button of a card's thumbnail that opens the media lightbox.
 * @param {import('@playwright/test').Locator} card
 * @returns {import('@playwright/test').Locator}
 */
function cardThumbnail(card) {
  return card.getByRole('button', { name: THUMBNAIL_NAME });
}

/**
 * Clicks a card to open its advertisement view overlay and waits for it to appear.
 * @param {import('@playwright/test').Page} page
 * @param {import('@playwright/test').Locator} card
 * @param {string} [screenshotPrefix] when set, takes a screenshot of the opened overlay.
 * @returns {Promise<import('@playwright/test').Locator>} the opened advertisement overlay locator.
 */
async function openCardOverlay(page, card, screenshotPrefix) {
  await card.first().waitFor({ timeout: 5000 });
  await card.first().click();
  const overlay = advertisementOverlay(page);
  await overlay.waitFor({ timeout: 5000 });
  if (screenshotPrefix) await screenshot(page, `${screenshotPrefix}-view-opened`);
  return overlay;
}

/**
 * Stages files in the open advertisement form through the upload button's file chooser.
 * @param {import('@playwright/test').Locator} overlay
 * @param {string|string[]|{name: string, mimeType: string, buffer: Buffer}} files file path(s) or an in-memory file.
 * @returns {Promise<void>}
 */
async function setUploadFiles(overlay, files) {
  const chooser = overlay.page().waitForEvent('filechooser');
  await uploadButton(overlay).click();
  await (await chooser).setFiles(files);
}

/**
 * Clicks the Edit button on an open view overlay and waits for the edit form to render.
 * @param {import('@playwright/test').Page} page
 * @param {import('@playwright/test').Locator} overlay
 * @param {string} [screenshotPrefix] when set, takes a screenshot after the form opens.
 * @returns {Promise<void>}
 */
async function switchToEditMode(page, overlay, screenshotPrefix) {
  await overlay.getByRole('button', { name: /edit|редагувати/i }).first().click();
  await overlay.getByTestId('advertisement-overlay-field-title').getByRole('textbox').waitFor({ timeout: 5000 });
  if (screenshotPrefix) await screenshot(page, `${screenshotPrefix}-edit-opened`);
}

/**
 * Clicks Save on the edit form and waits until the discard-changes button becomes disabled
 * (server round-trip settled), then dismisses the resulting notification, then takes a screenshot named with the prefix.
 * @param {import('@playwright/test').Page} page
 * @param {import('@playwright/test').Expect} expect
 * @param {import('@playwright/test').Locator} overlay
 * @param {string} screenshotPrefix
 * @returns {Promise<void>}
 */
async function saveAndWaitForIdle(page, expect, overlay, screenshotPrefix) {
  await overlay.getByRole('button', { name: /зберегти|save/i }).click();
  await expect(
    overlay.getByRole('button', { name: /скинути зміни|discard changes/i }).first()
  ).toBeDisabled({ timeout: 8000 });
  await closeNotification(page);
  await screenshot(page, `${screenshotPrefix}-saved`);
}

/**
 * Opens the advertisement's history overlay (a nested overlay, not a tab), closing any
 * already-open history overlay first so callers don't need to track prior state.
 * @param {import('@playwright/test').Locator} overlay the advertisement overlay (used only for its page).
 * @returns {Promise<import('@playwright/test').Locator>} the history list locator.
 */
async function openActivityTab(overlay) {
  const page = overlay.page();
  await closeEntityActivity(page);
  await overlay.getByRole('button', { name: /^(activity|активність)$/i }).click();
  const activityList = activityListIn(page);
  await activityList.waitFor({ timeout: 8000 });
  return activityList;
}

async function closeEditAndVerifyView(page, expect, overlay, expectedTitle, expectedDescription, screenshotName) {
  await closeEntityActivity(page);
  await cancelButton(advertisementOverlay(page)).click();
  await expect(overlay.getByRole('heading', { name: expectedTitle })).toBeVisible();
  await expect(overlay.getByTestId('overlay-view-description')).toContainText(expectedDescription);
  if (screenshotName) await screenshot(page, screenshotName);
}

/**
 * Closes any open history overlay, then clicks the breadcrumb back button to return to the list.
 * @param {import('@playwright/test').Page} page
 * @param {import('@playwright/test').Locator} overlay
 * @returns {Promise<void>}
 */
async function closeOverlayToList(page, overlay) {
  await closeEntityActivity(page);
  await breadcrumbBack(overlay).first().click();
  await visibleOverlay(page).waitFor({ state: 'hidden', timeout: 5000 });
}

/**
 * Asserts a list card is visible with the start of its description and the media count in its thumbnail (none when 0, unchecked when null), then optionally takes a screenshot.
 * @param {import('@playwright/test').Page} page
 * @param {import('@playwright/test').Expect} expect
 * @param {import('@playwright/test').Locator} card
 * @param {string} description
 * @param {number | null} mediaCount
 * @param {string} [screenshotName] when set, takes a screenshot of the card.
 * @returns {Promise<void>}
 */
async function verifyCardInList(page, expect, card, description, mediaCount, screenshotName) {
  await expect(card).toBeVisible();
  await expect(card.getByTestId('advertisement-card-description')).toContainText(description.substring(0, 30));
  if (mediaCount === 0) {
    await expect(cardThumbnail(card)).toHaveCount(0);
  } else if (mediaCount != null) {
    await expect(cardThumbnail(card).getByText(String(mediaCount), { exact: true })).toBeVisible();
    await expect(cardThumbnail(card).getByRole('img')).toHaveAttribute('src', /.+/);
  }
  if (screenshotName) await screenshot(page, screenshotName, card);
}

const ADD_NAME = /^(add photos or video|додати фото або відео)$/i;

/** The add button of the add tile in an advertisement form's gallery; the scroll anchor of gallery screenshots. */
function uploadButton(overlay) {
  return overlay.getByRole('button', { name: ADD_NAME });
}

/**
 * Deletes every item in the attachment gallery, one at a time, asserting the count decreases
 * after each deletion.
 * @param {import('@playwright/test').Expect} expect
 * @param {import('@playwright/test').Locator} overlay
 * @returns {Promise<void>}
 */
async function deleteAllGalleryItems(expect, overlay) {
  const count = await galleryItem(overlay).count();
  for (let i = 0; i < count; i++) {
    await galleryItem(overlay).getByRole('button', { name: /^(remove|видалити): /i }).first().click();
    await expect(galleryItem(overlay)).toHaveCount(count - i - 1);
  }
}

async function assertSingleCurrentBadge(page, expect, overlay) {
  const activityList = await openActivityTab(overlay);
  const badgeCount = activityCurrentBadge(activityList);
  await expect(badgeCount).toHaveCount(1);
  await closeEntityActivity(overlay.page());
}

async function assertLatestActivityVersion(page, overlay, expect, version, screenshotName) {
  const activityList = await openActivityTab(overlay);
  const row0 = activityRow(activityList).nth(0);
  await expect(activityVersion(row0)).toContainText(`v${version}`);
  // Actor name and timestamp must both sit flush against the row's right edge, adjacent to each other.
  const meta0 = activityMeta(row0);
  await assertRightAligned(expect, activityTime(meta0), meta0);
  const userBox0 = await activityUser(meta0).boundingBox();
  const timeBox0 = await activityTime(meta0).boundingBox();
  expect(userBox0.x, 'actor name must sit to the left of the timestamp').toBeLessThan(timeBox0.x);
  expect(timeBox0.x - (userBox0.x + userBox0.width), 'actor name and timestamp must be adjacent, not far apart').toBeLessThan(20);
  await screenshot(page, screenshotName);
  await closeEntityActivity(overlay.page());
}

async function openLightboxAndNavigate(page, expect, card, screenshotPrefix) {
  await test.step('Open the media from the card and move through it — the large view shows the clip, the picture and the video, then closes', async () => {
    await cardThumbnail(card).click();
    await expect(lightboxClose(page)).toBeVisible();
    await expect(lightboxSlide(page, 1)).toBeInViewport({ ratio: 0.99 });
    await screenshot(page, `${screenshotPrefix}-large-view-first-item`);
    await lightboxNext(page).click();
    await expect(lightboxSlide(page, 2)).toBeInViewport({ ratio: 0.99 });
    await screenshot(page, `${screenshotPrefix}-large-view-second-item`);
    // Verify WebM video item (thumb index 2 — YouTube=0, image=1, WebM=2)
    await lightboxThumb(page, 2).click();
    await expect(lightboxVideo(page)).toBeInViewport();
    await expect(lightboxSlide(page, 3)).toBeInViewport({ ratio: 0.99 });
    await screenshot(page, `${screenshotPrefix}-large-view-video`);
    await lightboxClose(page).click();
    await expect(lightboxClose(page)).toBeHidden();
  });
}

// All HTML formatting tags produced by the Quill toolbar — verified in activity diff, view, card, timeline
const RICH_TAGS = ['<strong>', '<em>', '<u>', '<s>', '<blockquote>', '<ol>', '<ul>', '<h1>', '<h2>', '<h3>', '<a '];

// First word set by typeAllFormats Delta — used to assert view/card text after a rich-text edit
const RICH_TEXT_FIRST_WORD = 'bold';

/** Asserts an HTML string contains every tag in RICH_TAGS; context labels the failure message. */
function assertAllRichTags(expect, html, context) {
  for (const tag of RICH_TAGS) {
    expect(html, `${context} should contain ${tag}`).toContain(tag);
  }
}

const RICH_TEXT_WORDS = ['bold', 'italic', 'underline', 'strike', 'quote', 'ordered', 'bullet', 'h1', 'h2', 'h3', 'link'];

/**
 * Asserts an HTML string shows the rich text of {@link typeAllFormats} as its visible words only: every word is present and no rich tag is.
 * @param {import('@playwright/test').Expect} expect
 * @param {string} html
 * @param {string} context label used in the failure message (e.g. 'activity diff').
 * @returns {void}
 */
function assertRichTextShownAsPlainText(expect, html, context) {
  for (const word of RICH_TEXT_WORDS) {
    expect(html, `${context} should show the word ${word}`).toContain(word);
  }
  for (const tag of RICH_TAGS) {
    expect(html, `${context} should not contain ${tag}`).not.toContain(tag);
  }
}

async function typeAllFormats(page, overlay) {
  const editor = quillEditor(overlay.getByTestId('advertisement-overlay-field-description'));
  await editor.click();
  // setContents with an explicit Delta, because toolbar pickers lose focus in headless Playwright and dangerouslyPasteHTML turns <ul> into <ol> in Quill v2.
  await page.evaluate(() => {
    const q = document.querySelector('quill-editor')?.__quill;
    if (!q) throw new Error('Quill instance not found');
    q.setContents({
      ops: [
        { insert: 'bold', attributes: { bold: true } },
        { insert: '\n' },
        { insert: 'italic', attributes: { italic: true } },
        { insert: '\n' },
        { insert: 'underline', attributes: { underline: true } },
        { insert: '\n' },
        { insert: 'strike', attributes: { strike: true } },
        { insert: '\n' },
        { insert: 'quote' },
        { insert: '\n', attributes: { blockquote: true } },
        { insert: 'ordered' },
        { insert: '\n', attributes: { list: 'ordered' } },
        { insert: 'bullet' },
        { insert: '\n', attributes: { list: 'bullet' } },
        { insert: 'h1' },
        { insert: '\n', attributes: { header: 1 } },
        { insert: 'h2' },
        { insert: '\n', attributes: { header: 2 } },
        { insert: 'h3' },
        { insert: '\n', attributes: { header: 3 } },
        { insert: 'link', attributes: { link: 'https://example.com' } },
        { insert: '\n' },
      ],
    });
  });
  await editor.getByRole('strong').waitFor({ timeout: 3000 });
}

// ── flows ─────────────────────────────────────────────────────────────────────

/**
 * Creates an advertisement end-to-end: verifies create-form discard clears the form and a title of
 * only spaces is reported as required under the field, fills
 * title/description/categories/city/ad-kind, adds YouTube/image/WebM media, saves, then verifies
 * the resulting card (description, media count, categories, city, ad-kind badge), the lightbox
 * navigation across all three media items, and a single "created" history entry with no restore
 * button.
 * @param {import('@playwright/test').Page} page
 * @param {import('@playwright/test').Expect} expect
 * @param {object} params
 * @param {string} params.title
 * @param {string} params.description
 * @param {string} params.screenshotPrefix
 * @param {string[]} [params.categories] category names to select in the form.
 * @param {string} [params.city] city name to select in the form.
 * @param {string} [params.adKind] ad-kind label to select; defaults to the locale's default label.
 * @param {string} [params.locale='en'] locale used to resolve the default ad-kind label.
 * @returns {Promise<void>}
 */
async function runCreateAdvertisementFlow(page, expect, { title, description, screenshotPrefix, categories = [], city = null, adKind = null, locale = 'en' }) {
  const defaultAdKindLabel = DEFAULT_AD_KIND_LABEL[locale];
  const imagePath = `/tmp/${screenshotPrefix}-image.png`;
  writeAvatarPng(screenshotPrefix, imagePath);

  const overlay = await test.step('Press Add advertisement — an empty form opens', async () => {
    await page.getByRole('button', { name: /add advertisement|додати оголошення/i }).click();
    const formOverlay = advertisementOverlay(page);
    await formOverlay.waitFor({ timeout: 5000 });
    return formOverlay;
  });

  await test.step('Type a title and a description and press Discard — the form is empty again', async () => {
    await overlay.getByTestId('advertisement-overlay-field-title').getByRole('textbox').fill(title);
    await quillEditor(overlay.getByTestId('advertisement-overlay-field-description')).fill(description);
    await screenshot(page, `${screenshotPrefix}-form-typed-before-discard`);

    await overlay.getByRole('button', { name: /скинути зміни|discard changes/i }).first().click();
    await expect(overlay.getByTestId('advertisement-overlay-field-title').getByRole('textbox')).toHaveValue('');
    await expect(quillEditor(overlay.getByTestId('advertisement-overlay-field-description'))).toHaveText(/^\s*$/);
    await screenshot(page, `${screenshotPrefix}-form-after-discard`);
  });

  await test.step('Type only spaces into the title — it is reported as required under the field', async () => {
    const titleField = overlay.getByTestId('advertisement-overlay-field-title');
    await titleField.getByRole('textbox').fill('   ');
    await titleField.getByRole('textbox').press('Tab');
    await expect(titleField).toContainText(/title is required|заголовок є обов/i);
    await screenshot(page, `${screenshotPrefix}-title-required`, titleField);
  });

  await test.step('Fill in the title, description, categories, city and listing type — the form shows them', async () => {
    await overlay.getByTestId('advertisement-overlay-field-title').getByRole('textbox').fill(title);
    await quillEditor(overlay.getByTestId('advertisement-overlay-field-description')).fill(description);
    for (const cat of categories) await selectCategoryInAdForm(page, overlay, cat);
    if (city) await selectCityInAdForm(page, overlay, city);
    if (adKind) await selectAdKind(page, overlay, adKind);
    await screenshot(page, `${screenshotPrefix}-form-filled`);
  });

  await test.step('Add a YouTube clip, a picture and a video — each appears in the gallery', async () => {
    await addGalleryVideo(overlay, YT_URL);
    await galleryItem(overlay).first().waitFor({ timeout: 10000 });
    await screenshot(page, `${screenshotPrefix}-youtube-added`, uploadButton(overlay));

    await setUploadFiles(overlay, imagePath);
    await galleryItem(overlay).nth(1).waitFor({ timeout: 10000 });
    await screenshot(page, `${screenshotPrefix}-image-added`, uploadButton(overlay));

    await setUploadFiles(overlay, {
      name: 'test-video.webm',
      mimeType: 'video/webm',
      buffer: MINIMAL_WEBM,
    });
    await galleryItem(overlay).nth(2).waitFor({ timeout: 15000 });
    await screenshot(page, `${screenshotPrefix}-video-added`, uploadButton(overlay));
  });

  await test.step('Press Save — the form closes', async () => {
    await overlay.getByRole('button', { name: /зберегти|save/i }).click();
    await visibleOverlay(page).waitFor({ state: 'hidden', timeout: 10000 });
    await screenshot(page, `${screenshotPrefix}-saved`);
    await closeNotification(page);
  });

  await test.step('Narrow the list to the new advertisement by its title — only it is shown', async () => {
    await runOpenFilterPanelFlow(page, expect);
    await runFillTitleFilterFlow(page, title);
    await runApplyFilterFlow(page, expect);
  });

  const card = cardByTitle(page, title);

  await test.step('Look at the card — it shows the description and three media files', async () => {
    await verifyCardInList(page, expect, card, description, CREATED_MEDIA_COUNT);
  });

  if (categories.length > 0) {
    await test.step('Look at the card — the categories are listed by name', async () => {
      await assertCardHasCategories(page, expect, cardByTitle(page, title), categories);
    });
  }
  if (city) {
    await test.step('Look at the card — the city is shown by name', async () => {
      await assertCardHasCity(page, expect, cardByTitle(page, title), city);
    });
  }

  await test.step('Look at the card — the listing type badge is shown', async () => {
    await assertCardHasAdKind(page, expect, cardByTitle(page, title), adKind || defaultAdKindLabel, `${screenshotPrefix}-card-in-list`);
  });

  await openLightboxAndNavigate(page, expect, card, screenshotPrefix);

  await test.step('Open the advertisement and its history — chips and listing type are shown and history has one entry without a restore button', async () => {
    const freshCard = cardByTitle(page, title);
    const viewOverlay = await openCardOverlay(page, freshCard, screenshotPrefix);
    if (categories.length > 0) await assertViewOverlayHasCategories(page, expect, viewOverlay, categories);
    if (city) await assertViewOverlayHasCity(page, expect, viewOverlay, city);
    await assertViewOverlayHasAdKind(page, expect, viewOverlay, adKind || defaultAdKindLabel);
    await switchToEditMode(page, viewOverlay);
    const activityList = await openActivityTab(viewOverlay);
    await expect(activityRow(activityList)).toHaveCount(1);
    await expect(activityRestoreButton(activityList)).toHaveCount(0);
    await screenshot(page, `${screenshotPrefix}-history-single-entry`);
    await closeOverlayToList(page, viewOverlay);
  });

  await test.step('Clear the filter and close the filter panel — the full list is back', async () => {
    await runClearFilterFlow(page, expect);
    await runCloseFilterPanelFlow(page, expect);
  });
}

/**
 * Edits an existing advertisement through a sequence of test.step()s: opens the card and switches
 * to edit mode, verifies discard restores original state (both after deleting media and after
 * adding media), saves a full edit (media deleted, title/description changed) and asserts the
 * activity diff, saves a text-only edit (optionally with every Quill rich-text format) and asserts
 * the diff again, optionally a format-only edit, then verifies the view overlay and the card both
 * reflect the final saved state.
 * @param {import('@playwright/test').Page} page
 * @param {import('@playwright/test').Expect} expect
 * @param {object} params
 * @param {string} params.originalTitle
 * @param {string} params.originalDescription
 * @param {string} params.newTitle
 * @param {string} params.newDescription
 * @param {number} [params.startingVersion=1] version the advertisement is at before this flow runs.
 * @param {number} [params.startingVisibleRows] history rows visible before this flow runs, if
 *   different from startingVersion (e.g. after a restore collapsed some rows).
 * @param {boolean} [params.checkCurrentBadge=false] also assert exactly one current-state badge.
 * @param {boolean} [params.richText=false] type every Quill format into the description and
 *   verify the tags survive the diff/view/card round-trip.
 * @param {boolean} [params.verifyOuterLinkClosesToList=false] also verify the nested history
 *   overlay's outer breadcrumb link closes straight to the list, even after View→Edit.
 * @param {string} params.screenshotPrefix
 * @returns {Promise<void>}
 */
async function runEditAdvertisementFlow(page, expect, { originalTitle, originalDescription, newTitle, newDescription, startingVersion = 1, startingVisibleRows = null, checkCurrentBadge = false, richText = false, verifyOuterLinkClosesToList = false, screenshotPrefix }) {
  const editVersion       = startingVersion + 1;
  const textEditVersion   = startingVersion + 2;
  const visibleBase       = startingVisibleRows ?? startingVersion;
  const rowsAfterEdit     = visibleBase + 1;
  const rowsAfterTextEdit = visibleBase + 2;

  const overlay = await test.step('Open the advertisement and press Edit — the edit form opens', async () => {
    const viewOverlay = await openCardOverlay(page, cardByTitle(page, originalTitle), screenshotPrefix);
    await switchToEditMode(page, viewOverlay, screenshotPrefix);
    return viewOverlay;
  });

  await expect(galleryItem(overlay)).toHaveCount(CREATED_MEDIA_COUNT, { timeout: 8000 });

  await test.step('Delete all media and press Discard — the media come back', async () => {
    await deleteAllGalleryItems(expect, overlay);
    await screenshot(page, `${screenshotPrefix}-media-deleted`);

    await overlay.getByRole('button', { name: /скинути зміни|discard changes/i }).first().click();
    await closeNotification(page);
    await expect(overlay.getByTestId('advertisement-overlay-field-title').getByRole('textbox')).toHaveValue(originalTitle);
    await expect(quillEditor(overlay.getByTestId('advertisement-overlay-field-description'))).toContainText(originalDescription);
    await expect(galleryItem(overlay)).toHaveCount(CREATED_MEDIA_COUNT, { timeout: 8000 });
    await screenshot(page, `${screenshotPrefix}-discarded-media-back`);
  });

  await test.step('Add a video to the gallery and press Discard — the added video is gone again', async () => {
    await addGalleryVideo(overlay, YT_URL);
    await expect(galleryItem(overlay)).toHaveCount(CREATED_MEDIA_COUNT + 1, { timeout: 10000 });
    await screenshot(page, `${screenshotPrefix}-video-added-to-existing-media`, uploadButton(overlay));

    const discardBtn = overlay.getByRole('button', { name: /скинути зміни|discard changes/i }).first();
    await expect(discardBtn).toBeEnabled();
    await discardBtn.click();
    await closeNotification(page);
    await expect(galleryItem(overlay)).toHaveCount(CREATED_MEDIA_COUNT, { timeout: 8000 });
    await screenshot(page, `${screenshotPrefix}-discarded-added-video-gone`);
  });

  await test.step('Delete all media, change title and description and save — history lists the change with old and new values', async () => {
    await deleteAllGalleryItems(expect, overlay);

    const titleInput = overlay.getByTestId('advertisement-overlay-field-title').getByRole('textbox');
    await titleInput.clear();
    await titleInput.fill(newTitle);

    const descInput = quillEditor(overlay.getByTestId('advertisement-overlay-field-description'));
    await descInput.fill(newDescription);
    await screenshot(page, `${screenshotPrefix}-form-updated`);

    await saveAndWaitForIdle(page, expect, overlay, screenshotPrefix);

    const activityList = await openActivityTab(overlay);
    await expect(activityRow(activityList)).toHaveCount(rowsAfterEdit);
    await expect(activityRestoreButton(activityList)).toHaveCount(rowsAfterEdit - 1);

    const row0 = activityRow(activityList).nth(0);
    await expect(activityAction(row0)).toContainText(/updated|оновлено/i);
    await expect(activityVersion(row0)).toContainText(`v${editVersion}`);
    const changes0 = activityChanges(row0);
    await expect(changes0).toContainText(originalTitle);
    await expect(changes0).toContainText(newTitle);
    await expect(changes0).toContainText(originalDescription.substring(0, 20));
    await expect(changes0).toContainText(newDescription);
    await expect(changes0).toContainText('YouTube-dQw4w9WgXcQ');
    await expect(changes0).toContainText('→');

    const lastRow = activityRow(activityList).nth(rowsAfterEdit - 1);
    await expect(activityAction(lastRow)).toContainText(/created|створено/i);
    await expect(activityVersion(lastRow)).toContainText('v1');
    await expect(activityChanges(lastRow)).toContainText(originalTitle);
    await expect(activityChanges(lastRow)).toContainText(originalDescription.substring(0, 20));
    await screenshot(page, `${screenshotPrefix}-history-after-first-save`);
  });

  const textOnlyDescription = richText ? RICH_TEXT_FIRST_WORD : newDescription + ' (v3)';

  await test.step(`Change only the description${richText ? ' to every text format' : ''} and save — history lists it and shows the media line as a dash`, async () => {
    await closeEntityActivity(overlay.page());
    await quillEditor(overlay.getByTestId('advertisement-overlay-field-description')).waitFor({ timeout: 3000 });

    if (richText) {
      await typeAllFormats(page, overlay);
    } else {
      const descInput = quillEditor(overlay.getByTestId('advertisement-overlay-field-description'));
      await descInput.fill(textOnlyDescription);
    }
    await saveAndWaitForIdle(page, expect, overlay, `${screenshotPrefix}-second-save`);

    const activityList = await openActivityTab(overlay);
    await expect(activityRow(activityList)).toHaveCount(rowsAfterTextEdit);
    await expect(activityRestoreButton(activityList)).toHaveCount(rowsAfterTextEdit - 1);

    const textEditRow = activityRow(activityList).nth(0);
    await expect(activityVersion(textEditRow)).toContainText(`v${textEditVersion}`);
    const rowTexts = await activityChangesItem(textEditRow).allTextContents();
    const mediaLine = rowTexts.find(t => /медіа|media/i.test(t));
    expect(mediaLine).toBeTruthy();
    expect(mediaLine).toContain('—');
    await screenshot(page, `${screenshotPrefix}-history-after-second-save`);

    if (richText) {
      const items = activityChangesItem(textEditRow);
      const n = await items.count();
      let allHtml = '';
      for (let i = 0; i < n; i++) allHtml += await items.nth(i).innerHTML();
      assertRichTextShownAsPlainText(expect, allHtml, 'activity diff');
    }
  });

  if (richText) {
    await test.step('Make the first line italic and save — history lists a text change without visible tags', async () => {
      await closeEntityActivity(overlay.page());
      const editor = quillEditor(overlay.getByTestId('advertisement-overlay-field-description'));
      await editor.click();
      await page.keyboard.press('Control+Home');
      await page.keyboard.press('Shift+End');
      await overlay.getByTestId('advertisement-overlay-field-description').getByRole('button', { name: 'italic' }).click();
      await saveAndWaitForIdle(page, expect, overlay, `${screenshotPrefix}-format-only`);

      const fmtList = await openActivityTab(overlay);
      await expect(activityRow(fmtList)).toHaveCount(rowsAfterTextEdit + 1);
      await expect(activityVersion(activityRow(fmtList).nth(0)))
        .toContainText(`v${textEditVersion + 1}`);
      const fmtItems = activityChangesItem(activityRow(fmtList).nth(0));
      const fmtItemCount = await fmtItems.count();
      let fmtHtml = '';
      for (let i = 0; i < fmtItemCount; i++) fmtHtml += await fmtItems.nth(i).innerHTML();
      assertRichTextShownAsPlainText(expect, fmtHtml, 'format-only edit description change');
      await screenshot(page, `${screenshotPrefix}-format-only-history`);
    });
  }

  if (checkCurrentBadge) {
    await test.step('Open the history — exactly one entry is marked as current', async () => {
      await assertSingleCurrentBadge(page, expect, overlay);
    });
  }

  await test.step(`Close the editor — the view shows the saved title and text${richText ? ' with all text formats' : ''}`, async () => {
    await closeEditAndVerifyView(page, expect, overlay, newTitle, textOnlyDescription, `${screenshotPrefix}-view-updated`);
    if (richText) {
      const viewHtml = await overlay.getByTestId('overlay-view-description').innerHTML();
      assertAllRichTags(expect, viewHtml, 'view description');
    }
  });

  if (verifyOuterLinkClosesToList) {
    await test.step('Open the editor and its history and press the outer link — the list is shown directly', async () => {
      await switchToEditMode(page, overlay);
      await expect(breadcrumbBack(overlay)).toHaveCount(2, { timeout: 3000 });
      await openActivityTab(overlay);
      await closeOpenEntityActivity(overlay.page(), 'outer');
      await expect(visibleOverlay(page)).toHaveCount(0);
      await expect(cardByTitle(page, newTitle).first()).toBeVisible();
      await screenshot(page, `${screenshotPrefix}-outer-link-to-list`, cardByTitle(page, newTitle).first());
    });
  }

  await test.step(`Look at the list — the card shows the saved text${richText ? ' as plain text' : ''}`, async () => {
    if (!verifyOuterLinkClosesToList) {
      await closeOverlayToList(page, overlay);
    }
    const updatedCard = cardByTitle(page, newTitle).first();
    // after the outer breadcrumb link the list is already on screen and shot
    await verifyCardInList(page, expect, updatedCard, textOnlyDescription, 0, verifyOuterLinkClosesToList ? null : `${screenshotPrefix}-list-updated`);
    if (richText) {
      const descHtml = await updatedCard.getByTestId('advertisement-card-description').innerHTML();
      expect(descHtml, 'card description should be plain text, no HTML tags').not.toContain('<');
      expect(descHtml, 'card description should contain the rich-text content as plain text').toContain(RICH_TEXT_FIRST_WORD);
      await expect(updatedCard.getByTestId('advertisement-card-description')).toBeVisible();
    }
  });
}

/**
 * Adds a category and removes it again, then sets the city and the listing type, each as a saved edit with its own
 * activity-diff assertion, then verifies the view overlay and the card reflect the city and listing type.
 * @param {import('@playwright/test').Page} page
 * @param {import('@playwright/test').Expect} expect
 * @param {object} params
 * @param {string} params.title current title of the advertisement.
 * @param {string} params.description current description of the advertisement.
 * @param {string} params.categoryName category to add, then remove again.
 * @param {string} params.cityName city to set.
 * @param {string} params.adKindName listing type to set.
 * @param {string} params.screenshotPrefix
 * @returns {Promise<void>}
 */
async function runEditAdvertisementFieldsFlow(page, expect, { title, description, categoryName, cityName, adKindName, screenshotPrefix }) {
  const overlay = await test.step('Open the advertisement and press Edit — the edit form opens', async () => {
    const viewOverlay = await openCardOverlay(page, cardByTitle(page, title), screenshotPrefix);
    await switchToEditMode(page, viewOverlay, screenshotPrefix);
    return viewOverlay;
  });

  await test.step(`Add the category ${categoryName} and save — history lists the new category`, async () => {
    const catAddVersion = 2;
    await closeEntityActivity(overlay.page());
    await overlay.getByTestId('advertisement-overlay-field-title').getByRole('textbox').waitFor({ timeout: 3000 });
    await selectCategoryInAdForm(page, overlay, categoryName);
    await saveAndWaitForIdle(page, expect, overlay, `${screenshotPrefix}-cat-add`);
    const catActivityList = await openActivityTab(overlay);
    const catRow = activityRow(catActivityList)
      .filter({ has: activityVersion(page).filter({ hasText: new RegExp(`^v${catAddVersion}$`) }) });
    const catChanges = activityChanges(catRow);
    await expect(catChanges).toContainText(title);
    // No arrow expected: the category was unset before this edit.
    await expect(catChanges).toContainText(categoryName);
    await expect(catChanges).not.toContainText(`${categoryName} →`);
    await expect(catChanges).not.toContainText('null');
    await expect(catChanges).not.toContainText(': null');
    await screenshot(page, `${screenshotPrefix}-cat-add-history`);
  });

  await test.step(`Remove the category ${categoryName} and save — history shows the category being replaced`, async () => {
    const catRemoveVersion = 3;
    await closeEntityActivity(overlay.page());
    await overlay.getByTestId('advertisement-overlay-field-title').getByRole('textbox').waitFor({ timeout: 3000 });
    await selectCategoryInAdForm(page, overlay, categoryName);
    await saveAndWaitForIdle(page, expect, overlay, `${screenshotPrefix}-cat-remove`);
    const catActivityList = await openActivityTab(overlay);
    const catRow = activityRow(catActivityList)
      .filter({ has: activityVersion(page).filter({ hasText: new RegExp(`^v${catRemoveVersion}$`) }) });
    const catChanges = activityChanges(catRow);
    await expect(catChanges).toContainText(title);
    // Arrow expected: the category was set before this edit.
    await expect(catChanges).toContainText(`${categoryName} →`);
    await expect(catChanges).not.toContainText('null');
    await expect(catChanges).not.toContainText(': null');
    await screenshot(page, `${screenshotPrefix}-cat-remove-history`);
  });

  await test.step(`Set the city ${cityName} and save — history lists the city change`, async () => {
    const citySetVersion = 4;
    await closeEntityActivity(overlay.page());
    await overlay.getByTestId('advertisement-overlay-field-title').getByRole('textbox').waitFor({ timeout: 3000 });
    await selectCityInAdForm(page, overlay, cityName);
    await saveAndWaitForIdle(page, expect, overlay, `${screenshotPrefix}-city-set`);
    const cityActivityList = await openActivityTab(overlay);
    const cityRow = activityRow(cityActivityList)
      .filter({ has: activityVersion(page).filter({ hasText: new RegExp(`^v${citySetVersion}$`) }) });
    const cityChanges = activityChanges(cityRow);
    await expect(cityChanges).toContainText(title);
    await expect(cityChanges).toContainText(cityName);
    await expect(cityChanges).toContainText('City');
    await screenshot(page, `${screenshotPrefix}-city-set-history`);
  });

  await test.step(`Set the listing type ${adKindName} and save — history lists the listing type change`, async () => {
    const adKindSetVersion = 5;
    await closeEntityActivity(overlay.page());
    await overlay.getByTestId('advertisement-overlay-field-title').getByRole('textbox').waitFor({ timeout: 3000 });
    await selectAdKind(page, overlay, adKindName);
    await saveAndWaitForIdle(page, expect, overlay, `${screenshotPrefix}-ad-kind-set`);
    const typeActivityList = await openActivityTab(overlay);
    const typeRow = activityRow(typeActivityList)
      .filter({ has: activityVersion(page).filter({ hasText: new RegExp(`^v${adKindSetVersion}$`) }) });
    const typeChanges = activityChanges(typeRow);
    await expect(typeChanges).toContainText(title);
    await expect(typeChanges).toContainText(adKindName);
    await expect(typeChanges).toContainText('Advertisement kind');
    await screenshot(page, `${screenshotPrefix}-ad-kind-set-history`);
  });

  await test.step('Close the editor — the view shows the new city and listing type', async () => {
    await closeEditAndVerifyView(page, expect, overlay, title, description);
    await assertViewOverlayHasCity(page, expect, overlay, cityName);
    await assertViewOverlayHasAdKind(page, expect, overlay, adKindName);
    await screenshot(page, `${screenshotPrefix}-view-updated`);
  });

  await test.step('Look at the list — the card shows the new city and listing type', async () => {
    await closeOverlayToList(page, overlay);
    const card = cardByTitle(page, title).first();
    await assertCardHasCity(page, expect, card, cityName);
    await assertCardHasAdKind(page, expect, card, adKindName, `${screenshotPrefix}-list-updated`);
  });
}

/**
 * Restores an advertisement to its v1 state from the history overlay, saves the restored form,
 * and verifies the resulting activity diff, view overlay, card, and lightbox all reflect the
 * restored content.
 * @param {import('@playwright/test').Page} page
 * @param {import('@playwright/test').Expect} expect
 * @param {object} params
 * @param {string} params.currentTitle title before the restore.
 * @param {string} params.restoredTitle title the v1 snapshot carries.
 * @param {string} params.restoredDescription description the v1 snapshot carries.
 * @param {number} [params.rowsBeforeRestore=3] history rows visible before restoring.
 * @param {number} [params.targetRestoredVersion] expected version number after saving the
 *   restored form, if different from rowsBeforeRestore + 1.
 * @param {string} params.screenshotPrefix
 * @returns {Promise<void>}
 */
async function runRestoreAdvertisementFlow(page, expect, { currentTitle, restoredTitle, restoredDescription, rowsBeforeRestore = 3, targetRestoredVersion = null, screenshotPrefix }) {
  const overlay = await test.step('Open the advertisement and press Edit — the edit form opens', async () => {
    const viewOverlay = await openCardOverlay(page, cardByTitle(page, currentTitle), screenshotPrefix);
    await switchToEditMode(page, viewOverlay, screenshotPrefix);
    return viewOverlay;
  });

  await test.step('Open the history and restore the first version — the form is filled with the old title, text and three media files', async () => {
    const activityList = await openActivityTab(overlay);
    await expect(activityRow(activityList)).toHaveCount(rowsBeforeRestore);
    await expect(activityRestoreButton(activityList)).toHaveCount(rowsBeforeRestore - 1);

    const v1Row = activityRow(activityList).nth(rowsBeforeRestore - 1);
    await expect(activityVersion(v1Row)).toContainText('v1');
    await activityRestoreButton(v1Row).click();
    await activityOverlay(page).waitFor({ state: 'hidden', timeout: 8000 });
    await closeNotification(page);

    // After restore: history overlay closes itself, revealing the still-open edit form populated with v1 values + CREATED_MEDIA_COUNT media items
    const titleInput = overlay.getByTestId('advertisement-overlay-field-title').getByRole('textbox');
    await expect(titleInput).toHaveValue(restoredTitle, { timeout: 8000 });
    const descInput = quillEditor(overlay.getByTestId('advertisement-overlay-field-description'));
    await expect(descInput).toContainText(restoredDescription);
    await expect(galleryItem(overlay)).toHaveCount(CREATED_MEDIA_COUNT, { timeout: 10000 });
    await screenshot(page, `${screenshotPrefix}-restored-in-form`);
  });

  await test.step('Save the restored form — history lists the restore as a new change with old and new values', async () => {
    await saveAndWaitForIdle(page, expect, overlay, screenshotPrefix);

    const restoredRowCount    = rowsBeforeRestore + 1;
    const restoredVersionNum  = targetRestoredVersion ?? restoredRowCount;
    const activityListAfter = await openActivityTab(overlay);
    await expect(activityRow(activityListAfter)).toHaveCount(restoredRowCount);
    await expect(activityRestoreButton(activityListAfter)).toHaveCount(restoredRowCount - 1);

    const row0 = activityRow(activityListAfter).nth(0);
    await expect(activityAction(row0)).toContainText(/updated|оновлено/i);
    await expect(activityVersion(row0)).toContainText(`v${restoredVersionNum}`);
    const changes0 = activityChanges(row0);
    await expect(changes0).toContainText(currentTitle);
    await expect(changes0).toContainText(restoredTitle);
    await expect(changes0).toContainText(restoredDescription.substring(0, 20));
    await expect(changes0).toContainText('YouTube-dQw4w9WgXcQ');
    await expect(changes0).toContainText('→');
    await screenshot(page, `${screenshotPrefix}-history-after-restore`);
  });

  await test.step('Close the editor — the view shows the restored title and text', async () => {
    await closeEditAndVerifyView(page, expect, overlay, restoredTitle, restoredDescription.substring(0, 30), `${screenshotPrefix}-view-restored`);
  });

  const restoredCard = cardByTitle(page, restoredTitle);

  await test.step('Look at the list — the card shows the restored text and three media files', async () => {
    await closeOverlayToList(page, overlay);
    await verifyCardInList(page, expect, restoredCard, restoredDescription, CREATED_MEDIA_COUNT, `${screenshotPrefix}-list-restored`);
  });

  await openLightboxAndNavigate(page, expect, restoredCard, screenshotPrefix);
}

/**
 * Simulates a second user editing an existing advertisement's media: adds an image (asserting the
 * resulting activity version), then replaces it with another image (asserting the next version),
 * and finally asserts exactly one current-state badge remains in the history. Removes its two
 * temp image files once the steps pass; a failed step leaves them.
 * @param {import('@playwright/test').Page} page
 * @param {import('@playwright/test').Expect} expect
 * @param {object} params
 * @param {string} params.adTitle
 * @param {number} params.startingVersion version the advertisement is at before this flow runs.
 * @param {string} params.screenshotPrefix
 * @returns {Promise<void>}
 */
async function runCrossUserMediaReplaceFlow(page, expect, { adTitle, startingVersion, screenshotPrefix }) {
  const addVersion     = startingVersion + 1;
  const replaceVersion = startingVersion + 2;

  const img1 = `/tmp/${screenshotPrefix}-media-a.png`;
  const img2 = `/tmp/${screenshotPrefix}-media-b.png`;
  writeAvatarPng(`${screenshotPrefix}-a`, img1);
  writeAvatarPng(`${screenshotPrefix}-b`, img2);

  const overlay = await test.step('Open the advertisement and press Edit — the edit form opens', async () => {
    const viewOverlay = await openCardOverlay(page, cardByTitle(page, adTitle), screenshotPrefix);
    await switchToEditMode(page, viewOverlay, screenshotPrefix);
    return viewOverlay;
  });

  await test.step('Add a picture and save — history lists the change', async () => {
    await setUploadFiles(overlay, img1);
    await galleryItem(overlay).first().waitFor({ timeout: 10000 });
    await screenshot(page, `${screenshotPrefix}-image-added`, uploadButton(overlay));
    await saveAndWaitForIdle(page, expect, overlay, `${screenshotPrefix}-add`);
    await assertLatestActivityVersion(page, overlay, expect, addVersion, `${screenshotPrefix}-add-history`);
  });

  await test.step('Remove the picture, add another one and save — history lists the change', async () => {
    // Switch back to Basic Information tab to access the gallery
    await closeEntityActivity(overlay.page());
    await overlay.getByTestId('advertisement-overlay-field-title').getByRole('textbox').waitFor({ timeout: 3000 });

    await galleryItem(overlay).getByRole('button', { name: /^(remove|видалити): /i }).first().click();
    await expect(galleryItem(overlay)).toHaveCount(0);
    await screenshot(page, `${screenshotPrefix}-image-removed`, uploadButton(overlay));
    await setUploadFiles(overlay, img2);
    await galleryItem(overlay).first().waitFor({ timeout: 10000 });
    await screenshot(page, `${screenshotPrefix}-image-replaced`, uploadButton(overlay));
    await saveAndWaitForIdle(page, expect, overlay, `${screenshotPrefix}-replace`);
    await assertLatestActivityVersion(page, overlay, expect, replaceVersion, `${screenshotPrefix}-replace-history`);
  });

  await test.step('Open the history — exactly one entry is marked as current', async () => {
    await assertSingleCurrentBadge(page, expect, overlay);
  });

  await test.step('Close the editor — the list is shown', async () => {
    await closeOverlayToList(page, overlay);
  });

  [img1, img2].forEach(p => { try { fs.unlinkSync(p); } catch (_) {} });
}

/**
 * The media tiles of the attachment gallery of an advertisement form, inside the given scope; the add tile is left out.
 * Globals: none.
 * Arguments: see the @param lines below.
 * Outputs: none; builds a locator without querying the page.
 * Returns: the Locator of the media tiles of the attachment gallery inside the scope, without the add tile.
 * @param {import('@playwright/test').Page | import('@playwright/test').Locator} scope
 * @returns {import('@playwright/test').Locator}
 */
function galleryItem(scope) {
  const root = typeof scope.page === 'function' ? scope.page() : scope;
  return scope.getByRole('list', { name: /^(Gallery|Галерея)$/ }).getByRole('listitem')
    .filter({ hasNot: root.getByRole('button', { name: ADD_NAME }) });
}

/**
 * The button that opens a media tile in the viewer, inside the given tile.
 * Globals: none.
 * Arguments: see the @param lines below.
 * Outputs: none; builds a locator without querying the page.
 * Returns: the Locator of the open button of the tile, named by the file name, never the remove button.
 * @param {import('@playwright/test').Locator} item a tile from galleryItem.
 * @returns {import('@playwright/test').Locator}
 */
function galleryOpenButton(item) {
  return item.getByRole('button', { name: /^(?!(Remove|Видалити): )/ });
}

/**
 * Types a video link into the attachment gallery of the scope and presses its add button.
 * Globals: none.
 * Arguments: see the @param lines below.
 * Outputs: the link typed into the field and the add button clicked.
 * Returns: nothing.
 * @param {import('@playwright/test').Page | import('@playwright/test').Locator} scope
 * @param {string} url
 * @returns {Promise<void>}
 */
async function addGalleryVideo(scope, url) {
  await scope.getByRole('textbox', { name: /video url|відео посилання/i }).fill(url);
  await scope.getByRole('button', { name: /add video|додати відео/i }).click();
}

/**
 * The advertisement overlay, inside the given scope.
 * Globals: none.
 * Arguments: see the @param lines below.
 * Outputs: none; builds a locator without querying the page.
 * Returns: the Locator of the advertisement overlay elements inside the scope.
 * @param {import('@playwright/test').Page | import('@playwright/test').Locator} scope
 * @returns {import('@playwright/test').Locator}
 */
function advertisementOverlay(scope) {
  return scope.getByTestId('advertisement-overlay');
}

/**
 * The editable area of a rich text field, inside the given scope.
 * Globals: none.
 * Arguments: see the @param lines below.
 * Outputs: none; builds a locator without querying the page.
 * Returns: the Locator of the editable text boxes of rich text fields inside the scope.
 * @param {import('@playwright/test').Page | import('@playwright/test').Locator} scope
 * @returns {import('@playwright/test').Locator}
 */
function quillEditor(scope) {
  return scope.getByRole('textbox');
}

/**
 * The button that reveals the phone number of a contact panel, inside the given scope.
 * Globals: none.
 * Arguments: see the @param lines below.
 * Outputs: none; builds a locator without querying the page.
 * Returns: the Locator of the show-phone button inside the scope.
 * @param {import('@playwright/test').Page | import('@playwright/test').Locator} scope
 * @returns {import('@playwright/test').Locator}
 */
function contactPhoneButton(scope) {
  return scope.getByRole('button', { name: /show phone|показати телефон/i });
}

module.exports = { setUploadFiles, MINIMAL_WEBM, assertRichTextShownAsPlainText, runCreateAdvertisementFlow, runEditAdvertisementFlow, runEditAdvertisementFieldsFlow, runRestoreAdvertisementFlow, runCrossUserMediaReplaceFlow, cardByTitle, cardThumbnail, adKindBadge, verifyCardInList, openCardOverlay, switchToEditMode, openActivityTab, saveAndWaitForIdle, closeOverlayToList, deleteAllGalleryItems, galleryItem, galleryOpenButton, uploadButton, addGalleryVideo, advertisementOverlay, quillEditor, contactPhoneButton };
