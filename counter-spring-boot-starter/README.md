# counter-spring-boot-starter

The database store of the counters behind the limits of the application: with the shared switch on, every instance of the application counts in one table, so a limit equals its setting however many instances run.

## What it provides

- One table, `rate_limit_counter`, holding the count of one limit for one key within its window; its columns are explained in the `remarks` of [`01-counter-schema.xml`](src/main/resources/db/counter-changelog/changes/01-counter-schema.xml).
- **SPI implementation:** `CounterPort` (`platform-commons`), which hands out one counter per limit name and refuses a second one of the same name; the counter adds one in a single statement while the count is below the maximum.
- A cleanup of the expired rows on the shared `app.cleanup` schedule, run by every instance without a lock.
- Everything above except the table exists only when `marketplace.rate-limit.shared` is `true`; without it the limits count in the memory of each instance and the table stays empty.

## Data flow

A limiter built through `RateLimiter.of` asks `CounterPort.counter` for the counter of its limit; the port implementation delegates to the service, which hands out one `DatabaseCounter` per limit name. Each call of the counter hashes its key, so the key is never stored, and goes to the repository:
- `tryIncrement` is one `INSERT … ON CONFLICT … DO UPDATE … WHERE` statement: it adds one while the count is below the maximum or the window is over and changes no row otherwise, so the call is refused; a second transaction on the same key waits for the first and then reads the committed row.
- `increment` is the same statement without the maximum, returning the new count; `count` reads the rows whose window is not over; `clear` deletes the row of the key.
- A counter call joins the transaction of its caller, or runs alone when there is none; it never opens a connection beside the caller's.
- The cleanup deletes the rows whose window is over; a second run at the same time finds nothing left to delete.

## Dependencies

- `platform-commons` — the counter contract (`counter.*`), `CounterPort` and the switch (`core.RateLimitSwitch`); the module's only project dependency.
- Spring Boot JDBC and Liquibase starters, and PostgreSQL at runtime — the table, its one change file and the statements.
- No Maven dependency on any sibling starter, enforced by this module's own `maven-enforcer-plugin` rule.
