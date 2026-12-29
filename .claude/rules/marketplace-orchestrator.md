---
paths: ["marketplace-orchestrator/**"]
---

## marketplace-orchestrator

Application/BFF composition layer between `marketplace-app` (the UI adapter) and the domain
starters. Owns cross-domain use-case orchestration that a domain starter must not perform itself.
`marketplace-app` calls no domain `*Port` itself.

Java package root: `org.ost.orchestrator`

---

## What it owns

Sibling packages, mirroring `marketplace-app`'s own `services`/`spi` split plus `cache`, `config`, `util` and `exception`: composition/
lookup services live in one flat `org.ost.orchestrator.services` (no per-domain sub-packages);
`*Hook` SPI implementations and the forwarder SPIs live in `org.ost.orchestrator.spi`; `org.ost.orchestrator.cache` holds everything about caching public content; `org.ost.orchestrator.config` holds the autoconfiguration and the settings it binds; `org.ost.orchestrator.util` holds plain classes that are not services (no Spring annotation, their instances, if any, are declared in `OrchestratorAutoConfiguration`); `org.ost.orchestrator.exception` holds the exception types that the services of this module throw (plain classes, no Spring annotation).

What each class does is its class comment; no list of classes is kept here. Before adding a class or looking for
one, print the list from the code, with the implementors and users of every interface of `spi`:

    bash .claude/nav/scripts/list-classes.sh marketplace-orchestrator

Without a shell, search this module's sources for the class comments and every module for `implements <Interface>`.

### Forwarder SPI pattern

An orchestrator-owned `*Hook` implementation or service needs a value only an adapter's resource can answer
(translations, the current locale, the HTTP session, live Vaadin UI state, the credential of the request) —
declare a small orchestrator-owned interface in `org.ost.orchestrator.spi` and let the adapter that owns the
resource implement it (`marketplace-app`, or `marketplace-rest-api` for the credential). This is distinct from
a genuine `platform-commons` `*Port`/`*Hook` (e.g. `UserAuthorizationPort`, wrapped by
`AuthorizationService`): a forwarder SPI's caller and implementor are both inside this app (no starter
involved), and it keeps that adapter dependency out of `marketplace-orchestrator` rather than crossing the
starter-optionality boundary.

