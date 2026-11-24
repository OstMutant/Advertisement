---
paths: ["auth-spring-boot-starter/**"]
---

## auth-spring-boot-starter

Auto-configures the credential domain: API keys, and later the sign-in server. Active whenever the jar is on the classpath.

Java package root: `org.ost.auth`

---

## What it owns

- `ApiKey` entity + `ApiKeyRepository`/`ApiKeyCrudRepository` — SHA-256 key hash, prefix, label,
  timestamps
- `ApiKeyHasher` (`org.ost.auth.apikey.security`) — `generate()` (32-byte `SecureRandom`, base64url) and
  `hash()` (SHA-256) for the raw key
- `ApiKeyService` — `create`/`resolveActorId`/`listForActor`/`revoke`/`deleteAllForActor`, single-domain credential logic
  with no cross-domain composition; `revoke` fails with not-found for an unknown or foreign key and
  with an already-revoked error (`ApiKeyAlreadyRevokedException`) for a revoked one
- `ApiKeyPortImpl` — implements `ApiKeyPort`; thin delegation to `ApiKeyService`

**Autoconfiguration entry point:** `AuthAutoConfiguration` (`org.ost.auth.config`)

---

## Schema

Liquibase changelog: `db/auth-changelog/auth-changelog-master.xml`
Tables: `api_key` (`actor_id`, **no FK** — matches this codebase's actor-reference-column
convention; a user's key rows are removed via `ApiKeyPort.deleteAllForActor`, called from
`marketplace-orchestrator`'s `UserDeleteService`, not a DB-level cascade)

---

## Key constraints

- `ApiKeyPort`/`ApiKeySummaryDto` live in `platform-commons`'s own `apikey.spi`/`apikey.dto`
  packages, and `ApiKeyAlreadyRevokedException` in `apikey.model` — matching every other domain
  with its own Maven starter module.
- Not folded into `user-spring-boot-starter` despite the natural credential-domain fit: its keys
  authenticate only `marketplace-rest-api` (the external REST API's only auth mechanism), never a
  Vaadin session (`marketplace-app` only lists and revokes the signed-in user's own keys through
  `marketplace-orchestrator`) — a real starter is still the only shape that adds zero
  exceptions to the persistence-stays-in-starters invariant (`marketplace-orchestrator`'s
  `orchestrator_has_no_persistence_access` ArchUnit rule).
- `authLiquibase` bean has no `@DependsOn` on `userLiquibase` — `api_key.actor_id` carries
  no FK, so this starter's own changelog can run against a database that has never seen
  `user-spring-boot-starter` at all.
- `ApiKeyPortImpl` is pure delegation — no business logic inside the port.
- `touchLastUsed()` is deliberately best-effort: it catches and logs any failure rather than
  propagating, since a failure to update `last_used_at` must never break the request the key is
  authenticating.
