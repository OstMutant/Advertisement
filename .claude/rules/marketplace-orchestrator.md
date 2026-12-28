---
paths: ["marketplace-orchestrator/**"]
---

## marketplace-orchestrator

Application/BFF composition layer between `marketplace-app` (the UI adapter) and the domain
starters. Owns cross-domain use-case orchestration that a domain starter must not perform itself
and that `marketplace-app` must not perform directly against multiple domain Ports.

Java package root: `org.ost.orchestrator`

---

## What it owns

Sibling packages, mirroring `marketplace-app`'s own `services`/`spi` split plus `cache`, `config`, `util` and `exception`: composition/
lookup services live in one flat `org.ost.orchestrator.services` (no per-domain sub-packages);
`*Hook` SPI implementations live in `org.ost.orchestrator.spi`, listed separately below; `org.ost.orchestrator.cache` holds everything about caching public content; `org.ost.orchestrator.config` holds the autoconfiguration and the settings it binds; `org.ost.orchestrator.util` holds plain classes that are not services (no Spring annotation, their instances, if any, are declared in `OrchestratorAutoConfiguration`); `org.ost.orchestrator.exception` holds the exception types that the services of this module throw (plain classes, no Spring annotation).

- `TaxonLookupService` / `ActorLookupService` — shared read-only lookups (`TaxonPort`/`UserPort`),
  reused by every domain's own display-enrichment step. Return raw `TaxonDto`/`UserDto` data —
  domain-specific field mapping stays in the calling class.
- `TaxonAssignmentWriteService` — shared `TaxonPort.replaceAssignments()` write, reused by every
  domain's save/delete path: `replace(entityType, entityId, categoryIds, cityId)` lists the categories
  and the nullable single city each under its own `TaxonType` in one call (the port diff-replaces every
  taxon type for the entity at once and refuses an id of another type than listed), and `clear` lists
  none; used by both `AdvertisementSaveService` and `ProviderProfileSaveService`.
- `CategoryAndCitySplit` (package-private record) — splits one entity's assigned-taxon list into
  category ids/names and its first assigned city, shared by `AdvertisementDisplayEnrichmentService`
  and `ProviderProfileDisplayEnrichmentService`'s own `applyCategoryAndCityData`, since both domains
  fold the exact same `TaxonType.CATEGORY`/`TaxonType.CITY` split into their own DTO's builder.
- `AttachmentSnapshotReaderService` / `AttachmentSoftDeleteService` — shared read-only snapshot
  lookup, soft-delete-cascade write and its undo by deletion moment against `AttachmentPort`.
- `AdvertisementDisplayEnrichmentService` — assembles `AdvertisementInfoDto`'s display-only fields
  (category/city names, author name/email, media summary) from Taxon/User/Attachment.
- `AdvertisementSaveService` — the atomic save/delete transaction for an advertisement: write +
  category/city assignment + attachment gallery commit + audit capture, all in one
  `TransactionTemplate`-bounded unit.
- `AssistantWriteLimits` — the daily limits on advertisements and on provider profiles that a delegated pass creates and
  deletes, per account (`AssistantLimitProperties`); `AdvertisementSaveService` counts a creation before the gallery
  commit, so a refusal leaves no moved files, and a deletion only after it succeeded. Any other caller is never counted.
- `CreationChannelService` — records at creation whether an advertisement or provider profile came through the REST API or the site, and answers that only to an administrator or a moderator; the two save services call it for a new entry only.
- `AdvertisementRestoreService` — brings a deleted advertisement back in one transaction, for a moderator or an administrator only: the row, the photos deleted with it, and the categories and city of the clicked deletion entry; refused when the history has a newer entry or the owner's account is deleted.
- `AdvertisementAuditEnrichService` — resolves raw category/city taxon ids and `AdKind` into
  display labels for audit timeline/activity diffs, and merges in attachment-domain media
  changes. The 2 i18n-touching lookups (locale, `AdKind` label) go through the
  `CurrentLocaleService`/`UiLabelHook` pair (see "Hook implementations" below) instead
  of a direct `LocaleProvider`/`I18nService` dependency.
- `ProviderProfileDisplayEnrichmentService` — the ProviderProfile equivalent of the Advertisement
  enrichment service (category/city/actor, plus the promotion badge fields through
  `enrichWithPromotion` — no attachments).
