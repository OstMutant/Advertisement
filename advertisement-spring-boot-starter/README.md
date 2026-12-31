# advertisement-spring-boot-starter

Auto-configures advertisements: the `advertisement` table and everything done with it.

## What it provides

- Advertisement create, read, update and soft delete with optimistic locking, and restore.
- Filtered, sorted and paged lists, with an optional category and city restriction.
- Sanitizing of the HTML description and a cap on its visible length.
- How each advertisement was created (site or API).
- Scheduled removal of rows soft-deleted past the retention window.
- For account deletion: which accounts still own an advertisement, and clearing their other references.
- **SPI implementation:** `AdvertisementPort` (`platform-commons`), consumed by `marketplace-orchestrator`.

## Data flow

An `AdvertisementPort` call goes to `AdvertisementPortImpl`, then `AdvertisementService`, then
`AdvertisementRepository`, which reads or writes `advertisement`; a save goes on to `AdvertisementCrudRepository`.
For a list that carries a category or city, the service first takes the restriction from `TaxonPort`, and the
repository appends it to its page and count statements.

The cleanup starts without the port: the scheduler of `AdvertisementAutoConfiguration` →
`AdvertisementService.cleanup` → `AdvertisementRepository` → `advertisement`.

## Dependencies

- `platform-commons` — `AdvertisementPort` and its DTOs, `EntityType`, `CleanupProperties`, and `TaxonPort` for the
  category and city restriction: without the taxon starter a list still works, but one that asks for the restriction
  fails with `OptionalComponentUnavailableException`.
- `query-lib` — the filter, sort and pagination clauses.
- `html-sanitizer-lib` — the description.
- No Maven dependency on any sibling starter (enforced by this module's own `maven-enforcer-plugin` rule).
