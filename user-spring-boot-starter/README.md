# user-spring-boot-starter

Auto-configured User domain with Spring Security integration for the Advertisement Platform —
registration, profile management, role-based authorization, per-actor settings/locale, and
Spring Security principal construction, exposed to the rest of the reactor as narrow
`platform-commons` SPI implementations.

## What it provides

- User registration — every signup is a `USER`, protected by a Caffeine-backed rate limit on repeated failures and a per-address hourly cap on successful registrations. The one `ADMIN` account is inserted once by the user changelog from the configured address and password hash (`marketplace.registration.bootstrap-admin-email`, `bootstrap-admin-password-hash`), when the user table is empty.
- Profile updates, scoped by construction to a narrower set of columns than registration writes
  (see Data flow below for how).
- Soft-delete (`UserService.save`/`delete` read the account through `UserRepository.findActiveById`,
  so a soft-deleted account is neither updated nor deleted again; deleting or demoting the last active administrator is refused with `LastAdministratorException` under a transaction-scoped advisory lock), plus
  `findIdsDeletedOlderThan`/`purge` as plain, single-domain retention-purge
  primitives — the cross-domain "is this candidate still referenced elsewhere" check and the
  scheduled job that calls these two methods both live in `marketplace-orchestrator`'s
  `UserCleanupService`/`UserPurgeEligibilityService`.
- Spring Security integration: `UserDetailsService`, a delegating `PasswordEncoder`,
  `AuthenticationManager`, and `UserPrincipal` (the `UserDetails` implementation loaded on login).
- Per-actor settings (page sizes) and locale, stored separately from the account row, with
  change-event dispatch via `UserSettingsChangedHook`.
- **SPI implementations:** `UserPort`, `UserAccountPort`, `UserPreferencesPort` (called by `marketplace-orchestrator`'s `UserProfileService`), `UserAuthorizationPort` (called by `marketplace-orchestrator`'s `AuthorizationService`), `UserIdentityPort` (called by `marketplace-orchestrator`'s `ActorIdentityService`),
  plus `AuthenticatedPrincipal` (called by `marketplace-app`'s `AuthContextService` and
  `marketplace-rest-api`'s `ApiKeyController`).

## Data flow

Each `User*Port` interface has its own `*PortImpl` in `org.ost.user.spi`, wired by
`UserAutoConfiguration`'s `ComponentFactory` beans:

- **Query / profile / registration / deletion:** `UserPortImpl` and `UserAccountPortImpl` delegate
  to `UserService`, which reads/writes through `UserRepository` — bespoke `JdbcClient`
  filter/sort/pagination queries plus `UserCrudRepository`/`UserEditableFieldsCrudRepository` for
  trivial save/find — against `user_information`. Registration builds and saves a full `User`
  entity; a profile update instead goes through `UserRepository.updateProfile`, which saves the
  narrower `UserEditableFields` entity onto the same row, so that path's generated `UPDATE` can
  never carry `email`/`passwordHash`. A save, delete, or register also fires a best-effort
  `AuditPort` capture; `purge()` deletes the `user_preferences` and `user_external_identity` rows,
  then the `user_information` row, directly, with no ownership check of its own — the caller has already confirmed the
  candidate isn't referenced elsewhere.
- **Preferences:** `UserPreferencesPortImpl` delegates to `UserPreferencesService`, which
  reads/writes `user_preferences` through `UserPreferencesRepository` (raw `JdbcClient`, no entity
  class — settings round-trip as a JSONB blob) and fires `UserSettingsChangedHook` plus an
  `AuditPort` capture on save.
- **External identities:** `UserIdentityPortImpl` delegates to `UserIdentityService`, which
  reads/writes `user_external_identity` through `UserExternalIdentityRepository` (raw `JdbcClient`);
  a soft delete removes the account's rows, as `purge()` does.
- **Authorization:** `UserAuthorizationPortImpl` delegates straight to `RoleChecker`/
  `OwnershipChecker` — plain field comparisons on an already-loaded `UserDto`, no repository
  access.
- **Login:** the `UserDetailsService` bean (`UserAutoConfiguration`) calls
  `UserService.findByEmail` then `UserService.toPrincipal`, which wraps the `User` entity and
  `UserPreferencesService.findLocale` into a `UserPrincipal`; Spring Security's
  `AuthenticationManager` then verifies its password via the delegating `PasswordEncoder`.
  `UserService.refreshSecurityContext` rebuilds and re-installs the `UserPrincipal` in place after
  a profile/role change, without forcing a re-login.

## Schema

Liquibase changelog: `db/user-changelog/user-changelog-master.xml` (single change file,
`changes/01-user-schema.xml`) — column-by-column business meaning lives in that file's own
`remarks=` attributes, not repeated here. Three tables, linked by `actor_id`: `user_information`
(the account row), `user_external_identity` (issuer and subject of an account) and `user_preferences` (per-actor settings/locale, created unconditionally by
`UserService.register()` for every new account, never lazily). `user_information.deleted_by` is a
real self-referencing FK; `user_preferences.actor_id` is not — it follows this codebase's
actor-reference-column, no-FK convention instead, as does `user_external_identity.actor_id`.

## Dependencies

- `platform-commons` — `UserPort`/`UserAccountPort`/`UserAuthorizationPort`/`UserPreferencesPort`/
  `UserIdentityPort`/`AuthenticatedPrincipal`/`UserSettingsChangedHook` and the `user.dto`/`user.model` types.
- `query-lib` — `SqlFilterBuilder`, `OrderByBuilder` for `UserRepository`'s dynamic filter/sort.
- Spring Boot Security/JDBC/Liquibase/Validation starters, plus Caffeine (rate-limit cache) and
  Jackson 3.x (`tools.jackson.core`, JSONB settings serialization).
- No Maven dependency on any sibling `*-spring-boot-starter` — enforced by this module's own
  `maven-enforcer-plugin` `enforce-no-starter-to-starter-deps` rule.
