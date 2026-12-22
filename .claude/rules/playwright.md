---
paths: ["playwright/**"]
---

## UI Verification with Playwright

After making UI changes, verify them by running the Playwright script inside Docker.

### Prerequisites
- DB and SeaweedFS already running (started separately via scripts/deploy-and-run/docker-compose.db.yml / scripts/deploy-and-run/docker-compose.seaweedfs.yml)
- App running: start it with `bash scripts/deploy-and-run.sh` (backgrounded and monitored as described in `.claude/rules/scripts.md`); the script runs the app with `SPRING_PROFILES_ACTIVE=prod`, which sets `vaadin.productionMode=true`

### Scripts location
All scenarios live in `/app/playwright/`. Run via `run.sh`:
```bash
bash /app/playwright/run.sh --ux             # all tests (always pass --ux)
bash /app/playwright/run.sh e2e --ux         # e2e suite, skips the --full blocks (spec 06 seeding, boundary tests)
bash /app/playwright/run.sh e2e --full --ux  # e2e suite including spec 06 (seeds 60 users + 60 ads)
bash /app/playwright/run.sh 01-marketplace-empty-flow --ux  # single spec file, with screenshots
bash /app/playwright/run.sh 04-provider-profile-flow 10-rest-api-flow --ux  # several specs in one run
bash /app/playwright/run.sh 05-marketplace-advertisement-flow --workers 4 --repeat-each 2 --ux  # one spec, 4 workers, every test twice
bash /app/playwright/run.sh e2e --full --reset-db-schema --ux  # start from an empty database
```

**`--full` flag:** spec `06-seed-filter-sort-pagination` is skipped by default (it takes ~2 min to seed 120 entities — `SEED_COUNT = 60`). Pass `--full` to include it. Spec 07 (delete flow) works correctly in both modes — it creates its own ad to delete.

**IMPORTANT:** Volume mounts don't work from inside the claude container (Docker socket path issue).
`run.sh` uses `docker cp` internally — always use `run.sh`, never raw `docker run -v`.

**Every spec runs alone, and the whole suite runs in parallel.** Each test creates the data it needs with unique names (`unique(...)`, `createUser(...)`, REST seeding through `_flows/seed.flow.js`) and checks only its own data, so a single spec, a single test (`--grep`) and the parallel full suite all work against any database state. The `setup` project logs in the administrator the application created at its start and checks its privileged settings. The worker count is `PW_WORKERS` in the repo-root `.env` (a run with `--workers` overrides it); more than 2 workers did not shorten the run on a 4-core machine. `--repeat-each 2` on one spec proves it does not depend on a clean database.

**A clean database is not required.** Every spec creates its own data, so a spec, a test or the full suite runs against any database state (see above). `playwright/run.sh` resets nothing unless `--reset-db-schema` is passed (see its header). `bash scripts/run-all-tests.sh` still clears data before each run (`--reset-only-db` by default, `--reset` when passed), so full verification runs start from the same state; run `bash scripts/deploy-and-run.sh --reset-only-db` first when comparing timings or when a failure might depend on leftover rows.

### Workflow for UI changes
1. Make code changes
2. Rebuild and start the app: `bash scripts/deploy-and-run.sh`
3. Wait for start: run `docker logs -f marketplace-app` with `run_in_background: true`, then use Monitor tool — it streams stdout and notifies when `"Started Application"` appears
4. Run relevant scenario: `bash /app/playwright/run.sh <scenario> --ux`
5. Screenshots (from `--ux`) are embedded in the HTML report (`/app/playwright/pw-report/index.html`) — there is no standalone `/app/playwright/screenshots/` directory; use the `/screenshots` skill to extract and read them by name; the run as steps with pictures is `/app/playwright/pw-report/scenarios.html`

