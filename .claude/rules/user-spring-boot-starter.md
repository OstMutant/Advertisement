---
paths: ["user-spring-boot-starter/**"]
---

## user-spring-boot-starter

Auto-configures the User domain including entity, service, security, and Spring Security integration. Active whenever the jar is on the classpath.

Java package root: `org.ost.user`

---

## What it owns

The class list and one-line roles (entities, key services, contracts) are generated from the code:
see the `user-spring-boot-starter` node on the module page of
[`architecture-map.html`](../../docs/architecture/architecture-map.html) and in
[`architecture-model.json`](../../docs/architecture/data/architecture-model.json), not restated here.
`UserPreferences` is table-only (no entity —
`UserPreferencesRepository` uses raw `JdbcClient`); `UserSettingsChangedHook` implementations
fire on settings change.

**Autoconfiguration entry point:** `UserAutoConfiguration`

---

## Schema

Liquibase changelog: `db/user-changelog/user-changelog-master.xml`  
Tables: `user_information` (the account row: the sign-in data — email stored lower-case and kept so by a check constraint, and password hash — plus the account's own fields, role and name), `user_preferences`
(locale + settings JSONB, one row per actor, keyed by `actor_id` with no FK — matches this
codebase's actor-reference-column convention, e.g. `advertisement.created_by`), `user_external_identity`
(the issuer and subject a token names, mapped to `actor_id`, no FK; one row per actor and issuer)

---

## Key constraints

- `UserPort` (query), `UserAccountPort` (save/delete/register/purge), `UserAuthorizationPort`
  (isAdmin/isModerator/isOwner), `UserPreferencesPort` (settings/locale), `UserIdentityPort`
  (issuer and subject to account),
  `UserSettingsChangedHook` all live in `platform-commons`. Split into narrow ports (not 1) —
  each consumer injects only the port(s) it actually calls; no runtime-toggle benefit (all are
  always implemented by this one module), the split is purely for interface cohesion. See
  `.claude/nav/adr-index.md` for both the `UserDto`/consumer-repointing side and the
  starter-module-level port-split rationale.
- An external identity never resolves to a deleted account: `findActorId` joins `user_information` on `deleted_at IS NULL`, and `UserService.delete`/`purge` remove the account's rows in the same transaction. A new path that retires an account does both.
- A password sign-in yields the decimal user id as the principal (`UserPrincipal.getUsername()` and `forcePrincipalAsString`), so every chain's `Authentication.getName()` is the actor id; the starter writes no security context.
- `@EnableJdbcRepositories(basePackages = "org.ost.user.repository")` declared in `UserAutoConfiguration`.
- Registration never creates an administrator: `UserService.register` always saves a `USER`. The one `ADMIN` account is inserted once by changeSet `02-bootstrap-administrator` of `01-user-schema.xml` when `marketplace.registration.bootstrap-admin-email` and `bootstrap-admin-password-hash` (`RegistrationProperties`, a bcrypt hash; required in the `prod` profile as `ADMIN_EMAIL` and `ADMIN_PASSWORD_HASH`, set in `application-dev.yml` for development) are configured and the user table is empty; with them unset the changeSet is recorded as run and nothing is created. A reset database must be recreated through Liquibase (a schema drop), because a truncate leaves the changeset marked as run. A further administrator is made by an administrator.
- The last active administrator cannot be deleted or demoted: `UserService.delete` takes a transaction-scoped advisory lock (`UserRepository.lockAdministrators`) first, and `UserService.save` does when the new role is not `ADMIN`; after the lock the stored target is read and `LastAdministratorException` (`platform-commons`) is thrown when it is an administrator and no other active one exists, so two administrators removing each other at once cannot leave none. The REST adapter answers 409. See `.claude/nav/adr-index.md` for the lock rule.
- `@PreAuthorize` must NOT be placed at class level on service beans — see `.claude/rules/marketplace-app.md`.
- `passwordEncoder()` bean in `UserAutoConfiguration` uses
  `PasswordEncoderFactories.createDelegatingPasswordEncoder()` (not a raw `BCryptPasswordEncoder`)
  so stored hashes carry an algorithm prefix (`{bcrypt}`) and future algorithm migration doesn't
  require a data rewrite.
- `UserService.register(dto, clientIp)` takes the caller's IP as a plain `String` (never
  `HttpServletRequest`) to stay transport-agnostic — marketplace-app extracts
  `request.getRemoteAddr()` and passes it down. Rate-limited by two
  limiters per address (counted through `RateLimiter`, in memory unless a counter port is installed): 5 `DuplicateKeyException` failures / 15 min, and successful registrations
  capped by `marketplace.registration.max-per-hour` (default 10 / hour; a failed duplicate does not
  count toward it); the hourly check runs under the lock `UserRepository.lockRegistrations` takes, so check and record are one critical section across every instance (see `.claude/nav/adr-index.md`). `UserAccountPortImpl.register` stays `Propagation.NEVER` and `UserService.register` keeps its own transaction: a transaction around it would roll the counted failure of a duplicate e-mail back with it and lose the count once the counters live in the database; the hourly count stays inside it, with the lock.
- `User.version` (`@Version`) is used by `UserRepository.save()` (registration, via
  `UserCrudRepository`). The real profile-edit path (`UserService.save()` →
  `UserRepository.updateProfile()`) goes through a second, narrower entity —
  `UserEditableFields` (`id`, `name`, `role`, `updatedAt`, `version` — no `email`/`passwordHash`,
  named for the restricted-column-set it represents, not "profile" — that word is reserved for
  the provider-profile concept) — mapped to the same `user_information` table via its own
  `UserEditableFieldsCrudRepository`. Spring Data JDBC's native `@Version` handling applies (throws
  `OptimisticLockingFailureException` on a version mismatch, same as `Advertisement`/`Taxon`,
  caught at the repository boundary and rethrown as `StaleWriteException`), and
  because `passwordHash`/`email` are not mapped properties on `UserEditableFields`, the generated
  `UPDATE` cannot touch them — this eliminates the class of bug where a profile edit accidentally
  forwards the wrong (or missing) value for a sensitive field, without relying on builder
  discipline. There is no dedicated server-side restore-apply method — restoring a user from a
  snapshot is client-side only (`AccountNameFormModeHandler.loadRestored()` loads the snapshot's
  name/role into the edit form), and only takes effect once the moderator explicitly saves, going
  through the same `save()` → `updateProfile()` path as any other profile edit. See
  `.claude/nav/adr-index.md`.
- `UserPreferencesRepository.saveSettings()` also enforces optimistic locking, but via a version
  embedded **inside** the `settings` JSONB column (`UserSettingsDto.version`) rather than a
  separate SQL column — since this repository already serializes/deserializes the whole DTO
  directly into that one column, the version round-trips through the same Jackson
  (de)serialization for free. The `UPDATE`'s `WHERE` clause checks
  `(settings->>'version')::bigint = :expectedVersion`; 0 affected rows throws
  `OptimisticLockingFailureException`, rethrown as `StaleWriteException` at the repository
  boundary, same as `User.version`/`UserEditableFields` above.
  Deliberately does **not** reuse the row's shared `user_information.version` — that would couple
  a settings save to an unrelated profile-name edit in another tab. `settings`/`locale` live in
  their own `user_preferences` table, not on `user_information` — see `.claude/nav/adr-index.md`.
