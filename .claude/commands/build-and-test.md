---
metadata:
  good_for: 'Building without a local Java install; refreshing the shared jar.'
  not_good_for: 'Deploying or restarting anything that is running.'
---

Builds the whole reactor inside the shared build-and-test container (works even without a local Java install) — refreshes marketplace-app.jar in the shared maven-cache volume. Optionally runs unit/integration tests too (see scripts/build-and-test/build-and-test.properties for defaults, or pass --unit/--no-unit/--integration/--no-integration). Pass --archunit-metrics to also export marketplace-app's ArchUnit module-coupling metrics (architecture-map.html --with-archunit data) — off by default, several minutes even on a warm build, run this occasionally, not on every call.

Steps:
1. `rm -rf scripts/build-and-test/reports scripts/logs/build-and-test && mkdir -p scripts/logs` --
   clears stale reports/logs from a previous invocation before starting, so a check against these
   paths mid-run can never show leftover data from an earlier call; `mkdir -p scripts/logs`
   guarantees the shared parent directory exists (a real user's own `.bat` entry point gets this
   from `clean.bat` instead -- see that file's own header -- but a direct `bash` invocation like
   this one doesn't go through it, so this command does it itself).
2. Run as `.claude/rules/scripts.md`, section "Scripts", says: in the background, watched by Monitor:
   ```
   bash scripts/activity-monitor.sh -- bash scripts/build-and-test.sh
   ```
3. After the build completes — call TaskStop on the monitor task if not already stopped.
4. Report success (or failure with the exact error lines — read
   /tmp/activity-monitor/build-and-test.sh/raw.log for the real detail behind any ❌ step).
