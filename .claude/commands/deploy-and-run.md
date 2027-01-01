---
metadata:
  good_for: 'Seeing a change live in a production-representative build.'
  not_good_for: 'Quick iteration: every run rebuilds the jar.'
---

Build the application and start it in a fresh container using the project deploy script. By default it reuses scripts/build-and-test.sh's shared maven-cache jar and builds no Docker image (see /build-and-test — no duplicate compile step); --from-scratch builds an image.

Steps:
1. Run as `.claude/rules/scripts.md`, section "Scripts", says: in the background, watched by Monitor:
   ```
   bash scripts/activity-monitor.sh -- bash scripts/deploy-and-run.sh
   ```
   Flags: the header of `scripts/deploy-and-run/run.sh`.
2. After deploy completes — call TaskStop on the monitor task if not already stopped.
3. Report success and confirm the app is ready (on failure, read
   /tmp/activity-monitor/deploy-and-run.sh/raw.log, or `docker logs marketplace-app` for a
   container-associated step, for the real detail behind the ❌).
