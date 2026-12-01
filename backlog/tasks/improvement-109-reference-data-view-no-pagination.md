# improvement-109: Reference Data (categories) view has no pagination — loads and renders every taxon

**Type:** improvement — consistency + scalability. Found via edge-case review (2026-07-19).
**Module:** `marketplace-app` (`ui/.../referencedata/AbstractTaxonManagementView.java`),
`taxon-spring-boot-starter` (`DefaultTaxonPort.listAllByType`, repository)
**Priority:** 🟡 high — the application runs out of memory once the dictionaries grow (measured, see "Measured" below)
**When:** now, no blockers; the trigger it waited for has fired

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

## Related

- [improvement-267](improvement-267-use-kubernetes-for-the-project.md) found the failure in its cluster.
- `.claude/rules.md` "View Pattern" / `marketplace-app/CLAUDE.md` — the paginated View pattern
  this view should conform to.
- `backlog/tasks/improvement-055-ui-vaadin-template-consistency-audit.md` — the broader
  consistency audit; this is a concrete instance of it.
