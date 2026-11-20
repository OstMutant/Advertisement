# improvement-266: verified audit findings, fixed in phases — security, validation, concurrency, the timeline query, ordering and production configuration

**Type:** improvement — a group of fixes, one task, seven phases, plus a list of larger findings and open decisions.
**Module:** `marketplace-orchestrator`, `user-spring-boot-starter`, `audit-spring-boot-starter`, `platform-commons`, `taxon-spring-boot-starter`, `feedback-spring-boot-starter`, `attachment-spring-boot-starter`, `apikey-spring-boot-starter`, `marketplace-app`, `Dockerfile`.
**Priority:** 🟡 high — the first phase closes authorization and integrity gaps.
**When:** independent, no blockers. Each phase ends with its tests, a review, a documentation sync and a full CI run; a commit only on request.

## Current state

An external audit list was checked against the code on 2026-11-19. Six items were already fixed (the user delete transaction, the upload streams, email normalization, the limiter's read-only check, and the three small state cleanups), four were not defects, and the rest are below. Nothing in this task is speculative: every phase item names the code that shows it.

Confirmed defects:

- A deleted user keeps their rights in an existing UI session: `AuthorizationService` resolves the actor through `findById`, which returns soft-deleted accounts, and `UserPrincipal.isEnabled()` is always true. The REST channel is safe because the keys are deleted with the account.
- A snapshot is not tied to its entity: `AuditLogRepository.getSnapshotContent` filters by snapshot id and entity type only, so a privileged user can restore one advertisement from another's snapshot. The gallery restore is bounded by entity and URL.
- The password is trimmed at registration but not at sign-in, and its length is checked before the trim.
- A taxon id of the wrong type is accepted: `TaxonAssignmentService.replaceAssignments` checks that an id exists, not its type, so a city id can be saved as a category.
- The feedback replies are loaded one query per feedback in the UI (up to a page of 100); the REST list does not embed replies.
- `UserPreferencesRepository.loadSettings` turns any exception, a database outage included, into default settings.
- Feedback pagination orders by `created_at` only; the gallery reads `getByEntityId` and `getActiveUrls` without an order.
- Every authenticated API request writes `last_used_at`.
- The audit timeline numbers every row of the table before it filters (see phase 4).
- The container runs as root; the Docker image has no profile set, so a plain `docker run` starts with `dev`; the public base URL defaults to localhost in the production profile.
- The retention cleanup removes attachment rows by URL, which can remove another entity's recently deleted row with the same external URL early (active rows are safe).

Conditional, to be proved by a concurrent test before any fix: the feedback aggregate can be overwritten by a stale recount under two simultaneous writes (statement snapshot taken before the lock wait of the upsert); two administrators can remove each other at the same time (a single administrator cannot remove or demote themselves, so this is the only way to lose the last one).

## Phases

Order: security first, then the smaller correctness items, then the larger query change.

1. **Authorization and integrity.** (a) The service-boundary authorization looks the actor up as an active account only, in one place, so a deleted account loses every right; tests: active, deleted user with an existing session, deleted administrator, a write after the delete. (b) Registration and sign-in treat the password the same way: the trim is removed at registration (compatible, because an account registered with a trimmed password still signs in with the trimmed text); tests: edge whitespace, whitespace only, minimum length. (c) A snapshot is read by id, type and entity together, in the query itself, with the entity id added to the audit port; tests: correct pair, another entity of the same type, another type, missing, a failed restore leaves the target unchanged.
2. **Taxon type validation.** The category ids must be category taxa and the city id a city taxon, checked in the advertisement and provider profile saves before any change; tests: valid, unknown, wrong type, soft-deleted (restore behaviour kept).
3. **Concurrency.** (a) The feedback aggregate recount takes a transaction-scoped advisory lock on the entity first, then recounts; concurrent Testcontainers tests: two creations, an update against a delete, two different profiles, the final count and average equal to the source rows. (b) The last administrator: removing or demoting an administrator is serialized and refuses to leave no active administrator; tests: demote the last, delete the last, two administrators removing each other, concurrent first registrations.
4. **The audit timeline query** (the original entry of this task, approach C below).
5. **Queries and ordering.** The replies of a page are read with one batch query and handed to the reply panels (test with a query count); a tiebreaker on the feedback pagination; an order for the gallery reads; `loadSettings` falls back only for an unreadable stored value and lets a database error pass; the attachment cleanup deletes by row id; the API key `last_used_at` is written only when the stored value is older than a minute.
6. **Production configuration.** The image sets the production profile and runs as a non-root user; the production profile requires the public base URL and fails to start without it.
7. **Generators without hand-kept lists.** The architecture model generator discovers modules, domains and documentation embeds from the repository itself, so a new module, domain or embed block appears in the map with no edit of a generator script (detail below, after phase 3).

## Phase 1 — authorization and integrity (implemented and committed 2026-11-19; full run green 2026-11-20 with 213 unit and 1183 integration tests; documentation sync pending)

**1a. A deleted account loses every right.**
1. `ActorLookupService` gets `findActiveById(id)`, over `UserPort.findActiveById`; `findById` stays for display of deleted actors.
2. The five id-taking methods of `AuthorizationService` (`isOwner`, `canOperate`, `canEditAccount`, `canEditRole`, `canDeleteAccount`) resolve the actor through `findActiveById`, so every `require*` at the service boundary refuses a deleted actor; `UserProfileService.save` resolves its actor the same way.
3. Tests: `AuthorizationServiceTest` moves its stubs to the active lookup; a level 2 test (the shared transaction base) that after `UserDeleteService.delete` of an administrator, `isPrivileged` is false and a provider profile save by the deleted account is refused; the level 3 case that a key issued before the account was deleted answers 401 already exists in `UserAdminScenarioTest`, so no new one.
4. Out of scope on purpose: the stale role in a running UI session is already handled by the service boundary (it reads the current row); the UI keeps showing its tabs until the next sign-in.

**1b. The password is hashed as typed.** `UserService.register` hashes `dto.getPassword()` without `trim()`; the length and `@NotBlank` checks of `SignUpDto` already run on the typed text, so a whitespace-only password is refused and one with edge whitespace is kept. Existing accounts keep working: those registered with a trimmed hash sign in with the trimmed text, as before. Tests: `UserServiceTest` that the encoder gets the exact typed text including edge spaces; a level 3 test that registers with `" secret1 "` and issues an API key through Basic with the same text.

**1c. A snapshot belongs to its entity.**
1. `AuditPort.getSnapshotContent` takes `(entityType, entityId, snapshotId, targetClass)`, the order of the attachment API and `getEntityActivity` (`AuditQueryService` adds the acting user id first); `AuditLogRepository.getSnapshotContent` adds `AND a.entity_id = :entityId`; `DefaultAuditPort` and `AuditQueryService` pass it (the five UI callers and the REST history support already go through `AuditQueryService`).
2. `AttachmentPort.getUrlsBySnapshotId` and `AttachmentSnapshotRepository.getUrlsById` take the entity type and id and filter by them; callers: `AttachmentMediaService`, `SnapshotRestoreService.restoreGallery`, `AttachmentGallery.loadFromSnapshotId`; `getMediaStateForSnapshot` already receives the entity and now uses it. This is defence in depth: today the id reaches the attachment lookup only through an entity-checked audit snapshot.
3. Both are changes of a port signature, justified by the defect and limited to these two methods.
4. Tests: level 1 repository tests (right pair returns the snapshot; another entity of the same type, another entity type and a missing id return empty; the same three for the attachment snapshot); a level 3 REST test that restoring advertisement A from a snapshot of advertisement B answers 404 and leaves A unchanged, and the same for a provider profile.

The review flagged `Long, Long` swap risk in the first parameter order; the order above is the result.

Then the full run, a review, a documentation sync (the port signatures are named in the audit and attachment starters' rules and READMEs) and a commit only on request.

## Phase 2 — taxon type validation (implemented and committed 2026-11-19, variant A; full run green 2026-11-20 with 213 unit and 1183 integration tests; review and documentation sync pending)

**Finding re-checked.** `TaxonAssignmentService.replaceAssignments` receives one flat set of ids (the categories plus the city, merged by `TaxonAssignmentWriteService.unionAssignmentIds`) and checks only that each new id has a row (`findExistingIds`); a city id sent as a category, or the reverse, is stored. The forms cannot send one, the REST save and a snapshot restore can.

**Decision (recorded rule check: none on this question; judged on quality).** The taxon starter owns the rule, in the same transaction and with one query, so every present and future caller gets it:
- A. (recommended) `TaxonPort.replaceAssignments(entityType, entityId, Map<TaxonType, Set<Long>> idsByType)`: the caller says which ids are meant as which type; the starter loads `(id, type)` of every claimed id in one query, refuses an unknown id and an id of another type than claimed, then replaces the union. A type absent from the map means none of that type. No extra port in the orchestrator (the two-port limit stays), one round trip instead of the existence query it replaces.
- B. Keep the flat set and check in the orchestrator through `TaxonPort.findByIds` (a second call of the port per save, the rule lives in the caller, a new caller can forget it).

**Steps (A).**
1. `TaxonRepository.findTypesByIds(Set<Long>)` returns `Map<Long, TaxonType>`, soft-deleted rows included (a restore may assign a deleted taxon again, as today).
2. `TaxonAssignmentService.replaceAssignments(entityType, entityId, Map<TaxonType, Set<Long>>)` validates every claimed id (the new set as a whole, not only the added ones) before any write: unknown id or wrong type throws `IllegalArgumentException` naming the ids and the expected type (REST answers 400 through the existing handler; the orchestrator transaction rolls the save back). `DefaultTaxonPort` and `TaxonPort` change signature and Javadoc.
3. `TaxonAssignmentWriteService.replace(entityType, entityId, categoryIds, cityId)` builds the map (the city as a one-element set, an absent city as an empty set) and replaces `unionAssignmentIds`; `clear` passes an empty map; `AdvertisementSaveService` and `ProviderProfileSaveService` call the new `replace`.
4. Follow the signature: the two fixtures and the message of the architecture rule that bans calling the port directly, the taxon and orchestrator rules, the READMEs and the one decision that names `unionAssignmentIds`, through a documentation sync.
5. Tests: level 1 `TaxonAssignmentServiceTest` (valid mixed set; unknown id; city id as category; category id as city; soft-deleted taxon of the right type accepted; nothing written on a refusal; a type absent from the map clears that type); orchestrator unit tests for the new `replace` (map built from categories and city, no city) in place of the `unionAssignmentIds` tests; level 3 REST: an advertisement and a provider profile saved with a city id as category answer 400 and leave the stored row unchanged, and a restore of a valid snapshot still works.

Then the full run, a review, a documentation sync and a commit only on request.

## Phase 3 — concurrency (implemented 2026-11-19; the new race tests failed on the old code and pass now; full run green 2026-11-20 with 213 unit and 1183 integration tests; review of the uncommitted diff 2026-11-20 found nothing; documentation sync 2026-11-20; commit pending)

**Both races re-derived from the code.**
- *Aggregate.* `FeedbackRepository.upsertAggregate` is one `INSERT ... SELECT ... ON CONFLICT DO UPDATE`. Under READ COMMITTED its `SELECT` snapshot is taken before the conflict wait, so when two writes of one entity overlap, the second recounts without the first's uncommitted row and then overwrites the aggregate with that count after the first commits: one review is lost from `review_count` and `avg_rating`. Every writer goes through this method (create, edit, flag, approve, reject).
- *Last administrator.* A single administrator cannot delete or demote themselves (`AuthorizationService`), but the check runs outside the transaction and reads committed state, so two administrators removing or demoting each other at the same time both pass and no active administrator is left. `UserService.delete` and `UserService.save` (a role change, also reached by a snapshot restore) are the only two ways to reduce the set. Concurrent first registrations are already serialized by `lockRegistrations` and pinned by `UserRegistrationRaceTest`; no new work there.

**Order of work: prove, then fix.** The concurrent tests are written first and run against the current code to show the failure (red), then the fixes make them pass (green). The tests follow the existing `UserRegistrationRaceTest` pattern: two threads, one transaction held open until the other is seen blocked (`pg_locks`, not granted) or finished, then commit.

**3a. Feedback aggregate (one place: `FeedbackRepository.upsertAggregate`).** A first statement `SELECT pg_advisory_xact_lock(hashtextextended('feedback_aggregate:<type>:<id>', 0))` (same `SELECT 1 FROM (SELECT pg_advisory_xact_lock(:key)) AS t` shape as `lockRegistrations`), then the existing upsert as a separate statement, so its snapshot is taken after the lock is held and sees the other writer's committed rows. The lock is per owning entity, so different entities never wait for each other, and a transaction takes one such lock only (no lock-order cycle). Tests (new level 1 `FeedbackAggregateRaceTest`): two creations for one entity by different authors end with count 2 and the exact average; a rating edit against a creation; a moderation flag against a creation; a creation for another entity finishes while the first transaction is still open (no cross-entity wait). Each asserts the aggregate equals a recount of the source rows.

**3b. Last administrator (the user starter owns the data).**
1. `UserRepository.lockAdministrators()` (one advisory lock, same shape) and `countActiveAdministratorsExcluding(id)`.
2. `UserService.delete` takes the lock first, then reads the target; when the target is an administrator and no other active administrator exists it throws `LastAdministratorException` (new, `platform-commons` `core`, next to `SelfActionNotAllowedException`). `UserService.save` takes the lock when the new role is not `ADMIN`, reads the stored row, and refuses the same way when it is an administrator losing the role. A database with no administrator at all still lets a non-administrator be deleted (no false refusal). The orchestrator's delete transaction rolls the whole cascade back on a refusal.
3. REST: `ApiExceptionHandler` maps it to 409; the user operations' documented responses gain 409. UI: the delete and role-save handlers already show the exception message in their error notification, so no UI change (the message is English, like the other service messages).
4. Tests: level 1 `AdministratorSetRaceTest` (two administrators deleting each other: exactly one succeeds, one active administrator remains; two demoting each other: same; plus the sequential cases: the only administrator cannot be deleted or demoted, a non-administrator can always be deleted, demoting with another administrator present works, a snapshot restore changing the role is covered by the same `save`); `ApiExceptionHandlerTest` for the 409 mapping. A level 3 REST test cannot reach the refusal (authorization blocks a self-removal first), so none.
5. Documentation: the user starter rules (the invariant), the exception in the platform-commons list if it names them, and one new decision record through the record-decision command for the shared rule that an invariant a snapshot cannot protect (registration, aggregate, administrator set) is guarded by a transaction-scoped advisory lock taken before the statement that reads it, since none exists and the same question will come up again.

**Out of scope, recorded.** A review created while its profile is deleted (the larger finding) is a cross-module lock and stays open: the aggregate lock above does not stop `deleteByEntity` from racing a creation.

Then the full run, a review, a documentation sync and a commit only on request.

## Phase 7 detail — generators without hand-kept lists (plan only, nothing implemented; owner asked for it as a separate phase)

**Measured today (2026-11-20).** `.claude/nav/scripts/generate-adr-index.sh` is already dynamic: it finds every `DECISIONS.md` with `find`, so nothing changes there. `docs/architecture/scripts/generate-architecture-model.sh` and its `model/*.sh` parts keep these fixed names:
- `model/arch-embeds.sh`: `ARCH_EMBED_KEYS`, five fixed `<file>:<key>` entries, all in the platform-commons rules; a new `<!-- #arch-embed:KEY -->` block is not picked up until the list is edited.
- `model/code-signals.sh` lines 108–110: default domains for `marketplace-app`, `query-lib` and `html-sanitizer-lib` by module name; any other non-starter module has no class until the script is edited.
- `model/bounded-contexts.sh`: the layers `Shared`, `UI`, `Orchestrator` and `RestApi` are separate `if` branches, and the paths `marketplace-app/src/main/java/org/ost/marketplace/spi`, `marketplace-orchestrator/src/main/java/org/ost/orchestrator/spi` and `platform-commons/src/main/java` are written into the script (lines 19–66, 137–151, 176–227).
- The `*-spring-boot-starter` suffix marks a domain module (generator line 139, `model/code-checks.sh` lines 27–29); this is a naming rule, not a list, and stays.

**Options per item (recommendation first).**
1. Embeds. A (recommended): the generator scans `CLAUDE.md` and `.claude/rules/*.md` for `#arch-embed` markers and builds the key list itself; a new block appears with no edit, and a duplicate key fails the run. B: keep the list and add a backstop check that every marker found is in it, like `check-module-lists.sh`; still a hand edit per new block.
2. Module class. A (recommended): each module's own `pom.xml` carries one property naming its architectural role (domain, shared kernel, orchestrator, ui, rest-api, adapter); the generator reads it, so the fact lives in the unit it describes and a module without the property fails the run with its name. B: derive the role from the module name suffix (`-lib`, `-starter`, `-app`); no new property, but a new kind of module is again a script edit.
3. Layers and paths. A (recommended): after item 2, the layer branches key on the role, not on the module name, and the SPI package roots are found by scanning each module's own `spi` packages instead of fixed paths. B: leave the layer branches, since the four layers are the architecture itself and change rarely; only item 1 and the defaults of item 2 become dynamic.

**Steps.**
1. Probe first, to prove the gap: in a throwaway worktree add a dummy `*-spring-boot-starter`, a dummy non-starter module and a new `#arch-embed` block, run the generator, and record what is missing from the model (this is the acceptance test, written before the change).
2. Implement items 1 to 3 as chosen; every touched script keeps its header (`infra-doc-standards`).
3. Repeat the probe: all three dummies must appear in `architecture-model.json` and `architecture-map.html` with no script edit; `bash .claude/nav/scripts/check-module-lists.sh` and `check-hardcoded-counts.sh` stay green; a second run on the unchanged repo produces no diff.
4. Documentation: the generator header, `docs/architecture/scripts/README.md` and `docs/architecture/scripts/model/README.md` (what is discovered and from where), and `docs/architecture/scripts/DECISIONS.md` for the rule that a module declares its role in its own `pom.xml` (through `/record-decision`, after the choice is made).

**Decided by the owner (2026-11-20).** A module's role is declared in its own `pom.xml` (option A of item 2, one new property in each of the 18 poms); item 3 follows it. The rule is recorded through `/record-decision` when the phase is implemented.

## Phase 4 detail — the audit timeline query

`AuditLogRepository.findTimeline` builds a CTE from `NUMBERED_SELECT`: `ROW_NUMBER()`, `LAG(id)` and `LAG(snapshot_data::text)` over `PARTITION BY entity_type, entity_id ORDER BY id` on the whole `audit_log`, and filters, sorts and pages outside it. A filter on actor or date cannot move into the window without changing each row's version and previous snapshot, so every page computes and sorts the whole table; only an entity type filter can move down. Indexes today: `idx_audit_entity (entity_type, entity_id, created_at desc)`, `idx_audit_changed_by`, `idx_audit_created_at`; retention is 90 days.

- A. Store `version` and `prev_id` at write time (new columns, backfill, every writer changes).
- B. Narrow the CTE to the entities the filter matches (cost depends on the filter).
- C. Filter, sort and page the plain table first, then compute the version (count of rows of the same entity with a smaller or equal id) and the previous row (the largest smaller id, a `LEFT JOIN LATERAL`) only for the rows of the page. The result is identical to the window functions, because ids are unique and increase with insertion. No schema change; an index on (entity_type, entity_id, id) makes both lookups cheap and also serves the per-entity history and the last-snapshot reads.

Steps: measure the current query and C with `EXPLAIN ANALYZE` on 1M seeded rows for four filters (none, one entity type, one actor, a narrow date range), with and without the new index; implement C in `findTimeline` only; a level 1 test that a filter on actor or date leaves each row's version and previous snapshot unchanged and that paging returns the same rows; rewrite the decision about id-ordered versioning, whose text names window functions, with a history line.

## Larger findings and open decisions

- **Feedback against provider profile deletion.** `FeedbackWriteService.create` checks that the profile exists and saves in a separate step, so a delete in between leaves a review of a deleted profile. It crosses modules (a lock shared by the feedback and provider profile paths); a design step comes first.
- **Committing temp uploads loses the temp files when a later step fails.** `AttachmentService.commitTempUploadsQuiet` moves files one by one and `S3StorageService.move` deletes the temp object at once, so a retry after a failed batch finds nothing. Needs a copy step and a later delete of the temp objects, and every caller follows.
- **Decisions needed from the owner:** how long the contact reveal log keeps the revealed value and the viewer id (it holds phone numbers); how the first administrator of a public instance is created (today the first registrant wins); whether successful registrations are rate-limited per address (today only duplicates count, because the browser suite registers from one address); when the `validCheckSum ANY` allowance of the ten first change files is removed (before the first production release).

## Related

improvement-264 (the review rounds that found the first items; closed), [improvement-133](improvement-133-deferred-oversized-review-findings.md) (the older, lower-priority collection of deferred findings; this task does not replace it). The audit starter's decisions on the generic `findTimeline` projection and the id tiebreaker in window functions are found through `.claude/nav/adr-index.md`.

## Operational notes
- token_cost_review: n/a
- token_cost_research: n/a
- token_cost_verification: n/a
- review_signal_ratio: n/a
- context_loading_task_type: n/a
- context_loading_consulted: n/a
- context_loading_matched: n/a
- flows_situation: n/a
- flows_chosen: n/a
- flows_matched: n/a
- haiku_decomposition_used: n/a
- haiku_decomposition_dispatch_count: n/a
- haiku_decomposition_rework_needed: n/a
- adrs_referenced: ADR-095 (marketplace-app)

### Agent calls
- review of the uncommitted diff, first run (incomplete, the lenses were still running when it ended) | subagent_type=deep-review-orchestrator | tokens=49712 | tool_uses=7 | duration_s=109 | mode=background | batch=solo
- review of the uncommitted diff, second run (complete, 0 findings) | subagent_type=deep-review-orchestrator | tokens=48276 | tool_uses=9 | duration_s=303 | mode=background | batch=solo

### Script/command runs
- scripts/build-and-test.sh --unit --integration --sandbox | duration_s=621 | mode=background | result=pass
