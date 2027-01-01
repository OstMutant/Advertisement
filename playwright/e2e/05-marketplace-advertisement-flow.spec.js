/* ── Header ──────────────────────────────────────────────────────────────────
 * Description: Core advertisement lifecycle e2e coverage -- create (with YouTube/image/video
 *   gallery, lightbox playback), edit (discard, activity diff, rich-text formatting, category/
 *   city/listing-type changes, cross-user media replace), restore from a snapshot, optimistic-
 *   locking conflict between two concurrent edit sessions, long-description truncation/expand,
 *   and deep-link navigation (/ads/:id, share button, sitemap.xml, crawler meta tags,
 *   locale-aware category rendering). A second, separately gated 'Max-content advertisement
 *   boundary' describe block (only runs when PW_FULL is set) exercises 255-char titles,
 *   2000-char descriptions, 10 categories and a 10-item media gallery. Every test is independent:
 *   it creates its own accounts, categories, cities and advertisements with run-id names, and
 *   filters the advertisement list and the timeline to its own data before asserting.
 *   Per test:
 *   - "English user creates an advertisement -- ...": create (discard clears the form, title+desc+2
 *     categories+city+Request+YouTube+image+WebM) -> large view plays video and closes YouTube
 *     (Tab stays in the large view, Escape closes only it, focus returns to the opened picture)
 *     -> card/view field order -> no feedback section.
 *   - "English user creates a minimal advertisement -- ...": no category/city -> chip rows absent, reduced
 *     field order -> delete.
 *   - "English user creates, edits and restores an advertisement -- ...": create (single activity row) ->
 *     edit (discard, two saves with diff, all rich formats, format-only edit, outer breadcrumb) ->
 *     administrator timeline of the owner -> restore v1 (diff, view, card).
 *   - "Ukrainian user creates, edits and restores an advertisement -- ...": same story in Ukrainian without the
 *     rich-text and breadcrumb extras.
 *   - "moderator edits an English advertisement -- ...": owner creates -> moderator views with no creation
 *     badge -> moderator edits (discard, two saves, badge) -> moderator timeline check.
 *   - "owner and moderator edit the same advertisement in two sessions -- ...": stale save shows
 *     the conflict notification, the first save wins; in view mode the moderator sees the creation
 *     badge of the API-created advertisement, the owner and an anonymous visitor do not.
 *   - "administrator edits a Ukrainian advertisement -- ...": discard, two saves with activity diff, rich formats,
 *     timeline check.
 *   - "administrator sets the fields of a Ukrainian advertisement -- ...": category added and removed, city set,
 *     listing type set, each with activity diff and view check, timeline check.
 *   - "moderator / administrator replaces media on another user's advertisement -- ...": image added and
 *     replaced with activity diff, one current badge, timeline check.
 *   - "English user checks the large media view -- ...": a wrong video address shows an error, the YouTube clip starts only after
 *     its play button, switching to the picture removes the clip, the video leaves the view, Escape returns focus to the card cover,
 *     a second (Vimeo) clip, no thumbnail passed on the way is marked, an interrupted jump keeps the thumbnail of the slide in view.
 *   - "administrator checks a long description -- ...": activity diff shows all fields with a collapsible value, truncated card,
 *     collapsible value in the timeline.
 *   - "English user opens a deep link -- ...": /ads/:id overlay, share button, upload after the direct visit, own URL in sitemap.xml,
 *     crawler meta tags, card click and browser Back, Ukrainian category chip for a Ukrainian user.
 *   - boundary (PW_FULL): "a user with the longest values creates and edits an English/Ukrainian advertisement -- ...".
 * Usage: run via the Playwright test runner -- `bash playwright/run.sh 05-marketplace-
 *   advertisement-flow --ux` (runs alone or with any other spec), or as part of the full e2e suite
 *   (`bash playwright/run.sh e2e --ux`). The boundary describe block additionally needs
 *   `--full` (sets PW_FULL) to run.
 * Uses: @playwright/test, Node's fs and path modules (temp PNG cleanup and paths for uploaded images).
 * Env: PW_FULL -- when unset/falsy, the 'Max-content advertisement boundary' describe block is
 *   skipped entirely.
 * Input: ./_fixtures (test, expect, runId, unique, adminKey, createUser, userAccount,
 *   moderatorAccount, adminAccount, pageAs), ./_helpers (screenshot, waitForOverlayClosed,
 *   closeOverlay, closeNotification, YT_URL, stubYoutubeEmbed, writeAvatarPng, assertAbsent,
 *   assertVerticalOrder, notification, visibleOverlay, cancelButton, overlayCardHeader, categoryChips,
 *   cityChips, assertInSitemap), ./_flows/advertisement.flow, ./_flows/advertisement-filter.flow,
 *   ./_flows/delete.flow, ./_flows/entity-activity.flow, ./_flows/timeline.flow,
 *   ./_flows/attachment.flow, ./_flows/seed.flow, ./_flows/category.flow, ./_flows/filter.flow.
 * Outputs: Playwright HTML report entries (one per test/test.step), PNG screenshots attached to
 *   the report when PW_SCREENSHOTS is set. Creates only its own uniquely named accounts,
 *   categories, cities, advertisements and activity/timeline entries.
 * Returns: exit code from the Playwright test runner -- 0 when every test in this file passes,
 *   non-zero otherwise.
 * ──────────────────────────────────────────────────────────────────────────── */
const fs = require('fs');
const path = require('path');
const { test, expect } = require('./_fixtures');
const { screenshot, waitForOverlayClosed, closeOverlay, closeNotification, YT_URL, stubYoutubeEmbed, writeAvatarPng, assertAbsent, assertVerticalOrder, notification, visibleOverlay, cancelButton, overlayCardHeader, categoryChips, cityChips, assertInSitemap } = require('./_helpers');
const { setUploadFiles, MINIMAL_WEBM, assertRichTextShownAsPlainText, runCreateAdvertisementFlow, runEditAdvertisementFlow, runEditAdvertisementFieldsFlow, runRestoreAdvertisementFlow, runCrossUserMediaReplaceFlow, cardByTitle, cardThumbnail, openCardOverlay, switchToEditMode, openActivityTab, saveAndWaitForIdle, closeOverlayToList, deleteAllGalleryItems, galleryItem, galleryOpenButton, uploadButton, addGalleryVideo, advertisementOverlay, quillEditor, adKindBadge } = require('./_flows/advertisement.flow');
const { runOpenFilterPanelFlow, runFillTitleFilterFlow, runApplyFilterFlow } = require('./_flows/advertisement-filter.flow');
const { confirmDeleteDialog } = require('./_flows/delete.flow');
const { closeEntityActivity, activityRow, activityVersion, activityChanges, activityValueToggle, activityRestoreButton } = require('./_flows/entity-activity.flow');
const { openTimelineOfActor, assertTimelineHasRows, timelineRows, feedChanges, feedChangesItem } = require('./_flows/timeline.flow');
const { lightbox, lightboxClose, lightboxSlide, lightboxThumb, lightboxThumbs, lightboxIframe, lightboxVideo, lightboxPlay } = require('./_flows/attachment.flow');
const { waitForVaadin } = require('./_flows/filter.flow');
const { issueApiKeyViaApi, createAdvertisementViaApi, seedTaxonsViaApi, createTaxon } = require('./_flows/seed.flow');
const { assertViewOverlayHasCategories } = require('./_flows/category.flow');

const LONG_TEST_TIMEOUT = 5 * 60 * 1000;

async function waitForOverlay(page, timeout = 10000) {
  await visibleOverlay(page).waitFor({ timeout });
}

/** Creates one advertisement as the given account through the REST API and returns its id. */
async function createAdViaApi(request, owner, { title, description, categoryIds, cityTaxonId }) {
  const ownerKey = await issueApiKeyViaApi(request, owner);
  const body = await createAdvertisementViaApi(request, ownerKey, {
    title, description, adKind: 'OFFER',
    ...(categoryIds && { categoryIds }),
    ...(cityTaxonId && { cityTaxonId }),
  });
  return body.id;
}

