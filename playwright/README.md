# Playwright UI Tests

Automated E2E tests using `@playwright/test` (headless Chromium). See
[`playwright.config.js`](playwright.config.js)'s own header for the run-mode configuration and
[`e2e/README.md`](e2e/README.md) for the test suite's own structure.

## Requirements

- Docker Desktop (Windows) or Docker Engine (Linux/WSL2)
- App image already built and `marketplace-app` container created
  (`bash` [`scripts/deploy-and-run.sh`](../scripts/deploy-and-run.sh) once)
- DB + SeaweedFS containers running (started automatically by `deploy-and-run.sh`)

The `marketplace-app` container is started automatically if stopped. The database is not reset
by default; `--reset-db-schema` recreates its schema before the run (see
[`run.sh`](run.sh)'s own header).

## Running

```bash
bash playwright/run.sh                                 # all e2e tests
bash playwright/run.sh e2e                              # e2e suite, skips the --full blocks
bash playwright/run.sh e2e --full                       # e2e suite including spec 06 seed (~2 min extra)
bash playwright/run.sh --ux                              # all tests with screenshots
bash playwright/run.sh e2e --full --ux                   # full e2e suite with screenshots
bash playwright/run.sh 01-marketplace-empty-flow --ux    # single spec file, with screenshots
bash playwright/run.sh 04-provider-profile-flow 10-rest-api-flow --ux  # several specs in one run
bash playwright/run.sh e2e --full --reset-db-schema --ux  # start from an empty database
bash playwright/run.sh e2e --grep "adminEn signs up"     # run only tests matching name
```

After run:
- HTML report (with screenshots on failure): `playwright/pw-report/index.html`
- Scenarios page: [`playwright/pw-report/scenarios.html`](pw-report/scenarios.html) — the run as steps with pictures, with links to the native report
- Attached screenshots (`--ux` only) are embedded in the HTML report — use the `/screenshots` skill to extract named ones

See [`run.sh`](run.sh)'s own header for what it does automatically (app readiness,
`pw-runner` container reuse).

## Screenshot of any page

```bash
bash playwright/run.sh --shot http://localhost:8082/ --shot-name dagu-home
bash playwright/run.sh --shot http://localhost:8082/dags/ci --shot-name dagu-start --shot-click Start
```

Saves a full-page PNG to `scripts/logs/playwright/shots/<name>.png` for a page outside the test
suite, for example the Dagu web UI; `--shot-click` presses the first button with that visible name
first, to capture the dialog it opens. It needs neither the application nor the database. See
[`run.sh`](run.sh)'s own header and [`shot.js`](shot.js)'s own header for the details.

## Linting

```bash
bash playwright/run.sh --lint
```

See [`run.sh`](run.sh)'s own header for what this mode does, and
[`eslint.config.js`](eslint.config.js)'s own header for which rules it enforces. `package.json`
declares the `eslint`, `eslint-plugin-playwright`, `@eslint/js` and `globals` devDependencies this mode
installs inside `pw-runner` (the last two serve the architecture-map page lint) — it has no header of its own since JSON has no comment syntax.

## Test accounts

Apart from the administrator, tests do not rely on pre-seeded accounts — spec `02-marketplace-authentication-flow` signs up all
accounts used by later specs via the normal sign-up flow (see
[`e2e/_helpers.js`](e2e/_helpers.js)'s own header for the account list). The administrator is not signed up: the application creates it at its first start and the setup project logs it in; the moderator account and any further administrator start as `USER` and are promoted in spec 03.

---

## Scenarios (`e2e/`)

All spec files live in [`e2e/`](e2e/) as `01`–`11-*.spec.js`, run in order against a single
shared browser page per spec file (`test.describe.configure({ mode: 'serial' })`). Shared
helpers live in [`e2e/_helpers.js`](e2e/_helpers.js) and `e2e/_flows/*.flow.js`. Each spec file's
own header states what it covers — see [`e2e/README.md`](e2e/README.md) for the suite's
test-naming convention.

## Adding a new scenario

1. Create `playwright/e2e/my-scenario.spec.js`
2. `const { test, expect, screenshot, TEST_USERS } = require('./_helpers');`
3. Extract flow helpers to `e2e/_flows/*.flow.js` only if shared by 2+ spec files — otherwise
   keep helpers local to the spec file
4. Run with `bash playwright/run.sh my-scenario --ux`
5. Follow the test naming pattern documented in `e2e/README.md`
