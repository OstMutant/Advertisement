/* ── Header ──────────────────────────────────────────────────────────────────
 * Description: Accessibility smoke check -- as an administrator, walks the Advertisements, Users,
 *   Timeline and Reference Data tabs (its query panel opened too) and asserts no icon-only button (vaadin-button or plain
 *   button with no visible text) is missing an aria-label. Searches recursively through shadow
 *   roots via a page.evaluate() DOM walk, since Vaadin components render their real buttons
 *   inside shadow DOM.
 * Usage: run via the Playwright test runner -- `bash playwright/run.sh 08-accessibility
 *   --ux` (runs alone or with any other spec), or as part of the full e2e suite
 *   (`bash playwright/run.sh e2e --ux`).
 * Uses: @playwright/test, ./_flows/category.flow (findTaxons, openReferenceDataTab, categoryManagementView),
 *   ./_flows/seed.flow (createAdvertisementViaApi, createTaxon), ./_flows/timeline.flow (timelineRows),
 *   ./_flows/user-management.flow (userGridRows).
 * Env: None.
 * Input: ./_fixtures (test, expect, pageAs, adminAccount, adminKey, unique), ./_helpers (screenshot),
 *   ./_flows/category.flow
 *   (findTaxons, openReferenceDataTab, categoryManagementView), ./_flows/seed.flow (createAdvertisementViaApi, createTaxon),
 *   ./_flows/timeline.flow (timelineRows), ./_flows/user-management.flow (userGridRows).
 * Outputs: Playwright HTML report entries (one per test), PNG screenshots attached to the report
 *   when PW_SCREENSHOTS is set. Creates the worker's own administrator account, one advertisement and one
 *   category.
 * Returns: exit code from the Playwright test runner -- 0 when every test in this file passes,
 *   non-zero otherwise.
 * ──────────────────────────────────────────────────────────────────────────── */
const { test, expect } = require('./_fixtures');
const { screenshot } = require('./_helpers');
const { findTaxons, openReferenceDataTab, categoryManagementView } = require('./_flows/category.flow');
const { createAdvertisementViaApi, createTaxon } = require('./_flows/seed.flow');
const { timelineRows } = require('./_flows/timeline.flow');
const { userGridRows } = require('./_flows/user-management.flow');

async function assertNoUnlabeledIconButtons(page, screenshotName) {
  const offenders = await page.evaluate(() => {
    function findAll(root, selector, acc = []) {
      acc.push(...root.querySelectorAll(selector));
      for (const el of root.querySelectorAll('*')) {
        if (el.shadowRoot) findAll(el.shadowRoot, selector, acc);
      }
      return acc;
    }
    return findAll(document, 'vaadin-button, button')
      // eslint-disable-next-line playwright/missing-playwright-await -- DOM call inside page code
      .filter(b => b.offsetParent !== null && !b.textContent.trim() && !b.getAttribute('aria-label'))
      .map(b => b.outerHTML.substring(0, 150));
  });
  expect(offenders, `Icon-only buttons missing aria-label: ${JSON.stringify(offenders)}`).toHaveLength(0);
  if (screenshotName) await screenshot(page, screenshotName);
}

test.describe('Accessibility — buttons with only an icon have an accessible name', () => {
  test('administrator walks through the main tabs — no icon-only button without an accessible name on the Advertisements, Users, Timeline and Reference Data tabs or in the Reference Data filter panel', async ({ pageAs, adminAccount, adminKey, request, unique }) => {
    await createAdvertisementViaApi(request, adminKey, { title: unique('Accessibility Ad'), description: 'Seeded for the accessibility check.', adKind: 'OFFER' });
    const category = await createTaxon(request, adminKey, unique, 'CATEGORY', 'Accessibility');
    const page = await pageAs(adminAccount);

    await test.step('Look at the Advertisements tab — every icon-only button has an accessible name', async () => {
      await page.getByTestId('advertisement-card').first().waitFor({ timeout: 8000 });
      await assertNoUnlabeledIconButtons(page, 'accessibility-advertisements-tab');
    });

    await test.step('Open the Users tab — every icon-only button has an accessible name', async () => {
      await page.getByRole('tab', { name: /Users|Користувачі/i }).click();
      await userGridRows(page).first().waitFor({ timeout: 8000 });
      await assertNoUnlabeledIconButtons(page, 'accessibility-users-tab');
    });

    await test.step('Open the Timeline tab — every icon-only button has an accessible name', async () => {
      await page.getByRole('tab', { name: /Timeline|Таймлайн/i }).click();
      await timelineRows(page).first().waitFor({ timeout: 8000 });
      await assertNoUnlabeledIconButtons(page, 'accessibility-timeline-tab');
    });

    await test.step('Open the Reference Data tab — every icon-only button has an accessible name', async () => {
      await openReferenceDataTab(page);
      await categoryManagementView(page).getByRole('listitem').filter({ has: page.getByRole('button') }).first().waitFor({ timeout: 8000 });
      await assertNoUnlabeledIconButtons(page, 'accessibility-reference-data-tab');
    });

    await test.step('Search the reference data categories in the filter panel — every icon-only button has an accessible name', async () => {
      await findTaxons(page, 'category', category.nameEn);
      await expect(categoryManagementView(page).getByRole('listitem').filter({ hasText: category.nameEn })).toHaveCount(1, { timeout: 8000 });
      await assertNoUnlabeledIconButtons(page, 'accessibility-reference-data-filter-panel');
    });
  });
});