/** Narrows the advertisement list to the ads whose title contains the test's own tag. */
async function filterAdsByTag(page, tag) {
  await runOpenFilterPanelFlow(page, expect);
  await runFillTitleFilterFlow(page, tag);
  await runApplyFilterFlow(page, expect);
}

/** Concatenates the innerHTML of every change item of every timeline row whose change text contains the given text. */
async function collectTimelineHtml(page, text) {
  const rows = timelineRows(page);
  const rowCount = await rows.count();
  let html = '';
  for (let i = 0; i < rowCount; i++) {
    const changesText = await feedChanges(rows.nth(i)).textContent().catch(() => '');
    if (!changesText.includes(text)) continue;
    const items = feedChangesItem(rows.nth(i));
    const n = await items.count();
    for (let j = 0; j < n; j++) html += await items.nth(j).innerHTML();
  }
  return html;
}

/** Builds a string of exactly `length` characters that starts with `prefix` and never ends in a space. */
function maxText(prefix, filler, length) {
  return `${prefix} ${filler.repeat(Math.ceil(length / filler.length))}`.substring(0, length).replace(/\s$/, 'x');
}

/** Presses Tab and Shift+Tab through the open lightbox and expects the focus to stay inside it. */
async function expectTabFocusStaysInLightbox(page) {
  const focusState = () => lightbox(page).evaluate(el => ({ inside: el.contains(document.activeElement), active: document.activeElement.tagName, activeClass: String(document.activeElement.className) }));
  for (const key of ['Tab', 'Tab', 'Tab', 'Shift+Tab', 'Shift+Tab', 'Shift+Tab']) {
    await page.keyboard.press(key);
    await expect.poll(async () => { const s = await focusState(); return s.inside ? 'inside' : `outside: ${s.active}.${s.activeClass}`; }, { message: `focus after ${key}` }).toBe('inside');
  }
}

