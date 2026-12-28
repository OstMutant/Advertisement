/* ── Header ──────────────────────────────────────────────────────────────────
 * Description: Access checks for the management endpoints -- an anonymous caller gets no metrics,
 *   environment or Prometheus data; where the endpoints are served on the application port, health
 *   shows only its status to an anonymous caller, and the administrator reads metrics and health
 *   details. Behind the cluster's ingress, where a separate management port serves them, the second test is
 *   skipped.
 * Usage: run via the Playwright test runner -- `bash playwright/run.sh 12-actuator --ux` (runs
 *   alone or with any other spec), or as part of the full e2e suite
 *   (`bash playwright/run.sh e2e --ux`).
 * Uses: @playwright/test.
 * Env: None.
 * Input: ./_fixtures (test, expect, adminAccount, pageAs), ./_helpers (isBehindIngress).
 * Outputs: Playwright HTML report entries (one per test). Creates one administrator account per
 *   worker when the second test runs.
 * Returns: exit code from the Playwright test runner -- 0 when every test in this file passes,
 *   non-zero otherwise.
 * ──────────────────────────────────────────────────────────────────────────── */
const { test, expect } = require('./_fixtures');
const { isBehindIngress } = require('./_helpers');

test.describe('Monitoring pages', () => {

  test('visitor opens the monitoring pages — no metrics, no environment, no Prometheus data', async ({ request }) => {
    for (const path of ['/actuator/metrics', '/actuator/env', '/actuator/prometheus']) {
      const body = await (await request.get(path)).text();
      expect(body, path).not.toMatch(/"names"|propertySources|^jvm_/m);
    }
  });

  test('administrator opens the monitoring pages — only the public status without signing in, metrics and health details after signing in', async ({ request, adminAccount, pageAs }) => {
    await test.step('Read the health pages without signing in — the status is UP without details, readiness answers ok and metrics are refused', async () => {
      const health = await request.get('/actuator/health');
      test.skip(isBehindIngress(await request.get('/')), 'behind the ingress the management endpoints are served on a separate port');
      expect(health.headers()['content-type']).toContain('json');

      expect(await health.json()).toMatchObject({ status: 'UP' });
      expect((await health.json()).components).toBeUndefined();
      expect((await request.get('/actuator/health/readiness')).ok()).toBeTruthy();
      expect([401, 403]).toContain((await request.get('/actuator/metrics')).status());
    });

    await test.step('Read the metrics and the health details as administrator — the metrics list the request and memory counters and the database is UP', async () => {
      const page = await pageAs(adminAccount);
      const metrics = await page.request.get('/actuator/metrics');
      expect(metrics.status()).toBe(200);
      expect((await metrics.json()).names).toEqual(expect.arrayContaining(['http.server.requests', 'jvm.memory.used']));
      const details = await (await page.request.get('/actuator/health')).json();
      expect(details.components.db.status).toBe('UP');
    });
  });
});
