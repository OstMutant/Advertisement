# feedback-spring-boot-starter

Auto-configures rating+text feedback on an owning entity (today a provider profile): one entry per
author and entity, edits only inside a 48-hour window, a rating aggregate per entity, and
moderation of entries and replies. It is its own starter, mirroring `contact-spring-boot-starter`,
so no domain starter has to reach across the sibling-starter boundary ([`.claude/rules.md`](../.claude/rules.md)'s "no
direct imports between sibling modules") to resolve it.

## What it provides

- Create/edit for `feedback`, enforced at most one entry per `(author_id, entity_type,
  entity_id)` via the `idx_feedback_author_entity` unique index; edits are rejected once the
  entry is older than the 48h edit window (`FeedbackService.checkWithinEditWindow`); text is
  sanitized via `html-sanitizer-lib`'s `HtmlSanitizer.sanitizeRequired`, which refuses a text with no visible characters. A stale `version` on save is translated
  from Spring Data JDBC's `OptimisticLockingFailureException` into `StaleWriteException` in
  `FeedbackRepository.saveContent`.
- `feedback_aggregate` — `avg_rating`/`review_count` recomputed and upserted in the same
  transaction as every feedback write (`FeedbackRepository.upsertAggregate`, which takes a per-entity advisory lock first so overlapping writes of one entity do not overwrite each other's count); no column is added
  to `provider_profile`/`advertisement` for this.
- A query for the entities of a type whose stored average (one decimal, as users see it) and visible
  review count reach two thresholds, read from `feedback_aggregate` alone.
- Creating a review or a reply appends the `SqlPredicate` its caller passes (the orchestrator builds it from `ProviderProfilePort.existsPredicate`) to its own `INSERT`, so neither is written for an owner being deleted.
- **SPI implementation:** `FeedbackPort` (`platform-commons`), consumed by
  `marketplace-orchestrator`'s `FeedbackAccessService`/`FeedbackCommentWriteService`, in turn
  wired into `marketplace-app`'s `FeedbackPanel`/`FeedbackReplyPanel`/`ModerationView`.

## Data flow

A caller (via `FeedbackPort`) passes an `(EntityType, Long entityId)` pair plus the feedback
payload. `FeedbackPortImpl` delegates straight through to `FeedbackService`, which resolves
persistence through `FeedbackRepository`:
- `save` looks up the existing entry by `dto.id()` first (create vs.
  edit-within-window), sanitizes the text with `HtmlSanitizer.sanitizeRequired`, which refuses a text with no visible characters, then writes `feedback` and recomputes
  `feedback_aggregate` in one `@Transactional` method. A create with a non-null existence predicate
  inserts the link row through `FeedbackRepository.saveLinkIfEntityExists`; an empty result throws
  `NoSuchElementException`.
- `existsByAuthor` tells whether an author already has an entry on the entity, whatever its
  moderation status or page in the list.
- A feedback has at most one reply (`saveComment`/`deleteComment`); `MAX_FEEDBACK_PER_DAY` (10)
  and `MAX_COMMENTS_PER_DAY` (30) cap daily submissions per author.
- Moderation: `flagFeedback`/`flagComment` hide an entry pending review; `approve*` makes a hidden
  one visible again, `confirm*Violation` keeps it hidden permanently, `reject*` removes it; the
  hidden and confirmed-violation lists and the filtered, sorted and paged
  `findModerationQueue`/`countModerationQueue` feed the moderator queue.
- `deleteByEntity` hard-deletes every entry of one owning entity with its reply, rating and
  content rows and the entity's `feedback_aggregate` row, in one `@Transactional` call.
- `findForEntity`/`count` read paginated entries for one owning entity, ordered by `created_at
  DESC`, then `id DESC`.
- `getAggregate` reads the denormalized `feedback_aggregate` row, or a zero-value default when no
  feedback exists yet for that entity.

## Dependencies

- `platform-commons` — `FeedbackPort`/`FeedbackDto`/`FeedbackSaveDto`/`FeedbackAggregateDto`/
  `FeedbackModerationStatus` (`feedback.*`) is this module's own compile-time contract;
  `EntityType` (`core.model`) is the generic entity key; `StaleWriteException` (`core`) is the
  optimistic-lock failure type this module's repository translates into.
- `html-sanitizer-lib` — sanitizes the entry and reply text (`feedback_content.content_text`).
- `query-lib` — the pagination clause of the entity-feedback read.
- No Maven dependency on any sibling starter (enforced by this module's own `maven-enforcer-plugin`
  rule) — resolution stays entity-type/entity-id generic, never a direct call into
  `provider-profile-spring-boot-starter`/`advertisement-spring-boot-starter`.
