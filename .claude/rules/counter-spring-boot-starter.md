---
paths: ["counter-spring-boot-starter/**"]
---

## counter-spring-boot-starter

The database store of the counters behind the limits of the application.

Java package root: `org.ost.counter`

---

## What it owns

What each class does is its class comment; no list of classes is kept here. Before adding a class or looking for
one, print the list from the code:

    bash .claude/nav/scripts/list-classes.sh counter-spring-boot-starter

Without a shell, search this module's sources for the class comments.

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
- A counter that cannot be read or written fails the call: nothing passes a limit because the database did not answer.
