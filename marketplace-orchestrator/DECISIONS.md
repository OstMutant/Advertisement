# marketplace-orchestrator — Decisions

---

## ADR-011: Moderation queue implemented with SQL-level filter, sort, and pagination

**Status:** Accepted

**Applied:** 1
**Verified:** 2026-11-15

**Context:** `FeedbackAccessService.findModerationQueue` merges/filters/sorts/pages entirely in
memory, with a `MAX_QUEUE_FETCH=1000` cap per source query and an N+1 per-comment lookup for
`entityId`. Every other catalog view (e.g. `AdvertisementRepository.findByFilter`) does this at
the SQL level via `SqlFilterBuilder`/`OrderByBuilder`/`Pageable`.

**Decision:** Moderation queue now uses the same SQL-level pattern. `FeedbackRepository` runs one
`UNION ALL` CTE (feedback + comment rows, discriminated by `item_type`), resolving each comment's
`entity_id` via a real `JOIN feedback` in the query itself — no per-comment query. `FeedbackPort`
gained `findModerationQueue`/`countModerationQueue`, mirroring `AdvertisementPort.getFiltered`/
`count`. `FeedbackAccessService` is now a thin delegate, resolving display `authorName`s only for
the current page. `FeedbackService` gained an optional `ComponentFactory<UserPort>` field to
resolve the `authorName` filter into a `Set<Long>` before querying — `feedback-spring-boot-starter`'s
first cross-domain Port dependency, legal because it depends on the Port **interface**
(`platform-commons`), not the starter **module** (banned by this starter's own Maven enforcer
rule), the same distinction `AdvertisementService.resolveTaxonPredicate` already relies on.
`authorName` is no longer a sort option, matching the existing convention that no `*SortMeta` in
this app sorts by a cross-domain display field.

---

## ADR-010: `ContactAccessService`/`AdvertisementOwnerProfileLookupService` split, and the `ContactService`→`ContactAccessService` rename

**Status:** Accepted
**Verified:** 2026-10-27
**Applied:** 3

**Context:** Resolving an advertisement's contact to its owner's provider-profile contact needs
`ContactPort` plus, to resolve an ad's
owner, `AdvertisementPort` + `ProviderProfilePort` — three domain ports for one use case, over
this module's own ≤2-domain-port-per-class rule. The first version of this service was also named
`ContactService`, which collided with `contact-spring-boot-starter`'s own internal
`org.ost.contact.services.ContactService` (same default Spring bean name from two different
packages), failing the app at startup with `ConflictingBeanDefinitionException`.

**Decision:**
1. Split into two classes, mirroring ADR-008's own "extract a `services.*` collaborator" shape:
   `AdvertisementOwnerProfileLookupService` (`AdvertisementPort` + `ProviderProfilePort`, resolves
   an ad's owner's provider profile id) and `ContactAccessService` (`ContactPort` + the lookup
   service as a plain collaborator — find/save/recordView/countViewsThisMonth/delete/isAvailable,
   plus `resolveContact()`). The lookup service, held as a plain collaborator field,
   doesn't count against the ≤2-port rule — same shape `TaxonAssignmentWriteService` already has
   for other save services.
2. Named the resulting service `ContactAccessService`, not the bare `ContactService` a first pass
   used — matching this module's own established convention that an orchestrator-level service
   never reuses a starter's bare `<Domain>Service` name (`ProviderProfileSaveService`/
   `ReadService`, never bare `ProviderProfileService`), and avoiding the real
   `ConflictingBeanDefinitionException` the bare name triggered.
3. The reveal use case lives in a third class, `ContactRevealService`, shared by the Vaadin UI and
   the REST API: it counts every reveal attempt against a limit of 30 per 15 minutes per client
   address (and viewer, when signed in), keyed by a plain string so this module stays
   transport-agnostic; looks the channel up through `ContactAccessService.resolveContact` (so the
   advertisement resolves to its owner's profile contact); records the view; and builds the messenger deep link
   on the server. The UI panel and the REST controller only pass the viewer and the client address
   in. `ContactAccessService.countProfileViewsThisMonth` resolves a profile's owner itself, so no
   adapter repeats that lookup. Reveal and recording stay open to visitors who are not signed in,
   as the UI always allowed; Viber has no documented link that opens a chat by phone number,
   so the number is URL-encoded in the commonly used `viber://chat?number=%2B...` form, which still needs a check on a device.

**Consequences:** `TooManyAttemptsException` carries the limiter's window, so the REST error mapping
sets `Retry-After` from it instead of a fixed value.

---

## ADR-009: `StaleWriteException` replaces `OptimisticLockingFailureException` as the project-wide stale-write signal

**Status:** Accepted
**Applied:** 1

**Context:** `org.springframework.dao.OptimisticLockingFailureException` (a Spring Data framework
type) was the de facto "stale write" signal across the whole reactor — declared in
`platform-commons`'s own `*Port` Javadoc contracts, thrown both manually (4 raw-SQL affected-rows
guards) and natively by Spring Data JDBC itself (5 more `*CrudRepository.save()` paths on
`@Version`-annotated entities, with no `throw` statement of our own to edit), plus ADR-006's
synthetic "row deleted mid-edit" guard in `AdvertisementSaveService`/`ProviderProfileSaveService`.
A persistence-framework type leaking into the shared-kernel `*Port` contracts, and every layer
built on top of them, rather than a project-owned type.

