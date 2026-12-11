# provider-profile-spring-boot-starter

Auto-configures the Provider Profile domain — a single, self-service `ProviderProfile` row per
actor describing what kind of provider they are (`ProviderKind.MASTER`/`SHOP`/`SUPPORT`), their
city, and a sanitized "about" write-up, shown on the public Providers catalog.

## What it provides

- CRUD for a single `ProviderProfile` row per actor (`kind`, `about`), created lazily on the
  actor's first "become a provider" save rather than eagerly at registration. `cityTaxonId` is not
  a row field — it is a `taxon_assignment` entry, same as `categoryIds`.
- Filtered/paginated/sorted reads (`kind`, `createdAt`/`updatedAt` range, plus query-time
  category/city filters both obtained as a predicate via `TaxonPort.categoryAndCityPredicate()`) for the public
  Providers catalog, limited and ordered by a caller-given scope (ids to limit the list to, groups of
  ids to list before or after every other profile) that the starter applies without knowing why.
- Sanitizes the `about` rich-text field via `html-sanitizer-lib`'s `HtmlSanitizer.sanitize()`, the
  same pattern `advertisement-spring-boot-starter` uses for its own description field.
- Enforces the one authorization-shaped rule this starter checks server-side: only a privileged
  acting actor may save a profile with `kind == SUPPORT`.
- A purge-safety check (`findOwnerIds`), queried by `marketplace-orchestrator`'s `UserPurgeEligibilityService` before deleting a
  user account, that blocks the purge while a profile still exists.
- An existence check (`findExistingIds`), queried by `marketplace-orchestrator`'s
  `EntityExistenceService` when validating a set of referenced entity ids.
- An existence predicate (`existsPredicate`) over another module's profile-id column, locking the
  profile row (`FOR SHARE`) until that module's transaction ends, so a review written in the same
  transaction cannot outlive a delete.
- **SPI implementation:** `ProviderProfilePort` (called by `marketplace-orchestrator`'s
  `ProviderProfileSaveService`/`ProviderProfileReadService`/`AdvertisementOwnerProfileLookupService`/
  `EntityExistenceService`).

## Data flow

Every operation enters through `ProviderProfilePortImpl`, the sole implementation of
`ProviderProfilePort` — it delegates every call, unchanged, straight to `ProviderProfileService`,
the module's only business-logic class.

- **Save:** `ProviderProfilePort.save(dto, targetUserId, actingUserId, actingUserIsPrivileged)` →
  `ProviderProfileService.save` rejects a `kind == SUPPORT` save from a non-privileged actor unless the stored profile is already SUPPORT, reads
  the existing row via `ProviderProfileRepository.findById` when updating (to keep `actorId`/
  `createdAt` immutable across edits), sanitizes `about`, and persists via
  `ProviderProfileRepository.save` → `ProviderProfileCrudRepository.save`.
- **Read:** `findById`/`findByActorId` → `ProviderProfileRepository`'s matching `JdbcClient` query,
  mapped by its `RowMapper` into a `ProviderProfileDto`.
- **Filtered listing:** `getFiltered`/`count` → `ProviderProfileService` obtains the `categoryIds` and
  `cityTaxonId` restriction as one predicate via `TaxonPort.categoryAndCityPredicate()`, then
  `ProviderProfileRepository.findByFilter`/`countByFilter` apply the scope's ids and that predicate
  together in the `WHERE` clause and build the `ORDER BY`/pagination clauses via `query-lib`'s
  `SqlFilterBuilder`/`OrderByBuilder`, listing the scope's pinned groups before the caller's own
  order, or after it when the scope says so.
- **Creation channel:** `ProviderProfilePort.recordCreationChannel`/`findCreationChannel` → `ProviderProfileService` → `ProviderProfileRepository`, which writes or reads the `created_via` column directly, outside the entity, so an ordinary save never changes it.
- **Delete:** `delete(id, version)` → `ProviderProfileRepository.delete` runs a real
  `DELETE ... WHERE id = :id AND version = :version`, throwing `StaleWriteException`
  on a stale version — no soft-delete columns, no restore path.

## Schema

Liquibase changelog: `db/provider-profile-changelog/provider-profile-changelog-master.xml`. Table:
`provider_profile` — `actor_id` carries a unique index (at most one profile per actor); it has no
city column at all. Both category and city assignments live in `taxon-spring-boot-starter`'s own
`taxon_assignment` table instead, written by `marketplace-orchestrator`'s
`TaxonAssignmentWriteService` — this starter only reads them, through the predicate
`TaxonPort.categoryAndCityPredicate()` returns, for query-time filtering.

## Dependencies

- `platform-commons` — `ProviderProfilePort`/`ProviderProfileDto`/`ProviderProfileSaveDto`/
  `ProviderProfileFilterDto`/`ProviderProfileSnapshotDto`/`ProviderKind`, plus `TaxonPort`
  (query-time category/city filter resolution only — never a write).
- `query-lib` — the public catalog's filter, sort and pagination clauses.
- `html-sanitizer-lib` — sanitizes and visible-text-length-validates the `about` field, the same
  pattern `advertisement-spring-boot-starter` uses for its own rich-text field.
- No dependency on `taxon-spring-boot-starter` or any other sibling starter (enforced by this
  module's own `enforce-no-starter-to-starter-deps` rule) — category/city-assignment writing is
  composed by `marketplace-orchestrator`'s `TaxonAssignmentWriteService` at the application layer
  instead.
- Spring Boot (`spring-boot-starter`, `spring-boot-starter-data-jdbc`, `spring-boot-liquibase`,
  `spring-boot-starter-validation`), PostgreSQL JDBC driver (runtime).
