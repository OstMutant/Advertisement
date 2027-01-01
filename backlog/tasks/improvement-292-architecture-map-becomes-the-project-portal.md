# improvement-292: The architecture map becomes the project portal, with the state of runs and running services

**Type:** improvement
**Module:** `docs/architecture/`, `docs/`, `scripts/`, `playwright/`, `README.md`, `INFRASTRUCTURE.md`
**Priority:** high
**When:** after [improvement-285](improvement-285-scripts-tests-and-ai-rules-can-be-trusted.md) is closed; its map generator batch changes the same page.

## Resume here

**State.** Design agreed with the owner; no document and no line of the page is changed yet. Paused until
improvement-285 is closed.

**Next.** Before anything is built: a review of this task and of the node 2 plan (`/review-plan`, the
`plan-approval-reviewer` agent), its findings worked in, then the owner's approval. Then node 2 and nodes 1.2 to 1.4.

## Current state

- `architecture-map.html` is a static file opened from disk.
- One screen, "Tooling & Pipelines", holds three folder cards, the "Services" cards and `INFRASTRUCTURE.md` whole. The
  cards are read from the "Local Services" table of that file (`services_json` in
  `docs/architecture/scripts/model/tooling-dirs.sh`).
- A card looks the same whether its service runs or not; a launch script records only when a run ended.
- CI runs on stacks of its own that are removed at the end.
- `README.md` "Testing Strategy" promises the command of every test layer in `INFRASTRUCTURE.md`; unit and integration
  tests have none there.

| After | CI (`ci.sh`) | Deploy (`deploy-and-run.sh`) | Tests (`playwright.sh`) | Deploy and tests (`run-all-tests.sh`) |
|---|---|---|---|---|
| Application and Swagger, `:8081` | no, its own one is removed | yes | needs a deployed one | yes |
| API flow runner pages | no | only with `--dev-tools` | as deployed | no |
| Database `:5432`, storage `:9333` | no, temporary | yes, data kept | yes | yes, cleared first, filled by the tests |
| Dagu `:8082` | yes | - | - | - |
| SonarQube `:9099` | only if it ran before | - | - | - |
| Test reports on the host | after `--sync-artifacts` | - | yes | yes |
| Map rebuilt | yes, once synced | no | no | no |

## Why change

The page does not show which run is going on, how one ended, what is up or where to click. A person new to the project
does not see what to run first, what depends on what and what cannot run together.

## Expected benefit

One page with the architecture and the proof that it works, and documents that say how to run it all, readable on GitHub.

## What is decided

1. The System screen has two cards in place of "Tooling & Pipelines": **Tooling** and **Pipelines & Services**.
2. Tooling keeps what the old screen had except the services; its document stays there.
3. Pipelines & Services holds the runs, the services and the flows.
4. Kubernetes is a run of its own; browser tests can also run against the cluster.
5. The flows say what to run, when and how, what each needs first (each dependency with its explanation), what can run
   at the same time and how a Windows terminal differs from the dev container.
6. `INFRASTRUCTURE.md` is split into two files, not cut into parts on the page: `docs/environment.md` (Tooling: what the
   project is developed with and configured by) and `docs/running.md` (Pipelines & Services: what is run and what comes
   up). `README.md` keeps its short "Quick Start" and links both; no text is copied into it.
7. The page fills the flows from `docs/running.md`, the way the tool screens are filled from READMEs. Each document reads
   well on GitHub by itself, reached from the root by links; descriptions do not overlap.
8. As little page plumbing as possible.
9. The mockup is the template: nothing on it disappears; its look may be optimized and things may be added.
   No information is lost in the split either: where a sentence is not accurate, the difference is written, the
   sentence is not removed.
10. The demo buttons at the bottom of the mockup only show how the page reacts; the page has none.

## The look

Clickable mockup, the template: <https://claude.ai/artifact/QLGHrckjgq27i38C7qmEgs> (private to the account that made
it). Its states are invented.

