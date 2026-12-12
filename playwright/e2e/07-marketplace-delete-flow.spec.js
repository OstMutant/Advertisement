/* ── Header ──────────────────────────────────────────────────────────────────
 * Description: Delete-flow e2e coverage for the two delete actions the UI exposes: an advertisement
 *   card's delete button and the user grid's delete action. Each is checked for cancel (nothing
 *   removed) and confirm (removed); the administrator's own row and own account are checked for
 *   refusal. The deleted user owns no advertisements of its own; the user delete cascades to any
 *   advertisements it owns. The advertisement deleted by the user carries a category, a city and
 *   YouTube, image and WebM media; an administrator cancels the restore dialog, then restores it
 *   from the Timeline tab, and the restored row and the card with its categories, city and media
 *   are checked. A regular user does not see the Timeline tab. A second test has the owner create an advertisement through the REST API and delete it, the
 *   administrator restore that first deletion from the Timeline, the owner edit and delete it again, a
 *   Ukrainian-language moderator restore the newest deletion (Ukrainian dialog, success message and a
 *   Restored row in the moderator's own timeline), the advertisement be public again, and the owner
 *   delete it a third time without an edit; it checks that only the newest Deleted row of the Timeline
 *   carries the restore button, with two and with three Deleted rows.
 * Usage: run via the Playwright test runner -- `bash playwright/run.sh 07-marketplace-
 *   delete-flow --ux` (runs alone or with any other spec), or as part of the full e2e suite
 *   (`bash playwright/run.sh e2e --ux`).
 * Uses: @playwright/test.
 * Env: None.
 * Input: ./_fixtures (test, expect, pageAs, userAccount, adminAccount, createUser, unique),
 *   ./_helpers (screenshot, clickDialogButton), ./_flows/user-management.flow, ./_flows/delete.flow,
 *   ./_flows/advertisement-filter.flow, ./_flows/advertisement.flow (runCreateAdvertisementFlow,
 *   cardByTitle, verifyCardInList), ./_flows/category.flow (assertCardHasCategories),
 *   ./_flows/city.flow (assertCardHasCity), ./_flows/seed.flow (issueApiKeyViaApi, seedTaxonsViaApi,
 *   postViaApi),
 *   ./_flows/timeline.flow (openTimelineOfActor).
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
const { screenshot, clickDialogButton } = require('./_helpers');
const { issueApiKeyViaApi, seedTaxonsViaApi, postViaApi } = require('./_flows/seed.flow');
const { runNavigateToUsersTabFlow, runFilterUserByEmailFlow, clearUserFilter } = require('./_flows/user-management.flow');
const { cancelDeleteDialog, confirmDeleteDialog } = require('./_flows/delete.flow');
const { runOpenFilterPanelFlow, runFillTitleFilterFlow, runApplyFilterFlow } = require('./_flows/advertisement-filter.flow');
const { runCreateAdvertisementFlow, cardByTitle, verifyCardInList } = require('./_flows/advertisement.flow');
const { assertCardHasCategories } = require('./_flows/category.flow');
const { assertCardHasCity } = require('./_flows/city.flow');
const { openTimelineOfActor } = require('./_flows/timeline.flow');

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

  test('user deletes advertisement with category, city and media — cancel keeps card, confirm removes card and the filtered list goes to none, no timeline tab for the regular user, administrator cancels the restore dialog and restores it from the timeline, restored row of the administrator, card back in the filtered list with categories, city and media', async ({ pageAs, adminAccount, userAccount, unique, request }) => {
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

    await runOpenFilterPanelFlow(page, expect);
    await runFillTitleFilterFlow(page, title);
    await runApplyFilterFlow(page, expect);

    const cardsWithTitle = page.locator('.advertisement-card')
      .filter({ has: page.getByRole('heading', { level: 3, name: title }) });
    await expect(cardsWithTitle).toHaveCount(1, { timeout: 8000 });
    await screenshot(page, 'delete-ad-01-card-visible');

    await test.step('cancel delete — card stays', async () => {
      await cardsWithTitle.first().getByRole('button', { name: DELETE_BUTTON }).click();
      await cancelDeleteDialog(page);
      await expect(cardsWithTitle).toHaveCount(1);
      await screenshot(page, 'delete-ad-02-cancel-card-stays');
    });

    await test.step('confirm delete — card is gone and the filtered list is empty', async () => {
      await cardsWithTitle.first().getByRole('button', { name: DELETE_BUTTON }).click();
      await confirmDeleteDialog(page);
      await expect(cardsWithTitle).toHaveCount(0, { timeout: 8000 });
      await expect(page.locator('.pagination-count')).toContainText('0–0', { timeout: 8000 });
      await screenshot(page, 'delete-ad-03-card-gone');
    });

    await test.step('regular user sees no Timeline tab', async () => {
      await expect(page.getByRole('tab', { name: TIMELINE_TAB })).toHaveCount(0);
      await screenshot(page, 'delete-ad-04-owner-without-timeline');
    });

    await test.step('administrator restores the deleted advertisement from the timeline — cancel the restore dialog, restore button, confirm, success notification, button gone', async () => {
      const adminPage = await pageAs(adminAccount);
      await openTimelineOfActor(adminPage, expect, userAccount.name, title);
      const deletedRow = adminPage.locator('.activity-feed .activity-feed-row')
        .filter({ has: adminPage.locator('.activity-feed-action--deleted') })
        .filter({ hasText: title });
      const restoreButton = deletedRow.locator('.activity-feed-restore-btn');
      await expect(restoreButton).toBeVisible({ timeout: 8000 });
      await screenshot(adminPage, 'delete-ad-05-timeline-restore-button');

      await test.step('cancel the restore dialog — the dialog closes, the button stays', async () => {
        await restoreButton.click();
        await adminPage.locator('vaadin-dialog-overlay').waitFor({ timeout: 5000 });
        await clickDialogButton(adminPage, /^(cancel|скасувати)$/i);
        await adminPage.locator('vaadin-dialog-overlay').waitFor({ state: 'hidden', timeout: 5000 });
        await expect(restoreButton).toBeVisible();
        await screenshot(adminPage, 'delete-ad-05b-restore-cancelled');
      });

      await restoreButton.click();
      await adminPage.locator('vaadin-dialog-overlay').waitFor({ timeout: 5000 });
      await clickDialogButton(adminPage, /^restore/i);
      await expect(adminPage.locator('vaadin-notification-card')).toContainText(RESTORE_SUCCESS, { timeout: 8000 });
      await expect(restoreButton).toHaveCount(0, { timeout: 8000 });
      await screenshot(adminPage, 'delete-ad-06-timeline-restored');
    });

    await test.step('the administrator\'s own timeline shows the Restored row', async () => {
      const adminPage = await pageAs(adminAccount);
      await openTimelineOfActor(adminPage, expect, adminAccount.name, title);
      await expect(adminPage.locator('.activity-feed .activity-feed-row')
        .filter({ has: adminPage.locator('.activity-feed-action--restored') })
        .filter({ hasText: title })
        .first()).toBeVisible({ timeout: 8000 });
      await screenshot(adminPage, 'delete-ad-06b-timeline-restored-row');
    });

    await test.step('restored advertisement is back in the owner\'s filtered list with its categories, city and media', async () => {
      await page.reload();
      await runOpenFilterPanelFlow(page, expect);
      await runFillTitleFilterFlow(page, title);
      await runApplyFilterFlow(page, expect);
      await expect(cardsWithTitle).toHaveCount(1, { timeout: 8000 });
      const card = cardByTitle(page, title);
      await assertCardHasCategories(page, expect, card, [categoryName], null);
      await assertCardHasCity(page, expect, card, cityName, null);
      await verifyCardInList(page, expect, card, description, 3, 'delete-ad-07-card-restored');
    });
  });

  test('owner deletes, administrator restores, owner edits and deletes again, Ukrainian moderator restores the newest — restore button on the newest Deleted row only, Ukrainian dialog and success message, Restored row, restored advertisement public again, timeline check, no button on an equal older row after a delete without an edit', async ({ request, pageAs, adminAccount, createUser, unique }) => {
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
    const rowsOf = (page, action, text) => page.locator('.activity-feed .activity-feed-row')
      .filter({ has: page.locator(`.activity-feed-action--${action}`) })
      .filter({ hasText: text });

    await test.step('administrator restores the first deletion from the timeline', async () => {
      const adminPage = await pageAs(adminAccount);
      await openTimelineOfActor(adminPage, expect, owner.name, base);
      const restoreButton = rowsOf(adminPage, 'deleted', base).getByRole('button', { name: /restore|відновити/i });
      await expect(restoreButton).toBeVisible({ timeout: 8000 });
      await restoreButton.click();
      await adminPage.locator('vaadin-dialog-overlay').waitFor({ timeout: 5000 });
      await clickDialogButton(adminPage, /^restore/i);
      await expect(adminPage.locator('vaadin-notification-card')).toContainText(RESTORE_SUCCESS, { timeout: 8000 });
      await expect(restoreButton).toHaveCount(0, { timeout: 8000 });
      await screenshot(adminPage, 'delete-ad-08-first-restore');
    });

    await test.step('owner edits the restored advertisement and deletes it again', async () => {
      await editTitleViaApi(request, ownerKey, created.id, editedTitle);
      await deleteViaApi(request, ownerKey, created.id);
    });

    await test.step('only the newest Deleted row has the restore button', async () => {
      const adminPage = await pageAs(adminAccount);
      await openTimelineOfActor(adminPage, expect, owner.name, base);
      const deletedRows = rowsOf(adminPage, 'deleted', base);
      await expect(deletedRows).toHaveCount(2, { timeout: 8000 });
      await expect(deletedRows.first().getByRole('button', { name: /restore|відновити/i })).toBeVisible();
      await expect(deletedRows.nth(1).getByRole('button', { name: /restore|відновити/i })).toHaveCount(0);
      await screenshot(adminPage, 'delete-ad-09-two-deleted-rows');
    });

    await test.step('Ukrainian moderator restores the newest deletion — Ukrainian dialog, success message and Restored row in the own timeline of the moderator', async () => {
      const moderatorPage = await pageAs(moderator);
      await openTimelineOfActor(moderatorPage, expect, owner.name, base, { entityType: null });
      const deletedRows = rowsOf(moderatorPage, 'deleted', base);
      await expect(deletedRows).toHaveCount(2, { timeout: 8000 });
      const restoreButton = deletedRows.first().getByRole('button', { name: /відновити/i });
      await expect(restoreButton).toBeVisible();
      await screenshot(moderatorPage, 'delete-ad-10-ukrainian-restore-button');
      await restoreButton.click();
      await moderatorPage.locator('vaadin-dialog-overlay').waitFor({ timeout: 5000 });
      await expect(moderatorPage.getByText('Відновити оголошення?')).toBeVisible();
      await expect(moderatorPage.getByText('Воно знову стане видимим усім, разом із фото, категоріями та містом.')).toBeVisible();
      await screenshot(moderatorPage, 'delete-ad-11-ukrainian-restore-dialog');
      await clickDialogButton(moderatorPage, /^відновити/i);
      await expect(moderatorPage.locator('vaadin-notification-card')).toContainText('Оголошення відновлено.', { timeout: 8000 });
      await expect(restoreButton).toHaveCount(0, { timeout: 8000 });
      const ownTimeline = await pageAs(moderator);
      await openTimelineOfActor(ownTimeline, expect, moderator.name, base, { entityType: null });
      await expect(rowsOf(ownTimeline, 'restored', base).first()).toContainText('Відновлено', { timeout: 8000 });
      await screenshot(ownTimeline, 'delete-ad-12-ukrainian-restored');
    });

    await test.step('the restored advertisement is public again with the edited title', async () => {
      const response = await request.get(`/api/advertisements/${created.id}`);
      expect(response.status()).toBe(200);
      expect((await response.json()).title).toBe(editedTitle);
    });

    await test.step('owner deletes it again without an edit — only the newest Deleted row has the restore button', async () => {
      await deleteViaApi(request, ownerKey, created.id);
      const adminPage = await pageAs(adminAccount);
      await openTimelineOfActor(adminPage, expect, owner.name, base);
      const deletedRows = rowsOf(adminPage, 'deleted', base);
      await expect(deletedRows).toHaveCount(3, { timeout: 8000 });
      await expect(deletedRows.first().getByRole('button', { name: /restore|відновити/i })).toBeVisible();
      await expect(deletedRows.nth(1).getByRole('button', { name: /restore|відновити/i })).toHaveCount(0);
      await expect(deletedRows.nth(2).getByRole('button', { name: /restore|відновити/i })).toHaveCount(0);
      await screenshot(adminPage, 'delete-ad-13-three-deleted-rows');
    });
  });

  test('administrator deletes user — cancel keeps row, confirm removes row, absent after clearing the filter, own row has no delete button, own account delete answers 403, the signed-in deleted user turns into a visitor', async ({ pageAs, adminAccount, createUser, request }) => {
    const target = await createUser();
    const targetPage = await pageAs(target);
    const page = await pageAs(adminAccount);

    await runNavigateToUsersTabFlow(page, expect);
    await screenshot(page, 'delete-user-01-grid-before');

    const userNames = page.locator('.user-grid-name:visible');
    const deleteBtn = () => page.locator('.user-grid-actions').getByRole('button', { name: DELETE_BUTTON }).first();

    await test.step('own row has no delete button, API refuses own delete', async () => {
      await runFilterUserByEmailFlow(page, adminAccount.email);
      await userNames.filter({ hasText: adminAccount.name }).first().waitFor({ timeout: 5000 });
      await expect(deleteBtn()).toHaveCount(0);
      await clearUserFilter(page);
      const ownKey = await issueApiKeyViaApi(request, adminAccount);
      const refused = await request.delete(`/api/users/${adminAccount.id}`, { headers: { Authorization: `Bearer ${ownKey}` } });
      expect(refused.status()).toBe(403);
    });

    await runFilterUserByEmailFlow(page, target.email);
    await userNames.first().waitFor({ timeout: 5000 });
    await screenshot(page, 'delete-user-02-filtered');

    await test.step('cancel delete — row stays', async () => {
      await deleteBtn().click();
      await cancelDeleteDialog(page);
      await expect(userNames.filter({ hasText: target.name })).toHaveCount(1);
      await screenshot(page, 'delete-user-03-cancel-stays');
    });

    await test.step('confirm delete — row disappears', async () => {
      await deleteBtn().click();
      await confirmDeleteDialog(page);
      // Vaadin Grid keeps recycled DOM nodes — use :visible to skip phantom rows
      await expect(
        userNames.filter({ hasText: target.name })
      ).toHaveCount(0, { timeout: 8000 });
      await screenshot(page, 'delete-user-04-row-gone');
    });

    await test.step('the deleted user\'s next action shows a visitor without errors', async () => {
      await targetPage.getByRole('button', { name: SETTINGS_BUTTON }).click();
      await expect(targetPage.getByRole('button', { name: LOGIN_BUTTON }).first()).toBeVisible({ timeout: 15000 });
      await expect(targetPage.getByRole('button', { name: SETTINGS_BUTTON })).toHaveCount(0);
      await expect(targetPage.getByRole('tab', { name: 'Advertisements' }).first()).toBeVisible();
      await expect(targetPage.getByText(SYSTEM_ERROR)).toHaveCount(0);
      await screenshot(targetPage, 'delete-user-05-deleted-user-is-visitor');
    });

    await test.step('clear filter and search the e-mail again — deleted user absent', async () => {
      await clearUserFilter(page);
      await runFilterUserByEmailFlow(page, target.email);
      await expect(
        userNames.filter({ hasText: target.name })
      ).toHaveCount(0, { timeout: 5000 });
      await screenshot(page, 'delete-user-06-absent-in-full-list');
    });
  });
});
