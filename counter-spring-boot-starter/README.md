# counter-spring-boot-starter

The database store of the counters behind the limits of the application: every instance of the application counts in one table, so a limit equals its setting however many instances run.

## What it provides

- One table, `rate_limit_counter`; its columns are explained in the `remarks` of
  [`01-counter-schema.xml`](src/main/resources/db/counter-changelog/changes/01-counter-schema.xml).
- **SPI implementation:** `CounterPort` (`platform-commons`), called through `RateLimiter.of`.
- Cleanup of expired counters on the shared `app.cleanup` schedule.

## Data flow

`CounterPort.counter` goes to `CounterPortImpl`, then `CounterService`, which creates a `DatabaseCounter` for the
limit. Each call of that counter goes through `KeyHash` to `CounterRepository` and `rate_limit_counter`.

The cleanup starts without the port: the scheduler of `CounterAutoConfiguration` → `CounterCleanupService` →
`CounterRepository` → `rate_limit_counter`.

## Dependencies

- `platform-commons` — the counter contract (`counter.*`) and `CounterPort`; the module's only project dependency.
- Spring Boot JDBC and Liquibase starters, and PostgreSQL at runtime — the table, its one change file and the statements.
- No Maven dependency on any sibling starter, enforced by this module's own `maven-enforcer-plugin` rule.