test.describe('Advertisement flow', () => {

  test('English user creates an advertisement — discard clears the form, YouTube clip, image and video, keyboard focus frame on gallery thumbnails, large view plays the video and closes, Tab focus stays in the large view on a photo and the YouTube clip, Escape closes only the large view, closing the large view returns the keyboard to the picture it was opened from and never takes it back later, card cover names the number of media files, two categories, city and listing type shown on the card and in the opened advertisement, author hint on the card, no feedback section', async ({ request, adminKey, userAccount, pageAs, unique }) => {
    const title = unique('EN Advertisement');
    const description = 'Advertisement created by English user with all media types: YouTube, image and video.';
    const electronics = await createTaxon(request, adminKey, unique, 'CATEGORY', 'Electronics', 'Електроніка');
    const vehicles = await createTaxon(request, adminKey, unique, 'CATEGORY', 'Vehicles', 'Транспорт');
    const lviv = await createTaxon(request, adminKey, unique, 'CITY', 'Lviv', 'Львів');
    const page = await pageAs(userAccount);
    await stubYoutubeEmbed(page);

    await test.step('Create an advertisement with two categories, a city and three media files — it is found in the list and its cover names three files', async () => {
      await runCreateAdvertisementFlow(page, expect, { title, description, screenshotPrefix: 'adv-english-user-create', categories: [electronics.nameEn, vehicles.nameEn], city: lviv.nameEn, adKind: 'Request' });
      await filterAdsByTag(page, title);
      await expect(cardThumbnail(cardByTitle(page, title).first())).toHaveAccessibleDescription(/3 media files|Медіафайлів: 3/);
    });

    await test.step('Open the video from the gallery — it plays in a large view that keeps the keyboard inside and closes with its button without pulling the keyboard back', async () => {
      await cardByTitle(page, title).first().click();
      await waitForOverlay(page);
      // WebM video is 3rd gallery item (YouTube=0, image=1, WebM=2)
      await galleryItem(page).nth(2).waitFor({ timeout: 5000 });
      await galleryOpenButton(galleryItem(page).nth(0)).evaluate(el => { window.__otherTile = el; });
      await galleryItem(page).nth(2).getByRole('button').click();
      await expect(lightbox(page)).toBeVisible();
      const videoEl = lightboxVideo(page);
      await expect(videoEl).toBeVisible();
      await expect(videoEl).toHaveAttribute('src', /.+/);
      await expect(lightboxSlide(page, 3)).toBeInViewport({ ratio: 0.99 });
      await screenshot(page, 'adv-english-user-create-large-view-video');
      await expectTabFocusStaysInLightbox(page);
      // Focus moved right after closing must not be pulled back by anything that runs on the later close event
      await lightboxClose(page).evaluate(close => new Promise(resolve => {
        close.closest('media-viewer').addEventListener('close', resolve, { once: true });
        // eslint-disable-next-line playwright/missing-playwright-await -- DOM call inside page code
        close.click();
        // eslint-disable-next-line playwright/missing-playwright-await -- DOM call inside page code
        window.__otherTile.focus();
      }));
      await expect(lightbox(page)).toBeHidden();
      await expect(galleryOpenButton(galleryItem(page).nth(0))).toBeFocused();
    });

    await test.step('Move to a gallery picture with the keyboard — a visible frame shows where you are', async () => {
      const first = galleryItem(page).nth(0).getByRole('button');
      await galleryItem(page).nth(1).getByRole('button').focus();
      await page.keyboard.press('Shift+Tab');
      await expect(first).toBeFocused();
      await expect(first).toHaveCSS('outline-style', 'solid');
      await expect(first).toHaveCSS('outline-width', '2px');
      await screenshot(page, 'adv-english-user-create-gallery-focus');
    });

    await test.step('Open a picture from the gallery and press the arrow key — the keyboard stays inside the large view and the next thumbnail is marked as current, then closing returns the keyboard to the picture', async () => {
      await galleryItem(page).nth(1).waitFor({ timeout: 5000 });
      await galleryOpenButton(galleryItem(page).nth(1)).click();
      await expect(lightbox(page)).toBeVisible();
      await expectTabFocusStaysInLightbox(page);
      await page.keyboard.press('ArrowRight');
      await expect(lightboxThumb(page, 2)).toHaveAttribute('aria-current', 'true');
      await lightboxClose(page).click();
      await expect(lightbox(page)).toBeHidden();
      await expect(galleryOpenButton(galleryItem(page).nth(1))).toBeFocused();
    });

    await test.step('Open the YouTube clip, start it and press Escape on the close button — the keyboard leaves the clip with Tab and Escape closes only the large view', async () => {
      await galleryItem(page).nth(0).waitFor({ timeout: 5000 });
      await galleryOpenButton(galleryItem(page).nth(0)).click();
      await expect(lightbox(page)).toBeVisible();
      await expect(lightboxPlay(page, 1)).toBeVisible();
      await expect(lightboxIframe(page)).toHaveCount(0);
      await expect(lightboxSlide(page, 1)).toBeInViewport({ ratio: 0.99 });
      await screenshot(page, 'adv-english-user-create-large-view-youtube');
      await page.route('https://www.youtube.com/embed/**', route => route.fulfill({ status: 200, contentType: 'text/html', body: '<!doctype html><html><body><button>Inside</button></body></html>' }));
      await lightboxPlay(page, 1).click();
      await expect(lightboxIframe(page)).toBeVisible();
      await lightboxIframe(page).contentFrame().getByRole('button', { name: 'Inside' }).focus();
      await expectTabFocusStaysInLightbox(page);
      await lightboxClose(page).focus();
      await page.keyboard.press('Escape');
      await expect(lightbox(page)).toBeHidden();
      await expect(advertisementOverlay(page)).toBeVisible();
      await closeOverlay(page);
    });

    await test.step("Hover over the author on the card — a hint shows the author's e-mail", async () => {
      const author = cardByTitle(page, title).first().getByTestId('entity-meta').getByText('Author:');
      await author.hover({ timeout: 2000 });
      await expect(author).toHaveAttribute('title', /@/);
    });

    await test.step('Compare the card and the opened advertisement — all details appear in the expected order', async () => {
      const card = cardByTitle(page, title).first();
      await expect(card).toBeVisible();
      await assertVerticalOrder(page, expect, [
        card.getByRole('heading'),
        card.getByTestId('advertisement-card-description'),
        categoryChips(card),
        cityChips(card),
        adKindBadge(card),
        card.getByTestId('entity-meta'),
      ], 'adv-english-user-create-card-field-order');

      await card.click();
      await waitForOverlay(page);
      const createdOverlay = advertisementOverlay(page);
      await assertVerticalOrder(page, expect, [
        overlayCardHeader(createdOverlay, 'Advertisement'),
        createdOverlay.getByRole('heading', { name: title, exact: true }),
        createdOverlay.getByTestId('overlay-view-description'),
        categoryChips(createdOverlay),
        cityChips(createdOverlay),
        adKindBadge(createdOverlay),
      ], 'adv-english-user-create-opened-field-order');
      await expect(createdOverlay.getByTestId('entity-meta')).toBeVisible();
      await closeOverlay(page);
    });

    await test.step('Use the card with the keyboard — Enter opens view and edit, Space on Share opens no window', async () => {
      const card = cardByTitle(page, title).first();
      await card.getByRole('heading').getByRole('button').focus();
      await page.keyboard.press('Enter');
      await waitForOverlay(page);
      await expect(advertisementOverlay(page).getByRole('heading', { name: title, exact: true })).toBeVisible();
      await closeOverlay(page);

      await card.getByRole('button', { name: 'Edit', exact: true }).focus();
      await page.keyboard.press('Enter');
      await waitForOverlay(page);
      await expect(advertisementOverlay(page).getByTestId('advertisement-overlay-field-title')).toBeVisible();
      await screenshot(page, 'adv-english-user-keyboard-edit');
      await closeOverlay(page);

      await card.getByRole('button', { name: 'Share', exact: true }).focus();
      await page.keyboard.press('Space');
      await waitForVaadin(page);
      await expect(page.getByRole('dialog')).toHaveCount(0);
      await screenshot(page, 'adv-english-user-keyboard-share-no-dialog', card);
    });

    await test.step('Open the advertisement again — it has no feedback section', async () => {
      await cardByTitle(page, title).first().click();
      await waitForOverlay(page);

      await assertAbsent(expect, advertisementOverlay(page).getByTestId('feedback-panel'));

      await closeOverlay(page);
    });
  });

  test('English user creates a minimal advertisement — no category, no city: those rows are absent, card and opened advertisement keep the order title, description, listing type badge, author line, delete', async ({ userAccount, pageAs, unique }) => {
    const title = unique('Minimal EN Advertisement');
    const page = await pageAs(userAccount);
    await stubYoutubeEmbed(page);

    await test.step('Create an advertisement with no category and no city — it is found in the list', async () => {
      await runCreateAdvertisementFlow(page, expect, {
        title, description: 'No category, no city on this one.',
        categories: [], city: null, adKind: 'Offer',
        screenshotPrefix: 'adv-minimal',
      });
      await filterAdsByTag(page, title);
    });

    await test.step('Look at the card — there are no category or city labels and the rest is in order', async () => {
      const card = cardByTitle(page, title).first();
      await expect(card).toBeVisible();
      await assertAbsent(expect, card.getByRole('list', { name: /categories:|city:|категорії:|місто:/i }));
      await assertVerticalOrder(page, expect, [
        card.getByRole('heading'),
        card.getByTestId('advertisement-card-description'),
        adKindBadge(card),
        card.getByTestId('entity-meta'),
      ], 'adv-minimal-card-order');
    });

    await test.step('Open the advertisement — there are no category or city labels and the rest is in order', async () => {
      await cardByTitle(page, title).first().click();
      await waitForOverlay(page);
      const minimalOverlay = advertisementOverlay(page);
      await assertAbsent(expect, categoryChips(minimalOverlay));
      await assertAbsent(expect, cityChips(minimalOverlay));
      await assertVerticalOrder(page, expect, [
        overlayCardHeader(minimalOverlay, 'Advertisement'),
        minimalOverlay.getByRole('heading', { name: title, exact: true }),
        minimalOverlay.getByTestId('overlay-view-description'),
        adKindBadge(minimalOverlay),
      ], 'adv-minimal-overlay-order');
      await expect(minimalOverlay.getByTestId('entity-meta')).toBeVisible();
      await closeOverlay(page);
    });

    await test.step('Delete the advertisement — its card is gone', async () => {
      await cardByTitle(page, title).first().getByRole('button', { name: /^(delete|видалити)$/i }).click();
      await confirmDeleteDialog(page);
      await expect(cardByTitle(page, title)).toHaveCount(0);
      await screenshot(page, 'adv-minimal-deleted');
      await closeNotification(page);
    });
  });

  test('English user creates, edits and restores an advertisement — YouTube clip, image and video with a single activity row, discard, two saves with activity diff, all text formats in view and card, format-only edit, outer breadcrumb link closes directly to the list, administrator timeline check, restore shows activity diff with restored media and text, view and card updated', async ({ createUser, adminAccount, pageAs, unique }) => {
    test.setTimeout(LONG_TEST_TIMEOUT);
    const owner = await createUser();
    const tag = unique('EN story');
    const original = { title: `${tag} Advertisement`, description: 'Advertisement created by English user with all media types: YouTube, image and video.' };
    const updated = { title: `${tag} Advertisement Updated`, description: 'Updated description for the EN advertisement.' };
    const page = await pageAs(owner);
    await stubYoutubeEmbed(page);

    await test.step('Create an advertisement with a YouTube clip, a picture and a video — its history has one entry', async () => {
      await runCreateAdvertisementFlow(page, expect, { title: original.title, description: original.description, screenshotPrefix: 'adv-english-user-story-create' });
      await filterAdsByTag(page, tag);
    });

    await test.step('Edit it several times, with text formatting — unsaved changes can be discarded and saved ones show in history', async () => {
      await runEditAdvertisementFlow(page, expect, {
        originalTitle: original.title, originalDescription: original.description,
        newTitle: updated.title,       newDescription: updated.description,
        startingVersion: 1,
        startingVisibleRows: 1,
        richText: true,
        verifyOuterLinkClosesToList: true,
        screenshotPrefix: 'adv-english-user-edit',
      });
    });

    await test.step("Open the timeline as an administrator — the owner's changes are listed with readable text", async () => {
      const adminPage = await pageAs(adminAccount);
      await openTimelineOfActor(adminPage, expect, owner.name, updated.title);
      await assertTimelineHasRows(adminPage, expect, { action: 'updated', entityType: 'advertisement', minCount: 2, allFieldsText: [updated.title], screenshotName: 'adv-english-user-edit-timeline-admin' });
      assertRichTextShownAsPlainText(expect, await collectTimelineHtml(adminPage, updated.title), 'timeline');
    });

    await test.step('Restore the first version — the old text and pictures come back and show in history', async () => {
      await runRestoreAdvertisementFlow(page, expect, {
        currentTitle: updated.title,
        restoredTitle: original.title, restoredDescription: original.description,
        rowsBeforeRestore: 4,
        targetRestoredVersion: 5,
        screenshotPrefix: 'adv-english-user-restore',
      });
    });
  });

  test('Ukrainian user creates, edits and restores an advertisement — YouTube clip, image and video with a single activity row, discard, two saves with activity diff, administrator timeline check, restore shows activity diff with restored media and text, view and card updated', async ({ createUser, adminAccount, pageAs, unique }) => {
    test.setTimeout(LONG_TEST_TIMEOUT);
    const owner = await createUser({ locale: 'uk' });
    const tag = unique('UK Оголошення');
    const original = { title: `${tag} створене`, description: 'Оголошення створене українським користувачем з усіма типами медіа: YouTube, зображення та відео.' };
    const updated = { title: `${tag} оновлене`, description: 'Оновлений опис для UK оголошення.' };
    const page = await pageAs(owner);
    await stubYoutubeEmbed(page);

    await test.step('Create an advertisement in Ukrainian with a clip, a picture and a video — its history has one entry', async () => {
      await runCreateAdvertisementFlow(page, expect, { title: original.title, description: original.description, screenshotPrefix: 'adv-ukrainian-user-create', locale: 'uk' });
      await filterAdsByTag(page, tag);
    });

    await test.step('Edit it and save twice — unsaved changes can be discarded and saved ones show in history', async () => {
      await runEditAdvertisementFlow(page, expect, {
        originalTitle: original.title, originalDescription: original.description,
        newTitle: updated.title,       newDescription: updated.description,
        screenshotPrefix: 'adv-ukrainian-user-edit',
      });
    });

    await test.step("Open the timeline as an administrator — the owner's changes are listed", async () => {
      const adminPage = await pageAs(adminAccount);
      await openTimelineOfActor(adminPage, expect, owner.name, updated.title);
      await assertTimelineHasRows(adminPage, expect, { action: 'updated', entityType: 'advertisement', minCount: 2, allFieldsText: [updated.title, updated.description], screenshotName: 'adv-ukrainian-user-edit-timeline-admin' });
    });

    await test.step('Restore the first version — the old text and pictures come back and show in history', async () => {
      await runRestoreAdvertisementFlow(page, expect, {
        currentTitle: updated.title,
        restoredTitle: original.title, restoredDescription: original.description,
        screenshotPrefix: 'adv-ukrainian-user-restore',
      });
    });
  });

  test('moderator edits an English advertisement — no creation badge on an advertisement made in the UI, discard, two saves with activity diff, timeline check', async ({ createUser, pageAs, unique }) => {
    const owner = await createUser();
    const moderator = await createUser({ role: 'MODERATOR' });
    const tag = unique('Moderated');
    const original = { title: `${tag} Advertisement`, description: 'Advertisement created by English user with all media types: YouTube, image and video.' };
    const updated = { title: `${tag} Advertisement Moderated`, description: 'Description updated by moderator.' };

    const ownerPage = await pageAs(owner);

    await test.step('Create an advertisement as its owner — it is saved with a clip, a picture and a video', async () => {
      await stubYoutubeEmbed(ownerPage);
      await runCreateAdvertisementFlow(ownerPage, expect, { title: original.title, description: original.description, screenshotPrefix: 'adv-moderator-owner-create' });
    });

    const page = await pageAs(moderator);

    await test.step('Find the advertisement as a moderator — the list is narrowed to it', async () => {
      await stubYoutubeEmbed(page);
      await filterAdsByTag(page, tag);
    });

    await test.step('Open the advertisement as a moderator — it is not marked as created through the API', async () => {
      const viewOverlay = await openCardOverlay(page, cardByTitle(page, original.title));
      await expect(viewOverlay.getByText('Created through the API')).toHaveCount(0);
      await closeOverlay(page);
      await screenshot(page, 'adv-moderator-view-closed', cardByTitle(page, original.title));
    });

    await test.step('Edit it as the moderator — unsaved changes can be discarded and two saves show in history', async () => {
      await runEditAdvertisementFlow(page, expect, {
        originalTitle:       original.title,
        originalDescription: original.description,
        newTitle:            updated.title,
        newDescription:      updated.description,
        startingVersion:     1,
        checkCurrentBadge:   true,
        richText:            true,
        screenshotPrefix:    'adv-moderator-edit',
      });
    });

    await test.step("Open the timeline — the moderator's changes are listed under their name", async () => {
      await openTimelineOfActor(page, expect, moderator.name, updated.title);
      await assertTimelineHasRows(page, expect, { action: 'updated', entityType: 'advertisement', minCount: 3, allFieldsText: [updated.title], actorText: moderator.name, screenshotName: 'timeline-moderator-edit-ad' });
    });
  });

  test('owner and moderator edit the same advertisement in two sessions — stale save shows a conflict, first save wins, creation badge in view mode only for the moderator, anonymous visitor sees none', async ({ request, createUser, moderatorAccount, pageAs, page: anonymousPage, unique }) => {
    const owner = await createUser();
    const title = unique('Concurrent Edit Conflict Ad');
    await createAdViaApi(request, owner, { title, description: 'Ad for optimistic locking conflict test.' });

    const page = await pageAs(owner);
    const page2 = await pageAs(moderatorAccount);

    await test.step('Find the advertisement as its owner and as a moderator — both lists are narrowed to it', async () => {
      await filterAdsByTag(page, title);
      await filterAdsByTag(page2, title);
    });

    // Both sessions open the same ad for edit before either one saves — both load the same version.
    const overlay1 = await test.step('Open the advertisement as its owner — it is not marked as created through the API', async () => {
      const overlay1 = await openCardOverlay(page, cardByTitle(page, title), 'adv-conflict-session1');
      await expect(overlay1.getByText('Created through the API')).toHaveCount(0);
      return overlay1;
    });

    await test.step('Start editing as the owner — the edit form opens', async () => {
      await switchToEditMode(page, overlay1, 'adv-conflict-session1');
    });

    const overlay2 = await test.step('Open the advertisement as a moderator — it is marked as created through the API', async () => {
      const overlay2 = await openCardOverlay(page2, cardByTitle(page2, title));
      await expect(overlay2.getByText('Created through the API')).toBeVisible();
      await screenshot(page2, 'adv-conflict-session2-moderator-view-badge');
      return overlay2;
    });

    await test.step('Start editing as the moderator — the edit form opens before anything is saved', async () => {
      await switchToEditMode(page2, overlay2);
    });

    await test.step('Open the advertisement without signing in — it is not marked as created through the API', async () => {
      await anonymousPage.goto('/');
      await filterAdsByTag(anonymousPage, title);
      const anonymousOverlay = await openCardOverlay(anonymousPage, cardByTitle(anonymousPage, title), 'adv-conflict-anonymous');
      await expect(anonymousOverlay.getByText('Created through the API')).toHaveCount(0);
      await closeOverlay(anonymousPage);
    });

    // Session 1 saves first — succeeds, bumps the version.
    await test.step("Save the owner's change first — it is accepted", async () => {
      await overlay1.getByTestId('advertisement-overlay-field-title').getByRole('textbox').fill(`${title} - saved first`);
      await saveAndWaitForIdle(page, expect, overlay1, 'adv-conflict-session1');
    });

    // Session 2 still holds the stale version loaded before session 1's save — its save must be rejected, not silently overwrite.
    await test.step("Save the moderator's change on the outdated copy — it is refused as changed by someone else", async () => {
      await overlay2.getByTestId('advertisement-overlay-field-title').getByRole('textbox').fill(`${title} - saved second`);
      await overlay2.getByRole('button', { name: /зберегти|save/i }).click();
      await expect(notification(page2)).toContainText(/modified by another|змінено в іншій/i, { timeout: 8000 });
      await screenshot(page2, 'adv-conflict-session2-conflict-notification');
      await closeNotification(page2);
    });

    await test.step('Close the editor — the list shows only the first save', async () => {
      await closeOverlayToList(page, overlay1);
      await expect(cardByTitle(page, `${title} - saved first`)).toBeVisible();
      await expect(cardByTitle(page, `${title} - saved second`)).toHaveCount(0);
      await screenshot(page, 'adv-conflict-list-first-save-wins', cardByTitle(page, `${title} - saved first`));
    });
  });

  test('administrator edits a Ukrainian advertisement — discard, two saves with activity diff, all text formats, timeline check', async ({ createUser, pageAs, unique }) => {
    const owner = await createUser({ locale: 'uk' });
    const admin = await createUser({ role: 'ADMIN' });
    const tag = unique('UK Оголошення');
    const original = { title: `${tag} створене`, description: 'Оголошення створене українським користувачем з усіма типами медіа: YouTube, зображення та відео.' };
    const updated = { title: `${tag} Адмін`, description: 'Опис оновлений адміністратором.' };

    const ownerPage = await pageAs(owner);

    await test.step('Create an advertisement in Ukrainian as its owner — it is saved with a clip, a picture and a video', async () => {
      await stubYoutubeEmbed(ownerPage);
      await runCreateAdvertisementFlow(ownerPage, expect, { title: original.title, description: original.description, screenshotPrefix: 'adv-administrator-owner-create', locale: 'uk' });
    });

    const page = await pageAs(admin);

    await test.step('Find the advertisement as an administrator — the list is narrowed to it', async () => {
      await stubYoutubeEmbed(page);
      await filterAdsByTag(page, tag);
    });

    await test.step('Edit it as the administrator — unsaved changes can be discarded and two saves show in history', async () => {
      await runEditAdvertisementFlow(page, expect, {
        originalTitle:       original.title,
        originalDescription: original.description,
        newTitle:            updated.title,
        newDescription:      updated.description,
        startingVersion:     1,
        checkCurrentBadge:   true,
        richText:            true,
        screenshotPrefix:    'adv-administrator-edit-ukrainian',
      });
    });

    await test.step("Open the timeline — the administrator's changes are listed under their name", async () => {
      await openTimelineOfActor(page, expect, admin.name, updated.title);
      await assertTimelineHasRows(page, expect, { action: 'updated', entityType: 'advertisement', minCount: 3, allFieldsText: [updated.title], actorText: admin.name, screenshotName: 'timeline-administrator-edit-ad' });
    });
  });

  test('administrator sets the fields of a Ukrainian advertisement — category added and removed with diff, city set with diff and chip in the view, listing type set with diff and badge in the view, timeline check', async ({ createUser, pageAs, adminKey, request, unique }) => {
    const owner = await createUser({ locale: 'uk' });
    const admin = await createUser({ role: 'ADMIN' });
    const vehicles = await createTaxon(request, adminKey, unique, 'CATEGORY', 'Vehicles', 'Транспорт');
    const kyiv = await createTaxon(request, adminKey, unique, 'CITY', 'Kyiv', 'Київ');
    const tag = unique('UK Поля');
    const ad = { title: `${tag} оголошення`, description: 'Оголошення для перевірки полів.' };

    await test.step('Add an advertisement for a Ukrainian user through the API — it is accepted', async () => {
      await createAdViaApi(request, owner, ad);
    });

    const page = await pageAs(admin);

    await test.step('Find the advertisement as an administrator — the list is narrowed to it', async () => {
      await filterAdsByTag(page, tag);
    });

    await test.step('Set category, city and kind one by one — every change shows in history, view and card', async () => {
      await runEditAdvertisementFieldsFlow(page, expect, {
        ...ad, categoryName: vehicles.nameEn, cityName: kyiv.nameEn, adKindName: 'Product', screenshotPrefix: 'adv-administrator-fields-ukrainian',
      });
    });

    await test.step('Open the timeline — the changes are listed with the category shown by name', async () => {
      await openTimelineOfActor(page, expect, admin.name, ad.title);
      // changesText confirms the Timeline tab resolves the category id to its name, not the raw taxon id.
      await assertTimelineHasRows(page, expect, { action: 'updated', entityType: 'advertisement', minCount: 4, allFieldsText: [ad.title], actorText: admin.name, changesText: vehicles.nameEn, screenshotName: 'timeline-administrator-fields-ad' });
    });
  });

  for (const { actor, role } of [{ actor: 'moderator', role: 'MODERATOR' }, { actor: 'administrator', role: 'ADMIN' }]) {
    test(`${actor} replaces media on another user's advertisement — image added and replaced with activity diff, one current badge, timeline check`, async ({ createUser, pageAs, request, unique }) => {
      const owner = await createUser();
      const editor = await createUser({ role });
      const tag = unique('Media');
      const title = `${tag} Advertisement`;

      await test.step('Add an advertisement owned by another user through the API — it is accepted', async () => {
        await createAdViaApi(request, owner, { title, description: 'Advertisement for the media check.' });
      });

      const page = await pageAs(editor);

      await test.step('Find the advertisement as the editor — the list is narrowed to it', async () => {
        await filterAdsByTag(page, tag);
      });

      await test.step('Add a picture and then replace it — both changes show in history with one current mark', async () => {
        await runCrossUserMediaReplaceFlow(page, expect, { adTitle: title, startingVersion: 1, screenshotPrefix: `adv-${actor}-media` });
      });

      await test.step("Open the timeline — the editor's changes are listed under their name", async () => {
        await openTimelineOfActor(page, expect, editor.name, title);
        await assertTimelineHasRows(page, expect, { action: 'updated', entityType: 'advertisement', minCount: 2, allFieldsText: [title], actorText: editor.name, screenshotName: `timeline-${actor}-media-ad` });
      });
    });
  }

  test('English user checks the large media view — invalid video address shows an error, the YouTube clip starts only after its play button is pressed, switching from the YouTube clip to the picture removes the clip, switching from the video to the picture, the video leaves the view, Escape returns the keyboard to the card cover, jumping and pressing the arrows mark no thumbnail passed on the way, an interrupted jump keeps the thumbnail of the slide in view, a second clip starts with its time mark kept', async ({ userAccount, pageAs, unique, runId }) => {
    const title = unique('Lightbox Test Ad');
    const imgPath = `/tmp/lightbox-avatar-${runId}.png`;
    writeAvatarPng('lightbox', imgPath);
    const page = await pageAs(userAccount);
    await stubYoutubeEmbed(page);
    const VIMEO_URL = 'https://player.vimeo.com/video/1#t=30s';
    await page.route('https://player.vimeo.com/video/**', route => route.fulfill({ status: 200, contentType: 'text/html', body: '<!doctype html><html><body></body></html>' }));

    await test.step('Create an advertisement with two clips, a picture and a video — a wrong video address is refused first and then it is saved', async () => {
      // Create ad with YouTube + image + WebM + Vimeo
      await page.getByRole('button', { name: /add advertisement|додати оголошення/i }).click();
      await waitForOverlay(page);
      const ov = advertisementOverlay(page);
      await ov.getByTestId('advertisement-overlay-field-title').getByRole('textbox').fill(title);
      await quillEditor(ov.getByTestId('advertisement-overlay-field-description')).fill('YouTube lightbox test');
      await addGalleryVideo(ov, 'https://example.com/not-a-video');
      await expect(page.getByTestId('notification-error').filter({ hasText: /Invalid video URL/ }).first()).toBeVisible();
      await screenshot(page, 'lightbox-invalid-video-url');
      await closeNotification(page);
      await expect(galleryItem(ov)).toHaveCount(0);
      await addGalleryVideo(ov, YT_URL);
      await galleryItem(ov).first().waitFor({ timeout: 10000 });
      await setUploadFiles(ov, imgPath);
      await galleryItem(ov).nth(1).waitFor({ timeout: 10000 });
      await setUploadFiles(ov, { name: 'lightbox-test.webm', mimeType: 'video/webm', buffer: MINIMAL_WEBM });
      await galleryItem(ov).nth(2).waitFor({ timeout: 15000 });
      await addGalleryVideo(ov, VIMEO_URL);
      await galleryItem(ov).nth(3).waitFor({ timeout: 10000 });
      await screenshot(page, 'lightbox-form-four-media', galleryItem(ov).nth(3));
      await ov.getByRole('button', { name: /зберегти|save/i }).click();
      await waitForOverlayClosed(page);
      await closeNotification(page);
      if (fs.existsSync(imgPath)) fs.unlinkSync(imgPath);
    });

    await test.step('Open the media from the card — the large view shows the play button of the YouTube clip and four thumbnails', async () => {
      await filterAdsByTag(page, title);
      await cardThumbnail(cardByTitle(page, title).first()).click();
      await expect(lightboxClose(page)).toBeVisible();
      await expect(lightboxSlide(page, 1)).toBeInViewport({ ratio: 0.99 });
      await screenshot(page, 'lightbox-youtube');

      // Strip: YouTube(0) + image(1) + WebM(2) + Vimeo(3)
      await expect(lightboxThumbs(page)).toHaveCount(4);
      await expect(lightboxPlay(page, 1)).toBeVisible();
      await expect(lightboxIframe(page)).toHaveCount(0);
    });

    const marked = () => page.evaluate(() => window.__marked);
    const backToFirst = async () => {
      await lightboxThumb(page, 0).click();
      await expect(lightboxSlide(page, 1)).toBeInViewport({ ratio: 0.99 });
      await page.evaluate(() => { window.__marked = []; });
    };

    await test.step('Jump from the first thumbnail to the last — no thumbnail in between is marked on the way and the second clip starts with its time mark', async () => {
      const labels = await lightboxThumbs(page).evaluateAll(thumbs => thumbs.map(t => t.getAttribute('aria-label')));
      await lightbox(page).evaluate(dialog => {
        window.__marked = [];
        new MutationObserver(records => records.forEach(({ target }) => {
          // eslint-disable-next-line playwright/missing-playwright-await -- DOM call inside page code
          if (target.getAttribute('aria-current') === 'true') window.__marked.push(target.getAttribute('aria-label'));
        })).observe(dialog, { subtree: true, attributeFilter: ['aria-current'] });
      });
      await lightboxThumb(page, 3).click();
      await expect(lightboxSlide(page, 4)).toBeInViewport({ ratio: 0.99 });
      await expect.poll(marked).toEqual([labels[3]]);
      await lightboxPlay(page, 4).click();
      await expect(lightboxIframe(page)).toHaveAttribute('src', 'https://player.vimeo.com/video/1?autoplay=1#t=30s');
    });

    await test.step('Press the right arrow twice at once — the third slide is shown and no thumbnail flickers back', async () => {
      await backToFirst();
      const labels = await lightboxThumbs(page).evaluateAll(thumbs => thumbs.map(t => t.getAttribute('aria-label')));
      await page.keyboard.press('ArrowRight');
      await page.keyboard.press('ArrowRight');
      await expect(lightboxSlide(page, 3)).toBeInViewport({ ratio: 0.99 });
      await expect.poll(marked).toEqual([labels[1], labels[2]]);
    });

    await test.step('Interrupt a jump with a swipe — the thumbnail of the slide in view is marked', async () => {
      await backToFirst();
      await lightboxThumb(page, 3).evaluate(el => { window.__lastThumb = el; });
      await lightboxSlide(page, 1).evaluate(slide => {
        // eslint-disable-next-line playwright/missing-playwright-await -- DOM call inside page code
        window.__lastThumb.click();
        // eslint-disable-next-line playwright/missing-playwright-await -- DOM call inside page code
        slide.dispatchEvent(new PointerEvent('pointerdown', { bubbles: true }));
        slide.parentElement.scrollTo({ left: slide.offsetWidth * 2, behavior: 'instant' });
      });
      await expect(lightboxSlide(page, 3)).toBeInViewport({ ratio: 0.99 });
      await expect(lightboxThumb(page, 2)).toHaveAttribute('aria-current', 'true');
      await backToFirst();
    });

    await test.step('Press the play button — the YouTube clip appears', async () => {
      await lightboxPlay(page, 1).click();
      await expect(lightboxIframe(page)).toHaveAttribute('src', /youtube\.com\/embed/);
    });

    await test.step('Switch from the YouTube clip to the picture — the clip is removed', async () => {
      await lightboxThumb(page, 1).click();
      await expect(lightbox(page).getByRole('img', { name: path.basename(imgPath) })).toBeVisible();
      await expect(lightboxIframe(page)).toHaveCount(0);
      await expect(lightboxSlide(page, 2)).toBeInViewport({ ratio: 0.99 });
      await screenshot(page, 'lightbox-image');
    });

    await test.step('Switch from the picture to the video — the video player appears', async () => {
      await lightboxThumb(page, 2).click();
      await expect(lightboxVideo(page)).toBeInViewport();
      await expect(lightboxVideo(page)).toHaveAttribute('src', /.+/);
      await expect(lightboxSlide(page, 3)).toBeInViewport({ ratio: 0.99 });
      await screenshot(page, 'lightbox-webm');
    });

    await test.step('Switch from the video back to the picture — the video is out of sight', async () => {
      await lightboxThumb(page, 1).click();
      await expect(lightbox(page).getByRole('img', { name: path.basename(imgPath) })).toBeVisible();
      await expect(lightboxVideo(page)).not.toBeInViewport();
      await expect(lightboxSlide(page, 2)).toBeInViewport({ ratio: 0.99 });
      await screenshot(page, 'lightbox-video-stopped');
    });

    await test.step('Press Escape — the large view closes and the keyboard is back on the card cover', async () => {
      await page.keyboard.press('Escape');
      await expect(lightboxClose(page)).toBeHidden();
      await expect(cardThumbnail(cardByTitle(page, title).first())).toBeFocused();
      await screenshot(page, 'lightbox-closed', cardByTitle(page, title).first());
    });
  });

  test('administrator checks a long description — activity diff shows all fields, collapsible value, truncated card, collapsible value in the timeline', async ({ request, adminAccount, pageAs, unique }) => {
    const AUDIT_VALUE_LIMIT = 600; // the audit view cuts a value at this many characters
    const SENTENCE = 'This description is intentionally long to test the three-line clamp on the advertisement card. ';
    const LONG_DESC = SENTENCE.repeat(Math.ceil((AUDIT_VALUE_LIMIT + 100) / SENTENCE.length)).trim();
    const SHORT_DESC = 'Short initial description for expand test.';
    const TITLE = unique('Expand Toggle Test Ad');

    await createAdViaApi(request, adminAccount, { title: TITLE, description: SHORT_DESC });
    const page = await pageAs(adminAccount);

    const overlay = await test.step('Replace the short description with a very long one — it is saved', async () => {
      await filterAdsByTag(page, TITLE);

      const overlay = await openCardOverlay(page, cardByTitle(page, TITLE), 'trunc');
      await switchToEditMode(page, overlay, 'trunc');
      await quillEditor(overlay.getByTestId('advertisement-overlay-field-description')).fill(LONG_DESC);
      await saveAndWaitForIdle(page, expect, overlay, 'trunc');
      return overlay;
    });

    await test.step('Open the change history — all fields are listed and the long text can be expanded and collapsed', async () => {
      const activityList = await openActivityTab(overlay);
      const changes = activityChanges(activityRow(activityList).nth(0));
      await expect(changes).toContainText(TITLE);
      await expect(changes).toContainText(SHORT_DESC.substring(0, 20));

      const valueToggle = activityValueToggle(changes);
      await expect(valueToggle).toBeVisible();
      await expect(valueToggle).toHaveCount(1);
      await expect(valueToggle).toHaveAttribute('aria-expanded', 'false');
      await screenshot(page, 'trunc-activity-diff-collapsed');

      await valueToggle.click();
      await expect(valueToggle).toHaveAttribute('aria-expanded', 'true');
      await screenshot(page, 'trunc-activity-diff-expanded');

      await valueToggle.click();
      await expect(valueToggle).toHaveAttribute('aria-expanded', 'false');
      await screenshot(page, 'trunc-activity-diff-recollapsed');
    });

    await test.step('Look at the card — the description is cut to three lines', async () => {
      await closeOverlayToList(page, overlay);
      const card = cardByTitle(page, TITLE);
      await expect(card).toBeVisible();
      const description = card.getByTestId('advertisement-card-description');
      await expect(description).toBeVisible();
      await expect(description).toHaveCSS('-webkit-line-clamp', '3');
      await expect.poll(() => description.evaluate(el => el.scrollHeight > el.clientHeight)).toBe(true);
      await screenshot(page, 'trunc-card-collapsed', card);
    });

    await test.step('Open the timeline in a narrow window — the long text expands without covering the next field', async () => {
      // a wide window fits the value, cut at 600 characters, in three lines, so the toggle only shows in a narrow one
      await page.setViewportSize({ width: 700, height: 900 });
      await openTimelineOfActor(page, expect, adminAccount.name, TITLE);
      const changes = feedChanges(timelineRows(page, { action: 'updated', entityType: 'advertisement', text: TITLE }).first());
      const descriptionField = feedChangesItem(changes).filter({ hasText: /Description:/ });
      const nextField = feedChangesItem(changes).filter({ hasText: /Advertisement kind:/ });
      const valueToggle = activityValueToggle(changes);
      await expect(valueToggle).toHaveCount(1);
      await expect(valueToggle).toHaveAttribute('aria-expanded', 'false');
      await assertVerticalOrder(page, expect, [descriptionField, valueToggle, nextField], 'trunc-timeline-diff-collapsed');
      const collapsedHeight = (await descriptionField.boundingBox()).height;

      await valueToggle.click();
      await expect(valueToggle).toHaveAttribute('aria-expanded', 'true');
      await assertVerticalOrder(page, expect, [descriptionField, valueToggle, nextField], 'trunc-timeline-diff-expanded');
      expect((await descriptionField.boundingBox()).height, 'the expanded field must be taller than the collapsed one').toBeGreaterThan(collapsedHeight);
      const toggleBox = await valueToggle.boundingBox();
      const nextBox = await nextField.boundingBox();
      expect(toggleBox.y + toggleBox.height, 'the toggle must not cover the next field').toBeLessThanOrEqual(nextBox.y + 1);

      await valueToggle.click();
      await expect(valueToggle).toHaveAttribute('aria-expanded', 'false');
      await screenshot(page, 'trunc-timeline-diff-recollapsed');
    });
  });

  test('English user opens a deep link — the direct address /ads/:id opens the correct advertisement, share button copies the link, upload after the direct visit, sitemap.xml lists the advertisement, a Ukrainian user opens the same link with the category in Ukrainian', async ({ request, adminKey, createUser, pageAs, unique }) => {
    const title = unique('Deep Link Test Advertisement');
    const vehicles = await createTaxon(request, adminKey, unique, 'CATEGORY', 'Vehicles', 'Транспорт');
    const owner = await createUser();
    const ukViewer = await createUser({ locale: 'uk' });
    const createdId = await createAdViaApi(request, owner, { title, description: 'Advertisement used to verify the /ads/:id deep link.', categoryIds: [vehicles.id] });

    const page = await pageAs(owner);
    const card = cardByTitle(page, title);
    const adId = String(createdId);
    const overlay = advertisementOverlay(page);

    await test.step('Find the advertisement in the list — its card is shown', async () => {
      await filterAdsByTag(page, title);

      await card.first().waitFor({ timeout: 5000 });
      await expect(card.first()).toHaveAttribute('data-ad-id', adId);
    });

    await test.step("Open the advertisement's own address — the advertisement opens with its title", async () => {
      await page.goto(`/ads/${adId}`);
      await overlay.waitFor({ timeout: 10000 });
      await expect(overlay.getByRole('heading', { name: title, exact: true })).toBeVisible();
      await expect(page).toHaveURL(new RegExp(`/ads/${adId}$`));
      await screenshot(page, 'adv-deep-link-opened');
    });

    await test.step('Press the share button — a message says the link was copied', async () => {
      // navigator.share is missing in headless Chromium; stub clipboard.writeText so the fallback resolves without OS permissions.
      await page.evaluate(() => {
        navigator.clipboard.writeText = () => Promise.resolve();
      });
      await overlay.getByRole('button', { name: /share|поділитись/i }).click();
      await notification(page).filter({ hasText: /link copied/i }).first().waitFor({ timeout: 5000 });
      await screenshot(page, 'adv-deep-link-share-copied');
      await closeNotification(page);
      await closeOverlay(page);
    });

    await test.step('Open the direct link and add a video — the file is accepted and saved, the card cover shows the video without a picture', async () => {
      await page.goto(`/ads/${adId}`);
      await overlay.waitFor({ timeout: 10000 });
      await switchToEditMode(page, overlay, 'adv-deep-link-upload');
      await setUploadFiles(overlay, { name: 'deep-link.webm', mimeType: 'video/webm', buffer: MINIMAL_WEBM });
      await galleryItem(overlay).first().waitFor({ timeout: 15000 });
      await screenshot(page, 'adv-deep-link-upload-video-added', galleryItem(overlay).first());
      await saveAndWaitForIdle(page, expect, overlay, 'adv-deep-link-upload');
      await overlay.getByRole('button', { name: /^(view|перегляд)$/i }).click();
      await expect(overlay.getByRole('heading', { name: title, exact: true })).toBeVisible();
      await screenshot(page, 'adv-deep-link-upload-view', galleryItem(overlay).first());
      await closeOverlay(page);
      await expect(cardThumbnail(card.first())).toBeVisible();
      await expect(cardThumbnail(card.first()).getByRole('img')).toHaveCount(0);
    });

    await test.step('Read the site map — it lists the link to this advertisement', async () => {
      await assertInSitemap(page, `/ads/${adId}`);
    });

    await test.step('Read the page as a search engine does — title, preview and product data are present', async () => {
      const response = await page.request.get(`/ads/${adId}`);
      expect(response.ok()).toBeTruthy();
      const html = await response.text();
      expect(html).toContain(`<meta property="og:title" content="${title}">`);
      expect(html).toContain('<meta property="og:type" content="product">');
      expect(html).toContain('<meta name="twitter:card" content="summary_large_image">');
      expect(html).not.toContain('property="twitter:card"');
      expect(html).toMatch(/<script type="application\/ld\+json">\{.*"@type":"Product".*\}<\/script>/);
    });

    await test.step('Click the card and then the browser Back button — the address changes and the start page returns', async () => {
      await filterAdsByTag(page, title);
      await card.first().click();
      await overlay.waitFor({ timeout: 10000 });
      await expect(page).toHaveURL(new RegExp(`/ads/${adId}$`));
      await screenshot(page, 'adv-deep-link-card-opened');
      await page.goBack();
      await overlay.waitFor({ state: 'hidden', timeout: 10000 });
      await expect(page).toHaveURL(/\/$/);
      await screenshot(page, 'adv-deep-link-history-back', card.first());
    });

    await test.step('Open the same link as a Ukrainian user — the category is shown in Ukrainian', async () => {
      const ukPage = await pageAs(ukViewer);
      await ukPage.goto(`/ads/${adId}`);
      const ukOverlay = advertisementOverlay(ukPage);
      await ukOverlay.waitFor({ timeout: 10000 });
      await assertViewOverlayHasCategories(ukPage, expect, ukOverlay, [vehicles.nameUk], 'adv-deep-link-locale-uk-category');
      await expect(ukOverlay).not.toContainText(vehicles.nameEn);
      await closeOverlay(ukPage);
    });
  });
});

