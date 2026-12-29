---
metadata:
  good_for: 'Visual and behavioral checks of UI-visible changes, with `--ux` always added.'
  not_good_for: 'Running without the app; it deploys first when the app is down.'
---

Run Playwright UI tests for the marketplace app.

Usage: /playwright [scenario ...] [--full]
Examples: /playwright   /playwright 12-actuator   /playwright 06-seed-filter-sort-pagination --full

Flags:
- --full  — include spec 06 seed data (skipped by default, takes ~2 min extra)
- --ux is always appended automatically

Steps:
1. Check app is running: `docker ps --filter name=marketplace-app --format '{{.Names}}'`
   - If not running (stopped or missing entirely), run `/deploy-and-run` first, then continue with
     the rest of these steps once it succeeds.
2. `rm -rf playwright/pw-report scripts/logs/playwright && mkdir -p scripts/logs` -- clears the
   stale report/log from a previous invocation before starting, so a check against these paths
   mid-run can never show leftover data from an earlier call; `mkdir -p scripts/logs` guarantees
   the shared parent directory exists (see `scripts/clean.bat`'s own header for why this matters).
3. Run as `.claude/rules/scripts.md`, section "Scripts", says: in the background, watched by Monitor:
   ```
   bash scripts/activity-monitor.sh -- bash scripts/playwright.sh $ARGUMENTS --ux
   ```
4. After tests complete — call TaskStop on the monitor task if not already stopped.
5. Report pass/fail counts and any failures with error details (read
   /tmp/activity-monitor/playwright.sh/raw.log for the real detail behind any ❌ step).
