# promotion-spring-boot-starter

Auto-configures promotion placements: the reasons for which entries are lifted out of the catalog, with no column on
any domain table.

## What it provides

- Which entries are promoted and for what reason, kept in one table for every entity type.
- Reading the promoted entries of a type, and replacing, adding and removing the entries of one reason.
- **SPI implementation:** `PromotionPlacementPort` (`platform-commons`), consumed by `marketplace-orchestrator`.

## Data flow

A `PromotionPlacementPort` call goes to `PromotionPlacementPortImpl`, then `PromotionPlacementService`, then
`PromotionPlacementRepository`, which reads or writes `promotion_placement`.

## Dependencies

- `platform-commons` — the port, its DTO and the reason enum (`promotion.*`) are this module's own
  contract; `EntityType` (`core.model`) is the generic entity key.
- No Maven dependency on any sibling starter (enforced by this module's own `maven-enforcer-plugin`
  rule) — what makes an entry qualify is decided in `marketplace-orchestrator`, never here.