// ─── Boundary: max-content advertisements (PW_FULL only) ─────────────────────

test.describe('Max-content advertisement boundary', () => {
  test.skip(!process.env.PW_FULL, 'Skipped by default — run with --full for boundary tests');

  for (const variant of ['EN', 'UK']) {
    test(`a user with the longest values creates and edits ${variant === 'EN' ? 'an English' : 'a Ukrainian'} advertisement — 255-character title, 10 categories, YouTube clip, image and video, large view, activity, discard brings back the three files, all media replaced by a gallery of ten, an eleventh file shows the gallery-full error, second 255-character title, activity of the second save, gallery of ten with a disabled add button, gallery title and empty gallery text, add button label not cut, a tile in the form opens the large view and Escape closes only it and returns the keyboard to the tile, gallery in view and card`, async ({ request, adminKey, createUser, pageAs, unique, runId }) => {
      test.setTimeout(LONG_TEST_TIMEOUT);
      const key = `longest-values-${variant === 'EN' ? 'english' : 'ukrainian'}`;
      const tag = unique(`Max ${variant}`);
      const title = maxText(tag, `Max Boundary Advertisement ${variant} Title Test `, 255);
      const titleV2 = maxText(tag, `Max Boundary Advertisement ${variant} Title Edited `, 255);
      const description = maxText('', 'This advertisement tests maximum boundary values for all content fields. ', 2000);
      const descriptionV2 = maxText('', `Max boundary ${variant} advertisement description edited with all content. `, 2000);

      // Category #1 uses a 255-char name (VARCHAR(255)/maxLength(255)) so the chip assertions exercise a genuinely long name.
      const categoryTaxons = Array.from({ length: 10 }, (_, i) => ({
        nameEn: i === 0 ? unique(`Max Boundary Category Name Test ${variant}`).padEnd(255, 'x') : unique(`Boundary-${String(i + 1).padStart(2, '0')}`),
        descriptionEn: 'Boundary category',
        nameUk: unique(`Межа-${String(i + 1).padStart(2, '0')}`),
        descriptionUk: 'Гранична категорія',
      }));
      await seedTaxonsViaApi(request, adminKey, 'CATEGORY', categoryTaxons);
      const categories = categoryTaxons.map(t => t.nameEn);

      const owner = await createUser();
      const page = await pageAs(owner);
      await stubYoutubeEmbed(page);

      await test.step('Create an advertisement with the longest title, ten categories and three media files — it is saved', async () => {
        await runCreateAdvertisementFlow(page, expect, { title, description, categories, screenshotPrefix: `${key}-create` });
        await filterAdsByTag(page, tag);
      });

      const imgs = [1, 2, 3].map(n => `/tmp/${key}-edit-img${n}-${runId}.png`);
      imgs.forEach((p, i) => writeAvatarPng(`${key}-edit-${i + 1}`, p));

      const overlay = await test.step('Open the new advertisement for editing — the edit form appears', async () => {
        const overlay = await openCardOverlay(page, cardByTitle(page, title), `${key}-edit`);
        await switchToEditMode(page, overlay, `${key}-edit`);
        return overlay;
      });

      await test.step('Look at the add button, open a tile in the form and press Escape — the button label is not cut, only the large view closes, the form stays and the keyboard is back on the tile', async () => {
        await expect(galleryItem(overlay)).toHaveCount(3);
        await expect(uploadButton(overlay)).toBeVisible();
        const labelFits = await uploadButton(overlay).evaluate(el => {
          const label = el.shadowRoot.querySelector('[part="label"]');
          return label.scrollWidth <= label.clientWidth;
        });
        expect(labelFits).toBe(true);
        await expect(overlay.getByText(/Gallery 3 \/ 10|Галерея 3 \/ 10/)).toBeVisible();
        await galleryOpenButton(galleryItem(overlay).nth(0)).click();
        await expect(lightbox(page)).toBeVisible();
        await page.keyboard.press('Escape');
        await expect(lightbox(page)).toBeHidden();
        await expect(overlay).toBeVisible();
        await expect(galleryOpenButton(galleryItem(overlay).nth(0))).toBeFocused();
      });

      await test.step('Delete all media and discard the changes — the gallery is empty first and the three files come back', async () => {
        await expect(galleryItem(overlay)).toHaveCount(3);
        await deleteAllGalleryItems(expect, overlay);
        await expect(overlay.getByText(/Gallery is empty|Галерея порожня/)).toBeVisible();
        await screenshot(page, `${key}-edit-media-deleted`);

        await overlay.getByRole('button', { name: /скинути зміни|discard changes/i }).first().click();
        await closeNotification(page);
        await expect(overlay.getByTestId('advertisement-overlay-field-title').getByRole('textbox')).toHaveValue(title);
        await expect(galleryItem(overlay)).toHaveCount(3, { timeout: 8000 });
        await screenshot(page, `${key}-edit-discarded`);
      });

      await test.step('Replace the media with ten files and a new longest title — the add button is hidden at ten and returns at nine, it is saved and an eleventh file is refused', async () => {
        await deleteAllGalleryItems(expect, overlay);

        const titleInput = overlay.getByTestId('advertisement-overlay-field-title').getByRole('textbox');
        await titleInput.clear();
        await titleInput.fill(titleV2);

        await quillEditor(overlay.getByTestId('advertisement-overlay-field-description')).fill(descriptionV2);

        await addGalleryVideo(overlay, YT_URL);
        await galleryItem(overlay).nth(0).waitFor({ timeout: 10000 });

        await setUploadFiles(overlay, imgs);
        await galleryItem(overlay).nth(3).waitFor({ timeout: 20000 });

        await setUploadFiles(overlay, 
          [1, 2, 3, 4, 5, 6].map(n => ({ name: `vid${n}.webm`, mimeType: 'video/webm', buffer: MINIMAL_WEBM })),
        );
        await galleryItem(overlay).nth(9).waitFor({ timeout: 40000 });
        await screenshot(page, `${key}-edit-gallery-filled`, galleryItem(overlay).nth(9));
        await addGalleryVideo(overlay, YT_URL);
        await expect(page.getByTestId('notification-error').filter({ hasText: /Gallery is full|Галерея заповнена/ }).first()).toBeVisible();
        await closeNotification(page);
        await expect(galleryItem(overlay)).toHaveCount(10);
        await expect(uploadButton(overlay)).toHaveCount(0);
        await expect(overlay.getByText(/Gallery 10 \/ 10|Галерея 10 \/ 10/)).toBeVisible();
        await galleryItem(overlay).getByRole('button', { name: /^(remove|видалити): /i }).last().click();
        await expect(galleryItem(overlay)).toHaveCount(9);
        await expect(uploadButton(overlay)).toBeVisible();
        await expect(overlay.getByText(/Gallery 9 \/ 10|Галерея 9 \/ 10/)).toBeVisible();
        await addGalleryVideo(overlay, YT_URL);
        await expect(galleryItem(overlay)).toHaveCount(10);

        await saveAndWaitForIdle(page, expect, overlay, `${key}-edit`);

        const activityList = await openActivityTab(overlay);
        await expect(activityRow(activityList)).toHaveCount(2);
        await expect(activityRestoreButton(activityList)).toHaveCount(1);
        const row0 = activityRow(activityList).nth(0);
        await expect(activityVersion(row0)).toContainText('v2');
        const changes0 = activityChanges(row0);
        await expect(changes0).toContainText('Title Test');
        await expect(changes0).toContainText('Title Edited');
        await screenshot(page, `${key}-edit-activity`);
      });

      await test.step('Return to viewing — the new title is shown', async () => {
        await closeEntityActivity(page);
        await cancelButton(overlay).click();
        await expect(overlay.getByRole('heading', { name: 'Title Edited' })).toBeVisible();
        await screenshot(page, `${key}-edit-view-updated`);
      });

      await test.step('Close the advertisement — its card shows a picture marked with ten files', async () => {
        await closeOverlayToList(page, overlay);
        const card = cardByTitle(page, titleV2);
        await expect(card).toBeVisible();
        await expect(cardThumbnail(card).getByText('10', { exact: true })).toBeVisible();
        await expect(cardThumbnail(card).getByRole('img')).toHaveAttribute('src', /.+/);
        await expect(cardThumbnail(card)).toHaveAccessibleDescription(/10 media files|Медіафайлів: 10/);
        await screenshot(page, `${key}-edit-list-updated`, card);
      });

      imgs.forEach(p => { if (fs.existsSync(p)) fs.unlinkSync(p); });
    });
  }
});
