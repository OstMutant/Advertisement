---
paths: ["counter-spring-boot-starter/**"]
---

## counter-spring-boot-starter

The database store of the counters behind the limits of the application. Only its migration runs whenever the jar is on the classpath.

Java package root: `org.ost.counter`

---

## What it owns

- `config/CounterAutoConfiguration` — the migration (always), `@EnableJdbcRepositories` for the repository package and the import of `SharedCounterConfig`.
- `config/SharedCounterConfig` (`@ConditionalOnRateLimitShared`) — the scan of `spi`, `services` and `repository` and the cleanup schedule.
- `repository/CounterRepository` — the statements on `rate_limit_counter`: bespoke `JdbcClient`, no `CrudRepository`.
- `services/CounterService` (one `DatabaseCounter` per limit name; a second one of the same name throws `IllegalStateException`), `services/DatabaseCounter`, `services/KeyHash`, `services/CounterCleanupService`.
- `spi/CounterPortImpl` — implements `CounterPort` (`platform-commons`) by delegating to `CounterService`.

---

## Schema

Liquibase changelog: `db/counter-changelog/counter-changelog-master.xml`, with the one change file `01-counter-schema.xml`.
Table: `rate_limit_counter`

---

## Key constraints

- Never store a key: `key_hash` is its SHA-256 in hex.
- `tryIncrement` stays one statement without a `SELECT`: a rule decided by a read before the write would see a stale count in overlapping transactions, so the condition is read from the locked row, and a race test holds one transaction open until the second is seen blocked.
- Counter calls join the caller's transaction, so `CounterPortImpl` is not `@Transactional` and the module never takes a connection beside the caller's, which could starve a pool whose connections are held by waiting transactions.
- A counter write inside a long transaction holds its row until the commit.
- Never active without `marketplace.rate-limit.shared`; the table is created either way.
- A counter that cannot be read or written fails the call: nothing passes a limit because the database did not answer.
