/* ── Header ──────────────────────────────────────────────────────────────────
 * Description: Delete-flow e2e coverage for the two delete actions the UI exposes -- an advertisement
 *   card's delete button and the user grid's delete action -- and for restoring a deleted advertisement
 *   from the Timeline tab. Every test creates its own accounts and data.
 *   Per test:
 *   - "user creates and deletes an advertisement with category, city and media -- ...": discard and
 *     blank-title checks while creating, cancel keeps the card, confirm removes it and the filtered
 *     list goes empty; a regular user sees no Timeline tab.
 *   - "administrator restores a deleted advertisement from the timeline of its owner -- ...": the owner
 *     deletes an API-created advertisement with a category, a city and three media; the administrator
 *     cancels the restore dialog, then restores it; the administrator's own Restored row and the
 *     owner's card with its category, city and media are checked.
 *   - "administrator and a Ukrainian-speaking moderator restore a twice deleted advertisement -- ...":
 *     the administrator restores the first deletion, the owner edits and deletes it again, the
 *     Ukrainian-language moderator restores the newest deletion (Ukrainian dialog, success message,
 *     Restored row in the moderator's own timeline), the advertisement is public again with its edited
 *     title; after a third deletion only the newest Deleted row carries the restore button.
 *   - "administrator deletes a user -- ...": the administrator's own row has no delete button and the
 *     own account delete is refused; cancel keeps the row, confirm removes it, the deleted user becomes
 *     a visitor and is absent after the filter is cleared.
 * Usage: run via the Playwright test runner -- `bash playwright/run.sh 07-marketplace-
 *   delete-flow --ux` (runs alone or with any other spec), or as part of the full e2e suite
 *   (`bash playwright/run.sh e2e --ux`).
 * Uses: @playwright/test.
 * Env: None.
 * Input: ./_fixtures (test, expect, pageAs, userAccount, adminAccount, createUser, unique),
 *   ./_helpers (screenshot, closeNotification, paginationCount, notification, avatarPngBuffer, YT_URL), ./_flows/user-management.flow, ./_flows/delete.flow,
 *   ./_flows/advertisement-filter.flow, ./_flows/advertisement.flow (runCreateAdvertisementFlow,
 *   cardByTitle, verifyCardInList), ./_flows/category.flow (assertCardHasCategories),
 *   ./_flows/city.flow (assertCardHasCity), ./_flows/seed.flow (issueApiKeyViaApi, seedTaxonsViaApi,
 *   postViaApi, createTaxon),
 *   ./_flows/timeline.flow (openTimelineOfActor, timelineRows).
 * Outputs: Playwright HTML report entries (one per test/test.step), PNG screenshots attached to
 *   the report when PW_SCREENSHOTS is set. Creates one uniquely named category and city, one uniquely
 *   titled advertisement with those and three media items, deletes it and restores it, and creates
 *   one uniquely named user and deletes it. Creates two more uniquely named users, one of them a
 *   Ukrainian-language moderator, and one uniquely titled advertisement deleted and restored through
 *   the Timeline.
 * Returns: exit code from the Playwright test runner -- 0 when every test in this file passes,
 *   non-zero otherwise.
 * ──────────────────────────────────────────────────────────────────────────── */
const { test, expect } = require('./_fixtures');
const { screenshot, closeNotification, paginationCount, notification, avatarPngBuffer, YT_URL } = require('./_helpers');
const { issueApiKeyViaApi, seedTaxonsViaApi, postViaApi, createTaxon } = require('./_flows/seed.flow');
const { runNavigateToUsersTabFlow, runFilterUserByEmailFlow, clearUserFilter, userGridRows, userGridRow, userGridButton } = require('./_flows/user-management.flow');
const { cancelDeleteDialog, confirmDeleteDialog } = require('./_flows/delete.flow');

const restoreDialogButton = (page, name) => page.getByRole('dialog', { name: /^(Restore the advertisement\?|Відновити оголошення\?)$/ }).getByRole('button', { name });
const { runOpenFilterPanelFlow, runFillTitleFilterFlow, runApplyFilterFlow } = require('./_flows/advertisement-filter.flow');
const { runCreateAdvertisementFlow, cardByTitle, verifyCardInList } = require('./_flows/advertisement.flow');
const { assertCardHasCategories } = require('./_flows/category.flow');
const { assertCardHasCity } = require('./_flows/city.flow');
const { openTimelineOfActor, timelineRows } = require('./_flows/timeline.flow');

