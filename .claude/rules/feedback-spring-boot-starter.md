---
paths: ["feedback-spring-boot-starter/**"]
---

## feedback-spring-boot-starter

Auto-configures the Feedback domain. Active whenever the jar is on the classpath.

Java package root: `org.ost.feedback`

---

## What it owns

What each class does is its class comment; no list of classes is kept here. Before adding a class or looking for
one, print the list from the code:

    bash .claude/nav/scripts/list-classes.sh feedback-spring-boot-starter

Without a shell, search this module's sources for the class comments.

**Autoconfiguration entry point:** `FeedbackAutoConfiguration`

---

## Schema

Liquibase changelog: `db/feedback-changelog/feedback-changelog-master.xml`
Tables: `feedback_content`, `feedback`, `feedback_rating`, `feedback_comment`, `feedback_aggregate`

---

## Key constraints

- `FeedbackPort`/`FeedbackDto`/`FeedbackSaveDto`/`FeedbackCommentDto`/`FeedbackAggregateDto`/
  `FeedbackModerationStatus` live in `platform-commons`'s own `feedback.spi`/`feedback.dto`/
  `feedback.model` packages.
- Resolution stays entity-type/entity-id
  generic, never a direct call into `provider-profile-spring-boot-starter`/
  `advertisement-spring-boot-starter`.
- `FeedbackModerationStatus` has three values: `NEW` (visible by default), `HIDDEN` (pending
  moderator review after a report), `CONFIRMED_HIDDEN` (a moderator's confirmation of a genuine
  violation — left out of the moderation queue's default view and still rendered as the same
  censored placeholder as `HIDDEN`, per `isHidden()`; an approval can still restore it).
- `FeedbackRepository.upsertAggregate` only counts `feedback_content.moderation_status = 'NEW'`
  rows — a hidden or confirmed-violation entry never inflates the public `avg_rating`/
  `review_count`; the aggregate is recomputed in the same transaction as every feedback write,
  flag, and approve. `upsertAggregate` first takes a transaction-scoped advisory lock on the owning entity as its own statement, so the recount sees every concurrent write of that entity already committed.
- No FK cascade between `feedback`/`feedback_rating`/`feedback_comment`/`feedback_content` — hard
  deletes (`deleteCommentHard`, `deleteFeedbackHard`, and `deleteByEntity` for every entry of one
  owning entity plus its `feedback_aggregate` row) issue each `DELETE` explicitly, in FK-safe order.
- Who may write the single reply (only the reviewed provider-profile's owner) is **not** enforced
  in this starter — that authorization check lives in `marketplace-orchestrator`'s
  `FeedbackCommentWriteService`, since this starter must not depend on `ProviderProfilePort`. This
  starter only enforces the mechanical "at most one reply" invariant (the DB `UNIQUE` constraint)
  and the shared 48h edit window.
- `FeedbackPortImpl` is pure delegation — no business logic inside the port.
- Creating a review or a reply appends the `SqlPredicate` its caller passes (the orchestrator builds it from `ProviderProfilePort.existsPredicate`) to its own `INSERT`, so neither is written for an owner being deleted.
- Split out as its own bounded context for the reason `contact-spring-boot-starter` is
  (`.claude/rules/contact-spring-boot-starter.md`), not folded into
  `provider-profile-spring-boot-starter`/`advertisement-spring-boot-starter`.
