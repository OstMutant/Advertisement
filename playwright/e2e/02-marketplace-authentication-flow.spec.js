/* ── Header ──────────────────────────────────────────────────────────────────
 * Description: Authentication e2e coverage -- account sign-up through the UI, login and logout,
 *   locale persistence, wrong-password and rate-limit rejections (one limit for the sign-in page and the
 *   API key endpoint), sign-in through the site header with the unsaved-name tab switch check,
 *   the sign-in server's OAuth authorization (refused clients, native clients, deleted accounts) and
 *   API key self-service. Tests are independent and each creates the accounts it uses; the
 *   unknown-client test uses none.
 * Usage: run via the Playwright test runner -- bash playwright/run.sh
 *   02-marketplace-authentication-flow --ux (runs alone or with any other spec), or as part of the
 *   full suite: bash playwright/run.sh e2e --ux.
 * Uses: @playwright/test.
 * Env: None.
 * Input: ./_fixtures (test, expect, createUser, pageAs, unique), ./_helpers (screenshot,
 *   closeNotification, accountOverlay, closeOverlay, isBehindIngress), ./_flows/auth.flow (runFillLoginFormFlow, runSubmitLoginFlow,
 *   runCancelLogoutFlow, runLogoutFlow), ./_flows/signup.flow (runSignUpFlow),
 *   ./_flows/language-switch.flow (runSwitchToUkrainianFlow, runSwitchToUkrainianLoggedInFlow,
 *   runSwitchToEnglishLoggedInFlow), ./_flows/audit.flow (runVerifySettingsAfterSignupFlow), ./_flows/seed.flow (issueApiKeyViaApi),
 *   ./_flows/user-management.flow (runFillUserRoleFlow, runSaveUserEditFlow, closeUserOverlay),
 *   ./_flows/entity-activity.flow (openEntityActivity, closeEntityActivity).
 * Outputs: Playwright HTML report entries for each test. Creates only its own uniquely named
 *   accounts (signed up through the UI or created through the REST API), the API keys issued for
 *   them and the OAuth clients its sign-in tests register; the deleted-account test deletes its own account.
 * Returns: Playwright's own pass/fail exit code convention -- 0 when every test in this file
 *   passes, non-zero otherwise.
 * ──────────────────────────────────────────────────────────────────────────── */
const { test, expect } = require('./_fixtures');
const { screenshot, closeNotification, accountOverlay, closeOverlay, cancelButton, isBehindIngress, breadcrumbBack } = require('./_helpers');
const { runLoginFlow, runFillLoginFormFlow, runSubmitLoginFlow, runCancelLogoutFlow, runLogoutFlow } = require('./_flows/auth.flow');
const { runSignUpFlow } = require('./_flows/signup.flow');
const { runSwitchToUkrainianFlow, runSwitchToUkrainianLoggedInFlow, runSwitchToEnglishLoggedInFlow } = require('./_flows/language-switch.flow');
const { runVerifySettingsAfterSignupFlow } = require('./_flows/audit.flow');
const { issueApiKeyViaApi } = require('./_flows/seed.flow');
const { runFillUserRoleFlow, runSaveUserEditFlow, closeUserOverlay } = require('./_flows/user-management.flow');
const { openEntityActivity, closeEntityActivity, activityOverlay } = require('./_flows/entity-activity.flow');

const SETTINGS_BUTTON = /^(settings|налаштування)$/i;
const INVALID_CREDENTIALS = /Invalid email or password|Невірна пошта або пароль/i;
const TOO_MANY_ATTEMPTS = /Too many login attempts|Забагато спроб входу/i;
const LOGIN_ENTRY = '/oauth2/authorization/site';
const SUBMIT_BUTTON = /^(log in|увійти)$/i;

// Builds a sign-up account whose name and lower-case e-mail both derive from one unique value.
function newSignUpAccount(unique, prefix) {
  const name = unique(prefix);
  const email = `${name.toLowerCase().replace(/\s+/g, '.')}@example.com`;
  return { name, email, password: 'password', role: 'USER', locale: 'en' };
}

// Submits the sign-in page the browser is on and waits for the server's answer (the same page with an error marker).
async function submitSignInPage(page) {
  await page.getByRole('button', { name: SUBMIT_BUTTON }).click();
  await page.waitForURL(url => url.pathname === '/login' && url.search.startsWith('?error'), { timeout: 10000 });
}

