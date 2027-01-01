/* ── Header ───────────────────────────────────────────────────────────────
 * Description: Browser check of the developer-only API flow runner page and its MCP counterpart,
 *   in six independent tests. The first runs the default flow and asserts every diagram step is
 *   coloured passed or skipped with none failed; one card per flow, with the Authentication card
 *   checked and locked; the response code badges coloured per class; a node click opening the
 *   request and response card; the flows that need an administrator carry the tag "needs an
 *   administrator" and no administrator note is shown, and the Administrator account block shows its
 *   explanation with empty e-mail and password fields and the e-mail placeholder from the served collection; and Clear and any selection change after a
 *   run asking for confirmation. The second unchecks the Moderation card, works with templates
 *   (the label follows the selection -- Custom, Administrator, Moderator or User; the Administrator,
 *   Moderator and User templates with growing sets of flows; a pasted configuration applies, an
 *   invalid one is rejected; a saved template that survives a reload and is deleted), then asserts
 *   every Moderation step is skipped and none failed, and the opened Moderation flow says "flow not
 *   selected"; typed administrator credentials stay out of the copied configuration and the saved
 *   templates. The third sets a too-short user password in the Authentication settings and asserts
 *   auth.user is the only failed step while auth.key passes. The fourth opens the MCP page, selects
 *   its Tools tab and asserts the catalog lists exactly one tool for every operation id of the live
 *   OpenAPI, the key field is empty on open and opening the page posts no /api/users request, a
 *   listTaxons call returns a non-error result, a getMe call with a pasted key succeeds and, once the
 *   key field is cleared, shows HTTP 401; the
 *   getAdvertisement arguments hold a numeric id, the listAdvertisements arguments carry page 0 and
 *   a locale and show the "Optional:" hint, and a screenshot of the catalog is taken, all through
 *   one detail panel opened by a card click and closed by clicking the card again. The fifth selects
 *   the Flows tab of the MCP page, checks the fresh page is labelled "Administrator" and that User, Moderator and Administrator switch on growing sets of flows, runs
 *   the default MCP flow, asserts none failed, setup.init answered 200 and passed plus skipped steps
 *   equal the number of nodes, and opens the account.settings step card to check its event-stream
 *   response is shown indented. The sixth runs both pages with a plain user and with a moderator whose e-mail and password
 *   are typed in the Administrator account block and asserts nothing failed, the flows that need an administrator are
 *   skipped, and the administrator note names the account and those flows. The whole file skips
 *   itself when neither the runner page nor its Postman collection is served (a stack deployed without
 *   --dev-tools) and fails when only one of the two is.
 * Usage: run via the Playwright test runner -- `bash playwright/run.sh 11-api-flow-runner --ux`
 *   after `bash scripts/deploy-and-run.sh --reset-only-db --dev-tools`, or as part of the full e2e
 *   suite (`bash playwright/run.sh e2e --ux`).
 * Uses: @playwright/test (via ./_fixtures and ./_helpers), ./_flows/seed.flow (issueApiKeyViaApi).
 * Env: None.
 * Input: ./_fixtures (test, expect), ./_helpers (screenshot); the pages at /dev-tools/api-flows/ and /dev-tools/api-flows/mcp.html and the
 *   administrator the application creates at its start and the setup project logs in, whom the collection's default credentials point at.
 * Outputs: Playwright HTML report entries (one per test). The passing run creates only its own
 *   uniquely named test data in the app (users, API keys, taxons, provider profiles, advertisements,
 *   feedback), most of it removed again by the collection's delete steps.
 * Returns: exit code from the Playwright test runner -- 0 when every test in this file passes,
 *   non-zero otherwise.
 * ───────────────────────────────────────────────────────────────────────── */
const { test, expect } = require('./_fixtures');
const { screenshot } = require('./_helpers');
const { issueApiKeyViaApi } = require('./_flows/seed.flow');

const PAGE_URL = '/dev-tools/api-flows/';

const diagramOf = page => page.getByTestId('flow-diagram');
const flowMapOf = page => page.getByTestId('flow-map');
const flowDetailOf = page => page.getByTestId('flow-detail');
const templateLabelOf = page => page.getByTestId('template-label');
const flowCard = (page, name) => flowMapOf(page).getByRole('group', { name, exact: true });
const flowRegion = (diagram, name) => diagram.getByRole('region', { name, exact: true });
// A diagram step is a button named "<label>: <status>[, <code>]"; the pattern selects by status.
const stepsIn = (scope, status) => scope.getByRole('button', { name: new RegExp(`: ${status}`) });
const stepNamed = (diagram, label) => diagram.getByRole('button', { name: new RegExp(`^${label}:`) });
const stepCard = (page, label) => page.getByRole('dialog', { name: label, exact: true });
const adminNote = page => page.getByRole('status', { name: 'Administrator note' });

