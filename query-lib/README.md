# query-lib

A lightweight SQL filter/sort/pagination helper library. No Spring Boot autoconfiguration, no
Vaadin dependency, no domain knowledge.

---

## Package structure

What a class does is its class comment, not restated here. From the repository root,
[`list-classes.sh`](../.claude/nav/scripts/list-classes.sh) prints the classes by package:

```bash
bash .claude/nav/scripts/list-classes.sh query-lib
```

No UI code lives here; Vaadin query-bar components live in `marketplace-app`.

---

## SQL Usage

### 1. Declare a filter

```java
private static final SqlFilterBuilder<AdvertisementFilterDto> FILTER = new SqlFilterBuilder<>(List.of(
        SqlBoundFilter.of("title",          "a.title",      (m, v) -> like(m, v.getTitle())),
        SqlBoundFilter.of("createdAtStart", "a.created_at", (m, v) -> after(m, v.getCreatedAtStart())),
        SqlBoundFilter.of("createdAtEnd",   "a.created_at", (m, v) -> before(m, v.getCreatedAtEnd()))
));
```

### 2. Use in a JdbcClient query

```java
public List<AdvertisementInfoDto> findByFilter(AdvertisementFilterDto filter, Pageable pageable) {
    var params = new MapSqlParameterSource();
    String where   = FILTER.build(params, filter, "WHERE ");
    String orderBy = OrderByBuilder.build(pageable.getSort(), SORT_FIELDS);
    String limit   = PaginationSqlBuilder.pageLimit(params, pageable);
    return jdbcClient.sql("SELECT ... FROM advertisement a " + where + orderBy + limit)
                     .paramSource(params)
                     .query(ROW_MAPPER).list();
}
```

---

## SqlCondition factory methods

Absent values return `null`, and `inSet`/`anyOf` also return `null` for an empty collection; `SqlFilterBuilder` skips null conditions automatically.

| Method | SQL |
|---|---|
| `like(mapping, value)` | `col ILIKE '%value%' ESCAPE '\'` — `%`/`_`/`\` in `value` are escaped first (backslash escaped before the wildcard characters, so the escaping itself can't be re-escaped into a wrong pattern), so literal wildcard characters in search terms match literally, not as SQL wildcards; a blank `value` (only whitespace) adds no condition, like `null` |
| `equalsTo(mapping, value)` | `col = :param` |
| `after(mapping, instant)` | `col >= :param` |
| `before(mapping, instant)` | `col <= :param` |
| `after(mapping, long)` | `col >= :param` |
| `before(mapping, long)` | `col <= :param` |
| `inSet(mapping, enumSet)` | `col IN (:param)` |
| `anyOf(mapping, longSet)` | `col = ANY(:param)` — for unbounded-cardinality `Set<Long>` id filters, not `inSet`'s small fixed-cardinality enum sets |

---

## OrderByBuilder

```java
private static final List<SortField> SORT_FIELDS = List.of(
        SortField.of(SomeDto.Fields.id,        "a.id"),
        SortField.of(SomeDto.Fields.createdAt, "a.created_at", SortField.of(SomeDto.Fields.id, "a.id"))
);

OrderByBuilder.build(sort, SORT_FIELDS)
// → " ORDER BY a.created_at DESC NULLS LAST, a.id DESC NULLS LAST"  or  ""
```

Looks up each `Sort.Order`'s property directly in the `SortField` list — no case conversion happens.
The property must be the exact camelCase DTO field name (e.g. via `SomeDto.Fields.xyz`), not a
hand-converted snake_case string. Unknown sort properties are silently skipped. A `SortField` can
name tiebreakers (e.g. a row's own `id`) so paginated results stay deterministic when rows tie on the
caller's sort field — see [`.claude/rules/query-lib.md`](../.claude/rules/query-lib.md) for usage.

---

## PaginationSqlBuilder

```java
PaginationSqlBuilder.pageLimit(params, pageable)
// → " LIMIT :limit OFFSET :offset"  (adds "limit"/"offset" named params), or "" if pageable is unpaged
```

---

## Dependencies

- `spring-boot-starter-data-jdbc` / `spring-jdbc` — `Sort`, `Pageable`, `MapSqlParameterSource`;
  `OrderByBuilder` and `PaginationSqlBuilder` take `Sort` and `Pageable`; `SqlCondition` factories also take `java.time.Instant` and `Set` values.
- `lombok` (optional, compile time) — null checks and generated constructors.
- No dependency on any domain module — nothing in `org.ost.platform.*` (`platform-commons`) is
  imported anywhere in this module's own source, matching this module's own "no domain knowledge"
  goal (see [`.claude/nav/adr-index.md`](../.claude/nav/adr-index.md)).
