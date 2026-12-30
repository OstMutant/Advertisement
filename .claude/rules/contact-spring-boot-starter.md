---
paths: ["contact-spring-boot-starter/**"]
---

## contact-spring-boot-starter

Auto-configures the Contact domain. Active whenever the jar is on the classpath.

Java package root: `org.ost.contact`

---

## What it owns

What each class does is its class comment; no list of classes is kept here. Before adding a class or looking for
one, print the list from the code:

    bash .claude/nav/scripts/list-classes.sh contact-spring-boot-starter

Without a shell, search this module's sources for the class comments.

---

## Schema

Liquibase changelog: `db/contact-changelog/contact-changelog-master.xml`
Tables: `contact_info`, `contact_view`

---

## Key constraints

- `ContactPort`/`ContactInfoDto`/`ContactViewCountDto`/`ContactChannel` live in `platform-commons`'s
  own `contact.spi`/`contact.dto`/`contact.model` packages — matching every other domain with its
  own Maven starter module.
- Resolution stays entity-type/entity-id
  generic, never a direct call into `provider-profile-spring-boot-starter`/
  `advertisement-spring-boot-starter`.
- `ContactRepository.save` translates Spring Data JDBC's `OptimisticLockingFailureException` into
  `StaleWriteException` on a stale `version`.
- A reveal is counted only while its `revealed_value` equals that channel's current value in the `contact_info` row of
  the same entity, so a reveal recorded against an advertisement is stored but not counted; a caller of `recordView`
  passes the value it showed.
- `ContactPortImpl` is pure delegation — no business logic inside the port.
- Split out as its own bounded context rather than folded into
  `provider-profile-spring-boot-starter`/`advertisement-spring-boot-starter` (the same reasoning
  `audit-spring-boot-starter` is its own module for): the concern is shared across those two
  domains, and either one owning it would mean the other reaching across the sibling-starter
  boundary to resolve a fallback.
