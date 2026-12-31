# taxon-spring-boot-starter

Auto-configures the taxonomy: the category and city catalog, and the assignment of its entries to entities of other
domains.

## What it provides

- Catalog entries with names and descriptions per locale: create, update, soft delete, restore, sorted and paged
  lists.
- One assignment mechanism for any entity type, with usage counts.
- A category and city restriction that another domain appends to its own statement.
- **SPI implementation:** `TaxonPort` (`platform-commons`), consumed by `marketplace-orchestrator`,
  `advertisement-spring-boot-starter` and `provider-profile-spring-boot-starter`.

## Data flow

A `TaxonPort` call goes to `DefaultTaxonPort`, which calls `TaxonService` for the catalog and
`TaxonAssignmentService` for assignments, and builds the localised DTOs from what they return.

- A catalog write goes through `TaxonRepository` (a plain save goes on to `TaxonCrudRepository`) to `taxon`; create
  and update also write `taxon_translation` through `TaxonTranslationRepository`. The change is then recorded through
  `AuditPort` when the actor is known.
- An assignment write checks the ids and types in `TaxonRepository`, then goes to `TaxonAssignmentRepository` and
  `taxon_assignment`.
- The category and city restriction is built by `TaxonAssignmentRepository` and not run here.

## Dependencies

- `platform-commons` — `TaxonPort` and its types, `EntityType`, and `AuditPort` (without the audit starter a write is
  not recorded).
- `query-lib` — the clauses of the catalog lists.
- PostgreSQL ICU collations `uk-x-icu` and `und-x-icu` — the name sort of a list needs them; the `postgres` image of
  the repo-root [`.env`](../.env) has them, a managed database has to be checked for them.
- No Maven dependency on any sibling starter (enforced by this module's own `maven-enforcer-plugin` rule).
