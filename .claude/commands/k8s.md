---
metadata:
  good_for: 'Working with the optional cluster by one name.'
  not_good_for: 'The Compose application; deleting the cluster.'
---

Deploy, inspect, test or stop the local Kubernetes cluster.

Usage: /k8s [deploy|status|test|stop] -- default: `deploy`

Cluster background: `scripts/k8s/README.md`. Run only the action asked for. Never delete the cluster.

## deploy
1. Run `bash scripts/k8s.sh` in the background, output to a log file, watched by Monitor
   (`.claude/rules/scripts.md`).
2. Report success, or show the error lines of the log.

## status
1. `kubectl --context kind-advertisement get pods -A`
2. `kubectl --context kind-advertisement top pods -A`
3. Report which pods are not ready or have restarted, and the memory the application pods use.
   When the cluster does not answer, report whether its node container is running.

## test
Needs a deployed cluster; never deploys by itself.
1. Read `.claude/rules/playwright.md`.
2. Run the command of `scripts/k8s/README.md` "Browser tests against the cluster", wrapped in
   `bash scripts/activity-monitor.sh --`, in the background, watched by Monitor.
3. Report the passed, skipped, flaky and failed counts, and the application errors in the pod logs
   for the time of the run.

## stop
1. Run the command of `scripts/k8s/README.md` "Stopping the cluster".
2. Report that the cluster is stopped and that `/k8s` starts it again.
