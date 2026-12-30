---
paths: ["**/*Service.java", "**/*Dto.java", "**/dto/**", "**/*Repository.java"]
---

# Java class patterns: service section headers, DTO field-name constants, repository pattern

## Service Class Section Headers

When a service class (or any class with 2+ clearly distinct concerns — query/filter, CRUD,
enrichment, sanitization, etc.) grows past a handful of methods, divide it into labeled blocks
with a one-line comment separator, placed directly above the first method of each block:

```java
// ── Query & filter ───────────────────────────────────────────────────────

public List<AdvertisementInfoDto> getFiltered(...) { ... }
...

// ── CRUD ─────────────────────────────────────────────────────────────────

public Long save(...) { ... }
...
```

One line, no explanation of what the block does beyond the label itself — same "one line or none"
comment rule applies. Do not add this to small classes with a single concern; it's for classes
where a reader scrolling through needs a map of what comes next.

## DTO Field Name Constants

When a DTO needs field name constants (e.g. for `*SortMeta` or `*FilterMeta`), always use
the Lombok `@FieldNameConstants` annotation — never write a manual `Fields` inner class:

```java
// correct — Lombok generates Fields.id, Fields.name, etc.
@FieldNameConstants
public record UserDto(Long id, String name, ...) {}

// wrong — manual boilerplate
public record UserDto(Long id, String name, ...) {
    public static final class Fields {
        public static final String id = "id";
        ...
    }
}
```

`@FieldNameConstants` works on records since Lombok 1.18.22 (project uses 1.18.34+).
Import: `lombok.experimental.FieldNameConstants`.

## Repository pattern

**Policy:** `*CrudRepository extends CrudRepository<T, Long>` for trivial save/find; plain `@Repository` class with `JdbcClient` for bespoke queries, SQL inlined as text blocks directly in methods.

- Entity classes annotated with `@Table`, `@Id`, `@CreatedDate`, `@LastModifiedDate` where applicable. `@CreatedDate` / `@LastModifiedDate` rely on the project-wide `AuditorAware<Long>` bean in `marketplace-app`'s `JdbcAuditingConfig`.
- Repository = `@Repository` class with `@RequiredArgsConstructor` + `@SuppressWarnings("java:S1192")`. Holds a `*CrudRepository` field for CRUD and a `JdbcClient` field for custom SQL.
- `RowMapper<T>` declared as a `private static final` constant in the repository class.
- Dynamic filtering: `SqlFilterBuilder<F>` declared as a `private static final` constant; built with `SqlBoundFilter.of(filterProperty, sqlExpression, conditionFn)` entries.
- Sorting: `OrderByBuilder.build(sort, List<SortField>)` returns the `ORDER BY` clause or an empty string.
- Hand-rolled `INSERT` / `findById` SQL is removed whenever it duplicates what `CrudRepository.save` / `.findById` already provides.
- Starters that ship their own repositories must declare `@EnableJdbcRepositories(basePackages = "...")` in their `@AutoConfiguration`, because the marketplace `@SpringBootApplication` scan only covers `org.ost.marketplace`.
- No `TABLE`/`ALIAS`-style name constants; write the table name literally in the SQL.
- A SQL fragment used in only one method stays inlined in that method, never hoisted into its own `private static final String`; only a fragment genuinely reused across 2+ methods becomes a constant.

Reference implementation: `UserRepository` in `user-spring-boot-starter`.
