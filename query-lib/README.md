# query-lib

A lightweight SQL filter/sort/pagination helper library. No Spring Boot autoconfiguration, no
Vaadin dependency, no domain knowledge.

## SQL Usage

A repository declares its filter and sort fields once and builds the clauses per query:

```java
private static final SqlFilterBuilder<AdvertisementFilterDto> FILTER = new SqlFilterBuilder<>(List.of(
        SqlBoundFilter.of(title,          "a.title",      (m, v) -> like(m, v.getTitle())),
        SqlBoundFilter.of(createdAtStart, "a.created_at", (m, v) -> after(m, v.getCreatedAtStart()))
));

private static final List<SortField> SORT_FIELDS = List.of(
        SortField.of(AdvertisementInfoDto.Fields.id,        "a.id"),
        SortField.of(AdvertisementInfoDto.Fields.createdAt, "a.created_at",
                SortField.of(AdvertisementInfoDto.Fields.id, "a.id")));

public List<AdvertisementInfoDto> findByFilter(AdvertisementFilterDto filter, Pageable pageable) {
    var params = new MapSqlParameterSource();
    String sql = "SELECT ... FROM advertisement a "
            + FILTER.build(params, filter, "WHERE ")
            + OrderByBuilder.build(pageable.getSort(), SORT_FIELDS)
            + PaginationSqlBuilder.pageLimit(params, pageable);
    return jdbcClient.sql(sql).paramSource(params).query(ROW_MAPPER).list();
}
```

`title` and `createdAtStart` are `Fields` constants of the filter DTO, statically imported. `SqlFilterBuilder` runs
each `SqlBoundFilter`, whose lambda returns a `SqlCondition` rendered by its `SqlOperator`; a raw row offset goes in
as an `OffsetPageable`. The usage constraints are in
[`.claude/rules/query-lib.md`](../.claude/rules/query-lib.md).

## Dependencies

- No dependency on any domain module: nothing of `org.ost.platform` is imported
  (see [`.claude/nav/adr-index.md`](../.claude/nav/adr-index.md)).
