/* ── Header ──────────────────────────────────────────────────────────────────
 * Description: Verifies the unauthenticated (no-login) UI: default English locale loads with no
 *   admin controls visible, the locale switch to Ukrainian and back keeps the same
 *   admin-controls-hidden state, and the advertisement filter panel is usable (open, fill title,
 *   apply, verify status, clear, close) without being logged in. Each test opens its own page.
 *   Per test:
 *   - "visitor opens the site -- ...": load -> UI in EN, no admin
 *     controls visible.
 *   - "visitor switches the language -- ...": load -> language switch ->
 *     UI in UK with no admin controls -> language switch back -> UI in EN.
 *   - "visitor filters the advertisements by title -- ...": open
 *     filter -> fill a unique title -> apply -> zero results -> clear.
 * Usage: run via the Playwright test runner -- bash playwright/run.sh 01-marketplace-empty-flow
 *   --ux (runs alone or with any other spec), or as part of the full suite:
 *   bash playwright/run.sh e2e --ux.
 * Uses: @playwright/test (test, expect) via ./_fixtures.
 * Env: None.
 * Input: ./_fixtures (test, expect, unique, createUser), ./_flows/seed.flow (issueApiKeyViaApi, createAdvertisementViaApi),
 *   ./_helpers (screenshot, paginationCount, isoDayFromNow), ./_flows/language-switch.flow (runOpenDefaultLocaleFlow,
 *   runSwitchToUkrainianFlow, runSwitchToEnglishFlow), ./_flows/advertisement-filter.flow
 *   (runOpenFilterPanelFlow, runFillTitleFilterFlow, runApplyFilterFlow, runVerifyFilterStatusFlow,
 *   runClearFilterFlow, runCloseFilterPanelFlow). Holds on any database for an anonymous visitor.
 * Outputs: Playwright HTML report entries for each test; this spec never logs in; each test creates one
 *   user and one advertisement through the API.
 * Returns: Playwright's own pass/fail exit code convention -- 0 when every test in this file
 *   passes, non-zero otherwise.
 * ──────────────────────────────────────────────────────────────────────────── */
const { test, expect } = require('./_fixtures');
const { screenshot, paginationCount, isoDayFromNow } = require('./_helpers');
const { runOpenDefaultLocaleFlow, runSwitchToUkrainianFlow, runSwitchToEnglishFlow } = require('./_flows/language-switch.flow');
const { runOpenFilterPanelFlow, runFillTitleFilterFlow, runApplyFilterFlow, runVerifyFilterStatusFlow, runClearFilterFlow, runCloseFilterPanelFlow } = require('./_flows/advertisement-filter.flow');
const { setDateRange, queryStatusBar } = require('./_flows/filter.flow');
const { issueApiKeyViaApi, createAdvertisementViaApi } = require('./_flows/seed.flow');

// The list holds a card, so "no Edit, no Delete" is checked on real content.
async function seedAdvertisement(request, createUser, unique) {
  const key = await issueApiKeyViaApi(request, await createUser());
  await createAdvertisementViaApi(request, key, { title: unique('Visitor Ad'), description: 'Seeded for the visitor checks.', adKind: 'OFFER' });
}

