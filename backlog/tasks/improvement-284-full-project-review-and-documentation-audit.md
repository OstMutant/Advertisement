# improvement-284: Full-project review: every module, tests, tooling and documentation

**Type:** improvement
**Module:** whole repository
**Priority:** Top
**When:** the code review is independent; the documentation audit starts after task 281 is committed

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
   `check-flows-completeness.sh`, `check-hardcoded-counts.sh`, `check-module-lists.sh`.
2. One agent on `opus` reads the whole layer at once: contradictions between files, duplicates, dead
   references, vague requirements, rules a hook should enforce, content loaded in every session that
   could load on demand; best practices from the project and from Anthropic's documentation.
3. A second agent verifies the findings against the files.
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
| 7.4 medium | `marketplace-app/src/main/resources/application.yml:32` | Anonymous MCP sessions are not evicted when idle; the default cap answers 503 to new clients | configuration read; the library defaults come from the agent and were not checked again | open, to consider |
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

## Where the work stopped

Rewritten after every run: the node, the command and scope run, what is checked and what is not, the
next step. A new session starts from this section.

Node 7: the security review ran over the whole project and its findings are in the table above; its findings wait for the grouping after all reviews. No other node has been run.

## Structure and status

```text
284 Full-project review
├─ 1. Deep review of src/main, module by module   ⬜
├─ 2. Tests, Playwright flows and specs, scripts: review and lint   ⬜
├─ 3. AI layer review   ⬜
│   ├─ 3.1 Mechanical checks   ⬜
│   ├─ 3.2 Whole-layer read by an agent on `opus`   ⬜
│   ├─ 3.3 Verification of the findings   ⬜
│   └─ 3.4 Owner decision and rewrites (`/tighten-ai`)   ⬜
├─ 4. Project optimisation proposals   ⬜
├─ 5. Static analysis and the architecture map check   ⬜
├─ 6. Full documentation audit (281 is committed)   ⬜
├─ 7. Security review of the whole project   ◐ 2026-12-23 reviewed, 14 findings recorded, to consider at the grouping
├─ 8. Runtime-bug review of the critical modules   ⬜
├─ 9. Code simplification and optimisation, research on suspicion   ⬜
├─ 10. Outdated and vulnerable dependencies   ⬜
├─ 11. Grouping of the findings, the owner's decision per group, open backlog tasks   ⬜
└─ 12. Closing the task   ⬜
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