const DELETE_BUTTON = /^(Delete|Видалити)$/;
const SETTINGS_BUTTON = /^(settings|налаштування)$/i;
const LOGIN_BUTTON = /log in|увійти/i;
const SYSTEM_ERROR = /internal error|session expired/i;
const TIMELINE_TAB = /timeline|таймлайн/i;
const RESTORE_SUCCESS = /advertisement restored|оголошення відновлено/i;

/** Deletes an advertisement through the REST API as its owner, with the current version from its ETag. */
async function deleteViaApi(request, apiKey, id) {
  const headers = { Authorization: `Bearer ${apiKey}` };
  const read = await request.get(`/api/advertisements/${id}`, { headers });
  expect(read.ok()).toBeTruthy();
  const removed = await request.delete(`/api/advertisements/${id}`, { headers: { ...headers, 'If-Match': read.headers().etag } });
  expect(removed.status()).toBe(204);
}

/** Changes the title of an advertisement through the REST API as its owner, with the current version from its ETag. */
async function editTitleViaApi(request, apiKey, id, title) {
  const headers = { Authorization: `Bearer ${apiKey}` };
  const read = await request.get(`/api/advertisements/${id}`, { headers });
  expect(read.ok()).toBeTruthy();
  const saved = await request.put(`/api/advertisements/${id}`, {
    headers: { ...headers, 'If-Match': read.headers().etag },
    data: { title, description: 'Edited through the API during the e2e delete flow test.', adKind: 'OFFER' },
  });
  expect(saved.ok()).toBeTruthy();
}

