# taxon-spring-boot-starter — Decisions

---

## ADR-007: Taxon names are ordered by ICU collations chosen from a fixed list, along the same fallback chain as the shown name

**Status:** Accepted

**Applied:** 2

**Context:** A page of taxons sorted by name showed names in the locale of the user while the order came from the English name alone. The database default collation does not fix it: the `postgres:18-alpine` image (musl) orders Cyrillic by code point, so `Є`, `І`, `Ї` come before `А` and `Ґ` after `Я` (checked on the image of `.env`). The shown name already falls back from the requested language to the default language and then to any translation.

**Decision:** `TaxonRepository` orders a sort by name in SQL along the same fallback chain, lower-cased, with the ICU collation of the requested language: `uk-x-icu` for Ukrainian and the root collation `und-x-icu` for any other language. The collation name comes from a fixed map in the code, never from the locale text, which is only a bound parameter. The database must provide the collations: the image of `.env` does, a managed database has to be checked. The chain exists twice, in Java for the shown name and in SQL for the order, and an integration test keeps them equal.

**Consequences:** A new supported language with its own alphabet needs one entry in the map; a database without the collations fails the name sort; the choice of the production database has this prerequisite.

**Rejected alternatives:** the database default collation (misorders `Є І Ї Ґ`); sorting in Java after loading the rows (breaks paging); keeping the order by the English name (the order does not match the shown names).

---

## ADR-006: Category and city filter is a Taxon-built SQL predicate the owner splices into its own statement

**Status:** Accepted

**Applied:** 1

**Also affects:** advertisement-spring-boot-starter, provider-profile-spring-boot-starter, platform-commons

**Context:** The id-set flow carries an id set of unbounded size through Java, twice per list page: at 241,000 matching rows one page costs about 0.9-1.1 s on the server before the JDBC transfer, and the trigger the earlier decision named for revisiting (a category above 10,000 ids) is reached. The revisit options it named were a starter-owned JOIN helper or a pre-computed mapping; a predicate built by the owner is the first. Measured on PostgreSQL 18 with 1,000,000 advertisements and 2,581,390 assignments (page plus count, median of five rounds, ms, per list page): 241k matching 336 against 838 for today's flow, 66k 257 against 345, 31k 273 against 281; selective filters get slower without a covering index (6.3k 262 against 117) and mostly faster with it (6.3k 35 against 95; 3k stays slower, 127 against 48). The JOIN form of the distinct ids is 2.5 to 5 times slower on the big filters (1694 against 383 ms at 241k).