test.describe('Visitor without sign-in', () => {
  test('visitor opens the site — English language and Inter font by default, no add, edit or delete buttons, no Users or Reference Data tab', async ({ page, request, createUser, unique }) => {
    await seedAdvertisement(request, createUser, unique);
    await runOpenDefaultLocaleFlow(page, expect);

    await test.step('Look at the opened page — the Inter font is used, no add, edit or delete buttons, no Users or Reference Data tab, the record count is shown', async () => {
      const appFont = await page.evaluate(() => getComputedStyle(document.body).fontFamily);
      expect(appFont).toContain('Inter');
      await expect(page.getByTestId('advertisement-card').first()).toBeVisible();
      await expect(page.getByRole('button', { name: /add advertisement|додати оголошення/i })).toBeHidden();
      await expect(page.getByRole('button', { name: /^(Edit|Редагувати)$/ }).first()).toBeHidden();
      await expect(page.getByRole('button', { name: /^(Delete|Видалити)$/ }).first()).toBeHidden();
      await expect(paginationCount(page)).toBeVisible();
      await expect(page.getByRole('tab', { name: 'Users' }).first()).toBeHidden();
      await expect(page.getByRole('tab', { name: 'Reference Data' }).first()).toBeHidden();
    });
  });

  test('visitor switches the language — Ukrainian texts without admin controls, English again after switching back', async ({ page, request, createUser, unique }) => {
    await seedAdvertisement(request, createUser, unique);
    await runOpenDefaultLocaleFlow(page, expect);

    await test.step('Switch the site to Ukrainian — it is in Ukrainian and still has no admin controls', async () => {
      await runSwitchToUkrainianFlow(page, expect);
      await expect(page.getByTestId('advertisement-card').first()).toBeVisible();
      await expect(page.getByRole('button', { name: /add advertisement|додати оголошення/i })).toBeHidden();
      await expect(page.getByRole('button', { name: /^(Edit|Редагувати)$/ }).first()).toBeHidden();
      await expect(page.getByRole('button', { name: /^(Delete|Видалити)$/ }).first()).toBeHidden();
      await expect(paginationCount(page)).toBeVisible();
      await expect(page.getByRole('tab', { name: 'Користувачі' }).first()).toBeHidden();
      await expect(page.getByRole('tab', { name: 'Довідник' }).first()).toBeHidden();
    });

    await test.step('Switch the site back to English — the page is in English again', async () => {
      await runSwitchToEnglishFlow(page, expect);
    });
  });

  test('visitor filters the advertisements by title — filter panel closes and opens with the keyboard, changed fields are highlighted, nothing found, status bar names the filter, clear, close', async ({ page, request, createUser, unique }) => {
    await seedAdvertisement(request, createUser, unique);
    const title = unique('no-match');
    await runOpenDefaultLocaleFlow(page, expect);
    await runOpenFilterPanelFlow(page, expect);

    await test.step('Press Enter on the filter status bar and then Space — Enter closes the panel, Space opens it again', async () => {
      const statusBar = queryStatusBar(page).first();
      await statusBar.focus();
      await page.keyboard.press('Enter');
      await expect(statusBar).toHaveAttribute('aria-expanded', 'false');
      await expect(page.getByTestId('advertisement-query-block')).toBeHidden();
      await screenshot(page, 'filter-panel-closed-with-enter-key');
      await page.keyboard.press('Space');
      await expect(statusBar).toHaveAttribute('aria-expanded', 'true');
      await expect(page.getByTestId('advertisement-query-block')).toBeVisible();
      await screenshot(page, 'filter-panel-opened-again-with-space-key');
    });

    await test.step('Look at the open filter panel — it has a blue border', async () => {
      const queryBlockBorder = await page.getByTestId('advertisement-query-block').evaluate(el => getComputedStyle(el).borderTopColor);
      expect(queryBlockBorder).toBe('rgb(59, 130, 246)');
    });

    await runFillTitleFilterFlow(page, title);

    await test.step('Look at the typed title field — it is highlighted as changed', async () => {
      const titleField = page.getByTestId('advertisement-filter-title');
      await expect(titleField).toHaveClass(/highlight-dirty/);
    });

    await test.step('Set the start of the created date to today — the date field has no outline', async () => {
      await setDateRange(page, 'advertisement-query-block', 'created', isoDayFromNow(0), undefined);
      const dateSubField = page.getByTestId('advertisement-query-block').getByTestId('query-created-start');
      const dateOutline = await dateSubField.evaluate(el => getComputedStyle(el).outlineStyle);
      expect(dateOutline).toBe('none');
      await screenshot(page, 'filter-created-date-start-set-to-today');
    });

    await runApplyFilterFlow(page, expect, false);
    await runVerifyFilterStatusFlow(page, expect, title);
    await runClearFilterFlow(page, expect);
    await runCloseFilterPanelFlow(page, expect);
  });
});
