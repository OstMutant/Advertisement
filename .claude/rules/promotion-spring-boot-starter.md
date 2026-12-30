---
paths: ["promotion-spring-boot-starter/**"]
---

## promotion-spring-boot-starter

Auto-configures the Promotion domain. Active whenever the jar is on the classpath.

Java package root: `org.ost.promotion`

---

## What it owns

What each class does is its class comment; no list of classes is kept here. Before adding a class or looking for
one, print the list from the code:

    bash .claude/nav/scripts/list-classes.sh promotion-spring-boot-starter

Without a shell, search this module's sources for the class comments.

---

## Schema

Liquibase changelog: `db/promotion-changelog/promotion-changelog-master.xml`
Table: `promotion_placement`

---

## Key constraints

- `PromotionPlacementPort`/`PromotionPlacementDto`/`PromotionReason` live in `platform-commons`'s own
  `promotion.spi`/`promotion.dto`/`promotion.model` packages.
- The table is keyed by entity type and id with no foreign key, and nothing here knows why an entity
  qualifies.
- Each reason has exactly one writer; every write is scoped to one reason, so replacing the rows of
  one reason never touches another's. An empty set given to a replace removes every row of that
  reason, so callers do not guard against it.
- A placement has no period: the writer of its reason adds the row while the entry is promoted and removes it when it
  stops.
- `PromotionAutoConfiguration` declares `@EnableJdbcRepositories` like every starter that ships a
  repository, although there is no `CrudRepository` here: the shared test auto-configuration always
  loads Spring Data JDBC and needs the base package.
- The read of promoted rows selects only the reasons this version's `PromotionReason` knows, so a row left
  by another version never fails the read that every list request depends on.
- `PromotionPlacementPortImpl` is pure delegation — no business logic inside the port.
