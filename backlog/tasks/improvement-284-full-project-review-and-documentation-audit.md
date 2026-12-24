# improvement-284: Full-project review: every module, tests, tooling and documentation

**Type:** improvement
**Module:** whole repository
**Priority:** Top
**When:** the code review is independent; the documentation audit starts after task 281 is committed

## Read this first (new session)

- **This task only collects data.** No code, test, rule or project document is changed; nothing is built
  or run unless the owner asks.
- Every finding is written into this file. No new tasks, no proposals to create them or to fix, until the
  owner raises it. The collector tasks improvement-133 and 223 are not written into.
- The Approval Rule of `.claude/rules.md` applies to every action. No commit without "зроби коміт".
  The owner writes in Ukrainian and wants short, plain answers.
- Agents are told never to read or print `.env` files.
- **Next step: section "Next step".** State of the work: "Where the work stopped" and "Structure and status".

## Current state

Reviews run per task, on that task's diff. The repository holds about 1000 Java files (658 of them
main sources), 79 JavaScript files and 156 markdown documents outside the backlog. `/deep-review all`
reads each module's `src/main` only; `/deep-review path <dir>` reads every file under a folder,
tests included.

## Why change

Code, scripts, flows and documents that no recent diff touched are never checked again.

## Expected benefit

One verified list of violations, bugs and stale statements across the whole project, each fixed or
filed as a task.

## Approach

Commands and what each covers:

| Command | Covers | Finds |
|---|---|---|
| `/deep-review all` | `src/main` of every module | SOLID, DRY, KISS, YAGNI, project precedent; read-only |
| `/deep-review path <dir>` | `playwright/`, `scripts/`, `.claude/`, `docs/`, each module's `src/test` | the same lenses on flows, specs, scripts and tests |
| `/code-review <path>` | flows, specs and scripts | correctness bugs; to check first: whether it reads unchanged files or only a diff |
| `bash scripts/playwright.sh --lint` | `playwright/e2e` and the architecture-map page script | lint violations |
| `/sonar` | static analysis of the application | quality-gate issues |
| `/sync-docs --full-audit` | documents, Javadoc and script headers | stale or missing statements; edits after approval |
| `/check-architecture-map` | the generated map | drift from its generator |
| `/tighten-ai <path>` | rules, commands, skills, agents | wordy or contradicting instructions |
| `/reduce-code <scope>` (in development) | a chosen scope | code that need not be maintained |

Order: the read-only reviews first, then after the 281 commit the documentation audit, then triage.
Findings are grouped by topic and fixed in separate tasks; only the documents of the audit are
corrected here. Token cost is large: the review of about 20 files of task 281 took about 1.4 million
tokens.

### AI layer review (proposed, not approved)

Scope: `CLAUDE.md`, `.claude/rules.md`, `.claude/rules/`, commands, skills, agents, `.claude/nav/` and
the hooks of `.claude/settings.json`, about 580 KB. Read-only until the owner picks what to fix.

1. Mechanical checks: `claude -p "/doctor prompt-audit .claude"`, `.claude/nav/scripts/check-rule-path-globs.sh`,
   `check-flows-completeness.sh`, `check-hardcoded-counts.sh`, `check-module-lists.sh`; an agent on
   `haiku` collects dead references and verbatim duplicates.
2. One agent on `opus` reads the whole layer at once for what needs judgment: contradictions, vague
   requirements, rules a hook should enforce, content loaded in every session that could load on
   demand, one requirement worded differently; best practices from the project and from Anthropic's
   documentation.
3. Factual findings are verified on `haiku`, the rest in the main thread.
4. The owner decides; rewrites go through `/tighten-ai`, one file at a time.

### Further reviews

| Review | How |
|---|---|
| Security of the whole project: sign-in, rights, REST, MCP, file upload | `/security-review` reads only pending changes, so one agent over these modules |
| Runtime bugs of the critical modules, which `/deep-review` does not look for | `/code-review` by path; first check whether it reads unchanged files |
| Code simplification and optimisation | `/reduce-code all`, then `report`; nothing is changed without the owner's choice |
| Research on suspicion | each "this could be simpler" goes to a list with its evidence; `/deep-research` on one topic at a time, after the owner's yes |
| Outdated and vulnerable dependencies | no ready command found; the way is chosen when the node is taken |
| Open backlog tasks still valid | one pass over `backlog/tasks/` during triage |

### Project optimisation proposals

A short list of proposals with a measured cost and the command for each: unneeded code
(`/reduce-code`), context load (`/doctor`, `/skill-doctor`), permission prompts
(`/fewer-permission-prompts`), quality gate (`/sonar`), research of a chosen topic (`/deep-research`).

## Important findings

The findings to look at first. Nothing here is decided yet: every decision waits until all nodes have
run. Details are in the tables of "Findings".

| ID | What | Why it matters |
|---|---|---|
| 8.1 | A changed public storage URL deletes every live file | total loss of photos and videos |
| 8.2 | Same file name: no snapshot, restore brings the old photo back | history and restore are wrong |
| 8.25 | An MCP call answered 429 waits and sends the write again by itself | unwanted or late writes |
| 8.33 | After a failed save the form closes without a question | the typed text is lost |
| 8.34 | The breadcrumb link closes an edit form without a question | the typed text is lost |
| 10.1 | Spring Boot 4.1.2, CVE-2026-59414 | critical advisory on the matchers that guard actuator; a patch release fixes it |
| 10.2 | Vaadin 25.3.5, CVE-2026-149638 | the upload size limit can be passed by; a patch release fixes it |
| 7.2 | A review can be hidden with one flag, again after approval | the reviewed owner can remove bad ratings |
| 7.1 | All MCP callers share one address for the limits | one anonymous caller can block registration and contact reveal |
| 7.3 | No body limit on `/mcp` with an `Authorization` header | possible memory exhaustion |
| 2.4 | The database reset can drop another database on port 5432 | data of another project is lost |
| 2.3 | A second CI call destroys the running pipeline | a long run is lost, then reported as refused |
| 3.6 | The approval hook accepts "sure, but why?" | the owner's approval is not really guarded |

## Findings

Findings are written into this file as soon as a run returns and they are verified, never kept only in
the chat. One table per node of the tree:

| ID | Where (file:line) | Finding | Evidence | State |
|---|---|---|---|---|

ID is `<node>.<n>`. State is `open`, `confirmed`, `rejected (reason)`, `fix in <task>` or `done`.
A verified finding is marked `to consider`: no task is created for it while reviews are still to run.
When all of them are done, the findings are grouped into possible improvements and the owner decides
for each group: a new task or rejection.

### Node 7: security review

One agent on `opus`, read-only, about 200 of 634 main Java files read; no high-severity defect. Not checked: changelogs, `scripts/*.sh`, dependency vulnerabilities, runtime behaviour; audit and promotion starters and most remaining views only searched. Agent cost about 128 thousand tokens.

| ID | Where (file:line) | Finding | Evidence | State |
|---|---|---|---|---|
| 7.1 medium | `marketplace-mcp/.../rest/RestApiClient.java:69` | All MCP callers reach REST from the loopback address, so anonymous callers share one registration and reveal limit and one caller can block the others | only `Authorization` is forwarded; REST keys limits on `getRemoteAddr()` | confirmed, to consider |
| 7.2 medium | `feedback-spring-boot-starter/.../services/FeedbackService.java:245` | Any signed-in user, the reviewed owner included, hides a review or reply with one flag, and can hide it again after a moderator approves it. Hiding on one flag is intended; flagging again after approval is not recorded anywhere | only the author is refused; approval returns the entry to `NEW`, the state that can be flagged | confirmed, to consider |
| 7.3 medium | `marketplace-mcp/.../config/McpLazySignInFilter.java:58` | A request with any `Authorization` header skips the 64 KiB body limit; a bearer value without a dot is not checked and the chain permits it | code read; memory exhaustion needs a runtime check (library reads the whole body, reported by the agent) | confirmed (effect not run), to consider |
| 7.4 medium | `marketplace-app/src/main/resources/application.yml:32` | Anonymous MCP sessions are not evicted when idle; the default cap answers 503 to new clients | configuration read; the library defaults come from the agent and were not checked again; re-checked by `sonnet` | confirmed, to consider |
| 7.5 low | `marketplace-orchestrator/.../ProviderProfileDisplayEnrichmentService.java:71` | Anonymous `GET /api/provider-profiles` returns the sign-in e-mail of every provider; the UI does not show it. Product decision | `.actorEmail(...)`, the path is `permitAll`, no `getActorEmail` use in the UI | confirmed, to consider |
| 7.6 low | `marketplace-orchestrator/.../LoginAttemptLimiter.java:30` | No ceiling per address or per account on sign-in attempts; largely a recorded trade-off, worse with 7.5 | key is address plus e-mail | confirmed, to consider |
| 7.7 low | every `getRemoteAddr()` key | Limits use the full IPv6 address, so one /64 network avoids them | code read; matters only if reachable over IPv6 | confirmed, to consider |
| 7.8 low | `marketplace-orchestrator/.../ContactRevealService.java:53` | The reveal limit multiplies with accounts and addresses | key is address plus viewer id | confirmed, to consider |
| 7.9 low | `marketplace-app/.../dialogs/SignUpDialog.java:100` | The sign-up form tells whether an e-mail is registered without counting an attempt | the validator calls `findByEmail` before `register` | confirmed, to consider |
| 7.10 low | `marketplace-app/.../attachment/AttachmentGallery.java:322` | Uploads from the UI have no rate or storage limit; the file is stored before the item count is checked. A storage cap is already recorded as open | `uploadTemp` runs before the `MAX_GALLERY_ITEMS` check | confirmed, to consider |
| 7.11 low | `.env`, `marketplace-app/src/main/resources/application-dev.yml:48` | Committed development keys and `dev` as the default profile: a start without a profile runs with known secrets | `.env` is tracked; `active: dev`; signing key default. The image sets `prod` | confirmed, to consider |
| 7.12 low | `marketplace-app/.../config/SecurityConfig.java:62` | A demoted administrator keeps actuator access until the session ends | `hasRole("ADMIN")` on the session authorities | confirmed (session storage of the role reported by the agent), to consider |
| 7.13 low | `auth-spring-boot-starter/.../cimd/CimdClientResolver.java:27` | Redirect schemes are only deny-listed, so a plain `http://` non-loopback address is accepted | `UNSAFE_SCHEMES` | confirmed, to consider |
| 7.14 low | `marketplace-rest-api/.../error/ApiExceptionHandler.java:134` | A 500 returns the raw `IllegalStateException` message | `return new ErrorResponse(ex.getMessage());` | confirmed, to consider |

### Node 3: AI layer review

One agent on `opus` read all 79 files (about 345 thousand tokens), a prompt audit (about $2.5) and a `haiku` check of the facts (16 claims: 15 true, 1 partly). Proposed directions of the fixes were not kept; a fix re-reads the named lines.

| ID | Where (file:line) | Finding | Evidence | State |
|---|---|---|---|---|
| 3.1 contradiction | `rules/scripts.md:33`; `commands/build-and-test.md:14` and three more | Rules say to run scripts in the background, commands say synchronously | checked by a `haiku` agent | confirmed, to consider |
| 3.2 contradiction | `commands/new-domain.md:79` | A new UI domain is told to use a domain Port, which the architecture test forbids | checked by a `haiku` agent (partly: the view only names the type) | confirmed, to consider |
| 3.3 contradiction | `commands/autopilot.md:60` | Autopilot chains record-decision and sync-docs without asking; both require a yes | checked by a `haiku` agent | confirmed, to consider |
| 3.4 contradiction | `rules/scripts.md:241`; `commands/new-domain.md:87` | Raw Maven commands are documented, the hook blocks running them | checked by a `haiku` agent | confirmed, to consider |
| 3.5 hook | `settings.json:77` | The Liquibase reminders print to stderr and exit 0, so they never reach the model | checked by a `haiku` agent | confirmed, to consider |
| 3.6 hook | `settings.json:20` | The approval hook accepts a refusal or question starting with "sure" or "ok"; Bash file writes skip the gate | checked by a `haiku` agent (regex) | confirmed, to consider |
| 3.7 load | `settings.json:39` | About 55 KB must be read before any script path ending in `.sh`, nested folders included | checked by a `haiku` agent | confirmed, to consider |
| 3.8 load | `CLAUDE.md`, `.claude/rules.md` | About 40 KB loaded in every session and most subagents; parts could load on demand | reported by the `opus` review, not checked again; re-checked by `sonnet` | confirmed, to consider |
| 3.9 load | `.claude/rules.md:107` | Small Haiku subagents pay for the same context; agents without it could be defined | reported by the `opus` review, not checked again; re-checked by `sonnet` | confirmed, to consider |
| 3.10 contradiction | `agents/dagu/dagu-analyst.md:19` | A read-only status agent starts the runner with the script that runs the full CI | checked by a `haiku` agent | confirmed, to consider |
| 3.11 contradiction | `.claude/rules.md:185`, `:327` | "Do X" is an order to execute and also not an approval | reported by the `opus` review, not checked again; re-checked by `sonnet` | rejected (rules.md:185 concerns answering a pending approval question; :327 forbids substituting another action; neither waives approval) |
| 3.12 contradiction | `.claude/rules.md:261`; `deep-review-orchestrator.md:192` | One rule forbids a task file per finding, the agent prepares one per finding | reported by the `opus` review, not checked again; re-checked by `sonnet` | confirmed, to consider |
| 3.13 contradiction | `commands/autopilot.md:158`; `rules/playwright.md:32` | Reset the database before Playwright: always, or not needed | checked by a `haiku` agent | confirmed, to consider |
| 3.14 contradiction | `.claude/rules.md:291`; `commands/run-all-tests.md:21` | The `--sandbox` flag is required in one place and forbidden on a developer machine in another | reported by the `opus` review, not checked again; re-checked by `sonnet` | confirmed, to consider |
| 3.15 stale | `commands/autopilot.md:75`, `:116` | Two review lenses instead of three, an old approval marker path | checked by a `haiku` agent | confirmed, to consider |
| 3.16 contradiction | `rules/comments-and-docs.md:20`; `rules/adr.md:16` | Decision records are append-only in one rule and edited in place in the other | checked by a `haiku` agent | confirmed, to consider |
| 3.17 contradiction | `.claude/rules.md:95`; the doc-standards skills | "One line or none" against required headers and Javadoc | reported by the `opus` review, not checked again; re-checked by `sonnet`: module-doc-standards:88-101 reconciles Javadoc with one-line rule; mandatory multi-line script headers (infra-doc-standards:89+) stay unexcepted in rules.md:95 | confirmed, to consider |
| 3.18 stale | `commands/new-task.md:56` | Says a path rule does not load on Write; the navigation notes say it does | reported by the `opus` review, not checked again; re-checked by `sonnet` | confirmed, to consider |
| 3.19 wrong fact | `rules/platform-commons.md:129` | Port implementations are said to live beside the interface; they live in the starters | checked by a `haiku` agent | confirmed, to consider |
| 3.20 duplication | `rules/marketplace-orchestrator.md:15` | About 21 KB restates what the classes themselves document, and drifts | reported by the `opus` review, not checked again; re-checked by `sonnet`: "What it owns" (rules/marketplace-orchestrator.md:15-248) is about 30 KB, mostly beyond the classes' one-line or absent Javadocs; drift not checked | confirmed, to consider |
| 3.21 load | `.claude/rules.md:2` | The re-read rule costs about 40 KB for text already in context (the owner's deliberate choice) | reported by the `opus` review, not checked again; re-checked by `sonnet` | confirmed, to consider |
| 3.22 hook | `commands/` | Manual-only commands are manual only by prose | reported by the `opus` review, not checked again; re-checked by `sonnet` | confirmed, to consider |
| 3.23 hook | `rules/adr.md:34`, `.claude/rules.md:237` | Mechanical duties (index, `git add`, glob check) rely on memory | reported by the `opus` review, not checked again; re-checked by `sonnet` | confirmed, to consider |
| 3.24 contradiction | `rules/scripts.md:86`; `nav/flows.md:23`; `commands/autopilot.md:144` | Deploy, test loop and Sonar stage are described differently | reported by the `opus` review, not checked again; re-checked by `sonnet` | confirmed, to consider |
| 3.25 ambiguity | `rules/backlog-tasks.md:21`; `.claude/rules.md:223` | When a task is closed and where a plan is first written cannot both be followed literally | reported by the `opus` review, not checked again; re-checked by `sonnet` | confirmed, to consider |
| 3.26 stale | `commands/autopilot.md:79`; `commands/run-all-tests.md:17` | Two commands cite `CLAUDE.md` files that no longer exist | checked by a `haiku` agent | confirmed, to consider |
| 3.27 stale | `commands/new-domain.md:8` | Names a class that does not exist | checked by a `haiku` agent | confirmed, to consider |
| 3.28 stale | `commands/ci.md:8`; `nav/flows.md:24` | The default CI run is listed with fewer stages than it has | checked by a `haiku` agent | confirmed, to consider |
| 3.29 stale | `skills/infra-doc-standards/SKILL.md:111` | The sample header says the deploy builds an image; by default it does not | checked by a `haiku` agent | confirmed, to consider |
| 3.30 duplication | four review agents, `rules/contact` and `rules/feedback`, three starter rules, the doc-standards skills | 15 blocks of text repeated between files | line match by a `haiku` agent; no broken hook script, every agent, skill and command name resolves; re-checked by `sonnet`: Repetition exists (review agents; contact/feedback rules), but my 3-line match over named files found 5 blocks, not 15; method unrecorded | confirmed, to consider |
| 3.31 stale | `commands/deep-research.md:44` | A script is named by a path that does not exist | the line names the full existing path | rejected (false finding) |

### Node 10: dependencies

61 of 62 versions looked up; images not scanned, transitive dependencies not resolved.

| ID | Where (file:line) | Finding | Evidence | State |
|---|---|---|---|---|
| 10.1 critical | `pom.xml:12` | Spring Boot 4.1.2: CVE-2026-59414, trailing-slash handling of `EndpointRequest` matchers, which `SecurityConfig` uses; fixed in 4.1.3 | advisory read on osv.dev; whether the running application is exploitable was not tested | confirmed, to consider |
| 10.2 high | `pom.xml:66` | Vaadin 25.3.5: CVE-2026-149638, upload size limits are not enforced on raw requests; the gallery relies on them. `flow-server` fixed in 25.3.11 | advisory read on osv.dev | confirmed, to consider |
| 10.3 medium | `scripts/k8s/ingress/traefik.yaml:97` | Traefik v3.7.18 has advisories fixed up to 3.7.23 | reported by the dependency agent, not checked again; re-checked by `sonnet` | confirmed, to consider |
| 10.4 high | `scripts/deploy-and-run/docker-compose.seaweedfs.yml:16` | SeaweedFS 4.53: advisories with no patched version listed, two critical | reported by the dependency agent, not checked again; re-checked by `sonnet` | confirmed, to consider |
| 10.5 medium | `scripts/k8s/kind-cluster.yaml:12`, `Dockerfile.claude:42` | Kubernetes node and kubectl 1.37: two API server CVEs (local cluster) | reported by the dependency agent, not checked again; re-checked by `sonnet`: kind node 1.37.0 is affected by CVE-2026-124275 (apiserver) and CVE-2026-126533 (controller-manager), fixed 1.37.4; kubectl client (Dockerfile.claude:42) is not | confirmed, to consider |
| 10.6 medium | `scripts/utils/ensure-docker-plugins.sh:31`, `:49`; `scripts/ci/Dockerfile:30` | Old buildx, Docker Compose and Dagu with published advisories | reported by the dependency agent, not checked again; re-checked by `sonnet` | confirmed, to consider |

### Node 2: tests, flows and scripts

Lint of the Playwright flows: 0 errors, 1 known warning. The `koalaman/shellcheck:stable` image over the 80 tracked
`*.sh` files at warning level: 0 errors, 89 warnings (CI fails only on errors).

| ID | Where (file:line) | Finding | Evidence | State |
|---|---|---|---|---|
| 2.1 | 80 `*.sh` files | 68 unused variables (SC2034) and 15 unassigned-looking ones (SC2154), probably set or read across sourced files | `shellcheck`, not checked file by file; re-checked by `sonnet`: 80 tracked *.sh confirmed, but shellcheck is not installed here; the 68/15 SC2034/SC2154 counts need a shellcheck run | open (needs a run), to consider |
| 2.2 | `integration-tests/run.sh:87`, `docs/architecture/scripts/model/script-headers.sh:103`, `scripts/utils/ensure-sonar-token.sh:51`, `:68`, `scripts/build-and-test/build.sh:122` | a failing `cd` goes on, an exit status is masked, unquoted substitutions, `ls` piped to `grep` | `shellcheck`; re-checked by `sonnet` | confirmed, to consider |
| 2.3 high | `scripts/ci/run.sh:432` (check at `:472`) | A second CI call wipes and re-copies the sources, may remove the container, and only then refuses because a run is active | read in the code | confirmed, to consider |
| 2.4 high | `scripts/deploy-and-run/reset.sh:58` | Without a matching container it drops the schema of the first database published on 5432, with no project label check | read in the code | confirmed, to consider |
| 2.5 high | `scripts/build-and-test/build.sh:164` | A mistyped test name runs no tests and reports PASSED | read in the code | confirmed, to consider |
| 2.6 high | `scripts/sonar/run.sh:374` | With `--no-gate` any scanner failure exits 0 as success | read in the code | confirmed, to consider |
| 2.7 high | `scripts/sonar/run.sh:276`, `:356` | A failed issue fetch leaves the previous report to be copied out as current | read in the code | confirmed, to consider |
| 2.8 high | `playwright/e2e/11-api-flow-runner.spec.js:67` | A broken runner page skips the tests instead of failing them | read in the code | confirmed, to consider |
| 2.9 high | `playwright/e2e/08-accessibility.spec.js:46` | The tab content is scanned without waiting for it, so an empty view can pass | read in the code | confirmed, to consider |
| 2.10 high | `playwright/e2e/_flows/advertisement.flow.js:556` | The media count is read once and never asserted above zero | read in the code | confirmed, to consider |
| 2.11 high | `playwright/e2e/_flows/filter.flow.js:446` | The sort check only asks the first row to differ | read in the code | confirmed, to consider |
| 2.12 high | `playwright/e2e/_helpers.js:100`, `06-seed-filter-sort-pagination.spec.js:434` | Steps that say a success message is shown only close messages and pass with none | read in the code | confirmed, to consider |
| 2.13 medium | `playwright/run.sh:202` | A spec that failed to copy is silently absent from a green run | reported by the `sonnet` review, not checked again; re-checked by `sonnet` | confirmed, to consider |
| 2.14 medium | `scripts/utils/ensure-sonar-token.sh:56` | The readiness loop has no time limit | reported by the `sonnet` review, not checked again; re-checked by `sonnet` | confirmed, to consider |
| 2.15 medium | `scripts/deploy-and-run/run.sh:141` and three more `run.sh` | Unknown flags are ignored, the defaults run and report success | reported by the `sonnet` review, not checked again; re-checked by `sonnet` | confirmed, to consider |
| 2.16 medium | `playwright/e2e/12-actuator.spec.js:31` | Any non-JSON health answer skips the administrator test | reported by the `sonnet` review, not checked again; re-checked by `sonnet` | confirmed, to consider |
| 2.17 medium | `playwright/e2e/_flows/filter.flow.js:314` | Unrecognised pagination text counts as zero | reported by the `sonnet` review, not checked again; re-checked by `sonnet` | confirmed, to consider |
| 2.18 medium | `playwright/e2e/_flows/filter.flow.js:470` | A count read once with no retry; a UTC date that fails around midnight | reported by the `sonnet` review, not checked again; re-checked by `sonnet` | confirmed, to consider |
| 2.19 medium | `playwright/e2e/_flows/entity-activity.flow.js:57` | "Close the history" passes when it never opened | reported by the `sonnet` review, not checked again; re-checked by `sonnet` | confirmed, to consider |
| 2.20 medium | `scripts/ci/run.sh:507` | A background run reports success without knowing that the run started | reported by the `sonnet` review, not checked again; re-checked by `sonnet` | confirmed, to consider |
| 2.21 low | `scripts/ci/dagu/ci.yaml:261` | ShellCheck skips some script folders | reported by the `sonnet` review, not checked again; re-checked by `sonnet` | confirmed, to consider |
| 2.22 low | `scripts/utils/wait-for-app.test.sh` and two more | Tests of scripts that nothing calls | reported by the `sonnet` review, not checked again; re-checked by `sonnet` | confirmed, to consider |
| 2.23 low | `scripts/k8s/run.sh:274` | The network probe reports "blocked" for any failure | reported by the `sonnet` review, not checked again; re-checked by `sonnet`: k8s/run.sh:272-274 reports blocked for any in-pod connect failure (refused, missing tool); a failed kc exec yields empty, not blocked | confirmed, to consider |
| 2.24 low | `playwright/shot.js:24` | A dialog that never opens is swallowed | reported by the `sonnet` review, not checked again; re-checked by `sonnet` | confirmed, to consider |
| 2.25 low | `docs/architecture/scripts/screenshot-architecture-map.sh:38` | The container has no project label, so cleanup keeps it | reported by the `sonnet` review, not checked again; re-checked by `sonnet` | confirmed, to consider |

### Node 8: runtime bugs

Two agents on `opus`, read-only: feedback, attachment, auth and the orchestrator with their callers. Nothing was reproduced.

| ID | Where (file:line) | Finding | Evidence | State |
|---|---|---|---|---|
| 8.1 high | `attachment/.../AttachmentCleanupService.java:107`, `S3StorageService.java:64` | If the public storage URL changes, the nightly sweep treats every live file as an orphan and deletes it | read in the code | confirmed, to consider |
| 8.2 high | `attachment/.../AttachmentSnapshotService.java:105` | The media diff compares file names: replacing a photo by another of the same name records nothing, and a later restore brings the old photo back | read in the code | confirmed, to consider |
| 8.3 medium | `feedback/.../FeedbackService.java:107`, `:198` | An edit overlapping a report writes the old status back and cancels the report | read in the code | confirmed, to consider |
| 8.4 medium | `orchestrator/.../AdvertisementMediaService.java:43`, `:65`, `:100` | Parallel REST media calls pass the 10-item limit, can store a wrong snapshot and leave a file on a deleted advertisement | read in the code | confirmed, to consider |
| 8.5 medium | `attachment/.../AttachmentRepository.java:114` | Restoring brings back every row with the same URL, so a re-added video appears twice; it also breaks the planned unique URL of task 021 | read in the code | confirmed, to consider |
| 8.6 medium | `attachment/.../AttachmentSnapshotRepository.java:98` | The age purge removes the newest snapshot of a live gallery, and later history is wrong | read in the code | confirmed, to consider |
| 8.7 medium | `app/.../AdvertisementFormOverlayModeHandler.java:375` | After a save conflict "Discard changes" keeps the old version, so every next save is refused | read in the code | confirmed, to consider |
| 8.8 medium | `app/.../AttachmentGallery.java:328` | Saving while a file is still uploading loses it without a message | read in the code | confirmed, to consider |
| 8.9 medium | `auth/.../CimdRegisteredClientRepository.java:119` | A client document with long values answers 500 on every sign-in and refresh | read in the code | confirmed, to consider |
| 8.10 medium | `orchestrator/.../AdvertisementSaveService.java:76` | Any edit removes a soft-deleted category or city from the advertisement for good | read in the code | confirmed, to consider |
| 8.11 low | `auth/.../ResourceAudienceTokenCustomizer.java:43` | A resource named only at the token request is lost on refresh | reported by the `opus` review, not checked again; re-checked by `sonnet` | confirmed, to consider |
| 8.12 low | `orchestrator/.../AdvertisementSaveService.java:52` | An advertisement created during account deletion stays public and blocks the purge | reported by the `opus` review, not checked again; re-checked by `sonnet` | confirmed, to consider |
| 8.13 low | `orchestrator/.../PromotionRefreshService.java:58` | Overlapping review changes leave a wrong "top rated" placement (both reviews found it) | reported by the `opus` review, not checked again; re-checked by `sonnet` | confirmed, to consider |
| 8.14 low | `auth/.../AuthorizationServerCleanupRepository.java:26` | The nightly cleanup can delete a client that is still cached, breaking a sign-in | reported by the `opus` review, not checked again; re-checked by `sonnet` | confirmed, to consider |
| 8.15 low | `auth/.../CimdRegisteredClientRepository.java:121` | With two replicas the first use of a client can answer 500 | reported by the `opus` review, not checked again; re-checked by `sonnet`: CimdRegisteredClientRepository.java:119-123 catches DuplicateKeyException; 500 only if the other replica commits between Spring's find and uniqueness count | confirmed, to consider |
| 8.16 low | `attachment/.../AttachmentVideoUtil.java:41` | A long Vimeo link is accepted, then the save fails | reported by the `opus` review, not checked again; re-checked by `sonnet` | confirmed, to consider |
| 8.17 low | `app/.../ModerationView.java:138` | The queue shows "empty" after the last entry of the last page is decided | reported by the `opus` review, not checked again; re-checked by `sonnet` | confirmed, to consider |
| 8.18 low | `app/.../MediaItemUtil.java:17` | A `vimeo.com/<id>` page link is used as the frame address and probably does not play | reported by the `opus` review, not checked again; re-checked by `sonnet`: MediaItemUtil.java:17 frames the stored vimeo.com/<id> URL unchanged; whether Vimeo refuses framing needs a browser or network check | open (needs a run), to consider |
| 8.19 low | `app/.../ModerationView.java:181` | "Reported" shows when the text was written | reported by the `opus` review, not checked again; re-checked by `sonnet` | confirmed, to consider |
| 8.20 medium | `user/.../UserService.java:159`, `SignUpDto.java:15` | A password over 72 bytes passes validation (limit 255) and registration then always fails | read in the code; library behaviour as the agent reported | confirmed, to consider |
| 8.21 medium | `TaxonAssignmentService.java:61`, `TaxonApiController.java:180` | A null element in `categoryIds` or `translations` answers 500 | read in the code | confirmed, to consider |
| 8.22 low | `TaxonAssignmentRepository.java:98` | An empty `categoryIds=` returns nothing instead of everything | reported by the `opus` review, not checked again; re-checked by `sonnet` | confirmed, to consider |
| 8.23 low | `ProviderProfileSaveService.java:50`, `UserDeleteService.java` | A provider profile created during account deletion stays public and blocks the purge (like 8.12) | reported by the `opus` review, not checked again; re-checked by `sonnet` | confirmed, to consider |
| 8.24 low | `AdvertisementSaveService.java:136`, `ProviderProfileSaveService.java:133` | Delete and edit at once can deadlock: the two take rows in opposite order | reported by the `opus` review, not checked again; re-checked by `sonnet`: Opposite lock order is real (AdvertisementSaveService.java:136-139 vs 67-80), but deadlock needs the edit to change assignments or gallery | confirmed, to consider |
| 8.25 high | `mcp/.../RestApiClient.java:33` | An MCP call answered 429 sleeps for the whole `Retry-After` (up to a day) and sends the write again by itself | read in the code; library behaviour as the agent reported | confirmed, to consider |
| 8.26 medium | `mcp/.../RestApiClient.java:33` | No response timeout and 5 parallel REST connections for all MCP users | read in the code; library behaviour as the agent reported | confirmed, to consider |
| 8.27 medium | `SnapshotRestoreService.java:85`, `AdvertisementMediaService.java:55` | A gallery change does not raise the version, so a restore with `If-Match` deletes a photo added meanwhile | read in the code | confirmed, to consider |
| 8.28 medium | `ETagUtil.java:12` | The ETag is only the row version while the body carries media and names: a conditional GET answers 304 with old data | read in the code; library behaviour as the agent reported | confirmed, to consider |
| 8.29 low | `AuditReadService.java:34`, `AuditQueryService.java:47` | History stops at 100 rows silently; an owner gets 403 for an older own snapshot | reported by the `opus` review, not checked again; re-checked by `sonnet` | confirmed, to consider |
| 8.30 low | `SortQueryParser.java:24` | An unknown sort direction is silently ascending | reported by the `opus` review, not checked again; re-checked by `sonnet` | confirmed, to consider |
| 8.31 low | MCP `AdvertisementTools.java`, `ProviderProfileTools.java`, `TaxonTools.java` | Date filters and `locale` that REST has are missing | reported by the `opus` review, not checked again; re-checked by `sonnet`: MCP lists lack date filters but have `locale`; only MCP write tools lack it. Taxons have no date filters | confirmed, to consider |
| 8.32 low | `RestApiClient.java:58`, `AdvertisementMediaTools.java:49` | A malformed `contentType` throws past the tool error handling | reported by the `opus` review, not checked again; re-checked by `sonnet`: RestApiClient.java:58 throws outside ToolResults, but Spring AI's SyncMcpToolMethodCallback turns RuntimeException into an error result | confirmed, to consider |
| 8.33 high | `OverlayFormBinder.java:71` | After a failed save the form no longer counts as changed; closing it loses the text without a question | read in the code; library behaviour as the agent reported | confirmed, to consider |
| 8.34 high | `AbstractEntityOverlay.java:59` | The breadcrumb link to the list closes an edit form without asking and keeps the temporary uploads | read in the code | confirmed, to consider |
| 8.35 medium | `BaseOverlay.java:41`, `:68` | Esc in the history overlay also cancels the form below it | read in the code | confirmed, to consider |
| 8.36 medium | account, provider profile, category and city form handlers | After a save conflict "Discard" keeps the old version, so every next save is refused (8.7 in three more forms) | read in the code | confirmed, to consider |
| 8.37 medium | `FeedbackPanel.java:203`, `FeedbackReplyPanel.java:113` | A review or reply edit in progress is lost when the list rebuilds | read in the code | confirmed, to consider |
| 8.38 medium | `MainView.java:165`, `BaseOverlay.java:29` | An overlay opened from a direct link has no Esc and no scroll lock | read in the code | confirmed, to consider |
| 8.39 medium | `TimeZoneUtil.java:21` | The first page of a session shows times in the server zone | read in the code | confirmed, to consider |
| 8.40 medium | `TimeZoneUtil.java:52` | After sign-in dates can be in another language than the page | read in the code | confirmed, to consider |
| 8.41 medium | `FilterProcessor.java:76`, `SortProcessor.java:66` | The filter bar describes filters and sorting that are not applied yet | read in the code | confirmed, to consider |
| 8.42 low | `FeedbackPanel.java:323` | A version conflict on a review edit cannot be resolved in place | reported by the `opus` review, not checked again; re-checked by `sonnet` | confirmed, to consider |
| 8.43 low | `AdvertisementsView.java:171` | A failed count keeps the overlay from closing | reported by the `opus` review, not checked again; re-checked by `sonnet` | confirmed, to consider |
| 8.44 low | `ModerationView.java:253` | An entry another moderator already handled stays on screen | reported by the `opus` review, not checked again; re-checked by `sonnet` | confirmed, to consider |
| 8.45 low | `TimelineView.java:120` | A failed load looks like an empty Timeline | reported by the `opus` review, not checked again; re-checked by `sonnet` | confirmed, to consider |
| 8.46 low | `SignUpDialog.java:86` | The dialog keeps the typed password after Cancel | reported by the `opus` review, not checked again; re-checked by `sonnet` | confirmed, to consider |
| 8.47 low | `AbstractTaxonManagementView.java:282` | A failed restore shows the delete error text | reported by the `opus` review, not checked again; re-checked by `sonnet` | confirmed, to consider |
| 8.48 low | both query blocks | New or renamed categories and cities appear in filters only after a reload | reported by the `opus` review, not checked again; re-checked by `sonnet` | confirmed, to consider |
| 8.49 low | `QueryDateTimeField.java:56` | Clearing only the date filters by today; may be intended | reported by the `opus` review, not checked again; re-checked by `sonnet` | confirmed, to consider |
| 8.50 low | `AccountNameFormModeHandler.java:96` | A purged user row throws instead of showing a message | reported by the `opus` review, not checked again; re-checked by `sonnet` | confirmed, to consider |

### Node 5: static analysis and the architecture map

SonarQube: quality gate passed, 0 open bugs, vulnerabilities and code smells (from the report files of
the run; hotspots, coverage and duplication not retrieved).

| ID | Where (file:line) | Finding | Evidence | State |
|---|---|---|---|---|
| 5.1 | `docs/architecture/data/architecture-model.json`, `architecture-map.html` | The generated map is behind the backlog and the records changed since its last generation | the freshness check exits 1; re-checked by `sonnet` | confirmed, to consider |
| 5.2 | `docs/architecture/scripts/check-architecture-model-freshness.sh` | The check leaves `.claude/nav/adr-index.md` with its rows reordered, and under low memory reports "stale" instead of failing | seen twice in this run; `find: Cannot allocate memory` in the first; re-checked by `sonnet` | confirmed, to consider |

### Nodes 1 and 9: quality and simplification of `src/main`

Four read-only agents on `opus`, one per module group; duplicates merged. No high finding. Reported by the
review and not checked again; nothing was compiled, line counts are estimates. Class names are unique
enough to search for. Coverage gaps: `I18nKey.java` by search only, starter changelogs and resources not read.

| ID | Where (file:line) | Finding | Evidence | State |
|---|---|---|---|---|
| 1.1 medium | `FeedbackRepository.java:429`, `FeedbackService.java:335`, `FeedbackPort.java:85`, `FeedbackAccessService.java:118` | Four old moderation lists (six repository reads) are dead through five layers, only tests call them; ~120 lines; orchestrator ADR-007 names them | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.2 medium | app `*QueryBlock.java` (six), `I18nKey.java:183` | The same date-range row is built 10 times, 32 keys carry 4 texts; ~110 lines | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.3 medium | app five form handlers, `AbstractFormOverlayModeHandler.java:16` | Save/discard buttons and dirty tracking repeated; `Binder` listener and `setReadOnly` cover it; ~75 lines | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.4 medium | `AttachmentGallery.java:339`, `:381`, `AttachmentMediaService.java:60` | The "upload into an existing entity" branch cannot run; ~25 lines | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.5 medium | `SettingsFormModeHandler.java:73` | Seven settings written out by hand in about ten places; dead null fallbacks; ~55 lines | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.6 medium | `AdvertisementFormOverlayModeHandler.java:164`, `ProviderProfileFormOverlayModeHandler.java:201`, both query blocks | Category and city controls duplicated, already diverged (only one limits the count); ~55 lines | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.7 medium | `AdvertisementOverlay.java:61`, `ProviderProfileCatalogOverlay.java:62` | Deep-link and history code duplicated, with a copy of the private CSS class name; ADR-075 looks out of date; ~40 lines | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.8 medium | `ProviderProfileViewModeHandler.java:216`, `ProviderProfileDeleteUtil.java:20` | Delete flow implemented twice against ADR-075; helper takes 6 positional parameters; ~30 lines | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.9 medium | `AdvertisementsView.java:240`, `ProvidersView.java:165`, two REST controllers | List enrichment composed in each adapter; no list or provider `enrich` in the orchestrator; ~15 lines | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.10 medium | `MainView.java:81` | Six tabs registered by hand into three parallel maps; ~30 lines | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.11 medium | `AdvertisementsView.java:160`, `UserView.java:149`, `AbstractTaxonManagementView.java:118` | Refresh button and change check repeated, already diverged; ~25 lines | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.12 medium | `ui/dto/CityEditDto.java`, `CategoryEditDto.java` | Identical classes force generics and duplicate accessors; ~60 lines; ADR-085 | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.13 medium | `ApiExceptionHandler.java:46`, `:71` | Nine handlers with two bodies; one `@ExceptionHandler` per status with a class list; ~35 lines | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.14 medium | `DelegatedWriteAuthorizationManager.java:17` | `AuthorizationManagers.allOf/anyOf/not` provide it; ~30 lines; security rule, keep every test case | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.15 medium | `ActorLookupService.java:21`, `UserProfileService.java:32` | A mandatory port treated as optional, two services for the same user reads; ~20 lines | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.16 medium | `ProviderProfileSaveService.java:80` | The SUPPORT role rule is enforced by catching any `IllegalStateException` | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.17 medium | `UserApiController.java:107`, `UserProfileService.java:105` | The user-list rights check sits in the controller; the service checks nothing (also a security matter) | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.18 medium | `AuditDomainHook.java:20`, `AuditDomainHookImpl.java:27` | Two hook methods are never called and the third needs no hook; audit ADR-002/003/011 are out of date; ~65 lines | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.19 medium | `AttachmentAuditPort.java:15` | Second port with a single consumer that already holds `AttachmentPort`; ~45 lines; ADR-026 | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.20 medium | `FeedbackService.java:98`, `:192`, `FeedbackRepository.java:270` | Feedback save rebuilds objects to pass an id and has a branch only tests reach; ~40 lines | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.21 medium | `FeedbackService.java:245`-`:328` | Moderation of feedback and of replies written twice; ~35 lines | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.22 medium | `AuditReadService.java:105`, `AuditLogRepository.java:113` | Previous snapshot computed in SQL and again in Java; ~18 lines; audit ADR-021 | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.23 medium | `AuditAutoConfiguration.java:50`, `AttachmentAutoConfiguration.java:57` | Register a scheduled cleanup without `@EnableScheduling`; it runs only because another module enables it | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.24 medium | `FeedbackRepository.java:181`, `:194`, `:511` | Moderation filter built from raw strings against the query-lib rule; ~20 lines | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.25 medium | `FeedbackRepository.java` | 563 lines hold three subjects over five tables | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.26 low | `TaxonLookupService.java:43`, `ActorIdentityService.java:25`, `AuthorizationService.java:70` | Methods without production callers; ~14 lines; ADR-007 | reported; re-checked by `sonnet`: TaxonLookupService.findById and ActorIdentityService.link lack production callers; canEditRole(id) has one, requireCanEditRole(id) (AuthorizationService.java:100), itself test-only | confirmed, to consider |
| 1.27 low | `UserProfileService.java:75` | Six copies of one page-size rule; ~23 lines | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.28 low | REST controllers | "Load, enrich, set ETag" repeated; ~15 lines | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.29 low | seven places in orchestrator and REST | "Provider profile or not found" written seven times, wording differs | reported; re-checked by `sonnet`: At least eight places, not seven: four in orchestrator, three in FeedbackApiController (:74,:95,:217), one in ProviderProfileApiController:130; wording differs | confirmed, to consider |
| 1.30 low | `MCP ToolResults.java:84` | Write results carry an always empty `location`, and tool texts apologise for it | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.31 low | `RestApiClient.java:48` | Positional nulls at the call sites | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.32 low | MCP `*Tools.java` | Shared sentences copied about 15 times instead of `ToolDescriptions` | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.33 low | `SitemapService.java:43`, `:65` | Two entry builders and paging loops; ~12 lines | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.34 low | `ProviderProfileSaveService.java:90`, `:153` | Profile snapshot built two ways; `orElse(null)` in intermediate code | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.35 low | `AuditApiController.java:54`, `ModerationApiController.java:59` | Default sort applied by hand beside the `SortQueryParser` overload | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.36 low | `ETagUtil.java:16` | Parser and its only caller can be one method | reported; re-checked by `sonnet`: parseIfMatch has one production caller, ETagUtil.java:18, but ETagUtilTest.java:13-19 also calls it directly, so merging changes tests | confirmed, to consider |
| 1.37 low | controllers, `TaxonCatalogService.java:55`, `AccountOverlay.java:130`, `AdvertisementOverlay.java:109` | Missing `@NonNull` on public parameters and missing section headers | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.38 low | orchestrator, REST and eight starter `pom.xml` | Unused `org.jetbrains` dependency; ~60 lines | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.39 low | `FeedbackSnapshotDto.java:22`, `FeedbackCommentSnapshotDto.java:22` | Identical snapshot records; ~20 lines | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.40 low | `AdvertisementSnapshotDto.java:58`, `ProviderProfileSnapshotDto.java:63` | Category and city diff code copied; ~18 lines | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.41 low | `ValidRangeValidator.java:67`, ten `@ValidRange` | Every `message` is ignored; hand-written logger | reported; re-checked by `sonnet`: Eleven @ValidRange uses, not ten; ValidRangeValidator builds its own message, ignoring each annotation's message, and declares its logger by hand | confirmed, to consider |
| 1.42 low | `integration-tests` `*ServiceTestSupport`, nine utility classes | Wrappers of a constructor and hand-written private constructors; ~53 lines | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.43 low | `platform-commons/core/AuthServer*.java` | Six auth constant holders sit in `core`, five with one constant; ~30 lines | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.44 low | eight DTOs, 14 entities | `@FieldNameConstants` whose `Fields` nobody uses; `FeedbackRating` is referenced nowhere; ~70 lines | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.45 low | `FeedbackDto.java:26`, `FeedbackCommentDto.java:23`, `FeedbackService.java:407` | Edit window computed three times, the boundary differs | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.46 low | `RateLimiter.java:46`, `TooManyAttemptsException.java:11`, `ComponentFactory.java:32` | Alias and test-only members; ~15 lines; ADR-006 | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.47 low | `AuditActivityEnrichHook.java:21` | A "hook" the starter never calls; audit ADR-011 put it there | reported; re-checked by `sonnet`: The starter does call the hook (AuditReadService.java:49-71); only getMediaStateForSnapshot (line 21) is called by orchestrator alone | confirmed, to consider |
| 1.48 low | `JsonScenarioUtils.java:9`, `ExercisedOperations.java:16` | Small duplication in test helpers | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.49 low | `AttachmentMediaContentType.java:15`, `ProviderProfileSnapshotDto.java:41`, `TaxonFilterDto.java:43` | Members only one module or only tests need, in the shared kernel | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.50 low | `UserSettingsDto.java:21`, `:51` | Defaults stated twice; changing it affects stored JSON | reported; re-checked by `sonnet`: Five of seven page sizes are stated twice (@Builder.Default and defaultSettings); adsPageSize and usersPageSize only once (UserSettingsDto.java) | confirmed, to consider |
| 1.51 low | `AuditDomainHook.java:16`, `CurrentActorHook.java:8` | Javadoc contradicts the wiring and is published into the SPI map | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.52 low | `FeedbackPanel.java:307` | 6 positional parameters, visibility switch three times; ~20 lines | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.53 low | `CustomSort.java:53` | Re-implements `Sort.equals`; ~17 lines | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.54 low | `QueryStatusBar.java:34` | Configurable labels always default; ~18 lines | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.55 low | `MarketplaceUiConfiguration.java:25` | Component scan and bean registered twice; ~8 lines | reported; re-checked by `sonnet`: The scan at MarketplaceUiConfiguration.java:25 repeats the application's; ValidationService is declared twice (@Service and @Bean) but registered once | confirmed, to consider |
| 1.56 low | `I18nKey.java:37`, `:176`, `:345` | Unused keys; keep the `login.*` texts, the HTML template uses them | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.57 low | `AccessEvaluator.java:35`, `:49` | Methods kept alive only by tests | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.58 low | `DialogLayout.java:12`, `BaseDialog.java:8` | Empty slot and empty method, confirm footer duplicated; ~25 lines | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.59 low | `ChipRowUtil.java:15`, `TaxonChipRowUtil.java` | Two builders of one chip row | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.60 low | `RoleChecker.java`, `OwnershipChecker.java` | Two beans for field comparisons; ~35 lines | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.61 low | seven cleanup registrations | Same registration seven times, two jobs log twice; ~35 lines | reported; re-checked by `sonnet`: Seven registrations confirmed; three jobs log redundantly: advertisement and contact fully, user repeats the finish line (UserCleanupService.java:34) | confirmed, to consider |
| 1.62 low | `AttachmentRepository.java:215`, `AttachmentSnapshotService.java:37` | Methods used by tests only; ~24 lines | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.63 low | attachment cleanup, service, validator | Repeated delete loops and `closeQuietly`; ~33 lines | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.64 low | `DefaultTaxonPort.java:225`, `TaxonService.java:171` | Private copy of a shared DTO, hand-built snapshots, raw locale literals; ~30 lines | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.65 low | `001-taxon.xml:20`, `DefaultTaxonPort.java:147` | `Taxon.code` is never set in production; check REST clients first | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.66 low | `UserPrincipal.java:30` | Overrides four `UserDetails` defaults; ~20 lines | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.67 low | `DefaultAuditPort.java:36`, `AuditReadService.java:57` | Four identical methods, uneven layering; ~22 lines | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.68 low | `AttachmentSnapshotRepository.java:117`, set reads in six repositories | Hand-written array and set handling; ~25 lines | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.69 low | `UserRepository.java:91`, `ProviderProfileRepository.java:131` | Column lists repeated, a finished ORDER BY clause edited as text | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.70 low | `AuthServerProperties.java:28`, `CimdRegisteredClientRepository.java:80` | Repetition; `ApiKeyHasher` also hashes refresh tokens | reported; re-checked by `sonnet` | confirmed, to consider |
| 1.71 low | `DefaultAttachmentPort`, taxon and feedback `*CrudRepository`, `UserPreferencesRepository.java:45` | Naming, visibility and nullable-return conventions | reported; re-checked by `sonnet`: Public CrudRepositories in taxon/feedback and nullable findLocaleByActorId confirmed; the Default*Port name is allowed by platform-commons.md:134 | confirmed, to consider |

Suspicions, not proven (each `/deep-research` needs the owner's yes):

- 9.1 one generic bean for the 37 UI factory beans (~150 lines, ADR-058 asks for one per binder type) — re-check: rejected, About 36 factory beans found; platform-commons ADR-006 explicitly rejects one generic InjectionPoint-resolved factory, requiring a typed bean each
- 9.2 the MCP library's `securityValidator` instead of `McpOriginFilter` — re-check: rejected, McpOriginFilter already uses the SDK validator; autoconfiguration accepts none, and the MCP ADR rejects an own provider bean (marketplace-app/DECISIONS.md, Rejected alternatives)
- 9.3 a field table per snapshot instead of `diff` plus `allFields` (~40 lines) — re-check: confirmed
- 9.4 `@EnableJdbcRepositories` points at a package that does not exist — re-check: confirmed
- 9.5 a composed annotation for the 30 repeated 429 responses — re-check: confirmed
- 9.6 `SqlFilterBinding`, `OffsetPageable`, `AttachmentGalleryService.FormHandle` as one-use abstractions — re-check: corrected, All three have one implementation or use, but OffsetPageable (used at UserService.java:91) provides arbitrary offsets PageRequest cannot
- 9.7 24 copies of the timestamp conversion — re-check: confirmed
- 9.8 17 dependencies in the advertisement form handler — re-check: confirmed

### Node 6.1: documentation claims against code

`/sync-docs --full-audit` steps A1 to A3 and A5 over `DECISIONS.md`, `README.md`, `.claude/rules`,
`CLAUDE.md` and `INFRASTRUCTURE.md`: 16 agents on `haiku` reported 131 differences, a `sonnet`
agent re-checked 55 of them (5 rejected). Nothing was edited.

| ID | Where (file:line) | Finding | Evidence | State |
|---|---|---|---|---|
| 6.1 high | `marketplace-app/DECISIONS.md:3761` | ProviderProfileCatalogOverlay extends AbstractEntityOverlay<ProviderProfileFormOverlayModeHandler>, not BaseOverlay. | confirmed by a `sonnet` check | confirmed, to consider |
| 6.2 high | `marketplace-app/DECISIONS.md:3764` | Catalog overlay is not view-only: its view handler has an Edit button and the overlay has a form handler. | confirmed by a `sonnet` check | confirmed, to consider |
| 6.3 medium | `.claude/rules/java-class-patterns.md:59` | Signature is OrderByBuilder.build(Sort, List<SortField>), no aliasMap. | confirmed by a `sonnet` check | confirmed, to consider |
| 6.4 medium | `.claude/rules/taxon-spring-boot-starter.md:48` | replaceAssignments is also reached from provider-profile save/delete and advertisement restore, not only advertisement save/delete. | confirmed by a `sonnet` check | confirmed, to consider |
| 6.5 medium | `audit-spring-boot-starter/DECISIONS.md:87` | Says getSnapshotContent(Long, EntityType, Class); AuditPort takes (EntityType, entityId, snapshotId, Class). | confirmed by a `sonnet` check | confirmed, to consider |
| 6.6 medium | `docs/architecture/scripts/DECISIONS.md:1112` | Says bounded-contexts.md is kept (also :1181); the file was deleted. | confirmed by a `sonnet` check | confirmed, to consider |
| 6.7 medium | `docs/architecture/scripts/DECISIONS.md:1228` | unit-tests.sh is gone; metrics export runs only with build-and-test --archunit-metrics. | confirmed by a `sonnet` check | confirmed, to consider |
| 6.8 medium | `docs/architecture/scripts/DECISIONS.md:766` | Status calls rename/link decisions current; bounded-contexts.md no longer exists. | confirmed by a `sonnet` check | confirmed, to consider |
| 6.9 medium | `integration-tests/DECISIONS.md:288` | UserService.applyUserRestore/restoreToSnapshot do not exist; restore is orchestrator SnapshotRestoreService. | confirmed by a `sonnet` check | confirmed, to consider |
| 6.10 medium | `integration-tests/DECISIONS.md:76` | Says level 2 is only a placeholder; level2/orchestrator and level2/restapi hold many tests. | confirmed by a `sonnet` check | confirmed, to consider |
| 6.11 medium | `integration-tests/README.md:374` | Test renamed; an absent taxon starter now throws and queries nothing, not a null predicate. | confirmed by a `sonnet` check | confirmed, to consider |
| 6.12 medium | `integration-tests/README.md:377` | count() likewise refuses with an exception; listed test name does not exist. | confirmed by a `sonnet` check | confirmed, to consider |
| 6.13 medium | `marketplace-app/DECISIONS.md:1935` | handleSave catches StaleWriteException, not OptimisticLockingFailureException. | confirmed by a `sonnet` check | confirmed, to consider |
| 6.14 medium | `marketplace-app/DECISIONS.md:2406` | UserPickerField calls orchestrator UserProfileService.getFilteredByOffset, not UserPort. | confirmed by a `sonnet` check | confirmed, to consider |
| 6.15 medium | `marketplace-app/DECISIONS.md:2684` | delete(userId, actingUserId) is on UserAccountPort; UserPort has no delete. | confirmed by a `sonnet` check | confirmed, to consider |
| 6.16 medium | `marketplace-app/DECISIONS.md:3541` | 01-user-schema.xml has no validCheckSum; no changelog in the repo has one. | confirmed by a `sonnet` check | confirmed, to consider |

Low, confirmed by the re-check (document and lines; to consider as one documentation sweep):

- 6.17 (1) `.claude/rules/audit-spring-boot-starter.md`: 29
- 6.18 (1) `.claude/rules/taxon-spring-boot-starter.md`: 56
- 6.19 (17) `docs/architecture/scripts/DECISIONS.md`: 273, 308, 727, 780, 168, 933, 923, 1306, 1317, 1350, 1673, 1663, 617, 715, 84, 941, 1747
- 6.20 (1) `integration-tests/README.md`: 375
- 6.21 (7) `marketplace-app/DECISIONS.md`: 974, 2831, 826, 1177, 2751, 2291, 3504
- 6.22 (2) `platform-commons/DECISIONS.md`: 339, 823
- 6.23 (1) `query-lib/DECISIONS.md`: 100
- 6.24 (1) `scripts/DECISIONS.md`: 13
- 6.25 (1) `scripts/activity-monitor/README.md`: 26
- 6.26 (1) `scripts/sonar/DECISIONS.md`: 44
- 6.27 (1) `taxon-spring-boot-starter/DECISIONS.md`: 139

Low, reported by `haiku`, re-checked by `sonnet` (84 items: 78 confirmed, the rest below):

- 6.28 (2) `.claude/DECISIONS.md`: 152, 78
- 6.29 (1) `.claude/rules/comments-and-docs.md`: 48-49
- 6.30 (1) `.claude/rules/marketplace-app.md`: 126
- 6.31 (1) `README.md`: 9
- 6.32 (2) `audit-spring-boot-starter/DECISIONS.md`: 416, 96
- 6.33 (2) `ci/DECISIONS.md`: 403, 189-208 (ADR-012 Decision)
- 6.34 (27) `docs/architecture/scripts/DECISIONS.md`: 274, 304, 356, 447, 451, 453, 481, 496, 560, 620, 730, 751, 792-793, 168, 816-819, 83-84, 920, 915, 927, 993, 1208, 1247, 1254, 1342, 1658-1659, 1694-1697, 1531-1533
- 6.35 (1) `integration-tests/DECISIONS.md`: 25
- 6.36 (1) `integration-tests/README.md`: 378
- 6.37 (22) `marketplace-app/DECISIONS.md`: 966-967, 897, 1037-1040, 1559, 1679, 1776, 1247, 1329-1330, 909, 2408, 2581, 2744, 2349, 1863, 2434, 2561, 2610, 2637, 2848-2849, 2816, 2935-2937, 3674-3679
- 6.38 (1) `marketplace-app/DECISIONS.md:2590 and `: 2595
- 6.39 (1) `marketplace-orchestrator/DECISIONS.md`: 458
- 6.40 (6) `platform-commons/DECISIONS.md`: 868-869, 708, 438, 477, 546, 849
- 6.41 (1) `query-lib/DECISIONS.md`: 13
- 6.42 (2) `scripts/DECISIONS.md`: 307-309, 401-412
- 6.43 (1) `scripts/DECISIONS.md:225 and `: 260
- 6.44 (6) `scripts/ci/DECISIONS.md`: 700, 702, 705, 481, 496, 550
- 6.45 (2) `scripts/sonar/DECISIONS.md`: 39, 173
- 6.46 (2) `taxon-spring-boot-starter/DECISIONS.md`: 67, 114

Rejected or corrected by the second re-check:

- 6.28 .claude/DECISIONS.md:78: rejected, Orchestrator step 4 groups verification candidates by file (.claude/agents/review/deep-review-orchestrator.md, step 4), which is the cited same-file fusion
- 6.33 ci/DECISIONS.md:403: rejected, ADR-009 exists in scripts/ci/DECISIONS.md:582 and replaces progress.txt polling; the file is scripts/ci, not ci
- 6.34 docs/architecture/scripts/DECISIONS.md:920: corrected, Function is javadoc_purpose_for, defined in model/code-signals.sh:34 (not spi-map.sh); spi_javadoc_purpose_for is gone
- 6.35 integration-tests/DECISIONS.md:25: corrected, Path `integration-tests/support/` is at line 20, not 25; class is under integration-tests/src/main/java/org/ost/integrationtests/support/
- 6.37 marketplace-app/DECISIONS.md:966-967: corrected, No SORT_FIELDS; TaxonRepository.java:131-142 sortFields also includes name; Status:909 already marks the Taxon portion reversed
- 6.40 platform-commons/DECISIONS.md:708: corrected, Three JSONB columns is still correct; only the four-DTO list is stale, as seven snapshot DTOs exist (AuditableSnapshot.java:22-30)

Rejected by the re-check: `platform-commons/DECISIONS.md:907` (cityTaxonId filter is live: ProviderProfileService:55-59 reads it for the taxon predicate; "column gone" means the DB column); `scripts/ci/DECISIONS.md:403` (ADR-009 exists in the same file (line 582) and is exactly the progress.txt replacement); `INFRASTRUCTURE.md:224` (Variable is live: UserService:82 reads marketplace.registration.max-per-hour; the auth 20/hour limit covers OAuth client registration only); `.claude/rules/taxon-spring-boot-starter.md:43` (TaxonManagementOverlay.java exists in marketplace-app/.../referencedata/overlay/); `audit-spring-boot-starter/DECISIONS.md:56` (entity-activity-* classes are current: AuditActivityPanel, AuditActivityRowRenderer and entity-activity.css use them).

Operational notes aggregate (124 task files; lower bounds, prose values excluded): review tokens
21.8M (43 tasks), research 7.2M (27), verification 20.3M (27); context loading matched 26 of 33;
flows matched 52 of 62; Haiku rework 62 corrections in 473 dispatches. 40 files miss
`haiku_decomposition_used`, and `improvement-138` has an unparsed block.

### Node 13: database review

Wave 5: one agent on `opus` for the database; the node 8 rows from 8.20 come from three more agents (domain starters,
REST and MCP, Vaadin). Nothing was run or reproduced.

| ID | Where (file:line) | Finding | Evidence | State |
|---|---|---|---|---|
| 13.1 medium | `AuditReadService.java:105`, `AuditLogRepository.java:118` | A non-privileged user's history shows other people's changes as their own; the 100-row cap does the same for everyone (found by three agents) | read in the code | confirmed, to consider |
| 13.2 medium | `AuditLogRepository.java:99` | The age purge removes the only or previous state of a live entity: versions renumber, a later diff shows everything as new | read in the code | confirmed, to consider |
| 13.3 medium | `01-auth-schema.xml:75` | No index for any token lookup; every refresh scans the table | read in the code | confirmed, to consider |
| 13.4 medium | `01-audit-schema.xml:35`, `01-attachment-schema.xml:71` | "Newest or previous by id" queries do not match the indexes, which order by `created_at` | read in the code | confirmed, to consider |
| 13.5 low | `FeedbackRepository.java:154` | The moderation queue reads all reviews and replies; no index on the status | reported by the `opus` review, not checked again; re-checked by `sonnet` | confirmed, to consider |
| 13.6 medium | `HtmlSanitizer.java:18` | Sanitized text can outgrow `VARCHAR(20000)` and the save answers 500 (two agents) | read in the code | confirmed, to consider |
| 13.7 low | `TaxonApiController.java:198`, `AdvertisementMediaApiController` | A long locale or file name answers 500; an unsupported locale is stored for good | reported by the `opus` review, not checked again; re-checked by `sonnet` | confirmed, to consider |
| 13.8 low | `SqlCondition` `like()`, `TextNormalizationUtil` | A NUL character probably answers 500, also for anonymous callers | reported by the `opus` review, not checked again; re-checked by `sonnet`: No NUL stripping before ILIKE (SqlCondition.java:28-35); the 500 needs a run against PostgreSQL through the servlet container | open (needs a run), to consider |
| 13.9 low | `UserRepository.java:158` | A deleted account can still be edited, with no audit row (soft delete does not raise the version) | reported by the `opus` review, not checked again; re-checked by `sonnet`: UserService.java:101-113: only a race with role=ADMIN (no lock) edits a just-deleted account unaudited; later edits fail at line 104 | confirmed, to consider |
| 13.10 low | feedback, advertisement, profile schemas | Enum values and the 1-5 rating have no CHECK | reported by the `opus` review, not checked again; re-checked by `sonnet` | confirmed, to consider |
| 13.11 low | `contact_view`, `attachment_snapshot`, `oauth2_refresh_token_use`, `fk_user_deleted_by` | Nightly purges and the user self-reference have no index | reported by the `opus` review, not checked again; re-checked by `sonnet` | confirmed, to consider |
| 13.12 low | `AuthorizationServerCleanupRepository.java:35` | Consent rows of deleted users are never removed | reported by the `opus` review, not checked again; re-checked by `sonnet` | confirmed, to consider |
| 13.13 low | `SitemapService.java:65` | The site map loads full descriptions with OFFSET paging | reported by the `opus` review, not checked again; re-checked by `sonnet` | confirmed, to consider |

### Node 4: optimisation proposals

Measured from the logs of past local runs (2026-12-23, 4 cores) and file sizes; no build or test was run
for this. The benefit column is an expectation, not a measurement.

| ID | Proposal (command) | Measured cost now | Expected benefit | State |
|---|---|---|---|---|
| 4.1 | A local Sonar run reuses the coverage of a finished test run through `SONAR_JACOCO_FROM`, as CI already does (`/new-task`) | standalone Sonar took 23m48s, of which 21m43s rebuilt and re-ran the tests; the scan was 2m5s | up to about 20 minutes per local full check; the reports must be newer than the code | open, to consider |
| 4.2 | Share Spring contexts between integration tests and drop `@DirtiesContext` where it is not needed (`/new-task`) | integration tests 10m25s; 46 context starts; 10 classes with `@DirtiesContext`; slowest class 69s | unknown until one class is tried; the largest single part of build and test (15m23s) | open, to consider |
| 4.3 | Shorten the always-loaded instructions (`/tighten-ai .claude/rules.md`) | `CLAUDE.md` and `.claude/rules.md` are 39.7 KB in every session, and `rules.md` (27 KB) asks to be re-read at every command | fewer tokens in every session and re-read | open, to consider |
| 4.4 | Shorten the two largest path-loaded rule files (`/tighten-ai`) | `scripts.md` 34.8 KB, `marketplace-orchestrator.md` 32.3 KB | fewer tokens whenever scripts or the orchestrator are touched | open, to consider |
| 4.5 | Bulk reading on `haiku`, re-check on `sonnet`, judgment only on `opus` | node 6.1: 2.6M `haiku` and 0.16M `sonnet` tokens, 5 of 55 re-checked findings false; past tasks average 506k review and 753k verification tokens | cheaper reviews and audits; low findings stay unproven without the re-check | open, to consider |
| 4.6 | Remove unneeded code from the findings of nodes 1 and 9, largest first: 1.1, 1.2, 1.3 (`/new-task`) | about 1 500 lines of 40 500 are removable by the estimates; the first three hold about 300 | less code to read and test | open, to consider |
| 4.7 | `/deep-research` on one suspicion only: a generic bean for the 37 UI factory beans | about 150 lines; ADR-058 asks for one bean per binder type | decides whether 150 lines can go; the other suspicions are under 40 lines each and can be checked by reading | rejected (9.1: platform-commons ADR-006 rejects one generic factory) |

No proposal for the Playwright run: 99 tests take 14.1 minutes with 2 workers, the slowest 57s, and
`.claude/rules/playwright.md` records that more workers did not help on 4 cores. Permission prompts and
loaded skills were not measured (`/fewer-permission-prompts`, `/doctor`, `/skill-doctor` stay with the
owner).

## Grouping of the findings

Never reviewed, so no group covers it: most Java tests; about two thirds of the main Java files had no
security read (node 7); Docker images and transitive dependencies; `I18nKey.java` and starter changelogs
only searched; comments and file headers (node 6.2, skipped). No runtime finding was reproduced, and every finding was
re-checked by reading except those in state `open (needs a run)`. Rejected and grouped nowhere: 3.31 and
the five differences listed at the end of node 6.1.

Sorted by harm, not by number of findings. "Confirmed" counts entries of the finding tables (a low
documentation entry is one document, the number in brackets there is its items). Size is the work of the
fix. The owner fills the last column; then the State of each finding follows its group.

| Group | Subject | Findings | Confirmed | Size | Priority, tier | Recorded decision or closed task | Open task | Proposal | Owner's decision and reason |
|---|---|---|---|---|---|---|---|---|---|
| G1 | Media can be lost or restored wrongly | 8.1, 8.2, 8.5, 8.6 | 4 of 4 | medium | Top 🟡 | ADR-108 (app) restores photos by moment of deletion | 021, 172 | new task | |
| G2 | Vulnerable Spring Boot and Vaadin versions | 10.1, 10.2 | 2 of 2 | small | Top 🟡 | none found | — | new task | |
| G3 | Tests that pass while the product is broken | 2.8-2.12, 2.16-2.19, 2.24 | 10 of 10 | medium | Top 🟡 | none found | 283 | add to 283 | |
| G4 | Scripts that destroy data or report false success | 2.3-2.7, 2.13-2.15, 2.20, 5.2 | 10 of 10 | medium | Top 🟡 | ADR-004 (sonar) makes `--no-gate` the opt-out of the gate only | — | new task | |
| G5 | Edits that lose text or block the form | 8.7, 8.10, 8.17, 8.19, 8.33-8.37, 8.42 | 10 of 10 | large | Top 🟡 | none found | 276 (near 8.17) | new task | |
| G26 | MCP calls repeat by themselves and never time out | 8.25, 8.26 | 2 of 2 | small | Top 🟡 | ADR-092 (app) does not expect a retry | — | new task | |
| G27 | History shows wrong authors and loses its baseline | 13.1, 13.2, 8.29 | 3 of 3 | medium | Top 🟡 | audit ADR-021 and ADR-020; the fix changes ADR-021 | — | new task | |
| G6 | Limits and body size at the anonymous edge (MCP, REST) | 7.1, 7.3, 7.4, 7.7 | 4 of 4 | medium | Before public launch 🟡 | ADR-026, ADR-027, ADR-102 (app) | 270 (near) | new task | |
| G7 | Moderation can be abused or undone by a race | 7.2, 8.3 | 2 of 2 | small | Before public launch 🟡 | hiding on one flag is intended (finding 7.2); ADR-095 (app) for the race | — | new task | |
| G8 | Privacy and access rules | 7.5, 7.6, 7.8, 7.9, 7.12, 7.14, 1.16, 1.17 | 8 of 8 | medium | Before public launch 🟡 | 7.6 is a recorded trade-off; ADR-098 (app) for actuator | — | new task; 7.5, 7.6, 7.8 need the owner's product choice | |
| G9 | Sign-in server robustness | 8.9, 8.11, 8.14, 8.15, 7.13 | 5 of 5 | medium | Before public launch 🟡 | ADR-105 (app) | — | new task | |
| G10 | Deployment secrets and old infrastructure versions | 7.11, 10.3-10.6 | 5 of 5 | medium | Before public launch 🟡 | none found | — | new task | |
| G28 | Valid-looking input ends in 500 | 8.20, 8.21, 8.32, 13.6-13.8 | 5 of 6 | medium | Before public launch 🟡 | none found | 282 (near 13.6) | new task | |
| G29 | Missing database indexes | 13.3-13.5, 13.11, 13.13 | 5 of 5 | medium | Before public launch 🟡 | orchestrator ADR-011, audit ADR-020 | 003, 021 | new task | |
| G11 | Uploads: limits, parallel calls, long links | 7.10, 8.4, 8.8, 8.16, 8.18, 8.27 | 5 of 6 | medium | Later 🟡 | ADR-095 (app) gives the locking pattern; closed task 196 set size caps | 017, 021 | new task; storage cap to 017 | |
| G12 | Races on deletion, editing and promotion | 8.12, 8.13, 8.23, 8.24, 13.9 | 5 of 5 | small | Later 🟡 | ADR-095 (app) | — | new task | |
| G31 | UI display and small behaviour | 8.38-8.41, 8.43-8.50 | 12 of 12 | medium | Later 🟡 | ADR-059, ADR-067 (app) for overlays | 276 | new task | |
| G32 | REST and MCP contract gaps | 8.22, 8.28, 8.30, 8.31 | 4 of 4 | small | Later 🟢 | none found | 260 (near) | new task | |
| G30 | Schema constraints and leftover rows | 13.10, 13.12 | 2 of 2 | small | Later 🟢 | none found | — | new task | |
| G13 | AI rules that contradict each other or are stale | 3.1-3.4, 3.10-3.19, 3.24-3.29 | 19 of 19 (rejected: 3.11) | medium | Top 🟡 | none found | 248 | add to 248 | |
| G14 | AI hooks and approval gate | 3.5, 3.6, 3.22, 3.23 | 4 of 4 | medium | Top 🟢 | none found | 215 | add to 215 | |
| G15 | AI context load and duplication (with 4.3-4.5) | 3.7-3.9, 3.20, 3.21, 3.30 | 6 of 6 | medium | Later 🔵 | 3.21 is the owner's deliberate rule | 248, 273 | add to 248 | |
| G16 | Documentation that differs from the code | 6.1-6.46, 5.1 | 47 of 47 | medium | Later 🟢 | `.claude/rules/adr.md` governs record edits | — | correct in this task | |
| G17 | Code that need not exist | 1.1, 1.4, 1.26, 1.38, 1.44, 1.46, 1.49, 1.53-1.57, 1.62, 1.65, 1.66 (4.6) | 15 of 15 | medium | Later 🟢 | orchestrator ADR-007 names 1.1 and 1.26; platform-commons ADR-006 names a member of 1.46 | 226 | new task | |
| G18 | Feedback domain clean-up | 1.20, 1.21, 1.24, 1.25, 1.39, 1.45 (4.6) | 6 of 6 | medium | Later 🔵 | orchestrator ADR-011 (moderation queue) | — | new task | |
| G19 | Audit and attachment contracts, cleanup jobs | 1.18, 1.19, 1.22, 1.23, 1.47, 1.51, 1.61, 1.63, 1.67, 1.68 | 10 of 10 | medium | Later 🔵 | goes against audit ADR-021 (1.22) and audit ADR-011 (1.47); touches platform-commons ADR-023, ADR-026 | — | new task | |
| G20 | Duplication in orchestrator, REST and MCP | 1.9, 1.13-1.15, 1.27-1.36 | 14 of 14 | medium | Later 🔵 | ADR-092 (app) keeps MCP a separate module; ADR-093 | — | new task | |
| G21 | Duplication in the UI | 1.2, 1.3, 1.5-1.8, 1.10-1.12, 1.52, 1.58, 1.59 (4.6) | 12 of 12 | large | Nice to have 🔵 | 1.12 goes against ADR-065 (kept by ADR-085); 1.7, 1.8 follow ADR-075; closed tasks 111, 200, 208 | 055 | add to 055 | |
| G22 | Small conventions | 1.37, 1.40-1.43, 1.48, 1.50, 1.60, 1.64, 1.69-1.71 | 12 of 12 | medium | Nice to have 🟢 | none found | — | new task, or reject | |
| G23 | Shell script warnings and stray script issues | 2.1, 2.2, 2.21-2.23, 2.25 | 5 of 6 | small | Nice to have 🟢 | none found | — | new task, or reject | |
| G24 | Faster local checks (4.1, 4.2) | 4.1, 4.2 | measured | medium | Top 🟢 | CI already imports coverage (ADR-016, scripts/ci); no closed task on 4.2 | — | new task | |
| G25 | Suspicions (with 4.7) | 9.1-9.8 | 6 of 6 (rejected: 9.1, 9.2) | small | Idea — | 9.1 goes against ADR-058 item 3 | — | reject 9.1 and 9.2; the rest join G17 or G20 | |

### Open backlog tasks

Judged from the title, the "When" line and whether the files each task names still exist; the tasks were
not re-verified against the code.

| Task | Verdict | Overlaps | Proposal |
|---|---|---|---|
| 017 | valid | G11 | take with G11 |
| 021 | valid; 8.5 shows that its unique URL would be wrong | G1, G11 | correct the item before it is taken |
| 055 | names 8 files that no longer exist | G21 | refresh when G21 is added |
| 112 | names 3 files that no longer exist | — | check before it is taken |
| 129 | names 1 file that no longer exists | — | refresh when taken |
| 172 | valid | G1 | keep separate |
| 215 | valid | G14 | add G14 |
| 226 | valid | G17 | take with G17 |
| 248 | valid | G13, G15 | add G13, G15 |
| 259 | names 3 files that are not in the repository, possibly library or planned classes | — | check before it is taken |
| 270 | valid | near G6 | keep separate |
| 273 | idea | near G15 | keep |
| 276 | valid | near G5 | keep separate |
| 283 | valid collector | G3 | add G3 |
| 003, 028, 036, 039, 053, 096, 100, 116, 118, 142, 185, 191, 237, 258, 260, 271, 272, 275, 282, goal-001 | nothing found against them | — | keep |
| 133, 223 | collectors, only read | — | untouched |

## Node 14: readability and structure of the JUnit and integration tests (proposed, not approved)

Goal (owner): tests that follow DRY and KISS, read easily and are well structured; libraries that make
them clearer; documentation generated from them that a person can read; better `/reduce-code` and
`/deep-review` commands. Inside tests DRY applies to how a test does things; what it does stays explicit
(`docs/best-practices.md`, "DAMP over strict DRY inside test code").

Measured 2026-12-24: 342 test files, 51 593 lines, 28 895 of them in `integration-tests`; no
`@DisplayName` and no `@Nested`; `@ParameterizedTest` in 36 files; AssertJ is the main assertion style.

### 14.1 Research (the step to approve)

- Run: `/deep-research`, one `deep-researcher` (`opus`) with its own `haiku` helpers.
- Brief, goal: the test standard for this project — structure and naming, shared fixtures, what to
  deduplicate and what to keep explicit, judged on sampled real tests; candidate libraries for
  readability and for living documentation are one part of it.
- Brief, where to look: the tests of all modules, `docs/best-practices.md`, `.claude/rules.md`, the
  rules of the modules that hold tests (`integration-tests.md` among them), the decision records.
- Brief, comparison criteria: cost; effect on the Surefire XML that the architecture map reads
  (`docs/architecture/scripts/model/metrics.sh`), JaCoCo, Sonar and CI. Baseline without new
  dependencies: `@DisplayName`, `@Nested`, a default name generator (Surefire needs extra configuration
  to put these names into its reports). Precedent to compare with: the Playwright scenario report.
- Output: all of it under a new subsection here (`### 14.1 result`): the plan for people, the plan for
  executors, notes and sources. The description of this task is not replaced. Other writes:
  `backlog/research/<topic>/` (removed after copying, on a yes) and a row in
  `backlog/research/tools/observations.md`.
- Not changed: test code, dependencies, commands.
- Cost: recorded research runs took about 120-320 thousand `opus` tokens; with helpers over 51 000
  lines expect 0.2-0.6 million. It is not a limit.
- Why not the other commands now: `/reduce-code` can be started by the owner only, forbids a new
  dependency and keeps its own inventory task (the owner can still type `/reduce-code path <dir>`);
  `/deep-review` over all tests would cost over 10 million tokens (an estimate, not measured).

### Later stages, each needs its own yes

| Node | What | With what | Result |
|---|---|---|---|
| 14.2 | Pilot, findings only, on `integration-tests` `level1/feedback` (9 files, 2 153 lines) and `level2/restapi` (7 files, 1 880 lines), judged against the standard | `deep-review-orchestrator` directly with `lenses: code-reduction-reviewer, dry-kiss-yagni-reviewer, precedent-reviewer`, `output: json`, a `path` scope | findings with line estimates here; tokens per 1 000 lines |
| 14.3 | Tests that can pass when the product is broken, same slices | `/code-review` on the paths (first check that it reads unchanged files) | findings here |
| 14.4 | Apply the pilot, only if the owner asks: this task records, it does not change code | `/reduce-code apply` typed by the owner, or an approved edit; `check-batch.sh` counts lines and refuses a new dependency | lines before and after, named tests run |
| 14.5 | The other slices | as 14.2 | findings here |
| 14.6 | Test comments and the module README, if code changed | `/sync-docs --module integration-tests` | documents match |
| 14.7 | Command improvements C1-C6 | `/tighten-ai`, `/record-decision` | better commands |

| ID | Command improvement | Why | Files affected |
|---|---|---|---|
| C1 | `/reduce-code` may propose a test-scope dependency as "needs the owner's decision" | a readability library can never appear in its result | `commands/reduce-code.md`, `agents/review/code-reduction-reviewer.md`, `commands/reduce-code/check-batch.sh`, `.claude/DECISIONS.md` ADR-005 (change) |
| C2 | `/reduce-code` lets the caller name the task that receives findings | findings of a wider review end up in two places | `commands/reduce-code.md`, ADR-005 (change) |
| C3 | `/reduce-code` does not exclude the tests of `marketplace-orchestrator` | 5 917 test lines are never looked at | `commands/reduce-code.md`, `check-batch.sh`, ADR-005 (change) |
| C4 | `/deep-review` gets a scope for a module's tests | `module` reads only `src/main` | `commands/deep-review.md`, `agents/review/deep-review-orchestrator.md` |
| C5 | a lens for test readability and structure | the default lenses judge production design | a new lens agent, the orchestrator, `agents/review/README.md` |
| C6 | a cheap mode for a large scope that can resume | about 20 files once took 1.4 million tokens | `agents/review/deep-review-orchestrator.md` |

### 14.1 result (2026-12-24, `deep-researcher` on `opus`; nothing built or tested)

#### Plan for people

Purpose: the result for the person who decides: clear, short and easy to follow.

##### Goal

One written standard for the JUnit and integration tests, so that they repeat less, read easily and are
well structured; a readable page made from the tests; and a way to bring the existing tests to the
standard step by step, starting small. Nothing has been changed yet.

##### The problem this solves

The tests are in better shape than their size suggests. Of 2,837 test methods only 29 are longer than
25 lines, and 310 of 316 test classes in the last report already have a comment saying what they check.
What is wrong:

1. **The same preparation is typed again and again.** One class prepares a review and a reply about
   twenty times, in two lines each, so the point of the test is hard to see.
2. **The same helper is copied between classes.** Reading a record's version tag (`etagOf`) exists in 16
   identical copies.
3. **Tests that differ in one value are written as separate tests.** Six tests of "bad input is refused"
   in one class differ only in the text they send.
4. **Names follow different orders.** Most say "method, condition, result", some start with the user,
   and one module uses plain sentences.
5. **Some classes are too big.** One has 823 lines and mixes saving, moderation and limits.
6. **There is no page a person can read** to learn what the tests cover.

An honest number: true copies come to about 740 lines out of 51,593, or 1.4 percent. The gain is
clarity, not fewer lines.

##### The means needed

- **No new library.** What the tests need is already installed: named test cases in JUnit, richer
  checks in AssertJ, and Spring's own web test tools.
- **One rules file** with the standard, loaded automatically when a test is edited.
- **One small script** that turns the existing test reports into a readable page.
- **One setting in the main build file**, so the report shows which value a repeated test used.

| Library | What it gives | Works with our versions | Maintained (latest) | Cost | Verdict |
|---|---|---|---|---|---|
| What we have (JUnit 6.0.3, AssertJ 3.27.7, Spring 7) | named cases, clear checks | yes, in use | yes | none | **use it** |
| JGiven | tests as Given/When/Then, HTML page | states Java 21+, JUnit 6, Spring 7; not tried here | yes, 3.0.0, October 2026 | every test rewritten into step classes | no |
| Allure | attractive HTML report | states JUnit 6, Java 17+; not tried here | yes, 3.2.0, December 2026 | extra agent in test runs, a separate tool, marks in tests | no |
| Spring REST Docs | API documentation from tests | managed by our Spring Boot | yes | text in each API test; the OpenAPI description already covers this | no |
| Instancio | random test data | built against JUnit 6.1; not tried here | yes, 6.2.2, November 2026 | hides the values a test depends on | no |
| Surefire HTML report | plain table of tests | yes | yes, 3.7.0 | none, but shows raw method names | fallback |
| **Own script** | page with class comments and readable names | tried on our reports: 6.6 seconds for 316 classes | ours | about 120 lines to keep | **proposed** |

Neither proposed item affects coverage or Sonar: Sonar is not set up to read test names here. The
architecture map reads only totals per class, so it keeps working. CI steps stay the same.

##### What the result will look like

**The standard in short**

1. A test shows three things: what is prepared, what is done, what is expected.
2. *What* the test does stays visible in it; *how* it is done goes into a helper with a clear name.
3. A helper used by one class stays there; used by two or more, it moves to a shared place.
4. Prepared data is never hidden in shared fields.
5. Three or more tests that differ only in a value become one test with named cases.
6. Names say: method, condition, result.
7. One class covers one topic; about 400 lines is the signal to split.
8. Different rules stay separate tests, even when their code looks alike.

**Example, from `RestAdvertisementRestoreTest`, lines 106-117.** Before:

```java
RegisteredUser admin = registerAdministratorAndIssueApiKey("Admin");
RegisteredUser owner = registerUserAndIssueApiKey("Owner");
Deleted deleted = deletedAdvertisement(admin, owner, "Refused");
long adId = deleted.advertisementId();
assertThatThrownBy(() -> restoreAs(owner.id(), List.of(), adId, deletedSnapshotId(admin, adId)))
        .isInstanceOf(AccessDeniedException.class);
assertStillDeleted(deleted);
```

After:

```java
Deleted deleted = deletedAdvertisement("Refused");
assertThatThrownBy(() -> restoreAs(deleted.owner(), deleted)).isInstanceOf(AccessDeniedException.class);
assertStillDeleted(deleted);
```

**The page**, real output from today's reports without touching a test:

```text
FeedbackServiceTest: Covers FeedbackService: sanitization, edit window, moderation ...
  - save: rating out of range -> throws constraint violation exception
  - findCommentByFeedback: no reply -> returns empty
```

**Stages**

| Stage | What | Size |
|---|---|---|
| 1. Trial and rules | check the report behaviour once, write the rules file | 1 new file |
| 2. Pilot | the feedback tests and the restore test | 5 test classes and 2 new ones; about 50-150 lines fewer |
| 3. Page | the script and the build setting | about 120 new lines |
| 4. Shared helpers and named cases | the copies in the REST tests | about 25 files; up to 700 lines fewer |
| 5. The rest | other modules, only when a test is edited anyway | no separate project |

**The pilot succeeded if** the same tests run and pass as before (122 in the five classes the pilot
changes), a deliberately broken rule in the product still makes the right test fail, there
are not more lines than before, and you find three randomly chosen tests easier to read than their old
versions. If you do not, we stop after stage 2.

##### Cost

My estimates, not measurements:

| Stage | Model | Tokens |
|---|---|---|
| 1 | haiku, one check by sonnet | 40-80 thousand |
| 2 | sonnet | 200-350 thousand |
| 3 | sonnet, haiku for the setting | 80-150 thousand |
| 4 | haiku for the plain moves, sonnet for the rest | 300-600 thousand |

Writing is a matter of minutes per stage; most of the waiting is test runs. The integration tests added
up to about 10 minutes in the last report.

##### Risks

- **A changed test can stop catching a bug and still pass.** So each changed class must run the same
  number of cases, and in the pilot we break the product on purpose to see the test fail.
- **Too much sharing makes tests hard to read.** Rules 2, 4 and 8 are there for that; the pilot shows it early.
- **Not tried yet:** I did not run any build. How the reports behave with the new setting is read from
  the tool's source code; stage 1 checks it.
- **Clashes with open work:** 25 files change in stage 4, so it should not run beside another task on
  the same tests.

##### Where the project's practice differs from best practice

- **Grouping inside a class.** JUnit offers nested groups (`@Nested`). The project has none, and our
  version of the test runner (Surefire 3.5.6) reports them badly: a text report can say "0 tests", and
  tests with equal names in two groups are counted once. I keep the project's way and split big classes
  instead. Newer versions fixed part of this, but two related reports are still open.
- **Display names (`@DisplayName`).** The project has none. They would repeat the method name in words
  and can go stale, and on a class they change the class name in the report. I keep the project's way.
- **Plain-sentence names in the MCP module.** They differ from the project's own documented naming.
  Renaming about 240 tests brings little, so I leave them for you to decide.

##### Decisions waiting for you

1. **Accept the standard and write it as a new rules file?** I propose yes.
2. **Stay without new libraries?** I propose yes.
3. **Start with the pilot only, then look at it together?** I propose yes.
4. **Build the readable page with our own script?** I propose yes, after the pilot. The alternative is
   the ready Surefire page with raw method names.
5. **Keep avoiding nested groups?** I propose yes for now; the alternative is to update Surefire
   beyond the version Spring Boot chose, then try again.
6. **Rename the tests in the MCP module?** I propose no; new tests there follow the standard.

#### Plan for executors

Purpose: the result for the AI that executes it, with the detail each step's executor model needs
(exact content for a weaker model, exact files and behavior for a stronger one).

##### Preconditions

- Nothing here is approved. Each stage starts only after the owner's yes to its decision in `plan-human.md`
  (D1 rules file, D2 no library, D3 pilot, D4 page, D5 no `@Nested`, D6 MCP names).
- Task 284 only records. Applying a stage needs the owner's explicit request.
- Versions: Java 25, Spring Boot 4.1.2, JUnit Jupiter 6.0.3, Surefire 3.5.6, AssertJ 3.27.7, Spring 7.0.10.
- Not verified by a run: every statement about Surefire below is read from its 3.5.6 source.
- No production file changes in any step, except the temporary mutation of step 2.4, which is reverted.
- Read `.claude/rules/scripts.md` and `.claude/nav/flows.md` before running a script.

##### Facts the steps rely on

| Fact | Where |
|---|---|
| `metrics.sh` reads only `testsuite` attributes and links `<suite name>.txt` | `docs/architecture/scripts/model/metrics.sh:210-238` |
| Failing classes are listed by grepping the `.txt` files | `integration-tests/run.sh:179` |
| Parameterized cases are reported as `method(Type)[1]`, without the value | reports in `scripts/build-and-test/reports/surefire/` |
| Sonar has neither `sonar.tests` nor `sonar.junit.reportPaths` | `scripts/sonar/sonar-project.properties` |
| No module sets `argLine`; JaCoCo's `prepare-agent` fills that property | all `pom.xml` |
| With `@Nested`, counts key on top-level class plus method name; the last `.txt` can say 0 tests | Surefire `StatelessXmlReporter`, issue 3356 |
| A class-level `@DisplayName` replaces `classname` even with phrased names off; a name generator does not | Surefire `RunListenerAdapter`, `StatelessXmlReporter` |

##### The standard (content for step 1.2)

~~~markdown
---
paths: ["**/src/test/**/*.java", "integration-tests/src/main/**/*.java"]
---

#### JUnit and integration tests: structure, names, shared steps, cases and checks

- **Three blocks.** A test body is preparation, one action, checks, separated by one blank line, without
  `given`/`when`/`then` comments. A scenario test may repeat action and checks when the sequence is the subject.
- **What stays, how moves.** The test names every fact its result depends on (role, status, rating, limit).
  Mechanics (request building, SQL, DTO constructors with unrelated arguments) go into a helper.
- **Helpers are called, not inherited as data.** A helper returns the record or DTO it created. Prepared
  data is never kept in fields filled by `@BeforeEach`; that method only cleans and wires.
- **Where a helper lives.** Used by one class: private in it. Used by two or more classes of one package:
  a package-private `<Domain>TestSteps` class. Used across packages: the module's `support` package.
  Search there before writing a new one.
- **Helper names.** `createX` creates and returns, `xOf` reads, `assertX` checks a named state.
- **Cases.** Three or more tests that differ only in input or expected value are one `@ParameterizedTest`.
  Every case has a readable name: `argumentSet("missing kind", ...)`, `Named.of`, or an enum value. The body
  has no `if` and no expected value computed from the parameter; put it in the case or write two tests.
- **Different rules stay separate tests**, even when their code looks alike.
- **Names.** `method_condition_result` in camelCase parts; the actor belongs to the condition. The result
  states what is observable. No `@DisplayName`: the method name is the only name.
- **Classes.** One topic per class, with a one-line class comment saying what is covered. Around 400 lines
  or section comments inside a class are the signal to split it into classes named `<Subject><Topic>Test`.
  No `@Nested`.
- **Checks.** AssertJ only. One element: `singleElement()`. Fields of a list: `extracting(...)`. A present
  `Optional`: `hasValueSatisfying(...)`. A state checked by several tests: an `assertX` helper. A test that
  expects no exception says so with `assertThatCode(...).doesNotThrowAnyException()`.
~~~

Before/after pairs for the executor. They are evidence for this plan and do not go into the rules file.

**A. Preparation noise**, `level1/feedback/FeedbackServiceTest.java:225-236`:

```java
// before
Long entityId = newEntityId();
FeedbackDto feedback = feedbackService.save(newSaveDto(null, newAuthorId(), entityId, 5, "Root feedback.", null), null);
FeedbackCommentDto comment = feedbackService.saveComment(
        new FeedbackCommentSaveDto(null, feedback.id(), newAuthorId(), "Original text.", null), null);
backdateCommentContentCreatedAt(comment.id(), Instant.now().minus(49, ChronoUnit.HOURS));
assertThatThrownBy(() -> feedbackService.saveComment(
        new FeedbackCommentSaveDto(comment.id(), feedback.id(), comment.authorId(), "Edit attempt.", comment.version()), null))
        .isInstanceOf(EditWindowClosedException.class);

// after
FeedbackCommentDto reply = steps.createReply(steps.createReview());
backdateCommentContentCreatedAt(reply.id(), Instant.now().minus(49, ChronoUnit.HOURS));

assertThatThrownBy(() -> steps.editReply(reply, "Edit attempt.")).isInstanceOf(EditWindowClosedException.class);
```

**B. Cases**, `level3/restapi/ProviderProfileMatrixScenarioTest.java:82-157` (`create_missingKind_isBadRequest` and siblings):

```java
// after
static Stream<Arguments> invalidProfiles() {
    return Stream.of(
            argumentSet("missing kind", """
                    {"about":"Experienced plumber"}"""),
            argumentSet("unknown kind", """
                    {"kind":"FOO","about":"Experienced plumber"}"""),
            argumentSet("more than ten categories", """
                    {"kind":"MASTER","about":"Experienced plumber","categoryIds":[1,2,3,4,5,6,7,8,9,10,11]}"""));
}

@ParameterizedTest
@MethodSource("invalidProfiles")
void create_invalidBody_isBadRequest(String body) throws Exception {
    RegisteredUser owner = registerAdministratorAndIssueApiKey("Owner");

    mockMvc.perform(post(PROFILES).header(HttpHeaders.AUTHORIZATION, bearer(owner))
                    .contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isBadRequest());
}
```

**C. Checks**, `FeedbackServiceTest.java:373-374`:

```java
// before
assertThat(hidden).hasSize(1);
assertThat(hidden.get(0).moderationReason()).isEqualTo("This is fake.");
// after
assertThat(hidden).singleElement().extracting(FeedbackDto::moderationReason).isEqualTo("This is fake.");
```

**D. Keep as they are:** `DelegatedPassRightsTest` (roles as parameters, small helpers), `ChangeEntryTest`
(`Named` cases), `FeedbackAggregateRaceTest` (short tests, one check helper), and the twin classes
`FeedbackSnapshotDtoTest` and `FeedbackCommentSnapshotDtoTest`: two types, a shared base would hide which one broke.

##### Steps

###### Stage 1: trial and rules

**1.1 Check the report behaviour** (depends on: owner's yes; executor: `sonnet`)
- Files: a throw-away Maven project outside the repository; nothing in the repository.
- Input: JUnit 6.0.3, Surefire 3.5.6, the configuration of step 3.1.
- Change: one class with a plain test, a `@ValueSource` test and a `@MethodSource` test with `argumentSet`;
  one class with two `@Nested` groups that hold an equally named method, one of them failing. Run with and
  without the configuration of 3.1.
- Verify and report: the `name` and `classname` of each `testcase`; the `tests` and `failures` of each
  `testsuite`; the first lines of each `.txt`. Expected: plain names unchanged, values or case names present
  with 3.1, equal nested names counted once. If plain names change, stop and drop step 3.1.
- Sources: Surefire JUnit Platform page, `RunListenerAdapter`, `StatelessXmlReporter`, issue 3356.

**1.2 Write the rules file** (depends on: D1; executor: `haiku`)
- File: `.claude/rules/java-tests.md` (new).
- Change: exactly the text between the `~~~` lines of "The standard" above.
- Verify: `bash .claude/nav/scripts/check-rule-path-globs.sh` reports nothing unexpected for this file. The
  list "Module rules files" in `CLAUDE.md` gets `java-tests.md` in the line that names `playwright.md` and `scripts.md`, shown to the owner first.
- Sources: Khorikov; JUnit parameterized tests and nested tests pages.

###### Stage 2: pilot

Base folder: `integration-tests/src/test/java/org/ost/integrationtests/`.

**2.1 Baseline** (depends on: D3; executor: `haiku`)
- Run: `bash integration-tests/run.sh FeedbackAggregateRaceTest FeedbackDailyLimitRaceTest FeedbackRepositoryTest FeedbackServiceTest RestAdvertisementRestoreTest`
  (add `--sandbox` in the development container).
- Record: `tests` per class and `wc -l` per file. Last known: 4, 3, 44, 56, 15 tests (122); lines 120, 112, 780, 823, 468.

**2.2 Feedback tests** (depends on: 2.1, 1.2; executor: `sonnet`)
- Files in `level1/feedback/`: new `FeedbackTestSteps.java`, `FeedbackServiceModerationTest.java`,
  `FeedbackServiceDailyLimitTest.java`; changed `FeedbackServiceTest.java`, `FeedbackAggregateRaceTest.java`,
  `FeedbackDailyLimitRaceTest.java`, `FeedbackRepositoryTest.java`.
- `FeedbackTestSteps`: package-private final class, built in `@BeforeEach` with `new FeedbackTestSteps(feedbackService)`,
  no Spring bean. Methods: `newEntityId()`, `newAuthorId()`; `createReview()` (new author, new entity, rating 5);
  `createReview(entityId, rating)`; `createReview(authorId, entityId, rating)`; `createReply(review)`;
  `createReply(review, authorId)`; `editReview(review, rating, text)`; `editReply(reply, text)`. Edits send the
  current id, author and version. All of them go through `FeedbackService`. One id sequence for the package,
  values that cannot meet the literal reporter ids 2, 3, 4 and 999 in the tests.
- Move, without changing what is checked: to `FeedbackServiceModerationTest` the 25 methods whose names start
  with `flag`, `approve`, `reject`, `confirm` or `moderationQueue`, with `runConcurrently`; to
  `FeedbackServiceDailyLimitTest` the 4 methods `save_exceedsDailyLimit...`, `save_parallelWrites...`,
  `save_editingExistingEntry...`, `saveComment_exceedsDailyLimit...`; 22 methods stay.
- All three classes keep the same `@SpringBootTest` classes and `@TestPropertySource`, so the context is reused.
- Keep in the test body every value the check depends on: ratings in aggregate tests, both reasons in
  `...keepsFirstReason`, the loop bounds 9, 10, 15 and 30. Keep `save_updateWithDifferentEntityOrAuthorInDto...`
  with its explicit DTO, and all calls with invalid input.
- Merge no tests. `FeedbackRepositoryTest` gets only the check style of pair C; its helpers build entities directly and stay.
- Verify: 27, 25 and 4 test runs in the three service classes (56 in total); 4, 3 and 44 in the others.

**2.3 Restore test** (depends on: 2.1, 1.2; executor: `sonnet`)
- File: `level2/restapi/RestAdvertisementRestoreTest.java`.
- Behaviour: the record `Deleted` also carries `admin` and `owner`; `deletedAdvertisement(title)` registers both,
  then does what it does today; `restoreAs(user, deleted)` restores the newest deletion with no extra authorities.
  Keep the long `restoreAs` for tests with another snapshot id or a delegated pass; `assertRestored(deleted)`
  reads the administrator from the record.
- Leave alone the two tests that build their own advertisement (`moderatorDeletesAndRestores...`,
  `restore_bringsBackAVideoLink...`), beyond adapting the calls. Snapshot ids that a test compares or reuses stay visible.
- The snapshot id must still be read before the step that disturbs it, as in `administratorRestores_photosComeBack...`
  and `ownerAccountDeleted_rollsBackEverything`.
- Verify: 15 test runs.

**2.4 Prove the pilot** (depends on: 2.2, 2.3; executor: `sonnet`)
- Run the command of 2.1 plus the two new classes. Compare test counts with 2.1; line total not above the baseline.
- Mutation check, one at a time, each reverted at once and confirmed with `git diff` on the starter modules: the edit
  window check always passes; the self-flag check removed; the restore permission check removed. Each must fail a named
  pilot test that also covered it before.
- Hand the owner three randomly picked tests, old and new side by side. Stop here until the owner decides.
- Then update the class rows of `integration-tests/README.md` through `/sync-docs --module integration-tests`.

###### Stage 3: page

**3.1 Values in the reports** (depends on: 1.1, D4; executor: `haiku`)
- File: root `pom.xml`, inside `<build><pluginManagement><plugins>`, after the `maven-enforcer-plugin` block. Add:

```xml
                <!-- Puts the case name or values of a parameterized test into the XML report. -->
                <plugin>
                    <groupId>org.apache.maven.plugins</groupId>
                    <artifactId>maven-surefire-plugin</artifactId>
                    <configuration>
                        <statelessTestsetReporter implementation="org.apache.maven.plugin.surefire.extensions.junit5.JUnit5Xml30StatelessReporter">
                            <usePhrasedTestCaseMethodName>true</usePhrasedTestCaseMethodName>
                        </statelessTestsetReporter>
                    </configuration>
                </plugin>
```

- Do not switch on the phrased file, suite or class names: `metrics.sh` depends on the suite and file name.
- Verify: `bash scripts/build-and-test.sh --unit --integration --sandbox` is green; per module the test totals equal
  the run before; `integration-tests` still excludes its group in a plain `mvn test`; the Tests screen of the
  architecture map shows the same totals.

**3.2 The page script** (depends on: D4; executor: `sonnet`)
- File: `scripts/build-and-test/test-catalog.sh` (new, bash with embedded `python3`, as `metrics.sh` does), about 120
  lines. Header format as in the neighbouring scripts; consult `.claude/skills/infra-doc-standards/SKILL.md`.
- Input: `scripts/build-and-test/reports/surefire/<module>/TEST-*.xml` and the matching source file. Skip the
  folders `metrics.sh` skips. Output: `scripts/build-and-test/reports/tests.html` (git-ignored, checked), one file, no dependency.
- Content: module, package, class; the class comment without Javadoc tags; one line per test with its status. Name
  rule: split at `_` and at capitals; first part is the method; the last of three or more parts is the result. Cases of
  one parameterized test are listed below it. Escape all text. A search field is not needed (the browser has one).
- Behaviour: started by hand, no change to `build-and-test.sh` or the map; exit 1 with a message when there is no report.
- Verify: the page lists as many cases as the sum of the `tests` attributes (3,277 in the last report); ShellCheck is clean.
- Precedent: `playwright/scenario-reporter.js`, which builds a second page from the results of the same run.

###### Stage 4: shared helpers and named cases

**4.1 `etagOf`, `historyEntries`, `snapshotIdOf`** (depends on: D3 result; executor: `haiku`)
- File `integration-tests/src/main/java/org/ost/integrationtests/support/AbstractRestApiScenarioTest.java`; add before `bearer`:

```java
    /** Reads the resource as the viewer and returns its ETag. */
    protected String etagOf(RegisteredUser viewer, String url) throws Exception {
        return mockMvc.perform(get(url).header(HttpHeaders.AUTHORIZATION, bearer(viewer)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getHeader(HttpHeaders.ETAG);
    }

    /** Reads a history address as the viewer and returns its entries in the order of the response. */
    protected List<Map<String, Object>> historyEntries(RegisteredUser viewer, String historyUrl) throws Exception {
        String json = mockMvc.perform(get(historyUrl).header(HttpHeaders.AUTHORIZATION, bearer(viewer)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(json, "$");
    }

    /** Returns the snapshot id of a history entry. */
    protected static long snapshotIdOf(Map<String, Object> historyEntry) {
        return ((Number) historyEntry.get("snapshotId")).longValue();
    }
```

  Imports: `com.jayway.jsonpath.JsonPath`, `java.util.List`, `java.util.Map`, static `MockMvcRequestBuilders.get`.
- In the same step delete every private copy with the same signature, with its Javadoc and unused imports. A private
  copy left behind does not compile (weaker access). Find them with
  `git grep -nE "private (static )?.* (etagOf|historyEntries|snapshotIdOf)\(" integration-tests/src/test`: 16 copies of
  `etagOf(RegisteredUser, String)`, 9 of `historyEntries`, 6 of `snapshotIdOf`.
- Do not touch the overloads in `RestAssistantLimitTest` and `MyAccountMatrixScenarioTest`. If a copy's body differs
  in more than `bearer(viewer)` against `"Bearer " + viewer.rawApiKey()`, stop and report it.
- Verify: the module compiles; all tests of `level2.restapi` and `level3.restapi` pass, `OperationCoverageTest` included.

**4.2 Moderator accounts** (depends on: 4.1; executor: `sonnet`)
- `moderatorOf` (7 classes) and `promoteToModerator` (6 classes) rebuild over HTTP what
  `registerAndIssueApiKey(name, Role.MODERATOR)` already does with one update. Replace the calls and delete the helpers.
- Constraint: the HTTP way also writes history and changes the version. Keep it where a test checks the user's
  history, version or the audit timeline, or where changing a role is the subject.
- Verify: same test counts; `OperationCoverageTest` still sees `PUT /api/users/{id}`.

**4.3 Named cases** (depends on: 1.2; executor: `sonnet`, one class per run)
- Convert as in pair B the groups that differ only in literals: `MyAccountMatrixScenarioTest` (9 from line 113, 3 from 277),
  `CimdClientResolverTest` (8 from 88), `ProviderProfileMatrixScenarioTest` (6 from 82), `TaxonMatrixScenarioTest` (8 from 47),
  `AdvertisementMatrixScenarioTest` (5 from 87), `FeedbackMatrixScenarioTest` (4 from 85), `ModerationMatrixScenarioTest`
  (4 from 57), `UserMatrixScenarioTest` (4 from 125), `AuditTimelineMatrixScenarioTest` (4 from 45), and in
  `marketplace-rest-api` `UserApiControllerTest` (3 from 456, 3 from 105), `FeedbackApiControllerTest` (3 from 204).
- Case name: the condition part of the old method name in words. No case is dropped or merged.
- Verify: the test count of each class is unchanged.

**4.4 Rights table** (depends on: 1.2; executor: `opus`)
- Goal: `marketplace-orchestrator` `AuthorizationServiceTest` (486 lines) reads as a table of who may do what. Constraints:
  no computed expectation, each row named, mocks set the same way. Open: one table per operation or per role; whether the
  variants by id and by user object share a table. Present the design to the owner before editing.
- `/reduce-code` excludes this module today, so this is an approved edit, not a run of that command.

###### Stage 5: the rest

No bulk change. A class is brought to the standard when it is edited for another reason. `MockMvcTester` stays out: it
is available, but mixing two styles in 43 files that use `jsonPath` costs more than it gives.

##### Verification of the whole

1. `bash scripts/build-and-test.sh --unit --integration --sandbox` is green; per module the test total is not lower than before.
2. `bash .claude/commands/reduce-code/check-batch.sh --base <ref> <changed files>` shows the line balance and no new dependency.
   It reports a violation for step 4.4 by design, because that step changes `marketplace-orchestrator`.
3. `git diff --stat <ref> -- '*/src/main'` lists only `integration-tests`.
4. JaCoCo line coverage per module is not lower than before.

##### Sources

- https://enterprisecraftsmanship.com/posts/dry-damp-unit-tests/ (1.2, 2.2, 2.3)
- https://docs.junit.org/6.0.3/writing-tests/parameterized-classes-and-tests.html (1.2, 4.3)
- https://docs.junit.org/6.0.3/writing-tests/nested-tests.html and https://docs.junit.org/6.0.3/writing-tests/display-names.html (1.1, 1.2)
- https://maven.apache.org/surefire/maven-surefire-plugin/examples/junit-platform.html (1.1, 3.1)
- https://raw.githubusercontent.com/apache/maven-surefire/surefire-3.5.6/surefire-providers/surefire-junit-platform/src/main/java/org/apache/maven/surefire/junitplatform/RunListenerAdapter.java (1.1, 3.1)
- https://raw.githubusercontent.com/apache/maven-surefire/surefire-3.5.6/maven-surefire-common/src/main/java/org/apache/maven/plugin/surefire/report/StatelessXmlReporter.java (1.1, 3.1)
- https://github.com/apache/maven-surefire/issues/3356 (1.1)
- https://docs.spring.io/spring-framework/reference/testing/mockmvc/assertj.html (stage 5)
- Rejected candidates: JGiven, Allure, REST Docs, Instancio, Surefire report rows in `sources.md`.

#### Notes

Purpose: findings, the comparison of variants and the differences from the project's own practice.

##### Findings

- Versions actually resolved: JUnit Jupiter 6.0.3, Surefire 3.5.6, AssertJ 3.27.7, Mockito 5.23.0, Awaitility 4.3.0, Spring Framework 7.0.10, Spring REST Docs 4.0.2, Groovy 5.0.8 (all managed by the spring-boot-dependencies 4.1.2 pom); no junit-platform.properties naming setting, only the class order in integration-tests
- The last full report (scripts/build-and-test/reports/surefire) holds 3277 tests in 316 classes; Surefire writes a parameterized case as method(ParameterTypes)[index], so the value under test is not in the report today
- metrics.sh lines 210-238 read only the testsuite attributes name, tests, failures, errors, skipped and time of TEST-*.xml, and link TESTSUITE-NAME.txt for a failing class; they never read a testcase element
- The tests are short already: 2837 test methods, 29 of them longer than 25 lines, 7 with an if in the body, 90 with a loop; 310 of 316 test classes in the last report carry a class comment
- Measured duplication: helper methods with the same body in two or more classes, about 375 removable lines (350 in integration-tests; etagOf 16 copies, historyEntries 8, moderatorOf 5 identical of 7); test methods that differ only in literals, about 362 removable lines in 20 groups; together about 740 lines, 1.4 percent of 51 593. The gain is readability, not size
- Names: 1558 methods have three parts, 780 two, 391 none; marketplace-mcp has 243 of its 293 without any underscore. The order of the parts varies, for example canOperate_admin_true_evenNotOwner and anonymous_onCreate_isUnauthorized
- Good patterns already here: DelegatedPassRightsTest (roles as parameters, small helpers), ChangeEntryTest (Named cases), FeedbackAggregateRaceTest (assertAggregate), RestAdvertisementRestoreTest (assertRestored, assertStillDeleted)
- Read in the Surefire 3.5.6 source, not run: with @Nested every test is keyed by the top-level class and the method name, so equal names in two groups are counted once in the testsuite attributes; the last .txt written belongs to the outer class and can show 0 tests; a class-level @DisplayName replaces the classname attribute even with phrased names off. integration-tests/run.sh line 179 looks for failures in those .txt files and the architecture map links them

##### Variants and comparison

- Grouping: @Nested against smaller top-level classes against section comments. Smaller classes win with Surefire 3.5.6: same reports, same -Dtest filter, cached Spring context when the configuration is equal
- Readable page: JGiven (rewrite each test as stages), Allure (agent, CLI, per-test annotations for steps), REST Docs (documents the API, OpenAPI already does), surefire-report (raw names), own script over the existing XML and class comments (no test change, tried on the terminal: 6.6 s for 316 classes)
- Stop rule: every readability feature needed exists in JUnit 6, AssertJ 3.27 and spring-test 7, so more library sources would not change the choice; the open point is Surefire behaviour, which only a run can settle (step 1)

##### Differences from the project

- JUnit recommends @Nested for groups; the project has none and its Surefire version reports it badly: kept as is, put to the owner
- The brief wants DRY; Khorikov warns against moving arrange data to shared fields: helpers are called in each test, no fields

#### Sources

Purpose: every source the planner used, written with add-source.sh.
Level: 0 is a direct source, 1 and 2 are reached by following references when sources conflict.

| link | taken | confirms or contradicts | date | type | level | confidence |
|---|---|---|---|---|---|---|
| https://enterprisecraftsmanship.com/posts/dry-damp-unit-tests/ | Keep what a test does visible, share how it does it; do not move arrange data into shared fields | confirms | 2026-12-24 | blog | 0 | high |
| https://docs.junit.org/6.0.3/writing-tests/display-names.html | Generators Standard, Simple, ReplaceUnderscores, IndicativeSentences; default via junit.jupiter.displayname.generator.default; @DisplayName wins | neutral | 2026-12-24 | official-doc | 0 | high |
| https://docs.junit.org/6.0.3/writing-tests/nested-tests.html | @Nested expresses the relationship among groups of tests; outer setup always runs | neutral | 2026-12-24 | official-doc | 0 | high |
| https://docs.junit.org/6.0.3/writing-tests/parameterized-classes-and-tests.html | Case names through argumentSet, Named and the name attribute; values with parameter names by default; text quoted since 6.0 | confirms | 2026-12-24 | official-doc | 0 | high |
| https://docs.junit.org/6.0.3/release-notes.html | JUnit 6.0 needs Surefire 3.0.0 or newer; @Nested class order is deterministic but not obvious | neutral | 2026-12-24 | official-doc | 0 | high |
| https://docs.junit.org/6.0.3/advanced-topics/junit-platform-reporting.html | Writes Open Test Reporting XML or legacy XML; an extra test dependency; HTML only through a separate CLI tool | neutral | 2026-12-24 | official-doc | 0 | high |
| https://maven.apache.org/surefire/maven-surefire-plugin/examples/junit-platform.html | Phrased names need the JUnit5Xml30StatelessReporter configuration, all switches default to false | confirms | 2026-12-24 | official-doc | 0 | high |
| https://raw.githubusercontent.com/apache/maven-surefire/surefire-3.5.6/surefire-providers/surefire-junit-platform/src/main/java/org/apache/maven/surefire/junitplatform/RunListenerAdapter.java | Nested tests are reported under the top-level class; only the @DisplayName annotation, not a generator, sets the class text | confirms | 2026-12-24 | official-doc | 1 | high |
| https://raw.githubusercontent.com/apache/maven-surefire/surefire-3.5.6/maven-surefire-common/src/main/java/org/apache/maven/plugin/surefire/report/StatelessXmlReporter.java | classname takes the class @DisplayName even with phrased names off; suite counts key on top-level class plus method name | contradicts | 2026-12-24 | official-doc | 1 | high |
| https://github.com/apache/maven-surefire/issues/3356 | Open bug: the .txt report shows 0 tests for a class whose tests are all in @Nested classes | contradicts | 2026-12-24 | forum | 1 | high |
| https://issues.apache.org/jira/browse/SUREFIRE-2194 | Test set of a nested class overrides that of the parent; GitHub 2682 still open | contradicts | 2026-12-24 | forum | 1 | high |
| https://github.com/apache/maven-surefire/releases/tag/surefire-3.6.1 | Stops rewriting the class report for every nested suite | neutral | 2026-12-24 | official-doc | 1 | medium |
| https://docs.spring.io/spring-framework/reference/testing/annotations/integration-junit-jupiter.html | @Nested classes inherit the enclosing Spring test configuration by default | neutral | 2026-12-24 | official-doc | 0 | high |
| https://docs.spring.io/spring-framework/reference/testing/mockmvc/assertj.html | MockMvcTester gives AssertJ assertions and no throws Exception; already in spring-test | neutral | 2026-12-24 | official-doc | 0 | high |
| https://github.com/TNG/jgiven/releases | 3.0.0 needs Java 21, adds jgiven-junit6 and jgiven-spring-junit6 for Spring 7 | neutral | 2026-12-24 | official-doc | 0 | high |
| https://jgiven.org/userguide/ | A scenario is written as Given, When and Then stage classes; HTML report from JSON files | contradicts | 2026-12-24 | official-doc | 0 | high |
| https://allurereport.org/docs/junit5/ | allure-jupiter supports JUnit 5 and 6; steps need an AspectJ agent in argLine; the report needs the Allure CLI | contradicts | 2026-12-24 | official-doc | 0 | high |
| https://github.com/allure-framework/allure-java/releases | 3.2.0 is the latest release | neutral | 2026-12-24 | official-doc | 0 | high |
| https://docs.spring.io/spring-restdocs/docs/current/reference/htmlsingle/ | Snippets of real requests from MockMvc tests, rendered by Asciidoctor; documents the API, not the tests | neutral | 2026-12-24 | official-doc | 0 | high |
| https://www.instancio.org/user-guide/ | Generates filled test objects with random reproducible data, records supported | contradicts | 2026-12-24 | official-doc | 0 | medium |
| https://maven.apache.org/surefire/maven-surefire-report-plugin/ | HTML page from TEST-*.xml, goal report-only, no test change | neutral | 2026-12-24 | official-doc | 0 | high |
| https://docs.sonarsource.com/sonarqube-server/latest/analyzing-source-code/test-coverage/test-execution-parameters/ | Sonar reads Surefire XML only through sonar.junit.reportPaths, which this project does not set | confirms | 2026-12-24 | official-doc | 0 | high |
| https://repo1.maven.org/maven2/com/tngtech/jgiven/jgiven-junit6/maven-metadata.xml | Latest versions and dates of the candidates were read from Maven Central metadata | neutral | 2026-12-24 | official-doc | 0 | high |

### 14.3 result (2026-12-24, `/code-review`, 16 files read in full, nothing run)

No product bug found; these are gaps in existing tests. Not re-checked; state of each: open, to consider.

| ID | Where | How the test can pass while the product is broken |
|---|---|---|
| T1 | `OptionalStarterRestAbsenceTest.java:168` | The write sweep sends `{}` without `If-Match`, so writes are refused before reaching a missing port; a 500 there stays unseen |
| T2 | `OptionalStarterRestAbsenceTest.java:212` | Failed registration is swallowed and 401/403 count as healthy, so the sweep can pass with every protected call unauthenticated |
| T3 | `FeedbackRepositoryTest.java:517` | Rejecting a review is not checked to delete the review and reply texts |
| T4 | `FeedbackServiceTest.java:753,770`, `RestAssistantLimitTest.java:185` | Race tests use a start latch only, so a serial run passes them; `OverlappingTransactions.run` is not used |
| T5 | `FeedbackRepositoryTest.java:166,200,220` | Newest-first by date is not tested: ids rise with dates, or dates are equal |
| T6 | `RestJwtAuthenticationTest.java:149` | No test that a delegated pass cannot issue an API key (POST goes through its own security chain) |
| T7 | `RestCreationChannelTest.java:149` | The empty-channel check has no positive control against the real wiring |
| T8 | `DevToolsConfigTest.java:42` | With `dev-tools.enabled=false` the collection and directory URLs are not checked |

### 14.2 result (2026-12-24, `deep-review-orchestrator`, three lenses, 16 files, 4 033 lines, nothing run)

28 findings, verified on `haiku` (state: confirmed, to consider), 8 more already covered by 14.1. Several
ids share one root cause: row counts (K3, P5, C2), paging loop (K5, C4), queue call (K6, C3), shared REST
helpers (K9, K10, K11, P10, C5), absence test (K14, K15, P11), unused overload (K13, C8). Net line
estimate of the code-reduction findings: about 130 fewer (lens estimates, not measured). Cost: about
1.57 million subagent tokens, about 388 thousand per 1 000 lines, so all 51 593 test lines would be
about 20 million.

| ID | Where | Finding |
|---|---|---|
| K2 | `FeedbackServiceTest.java:436` (6 places) | FeedbackServiceTest repeats the 'read the aggregate, assert review count and average' block five times, although FeedbackAggregateRaceTest in the same package already has assertAggregate for exactly this check. Verifier: There are six such blocks, not five; the sixth is at FeedbackServiceTest.java:163. |
| K3 | `FeedbackServiceTest.java:514` (8 places) | Row-count queries (SQL, parameter source, Integer query, single) are written out inline five times in FeedbackServiceTest and twice in FeedbackRepositoryTest, which already has a countByIds helper for the same job. |
| P5 | `FeedbackServiceTest.java:514` (5 places) | Raw row-count SQL is written inline in test bodies in FeedbackServiceTest and FeedbackRepositoryTest, although the latter already has a countByIds helper. |
| K5 | `FeedbackRepositoryTest.java:189` (3 places) | Three paging tests in FeedbackRepositoryTest repeat the same collect-three-pages-of-two loop and compare it with the full list. |
| K6 | `FeedbackRepositoryTest.java:603` (6 places) | The moderation-queue tests repeat the full findModerationQueuePage call with the same createdAt-descending sort and PageRequest.of(0, 20), although usually only the filter or author set is the point. |
| P6 | `FeedbackRepositoryTest.java:564` (2 places) | The two deleteByEntity tests repeat the same five 'this entity's rows are all still there' checks. |
| K4 | `FeedbackServiceTest.java:312` (3 places) | Backdating feedback_content.created_at is implemented three times: two service-test methods that differ only in the parent table of the subquery, and one repository-test method keyed by content id. |
| K7 | `FeedbackServiceTest.java:670` (2 places) | FeedbackServiceTest has two hand-built concurrent-start harnesses: the runConcurrently helper, and an inline latch, executor and futures block in the daily-limit race test. |
| K8 | `FeedbackServiceTest.java:66` (2 places) | FeedbackServiceTest (823 lines) and FeedbackRepositoryTest (780 lines) each mix several topics in one flat class, about twice the proposed standard's 400-line signal to split. |
| P2 | `FeedbackRepositoryTest.java:50` | FeedbackRepositoryTest is 780 lines and covers persistence, constraints, paging, aggregates, rating thresholds, deletion, the moderation queue and the conditional link insert in one class. |
| P8 | `FeedbackServiceTest.java:137` (4 places) | Tests that differ only in input or expected value are written separately instead of as named parameterized cases. |
| C2 | `FeedbackServiceTest.java:514` (3 places) | The inline 'SELECT COUNT(*) ... WHERE id = :id' JdbcClient chains in FeedbackServiceTest can become one countRows(sql, id) helper, and the same chains in FeedbackRepositoryTest can use the countByIds helper that class already has. Estimate -22 lines. |
| C3 | `FeedbackRepositoryTest.java:635` (2 places) | FeedbackRepositoryTest repeats the same newest-first, first-20, no-author-restriction moderation queue call six times, so a queue(filter) helper can replace those calls. Estimate -7 lines. |
| C4 | `FeedbackRepositoryTest.java:189` (3 places) | The three equal-createdAt paging tests in FeedbackRepositoryTest copy the same 'collect ids from three pages of two' loop, which one pagedIds helper taking the page query can replace. Estimate -3 lines. |
| K9 | `DelegatedPassRightsTest.java:299` (6 places) | Reading a resource's ETag is re-implemented in the scope's REST test classes (three named helpers plus two inline copies) although they share AbstractRestApiScenarioTest, and the same `etagOf(viewer, url)` helper is also copied into about 15 level3 classes. Verifier: There are three inline copies in level2, not two (also RestJwtAuthenticationTest.java:116). 16 level3 files contain etagOf. |
| K10 | `DelegatedPassRightsTest.java:279` (5 places) | The `perform(request, bearerValue)` helper that adds the Authorization header is copied identically in three classes, while RestCreationChannelTest writes the same `"Bearer " + key` header by hand at each call. |
| K11 | `DelegatedPassRightsTest.java:275` (5 places) | Minting a signed pass for a registered user (look up the subject for the issuer, build the claims, sign) is written separately in all four pass-based classes of the scope, two of them identically. |
| P10 | `RestAssistantLimitTest.java:248` (10 places) | The same HTTP helpers (bearer-authorized perform, ETag read, delegated-pass minting, creation-channel query) are copied between classes of level2/restapi instead of living in one shared place. |
| K13 | `RestAdvertisementRestoreTest.java:333` | The `deletedAdvertisement` overload with a separate `deleter` argument has no caller other than the three-argument overload, which always passes the owner. |
| K14 | `OptionalStarterRestAbsenceTest.java:98` (6 places) | The two taxon-absence tests spell out the whole request chain (method, URL, Authorization header, andReturn, getResponse) for every call. |
| K15 | `OptionalStarterRestAbsenceTest.java:85` (3 places) | The same context preparation (clean the database, build MockMvc with the security filter chain, obtain the authorization) is written three times in OptionalStarterRestAbsenceTest. |
| P11 | `OptionalStarterRestAbsenceTest.java:93` (5 places) | OptionalStarterRestAbsenceTest writes the request building and MockMvc setup inline in its test bodies, so what each call checks is buried in how it is sent. |
| P14 | `RestJwtAuthenticationTest.java:165` (2 places) | RestJwtAuthenticationTest runs many refused-pass cases as unnamed entries of a loop or as a chain of asserts, not as named parameterized cases. |
| P13 | `RestAdvertisementRestoreTest.java:259` (8 places) | Raw SQL and full PUT request chains sit inside test bodies instead of named helpers. |
| P15 | `RestCreationChannelTest.java:75` (4 places) | Four tests in RestCreationChannelTest repeat one rule (creation with a pass or an API key records API) and differ only in resource and credential. |
| P16 | `RestAssistantLimitTest.java:89` (6 places) | Refusal states checked by several tests (429 with Retry-After, 403 with the insufficient_scope challenge) are spelled out each time instead of having an assertX helper. Verifier: The third 403 pair is at RestJwtAuthenticationTest.java:144-145. |
| C5 | `DelegatedPassRightsTest.java:279` (6 places) | The bearer-request, ETag-read and create-and-return-id helpers are re-typed across the REST scenario classes and can be three protected methods of AbstractRestApiScenarioTest. Estimate -33 lines. |
| C8 | `RestAdvertisementRestoreTest.java:327` (2 places) | In RestAdvertisementRestoreTest the four-argument deletedAdvertisement overload has no caller with a different deleter, and listedIds() twice plus mediaIds are one 'read the ids at this URL' helper. Estimate -14 lines. |

### 14.8 result: architecture tests (2026-12-24, read by the main thread, 4 files, 844 lines, nothing run)

No rule is violated by the current code as far as searched; these are gaps in the rules themselves.
State of each: open, to consider.

| ID | Where | Finding |
|---|---|---|
| A1 | `ArchitectureRulesBehaviourTest.java:24` | Says every custom-condition rule is proven to fail on a violation; three are not: both `operationId` rules and `component_factory_consumers_declare_their_own_factory` |
| A2 | `ArchitectureRulesTest.java:272` | `marketplace_must_not_import_starter_internals` covers only `util`, `services`, `repository`; `apikey`, `security`, `server`, `entity`, `entities`, `config` of a starter can be imported with no failure (no such import today) |
| A3 | `ArchitectureRulesTest.java:102` | `ui_must_not_call_repositories_directly` largely repeats the rule of A2 |
| A4 | `ArchitectureMetricsExport.java:27-48` | Hand-kept module list; nothing fails when a new module is missing from it |
| A5 | `ArchitectureRulesTest.java:180,482,531` | Gaps with no violation today: the `Optional` rule skips constructors; the persistence rule misses `JdbcTemplate`; the `@Primary` rule misses a bean typed `JsonMapper` |
| A6 | `ArchitectureRulesTest.java` | 551 lines, all rules in one class with large anonymous conditions; splitting by topic would read better |

### 14.4 and 14.5 (2026-12-24)

**14.4, apply the pilot:** not done. The owner confirmed on 2026-12-24 that this task only collects data
for future changes; no code is changed.

**14.5, all other tests, findings only, the cheaper way:** (a) a script lists copied helpers, inline SQL
and classes over 400 lines, at almost no token cost; (b) a gap review like 14.3 by slices on `sonnet`
(measured about 48 thousand tokens per 1 000 lines, so about 2.3 million for the remaining 47 500 lines).
The three-lens review of 14.2 is not repeated (about 388 thousand per 1 000 lines, about 20 million).

### 14.5 result, part 1: inventory by script (2026-12-24, all test files)

Approximate: helpers are compared by identical name and body; SQL is counted by `.sql(` calls.

```text
classes over 400 lines: 19
976 integration-tests/…/integrationtests/level3/restapi/ProviderProfileMatrixScenarioTest.java
867 integration-tests/…/integrationtests/level3/restapi/FeedbackMatrixScenarioTest.java
849 integration-tests/…/integrationtests/level3/restapi/AdvertisementMatrixScenarioTest.java
823 integration-tests/…/integrationtests/level1/feedback/FeedbackServiceTest.java
780 integration-tests/…/integrationtests/level1/feedback/FeedbackRepositoryTest.java
768 integration-tests/…/integrationtests/level3/restapi/UserMatrixScenarioTest.java
627 marketplace-rest-api/…/restapi/api/ProviderProfileApiControllerTest.java
594 marketplace-rest-api/…/restapi/api/AdvertisementApiControllerTest.java
551 marketplace-app/…/marketplace/architecture/ArchitectureRulesTest.java
548 integration-tests/…/integrationtests/level2/orchestrator/FeedbackAccessServiceTest.java
540 marketplace-rest-api/…/restapi/api/UserApiControllerTest.java
523 integration-tests/…/integrationtests/level1/providerprofile/ProviderProfileRepositoryTest.java
486 marketplace-orchestrator/…/orchestrator/services/AuthorizationServiceTest.java
483 marketplace-rest-api/…/restapi/api/FeedbackApiControllerTest.java
468 integration-tests/…/integrationtests/level2/restapi/RestAdvertisementRestoreTest.java
466 marketplace-app/…/marketplace/ui/views/components/attachment/AttachmentGalleryTest.java
409 marketplace-orchestrator/…/orchestrator/services/ProviderProfileSaveServiceTest.java
409 integration-tests/…/integrationtests/level1/taxon/TaxonRepositoryTest.java
404 marketplace-orchestrator/…/orchestrator/services/AdvertisementSaveServiceTest.java
identical helper bodies: 47 groups, 458 surplus lines
13x etagOf 5 lines: integration-tests/…/integrationtests/level3/restapi/AdvertisementMatrixScenarioTest.java:844
5x moderatorOf 11 lines: integration-tests/…/integrationtests/level3/restapi/AdvertisementMatrixScenarioTest.java:763
6x historyEntries 7 lines: integration-tests/…/integrationtests/level3/restapi/AdvertisementMatrixScenarioTest.java:829
3x collectField 12 lines: integration-tests/…/integrationtests/level3/restapi/AdvertisementPaginationScenarioTest.java:274
2x uiLabelHook 19 lines: integration-tests/…/integrationtests/level2/orchestrator/FeedbackAccessServiceTest.java:92
3x createProviderProfile 9 lines: integration-tests/…/integrationtests/level3/restapi/FeedbackScenarioTest.java:364
3x promoteToModerator 9 lines: integration-tests/…/integrationtests/level3/restapi/ModerationScenarioTest.java:265
6x snapshotIdOf 3 lines: integration-tests/…/integrationtests/level2/restapi/RestCreationChannelTest.java:220
2x TrackingInputStream 10 lines: attachment-spring-boot-starter/…/attachment/util/AttachmentContentTypeValidatorTest.java:140
3x etagOf 5 lines: integration-tests/…/integrationtests/level2/restapi/RestCreationChannelTest.java:207
2x createAdvertisement 10 lines: integration-tests/…/integrationtests/level3/restapi/AdvertisementMediaScenarioTest.java:241
2x createAdvertisement 10 lines: integration-tests/…/integrationtests/level3/restapi/AuditHistoryScenarioTest.java:131
2x auditorAware 9 lines: integration-tests/…/integrationtests/level1/attachment/AttachmentRepositoryTest.java:50
2x client 9 lines: integration-tests/…/integrationtests/level1/auth/AuthorizationRequestValidatorTest.java:74
2x publicClient 9 lines: integration-tests/…/integrationtests/level1/auth/PublicClientRefreshAuthenticationProviderTest.java:100
2x promoteToModerator 9 lines: integration-tests/…/integrationtests/level3/restapi/FeedbackMatrixScenarioTest.java:784
2x createProviderProfile 8 lines: integration-tests/…/integrationtests/level3/restapi/FeedbackMatrixScenarioTest.java:802
2x stubAvailable 8 lines: marketplace-orchestrator/…/orchestrator/services/AdvertisementSaveServiceTest.java:87
2x newProviderProfile 7 lines: integration-tests/…/integrationtests/level2/orchestrator/FeedbackAccessServiceTest.java:143
2x load 7 lines: integration-tests/…/integrationtests/level2/orchestrator/OptionalStarterAbsenceTest.java:171
2x freePort 7 lines: integration-tests/…/integrationtests/level3/auth/AbstractAuthorizationServerTest.java:201
2x historyEntries 7 lines: integration-tests/…/integrationtests/level3/restapi/AdvertisementMediaScenarioTest.java:253
2x load 7 lines: marketplace-mcp/…/mcp/tools/PublicOperationPlacementTest.java:39
3x newUser 3 lines: integration-tests/…/integrationtests/level2/orchestrator/AbstractOrchestratorTransactionTest.java:68
2x Starter 6 lines: integration-tests/…/integrationtests/level2/orchestrator/OptionalStarterAbsenceTest.java:61
3x perform 3 lines: integration-tests/…/integrationtests/level2/restapi/DelegatedPassRightsTest.java:279
3x feedbackPath 3 lines: integration-tests/…/integrationtests/level3/restapi/FeedbackMatrixScenarioTest.java:852
2x flag 6 lines: integration-tests/…/integrationtests/level3/restapi/ModerationMatrixScenarioTest.java:327
2x updateTaxon 6 lines: integration-tests/…/integrationtests/level3/restapi/TaxonCatalogScenarioTest.java:354
3x descendants 3 lines: marketplace-app/…/marketplace/ui/query/elements/fields/QueryDateTimeFieldTest.java:30
2x getBody 5 lines: integration-tests/…/integrationtests/level3/restapi/AdvertisementMatrixScenarioTest.java:817
2x categoryIdsOf 4 lines: integration-tests/…/integrationtests/level3/restapi/AdvertisementMatrixScenarioTest.java:823
2x firstMediaId 4 lines: integration-tests/…/integrationtests/level3/restapi/AdvertisementMediaMatrixScenarioTest.java:214
2x authenticateAs 4 lines: marketplace-rest-api/…/restapi/api/support/RestApiMockMvcTestSupport.java:56
2x newService 3 lines: integration-tests/…/integrationtests/level1/advertisement/AdvertisementServiceCategoryFilterTest.java:42
2x limit 3 lines: integration-tests/…/integrationtests/level1/core/RateLimiterTest.java:163
2x overlap 3 lines: integration-tests/…/integrationtests/level1/feedback/FeedbackAggregateRaceTest.java:58
2x pass 3 lines: integration-tests/…/integrationtests/level2/restapi/DelegatedPassRightsTest.java:275
2x json 3 lines: integration-tests/…/integrationtests/level2/restapi/DelegatedPassRightsTest.java:303
2x basic 3 lines: integration-tests/…/integrationtests/level3/restapi/ApiAuthenticationChainScenarioTest.java:201
2x decide 3 lines: integration-tests/…/integrationtests/level3/restapi/ModerationMatrixScenarioTest.java:334
2x build 3 lines: marketplace-app/…/marketplace/fixture/SqlPredicateOutsideRepositoryFixture.java:10
2x create 3 lines: marketplace-app/…/marketplace/services/auth/InMemoryRateLimiters.java:14
2x taxon 3 lines: marketplace-app/…/marketplace/ui/views/main/header/account/ProviderProfileViewModeHandlerTest.java:81
2x write 3 lines: marketplace-app/…/orchestrator/fixture/TaxonAssignmentWriteCompliantFixture.java:13
2x mcpProperties 3 lines: marketplace-mcp/…/mcptest/McpPassProbeConfig.java:33
2x defaultSecurityFilterChain 3 lines: marketplace-mcp/…/mcptest/McpPassProbeConfig.java:43
files with inline .sql( outside *Repository*: 33, 93 calls
13 integration-tests/…/integrationtests/level2/orchestrator/ConcurrentCleanupTest.java
12 integration-tests/…/integrationtests/level2/restapi/RestAdvertisementRestoreTest.java
7 integration-tests/…/integrationtests/level1/feedback/FeedbackServiceTest.java
6 integration-tests/…/integrationtests/level1/user/BootstrapAdministratorChangelogTest.java
6 integration-tests/…/integrationtests/level1/advertisement/AdvertisementTitleSearchIndexTest.java
5 integration-tests/…/integrationtests/level1/taxon/TaxonCategoryAndCityPredicateTest.java
4 integration-tests/…/integrationtests/level2/restapi/RestCreationChannelTest.java
3 integration-tests/…/integrationtests/level2/restapi/RestAssistantLimitTest.java
3 integration-tests/…/integrationtests/level2/restapi/OptionalStarterRestAbsenceTest.java
3 integration-tests/…/integrationtests/level1/counter/DatabaseCounterTest.java
2 platform-commons/…/platform/core/model/SqlColumnTest.java
2 integration-tests/…/integrationtests/level3/mcp/AbstractMcpEndToEndTest.java
2 integration-tests/…/integrationtests/level2/orchestrator/ProviderProfileReplyVsDeleteTest.java
2 integration-tests/…/integrationtests/level2/orchestrator/ProviderProfileFeedbackCreateVsDeleteTest.java
2 integration-tests/…/integrationtests/level1/user/SharedRegistrationTest.java
```

### 14.5 result, part 2: tests that can pass on a broken product (2026-12-24, `sonnet`, nothing run)

345 files read, 138 gaps. Not re-checked; state of each: open, to consider.

| ID | Severity | Where | Fault that would stay unseen |
|---|---|---|---|
| V1 | high | `html-sanitizer-lib/…/sanitizer/HtmlSanitizerTest.java:14` | Only script tags are tried; a policy change allowing event-handler attributes or javascript: links would ship stored XSS unnoticed. |
| V2 | high | `integration-tests/…/integrationtests/level1/advertisement/AdvertisementRepositoryTest.java:345` | deleteOlderThan ignoring the retention days would purge freshly soft-deleted advertisements; no recently deleted row exists in the data. |
| V3 | high | `integration-tests/…/integrationtests/level1/advertisement/AdvertisementRepositoryTest.java:296` | findByFilter or countByFilter could list and count soft-deleted advertisements; only findAdvertisementById is checked after delete. |
| V4 | high | `integration-tests/…/integrationtests/level1/attachment/AttachmentCleanupServiceTest.java:131` | findExistingUrls never runs against SQL; if it skipped soft-deleted rows, the orphan sweep would delete files still restorable. |
| V5 | high | `integration-tests/…/integrationtests/level1/attachment/AttachmentCleanupServiceTest.java:49` | Any cutoff instant is accepted, so sweeping with cutoff now would delete files of uploads still in progress. |
| V6 | high | `integration-tests/…/integrationtests/level1/attachment/S3StorageServiceTest.java:22` | listByPrefix is never tested; ignoring its uploadedBefore filter would let cleanup delete just-uploaded files. |
| V7 | high | `integration-tests/…/integrationtests/level1/attachment/AttachmentServiceTest.java:138` | Saved rows are never inspected, so rows keeping temporary URLs, which are then deleted, would pass. |
| V8 | high | `integration-tests/…/integrationtests/level3/restapi/ModerationScenarioTest.java:170` | A hidden or violation-confirmed reply could still publish its text: only reply.hidden is asserted here and at line 123, never a null reply.text. |
| V9 | high | `marketplace-app/…/marketplace/ui/views/components/attachment/AttachmentGalleryTest.java:192` | A normal save could skip deleting removed photos or committing new uploads; no test runs a non-restore commit with pending changes. |
| V10 | high | `marketplace-orchestrator/…/orchestrator/services/AdvertisementMediaServiceTest.java:139` | addVideo could drop its edit-rights check, letting any signed-in user add videos to another user's advertisement. |
| V11 | high | `marketplace-orchestrator/…/orchestrator/services/AdvertisementMediaServiceTest.java:179` | delete could drop its edit-rights check, letting any signed-in user remove photos from another user's advertisement. |
| V12 | high | `marketplace-orchestrator/…/orchestrator/services/AdvertisementSaveServiceTest.java:97` | Saving an advertisement could stop writing category and city assignments; no test verifies taxonAssignmentWriteService.replace. |
| V13 | high | `marketplace-orchestrator/…/orchestrator/services/AdvertisementRestoreServiceTest.java:78` | Restore could skip bringing back deleted photos, categories and city; only audit capture and cache invalidation are verified. |
| V14 | high | `marketplace-orchestrator/…/orchestrator/services/AdvertisementRestoreServiceTest.java:103` | Restore could accept an entry that is not the newest; only isRestorable is tested, never its refusal inside restore. |
| V15 | high | `marketplace-orchestrator/…/orchestrator/services/AdvertisementRestoreServiceTest.java:78` | Restore could revive an advertisement whose owner account is deleted, or report success when nothing was deleted. |
| V16 | high | `marketplace-orchestrator/…/orchestrator/services/FeedbackAccessServiceTest.java:121` | Moderation queue and hidden/violation lists could drop the privilege check, exposing hidden reviews to ordinary users. |
| V17 | high | `marketplace-orchestrator/…/orchestrator/services/FeedbackAccessServiceTest.java:37` | Approve, confirm-violation and reject could drop the privilege check, letting any user moderate reviews and replies. |
| V18 | high | `marketplace-rest-api/…/restapi/api/FeedbackApiControllerTest.java:115` | A hidden reply could return its moderated text to everyone: no test here or in scenarios asserts a hidden reply text is null. |
| V19 | medium | `integration-tests/…/integrationtests/level1/advertisement/AdvertisementRepositoryTest.java:109` | Date-range and adKind filters are never exercised, so swapped, wrongly bound or ignored conditions go unnoticed. |
| V20 | medium | `integration-tests/…/integrationtests/level1/advertisement/AdvertisementStarterIndependenceTest.java:25` | The shared database already holds advertisement and user tables, so missing schema creation or a new dependency on user tables can pass. |
| V21 | medium | `integration-tests/…/integrationtests/level1/attachment/AttachmentCleanupServiceTest.java:49` | The temp/ listing is always empty, so stale temporary uploads never being deleted goes unnoticed. |
| V22 | medium | `integration-tests/…/integrationtests/level1/attachment/S3StorageServiceTest.java:59` | delete is untested and copy's source key unchecked, so wrong URL-to-key extraction leaves files undeleted or breaks commits. |
| V23 | medium | `integration-tests/…/integrationtests/level1/attachment/AttachmentRepositoryTest.java:135` | All rows are already soft-deleted before restore, so restoreMarkDeleted doing nothing still passes. |
| V24 | medium | `integration-tests/…/integrationtests/level1/attachment/AttachmentRepositoryTest.java:240` | No media-stats or getActiveUrls case has a soft-deleted row, so deleted photos could appear as main image, count or snapshot. |
| V25 | medium | `integration-tests/…/integrationtests/level1/attachment/AttachmentSnapshotRepositoryTest.java:81` | Each entity has one snapshot, so getPrevUrls or findLatestId returning the oldest instead of newest passes. |
| V26 | medium | `integration-tests/…/integrationtests/level1/attachment/AttachmentSnapshotServiceTest.java:56` | Previous URLs are always empty, so a broken before/after diff or snapshots recorded without any change pass. |
| V27 | medium | `integration-tests/…/integrationtests/level1/audit/AuditLogRepositoryTest.java:368` | No test asserts timeline order, only paged-equals-full and membership, so ignored or inverted sorting passes. |
| V28 | medium | `integration-tests/…/integrationtests/level1/auth/CimdDocumentFetcherTest.java:170` | The response timeout alone satisfies this, so a broken overall deadline lets a trickling server hold fetch permits indefinitely. |
| V29 | medium | `integration-tests/…/integrationtests/level2/orchestrator/FeedbackAccessServiceTest.java:328` | The queue holds one item, so ignored author and reason filters still pass: moderators could get unfiltered results. |
| V30 | medium | `integration-tests/…/integrationtests/level2/orchestrator/FeedbackAccessServiceTest.java:288` | Moderation queue sorting by type or date could be ignored or reversed; only size and membership are asserted. |
| V31 | medium | `integration-tests/…/integrationtests/level2/orchestrator/ConcurrentCleanupTest.java:133` | Audit cleanup could delete the recent entry and keep the expired one; only the remaining count is asserted. |
| V32 | medium | `integration-tests/…/integrationtests/level2/orchestrator/ConcurrentCleanupTest.java:183` | Attachment snapshot cleanup could remove the recent snapshot and keep the expired one; only the count is asserted. |
| V33 | medium | `integration-tests/…/integrationtests/level1/user/UserServiceTest.java:135` | A deletion audit written for a refused delete goes unseen: the unstubbed audit provider never reaches auditPort, so never() always passes. |
| V34 | medium | `integration-tests/…/integrationtests/level1/user/UserPreferencesRepositoryTest.java:83` | Legacy settings could fail to deserialize and silently reset: every asserted value equals the fallback default. |
| V35 | medium | `integration-tests/…/integrationtests/level1/user/UserSettingsDtoTest.java:16` | Losing the default for feedbackPageSize or moderationPageSize would load old settings with page size 0; neither missing key is tested. |
| V36 | medium | `integration-tests/…/integrationtests/level1/taxon/TaxonAssignmentRepositoryTest.java:70` | Unassign ignoring entity id or type would strip the taxon from other entities; only one entity exists. |
| V37 | medium | `integration-tests/…/integrationtests/level1/taxon/TaxonPortTranslationFallbackTest.java:75` | Default-locale fallback could be removed: only an English translation exists, so any-translation fallback returns the same name. |
| V38 | medium | `integration-tests/…/integrationtests/level1/taxon/TaxonServiceTest.java:163` | Service create could persist no or wrong translations; only a non-null id is asserted. |
| V39 | medium | `integration-tests/…/integrationtests/level1/auth/ResourceAudienceTokenCustomizerTest.java:80` | The refresh-token default-audience guard is untested: removing it would let a refresh switch an MCP token to the API audience. |
| V40 | medium | `integration-tests/…/integrationtests/level1/core/InMemoryCounterTest.java:19` | Window expiry is never tested, so in-memory rate limits could never reset or slide with each access. |
| V41 | medium | `integration-tests/…/integrationtests/level1/providerprofile/ProviderProfileStarterIndependenceTest.java:24` | The shared database already holds other starters' tables, so a reintroduced provider-to-user schema dependency can go unseen. |
| V42 | medium | `integration-tests/…/integrationtests/level3/restapi/AdvertisementPaginationScenarioTest.java:103` | Advertisement createdAtEnd, updatedAtStart and updatedAtEnd filters could be ignored; only reversed ranges are tested, despite the claimed full filter spectrum. |
| V43 | medium | `integration-tests/…/integrationtests/level3/restapi/AdvertisementPaginationScenarioTest.java:302` | Default order by createdAt instead of updatedAt passes, because both timestamps are forced identical. |
| V44 | medium | `integration-tests/…/integrationtests/level3/restapi/AuditHistoryScenarioTest.java:68` | The REST audit timeline could return no entries or wrong entries to an administrator; only status and count-header presence are asserted. |
| V45 | medium | `integration-tests/…/integrationtests/level3/restapi/ProviderProfileMatrixScenarioTest.java:122` | Ten-category limit could be removed: the eleven ids do not exist, so unknown-taxon validation returns the same 400. |
| V46 | medium | `integration-tests/…/integrationtests/level3/restapi/ProviderProfileMatrixScenarioTest.java:743` | REST profile restore could return 200 while restoring nothing or the wrong snapshot; no restored field is read back. |
| V47 | medium | `integration-tests/…/integrationtests/level3/restapi/UserMatrixScenarioTest.java:60` | Email 254-character limit could be removed: the 243-character local part already fails @Email, which still gives 400. |
| V48 | medium | `integration-tests/…/integrationtests/level3/restapi/UserPaginationScenarioTest.java:168` | Sort by id or role could be ignored: the id case has one row and the role case has identical roles. |
| V49 | medium | `integration-tests/…/integrationtests/level3/restapi/UserPaginationScenarioTest.java:132` | Sort by updatedAt for users could be ignored or inverted; the all-fields sort test never requests it. |
| V50 | medium | `integration-tests/…/integrationtests/level3/restapi/UserPaginationScenarioTest.java:89` | createdAtEnd and updatedAt range filters for users could be ignored; only start-after-end rejection and createdAtStart are checked. |
| V51 | medium | `integration-tests/…/integrationtests/level3/restapi/ProviderProfilePaginationScenarioTest.java:72` | createdAtEnd and updatedAt range filters for provider profiles could be ignored; only createdAtStart has a positive case. |
| V52 | medium | `marketplace-app/…/marketplace/config/AuditableSnapshotSubtypesTest.java:31` | A snapshot field lost in serialization would stay unseen: the round trip compares only the class, not the values. |
| V53 | medium | `marketplace-app/…/marketplace/ui/views/components/attachment/AttachmentGalleryTest.java:100` | Restore with new files could skip restoreToUrls, leaving removed photos in place; only commitTempUploads and the returned id are checked. |
| V54 | medium | `marketplace-app/…/marketplace/ui/views/main/tabs/advertisements/overlay/modes/AdvertisementFormOverlayModeHandlerChangesTest.java:118` | A successful save could omit completeCommit, keeping pending gallery changes; the test itself resets the gallery flag before afterSave. |
| V55 | medium | `marketplace-app/…/marketplace/ui/views/services/pagination/SettingsPaginationServiceTest.java:36` | A page-size change could reach no bar at all; all three tests are negative, with no attached bar expected to update. |
| V56 | medium | `marketplace-app/…/marketplace/ui/views/main/tabs/referencedata/CategoryManagementViewTest.java:128` | The screen could request the wrong page, size or sort; getPageByType arguments for them are matched with any(). |
| V57 | medium | `marketplace-app/…/marketplace/ui/views/main/tabs/referencedata/CategoryManagementViewTest.java:129` | Rows or their usage counts could fail to render; no test returns a non-empty page, so never-getUsageCounts has no positive control. |
| V58 | medium | `marketplace-mcp/…/mcp/tools/AdvertisementMediaToolsTest.java:42` | Uploaded files could carry wrong bytes, such as undecoded base64 text; only part names and content types are asserted. |
| V59 | medium | `marketplace-app/…/marketplace/services/security/AccessEvaluatorTest.java:19` | isStrictOwner could allow admins, moderators or anyone to reply or edit settings; no test calls it. |
| V60 | medium | `marketplace-orchestrator/…/orchestrator/services/FeedbackAccessServiceTest.java:107` | flagFeedback could never flag the review in the port; the test verifies only the promotion refresh. |
| V61 | medium | `marketplace-orchestrator/…/orchestrator/services/FeedbackAccessServiceTest.java:37` | Flag, approve, confirm and reject could record no or wrong audit history entries. |
| V62 | medium | `marketplace-orchestrator/…/orchestrator/services/AdvertisementMediaServiceTest.java:149` | recordMediaChange is only mocked here and untested in the save-service tests; gallery changes could leave no history entry. |
| V63 | medium | `marketplace-orchestrator/…/orchestrator/services/EntityExistenceServiceTest.java:62` | A type could be routed to another domain's port; every port answers the same set and the absent case empties all ports. |
| V64 | medium | `marketplace-orchestrator/…/orchestrator/services/PromotionRefreshServiceTest.java:125` | recountOnStartup could do nothing; only absence of an exception is checked, never that the recount runs. |
| V65 | medium | `marketplace-orchestrator/…/orchestrator/services/ProviderProfileSaveServiceTest.java:278` | The port's refusal of a forbidden SUPPORT profile could stop becoming access-denied, giving a server error. |
| V66 | medium | `marketplace-orchestrator/…/orchestrator/services/SnapshotRestoreServiceTest.java:113` | Gallery restore could return null or an old snapshot id, pointing history at the wrong gallery; the callback result is discarded. |
| V67 | medium | `marketplace-rest-api/…/restapi/api/ModerationApiControllerTest.java:72` | Queue filters (types, statuses, author, reason, dates) could be silently ignored: the filter is matched with any() and never inspected. |
| V68 | medium | `marketplace-rest-api/…/restapi/api/AuditApiControllerTest.java:68` | Audit timeline filters could be silently ignored or unbound: every stub matches the filter with any(). |
| V69 | medium | `marketplace-rest-api/…/restapi/api/UserApiControllerTest.java:412` | Settings PATCH could drop changes to any page size except adsPageSize: saved DTO is matched with any() and only adsPageSize is asserted. |
| V70 | medium | `marketplace-rest-api/…/restapi/api/error/ApiExceptionHandlerTest.java:79` | Last-administrator and deleted-taxon refusals could answer a status other than 409: only message bodies are asserted. |
| V71 | medium | `marketplace-orchestrator/…/orchestrator/services/UserDeleteServiceTest.java:57` | Cascade delete could run outside one transaction, leaving a half-deleted account: nothing checks that deletions happen inside the transaction callback. |
| V72 | medium | `query-lib/…/query/filter/SqlConditionTest.java:108` | A before() date or number filter could use the wrong comparison operator: only its null input is tested. |
| V73 | medium | `query-lib/…/query/sort/OrderByBuilderTest.java:105` | Declared default ordering could be dropped whenever the caller sorts: directional fields are only tested with an empty Sort. |
| V74 | medium | `marketplace-rest-api/…/restapi/api/UserApiControllerTest.java:90` | Registration could pass a constant client address, making one shared rate limit for all: register arguments are never verified. |
| V75 | low | `integration-tests/…/integrationtests/level1/advertisement/AdvertisementTitleSearchIndexTest.java:53` | The test explains hand-written SQL, so a repository title clause that cannot use the trigram index goes unnoticed. |
| V76 | low | `integration-tests/…/integrationtests/level1/attachment/AttachmentServiceTransactionTest.java:97` | The stored file's deletion after a failed upload is never verified, so orphaned objects would go unnoticed. |
| V77 | low | `integration-tests/…/integrationtests/level1/auth/CimdDocumentFetcherTest.java:202` | Without any block, connecting to 10.0.0.1 also times out with CimdFetchException within the limit. |
| V78 | low | `integration-tests/…/integrationtests/level1/auth/CimdRegisteredClientRepositoryTest.java:105` | Cache and refusal expiry are never reached, so clients cached or refused forever would pass. |
| V79 | low | `integration-tests/…/integrationtests/level1/auth/CimdRegisteredClientRepositoryTest.java:291` | The stub answers at once and reads need not overlap, so missing single-flight fetching can pass. |
| V80 | low | `integration-tests/…/integrationtests/level1/auth/RefreshRotationIntegrationTest.java:188` | Overlap is not forced; sequential refreshes give the same outcome, so a non-atomic reuse check can pass. |
| V81 | low | `integration-tests/…/integrationtests/level2/orchestrator/FeedbackAccessServiceTest.java:253` | Wrong or blank author names pass, because only the map key is asserted. |
| V82 | low | `integration-tests/…/integrationtests/level2/orchestrator/ConcurrentCleanupTest.java:145` | Contact cleanup could delete the recent view instead of the expired one; only the count is asserted. |
| V83 | low | `integration-tests/…/integrationtests/level2/orchestrator/ConcurrentCleanupTest.java:184` | Cleanup could also delete the recent attachment's file from storage; no check forbids other storage deletions. |
| V84 | low | `integration-tests/…/integrationtests/level1/user/UserServiceTest.java:240` | Registration could store the raw password: encode() is verified, but the saved user's passwordHash is never asserted. |
| V85 | low | `integration-tests/…/integrationtests/level1/user/UserPreferencesRepositoryTest.java:68` | Registration could create no preferences row: missing rows also yield null locale and default settings. |
| V86 | low | `integration-tests/…/integrationtests/level1/user/UserRepositoryTest.java:153` | Soft delete could store no or wrong deleted_by; despite the test name, it is never asserted. |
| V87 | low | `integration-tests/…/integrationtests/level1/taxon/TaxonServiceTest.java:119` | Restore's handling of deleted_by is unasserted; the test comment says it is kept, while the repository clears it. |
| V88 | low | `integration-tests/…/integrationtests/level1/taxon/TaxonRepositoryTest.java:404` | An updatedAtStart filter that excludes everything passes, because it is only tested expecting an empty result. |
| V89 | low | `integration-tests/…/integrationtests/level1/promotion/PromotionPlacementRepositoryTest.java:123` | Removing a placement could ignore entity type and drop another type's same id; no such row exists. |
| V90 | low | `integration-tests/…/integrationtests/level1/query/EndOfDayBindTest.java:41` | Product date filters could revert to nanosecond end-of-day: the test exercises only Postgres with its own literal. |
| V91 | low | `integration-tests/…/integrationtests/level3/restapi/FeedbackScenarioTest.java:316` | A rejected second flag could still overwrite the first reason: both send the same reason and it is never read back. |
| V92 | low | `integration-tests/…/integrationtests/level3/restapi/FeedbackScenarioTest.java:198` | A REST reply edit answering 200 but saving nothing passes; the text is never read before the reply is deleted. |
| V93 | low | `integration-tests/…/integrationtests/level3/restapi/AuditHistoryScenarioTest.java:105` | The "restores with PUT" update sends values equal to the current ones, so a PUT that changes nothing passes. |
| V94 | low | `integration-tests/…/integrationtests/level3/restapi/ContactScenarioTest.java:81` | A reveal limit shared by all visitor addresses passes; no other address is tried after the 429. |
| V95 | low | `integration-tests/…/integrationtests/level3/restapi/AdvertisementMatrixScenarioTest.java:591` | A 415 answer without the Accept-Patch header passes, because the header is asserted only when present. |
| V96 | low | `integration-tests/…/integrationtests/level2/orchestrator/FeedbackCommentWriteServiceTest.java:192` | The "admin" is created with the default USER role, so an administrator override on editing replies passes this test. |
| V97 | low | `integration-tests/…/integrationtests/level2/orchestrator/FeedbackCommentWriteServiceTest.java:166` | Any exception, including an unrelated crash, counts as refusing the second reply. |
| V98 | low | `integration-tests/…/integrationtests/level2/orchestrator/OptionalStarterAbsenceTest.java:96` | An orchestrator isAvailable() always returning false passes; availability checks run only with the starter absent, never present. |
| V99 | low | `integration-tests/…/integrationtests/level3/auth/AuthorizationServerScenarioTest.java:184` | A connection attempt to a private address that fails quickly still yields 400 under two seconds, despite "before any connection". |
| V100 | low | `integration-tests/…/integrationtests/level3/auth/AuthorizationServerLimitsTest.java:39` | A registration or fetch limit shared across all addresses passes, though the class claims per-address limits. |
| V101 | low | `integration-tests/…/integrationtests/level3/mcp/McpToolRightsTest.java:72` | A marked tool answering 401 or 500 to the administrator's API key passes, since only 403 is rejected. |
| V102 | low | `integration-tests/…/integrationtests/level3/restapi/ProviderProfilePaginationScenarioTest.java:187` | sort=updatedAt could be ignored: only desc is requested, which matches the default order, and asc is never tested. |
| V103 | low | `integration-tests/…/integrationtests/level3/restapi/UserPaginationScenarioTest.java:150` | Sort by email could actually sort by name: both fields order the three users identically. |
| V104 | low | `integration-tests/…/integrationtests/level3/restapi/MyAccountMatrixScenarioTest.java:192` | A JSON settings PATCH omitting a field could reset it; only status 200 is checked, no value read back. |
| V105 | low | `integration-tests/…/integrationtests/level3/restapi/ProviderProfileMatrixScenarioTest.java:688` | The Accept-Patch header could disappear from the 415 response, because the assertion runs only when the header exists. |
| V106 | low | `integration-tests/…/integrationtests/level3/restapi/TaxonCatalogScenarioTest.java:59` | Listing with type=CITY could always return empty; no test lists an existing city as a positive control. |
| V107 | low | `integration-tests/…/integrationtests/level3/restapi/TaxonCatalogScenarioTest.java:261` | Restoring a taxon snapshot could leave the Ukrainian translation unrestored; only the English name is read back. |
| V108 | low | `marketplace-app/…/marketplace/services/auth/SubjectAuthenticationProviderTest.java:153` | A non-atomic attempt limiter could pass: the mocked password check returns instantly, so the concurrent calls need not overlap. |
| V109 | low | `marketplace-app/…/marketplace/ui/views/main/tabs/timeline/query/TimelineQueryBlockTest.java:51` | The actor row could register a do-nothing handler, never highlighting Apply; only "not the action block" is asserted. |
| V110 | low | `marketplace-app/…/marketplace/ui/views/main/tabs/moderation/ModerationViewTest.java:79` | Cards already shown could stay visible after moderation rights are lost; the list is empty before refresh. |
| V111 | low | `marketplace-app/…/marketplace/ui/views/main/tabs/timeline/TimelineViewTest.java:50` | Audit rows already shown could stay visible to a caller who lost access; the feed is never seeded. |
| V112 | low | `marketplace-app/…/marketplace/ui/views/components/overlay/AbstractEntityOverlaySaveTest.java:59` | After a stale write the form could be left without afterSave(false), Save state wrong; only the notification is verified. |
| V113 | low | `marketplace-app/…/marketplace/ui/views/main/header/account/ApiKeysViewModeHandlerTest.java:123` | An unexpected revoke failure could escape and break the tab; only already-revoked and not-found exceptions are exercised. |
| V114 | low | `marketplace-orchestrator/…/orchestrator/services/ProviderProfileSaveServiceTest.java:231` | Clearing all contact fields of an existing contact could be skipped, leaving removed phone numbers public. |
| V115 | low | `marketplace-orchestrator/…/orchestrator/services/ProviderProfileSaveServiceTest.java:339` | Deletion history could lose contact channels or read them after deletion; the lookup is empty and channels are unasserted. |
| V116 | low | `marketplace-orchestrator/…/orchestrator/services/ProviderProfileSaveServiceTest.java:360` | A failed profile delete could still consume the daily deletion limit; no failing-delete test exists. |
| V117 | low | `marketplace-orchestrator/…/orchestrator/services/AdvertisementSaveServiceTest.java:282` | Delete could read the history snapshot after clearing categories and photos; stubs return the same data regardless of order. |
| V118 | low | `marketplace-orchestrator/…/orchestrator/services/AdvertisementSaveServiceTest.java:293` | Delete could soft-delete the photos of a wrong entity; softDeleteAll accepts any reference. |
| V119 | low | `marketplace-orchestrator/…/orchestrator/services/AdvertisementSaveServiceTest.java:235` | Rollback after gallery files moved could log no orphan warning; registerOnRollback is never verified, also for media uploads. |
| V120 | low | `marketplace-orchestrator/…/orchestrator/services/AssistantWriteLimitsTest.java:66` | Profile creations could share the advertisement creation budget; no test shows one stays open when the other is exhausted. |
| V121 | low | `marketplace-orchestrator/…/orchestrator/services/AssistantWriteLimitsTest.java:39` | The daily window could be seconds long, letting a delegated pass exceed limits; duration is never asserted. |
| V122 | low | `marketplace-orchestrator/…/orchestrator/services/LoginAttemptLimiterTest.java:59` | The sign-in lockout window could be far shorter than 15 minutes; neither retryAfter nor the duration is asserted. |
| V123 | low | `marketplace-orchestrator/…/orchestrator/services/LoginAttemptLimiterTest.java:84` | A non-atomic check-then-count could still pass, because the tiny calls released by the latch need not overlap. |
| V124 | low | `marketplace-orchestrator/…/orchestrator/services/AuditQueryServiceTest.java:70` | Timeline page and count could return nothing to administrators; only the denied case is tested. |
| V125 | low | `marketplace-orchestrator/…/orchestrator/services/AdvertisementAuditEnrichServiceTest.java:280` | The hook-absent case never simulates absence; the unstubbed mock returns null, so absence handling could break unnoticed. |
| V126 | low | `marketplace-orchestrator/…/orchestrator/services/SnapshotRestoreServiceTest.java:247` | Restoring settings could lose the taxon page size; it is never asserted, here or in SnapshotMapperTest. |
| V127 | low | `marketplace-orchestrator/…/orchestrator/cache/PublicContentCacheTest.java:26` | Public content could never expire or grow without bound; lifetime and maximum size are untested. |
| V128 | low | `marketplace-mcp/…/mcp/tools/ToolNamesTest.java:56` | Two tools registered under one name would pass, because names are collected into a set before comparison. |
| V129 | low | `marketplace-rest-api/…/restapi/api/AdvertisementApiControllerTest.java:101` | Create could drop or swap request fields (categories, city, description): the saved DTO is matched with any(). |
| V130 | low | `marketplace-rest-api/…/restapi/api/ProviderProfileApiControllerTest.java:101` | Create could drop or swap about, contacts, categories or city: the saved DTO is matched with any(). |
| V131 | low | `marketplace-rest-api/…/restapi/api/AdvertisementApiControllerTest.java:156` | List could return items without categories, author or media: enrichment stubs are lenient identity and never verified. |
| V132 | low | `marketplace-rest-api/…/restapi/api/ProviderProfileApiControllerTest.java:145` | List could return profiles without categories, city or author: enrichment stubs are lenient identity and never verified. |
| V133 | low | `marketplace-rest-api/…/restapi/api/AdvertisementMediaApiControllerTest.java:90` | Upload could swap filename and content type or lose the size: uploaded items are matched with anyList(). |
| V134 | low | `marketplace-rest-api/…/restapi/api/ContactApiControllerTest.java:88` | A hardcoded 127.0.0.1 client address would pass, sharing one reveal limit among all visitors: tests use only the mock default address. |
| V135 | low | `marketplace-rest-api/…/restapi/api/paging/PageLinkHeaderBuilderTest.java:35` | prev, first and next links could point to each other's pages: page numbers and rel values are asserted independently. |
| V136 | low | `marketplace-orchestrator/…/orchestrator/services/UserPurgeEligibilityServiceTest.java:69` | Provider-profile owners could be ignored when the advertisement module is installed, purging them: both ports are never present together. |
| V137 | low | `marketplace-orchestrator/…/orchestrator/services/UserProfileServiceTest.java:273` | Ads, users, profiles, feedback or moderation page size could read the wrong setting: only the timeline resolver is tested. |
| V138 | low | `query-lib/…/query/filter/SqlFilterBuilderTest.java:25` | Absent filter values could break the WHERE clause or the prefix overload could misbehave: no test passes a null condition or prefix. |

### 14.9 plan: Playwright overlap and gaps (2026-12-24, done)

Read-only, two `sonnet` agents. (a) For each of the 138 gaps of 14.5 and T1-T8 of 14.3: does a Playwright
scenario catch the same product fault (spec and line), partly, no, or not reachable from the UI. (b) Gaps
of Playwright itself: user flows and product rules that no scenario checks, and assertions that pass on a
broken product, without repeating 2.x. Both results are written here.

### 14.9 result (2026-12-24, two `sonnet` agents, nothing run; not re-checked)

Overlap of the 146 test gaps with Playwright: no 53, unreachable-from-ui 35, caught 35, partly 23.

| Gap | Playwright | Where | Note |
|---|---|---|---|
| T1 | unreachable-from-ui | - | Needs an absent optional starter; Playwright runs the full stack. |
| T2 | unreachable-from-ui | - | Absent-starter sweep; test-harness weakness, no product path in the full stack. |
| T3 | unreachable-from-ui | - | rejectFeedback and rejectComment have no caller in UI or REST. |
| T4 | no | - | Confirm, flag and delegated-pass limit races are never sent concurrently. |
| T5 | no | - | No scenario asserts feedback order by date. |
| T6 | no | - | No scenario obtains a delegated pass or tries issuing a key with it. |
| T7 | caught | 05-marketplace-advertisement-flow.spec.js:483, 05-marketplace-advertisement-flow.spec.js:433 | API-created shows badge; UI-created shows none. |
| T8 | unreachable-from-ui | - | Depends on disabled dev tools; runner spec skips then. |
| V1 | no | - | Only title markup is injected; no handler or javascript: link in description. |
| V2 | unreachable-from-ui | - | Retention purge job; no retention time passes. |
| V3 | caught | 07-marketplace-delete-flow.spec.js:128 | Deleted advertisement must leave the filtered list and count. |
| V4 | unreachable-from-ui | - | Orphan sweep job never runs in scenarios. |
| V5 | unreachable-from-ui | - | Cleanup cutoff instant; sweep not triggerable. |
| V6 | unreachable-from-ui | - | Storage listing used only by the sweep. |
| V7 | no | - | Saved UI images are never fetched; only src or element presence checked. |
| V8 | caught | 10-rest-api-flow.spec.js:284 | Confirmed-violation reply text must be null. |
| V9 | caught | _flows/advertisement.flow.js:245, _flows/advertisement.flow.js:247 | Card media count after deleting all and after new uploads. |
| V10 | no | - | No non-owner video add attempted through API. |
| V11 | no | - | No non-owner media delete attempted through API. |
| V12 | caught | _flows/advertisement.flow.js:482, _flows/advertisement.flow.js:487 | Saved categories and city must show on the card. |
| V13 | caught | 07-marketplace-delete-flow.spec.js:202, 07-marketplace-delete-flow.spec.js:204 | Restored ad must show category, city and three media. |
| V14 | partly | 07-marketplace-delete-flow.spec.js:248 | Only button absence on older rows; restore call with old entry never tried. |
| V15 | no | - | No restore with deleted owner or nothing deleted. |
| V16 | partly | 11-api-flow-runner.spec.js:102 | Collection expects 403 on queue only; needs dev tools; hidden lists unchecked. |
| V17 | partly | 11-api-flow-runner.spec.js:102 | Only approve expects 403; confirm-violation unchecked; reject has no endpoint. |
| V18 | caught | 10-rest-api-flow.spec.js:284 | Public list must carry null text for hidden reply. |
| V19 | caught | 06-seed-filter-sort-pagination.spec.js:207, _flows/filter.flow.js:496 | Adkind and date filters asserted; full run only. |
| V20 | unreachable-from-ui | - | Schema creation and table dependencies are not observable. |
| V21 | unreachable-from-ui | - | Temporary-upload cleanup job. |
| V22 | partly | _flows/advertisement.flow.js:463 | Broken copy would fail saving media; storage deletion never observed. |
| V23 | caught | _flows/advertisement.flow.js:862, 07-marketplace-delete-flow.spec.js:204 | Restore must bring back three media. |
| V24 | caught | _flows/advertisement.flow.js:243 | After deleting all media the card must have no thumbnail. |
| V25 | partly | _flows/advertisement.flow.js:641 | Unchanged media dash check may break with oldest previous snapshot. |
| V26 | caught | _flows/advertisement.flow.js:607 | Diff must name removed YouTube media with arrow. |
| V27 | caught | 07-marketplace-delete-flow.spec.js:247, 07-marketplace-delete-flow.spec.js:248 | Newest Deleted row first must hold the restore button. |
| V28 | unreachable-from-ui | - | Needs a trickling external metadata server. |
| V29 | caught | 04-provider-profile-flow.spec.js:1835, 04-provider-profile-flow.spec.js:1841 | Author and reason filters assert four cards. |
| V30 | no | - | Only the default sort status line is read; card order never asserted. |
| V31 | unreachable-from-ui | - | Audit retention cleanup job. |
| V32 | unreachable-from-ui | - | Snapshot retention cleanup job. |
| V33 | no | - | Refused own deletion checks 403 only, not audit. |
| V34 | unreachable-from-ui | - | Needs legacy stored settings. |
| V35 | unreachable-from-ui | - | Needs stored settings missing keys. |
| V36 | partly | 04-provider-profile-flow.spec.js:1574 | Sibling profile keeps category after delete; type and advertisement cases unchecked. |
| V37 | no | - | Every seeded taxon has both translations. |
| V38 | caught | 03-marketplace-promotion-flow.spec.js:461, 03-marketplace-promotion-flow.spec.js:996 | Created names must be listed in both languages. |
| V39 | no | - | No refresh-token exchange is performed. |
| V40 | unreachable-from-ui | - | Window expiry needs waiting; in-memory store. |
| V41 | unreachable-from-ui | - | Schema dependency not observable. |
| V42 | partly | _flows/filter.flow.js:503 | Created-end past date checked; updated range only today. Full run only. |
| V43 | no | - | Default advertisement order after an edit is never asserted. |
| V44 | partly | 10-rest-api-flow.spec.js:386 | Empty timeline caught; wrong entries not. |
| V45 | no | - | Eleven categories are never submitted. |
| V46 | no | 10-rest-api-flow.spec.js:174 | REST profile restore checks status only. |
| V47 | no | - | Over-254-character email never submitted. |
| V48 | caught | _flows/filter.flow.js:419, _flows/filter.flow.js:422 | ID and role sorting assert first rows; full run only. |
| V49 | partly | _flows/filter.flow.js:452 | Ignored updated sort caught; inversion not. Full run only. |
| V50 | partly | _flows/filter.flow.js:503 | createdAtEnd checked; updatedAt range only today. |
| V51 | partly | 04-provider-profile-flow.spec.js:1031, _flows/filter.flow.js:503 | createdAtEnd checked; updatedAt range only lower-bounded count. |
| V52 | partly | _flows/advertisement.flow.js:603 | Many diff fields asserted, not every snapshot field. |
| V53 | caught | _flows/advertisement.flow.js:862 | Restored form must hold all three media. |
| V54 | caught | _flows/advertisement.flow.js:189 | Discard must be disabled after save. |
| V55 | caught | 06-seed-filter-sort-pagination.spec.js:475, 06-seed-filter-sort-pagination.spec.js:483 | Lists must follow new page sizes. |
| V56 | caught | 03-marketplace-promotion-flow.spec.js:807, 03-marketplace-promotion-flow.spec.js:888 | Page, page size and reverse name sort asserted. |
| V57 | partly | 03-marketplace-promotion-flow.spec.js:461 | Rows asserted; usage counts never. |
| V58 | no | - | No MCP upload bytes are compared. |
| V59 | caught | 04-provider-profile-flow.spec.js:1250, 04-provider-profile-flow.spec.js:722 | Admin gets no Reply button or foreign settings Save. |
| V60 | caught | 04-provider-profile-flow.spec.js:1634 | Reported review must show censored. |
| V61 | no | - | No scenario reads history of moderation actions. |
| V62 | caught | _flows/advertisement.flow.js:283 | Media-only save must add a history version. |
| V63 | partly | 04-provider-profile-flow.spec.js:692 | Contact reveal depends on existence check; matching ids could mask misrouting. |
| V64 | unreachable-from-ui | - | Startup recount not observable. |
| V65 | no | - | Owner never requests SUPPORT through API. |
| V66 | partly | _flows/advertisement.flow.js:882 | Restore diff checked; returned snapshot id not. |
| V67 | partly | 04-provider-profile-flow.spec.js:1590 | REST queue reasonText only; other REST filters untested. |
| V68 | no | 10-rest-api-flow.spec.js:386 | REST timeline filters never verified. |
| V69 | no | 10-rest-api-flow.spec.js:401 | Only adsPageSize patched and asserted. |
| V70 | no | - | Last-administrator and deleted-taxon refusal statuses never requested. |
| V71 | unreachable-from-ui | - | Needs a failure mid-cascade. |
| V72 | caught | _flows/filter.flow.js:503, 06-seed-filter-sort-pagination.spec.js:328 | Past end date and ID range counts asserted; full run only. |
| V73 | no | - | No check depends on list defaults under a caller sort. |
| V74 | partly | 02-marketplace-authentication-flow.spec.js:261 | Forwarded address probe assumes per-address budget. |
| V75 | unreachable-from-ui | - | Index usage is performance only. |
| V76 | unreachable-from-ui | - | Needs a failing upload transaction. |
| V77 | no | - | No private-address client metadata request. |
| V78 | unreachable-from-ui | - | Cache expiry needs elapsed time. |
| V79 | unreachable-from-ui | - | Outbound fetch count not observable. |
| V80 | no | - | No refresh rotation at all. |
| V81 | caught | 04-provider-profile-flow.spec.js:1734 | Each reviewer name must appear in the feedback panel. |
| V82 | unreachable-from-ui | - | Contact view cleanup job. |
| V83 | unreachable-from-ui | - | Attachment cleanup job and storage. |
| V84 | caught | _flows/auth.flow.js:72, _flows/auth.flow.js:73 | Sign-in after sign-up would fail. |
| V85 | partly | 02-marketplace-authentication-flow.spec.js:148 | Saved locale must survive re-login. |
| V86 | unreachable-from-ui | - | deleted_by is never shown. |
| V87 | unreachable-from-ui | - | deleted_by is never shown. |
| V88 | no | - | Updated-date taxon filter never used. |
| V89 | unreachable-from-ui | - | Only provider profiles receive promotions in any scenario path. |
| V90 | unreachable-from-ui | - | Needs a record at end-of-day boundary. |
| V91 | no | - | No second flag followed by reason check. |
| V92 | partly | 04-provider-profile-flow.spec.js:1363 | UI reply edit verified; REST edit checks status only. |
| V93 | caught | 10-rest-api-flow.spec.js:354 | Title set by PUT must survive the later patch. |
| V94 | no | - | Reveal limit never exhausted. |
| V95 | no | - | No 415 request. |
| V96 | no | - | Admin editing another's reply never attempted. |
| V97 | caught | 11-api-flow-runner.spec.js:102 | Collection expects 409 for second reply; needs dev tools. |
| V98 | caught | 04-provider-profile-flow.spec.js:299, 04-provider-profile-flow.spec.js:300 | Unavailable features would hide tabs. |
| V99 | no | - | No private-address request. |
| V100 | no | - | Registration and fetch limits never exhausted. |
| V101 | partly | 11-api-flow-runner.spec.js:437 | MCP flows fail on unexpected errors, only for tools they call. |
| V102 | partly | 04-provider-profile-flow.spec.js:984 | UI ascending sort asserted; REST sort parameter not. |
| V103 | no | - | Seeded names and emails order identically. |
| V104 | no | 10-rest-api-flow.spec.js:401 | Omitted settings fields never read back. |
| V105 | no | - | No 415 request. |
| V106 | caught | 10-rest-api-flow.spec.js:107 | Created city must be listed by type=CITY. |
| V107 | no | 03-marketplace-promotion-flow.spec.js:554 | Restore reads English name only. |
| V108 | no | - | No parallel sign-in attempts. |
| V109 | no | - | Actor highlight never asserted. |
| V110 | no | - | Rights are never revoked on an open moderation tab. |
| V111 | no | - | Access is never revoked on an open timeline. |
| V112 | no | 05-marketplace-advertisement-flow.spec.js:510 | Stale save checks notification only. |
| V113 | unreachable-from-ui | - | Needs an unexpected revoke failure. |
| V114 | no | - | Contacts are never cleared. |
| V115 | no | - | Deletion history contacts never read. |
| V116 | unreachable-from-ui | - | Needs a failing delete. |
| V117 | caught | 07-marketplace-delete-flow.spec.js:202, 07-marketplace-delete-flow.spec.js:203 | Restore after delete must show category and city. |
| V118 | no | - | Other entities' photos not checked after delete. |
| V119 | unreachable-from-ui | - | Log warning on rollback. |
| V120 | no | - | No delegated-pass creation budgets. |
| V121 | no | - | Delegated-pass window length never read. |
| V122 | no | 02-marketplace-authentication-flow.spec.js:232 | 429 status only; lockout duration or Retry-After not read. |
| V123 | no | - | No parallel login attempts. |
| V124 | caught | 06-seed-filter-sort-pagination.spec.js:608 | Admin timeline count must be 23; full run only. |
| V125 | unreachable-from-ui | - | Needs an absent hook. |
| V126 | no | 06-seed-filter-sort-pagination.spec.js:502 | Restore never asserts taxon page size. |
| V127 | unreachable-from-ui | - | Cache lifetime and size not observable. |
| V128 | caught | 11-api-flow-runner.spec.js:336, 11-api-flow-runner.spec.js:338 | Tool names must equal API operation ids. |
| V129 | caught | 07-marketplace-delete-flow.spec.js:202, 07-marketplace-delete-flow.spec.js:204 | API-created category, city, description later shown. |
| V130 | caught | 04-provider-profile-flow.spec.js:526, 04-provider-profile-flow.spec.js:538 | API-created profile category, about, city, contacts shown. |
| V131 | no | - | REST advertisement list fields never asserted. |
| V132 | no | - | REST profile list fields never asserted. |
| V133 | partly | 10-rest-api-flow.spec.js:331 | Served content type checked; filename and size not. |
| V134 | no | - | Reveal limit per address untested. |
| V135 | no | - | Link headers never read. |
| V136 | unreachable-from-ui | - | Purge eligibility job. |
| V137 | partly | 06-seed-filter-sort-pagination.spec.js:475, 04-provider-profile-flow.spec.js:1756 | Ads, users, feedback, moderation sizes asserted; provider profiles not. |
| V138 | caught | 06-seed-filter-sort-pagination.spec.js:182 | Filtering with other fields empty must return all. |

Own gaps of Playwright (28); state: open, to consider.

| ID | Severity | Kind | Where | Fault that would stay unseen |
|---|---|---|---|---|
| P1 | high | missing-flow | `marketplace-app/src/main/java/org/ost/marketplace/ui/views/main/tabs/advertisements/AdvertisementCardView.java:226` | Signed-in ordinary user could see Edit/Delete on another's advertisement card or overlay; only visitors and provider cards are checked. |
| P2 | high | missing-flow | `marketplace-rest-api/src/main/java/org/ost/restapi/api/AdvertisementApiController.java:159` | REST lets an ordinary user update, delete or restore another's advertisement or profile; no scenario expects refusal. |
| P3 | high | missing-flow | `marketplace-rest-api/src/main/java/org/ost/restapi/api/UserApiController.java:159` | REST user update could accept self-promotion to administrator, or editing and deleting other accounts; no refusal checked. |
| P4 | high | missing-flow | `marketplace-rest-api/src/main/java/org/ost/restapi/api/ModerationApiController.java:53` | Ordinary user could read the moderation queue or decide reports; no refusal checked. |
| P5 | high | missing-flow | `marketplace-rest-api/src/main/java/org/ost/restapi/api/TaxonApiController.java:72` | Ordinary user could create, edit or delete categories and cities, or list users and audit timeline, unnoticed. |
| P6 | high | missing-flow | `marketplace-orchestrator/src/main/java/org/ost/orchestrator/services/UserDeleteService.java:31` | Deleted user's advertisements stay public, API keys keep working or password still signs in; none checked after deletion. |
| P7 | high | missing-flow | `marketplace-app/src/main/java/org/ost/marketplace/config/InactiveAccountSessionFilter.java:25` | Deleted or demoted user's already open site session keeps its rights; only the sign-in-server-only session is checked. |
| P8 | medium | missing-flow | `marketplace-rest-api/src/main/java/org/ost/restapi/api/error/ApiExceptionHandler.java:53` | Stale If-Match over REST silently overwrites instead of 412; only missing If-Match is checked. |
| P9 | medium | missing-flow | `marketplace-app/src/main/java/org/ost/marketplace/ui/views/main/MainView.java:119` | Ordinary user or visitor sees the Moderation tab; its absence is never asserted. |
| P10 | medium | missing-flow | `marketplace-app/src/main/java/org/ost/marketplace/ui/views/main/tabs/advertisements/overlay/modes/AdvertisementFormOverlayModeHandler.java:390` | Closing or leaving dirty advertisement, profile, category or settings forms loses edits; only account Name dialog is tested, beforeunload never. |
| P11 | medium | missing-flow | `marketplace-app/src/main/java/org/ost/marketplace/ui/views/main/header/dialogs/SignUpDialog.java:97` | Sign-up form with taken or invalid e-mail or password gives no error or breaks; UI validation never exercised. |
| P12 | medium | missing-flow | `marketplace-app/src/main/java/org/ost/marketplace/ui/views/main/tabs/advertisements/AdvertisementsView.java:129` | Link to a deleted or unknown advertisement errors or still shows it; no deleted-entity link is opened. |
| P13 | medium | missing-flow | `marketplace-rest-api/src/main/java/org/ost/restapi/SitemapController.java:18` | Deleted advertisements or profiles stay in sitemap and crawler meta tags; only presence of live ones is checked. |
| P14 | medium | missing-flow | `marketplace-app/src/main/java/org/ost/marketplace/ui/views/components/attachment/AttachmentGallery.java:445` | Too large or unsupported files accepted, or rejected silently; only the item limit and bad video URL are checked. |
| P15 | medium | missing-flow | `marketplace-app/src/main/java/org/ost/marketplace/ui/views/components/ContactRevealPanel.java:124` | Contact reveal limit not enforced or no message, allowing bulk phone harvesting. |
| P16 | medium | missing-flow | `feedback-spring-boot-starter/src/main/java/org/ost/feedback/services/FeedbackService.java:144` | Review and reply rate limits and self-report refusal can vanish unnoticed. |
| P17 | medium | missing-flow | `marketplace-app/src/main/resources/i18n/messages_en.properties:655` | Consent page Deny still grants a code or ends on an error; only Allow is clicked. |
| P18 | low | missing-flow | `marketplace-app/src/main/java/org/ost/marketplace/ui/views/main/header/settings/SettingsFormModeHandler.java:249` | Page size outside 5-100 gets saved; range message never checked. |
| P19 | low | missing-flow | `marketplace-app/src/main/java/org/ost/marketplace/ui/views/main/tabs/advertisements/AdvertisementCardView.java:238` | Advertisement card Share copies a wrong link or does nothing; only provider Share is clicked. |
| P20 | high | weak-assert | `playwright/e2e/10-rest-api-flow.spec.js:174` | Restores of profile, advertisement (367) and settings (415) check only 200; restore that changes nothing passes. |
| P21 | medium | weak-assert | `playwright/e2e/_flows/filter.flow.js:487` | Updated-date filter has no zero-result case (advertisements, users, providers), so an ignored filter passes. |
| P22 | medium | weak-assert | `playwright/e2e/_flows/audit.flow.js:73` | Signup defaults are compared with whatever fields show, as substrings; empty or wrong defaults pass. |
| P23 | medium | weak-assert | `playwright/e2e/04-provider-profile-flow.spec.js:650` | View counters accept any number, including 0; reveals never proven counted in UI despite step 1452 claiming it. |
| P24 | medium | weak-assert | `playwright/e2e/_flows/timeline.flow.js:101` | Actor row and title row are matched independently, so a change attributed to the wrong actor passes. |
| P25 | medium | weak-assert | `playwright/e2e/03-marketplace-promotion-flow.spec.js:785` | Markup title is checked only in activity list; script injection in card, overlay, timeline or meta tags passes. |
| P26 | medium | weak-assert | `playwright/e2e/10-rest-api-flow.spec.js:375` | Media delete checks only 204 without re-reading list; timeline (386) only non-empty. |
| P27 | low | weak-assert | `playwright/e2e/05-marketplace-advertisement-flow.spec.js:797` | "Truncated card" only checks description visible; missing three-line clamp passes. |
| P28 | low | weak-assert | `playwright/e2e/01-marketplace-empty-flow.spec.js:41` | toBeHidden on first match passes before render or when nothing matches, so visitor controls could appear later. |

### 14.10 Coverage screen: research (2026-12-24, read by the main thread, nothing built)

Goal (owner): one view of what is covered where and what is checked twice, on the existing architecture
map, with one source of truth and no hand-kept mapping.

| Part | Source of truth | Collected |
|---|---|---|
| Rows: REST operations | `@Operation(operationId)`, 71, explicit and unique by `ArchitectureRulesTest` | from code |
| Rows: refusals (business rules that say no) | the project's exception classes, about 20 | from code |
| Rows: UI views and overlays | their classes | from code |
| REST scenario -> operation and status | `ExercisedOperations`, already recorded at level 3 and gated by `OperationCoverageTest` | at run time; needs the test name added and the data written to a file |
| Unit and repository test -> class | `FooTest` covers `Foo` by name; holds for 211 of 317 test classes, the other 106 need another link | from code |
| Playwright scenario -> operation or refusal | a tag in the test itself, checked by the generator against the real list (unknown tag fails) | the only hand-written link |
| Texts | class Javadoc line, `test.step` sentences | from code and reports |

Output: a "Coverage" screen built by `generate-architecture-model.sh`, rows grouped by domain, one column
per level with test names; empty row = not covered, many entries = candidate for duplication.
Limits: it shows what a test reaches, not how well it checks (that is what 14.3 and 14.5 list); overlap
is a candidate, not proof; UI-only rules need their own row source. Playwright has no tags today.

### 14.11 plan: deep research on control over all tests (2026-12-24, reviewed, run)

`/deep-research`, topic `coverage-screen`, one `deep-researcher` (`opus`). No token or time limit, only its
own stop rule; about 0.3-0.6 million tokens is an estimate.

Brief, written before the start:

- Goal: (1) how to organise control over all tests: the unit of coverage, what is not checked and what is
  checked twice, which level checks what, how it stays current by itself; (2) how to show it — the primary
  variant to work through is extending the existing architecture map; (3) libraries, tools and practice.
- All tests: JUnit unit, repository and integration tests, Playwright, the Postman `api_flows` of CI,
  ArchUnit, the `*.test.mjs` of `docs/api-collections/scripts/`.
- Owner's conditions: one source of truth, everything collected automatically, we only structure it, no
  hand-kept map.
- Already exists and is extended, not rebuilt: the Code Quality cards (JaCoCo, Surefire, Playwright report,
  scenario report). A new view gets a name other than "Coverage".
- Decisions to respect: no second site next to the map (ADR-037, docs/architecture/scripts); Allure was
  rated "no" in 14.1 for a readable page, not for coverage control.
- Input, unproven: 14.10 (in particular, exception classes are not a proven source of business refusals) and
  the gap lists 14.3, 14.5, 14.9.
- Completion: every test kind has a way to be collected or a stated reason why not; each variant names its
  source of truth and what is written by hand; external claims have sources; a staged plan.

After the research the main thread appends both plans, notes and sources under `### 14.11 result` (the
task description stays, unlike step 9 of the command), adds the row to `observations.md`, and removes the
folder only on the owner's yes. Nothing is built, no dependency added.

### 14.11 result (2026-12-24, `deep-researcher` on `opus`; nothing built)

#### Plan for people

Purpose: the result for the person who decides: clear, short and easy to follow.

##### Goal

One place that shows what each kind of test reaches, what no test reaches, and what is reached several
times. It builds itself from the code and from the reports the test runs already write. Nobody keeps a list.

##### The problem this solves

Today every test kind has its own report, and none says "this rule is covered here, here and nowhere else".
Task 284 needed several agent runs to find that out by reading, and the answer ages with every change.

##### The means needed

**Proposal: a new "Test map" card on the Code Quality screen of the existing architecture map.** No new
library, no second site, no tags in tests. The data mostly exists already; I joined it in a trial on the
reports of the last run:

| What | Result of the trial |
|---|---|
| REST operations | 71. Integration scenarios reach 71, the Postman collections (REST and MCP) contain 71 each, Playwright calls 51 directly |
| Operation + answer code (for example "edit an advertisement, 403") | 231 combinations seen in integration tests, 92 expected in Postman; 90 of those 92 are in both |
| Places where the code refuses a user for a business reason | 48. Reached by unit and integration tests 12, integration only 32, unit only 2, neither 2 |

The two refusals reached by neither: a reply to a review that does not belong to a provider profile, and
restoring an advertisement that is not deleted. Playwright may reach them; that is not measured today.

**Where refusals come from.** Not the list of exception classes, as the first sketch had it, but the places
in the code that throw one of our own exceptions which the REST error handler turns into a "no" answer.
Technical failures drop out by themselves, because the handler maps them to a server error or not at all.

**What each test kind gives:**

| Test kind | How it is collected |
|---|---|
| Unit tests | Coverage report: which code lines were reached |
| Repository and integration tests | The same, plus operation and answer code for the REST scenarios |
| Playwright | The REST calls each test makes, read from its steps. Clicks in the interface are not visible this way (stage 4) |
| Postman REST and MCP flows | Read from the collection files: operation, and for REST the expected code. It shows what is planned to run, not the last result |
| ArchUnit | Listed as rules with their result. They check structure, not behaviour, so they cover no row |
| `*.test.mjs` | Listed only. They test our own Postman tooling, and no script or CI stage runs them today |

**Libraries compared:**

| Tool | What it gives | Verdict |
|---|---|---|
| Our map + existing reports | Everything above | Proposed |
| JaCoCo, already used, with data saved after each test | Which test reaches which class; same-coverage tests | Trial, stage 3 |
| PIT 1.31.1 (free, active) | Breaks the code on purpose and shows which tests do not notice | Trial, stage 5. A report about our JUnit 6 and Spring Boot 4 says it ran no tests; a later one says it works |
| OpenClover 5.1 (free, supports Java 25) | Per-test coverage ready-made | No: a second coverage engine and a second report beside JaCoCo |
| Allure, OpenFastTrace, Playwright tags | A rule-to-test table | No: every link is written by hand |
| swagger-coverage | Operation and answer code table | No: last release in 2022, and we already record this |
| SonarQube, Teamscale | Per-test coverage | No: Sonar dropped it; Teamscale needs its own server |

##### What the result will look like

A card "Test map" opens a page with three tables and the time of the run each column comes from:

1. **Operations:** one row per REST operation; columns integration, Postman, MCP, Playwright. Example:
   `deleteAdvertisement | 204 400 403 412 | in Postman | in MCP | 3 tests`. Empty cells stand out.
2. **Refusals:** one row per refusal with its text and a link to the code; columns unit and integration.
   Rows no test reaches come first.
3. **Test kinds:** the table above with real counts and the last result.

"Reached in several places" is a filter, not an error. The same thing seen at two levels is a candidate for
a person to look at; published research warns that such automatic findings are often false.

**Which level should check what (proposed rule, from established practice):** check each thing at the lowest
level that can see it. A refusal: unit test. A database query: repository test. The answer code: REST
scenario. What the user sees: Playwright. Postman: only that the live application answers.

###### Stages, each needs its own yes

| Stage | What you get |
|---|---|
| 1 | The page, from data that exists already. No test and no build is changed |
| 2 | Test names behind each operation, and Playwright calls |
| 3 | Trial: which test reaches which class, tests with the same coverage |
| 4 | A Playwright column for refusals and interface classes, by measuring the application during the run |
| 5 | Trial of PIT on one module |

**I recommend stages 1 and 2, then deciding on the rest by what they show.** The Playwright column stays
empty until stage 2.

##### Cost

Token figures are my estimates, not measurements. None of the stages has been built.

| Stage | Model | Tokens, about |
|---|---|---|
| 1 | `sonnet` for the script and the page, `haiku` for the wiring | 200-300 thousand |
| 2 | `sonnet` | 100-150 thousand |
| 3 | `sonnet`, `opus` to judge the trial | 150-250 thousand |
| 4 | `sonnet` | 100-200 thousand |
| 5 | `sonnet` | 100-150 thousand |

Stages 1 and 2 should add little to the run time. Stages 3 to 5 will slow the runs they touch; by how much
is unknown until the trial.

##### Risks

- **Reached is not checked.** The page cannot show a weak check. Most gaps of 14.3 and 14.5 are of that kind;
  only stage 5 finds them automatically.
- **It is as fresh as the last run.** A partial run gives partial columns, so the page shows the run's time and
  scope. If the code changed after the run, refusal lines may shift.
- **Some rules have no row:** a hidden button, form validation, a sign-in refusal (401), and the refusal to
  restore an advertisement of a deleted owner, which only the site handles.
- **Stage 3 can blame the wrong test** when work continues in the background after a test ends.

##### Where the project's practice differs from best practice

- **Links between rules and tests.** Common practice is a tag or a rule number in each test. You asked for no
  hand-kept map. The plan keeps your condition; the price is that interface-only rules have no row.
- **Measuring all levels together.** Google advises one view over unit, integration and system tests. We
  measure the first two; the application is not measured under Playwright. Stage 4 closes this.

##### Decisions waiting for you

1. Start stage 1, or stages 1 and 2 together? I recommend both together.
2. Interface-only rules: leave them without a row (recommended), or allow a short tag in Playwright tests
   for them only?
3. A new refusal no test reaches: only show it (recommended at first), or fail the build, as already happens
   for REST operations?
4. Accept the "lowest level" rule above as the project's rule?
5. The six `*.test.mjs` files that nothing runs: add them to CI? This is outside the present goal.

#### Plan for executors

Purpose: the result for the AI that executes it, with the detail each step's executor model needs
(exact content for a weaker model, exact files and behavior for a stronger one).

##### Preconditions

- The owner said yes to the stage being executed. Each stage is a separate yes; stages 3-5 are trials.
- Read `.claude/rules.md`, `.claude/rules/comments-and-docs.md`, `docs/architecture/scripts/model/README.md`,
  and ADR-024, ADR-035, ADR-037 of `docs/architecture/scripts/DECISIONS.md`.
- Names: screen section `testmap`, title "Test map", model key `testMap`. Not "Coverage": that card exists.
- No new dependency, no hand-written mapping, no tag in a test. Never read `.env`.

##### Facts the steps rely on (checked 2026-12-24)

- `OperationCoverageTest` logs `OPERATION-STATUSES <operationId> (<METHOD> <path>) -> [<statuses>]`, 71 lines,
  kept in `<reports>/surefire/integration-tests/TEST-org.ost.integrationtests.level3.restapi.OperationCoverageTest.xml`.
  In XML text `>` may be escaped; an XML parser decodes it.
- `<reports>` is `scripts/build-and-test/reports` and its subfolders `advertisement-build-only-unit`,
  `advertisement-build-only-integration`, `advertisement-build-only-ci-sonar`, as in `test_reports_json` of
  `model/metrics.sh`, which takes the newest entry per module.
- JaCoCo XML: `<reports>/jacoco/<module>.xml` is unit; `integration-tests-aggregate.xml` is integration. Lines
  are `package/sourcefile/line` with `nr`, `mi` (missed instructions), `ci` (covered).
- Postman: request name = operationId, enforced by `check-collection.mjs`; for REST the expected status is
  `have.status(<code>)` in the request's test script. In the MCP collection a tool call has no HTTP refusal.
- Playwright 1.66.0: a request made by a test is a step with `title` = method and `subtitle` = address
  (`TestStep.subtitle`, public reporter API). `scenario-reporter.js` writes to the folder that `run.sh`
  copies to `playwright/pw-report/`.
- Expected values on the current reports: 71 operations; 48 refusal sites (12 both, 32 integration only, 2 unit
  only, 2 neither); 51 operations called by Playwright.

##### Steps

###### Stage 1: the page from existing data

**1.1 Collector script.** Depends on: none. Model: `sonnet`.
- File (new): `docs/architecture/scripts/test-map-to-json.py`, standard header as in the neighbouring
  scripts, Python 3 standard library only. Called with the repository root; prints one JSON object.
- `operations`: rows from `operationId = "..."` in `marketplace-rest-api/src/main/java/**/*.java`; file and line
  from there; method, path and statuses from the `OPERATION-STATUSES` lines; `postman` = expected statuses,
  `mcp` = true or false, from the two files in `docs/api-collections/postman/`; `playwright` = `null` until 2.2.
- `refusals`: parse `@ExceptionHandler(X.class)` in
  `marketplace-rest-api/src/main/java/org/ost/restapi/api/error/ApiExceptionHandler.java` with the status from
  `@ResponseStatus(HttpStatus.Y)`, or from `HttpStatus.Y` in the method body when there is no annotation
  (`TooManyAttemptsException`). Keep 4xx. Every `throw new X(`, `new X(` inside `orElseThrow`, and `X::new` in
  `*/src/main/java` (without `integration-tests`) is a site. Type declared under `org.ost`: `group: project`;
  other types: `group: general`.
- Per site: file, line, exception, status, the message literal when it is on the same line, `unit`,
  `integration`. Value: `reached` when `ci > 0` and `mi == 0`; `partly` when both are above 0; `not reached` when
  `ci == 0`; `unknown` when the report has no such line, no report exists, or the site is `X::new`.
- `kinds`: one entry per kind with count and result: unit, level 1, level 2, level 3 (package name of the Surefire
  class), ArchUnit (`ArchitectureRulesTest`, `ArchitectureTest`, `ArchitectureRulesBehaviourTest`), Playwright
  (`null` until 2.2), Postman REST and MCP (request count), `docs/api-collections/scripts/*.test.mjs` (file
  count, `runBy: null`).
- `runs`: per column the report time and, for the integration run, whether it was narrowed (`INTEGRATION_TEST_ARG`,
  read the way `test_reports_json` does).
- A missing report gives `null`, never an error. An unreadable `ApiExceptionHandler`, or no `operationId` found at
  all, exits non-zero with a message: the source of truth has moved.
- Verify: run it on the host with `python3`; output passes `python3 -m json.tool`; the counts match the expected
  values above, or the difference is explained by newer code or reports.
- Sources: [JaCoCo](https://www.jacoco.org/jacoco/trunk/doc/agent.html), [springdoc](https://springdoc.org/) (why
  OpenAPI is not the source of refusals).

**1.2 Wiring.** Depends on: 1.1. Model: `haiku`. Exact edits:
- New file `docs/architecture/scripts/model/test-map.sh`:

```bash
# shellcheck shell=bash
# ── Header ──────────────────────────────────────────────────────────────────
# Description: The Test map: which tests reach each REST operation and each refusal, read from code and test reports.
# Usage: sourced at top level by generate-architecture-model.sh in the order that script names, never run on its own.
# Uses: python3 (test-map-to-json.py).
# Env: None (reads REPO_ROOT).
# Input: see the header of test-map-to-json.py.
# Outputs: defines test_map_json.
# Returns: 0 on source; the function returns the status of its last command.
# ────────────────────────────────────────────────────────────────────────────

test_map_json() {
  python3 "$REPO_ROOT/docs/architecture/scripts/test-map-to-json.py" "$REPO_ROOT"
}
```

- `docs/architecture/scripts/generate-architecture-model.sh`, three edits:
  - old `source "$MODEL_DIR/metrics.sh"`; new: the same line, then `source "$MODEL_DIR/test-map.sh"`.
  - old `run_logs_json_out="$(run_logs_json)"`; new: the same line, then `test_map_json_out="$(test_map_json)"`.
  - old `  echo "  \"runLogs\": $run_logs_json_out,"`; new: the same line, then
    `  echo "  \"testMap\": $test_map_json_out,"`.
- `docs/architecture/scripts/check-architecture-model-freshness.sh`, two edits:
  - old `(testReports|runLogs)`; new `(testReports|runLogs|testMap)`.
  - old `drops the per-machine testReports and runLogs sections`; new
    `drops the per-machine testReports, runLogs and testMap sections`.
- Constraint: 1.1 prints its JSON on one line, because the freshness check removes the section by line.
- Verify: `bash -n` on the three shell files; the generator reports `Valid JSON`.

**1.3 Page.** Depends on: 1.2. Model: `sonnet`.
- New `docs/architecture/page/test-map.js` with `renderTestMapHtml()`; add `test-map` after `module` in
  `docs/architecture/page/order.txt`.
- `module.js`: a card "Test map" next to "Tests (Surefire)" and a `testmap` branch in `renderCodeQuality()`.
  `core.js`: `if (v.section === "testmap") return "Code Quality — Test map";` beside its neighbours.
- Three tables: Operations, Refusals (project group first, general group collapsed), Test kinds; above them the
  run time per column and a visible note when a run was narrowed.
- Order: rows with an empty or `not reached` cell first. A filter "reached in more than one place", labelled as a
  candidate list. An overview block through `glossaryBlock()` that states "reached does not mean checked".
- Reuse `esc()`, `sourceLink()`, `reportLink()`, `table.simple`, `empty-hint`. Text never relies on colour alone.
  No library. An empty state names the command to run.
- Verify: regenerate; `bash playwright/run.sh --lint`; open the page and check the three tables, the empty state
  (reports moved aside).

**1.4 Documents.** Depends on: 1.3. Model: `sonnet`.
- `docs/architecture/scripts/README.md` (flow: the new script) and the generator header (Input, Uses).
- A decision through `/record-decision` in `docs/architecture/scripts/DECISIONS.md`, only on the owner's yes: the
  Test map, its sources, the refusal rule, tags rejected.
- Verify: no fact repeated between the README and the script header.

###### Stage 2: test names

**2.1 Level 3 names.** Depends on: 1.3. Model: `sonnet`.
- `AbstractRestApiScenarioTest.setUpRestApiScenario` takes JUnit's `TestInfo`; `ExercisedOperations` also records
  test class and method and the simple name of `MvcResult.getResolvedException()` when present.
- `OperationCoverageTest` logs one more line per operation and status, `OPERATION-TESTS`, with the exception name
  and the sorted test names. The existing `OPERATION-STATUSES` line and the gate stay as they are.
- 1.1 reads the new line; the page shows the count with the names in an expandable cell.
- Constraints: `@NonNull` on parameters, one-line comments, no change of the scenarios themselves.
- Verify: `bash scripts/build-and-test.sh --unit --integration --sandbox` is green; every status of an operation
  has at least one test name.

**2.2 Playwright calls.** Depends on: 1.3. Model: `sonnet`.
- `playwright/scenario-reporter.js` also writes `test-calls.json` beside `scenarios.html`: run time, number of
  tests, and per test its file, title, outcome and unique `METHOD path` pairs, collected from steps at any depth
  whose title is an HTTP method.
- Drop the query string and the host before writing: an address may carry personal data.
- 1.1 matches each pair to an operation path, fewest path variables first (`/api/users/me` before
  `/api/users/{id}`), and reports unmatched `/api/` pairs in the output.
- Update the reporter header. Keep its rule that each hook catches and prints its own errors.
- Verify: one spec run through `run.sh` writes the file; a full run gives about 51 operations and no unmatched pair.
- Source: [reporter types 1.66.0](https://github.com/microsoft/playwright/blob/v1.66.0/packages/playwright/types/testReporter.d.ts).

###### Stage 3: trial of per-test coverage

**3.1 Recorder.** Depends on: owner's yes. Model: `sonnet`.
- A Jupiter extension in `integration-tests` test sources, found through
  `META-INF/services/org.junit.jupiter.api.extension.Extension`. After each test it calls `setSessionId` and
  `dump(true)` on the `org.jacoco:type=Runtime` bean; it does nothing when the bean is absent.
- Off by default. The trial run adds `-Djacoco.jmx=true -Djunit.jupiter.extensions.autodetection.enabled=true`.
- Constraints: no new dependency; the aggregate coverage must stay equal to a run without it.
- Measure on `integration-tests`: added time, size of `jacoco.exec`, share of tests with an empty or foreign class set.
- Sources: [IAgent](https://www.jacoco.org/jacoco/trunk/doc/api/org/jacoco/agent/rt/IAgent.html),
  [Maven goal](https://www.jacoco.org/jacoco/trunk/doc/prepare-agent-mojo.html),
  [extension registration](https://docs.junit.org/6.0.3/extensions/registering-extensions.html),
  [maintainer on per-test data](https://groups.google.com/g/jacoco/c/04MOA-C22SM).

**3.2 Judgement.** Depends on: 3.1. Model: `opus`.
- Goal: decide whether the data is good enough for a "which test reaches this class" column and a list of tests
  with identical coverage.
- Open decisions: how to read the sessions (JaCoCo core library or its binary format), class or method detail,
  whether unit modules join. Check at least 20 "identical" pairs by reading them, and report how many are real.
- Constraint: identical coverage is a candidate, never a reason to delete a test
  ([study](https://ucalgary.scholaris.ca/items/fb331137-db00-4917-b985-402f13f90ac3)).

###### Stage 4: the application under Playwright

**4.1 Coverage of the e2e run.** Depends on: owner's yes. Model: `sonnet`.
- An opt-in flag of `scripts/deploy-and-run.sh` adds the JaCoCo agent to the application's `JAVA_TOOL_OPTIONS`
  (`run.sh`, `start_app_container`), restricted to `org.ost.*`, version from `jacoco.version` in the root `pom.xml`.
- The CI `e2e` stage takes the data before teardown and writes `<reports>/jacoco/e2e.xml` with the JaCoCo CLI, as
  `build.sh` does for integration. 1.1 adds an `e2e` column to refusals and a list of interface classes no test
  reaches. `test_reports_json` must not list `e2e.xml` as a module.
- Constraints: never on for a normal start; if the agent opens a port, it is not published on the host, because it
  has no authentication ([agent](https://www.jacoco.org/jacoco/trunk/doc/agent.html)).
- Limit to state on the page: one result for the whole suite, not per test, because tests run in parallel.
- Verify: `e2e --full --ux` is green with the flag; the run time is compared with a run without it.

###### Stage 5: trial of PIT

**5.1 One module.** Depends on: owner's yes. Model: `sonnet`.
- Run PIT 1.31.1 with `pitest-junit5-plugin` 1.2.3 on `marketplace-orchestrator` in a scratch copy; no `pom.xml` of
  the project changes. Limit it to the service classes named in V10-V17 of task 284.
- First check: PIT must report tests as run. If it reports 0, stop and record it
  ([issue 113](https://github.com/pitest/pitest-junit5-plugin/issues/113)).
- Report: run time, surviving changes, how many of the V gaps it finds by itself.
- Not for `integration-tests`: each change would repeat database tests.

##### Verification of the whole

1. `bash docs/architecture/scripts/generate-architecture-model.sh` succeeds, both with and without reports present.
2. `bash docs/architecture/scripts/check-architecture-model-freshness.sh` shows no difference caused by `testMap`.
3. Change test in a scratch copy: a new `throw new AccessDeniedException(...)` adds a refusal row and a new
   `operationId` adds an operation row, with no other edit.
4. Hand check of five rows: two refusals reached by neither level, one by both, two operations.
5. After stage 2: the Definition of Done runs of `.claude/rules.md`.

#### Notes

Purpose: findings, the comparison of variants and the differences from the project's own practice.

##### Findings

- The operation x status matrix of level 3 already reaches a machine-readable file: OperationCoverageTest logs an OPERATION-STATUSES line per operation, and Surefire keeps it in scripts/build-and-test/reports/surefire/integration-tests/TEST-org.ost.integrationtests.level3.restapi.OperationCoverageTest.xml (71 lines read on 2026-12-24). The brief's statement 'writes no file' is true of ExercisedOperations itself, not of the report. Only the test name is missing.
- FooTest to Foo by name: re-counted, 210 of 317 *Test.java files (the sketch said 211 of 317); most of the rest are scenario, race and matrix tests of integration-tests.
- Last local run holds 3277 test cases (Surefire XML), 1721 of them in integration-tests taking 574 s of 755 s.
- JaCoCo XML per level already exists (one per module for unit, integration-tests-aggregate.xml for integration). Joined by class and method: 3825 methods; both 648, integration only 1367, unit only 508, neither 1302. This is a ready level column without any hand link; it includes generated code and says nothing about Playwright.
- Postman: REST collection has 161 requests, MCP collection 156; request names are operationIds (check-collection.mjs enforces it) and expected statuses are written in the collection itself, so the generator can read them statically.
- Playwright: 95 test( calls in 12 spec files, 572 test.step( calls, 119 lines matching a direct request call, no tags.
- Playwright can be linked to REST operations without tags: each request made by a test is a step with the method as title and the address as subtitle (public reporter API at the pinned 1.66.0). Read from the last HTML report: 51 of 71 operations were called directly, no /api/ call failed to match an operation. Vaadin clicks go through one internal address, so what the interface itself checks is not visible this way.
- Operations by channel, computed from today's files: level 3 71 of 71, Postman REST 71, Postman MCP 71, Playwright direct calls 51. Operation x status pairs: level 3 231, Postman REST 92, 90 of them also at level 3; only listApiKeys 401 and getProviderProfileContactViews 401 are Postman only, because level 3 records a request only after it reached a handler.
- The real source of business refusals: a 'throw' site in src/main of an exception type declared by the project that ApiExceptionHandler maps to a 4xx status. The mapping is code, so technical failures drop out by themselves (IllegalStateException is 500, OptionalComponentUnavailableException 503, the Cimd* types are not mapped). JDK and Spring types (IllegalArgumentException, NoSuchElementException, DuplicateKeyException) carry both kinds and go into a separate 'general' group.
- 48 such refusal sites today. Joined with the JaCoCo line data: 13 executed by unit and integration tests, 32 by integration only, 2 by unit only (AuthorizationService.java:102, UserProfileService.java:70), 1 by neither (FeedbackCommentWriteService.java:52). Playwright is not in these numbers.
- Not seen by the refusal rule: AdvertisementOwnerDeletedException (a real refusal, used by the site only, not mapped in ApiExceptionHandler), bean validation, security filter answers (401), rules that hide a button or return false.
- Cross-level check of the known gaps against the level 3 statuses: V10 (addAdvertisementVideo 403), V11 (deleteAdvertisementMedia 403), V17 (approve and confirm-violation 403), P4 (moderation queue 403), P2 (updateAdvertisement 403) and P8 (412) are seen at level 3. 'Seen' means the status was returned, not that the test asserts it; so these are open at one level, not in the product as a whole.
- Finding outside the goal: no script or CI stage runs the six *.test.mjs files; the only mention found is the README command to run each by hand. api_flows runs check-collection and run-flows only.
- The OpenAPI document is not a source for 'which refusal belongs to which operation': springdoc adds all handler responses to every operation by default, and only some controllers declare their own 403, 404, 409.
- PIT: the junit5 plugin has an open issue for JUnit 6 on Spring Boot 4 (0 tests run); one later comment reports success with newer versions. This project is on Spring Boot 4.1.2, so a trial must prove it first.
- Correction of the refusal numbers: a site inside orElseThrow(() -> new X) shares its line with code that always runs, so a line counts as reached only when it has no missed instructions. With that rule: 12 by both levels, 32 by integration only, 2 by unit only, 2 by neither (FeedbackCommentWriteService.java:52 and AdvertisementRestoreService.java:80).
- Per-test data can be recorded by a Jupiter extension found through META-INF/services, so no new dependency; a TestExecutionListener would need junit-platform-launcher, which no pom.xml declares. ArchUnit tests run on their own engine and are not reached by a Jupiter extension.

##### Variants and comparison

- A. Generated Test map on the existing map, from reports and code (leading). Source: controllers, ApiExceptionHandler, throw sites, JaCoCo XML, Surefire XML, Postman collections, Playwright steps. By hand: nothing. Gaps: an operation, status or refusal line no test reaches. Duplicates: the same item reached in several levels or by many tests, a candidate only. Limit: reached is not checked; UI-only rules are visible only as classes.
- B. Tags in tests (Playwright tags, JUnit @Tag, Allure epic/feature/story, OpenFastTrace). Source: a list of rules plus tags. By hand: every link. Gaps: a rule without a tag. Limit: a wrong tag is not noticed, conflicts with 'no hand-kept mapping'. Rejected by the brief's condition, not by quality.
- C. Per-test coverage with JaCoCo: a listener dumps the data after each test through JMX (no new dependency). By hand: nothing. Gives real test-to-class links for JUnit in place of the FooTest name rule (210 of 317). Limit: background threads leak into the next test, cost on 3277 tests unmeasured. A trial.
- D. OpenClover: per-test and unique coverage ready-made, Java 25 since 5.1.0, active. Limit: a second coverage engine that recompiles instrumented sources next to JaCoCo and Sonar; Lombok and MapStruct on this project unverified; a second report site. Not recommended.
- E. PIT mutation testing: the only variant that shows 'reached but not checked', the kind of most of gaps T, V. 1.31.1, active, new dependency or one-off command line. Limit: slow, JUnit 6 support unproven here, unfit for the Testcontainers module. A trial on one module.
- F. swagger-coverage: operation x status report. Last release 2022, needs a recording filter; the project's own OPERATION-STATUSES line already gives this. Not recommended.
- G. SonarQube: coverage per test was dropped. Teamscale: does it, but is a commercial server. CTRF and Open Test Reporting: result formats, not coverage. None fits.

##### Differences from the project

- Best practice for tracing rules to tests is an explicit tag or requirement id; the owner's condition forbids a hand-kept map. The plan keeps the condition and shows its price: UI-only rules have no row of their own.
- Google's guidance asks for one view over unit, integration and system coverage; the project measures unit and integration, and nothing for the application under Playwright.
- The map's freshness check ignores data of local runs (ADR-035, docs/architecture/scripts); the new section must be ignored the same way.

#### Sources

Purpose: every source the planner used, written with add-source.sh.
Level: 0 is a direct source, 1 and 2 are reached by following references when sources conflict.

| link | taken | confirms or contradicts | date | type | level | confidence |
|---|---|---|---|---|---|---|
| https://testing.googleblog.com/2020/08/code-coverage-best-practices.html | Coverage shows what is not executed, never that covered lines are checked correctly; unit and integration should be seen together; integration coverage is partly incidental; mutation testing is the better check | confirms | 2026-12-24 | blog | 0 | high |
| https://martinfowler.com/articles/practical-test-pyramid.html | Avoid test duplication: push tests as far down as possible; a higher-level test stays only for what the lower one cannot cover | confirms | 2026-12-24 | blog | 0 | high |
| https://ucalgary.scholaris.ca/items/fb331137-db00-4917-b985-402f13f90ac3 | Abstract: coverage-based redundancy detection is useful but may give a large number of false positives; a person must decide | confirms | 2026-12-24 | paper | 0 | high |
| https://research.google/pubs/practical-mutation-testing-at-scale-a-view-from-google/ | Abstract: mutation testing measures whether tests detect small artificial faults; whole-code runs are costly, so only changed code is mutated | confirms | 2026-12-24 | paper | 0 | medium |
| https://www.jacoco.org/jacoco/trunk/doc/agent.html | Agent options: sessionid, append (default true), jmx exposes org.jacoco:type=Runtime, output=tcpserver or file | confirms | 2026-12-24 | official-doc | 0 | high |
| https://www.jacoco.org/jacoco/trunk/doc/api/org/jacoco/agent/rt/IAgent.html | Methods setSessionId, dump(reset), getExecutionData(reset), reset | confirms | 2026-12-24 | official-doc | 0 | high |
| https://groups.google.com/g/jacoco/c/04MOA-C22SM | JaCoCo maintainer: per-test coverage is not supported out of the box, data must be dumped separately per test | confirms | 2026-12-24 | forum | 0 | high |
| https://docs.junit.org/6.0.3/advanced-topics/launcher-api.html | A TestExecutionListener named in META-INF/services/org.junit.platform.launcher.TestExecutionListener is found and loaded automatically | confirms | 2026-12-24 | official-doc | 0 | high |
| https://openclover.org/doc/openclover-5.1.0-release-notes.html | OpenClover 5.1.0 (2026-07-26) instruments Java up to 25 | neutral | 2026-12-24 | official-doc | 0 | high |
| https://confluence.atlassian.com/clover/unit-test-results-and-per-test-coverage-71600263.html | Clover (the predecessor of OpenClover) records per-test coverage and marks coverage unique to one test; read through a search extract, not in full | contradicts | 2026-12-24 | official-doc | 0 | medium |
| https://github.com/openclover/clover/issues/93 | OpenClover failure on Lombok code, closed as resolved for 4.5.0 | neutral | 2026-12-24 | forum | 0 | medium |
| https://github.com/hcoles/pitest | PIT: 1.31.1 released 2026-12-21, Apache-2.0, active; a Java 25 fix in 1.25.8 | neutral | 2026-12-24 | official-doc | 0 | high |
| https://github.com/pitest/pitest-junit5-plugin/issues/113 | Open issue: on Spring Boot 4 with JUnit 6.0.3 the plugin ran 0 tests; one later comment reports success with JUnit 6.1.3, PIT 1.30.1 and plugin 1.2.3 | neutral | 2026-12-24 | forum | 0 | medium |
| https://pitest.org/quickstart/maven/ | fullMutationMatrix keeps running tests after the first one that fails; XML output; targetClasses and targetTests limit a run | neutral | 2026-12-24 | official-doc | 0 | high |
| https://github.com/viclovsky/swagger-coverage | Compares recorded calls with the OpenAPI statuses; needs a recording filter; latest release 1.5.0 of 2022-03-18, last push 2024-01-17 | contradicts | 2026-12-24 | official-doc | 0 | high |
| https://springdoc.org/ | springdoc adds the responses of the ControllerAdvice to every operation by default (override-with-generic-response), so the generated document does not say which refusal belongs to which operation | confirms | 2026-12-24 | official-doc | 0 | high |
| https://playwright.dev/docs/api/class-testcase | The reporter API gives tags, annotations, titlePath and id of each test | neutral | 2026-12-24 | official-doc | 0 | high |
| https://playwright.dev/docs/test-annotations | Tags and annotations are written by hand in the test and are readable by a reporter | contradicts | 2026-12-24 | official-doc | 0 | high |
| https://allurereport.org/docs/junit5/ | Epic, feature and story are written by hand on each test | contradicts | 2026-12-24 | official-doc | 0 | high |
| https://github.com/itsallcode/openfasttrace | Requirement tracing by tags in source comments; 4.12.1 of 2026-11-27, GPL-3.0 | contradicts | 2026-12-24 | official-doc | 0 | high |
| https://docs.teamscale.com/reference/coverage-profilers/teamscale-java-profiler/testwise-coverage-recording/ | Testwise coverage: the test system announces each test start and end to the profiler; made for the Teamscale server | confirms | 2026-12-24 | official-doc | 0 | high |
| https://community.sonarsource.com/t/sonarqube-coverage-per-test-information-with-ant/9552 | SonarSource staff: coverage per test was dropped from SonarQube | confirms | 2026-12-24 | forum | 0 | high |
| https://ctrf.io/docs/intro | CTRF is a common JSON format for test results; nothing about what a test covers | neutral | 2026-12-24 | official-doc | 0 | medium |
| https://github.com/microsoft/playwright/blob/v1.66.0/packages/playwright/types/testReporter.d.ts | TestStep.subtitle is a public reporter field: for an API request step the title is the HTTP method and the subtitle the address | confirms | 2026-12-24 | official-doc | 0 | high |
| https://docs.junit.org/6.0.3/extensions/registering-extensions.html | An extension named in META-INF/services is registered automatically when junit.jupiter.extensions.autodetection.enabled is true; needs no launcher dependency | confirms | 2026-12-24 | official-doc | 0 | high |
| https://www.jacoco.org/jacoco/trunk/doc/prepare-agent-mojo.html | The Maven goal takes jacoco.jmx, jacoco.sessionId and jacoco.append from the command line | confirms | 2026-12-24 | official-doc | 0 | high |

## Nodes 15 and 16: best practices and Java patterns (reviewed, approved, run)

Two `/deep-research` runs, one `deep-researcher` (`opus`) each; no token or time limit, only its own stop
rule; about 0.3-0.6 million tokens each is an estimate.

For both: no code change, no edit of `docs/best-practices.md` or any rule; `.env` is never read; each
completion criterion includes what was searched for each entry and a list of what was not checked, with
the reason. After a run the main thread has the findings verified, copies plans, notes and sources under
`### 15 result` / `### 16 result` (the task description is not replaced), records the findings as `15.n` /
`16.n` with state `to consider`, adds them to "Grouping of the findings", adds the row to
`observations.md`, updates "Where the work stopped" and removes the folder only on the owner's yes.

- **15, topic `best-practices-review`.** Goal: improve `docs/best-practices.md` (six areas): outdated or
  wrong entries and sources, missing practices for the stack, contradictions with project rules, entries
  the project does not follow. Input: the file and the completed task improvement-195 (the file was written
  from its 2026-09-17 audit; what it deferred on purpose is marked as known, not new). The file holds no
  project facts, so project observations stay here.
- **16, topic `java-patterns`.** Goal: a list of patterns from primary catalogues (GoF, GRASP, modern Java,
  Spring) and, for each, apply / already used / do not apply. A proposal passes the gate of `/reduce-code`:
  a net reduction of lines, or a measured duplication or coupling removed, never against an accepted record,
  `docs/best-practices.md` or `.claude/rules.md`; fields: Where, Now, Proposed, Estimate, Source, Risks and
  tests, Recommendation. Scope: all `src/main`, `marketplace-orchestrator` included (findings only). Input:
  nodes 1 and 9.

### 15 result (2026-12-24, `deep-researcher` on `opus`; findings not yet verified, nothing edited)

#### Plan for people

Purpose: the result for the person who decides: clear, short and easy to follow.

##### Goal

Check `docs/best-practices.md`: what in it is wrong or outdated, what is missing for our technology, where it contradicts our own
rules, and what the project itself does not follow.

##### The problem this solves

The file is sound as a whole: no practice has to be removed. Of its 68 entries, 50 stay as they are and 18 need a correction;
three group introductions need one too. The important ones:

- **Two facts about Bash are wrong**, checked by running them. The file says strict mode is switched off inside conditions; that is
  true for one of its three parts only. It also says a chain of commands reports its first failure; it reports the last one.
- **Several sources are wrong.** The names SOLID and FIRST were not coined by Robert C. Martin. The JUnit guide does not give the
  advice attributed to it. Google's shell guide never mentions safe temporary files. The delivery metrics called DORA do not
  measure how long a pipeline runs.
- **Two testing entries say more than their sources do**: that a unit test always replaces its neighbours with fakes, and that
  unstable tests are cured by looser comparisons.
- **Nothing is said about web security, the HTTP interface or accessibility**, and little about Java 25, Spring and the database.

##### The means needed

One file is edited, from ready texts, then the page that shows it is generated again. No code, dependency or setting changes.

##### What the result will look like

- 21 corrected texts, each with a source that was read or, in a few cases, noted as read only indirectly.
- 26 new entries: 20 in the existing areas (Java 8, Playwright 3, Bash 5, documentation 1, CI/CD 3) and 6 in a new area, "Web
  Application". JUnit gets its missing advice inside three corrected entries.
- A table with a verdict for every entry and what was searched in the project. It is in `plan-machine.md`.

**What the project does not follow, not recorded before:**

| What | Where |
|---|---|
| No Content-Security-Policy, the browser rule that limits scripts if harmful text ever gets through our cleaning | `marketplace-app/src/main/java/org/ost/marketplace/config/SecurityConfig.java` |
| Eight Playwright checks read the page once, without waiting, so they can fail by chance | `playwright/e2e/04-provider-profile-flow.spec.js:961`, `playwright/e2e/06-seed-filter-sort-pagination.spec.js:609` and six more |
| Four long scripts do not stop on an error by themselves | `playwright/run.sh`, `scripts/ci/run.sh`, `scripts/run-all-tests/run.sh`, `integration-tests/run.sh` |
| Downloaded tools are installed without checking that the download worked | `scripts/ci/docker-entrypoint.sh:40`, `scripts/utils/ensure-docker-plugins.sh:30`, `:48` |
| The versions of the Playwright lint tools can change between runs | `playwright/package.json`, `playwright/run.sh:220` |
| Almost all container images are named by a tag, which its publisher can move | for example `Dockerfile:16`, `:35` |
| The image for shipping is built again without tests; the tests run on another build | `Dockerfile`, `scripts/ci/dagu/ci.yaml` |

**Put off on purpose earlier, so not new:** scanning for vulnerable libraries and leaked passwords, and protected branches, both
until a hosted CI; the shell check that stops only on errors. Three things put off then are done now: the change of Playwright
locators, reuse of the sign-in, and parallel tests.

##### Cost

My estimate, not a measurement: 100 to 200 thousand tokens on `haiku` for steps 1 to 3, a few minutes of agent time. Recording the
findings and generating the page are done by the main thread. `sonnet` and `opus` are not needed.

##### Risks

- The file grows by about 100 lines, and the plan reviewer reads all of it every time.
- The generated page was already out of date, so its change will also contain older differences.
- Books were not opened. Entries that rest only on a book keep their old source, unchecked.
- The project was searched by words. Practices that need reading, such as substitutability or transaction calls inside one class,
  are marked as not checked.

##### Where the project's practice differs from best practice

The project's way is kept everywhere in the plan.

| Topic | Project | Best practice | Cost of changing |
|---|---|---|---|
| Changed decisions | the record is edited in place, with a dated history; an unneeded record may be removed in a review you approve | the old record stays and is marked as replaced | more records to read; the reasoning trail is easier to see |
| Choosing by type in Java | allowed only where a value is drawn | the language checks that such a choice covers every case, so it is safe more widely | weakens a rule that keeps behaviour in one place |
| Missing values (`null`) | checked when the program runs | also marked in the types and checked at build time | annotations in every module, possibly a build tool |
| Error answers of the REST API | our own format | the standard format RFC 9457 | a visible change for API clients |
| Password hashing | the framework's default | Argon2id for new systems | a new library may be needed (not checked); old passwords must keep working |
| Browser tests | new checks are added to an existing long test | one behaviour per test | more tests and a longer run |
| Long shell scripts | 30 of 80 are over 100 lines | move to another language at about 100 lines | a large rewrite |

##### Decisions waiting for you

- **D0.** Apply the corrections and additions to `docs/best-practices.md`? The review task forbids editing it, so this needs your yes.
- **D1.** Changed decisions: keep our way, or keep old records as the file advises? Until then the file and our rule disagree.
- **D2.** Add the seventh area for web applications, or keep six areas and leave those 6 entries out?
- **D3.** REST errors: keep our format or move to the standard one?
- **D4.** Missing values: keep the check at run time, or also mark them in the types?
- **D5.** Browser tests: only Chromium and icon names as now, or also other browsers and a full accessibility scan, which needs a
  new dependency?
- **D6.** Long shell scripts: accept them, or set a limit for new ones?
- **D7.** Choosing by type, password hashing, and one behaviour per browser test: keep our way in all three?
- **D8.** Which of the seven new findings in the table above should be fixed?

#### Plan for executors

Purpose: the result for the AI that executes it, with the detail each step's executor model needs
(exact content for a weaker model, exact files and behavior for a stronger one).

##### Preconditions

- The review task only records findings. Steps 1 to 4 run only after the owner approves
  them (steps 1 to 3 edit `docs/best-practices.md`); step 0 records findings and changes no other file.
- `docs/best-practices.md` holds no project facts: nothing from the "In the project" columns goes into it.
- It cites sources by name, without addresses; the addresses are here and in `sources.md`.
- The edits were applied to a copy: every old text occurs exactly once.

##### Verdict per entry

Numbers count the bold bullets of the file from the top. The three group introductions that change are E1 (SOLID), E3 (FIRST)
and E12 (strict mode). "Known" means already recorded in task 284 (the ID) or put off on purpose by task 195. Searches were
`git grep` over tracked files unless a file is named.

| # | Entry | Verdict | In the project: what was searched and found |
|---|---|---|---|
| 1 | S — Single Responsibility Principle (SRP) | keep | classes over about 400 lines and mixed subjects: known (1.25) |
| 2 | O — Open/Closed Principle (OCP) | keep | one sealed type (`ChangeEntry`), switched over in `AuditChangeFormatter.java:53`, the rendering exception the project rule allows |
| 3 | L — Liskov Substitution Principle (LSP) | keep | not searched: needs a reading of every hierarchy |
| 4 | I — Interface Segregation Principle (ISP) | keep | ports searched in the task findings only: known (1.18, 1.19) |
| 5 | D — Dependency Inversion Principle (DIP) | keep | ports in `platform-commons`, enforced by `ArchitectureRulesTest` |
| 6 | DRY (Don't Repeat Yourself) | keep | duplication known (1.2 to 1.12) |
| 7 | YAGNI (You Aren't Gonna Need It) | keep | unused members known (1.26, 1.44, 1.46) |
| 8 | Law of Demeter / Principle of Least Knowledge | keep | not searched: no mechanical search finds it |
| 9 | Command-Query Separation (CQS) | keep | not searched: no mechanical search finds it |
| 10 | Fail fast | change (E2) | broad `catch (Exception` listed; the first 12 places were seen, their bodies not read |
| 11 | F — Fast | keep | not searched: no per-test times read |
| 12 | I — Independent (Isolated) | keep | recorded in node 14 of the task |
| 13 | R — Repeatable | keep | see 23 |
| 14 | S — Self-validating | keep | tests that pass on a broken product: known (14.3, 14.5) |
| 15 | T — Timely | keep | not checkable from the tree |
| 16 | Arrange-Act-Assert (AAA) / Given-When-Then | keep | standard of node 14 |
| 17 | Descriptive naming | keep | 2,446 of 3,027 `void` methods in test classes have an underscore name; 581 have none |
| 18 | Test behavior, not implementation | change (E4) | `verify` in 90 test classes; not judged one by one |
| 19 | Don't mock what you don't own | keep | repositories run on a real PostgreSQL |
| 20 | Test doubles by purpose | keep | `mock` in 97 test classes; doubles not judged |
| 21 | One abstraction level per test | change (E5) | `@SpringBootTest` in 52 classes, mocks in 97 |
| 22 | Prefer parameterized tests over branching inside a test body | change (E6) | 201 lines with `if`/`for`/`while` in test files (polling and architecture rules included); `@ParameterizedTest` in 36 files |
| 23 | Guard against flaky, timing-dependent assertions | change (E7) | no `Clock` in shipped code except `PublicClientRefreshTokenGenerator.java`; direct `Instant.now()` in `FeedbackService.java:408`, `FeedbackDto.java:27`, `AttachmentCleanupService.java:44`. The five `Thread.sleep` places: three read, all poll with a deadline |
| 24 | Test user-visible behavior | keep | raw locators: 1 |
| 25 | Isolate tests by default | keep | own data per test, `playwright/e2e/_fixtures.js` |
| 26 | Don't test third-party dependencies directly | keep | `route` stubs for the video and chat hosts |
| 27 | Locator priority: role → label/text/testid → CSS/XPath last | keep | 605 `getByRole`, 221 `getByTestId`, 114 `getByText`, 1 `.locator(` |
| 28 | Web-first assertions, no manual waits | keep | no `waitForTimeout`; 19 lines start with `expect(await`, of which a page state is read once without retry in `playwright/e2e/04-provider-profile-flow.spec.js:961`, `:984`, `:994`, `:1011`, `:1020` and `06-seed-filter-sort-pagination.spec.js:609`, `:653`, `:661`: new finding |
| 29 | Reuse an authenticated session via `storageState` | change (E8) | used per worker, `playwright/e2e/_fixtures.js:112` |
| 30 | Capture a trace on real failure, not unconditionally | change (E9) | `retain-on-failure` in `playwright/playwright.config.js` |
| 31 | DAMP over strict DRY inside test code | keep | standard of node 14 |
| 32 | Page Object Model / flow helpers | keep | `playwright/e2e/_flows/` |
| 33 | Lint test code for lost `await`s | change (E10) | `playwright/missing-playwright-await` is an error in `playwright/eslint.config.js` |
| 34 | Keep the test runner version current | change (E11) | 1.66.0 pinned in `playwright/run.sh:160`; whether it is the newest was not looked up |
| 35 | `-e` (errexit) | keep | no strict mode at all in four long scripts: `playwright/run.sh` (410 lines), `scripts/ci/run.sh` (514), `scripts/run-all-tests/run.sh` (206), `integration-tests/run.sh` (184); no reason is written in them that the search found: new finding |
| 36 | `-u` (nounset) | keep | no strict mode at all in four long scripts: `playwright/run.sh` (410 lines), `scripts/ci/run.sh` (514), `scripts/run-all-tests/run.sh` (206), `integration-tests/run.sh` (184); no reason is written in them that the search found: new finding |
| 37 | `-o pipefail` | change (E13) | see 35 |
| 38 | Shebang choice is a real, debated tradeoff, not a purely cosmetic one | keep | 7 scripts still start with `#!/bin/bash` (`docs/api-collections/`, `integration-tests/run.sh`, `docs/architecture/architecture-doc.sh`, `.claude/agents/sonar/`), the rest use `env` |
| 39 | Quote every variable expansion | keep | unquoted places known (2.2) |
| 40 | Use `trap` for cleanup | change (E14) | `EXIT` traps for temp files, `ERR` traps for messages |
| 41 | Prefer `mktemp` over a hardcoded temp path | change (E15) | `mktemp` in 12 scripts; fixed names in `scripts/build-and-test/build.sh:167`, `:220`, `:280` are inside a container, `docs/architecture/scripts/screenshot-architecture-map.sh:56` is not |
| 42 | Idempotency | keep | destructive re-run known (2.3, 2.4) |
| 43 | Explicit over implicit | keep | not searched script by script |
| 44 | Single-purpose, composable scripts | keep | see decision D6 |
| 45 | Static analysis via ShellCheck, with documented suppressions | keep | the gate fails on errors only: decided earlier, known; no inline suppression exists; 89 warnings known (2.1) |
| 46 | Minimal automated tests for scripts | keep | three test scripts that nothing calls: known (2.22) |
| 47 | Structured, timestamped logging | keep | not searched script by script |
| 48 | Context, Decision, Consequences | change (E16) | the project records have a Status |
| 49 | Review and supersede, never silently delete | keep | the project edits in place: decision D1 |
| 50 | Tutorials | keep | not searched: the documents are not sorted by type |
| 51 | How-to guides | keep | not searched: the documents are not sorted by type |
| 52 | Reference | keep | not searched: the documents are not sorted by type |
| 53 | Explanation | keep | not searched: the documents are not sorted by type |
| 54 | Single source of truth | keep | drift known (node 6.1) |
| 55 | Docs-as-code | change (E17) | followed |
| 56 | Progressive disclosure | change (E18) | not searched |
| 57 | Don't embed ephemeral state in current-state documentation | change (E19) | stated in `.claude/rules/comments-and-docs.md` |
| 58 | Automated staleness checks | keep | the generated map was behind: known (5.1) |
| 59 | Fail fast, fail loud | keep | a failed stage makes the run fail (`scripts/ci/run.sh:483`); false greens known (2.5 to 2.7) |
| 60 | Reproducibility | change (E20) | one image of the listed ones is pinned by digest (`scripts/k8s/kind-cluster.yaml:12`); no `package-lock.json`, and `playwright/package.json` uses `^` ranges with `npm install` in `playwright/run.sh:220`: new finding |
| 61 | Immutable artifact, build once | keep | the tests run the jar of the build step; the image of `Dockerfile` is built again from source, without tests (`-DskipTests`): new finding, matters once an image is shipped |
| 62 | Shift-left / cost-ordered testing | keep | unit, integration and e2e start together after the build, two at a time (`scripts/ci/dagu/ci.yaml`): cost order is not used; low |
| 63 | Cache dependencies, invalidate correctly | keep | `--mount=type=cache`, cache volumes |
| 64 | Pipeline observability | keep | Dagu run history |
| 65 | Isolation between runs | keep | own stacks and ports per stage |
| 66 | Pipeline speed as a first-class metric | change (E21) | no time budget found; durations are collected by the `pipeline_metrics` step |
| 67 | Shift-left security (dependency and secret scanning as a real gate) | keep | no scanner in the tree: known, put off until a hosted CI; the OWASP project is an incubator project |
| 68 | Branch protection with required status checks | keep | no hosted CI: known, same reason |

No entry is removed: none is wrong as a practice, only in its wording or source.

##### Steps

###### Step 0. Record the findings (main thread)

- **Depends on:** nothing. **Executor:** main thread, no agent (it owns the task file).
- **Files:** `backlog/tasks/improvement-284-full-project-review-and-documentation-audit.md`.
- **Input:** the table above and the "In the project" lines of steps 2 to 4.
- **Change:** under `### 15 result` add as `15.n`, state `to consider`, only what is marked "new finding" or listed here:
  no Content-Security-Policy; page state read once in eight Playwright checks; four long scripts without strict mode;
  `curl` without `--fail` and checksum in two files; no lockfile for the Playwright lint tools; images by tag only; the
  shipped image is not the tested jar; plus the decisions of `plan-human.md`.
- **Verification:** re-read each named line before recording it.
- **Sources:** `sources.md`.

###### Step 1. Correct the existing entries

- **Depends on:** the owner's approval. **Executor:** `haiku`. **File:** `docs/best-practices.md`.
- **Input:** the 21 pairs below. **Exact change:** for each, replace the old text by the new text with the `Edit` tool, nothing else.
- **Verification:** every replacement reports success; `git diff --stat` shows one file.

####### E1

The acronym is credited to the wrong person. Sources: https://en.wikipedia.org/wiki/SOLID

Old:

````text
SOLID is not one practice but an umbrella acronym for five related object-oriented design
principles, coined by Robert C. Martin in "Design Principles and Design Patterns" (2000) and
popularized further in "Clean Code" and "Agile Software Development, Principles, Patterns, and
Practices." Used for: keeping a class-based codebase maintainable and extensible as it grows —
each of the five addresses a different way uncontrolled coupling or bloated responsibility
otherwise creeps in.
````

New:

````text
SOLID is not one practice but an umbrella acronym for five related object-oriented design
principles, brought together by Robert C. Martin (starting with "Design Principles and Design
Patterns", 2000) and popularized in "Agile Software Development, Principles, Patterns, and
Practices"; the acronym itself is credited to Michael Feathers, about 2004. Used for: keeping a
class-based codebase maintainable and extensible as it grows — each of the five addresses a
different way uncontrolled coupling or bloated responsibility otherwise creeps in.
````

####### E2

The source is named only as "widely attributed". Sources: https://www.jamesshore.com/v2/blog/2005/fail-fast-is-online

Old:

````text
- **Fail fast** — surface an invalid state or input as close as possible to where it occurs, rather
  than letting it propagate silently. Used for: catching a bug at its real source instead of
  chasing a confusing failure far downstream, once corrupted state has already spread. Source:
  widely attributed to Jim Shore's writing on the practice, and a standard tenet of
  defensive/contract-based programming.
````

New:

````text
- **Fail fast** — surface an invalid state or input as close as possible to where it occurs, rather
  than letting it propagate silently. Used for: catching a bug at its real source instead of chasing
  a confusing failure far downstream, once corrupted state has already spread. Source: Jim Shore,
  "Fail Fast", IEEE Software (September/October 2004).
````

####### E3

FIRST was not coined by Robert C. Martin. Sources: https://agileinaflash.blogspot.com/2009/02/first.html

Old:

````text
FIRST groups five qualities a good unit test should have, coined by Robert C. Martin in "Clean
Code" and formalized further in "Pragmatic Unit Testing." Used for: giving a concrete checklist for
what makes a unit test actually trustworthy and worth keeping in a suite, rather than "some test
exists."
````

New:

````text
FIRST groups five qualities a good unit test should have, devised by Tim Ottinger and Brett
Schuchert and published in "Clean Code"; "Pragmatic Unit Testing" uses a variant of the list. Used
for: giving a concrete checklist for what makes a unit test actually trustworthy and worth keeping
in a suite, rather than "some test exists."
````

####### E4

The London school verifies calls between objects, so it is not a source for this practice. Sources: https://abseil.io/resources/swe-book/html/ch12.html, https://martinfowler.com/articles/mocksArentStubs.html

Old:

````text
- **Test behavior, not implementation** — assert on observable outcomes reachable through a public
  entry point, not on private internal state or mechanism. Used for: keeping a test valid across an
  internal refactor, since it only breaks when real observable behavior actually changes. Source: a
  core tenet of both classical and London-school unit testing philosophy (Kent Beck, Martin Fowler).
````

New:

````text
- **Test behavior, not implementation** — assert on observable outcomes reachable through a public
  entry point, not on private internal state or on which calls were made on the way. Used for:
  keeping a test valid across an internal refactor, since it only breaks when real observable
  behavior actually changes. Source: "Software Engineering at Google", chapter "Unit Testing";
  Martin Fowler, "Mocks Aren't Stubs", which also describes the opposite, mockist (London) style and
  its closer coupling to the implementation.
````

####### E5

A unit test does not have to mock its collaborators. Sources: https://martinfowler.com/bliki/UnitTest.html

Old:

````text
- **One abstraction level per test** — a unit test mocks its collaborators, an integration test
  exercises real infrastructure (e.g. a real database), an end-to-end test drives a real browser;
  don't blur the levels within one test. Used for: keeping each test's failure meaningful — a mixed
  test that touches multiple levels makes it unclear which layer actually broke. Source: the
  standard testing-pyramid model (Mike Cohn, "Succeeding with Agile").
````

New:

````text
- **One test level per test** — a unit test runs one unit in memory, with real collaborators where
  they are fast and deterministic and test doubles where they are not; an integration test exercises
  real infrastructure (e.g. a real database); an end-to-end test drives a real browser. Don't blur
  the levels within one test. Used for: keeping each test's failure meaningful — a mixed test that
  touches multiple levels makes it unclear which layer actually broke. Source: the testing-pyramid
  model (Mike Cohn, "Succeeding with Agile"); Martin Fowler, "UnitTest", on solitary and sociable
  tests.
````

####### E6

The JUnit guide gives no such advice, and the current version is JUnit 6. Sources: https://abseil.io/resources/swe-book/html/ch12.html, https://docs.junit.org/current/writing-tests/parameterized-classes-and-tests.html

Old:

````text
- **Prefer parameterized tests over branching inside a test body** — an `if`/`for` inside a test
  usually means it should be two tests or one `@ParameterizedTest`. Used for: making every case run
  and report independently, instead of one branch silently never executing or masking another
  case's failure. Source: the JUnit 5 User Guide's own guidance on parameterized tests.
````

New:

````text
- **No logic in a test body** — an `if`/`for` inside a test usually means it should be two tests or
  one `@ParameterizedTest`. Used for: making every case run and report independently, and keeping
  the test itself too simple to hide a bug. Source: "Software Engineering at Google", chapter "Unit
  Testing" ("Don't put logic in tests"); the JUnit User Guide for the parameterized-test mechanism.
````

####### E7

The named source does not advise tolerant comparisons; it advises removing the cause. Sources: https://martinfowler.com/articles/nonDeterminism.html

Old:

````text
- **Guard against flaky, timing-dependent assertions** — prefer tolerant/deterministic comparisons
  (e.g. an explicit ordering column) over exact equality on values affected by real-world timing or
  network/database round-trips. Used for: preventing an intermittent, environment-dependent failure
  that erodes trust in the whole suite over time. Source: general test-reliability guidance found
  throughout the test-automation literature (e.g. Martin Fowler's writing on "Eradicating
  Non-Determinism in Tests").
````

New:

````text
- **Remove non-determinism at its source** — take the time from a clock the test can set, wait by
  polling a condition with a deadline instead of a fixed sleep, order results by an explicit column,
  and keep tests isolated; a test that is still flaky is quarantined and fixed quickly. Used for:
  preventing an intermittent, environment-dependent failure that erodes trust in the whole suite
  over time. Source: Martin Fowler, "Eradicating Non-Determinism in Tests".
````

####### E8

Adds the rule for tests that change data on the server, and the warning about the saved file. Sources: https://playwright.dev/docs/auth

Old:

````text
- **Reuse an authenticated session via `storageState`** — log in through the UI once, persist the
  resulting storage state, and reuse it across tests that don't need to test the login flow itself.
  Used for: cutting the repeated cost of a full UI login in every single test that merely needs to
  already be logged in.
````

New:

````text
- **Reuse an authenticated session via `storageState`** — log in once, persist the resulting storage
  state, and reuse it across tests that don't need to test the login flow itself; when tests change
  server-side state, give every parallel worker its own account, and never commit the saved state.
  Used for: cutting the repeated cost of a full login in every single test that merely needs to
  already be logged in.
````

####### E9

`retain-on-failure` does record every run; only the passed ones are deleted. Sources: https://playwright.dev/docs/test-use-options

Old:

````text
- **Capture a trace on real failure, not unconditionally** — pairing `trace: 'on-first-retry'` with
  at least one retry (or `retain-on-failure`) gives a real post-mortem artifact without the overhead
  of tracing every run. Used for: having a real, replayable record of what happened right when a
  test actually failed, without paying the overhead of recording every successful run too.
````

New:

````text
- **Keep a trace of a real failure, not of every run** — `trace: 'on-first-retry'` with at least one
  retry records only the retry and costs nothing on a passing run; `retain-on-failure` records every
  run and keeps only the failed ones, so it also shows the first failure, at the price of the
  recording overhead. Used for: having a real, replayable record of what happened right when a test
  actually failed.
````

####### E10

It is an official Playwright recommendation, and plain JavaScript needs another rule. Sources: https://playwright.dev/docs/best-practices

Old:

````text
- **Lint test code for lost `await`s** — an un-awaited promise in a test is a real, silent failure
  mode; a rule like `no-floating-promises` catches it statically. Used for: catching, at write time,
  a class of bug that otherwise only shows up later as a flaky or falsely-passing test. Source: the
  `typescript-eslint` rule `no-floating-promises`.
````

New:

````text
- **Lint test code for lost `await`s** — an un-awaited promise in a test is a real, silent failure
  mode; `@typescript-eslint/no-floating-promises` (TypeScript) or
  `playwright/missing-playwright-await` (plain JavaScript) catches it statically. Used for:
  catching, at write time, a class of bug that otherwise only shows up later as a flaky or
  falsely-passing test. Source: the official Playwright "Best Practices" guide ("Lint your tests").
````

####### E11

It is an official Playwright recommendation, not general guidance. Sources: https://playwright.dev/docs/best-practices

Old:

````text
- **Keep the test runner version current** — staying on a recent Playwright release surfaces new
  browser-engine regressions early rather than discovering them once already behind. Used for:
  spreading out the cost of keeping up with browser-engine changes instead of absorbing it all at
  once in a large, overdue upgrade. Source: general test-tooling maintenance guidance, consistent
  with Playwright's own frequent release cadence.
````

New:

````text
- **Keep the test runner version current** — staying on a recent Playwright release surfaces new
  browser-engine regressions early rather than discovering them once already behind. Used for:
  spreading out the cost of keeping up with browser-engine changes instead of absorbing it all at
  once in a large, overdue upgrade. Source: the official Playwright "Best Practices" guide ("Keep
  your Playwright dependency up to date").
````

####### E12

Factually wrong: the exceptions belong to `-e` only; `-u` stops the script in a condition too. Checked by running bash 5.1. Sources: https://man7.org/linux/man-pages/man1/bash.1.html, https://mywiki.wooledge.org/BashFAQ/105

Old:

````text
`set -euo pipefail` is itself a group of three independent flags combined into one standard
"strict mode" convention (e.g. discussed in MIT SIPB's "Writing Safe Shell Scripts"). Used for:
turning a script's default silently-tolerant behavior into fail-fast behavior, so a broken step
stops the script instead of letting it continue on bad data. Important limitation worth knowing:
none of the three trigger inside a condition, on the left side of `&&`/`||`, on a non-final command
in such a chain, or inside a function whose result is being tested — this combination is not a
complete safety net on its own.
````

New:

````text
`set -euo pipefail` is itself a group of three independent flags combined into one common "strict
mode" convention. Used for: turning a script's default silently-tolerant behavior into fail-fast
behavior, so a broken step stops the script instead of letting it continue on bad data. Important
limitation worth knowing: `-e` does not trigger inside a condition, in a `&&`/`||` chain except
after the last operator, for a command inverted with `!`, or anywhere inside a function whose result
is being tested; `-u` and `pipefail` have no such exceptions. Whether `-e` is worth its surprises is
debated (BashFAQ 105 lists them), so a step that must not fail silently is still checked explicitly.
Source: the Bash manual, the `set` builtin.
````

####### E13

Factually wrong: the status is that of the last failing stage, not the first. Checked by running bash 5.1. Sources: https://man7.org/linux/man-pages/man1/bash.1.html

Old:

````text
- **`-o pipefail`** — make a pipeline's exit status the first non-zero status of any stage, not just
  the last one. Used for: making a failure in an early pipeline stage (e.g. the producing command in
  `cmd | tee log`) actually visible, instead of being masked by a later stage that itself succeeds.
````

New:

````text
- **`-o pipefail`** — make a pipeline's exit status that of the last (rightmost) stage that failed,
  or zero when every stage succeeded, instead of always that of the final stage. Used for: making a
  failure in an early pipeline stage (e.g. the producing command in `cmd | tee log`) actually
  visible, instead of being masked by a later stage that itself succeeds.
````

####### E14

An `ERR` trap does not run on a clean exit, and the source is old. Sources: https://man7.org/linux/man-pages/man1/bash.1.html

Old:

````text
- **Use `trap` for cleanup** — `set -e` alone does not guarantee cleanup code runs; `trap 'cleanup'
  EXIT`/`ERR` runs regardless of how the script exits. Used for: guaranteeing a resource (a temp
  file, a background process, a container) gets cleaned up even when the script exits early or
  unexpectedly. Source: the Advanced Bash-Scripting Guide's chapter on signal handling.
````

New:

````text
- **Use `trap` for cleanup** — `set -e` alone does not guarantee cleanup code runs; `trap 'cleanup'
  EXIT` runs whenever the shell exits, on success or failure (not after `kill -9`). An `ERR` trap
  runs only when a command fails, so it is for reporting, not for cleanup. Used for: guaranteeing a
  resource (a temp file, a background process, a container) gets cleaned up even when the script
  exits early or unexpectedly. Source: the Bash manual, the `trap` builtin.
````

####### E15

The Google Shell Style Guide never mentions `mktemp`. Sources: https://man7.org/linux/man-pages/man1/mktemp.1.html, https://google.github.io/styleguide/shellguide.html

Old:

````text
- **Prefer `mktemp` over a hardcoded temp path** — a predictable temp path is both a race condition
  and, in shared environments, a security risk. Used for: avoiding two concurrent runs (or an
  attacker) colliding on the same predictable filename. Source: standard Unix scripting guidance
  found in most shell style guides, including the Google Shell Style Guide.
````

New:

````text
- **Prefer `mktemp` over a hardcoded temp path** — a predictable temp path is both a race condition
  and, in shared environments, a security risk. Used for: avoiding two concurrent runs (or an
  attacker) colliding on the same predictable filename. Source: the `mktemp` manual page.
````

####### E16

The original format also has a Status. Sources: https://www.cognitect.com/blog/2011/11/15/documenting-architecture-decisions

Old:

````text
- **Context, Decision, Consequences** — a decision's context, what was decided, and its resulting
  consequences are recorded together in one entry. Used for: letting a later reader understand not
  just what was chosen but why, and what tradeoff was knowingly accepted — without that, a future
  change can silently re-break a problem the original decision already solved.
````

New:

````text
- **Context, Decision, Status, Consequences** — a decision's context, what was decided, whether it
  is proposed, accepted, deprecated or superseded, and its resulting consequences are recorded
  together in one entry. Used for: letting a later reader understand not just what was chosen but
  why, and what tradeoff was knowingly accepted — without that, a future change can silently
  re-break a problem the original decision already solved.
````

####### E17

A primary source exists. Sources: https://www.writethedocs.org/guide/docs-as-code/

Old:

````text
- **Docs-as-code** — documentation is versioned and reviewed through the same process as the code it
  describes, not maintained on a separate, unreviewed channel. Used for: giving documentation the
  same review discipline, history, and traceability that code already gets. Source: a widely
  adopted modern technical-writing practice.
````

New:

````text
- **Docs-as-code** — documentation is written with the same tools as code: version control,
  plain-text markup, review and automated tests, not maintained on a separate, unreviewed channel.
  Used for: giving documentation the same review discipline, history, and traceability that code
  already gets. Source: the Write the Docs guide, "Docs as Code".
````

####### E18

A primary source exists. Sources: https://www.nngroup.com/articles/progressive-disclosure/

Old:

````text
- **Progressive disclosure** — give a reader a short, immediately useful entry point before the full
  depth of detail, rather than requiring the whole document to be read to get started. Used for:
  letting a reader get productive quickly, while the deeper detail is still there for whoever
  actually needs it. Source: a general technical-writing and UX-writing principle.
````

New:

````text
- **Progressive disclosure** — give a reader a short, immediately useful entry point before the full
  depth of detail, rather than requiring the whole document to be read to get started. Used for:
  letting a reader get productive quickly, while the deeper detail is still there for whoever
  actually needs it. Source: Jakob Nielsen, "Progressive
  Disclosure" (Nielsen Norman Group, 2006).
````

####### E19

A primary source exists. Sources: https://developers.google.com/style/timeless-documentation

Old:

````text
- **Don't embed ephemeral state in current-state documentation** — a document describing what *is*
  true today should not carry a dated "resolved on X" narrative or a reference that will go stale
  the moment the thing it points to is renamed or archived. Used for: keeping a "current state"
  document trustworthy indefinitely, instead of accumulating outdated narrative a reader can't tell
  apart from what's still true. Source: general documentation-maintenance practice.
````

New:

````text
- **Don't embed ephemeral state in current-state documentation** — a document describing what *is*
  true today should not carry a dated "resolved on X" narrative or a reference that will go stale
  the moment the thing it points to is renamed or archived. Used for: keeping a "current state"
  document trustworthy indefinitely, instead of accumulating outdated narrative a reader can't tell
  apart from what's still true. Source: the Google
  developer documentation style guide, "Timeless documentation".
````

####### E20

A tag can be moved to another image; the entry names only versions. Sources: https://docs.docker.com/build/building/best-practices/, https://docs.npmjs.com/cli/v11/commands/npm-ci

Old:

````text
- **Reproducibility** — a build or test run should produce the same result regardless of which
  machine it runs on, via pinned dependency versions and hermetic test infrastructure (e.g.
  containerized databases) rather than "works on my machine." Used for: making a failure
  investigatable by anyone, on any machine, instead of being tied to one specific environment's
  quirks.
````

New:

````text
- **Reproducibility** — a build or test run should produce the same result regardless of which
  machine it runs on, via pinned dependency versions (a committed lockfile, installed with `npm ci`;
  an image pinned by digest, because a tag can be moved) and hermetic test infrastructure (e.g.
  containerized databases) rather than "works on my machine." A pin needs an automated update, or it
  also freezes the security fixes. Used for: making a failure investigatable by anyone, on any
  machine, instead of being tied to one specific environment's quirks. Source: the Docker "Building
  best practices" guide; the npm documentation of `npm ci`.
````

####### E21

DORA does not measure pipeline duration. Sources: https://martinfowler.com/articles/continuousIntegration.html, https://dora.dev/guides/dora-metrics/

Old:

````text
- **Pipeline speed as a first-class metric** — a slow pipeline erodes the fast-feedback benefit CI
  exists to provide in the first place. Used for: treating pipeline duration as something to
  actively budget and defend, the same way test coverage or error rate already is. Source: broadly
  consistent with the DORA (DevOps Research and Assessment) metrics research, popularized in
  "Accelerate" (Forsgren, Humble, Kim).
````

New:

````text
- **Keep the build fast** — a slow pipeline erodes the fast-feedback benefit CI exists to provide in
  the first place; ten minutes for the main build is the usual target, with slower tests in a later
  stage. Used for: treating pipeline duration as something to actively budget and defend, the same
  way test coverage or error rate already is. Source: Martin Fowler, "Continuous Integration".
  DORA's five delivery metrics do not include it; it is only a part of change lead time.
````

###### Step 2. Add the missing practices to the six areas

- **Depends on:** step 1 (same file). **Executor:** `haiku`. **File:** `docs/best-practices.md`.
- **Input:** the blocks below. **Exact change:** insert each block directly after the last line of the named entry, with no blank
  line between. In the introduction of "Official Playwright Best Practices" replace `The following seven practices` by
  `The following practices`.
- **Verification:** the count of lines starting with `- **` grows by 20.
- JUnit gets no separate addition: its missing practices (no logic in tests, a clock the test can set, polling with a deadline,
  quarantine, real collaborators) are inside E5, E6 and E7.

####### N1. Java, after "Fail fast"

````text
- **Constructor injection** — required dependencies arrive through the constructor; a long
  constructor is a sign that the class has too many responsibilities. Used for: immutable, fully
  initialized components that a test can create without a container. Source: the Spring Framework
  reference, "Dependency Injection".
- **`Optional` is a return type** — it says "no result" is possible; it is not a parameter type and
  is never itself `null`. Used for: making absence visible in the signature without spreading
  wrappers. Source: the Java API documentation of `Optional`.
- **State nullness in the type** — code is non-null by default and the exceptions are marked, so a
  tool can check it at build time. Used for: finding a possible `null` before it reaches production.
  Source: the Spring Framework reference, "Null-safety" (JSpecify `@NullMarked`, optionally
  NullAway).
- **Virtual threads are not pooled** — one thread per task; a limit on a scarce resource is a
  semaphore or the connection pool itself, and no expensive object is cached per thread. Used for:
  scaling blocking code without exhausting what stands behind it. Source: the Java 25 core libraries
  guide, "Virtual Threads".
- **Know where a transaction starts** — a call inside the same class does not pass the proxy and
  starts no transaction, and a checked exception does not roll back by default. Used for: keeping a
  multi-step write all-or-nothing. Source: the Spring Framework reference, "Using @Transactional".
- **Bind every value, index every foreign key you delete or join by** — user input reaches SQL only
  as a parameter, and the referencing column of a foreign key gets its own index, which the database
  does not create. Used for: closing injection and avoiding a full scan on every parent delete.
  Source: the Vaadin documentation, "Common Vulnerabilities"; the PostgreSQL documentation,
  "Constraints".
- **A timeout on every remote call, a retry only when it is safe** — connection and response time
  are both limited, and a call with side effects is repeated only if it is idempotent. Used for:
  keeping one slow dependency from taking the caller down, and not writing twice. Source: the Amazon
  Builders' Library, "Timeouts, retries, and backoff with jitter".
- **Change a schema or contract in steps** — add the new form beside the old one, move the users,
  then remove the old one. Used for: deploying and rolling back without stopping the old version.
  Source: Danilo Sato, "ParallelChange" (martinfowler.com).
````

| Practice | Source | In the project |
|---|---|---|
| Constructor injection | https://docs.spring.io/spring-framework/reference/core/beans/dependencies/factory-collaborators.html | followed: no `@Autowired` in shipped code; 17 dependencies in one form handler is known (9.8) |
| `Optional` is a return type | https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/util/Optional.html | followed: no `Optional` parameter found |
| State nullness in the type | https://docs.spring.io/spring-framework/reference/core/null-safety.html | differs: runtime `lombok.NonNull` on parameters, no `@NullMarked`; decision D4 |
| Virtual threads are not pooled | https://docs.oracle.com/en/java/javase/25/core/virtual-threads.html | followed: enabled in `marketplace-app/src/main/resources/application.yml:22`, no pool or `ThreadLocal` in shipped code; the pool size is the default |
| Know where a transaction starts | https://docs.spring.io/spring-framework/reference/data-access/transaction/declarative/annotations.html | not checked method by method (26 files) |
| Bind every value, index every foreign key you delete or join by | https://www.postgresql.org/docs/current/ddl-constraints.html | values: the `.sql(` calls that join strings add constants, a `where` or a sort clause, not read one by one; index missing on `user_information.deleted_by`, known (13.11) |
| A timeout on every remote call, a retry only when it is safe | https://builder.aws.com/content/3EumjoZascWd1oZiEgL8ORlv3qE/timeouts-retries-and-backoff-with-jitter | not followed in `marketplace-mcp/src/main/java/org/ost/mcp/rest/RestApiClient.java:33`, known (8.25, 8.26) |
| Change a schema or contract in steps | https://martinfowler.com/bliki/ParallelChange.html | not applicable until there is production data |

####### N2. Playwright official practices, after "Locator priority"

````text
- **Narrow down by chaining and filtering** — find the row or card first, then the element inside
  it, instead of a position in the page. Used for: keeping a locator unique when the page grows.
- **Test in every browser engine you support** — the same tests run as projects for Chromium,
  Firefox and WebKit. Used for: finding what works in one engine only.
- **Scan for accessibility, and test by hand too** — an automated scan finds missing names, poor
  contrast and duplicate ids, but many problems are found only manually. Used for: catching the
  mechanical part of accessibility on every run.
````

| Practice | Source | In the project |
|---|---|---|
| Narrow down by chaining and filtering | https://playwright.dev/docs/best-practices | followed: one raw `.locator(` left |
| Test in every browser engine you support | https://playwright.dev/docs/best-practices | not followed: `playwright/playwright.config.js` sets no browser, so the default runs alone; decision D5 |
| Scan for accessibility, and test by hand too | https://playwright.dev/docs/accessibility-testing | partly: `playwright/e2e/08-accessibility.spec.js` checks only names of icon buttons; decision D5 |

####### N3. Bash, after "Structured, timestamped logging"

````text
- **Declare and assign separately** — `local x; x=$(cmd)`, because `local x=$(cmd)` returns the
  status of `local`. Used for: not losing a failure that `-e` would otherwise catch. Source: the
  Google Shell Style Guide; ShellCheck `SC2155`.
- **Arrays for argument lists, no `eval`** — a list of arguments is an array expanded as
  `"${args[@]}"`. Used for: keeping values with spaces whole and never running data as code. Source:
  the Google Shell Style Guide.
- **Errors go to standard error** — messages about a failure are not mixed into the output another
  command reads. Used for: safe use of a script in a pipeline or `$(...)`. Source: the Google Shell
  Style Guide.
- **Leave the shell when a script grows** — over about 100 lines, or with complex control flow, a
  structured language is easier to test and change. Used for: keeping logic where it can be tested.
  Source: the Google Shell Style Guide.
- **Make a download fail and check it** — `curl --fail` turns an HTTP error into a failure instead
  of saving the error page as the file, and a checksum proves the content. Used for: not installing
  a broken or replaced tool. Source: the curl manual page.
````

| Practice | Source | In the project |
|---|---|---|
| Declare and assign separately | https://www.shellcheck.net/wiki/SC2155 | not followed once: `docs/architecture/scripts/model/script-headers.sh:103`, known (2.2) |
| Arrays for argument lists, no `eval` | https://google.github.io/styleguide/shellguide.html | `eval` only in three test scripts, for example `scripts/utils/wait-for-app.test.sh:34` |
| Errors go to standard error | https://google.github.io/styleguide/shellguide.html | not checked script by script |
| Leave the shell when a script grows | https://google.github.io/styleguide/shellguide.html | not followed: 30 of 80 scripts are longer, the longest is `scripts/activity-monitor/run.sh` with 867 lines; decision D6 |
| Make a download fail and check it | https://curl.se/docs/manpage.html | not followed: `scripts/ci/docker-entrypoint.sh:40`, `scripts/utils/ensure-docker-plugins.sh:30`, `:48`; followed in `scripts/utils/ensure-kube-tools.sh:48` |

####### N4. Documentation, after "Automated staleness checks"

````text
- **Test the documentation** — links, examples and generated parts are checked by a script in the
  pipeline. Used for: finding a dead link or a wrong example before a reader does. Source: the Write
  the Docs guide, "Docs as Code".
````

| Practice | Source | In the project |
|---|---|---|
| Test the documentation | https://www.writethedocs.org/guide/docs-as-code/ | partly: module lists, counts and flows are checked in the `docs` step of `scripts/ci/dagu/ci.yaml`; no link check was found there |

####### N5. CI/CD, after "Branch protection with required status checks"

````text
- **Know what is inside an artifact** — a list of components (SBOM) and a signed record of how it
  was built. Used for: answering "are we affected" when a vulnerability is published. Source: SLSA
  1.2; OWASP Top 10:2025, "Software Supply Chain Failures"; the OWASP DevSecOps Guideline.
- **Fix a broken build first, integrate daily** — nobody has a more important task than a red main
  line, and branches live for hours or days, not weeks. Used for: keeping merges small and the main
  line releasable. Source: Martin Fowler, "Continuous Integration".
- **Small image, unprivileged user** — build in one stage, run in another that holds only the
  result, as a user without root rights. Used for: a smaller attack surface. Source: the Docker
  "Building best practices" guide.
````

| Practice | Source | In the project |
|---|---|---|
| Know what is inside an artifact | https://slsa.dev/spec/v1.2/ | not done; belongs to the scanning gap known since the earlier audit |
| Fix a broken build first, integrate daily | https://martinfowler.com/articles/continuousIntegration.html | not checked as a practice; the current branch is 19 commits ahead of `main`, whose last commit is of 14 December |
| Small image, unprivileged user | https://docs.docker.com/build/building/best-practices/ | followed: `Dockerfile` |

###### Step 3. Add the seventh area (only when decision D2 is "yes")

- **Depends on:** step 2, decision D2. **Executor:** `haiku`. **File:** `docs/best-practices.md`.
- **Exact change:** append the block to the end of the file after one blank line, and replace the first paragraph.
- **Verification:** the file ends with the new section; the first paragraph says "seven areas".

Old first paragraph:

````text
A general, project-independent reference of software engineering best practices across six areas:
Java design principles, JUnit/automated testing, Playwright/end-to-end testing, Bash scripting,
documentation, and CI/CD. Each entry names its practice, a short definition, and the source that
originated or best documents it.
````

New first paragraph:

````text
A general, project-independent reference of software engineering best practices across seven areas:
Java design principles, JUnit/automated testing, Playwright/end-to-end testing, Bash scripting,
documentation, CI/CD, and web applications (security, HTTP API, accessibility). Each entry names its
practice, a short definition, and the source that originated or best documents it.
````

New section:

````text
## Web Application: Security, HTTP API, Accessibility

- **Verify against a named standard** — OWASP Top 10:2025 for awareness, ASVS 5.0 as the list of
  checkable requirements. Used for: reviewing security by a list, not by memory. Source: OWASP.
- **Sanitize HTML, then set a Content-Security-Policy** — user HTML is cleaned with an allow-list,
  and the policy limits what a script could still do. Used for: two independent barriers against
  script injection. Source: the Vaadin documentation, "Common Vulnerabilities" and "Content Security
  Policy"; Spring Security, which adds no such policy by default.
- **Store a password with a slow, memory-hard hash** — Argon2id first; bcrypt only for existing
  systems and with its 72-byte limit enforced. Used for: making a stolen table expensive to crack.
  Source: the OWASP Password Storage Cheat Sheet.
- **Respect the meaning of HTTP methods** — a safe method changes nothing, `PUT` and `DELETE` can be
  repeated with the same effect, and a conditional request protects an edit from being overwritten.
  Used for: clients, caches and retries that work without special knowledge. Source: RFC 9110.
- **One standard error body** — `application/problem+json` with type, title, status and detail, and
  no internal message or stack trace in it. Used for: one error handler in every client and no
  leaked internals. Source: RFC 9457.
- **WCAG 2.2, level AA** — every function by keyboard, a visible focus that nothing covers, a name
  for every control, targets of at least 24 by 24 CSS pixels, no puzzle at sign-in. Used for: an
  application people with disabilities can use, measured by a public standard. Source: W3C, "What's
  New in WCAG 2.2".
````

| Practice | Source | In the project |
|---|---|---|
| Verify against a named standard | https://asvs.owasp.org/ | the word search found no reference to either in the rules; the security review of node 7 used none by name |
| Sanitize HTML, then set a Content-Security-Policy | https://vaadin.com/docs/latest/flow/security/protections/content-security-policy | half: HTML is sanitized on save, but no policy is set in `marketplace-app/src/main/java/org/ost/marketplace/config/SecurityConfig.java`; new finding |
| Store a password with a slow, memory-hard hash | https://cheatsheetseries.owasp.org/cheatsheets/Password_Storage_Cheat_Sheet.html | differs: `UserAutoConfiguration.java:70` uses the default delegating encoder; the 72-byte limit is known (8.20) |
| Respect the meaning of HTTP methods | https://www.rfc-editor.org/rfc/rfc9110.html | followed with `If-Match`; the weak ETag content is known (8.28) |
| One standard error body | https://www.rfc-editor.org/rfc/rfc9457.html | differs: own `ErrorResponse` in `marketplace-rest-api/src/main/java/org/ost/restapi/api/error/ApiExceptionHandler.java`; the raw message is known (7.14); decision D3 |
| WCAG 2.2, level AA | https://www.w3.org/WAI/standards-guidelines/wcag/new-in-22/ | no target level is written in the rules; only icon-button names are tested |

###### Step 4. Refresh the page that shows the file

- **Depends on:** steps 1 to 3. **Executor:** main thread. **Files:** `docs/architecture/data/architecture-model.json`,
  `docs/architecture/architecture-map.html` (generated; both embed the file).
- **Input:** the edited file. **Exact change:** run `bash docs/architecture/scripts/generate-architecture-model.sh`.
- **Verification:** the script exits 0. Its diff may also hold older changes, because the map was already behind (5.1).

##### Verification of the whole

1. `git grep -nE 'first non-zero|none of the three|seven practices|JUnit 5' -- docs/best-practices.md` finds nothing.
2. The file names no project class, path, task or decision number.
3. `bash -c 'set -o pipefail; (exit 3)|(exit 5)|true; echo $?'` prints 5, and
   `bash -c 'set -u; if [ "$x" = 1 ]; then :; fi; echo after'` stops without printing `after`.

##### Not checked, with the reason

- Books and papers named as sources (Martin, Meyer, Hunt and Thomas, Freeman and Pryce, Meszaros, Cohn, Humble and Farley,
  Osherove, Khorikov, Holland, Liskov): not available online in full; only the attributions listed as edits were checked.
- The FIRST page in "Clean Code" and the acronym page in "Clean Architecture": quoted through a blog post of the author and an
  encyclopedia article.
- The MIT SIPB page (certificate rejected) and gnu.org (connection refused): the Bash manual was read at man7.org instead.
  A search result says SIPB recommends `set -euf -o pipefail`, not the form the file cites, so E12 drops that source.
- openjdk.org (403): Oracle's Java 25 documentation was read instead.
- The "Fail Fast" article itself: only its bibliographic record, from a search result.
- Self-invocation of `@Transactional`, substitutability, Law of Demeter, command-query separation, quality of each mock, errors
  to standard error, quoting: need reading, not searching.
- Diataxis, OWASP and GitHub statements that stay unchanged were not compared word by word.
- WCAG criteria on keyboard use, visible focus and control names are older than 2.2 and were not looked up; the page read covers
  only what 2.2 adds.
- Nothing was built or tested in the project; `.env` was not opened. Vulnerable versions: node 10 of the task.

#### Notes

Purpose: findings, the comparison of variants and the differences from the project's own practice.

##### Findings

- Bash run on 5.1.16: with pipefail (exit 3)|(exit 5)|true returns 5, the last non-zero status, not the first; set -u stops the script inside an if condition and left of || (exit 127); a failure under pipefail is seen by if. The file states the opposite of both
- Task 195 itself recorded that the -e exemption does not extend to -u, so the file contradicts its own source task
- Since task 195 the locators were migrated (605 getByRole, 221 getByTestId, 1 raw locator), storageState is used per worker and the runner is parallel: three items it deferred are done
- No Content-Security-Policy is set in src/main or scripts; user HTML is sanitized on save and rendered through innerHTML in six views
- Foreign keys in the changelogs: 7, one without a leading index (user_information.deleted_by), already recorded as 13.11

##### Variants and comparison

- A: only correct the wrong entries. B: correct and add missing practices, with a seventh section for web applications. C: rewrite the file. A leaves the stack uncovered, C loses entries that are right; B is planned, with the seventh section as the owner's choice
- Stop rule: the last five sources changed no verdict

##### Differences from the project

- EARLY CONFLICT: file says ADRs are superseded, never deleted; .claude/rules/adr.md edits them in place with History and allows removal in a user-approved review
- EARLY CONFLICT: JDK guidance favours exhaustive switch over sealed types; .claude/rules/java-no-type-branching.md allows it only for rendering
- Other differences, kept as the project has them: runtime NonNull instead of JSpecify, own ErrorResponse instead of RFC 9457, delegating (bcrypt by default) password encoder instead of Argon2id, long scenario tests, shell scripts over 100 lines

#### Sources

Purpose: every source the planner used, written with add-source.sh.
Level: 0 is a direct source, 1 and 2 are reached by following references when sources conflict.

| link | taken | confirms or contradicts | date | type | level | confidence |
|---|---|---|---|---|---|---|
| https://google.github.io/styleguide/shellguide.html | never mentions trap or mktemp; asks for separate local declaration, arrays, no eval, errors to STDERR, rewrite over 100 lines | contradicts | 2026-12-24 | official-doc | 0 | high |
| https://playwright.dev/docs/best-practices | keep dependency up to date and lint tests are official practices; also chaining, all browsers, sharding, soft assertions | contradicts | 2026-12-24 | official-doc | 0 | high |
| https://en.wikipedia.org/wiki/SOLID | acronym coined about 2004 by Michael Feathers, cites Martin, Clean Architecture p. 58 | contradicts | 2026-12-24 | other | 1 | medium |
| https://agileinaflash.blogspot.com/2009/02/first.html | FIRST made by Tim Ottinger with Brett Schuchert, I is Isolated | contradicts | 2026-12-24 | blog | 0 | high |
| https://martinfowler.com/articles/mocksArentStubs.html | London style verifies outbound calls and is coupled to implementation | contradicts | 2026-12-24 | blog | 0 | high |
| https://martinfowler.com/bliki/UnitTest.html | unit tests may be sociable with real collaborators, doubles are not required | contradicts | 2026-12-24 | blog | 0 | high |
| https://martinfowler.com/articles/nonDeterminism.html | wrap the clock, no bare sleeps, isolate, quarantine; no advice for tolerant comparisons | contradicts | 2026-12-24 | blog | 0 | high |
| https://docs.junit.org/current/writing-tests/parameterized-classes-and-tests.html | current guide is JUnit 6.1.3 and gives no advice against branching in tests | contradicts | 2026-12-24 | official-doc | 0 | high |
| https://mywiki.wooledge.org/BashFAQ/105 | set -e is unreliable, contributors disagree | neutral | 2026-12-24 | other | 1 | medium |
| https://www.cognitect.com/blog/2011/11/15/documenting-architecture-decisions | ADR has Title, Context, Decision, Status, Consequences; a reversed record is kept and marked | confirms | 2026-12-24 | blog | 0 | high |
| https://developers.google.com/style/timeless-documentation | document the current version, avoid time-bound wording | confirms | 2026-12-24 | official-doc | 0 | high |
| https://man7.org/linux/man-pages/man1/bash.1.html | exemptions belong to -e (and the ERR trap) only; -u exits; pipefail returns the last (rightmost) non-zero status; EXIT trap runs on exit from the shell | contradicts | 2026-12-24 | official-doc | 0 | high |
| https://sipb.mit.edu/doc/safe-shell/ | page unreachable (certificate rejected); a search snippet gives set -euf -o pipefail, that is with -f | contradicts | 2026-12-24 | other | 0 | low |
| https://docs.spring.io/spring-framework/reference/core/null-safety.html | JSpecify with @NullMarked per package, NullAway optional | neutral | 2026-12-24 | official-doc | 0 | high |
| https://docs.spring.io/spring-framework/reference/core/beans/dependencies/factory-collaborators.html | constructor injection; many arguments are a smell | confirms | 2026-12-24 | official-doc | 0 | high |
| https://docs.spring.io/spring-framework/reference/data-access/transaction/declarative/annotations.html | self-invocation starts no transaction; checked exceptions do not roll back by default | confirms | 2026-12-24 | official-doc | 0 | high |
| https://docs.spring.io/spring-framework/reference/web/webmvc/mvc-ann-rest-exceptions.html | ProblemDetail and ErrorResponse render RFC 9457 | neutral | 2026-12-24 | official-doc | 0 | high |
| https://www.rfc-editor.org/rfc/rfc9457.html | standard error body application/problem+json; no implementation details in it | neutral | 2026-12-24 | official-doc | 0 | high |
| https://www.rfc-editor.org/rfc/rfc9110.html | safe and idempotent methods, sections 9.2.1 and 9.2.2 | confirms | 2026-12-24 | official-doc | 0 | high |
| https://top10.owasp.org/2025 | Top 10:2025 list, A03 is Software Supply Chain Failures | confirms | 2026-12-24 | official-doc | 0 | high |
| https://asvs.owasp.org/ | ASVS 5.0.0, 30 May 2025 | confirms | 2026-12-24 | official-doc | 0 | high |
| https://cheatsheetseries.owasp.org/cheatsheets/Password_Storage_Cheat_Sheet.html | Argon2id preferred, bcrypt for legacy, 72 byte limit | neutral | 2026-12-24 | official-doc | 0 | high |
| https://vaadin.com/docs/latest/flow/security/protections/vulnerabilities | bind query parameters, sanitize HTML before innerHTML, pass executeJs data as parameters | confirms | 2026-12-24 | official-doc | 0 | high |
| https://vaadin.com/docs/latest/flow/security/protections/content-security-policy | contentSecurityPolicy parameter with warn and strict (nonce) | neutral | 2026-12-24 | official-doc | 0 | high |
| https://docs.oracle.com/en/java/javase/25/core/virtual-threads.html | never pool virtual threads, limit with Semaphore, no costly thread-locals; a connection pool already limits | confirms | 2026-12-24 | official-doc | 0 | high |
| https://docs.oracle.com/javase/specs/jls/se25/html/jls-14.html | a switch over a sealed type is exhaustive without default | neutral | 2026-12-24 | official-doc | 0 | high |
| https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/util/Optional.html | Optional is primarily a method return type | confirms | 2026-12-24 | official-doc | 0 | high |
| https://abseil.io/resources/swe-book/html/ch12.html | no logic in tests, behaviors not methods, state not interactions, DAMP | confirms | 2026-12-24 | other | 0 | high |
| https://playwright.dev/docs/accessibility-testing | automated checks find only some problems, manual testing needed | confirms | 2026-12-24 | official-doc | 0 | high |
| https://playwright.dev/docs/auth | one account per worker when tests change server state; never commit the state file | confirms | 2026-12-24 | official-doc | 0 | high |
| https://playwright.dev/docs/test-use-options | seven trace modes | confirms | 2026-12-24 | official-doc | 0 | high |
| https://www.w3.org/WAI/standards-guidelines/wcag/new-in-22/ | six new A and AA criteria of WCAG 2.2 | confirms | 2026-12-24 | official-doc | 0 | high |
| https://www.postgresql.org/docs/current/ddl-constraints.html | referencing columns get no automatic index | confirms | 2026-12-24 | official-doc | 0 | high |
| https://docs.docker.com/build/building/best-practices/ | digest pin plus automated updates, USER, multi-stage | neutral | 2026-12-24 | official-doc | 0 | high |
| https://dora.dev/guides/dora-metrics/ | five metrics, pipeline duration is not one of them | contradicts | 2026-12-24 | official-doc | 0 | high |
| https://martinfowler.com/articles/continuousIntegration.html | ten-minute build, fix a broken build at once, integrate daily | confirms | 2026-12-24 | blog | 0 | high |
| https://martinfowler.com/bliki/ParallelChange.html | expand, migrate, contract | neutral | 2026-12-24 | blog | 0 | high |
| https://owasp.org/www-project-devsecops-guideline/ | Incubator project, lists 13 pipeline steps | confirms | 2026-12-24 | official-doc | 0 | medium |
| https://slsa.dev/spec/v1.1/ | v1.1 is retired, current is 1.2 | neutral | 2026-12-24 | official-doc | 0 | high |
| https://www.nngroup.com/articles/progressive-disclosure/ | Jakob Nielsen, 2006, primary source of the term | confirms | 2026-12-24 | blog | 0 | high |
| https://www.writethedocs.org/guide/docs-as-code/ | definition of docs as code, includes automated tests | confirms | 2026-12-24 | other | 0 | high |
| https://curl.se/docs/manpage.html | without --fail an HTTP error page is written as the file and curl exits 0 | confirms | 2026-12-24 | official-doc | 0 | high |
| https://docs.npmjs.com/cli/v11/commands/npm-ci | npm ci for automated environments, needs a lockfile | confirms | 2026-12-24 | official-doc | 0 | high |
| https://builder.aws.com/content/3EumjoZascWd1oZiEgL8ORlv3qE/timeouts-retries-and-backoff-with-jitter | timeout on any remote call; calls with side effects are not safe to retry without idempotency | confirms | 2026-12-24 | official-doc | 0 | high |
| https://slsa.dev/spec/v1.2/ | approved version, build track and source track | confirms | 2026-12-24 | official-doc | 0 | high |
| https://docs.spring.io/spring-security/reference/servlet/exploits/headers.html | Content-Security-Policy is not added by default | confirms | 2026-12-24 | official-doc | 0 | high |
| https://man7.org/linux/man-pages/man1/mktemp.1.html | creates a temporary file or directory safely, readable by the owner | confirms | 2026-12-24 | official-doc | 0 | high |
| https://www.shellcheck.net/wiki/SC2155 | local x=$(cmd) hides the status of the command | confirms | 2026-12-24 | official-doc | 0 | high |
| https://www.jamesshore.com/v2/blog/2005/fail-fast-is-online | IEEE Software 21(5), Sept/Oct 2004; read only as a search result | confirms | 2026-12-24 | blog | 0 | medium |

### 16 result (2026-12-24, `deep-researcher` on `opus`; findings not yet verified, nothing changed in code)

#### Plan for people

Purpose: the result for the person who decides: clear, short and easy to follow.

##### Goal

Pull the list of known patterns and say for each one whether it would improve our application, is
already used, or does not fit. Nothing in the code was changed.

##### The problem this solves

The question was "could we use some Java patterns to improve our app". The short answer: most useful
patterns are already there. Only a few places repeat code that a pattern would remove.

68 patterns were checked: 23 classic ones (GoF), 9 rules for dividing responsibilities (GRASP), 19 Java
language features and 17 Spring techniques.

| Verdict | Patterns |
|---|---|
| Already used | 43 |
| Do not apply | 19 |
| Apply, in four proposals | 6 |

The full table, with what was searched and where, is in `plan-machine.md`.

##### The means needed

No new library, setting or service. Each proposal was written and compiled on a copy outside the project;
the project's own tests were not run on them.

##### What the result will look like

| ID | Proposal | Net lines (measured) | Recommendation |
|---|---|---|---|
| 16.1 | The seven records that feed the change history each compare their fields by hand. Each would only list its fields; one shared method compares them. | -128 | Do it first. It replaces findings 9.3 and 1.40 and most of 1.39 |
| 16.2 | 30 write operations of the REST API repeat the same two lines of documentation. One annotation carries both. | -16 | Do it, as the concrete form of finding 9.5 |
| 16.3 | Eight buttons (delete, restore, moderation) repeat the same error handling. One helper does it. | -18 | Optional, together with finding 1.8, which covers two of the eight |
| 16.4 | The account window builds its four tabs in three parallel lists. One list by section is enough. | -10 | Optional, when that file is changed anyway |

For 16.1 the old and the new code gave identical results in 130 682 comparisons.

Seen on the way: when restoring a category or a city fails, the code uses the message meant for a failed
delete. The English text is general, so the user does not notice.

##### Cost

Token figures are estimates, not measurements, and leave out the test runs.

| Proposal | Who executes | Tokens | Effort |
|---|---|---|---|
| 16.1 | `haiku` | 60-100 thousand | 10 main files, 2 test helpers |
| 16.2 | `haiku` | 40-80 thousand | 9 files |
| 16.3 | `sonnet` | 40-70 thousand | 7 files |
| 16.4 | `haiku` | 15-25 thousand | 1 file |

`opus` is not needed. 16.1 and 16.2 need the unit and integration tests; 16.3 and 16.4 also need the full
browser tests.

##### Risks

- **16.1** touches how the change history is shown. The result was compared outside the project; the user
  record has no test of its own, so one is added in the plan.
- **16.2** changes generated API documentation. The library's documentation does not mention this use; it
  was checked by running version 3.2.0. The plan compares the generated document before and after.
- **16.3** loses the record's number in the log message of a failure.
- **16.4** changes how tabs switch when there are unsaved changes, so it must be tried in a browser.

##### Where the project's practice differs from best practice

- **Window code.** Three windows (advertisement, provider profile, category/city) repeat the same
  view/edit steps. A shared base would remove 112 lines, the second largest gain found. An accepted
  decision (the one on the stacked history window) rejects exactly this, so it is not proposed. See decision 1.
- **Choosing by type.** Current Java literature puts such choices in one complete `switch`; our rule keeps
  the behaviour inside each type. Our rule is kept, and 16.1 follows it.
- **Reading database rows.** Spring can fill an object from a row by itself; we write 13 mappers by hand
  so that the mapping is visible. Kept. Cost: more lines (finding 9.7 covers the repeated part).
- **Transactions.** Spring advises annotations when there are many transactions; we use both annotations
  and code. Kept, it is a recorded decision.

##### Decisions waiting for you

1. **The shared window base.** Keep that decision as it is, or reopen it for the measured 112 lines? Reopening
   also means changing one rule and one command file. Keeping it costs nothing now.
2. **16.1 to 16.4.** Which ones become work? My proposal: 16.1 and 16.2.
3. **A rule sentence for 16.2.** `.claude/rules/marketplace-rest-api.md` says every such operation carries
   the security annotation itself. With 16.2 it is carried through the new one, so the sentence would need
   your yes to change. Without that yes 16.2 falls away.
4. **A rule sentence for 16.1.** `.claude/rules/platform-commons.md` describes the package of the shared
   history contract as holding marker interfaces only. The new small record belongs next to that contract:
   accept it there and adjust the sentence, or name another place.

#### Plan for executors

Purpose: the result for the AI that executes it, with the detail each step's executor model needs
(exact content for a weaker model, exact files and behavior for a stronger one).

##### Preconditions

- Step 0 is the only step of the review task. Steps 1 to 4 change code and start only after the owner's
  own yes to each. They do not depend on each other; each is one change.
- Paths are relative to `/app`. Read `.claude/rules.md`, `CLAUDE.md` and the module rules file first.
  Never read or print `.env` files, never commit.
- Net lines were measured by `diff` on a copy of `*/src/main/java` compiled with `javac` against all main
  modules (2026-12-24, commit 570b62e3). No Maven build and no project test was run on a proposal.
- `scripts/build-and-test.sh` has no `--help`: any unknown argument starts a real build and test run.

##### Verdict per pattern

Scope of every search: the 658 files of `*/src/main/java`, all modules. Counts are of files or lines that
match the text, so a name inside a comment or an import counts too.

| Catalogue | Pattern | Verdict | Searched for | Where it is, or why not |
|---|---|---|---|---|
| GoF | Factory Method | already used | static `of(`/`from(` (13 files), `@Bean` (37 files) | `RateLimiter.of`, `KeyHash.of`, `FilterFieldMeta.of` |
| GoF | Abstract Factory | do not apply | families of related products behind one interface; `interface .*Factory`, `ComponentFactory` uses | each factory makes one type; a family interface has no second family |
| GoF | Builder | already used | `@Builder` (34 files), `toBuilder` (16 files) | Lombok builders on DTOs and `Parameters` classes |
| GoF | Prototype | do not apply | `Cloneable`, `clone(`: 0 hits | `toBuilder` and record copies cover it |
| GoF | Singleton | already used | `getInstance()`, `INSTANCE`: 1 file (`CimdDnsResolver`) | Spring beans; no hand-written singleton is needed |
| GoF | Adapter | already used | `implements *Port` (17), `implements *Hook` (11) | `DefaultAuditPort`, `S3StorageService` |
| GoF | Bridge | do not apply | class trees that vary in two directions; the 12 abstract classes read | no such tree |
| GoF | Composite | already used | nested containers in `ui/` | Vaadin component tree; no own tree type is needed |
| GoF | Decorator | already used | `delegate.` and `Delegating` | `RefreshTokenReuseGuard`, `SiteAuthorizationRequestResolver`, `McpBearerTokenResolver` |
| GoF | Facade | already used | services of `marketplace-orchestrator` that call several ports | `AdvertisementSaveService`, `AdvertisementDisplayEnrichmentService` |
| GoF | Flyweight | do not apply | shared immutable objects, caches (`Caffeine`: 3 classes) | caches store answers, not shared parts; no memory problem was measured |
| GoF | Proxy | already used | `@Transactional` (26 files), `@Validated` (6 files) | Spring proxies; no hand-written proxy is needed |
| GoF | Chain of Responsibility | already used | `OncePerRequestFilter` (7 classes) | `RequestCorrelationFilter`, the limit filters of the REST API |
| GoF | Command | already used | `Runnable` (47 files), `Consumer` (18 files) | actions passed as lambdas; no undo queue is needed |
| GoF | Interpreter | do not apply | an own small language; `ui/query` and `query-lib` read | filters are typed objects, there is no language to parse |
| GoF | Iterator | already used | `Iterator<`: 0 own; streams and `for` over collections | the language gives it |
| GoF | Mediator | already used | classes that let others talk without knowing each other | `marketplace-orchestrator` between the domain ports |
| GoF | Memento | already used | `AuditableSnapshot` (7 records), restore flows | a recorded state is stored and restored |
| GoF | Observer | already used | `*Hook`, callbacks, `OverlayNavigationRegistry`; `publishEvent`: 0 | ports and hooks; Spring events are rejected by the platform-commons record that replaces them with ports |
| GoF | State | already used | `OverlaySession` records, `Mode` enums | one private session record per overlay; a shared one is rejected by record, see below |
| GoF | Strategy | already used | `Function` (13 files), `BiFunction`/`BiConsumer` (6), `StorageService`, `CounterPort` | `SqlBoundFilter`, lambdas in the filter metadata |
| GoF | Template Method | apply | the 12 abstract classes; equal token runs | used in `AbstractEntityOverlay`, `AbstractTaxonOverlay`, `QueryBlock`; one new place: 16.1 |
| GoF | Visitor | do not apply | `accept(`, `visit`; `switch` over `ChangeEntry` | sealed types and a `switch` do it with less code |
| GRASP | Information Expert | apply | types whose data is compared or converted elsewhere or repeatedly | 16.1: the snapshot knows its fields, the comparison is written once |
| GRASP | Creator | already used | `@Bean`, `UiComponentFactory`, static `of(` | created where the data is |
| GRASP | Controller | already used | REST controllers and views against orchestrator services | both delegate to the orchestrator |
| GRASP | Low Coupling | already used | module rules in `ArchitectureRulesTest`, 0 starter-to-starter imports by rule | ports and hooks only |
| GRASP | High Cohesion | already used | known large classes from node 9 | 9.8 (17 dependencies in one form handler) is already recorded |
| GRASP | Polymorphism | apply | `instanceof` (18 lines in 15 files), `switch` (39 lines) | 16.1 removes 7 of the 18 `instanceof` lines; the others test framework or plain values |
| GRASP | Pure Fabrication | already used | `*Service`, `*Util`, `*Support` classes | `RateLimiter`, `ToolResults` |
| GRASP | Indirection | already used | `*Port`/`*Hook` in `platform-commons` | `ComponentFactory` between modules |
| GRASP | Protected Variations | already used | the same, plus `StorageService`, `CounterPort` | storage and counter can change behind an interface |
| Java | Records | already used | `record` (113 files, 138 records) | turning the 20 `@Value @Builder` `Parameters` classes into records is against the module rule |
| Java | Sealed types | already used | `sealed`: 1 (`ChangeEntry`) | the other interfaces are open contracts between modules |
| Java | Pattern matching for `instanceof` | already used | `instanceof` (15 files) | binding form is used where a type is tested |
| Java | Record patterns in `switch` | already used | `case Type(...)`: 1 file, 3 lines | `AuditChangeFormatter`; other consumers must not branch on type by rule |
| Java | Switch expressions | already used | `switch` (20 files, 39 lines), `default ->` 4 | exhaustive without `default` in most places |
| Java | Enums with data | already used | `enum` (23 files, 26 enums) | `AttachmentMediaContentType`, `SqlOperator`, `I18nKey` |
| Java | Table by enum (`EnumMap`) | apply | parallel lists, if-chains and switches over one enum | 16.4; the same idea for the main tabs is finding 1.10 |
| Java | Execute Around with a lambda | apply | repeated `try`/`catch` around one action (131 `catch` lines in 68 files) | 16.3; already used in `FeedbackErrorHandlingUtil` |
| Java | `Optional` as a flow | already used | `orElse(null)` (31 files), `isPresent/isEmpty` (81 files) | the style is a rule of the project |
| Java | Text blocks | already used | `"""` (27 files) | SQL and examples |
| Java | Unnamed variables | already used | `_` (60 files, 146 lines) | in lambdas and patterns |
| Java | Sequenced collections | already used | `getFirst`, `getLast`, `reversed` (3 files) | 6 lines still use an index; replacing them removes no line |
| Java | Stream gatherers | do not apply | `gather(`, `mapMulti`, windowing loops: 0 | no windowed or batched stream was found |
| Java | Virtual threads | already used | `application.yml:22` | switched on for the application |
| Java | Structured concurrency | do not apply | `ExecutorService`, `CompletableFuture`, `new Thread`: 1 class in the application | still a preview in Java 25; no parallel fan-out to replace |
| Java | Scoped values | do not apply | `ThreadLocal`, `ScopedValue`: 0 | nothing to replace |
| Java | Module imports | do not apply | `import module`: 0; 1 120 `import java.` lines | hides which types a class uses, against explicit over implicit |
| Java | Flexible constructor bodies | do not apply | `super(`, `this(` (46 lines) | no constructor was found that works around the old order; hits were listed, not all read in full |
| Java | try-with-resources | already used | `try (` (8 files) | used for streams and clients |
| Spring | Transactions in code and by annotation | already used | `TransactionTemplate` (9 files), `@Transactional` (26 files) | the record on the transaction orchestrator prefers the template for several steps |
| Spring | Application events | do not apply | `publishEvent`: 0, `@EventListener`: 1 | rejected by the platform-commons record "SPI ports replace ApplicationEvents" |
| Spring | Typed settings | already used | `@ConfigurationProperties` (15) | records; 11 lines of `@Value("` in 5 files remain |
| Spring | Composed annotations | apply | repeated annotation pairs on REST methods; own `@interface` | 16.2; already used in `ConditionalOnAuthorizationServer`, `ConditionalOnSignInPages`, `PublicOperation` |
| Spring | Optional beans by a typed factory | already used | `ComponentFactory` (86 files), `ObjectProvider` (19 files) | the platform-commons record on `ComponentFactory` |
| Spring | Conditional auto-configuration | already used | `@AutoConfiguration` (14), `@ConditionalOn*` (27 files) | every starter |
| Spring | One place for REST errors | already used | `@RestControllerAdvice`: 1 with 21 handlers | `ApiExceptionHandler` |
| Spring | `ProblemDetail` | do not apply | `ProblemDetail`: 0 | own `ErrorResponse`; the difference is recorded in node 15 |
| Spring | Row mapping by class | do not apply | `RowMapper` (13 files), `DataClassRowMapper`/`SimplePropertyRowMapper`: 0, `.query(X.class)` (13 files, mostly single values) | hides the mapping, against explicit over implicit; the repeated part is 9.7 |
| Spring | Cache annotations | do not apply | `@Cacheable`: 0; caches in code: `PublicContentCache`, `CimdRegisteredClientRepository`, `InMemoryCounter` | three caches with own expiry or size rules; an annotation saves no line |
| Spring | Scheduling | already used | `SchedulingConfigurer` (7), `@Scheduled`: 0 | the repeated registration is 1.61 |
| Spring | Retry and concurrency limit annotations | do not apply | `@Retryable`, `RetryTemplate`, `@ConcurrencyLimit`, retry loops: 0 | no hand-written retry to replace |
| Spring | Declarative HTTP client | do not apply | `@HttpExchange`: 0, `RestClient`: 1 file | one general call in the MCP module; there is no list of client methods |
| Spring | Aspects | do not apply | `@Aspect`, `MethodInterceptor`: 0 | against explicit over implicit |
| Spring | Asynchronous methods | do not apply | `@Async`: 0 | no fire-and-forget work was found |
| Spring | Servlet filters | already used | `OncePerRequestFilter` (7) | limits, correlation, session checks |
| Spring | Work after a transaction | already used | `TransactionSynchronization` (3 files) | `PublicContentCacheInvalidator`, `StorageOrphanWarning` |

##### Entries with the verdict "apply"

###### 16.1 One shared comparison for the seven audit snapshots (Template Method, Information Expert, Polymorphism)

- **Where:** `platform-commons/src/main/java/org/ost/platform/audit/api/AuditableSnapshot.java` and the seven `*SnapshotDto` records.
- **Now:** each record writes its own `diff` and `allFields`, so every field is listed twice; each begins with
  `previous instanceof X p ? p : null` (7 places, for example `AdvertisementSnapshotDto.java:53`); the id-to-text helpers exist twice.
- **Proposed:** a record lists its fields once in `auditedFields()`; `diff` and `allFields` become default methods of the interface.
- **Estimate:** measured +89 -217 = -128 lines over 10 files. Replaces 9.3 and 1.40, takes most of 1.39.
- **Source:** https://en.wikipedia.org/wiki/GRASP_(object-oriented_design) ; https://refactoring.guru/design-patterns/template-method
- **Risks and tests:** a changed text in the change history. 361 snapshots, 130 682 comparisons, `allFields` and JSON
  gave the same checksum before and after. Existing tests: six `*SnapshotDtoTest`, `AuditableSnapshotSubtypesTest`,
  `AuditLogRepositoryTest`, `AuditChangeFormatterTest`. `UserSnapshotDto` has no own test. Fits
  `.claude/rules/java-no-type-branching.md` and the pure-derivation exception of `.claude/rules/platform-commons.md`;
  line 65 of the latter calls the `api` package a place for marker interfaces, which needs decision 4 of `plan-human.md`.
- **Recommendation (proposal):** do it first.

###### 16.2 One annotation for a signed-in write (composed annotation)

- **Where:** the eight controllers of `marketplace-rest-api/src/main/java/org/ost/restapi/api/` that contain `"Write limit reached"`.
- **Now:** 30 of 71 operations repeat `@ApiResponse(responseCode = "429", description = "Write limit reached")` and
  `@SecurityRequirement(name = "bearerKey")`.
- **Proposed:** `@SignedInWrite` carries both.
- **Estimate:** measured +47 -63 = -16 lines; 60 repeated lines become 30. Concrete form of 9.5. An annotation with only
  the 429 answer would remove no line, so the security part is what makes it worth doing.
- **Source:** https://docs.spring.io/spring-framework/reference/core/beans/classpath-scanning.html
- **Risks and tests:** the generated specification could lose an entry. springdoc documents nothing on this
  (https://springdoc.org/faq.html); its own classes of version 3.2.0, called directly, returned both parts, also next to other
  `@ApiResponse` lines. The whole generated document was not compared. `.claude/rules/marketplace-rest-api.md:104` says every
  authenticated endpoint carries `@SecurityRequirement`: decision 3 of `plan-human.md`. Tests: `playwright/e2e/09-rest-api-swagger.spec.js`.
- **Recommendation (proposal):** do it after decision 3.

###### 16.3 One helper for the failure of a clicked action (Execute Around)

- **Where:** in `marketplace-app/src/main/java/org/ost/marketplace/ui/views/`: `AdvertisementCardView.java:267`, `UserView.java:190`,
  `ProviderProfileViewModeHandler.java:224`, `ProviderProfileDeleteUtil.java:30`, `AbstractTaxonManagementView.java:258` and `:274`,
  `ModerationView.java:255` and `:270`.
- **Now:** eight times `try`, action, success message, `catch`, log, failure message; three also catch `AccessDeniedException`.
- **Proposed:** `UserActionUtil.run(notificationService, failureKey, action)`.
- **Estimate:** measured +65 -83 = -18 lines with the helper; eight copies become one. Two of the eight are finding 1.8, do not count them twice.
- **Source:** the repeated shape is the one of https://refactoring.guru/design-patterns/template-method , with a lambda instead of a
  subclass; `FeedbackErrorHandlingUtil` already does it for feedback.
- **Risks and tests:** the log line loses the id of the record; five places start to log a refused access as a warning.
  Tests: `UserViewTest`, `ModerationViewTest`, `ProviderProfileViewModeHandlerTest`, and the delete and restore flows in Playwright.
- **Recommendation (proposal):** optional, together with 1.8.

###### 16.4 Account tabs from one table (EnumMap)

- **Where:** `marketplace-app/src/main/java/org/ost/marketplace/ui/views/main/header/account/AccountOverlay.java:248`.
- **Now:** four tab variables, a `switch` from section to tab and an if-chain from tab to section.
- **Proposed:** one `EnumMap<Section, Tab>` and the existing `sectionLabelKey`.
- **Estimate:** measured +18 -28 = -10 lines; three parallel lists become one. Same idea as 1.10.
- **Source:** no external source; the reason is the project's DRY entry in `docs/best-practices.md`.
- **Risks and tests:** tab change with unsaved changes; only Playwright covers it.
- **Recommendation (proposal):** optional, when the file is changed anyway.

##### Looked at and not proposed

| Candidate | Measured | Reason |
|---|---|---|
| Shared view/edit base for the advertisement, provider and taxon overlays | -112 lines, compiled | The record "Activity/restore moved from an Activity tab to a stacked nested overlay" (`marketplace-app/DECISIONS.md:3444-3445`) rejects a generic `OverlaySession`/`Mode`; `.claude/rules/marketplace-app.md:75` asks for a private record. Decision 1 of `plan-human.md` |
| Guard helper in `ToolResults` | -3 lines, compiled | One more nesting level for no real gain |
| Null Object behind `ComponentFactory` | 88 `findIfAvailable` calls | Only the form of the call changes; the typed factory is a recorded decision |
| One translation of a stale write | 7 repositories, not compiled | `platform-commons` may not hold storage logic, `query-lib` has a frozen scope |
| One pass decoder factory for REST and MCP | 275 equal tokens | The MCP module has no project dependencies by record |
| `EntityRef` instead of type plus id | 148 signatures | Wide change, no line gain |

##### Steps

###### Step 0. Record the findings

- **Depends on:** nothing. **Executor:** main thread, no agent (it owns the task file).
- **File:** `backlog/tasks/improvement-284-full-project-review-and-documentation-audit.md`.
- **Input:** this plan, `plan-human.md`, `notes.md`, `sources.md`.
- **Change:** as the section "Nodes 15 and 16" describes: a `### 16 result`, the entries 16.1 to 16.4 with state `to consider`,
  the four decisions, and 16.5 (low): `AbstractTaxonManagementView.java:282` reports a failed restore with the key of a failed delete.
  Note at 9.3, 1.39 and 1.40 that 16.1 covers them, at 9.5 that 16.2 does, at 1.8 that 16.3 overlaps.
- **Verification:** re-read each named line before recording it.
- **Sources:** `sources.md`.

###### Step 1. 16.1, shared comparison

- **Depends on:** the owner's yes and decision 4. **Executor:** `haiku`.
- **Files:** the ones below, all in one step.
- **Input:** the current files.

**1a.** Create `platform-commons/src/main/java/org/ost/platform/audit/api/AuditedField.java`:

```java
package org.ost.platform.audit.api;

import lombok.NonNull;

import java.util.List;
import java.util.stream.Collectors;

/** One audited field of a snapshot: its key, its text and the text shown for a snapshot that does not exist. */
public record AuditedField(@NonNull String key, String text, String absentText) {

    public static AuditedField of(@NonNull String key, String value) { return new AuditedField(key, value, null); }

    public static AuditedField of(@NonNull String key, int value) { return new AuditedField(key, String.valueOf(value), null); }

    public static AuditedField of(@NonNull String key, Enum<?> value) { return new AuditedField(key, value == null ? "" : value.name(), ""); }

    public static AuditedField ofId(@NonNull String key, Long id) { return new AuditedField(key, id == null ? "" : id.toString(), ""); }

    public static AuditedField ofIds(@NonNull String key, @NonNull List<Long> ids) {
        return new AuditedField(key, ids.stream().map(String::valueOf).collect(Collectors.joining(", ")), "");
    }
}
```

**1b.** In `AuditableSnapshot.java` of the same folder replace all `java.util` imports by:

```java
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
```

and the whole interface body, from `public interface AuditableSnapshot {` to the end of the file, by:

```java
public interface AuditableSnapshot {
    EntityType entityType();
    Optional<String> displayName();
    /** The audited fields in the order they are shown. */
    List<AuditedField> auditedFields();
    int schemaVersion();

    default List<ChangeEntry.FieldChange> allFields() {
        return auditedFields().stream().map(f -> new ChangeEntry.FieldChange(f.key(), null, f.text())).toList();
    }

    /** The fields whose text differs from {@code previous}; an absent snapshot, or one of another entity type, compares as empty. */
    default List<ChangeEntry> diff(AuditableSnapshot previous) {
        Map<String, AuditedField> before = previous == null || previous.entityType() != entityType() ? Map.of()
                : previous.auditedFields().stream().collect(Collectors.toMap(AuditedField::key, Function.identity()));
        List<ChangeEntry> changes = new ArrayList<>();
        for (AuditedField field : auditedFields()) {
            AuditedField old = before.get(field.key());
            String from = old != null ? old.text() : field.absentText();
            if (!Objects.equals(from, field.text())) changes.add(new ChangeEntry.FieldChange(field.key(), from, field.text()));
        }
        return changes;
    }

    /** Returns every field from {@link #allFields()}, not only the ones present in {@code changes} — unchanged fields pass through unmarked. */
    default List<ChangeEntry> expandWithChanges(List<ChangeEntry> changes) {
        return allFields().stream()
                .<ChangeEntry>map(f -> changes.stream().filter(c -> c.touchesField(f.field())).findFirst().orElse(f))
                .toList();
    }
}
```

**1c.** In `platform-commons/src/main/java/org/ost/platform/`, seven records:

`advertisement/dto/AdvertisementSnapshotDto.java`: delete `diff(...)`, `allFields()` and the private methods `idsToString` and `idToString`; add `import org.ost.platform.audit.api.AuditedField;`; delete these imports:

```java
import org.ost.platform.core.model.ChangeEntry;
import java.util.ArrayList;
import java.util.Objects;
import java.util.stream.Collectors;
import static org.ost.platform.audit.api.AuditableSnapshot.diffField;
import static org.ost.platform.audit.api.AuditableSnapshot.enumName;
import static org.ost.platform.audit.api.AuditableSnapshot.field;
import static org.ost.platform.core.model.ChangeEntry.FieldChange;
```

put in place of the two methods:

```java
    @Override
    public List<AuditedField> auditedFields() {
        return List.of(
                AuditedField.of(Fields.title, title()),
                AuditedField.of(Fields.description, description()),
                AuditedField.of(Fields.adKind, adKind()),
                AuditedField.ofIds(Fields.categoryIds, categoryIds()),
                AuditedField.ofId(Fields.cityTaxonId, cityTaxonId()));
    }
```

`providerprofile/dto/ProviderProfileSnapshotDto.java`: delete `diff(...)`, `allFields()` and the private methods `idsToString` and `idToString`; add `import org.ost.platform.audit.api.AuditedField;`; delete these imports:

```java
import org.ost.platform.core.model.ChangeEntry;
import java.util.ArrayList;
import java.util.Objects;
import java.util.stream.Collectors;
import static org.ost.platform.audit.api.AuditableSnapshot.diffField;
import static org.ost.platform.audit.api.AuditableSnapshot.enumName;
import static org.ost.platform.audit.api.AuditableSnapshot.field;
import static org.ost.platform.core.model.ChangeEntry.FieldChange;
```

put in place of the two methods:

```java
    @Override
    public List<AuditedField> auditedFields() {
        return List.of(
                AuditedField.of(Fields.kind, kind()),
                AuditedField.of(Fields.about, about()),
                AuditedField.ofIds(Fields.categoryIds, categoryIds()),
                AuditedField.ofId(Fields.cityTaxonId, cityTaxonId()),
                AuditedField.of(Fields.phone, phone()),
                AuditedField.of(Fields.telegram, telegram()),
                AuditedField.of(Fields.viber, viber()));
    }
```

`feedback/dto/FeedbackSnapshotDto.java`: delete `diff(...)`, `allFields()`; add `import org.ost.platform.audit.api.AuditedField;`; delete these imports:

```java
import org.ost.platform.core.model.ChangeEntry;
import java.util.ArrayList;
import static org.ost.platform.audit.api.AuditableSnapshot.diffField;
import static org.ost.platform.audit.api.AuditableSnapshot.enumName;
import static org.ost.platform.audit.api.AuditableSnapshot.field;
import static org.ost.platform.core.model.ChangeEntry.FieldChange;
```

put in place of the two methods:

```java
    @Override
    public List<AuditedField> auditedFields() {
        return List.of(
                AuditedField.of(Fields.moderationStatus, moderationStatus()),
                AuditedField.of(Fields.moderationReason, moderationReason()));
    }
```

`feedback/dto/FeedbackCommentSnapshotDto.java`: delete `diff(...)`, `allFields()`; add `import org.ost.platform.audit.api.AuditedField;`; delete these imports:

```java
import org.ost.platform.core.model.ChangeEntry;
import java.util.ArrayList;
import static org.ost.platform.audit.api.AuditableSnapshot.diffField;
import static org.ost.platform.audit.api.AuditableSnapshot.enumName;
import static org.ost.platform.audit.api.AuditableSnapshot.field;
import static org.ost.platform.core.model.ChangeEntry.FieldChange;
```

put in place of the two methods:

```java
    @Override
    public List<AuditedField> auditedFields() {
        return List.of(
                AuditedField.of(Fields.moderationStatus, moderationStatus()),
                AuditedField.of(Fields.moderationReason, moderationReason()));
    }
```

`taxon/dto/TaxonSnapshotDto.java`: delete `diff(...)`, `allFields()`; add `import org.ost.platform.audit.api.AuditedField;`; delete these imports:

```java
import org.ost.platform.core.model.ChangeEntry;
import java.util.ArrayList;
import static org.ost.platform.audit.api.AuditableSnapshot.diffField;
import static org.ost.platform.audit.api.AuditableSnapshot.field;
import static org.ost.platform.core.model.ChangeEntry.FieldChange;
```

put in place of the two methods:

```java
    @Override
    public List<AuditedField> auditedFields() {
        return List.of(
                AuditedField.of(Fields.nameEn, nameEn()),
                AuditedField.of(Fields.descriptionEn, descriptionEn()),
                AuditedField.of(Fields.nameUk, nameUk()),
                AuditedField.of(Fields.descriptionUk, descriptionUk()));
    }
```

`user/dto/SettingsSnapshotDto.java`: delete `diff(...)`, `allFields()`; add `import org.ost.platform.audit.api.AuditedField;`; delete these imports:

```java
import org.ost.platform.core.model.ChangeEntry;
import java.util.ArrayList;
import static org.ost.platform.audit.api.AuditableSnapshot.diffField;
import static org.ost.platform.audit.api.AuditableSnapshot.field;
import static org.ost.platform.core.model.ChangeEntry.FieldChange;
```

put in place of the two methods:

```java
    @Override
    public List<AuditedField> auditedFields() {
        return List.of(
                AuditedField.of(Fields.adsPageSize, adsPageSize()),
                AuditedField.of(Fields.usersPageSize, usersPageSize()),
                AuditedField.of(Fields.timelinePageSize, timelinePageSize()),
                AuditedField.of(Fields.providerProfilesPageSize, providerProfilesPageSize()),
                AuditedField.of(Fields.feedbackPageSize, feedbackPageSize()),
                AuditedField.of(Fields.moderationPageSize, moderationPageSize()),
                AuditedField.of(Fields.taxonPageSize, taxonPageSize()));
    }
```

`user/dto/UserSnapshotDto.java`: delete `diff(...)`, `allFields()`; add `import org.ost.platform.audit.api.AuditedField;`; delete these imports:

```java
import org.ost.platform.core.model.ChangeEntry;
import java.util.ArrayList;
import static org.ost.platform.audit.api.AuditableSnapshot.diffField;
import static org.ost.platform.audit.api.AuditableSnapshot.field;
import static org.ost.platform.core.model.ChangeEntry.FieldChange;
```

put in place of the two methods:

```java
    @Override
    public List<AuditedField> auditedFields() {
        return List.of(
                AuditedField.of(Fields.name, name()),
                AuditedField.of(Fields.email, email()),
                AuditedField.of(Fields.role, role()));
    }
```

**1d.** `marketplace-orchestrator/src/main/java/org/ost/orchestrator/services/AdvertisementAuditEnrichService.java`: delete
`import static org.ost.platform.audit.api.AuditableSnapshot.field;` and replace `labelFor(field(prev, AdvertisementSnapshotDto::adKind))`
by `labelFor(prev == null ? null : prev.adKind())`.

**1e.** `marketplace-app/src/test/java/org/ost/marketplace/fixture/RegisteredSnapshotFixture.java` and `UnregisteredSnapshotFixture.java`:
delete the overrides of `diff` and `allFields` and the import of `ChangeEntry`; add
`import org.ost.platform.audit.api.AuditedField;` and

```java
    @Override
    public List<AuditedField> auditedFields() { return List.of(); }
```

- **Verification:** `git grep -nE "diffField|enumName|previous instanceof" -- 'platform-commons/src/main/*.java'` finds nothing;
  `bash scripts/build-and-test.sh --unit --integration --sandbox` is green with no snapshot test changed.
- **Sources:** as in 16.1.

###### Step 1f. A test for the user snapshot

- **Depends on:** step 1. **Executor:** `sonnet`.
- **File:** new `integration-tests/src/test/java/org/ost/integrationtests/level1/user/UserSnapshotDtoTest.java`.
- **Input:** `SettingsSnapshotDtoTest.java` in the same folder, as the shape to follow.
- **Change:** cover no previous snapshot, no change, one changed field, a previous snapshot of another type (compares as
  empty), and `allFields()` in the order name, email, role.
- **Verification:** the same command as step 1.
- **Sources:** none.

###### Step 1g. Records and rule sentence

- **Depends on:** step 1 and decision 4. **Executor:** main thread.
- **Change:** through `/record-decision`, the sentence at `marketplace-app/DECISIONS.md:3286-3287` that names the removed `field()`/`diffField()`;
  after the owner's yes, the `*.api` line of `.claude/rules/platform-commons.md:65`.
- **Verification:** `git grep -n diffField -- '*.md'` finds only History lines and backlog files.

###### Step 2. 16.2, composed annotation

- **Depends on:** the owner's yes and decision 3. **Executor:** `haiku`.
- **Input:** before the change, save the answer of `GET /v3/api-docs` of the running application.
- **Files and exact change:**
  1. Create `marketplace-rest-api/src/main/java/org/ost/restapi/api/SignedInWrite.java`:

```java
package org.ost.restapi.api;

import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Documents a write that needs a key or a pass and counts toward the write limit of the account. */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@ApiResponse(responseCode = "429", description = "Write limit reached")
@SecurityRequirement(name = "bearerKey")
@interface SignedInWrite {
}
```

  2. In `AdvertisementApiController` (3), `AdvertisementMediaApiController` (3), `ApiKeyController` (1), `FeedbackApiController` (5),
     `ModerationApiController` (4), `ProviderProfileApiController` (3), `TaxonApiController` (5) and `UserApiController` (6): on every method that has
     `@ApiResponse(responseCode = "429", description = "Write limit reached")` delete that line and replace
     `@SecurityRequirement(name = "bearerKey")` on the same method by `@SignedInWrite`. The number is the count of methods; 30 in all.
     Leave the four operations with another 429 text unchanged.
  3. Delete unused imports: `ApiResponse` and `SecurityRequirement` in `AdvertisementMediaApiController`, `ApiResponse` in `ModerationApiController`.
- **Verification:** `git grep -c '"Write limit reached"' -- marketplace-rest-api/src/main` shows one file; the new answer of
  `GET /v3/api-docs` equals the saved one after sorting keys; the test command of step 1; the Playwright spec 09.
- **Then, main thread:** the sentence at `.claude/rules/marketplace-rest-api.md:104`, only with the owner's yes.
- **Sources:** as in 16.2.

###### Step 3. 16.3, failure helper

- **Depends on:** the owner's yes; do it with finding 1.8 if that is approved. **Executor:** `sonnet`.
- **Files:** new `marketplace-app/src/main/java/org/ost/marketplace/ui/views/utils/UserActionUtil.java`; the six classes of 16.3.
- **Input:** `FeedbackErrorHandlingUtil` as the model of such a helper.
- **Change:** a static `run(NotificationService, I18nKey, Runnable)`, all three `@NonNull`: runs the action; `AccessDeniedException` is
  logged as a warning and shown with `accessDenied()`; any other exception is logged as an error with the key and shown with
  `failure(key, e)`. Use it in the eight places, keep the message keys, the order of the calls and the early `return` in `UserView`.
  Do not touch `refresh()` methods, their form is fixed by rule. Remove `@Slf4j` where no log call is left
  (`AdvertisementCardView`, `ProviderProfileViewModeHandler`, `ProviderProfileDeleteUtil`).
- **Verification:** the test command of step 1, a unit test of the helper for the three outcomes, then the full Playwright run.
- **Sources:** as in 16.3.

###### Step 4. 16.4, account tabs

- **Depends on:** the owner's yes. **Executor:** `haiku`.
- **File:** `marketplace-app/src/main/java/org/ost/marketplace/ui/views/main/header/account/AccountOverlay.java`.
- **Input:** the current file.
- **Exact change:** this patch (`git apply --check` passed on commit 570b62e3):

```diff
--- a/marketplace-app/src/main/java/org/ost/marketplace/ui/views/main/header/account/AccountOverlay.java
+++ b/marketplace-app/src/main/java/org/ost/marketplace/ui/views/main/header/account/AccountOverlay.java
@@ -20,8 +20,9 @@
 import org.ost.marketplace.ui.views.main.header.settings.SettingsFormModeHandler;
 import org.ost.platform.user.dto.UserDto;
 
-import java.util.ArrayList;
+import java.util.EnumMap;
 import java.util.List;
+import java.util.Map;
 import java.util.function.Consumer;
 
 import static org.ost.marketplace.services.i18n.I18nKey.*;
@@ -246,36 +247,21 @@
 
     /** Rebuilds the section Tabs on every switchTo(); selecting another tab with unsaved changes asks first. */
     private Tabs buildTabs() {
-        Tab nameTab = new Tab(i18n().get(ACCOUNT_OVERLAY_TAB_NAME));
-        Tab settingsTab = new Tab(i18n().get(ACCOUNT_OVERLAY_TAB_SETTINGS));
-        List<Tab> tabList = new ArrayList<>(List.of(nameTab, settingsTab));
-        Tab providerProfileTab = providerProfileSaveService.isAvailable()
-                ? new Tab(i18n().get(ACCOUNT_OVERLAY_TAB_PROVIDER_PROFILE)) : null;
-        Tab apiKeysTab = showApiKeysTab() ? new Tab(i18n().get(ACCOUNT_OVERLAY_TAB_API_KEYS)) : null;
-        if (providerProfileTab != null) tabList.add(providerProfileTab);
-        if (apiKeysTab != null) tabList.add(apiKeysTab);
+        Map<Section, Tab> tabBySection = new EnumMap<>(Section.class);
+        for (Section section : Section.values()) {
+            if (isShown(section)) tabBySection.put(section, new Tab(i18n().get(sectionLabelKey(section))));
+        }
 
-        Tabs tabs = new Tabs(tabList.toArray(new Tab[0]));
+        Tabs tabs = new Tabs(tabBySection.values().toArray(new Tab[0]));
         tabs.addClassName("account-overlay-tabs");
-        tabs.setSelectedTab(switch (session.section()) {
-            case NAME -> nameTab;
-            case SETTINGS -> settingsTab;
-            case PROVIDER_PROFILE -> providerProfileTab;
-            case API_KEYS -> apiKeysTab;
-        });
-
-        tabs.addSelectedChangeListener(e -> {
-            Section newSection;
-            if (e.getSelectedTab() == nameTab) newSection = Section.NAME;
-            else if (e.getSelectedTab() == settingsTab) newSection = Section.SETTINGS;
-            else if (e.getSelectedTab() == providerProfileTab) newSection = Section.PROVIDER_PROFILE;
-            else if (e.getSelectedTab() == apiKeysTab) newSection = Section.API_KEYS;
-            else return;
-            if (newSection == session.section()) return;
+        tabs.setSelectedTab(tabBySection.get(session.section()));
+
+        tabs.addSelectedChangeListener(e -> tabBySection.forEach((newSection, tab) -> {
+            if (tab != e.getSelectedTab() || newSection == session.section()) return;
             // The revert fires this listener again and ends at the equal-section check above.
             if (hasUnsavedChanges()) tabs.setSelectedTab(e.getPreviousTab());
             getSupport().handleCancel(hasUnsavedChanges(), () -> openSection(newSection));
-        });
+        }));
         return tabs;
     }
 
@@ -285,7 +271,11 @@
         switchTo();
     }
 
-    private boolean showApiKeysTab() {
-        return apiKeyManagementService.isAvailable() && session.targetUserId().equals(access.getCurrentUserId());
+    private boolean isShown(Section section) {
+        return switch (section) {
+            case NAME, SETTINGS -> true;
+            case PROVIDER_PROFILE -> providerProfileSaveService.isAvailable();
+            case API_KEYS -> apiKeyManagementService.isAvailable() && session.targetUserId().equals(access.getCurrentUserId());
+        };
     }
 }
```

- **Verification:** the test command of step 1, then the full Playwright run; by hand or in a spec: change a field in Name, click
  Settings, choose to stay (the Name tab stays selected), click again and leave (Settings opens).
- **Sources:** none external.

##### Verification of the whole

- After step 0: every pattern row has a verdict and a search, every 16.x row has a state, no file outside the task file changed.
- After any of steps 1 to 4: `bash scripts/build-and-test.sh --unit --integration --sandbox` green; for steps 3 and 4 also the full
  Playwright scenario; `git diff --stat` close to the measured line counts.

##### Not checked, with the reason

- Test code, SQL changelogs, page scripts and styles: the brief names `src/main`; there only the Java files were searched.
- Catalogues outside the brief: enterprise application patterns, concurrency patterns, microservice patterns.
- Behaviour of 16.2 to 16.4 at run time: they were compiled only; the project may not be changed in this task.
- The project's tests on 16.1: same reason; its result was compared by a separate program.
- `EntityExistenceService` (six similar branches) and `AuditActivityRowRenderer`/`AuditTimelineRowRenderer` (similar markup): seen, not measured.
- Patterns without a searchable word (Bridge, Mediator, the GRASP rules): judged by reading the abstract classes, the
  interfaces and the hits of the repeated-code search, not every class.
- `openjdk.org` answered 403, one GRASP lecture had a broken certificate, the `dev.java` pages were missing or empty: Oracle's Java 25 page and
  Wikipedia were used instead.

#### Notes

Purpose: findings, the comparison of variants and the differences from the project's own practice.

##### Findings

- Method: grep counts over the 658 files of */src/main/java, a search for equal runs of 45 and more normalised tokens over the same files, reading of the hits, then a scratch copy of each candidate compiled with javac against all main modules; no Maven build or project test was run on a candidate
- Snapshot diff (16.1): 7 records repeat 'previous instanceof X p ? p : null' and list each field twice; prototype +89 -217 = -128 lines over 10 files; 361 snapshots, 130682 diff calls, allFields and JSON give the same SHA-256 before and after
- Correction of an earlier progress line: minus 149 left out the new file AuditedField; minus 128 is the number with it
- Composed annotation (16.2): 30 of 71 operations carry both the 429 'Write limit reached' response and the bearerKey requirement, none carries only the first; +47 -63 = -16 lines; springdoc 3.2.0 read both through the composed annotation when its own GenericResponseService and SecurityService were called on it
- Execute Around for click actions (16.3): 8 places in 6 classes, +65 -83 = -18 lines with the new helper; two of the places are finding 1.8
- Account tabs as an EnumMap (16.4): +18 -28 = -10 lines in one file
- By-product: a failed restore of a category or city uses the key of a failed delete (AbstractTaxonManagementView.java:282); the English text is general, so the user sees nothing wrong
- By-product: with 16.1 the sentence of marketplace-app ADR-066 (DECISIONS.md:3286-3287) that names field()/diffField() becomes outdated

##### Variants and comparison

- Shared view/edit base for three overlays: +145 -257 = -112 lines, compiled; not proposed, because marketplace-app ADR-067 (DECISIONS.md:3444-3445) records a generic OverlaySession/Mode type as considered and rejected, and marketplace-app.md:75 asks for a private record per overlay
- MCP result helper (ToolResults, 6 guards): +46 -49 = -3 lines and one more nesting level, rejected
- Row mapping by class for 13 mappers: hides the mapping behind reflection, against 'Explicit over implicit' in CLAUDE.md; the measured duplication there is finding 9.7
- Null Object behind ComponentFactory (88 findIfAvailable calls): only the call form changes, platform-commons ADR-006 decides the typed beans; rejected
- Shared stale-write translation (7 repositories), one pass decoder factory for REST and MCP, EntityRef in place of type plus id (148 signatures): no legal home, marketplace-app ADR-092, and no line gain; rejected
- Stop rule: the last sources (Spring data access, transactions, resilience, the Java 25 feature list) changed no verdict

##### Differences from the project

- EARLY CONFLICT: the literature on data-oriented Java puts the choice into an exhaustive switch over sealed types in the consumer; java-no-type-branching.md keeps behaviour in the variants. Same conflict as in topic best-practices-review
- EARLY CONFLICT: the shared overlay base would remove the largest repeated lifecycle left in the UI, an accepted record rejects it
- Spring documentation maps rows to a class or record by itself; the project writes each mapper by hand
- Spring documentation recommends declarative transactions for many operations; the project uses both, TransactionTemplate by marketplace-app ADR-023

#### Sources

Purpose: every source the planner used, written with add-source.sh.
Level: 0 is a direct source, 1 and 2 are reached by following references when sources conflict.

| link | taken | confirms or contradicts | date | type | level | confidence |
|---|---|---|---|---|---|---|
| https://en.wikipedia.org/wiki/Design_Patterns | the 23 patterns of the GoF book by group, Interpreter included | neutral | 2026-12-24 | other | 0 | high |
| https://refactoring.guru/design-patterns/catalog | the GoF catalogue with intents, 22 entries, Interpreter missing | neutral | 2026-12-24 | other | 0 | high |
| https://refactoring.guru/design-patterns/template-method | applies when several classes hold almost identical algorithms; harder to maintain the more steps it has | confirms | 2026-12-24 | other | 0 | high |
| https://en.wikipedia.org/wiki/GRASP_(object-oriented_design) | the nine GRASP patterns; Polymorphism assigns type-dependent behaviour to the types instead of branching on type; Information Expert puts the duty where the data is | confirms | 2026-12-24 | other | 0 | high |
| https://www.oreilly.com/library/view/applying-uml-and/0130925691/0130925691_ch16lev1sec5.html | Larman's GRASP list, seen as a search extract only | neutral | 2026-12-24 | other | 0 | low |
| https://docs.oracle.com/en/java/javase/25/language/java-language-changes-release.html | which language features are permanent up to Java 25 and which are still preview | neutral | 2026-12-24 | official-doc | 0 | high |
| https://www.infoq.com/news/2025/09/java25-released | scoped values are final in Java 25, structured concurrency is still a preview (search extract) | neutral | 2026-12-24 | blog | 0 | medium |
| https://www.infoq.com/articles/data-oriented-programming-java/ | sealed types with records and an exhaustive switch in the consumer replace the visitor; the project keeps behaviour in the variants | contradicts | 2026-12-24 | paper | 0 | high |
| https://docs.spring.io/spring-framework/reference/core/beans/classpath-scanning.html | annotations can be composed from other annotations | confirms | 2026-12-24 | official-doc | 0 | high |
| https://docs.spring.io/spring-framework/reference/data-access/jdbc/core.html | JdbcClient maps a class or record by itself through SimplePropertyRowMapper; the project writes mappers by hand | contradicts | 2026-12-24 | official-doc | 0 | high |
| https://docs.spring.io/spring-framework/reference/data-access/transaction/tx-decl-vs-prog.html | TransactionTemplate suits a small number of operations, declarative transactions suit many | neutral | 2026-12-24 | official-doc | 0 | high |
| https://docs.spring.io/spring-framework/reference/core/resilience.html | Retryable, ConcurrencyLimit and RetryTemplate; retries on any exception by default | neutral | 2026-12-24 | official-doc | 0 | high |
| https://springdoc.org/faq.html | says nothing on composed ApiResponse annotations, so it was checked by running springdoc 3.2.0 | neutral | 2026-12-24 | official-doc | 0 | medium |

## Node 17: two external checklists from the owner (2026-12-24)

### 17.1 The 13 points, checked by reading code; nothing run

| Point | Verdict | Where recorded |
|---|---|---|
| 1 media replaced by a same-named file | confirmed | 8.2 |
| 2 long CIMD values | confirmed | 8.9 |
| 3 Esc in a nested overlay | confirmed | 8.35 |
| 4 `quill-editor.js` `set value` does not update the character counter (`:107-117`, update only at `:35,89,95`) | confirmed, new (X1, low) | here |
| 5 five views set the total after fetching the page, so a vanished last page stays empty (`AdvertisementsView:203`, `ProvidersView:131`, `UserView:126`, `TimelineView:116`, `ModerationView:138`) | confirmed, wider than 8.17 (X2, low) | here |
| 6 "Reported" shows the creation date | confirmed | 8.19 |
| 7 `AttachmentService.java:168-171`: an S3 delete failing during rollback stops the rest and hides the first error | confirmed, new (X3, medium) | here |
| 8 soft-deleted categories can be assigned on create (`TaxonAssignmentService.java:58-64`) | deliberate for restore; also open to create and update (X4, low) | here |
| 9 `{"adsPageSize": null}` answers the general 400, not the field error (`MergePatchSupport`, `int` fields) | confirmed by code, rests on the Jackson default (X5, low) | here |
| 10 cleanup and author search have no size limit | partly: SQL already binds one array; lists are unbounded in memory (scale note) | here |
| 11 per-replica caches and settings with 2-3 replicas | caches are in memory; effects not studied | 17.2 |
| 12 `pipeline-metrics.py:29` cannot parse fractional seconds | needs a run to know what Dagu returns (X6, low) | here |
| 13 dead code | gallery branch 1.4; `rejectFeedback`/`rejectComment` have no UI or REST caller (T3, 1.1); `Span` empty state is style; `setOnSettingsClosed` is named correctly | 1.x |

### 17.2 The broad checklist: what this task has not covered

| Direction | State |
|---|---|
| A. CI and Docker security: Dagu access and `e2e_args` injection, Docker socket, secrets in the build context, SonarQube access | not reviewed |
| B. Account lifecycle races: API keys, OAuth refresh, writes during deletion, two-transaction tests | partly: 8.12, 8.23, 13.9 |
| C. CIMD SSRF chain: DNS rebinding, IPv4-mapped IPv6, redirects, `toLowerCase` | partly: 7.13 |
| D. Snapshots: personal data in logs, format versioning, old snapshots | not reviewed |
| E. Time boundaries of promotion and contact statistics; several instances | partly: 8.13 |
| F. Extra database round trips and over-large DTOs | partly: 13.x |
| G. Kubernetes and deployment configuration, multi-replica behaviour | not reviewed |

The other directions (defects, duplication, tests) are covered by nodes 1-14.

## Next step

Two read-only reviews, to be run by the owner from another account: two agents on `opus` in parallel
(`general-purpose`), about 0.4-0.8 million tokens, an estimate. Nothing is run or edited by the agents.
Common to both prompts: repository `/app`; read `CLAUDE.md`, `.claude/rules.md` and the rules file of each
module read; never read or print `.env` files; read the finding tables of this task first and do not
repeat a known finding; report each finding as severity, `file:line`, the code path from the entry point,
how to reproduce, why existing checks do not stop it, the smallest fix, and whether it was proven by
reading or needs a run; list what was not checked; end with one `Coverage:` line
(`.claude/rules/backlog-tasks.md`).

**17.3 CI and Docker security.** Scope: `scripts/ci*`, the Dagu DAGs and configuration, `ci.yaml`,
`run.sh`, the Dagu proxy, the CI Dockerfile, the compose files, the Sonar setup, the root and module
`Dockerfile`, `.dockerignore`, `.gitignore`. Questions: is Dagu reachable without authentication, on which
interfaces and ports, with host networking; can a parameter (`e2e_args` and the like) reach a shell as
code, traced from the web or API input to the command; can anyone on the network start or edit a DAG;
what the mounted Docker socket gives; which secret files enter the build context, image layers or cache
(name the exact files to exclude); root user and extra capabilities; SonarQube anonymous access, default
credentials, ports and token handling. Known: 2.3, 2.4, 7.11.

**17.4 Account lifecycle races.** Scope: `user-spring-boot-starter`, `auth-spring-boot-starter`, and every
write made on behalf of a user in the orchestrator and the starters (advertisement, provider profile,
feedback and reply, API key, OAuth authorization, media). Questions: is the account check in the same
transaction as the write; can a deletion run in parallel and leave rows of a deleted owner; API key issue
and use during and after deletion; OAuth refresh, rotation, reuse detection and revocation after soft
delete and purge, and what the resource server checks; compare `FOR SHARE`/`FOR UPDATE` through the user
SPI with alternatives (no cross-starter foreign key or join), with deadlock order; propose two-transaction
Testcontainers tests that check the final database state (advertisement, profile, API key, review, token
refresh against revocation). Known: 8.12, 8.23, 8.24, 13.9, 13.12.

Results go to `### 17.3 result` and `### 17.4 result`, findings numbered `17.n` with state `to consider`.

Lower priority, not planned yet: the other directions of 17.2.

## Where the work stopped

2026-12-24.

- Nodes 1-13 are recorded; the findings of nodes 1-13 are grouped ("Grouping of the findings").
- Node 14: research, pilot review, the other test slices, architecture tests, Playwright overlap and the
  coverage research are recorded; 14.4, 14.6, 14.7 are not started. Findings of node 14 are not grouped.
- Node 15: research recorded ("15 result"); its findings are not verified, not numbered, not grouped.
- Node 16: research recorded ("16 result"): 68 patterns checked, four proposals 16.1-16.4 (16.1 and 16.2
  recommended), not verified, not grouped. The researcher once started `build-and-test.sh` by mistake and
  stopped its container; no project file changed, the jar and test reports of that volume may be replaced.
- Then, for 15 and 16: verify the findings, number node 15, group both.
- Node 17: the owner's two checklists are recorded (17.1, 17.2); 17.3 and 17.4 are the next step.
- The folders `coverage-screen`, `best-practices-review` and `java-patterns` under `backlog/research/` are
  not tracked by git and are removed only on the owner's yes.
- The owner's decisions per group are open; nothing is fixed.

## Structure and status

```text
284 Full-project review
├─ 1. Deep review of src/main, module by module   ✅ 2026-12-24 wave 3, recorded
├─ 2. Tests, Playwright flows and specs, scripts: review and lint   ◐ 2026-12-23 25 findings recorded; most Java tests not read
├─ 3. AI layer review   ◐ 2026-12-23 31 findings recorded
│   ├─ 3.1 Mechanical checks (scripts, prompt audit, `haiku`)   ⬜
│   ├─ 3.2 Judgment read by an agent on `opus`   ⬜
│   ├─ 3.3 Verification of the findings   ⬜
│   └─ 3.4 Owner decision and rewrites (`/tighten-ai`)   ⬜
├─ 4. Project optimisation proposals   ✅ 2026-12-24 7 proposals recorded
├─ 5. Static analysis and the architecture map check   ✅ 2026-12-23 gate passed; map behind, recorded
├─ 6. Full documentation audit (281 is committed)   ✅ 2026-12-24 6.1 recorded, 6.2 skipped by the owner
├─ 7. Security review of the whole project   ◐ 2026-12-23 reviewed, 14 findings recorded, to consider at the grouping
├─ 8. Runtime-bug review of the critical modules   ◐ 2026-12-23 19 findings recorded
├─ 9. Code simplification and optimisation, research on suspicion   ✅ 2026-12-24 wave 3, recorded
├─ 10. Outdated and vulnerable dependencies   ◐ 2026-12-23 checked, 6 findings recorded
├─ 11. Grouping of the findings, the owner's decision per group, open backlog tasks   ◐ 2026-12-24 25 groups written, the owner\'s decisions open
├─ 12. Closing the task   ⬜
├─ 13. Database review, and runtime bugs of the other modules   ✅ 2026-12-24 44 findings recorded and grouped
├─ 14. Readability and structure of JUnit and integration tests   ◐ 2026-12-24 8 of 11 done
   ├─ 14.1 Research: the test standard                            ✅ 2026-12-24
   ├─ 14.2 Pilot review of two slices                             ✅ 2026-12-24 28 findings
   ├─ 14.3 Tests that pass on a broken product                    ✅ 2026-12-24 8 gaps, not re-checked
   ├─ 14.4 Apply the pilot (only on the owner's request)          ⬜
   ├─ 14.5 The other slices                                       ✅ 2026-12-24 138 gaps, not re-checked
   ├─ 14.6 Test documents                                         ⬜
   ├─ 14.7 Command improvements C1-C6                             ⬜
   ├─ 14.8 Architecture tests                                     ✅ 2026-12-24 6 gaps
   ├─ 14.9 Playwright overlap and gaps                            ✅ 2026-12-24 28 own gaps
   ├─ 14.10 Coverage screen: first sketch                         ✅ 2026-12-24
   └─ 14.11 Deep research: control over all tests                 ✅ 2026-12-24
├─ 15. Review of docs/best-practices.md                          ◐ 2026-12-24 researched, not verified
├─ 16. Java patterns for the application                         ◐ 2026-12-24 researched, not verified
└─ 17. The owner's two external checklists                       ◐ 2026-12-24 2 of 4
   ├─ 17.1 The 13 points                                          ✅ 2026-12-24 recorded
   ├─ 17.2 What the broad checklist adds                          ✅ 2026-12-24 recorded
   ├─ 17.3 CI and Docker security review                          ⬜ next
   └─ 17.4 Account lifecycle races review                         ⬜ next
```

## Related

- [improvement-281](../completed/tasks/improvement-281-replace-the-custom-attachment-gallery-and-lightbox-with-a-maintained-component-or-drop-the-embedded-iframe.md): committed and closed, so node 6 can start.
- [improvement-248](improvement-248-ai-instructions-tighten-and-doc-sync-remaining.md): the documentation sync and tightening still open there overlap nodes 3 and 6.
- [improvement-133](improvement-133-deferred-oversized-review-findings.md): not written into without an explicit command.

## Operational notes
- token_cost_review: n/a
- token_cost_research: n/a
- token_cost_verification: n/a
- review_signal_ratio: n/a
- context_loading_task_type: n/a
- context_loading_consulted: n/a
- context_loading_matched: n/a
- flows_situation: n/a
- flows_chosen: n/a
- flows_matched: n/a
- haiku_decomposition_used: n/a
- haiku_decomposition_dispatch_count: n/a
- haiku_decomposition_rework_needed: n/a
- adrs_referenced: none

### Coverage
- review | scope=security, whole project | covered=~200 | not_covered=~434 | not_covered_list=remaining views and platform-commons (sampled); audit and promotion starters; changelogs; scripts; dependencies; runtime
- review | scope=AI layer | in_scope=79 | covered=79 | not_covered=0 | not_covered_list=none | confirmed=16 | rejected=0 | corrected=0 | level=n/a
- review | scope=dependencies | in_scope=62 | covered=61 | not_covered=1 | not_covered_list=alpine/socat (untagged) | confirmed=2 | rejected=0 | corrected=0 | level=n/a
- review | scope=tests and scripts | in_scope=516 | covered=76 | not_covered=440 | not_covered_list=Java tests (about 343 files); part of specs, flows, model scripts, k8s | confirmed=10 | rejected=0 | corrected=0 | level=n/a
- review | scope=runtime bugs, four modules | in_scope=207 | covered=174 | not_covered=33 | not_covered_list=interfaces and index files, wiring callers, promotion and contact changelogs, query-lib | confirmed=10 | rejected=0 | corrected=0 | level=n/a
- review | scope=quality of src/main, all modules | in_scope=409 | covered=405 | not_covered=4 | not_covered_list=three AutoConfiguration.imports, RestApiAutoConfiguration | confirmed=0 | rejected=0 | corrected=0 | level=n/a
- sync-docs | scope=full-audit 6.1 | in_scope=113 | covered=113 | not_covered=0 | not_covered_list=some sub-claims, see agents; 77 low findings not re-checked | confirmed=48 | rejected=5 | corrected=0 | level=n/a
- review | scope=verification of unchecked findings | in_scope=232 | covered=232 | not_covered=0 | not_covered_list=none | confirmed=200 | rejected=5 | corrected=24 | level=n/a
- review | scope=plan of node 14 | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=8 | rejected=0 | corrected=0 | level=n/a
- review | scope=14.3, level1/feedback and level2/restapi | in_scope=16 | covered=16 | not_covered=0 | not_covered_list=none | confirmed=n/a | rejected=n/a | corrected=n/a | level=n/a
- review | scope=14.2, level1/feedback and level2/restapi | in_scope=16 | covered=16 | not_covered=0 | not_covered_list=none | confirmed=36 | rejected=4 | corrected=0 | level=n/a
- review | scope=14.8, architecture tests | in_scope=4 | covered=4 | not_covered=0 | not_covered_list=none | confirmed=n/a | rejected=n/a | corrected=n/a | level=n/a
- review | scope=14.5, all other tests | in_scope=345 | covered=345 | not_covered=0 | not_covered_list=none | confirmed=n/a | rejected=n/a | corrected=n/a | level=n/a
- review | scope=plan 14.11 | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=8 | rejected=0 | corrected=0 | level=n/a
- review | scope=plan of nodes 15 and 16 | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=6 | rejected=0 | corrected=0 | level=n/a
