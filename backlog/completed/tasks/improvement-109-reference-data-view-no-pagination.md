# improvement-109: Reference Data (categories) view has no pagination — loads and renders every taxon

**Type:** improvement — consistency + scalability. Found via edge-case review (2026-07-19).
**Module:** `marketplace-app` (`ui/.../referencedata/AbstractTaxonManagementView.java`),
`taxon-spring-boot-starter` (`DefaultTaxonPort.listAllByType`, repository)
**Priority:** 🟡 high — the application runs out of memory once the dictionaries grow (measured, see "Measured" below)
**When:** now, no blockers; the trigger it waited for has fired
**Closed:** 2026-12-01 (commit `80e535c7`)

## Problem

`TaxonManagementView` renders the whole category dictionary in one shot:

```java
List<TaxonDto> all    = port.listAllByType(TaxonType.CATEGORY, Locale.ENGLISH, true);
Map<Long,Long> counts = all.isEmpty() ? Map.of() : port.getUsageCounts(TaxonType.CATEGORY);
active.forEach(t  -> listContainer.add(buildRow(t, ..., false)));
deleted.forEach(t -> listContainer.add(buildRow(t, ..., true)));
```

Every category (active + soft-deleted) is loaded into memory and rendered as a row, plus a
usage-count map over all of them. Every other list in the app — Advertisements, Users, Timeline —
paginates via `PaginationBar` + `settingsPagination`. Reference Data is the lone exception:

- **Consistency:** it doesn't follow the established View pattern (no `PaginationBar`, no
  page-size setting), so it looks and behaves differently from every sibling view.
- **Scalability:** marketplaces routinely reach hundreds of categories; unbounded load + full DOM
  render degrades linearly with dictionary size, with no upper bound.

## Measured (2026-12-01, a local cluster pod after repeated browser suites)

- The heap was full (1045 MB used of 1048 MB), with `OutOfMemoryError` in both pods; the database held 1014 categories and 635 cities. The system clock was stable.
- The pod held 36 sessions and 71 UIs, 716 thousand Vaadin state nodes, 70 thousand `UiIconButton` and 226 thousand `TaxonDto` instances (class histogram, `jcmd GC.class_histogram`).
- `AbstractTaxonManagementView.init` (`@PostConstruct`) builds a row for every entry, deleted ones included, for a user who may view the screen; `MainView` creates the screen with every UI, also while its tab is not opened.
- Estimate, not measured per object: the button count fits about 21 UIs holding both full lists, which would explain most of the state nodes.
- The `TaxonDto` count fits two full copies of every category and city per UI, as the category and city fields of the advertisement and provider filters load them (`getAllByType`).

## Suggested fix

