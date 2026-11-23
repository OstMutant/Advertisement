# Architecture & Technical Decisions — query-lib

---

## ADR-001: Renamed from query-starter to query-lib — plain Java library, no Spring autoconfiguration
**Status:** Accepted

**Context:** The `-starter` suffix implies Spring Boot autoconfiguration. This module provides
none — it is a static SQL helper library used directly by repositories as `private static final`
constants. Repositories need dynamic filter/sort SQL without coupling to Spring context (to allow
pure JUnit testing without an application context).

**Decision:** Module renamed to `query-lib`. It provides only `SqlFilterBuilder`, `SqlBoundFilter`,
`SqlCondition`, `SqlFilterBinding`, `SqlFilterMapping`, `SqlOperator`, `OrderByBuilder`,
`PaginationSqlBuilder` (added later), and `SortField` (added later). No
`@AutoConfiguration`, no Spring beans, no `META-INF/spring` registration.

**Consequences:**
- Consumers import the artifact as a plain library dependency, not as a starter.
- Unit-testable without Spring context.
- Domain concerns cannot leak into the infrastructure layer through this library.

---

## ADR-003: API scope frozen — no DSL extensions
**Status:** Accepted

**Changed:** 2026-07-13
**Applied:** 1

**Context:** The query DSL is sufficient for the current filter/sort patterns. Adding JOIN DSL,
expression ASTs, or generic pagination abstractions would increase complexity without benefit.
Every repository, however, needs the same `LIMIT :limit OFFSET :offset` snippet for a `Pageable`,
and repeating it would be copy-paste.

**Decision:** The API is frozen at its current abstraction level. Explicitly out of scope:
JOIN DSL, expression AST, automatic query rewriting, conditional param helpers, generic
pagination abstractions. The one pagination exception is
`PaginationSqlBuilder.pageLimit(params, pageable)` in `org.ost.query.sort`: a single-method
`LIMIT`/`OFFSET` clause builder (no page-count math, no response wrapping) that returns an empty
string for a null or unpaged `Pageable`.

**Consequences:** If you feel the urge to add a new abstraction to query-lib beyond
`PaginationSqlBuilder`'s narrow scope, write raw SQL in the repository instead.

**History:**
- 2026-07-13: was no pagination helper at all (generic pagination abstractions out of scope); now `PaginationSqlBuilder.pageLimit` is the single allowed exception; reason: every repository needed the exact same `LIMIT :limit OFFSET :offset` snippet, so extracting it avoided copy-paste

---

## ADR-004: Null-safe conditions — null filter value skips condition
**Status:** Accepted

**Context:** Filter DTOs have optional fields. Without null-safety at the condition level,
every repository would need per-field null checks.

**Decision:** All `SqlCondition` factory methods (`like`, `equalsTo`, `after`, `before`, `inSet`)
are null-safe. A null filter value silently skips the condition.

**Consequences:** Callers do not need null guards before building filter conditions.

---

## ADR-005: `SqlOperator.ANY_OF` / `SqlCondition.anyOf(Set<Long>)` — a second `IN`-shaped operator, for id sets specifically

**Status:** Accepted

**Context:** The Timeline actor filter needed to match "any of N selected user ids" —
`Set<Long>` — against
`audit_log.actor_id`. `SqlCondition.inSet()` (ADR-004's sibling) already covers "match any of a
set," but is typed `<E extends Enum<E>>` and hardcodes `Enum::name` as its value mapper — it
cannot take a `Set<Long>` as-is, and a same-named overload isn't possible: `Set<E>` and `Set<Long>`
erase to the same raw `Set` parameter type, so `inSet(SqlFilterMapping, Set<Long>)` would be a
compile-time erasure clash against the existing generic method, not a valid overload. Separately,
`inSet()`'s `IN (:param)` template (`SqlOperator.IN`) is safe for enum sets (fixed, tiny
cardinality — 4 `EntityType` values, a handful of `ActionType` values) but is exactly the unbounded
-placeholder-expansion shape already fixed twice elsewhere in this codebase for `Set<Long>`-typed
id filters, whose cardinality is caller-controlled and not bounded the same way.

**Decision:** New `SqlOperator.ANY_OF` (`"%s = ANY(:%s)"`) and `SqlCondition.anyOf(SqlFilterMapping,
Set<Long>)` (array-bind via `.toArray(new Long[0])`, matching every other `= ANY()` call site in
this codebase) — a distinct name and operator, not an `inSet` overload, for the two reasons above:
the erasure clash, and the deliberate operator difference (`= ANY()`, not `IN`) for an
unbounded-cardinality `Set<Long>` versus `inSet()`'s small, fixed-cardinality enum sets. This is a
narrow, justified exception to ADR-003's API freeze — same shape as the `PaginationSqlBuilder`
amendment already logged there: reuses the existing `SqlCondition`/`SqlOperator` machinery
directly, adds no new abstraction layer, and closes a real gap (no existing factory method could
express this) rather than generalizing speculatively.

