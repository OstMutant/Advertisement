/* ── Header ──────────────────────────────────────────────────────────────────
 * Description: Authentication e2e coverage -- account sign-up through the UI, login and logout,
 *   locale persistence, wrong-password and rate-limit rejections (one limit for the sign-in page and the
 *   API key endpoint), sign-in through the site header with the unsaved-name tab switch check, a foreign continue address kept on the site origin and the sign-in entry opened again while signed in,
 *   the sign-in server's OAuth authorization (refused clients, native clients, deleted accounts) and
 *   API key self-service. Tests are independent and each creates the accounts it uses; the
 *   unknown-client test uses none.
 * Usage: run via the Playwright test runner -- bash playwright/run.sh
 *   02-marketplace-authentication-flow --ux (runs alone or with any other spec), or as part of the
 *   full suite: bash playwright/run.sh e2e --ux.
 * Uses: @playwright/test.
 * Env: None.
 * Input: ./_fixtures (test, expect, createUser, pageAs, unique), ./_helpers (screenshot,
 *   closeNotification, accountOverlay, closeOverlay, cancelButton, isBehindIngress, breadcrumbBack), ./_flows/auth.flow (runFillLoginFormFlow, runSubmitLoginFlow,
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
    // eslint-disable-next-line playwright/missing-playwright-await -- ConsoleMessage.type() is synchronous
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

    await test.step('Sign up a new account — its settings show the default values and one history entry', async () => {
      await runSignUpFlow(page, expect, user, 'USER', async () => {
        await runVerifySettingsAfterSignupFlow(page, expect, { screenshotName: 'signup-en-settings' });
      });
    });
  });

  test('new user signs up in Ukrainian — USER role assigned, settings open, activity created', async ({ page, unique }) => {
    const user = newSignUpAccount(unique, 'Signup Uk');

    await test.step('Switch the site to Ukrainian — the header and tabs are in Ukrainian', async () => {
      await runSwitchToUkrainianFlow(page, expect);
    });

    await test.step('Sign up a new account in Ukrainian — its settings show the default values and one history entry', async () => {
      await runSignUpFlow(page, expect, user, 'USER', async () => {
        await runVerifySettingsAfterSignupFlow(page, expect, { screenshotName: 'signup-uk-settings' });
      }, 'uk');
    });
  });

  // === Section 2: Authentication tests ===

  test('user logs in with the e-mail in capitals — cancel logout keeps session, confirm logout works', async ({ page, createUser }) => {
    const user = await createUser();

    // the address is accepted in any letter case
    await test.step('Log in with the e-mail typed in capital letters — the account is signed in', async () => {
      await runFillLoginFormFlow(page, { ...user, email: user.email.toUpperCase() });
      await runSubmitLoginFlow(page, expect, user);
    });

    await test.step('Start to log out and press Cancel — the user stays signed in', async () => {
      await runCancelLogoutFlow(page, expect);
    });

    await test.step('Log out and confirm — the Log In button is back', async () => {
      await runLogoutFlow(page, expect);
    });
  });

  test('user switches the language — the chosen locale persists across logout and re-login', async ({ page, createUser }) => {
    const user = await createUser();

    await test.step('Log in, switch the site to Ukrainian and log out — the site follows the chosen language', async () => {
      await runLoginFlow(page, expect, user);
      await runSwitchToUkrainianLoggedInFlow(page, expect);
      await runLogoutFlow(page, expect);
    });

    await test.step('Log in again, then switch to English and log out — the site was still in Ukrainian', async () => {
      await runLoginFlow(page, expect, { ...user, locale: 'uk' });
      await runSwitchToEnglishLoggedInFlow(page, expect);
      await runLogoutFlow(page, expect);
    });

    await test.step('Log in once more and log out — the site stayed in English', async () => {
      await runLoginFlow(page, expect, user);
      await runLogoutFlow(page, expect);
    });
  });

  test('user enters a wrong password — the sign-in page shows the invalid-credentials error, user stays logged out', async ({ page, createUser }) => {
    const user = await createUser();

    await test.step('Submit a wrong password — the sign-in page comes back with an error', async () => {
      await failSignIn(page, user.email, 'wrongpassword123');
    });

    await test.step('Read the sign-in page — it says the e-mail or password is invalid and still shows the form', async () => {
      await expect(page.getByRole('alert')).toContainText(INVALID_CREDENTIALS);
      await expect(page.getByLabel(/^(email|електронна пошта)$/i)).toBeVisible();
      await screenshot(page, 'auth-failure-invalid-credentials');
    });

    await test.step('Open the site again — the visitor is still not logged in', async () => {
      await page.goto('/');
      await expect(page.getByRole('button', { name: /log in|увійти/i }).first()).toBeVisible({ timeout: 15000 });
      await expect(page.getByRole('button', { name: SETTINGS_BUTTON })).toBeHidden();
      await screenshot(page, 'auth-failure-still-logged-out');
    });
  });

  test('new user exceeds login attempts — 5 wrong passwords in mixed letter case rejected, 6th blocked with too-many-attempts message, correct password still blocked during lockout', async ({ page, unique }) => {
    const rateLimitUser = newSignUpAccount(unique, 'Rate Limit User');

    await test.step('Sign up a new account and return to the start page — the new account can log in and out', async () => {
      await runSignUpFlow(page, expect, rateLimitUser, 'USER');
      await page.goto('/');
    });

    // wrong attempts with another letter case of the address count against the same limit
    await test.step('Enter a wrong password five times in mixed letter case — each attempt is refused as invalid', async () => {
      for (let attempt = 1; attempt <= 5; attempt++) {
        await failSignIn(page, attempt % 2 === 0 ? rateLimitUser.email.toUpperCase() : rateLimitUser.email, 'wrongpassword123');
        await expect(page.getByRole('alert')).toContainText(INVALID_CREDENTIALS);
      }
      await screenshot(page, 'login-rate-limit-fifth-attempt-refused');
    });

    // 6th attempt — limiter now blocks before checking credentials at all
    await test.step('Try a sixth wrong password — a too-many-attempts message appears', async () => {
      await runFillLoginFormFlow(page, { email: rateLimitUser.email, password: 'wrongpassword123' });
      await page.getByRole('button', { name: SUBMIT_BUTTON }).click();
      await page.waitForURL(url => url.pathname === '/login' && url.search === '?error=too_many', { timeout: 10000 });
      await expect(page.getByRole('alert')).toContainText(TOO_MANY_ATTEMPTS);
      await screenshot(page, 'login-rate-limit-message');
    });

    // Correct password is also blocked while the lockout window is active
    await test.step('Try the correct password during the lockout — it is still blocked', async () => {
      await runFillLoginFormFlow(page, rateLimitUser);
      await page.getByRole('button', { name: SUBMIT_BUTTON }).click();
      await page.waitForURL(url => url.pathname === '/login' && url.search === '?error=too_many', { timeout: 10000 });
      await expect(page.getByRole('alert')).toContainText(TOO_MANY_ATTEMPTS);
      await expect(page.getByRole('button', { name: SETTINGS_BUTTON })).toBeHidden();
    });
  });

  test('attacker spends the password budget on the API key endpoint — 5 wrong passwords over HTTP Basic (one in a header without the space), 6th answered 429, the sign-in page refuses the same address with the correct password', async ({ page, request, createUser }) => {
    const user = await createUser();
    const issueKeyWith = (password, prefix = 'Basic ') => request.post('/api/api-keys', {
      headers: { Authorization: `${prefix}${Buffer.from(`${user.email}:${password}`).toString('base64')}` },
      data: { label: 'shared limit' },
    });

    // the server also reads a header without the space, so that form must count too
    await test.step('Send five wrong passwords to the API key address — each is rejected as not authorized', async () => {
      expect((await issueKeyWith('wrongpassword123', 'BasicX')).status()).toBe(401);
      for (let attempt = 2; attempt <= 5; attempt++) {
        expect((await issueKeyWith('wrongpassword123')).status()).toBe(401);
      }
    });

    await test.step('Send the correct password as the sixth request — the answer is too many requests', async () => {
      expect((await issueKeyWith(user.password)).status()).toBe(429);
    });

    await test.step('Sign in on the sign-in page with the correct password — it is refused as too many attempts', async () => {
      await page.goto('/');
      await runFillLoginFormFlow(page, user);
      await page.getByRole('button', { name: SUBMIT_BUTTON }).click();
      await page.waitForURL(url => url.pathname === '/login' && url.search === '?error=too_many', { timeout: 10000 });
      await expect(page.getByRole('alert')).toContainText(TOO_MANY_ATTEMPTS);
      await screenshot(page, 'login-rate-limit-shared-with-api');
    });
  });

  test('attacker probes a taken e-mail with parallel registrations — 5 answered as already registered, the rest refused with 429', async ({ request, createUser }) => {
    test.skip(isBehindIngress(await request.get('/')), 'an ingress replaces the forwarded headers of a client');
    const user = await createUser();
    // an address of its own, so the failures do not lock out the registrations of other tests
    const octet = limit => Math.floor(Math.random() * limit);
    const address = `198.${18 + octet(2)}.${octet(256)}.${1 + octet(254)}`;

    const answers = await test.step('Register an already taken e-mail eight times at once — every request gets an answer', async () => {
      const answers = await Promise.all(Array.from({ length: 8 }, () => request.post('/api/users', {
        headers: { 'X-Forwarded-For': address },
        data: { name: 'Probe', email: user.email, password: 'password123' },
      })));
      return answers;
    });

    await test.step('Count the answers — five say already registered and three are refused as too many', async () => {
      expect(answers.map(answer => answer.status()).sort()).toEqual([409, 409, 409, 409, 409, 429, 429, 429]);
    });
  });

  test('user signs in through the header button — entry URL carries language and route, round trip back to the original route, signed-in e-mail in the header, account name in the account overlay, a tab switch with unsaved name asks first', async ({ page, createUser, baseURL }) => {
    const user = await createUser();
    const issuer = new URL(baseURL).origin;

    await test.step('Open the start page with an address parameter — the header offers Log In in English', async () => {
      await page.goto('/?probe=1');
      await expect(page.getByRole('button', { name: /log in/i }).first()).toBeVisible({ timeout: 15000 });
      await screenshot(page, 'site-oidc-header-english');
    });

    const hops = recordNavigations(page);

    await test.step('Press Log In — the sign-in page opens and remembers the language and the page to return to', async () => {
      await page.getByRole('button', { name: /log in/i }).first().click();
      await expect(page).toHaveURL(`${issuer}/login`);
      const entry = new URL(hops.find(hop => new URL(hop).pathname === LOGIN_ENTRY));
      expect(entry.searchParams.get('ui_locales')).toMatch(/^en(-[A-Z]{2})?$/);
      expect(entry.searchParams.get('continue')).toBe('/?probe=1');
      await screenshot(page, 'site-oidc-server-login-page');
    });

    await test.step('Sign in — the browser returns to the same address by way of the sign-in server', async () => {
      await runLoginFlow(page, expect, user);
      await expect(page).toHaveURL(`${issuer}/?probe=1`);

      const paths = hops.map(hop => new URL(hop).pathname);
      expect(paths).toEqual(expect.arrayContaining([LOGIN_ENTRY, '/login', '/oauth2/authorize', '/login/oauth2/code/site', '/']));
      expect(hops.filter(hop => new URL(hop).pathname === '/oauth2/authorize').every(hop => hop.startsWith(`${issuer}/`))).toBe(true);
    });

    await test.step('Open the account window on the Name tab — it shows the account name and the header shows the e-mail', async () => {
      await expect(page.getByText(`Signed in as: ${user.email}`)).toBeVisible();
      await page.getByRole('button', { name: SETTINGS_BUTTON }).click();
      await accountOverlay(page).getByRole('tab', { name: 'Name', exact: true }).click();
      await expect(accountOverlay(page).getByText(user.name, { exact: true }).first()).toBeVisible({ timeout: 10000 });
      await screenshot(page, 'site-oidc-account-overlay');
    });

    const unsavedDialog = page.getByRole('dialog', { name: 'Unsaved Changes' });
    const nameField = accountOverlay(page).getByTestId('user-dialog-field-name-label').getByRole('textbox');

    await test.step('Press Edit — the name field opens and allows 100 characters at most', async () => {
      await accountOverlay(page).getByRole('button', { name: 'Edit' }).click();
      await expect(nameField).toHaveAttribute('maxlength', '100');
      await screenshot(page, 'site-oidc-name-edit-opened', nameField);
    });

    await test.step('Type only spaces into the name — the app refuses a blank name', async () => {
      await nameField.fill('   ');
      await expect(accountOverlay(page).getByText('Name is required')).toBeVisible();
      await expect(nameField).toBeVisible();
      await screenshot(page, 'site-oidc-blank-name-refused', nameField);
    });

    await test.step('Type a new name, switch tabs and press Keep editing — the app asks first and the typed name stays', async () => {
      await nameField.fill('Unsaved name');
      await accountOverlay(page).getByRole('tab', { name: 'Settings', exact: true }).click();
      await expect(unsavedDialog.getByRole('heading', { name: 'Unsaved Changes' })).toBeVisible();
      await screenshot(page, 'site-oidc-unsaved-changes-dialog');
      await unsavedDialog.getByRole('button', { name: 'Keep editing' }).click();
      await expect(unsavedDialog).toBeHidden();
      await expect(nameField).toHaveValue('Unsaved name');
      await expect(accountOverlay(page).getByRole('tab', { name: 'Name', exact: true })).toHaveAttribute('aria-selected', 'true');
      await screenshot(page, 'site-oidc-unsaved-name-kept', nameField);
    });

    await test.step('Switch tabs again and press Discard — the app asks again, the Settings tab opens and the saved name is unchanged', async () => {
      await accountOverlay(page).getByRole('tab', { name: 'Settings', exact: true }).click();
      await expect(unsavedDialog.getByRole('heading', { name: 'Unsaved Changes' })).toBeVisible();
      await screenshot(page, 'site-oidc-unsaved-changes-dialog-again');
      await unsavedDialog.getByRole('button', { name: 'Discard', exact: true }).click();
      await expect(accountOverlay(page).getByRole('tab', { name: 'Settings', exact: true })).toHaveAttribute('aria-selected', 'true');
      await screenshot(page, 'site-oidc-discarded-settings-tab');

      await accountOverlay(page).getByRole('tab', { name: 'Name', exact: true }).click();
      await expect(accountOverlay(page).getByText(user.name, { exact: true }).first()).toBeVisible();
      await screenshot(page, 'site-oidc-account-name-unchanged-after-discard', accountOverlay(page).getByText(user.name, { exact: true }).first());
    });

    await test.step('Close the account window — the site shows the signed-in e-mail again', async () => {
      await closeOverlay(page);
      await screenshot(page, 'site-oidc-account-window-closed', page.getByText(`Signed in as: ${user.email}`));
    });
  });

  test('visitor with a Ukrainian UI signs in — the sign-in page is Ukrainian, the chosen language stays after the return', async ({ page, createUser, baseURL }) => {
    const user = await createUser();
    const issuer = new URL(baseURL).origin;

    await test.step('Switch the site to Ukrainian — the header is in Ukrainian', async () => {
      await runSwitchToUkrainianFlow(page, expect);
    });

    await test.step('Press Log In — the sign-in page is in Ukrainian', async () => {
      await page.getByRole('button', { name: 'Увійти' }).first().click();
      await expect(page).toHaveURL(`${issuer}/login`);
      await expect(page.getByLabel('Електронна пошта')).toBeVisible();
      await expect(page.getByLabel('Пароль')).toBeVisible();
      await expect(page.getByRole('button', { name: 'Увійти' })).toBeVisible();
      await screenshot(page, 'site-oidc-login-page-ukrainian');
    });

    await test.step('Sign in — the site opens again still in Ukrainian', async () => {
      await runLoginFlow(page, expect, user, 'uk');
    });
  });

  test('user with a saved Ukrainian locale signs in from an English page — the site opens in Ukrainian after the return', async ({ page, createUser }) => {
    const user = await createUser({ locale: 'uk' });

    await test.step('Sign in from a page in English — the signed-in site has Ukrainian tabs', async () => {
      await page.goto('/');
      await runLoginFlow(page, expect, user);
    });

    await test.step('Look at the header — the settings button is in Ukrainian', async () => {
      await expect(page.getByRole('button', { name: /^налаштування$/i })).toBeVisible({ timeout: 15000 });
    });
  });

  test('user signs out — settings button gone, no console error or failed response, next sign-in asks for the password again', async ({ page, createUser, baseURL }) => {
    const user = await createUser();
    const issuer = new URL(baseURL).origin;

    await test.step('Log in — the account is signed in', async () => {
      await runLoginFlow(page, expect, user);
    });

    await test.step('Log out — the settings button is gone and no error or failed request occurs', async () => {
      const problems = recordProblems(page);
      await runLogoutFlow(page, expect);
      await expect(page.getByRole('button', { name: SETTINGS_BUTTON })).toBeHidden();
      expect(problems).toEqual([]);
    });

    await test.step('Press Log In again — the password is asked for again', async () => {
      await page.getByRole('button', { name: /log in|увійти/i }).first().click();
      await expect(page).toHaveURL(`${issuer}/login`);
      await expect(page.getByLabel('Password')).toBeVisible();
      await screenshot(page, 'site-oidc-password-asked-again');
    });
  });

  test('a foreign continue address — the person stays on the site origin after signing in and the entry still redirects to the authorize endpoint', async ({ page, request, createUser, baseURL }) => {
    const user = await createUser();
    const origin = new URL(baseURL).origin;

    await test.step('Call the sign-in entry with a foreign return address — it still redirects to the authorization page', async () => {
      const response = await request.get(`${LOGIN_ENTRY}?ui_locales=uk&continue=https://evil.example/`, { maxRedirects: 0 });
      expect(response.status()).toBe(302);
      expect(response.headers().location).toContain('/oauth2/authorize');
      expect(response.headers().location).toContain('ui_locales=uk');
    });

    const hops = recordNavigations(page);

    await test.step('Open the entry with a foreign return address and sign in — the sign-in succeeds', async () => {
      await page.goto(`${LOGIN_ENTRY}?continue=https://evil.example/`);
      await expect(page).toHaveURL(`${origin}/login`);
      await runLoginFlow(page, expect, user);
    });

    await test.step('Check where the person ended up — on the site itself, never on the foreign one', async () => {
      expect(page.url()).toBe(`${origin}/`);
      expect(hops.filter(hop => new URL(hop).hostname === 'evil.example')).toEqual([]);
    });
  });

  test('signed-in user opens the sign-in entry again — returned to the site signed in with no password prompt while the server session lives', async ({ page, createUser, baseURL }) => {
    const user = await createUser();
    const origin = new URL(baseURL).origin;

    await test.step('Log in — the account is signed in', async () => {
      await runLoginFlow(page, expect, user);
    });

    const hops = recordNavigations(page);

    await test.step('Open the sign-in entry again — the browser comes back to the start page', async () => {
      await page.goto(LOGIN_ENTRY);
      await page.waitForURL(url => url.pathname === '/');
    });

    await test.step('Check the page — the user is still signed in and no password was asked', async () => {
      await expect(page.getByRole('button', { name: SETTINGS_BUTTON })).toBeVisible({ timeout: 15000 });
      expect(hops.map(hop => new URL(hop).pathname)).not.toContain('/login');
      expect(page.url()).toBe(`${origin}/`);
    });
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

    await test.step('Open the API keys tab before any key exists — the list says there is nothing to show', async () => {
      await page.getByRole('button', { name: SETTINGS_BUTTON }).click();
      await expect(page.getByRole('tab', { name: 'API keys' })).toBeVisible();
      await page.getByRole('tab', { name: 'API keys' }).click();
      await expect(page.getByText('No API keys to show.')).toBeVisible();
      await screenshot(page, 'api-keys-empty');
    });

    await test.step('Create two keys through the API — both are listed by name and first characters, never in full', async () => {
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

    await test.step('Press revoke and then Cancel — the key stays in the list', async () => {
      await page.getByRole('button', { name: 'Revoke key ' + labelA }).click();
      await expect(dialog.getByRole('heading', { name: 'Revoke API key?' })).toBeVisible();
      await expect(dialog).toContainText(labelA);
      await screenshot(page, 'api-keys-revoke-dialog');
      await dialog.getByRole('button', { name: 'Cancel' }).click();
      await dialog.waitFor({ state: 'hidden', timeout: 5000 });
      await expect(grid.getByRole('gridcell', { name: labelA, exact: true })).toBeVisible();
      await screenshot(page, 'api-keys-revoke-cancelled');
    });

    await test.step('Revoke the key and confirm — it disappears from the default list', async () => {
      await page.getByRole('button', { name: 'Revoke key ' + labelA }).click();
      await dialog.getByRole('button', { name: 'Revoke key', exact: true }).click();
      await expect(page.getByText('API key revoked')).toBeVisible();
      await expect(grid.getByRole('gridcell', { name: labelA, exact: true })).toHaveCount(0);
      await expect(grid.getByRole('gridcell', { name: labelB, exact: true })).toBeVisible();
      await screenshot(page, 'api-keys-after-revoke-with-notification');
      await closeNotification(page);
    });

    await test.step('Call the API with both keys — the revoked one is rejected and the other still works', async () => {
      const revoked = await request.get('/api/api-keys', { headers: { Authorization: 'Bearer ' + rawA } });
      expect(revoked.status()).toBe(401);
      const active = await request.get('/api/api-keys', { headers: { Authorization: 'Bearer ' + rawB } });
      expect(active.status()).toBe(200);
    });

    await test.step('Tick the box that shows revoked keys — the revoked key is listed with its status', async () => {
      await page.getByRole('checkbox', { name: 'Show revoked keys' }).check();
      await expect(grid.getByRole('gridcell', { name: labelA, exact: true })).toBeVisible();
      await expect(grid.getByRole('gridcell', { name: /^Revoked / })).toBeVisible();
      await screenshot(page, 'api-keys-show-revoked');
    });

    await test.step('Rename your own account — the new name shows in the account window at once', async () => {
      const newName = unique('Renamed');
      await accountOverlay(page).getByRole('tab', { name: 'Name', exact: true }).click();
      await accountOverlay(page).getByRole('button', { name: 'Edit' }).click();
      await runFillUserRoleFlow(page, { name: newName });
      await runSaveUserEditFlow(page, expect, 'self-rename', 'self-rename-saved');

      await openEntityActivity(page);
      await expect(breadcrumbBack(activityOverlay(page)).last()).toContainText(newName);
      await screenshot(page, 'self-rename-history');
      await closeEntityActivity(page);

      await cancelButton(accountOverlay(page)).click();
      await expect(accountOverlay(page).getByRole('heading', { name: newName, exact: true })).toBeVisible();
      await screenshot(page, 'self-rename-overlay-view');

      await closeUserOverlay(page);
      await expect(page.getByText(`Signed in as: ${user.email}`)).toBeVisible();
      await screenshot(page, 'self-rename-account-window-closed');
    });
  });

  test('visitor opens the authorize address of an unknown client — refused before login in English and Ukrainian with status 400, refused heading and alert visible, no Whitelabel page, the language the request asks for wins', async ({ page, browser, baseURL }) => {
    const AUTHORIZE = '/oauth2/authorize?response_type=code&client_id=unknown-client&redirect_uri=http%3A%2F%2Flocalhost%2Fcallback&state=x';

    await test.step('Open the sign-in address of an unknown application — a refusal page explains why in English', async () => {
      const response = await page.goto(AUTHORIZE);
      expect(response.status()).toBe(400);
      await expect(page.getByRole('heading', { name: 'Sign-in refused' })).toBeVisible();
      await expect(page.getByRole('alert')).toContainText('The application sent a sign-in request that cannot be accepted.');
      await expect(page.getByText('Whitelabel')).toHaveCount(0);
      await screenshot(page, 'auth-refused-en');
    });

    await test.step('Open the same address with a Ukrainian browser — the refusal page is in Ukrainian', async () => {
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

    await test.step('Ask for Ukrainian from an English browser — the refusal page is in Ukrainian', async () => {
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

    await test.step('Enter the password on a request that asks for Ukrainian — the consent page is in Ukrainian', async () => {
      await page.goto(`${authorize}&ui_locales=uk`);
      await runFillLoginFormFlow(page, user);
      await page.getByRole('button', { name: /^(log in|увійти)$/i }).click();
      await page.waitForURL(url => url.pathname === '/oauth2/consent', { timeout: 15000 });
      await expect(page.getByRole('heading', { name: 'Надати доступ' })).toBeVisible();
      await screenshot(page, 'auth-consent-uk');
    });

    await test.step('Open the same request without asking for a language — the consent page is in English and asks to act on your own data', async () => {
      await page.goto(authorize);
      await page.waitForURL(url => url.pathname === '/oauth2/consent', { timeout: 15000 });

      await expect(page.getByRole('heading', { name: 'Allow access' })).toBeVisible();
      await expect(page.getByText(clientName, { exact: true })).toBeVisible();
      await expect(page.getByRole('strong').filter({ hasText: 'localhost' })).toBeVisible();
      const ownData = page.getByRole('checkbox', { name: 'Act on your own data: read it and make changes in your name' });
      await expect(ownData).toBeVisible();
      await expect(ownData).toBeChecked();
      await screenshot(page, 'auth-consent-native-client');
    });

    await test.step('Press Allow — the application receives a sign-in code on its own port', async () => {
      const callbackRequest = page.waitForRequest(sent => sent.url().startsWith(redirect), { timeout: 15000 });
      await page.getByRole('button', { name: 'Allow', exact: true }).click();
      const callback = new URL((await callbackRequest).url());
      expect(callback.searchParams.get('code')).toBeTruthy();
      expect(callback.searchParams.get('state')).toBe('native-state');
      expect(callback.port).toBe('53999');
    });
  });

  test('visitor whose account is deleted while signed in at the sign-in server only — Log In on the site asks for the password again', async ({ page, request, createUser, adminKey, unique }) => {
    const redirect = 'http://localhost:53999/callback';

    const { clientId, user } = await test.step('Register a sign-in application and create an account — both are accepted', async () => {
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
      return { clientId, user };
    });

    await test.step('Sign in for that application — the consent page appears', async () => {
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
      await screenshot(page, 'auth-deleted-account-consent');
    });

    await test.step('Delete the account through the API — the deletion is accepted', async () => {
      const deleted = await request.delete(`/api/users/${user.id}`, { headers: { Authorization: `Bearer ${adminKey}` } });
      expect(deleted.status()).toBe(204);
    });

    await test.step('Press Log In on the site — the password is asked for again', async () => {
      await page.goto('/');
      await page.getByRole('button', { name: /^(log in|увійти)$/i }).first().click();
      await page.waitForURL(url => url.pathname === '/login', { timeout: 15000 });
      await expect(page.getByLabel(/^(password|пароль)$/i)).toBeVisible();
      await screenshot(page, 'auth-deleted-account-asks-password');
    });
  });

});