Bring it onto the standard paginated View pattern: `listByType` with a `Pageable` (the taxon
repository already sorts/filters; add limit/offset like the others), a `PaginationBar`, and the
`settingsPagination` page-size binding. `getUsageCounts` should then be scoped to the visible page
(bulk lookup over the page's ids, same shape as `AttachmentPort.getMediaSummaries`) instead of the
whole type.

Keep the active/deleted split visible — either two paginated sections or a filter toggle
(active / all / deleted) reusing `TaxonFilter`, which already exists.

Added after the measurement:

- Build the list only when its tab is opened.
- Then measure again, and only after that decide whether the filter and form fields should load their entries in pages.
- Not recommended: more memory for the pod (it only delays the failure).

## Options for each problem (2026-12-01, to be decided when the work is planned)

### 1. Every entry is built at once

| Option | What it does | Assessment |
|---|---|---|
| Pages (recommended) | 20-50 entries per page, as the advertisement and user lists; usage counts only for them | removes the cause, same pattern as the other lists |
| Virtual list | loads entries while scrolling | works, but unlike the other screens |
| Search instead of the full list | shows only what was found | handy, but without pages the result is still unbounded |

### 2. The list is built although its tab is not opened

| Option | What it does | Assessment |
|---|---|---|
| Build at the first opening of the tab (recommended) | a user who never opens the screen spends no memory on it | small change |
| The same, and clear on leaving the tab | memory is freed at once, the list is read again on return | somewhat more database queries |
| Create the whole screen on demand | not even an empty screen is created | larger change of the main view, little gain |

### 3. Closed pages stay in memory for a while

The framework keeps a page until it is sure that it was closed; the intervals configured in the project were not checked.

| Option | What it does | Assessment |
|---|---|---|
| No change of its own (recommended) | after 1 and 2 such a page holds little | measure again first |
| Close dead pages sooner | shorter heartbeat checks | a user on a weak connection may be dropped |
| Shorter session timeout | sessions end sooner | users sign in more often |

### The filter and form fields

The category and city fields of the filters keep full copies in every page. Loading their entries in pages by the typed text is considered only if the measurement after 1 and 2 still shows them as a large part. One shared cached list was considered too: it removes copies of the entries, not the elements built per page.

## Decided (user, 2026-12-01)

- First in the backlog; the work starts now.
- Problem 1: pages, together with a filter of the list, covered by tests, the user experience included.
- Problem 2: not changed; the screen loads its first page when the page opens, as every other list does (this replaces the earlier "build at the first opening").
- Problem 3: not fixed now.
- Filter by name (any language) and state (active by default, deleted, all); a personal page-size setting; REST and MCP keep the full taxon list; a new branch.
- The category and city fields of the advertisement and provider filters and forms are not part of this work.

## Plan (approved 2026-12-01)

Branch `feature/improvement-109-reference-data-pages`, from the current one.

1. Contract (`platform-commons`): `TaxonFilterDto` (name, state `ACTIVE`/`DELETED`/`ALL`); `TaxonPort.getPageByType(type, locale, filter, pageable)` and `countByType(type, filter)`; usage counts for a given set of ids.
2. Taxon starter: the repository filters by state and by a name part in any translation through `SqlCondition.like`, counts with the same filter, and sorts by the English name, creation or update time, each with the id as tie-breaker; the starter's own two-state filter is replaced.
3. Orchestrator: the page, the count and the usage counts of the page's ids in `TaxonCatalogService`, with the same permission check as today.
4. Screen: `AbstractTaxonManagementView` follows the View Pattern: query block (name, state) with its status bar, sort by name (default, ascending), created, updated; pagination bar bound to the new setting; guarded `refresh()`; the query classes beside the screen, with `Fields.*` constants; one row updated in place asks only its own usage count. Shared by categories and cities.
5. User experience: translated labels (EN, UK); deleted rows keep their mark and restore button; an empty result says so and differs from an empty dictionary; after create, edit, delete and restore the filter and the page are kept, and a page that became empty moves back; the layout matches the other lists; accessible names of the new fields.
6. Setting `taxonPageSize` (default 20): `UserSettingsDto`, its snapshot and history labels, the settings form, the REST write request (a field left out keeps its value), the MCP tool description, the API collections, and the column default in the user changelog (edited in place, so existing local databases are created again).
7. Records: ADR-081 (marketplace-app) changed through `/record-decision` (the screen now has a filter and pages; the REST list stays complete), text shown before writing; module rules and READMEs; architecture map.
8. Tests: repository and port (state, name in either language, wildcard characters, sort, page and count agree, usage counts of the ids); orchestrator permission and delegation; settings default for stored settings without the field, REST and history; browser: pages, filter, state, sort, kept filter after each action, the page-size setting, accessibility; the existing category and city tests and helpers find an entry through the filter.
9. Verification: unit and integration tests; lint; full browser suite on Compose and on the cluster (its database created again once, then filled to more than 1000 categories); the heap and the instance counts of a pod measured again and compared with the values above. No commit without a request.

### Progress (2026-12-01)

- Done: items 1–6 (API collections: see below), the module rules and README part of item 7.
- Item 8, done: repository tests, orchestrator delegation, screen unit tests, settings default and REST and history tests, browser tests of pages, filter, state, sort, kept filter after a delete, page size and the query panel's accessible names. Port-level test of the page, the count and the usage counts of given ids added.
- Item 9, done: unit and integration tests green (1254 integration tests); lint 865 of 870; full browser suite on Compose: 65 passed, 1 failed, 1 flaky, 6 skipped (developer tools off on this stack). ADR-081 changed and ADR-063 corrected. The cluster run, the measurements and the architecture map followed, see below.
- Open finding: in both failures the server answered "session expired" to a signed-in browser with no logout in the application log. The renaming test then passed 4 of 4; the category delete test failed 3 of 4 in one repeat run and passed 6 of 6 in the next. The renaming test also failed in a Compose run before this change. Cause found later, see below.

### Added on request (2026-12-01)

- Created and updated period fields on both screens, as on the other lists.
- The same add and edit behaviour as the other paged lists: an edit replaces its row, a create reads the current page again, and closing a form after the total changed offers a refresh that returns to the first page.
- Checked: unit tests, the taxon repository tests, lint, the category, city and accessibility browser tests (18 passed). Then: unit and integration tests green (1257 integration tests); full browser suite on Compose: 64 passed, 1 failed, 2 flaky, 6 skipped; the failed test passed when run again.
- Cause of the "session expired" failures, found: the clock of the Docker machine steps about 30 minutes back for some seconds and returns (seen in the application log and in the browser trace of the failed test), so a session last used in that window counts as idle for 30 minutes and is closed. The changes of this task are not involved.

### Cluster run and measurement (2026-12-01)

- Cluster database created again, filled with 1000 categories and 600 cities; full browser suite on the cluster: 71 passed, 2 skipped, no `OutOfMemoryError`, no pod restart, no clock step recorded.
- Measured after that one suite, 1067 categories and 660 cities, class histogram per pod:

| | Before (one pod) | After, pod 1 | After, pod 2 |
|---|---|---|---|
| Sessions / UIs | 36 / 71 | 35 / 75 | 21 / 57 |
| Heap used, MB | 1045 of 1048 | 333 | 275 |
| Vaadin state nodes | 716 thousand | 145 thousand | 121 thousand |
| `UiIconButton` | 70 thousand | 4.9 thousand | 4.4 thousand |
| `TaxonDto` | 226 thousand | 259 thousand | 202 thousand |

- The earlier values come from repeated suites, these from one; the session and UI counts of pod 1 are comparable.
- Remaining growth: every UI still holds two full copies of both dictionaries in the category and city fields of the advertisement and provider filters (not part of this task).

## Related

- [improvement-267](../../tasks/improvement-267-use-kubernetes-for-the-project.md) found the failure in its cluster.
- `.claude/rules.md` "View Pattern" / `marketplace-app/CLAUDE.md` — the paginated View pattern
  this view should conform to.
- `backlog/tasks/improvement-055-ui-vaadin-template-consistency-audit.md` — the broader
  consistency audit; this is a concrete instance of it.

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
- adrs_referenced: ADR-081 (marketplace-app), ADR-063 (marketplace-app)

### Commands used
- record-decision | uses=1 | failed=0 | note=n/a
