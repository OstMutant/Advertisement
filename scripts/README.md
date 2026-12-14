# Scripts

Developer helper scripts for building, deploying, and maintaining the project.

All scripts resolve the project root automatically — run them from any directory.

**Self-healing rule:** every script auto-starts or auto-pulls whatever it needs.
If a container is stopped, it starts it. If an image is missing, it pulls it. If nothing exists, it bootstraps from scratch.

---

## Entry points

Each entry point's own real logic lives where noted below — see that file's own header for what
it does, its flags, and its exact behavior; not restated here.

| Entry point | Real logic lives in |
|---|---|
| [`activity-monitor.sh`](activity-monitor.sh) | [`scripts/activity-monitor/run.sh`](activity-monitor/run.sh) — wraps any other script's run and renders its live step tree |
| [`opencode.bat`](opencode.bat) | self-contained (no delegation, no WSL) — starts or reuses the opencode dev container |
| [`deploy-and-run.sh`](deploy-and-run.sh) / [`.bat`](deploy-and-run.bat) | [`scripts/deploy-and-run/run.sh`](deploy-and-run/run.sh) |
| [`run-local.bat`](run-local.bat) | self-contained (no delegation) |
| [`k8s.sh`](k8s.sh) | [`scripts/k8s/run.sh`](k8s/run.sh) — see [`scripts/k8s/README.md`](k8s/README.md) for the full flow |
| [`playwright.sh`](playwright.sh) / [`.bat`](playwright.bat) | [`playwright/run.sh`](../playwright/run.sh) |
| [`build-and-test.sh`](build-and-test.sh) / [`.bat`](build-and-test.bat) | [`scripts/build-and-test/run.sh`](build-and-test/run.sh) — see [`scripts/build-and-test/README.md`](build-and-test/README.md) for the full flow |
| [`integration-tests/run.sh`](../integration-tests/run.sh) | self-contained — a direct alternative to `build-and-test.sh`, needs a local Java install |
| [`sonar.sh`](sonar.sh) / [`.bat`](sonar.bat) | [`scripts/sonar/run.sh`](sonar/run.sh) |
| [`reset.sh`](reset.sh) / [`.bat`](reset.bat) | [`scripts/deploy-and-run/reset.sh`](deploy-and-run/reset.sh) — a faster, narrower alternative to `deploy-and-run.sh --reset`: only recreates the empty schema (seconds, containers/volumes stay intact, the app applies every changelog again at its next start) vs. `--reset`'s full container+volume wipe and rebuild (~7-10 min) |
| [`docker-clean.sh`](docker-clean.sh) / [`.bat`](docker-clean.bat) | self-contained, the `.bat` runs it through WSL — the union of the narrower resets above, for a clean host before a full run |
| [`clean.bat`](clean.bat) | self-contained (no delegation) |
| [`pull-logs.bat`](pull-logs.bat) | self-contained (no delegation) |
| [`collect-code.bat`](collect-code.bat) | self-contained (no delegation) |
| [`claude.bat`](claude.bat) | self-contained (no delegation) |
| [`run-all-tests.sh`](run-all-tests.sh) / [`.bat`](run-all-tests.bat) | [`scripts/run-all-tests/run.sh`](run-all-tests/run.sh) — see `.claude/nav/adr-index.md` for the unit/integration pairing's own history |
| [`ci.sh`](ci.sh) / [`.bat`](ci.bat) | [`scripts/ci/run.sh`](ci/run.sh) — see [`scripts/ci/README.md`](ci/README.md) and [`scripts/ci/DECISIONS.md`](ci/DECISIONS.md) |

---

## Folder structure

```
scripts/
  deploy-and-run/  -- deploy pipeline logic, Docker Compose files for local infrastructure,
                       database reset script
  activity-monitor/ -- wrapper that renders a live step tree for another script's run
  build-and-test/  -- Docker build environment used by build-and-test.sh
  sonar/           -- SonarQube configuration and scanner
  ci/              -- isolated local CI runner
  k8s/             -- optional local Kubernetes deployment
  run-all-tests/   -- run.sh for run-all-tests.sh
  utils/           -- shared library scripts sourced by multiple script-groups
```
