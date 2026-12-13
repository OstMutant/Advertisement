---
paths: ["taxon-spring-boot-starter/**"]
---

## taxon-spring-boot-starter

Auto-configures the Taxonomy domain (categories, tags, classifiers). Active whenever the jar is on the classpath.

Java package root: `org.ost.taxon`

---

## What it owns

- `Taxon` entity + `TaxonCrudRepository` + `TaxonRepository` — soft-deletable taxonomy entries
- `TaxonTranslation` entity + `TaxonTranslationRepository` — locale-keyed translations per taxon
- `TaxonAssignment` entity + `TaxonAssignmentRepository` — many-to-many: (entity_type, entity_id) → taxon_id
- `TaxonService` — CRUD taxon entries, soft-delete/restore, translation management; `update` and `restore` throw `NoSuchElementException` for an unknown taxon, `update` throws `TaxonDeletedException` (platform-commons) for a soft-deleted one, `restore` throws `TaxonNotDeletedException` (platform-commons) for one that is not deleted, and `softDelete` throws `StaleWriteException` for a stale version or an already deleted taxon
- `TaxonAssignmentService` — assign/unassign taxons to entities, batched lookup, usage counts; `replaceAssignments` takes the ids per `TaxonType` and, before writing, refuses an unknown taxon id and an id of another type than listed with `IllegalArgumentException`
- `DefaultTaxonPort` — implements `TaxonPort`; coordinates TaxonService + TaxonAssignmentService
- `TaxonTranslationData` — internal record for passing translation data to services
- `TaxonProperties` — configuration properties (defaultLocale)

**Autoconfiguration entry point:** `TaxonAutoConfiguration`

---

## Schema

Liquibase changelog: `db/taxon-changelog/master.xml`  
Tables: `taxon`, `taxon_translation`, `taxon_assignment`

- `taxon` — core entry: type (VARCHAR), optional stable code, deleted_at/deleted_by for soft-delete, `version` (optimistic locking via `@Version`, see `.claude/nav/adr-index.md`)
- `taxon_translation` — PK: (taxon_id, locale), stores name + description per locale
- `taxon_assignment` — PK: (entity_type, entity_id, taxon_id), records which entities carry which taxons

Partial unique index: `uidx_taxon_type_code ON taxon (type, code) WHERE code IS NOT NULL` — only enforced for named entries.

---

## Key constraints

- UI (`AbstractTaxonManagementView`, `CategoryManagementView`, `CityManagementView`, `AbstractTaxonOverlay`, `CategoryOverlay`, `CityOverlay`, `TaxonManagementOverlay`) lives in `marketplace-app`.
- `TaxonPort` lives in `platform-commons` (`org.ost.platform.taxon.spi`).
- `TaxonType` enum lives in `platform-commons` (`org.ost.platform.taxon.model`). Adding a new type is a release-level change requiring UI, audit translations, and seed entries.
- `@EnableJdbcRepositories(basePackages = "org.ost.taxon.repository")` declared in `TaxonAutoConfiguration`.
- `DefaultTaxonPort` is a coordination layer, not pure delegation — it resolves translations, filters active records, and builds DTOs. Business logic stays in `TaxonService` and `TaxonAssignmentService`.
- No audit hook: `TaxonAssignmentService.replaceAssignments()` is invoked only from an advertisement
  save or delete, which already produce their own audit snapshot. Category-name display in audit
  diffs is handled by `AdvertisementAuditEnrichService` (`marketplace-orchestrator`) resolving raw
  taxon ids via `TaxonPort.findByIds()` at read time — see `.claude/nav/adr-index.md`.
- `Taxon.version` (`@Version`) enforces optimistic locking on `save()` and `softDelete()`.
  `TaxonService.update()` must always forward the caller-supplied `version` when rebuilding the
  entity via `Builder` — never re-derive it from the `existing` row fetched in the same method,
  or the check silently stops detecting conflicts. See `.claude/nav/adr-index.md`.
- `TaxonRepository.findByIds()` returns soft-deleted rows too (no `deleted_at` filter) — its only
  caller, `DefaultTaxonPort.indexById()`, needs deleted taxons visible so `getForEntity()` can
  surface them (struck-through via `TaxonDto.deleted` in the advertisement view overlay) and the
  port-level `findByIds()` can resolve their real name for audit-diff rendering instead of a bare
  id. Any *new* caller of `findByIds()`/`indexById()` must pass its own `activeOnly` filtering
  intent explicitly — see `.claude/nav/adr-index.md`.
- The text `TaxonAssignmentRepository.categoryAndCityPredicate` builds runs inside other modules'
  statements: its aliases (`_tac`, `_tay`) and parameters (`_taxon*`) follow the `SqlPredicate` naming
  rule, and a change to `taxon_assignment` must keep it valid (pinned by `TaxonCategoryAndCityPredicateTest`).
- A name sort in `TaxonRepository` takes its ICU collation from a fixed map in the code, keyed by the language of the requested locale; the locale text is only ever a bound parameter, never part of the SQL, and a database without the collations fails that sort (the requirement itself is listed in the module README).