```
System      [Tooling] [Pipelines & Services] [Backlog] [Diagrams] [ADRs] [Code Quality]

Tooling
  [AI Tooling]  [Build architecture page]  [Scripts]
  Environment  (docs/environment.md: AI Development Environment, Environment Variables)

Pipelines & Services
  What, when and how to run ↓
  Runs                          a click lights up the services that run gives
    CI                  ci.sh               temporary   ✔ passed 14:32
    Deploy              deploy-and-run.sh   Docker      — never run
    Tests               playwright.sh       Docker      — never run
    Deploy and tests    run-all-tests.sh    Docker      — never run
    Kubernetes          k8s.sh              cluster     — never run
  Services                      green answers now, dashed is off
    Docker (Compose)  ○ off                 raise: bash scripts/deploy-and-run.sh   (reset.sh clears the data)
      [Application] [Swagger UI] [API runner, --dev-tools] [MCP runner, --dev-tools] [Storage] [PostgreSQL]
    Kubernetes (kind)  ○ off                raise: bash scripts/k8s.sh   (docker stop keeps the data)
      [Application] [Swagger UI] [API runner] [MCP runner] [Headlamp] [Storage]
    Tools                                   each raised by its own script
      [Dagu] [SonarQube] [Test reports]
  Flows                         docs/running.md, the section below
```

## The Flows section (content of `docs/running.md`)

Facts read from the scripts, not checked by running flows together.

### Start here

1. Docker is needed, on Windows also WSL.
2. Run the "Deploy" flow (command in "Commands and addresses").
3. Open the "Application" card and sign up.
4. Then, if wanted, the "Browser tests" flow.

### Commands and addresses

| Flow | When | Command | What becomes reachable | Where to open |
|---|---|---|---|---|
| Deploy | see the application, work with the API | `bash scripts/deploy-and-run.sh` | application, Swagger, database, storage; with `--dev-tools` the API and MCP runners | Docker, `:8081` |
| Browser tests | check the screens, the application being up | `bash scripts/playwright.sh e2e --full --ux` | report and screenshots; `--full` also fills the database | against `:8081`; or the cluster |
| Deploy and tests | daily check after changes | `bash scripts/run-all-tests.sh` | unit, integration and browser tests; the application up (database cleared first) | Docker, `:8081` |
| CI | full run before closing a task | `bash scripts/ci.sh` | progress and logs in Dagu; test and Sonar reports on the host with `--foreground` or `--sync-artifacts` | Dagu `:8082`; its application `:18081`, removed after |
| Unit and integration | quick check of the code | `bash scripts/build-and-test.sh` | test reports on the host | no web address |
| Sonar | code quality | `bash scripts/sonar.sh` | SonarQube | `:9099` |
| Kubernetes | check the deployment in a cluster | `bash scripts/k8s.sh` | the application in the cluster and Headlamp | `:8091`, https `:8443`; Headlamp `:8466` |
| Start from an IDE | development with a debugger | database and storage with docker-compose, application from the IDE | application with the `dev` profile | `:8080` |

The address depends on the flow, not on where it was started from.

### What depends on what

- **Deploy** → **Browser tests**: they do not deploy; without the application they stop with an error, a stopped one is
  started.
- **Kubernetes** → **Browser tests against the cluster**: the same tests against the application in the cluster, first
  `bash scripts/k8s.sh`, then the tests with two variables (without them they go to `:8081`):
  `APP_URL=http://localhost:8091 APP_CONTAINER=<cluster container> bash scripts/playwright.sh e2e --full --ux`
  - The cluster database keeps its data between runs. `--reset-db-schema` is not passed: it clears the Compose database.
  - The report is written where the ordinary tests write it, so each run overwrites the previous one.
  - The test container is shared: not at the same time as tests against Compose.
  - The application logs are not copied: `kubectl logs` right after the run.
- **Database and storage** → **Start from an IDE**: raised by docker-compose or a deploy.

Nothing is needed first for Deploy, Deploy and tests, unit and integration tests, Sonar, CI, Kubernetes. Sonar needs no
deploy: it builds and tests by itself (or takes the last passed run) and raises SonarQube. CI deploys a copy of its own
and removes it.

### What can run at the same time

| | Deploy | Tests | Deploy and tests | Unit | Sonar | CI | K8s |
|---|---|---|---|---|---|---|---|
| **Deploy** | — | ❌ | ❌ | ✅ | ✅ | ✅ | ✅ |
| **Tests** | ❌ | — | ❌ | ✅ | ✅ | ✅ | ✅ |
| **Deploy and tests** | ❌ | ❌ | — | ❌ | ⚠️ | ✅ | ✅ |
| **Unit** | ✅ | ✅ | ❌ | — | ⚠️ | ✅ | ✅ |
| **Sonar** | ✅ | ✅ | ⚠️ | ⚠️ | — | ✅ | ✅ |
| **CI** | ✅ | ✅ | ✅ | ✅ | ✅ | — | ✅ |
| **K8s** | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | — |

