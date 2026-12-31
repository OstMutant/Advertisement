# feedback-spring-boot-starter

Auto-configures rating and text feedback on an owning entity (today a provider profile), with its moderation.

## What it provides

- One entry per author and entity, editable within an edit window, and at most one reply to it.
- A create may carry the caller's existence predicate, appended to the insert, so nothing is written for an owner being
  deleted.
- A rating aggregate per entity, kept up to date by every write that changes which ratings are visible, and the entities
  of a type that reach given thresholds.
- Daily limits on entries and replies.
- Moderation: flag, approve, confirm and reject, and one paged queue of entries and replies.
- Removal of all feedback of one owning entity.
- **SPI implementation:** `FeedbackPort` (`platform-commons`), consumed by `marketplace-orchestrator`.

## Data flow

A `FeedbackPort` call goes to `FeedbackPortImpl`, then `FeedbackService`, then `FeedbackRepository`, which reads and
writes the feedback tables (plain saves go through its `*CrudRepository` classes).

- A saved text passes `HtmlSanitizer` first; a new entry or reply is then counted by a `RateLimiter`.
- A write that changes a rating or its visibility ends with `feedback_aggregate` recomputed in the same transaction;
  removing all of an entity's feedback deletes its row.
- The moderation queue's filter by author name asks `UserPort` for the ids.

## Dependencies

- `platform-commons` — `FeedbackPort` and its types (`feedback.*`), `EntityType`, `StaleWriteException`,
  `RateLimiter` (counted through `CounterPort` when a counter starter is installed, in memory otherwise), and `UserPort`
  for the author filter: with no user starter that filter finds nothing.
- `html-sanitizer-lib` — the texts of entries and replies.
- `query-lib` — the filter and sort of the moderation queue, and pagination.
- No Maven dependency on any sibling starter (enforced by this module's own `maven-enforcer-plugin` rule).
