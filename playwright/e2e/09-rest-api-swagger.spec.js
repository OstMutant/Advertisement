/* ── Header ──────────────────────────────────────────────────────────────────
 * Description: Smoke checks for the external REST API's own infrastructure -- the session cookie
 *   behind an HTTPS proxy (skipped behind the cluster's ingress), the health endpoint, the sign-in server's OIDC metadata, and the OpenAPI/Swagger surface (springdoc). The Swagger checks confirm the
 *   generated spec actually describes this API's real dual-auth model (bearer key + HTTP basic,
 *   both declared in OpenApiConfig) rather than just that springdoc itself boots, and that
 *   Swagger UI is reachable past the security filter chain. A list request with a wrong filter is
 *   answered with the error under the field name. No browser needed for any check --
 *   all are plain HTTP requests.
 * Usage: run via the Playwright test runner -- `bash playwright/run.sh 09-rest-api-swagger
 *   --ux` (runs alone or with any other spec), or as part of the full e2e suite
 *   (`bash playwright/run.sh e2e --ux`).
 * Uses: @playwright/test.
 * Env: None.
 * Input: ./_helpers (test, expect, isBehindIngress).
 * Outputs: Playwright HTML report entries (one per test). No persistent data is created or
 *   modified in the app.
 * Returns: exit code from the Playwright test runner -- 0 when every test in this file passes,
 *   non-zero otherwise.
 * ──────────────────────────────────────────────────────────────────────────── */
const { test, expect, isBehindIngress } = require('./_helpers');

test.describe('REST API infrastructure', () => {

  test('session cookie behind an HTTPS proxy — Secure for a forwarded https request, not for plain http', async ({ playwright, baseURL }) => {
    const sessionCookie = async headers => {
      const context = await playwright.request.newContext({ baseURL, extraHTTPHeaders: headers });
      const response = await context.get('/');
      const cookie = response.headersArray()
        .find(header => header.name.toLowerCase() === 'set-cookie' && header.value.startsWith('JSESSIONID='));
      const behindIngress = isBehindIngress(response);
      await context.dispose();
      return { value: cookie?.value ?? '', behindIngress };
    };
    const forwarded = await sessionCookie({ 'X-Forwarded-Proto': 'https' });
    test.skip(forwarded.behindIngress, 'an ingress replaces the forwarded headers of a client');

    expect(forwarded.value).toMatch(/;\s*Secure/i);
    const plain = (await sessionCookie({})).value;
    expect(plain).toContain('JSESSIONID=');
    expect(plain).not.toMatch(/;\s*Secure/i);
  });

  test('health endpoint is reachable', async ({ request }) => {
    const response = await request.get('/health');
    expect(response.ok()).toBeTruthy();
    expect(await response.text()).toBe('ok');
  });

  test('a list request with a wrong filter is answered with the error under the field name', async ({ request }) => {
    const response = await request.get('/api/advertisements', { params: { title: 'a'.repeat(256) } });
    expect(response.status()).toBe(400);
    expect((await response.json()).fieldErrors.title).toBe('Name must not exceed 255 characters');
  });

  test('OpenAPI spec describes both real auth schemes — bearerKey and basicAuth', async ({ request }) => {
    const response = await request.get('/v3/api-docs');
    expect(response.ok()).toBeTruthy();

    const spec = await response.json();
    const schemes = spec.components?.securitySchemes ?? {};

    expect(schemes.bearerKey).toMatchObject({ type: 'http', scheme: 'bearer' });
    expect(schemes.basicAuth).toMatchObject({ type: 'http', scheme: 'basic' });
  });

  test('sign-in server publishes its OIDC metadata — the public issuer and the logout endpoint under it', async ({ request, baseURL }) => {
    const issuer = new URL(baseURL).origin;
    const response = await request.get('/.well-known/openid-configuration');
    expect(response.ok()).toBeTruthy();

    const metadata = await response.json();
    expect(metadata.issuer).toBe(issuer);
    expect(metadata.end_session_endpoint).toBe(`${issuer}/connect/logout`);
  });

  test('Swagger UI is reachable', async ({ request }) => {
    const response = await request.get('/swagger-ui/index.html');
    expect(response.ok()).toBeTruthy();
  });
});
