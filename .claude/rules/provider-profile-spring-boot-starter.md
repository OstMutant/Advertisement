---
paths: ["provider-profile-spring-boot-starter/**"]
---

## provider-profile-spring-boot-starter

Auto-configures the Provider Profile domain. Active whenever the jar is on the classpath.

Java package root: `org.ost.provider`

---

## What it owns

What each class does is its class comment; no list of classes is kept here. Before adding a class or looking for
one, print the list from the code:

    bash .claude/nav/scripts/list-classes.sh provider-profile-spring-boot-starter

Without a shell, search this module's sources for the class comments.

**Autoconfiguration entry point:** `ProviderProfileAutoConfiguration`

---

## Schema

Liquibase changelog: `db/provider-profile-changelog/provider-profile-changelog-master.xml`
Tables: `provider_profile`

---

## Key constraints

- `ProviderProfilePort` lives in `platform-commons`.
- The list and its count take a `ProviderProfileScope` from the caller: ids to limit the list to and
  groups of ids to list before (or after) everything else. The starter never learns why; the scope is
  merged with the category/city filter ids by intersection, and the filter's `promoted` field is ignored
  by the SQL filter (the orchestrator resolves it).
- `@EnableJdbcRepositories(basePackages = "org.ost.provider.repository")` declared in
  `ProviderProfileAutoConfiguration`.
- `ProviderProfilePortImpl` is pure delegation — no business logic inside the port.
- This starter fills no display field of `ProviderProfileDto`; a new one is added to
  `ProviderProfileDisplayEnrichmentService` in `marketplace-orchestrator`, not here.
- `provider_profile.kind` is `NOT NULL` — the row is created **lazily**, only on first "become a
  provider" save, never eagerly at registration (unlike `advertisement`, there is no "every actor
  gets one" concept). `provider_profile.actor_id` has a unique index — at most one profile per
  actor.
- A provider has exactly one city (`ProviderProfileDto.cityTaxonId`/`cityName` are plain scalars,
  not a list), but the city is stored as a `taxon_assignment` row (`TaxonType.CITY`), the same
  mechanism `categoryIds` already uses — not a scalar column on `provider_profile` — matching how
  `advertisement`'s own city is already stored. `marketplace-orchestrator`'s `ProviderProfileSaveService`
  passes the category-id set and the single city id to `TaxonAssignmentWriteService.replace`, which
  lists them under their own types in one `TaxonPort.replaceAssignments()` call, since that call
  diff-replaces every taxon type for the entity at once. See `.claude/nav/adr-index.md`.
- `delete()` is a **real `DELETE`**, not a soft-delete — no `deleted_at`/`deleted_by` columns, no
  "restore" concept for provider status.
- `ProviderProfileService.save(dto, targetUserId, actingUserId, actingUserIsPrivileged)` takes two
  distinct identity parameters: `targetUserId` is whose profile this is (the row's `actor_id` on
  create), `actingUserId` is who is performing the save (audit purposes only) — they differ
  whenever an administrator edits another user's profile via the account overlay's Users-grid
  entry path. `actingUserIsPrivileged` gates `kind == SUPPORT` (a profile that is already SUPPORT may be saved by its owner) — the one authorization-shaped rule
  this starter enforces server-side, a deliberate exception to the "authorization lives in
  `marketplace-orchestrator`'s `AuthorizationService`" convention. See `.claude/nav/adr-index.md`.
- `findOwnerIds()` blocks user purge while a profile exists (mirrors `AdvertisementPort`'s
  `created_by` protection) — no `clearActorReferences()`, since there are no nullable
  actor-reference columns on this table to null.
- `marketplace-orchestrator`'s `ProviderProfileSaveService` — not this starter's own service —
  writes category/city assignments via `TaxonAssignmentWriteService` and captures audit via
  `AuditPort`, mirroring the Advertisement domain's own `AdvertisementSaveService` save path
  exactly. This starter's `ProviderProfileService` only resolves query-time category/city filters
  (read-only) via `TaxonPort`.
- `ProviderProfilePort.existsPredicate(SqlColumn)` returns a locking existence predicate (`FOR SHARE`) that other modules append to their own statements, so a row written for a profile cannot survive that profile's delete.
