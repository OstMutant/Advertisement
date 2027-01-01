# Scripts

Developer helper scripts for building, deploying, and maintaining the project.

All scripts resolve the project root automatically — run them from any directory.

**Self-healing rule:** every script auto-starts or auto-pulls whatever it needs.
If a container is stopped, it starts it. If an image is missing, it pulls it. If nothing exists, it bootstraps from scratch.

---

## Entry points

The table is written from the script headers by
[`generate-entry-point-table.sh`](../.claude/nav/scripts/generate-entry-point-table.sh); do not edit it by hand. Each
script's own header says what it does in full, its flags and its exact behavior.

<!-- entry-points:begin -->
| Entry point | What it does | Real logic lives in |
|---|---|---|
| [`activity-monitor.sh`](activity-monitor.sh) | Shows another script's run as a live step checklist | [`scripts/activity-monitor/run.sh`](activity-monitor/run.sh) · [README](activity-monitor/README.md) |
| [`build-and-test.sh`](build-and-test.sh) / [`.bat`](build-and-test.bat) | Builds the project and runs its unit and integration tests, no local Java needed | [`scripts/build-and-test/run.sh`](build-and-test/run.sh) · [README](build-and-test/README.md) |
| [`ci.sh`](ci.sh) / [`.bat`](ci.bat) | Runs the full local CI | [`scripts/ci/run.sh`](ci/run.sh) · [README](ci/README.md) · [DECISIONS](ci/DECISIONS.md) |
| [`claude.bat`](claude.bat) | Starts the Claude Code development container | the script itself |
| [`clean.bat`](clean.bat) | Removes build and test artifacts | the script itself |
| [`collect-code.bat`](collect-code.bat) | Collects the source files into one text file | the script itself |
| [`deploy-and-run.sh`](deploy-and-run.sh) / [`.bat`](deploy-and-run.bat) | Builds the application and restarts it locally with its database and file storage | [`scripts/deploy-and-run/run.sh`](deploy-and-run/run.sh) · [README](deploy-and-run/README.md) |
| [`docker-clean.sh`](docker-clean.sh) / [`.bat`](docker-clean.bat) | Removes the project's containers and, on request, its volumes and caches | the script itself |
| [`k8s.sh`](k8s.sh) | Deploys the application into a local Kubernetes cluster and checks it | [`scripts/k8s/run.sh`](k8s/run.sh) · [README](k8s/README.md) |
| [`opencode.bat`](opencode.bat) | Starts the opencode development container | the script itself |
| [`playwright.sh`](playwright.sh) / [`.bat`](playwright.bat) | Runs the Playwright browser tests | [`playwright/run.sh`](../playwright/run.sh) · [README](../playwright/README.md) · [DECISIONS](../playwright/DECISIONS.md) |
| [`pull-logs.bat`](pull-logs.bat) | Copies the latest logs and reports out of the containers | the script itself |
| [`reset.sh`](reset.sh) / [`.bat`](reset.bat) | Empties the database by recreating the application's public schema | [`scripts/deploy-and-run/reset.sh`](deploy-and-run/reset.sh) · [README](deploy-and-run/README.md) |
| [`run-all-tests.sh`](run-all-tests.sh) / [`.bat`](run-all-tests.bat) | Deploys the application and runs the unit, integration and browser tests | [`scripts/run-all-tests/run.sh`](run-all-tests/run.sh) · [README](run-all-tests/README.md) |
| [`run-local.bat`](run-local.bat) | Runs the application with Maven on this machine, without a Docker image | the script itself |
| [`sonar.sh`](sonar.sh) / [`.bat`](sonar.bat) | Runs the SonarQube code analysis | [`scripts/sonar/run.sh`](sonar/run.sh) · [README](sonar/README.md) · [DECISIONS](sonar/DECISIONS.md) |
<!-- entry-points:end -->

[`integration-tests/run.sh`](../integration-tests/run.sh) is a direct alternative to [`build-and-test.sh`](build-and-test.sh) that needs a
local Java install.