test.describe('Delete flow', () => {

  test('user creates and deletes an advertisement with category, city and media — discard and blank-title checks while creating, cancel keeps the card, confirm removes it and the filtered list goes empty, no Timeline tab for the regular user', async ({ pageAs, adminAccount, userAccount, unique, request }) => {
    const adminKey = await issueApiKeyViaApi(request, adminAccount);
    const categoryName = unique('Del category');
    const cityName = unique('Del city');
    await seedTaxonsViaApi(request, adminKey, 'CATEGORY', [{
      nameEn: categoryName, descriptionEn: 'Category for the delete flow', nameUk: unique('Видал. категорія'), descriptionUk: 'Категорія для видалення',
    }]);
    await seedTaxonsViaApi(request, adminKey, 'CITY', [{
      nameEn: cityName, descriptionEn: 'City for the delete flow', nameUk: unique('Видал. місто'), descriptionUk: 'Місто для видалення',
    }]);

    const page = await pageAs(userAccount);
    const title = unique('Ad To Delete');
    const description = 'This advertisement will be deleted during the e2e delete flow test.';

    await runCreateAdvertisementFlow(page, expect, {
      title,
      description,
      screenshotPrefix: 'delete-ad-create',
      categories: [categoryName],
      city: cityName,
    });

    const cardsWithTitle = cardByTitle(page, title);

    await test.step('Filter the list by the title once more — exactly one card with the new advertisement is shown', async () => {
      await runOpenFilterPanelFlow(page, expect);
      await runFillTitleFilterFlow(page, title);
      await runApplyFilterFlow(page, expect);
      await expect(cardsWithTitle).toHaveCount(1, { timeout: 8000 });
    });

    await test.step('Press Delete on the card and then Cancel — the card stays in the list', async () => {
      await cardsWithTitle.first().getByRole('button', { name: DELETE_BUTTON }).click();
      await cancelDeleteDialog(page);
      await expect(cardsWithTitle).toHaveCount(1);
      await screenshot(page, 'delete-ad-02-cancel-card-stays');
    });

    await test.step('Press Delete on the card and confirm — the card is gone and the filtered list is empty', async () => {
      await cardsWithTitle.first().getByRole('button', { name: DELETE_BUTTON }).click();
      await confirmDeleteDialog(page);
      await expect(cardsWithTitle).toHaveCount(0, { timeout: 8000 });
      await expect(paginationCount(page)).toContainText('0–0', { timeout: 8000 });
    });

    await test.step('Look at the tabs as a regular user — there is no Timeline tab, and the list is still empty', async () => {
      await expect(page.getByRole('tab', { name: TIMELINE_TAB })).toHaveCount(0);
      await screenshot(page, 'delete-ad-03-card-gone-and-no-timeline-tab');
    });
  });

  test('administrator restores a deleted advertisement from the timeline of its owner — restore button on the Deleted row, cancelled restore keeps the button, confirmed restore shows a success message, own timeline shows the Restored row, owner sees the advertisement again with category, city and 3 media', async ({ pageAs, adminAccount, adminKey, createUser, unique, request }) => {
    const owner = await createUser();
    const ownerKey = await issueApiKeyViaApi(request, owner);
    const category = await createTaxon(request, adminKey, unique, 'CATEGORY', 'Restore category');
    const city = await createTaxon(request, adminKey, unique, 'CITY', 'Restore city');
    const title = unique('Ad To Restore');
    const description = 'This advertisement is deleted and restored during the e2e delete flow test.';
    const created = await postViaApi(request, ownerKey, '/api/advertisements', {
      title, description, adKind: 'OFFER', categoryIds: [category.id], cityTaxonId: city.id,
    });
    for (const suffix of ['a', 'b']) {
      const upload = await request.post(`/api/advertisements/${created.id}/media`, {
        headers: { Authorization: `Bearer ${ownerKey}` },
        multipart: { files: { name: `${suffix}.png`, mimeType: 'image/png', buffer: avatarPngBuffer(`${title}-${suffix}`) } },
      });
      expect(upload.status()).toBe(201);
    }
    await postViaApi(request, ownerKey, `/api/advertisements/${created.id}/media/videos`, { url: YT_URL });
    await deleteViaApi(request, ownerKey, created.id);

    const adminPage = await pageAs(adminAccount);
    let restoreButton;

    await test.step('Open the timeline of the owner as administrator — the Deleted row has a restore button', async () => {
      await openTimelineOfActor(adminPage, expect, owner.name, title);
      restoreButton = timelineRows(adminPage, { action: 'deleted', text: title }).getByRole('button', { name: /restore|відновити/i });
      await expect(restoreButton).toBeVisible({ timeout: 8000 });
      await screenshot(adminPage, 'restore-ad-01-timeline-restore-button');
    });

    await test.step('Press the restore button and then Cancel — the dialog closes and the button stays', async () => {
      await restoreButton.click();
      const cancelRestore = restoreDialogButton(adminPage, /^(cancel|скасувати)$/i);
      await expect(cancelRestore).toBeVisible();
      await screenshot(adminPage, 'restore-ad-02-restore-dialog-opened');
      await cancelRestore.click();
      await expect(cancelRestore).toBeHidden();
      await expect(restoreButton).toBeVisible();
      await screenshot(adminPage, 'restore-ad-03-restore-cancelled-button-stays');
    });

    await test.step('Press the restore button again and confirm — a success message is shown and the button is gone', async () => {
      await restoreButton.click();
      await expect(restoreDialogButton(adminPage, /^restore/i)).toBeVisible();
      await screenshot(adminPage, 'restore-ad-04-restore-dialog-opened-again');
      await restoreDialogButton(adminPage, /^restore/i).click();
      await expect(notification(adminPage)).toContainText(RESTORE_SUCCESS, { timeout: 8000 });
      await expect(restoreButton).toHaveCount(0, { timeout: 8000 });
      await screenshot(adminPage, 'restore-ad-05-timeline-restored');
      await closeNotification(adminPage);
    });

    await test.step('Open the timeline of the administrator — it shows the Restored row of the advertisement', async () => {
      await openTimelineOfActor(adminPage, expect, adminAccount.name, title);
      await expect(timelineRows(adminPage, { action: 'restored', text: title }).first()).toBeVisible({ timeout: 8000 });
      await screenshot(adminPage, 'restore-ad-06-timeline-restored-row');
    });

    await test.step('Open the advertisements of the owner and filter by the title — the restored card shows its category, city and 3 media', async () => {
      const page = await pageAs(owner);
      await runOpenFilterPanelFlow(page, expect);
      await runFillTitleFilterFlow(page, title);
      await runApplyFilterFlow(page, expect);
      await expect(cardByTitle(page, title)).toHaveCount(1, { timeout: 8000 });
      const card = cardByTitle(page, title);
      await assertCardHasCategories(page, expect, card, [category.name], null);
      await assertCardHasCity(page, expect, card, city.name, null);
      await verifyCardInList(page, expect, card, description, 3, 'restore-ad-07-card-restored');
    });
  });

  test('administrator and a Ukrainian-speaking moderator restore a twice deleted advertisement — restore button on the newest Deleted row only, Ukrainian dialog and success message, Restored row in the moderator\'s timeline, advertisement public again with its edited title, no button on older Deleted rows after a third deletion', async ({ request, pageAs, adminAccount, createUser, unique }) => {
    const owner = await createUser();
    const moderator = await createUser({ role: 'MODERATOR', locale: 'uk' });
    const ownerKey = await issueApiKeyViaApi(request, owner);
    const base = unique('Deleted twice');
    const editedTitle = `${base} edited`;
    const created = await postViaApi(request, ownerKey, '/api/advertisements', {
      title: base,
      description: 'Deleted and restored twice during the e2e delete flow test.',
      adKind: 'OFFER',
    });
    await deleteViaApi(request, ownerKey, created.id);

    await test.step('Restore the first deletion from the timeline as administrator — a success message is shown and the restore button is gone', async () => {
      const adminPage = await pageAs(adminAccount);
      await openTimelineOfActor(adminPage, expect, owner.name, base);
      const restoreButton = timelineRows(adminPage, { action: 'deleted', text: base }).getByRole('button', { name: /restore|відновити/i });
      await expect(restoreButton).toBeVisible({ timeout: 8000 });
      await screenshot(adminPage, 'delete-ad-08-first-restore-button');
      await restoreButton.click();
      await expect(restoreDialogButton(adminPage, /^restore/i)).toBeVisible();
      await screenshot(adminPage, 'delete-ad-09-first-restore-dialog');
      await restoreDialogButton(adminPage, /^restore/i).click();
      await expect(notification(adminPage)).toContainText(RESTORE_SUCCESS, { timeout: 8000 });
      await expect(restoreButton).toHaveCount(0, { timeout: 8000 });
      await screenshot(adminPage, 'delete-ad-10-first-restore-done');
      await closeNotification(adminPage);
    });

    await test.step('The owner edits the restored advertisement and deletes it a second time', async () => {
      await editTitleViaApi(request, ownerKey, created.id, editedTitle);
      await deleteViaApi(request, ownerKey, created.id);
    });

    await test.step('Open the timeline of the owner as administrator — two Deleted rows, only the newest has the restore button', async () => {
      const adminPage = await pageAs(adminAccount);
      await openTimelineOfActor(adminPage, expect, owner.name, base);
      const deletedRows = timelineRows(adminPage, { action: 'deleted', text: base });
      await expect(deletedRows).toHaveCount(2, { timeout: 8000 });
      await expect(deletedRows.first().getByRole('button', { name: /restore|відновити/i })).toBeVisible();
      await expect(deletedRows.nth(1).getByRole('button', { name: /restore|відновити/i })).toHaveCount(0);
      await screenshot(adminPage, 'delete-ad-11-two-deleted-rows');
    });

    await test.step('Restore the newest deletion as a Ukrainian-speaking moderator — Ukrainian dialog, Ukrainian success message and a Restored row in the moderator\'s own timeline', async () => {
      const moderatorPage = await pageAs(moderator);
      await openTimelineOfActor(moderatorPage, expect, owner.name, base, { entityType: null });
      const deletedRows = timelineRows(moderatorPage, { action: 'deleted', text: base });
      await expect(deletedRows).toHaveCount(2, { timeout: 8000 });
      const restoreButton = deletedRows.first().getByRole('button', { name: /відновити/i });
      await expect(restoreButton).toBeVisible();
      await screenshot(moderatorPage, 'delete-ad-12-ukrainian-restore-button');
      await restoreButton.click();
      await expect(restoreDialogButton(moderatorPage, /^відновити/i)).toBeVisible();
      await expect(moderatorPage.getByText('Відновити оголошення?')).toBeVisible();
      await expect(moderatorPage.getByText('Воно знову стане видимим усім, разом із фото, категоріями та містом.')).toBeVisible();
      await screenshot(moderatorPage, 'delete-ad-13-ukrainian-restore-dialog');
      await restoreDialogButton(moderatorPage, /^відновити/i).click();
      await expect(notification(moderatorPage)).toContainText('Оголошення відновлено.', { timeout: 8000 });
      await expect(restoreButton).toHaveCount(0, { timeout: 8000 });
      await screenshot(moderatorPage, 'delete-ad-14-ukrainian-restore-done');
      await closeNotification(moderatorPage);
      const ownTimeline = await pageAs(moderator);
      await openTimelineOfActor(ownTimeline, expect, moderator.name, base, { entityType: null });
      await expect(timelineRows(ownTimeline, { action: 'restored', text: base }).first()).toContainText('Відновлено', { timeout: 8000 });
      await screenshot(ownTimeline, 'delete-ad-15-ukrainian-restored-row');
    });

    await test.step('Read the advertisement without signing in — it is public again with the edited title', async () => {
      const response = await request.get(`/api/advertisements/${created.id}`);
      expect(response.status()).toBe(200);
      expect((await response.json()).title).toBe(editedTitle);
    });

    await test.step('The owner deletes it a third time without an edit — three Deleted rows, only the newest has the restore button', async () => {
      await deleteViaApi(request, ownerKey, created.id);
      const adminPage = await pageAs(adminAccount);
      await openTimelineOfActor(adminPage, expect, owner.name, base);
      const deletedRows = timelineRows(adminPage, { action: 'deleted', text: base });
      await expect(deletedRows).toHaveCount(3, { timeout: 8000 });
      await expect(deletedRows.first().getByRole('button', { name: /restore|відновити/i })).toBeVisible();
      await expect(deletedRows.nth(1).getByRole('button', { name: /restore|відновити/i })).toHaveCount(0);
      await expect(deletedRows.nth(2).getByRole('button', { name: /restore|відновити/i })).toHaveCount(0);
      await screenshot(adminPage, 'delete-ad-16-three-deleted-rows');
    });
  });

  test('administrator deletes a user — own row has no delete button and own account delete is refused, cancel keeps the row, confirm removes it, the deleted user becomes a visitor, the user is absent after clearing the filter', async ({ pageAs, adminAccount, createUser, request }) => {
    const target = await createUser();
    const targetPage = await pageAs(target);
    const page = await pageAs(adminAccount);

    await test.step('Open the Users tab — the user list is shown', async () => {
      await runNavigateToUsersTabFlow(page, expect);
    });

    const userRows = userGridRows(page);
    const deleteBtn = () => userGridButton(page, DELETE_BUTTON).first();

    await test.step('Filter the list by the own email — the own row has no delete button, and deleting the own account through the API is refused', async () => {
      await runFilterUserByEmailFlow(page, adminAccount.email);
      await userGridRow(page, adminAccount.name).waitFor({ timeout: 5000 });
      await expect(deleteBtn()).toHaveCount(0);
      await screenshot(page, 'delete-user-01-own-row-without-delete-button');
      await clearUserFilter(page);
      const ownKey = await issueApiKeyViaApi(request, adminAccount);
      const refused = await request.delete(`/api/users/${adminAccount.id}`, { headers: { Authorization: `Bearer ${ownKey}` } });
      expect(refused.status()).toBe(403);
    });

    await test.step('Filter the list by the email of the other user — only that user is shown', async () => {
      await runFilterUserByEmailFlow(page, target.email);
      await userRows.first().waitFor({ timeout: 5000 });
      await screenshot(page, 'delete-user-02-filtered');
    });

    await test.step('Press Delete on the row and then Cancel — the row stays', async () => {
      await deleteBtn().click();
      await cancelDeleteDialog(page);
      await expect(userGridRow(page, target.name)).toHaveCount(1);
      await screenshot(page, 'delete-user-03-cancel-stays');
    });

    await test.step('Press Delete on the row and confirm — the row disappears', async () => {
      await deleteBtn().click();
      await confirmDeleteDialog(page);
      // Vaadin Grid keeps recycled DOM nodes; role locators skip the hidden ones
      await expect(
        userGridRow(page, target.name)
      ).toHaveCount(0, { timeout: 8000 });
      await screenshot(page, 'delete-user-04-row-gone');
    });

    await test.step('The deleted user presses Settings — the page turns into the visitor page without errors', async () => {
      await targetPage.getByRole('button', { name: SETTINGS_BUTTON }).click();
      await expect(targetPage.getByRole('button', { name: LOGIN_BUTTON }).first()).toBeVisible({ timeout: 15000 });
      await expect(targetPage.getByRole('button', { name: SETTINGS_BUTTON })).toHaveCount(0);
      await expect(targetPage.getByRole('tab', { name: 'Advertisements' }).first()).toBeVisible();
      await expect(targetPage.getByText(SYSTEM_ERROR)).toHaveCount(0);
      await screenshot(targetPage, 'delete-user-05-deleted-user-is-visitor');
    });

    await test.step('Clear the filter and search the email again — the deleted user is not found', async () => {
      await clearUserFilter(page);
      await screenshot(page, 'delete-user-06-list-after-clearing-filter');
      await runFilterUserByEmailFlow(page, target.email);
      await expect(
        userGridRow(page, target.name)
      ).toHaveCount(0);
      await screenshot(page, 'delete-user-07-deleted-user-not-found');
    });
  });
});
