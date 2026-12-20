# improvement-133: deferred oversized review findings (running collection)

**Type:** improvement — meta/process issue, ongoing collection bucket, not a single fix.
**Module:** cross-cutting — whichever module each entry below actually touches.
**Priority:** 🔵 larger tech-debt — no live bug, entries need a design decision before sizing.
**When:** ongoing; triage entries opportunistically or during a backlog grooming pass, not on a fixed schedule.

## Purpose

A running catch-all for `/code-review`/`/deep-review` (or any other review) findings that are
real and worth fixing, but whose solution is too large to fit in the batch/PR that surfaced them
(a new abstraction, an architectural change, a cross-module refactor). Per `.claude/rules.md`
"Out-of-scope-but-valid findings", such findings are proposed for approval and then appended here
as a new entry — never dropped silently, and never spun into a brand-new issue file per finding.

Each entry below is independent; when one is picked up, evaluate it fresh (the surrounding code
may have moved on since it was logged), size it properly, and either fold it into its own
issue/batch or resolve it directly. Remove the entry once resolved — same lifecycle as any other
finding, just deferred.

## Entries

### 1. query-lib: compile-time enforcement of the `Fields.*` convention (from Batch H review, 2026-07-30)

`query-lib/CLAUDE.md` documents that `SqlBoundFilter.of()`'s `filterProperty` argument must always
be a typed `Fields.*` constant, never a raw string literal — but nothing enforces this at compile
time today; it is convention only, and a new call site can silently reintroduce a raw string (as
`TaxonRepository.java` did before Batch H's item 32 fix). Surfaced by the Altitude review angle
during Batch H's retroactive 8-agent review. Needs a design decision (marker interface? annotation
processor? ArchUnit rule alongside the existing `ArchitectureRulesTest`?) before it can be sized.

### 2. query-lib: `inSet`/`anyOf` null-vs-empty cardinality semantics asymmetry (from Batch H review, 2026-07-30)

`SqlCondition`'s scalar factories (`like`/`equalsTo`/`after`/`before`) return `null` only when the
value is absent; `inSet`/`anyOf` return `null` for an absent *or* empty collection — a real
semantic difference that today is only documented in a Javadoc paragraph (fixed as part of Batch H
item 25), not encoded in the type system. Surfaced by the same Altitude pass. Possible directions:
a `SqlOperator`-level cardinality marker, or splitting the factory method shapes — needs a design
decision, not a mechanical fix.

### 4. Unify entity→DTO simple-mapping convention across all modules (decided during Batch C, 2026-07-30)

