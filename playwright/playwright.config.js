/* ── Header ──────────────────────────────────────────────────────────────────
 * Description: Playwright test-runner config -- a "setup" project (logs in the administrator the
 *   application creates at its start, never retried), then the "e2e" project (every spec isolated and fully parallel, one retry).
 *   60s per-test timeout, screenshot-on-failure, trace-on-failure, HTML report and the scenarios page of
 *   scenario-reporter.js. Copied alongside the spec files and that reporter into pw-runner by run.sh, read from there, not from this repo checkout directly.
 * Usage: npx playwright test --config playwright.config.js (always via run.sh, never invoked
 *   directly).
 * Uses: @playwright/test, ./scenario-reporter.js.
 * Env: APP_URL (default http://localhost:8081) -- forwarded explicitly by run.sh into the
 *   pw-runner container's own env, not read from this repo checkout's shell.
 *   PW_WORKERS (default 2) -- worker process count, read from the repo-root .env by run.sh.
 * Input: None.
 * Outputs: HTML report written to /reports/playwright inside the container -- the shared
 *   test-reports named Docker volume mounted into pw-runner, never a WSL/Windows-drive path (see
 *   .claude/nav/adr-index.md); run.sh copies it out to playwright/pw-report/ via `docker cp`.
 *   scenarios.html (see scenario-reporter.js) is written into the same folder.
 * Returns: N/A -- this file has no exit code of its own, Playwright's own test run does.
 * ──────────────────────────────────────────────────────────────────────────── */
const { defineConfig } = require('@playwright/test');

module.exports = defineConfig({
  // Spec files are copied alongside this config into /tmp inside pw-runner.
  testDir: '.',

  // More than 2 workers did not shorten the run on a 4-core machine; PW_WORKERS in the repo-root .env changes it.
  workers: Number(process.env.PW_WORKERS) || 2,

  retries: 1,
  // A test that passes only on the retry fails the run; the retry only tells a flaky test from a failing one.
  failOnFlakyTests: true,

  // Vaadin hydration can be slow — give each action 10 s, each test 60 s.
  use: {
    // Override via APP_URL in CI / docker-compose env.
    baseURL: process.env.APP_URL || 'http://localhost:8081',
    viewport: { width: 1280, height: 900 },
    actionTimeout: 10_000,
    screenshot: 'only-on-failure',
    trace: 'retain-on-failure',
    // The service worker of the PWA precaches on the first visit and its requests can replace a fresh sign-in session cookie.
    serviceWorkers: 'block',
  },

  timeout: 60_000,

  projects: [
    // A failing first start of the application has to show, so the setup is not retried.
    { name: 'setup', testMatch: /global\.setup\.js/, retries: 0 },
    {
      name: 'e2e',
      testMatch: '**/*.spec.js',
      dependencies: ['setup'],
      fullyParallel: true,
    },
  ],

  reporter: [
    ['list'],
    // HTML report goes to the test-reports volume; playwright/run.sh copies it into playwright/pw-report/.
    ['html', { outputFolder: '/reports/playwright', open: 'never' }],
    // After html, which clears the folder before it writes.
    ['./scenario-reporter.js'],
  ],

  // webServer intentionally absent — app already running via docker-compose.
});
