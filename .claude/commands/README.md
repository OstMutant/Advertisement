# `.claude/commands/`

Slash-command definitions, each invoked directly by name (`/new-task`, `/ci`, ...). Every command
here is independent — no file-to-file call chain between them, so no Flow diagram; each is its own
self-contained entry point, described below and linked to its real file.

Each table has a **Good for** and a **Not so good for** column (comments on where the command helps and where it does not) and a **Uses** column (how many times the command has been run on this project's work; the **Failed** column counts the runs among them that errored, were blocked or gave nothing usable; the counts come from the `### Commands used` of closed tasks, see [`.claude/rules/backlog-tasks.md`](../rules/backlog-tasks.md)). Counting starts at 0. Both tables are written by `bash .claude/nav/scripts/generate-command-tables.sh`, never by hand, except the text cells of commands with no file here.

## Project commands

<!-- project-commands:begin -->
| Command | What it does | Good for | Not so good for | Uses | Failed |
|---|---|---|---|---|---|
| [`/record-decision`](record-decision.md) | Create, change or retire a decision record in the appropriate DECISIONS.md file. | Decisions that are expensive to reverse or constrain later work. | Bug fixes, layout tweaks and self-evident changes; a commit message suffices. | 46 | 0 |
| [`/sync-docs`](sync-docs.md) | Find every document related to a change -- by the changed files and by the names the change touches -- correct it against the code, and report what was checked and what was not. | Keeping documentation in step with a diff; `--full-audit` for periodic drift. | Changing code logic; diff mode misses docs that no change touched. | 38 | 0 |
| [`/review-plan`](review-plan.md) | Run the `plan-approval-reviewer` agent on the plan shown last in the chat and show its findings with the corrected plan. | Findings, the agent's work table with its spot-check and a corrected plan before the plan is approved. | Reviewing code; use `/deep-review`. A run can take tens of minutes even for a small plan. | 32 | 0 |
| [`/deep-review`](deep-review.md) | Run a full code review via the `deep-review-orchestrator` agent -- SOLID, DRY, KISS, YAGNI and project-precedent findings, each re-verified against the real file before reported. | Evidence-verified SOLID/DRY/KISS/YAGNI findings on a chosen scope. | Writing code; it never edits and never verifies findings itself. | 26 | 7 |
| [`/check-architecture-map`](check-architecture-map.md) | Check that the architecture map files on disk still match what the generator produces. | Before saving changes that can touch the map; manual runs only. | Regular generation runs; machine-specific test and run-log sections are ignored. | 20 | 1 |
| [`/ci`](ci.md) | Run the local, isolated, parameterized CI runner (scripts/ci.sh -> scripts/ci/run.sh). | One-shot pass of every CI stage, backgrounded by default. | Quick single-stage checks; `--foreground` blocks until the stage finishes. | 12 | 3 |
| [`/new-task`](new-task.md) | Scaffold a new tracked task in `backlog/tasks/` from the standard template, then rank it in `backlog/BACKLOG.md`'s priority table. | Filing a new request without leaving it unranked. | Re-opening a settled decision; the ADR index is checked first. | 8 | 0 |
| [`/deep-research`](deep-research.md) | Research a task in depth with the `deep-researcher` agent (Opus) -- best practices from the web, the project's own practice, a compared choice, and two plans: one for people and one for AI executors. | Choosing between variants before approving a larger change. | Small or well-understood changes; a plain plan in the main thread is enough. | 4 | 1 |
| [`/screenshots`](screenshots.md) | Find and read named screenshots from the last Playwright test run. | Reading screenshots out of the HTML report's embedded archive. | Unnamed screenshots, or runs without an HTML report to read them from. | 3 | 0 |
| [`/build-and-test`](build-and-test.md) | Builds the whole reactor inside the shared build-and-test container (works even without a local Java install) — refreshes marketplace-app.jar in the shared maven-cache volume. | Building without a local Java install; refreshing the shared jar. | Deploying or restarting anything that is running. | 2 | 0 |
| [`/k8s`](k8s.md) | Deploy, inspect, test or stop the local Kubernetes cluster. | Working with the optional cluster by one name. | The Compose application; deleting the cluster. | 2 | 0 |
| [`/autopilot`](autopilot.md) | Plan once, approve once, then execute the whole task end-to-end without further check-ins — implementation, all relevant tests, docs/ADR, task lifecycle — reporting back only when genuinely done (or genuinely blocked). | An already-scoped, concrete task that only needs building. | Unscoped work; the standing per-step approval returns for the next task. | 1 | 0 |
| [`/activity-monitor`](activity-monitor.md) | Wraps a target script/command and renders a live step checklist (✅/⏳/⬜/⚠️/❌) instead of raw stdout, so watching a long background run costs tokens proportional to real signal, not log volume. | Watching long runs at token cost proportional to real signal. | Pass/fail itself: that is always the wrapped command's exit code, not narration. | 0 | 0 |
| [`/deploy-and-run`](deploy-and-run.md) | Build the application and start it in a fresh container using the project deploy script. | Seeing a change live in a production-representative build. | Quick iteration: every run rebuilds the jar. | 0 | 0 |
| [`/docker-clean`](docker-clean.md) | Remove the project's Docker containers, and only the volumes and caches the user names, without ever touching the working session's own container. | Starting a full run on fresh containers; manual runs only. | Being called by another script or command; it never is. | 0 | 0 |
| [`/new-domain`](new-domain.md) | Creates a complete new UI domain in `marketplace-app` following the established patterns. | Scaffolding the whole View, Overlay, handlers and query set in one pass. | Domains that do not follow the Advertisement and User reference classes, which it copies from. | 0 | 0 |
| [`/playwright`](playwright.md) | Run Playwright UI tests for the marketplace app. | Visual and behavioral checks of UI-visible changes, with `--ux` always added. | Running without the app; it deploys first when the app is down. | 0 | 0 |
| [`/reduce-code`](reduce-code.md) | (In development) Find code and documentation this repository no longer needs to maintain, measure the saving and remove it only in approved batches -- discovery (read-only: a brief built from a fixed template, the deep-review-orchestrator with the code-reduction-reviewer lens, then the deep-researcher on Opus), report, apply `<ID>`, verify. | Measured removal of maintained code, one approved batch at a time. | The latest diff only, or unmeasured design findings; use `simplify` or `/deep-review`. | 0 | 0 |
| [`/run-all-tests`](run-all-tests.md) | Run all three test suites for daily iteration: unit-tests, integration-tests, and Playwright. | The standard local loop against freshly deployed, clean data. | Progress detail: the tree shows one step, not sub-suite progress. | 0 | 0 |
| [`/sonar`](sonar.md) | Run SonarQube static analysis for the marketplace app. | Quality gate plus a real check for new BUG and CRITICAL issues. | Informational-only runs unless `--no-gate` is passed. | 0 | 0 |
| [`/tighten-ai`](tighten-ai.md) | Rewrite AI instructions (commands, rules, skills, agents, CLAUDE.md, or any file or folder of them) to be more concise, precise and strict without losing a requirement -- the goal is written first, the best practices for that kind of structure are researched for that goal, every rewrite comes with a coverage table and a summary of what changed and what benefit it brings against the goal, and is applied file by file only after approval. | Shortening commands, rules, skills and agents with a coverage table. | Code and documentation; use `/reduce-code`. | 0 | 0 |
<!-- project-commands:end -->

## Commands with no file in this folder

These are not files of this folder: Claude Code's own commands, bundled and plugin skills (source: <https://code.claude.com/docs/en/commands>), and commands since removed.

<!-- built-in-commands:begin -->
| Command | What it does | Good for | Not so good for | Uses | Failed |
|---|---|---|---|---|---|
| `/code-review [--fix] [--comment]` | Reviews the current diff for correctness bugs and quality; `--fix` applies findings, `--comment` posts them on a PR. | Fixing the current diff now when bugs and quality are both in scope; it has also caught a security bypass older than the diff. | Someone else's PR (use `review`) or security-only review (use `security-review`). | 22 | 0 |
| `/security-review` | | | | 4 | 0 |
| `/doctor prompt-audit [path]` | Audits the instructions under the path for outdated, dead and conflicting content; reports and proposes a diff, applies nothing. Used by `/tighten-ai` and `/sync-docs --full-audit`. Needs Claude Code v2.1.283 or later. | Rules and `CLAUDE.md` files before and after a rewrite; runs without a dialog: `claude -p "/doctor prompt-audit <path>" --model sonnet --permission-mode dontAsk --output-format json`. One run over the rules folder cost about $1.1. Its claims are checked against the code, since two runs over the same input can report different sets. | Does not shorten text and does not prove behaviour is unchanged; it was run without git blame, so it cannot tell which of two conflicting texts is newer. | 1 | 0 |
| `/compact [instructions]` | Summarizes the conversation to free context. | Long sessions. | Not tried here. | 0 | 0 |
| `/context [all]` | Shows current context usage with suggestions for context-heavy tools and memory bloat. | What `CLAUDE.md` and the rules cost in every session. | Not tried here. | 0 | 0 |
| `/doctor` | Setup checkup: installation, settings, extensions, `CLAUDE.md` content derivable from code, duplicates, always-loaded guidance that could load on demand. Asks before changing anything. | The size of the root [`CLAUDE.md`](../../CLAUDE.md). | Not tried here. | 0 | 0 |
| `/import [codex, gemini or cursor]` | Imports configuration from another tool. | Not applicable. | Not applicable. | 0 | 0 |
| `/init` | Creates a `CLAUDE.md` for a project. | Not applicable: the file exists. | Not applicable. | 0 | 0 |
| `/insights` | Generates an HTML report about recent sessions on this machine. | Seeing where tokens and effort go. | Not tried here. | 0 | 0 |
| `/memory` | Edits `CLAUDE.md` files and shows or toggles auto memory entries. | Editing `CLAUDE.md` and memory entries. | Not tried here. | 0 | 0 |
| `/simplify` | Reviews changed code for reuse, simplification, efficiency and altitude cleanups, then applies the fixes. | Quality-only cleanup of already-changed code. | Bug hunting; use `/code-review` when bugs are in scope. | 0 | 0 |
| `/skill-doctor` | Shows what each skill costs in context and how often it is used. Needs Claude Code v2.1.252 or later and a feature flag. | Finding unused skills. | Not tried here. | 0 | 0 |
| `/skills` | Lists the available skills; sorting by token count is available. | The context cost of each skill. | Not tried here. | 0 | 0 |
<!-- built-in-commands:end -->

When a task is closed, extend the two comment cells of a command when the task taught something new about it: in the command's file, or in the second table for a command with no file here.