**Decision:** Introduce `StaleWriteException` (unchecked) in `platform-commons`'s
`org.ost.platform.core` package, alongside `TooManyAttemptsException`. Replace every real throw
site: the 4 manual raw-SQL guards throw it directly; the 5 native Spring Data JDBC `.save()` paths
catch `OptimisticLockingFailureException` at the repository boundary and rethrow
`StaleWriteException` (cause preserved); the 2 orchestrator synthetic guards throw it directly.
Update both catch sites (`AbstractEntityOverlay`'s UI conflict notification,
`ApiExceptionHandler`'s HTTP 412 mapping) and the 3 `*Port` Javadoc references. Kept as a single
type for both real-world scenarios (genuine `@Version` conflict vs. concurrent delete) — no
distinguishing subtype/field, since no current consumer needs to tell them apart and both already
produce the same UI/REST outcome; can be split later if a real need appears.

**Rejected alternatives:** A distinguishing subtype/field per scenario now — rejected as
speculative, no current caller reads the two cases differently.

---

## ADR-008: `UserCleanupService`/`UserPurgeEligibilityService` — the scheduled retention-purge referential-integrity check moves here from `user-spring-boot-starter`

**Status:** Accepted

**Context:** `UserService.cleanup()` (`user-spring-boot-starter`) read from `AdvertisementPort`/
`ProviderProfilePort` (`findOwnerIds`) to decide which soft-deleted, retention-expired accounts
were still referenced elsewhere before permanently purging the rest — a starter directly composing
two other domains' Ports, which `CLAUDE.md`'s guideline #2 ("a domain starter must not orchestrate
another domain") forbids. This project's own `.claude/rules/marketplace-orchestrator.md` had
previously carved out an explicit exception for exactly this case ("narrow, scheduled-job-scoped
referential-integrity cooperation... not the 'assemble a read-model from several domains' pattern
this module exists for") — re-examined and rejected: the distinguishing test this module actually
applies elsewhere is whether a call *reads* another domain's data to *decide* what to do next, not
how narrow or how often-scheduled the call is. `cleanup()` reads two other domains' data and
branches on it — the same shape as every other use case already living here — so the "narrow job"
framing didn't hold up against the module's own stated purpose. Compare the still-valid, genuinely
different case: `UserService`/`UserPreferencesService`/`TaxonService` calling `AuditPort.capture*()`
is a fire-and-forget write with no read-back and no decision made on the result — cross-cutting
event reporting, not cross-domain composition.

**Decision:**
1. `UserPort` gained `Set<Long> findIdsDeletedOlderThan(int retentionDays)`; `UserAccountPort`
   gained `void purge(@NonNull Set<Long> ids)` — both thin, single-domain operations, implemented in
   `user-spring-boot-starter` exactly like every other `User*Port` method.
2. New `UserPurgeEligibilityService` (`marketplace-orchestrator`) holds
   `ComponentFactory<AdvertisementPort>`/`ComponentFactory<ProviderProfilePort>` (2 ports) —
   `clearAdvertisementReferences(Set<Long>)` and `findStillReferencedIds(Set<Long>)`, replicating
   `cleanup()`'s original per-domain `isStillOwner` logic verbatim.
3. New `UserCleanupService` composes `UserPort`/`UserAccountPort` (direct, mandatory fields — not
   counted by the ≤2-port rule, same shape as `UserDeleteService`'s `UserAccountPort`) with
   `UserPurgeEligibilityService` as a plain collaborator, reproducing `cleanup()`'s original
   orchestration. Its own `SchedulingConfigurer` bean (+ this module's own new `@EnableScheduling`)
   lives in `OrchestratorAutoConfiguration`, using the same shared `CleanupProperties` every other
   domain's cleanup scheduler already reads.
4. `user-spring-boot-starter`'s `UserService`/`UserAutoConfiguration` lost `cleanup()`,
   `isStillOwner()`, the `AdvertisementPort`/`ProviderProfilePort` `ComponentFactory` fields and
   bean, and the scheduler bean/`@EnableScheduling` — the starter no longer references either domain
   at all.
5. `.claude/rules/marketplace-orchestrator.md`'s "Not every cross-domain call moves here" bullet
   updated to drop the now-superseded `UserService.cleanup()` example and state the actual
   read-vs-write distinguishing test explicitly, so a future similar case is judged the same way.

**Consequences:**
- `user-spring-boot-starter` no longer imports `AdvertisementPort`/`ProviderProfilePort` anywhere.
- The 4 original `UserServiceTest` cleanup-scenario tests (`integration-tests`) moved to
  `UserCleanupServiceTest`/`UserPurgeEligibilityServiceTest` (`marketplace-orchestrator`), mirroring
  `UserDeleteServiceTest`'s existing Mockito-only style — same scenarios, same assertions, ported
  onto the new class split.
- No functional/behavioral change — verified end-to-end: reactor compiles,
  `ArchitectureRulesTest`'s ≤2-port and no-persistence-access rules pass unmodified, full test suite
  green.

## ADR-007: Service-boundary rules (authorization, text normalization) live in `marketplace-orchestrator`, not per-starter or UI-only

**Status:** Accepted
**Changed:** 2026-12-20
**Verified:** 2026-10-19
**Applied:** 3

**Context:** Mutating service/port methods across 4 domains (`AdvertisementPort`,
`ProviderProfilePort`, `UserAccountPort`, `TaxonPort`) trusted `actingUserId` with no ownership/role
check — authorization lived only in `marketplace-app`'s `AccessEvaluator` (UI button-gating). The
first non-UI caller (a future REST endpoint) would inherit zero authorization at the port. Two
shapes were considered; a first implementation draft actually started down the "checks inside each
starter" shape (a new `UserAuthorizationPort.canOperate(Long,Long)` SPI method +
`ComponentFactory<UserAuthorizationPort>` wiring into 4 starters) before being reversed the same day. Only the registration of an account stripped a name; the profile save, the taxon save, the title of an advertisement, the label of an API key and a pasted video address were stored with the whitespace at their ends.

**Decision:** The rules of the service boundary live in `marketplace-orchestrator`. Grep-verified: every mutating Port method is called only from this module (never from `marketplace-app`, which ArchUnit enforces, and never from a sibling starter for a human-actor-authorized mutation), so this module is the real, already-enforced choke point every mutation passes through, without touching a `platform-commons` SPI signature or any starter's own code.
- **Rights.** One service, `AuthorizationService`, holds the predicates (operate, edit account, edit role, privileged), each in a form that takes a `UserDto` (the rule composition, the single source of truth) and a form that takes a user id (it resolves an active, not soft-deleted, actor, then delegates), plus throwing variants that raise `AccessDeniedException`. Every save and delete of an advertisement, a provider profile, a user and a taxon passes through it. `AccessEvaluator` (`marketplace-app`) delegates its rule composition to the `UserDto` forms (it resolves the current `UserDto` for free from the session, avoiding the extra lookup of the id forms) and only decides which controls to show; this supersedes ADR-003's "AccessEvaluator keeps a direct `UserAuthorizationPort` field" framing. The profile save writes both name and role, so a changed role needs the stricter edit-role check (before, only the UI disabled the role field, and a crafted request could self-escalate).
- **Reads.** The history and contact reads take the acting user id and apply the same predicates, with no new ones. A privileged user (administrator or moderator) sees every history entry and anyone else only the entries they authored, the level derived from the role and never passed in by the caller. The global timeline requires a privileged user. A snapshot is readable by a privileged user, or by anyone else only when it appears in their own visible activity of that entity (a snapshot carries no owner, so the visibility of the entry stands in for ownership). Contact view counts require the entity's owner, an administrator or a moderator; revealing a contact and recording a view stay open to visitors who are not signed in.
- **Restore.** A restore reads the snapshot through the history read (so the read visibility applies) and saves its values through the domain's normal save path, so validation, authorization and audit capture are those of an ordinary update; no separate restore permission exists. A restore requires the caller's current version (`If-Match`) and records an ordinary update. The user restore changes name and role only; an advertisement restore also returns the gallery to the snapshot's items when the snapshot recorded one.
- **Feedback.** The caller is the author of a review and may edit only the caller's own review; the starter refuses to flag a review or reply that is not NEW, so a moderator's confirmed verdict stays final; hidden entries are returned without text and rating to everyone, as the panel shows them; "not found" is a `NoSuchElementException`. The REST surface covers provider profiles only, because only they carry feedback in the UI.
- **Moderation.** Reading the moderation queue and the hidden and confirmed-violation lists requires a privileged user; approving acts only on a flagged or confirmed-hidden entry and confirming a violation only on a flagged one, so the buttons of the UI and the REST calls have the same limits. Permanent deletion of a flagged entry (reject) exists in the service and is not exposed, because the UI has no such action.
- **Gallery.** The REST gallery applies the edit-form rules: the caller must be able to edit the advertisement, the attachment must belong to that advertisement, at most 10 items and 50 MB per file; every change is one entry on the advertisement's history, in one database transaction per request, exactly as a form save does.
- **Text.** A name, a title, a label and a pasted video address are stripped of the whitespace at their ends by `TextNormalizationUtil` before the port is called (a required text with `stripEdges`, an optional one with `stripEdgesOrNull`, both `String.strip()`); registration no longer strips in the user starter. A password stays as typed, and so do descriptions, the `about` text, comments and other multi-line text; a field with a strict pattern keeps refusing a padded value by its pattern. The e-mail address, the HTML sanitizer and its module are not part of this rule.

**Rejected alternatives:**
1. Checks inside each of the 4 starters — reversed once grep confirmed the orchestrator is already
   the sole real caller, making the starter-level version no stronger in practice while touching
   far more files (new SPI method, 4 starters' own `ComponentFactory` wiring).
2. UI-only authorization plus an ArchUnit-enforced convention (e.g. `@PreAuthorize` required on
   every `*Controller`) — cheaper, but leaves a residual gap for non-REST callers (a `@Scheduled`
   job, an event listener) an ArchUnit rule can't reach; rejected as the primary mechanism for a
   project heading toward public endpoints.
3. Keeping the read rules in the UI and re-implementing them in each REST controller — two copies
   drift, and a controller bug exposes data.
4. A dedicated server-side restore permission or audit type — the restore is an update to earlier
   values, so it needs the same rights as an update and records the same entry.
5. For the stripping of text: the domain starters, with a value type or a utility in the shared kernel
   (five starters and `platform-commons` change, and the rules of the application are already placed in
   this module by this record); a bare `strip()` in each service (the rule is spread and its uses are not
   found by a name); a converter in the forms (the REST adapter and the MCP server do not pass a form).

**Consequences:** No `AdvertisementPort`/`ProviderProfilePort`/`UserAccountPort`/`TaxonPort`
signature changes — `ProviderProfileSaveService.save()` dropped its untrusted
`actorIsPrivileged` parameter, computing it internally instead. A hypothetical future direct-Port
caller bypassing the orchestrator (a new module, a scheduled job) would still have zero
authorization — same residual gap option 2 already accepted; not closed now. New
`AccessDeniedException` is caught at every `marketplace-app` save/delete call site, showing one
shared, localized notification (`I18nKey.COMMON_NOTIFICATION_ACCESS_DENIED`) instead of the
exception's raw internal message — the first genuinely domain-agnostic notification string in this
app's `I18nKey` enum, a deliberate exception to the per-view key-naming convention.
`AuditQueryService`'s `getEntityActivity`, `getSnapshotContent`, `getTimelinePage` and
`countTimeline`, and `ContactAccessService.countViewsThisMonth`, gained an acting-user parameter,
and `getEntityActivity` lost its `showAll` flag; a non-privileged user's history of a settings
record shows only their own entries. The stripping of text has the same residual gap: a caller that reaches a port without passing this module stores the text as it gets it.

**Trigger to revisit:** If a non-orchestrator-mediated mutation caller is ever added, the residual
authorization gap above becomes real and needs its own fix.

**History:**
- 2026-11-19: was an id-based check resolving the acting user through any stored account row; now it resolves an active, not soft-deleted, account, so a deleted account holds no rights; reason: a deleted administrator kept its role until the row was purged.
- 2026-12-20: was the rules of the service boundary (authorization, reads, restore, feedback, moderation, gallery) as running prose; now the same rules as a list, plus the stripping of single-line text at the entry of the services; reason: not stated in the record, the code or a commit

---

## ADR-006: Stale-id-during-concurrent-delete guard in `AdvertisementSaveService`/`ProviderProfileSaveService`

**Status:** Accepted
**Changed:** 2026-11-15

**Context:** Both `SaveService`s already read a `before` snapshot ahead of calling the port's
`save()`, purely to build the audit diff. When an edit's target row was deleted between read and
write, `before` came back `null` for a non-new `dto` — previously this only logged a warning
("...updated but no 'before' snapshot was available (concurrent delete?) - skipping audit
capture") and proceeded to call `save()` anyway, which hit a pre-existing bug in both starters'
`buildEntity()`: a stale, non-null `id` combined with a `null` `before` silently produces
insert-shaped defaults, and Spring Data JDBC then attempts an update-path against a non-existent
row instead of a clear error.

**Decision:** Each `SaveService.save()` checks the target row before calling the port's own
`save()`: `AdvertisementSaveService` has `if (!isNew && existing == null) throw new
StaleWriteException(...)` right after loading `existing`, and `ProviderProfileSaveService` throws
the same exception for the same missing-row case. `StaleWriteException` is the project's stale-write
signal that the repositories already throw for version conflicts, and `marketplace-app`'s
`AbstractEntityOverlay.handleSave()` already has a dedicated catch block showing
`saveConfig().conflict()`, so this reaches correct UI handling for free. The guard makes
`captureAudit()`'s old `before == null` branch unreachable, so it collapses to a plain
`isNew ? captureCreation : captureUpdate` dispatch — the dead `log.warn(...)` branch is removed.

**Rejected alternative:** a guard inside each starter's own `buildEntity()` (the originally-planned
location) — moved one layer up once `AdvertisementSaveService`/`ProviderProfileSaveService` were
confirmed to already compute the exact state needed, making the fix smaller and requiring no
`buildEntity()` change in either starter.

**History:**
- 2026-11-15: was a guard on `before == null` throwing `OptimisticLockingFailureException`; now a guard on a missing `existing` row throwing `StaleWriteException`; reason: a project-owned type replaces the persistence-framework type in the shared contracts.

---

## ADR-001: Extract a dedicated Application/BFF module instead of moving orchestration into marketplace-app
**Status:** Accepted — the "never depends on a starter jar" consequence is superseded by ADR-004;
the module-extraction decision itself stands

**Context:** Two domain starters (`advertisement-spring-boot-starter`,
`provider-profile-spring-boot-starter`) each grew a service that reaches into 2-3 sibling domains'
Ports (`TaxonPort`/`UserPort`/`AttachmentPort`) purely to assemble display data for its own Port's
return DTO — a starter orchestrating other domains, which the root `CLAUDE.md`'s module boundaries
never intended. The pattern had already spread once (copy-pasted from Advertisement to
ProviderProfile while building the Portfolio/Profile feature), and `marketplace-app` itself already
held equivalent cross-domain orchestration (`AdvertisementSaveService`, `UserDeleteService`) with no
architectural boundary distinguishing "UI adapter" concerns from "cross-domain use case" concerns.

A narrower fix (move the two enrichment services into `marketplace-app/services/*`, mirroring the
existing `AdvertisementAuditEnrichService` precedent) was considered and rejected: it would have
left `marketplace-app` permanently responsible for both UI rendering and cross-domain composition,
with no room to add a REST adapter later without re-extracting orchestration out of a
Vaadin-entangled monolith.

**Decision:** A new module, `marketplace-orchestrator`, sits between `marketplace-app` (kept as a
thin UI/application-shell adapter) and the domain starters. It owns application-level use-case
composition; domain starters keep only their own bounded-context logic; `marketplace-app` calls
orchestrator services instead of composing multiple domain Ports directly. Every real cross-domain
call site in the repository was inventoried before deciding what moves, including which classes
were deliberately *not* moved and why — the full discovery and target-architecture evidence trail
is preserved in this module's own git history.

**Consequences:** Root `CLAUDE.md`'s "Architecture Guidelines" now describes three layers, not two.
Two new ArchUnit rules (`orchestrator_classes_depend_on_at_most_two_domain_ports`,
`orchestrator_has_no_persistence_access`) keep this module from becoming the next
`AdvertisementEnrichmentService`-shaped god-service one layer up. `AdvertisementPort`/
`ProviderProfilePort` dropped their `Locale` parameter (see `platform-commons/DECISIONS.md`) since
the only reason either port needed it was the enrichment logic that now lives here.

**Trigger to revisit:** If a future REST adapter is actually built, confirm the orchestrator's
existing application-facing services (e.g. `AdvertisementSaveService.save()`'s `commitGallery`
callback parameter) are genuinely adapter-agnostic before reusing them as-is — flagged as an open
question at extraction time. Done 2026-11-15: the REST adapter (`marketplace-rest-api`) exists and its
`AdvertisementApiController` calls `AdvertisementSaveService` as a second caller.

---

## ADR-002: `AdvertisementSaveService`'s cascade-cleanup-on-delete folds into the same transaction, not a separate step
**Status:** Accepted

**Verified:** 2026-11-07

**Applied:** 3

**Context:** `AdvertisementService.delete()` (the starter) used to clean up the advertisement's own
taxon assignments and attachments before soft-deleting the row, all inside one
`@Transactional` method that simply joined whatever outer transaction `AdvertisementSaveService.delete()`
(then in `marketplace-app`) had already started (Spring's default `REQUIRED` propagation, one shared
`DataSource`/transaction manager). Moving this cleanup into the orchestrator raised a question: does
folding it into `AdvertisementSaveService.delete()` fragment that transaction, or conflict with the
"orchestrator never touches persistence" rule?

**Decision:** Neither. The transaction boundary was always owned by `AdvertisementSaveService`
(via `TransactionTemplate`), not by the starter's own `@Transactional` — the starter's cleanup calls
were always just Port calls happening inside that same transaction. Moving them into
`AdvertisementSaveService.delete()` directly (via the shared `TaxonAssignmentWriteService`/
`AttachmentSoftDeleteService` collaborators) is not a new transaction-boundary concern, just
relocating which class issues the same Port calls. `AdvertisementService.delete()` (the starter)
shrank to a single `repository.softDelete(...)` call — no longer needs its own `@Transactional` at
all, since a single repository call always participates in whatever transaction its caller already
holds.

**Consequences:** `AdvertisementService` (starter) no longer depends on `AttachmentPort` at all —
its only remaining cross-domain dependency is `TaxonPort`, used solely for query-time category-filter
resolution (a different, deliberately-not-moved concern — see [`.claude/rules/marketplace-orchestrator.md`](../.claude/rules/marketplace-orchestrator.md)).

---

## ADR-003: `marketplace-app` becomes a true BFF client — zero direct domain `*Port` access
**Status:** Accepted
**Changed:** 2026-11-15

**Context:** ADR-001 built this module as a composition layer, but its own guiding spec contained
an internal contradiction never caught during that extraction: the target diagram showed
`Vaadin UI → marketplace-orchestrator → domain starters` with no direct UI-to-starter arrow at all,
but the accompanying rule only banned `marketplace-app` from composing *multiple* domain Ports for
one use case — implicitly allowing direct single-Port access, which is what actually got built. 25
classes in `marketplace-app` ended up holding a direct `ComponentFactory<XPort>` (or, for the
non-optional `user-spring-boot-starter`, a mandatory direct `*Port` field).

**Decision:** Route every remaining direct domain-Port reference in `marketplace-app` through the
orchestrator instead, including the 4 presence-only `ifAvailable()` gates that were previously
carved out as "not orchestration" (that carve-out is now removed). Six services in the flattened
`org.ost.orchestrator.services` package absorb this: `AdvertisementReadService`, `TaxonCatalogService`,
`AttachmentMediaService`, `AuditQueryService` (new), `ActorLookupService` (extended), and
`UserProfileService` (new, mandatory direct `UserPort`/`UserAccountPort`/`UserPreferencesPort`
fields, matching `UserDeleteService`'s existing precedent since `user-spring-boot-starter` is never
optional). A seventh, `EntityExistenceService`, is a deliberate, named exception to the module's
own ≤2-port rule — it holds all 4 of `AdvertisementPort`/`UserPort`/`TaxonPort`/`ProviderProfilePort`
directly for `AuditDomainHookImpl`'s per-`EntityType` existence-check routing, allow-listed by name
in `ArchitectureRulesTest` rather than by loosening the threshold, since its `findExisting()` has no
cross-port composition logic to extract into a shared collaborator — splitting it into four
single-port classes plus a coordinator would be ceremony with no cohesion benefit.

No direct-port exception remains: `AccessEvaluator` holds no `*Port` field and delegates its rule
composition (`isAdmin`/`isModerator`/`isOwner`) to the orchestrator's `AuthorizationService`.

Alongside this, the module's 9 pre-existing service classes (scattered across 5 domain-scoped
sub-packages: `shared/`, `advertisement/enrich/`, `advertisement/save/`, `providerprofile/enrich/`,
`user/delete/`) moved into one flat `org.ost.orchestrator.services` package, so every service —
old and new — lives in one place instead of forcing a reader to know which sub-package a given
service happens to sit in.

**Consequences:** `docs/architecture/scripts/generate-architecture-model.sh`'s Bounded Contexts diagram
now derives `UI → <starter>` edges from real evidence (grepping `marketplace-app` for actual
`ComponentFactory<XPort>`/direct `*Port` fields) instead of drawing one unconditionally for every
starter — after this migration, no `UI → <starter>` edge survives.
`Orchestrator → <starter>` and `UI → Orchestrator` edges are populated the same evidence-based way.
Every marketplace-app class that used to gate a UI section on `ComponentFactory<XPort>.ifAvailable()`
now gates on an orchestrator service's own `isAvailable()` method instead — behaviorally identical,
since the underlying `ComponentFactory` resolves against the same Spring bean registry regardless of
which class injects it.

**Bug found and fixed during verification:** the new service was first named `AuditReadService`,
which collided with `audit-spring-boot-starter`'s own internal `org.ost.audit.services.AuditReadService`
— identical simple class name means an identical default Spring bean name
(`auditReadService`), so the app failed to boot at all
(`ConflictingBeanDefinitionException`) despite every unit/integration test passing cleanly (none of
them boot the full `@SpringBootApplication` context with every starter's autoconfiguration on the
classpath at once). Caught only by an actual `deploy.sh` + container boot, not by any Maven-level
test — renamed to `AuditQueryService` and re-verified boot succeeds. Confirmed via a full grep sweep
that no other new service name collides with an existing class elsewhere in the repo.

**Trigger to revisit:** None currently open — the module's Open Questions A/B/C are all resolved
(A: route presence-guards through the orchestrator; B: the `EntityExistenceService` exception; C:
withdrawn, not a real design fork). The module's original single-caller-collaborator question
(`TaxonAssignmentWriteService`/`AttachmentSnapshotReaderService`/`AttachmentSoftDeleteService`) moved
to a later, unrelated provider-profile batch of work, not tracked further here.

**History:**
- 2026-11-15: was `AccessEvaluator` keeping a direct `UserAuthorizationPort` field as the one named exception; now `AccessEvaluator` delegates to `AuthorizationService` and no direct-port exception remains; reason: the service-boundary authorization decision moved rule composition into the orchestrator.

---

## ADR-004: `*Hook` implementations that only need domain-port access move here; `pom.xml` gains all starter dependencies directly, superseding ADR-001's "never depends on a starter jar"

**Status:** Accepted
**Changed:** 2026-11-15

**Context:** `System › Diagrams › Module Dependencies` didn't visually converge with `Bounded
Contexts` after ADR-003's true-BFF migration (`marketplace-app` repointed to call only
`marketplace-orchestrator`, never a domain `*Port` directly), for two reasons: (1)
`AuditDomainHookImpl` and `CurrentActorHookImpl` still lived in `marketplace-app/spi`, so the
*reverse*-direction `Audit -> UI`/`starter -> UI` edges never converged the way the
forward-direction edges did; (2) `marketplace-app/pom.xml` still declared every starter's
`<dependency>` directly, even though a repo-wide grep found zero `org.ost.<starter>.*` imports
anywhere in `marketplace-app` source — the only reason those declarations existed was that
*someone* has to put each starter's JAR on the final `@SpringBootApplication`'s runtime classpath
so Spring finds its `@AutoConfiguration`.

**Decision, part 1 — Hook relocation:** `AuditDomainHookImpl` and `CurrentActorHookImpl` needed
only domain-port access (`EntityExistenceService`, already here) plus small UI-shell dependencies
(translation, current-actor-id) — solved via forwarder SPIs `UiLabelHook`/`SessionActorHook`
(see the "Forwarder SPI pattern" section in [`.claude/rules/marketplace-orchestrator.md`](../.claude/rules/marketplace-orchestrator.md)). Both Hooks now
live in `org.ost.orchestrator.spi`, a sibling package to the existing flat `services/` package —
mirroring `marketplace-app`'s own `services`/`spi` separation, so SPI implementations aren't mixed
in with plain composition services in one folder. This **narrows, not reverses**, this module's
original "no `*Hook` implementations here" rule (see ADR-001) — the boundary that actually matters
(no simultaneous multi-port composition fan-out) is unaffected; a `*Hook` that dispatches to one
port per call based on `EntityType` was never the shape the ≤2-port rule targets.
`UserActorNameService` (the actor-name-resolution collaborator `AuditDomainHookImpl` delegates to)
stays in `services/`, since it doesn't itself implement an SPI interface. `ActivityEnrichHookImpl`
moved here too, along with its collaborator — see ADR-005.

Both `UiLabelHook`/`SessionActorHook` and their message-key vocabulary live in
`org.ost.orchestrator.spi` directly (not `platform-commons`): since `marketplace-app` already
legally depends on `marketplace-orchestrator`, any type this module defines is visible to
`marketplace-app` too, and neither forwarder SPI is ever called by a starter. `UiLabelHook` takes
the raw, compiler-checked `Fields.*` DTO field-name constant (e.g.
`TaxonSnapshotDto.Fields.nameEn`, already visible to both modules via `platform-commons`) plus its
owning `EntityType` directly — `translate(EntityType entityType, String rawFieldKey, Object...
args)` — rather than a separate key-mapping enum, since the field constant is already the
compiler-checked identifier needed and a parallel enum would duplicate it while also baking an
i18n resource-bundle-path convention into `marketplace-orchestrator`, which has no business
knowing how `marketplace-app` organizes its message bundles.
`ArchitectureRulesTest.hooks_live_only_in_platform_commons` carries a named allow-list for these
two interfaces.

`AuditActivityFieldsHook` — a fourth Hook interface that once existed for per-domain audit
field-label mapping, with four per-domain `*ActivityFieldsHookImpl` implementations in this
module — was removed entirely, `platform-commons` interface included: every implementation had
converged to an identical one-line delegation with zero domain-specific logic left
(`expandFields()` always just returned `item.expandedChanges()`), and its only real caller anywhere
in the repo was already `marketplace-app`'s own `AuditTimelineRowRenderer`, not the audit-starter
its own Javadoc claimed. The field-name-to-label switch statement, previously duplicated once per
domain class, now lives in exactly one place — a private method on `AuditTimelineRowRenderer`
itself. `AuditTimelineRowRenderer` no longer collects `List<AuditActivityFieldsHook>`/builds an
`EntityType`-keyed map for this purpose; a `Set<EntityType> LABELED_ENTITY_TYPES` constant
replicates the same fallback behavior the old Spring multi-bean lookup provided (falls back to
`changeFormatter.buildChangesList()` for entity types with no label mapping) — a structural
simplification, not an observable behavior change.
`docs/architecture/scripts/generate-architecture-model.sh`'s Bounded Contexts relationship-building
(`"$dom" -> "Audit" "audited via"` edges) now derives its evidence from
`AuditTimelineRowRenderer.LABELED_ENTITY_TYPES` instead of `grep implements
AuditActivityFieldsHook`.

**Decision, part 2 — `pom.xml` dependency relocation, superseding ADR-001:** ADR-001's original
"never depends on a starter jar directly" rule (enforced via a Maven Enforcer `bannedDependencies`
rule) is **reversed**. Every starter `<dependency>` declaration (currently 10) lives in
`marketplace-orchestrator/pom.xml` at `runtime` scope instead of in `marketplace-app/pom.xml` —
the starters' JARs reach the final `@SpringBootApplication` classpath so Spring finds their
`@AutoConfiguration`, while no module compiles against a starter's classes. The Enforcer rule and its `enforce-no-starter-deps` execution block were deleted
outright, not narrowed — ADR-001's reasoning ("orchestrator must depend only on platform-commons
Port/DTO contracts") described a Maven-level restriction that no longer holds; the code-level
restriction it was really protecting (never import a starter's concrete class) is enforced
independently by `ArchitectureRulesTest.marketplace_must_not_import_starter_internals`, which
checks real import statements regardless of what `pom.xml` declares, and continues to apply
unchanged to this module.

**Consequences:** `marketplace-app/pom.xml` now depends only on `platform-commons` +
`marketplace-orchestrator` (plus Vaadin/Spring/tooling deps unrelated to domain access) — `Module
Dependencies` now shows the same shape `Bounded Contexts` already showed post-ADR-003. Verified for
real: a full reactor `mvn clean package`, and a `deploy.sh` boot with both `taxon-spring-boot-starter`
and `provider-profile-spring-boot-starter` each temporarily removed from the root `pom.xml`,
confirming the app still starts and the dependent UI degrades gracefully in both cases (the
provider-profile case required an actual code fix — `UserService`'s mandatory
`ComponentFactory<ProviderProfilePort>` field had no fallback producer once that starter left the
classpath; fixed by adding the missing `@Bean` to `UserAutoConfiguration`, see
`platform-commons/DECISIONS.md`). The further tightening this ADR originally anticipated (removing
`platform-commons`/`query-lib` from `marketplace-app/pom.xml` entirely) was later scoped down:
`query-lib` was removed, but a full `platform-commons` removal was deliberately dropped in favor of
a narrower "zero direct `*Port`/`*Hook` (SPI) usage" goal — `platform-commons` DTOs are still
genuinely used for UI binding and remain a direct dependency.

**History:**
- 2026-11-15: was 6 starter dependencies in the orchestrator pom, 4 at `compile` scope and 2 at `runtime`; now every starter dependency (10) at `runtime` scope.

---

## ADR-005: `ActivityEnrichHookImpl` and `AdvertisementAuditEnrichService` move here too, behind the forwarder-SPI pattern
**Status:** Accepted
**Changed:** 2026-11-16
**Applied:** 2

**Context:** ADR-004 kept `ActivityEnrichHookImpl` in `marketplace-app/spi`, reasoning its
collaborator (`AdvertisementAuditEnrichService`) did real HTML-diff formatting rather than a
mechanical lookup, unlike `AuditDomainHookImpl`/`CurrentActorHookImpl`. Re-examining that service
found the claim didn't hold: every one of its UI-shell dependencies — `LocaleProvider`
(`Locale`-aware taxon name resolution), `I18nService` (`AdKind` label text, the no-media
placeholder text) — is a single-value lookup or a presentation
decision, exactly the shape the forwarder-SPI pattern already covers elsewhere; the HTML-diff/
change-merging logic itself never depends on any of them directly.

**Decision:** One new forwarder SPI, `org.ost.orchestrator.spi.UiLocaleHook`
(`currentUiLocale(): Optional<Locale>`, empty off a UI thread), joins `UiLabelHook`/`SessionActorHook`. `UiLabelHook` gains two
more methods beyond `translateActorDeletedSuffix`: `labelFor(AdKind): String` and
`noMediaPlaceholder(): String` (backed by a real `I18nKey.AUDIT_CHANGES_NO_MEDIA` translation entry
— `audit.changes.no.media`, `—` in both `messages_en.properties`/`messages_uk.properties` — rather
than a bare literal, since it is user-facing text). A dedicated per-concern interface for each was
considered and rejected: every method wraps the same `I18nService`, every method is implemented by
the same class, and no caller ever needs one without also being able to reach the others, so
splitting them would buy nothing but extra files. None of the three forwarder SPIs is
`@FunctionalInterface` in practice — every implementor is a `@Component` class, never a lambda — so
`UiLabelHook` carrying multiple methods costs nothing a single-method shape would have preserved.

`AdvertisementAuditEnrichService` moves to `org.ost.orchestrator.services`, its constructor now
taking `CurrentLocaleService`/`UiLabelHook` instead of `LocaleProvider`/`I18nService`, and calling
`uiLabelHook` for both lookups above — it carries no string/markup literals of its own. A soft-deleted
taxon reaches the UI as a `ChangeEntry.ListChange.Item` with `deleted = true` and the UI draws the
strikethrough, so no markup crosses the layer boundary.
`ActivityEnrichHookImpl` moves to `org.ost.orchestrator.spi` alongside
`AuditDomainHookImpl`/`CurrentActorHookImpl`, unchanged otherwise. `marketplace-app` gains one thin
`*Impl` class for the locale, `UiLocaleHookImpl` (in `ui/views/services`, not `spi/`), while
`UiLabelHookImpl` (in `spi/`) gains the delegations.

The forwarder implementations in `marketplace-app` serve both delivery channels. The REST API reaches
them too (audit history labels, profile display data), so a forwarder never resolves a UI-scoped bean
directly. The language is resolved by the orchestrator's own `CurrentLocaleService` (the UI session's
language when the `UiLocaleHook` forwarder answers inside a UI thread, otherwise the user's saved
language, the request's `Accept-Language`, then English); the supported languages and the default
come from `SupportedLocales` in `platform-commons`.

**Consequences:** `marketplace-app`'s `services/advertisement/` package is now empty and removed —
`AdvertisementSaveService` (ADR-001) and `AdvertisementAuditEnrichService` (this ADR) were its only
two members, and both now live in `marketplace-orchestrator`. `AuditActivityEnrichHook` now has
zero implementations left in `marketplace-app` — every `*Hook` interface's real implementation
lives in this module, with only thin UI-shell forwarders remaining on the `marketplace-app` side.
The moved unit test (`AdvertisementAuditEnrichServiceTest`) required no logic changes, only mock
types swapped from `LocaleProvider`/`I18nService` to `CurrentLocaleService`/`UiLabelHook`.

**History:**
- 2026-11-15: was a `CurrentLocaleHook` forwarder SPI (`getCurrentLocale()`) with a thin `CurrentLocaleHookImpl` in `marketplace-app`'s `spi/`; now `CurrentLocaleService` in the orchestrator fed by the `UiLocaleHook` forwarder (`UiLocaleHookImpl`); reason: one channel-neutral language resolution so the REST API no longer reaches a UI-scoped bean.
- 2026-11-16: was `UiLabelHook.markDeleted` wrapping a soft-deleted taxon's name in strikethrough markup inside the change value; now a `ChangeEntry.ListChange.Item` carrying a `deleted` flag, drawn by the UI; reason: markup inside a value let a name carry HTML into a privileged user's page and kept presentation in the shared contract.
