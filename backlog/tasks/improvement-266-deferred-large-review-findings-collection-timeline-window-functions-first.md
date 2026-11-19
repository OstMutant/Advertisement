# improvement-266: large review findings that do not fit one phase (running collection)

**Type:** improvement — collection task; the first entry is a performance fix.
**Module:** audit-spring-boot-starter (first entry); later entries name their own modules.
**Priority:** 🟡 high/medium ROI — the first entry degrades as audit_log grows.
**When:** independent, no blockers. Later entries are added when a review finds something too large for its phase.

## Current state

Entry 1 — the audit timeline query. `AuditLogRepository.findTimeline`
(`audit-spring-boot-starter/src/main/java/org/ost/audit/repository/AuditLogRepository.java:135`) builds a CTE from
`NUMBERED_SELECT` (line 65): `ROW_NUMBER()`, `LAG(id)` and `LAG(snapshot_data::text)` over
`PARTITION BY entity_type, entity_id ORDER BY id` on the whole `audit_log`. The filter, sort and
LIMIT/OFFSET are applied outside that CTE. `countTimeline` reads `audit_log` directly. Indexes:
`idx_audit_entity (entity_type, entity_id, created_at desc)`, `idx_audit_changed_by`,
`idx_audit_created_at`. Retention is 90 days.

## Why change

A filter on actor or `created_at` cannot be pushed into the window computation without changing
`version` and `prev_snapshot_data` (they need the full partition). So every timeline page computes
and sorts the whole table. Only an `entity_type` filter can be pushed down, because it is a
partition key.

## Expected benefit

The cost of one timeline page stops growing with the table size; measurable with `EXPLAIN ANALYZE`
on a seeded table of 1M rows, before and after.

## Approach

- A. Store `version` and `prev_id` at write time (new columns, backfill) and read the previous snapshot by id. Cleanest on paper; changes the audit schema and every writer.
- B. Narrow the CTE: push `entity_type` down, and for a date or actor filter first select the matching (entity_type, entity_id) pairs, then run the window functions only over those entities. No schema change; the cost depends on how many entities the filter matches.
- C. Filter, sort and page the plain table first, then compute the version and the previous row only for the rows of that page: the version is the count of rows of the same entity with a smaller or equal id, the previous row is the one with the largest smaller id (a `LEFT JOIN LATERAL` lookup). The result is identical to the window functions, because ids are unique and increase with insertion, and no row outside the page is touched. No schema change; an index on (entity_type, entity_id, id) makes both lookups cheap and would also serve the per-entity history and the last-snapshot reads.

Analysis (2026-11-19): C is the choice to try first. Steps: (1) measure the current query and C with `EXPLAIN ANALYZE` on a seeded table of 1M rows for four filters (none, one entity type, one actor, a narrow date range), with and without the new index; (2) implement C in `findTimeline` only (the per-entity history query already filters before its window functions); (3) tests: a level 1 test that a filter on actor or date leaves each row's version and previous snapshot unchanged (the predecessor is outside the filter) and that paging returns the same rows as before; (4) the decision about id-ordered versioning is kept, but its text names window functions, so it is rewritten for the new query shape with a history line.

## Entry 2 — committing temp uploads loses the temp files when a later step fails

`AttachmentService.commitTempUploadsQuiet` moves each temp file to its final place one by one (`S3StorageService.move` copies and then deletes the temp object at once). When a later file or the database save fails, the catch block deletes the final files that were already moved, but their temp objects are gone, so a retry of the same form submit finds no temp file. Not a fix of one line: the storage contract needs a copy step and a separate delete of the temp objects that runs only after the rows are saved (or the temp cleanup job takes over), and every caller of the commit has to follow. Found in the fourteenth review of improvement-264; rare, because it needs a storage or database failure in the middle of a batch.


## Related

The audit starter's decisions on the generic `findTimeline` projection and the id tiebreaker in window functions (find them through `.claude/nav/adr-index.md`), improvement-264 (the review that found it),
[improvement-133](improvement-133-deferred-oversized-review-findings.md) (the older, lower-priority collection of deferred findings; this file does not replace it).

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
