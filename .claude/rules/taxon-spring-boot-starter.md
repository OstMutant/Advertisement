---
paths: ["taxon-spring-boot-starter/**"]
---

## taxon-spring-boot-starter

Auto-configures the Taxonomy domain (categories, tags, classifiers). Active whenever the jar is on the classpath.

Java package root: `org.ost.taxon`

---

## What it owns

What each class does is its class comment; no list of classes is kept here. Before adding a class or looking for
one, print the list from the code:

    bash .claude/nav/scripts/list-classes.sh taxon-spring-boot-starter

Without a shell, search this module's sources for the class comments.

**Autoconfiguration entry point:** `TaxonAutoConfiguration`

---

## Schema

Liquibase changelog: `db/taxon-changelog/master.xml`  
Tables: `taxon`, `taxon_translation`, `taxon_assignment`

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