- ❌ Deploy and tests: a deploy replaces the application container being tested.
- ❌ "Deploy and tests" and unit tests: build containers of one name, the second removes the first.
- ⚠️ Sonar: when it runs the integration tests itself, the database port 25432 is the same.
- The same flow twice: CI refuses the second; deploy, tests, unit tests and Sonar remove the first. Kubernetes not
  checked.
- ✅ does not mean fast: manual builds wait for each other; on a weak machine several stacks at once made browser tests
  time out.

### Where to start from: Windows or the container

Every `.bat` that has an `.sh` twin runs it through WSL with the same flags. The difference is what it does around the
run.

| | Windows terminal | Container (bash) |
|---|---|---|
| Command | `scripts\ci.bat` (the others alike) | `bash scripts/ci.sh` |
| Before the start | CI, browser tests, deploy and tests, unit and integration tests, Sonar first delete their earlier reports (`clean.bat`); deploy, reset and docker-clean have no such step | deletes nothing |
| After the run | deploy and tests also copies its log to `scripts\logs\run-all-tests` | - |
| Needed | WSL | the machine's Docker, already connected |
| Kubernetes | no `.bat`; WSL needs `kubectl` and `kind` | both are in the image |
| Addresses | the same: the containers start in the same Docker | the same |

CI can also be started with "Start" in Dagu (`:8082`): it does not copy your changes, it runs what `ci.sh` copied last.

## Node 2: the split

Before the start: the review of this task and of this plan (node 2.1).

| Block of the mockup | Comes from | Node |
|---|---|---|
| Tooling: folder cards, the document | folder READMEs, `docs/environment.md` | 2 |
| Service cards | the "Local Services" tables of `docs/running.md`, with a "Tools" group | 2 |
| Flows | `docs/running.md` | 2 |
| Runs with their states, the services of a run lit | state files written by the scripts | 3 |
| Lit and dashed cards, "raise" line, test reports card | probing the address | 4 |

1. `docs/environment.md`: `INFRASTRUCTURE.md` renamed, holding "AI Development Environment" and "Environment Variables".
2. `docs/running.md`, new: the Flows section above; then "Starting the Application" without its address tables,
   "Local Services" with its diagram, "Running Without Docker". "Quickstart" is replaced by the flows.
   Nothing of `INFRASTRUCTURE.md` is lost: text moves, it is not dropped or shortened.
   - The reset and the clean paragraphs of "Quickstart" move unchanged under the flows; its "complete, working test
     environment" sentence moves to "Start here".
   - The sign-in note of the cluster address table stays as text under "Starting the Application".
   - "Same flags, same behavior" for `.bat` stays with the difference written ("Where to start from").
   - "Start here" links `docs/environment.md` for the variables.
3. No text twice: "Browser tests against the cluster" moves here from `scripts/k8s/README.md` and the warning about
   Dagu's "Start" from `scripts/ci/README.md`; both READMEs link it, and `.claude/commands/k8s.md` names the new place.
   This is the author's choice, not discussed.
4. Page, no new parser (`mdBlockToHtml` renders tables and lists): the generator passes both documents through
   `root_md_json_for`; `services_json` reads `docs/running.md`; two tiles in `page/system.js`; two screens in
   `page/pipelines.js`; entries in `page/search.js`; a few lines of `page/style.css` draw the bold names of a dependency
   line as the mockup's steps.
5. Links and names: `README.md`, every other file that names `INFRASTRUCTURE.md` or "Tooling & Pipelines",
   `.claude/skills/app-readme-standards`, the decision record through `/record-decision`.
6. Check: the map rebuilt, both screens compared with the mockup block by block, relative links of the documents.

Known repeat, as on the page today: the service cards and the "Local Services" tables are both on the screen.

## Approach

How the state of runs and services reaches the page:

- **A. Static page, state files, probes.** Each launch script writes a local, git-ignored state file (started, ended,
  result) that the page loads with a script tag; a service card asks its address whether it answers. No server, works
  for anyone who clones; no actions from the page.
- **B. A small local server** that serves the page and starts runs on a button. Real interactivity, and a security
  surface, because any web page can call localhost.
