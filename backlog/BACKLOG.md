# Task Backlog

Open tasks in `tasks/`, ranked top to bottom. A task file's `**When:**` line wins if it disagrees with this index.
Finished work is in [BACKLOG-ARCHIVE.md](completed/BACKLOG-ARCHIVE.md).

## Legend

| Tier | Meaning |
|---|---|
| 🟡 | A real bug or a high-value fix, proportionate effort |
| 🟢 | Cheap and low-impact |
| 🔵 | Larger technical debt: no live bug, bigger effort or a design decision first |
| ⚪ | Lowest: preventive, no observed impact, or blocked on other parked work |
| — | Not rated |

Priority: **Top** is taken next, **Before public launch** before any public traffic, **Later** and **Nice to have** when the owner takes them, **Idea** an idea or a collection of ideas that is not designed or approved.

## Priority order

| Priority | Tier | Task |
|---|---|---|
| Top | 🟡 | [improvement-285](tasks/improvement-285-scripts-tests-and-ai-rules-can-be-trusted.md) — Scripts, tests and AI rules can be trusted |
| Top | 🔵 | [improvement-292](tasks/improvement-292-architecture-map-becomes-the-project-portal.md) — The architecture map becomes the project portal, with the state of runs and running services |
| Top | 🟡 | [improvement-286](tasks/improvement-286-libraries-page-header-and-infrastructure-holes.md) — Libraries, page security header and infrastructure holes |
| Top | 🟡 | [improvement-287](tasks/improvement-287-photos-form-text-and-history-are-not-lost.md) — Photos, form text and history are not lost |
| Top | 🟡 | [improvement-288](tasks/improvement-288-protection-before-the-public-launch.md) — Protection before the public launch: limits, sign-in, privacy, REST and MCP, database |
| Top | 🔵 | [improvement-289](tasks/improvement-289-missing-tests-test-map-and-development-tools.md) — Missing tests, a test map and development tools that show the right state |
| Top | 🔵 | [improvement-290](tasks/improvement-290-less-code-order-in-tests-and-documents.md) — Less code, order in the tests and documents that match the code |
| Top | 🟡 | [improvement-283](tasks/improvement-283-e2e-and-scenario-page-findings-collector.md) — E2E suite and scenario page: bugs and improvements found while checking them (collector) |
| Idea | — | [improvement-273](tasks/improvement-273-ai-workflow-ideas-acceptance-by-plan-criteria-measurement-json-handoff-progress-check.md) — AI workflow ideas: acceptance by plan criteria, measurement, JSON handoff, `progress.md` check |
| Top | 🟢 | [improvement-272](tasks/improvement-272-the-media-matrix-scenario-test-covers-the-owner-role-and-the-gallery-list-for-every-role.md) — Media matrix test: the owner role and the gallery list for every role |
| Top | 🔵 | [improvement-270](tasks/improvement-270-an-administrator-configures-the-rate-limits-on-a-page.md) — An administrator sees and changes the rate limits on a page |
| Top | 🔵 | [improvement-271](tasks/improvement-271-rest-swagger-postman-and-the-runner-page-sign-in-with-passes-instead-of-api-keys.md) — Passes instead of API keys in REST, Swagger UI, Postman and the runner page |
| Top | 🟡 | [improvement-259](tasks/improvement-259-generic-openapi-mcp-engine-no-per-operation-code-serves-several-rest-apis.md) — Generic OpenAPI-driven MCP engine, no per-operation code (plan ready, decisions wait) |
| Top | 🟡 | [improvement-260](tasks/improvement-260-rest-api-describes-itself-completely-and-writes-its-catalog-file-at-build.md) — The REST API describes itself completely and writes its catalog file at build |
| Top | 🟡 | [improvement-248](tasks/improvement-248-ai-instructions-tighten-and-doc-sync-remaining.md) — Rest of the AI-instruction refactor: tighten, comments, documentation sync, `/tighten-ai` |
| Top | 🔵 | [improvement-275](tasks/improvement-275-one-way-to-write-dates-annotations-and-one-clock.md) — One way to write dates: auditing annotations driven by one `Clock`, no `DEFAULT NOW()` and no `NOW()` in SQL (the counters stay on the database clock) |
| Later | 🔵 | [improvement-282](tasks/improvement-282-one-place-for-text-normalization-sanitizer-and-e-mail-in-the-orchestrator-and-the-sanitizer-module-removed.md) — One place for text normalization: the HTML sanitizer and the e-mail rule in the orchestrator, and the sanitizer module removed |
| Later | 🔵 | [improvement-276](tasks/improvement-276-stale-lists-after-changes-by-other-users.md) — Stale lists after changes by other users: "already deleted" and "already restored" messages, pagination under concurrent changes, refresh on tab show (design first) |
| Later | 🟢 | [improvement-291](tasks/improvement-291-architecture-map-opens-every-readme-formatted.md) — The architecture map opens every README formatted |
| Nice to have | — | [improvement-133](tasks/improvement-133-deferred-oversized-review-findings.md) — Collection of valid but oversized review findings |
| Idea | — | [improvement-223](tasks/improvement-223-improvement-ideas-collection.md) — Collection of improvement ideas, an entry is taken only by the owner |
| Later | 🔵 | [improvement-237](tasks/improvement-237-purchase-reason-and-payment-module.md) — A purchase as a reason for promoting, and the payment module |
| Nice to have | — | [improvement-028](tasks/improvement-028-minimal-ci-pipeline.md) — GitHub Actions CI pipeline (needs the `gh` CLI and push authorization) |
| Before public launch | 🟡 | [improvement-096](tasks/improvement-096-responsive-mobile-adaptation-pass.md) — Mobile adaptation of the UI (four phases, mobile viewport first) |
| Before public launch | 🟡 | [improvement-100](tasks/improvement-100-forgot-password-flow-missing.md) — Password recovery (needs an e-mail infrastructure decision) |
| Nice to have | — | [improvement-036](tasks/improvement-036-actuator-structured-logging.md) — Structured JSON logs in the prod profile |
| Nice to have | — | [improvement-112](tasks/improvement-112-enrichment-failure-blanks-entire-list.md) — A failing enrichment blanks the advertisement list (four decisions open) |
| Nice to have | — | [improvement-191](tasks/improvement-191-ui-modernization-map-reconcile-188-096-129.md) — UI/UX modernization map (waits on the questions of 129) |
| Nice to have | — | [improvement-039](tasks/improvement-039-dark-mode-lumo-tokens.md) — Dark mode (decide first whether it is wanted) |
| Nice to have | — | [improvement-118](tasks/improvement-118-f01-real-world-og-preview-verification.md) — Manual Open Graph preview check in Facebook and Telegram (needs a public URL) |
| Nice to have | — | [improvement-003](tasks/improvement-003-deferred-performance.md) — Deferred performance items A–K, each with its own trigger |
| Nice to have | — | [improvement-017](tasks/improvement-017-sync-s3-upload-in-request-thread.md) — Synchronous S3 upload in the request thread (step 2) |
| Nice to have | — | [improvement-021](tasks/improvement-021-attachment-concurrency-and-batching.md) — Attachment concurrency and batching |
| Nice to have | — | [improvement-053](tasks/improvement-053-advertisement-listing-expiry-archive-strategy.md) — Advertisement expiry and archive strategy |
| Nice to have | — | [improvement-055](tasks/improvement-055-ui-vaadin-template-consistency-audit.md) — UI template consistency audit |
| Nice to have | — | [improvement-172](tasks/improvement-172-fault-injection-regression-tests-s3-db-sequencing.md) — Fault-injection tests for the S3-versus-database sequencing |
| Nice to have | — | [improvement-142](tasks/improvement-142-architecture-map-bounded-contexts-follow-ups.md) — Architecture map: Bounded Contexts follow-ups |
| Nice to have | — | [improvement-185](tasks/improvement-185-full-javadoc-integration-architecture-map.md) — Full Javadoc in the architecture map |
| Nice to have | — | [improvement-226](tasks/improvement-226-query-lib-reductions-from-optimize-run.md) — Remove about 56 lines `query-lib` does not need (decisions open) |
| Nice to have | — | [improvement-215](tasks/improvement-215-approval-gate-requires-template.md) — Approval gate: the plan template and file writes through `Bash` |
| Nice to have | — | [improvement-129](tasks/improvement-129-marketplace-feed-modernization.md) — The advertisement list as a vertical content feed |
| Nice to have | — | [improvement-258](tasks/improvement-258-mcp-prompts-and-resources-carry-the-site-filters-and-the-creation-checklists-pilot.md) — Pilot of MCP prompts and resources with the site filters |
| Nice to have | — | [improvement-116](tasks/improvement-116-vaadin-theme-annotation-migration.md) — Migrate off the deprecated `@Theme` annotation |

## Wave 3 — with the corresponding domain work

The Testcontainers test layer is a hard gate before any payment code.

## Deferred — trigger-based (do not touch until the trigger fires)

| Task | Trigger |
|---|---|
| [goal-001](tasks/goal-001-activity-field-visibility-by-role.md) | user feedback |
| [improvement-100](tasks/improvement-100-forgot-password-flow-missing.md) | the project nearing a public launch; needs an e-mail infrastructure decision first |
| [improvement-112](tasks/improvement-112-enrichment-failure-blanks-entire-list.md) | any advertisement-service resilience touch |

---

## Maintenance rules

- Filing and closing a task, including its row here and its archive entry: `.claude/rules/backlog-tasks.md` "Task Lifecycle".
- A research for a task being planned lives in `research/<topic>/` (kept in git so a new session can resume it) and is removed with `research/tools/scripts/remove-topic.sh` once the task made from it is filed, or after the user's explicit approval to delete it when no task is filed. See [research/tools/README.md](research/tools/README.md).
