# advertisement-spring-boot-starter

Auto-configures the Advertisement domain — CRUD, dynamic filter/sort/pagination, HTML
sanitization, and scheduled retention cleanup for the `advertisement` table.

## What it provides

- Advertisement CRUD with optimistic locking (`Advertisement.version`) and soft delete
  (`deleted_at`/`deleted_by`), including a hand-rolled version-checked `UPDATE` for delete rather
  than a full row rewrite.
- Dynamic filter/sort/pagination over `advertisement` (title, created/updated date ranges, ad
  kind) via `query-lib`'s `SqlFilterBuilder`/`OrderByBuilder`; a category/city constraint is
  resolved query-time through `TaxonPort`; a list without that constraint works without the taxon
  starter, a list that asks for it fails with `OptionalComponentUnavailableException` when the
  starter is absent, never returning every advertisement.
- HTML description sanitization and a visible-text-length cap via `html-sanitizer-lib`'s
  `HtmlSanitizer.sanitizeRequired()`, which refuses a description with no visible characters.
- Scheduled retention cleanup — a cron trigger (configurable via `CleanupProperties`) hard-deletes
  rows that have been soft-deleted past the retention window.
- Account-deletion support: `clearActorReferences` nulls `updated_by`/`deleted_by` for a set of
  purge-candidate actor ids; `findOwnerIds` reports which of those ids still own an advertisement
  (via `created_by`), so a still-owning user is skipped from that purge run.
- **SPI implementation:** `AdvertisementPort` — called by `marketplace-orchestrator` for every
  regular CRUD/query use case, including `UserPurgeEligibilityService`'s account-purge
  actor-reference cleanup (`clearActorReferences`/`findOwnerIds`); never called directly by
  `marketplace-app` or `marketplace-rest-api`.

## Data flow

Every operation enters through `AdvertisementPortImpl`, the sole implementation of
`AdvertisementPort` — it delegates every call, unchanged, straight to `AdvertisementService`, the
module's only business-logic class.

- **Filtered query:** `AdvertisementPort.getFiltered`/`count` → `AdvertisementService` obtains the
  filter's category/city restriction as a predicate from `TaxonPort.categoryAndCityPredicate()`
  through `ComponentFactory<TaxonPort>` (skipped entirely if the filter carries no category/city, or
  if the taxon starter isn't on the classpath) — then `AdvertisementRepository.findByFilter`/
  `countByFilter` append it to the `WHERE` clause beside the `SqlFilterBuilder` conditions, add the
  `ORDER BY`/`LIMIT` clauses via `OrderByBuilder`/`PaginationSqlBuilder` and query `advertisement`.
- **Save:** `AdvertisementPort.save(dto)` → `AdvertisementService.save`, transactional — loads the
  existing `Advertisement` row when updating, sanitizes the description through
  `HtmlSanitizer.sanitizeRequired()`, carries `createdAt`/`createdBy` forward from the existing row and the
  incoming DTO's `version` unchanged, then persists via `AdvertisementRepository.save` →
  `AdvertisementCrudRepository.save` (Spring Data JDBC, optimistic-locked on `version`).
- **Delete:** `AdvertisementPort.delete(id, actingUserId, version)` → `AdvertisementService.delete`
  → `AdvertisementRepository.softDelete` issues a version-checked `UPDATE` setting `deleted_at`/
  `deleted_by`, throwing `StaleWriteException` when no not-yet-deleted row matches both id and
  version.
- **Creation channel:** `AdvertisementPort.recordCreationChannel`/`findCreationChannel` → `AdvertisementService` → `AdvertisementRepository`, which writes or reads the `created_via` column directly, outside the entity, so an ordinary save never changes it.
- **Scheduled cleanup:** `AdvertisementAutoConfiguration`'s `SchedulingConfigurer` fires a
  `CronTrigger` (from `CleanupProperties`) that calls `AdvertisementService.cleanup(retentionDays)`
  → `AdvertisementRepository.deleteOlderThan` hard-deletes soft-deleted rows past the retention
  window.
- **Account-deletion cleanup:** `marketplace-orchestrator`'s `UserPurgeEligibilityService` calls
  `AdvertisementPort.clearActorReferences(candidateIds)` → `AdvertisementService` →
  `AdvertisementRepository` nulls `updated_by`/`deleted_by` (never `created_by`) for each purge
  candidate, and separately calls `AdvertisementPort.findOwnerIds(candidateIds)` to read which
  candidates still own a `created_by` row — a user who still owns an advertisement is skipped from
  that purge run, so `created_by` never dangles.

## Dependencies

- `platform-commons` — `AdvertisementPort` SPI and its DTOs (`AdvertisementFilterDto`,
  `AdvertisementInfoDto`, `AdvertisementSaveDto`), the `AdKind` model, `EntityType` (identifies the
  advertisement side of a taxon-assignment lookup), and `CleanupProperties` (retention-cleanup
  cron/timezone/retention-days config), plus `TaxonPort`, wired solely through
  `ComponentFactory<TaxonPort>` for query-time category/city filter resolution —
  `AdvertisementService` writes or clears no taxon assignment, and enriches no display field
  (category/city names, author name/email, media summary); that composition lives in
  `marketplace-orchestrator`.
- `query-lib` — the dynamic filter, sort and pagination clauses.
- `html-sanitizer-lib` — description sanitization and the visible-text-length cap.
- **No Maven dependency on any sibling starter** (`audit-`/`attachment-`/`taxon-`/`user-`/
  `provider-profile-spring-boot-starter`) — Maven Enforcer's `bannedDependencies` rule fails the
  build on a real starter-to-starter dependency; the `TaxonPort` wiring above stays genuine
  runtime-only decoupling through `platform-commons`' SPI type.
- Spring Boot (`spring-boot-starter`, `spring-boot-starter-data-jdbc`, `spring-boot-liquibase`,
  `spring-boot-starter-validation`), PostgreSQL JDBC driver (runtime).