**Decision:** The owner of the rule 3 data builds the predicate. A reference to another module's entity is an opaque id; a filter over another module's data whose result is bounded (a page of ids, promotion placements, a user's selection) stays an id set or a bulk lookup through the Port; a filter whose result can match an unbounded number of rows is a predicate built by the owning module. `TaxonPort.categoryAndCityPredicate(entityType, entityId, categoryIds, cityTaxonId)` returns `Optional<SqlPredicate>`; Taxon writes the whole `EXISTS` on `taxon_assignment` (aliases `_tac`, `_tay`, parameters `_taxon*`); the consumer passes its own `SqlColumn` and splices the result into its page and count statements. Empty when neither filter is requested or Taxon is absent (the list is then unfiltered, as before); a present but empty category set matches nothing. `SqlColumn` and `SqlPredicate` are plain value objects in `platform-commons` `core.model` that carry only derivations of their own fields; only first-party starter repositories construct a predicate. A covering index `(taxon_id, entity_type, entity_id)` replaces the `taxon_id` index (usage-count full scan +24% on PostgreSQL 18). A consumer writes no foreign table or column name, so the decision about raw cross-starter joins stands unchanged.

**Consequences:** Removing Taxon leaves no Taxon name in a consumer; a Taxon schema change is caught by Taxon's own contract test run against PostgreSQL; the early "empty set" returns and the Java intersection of the profile service go. The deployment assumption is one database and a role that may read `taxon_assignment`; splitting databases or roles would end the approach.

**Rejected alternatives:** a relation table owned by the consumer (leaves Taxon ids behind after Taxon is removed), a database function (adds a database object for no gain), keeping the id set (fails the filter-in-database goal at scale), the JOIN of the distinct ids (slower on the big filters).

---

## ADR-001: Filter resolves through `Set<Long>`, not SQL JOIN
**Status:** Superseded by ADR-006

**Applied:** 2

**Context:** Advertisement filtering by category requires joining `taxon_assignment` to
`advertisement`. A direct JOIN would couple `AdvertisementRepository` SQL to `taxon_assignment`
table — a starter-owned table that the marketplace module must not reference directly.

**Decision:** `TaxonPort.findEntityIdsWithAnyTaxon(entityType, taxonIds)` returns a `Set<Long>`
of matching entity ids. `AdvertisementRepository.findByFilter()`/`.countByFilter()` accept this
set as the `allowedIds` parameter (corrected 2026-07-13 — written as `advertisementIds` originally;
verified the actual parameter name in `AdvertisementRepository.java`) — no SQL JOIN between
marketplace tables and starter tables.

**Consequences:** Any new filtering that involves taxon data must follow the same pattern —
resolve to a `Set<Long>` of entity ids first, then hand off to the caller's existing id-restriction clause.
`AdvertisementRepository` SQL remains valid even if the taxon starter is absent from the classpath.

**Trigger to revisit:** If a single category routinely resolves to >10k advertisement ids in
production, consider a starter-owned JOIN helper or a pre-computed materialised mapping (note,
2026-07-13: no `WARN` log for this threshold currently exists in `AdvertisementService` — this
trigger is not yet instrumented; add the log if/when this is actually revisited, don't assume it's
already firing).

---

## ADR-002: DefaultTaxonPort is a coordination layer, not pure delegation
**Status:** Accepted (done 2026-06-26)

**Applied:** 1

**Verified:** 2026-11-15

**Context:** `TaxonPort` methods return `TaxonDto` with translated names. The translation resolution
requires: (1) loading taxon entries, (2) loading translations in the requested locale, (3) falling
back to `TaxonProperties.defaultLocale` when no translation exists for the requested locale.
This three-step process cannot live in a single `*Service` call without exposing internals.

**Decision:** `DefaultTaxonPort` is permitted to contain coordination logic — locale fallback chain,
DTO assembly from service results — while keeping all persistence logic in `TaxonService` and
`TaxonAssignmentService`. This is explicitly documented as an exception to the "pure delegation"
rule for `*PortImpl` classes (see [`taxon-spring-boot-starter.md`](../.claude/rules/taxon-spring-boot-starter.md)).

**Consequences:** `DefaultTaxonPort` is annotated `@Service` (not `@Component`) because it holds
business coordination logic. Logic that belongs only in persistence (SQL, sorting, filtering) stays
in the repository and services.

---

## ADR-003: TaxonType enum is a closed set in platform-commons
**Status:** Accepted

**Changed:** 2026-07-25

**Context:** Taxon types (`CATEGORY`, `CITY`) drive which taxon management tabs appear in
the UI and which audit translation keys are used. If a new type were added without updating these
concerns, the app would behave incorrectly at runtime. Taxon entries of every type are created
through the running admin UI (`TaxonPort.create()`); no Liquibase changeset seeds them.

**Decision:** `TaxonType` enum lives in `platform-commons/taxon.model`. Currently contains
`CATEGORY` and `CITY`. Adding a new type is a release-level change requiring: (1) a new management
tab in `ReferenceDataView` with its own view and overlay class set on the shared abstract bases (the
overlays are `@UIScope` singletons, so two simultaneous tabs need two distinct bean instances),
(2) new i18n keys in `I18nKey`, (3) audit translation coverage.

**Consequences:** `TaxonType` must never be added to as a "quick hack". Each addition must be
tracked via an ADR entry here.

**History:**
- 2026-07-25: was `CATEGORY` as the only value, with a Liquibase seed entry required per new type; now `CATEGORY` and `CITY`, with no seed entry required and a separate view/overlay class set per type; reason: no seed changeset exists for any type, and a `@UIScope` overlay singleton cannot serve two simultaneous tabs

---

## ADR-004: TaxonAuditHook fires per assignment change, not per batch
**Status:** Superseded 2026-07-17 — `TaxonAuditHook` removed entirely

**Context:** `TaxonAssignmentService.replaceAssignments()` processes a diff between old and new
assignment sets. The diff may add N items and remove M items in a single call.

**Original decision (no longer in effect):** `TaxonAuditHook.onAssignmentChanged()` was called once
per individual add/remove operation inside the diff loop — not once per batch. This produced one
`audit_log` row per taxon assignment change, giving fine-grained history.

**Why superseded:** `TaxonAuditHook` never gained an implementation, and both of its call sites
(both routed through an advertisement save or delete) already sit inside a flow that produces its
own audit snapshot covering the same net information. The per-change firing granularity this ADR
designed for was never actually consumed by anything. Removed rather than implemented — see
`.claude/nav/adr-index.md` for the related audit-snapshot-coverage decisions.
`TaxonAssignmentService.replaceAssignments()` still computes the same add/remove diff internally
(needed for the `INSERT`/`DELETE` statements themselves) — only the per-item hook call was removed.

---

## ADR-005: `TaxonRepository.findByIds()` now returns soft-deleted rows too
**Status:** Accepted (done 2026-07-21)

**Context:** A prior change originally added a `deleted_at IS NULL` filter to `findByIds()` to
match every other query in the class. This had a real, unintended side effect: `DefaultTaxonPort`'s
only caller of this method — `indexById()`, feeding both `getForEntity()` (advertisement view
overlay's category chips) and the port-level `findByIds()` (used by `AdvertisementEnrichService`
to resolve category names in audit diffs) — could never see a soft-deleted category at all. In
practice this meant: (1) a category soft-deleted while still assigned to an advertisement silently
vanished from that advertisement's view overlay instead of showing struck-through, and (2) audit
diffs referencing that category rendered a bare numeric id instead of its name, since the name
could never be resolved (verified directly: the SQL filter, not a resolution failure elsewhere, was
the root cause).

**Decision:** Removed `AND deleted_at IS NULL` from `TaxonRepository.findByIds()`'s SQL. The
existing `activeOnly` boolean already threaded through `DefaultTaxonPort.resolveDtos()`/
`buildDtoIndex()` now does real work instead of being permanently moot: `getForEntity()` passes
`false` (deleted categories now surface, tagged via `TaxonDto.deleted`, so the UI can render them
struck-through); every other caller (`getForEntities()`, `getAllByType()`, the port-level
`findByIds()`) is unaffected in net behavior — `getForEntities()`/`getForEntity()` bulk-listing
callers still pass/effectively resolve to active-only where that was already the case, and the
port-level `findByIds()` already passed `activeOnly=false`, so it now correctly resolves
soft-deleted taxon names instead of silently omitting them from the result map.

**Consequences:** Any *new* caller of `TaxonRepository.findByIds()` (directly or via
`DefaultTaxonPort.indexById()`) must explicitly decide and pass its own `activeOnly` filtering
intent — the method itself is now a plain by-id lookup with no built-in soft-delete exclusion.
`TaxonRepositoryTest.findByIds_excludesSoftDeletedRows` was rewritten to
`findByIds_includesSoftDeletedRows`, asserting the new contract.
