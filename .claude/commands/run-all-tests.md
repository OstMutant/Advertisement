---
metadata:
  good_for: 'The standard local loop against freshly deployed, clean data.'
  not_good_for: 'Progress detail: the tree shows one step, not sub-suite progress.'
---

Run all three test suites for daily iteration: unit-tests, integration-tests, and Playwright.

Usage: /run-all-tests [--unit-test <arg>] [--integration-test <arg>] [--sandbox] [--archunit-metrics] [--reset] [--playwright "..."]
Examples:
  /run-all-tests
  /run-all-tests --unit-test AccessEvaluatorTest --integration-test smoke --sandbox --playwright "01-marketplace-empty-flow --ux"
  /run-all-tests --archunit-metrics
  /run-all-tests --reset

Runs scripts/build-and-test.sh --unit --integration (installs the whole reactor once, then runs
unit+integration tests in parallel against it -- see .claude/nav/adr-index.md) in
parallel with a deploy-and-run.sh + playwright.sh sequence: deploy-and-run.sh always clears app
data first (--reset-only-db by default -- recreates the empty schema, the app re-applies every changelog; --reset when --reset is passed to
this command -- full DB/SeaweedFS volume wipe, only needed when the schema itself changed), then
playwright.sh runs once that succeeds, so it always tests a freshly-rebuilt marketplace-app
container on cleared data, and full verification runs start from the same state. unit/integration and Playwright
use fully separate databases (dev Postgres on 5432 for Playwright's app container vs. an ephemeral
Testcontainers Postgres for integration tests, different port and DB name) -- no cross-suite data
interference. The Testcontainers workaround of --sandbox is on by default outside GitHub Actions, so
a local run needs no flag.

Steps:
1. Parse $ARGUMENTS: --unit-test/--integration-test take one value each (module/class name),
   --sandbox, --archunit-metrics, and --reset are bare flags, --playwright takes one quoted block
   forwarded verbatim to playwright.sh. If a --playwright block is present and doesn't already
   include --ux, append it (project convention — always run Playwright with --ux).
2. `rm -rf scripts/build-and-test/reports playwright/pw-report playwright/screenshots
   integration-tests/reports scripts/logs/run-all-tests` -- a direct `bash scripts/run-all-tests.sh`
   invocation never goes through `run-all-tests.bat`/`clean.bat` (those are Windows-only entry
   points), so nothing else clears stale reports from a previous invocation before this one starts.
3. Run as `.claude/rules/scripts.md`, section "Scripts", says: in the background, watched by Monitor:
   ```
   bash scripts/activity-monitor.sh -- bash scripts/run-all-tests.sh [grouped args]
   ```
   `run-all-tests.sh` emits one combined `AGENTIC_SUCCESS_BLOCK`/`ERROR_BLOCK` at the very end (its
   build-and-test.sh and playwright.sh branches run to completion first), so the tree shows one step,
   not sub-suite progress; for full progress read /tmp/activity-monitor/run-all-tests.sh/raw.log. A
   direct `bash` invocation copies no logs to a host path, so that file is the only full record on the
   host; the container's own volume
   (`docker exec run-all-tests-reports cat /reports/run-all-tests/...`) has the same data.
4. After completion — call TaskStop on the monitor task if not already stopped.
5. Report the final summary (ALL PASSED / SOME FAILED) plus which suite(s) failed and why, reading
   the actual failing log lines from /tmp/activity-monitor/run-all-tests.sh/raw.log — never just
   "it failed."
