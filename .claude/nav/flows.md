# Operational flows — which mechanism handles which situation

A scenario → mechanism map over the operational surface that already exists. Split into two
groups with different freshness guarantees — see "Staying correct" at the bottom.

## Project commands & skills (files in this repo — `.claude/commands/*.md`, `.claude/skills/*/SKILL.md`)

| Situation | Mechanism | Why this one, not another |
|---|---|---|
| About to save a change that can touch the architecture map (module, SPI, schema, ADR, backlog, command, skill) | `/check-architecture-map` | Regenerates once and diffs the two map files; ignores this machine's test and run-log data. Manual only -- the regular generation run does not call it. |
| A full run must start on fresh containers, or the host needs its project volumes/caches cleared | `/docker-clean [scopes]` | Shows a plan (what is removed, what is kept and why) and asks before removing anything; containers only by default, every volume/cache scope is named by what it loses; the working session's own container is protected by construction. Manual only -- no script or command calls it. |
| New bug/improvement/feature request, not yet tracked | `/new-task <title>` | Scaffolds `backlog/tasks/<prefix>-NNN-<slug>.md` from the standard template and ranks it in `BACKLOG.md` in the same operation — the only way a new task is filed without leaving it unranked. |
| A real architectural decision was just made (new pattern, deliberate exception, rejected alternative) | `/record-decision <module> — <title>` | Creates, changes (in place, with a `History` line) or retires a record in that module's `DECISIONS.md` in the shape `.claude/rules/adr.md` defines — do not hand-write ADR entries ad hoc. Regenerate [adr-index.md](adr-index.md) (`bash .claude/nav/scripts/generate-adr-index.sh`) in the same change — this is also a standing `.claude/rules/adr.md` rule, not just this command's own step. |
| Need an evidence-verified SOLID/DRY/KISS/YAGNI review via a slash command, not a raw `Agent` call | `/deep-review [scope]` | Thin wrapper dispatching the `deep-review-orchestrator` agent (see the subagents table below) — same scope syntax, same guarantees, just without having to remember the exact `Agent` tool call shape. |
| An independent review of the plan just shown, before approving it | `/review-plan` | Thin wrapper dispatching the `plan-approval-reviewer` agent; the flow itself is in the Approval Rule of `.claude/rules.md`. |
| Find code the project no longer needs to maintain, measure the saving and remove it in approved batches | `/reduce-code [<scope> \| topic <description> \| report \| apply <ID> \| verify [<ID>]]` (in development) | Discovery is read-only: it builds a brief from a fixed template, runs `deep-review-orchestrator`'s verification with the `code-reduction-reviewer` lens, then the `deep-researcher` on Opus in a research topic folder; findings live in one standing backlog inventory; `apply` changes only the named findings after approval and stops after each batch. For the latest diff use `simplify` or `/code-review --fix`; for design findings without measurement use `/deep-review`. |
| Make the AI instructions (commands, rules, skills, agents, project instructions) shorter, more exact and stricter without losing a requirement | `/tighten-ai <path> [task <id>]` | The goal is written first; the best practices for that kind of structure are researched for it through `/deep-research`; each file gets a rewrite with a coverage table, before/after measures and a summary against the goal, checked by a read-only agent and applied only after approval, one file at a time. Never commits. For code and documentation use `/reduce-code`. |
| Need a deep, researched plan for a task (best practices from the web, the project's own practice, a compared choice) before approving it | `/deep-research <task file or description>` | Creates a topic folder in `backlog/research/`, writes the brief, runs the `deep-researcher` agent on Opus in the background, shows its status while it runs and presents the human plan for approval; a plain plan in the main thread (the Approval Rule) is enough for a small or well-understood change |
| Code changed and the diff might have made a doc stale | `/sync-docs` (default: uncommitted changes; a ref for committed ones; `task <id>` for a task's commits plus the uncommitted changes) | Has its own changed-file→doc-target mapping table; only touches docs affected by the actual diff — cheap, meant for frequent use. |
| Periodic whole-repo doc sanity check, independent of any one diff | `/sync-docs --full-audit` | Diff mode can never catch drift where the *doc* mentioning a renamed/removed thing was never itself part of the commit that changed it — full-audit re-verifies every claim in every `README.md`/`DECISIONS.md`/`CLAUDE.md` against current code, not just recently-touched ones. Also runs a prompt audit over `.claude/rules` and root `CLAUDE.md`; its findings are checked against the code. Also the only place the "Built-in Claude Code skills" table below gets checked — see "Staying correct". |
| A scoped, already-agreed multi-step task that just needs building | `/autopilot <task>` | One plan, one approval, then implementation/tests/docs/task-lifecycle chained through without further check-ins — the standing per-step Approval Rule still applies to any other task in the same session. |
| UI-visible change needs visual/behavioral verification | `/playwright [scenario ...] [--ux]` | Always append `--ux` for screenshot-backed verification; see `.claude/rules/playwright.md` for the run pattern and the isolated-spec design. |
| Full daily test loop: unit and integration tests, Playwright | `/run-all-tests` | Runs unit and integration tests in parallel, and deploy with Playwright beside them — the standard local iteration loop, see `.claude/nav/adr-index.md`. |
| Full CI-equivalent pass in one shot (every stage, listed in the header of `scripts/ci/run.sh`) | `/ci` | Isolated, parameterized, backgrounded by default (Dagu UI + `scripts/ci/dagu-rest-run-monitor.py` for live status) — the closest local equivalent to a real CI pipeline; see `scripts/ci/DECISIONS.md`. `--metrics` persists a post-run `dagu-analyst` report to `scripts/ci/reports/dagu-metrics.md`. |
| Build the reactor (+ optional unit/integration tests), no local Java needed | `/build-and-test` | Builds via `scripts/build-and-test.sh` into the shared `maven-cache` volume — does not deploy or restart anything running. |
| Watching a long backgrounded script's progress without paying token cost proportional to its raw log volume | `/activity-monitor <script and args>` | Wraps the script, renders a live step checklist from its structured `agentic-output.sh` markers (mechanical, free) or a cheap-model fallback for anything unrecognized — `Monitor` then watches the compact tree file, not raw stdout; see `scripts/activity-monitor/README.md`. |
| See a change live | `/deploy-and-run` | `scripts/deploy-and-run.sh` builds the jar through `/build-and-test`'s script and runs it in a container, production-representative (Vaadin prod bundle, `productionMode=true`); the only path that redeploys a running app. A Docker image is built only with `--from-scratch`. |
| Deploy, inspect, test or stop the optional local Kubernetes cluster | `/k8s [deploy\|status\|test\|stop]` | Works on the cluster only; the Compose application is deployed by `/deploy-and-run`. Never deletes the cluster. |
| Static analysis / quality gate | `/sonar` | Wraps `scripts/sonar.sh`; blocking by default (`--no-gate` for informational-only). Always checks for real BUG/CRITICAL issues via `sonar-analyst` after the scan (a passing gate doesn't guarantee no real issues); `--metrics` additionally persists a full structured report to `scripts/sonar/report/metrics.md`. |
| New complete UI domain (View/Overlay/ModeHandlers/QueryBlock/FilterMeta/SortMeta) | `/new-domain` skill | Scaffolds the full established pattern set in one pass — see `.claude/rules/marketplace-app.md` "Reference Implementations" for what it mirrors. |
| Extract/read screenshots from the last Playwright `--ux` run | `/screenshots` skill | Reads them out of the HTML report's embedded base64 zip — there is no standalone `screenshots/` directory. |
| About to write or edit a Java source file's Javadoc/comments, a `pom.xml`'s dependency comments, or a Liquibase changelog's `remarks=` | `module-doc-standards` skill | Applies `.claude/rules.md`'s existing comment rules to Javadoc specifically (incl. the mechanically-required `*.spi` interface convention), plus `pom.xml`/Liquibase mechanics and comment-rationale-routing; also defines what a compliance sweep over a module means. |
| About to write or edit a Java module's own `README.md` | `module-readme-standards` skill | Sibling to `module-doc-standards` — facts that don't fit inside any single file's own Javadoc, formalizes the existing `What it provides`/`Key classes`/`Dependencies` shape. |
| About to write or edit a script/tooling file's own header (bash/batch, `docker-compose*.yml`, `.properties`) | `infra-doc-standards` skill | Distinct from `module-doc-standards` — covers infrastructure/tooling files, not Java source. |
| About to write or regenerate a script-group directory's own `README.md`/Flow diagram | `infra-readme-standards` skill | Sibling to `infra-doc-standards` — covers README/Mermaid/ISO-5807 conventions only, once every file in the directory already has a complete header. |
| About to write or edit root `README.md` or `INFRASTRUCTURE.md` | `app-readme-standards` skill | Scoped to the repo root only — distinct from `module-readme-standards` (a module's own `README.md`) and `infra-readme-standards` (a script-group's own `README.md`). `INFRASTRUCTURE.md` follows a `## Steps` procedure re-reading real sources fresh each time (`scripts/claude.bat`, `Dockerfile.claude`, `docker-compose*.yml`, `scripts/ci/run.sh`) rather than trusting what the file currently says. |
| About to write or edit root `CLAUDE.md` or a `.claude/rules/*.md` module file | *(not yet covered by a dedicated skill)* | No skill currently owns this file type's own conventions |

## Project custom subagents (files in this repo — `.claude/agents/*.md`)

| Situation | Mechanism | Why this one, not another |
|---|---|---|
| Need an independently evidence-verified SOLID/DRY findings list, no code changes at all | `deep-review-orchestrator` agent — scope to current uncommitted changes, one commit, one module, or the whole repo (`all`) | Never writes code, every finding independently re-verified against the real file before being reported via `ReportFindings`. Self-contained — does not depend on any skill. `all` scope reviews the modules one at a time (candidate search and verification per module), then cross-checks the survivors of all modules once; nothing needs pre-loading for it. Invoke via `/deep-review [scope]` or directly via the `Agent` tool (`subagent_type: "deep-review-orchestrator"`); `/reduce-code` invokes it with a named lens (`code-reduction-reviewer`) and JSON output. |
| Need structured, already-uploaded SonarQube data (quality gate, issues, metrics) without parsing the HTML report/dashboard by hand | `sonar-analyst` agent | Agent-scoped MCP server (not a session-wide `.mcp.json`) — connects fresh on every dispatch, so its SonarQube auth token is guaranteed current instead of fixed at Claude Code's own startup. Does not replace `/sonar`'s own live-progress tracking during a scan — reads only already-uploaded, post-scan server state. Invoke directly via the `Agent` tool (`subagent_type: "sonar-analyst"`), or via `/sonar --metrics` right after a scan — no dedicated slash command of its own. |
| Need Dagu CI run status/logs or the DAG definition without polling `scripts/ci/dagu-rest-run-monitor.py` or opening the web UI | `dagu-analyst` agent | Dagu's MCP server is a plain HTTP endpoint on its own already-running server (`http://localhost:18080/mcp`) — no wrapper script, no token (`DAGU_AUTH_MODE=none`), nothing to launch fresh per dispatch. Read-only by default (`dagu_read`); only uses `dagu_change`/`dagu_execute` when explicitly asked to edit a DAG or trigger/cancel a run. Invoke directly via the `Agent` tool (`subagent_type: "dagu-analyst"`), not a slash command. |
| Need the plan itself researched and written in the background | `deep-researcher` agent (via `/deep-research`) | Opus with web search, nested `haiku` helpers and instructions that limit its writing to `backlog/research/<topic>/`; replies `PLAN READY` or `PLAN BLOCKED` |
| Need an independent check of a proposed plan against the project rules, decision records and best practices | `plan-approval-reviewer` agent, started on the owner's request or by `/review-plan` (`subagent_type: "plan-approval-reviewer"`) | The flow is in the Approval Rule of `.claude/rules.md`; the agent reads the request and the plan only, edits nothing, and the owner's request is the approval of its dispatch. Not a review of code: `deep-review-orchestrator` covers that. |
| A fully specified edit, check or bulk reading goes to Haiku | `haiku-worker` agent | Runs without the `CLAUDE.md` files, so the prompt carries everything; judgment stays with the caller |

## Built-in Claude Code skills (not files in this repo — global/plugin, can drift silently, see "Staying correct")

| Situation | Mechanism | Why this one, not another |
|---|---|---|
| Need the current diff reviewed for correctness/reuse/efficiency, findings applied directly | `/code-review [--fix] [--comment]` | Can write code (`--fix` applies its own findings; `--comment` posts inline on a PR) — the right tool when the goal is "fix it now," not just "tell me what's wrong." Hunts for bugs *and* quality; compare `simplify` below. |
| Quality-only cleanup of already-changed code (reuse, simplification, efficiency) — no bug hunting | `simplify` skill | Narrower than `/code-review`: does not look for correctness bugs, only applies quality fixes. Use `/code-review` when bugs are in scope too. |
| Security review of pending changes on the current branch | `security-review` skill | Distinct focus from `/code-review`/the `deep-review-orchestrator` agent — security-specific, not general correctness/quality. |
| Review an existing GitHub PR (not your own local working diff) | `review` skill | For someone else's PR, or your own already-pushed one — `/code-review` is for the local uncommitted/recent diff. |
| Verify a change actually works in the running app | `verify` skill (confirm a fix/PR works) or `run` skill (launch and drive the app) | Type checks and test suites verify code correctness, not feature correctness — use these when the goal is seeing the real behavior, not just green tests. |
| Change Claude Code's own settings (permissions, env vars, hooks) for this project | `update-config` skill | Edits `settings.json`/`settings.local.json` directly — do not hand-edit these files outside the skill. |
| Repeated permission prompts for the same read-only commands | `fewer-permission-prompts` skill | Scans transcripts for common safe calls, proposes a project `settings.json` allowlist. |
| Run a prompt/command repeatedly on an interval | `loop` skill | In-session recurring execution (e.g. poll a deploy every 5 min) — for a persistent cron-style schedule instead, see `schedule` below. |
| Recurring cloud agent on an actual cron schedule | `schedule` skill | Persists across sessions, unlike `loop`. |

Descriptions of the built-in commands that help with instructions, and what each has delivered here: [`../commands/README.md`](../commands/README.md).

See [context-loading.md](context-loading.md) for *what to read* once you know *what to run* —
the two are complementary, not overlapping.

## Staying correct

**Project commands & skills table** — mechanically checkable: every `.claude/commands/*.md` and
`.claude/skills/*/SKILL.md` file in this repo should have a corresponding row here. When adding a
new command/skill file, add its row in the same change (per `.claude/rules.md`'s "surface adjacent
quality issues unprompted" rule — an undocumented flow is exactly that class of issue).

**Project custom subagents table** — same discipline, for `.claude/agents/*.md` files: not yet
covered by `check-flows-completeness.sh` (that script only scans commands/skills today), so treat
this one as judgment-checked until the script is extended to cover it too.

**Built-in Claude Code skills table** — cannot be mechanically checked from inside this repo: these
skills aren't files here, they're part of the Claude Code installation itself, and the only way to
even see the current list is the "Available skills" system-reminder injected into a live session.
A newly-added built-in skill can go silently uncovered here, caught only by a manual audit, not
any automated check. Re-check this table's completeness during
`/sync-docs --full-audit` by comparing it against whatever skill list is actually available at
that time — this is a periodic, judgment-based check, not a continuous guarantee. Deliberately
excluded here as out of scope for this project's day-to-day work: `keybindings-help`
(environment-level, not repo work), `init` (this repo already has `CLAUDE.md` everywhere), `claude-api`
(a reference lookup, not an action taken on this repo).