### Vaadin-specific notes
- Locators, in this order: role and accessible name, then label and visible text (`getByRole`, `getByLabel`, `getByText`), then `getByTestId`, raw CSS last and only where an id adds nothing. A missing or misleading role or accessible name is fixed in the application, never hidden behind a test id. A test id goes on a structural, non-interactive element with no role (container, feed row, gallery item) and on a form field whose control sits behind a Shadow DOM: `getByTestId('<kebab-i18n-key>')` for `Ui*` fields, `<area>-<element>` in kebab case for every other id, set only through `Component.setTestId`. Chaining or `filter` is tried before a new id. Vaadin uses Shadow DOM, which these locators pierce; fill through the inner textbox: `getByRole('textbox')` inside the field's test id (`getByPlaceholder(...)` on a Vaadin field also matches the host, so narrow it with `getByRole('textbox').and(getByPlaceholder(...))`); a password input has no role, so it is found by its label with `getByLabel`. The lint run counts what is left raw and fails when `PW_LINT_MAX_WARNINGS` in the repo-root `.env` is exceeded.
- Every overlay carries a test id ending in `-overlay` on its container and is a `dialog` named by its current-page title; scope selectors inside it through the overlay helpers to avoid hitting main page buttons
- Playwright version must match image: `playwright@<PLAYWRIGHT_VERSION>` + `mcr.microsoft.com/playwright:v<PLAYWRIGHT_VERSION>-jammy` (the version pinned in `playwright/run.sh`)
- `IFrame.setSrc()` / `.setProperty()` are silently ignored post-render — use `Page.executeJs()` + `setAttribute()` instead
- Never use `page.waitForTimeout()` to wait for animations or dialog rendering — fixed timeouts are fragile and slow. Wait on the relevant Vaadin state attribute instead (e.g. a visible button inside the dialog, found by role and title, for confirm dialogs; the screenshot helper disables animations).
- When asserting timeline/activity rows, verify actual displayed content (actor name, entity title, diff text) — CSS class presence alone is not enough to confirm the *right* data rendered.

### Helper organization rules

- `e2e/_fixtures.js` — the Playwright fixtures every spec imports `test`/`expect` from (`unique`, `createUser`, `adminKey`, per-worker accounts, `pageAs`); `e2e/global.setup.js` — the setup project's test.
- `e2e/_helpers.js` — only truly shared utilities used across **multiple** files: `TEST_USERS` (only `adminEn`), media constants, overlay/notification helpers, `screenshot`, `writeAvatarPng` (a small seeded PNG written locally, so no test needs an outside service). Do NOT add anything that is only used in one spec or one flow file.
- `e2e/_flows/*.flow.js` — flow-specific helpers live in the same file where they are used. Extract to a shared flow file only when two or more flow files need the same helper.
- Spec-specific helpers (navigation, tab switching, etc.) that are only used in one spec file belong as local functions at the top of that spec file.
- A test that deletes or demotes an administrator does so only to an administrator it created itself, never to the seeded `admin.en`.

### Test naming pattern

```
{who} {does what} — {check 1}, {check 2}, {check 3}
```

Example: `moderator edits an English advertisement — discard, two saves with activity diff, add and replace media, timeline check`

Rules:
- The first part names the actor in plain words ("English user", "Ukrainian user", "administrator", "moderator", "a user with the longest values"), never a fixture or account code such as `userEn` or `adminEn`
- After the dash: list each major verified behaviour explicitly
- Use concrete operation words: "discard", "save with activity diff", "add and replace media", "timeline check", "restore", "pagination"
- Avoid vague labels like "badge check", "flow" as the only descriptor
- Version numbers (v5/v6) → plain words ("two saves", "three edits")
- Include "timeline check" when timeline is verified, "activity diff" when diff content is asserted

### Step naming pattern

```
{what is done} — {what must be seen}
```

Example: `Look at the card — there are no category or city labels and the rest is in order`

Rules:
- One plain sentence for a reader who does not know the code: no class, helper or function names, no `regression guard`, `fixture`, `og:type`
- Name the actor when the step changes who acts ("Open the site as an administrator")
- Unique inside its test; one step covers one purpose of the scenario, and a long edit is split where the screen changes in a way a reader would want to see
- A step with a visible change has its own picture; an unchanged screen gets no second one
- A notification is asserted and shown on one picture, then closed, so it does not stay under the next pictures

### Extend an existing test before adding a new one

When a new check belongs to a flow an existing test already sets up (same actor, same entity,
same overlay already open), add a `test.step(...)` to that test instead of writing a new
top-level `test(...)`. Only add a new `test(...)` when the scenario needs its own independent
setup that doesn't fit inside an existing test's flow. Extending means less duplicated
create/login/logout boilerplate and keeps related assertions next to the state they depend on.
Update the test's name (per "Test naming pattern" above) to list the newly added verification.

### Adding new scenarios
1. Create `/app/playwright/e2e/my-scenario.spec.js`
2. `const { test, expect } = require('./_fixtures'); const { screenshot } = require('./_helpers');` — create the data the test needs with the fixtures
3. Run with `bash /app/playwright/run.sh my-scenario`