- `ProviderProfileSaveService` — the ProviderProfile equivalent of `AdvertisementSaveService`:
  write + category/city assignment (via `TaxonAssignmentWriteService`) + audit capture, one `TransactionTemplate`-bounded unit.
  `save(dto, targetUserId, actorId)` takes
  two distinct identity parameters — `targetUserId` (whose profile this is, forwarded to
  `ProviderProfilePort.save()` as the row owner; it names the owner only for a create, while an edit is authorized against the existing profile's real owner) and `actorId` (who performed the save, audit-only)
  — since an administrator editing another user's profile makes the two diverge. No attachment
  gallery step (unlike Advertisement) — provider profiles carry no media. `delete` also clears the
  profile's contact info and its reviews, replies and rating summary (`FeedbackAccessService`) in the same transaction.
- `AdvertisementOwnerProfileLookupService` — resolves an advertisement's owner's provider profile
  id (`AdvertisementPort` + `ProviderProfilePort`), `ContactAccessService`'s own collaborator for the
  ADVERTISEMENT-to-owner's-PROVIDER_PROFILE contact lookup, same "extract a services.* collaborator"
  shape the ≤2-port rule below prescribes.
- `ContactAccessService` — wraps `ContactPort` (find/save/recordView/countViewsThisMonth/isAvailable)
  plus `resolveContact()` (a provider profile's own `contact_info` row; for an advertisement,
  its owner's provider-profile row, via `AdvertisementOwnerProfileLookupService`). Not split into
  Read/Save classes like Advertisement/ProviderProfile — `ContactPort.save()`/`recordView()` are
  single-call delegations with no transactional composition to isolate. `countViewsThisMonth` takes
  the acting user id and the entity owner's id and requires the acting user to be that owner, an
  administrator or a moderator (`AuthorizationService.requireCanOperate`);
  `countProfileViewsThisMonth(actingUserId, profileId)` resolves the profile's owner itself
  (`ProviderProfileReadService`) before that check; `resolveContact`/`recordView` stay open to
  visitors who are not signed in.
- `ContactRevealService` — the contact-reveal use case shared by the Vaadin UI and the REST API:
  rate limit (30 reveals per 15 minutes per client address and viewer, keyed by a plain string so
  this module stays transport-agnostic), channel lookup including `ContactAccessService`'s
  advertisement-to-profile fallback (the channel list of an entity that does not exist, checked through
  `EntityExistenceService`, throws `NoSuchElementException`), view recording, and deep-link building (Telegram and Viber
  only; a phone has none).
- `RateLimiterFactory` — hands out the limiters of the application: over the counter of the installed
  `CounterPort`, else over the memory of the instance; the one place `marketplace-app` and
  `marketplace-rest-api` get a limiter from, since they do not see `*.spi`.
- `LoginAttemptLimiter` — the one sign-in limit of every entrance that checks a password (the sign-in
  page and the REST key issuance): per client address and e-mail, counted atomically before the check,
  cleared by a success.
- `FeedbackAccessService` — wraps `FeedbackPort` + `AuditPort` (the ≤2-port limit): feedback/reply
  CRUD, moderation transitions (flag/approve/confirm-violation/reject, each paired with an audit
  capture), and `findModerationQueue(actingUserId, filter, sort, page, size)` — the merged hidden +
  confirmed-violation feedback/comment queue, filtered, sorted and paged in SQL by the feedback
  starter (author names resolved here for the current page only) as a `ModerationQueuePage`. The queue read and the hidden/confirmed-violation list reads require a privileged caller.
  `approveFeedback`/`approveComment` act only on a HIDDEN or CONFIRMED_HIDDEN entry, and
  `confirm*Violation` only on a HIDDEN one; any other status throws `FeedbackNotModeratableException`.
  `deleteByEntity` removes every review, reply, rating and the aggregate of one owning entity and does
  nothing when the feedback starter is absent; it records no audit entry, like the contact cascade.
- `FeedbackCommentWriteService` — the owner-check collaborator for the single reply: only the
  reviewed `PROVIDER_PROFILE`'s own owner may create it (`FeedbackAccessService` +
  `ProviderProfileReadService` + `AuthorizationService.isOwner`), only the comment's own author may
  edit/delete it. Lives here rather than in `feedback-spring-boot-starter` (a starter must not
  depend on `ProviderProfilePort`) or inside `FeedbackAccessService` itself (a third `*Port`
  dependency there would exceed the ≤2-port limit) — same "extract a `services.*` collaborator"
  shape as `AdvertisementOwnerProfileLookupService` above.
- `FeedbackWriteService` — the REST and Vaadin write path for a provider profile's review: the caller
  is always the review's author, an edit only touches the caller's own review
  (`AccessDeniedException` otherwise), the reviewed profile must exist (`ProviderProfileReadService`), its owner cannot
  review it (`SelfActionNotAllowedException`), and a new review is written only while the profile still exists (the profile
  row is locked against a concurrent delete through `ProviderProfileReadService.existsPredicate`).
- `PromotionRule` / `TopRatedPromotionRule` / `PromotionRefreshService` — keep promotion placements in
  step with the data a reason depends on. A rule (one bean per reason) says whether one entity
  qualifies and which entities do; `TopRatedPromotionRule` promotes a provider profile whose stored
  review average and visible review count reach the configured minimums (`PromotionTopRatedProperties`,
  read through `FeedbackPort`). `PromotionRefreshService` is the one explicit entry point any process
  calls: `entityChanged` applies every rule of the entity type, isolates a failing rule and never throws
  into the caller; `entityRemoved` clears every reason, strictly and inside the caller's transaction,
  like the contact cascade; `recountAll` replaces each rule's rows and runs once at start-up. A new
  reason is one new rule bean; a process that changes rule-relevant data adds one call
  (`FeedbackAccessService` after every review write or moderation change, `ProviderProfileSaveService`
  on delete).
- `PromotionCatalogService` — turns a provider profile list's promotion filter and sort into the scope
  the list query takes (`ProviderProfileScope`): no query and no scope unless the filter asks for
  promoted profiles only or the sort carries `promoted`; the promoted ids grouped by reason rank are
  listed first (or last for an ascending sort), the filter limits the list to them. It strips the
  `promoted` order from the sort before the profile port sees it and gives the badge data of a page
  (the best-ranked placement of each profile). One place for the Vaadin list, the REST endpoint and the
  MCP tool, so all three behave alike.
- `UserDeleteService` — cascades a user's own dependent data (advertisements, provider profile, API keys)
  before deleting the account itself, all in one transaction; the deleted account is then reported to `CurrentUserChangeHook`.
- `ActorIdentityService` — the external identities of local accounts (`findActorId`/`subjectFor`/`link`)
  over a direct, mandatory `UserIdentityPort` field.
- `ApiKeyManagementService` — wraps `ComponentFactory<ApiKeyPort>` (create, resolve, list, revoke,
  availability) so neither `marketplace-app` nor `marketplace-rest-api` holds an `ApiKeyPort` directly.
- `SignInClientLookupService` — wraps `ComponentFactory<SignInClientPort>` so `marketplace-app` reads who asks for access in a pending authorization, and where it is sent, for the consent page without holding the `*Port`.
- `UserCleanupService` — the scheduled retention-purge use case: finds soft-deleted accounts past
  the retention window (`UserPort`) and permanently deletes whichever the `UserPurgeEligibilityService`
  collaborator confirms aren't still referenced (`UserAccountPort`). Its own `SchedulingConfigurer`
  bean lives in `OrchestratorAutoConfiguration`.
- `UserPurgeEligibilityService` — `UserCleanupService`'s referential-integrity collaborator: clears
  advertisement actor references and reports which candidate ids are still owned by an
  advertisement or provider profile (`AdvertisementPort`/`ProviderProfilePort`, its own class for
  testability/cohesion, same "extract a services.* collaborator" pattern the ≤2-port rule below
  already prescribes for a use case needing more than 2 optional domain ports).
- `AdvertisementReadService` — wraps `ComponentFactory<AdvertisementPort>`'s query methods
  (`findById`/`getFiltered`/`count`) so marketplace-app never holds a direct `AdvertisementPort`.
- `ProviderProfileReadService` — the `ProviderProfilePort` equivalent of `AdvertisementReadService`,
  wrapping `ComponentFactory<ProviderProfilePort>`'s `getFiltered`/`count`/`findById`/`existsPredicate`/`isAvailable`
  for the public Providers catalog listing, distinct from `ProviderProfileSaveService`'s
  write/single-lookup methods. `getFiltered`/`count` ask `PromotionCatalogService` for the scope, so a
  promoted filter or sort works the same through every door; `getFilteredWithoutPromotion` is the same page without promotion marks, for callers that never show them (the sitemap).
- `SitemapService` — builds `/sitemap.xml`'s XML body (advertisements + provider profiles) and serves it from the
  `sitemapCache` public content cache. `marketplace-rest-api`'s `SitemapController` is a thin adapter over `getSitemap()`.
- `PublicContentCache<K, V>` (in `org.ost.orchestrator.cache`) — a short-lived cache of what visitors and crawlers are served, holding nothing but the cache; the reader passes the loader at each read (`find(key, loader)`), and the rule given at creation says what a changed entity makes it drop. `PublicContentCacheConfig` declares every instance with its lifetime, size and rule: `advertisementOgCache` and `providerProfileOgCache` (the data behind the Open Graph tags, read by `marketplace-app`'s `OgMetaRequestListener`) and `sitemapCache`; consumers take each by its generic type, like the `ComponentFactory<XPort>` beans.
- `PublicContentCacheInvalidator` (same package) — `changed(EntityRef)` tells every `PublicContentCache` which entity changed, after the commit of the surrounding transaction when there is one; a service that changes an advertisement, its gallery or a provider profile, and the user profile save, call it and know no cache.
- `TextNormalizationUtil` (in `org.ost.orchestrator.util`) — a static class with `stripEdges` (a required text) and `stripEdgesOrNull` (an optional one), both `String.strip()`; the services call it before the port: `UserProfileService` (the name, at profile save and at sign-up), `TaxonCatalogService` (the name of every locale, not the description), `AdvertisementSaveService` (the title), `ApiKeyManagementService` (the label), `AttachmentMediaService` (a pasted video address). A password, descriptions and multi-line text stay as typed.
- `TaxonCatalogService` — wraps `ComponentFactory<TaxonPort>`'s catalog-management methods
  (`getAllByType`/`getPageByType`/`countByType`/`getUsageCounts`/`create`/`update`/`findById`/`getTranslations`)
  — distinct from `TaxonLookupService`, which stays narrowly scoped to entity-assignment lookups.
- `SnapshotMapper` — MapStruct mapper from a recorded snapshot to its domain's save data (advertisement, provider profile, settings), with `unmappedTargetPolicy = ERROR` so a field added to a snapshot or a save DTO and not mapped fails the build instead of being silently skipped by a restore; `SnapshotRestoreService` and the settings restore handler in `marketplace-app` use it.
- `SnapshotRestoreService` — returns an advertisement, provider profile, user, the caller's own
  settings or a taxon to a recorded snapshot: reads the snapshot through `AuditQueryService` and
  saves its values through the domain's normal save path, so validation, authorization and audit
  capture are those of an ordinary update. One method per restorable resource; the user restore
  changes name and role only. An advertisement restore also returns its gallery to the snapshot's
  recorded gallery, and leaves the gallery unchanged when the snapshot recorded none.
- `AttachmentMediaService` — wraps `ComponentFactory<AttachmentPort>` +
  `ComponentFactory<AttachmentAuditPort>` for the full gallery lifecycle (upload/commit/delete/
  restore) plus audit-diff media state; reuses `AttachmentSnapshotReaderService` internally instead
  of re-wrapping its call. `AttachmentSoftDeleteService`'s `softDeleteAll` is used directly by
  `AdvertisementSaveService`'s delete cascade, not through this class.
- `AdvertisementMediaService` — the advertisement photo and video gallery for REST callers: list,
  upload, video link and delete. Uses the same edit rights and 10-item cap as the edit form's
  gallery, every change is recorded on the advertisement's history, and a delete is accepted only
  for an attachment that belongs to that advertisement.
- `AuditQueryService` — wraps `ComponentFactory<AuditPort>`'s read-side methods (`getLastSnapshot`/
  `getEntityActivity`/`getSnapshotContent`/`getTimelinePage`/`countTimeline`). Every read takes the
  acting user id and enforces the read rules itself via `AuthorizationService`: `getEntityActivity`
  shows a privileged user (administrator or moderator) every entry and anyone else only the entries
  they authored (visibility is derived from the role, never passed in); `getTimelinePage`/
  `countTimeline` require a privileged user; `getSnapshotContent` lets a privileged user read any
  snapshot and anyone else only a snapshot present in their own visible activity of that entity,
  otherwise `AccessDeniedException`; the snapshot must belong to the given entity, a snapshot of another entity reads as absent.
- `UserProfileService` — mandatory direct `UserPort`/`UserAccountPort`/`UserPreferencesPort` fields
  (matching `UserDeleteService`'s existing `UserAccountPort` precedent) for profile/settings
  read+write (`findById`/`save`/`loadSettings`/`saveSettings`); `save` and `updateLocale` report to `CurrentUserChangeHook`.
- `EntityExistenceService` — a named, documented exception to the ≤2-port rule (see below): holds a
  `ComponentFactory` for each of `AdvertisementPort`/`UserPort`/`TaxonPort`/`ProviderProfilePort`/`FeedbackPort`
  for pure per-`EntityType` existence-check routing (`findExisting`).
- `UserActorNameService` — actor-name-resolution collaborator `AuditDomainHookImpl` (in `spi/`,
  below) delegates to; stays in `services/` since it doesn't itself implement an SPI interface.
- `AuthorizationService` — role/ownership rule composition (`canOperate`/`canEditAccount`/
  `canDeleteAccount`/`canEditRole`/`isPrivileged`, both `UserDto`-taking and id-taking overloads, plus throwing
  `require*` variants raising `AccessDeniedException`) over a direct, mandatory
  `UserAuthorizationPort` field (same shape as `UserDeleteService`'s `UserAccountPort`), the
  `CredentialScopeHook` (a delegated pass holds no role and deletes no account) and the
  `ActorLookupService` collaborator (id-taking overloads resolve the actor among active, not soft-deleted, accounts, then delegate to the
  `UserDto`-taking ones — the single source of truth for each rule). Reused both by
  `marketplace-app`'s `AccessEvaluator` and by this module's own save/delete services for
  service-boundary authorization — see the "Forwarder SPI pattern" section below for why
  `AccessEvaluator`'s dependency on it isn't itself a forwarder SPI (it wraps a genuine
  `platform-commons` `*Port`, not a UI-shell resource).
- `AccessDeniedException` — thrown by `AuthorizationService`'s `require*` methods when the acting
  user is neither the resource's owner nor privileged.
- `CurrentLocaleService` — the language for the current caller on either channel: the UI session's (via `UiLocaleHook`), else the user's saved language, else the request's `Accept-Language`, else English (`SupportedLocales`).
- `CurrentUserService` — thin wrapper over the `CurrentUserHook` forwarder SPI (see below),
  exposing `getCurrentUser()`/`getCurrentUserLocale()` to any orchestrator-side or future-adapter
  caller without assuming how identity is resolved.

`org.ost.orchestrator.spi` — the `*Hook` implementations (see "Hook implementations" below):
`AuditDomainHookImpl`, `CurrentActorHookImpl`, `ActivityEnrichHookImpl`, `UserSettingsChangedHookImpl`
(the field-name-to-label mapping lives directly in `marketplace-app`'s `AuditTimelineRowRenderer`, with no per-domain Hook; see `.claude/nav/adr-index.md`).
### Forwarder SPI pattern

An orchestrator-owned `*Hook` implementation or service needs a value only an adapter's resource can answer
(translations, the current locale, the HTTP session, live Vaadin UI state, the credential of the request) —
declare a small orchestrator-owned interface in `org.ost.orchestrator.spi` and let the adapter that owns the
resource implement it (`marketplace-app`, or `marketplace-rest-api` for the credential). This is distinct from
a genuine `platform-commons` `*Port`/`*Hook` (e.g. `UserAuthorizationPort`, wrapped by
`AuthorizationService`): a forwarder SPI's caller and implementor are both inside this app (no starter
involved), and it keeps that adapter dependency out of `marketplace-orchestrator` rather than crossing the
starter-optionality boundary. Seven so far:

| Forwarder SPI | Real caller | Implementor | Wraps |
|---|---|---|---|
| `UiLabelHook` | `UserActorNameService` (actor-deleted suffix), `AdvertisementAuditEnrichService` (`AdKind` label, no-media text) | `UiLabelHookImpl` | `I18nService` |
| `SessionActorHook` | `CurrentActorHookImpl` | `SessionActorHookImpl` | `AuthContextService` (actor id only) |
| `UiLocaleHook` | `CurrentLocaleService` | `UiLocaleHookImpl` | `LocaleProvider` (inside a UI thread only) |
| `SettingsChangeHook` | `UserSettingsChangedHookImpl` | `SettingsPaginationService` | live `PaginationBar` push (100% Vaadin, nothing to split out) |
| `CurrentUserHook` | `CurrentUserService` | `AuthContextService` | `SecurityContextHolder` (the actor id, then `UserDto` + saved locale read by it) |
| `CurrentUserChangeHook` | `UserProfileService`, `UserDeleteService` | `CurrentUserMemo` | the per-request memo of the current user |
| `CredentialScopeHook` | `AuthorizationService`, `AssistantWriteLimits`, `CreationChannelService` | `DelegatedPassCredentialScope` (`marketplace-rest-api`, which grants the marker authorities) | `SecurityContextHolder` (answers whether the request is a delegated pass or came through the REST API) |

None of these seven live in `platform-commons`: all are called only by this module's own Hook
implementations or services, never a starter, and this module is a mandatory, never-optional
dependency of `marketplace-app` — the *Port/*Hook-must-live-in-platform-commons rule exists
specifically for starter optionality, which doesn't apply here. Each implementor of the rows above sits in the package of the class
that owns its resource (the table's Implementor column names it), not necessarily `spi/`; the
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
  section above for the full list. `AuditDomainHookImpl`, `CurrentActorHookImpl`, and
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
