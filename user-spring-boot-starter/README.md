# user-spring-boot-starter

Auto-configures accounts and what Spring Security needs to sign them in: registration, profiles, roles, per-account
settings and external identities.

## What it provides

- Registration, and the one configured administrator of an empty database.
- Profile updates and soft delete, with the last active administrator protected.
- The deleted accounts past a retention window, and their permanent removal.
- Password sign-in support: `UserDetailsService`, password encoder and authentication manager.
- Per-account settings and language.
- External identities: the issuer and subject of an account.
- Role and ownership checks.
- **SPI implementations:** `UserPort`, `UserAccountPort`, `UserAuthorizationPort`, `UserPreferencesPort`,
  `UserIdentityPort` (`platform-commons`), consumed by `marketplace-orchestrator`, `UserPort` also by
  `feedback-spring-boot-starter`; the starter calls `UserSettingsChangedHook`.

## Data flow

Each `User*Port` has its own `*PortImpl`.

- Accounts: `UserPortImpl` and `UserAccountPortImpl` → `UserService` → `UserRepository` (plain saves go on to
  `UserCrudRepository` or `UserEditableFieldsCrudRepository`) → `user_information`. A save, delete or registration is
  then recorded through `AuditPort`; a registration also creates the settings row, a delete also removes the external
  identities, a purge removes both.
- Settings: `UserPreferencesPortImpl` → `UserPreferencesService` → `UserPreferencesRepository` → `user_preferences`;
  a settings save then goes to `UserSettingsChangedHook` and `AuditPort`.
- Identities: `UserIdentityPortImpl` → `UserIdentityService` → `UserExternalIdentityRepository` →
  `user_external_identity`.
- Authorization: `UserAuthorizationPortImpl` → `RoleChecker` or `OwnershipChecker`, with no database access.
- Password sign-in: the `UserDetailsService` bean of `UserAutoConfiguration` → `UserService` → `UserRepository`,
  giving a `UserPrincipal`.

## Dependencies

- `platform-commons` — the user ports, `UserSettingsChangedHook` and the user types, `AuditPort` (without the audit
  starter nothing is recorded) and `RateLimiter` (counted through `CounterPort` when a counter starter is installed, in
  memory otherwise).
- `query-lib` — the filter and sort of the account list.
- No Maven dependency on any sibling starter (enforced by this module's own `maven-enforcer-plugin` rule).