**Convention adopted:** when a DTO is built by pure field copy with no join/enrichment (no locale,
no related-entity lookup, no external service call), the mapping method is `entity.toDto()` — an
instance method on the entity itself, not a static method on a `*Service` class and not inlined
per-repository. Decided while fixing improvement-132 Batch C's `UserService.toDto(User)`: that
method was originally kept as a `public static` method on `UserService` (mirroring
`AttachmentService.toDto(Attachment)`'s existing shape), but a `/code-review` finding caught that
this created a real `services`↔`security` import cycle once `UserPrincipal` needed to call it too
(`UserService` already imports and constructs `UserPrincipal` in `refreshSecurityContext()`).
Moving the mapping onto `User.toDto()` broke the cycle at the source — both callers already depend
on the entity, so no new dependency direction is introduced regardless of how many packages need
the mapping. `AttachmentService.toDto(Attachment)` (the precedent that was originally mirrored) was
corrected in the same conversation to `Attachment.toDto()`, since it was a pure field-copy mapping
with the identical shape, once the inconsistency was pointed out — not deferred, already applied.

**Not covered by this convention** (deliberately excluded, not an inconsistency to fix):
`AdvertisementInfoDto`/`TaxonDto`, whose construction needs joined/locale-dependent data
(category names, city name, translations) — those correctly stay as repository `RowMapper`s or
service/port-level builder methods, since `entity.toDto()` can't reach data outside the entity's
own row.

**Still open:** only `User`/`Attachment` have been audited and fixed so far — this entry tracks
the remaining work of auditing every other entity in every starter (`taxon`, `audit`,
`advertisement`) for a simple, no-enrichment DTO mapping currently living somewhere other than
`entity.toDto()` (a repository `RowMapper` inlining a pure field copy would also count, not just
a `*Service` static method), and migrating any found onto this convention for full consistency.

**Why not Lombok or MapStruct instead of a hand-written method:** Lombok has no annotation for
mapping between two different classes (`@Value`/`@Builder` only generate accessors/constructors
for the class they're on) — that's MapStruct's job, not Lombok's. MapStruct itself is already a
project dependency (root `pom.xml` manages `mapstruct.version`) and already used in `marketplace-
app` (`ui/mappers/UserMapper`, `AdvertisementMapper`, etc., for UI-form↔DTO mapping) — but checked
directly: **no domain starter** (`user-`, `attachment-spring-boot-starter`, etc.)
currently depends on it. Introducing it into a starter for one or two simple mapping methods would
be a new dependency addition, not a small fix — out of proportion here. Revisit only if a future
starter accumulates enough of these simple mappings that a `@Mapper` interface would clearly pay
for the added dependency.

### 6. `integration-tests`: `@EnableJdbcAuditing` still copy-pasted alongside `@RepositoryTestAutoConfig` in all 5 locations (found during Batch K review, 2026-07-31)

Batch K (item 31) centralized the 8-class `@ImportAutoConfiguration` array into one composed
annotation, `org.ost.integrationtests.support.RepositoryTestAutoConfig`, applied at
`RepositoryTestSupport` and 4 `*RepositoryTest`/`*TransactionTest` local `TestConfig` classes. The
adjacent `@EnableJdbcAuditing` line is a fixed constant with no per-site variation, byte-identical
in all 5 locations, and was left untouched — folding it into the same composed annotation (or a
new one) would fully collapse the pair to one annotation everywhere. Left out of Batch K's scope
(item 31 named only the `@ImportAutoConfiguration` array); a future touch to how JDBC auditing is
enabled would otherwise still require editing all 5 files. Checked 2026-11-11: `RestApiTestAutoConfig` composes `RepositoryTestAutoConfig`, so folding `@EnableJdbcAuditing` into it would also switch auditing on for the Level 3 REST scenarios, which supply their own request-scoped `AuditorAware`; check those scenarios first, or use a second composed annotation for the Level 1 sites only.

### 7. `integration-tests`: `auditorAware()`/`currentActorHook()`/`@MockitoBean S3Client+StorageService` bean triads duplicated across 3-4 `TestConfig` classes (found during Batch K review, 2026-07-31)

Beyond the `@ImportAutoConfiguration` array Batch K deduped, the same 5 `TestConfig` classes still
duplicate other boilerplate wholesale: `AttachmentRepositoryTest` and
`AttachmentSnapshotRepositoryTest` both declare byte-identical `auditorAware() -> Optional::empty`
and `currentActorHook() -> Optional::empty` beans, and 3 of the 4 attachment/audit `TestConfig`s
duplicate `@MockitoBean S3Client`/`@MockitoBean StorageService` declarations. Not addressed in
Batch K (out of the approved item-31 scope) — needs a design decision (a second shared
`@TestConfiguration` bean bag alongside `RepositoryTestSupport`? a builder-style test fixture?)
before it can be sized as a mechanical fix.

### 9. (done 2026-11-15) `docs/architecture/scripts/DECISIONS.md`: ADR-003 and ADR-024 are UI/layout churn that shouldn't have been separate ADRs (found 2026-08-07)

Done 2026-11-15 (improvement-256).

`docs/architecture/scripts/DECISIONS.md` (1556 lines / 21 ADRs) documents `architecture-map.html`'s own
generator (`generate-architecture-model.sh`, 2955 lines) — already the direct motivation for
`improvement-145`'s on-demand ADR extraction. Auditing all 21 entries against
`.claude/commands/decision.md`'s worthiness gate (tightened in the same conversation to explicitly
state that a tool being *about* architecture doesn't exempt its own UI/layout changes from the
gate) surfaces two clear demotion candidates:

- **ADR-003** ("System page holds only the 3 entry-point cards") — a pure screen-layout count
  that's already silently wrong (the System screen has grown to 6 cards since, across ADR-023's
  "ADRs + Notes cards" and a later conversation's now-removed Docker card), never updated when it
  changed. A textbook "UI/layout adjustment" the gate says shouldn't be a standalone ADR.
- **ADR-024** ("SonarQube/ArchUnit metrics consolidated onto a dedicated Code Quality screen,
  removed from Module pages") — a screen reorganization with no mechanism decision inside it
  (contrast ADR-022/023, kept: both are borderline-UI-titled but each contains a real reusable
  mechanism — a self-documenting header convention, a live-ADR-list data-source choice — not just
  "a section moved").

Not fixed now: demoting/merging existing ADR entries means editing an append-only historical
record (`doc-standards` `SKILL.md`'s explicit carve-out: `DECISIONS.md` — "write what happened,
accurately; optimizing an ADR for brevity over completeness is the wrong trade"), a different and
more sensitive kind of edit than appending a dated Amendment note (already done for ADR-022 in the
same conversation this was found in). Needs its own explicit go-ahead and a decided approach
(delete outright vs. fold into a neighboring ADR's Consequences vs. mark `Status: Superseded`)
before touching it.

### 11. `TaxonManagementView`/`CityManagementView` render the "Add" button unconditionally even when `taxon-spring-boot-starter` is absent (found during improvement-147 review, 2026-08-08)

`refresh()` in both views constructs and adds the "Add category"/"Add city" button unconditionally,
outside any `taxonCatalogService.isAvailable()` guard — while the list-rendering/count calls
correctly degrade to an empty list when the optional `taxon-spring-boot-starter` module
(`<scope>runtime</scope>` in `marketplace-app/pom.xml`) is absent. Clicking "Add" in that state opens
a create overlay whose save path calls `TaxonCatalogService.create()`/`.update()` — these call
`taxonPortFactory.get()` (hard unwrap, not `.findIfAvailable()`), so saving throws instead of
degrading gracefully, unlike `softDelete()`/`restore()` on the same service, which do use
`.ifAvailable()`. Confirmed via `git show HEAD` that the button was already unconditional *before*
improvement-147's migration too — not a regression that migration introduced, just an existing gap
it didn't happen to touch. Root `CLAUDE.md`'s "MUST degrade gracefully via `ObjectProvider
.ifAvailable()`" rule is written only for `attachment-spring-boot-starter`/`StorageService`, not
generically for every optional starter, so this isn't a direct rule violation either — an analogous
gap, not a documented one. Needs a decision: guard the button behind `isAvailable()` (simplest), or
make `TaxonCatalogService.create()`/`.update()` themselves degrade gracefully (larger, changes what
"create with no taxon starter" means to callers) — not sized here.

### 13. (done 2026-11-15) Repo-wide prose references to old per-module `<module>/CLAUDE.md` paths went stale after path-scoped migration (found during improvement-168 Phase 2.2, 2026-08-25)

Done 2026-11-15 (improvement-256).

All 13 module `CLAUDE.md` files moved to `.claude/rules/<module>.md` — root `CLAUDE.md`'s own
pointers were updated in the same change, but prose references scattered across current-state
documentation still cite the old `<module>/CLAUDE.md` path: `README.md`, `.claude/commands/
autopilot.md`/`ci.md`/`run-all-tests.md`, `.claude/nav/flows.md`, `.claude/nav/adr-index.md`,
`docs/architecture/scripts/liquibase-schema-to-json.js`, `integration-tests/README.md`,
`scripts/ci/watch-run.py`. Confirmed none of them are runtime-read (only
`generate-architecture-model.sh` was, already fixed in the same change) — these are stale text
pointers, not broken functionality. `backlog/tasks/`/`backlog/completed/tasks/`/every
`DECISIONS.md` also match the old path but are explicitly out of scope per `doc-standards`
(append-only history / point-in-time records, not current-state documentation). Not fixed inline
during improvement-168 since it wasn't part of that issue's approved plan (root `CLAUDE.md`'s
own pointers + the generator script only). Mechanical fix once picked up: grep+replace
`<module>/CLAUDE.md` → `.claude/rules/<module>.md` across the ~8 listed files. Two more stale links, found 2026-10-22 and not listed above, sit in `.claude/rules/platform-commons.md` (`marketplace-orchestrator/CLAUDE.md`) and `.claude/rules/user-spring-boot-starter.md` (`marketplace-app/CLAUDE.md`). Re-measured 2026-11-11: the real scope is more than twenty current-state files, not about 8 -- also `.claude/rules.md` (`scripts/CLAUDE.md`, `playwright/CLAUDE.md`, neither exists), several `.claude/rules/*.md`, `INFRASTRUCTURE.md`, `scripts/*/run.sh`, `integration-tests` sources, `AuthorizationService.java`, and generated files (`adr-index.md`, `architecture-map.html`, `architecture-model.json`) that must be fixed at their source. Not a plain search-and-replace: each place needs the right replacement target decided, so it needs its own plan.

### 15. (partly done 2026-11-15) Apply improvement-170's "always header" policy to real `pom.xml`/Liquibase/Java files, repo-wide (found during improvement-170, 2026-08-25)

Done 2026-11-15 (improvement-256) for the part covering the headers of `pom.xml` and the class-level Javadoc. Still open: the header shape of a single Liquibase change file stays undesigned.

`module-doc-standards/SKILL.md` (per improvement-170's item 8) now requires every `pom.xml`, every
Liquibase master changelog + change file, and every Java class to always carry a header/Javadoc —
no "self-explanatory, skip it" exception for any of them. The rule was written into the skill but
never applied to the real files: the 11 real `pom.xml` files, the real Liquibase master changelogs,
and Java classes across the repo currently don't comply.

Not fixed inline: this is a repo-wide sweep (11 `pom.xml` files + Liquibase changelogs + Java
classes across every module), far bigger than improvement-170's own scope (which only designed the
rule), and one sub-decision — the individual Liquibase change-file header shape — is still "not yet
designed" per improvement-170 itself, so those specific files can't proceed until that's resolved.
`pom.xml` and Liquibase master changelogs already have a defined shape and could start immediately
once picked up. Needs its own sizing/sequencing decision (one pass covering everything vs. file-type
by file-type vs. opportunistic-only) before being sized as real work.

### 16. `docs/architecture/data/*.md` content-governance and the orphaned "Canonical ownership table" both remain undocumented (found during improvement-170, 2026-08-25)

No skill currently governs what `docs/architecture/data/arch-embed-index.md`/`runtime-notes.md`'s
own prose content should look like — item 2 of improvement-170 originally planned a new skill for
this (`.claude/nav/*.md` + `docs/architecture/data/*.md` + commands/rules/skills operational
tier), but the ambiguity ended up resolved differently (extending `infra-readme-standards`/
`infra-doc-standards` instead), leaving this specific piece untouched.

Separately, the old `doc-standards`' "Canonical ownership table" (module dependencies →
`architecture-map.html`, SPI mapping → same, ADR rationale → `DECISIONS.md`, task routing →
`context-loading.md`, situation routing → `flows.md`, backlog issue format, cross-cutting rules)
had no home once `doc-standards` split into `module-doc-standards`/`module-readme-standards` —
recoverable from `module-doc-standards/SKILL.md`'s pre-rewrite git history, not currently written
anywhere.

Neither blocks real work today; both need a deliberate design pass (new skill? extend an existing
one? a separate table document?) before being picked up.

### 17. `ProviderKind.SUPPORT` + mandatory `kind` field — possible simplification (found during improvement-179, 2026-09-02)

While debugging a Playwright failure where a non-privileged actor viewing their own already-`SUPPORT`
provider profile hit a false "unsaved changes" dialog (root cause: `kindField`'s item list excludes
`SUPPORT` for non-privileged actors, so `binder.readBean()` can't represent the actor's actual
current value), the user raised whether `SUPPORT` should exist at all — remove the enum value
entirely (and the `actingUserIsPrivileged`/`canSetSupport` privilege-gating it exists for, plus its
dedicated tests), and make `kind` nullable again instead of `NOT NULL`.

Not done now: this reverses a deliberate, already-shipped decision from `improvement-124` Batch B
("`kind NOT NULL` ... no `kind IS NULL` placeholder rows"), made specifically to remove the need for
a `kind IS NOT NULL` filter in three places — the Providers catalog repository query,
`OgMetaRequestListener`'s provider path, and `SitemapController`. Reintroducing a nullable `kind`
means reintroducing that filter in all three. Also loses the "official marketplace support contact"
business concept `SUPPORT` exists for (an admin/moderator-only anti-impersonation restriction, not
an arbitrary one — see `improvement-124`'s Part 1 item 4). Needs a real product decision, not a bug
fix — the narrow fix actually shipped for the immediate bug was `RadioButtonGroup.setItemEnabledProvider`
(keep `SUPPORT` in the item list — disabled, not hidden — when it's already the actor's current
value, so the field stays representable without granting the actor a way to freshly select it).

### 21. (done 2026-11-15) Trimmed rationale in `attachment-spring-boot-starter` has no `DECISIONS.md` entry to route to (found during improvement-183 item 11, 2026-09-09)

Done 2026-11-15 (improvement-256).

Two inline comments were trimmed during item 11's Javadoc/comment pass per the repo's ticket-number
ban (`AttachmentCleanupService.cleanup()`'s Javadoc cited `improvement-049 item 4`;
`AttachmentRepository`'s inline comment cited `improvement-054`), each carrying real design
rationale (DB-commit-before-S3-delete ordering in the cleanup flow; array-bind vs. `IN(:list)` for
an unbounded id set) that `module-doc-standards`' own "Where comment rationale that got trimmed
actually goes" table says belongs in that module's `DECISIONS.md` — which doesn't have an entry for
either yet. Needs a `/record-decision` pass to actually preserve the rationale, not just a one-line
pointer with nothing on the other end.

### 23. (done 2026-11-13) `taxonFilter.filter(Set::isEmpty).isPresent()` duplicated within each service's own `getFiltered`/`count` (found via an external review prompt re-checking `improvement-195` Phase 9, 2026-09-22)

Resolved by the category/city predicate change: `AdvertisementService` and `ProviderProfileService` no longer hold an empty-set guard in `getFiltered` or `count`, because the restriction is appended to the statement in SQL.

### 24. `integration-tests`: no global HikariCP pool-size cap across `@SpringBootTest` contexts risks Postgres `max_connections` exhaustion (found during improvement-199 Checkpoint 1, 2026-09-24)

Every distinct `@SpringBootTest(classes = {...})` signature in `integration-tests` gets its own
cached Spring `ApplicationContext` with its own HikariCP pool (default `maximum-pool-size=10`, overridden to 2
only on a few test classes); Spring's `DefaultContextCache` keeps every distinct context alive
for the rest of the `mvn test` run (default cache size 32, well above the ~18 distinct signatures
today), so their connection pools accumulate rather than being released between test classes.
Confirmed directly: adding `contact-spring-boot-starter`'s two new test classes (one more distinct
context) was enough to push a full-suite run over Postgres's `max_connections`, failing the
unrelated, pre-existing `ProviderProfileRepositoryTest` with `FATAL: sorry, too many clients
already`. Scoped fix applied to the new contact tests only (`spring.datasource.hikari.maximum-pool-size=2`
via `@TestPropertySource`, since they don't need concurrency) — the systemic gap (no cap for any
of the other ~18 contexts) remains and can recur the next time a new starter's own repository test
is added. The Testcontainers Postgres container now starts with `max_connections=300`, which covers today's ~18 contexts; a global default pool size across the `RepositoryTestAutoConfig` allow-list is still undecided.

### 25. No existing mechanism for entity-existence-based orphan cleanup, needed by `improvement-200` Phase 5 (found 2026-10-05)

`improvement-200`'s own spec (`private/features/F-06-reviews-ratings.md`) claims orphan cleanup for
`feedback`/`feedback_comment`/`feedback_aggregate` rows (no real FK to their owning
advertisement/provider-profile, since `entity_type`+`entity_id` targets whichever table the
`EntityType` names) is "handled by the existing cleanup-service scheduled-job pattern" — checked
directly, and no such pattern actually exists. `AuditCleanupService`/`AttachmentCleanupService`
(the only two existing `*CleanupService` classes) are both pure time/retention-based (delete rows
older than `CleanupProperties.retentionDays()`), not existence-based — neither checks whether a
referenced entity still exists. The one class that actually answers "does entity X of type Y still
exist" is `EntityExistenceService` (`marketplace-orchestrator`), today only used by the audit
timeline's display logic, never by any cleanup job. Structurally, `feedback-spring-boot-starter`
(or any starter) cannot call it directly — `EntityExistenceService`'s cross-port routing across
`AdvertisementPort`/`ProviderProfilePort`/`UserPort`/`TaxonPort` is itself orchestrator-layer logic,
and starters must not depend on `marketplace-orchestrator` (module import rules). The same
`entity_type`/`entity_id`-without-FK orphan risk already exists in `contact-spring-boot-starter`
today with zero cleanup mechanism of any kind — this is not feedback-specific. Needs a design
decision before sizing: a new orchestrator-level scheduled job (first of its kind — every existing
cleanup job lives entirely inside its own starter) that calls `EntityExistenceService` per
`EntityType` and deletes orphaned rows via each affected starter's own Port, vs. some other shape
not yet considered.

### 26. Unverified "background changes on scroll" report — root cause not confirmed, couldn't reproduce (found during improvement-203 manual testing, 2026-10-09)

User reported that on every tab, scrolling down past where visible content ends shows a background
color change. Investigated directly via real pixel evidence where possible: confirmed via a real
screenshot that advertisement/provider-profile cards use a pure white background
(`--app-surface-white`) against a slightly different page background (`--app-surface-page`), and
confirmed `.provider-profile-query-block` was missing its card styling entirely (fixed separately,
unrelated to this report once the user clarified the complaint was specifically about that). Ruled
out: no JS scroll listener exists anywhere in the frontend source (grepped); no CSS `transition`
property is tied to scroll position. Tried and reverted: making `--app-surface-page` equal to
`--app-surface-white` (user rejected — "makes everything plain", wanted original colors kept).
Applied and kept: `overscroll-behavior-y: none` plus `min-height: 100%` on `html, body` — the
standard, zero-visual-impact prevention for the native browser/OS "rubber-band" bounce effect at
the end of scrollable content, which is the most likely remaining explanation given everything else
was ruled out — but this was never actually confirmed to fix the user's real complaint, since the
sandboxed headless Linux Chromium environment used for all Playwright verification in this session
cannot render OS-level overscroll bounce at all (confirmed: it's a trackpad/macOS/Safari-class
effect, not reproducible via static screenshots regardless of scroll position). A same-session
lead not pursued further: Playwright's WebKit browser channel renders its own scroll/bounce
behavior independent of the OS compositor and might reproduce this even headless on Linux — the
official `mcr.microsoft.com/playwright` image this repo already uses ships WebKit alongside
Chromium, but `playwright.config.js` has no `projects` entry selecting it, and building a
real repro (real scroll gesture via `mouse.wheel()`, multi-frame screenshot capture, comparing
pixel colors frame-by-frame) was not attempted. Needs, before this can be verified either way: a
WebKit-based diagnostic script (not part of the main spec suite), or direct user confirmation
(screen recording, or exact OS/browser/input-device details) of whether the applied
`overscroll-behavior-y` fix actually resolved what they were seeing.

### 28. `feedback-spring-boot-starter`'s `01-feedback-schema` changeset mutated in place across 3 commits instead of adding new changesets (found during improvement-203 CI verification, 2026-10-10)

`feedback-spring-boot-starter/src/main/resources/db/feedback-changelog/changes/01-feedback-schema.xml`
has a single `changeSet id="01-feedback-schema"` whose body was edited three times across
history (Phase 1 creating `feedback`/`feedback_aggregate`, Phase 3 adding `feedback_comment`, the
comment-tree-collapse redesign adding `feedback_content`/`feedback_rating`) instead of each change
getting its own new changeset file. On any Postgres volume that already ran this changeset before
a later edit landed, Liquibase silently updates the stored checksum without re-executing the
changeset body, permanently missing the newer tables with no startup error — surfaced as `relation
"feedback_content" does not exist` against the CI e2e stack's long-lived volume. Resolved for that
one case via `scripts/ci.sh --reset-e2e-db` (full volume wipe, picks up the current full schema).
Not fixed at the source (splitting the missing tables into proper new changeset files) — the app
has no real deployed/persisted environment yet where this would matter, so retrofitting immutable
changesets for a hypothetical future prod deploy isn't worth doing now.

### 29. `updateButtons()` body byte-identical across 5 `*FormModeHandler`/`*FormOverlayModeHandler` classes (found during improvement-207 code-review re-verification, 2026-10-13)

`SettingsFormModeHandler`, `AccountNameFormModeHandler`, `ProviderProfileFormOverlayModeHandler`,
`AdvertisementFormOverlayModeHandler`, and `AbstractTaxonFormOverlayModeHandler` each carry the
same 3-line `updateButtons(boolean hasChanges)` body (`saveButton.setEnabled`,
`discardButton.setEnabled`, `BeforeUnloadUtil.sync`) — pre-existing in 4 of the 5 before this
session, extended to the 5th (`SettingsFormModeHandler`) to match the established pattern rather
than introduced by it. Their shared base, `AbstractFormOverlayModeHandler`, has no
`saveButton`/`discardButton` fields today to anchor a hoisted shared method. Not fixed inline:
hoisting this requires touching the shared base class plus all 5 subclasses, outside the scope of
the bug fix (a missing `BeforeUnloadUtil.sync` call) that surfaced it. Needs a design decision
(add `saveButton`/`discardButton` fields to the base class, or a template-method hook) before
sizing.

### 30. `BeforeUnloadUtil.sync()` called with no dedup on every field-level change across all `*FormModeHandler` classes (found during improvement-207 code-review re-verification, 2026-10-13)

`BeforeUnloadUtil.sync(boolean)` does an unconditional `ui.getPage().executeJs(...)` client
round-trip every call, with no memoization of the last-synced value — every one of the 5 handler
classes in entry 29 above calls it this way, so a form with N observed fields can trigger N
redundant JS round-trips for what is really one boolean flip. Pre-existing across every sibling
handler, not introduced by this session's fix. Not fixed inline: deduping requires either a
stateful check inside `BeforeUnloadUtil` itself (shared static utility, no instance state today)
or at each of the 5+ call sites — a design decision on where the dedup state lives, not a
mechanical one-file fix.

### 31. Level 3 matrix scenarios copy the same helpers into every class (found during improvement-219, 2026-10-22)

The `*MatrixScenarioTest` classes in `integration-tests/.../level3/restapi` each carry private copies
of `moderatorOf`, `etagOf`, `bearer`, `historyEntries` and `oldestSnapshotId` (about a dozen copies
in total). They belong in `AbstractRestApiScenarioTest` or a small `support/` helper once a decision
is made on how that should look. Entries 6 and 7 are the same kind of duplication at Level 1.

### 32. No REST test for the 48-hour edit-window 409 of feedback edits (found during improvement-219, 2026-10-22)

`updateFeedback`, `updateFeedbackReply` and `deleteFeedbackReply` answer 409 once
`FeedbackEditPolicy.MAX_EDIT_AGE` (48 hours) has passed. A REST scenario cannot move the clock. Options:
a `Clock` bean in the feedback starter so a Level 3 test can age a record, or a Level 1 service test
with a record whose `created_at` is older than the window. It needs a design decision before sizing.

### 34. The MCP endpoint path `/mcp` is written in `McpSecurityConfig` and again in `application.yml` (found during improvement-232, 2026-11-03)

`McpSecurityConfig` matches the literal `/mcp` for its stateless security chain, while the path of the
endpoint itself is set by the `spring.ai.mcp.server` settings in `marketplace-app`'s
`application.yml`. Changing one without the other would leave the endpoint under the wrong chain.
It needs a decision: read the configured path in the security config, or document the coupling.

### 35. The architecture-map generator writes `ADR-NNN` ids into the generated pointer `DECISIONS.md` files, which the markdown rule forbids (found during improvement-232, 2026-11-03)

`.claude/rules.md` says markdown files never cite a specific ADR number, but the generated
pointer-only `DECISIONS.md` of the modules without their own decisions lists `ADR-NNN` rows by design
(they are generated, never hand-edited). Either the generator changes what it prints or the rule names
an exception for generated pointer files; the owner has to decide which.

### 36. (done 2026-11-15) A confirmed feedback violation is documented as permanent, but approve moves it back to visible (found during improvement-235, 2026-11-06)

Done 2026-11-15 (improvement-256).

The `FeedbackPort` Javadoc for `confirmFeedbackViolation`/`confirmCommentViolation` and the feedback
starter's rules file say a confirmed violation stays censored forever. `FeedbackService.approveFeedback`
and `approveComment` accept `HIDDEN` and `CONFIRMED_HIDDEN` as source states and set `NEW`, and the
moderation view always offers the approve button. Either the code is right and the wording changes, or
the wording is right and `CONFIRMED_HIDDEN` leaves the approve source states (a behaviour change). It is
a moderation rule, so the owner has to decide which.

### 37. (done 2026-11-15) Multi-line comments in integration-tests need their rationale moved to a canonical home before trimming (found during improvement-235, 2026-11-06)

Done 2026-11-15 (improvement-256).

`TestDataCleaner` (class, `cleanTables`, `cleanAll`), the level 2 tests `FeedbackAccessServiceTest` and
`FeedbackCommentWriteServiceTest` (class and nested stub config Javadoc) and four comments in
`integration-tests/pom.xml` are multi-line blocks, one of them naming a ticket and one naming
packages that no longer exist. The comment rule wants one line or none, and the facts they carry
(why cleanup skips missing tables, why the stub `UiLabelHook` exists, why the pom lists the starters)
must first get a home in the module rules file or the README, then the comments shrink to one line.

### 38. The REST API limits only key issuing and writes, not reads (found during improvement-235, 2026-11-06)

`BasicLoginRateLimitFilter` guards `POST /api/api-keys` and `ApiWriteRateLimitFilter` guards writes;
`GET` list endpoints, which accept filters and page numbers that reach PostgreSQL, have no limit. It
needs a policy decision first (per key, per address, which endpoints, what numbers) before any code.

### 39. One unexplained failure of a Level 3 promotion scenario in a full integration run (found during improvement-235, 2026-11-06)

`PromotedProviderProfileScenarioTest.list_sortWithoutPromoted_mergesThePromotedIntoTheOrdinaryOrder`
once failed in a full run (`$[0].id` expected the newer profile, got the older one) and passed alone
and in two later full runs. Nothing explains the swap: both profiles are created over a second apart
and the query orders by `created_at DESC, id DESC`. If it fails again, capture the SQL and both
`created_at` values before touching the test.

### 40. Reviews a deleted user wrote on other profiles stay behind (found during improvement-239, 2026-11-06)

`UserDeleteService` cascades the user's own advertisements, provider profile and API keys, then
soft-deletes the account; the retention purge removes the row later. `feedback.author_id` and
`feedback_comment.author_id` have no foreign key, so the reviews and replies the user wrote on other
profiles stay, and their author shows with the "deleted" mark like any historical actor. Removing them
is a product decision (privacy of the author's text against the stability of other profiles' ratings)
and a larger change: each affected profile needs its aggregate recounted and its promotion refreshed,
and the cascade needs a feedback delete by author next to the one by owning entity. Decide first
whether they go on deletion, on purge, or stay.

### 41. A review written while its profile is being deleted can stay behind (found during improvement-246, 2026-11-09)

`FeedbackRepository.deleteByEntity` runs as one statement with one snapshot and there is no foreign key to the profile, so a review inserted by another transaction after that snapshot stays, with a recomputed aggregate row, and no profile. Not checked: whether `FeedbackWriteService` re-checks that the profile exists inside its own transaction. A test with two parallel transactions decides it; a lock on the profile row is the fix if it is real. Severity Low.

### 44. Existing databases keep what the changelogs no longer create (found during improvement-246, 2026-11-09)

The changelogs are edited in place with `validCheckSum ANY`, so a database created before an edit keeps removed columns and indexes (`promotion_placement.valid_from` and `valid_until`, `taxon_assignment.assigned_by`, the removed indexes) and does not get a restored one (`idx_advertisement_title`). The code works on both shapes. Before the first release with a database that cannot be reset, write a baseline changelog. The unique constraints on `feedback.content_id` and `feedback_comment.content_id` follow the same rule: only a database created from the current changelog has them, an existing one needs a reset.

### 45. Promotion lookups read every placement of the entity type (found during improvement-246, 2026-11-09)

`PromotionCatalogService.promotedPlacements` loads all placements of the type for each list page and for each single-profile detail; with the "promoted only" filter both the page and the count read them. The size follows the number of profiles that pass the top-rated rule. Not measured; fetch placements for the page's ids only if the table grows.

### 46. Smaller leftovers of the debt investigation (found during improvement-246, 2026-11-09)

- The four standards skills repeat a shared procedure (about 560 tokens when two load together); one shared procedure referenced by both would remove it, at the cost of skills that are no longer self-contained.
- `scripts/ci/run.sh` has three `--no-*` skip flags that could be one mechanism, and two Maven cache volumes (`ci-m2-cache`, `ci-maven-cache`) whose redundancy was not checked.
- The ADR index cannot drop its 14 superseded rows: the architecture map builds its decision list from the same file.
- Still in the always-loaded `.claude/rules.md`: the Scripts section and 12 warning-sign rules that have a file trigger; moving them is not worth it while a rule file is not loaded on a `Write`.
- Not run: whether the compiler plugin ignores `source/target` once `release` is set (`mvn -X compile`), and `mvn dependency:analyze` for undeclared dependencies.

### 47. The first attempt of the e2e setup test still fails now and then, and the retry hides it (found while closing entry 14/42/43, 2026-11-12)

In full CI runs the first attempt of `adminEn signs up` (`playwright/e2e/global.setup.js`) sometimes fails at its first click: the `Sign Up` button is not there within the 10 s action timeout; the retry passes, so the run is green with "1 flaky". The run history shows it since at least 30 Oct, and in about half of the runs. Not reproducible by hand: 9 of 9 first attempts passed on a cold app with an empty database, idle, with 4 busy cores (load average 7), and under memory, disk and CPU pressure together. Excluded by measurement: bundle size, service worker, tracing, cold JVM, empty database, the Basic-auth probe, the external font. A trace of a failed attempt shows the page still in its loading state while the first UIDL request has no answer, and no error in the application log. Next step if it matters: sample CPU, memory and disk of the containers during the first two minutes of the e2e stage, so the next failure comes with data. An earlier investigation of this was confounded by a broken theme stylesheet (fixed).

### 48. Two accuracy leftovers of a review: the feedback table remarks and the audit index comment (found while closing improvement-254, 2026-11-13)

- The remarks in `feedback-spring-boot-starter/src/main/resources/db/feedback-changelog/changes/01-feedback-schema.xml` say a `feedback_content` row belongs to exactly one entry or reply and that "exactly one" holds for both `content_id` columns; the schema only has a `UNIQUE` constraint inside each table, and the service creates one content row per entry or reply (no path reuses one). Rewrite the three remarks to "unique within this table" plus that the service creates one content row per owner, and the matching sentence in `.claude/rules/feedback-spring-boot-starter.md` ("Schema"). No trigger, no schema change; the base changeset is edited in place.
- The comment of `idx_audit_created_at` in `audit-spring-boot-starter/src/main/resources/db/audit-changelog/changes/01-audit-schema.xml` credits the index with the timeline's newest-first order; the timeline query sorts the result of a window-function CTE and no plan was recorded. Measure with `EXPLAIN (ANALYZE, BUFFERS)` for `deleteOlderThan` and `findTimeline` on a few thousand seeded rows; then the comment names only the purge, or the index goes, or the comment stays.
- Why deferred: neither changes behaviour; judged not critical.

### 49. (done 2026-11-15) Fold the older dated `Update` notes of the `DECISIONS.md` files into their records (found during the last documentation sweep, 2026-11-15)

Done 2026-11-15: every older layered note (written as `Update`, `Update (date)` or `Amendment`) in marketplace-app, platform-commons, scripts, taxon-spring-boot-starter, docs/architecture/scripts and query-lib DECISIONS.md is folded into its record per `.claude/rules/adr.md`; a final `git grep` for `^\*\*(Update|Correction|Amendment)` in `*DECISIONS.md` finds none. The count in this entry looked only for `Update`; two of the notes were written as `Amendment`.

The decision-record policy in `.claude/rules/adr.md` says a record is edited in place to the current
truth: drift of names, paths, versions or counts is fixed in the text and the `Verified` line is
stamped; a change of the decision rewrites the text, sets `Changed` and appends a `History` line.
Layered `Update`, `Correction` and `Amendment` notes are forbidden. The notes added during the last
documentation sweep were folded in. Still open:

(a) The older `**Update (date):**`-style notes that already existed before the sweep. Counted on
2026-11-15 with `git grep -c -E '^\*\*Update' -- '*DECISIONS.md'`: `marketplace-app/DECISIONS.md` 12,
`platform-commons/DECISIONS.md` 1, `scripts/DECISIONS.md` 1, `taxon-spring-boot-starter/DECISIONS.md` 1;
total 15.

(b) Notes in `marketplace-app/DECISIONS.md` that correct claims inside older dated notes and could not
be migrated without touching those older notes. Two sit under the record "Activity/restore moved from
an 'Activity' tab to a stacked nested overlay": the `**Update:**` stating that
`ADVERTISEMENT_ACTIVITY_PARENT_LABEL` does not exist, and the `**Update (2026-07-29):**` replacing the
"insert a View link" approach. A third, the undated `**Update:**` about the city flow helpers
(`assertCardHasCity`, `assertViewOverlayHasCity`), sits under the record "F-03 listing types
(Offer/Request/Product)".

Approach: per file, classify each note as drift (fold it into the main text and stamp `Verified`) or
changed decision (rewrite the main text, set `Changed`, append a `History` line, with a reason only when
the record, the code or a commit states it), then delete the note. A record fully taken over by another
gets `Superseded by ADR-NNN (module)`. Regenerate `.claude/nav/adr-index.md` in the same change. Do it per
file when a record is next touched, or as one dedicated sweep.

Why deferred: no behaviour risk; many files and records, and it does not fit the closed documentation
task.

Priority: lowest. Size: medium.

### 50. Multi-line comment blocks in the script that lists the tooling folders (found during a documentation sync, 2026-11-29)

`docs/architecture/scripts/model/tooling-dirs.sh` keeps several comment blocks of more than one line above
its settings and inside one function, against the one-line rule; each carries a reason that has to move to
its canonical home before the block is shortened.

Why deferred: the change that surfaced it touched only the file-order list. Priority: lowest. Size: small.

### 52. A history restore of an advertisement can silently keep the current photos (found while planning the restore of deleted advertisements, 2026-12-11)

The attachment cleanup erases gallery snapshots by their own age (the retention period), not by the age of
the history entry that refers to them. When the gallery has not changed for longer than that,
`SnapshotRestoreService.restoreGallery` finds no urls, restores the text and leaves the current photos,
with no message. Seen in the code, not reproduced.

Why deferred: it belongs to the history restore, which the change that surfaced it does not touch; the fix
needs a decision (keep a snapshot while a history entry refers to it, or tell the user). Priority: low. Size: medium.

### 53. The URL client lookup caches refusals and unreachable addresses, which the client ID metadata document draft forbids (found during improvement-280, 2026-12-18)

`CimdRegisteredClientRepository` remembers a refused document and an unreachable address for a minute
(`refused`, `unreachable`). Section 6.2 of draft-ietf-oauth-client-id-metadata-document-03 says the
authorization server MUST NOT cache error responses nor invalid or malformed documents, and allows rate
limiting instead; the per-address fetch limit already exists. Removing the two caches changes the
auth module rule that a refused document is not fetched again for a minute and the tests
`refusedDocumentIsNotFetchedAgainWithinTheWindow`, `unreachableDocumentIsNotFetchedAgainWithinTheWindow` and
`goneDocumentIsNotFetchedAgainWithinTheWindow`, and it lets each repeated request take a fetch permit again.

Why deferred: the change that surfaced it only bounded the length of a client id before it reaches the caches;
dropping the caches is a design decision about repeated fetches against the draft. Priority: low. Size: medium.

Related: [improvement-276](improvement-276-stale-lists-after-changes-by-other-users.md) (restore of deleted entries, "already restored" messages).

### 54. A name made only of non-breaking spaces is accepted everywhere (found during improvement-280, 2026-12-20)

`@NotBlank`, `isBlank()` and `strip()` all use Java's meaning of whitespace, which leaves out U+00A0,
U+2007 and U+202F, so a name or title made only of them is stored and shown as empty.

Why deferred: whether any invisible text counts as blank is a product decision. Priority: low. Size: small.

### 55. A provider profile preview loading while its user is saved can keep the old name (found during improvement-280, 2026-12-20)

`PublicContentCacheConfig` drops the whole `providerProfileOgCache` on a user change, which does not
cover an entry that is still loading; the old name can then be served until the entry expires (5 minutes).

Why deferred: an older behaviour with a short life; not verified by a test. Priority: low. Size: small.

## Operational notes
- token_cost_review: n/a
- token_cost_research: n/a
- token_cost_verification: n/a
- review_signal_ratio: n/a (no review ran; a deep review was judged not needed for a diff of two tests and two constraints)
- context_loading_task_type: n/a
- context_loading_consulted: n/a
- context_loading_matched: n/a
- flows_situation: n/a
- flows_chosen: n/a
- flows_matched: n/a
- haiku_decomposition_used: yes
- haiku_decomposition_dispatch_count: 1
- haiku_decomposition_rework_needed: 0 / 1
- adrs_referenced: none

### Agent calls
- two exact file edits (schema constraints, .dockerignore) | subagent_type=general-purpose (haiku) | tokens=68994 | tool_uses=7 | duration_s=35 | mode=background | batch=solo

### Script/command runs
- scripts/build-and-test.sh --no-unit --integration | duration_s=480 | mode=background | result=pass
- scripts/build-and-test.sh --no-unit --integration-test FeedbackRepositoryTest | duration_s=168 | mode=background | result=pass