test.describe('Runner pages for the API flows', () => {

  test.beforeEach(async ({ request }) => {
    const runner = await request.get(`${PAGE_URL}index.html`);
    const collection = await request.get(`${PAGE_URL}postman/marketplace-rest-api.postman_collection.json`);
    const hasRunner = runner.status() === 200 && (await runner.text()).includes('run-button');
    const hasCollection = collection.status() === 200 && (collection.headers()['content-type'] ?? '').includes('json');
    test.skip(!hasRunner && !hasCollection, 'dev tools are not enabled on this stack');
    expect({ hasRunner, hasCollection }).toEqual({ hasRunner: true, hasCollection: true });
  });

  test('developer runs the default flows on the runner page — all steps passed or skipped, one card per flow, the Authentication flow opened with its response, status code colours per class, a step click opening its request and response, Clear and selection changes asking for confirmation after a run, flows for administrators tagged, the administrator account block with empty fields', async ({ page, request }) => {
    const runButton = page.getByRole('button', { name: 'Run selected' });
    const clearButton = page.getByRole('button', { name: 'Clear', exact: true });
    const confirmDialog = page.getByRole('dialog', { name: 'Confirm clearing the last run' });
    const diagram = diagramOf(page);
    const includeBox = flow => page.getByRole('checkbox', { name: `Include ${flow}`, exact: true });
    let cards;
    let nodes;
    let rows;

    await test.step('Open the runner page — the run button is ready, every flow has a card, Authentication is checked and locked, no step has a result yet', async () => {
      await page.goto(PAGE_URL);
      await screenshot(page, 'flow-runner-start');
      await expect(runButton).toBeEnabled();
      cards = await flowMapOf(page).getByRole('checkbox').count();
      expect(cards).toBeGreaterThan(0);
      await expect(includeBox('Authentication')).toBeChecked();
      await expect(includeBox('Authentication')).toBeDisabled();
      nodes = await diagram.getByRole('button').count();
      expect(nodes).toBeGreaterThan(0);
      await expect(stepsIn(diagram, '(passed|failed|skipped)')).toHaveCount(0);
    });

    await test.step('Run the selected flows — the first step turns passed, and when the run ends no step failed and every flow has its heading', async () => {
      await runButton.click();
      await expect(stepsIn(diagram, 'passed').first()).toBeVisible();
      await screenshot(page, 'flow-runner-running');

      await expect(runButton).toBeEnabled({ timeout: 60000 });
      rows = await diagram.getByRole('button').count();
      expect(rows).toBeGreaterThan(0);
      await expect(diagram.getByRole('button')).toHaveCount(nodes);
      await expect(stepsIn(diagram, 'failed')).toHaveCount(0);
      await expect(diagram.getByRole('heading', { level: 3 })).toHaveCount(cards);
    });

    await test.step('Open the Authentication flow and its Register user step — the response code 201 is coloured as a success, a rejected key step is coloured as a client error', async () => {
      await flowCard(page, 'Authentication').getByRole('button').click();
      const authRows = await flowDetailOf(page).getByRole('checkbox', { name: /^Include step / }).count();
      expect(authRows).toBeGreaterThan(0);
      await expect(flowRegion(diagram, 'Authentication').getByRole('button')).toHaveCount(authRows);
      await flowDetailOf(page).getByRole('button', { name: /Register user/ }).click();
      await expect(flowDetailOf(page).getByTestId('response-head').getByTestId('status-code')).toHaveText('201');
      await expect(flowDetailOf(page).getByTestId('response-head').getByTestId('status-code')).toHaveClass(/code-2xx/);
      await expect(stepNamed(diagram, 'Register user').getByTestId('status-code')).toHaveText('201');
      await expect(stepNamed(diagram, 'Revoked key is rejected').getByTestId('status-code')).toHaveClass(/code-4xx/);
    });

    await test.step('Click the Register user step in the diagram — a card with the request and the response opens, and Escape closes it', async () => {
      await stepNamed(diagram, 'Register user').click();
      const card = stepCard(page, 'Register user');
      await expect(card).toBeVisible();
      await expect(card.getByTestId('response-head').getByTestId('status-code')).toHaveText('201');
      await expect(card.getByTestId('response-head').getByTestId('status-code')).toHaveClass(/code-2xx/);
      await expect(card.getByText('POST', { exact: true })).toHaveText('POST');
      await expect(card.getByTestId('response-head')).toBeVisible();
      await screenshot(page, 'flow-runner-card');
      await page.keyboard.press('Escape');
      await expect(card).toBeHidden();
    });

    await test.step('Look at the result of the run — every step passed or skipped, no flow shows a failure, every flow card shows its counts', async () => {
      const passed = await stepsIn(diagram, 'passed').count();
      const skipped = await stepsIn(diagram, 'skipped').count();
      expect(passed + skipped).toBe(rows);
      expect(passed).toBeGreaterThan(0);
      await expect(flowMapOf(page).getByText(/^\d+ failed$/)).toHaveCount(0);
      await expect(flowMapOf(page).getByText(/^\d+ (passed|failed|skipped)$/)).toHaveCount(cards);
      await screenshot(page, 'flow-runner-passed');
    });

    await test.step('Look at the flows for administrators — they carry the tag, no administrator note is shown, and the account block has empty fields with an explanation', async () => {
      const collectionJson = await (await request.get(`${PAGE_URL}postman/marketplace-rest-api.postman_collection.json`)).json();
      const gated = collectionJson.item.filter(flow => String(flow.description || '').trim().startsWith('when: adminRights=yes')).map(flow => flow.name);
      expect(gated.length).toBeGreaterThan(0);
      await expect(flowMapOf(page).getByText('needs an administrator')).toHaveCount(gated.length);
      for (const name of gated) {
        await expect(flowCard(page, name).getByText('needs an administrator')).toHaveCount(1);
      }
      await expect(adminNote(page)).toBeHidden();
      const defaultEmail = collectionJson.variable.find(entry => entry.key === 'email').value;
      const adminEmail = page.getByRole('textbox', { name: 'Administrator e-mail' });
      await expect(adminEmail).toHaveValue('');
      await expect(adminEmail).toHaveAttribute('placeholder', defaultEmail);
      await expect(page.getByLabel('Administrator password')).toHaveValue('');
      await expect(page.getByText('which the application creates when it first starts')).toBeVisible();
    });

    await test.step('Press Clear, change the flow selection and switch the template after a run — each asks for confirmation, Cancel keeps the result, Clear and continue removes it', async () => {
      await clearButton.click();
      await expect(confirmDialog).toBeVisible();
      await confirmDialog.getByRole('button', { name: 'Cancel' }).click();
      await expect(stepsIn(diagram, 'passed').first()).toBeVisible();
      await includeBox('Moderation').click();
      await expect(confirmDialog).toBeVisible();
      await confirmDialog.getByRole('button', { name: 'Cancel' }).click();
      await expect(includeBox('Moderation')).toBeChecked();
      await page.getByRole('tab', { name: 'User', exact: true }).click();
      await expect(confirmDialog).toBeVisible();
      await confirmDialog.getByRole('button', { name: 'Cancel' }).click();
      await clearButton.click();
      await confirmDialog.getByRole('button', { name: 'Clear and continue' }).click();
      await expect(stepsIn(diagram, '(passed|failed|skipped)')).toHaveCount(0);
      await expect(clearButton).toBeDisabled();
    });
  });

  test('developer works with templates and unchecks the Moderation flow — the label follows the selection, the Administrator, Moderator and User templates switch on growing sets of flows, pasted configurations apply or are rejected, a saved template survives a reload and is deleted, the Moderation steps are skipped and the others pass, typed administrator credentials stay out of the copied configuration and the saved templates', async ({ page }) => {
    const runButton = page.getByRole('button', { name: 'Run selected' });
    const templateLabel = templateLabelOf(page);
    const templateTab = name => page.getByRole('tab', { name, exact: true });
    const configBox = page.getByRole('textbox', { name: 'Run configuration as JSON' });
    const applyConfig = page.getByRole('button', { name: 'Apply configuration' });
    const diagram = diagramOf(page);
    const moderationBox = page.getByRole('checkbox', { name: 'Include Moderation', exact: true });
    const checkedFlows = () => flowMapOf(page).getByRole('checkbox', { checked: true });
    const flowBox = name => page.getByRole('checkbox', { name: `Include ${name}`, exact: true });
    const secretEmail = 'secret.admin@example.com';
    const secretPassword = 'S3cret-Passw0rd-check';

    await test.step('Open the runner page and uncheck the Moderation flow — the label says Administrator at first and Custom after the change', async () => {
      await page.goto(PAGE_URL);
      await expect(runButton).toBeEnabled();
      await expect(templateLabel).toHaveText('Administrator');
      await moderationBox.uncheck();
      await expect(templateLabel).toHaveText('Custom');
    });

    await test.step('Switch between the User, Moderator and Administrator templates — each is labelled and switches on a larger set of flows', async () => {
      await moderationBox.check();
      const cardCount = await flowMapOf(page).getByRole('checkbox').count();
      await expect(checkedFlows()).toHaveCount(cardCount);
      await templateTab('User').click();
      await expect(templateLabel).toHaveText('User');
      const userFlows = await checkedFlows().count();
      await expect(flowBox('Taxons')).not.toBeChecked();
      await expect(flowBox('Moderation')).not.toBeChecked();
      await expect(flowBox('Users')).not.toBeChecked();
      await templateTab('Moderator').click();
      await expect(templateLabel).toHaveText('Moderator');
      const moderatorFlows = await checkedFlows().count();
      await expect(flowBox('Taxons')).toBeChecked();
      await expect(flowBox('Moderation')).toBeChecked();
      await expect(flowBox('Users')).not.toBeChecked();
      await templateTab('Administrator').click();
      await expect(templateLabel).toHaveText('Administrator');
      await expect(flowBox('Users')).toBeChecked();
      expect(userFlows).toBeLessThan(moderatorFlows);
      expect(moderatorFlows).toBeLessThan(cardCount);
    });

    await test.step('Paste a configuration with an unsupported version — it is rejected with a message and the label stays Administrator', async () => {
      await configBox.fill('{"version": 2}');
      await applyConfig.click();
      await expect(page.getByTestId('templates-bar').getByRole('status')).toContainText('version');
      await expect(templateLabel).toHaveText('Administrator');
    });

    await test.step('Uncheck Moderation and paste the Administrator configuration back — it applies, Moderation is checked again and the label says Administrator', async () => {
      await templateTab('Administrator').click();
      const administrator = await configBox.inputValue();
      await moderationBox.uncheck();
      await configBox.fill(administrator);
      await applyConfig.click();
      await expect(templateLabel).toHaveText('Administrator');
      await expect(moderationBox).toBeChecked();
    });

    await test.step('Uncheck Moderation, type administrator credentials and save the selection as the template check — the template appears and the label follows it', async () => {
      await moderationBox.uncheck();
      await page.getByRole('textbox', { name: 'Administrator e-mail' }).fill(secretEmail);
      await page.getByLabel('Administrator password').fill(secretPassword);
      await page.getByRole('textbox', { name: 'Template name' }).fill('check');
      await page.getByRole('button', { name: 'Save as' }).click();
      await expect(templateTab('check')).toBeVisible();
      await expect(templateLabel).toHaveText('check');
    });

    await test.step('Look at the copied configuration and the browser storage — the typed credentials are not in them', async () => {
      const configText = await configBox.inputValue();
      expect(configText).not.toContain(secretPassword);
      expect(configText).not.toContain(secretEmail);
      const stored = await page.evaluate(() => JSON.stringify(Object.entries(window.localStorage)));
      expect(stored).not.toContain(secretPassword);
      expect(stored).not.toContain(secretEmail);
    });

    await test.step('Reload the page and use the saved template — the credential fields are empty, the template keeps Moderation unchecked, and Delete check removes it', async () => {
      await page.reload();
      await expect(runButton).toBeEnabled();
      await expect(page.getByLabel('Administrator password')).toHaveValue('');
      await expect(page.getByRole('textbox', { name: 'Administrator e-mail' })).toHaveValue('');
      await templateTab('check').click();
      await expect(moderationBox).not.toBeChecked();
      await page.getByRole('button', { name: 'Delete check' }).click();
      await expect(templateTab('check')).toHaveCount(0);
    });

    await test.step('Run the Administrator template without Moderation — its steps are skipped, nothing failed, other steps passed, and the opened Moderation flow says it was not selected', async () => {
      await templateTab('Administrator').click();
      await moderationBox.uncheck();

      await runButton.click();
      await expect(runButton).toBeEnabled({ timeout: 60000 });

      const moderation = await flowRegion(diagram, 'Moderation').getByRole('button').count();
      expect(moderation).toBeGreaterThan(0);
      await expect(stepsIn(flowRegion(diagram, 'Moderation'), 'skipped')).toHaveCount(moderation);
      await expect(stepsIn(diagram, 'failed')).toHaveCount(0);
      await expect(flowCard(page, 'Moderation').getByText(/^\d+ skipped$/)).toBeVisible();
      await expect(stepsIn(diagram, 'passed').first()).toBeVisible();
      await flowCard(page, 'Moderation').getByRole('button').click();
      await flowDetailOf(page).getByRole('list').first().getByRole('button').first().click();
      await expect(flowDetailOf(page).getByText('flow not selected')).toBeVisible();
      await expect(flowDetailOf(page).getByTestId('response-head')).toHaveCount(0);
      await screenshot(page, 'flow-runner-unchecked');
    });
  });

  test('developer sets a too-short user password in the Authentication settings and runs — invalid JSON rejected without a run, the user registration step failed, the key step passed, the rest skipped, the run button enabled again', async ({ page }) => {
    const runButton = page.getByRole('button', { name: 'Run selected' });
    const settingsBox = page.getByRole('textbox', { name: 'Settings for Authentication as JSON' });
    const applyButton = flowDetailOf(page).getByRole('button', { name: 'Apply', exact: true });
    const diagram = diagramOf(page);

    await test.step('Open the Authentication settings and apply invalid JSON — it is rejected with a message and nothing runs', async () => {
      await page.goto(PAGE_URL);
      await expect(runButton).toBeEnabled();
      await flowCard(page, 'Authentication').getByRole('button').click();

      await settingsBox.fill('{');
      await applyButton.click();
      await expect(flowDetailOf(page).getByRole('status')).toContainText('not valid JSON');
      await expect(stepsIn(diagram, '(passed|failed|skipped)')).toHaveCount(0);
    });

    await test.step('Apply a too-short user password and run — only the Register user step failed, the key step passed, later steps were skipped, and the run button is enabled again', async () => {
      await settingsBox.fill('{"userPassword": "short"}');
      await applyButton.click();
      await runButton.click();

      await expect(stepsIn(diagram, 'failed')).toHaveCount(1, { timeout: 30000 });
      await expect(runButton).toBeEnabled({ timeout: 60000 });
      await expect(stepsIn(diagram, 'failed')).toHaveCount(1);
      await expect(stepsIn(diagram, 'failed')).toHaveAccessibleName(/^Register user: failed/);
      await expect(stepNamed(diagram, 'Issue API key')).toHaveAccessibleName(/: passed/);
      await expect(stepNamed(diagram, 'Delete flow user')).toHaveAccessibleName(/: skipped/);
      await screenshot(page, 'flow-runner-failed');
    });
  });

  test('developer opens the tool catalog of the MCP page — one tool for every operation of the live API description, opening the page creates no account, listing reference data works without a key, reading the own user works with a pasted key and shows HTTP 401 without one, argument examples hold the right types and the Optional hint', async ({ page, request, createUser }) => {
    const mcpResponse = await request.get(`${PAGE_URL}mcp.html`);
    expect(mcpResponse.status()).toBe(200);
    const accountRequests = [];
    const tools = page.getByTestId('tool-card');
    const panel = page.getByTestId('tool-detail');
    const selectTool = name => tools.getByRole('button', { name: new RegExp(`^${name}(?![A-Za-z0-9])`) }).click();

    await test.step('Open the Tools tab of the MCP page — the catalog has one tool for every operation of the API description, no account was created, and the key field stays empty', async () => {
      page.on('request', pageRequest => { if (pageRequest.method() === 'POST' && new URL(pageRequest.url()).pathname === '/api/users') accountRequests.push(pageRequest.url()); });
      await page.goto(`${PAGE_URL}mcp.html`);
      await page.getByRole('tab', { name: 'Tools', exact: true }).click();
      const apiDocs = await (await request.get('/v3/api-docs')).json();
      const operationIds = Object.values(apiDocs.paths).flatMap(item => Object.values(item).map(operation => operation.operationId))
        .filter(id => typeof id === 'string').sort();
      await expect(tools).toHaveCount(operationIds.length, { timeout: 30000 });
      const names = await tools.evaluateAll(entries => entries.map(entry => entry.dataset.tool).sort());
      expect(names).toEqual(operationIds);
      expect(accountRequests).toEqual([]);
      await expect(page.getByText('The key field stays empty')).toBeVisible();
    });

    await test.step('Call the reference data listing with empty arguments — the result is not an error', async () => {
      await selectTool('listTaxons');
      await panel.getByLabel('Arguments of listTaxons').fill('{}');
      await panel.getByRole('button', { name: 'Call listTaxons' }).click();
      await expect(panel.getByText('isError: false')).toBeVisible();
    });

    await test.step('Call the own user lookup with a pasted key and then without one — it succeeds with the key and shows HTTP 401 without it', async () => {
      await selectTool('getMe');
      const keyField = page.getByLabel('API key (optional)');
      await expect(keyField).toHaveValue('');
      const account = await createUser({ role: 'USER' });
      const key = await issueApiKeyViaApi(request, account);
      await keyField.fill(key);
      await panel.getByRole('button', { name: 'Call getMe' }).click();
      await expect(panel.getByText('isError: false')).toBeVisible();
      await expect(panel.getByText('"id"').first()).toBeVisible();
      await keyField.fill('');
      await panel.getByRole('button', { name: 'Call getMe' }).click();
      await expect(panel.getByText('isError: true')).toBeVisible();
      await expect(panel.getByText('HTTP 401')).toBeVisible();
    });

    await test.step('Look at the argument examples of two tools — the advertisement id is a number, the list starts at page 0 with a locale, and the Optional hint is shown', async () => {
      await selectTool('getAdvertisement');
      const advertisementArguments = JSON.parse(await panel.getByLabel('Arguments of getAdvertisement').inputValue());
      expect(typeof advertisementArguments.id).toBe('number');
      await selectTool('listAdvertisements');
      const listArguments = JSON.parse(await panel.getByLabel('Arguments of listAdvertisements').inputValue());
      expect(listArguments.page).toBe(0);
      expect(typeof listArguments.locale).toBe('string');
      await expect(panel.getByText('Optional:')).toBeVisible();
    });

    await test.step('Select the reference data listing again and click its card twice — its earlier arguments and result are kept, the second click closes the panel, and another card opens it again', async () => {
      await selectTool('listTaxons');
      await expect(panel.getByLabel('Arguments of listTaxons')).toHaveValue('{}');
      await expect(panel.getByText('isError: false')).toBeVisible();
      await selectTool('listTaxons');
      await expect(panel).toBeHidden();
      await selectTool('getMe');
      await screenshot(page, 'mcp-catalog');
    });
  });

  test('developer runs the default flows on the MCP page — nothing failed, every step passed or skipped, the session start answered 200, the fresh page labelled Administrator, the User, Moderator and Administrator templates switch on growing sets of flows, a step card shows its response as indented event stream', async ({ page, request }) => {
    const mcpResponse = await request.get(`${PAGE_URL}mcp.html`);
    expect(mcpResponse.status()).toBe(200);
    const runButton = page.getByRole('button', { name: 'Run selected' });
    const diagram = diagramOf(page);
    let nodes;

    await test.step('Open the Flows tab of the MCP page — the run button is ready and the diagram has steps', async () => {
      await page.goto(`${PAGE_URL}mcp.html`);
      await page.getByRole('tab', { name: 'Flows', exact: true }).click();
      await expect(runButton).toBeEnabled();
      nodes = await diagram.getByRole('button').count();
      expect(nodes).toBeGreaterThan(0);
    });

    await test.step('Look at the fresh page — the template label says Administrator', async () => {
      await expect(templateLabelOf(page)).toHaveText('Administrator');
    });

    await test.step('Switch between the User, Moderator and Administrator templates — each switches on a larger set of flows', async () => {
      const templateLabel = templateLabelOf(page);
      const templateTab = name => page.getByRole('tab', { name, exact: true });
      const checkedFlows = () => flowMapOf(page).getByRole('checkbox', { checked: true });
      const flowBox = name => page.getByRole('checkbox', { name: `Include ${name}`, exact: true });
      await templateTab('User').click();
      await expect(templateLabel).toHaveText('User');
      const userFlows = await checkedFlows().count();
      await expect(flowBox('Taxons')).not.toBeChecked();
      await expect(flowBox('Moderation')).not.toBeChecked();
      await expect(flowBox('Administration')).not.toBeChecked();
      await templateTab('Moderator').click();
      await expect(templateLabel).toHaveText('Moderator');
      const moderatorFlows = await checkedFlows().count();
      await expect(flowBox('Taxons')).toBeChecked();
      await expect(flowBox('Moderation')).toBeChecked();
      await expect(flowBox('Administration')).not.toBeChecked();
      await templateTab('Administrator').click();
      await expect(templateLabel).toHaveText('Administrator');
      await expect(flowBox('Administration')).toBeChecked();
      const administratorFlows = await checkedFlows().count();
      expect(userFlows).toBeLessThan(moderatorFlows);
      expect(moderatorFlows).toBeLessThan(administratorFlows);
    });

    await test.step('Run the selected flows — nothing failed, the session start answered 200 and every step passed or was skipped', async () => {
      await runButton.click();
      await expect(stepsIn(diagram, 'passed').first()).toBeVisible();
      await expect(runButton).toBeEnabled({ timeout: 60000 });
      await expect(diagram.getByRole('button')).toHaveCount(nodes);
      await expect(stepsIn(diagram, 'failed')).toHaveCount(0);
      await expect(stepNamed(diagram, 'Initialize session').getByTestId('status-code')).toHaveText('200');
      const passed = await stepsIn(diagram, 'passed').count();
      const skipped = await stepsIn(diagram, 'skipped').count();
      expect(passed + skipped).toBe(nodes);
      expect(passed).toBeGreaterThan(0);
    });

    await test.step('Click the Get my settings step — its card shows the response as an indented event stream', async () => {
      await stepNamed(diagram, 'Get my settings').click();
      const card = stepCard(page, 'Get my settings');
      await expect(card).toBeVisible();
      await expect(card.getByTestId('response-view').getByText('"jsonrpc": "2.0"')).toBeVisible();
      await page.keyboard.press('Escape');
      await screenshot(page, 'mcp-flow-passed');
    });
  });

  test('developer runs both runner pages with a plain user and with a moderator typed in as the administrator account — nothing failed, the flows for administrators skipped, the note naming the account and those flows', async ({ page, request, createUser }) => {
    const accounts = [await createUser({ role: 'USER' }), await createUser({ role: 'MODERATOR' })];
    const targets = [
      { name: 'REST', url: `${PAGE_URL}index.html`, collection: 'marketplace-rest-api', shot: 'flow-runner-no-admin' },
      { name: 'MCP', url: `${PAGE_URL}mcp.html`, collection: 'marketplace-mcp', shot: 'mcp-flow-runner-no-admin' }
    ];
    for (const account of accounts) {
      for (const target of targets) {
        await test.step(`Run the ${target.name} page with a ${account.role.toLowerCase()} account typed in as the administrator — nothing failed, the flows for administrators are skipped, the note names the account and those flows`, async () => {
          const served = await request.get(target.url);
          expect(served.status()).toBe(200);
          const collectionJson = await (await request.get(`${PAGE_URL}postman/${target.collection}.postman_collection.json`)).json();
          const gated = collectionJson.item.filter(flow => String(flow.description || '').trim().startsWith('when: adminRights=yes')).map(flow => flow.name);
          expect(gated.length).toBeGreaterThan(0);
          await page.goto(target.url);
          await page.getByRole('tab', { name: 'Flows', exact: true }).click();
          const runButton = page.getByRole('button', { name: 'Run selected' });
          await expect(runButton).toBeEnabled();
          await page.getByRole('textbox', { name: 'Administrator e-mail' }).fill(account.email);
          await page.getByLabel('Administrator password').fill(account.password);
          await runButton.click();
          await expect(runButton).toBeEnabled({ timeout: 90000 });
          await expect(stepsIn(diagramOf(page), 'failed')).toHaveCount(0);
          for (const name of gated) {
            await expect(flowCard(page, name).getByText(/^\d+ skipped$/)).toBeVisible();
          }
          const note = adminNote(page);
          await expect(note).toBeVisible();
          await expect(note).toContainText('Administrator account block');
          await expect(note).toContainText(account.email);
          for (const name of gated) {
            await expect(note).toContainText(name);
          }
          await screenshot(page, `${target.shot}-${account.role.toLowerCase()}`);
        });
      }
    }
  });
});