- **C. The Dagu server** already used by CI runs and shows the flows; the page links to it. Local flows then need Dagu.
- **D. An existing portal or dashboard** (Backstage, Aspire dashboard, Tilt UI). A recorded decision of
  `docs/architecture/scripts` rejected such tools next to the map, so this reopens it.

Recommended: A as the base, B later as an optional mode, so the page still opens from disk without it.

## Structure and status

```
292 The architecture map becomes the project portal                                ◐ 0 of 7
├─ 1. Design                                                                       ◐ 1 of 4
│  ├─ 1.1 The two cards, the two documents, the mockup                             ✅ 2026-12-31 agreed with the owner
│  ├─ 1.2 Browser check: a page opened from disk asks localhost, with a test page  ⬜
│  ├─ 1.3 The state files of the runs, and how a background CI run reports its end ⬜
│  └─ 1.4 The new name                                                             ⬜
├─ 2. The split: two cards, two documents, links                                   ⬜
│  ├─ 2.1 Review of the task and of the plan before the start                      ⬜
│  └─ 2.2 The documents, the page, the links                                       ⬜
├─ 3. The state of each launch flow on the page                                    ⬜
├─ 4. Service cards that show whether the service answers                          ⬜
├─ 5. Actions from the page, as an optional local mode                             ⬜
├─ 6. The rename                                                                   ⬜
└─ 7. The API flow runner redesign, with the path table of its README             ⬜
```

## The API flow runner and its path table

Moved here from improvement-285 (node 14.6.6) by the owner's word of 2026-12-31. This is the API flow runner
(`docs/api-collections/flow-runner`, the page that runs the request flows of the Postman collection), not the launch
flows of the sections above. The owner will redesign it; the design is not discussed yet.

With the redesign the "Path / Contents" table of `docs/api-collections/README.md` goes: it is a hand copy of what its
folders say (`postman/README.md`, `scripts/README.md`). `flow-runner/` has no README, so its facts move to a place of
their own first.

## Open points

1. Whether the browser lets a page opened from disk ask `localhost` (not verified, see "Findings").
2. How a background CI run reports its end to the host.
3. The new name (Developer Portal, Project Console, Control Center).
4. Proposal: a second start of a clashing flow is refused with the reason, as CI already does.

## Findings from the first look

**Practice elsewhere.** The approach is established:
- [Backstage](https://backstage.io/docs/overview/what-is-backstage): a developer portal joins a software catalog,
  documentation and tooling in one place.
- [Tilt UI](https://docs.tilt.dev/tutorial/3-tilt-ui.html): a local dashboard with each service's state, links, logs and
  buttons for tasks such as tests.
- [Aspire dashboard](https://aspire.dev/dashboard/overview/): resource state, health checks, console output, stop, start
  and restart; it warns that access to the dashboard must be secured.

**Recommendations.**
- Build on the project's own map: it draws from the code; a tool beside it becomes a second source of truth.
- Collect everything by itself, with no typed list: stale data is the failure most often named for such portals
  ([adoption lessons](https://logiciel.io/blog/backstage-io-production/)).
- Start with one capability (the state of runs and services); add actions later.
- Keep the page opening from disk; actions are an optional local mode on top of it.
- A local server with actions needs: a Host allow-list (localhost, 127.0.0.1, `[::1]`) against DNS rebinding, Origin and
  `Sec-Fetch-Site` checks and a JSON content type on every state-changing request, a random token per start, and the same
  Host check on reads; binding to loopback alone is not enough (examples of practice:
  [one](https://github.com/vib28/ai-memory-hub/issues/6),
  [two](https://github.com/misaka310/local-finance-dashboard/issues/12)).
- Name: "Developer Portal", the established term.

**The browser, not verified.** Chrome asks a permission when a public page reaches a local address
([Local Network Access](https://developer.chrome.com/blog/local-network-access)); pages served from localhost are exempt
today ([overview](https://blog.openreplay.com/chrome-local-network-access-lna-permission/)). No source read says how a
page opened from disk is treated, so a test page comes first.

## Related

- [improvement-289](improvement-289-missing-tests-test-map-and-development-tools.md): the map and the live monitor show
  a wrong state today (its steps 4 and 6).
- [improvement-291](improvement-291-architecture-map-opens-every-readme-formatted.md): READMEs open formatted.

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

### Commands used
- /new-task | uses=1 | failed=0 | note=n/a
