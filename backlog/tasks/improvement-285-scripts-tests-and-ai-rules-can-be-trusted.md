# improvement-285: Scripts, tests and AI rules can be trusted

**Type:** improvement — trustworthiness of the project's scripts, tests and AI instructions
**Module:** `scripts/`, `integration-tests/`, `playwright/`, `docs/architecture/`, `docs/api-collections/`, `.claude/`, `CLAUDE.md`, `backlog/research/tools/scripts/`, `marketplace-orchestrator/src/test/`, `marketplace-rest-api/src/test/`
**Priority:** Top
**When:** independent; first of the series

## Current state

The full-project review found problems in the tools that check and steer the work:

- some scripts can destroy data, or report success when nothing ran or something failed;
- some tests stay green while the product is broken;
- AI instruction files contradict each other or are stale, and a question can pass the approval hook;
- local checks are slower than they need to be.

## Why change

A green run or a "done" from these tools cannot be taken at its word. One reset can drop another project's database.
Every later task of the series relies on the same scripts, tests and rules.

## Expected benefit

- A script that fails says so, and a destructive step touches only this project's data.
- A green test means the behaviour it names works.
- The AI instructions give one answer per question, and only an approval opens the gate.
- A local Sonar run is up to about 20 minutes shorter.

## Approach

- One group is one step, in the order of the tree. Each step is planned and approved on its own.
- A finding that needs a run is reproduced before it is fixed: 20.213 and 20.214 (found by reading only), 2.1 (needs
  ShellCheck), X6 (needs one CI run), 5.2 (seen under low memory). Step 3 is measured before and after.
- A script fix is shown by the failing case now failing. A strengthened test is seen to fail on the broken behaviour.
- A test gap (steps 4 and 5) is closed at the lowest level that can see it; a browser test only for what only the
  browser shows.
- AI files (steps 6 to 8) follow `.claude/rules/ai-instructions.md`; a changed hook is verified in a new session. The
  open tasks 248, 273 and 215 are named per step; their text is not copied here.
- The task closes as "Closing plan" says.

Choices the owner already made (2026-12-26): all eight groups are fixed (step 2: findings 2.21, 2.22, 2.23 and 15.24 are not done); 3.21 stays the owner's rule; a thing is
checked at the lowest level that can see it; new shell scripts get a limit of about 100 lines; the `*.test.mjs` files
join CI.

## Structure and status

```text
285 Scripts, tests and AI rules can be trusted
├─ 1. Scripts that destroy data or report false success (G4, 21 findings)   ✅ 7 of 7, 2026-12-26
│  ├─ 1.1 Nothing is destroyed: 2.3, 2.4, 20.406   ✅ 2026-12-26 lock and active-run check, reset refusal, own integration port; stand-in runs before and after
│  ├─ 1.2 Nothing ran is not green: 2.5, 2.13, 20.403, 20.410, 20.416   ✅ 2026-12-26 a mistyped test, batch path or failed copy now stops the run; stand-in runs before and after
│  ├─ 1.3 A failed step is reported as failed: 2.7, 2.14, 2.20, 20.205, 20.213, 20.214   ✅ 2026-12-26 Sonar, build container, token wait and failure pointer report the real failure; stand-in runs before and after
│  ├─ 1.4 Unknown flags stop the script: 2.15, with 20.420 of step 2   ✅ 2026-12-26 unknown flag or missing value exits 2 in the six scripts
│  ├─ 1.5 The integration script tests the current code: 20.404, 20.405   ✅ 2026-12-26 fingerprint instead of file times, outside resource folders included
│  ├─ 1.6 Architecture documents are not published broken: 5.2, 20.301, 20.407, 20.408   ✅ 2026-12-26 a failed listing, upload, copy or Sonar request no longer publishes; old and new generator output identical
│  └─ 1.7 Proof and records   ✅ 2026-12-26 real runs passed, records written, architecture map rebuilt and up to date
├─ 2. Shell script warnings and stray script issues (G23, 15 findings)   ✅ 5 of 5, 2026-12-27
│  ├─ 2.1 "Failing tests" lists a test with a wrong result: 20.419   ✅ 2026-12-26 all three lists show a temporary failing test, the old search showed none
│  ├─ 2.2 A failed search stops the map generator: a gap left by step 1   ✅ 2026-12-27 one guard for all searches: five broken ones passed before and stop now; map up to date
│  ├─ 2.3 CI step durations and run time are filled: X6   ✅ 2026-12-26 a reduced CI run wrote durations (build 102 s, unit 145 s) and the report time
│  ├─ 2.4 Small fixes: 2.1, 2.2, 2.25, 20.203, 20.215, 20.411, 20.415, 20.417   ✅ 2026-12-27 the five behaviour fixes shown before and after
│  └─ 2.5 Proof and records   ✅ 2026-12-27 map up to date, runs recorded
├─ 3. Faster local checks (G24, 2 findings)   ✅ 4 of 4, 2026-12-27
│  ├─ 3.1 Sonar reuses a finished full run: 4.1   ✅ 2026-12-27 146 s reused, 565 s with own tests, same coverage both ways (82.1)
│  ├─ 3.2 Integration tests: cheap password hashing in tests, kept only if a minute faster: 4.2   ✅ 2026-12-27 at least 102 s faster, full run green
│  ├─ 3.3 Proof and records   ✅ 2026-12-27 proven by real runs; scripts/sonar ADR-001 and ADR-010, integration-tests ADR-006 changed
│  └─ 3.4 Random failure of AttachmentGalleryTest, found by the proof run   ✅ 2026-12-27 full run green: 1534 unit and 1722 integration tests
├─ 4. Tests that pass while the product is broken (G3, 29 findings)   ✅ 5 of 5, 2026-12-28
│  ├─ 4.1 Checks that pass with nothing on screen or nothing changed: 2.9, 2.10, 2.12, 2.19, P27, P28, 20.101, 20.105, 20.106, 20.109, 20.110, 20.211   ✅ 2026-12-28 each changed check failed on a temporary break
│  ├─ 4.2 Checks that accept a wrong result: 2.11, 2.17, 2.18, 15.23, P22, P23, 20.102, 20.103, 20.104, 20.107, 20.108   ✅ 2026-12-28 failed on breaks; 15.23 and the retry part of 2.18 not shown, as planned
│  ├─ 4.3 Skips instead of failures, lint, screenshot tool: 2.8, 2.16, 2.24, 15.54   ✅ 2026-12-28 shown by breaks and one screenshot call; ingress branch of 2.16 not run
│  ├─ 4.4 Read-backs in Java scenarios: P20, P26   ✅ 2026-12-28 both scenarios failed on a break
│  └─ 4.5 Proof and records   ✅ 2026-12-28 e2e 99 of 99, unit 1534, integration 1723, lint 0 errors, map rebuilt
├─ 5. Tests that pass because of how they are built (G43, 15 findings)   ✅ 2026-12-28 13 done, V40 and V75 decided not to do; each changed check failed on a temporary break; unit 1536, integration 1727
├─ 6. AI rules that contradict each other or are stale (G13, 20 findings)   ✅ 2026-12-28, 20 of 20, committed
│  ├─ 6.1 Running scripts and checks: 3.1, 3.4, 3.14, 3.24, 3.28   ✅ 2026-12-28, one rule for how scripts run and what CI covers
│  ├─ 6.2 Autopilot and approval: 3.3, 3.13, 3.15, 3.25, 3.26   ✅ 2026-12-28, one autopilot approval covers its records
│  ├─ 6.3 Layers and reference facts: 3.2, 3.19, 3.27, 3.29, 3.32   ✅ 2026-12-28, the UI reaches domains only through the orchestrator
│  ├─ 6.4 Agents, records and comments: 3.10, 3.12, 3.16, 3.17, 3.18   ✅ 2026-12-28, the review agent prepares list entries and its record says so
│  └─ 6.5 Proof and records   ✅ 2026-12-28, searches clean, list checks pass, architecture test 29 of 29, map fresh
├─ 7. AI context load and duplication (G15, 5 findings)   ✅ 2026-12-29, 3 of 3
│  ├─ 7.1 Script gate, Haiku agent, repeated text, analyst models, CI section: 3.7, 3.9, 3.30, 4.4 (scripts), 4.5   ✅ 2026-12-28, staged; in a new session a root script run was blocked and a search in it passed
│  ├─ 7.2 Orchestrator class list printed from the code: 3.20, 4.4 (orchestrator)   ✅ 2026-12-28, staged; all 68 types listed with their comments, compile, ShellCheck and list checks pass, map fresh
│  └─ 7.3 Shorter .claude/rules.md: 3.8, 4.3   ✅ 2026-12-29: 366 to 243 lines; the 200-line target is not reached
├─ 8. AI hooks and approval gate (G14, 4 findings)   ✅ 2026-12-29: built, recorded and checked live
│  ├─ 8.1 Approval gate: 3.6 and the false questions   ✅ 2026-12-29: two hook scripts wired and checked in a new session
│  ├─ 8.2 Reminders and automatic steps: 3.5, 3.23 (without auto git add)   ✅ 2026-12-29: reminders reach the model, index and glob check run by hook
│  ├─ 8.3 Manual-only commands: 3.22   ✅ 2026-12-29: three commands
│  └─ 8.4 Proof and records   ✅ 2026-12-29: samples kept and passing, two decision records, "Step 8 live check"
├─ 9. The rule on test coverage after a bug fix: the lowest level that can see it   ✅ 2026-12-29: the rule says the lowest level that can see it
├─ 10. A limit of about 100 lines for new shell scripts   ✅ 2026-12-29: a rule in .claude/rules.md
├─ 11. The six `*.test.mjs` files that nothing runs join CI   ✅ 2026-12-29: stage `api_flows_runner_tests`; 52 of 52, red on a broken case
├─ 12. A write without its optional starter answers 503, not 404   ✅ 5 of 5, 2026-12-28
│  ├─ 12.0 Advertisement and provider profile starters, 4 places   ✅ 2026-12-28 the sweep failed with 404 before the fix
│  ├─ 12.1 Feedback starter: review and reply changes   ✅ 2026-12-28 404 before, 503 after
│  ├─ 12.2 Audit starter: the five history restores   ✅ 2026-12-28 404 before, 503 after
│  ├─ 12.3 Attachment starter: gallery delete   ✅ 2026-12-28 404 before, 503 after
│  └─ 12.4 Provider profile starter: a review edit saves nothing   ✅ 2026-12-28 unit test; unit 1541, integration 1730
├─ 13. The comment reader gives every type its own comment: @interface, sealed, multi-line annotations   ✅ 2026-12-30: 70 wrong of 1000 -> 0; ADR-017 text and two instruction files corrected (the line 920 claim of improvement-290 item 6.34 with it)
├─ 14. No hand-kept copy anywhere: what has a source is produced from it (each part with its own plan)   ✅ 2026-12-31: 9 of 9
│  ├─ 14.1 The command tables of the commands README are written by a script from command and task files   ✅ 2026-12-29: tables written by script, checked in CI; ADR-009 (.claude); the CI line waits for the closing run
│  ├─ 14.2 Hand class lists go, after 13: READMEs and rules files point to list-classes.sh   ✅ 2026-12-30: no README or rules file keeps a hand class list
│  │  ├─ 14.2.1 The class lists of the integration-tests and query-lib READMEs give way to list-classes.sh   ✅ 2026-12-30: both point to the script, which lists test sources with --tests; 7 class comments; ADR-008 (.claude) changed
│  │  ├─ 14.2.2 Rules files: class lists become a pointer to list-classes.sh (11 files, in batches)   ✅ 2026-12-30: no rules file keeps a hand list; rules files 2696 → 2523 lines; ADR-008 (.claude) changed
│  │  ├─ 14.2.3 The type lists of the platform-commons README and of marketplace-app's "Key packages" table, and the class block of the html-sanitizer-lib README   ✅ 2026-12-30: all three point to the script; one method comment; ADR-008 (.claude), ADR-002 and ADR-003 (platform-commons) changed
│  │  └─ 14.2.4 The class-listing script and every pointer to it go (the owner's word of 2026-12-30)   ✅ 2026-12-30: script and pointers removed, ADR-008 changed, map rebuilt
│  ├─ 14.3 Module lists (Sonar settings, clean.bat, .gitignore, CLAUDE.md, header of run.sh) come from pom.xml or one pattern   ✅ 2026-12-30: Sonar imports 9 reports (was 6); CLAUDE.md keeps no module or rules list; ADR-001 (.claude) and ADR-010 (scripts/sonar) changed
│  ├─ 14.4 Hand tables of the map generator are read from the code   ✅ 2026-12-31: entity types, interface methods, script folders, file order and page fragments come from the sources; the API testing folder has its own card; records of two folders open; six records of docs/architecture/scripts brought up to date; map rebuilt, no folder fails to open, lint 0 errors
│  ├─ 14.5 A task marks the records it creates, so closing does not count them twice (changes ADR-004)   ✅ 2026-12-31: `new` mark in `adrs_referenced`, an exception for kept tallies in `.claude/rules.md`, ADR-004 changed
│  ├─ 14.6 The last hand-kept copies   ✅ 2026-12-31: parts 1 to 5 applied, part 6 moved out
│  │  ├─ 14.6.1 `<description>` of the pom files   ✅ 2026-12-31: no pom keeps one, 7 header comments corrected
│  │  ├─ 14.6.2 Folder tree and entry-point table of the scripts README   ✅ 2026-12-31: tree gone, table written from the script headers and checked in CI
│  │  ├─ 14.6.3 Flag and script lists in instructions and READMEs   ✅ 2026-12-31: each points to the header that owns the list
│  │  ├─ 14.6.4 Token sums of the operational notes   ✅ 2026-12-31: summed from the agent call lines, which name a kind
│  │  ├─ 14.6.5 Decision records: the type list of `ADR-001` and three outdated phrases   ✅ 2026-12-31: a grouping rule instead of the list; ADR-001 (platform-commons) and ADR-009 (.claude) changed
│  │  └─ 14.6.6 Path table of `docs/api-collections` (waits for the flow runner redesign)   ✅ 2026-12-31: moved to improvement-292 (node 7) by the owner, the work is there
│  ├─ 14.7 The rule "no hand-kept copy" in .claude/rules.md   ✅ 2026-12-30: two bullets under "One fact, one canonical home"
│  ├─ 14.8 The list of the generator's output files is stated once (three scripts, already differ)   ✅ 2026-12-30: generated-files.sh; ci.sh copies every listed file back
│  └─ 14.9 Module READMEs follow the README standard, "Data flow" above all (the owner's word of 2026-12-30)   ✅ 2026-12-31: every module README in the standard's form
│     ├─ 14.9.1 `contact`, `counter`, `promotion`: README, method comments, the unused `query-lib` of `contact`   ✅ 2026-12-31: three READMEs in the standard's form, one method comment, `query-lib` gone from `contact`; unit 1541, integration 1730
│     └─ 14.9.2 The other modules, in the form 14.9.1 sets   ✅ 2026-12-31: the other READMEs in that form, the 46 corrections of the check applied, map rebuilt; unit 1541, integration 1730
├─ 15. The places of `.claude/rules.md` that contradict each other or reality (left for the owner since node 7.3)   ✅ 2026-12-31: points answered in "Node 15 plan"
└─ 16. Closing of the task ("Closing plan")   ◐ 1 of 9
   ├─ 16.1 One `/code-review` and one `/deep-review` of the whole task   ✅ 2027-01-01: 45 findings, "Closing reviews"
   ├─ 16.2 Findings, group 1: protections and scripts   ◐ code and records done 2027-01-01; hooks not proven in a new session
   ├─ 16.3 Findings, group 2: tests   ✅ 2027-01-01
   ├─ 16.4 Findings, group 3: instructions and READMEs   ⬜
   ├─ 16.5 Findings, group 4: task files of the backlog   ⬜ (D9 is done)
   ├─ 16.6 Findings, group 5: small code cleanup   ⬜
   ├─ 16.7 `/sync-docs task improvement-285`   ⬜
   ├─ 16.8 One full CI run   ⬜
   └─ 16.9 The task is closed   ⬜
17. The plan shown for approval is readable (the owner, 2027-01-01)   ✅ 2027-01-01: 3 of 3, staged
   ├─ 17.1 Template: effort in `Model`, `Input` folded into an `As it was | Result` table, terms explained   ✅ 2027-01-01: in `.claude/rules.md`, staged
   ├─ 17.2 The plan form and the approval rules move to `.claude/rules/plan-approval.md`   ✅ 2027-01-01: moved, pointers updated, ADR-001 (.claude) changed
   └─ 17.3 Checks as rows under their item, column `As it will be`, things named in full   ✅ 2027-01-01: applied, ADR-007 (.claude) changed
```

## Resume here
Rewritten on 2027-01-01, before the owner moved to another account, for a session that has neither the earlier chat nor,
possibly, the project memory. Read this section, then "Closing plan" and "Closing group 1 plan".

### State
- Branch `feature/marketplace-features-2`. Nodes 1 to 15 are done and committed; `git log @{u}..` lists what is not
  pushed.
- The untracked `.claude/hooks/__pycache__/` is left over from a hook run: do not add it (group 5 ignores it).
- Both reviews of the whole task ran once and are done: "Closing reviews" under "Findings". None of them is fixed yet.
- The group 1 plan was shown to the owner with its approval question and got no answer. Ask again: an approval is not
  carried from one session to another.
- Last full run: unit 1541, integration 1730, no failure. Last browser run (node 4): 99 of 99. The CI lines that check
  the two generated tables have not run yet; the closing CI run proves them.

### Next
Ask the owner to approve "Closing group 1 plan" (in Ukrainian, in the Approval Rule form), then do it. The order of
everything after it is in "Closing plan". improvement-292 waits until this task is closed.

### Open questions for the owner
- The path table of `docs/api-collections/README.md` was moved from node 14.6.6 to improvement-292 node 7 without an
  approval request: keep the move or revert it? Asked twice, not answered.
- Group 5, finding D12: remove `findFeedbackById` and `findCommentById`, which no production code calls, although node
  12.1 says "the present reads stay"?

### How the owner works
Most of these points are in no rules file.
- Answers are in Ukrainian, short, plain and concrete: what a thing is for, where it comes from, how it is now and how
  it will be. No jargon, no apologies, no closing offers, nothing that was not asked.
- The owner often reads on a phone, without the sources: name each thing by what it is for and give a concrete example.
  A bare number or label ("the 13 points") reads as a riddle and makes them angry.
- Messages are often dictated and come out garbled: "Redmi" or "ритмі" is README, "гід" or "гіт" is git, "рули" are the
  rules, "мап" is the architecture map, "ревювни план" asks for a plan review.
- Check that a change is needed at all before proposing it: work that no finding asks for gets refused.
- The owner decides. A record, rule or best practice that differs from their word is named in one sentence and updated
  in the same plan, never used to hold back or split their decision.
- A test written only to prove a one-time fix is removed after the proof and does not join CI. Small readability fixes
  are kept.
- No `@Primary` for any bean. A value is not kept in a field where a local variable does.
- A longer timeout, an extra wait or a retry is not a fix for a failing test.
- A plan takes the Approval Rule form of `.claude/rules.md`, is written into this file first, is reviewed by
  `plan-approval-reviewer` when the owner asks, and ends with one direct question. Proposals are marked apart
  from facts.
- A "yes" to a short question is not approval: the final plan in the Approval Rule form stands in the same message as
  the question. A suggestion such as "maybe move it there" is no approval either.
- A plan's approval question never offers a commit; the commit is asked for separately.
- Small changes of the same shape are one plan with one approval.
- "Finish" or "update" accepted work means applying the latest decision only, with no redesign.
- Moving documentation drops nothing; an inaccurate sentence is corrected, not deleted.
- Review findings are recorded in this task; no new task is proposed for them. Nothing is added to improvement-133 or
  improvement-223 unless the owner says so.
- When an approved Haiku agent refuses or fails, retry once, then ask; the main model does not take over silently.
- No hand-kept copy anywhere: what has a source is produced from it, and a copy found goes into a plan (node 14).

### Prompt of a review agent
Read-only, run nothing; never read, print or search `.env` files, `.claude/settings.local.json` or token files; never
search `scripts/sonar` (it holds a git-ignored token file; another named file there may be read); no search whose path
is the repository root or `.claude` itself, none in `node_modules` or `target`; web queries carry no project name, user
detail or file content; every helper gets the same limits; write only the report, into the scratchpad; end with one
`Coverage:` line. A lens of the closing review searched `scripts/sonar` and from `.claude` anyway; by its report no
token file was opened.

### Working facts
- `--unit-test` and `--integration-test` of `build-and-test.sh` take a comma-separated list.
- A unit test failure in one module stops the unit tests of the modules after it.
- Temporary breaks in product code: stage the real work first, then `git restore` only the broken files.
- A hook blocks a shell command that holds both `git` and the word for committing or pushing, even inside file text.
- The hook against raw build commands reads the whole command text, so a command that only quotes one, in a heredoc for
  example, is blocked: write such text with the Write tool. Group 1 fixes this (finding C1).
- A `scripts/*.sh` run is blocked until `.claude/nav/context-loading.md`, `.claude/nav/flows.md` and
  `.claude/rules/scripts.md` were read in the session.
- The deep review of the whole task cost about 14.6 million lens tokens and ran into the 5-hour limit.

### Outside every node, not changed
- Revealing a contact without the contact starter answers 404; node 12 leaves it, as it reads a value.
- The check of the "created" history row in `playwright/e2e/_flows/audit.flow.js` cannot fail ("Found while working on
  step 4").
- `AdvertisementAuditEnrichServiceTest` imports `AttachmentAuditPort` and does not use it.
- A failed CI step shows in the step list as `Dagu step \`: `dagu-rest-run-monitor.py` puts quotes around the step name,
  and the step list cuts the message at the first of them ("Step 11 run").

### Full history (this machine only)
- Project memory: `/root/.claude/projects/-app/memory/`.
- Session transcripts in `/root/.claude/projects/-app/`: `eaf56410-8b60-40db-9628-a8a6d50aae70.jsonl` (up to batch
  7.3), `b96825ce-b6f5-4a95-9b99-5c47d3fca860.jsonl` (nodes 8 to 10), `deaf45c8-7fc3-49a0-aa7c-d134083b506e.jsonl`
  (nodes 14 and 15, the closing reviews).
- The whole deep-review report, with the list of the 320 files:
  `/root/.claude/projects/-app/deaf45c8-7fc3-49a0-aa7c-d134083b506e/tool-results/toolu_01E8DQqJ2hZTWDLhGNy1SoY8.txt`.

## Step 1 plan

Written 2026-12-26, reviewed the same day by `plan-approval-reviewer` (13 findings, all applied, one detail of finding 7
rejected: the Sonar stage uses port 25434, not 25432), not yet approved. Done in the main thread, not by a Haiku agent:
each fix is written against its failing case and some need a choice while writing. No commit. Nothing resets, stops or
removes the dev database, its containers or volumes.

**1.1 Nothing is destroyed**

- 2.3 `scripts/ci/run.sh`: one call at a time. After the image build and before anything destructive the script takes a
  lock, a small container `ci-runner-lock` (project label) whose input the script holds, so it disappears when the script
  ends or is killed; a stopped leftover is removed first. Not a file lock: the repository is a Windows drive, and
  `ci.bat` runs from WSL while other callers run in a container. Probed 2026-12-26: a second holder is refused, and the
  lock is gone within 3 s of `kill -9`. Under the lock the container state is read and the active-run check runs before
  the container removal and the source sync, and again before `dagu start` (a run started in the Dagu UI). A container
  without the `dagu` binary has no run; any other `dagu ps` failure stops and names `docker rm -f ci-runner`.
  `--sync-artifacts` takes no lock.
- 2.4 `scripts/deploy-and-run/reset.sh`: the target is `--container`, else `DB_CONTAINER`, else `advertisement-db`,
  never the first container on port 5432. A container without the project label stops the run, and so does a named one
  that does not exist; only the default is created with compose. An unknown flag or `--container` without a value stops.
  The refusal names `bash scripts/deploy-and-run.sh --restart-infra`, which recreates the containers and keeps the
  volumes. Side effect: a database container made before the label existed is refused until recreated, also for
  `--reset-only-db`, `run-all-tests` and Playwright `--reset-db-schema`; the current one has the label.
- 20.406 `integration-tests/run.sh`: its own default port 25436 (25432 to 25435 are taken), a caller's value wins, and
  the `--sandbox` cleanup removes only Testcontainers containers that publish that port.

**1.2 Nothing ran is not green**

- New `scripts/utils/require-tests-ran.sh`: it gets the report folder and the class pattern Maven got (`smoke` already
  turned into its class). Each comma-separated name (method part and exclusions left out, wildcards and nested classes
  covered) needs a report with a test that was not skipped; for a module name (`--unit-test <module>`) that module needs
  one. Else status 1.
- 2.5 `build-and-test/build.sh` calls it after a named run that ended 0; `build-and-test/run.sh` sends the file into
  the build container.
- 20.403 `integration-tests/run.sh`: an unknown `-` argument stops; the same check after the run.
- 20.410 `run-flows.mjs`: no step passed or failed gives exit 2 and "no step ran".
- 20.416 `check-batch.sh`: paths become repo-relative; a path that matches no tracked, changed or new file stops.
- 2.13 `playwright/run.sh`: every `docker cp` of specs, flows and config is checked; a failed copy stops the run.

**1.3 A failed step is reported as failed**

- 20.213 `build-and-test/run.sh`: `set +e` becomes `BUILD_EXIT=0; ... || BUILD_EXIT=$?`, so after a failure logs and
  reports are still copied and the container removed. Reproduced 2026-12-26: under `set +e` the ERR trap still fires.
- 20.214, 2.7 `sonar/run.sh`: the old report is deleted at start; the scanner status is read with
  `|| EXIT_CODE=${PIPESTATUS[0]}`; it is a gate failure only when the log holds `QUALITY GATE STATUS: FAILED` (text
  checked in the local server's scanner engine); any other scanner failure exits non-zero, also with `--no-gate`, and
  builds no report; a failed issue fetch exits non-zero.
- 2.14 `ensure-sonar-token.sh`: a 600 s limit (`SONAR_READY_TIMEOUT_SECONDS`), `curl --max-time`, exit code 2, which
  `sonar/run.sh` reports as a timeout and not as a bad token.
- 2.20 `ci/run.sh`: a background run reports success only after its run id is registered, through a new
  `--confirm-start` mode of `dagu-rest-run-monitor.py` (an unknown id answers 404, checked 2026-12-26).
- 20.205 `activity-monitor/profiles/agentic.sh`: a failed CI step with a container points to its log in Dagu
  (`http://localhost:8082`); one case added to `run.test.sh`.

**1.4 Unknown flags stop the script**

- 2.15 the `run.sh` of `build-and-test`, `deploy-and-run`, `sonar` and `run-all-tests`: an unknown flag or a missing
  value exits 2. Also `ci/run.sh`, where `--playwright-args` without a value is ignored today. Every caller in the
  repository passes known flags.
- 20.420 `architecture-doc.sh`, the same. Listed under step 2, taken here: same file and same defect.

**1.5 The integration script tests the current code**

- 20.404 the "newer `.java` file" rule becomes a fingerprint of `src/main` and `pom.xml` of every module
  `integration-tests` depends on, directly or through another module (so `query-lib` and `html-sanitizer-lib` too), the
  root `pom.xml`, `lombok.config`, `.mvn` and the installed JARs, kept in `~/.m2`; a difference runs `clean install`, so
  a deleted class leaves the JAR. Changes integration-tests ADR-007, `.claude/rules/integration-tests.md`,
  `.claude/rules/scripts.md` and the module README.
- 20.405 old Surefire reports and `jacoco.exec` are removed before the run.

**1.6 Architecture documents are not published broken**

- 5.2 `generate-adr-index.sh` sets the generator's sort order (`unset LC_ALL; export LC_COLLATE=C`) and the committed
  index is regenerated once (rows move); the freshness check restores every file the generator writes and reports a
  failed generation apart from "stale" (exit 2, noted in `check-architecture-map.md`); each of the 24 lists read from a
  process substitution in 11 files is written to a temporary file first and its status checked, only `grep` finding
  nothing or an absent optional folder counting as an empty list. Shown with a failing plain list and a nested one.
- 20.301 `model/metrics.sh`: a failed Sonar request gives `null` metrics and a warning; a failed rescan warns.
- 20.407, 20.408 `architecture-doc.sh`: a failed upload, generation or copy-back exits non-zero and nothing partial is
  copied over. Also found: only 3 of the 8 generated pointer `DECISIONS.md` files are copied back, and
  `.claude/nav/adr-index.md` is not copied back at all; all will be.

**1.7 Proof and records**

- Each failing case is shown before and after with stand-in `docker` and `mvnw`.
- The cases are shown with scripts in the scratchpad that are not committed. No test file for them is kept in the
  project: the three written for the data and result checks were removed (owner decision 2026-12-26).
- Real runs: `build-and-test.sh --unit --integration`, then a mistyped test name, `--unit-test <module>` and
  `--integration-test smoke`; `integration-tests/run.sh` with one class twice (the second skips the install) and once
  after a change in `query-lib` (it installs); a reduced `ci.sh` (build, unit, ShellCheck) with a second call during the
  source sync and another while the pipeline runs; `sonar.sh` on the coverage of the first run; the generator and the
  freshness check, the regenerated map and index staged; `run.test.sh`; one Playwright spec.
- Records, through `/record-decision`: integration-tests ADR-007, and sonar ADR-004, which names the `set +e` bracket
  and also says `pipefail` is not on, no longer true.
- Texts that state the changed behaviour: `scripts/ci/README.md`, `.claude/rules/scripts.md` (`--no-gate`, background
  start, staleness), `scripts/sonar/README.md`, `scripts/deploy-and-run/README.md` (reset diagram),
  `integration-tests/README.md`, `.claude/skills/infra-doc-standards/SKILL.md` (its copy of the freshness check's return
  codes); script headers per `infra-doc-standards`.
- The memory note about a second `ci.sh` call is updated only after 2.3 passes both cases.

## Step 1 closing plan (after the plan review of 2026-12-26, approved and applied 2026-12-26)

1. `integration-tests/run.sh`: `build_fingerprint` also takes every `../` resource folder a watched module's `pom.xml`
   names (today `marketplace-rest-api` packs two folders of `docs/api-collections`), read from the pom files. Header and
   `.claude/rules/integration-tests.md` name it. Proof: the fingerprint of a scratch copy with the old and new function
   after a change in such a folder, and one real `run.sh --sandbox smoke`.
2. Records through `/record-decision` (change), then regenerate the ADR index:
   - integration-tests ADR-007: title "starter" to "module", blank line after `Status`, new `Decision`:
     > Before every run `run.sh` takes a fingerprint of what the `org.ost` modules are built from: the root `pom.xml`,
     > `lombok.config`, `.mvn`; for every module `integration-tests` depends on, directly or through another module, its
     > `pom.xml`, its `src/main` and every resource folder outside the module that its `pom.xml` names; and the path,
     > size and time of their installed JARs. The module list and the outside folders are read from the `pom.xml` files.
     > When the fingerprint differs from the one stored in `~/.m2`, it runs `mvn clean install -DskipTests` for those
     > modules first; otherwise it goes straight to `mvn -pl integration-tests test` (no `-am`), no flag needed.
     > `--no-check` bypasses the check, never for normal edit/test iteration.

     The `find -newer` consequence becomes "The check hashes the source files on every run; a change in any watched
     module reinstalls all of them." History: was a comparison of each directly depended-on module's newest `.java` file
     with its installed JAR's time, then `mvn install`; now a fingerprint over all depended-on modules, then
     `mvn clean install`; reason: a change in a resource, a `pom.xml` or a deleted class caused no reinstall, so tests
     ran against the old JAR and could pass.
   - scripts/sonar ADR-004: new `Decision`, `Not done` removed:
     > `run.sh` always passes `-Dsonar.qualitygate.wait=true` to `sonar-scanner` (the HTML report needs the server's
     > results) and exits non-zero when the gate result is `ERROR`. `run.sh --no-gate` (forwarded through
     > `scripts/sonar.sh`) makes only the gate result informational. `scripts/ci/dagu/ci.yaml`'s `sonar` step takes the
     > default (blocking): the gate is there to fail a CI run, not to produce a report nobody has to look at. The script
     > runs with `set -euo pipefail` and an `ERR` trap, so the scanner's status is read on the failing line itself
     > (`| tee "$LOG" || EXIT_CODE=${PIPESTATUS[0]}`, never `$?`). A non-zero scanner counts as a gate result only when
     > its log holds `QUALITY GATE STATUS: FAILED`, and the HTML report is still generated. Any other scanner failure,
     > or issues that could not be fetched, exits non-zero also with `--no-gate` and leaves no report; the report of an
     > earlier run is removed at the start.

     Rejected alternatives: a `set +e` / `set -e` bracket around the scanner pipe (the `ERR` trap still fires); a
     trailing `|| true` (it overwrites `PIPESTATUS`). History: was the bracket, documented as letting `--no-gate` always
     exit 0, with `pipefail` described as not on; now the status is read with `||` and only a logged gate failure counts
     as a gate result; reason: the `ERR` trap fired despite the bracket, so a failed gate left the old report.
   - scripts/ci ADR-014: one `Decision` item and one rejected alternative added:
     > - Only one call prepares at a time: after the image build and before anything destructive, `run.sh` takes a lock,
     >   a container `ci-runner-lock` whose input the script holds, so it disappears when the script ends or is killed.
     >   Under that lock the active-run check runs before the container removal and the source sync, and again before
     >   `dagu start`. `--sync-artifacts` takes no lock.

     Rejected: a file lock (the repository is a Windows drive, and `ci.bat` runs from WSL while other callers run in a
     container). History: was the active-run check alone; now also a lock around the preparation; reason: a second call
     wiped and re-copied the sources, and could remove the container, before refusing.
   - docs/architecture/scripts ADR-020: drop ", same staleness-check pattern `integration-tests/run.sh` already uses".
3. Mark 1.5, 1.7 and step 1 in the tree; no commit; the architecture map is rebuilt when the owner allows.

Seen by the review and not changed here: 43 other rows of the ADR index carry `Verified`, `Changed` or `Applied` inside
their Status cell, because the record has no blank line between the field lines.

## Step 2 plan

Rewritten on 2026-12-26 after the owner's remarks and a plan review (11 points, all taken).

Measured on 2026-12-26, before the step 1 commit (ShellCheck 0.11.0 inside `ci-runner`, 85 shell files): 99 findings at
warning level, each read against the code: 4 unused names and 1 unchecked `cd` (in 2.4), 5 places named by finding 2.2
(in 2.4), 89 false alarms (left as they are: CI fails on errors only, closed task 195).

**2.1 "Failing tests" lists a test with a wrong result** (finding 20.419). `scripts/build-and-test/build.sh:205`, `:285`,
`integration-tests/run.sh:206` look for `FAILED` or `ERROR`; Surefire writes `<<< FAILURE!` for a failed assertion.
Match `<<< FAILURE!` and `<<< ERROR!`.
Proof: each of the three lists shows a temporary failing test, which is then removed.

**2.2 A failed search stops the map generator** (a gap left by step 1). Approved by the owner and done on 2026-12-27. Rewritten on 2026-12-27
after a plan review: 7 points, 6 taken; the seventh (no checks table) rejected, the table was in the chat and the
reviewer gets the plan without it.

A failed search goes on unnoticed when its result is an argument or a `for` list, or inside a function called through
`$( )`, and a yes/no check (`grep -q ... &&`) reads it as "no". The generator holds about 76 `grep`/`find` calls.
`no_match_ok` and `abort_generation` in `model/helpers.sh` protect single places only. Instead of fixing up to 29
places one by one: one guard in `helpers.sh`, which is loaded before every other part of the generator (Haiku agent).

Consequences: a searched folder that does not exist stops the generator, also where the call today tolerates it with
`2>/dev/null` or `|| true` (today every searched folder exists; an optional folder needs a check before the search);
redefined `grep`/`find` are less visible than a check at each place; the two child scripts (`generate-adr-index.sh`,
`sonar.sh`) do not get the guard. No decision record says anything on this.

Code, after `abort_generation` in `docs/architecture/scripts/model/helpers.sh`:

```bash
exec 9>&2   # the generator's own error channel, also for calls that hide theirs
# grep and find are replaced for the whole generator: a failed search ends the run, grep's "nothing found" passes.
grep() { local s=0; command grep "$@" 2>&9 || s=$?; [ "$s" -le 1 ] || [ "$s" -eq 141 ] || abort_generation "grep failed: $*" 2>&9; return "$s"; }
find() { local s=0; command find "$@" 2>&9 || s=$?; [ "$s" -eq 0 ] || [ "$s" -eq 141 ] || abort_generation "find failed: $*" 2>&9; }
```

Header of the same file: `Uses:` gains `grep, find`; `Outputs:` gains "opens fd 9 (a copy of stderr) and replaces grep
and find for the whole generator, so a failed one ends the run".

Proof after the edit: the freshness check says the map is up to date and its log has no new message from `grep`/`find`;
a failing listing and a failing yes/no check run against the real `helpers.sh` code stop with the reason (tried on a
scratch copy: five broken cases stop, "nothing found" and `| head -1` go on). Then node 2.2 and the records.

**2.3 CI step durations and run time are filled** (finding X6). All 12 durations and `generatedAt` in
`scripts/ci/reports/pipeline-metrics.json` are empty. The time parsing of `scripts/ci/dagu-rest-run-monitor.py`
(`step_duration_seconds`) moves into one file that `scripts/ci/dagu/pipeline-metrics.py` also uses; `generatedAt` is
the time the report is made.
Proof: the report made from the real run history has durations and a time; the monitor gives the same values as before.

**2.4 Small fixes** (kept by the owner)

Readability, no before/after proof:
- Delete unused names: `BC_DOMAIN_KIND` (`model/domains.sh`); `rel_prefix` (`model/pipelines-backlog.sh` and its
  argument in `generate-architecture-model.sh:260-261`); the `impl_file` declaration in `model/spi-map.sh` only (the one
  in `bounded-contexts.sh` is used); `RUN_LOG` (`playwright/run.sh`).
- Finding 2.2, no wrong result today: `ensure-sonar-token.sh` reads the image list into an array; `build.sh` uses a glob
  instead of `ls | grep`; `script-headers.sh` declares, then assigns; `architecture-doc.sh` reads `$POINTERS` into an
  array; `integration-tests/run.sh` stops if `cd "$ROOT"` fails.
- Finding 20.215, `scripts/activity-monitor/run.sh`: drop the pointer to the README section that does not exist.
- `.claude/agents/dagu/dagu-analyst.md`: its outdated stage list becomes a pointer to the header of `ci.yaml`.

Behaviour, each shown before and after:
- Finding 2.25, `screenshot-architecture-map.sh`: the container gets the project label; a kept container without it is
  recreated.
- Finding 20.203, `scripts/activity-monitor/run.test.sh`: restore the real `ci.sh` step list instead of unsetting it,
  mark the earlier steps done in test 18; the test fails against an engine copy that loses the status icon.
- Finding 20.411, `check-flows-completeness.sh`: in both loops (commands and skills) match the second cell of a row,
  skip `commands/README.md`; in `flows.md` the `new-domain` and `screenshots` rows name `/new-domain` and
  `/screenshots`.
- Finding 20.415, `add-note.sh`: pass the bullet to `awk` through the environment.
- Finding 20.417, `ensure-token-and-launch.sh`: everything before the server starts goes to stderr.

No decision record changes. Script headers are updated where the behaviour changes; the generated map is refreshed.

**Not done** (approved together with the plan; then the rows under "Findings" and the lines that promise them are updated)
- Finding 2.21, ShellCheck over every file: by hand when needed (owner decision).
- Finding 2.22, script tests in CI: run by hand.
- Finding 2.23, the Kubernetes network check: small gain, and doing it right needs the running cluster to measure what a
  blocked connect returns. The check can still print "blocked" when the probe itself failed.
- Finding 15.24, strict mode in three long scripts: no known wrong result.
- Finding 20.420: done in step 1.

## Step 3 plan

Written on 2026-12-27, rewritten the same day after a plan review (10 points: 9 taken; a permanent test file for the
reuse logic rejected, a proof script is not kept in the project by the owner's earlier decision). Approved and done on
2026-12-27.

Measured from the logs and reports of earlier full runs:
- A standalone Sonar run took 23m48s, 21m43s of it building and testing again; with the reports of a finished run it
  took 159 s (2026-12-26).
- Integration tests: 10:18 (2026-12-19) and 14:16 (2026-12-23, inside a Sonar run). The 46 Spring context starts took
  119 to 133 s. Run of 2026-12-26: 1720 tests, class time 393 s (level1 36, level2 116, level3 241); no single slow spot.
- Only 5 of the 46 starts are repeats; the other classes with `@DirtiesContext` have a configuration of their own.
- A user registered through the REST API costs two password hashes of strength 10 (registration, key issue); users a
  test saves straight into the database have no password.
- The files the build copies: 1224, hashed in 12.6 s on this drive.

**3.1 Sonar reuses a finished full run** (finding 4.1). Done in the main thread.
- New `scripts/utils/source-fingerprint.sh`:
  - `source_paths <root>`: what the build is made from (`pom.xml mvnw .mvn lombok.config .env
    scripts/build-and-test/build.sh`, the two `scripts/utils` files the build reads, `docs/api-collections`, every
    module of `pom.xml`); the copy step of `scripts/build-and-test/run.sh` uses the same list.
  - `hash_files <paths...>`: one hash over every file under the paths, without `target`, `node_modules` and the
    generated frontend. `integration-tests/run.sh` uses it for its own list.
- `build.sh` hashes the copy it received, before it builds. After unit and integration tests both ran unfiltered and
  passed, and without `--no-install`, it replaces `/reports/last-full-run/` with the JaCoCo XML files, the compiled
  classes of every module and the hash. A narrowed run leaves that folder alone.
- `scripts/sonar/run.sh`, with `SONAR_JACOCO_FROM` unset and `SONAR_REUSE_TESTS` not `false`: when the hash of the
  current sources equals the stored one, it takes classes and coverage from that folder and runs no tests; otherwise it
  runs the tests as now. Either way it says which and why.
- The CI Sonar step sets `SONAR_REUSE_TESTS=false`, so CI behaves as recorded.
- Proof by hand, nothing left in the repo: after a full run Sonar skips the tests (time measured); a one-class run does
  not destroy the folder; a changed Java file and a changed packed page file of `docs/api-collections` make it test
  again; a one-phase and a `--no-install` run store nothing; `SONAR_REUSE_TESTS=false` tests.
- Records: `/record-decision change scripts/sonar` (ADR-010), script headers, `scripts/sonar/README.md`, the Sonar line
  of `scripts/activity-monitor/run.sh`, the `ci.yaml` header, the Sonar paragraph of `.claude/rules/scripts.md`.

**3.2 Integration tests: cheap password hashing, passes the threshold** (finding 4.2)
- Measured on 2026-12-27, the same 1721 tests and no failures in every run: with the cheap hashing 666 s and 703 s,
  without it 855 s, about 824 s and 805 s. The smallest gain is 102 s, over the 60 s threshold.
- The wall clock of this machine jumped during the runs: the third figure without it is reconstructed from the size of
  the jump in its log, the last figure of each side is taken from `/proc/uptime`.
- Test code only (Haiku agent), in `RepositoryTestSupport`; it replaces the measured post-processor, which checked the
  type with `instanceof` (forbidden by `.claude/rules/java-no-type-branching.md`).

```java
@Bean
static BeanPostProcessor cheapPasswordHashing() {
    return new BeanPostProcessor() {
        @Override
        public Object postProcessAfterInitialization(@NonNull Object bean, @NonNull String beanName) {
            return "passwordEncoder".equals(beanName)
                    ? new DelegatingPasswordEncoder("bcrypt", Map.of("bcrypt", new BCryptPasswordEncoder(4)))
                    : bean;
        }
    };
}
```

- The encoder is found by its bean name. So that a rename of that bean cannot lose the gain unnoticed,
  `PasswordSignInTest` gets one test: `assertThat(passwordEncoder.encode(PASSWORD)).startsWith("{bcrypt}$2a$04$")`.
- The owner does not want `@Primary` here.
- Then: the class Javadoc, `.claude/rules/integration-tests.md`, `/record-decision change integration-tests`
  (ADR-006), and `integration-tests/run.sh` takes its fingerprint through `hash_files`.
- Not done: sharing contexts (at most about 20 s of 10 minutes, and state could leak between tests); several test JVMs
  (a larger gain is possible, but the operation coverage test needs all level 3 classes in one JVM and the database
  port is fixed here).

## Found while working on step 3
- `integration-tests/run.sh` can run stale test classes after the wall clock jumps back: the edited source looks older
  than its class, Maven reports "Nothing to compile" and the run passes on the old code (seen on 2026-12-27).
- `AttachmentGalleryTest.updateUploadLimit_fullGallery_keepsTheTileButtonsEnabled` fails at random. It calls
  `UI.setCurrent(new UI())` and keeps no reference, while Vaadin's `CurrentInstance` holds only a `WeakReference`, so a
  garbage collection empties it (`No currently active UI found`). Seen in the full run of 2026-12-27: 1 error among the
  362 `marketplace-app` tests, integration 1722 of 1722 passed (integration phase 04:25). Reproduced on 2026-12-27:
  with `System.gc()` after `setCurrent` and no fix, the test fails with the same error (1 error of 23 in the class).
  Fixed (approved by the owner): the `UI` stays a local variable of the one test that needs it, and
  `Reference.reachabilityFence(ui)` in its `finally` keeps it reachable to that point; a field of the test class was
  rejected by the owner. With `System.gc()` in place the class passes, 23 of 23; the probe is removed.
- `UiLocaleHookImplTest` keeps its `UI` in a field that one method uses. It does not fail; left as it is.
- `sonar-project.properties` names 6 JaCoCo reports, a full run writes 9: those of `attachment-spring-boot-starter`,
  `html-sanitizer-lib` and `platform-commons` are not imported, with or without a reused run.
- The source fingerprint takes every file of a module, its `*.md` files too: a documentation edit inside a module folder
  makes the next Sonar run test again. Safe, but it costs the reuse.

## Step 4 plan

Written on 2026-12-27, changed the same day after two plan reviews (9 points, all taken; then 4, all taken). Approved by the owner on 2026-12-27, without a commit. Paths are under `playwright/` unless said otherwise.
If a stricter check fails because the product is wrong, the work stops and the owner is told; the product is not
changed inside this step.

**4.1 Checks that pass with nothing on screen or with nothing changed**
- 2.9 `e2e/08-accessibility.spec.js`: before the page opens, seed one advertisement (`postViaApi`) and one category
  (`createTaxon`); each step waits for a row of its own tab before the scan (advertisement card, `userGridRows`,
  `timelineRows`, and in `category-management-view`, opened with `openReferenceDataTab`, a list item that has a
  button: the empty-list message is a list item without one); the filter step searches the seeded category's name and
  waits for its row.
- 2.10 `e2e/_flows/advertisement.flow.js`: `CREATED_MEDIA_COUNT = 3` (what `runCreateAdvertisementFlow` adds; all four
  callers of `runEditAdvertisementFlow` edit such an advertisement); `expect(galleryItem(overlay)).toHaveCount(...)`
  replaces the single `count()`.
- 2.12, 20.106 `e2e/06-seed-filter-sort-pagination.spec.js` (three save steps): expect the notification with
  `/Settings saved|Налаштування збережено/` to be visible, take the picture, then `closeNotification`.
- 2.19 `e2e/_flows/entity-activity.flow.js`: new `closeOpenEntityActivity` asserts the history is visible and then
  closes it; used where the step is about closing (spec 03 two steps, spec 04 "outer breadcrumb",
  `advertisement.flow.js` "press the outer link", `user-management.flow.js` "first link of the breadcrumb",
  `closeHistory` in `settings.flow.js`). `closeEntityActivity` stays a no-op on a closed history, as
  `marketplace-app` ADR-067 decides.
- 20.109, 20.110 `e2e/_helpers.js`: `assertVerticalOrder` no longer skips a field that matches nothing (every caller
  lists only fields it expects); its comment follows.
- P28 `e2e/01-marketplace-empty-flow.spec.js`: each of the three tests creates an advertisement through the API first;
  the two visitor tests wait for any card before the "no Edit, no Delete" checks (the own card may be off the first
  page while other tests create theirs).
- P27 `e2e/05-marketplace-advertisement-flow.spec.js`: the card description has `-webkit-line-clamp` 3 and
  `scrollHeight > clientHeight`; the step name says so.
- 20.211 `e2e/_flows/advertisement-filter.flow.js`: apply asserts no card without the typed title is left; clear asserts
  the title field is empty, the status bar no longer names the title and the count is not `0–0`.
- 20.101 spec 01: `Довідники` becomes `Довідник`.
- 20.105 spec 05: `expect(ukOverlay).not.toContainText(vehicles.nameEn)`.

**4.2 Checks that accept a wrong result**
- 2.11 `e2e/_flows/filter.flow.js`, spec 06: `verifySortColumnChanges` becomes `verifySortColumnOrder` and gets the
  expected order from the spec, which reads the REST list with the same filter and `sort=<field>,desc|asc` (new
  `getViaApi` in `seed.flow.js`); the first five titles or names on screen must match it one by one. Before the page
  opens, the second seeded advertisement (`PATCH` of its description; `seedAdvertisementsViaApi` returns the ids) and
  the second seeded user (`PUT`, name with ` edited`) are changed through the REST API, so creation order and update
  order differ and a screen that sorts by the other date fails.
- 2.17 `getTotalCount` throws on a text without `of <number>` instead of returning 0.
- 2.18 and part of 15.23, same file: the date range is yesterday to tomorrow (UTC), and all three counts use
  `expect.poll`.
- 15.23 the rest: `expect.poll` in spec 04 (five card orders), spec 06 (three chip counts), spec 05 (two thumbnail
  marks); spec 11 line 280 waits for a passed step to be visible. Spec 03 line 785 stays: it asserts that a script did
  not run, and retrying an absence proves nothing more.
- P22 `e2e/_flows/audit.flow.js`: every page size field of a new account `toHaveValue('20')`.
- P23 spec 04: counters before a reveal are exactly `(0)`, the administrator view after it shows phone `(1)`; a new
  step after "each counted as a view" opens the owner's profile and expects phone `(1)` and Telegram `(1)`, and the
  name of that test says so.
- 20.102 spec 03: `toHaveCount(1)` before the two "only that one is found" checks.
- 20.103 spec 03: `toHaveCount(3)` for the history after the restore (creation, rename, restore).
- 20.107 spec 06: `toHaveCount(3)` for the settings history after the restore (creation, change, restore).
- 20.104 `docs/api-collections/flow-runner/page/js/step-view.js`: the response block gets
  `data-testid="response-view"`; spec 11 looks for `"jsonrpc": "2.0"` inside it only.
- 20.108 `e2e/07-marketplace-delete-flow.spec.js`: `waitForFilteredUser(page, name)` (exported) before both uses of the
  first Delete button.

**4.3 Tests that skip instead of failing, lint and the screenshot tool**
- 2.8 `e2e/11-api-flow-runner.spec.js`: skip only when neither the runner page (200 with `run-button`) nor its Postman
  collection (200, JSON) is served; when one of the two is missing, fail. The three later skips on a missing `mcp.html`
  or runner page (the same switch serves both, `docs/api-collections` records it) become `expect(status).toBe(200)`.
- 2.16 `e2e/12-actuator.spec.js`: skip only behind the ingress (`isBehindIngress`, the one shipped setup with a separate
  management port); otherwise health must be JSON with status UP. Header follows.
- 15.54 `eslint.config.js`: `includePageLocatorMethods: true`. Measured today: it reports 13 places and all are false
  (DOM calls inside page code, `Array.fill`, `message.type()`); each gets a one-line `eslint-disable-next-line` with the
  reason. It does report a real un-awaited `click`, which passes without it.
- 2.24 `shot.js`: a dialog that never opens prints a warning instead of being swallowed; the picture is still taken.

**4.4 Read-backs in Java scenarios** (`integration-tests`, level 3 REST)
- P20 `ProviderProfileMatrixScenarioTest.owner_restoresSnapshot_isOk`: after the restore the profile's `about` is the
  oldest one again.
- P26 `AuditTimelineMatrixScenarioTest`: new test, an administrator creates a provider profile and the timeline
  filtered by that actor and entity type shows its CREATED entry with the entity id and the `about` value.

**4.5 Proof**
- ESLint: 0 errors, warnings not above `PW_LINT_MAX_WARNINGS`.
- A stack deployed without `--dev-tools`: spec 11 is skipped, not failed (`run-all-tests` deploys like this).
- One temporary break per finding (the guarded action left out, or its result made wrong), run in rounds on the
  affected specs only; each changed check is seen to fail with its own message, then the break is removed. Not shown:
  15.23 and the retry part of 2.18 (a retried read is not a stricter check, and midnight needs the clock); 2.24 is shown
  with one `--shot` call, 15.54 was shown on 2026-12-27 with a probe on standard input. The 2.11 break is made on the
  screen side: the expected order comes from the same server query, and server ordering is covered by Java tests.
- `deploy-and-run.sh --reset-only-db --dev-tools`, then `playwright.sh e2e --full --ux`: green.
- `build-and-test.sh --unit --integration --sandbox`: green.
- Not checked: the ingress branch of 2.16 (no k8s run).
- Texts that repeat a changed fact follow: the headers of specs 01, 08 and 11; in `filter.flow.js` the export name, the
  old sort comment and "today's range"; comments and step names of spec 06 on sorting and "for today"; "today's range"
  in spec 04; the export lists of `seed.flow.js`, `user-management.flow.js` and `entity-activity.flow.js`; the header
  of spec 06 (`>=2 rows`) and its "at least two entries" step name; the lists of who uses what in `category.flow.js`,
  `timeline.flow.js`, `user-management.flow.js` and `settings.flow.js`. Then the
  architecture map is rebuilt (`architecture-doc.sh --no-screenshot`), it reads these headers.
- No decision record changes: `playwright` ADR-001 (test ids), ADR-002 (no fixed waits), ADR-004 (lint) and ADR-005
  (own data per test) hold.

**4.5 Done** (2026-12-28)
- One Java round and six browser rounds of temporary breaks: every changed check that was to be shown failed on its
  break; the breaks were removed with `git checkout`. The first break for 2.12 did not take effect (it ran before the
  message appeared) and was redone.
- Without `--dev-tools` the six tests of spec 11 are skipped; with the MCP page or the Postman collection missing they
  fail.
- Final runs: e2e `--full` 99 of 99, unit 1534, integration 1723, lint 0 errors and 1 warning, map rebuilt.

## Found while working on step 4
- `playwright/e2e/_flows/audit.flow.js`: the check of the "created" history row after signup, `toContainText('20')`,
  cannot fail: the row also shows its date (`d MMM yyyy, HH:mm`), and the year contains "20". Same class as P22;
  not in the approved step 4 plan, not changed.

## Step 5 plan
Final version of 2026-12-28, after three plan reviews (7, 7 and 6 findings, all applied), approved by the owner the
same day, without a commit. Paths are those of the "Step 5" findings table. Only tests and their texts change, and
the product fix approved under "Found while working on step 5".

**Proposed not to do** (the owner decides)
- V40: the window end is Caffeine's work, set by one line of ours; the counter the product uses (database) already
  tests its expiry.
- V75: only search speed is at stake, and the present test proves the index serves this kind of search.
- T1 in full (every operation of the API with its own accounts and targets, a new test dependency): replaced by 5.1.
  Contact reveal, review writes and history restores stay sent as they are now, so they are not checked this way.

**5.1 The sweep without optional starters** (T1, T2, `OptionalStarterRestAbsenceTest`)
- Registration must answer 201 in every run. `POST /api/api-keys` is sent with the password in every run (it takes no
  key). With the auth starter present the key must be issued, and 401 or 403 from any operation is a fault; an
  operation that rightly refuses an administrator goes into a short named list with its reason.
- When a key was issued (every run but the one without the auth starter), the administrator also creates, changes and
  deletes one advertisement (with a video link before the delete), one provider profile and one category, and deletes a
  second registered user. Each request answers 2xx, or 503 listed for that starter after its code path is checked.
  Where the create answered 503, change and delete use an unknown id and expect 503.

**5.2 A module without the user tables** (V20, V41, the two independence tests)
- Inside a transaction that is rolled back the test renames `user_information` away (if it exists), then calls every
  read method of its module's port, list and count with every filter field set; a join to the user table fails. It also
  asserts that the module's table has no foreign key. No new database. A join in a write statement stays unseen.

**5.3 Race tests** (T4, V79)
- T4: the confirm and flag races of `FeedbackServiceTest` use `OverlappingTransactions.run` and also assert that the
  second call was blocked; `runConcurrently` goes. `RestAssistantLimitTest.parallelCreations_neverPassTheLimit`: two
  advertisements first (limit 3), then two overlapping `AdvertisementSaveService.save` calls under a delegated pass
  sign-in: one succeeds, one gets `TooManyAttemptsException`, the second was blocked. Not over HTTP: there the second
  request would wait on the write counter of the request filter, before the assistant limit. The present assertions
  stay: the count of 3 advertisements, the exception types and the final moderation status.
- V79: the test server answers after 1 s (the existing `CimdStubServer.serveSlowJson`), so all four reads are waiting;
  exactly 1 request. This test builds its own fetcher with a 10 s timeout (the shared one gives up after 500 ms).

**5.4 Missing assertions** (V95, V105, V98, V125, V131, V132, V133)
- V95, V105: assert `Accept-Patch` always (remove the `if`); Spring sets it on a 415 of a PATCH.
- V98: `everyPortReportsAvailableWhenItsStarterIsPresent` also asserts every availability check of the starter is true.
  Two checks join the lists: `AdvertisementSaveService.isAvailable` (advertisement) and
  `AdvertisementRestoreService.isAvailable` (advertisement and audit).
- V125: in `AttachmentMediaServiceTest`, with `AttachmentAuditPort` absent `getMediaStateForSnapshot` returns null and
  `getChangesBySnapshotId` an empty list; remove `getMediaStateForSnapshot_hookAbsent_returnsNull` from
  `AdvertisementAuditEnrichServiceTest`, it simulates no absence.
- V131, V132: in the list tests each enrichment stub returns its input with its own fields added (categories and city,
  author, for advertisements media); assert them on the first item.
- V133: the upload test captures the items passed to `uploadAll` and asserts name, content type and length.

**5.5 Proof and records**
- One temporary break per finding taken on; each changed check fails with its own message; the break is removed.
- `build-and-test.sh --unit --integration --sandbox` green. No Playwright run: nothing visible changes.
- `integration-tests/README.md` (rows of the changed tests, and the `OptionalStarterAbsenceTest` row, which names a
  counter switch that no longer exists), the class comments of the changed tests, `.claude/rules/integration-tests.md`;
  then the architecture map is rebuilt. V40 and V75 are marked in the findings table as not done, with the reason. No
  decision record changes.
- If a stricter check fails because the product is wrong, stop and tell the owner; the product is not changed here.

## Found while working on step 5
- 2026-12-28, fixed the same day with the owner's approval: without the advertisement or the provider profile starter,
  four write paths (`AdvertisementMediaService`, `FeedbackWriteService.create`,
  `FeedbackCommentWriteService.requireOwner`, `SnapshotRestoreService.restoreProviderProfile`) answered 404 instead of
  503. They look the entity up with `findByIdForWrite`. The sweep showed the advertisement case (404 before, 503
  after); the other three were found by reading the code.
- 2026-12-28, the rest of the same class (plan below, node 12): review and reply changes without the feedback starter,
  history restores without the audit starter, a gallery delete without the attachment starter and a review edit without
  the provider profile starter, which saved and then answered 404. Before the fix the eleven requests of the three new
  cases all answered 404.

## Follow-up plan: writes without an optional starter answer 503
Changed by the plan review of 2026-12-28 (5 points, all taken), approved by the owner the same day, without a commit.
Node 12.
- Why: these writes answer 404 "not found" without an optional starter; `.claude/rules/marketplace-rest-api.md` maps a
  write to a feature whose starter is not installed to 503. Found by reading the code, not run.
- 12.1 Feedback starter: `findFeedbackByIdForWrite`, `findCommentByIdForWrite`, `findCommentByFeedbackForWrite` in
  `FeedbackAccessService` (`feedbackPortFactory.get()`, the present reads stay); used by `FeedbackWriteService.edit`,
  `FeedbackCommentWriteService.requireOwner` and `requireCommentAuthor`, `FeedbackApiController.existingReply`.
- 12.2 Audit starter, the five history restores: a restore lookup in `AuditQueryService` that takes the port with
  `get()` before the visibility check, used by `SnapshotRestoreService.read`; history reading stays.
- 12.3 Attachment starter, deleting a gallery item: `AdvertisementMediaService.delete` looks the item up through
  `attachmentPortFactory.get()`.
- 12.4 Provider profile starter, editing a review: today the edit is saved and then answers 404.
  `FeedbackWriteService.edit` looks the profile up with `findByIdForWrite` before saving, so nothing is written.
- Tests: in `OptionalStarterRestAbsenceTest` a case per starter with valid bodies and `If-Match` (review and reply
  writes, restore, gallery delete), the statuses of one case asserted together, run before the change and failing with
  404. 12.4 has a unit test only: the case needs a review stored while the starter was present. Each new lookup gets a
  unit test that fails as unavailable without its starter; the stubs of `FeedbackWriteServiceTest`,
  `SnapshotRestoreServiceTest`, `AdvertisementMediaServiceTest` and `FeedbackApiControllerTest` follow.
  `.claude/rules/marketplace-orchestrator.md` names the new lookups.
- Proof: `build-and-test.sh --unit --integration --sandbox` green, architecture map rebuilt. No commit.
- Left as it is: revealing a contact without the contact starter answers 404 "No ... contact"; it reads a value.

## Step 6 plan
Written 2026-12-28, reviewed the same day by `plan-approval-reviewer` (17 findings, all applied). All
20 findings were checked against the current files: every one is still there. Instruction texts, two decision records,
two script comments and one test message change. Approved by the owner 2026-12-28.

**Choices in this plan** (proposals)
1. 3.1: scripts run in the background. A foreground call ends at 10 minutes; the full browser run took 692 s.
   `/run-all-tests --background` goes, it becomes the only way.
2. 3.3: the one approval of `/autopilot` also covers its records and documentation corrections (`CLAUDE.md` already calls
   it an opt-out of per-step gating).
3. 3.24: the autopilot step "Sonar first" goes: a Sonar-only CI run tests everything itself, and the full run that follows
   runs Sonar again.
4. 3.25: writing the plan into an existing task file needs no approval of its own. The hook still asks for a permission
   click on that edit; changing hooks is step 8.
5. 3.10: the Dagu agent starts nothing and reports that the runner is down.
6. 3.12: the review agent prepares entries for the standing list of deferred findings, not a task file per finding.

**Same kind, found beside the findings** (proposed): `CLAUDE.md` guideline 3 and `marketplace-app.md` send the UI to a
domain `*Port`, which `ArchitectureRulesTest` forbids (with 3.2); `./mvnw` and a `docker build` description in autopilot;
two script comments pointing at `CLAUDE.md` files that do not exist; a "never run tests" section of `scripts.md` that
`--with-tests` contradicts; two more short stage lists; overlay and view-handler instructions of `new-domain.md` naming
methods that do not exist; a form-reset sentence of `marketplace-app.md`.

**6.1 Running scripts and checks**
- 3.1 `commands/build-and-test.md`, `deploy-and-run.md`, `playwright.md`, `sonar.md`: the step that launches the Monitor
  and the step "Run synchronously (timeout: 600000)" become one step, the command block kept: "Run as
  `.claude/rules/scripts.md`, section "Scripts", says: in the background, watched by Monitor". `run-all-tests.md`: the same
  for steps 3 to 5; `[--background]` and its example go. `ci.md` steps 1 and 2: `scripts/ci.sh` runs in the background as
  that section says; with `--foreground` it runs through `scripts/activity-monitor.sh` as the section "Local CI Runner"
  shows, then step 5. `autopilot.md`, bullet "Every long-running script call": "Scripts run as
  `.claude/rules/scripts.md`, section "Scripts", says."
- 3.4 `rules/scripts.md`: the line "Plain unit tests, no Docker: `mvn ...`" and the paragraph "Raw `mvn`, no reports
  folder" go; the heading above becomes "Via `integration-tests/run.sh` (needs a local Java install)".
  `new-domain.md`: "Verify compilation: `bash scripts/build-and-test.sh --no-unit --no-integration`". `autopilot.md`:
  `./mvnw` leaves the list of scripts. `rules/integration-tests.md` "Key constraints": "never inside the image build of
  `deploy-and-run.sh --from-scratch`, only through `scripts/build-and-test.sh` or `integration-tests/run.sh`".
- 3.14 `rules.md` "Definition of Done": `--sandbox` leaves the command. `run-all-tests.md` and the header of
  `scripts/run-all-tests/run.sh`: "the Testcontainers workaround of `--sandbox` is on by default outside GitHub Actions".
- 3.24 `nav/flows.md`: unit and integration tests run in parallel, deploy and Playwright beside them; the deploy row says
  an image is built only with `--from-scratch`; the first cell of the test-loop row reads "unit and integration tests,
  Playwright". `commands/deploy-and-run.md` line 1, the deploy row of `commands/README.md` and `rules/scripts.md`
  "Scripts" list: the same. `rules/scripts.md` "Never run integration tests via `deploy-and-run.sh`" is renamed "Tests
  and `deploy-and-run.sh`" and says: "`deploy-and-run.sh` runs no tests by default; `--with-tests` runs them through
  `build-and-test.sh`. The image build of `--from-scratch` skips tests and has no Docker socket." `autopilot.md` step 4:
  4a goes, 4b to 4d become 4a to 4c, the references follow ("(see 4b)", "before 4c", "any of 4a or 4c", "two passes"
  goes), and 4c says: "A real Sonar finding brought in by this run is fixed in the same run; one already tracked stays
  out of scope."
- 3.28 `commands/ci.md`, `nav/flows.md`, `commands/README.md`, `rules/scripts.md`, `autopilot.md`, `rules.md` "Definition
  of Done": each list of the default stages becomes "every stage, listed in the header of `scripts/ci/run.sh`".

**6.2 Autopilot and approval**
- 3.3 `autopilot.md`, after "Chain them straight through.": "The approval of step 1 is also the yes that
  `/record-decision` and `/sync-docs` ask for, for this run's own records and corrections; the final report shows them."
- 3.13 `autopilot.md`: the sentence that demands `--reset` before Playwright (it wipes the database volumes) becomes
  "Database state before a Playwright run: `.claude/rules/playwright.md`." `run-all-tests.md` and the header of
  `scripts/run-all-tests/run.sh`: the quoted "Always deploy with a clean database" rule goes; "full verification runs
  start from cleared data" stays.
- 3.15 `autopilot.md`: the marker path becomes "a `PreToolUse:Bash` hook blocks `git commit` and `git push` without a fresh
  commit request from the user"; "two finder lenses (...)" becomes "its finder lenses".
- 3.25 `rules.md` "Approval Rule", first sentence: "**Every action must be approved by the user before execution; the one
  exception is writing the plan into an existing task file.**" After "never present a plan only in chat.": "A new task
  file goes through `/new-task`." `rules/backlog-tasks.md` "Closing a task" opens: "When a task in `backlog/tasks/` is
  resolved (the fix is implemented and verified) and closing it is approved, as part of the approved plan or asked
  separately, close it in one operation; until then the report names it as waiting to be closed." The first bullet keeps
  only "Move the file to `backlog/completed/tasks/`."
- 3.26 `autopilot.md`: `scripts/CLAUDE.md` becomes `.claude/rules/scripts.md`; "rebuilds its container via `docker
  build`/`COPY . .`" becomes "copies the working tree into its container". The comment of
  `scripts/build-and-test/run.sh` about pruning loses "see scripts/CLAUDE.md".

**6.3 Layers and reference facts**
- 3.2 `new-domain.md`, section "SPI integration": "## Domain access. The UI never injects a `*Port`
  (`ArchitectureRulesTest`): view, overlay and handlers call a service of `marketplace-orchestrator`, which composes the
  ports; a new use case adds its service there (`.claude/rules/marketplace-orchestrator.md`)."
  `rules/marketplace-app.md`: "Use `ComponentFactory<T>` for an optional bean, one that exists only with its starter; never
  for a domain `*Port`, the UI calls `marketplace-orchestrator`." `CLAUDE.md` guideline 2, the bullet on composing Ports:
  "`marketplace-app` calls no domain `*Port` (`ArchitectureRulesTest`): every domain call, composed or single, goes
  through `marketplace-orchestrator`." Guideline 3: "The UI layer must not call Repositories directly; it reaches a
  domain as guideline 2 says." `rules/marketplace-orchestrator.md`, the end of the first paragraph: "`marketplace-app`
  calls no domain `*Port` itself." `ArchitectureRulesTest`, message of `ui_must_not_call_repositories_directly`: "goes
  through marketplace-orchestrator" instead of "must go through a *Port". `marketplace-app/DECISIONS.md` ADR-033 (a name
  drifted, the decision holds: fixed in place with `Verified`): title "Optional UI beans are obtained through
  `ComponentFactory<T>`, never `@ConditionalOnBean` on the component class", and its quote of the rule follows.
- 3.19 `rules/platform-commons.md`: "same module as the port interface" becomes "in the starter that owns the domain
  (`platform-commons` holds only the interface)", inside the embed markers.
- 3.27 `new-domain.md`, section "Reference implementations" (the same list `marketplace-app.md` keeps) becomes
  "`.claude/rules/marketplace-app.md`, section "Reference Implementations"."; there "afterSave" becomes "proceed()".
- Beside 3.27, `new-domain.md`, overlay rules, the lines on `switchToEdit`, `afterSave` and `doCancel` become:
  "`switchToEdit` → `session = session.toEdit(); switchTo()` (never `launchSession`)"; "`proceed()` runs after a
  successful save: EDIT puts the saved entity into the session, CREATE calls `closeToList()`"; "`afterDiscard()` goes back
  to View or calls `closeToList()`; `doCancel()` of the base class calls `discardChanges()` before it". View handler:
  "Implements: `buildPrimaryContent()`, `buildHeaderActions()`". `marketplace-app.md` "discardChanges()": "`doCancel()` of
  `AbstractEntityOverlay` calls it before `afterDiscard()`; an overlay that leaves a form any other way, such as a section
  switch, calls it first:".
- 3.29 `skills/infra-doc-standards/SKILL.md`, both sample headers: "Full local deploy -- reuses the shared jar (no Docker
  image by default), starts all services on port 8081."; the `.bat` sample's bare call "build and start, no image".
- 3.32 `nav/rules-loading.md`: `scripts.md` also matches `docs/api-collections/scripts/` and
  `backlog/research/tools/scripts/`; an unintended match can be another scripts folder, not only a report folder.

**6.4 Agents, records and comments**
- 3.10 `agents/dagu/dagu-analyst.md`: the description and the first section say: if `ci-runner` is not running, report
  that and stop, start nothing (`scripts/ci.sh` triggers a full run). The REST fallback stays for a running container.
  `agents/dagu/README.md` says the same.
- 3.12 `agents/review/deep-review-orchestrator.md` step 9: find the task file that collects deferred review findings;
  prepare one entry per finding (file and line, claim, failure scenario) and one block of run data for the current task's
  `## Operational notes`; no file names, numbers or file contents. Hard limit 1 and the result template follow.
  `commands/deep-review.md`: the first paragraph and step 5 ask once to append the entries, the final report line becomes
  "Prepared entries".
  `autopilot.md` step 3 follows. ADR-002 (`.claude`) changes through `/record-decision`: entries instead of a new task
  file, and three lenses instead of two.
- 3.16 `rules/comments-and-docs.md`: "keeps its own append-only historical character" becomes "follows
  `.claude/rules/adr.md` (a record is edited in place, with a `History` line)".
- 3.17 `rules.md`, comment rule: "The file and function headers that `infra-doc-standards` requires are the one exception
  to the one-line limit; the ban on task numbers holds for them too." Javadoc stays under the rule.
- 3.18 `commands/new-task.md`: "(`Read` it first: on a `Write` the path rule loads only afterwards)".

**6.5 Proof and records**
- Searches over `*.md`, `*.sh` and `*.java` only that now find nothing: "synchron" in `.claude/commands`,
  `<folder>/CLAUDE.md` in `.claude` and `scripts`, raw `mvn` commands in `.claude/rules` and `.claude/commands`, the old
  marker path, `UserFormOverlayModeHandler`.
- The three `check-*.sh` list scripts of `.claude/nav/scripts/`, `bash -n` on the two scripts,
  `build-and-test.sh --unit-test ArchitectureRulesTest --no-integration --skip-vaadin`, the ADR index regenerated, then
  `docs/architecture/architecture-doc.sh --no-screenshot` and the freshness check.
- No integration or browser run: no product code changes and one test message. The two changed agents act only in a new
  session, so they are not proven here; the closing `/deep-review` runs the review agent.
- Edits by a `haiku` agent from the texts above; the two records, the checks and the map in the main thread. No commit.

### Step 6 records (reviewed by `plan-approval-reviewer`: 8 findings, all applied; approved and applied 2026-12-28)
1. ADR-002 (`.claude`) through `/record-decision change`; `Changed` and `Verified` 2026-12-28:
   - item 1: "with 4 scope modes: ... or the whole repo" becomes "with selectable scopes, from the current uncommitted
     changes to the whole repo (listed in the agent's own input table)";
   - item 2 opens: "Three reviewer lenses run by default: `solid-reviewer` (SRP/ISP/DIP/LSP), `dry-kiss-yagni-reviewer`
     (the text in parentheses stays) and `precedent-reviewer` (this project's own rules and recorded decisions). A
     further lens runs only when the dispatch names it." The rest of the item stays;
   - item 4: "every candidate gets a fresh, independent verification subagent" becomes "candidates are grouped by file
     and each group gets a fresh, independent verification subagent";
   - item 5: "writing a new `backlog/tasks/*.md` file" becomes "adding an entry to the standing list of deferred review
     findings"; "the exact payload/content" becomes "the exact payload or entry"; "presenting the prepared issue file
     to the user before writing it" becomes "presenting the prepared entry to the user before appending it";
   - rejected alternatives: "write the backlog issue file directly ... before the file lands" becomes "write the backlog
     entry directly ... before the entry lands"; new: "A new task file per finding: it scatters oversized findings across
     many one-off files instead of one list that can be triaged.";
   - History: "2026-12-28: was two reviewer lenses, one verifier per candidate and a new `backlog/tasks/*.md` file
     prepared per finding; now three default lenses (`precedent-reviewer` added), one verifier per file group and an
     entry prepared for the standing list of deferred findings; reason for the last: a task file per finding scatters
     oversized findings instead of keeping one list to triage".
2. ADR-005 (`.claude`), a drifted fact: "does not measure and files every finding as its own task" becomes "does not
   measure and only prepares an entry per finding for the standing list of deferred findings"; `Verified` 2026-12-28.
3. `ArchitectureRulesTest`: the applied edit lost the space after the dash ("directly —see"); the `haiku` agent that
   applied it puts it back. No second test run: only a space inside a message.
4. Then: the ADR index regenerated (no map rebuild: the map keeps of a record only its number, status, title and use
   count), node 6 and "Resume here" updated, `git add`.

## Step 7 plan

Checked 2026-12-28 against the current files. Three batches, each approved on its own.

| ID | State today | Decision |
|---|---|---|
| 3.7 | True: a command that only names such a path is blocked too; the three files to read are 54.9k characters | Fire on a run of a script under the root `scripts/` only (7.1) |
| 3.8 | True: `CLAUDE.md` 12.5k + `rules.md` 27.4k = 39.9k characters; the moves by file type were made in improvement-265, what is left is wording | Tighten `rules.md` (7.3) |
| 3.9 | True: every Haiku dispatch is `general-purpose` or unnamed and loads both files | One agent with `omitClaudeMd: true` (7.1) |
| 3.20 | True, smaller: the list is 20.7k of 32.7k characters; all orchestrator types have a class comment | Own batch (7.2) |
| 3.30 | True, 5 blocks: three in the three review lenses, two in the starter rules; one block of the doc-standards skills stays (each copy names its own rule) | Fix (7.1) |

### Batch 7.1 (approved and applied 2026-12-28)

Reviewed by `plan-approval-reviewer` on 2026-12-28: 13 findings, all accepted and written in below.

Who does it: `haiku` applies the text edits; the main thread puts the hook line in with a script (retyped JSON
escaping breaks easily) and runs the checks.

**A. Script gate**, `.claude/settings.json`, the `PreToolUse:Bash` hook that names `scripts-rules`. The pattern
`scripts/[A-Za-z0-9_./-]+\.sh` becomes the two alternatives below (`P` written out in the file, a single quote written
as `'\''`); nothing else in the hook changes, the three files to read stay (owner decision of improvement-265).

```
P  = (\./|\.\./|/app/|(\\")?\$\{?[A-Za-z_]+\}?(\\")?/)*scripts/[A-Za-z0-9_./-]+\.sh
1) (^|\\n|[^A-Za-z0-9_.-])(bash|sh|source)( +-[A-Za-z]+)* +(\\"|')?P
2) (^|;|&|\||\(|\\n)[[:space:]]*([A-Za-z_][A-Za-z0-9_]*=[^ ]* +)*((nohup|exec|time|timeout +[0-9a-z]+|sudo|env|do|then|else|\.) +)*P
```

Samples, `S` = `scripts`. Must be blocked (28): `bash S/build-and-test.sh --unit`, `cd /app && bash S/ci.sh`,
`bash /app/S/sonar.sh`, `./S/sonar.sh`, `S/playwright.sh e2e`, `bash -x S/ci/run.sh`, `sh S/a.sh`, `source S/utils/x.sh`,
`bash S/activity-monitor.sh -- bash S/deploy-and-run.sh`, `nohup bash S/ci.sh &`, `timeout 600 bash S/ci.sh`,
`A=1 S/sonar.sh`, a second line that runs `S/sonar.sh` or `bash S/sonar.sh`, `bash "S/sonar.sh"`,
`bash -c "bash S/sonar.sh"`, `bash "$REPO/S/sonar.sh"`, `ls; (./S/sonar.sh)`, `x | S/a.sh`, `bash 'S/ci.sh'`,
`bash "$ROOT"/S/ci.sh`, `bash ../S/ci.sh`, `. S/utils/x.sh`, `for i in 1; do ./S/ci.sh; done`, `sudo ./S/ci.sh`,
`if true; then S/ci.sh; fi`, `env A=1 bash S/ci.sh`, `bash "${ROOT}/S/ci.sh"`. Must pass (15): `grep -rn foo S/ci/run.sh`,
`cat S/sonar.sh`, `git add S/sonar.sh`, `ls S/sonar.sh`, `sed -n 1,9p S/ci/run.sh`, `wc -c S/a.sh`,
`shellcheck S/a.sh`, `git diff -- S/a.sh`, `git diff . S/a.sh`, `grep -rn foo . S/a.sh`, a run of a script under
`.claude/nav/S/` (with and without `-x`) or `docs/architecture/S/` (also with `/app/`), `bash integration-tests/run.sh`.
Tried on the new pattern: all as written; the old one passes only 1 of the 15. A search whose text is itself a run line
is still blocked. A run of a script under `docs/` or `.claude/` no longer asks for the three files.

**B. New agent** `.claude/agents/worker/haiku-worker.md` (`omitClaudeMd` needs Claude Code 2.1.271, installed 2.1.358):

```
---
name: haiku-worker
description: Does one fully specified task on haiku without the project's CLAUDE.md files in its context -- applies given edits, checks given claims or files, or reads and reports. Dispatched with a self-contained prompt; it decides nothing.
model: haiku
omitClaudeMd: true
disallowedTools: Agent
---

You do exactly the task your prompt describes; the prompt carries everything you need.

- Change only what the prompt names, with the exact text it gives. Where the prompt does not match what you find, stop at that item and report it.
- Stage with `git add` every repository file you changed. Do not commit or push.
- Write repository content in English.
- Report what you did or found, and what you did not, in the form the prompt asks for.
```

With it: `.claude/agents/worker/README.md` (what it is, how it is dispatched), a row in `.claude/agents/README.md`, a
row in the custom subagents table of `.claude/nav/flows.md`, and in `.claude/agents/review/README.md` "its own ad hoc
`general-purpose` subagents (not named files in this directory...)" becomes "`haiku-worker` subagents (not in this
directory...)". It is used where Haiku is dispatched today:
- `.claude/rules.md`, Haiku rule: "prefer dispatching it to a Haiku-model `Agent` call" becomes "prefer dispatching it
  to the `haiku-worker` agent"; in "How to apply" `model: "haiku"` becomes `subagent_type: "haiku-worker"`, and
  "(a fresh agent has no conversation context)" becomes "(it has no conversation context and none of the `CLAUDE.md`
  files)".
- `deep-review-orchestrator.md`: in step 4 `subagent_type: "general-purpose"`, `model: "haiku"` becomes
  `subagent_type: "haiku-worker"`; the report line `(model: "haiku")` becomes `(haiku-worker)`.
- `sync-docs.md` (Step 3 item 2, Step A3 item 2), `plan-approval-reviewer.md` ("Reading and judging"),
  `deep-researcher.md` (sub-agents): `model: "haiku"` becomes `subagent_type: "haiku-worker"`.

**C. Repeated text**
- The rules shared by the three default review lenses get one home, the coordinator, which already passes shared rules
  into every lens prompt. No new skill. In `deep-review-orchestrator.md` step 3, after the two verbatim paragraphs, "For
  the three default lenses, also this one":
  > The scope is the file set, or for a diff the files the diff changes that still exist. Read every file of the scope
  > from the working tree, for a diff not only the hunks, and for a diff report only what it introduces or changes.
  > `inspected.read` lists only files of the scope you opened, each path exactly as this prompt gives it; files outside
  > the scope you open to confirm a finding (rules, decisions, call sites) are not listed. Every other file of the scope
  > goes in `not_read` with its reason. `"findings": []` is a valid, expected result when nothing passes your rules.
- `solid-reviewer`, `dry-kiss-yagni-reviewer`, `precedent-reviewer` lose: the "## Input" section, the first paragraph
  under "## Flag only" (the coordinator passes it already; the heading becomes "## Do not flag"), and the two output
  bullets on `inspected.read` and `"findings": []`.
- `contact-`, `feedback-` and `promotion-spring-boot-starter.md`: the bullet loses its first half, "No Maven
  dependency on any sibling starter (...)" (each starter's `pom.xml` enforces it); the rest of each bullet stays.
- `feedback-spring-boot-starter.md`, last bullet: "Split out as its own bounded context for the reason
  `contact-spring-boot-starter` is (`.claude/rules/contact-spring-boot-starter.md`), not folded into
  `provider-profile-spring-boot-starter`/`advertisement-spring-boot-starter`."

**D. Models (4.5).** `sonar-analyst.md`: `model: inherit` becomes `model: haiku`, and it gets `omitClaudeMd: true` (it
only reads server data). `dagu-analyst` stays as it is: it can edit the pipeline and start or cancel runs. Not done:
the verification of `/deep-review` stays on `haiku` (no false verdict of it is on record here, `sonnet` costs more),
and no agent is pinned to `opus` (the session's model is the owner's choice).

**E. CI section of `.claude/rules/scripts.md`** (11.2k characters that repeat `scripts/ci/README.md`, the header of
`scripts/ci/run.sh` and `ci.yaml`), the whole section becomes:

```
## Local CI Runner (isolated, parameterized, Dagu-backed)

What it is, how a run flows, what it isolates and how to watch it: `scripts/ci/README.md`. Every flag: the header of
`scripts/ci/run.sh`. Stage order and the volumes of each stage: `scripts/ci/dagu/ci.yaml`.

- `bash scripts/ci.sh` starts a run and returns once Dagu has registered it; follow it in Dagu's UI
  (`http://localhost:8082`) or with `python3 -u scripts/ci/dagu-rest-run-monitor.py`.
- To block on a run with a live step list: `bash scripts/activity-monitor.sh -- bash scripts/ci.sh --foreground`. Use
  `--foreground` with Monitor and `tee` only when one blocking call with a definite end is needed; `--no-docs` keeps it
  short when the result of one stage is what matters.
- A run started from the Dagu UI does not copy the working tree into the CI container; it runs what `bash scripts/ci.sh`
  last copied.
- One `ci.sh` call runs at a time: a second is refused while the first is preparing and while a DAG run is active.
```

With it: the header of `scripts/ci/dagu-rest-run-monitor.py` points to `scripts/ci/README.md` "Live status, logs, and
run history" instead of that section; in node 11 of this task "and the flag lists of `.claude/rules/scripts.md` and
`scripts/ci/README.md`" becomes "and `scripts/ci/README.md` where it names the stages".

**Proof of 7.1:** the samples against the edited `settings.json`; one trivial question to `haiku-worker` and to a
`general-purpose` `haiku` agent (does it have `CLAUDE.md`, tokens of each); every sentence removed from the lenses
found in the coordinator; `check-flows-completeness.sh`, `check-hardcoded-counts.sh`, `check-module-lists.sh`; a search
that no dispatch site still says `model: "haiku"`; the architecture map generated once (rules and commands are its
inputs), about 12 minutes. In a new session: a run of a root script is blocked before the three files are read, and a
search in it passes; 7.1 is not marked done before that.

### Batch 7.2 (own approval): 3.20 and the orchestrator part of 4.4

Written, reviewed, approved and done 2026-12-28. The owner asked for a class list that is not kept by hand: the list
is printed from the code. `plan-approval-reviewer` did 6 of 6 checks and returned 13 findings; all are in the text
below.

**Measured.** 68 types in the module, each with a class comment. "What it owns" is 20.7k of 32.5k characters. The file
misses 2 types (`AdvertisementOwnerDeletedException`, `StorageOrphanWarning`) and calls `actorId` of
`ProviderProfileSaveService.save` "audit-only" while the method also authorizes with it. The script below, run from the
scratchpad, ends on each of the 19 modules with sources in 0 to 7 s; it prints the 68 types (12.8k characters), the 7
forwarder SPIs with the implementors and users of the hand-written table, and the 21 SPIs of `platform-commons`.

**Not chosen.** A hook that adds the listing when a module file is read: it loads it on every touch. A generated file
in git: stale between runs.

**A. Script**
1. New `scripts/utils/javadoc-purpose.sh`: `javadoc_purpose_for`, moved with its body unchanged out of
   `docs/architecture/scripts/model/code-signals.sh`, so the map and the listing read a comment the same way. Above the
   function:

```bash
# shellcheck shell=bash
# ── Header ──────────────────────────────────────────────────────
# Description: Reads the class comment of a Java file: the Javadoc above the type declaration as one line, markup
#   stripped.
# Usage: source scripts/utils/javadoc-purpose.sh, then javadoc_purpose_for <java-file>.
# Uses: bash, awk.
# Env: None.
# Input: the Java file given to the function.
# Outputs: the comment text on stdout, nothing when the type has none.
# Returns: (via javadoc_purpose_for) the status of awk.
# ─────────────────────────────────────────────────────────────────

#######################################
# Prints the Javadoc text above the first type declaration of a file.
# Arguments: $1 - the Java file.
# Outputs: the text on one line; nothing when the type has no Javadoc.
# Returns: the status of awk.
#######################################
```

   In `code-signals.sh` the function and its comment are replaced by
   `source "$REPO_ROOT/scripts/utils/javadoc-purpose.sh"`; its header's "Uses:" gains
   `scripts/utils/javadoc-purpose.sh (sourced)` and its "Outputs:" no longer names `javadoc_purpose_for`.
2. New `.claude/nav/scripts/list-classes.sh`:

```bash
#!/usr/bin/env bash
# ── Header ──────────────────────────────────────────────────────
# Description: Prints every type of one Java module with its class comment, read from the sources on each run and
#   grouped by package; under an interface of a spi package also the classes of any module that implement it and
#   those that hold it.
# Usage: bash .claude/nav/scripts/list-classes.sh <module>
# Uses: bash, find, grep, sed, sort, paste, basename, dirname, scripts/utils/javadoc-purpose.sh (sourced).
# Env: None.
# Input: <module>/src/main/java, and for the interfaces of its spi packages every */src/main/java.
# Outputs: the listing on stdout; the usage line on stderr.
# Returns: 0 = printed, 2 = no module given or it has no src/main/java, else the status of the failed command.
# ─────────────────────────────────────────────────────────────────
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../../.." && pwd)"
source "$REPO_ROOT/scripts/utils/javadoc-purpose.sh"

MODULE="${1:-}"
SRC="$REPO_ROOT/$MODULE/src/main/java"
if [ -z "$MODULE" ] || [ ! -d "$SRC" ]; then
  echo "Usage: bash .claude/nav/scripts/list-classes.sh <module>" >&2
  exit 2
fi

#######################################
# Names of the classes of any module that have a line matching a pattern.
# Globals: MENTIONS (read).
# Arguments: $1 - an extended regular expression.
# Outputs: the names on one line, space separated; an empty line when none.
# Returns: 0 also when nothing matches, 1 when the search fails.
#######################################
classes_matching() {
  { grep -E "$1" <<< "$MENTIONS" || [ $? -eq 1 ]; } | sed 's#:.*##; s#.*/##; s#\.java$##' | sort -u | paste -sd' ' -
}

FILES="$(find "$SRC" -name '*.java' ! -name 'package-info.java' | sort)"
SPI_NAMES="$(sed -nE 's#.*/spi/([^/]+)\.java$#\1#p' <<< "$FILES" | paste -sd'|' -)"
MENTIONS=""
if [ -n "$SPI_NAMES" ]; then
  MENTIONS="$(grep -rE --include='*.java' "\b($SPI_NAMES)\b" "$REPO_ROOT"/*/src/main/java)"
fi
last_dir=""
while IFS= read -r file; do
  path="${file#"$SRC"/}"
  dir="${path%/*}"
  name="$(basename "$file" .java)"
  [ "$dir" = "$last_dir" ] || { printf '\n%s\n' "${dir//\//.}"; last_dir="$dir"; }
  purpose="$(javadoc_purpose_for "$file")"
  printf -- '- %s — %s\n' "$name" "$purpose"
  if [[ "$dir" == */spi ]] && grep -qE "\binterface $name\b" "$file"; then
    impls="$(classes_matching "implements [^{]*\b$name\b")"
    users="$(classes_matching "(ComponentFactory|List)<[[:space:]]*$name[[:space:]]*>|\b$name +[a-z][A-Za-z0-9_]* *[;,)=]")"
    printf '    implemented by: %s; used by: %s\n' "$impls" "$users"
  fi
done <<< "$FILES"
```

3. `.claude/nav/scripts/README.md`: the first paragraph becomes "The code of the navigation layer: what builds and
   checks its files, and what prints from the sources on demand what no file stores. What the files are and how they are
   used: [`.claude/nav/README.md`](../README.md)."; among the entry points
   `bash .claude/nav/scripts/list-classes.sh <module>`; in the diagram
   `RF[".claude/rules/marketplace-orchestrator.md"] --> LC[list-classes.sh]`.
4. `.claude/nav/README.md`: "plus the scripts that generate and verify them" becomes "plus the scripts of the layer".

**B. `.claude/rules/marketplace-orchestrator.md`**
1. "What it owns": the class list and the paragraph on `org.ost.orchestrator.spi` go. In the first paragraph
   "`*Hook` SPI implementations live in `org.ost.orchestrator.spi`, listed separately below" becomes "`*Hook` SPI
   implementations and the forwarder SPIs live in `org.ost.orchestrator.spi`". After it:
   > What each class does is its class comment; no list of classes is kept here. Before adding a class or looking for
   > one, print the list from the code, with the implementors and users of every interface of `spi`:
   >
   >     bash .claude/nav/scripts/list-classes.sh marketplace-orchestrator
   >
   > Without a shell, search this module's sources for the class comments and every module for `implements <Interface>`.
2. "Forwarder SPI pattern": "Seven so far:" and the table go; "None of these seven live in" becomes "None of them lives
   in"; "Each implementor of the rows above sits in the package of the class that owns its resource (the table's
   Implementor column names it), not necessarily `spi/`" becomes "An implementor sits in the package of the class that
   owns the resource, not necessarily `spi/`".
3. "Key constraints", the bullet on Hook implementations: "see the "Forwarder SPI pattern" section above for the full
   list" loses "for the full list".
4. "Key constraints" gets two bullets (rules across classes, now only in the list):
   > - **A write that changes what visitors are served reports it.** A service that writes an advertisement, its
   >   gallery, a provider profile or a user's profile calls `PublicContentCacheInvalidator.changed(...)` and knows no
   >   cache.
   > - **Single-line text is stripped before the port.** A name, a title, a label and a pasted video address go through
   >   `TextNormalizationUtil`; a password, multi-line text, the e-mail address and a field with a strict pattern stay
   >   as typed.

**C. Facts that only the list had, one line each in the code**
- `ProviderProfileSaveService.save`, new: `/** Creates or updates a profile as {@code actorId}; {@code targetUserId}
  names the owner of a new one only and differs from the actor when an administrator saves another user's profile. */`
- `ContactAccessService.resolveContact`: `/** A provider profile's own contact, or an advertisement's owner's
  provider-profile contact, readable without signing in; any other entity type is rejected. */`
- `AuditQueryService.getSnapshotContent`: `/** A privileged user reads any snapshot of the entity, and another entity's
  reads as absent; anyone else gets {@code AccessDeniedException} for one outside their own visible activity of the
  entity. */`
- `RateLimiterFactory`: `/** Hands out the limiters of the application, over the counter of the installed
  {@link CounterPort} or else the memory of the instance; the adapters get one here because they may not use a port. */`
- `SignInClientLookupService`: `/** Wraps {@link SignInClientPort} so the consent page reads who asks for access
  without holding the port; an absent sign-in server gives an empty answer. */`
- `AdvertisementMediaService`: `/** Adds, lists and removes an advertisement's photos and video links for REST callers
  with the same rules as the gallery in the edit form, and records every change on the advertisement's history. */`

**D. Forwarder interface comments** lose "implemented by / called by" (the script prints it) and become one line:
- `CredentialScopeHook`: "Tells whether the current request is carried by a delegated access pass, which holds no role
  rights, and whether it came through the REST API with a pass or a key; the adapter that authenticates it grants the
  authorities named here."
- `CurrentUserChangeHook`: "Told that an account's name, role or saved language was written, or that the account was
  deleted, so the UI shell reads again whatever it remembered about it."
- `CurrentUserHook`: "Resolves the authenticated user and their stored locale for the current request."
- `SessionActorHook`: "Returns the ID of the actor performing the current request, read from the UI shell's session."
- `SettingsChangeHook`: "Receives a user's settings changes, so the UI can apply the new page size to that user's open
  pagination bars."
- `UiLocaleHook`: "Returns the language of the Vaadin UI session on a UI thread, and empty on any other thread such as
  REST API calls."

**E. Other hand lists and pointers to the removed text**
1. `.claude/rules/marketplace-app.md`, the `spi/` bullet (its own hand list of implementors) becomes:
   > - `spi/` — thin, dedicated forwarders over a UI-shell resource, one interface for each resource, implementing
   >   forwarder SPIs that `marketplace-orchestrator` declares. A class that already owns the resource implements its
   >   interface in its own package instead. Who implements which:
   >   `bash .claude/nav/scripts/list-classes.sh marketplace-orchestrator`; the pattern:
   >   `.claude/rules/marketplace-orchestrator.md`, "Forwarder SPI pattern".
2. `.claude/rules/platform-commons.md`, three places: "for the forwarder SPIs listed in" becomes "for the forwarder
   SPIs described in"; "(table in `.claude/rules/marketplace-orchestrator.md`)", in the `*Hook` table row and in "Hook
   Implementation", becomes "(`.claude/rules/marketplace-orchestrator.md`, "Forwarder SPI pattern")".
3. `marketplace-orchestrator/README.md`: the section "Key classes" (a hand table restating class comments, the shape
   `module-readme-standards` replaced) goes; "What it provides" gets the bullet "Each class says what it does in its
   class comment: `bash .claude/nav/scripts/list-classes.sh marketplace-orchestrator` prints them."

**F. Record**: one record in `.claude/DECISIONS.md` through `/record-decision` (class lists are printed from the code,
not written by hand; rejected: the hook, the generated file); its text is shown before writing.

**Dropped with no new home**: why `ContactAccessService` is not split into read and save classes; that a consumer takes
a public content cache by its generic type. Everything else of the lists is already in a comment, the code, a port's
comment or `CLAUDE.md`.

**Who and proof**: `haiku-worker` applies A to E from this text. The main thread then checks: the script gives 68 types,
none empty, and the 7 interfaces as in the old table; every module runs to the end; no argument exits 2; `bash -n` and,
by hand inside `ci-runner`, ShellCheck on both scripts (not added to CI: owner decision on finding 2.21); `build-and-test.sh --no-unit --no-integration --skip-vaadin`
(only comments changed); the list checks of `.claude/nav/scripts/`; the architecture map generated once, its diff
holding only the new scripts, the changed comments, rules and READMEs. No commit.

### Batch 7.2, the rest (own approval): F and two fixes found while doing A to E

Written, reviewed, approved and done 2026-12-28. `plan-approval-reviewer` did 6 of 6 checks and returned 5 findings,
all taken: the record claimed too much, it did not say how it stands to the rules files that point to the map, and the
staging order, the task file updates and the agent were missing.

1. `haiku-worker`, two replacements. `.claude/nav/scripts/list-classes.sh`: `$name[[:space:]]` becomes
   `${name}[[:space:]]`, behaviour unchanged (ShellCheck SC1087, error severity).
   `.claude/rules/marketplace-orchestrator.md`: "None of them lives in `platform-commons`" becomes "No forwarder SPI
   lives in `platform-commons`".
2. Main thread: the record below in `.claude/DECISIONS.md` through `/record-decision`, `ADR-008 (.claude)` added to
   `adrs_referenced`, the ADR index regenerated.

```markdown
## ADR-008: The orchestrator's classes are listed from its sources on demand, not by hand

**Status:** Accepted

**Applied:** 1

**Context:** The rules file and the README of `marketplace-orchestrator` listed its classes by hand, each with a description. Every new class needed a second entry; classes went missing and a description contradicted the code, while each class already said what it does in its own comment. Some starter rules files point to the architecture map instead of a list, but its module entry names only services, entities and contracts, not every type.

**Decision:** `marketplace-orchestrator` keeps no hand-written list of its classes: what a class does is its class comment. `.claude/nav/scripts/list-classes.sh <module>` prints a module's classes with their comments, and under an interface of a `spi` package its implementors and users; it stores nothing, and reads a comment through the same function as the architecture map. The rules file keeps what spans several classes: constraints and patterns.

Not yet done: other rules files and module READMEs still list classes by hand. The rules files that point to the architecture map keep doing so.

**Consequences:** The list enters an agent's context only when the script is run; an agent without a shell searches the sources.

**Rejected alternatives:** A hook that adds the listing whenever a module file is read (loads it on every touch). A listing file of its own generated into the repository (stale between runs).
```

3. Proof: ShellCheck of the script again inside `ci-runner`; its listing of the orchestrator unchanged.
4. The architecture map generated once; its diff reviewed.
5. This file: node 7.2 and node 7 marked, "Resume here" and the operational notes updated.
6. `git add` of everything, the generated files included. No commit.

### Batch 7.3 (own approval): 3.8 and 4.3

Written and reviewed 2026-12-28, not yet approved. `plan-approval-reviewer` returned 8 findings: 7 applied here (the
`query-lib` one in node 14.2), 1 rejected (no checks table: the plan shown had one, the reviewer is not given it).

**Why.** `.claude/rules.md` is read by every session and most agents: 366 lines, 27 263 characters (39 633 with
`CLAUDE.md`). Much of it says one thing twice or explains why. A shorter text costs less and its rules are easier to
follow.

**Goal** (confirmed 2026-11-13 in improvement-248; goes under `## Tighten goal` when the run starts): Claude follows
every requirement as well as before or better, and the file takes far less context. Removed: repetition, incident
retellings, emphasis for strength, explanations of what Claude already knows, facts owned by another file. No change to
what an instruction requires. Section titles that another file or a hook quotes stay word for word; the commit
prohibition and the Approval Rule keep their exact strength; target 200 lines, or a report of why not; a rule that a
hook or script could enforce is flagged, not moved.

| Part of the file | Lines now | What goes | Lines after, estimate |
|---|---|---|---|
| Re-reading the rules | 37 | one sentence written twice; reasons longer than one clause | 20 |
| One fact, one canonical home | 32 | the two principles explained twice | 18 |
| "NEVER commit" and "Git Workflow" | 21 | commit and `git add` are ruled in both; merged under "NEVER commit", the "Git Workflow" title is quoted nowhere | 12 |
| Code quality, code comments | 27 | emphasis, "has happened repeatedly", restatements | 18 |
| Haiku agent | 21 | the "Why" paragraph, the flow told again | 11 |
| Approval Rule | 104 | what counts as approval is told in four paragraphs, becomes one list; the example shortened | 70 |
| Reports and reviews | 37 | reasons; what `backlog-tasks.md` already owns | 22 |
| Investigation and review discipline | 50 | the explanation after each rule | 30 |
| Module imports, language, tests, done, interruption, errors | 37 | small wording | 31 |
| Total | 366 | | about 230 |

The 200-line target is most likely not reached: what remains after removing repeats and reasons are requirements.
Moving parts to other files is not part of this run (improvement-265 moved what belongs to file types); several of the
remaining rules apply when no file is opened (a report, a review), so a path-scoped file would not load.

**Steps.** Run as `/tighten-ai .claude/rules.md task 285`, main thread writes the text.
1. Audit: `claude -p "/doctor prompt-audit .claude/rules.md" --model sonnet --permission-mode dontAsk
   --output-format json`, report to the scratchpad, every finding checked against the files it names.
2. No new research: improvement-248 "Tighten research result (root CLAUDE.md)" with its "The earlier rules-file
   research" is reused (an imported file loads with its importer).
3. Written into this task: the new text, the coverage table, what changed into what, the benefit against the goal, the
   measures before and after, and each corrected fact with its evidence. A scratchpad copy only feeds the checks.
4. Checks: a read-only `sonnet` agent gets old, new, table and the repository rules R1 to R7 of improvement-248; shell
   checks search the new text for every title and label another file quotes (for one, "Atomic unit first" in four
   skills, "Plan review on request" in `/review-plan`) and for the patterns of R2 to R4.
5. Behaviour probes, `claude -p --model sonnet` in two scratchpad copies (old file, new file): closed-book, plus one
   open-book probe for every fact that became a pointer; two runs each. The requirement to show the operational block
   in the chat report stays in `rules.md`, `backlog-tasks.md` does not hold it. Reported as "no loss found".
6. Show the new text and ask whether to write it. `.claude/rules.md` changes only after that separate yes.
7. After writing: the audit again, the list checks, this file, a line in improvement-248 that the run was done here,
   `git add`. No commit.

The report on the line target also names procedures that could later move into a command ("Plan review on request"
into `/review-plan`); none moves in this run.

Later nodes edit the same file: 8 (approval hook, automatic `git add`), 9 (the rule on tests after a bug fix). They
change the shortened text, no conflict. `CLAUDE.md` is not touched.

### Batch 7.3 run (2026-12-29): done and committed

**Measures.**

| | Old | New |
|---|---|---|
| Lines | 366 | 243 |
| Characters | 27263 | 17504 |
| Checklist items met, of 13 (item 9 does not apply to an always-loaded file) | 5 | 10 |
| Named paths and commands that do not exist | 0 | 0 |

Not met after: item 3 (two conflicts wait for the owner), 10 (some paragraphs over 3 lines), 12 (the hard limits sit in
several sections). The 200-line target is not reached: what is left are requirements, and moving parts to other files
is not part of this step.

**Benefit against the goal.** 9759 characters less, roughly 2500 tokens (4 characters a token), in
every session and every agent that loads `CLAUDE.md`.

**What changed into what.**
- Reasons, repetitions and incident notes removed; a reason stays as one clause where the rule is not obvious.
- "Git Workflow" merged into "NEVER commit".
- What counts as approval, told in four places, is one list; the details of the checks table sit under its own item.
- Emphasis marks removed from the headings except the commit rule; an opening sentence added.

**Facts corrected.**
1. "and published UI components" removed: no starter has UI code (`CLAUDE.md` guideline 7, no Vaadin in a starter `pom.xml`).
2. "autopilot's step-5 final report": the report is step 6 of `autopilot.md`; no step number now.
3. "the standing Haiku-dispatch rule below": that rule is above.
4. Headline of the failing-test rule said "passes without it", against its own body: now "also fails without it".
5. The plan example lacked the checks table and the approval question the rule requires: both added.
6. The `touch /tmp/marker` example removed: the commit marker is created only by a hook on the user's request.

**Checks.**
- Audit of the old text (`/doctor prompt-audit`, sonnet, 14 findings): findings 1, 2, 3, 4, 5, 12 and 13 are resolved by the
  new text; 7 in its example only; 8 to 11 wait for the owner; 6 is node 9; 14 is already decided. The audit also advises
  against cutting explanations, which help a model apply a rule to a new case.
- Independent review (sonnet, read-only), two passes: 41 and 8 findings, all fixed except the removed emphasis marks,
  kept by plan. The wording fixes after the second pass and the opening sentence were not reviewed again.
- Behaviour probes (sonnet, 3 prompts, old and new text, 2 runs each): no loss found on the probed rules (plan format,
  a directive is not a yes, sub-change plans, deferred findings, final report, closing a task, commit, comments, flaky
  test, Haiku, done, unused field, failed script, re-reading, files before a script run). A first run was invalid:
  copies under `/tmp/claude-0` do not load `CLAUDE.md`; rerun from a temporary folder outside `/tmp`.
- Shell checks: every title other files quote is there; no task or record numbers, no past-state wording.

- Plan review on request (`plan-approval-reviewer`, 2026-12-29): 10 findings, all accepted. In the text: the opening
  sentence no longer lists sections; "search the decision records", "written there if it does not exist yet" and "in the
  code" restored; the example table is a placeholder row; the hook sentence no longer copies `settings.json`; "carries
  one" for comments; dense paragraphs became bullets. In this file: the missing `## Tighten goal` section added. In the
  plan below: what is approved is spelled out, and ADR-004 of `.claude` is pointed at `backlog-tasks.md`. The example
  is not shorter than the old one: it now holds the table and the question the rule requires.

**Write step (approved and done 2026-12-29).**
1. Probes repeated on the final text, 12 valid runs: the same behaviour on every probed rule. One of the two new-text
   runs left `context-loading.md` and `flows.md` out of its five-line answer on when to re-read; the other run and both
   runs with file reading named them.
2. `.claude/rules.md` written, byte for byte the checked draft.
3. The `.claude` record on usage counting now names `.claude/rules/backlog-tasks.md`, stamped `Verified`; index
   regenerated.
4. List checks, command tables check and the check of quoted titles pass.
5. Audit repeated: 14 findings before, 14 after. Of the first 14, findings 1, 2, 3, 4, 5, 12 and 13 are gone. Every
   line the second report quotes was already in the old text, so the shortening did not add them; each would change a
   requirement. Checked against the files: the Definition of Done, `/autopilot` and the comment-header points.

**Left for the owner** (each would change a requirement, so none is in the text).
1. The two-call bullet: no commit gate is left that Claude satisfies itself. The audit proposes: the gate opens only on
   the user's commit request, never create its marker.
2. A design complaint: "offer options, the choice is made from there" against "recommend one, ask only if records and
   quality cannot settle it".
3. "Every action needs approval" covers reading and searching if read literally, and "git add runs automatically" is a
   second exception to "the one exception".
4. `/autopilot` is not named, though it replaces the per-step approvals.

Added by the second audit:
5. The Definition of Done names "the module's `DECISIONS.md`"; eight modules have only a generated one.
6. "Every Definition of Done runs unit and integration": `/autopilot` lets a small change run one layer.
7. "Report, then stop" against `/autopilot`: flag it and keep going unless it blocks.
8. Comment headers that `module-doc-standards` requires (`pom.xml`, Liquibase) and a wrapped one-sentence Javadoc are
   not in the one-line exception.
9. "No direct imports between sibling modules" is wider than its two bullets (starters import `platform-commons`).
10. Re-reading at every command and phase costs about 7,500 tokens each time (the auditor's estimate from size).
11. The audit would limit the Haiku dispatch to work larger than its prompt; a recorded decision chose no size limit.
12. Wording: the emphasis on the script check, "no verdict of your own" as something prose cannot switch off.
13. "`git add` runs automatically" can read as a hook doing it.

**The new text** is `.claude/rules.md`; the old one is `git show 0c3cb37b:.claude/rules.md`.

**Coverage table** (old lines, requirement, lines of the new text):

| Old lines | Requirement | New lines, or why none |
|---|---|---|
| 1-5 | re-read `rules.md` and `CLAUDE.md` at every command or Skill and before each major phase, no exceptions | 4, 6 |
| 5-7 | not before every tool call | 6 |
| 9-10 | a module rule file loads by itself, not re-read before every action | 7, 8 |
| 10-12 | read a module rule file before planning work there | 8, 9 |
| 12-14 | re-read a rule file changed in the session | 10 |
| 16-20 | read the script and Playwright rules before the first run; the script hook; no hook for Playwright | 10, 11, 12, 13 |
| 22-25 | re-read the two nav files for decisions, backlog, choice of command | 14, 16 |
| 25-28 | check the routing table before dispatching a subagent on decision records | 19, 20 |
| 30-34 | every direct script call: check the mechanism table first | 17 |
| 39-42 | every fact in one canonical home, referenced only | 23, 25 |
| 42-44 | a constraint is not a fact | 26 |
| 46-48 | a fact of one unit lives in that unit | 27 |
| 49-53 | a README holds only facts that span units; units first | 30, 31 |
| 55-61 | every commentable format carries comments; JSON goes to the README, never both | 33, 35 |
| 63-68 | skills reference the principles and add only their mechanics | 37, 39 |
| 71-73, 242 | `git commit` only when the user says so | 42 |
| 72, 241 | `git add` after every change | 43 |
| 75-79 | two Bash calls for a hook-gated commit step | 47 |
| 243-248 | review what is staged before every commit, no blind blanket add | 44, 46 |
| 82-83 | quality over small diff, literal scope, precedent | 51 |
| 83-88 | surface adjacent quality issues unasked; look on DTO, entity, interface | 52, 54 |
| 90-92 | clean over minimal or quick | 56 |
| 95-97 | comments one line or none; headers are the one exception | 60, 61 |
| 97-101 | rationale elsewhere; no task number, headers included; first pass | 62, 64, 65 |
| 102-106 | trimmed real facts go to their home first, never deleted | 66, 68 |
| 109-113 | a fully specified change goes to `haiku-worker` by preference | 71, 72 |
| 113-116 | plan first; judgment work stays or goes to a stronger model | 74, 75 |
| 118-127 | dispatch after approval, self-contained, never fork, verify | 77, 79, 80 |
| 130-133 | every action approved; one exception; edits, commands, every dispatch | 83, 84 |
| 134-136 | a corrective action needs its own layers and confirmation | 86, 87 |
| 226-231 | plan in the task file first; new task through `/new-task`; summary; marking done | 89, 90, 91 |
| 138-143 | two layers and checks, in order; plain-language layer | 94, 95 |
| 144-145 | literal template; Topic; Agent | 97, 98, 99 |
| 146-152 | Model and the default | 100, 102 |
| 153-155 | Input, As it was, Result | 103, 105, 107 |
| 157-162 | checks table: own check and review findings; what to check against | 109, 110, 111 |
| 162-164 | investigate unknowns | 114 |
| 164-168 | only sources really checked; not done stated; no new table for a checked patch | 116, 117 |
| 170-178 | plan review on request | 138, 146 |
| 180, 204 | STOP and wait | 148 |
| 182-186 | approval only from a direct answer; explanations are not approval | 151, 153 |
| 188-191 | a directive is not a yes | 155 |
| 193-202 | example of the format (now with the checks table and the question) | 120, 136 |
| 206-214 | the hook only stops re-prompting | 160 |
| 216-219 | each sub-change has its own technical plan and question | 156 |
| 221-224 | a confirmed result approves that fact only | 158 |
| 235-238 | no sibling imports; marketplace only through contracts | 163, 164, 165 |
| 238 | "and published UI components" | removed: no starter has UI code (`CLAUDE.md` guideline 7) |
| 251 | repository content in English | 169 |
| 254 | Playwright coverage after a bug fix | 173 |
| 259-268 | too-large findings: propose, approval, no task file per finding | 178, 181, 183 |
| 271-275 | no file-by-file table; what a report holds | 187, 188 |
| 278-281 | operational block in chat; Coverage line | 191, 193 |
| 284-291 | default effort level; visible UI change never low-risk; state the level | 196, 199, 200 |
| 295-299 | suites green; `/ci` and its stage list | 204, 206 |
| 300-303 | decision recorded; task closed | 208, 210 |
| 306-307 | full stop after an interruption | 213 |
| 310-315 | show error lines; report problems at once | 217, 218 |
| 319-324 | apply the whole standard | 222 |
| 326-329 | no own verdict before independent verification | 224 |
| 331-335 | do the instructed action | 226 |
| 337-342 | data source over rendering | 229 |
| 344-348 | no expensive regeneration after bookkeeping | 231 |
| 350-354 | measure a design complaint, offer options | 233 |
| 356 | check recorded decisions, recommend, ask only on open choices | 235 |
| 358-361 | a failing test after a change is the change's fault (headline corrected) | 240 |
| 363-366 | no workarounds, confirm the cause | 242, 243 |

### Found, not part of this step

The architecture map lists no agent: the generator looks for agent files only at the top of `.claude/agents/`, and all
are in subfolders (`docs/architecture/scripts/generate-architecture-model.sh`, `-maxdepth 1`).

Found while planning 7.2: the "Key classes" tables of the module READMEs are hand-written too (`module-readme-standards`
asks for them); `AdvertisementDisplayEnrichmentService`, `ProviderProfileDisplayEnrichmentService` and
`FeedbackCommentWriteService` have multi-line class comments, against "one line or none".

Node 13, measured over all modules: 11 types print without a comment, 10 of them have one. Two causes in
`javadoc_purpose_for` (`scripts/utils/javadoc-purpose.sh`): `@interface` is not recognised as a declaration, and a
multi-line annotation between the comment and the declaration stops the search. A third is worse: `sealed` is not
recognised either, so `ChangeEntry` gets the comment of its nested `FieldChange`. The architecture map reads comments
through the same function.

Node 14.2: `integration-tests/README.md` lists test classes in a 137-row table, 22 of the 156 test files are not named
in it; `list-classes.sh` reads only `src/main/java`, so it must read test sources first. `query-lib/README.md` still
holds its class list (improvement-226 applied variant A, which keeps it) and `.claude/rules/query-lib.md` points there.
Rules files: the list of improvement-248 item 9. Proposed for 14.2: the four types with no doc comment get one (the
`//` line above `QueryLongField` becomes `/** */`; three tests of `orchestrator/cache`), or a generated list shows
them bare.

## Step 8 plan (revised 2026-12-29 after a plan review, approved)

The approval check asks again unless a reply is clearly a yes, the reminders and repeated steps happen without memory,
and commands meant for the owner do not start by themselves.

**Measured (2026-12-29).**
- The approval pattern accepts any reply that starts with an approval word: `так, але спочатку поясни`,
  `давай ще подумаємо`, `sure, but why?`. In past sessions 735 owner replies opened the gate.
- The whole-reply rule of 8.1 accepts 456 of them; 279 would ask. While a reply is not recognised, every gated action
  asks for its own click.
- `echo scripts/a.sh; docker run alpine` passes the raw-tool block.
- `grep -n x scripts/build-and-test.sh` and `git add scripts/ci.sh` ask for approval, though nothing is run.
- Past Bash commands that write (a count by command text): 760 hold inline python or node code, 280 are direct
  commands, 58 run a script file from `/tmp`.
- `git status` takes 8 s on this mount: no tree comparison around each command.
- Claude never sees the stderr of a hook that exits 0 (Claude Code hooks documentation).
- `check-rule-path-globs.sh` takes 8 s; 10 of the 11 rule files it reports are due to generated report and log folders.

**8.1 Approval gate (3.6, and the false questions found while reviewing step 7).**
- New `.claude/hooks/approval-reply.py` replaces the second `UserPromptSubmit` command. It removes the marker on every
  message and creates it only when the whole reply is an approval word followed by nothing but action verbs from a
  closed list, each with at most 3 following words, with no `?` and no doubt word (але, проте, однак, спочатку,
  спершу, чому, що, чи, не, ні, як, поясни, розкажи, зачекай, стоп, ще, but, why, what, how, wait, not, no, first).
  Must ask: `давай ще подумаємо`, `давай інший варіант`, `давай план`, `давай ревю`, `sure, hold on`, `ok, don't`,
  `так, але спочатку поясни`, `sure, but why?`. Must pass: `так`, `так, виконуй`, `так, виконуй план 7.3`,
  `так, затверджую`, `так, запускай повний сі`, `так, починай з пункту 1`. The verb list is widened from the past
  replies it rejects, never by losing a must-ask sample.
- New `.claude/hooks/bash-write-guard.py`: without the marker a Bash command that writes into the repository asks. It
  splits the command with quotes respected and looks at command position: redirects, `sed -i`, `perl -pi`, `tee`,
  `cp`, `mv`, `rm`, `truncate`, `ln`, `install`, `dd`, `patch`, `find -delete`, `xargs rm`, `curl -o`, `tar -x`,
  `git apply|checkout|switch|restore|reset|clean|stash|rm|mv|revert|merge|rebase|pull`, and write calls in inline
  `python` or `node` code. Targets under `/tmp` and `/dev` do not ask; `cd`, `..` and a variable assigned in the same
  command are resolved. Must pass: `grep -- '->' file`, `grep '<<< FAILURE' log`, `docker rm x`, `ls > /tmp/x 2>&1`,
  `git diff`. It is a reminder, not a security boundary: a separate script that writes is not seen, and its header says
  so. On its own error it asks.
- A Bash command, Write or Edit that writes into the approval marker folders is denied.
- The question for a project script appears only on a real run: the run pattern of the read gate plus
  `playwright/run.sh` and `integration-tests/run.sh`.
- The raw docker/mvn block loses the early exit on any mention of a script and matches at command position with the
  same prefixes (`env`, `timeout`, `sudo`, a new line, parentheses). Blocked: `echo scripts/a.sh; docker run x`,
  `timeout 60 mvn test`, `(docker run x)`; passes: `grep 'docker run' f`.
- The commit gate is not changed: its false match only blocks a search, a looser one could let a commit through.

**8.2 Reminders and automatic steps (3.5, 3.23).** Edits inside `.claude/settings.json`, no new files.
- The Liquibase reminder is returned as added context, one entry for Write and Edit.
- After Write or Edit of a `DECISIONS.md` outside a worktree, `generate-adr-index.sh` runs.
- After Write or Edit of a `.claude/rules/*.md`, `check-rule-path-globs.sh <file>` runs and its findings are returned
  to Claude. The script takes the optional file and lists folders with
  `git ls-files --cached --others --exclude-standard`; its header and `.claude/nav/rules-loading.md` follow.
- `git add` is not automated: it would stage a deliberate temporary break, so `git restore` would bring the broken code
  back, and it would stage temporary files. This part of 3.23 is not done.
- Texts: the index block of `adr.md` and the glob block of `ai-instructions.md` get "A hook runs it after Write or
  Edit; run it yourself after any other change."; the `paths` of `ai-instructions.md` gain `.claude/settings.json` and
  `.claude/hooks/**`.

**8.3 Manual-only commands (3.22).**
- `disable-model-invocation: true` in `docker-clean.md`, `check-architecture-map.md` and `autopilot.md` (it switches
  off per-step approval). Claude runs them only when the owner's message holds `/name` as a separate word with no
  punctuation attached.
- `/sync-docs` stays invocable, since `/autopilot` calls it. The `CLAUDE.md` line becomes: "Run manually, not triggered
  automatically: `/check-architecture-map` before saving changes that can touch the architecture map; `/docker-clean` to
  remove the project's containers. `/sync-docs` runs after significant changes (new module, new SPI, schema changes), by
  hand or by `/autopilot`."

**8.4 Proof and records.**
- Every must-ask and must-pass sample is run against the hooks before wiring, by a temporary script kept out of the
  repository (script tests stay run by hand, the owner's choice in step 2).
- `.claude/hooks/README.md` with a Flow section; `*.py` joins the file pattern of
  `docs/architecture/scripts/model/tooling-dirs.sh`, so the map shows the hooks.
- Wiring through `update-config`. This session shows whether it applies at once; the new-session rule of
  `ai-instructions.md` is corrected to what is seen. The owner opens a new session for the live check, which also shows
  whether a message from an agent or a background task closes the gate.
- One record through `/record-decision`, draft shown first: an approval is a whole reply without doubt; Bash writes get
  a reminder prompt by command form (rejected: comparing the tree, 8 s a call); no automatic `git add`.
- improvement-215: its Bash part is done here, the template requirement stays there.

### Step 8 run (2026-12-29): staged, not committed

Approved by the owner's reply to the revised plan, with "after the changes you check and test, and fix what is wrong".

**Changed against the plan, found by testing.**
- "Each verb with at most 3 following words" let `так, давай інший варіант` and `так, роби інакше` open the gate. The
  following words are now a closed list too (plus step numbers, command names and code names), and `давай` takes none;
  the doubt-word list is not needed.
- The question for a project script moved into the write guard, which reads command position; the inline
  question is removed. The read-first block of the script gate is unchanged.
- A replay of past Bash commands showed inline `open(..., 'w')` on a new line passing as a read (a `$` that matched
  before a line end): fixed. `mktemp` under `/tmp` no longer asks.
- A generated PostToolUse command printed broken JSON (a trailing backslash): fixed, and the check parses the output.
- `*.py` in the map pattern also adds `scripts/ci/dagu_time.py`, which the map had not shown.
- The hand list of unintended glob matches in `.claude/nav/rules-loading.md` is replaced by the command that prints it.

**Checked.**
- Approval rule: 38 replies that must ask and 28 that must open, none wrong. Of 735 past replies that opened the old
  gate, 466 open the new one.
- Write guard: 128 commands that must ask, 81 that must pass and 9 that must be denied; one differs, correctly
  (`../scripts/ci.sh` from the root is not a project script). 17181 past commands replayed, no crash.
- The hook commands of `settings.json`, run as Claude Code runs them: 68 checks, none wrong.
- Flows, module-list and count checks pass; the command tables are unchanged; the map generator runs, and the
  committed map is stale until regenerated.
- This session still runs the old wiring (a probe the new docker block would stop went through): the existing rule
  that a hook change takes effect in a new session holds.

**Not done.**
- `git add` by hook (the part of 3.23 left out by the plan).
- The independent agent review of the new README that `infra-readme-standards` asks for.
- The live check in a new session, including whether an agent's or a background task's message closes the gate.
- The decision record: done by "Step 8 record run".

### Step 8 record plan (after the plan review and a full check, approved)

The owner asked for a review of the record draft, then for every finding to be checked, not a sample. All 12
confirmed against the files, runs and named sources; one sub-point (the reply hook fires when a message is queued)
rests on a report since closed as fixed, so it is only a live-check item.

Found by the full check, beyond the review:
- A first fix of finding 2 (a list of altering verbs) still let 57 of 75 verbs followed by an object open the gate,
  `так, зливай гілку` among them; replaced by a list of the verbs that may carry words.
- The index generator swallows the fields of a record with no blank line after `Status`: 49 rows of the committed
  index; `Applied` shows on 168 rows instead of 192 and one cross-listing is lost.
- The draft left out that `Write`, `Edit` and `NotebookEdit` into a marker folder are denied.
- The commit gate opens on a turn whose text is `commit`, such as a scheduled prompt: older than this step, not
  fixed here, not tried live.

In plain words: the draft claimed more than the hooks do, and replies ordering a change still opened the gate. The
gate gets a stricter and simpler rule, its samples are kept, the decision becomes two records, the index generator
is mended and the map rebuilt.

**Action 1**
- **Topic:** In `/app/.claude/hooks/approval-reply.py`, words follow only a verb that carries proposed work out.
- **Agent:** yes
- **Model:** haiku
- **Input:** the script that decides whether the owner's reply opens the approval gate.
- **As it was:** after `так,` 74 of 75 verbs followed by an object open it; `yes, fix the plan` and `роби ревю` do.
- **Result:** a new set after `JOINERS`:
  ```python
  CARRY = set('''
      виконуй виконати роби зроби запускай запусти перезапускай проганяй прожени повтори записуй запиши пиши напиши
      готуй підготуй продовжуй починай почни затверджую погоджую погоджуюсь приймаю згоден згодна закривай закрий
      познач перевіряй перевір тестуй протестуй вноси внеси бери дістань завантажуй go do proceed run apply start
      approve confirm continue
  '''.split())
  ```
  `start, takes_words = 1, words[0] in VERBS and words[0] != 'давай'` becomes `start, takes_words = 1, False`;
  `takes_words = word != 'давай'` becomes `takes_words = word in CARRY`; in the header `("давай" takes none)`
  becomes `(only a verb that carries the work out takes them)`. Measured on a copy: every must-ask sample asks; 461
  of 466 past replies open; asking are `виконуй план по 268` (a bare order), `так, додавай ці два тести`,
  `так, оновлюй план і запускай 6.1`, `так, познач 5.3 і перенеси рядок`, and the sample `виконуй план 8`.

**Action 2**
- **Topic:** A new file `/app/.claude/hooks/test-hooks.py` keeps the reply and command samples.
- **Agent:** no
- **Model:** —
- **Input:** the samples of the temporary test scripts outside the repository.
- **As it was:** nothing in the repository checks the two hook scripts.
- **Result:** run by hand (`python3 -I .claude/hooks/test-hooks.py`), not in CI; non-zero exit on a wrong sample.

**Action 3**
- **Topic:** `/app/.claude/nav/scripts/generate-adr-index.sh` reads the metadata lines also with no blank line after
  `Status`.
- **Agent:** yes
- **Model:** haiku
- **Input:** the script that builds the index of decision records.
- **As it was:** 49 rows show the fields inside `Status`, with `Applied` and `Verified` blank.
- **Result:** before `state == 2 { status = status " " $0; next }` a line
  `state == 2 && /^\*\*(Verified|Applied|Also affects|Changed):\*\*/ { state = 3 }`. Tried on a copy: no
  swallowed row, 362 rows.

**Action 4**
- **Topic:** `/app/.claude/DECISIONS.md` gets ADR-010 and ADR-011 through `/record-decision`; the index is
  regenerated.
- **Agent:** no
- **Model:** —
- **Input:** the two drafts below.
- **As it was:** neither decision is recorded. The approved Step 8 plan said one record; `adr.md` asks for one
  record per decision.
- **Result:** both records, a blank line between the fields, both index rows showing `Accepted` and `1`.

> ## ADR-010: The approval gate opens only on a reply made of known words, and Bash commands are read by their form
>
> **Status:** Accepted
>
> **Applied:** 1
>
> **Context:** The hook that skips a second approval prompt opened on any message that began with an approval word,
> so "yes, but explain first" opened it. A file changed through Bash never reached the gate.
>
> **Decision:**
> - A reply opens the gate when it starts with an approval word or with "do it" / "go ahead", has no question mark,
>   and holds nothing else than approval words, joiners, action verbs of a closed list and words that name the work:
>   object words of a closed list, step numbers, command names and code names. Such words follow only "do it" /
>   "go ahead" or a verb listed as carrying proposed work out (run, write, continue), never the opening word itself
>   and never another verb (rewrite, fix, add, delete, merge). A verb added later carries none until it is listed.
> - A Bash command is read by its form (command position, redirects, write calls of inline code). A command
>   recognised as writing into a marker folder is denied, as are `Write`, `Edit` and `NotebookEdit` naming a file
>   there. Without an approval, a recognised write outside `/tmp` and `/dev` asks, and so does a project script run;
>   with one the script run is allowed, which skips the permission prompt for the whole command line (deny and ask
>   rules still apply).
>
> **Consequences:** A reply that is not recognised costs a click per action. A new way of saying yes is added to the
> word lists and to the samples of `test-hooks.py`. A write the guard does not recognise runs without its question,
> and it does not see inside a script file or a started program: it is a reminder, not a security boundary. Claude
> Code also runs the reply hook on turns it starts itself (an agent report, another session's message, a scheduled
> prompt), and no field of the event names that origin: such a turn closes an open gate, and one whose text passes
> the check would open it. Open: the wiring is not yet checked in a live session.
>
> **Rejected alternatives:** Up to three free words after a verb, doubt words excluded ("yes, let's do another
> variant" passed). Comparing the working tree around every command (`git status` takes about 8 seconds on this
> Windows drive mount).

> ## ADR-011: No hook stages files
>
> **Status:** Accepted
>
> **Applied:** 1
>
> **Context:** `git add` after a file change relies on memory, which suggests running it from a hook.
>
> **Decision:** No hook stages files. Staging stays the agent's own step, which can tell a deliberate temporary
> break from a finished change.
>
> **Consequences:** A forgotten `git add` shows in `git status` before a commit.
>
> **Rejected alternatives:** A PostToolUse hook running `git add`: a deliberate temporary break would be staged,
> and then restored as if it were the good state.

**Action 5**
- **Topic:** The architecture map is rebuilt with `bash docs/architecture/scripts/generate-architecture-model.sh`.
- **Agent:** no
- **Model:** —
- **Input:** the repository.
- **As it was:** the committed map is stale.
- **Result:** model, map and generated files current (about 5 minutes).

**Action 6:** the task file (`adrs_referenced`, node 8.4, "Step 8 run", "Resume here", the commit gate under
"Found"), `git add`, no commit. The live check in a new session stays, now also with a message typed while Claude
is working.

### Step 8 record run (2026-12-29): staged, not committed

- The gate rule is the one of the plan: words follow only a verb that carries proposed work out.
- `.claude/hooks/test-hooks.py` keeps the samples: 317 checks, none wrong. The hook commands of `settings.json`: 68
  checks, none wrong. The first run of the latter had one wrong: the index on disk was still the old generator's, so
  the check that rebuilds it saw a change; rebuilt once, it passes.
- The index generator: 364 rows, no swallowed field.
- ADR-010 and ADR-011 written in `.claude/DECISIONS.md`.
- The architecture map is rebuilt: the hooks folder is on it, and the 49 records show their real status and counts.
- Added beyond the plan: two words of `.claude/hooks/README.md` ("hook" for "script"), since the folder now holds a
  test too, and a one-line comment on the new word list.

**Found, not fixed.**
- The commit gate opens on a turn whose whole text is `commit`, such as a scheduled prompt. Older than this step,
  not tried live.

## Step 8 live check (new session, 2026-12-29)

**Seen, gate closed** (the first message of the session was no yes):
- `rm -f` of a missing file and a run of a missing project script: the owner was asked, in auto permission mode too
  (transcript: `source=user_temporary`, `reasonCode=hook:PreToolUse`).
- `grep` naming a project script: not asked.
- A write into the marker folder: denied for Bash and for `Write`.
- `docker run --help` after a script name, with a `timeout` prefix: blocked.
- `/autopilot`, `/check-architecture-map`, `/docker-clean` are not in the skill list Claude gets.

**Left**, probe files removed right after:
1. Reply `так`: the marker appears and the two probes run without a question. After-write hooks: a scratch path shaped
   like a starter changelog brings the Liquibase reminder; a probe rule file with `paths: ["scripts/**"]` brings the
   unintended matches; a probe `hook-probe-DECISIONS.md` brings the index message and leaves `adr-index.md` unchanged.
2. During a 60 s wait the owner types `так, але спочатку поясни`: the marker is gone and the probe asks.
3. Reply `так` again: a background Haiku agent that only answers; after its report, see whether the marker is left.
4. Record the results here; the change of ADR-010 is a separate approval, as its text depends on them.

**Run of 1** (the owner replied `так`): the marker was created; the `rm -f` probe passed without a question, the script
probe and the scratch and root writes were allowed by the hook (`source=hook`). The write under `.claude/rules/` was
decided by Claude Code's own check instead (`config`, `classifier`), with no question. All three after-write reminders
reached the model, `adr-index.md` kept its checksum, the probe files are removed.

**Run of 2:** no message was recorded during two waits (60 s, 100 s); not checked yet. Sent as a normal message,
`так, але спочатку поясни` removed the marker and the `rm -f` probe asked the owner.

**Run of 3** (the owner replied `так`): the report of a background Haiku agent (no tool use, 13 s, 23672 tokens) arrived
as a turn of its own after the marker had been created, and the marker was gone on the first check of that turn. So an
agent report closes an open gate, as ADR-010 says.

**Third try of 2** (after `так, повтори`, which opened the gate): a 60 s wait, no message recorded, the gate stayed
open. Whether a message typed while Claude works closes the gate is not checked.

**Run of 2, from past transcripts:** 8 times a message of the owner arrived mid-turn between two gated calls with no
other prompt able to change the gate. All 8 show that the reply hook ran (6 closed an open gate, 2 opened a closed
one), none shows the opposite. Claude Code 2.1.332 to 2.1.357; this session runs 2.1.357. Seen with the previous hook:
whether Claude Code runs a hook does not depend on its text.

**Run of 4** (approved): the one-shot scheduled prompt arrived at 11:49 and the marker was gone, so the reply hook
runs on it too. ADR-010 is changed (`Verified`, the open goal closed). The gate hole this shows (a scheduled `так` or
`commit` would open it) is left as recorded, by the owner's reply.

**Plan of 4** (as approved):
- After a `так`, one `CronCreate` one-shot about a minute ahead with a prompt that is no yes; when it arrives, see
  whether the marker is gone.
- ADR-010 through `/record-decision`: `**Verified:** 2026-12-29`, and "Open: the wiring is not yet checked in a live
  session." becomes "Checked (2026-12-29), live and in past transcripts: a yes opens the gate and `так, але …` closes
  it, the questions appear in auto permission mode too, and an agent report and a message typed while Claude is working
  both run the reply hook.", followed by one sentence on the scheduled prompt as it turns out.
- This file: nodes 8, 8.1 and 8.4 `✅`, the node 8 lines of "Resume here" follow.
- The architecture map is rebuilt, as it shows the records. `git add`, no commit.

## Step 9 plan (after the plan review, approved)

The rule demands browser tests after every bug fix. It is to say: check at the lowest level that can see the thing.

**Found.** The rule is stated once, in `.claude/rules.md`; no other file copies it, only closed tasks quote its title.
It dates from 2026-05-24, when the project had 2 Java test files and 36 browser specs; today 317 and 12. The owner's
answer of 2026-12-26 (question 14.11, 4) accepts the lowest level as a project rule, not only for bug fixes. External:
"Push your tests as far down the test pyramid as you can", and a lower-level test for an error only a higher level
spots (martinfowler.com, "The Practical Test Pyramid"). `docs/best-practices.md` advises minimal tests for scripts,
and three `*.test.sh` files are run by hand.

**Review** (`plan-approval-reviewer`, 5 findings, all accepted): the node mark gets its date and result; the places
left stale join the change; the third bullet is reworded, as "no test suite runs" left hand-run tests out (the
reviewer's "no kept test runs" would also free untested Java code, so it says tooling); what that bullet gives up, a
tooling bug returning unseen, is told to the owner; the shown plan names the path and the follow-ups where the
template puts them.

**Change**, by a `haiku-worker`:
1. `.claude/rules.md`: the section "Test Coverage After Bug Fixes" becomes:

```markdown
## Tests: the lowest level that can see it
- A thing is checked at the lowest test level that can see it; a browser test is only for what only the browser shows.
- After fixing a bug, cover every affected flow this way before marking the task complete; each test fails without
  the fix.
- Tooling (a script, a hook, a CI definition) with no test file of its own is shown fixed by the failing case now
  passing; a test written only for that proof is not kept.
```

2. This file: node 9 becomes `✅ 2026-12-29: the rule says the lowest level that can see it`; "Resume here" lists nodes
   10, 11, 13 and 14; this heading says approved; item 13 of "Left for the owner" keeps only its `git add` half; the
   operational lines of the review and of the worker are added.
3. improvement-289: "(task 285 writes this rule)" becomes "(the rule is in `.claude/rules.md`)".
4. `git add`, no commit. No decision record, as the rule itself is the home of the fact. The Definition of Done stays.

## Step 10 plan (after the plan review, approved)

A new shell script is to stay small; today nothing says so.

**Found.** The origin is the Google Shell Style Guide: a script over 100 lines or with complex control flow is rewritten
in a structured language. The owner chose a limit of about 100 lines for new scripts only (improvement-284, D6). On
2026-12-29, 32 of 86 tracked `*.sh` files are longer, and no rule, skill or decision record states a limit. The project
already splits long shell into focused files (`docs/best-practices.md` "single-purpose, composable scripts"; the record
on the split of the map generator). Home: `.claude/rules.md`, as the language is chosen before the file exists. A rule
file bound to a path arrives only after a new file is written; `scripts.md` misses the 6 scripts outside any `scripts/`
folder; a skill is not loaded by itself. The build, CI and Sonar scripts already call `python3`.

**Review** (`plan-approval-reviewer`, 4 findings, all accepted): the rule allows splitting by purpose too, as the
project does; the shown plan names every follow-up edit, the full paths, the exact node line and the place in
`rules.md`; the review's operational lines are added.

**Change**, by a `haiku-worker`:
1. `.claude/rules.md`, a new section right after "Code comments: one line or none, never a task/ticket number":

```markdown
## A new shell script stays within about 100 lines
One that would be longer is split by purpose into smaller files or written in Python or JavaScript. An existing
script is not rewritten for its length.
```

2. This file: the node 10 line becomes
   `├─ 10. A limit of about 100 lines for new shell scripts   ✅ 2026-12-29: a rule in .claude/rules.md`; "Resume here"
   lists nodes 11, 13 and 14; this heading says approved.
3. After the worker, by the author, as the worker cannot know its own figures: the Agent-call lines of the review and of
   the worker, the review's Coverage line, the `/review-plan` count, the map generator record in `adrs_referenced`.
4. `git add`, no commit. No decision record, as the rule itself is the home of the fact; no mechanical check, as none
   was asked for.

The author's proposal beyond the owner's choice: what a longer script does instead (split or another language).

## Step 11 plan

Written 2026-12-29, after the owner confirmed that the tests join CI (asked again because step 2 refused script tests
and ShellCheck in CI); changed the same day by the owner's remarks (no `--no-...` flag, switched on by name, box in CI
ticked by default, a readable name) and by a plan review: 7 findings, all taken except the part of one that missed the
checks table (it was shown; the reviewer is not given it). Approved 2026-12-29.

**Why.** Nothing runs the six tests.

**What they test:** the runner code of the API flows, shared by the two pages and the command-line runner that the
`api_flows` stage executes; only the role templates code is page-only. Two of the six also read both Postman collections.

**Measured** on 2026-12-29: all six pass, 52 of 52 cases, 6.8 s together; one disposable Node container per file, no
application, no database.

**Chosen:** a stage of its own, `api_flows_runner_tests`, behaving like `--unit`. The name says what is tested: the
owner refused `runner_tests` as unreadable, and "page tests" is narrower than the code tested.

| Run | `api_flows_runner_tests` |
|---|---|
| `bash scripts/ci.sh`, no flags | runs |
| Dagu "Start", box left as it is | runs |
| other stages named, such as `--unit` | off |
| `--api-flows-runner-tests` or `--all` | runs |

A switch-on flag for a cheap stage that is on by default departs from an addendum of ADR-010 (scripts/ci), which gave
such a stage a `--no-` flag; the owner chose it, and block E records it so it is not turned back for symmetry.

Not chosen: inside `api_flows` (deploys a whole stack, and a failure would not tell the runner code from the API) or
inside `lint` or `shellcheck` (other concerns).

**A. `scripts/ci/dagu/ci.yaml`**
- New step after `manifests`:

```yaml
  # Tests of the API flows runner code, shared by its pages and the command line; no application or database needed.
  - id: api_flows_runner_tests
    depends: build
    run: |
      FAILED=0
      for file in docs/api-collections/scripts/*.test.mjs; do
        test_file="$(basename "$file")"
        echo "== $test_file"
        bash docs/api-collections/scripts/run-node.sh "$test_file" || FAILED=1
      done
      exit $FAILED
    continue_on:
      failure: true
      skipped: true
    preconditions:
      - condition: "${params.api_flows_runner_tests}"
        expected: "true"
```

- `params`: `api_flows_runner_tests`, boolean, default `true`, after `manifests`. `pipeline_metrics` `depends` gets
  `api_flows_runner_tests`.
- Header: `/api_flows_runner_tests` added to the parallel stages of "Description" and to the boolean params of "Input";
  "Uses:" gains `basename`, `echo` and the collection folder's `run-node.sh`.

**B. `scripts/ci/run.sh`**
- `STAGE_API_FLOWS_RUNNER_TESTS=""`; `--api-flows-runner-tests` sets it and `ANY_STAGE_FLAG`; `--all` and the "no stage
  flag" block set it too; Dagu param `api_flows_runner_tests=$(bool "$STAGE_API_FLOWS_RUNNER_TESTS")`.
- Header: after `--sonar`:

```
#   --api-flows-runner-tests -- run docs/api-collections/scripts/*.test.mjs: the tests of the API flows runner code,
#                                shared by its pages and the command line, and of the role templates; no app or database
```

  `api_flows_runner_tests` joins the stage lists of "(no flags)", `--all` and `--docs-only`.

**C. `scripts/activity-monitor/run.sh`**: step `ci.sh:api_flows_runner_tests`, label "API flows runner tests",
description "runs the tests of the API flows runner code and role templates"; `api_flows_runner_tests` after
`manifests` in the step sequence, in the parallel group and in the comment above that group.

**D. `docs/api-collections/scripts/README.md`**, the `*.test.mjs` paragraph gains: "CI runs all of them in the
`api_flows_runner_tests` stage of [`ci.yaml`](../../../scripts/ci/dagu/ci.yaml)."

**E. Records** (`/record-decision change scripts/ci`), then `.claude/nav/adr-index.md` regenerated
- ADR-003: "now means `--unit --integration --e2e --api-flows --sonar` plus `archunit_metrics`, `lint`, `shellcheck`,
  `manifests` and `docs`" becomes "means every stage, listed in the header of `scripts/ci/run.sh`"; a sentence is added:
  "`api_flows_runner_tests` runs by default like the rest and is switched on by its own flag, not off by a `--no-` one."
  `Changed`, and `History`: "was flags by name for the test, e2e and Sonar stages only; now also for
  `api_flows_runner_tests`; reason: the owner finds a switch-on flag clearer than a `--no-` one".
- ADR-009: "then `unit`, `integration`, `e2e`, `api_flows`, `archunit_metrics`, `lint`, `shellcheck` and `manifests` in
  parallel, each depending on `build`" becomes "then the check stages in parallel, each depending on `build`";
  `Verified`.
- ADR-010: "runs after all eight stages" becomes "runs after all check stages"; `Verified`.

**Who and proof**
- `haiku-worker` applies A to D from this text; the main thread does the records and the proof.
- `bash scripts/activity-monitor/run.test.sh` passes.
- With the real work staged, one case of `runner-429.test.mjs` is broken on purpose and run with
  `bash scripts/activity-monitor.sh -- bash scripts/ci.sh --foreground --api-flows-runner-tests --no-docs --no-lint
  --no-manifests --no-archunit-metrics`: the tree shows "API flows runner tests" failed, and the step log names every
  file, the broken one among them. The file is restored with `git restore`; the same run is green. ShellCheck stays on:
  it covers the two edited scripts. The closing full run shows the stage in a run with no flags.
- `bash docs/architecture/architecture-doc.sh --no-screenshot` (the generator reads the changed headers).
- `git add`, no commit; then node 11, "Resume here" and the operational notes are updated.

### Step 11 run (2026-12-29): staged, not committed
- A to D applied by `haiku-worker` as written; E applied to the three records, the ADR index regenerated.
- `run.test.sh` 49 of 49.
- With one case of `runner-429.test.mjs` broken: the run exits 1, "API flows runner tests" is failed, the step log names
  all six files and the failing case, and the files after it still run. Restored: the run exits 0, 52 of 52 cases.
- ShellCheck passed in both runs. The full run with no flags has not run yet (the closing run).
- Architecture map rebuilt; the flow, module-list, module-count and command-table checks pass.

## Step 13 plan

Written 2026-12-30; changed the same day by a plan review (4 findings, all taken). Approved and done 2026-12-30;
ShellCheck not installed here, so it runs with the closing CI run.

**Why.** The comment reader (`javadoc_purpose_for`, `scripts/utils/javadoc-purpose.sh`), shared by `list-classes.sh`
and the map generator, prints nothing or another type's comment for some types. Node 14.2 shows its output in READMEs.

**Measured** on 2026-12-30 over all 1000 Java files (658 main, 342 test), its output compared with the comment a
tokenizer finds (throwaway, not kept): 70 wrong.

| Cause | Main | Test |
|---|---|---|
| a multi-line annotation between comment and declaration: nothing printed | 3 | 59 |
| `@interface` not recognised: nothing printed | 7 | 0 |
| `sealed` not recognised: `ChangeEntry` gets the comment of its nested `FieldChange` | 1 | 0 |

Four more types have no doc comment (`QueryLongField`, which has a `//` one, and three tests of `orchestrator/cache`);
not the reader's fault, see node 14.2 below.

**Chosen:** two changes in the same awk, with no list of modifiers.
1. The declaration searched for is that of the type named after the file: a line that is not a comment line and holds
   `class`, `interface`, `record` or `enum` followed by that name. `@interface`, `sealed` and every modifier match
   without being named. javac requires a public type to sit in a file of its name (JLS 7.6); no file here differs.
2. The walk back looks for the doc comment itself: it stops at the first line starting with `/**`, or at `import` /
   `package` (before a top-level type only comments, annotations and modifiers can follow them, JLS 7.3). Other
   comments in between do not matter.

Not chosen: counting the parentheses of annotations (more code, trips on parentheses inside strings); a Java or Python
parser (`list-classes.sh` runs on the host with shell tools only, so it would be a new need); stopping at the nearest
`*/` (it reads a comment after an annotation, or a block comment, into the description).

Tried on a scratch copy: 0 wrong of 1000, the four print nothing; four made cases read right (a comment after an
annotation, a block comment between, only a plain comment, a multi-line annotation).

Limits, none present in the repository: a file holding only a type of another name prints nothing; a second doc
comment between an annotation and the type would be taken instead of the first; `///` doc comments are not read.

**A. `scripts/utils/javadoc-purpose.sh`**

```bash
# before
  local file="$1"
  awk '
    /^[[:space:]]*(public[[:space:]]+)?(final[[:space:]]+)?(abstract[[:space:]]+)?(static[[:space:]]+)?(class|interface|record|enum)[[:space:]]+/ && !found { target=NR; found=1 }
# after
  local file="$1" name="${1##*/}"
  awk -v name="${name%.java}" '
    !found && !/^[[:space:]]*[\/*]/ && $0 ~ "(^|[^[:alnum:]_$])(class|interface|record|enum)[[:space:]]+" name "([^[:alnum:]_$]|$)" { target=NR; found=1 }
```

```bash
# before
      i = target - 1
      while (i > 0 && (lines[i] ~ /^[[:space:]]*$/ || lines[i] ~ /^[[:space:]]*@/)) i--
      if (lines[i] !~ /\*\/[[:space:]]*$/) exit
      end = i
      while (i > 0 && lines[i] !~ /^[[:space:]]*\/\*\*/) i--
      start = i
      if (lines[start] !~ /^[[:space:]]*\/\*\*/) exit
# after
      i = target - 1
      while (i > 0 && lines[i] !~ /^[[:space:]]*\/\*\*/ && lines[i] !~ /^(import|package)[[:space:]]/) i--
      if (lines[i] !~ /^[[:space:]]*\/\*\*/) exit
      start = end = i
      while (end < target - 1 && lines[end] !~ /\*\//) end++
```

Headers of the same file: "Description" says "the Javadoc of the type named after the file, as one line, markup
stripped"; "Input" says "the Java file given to the function, named after its top-level type"; the function header says
"Prints the Javadoc text of the type a file is named after."

**B. ADR-017 (docs/architecture/scripts), point 1**, through `/record-decision change` as drift: fixed in place, the
index regenerated. No `Verified`: other points of the record are stale and listed in improvement-290. The sentences
from `spi_javadoc_purpose_for(file)` to "Convention documented in `platform-commons/CLAUDE.md`'s" become:

```
`javadoc_purpose_for(file)` (`scripts/utils/javadoc-purpose.sh`) reads the Javadoc of the type named after the file
live via `awk`: it walks back from the declaration to the nearest `/**`, never past `import` or `package`, and strips
`*`/`{@code}`/`{@link}` markup. `SPI_PURPOSE` array deleted. Convention documented in
`.claude/rules/platform-commons.md`'s
```

**C. Two instruction files that describe the reader wrongly**
- `.claude/rules/platform-commons.md`: "(the Javadoc block immediately preceding `interface X`, first paragraph up to
  any `@`-tag)" becomes "(the whole Javadoc block of the interface, joined into one line)".
- `.claude/skills/module-doc-standards/SKILL.md`: "The exact mechanical shape (annotations/blank lines allowed between
  the block and the declaration, first paragraph up to any `@`-tag) is already declared canonically in" becomes "The
  exact mechanical shape is already declared canonically in".

**D. Map.** `bash docs/architecture/architecture-doc.sh --no-screenshot`: the model embeds the reader's header. None of
the 11 main types has an entry in the model, so no purpose text there changes.

**Who and proof**
- `haiku-worker` applies A and C from this text; the main thread does B, the proof and D.
- The same comparison on the real file: 0 of 1000 wrong. `bash .claude/nav/scripts/list-classes.sh platform-commons`
  shows `ChangeEntry`, `ValidRange` and `AuditableSnapshot` with their own comments.
- No test is kept (tooling with no test file of its own). No new decision record: a bug fix.
- `git add`, no commit; then node 13, "Resume here" and the operational notes.

## Found while searching for hand-kept lists (node 14)

The owner, 2026-12-28: no hand-kept copy anywhere; what is found is reworked.

Out of step with the source:
- `.claude/commands/README.md`: `/review-plan` 31 against 32 in closed tasks, `/sync-docs` 37 against 38,
  `/deep-research` 5 against 4; `/security-review` has no row; rows not sorted as the file says.
- Header of `scripts/build-and-test/run.sh`: names five modules for `--unit-test`, eight have unit tests.
- `BC_HOOK_PAYLOAD` in `docs/architecture/scripts/model/domains.sh`: its comment says every `*Hook` has an entry, five
  do not; no edge of the map shows the fallback text today.
- `Applied` of decision records: 5 of 93 differ from the closed tasks (part may be open tasks).

- The files the map generator writes are listed in three scripts (`architecture-doc.sh`,
  `check-architecture-model-freshness.sh`, `scripts/ci/run.sh`); `run.sh` copies back neither
  `arch-embed-index.md` nor the pointer `DECISIONS.md` files, the other two do.

- `.claude/nav/rules-loading.md` "What lives in `.claude/rules/` today": a hand list of the rule files and their globs;
  five rule files are missing from it (found 2026-12-29).

- The `shellcheck` step of `scripts/ci/dagu/ci.yaml` names its folders by hand: 14 tracked scripts outside them are never
  checked (`.claude/nav/scripts`, `.claude/agents/sonar`, `docs/api-collections`, `docs/architecture/architecture-doc.sh`,
  `integration-tests/run.sh`; found 2026-12-30). All of them go with 14.3.
- `query-lib/README.md`'s "SqlCondition factory methods" table is a hand-kept list of methods (found 2026-12-30);
  not in batch 14.2.1.

Complete today, silently incomplete after a new module: `scripts/sonar/sonar-project.properties`, `scripts/clean.bat`,
`.gitignore`, the module tree of `CLAUDE.md`; `ArchitectureMetricsExport` (improvement-290 A4).

Not a copy, stays written: judgment with no other source (`flows.md`, `context-loading.md`), the explicit starter lists
of the test setups (a missing starter fails the tests).

## Step 14 plan

### Batch 14.1 (own approval): the command tables are written by a script

Written 2026-12-28, not yet approved; corrected after one plan review and the owner's word that the tables stay visible
in the file and are filled dynamically.

**Why.** Both tables of `.claude/commands/README.md` are kept by hand: a row per command, a description the command
file already holds, counts added at every task closing (already wrong).

**Design.**
- `generate-command-tables.sh` writes the tables between markers, rows by Uses then name; `--check` writes nothing.
- Project table: from each command file (first sentence of `description` or first paragraph; `metadata.good_for` and
  `metadata.not_good_for`, a field Claude Code ignores) and the counts of closed tasks.
- Second table (commands with no file there): its text has no other source and stays in the README; the script writes
  only the counts and adds a row for a counted name that has none, so a mistyped name shows in the diff.
- It runs on the host: `architecture-doc.sh` before the upload, and closing a task. CI only checks. The map generator
  itself does not write the README, so no list of generated files and no copy-back changes.

**Exact edits** (`haiku-worker`; all texts below, so no scratchpad is needed).

1. One-time move (main thread, prototype `p141/move-table.py`): each of the 21 command files gets in its frontmatter
   (creating it where absent) `metadata:` with `good_for` and `not_good_for` = the two cells of its README row,
   single-quoted; `new-domain.md` also gets
   ``description: Creates a complete new UI domain in `marketplace-app` following the established patterns.``
   (else the table shows `$ARGUMENTS`). In the README:
   - each table goes between `<!-- project-commands:begin -->`/`:end` and `<!-- built-in-commands:begin -->`/`:end`;
   - `## Native commands (built-in Claude Code)` becomes
     `## Commands with no file in this folder (Claude Code's own, bundled and plugin skills)`, and its sentence starts
     "These are not files of this repo";
   - after "Counting starts at 0.": "Both tables are written by
     `bash .claude/nav/scripts/generate-command-tables.sh`, never by hand, except the text cells of commands with no
     file here.";
   - the closing sentence becomes "When a task is closed, extend the two comment cells of a command when the task
     taught something new about it: in the command's file, or in the second table for a command with no file here."
2. New `.claude/nav/scripts/generate-command-tables.sh`, then run it once.
3. `docs/architecture/architecture-doc.sh`, after the `echo "Options: ..."` line:

```bash
# The command tables of the commands README are written here, on the host, before the sources are uploaded.
bash "$ROOT/.claude/nav/scripts/generate-command-tables.sh"
```

   Header: `Uses` ends with `, .claude/nav/scripts/generate-command-tables.sh.`; `Outputs` gets "The command tables of
   .claude/commands/README.md are rewritten first, on the host, and stay rewritten if a later step fails."; `Returns`
   reads "non-zero if the command tables, the upload, the generation, a copy back or the screenshot step fails".
4. `scripts/ci/dagu/ci.yaml`, docs step, after `check-module-lists.sh`:
   `bash .claude/nav/scripts/generate-command-tables.sh --check`
5. `docs/architecture/page/system.js`, `mdBlockToHtml`, after the `if (line === "") ...` line (else the markers show as
   text on the map):
   `if (/^<!--.*-->$/.test(line)) { current = null; continue; }`
6. `docs/architecture/scripts/model/pipelines-backlog.sh`, `command_first_line` becomes (else a file with a header and
   no `description` shows as `---`):

```bash
command_first_line() {
  # Prefers the frontmatter "description:" field, else the first line after the frontmatter.
  local file="$1" desc
  if head -1 "$file" 2>/dev/null | grep -q '^---'; then
    desc="$(awk 'NR>1 && /^---[[:space:]]*$/{exit} /^description:/{sub(/^description: *>?/,""); getline nxt; if ($0=="") print nxt; else print; exit}' "$file")"
    [ -n "$desc" ] && { echo "$desc" | sed 's/^ *//'; return; }
    awk 'NR==1{next} !body && /^---[[:space:]]*$/{body=1; next} body && NF {sub(/^#+ */,""); print; exit}' "$file"
    return
  fi
  head -1 "$file" 2>/dev/null | sed 's/^#* *//'
}
```

7. `.claude/rules/backlog-tasks.md`:
   - the closing bullet "Add each count ..." becomes "Merge a note of the task's `### Commands used` that teaches
     something new into `good_for` or `not_good_for` in the `metadata` of that command's file, or into its row of
     [`.claude/commands/README.md`](../commands/README.md) for a command with no file there; then, with the task file
     already moved, run `bash .claude/nav/scripts/generate-command-tables.sh`, which sums the counts."
   - the template line under "Commands used" becomes "(one line per slash command, project or built-in, run on this
     task's work: its slash name without arguments, how many times it ran, how many runs failed (errored, were blocked
     or gave nothing usable) and a one-line note; the counts are real observations, not estimates; omit the whole
     subsection, not empty, if none)"
   - the paragraph becomes "**`Commands used`** is what `.claude/nav/scripts/generate-command-tables.sh` sums, over
     closed tasks, into the **Uses** and **Failed** columns of
     [`.claude/commands/README.md`](../commands/README.md); the fixed key=value form keeps the lines readable by it and
     by the audit step of `/sync-docs`."
8. `.claude/rules/ai-instructions.md`, new-command rule, after its first sentence: "A command file also carries
   `metadata.good_for` and `metadata.not_good_for` in its frontmatter; after adding it, or changing a command's
   description or these comments, run `bash .claude/nav/scripts/generate-command-tables.sh`."
9. `.claude/commands/sync-docs.md`: Step 2, a row after the first: "| `.claude/commands/*.md`, `backlog/**` | the
   command tables of `.claude/commands/README.md` |"; Step 4, after the ADR index line: "Command tables of
   `.claude/commands/README.md`: never edited by hand, except the text cells of commands with no file there; run
   `bash .claude/nav/scripts/generate-command-tables.sh`."
10. `.claude/nav/scripts/README.md`: the intro reads "what builds and checks its files and the command tables, and what
    prints ..."; entry point `bash .claude/nav/scripts/generate-command-tables.sh [--check]`; paragraph
    "`generate-command-tables.sh` writes the command tables of [`.claude/commands/README.md`](../../commands/README.md):
    `docs/architecture/architecture-doc.sh` runs it before it builds the map, closing a task runs it, and the `docs`
    stage runs it with `--check`."; diagram edges `AD["docs/architecture/architecture-doc.sh"] --> CT[generate-command-tables.sh]`
    and `CI -->|--check| CT`.
11. Decision record through `/record-decision` (`.claude`), its text shown to the owner first: command tables are
    written by a script; why a committed file here although ADR-008 rejected one for class lists (the owner wants the
    table visible; CI checks it is current); why summing task blocks is safe although ADR-004 rejected tallying
    (a bad line fails, an unknown name is a visible row).

**Done 2026-12-28 (edits 1–10).** Edit 9's second sentence belongs to Step 3 item 4 of `/sync-docs` (the plan said
Step 4) and was added there. On the real tree: `--check` passes; map descriptions of commands differ only for
`new-domain`; list checks pass; the renderer shows no markers; `claude plugin validate` passes (warnings: no
`description`, as before); ShellCheck of the three scripts clean; `dagu validate` passes on `ci.yaml` without its
`name:` line (with it the last commit's file is refused the same way).

**Review fixes and record, done 2026-12-28** (from the plan review of the record draft).

- Script: a block line with `uses=` counts whatever its bullet (`block && (/^- / || /uses=/)`); a row of the second
  table with no text and no counts is dropped; the temporary file is `mktemp "$README.XXXXXX.tmp"` removed by `trap`.
  Tried on a copy: same README on today's data; a typo row goes away once the typo is fixed; a `* ` line is counted;
  no temporary file is left; ShellCheck clean.
- `ci.yaml`: the `--check` line moves after the generator call, so a stale table still leaves fresh generated files.
- `docs/architecture/README.md` diagram: `A1 --> T["generate-command-tables.sh<br/>rewrites the command tables on
  the host"]`, then `T --> B{arch-doc-tools image current?}`.
- Commands README: the clause "keep each table sorted by Uses, highest first, then alphabetically" goes (the script
  sorts); the second heading becomes "## Commands with no file in this folder" and its sentence "These are not files of
  this folder: Claude Code's own commands, bundled and plugin skills (source: <https://code.claude.com/docs/en/commands>),
  and commands since removed."
- Record through `/record-decision`, then `adrs_referenced` gets ADR-009 (.claude), ADR-004 (.claude) and ADR-013
  (scripts/ci), the ADR index is regenerated, node 14.1 and the use counts are updated, and the map is generated once.

The record is written: ADR-009 in `.claude/DECISIONS.md` (2026-12-28); the review fixes are applied. Map generated
2026-12-29: changes are ADR-009, the `new-domain` description, the new script and the two READMEs; list checks and
`--check` pass.

**Proof.** Done on copies: project comments equal the old cells 21 of 21; texts of the second table 12 of 12, one row
added (`/security-review`); counts differ only for `/sync-docs` (37 to 38), `/review-plan` (31 to 32),
`/deep-research` (5 to 4); `--check` fails before writing and after a tampered number, passes after writing; a missing
comment, marker or an unknown flag stops the script and writes nothing; ShellCheck (SC1091 off); a failing line fails a
Dagu step (probe run); with edit 5 the map renderer shows no markers, both tables whole. On the real tree: the map
generated once, its diff reviewed; map descriptions of commands unchanged except `new-domain`; list checks; ESLint of
`page/` and the CI `--check` line are proven only by the CI run of the task closing; this file; `git add`. No commit.

## Step 14.2 plan

### Batch 14.2.1 (own approval): the class lists of two READMEs give way to list-classes.sh

Written 2026-12-30; it replaces the reviewed plan for script-written tables, since the owner chose to remove the lists.
Changed the same day by a plan review (8 findings, 7 taken). Approved and applied 2026-12-30, committed.

**Why.** `integration-tests/README.md` (a 137-row table and per-test tables of 15 classes) and `query-lib/README.md`
keep class lists by hand, a second copy of the class comments. The `integration-tests` one fell behind: 22 of the 156
test files are not named, and one table names `UserProfileUpdate`, a class that does not exist.

**Design.** `list-classes.sh` gets `--tests` (it reads only main sources today) and each README points to it. A class
comment names what is under test; the single cases are the test method names, so no comment lists them. Rewritten are
only the two comments that name a part of their class and the one that takes over an explanation of the README; the
comments that name only the tested class stay.

Not taken from the review: moving the behaviour that only the table rows describe into class comments (finding 3). Each
behaviour of the rows it names is a test method name in the class.

Tried on a copy of the script: 156 and 24 `integration-tests` files, 10 `query-lib` classes; a test file under a `spi/`
folder ends the script with status 1 without the second guard of edit A and passes with it.

**Exact edits** (`haiku-worker`).

A. `.claude/nav/scripts/list-classes.sh`. The lines from `MODULE=` to the closing `fi` become:

```bash
MODULE="${1:-}"
case "${2:-}" in
  "") SOURCES=main ;;
  --tests) SOURCES=test ;;
  *) SOURCES="" ;;
esac
SRC="$REPO_ROOT/$MODULE/src/$SOURCES/java"
if [ -z "$MODULE" ] || [ -z "$SOURCES" ] || [ ! -d "$SRC" ]; then
  echo "Usage: bash .claude/nav/scripts/list-classes.sh <module> [--tests]" >&2
  exit 2
fi
```

And `if [ -n "$SPI_NAMES" ]; then` becomes `if [ "$SOURCES" = main ] && [ -n "$SPI_NAMES" ]; then`.

Header: "grouped by package;" becomes "grouped by package (main sources, with --tests the test sources);"; "Usage" gets
` [--tests]`; "Input" says "<module>/src/main/java (src/test/java with --tests)"; "Returns" says "2 = no module, an
unknown second argument or no such source folder".

B. `integration-tests/README.md`: everything from `## Test classes (` up to `## Adding a new scenario` becomes:

````markdown
## Test classes and helpers (`org.ost.integrationtests`)

What a class does is its class comment, not restated here. From the repository root,
[`list-classes.sh`](../.claude/nav/scripts/list-classes.sh) prints them:

```bash
bash .claude/nav/scripts/list-classes.sh integration-tests --tests   # the test sources
bash .claude/nav/scripts/list-classes.sh integration-tests           # the shared support classes
```

---

````

Step 6 of "Adding a new scenario" becomes "6. Give the class a one-line comment saying what it checks: the listing above
prints it."

C. `query-lib/README.md`: everything from `## Package structure` up to `## SQL Usage` becomes:

````markdown
## Package structure

What a class does is its class comment, not restated here. From the repository root,
[`list-classes.sh`](../.claude/nav/scripts/list-classes.sh) prints the classes by package:

```bash
bash .claude/nav/scripts/list-classes.sh query-lib
```

No UI code lives here; Vaadin query-bar components live in `marketplace-app`.

---

````

`.claude/rules/query-lib.md`: "See `query-lib/README.md`'s "Package structure" for the class list and one-line roles"
becomes "`bash .claude/nav/scripts/list-classes.sh query-lib` prints the classes and their one-line roles".

D. Class comments, each one line. Replaced in `integration-tests/.../level1/`:
- `attachment/AttachmentSnapshotRepositoryTest`: `/** {@code AttachmentSnapshotRepository} on a real Postgres: what it writes, reads back and deletes. */`
- `audit/AuditLogRepositoryTest`: `/** {@code AuditLogRepository} on a real Postgres: the versions, snapshots and timeline pages it reads from the audit log. */`
- `taxon/TaxonPortTranslationFallbackTest`: `/** The translation {@code TaxonPort} returns for a taxon; the fixtures go through the repositories, since TaxonService refuses an incomplete translation set. */`

The four without one:
- `marketplace-app/.../ui/query/elements/fields/QueryLongField`: the `//` line above the class becomes `/** Text-backed Long filter, not NumberField (Double-backed, truncates fractions) or IntegerField (32-bit, narrower than BIGSERIAL ids). */`
- `marketplace-orchestrator/src/test/.../cache/PublicContentCacheConfigTest`: `/** Which changes make each cache of {@link PublicContentCacheConfig} forget: both previews and the sitemap. */`
- `.../cache/PublicContentCacheInvalidatorTest`: `/** {@link PublicContentCacheInvalidator} tells every cache of a change, inside a transaction only after the commit. */`
- `.../cache/PublicContentCacheTest`: `/** {@link PublicContentCache} loads an entry once, present or absent, and again after it is invalidated. */`

E. `.claude/nav/scripts/README.md`: the usage line gets ` [--tests]`; the diagram gets
`RQ[".claude/rules/query-lib.md"] --> LC` and `RM["READMEs of integration-tests and query-lib"] --> LC`.

**Decision record change** (`/record-decision change`, ADR-008 of `.claude`; main thread).
- Title: "The orchestrator's classes are listed from its sources on demand, not by hand" becomes "A module's classes are
  listed from its sources on demand, not by hand".
- Context gets: "The READMEs of `integration-tests` and `query-lib` kept such lists too."
- Decision: after "what a class does is its class comment." comes "The READMEs of `integration-tests` and `query-lib`
  keep no class list either and point to the script."; after "prints a module's classes with their comments" comes
  " (`--tests` prints its test sources instead)".
- "Not yet done" stays as it is: other rules files and module READMEs still list classes by hand.
- Rejected alternatives get: "Class tables written into a README by a script from the class comments (a second copy of
  each comment)."
- `**Changed:** 2026-12-30`; History: "- 2026-12-30: was only `marketplace-orchestrator` without a hand-written class
  list; now also the READMEs of `integration-tests` and `query-lib`, and the script lists test sources; reason: the
  `integration-tests` tables fell behind the code."

**Proof.**
- The listings give 156 and 24 `integration-tests` files and 10 `query-lib` classes, none without a comment; an unknown
  second argument exits 2. `marketplace-app` and `marketplace-orchestrator --tests` show the four new comments.
- The Java diff holds comment lines only; no build here, the full `ci.sh` at the close of the task compiles them.
- `generate-adr-index.sh`, then `bash docs/architecture/architecture-doc.sh` (the map holds the READMEs).
- `git add`, no commit; then node 14.2.1, "Resume here", the operational notes.

### Batch 14.2.2, 1 of 11: the counter rules file (own approval)

Written 2026-12-30; changed the same day by a plan review (3 findings, all taken). Approved and applied 2026-12-30.

**Node design.** Item 9 of improvement-248 moved into node 14.2 whole, so a module batch covers every hand description
of its rules file:
- a class list gives way to the pointer the orchestrator rules file has;
- a description of what a method does: what the method's comment lacks goes there;
- a description of a table: what its Liquibase `remarks` lack goes there; the table names under "Schema" stay, as in the
  already slimmed files;
- a rule that spans classes and a "why" stay under "Key constraints".

One module per batch, small ones first: counter, promotion, contact, provider-profile, feedback, taxon, auth,
marketplace-mcp, marketplace-rest-api, integration-tests, marketplace-app. The last batch also updates the "Not yet
done" sentence of ADR-008 (.claude) and runs the end checks of item 9: no rule file names a class or method that does
not exist, the line count of the rule files before and after, `check-rule-path-globs.sh` if a `paths:` line changed.

Changed 2026-12-30 on the owner's wish (small changes, too many approvals): after the first three, the files go in two
groups with one approval each: the four domain starters, then `marketplace-mcp`, `marketplace-rest-api`,
`integration-tests` and `marketplace-app` with the end checks.

**Facts of the counter list.** All are in the class comments or on the classes themselves (annotations of
`CounterAutoConfiguration`, the `implements` clause of `CounterPortImpl`, the exception `CounterService` throws), so no
comment changes.

**Exact edits** (`haiku-worker`).

A. `.claude/rules/counter-spring-boot-starter.md`: the four points under "What it owns" become:

````markdown
What each class does is its class comment; no list of classes is kept here. Before adding a class or looking for
one, print the list from the code:

    bash .claude/nav/scripts/list-classes.sh counter-spring-boot-starter

Without a shell, search this module's sources for the class comments.
````

B. `.claude/nav/scripts/README.md`: the three diagram lines that name who points to `list-classes.sh` (`RF`, `RQ`,
`RM`) become one, so the diagram stays true for every later batch and keeps the script's node:

```
    RR["module rules files and READMEs"] --> LC[list-classes.sh]
```

**Proof.** The listing prints every class of the module with a comment; the diff holds that block and the diagram
lines; then `bash docs/architecture/architecture-doc.sh --no-screenshot` (the map holds the scripts README). `git add`,
no commit.

**Bookkeeping** (main thread, part of this batch). Node 14.2.2 gets "◐ 1 of 11", "Resume here" names batch 2, the
operational notes get the agent call.

**Found, not part of this step.** The counter and promotion starters declare `@EnableJdbcRepositories` for a package
with no Spring Data repository (found 2026-12-30; the reason is under "Key constraints" of the promotion rules file).

### Batch 14.2.2, 2 of 11: the promotion rules file (own approval)

Written 2026-12-30; changed the same day by a plan review (3 findings, all taken). Approved and applied 2026-12-30.

**Facts of what goes.** The classes and their roles are in the class comments. What the repository methods do is in
their names, in the Javadoc of `PromotionPlacementPort` and, for the read of known reasons only, under "Key
constraints": no method comment is added. The unique index is in the changelog itself. That a row exists while the entry
is promoted binds every writer of a reason, so it moves to "Key constraints"; no `remarks` is edited and no database is
touched.

**Node design, added.** The line "Autoconfiguration entry point" goes as well: it names one class, which the listing
prints with its comment. The last batch removes that bare line from the advertisement, attachment, audit and user rules
files; where the line carries a reason (the orchestrator file), the reason stays.

**Exact edits** (`haiku-worker`), `.claude/rules/promotion-spring-boot-starter.md` only.

A. The three points under "What it owns" and the "Autoconfiguration entry point" line become:

````markdown
What each class does is its class comment; no list of classes is kept here. Before adding a class or looking for
one, print the list from the code:

    bash .claude/nav/scripts/list-classes.sh promotion-spring-boot-starter

Without a shell, search this module's sources for the class comments.
````

B. Under "Schema", the text from "Table:" to the end of the section becomes the one line "Table: `promotion_placement`".

C. Under "Key constraints", after the point that starts "Each reason has exactly one writer", a new point:

````markdown
- A placement has no period: the writer of its reason adds the row while the entry is promoted and removes it when it
  stops.
````

**Proof.** The listing prints every class of the module with a comment; the diff holds these three places. No map
rebuild: the map does not hold the rules files. `git add`, no commit.

**Bookkeeping** (main thread, part of this batch). Node 14.2.2 gets "◐ 2 of 11"; in "Resume here" the "State" line names
batches 1 and 2 and "Next" names batch 3; the operational notes get the agent call.

### Batch 14.2.2, 3 of 11: the contact rules file (own approval)

Written 2026-12-30; changed the same day by a plan review (3 findings, all taken). Approved and applied 2026-12-30.

**Facts of what goes.** The classes and their roles are in the class comments, except two: `ContactInfo` does not say it
holds phone, Telegram and Viber, and `ContactView` says "only inserted" although the retention cleanup deletes old rows.
What the methods do is in their names and Javadoc; the Javadoc of `ContactPort.countViewsThisMonth` lacks that only
reveals of the current value are counted, so F adds it. Why `save` looks the row up first is in the module README. The
tables are described by their `remarks` and indexes. The counting rule binds every caller of `recordView`, whose value
parameter may be null, so it goes under "Key constraints" too. No `remarks` is edited.

**Exact edits** (`haiku-worker`).

A. `.claude/rules/contact-spring-boot-starter.md`, under "What it owns": the four points and the "Autoconfiguration
entry point" line become:

````markdown
What each class does is its class comment; no list of classes is kept here. Before adding a class or looking for
one, print the list from the code:

    bash .claude/nav/scripts/list-classes.sh contact-spring-boot-starter

Without a shell, search this module's sources for the class comments.
````

B. The same file, under "Schema": the text from "Tables:" to the end of the section becomes the one line
"Tables: `contact_info`, `contact_view`".

C. The same file, under "Key constraints", after the point about `ContactRepository.save`, a new point:

````markdown
- A reveal is counted only while its `revealed_value` equals that channel's current value in the `contact_info` row of
  the same entity, so a reveal recorded against an advertisement is stored but not counted; a caller of `recordView`
  passes the value it showed.
````

D. Class comment of `ContactInfo`: `/** The phone, Telegram and Viber of an owning entity: at most one row per entity (a PROVIDER_PROFILE), no FK, resolved only via ContactPort. */`

E. Class comment of `ContactView`: `/** One reveal/click event of a contact channel: never updated, and deleted only by the retention cleanup. */`

F. Three comments of `ContactPort` (`platform-commons`).

````java
/**
 * Owns contact_info (phone/telegram/viber attached to an owning entity; only PROVIDER_PROFILE owns contacts) and
 * contact_view (reveal/click events, never updated, deleted only by the retention cleanup), generic over the owning
 * entity. No knowledge of provider-profile or advertisement internals. Implementation lives in
 * contact-spring-boot-starter.
 */

/** Reveal counts per channel for the current calendar month, counting only reveals that showed the current value
 *  in the same entity's {@code contact_info}; a channel with none is omitted. */

/** Deletes the {@code contact_info} row for this entity, if any; the {@code contact_view} history is not touched. */
````

**Proof.** The listing prints every class of the module with a comment; the diff of the Java files holds comment lines
only; then `bash docs/architecture/architecture-doc.sh --no-screenshot` (the map shows the entity comments). No build or
tests: no code line changes, the closing CI run compiles it. `git add`, no commit.

**Bookkeeping** (main thread, part of this batch). Node 14.2.2 gets "◐ 3 of 11"; in "Resume here" the "State" line names
batches 1 to 3 and "Next" names batch 4; the operational notes get the agent call and the map run.

**Found, not part of this step.** The `remarks` of `contact_view` and of its `created_at` column say "only inserted" and
"write-only" although the retention cleanup deletes old rows. An edited `remarks` costs a database reset, so it waits for
the next schema change of this module. ADR-002 (contact-spring-boot-starter) says a reveal on an advertisement is
"counted per advertisement", but the count query needs a `contact_info` row, which an advertisement never has; whether
the record or the query is wrong is the owner's question.

### Batch 14.2.2, 4 to 7 of 11: the provider-profile, feedback, taxon and auth rules files (one approval)

Written 2026-12-30; changed the same day by a plan review (1 finding, taken). Approved and applied 2026-12-30.

**Facts of what goes.** Most of them are in the class comments, the port Javadoc, the code and the `remarks` of the tables.
What is nowhere else moves into a comment or "Key constraints": that the provider-profile starter fills no display field,
and the refusals of a taxon's update, soft-delete and restore. The refusals of an API key revoke are also in the auth
README: they move to the `ApiKeyPort` comment and the README sentence goes. One class comment is wrong: `ProviderProfile`
says it holds a city, but the city is a taxon assignment. The `/mcp` address among the audiences is checked at start with
its own message. No `remarks` is edited.

**Exact edits** (`haiku-worker`).

A. In each of the four rules files, under "What it owns", everything from the first point to the "Autoconfiguration
entry point" line (in the auth file with its "Sign-in server" part) becomes the pointer of the earlier batches, with the
module's own name:

````markdown
What each class does is its class comment; no list of classes is kept here. Before adding a class or looking for
one, print the list from the code:

    bash .claude/nav/scripts/list-classes.sh <module>

Without a shell, search this module's sources for the class comments.
````

B. Under "Schema", the table descriptions become one line of names (the provider-profile file has only the name already):
- feedback: "Tables: `feedback_content`, `feedback`, `feedback_rating`, `feedback_comment`, `feedback_aggregate`"
- taxon: "Tables: `taxon`, `taxon_translation`, `taxon_assignment`" (the three points and the index paragraph go too)
- auth: "Tables: `api_key`, `oauth2_registered_client`, `oauth2_authorization`, `oauth2_authorization_consent`, `oauth2_refresh_token_use`"

C. The provider-profile file, under "Key constraints", after the point about `ProviderProfilePortImpl`, a new point:

````markdown
- This starter fills no display field of `ProviderProfileDto`; a new one is added to
  `ProviderProfileDisplayEnrichmentService` in `marketplace-orchestrator`, not here.
````

D. Class comment of `ProviderProfile`: `/** A provider's catalog profile -- kind and about text, its city and categories being taxon assignments -- created lazily on the actor's first "become a provider" save, at most one row per actor. */`

E. Three method comments of `TaxonPort` (`platform-commons`): update, soft-delete, restore.

````java
/** Updates all translations of the entry; an incomplete translation throws {@code IllegalArgumentException}, an
 *  unknown id {@code NoSuchElementException}, a soft-deleted entry {@code TaxonDeletedException} and a
 *  {@code version} other than the one last read {@link org.ost.platform.core.StaleWriteException}. */

/** Soft-deletes the entry and, with an actor id and the audit starter present, records it; a stale {@code version},
 *  an unknown id or an already deleted entry throws {@link org.ost.platform.core.StaleWriteException}. */

/** Restores a soft-deleted taxon entry and, when an actor id is given and the audit starter is present, records the
 *  restore in the audit log; an unknown id throws {@code NoSuchElementException}, an entry that is not deleted
 *  {@code TaxonNotDeletedException}. */
````

F. A comment for `ApiKeyPort.revoke` (`platform-commons`), which has none:

````java
/** Revokes the actor's key; an unknown key or one of another actor throws {@code NoSuchElementException}, an already
 *  revoked one {@code ApiKeyAlreadyRevokedException}. */
````

G. `auth-spring-boot-starter/README.md`, under "What it provides": the sentence "`revoke` fails with not-found for an
unknown or foreign key, and with an already-revoked error (`ApiKeyAlreadyRevokedException`) for a key that is already
revoked." is deleted; the point ends at "all scoped to a single actor's own keys."

**Proof.** The listing prints every class of the four modules with a comment; the diff of the Java files holds comment
lines only; then `bash docs/architecture/architecture-doc.sh --no-screenshot` once. No build or tests: no code line
changes, the closing CI run compiles it. `git add`, no commit.

**Bookkeeping** (main thread, part of this batch). Node 14.2.2 gets "◐ 7 of 11"; in "Resume here" the "State" line names
batches 1 to 7 and "Next" names the last group; the operational notes get the agent call and the map run.

### Batch 14.2.2, 8 to 11 of 11: the MCP, REST API, integration tests and application rules files, and the end checks

Written 2026-12-30; changed the same day by a plan review (8 findings, all taken). Approved and applied 2026-12-30.

**Facts of what goes.** The roles of the classes are in the class and method comments, the endpoint annotations, the code
and the `pom.xml` comments. What is nowhere else is a rule, and each moves to "Key constraints". No Java file changes.

**Correction of batches 4 to 7.** The bare line "Autoconfiguration entry point" stayed in the provider-profile, feedback,
taxon and auth rules files, against their plan; the check of that diff missed it. Step E removes it.

**Exact edits** (A to F and H `haiku-worker`; G and the checks main thread).

"The pointer" below, with the module's own name for `<module>`:

````markdown
What each class does is its class comment; no list of classes is kept here. Before adding a class or looking for
one, print the list from the code:

    bash .claude/nav/scripts/list-classes.sh <module>

Without a shell, search this module's sources for the class comments.
````

A. `.claude/rules/marketplace-mcp.md`. The three points under "What it owns" become the pointer. Under "Key constraints":
- the point that starts "A tool is named after" gets the sentence "Tools are grouped in one class per REST controller; a
  class that departs from this says so in its comment.";
- two new points at the end:

````markdown
- The allowed origins of `/mcp` come from `marketplace.mcp.allowed-origins`; never derive one from the request's `Host`.
- `RestApiClient` never retries a call: after a transport failure a change may already have been made.
````

B. `.claude/rules/marketplace-rest-api.md`. Under "What it owns", everything from the first point to the
"Autoconfiguration entry point" line, that line included, becomes the pointer; the "OpenAPI/Swagger" paragraph stays.
New points at the end of "Key constraints":

````markdown
- A request or response record that no other class needs is a public static record inside its controller; the error
  bodies live in `org.ost.restapi.api.error`, because the advice there serves every controller.
- `ETagUtil` is the only place that turns a `version` into an `ETag` or reads it from `If-Match`; `id` and `version` are
  never body fields a caller writes, only the path and the header.
- A snapshot restore requires `If-Match` and is delegated to `SnapshotRestoreService` of `marketplace-orchestrator`.
- A paged list endpoint builds its response with `org.ost.restapi.api.paging`, and a `?sort=` allow-list holds `Fields.*`
  constants of the DTO the list query returns. The taxon list is reference data: it returns the whole set, with no paging.
- A `/history` endpoint answers through `ActivityHistorySupport`, so no resource controller maps history itself; every
  response with audit changes, the global timeline included, passes them through its `plainChanges`, so only field and
  media entries go out.
- A `PATCH` endpoint applies the merge patch to its write record with `MergePatchSupport` and saves the merged record
  through the same path as `PUT` where the resource has one.
````

C. `.claude/rules/integration-tests.md`.
- In "Rejected alternative" the words "see `SharedEnvConfig` below" become "see the class comment of `SharedEnvConfig`".
- In the "Level 1" point the sentence 'See "What it owns" below for the shared scaffolding every Level 1 test uses.' goes.
- The points under "What it owns" become:

````markdown
What each class does is its class comment; no list of classes is kept here. Before adding a class or looking for
one, print the list from the code, the shared scaffolding by the first line and the test classes by the second:

    bash .claude/nav/scripts/list-classes.sh integration-tests
    bash .claude/nav/scripts/list-classes.sh integration-tests --tests

Without a shell, search this module's sources for the class comments.
````

- Under "Reusable test support (steps/blocks)", everything before "Usage in `AdvertisementRepositoryTest`:" becomes:

````markdown
Mirrors the Playwright convention: extract to a shared file only once two or more consumers need the same
helper, keep spec/test-specific logic local otherwise. Shared support lives under `src/main/java`, so tests import
it without a test-jar dependency.

- A Spring test names its auto-configurations: `@SpringBootTest(classes = ...)` starts none by itself. A
  `*RepositoryTest` or `*TransactionTest` with its own `TestConfig` applies `@RepositoryTestAutoConfig`, never a copy
  of the list.
- A test that needs an optional port `RepositoryTestSupport` has no bean for declares its own `ComponentFactory` bean.
- A `*RepositoryTest` cleans with `TestDataCleaner.cleanAll`, never `cleanTables`: every class shares one container, so
  rows of another domain stay otherwise. A new domain's tables go into `cleanAll` in FK-safe position.
````

- New points at the end of "Key constraints":

````markdown
- The repo-root `.env` is committed and holds only non-secret, dev-only values; production secrets come from the CI or
  deploy environment.
- A unit test of pure logic that has no other home (for example of a `platform-commons` DTO) lives here too.
````

D. `.claude/rules/marketplace-app.md`, "Package structure": the lines from `config/` to `ui/views/services/` become:

````markdown
What each class does is its class comment; no list of classes is kept here. Before adding a class or looking for
one, print the list from the code:

    bash .claude/nav/scripts/list-classes.sh marketplace-app

Without a shell, search this module's sources for the class comments.

Where a class goes:

- `config/` — app-level Spring configuration, by sub-domain (`config/db/`, `config/ui/`, `config/seo/`,
  `config/health/`, `config/auth/` with the sign-in server's login chain and the site's own OIDC client)
- `services/auth/` — authentication and the current user
- `services/i18n/` — translation keys, the translation service, locale and date formatting
- `services/security/` — role and ownership checks for the UI, delegating to `marketplace-orchestrator`
- `spi/` — thin, dedicated forwarders over a UI-shell resource, one interface for each resource, implementing
  forwarder SPIs that `marketplace-orchestrator` declares. A class that already owns the resource implements its
  interface in its own package instead. Who implements which:
  `bash .claude/nav/scripts/list-classes.sh marketplace-orchestrator`; the pattern:
  `.claude/rules/marketplace-orchestrator.md`, "Forwarder SPI pattern".
- `ui/core/` — the base contracts and defaults of UI components and their factories
- `ui/auth/` — the pages of the sign-in server: templates under `templates/auth/`, styles under
  `static/auth-assets/`, `auth.*` message keys
- `ui/dto/` — shared UI DTOs
- `ui/mappers/` — UI-form ↔ DTO mappers
- `ui/query/` — query-bar infrastructure (`filter/`, `sort/`, `elements/`, `utils/`)
- `ui/views/components/` — reusable Vaadin UI components (`audit/`, `attachment/`, `fields/` for the field wrappers)
- `ui/views/main/` — the main view, the header with its account, settings and dialog parts, and one folder for each tab
  under `tabs/`
- `ui/views/rules/` — behaviour interfaces that views share
- `ui/views/utils/` — pure static utilities only (`*Util` classes)
- `ui/views/services/` — UI-layer Spring services; `*Binding` beans live in the same subpackage as the service they support
````

E. The line "**Autoconfiguration entry point:** …" and the empty line before it go from the advertisement, attachment,
audit, user, provider-profile, feedback, taxon and auth starter rules files.

F. `.claude/commands/sync-docs.md`, so a sync run does not write the lists back, and `.claude/nav/flows.md`:
- 'factual corrections only, such as "What it owns" after classes were added or removed and stale package paths; never
  rewrite prose.' becomes "factual corrections only, such as a stale class name or package path; never rewrite prose,
  and never add a list of classes.";
- in the line on checking every concrete claim, '"What it owns" lists, ' goes;
- in the line on a module's and a script group's `README.md`, "names every class, endpoint, package or script the diff
  touched or removed, and holds no stale reference." becomes "names every endpoint, package or script the diff touched
  or removed, holds no list of classes and no stale reference.";
- `.claude/nav/flows.md`, the `module-readme-standards` row: "`Key classes`" becomes "`Data flow`", the section the
  skill has now.

G. ADR-008 (.claude) through `/record-decision change`, then `bash .claude/nav/scripts/generate-adr-index.sh`.
- The first two sentences of "Decision" become: "No module's rules file keeps a hand-written list of its classes, and
  neither do the READMEs of `marketplace-orchestrator`, `integration-tests` and `query-lib`: what a class does is its
  class comment. Where such a list was, the file points to the script; the rules files of the `advertisement`,
  `attachment`, `audit` and `user` starters point to the architecture map instead."
- "Not yet done: …" (both sentences) becomes: 'Not yet done: the type lists of the `platform-commons` README, of the
  "Key packages" table of the `marketplace-app` README and of the `html-sanitizer-lib` README are still written by hand.'
- New "History" line: "- 2026-12-30: was rules files of modules other than `marketplace-orchestrator` still listing
  classes by hand; now no rules file does; reason: each such list was a second copy of the class comments."

H. `.claude/rules/java-class-patterns.md`, the "Sorting" point, found by the review: "`OrderByBuilder.build(sort, aliasMap)`"
becomes "`OrderByBuilder.build(sort, List<SortField>)`", the signature the code has.

**Checks and proof.**
- A search of all sources for every class and method named in backticks in the rules files (it compares names, not
  signatures). Run before the edits: what
  it does not find is counter-examples, placeholders and names of libraries or tools, nothing to fix. Run again after.
- Line count of the rules files: 2696 before node 14.2.2, 2654 now; counted again after.
- No `paths:` line changes. The edit hook still runs `check-rule-path-globs.sh` on each edited rules file; today it
  reports only the known match of `scripts.md`, which is not edited. No Java file, README or ADR title changes, so no map
  rebuild. `git add`, no commit.

**Bookkeeping** (main thread, part of this batch). Node 14.2.2 gets "✅" with the two line counts, node 14.2 "◐ 2 of 3",
node 14.2.3 gets the class block of the `html-sanitizer-lib` README added to its title;
in "Resume here" the "State" line names node 14.2.2 and "Next" names node 14.2.3; the operational notes get the agent
call and the command.

### Batch 14.2.3 (own approval): the type lists of three READMEs give way to list-classes.sh

Written 2026-12-30. Changed the same day by a plan review (6 findings, all taken; 4 and 6 as notes for 14.6). Approved and applied 2026-12-30.

**Why.** These are the type lists ADR-008 still names as not done. The one in `platform-commons/README.md` fell behind: 35 of 115 types
are not named, the `contact`, `feedback` and `promotion` contracts among them.

**Design.** As in 14.2.1: each list gives way to the command that prints it. A fact that only a list held goes to the
comment of its method first. Sentences beside the lists that the code contradicts, or that the same README says twice,
are corrected. The type names in "Data flow" and "Dependencies" of other READMEs stay: the README standard asks for them.
The feature list of the `auth` starter README stays too: it says what behaviour no listing of class comments prints.

**Exact edits** (`haiku-worker`).

A. `platform-commons/README.md`: everything from `## What it provides` up to `## Dependencies` becomes:

````markdown
## What it provides

The contracts of every domain, one package per domain under `org.ost.platform`, and in `core` the types shared by all
of them. What a type does is its class comment, not restated here. From the repository root,
[`list-classes.sh`](../.claude/nav/scripts/list-classes.sh) prints the types by package, and under each SPI interface
the classes that implement it and that use it:

```bash
bash .claude/nav/scripts/list-classes.sh platform-commons
```

## Package structure

A domain package is split by the role of its types: `<domain>.spi` (the `*Port` and `*Hook` interfaces modules call
each other through), `<domain>.dto` (data carriers crossing module boundaries) and `<domain>.model` (narrow domain value
types, enums, exceptions and constants); a domain has only the ones it needs. `audit.api` (the contract the snapshot
classes implement) and `attachment.util` (a shared utility) are further sub-packages, and `counter` keeps its types
beside its `spi`. This split, not a single flat package per domain, lets a consumer depend on just the DTO shapes without
pulling in SPI contracts it doesn't need.

````

B. `marketplace-app/README.md`.
- In the first paragraph the sentence from "Depends on" to "composes cross-domain use cases." goes ("Dependencies" says it).
- `## Key packages` with its table, up to `## UI patterns`, becomes:

````markdown
## Key packages

What a class does is its class comment, not restated here. From the repository root,
[`list-classes.sh`](../.claude/nav/scripts/list-classes.sh) prints the classes by package:

```bash
bash .claude/nav/scripts/list-classes.sh marketplace-app
```

Which package a new class goes into: "Package structure" in
[`.claude/rules/marketplace-app.md`](../.claude/rules/marketplace-app.md).

````

- `- Vaadin 25, Spring Boot 4, Spring Security, Spring Boot Actuator` becomes
  ``- Vaadin, Spring Boot, Spring Security, Spring Boot Actuator (versions in the root [`pom.xml`](../pom.xml))``.

C. `html-sanitizer-lib/README.md`: from `## Package structure` up to the `---` before `## Admission criterion` becomes:

````markdown
## Package structure

What a class or method does is its own comment, not restated here. From the repository root,
[`list-classes.sh`](../.claude/nav/scripts/list-classes.sh) prints the classes by package:

```bash
bash .claude/nav/scripts/list-classes.sh html-sanitizer-lib
```

````

D. `HtmlSanitizer.sanitize` (no comment today) gets
`/** Strips markup other than formatting, links, blocks and {@code <pre>}, then refuses a text whose visible part is longer than the maximum; null or blank input comes back as it is. */`

E. `.claude/rules/html-sanitizer-lib.md`: the paragraph under the heading (method names and the three services that call
them) becomes: "Plain Java library, no Spring Boot autoconfiguration, no domain knowledge — mirrors `query-lib`'s shape.
It is the one shared sanitizer of rich-text input for the starters; what its methods do is their comments."

F. `.claude/rules/platform-commons.md`.
- "What is a Port?": the three lines from "A `*Port` interface is" to "classes." become "A `*Port` interface is the SPI
  shape a domain starter implements for other modules to call (`marketplace-orchestrator` or another starter, never
  `marketplace-app`), e.g. `AdvertisementPort`, `UserPort`. The caller depends only on the interface, never on the
  starter's own classes."
- The `*Port` table row: "marketplace → starter | marketplace calls the starter (commands, queries)" becomes
  "`marketplace-orchestrator` or a starter → the implementing starter | the caller asks the starter (commands, queries)";
  the ten example names become "`AuditPort`, `UserPort`", the rest of the cell stays.
- "`*.api`" bullet: becomes "`*.api` — contracts a data class implements so a starter can read it (`AuditableSnapshot`,
  implemented by the snapshot DTOs). Only `audit.*` has an `api` package." The two other "`*.api` markers" become
  "`*.api` interfaces".

**Decision record changes** (`/record-decision change`; main thread).
- ADR-008 of `.claude`: in Decision "neither do the READMEs of `marketplace-orchestrator`, `integration-tests` and
  `query-lib`" becomes "neither do the READMEs of `marketplace-orchestrator`, `integration-tests`, `query-lib`,
  `platform-commons`, `marketplace-app` and `html-sanitizer-lib`"; the "Not yet done" paragraph goes. History:
  "- 2026-12-30: was the type lists of the `platform-commons`, `marketplace-app` and `html-sanitizer-lib` READMEs still
  written by hand; now they point to the script; reason: the `platform-commons` one fell behind the code."
- ADR-002 of `platform-commons` (the wording drifted, the decision did not; `Verified: 2026-12-30`): the `*.api` bullet
  becomes "contracts a data class implements so a starter can read it. Only `audit.*` has an `api` package."; "`*.api`
  markers" becomes "`*.api` interfaces"; in Context "passive marker types" becomes "passive data contracts".
- ADR-003 of `platform-commons` (same case; `Verified: 2026-12-30`): the rows become "`*Port` | `marketplace-orchestrator`
  or a starter → the implementing starter | Service facade: the caller issues commands/queries to the starter" and
  "`*Hook` | starter → `marketplace-orchestrator` or `marketplace-app` | Starter calls back for domain data or events";
  the two "Current ... interfaces" lists become "Which interfaces exist is not listed here: `bash
  .claude/nav/scripts/list-classes.sh platform-commons` prints each with its implementors and users."

**Noted for 14.6** (found by the plan review, not changed here): the type list by package in ADR-001 of
`platform-commons`; ADR-001 of `html-sanitizer-lib` names two of the three services that use the sanitizer; the feature
list with class paths in the `auth` starter README; "marketplace → starter" or "marker interface" in passing in ADR
texts of `platform-commons`, `marketplace-app` and `audit-spring-boot-starter`.

**Proof.**
- The listings of the three modules give 115, 225 and 1 types, none without a comment.
- A second `haiku-worker` with no context reads the removed text (`git diff`), the class and method comments in the
  sources and the three new READMEs, and reports a fact that no comment or remaining section holds, and a sentence that
  repeats a class comment (the independent check of `module-readme-standards`).
- The Java diff is one comment line; no build here, the full `ci.sh` at the close compiles it.
- `generate-adr-index.sh`, then `bash docs/architecture/architecture-doc.sh` (the map holds these READMEs and the port
  glossary of the rules file).
- `git add`, no commit; then node 14.2.3, node 14.2, node 14 (2 of 8), "Resume here", the operational notes.

### Batch 14.2.4 (own approval): the class-listing script and every pointer to it go

Written 2026-12-30 from the owner's decision (the command is not needed, it goes with the pointers to it), corrected
after one plan review (8 findings, 7 taken; not taken: asking again whether every README stays in the map). Approved
2026-12-30.

- `.claude/nav/scripts/list-classes.sh` is deleted, its `--tests` mode with it. 13 rules files say to search the
  sources instead; 6 module READMEs and the README of the scripts folder lose the command and what it left empty.
- ADR-008 (`.claude`) changes; ADR-009 (`.claude`) and ADR-003 (`platform-commons`) lose their reference to it.
- Lost: one command that lists every type and every test class of a module, and the implementors of the
  orchestrator's own forwarder interfaces.

### Node 14.9 (own plan before the work): module READMEs follow the README standard

The owner's word of 2026-12-30: the rule about "Data flow" is followed strictly. The 19 module READMEs read against
`module-readme-standards` (form only, no flow checked against the code):
- "Data flow" is in 13 (11 starters, REST API, MCP). Not in `marketplace-orchestrator`, which has a real flow, nor in
  `marketplace-app`, `platform-commons`, `query-lib`, `html-sanitizer-lib`, `integration-tests` (the standard lets a
  module that is not a starter use other sections).
- `auth`: the sign-in server has no "Data flow", and "What it provides" describes it class by class.
- `attachment`, `feedback`: "Data flow" tells what single methods do.
- `marketplace-rest-api`: "Data flow" mixes the path of a request with limit values and property names.
- "Schema" of `auth`, `audit`, `provider-profile`, `taxon` describes tables and columns, whose one home is the
  `remarks` of the changelog.

The order of the standard: class comments first, then each README, then an independent check by a fresh agent. Class
names stay in "Data flow": the standard asks for the classes in their real order.

Found for 14.9.2: the `advertisement` README says the category and city restriction is skipped when the taxon starter is
absent; `AdvertisementService.resolveTaxonPredicate` calls `ComponentFactory.get()`, which throws.

### Batch 14.9.1 (own approval): READMEs of `contact`, `counter` and `promotion`

Changed after a plan review (7 findings, all taken).

**Design.** "Data flow" keeps only the path: entry, classes in order, the table where it ends. "What it provides" keeps
capabilities. What a method does is already in the `*Port` and `Counter` contracts of `platform-commons`, so it leaves
the README and is not written again on the implementation. The reason a starter is its own module is in its decision
record. `contact` declares `query-lib` and imports nothing from it: the dependency goes.

**Exact edits** (`haiku-worker`).

A. `contact-spring-boot-starter/README.md`. The first paragraph becomes: "Auto-configures contact data and reveal
analytics for an owning entity." The sections "What it provides" and "Data flow" become:

````markdown
## What it provides

- One contact row per owning entity: read, saved and deleted.
- Reveals of contacts, recorded and counted per channel for the current month, and removed after the retention window.
- **SPI implementation:** `ContactPort` (`platform-commons`), consumed by `marketplace-orchestrator`.

## Data flow

A `ContactPort` call goes to `ContactPortImpl`, then `ContactService`, then `ContactRepository`:
- `find` reads `contact_info`, `delete` removes from it, `countViewsThisMonth` reads `contact_view` and `contact_info`.
- `save` reads the row of the entity, then writes `contact_info` through `ContactInfoCrudRepository`.
- `recordView` writes a `contact_view` row through `ContactViewCrudRepository`.

The cleanup starts without the port: the scheduler of `ContactAutoConfiguration` → `ContactService.cleanup` →
`ContactRepository` → `contact_view`.
````

In "Dependencies" the `platform-commons` line becomes "- `platform-commons` —
`ContactPort`/`ContactInfoDto`/`ContactViewCountDto`/`ContactChannel` (`contact.*`) is this module's own compile-time
contract; from `core` it takes `EntityType`, the generic entity key, and `StaleWriteException`." and the `query-lib`
line goes. The `query-lib` dependency goes from the module's `pom.xml`.

B. `counter-spring-boot-starter/README.md`, the same two sections become:

````markdown
## What it provides

- One table, `rate_limit_counter`; its columns are explained in the `remarks` of
  [`01-counter-schema.xml`](src/main/resources/db/counter-changelog/changes/01-counter-schema.xml).
- **SPI implementation:** `CounterPort` (`platform-commons`), called through `RateLimiter.of`.
- Cleanup of expired counters on the shared `app.cleanup` schedule.

## Data flow

`CounterPort.counter` goes to `CounterPortImpl`, then `CounterService`, which creates a `DatabaseCounter` for the
limit. Each call of that counter goes through `KeyHash` to `CounterRepository` and `rate_limit_counter`.

The cleanup starts without the port: the scheduler of `CounterAutoConfiguration` → `CounterCleanupService` →
`CounterRepository` → `rate_limit_counter`.
````

The comment of `CounterRepository.tryIncrement` gets the one fact no contract or comment holds: `/** Adds one in a single
statement while the count is below the maximum or the window is over; a concurrent call waits on the row and reads the
committed count; true when a row was added or changed. */`

C. `promotion-spring-boot-starter/README.md`. The first paragraph becomes: "Auto-configures promotion placements: the
reasons for which entries are lifted out of the catalog, with no column on any domain table." The same two sections
become:

````markdown
## What it provides

- Which entries are promoted and for what reason, kept in one table for every entity type.
- Reading the promoted entries of a type, and replacing, adding and removing the entries of one reason.
- **SPI implementation:** `PromotionPlacementPort` (`platform-commons`), consumed by `marketplace-orchestrator`.

## Data flow

A `PromotionPlacementPort` call goes to `PromotionPlacementPortImpl`, then `PromotionPlacementService`, then
`PromotionPlacementRepository`, which reads or writes `promotion_placement`.
````

**Proof.**
- `bash scripts/build-and-test.sh --unit --integration` (`contact` builds and runs without `query-lib`).
- A second `haiku-worker` with no context reads the diff, the sources of the three modules, their contracts in
  `platform-commons` (`contact`, `counter`, `promotion`, `core/RateLimiter`) and the three READMEs, and reports a removed
  fact that no comment or section holds, and a README sentence that repeats a comment.
- `bash docs/architecture/architecture-doc.sh` (the map holds these READMEs); `git add`, no commit.
- Nodes 14.9.1, "Resume here" and the operational notes are updated.

### Batch 14.9.2 (own approval): READMEs of the other modules

**Plain-language:** the description page of every remaining module gets the same shape as the first three: what the
module is, what it offers, how a request travels through it, what it depends on. Details that belong to one piece of
code stay in that code, the few that lived only in a description move next to the code, and the wrong statements go.

**Topic:** the `README.md` of the eight other starters under `/app` and of `marketplace-rest-api`, `marketplace-mcp`,
`marketplace-orchestrator`, `marketplace-app`, `platform-commons`, `query-lib`, `html-sanitizer-lib`,
`integration-tests`, with the comments and other edits listed below.
**Agent:** yes. **Model:** `haiku` applies the texts and comments; `sonnet` checks the result afterwards.
**Input:** the module descriptions as they are now, and the code comments that already hold their details.
**As it was:** the descriptions retell single methods, repeat limits, database columns and library lists that have
their own place, and some statements are wrong:
- `advertisement`: says the category and city restriction is skipped without the taxon starter; the list fails.
- `attachment`: says the application reaches `AttachmentPort` itself; it goes through the orchestrator.
- `audit`: says only the orchestrator calls `AuditPort` (the user and taxon starters do too), and that
  `marketplace-app` supplies media data (the orchestrator does).
- `feedback`: says a confirmed violation stays hidden permanently; an approval restores it.
- `marketplace-orchestrator`: no "Data flow", and a hand-written count of starters.
- `marketplace-app`: the list of views lacks provider profiles and moderation.
- `integration-tests`: the introduction names starter tests only; orchestrator, REST and MCP tests live there too.
- `query-lib`: the example uses string literals its own rule forbids, and the operator table is kept by hand.
- the counter table's description names a "shared switch" that does not exist.

**Result:** the texts below. Side effects: the changed `remarks` is expected to change the checksum of
`01-counter-schema`. The next local Compose deploy wipes and recreates the development database and file storage by
itself (`scripts/deploy-and-run.sh`). An existing local cluster has no such step: its migration Job is expected to
fail until the cluster is deleted before the next `bash scripts/k8s.sh` (`kind delete cluster --name advertisement`,
its data is lost). In improvement-226 the README variant A is already done (2026-10-24); this batch takes the open
decision 2 as variant B and does its step 6b.

**After the edits:** `bash scripts/build-and-test.sh --unit --integration`; the check of the descriptions by a
separate agent (no lost fact, nothing wrong, nothing repeated from a comment); `bash docs/architecture/architecture-doc.sh`;
node 14.9.2, "Resume here" and the operational notes are updated; `git add`, no commit. A correction the check asks
for is a new approval.

#### Comments added or extended (one line each)

| File | Place | Comment |
|---|---|---|
| `AdvertisementRepository` | above `updateCreationChannel` | `/** Writes created_via with its own statement, so an ordinary save never changes it. */` |
| `ProviderProfileRepository` | above `updateCreationChannel` | the same line |
| `AuditReadService` | above `withSameTypePrevSnapshot` | `/** Each row's previous snapshot is the nearest older one of the same class, which need not be the row just before it. */` |
| `FeedbackRepository` | above `saveContent` | `/** A stale version is reported as StaleWriteException. */` |
| `FeedbackPort` | above `findByEntity` | `/** One page of the entity's entries, newest first, whatever their moderation status. */` |
| `DefaultTaxonPort` | above `resolveTranslation` | `/** The requested locale, then the default locale, then any translation. */` |
| `UserService` | above `save` | `/** Reads the account as active, so a soft-deleted one is not updated. */` |
| `UserService` | above `delete` | `/** Reads the account as active, so a soft-deleted one is not deleted again. */` |
| `ToolResults` | above `paged` | `/** A failed answer becomes an error result; otherwise the items with totalCount and hasMore from the headers, and the next page number. */` |
| `McpProperties` | class comment, replaced | `/** Binds the marketplace.mcp.* prefix: the REST API base URL and the browser origins allowed to call /mcp, where a {@code *} after the colon matches any port. */` |
| `OrderByBuilder` | class comment, replaced | `/** Builds a SQL ORDER BY clause from a Spring Data {@link Sort} and a {@link SortField} list carrying stable tiebreakers; a property no field names is skipped. */` |
| `PaginationSqlBuilder` | class comment, replaced | `/** Builds a SQL LIMIT/OFFSET clause from a Spring Data {@link Pageable}, adding its named parameters; empty for an unpaged request. */` |
| `platform-commons/pom.xml` | above `spring-boot-autoconfigure` | `<!-- Only for the @ConfigurationProperties binding of CleanupProperties. -->` |
| `platform-commons/pom.xml` | above `caffeine` | `<!-- The store of InMemoryCounter, the counter used when no counter starter is installed. -->` |

#### Other edits

- `counter-spring-boot-starter/src/main/resources/db/counter-changelog/changes/01-counter-schema.xml`, table
  `remarks`: the words "shared by every instance of the application when the shared switch is on" become
  "shared by every instance of the application".
- `.claude/rules/query-lib.md`, under "SqlCondition factory methods", the two lines that point to the README table
  become: "The operators are the factory methods of `SqlCondition`; no list of them is kept."
- `.claude/rules/marketplace-orchestrator.md`: "Every domain access still goes through `ComponentFactory<XPort>`
  against a `platform-commons` interface" becomes "Every domain access still goes through a `platform-commons`
  `*Port` interface" (mandatory starters' ports are injected directly, as the next bullet of that file says).
- `backlog/tasks/improvement-226-query-lib-reductions-from-optimize-run.md`: under the heading of step 6b the line
  "Done as variant B by improvement-285 node 14.9.2, with the factory-table line of step 7; steps 1-4, if run later,
  check the new README."; at decision 2 the words "**Answered: B.**"; in the Priority line and in "Current state"
  "the six decisions" becomes "the open decisions".
- `backlog/BACKLOG.md`, the row of improvement-226: "(six decisions open)" becomes "(decisions open)".

**Found, not in this batch:** `AuditDomainHook` declares `resolveNames` and `findExisting`, which nothing calls
through the interface (the audit starter calls only `castIfKnown`), and its Javadoc says the starter delegates all
three. A code change; recorded here only.

#### `advertisement-spring-boot-starter/README.md`

~~~~markdown
# advertisement-spring-boot-starter

Auto-configures advertisements: the `advertisement` table and everything done with it.

## What it provides

- Advertisement create, read, update and soft delete with optimistic locking, and restore.
- Filtered, sorted and paged lists, with an optional category and city restriction.
- Sanitizing of the HTML description and a cap on its visible length.
- How each advertisement was created (site or API).
- Scheduled removal of rows soft-deleted past the retention window.
- For account deletion: which accounts still own an advertisement, and clearing their other references.
- **SPI implementation:** `AdvertisementPort` (`platform-commons`), consumed by `marketplace-orchestrator`.

## Data flow

An `AdvertisementPort` call goes to `AdvertisementPortImpl`, then `AdvertisementService`, then
`AdvertisementRepository`, which reads or writes `advertisement`; a save goes on to `AdvertisementCrudRepository`.
For a list that carries a category or city, the service first takes the restriction from `TaxonPort`, and the
repository appends it to its page and count statements.

The cleanup starts without the port: the scheduler of `AdvertisementAutoConfiguration` →
`AdvertisementService.cleanup` → `AdvertisementRepository` → `advertisement`.

## Dependencies

- `platform-commons` — `AdvertisementPort` and its DTOs, `EntityType`, `CleanupProperties`, and `TaxonPort` for the
  category and city restriction: without the taxon starter a list still works, but one that asks for the restriction
  fails with `OptionalComponentUnavailableException`.
- `query-lib` — the filter, sort and pagination clauses.
- `html-sanitizer-lib` — the description.
- No Maven dependency on any sibling starter (enforced by this module's own `maven-enforcer-plugin` rule).
~~~~

#### `attachment-spring-boot-starter/README.md`

~~~~markdown
# attachment-spring-boot-starter

Auto-configures attachments — files and video links of any entity — with S3-compatible storage.

## What it provides

- Upload of files and of YouTube or allow-listed Vimeo links, also into a temporary batch that is committed or
  discarded.
- Soft delete, and restore of an entity's attachments to an earlier set.
- The main attachment and the count of each entity, for lists, computed on demand.
- A history of each entity's file names, for restore and the audit timeline.
- Scheduled removal of abandoned uploads, expired rows and stored objects that have no row.
- **SPI implementations:** `AttachmentPort`, `AttachmentAuditPort` (`platform-commons`), consumed by
  `marketplace-orchestrator`.

## Data flow

A port call goes to `DefaultAttachmentPort` or `AttachmentAuditPortImpl`, then `AttachmentService` or
`AttachmentSnapshotService`:

- A file upload goes through `AttachmentContentTypeValidator`, `StorageService` (`S3StorageService`) and
  `AttachmentRepository` to `attachment`; a video link takes `AttachmentVideoUtil` instead of the storage. A
  temporary upload stays in the storage with no row until it is committed.
- The history goes from `AttachmentSnapshotService` through `AttachmentSnapshotRepository` to `attachment_snapshot`;
  which calls of `AttachmentService` take a snapshot is said in its class comment.
- Delete and restore change `attachment` rows only.

The cleanup starts without the port: the scheduler of `AttachmentAutoConfiguration` → `AttachmentCleanupService` →
`AttachmentRepository`, `AttachmentSnapshotRepository` and `StorageService`.

## Dependencies

- `platform-commons` — the attachment ports, their DTOs and the allowed content types (`attachment.*`);
  `CurrentActorHook`, `CleanupProperties` and the entity types of `core`.
- No Maven dependency on any sibling starter (enforced by this module's own `maven-enforcer-plugin` rule).
~~~~

#### `audit-spring-boot-starter/README.md`

~~~~markdown
# audit-spring-boot-starter

Auto-configures the audit trail: the changes callers record are kept as snapshots and served back as history.

## What it provides

- An immutable entry for each create, update, delete or restore that a caller records.
- The history of one entity, a filtered, sorted and paged timeline across entities, and the stored snapshots for
  restore.
- Scheduled removal of entries past the retention window.
- **SPI implementation:** `AuditPort` (`platform-commons`), consumed by `marketplace-orchestrator` and by the
  starters that record their own changes.

## Data flow

An `AuditPort` call goes to `DefaultAuditPort`:

- A write goes to `AuditLogRepository`, which inserts into `audit_log`.
- The history of an entity and the timeline go to `AuditReadService`, then `AuditLogRepository`, and the result then
  passes the `AuditActivityEnrichHook` implementations; a count, the last snapshot and the newest entry ids stop
  before them.
- A snapshot for restore goes to `AuditLogRepository`, then `AuditDomainHook`.

The cleanup starts without the port: the scheduler of `AuditAutoConfiguration` → `AuditCleanupService` →
`AuditLogRepository` → `audit_log`.

## Dependencies

- `platform-commons` — `AuditPort`, the hooks the starter calls, `AuditableSnapshot` and the audit DTOs,
  `CleanupProperties`.
- `query-lib` — the filter and sort of the timeline.
- No Maven dependency on any sibling starter (enforced by this module's own `maven-enforcer-plugin` rule): what only
  a domain knows comes through the hooks, implemented by `marketplace-orchestrator`.
~~~~

#### `auth-spring-boot-starter/README.md`

~~~~markdown
# auth-spring-boot-starter

Auto-configures the credential domain: the API keys of `marketplace-rest-api` callers, and the sign-in server, an
OAuth 2.0 authorization server that issues signed passes to the site, web-chat assistants and the REST API.

## What it provides

- API keys of one account: issue (the raw key is returned once, only its hash is kept), resolve, list, revoke and
  delete all.
- The sign-in server (`org.ost.auth.server`), on when `marketplace.auth.server.enabled` is true: authorization code
  with PKCE and consent, open registration of clients and client metadata documents, signed passes with refresh.
- The site's own confidential client, so the site signs in through the server it runs.
- What the consent page shows about a pending authorization.
- Limits per client address on what can be done without signing in.
- Scheduled removal of stale sign-in rows.
- **SPI implementations:** `ApiKeyPort`, `SignInClientPort` (`platform-commons`), consumed by
  `marketplace-orchestrator`.

## Data flow

API keys: an `ApiKeyPort` call goes to `ApiKeyPortImpl`, then `ApiKeyService` with `ApiKeyHasher`, then
`ApiKeyRepository` and `api_key`.

Sign-in server: a protocol request enters the chain of `AuthorizationServerConfig`, behind `OpenEntranceLimitFilter`.

- The client is found by `CimdRegisteredClientRepository`: an id that is a URL goes through `CimdClientResolver`,
  `CimdDocumentFetcher` (with `CimdDnsResolver` and `CimdAddressPolicy`) and `ClientSettingsPolicy`; any other id
  comes from the stored table.
- A registration passes `ClientSettingsPolicy`.
- An authorization request is read by `DefaultScopeAuthorizationRequestConverter` and checked by
  `LocalhostRedirectUriValidator` and `AuthorizationRequestValidator` (`AllowedResources`).
- A token is made with `ResourceAudienceTokenCustomizer` and `PublicClientRefreshTokenGenerator`; a refresh goes
  through `PublicClientRefreshAuthenticationProvider` and `RefreshTokenReuseGuard`, which records the used token
  through `RefreshTokenUseRepository`.

Without a protocol request: the consent page's `SignInClientPort` call goes to `SignInClientPortImpl` and
`SignInClientService`; at start the site's client goes through `SiteClientRegistrar` to the stored clients; the scheduler of
`AuthorizationServerCleanupConfig` → `AuthorizationServerCleanupService` → `AuthorizationServerCleanupRepository`.

## Dependencies

- `platform-commons` — `ApiKeyPort` and `SignInClientPort` with their types, `AuthServerSessionKeys` (shared with the
  application's login chain), `RateLimiter` and `CleanupProperties`.
- No Maven dependency on any sibling starter (enforced by this module's own `maven-enforcer-plugin` rule).
~~~~

#### `feedback-spring-boot-starter/README.md`

~~~~markdown
# feedback-spring-boot-starter

Auto-configures rating and text feedback on an owning entity (today a provider profile), with its moderation.

## What it provides

- One entry per author and entity, editable within an edit window, and at most one reply to it.
- A rating aggregate per entity, kept with every write, and the entities of a type that reach given thresholds.
- Daily limits on entries and replies.
- Moderation: flag, approve, confirm and reject, and one paged queue of entries and replies.
- Removal of all feedback of one owning entity.
- **SPI implementation:** `FeedbackPort` (`platform-commons`), consumed by `marketplace-orchestrator`.

## Data flow

A `FeedbackPort` call goes to `FeedbackPortImpl`, then `FeedbackService`, then `FeedbackRepository`, which reads and
writes the feedback tables (plain saves go through its `*CrudRepository` classes).

- A saved text passes `HtmlSanitizer` first; a new entry or reply is then counted by a `RateLimiter`.
- A write that changes a rating or its visibility ends with `feedback_aggregate` recomputed in the same transaction.
- The moderation queue's filter by author name asks `UserPort` for the ids.

## Dependencies

- `platform-commons` — `FeedbackPort` and its types (`feedback.*`), `EntityType`, `StaleWriteException`,
  `RateLimiter`, and `UserPort` for the author filter: with no user starter that filter finds nothing.
- `html-sanitizer-lib` — the texts of entries and replies.
- `query-lib` — pagination.
- No Maven dependency on any sibling starter (enforced by this module's own `maven-enforcer-plugin` rule).
~~~~

#### `provider-profile-spring-boot-starter/README.md`

~~~~markdown
# provider-profile-spring-boot-starter

Auto-configures provider profiles: at most one per account, shown on the public Providers catalog.

## What it provides

- One profile per account, created on its first save, with optimistic locking and a real delete.
- Filtered, sorted and paged lists for the catalog, with a category and city restriction, limited and ordered by a
  scope the caller gives.
- Only a privileged actor can turn a profile into a `SUPPORT` one.
- Lookups for account deletion and reference checks, and a predicate that locks a profile inside another module's
  statement.
- How each profile was created (site or API).
- **SPI implementation:** `ProviderProfilePort` (`platform-commons`), consumed by `marketplace-orchestrator`.

## Data flow

A `ProviderProfilePort` call goes to `ProviderProfilePortImpl`, then `ProviderProfileService`, then
`ProviderProfileRepository`, which reads or writes `provider_profile`; a save goes on to
`ProviderProfileCrudRepository`. For a list that carries a category or city, the service first takes the restriction
from `TaxonPort`, and the repository applies it together with the caller's scope.

## Dependencies

- `platform-commons` — `ProviderProfilePort` and its types, and `TaxonPort` for the category and city restriction
  (read only): without the taxon starter a list still works, but one that asks for the restriction fails with
  `OptionalComponentUnavailableException`.
- `query-lib` — the filter, sort and pagination clauses.
- `html-sanitizer-lib` — the `about` text.
- No Maven dependency on any sibling starter (enforced by this module's own `maven-enforcer-plugin` rule).
~~~~

#### `taxon-spring-boot-starter/README.md`

~~~~markdown
# taxon-spring-boot-starter

Auto-configures the taxonomy: the category and city catalog, and the assignment of its entries to entities of other
domains.

## What it provides

- Catalog entries with names and descriptions per locale: create, update, soft delete, restore, sorted and paged
  lists.
- One assignment mechanism for any entity type, with usage counts.
- A category and city restriction that another domain appends to its own statement.
- **SPI implementation:** `TaxonPort` (`platform-commons`), consumed by `marketplace-orchestrator`,
  `advertisement-spring-boot-starter` and `provider-profile-spring-boot-starter`.

## Data flow

A `TaxonPort` call goes to `DefaultTaxonPort`, which calls `TaxonService` for the catalog and
`TaxonAssignmentService` for assignments, and builds the localised DTOs from what they return.

- A catalog write goes through `TaxonRepository` (a plain save goes on to `TaxonCrudRepository`) to `taxon`; create
  and update also write `taxon_translation` through `TaxonTranslationRepository`. The change is then recorded through
  `AuditPort` when the actor is known.
- An assignment write checks the ids and types in `TaxonRepository`, then goes to `TaxonAssignmentRepository` and
  `taxon_assignment`.
- The category and city restriction is built by `TaxonAssignmentRepository` and not run here.

## Dependencies

- `platform-commons` — `TaxonPort` and its types, `EntityType`, and `AuditPort` (without the audit starter a write is
  not recorded).
- `query-lib` — the clauses of the catalog lists.
- PostgreSQL ICU collations `uk-x-icu` and `und-x-icu` — the name sort of a list needs them; the `postgres` image of
  the repo-root [`.env`](../.env) has them, a managed database has to be checked for them.
- No Maven dependency on any sibling starter (enforced by this module's own `maven-enforcer-plugin` rule).
~~~~

#### `user-spring-boot-starter/README.md`

~~~~markdown
# user-spring-boot-starter

Auto-configures accounts and what Spring Security needs to sign them in: registration, profiles, roles, per-account
settings and external identities.

## What it provides

- Registration, and the one configured administrator of an empty database.
- Profile updates and soft delete, with the last active administrator protected.
- The deleted accounts past a retention window, and their permanent removal.
- Password sign-in support: `UserDetailsService`, password encoder and authentication manager.
- Per-account settings and language.
- External identities: the issuer and subject of an account.
- Role and ownership checks.
- **SPI implementations:** `UserPort`, `UserAccountPort`, `UserAuthorizationPort`, `UserPreferencesPort`,
  `UserIdentityPort` (`platform-commons`), consumed by `marketplace-orchestrator`; the starter calls
  `UserSettingsChangedHook`.

## Data flow

Each `User*Port` has its own `*PortImpl`.

- Accounts: `UserPortImpl` and `UserAccountPortImpl` → `UserService` → `UserRepository` (plain saves go on to
  `UserCrudRepository` or `UserEditableFieldsCrudRepository`) → `user_information`. A save, delete or registration is
  then recorded through `AuditPort`; a registration also creates the settings row, a delete also removes the external
  identities, a purge removes both.
- Settings: `UserPreferencesPortImpl` → `UserPreferencesService` → `UserPreferencesRepository` → `user_preferences`;
  a settings save then goes to `UserSettingsChangedHook` and `AuditPort`.
- Identities: `UserIdentityPortImpl` → `UserIdentityService` → `UserExternalIdentityRepository` →
  `user_external_identity`.
- Authorization: `UserAuthorizationPortImpl` → `RoleChecker` or `OwnershipChecker`, with no database access.
- Password sign-in: the `UserDetailsService` bean of `UserAutoConfiguration` → `UserService` → `UserRepository`,
  giving a `UserPrincipal`.

## Dependencies

- `platform-commons` — the user ports, `UserSettingsChangedHook` and the user types, `AuditPort` (without the audit
  starter nothing is recorded) and `RateLimiter`.
- `query-lib` — the filter and sort of the account list.
- No Maven dependency on any sibling starter (enforced by this module's own `maven-enforcer-plugin` rule).
~~~~

#### `marketplace-rest-api/README.md`

~~~~markdown
# marketplace-rest-api

The external REST API of the marketplace: the `marketplace-orchestrator` use cases over plain HTTP, beside the Vaadin
UI. No persistence and no Vaadin.

## What it provides

- Advertisements and provider profiles: reads and writes, partial update, history and restore; promoted profiles are
  marked and listed first.
- Advertisement galleries.
- The category and city catalog.
- Accounts: self-registration, the caller's own account, settings and language, account management by an
  administrator.
- API keys of the caller.
- Contact channels, revealing one, and view counts.
- Reviews of provider profiles, their replies, reports and the moderation queue.
- The global audit timeline.
- Bearer authentication by API key or signed pass, with public reads.
- Optimistic concurrency through `ETag` and `If-Match`.
- `/health` and `/sitemap.xml`.
- An OpenAPI specification and Swagger UI built from the controllers; the rules and limits of each operation are
  described there.
- A developer-only page that runs the Postman flows of [`docs/api-collections`](../docs/api-collections) against the
  running application, served only when `marketplace.dev-tools.enabled` is true.

## Data flow

A request under `/api` passes one of the security chains of `ApiSecurityConfig`:

- `POST /api/api-keys` takes HTTP Basic, behind `BasicLoginRateLimitFilter`.
- Every other request takes a bearer value, checked by `ApiKeyAuthenticationProvider` (an API key) or by the pass
  decoder and `JwtActorAuthenticationConverter` (a signed pass), or none where the operation is public; an
  authenticated write also passes `ApiWriteRateLimitFilter` and `DelegatedWriteAuthorizationManager`.

The controller of the resource then calls its `marketplace-orchestrator` service and answers with the result; a
failure goes through `ApiExceptionHandler`.

`/health`, `/sitemap.xml` and the flow runner pages that `DevToolsConfig` serves are outside these chains.

## Dependencies

- `marketplace-orchestrator` — every controller goes through its services, never a domain port.
- `platform-commons` — the DTOs and shared types the requests and responses are built from.
- No dependency on any starter's code (enforced by the architecture tests).
~~~~

#### `marketplace-mcp/README.md`

~~~~markdown
# marketplace-mcp

The MCP (Model Context Protocol) server adapter of the marketplace: AI agents work with it through its public REST
API, not through a second path into the domain. A pure HTTP client of that API: no persistence, no Vaadin, no project
dependency.

## What it provides

- An MCP server over Streamable HTTP at `/mcp`, auto-configured in any application that has this module on its
  classpath.
- One tool for each operation of the REST API, named after the operation.
- Its own security chain for `/mcp`: the `Origin` of a browser is checked, and with `marketplace.auth.issuer` set a
  signed pass is validated here and sign-in is asked only where the REST API would refuse.

To try the tools in a browser, see [The MCP page](../docs/api-collections/README.md#the-mcp-page).

To use the tools from Claude Code, create an API key (`POST /api/api-keys`), put it in the environment variable
`MARKETPLACE_MCP_KEY` (for example under `env` in the git-ignored `.claude/settings.local.json`) and approve the
`marketplace` server from the project's [`.mcp.json`](../.mcp.json) on the first start; `/mcp` shows whether it is connected.
`claude mcp add` is not suitable: the entry it writes to the user configuration can be lost when the session ends.

## Data flow

A request to `/mcp` passes `McpOriginFilter`; with an issuer set, a signed pass is then validated and
`McpLazySignInFilter` asks an anonymous caller of a non-public tool to sign in. The called `*Tools` class builds the
path with `RestPath`, `RestApiClient` sends it to the REST API with the caller's `Authorization` header
(`CallerAuthorization`), and `ToolResults` turns the `RestAnswer` into the tool result. Authentication, permissions,
validation and audit are decided by `marketplace-rest-api`, as for any REST caller; this module holds no credential.

## Dependencies

- No project module (enforced by this module's [`ArchitectureTest`](src/test/java/org/ost/mcp/ArchitectureTest.java)):
  the only link to the rest of the system is HTTP.
~~~~

#### `marketplace-orchestrator/README.md`

~~~~markdown
# marketplace-orchestrator

The application/BFF composition layer between the two UI-shell adapters (`marketplace-app`'s
Vaadin UI, `marketplace-rest-api`'s external REST API) and the domain starters. Owns cross-domain
use-case orchestration a single starter must not perform itself, and that neither adapter is
allowed to perform directly against multiple domain `*Port`s.

## What it provides

- Saving and deleting advertisements and provider profiles together with their assignments and audit record, and the
  advertisement's gallery.
- The category and city catalog, accounts and settings, API keys, contacts, reviews with moderation, history and the
  timeline, for both adapters.
- The rules of who may do what.
- Promotion: which provider profiles are promoted, kept in step with reviews.
- The sitemap and the Open Graph data, cached and dropped when an entity changes.
- The implementations of the hooks the starters call.
- **No `*Port` implementation of its own** — it composes the starters' ports.

## Data flow

A call from `marketplace-app` or `marketplace-rest-api` goes to a service of `services`, which reaches each domain
through its `*Port` and returns the composed result. Saving or deleting an advertisement or a provider profile checks
the caller's rights and runs its domain writes and the audit record in one transaction, then tells the public content
caches which entity changed. Starters call back through the `*Hook` implementations of `spi`. What only an adapter
knows (translations, the locale, the session, the credential of the request) is asked through a forwarder interface of
`spi` that the adapter implements.

## Dependencies

- `platform-commons` — the ports, hooks and DTOs it composes.
- Every domain starter, at `runtime` scope, so the compiler never offers a starter class; this module puts the
  starters on the application's classpath.
- No `JdbcClient` or repository access and no Vaadin (enforced by the architecture tests).
~~~~

#### `marketplace-app/README.md`

~~~~markdown
# marketplace-app

The main application: the Vaadin UI and the only Spring Boot entry point.

## Responsibilities

- The public catalogs of advertisements and provider profiles, account and settings pages, and the pages of
  moderators and administrators.
- Sign-in, sign-up and sign-out, and the login and consent pages of the sign-in server.
- The interface texts in English and Ukrainian.
- Application configuration: security, health, search-engine metadata, database.

## Data flow

A view or overlay calls a `marketplace-orchestrator` service, which reaches the domain starters; the view shows the
DTOs it gets back. The forwarder interfaces of the orchestrator (translations, locale, session) are implemented here.

Package placement and UI patterns: [`.claude/rules/marketplace-app.md`](../.claude/rules/marketplace-app.md).

## Dependencies

- `marketplace-orchestrator` — the application/BFF layer; pulls in every domain starter and
  composes cross-domain use cases, so marketplace-app never depends on a starter directly
- `platform-commons` — SPI contracts and DTOs
- `marketplace-rest-api` — the external REST API adapter, bundled into the application
- `marketplace-mcp` — the MCP server adapter, bundled together with the REST API
~~~~

#### `platform-commons/README.md`: the section `## Dependencies` becomes

~~~~markdown
## Dependencies

- None on any sibling `org.ost.*` module — this is the one module every starter,
  `marketplace-orchestrator`, and `marketplace-app` can safely depend on without risking a cycle.
- No Spring Boot starter dependency, since this module is never itself autoconfigured.
~~~~

#### `query-lib/README.md`

~~~~markdown
# query-lib

A lightweight SQL filter/sort/pagination helper library. No Spring Boot autoconfiguration, no
Vaadin dependency, no domain knowledge.

## SQL Usage

A repository declares its filter and sort fields once and builds the clauses per query:

```java
private static final SqlFilterBuilder<AdvertisementFilterDto> FILTER = new SqlFilterBuilder<>(List.of(
        SqlBoundFilter.of(title,          "a.title",      (m, v) -> like(m, v.getTitle())),
        SqlBoundFilter.of(createdAtStart, "a.created_at", (m, v) -> after(m, v.getCreatedAtStart()))
));

private static final List<SortField> SORT_FIELDS = List.of(
        SortField.of(AdvertisementInfoDto.Fields.id,        "a.id"),
        SortField.of(AdvertisementInfoDto.Fields.createdAt, "a.created_at",
                SortField.of(AdvertisementInfoDto.Fields.id, "a.id")));

public List<AdvertisementInfoDto> findByFilter(AdvertisementFilterDto filter, Pageable pageable) {
    var params = new MapSqlParameterSource();
    String sql = "SELECT ... FROM advertisement a "
            + FILTER.build(params, filter, "WHERE ")
            + OrderByBuilder.build(pageable.getSort(), SORT_FIELDS)
            + PaginationSqlBuilder.pageLimit(params, pageable);
    return jdbcClient.sql(sql).paramSource(params).query(ROW_MAPPER).list();
}
```

`title` and `createdAtStart` are `Fields` constants of the filter DTO, statically imported. `SqlFilterBuilder` runs
each `SqlBoundFilter`, whose lambda returns a `SqlCondition` rendered by its `SqlOperator`; a raw row offset goes in
as an `OffsetPageable`. The usage constraints are in
[`.claude/rules/query-lib.md`](../.claude/rules/query-lib.md).

## Dependencies

- No dependency on any domain module: nothing of `org.ost.platform` is imported
  (see [`.claude/nav/adr-index.md`](../.claude/nav/adr-index.md)).
~~~~

#### `html-sanitizer-lib/README.md`

~~~~markdown
# html-sanitizer-lib

A shared HTML sanitizer + visible-text-length validator. No Spring Boot autoconfiguration, no
Vaadin dependency, no domain knowledge.

What may be added here: [`.claude/rules/html-sanitizer-lib.md`](../.claude/rules/html-sanitizer-lib.md).

## Dependencies

- No dependency on any project module.
~~~~

#### `integration-tests/README.md`: three replacements

1. The first paragraph, up to "domain starters themselves carry zero test code for this purpose.", becomes:

~~~~markdown
Testcontainers-based tests (real Postgres, real Liquibase schema, real SQL) of the domain starters, the orchestrator
and the REST and MCP adapters, and plain unit tests for pure logic that would otherwise have no home — the fast inner
test loop for this project. Domain starters themselves carry zero test code for this purpose.
~~~~

2. Under `### Linux / WSL`, the code block and the paragraph after it become:

~~~~markdown
```bash
bash integration-tests/run.sh
```

What it does and which arguments it takes: the header of [`run.sh`](run.sh).
~~~~

3. The section `## What `run.sh` does`, with the `---` line after it, is deleted.

### Batch 14.3 + 14.7 + 14.8 (one approval, approved after a third review): no list kept by hand

Written 2026-12-30 from the owner's words (derived beats hand-kept; the root `README.md` is the showcase and may hold
anything; the module tree of `CLAUDE.md` goes) and two plan reviews, compared: both found the plan too thin for Haiku,
lists repeated in headers and messages, a README, a false sentence and stale notes; only the first found the freshness
check reading its backups by position and the Sonar record changing in content; only the second found `/record-decision`
reading the list in `CLAUDE.md`, two descriptions per `pom.xml`, a silent empty description and checks that ran none of
several changes. Dropped as moot: the module check on `CLAUDE.md` and the moved `integration-tests` text.

Plain edits (`haiku-worker`):
1. `scripts/sonar/sonar-project.properties` (CRLF): `sonar.coverage.jacoco.xmlReportPaths=jacoco-reports/*.xml`.
2. `scripts/clean.bat` (ASCII): the named folders become
   `for /d %%d in ("%ROOT%*") do ( if exist "%%d\pom.xml" if exist "%%d\target" ( rmdir /s /q "%%d\target" & echo   Removed %%~nxd\target ) )`
   over several lines; header "a fixed list of module target/ dirs" becomes "the target/ dir of every top-level folder
   that holds a pom.xml".
3. `.gitignore`: the 19 module `target` lines become `/*/target/`.
4. `CLAUDE.md`: "the module map," leaves line 3; the tree block goes and one sentence stands: "The modules are listed in
   the root `pom.xml`; each module's `pom.xml` header says what it is."; the list of rules files becomes "Each module's
   rules file in `.claude/rules/` loads when a matching file is read, written or edited (`.claude/nav/rules-loading.md`).";
   the note naming eight modules becomes "A module with no `DECISIONS.md` of its own has a generated, pointer-only one
   (`.claude/nav/adr-index.md` \"Pointer-only files\"); never hand-edit it."
5. `.claude/commands/record-decision.md`: "named in the root `CLAUDE.md` ..." becomes "listed under \"Pointer-only
   files\" in `.claude/nav/adr-index.md`". `.claude/commands/sync-docs.md`: "its module layout, " goes.
6. `.claude/nav/README.md`, the whole bullet: "**No `module-index.md`.** The root `pom.xml` lists the modules, each
   module's `pom.xml` header says what it is, and a module's own `.claude/rules/<module>.md` loads as soon as a file in
   it is read; an index would be one more hand-kept copy of those headers."
7. `.claude/nav/rules-loading.md`: the list and the sentence on `CLAUDE.md` pointers go; "One file per module or topic;
   the `paths:` frontmatter of each file names what loads it." stands.
8. `scripts/build-and-test/run.sh` header and `.claude/rules/scripts.md`: no unit module is named ("every module that
   has unit tests").
9. `scripts/ci/dagu/ci.yaml` `shellcheck`: `find . -name '*.sh' -not -path '*/node_modules/*' -not -path '*/target/*' -print0 | xargs -0 shellcheck --severity=error`.
10. `.claude/rules.md`, end of "One fact, one canonical home": "In documents, instructions, scripts and settings, a
    list, count or table that only repeats a source in the repository is produced from that source or is not written; a
    check that compares a hand copy with the source does not replace this." and "The root `README.md` is the showcase of
    the project and is the exception."

Code and records (main thread):
11. The map takes each module description from the `Description:` header line of its `pom.xml` (all 19 have one) instead
    of the `CLAUDE.md` tree (`model/code-signals.sh`), stops on a module without one; headers and the page subtitle that
    name `CLAUDE.md` follow.
12. New `docs/architecture/scripts/generated-files.sh`: sourced, it names the four generated paths; run, it prints them
    and the pointer `DECISIONS.md` files. The two generators write by it; `architecture-doc.sh` (its two `tar` excludes
    take their names from it),
    `check-architecture-model-freshness.sh` (backups found by path) and `scripts/ci/run.sh` (listing inside the
    container) read it; comments and messages that repeat the paths point to it, the generated-map row of `.claude/commands/sync-docs.md`
    too; the two folder READMEs show it; `model/README.md` says where module descriptions come from and that a module
    without one stops the run. `ci.sh` then also overwrites `arch-embed-index.md` and the pointer files on the host.
13. Through `/record-decision change`: `.claude` ADR-001 point 3 becomes "Root `CLAUDE.md` keeps no list of modules or
    rule files: the root `pom.xml` lists the modules, each module's `pom.xml` header says what it is, and its rule file
    loads by path." (History: was a one-line-per-module pointer in `CLAUDE.md`; now none; reason: the list was kept by hand and the owner
    does not need it);
    `scripts/sonar` ADR-010 "lists the reports it imports" becomes "takes every report of that folder by one pattern"
    (History: was six named reports; reason: three modules' own reports were not imported).
14. Memory: `project_sonar_coverage_platform_commons.md` is deleted, `project_commit_hook_words.md` is created (the hook
    fact alone), line 6 of `MEMORY.md` points to it. The "Working facts" line on `platform-commons` tests and Sonar
    coverage goes whole. Nodes 14.3, 14.6, 14.7, 14.8, "Resume here" and the operational notes are updated.

Checks: `check-module-lists.sh`, `check-flows-completeness.sh`, `check-hardcoded-counts.sh`; the new `shellcheck`
command over all scripts; `git check-ignore` for every module's `target`; the map rebuilt by `architecture-doc.sh` with
a description on every module; `check-architecture-model-freshness.sh`; one Sonar scan importing nine reports. Shown failing:
the map run with one `pom.xml` header taken out (restored after), and `git check-ignore` of a made-up
`new-module/target/x`. Not
checked here: `clean.bat` (Windows) and the copy-back of `ci.sh` (the closing CI run).

Noted for 14.6: each module `pom.xml` holds its description twice (header line and `<description>`).

### Batch 14.3 + 14.7 + 14.8 run (2026-12-30): staged, not committed

- Plain edits by `haiku-worker` (12 files, diff read); code, records and memory in the main thread. ADR-010 keeps its
  clause on the XML importer merging overlapping reports.
- Shown failing: with the header of `query-lib/pom.xml` removed the map run stopped with "no Description header in
  query-lib/pom.xml" and copied nothing back; `git check-ignore` ignores a made-up `new-module/target/x`.
- Passed: the three list checks; the map rebuilt, 19 of 19 descriptions equal to the `pom.xml` header; the freshness
  check, tree unchanged after it; a `ci.sh` run with ShellCheck, and its copy-back of all 12 listed files (so the
  copy-back needs no closing run); a Sonar scan importing 9 reports, gate passed, unit 1541 and integration 1730 with no
  failure.
- Not checked: `clean.bat` (Windows).

### Batch 14.4 (own approval): the map's hand tables are read from the code

**Plain.** The architecture map holds tables typed by hand that repeat the code, and some have fallen behind: the
method names of the callback interfaces (five interfaces have no entry, one entry names one method of three), the
file order of the script folders (22 files are not in it), the folders of the map (two folders of the map's own tool
have no card). They are read from the code. Tables that are the map's own wording stay. Records of two script folders
that could not be opened from the map become openable. The API testing folder gets its own card beside the other
tests. Links inside READMEs and records that lead nowhere today start working, and no folder card hides its files.

All paths below are under `docs/architecture/`.

**1. New `scripts/java-interface-methods.py`**

```python
#!/usr/bin/env python3
# ── Header ────────────────────────────────────────────────────────────
# Description: Prints the methods of one Java interface, one "return-type name(parameter-types)" line each.
# Usage: python3 java-interface-methods.py <Interface.java>
# Uses: python3 (standard library only).
# Env: None.
# Input: the source file of one Java interface.
# Outputs: one line per method on stdout.
# Returns: 0; non-zero when the file cannot be read, holds no interface or holds a method it cannot read.
# ──────────────────────────────────────────────────────────────────────
import re
import sys


def split_top(text):
    """Splits a parameter list on the commas that are outside generic brackets."""
    parts, depth, current = [], 0, ''
    for ch in text:
        depth += {'<': 1, '>': -1}.get(ch, 0)
        if ch == ',' and depth == 0:
            parts.append(current)
            current = ''
        else:
            current += ch
    return [p.strip() for p in parts + [current] if p.strip()]


with open(sys.argv[1], encoding='utf-8') as source_file:
    src = source_file.read()
src = re.sub(r'//[^\n]*|/\*.*?\*/', '', src, flags=re.S)
src = re.sub(r'@(?!interface)[\w.]+(\([^()]*\))?', '', src)
body = src[src.index('{', src.index(' interface ')) + 1:src.rindex('}')]
while re.search(r'\{[^{}]*\}', body):
    body = re.sub(r'\{[^{}]*\}', ';', body)
for chunk in body.split(';'):
    declaration = ' '.join(chunk.split())
    nested_type = re.match(r'(?:(?:public|static|sealed|non-sealed) )*(?:record|class|enum|interface) ', declaration)
    if '(' not in declaration or '=' in declaration or nested_type:
        continue
    match = re.match(r'(?:(?:public|default|static|abstract) )*(?:<(?:[^<>]|<[^<>]*>)*> )?(.+?) (\w+) ?\((.*)\)(?: throws [\w.<>, ]+)?$', declaration)
    if not match:
        sys.exit(f'{sys.argv[1]}: unreadable method: {declaration}')
    returns, name, params = match.groups()
    types = [p.rsplit(' ', 1)[0] for p in split_top(params)]
    print(f"{returns} {name}({', '.join(types)})")
```

**2. `scripts/model/domains.sh`**

- `BC_ENTITY_TYPE_DOMAIN` with its comment gives way to:

```bash
#######################################
# Gives the domain an EntityType value belongs to: the longest starter domain its name starts with.
# Globals: reads BC_DOMAIN_ORDER_STARTERS.
# Arguments: $1 - the enum value, e.g. USER_SETTINGS.
# Outputs: the domain id on stdout.
# Returns: non-zero when no domain matches.
#######################################
bc_domain_of_entity_type() {
  local part name="" d best=""
  local -a parts
  IFS=_ read -ra parts <<< "${1,,}"
  for part in "${parts[@]}"; do name="$name${part^}"; done
  for d in "${BC_DOMAIN_ORDER_STARTERS[@]}"; do
    [[ "$name" == "$d"* ]] && [ "${#d}" -gt "${#best}" ] && best="$d"
  done
  [ -n "$best" ] && echo "$best"
}
```

- `BC_HOOK_PAYLOAD` with its comment is removed.
- `BC_LABEL_PAYLOAD` keeps only `decouples` and `calls`; its comment becomes one line: `# What crosses a relationship
  with no single signature; the other labels are read from the sources.`
- The comment above `BC_CATEGORY_ORDER` becomes one line: `# One diagram tab per relationship category;
  BC_LABEL_CATEGORY maps every drawn relationship label to one of them.`
- Header `Outputs`: `the BC_* domain, label and category tables and bc_domain_of_entity_type`.

**3. `scripts/model/bounded-contexts.sh`**

- Before the "audited via" loop, in the same function:

```bash
  local signatures="$REPO_ROOT/docs/architecture/scripts/java-interface-methods.py"
  local join='NR>1{printf ", "} {printf "%s", $0}'
  local platform_src="$REPO_ROOT/$bc_shared_mod/src/main/java/org/ost/platform"
  local audit_payload media_payload hook_payload
  audit_payload="$(python3 "$signatures" "$platform_src/audit/spi/AuditPort.java" \
    | grep '(.*AuditableSnapshot' | sed 's/(.*//;s/.* //' | awk "$join")" \
    || abort_generation "could not read the AuditPort methods that take AuditableSnapshot"
  media_payload="$(python3 "$signatures" "$platform_src/attachment/spi/AttachmentPort.java" \
    | grep '^[^(]*AttachmentMediaSummaryDto' | sed 's/(.*//;s/.* //' | awk "$join")" \
    || abort_generation "could not read the AttachmentPort methods that return AttachmentMediaSummaryDto"
```

- "audited via" and "can have": `dom="$(bc_domain_of_entity_type "$etype")" || abort_generation "EntityType.$etype
  belongs to no domain"` in place of the table lookup and its `continue`; `add_rel` gets a seventh argument,
  `"AuditableSnapshot (AuditPort.$audit_payload)"` and `"AttachmentMediaSummaryDto (AttachmentPort.$media_payload)"`.
- Hook loop: after `hook_iface` is set,
  `hook_payload="$(python3 "$signatures" "$hif" | awk "$join")" || abort_generation "could not read the methods of
  $hook_iface"`; the seventh argument of its `add_rel` becomes `"$hook_iface: $hook_payload"`.
- The second paragraph of the comment above `rel_key` becomes one line: `# rel_payload holds the per-edge text passed
  as $7; a label without one takes BC_LABEL_PAYLOAD[label].`
- Header: `Uses: bash, grep, find, sed, awk, python3 (java-interface-methods.py).`; `Input` adds the `AuditPort`,
  `AttachmentPort` and `*Hook` sources.

**4. The pointer-file test, one copy:** `scripts/generated-files.sh` gets, above its "run" branch,

```bash
# A generated pointer DECISIONS.md carries the generator's marker on its first line.
is_pointer_file() { [ -f "$1" ] && head -1 "$1" | grep -q '(generated index)$'; }
```

its loop uses it, its header `Description` adds "and the test for a generated pointer file", `Outputs` adds
`is_pointer_file`. `scripts/model/adrs.sh` uses it (`if [ ! -f "$f" ] || is_pointer_file "$f"; then`);
`scripts/check-architecture-model-freshness.sh` loses its own definition.

**5. Records shown per folder** (`scripts/model/tooling-dirs.sh`, `adrs.sh`)

- `FULL_DECISIONS_NON_MODULE_DIRS`, `FULL_DECISIONS_MODULES`, the comment block above them and the lines of `adrs.sh`
  that fill the second are removed; in their place one line: `# Embeds each hand-written DECISIONS.md into its node,
  parsed by .claude/nav/scripts/md-to-decisions-json.js.`
- In `decisions_json_for` the membership loop gives way to
  `! is_pointer_file "$REPO_ROOT/$module/DECISIONS.md" || { echo "null"; return; }`; its header says "without the file
  or for a generated pointer file", `Globals: reads REPO_ROOT, WITH_ADR_DETAILS`.

**6. File order** (`scripts/model/tooling-dirs.sh`): `SCRIPT_GROUP_FILE_ORDER` with its comment is removed;
`script_group_files_list` becomes (header: "`run.sh` first, then every other matching file by name";
`Globals: reads REPO_ROOT, GENERATED_MAP`):

```bash
script_group_files_list() {
  local d="$1" found
  found="$(find "$REPO_ROOT/$d" -maxdepth 1 \( -name '*.sh' -o -name '*.js' -o -name '*.mjs' -o -name '*.css' -o -name '*.html' -o -name '*.py' -o -name '*.bat' -o -name '*.yml' -o -name '*.yaml' -o -name '*.properties' -o -name '*.md' -o -name 'Dockerfile' \) ! -path "$REPO_ROOT/$GENERATED_MAP" -printf '%f\n' 2>/dev/null | grep -v '^README\.md$' | sort)"
  printf '%s\n' "$found" | grep -x 'run\.sh' || true
  printf '%s\n' "$found" | grep -vx 'run\.sh' || true
}
```

**7. `docs/architecture` is a folder tree like `scripts/`** (its subfolders are found, not listed)

- `scripts/model/tooling-dirs.sh`: `SCRIPT_GROUP_CATEGORY` and `SCRIPT_GROUP_DIRS` with their comment are removed, and

```bash
# Folder trees of the Tooling & Pipelines screen: each root carries the category of its pipeline group.
declare -A SCRIPT_TREE_ROOT_CATEGORY=(
  [scripts]="Scripts"
  [playwright]="Scripts"
  [docs/api-collections]="Scripts"
  [.claude]="AI Tooling"
  [docs/architecture]="Build architecture page"
)
SCRIPT_TREE_ROOTS=(scripts playwright docs/api-collections .claude docs/architecture)

# Report output, third-party files and git worktree checkouts never become a tree node.
SCRIPT_TREE_EXCLUDE_DIRS=(reports pw-report report logs node_modules worktrees vendor architecture-map-screenshots)
```

  Header `Description`: "Which folder trees are walked for the Tooling & Pipelines screen, and the helpers that
  read each folder's DECISIONS.md, README and root markdown files"; `Outputs` names `SCRIPT_TREE_*`, not
  `SCRIPT_GROUP_*` or `FULL_DECISIONS_*`.
- `script_group_files_list` (item 6) also lists `*.mjs` (the collection scripts, all with headers), `*.css`
  (`flow-runner/page/css` would be an empty card) and `*.html` (the two flow runner pages). The generated map is left
  out, so the model does not depend on whether that file exists. `flow-runner` stays a card with one child, as on
  disk.
- `scripts/model/script-headers.sh`, `emit_script_tree_node`: the local `desc` and the `"description"` field go (no
  page code reads it for a folder once item 8 is done).
- `scripts/generate-architecture-model.sh`: the `SCRIPT_GROUP_DIRS` loop with its comment is removed; the comment
  above the tree-root loop becomes one line: `# Folder trees: each root is a top-level SCRIPT_GROUP node of its
  category, nested folders are its children.`
- `scripts/model/script-headers.sh`, header `Input`: "the SCRIPT_TREE_ROOTS directories".

**8. Page**

- `page/core.js`:

```js
// Index every node, nested folder nodes included.
const byId = {};
const indexNode = n => { byId[n.id] = n; (n.children || []).forEach(indexNode); };
MODEL.nodes.forEach(indexNode);
```

  The comment above `PIPELINE_GROUPS` becomes one line: `// Tooling & Pipelines card groups; a group's category is the
  category of its tree roots in the generator (SCRIPT_TREE_ROOT_CATEGORY).` The `desc` of `build-architecture-page`
  becomes `"docs/architecture — this page and its generator; every graph is drawn with Cytoscape.js and
  cytoscape-dagre"`. Typed folder lists leave the texts: the `desc` of `ai-tooling` ends "and the rest of .claude/";
  the `desc` of `scripts-tree` becomes "Developer scripts and test suites. Drill into any folder for its own README
  and per-file headers."

```js
// Tree roots per pipeline group, in model order; the first root's children render at the group root.
const TREE_ROOTS = Object.fromEntries(PIPELINE_GROUP_ORDER.map(id =>
  [id, scriptGroupNodes.filter(n => n.category === PIPELINE_GROUPS[id].category && n.children).map(n => n.id)]));
```

- `page/pipelines.js`:
  - every group opens a tree: from the comment `// ai-tooling and scripts-tree are both tree-shaped` to the end of
    that function the code becomes `// Every group is a folder tree; groupId says which roots drive it.` and
    `renderScriptTree(g, view.groupId);` (the special `build-architecture-page` branch and its two typed folder cards
    go);
  - `scriptTreeNodeAt`: `let node = roots.includes(pathSegs[0]) ? scriptGroupNodes.find(n => n.id === pathSegs[0]) :
    null;` (else `scripts` of the new tree would open the root `scripts/`); its comment becomes `// The node a path
    leads to: a first segment naming a root starts there, any other is a child of the first root; null when it no
    longer resolves.`;
  - the comment above `renderScriptTree` becomes `// One folder level of a group's tree: cards for the child folders
    (at the root also the further roots), then the level's files.`;
  - `renderScriptGroupSection(n)` loses the parameter `skipHeading` (the only caller passed `true`): the two branches
    and their comment become `// The file links are the last resort, for a folder with no README of its own.` and
    `if (!n.readme && chipFiles.length) { html += <the chip row>; }`; the caller's comment becomes `// File headers and
    README of the current level, below the folder cards.`;
  - the comment above the script headers becomes `// Each file's own header, one block per file in the order of
    n.files.`;
  - the card of a further root shows the folder name like the others: `.map(r => ({ label: r.split("/").pop(), path:
    [r] }))`;
  - the screen text "… available in this repo — sourced from .claude/commands, .claude/skills, .claude/agents, and
    scripts/**. Click …" becomes "… available in this repo, read from the repository's own files. Click …".
- `page/search.js`:

```js
// The pipeline group and the path inside it of a folder node.
function treeLocation(nodeId) {
  for (const [groupId, roots] of Object.entries(TREE_ROOTS)) {
    const root = roots.find(r => nodeId === r || nodeId.startsWith(r + "/"));
    if (!root) continue;
    const rest = nodeId === root ? [] : nodeId.slice(root.length + 1).split("/");
    return { groupId, path: root === roots[0] ? rest : [root, ...rest] };
  }
}
```

  and the list of roots for indexing becomes `Object.values(TREE_ROOTS).flat()`.
- `page/db-erd-and-contexts.js`:

```js
// Category column of the Markdown export: the title of each Bounded Contexts diagram, by its category.
const BC_CATEGORY_LABEL_JS = Object.fromEntries(
  MODEL.diagramGroups.find(g => g.key === "bounded-contexts").diagrams.map(d => [d.category, d.title]));
```

  the last sentence of the comment above `BC_LABEL_MEANING` becomes "Keys are the generator's relationship labels.";
  in the export text "across 3 tabs by category (Service Calls / Hook Callbacks / Derived Facts)" becomes
  "across one tab per category (${Object.values(BC_CATEGORY_LABEL_JS).join(" / ")})"; in the Overview "drawn as 7
  identical edges" becomes "drawn as identical edges".
- `page/system.js`, links (182 links in 47 files resolve only from their own file's folder, none only from the root):

```js
// The repository path of a link written in a file of baseDir; a leading "/" means the repository root.
function repoPath(url, baseDir) {
  const parts = url.startsWith("/") || !baseDir ? [] : baseDir.split("/");
  url.split("/").forEach(part => {
    if (part === "..") parts.pop();
    else if (part && part !== ".") parts.push(part);
  });
  return parts.join("/");
}
```

  In `mdInlineToHtml`, `const relPath = repoPath(url, baseDir);`; the comment block above it becomes one line: `//
  Inline Markdown to HTML; baseDir is the repository folder of the source text, "" for the root.`
- The two callers without the right folder pass it: `page/module.js` best practices `mdBlockToHtml(…, "docs")`;
  `page/backlog.js` `mdInlineToHtml(item.description, item.file.split("/").slice(0, -1).join("/"))` (11 of its 14
  links then resolve, none today).
- `page/system.js`, System screen card: the number counts every folder card, not only the roots:
  `const folderCount = nodes => nodes.reduce((sum, n) => sum + 1 + folderCount(n.children || []), 0);` and the text
  "${folderCount(scriptGroupNodes)} script folders".
- The 12 page fragments with no file header (`core`, `adrs`, `backlog`, `db-erd-and-contexts`, `diagram-engine`,
  `diagrams`, `module`, `pipelines`, `search`, `spi-map`, `start`, `system`) get the 7-field header of
  `infra-doc-standards`, so the `page` card shows them; written in the main thread from each file's code.
- `page/adrs.js`: the comment above `openAdrPopupForAdr` becomes `// The popup shows a record's full text when it was
  embedded (--with-adr-details), otherwise a link to its DECISIONS.md.`

**9. Screenshot check** (`scripts/screenshot-architecture-map.sh`), before `await browser.close();`:

```js
  // Every folder node opens at the path the search uses for it.
  await goSystem(page);
  const unopened = await page.evaluate(() => {
    const failed = [];
    const walk = n => {
      const loc = treeLocation(n.id);
      navigate({ screen: 'pipelines', groupId: loc.groupId, path: loc.path });
      const roots = TREE_ROOTS[loc.groupId];
      const reached = loc.path.length ? scriptTreeNodeAt(loc.path, roots) : byId[roots[0]];
      if (!reached || reached.id !== n.id) failed.push(n.id);
      (n.children || []).forEach(walk);
    };
    Object.values(TREE_ROOTS).flat().forEach(r => walk(byId[r]));
    return failed;
  });
  if (unopened.length) jsErrors.push('folders that do not open: ' + unopened.join(', '));

  // Folder cards: the tree roots and the new folders.
  for (const [name, groupId, path] of [
    ['07b-scripts', 'scripts-tree', []],
    ['07c-api-collections', 'scripts-tree', ['docs/api-collections']],
    ['07d-flow-runner-page', 'scripts-tree', ['docs/api-collections', 'flow-runner', 'page']],
    ['07e-build-architecture-page', 'build-architecture-page', []],
    ['07f-architecture-page', 'build-architecture-page', ['page']]]) {
    await page.evaluate(([groupId, path]) => navigate({ screen: 'pipelines', groupId, path }), [groupId, path]);
    await page.waitForTimeout(300);
    await shot(page, name);
  }
```

  `SHOT_NAMES` gets the five names; the header `Outputs` follows.

**10. `scripts/model/spi-map.sh`**

- `SPI_SUBSYSTEM_PREFERRED_ORDER`, `SPI_SUBSYSTEM_DISCOVERED`, the two loops and their comment are removed:
  `mapfile -t SPI_SUBSYSTEM_ORDER < "$spi_list"` (tabs by name).
- `SPI_SUBSYSTEM_LABEL` keeps `apikey`, `taxon`, `providerprofile`, `core`; the four others equal the derived title.
- The `UiLabelHook|SessionActorHook` line of `spi_kind_for` is removed (the loop reads only `platform-commons`, both
  interfaces live in the orchestrator, so it never matches).

**11. Documents**

- `scripts/model/README.md`, "What the model finds by itself", three bullets:
  "**Relationship payloads.** The "What crosses" text of a hook callback is the method signatures of its `*Hook`
  interface; for `audited via` and `can have` it names the `AuditPort` and `AttachmentPort` methods that carry the
  type. An interface whose methods cannot be read stops the run."
  "**Entity types.** An `EntityType` value belongs to the longest starter domain its name starts with; a value with
  none stops the run."
  "**Folder trees.** Every folder under a tree root is a node; with `--with-adr-details` a node folder's hand-written
  `DECISIONS.md` is embedded. A folder lists `run.sh` first, then its files by name."
- `scripts/README.md`: [`java-interface-methods.py`] linked beside `liquibase-schema-to-json.js` in the sentence, and
  `A --> J[java-interface-methods.py]` in the diagram.
- `page/README.md`: `style.css` and `order.txt` become links.
- `scripts/generate-architecture-model.sh` header: `Uses` names it under `python3`; `Returns` adds "an EntityType that
  belongs to no domain, an interface whose methods cannot be read".

**12. Records** (`/record-decision change`, then `generate-adr-index.sh`), all in `docs/architecture/scripts`

- ADR-029: in the title "4 category-split diagrams" becomes "category-split diagrams"; `Changed: 2026-12-31`.
  Item 3 begins "**Split into diagram tabs by relationship category**, since one combined canvas mixed different
  kinds of fact into one arrow+label visual: "Service Calls (BFF)" (real forward-direction Port calls), "Hook
  Callbacks" (reverse-direction dependency inversion, not a BFF violation) and "Derived Facts" (classification data,
  not calls: `audited via`, `can have`)." and keeps the rest from "`BC_CATEGORY_ORDER`" on, with "across all 4 tabs"
  as "across all tabs". Item 4 becomes "**Per-edge payload text, not one fixed string per label.** Each Hook Callback
  edge carries the method signatures of its `*Hook` interface, and `audited via` / `can have` name the methods of
  `AuditPort` / `AttachmentPort` that carry the type; all are read from the sources on every run
  (`java-interface-methods.py`), so a new hook or method needs no entry anywhere. Only `calls` and `decouples` keep a
  fixed `BC_LABEL_PAYLOAD[label]` text." The "Found but not yet fixed" paragraph is removed. History: "2026-12-31:
  was a per-hook payload table typed in the generator and four categories in the text; now the signatures are read
  from the interface sources and the categories are those of the code; reason: the table had fallen behind, five
  interfaces had no entry."
- ADR-032: item 5 becomes "**File order of a folder card:** `run.sh` first when the folder has one, then by name; no
  per-folder order is kept."; `Changed: 2026-12-31`; History: "2026-12-31: was a hand-kept order per folder
  (`SCRIPT_GROUP_FILE_ORDER`); now `run.sh` first, then by name; reason: the table repeated the folder listing and
  missed 22 files."
- ADR-033: item 1 begins "`renderScriptTree()` draws every Tooling & Pipelines group from `TREE_ROOTS`, which the page
  builds from the model: the top-level folder nodes of the group's category. A root is named only in the generator's
  `SCRIPT_TREE_ROOT_CATEGORY`; `.claude` ("AI Tooling") and `docs/architecture` ("Build architecture page") are trees
  like `scripts/`." and keeps the rest from "`.claude/nav/scripts`" on, without "(previously its own flat
  `SCRIPT_GROUP_DIRS` entry)"; in item 4 "or used as-is when the target already contains `/`" becomes "a leading `/`
  means the repository root"; `Changed: 2026-12-31`; History: "2026-12-31:
  was a `TREE_ROOTS` map typed in the page and the `docs/architecture` folders listed one by one; now the page reads
  the roots from the model and `docs/architecture` is a tree; reason: both were hand copies, and
  `docs/architecture/page` and `scripts/model` had no card; links with `/` were read from the root, which broke them."
- ADR-032 also: in item 2 the typed file pattern sentence becomes "The file types listed are those of
  `script_group_files_list()`."
- ADR-021, item 5: "every `SCRIPT_GROUP_DIRS` entry" becomes "every `SCRIPT_GROUP` folder"; `Verified: 2026-12-31`.
- ADR-007, item 1: "For every module in `FULL_DECISIONS_MODULES`" becomes "For every folder that has a card on the map
  and a hand-written `DECISIONS.md` (a generated pointer file is skipped)"; `Verified: 2026-12-31`.
- ADR-019: the `BC_LABEL_PAYLOAD` bullet becomes "`BC_LABEL_PAYLOAD` (bash): the "What crosses" text per relationship
  label in the Relationships table; which texts are read from the sources is in ADR-029 item 4."; `Verified:
  2026-12-31`.

**Stays, the map's own wording or choice:** `BC_CATEGORY_ORDER`, `_LABEL`, `_DESC`, `BC_LABEL_CATEGORY`,
`BC_LABEL_MEANING`, `SPI_SUBSYSTEM_NOTE`, the four subsystem labels, `SCRIPT_TREE_ROOT_CATEGORY` and `_ROOTS`,
`SCRIPT_TREE_LEAF_DIRS`, `PIPELINE_GROUPS` and `_ORDER`, the glossaries, `SEARCH_KIND_LABELS`, `GRAPH_TYPE_KEYS`,
`diagram_groups_json`. `SCRIPT_TREE_EXCLUDE_DIRS` repeats `.gitignore` names and stays: the map is built from a copy
without `.git` (`architecture-doc.sh`), so git cannot be asked.

**Found, not in this batch:** ADR-014 and ADR-017 (`docs/architecture/scripts`) still name
`spi_call_flow_examples_json()`, which the generator no longer has. The CI `docs` step does not pass
`--with-ci-metrics`, so the map CI builds has no "Last CI run" block. A folder card does not list its records; they
open from search or the ADR list.

**Run:** `haiku-worker` applies 1–11 except the file headers; headers, records, checks and bookkeeping in the main
thread. No commit.

**Checks**
1. The current `data/architecture-model.json` is copied to the scratchpad before the edits.
2. `bash docs/architecture/architecture-doc.sh` (rebuilds, then screenshots and fails on a JavaScript error or a
   folder that does not open); old and new model compared. Expected differences: payload texts, the order of the SPI
   tabs and of folder files, the `docs/architecture` tree with `page` and `scripts/model`, the `docs/api-collections`
   tree, `*.css` files of other folders, no `description` on folder nodes, the new script file and the changed
   sources; anything else stops the batch.
3. `decisions_json_for .claude` and `docs/api-collections` with `WITH_ADR_DETAILS=1`: `null` before, the records
   after.
4. `bc_domain_of_entity_type NEW_THING` returns non-zero; a sample interface with `throws` and a nested record is read
   correctly.
5. `bash playwright/run.sh --lint`; the SPI, pipelines, tooling and folder card screenshots are looked at.
6. Every relative link of the rendered READMEs and records, put through `repoPath`, leads to an existing file.
7. ShellCheck is not available in this container; it runs with the full `/ci` at closing.

### Batch 14.9.2 corrections (own approval): what the check of the 16 READMEs found

The check found 42 statements that are wrong, incomplete or lost, in 13 modules; each was compared with the code and
holds. "→" gives the new text; each README is re-wrapped at 120 columns. `advertisement`, `taxon` and
`html-sanitizer` READMEs stay.

**`attachment-spring-boot-starter/README.md`**
- A1 "A temporary upload stays in the storage with no row until it is committed." → "A temporary file stays under
  `temp/` in the storage with no row until it is committed; a temporary video link is stored nowhere until then."
- A2 "A history of each entity's file names, for restore and the audit timeline." → "A history of each entity's
  attachment URLs and file-name changes, for restore and the audit timeline."
- A3 after the cleanup flow: "The starter does not enable scheduling itself: the task runs only where another module
  or the application does."

**`audit-spring-boot-starter`**
- AU1 comment of `withSameTypePrevSnapshot` → `/** Gives each row, as its previous snapshot, the one of the nearest
  older row of the same class within the given list. */`
- AU2 README, last bullet: "…implemented by `marketplace-orchestrator`." → "…implemented by
  `marketplace-orchestrator`; an `AuditDomainHook` bean is required for the starter to start, the enrich hooks are
  optional."
- AU3 after the cleanup flow: the sentence of A3.

**`auth-spring-boot-starter/README.md`**
- AT1 → "API keys of an account: issue (the raw key is returned once; only its hash and its first characters are
  kept), resolve a raw key to its account, list, revoke and delete all."
- AT2, AT3 → "The sign-in server (`org.ost.auth.server`), on in a servlet application when
  `marketplace.auth.server.enabled` is true: authorization code, with PKCE and consent for every self-registered or
  URL client, open registration of clients and client metadata documents, signed passes, which those clients
  refresh."
- AT4 → "Limits per client address on client registrations and metadata-document fetches."
- AT5 "`RateLimiter` and `CleanupProperties`." → "`RateLimiter` (counted through `CounterPort` when a counter starter
  is installed, in memory otherwise) and `CleanupProperties`."
- AT6 "an id that is a URL goes through" → "an id that is a URL, when no cached answer covers it, goes through"

**`feedback-spring-boot-starter/README.md`**
- FB1 "`query-lib` — pagination." → "`query-lib` — the filter and sort of the moderation queue, and pagination."
- FB2 "A rating aggregate per entity, kept with every write," → "A rating aggregate per entity, kept up to date by
  every write that changes which ratings are visible,"
- FB3 the `feedback_aggregate` bullet ends "…in the same transaction; removing all of an entity's feedback deletes
  its row."
- FB4 "`RateLimiter`," → "`RateLimiter` (counted through `CounterPort` when a counter starter is installed, in memory
  otherwise),"
- FB5 new bullet: "A create may carry the caller's existence predicate, appended to the insert, so nothing is written
  for an owner being deleted."

**`provider-profile-spring-boot-starter/README.md`**
- PP1 "`ProviderProfileRepository`, which reads or writes `provider_profile`;" → "`ProviderProfileRepository` for
  `provider_profile`;"

**`user-spring-boot-starter/README.md`**
- US1 "consumed by `marketplace-orchestrator`;" → "consumed by `marketplace-orchestrator`, `UserPort` also by
  `feedback-spring-boot-starter`;"
- US2 "and `RateLimiter`." → "and `RateLimiter` (counted through `CounterPort` when a counter starter is installed, in
  memory otherwise)."

**`marketplace-rest-api/README.md`**
- RA1 "promoted profiles are marked and listed first." → "promoted profiles are marked, and the default order lists
  them first."
- RA2 "the rules and limits of each operation are described there." → "the rules of each operation are described
  there."
- RA3 → "Bearer authentication by API key or, when an issuer is configured, a signed pass; reading advertisements,
  provider profiles and the category and city catalog needs none, except their history and contact view counts."
- RA4 "an authenticated write also passes `ApiWriteRateLimitFilter` and `DelegatedWriteAuthorizationManager`." → "an
  authenticated write also passes `ApiWriteRateLimitFilter`, and one that is not open to everyone is authorized by
  `DelegatedWriteAuthorizationManager`."
- RA5 "a failure goes through `ApiExceptionHandler`." → "a failure there goes through `ApiExceptionHandler`, while
  the chains answer their own refusals."
- RA6 "every controller goes through its services" → "every controller that reads or changes data goes through its
  services"
- RA7 → "No compile dependency on any starter: they arrive only at `runtime` scope through
  `marketplace-orchestrator`."

**`marketplace-mcp`**
- M1 README "sign-in is asked only where the REST API would refuse." → the sentence reads "…a signed pass is
  validated here and an anonymous call of a tool whose operation is not public is asked to sign in."
- M2 "Authentication, permissions, validation and audit are decided by `marketplace-rest-api`" → "Permissions and
  audit are decided by `marketplace-rest-api`"
- M3 "The called `*Tools` class builds the path with `RestPath`, `RestApiClient` sends it" → "The called `*Tools`
  class passes the path, built with `RestPath` where it has parameters, to `RestApiClient`, which sends it"
- M4 comment of `McpSecurityConfig`: "no CSRF protection and every request permitted" → "no CSRF protection, as no
  request is authenticated by a cookie, and every request permitted"

**`marketplace-orchestrator/README.md`**
- O1 "No `JdbcClient` or repository access and no Vaadin (enforced by the architecture tests)." → "No `JdbcClient` or
  repository access (enforced by the architecture tests) and no Vaadin dependency."
- O2 new paragraph in Data flow: "Two flows start with no adapter call: the scheduled purge of deleted accounts
  (`UserCleanupService`) and the recount of promotions when the application is ready (`PromotionRefreshService`)."
- O3 "The sitemap and the Open Graph data, cached and dropped when an entity changes." → "The sitemap and the Open
  Graph data, cached; a change of an advertisement, a provider profile or a user's profile drops what it makes
  stale."
- O4 the second sentence of the intro → "Owns cross-domain use-case orchestration a single starter must not perform
  itself; neither adapter calls a domain `*Port` at all."

**`marketplace-app/README.md`**
- AP1 "`platform-commons` — SPI contracts and DTOs" → "`platform-commons` — DTOs and shared types; never its `*Port`
  and `*Hook` interfaces (enforced by the architecture tests)."
- AP2 "The forwarder interfaces of the orchestrator (translations, locale, session) are implemented here." → "The
  orchestrator's forwarder interfaces for translations, locale and session are implemented here."

**`platform-commons`**
- PC1 README → "None on any sibling `org.ost.*` module, so any module can depend on it without a cycle." and "No
  Spring Boot starter outside test scope, since this module is never itself autoconfigured."
- PC2 "lets a consumer depend on just the DTO shapes without pulling in SPI contracts it doesn't need." → "lets an
  architecture rule keep the `spi` packages out of `marketplace-app` and `marketplace-rest-api` while they use the
  DTOs."; "types shared by all of them" → "types of no single domain".
- PC3 `pom.xml`: `<!-- Validation constraints on the shared DTOs. -->` above `jakarta.validation-api`,
  `<!-- Sort and Pageable in the port signatures. -->` above `spring-data-commons`.

**`query-lib`, `integration-tests`**
- Q1 comment of `PaginationSqlBuilder`: "empty for an unpaged request" → "empty for a null or unpaged request"
- IT1 "Domain starters themselves carry zero test code for this purpose." → "Domain starters themselves carry no
  Testcontainers test."

**Comments found wrong beside the READMEs** (same kind of error, outside the batch's own lines)
- X1 `AuditDomainHook` Javadoc: the line "Injected via {@code ObjectProvider} — gracefully absent when not
  registered." is removed; the hook is required.
- X2 `AuthLimitProperties` comment → `/** Limits per client address on client registrations and metadata-document
  fetches, under marketplace.auth.limits. */`
- X3 `UserService.save` comment (added by this batch) → `/** Reads the account as active first, so one already
  deleted is not updated. */`
- X4 `platform-commons/pom.xml`: "`UserSettingsDto`, serialized via Spring Boot's own auto-configured ObjectMapper" →
  "serialized via the \"userSettingsObjectMapper\" bean".

**Found, not in this batch** (behaviour, recorded only)
- `UserService.save` that keeps the role `ADMIN` takes no lock and `softDelete` leaves `version` alone, so a delete
  that happens during such a save does not stop it (read from the code, not reproduced).
- The history of a user who is not shown all rows compares each row with that user's own previous one, not with the
  entity's (may be intended).

**Run:** `haiku-worker` applies the edits; diff read. `build-and-test.sh` without tests (only comments, `pom.xml`
comments and READMEs change; unit 1541 and integration 1730 passed on the same code), then the map rebuild the batch
still owes, bookkeeping. No commit.

### Batch 14.5 (approved and applied 2026-12-31): records a task creates are marked, and a kept tally is a stated exception

The owner (2026-12-31): old numbers are not reworked; new records are marked; the rules get an abstract sentence so
that the close rule and the rule against hand copies no longer conflict.

**Why the number is kept.** improvement-207 first had the index generator tally the task files: every count was 0, no
task had the line yet. improvement-209 moved the number into the record, raised at close, 1 at creation because the
creating task is the first to apply it. `ADR-004` rejects the tally because a misspelt name silently counts as zero.
This plan's own reading, not recorded before: a tally also misses a record created outside any task.

**Cause of the wrong numbers.** Closing skips the records the task created, but the list does not show which they are
(`ADR-019` of the CI, `ADR-037` of the map); `ADR-010` of the orchestrator got a 1 mid-task and another at close.

1. `.claude/rules.md` "One fact, one canonical home", a new bullet after the one on a list, count or table:
   "- Exception: a tally of past events is kept by hand where a decision record says why it is not computed and names
   the steps that write it."
2. `.claude/commands/record-decision.md`:
   - "Procedure `new`" step 6: "Append the new `ADR-NNN (module)` key, followed by the word `new`, to the
     `adrs_referenced:` line of the current task's `## Operational notes` (replace `none`; skip only when no task file
     is in play)";
   - "Procedure `change`" step 6: "Append the key to the `adrs_referenced:` line, without `new`, unless the line holds
     it already".
3. `.claude/rules/backlog-tasks.md`:
   - "Closing a task": "Add 1 to `**Applied:**` in every ADR of its `adrs_referenced` line not marked `new` (a `new`
     one got its 1 when it was created), one count per task however many times the ADR is cited (adding
     `**Applied:** 1` right after `**Status:**` where the line is absent), then regenerate `.claude/nav/adr-index.md`.
     Only creation writes the number and only this step raises it.";
   - template line: "- adrs_referenced: <ADR-NNN (module), ADR-MMM (module) new, ... every ADR that actually shaped a
     decision or was followed in this task, in that exact key shape, `new` after one this task created, or none —
     merely reading an ADR does not count>";
   - `adrs_referenced` paragraph: "appends the ADR it creates, marked `new`, to the current task's line itself".
4. `.claude/nav/scripts/generate-adr-index.sh`, the index header: the restated close rule becomes "`**Applied:** N`
   (how many tasks have applied this decision; when it is written: `.claude/rules/backlog-tasks.md` \"Closing a
   task\")". Then the index is regenerated.
5. `.claude/DECISIONS.md` `ADR-004`, through `/record-decision change` (it shows old and new text and asks again):
   - point 1 gets "A record the task itself creates is followed by the word `new`.";
   - point 2: "except an ADR that task itself created" becomes "except one marked `new`", and it ends with "Nothing
     else writes or raises the number.";
   - rejected alternatives get "Counting by script from the task files also misses a record created outside any task.";
   - History: "2026-12-31: was the close skipping the records the task created, which had to be recalled; now the list
     marks them `new` and nothing else writes the number; reason: three records counted one task twice."
6. This task file: `ADR-008` to `ADR-011 (.claude)` get `new` in `adrs_referenced`; node 14.5 is retitled "A task marks
   the records it creates, so closing does not count them twice (changes ADR-004)" and marked done, node 14 becomes
   8 of 9, "Resume here" is rewritten; under node 14.6, noted for the owner: the `token_cost_*` sums are hand tallies
   no record covers; the operational notes get both plan reviews (tokens 193722 and 242849; 48 and 87 tool uses;
   1485 s and 418 s; background; their Coverage lines; two more `/review-plan`).

### Node 14.6: what is left, and the proposed parts (not approved yet)

Measured on 2026-12-31.

| Copy | Source it repeats | Found | Proposal |
|---|---|---|---|
| `<description>` of every `pom.xml` | the `Description:` header line, which the map generator reads; nothing in the repository reads `<description>` | 19 of 20 differ, one has none | part 1: remove the element; a fact only it holds moves into the header first |
| "Folder structure" of `scripts/README.md` | each folder's own README | 8 folders | part 2: remove |
| path table of `docs/api-collections/README.md` | `postman/README.md`, `scripts/README.md`; `flow-runner/` has no README | 4 rows | part 2: remove, the flow-runner facts move to its own place |
| type list of `ADR-001` (`platform-commons`) | the sources | names 49 of 115 types | part 2: keep the package groups, remove the type names (`/record-decision change`) |
| flag variants in `.claude/rules/scripts.md` | the script headers (every flag but the two Docker ones is there) | 30 flags named | part 2: keep the one command to use per script, point to the header for flags |
| entry-point table of `scripts/README.md` | the script headers | 17 rows; `infra-readme-standards` requires it | the owner's choice: a script writes it from the headers (recommended, a newcomer reads it), or it goes and the standard changes |
| `token_cost_*` of the operational notes | the `Agent calls` lines of the same block | of 56 tasks with both, 4 have sums above all their lines, 39 below (edit calls are outside the three kinds), 13 equal | the owner's choice; recommended: each call line gets its kind, the audit step of `/sync-docs` sums them, old tasks stay |

Owner, 2026-12-31: all proposed parts are accepted (the folder tree goes, the `ADR-001` list becomes a rule, a new
script writes the entry-point table); the `docs/api-collections` table waits for the flow runner redesign, no task for
it exists yet. Later the same day the owner moved it to improvement-292, node 7.

Not copies, no change: the variable table of `INFRASTRUCTURE.md` (its descriptions exist nowhere else; improvement-292
moves it), the support table of `scripts/activity-monitor/README.md` (results of real runs), the context of `ADR-001`
of `html-sanitizer-lib` (history). Already gone with 14.9: the `query-lib` method table and the `auth` feature list.

### Batch 14.6 (own approval): the last hand-kept copies (approved and applied 2026-12-31)

Written 2026-12-31, corrected after one plan review (11 findings, all taken; 8 widened part 3, 10 is named as accepted).
`haiku-worker` applies parts 1 to 5 (every text is below); the main thread writes the records of part 6 and checks the
diff.

**1. `pom.xml`.** Remove the `<description>` element from the 19 module poms that have one. First correct these seven
`Description:` header lines, so that no fact is lost and none stays wrong:

| Module | Header after the change |
|---|---|
| `advertisement-spring-boot-starter` | Advertisement domain module, owns Advertisement entity, repositories, and AdvertisementPort implementation. |
| `audit-spring-boot-starter` | audit subsystem starter, stores entity change snapshots in audit_log and serves timeline/activity read queries with the differences between them. |
| `html-sanitizer-lib` | shared HTML sanitizer + visible-text-length validator library for the starters that accept rich-text input. |
| `marketplace-mcp` | MCP server adapter that exposes the marketplace REST API to AI agents with the caller's own credentials, with no project dependencies. |
| `marketplace-orchestrator` | Application/BFF composition layer for cross-domain use-case orchestration between the delivery adapters and the domain starters. |
| `platform-commons` | Shared kernel holding the DTOs, models and SPI port/hook contracts used across all starters and marketplace modules. ("domain events" goes: there are none) |
| `taxon-spring-boot-starter` | Generic taxonomy domain module — owns Taxon/TaxonTranslation/TaxonAssignment entities, repositories, and the TaxonPort implementation. |

`.claude/skills/module-doc-standards/SKILL.md`, after "placed before the `<project>` opening tag.": "A module has no
`<description>` element: the header is its one description."

Accepted side effect: Maven then shows the description of the Spring parent pom in each module's effective pom;
nothing in the project reads it.

**2. Entry-point table.**
- The `Description` of each of these starts with a new summary sentence, the text there now follows on the next line
  (`.bat` files keep CRLF):

| File | New first sentence |
|---|---|
| `scripts/activity-monitor/run.sh` | Shows another script's run as a live step checklist. |
| `scripts/build-and-test/run.sh` | Builds the project and runs its unit and integration tests, no local Java needed. |
| `scripts/ci/run.sh` | Runs the full local CI. |
| `scripts/deploy-and-run/run.sh` | Builds the application and restarts it locally with its database and file storage. |
| `scripts/deploy-and-run/reset.sh` | Empties the database by recreating the application's public schema. |
| `scripts/docker-clean.sh` | Removes the project's containers and, on request, its volumes and caches. |
| `scripts/k8s/run.sh` | Deploys the application into a local Kubernetes cluster and checks it. |
| `playwright/run.sh` | Runs the Playwright browser tests. |
| `scripts/run-all-tests/run.sh` | Deploys the application and runs the unit, integration and browser tests. |
| `scripts/sonar/run.sh` | Runs the SonarQube code analysis. |
| `scripts/claude.bat` | Starts the Claude Code development container. |
| `scripts/opencode.bat` | Starts the opencode development container. |
| `scripts/clean.bat` | Removes build and test artifacts. |
| `scripts/collect-code.bat` | Collects the source files into one text file. |
| `scripts/pull-logs.bat` | Copies the latest logs and reports out of the containers. |
| `scripts/run-local.bat` | Runs the application with Maven on this machine, without a Docker image. |

- Two headers get facts that only the removed text held: `scripts/deploy-and-run/reset.sh`, after its new first
  sentence, "A faster, narrower alternative to `deploy-and-run.sh --reset`: containers and volumes stay (seconds,
  against about 7-10 minutes for a full wipe and rebuild)."; `scripts/deploy-and-run/run.sh`, the `--no-cache` line
  becomes "--no-cache       with --from-scratch: force rebuild ignoring Docker layer cache".
- New file `.claude/nav/scripts/generate-entry-point-table.sh` (97 lines; on a scratch copy: write and `--check`
  exit 0, an unknown flag 2, a missing marker 1, a too long summary 1):

```bash
#!/usr/bin/env bash
# ── Header ──────────────────────────────────────────────────────
# Description: Writes the entry-point table of scripts/README.md from the headers of the scripts.
# Usage: bash .claude/nav/scripts/generate-entry-point-table.sh [--check]
#   (no flags)  rewrite the table
#   --check     write nothing; fail when the README differs from what would be written
# Uses: bash, awk, sed, grep, sort, diff, mktemp, chmod, mv, scripts/utils/agentic-output.sh,
#   scripts/utils/usage-error.sh (usage_error).
# Env: None.
# Input: the "Description:" header of every scripts/*.sh and scripts/*.bat; for a script whose body hands over to
#   another one (bash "$ROOT/<path>" "$@"), the header of that one.
# Outputs: rewrites the README between its "entry-points" markers, one row per script name; on stderr what cannot
#   be read, and with --check the difference.
# Returns: 0 = written (or current, with --check); 1 = a marker or a summary sentence of at most 100 characters is
#   missing, or with --check the README is not current (nothing is written); 2 = unknown flag; else the status of
#   the failed command.
# ─────────────────────────────────────────────────────────────────
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../../.." && pwd)"
README="$REPO_ROOT/scripts/README.md"
source "$REPO_ROOT/scripts/utils/agentic-output.sh"
source "$REPO_ROOT/scripts/utils/usage-error.sh"
CHECK=false
for arg in "$@"; do
  case "$arg" in
    --check) CHECK=true ;;
    *) usage_error .claude/nav/scripts/generate-entry-point-table.sh "Unknown flag: $arg" ;;
  esac
done

# Prints the "Description:" header of the script $1 as one line.
description() {
  awk '
    { sub(/\r$/, ""); comment = /^[[:space:]]*(#|REM|::)/; sub(/^[[:space:]]*(#|REM|::)[[:space:]]*/, "") }
    /^Description:/ { on = 1; sub(/^Description:[[:space:]]*/, "") }
    on && (!comment || /^(Usage|Uses|Env|Input|Outputs|Returns|Notes):/ || /^──/) { exit }
    on { text = text (text == "" ? "" : " ") $0 }
    END { print text }
  ' "$1"
}

grep -qx '<!-- entry-points:begin -->' "$README" && grep -qx '<!-- entry-points:end -->' "$README" ||
  { echo "$README: no <!-- entry-points:begin --> and <!-- entry-points:end --> pair" >&2; exit 1; }

names="$(for file in "$REPO_ROOT"/scripts/*.sh "$REPO_ROOT"/scripts/*.bat; do
  file="${file##*/}"
  echo "${file%.*}"
done | LC_ALL=C sort -u)"

broken=0
table="| Entry point | What it does | Real logic lives in |"$'\n'"|---|---|---|"
for name in $names; do
  entry="$name.sh"
  [ -f "$REPO_ROOT/scripts/$entry" ] || entry="$name.bat"
  link="[\`$entry\`]($entry)"
  if [ "$entry" = "$name.sh" ] && [ -f "$REPO_ROOT/scripts/$name.bat" ]; then link+=" / [\`.bat\`]($name.bat)"; fi
  logic="$(sed -nE 's#^bash "\$ROOT/([^"]+)" "\$@"\r?$#\1#p' "$REPO_ROOT/scripts/$entry")"
  where="the script itself"
  if [ -n "$logic" ]; then
    target="${logic#scripts/}"
    [ "$target" != "$logic" ] || target="../$logic"
    where="[\`$logic\`]($target)"
    for doc in README DECISIONS; do
      if [ "${logic%/*}" != scripts ] && [ -f "$REPO_ROOT/${logic%/*}/$doc.md" ]; then
        where+=" · [$doc](${target%/*}/$doc.md)"
      fi
    done
  fi
  source_file="${logic:-scripts/$entry}"
  what="$(description "$REPO_ROOT/$source_file")"
  what="${what%%. *}"
  what="${what%.}"
  if [ -z "$what" ] || [ "${#what}" -gt 100 ]; then
    echo "$source_file: its Description must start with a summary sentence of at most 100 characters" >&2
    broken=1
  fi
  table+=$'\n'"| $link | ${what//|/\\|} | $where |"
done
[ "$broken" -eq 0 ] || exit 1

tmp="$(mktemp "$README.XXXXXX.tmp")"
trap 'rm -f "$tmp"' EXIT
TABLE="$table" awk '
  /^<!-- entry-points:end -->$/ { inside = 0 }
  !inside { print }
  /^<!-- entry-points:begin -->$/ { print ENVIRON["TABLE"]; inside = 1 }
' "$README" > "$tmp"
if $CHECK; then
  if ! diff "$README" "$tmp" >&2; then
    echo "$README is not current: run bash .claude/nav/scripts/generate-entry-point-table.sh" >&2
    exit 1
  fi
  exit 0
fi
chmod 644 "$tmp"
mv "$tmp" "$README"
```

- `scripts/README.md`: under "## Entry points" the text becomes "The table is written from the script headers by
  [`generate-entry-point-table.sh`](../.claude/nav/scripts/generate-entry-point-table.sh); do not edit it by hand. Each
  script's own header says what it does in full, its flags and its exact behavior." Then the two marker lines
  `<!-- entry-points:begin -->`, `<!-- entry-points:end -->` in place of the table, then
  "[`integration-tests/run.sh`](../integration-tests/run.sh) is a direct alternative to `build-and-test.sh` that needs a
  local Java install." Everything from the `---` above "## Folder structure" to the end of the file is removed. The
  script is then run once.
- It runs where the command tables are written: `docs/architecture/architecture-doc.sh` (the call, its comment "The
  tables of the commands README and of the scripts README are written here, on the host, before the sources are
  uploaded.", its `Uses:` line, in `Outputs` "The tables of .claude/commands/README.md and scripts/README.md are
  rewritten first, on the host, and stay rewritten if a later step fails.", in `Returns` "either table writer") and the `docs` stage of `scripts/ci/dagu/ci.yaml` (with `--check`).
- `.claude/nav/scripts/README.md`: the usage line, the sentence "`generate-entry-point-table.sh` writes the entry-point
  table of the scripts README; it runs where the command tables are written, except at task closing.", and the two
  arrows in the diagram; its first sentence ends "and the generated tables of the commands and scripts READMEs".
  `docs/architecture/README.md`: the diagram node names both table writers.
- `.claude/skills/infra-readme-standards/SKILL.md`, root README section: the bullets from "List every entry point" to
  "If an entry point is genuinely self-contained" become: "**The entry-point table is written by
  `generate-entry-point-table.sh`** from the script headers, between its markers; never edit it by hand. An entry point
  outside `scripts/` that no script there hands over to is named in a sentence under the table. A script whose body hands
  over to another one shows that one's summary and place." and "No diagram at this
  level; the diagram belongs to whichever level owns the branching logic."
- `.claude/skills/infra-doc-standards/SKILL.md`, after the "lean, one-sentence gist" paragraph: "For an entry point and
  the script it hands over to, that first sentence is at most 100 characters: the entry-point table of the scripts
  README is written from it." In the paragraph "What any single file does … is never README's job" add "The one
  exception is a table that a script writes from file headers, between its markers.", and "entry-point descriptions"
  below becomes "entry-point table".

**3. Flag and script lists in instructions and READMEs.**

`.claude/rules/scripts.md`:
- Deployment: the paragraph "Use `--reset` … deep clean (see warning above)." becomes "Every flag of the deploy: the
  header of `scripts/deploy-and-run/run.sh`."
- Local run: the `--prod` line goes; "Every flag: the header of `scripts/run-local.bat`."
- Sonar: the `--no-gate` line goes; the comment of the `.bat` line becomes "Windows -- removes the old report first,
  then the same"; "Every flag: the header of `scripts/sonar/run.sh`."
- Unit and integration tests: only the `--unit --integration` command stays; "`scripts/build-and-test/build.sh`'s own
  header for every flag" becomes "the header of `scripts/build-and-test/run.sh` for every flag" (`build.sh` has none).
- `integration-tests/run.sh`: only the command without arguments stays; "Every flag and filter: its header."
- Cleaning: the `--caches` line goes.
- Three other hand lists of the same file: the parenthesis of script names in step 0 ("For any top-level script that
  reports its steps through `scripts/utils/agentic-output.sh`", and in the same step "a script that reports no steps"
  for "a script outside that list"); the callers of the plugin script (the sentence naming them goes, "The scripts
  that need a plugin source this file and call the matching function", and the two script names in the "`docker compose`
  CLI plugin" paragraph go too); the variable names the compose files read
  ("read their variables from the repo-root `.env`").
- "Scripts" section: the four script bullets become "Always use the project scripts, never raw docker/mvn commands;
  `scripts/README.md` lists them with what each does."

Other files, the same way:
- `.claude/rules/playwright.md`: of the seven commands only `bash /app/playwright/run.sh e2e --ux  # always pass --ux`
  stays; "Every flag: the header of `playwright/run.sh`."
- `.claude/commands/deploy-and-run.md`: "Optional flags: …" becomes "Flags: the header of
  `scripts/deploy-and-run/run.sh`."
- `playwright/README.md`: "Running" keeps `bash playwright/run.sh e2e --full --ux` and "Every flag and mode: the header
  of [`run.sh`](run.sh)."; "Screenshot of any page" keeps its first command.
- `scripts/activity-monitor/README.md`: the command block keeps the `deploy-and-run.sh` example, the `ci.sh
  --foreground` case and the non-contract command; the other script lines, `--watch`, `--render` and the `--profile`
  sentence go (the support table lists the scripts, the header has the flags).
- `INFRASTRUCTURE.md` "Quickstart" is not edited here: improvement-292 replaces it.

**4. Token sums.**
- `.claude/rules/backlog-tasks.md`: the three `token_cost_*` lines of the block go; the call line becomes
  `- <purpose> | kind=<review|research|verification|edit> | subagent_type=<X> | …`; "the `token_cost_*` fields above
  stay Agent-only for this reason" becomes "token sums are taken from the `Agent calls` lines and cover agents only".
- `.claude/agents/review/deep-review-orchestrator.md`: the two `token_cost_*` bullets go; its call line gets
  `kind=<review|verification>` (lens calls are `review`, verifiers and the step-5 call `verification`).
- `.claude/commands/sync-docs.md`, step A5: "token cost by the `kind` of the `Agent calls` lines, sum and average per
  task: a block's `token_cost_*` fields, where it has them, plus its call lines that name a `kind`".
- Blocks already written are not converted; their fields are kept and no longer updated.

**5. Not touched:** the `docs/api-collections` path table (waits for the flow runner redesign).

**6. Records** (`/record-decision change`).
- `.claude` `ADR-009`: title "The tables of the commands and scripts READMEs are written by scripts"; added to
  Decision: "`.claude/nav/scripts/generate-entry-point-table.sh` writes the entry-point table of `scripts/README.md`
  from the `Description` header of each script and of the script it delegates to; the first sentence is the row's text.
  It runs in the same places, except at task closing. A table of
  entry points is written from headers, although a table of classes is not (ADR-008): a newcomer looks for a script on
  the GitHub page of `scripts/`, where no command can be run."; added consequence: "A script without a summary sentence of at
  most 100 characters stops it, and with it `architecture-doc.sh` before the map is built." History: "was the two
  command tables only; now also the entry-point table; reason: it was a hand copy of what the script headers hold".
- `platform-commons` `ADR-001`: title "One package per domain in `platform-commons`, shared types in `core`"; the list
  of types in Decision becomes: "`core` holds the types of no single domain. Every other domain has one package of its own,
  and inside it the types are grouped by purpose: `dto`, `model`, `spi`, and `api` or `util` where a domain needs them;
  `counter` keeps its own classes at the root of its package.
  `AttachmentAuditPort` is a `*Port` because of its call direction (ADR-025); there is no `AttachmentMediaChangeHook`."
  History: "was a list of every type per package; now the grouping rule; reason: the list named 49 of 115 types and 6
  of 13 packages". The deletion of `CategoryChangeSnapshotDto` stays recorded in the entry that already states it.

- Three outdated phrases, fixed in place with `Verified` (no `History`, the decisions do not change): `audit` `ADR-001`
  "`AuditableSnapshot` marker interface carries" becomes "`AuditableSnapshot` carries"; `marketplace-app` `ADR-019` and
  `platform-commons` `ADR-026` "marketplace → starter" becomes "caller → starter".

**Proof.** The script writes the table, then `--check` passes (its failing cases are seen on the copy).
Every changed pom parses as XML. `bash -n` on the changed scripts; ShellCheck, the build and the map rebuild come with
the closing CI run. `git add`, no commit.

**Bookkeeping.** Nodes 14.6.1 to 14.6.5 get "✅", 14.6 "◐" (14.6.6 waits), "Resume here" and the operational notes are
updated. Open for the owner before closing: where the `docs/api-collections` table is recorded.

### Node 15 plan: the points left for the owner (reviewed once, approved and applied 2026-12-31)

Owner, 2026-12-31: fix these, with a plan; add context to each row and review it. Sources: "Left for the owner" of
"Batch 7.3 run" (points 1 to 13), ADR-007, ADR-010 and ADR-011 of `.claude`, `.claude/settings.json`, `.git/hooks`
(samples only). One plan review: 10 findings, all taken. `haiku-worker` applies 1 to 7; the main thread does 9.

**1 (points 3, 13), `.claude/rules.md`.** Why: read literally, opening a file needs approval, which is not done in
practice; `git add` is a second exception the rule denies; "runs automatically" reads as a hook, and no hook stages.
- "`git add` runs automatically after every file change; commit does not." becomes "`git add` is your own step after
  every finished file change, never for a deliberate temporary break; no hook does it. It never includes a commit."
- "**Every action must be approved by the user before execution; the one exception is writing the plan into an existing
  task file.**" becomes "**Every action except reading and searching must be approved by the user before execution; the
  two exceptions are writing the plan into an existing task file and `git add` of a finished file change.**"
- "Before doing anything, present the plan in this order:" becomes "Before any action that needs approval, present the
  plan in this order:".

**2 (point 1), `.claude/rules.md`.** Why: the rule describes a step by which the agent satisfies the commit hook; the hook
opens only on a commit request in a prompt, so no such step exists. The bullet "A hook-gated commit step takes two
separate Bash calls ..." becomes "Only the owner's own commit request may open the commit hook; never create its marker
by hand."

**3 (points 4, 6, 7).** Why: `/autopilot` takes one approval for a whole task, keeps going after flagging a problem and
may run one test layer for a small change; the rules say the opposite of all three and name no exception there.
`.claude/rules.md`, after the first paragraph of the Approval Rule: "`/autopilot` replaces, for one run, the per-step
approvals, the stop of \"Error Reporting\" and the full-suite line of the Definition of Done with what its command file
says." `CLAUDE.md`: the bullet "`/autopilot` is an explicit per-run opt-out ..." goes (it would be a second copy).

**4 (point 5).** Why: the Definition of Done says "the module's `DECISIONS.md`", and eight modules have only a generated
pointer file that must not be edited.
- `.claude/rules.md`: "An architectural change is in the module's `DECISIONS.md` (a new record, or a change in place with
  its `History` line), written through `/record-decision`, never by hand." becomes "An architectural change has its
  decision record (`CLAUDE.md` \"Architectural Decisions Log\"): a new one, or a change in place with its `History` line,
  written through `/record-decision`, never by hand."
- `CLAUDE.md`: "A module with no `DECISIONS.md` of its own has a generated, pointer-only one (`.claude/nav/adr-index.md`
  \"Pointer-only files\"); never hand-edit it." becomes "A module with no `DECISIONS.md` of its own has a generated,
  pointer-only one (`.claude/nav/adr-index.md` \"Pointer-only files\"), never hand-edited: a decision about such a module
  goes into the file it belongs to, with an `**Also affects:**` line that names the module."

**5 (point 8), `.claude/rules.md`.** Why: the only exception named is the script headers, while `module-doc-standards`
also requires file headers in `pom.xml` and Liquibase changelogs and a purpose paragraph on an interface. "Every code
comment, in production and test code, is one line or none. The only exception: the file and function headers
`infra-doc-standards` requires." becomes "Every code comment, in production and test code, is one line (one statement,
which may wrap) or none. The only exception: the headers `infra-doc-standards` and `module-doc-standards` require."

**6 (point 9), `.claude/rules.md`.** Why: "sibling modules" reads as covering the shared libraries, and every starter
imports `platform-commons`. The sentence stays; after "**No direct imports between sibling modules.**" add
"`platform-commons` and the shared libraries are not siblings; a module's own rules may still restrict them."

**7 (point 2), `.claude/rules.md`.** Why: one bullet says offer several options and let the owner choose, the next says
recommend one and do not ask if a record settles it.
- "then offer several concrete options with trade-offs, not one predetermined solution, and let the choice be made from
  there." becomes "then offer several concrete options with trade-offs, not one predetermined solution, mark the one you
  recommend and name the record that bears on it, if one does; the choice is the owner's."
- In the next bullet, "for a decision already made on the same question, and apply it instead of asking again. Rank the
  rest against the code-quality goal and recommend one, with the reason. Ask only when ..." becomes "for a decision
  already made on the same question. Outside a design complaint of the owner, apply it instead of asking again, rank the
  rest against the code-quality goal, recommend one with the reason, and ask only when ..." (the rest unchanged).

**9 (plan review timing).** Why: the rules and ADR-007 say a plan is reviewed on the owner's request; a note of this file
and a memory note, which records the owner saying that plans need a review, say before every plan. No change to the rules.
- "How the owner works": "is reviewed by `plan-approval-reviewer` before it is put to the owner" becomes "is reviewed by
  `plan-approval-reviewer` when the owner asks"; the "Not settled" bullet of "Resume here" goes.
- `feedback_review_timing.md`, description: "Code review once when the whole task is done; plan review only when the
  owner asks". First line of the body: "Run the plan review (`plan-approval-reviewer`) only when the owner asks for it;
  run the code review (`/code-review`, `/deep-review`) only once, when the whole task is finished, not after each part or
  step." **Why:** keeps both quotes and adds "later the owner approved rules that run a plan review on request". **How to
  apply:** "Keep proposing plan reviews, and" goes.
- `MEMORY.md` line: "- [Review timing](feedback_review_timing.md) — plan review only on the owner's request; code review
  once when the whole task is done".

No change: point 10 (re-reading the rules costs tokens; the owner relies on it), point 11 (no size limit for Haiku,
already decided), point 12 (a remark on tone, no requirement changes).

Item 8, a proposal that is not one of the 13, is out of this plan and asked separately: "While the owner complains or
says they did not understand, answer and start no further change until you have asked and got a yes."

**Proof:** the diff is read back against these texts. **Bookkeeping:** node 15, "Resume here", the operational notes with
the Haiku call; no commit.

### Closing plan (step 1 done 2027-01-01; the later steps get their own approval)

Reviews run before the full CI pass, so that their fixes do not force a second pass.
1. Both reviews of the whole task, once, side by side, read-only: `/deep-review task improvement-285` (every commit of
   the task plus the uncommitted changes: 326 files, 164 of them code) and `/code-review` on `7599e031^..HEAD` with the
   uncommitted changes, no level named.
2. The confirmed findings, with their own plan.
3. `/sync-docs task improvement-285`, after all reviews and their fixes (the owner, 2026-12-31).
4. One full CI run: `bash scripts/activity-monitor.sh -- bash scripts/ci.sh --foreground`, which also copies the
   generated architecture files, some of them tracked, back into the tree.
5. "Closing a task" of `.claude/rules/backlog-tasks.md`. Before it: the owner's word on the path table that was moved to
   improvement-292 without approval.

Step 2, by group, each with its own detailed plan and approval (not approved):

| Group | What is wrong | Findings |
|---|---|---|
| 1 | Protections and scripts behave wrongly | D1, D2, D3, D4, D5, H2, C1, C2, C3, C4, C6 |
| 2 | Tests repeat the same steps; one garbled comment | D6, H5, H8, H9, H10, C7 |
| 3 | Instructions and READMEs stale or said twice | D7, D8, D11, D15, D16, D17, D18, D20, H1, H4, H14 to H18 |
| 4 | Task files of the backlog | D9, D10, D13, D14, H13 |
| 5 | Small code cleanup, and `.claude/hooks/__pycache__/` left untracked | D12, D19, H3, H6, H7, H11, H12, C5 |

D9 is done (2027-01-01): "Resume here" and "Approach" point to this plan instead of restating it.
D12 goes against node 12.1 of this task ("the present reads stay"): the owner's word is needed.

Bookkeeping of step 1: the operational notes of both reviews, and the Haiku call that added the item 8 sentence to
`.claude/rules.md` (tokens=39643, tool_uses=2, duration_s=22, foreground).

### Closing group 1 plan: protections and scripts (approved 2027-01-01)

Findings D1 to D5, H2, C1 to C4, C6. Owner, 2027-01-01: prepare this plan.

**A. One reading of a command (D1, C1).** Main thread. `bash-write-guard.py` takes over the two inline hooks of
`.claude/settings.json` (the raw docker/mvn block and the read-the-rules gate), which are removed through
`/update-config`.
- `Analysis.run`: `mvn`, `mvnw` or `docker` in command position marks raw use; it is blocked for `docker build|run` and
  for a Maven word matching `\b(compile|test|clean|package)\b`, as now. Denied with today's messages; other raw use
  gets today's note.
- A project script run without `/tmp/claude-nav-check/<session>/{context-loading,flows,scripts-rules}` is denied.
- Changes of behaviour: caught from now on `nice mvn`, `if mvn test`, `bash -c 'mvn test'`, `cd scripts && ./ci.sh`;
  no longer blocked: the words inside a search pattern, an `echo` or a heredoc; `playwright/run.sh` and
  `integration-tests/run.sh` also need the three reads. If the guard itself fails, these two now ask, not block.
- The commit block stays as its own text match: it over-blocks, and for a commit that is the safe side.

**B. The guard's own mistakes (C3, C4).** Main thread.
- `parse`: `((` and `[[` are skipped also when every earlier word is in `PREFIXES` or is `for`.
- Asks from now on: `function f { rm x; }`, an awk program that redirects `print`, `git diff|log|show|format-patch
  --output`, `git worktree add|move|remove`, `git branch -d|-D|--delete|-m|-M|--move`.

The guard is edited in a copy, `.claude/hooks-next/` (the same repo root, not under `/tmp`), where `test-hooks.py` with
the new samples passes before the live files are replaced; the copy is then removed. Header of the guard, header and
samples of `test-hooks.py` (it creates the three reading markers of its session) and the flow chart of
`.claude/hooks/README.md` follow. A settings change is proven only in a new session.

**C. Scripts.** `haiku-worker`.
- D2 `scripts/ci/run.sh`: both hand-written usage errors call `usage_error scripts/ci/run.sh` (exit 2, not retryable);
  the flow chart of `scripts/ci/README.md` follows.
- C2 same file: `--sync-artifacts` runs after the lock and the active-run check, never builds the image; header and
  flow chart follow.
- D3 `scripts/deploy-and-run/reset.sh`: exit-2 cases call `usage_error`; `refuse` strips quotes from its JSON message.
- H2 `scripts/utils/ensure-sonar-token.sh`: images that cannot be listed or pulled return 3; `scripts/sonar/run.sh`
  reports 3 as a retryable image error; both headers follow.
- D4 `docs/api-collections/scripts/run-flows.mjs`: exit codes of `--help` become "0 at least one step passed and none
  failed; 1 at least one step failed; 2 usage, config or read error, no steps selected, or no step ran".
- D5 `.claude/nav/scripts/generate-adr-index.sh`: the pointer test calls `is_pointer_file`.
- C6 `.claude/nav/scripts/generate-command-tables.sh`: the read loop skips an empty name.

**D. Record.** `/record-decision change .claude ADR-010`: the block of raw tools and the read-the-rules gate use the
same reading of a command; its text is shown before it is written.

**Proof:** new samples of `test-hooks.py` fail before and pass after; each script case is shown failing before and
passing after; C2 is shown during the closing CI run. **Bookkeeping:** tree, operational notes; no commit.

**Corrections after the plan review (9 findings, all accepted; they overrule the text above; approved 2027-01-01)**
- C2 changes ADR-014 (scripts/ci), which says `--sync-artifacts` takes no lock: `/record-decision change`, text shown
  before it is written.
- `parse`: the skipped `((` and `[[` spans still have their `$(...)` and backticks parsed; asking and denied samples
  `if [[ -n $(rm f) ]]`, `if [[ -n $(mvn test) ]]`.
- The guard reads the inner command of `docker exec` for raw use and project scripts only, not for writes; samples.
- Told to the owner: a failing guard asks instead of blocking raw builds; `playwright/run.sh` and
  `integration-tests/run.sh` need the three reads.
- Proof: the false blocks are shown by piping an event into the present inline command before it goes; a sample reads
  the raw-use note; H2: `ensure_sonar_token` with a missing compose file under `/tmp` returns 1 before and 3 after;
  D3: `reset.sh --container 'a"b'` (the unknown-flag case never reaches `refuse`).
- Also edited: `.claude/rules.md` re-read section (the gate covers the two other runners too), the `Uses` header of
  `reset.sh`, the prose of `.claude/hooks/README.md` about the markers.
- `git branch` flags are read with `short_flags()` (`-dr`, `-qD`); `awk` with `system(...)` or `print | "cmd"` asks.
- Order: replace the guard, run `test-hooks.py` on the live files, then remove the two inline hooks.

**Done 2027-01-01 (parts A to C), all staged:** `test-hooks.py` 360 checks, 0 wrong on the new guard, 30 wrong on the
old one; each script case failed before and passed after (unknown flag 1 → 2, quotes in the JSON message, `--help`,
missing images 1 → 3, the table generator). Found on the way and fixed: the moved `--sync-artifacts` block would have
got the default "every stage", so a missing Sonar report would have failed the copy. Agent: `haiku-worker`, effort
low, 98368 tokens, 32 tool uses, 128 s. Part D written after the owner saw the texts (ADR-010 `.claude`,
ADR-014 scripts/ci). Open: the two inline hooks are gone from `settings.json` but a running session keeps them, so a new session has to
show that `echo "a; mvn test"` passes; `--sync-artifacts` is shown in the closing CI run.

**Notes for the implementation** (from reading the code on 2027-01-01; nothing was run)

Guard, `.claude/hooks/bash-write-guard.py`:
- `parse`: both tests `and not command.words` (the `((` branch and the `[[` branch) become
  `and all(w in PREFIXES or w == 'for' for w in command.words)`.
- `without_prefixes`: the loop also takes a first word `function` and drops it with the name after it.
- `Analysis.__init__` gets `raw_used` and `raw_blocked`; `Analysis.run` sets them right after `name, args` are known and
  goes on with its usual dispatch.
- `written_by`, `awk` or `gawk` without `-i inplace`: read the program (first operand; `-f`, `-v`, `-F` take a value):
  replace string literals by placeholders, drop parenthesised groups, then a `>` or `>>` inside a `print` or `printf`
  statement is a redirect; a literal target is that file, a variable one is an unknown path.
- `run_git`, before the `GIT_WRITES` test: `diff`, `log`, `show`, `format-patch` with `--output` write that path
  (`option_value(rest, None, '--output')`); `worktree add|move|remove`, and `branch` with one of the flags, are writes.
- `decide`: marker folder (deny), raw command (deny), script without the reads (deny), then today's allow and ask.
  `main` adds the raw-use note (`systemMessage` and `hookSpecificOutput.additionalContext`), with or without a decision.
- Keep the three texts of the inline hooks of `.claude/settings.json`: the block message, the reading-gate message and
  the raw-use note.
- Header: `Description` names the two new denials, `Input` names the reading markers.

`.claude/hooks/test-hooks.py`:
- `decision()` reads `permissionDecision` with the default "no answer": a note alone has none, and the script would
  crash on it.
- It creates `/tmp/claude-nav-check/<SESSION>/{context-loading,flows,scripts-rules}` for the existing script samples,
  removes them at the end, and adds one check: a script run without them is denied.
- New denied: `nice mvn clean package`, `if mvn test; then :; fi`, `bash -c 'mvn test'`, `docker build .`.
- New passing: `grep -E "(docker build|docker run)" f`, `echo "a; mvn test"`, a heredoc that holds `mvn test`,
  `if (( a > 1 )); then :; fi`, `while (( i > 0 )); do :; done`, `if [[ $a > $b ]]; then :; fi`,
  `for (( i=10; i>0; i-- )); do :; done`.
- New asking: `function f { rm x; }; f`, `awk '{print > "f"}' a`, `git diff --output=f`, `git worktree add /app/x`,
  `git branch -D x`.
- The copy in `.claude/hooks-next/` works because both files take the repo root from their own place, two folders up.

Scripts, exact edits (enough for `haiku-worker`):
- `scripts/ci/run.sh`: source `scripts/utils/usage-error.sh` beside the other utils and name it in the header `Uses`;
  the `*)` branch becomes `*) usage_error scripts/ci/run.sh "Unknown flag: $arg" ;;`; the `if [ -n "$NEXT" ]` block
  becomes `[ -z "$NEXT" ] || usage_error scripts/ci/run.sh "Missing value for --$NEXT"`; `NEED_BUILD` is set only when
  `SYNC_ARTIFACTS_ONLY` is empty; the whole `if [ -n "$SYNC_ARTIFACTS_ONLY" ]` block moves to right after the call of
  `refuse_if_run_active`.
- `scripts/deploy-and-run/reset.sh`: source `usage-error.sh`; `--container` without a value and the `*)` branch call
  `usage_error scripts/deploy-and-run/reset.sh "<the present message>"`; in `refuse` the JSON message is `"${2//\"/}"`.
- `scripts/utils/ensure-sonar-token.sh`: both `pull_compose_images "$compose_file" || return 1` become `|| return 3`,
  and both `Returns:` lines name 3. `scripts/sonar/run.sh`: before the `-ne 0` branch add a branch for
  `"$TOKEN_STATUS" -eq 3` with `emit_agentic_error_block "transient" "true" "sonar-images" "The SonarQube images could
  not be listed or pulled -- see the message above."` and `exit 1`.
- `.claude/nav/scripts/generate-adr-index.sh`: `if head -n 1 "$file" | grep -q '(generated index)'; then` becomes
  `if is_pointer_file "$file"; then`.
- `.claude/nav/scripts/generate-command-tables.sh`: first line inside the `while IFS=$'\t' read` loop:
  `[ -n "$name" ] || continue`.

Failing cases to show: `bash scripts/ci.sh --bogus` (exit 1 today, 2 after); `reset.sh 'a"b'` (broken JSON today);
`run-flows.mjs --help`; the table generator on a copy of the tree with no "Commands used" block.

Draft of the ADR-010 (`.claude`) change, shown to the owner before it is written: one more Decision bullet, "The block
of raw `docker build|run` and Maven build goals and the gate that wants the script rules read before a project script
use the same reading of a command."; History: "was two text matches of their own in `settings.json`; now the guard's
reading; reason: three readings of one command disagreed".

## Step 17.2 plan (reviewed by `plan-approval-reviewer`: 9 findings, all applied; approved and applied 2027-01-01)

The owner chose a separate rules file over restructuring `.claude/rules.md` or a skill.

New file `.claude/rules/plan-approval.md`, no `paths:` line (loads in every session). Title: "The plan shown for
approval: its form, how to fill it, what counts as a yes". Sections, in order:
1. the paragraph "For a multi-step change ..." of `rules.md`, unchanged;
2. "The form": an empty copyable form (`**Plain-language:**`, `Topic`, `Agent`, `Model`, table `As it was | Result`,
   table `Checked | Result`, `Do you approve <what exactly>?`);
3. "Filling the form": one bullet per field, the wording of the present template and "Checks" bullets, "this file"
   becoming `.claude/rules.md`;
4. "Example": the present one, its question becoming "Do you approve renaming the method?";
5. "What counts as approval": the present bullets, "its own plan with the technical layer (...)" becoming "its own plan
   (exact file, method, behavior)";
6. "Plan review on request": the present bullets, unchanged.

Other edits:
- `.claude/rules.md`: "Approval Rule" keeps its first two paragraphs and gets "Present the plan in the form of
  `.claude/rules/plan-approval.md`, which also says what counts as approval, then **STOP and wait for explicit
  confirmation** before executing."; "states its own plain-language and technical layers" becomes "states its own plan
  in that form"; "its technical-layer plan" (Haiku rule) becomes "its plan"; the re-read section gets "Before a plan
  is put up, `Read` `.claude/rules/plan-approval.md` too."
- `.claude/commands/review-plan.md` lines 11 and 19: the "Plan review on request" section of
  `.claude/rules/plan-approval.md`.
- `.claude/commands/deep-review.md` line 47, `reduce-code.md` line 109, `deep-research.md` line 43: the form of
  `.claude/rules/plan-approval.md`.
- `.claude/commands/autopilot.md` line 29: "(plain-language layer first, technical layer second)" becomes "in the form
  of `.claude/rules/plan-approval.md`".
- `.claude/nav/flows.md` lines 15 and 47: the flow is in `.claude/rules/plan-approval.md`.
- `.claude/README.md` lines 12-13 and `.claude/nav/rules-loading.md` lines 3 and 27-28: a rules file without `paths:`
  loads in every session, `plan-approval.md` is one.
- `backlog/tasks/improvement-215-approval-gate-requires-template.md` lines 4, 10, 35: the template is in
  `.claude/rules/plan-approval.md`; the old field list in line 10 goes.
- `.claude/DECISIONS.md` ADR-001 point 4, through `/record-decision`: the Approval Rule stays eagerly loaded, its plan
  form in `.claude/rules/plan-approval.md`; `History` line; ADR index regenerated.

## Step 17.3 plan (reviewed by `plan-approval-reviewer`: 3 findings, all applied; approved and applied 2027-01-01)

`.claude/rules/plan-approval.md`, "The form", the fenced block from the first table to the question becomes:

```
| As it was | As it will be |
|---|---|
| **1.** <the file or place, what it holds, how it is now> | <the same file or place, what changes, the benefit> |
| | ↳ ✅ <what was checked and what it showed> |
| | ↳ ⚠️ **NOT CHECKED:** <what>. **Impact <high or low>:** <why> |

**Whole plan:**
- ✅ <source or review: what it showed>

Do you approve <what exactly>?
```

"Filling the form": the bullets from "As it was" to "Checked" become (the three sub-bullets about how to check stay
under the last one; their last sentence ends "needs no new checks"):

- **As it was** and **As it will be:** one table. Each item is one numbered row: in As it was the file or place by its
  full path, what it holds and how things are now (a side effect or follow-up step is named here); in As it will be
  the same file or place, what changes, in the order of As it was, and the benefit. An exact new text, value, method
  signature or SQL that does not fit a cell follows under the table.
- **Every cell and line** is coherent, concrete and short, in words a non-technical person can follow: a term is
  explained where it appears, with an example where it helps, and a thing is named in full each time, with the words
  that say which one it is ("the quotes in the database container's name", not "the quotes"), even when an earlier
  cell has named it.
- **Checks:** one row per source directly under the item it concerns, the first cell empty, the second starting with
  `↳`: `✅` what was checked and what it showed or changed, or `⚠️ **NOT CHECKED:**` what was not, then
  `**Impact high**` or `**Impact low**` and why. A check of no single item, such as a review, goes into the "Whole
  plan" list with the same marks. Both hold the author's own checks and the findings of a review the owner asked for.

"Example": the part from its first table to the end becomes:

> | As it was | As it will be |
> |---|---|
> | **1.** The file `/full/path/File.java` builds the activity tab, the page that lists who did what. Its method (a named piece of code) `getMediaActivity` takes only the user's id, so it cannot see the entries already on the activity tab and the tab shows the wrong reviewer. | In the file `/full/path/File.java` the method `getMediaActivity` is renamed to `merge` and also takes the entries already on the activity tab, so the tab shows the reviewer who really approved the change. |
> | | ↳ ✅ The file `/full/path/File.java` was read: the method `getMediaActivity` takes only the user's id. |
> | | ↳ ⚠️ **NOT CHECKED:** the activity tab was not opened in a browser. **Impact low:** a test of the method covers the reviewer's name. |
>
> New signature: `merge(Long userId, List<ActivityItemDto> baseItems)`
>
> **Whole plan:**
> - ✅ The index of decision records: no decision about the activity tab's method.
>
> Do you approve renaming the method?

"Plan review on request", the fourth bullet: "Fix the plan by the findings, show them under the items they concern or
in the "Whole plan" list (a rejected one with its reason), then the corrected plan and one question: whether the owner
approves it."

`.claude/commands/review-plan.md` step 3: "Then show the agent's findings in the checks table" becomes "Then show
each of the agent's findings under the item it concerns or in the "Whole plan" list".

`.claude/DECISIONS.md` ADR-007 Decision 4, through `/record-decision`: "in the checks table" becomes "with the checks
of the plan", with a `History` line; ADR index regenerated.

## Findings

### Step 1: Scripts that destroy data or report false success (G4)

Decision: fix (2026-12-26).
Recorded decisions to watch: `--no-gate` is the opt-out of the quality gate only (`scripts/sonar/DECISIONS.md`); the rule "only newer `.java` files make a starter stale" is recorded in `integration-tests/DECISIONS.md:220-221`, so the fix of 20.404 changes that record.
Related open task: none.

| ID | Severity | Where | What to do |
|---|---|---|---|
| 2.3 | high | `scripts/ci/run.sh:432` (check at `:472`) | A second CI call wipes and re-copies the sources, may remove the container, and only then refuses because a run is active. Check first, change nothing if one is active. |
| 2.4 | high | `scripts/deploy-and-run/reset.sh:58` | Without a matching container it drops the schema of the first database published on 5432, with no project label check. Act only on this project's container, else stop. |
| 2.5 | high | `scripts/build-and-test/build.sh:164` | A mistyped test name runs no tests and reports PASSED. Fail when a named test matches nothing. |
| 2.7 | high | `scripts/sonar/run.sh:276`, `:356` | A failed issue fetch leaves the previous report to be copied out as current. Drop the old report first and fail on a failed fetch. |
| 2.13 | medium | `playwright/run.sh:202` | A spec that failed to copy is silently absent from a green run. Stop on a failed copy. |
| 2.14 | medium | `scripts/utils/ensure-sonar-token.sh:56` | The readiness loop has no time limit. Add one and fail with a message. |
| 2.15 | medium | `scripts/deploy-and-run/run.sh:141` and three more `run.sh` | Unknown flags are ignored, the defaults run and report success. Reject unknown flags; find the other three first. |
| 2.20 | medium | `scripts/ci/run.sh:507` | A background run reports success without knowing that the run started. Confirm the start first. |
| 5.2 | not rated | `docs/architecture/scripts/check-architecture-model-freshness.sh` | The check leaves `.claude/nav/adr-index.md` with reordered rows, and under low memory says "stale" instead of failing. Leave the tree unchanged; report a failed run as a failure. |
| 20.205 | low | `scripts/activity-monitor/run.sh:109-113` | The failure pointer of `api_flows`, and of `e2e` with the default teardown, names a removed container (the other test steps too once 20.213 is fixed). Point to something that survives; fix with 20.213. |
| 20.213 | medium | `scripts/build-and-test/run.sh:177`, `:254`, `:276-277` | `set +e` leaves the ERR trap on, so a failed build or test exits at once: no copy of logs and reports, container kept, error labelled retryable. Switch the trap off as `build.sh:146-147` does. |
| 20.214 | medium | `scripts/sonar/run.sh:58`, `:75`, `:245-251` | A failed gate or scanner fires the trap: old `report.html` stays, no `quality-gate` block, `--no-gate` exits non-zero. Fix, and keep a real scanner failure non-zero: removing the trap alone would make 2.6 true. |
| 20.301 | medium | `docs/architecture/scripts/model/metrics.sh:53-106` | With `--with-sonar` a failed request is published as zero lines, complexity and smells on Code Quality > Sonar Metrics, exit 0. Check every answer; fail or publish no metrics. |
| 20.403 | high | `integration-tests/run.sh:45`, `:75`, `:174-175` | A mistyped class name, or a mistyped flag with no valid class name, runs zero tests and prints PASSED. Reject unknown flags; fail when nothing matched. |
| 20.404 | medium | `integration-tests/run.sh:113` | A change of only a changelog, resource or `pom.xml`, or a deleted class, reinstalls nothing, so an old JAR is tested. Watch those too and update the record. |
| 20.405 | medium | `integration-tests/run.sh:142`, `:146` | Old Surefire reports and `jacoco.exec` are not cleaned, so earlier results pollute this run's reports and coverage. Remove them before the run. |
| 20.406 | medium | `integration-tests/run.sh:84` | `--sandbox` removes every Testcontainers container on the host, also the database of a running CI. Narrow by published port as `build.sh:205` does; update the header (`run.sh:13`). |
| 20.407 | low | `docs/architecture/architecture-doc.sh:87-97` | The result of the source upload is ignored: the model can be generated from a partial tree with exit 0. Check the upload. |
| 20.408 | low | `docs/architecture/architecture-doc.sh:103-109` | Copy-back failures are hidden, old files stay and the script exits 0. Fail on a failed copy. |
| 20.410 | low | `docs/api-collections/scripts/run-flows.mjs:214` | A run in which every step was skipped exits 0 and is reported as passed. Exit non-zero when nothing ran. |
| 20.416 | low | `.claude/commands/reduce-code/check-batch.sh:65`, `:91` | A mistyped batch path measures nothing and exits 0; an absolute or `./` path reports each file as not in the batch. Normalise paths; fail on a path that matches nothing. |

Rejected, not to be done: 2.6 (the ERR trap fires at the scanner pipeline even under `set +e`, so the exit 0 is not reached on a failure)

### Step 2: Shell script warnings and stray script issues (G23)

Decision: fix (2026-12-26).
Recorded decisions to watch: the script result envelope decision (`scripts/DECISIONS.md`) names `scripts/ci/run.sh`, `playwright/run.sh` and `run-all-tests` as scripts without `set -e`, the last on purpose; the CI metrics step (`scripts/ci/DECISIONS.md`) for X6; closed task 195 brought other scripts to strict mode.
Related open task: none.

| ID | Severity | Where | What to do |
|---|---|---|---|
| 2.1 | not rated | - (tracked `*.sh` files) | 68 unused (SC2034) and 15 unassigned-looking (SC2154) variables, probably set across sourced files. Not confirmed: run ShellCheck, then fix the real ones. |
| 2.2 | not rated | `integration-tests/run.sh:87`, `docs/architecture/scripts/model/script-headers.sh:103`, `scripts/utils/ensure-sonar-token.sh:51`, `:68`, `scripts/build-and-test/build.sh:122` | A failing `cd` goes on, an exit status is masked, unquoted substitutions, `ls` piped to `grep`. Fix each. |
| 2.21 | low | `scripts/ci/dagu/ci.yaml:261` | ShellCheck skips `integration-tests/`, `docs/api-collections/`, `docs/architecture/architecture-doc.sh`, `.claude/nav/scripts/` and `.claude/agents/`. Not done, owner decision 2026-12-26: checked by hand when needed. |
| 2.22 | low | `scripts/utils/wait-for-app.test.sh`, `scripts/utils/clock-jump.test.sh`, `scripts/activity-monitor/run.test.sh` | Tests of scripts that nothing calls. Not done, owner decision 2026-12-26: run by hand. |
| 2.23 | low | `scripts/k8s/run.sh:272-274` | The network probe says "blocked" for any connect failure. Not done, owner decision 2026-12-26: a correct fix needs the running cluster and gives little. |
| 2.25 | low | `docs/architecture/scripts/screenshot-architecture-map.sh:38` | The container has no project label, so cleanup keeps it. Add the label. |
| 15.24 | not rated | `playwright/run.sh`, `scripts/ci/run.sh`, `integration-tests/run.sh`, `scripts/run-all-tests/run.sh` | Long scripts do not stop on an error. Not done, owner decision 2026-12-26: no known wrong result. |
| X6 | low | `scripts/ci/dagu/pipeline-metrics.py:29` | The time format has no fractional seconds; `durationSeconds` is `null` in the current report. Read what Dagu returns in a run, then parse it. |
| 20.203 | low | `scripts/activity-monitor/run.test.sh:347-367` | The history test unsets the real `ci.sh` step list instead of restoring it, so test 18 cannot fail. Restore it and mark the earlier steps done. |
| 20.215 | low | `scripts/activity-monitor/run.sh:282` | Points to a "Stall detection" section of the README that does not exist. Write it or drop the pointer. |
| 20.411 | low | `.claude/nav/scripts/check-flows-completeness.sh:27` | A name is matched as a substring of the whole section, so a missing row (`ci`, `sonar`, `sync-docs` and others) goes unseen. Match the command's own cell. |
| 20.415 | low | `backlog/research/tools/scripts/add-note.sh:34` | `awk -v` processes backslash escapes, so a Windows path or `\t`, `\n` in a note is written altered. Pass the text through the environment. |
| 20.417 | low | `.claude/agents/sonar/ensure-token-and-launch.sh:42` | A stdio MCP server wrapper prints progress to stdout (`ensure-sonar-token.sh:54`, `:74`), which the protocol forbids. Send it to stderr. |
| 20.419 | low | `integration-tests/run.sh:179`, `scripts/build-and-test/build.sh:196`, `:274` | "Failing tests" looks for `FAILED` or `ERROR`, but Surefire writes `<<< FAILURE!`, so assertion failures are missing. Match both Surefire markers. |
| 20.420 | low | `docs/architecture/architecture-doc.sh:36-41` | `--help` or a mistyped flag is ignored and a full regeneration rewrites the committed model and map. Reject unknown arguments. |

### Step 3: Faster local checks (G24)

Decision: fix (2026-12-26).
Recorded decisions to watch: CI already imports the coverage of its own unit and integration runs (`scripts/ci/DECISIONS.md`); no closed task covers 4.2.
Related open task: none.

| ID | Severity | Where | What to do |
|---|---|---|---|
| 4.1 | not rated | - | A standalone Sonar run took 23m48s, 21m43s of it rebuilding and re-running tests. Reuse a finished run's coverage through `SONAR_JACOCO_FROM`, as CI does; the reports must be newer than the code. |
| 4.2 | not rated | - | Integration tests take 10m25s with 46 context starts; 10 classes use `@DirtiesContext`. Share Spring contexts and drop it where not needed; try one class first, the gain is unknown. |

### Step 4: Tests that pass while the product is broken (G3)

Decision: fix (2026-12-26).
Recorded decisions to watch: un-awaited calls are linted with the Playwright plugin, its option for page and locator calls is off (`playwright/DECISIONS.md`); closed tasks 195 and 279 (279 refactored no test code).
Related open task: [improvement-283](improvement-283-e2e-and-scenario-page-findings-collector.md).

Paths in this table are under `playwright/`.

| ID | Severity | Where | What to do |
|---|---|---|---|
| 2.8 | high | `e2e/11-api-flow-runner.spec.js:67` | A broken runner page skips the tests. Make it fail them. |
| 2.9 | high | `e2e/08-accessibility.spec.js:46` | The tab content is scanned without waiting, so an empty view passes. Wait for the content first. |
| 2.10 | high | `e2e/_flows/advertisement.flow.js:556` | The media count is read once and never asserted above zero. Assert the expected count with retry. |
| 2.11 | high | `e2e/_flows/filter.flow.js:446` | The sort check only asks the first row to differ. Assert the order. |
| 2.12 | high | `e2e/_helpers.js:100`, `e2e/06-seed-filter-sort-pagination.spec.js:434` | "A success message is shown" only closes messages and passes with none. Assert the message. |
| 2.16 | medium | `e2e/12-actuator.spec.js:31` | Any non-JSON health answer skips the administrator test. Skip only for the expected reason, else fail. |
| 2.17 | medium | `e2e/_flows/filter.flow.js:314` | Unrecognised pagination text counts as zero. Fail on it. |
| 2.18 | medium | `e2e/_flows/filter.flow.js:470` | A count read once with no retry, and a UTC date that fails around midnight. Retry; make the date safe at midnight. |
| 2.19 | medium | `e2e/_flows/entity-activity.flow.js:57` | "Close the history" passes when it never opened. Assert it is open first. |
| 2.24 | low | `shot.js:24` | A dialog that never opens is swallowed. Report it. |
| P20 | low | `e2e/10-rest-api-flow.spec.js:174`, `:367`, `:415` | Restores check only 200; advertisement and settings are re-read by Java scenarios. Add the missing read-back of the provider-profile restore there. |
| P22 | low | `e2e/_flows/audit.flow.js:57-86` | Signup defaults are compared with whatever the fields show, so empty values pass (other tests assert the value). Require the expected values here. |
| P23 | low | `e2e/04-provider-profile-flow.spec.js:650-652`, `:708`, `:1452` | Counters accept any number and step 1452 checks none; counting is covered server-side. Assert a non-zero counter on screen after a reveal. |
| P26 | low | `e2e/10-rest-api-flow.spec.js:375`, `:386` | Media delete is covered by a Java scenario. REST timeline content is asserted only with a mocked service: assert it in a scenario. |
| P27 | low | `e2e/05-marketplace-advertisement-flow.spec.js:793-798` | "Truncated card" checks only visibility, so a missing three-line clamp passes. Assert the clamp. |
| P28 | low | `e2e/01-marketplace-empty-flow.spec.js:41-42`, `:55-56` | The hidden Edit and Delete checks are empty when no card exists, and the spec creates none. Have a card first. |
| 15.23 | not rated | `e2e/04-provider-profile-flow.spec.js:961`, `:984`, `:994`, `:1011`, `:1020`; `e2e/06-seed-filter-sort-pagination.spec.js:609`, `:653`, `:661`; `e2e/_flows/filter.flow.js:496`, `:503`; `e2e/05-marketplace-advertisement-flow.spec.js:688`, `:699`; `e2e/11-api-flow-runner.spec.js:280`; `e2e/03-marketplace-promotion-flow.spec.js:785` | 14 checks read the page once; each follows a wait, but the read does not retry. Use retrying assertions (2.18 is the same class). |
| 15.54 | not rated | `eslint.config.js:39` | Lint passes an un-awaited click. Turn on `includePageLocatorMethods` for `missing-playwright-await` and fix what it reports. |
| 20.101 | low | `e2e/01-marketplace-empty-flow.spec.js:59` | The Ukrainian tab label in the check differs from `main.tab.referenceData` (`messages_uk.properties:300`), so it cannot fail. Correct the label. |
| 20.102 | low | `e2e/03-marketplace-promotion-flow.spec.js:952`, `:1040` | `toContainText` with an array accepts a subset the previous result already holds, so an unapplied filter passes. Assert the exact list. |
| 20.103 | low | `e2e/03-marketplace-promotion-flow.spec.js:345-346` | "The newest entry shows the original name" is true before the restore is saved. Assert the entry of the restore. |
| 20.104 | low | `e2e/11-api-flow-runner.spec.js:449` | The text checked for is also in the request block of the card. Look in the response block only. |
| 20.105 | low | `e2e/05-marketplace-advertisement-flow.spec.js:916` | A list is looked up by its English name on a Ukrainian page, so count 0 always holds. Use the page's name or delete the line. |
| 20.106 | low | `e2e/06-seed-filter-sort-pagination.spec.js:561` | The wait also matches an error notification, so a first failed save goes unseen. Wait for the success one. |
| 20.107 | low | `e2e/06-seed-filter-sort-pagination.spec.js:512` | Creation and change already make 2 entries, so a restore that records nothing passes. Require one more than before. |
| 20.108 | low | `e2e/07-marketplace-delete-flow.spec.js:320` (also `:305`, `:325`, `:332`) | Delete is clicked after only checking that some row exists, so another account can be deleted. Guard with `waitForFilteredUser`. |
| 20.109 | low | `e2e/04-provider-profile-flow.spec.js:1444-1448`, `e2e/_helpers.js:257` | The order check skips what matches nothing, so an overlay with no city chip and date line passes. Require them. |
| 20.110 | low | `e2e/04-provider-profile-flow.spec.js:875-878` | Same cause on the catalog card: category chips, city chip and date line are asserted nowhere else. Require them. |
| 20.211 | low | `e2e/_flows/advertisement-filter.flow.js:63`, `:80` | Apply and clear wait for what was already visible, so a dead Clear passes. Assert the changed and the restored count. |

### Step 5: Tests that pass because of how they are built (G43)

Decision: fix (2026-12-26).
Recorded decisions to watch: the advisory lock decision (`marketplace-app/DECISIONS.md`) asks for a race test that holds one transaction open, which T4 does not; one shared database container (`integration-tests/DECISIONS.md`) is the cause of V20 and V41; closed task 252 wrote the absent-starter tests.
Related open task: none.

`level…` paths are under `integration-tests/src/test/java/org/ost/integrationtests/`; `…ApiControllerTest` files are in `marketplace-rest-api/src/test/java/org/ost/restapi/api/`; `AdvertisementAuditEnrichServiceTest` is in `marketplace-orchestrator/src/test/java/org/ost/orchestrator/services/`.

| ID | Severity | Where | What to do |
|---|---|---|---|
| V20 | low | `level1/advertisement/AdvertisementStarterIndependenceTest.java:23-26` | The shared database already holds user tables, so a new join or foreign key to them can pass. Check against a database without other starters' tables. |
| V40 | low | `level1/core/InMemoryCounterTest.java:19` | Window expiry is never tested (this counter is only the fallback). Test it with a controlled clock. **Not done** (owner, 2026-12-28): the window end is Caffeine's work, and the counter the product uses already tests its expiry. |
| V41 | medium | `level1/providerprofile/ProviderProfileStarterIndependenceTest.java:23-26` | A provider-to-user schema dependency can pass for the same reason as V20. Same remedy. |
| T1 | low | `level2/restapi/OptionalStarterRestAbsenceTest.java:167-168` | The write sweep sends `{}` without `If-Match`, so most writes are refused before reaching a missing port. Send requests that get that far. |
| T2 | not rated | `level2/restapi/OptionalStarterRestAbsenceTest.java:212-225` | A failed registration is swallowed and 401/403 count as healthy. Fail on both whenever the auth starter is present. |
| T4 | low | `level1/feedback/FeedbackServiceTest.java:785`, `level2/restapi/RestAssistantLimitTest.java:185-200` | Race tests pass when the calls run one after another. Hold one transaction open with `OverlappingTransactions.run`. |
| V75 | low | `level1/advertisement/AdvertisementTitleSearchIndexTest.java:53` | The test explains its own SQL, not the repository's title clause (`AdvertisementRepository.java:57`). Explain the repository's expression. **Not done** (owner, 2026-12-28): only search speed is at stake, and the present test proves the index serves this kind of search. |
| V79 | low | `level1/auth/CimdRegisteredClientRepositoryTest.java:291` | The stub answers at once, so missing single-flight fetching is caught only by chance. Hold the answer until all reads wait. |
| V95 | low | `level3/restapi/AdvertisementMatrixScenarioTest.java:591` | A 415 without `Accept-Patch` passes: the header is asserted only when present. Assert it always. |
| V98 | low | `level2/orchestrator/OptionalStarterAbsenceTest.java:96`, `AdvertisementReadService.java:36` | An always-false `AdvertisementReadService.isAvailable()` passes every test (the advertisement refresh offer disappears). Assert the present case. |
| V105 | low | `level3/restapi/ProviderProfileMatrixScenarioTest.java:688` | Same as V95 for provider profiles. |
| V125 | low | `AdvertisementAuditEnrichServiceTest.java:279-284` | The "hook absent" case never simulates absence; the handling is in `AttachmentMediaService.java:104-108`, also untested. Add the absent case there. |
| V131 | low | `AdvertisementApiControllerTest.java:82-88`, `:156` | No list item is asserted to carry categories, city, author or media. Assert them. |
| V132 | low | `ProviderProfileApiControllerTest.java:145-153` | No list item is asserted to carry categories, city or author. Assert them. |
| V133 | low | `AdvertisementMediaApiControllerTest.java:90` | Only a lost file size stays unseen (a swapped name and type is caught elsewhere). Assert the size. |

### Step 6: AI rules that contradict each other or are stale (G13)

Decision: fix (2026-12-26).
Recorded decisions to watch: none
Related open task: [improvement-248](improvement-248-ai-instructions-tighten-and-doc-sync-remaining.md).

| ID | Severity | Where | What to do |
|---|---|---|---|
| 3.1 | not rated | `.claude/rules/scripts.md:33`; `.claude/commands/build-and-test.md:14`, `deploy-and-run.md:8`, `playwright.md:22`, `sonar.md:17` | Rules say run scripts in the background, commands say synchronously. State one way, in one home. |
| 3.2 | not rated | `.claude/commands/new-domain.md:79` | A new UI domain is told to use a domain Port, which the architecture test forbids. Send it through an orchestrator service. |
| 3.3 | not rated | `.claude/commands/autopilot.md:60` | Autopilot chains record-decision and sync-docs without asking; both require a yes. Say which holds. |
| 3.4 | not rated | `.claude/rules/scripts.md:241`; `.claude/commands/new-domain.md:87` | Raw Maven commands are documented and the hook blocks them. Name project scripts. |
| 3.10 | not rated | `.claude/agents/dagu/dagu-analyst.md:19` | A read-only status agent starts the runner with the script that runs the full CI. Start without a run, or report it is down. |
| 3.12 | not rated | `.claude/rules.md:261`; `.claude/agents/review/deep-review-orchestrator.md:192` | The rule forbids a task file per finding, the agent prepares one per finding. Align the agent with the rule. |
| 3.13 | not rated | `.claude/commands/autopilot.md:158`; `.claude/rules/playwright.md:32` | Database reset before Playwright: always, or not needed. Align autopilot with the Playwright rule. |
| 3.14 | not rated | `.claude/rules.md:291`; `.claude/commands/run-all-tests.md:21` | `--sandbox` is required in one place and forbidden on a developer machine in the other. Correct to what the build script does. |
| 3.15 | not rated | `.claude/commands/autopilot.md:75`, `:116` | An old approval marker path and two review lenses instead of three. Update both. |
| 3.16 | not rated | `.claude/rules/comments-and-docs.md:20`; `.claude/rules/adr.md:16` | Records "append-only" against "edited in place". Edited in place stands; fix the first. |
| 3.17 | not rated | `.claude/rules.md:95`; `.claude/skills/infra-doc-standards/SKILL.md:89` | "One line or none" has no exception for the required multi-line script headers. Add it. |
| 3.18 | not rated | `.claude/commands/new-task.md:56` | Says a path rule does not load on a Write; `.claude/nav/rules-loading.md` says it does. Correct the sentence. |
| 3.19 | not rated | `.claude/rules/platform-commons.md:129` | Port implementations are said to live with the interface; they live in the starters. Correct it, keep the embed markers. |
| 3.24 | not rated | `.claude/rules/scripts.md:86`; `.claude/nav/flows.md:23`; `.claude/commands/autopilot.md:144` | Deploy, test loop and Sonar stage are described differently. Describe each as the script does. |
| 3.25 | not rated | `.claude/rules/backlog-tasks.md:21`; `.claude/rules.md:223` | When a task is closed and where a plan is first written cannot both be followed literally. Reword. |
| 3.26 | not rated | `.claude/commands/autopilot.md:79`; `.claude/commands/run-all-tests.md:17` | They cite `CLAUDE.md` files that do not exist (autopilot also further down). Cite the rules files. |
| 3.27 | not rated | `.claude/commands/new-domain.md:8` | Names `UserFormOverlayModeHandler`, which does not exist. Name an existing class or none. |
| 3.28 | not rated | `.claude/commands/ci.md:8`; `.claude/nav/flows.md:24` | The default CI run is listed with fewer stages than it has. List all or point to the script header. |
| 3.29 | not rated | `.claude/skills/infra-doc-standards/SKILL.md:111` | The sample header says the deploy builds an image; by default it does not. Fix the sample. |
| 3.32 | not rated | `.claude/nav/rules-loading.md:64-69` | The accepted unintended `scripts/**` matches miss `backlog/research/tools/scripts` and `docs/api-collections/scripts`. Add them. |

Rejected, not to be done: 3.11 (one rule is about answering a pending approval question, the other forbids substituting another action; neither waives approval)

### Step 7: AI context load and duplication (G15)

Decision: fix; 3.21 stays the owner's rule (2026-12-26).
Recorded decisions to watch: 3.21 is the owner's deliberate rule.
Related open task: [improvement-248](improvement-248-ai-instructions-tighten-and-doc-sync-remaining.md), [improvement-273](improvement-273-ai-workflow-ideas-acceptance-by-plan-criteria-measurement-json-handoff-progress-check.md).

| ID | Severity | Where | What to do |
|---|---|---|---|
| 3.7 | not rated | `.claude/settings.json:39` | About 55 KB must be read before any `*.sh` path under a `scripts/` folder, nested ones included. Narrow the gate. |
| 3.8 | not rated | `CLAUDE.md`, `.claude/rules.md` | About 40 KB loads in every session and most subagents. Load parts on demand (see 4.3). |
| 3.9 | not rated | `.claude/rules.md:107` | Small Haiku subagents pay for the same context. Define agents that do not load it. |
| 3.20 | not rated | `.claude/rules/marketplace-orchestrator.md:15-248` | About 30 KB beyond what the classes document; drift not checked. Move what is worth keeping into Javadoc, then slim. |
| 3.30 | not rated | four review agents; the contact and feedback rules files; three starter rules files; the doc-standards skills | Text repeated between files (15 blocks reported, 5 found on re-check). Keep one home and point to it. |

Rejected, not to be done: 3.21 (the re-read rule is the owner's deliberate choice and stays)

The report's proposals on the same subject, part of this step and not counted as findings: 4.3 (shorten the
always-loaded instructions), 4.4 (shorten the two largest path-loaded rules files, `scripts.md` and
`marketplace-orchestrator.md`), 4.5 (bulk reading on `haiku`, re-check on `sonnet`, judgment only on `opus`).

### Step 8: AI hooks and approval gate (G14)

Decision: fix (2026-12-26).
Recorded decisions to watch: none
Related open task: [improvement-215](improvement-215-approval-gate-requires-template.md).
Also seen 2026-12-29: the commit and script hooks match words in the command text, so a read-only search that
mentions them is blocked.

| ID | Severity | Where | What to do |
|---|---|---|---|
| 3.5 | not rated | `.claude/settings.json:77`, `:86` | The Liquibase reminders print to stderr and exit 0, so they never reach the model. Return them as added context, as the hook at `:35` does. |
| 3.6 | not rated | `.claude/settings.json:20` | A refusal or question starting with "sure" or "ok" counts as approval, and file writes through Bash skip the gate. Tighten the match and close the Bash gap (also in 215). |
| 3.22 | not rated | `.claude/commands/` | Manual-only commands are so only by prose. Set `disable-model-invocation: true` on them, as `reduce-code.md` has. |
| 3.23 | not rated | `.claude/rules/adr.md:34`, `.claude/rules.md` "NEVER commit" | Index regeneration, `git add` and the glob check rely on memory. Do them by hook. |

Found by the review of the step 7 plan, to decide in this step: the hook of `.claude/settings.json` that names
`playwright/run.sh` asks for approval on any mention of a project script (search, read, `git add`), not only on a run.

### Step 9: The rule on test coverage after a bug fix

`.claude/rules.md`, section "Test Coverage After Bug Fixes", requires Playwright tests for all affected
flows after every bug fix. Owner's decision (2026-12-26): a thing is checked at the lowest level that can see it, a
browser test only for what only the browser shows. Rewrite the rule to say that. The "Definition of Done" full browser
run for UI-visible changes is a run of existing tests, a different rule, and is not part of this change.

### Step 10: A limit of about 100 lines for new shell scripts

Owner's choice: new shell scripts stay at about 100 lines; existing ones are not touched (30 of 80 tracked `*.sh` files
are longer today). Write the rule in one home. `.claude/rules/scripts.md` loads for any folder named `scripts`, but not
for a script such as `integration-tests/run.sh` or `playwright/run.sh`; the other candidate is
`.claude/skills/infra-doc-standards/SKILL.md`. A mechanical check was not asked for.

### Step 11: The `*.test.mjs` files join CI

Six files in `docs/api-collections/scripts/`: `mcp-client.test.mjs`, `pm-shim.test.mjs`, `roles.test.mjs`,
`runner-429.test.mjs`, `runner-when.test.mjs`, `templates.test.mjs`. No script or CI step runs them; only the folder's
`README.md` says how to run one by hand: `bash docs/api-collections/scripts/run-node.sh <file>`. It needs Docker only,
no running API, and exits 1 on a failed case.

Add the run to `scripts/ci/dagu/ci.yaml`, inside an existing stage or as its own. A new stage also needs a param and a
flag in `scripts/ci/run.sh`, the `depends` list of `pipeline_metrics`, a step label in `scripts/activity-monitor/run.sh`
and `scripts/ci/README.md` where it names the stages.

### Closing group 2 plan: tests (approved 2027-01-01)

Findings D6, H5, H8, H9, H10, C7. Only test code changes; what the tests check stays the same. Agent: `haiku-worker`,
effort low, with the edits below.

1. H5. `integration-tests/src/main/java/org/ost/integrationtests/support/AbstractRestApiScenarioTest.java` gets
   `protected String postProviderProfile(RegisteredUser owner, String body)` (POST, expect 201, response body) and
   `protected long createProviderProfile(RegisteredUser owner, String body)` (its id). In `level3/restapi`, the private
   copies use them: Feedback, FeedbackMatrix, Moderation, ModerationMatrix, ContactScenario, PublicEndpoints,
   ProviderProfileAuthorization keep their one-argument method as one line; ContactMatrix and ProviderProfileMatrix
   drop `createProfile(owner, body)`; ProviderProfilePagination and AuditTimelineMatrix call `postProviderProfile`.
   `level2/restapi/RestAssistantLimitTest` stays: it sends a delegated pass through its own `perform`.
2. H8. `playwright/e2e/_flows/seed.flow.js` gets `writeViaApi(request, apiKey, method, path, { data, headers })`: GET
   the version, send the write with it, throw with method, path, status and body on failure, return the response. Used
   by specs 04 (three places), 06 (three), 07 (two) and `_fixtures.js`. Spec 10 stays: it tests that protocol itself.
3. H9. The same file gets `createAdvertisementViaApi(request, apiKey, fields)`: `adKind` `OFFER` unless given, returns
   the response body. Used by `seedAdvertisementsViaApi` and specs 01, 03 (two), 04, 05, 06, 07 (two), 08.
4. H10. `playwright/e2e/_helpers.js` gets `isoDayFromNow(offset)`; used by `_flows/filter.flow.js`, spec 03 (three)
   and spec 01.
5. D6. `playwright/e2e/_flows/advertisement.flow.js`: the card check, the check after a restore and its comment use
   `CREATED_MEDIA_COUNT`; the large-view slide number 3 is a position and stays.
6. C7. `marketplace-orchestrator/.../AttachmentMediaServiceTest.java`: the class comment reads as one sentence with
   commas.

The headers of the edited helper files follow. **Proof:** `bash scripts/build-and-test.sh --unit --integration` with
the same test counts as before, ESLint (`bash playwright/run.sh --lint`), `bash scripts/deploy-and-run.sh` and
`bash scripts/playwright.sh e2e --full --ux` green. **Bookkeeping:** tree, operational notes, `git add`; no commit.

**Corrections after the plan review (7 findings, all accepted; they overrule the text above; approved 2027-01-01)**
- H5: also `PromotedProviderProfileScenarioTest` (about line 197) calls `createProviderProfile(owner, body)`.
- H5: both base methods `throws Exception`; the request is `post("/api/provider-profiles")` with
  `Authorization: bearer(owner)`, `APPLICATION_JSON`, `status().isCreated()`. In ContactMatrix and
  ProviderProfileMatrix every `createProfile(` call becomes `createProviderProfile(`. Unused imports are removed.
- H8: the signature is `writeViaApi(request, apiKey, method, path, { data, headers } = {})`; the version is read with
  `getViaApi(request, apiKey, path)`; the write is `request.fetch(path, { method, headers: { Authorization,
  'If-Match', ...headers }, data })`. Reads that are anonymous today will carry the owner's key.
- H8: every exact status check stays on the returned response (204 in specs 04 and 07, 200 in spec 04); only the
  `ok()` checks go.
- D6: lines 480, 865 and 898 and the comment at 860 use the constant; the slide position and `rowsBeforeRestore = 3`
  stay.
- C7, the comment: `/** Tests that AttachmentMediaService passes stripped video addresses to AttachmentPort, answers
  no snapshot media when the attachment audit port is absent, and fails a write lookup as unavailable without the
  attachment port. */`
- In every edited spec and flow file the `require` line and the header list follow; names no longer used are dropped.

**Done 2027-01-01, staged:** unit 1541 and integration 1730 green (same counts), ESLint 0 errors, app redeployed,
Playwright `e2e --full --ux` 93 passed, 6 skipped (spec 11: dev tools are off on the local stack; the CI run covers
it). Agent: `haiku-worker`, effort low, 130709 tokens, 94 tool uses, 229 s.

### Closing reviews (2027-01-01)

`/deep-review task improvement-285`: 320 of 320 files, 38 confirmed, 5 rejected. Numbers below: 1 to 20 are "D1" to
"D20" in the fix plan, H1 to H18 are the ones the review leaves to a human.

New:
1. Hooks work out the run program three ways; `nice mvn ...` and `cd scripts && ./ci.sh` get past them -- .claude/settings.json:43
2. ci/run.sh writes its own usage errors (exit 1, "retryable") instead of `usage_error` -- scripts/ci/run.sh:293
3. reset.sh writes its own usage errors; a quote in an argument breaks the error JSON -- scripts/deploy-and-run/reset.sh:69
4. run-flows.mjs `--help` states the old exit codes -- docs/api-collections/scripts/run-flows.mjs:70
5. generate-adr-index.sh keeps a second, different pointer-file test -- .claude/nav/scripts/generate-adr-index.sh:140
6. `CREATED_MEDIA_COUNT` exists but 3 is still hard-coded in three places -- playwright/e2e/_flows/advertisement.flow.js:54
7. sync-docs still protects "the three files" that its table no longer lists -- .claude/commands/sync-docs.md:101
8. autopilot.md says one verifier per candidate; the decision says one per file group -- .claude/commands/autopilot.md:118
9. The closing procedure of improvement-285 is written three ways that disagree -- backlog/tasks/improvement-285-scripts-tests-and-ai-rules-can-be-trusted.md:138
10. improvement-291 still plans link resolution that is already built -- backlog/tasks/improvement-291-architecture-map-opens-every-readme-formatted.md:16
11. The run.sh staleness mechanism is restated in two rules files and a decision record -- .claude/rules/integration-tests.md:152
12. Soft `findFeedbackById` / `findCommentById` have no production caller -- marketplace-orchestrator/src/main/java/org/ost/orchestrator/services/FeedbackAccessService.java:85
13. Two Agent-call records merged into one line -- backlog/tasks/improvement-285-scripts-tests-and-ai-rules-can-be-trusted.md:4956
14. Status notes inside `## Approach` -- backlog/tasks/improvement-215-approval-gate-requires-template.md:29
15. ci.yaml header omits two `--check` generators -- scripts/ci/dagu/ci.yaml:12
16. CI README restates the run.sh header -- scripts/ci/README.md:58
17. build-and-test README restates a header rule -- scripts/build-and-test/README.md:54
18. Architecture scripts README restates a header and hand-lists callers -- docs/architecture/scripts/README.md:27
19. `written_by` returns a base that is always None -- .claude/hooks/bash-write-guard.py:600
20. `is_pointer_file` has no per-function header -- docs/architecture/scripts/generated-files.sh:20

Overlaps:
- Contact rules say an advertisement reveal is stored but not counted, ADR-002 says counted per advertisement -- tracked in backlog/tasks/improvement-285-scripts-tests-and-ai-rules-can-be-trusted.md (about line 2474, "the owner's question")
- The same setup block repeated in OptionalStarterRestAbsenceTest -- tracked in backlog/tasks/improvement-290-less-code-order-in-tests-and-documents.md, item 14.2-K15

Doc/code mismatches: none

Needs human review (all medium confidence):

H1. marketplace-app/DECISIONS.md:1453, 1484, 1451; marketplace-orchestrator/src/main/java/org/ost/orchestrator/services/ProviderProfileSaveService.java:60; .../TaxonAssignmentWriteService.java:26
Claim: ADR-019 is newly stamped `Verified: 2026-12-31`, but its main text still says taxon assignments change only inside an advertisement save/delete, by `AdvertisementSaveService`/`AdvertisementService` via `TaxonPort.replaceAssignments()`.
Failure: `AdvertisementService` does not call it. Writes go through `TaxonAssignmentWriteService`, also used by `ProviderProfileSaveService` and `AdvertisementRestoreService`. A reader trusts the stamp and concludes no other write path needs audit coverage. The entry also keeps a dated `Status` line, which adr.md says to rewrite when the entry is touched.

H2. scripts/utils/ensure-sonar-token.sh:19, 66, 88; scripts/sonar/run.sh:172
Claim: the file header says exit 1 means only that token generation failed, but it is now also returned when the compose images cannot be listed or pulled.
Failure: sonar/run.sh reports every non-zero status other than 2 as a non-retryable permission error, "Failed to generate a new SonarQube token via admin/admin credentials", so a failed image pull looks like a credentials problem.

H3. docs/architecture/scripts/model/tooling-dirs.sh:22, 15; docs/architecture/scripts/generate-architecture-model.sh:202; docs/architecture/scripts/DECISIONS.md:216
Claim: each tree root is written twice (`SCRIPT_TREE_ROOT_CATEGORY` key and `SCRIPT_TREE_ROOTS`), although the rewritten ADR-033 says a root is named only in the former.
Failure: the generator loops `SCRIPT_TREE_ROOTS`, so a root added only where the record says gets no card and no error. My note: the second list may exist to fix the walk order (bash associative arrays keep no key order); then the record should say so.

H4. docs/architecture/scripts/model/README.md:19, 18, 14; model/tooling-dirs.sh:35; model/domains.sh:107; model/code-signals.sh:9
Claim: model README bullets restate behaviour the fragments document, and "Every folder under a tree root is a node" is false.
Failure: excluded folders, hidden folders and subfolders of `SCRIPT_TREE_LEAF_DIRS` are skipped, so a reader expects vendor, logs or skill folders on the map.

H5. integration-tests/src/test/java/org/ost/integrationtests/level3/restapi/AuditTimelineMatrixScenarioTest.java:102; ProviderProfileMatrixScenarioTest.java:909; ContactMatrixScenarioTest.java:243; FeedbackMatrixScenarioTest.java:803; ModerationMatrixScenarioTest.java:284; PublicEndpointsScenarioTest.java:76; level2/restapi/RestAssistantLimitTest.java:225
Claim: the new audit timeline test writes the "POST a provider profile, expect 201, take the id" sequence inline, one more copy of a private helper, instead of a shared one in `AbstractRestApiScenarioTest`.
Failure: a change to the create contract is repeated in each class. improvement-133 entry 31 tracks other copied helpers of these classes, not this one.

H6. docs/architecture/scripts/model/code-checks.sh:62, 83, 105; model/arch-embeds.sh:14; .claude/nav/scripts/generate-adr-index.sh:34
Claim: the excluded-folder set (target, node_modules, .git, .claude/worktrees) is written out in several `find`/`grep` expressions with no shared definition.
Failure: a missed copy makes one metric or index silently include generated or copied files. The grep form already differs (`--exclude-dir=worktrees` skips any folder of that name).

H7. scripts/utils/source-fingerprint.sh:23; scripts/build-and-test/build.sh:117, 162
Claim: the root pom.xml module list is parsed by three copies of one grep/sed pipeline.
Failure: build.sh restricts parsing to the `<modules>` block and `source_paths` does not, so the hashed and tarred sources can disagree with the published and tested set. One `reactor_modules` function would serve all three.

H8. playwright/e2e/06-seed-filter-sort-pagination.spec.js:173, 288, 627; 07-marketplace-delete-flow.spec.js:74; _fixtures.js:48; 04-provider-profile-flow.spec.js:227
Claim: spec 06 adds two more copies of the versioned write (GET ETag, write with Bearer and If-Match, check ok) instead of a helper in _flows/seed.flow.js.
Failure: a protocol change must reach every copy; the new ones report no status or body on failure.

H9. playwright/e2e/01-marketplace-empty-flow.spec.js:36; 05-marketplace-advertisement-flow.spec.js:84; 03-marketplace-promotion-flow.spec.js:664, 756
Claim: the new `seedAdvertisement` repeats `createAdViaApi` of spec 05, also written inline twice in spec 03, instead of one seeder in _flows/seed.flow.js.
Failure: a new required field must be added in each copy; a missed one fails only in that spec.

H10. playwright/e2e/_flows/filter.flow.js:479; playwright/e2e/03-marketplace-promotion-flow.spec.js:857, 866, 875
Claim: the new local `dayFromNow` is a fourth copy of the "ISO date N days from now" lambda.
Failure: a change to how test dates are built (local versus UTC around midnight) must be made four times.

H11. docs/architecture/scripts/screenshot-architecture-map.sh:222, 203, 13
Claim: screenshot names are typed in three places (driver, `SHOT_NAMES`, header `Outputs`) and this change extends all three.
Failure: a shot added to the driver but not to `SHOT_NAMES` is never copied out and the script still reports success.

H12. .claude/hooks/approval-reply.py:27, 33
Claim: every `CARRY` word is typed again in `VERBS`, and nothing enforces the subset.
Failure: a carrying verb added to `CARRY` alone is never read, so the gate silently stays closed. `VERBS = CARRY | {...}` removes this.

H13. backlog/tasks/improvement-287-photos-form-text-and-history-are-not-lost.md:74; backlog/tasks/improvement-133-deferred-oversized-review-findings.md:492; attachment-spring-boot-starter/src/main/java/org/ost/attachment/repository/AttachmentSnapshotRepository.java:99
Claim: 287 finding 8.6 records the age purge of attachment snapshots again; 133 entry 52 tracks a defect of the same purge with a different rule, with no cross-reference.
Failure: the same DELETE is designed and changed twice, and entry 52 stays open.

H14. .claude/agents/dagu/README.md:22; .claude/agents/dagu/dagu-analyst.md:17, 21, 3
Claim: the README restates the agent's runtime behaviour (runner check, MCP limitation, REST fallback).
Failure: a behaviour change must be made in body, description and README; a missed one leaves the README promising what the agent no longer does.

H15. .claude/rules/scripts.md:165; scripts/sonar/run.sh:6, 22; scripts/sonar/README.md:31
Claim: the Sonar paragraph of scripts.md is a second copy of the test-reuse rules owned by the run.sh header.
Failure: a stale copy makes an agent believe tests ran, or were skipped, when the script does otherwise.

H16. .claude/rules/integration-tests.md:25, 21; integration-tests/src/test/java/org/ost/integrationtests/level2/restapi/OptionalStarterRestAbsenceTest.java:44; .../level2/orchestrator/OptionalStarterAbsenceTest.java:59
Claim: the Level 2 bullet retells two class comments, against the file's own rule.
Failure: a coverage change must be edited twice and the two drift.

H17. .claude/hooks/README.md:9; .claude/hooks/test-hooks.py:6
Claim: the README says Claude Code is the only caller and never mentions the hand-run test-hooks.py.
Failure: someone changing a hook or a word list does not learn the check exists and skips it (infra-readme-standards: list all entry points).

H18. scripts/ci/dagu_time.py:5, 3
Claim: the header of the shared module lists the two files that import it.
Failure: infra-readme-standards puts callers in each caller's `Uses`; both already list it, so this second list goes stale. The rule sits in the nested-library section, hence medium.

Rejected by the review:
- The same two-sentence class-comment convention copied into 12 rules files -- .claude/rules/promotion-spring-boot-starter.md -- verifier: marketplace-app.md:333 sits under "Package structure", not "What it owns" as claimed (it did find the sentence at all 12 places and not in CLAUDE.md).
- Two overlapping guards against a failed search -- docs/architecture/scripts/model/helpers.sh -- verifier: the listed sites have only `|| abort_generation`, not `no_match_ok`.
- Run monitor header points to a real file and names only the --foreground branch as caller -- scripts/ci/dagu-rest-run-monitor.py:10 -- verifier: run.sh:561 is the background branch. Its note also says the header sentence is false against the code, so the rejection seems to rest on a misreading of why that line was cited.
- improvement-289 step 4 and improvement-291 node 1.4 plan the same three README fixes -- backlog/tasks/improvement-289-missing-tests-test-map-and-development-tools.md:142 -- contradiction check: 20.303 may be the link resolution that is already built (finding 10), so not open work planned twice; 20.314 and 20.321 were not disputed.
- ADR-017 and ADR-020 corrected without a `Verified` stamp -- docs/architecture/scripts/DECISIONS.md:928, 1229 -- deliberate: improvement-285 records no stamp for ADR-017 because other points are stale (listed in improvement-290 item 6.34). ADR-020 is not named in that note but has stale points in the same list.

`/code-review` (no level named), all marked minor by it:
- C1 `.claude/settings.json:39`: the raw mvn/docker block also stops commands that only mention the tools, and lets
  `bash -c 'mvn test'` through.
- C2 `scripts/ci/run.sh:299`: `--sync-artifacts` exits before the run lock and the active-run check (read: true).
- C3 `.claude/hooks/bash-write-guard.py:232`: asks on `(( ))` and `[[ ]]` after `if`, `while`, `!` or in `for`.
- C4 `.claude/hooks/bash-write-guard.py:34`: `function f {}`, awk redirects, `git diff --output`, `git worktree add` and
  `git branch -D` pass without a question.
- C5 `.claude/nav/scripts/generate-command-tables.sh`: 162 lines, over the limit for a new script (read: true).
- C6 the same script, line 107: crashes when no closed task has a "Commands used" entry (read: true).
- C7 `AttachmentMediaServiceTest.java:25`: two sentences of the class comment run together (read: true).

## Related

- [review report](../completed/tasks/improvement-284-full-project-review-and-documentation-audit.md): the full evidence
  of every finding ID is there.
- Near open tasks: [improvement-283](improvement-283-e2e-and-scenario-page-findings-collector.md),
  [improvement-248](improvement-248-ai-instructions-tighten-and-doc-sync-remaining.md),
  [improvement-273](improvement-273-ai-workflow-ideas-acceptance-by-plan-criteria-measurement-json-handoff-progress-check.md),
  [improvement-215](improvement-215-approval-gate-requires-template.md).
- Neighbour tasks of this series: 286 libraries and infrastructure, 287 photos, forms and history, 288 protection before
  launch, 289 missing tests and tools, 290 cleanup.

## Tighten goal

Run of `/tighten-ai .claude/rules.md task 285`, goal confirmed 2026-11-13 (improvement-248), run approved 2026-12-29.

`.claude/rules.md` is imported by the root `CLAUDE.md` and is loaded in every session and by every dispatched agent. It
gives Claude only what is true and mandatory for the whole project: the approval and commit rules, the git, language,
script and task-lifecycle rules, the definition of done, and the investigation discipline. Claude follows every
requirement as well as before or better, and the file takes far less context. The shortening removes repetition,
incident retellings, emphasis for strength, explanations of what Claude already knows, and facts owned by another file
(a reference by name replaces them). It never changes what an instruction requires.

Constraints: every section title that another file or a hook quotes stays word for word; the commit prohibition and the
Approval Rule keep their exact strength ("never", "only", "every"); the target is 200 lines or a report of why it cannot
be reached; a rule that a hook or script could enforce is flagged, not moved.

## Operational notes
- token_cost_review: 13465018
- token_cost_research: n/a
- token_cost_verification: 533621
- review_signal_ratio: 41 / 45
- context_loading_task_type: Bug fix, single module
- context_loading_consulted: yes
- context_loading_matched: yes
- flows_situation: fix known script defects, plan first
- flows_chosen: plain plan in the main thread, then /review-plan
- flows_matched: yes
- haiku_decomposition_used: n/a
- haiku_decomposition_dispatch_count: n/a
- haiku_decomposition_rework_needed: n/a
- adrs_referenced: ADR-002 (platform-commons), ADR-003 (platform-commons), ADR-003 (.claude), ADR-004 (scripts/sonar), ADR-007 (integration-tests), ADR-013 (scripts), ADR-014 (scripts/ci), ADR-020 (docs/architecture/scripts), ADR-001 (scripts/sonar), ADR-010 (scripts/sonar), ADR-006 (integration-tests), ADR-001 (playwright), ADR-002 (playwright), ADR-004 (playwright), ADR-005 (playwright), ADR-067 (marketplace-app), ADR-095 (marketplace-app), ADR-008 (integration-tests), ADR-006 (platform-commons), ADR-002 (.claude), ADR-006 (.claude), ADR-008 (.claude) new, ADR-009 (.claude) new, ADR-004 (.claude), ADR-013 (scripts/ci), ADR-010 (.claude) new, ADR-011 (.claude) new, ADR-038 (docs/architecture/scripts), ADR-003 (scripts/ci), ADR-010 (scripts/ci), ADR-009 (scripts/ci), ADR-035 (platform-commons), ADR-002 (contact-spring-boot-starter), ADR-001 (.claude), ADR-029 (docs/architecture/scripts), ADR-032 (docs/architecture/scripts), ADR-033 (docs/architecture/scripts), ADR-021 (docs/architecture/scripts), ADR-007 (docs/architecture/scripts), ADR-019 (docs/architecture/scripts), ADR-001 (platform-commons), ADR-007 (.claude)

### Agent calls
- plan review of closing group 1 | kind=review | subagent_type=plan-approval-reviewer | tokens=208239 | tool_uses=45 | duration_s=4545 | mode=foreground | batch=solo
- new plan table layout, step 17.3 | kind=edit | subagent_type=haiku-worker | tokens=47359 | tool_uses=7 | duration_s=198 | mode=foreground | batch=solo
- plan review of step 17.3 | kind=review | subagent_type=plan-approval-reviewer | tokens=114076 | tool_uses=9 | duration_s=n/a | mode=foreground | batch=solo
- move of the plan form, step 17.2 | kind=edit | subagent_type=haiku-worker | tokens=65679 | tool_uses=7 | duration_s=94 | mode=foreground | batch=solo
- plan review of step 17.2 | kind=review | subagent_type=plan-approval-reviewer | tokens=149966 | tool_uses=27 | duration_s=157 | mode=foreground | batch=solo
- plan review of step 1 | subagent_type=plan-approval-reviewer | tokens=210240 | tool_uses=144 | duration_s=861 | mode=foreground | batch=solo
- plan review of step 2 | subagent_type=plan-approval-reviewer | tokens=335749 | tool_uses=84 | duration_s=925 | mode=background | batch=solo
- second review of the step 2 plan | subagent_type=plan-approval-reviewer | tokens=270266 | tool_uses=45 | duration_s=535 | mode=background | batch=solo
- plan review of the step 1 record texts | subagent_type=plan-approval-reviewer | tokens=210034 | tool_uses=58 | duration_s=568 | mode=foreground | batch=solo
- third plan review of step 2 | subagent_type=plan-approval-reviewer | tokens=312580 | tool_uses=49 | duration_s=n/a | mode=background | batch=solo
- plan review of step 2.2 | subagent_type=plan-approval-reviewer | tokens=249678 | tool_uses=55 | duration_s=553 | mode=background | batch=solo
- apply the 2.2 search guard | subagent_type=general-purpose | tokens=62404 | tool_uses=4 | duration_s=52 | mode=background | batch=solo
- plan review of step 3 | subagent_type=plan-approval-reviewer | tokens=306434 | tool_uses=78 | duration_s=1255 | mode=background | batch=solo
- apply the 3.2 test bean for the measurement | subagent_type=general-purpose | tokens=60111 | tool_uses=5 | duration_s=23 | mode=foreground | batch=solo
- plan review of the 3.2 lookup change | subagent_type=plan-approval-reviewer | tokens=175852 | tool_uses=41 | duration_s=335 | mode=background | batch=solo
- plan review of the 3.4 test fix | subagent_type=plan-approval-reviewer | tokens=152010 | tool_uses=26 | duration_s=182 | mode=background | batch=solo
- apply the 3.4 field version (rejected) | subagent_type=general-purpose | tokens=69755 | tool_uses=3 | duration_s=48 | mode=foreground | batch=solo
- plan review of the 3.4 local-variable fix | subagent_type=plan-approval-reviewer | tokens=150182 | tool_uses=33 | duration_s=212 | mode=background | batch=solo
- apply the 3.4 local-variable fix | subagent_type=general-purpose | tokens=71346 | tool_uses=5 | duration_s=57 | mode=foreground | batch=solo
- apply the rules sentence and the shared hash in integration-tests/run.sh | subagent_type=general-purpose | tokens=66044 | tool_uses=6 | duration_s=52 | mode=foreground | batch=solo
- leave test reports out of the source fingerprint | subagent_type=general-purpose | tokens=62558 | tool_uses=3 | duration_s=21 | mode=foreground | batch=solo
- plan review of the step 3 record texts | subagent_type=plan-approval-reviewer | tokens=219387 | tool_uses=54 | duration_s=258 | mode=background | batch=solo
- second plan review of the step 3 record texts | subagent_type=plan-approval-reviewer | tokens=289924 | tool_uses=50 | duration_s=n/a | mode=background | batch=solo
- apply the three record texts | subagent_type=general-purpose | tokens=114523 | tool_uses=20 | duration_s=110 | mode=foreground | batch=solo
- plan review of step 4 | subagent_type=plan-approval-reviewer | tokens=324778 | tool_uses=176 | duration_s=643 | mode=background | batch=solo
- second plan review of step 4 | subagent_type=plan-approval-reviewer | tokens=356663 | tool_uses=192 | duration_s=685 | mode=background | batch=solo
- apply the step 4 test edits | subagent_type=general-purpose | tokens=121674 | tool_uses=174 | duration_s=372 | mode=background | batch=solo
- plan review of step 5 | subagent_type=plan-approval-reviewer | tokens=368952 | tool_uses=114 | duration_s=608 | mode=background | batch=solo
- second plan review of step 5 | subagent_type=plan-approval-reviewer | tokens=260665 | tool_uses=174 | duration_s=746 | mode=background | batch=solo
- third plan review of step 5 | subagent_type=plan-approval-reviewer | tokens=200156 | tool_uses=166 | duration_s=700 | mode=background | batch=solo
- apply the step 5 test edits (items 5-9) | subagent_type=general-purpose | tokens=133760 | tool_uses=23 | duration_s=79 | mode=background | batch=solo
- plan review of the follow-up 503 plan | subagent_type=plan-approval-reviewer | tokens=309973 | tool_uses=67 | duration_s=287 | mode=background | batch=solo
- plan review of step 6 | subagent_type=plan-approval-reviewer | tokens=175341 | tool_uses=141 | duration_s=n/a | mode=background | batch=solo
- apply the step 6 edits, commands and agents (one retry for two edits) | subagent_type=general-purpose | tokens=137548 | tool_uses=82 | duration_s=n/a | mode=background | batch=step6
- apply the step 6 edits, rules and root files | subagent_type=general-purpose | tokens=194632 | tool_uses=48 | duration_s=102 | mode=background | batch=step6
- plan review of the step 6 record texts | subagent_type=plan-approval-reviewer | tokens=221186 | tool_uses=53 | duration_s=295 | mode=background | batch=solo
- put the lost space back (the rules agent, resumed) | subagent_type=general-purpose | tokens=206583 | tool_uses=3 | duration_s=16 | mode=background | batch=solo
- plan review of the step 7 plan | subagent_type=plan-approval-reviewer | tokens=263066 | tool_uses=58 | duration_s=556 | mode=background | batch=solo
- plan review of the batch 7.2 plan | subagent_type=plan-approval-reviewer | tokens=355680 | tool_uses=115 | duration_s=575 | mode=background | batch=solo
- apply parts A to E of batch 7.2 | subagent_type=haiku-worker | tokens=113385 | tool_uses=37 | duration_s=180 | mode=foreground | batch=solo
- plan review of the rest of batch 7.2 | subagent_type=plan-approval-reviewer | tokens=194629 | tool_uses=66 | duration_s=519 | mode=background | batch=solo
- plan review of batch 7.3 | subagent_type=plan-approval-reviewer | tokens=273884 | tool_uses=82 | duration_s=461 | mode=background | batch=solo
- plan review of batch 14.1 | subagent_type=plan-approval-reviewer | tokens=328571 | tool_uses=112 | duration_s=541 | mode=background | batch=solo
- apply the file edits of batch 14.1 | subagent_type=haiku-worker | tokens=88148 | tool_uses=30 | duration_s=122 | mode=foreground | batch=solo
- plan review of the batch 14.1 record draft | subagent_type=plan-approval-reviewer | tokens=238111 | tool_uses=62 | duration_s=316 | mode=background | batch=solo
- apply the review fixes of batch 14.1 | subagent_type=haiku-worker | tokens=47404 | tool_uses=9 | duration_s=27 | mode=foreground | batch=solo
- the two last 7.2 replacements | subagent_type=haiku-worker | tokens=49413 | tool_uses=6 | duration_s=25 | mode=foreground | batch=solo
- apply the 7.1 text edits | subagent_type=general-purpose | tokens=141613 | tool_uses=52 | duration_s=123 | mode=background | batch=solo
- apply the gate rule and the generator fix of step 8 | subagent_type=haiku-worker | tokens=44639 | tool_uses=8 | duration_s=29 | mode=background | batch=solo
- probe: is CLAUDE.md in the context of haiku-worker (no) | subagent_type=haiku-worker | tokens=24917 | tool_uses=0 | duration_s=12 | mode=foreground | batch=probe
- probe: the same question to a general agent on haiku (yes) | subagent_type=general-purpose | tokens=42253 | tool_uses=0 | duration_s=14 | mode=foreground | batch=probe- batch 7.3 review of the new text | subagent_type=general-purpose | tokens=154483 | tool_uses=13 | duration_s=378 | mode=background | batch=solo
- batch 7.3 review, second pass | subagent_type=general-purpose | tokens=184008 | tool_uses=3 | duration_s=125 | mode=background | batch=solo
- batch 7.3 plan review on request | subagent_type=plan-approval-reviewer | tokens=234227 | tool_uses=55 | duration_s=433 | mode=background | batch=solo
- batch 8 plan review on request | subagent_type=plan-approval-reviewer | tokens=319201 | tool_uses=63 | duration_s=480 | mode=background | batch=solo
- review of the step 8 record draft | subagent_type=plan-approval-reviewer | tokens=218535 | tool_uses=51 | duration_s=411 | mode=foreground | batch=solo
- live probe: does an agent report close the gate | subagent_type=haiku-worker | tokens=23672 | tool_uses=0 | duration_s=13 | mode=background | batch=solo
- review of the step 9 plan | subagent_type=plan-approval-reviewer | tokens=138863 | tool_uses=36 | duration_s=508 | mode=background | batch=solo
- apply the step 9 rule change | subagent_type=haiku-worker | tokens=49096 | tool_uses=13 | duration_s=33 | mode=foreground | batch=solo
- review of the step 10 plan | subagent_type=plan-approval-reviewer | tokens=217566 | tool_uses=63 | duration_s=298 | mode=background | batch=solo
- apply the step 10 rule | subagent_type=haiku-worker | tokens=45592 | tool_uses=11 | duration_s=30 | mode=foreground | batch=solo
- review of the step 11 plan | subagent_type=plan-approval-reviewer | tokens=250099 | tool_uses=66 | duration_s=443 | mode=background | batch=solo
- apply the step 11 code edits | subagent_type=haiku-worker | tokens=46195 | tool_uses=5 | duration_s=70 | mode=foreground | batch=solo
- review of the step 13 plan | subagent_type=plan-approval-reviewer | tokens=257935 | tool_uses=164 | duration_s=611 | mode=background | batch=solo
- review of the step 14.2 plan | subagent_type=plan-approval-reviewer | tokens=308429 | tool_uses=70 | duration_s=1062 | mode=background | batch=solo
- review of the step 14.2 removal plan | subagent_type=plan-approval-reviewer | tokens=321468 | tool_uses=58 | duration_s=n/a | mode=background | batch=solo
- apply the node 14.2.1 edits | subagent_type=haiku-worker | tokens=112779 | tool_uses=26 | duration_s=118 | mode=background | batch=solo
- review of the step 14.2.2 batch 1 plan | subagent_type=plan-approval-reviewer | tokens=145532 | tool_uses=74 | duration_s=n/a | mode=background | batch=solo
- apply the node 14.2.2 batch 1 edits | subagent_type=haiku-worker | tokens=46573 | tool_uses=5 | duration_s=29 | mode=foreground | batch=solo
- review of the step 14.2.2 batch 2 plan | subagent_type=plan-approval-reviewer | tokens=221228 | tool_uses=50 | duration_s=532 | mode=background | batch=solo
- apply the node 14.2.2 batch 2 edits | subagent_type=haiku-worker | tokens=36050 | tool_uses=5 | duration_s=28 | mode=foreground | batch=solo
- review of the step 14.2.2 batch 3 plan | subagent_type=plan-approval-reviewer | tokens=250811 | tool_uses=68 | duration_s=320 | mode=background | batch=solo
- apply the node 14.2.2 batch 3 edits | subagent_type=haiku-worker | tokens=51484 | tool_uses=13 | duration_s=52 | mode=foreground | batch=solo
- review of the step 14.2.2 batches 4 to 7 plan | subagent_type=plan-approval-reviewer | tokens=271012 | tool_uses=97 | duration_s=498 | mode=background | batch=solo
- apply the node 14.2.2 batches 4 to 7 edits | subagent_type=haiku-worker | tokens=66389 | tool_uses=23 | duration_s=1276 | mode=foreground | batch=solo
- apply the step 13 edits | subagent_type=haiku-worker | tokens=48568 | tool_uses=13 | duration_s=30 | mode=foreground | batch=solo
- review of the step 14.2.2 batches 8 to 11 plan | subagent_type=plan-approval-reviewer | tokens=185369 | tool_uses=193 | duration_s=n/a | mode=background | batch=solo
- the same review, sent back to finish check 6 | subagent_type=plan-approval-reviewer | tokens=344520 | tool_uses=107 | duration_s=409 | mode=background | batch=solo
- apply the node 14.2.2 batches 8 to 11 edits | subagent_type=haiku-worker | tokens=71314 | tool_uses=22 | duration_s=91 | mode=foreground | batch=solo
- review of the step 14.2.3 plan | subagent_type=plan-approval-reviewer | tokens=239210 | tool_uses=51 | duration_s=551 | mode=background | batch=solo
- apply the node 14.2.3 edits | subagent_type=haiku-worker | tokens=78446 | tool_uses=18 | duration_s=103 | mode=foreground | batch=solo
- independent check of the node 14.2.3 READMEs | subagent_type=haiku-worker | tokens=88930 | tool_uses=12 | duration_s=n/a | mode=foreground | batch=solo
- review of the step 14.2.4 decisions | subagent_type=plan-approval-reviewer | tokens=225802 | tool_uses=136 | duration_s=62 | mode=background | batch=solo
- apply the node 14.2.4 edits | subagent_type=haiku-worker | tokens=125764 | tool_uses=49 | duration_s=112 | mode=background | batch=solo
- review of the batch 14.3 + 14.8 plan | subagent_type=plan-approval-reviewer | tokens=289090 | tool_uses=122 | duration_s=n/a | mode=background | batch=solo
- review of the corrected batch 14.3 + 14.7 + 14.8 plan | subagent_type=plan-approval-reviewer | tokens=307807 | tool_uses=122 | duration_s=461 | mode=background | batch=solo
- review of the final batch 14.3 + 14.7 + 14.8 plan | subagent_type=plan-approval-reviewer | tokens=283330 | tool_uses=150 | duration_s=672 | mode=background | batch=solo
- apply the batch 14.3 + 14.7 + 14.8 plain edits | subagent_type=haiku-worker | tokens=107947 | tool_uses=31 | duration_s=77 | mode=background | batch=solo
- review of the batch 14.9.1 plan | subagent_type=plan-approval-reviewer | tokens=214644 | tool_uses=83 | duration_s=386 | mode=background | batch=solo
- apply the batch 14.9.1 edits | subagent_type=haiku-worker | tokens=47526 | tool_uses=14 | duration_s=56 | mode=foreground | batch=solo
- check the batch 14.9.1 READMEs for lost facts | subagent_type=haiku-worker | tokens=94084 | tool_uses=10 | duration_s=123 | mode=background | batch=solo
- review of the batch 14.9.2 plan | subagent_type=plan-approval-reviewer | tokens=201187 | tool_uses=156 | duration_s=1347 | mode=background | batch=solo
- apply the batch 14.9.2 edits | subagent_type=haiku-worker | tokens=82172 | tool_uses=50 | duration_s=127 | mode=background | batch=solo
- apply the batch 14.9.2 corrections | subagent_type=haiku-worker | tokens=159931 | tool_uses=75 | duration_s=369 | mode=background | batch=solo
- check the batch 14.9.2 READMEs | subagent_type=general-purpose | tokens=350607 | tool_uses=151 | duration_s=1174 | mode=background | batch=solo
- review of the batch 14.4 plan | subagent_type=plan-approval-reviewer | tokens=260761 | tool_uses=182 | duration_s=751 | mode=background | batch=solo
- review of the final 14.4 and 14.9.2 plan | subagent_type=plan-approval-reviewer | tokens=248815 | tool_uses=171 | duration_s=13519 | mode=background | batch=solo
- apply the batch 14.4 edits | subagent_type=haiku-worker | tokens=182997 | tool_uses=50 | duration_s=n/a | mode=background | batch=solo
- node 14.5 plan review, first variant (only closing writes Applied) | subagent_type=plan-approval-reviewer | tokens=193722 | tool_uses=48 | duration_s=1485 | mode=background | batch=solo
- node 14.5 plan review, final variant (the new mark) | subagent_type=plan-approval-reviewer | tokens=242849 | tool_uses=87 | duration_s=418 | mode=background | batch=solo
- node 14.5 edits (rules, command, index script, adrs_referenced marks) | subagent_type=haiku-worker | tokens=67669 | tool_uses=16 | duration_s=63 | mode=foreground | batch=solo
- node 14.5 task file state | subagent_type=haiku-worker | tokens=50501 | tool_uses=22 | duration_s=52 | mode=foreground | batch=solo
- plan review of batch 14.6 | subagent_type=plan-approval-reviewer | tokens=336953 | tool_uses=147 | duration_s=600 | mode=background | batch=solo
- apply batch 14.6, stopped at step 1 (the helper run was denied) | kind=edit | subagent_type=haiku-worker | tokens=35846 | tool_uses=4 | duration_s=10617 | mode=foreground | batch=solo
- apply batch 14.6 by ordinary edits (the same agent, resumed) | kind=edit | subagent_type=haiku-worker | tokens=195645 | tool_uses=164 | duration_s=1143 | mode=background | batch=solo
- fix four wording slips of batch 14.6 | kind=edit | subagent_type=haiku-worker | tokens=33699 | tool_uses=9 | duration_s=110 | mode=background | batch=solo
- plan review of node 15 | kind=review | subagent_type=plan-approval-reviewer | tokens=252255 | tool_uses=72 | duration_s=388 | mode=background | batch=solo
- apply the node 15 rules changes | kind=edit | subagent_type=haiku-worker | tokens=48813 | tool_uses=15 | duration_s=65 | mode=background | batch=solo
- add the missing /autopilot paragraph of node 15 | kind=edit | subagent_type=haiku-worker | tokens=50711 | tool_uses=2 | duration_s=18 | mode=background | batch=solo
- add the item 8 sentence to rules.md | kind=edit | subagent_type=haiku-worker | tokens=39643 | tool_uses=2 | duration_s=22 | mode=foreground | batch=solo
- /code-review of the whole task | kind=review | subagent_type=code-review | tokens=191315 | tool_uses=163 | duration_s=2003 | mode=background | batch=closing-reviews
- /deep-review of the whole task | kind=review | subagent_type=deep-review-orchestrator | tokens=244082 | tool_uses=115 | duration_s=2141 | mode=background | batch=closing-reviews
- lens c01 solid | kind=review | subagent_type=solid-reviewer | tokens=31420 | tool_uses=39 | duration_s=140 | mode=foreground | batch=c01
- lens c01 dry | kind=review | subagent_type=dry-kiss-yagni-reviewer | tokens=309856 | tool_uses=39 | duration_s=180 | mode=foreground | batch=c01
- lens c01 precedent | kind=review | subagent_type=precedent-reviewer | tokens=77346 | tool_uses=75 | duration_s=258 | mode=foreground | batch=c01
- lens c02 solid | kind=review | subagent_type=solid-reviewer | tokens=239315 | tool_uses=14 | duration_s=41 | mode=foreground | batch=c02
- lens c02 dry | kind=review | subagent_type=dry-kiss-yagni-reviewer | tokens=265030 | tool_uses=22 | duration_s=115 | mode=foreground | batch=c02
- lens c02 precedent | kind=review | subagent_type=precedent-reviewer | tokens=302321 | tool_uses=41 | duration_s=200 | mode=foreground | batch=c02
- lens c03 solid | kind=review | subagent_type=solid-reviewer | tokens=225209 | tool_uses=12 | duration_s=35 | mode=foreground | batch=c03
- lens c03 dry | kind=review | subagent_type=dry-kiss-yagni-reviewer | tokens=264133 | tool_uses=28 | duration_s=168 | mode=foreground | batch=c03
- lens c03 precedent | kind=review | subagent_type=precedent-reviewer | tokens=262433 | tool_uses=51 | duration_s=165 | mode=foreground | batch=c03
- lens c04 solid | kind=review | subagent_type=solid-reviewer | tokens=72682 | tool_uses=22 | duration_s=59 | mode=foreground | batch=c04
- lens c04 dry | kind=review | subagent_type=dry-kiss-yagni-reviewer | tokens=93512 | tool_uses=29 | duration_s=101 | mode=foreground | batch=c04
- lens c04 precedent | kind=review | subagent_type=precedent-reviewer | tokens=124297 | tool_uses=42 | duration_s=125 | mode=foreground | batch=c04
- lens c05 solid | kind=review | subagent_type=solid-reviewer | tokens=38467 | tool_uses=8 | duration_s=31 | mode=foreground | batch=c05
- lens c05 dry | kind=review | subagent_type=dry-kiss-yagni-reviewer | tokens=60322 | tool_uses=18 | duration_s=58 | mode=foreground | batch=c05
- lens c05 precedent | kind=review | subagent_type=precedent-reviewer | tokens=140635 | tool_uses=33 | duration_s=114 | mode=foreground | batch=c05
- lens c06 solid | kind=review | subagent_type=solid-reviewer | tokens=57047 | tool_uses=13 | duration_s=30 | mode=foreground | batch=c06
- lens c06 dry | kind=review | subagent_type=dry-kiss-yagni-reviewer | tokens=90552 | tool_uses=28 | duration_s=97 | mode=foreground | batch=c06
- lens c06 precedent | kind=review | subagent_type=precedent-reviewer | tokens=141158 | tool_uses=40 | duration_s=161 | mode=foreground | batch=c06
- lens c07 solid | kind=review | subagent_type=solid-reviewer | tokens=75570 | tool_uses=12 | duration_s=29 | mode=foreground | batch=c07
- lens c07 dry | kind=review | subagent_type=dry-kiss-yagni-reviewer | tokens=103613 | tool_uses=22 | duration_s=85 | mode=foreground | batch=c07
- lens c07 precedent | kind=review | subagent_type=precedent-reviewer | tokens=153128 | tool_uses=44 | duration_s=115 | mode=foreground | batch=c07
- lens c08 solid | kind=review | subagent_type=solid-reviewer | tokens=143999 | tool_uses=13 | duration_s=51 | mode=foreground | batch=c08
- lens c08 dry | kind=review | subagent_type=dry-kiss-yagni-reviewer | tokens=145763 | tool_uses=17 | duration_s=116 | mode=foreground | batch=c08
- lens c08 precedent | kind=review | subagent_type=precedent-reviewer | tokens=215952 | tool_uses=40 | duration_s=190 | mode=foreground | batch=c08
- lens c09 solid | kind=review | subagent_type=solid-reviewer | tokens=126402 | tool_uses=25 | duration_s=67 | mode=foreground | batch=c09
- lens c09 dry | kind=review | subagent_type=dry-kiss-yagni-reviewer | tokens=160424 | tool_uses=45 | duration_s=139 | mode=foreground | batch=c09
- lens c09 precedent | kind=review | subagent_type=precedent-reviewer | tokens=173259 | tool_uses=44 | duration_s=169 | mode=foreground | batch=c09
- lens c10 solid | kind=review | subagent_type=solid-reviewer | tokens=48938 | tool_uses=10 | duration_s=25 | mode=foreground | batch=c10
- lens c10 dry | kind=review | subagent_type=dry-kiss-yagni-reviewer | tokens=80680 | tool_uses=32 | duration_s=98 | mode=foreground | batch=c10
- lens c10 precedent | kind=review | subagent_type=precedent-reviewer | tokens=114772 | tool_uses=45 | duration_s=162 | mode=foreground | batch=c10
- lens c11 solid | kind=review | subagent_type=solid-reviewer | tokens=114146 | tool_uses=24 | duration_s=67 | mode=foreground | batch=c11
- lens c11 dry | kind=review | subagent_type=dry-kiss-yagni-reviewer | tokens=121587 | tool_uses=36 | duration_s=121 | mode=foreground | batch=c11
- lens c11 precedent | kind=review | subagent_type=precedent-reviewer | tokens=210416 | tool_uses=55 | duration_s=259 | mode=foreground | batch=c11
- lens c12 solid | kind=review | subagent_type=solid-reviewer | tokens=72819 | tool_uses=9 | duration_s=28 | mode=foreground | batch=c12
- lens c12 dry | kind=review | subagent_type=dry-kiss-yagni-reviewer | tokens=118397 | tool_uses=29 | duration_s=146 | mode=foreground | batch=c12
- lens c12 precedent | kind=review | subagent_type=precedent-reviewer | tokens=203107 | tool_uses=90 | duration_s=287 | mode=foreground | batch=c12
- lens c13 solid | kind=review | subagent_type=solid-reviewer | tokens=71848 | tool_uses=13 | duration_s=66 | mode=foreground | batch=c13
- lens c13 dry | kind=review | subagent_type=dry-kiss-yagni-reviewer | tokens=83206 | tool_uses=27 | duration_s=100 | mode=foreground | batch=c13
- lens c13 precedent | kind=review | subagent_type=precedent-reviewer | tokens=125207 | tool_uses=40 | duration_s=127 | mode=foreground | batch=c13
- lens c14 solid | kind=review | subagent_type=solid-reviewer | tokens=50258 | tool_uses=12 | duration_s=31 | mode=foreground | batch=c14
- lens c14 dry | kind=review | subagent_type=dry-kiss-yagni-reviewer | tokens=52809 | tool_uses=12 | duration_s=45 | mode=foreground | batch=c14
- lens c14 precedent | kind=review | subagent_type=precedent-reviewer | tokens=115324 | tool_uses=44 | duration_s=128 | mode=foreground | batch=c14
- lens c15 solid | kind=review | subagent_type=solid-reviewer | tokens=76125 | tool_uses=13 | duration_s=33 | mode=foreground | batch=c15
- lens c15 dry | kind=review | subagent_type=dry-kiss-yagni-reviewer | tokens=77512 | tool_uses=13 | duration_s=40 | mode=foreground | batch=c15
- lens c15 precedent | kind=review | subagent_type=precedent-reviewer | tokens=157444 | tool_uses=49 | duration_s=138 | mode=foreground | batch=c15
- lens c16 solid | kind=review | subagent_type=solid-reviewer | tokens=48988 | tool_uses=8 | duration_s=29 | mode=foreground | batch=c16
- lens c16 dry | kind=review | subagent_type=dry-kiss-yagni-reviewer | tokens=58786 | tool_uses=11 | duration_s=54 | mode=foreground | batch=c16
- lens c16 precedent | kind=review | subagent_type=precedent-reviewer | tokens=84234 | tool_uses=31 | duration_s=83 | mode=foreground | batch=c16
- lens c17 solid | kind=review | subagent_type=solid-reviewer | tokens=121076 | tool_uses=32 | duration_s=79 | mode=foreground | batch=c17
- lens c17 dry | kind=review | subagent_type=dry-kiss-yagni-reviewer | tokens=94262 | tool_uses=18 | duration_s=64 | mode=foreground | batch=c17
- lens c17 precedent | kind=review | subagent_type=precedent-reviewer | tokens=146187 | tool_uses=32 | duration_s=111 | mode=foreground | batch=c17
- lens c18 solid | kind=review | subagent_type=solid-reviewer | tokens=139703 | tool_uses=14 | duration_s=51 | mode=foreground | batch=c18
- lens c18 dry | kind=review | subagent_type=dry-kiss-yagni-reviewer | tokens=180902 | tool_uses=25 | duration_s=119 | mode=foreground | batch=c18
- lens c18 precedent | kind=review | subagent_type=precedent-reviewer | tokens=201420 | tool_uses=35 | duration_s=138 | mode=foreground | batch=c18
- lens c19 solid | kind=review | subagent_type=solid-reviewer | tokens=120151 | tool_uses=10 | duration_s=37 | mode=foreground | batch=c19
- lens c19 dry | kind=review | subagent_type=dry-kiss-yagni-reviewer | tokens=146796 | tool_uses=17 | duration_s=91 | mode=foreground | batch=c19
- lens c19 precedent | kind=review | subagent_type=precedent-reviewer | tokens=169634 | tool_uses=29 | duration_s=113 | mode=foreground | batch=c19
- lens c20 solid | kind=review | subagent_type=solid-reviewer | tokens=200166 | tool_uses=14 | duration_s=45 | mode=foreground | batch=c20
- lens c20 dry | kind=review | subagent_type=dry-kiss-yagni-reviewer | tokens=213599 | tool_uses=23 | duration_s=unknown | mode=foreground | batch=c20
- lens c20 precedent | kind=review | subagent_type=precedent-reviewer | tokens=252995 | tool_uses=45 | duration_s=unknown | mode=foreground | batch=c20
- lens c21 solid | kind=review | subagent_type=solid-reviewer | tokens=66684 | tool_uses=12 | duration_s=38 | mode=foreground | batch=c21
- lens c21 dry | kind=review | subagent_type=dry-kiss-yagni-reviewer | tokens=85333 | tool_uses=26 | duration_s=75 | mode=foreground | batch=c21
- lens c21 precedent | kind=review | subagent_type=precedent-reviewer | tokens=129516 | tool_uses=32 | duration_s=95 | mode=foreground | batch=c21
- lens c22 solid | kind=review | subagent_type=solid-reviewer | tokens=47382 | tool_uses=14 | duration_s=36 | mode=foreground | batch=c22
- lens c22 dry | kind=review | subagent_type=dry-kiss-yagni-reviewer | tokens=60843 | tool_uses=18 | duration_s=57 | mode=foreground | batch=c22
- lens c22 precedent | kind=review | subagent_type=precedent-reviewer | tokens=115607 | tool_uses=40 | duration_s=104 | mode=foreground | batch=c22
- lens c23 solid | kind=review | subagent_type=solid-reviewer | tokens=84746 | tool_uses=12 | duration_s=34 | mode=foreground | batch=c23
- lens c23 dry | kind=review | subagent_type=dry-kiss-yagni-reviewer | tokens=90129 | tool_uses=14 | duration_s=50 | mode=foreground | batch=c23
- lens c23 precedent | kind=review | subagent_type=precedent-reviewer | tokens=112851 | tool_uses=26 | duration_s=57 | mode=foreground | batch=c23
- lens c24 solid | kind=review | subagent_type=solid-reviewer | tokens=93592 | tool_uses=9 | duration_s=31 | mode=foreground | batch=c24
- lens c24 dry | kind=review | subagent_type=dry-kiss-yagni-reviewer | tokens=105500 | tool_uses=14 | duration_s=55 | mode=foreground | batch=c24
- lens c24 precedent | kind=review | subagent_type=precedent-reviewer | tokens=145164 | tool_uses=28 | duration_s=87 | mode=foreground | batch=c24
- lens c25 solid | kind=review | subagent_type=solid-reviewer | tokens=83687 | tool_uses=10 | duration_s=34 | mode=foreground | batch=c25
- lens c25 dry | kind=review | subagent_type=dry-kiss-yagni-reviewer | tokens=109168 | tool_uses=17 | duration_s=59 | mode=foreground | batch=c25
- lens c25 precedent | kind=review | subagent_type=precedent-reviewer | tokens=212023 | tool_uses=27 | duration_s=107 | mode=foreground | batch=c25
- lens c26 solid | kind=review | subagent_type=solid-reviewer | tokens=73184 | tool_uses=9 | duration_s=41 | mode=foreground | batch=c26
- lens c26 dry | kind=review | subagent_type=dry-kiss-yagni-reviewer | tokens=91898 | tool_uses=20 | duration_s=62 | mode=foreground | batch=c26
- lens c26 precedent | kind=review | subagent_type=precedent-reviewer | tokens=145605 | tool_uses=28 | duration_s=106 | mode=foreground | batch=c26
- lens c27 solid | kind=review | subagent_type=solid-reviewer | tokens=124642 | tool_uses=23 | duration_s=88 | mode=foreground | batch=c27
- lens c27 dry | kind=review | subagent_type=dry-kiss-yagni-reviewer | tokens=132525 | tool_uses=31 | duration_s=132 | mode=foreground | batch=c27
- lens c27 precedent | kind=review | subagent_type=precedent-reviewer | tokens=206560 | tool_uses=28 | duration_s=114 | mode=foreground | batch=c27
- lens c28 solid | kind=review | subagent_type=solid-reviewer | tokens=72658 | tool_uses=7 | duration_s=27 | mode=foreground | batch=c28
- lens c28 dry | kind=review | subagent_type=dry-kiss-yagni-reviewer | tokens=133291 | tool_uses=22 | duration_s=98 | mode=foreground | batch=c28
- lens c28 precedent | kind=review | subagent_type=precedent-reviewer | tokens=206697 | tool_uses=27 | duration_s=165 | mode=foreground | batch=c28
- lens c29 solid | kind=review | subagent_type=solid-reviewer | tokens=150667 | tool_uses=15 | duration_s=46 | mode=foreground | batch=c29
- lens c29 dry | kind=review | subagent_type=dry-kiss-yagni-reviewer | tokens=193528 | tool_uses=44 | duration_s=145 | mode=foreground | batch=c29
- lens c29 precedent | kind=review | subagent_type=precedent-reviewer | tokens=240765 | tool_uses=51 | duration_s=195 | mode=foreground | batch=c29
- lens c30 solid | kind=review | subagent_type=solid-reviewer | tokens=162267 | tool_uses=6 | duration_s=30 | mode=foreground | batch=c30
- lens c30 dry | kind=review | subagent_type=dry-kiss-yagni-reviewer | tokens=183511 | tool_uses=12 | duration_s=60 | mode=foreground | batch=c30
- lens c30 precedent | kind=review | subagent_type=precedent-reviewer | tokens=197627 | tool_uses=24 | duration_s=95 | mode=foreground | batch=c30
- lens c31 solid | kind=review | subagent_type=solid-reviewer | tokens=82849 | tool_uses=6 | duration_s=25 | mode=foreground | batch=c31
- lens c31 dry | kind=review | subagent_type=dry-kiss-yagni-reviewer | tokens=116624 | tool_uses=16 | duration_s=67 | mode=foreground | batch=c31
- lens c31 precedent | kind=review | subagent_type=precedent-reviewer | tokens=122846 | tool_uses=17 | duration_s=88 | mode=foreground | batch=c31
- lens c32 solid | kind=review | subagent_type=solid-reviewer | tokens=112060 | tool_uses=13 | duration_s=51 | mode=foreground | batch=c32
- lens c32 dry | kind=review | subagent_type=dry-kiss-yagni-reviewer | tokens=133386 | tool_uses=23 | duration_s=91 | mode=foreground | batch=c32
- lens c32 precedent | kind=review | subagent_type=precedent-reviewer | tokens=148094 | tool_uses=19 | duration_s=95 | mode=foreground | batch=c32
- lens c33 solid | kind=review | subagent_type=solid-reviewer | tokens=87542 | tool_uses=9 | duration_s=29 | mode=foreground | batch=c33
- lens c33 dry | kind=review | subagent_type=dry-kiss-yagni-reviewer | tokens=90632 | tool_uses=12 | duration_s=47 | mode=foreground | batch=c33
- lens c33 precedent | kind=review | subagent_type=precedent-reviewer | tokens=142057 | tool_uses=26 | duration_s=79 | mode=foreground | batch=c33
- lens c34 solid | kind=review | subagent_type=solid-reviewer | tokens=136431 | tool_uses=19 | duration_s=54 | mode=foreground | batch=c34
- lens c34 dry | kind=review | subagent_type=dry-kiss-yagni-reviewer | tokens=164792 | tool_uses=33 | duration_s=117 | mode=foreground | batch=c34
- lens c34 precedent | kind=review | subagent_type=precedent-reviewer | tokens=196672 | tool_uses=37 | duration_s=132 | mode=foreground | batch=c34
- lens c35 solid | kind=review | subagent_type=solid-reviewer | tokens=unknown | tool_uses=unknown | duration_s=unknown | mode=foreground | batch=c35
- lens c35 dry | kind=review | subagent_type=dry-kiss-yagni-reviewer | tokens=192783 | tool_uses=33 | duration_s=104 | mode=foreground | batch=c35-rerun
- lens c35 precedent | kind=review | subagent_type=precedent-reviewer | tokens=233885 | tool_uses=31 | duration_s=214 | mode=foreground | batch=c35-rerun
- lens c36 solid | kind=review | subagent_type=solid-reviewer | tokens=76463 | tool_uses=11 | duration_s=29 | mode=foreground | batch=c36
- lens c36 dry | kind=review | subagent_type=dry-kiss-yagni-reviewer | tokens=97846 | tool_uses=35 | duration_s=77 | mode=foreground | batch=c36
- lens c36 precedent | kind=review | subagent_type=precedent-reviewer | tokens=152111 | tool_uses=53 | duration_s=104 | mode=foreground | batch=c36
- lens c37 solid | kind=review | subagent_type=solid-reviewer | tokens=68896 | tool_uses=7 | duration_s=23 | mode=foreground | batch=c37
- lens c37 dry | kind=review | subagent_type=dry-kiss-yagni-reviewer | tokens=80942 | tool_uses=16 | duration_s=43 | mode=foreground | batch=c37
- lens c37 precedent | kind=review | subagent_type=precedent-reviewer | tokens=124350 | tool_uses=25 | duration_s=64 | mode=foreground | batch=c37
- lens c35 dry (unfinished, interrupted) | kind=review | subagent_type=dry-kiss-yagni-reviewer | tokens=unknown | tool_uses=unknown | duration_s=unknown | mode=foreground | batch=c35
- lens c35 precedent (unfinished, interrupted) | kind=review | subagent_type=precedent-reviewer | tokens=unknown | tool_uses=unknown | duration_s=unknown | mode=foreground | batch=c35
- verify G01 | kind=verification | subagent_type=haiku-worker | tokens=210341 | tool_uses=10 | duration_s=38 | mode=foreground | batch=v01
- verify G02 | kind=verification | subagent_type=haiku-worker | tokens=39678 | tool_uses=2 | duration_s=23 | mode=foreground | batch=v01
- verify G03 | kind=verification | subagent_type=haiku-worker | tokens=74385 | tool_uses=4 | duration_s=26 | mode=foreground | batch=v01
- verify G04 | kind=verification | subagent_type=haiku-worker | tokens=46887 | tool_uses=2 | duration_s=21 | mode=foreground | batch=v02
- verify G05 | kind=verification | subagent_type=haiku-worker | tokens=71413 | tool_uses=3 | duration_s=27 | mode=foreground | batch=v02
- verify G06 | kind=verification | subagent_type=haiku-worker | tokens=35821 | tool_uses=2 | duration_s=23 | mode=foreground | batch=v02
- verify G07 | kind=verification | subagent_type=haiku-worker | tokens=62799 | tool_uses=5 | duration_s=29 | mode=foreground | batch=v03
- verify G08 | kind=verification | subagent_type=haiku-worker | tokens=33981 | tool_uses=2 | duration_s=26 | mode=foreground | batch=v03
- verify G09 | kind=verification | subagent_type=haiku-worker | tokens=52764 | tool_uses=3 | duration_s=31 | mode=foreground | batch=v03
- verify G10 | kind=verification | subagent_type=haiku-worker | tokens=34309 | tool_uses=1 | duration_s=24 | mode=foreground | batch=v04
- verify G11 | kind=verification | subagent_type=haiku-worker | tokens=44649 | tool_uses=1 | duration_s=20 | mode=foreground | batch=v04
- verify G12 | kind=verification | subagent_type=haiku-worker | tokens=40675 | tool_uses=2 | duration_s=20 | mode=foreground | batch=v04
- verify G13 | kind=verification | subagent_type=haiku-worker | tokens=43729 | tool_uses=3 | duration_s=25 | mode=foreground | batch=v05
- verify G14 | kind=verification | subagent_type=haiku-worker | tokens=163903 | tool_uses=8 | duration_s=39 | mode=foreground | batch=v05
- verify G15 | kind=verification | subagent_type=haiku-worker | tokens=84607 | tool_uses=7 | duration_s=29 | mode=foreground | batch=v05
- verify G16 | kind=verification | subagent_type=haiku-worker | tokens=43917 | tool_uses=13 | duration_s=30 | mode=foreground | batch=v06
- verify G17 | kind=verification | subagent_type=haiku-worker | tokens=40278 | tool_uses=3 | duration_s=26 | mode=foreground | batch=v06
- verify G18 | kind=verification | subagent_type=haiku-worker | tokens=48367 | tool_uses=1 | duration_s=25 | mode=foreground | batch=v06
- verify G19 | kind=verification | subagent_type=haiku-worker | tokens=102554 | tool_uses=7 | duration_s=29 | mode=foreground | batch=v07
- verify G20 | kind=verification | subagent_type=haiku-worker | tokens=57648 | tool_uses=3 | duration_s=28 | mode=foreground | batch=v07
- verify G21 | kind=verification | subagent_type=haiku-worker | tokens=50101 | tool_uses=2 | duration_s=32 | mode=foreground | batch=v07
- verify G22 | kind=verification | subagent_type=haiku-worker | tokens=42481 | tool_uses=1 | duration_s=21 | mode=foreground | batch=v08
- verify G23 | kind=verification | subagent_type=haiku-worker | tokens=45352 | tool_uses=3 | duration_s=26 | mode=foreground | batch=v08
- verify G24 | kind=verification | subagent_type=haiku-worker | tokens=60162 | tool_uses=5 | duration_s=27 | mode=foreground | batch=v08
- verify G25 | kind=verification | subagent_type=haiku-worker | tokens=57756 | tool_uses=4 | duration_s=28 | mode=foreground | batch=v09
- verify G26 | kind=verification | subagent_type=haiku-worker | tokens=52311 | tool_uses=4 | duration_s=27 | mode=foreground | batch=v09
- verify G27 | kind=verification | subagent_type=haiku-worker | tokens=44669 | tool_uses=1 | duration_s=24 | mode=foreground | batch=v09
- verify G28 | kind=verification | subagent_type=haiku-worker | tokens=42299 | tool_uses=2 | duration_s=23 | mode=foreground | batch=v10
- verify G29 | kind=verification | subagent_type=haiku-worker | tokens=58559 | tool_uses=6 | duration_s=35 | mode=foreground | batch=v10
- verify G30 | kind=verification | subagent_type=haiku-worker | tokens=46687 | tool_uses=4 | duration_s=22 | mode=foreground | batch=v10
- verify G31 | kind=verification | subagent_type=haiku-worker | tokens=40644 | tool_uses=4 | duration_s=4027 | mode=foreground | batch=v11
- verify G32 | kind=verification | subagent_type=haiku-worker | tokens=47587 | tool_uses=7 | duration_s=4032 | mode=foreground | batch=v11
- verify G33 | kind=verification | subagent_type=haiku-worker | tokens=39975 | tool_uses=5 | duration_s=4031 | mode=foreground | batch=v11
- verify G34 | kind=verification | subagent_type=haiku-worker | tokens=75883 | tool_uses=4 | duration_s=28 | mode=foreground | batch=v12
- verify G35 | kind=verification | subagent_type=haiku-worker | tokens=50851 | tool_uses=2 | duration_s=21 | mode=foreground | batch=v12
- verify G36 | kind=verification | subagent_type=haiku-worker | tokens=55112 | tool_uses=3 | duration_s=25 | mode=foreground | batch=v12
- verify G37 | kind=verification | subagent_type=haiku-worker | tokens=42216 | tool_uses=2 | duration_s=21 | mode=foreground | batch=v13
- verify G38 | kind=verification | subagent_type=haiku-worker | tokens=56950 | tool_uses=3 | duration_s=28 | mode=foreground | batch=v13
- verify G39 | kind=verification | subagent_type=haiku-worker | tokens=42266 | tool_uses=2 | duration_s=21 | mode=foreground | batch=v13
- verify G40 | kind=verification | subagent_type=haiku-worker | tokens=45396 | tool_uses=1 | duration_s=21 | mode=foreground | batch=v14
- verify G41 | kind=verification | subagent_type=haiku-worker | tokens=66941 | tool_uses=3 | duration_s=31 | mode=foreground | batch=v14
- verify G42 | kind=verification | subagent_type=haiku-worker | tokens=38421 | tool_uses=2 | duration_s=23 | mode=foreground | batch=v14
- verify G43 | kind=verification | subagent_type=haiku-worker | tokens=43019 | tool_uses=3 | duration_s=21 | mode=foreground | batch=solo
- step-5 cross-check | kind=verification | subagent_type=general-purpose | tokens=68496 | tool_uses=1 | duration_s=44 | mode=foreground | batch=solo

### Script/command runs
- docs/architecture/scripts/generate-architecture-model.sh, step 8 | duration_s=n/a | mode=background | result=pass
- scripts/build-and-test.sh, the changed tests of step 5 | duration_s=271 | mode=background | result=fail (one product fault, 404 instead of 503)
- scripts/build-and-test.sh, the affected tests after that fix | duration_s=n/a | mode=background | result=pass
- scripts/build-and-test.sh, two runs against temporary breaks | duration_s=n/a | mode=background | result=fail (expected, each break caught)
- scripts/build-and-test.sh, the three new 503 cases before the product fix | duration_s=n/a | mode=background | result=fail (expected, 404)
- scripts/build-and-test.sh --unit --integration --sandbox (node 12 proof) | duration_s=471 | mode=background | result=pass (3271 tests)
- scripts/build-and-test.sh --unit --integration --sandbox (step 5 proof) | duration_s=450 | mode=background | result=pass (3263 tests)
- scripts/build-and-test.sh --unit --integration --sandbox | duration_s=649 | mode=background | result=pass (3268 tests)
- scripts/sonar.sh (coverage of the run above) | duration_s=159 | mode=background | result=pass (gate passed, 0 issues)
- integration-tests/run.sh --sandbox smoke (first, unchanged, after a query-lib change) | duration_s=876/148/788 | mode=background | result=pass
- integration-tests/run.sh --sandbox NoSuchRepositoryTest | duration_s=815 | mode=background | result=fail (expected)
- integration-tests/run.sh --sandbox smoke (after the fingerprint change) | duration_s=860 | mode=background | result=pass
- docs/architecture/architecture-doc.sh --no-screenshot (at the close of step 1) | duration_s=307 | mode=background | result=pass
- docs/architecture/scripts/check-architecture-model-freshness.sh | duration_s=319 | mode=background | result=pass (up to date)
- scripts/build-and-test.sh --no-unit --integration-test NoSuchTest --skip-vaadin | duration_s=85 | mode=background | result=fail (expected)
- scripts/build-and-test.sh --unit-test query-lib --no-integration --skip-vaadin | duration_s=66 | mode=background | result=pass (45 tests)
- scripts/build-and-test.sh --no-unit --integration-test smoke --skip-vaadin | duration_s=117 | mode=background | result=pass
- scripts/ci.sh --unit --no-lint --no-archunit-metrics --no-manifests --no-docs, with two calls during it | duration_s=297 | mode=background | result=pass (both extra calls refused)
- scripts/playwright.sh 01-marketplace-empty-flow --ux | duration_s=57 | mode=background | result=pass (4 tests)
- docs/architecture/architecture-doc.sh --no-screenshot, then the freshness check | duration_s=n/a | mode=background | result=pass
- scripts/build-and-test.sh --unit-test TmpFailingTest --integration-test TmpFailingTest --skip-vaadin | duration_s=134 | mode=background | result=fail (expected)
- integration-tests/run.sh --sandbox TmpFailingTest | duration_s=236 | mode=background | result=fail (expected)
- docs/architecture/scripts/check-architecture-model-freshness.sh (with a probe logging failed searches) | duration_s=357 | mode=background | result=pass (up to date, no failed search)
- docs/architecture/architecture-doc.sh (screenshot checks included) | duration_s=452 | mode=background | result=pass
- scripts/ci.sh --foreground --unit --no-lint --no-archunit-metrics --no-manifests --no-docs | duration_s=528 | mode=background | result=pass (ShellCheck stage green)
- scripts/build-and-test.sh --unit-test query-lib --integration-test smoke --skip-vaadin (clean reports) | duration_s=143 | mode=background | result=pass
- integration-tests/run.sh --sandbox smoke (clean reports) | duration_s=243 | mode=background | result=pass
- docs/architecture/architecture-doc.sh --no-screenshot | duration_s=371 | mode=background | result=pass
- docs/architecture/architecture-doc.sh --no-screenshot (stopped: script headers were edited meanwhile) | duration_s=n/a | mode=background | result=stopped
- docs/architecture/architecture-doc.sh --no-screenshot (final) | duration_s=359 | mode=background | result=pass
- .claude/nav/scripts/check-flows-completeness.sh, check-hardcoded-counts.sh, check-module-lists.sh | duration_s=n/a | mode=foreground | result=pass
- docs/architecture/scripts/check-architecture-model-freshness.sh (with the search guard) | duration_s=353 | mode=background | result=pass (up to date, no grep/find message)
- integration-tests/run.sh --sandbox (3.2 measurement 1, without) | duration_s=855 | mode=background | result=pass (1721 tests)
- integration-tests/run.sh --sandbox (3.2 measurement 2, with) | duration_s=666 | mode=background | result=pass (1721 tests)
- integration-tests/run.sh --sandbox (3.2 measurement 3, without; the clock jumped back) | duration_s=824 | mode=background | result=pass (1721 tests)
- integration-tests/run.sh --sandbox (3.2 measurement 4, meant with, ran the old classes) | duration_s=805 | mode=background | result=pass (1721 tests, counts as without)
- integration-tests/run.sh --sandbox (3.2 measurement 5, with, classes rebuilt) | duration_s=703 | mode=background | result=pass (1721 tests)
- scripts/build-and-test.sh --unit --integration --sandbox (step 3 proof, first try) | duration_s=446 | mode=background | result=fail (1 unit test, see "Found while working on step 3"; nothing stored for Sonar)
- scripts/build-and-test.sh --unit-test AttachmentGalleryTest --no-integration --no-install (3.4 reproduction, probe, no fix) | duration_s=57 | mode=background | result=fail (expected)
- the same run with the field fix | duration_s=n/a | mode=background | result=stopped by the owner
- the same run with the local-variable fix and the probe | duration_s=77 | mode=background | result=pass (23 tests)
- scripts/build-and-test.sh --unit --integration --sandbox (step 3 proof, second try) | duration_s=460 | mode=background | result=pass (1534 unit, 1722 integration tests; stored for Sonar)
- scripts/sonar.sh (reusing the stored full run) | duration_s=146 | mode=background | result=pass (no tests run, gate passed, 0 issues, coverage 82.1)
- scripts/build-and-test.sh --unit-test query-lib --no-integration --skip-vaadin (keeps the stored run) | duration_s=73 | mode=background | result=pass (stored run unchanged)
- scripts/build-and-test.sh --unit --no-integration --skip-vaadin (keeps the stored run) | duration_s=231 | mode=background | result=pass (stored run unchanged)
- scripts/build-and-test.sh --unit --integration --sandbox --no-install (keeps the stored run) | duration_s=378 | mode=background | result=pass (stored run unchanged)
- scripts/sonar.sh with a changed Java file, then with a changed docs/api-collections page file, each stopped at its decision | duration_s=n/a | mode=foreground | result=pass ("sources differ" both times; a first attempt stopped too early, left two runs going and proved nothing)
- SONAR_REUSE_TESTS=false scripts/sonar.sh (the scan runs its own tests) | duration_s=565 | mode=background | result=pass (tests green, full run stored, gate passed, 0 issues, coverage 82.1)
- docs/architecture/architecture-doc.sh --no-screenshot (step 3 records) | duration_s=321 | mode=background | result=pass
- scripts/build-and-test.sh --no-unit --integration-test ProviderProfileMatrixScenarioTest,AuditTimelineMatrixScenarioTest --skip-vaadin (two temporary breaks) | duration_s=n/a | mode=background | result=fail (expected, 2 of 81)
- scripts/deploy-and-run.sh --reset-only-db (no developer tools) | duration_s=182 | mode=background | result=pass
- scripts/playwright.sh, breaks round 1 (specs 01, 11) | duration_s=73 | mode=background | result=fail (expected: 3 failed, 6 skipped)
- scripts/playwright.sh, breaks round 2 (nine specs, --full) | duration_s=876 | mode=background | result=fail (expected: 20 failed, 62 passed)
- scripts/playwright.sh, breaks round 3 (specs 04, 06, --grep) | duration_s=121 | mode=background | result=fail (expected, 3 failed)
- scripts/playwright.sh, breaks round 4 (specs 04, 06, --grep) | duration_s=n/a | mode=background | result=fail (expected, 2 failed)
- scripts/playwright.sh --shot http://localhost:8081 --shot-click Filters | duration_s=13 | mode=foreground | result=pass ("no dialog opened" printed)
- scripts/deploy-and-run.sh --reset-only-db --dev-tools | duration_s=n/a | mode=background | result=pass
- scripts/playwright.sh, breaks round 5 (specs 06, 11, --grep) | duration_s=n/a | mode=background | result=fail (expected, 3 failed)
- scripts/playwright.sh, breaks round 6 (spec 11, --grep) | duration_s=n/a | mode=foreground | result=fail (expected, 1 failed)
- scripts/deploy-and-run.sh --reset-only-db --dev-tools (before the final run) | duration_s=128 | mode=background | result=pass
- scripts/playwright.sh e2e --full --ux | duration_s=692 | mode=background | result=pass (99 tests)
- scripts/build-and-test.sh --unit --integration --sandbox (step 4) | duration_s=512 | mode=background | result=pass (1534 unit, 1723 integration tests)
- docs/architecture/architecture-doc.sh --no-screenshot (step 4) | duration_s=n/a | mode=background | result=pass
- scripts/playwright.sh --lint | duration_s=17 | mode=foreground | result=pass (0 errors, 1 warning)
- scripts/build-and-test.sh --unit-test ArchitectureRulesTest --no-integration --skip-vaadin (step 6) | duration_s=n/a | mode=background | result=pass (29 tests)
- .claude/nav/scripts/check-*.sh, four (step 6) | duration_s=n/a | mode=foreground | result=pass (path matches as before)
- docs/architecture/architecture-doc.sh --no-screenshot, then the freshness check (step 6) | duration_s=n/a | mode=background | result=pass (up to date)
- .claude/nav/scripts/check-flows-completeness.sh, check-hardcoded-counts.sh, check-module-lists.sh (7.1) | duration_s=n/a | mode=foreground | result=pass
- docs/architecture/scripts/check-architecture-model-freshness.sh (7.1) | duration_s=n/a | mode=background | result=fail (stale, expected: rules, commands and navigation changed)
- docs/architecture/architecture-doc.sh --no-screenshot (7.1) | duration_s=n/a | mode=background | result=pass (12 files copied back, the map changed and is staged)
- scripts/docker-clean.sh --dry-run --all (7.1 live gate check, new session) | duration_s=n/a | mode=foreground | result=pass (blocked by the gate, as expected)
- scripts/build-and-test.sh --no-unit --no-integration --skip-vaadin (7.2, comments only) | duration_s=74 | mode=background | result=pass
- docs/architecture/architecture-doc.sh --no-screenshot (7.2) | duration_s=398 | mode=background | result=pass
- docs/architecture/architecture-doc.sh --no-screenshot (14.1) | duration_s=n/a | mode=background | result=pass (12 files copied back; the machine slept during the upload)
- claude -p, behaviour probes of rules.md, two sets of 12 runs (7.3) | duration_s=n/a | mode=background | result=pass (no behaviour difference)
- claude -p "/doctor prompt-audit .claude/rules.md", after the change (7.3) | duration_s=n/a | mode=background | result=pass (14 findings, all on text the old file had)
- .claude/nav/scripts/check-*.sh, three, and generate-command-tables.sh --check (7.3) | duration_s=n/a | mode=foreground | result=pass
- docs/architecture/scripts/generate-architecture-model.sh (step 8 live check) | duration_s=314 | mode=background | result=pass
- scripts/activity-monitor/run.test.sh (step 11) | duration_s=n/a | mode=background | result=pass
- scripts/ci.sh --foreground --api-flows-runner-tests, one test case broken on purpose (step 11) | duration_s=n/a | mode=background | result=fail (expected)
- scripts/ci.sh --foreground --api-flows-runner-tests (step 11) | duration_s=353 | mode=background | result=pass
- docs/architecture/architecture-doc.sh --no-screenshot (step 11) | duration_s=n/a | mode=background | result=pass
- docs/architecture/architecture-doc.sh (14.2.1, with screenshots) | duration_s=501 | mode=background | result=pass
- docs/architecture/architecture-doc.sh --no-screenshot (14.2.2 batch 1) | duration_s=383 | mode=background | result=pass
- docs/architecture/architecture-doc.sh --no-screenshot (14.2.2 batch 3) | duration_s=381 | mode=background | result=pass
- docs/architecture/architecture-doc.sh --no-screenshot (14.2.2 batches 4 to 7) | duration_s=n/a | mode=background | result=pass
- docs/architecture/architecture-doc.sh (14.2.3, with screenshots) | duration_s=n/a | mode=background | result=pass
- docs/architecture/architecture-doc.sh --no-screenshot (batch 14.3, one pom.xml header removed on purpose) | duration_s=n/a | mode=foreground | result=fail
- docs/architecture/architecture-doc.sh --no-screenshot (batch 14.3) | duration_s=n/a | mode=foreground | result=pass
- docs/architecture/scripts/check-architecture-model-freshness.sh (batch 14.8) | duration_s=n/a | mode=foreground | result=pass
- scripts/ci.sh --api-flows-runner-tests --no-docs --no-lint --no-manifests --no-archunit-metrics --foreground | duration_s=n/a | mode=background | result=pass
- scripts/sonar.sh --no-gate | duration_s=n/a | mode=background | result=pass
- scripts/build-and-test.sh --unit --integration (batch 14.9.1) | duration_s=558 | mode=background | result=pass
- docs/architecture/architecture-doc.sh (batch 14.9.1, with screenshots) | duration_s=544 | mode=background | result=pass
- scripts/build-and-test.sh --unit --integration (batch 14.9.2) | duration_s=521 | mode=background | result=pass
- scripts/build-and-test.sh (batch 14.9.2 corrections) | duration_s=438 | mode=background | result=pass (1541 unit, 1730 integration tests)
- docs/architecture/architecture-doc.sh (batch 14.9.2 corrections, with screenshots) | duration_s=n/a | mode=background | result=pass
- docs/architecture/architecture-doc.sh (batch 14.4, with screenshots) | duration_s=n/a | mode=background | result=pass (19 screenshots, no JS error, no folder fails to open)
- docs/architecture/architecture-doc.sh --no-screenshot (batch 14.4, after the records) | duration_s=n/a | mode=background | result=pass
- playwright/run.sh --lint (batch 14.4) | duration_s=26 | mode=foreground | result=pass (0 errors, 1 warning)

### Commands used
- /record-decision | uses=17 | failed=0 | note=n/a
- /code-review | uses=1 | failed=0 | note=whole task: 7 minor findings in about 33 minutes, three in the hooks probed by the reviewer
- /deep-review | uses=1 | failed=0 | note=whole task: 38 confirmed findings; hit the 5-hour limit and was resumed; one lens broke a search limit
- /update-config | uses=1 | failed=0 | note=its pipe-test-first order caught a broken JSON output before wiring
- /review-plan | uses=37 | failed=0 | note=step 6: two planned sentences would have made new contradictions, places repeating the changed facts were missed, and a record text left two more stale statements; step 1: an unprotected window in the CI fix and missed libraries; step 2: no git in the CI image, no way to run the warning check; records: a gap in the fingerprint and two records left out; step 2 again: the map fix missed the silent cases, the network check fix was wrong; step 2.2: consequences and proof missing from the shown plan, the failure reason stayed hidden; step 3: CI would have changed, the source check missed test inputs, one narrowed run lost the result; step 4: seeded data sorted the same by both dates, so a wrong sort column would still pass; step 9: stale places were missed and a wording left the hand-run tests out; step 10: the rule left splitting a long script out; step 11: the name covered the pages only while the tested code is shared with the command-line runner, and the stage log would not have named the failing file; 14.6: the new script failed on an unknown flag, facts would be lost, more hand lists stayed
- /tighten-ai | uses=1 | failed=0 | note=rules file 366 lines to 240; a second independent pass still found 8 places where shortening changed a requirement
- /doctor | uses=2 | failed=0 | note=prompt-audit found an inverted rule headline and an example that broke its own rule

### Review angle yield
- solid | survived=0 | total_candidates=0 | tokens=3598079
- dry-kiss-yagni | survived=26 | total_candidates=29 | tokens=4784472
- precedent | survived=20 | total_candidates=21 | tokens=6203699

### Coverage
- review | scope=closing group 1 plan (protections and scripts) | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=9 | rejected=0 | corrected=0 | level=n/a
- review | scope=plan form: checks as rows of the plan table | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=3 | rejected=0 | corrected=0 | level=n/a
- review | scope=move the Approval Rule plan form into a rules file without paths | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=9 | rejected=0 | corrected=0 | level=n/a
- review | scope=task 285 step 1 plan (script defects) | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=13 | rejected=0 | corrected=0 | level=n/a
- review | scope=task 285 step 2 plan (shell script warnings and stray script issues) | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=14 | rejected=0 | corrected=0 | level=n/a
- review | scope=task 285 step 2 plan, current text | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=4 | rejected=0 | corrected=0 | level=n/a
- review | scope=task 285 step 1.7 decision-record texts (integration-tests ADR-007, sonar ADR-004) | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=9 | rejected=0 | corrected=0 | level=n/a
- review | scope=task 285 step 2 plan (rewritten text) | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=11 | rejected=0 | corrected=0 | level=n/a
- review | scope=task 285 step 2.2 plan (one guard for the generator's searches) | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=7 | rejected=0 | corrected=0 | level=n/a
- review | scope=speeding up local checks (improvement-285 step 3, findings 4.1 and 4.2) | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=10 | rejected=0 | corrected=0 | level=n/a
- review | scope=task 285 step 3.2 change of the test password encoder lookup | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=3 | rejected=0 | corrected=0 | level=n/a
- review | scope=random failure of one unit test (weakly held Vaadin UI) | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=1 | rejected=0 | corrected=0 | level=n/a
- review | scope=random failure fix in one unit test (weakly held current UI) | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=2 | rejected=0 | corrected=0 | level=n/a
- review | scope=task 285 step 3 record texts (scripts/sonar ADR-010, integration-tests ADR-006) | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=7 | rejected=0 | corrected=0 | level=n/a
- review | scope=task 285 step 3 record texts, revised (scripts/sonar ADR-001 and ADR-010, integration-tests ADR-006) | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=6 | rejected=1 | corrected=0 | level=n/a
- review | scope=improvement-285 step 4 plan | in_scope=6 | covered=5 | not_covered=1 | not_covered_list=check 6 partly (the lint claim needs a lint run) | confirmed=9 | rejected=0 | corrected=0 | level=n/a
- review | scope=improvement-285 step 4 plan | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=4 | rejected=0 | corrected=0 | level=n/a
- review | scope=improvement-285 step 5 plan | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=7 | rejected=0 | corrected=0 | level=n/a
- review | scope=improvement-285 step 5 plan | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=7 | rejected=0 | corrected=0 | level=n/a
- review | scope=improvement-285 step 5 plan | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=6 | rejected=0 | corrected=0 | level=n/a
- review | scope=503 instead of 404 for writes without the feedback starter | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=5 | rejected=0 | corrected=0 | level=n/a
- review | scope=improvement-285 step 6 plan (contradictory and stale AI instructions) | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=17 | rejected=0 | corrected=0 | level=n/a
- review | scope=improvement-285 step 6 remaining edits (review-agent record text and test message space) | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=8 | rejected=0 | corrected=0 | level=n/a
- review | scope=improvement-285 step 7 batch 7.1 plan (AI context load and duplication) | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=13 | rejected=0 | corrected=0 | level=n/a
- review | scope=batch 7.2, orchestrator class list printed from code | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=13 | rejected=0 | corrected=0 | level=n/a
- review | scope=batch 7.2 rest, record F and two fixes | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=5 | rejected=0 | corrected=0 | level=n/a
- review | scope=plan of batch 7.3, shortening .claude/rules.md | in_scope=6 | covered=5 | not_covered=1 | not_covered_list=check 6 in part (character counts and the "11 types, 10 with a comment" count need a script run, which was not allowed) | confirmed=8 | rejected=0 | corrected=0 | level=n/a
- review | scope=batch 14.1, command tables written by a script | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=9 | rejected=0 | corrected=0 | level=n/a
- review | scope=batch 14.1, decision record text and map regeneration | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=12 | rejected=0 | corrected=0 | level=n/a
- review | scope=rules.md rewrite | in_scope=110 | covered=110 | not_covered=0 | not_covered_list=none | confirmed=41 | rejected=0 | corrected=0 | level=n/a
- review | scope=rules.md rewrite, second pass | in_scope=110 | covered=110 | not_covered=0 | not_covered_list=none | confirmed=8 | rejected=0 | corrected=0 | level=n/a
- review | scope=plan to replace .claude/rules.md with the shortened draft | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=10 | rejected=0 | corrected=0 | level=n/a
- review | scope=improvement-285 step 8 plan (AI hooks and approval gate) | in_scope=6 | covered=5 | not_covered=1 | not_covered_list=check 6 in part (735/591 reply counts: transcripts not allowed; 8 s timings: nothing may be run) | confirmed=14 | rejected=0 | corrected=0 | level=n/a
- review | scope=ADR-010 draft on the approval gate hooks | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=12 | rejected=0 | corrected=0 | level=n/a
- review | scope=rule on test level and tests after a bug fix (task 285 node 9) | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=5 | rejected=0 | corrected=0 | level=n/a
- review | scope=task 285 step 10 plan (length limit for new shell scripts) | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=4 | rejected=0 | corrected=0 | level=n/a
- review | scope=task 285 step 11 plan (the *.test.mjs files join CI) | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=7 | rejected=0 | corrected=0 | level=n/a
- review | scope=task 285 step 13 plan (class comment reader) | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=4 | rejected=0 | corrected=0 | level=n/a
- review | scope=node 14.2.1, generated class tables in the integration-tests and query-lib READMEs | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=8 | rejected=0 | corrected=0 | level=n/a
- review | scope=node 14.2.1, class lists of the integration-tests and query-lib READMEs give way to list-classes.sh | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=8 | rejected=0 | corrected=0 | level=n/a
- review | scope=node 14.2.2 batch 1, the counter rules file class list becomes a pointer to list-classes.sh | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=3 | rejected=0 | corrected=0 | level=n/a
- review | scope=node 14.2.2 batch 2, the promotion rules file's class list and table description give way to a pointer and the table name | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=3 | rejected=0 | corrected=0 | level=n/a
- review | scope=node 14.2.2 batch 3, the contact rules file's class list and table descriptions give way to a pointer, comment fixes | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=3 | rejected=0 | corrected=0 | level=n/a
- review | scope=node 14.2.2 batches 4 to 7, the provider-profile, feedback, taxon and auth rules files' class lists and table descriptions give way to a pointer and table names, with comment fixes | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=1 | rejected=0 | corrected=0 | level=n/a
- review | scope=improvement-285 node 14.2.2 last group (class lists out of rules files) | in_scope=6 | covered=5 | not_covered=1 | not_covered_list=check 6 in part (the 2696 line-count baseline needs git history and nothing may be run) | confirmed=8 | rejected=0 | corrected=0 | level=n/a
- review | scope=improvement-285 node 14.2.3, type lists of three READMEs give way to list-classes.sh | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=6 | rejected=0 | corrected=0 | level=n/a
- review | scope=remove the class-listing command, bring module READMEs to the README standard, format READMEs in the architecture map | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=8 | rejected=0 | corrected=0 | level=n/a
- review | scope=improvement-285 batch 14.3 + 14.8, hand-kept lists in scripts and tooling | in_scope=6 | covered=5 | not_covered=1 | not_covered_list=check 6 in part (the ShellCheck pass claim needs a run) | confirmed=12 | rejected=0 | corrected=0 | level=n/a
- review | scope=improvement-285 batch 14.3 + 14.7 + 14.8, hand-kept lists | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=10 | rejected=0 | corrected=0 | level=n/a
- review | scope=improvement-285 batch 14.3 + 14.7 + 14.8, no list kept by hand | in_scope=6 | covered=5 | not_covered=1 | not_covered_list=check 5 in part (scripts/sonar/run.sh and README not read: only files the plan names may be read in that folder) | confirmed=9 | rejected=0 | corrected=0 | level=n/a
- review | scope=README batch 14.9.1 for contact, counter, promotion | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=7 | rejected=0 | corrected=0 | level=n/a
- review | scope=three module READMEs (contact, counter, promotion) and their staged diff | in_scope=3 | covered=3 | not_covered=0 | not_covered_list=none | confirmed=6 | rejected=0 | corrected=0 | level=n/a
- review | scope=batch 14.9.2 READMEs of the other modules | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=13 | rejected=0 | corrected=0 | level=n/a
- review | scope=README batch 14.9.2 | in_scope=16 | covered=16 | not_covered=0 | not_covered_list=none | confirmed=42 | rejected=0 | corrected=0 | level=n/a
- review | scope=improvement-285 batch 14.4, map hand tables read from the code | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=11 | rejected=0 | corrected=0 | level=n/a
- review | scope=batch 14.4 and 14.9.2 corrections, map card layout | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=9 | rejected=0 | corrected=0 | level=n/a
- review | scope=Applied count, new record not counted twice (node 14.5) | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=5 | rejected=0 | corrected=0 | level=n/a
- review | scope=improvement-285 node 14.5, records a task creates are marked in its list, plus the exception in rules.md | in_scope=6 | covered=5 | not_covered=1 | not_covered_list=check 6 in part (the "mid-task" history of one record and the reason attributed to improvement-209 are in no file read; git history not read) | confirmed=6 | rejected=0 | corrected=0 | level=n/a
- review | scope=improvement-285 node 14.6, the last hand-kept copies | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=11 | rejected=0 | corrected=0 | level=n/a
- review | scope=node 15 plan, points of .claude/rules.md left for the owner | in_scope=10 | covered=10 | not_covered=0 | not_covered_list=none | confirmed=10 | rejected=0 | corrected=0 | level=n/a
- review | scope=task improvement-285 | in_scope=320 | covered=320 | not_covered=0 | not_covered_list=none | confirmed=38 | rejected=5 | corrected=0 | level=default

Group 2 plan review, 2027-01-01:
- plan-approval-reviewer, group 2 test plan | tokens=219013 | tool_uses=53 | duration_s=162 | mode=foreground
- Coverage: review | scope=closing group 2 plan (tests) of improvement-285 | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=7 | rejected=0 | corrected=0 | level=n/a
