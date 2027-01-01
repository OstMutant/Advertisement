# provider-profile-spring-boot-starter

Auto-configures provider profiles: at most one per account, shown on the public Providers catalog.

## What it provides

- One profile per account, created on its first save, with optimistic locking and a real delete.
- Filtered, sorted and paged lists for the catalog, with a category and city restriction, limited and ordered by a
  scope the caller gives.
- Only a privileged actor can turn a profile into a `SUPPORT` one.
- Lookups for account deletion and reference checks, and a predicate that locks a profile inside another module's
  statement.
- How each profile was created (site or API).
- **SPI implementation:** `ProviderProfilePort` (`platform-commons`), consumed by `marketplace-orchestrator`.

## Data flow

A `ProviderProfilePort` call goes to `ProviderProfilePortImpl`, then `ProviderProfileService`, then
`ProviderProfileRepository` for `provider_profile`; a save goes on to `ProviderProfileCrudRepository`. For a list that
carries a category or city, the service first takes the restriction from `TaxonPort`, and the repository applies it
together with the caller's scope.

## Dependencies

- `platform-commons` — `ProviderProfilePort` and its types, and `TaxonPort` for the category and city restriction
  (read only): without the taxon starter a list still works, but one that asks for the restriction fails with
  `OptionalComponentUnavailableException`.
- `query-lib` — the filter, sort and pagination clauses.
- `html-sanitizer-lib` — the `about` text.
- No Maven dependency on any sibling starter (enforced by this module's own `maven-enforcer-plugin` rule).
