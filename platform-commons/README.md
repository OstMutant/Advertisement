# platform-commons

The shared kernel — cross-module contracts (`*Port`/`*Hook` SPIs, DTOs, domain enums) every
starter and `marketplace-app`/`marketplace-orchestrator` compile against, with zero dependency on
any of them. No business logic lives here — only the shapes other modules agree to and the few small utilities several of them share.

## What it provides

- **`core.*`** — cross-cutting types shared by every module: `ComponentFactory` (top-level) and the
  `OptionalComponentUnavailableException` it throws when an optional component is not installed,
  `RateLimiter` and `RateLimitDefinition` (named limits over a counter),
  `RateLimitSwitch` (the property that switches the database counters of the limits on),
  `AuthServerSessionKeys` (the session attribute of the sign-in server's own login session),
  `AuthServerClients` (the id of the site's own client of the sign-in server),
  `AuthServerAddresses` (the paths of the sign-in server and of the protected resource),
  `AuthServerScopes` (the scopes the sign-in server grants that other modules decide by),
  `AuthServerSwitch` (the property that switches the sign-in server on),
  `AuthServerParameters` (request parameter names the server and the site agree on),
  `core.model` (`ActionType`, `ChangeEntry`, `CreationChannel`, `EntityRef`, `EntityType`, `SqlColumn`, `SqlPredicate`,
  `SupportedLocales`), `core.config`
  (`CleanupProperties`), `core.spi` (`CurrentActorHook`), `core.validation` (`ValidRange`).
- **`counter.*`** — `Counter` and `CounterDefinition` (a named counter with a window), `InMemoryCounter` (the fallback that counts in the memory of the instance), `counter.spi` (`CounterPort`).
- **`audit.*`** — the audit subsystem's contracts: `audit.api` (`AuditableSnapshot`), `audit.dto`
  (`AuditActivityItemDto`, `AuditSnapshotContentDto`, `AuditTimelineItemDto`,
  `AuditTimelineFilterDto`), `audit.spi` (`AuditPort`, `AuditDomainHook`,
  `AuditActivityEnrichHook`).
- **`attachment.*`** — `attachment.spi` (`AttachmentPort`, `AttachmentAuditPort`), `attachment.dto`
  (`AttachmentMediaSummaryDto`, `AttachmentItemDto`, `TempAttachmentDto`), `attachment.model`
  (`AttachmentMediaContentType`, `AttachmentAllowedContentTypes`), `attachment.util`
  (`YoutubeUtil`).
- **`user.*`** — `user.spi` (`UserPort`/`UserAccountPort`/`UserAuthorizationPort`/
  `UserPreferencesPort`/`UserIdentityPort` — one logical domain split across narrow interfaces, plus
  `UserSettingsChangedHook`), `user.dto` (`UserDto`, `UserFilterDto`,
  `UserProfileDto`, `UserSettingsDto`, `UserSnapshotDto`, `SettingsSnapshotDto`, `SignUpDto`),
  `user.model` (`Role`, `EmailAddress`, `PageSizeLimits`).
- **`apikey.*`** — `apikey.spi` (`ApiKeyPort`), `apikey.dto` (`ApiKeySummaryDto`), `apikey.model`
  (`ApiKeyAlreadyRevokedException`).
- **`auth.*`** — `auth.spi` (`SignInClientPort`, who asks for access in a pending authorization and where it is sent, for the consent page),
  `auth.dto` (`SignInClientDto`).
- **`advertisement.*`** — `advertisement.spi` (`AdvertisementPort`), `advertisement.dto`
  (`AdvertisementInfoDto`, `AdvertisementFilterDto`, `AdvertisementSaveDto`,
  `AdvertisementSnapshotDto`), `advertisement.model` (`AdKind`).
- **`taxon.*`** — `taxon.spi` (`TaxonPort`), `taxon.dto` (`TaxonDto`, `TaxonTranslationDto`,
  `TaxonSnapshotDto`), `taxon.model` (`TaxonType`).
- **`providerprofile.*`** — `providerprofile.spi` (`ProviderProfilePort`), `providerprofile.dto`
  (`ProviderProfileDto`, `ProviderProfileSaveDto`, `ProviderProfileFilterDto`,
  `ProviderProfileScope`, `ProviderProfileSnapshotDto`), `providerprofile.model` (`ProviderKind`).

## Package structure

Domain packages follow a three-way split: `<domain>.spi` (interfaces a starter
implements and `marketplace-orchestrator`/`marketplace-app` call through), `<domain>.dto`
(request/response/snapshot records crossing module boundaries), `<domain>.model` (narrow domain enums, exceptions and constants; `audit` has none); `audit.api` (marker interfaces) and `attachment.util` (a shared utility) are the two extra
sub-packages. This split — not a single flat package per domain — is what lets a consumer depend on just
the DTO shapes without pulling in SPI contracts it doesn't need, and is why `platform-commons`
itself carries no Spring Boot starter dependency: it's pure contracts, auto-configured nowhere.

## Dependencies

- None on any sibling `org.ost.*` module — this is the one module every starter,
  `marketplace-orchestrator`, and `marketplace-app` can safely depend on without risking a cycle.
- Jackson (`jackson-annotations`/`jackson-databind`), `jakarta.validation-api`, Lombok (optional),
  `spring-data-commons` — DTO serialization/validation/paging types; Caffeine for
  `InMemoryCounter`; `spring-boot-autoconfigure` in `provided` scope, only for
  `CleanupProperties`' `@ConfigurationProperties` binding. Never a Spring Boot starter dependency,
  since this module is never itself autoconfigured.