**Consequences:**
- `AuditLogRepository`'s `actorId`/`equalsTo` binding became `actorIds`/`anyOf` — `AuditTimelineFilterDto.actorId
  (Long)` → `actorIds (Set<Long>)`, matching the DTO's existing `entityTypes`/`actionTypes` shape.
- New `SqlConditionTest`/`SqlOperatorTest` cases cover `anyOf`/`ANY_OF` (non-empty, empty, null —
  same three-case shape as `inSet`'s own tests) plus a real-Postgres `AuditLogRepositoryTest` case
  proving `= ANY()` actually matches "any of N selected actors," not just a unit-level formatting
  check.
- Any *future* `Set<Long>`-typed filter needing "match any of" should reach for `anyOf()` directly,
  not reintroduce `IN (:set)` — this is now the established pattern for unbounded-cardinality id
  sets in query-lib, the same role `= ANY()` array-bind already plays for repository-level bulk
  lookups outside this library (`AttachmentRepository.findExistingUrls()`, `deleteByUrls()`, etc.).

---

## ADR-006: `anyOf`/`inSet` empty-input null (= "no restriction") must never back an access-narrowing predicate

**Status:** Accepted

**Changed:** 2026-11-15

**Context:** `TimelineView` built a non-admin's "restrict to my own activity" filter as `actorIds(Set.of())`
when the current user id wasn't resolvable yet. `SqlCondition.anyOf()` returns `null` on an empty
set, `SqlFilterBuilder` drops `null` conditions, so the predicate vanished and the non-admin saw
every actor's activity — fail-open, not fail-closed.

**Decision:** `anyOf()`/`inSet()`'s "empty input → no predicate" behavior stays as-is (correct for
their actual purpose: an optional, user-facing multi-select filter, where "nothing selected" means
"don't restrict"). No `mustMatchSomething` variant was added — the caller in question
(`TimelineView`) never has a genuine optional-filter use for `actorIds` when narrowing for
non-admins; it's a mandatory security parameter with a different, incompatible empty-input meaning
overloaded onto the same field. Fixed at the call site instead: `TimelineView.refresh()` fails
closed (empty feed, no query) unless `access.canView()` holds (a privileged user), so no query with
an empty security-narrowing set is built for a non-privileged user at all.

**Consequences:**
- **Rule for all future callers:** `anyOf`/`inSet` must never be handed an empty set to express
  "must match nothing" — they can't distinguish that from "no filter." Any access-narrowing
  predicate must guarantee a non-empty value upstream (or skip the query outright), never rely on
  the SQL layer to do it.
- If a genuine "must match nothing on empty" predicate is ever needed by more than one caller, add
  a dedicated method then (e.g. `= ANY('{}'::bigint[])`, always false) — not by changing `anyOf`'s
  existing semantics, which the admin/optional-filter path still correctly depends on.

**History:**
- 2026-11-15: was `TimelineView.refresh()` failing closed when a non-admin's actor id isn't resolvable; now it fails closed unless `access.canView()` holds (privileged user).

---

## ADR-007: `SqlCondition.like()` escapes `%`/`_`/`\` before wrapping and treats a blank text as no condition

**Status:** Accepted
**Changed:** 2026-11-23
**Applied:** 1

**Context:** `like()` wrapped the caller's raw value in `%…%` with no escaping. Postgres `ILIKE` treats `%`
and `_` as wildcards and `\` as its escape character, so a search term containing any of them
(`"100%"`, `"user_name"`, a trailing `\`) silently matched the wrong rows instead of the literal
text — not SQL injection (values are bound as parameters), but wildcard-semantics leakage into
every text filter in the app (advertisement title, user name/email).

**Decision:** Escape the value inside `like()` itself — `\` first (so the escape character doesn't
get folded into the `%`/`_` escapes added after it), then `%`, then `_` — and declare
`SqlOperator.LIKE_IGNORE_CASE`'s explicit `ESCAPE '\'` clause so Postgres knows which character is
the escape marker. Fixed once, centrally, in `query-lib` — every consumer (any domain's `*FilterDto`) benefits without its own change. A blank value (empty or only whitespace) returns no condition, like null: a REST query string reaches `like()` as typed, while the Vaadin queries drop it before.

**Consequences:**
- `SqlConditionTest`/`SqlOperatorTest` cover `%`/`_`/`\`/mixed inputs, the new clause text and blank values; REST scenarios cover a blank advertisement title and user name and email.
- Considered a regex-based one-liner (`value.replaceAll("([%_\\\\])", "\\\\$1")`) as a more compact
  equivalent — kept the three sequential `.replace()` calls instead, since the ordering constraint
  (backslash must go first) is more visible spelled out than folded into one regex alternation.

**History:**
- 2026-11-23: was `like()` building a condition for any non-null value, so a REST filter of only spaces became `ILIKE '% %'`; now a blank value adds no condition; reason: the Vaadin queries drop a blank text and the REST queries did not, so the same filter gave different lists.
