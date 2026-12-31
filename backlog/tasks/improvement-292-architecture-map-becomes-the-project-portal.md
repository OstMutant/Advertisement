# improvement-292: The architecture map becomes the project portal, with the state of runs and running services

**Type:** improvement
**Module:** `docs/architecture/`, `scripts/`, `playwright/`, `INFRASTRUCTURE.md`
**Priority:** high
**When:** after [improvement-285](improvement-285-scripts-tests-and-ai-rules-can-be-trusted.md) is closed; its map generator batch changes the same page.

## Current state

- `architecture-map.html` is a static file opened from disk; it shows the architecture, the records, the backlog and
  the quality reports as of the moment it was generated.
- The "Services" cards of Tooling & Pipelines are plain links from the "Local Services" table of
  `INFRASTRUCTURE.md`; they look the same whether the service runs or not.
- A launch script records only when a run ended (`scripts/logs/*/session-info.txt`), not that it started or how it
  ended.
- CI runs on stacks of its own that are removed at the end; its results reach the host only after `--foreground` or
  `--sync-artifacts`; the map CI builds has no "Last CI run" block.
- A local rebuild of the map includes no Sonar and no ArchUnit metrics.

## Why change

The map does not show which run is going on, which one finished and how, what is up right now or where to click. The
architecture and the proof that the system works live in different places.

## Expected benefit

One page with the architecture and the proof that it works: the state and result of each launch flow, the services that
answer now as active cards, their reports one click away.

## Vision: before and after

Clickable mockup with invented states (private to the owner): <https://claude.ai/artifact/QLGHrckjgq27i38C7qmEgs>.

| | Before | After |
|---|---|---|
| What the page is | an architecture map | the project portal: the architecture and the proof that it works |
| Is a run going on, how did it end | ask the terminal, Dagu or a log folder | a "Runs" panel: each flow running, passed, failed or never run, and when |
| What is up right now | open a link and see | a card is lit when the service answers, grey with the command that starts it when not |
| Where the results are | know the folder paths | under each run: its services and reports, one click away |
| Starting a run | type a command | the same, and later an optional button |

```
Developer Portal, System screen: Tooling | Pipelines & Services | Backlog | Diagrams | ADRs | Code Quality
├─ Tooling                  what Tooling & Pipelines holds today, without the Services section
└─ Pipelines & Services
   ├─ Runs                  CI, Deploy, Tests, Deploy and tests, Kubernetes: target environment, state
   └─ Services              grouped: Docker (Compose), Kubernetes cluster, tools (Dagu, SonarQube, test reports);
                            each group shows its state and the command that raises it
```

Decided by the owner on the mockup: Tooling and Pipelines & Services are two cards; Tooling keeps the old content
without Services; Pipelines & Services holds runs, then services. The demo buttons at the bottom of the mockup show
how the page reacts to a run and are not part of the page. Kubernetes is a run
of its own (`k8s.sh`): it raises the cluster's services, which stay until its container is stopped; the browser tests
can also run against the cluster.

**Flows section (the owner's requirement).** Pipelines & Services describes what to run, when and how, what becomes
reachable, what each flow needs first, which flows can run at the same time and how a start from a Windows terminal
differs from a start inside the dev container. Canonical homes, shown together by the page: commands and addresses in
`INFRASTRUCTURE.md` ("Quickstart", "Local Services"); what depends on what and what blocks what in `scripts/README.md`
(facts that span scripts); a fact about one script stays in its header; the CI's ports in `scripts/ci/README.md`
"Isolation".

Read from the scripts, not yet checked by running flows together:
- Needs first: browser tests need a deployed app container (they start a stopped one, never build it). Deploy, deploy
  and tests, unit/integration tests, Sonar, CI and Kubernetes need nothing first.
- Break each other: deploy against browser tests (the app container is replaced); "deploy and tests" against
  unit/integration tests (same build container name, the second removes the first); Sonar against either of them when
  Sonar runs its own integration tests (same database port); the same flow twice (only CI refuses; Kubernetes not
  checked).
- Windows `.bat` of CI, tests and Sonar first deletes earlier reports; Kubernetes has no `.bat`; Dagu's "Start" button
  runs the sources `ci.sh` copied last.
- Proposal, not decided: a second start of a clashing flow is refused with the reason, as CI already does.

The owner accepted the mockup in general on 2026-12-31; every dependency in it carries its explanation.

One walk through it: a deploy is started in a terminal, the page shows it running, and when it ends the Application and
Swagger cards light up.

What is reachable after each flow today:

| After | CI (`ci.sh`) | Deploy (`deploy-and-run.sh`) | Tests (`playwright.sh`) | Deploy and tests (`run-all-tests.sh`) |
|---|---|---|---|---|
| Application and Swagger, `:8081` | no, its own one is removed | yes | needs a deployed one | yes |
| API flow runner pages | no | only with `--dev-tools` | as deployed | no |
| Database `:5432`, storage `:9333` | no, temporary | yes, data kept | yes | yes, the data is cleared first and filled by the tests |
| Dagu `:8082` | yes | - | - | - |
| SonarQube `:9099` | only if it ran before | - | - | - |
| Test reports on the host | after `--sync-artifacts` | - | yes | yes |
| Map rebuilt | yes, once synced | no | no | no |

`k8s.sh` is a fifth flow with its own addresses (application `:8091` and `:8443`, Headlamp `:8466`).

## Approach

Design first. Options:

- **A. Static page, state files, probes.** Each launch script writes a local, git-ignored state file (started, ended,
  result) that the page loads with a script tag; a service card asks its address whether it answers. No server, works
  for anyone who clones; no actions from the page.
- **B. A small local server** (a container, like the other tools) that serves the page and starts runs on a button.
  Real interactivity, and a security surface, because any web page can call localhost: it needs a Host allow-list, an
  Origin check and a per-start token.
- **C. The Dagu server** already used by CI runs and shows the flows; the page links to it. Local flows then need Dagu
  running.
- **D. An existing portal or dashboard** (Backstage, Aspire dashboard, Tilt UI). A recorded decision of
  `docs/architecture/scripts` rejected such tools next to the map (none draws from the code; a second site is a second
  source of truth), so this reopens it.

Recommended: A as the base, B later as an optional mode on top of it, so the page still opens from disk without it.

Open questions for the design step: whether the browser lets a page opened from disk ask `localhost` (not verified);
how a background CI run reports its end to the host; the new name (Developer Portal, Project Console, Control Center).

## Structure and status

```
292 The architecture map becomes the project portal                      ⬜
├─ 1. Design: the browser check with a test page, the options, the name  ⬜
├─ 2. The state of each launch flow on the page                          ⬜
├─ 3. Service cards that show whether the service answers                ⬜
├─ 4. Actions from the page, as an optional local mode                   ⬜
└─ 5. The rename and the documents                                       ⬜
```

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
