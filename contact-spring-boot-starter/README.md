# contact-spring-boot-starter

Auto-configures contact data and reveal analytics for an owning entity.

## What it provides

- One contact row per owning entity: read, saved and deleted.
- Reveals of contacts, recorded and counted per channel for the current month, and removed after the retention window.
- **SPI implementation:** `ContactPort` (`platform-commons`), consumed by `marketplace-orchestrator`.

## Data flow

A `ContactPort` call goes to `ContactPortImpl`, then `ContactService`, then `ContactRepository`:
- `find` reads `contact_info`, `delete` removes from it, `countViewsThisMonth` reads `contact_view` and `contact_info`.
- `save` reads the row of the entity, then writes `contact_info` through `ContactInfoCrudRepository`.
- `recordView` writes a `contact_view` row through `ContactViewCrudRepository`.

The cleanup starts without the port: the scheduler of `ContactAutoConfiguration` → `ContactService.cleanup` →
`ContactRepository` → `contact_view`.

## Dependencies

- `platform-commons` — `ContactPort`/`ContactInfoDto`/`ContactViewCountDto`/`ContactChannel` (`contact.*`) is this
  module's own compile-time contract; from `core` it takes `EntityType`, the generic entity key, and
  `StaleWriteException`.
- No Maven dependency on any sibling starter (enforced by this module's own `maven-enforcer-plugin`
  rule) — resolution stays entity-type/entity-id generic, never a direct call into
  `provider-profile-spring-boot-starter`/`advertisement-spring-boot-starter`.