No forwarder SPI lives in `platform-commons`: all are called only by this module's own Hook
implementations or services, never a starter, and this module is a mandatory, never-optional
dependency of `marketplace-app` — the *Port/*Hook-must-live-in-platform-commons rule exists
specifically for starter optionality, which doesn't apply here. An implementor sits in the package of the class that owns the resource, not necessarily `spi/`; the
adapter may import this module's SPI since it already depends on `marketplace-orchestrator`. Enforced by
`ArchitectureRulesTest.marketplace_app_must_not_depend_on_platform_commons_spi_directly` (bans every
direct `platform-commons` `*.spi` import from `marketplace-app`).
Forwarder implementations are also called from the REST API, so they must not depend on a UI-scoped bean (they get the language from the orchestrator's `CurrentLocaleService`, see `.claude/nav/adr-index.md`'s matching decision).

**Autoconfiguration entry point:** `OrchestratorAutoConfiguration` (`@ComponentScan` over
`org.ost.orchestrator`, since this module is a mandatory, non-optional dependency of
`marketplace-app` rather than a pluggable starter — same `@AutoConfiguration` +
`AutoConfiguration.imports` mechanism every starter uses, chosen for consistency rather than
inventing a second wiring approach for one module).

---

## Key constraints

- **`pom.xml` declares all 11 starter `<dependency>` blocks** (all at `runtime` scope, so the
  compiler never offers a starter class) — this is the one module in the app that
  pulls every starter JAR onto the runtime classpath, since `marketplace-app` does not declare
  them itself (`marketplace-app/pom.xml` depends only on `platform-commons` +
  `marketplace-orchestrator`, so `Module Dependencies`/`Bounded Contexts` show the same converged
  shape — see `.claude/nav/adr-index.md` for the dependency decision). This is a Maven-classpath-assembly
  concern only, not a license to touch starter internals — **no class in this module imports a
  starter's concrete class, ever.** Every domain access still goes through `ComponentFactory<XPort>`
  against a `platform-commons` interface — enforced at the code level (not the Maven level) by
  `ArchitectureRulesTest.marketplace_must_not_import_starter_internals`, which bans importing any
  starter's `util`/`services`/`repository` package regardless of what's on the classpath.
- **≤2 domain `*Port` types per class, via `ComponentFactory` only.** Enforced by
  `ArchitectureRulesTest.orchestrator_classes_depend_on_at_most_two_domain_ports`. Counts only
  `ComponentFactory<XPort>`-wrapped fields — a direct, mandatory `*Port` field (e.g.
  `UserAccountPort` in `UserDeleteService`, injected because `user-spring-boot-starter` is a
  mandatory, non-optional starter of the final app) is a different shape from the optional
  cross-domain composition fan-out this rule guards against, and is not counted. When a use case
  genuinely needs more than 2 optional domain ports, extract the shared parts into a `services.*`
  collaborator (as `TaxonLookupService`/`ActorLookupService`/etc. already do) rather than holding
  every `ComponentFactory<XPort>` directly in one class. **One granted exception:**
  `EntityExistenceService` holds a `ComponentFactory` for each of all 5 of `AdvertisementPort`/`UserPort`/`TaxonPort`/
  `ProviderProfilePort`/`FeedbackPort`, allow-listed by name in the ArchUnit test — its `findExisting()`
  is pure per-`EntityType` dispatch with no cross-port composition to extract, so splitting it into
  five single-port classes plus a coordinator would be ceremony with no cohesion benefit. This is a
  case-by-case exception evaluated on its own merit, not a loosened threshold — a new class that
  exceeds 2 ports still fails the test unless it earns the same explicit allowlist entry.
- **Declares the `ComponentFactory` of every port it consumes.** `OrchestratorAutoConfiguration` holds one
  `@Bean @ConditionalOnMissingBean ComponentFactory<XPort>` per port type a service here injects, so the module
  starts with any optional starter absent; a starter that also declares the same factory changes nothing, the first
  registered wins. A new `ComponentFactory<XPort>` field needs its bean in the same change:
  `ArchitectureRulesTest.component_factory_consumers_declare_their_own_factory` fails otherwise, and
  `OptionalStarterAbsenceTest` (integration tests, level 2) starts the module once per optional starter without it.
- **A write path never looks its target up through a soft read.** A write whose starter is not installed answers 503,
  so the lookup before it takes the port with `ComponentFactory.get()`: the `...ForWrite` method of the service that
  wraps the port (`findByIdForWrite`, `findFeedbackByIdForWrite`, `getSnapshotContentForWrite`,
  `getByEntityIdForWrite`, ...). The plain read answers empty.
- **Feedback not-found errors are `NoSuchElementException`.** The feedback services in this module
  and the feedback starter beneath them report an unknown feedback, reply or profile by throwing
  `NoSuchElementException`, never a feedback-specific type; callers map it to 404.
- **Role rights are decided only in `AuthorizationService`.** No other class of this module, the REST adapter or the application uses
  `UserAuthorizationPort` (`ArchitectureRulesTest.only_authorization_service_asks_the_user_authorization_port`), so a delegated pass cannot
  be given a role past its check. A rule that restricts a role holder (as account deletion does) must refuse a pass itself, because the
  hidden role would otherwise widen it.
- **No persistence access.** Enforced by `ArchitectureRulesTest.orchestrator_has_no_persistence_access`
  — zero imports of `JdbcClient`/`*Repository`/`*CrudRepository` anywhere in this module. Mirrors
  the `*PortImpl`/`*HookImpl` pure-delegation discipline one layer down — this module composes
  results from domain Ports only, never touches SQL directly.
- **Not every cross-domain call moves here.** Query-time filter resolution (e.g.
  `AdvertisementService.resolveTaxonPredicate()`, which obtains the owning starter's category/city
  predicate before the repository appends it to its `WHERE` clause) stays inside the owning
  starter — it's part of executing the query itself, not display composition. `TaxonService`/
  `UserPreferencesService`/`UserService` calling `AuditPort.capture*()` (cross-cutting event
  reporting — a fire-and-forget write with no read-back, no cross-domain decision-making) also
  stays in its starter — this is not the "assemble a read-model from several domains" pattern this
  module exists for. A use case that *reads* another domain's data to decide what to do next — even
  a narrow, scheduled-job-scoped one, e.g. `UserCleanupService`'s retention-purge referential-
  integrity check — is real cross-domain composition and belongs here, not in a starter.
- **Hook implementations that only need domain-port access live here, in their own `spi/`
  package parallel to `services/`; ones that need UI-shell resources go through a forwarder SPI
  instead of pulling `marketplace-app` in as a dependency** — see the "Forwarder SPI pattern"
  section above. `AuditDomainHookImpl`, `CurrentActorHookImpl`, and
  `ActivityEnrichHookImpl` live in `org.ost.orchestrator.spi` — a `*Hook` that dispatches to
  exactly one of several ports per call, based on `EntityType`, is per-branch pure delegation, not
  the simultaneous-composition shape the ≤2-port rule targets, so this module is still the natural
  home even though the package is separate from `services/`. `ActivityEnrichHookImpl`'s real
  collaborator, `AdvertisementAuditEnrichService`, does real category/city/`AdKind` diff-label
  resolution, not a single-value lookup — but only the UI-shell-touching calls go through
  `CurrentLocaleService`/`UiLabelHook`, so it splits the same way the narrower Hooks do: the pure-data
  majority (change-merging, field resolution) stays a `marketplace-orchestrator` service (see `.claude/nav/adr-index.md`).
- **UI presence-guards also route through the orchestrator.** For literal BFF purity — zero direct
  `*Port` reference of any kind in marketplace-app — even a presence-only check (e.g. "is the
  attachment starter on the classpath, to decide whether to render a gallery button") goes through
  an orchestrator service's own `isAvailable()` method rather than a local `ComponentFactory<XPort>`
  field. `AdvertisementReadService`/`TaxonCatalogService`/`AttachmentMediaService`/`AuditQueryService`
  each expose `isAvailable()` for exactly this.
- **Zero direct `*Port`/`*Hook` references remain in marketplace-app**. Authorization/
  ownership checks (`isAdmin`/`isModerator`/`isOwner`), called on nearly every render across the
  whole UI, live in the orchestrator because a REST caller has no `AccessEvaluator` to reach.
  `AccessEvaluator` (`services/security/`) depends on `AuthorizationService` (a thin wrapper over the same
  direct, mandatory `UserAuthorizationPort` field, just relocated). Every other `User*Port` usage
  in marketplace-app (search/filter, registration, locale, settings, pagination) routes through
  `UserProfileService`/`ActorLookupService`, same as `AccessEvaluator` now does via
  `AuthorizationService` — no remaining exception.
- **A write that changes what visitors are served reports it.** A service that writes an advertisement, its
  gallery, a provider profile or a user's profile calls `PublicContentCacheInvalidator.changed(...)` and knows no
  cache.
- **Single-line text is stripped before the port.** A name, a title, a label and a pasted video address go through
  `TextNormalizationUtil`; a password, multi-line text, the e-mail address and a field with a strict pattern stay
  as typed.
