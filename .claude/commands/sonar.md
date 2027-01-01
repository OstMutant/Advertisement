---
metadata:
  good_for: 'Quality gate plus a real check for new BUG and CRITICAL issues.'
  not_good_for: 'Informational-only runs unless `--no-gate` is passed.'
---

Run SonarQube static analysis for the marketplace app.

Usage: /sonar [--no-gate] [--pull-latest] [--metrics]
  --metrics  in addition to the always-on bug/issue check (step 5), also persist the
             sonar-analyst agent's full structured report (quality gate + summary metrics) to
             scripts/sonar/report/metrics.md -- only meaningful right after a fresh scan, since
             it reads whatever was just uploaded.

Steps:
1. `rm -rf scripts/sonar/report scripts/logs/sonar && mkdir -p scripts/logs` -- clears the stale
   report/log from a previous invocation before starting, so a check against these paths mid-run
   can never show leftover data from an earlier call; `mkdir -p scripts/logs` guarantees the
   shared parent directory exists (see `scripts/clean.bat`'s own header for why this matters).
2. Run as `.claude/rules/scripts.md`, section "Scripts", says: in the background, watched by Monitor:
   ```
   bash scripts/activity-monitor.sh -- bash scripts/sonar.sh
   ```
3. After analysis completes — call TaskStop on the monitor task if not already stopped (on
   failure, read /tmp/activity-monitor/sonar.sh/raw.log for the real detail behind the ❌).
4. Report results URL: http://localhost:9099/dashboard?id=advertisement
5. Always (regardless of `--metrics`): dispatch `Agent({description: "SonarQube bug check",
   subagent_type: "sonar-analyst", prompt: "are there any new BUG or CRITICAL/BLOCKER-severity
   issues?"})` and report its answer in the summary -- this is the real "is it actually OK" check,
   not just the gate's own pass/fail (a gate can pass while real issues exist, depending on which
   conditions it checks).
6. If `--metrics` was passed: also dispatch `Agent({description: "SonarQube metrics",
   subagent_type: "sonar-analyst", prompt: "quality gate status and summary metrics"})`, then
   write its structured summary to `scripts/sonar/report/metrics.md`. Skip this step entirely if
   `--metrics` wasn't passed -- step 5 above always runs either way.

Note: script uses docker cp internally — never use docker run -v.
