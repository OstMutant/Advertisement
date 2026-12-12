# counter-spring-boot-starter — Decisions

## ADR-001: The limits count in the database, in a module of their own

**Status:** Accepted

**Changed:** 2026-12-12

**Applied:** 3

**Also affects:** platform-commons, marketplace-orchestrator, marketplace-rest-api, marketplace-app, user-spring-boot-starter, feedback-spring-boot-starter, auth-spring-boot-starter

**Context:** The application runs as several instances in the cluster, and each counted the ten limits it keeps (failed sign-ins, failed Basic logins, failed and successful registrations, reviews, replies, contact reveals, REST writes, client registrations, client document fetches) in its own memory, so a limit was as many times higher as there were instances; measured on the local cluster with two instances, wrong Basic passwords for one address spread over both and were refused only after up to ten.

**Decision:** Every limit is a named `RateLimitDefinition` over a `Counter`. `platform-commons` holds the contract (`Counter`, `CounterDefinition`, `CounterPort`, `RateLimitDefinition`) and the memory fallback (`InMemoryCounter`, `RateLimiter`), so every starter still runs alone; `RateLimiter.of` takes the counter of the installed port and otherwise the memory one, and the application and the REST API get their limiters from the orchestrator's `RateLimiterFactory`, as they may not see `*.spi`. The module `counter-spring-boot-starter` keeps the counts in the table `rate_limit_counter`; its port, database counter and cleanup exist whenever the module is on the classpath, in every deployment; `marketplace-orchestrator` depends on it, so the application always has it, and only a build without the module counts in the memory of each instance. A key is stored only as an unkeyed SHA-256 hash. A limit that counts at once what it checks (sign-in attempts, contact reveals, REST writes, client registrations, client document fetches, and reviews and replies, which take the step after their row is inserted, in the same transaction) uses `RateLimiter.acquire`, one `INSERT ... ON CONFLICT DO UPDATE ... WHERE` statement on the database clock with the window fixed from the first count; the limits that count what happened (failed and successful registrations) check and count apart, both under the registration lock. A counter call joins the caller's transaction and never takes a connection beside it, so the registration owns its transaction (`UserService.register` in a `TransactionTemplate`, its port method `Propagation.NEVER`) and the count of a taken e-mail commits before the refusal is thrown. A counter that cannot be read or written fails the request. Expired rows are deleted on the shared cleanup schedule in every instance, without a lock.

**Consequences:** A write answered with a validation error costs about 2 to 3 ms more with the database counter (median 9.3 to 10.8 ms against 11.5 to 13.7 ms), one round trip to the database per limited request. An unkeyed hash of an address or an e-mail can be tried out by someone who can read the table; a secret for it is not added. A database outage fails every limited request, as it already fails most of them. With the database counter the hourly count of registrations rolls back with a registration that fails, with the memory counter it still counts such a registration. The name of a limit is the key of its counters, so a rename starts its count again and a second limiter of one name is refused at start. Every deployment pays the round trip. A count taken inside the caller's transaction rolls back with it. A build without the module counts in memory, where a restart resets the counts.

**Rejected alternatives:** An external store (Redis, a data grid): a new service in every deployment for a handful of small counters. An advisory lock per key: a transaction takes one such lock only and the registration already holds one. The table in the sign-in or the user starter: reviews and registrations would depend on the sign-in module. The implementations in the orchestrator behind a mandatory hook: starters would not start alone. A rate-limit library: a second mechanism beside the limiter and a new dependency.

**History:**
- 2026-12-10: was failed sign-ins checked and counted apart; now sign-in attempts use `acquire`; reason: parallel attempts passed the check together.
- 2026-12-10: was reviews and replies checked and counted apart; now one `acquire` after the row is inserted, in the same transaction; reason: parallel writes of one author passed the check together.
- 2026-12-10: was a duplicate e-mail counted after the rollback; now counted inside the registration transaction, under its lock; reason: parallel attempts all passed the check before any failure was recorded.
- 2026-12-12: was the database counters switched on by `marketplace.rate-limit.shared`, in the cluster only; now on whenever the module is present, the switch is gone; reason: the memory counter keeps the count of a save that rolls back and loses it at a restart.