// Fills the sign-in page with the given credentials and submits it expecting a rejection.
async function failSignIn(page, email, password) {
  await runFillLoginFormFlow(page, { email, password });
  await submitSignInPage(page);
}

// Records the address of every top-level navigation request, redirects included.
function recordNavigations(page) {
  const hops = [];
  page.on('request', request => {
    if (request.isNavigationRequest() && request.frame() === page.mainFrame()) hops.push(request.url());
  });
  return hops;
}

// Records console errors, failed responses and redirected Vaadin UIDL calls from now on.
function recordProblems(page) {
  const problems = [];
  page.on('console', message => {
    if (message.type() === 'error') problems.push(`console: ${message.text()}`);
  });
  page.on('response', response => {
    const uidl = response.url().includes('v-r=uidl');
    if (response.status() >= 400 || (uidl && response.status() >= 300)) {
      problems.push(`${response.status()} ${response.request().method()} ${response.url()}`);
    }
  });
  return problems;
}

test.describe('Authentication flow', () => {
  test.describe.configure({ timeout: 90000 });

  test.beforeEach(async ({ page }) => {
    await page.goto('/');
  });

  // === Section 1: Account creation ===

  test('new user signs up in English — USER role assigned, settings open, activity created', async ({ page, unique }) => {
    const user = newSignUpAccount(unique, 'Signup En');

    await runSignUpFlow(page, expect, user, 'USER', async () => {
      await runVerifySettingsAfterSignupFlow(page, expect, { screenshotName: 'signup-en-settings' });
    });
  });

  test('new user signs up in Ukrainian — USER role assigned, settings open, activity created', async ({ page, unique }) => {
    const user = newSignUpAccount(unique, 'Signup Uk');

    await runSwitchToUkrainianFlow(page, expect);
    await runSignUpFlow(page, expect, user, 'USER', async () => {
      await runVerifySettingsAfterSignupFlow(page, expect, { screenshotName: 'signup-uk-settings' });
    }, 'uk');
  });

  // === Section 2: Authentication tests ===

  test('user logs in with the e-mail in capitals — cancel logout keeps session, confirm logout works', async ({ page, createUser }) => {
    const user = await createUser();

    // the address is accepted in any letter case
    await runFillLoginFormFlow(page, { ...user, email: user.email.toUpperCase() });
    await runSubmitLoginFlow(page, expect, user);
    await runCancelLogoutFlow(page, expect);
    await runLogoutFlow(page, expect);
  });

  test('user — locale persists across logout and re-login', async ({ page, createUser }) => {
    const user = await createUser();

    await test.step('login, switch to Ukrainian, logout', async () => {
      await runLoginFlow(page, expect, user);
      await runSwitchToUkrainianLoggedInFlow(page, expect);
      await runLogoutFlow(page, expect);
    });

    await test.step('re-login keeps Ukrainian, switch to English, logout', async () => {
      await runLoginFlow(page, expect, { ...user, locale: 'uk' });
      await screenshot(page, 'auth-locale-persist-uk-after-relogin');
      await runSwitchToEnglishLoggedInFlow(page, expect);
      await runLogoutFlow(page, expect);
    });

    await test.step('re-login keeps English, logout', async () => {
      await runLoginFlow(page, expect, user);
      await screenshot(page, 'auth-locale-persist-en-after-relogin');
      await runLogoutFlow(page, expect);
    });
  });

  test('wrong password — the sign-in page shows the invalid-credentials error, user stays logged out', async ({ page, createUser }) => {
    const user = await createUser();

    await failSignIn(page, user.email, 'wrongpassword123');
    await screenshot(page, 'auth-failure-submitted');

    await expect(page.getByRole('alert')).toContainText(INVALID_CREDENTIALS);
    await expect(page.getByLabel(/^(email|електронна пошта)$/i)).toBeVisible();
    await screenshot(page, 'auth-failure-not-logged-in');

    await page.goto('/');
    await expect(page.getByRole('button', { name: /log in|увійти/i }).first()).toBeVisible({ timeout: 15000 });
    await expect(page.getByRole('button', { name: SETTINGS_BUTTON })).toBeHidden();
  });

  test('new user exceeds login attempts — 5 wrong passwords in mixed letter case rejected, 6th blocked with too-many-attempts message, correct password still blocked during lockout', async ({ page, unique }) => {
    const rateLimitUser = newSignUpAccount(unique, 'Rate Limit User');
    await runSignUpFlow(page, expect, rateLimitUser, 'USER');
    await page.goto('/');

    // wrong attempts with another letter case of the address count against the same limit
    for (let attempt = 1; attempt <= 5; attempt++) {
      await failSignIn(page, attempt % 2 === 0 ? rateLimitUser.email.toUpperCase() : rateLimitUser.email, 'wrongpassword123');
      await expect(page.getByRole('alert')).toContainText(INVALID_CREDENTIALS);
    }
    await screenshot(page, 'login-rate-limit-attempts-exhausted');

    // 6th attempt — limiter now blocks before checking credentials at all
    await runFillLoginFormFlow(page, { email: rateLimitUser.email, password: 'wrongpassword123' });
    await page.getByRole('button', { name: SUBMIT_BUTTON }).click();
    await page.waitForURL(url => url.pathname === '/login' && url.search === '?error=too_many', { timeout: 10000 });
    await expect(page.getByRole('alert')).toContainText(TOO_MANY_ATTEMPTS);
    await screenshot(page, 'login-rate-limit-message');

    // Correct password is also blocked while the lockout window is active
    await runFillLoginFormFlow(page, rateLimitUser);
    await page.getByRole('button', { name: SUBMIT_BUTTON }).click();
    await page.waitForURL(url => url.pathname === '/login' && url.search === '?error=too_many', { timeout: 10000 });
    await expect(page.getByRole('alert')).toContainText(TOO_MANY_ATTEMPTS);
    await expect(page.getByRole('button', { name: SETTINGS_BUTTON })).toBeHidden();
  });

  test('attacker spends the password budget on the API key endpoint — 5 wrong passwords over HTTP Basic (one in a header without the space), 6th answered 429, the sign-in page refuses the same address with the correct password', async ({ page, request, createUser }) => {
    const user = await createUser();
    const issueKeyWith = (password, prefix = 'Basic ') => request.post('/api/api-keys', {
      headers: { Authorization: `${prefix}${Buffer.from(`${user.email}:${password}`).toString('base64')}` },
      data: { label: 'shared limit' },
    });

    // the server also reads a header without the space, so that form must count too
    expect((await issueKeyWith('wrongpassword123', 'BasicX')).status()).toBe(401);
    for (let attempt = 2; attempt <= 5; attempt++) {
      expect((await issueKeyWith('wrongpassword123')).status()).toBe(401);
    }
    expect((await issueKeyWith(user.password)).status()).toBe(429);

    await page.goto('/');
    await runFillLoginFormFlow(page, user);
    await page.getByRole('button', { name: SUBMIT_BUTTON }).click();
    await page.waitForURL(url => url.pathname === '/login' && url.search === '?error=too_many', { timeout: 10000 });
    await expect(page.getByRole('alert')).toContainText(TOO_MANY_ATTEMPTS);
    await screenshot(page, 'login-rate-limit-shared-with-api');
  });

  test('attacker probes a taken e-mail with parallel registrations — 5 answered as already registered, the rest refused with 429', async ({ request, createUser }) => {
    test.skip(isBehindIngress(await request.get('/')), 'an ingress replaces the forwarded headers of a client');
    const user = await createUser();
    // an address of its own, so the failures do not lock out the registrations of other tests
    const octet = limit => Math.floor(Math.random() * limit);
    const address = `198.${18 + octet(2)}.${octet(256)}.${1 + octet(254)}`;
    const answers = await Promise.all(Array.from({ length: 8 }, () => request.post('/api/users', {
      headers: { 'X-Forwarded-For': address },
      data: { name: 'Probe', email: user.email, password: 'password123' },
    })));

    expect(answers.map(answer => answer.status()).sort()).toEqual([409, 409, 409, 409, 409, 429, 429, 429]);
  });

  test('user signs in through the header button — entry URL carries language and route, round trip back to the original route, signed-in e-mail in the header, account name in the account overlay, a tab switch with unsaved name asks first', async ({ page, createUser, baseURL }) => {
    const user = await createUser();
    const issuer = new URL(baseURL).origin;

    await page.goto('/?probe=1');
    await expect(page.getByRole('button', { name: /log in/i }).first()).toBeVisible({ timeout: 15000 });
    await screenshot(page, 'site-oidc-header-english');

    const hops = recordNavigations(page);
    await page.getByRole('button', { name: /log in/i }).first().click();
    await expect(page).toHaveURL(`${issuer}/login`);
    const entry = new URL(hops.find(hop => new URL(hop).pathname === LOGIN_ENTRY));
    expect(entry.searchParams.get('ui_locales')).toMatch(/^en(-[A-Z]{2})?$/);
    expect(entry.searchParams.get('continue')).toBe('/?probe=1');
    await screenshot(page, 'site-oidc-server-login-page');

    await runLoginFlow(page, expect, user);
    await expect(page).toHaveURL(`${issuer}/?probe=1`);
    await screenshot(page, 'site-oidc-returned-probe');

    const paths = hops.map(hop => new URL(hop).pathname);
    expect(paths).toEqual(expect.arrayContaining([LOGIN_ENTRY, '/login', '/oauth2/authorize', '/login/oauth2/code/site', '/']));
    expect(hops.filter(hop => new URL(hop).pathname === '/oauth2/authorize').every(hop => hop.startsWith(`${issuer}/`))).toBe(true);

    await expect(page.getByText(`Signed in as: ${user.email}`)).toBeVisible();
    await page.getByRole('button', { name: SETTINGS_BUTTON }).click();
    await accountOverlay(page).getByRole('tab', { name: 'Name', exact: true }).click();
    await expect(accountOverlay(page).getByText(user.name, { exact: true }).first()).toBeVisible({ timeout: 10000 });

    await test.step('a tab switch with unsaved name asks first, name field limited to 100 characters, blank name refused', async () => {
      const unsavedDialog = page.getByRole('dialog', { name: 'Unsaved Changes' });
      const nameField = accountOverlay(page).getByTestId('user-dialog-field-name-label').getByRole('textbox');

      await accountOverlay(page).getByRole('button', { name: 'Edit' }).click();
      await expect(nameField).toHaveAttribute('maxlength', '100');
      await nameField.fill('   ');
      await expect(accountOverlay(page).getByText('Name is required')).toBeVisible();
      await expect(nameField).toBeVisible();
      await nameField.fill('Unsaved name');
      await accountOverlay(page).getByRole('tab', { name: 'Settings', exact: true }).click();
      await expect(unsavedDialog.getByRole('heading', { name: 'Unsaved Changes' })).toBeVisible();
      await unsavedDialog.getByRole('button', { name: 'Keep editing' }).click();
      await expect(unsavedDialog).toBeHidden();
      await expect(nameField).toHaveValue('Unsaved name');
      await expect(accountOverlay(page).getByRole('tab', { name: 'Name', exact: true })).toHaveAttribute('aria-selected', 'true');

      await accountOverlay(page).getByRole('tab', { name: 'Settings', exact: true }).click();
      await expect(unsavedDialog.getByRole('heading', { name: 'Unsaved Changes' })).toBeVisible();
      await unsavedDialog.getByRole('button', { name: 'Discard', exact: true }).click();
      await expect(accountOverlay(page).getByRole('tab', { name: 'Settings', exact: true })).toHaveAttribute('aria-selected', 'true');

      await accountOverlay(page).getByRole('tab', { name: 'Name', exact: true }).click();
      await expect(accountOverlay(page).getByText(user.name, { exact: true }).first()).toBeVisible();
    });

    await screenshot(page, 'site-oidc-account-overlay');
    await closeOverlay(page);
  });

  test('visitor with a Ukrainian UI signs in — the sign-in page is Ukrainian, the chosen language stays after the return', async ({ page, createUser, baseURL }) => {
    const user = await createUser();
    const issuer = new URL(baseURL).origin;

    await runSwitchToUkrainianFlow(page, expect);
    await screenshot(page, 'site-oidc-header-ukrainian');

    await page.getByRole('button', { name: 'Увійти' }).first().click();
    await expect(page).toHaveURL(`${issuer}/login`);
    await expect(page.getByLabel('Електронна пошта')).toBeVisible();
    await expect(page.getByLabel('Пароль')).toBeVisible();
    await expect(page.getByRole('button', { name: 'Увійти' })).toBeVisible();
    await screenshot(page, 'site-oidc-login-page-ukrainian');

    await runLoginFlow(page, expect, user, 'uk');
    await screenshot(page, 'site-oidc-returned-chosen-ukrainian');
  });

  test('user with a saved Ukrainian locale signs in from an English page — the site opens in Ukrainian after the return', async ({ page, createUser }) => {
    const user = await createUser({ locale: 'uk' });

    await page.goto('/');
    await runLoginFlow(page, expect, user);
    await expect(page.getByRole('button', { name: /^налаштування$/i })).toBeVisible({ timeout: 15000 });
    await screenshot(page, 'site-oidc-returned-ukrainian');
  });

  test('user signs out — settings button gone, no console error or failed response, next sign-in asks for the password again', async ({ page, createUser, baseURL }) => {
    const user = await createUser();
    const issuer = new URL(baseURL).origin;

    await runLoginFlow(page, expect, user);

    const problems = recordProblems(page);
    await runLogoutFlow(page, expect);
    await expect(page.getByRole('button', { name: SETTINGS_BUTTON })).toBeHidden();
    expect(problems).toEqual([]);

    await page.getByRole('button', { name: /log in|увійти/i }).first().click();
    await expect(page).toHaveURL(`${issuer}/login`);
    await expect(page.getByLabel('Password')).toBeVisible();
    await screenshot(page, 'site-oidc-password-asked-again');
  });

  test('a foreign continue address — the person stays on the site origin after signing in and the entry still redirects to the authorize endpoint', async ({ page, request, createUser, baseURL }) => {
    const user = await createUser();
    const origin = new URL(baseURL).origin;

    const response = await request.get(`${LOGIN_ENTRY}?ui_locales=uk&continue=https://evil.example/`, { maxRedirects: 0 });
    expect(response.status()).toBe(302);
    expect(response.headers().location).toContain('/oauth2/authorize');
    expect(response.headers().location).toContain('ui_locales=uk');

    const hops = recordNavigations(page);
    await page.goto(`${LOGIN_ENTRY}?continue=https://evil.example/`);
    await expect(page).toHaveURL(`${origin}/login`);
    await runLoginFlow(page, expect, user);

    expect(page.url()).toBe(`${origin}/`);
    expect(hops.filter(hop => new URL(hop).hostname === 'evil.example')).toEqual([]);
    await screenshot(page, 'site-oidc-foreign-continue-ignored');
  });

  test('signed-in user opens the sign-in entry again — returned to the site signed in with no password prompt while the server session lives', async ({ page, createUser, baseURL }) => {
    const user = await createUser();
    const origin = new URL(baseURL).origin;

    await runLoginFlow(page, expect, user);

    const hops = recordNavigations(page);
    await page.goto(LOGIN_ENTRY);
    await page.waitForURL(url => url.pathname === '/');
    await expect(page.getByRole('button', { name: SETTINGS_BUTTON })).toBeVisible({ timeout: 15000 });
    expect(hops.map(hop => new URL(hop).pathname)).not.toContain('/login');
    expect(page.url()).toBe(`${origin}/`);
  });

  // === Section 3: API key self-service ===

  test('user reviews and revokes own API keys — empty state, two REST-issued keys listed by label and prefix with no key value, cancel keeps the key, confirm revokes it, revoked key gets 401 on REST, show-revoked toggle lists it as revoked, other key still works, own account rename shows in the account overlay at once', async ({ pageAs, createUser, request, unique }) => {
    const user = await createUser();
    const page = await pageAs(user);
    const grid = page.getByRole('treegrid');
    const labelA = unique('laptop');
    const labelB = unique('ci');
    const dialog = page.getByRole('dialog', { name: 'Revoke API key?' });
    let rawA;
    let rawB;

    await test.step('empty state before any key is issued', async () => {
      await page.getByRole('button', { name: SETTINGS_BUTTON }).click();
      await expect(page.getByRole('tab', { name: 'API keys' })).toBeVisible();
      await page.getByRole('tab', { name: 'API keys' }).click();
      await expect(page.getByText('No API keys to show.')).toBeVisible();
    });

    await test.step('two REST-issued keys are listed by label and prefix, never by value', async () => {
      rawA = await issueApiKeyViaApi(request, user, labelA);
      rawB = await issueApiKeyViaApi(request, user, labelB);

      await page.getByRole('tab', { name: /^settings$/i }).click();
      await page.getByRole('tab', { name: 'API keys' }).click();
      await expect(grid.getByRole('gridcell', { name: labelA, exact: true })).toBeVisible();
      await expect(grid.getByRole('gridcell', { name: labelB, exact: true })).toBeVisible();
      await expect(grid.getByRole('gridcell', { name: rawA.slice(0, 10) + '...' })).toBeVisible();
      await expect(page.getByText(rawA)).toHaveCount(0);
      await screenshot(page, 'api-keys-listed');
    });

    await test.step('cancel in the confirm dialog keeps the key', async () => {
      await page.getByRole('button', { name: 'Revoke key ' + labelA }).click();
      await expect(dialog.getByRole('heading', { name: 'Revoke API key?' })).toBeVisible();
      await expect(dialog).toContainText(labelA);
      await dialog.getByRole('button', { name: 'Cancel' }).click();
      await dialog.waitFor({ state: 'hidden', timeout: 5000 });
      await expect(grid.getByRole('gridcell', { name: labelA, exact: true })).toBeVisible();
    });

    await test.step('confirm revokes the key and hides it from the default list', async () => {
      await page.getByRole('button', { name: 'Revoke key ' + labelA }).click();
      await dialog.getByRole('button', { name: 'Revoke key', exact: true }).click();
      await expect(page.getByText('API key revoked')).toBeVisible();
      await closeNotification(page);
      await expect(grid.getByRole('gridcell', { name: labelA, exact: true })).toHaveCount(0);
      await expect(grid.getByRole('gridcell', { name: labelB, exact: true })).toBeVisible();
    });

    await test.step('REST rejects the revoked key and still accepts the other one', async () => {
      const revoked = await request.get('/api/api-keys', { headers: { Authorization: 'Bearer ' + rawA } });
      expect(revoked.status()).toBe(401);
      const active = await request.get('/api/api-keys', { headers: { Authorization: 'Bearer ' + rawB } });
      expect(active.status()).toBe(200);
    });

    await test.step('show-revoked toggle lists the revoked key with its status', async () => {
      await page.getByRole('checkbox', { name: 'Show revoked keys' }).check();
      await expect(grid.getByRole('gridcell', { name: labelA, exact: true })).toBeVisible();
      await expect(grid.getByRole('gridcell', { name: /^Revoked / })).toBeVisible();
      await screenshot(page, 'api-keys-show-revoked');
    });

    await test.step('the user renames their own account and the account overlay shows the new name at once', async () => {
      const newName = unique('Renamed');
      await accountOverlay(page).getByRole('tab', { name: 'Name', exact: true }).click();
      await accountOverlay(page).getByRole('button', { name: 'Edit' }).click();
      await runFillUserRoleFlow(page, { name: newName });
      await runSaveUserEditFlow(page, expect, 'self-rename');

      await openEntityActivity(page);
      await expect(breadcrumbBack(activityOverlay(page)).last()).toContainText(newName);
      await closeEntityActivity(page);

      await cancelButton(accountOverlay(page)).click();
      await expect(accountOverlay(page).getByRole('heading', { name: newName, exact: true })).toBeVisible();
      await screenshot(page, 'self-rename-overlay-view');

      await closeUserOverlay(page);
      await expect(page.getByText(`Signed in as: ${user.email}`)).toBeVisible();
    });
  });

  test('visitor opens the authorize address of an unknown client — refused before login in English and Ukrainian with status 400, refused heading and alert visible, no Whitelabel page, the language the request asks for wins', async ({ page, browser, baseURL }) => {
    const AUTHORIZE = '/oauth2/authorize?response_type=code&client_id=unknown-client&redirect_uri=http%3A%2F%2Flocalhost%2Fcallback&state=x';

    await test.step('English page', async () => {
      const response = await page.goto(AUTHORIZE);
      expect(response.status()).toBe(400);
      await expect(page.getByRole('heading', { name: 'Sign-in refused' })).toBeVisible();
      await expect(page.getByRole('alert')).toContainText('The application sent a sign-in request that cannot be accepted.');
      await expect(page.getByText('Whitelabel')).toHaveCount(0);
      await screenshot(page, 'auth-refused-en');
    });

    await test.step('Ukrainian page', async () => {
      const context = await browser.newContext({ baseURL, locale: 'uk-UA' });
      try {
        const ukPage = await context.newPage();
        const response = await ukPage.goto(AUTHORIZE);
        expect(response.status()).toBe(400);
        await expect(ukPage.getByRole('heading', { name: 'Вхід відхилено' })).toBeVisible();
        await expect(ukPage.getByRole('alert')).toContainText('Застосунок надіслав запит на вхід');
        await expect(ukPage.getByText('Whitelabel')).toHaveCount(0);
        await screenshot(ukPage, 'auth-refused-uk');
      } finally {
        await context.close();
      }
    });

    await test.step('English browser, a request that asks for Ukrainian', async () => {
      const response = await page.goto(`${AUTHORIZE}&ui_locales=uk`);
      expect(response.status()).toBe(400);
      await expect(page.getByRole('heading', { name: 'Вхід відхилено' })).toBeVisible();
    });
  });

  test('user signs a native client in — localhost port that was never registered, no scope asked, consent in the language the request asks for, consent shows the own-data permission, Allow returns a code to that port', async ({ page, request, createUser, unique }) => {
    const clientName = unique('Native CLI');
    const registration = await request.post('/oauth2/register', {
      data: {
        client_name: clientName,
        redirect_uris: ['http://localhost/callback'],
        token_endpoint_auth_method: 'none',
        grant_types: ['authorization_code', 'refresh_token'],
        response_types: ['code'],
      },
    });
    expect(registration.status()).toBe(201);
    const { client_id: clientId } = await registration.json();

    const user = await createUser();
    const redirect = 'http://localhost:53999/callback';

    const authorize = '/oauth2/authorize?' + new URLSearchParams({
      response_type: 'code',
      client_id: clientId,
      redirect_uri: redirect,
      state: 'native-state',
      code_challenge: 'E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM',
      code_challenge_method: 'S256',
    });

    await test.step('after the password, the consent page keeps the language the request asked for', async () => {
      await page.goto(`${authorize}&ui_locales=uk`);
      await runFillLoginFormFlow(page, user);
      await page.getByRole('button', { name: /^(log in|увійти)$/i }).click();
      await page.waitForURL(url => url.pathname === '/oauth2/consent', { timeout: 15000 });
      await expect(page.getByRole('heading', { name: 'Надати доступ' })).toBeVisible();
      await screenshot(page, 'auth-consent-uk');
    });

    await page.goto(authorize);
    await page.waitForURL(url => url.pathname === '/oauth2/consent', { timeout: 15000 });

    await expect(page.getByRole('heading', { name: 'Allow access' })).toBeVisible();
    await expect(page.getByText(clientName, { exact: true })).toBeVisible();
    await expect(page.getByRole('strong').filter({ hasText: 'localhost' })).toBeVisible();
    const ownData = page.getByRole('checkbox', { name: 'Act on your own data: read it and make changes in your name' });
    await expect(ownData).toBeVisible();
    await expect(ownData).toBeChecked();
    await screenshot(page, 'auth-consent-native-client');

    const callbackRequest = page.waitForRequest(sent => sent.url().startsWith(redirect), { timeout: 15000 });
    await page.getByRole('button', { name: 'Allow', exact: true }).click();
    const callback = new URL((await callbackRequest).url());
    expect(callback.searchParams.get('code')).toBeTruthy();
    expect(callback.searchParams.get('state')).toBe('native-state');
    expect(callback.port).toBe('53999');
  });

  test('visitor whose account is deleted while signed in at the sign-in server only — Log In on the site asks for the password again', async ({ page, request, createUser, adminKey, unique }) => {
    const redirect = 'http://localhost:53999/callback';
    const registration = await request.post('/oauth2/register', {
      data: {
        client_name: unique('Deleted account CLI'),
        redirect_uris: [redirect],
        token_endpoint_auth_method: 'none',
        grant_types: ['authorization_code', 'refresh_token'],
        response_types: ['code'],
      },
    });
    expect(registration.status()).toBe(201);
    const { client_id: clientId } = await registration.json();
    const user = await createUser();

    await page.goto('/oauth2/authorize?' + new URLSearchParams({
      response_type: 'code',
      client_id: clientId,
      redirect_uri: redirect,
      state: 'deleted-account-state',
      code_challenge: 'E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM',
      code_challenge_method: 'S256',
    }));
    await runFillLoginFormFlow(page, user);
    await page.getByRole('button', { name: /^(log in|увійти)$/i }).click();
    await page.waitForURL(url => url.pathname === '/oauth2/consent', { timeout: 15000 });

    const deleted = await request.delete(`/api/users/${user.id}`, { headers: { Authorization: `Bearer ${adminKey}` } });
    expect(deleted.status()).toBe(204);

    await page.goto('/');
    await page.getByRole('button', { name: /^(log in|увійти)$/i }).first().click();
    await page.waitForURL(url => url.pathname === '/login', { timeout: 15000 });
    await expect(page.getByLabel(/^(password|пароль)$/i)).toBeVisible();
    await screenshot(page, 'auth-deleted-account-asks-password');
  });

});
