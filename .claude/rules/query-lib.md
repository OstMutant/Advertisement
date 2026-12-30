---
paths: ["query-lib/**"]
---

## query-lib API

Plain Java SQL helper library. No Spring Boot autoconfiguration, no domain knowledge.
`bash .claude/nav/scripts/list-classes.sh query-lib` prints the classes and their one-line roles — not restated
here; this file covers only the usage constraints below.

---

### SQL Layer (`org.ost.query.filter`, `org.ost.query.sort`)

#### Defining a filter

`filterProperty` (the first argument to `SqlBoundFilter.of`) is always a typed `Fields.*`
constant from the filter DTO, static-imported — never a raw string literal, same rule as
`OrderByBuilder`'s `SortField` list below:

```java
import static org.ost.platform.advertisement.dto.AdvertisementFilterDto.Fields.*;

private static final SqlFilterBuilder<AdvertisementFilterDto> FILTER = new SqlFilterBuilder<>(List.of(
        SqlBoundFilter.of(title,          "a.title",      (m, v) -> like(m, v.getTitle())),
        SqlBoundFilter.of(createdAtStart, "a.created_at", (m, v) -> after(m, v.getCreatedAtStart())),
        SqlBoundFilter.of(createdAtEnd,   "a.created_at", (m, v) -> before(m, v.getCreatedAtEnd()))
));
```

#### SqlCondition factory methods

See `query-lib/README.md`'s "SqlCondition factory methods" table for the full operator list —
not restated here.

#### Sorting with a `SortField` list

`OrderByBuilder.build(sort, List<SortField>)` looks up each `Sort.Order`'s property directly in the
list — no case conversion happens inside `OrderByBuilder` itself. Each `SortField` property must
therefore be the exact camelCase DTO field name (i.e. what `Sort.Order.getProperty()` actually carries,
populated via `SortFieldMeta.of(SomeDto.Fields.xyz, ...)` upstream), sourced from the DTO's own Lombok
`@FieldNameConstants` — never a raw string literal, and never a hand-converted snake_case string, since
a typo or a DTO field rename would silently drop that sort option with no compile error. Use the DTO's
`Fields.*` fully qualified (not statically imported) if the same file already statically imports another
`Fields.*` set with overlapping member names (e.g. a repository that defines both `SqlFilterBuilder`
bindings off a `*FilterDto` and a `SortField` list off the corresponding `*InfoDto`/entity — both
commonly share names like `title`/`createdAt`).

It is used by every repository with a sortable list, so paginated results stay deterministic even
when rows tie on the caller's own sort field. Each `SortField.of(...)` entry pairs a `Fields.*` property
with its SQL expression, same typed-constant rule as above; a
field prone to ties (`createdAt`/`updatedAt`, and text or enum columns such as a title, a name or a role) additionally names a nested `SortField` tiebreaker
(typically the row's own `id`), appended with a default `DESC` direction unless overridden — skipped
automatically when that tiebreaker's own property is already present elsewhere in the caller's `Sort`:

```java
private static final List<SortField> SORT_FIELDS = List.of(
        SortField.of(AdvertisementInfoDto.Fields.id,        "a.id"),
        SortField.of(AdvertisementInfoDto.Fields.title,     "a.title"),
        SortField.of(AdvertisementInfoDto.Fields.createdAt, "a.created_at",
                SortField.of(AdvertisementInfoDto.Fields.id, "a.id")));
```

After the requested `Sort` fields, every `SortField` entry that carries an explicit direction (the
factory overload taking a `Sort.Direction`) is applied in list order, skipping properties already
claimed; a plain `SortField.of(property, expression)` entry (no direction) is never applied on its
own. With no `Sort` and no direction-carrying entry, no `ORDER BY` clause is produced.
