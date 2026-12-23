# marketplace-orchestrator

The application/BFF composition layer between the two UI-shell adapters (`marketplace-app`'s
Vaadin UI, `marketplace-rest-api`'s external REST API) and the domain starters. Owns cross-domain
use-case orchestration a single starter must not perform itself, and that neither adapter is
allowed to perform directly against multiple domain `*Port`s.

## What it provides

- Composition/lookup services (`org.ost.orchestrator.services`) — one flat package, no per-domain
  sub-packages — for every cross-domain use case: advertisement/provider-profile save+audit+
  attachment-gallery transactions, taxon catalog management, user profile/settings, authorization
  rule composition, sitemap generation, API-key management, shared taxon/actor/attachment
  lookups reused across domains, and promotion: the rules that decide which provider profiles are
  promoted and keep that in step with review changes and deletions, plus the scope and badge data
  every list of provider profiles uses.
- Plain utilities (`org.ost.orchestrator.util`) and the exception types the services throw (`org.ost.orchestrator.exception`).
- Public content caches ([`org.ost.orchestrator.cache`](src/main/java/org/ost/orchestrator/cache)): the Open Graph data
  and the sitemap, told which entity changed after the commit.
- `*Hook` SPI implementations (`org.ost.orchestrator.spi`) that only need domain-port access —
  ones that also need a UI-shell resource (translations, current locale, session state) go through
  a small forwarder SPI declared here and implemented by the adapter that owns the resource (`marketplace-app`, or the REST adapter for the delegated pass) instead, keeping this
  module free of any Vaadin/UI-shell dependency.
- **No SPI/Port implementation of its own** — this module composes results from the domain
  starters' own `*Port`s, it never implements one.

## Key classes

| Class | Role |
|---|---|
| `AdvertisementSaveService`/`ProviderProfileSaveService` | The atomic save/delete transaction per domain — write + taxon assignment + audit capture (+ attachment gallery, advertisement only), one `TransactionTemplate`-bounded unit each; a provider profile's delete also removes its contact info and its feedback. |
| `AuthorizationService` | The single source of truth for ownership/role rules (`canOperate`/`isPrivileged`/`require*`) — both `AccessEvaluator` (`marketplace-app`) and this module's own save/delete services call through it, so a REST caller and a Vaadin user get identical authorization behavior. |
| `TaxonLookupService`/`ActorLookupService`/`TaxonAssignmentWriteService` | Shared read/write collaborators every domain's save path reuses, instead of each domain re-implementing the same `TaxonPort`/`UserPort` calls. |
| `EntityExistenceService` | The one class allowed to hold more than two domain `*Port` `ComponentFactory`s (all five) — pure per-`EntityType` existence-check dispatch with no cross-port composition to extract. |
| `ActorIdentityService` | Resolves and records the issuer and subject pairs of local accounts over a direct `UserIdentityPort`, for the sign-in adapters. |
| `SignInClientLookupService` | Wraps `ComponentFactory<SignInClientPort>` so `marketplace-app` reads who asks for access in a pending authorization, and where it is sent, for its consent page without holding a `*Port`. |
| `ApiKeyManagementService` | Wraps `ComponentFactory<ApiKeyPort>` so neither `marketplace-rest-api` nor `marketplace-app` holds a `*Port` directly; `isAvailable()` lets the UI hide its API keys tab when the starter is absent — same shape as every other `*ReadService`/`*CatalogService` here. |
| `RateLimiterFactory` | Hands out the limiters of the application over the counter of the installed `CounterPort`, else over the memory of the instance, so `marketplace-app` and `marketplace-rest-api` get a limiter without seeing a `*.spi`. |
| `LoginAttemptLimiter` | The one sign-in limit shared by the sign-in page and the REST key issuance, per client address and e-mail. |

## Dependencies

- All eleven domain starters, every one at runtime scope so the compiler never offers a starter class — the one module that pulls every starter jar onto
  the app's runtime classpath, since `marketplace-app` no longer declares them itself. Every access
  still goes through `ComponentFactory<XPort>` against a `platform-commons` interface, never a
  starter's concrete class — this is a Maven-classpath-assembly concern only, enforced at the code
  level by ArchUnit (`marketplace_must_not_import_starter_internals`).
- No direct `JdbcClient`/`*Repository` access of any kind — this module composes domain Ports only,
  enforced by `orchestrator_has_no_persistence_access`.
- No Vaadin dependency — the forwarder-SPI pattern above exists specifically to keep this module a
  legal dependency of both `marketplace-app` and `marketplace-rest-api` without pulling either
  adapter's own concerns in.
