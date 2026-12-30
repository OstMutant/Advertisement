# platform-commons

The shared kernel — cross-module contracts (`*Port`/`*Hook` SPIs, DTOs, domain enums) every
starter and `marketplace-app`/`marketplace-orchestrator` compile against, with zero dependency on
any of them. No business logic lives here — only the shapes other modules agree to and the few small utilities several of them share.

## What it provides

The contracts of every domain, one package per domain under `org.ost.platform`, and in `core` the types shared by all of them.

## Package structure

A domain package is split by the role of its types: `<domain>.spi` (the `*Port` and `*Hook` interfaces modules call
each other through), `<domain>.dto` (data carriers crossing module boundaries) and `<domain>.model` (narrow domain value
types, enums, exceptions and constants); a domain has only the ones it needs. `audit.api` (the contract the snapshot
classes implement) and `attachment.util` (a shared utility) are further sub-packages, and `counter` keeps its types
beside its `spi`. This split, not a single flat package per domain, lets a consumer depend on just the DTO shapes without
pulling in SPI contracts it doesn't need.

## Dependencies

- None on any sibling `org.ost.*` module — this is the one module every starter,
  `marketplace-orchestrator`, and `marketplace-app` can safely depend on without risking a cycle.
- Jackson (`jackson-annotations`/`jackson-databind`), `jakarta.validation-api`, Lombok (optional),
  `spring-data-commons` — DTO serialization/validation/paging types; Caffeine for
  `InMemoryCounter`; `spring-boot-autoconfigure` in `provided` scope, only for
  `CleanupProperties`' `@ConfigurationProperties` binding. Never a Spring Boot starter dependency,
  since this module is never itself autoconfigured.
