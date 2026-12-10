# improvement-261: One sign-in system for the site's own UI, the REST API and web-chat assistants

**Type:** improvement
**Module:** `auth-spring-boot-starter` (new, made from `apikey-spring-boot-starter`), `user-spring-boot-starter`, `marketplace-app` (`config/SecurityConfig.java`, `services/auth/`, the login and consent pages, `ui/views/main/header/dialogs/LoginDialog.java`), `marketplace-rest-api` (`config/ApiSecurityConfig.java`, `api/ApiKeyController.java`), `marketplace-mcp` (`config/McpSecurityConfig.java`), `marketplace-orchestrator` (`AuthorizationService`), `platform-commons`
**Priority:** high
**When:** execution starts with phase 0 (the plan below is complete and its decisions are accepted); web-chat access in [improvement-257](../completed/tasks/improvement-257-mcp-tool-layer-duplicates-the-rest-api-find-the-simplest-way-to-remove-it.md) depends on it; [improvement-262](improvement-262-assistant-created-content-is-limited-marked-and-reviewable-spam-and-abuse-protection.md) is blocked on it

## Resume point (2026-12-07, handover for a new session)

**Where the work stands (2026-12-08).** Phases 0 to 7 are done and committed on `feature/improvement-261-sign-in-server` (last commit `987e675d`), nothing sent to `origin`. **Next: phase 8, see "Phase 8 plan".**

**What works now (facts later phases rely on).**
- The application runs its own sign-in server (`marketplace.auth.server.enabled`): open dynamic client registration at `/oauth2/register`, clients named by a URL, PKCE and consent, rotating refresh tokens, passes with the requested resource as audience and no role.
- The site signs in through it as the confidential client `marketplace-site` (header button, `/login` in en and uk, return to the page; sign-up leads to `/login`). The old login dialog is gone.
- The consent page `/oauth2/consent` shows where the code will go (looked up by the `state` of the pending authorization). It cannot be opened without a real authorization request, so it has not been looked at since phase 6a.
- `/mcp` validates passes with its own decoder (a copy of the REST rules: change both), serves `/.well-known/oauth-protected-resource/mcp`, leaves a bearer value with no dot (an API key) to REST, and challenges an anonymous `tools/call` of any operation REST would refuse (`@PublicOperation` marks the 16 others).
- The local app is `http://localhost:8081`, deployed with `bash scripts/deploy-and-run.sh --dev-tools` (without the flag the pages `/dev-tools/api-flows/` and `/dev-tools/api-flows/mcp.html` do not exist, and the links of the architecture map to them fail).

**Not verified.**
- Real `Mcp-Method`/`Mcp-Name` headers from a client; the refusal shape of a server with no issuer on a deployed stack.
- The look of the consent page after phase 6a (no screenshot, narrow screen not checked).
- The security review read the code statically and left out: the sign-up and header dialogs, REST controllers other than user and API key, the API-key code, the auth change log, scripts.

**Known limits, not decided (owner's call).**
- `/mcp` forwards no client address, so all assistants share the per-address limits on registration and contact reveal (belongs to improvement-262; nothing written there).
- A sign-in from `/ads/<id>` or `/providers/<id>` returns to `/` (those routes forward to the root).
- The k8s layer passes none of the `AUTH_*` variables.
- A registered redirect address containing a comma is split by the library's store when read back; noted by the security review as not exploitable, not fixed.
- Whether API keys keep full rights; the settings are read seven times in one page load; `SiteSignInUrl` repeats the entry-path literal of `SiteClientRegistrationConfig`.
- improvement-133 names a method that no longer exists; the old Sonar token stays in the git history and valid on the local server until revoked.

**Environment traps met in this work.**
- The machine clock can jump backwards (WSL2): Sonar then refuses the analysis ("Validate project" failed) and e2e tests may time out. Check `date -u` against the run id before blaming the code.
- The CI stops SonarQube at the end of a run that found it stopped, so the dashboard card does not open afterwards.
- `bash scripts/ci.sh --rebuild` restarts the runner and loses a run triggered at the same moment. `--keep-e2e-stack` leaves the e2e app on port 18081, not 8081.
- A change of `/mcp` or REST behaviour must also be checked against `docs/api-collections` (both collections and the MCP page): unit and integration tests did not catch it.
- Databases holding `01-auth-schema` or `01-user-schema` from before phase 3 must be reset once (D7). The local dev database holds probe users and clients left by manual checks.
- Committing passes the project hook only after the owner writes exactly «зроби коміт». A `scripts/*.sh` call is blocked until `.claude/nav/context-loading.md`, `.claude/nav/flows.md` and `.claude/rules/scripts.md` were read in the session.
- `deep-review` of a large scope can hand back with no result: run it on path scopes of about 15 to 20 files. Its lenses check structure, not security: run `/security-review` for a phase that decides on untrusted input.

**Working agreements with the owner.**
- Every action is presented first (plain words, then the technical layer) and runs only after a literal yes. A question is answered, not turned into a change or an unasked proposal.
- Every advice with a path, port, flag or command is checked against the code or a run before it is given. Answers are short and in Ukrainian.
- Write into improvement-133 or improvement-223 only on request; never start `ci.sh` while a run is active; never pass a flaky test by raising timeouts or adding waits; `platform-commons` tests add no Sonar coverage, so such tests go to `integration-tests`.

## Execution status and resume point (snapshot of 2026-11-24)

**2026-12-02:** `feature/backlog-work` is merged into this branch (`994f47d1`). **The phase 1 gate passed** (see the two gate sections below): review, documentation sync, architecture-map check and the full CI (1209 unit and 1257 integration tests, 73 Playwright tests, API collection flows 786 steps passed and 2 skipped, Sonar quality gate passed, lint, ShellCheck, manifests). The gate is committed as `57ad6ca2`. Phases 2 and 5 are done and their gates passed (2026-12-03, 2026-12-04); **next: phase 3 (sign-in server)**. The bullets below describe the earlier snapshot. The local cluster database was not checked for the old change set (no cluster context in this session); reset it before the next cluster deploy if it holds `01-apikey-schema`.

Work is paused after phase 1 steps 1.1 and 1.2; the phase 1 gate has not run yet.

- **Branch:** `feature/improvement-261-sign-in-server`, cut from `feature/backlog-work` at `a6bbf80a`; at the snapshot it is 3 commits ahead of it (the plan `4ced058f`, step 1.1 `33145e01`, step 1.2 `ceb7a354`) plus the commit that holds this section. The work was paused on `feature/backlog-work`. At the end this branch is merged back into `feature/backlog-work` on the owner's command, nothing is pushed.
- **Done:** phase 0 (0.1 dropped, 0.2 settings and D1–D11 recorded, 0.3 not needed because D1 chose own CIMD code); step 1.1 (module, package, change log and bean renamed; build and 1234 integration tests green; application started on a reset development database with `01-auth-schema` recorded and `api_key` created); step 1.2 (rules file, READMEs, module lists, `Also affects` of the two decision records, generated architecture map).
- **Next, the phase 1 gate:** `/code-review`, `/sync-docs`, `/check-architecture-map`, then the full CI (`bash scripts/ci.sh`). The CI database container `ci-advertisement-db` still holds the old change-set row `01-apikey-schema`; reset it once if the CI run does not do that itself. Then phase 2.
- **State of the machine at the snapshot:** the working tree was clean on this branch; the development database was reset and the application ran at `http://localhost:8081` (stop it with `/docker-clean` if the ports are needed).
- **To resume:** `git switch feature/improvement-261-sign-in-server`; if `feature/backlog-work` moved meanwhile, merge it into this branch first; read this section and "Executor steps", and start with the phase 1 gate.
- **Open items for the owner, not blocking:** the fate of the API keys (question 3 of the design); the Thymeleaf idea for exporting advertisements is deferred; the open question about the `promoted` sort display sits in [improvement-269](improvement-269-minor-review-fixes-rest-list-enrichment-page-validation-mcp-description-ui-cleanups.md).

## Phase 1 gate: review findings (2026-12-02)

`/code-review a6bbf80a..ceb7a354` (static, no separate verification step; its report names no level). Items 1-4 fixed on 2026-12-02; `ArchitectureRulesTest` 27 tests green.

1. `ArchitectureRulesTest.marketplace_must_not_import_starter_internals`: the pattern allows no segment between the starter package and `util|services|repository`, so `org.ost.auth.apikey.services` is not covered. Done.
2. `ArchitectureRulesTest.starters_must_not_depend_on_vaadin` (older than this task): the hand-written list omits four starters; build it from `STARTER_PACKAGES`. Done.
3. Related section: the link to `apikey-spring-boot-starter.md` is dead. Done.
4. `OptionalStarterAbsenceTest`, `OptionalStarterRestAbsenceTest`: missing space after a comma. Done.
5. A database that holds `01-apikey-schema` fails on the new change set unless reset (intended by D7); check the CI database and the local cluster database. No code change.

## Phase 1 gate: documentation sync (2026-12-02)

`/sync-docs task 261`, six read-only haiku checkers. The corrections below were applied on 2026-12-02, with the second consumer (`marketplace-rest-api`) added to the `ApiKeyManagementService` wording; the architecture map was regenerated and its freshness check passed.

Applied (documents and comments only): `ApiKeyService` and `ApiKeyPort` Javadoc; the auth starter README; `platform-commons` README (`<domain>.model` wording); `integration-tests` pom description and two README rows; `ApiKeyManagementService` in the orchestrator rules inventory; root README (the allow-listed exception of the two-port rule); headers of `build.sh`, `sonar-project.properties`, `clean.bat`; the CI README intro; two `.gitignore` group comments; the old starter name in improvement-248 and improvement-262.

Rejected: `ci.yaml` header (`docker-entrypoint.sh` does copy the file); the orchestrator rules sentence on concrete starter classes (a constraint); a comment on `lombok-mapstruct-binding`.

Code findings, not fixed by the sync: `ArchitectureMetricsExport.MODULE_PACKAGES` lacks several modules, the auth starter among them; `clean.bat --build` skips four module `target` folders; unused `org.jetbrains:annotations` dependency in the auth starter pom; dead and repeated `.gitignore` entries; several `because(...)` texts of `ArchitectureRulesTest` say more or less than their rule checks.

## Phase 1 gate: package of the code findings (2026-12-02/03)

Done on 2026-12-03, verified by `build-and-test.sh --unit --integration --sandbox --archunit-metrics` (1209 unit and 1257 integration tests green, the metrics file lists 17 modules): the metrics export lists the auth, contact, feedback, promotion, REST, MCP and sanitizer modules; `clean.bat --build` removes their missing `target` folders; the unused `org.jetbrains:annotations` dependency of the auth starter is gone; the dead and repeated `.gitignore` entries are gone; two `because(...)` texts of `ArchitectureRulesTest` follow their checks. The other three reported texts stay: the taxon rule has no such text, and the SQL predicate and util class rules read correctly.

## Current state (checked on 2026-11-23)

- The site's UI signs in through its own code: `AuthService.login()` (`marketplace-app/.../services/auth/AuthService.java`) runs behind a Vaadin dialog (`LoginDialog`). Spring's form login is disabled and `SecurityConfig` permits every request.
- The server keeps a session. Failed sign-ins are limited per address and per e-mail (5 in 15 minutes, `FailureRateLimiter`). The session id is rotated after a successful sign-in. The language chosen at sign-in travels in the principal (`UserPrincipal`).
- The REST API has two security chains: HTTP Basic only for issuing an API key, and a bearer-key chain for the rest of `/api/**`.
- An API key is long-lived and carries all rights of its owner.
- The MCP module has no sign-in of its own; it forwards the caller's key unchanged and permits every request to `/mcp`.
- No OAuth authorization server exists in the project.
- Users and `{bcrypt}` password hashes live in `user-spring-boot-starter`; registration goes through `UserAccountPort.register`.

## Why change

- There are three separate ways in: the UI session, the API key issued through HTTP Basic, and the key forwarded by the MCP module.
- Web-chat assistants (Claude, ChatGPT, Gemini in a browser) accept only a standard OAuth sign-in. Supporting them as they are would add a fourth way in, and the same rules (failure limits, sessions, passwords, rights) would live in four places.
- One sign-in system keeps those rules in one place and lets later clients (a mobile application, another site) reuse the same login page.

## Goal and requirements

One authorization server inside the application, one login page and one consent page for people and assistants, built so that a later move to Keycloak or another issuer changes only the pages and the migration of users.

Requirements every part of the design meets:
- One login for people and assistants; reading the public catalogue works without signing in and sign-in is asked at the first write.
- An assistant's pass is short-lived, issued for this site only and limited to the person's own content; it never allows an administrator or moderator operation, even for an administrator.
- Client registration works both through dynamic client registration (DCR) and through client ID metadata documents (CIMD).
- Clients and passes are stored, so a restart disconnects nobody.
- Social login (Google, Facebook, others), registration with e-mail and password recovery can be added later without a second sign-in system.
- The domain code (controllers, orchestrator, starters) sees only a local user id and does not change when the issuer changes; no starter gains a dependency on another module.

Measured by: the number of places that check credentials (three security chains today; target one authorization server plus the resource checks of the REST API), and by the scenario of the last phase passing with a real client.

## Decisions taken (owner, 2026-11-23)

- **Path A:** the authorization server is built on Spring Security 7.1.x (already brought by Spring Boot 4.1.2; no vendor, no extra service, users and `{bcrypt}` hashes stay where they are). Keycloak, Zitadel, Ory Hydra and managed services were compared and are not chosen now (see "Options compared").
- **One new starter** (working name `auth-spring-boot-starter`, package root `org.ost.auth`) is made by renaming `apikey-spring-boot-starter` (phase 1, a pure move) and then extended with the authorization server's configuration, its tables and the renewal-pass rotation. The issuer+subject mapping lives in `user-spring-boot-starter`. The login and consent pages and the site's OIDC client live in `marketplace-app`. The ports and DTOs of the keys stay in `platform-commons`.
- **Pages outside Vaadin:** the login and consent pages are server-rendered (Thymeleaf, brought by Spring Boot; it adds the CSRF token to forms and reads the site's existing translation files). The site's Vaadin UI only redirects to them. Using Thymeleaf for other purposes (for example an export of advertisements) is a separate later idea and is not part of this task.
- **The site signs in as an OIDC client of its own server (U2).** Phase 4 starts with a proof on the real Vaadin version; the shared form-login session (U1) is the written fallback if the proof fails.
- **Passes:** 15 minutes; renewal passes 30 days, rotated on each use with reuse detection (own code, with a fourth table); the REST API accepts exactly two audiences (its own address and the `/mcp` address) and refuses any other.
- **Rights:** a pass carries the scope `marketplace.own` only; a new forwarder hook `CredentialScopeHook` and a marker authority make `AuthorizationService.isAdmin` and `isModerator` answer "no" for a restricted pass.
- **A social account whose verified e-mail matches an existing user** is linked only after the person signs in once with the password; an unverified provider e-mail is refused; the mapping table allows several rows per user.
- **Records of decisions:** ADR-078, ADR-087, ADR-088 and ADR-092 and the rule files named under "Differences" change in place, through `/record-decision`, in the commit that makes them untrue; the new record for the sign-in server is written when the first phase of the server lands.
- **Open, not blocking:** the fate of the API keys (question 3: keep them for scripts, or issue them through the same system). They keep working through every phase; the decision decides only what stays inside the new starter.
- Out of scope: spam and abuse protection ([improvement-262](improvement-262-assistant-created-content-is-limited-marked-and-reviewable-spam-and-abuse-protection.md)); the generic MCP engine ([improvement-259](improvement-259-generic-openapi-mcp-engine-no-per-operation-code-serves-several-rest-apis.md)); the self-description of the REST API ([improvement-260](improvement-260-rest-api-describes-itself-completely-and-writes-its-catalog-file-at-build.md)); social login, registration with e-mail, password recovery and passkeys (later tasks).

## Design

- **Seam (first functional step under any choice):** the REST API validates standard JWT passes with the issuer address from configuration; one table maps issuer and `sub` to the local user id; the security context carries the same `Long` as today (`Authentication.getName()` is the decimal actor id on every chain). `AuthContextService` stops branching on the principal's runtime type. Controllers, orchestrator use cases and starters keep seeing a local user id.
- **What a person sees in a web chat:** the person pastes the site's address; reading works at once; at the first write the chat shows a sign-in button; the person signs in on the site's login page, sees the assistant's name and web address on the consent page and presses "Allow". A person already signed in on the site presses only "Allow".
- **Move to Keycloak later changes:** the issuer address in configuration; the site's sign-in client points to Keycloak; the starter's server code, pages and four tables are removed; users are exported (e-mail, name, password hash without the `{bcrypt}` prefix) and imported into Keycloak with a bcrypt hash extension; one mapping row per user is added. Assistants connect once more (their passes are not moved). It does not change controllers, the orchestrator, the starters, the mapping lookup, the REST and MCP checks.
- **Rules that keep the move cheap:** a person is identified by a stable subject id, never by e-mail; the subject the server puts into a pass is a random id kept in the mapping table; the REST API and the MCP module use no classes of the Spring authorization server; clients and passes are treated as reissuable.

## Options considered

| | A: in the application (chosen) | Keycloak | Ory Hydra | Managed (Auth0, Clerk, WorkOS) |
|---|---|---|---|---|
| Ready | Sign-in server, PKCE, consent hook, DCR, token checks, resource metadata, social login (Spring) | Login, registration, e-mail check, recovery, social login, passkeys, DCR | OAuth server, DCR | Everything, including CIMD |
| Hand-written | Pages, own CIMD resolver, renewal passes with reuse detection, mapping, failure limit on the new page, the rights rule | Page theme, user import, mapping | Pages, mapping | Mapping |
| CIMD | Own code adapted from an MIT sample | Experimental (`--features=cimd`), ChatGPT's CIMD unsupported per its guide | Enterprise licence only | Yes |
| Users and `{bcrypt}` | Stay | Need a third-party hash extension | Stay | Imported (Auth0 accepts bcrypt) |
| Extra service | None | Server, its own database, upgrades | Server, database | None, paid per user |
| First build (estimate) | 11 to 15 days with all gates | 5 to 8 days | 8 to 12 days | 3 to 5 days |

Ranking by quality, then effort: A, managed, Keycloak, Hydra. A meets every requirement today and adds no service; managed moves users and pages to a vendor (against the decision that pages are the site's own); Keycloak brings the most ready features for later but its CIMD is experimental and unusable with ChatGPT and it cannot read `{bcrypt}` without an extension; Hydra needs the same pages as A plus a second service.

## Risks

- **The site as an OIDC client in the same process (largest).** A shared HTTP session needs separate security-context keys; the client registration is built by hand (issuer discovery at start would call the not-yet-running application); the principal in views and logout with `oauth2Login` are unproven on Vaadin 25.3.5, so step 4.1 is a proof that must pass before phase 4 continues; U1 is the written fallback.
- **Renewal passes are own code.** Spring refuses refresh tokens for public clients and has no reuse detection; a mistake here is a security bug. Tests include audience not growing on refresh and `resource` on refresh matching the original.
- **Own CIMD resolver** fetches an address supplied by a stranger: SSRF guard (no redirects, no internal addresses, short timeout, size cap), exact `client_id` equals the URL, exact `redirect_uri` match.
- **The site's front door changes.** A fault stops every sign-in. The old dialog is removed last, after Playwright covers the new sign-in.
- **Open DCR fills the client table** with junk; cleanup of unused clients is in the plan; flooding itself belongs to improvement-262.
- **A chat client that sends no scope** skips the consent page; the rule that a pass without the scope can only read is made and tested.
- **Gemini's callback** was reported to stop after the sign-in by one developer; unverified (step 7.2).
- **Cost:** about 11 to 18 million tokens and 11 to 15 working days with the review, documentation sync and full CI of every phase; estimates, not measured.

## Phases

Execution order: **0, 1, 2, 5, 3, 4, 6, 7, 8** (the rights of a pass come before the sign-in server so that no pass ever exists without the restriction). Every phase ends with its own review (`/deep-review` for phases 3, 4 and 5), documentation sync, architecture-map check when a module, port or hook changed, and full CI.

| Phase | Content | Done when |
|---|---|---|
| 0. Preparation | Fix the settings (one group `marketplace.auth.*`, driven by `AUTH_*` variables in dev and prod); rewrite the change logs in place and reset the dev and CI databases once; pin the library facts that remain | Decisions and the setting names recorded here |
| 1. Module | Rename `apikey-spring-boot-starter` to `auth-spring-boot-starter`, a pure move | Build, tests and architecture rules green |
| 2. Seam | Mapping table in `user-spring-boot-starter`; REST accepts standard JWT next to API keys; one principal shape, no type branching | Nothing changed for users, tests green |
| 5. Pass rights | `CredentialScopeHook` and the marker authority; every administrator and moderator decision point refuses a restricted pass | Tests for an administrator and a moderator with a restricted pass |
| 3. Sign-in server | Four tables and the protocol configuration in the new starter; DCR, own CIMD, renewal passes with reuse detection, signing key, pass content | Integration tests for DCR and CIMD; a restart disconnects nobody |
| 3a. Limits on the open entrances | The sign-in server's unauthenticated entrances (registration, URL clients, authorize and token requests) get a bounded, remembered document lookup and per-source limits; the blocklist of the document fetch is completed | Flood tests: concurrent fetches bounded, repeated refusals answered from memory, the 21st registration of an hour refused with 429 |
| 3b. The Sonar token stays out of the repository | The local Sonar token is written by a script into a tracked file and gets committed with every regeneration; it moves to a git-ignored file that the existing self-healing check creates when it is missing or invalid | done 2026-12-05 |
| 3c. The CI cache reset removes stopped containers that hold the volumes | `--reset-cache` removed one container by name, so a stopped build container left by an earlier run blocked the reset for good; it now removes every stopped container that mounts either volume | done 2026-12-05 |
| 4. Pages and the site's sign-in | Proof against Vaadin 25.3.5 first; login and consent pages; the site as an OIDC client; Playwright; old dialog removed last | Full Playwright run green |
| 6. `/mcp` | `/mcp` validates passes and describes itself; sign-in at the first write; the two audiences | Any other audience is refused |
| 7. End to end | Scenario and restart tests; a local walk-through with Claude Code, then a real web-chat client (connect, sign in, create a provider profile, create an advertisement, hit a validation error, recover) | The scenario of this task passes |
| 8. Documentation and close | New record, ADR-078, 087, 092 changed with their code, rule files, sync, review, full CI | Task closed |

The executable steps of every phase (executor model, exact files, tests) follow in "Executor steps".

## Executor steps

Rules for every step (they bind each executor; not repeated per step):

- Before its first edit the executor reads `/app/CLAUDE.md`, `/app/.claude/rules.md`, the rule file of every module it touches, and `.claude/rules/java-no-type-branching.md`. Before any `scripts/*.sh` it reads `.claude/rules/scripts.md` and checks `.claude/nav/flows.md`.
- The main thread presents each step with the Approval Rule's two layers (plain-language, then Summary/Agent/Model/Input/Result). It also writes the step into the task file first and waits for a literal "yes". Agents never commit.
- Code rules: Lombok first, `@NonNull` on public parameters, no `Optional` parameters, one-line comments without task or ADR numbers, `JdbcClient` only, `remarks` on every Liquibase table and column, no starter imports another starter.
- Execution order: **0 → 1 → 2 → 5 → 3 → 4 → 6 → 7 → 8**. Phase 5 needs only the marker that phase 2 sets, and it must be merged before phase 3 can issue a real pass.
- Phase gate (the same for every phase, after its last step): the main thread runs `/code-review` at its default level, or `/deep-review` for phases 3, 4 and 5 (security), and states the level. It then runs `/sync-docs` on the phase's diff, `/check-architecture-map` when a module, port or hook changed, and `bash scripts/ci.sh` (unit → integration → e2e → Sonar). It records the Coverage lines in the task file. Phases 4, 6 and 7 also need the full Playwright run (`e2e --full --ux`) green, which `ci.sh` includes.

Settings: one home. Every value below is defined once as `marketplace.auth.*` and is driven by a variable of the repo-root `.env` (the same way `ADMIN_PASSWORD_HASH` is): `application-dev.yml` reads `${VARIABLE:dev default}` (the variable overrides the default), `application-prod.yml` reads `${VARIABLE}` and the application refuses to start without it, and `docker-compose.app.yml`, `run.sh`, `scripts/run-local.bat`, the local CI scripts and the "Environment Variables" table of `INFRASTRUCTURE.md` carry the same names. The REST, MCP and application modules cannot import the starter's class, so each reads the same `marketplace.auth.*` keys with its own small record; there are no separate `marketplace.rest-api.auth.*`, `marketplace.mcp.auth.*` or `marketplace.site-login.*` groups.

| Key | Variable | Dev default | Prod |
|---|---|---|---|
| `marketplace.auth.issuer` | `AUTH_ISSUER` | `http://localhost:8080` | required, no default (the public address; it is inside every pass and in the mapping table, so it is fixed before the first real pass) |
| `marketplace.auth.internal-base-url` | `AUTH_INTERNAL_BASE_URL` | `http://localhost:${server.port}` | same default; the token and JWKS URLs the application itself calls are derived from it (no hairpin through the public address) |
| `marketplace.auth.signing-key`, `marketplace.auth.signing-key-id` | `AUTH_SIGNING_KEY`, `AUTH_SIGNING_KEY_ID` | a fixed development key and `kid` | required (RSA private key PEM and a stable `kid`) |
| `marketplace.auth.access-token-ttl` / `refresh-token-ttl` | `AUTH_ACCESS_TOKEN_TTL`, `AUTH_REFRESH_TOKEN_TTL` | `15m` / `30d` | same defaults, overridable |
| `marketplace.auth.audiences` | `AUTH_AUDIENCES` | `<issuer>/api`, `<issuer>/mcp` | same default, overridable |
| `marketplace.auth.site-client.client-id` / `secret` / `redirect-uri` | `AUTH_SITE_CLIENT_ID`, `AUTH_SITE_CLIENT_SECRET`, `AUTH_SITE_REDIRECT_URI` | `marketplace-site`, a development secret, `{baseUrl}/login/oauth2/code/site` | secret required; the others default as in dev |

Readers: `AuthServerProperties` (starter, the full set), `RestApiAuthProperties` (rest-api: `issuer`, `internal-base-url`, `audiences`; the JWT path is off when `issuer` is unset), `McpAuthProperties` (mcp: `issuer`, `internal-base-url`, resource URI `<issuer>/mcp`), `SiteLoginProperties` (app: `issuer`, `internal-base-url`, the site client).

Scope names: `marketplace.own` (the only scope a third-party client can be granted; any write by a
pass needs it; reads need none) and `openid` (site client only).

---

### Phase 0 — Preparation

**0.1 Change logs are rewritten in place.** Executor: main thread. The application is not in production, so no identity of an existing change set is preserved: the change log of the keys moves into the new starter, every table of this task goes into the `01` change file of its starter (see 1.1, 2.1 and 3.1), and the dev and CI databases are reset once after the edits (`bash scripts/deploy-and-run.sh --reset-only-db`, and the same reset for the CI database) because their `databasechangelog` rows record the old file and checksum. No `logicalFilePath`. Result: a note here that the reset was done.

**0.2 Settings and the decisions.** Executor: main thread with the owner. It records the settings table above (variables, dev defaults, prod required) and the owner's answers to D1–D11 below in the task file. The public host is not needed now: in dev the issuer is `http://localhost:8080`, in prod `AUTH_ISSUER` is set when the application goes live. It records the new decision "sign-in server inside the application" through `/record-decision` once the owner accepts the design (owner's rule). ADR-078/087/092 change later, in the commits that make them untrue.

**0.3 Library check, only if D1 = A1.** Executor: sonnet. It pins `org.springaicommunity:mcp-authorization-server:0.1.14`
as a version property in the root `pom.xml` (no range), confirms Apache-2.0 and Boot 4.1 / Security 7.1.2 in its pom,
and records in the task file the open issues #125, #126, #127, #134 and how each is avoided (see D1).

Gate: decisions recorded; no code, so no CI.

---

### Phase 1 — Module (pure move)

**1.1 Rename `apikey-spring-boot-starter` to `auth-spring-boot-starter`.** Executor: **haiku**. Every file and
edit is fixed by the facts collected on 2026-11-23. Depends on 0.1, D7, D8.
- `git mv apikey-spring-boot-starter auth-spring-boot-starter`. In its `pom.xml:16-18`: artifactId `auth-spring-boot-starter`,
  name `Auth Spring Boot Starter`, and a description naming API keys and the sign-in server.
- Java package `org.ost.apikey.*` → `org.ost.auth.apikey.*` for `entity`, `repository`, `security`, `services`, `spi`.
  `org.ost.apikey.config.ApiKeyAutoConfiguration` → `org.ost.auth.config.AuthAutoConfiguration` with
  `@ComponentScan({"org.ost.auth.apikey.spi","org.ost.auth.apikey.services","org.ost.auth.apikey.repository","org.ost.auth.apikey.security"})`
  and `@EnableJdbcRepositories("org.ost.auth.apikey.repository")`. The Liquibase bean becomes `authLiquibase`
  (`@ConditionalOnMissingBean(name="authLiquibase")`) with change log `classpath:db/auth-changelog/auth-changelog-master.xml`.
- `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports:1` → `org.ost.auth.config.AuthAutoConfiguration`.
- Liquibase (D7): move `db/apikey-changelog/changes/01-apikey-schema.xml` to `db/auth-changelog/changes/01-auth-schema.xml`
  (change set id `01-auth-schema`, same author; the `api_key` table and its index unchanged; no `logicalFilePath`). Replace
  `apikey-changelog-master.xml` with `db/auth-changelog/auth-changelog-master.xml` including that file, with a one-line header
  comment. Phase 3 adds the sign-in server's tables to this same `01` file.
- References (checked on 2026-11-23): root `pom.xml:33` and `:158`; `marketplace-orchestrator/pom.xml:61`; `integration-tests/pom.xml:75`;
  `scripts/clean.bat:81`; `scripts/build-and-test/build.sh:129`; `scripts/sonar/sonar-project.properties:25,45`; `.gitignore:20`;
  `docs/architecture/scripts/model/spi-map.sh` stays unchanged (its subsystem key `apikey` is discovered from the unchanged `platform-commons` package `org.ost.platform.apikey`). Imports in
  `integration-tests/.../support/Level3ScenarioTest.java:8,26`, `level1/apikey/ApiKeyHasherTest.java:4`,
  `ApiKeyRepositoryTest.java:5-7,28`, `ApiKeyServiceTest.java:5-6,39`, `level3/mcp/McpEndToEndTest.java:6,64`;
  `OptionalStarterAbsenceTest.java:68` → `new Starter("auth", "org.ost.auth", ...)`;
  `OptionalStarterRestAbsenceTest.java:57` → `"org.ost.auth."`. In `ArchitectureRulesTest.java:111`, replace `"org.ost.apikey.."` with `"org.ost.auth.."`.
- Move the test folder `integration-tests/src/test/java/org/ost/integrationtests/level1/apikey/` to `level1/auth/` (package rename).
- The existing `ApiKeyRepositoryTest` (moved to `level1/auth/`) already runs the change log on a fresh Testcontainers database and proves that
  `api_key` is created by the new file; no identity test is written.
- `platform-commons` `org.ost.platform.apikey.*` is unchanged; only the Javadoc of `ApiKeyPort.java:9-12` names the new module.
- Verify: `bash scripts/build-and-test.sh --unit --integration --sandbox`; then `bash scripts/deploy-and-run.sh --reset-only-db`
  (the databases are reset once, see 0.1) and check that the application starts and creates `api_key`.

**1.2 Documentation of the move.** Executor: **haiku**, given the exact list. Rename `.claude/rules/apikey-spring-boot-starter.md` → `auth-spring-boot-starter.md`
(frontmatter `paths: ["auth-spring-boot-starter/**"]`, package root `org.ost.auth`, change log path, bean `authLiquibase`), then
run `bash .claude/nav/scripts/check-rule-path-globs.sh`. Also edit `.claude/nav/rules-loading.md:32`, `README.md:150,190,235`,
`platform-commons/README.md:27`, `integration-tests/README.md:90-92` and the module's own `README.md:1,43`. The main thread does
the edits of `CLAUDE.md:31,49,122` itself after their own approval, and runs
`bash docs/architecture/scripts/generate-architecture-model.sh` (which regenerates `architecture-model.json`, `architecture-map.html` and the pointer `DECISIONS.md`).
ADR-088's `**Also affects:**` (`marketplace-app/DECISIONS.md:237`) is changed through `/record-decision`.

Gate as above. Done when the build, the tests and `ArchitectureRulesTest` are green and the application starts on a reset database.

---

### Phase 2 — Seam

**2.1 Mapping table, port and orchestrator service.** Executor: sonnet. Depends on 1. **Done 2026-12-03** (1212 unit and 1267 integration tests green).
- `user-spring-boot-starter/src/main/resources/db/user-changelog/changes/01-user-schema.xml`: a new change set
  `01-user-external-identity-schema` after `01-user-preferences-schema`; no existing change set changes, so no database reset; the file's
  `Description:` header names the table. Table `user_external_identity`: `id` BIGSERIAL PK; `issuer` VARCHAR(255) not null; `subject`
  VARCHAR(255) not null; `actor_id` BIGINT not null, no FK; `created_at` TIMESTAMPTZ not null default now(). Unique (`issuer`,`subject`),
  unique (`issuer`,`actor_id`), index (`actor_id`). `remarks` on the table and every column; `actor_id` carries
  `References user_information(id), no FK` (the database diagram reads that marker). Several rows per user, one per issuer; the site's own
  issuer uses a random UUID subject, never the e-mail or the numeric id.
- `platform-commons/.../user/spi/UserIdentityPort` (Javadoc purpose paragraph): `Optional<Long> findActorId(@NonNull String issuer,
  @NonNull String subject)`; `String subjectFor(@NonNull String issuer, @NonNull Long actorId)`; `void link(@NonNull String issuer,
  @NonNull String subject, @NonNull Long actorId)` (a duplicate fails).
- `user-spring-boot-starter`: `repository/UserExternalIdentityRepository` (JdbcClient, no entity; `subjectFor` inserts a random UUID with
  `ON CONFLICT (issuer, actor_id) DO NOTHING` and re-reads; `deleteByActorId`), `services/UserIdentityService`,
  `spi/UserIdentityPortImpl` (pure delegation, writes `@Transactional`), a `ComponentFactory<UserIdentityPort>` bean in
  `UserAutoConfiguration` beside the other user ports.
- Added after the check: `UserService.delete` and `UserService.purge` delete the account's identity rows in the same transaction, so a pass
  of a deleted account resolves to nobody, the way its API keys go with it.
- Added on review of the plan: `findActorId` joins `user_information` and returns only an account that is not deleted, so a row written
  while the account was being deleted resolves to nobody too; the repository test covers a row linked to a deleted account.
- Changed after the check: `marketplace-orchestrator/.../services/ActorIdentityService` holds a direct mandatory `UserIdentityPort` field
  (the user starter is mandatory; the shape of `AuthorizationService`), same three methods; no factory bean in the orchestrator.
- Tests: `integration-tests/.../level1/user/UserExternalIdentityRepositoryTest` (find; create once; two concurrent `subjectFor` calls
  return one subject; duplicate `link` fails; a second issuer gives a second row; soft delete and purge remove the rows);
  `TestDataCleaner.cleanAll` gets the table before `user_preferences`; orchestrator unit `ActorIdentityServiceTest`.
- Documents: the user starter rules (five ports, the table) and README, the `*Port` examples of `.claude/rules/platform-commons.md`, the
  orchestrator rules "What it owns", the current port list of the naming record in `platform-commons/DECISIONS.md` (through
  `/record-decision`, then the ADR index), the architecture map.
- Verify: `bash scripts/build-and-test.sh --unit --integration --sandbox`. The phase gate follows after step 2.3.

**2.2 One principal shape, no type branching.** Executor: sonnet. Depends on 2.1, D4. Code and tests done on 2026-12-03: CI unit (1221) and integration (1268) tests and 73 Playwright tests green; rules, READMEs, decision records and the map updated; committed as `8e5a5f7c`. Query measurement (local deployment after a development schema reset, one load of the main view by a signed-in administrator, Postgres statement log): 5 HTTP requests, 91 statements, of them the account read by id 4 times and the saved locale once; the settings are read 7 times by code this step does not change. The records of the user-object principal are changed.
- Contract, written once in the Javadoc of `AuthContextService`: on every authenticated request of the Vaadin chain and of both REST
  chains (bearer and Basic), `Authentication.getName()` is the decimal local actor id.
- Changed after the check: the contract is met at the one source of a password sign-in, so no login path has to remember it.
  `UserPrincipal.getUsername()` returns the decimal user id (the lookup stays by e-mail) and the `DaoAuthenticationProvider` of
  `UserAutoConfiguration` sets `forcePrincipalAsString`; the site session and the Basic chain then hold the id as the principal, and no
  user entity or password hash stays in the session. `AuthService` keeps storing the returned authentication. `AuthenticatedPrincipal`
  is removed from `platform-commons` (no reader is left), as are `UserPrincipal.locale` and the locale read in `UserService.toPrincipal`.
  Reason: the earlier text converted the token only in `AuthService`, so on the Basic chain, whose messages are translated through the
  same `AuthContextService`, the name would have stayed the e-mail.
- `marketplace-rest-api/.../api/ApiKeyController.create` takes the `Authentication` and reads the id from its name.
- `AuthContextService`: `getCurrentActorId()` filters with `AuthenticationTrustResolverImpl.isAuthenticated` and maps `getName()` to
  `Long`, with no `instanceof`; `getCurrentUser()` looks the id up with `ActorLookupService.findActiveById`; `getCurrentUserLocale()`
  uses `UserProfileService.findLocale`.
- Changed after the check: both lookups are memoised per HTTP request in one request attribute keyed by the actor id (without a request,
  as on a background UI thread, they read directly). The locale needs it as much as the user does: every translated string in a UI thread
  asks for the current locale.
- Changed on review of the plan: no screen has to remember to drop the memo. The memo is a small bean of its own in `marketplace-app`
  that implements a new forwarder hook `marketplace-orchestrator/.../spi/CurrentUserChangeHook`; `UserProfileService`, the one write path
  of a name, a role and a locale, calls it after `save` and `updateLocale`, so restores and any later caller are covered. The bean depends
  on nothing, which avoids a cycle with `AuthContextService` (it reads through `UserProfileService`). The hook joins the allow-list of
  `ArchitectureRulesTest`, the forwarder table of the orchestrator rules and the test stand-ins.
- Remove the principal refresh path: `LocaleSelectorComponent` (the `refreshCurrentUserInContext` call),
  `UserProfileService.refreshCurrentUserInContext`, `UserAccountPort.refreshCurrentUserInContext`, `UserAccountPortImpl`,
  `UserService.refreshSecurityContext`. After this, `user-spring-boot-starter` writes no security context.
- `RestApiTestSupport` reads the id from `getName()`. Javadoc of `CurrentUserHook`, the `CurrentUserHook` row of
  `.claude/rules/marketplace-orchestrator.md`, the user starter rules and README, the `platform-commons` README.
- Tests: `AuthContextServiceTest` (a `String`-principal token, a `PreAuthenticatedAuthenticationToken(Long)`, anonymous and absent
  authentication, one lookup per request, a read after the hook sees the new data, a deleted account has no current user); a
  `UserProfileService` unit test (both writes call the hook); the sign-in
  returns the id as the name (integration test over `UserAutoConfiguration`); `ApiKeyControllerTest`; Playwright: a user renames their own
  account and the header and the overlay show the new name at once; the existing language-switch flows.
- Verify: `bash scripts/ci.sh --unit --integration --e2e` (the site's sign-in is touched). Measure once the user and preference queries of
  one load of the main view with a SQL log and write the numbers here.
- Not changed: a demoted administrator keeps the role authority of the session until sign-out for the actuator rules, as today; every UI
  and domain decision reads the account afresh.

**2.3 REST accepts standard JWT passes next to API keys.** Executor: sonnet. Depends on 2.1, 2.2. Checked against the code and the
Spring Security 7.1.2 libraries on 2026-12-03. Code and tests done on 2026-12-03 (1230 unit and 1279 integration tests green); committed as `4a816e47`.
  Beyond the text: a pass with a `cnf` claim is refused; a `nimbus-jose-jwt` version pin in the root pom; only Level 3 classes record
  operation coverage. The key fetch is bounded by 2-second timeouts; the REST records are changed. Open before phase 3 sets the issuer: every unknown key id forces a fetch;
  the accepted `typ` and an issuer with a trailing slash are to be checked against the server.
- `marketplace-rest-api/pom.xml`: `spring-boot-starter-security-oauth2-resource-server`.
- New `config/RestApiAuthProperties` (record, `marketplace.auth.*`: `issuer`, `internal-base-url`, `audiences`; unset base url falls back
  to the issuer, unset audiences to `<issuer>/api` and `<issuer>/mcp`). The JWT path is off when `issuer` is unset, and no application
  configuration sets it in this step (phase 3 wires the `AUTH_*` variables together with the server), so the running application is unchanged.
- New `config/ApiKeyAuthenticationProvider` (bearer token without a dot; a generated key never has one): resolves through
  `ApiKeyManagementService`, returns `PreAuthenticatedAuthenticationToken(actorId, null, List.of())`, an unknown key gives
  `InvalidBearerTokenException`. `ApiKeyAuthenticationFilter` is deleted.
- New `config/JwtActorAuthenticationConverter`: (`iss`,`sub`) through `ActorIdentityService.findActorId` (a deleted account resolves to
  nobody); authorities from Spring's `JwtGrantedAuthoritiesConverter` plus `CredentialScopeHook.DELEGATED_PASS_AUTHORITY`; returns
  `PreAuthenticatedAuthenticationToken(actorId, jwt, authorities)`. The constant lives in a new `marketplace-orchestrator/.../spi/CredentialScopeHook`
  (allow-list of `ArchitectureRulesTest`).
- `ApiSecurityConfig`, `@Order(2)` chain: `oauth2ResourceServer` with an authentication-manager resolver (dot: JWT; otherwise the key
  provider; issuer unset: keys only). Decoder: `NimbusJwtDecoder.withJwkSetUri(<internal-base-url>/oauth2/jwks)` (RS256), validators:
  issuer, audience in `audiences`, timestamps. Changed after the check: `JwtTimestampValidator.setAllowEmptyExpiryClaim(false)`, because the
  library accepts a token without `exp` by default; a token without `sub` is refused too. The lazy wrapper of the earlier text is dropped
  unless a test shows that building the decoder calls the key address.
- Changed after the check: `BearerChallengeEntryPoint` stays (Spring's own entry point would drop the JSON body, change the challenge and
  point to a metadata address that does not exist before phase 6). A failure to fetch the signing keys answers 503, not 500.
- Writes: after the public POST rules, `POST|PUT|PATCH|DELETE` go through a new `config/DelegatedWriteAuthorizationManager` (authenticated,
  and a request with the delegated marker also needs `SCOPE_marketplace.own`); the chain's refusal answers 403 with
  `error="insufficient_scope"` from an own handler, as Spring's handler adds it only to its own token types.
- Added after the check: a delegated pass is refused on `/api/api-keys/**` (read and revoke): managing credentials is not the person's content.
- `ApiWriteRateLimitFilter` moves after `BearerTokenAuthenticationFilter` and keys on `Authentication.getName()`, with no type filter.
- Behaviour that changes: a request that carries a bad or revoked bearer value on a public read is answered 401; today it is served as
  anonymous. This is the standard bearer behaviour and lets a client learn that its pass expired.
- `OpenApiConfig`: `bearerKey` stays, the description says a key or a pass.
- Tests (`integration-tests/.../level2/restapi/RestJwtAuthenticationTest`, a test RSA key served by a stub key address on loopback): a valid
  pass reads and writes own content; no scope: reads, 403 on a write; wrong audience (also the site client id, as an identity token has),
  wrong issuer, expired, without `exp`, without `sub`, signed by another key, unsigned, unknown subject, deleted account: 401 with a Bearer
  challenge; key address unreachable: 503; the start does not call it; a pass on `/api/api-keys`: 403; an API key still works; a bad value
  on a public read: 401; the write limit counts pass writes. Existing REST and Level 3 tests pass.
- ADR-087 changes through `/record-decision` (text shown for approval after the code), the REST rules and README, the map.
- Verify: `bash scripts/build-and-test.sh --unit --integration --sandbox`; the phase 2 gate follows.
- For phase 5, not decided here: whether a delegated pass may delete or edit the account itself.

**2.4 Findings of the two phase 2 reviews (`83feddf5..4a816e47`) and the open points of 2.3.** Proposed 2026-12-03; waits for approval.
Both `/code-review` (7 findings, no verification step) and `/deep-review` (5 confirmed, 6 left unverified because the run was cut
short; checked by reading afterwards) ran; they share no finding.
- A site session of a deleted account: saving fails with a `NullPointerException` and the saved language keeps overriding the choice.
  Fix at the root: a filter in the site's security chain ends a session whose id no longer resolves to an active account; unit test and a
  Playwright step (an administrator deletes a signed-in user).
- `UserDeleteService` reports the deleted account to `CurrentUserChangeHook`; unit test.
- `PassDecoderFactory`: an unknown key id must not force a fetch every time (rate-limited cached Nimbus key source with the same
  timeouts, verified against the library first; a test counts fetches); the key address becomes the optional setting
  `marketplace.auth.jwk-set-uri`, default `<internal-base-url>/oauth2/jwks`, so another issuer needs no code change.
- `RestApiAuthProperties`: default audiences from the issuer without its trailing slash.
- One writer for the filter-level JSON errors (401, 403, 429, 503) built on `ErrorResponse`.
- `@NonNull` on the post processor parameter in `ApiSecurityConfig`.
- The REST test stack list gets one home shared by `@Level3ScenarioTest`, `RestJwtAuthenticationTest` and the MCP end-to-end test.
- Documents: `integration-tests/README.md` row of `ApiAuthenticationChainScenarioTest`; `marketplace-rest-api/README.md` (writes take a key
  or a pass); `platform-commons/DECISIONS.md` ADR-001 port list gains `UserIdentityPort`; `marketplace-app/DECISIONS.md` ADR-071 (the locale
  no longer comes from the principal, through `/record-decision`); the user note of `spi-map.sh`; the map regenerated with a fresh
  ArchUnit export.
- Not changed: an administrator's pass keeps administrator rights until phase 5, which is next and precedes any issued pass; the
  `link` method stays for the planned social sign-in.
- Verify: `bash scripts/build-and-test.sh --unit --integration --sandbox --archunit-metrics`; then the rest of the phase 2 gate
  (`/sync-docs task 261`, `/check-architecture-map`, full `bash scripts/ci.sh`).

**2.4 gate result (2026-12-03):** unit, integration, API flows, Sonar, lint, ShellCheck and manifests passed; **E2E failed**, 72 passed,
1 failed on both attempts: the new step of `07-marketplace-delete-flow` (the signed-in deleted user). Evidence in the trace: after the
session ends the page reloads without end, every following request gets a new session id and each UIDL call answers
`sessionExpired`, the screen stays blank. Reproduced locally (205 session ends in 20 s). Cause: Vaadin installs its own `SecurityContextHolderStrategy` after all singletons are
created, while the filter's `SecurityContextLogoutHandler` field keeps the strategy of the moment the filter chain was built; the handler
clears the wrong context, the request stays authenticated and the new session gets the context again. Proposed, waits for approval: the
filter ends the session through `AuthService.logout()`, the application's own sign-out, which reads the strategy when called; a unit test
that swaps the strategy after the filter is built; the spec and the full CI again. The corrections of `/sync-docs` and the record texts
wait for approval too.

**2.4 fixed and the gate rerun (2026-12-03):** the filter signs out through `AuthService.logout()`; spec 07 green with one session end.
Full CI green: 1240 unit and 1279 integration tests, 73 Playwright tests, API collection flows 786 steps passed and 2 skipped, Sonar
quality gate passed with no code smells, lint, ShellCheck, manifests, ArchUnit, documents.
The corrections of `/sync-docs` and the changes of the three records were applied on 2026-12-03. **The phase 2 gate is passed**, committed as `17064d27`.

Gate as above; done when nothing changed for users and the tests are green.

---

### Phase 5 — Pass rights (executed right after phase 2)

Checked against the code on 2026-12-03; **code and tests done on 2026-12-03** (two parallel agents; 1257 unit and 1303 integration tests green). The two records are changed. Every role decision of the orchestrator and the REST adapter goes through
`AuthorizationService.isAdmin`/`isModerator`; the other role checks are data integrity (`UserService`, last administrator) or the
site's own chain (actuator), which accepts no pass.

**5.1 A delegated pass holds no role rights, and the account is not its to delete.** Executor: sonnet. Depends on 2.3, D2.
- `marketplace-orchestrator/.../spi/CredentialScopeHook`: one method `boolean isDelegatedPass()`; the constant stays. Changed after the
  check: the earlier text handed over a set of scopes that no decision reads (the write scope is already checked by the REST chain).
- Changed after the check: the implementation lives in `marketplace-rest-api` (`config/DelegatedPassCredentialScope`, no dependencies, so
  no bean cycle), the adapter that grants the marker authority also reads it; no class in `marketplace-app` and no test stand-in that
  copies the rule. Test contexts without the REST adapter get a stub.
- `AuthorizationService`: `isAdmin` and `isModerator` answer false for a delegated pass; every other rule composes them.
- Added after the check (a flaw of the earlier text): `canDeleteAccount` forbids an administrator to delete their own account by asking
  `isAdmin`; with the role hidden, an administrator's pass could delete that account. `canDeleteAccount` therefore refuses every
  delegated pass: deleting an account, one's own included, is not editing one's content.
- A new architecture rule: in the orchestrator, the REST adapter and the application only `AuthorizationService` uses
  `UserAuthorizationPort`, so no later code decides a role past this check.
- `ArchitectureRulesTest` allow-list already names the hook; the forwarder table of the orchestrator rules and the REST rules follow.
- Tests: `AuthorizationServiceTest` (an administrator and a moderator through a pass: no `isAdmin`/`isModerator`, no other's resource,
  own resource and own profile edit allowed, no role change, no account deletion; without a pass the results equal today's);
  a unit test of the hook implementation.

**5.2 Every decision point refuses a pass over HTTP.** Executor: sonnet. Depends on 5.1.
`integration-tests/.../level2/restapi` beside the pass tests (passes are minted there; the level 3 stack carries no issuer): an
administrator and a moderator, each with a pass with `marketplace.own` (403) and with an API key (today's status): the user list and
another user, the moderation queue and an approval, taxon create and delete, the audit timeline, another's contact view counts, another
user's role change and deletion, another's advertisement and provider profile, the SUPPORT profile type; with the pass the own
advertisement, profile and name are allowed and the own account deletion is refused.

Records after the code (text shown for approval): the account deletion rule and the sign-in decision. Verify:
`bash scripts/build-and-test.sh --unit --integration --sandbox`. **Phase 5 reviews (2026-12-04):** `/code-review` and `/deep-review` on the uncommitted changes found no functional or security bug.
Proposed fixes, wait for approval: the forwarder section of the orchestrator rules contradicts itself about where an implementor lives;
the published API description does not say that a signed pass holds no role and deletes no account (one sentence in the scheme
description of `OpenApiConfig` and on `deleteUser`); the register-with-role test step gets one home in `AbstractRestApiScenarioTest`;
the title of the account deletion record names the pass too. Then `/sync-docs`, `/check-architecture-map` and the full CI.

**Phase 5 gate (2026-12-04):** the review fixes are applied; full CI green (1257 unit and 1303 integration tests, 73 Playwright tests,
API collection flows 786 steps passed and 2 skipped, Sonar quality gate passed with no code smells). `/sync-docs` on the phase diff
found corrections, applied on 2026-12-04 (**the phase 5 gate is passed**, commit `fef88515`): where forwarder implementors live (orchestrator and platform rules), how
`EntityExistenceService` holds its ports (orchestrator rules and README), the `config/health` package (application rules), the write
scope check in the REST README's data flow, two rows of the integration-tests README and two entries of its rules.

Gate as above (`/deep-review`; `/code-review` too, as the two found
different things in phase 2).

---

### Phase 3 — Sign-in server (in `auth-spring-boot-starter`)

**3.1 Tables.** Executor: sonnet. Depends on 1. **Done 2026-12-04** (all four tables in the `01` change set; `AuthorizationServerSchemaTest` covers all four; uncommitted).
`auth-spring-boot-starter/src/main/resources/db/auth-changelog/changes/01-auth-schema.xml` (new change sets in the file of step 1.1): `oauth2_registered_client`,
`oauth2_authorization` and `oauth2_authorization_consent`, column for column from the 7.1.2 jar's
`oauth2-registered-client-schema.sql`, `oauth2-authorization-schema.sql` and `oauth2-authorization-consent-schema.sql`, with every `blob` → `TEXT` and every
`timestamp` → `TIMESTAMPTZ`. Verified against the 7.1.2 jar on 2026-12-04: `oauth2_registered_client.id` and `client_id`, and `registered_client_id` in `oauth2_authorization` and `oauth2_authorization_consent`, are `VARCHAR(2048)` instead of the jar's 100, because a CIMD client's id is its URL (the id stays `VARCHAR(100)` where Spring generates it, as in `oauth2_authorization.id`). The columns are written into the `01` change set in place (D7), no `02`. And `oauth2_refresh_token_use` (`token_hash` CHAR(64) PK, SHA-256 hex;
`authorization_id` VARCHAR(100) not null; `used_at` TIMESTAMPTZ not null default now()), index (`authorization_id`), no FK
(row cleanup in 3.6). `remarks` on every table and column. All of them are in the one `01` file included from `auth-changelog-master.xml`.
Test: `level1/auth/AuthorizationServerSchemaTest` saves and reads one `RegisteredClient` and one `OAuth2Authorization` through
`JdbcRegisteredClientRepository`/`JdbcOAuth2AuthorizationService`.

**3.2 Protocol configuration.** Executor: opus (security design inside the given frame). Depends on 3.1.
- `auth-spring-boot-starter/pom.xml`: `spring-boot-starter-security-oauth2-authorization-server`.
- `org.ost.auth.server.config.AuthServerProperties` (record over the `marketplace.auth.*` keys of the settings table; `prod` fails to start without `issuer` and `signing-key`).
- Variables wiring (same path as `ADMIN_PASSWORD_HASH`): the `AUTH_*` names in the repo-root `.env`; `application-dev.yml` with dev defaults and `application-prod.yml` without; `scripts/deploy-and-run/docker-compose.app.yml` and `run.sh` pass them into the container and check the required ones; `scripts/run-local.bat`; the local CI scripts under `scripts/ci/` (read how they pass `ADMIN_*` and do the same); the "Environment Variables" table of `INFRASTRUCTURE.md`.
- `org.ost.auth.server.config.AuthorizationServerConfig` (imported by `AuthAutoConfiguration`): a `SecurityFilterChain` at
  `Ordered.HIGHEST_PRECEDENCE` matching only `OAuth2AuthorizationServerConfigurer.getEndpointsMatcher()` (no overlap with
  `/oauth2/authorization/*` or `/login/oauth2/code/*`, which the site client uses). It enables OIDC and DCR with open registration,
  sets the consent page to `/oauth2/consent`, and on an unauthenticated HTML request sends `LoginUrlAuthenticationEntryPoint("/login")`. Its security
  context lives in its own repository, `HttpSessionSecurityContextRepository` with key `SPRING_SECURITY_CONTEXT_AUTH_SERVER` (not a bean),
  so the site's `oauth2Login` context, which uses the default key, never overwrites it.
- Beans: `JdbcOAuth2AuthorizationService` wrapped as in 3.4, `JdbcOAuth2AuthorizationConsentService`, `JWKSource` from the PEM with
  `signing-key-id` (never a key generated at start), and `AuthorizationServerSettings` with `issuer`.
- `ClientSettingsPolicy`: every DCR and CIMD client gets auth method `none`, PKCE required, consent required, grant types
  `authorization_code` and `refresh_token`, access TTL 15 min, refresh TTL 30 days, `reuseRefreshTokens(false)`, and scopes ⊆ {`marketplace.own`}.
- `ResourceAudienceTokenCustomizer implements OAuth2TokenCustomizer<JwtEncodingContext>` for access tokens: `aud` = the requested
  `resource` if it is in `audiences`, otherwise the `/mcp` entry when no resource was sent, and a refusal with `invalid_target` for any other value. It
  adds `client_id` = the client's id. It puts no role and no e-mail in the pass.
- `AuthorizationRequestValidator` (registered through `authorizationEndpoint(e -> e.authenticationProviders(...))` on
  `OAuth2AuthorizationCodeRequestAuthenticationProvider.setAuthenticationValidator`, Spring's own API): it refuses a
  `resource` outside `audiences` and requires an exact `redirect_uri` match, also for CIMD clients.
- The metadata advertises `client_id_metadata_document_supported: true` and `code_challenge_methods_supported: [S256]`,
  and `authorization_response_iss_parameter_supported` only if the executor proves in the 7.1.2 source that `iss` is sent.
- Tests (3.7).

Refinements checked against the code on 2026-12-04 (approved; split into 3.2a pom and properties, 3.2b variable wiring, 3.2c protocol classes). **3.2a and 3.2b done 2026-12-04** (`AuthServerProperties` with `AuthServerPropertiesTest`, 5 tests green; the `AUTH_*` variables in `.env`, both profile files, Compose, `run.sh`, `run-local.bat`, `INFRASTRUCTURE.md`); **3.2c done 2026-12-04** (`AuthorizationServerConfig`, `AuthorizationServerBeans`, `RegisteredClientRepositoryConfig`, `ClientSettingsPolicy`, `ResourceAudienceTokenCustomizer`, `AuthorizationRequestValidator`, `AllowedResources`, `AuthServerSessionKeys`; 30 level 1 tests green; the running chain is proven only by 3.7); uncommitted:
- The server configuration is `@ConditionalOnProperty("marketplace.auth.issuer")` and `@ConditionalOnWebApplication`, as the REST API's pass path is off without an `issuer`; contexts without the key (level 1 tests, absence tests) start unchanged.
- `AUTH_SIGNING_KEY` is the base64 of the PKCS#8 private key (one line, no PEM header), so the repo-root `.env`, Compose and `run.sh` carry it without multi-line values; `AuthServerProperties` decodes it.
- 3.2c checked against the 7.1.2 sources on 2026-12-04: `http.oauth2AuthorizationServer(...)` exists and `getConfigurer(...).getEndpointsMatcher()` gives the matcher; open registration is `clientRegistrationEndpoint(e -> e.openRegistrationAllowed(true))` at `/oauth2/register` (OIDC registration is off unless asked for, so there is one registration path to police) and the metadata then lists `registration_endpoint` itself; `code_challenge_methods_supported` is `S256` by default; `client_id_metadata_document_supported` is not a built-in claim (added through `authorizationServerMetadataCustomizer`); the response carries no `iss`, so `authorization_response_iss_parameter_supported` is not advertised; no `resource` support exists, so the `resource` parameter is read from the stored authorization request or the token request (extra parameters) and `invalid_target` is a plain string, not a constant; the access token `aud` defaults to the client id and the customizer replaces it; the extra check on the authorization request goes through `OAuth2AuthorizationCodeRequestAuthenticationProvider.setAuthenticationValidator` composed with the public `DEFAULT_REDIRECT_URI_VALIDATOR` and `DEFAULT_SCOPE_VALIDATOR` (the provider adds grant type, PKCE and prompt checks around it); the default redirect check lets a loopback client change its port, which is kept (RFC 8252).
- The `site-client.*` keys and `AUTH_SITE_CLIENT_*` variables move to phase 4 (nothing reads them in phase 3).
- The Kubernetes scripts are not touched here (phase 5.3 owns them); the local CI starts the application through `deploy-and-run.sh`, so `run.sh` and the Compose file cover it.
- Setting `AUTH_ISSUER` in dev switches the REST API's pass path on (its record reads the same key); the JWKS is then fetched from `<internal-base-url>/oauth2/jwks`.

**3.3 CIMD (D1 = A2, own code).** Executor: opus. Depends on 3.2.
- `org.ost.auth.server.client.CimdDocumentFetcher`: Apache HttpClient 5 (Boot-managed) with a `DnsResolver` that drops loopback,
  site-local, link-local, any-local, multicast, `fc00::/7` and IPv4-mapped forms of these at connect time, which also closes DNS rebinding.
  It allows HTTPS only (`http://127.0.0.1` only when `marketplace.auth.cimd.allow-loopback=true`, set only in the test
  profile), follows no redirects, uses 3 s connect and read timeouts, accepts 64 KiB at most and treats any non-200 as an error.
- `CimdClientResolver`: it parses the document, requires `client_id` equal to the URL, requires `redirect_uris` to be present and
  `token_endpoint_auth_method` absent or `none`, builds a `RegisteredClient` with `ClientSettingsPolicy`, and caches it in Caffeine for 5 min.
- A `client_id` URL longer than 2048 characters is refused (the column width of 3.1).
- `CimdRegisteredClientRepository implements RegisteredClientRepository`, the only `RegisteredClientRepository` bean, defined in one
  configuration class `RegisteredClientRepositoryConfig`. A URL-shaped `clientId` is resolved (fresh, through the cache) and upserted into the
  JDBC table (D11), so that `findById` after a restart (the token endpoint, refresh) works from the stored row. Every other id goes to
  `JdbcRegisteredClientRepository`.
- Source to adapt: `lukas-grigis/spring-oauth2-mcp-cimd` (MIT); record its commit in the class Javadoc's `@see`, not as a ticket.

**3.3 done 2026-12-04** (package `org.ost.auth.server.cimd`: `CimdClientIdUrl`, `CimdAddressPolicy`, `CimdDnsResolver`, `CimdDocumentFetcher`, `CimdClientResolver`, `CimdRegisteredClientRepository`, `CimdProperties`; `RegisteredClientRepositoryConfig` now builds the only `RegisteredClientRepository`; 81 level 1 tests green with a loopback document server; the running authorize and token endpoints are proven only by 3.7; uncommitted). Refinements for 3.3 checked against the code on 2026-12-04 (approved):
- The Caffeine cache sits in `CimdRegisteredClientRepository`, not in the resolver: the upsert must follow a fresh fetch only, which the cache loader there guarantees (`Cache.get(url, loader)`; a loader exception is not cached). `CimdClientResolver` only parses, validates and builds.
- The token endpoint and the refresh call `findByClientId` as well, so "no dependence on the document host" is met by stale-if-error: when the fetch fails (connection, timeout, blocked address, non-200, oversized) the stored row of that id is returned, and an unknown id gives `null`. A document that is fetched but invalid never falls back (the client is refused and the stored row is left as it was). `findById` always reads the stored row.
- A refused client answers `null` from `findByClientId`, which Spring turns into `invalid_client`; the reason is logged, never returned to the caller.
- Redirect URIs get the checks of Spring's own registration validator (parseable, no fragment, a scheme, no unsafe scheme); the exact match with the request stays Spring's.
- The client id URL must be https (http only with `marketplace.auth.cimd.allow-loopback`), have a host and a path other than `/`, no user info, no fragment, no `.` or `..` segment, at most 2048 characters (the column width). Blocked addresses add `0.0.0.0/8` and `100.64.0.0/10` to the planned list.
- Dependencies: `httpclient5` (managed by Boot) and `caffeine` (as in the user starter); the document is read with Jackson 3 (`JsonMapper`).

**3.4 Renewal passes: public clients, rotation, reuse detection.** Executor: opus. Depends on 3.2.
Design (documented in the starter rule file and in the new decision record):
- `PublicClientRefreshTokenGenerator implements OAuth2TokenGenerator<OAuth2RefreshToken>` issues a refresh token for
  `authorization_code` and `refresh_token` grants when the client has the `refresh_token` grant type, whatever its auth method.
  It replaces the default generator in the `DelegatingOAuth2TokenGenerator`; Spring's default refuses method `none`.
- `PublicClientRefreshAuthenticationConverter` and `PublicClientRefreshAuthenticationProvider` authenticate a method-`none`
  client on `grant_type=refresh_token` by its `client_id` only, which must equal the authorization's client. A request
  without `client_id` is refused. The maintainers' thread (spring-authorization-server#1430, closed 2023) shows that the stock
  providers reject a public client's refresh (the client authentication provider assumes PKCE and the refresh provider does not pick the
  token up), so this is own code and not a drop-in recipe; `mcp-security` has the same feature open (#100, #85).
- `RefreshTokenReuseGuard`, an `AuthenticationProvider` that wraps Spring's `OAuth2RefreshTokenAuthenticationProvider` (registered
  through `tokenEndpoint(t -> t.authenticationProviders(...))`). Before delegating, it runs
  `INSERT INTO oauth2_refresh_token_use(token_hash, authorization_id) VALUES (...) ON CONFLICT DO NOTHING` through
  `RefreshTokenUseRepository` (JdbcClient). If the insert writes 1 row, the token is used for the first time: it delegates, and Spring rotates
  because of `reuseRefreshTokens(false)`. If it writes 0 rows, the token is being reused: it removes the whole `OAuth2Authorization` (every refresh
  token of that grant dies), logs a security warning and answers `invalid_grant`. The unique key makes two
  concurrent uses race-safe. Access passes already issued stay valid until they expire (at most 15 min); this is accepted and documented.
  There is no grace window (0 s).
- **3.4 done 2026-12-04** (`PublicClientRefreshTokenGenerator`, `PublicClientRefreshAuthenticationConverter` and `Provider`, `RefreshTokenUseRepository`, `RefreshTokenReuseGuard`, one `OAuth2TokenGenerator` bean; 83 level 1 tests green in the auth package including `RefreshRotationIntegrationTest`, 7 cases; the running token endpoint is proven only by 3.7; uncommitted). Found while testing: a `List.of` audience cannot be read back from the stored claims (Spring's JSON allowlist), so `aud` is written as `Collections.singletonList`. For the phase gate: `.claude/rules/auth-spring-boot-starter.md` and the starter README still describe only the API keys.
- Refinements checked against the 7.1.2 sources on 2026-12-04 (approved):
  - The stock `OAuth2RefreshTokenGenerator` refuses a refresh token only for a public client on the `authorization_code` grant; on the `refresh_token` grant it generates one. `PublicClientRefreshTokenGenerator` therefore only has to lift that one refusal; the authorization-code provider asks the generator whenever the client has the `refresh_token` grant type.
  - The stock `PublicClientAuthenticationProvider` always demands a `code_verifier` of the code grant, so a refresh by a method-`none` client fails with `invalid_grant`; the own converter and provider come first in the client-authentication lists and return a token only for `grant_type=refresh_token` with a `client_id` and no client secret (no `client_id` is refused with `invalid_request`).
  - After a rotation the old token is no longer found, so a reuse cannot be traced to its grant through the authorization service. `RefreshTokenReuseGuard` therefore looks the token's hash up in `oauth2_refresh_token_use` first (a hit means reuse, the stored `authorization_id` names the grant to remove), and otherwise claims the hash with the found authorization's id. The whole guard runs in one transaction (a second claim of the same hash waits for the first to commit, so two parallel uses give one success and one revoked grant); the revocation is committed before `invalid_grant` is thrown, and a failed refresh rolls its claim back so a failed attempt does not use the token up.
  - `ProviderManager` tries the next provider after an `AuthenticationException`, so the guard replaces the stock refresh provider in the token-endpoint list instead of standing beside it.
  - The token generator becomes one `OAuth2TokenGenerator` bean (JWT with the customizer, opaque access, own refresh generator); the configurer then uses it for every grant.
  - The hash is the SHA-256 hex of `ApiKeyHasher`, which already lives in this starter.
- Tests: `RefreshRotationIntegrationTest` covers these cases. A refresh returns a new refresh token and the old one fails. A reuse of the old one revokes
  the new one too. Two parallel refreshes with one token give one success and a revoked grant. A public client without `client_id` is refused.
  The refresh of another client's token is refused. The audience of the new access pass never exceeds the audience of the original grant
  (the audience escalation on refresh reported as `mcp-security` #112), and a `resource` sent on refresh must equal the original one (#32).

**3.5 Login principal = subject (temporary default page).** Executor: sonnet. Depends on 2.1, 3.2.
- `marketplace-app/.../config/auth/AuthServerLoginConfig`: an `@Order(4)` `SecurityFilterChain` matching `/login`, `/oauth2/consent` and
  `/auth-assets/**`, with `formLogin(loginPage("/login"))` (Spring's default page in this phase) and the same
  `SPRING_SECURITY_CONTEXT_AUTH_SERVER` repository as 3.2. That key is the one constant `AuthServerSessionKeys.CONTEXT_KEY` in the starter,
  which the app reads from `platform-commons` (`org.ost.platform.core`). See the "Differences" section.
- `marketplace-app/.../services/auth/SubjectAuthenticationProvider`: it delegates the password check to the user starter's
  `AuthenticationManager` bean and returns `UsernamePasswordAuthenticationToken.authenticated(subject, null, authorities)` with
  `subject = ActorIdentityService.subjectFor(issuer, actorId)`. Spring then uses the subject as the principal name and `sub`, and the
  stored principal is a plain `String` (no custom type in the JDBC JSON allowlist).

**3.5 done 2026-12-04** (`LoginAttemptLimiter` shared by `AuthService` and `SubjectAuthenticationProvider`, `SiteLoginProperties`, `AuthServerLoginConfig`; 51 unit and architecture tests green in `marketplace-app`; the login chain with the shared session and the redirect back to the authorize request is proven only by 3.7; uncommitted). Found while working: the session key constant lives in `platform-commons` (`org.ost.platform.core.AuthServerSessionKeys`), because the app sees the starters only at run time, so the earlier "transitive dependency" bullet below no longer holds and the `api` package of the starter is gone; `EmailAddress` only trims and lower-cases, it does not validate the format. For the phase gate: `.claude/rules/marketplace-app.md` still says the login limit lives in `AuthService` and does not list `LoginAttemptLimiter`, `SubjectAuthenticationProvider` or `config/auth/`. Refinements for 3.5 checked against the code on 2026-12-04 (approved):
- Spring generates its login page only when `loginPage` is not set, so the chain uses `formLogin(Customizer.withDefaults())` (page and processing URL `/login`); the saved authorization request lives in the shared session, so a successful sign-in returns to `/oauth2/authorize`.
- The existing sign-in limits failures (5 per 15 minutes per client address and e-mail) inside `AuthService`; a new `/login` without it would allow unlimited password guessing. The limiter moves into a `LoginAttemptLimiter` component used by both `AuthService` and the new provider (one shared counter, so the two entrances do not give an attacker two budgets); a throttled attempt fails with `LockedException`.
- The password check is the user starter's `AuthenticationManager` (its principal is the decimal user id); the provider maps that id to `ActorIdentityService.subjectFor(issuer, id)` and returns a token with the subject as principal and no authorities (the server chain needs an identity only, and no role is stored in the session or can reach a pass).
- `marketplace.auth.issuer` is read by a minimal `SiteLoginProperties(issuer)` in the app, which phase 4 extends; the chain and provider exist only when the key is set.
- `/oauth2/consent` is authenticated but has no page until phase 4 (3.7 posts the consent form directly).
- The app reaches the session key constant through `platform-commons` (the orchestrator holds the starters at run time only).

**3.6 Clean-up job.** Executor: sonnet. Depends on 3.1, 3.4. `org.ost.auth.server.services.AuthorizationServerCleanup`
`@Scheduled(cron = "${marketplace.auth.cleanup-cron:0 30 3 * * *}")`, following the scheduling precedent in `AdvertisementAutoConfiguration`.
It deletes DCR clients (not a URL id, not the site client) with no `oauth2_authorization` row issued in the last 30 days, expired
`oauth2_authorization` rows, and `oauth2_refresh_token_use` rows older than the refresh TTL. The SQL lives in `AuthorizationServerCleanupRepository`. Flooding of the open entrances is phase 3a. Test: `level1/auth/AuthorizationServerCleanupRepositoryTest`.

**3.6 done 2026-12-04** (`AuthorizationServerCleanupRepository`, `AuthorizationServerCleanupService`, `AuthorizationServerCleanupConfig`, column `oauth2_authorization.created_at`; `AuthorizationServerCleanupRepositoryTest`, 4 cases, green with the schema, rotation and API-key tests; the scheduler itself is proven only by 3.7; the site client is still to be protected by id in phase 4; uncommitted). Refinements for 3.6 checked against the code on 2026-12-04 (approved):
- The scheduling precedent is not `@Scheduled`: every starter registers a `SchedulingConfigurer` bean with a `CronTrigger` over the shared `CleanupProperties` (`app.cleanup`: `retention-days`, `cron-expression`, `timezone`) and a `*CleanupService.cleanup(retentionDays)`. 3.6 follows it (`AuthorizationServerCleanupService`, a configuration class with `@EnableScheduling`, active only with the server), so there is no `marketplace.auth.cleanup-cron` key.
- An abandoned consent leaves an `oauth2_authorization` row with a state and no token, which carries no timestamp, so it could never be told from a live one. The `01` change set gets `oauth2_authorization.created_at` (`TIMESTAMPTZ`, default `NOW()`, not null); Spring's INSERT and UPDATE name their columns, so the extra column is safe. An authorization expires when the latest of its token expiry times has passed, or, without any token, one day after `created_at`.
- A client registered by DCR (an id that is not a URL) is removed when its `client_id_issued_at` is older than `retention-days` and no authorization refers to it any more (expired authorizations are removed first, so a client with a live grant stays). The plan's 30 days become the shared `retention-days`. The site client is protected by id once phase 4 defines it.
- Consents whose client no longer exists are removed too (the original list missed them).
- Refresh-token use rows older than the refresh token lifetime (`AuthServerProperties.refreshTokenTtl`) are removed. The SQL uses the database clock and interval parameters, no timestamp conversion.

**3.7 Server tests.** Executor: sonnet. Depends on 3.2–3.6. `integration-tests/.../level3/auth/AuthorizationServerScenarioTest`
(full app context on a random port, Testcontainers):
- The metadata shows `registration_endpoint`, `client_id_metadata_document_supported: true` and `S256`.
- DCR without a token gives 201.
- CIMD with a document served by a loopback stub (test profile) resolves. A document whose `client_id` differs from its URL is refused, and so is a document served through a redirect. A private address (`10.0.0.1`, `169.254.169.254`) is refused before a connection.
- Authorization code + PKCE + consent issues a pass with `sub` = the stored UUID, `aud`, `client_id` and `scope`.
- **Regression guard for library issue #134 and for any Boot upgrade:** a `redirect_uri` that is not listed and a `resource` that is not allowed each give an error response, never a code.
- After a restart (a second context on the same database and the same key), the client, the refresh token and the old pass still work.
- The pass is accepted by REST (2.3) and refused for admin operations (5.2 shape).

**3.7 and 3.7b done 2026-12-04** (3.7b: `AuthorizationServerRestartTest`, a second context on the same database and signing key; the old pass is still accepted by REST, a registered client and a URL client renew their refresh tokens, the URL client with its document server gone; the scenario classes share `AbstractAuthorizationServerTest` and `TestLoginChain`; 16 cases green in total) (`level3/auth/AuthorizationServerScenarioTest`, 14 cases green over real HTTP: metadata, registration, URL clients, code flow with PKCE and consent, renewal with reuse revocation, refusals, a pass accepted by REST and refused for admin operations; the real login form is left to the phase 4 Playwright flow; uncommitted). The test found four faults the unit tests could not: the bean name `authorizationService` collided with the orchestrator service (the application would not start with an issuer set); the server chain needs a `JwtDecoder` bean (named `authorizationServerJwtDecoder`) for OIDC; Spring's default registration validator rejects any `scope`, so the registration provider takes the simple scope validator and the policy limits scopes; and `ProviderManager` tries the next provider after a refusal, so every replaced provider (authorization request, registration, refresh) removes the stock provider of its request type through `replacing(...)`. Refinements for 3.7 checked against the code on 2026-12-04 (approved):
- The harness follows the MCP end-to-end test: `RestApiTestStack` with a pre-chosen free port (`webEnvironment = DEFINED_PORT`), the issuer `http://localhost:<port>`, a development signing key and `marketplace.auth.cimd.allow-loopback=true` set through `@DynamicPropertySource`, plain `java.net.http` with a cookie jar and no automatic redirects. The REST adapter then fetches the key set of the real server over HTTP, so "the pass is accepted by REST" is proven on the real path (the stub issuer of the older signed-pass tests is not used).
- The login chain lives in `marketplace-app`, whose jar is repackaged and so cannot be a dependency of `integration-tests`. The test therefore signs the person in through a tiny test-only chain (`/test-login?subject=`, same `AuthServerSessionKeys.CONTEXT_KEY` repository, `@Order(4)`), and asserts that an anonymous `/oauth2/authorize` answers a redirect to `/login`. The real form, the shared session key and the redirect back are proven by the Playwright sign-in flow of phase 4.
- The test needs no mock for the starters beyond what the MCP test already mocks (`S3Client`, `StorageService`).
- The restart case (a second context on the same database and key) is a separate step 3.7b, after the main scenario passes.

ADR-078 changes in the commit of 3.2/3.7 (the pass now exists) through `/record-decision`. Gate as above (`/deep-review`).

---

### Phase 3a — Limits on the open entrances of the sign-in server (after phase 3, before phase 4) — done 2026-12-05

What can be flooded today: three requests need no sign-in and each costs the server something. A request to `/oauth2/authorize` or `/oauth2/token` naming a URL `client_id` makes the server fetch that address (a request thread for up to about 6 seconds, and the server probes a host the sender chose); only a document that resolved is remembered, so each new or failing address costs a fresh fetch. Every distinct valid document is stored as a client row (up to 2048 characters of id each), kept until the clean-up removes it after `app.cleanup.retention-days`. `/oauth2/register` is open by design and creates a row per call. `ApiWriteRateLimitFilter` does not apply (it limits signed-in writes), and improvement-262 concerns content created through passes, not these entrances.

**3a.1 Bounded and remembered lookups.** Executor: opus. Depends on 3.3.
- `CimdDocumentFetcher`: a `Semaphore` of 8 permits taken with `tryAcquire()` around the fetch; no permit is a `CimdFetchException` ("busy"), so the stored copy stands in as for any unreachable host.
- `CimdRegisteredClientRepository`: a second Caffeine cache, 60 seconds, of client ids whose lookup ended refused (`InvalidCimdDocumentException`, `CimdDocumentGoneException`); a repeat inside the window answers `null` without a fetch.
- Tests (level 1, loopback stub): many parallel lookups of distinct slow addresses never hold more than 8 connections; a refused id is fetched once within the window.

**3a.2 Per-source limits.** Executor: opus. Depends on 3.2.
- `OpenEntranceLimitFilter` (starter, in the server chain before authentication) counts attempts per remote address with the shared `FailureRateLimiter`: registrations (`POST` of the registration endpoint) and requests naming a URL `client_id` on the authorization and token endpoints, each with its own limit; over the limit answers 429 with `Retry-After` and never reaches the endpoint.
- `AuthLimitProperties` (`marketplace.auth.limits.*`, defaults in the record: 20 registrations per hour, 60 URL-client requests per minute); no new environment variable. The client address is the servlet remote address, which `server.forward-headers-strategy: native` makes the real one behind the proxy.
- Tests (level 3, in the scenario classes): the 21st registration from one address in an hour is 429; the 61st URL-client request in a minute is 429; another address is unaffected.

**3a.3 Complete the blocklist of the document fetch.** Executor: opus. Depends on 3.3.
- `CimdAddressPolicy` unwraps the IPv4 embedded in NAT64 (`64:ff9b::/96`), 6to4 (`2002::/16`) and IPv4-compatible (`::/96`) addresses and applies the IPv4 rules to it, and adds `192.0.0.0/24`, `198.18.0.0/15` and `240.0.0.0/4`.
- Tests: each of those forms is blocked, public addresses stay allowed.

Gate as for every phase (`/code-review`, `/sync-docs`, `/check-architecture-map`, full CI); the rule files and the starter README name the limits.

---

### Phase 3b — The Sonar token stays out of the repository (after phase 3a, before phase 4) — done 2026-12-05

**Problem:** `ensure_sonar_token` already creates a new token when the stored one is missing or no longer valid, but it writes it into `scripts/sonar/sonar-project.properties`, a tracked file, so every regeneration shows up as a change and has been committed before. A token of a local server belongs in no commit.

**Design:** the token lives in the git-ignored file `scripts/sonar/.sonar-token` (one line, the token). `ensure_sonar_token` takes that file instead of the properties file; a missing file counts as an invalid token, so it is created on the first run. `sonar-project.properties` carries no token; the scanner gets it as `-Dsonar.token`. One reader, `read_sonar_token <file>`, in the same script replaces the four copies of the `grep | cut | tr` line.

| Step | File | Change |
|---|---|---|
| 3b.1 | `scripts/utils/ensure-sonar-token.sh` | `ensure_sonar_token <compose_file> <token_file> <sonar_url>`: reads the token with the new `read_sonar_token`, writes a regenerated one with `printf '%s\n' "$new_token" > "$token_file"`; new function `read_sonar_token <token_file>` prints the token or nothing when the file is absent; header and function comments follow the change |
| 3b.2 | `scripts/sonar/sonar-project.properties` | the `sonar.token=` line and the words "and the local dev instance's auth token" in the header are removed |
| 3b.3 | `scripts/sonar/run.sh` | `TOKEN_FILE="$ROOT/scripts/sonar/.sonar-token"`; `ensure_sonar_token "$COMPOSE_FILE" "$TOKEN_FILE" "$SONAR_URL"`; `SONAR_TOKEN=$(read_sonar_token "$TOKEN_FILE")` read once after that call, passed to the scanner as `-Dsonar.token="$SONAR_TOKEN"` and reused by the report step; the header paragraph on the self-healed token names the new file |
| 3b.4 | `.claude/agents/sonar/ensure-token-and-launch.sh` | same file and `read_sonar_token` call; header Input line updated |
| 3b.5 | `docs/architecture/scripts/model/metrics.sh`, `docs/architecture/scripts/generate-architecture-model.sh` | both read the token with `read_sonar_token` from the new file (the script sources `ensure-sonar-token.sh`); no token file still means no scan and `null` metrics, as before; the option text names the token file |
| 3b.6 | `.gitignore` | `/scripts/sonar/.sonar-token` |
| 3b.7 | `scripts/sonar/README.md`, `scripts/sonar/DECISIONS.md` | the README names the token file in its flow; the decision record that describes the token check gets the new location through `/record-decision` (content change, History line); the ADR index is regenerated |
| 3b.8 | proof | `bash -n` and `shellcheck` on the five scripts; remove the token file and run `bash scripts/sonar.sh --no-gate`, which must create it and finish; run it again, which must reuse it; `git status` shows no change in `sonar-project.properties`; the final full CI |

**Result (2026-12-05):** steps 3b.1 to 3b.7 applied; the decision record about the token location changed in place with a History line and two names fixed with a Verified stamp; `bash -n` passed on the five scripts (`shellcheck` is not installed in the working container, so it did not run here; the CI `shellcheck` stage covers it). Proof: a scan with no token file created `scripts/sonar/.sonar-token` and `git status` showed no change from it; a second scan reused it and ended with EXECUTION SUCCESS. The first scan stopped with `syntax error near unexpected token 'fi'` in `run.sh` because the script was edited while it was running; the same files ran clean on the second scan.

**Not done here:** the token already in the git history is not rewritten; it belongs to a throw-away local server (admin/admin) and the new run replaces it. Nothing in a cluster or CI image reads the properties token (searched `scripts/ci`, `ci.yaml`, `scripts/k8s*`).

### Phase 3c — The cache reset of the CI removes stopped containers that hold the volumes (after phase 3b, before phase 4) — done 2026-12-05

**Problem:** `--reset-ci-cache` ended the first maximum run in under a second with `volume ci-maven-cache is still in use`: `scripts/build-and-test/run.sh` removed only the scanner container by its name, and the stopped build container of an earlier Sonar stage still mounted the volume.

**Change:** in the `--reset-cache` block of `scripts/build-and-test/run.sh`, every container in state exited, created or dead that mounts one of the two volumes is removed before the volumes are; a running container still stops the run with the existing error, so a parallel run is never touched. The header of that script and the paragraph of `scripts/ci/README.md` about `--reset-ci-cache` say so.

**Proof:** `bash -n` passed; the next maximum run (`--all --sonar --reset-ci-cache --reset-e2e-stack`) must pass its `build` stage with the stopped container `advertisement-build-only-ci-sonar` still in place.

### Phase 4 — Pages and the site's sign-in (U2) — done 2026-12-06

**4.1 Proof against Vaadin 25.3.5 (first step).** Executor: opus. Depends on 3.
This is a branch-local proof whose result is recorded in the task file before 4.2. It adds `oauth2Login` to the catch-all chain of
`SecurityConfig.java:25-40` with a hand-built `ClientRegistration` (4.3), and proves:
(a) the round trip `/oauth2/authorization/site` → `/login` → `/oauth2/authorize` → `/login/oauth2/code/site` → `/` works, with
the site client's token call going to the internal URL, with no issuer discovery at startup, and with the ID token's `iss` checked against the public issuer;
(b) inside a Vaadin view, `AuthContextService.getCurrentActorId()` returns the id, which proves the principal-to-view path;
(c) logout through the existing `LogoutDialog` (session invalidation plus a reload, `LogoutDialog.java:32-39`) ends both the site and
the sign-in server session (one `HttpSession`), with no broken UIDL 302;
(d) whether the plain chain is enough or `VaadinSecurityConfigurer.vaadin().oauth2LoginPage(...)` is needed. The project does not use the configurer today
(`SecurityConfig` is a plain chain with `vaadinInternalRequestMatcher`).
(e) logout: Vaadin's configurer builds an `OidcClientInitiatedLogoutSuccessHandler` when only a post-logout redirect URI is given
(`VaadinSecurityConfigurer.java:779-782,815-818` in 25.3.5), and that handler needs an `end_session_endpoint` in the client registration's
provider metadata. Prove that the server's OIDC logout endpoint is enabled and that the registration carries it, or that the plain
session-invalidation logout of (c) is enough.
The proof uses `@SpringBootTest` with MockMvc for (a) and a throw-away Playwright spec for (b) and (c). If (a)–(c) fail, stop and
present D3 option U1 to the owner.

**4.1 refinement (2026-12-06, checked in the code).**
- `marketplace-app` has no `@SpringBootTest`, no Testcontainers and no `spring-boot-starter-security-oauth2-client`; `integration-tests` does not depend on `marketplace-app`. A MockMvc test of (a) on the real site chain therefore has no home, so (a) to (e) are proved against the deployed application with one throw-away Playwright spec (`playwright/e2e/_proof/site-oidc-proof.spec.js`), which also covers (b) and (c).
- The sign-in server turns every self-registered client into a public one (`ClientSettingsPolicy`), so the confidential client `marketplace-site` of D3 cannot be created by registration. The proof carries the minimal `SiteClientRegistrar` of 4.3 in the starter (upsert at start) and the minimal `SiteClientRegistrationConfig` in the app; both are kept for 4.3 if the proof passes and deleted if it does not.
- Server side of (e): `AuthorizationServerConfig` enables OIDC with defaults (`.oidc(oidc -> { })`); whether its logout endpoint answers and appears in the provider metadata is part of the proof, not assumed.
- Steps: 1. add the oauth2-client dependency to `marketplace-app/pom.xml`; 2. `SiteClientRegistrar` in `auth-spring-boot-starter` (`org.ost.auth.server.services`) and `site-client.*` keys in `AuthServerProperties`; 3. `config/auth/SiteClientRegistrationConfig` (hand-built `ClientRegistration`, no discovery, `issuerUri` = public issuer, token and JWKS URIs from the internal base URL); 4. `.oauth2Login(...)` in `SecurityConfig` on the catch-all chain; 5. the Playwright proof spec (round trip, actor id in a view, logout through `LogoutDialog`); 6. run it through `bash scripts/deploy-and-run.sh --dev-tools` plus `bash scripts/playwright.sh _proof/site-oidc-proof`; 7. record (a) to (e) with their evidence in this section.
- If (a), (b) or (c) fail: stop and present D3 option U1 to the owner.

**4.1 result (2026-12-06).** (a) to (e) pass against the deployed application (`bash scripts/deploy-and-run.sh --dev-tools`, then `bash scripts/playwright.sh site-oidc-proof --ux`: 2 passed, setup plus the proof, no retry). D3 option U2 stands; U1 is not needed.
- **(a) PASS.** Spec output: `PROOF hops http://localhost:8081/oauth2/authorization/site -> /oauth2/authorize -> /login -> /login -> /oauth2/authorize -> /login/oauth2/code/site -> /` (all on the public host), then the settings button. The token and key calls go to the internal address (`SiteClientRegistrationConfig.java:40-41`, `AUTH_INTERNAL_BASE_URL=http://localhost:8080`; the public port 8081 does not exist inside the container, so a token call there could not succeed). No discovery at start: the registration is built by hand (`SiteClientRegistrationConfig.java:28-45`), the start log shows `SiteClientRegistrar : Sign-in server client marketplace-site stored with redirect http://localhost:8081/login/oauth2/code/site`. The `iss` check runs because `issuerUri` is always set to the public issuer (`SiteClientRegistrationConfig.java:38`; `OidcIdTokenValidator` skips the check only when it is null), and the server publishes that issuer (`PROOF metadata issuer=http://localhost:8081`).
- **A bug of phase 3 found and fixed on the way.** The first run ended on `/` signed out; the server answered the site's token call with 500: `IllegalArgumentException: authenticationTime cannot be null at JwtGenerator.getAuthenticationTime(JwtGenerator.java:243)`. Spring Security 7 takes the ID token's `auth_time` from a `FactorGrantedAuthority` of the signed-in person, and `SubjectAuthenticationProvider` signed people in with no authorities, so every `openid` request failed at the token endpoint. Fix: the server login now holds only the password factor, still no role (`SubjectAuthenticationProvider.java:44`, its unit test updated, 6 tests green). The scenario tests of phase 3 did not see it: they ask for `marketplace.own` only (no ID token) and sign in through `TestLoginChain` with no authorities. The site chain now logs a failed sign-in (`SecurityConfig.java:75-79`) instead of failing silently.
- **(b) PASS.** After the round trip the header shows `Signed in as: <e-mail>` (read through `AuthContextService.getCurrentUser()` → `getCurrentActorId()`), the Users tab stays hidden for the USER role, and the account overlay opened by the settings button shows the account's own name in its Name tab. The principal is `ActorOidcUser` named by the actor id (`SiteOidcUserService.java:33-40`); with that principal `/actuator/metrics` answers 403 (signed in, not ADMIN) where a visitor gets the redirect to the sign-in.
- **(c) PASS.** Sign-out through `LogoutDialog`: the settings button is gone, the login button is back, `PROOF logout problems=[]` (no console error, no failed response and no redirected `v-r=uidl` call), and opening `/oauth2/authorization/site` again lands on `/login` and asks for the password, so the server's session ended too (one `HttpSession`, invalidated by `AuthService.logout()`).
- **(d) The plain chain is enough.** `.oauth2Login(...)` on the existing catch-all chain (`SecurityConfig.java:63-67`) with `vaadinInternalRequestMatcher` unchanged; `VaadinSecurityConfigurer` is not needed. `formLogin` and `logout` stay disabled. Session-fixation protection stays on (Spring's default; the session id changes at the server login and again at the callback, the authorization request and the server's context survive both).
- **(e) Plain session invalidation is enough; the OIDC logout endpoint is there for later.** The server publishes `end_session_endpoint=http://localhost:8081/connect/logout` and the endpoint answers (400 without `id_token_hint`), and the registration carries it (`SiteClientRegistrationConfig.java:43`). The site does not need `OidcClientInitiatedLogoutSuccessHandler`, since one invalidation ends both sessions (c).
- **Kept for 4.3:** `SiteClientRegistrar` (starter, `SmartInitializingSingleton`, upsert by the fixed id `AuthServerClients.SITE_CLIENT_ID` in `platform-commons`), `SiteClientProperties`, `SiteClientRegistrationConfig`, `SiteOidcUserService`, `ActorOidcUser`, the `oauth2Login` block, the `site-client.*` keys and `AUTH_SITE_CLIENT_SECRET`. The clean-up never removes the site client (`AuthorizationServerCleanupRepository.java:29`, its test extended). The integration tests touched by this step pass: `AuthorizationServerCleanupRepositoryTest`, `AuthorizationServerScenarioTest`, `AuthorizationServerLimitsTest`, `AuthorizationServerRestartTest`, 22 tests. Still for 4.3: `SiteAuthorizationRequestResolver`, the login button, the unit and scenario tests named there.
- **Notes.** The Spring Security 7 client sends PKCE (S256) even for this confidential client; the server accepts it (PKCE is only not required). The proof spec lives at `playwright/e2e/site-oidc-proof.spec.js`, not `e2e/_proof/`, because `playwright/run.sh` copies only `e2e/*.js` and `e2e/_flows/*.js`; it runs with the full e2e suite until 4.4 replaces it. The k8s layer passes none of the `AUTH_*` variables (already so before this step), so its `prod` start lacks them.

**4.2 Login and consent pages.** Executor: sonnet. Depends on 3.5.
- `marketplace-app/pom.xml`: `spring-boot-starter-thymeleaf`.
- `templates/auth/login.html`, `templates/auth/consent.html`, `static/auth-assets/auth.css` (Lumo colours as plain values).
- `marketplace-app/.../ui/auth/AuthPagesController` (`@Controller`, outside the Vaadin `ui.views` package): GET `/login` and GET `/oauth2/consent`. The
  consent page shows the client name, the host of its `client_id` (CIMD) or `redirect_uri` (DCR), and the scope in plain words, with Allow
  and Deny, posting to Spring's authorization endpoint in Spring's consent shape. The texts come from `#{...}` through the existing `messageSource`
  bean (`I18nConfig.java:13`), and the controller does not inject `MessageSource` (rule `message_source_only_used_in_i18n_service_impl`).
- `AuthPageLocaleResolver` (a `LocaleResolver` for these pages only). Its order: the `ui_locales` value of the saved authorization request
  (from the `HttpSessionRequestCache` of the AS chain), then `lang`, then `Accept-Language`, then English.
- `LoginRateLimitFilter` before `UsernamePasswordAuthenticationFilter` on the 3.5 chain, the same shape as
  `BasicLoginRateLimitFilter.java:24-51`. It uses `FailureRateLimiter(5, 15 min)` with key `remoteAddr + "|" + new EmailAddress(email).value()`
  and clears the counter on success. A blocked attempt redirects to `/login?error=too_many` without a password check. The failure page is `/login?error`.
- New message keys in `i18n/messages_en.properties` and `messages_uk.properties` (re-use `LOGIN_ERROR` and `LOGIN_ERROR_TOO_MANY_ATTEMPTS`).
- Tests: `AuthPagesControllerTest` (MockMvc) checks that both pages render in en and uk, that the form carries CSRF, and that the 6th failure is blocked. `ArchitectureRulesTest` stays green.

**4.2 refinement (2026-12-06, checked in the code).**
- Today `/login` is Spring's generated English page ("Please sign in", `AuthServerLoginConfig` uses `formLogin(Customizer.withDefaults())`) and `/oauth2/consent` is configured in `AuthorizationServerConfig` (`consentPage`) but no page answers it. `marketplace-app` has no `templates/` or `static/` folder yet and no Thymeleaf.
- `LoginRateLimitFilter` is dropped: `SubjectAuthenticationProvider` already counts every failure in the shared `LoginAttemptLimiter` and throws `LockedException` before the password check (provider lines 32-48; `SubjectAuthenticationProviderTest` covers the sixth attempt), so a second counter would give a second budget. Instead an `AuthenticationFailureHandler` on the chain sends `LockedException` to `/login?error=too_many` and any other failure to `/login?error`.
- The consent page needs the client's display name and host, but `marketplace-app` cannot see the sign-in server's library types (the starter is a run-time dependency only). A small contract in `platform-commons` (package `auth`, `spi` subpackage per `.claude/rules/platform-commons.md`): `SignInClientPort.describe(String clientId)` returning `SignInClientDto(name, host)`; the implementation `SignInClientPortImpl` in `auth-spring-boot-starter` reads the registered client (name; host of the `client_id` URL for a URL client, otherwise of the first `redirect_uri`). The controller reaches it through `ComponentFactory<SignInClientPort>` like the other optional ports. The alternative of adding the server library to the app's compile classpath was rejected: it makes the UI module depend on a starter's library types.
- Steps: 1. contract and implementation of the port (+ `AuthAutoConfiguration` bean, rule files, ArchUnit stays green); 2. `spring-boot-starter-thymeleaf` in `marketplace-app/pom.xml`; 3. templates `auth/login.html` and `auth/consent.html`, `static/auth-assets/auth.css`; 4. `ui/auth/AuthPagesController` (GET `/login`, GET `/oauth2/consent`; the consent form posts Spring's own shape: `client_id`, `state`, one `scope` parameter per scope, buttons Allow and Deny); 5. `AuthPageLocaleResolver` (`ui_locales` of the saved request, then `lang`, then `Accept-Language`, then English); 6. `AuthServerLoginConfig`: `formLogin` with `loginPage("/login")` and the failure handler above; 7. message keys in `messages_en.properties` and `messages_uk.properties` (reuse `login.error` and `login.error.too.many.attempts`); 8. tests: `AuthPagesControllerTest` (MockMvc, both pages render in en and uk, the form carries the CSRF token), failure-handler unit test, port implementation test in `integration-tests`; 9. run `bash scripts/build-and-test.sh --unit --integration --sandbox` for the touched modules and the architecture rules.

**4.2 result (2026-12-06).** Built and verified live; `bash scripts/build-and-test.sh --unit --integration --sandbox` is green (unit: marketplace-app 284 tests incl. 14 new, integration 1477 incl. 3 new; `ArchitectureRulesTest` 28 green). `bash scripts/playwright.sh site-oidc-proof --ux`: 2 passed.
- Built: `SignInClientPort`/`SignInClientDto` (`platform-commons`, `auth`), `SignInClientService` + `SignInClientPortImpl` + `SignInClientConfig` (starter, with a `ComponentFactory<SignInClientPort>`), `SignInClientLookupService` and its factory bean in `OrchestratorAutoConfiguration`, Thymeleaf in `marketplace-app/pom.xml`, templates `auth/login`, `auth/consent`, `auth/unknown-client`, `static/auth-assets/auth.css`, `ui/auth/AuthPagesController`, `AuthPageLocaleResolver` (the app's `localeResolver` bean, other paths keep plain Accept-Language), `AuthPageFailureHandler` (extends Spring's `ExceptionMappingAuthenticationFailureHandler`: no `instanceof`), `formLogin(loginPage("/login"))` in `AuthServerLoginConfig`, `auth.*` message keys in both languages.
- Deviations: (1) `ArchitectureRulesTest` forbids `marketplace-app` to touch a `*.spi` interface, so the controller reaches the port through the orchestrator's `SignInClientLookupService` (the pattern of `ApiKeyManagementService`), and `component_factory_consumers_declare_their_own_factory` made the orchestrator declare its own factory bean. (2) The port implementation is a thin `SignInClientPortImpl` over `SignInClientService`, because `*PortImpl` is pure delegation. (3) No `I18nKey` entries: the keys are read only by Thymeleaf and no test compares the enum with the files. (4) `site-oidc-proof.spec.js` locators changed to the new labels (`Email`, `Log In`). (5) The CSRF input is written in the templates and Spring's Thymeleaf integration adds the same token to `th:action` forms, so a rendered form carries it twice with one value.
- Live evidence (deployed): `/login` shows "Sign in" with Email/Password/Log In, `?lang=uk` the Ukrainian page, `?error` and `?error=too_many` their messages, a wrong password redirects to `/login?error`, `/oauth2/consent` signed in without a known client answers 400, with `marketplace-site` answers 200. The sixth-attempt lock is covered by `SubjectAuthenticationProviderTest` and `AuthPageFailureHandlerTest`, not driven live (it would lock the administrator the Playwright setup uses).

**4.3 The site as an OIDC client.** Executor: sonnet (frame fixed by 4.1). Depends on 4.1, 4.2.
- Starter: `org.ost.auth.server.services.SiteClientRegistrar` upserts `marketplace-site` at startup (confidential,
  `client_secret_basic`, `{bcrypt}` hash of `site-client.secret` made with the `PasswordEncoder` bean, redirect `site-client.redirect-uri`, scope
  `openid`, no consent).
- App: `config/auth/SiteClientRegistrationConfig` builds an `InMemoryClientRegistrationRepository` with one hand-built `ClientRegistration`
  `site`: `issuerUri` = public issuer (always set: `OidcIdTokenValidator` skips the `iss` check when it is null, `OidcIdTokenValidator.java:78-81`),
  authorization URI = public, token and JWKS URIs derived from `marketplace.auth.internal-base-url` (read by `SiteLoginProperties`), the `end_session_endpoint` in the provider
  configuration metadata (4.1 (e)), `userNameAttributeName("sub")`. This avoids Boot's discovery on `issuer-uri`, which would call the not-yet-started app.
- `services/auth/SiteOidcUserService extends OidcUserService`: it maps (`iss`,`sub`) through `ActorIdentityService.findActorId` and returns
  `ActorOidcUser` (wraps `DefaultOidcUser` with Lombok `@Delegate`, `getName()` = actor id, authorities `ROLE_<role>` read through
  `ActorLookupService`). This keeps the 2.2 contract, and an unknown subject fails the login.
- `config/auth/SiteAuthorizationRequestResolver` (Spring's `DefaultOAuth2AuthorizationRequestResolver` plus a customizer): it copies the
  `ui_locales` and `continue` request parameters into the authorization request and the session target.
- `SecurityConfig.java:25-40`: `.oauth2Login(o -> o.loginPage("/oauth2/authorization/site").authorizationEndpoint(resolver).userInfoEndpoint(u -> u.oidcUserService(...)))`.
  Spring's session-fixation protection stays on.
- `HeaderBar` login button: `ui.getPage().setLocation("/oauth2/authorization/site?ui_locales=" + locale.toLanguageTag() + "&continue=" + currentRoute)`.
  `SignUpDialog` after registration does the same.
- Remove `LoginDialog.java`, `AuthService.login` and the `loginLimiter` of `AuthService` once 4.4 is green. `AuthService.logout` stays
  (renamed only if the review asks). `AuthService` loses its `SecurityContextHolder` set lines `:53,:55`.
- Tests: `SiteOidcUserServiceTest`, `SiteAuthorizationRequestResolverTest`, and an integration round trip in `level3/auth/SiteLoginScenarioTest`.

**4.3 refinement (2026-12-06, checked in the code).**
- Already built in 4.1 and kept: `SiteClientRegistrar` (+ `SiteClientProperties`), `SiteClientRegistrationConfig`, `SiteOidcUserService`, `ActorOidcUser` and `.oauth2Login(...)` in `SecurityConfig`. What 4.3 still builds: the request resolver, the header and sign-up wiring, and the unit tests.
- `SiteLoginScenarioTest` in `level3/auth` has no home (`marketplace-app` cannot be loaded from `integration-tests`); the round trip is proved by the Playwright spec of 4.1, which 4.4 turns into the permanent flow. The unit tests `SiteOidcUserServiceTest` and `SiteAuthorizationRequestResolverTest` go to `marketplace-app/src/test`.
- `continue` is user input that becomes a redirect target: only a local path is accepted (starts with `/`, not `//`, no scheme, no backslash, no control characters); anything else becomes `/`.
- Today the sign-up dialog only shows a success notification and closes; per the task text it now continues to the sign-in entry (same `ui_locales` and `continue`), so a new person signs in on the new page.
- `LoginDialog`, `AuthService.login`, its `loginLimiter` and `AuthServiceTest` login cases stay until 4.4 is green (as the step text says); in 4.3 only the header stops opening the dialog. Until 4.4 updates the flows, the existing Playwright flows that fill the old dialog fail: 4.3 and 4.4 are committed together.
- Steps: 1. `config/auth/SiteAuthorizationRequestResolver` (wraps `DefaultOAuth2AuthorizationRequestResolver`; copies `ui_locales` into the authorization request and the validated `continue` into the session target the success handler reads); `SecurityConfig` wires it with `authorizationEndpoint(...)` and a success handler that redirects to the stored target; 2. `HeaderBar`: the login button calls `ui.getPage().setLocation("/oauth2/authorization/site?ui_locales=<tag>&continue=<current route>")` (URL-encoded) and no longer injects `LoginDialog`; 3. `SignUpDialog`: after a successful registration the same redirect instead of only closing; 4. unit tests: `SiteOidcUserServiceTest` (known subject gives the actor id as name and `ROLE_<role>`; unknown subject and inactive account fail), `SiteAuthorizationRequestResolverTest` (locale copied, a foreign or malformed `continue` becomes `/`); 5. check that the user's saved locale is applied after the redirect (the old dialog called `localeProvider.refreshCurrentLocale()` before a reload); 6. `bash scripts/build-and-test.sh --unit --integration --sandbox`, deploy with `bash scripts/deploy-and-run.sh --dev-tools`, and re-run `bash scripts/playwright.sh site-oidc-proof --ux`.

**4.3 result (2026-12-06).** Built and verified live. `bash scripts/build-and-test.sh --unit --integration --sandbox` is green (unit: marketplace-app 308 tests incl. 24 new, other modules 45, 33, 29, 11, 307, 332 and 242 unchanged counts as reported per module; integration 1477; `ArchitectureRulesTest` 28 green). `bash scripts/playwright.sh site-oidc-proof --ux`: 3 passed (setup, the 4.1 proof, the new header proof).
- Built: `config/auth/SiteAuthorizationRequestResolver` (wraps `DefaultOAuth2AuthorizationRequestResolver`, copies a well-formed `ui_locales` into the authorization request, keeps the validated `continue` local path in the session and doubles as the success handler that redirects to it once), wired in `SecurityConfig` through `authorizationEndpoint(...)` and `successHandler(...)` (session-fixation protection, failure handler, authorized-client repository and user service unchanged); `ui/views/main/header/SiteSignInUrl` (`of(locale, path)` and `open(ui, locale)`), used by `HeaderBar` (login button, `LoginDialog` no longer injected) and `SignUpDialog` (after a successful registration); tests `SiteOidcUserServiceTest` (3), `SiteAuthorizationRequestResolverTest` (19), `SiteSignInUrlTest` (2).
- Deviations: (1) `LoginDialog` stays as a bean nobody opens until 4.4 removes it. (2) The resolver is created inside `securityFilterChain` and is not a bean, so Spring Security finds no extra `AuthenticationSuccessHandler` bean to apply elsewhere. (3) The deep-link routes `/ads/<id>` and `/providers/<id>` forward to `""`, so the return path from them is `/`; the proof spec returns to `/?probe=1`. (4) A user with no saved locale keeps the language the visitor chose before signing in (the saved locale wins only when one is stored); no code change was needed, `VaadinLocaleProvider` reads the saved locale first for every new UI.
- Evidence: `GET /oauth2/authorization/site?ui_locales=uk&continue=/ads/5` answers 302 to `/oauth2/authorize?...&ui_locales=uk`; the spec asserts the header entry carries `ui_locales` and `continue=/?probe=1`, the server page is Ukrainian after a Ukrainian visitor clicks the header button, a user whose saved locale is Ukrainian sees the Ukrainian UI after the return, and a foreign `continue=https://evil.example/` still ends in a 302 to `/oauth2/authorize`.
- Playwright: `global.setup.js` and every spec that fills the old dialog through `_flows/auth.flow.js` (`runFillLoginFormFlow`, `runSubmitLoginFlow`, also used by `_fixtures.js` `pageAs`) fail until 4.4 changes that flow; the proof was run with a temporary local edit of that file, which was reverted.

**4.4 Playwright.** Executor: sonnet. Depends on 4.3.
- `playwright/e2e/_flows/auth.flow.js`: `runFillLoginFormFlow(page, user)` clicks the header button, waits for the `/login` page and fills
  `getByLabel` e-mail and password; `runSubmitLoginFlow` submits and waits for the settings button as today (`:47-62`). The signatures are
  unchanged, so `_fixtures.js:117-132` (`pageAs`, storage state of the one `JSESSIONID`), `global.setup.js:23-36` and the seven specs need
  no change.
- `02-marketplace-authentication-flow.spec.js` gets new tests: a wrong password shows the error, the 6th attempt is blocked, the person returns to the original route, the Ukrainian
  page is shown when the UI is Ukrainian, and sign-out ends the session (the settings button is gone and a second sign-in asks for the password).
- Verify: the full `e2e --full --ux` through `bash scripts/ci.sh` (or `bash scripts/run-all-tests.sh`).

**4.4 refinement (2026-12-06, checked in the code).**
- The login helpers have more consumers than the step text lists: `global.setup.js`, `_fixtures.js` (`pageAs`), `_flows/signup.flow.js` and the specs 02, 03, 04, 05, 07, 08 reach them; `02-marketplace-authentication-flow.spec.js` also has its own `openLoginDialog`/`submitLogin` helpers for the wrong-password and the sixth-attempt tests.
- After 4.3 the sign-up dialog leaves for the sign-in page by itself, so `runSignUpFlow` (success notification, signed-out header, then log in) must accept that the browser is already on `/login` after registering: `runFillLoginFormFlow` opens the page by the header button only when the browser is not already on `/login`.
- Page of the sign-in server: labels `Email`/`Електронна пошта` and `Password`/`Пароль`, submit `Log In`/`Увійти`; error text `login.error`, blocked text `login.error.too.many.attempts` (shown on the page, not in a Vaadin notification).
- The throw-away spec `site-oidc-proof.spec.js` is folded into the permanent specs and deleted: its checks that stay (round trip to the original route, header button URL, Ukrainian `/login`, a foreign `continue` ending in `/oauth2/authorize`, sign-out with no console or UIDL error and a second sign-in asking for the password) become tests of spec 02; its OIDC-metadata assertions stay as one test in `09-rest-api-swagger.spec.js` style infrastructure checks only if they are not already covered.
- Deep links `/ads/<id>` and `/providers/<id>` forward to the root, so a sign-in from them returns to `/`: the return-to-route test uses `/?probe=1`.
- Order: (1) flows and specs, then deploy and the full `bash scripts/playwright.sh e2e --full --ux` green; (2) only then delete `LoginDialog`, `AuthService.login` with its `loginLimiter` and the `SecurityContextHolder` set lines, the unused message keys and enum entries, and the login cases of `AuthServiceTest`; (3) unit and integration tests, redeploy, the full `e2e --full --ux` again; (4) the owner runs `bash scripts/ci.sh` for the gate.

**4.4 result (2026-12-06).** Built and verified live. First full `bash scripts/playwright.sh e2e --full --ux` (before the removals): 80 passed, 0 failed, 0 skipped. `bash scripts/build-and-test.sh --unit --integration --sandbox`: green (unit: marketplace-app 302, other modules 45, 33, 29, 11, 307, 332 and 242; integration 1477; `ArchitectureRulesTest` 28). Second full e2e after the removals and a redeploy: 80 passed, 0 failed, 0 skipped. `bash scripts/playwright.sh --lint`: 0 errors.
- Built: `_flows/auth.flow.js` (`runFillLoginFormFlow` opens `/login` through the header button unless already there and fills by label; `runSubmitLoginFlow` submits and checks the return), `_flows/signup.flow.js` (waits for the redirect to `/login`), spec 02 rewritten to the sign-in page plus new tests (wrong password, sixth attempt, header round trip with return to `/?probe=1` and the actor id in the view, Ukrainian UI, saved Ukrainian locale, sign-out with no console or UIDL problem and a second sign-in asking for the password, foreign `continue`, signed-in person opening the entry again), the OIDC metadata test in spec 09, `site-oidc-proof.spec.js` deleted. Removed: `LoginDialog`, `AuthService.login` with its limiter and context lines (`AuthService` keeps only `logout`), five unused message keys and enum entries (`login.header.title`, `login.button.cancel`, `login.success`, `login.error.unavailable`, `login.welcome`), the login cases of `AuthServiceTest` (it now tests `logout`, which had no test).
- Deviations: (1) the sign-up success notification is not asserted: the dialog leaves for `/login` at once and the notification is gone with the page; the redirect to `/login` and the later sign-in of the new account prove the registration. (2) `12-actuator.spec.js`: an anonymous `/actuator/metrics` now answers a 302 to the sign-in entry (the redirect target `/login` answered 200 and the old `[401, 403]` assertion followed it); the assertion now asks for no redirect following and accepts 302, 401 or 403. (3) The signed-in person who opens the entry again is returned to `/` signed in with no `/login` hop (the proof spec had not covered this). (4) `login.email.label`, `login.password.label`, `login.button.submit`, `login.error` and `login.error.too.many.attempts` stay (read by the Thymeleaf pages); their `I18nKey` entries have no Java use but stay with the keys.

Gate as above (`/deep-review`). Done when the full Playwright run is green.

---

### Phase 6 — `/mcp` — done 2026-12-07

**6.1 `/mcp` validates passes and describes itself.** Executor: sonnet. Depends on 3.
- `marketplace-mcp/pom.xml`: `spring-boot-starter-security-oauth2-resource-server` (no project module).
- `config/McpAuthProperties` (record over the shared `marketplace.auth.*` keys, see the settings table).
- `McpSecurityConfig.java:19-30`: the security matcher becomes `/mcp` plus `/.well-known/oauth-protected-resource/mcp`. JWT validation uses issuer, audience
  ∋ `resource-uri`, and a lazy JWKS decoder. The `protectedResourceMetadata` customizer sets `resource` = `resource-uri`, `authorization_servers` =
  [issuer], `scopes_supported` = [`marketplace.own`] and `bearer_methods_supported` = [`header`]. A `BearerTokenResolver` returns null for a value
  without a dot (an API key keeps reaching REST through forwarding). Anonymous requests stay allowed (6.2 decides when to challenge).
  `McpOriginFilter` stays first. `RestApiClient.java:65` forwarding is unchanged.
- Tests in the module plus `level3/mcp`: the metadata document has these fields; an invalid or expired pass gets 401 with `resource_metadata`; a pass for a
  foreign audience gets 401; `ArchitectureTest` and `ToolNamesTest` pass.

**6.1 refinement (2026-12-06, checked in the code).**
- Spring Security 7.1.2 has the protected-resource metadata in the resource-server DSL (`OAuth2ResourceServerConfigurer.protectedResourceMetadata(...)`, `OAuth2ProtectedResourceMetadataFilter`), so the metadata document is not hand-written.
- `marketplace-mcp` may not depend on any project module (`ArchitectureTest`), so it cannot reuse the REST adapter's `PassDecoderFactory` (package-private in `marketplace-rest-api`). The MCP module gets its own `McpPassDecoderFactory` with the same rules as the REST decoder: RS256 key from the key address (first fetched on the first pass, cached, fetched at a limited rate with a bounded retriever), validators for timestamps (expiry required), issuer, audience containing the resource address, a non-empty subject, and the refusal of a key-bound pass. The two copies are guarded by the same kind of test cases; the duplication is the price of the module's no-dependency rule and is stated in `.claude/rules/marketplace-mcp.md`.
- `McpAuthProperties` mirrors `RestApiAuthProperties`: `issuer` (the pass path is off when unset), `internal-base-url` (default the issuer), `resource-uri` = `<issuer without trailing slash>/mcp`; the key address is `<internal-base-url>/oauth2/jwks`.
- API keys keep working: the bearer resolver returns null for a value with no dot (an API key is base64url without dots), so the key reaches REST through the unchanged forwarding.
- Tests for `level3/mcp` need a pass issuer: `PassIssuerStub` is package-private in `level2/restapi`, so it moves to `support/` and becomes public for both users.
- Steps: 1. `marketplace-mcp/pom.xml`: `spring-boot-starter-security-oauth2-resource-server`; 2. `McpAuthProperties`, `McpPassDecoderFactory`; 3. `McpSecurityConfig`: matcher `/mcp` plus `/.well-known/oauth-protected-resource/mcp`, `oauth2ResourceServer` with the decoder, the bearer resolver and `protectedResourceMetadata` (`resource` = resource URI, `authorization_servers` = [issuer], `scopes_supported` = [`marketplace.own`], `bearer_methods_supported` = [`header`]); anonymous requests stay allowed; `McpOriginFilter` stays first; 4. unit tests in the module (properties, decoder rules, resolver, metadata fields); 5. `level3/mcp` tests: the metadata document, an invalid or expired pass gets 401 with `resource_metadata`, a pass for a foreign audience gets 401, an API key still works, anonymous reads still work; 6. `ArchitectureTest`, `ToolNamesTest` and the existing MCP end-to-end tests stay green; 7. rule file `.claude/rules/marketplace-mcp.md` and the module README name the new classes.

**6.1 result (2026-12-06).** Built in `marketplace-mcp`: `McpAuthProperties` (`issuer`, `internal-base-url`; derived `resourceUri()`, `resourceMetadataUri()`, `jwkSetUri()`), `McpPassDecoderFactory` (the REST decoder's rules, a copy), `McpBearerTokenResolver` (null for a value without a dot) and the changed `McpSecurityConfig` (matcher `/mcp` plus `/.well-known/oauth-protected-resource/mcp`; with an issuer set `oauth2ResourceServer` with the decoder, the resolver, a `BearerTokenAuthenticationEntryPoint` whose `setResourceMetadataParameterResolver` gives `resource_metadata="<issuer>/.well-known/oauth-protected-resource/mcp"`, and the metadata customizer). The pom adds `spring-boot-starter-security-oauth2-resource-server` and `nimbus-jose-jwt` (used directly, as in the REST module). `PassIssuerStub` moved to `integration-tests` `support/` as a public class (new constant `MCP_AUDIENCE`); `AbstractMcpEndToEndTest` helpers went from private to package-private so `McpPassAuthenticationTest` can extend it.
- Deviation: Spring's metadata builder already lists `header` as a bearer method, so the first run of `McpPassAuthenticationTest` failed with `["header","header"]`; the customizer now clears the list before adding `header`, and the unit test asserts the list lengths.
- Other chains: the sign-in server chain (highest precedence) matches only its own endpoints, the REST chains match `POST /api/api-keys` and `/api/**`, the login chain matches `/login`, `/oauth2/consent` and assets, and the application catch-all has no order; none matches `/.well-known/oauth-protected-resource/mcp` before the `@Order(3)` chain (proved end to end by the metadata test).
- Evidence: `bash scripts/build-and-test.sh --unit --integration --sandbox` green. Unit: `marketplace-mcp` 267, `marketplace-rest-api` 332, `marketplace-orchestrator` 307, `marketplace-app` 302; integration 1494 tests, 0 failures, including `McpPassAuthenticationTest` 17 (7 own plus the 10 inherited end-to-end tests with the issuer set), `McpEndToEndTest` 10, `McpStatelessEndToEndTest` 10, `RestJwtAuthenticationTest` 11, `DelegatedPassRightsTest` 24. New unit classes: `McpAuthPropertiesTest` 5, `McpPassDecoderFactoryTest` 9, `McpBearerTokenResolverTest` 4, `McpPassSecurityConfigTest` 7; `ArchitectureTest` and `ToolNamesTest` green.
- Docs: `.claude/rules/marketplace-mcp.md` and the module README name the new classes and the copied decoder rules; the `integration-tests` README row of `PassIssuerStub` and the new test row are updated. Left for later: the `PassIssuerStub` lines in `.claude/rules/integration-tests.md` (still say `level2.restapi`, package-private); ADR-092 and the marketplace-mcp decisions change in 6.3.

**6.2 Sign-in at the first write.** Executor: opus. Depends on 6.1.
`config/McpLazySignInFilter` in the `/mcp` chain, after the bearer filter. When `tools/call` names a tool outside the public read set and
there is no authentication, it answers 401 with `WWW-Authenticate: Bearer resource_metadata="...", scope="marketplace.own"`. It reads `Mcp-Method`/`Mcp-Name`
when present (they must match the body) and otherwise reads the JSON-RPC body once through a caching wrapper. A request with an API key is not challenged. There is one source
for the public set, and a `level3/mcp` test checks it against the live OpenAPI security requirements (public GET operations only).
Tests for each case. Locally, Claude Code shows the sign-in at the first write.

**6.2 refinement (2026-12-06, checked on the live OpenAPI and in the code).**
- The live OpenAPI lists 16 operations without a security requirement: 13 `GET` (`getAdvertisement`, `getAdvertisementContact`, `getHealth`, `getProviderProfile`, `getProviderProfileContact`, `getProviderProfileFeedbackAggregate`, `getSitemap`, `getTaxon`, `listAdvertisementMedia`, `listAdvertisements`, `listProviderProfileFeedback`, `listProviderProfiles`, `listTaxons`) and 3 `POST` (`registerUser`, `revealAdvertisementContact`, `revealProviderProfileContact`). The public read set of the step text is the 13 `GET` ones; the three public `POST` operations are writes and are challenged like any other write.
- One source for the set: a marker annotation `@PublicRead` on the tool methods themselves, collected once at start from the beans that carry `@McpTool`, so a tool and its publicity can never drift apart. `readOnlyHint` cannot serve: authenticated reads such as `getMe` carry it too.
- Security of the body reading (the filter decides on a request nobody has authenticated): it reads at most 64 KiB; a larger anonymous body is challenged. It parses with Jackson and `STRICT_DUPLICATE_DETECTION`, the library the MCP SDK uses, so a body with two `name` keys cannot show one tool to the filter and run another. Anything it cannot read as `method` = `tools/call` with a string `params.name` is not trusted as public: a `tools/call` it cannot classify is challenged, other methods (`initialize`, `tools/list`, `ping`, notifications) and `GET`/`DELETE` on `/mcp` stay as today. A request that carries any `Authorization` header (API key, Basic, a valid pass) is never challenged and its body is never read here; an invalid pass is already answered 401 by the bearer filter of 6.1.
- `Mcp-Method` and `Mcp-Name`, when present, must equal the body values; a mismatch is a 400 with a JSON-RPC error; they never widen what the body allows.
- Challenge: 401 with `WWW-Authenticate: Bearer resource_metadata="<issuer>/.well-known/oauth-protected-resource/mcp", scope="marketplace.own"` (built with the entry point of 6.1).
- Steps: 1. `@PublicRead` and its 13 uses; 2. `McpPublicReads` (the collected name set); 3. `McpLazySignInFilter` after the bearer filter in `McpSecurityConfig` (only when an issuer is set, as in 6.1); 4. unit tests (every case above, with a table of bodies: public read, write, duplicate keys, oversized, malformed, other JSON-RPC methods, with and without an `Authorization` header, header/body mismatch); 5. `level3/mcp`: the public set equals the operations without security and with method `GET` in the live OpenAPI, anonymous read works, anonymous write gets 401 with the challenge, an API key write and a valid pass write reach REST, an oversized anonymous body is challenged; 6. the existing MCP end-to-end tests stay green; 7. rule file and README of `marketplace-mcp`; 8. live check after `bash scripts/deploy-and-run.sh --dev-tools`: anonymous `tools/call` of a public tool answers 200 and of a write tool answers 401 with the challenge header.

**6.2 result (2026-12-06).** Built in `marketplace-mcp`: `tools/PublicRead` (runtime marker) on the 13 public GET tools; `config/McpPublicReads` (collects, after the singletons are created, the names of bean methods with both `@McpTool` and `@PublicRead`, through `AopUtils.getTargetClass`; fails fast before that); `config/McpChallengeEntryPoint` (the one 401 writer of `/mcp`: Spring's `BearerTokenAuthenticationEntryPoint` with `resource_metadata`, then `, scope="marketplace.own"` appended; used by the bearer filter and the new filter); `config/McpLazySignInFilter` (added after `BearerTokenAuthenticationFilter` only when an issuer is set; examines only `POST /mcp` without an `Authorization` header; challenges a `Content-Length` over 64 KiB unread or a body over 64 KiB after reading 64 KiB + 1 bytes; parses with Jackson 3 `STRICT_DUPLICATE_DETECTION`, the library and default parser the MCP SDK uses; replays the bytes through a request wrapper).
- Decisions: a body that fails the strict parse but parses without it (duplicate keys) is challenged; a body neither parse reads is passed on (the SDK's mapper, `McpServerJsonMapperAutoConfiguration`, enables no lenient read feature, so it cannot read it either and no tool runs); a message whose `method` is present but not a string is challenged; a root array is challenged when any element is a non-public `tools/call`; `Mcp-Method` is compared with the body's `method` (an array has none, so the header on a batch is a 400), `Mcp-Name` only for `tools/call`; the mismatch answer is 400 with `{"jsonrpc":"2.0","id":null,"error":{"code":-32600,...}}`.
- Deviations: the step text said a duplicate-key body is passed on; the binding refinement and the test table say a duplicate `name` body is challenged, so every duplicate-key body is challenged. The bad-pass challenge of 6.1 now also carries `scope="marketplace.own"` (one header builder). `AbstractMcpEndToEndTest`'s `getMe_withoutKey` test became `getMe_withoutKey_isRefusedWith401` with a hook `asksAnonymousCallersToSignIn()` (true in `McpPassAuthenticationTest` and `McpLazySignInTest`), since with an issuer an anonymous `getMe` is now a 401 challenge instead of a tool error.
- Tests: unit `McpLazySignInChainTest` 34 (the real chain with MockMvc: the body table, the challenge header, replay, 64 KiB limit, GET/DELETE, Basic, API key, valid and invalid pass, header mismatch and match), `McpLazySignInFilterTest` 5 (unknown length over the limit reads limit + 1 bytes, an `Authorization` request's body is never read, replay through stream and reader), `McpPublicReadsTest` 3 (the 13 names from the real tool beans, a class proxy, fail before collection), `PublicReadPlacementTest` 1. `level3/mcp/McpLazySignInTest` 18 (8 own plus the 10 inherited): the public set equals the GET operations of the live `/v3/api-docs` without a security requirement (computed, not listed), anonymous read, anonymous `createAdvertisement` and `registerUser` get the exact challenge, a write with an API key and with a valid pass get REST status 201, an oversized body is challenged, `tools/list` anonymous.
- Evidence: `bash scripts/build-and-test.sh --unit --integration --sandbox` green. Unit: `marketplace-mcp` 310, `marketplace-rest-api` 332, `marketplace-orchestrator` 307, `marketplace-app` 303; integration 1512, 0 failures, including `McpLazySignInTest` 18, `McpPassAuthenticationTest` 17, `McpEndToEndTest` 10, `McpStatelessEndToEndTest` 10; `ArchitectureTest` and `ToolNamesTest` green.
- Live check after `bash scripts/deploy-and-run.sh --dev-tools`, curl on `http://localhost:8081/mcp`: `initialize` `HTTP/1.1 200` with `Mcp-Session-Id`; `notifications/initialized` 202; anonymous `tools/list` `HTTP/1.1 200`; anonymous `tools/call listTaxons` `HTTP/1.1 200`, `"isError":false`; anonymous `tools/call createAdvertisement` `HTTP/1.1 401` with `WWW-Authenticate: Bearer resource_metadata="http://localhost:8081/.well-known/oauth-protected-resource/mcp", scope="marketplace.own"`. Not checked: Claude Code showing the sign-in in a real client.
- Docs: `.claude/rules/marketplace-mcp.md` (the new classes, the one source of the public set, the filter's reading limits), `.claude/rules/integration-tests.md` (`PassIssuerStub` now public in `support/`, its users), the READMEs of `marketplace-mcp` and `integration-tests`. ADR-092 still says `/mcp` is `permitAll` with the forwarded key checked by REST; it changes in 6.3.

**6.2b — the challenge follows REST (owner, 2026-12-07; found by the CI `api_flows` stage).**
- The MCP collection failed at `account.nokey` (an anonymous `getMe` is now a transport 401 with an empty body), and 11 of its 20 anonymous `tools/call` steps would fail: `registerUser` (6) and the two contact reveals (3) are open to anonymous callers in REST but were challenged, `getMe` and `getProviderProfileContactViews` (2) are secured. Decision: `/mcp` asks for a sign-in only where REST would refuse anyway. This replaces the "13 public GET" set of 6.2: the set is every operation the live OpenAPI lists without a security requirement (16, with `registerUser`, `revealAdvertisementContact`, `revealProviderProfileContact`).
- Known limit, not part of this step: `/mcp` forwards no client address to REST, so the per-address limits on registration and contact reveal are shared by all assistants.
- Steps: 1. rename `PublicRead` to `PublicOperation` (and the collector and names that follow it) and mark the three more tools; 2. tests: the set equals the operations without security of the live OpenAPI, whatever the method; anonymous `registerUser` and reveal pass, an anonymous secured write is challenged; 3. the MCP collection and its client: the two anonymous steps on secured operations assert a refusal in either shape (a 401 with `WWW-Authenticate`, or, on a server without an issuer, a tool error starting `HTTP 401`), and the client reads a 401 with an empty body; 4. the MCP flow runner page keeps working (Playwright `11-api-flow-runner`); 5. ADR-092 (History), the rule file, the README; 6. verify: MCP unit and integration tests, both collections for every role against the deployed app, the Playwright spec, then the full CI.

**6.2b result (2026-12-07).** `tools/PublicRead` renamed to `tools/PublicOperation` and `config/McpPublicReads` to `config/McpPublicOperations` (`isPublic`); 16 tools carry the annotation (the 13 GET ones, `registerUser`, `revealAdvertisementContact`, `revealProviderProfileContact`). The MCP collection steps `account.nokey` and `contacts.viewsanon` accept a refusal in either shape; `mcp-client.js` returns a 401 with an empty body on `tools/call` as an error result naming the `WWW-Authenticate` header (the MCP page's Tools tab showed a thrown error otherwise). ADR-092, the rule file and the READMEs updated.

**6.3 REST accepts the two audiences.** Already in 2.3 (`audiences`). Here it only adds `RestJwtAuthenticationTest` cases: `aud=/mcp` is accepted,
`aud=/api` is accepted, and any other audience is refused. ADR-092 and `.claude/rules/marketplace-mcp.md:19-20,44-45,52-53` change in this
commit (`/record-decision` for the ADR).

Gate as above.

---

**6.3 refinement (2026-12-06, checked in the code).**
- The audience cases of the step text already exist in `RestJwtAuthenticationTest`: the default pass of the stub carries the `/api` audience and is accepted (`passWithTheOwnContentScope_readsAndWritesOwnContent`), `passForTheMcpAudience_isAccepted` covers `/mcp`, and `passWithAWrongClaim_isRefused` refuses a foreign host, `marketplace-site` and a missing `aud`. Two refusals that pin "exactly two audiences" are missing: the bare issuer and another path of the issuer (`<issuer>/admin`); they are added to the fault list, with one explicit `passForTheApiAudience_isAccepted` for symmetry.
- ADR-092 is changed in place (one record per decision; steps 6.1 and 6.2 are progress on it): its Decision still says the `/mcp` chain is `permitAll` because the forwarded key is checked by REST. It becomes: the chain validates signed passes with its own decoder (a deliberate copy of the REST rules, because the module may depend on no project module), serves the protected-resource metadata, answers 401 with `resource_metadata` for a bad pass, lets anonymous requests and API keys through, and challenges the first anonymous write (a `tools/call` outside the `@PublicRead` set) with 401 and `scope`, reading at most 64 KiB and refusing duplicate keys; the REST API accepts exactly the audiences `<issuer>/api` and `<issuer>/mcp`. `Changed` 2026-12-06 and a `History` line; the ADR index is regenerated.
- Wording that still says the module forwards "the caller's own API key": the header line of `.claude/rules/marketplace-mcp.md`, the module line of `CLAUDE.md` and a sentence of the root `README.md` (an API key or a signed pass now); the map is regenerated once after the `CLAUDE.md` edit.

### Phase 6a — The consent page names where the code really goes (security review of 2026-12-07) — done 2026-12-07

**Finding (High, confirmed by an independent check, not yet reproduced live):** `SignInClientService` shows for a registered client the host of the first redirect address of a set, not of the address of the pending authorization. Open registration accepts several addresses on different hosts, so a client named like a trusted assistant can show that assistant's host and receive the code elsewhere (`auth-spring-boot-starter/.../server/services/SignInClientService.java`, in `df0414c2`).

**Fix:**
- `SignInClientPort.describe(clientId, state, principalName)`: the starter looks the pending authorization up by the consent `state` (`OAuth2AuthorizationService.findByToken`, token type `state`), requires it to belong to this client and to the signed-in person, and takes its `redirect_uri` (the sole registered one when the request sent none); anything else is empty and the controller answers its 400 page.
- The result names the client, the redirect target (the host, or the scheme for an address with no host) and, for a URL client, the host of its id; the consent page says where access is sent and shows both hosts for a URL client.
- Tests first show the attack (a client with two hosts, the code going to the second) and then pass; unknown, foreign-client and foreign-person `state` are refused; no-host redirect address.
- Documents that describe the port follow.

**6a result (2026-12-07).**
- Reproduced first: on the unfixed code `SignInClientPortImplTest` failed with `expected: "assistant.example.org" but was: "evil.example.net"` (a two-host client, a pending authorization for the address the set does not list first).
- Fixed as planned. One addition: for a redirect address that is not http or https, the target is the scheme even when the address names a host, because `otherapp://assistant.example.org/` would otherwise show a trusted host for a code that goes to an app. A web address whose host cannot be read is refused.
- The consent page shows the target in a highlighted box, says the name is the application's own choice, and for a URL client also shows the host of its id.
- Verified: unit 1376 and integration 1519 tests green; `deploy-and-run.sh --dev-tools`; Playwright `02-marketplace-authentication-flow` 14 passed; on the deployed app a two-host client showed each requested host and a changed `state` got 400.
- Not verified: how the new block looks in a browser (no screenshot of the consent page).

### Phase 7 — End to end

**7.1** Executor: sonnet. Depends on 3–6. `level3/auth/WebChatScenarioTest`: DCR or CIMD client → `/mcp` read without a pass →
401 at the first write → code+PKCE+consent → create a provider profile and an advertisement through `/mcp` → one validation error
and a recovery → refresh → restart of the context → the session continues. Also a check that a scopeless pass cannot write. Verify with `bash scripts/ci.sh`.
**7.1 detailed plan (2026-12-07, approved by the owner; replaces the executor and the file list of the step text above).** Executor: main thread (the context wiring needs judgment).

*Covered already, not repeated:* DCR and URL clients, PKCE, consent data, refresh rotation and reuse (`AuthorizationServerScenarioTest`); passes and clients across a restart, over REST (`AuthorizationServerRestartTest`); the anonymous read, the challenge and the metadata of `/mcp` with a stub issuer (`McpLazySignInTest`, `McpPassAuthenticationTest`); the write rule for a pass without the scope, as a unit test (`DelegatedWriteAuthorizationManagerTest`). No test found that gives `/mcp` a pass of the real sign-in server.

*Step A, shared MCP client (pure move).* New `integration-tests/src/main/java/org/ost/integrationtests/support/McpTestClient.java`, built from the base address: `initialize()` (handshake, keeps the session id), `post(body, authorization)`, `request(method, params)`, `callTool(name, arguments, authorization)`, the SSE `data:` extraction. `level3/mcp/AbstractMcpEndToEndTest` and its three subclasses use it; no assertion changes.

*Step B, `level3/auth/WebChatScenarioTest extends AbstractAuthorizationServerTest`.* One context holding the sign-in server, REST and `/mcp`: `@ImportAutoConfiguration` of `McpAutoConfiguration` and the MCP auto-configurations the MCP base class lists, `spring.ai.mcp.server.*` as in `application.yml` (`STREAMABLE`), `marketplace.mcp.rest-base-url` = `BASE`. Not verified: that the annotations of the parent and the subclass merge; if the context does not start, the finding is reported before the layout changes. Ordered methods with a context restart between them, as in `AuthorizationServerRestartTest`:
1. Before the restart:
   - anonymous `initialize` and `listTaxons` succeed;
   - anonymous `createProviderProfile` gets 401; its `resource_metadata` is read, then `authorization_servers`, then the server metadata, whose registration, authorization and token addresses are the ones used;
   - DCR, sign-in, consent, code with PKCE and `resource` = `BASE/mcp`;
   - with that pass: `createProviderProfile` (201), `createAdvertisement` with a blank title (tool error `HTTP 400` naming the field), then corrected (201); both rows belong to the test person;
   - refresh; the new pass runs `getMe` through `/mcp`.
2. After the restart: new `initialize`, refresh with the stored token, one write through `/mcp` succeeds.
3. A pass without `marketplace.own` cannot write: `createAdvertisement` through `/mcp` is a tool error `HTTP 403`, a read with it works. Open question for the implementation: whether the real server issues such a pass (a second authorization request with no `scope` after a stored consent). If it does, that is itself reported to the owner; if it does not, the test signs a scopeless pass with the context's signing key.

Not in this test: the application's login page (`TestLoginChain` stands in; Playwright `02` covers the page), URL clients.

*Verify:* the new and the moved classes, then `bash scripts/ci.sh`.

**7.1 result (2026-12-07).**
- Built as planned: `McpTestClient` in `support/` (the MCP base class and its subclasses use it) and `level3/auth/WebChatScenarioTest` (3 tests). The annotations of the parent and the subclass merged; the context started as laid out.
- Answer to the open question: the real server does issue a pass with no scope, to a client that already holds the person's consent and asks again without `scope`. Such a pass reads (`getMe`) and cannot write (403). Not decided whether to keep it (owner's call).
- Verified: the MCP classes and the new one, 57 of 57; CI run `ci-20261207T123159Z-3627-209555708`, every stage passed (unit 1376, integration 1522).
- `ci.sh` itself ended with code 1 after the stages: `report.html` was not copied back because `scripts/sonar/report/` does not exist on the host. The machine clock jumped backwards during the run.
- Fixed 2026-12-07: `sync_artifacts` of `scripts/ci/run.sh` creates `scripts/sonar/report/` before copying; `bash scripts/ci.sh --sync-artifacts` then ended with code 0 and the report reached the host.
- For 8.1: `McpTestClient` and `WebChatScenarioTest` are not yet named in `.claude/rules/integration-tests.md` and `integration-tests/README.md`.

**7.1a (added by the owner 2026-12-07, after 7.1 and before 7.2; wording below approved; the owner added the REST descriptions to the step).** Executor: main thread (each tool is classified against the rules of `AuthorizationService` and the REST chain before its text changes).

The texts of `marketplace-mcp` describe the API key as the only way in. A sign-in pass also works, but holds no role, cannot delete an account and is refused on `/api/api-keys` (phase 5).

| Tool group | Text now | New text |
|---|---|---|
| Public | "no API key (is) needed" | "no sign-in is needed" |
| Any signed-in caller, own content | "with their API key", "Needs the caller's API key" | "the caller must be signed in or send an API key" |
| Author, or administrator/moderator | "Only its author, an administrator or a moderator ... with their API key" | the same rights, then "the author may be signed in; acting on another's content by role needs an API key" |
| Administrator/moderator only | "with their API key" | "with their API key; a sign-in pass holds no role" |
| API-key tools, `deleteUser` | "Needs the caller's API key" | "Needs an API key; a sign-in pass is refused" (`issueApiKey` keeps its Basic authentication text) |
| `registerUser` | "Afterwards issue a bearer API key with issueApiKey..." | "Afterwards the person signs in when the first write asks for it; for scripts, issueApiKey with Basic authentication" |
| `ToolResults` 401 | "the API key is missing or invalid. Connect with the header ..." | "HTTP 401: sign in, or connect with the header Authorization: Bearer <your API key>." |
| `ToolResults` 403 | "this API key is not allowed to do that." | "HTTP 403: this caller is not allowed to do that. A sign-in pass holds no administrator or moderator rights, cannot delete an account and cannot manage API keys." |

- Sentences used by several tools become constants of `tools/ToolDescriptions`.
- `ToolResultsTest` follows the two messages; the Javadoc of `McpSecurityConfig` is checked.
- Verify: unit tests of `marketplace-mcp`, the MCP end-to-end classes, then `bash scripts/ci.sh` (the API collection flows read these texts' behaviour).
- REST OpenAPI descriptions in `marketplace-rest-api/.../api/`: the phrases that name the API key as the only way in are removed or name both; what a pass cannot do stays in one place, the scheme description of `OpenApiConfig`.
- Code done 2026-12-07 (shared sentences in `ToolDescriptions`, permissions checked against the orchestrator services); full CI: see below.
- CI run `ci-20261207T124533Z-41954-1292811935`: unit 1376, integration 1522, e2e 80 passed, API flows 155 passed and 1 skipped, lint, shellcheck, manifests and docs passed. `sonar` failed: the server ended its processing task as FAILED (`CE Task finished abnormally`), so no quality gate result. The reason was not read from the server (stopped at the end of the run); the machine clock jumped backwards several times during the run, a known cause of this, not confirmed here.
- Repeated 2026-12-07 (`ci-20261207T145210Z-90049-2487026458`: unit, integration, sonar): passed, quality gate PASSED. With the earlier run's e2e and API flows on the same code, **7.1a is done**.

**7.1b (2026-12-07, reproduction approved by the owner; the fix is not yet planned or approved). A sign-in request without `scope`.** Before any change, `WebChatScenarioTest` gets a case that shows what the server does on the *first* sign-in of a client that sends no `scope`: the consent answer posted with no scope, as the consent page would post it with an empty list. Proposed direction for the fix: a request without `scope` gets `marketplace.own`.

**7.1b reproduced (2026-12-07).** `WebChatScenarioTest.firstSignInWithoutAScopeStillEndsWithACode` fails: the server sends the person to the consent page with `scope=`, and Allow answers `error=access_denied`. A client that sends no `scope` cannot sign in at all. The test stays red in the index until the fix.

**7.1b fix plan (awaiting approval).** Executor: main thread.
- New `auth-spring-boot-starter/.../server/authorization/DefaultScopeAuthorizationProvider`: wraps the authorization-code request provider, as `RefreshTokenReuseGuard` wraps the refresh provider. A request with no scope from a client that may have `marketplace.own` is restated with that scope; every other request passes through unchanged (the site client keeps asking for `openid` itself).
- `AuthorizationServerConfig` puts the wrapper into the `replacing(...)` of the authorization endpoint.
- Tests: the red test turns green and then finishes the flow (token carries `marketplace.own`, a write through `/mcp` succeeds); the test of a repeated request without `scope` now expects the scope; the refusal to write with a pass without the scope stays covered by a pass the test signs with the context's key, without `marketplace.own`; a unit test of the wrapper (empty scope, given scope, client without the own scope).
- `.claude/rules/auth-spring-boot-starter.md` names the class and the rule.
- Verify: the class and unit tests, then full `bash scripts/ci.sh`.

**7.1b, first attempt failed (2026-12-07).** With `DefaultScopeAuthorizationProvider` wired, 35 tests ran and 2 failed: the consent page still got `scope=`, and `AuthorizationServerScenarioTest.resourceOutsideTheAudiencesNeverGetsACode` broke (a resource outside the audiences is no longer refused). Read from the bytecode of `spring-security-config` 7.1.2: `OAuth2AuthorizationEndpointConfigurer` takes the request validators from a provider only if it is `instanceof OAuth2AuthorizationCodeRequestAuthenticationProvider`, and gives them to a validating filter that runs ahead of the endpoint; a wrapper is not recognised, so our `resource` check drops out of that filter. Not explained yet: why the wrapper did not add the scope. The wiring in the index is broken and must not be committed.

**7.1b second plan (awaiting approval).** Executor: main thread.
- Remove the wrapper and its unit test; `AuthorizationServerConfig` returns to the provider of the library's own class.
- Add the default where the request is read: a converter around `OAuth2AuthorizationCodeRequestAuthenticationConverter`, wired with `authorizationRequestConverters`, same rule (no scope and the client may have `marketplace.own`).
- Before relying on it, read in the bytecode which converter the validating filter and the endpoint filter use.
- Same tests as before; `resourceOutsideTheAudiencesNeverGetsACode` must pass again; then full CI and `/security-review` of the change.

**7.1b second attempt (2026-12-07, approved).** `DefaultScopeAuthorizationRequestConverter` gives the scope where the request is read; the wrapper and its test are removed. Both filters use that converter (read from the bytecode), which also explains the first failure: the pre-login filter ran the stock validators and marked the request validated, and the consent redirect takes its scopes from the request as read. Targeted sign-in tests: 45 of 45. Full CI `ci-20261207T154011Z-124608-143189635` passed (unit 1376, integration 1528, e2e 79 passed and **1 flaky**, API flows 155 passed and 1 skipped, quality gate PASSED, 0 issues). **7.1b is not closed:** the flaky test failed in the sign-in step (`e2e/_flows/auth.flow.js:56`): the form was submitted, the page left `/login`, and the site showed "Not signed in"; the retry passed. Cause unknown, the application log of that run is gone with its stack. The machine clock jumped backwards during the run.

**Reproduction of the flaky sign-in (2026-12-07, isolated CI stack).** `02-marketplace-authentication-flow --repeat-each 5`: 66 of 66 passed. `05-marketplace-advertisement-flow --repeat-each 2`: the test that had failed passed both times; 19 passed, 4 skipped, 2 other tests flaky (`:405` timeout of `setInputFiles`, `:567` timeout of a click; not investigated; the run took 88 minutes while Playwright reported 7.1, so the machine's clock or the host stalled). No "Site sign-in failed" line in that application log. **Not reproduced, cause unknown. The owner accepted 7.1b with this failure unexplained (2026-12-07).** A failed site sign-in is logged as WARN by `SecurityConfig.siteSignInFailed`, but the CI removes the e2e stack with that log.

**7.1c (approved by the owner 2026-12-07): the CI keeps the application log of the e2e stage.** Executor: Haiku agent. In `scripts/ci/dagu/ci.yaml`, step `e2e`, the first line of `teardown()` (before the early return) becomes `docker logs ci-marketplace-app 2>&1 | docker exec -i ci-pw-runner sh -c 'cat > /reports/playwright-log/app.log' || true`; the existing artifact sync then brings it to `scripts/logs/playwright/app.log`. The header comment or README of `scripts/ci/` that lists the run's artifacts follows. Verify: `bash scripts/ci.sh --e2e` with one spec, the file appears on the host and holds the application's start line.

**7.1c done (2026-12-07).** Applied by a Haiku agent; `ci-20261207T180909Z-203897-1649618490` (`--e2e`, one spec) passed, `scripts/logs/playwright/app.log` reached the host with the application's start line, and the e2e stack was removed.

**Security review of the uncommitted changes (2026-12-07, `/security-review`).** No HIGH or MEDIUM finding. One read-only agent, by reading the code and the 7.1.2 bytecode; nothing executed. Checked: the default-scope converter (grants nothing an explicit `scope` would not, consent, validators, GET/POST/`request_uri`, the site client, the lookup behind `OpenEntranceLimitFilter`), the MCP and REST texts, the CI changes. Not verified: that `app.log` holds no secret; the library's consent-required predicate and consent POST provider; the unchanged SSRF guard.

**7.2** Main thread with the owner: a local walk-through with Claude Code against `bash scripts/deploy-and-run.sh`
(connect, read, sign in at the first write, profile, advertisement, validation error, recovery). The result goes in the task file.

**7.2 walk-through (2026-12-07, run by the main thread at the owner's request, on `b9248694`, Claude Code 2.1.337, headless browser).**
- **Blocker: Claude Code cannot sign in.** It names itself by `https://claude.ai/oauth/claude-code-client-metadata`, whose redirect addresses carry no port (`http://localhost/callback`, `http://127.0.0.1/callback`), and asks for `http://localhost:<random port>/callback`. The server answers 400. Same request with `127.0.0.1:<port>` or `localhost` with no port: 302 to the login page. The library lets the port vary only for a loopback IP address.
- A refused authorization request shows the person the "Whitelabel Error Page", and the application log says nothing about it.
- The server metadata lists no `none` in `token_endpoint_auth_methods_supported`.
- Passed, with a client registered in advance (exact `localhost` redirect and a fixed port, a diagnostic detour): anonymous `listTaxons`; sign-in, consent, Allow, client authenticated; `getMe`; `createProviderProfile` 201; blank-title advertisement 400 naming the field, corrected 201; `listApiKeys` 403 with the new text. An anonymous write is answered by the client with "needs you to sign in".
- Consent page seen at 360 px and 1280 px (en) and, for the URL client, 360 px (uk): readable, no horizontal scroll; Deny returns `access_denied`; a request with no `scope` showed the own-content permission. No ERROR, password or token in the application log.
- Not verified: renewal after 15 minutes with the live client, the interactive `/mcp` sign-in, a web chat (needs a public HTTPS address).
- Left in the local database: user `walkthrough-261@example.com` with a profile and an advertisement, one registered client.

**7.2a (approved): a `localhost` redirect address may use any port, like a loopback IP.** A validator of our own in place of the library's redirect validator, set on the provider of the library's own class: for `http` and host exactly `localhost`, every part but the port equals a registered address; every other request goes to the library's validator unchanged. Tests first show Claude Code's request refused; refused cases: another path, host or scheme, `localhost.evil.example`, user info, fragment. Then the walk-through repeats with the real client and no detour, and `/security-review` of the change.

**7.2a done (2026-12-07).** `LocalhostRedirectUriValidator`. The scenario test failed first (400 instead of 302), then 64 sign-in tests passed. CI `ci-20261207T181631Z-220233-670017885` passed: unit 1376, integration 1547, e2e 80 of 80, API flows 155 and 1 skipped, quality gate PASSED, 0 issues. `/security-review` of the change: no HIGH or MEDIUM finding (read only; not verified: the success handler that builds `Location`, whether pushed authorization requests are on, the site client's redirect address per profile).
- Walk-through repeated with the deployed fix and no detour: Claude Code signed in with its own client document on a random `localhost` port; `getMe`, blank title 400, corrected 201, `listApiKeys` 403; the pass was renewed after the wait (one refresh token use recorded).
- **Open:** the write made after the idle wait failed inside `/mcp` with `I/O error on POST request for "http://localhost:8080/api/advertisements": Broken pipe`; no advertisement was created, and the application log has no line about it. Cause unknown. The machine clock jumped backwards during that wait. The same log has one WARN that the client document could not be fetched and the stored copy was used.

**`Broken pipe` probe (2026-12-07).** 13 writes through `/mcp` with an API key, idle 20, 45, 70 and 120 s three times each, no clock jump: all succeeded. **Not reproduced.** The REST call of `/mcp` runs on Apache HttpClient 5, which reuses connections; that the backward clock jump left a closed connection looking fresh is a hypothesis, not shown. An idle of 15 minutes or more without a jump was not tried.

**7.2b (approved): a failed REST call of `/mcp` is logged and answered honestly.** Seen in the failure: no log line, and the caller got the internal address `http://localhost:8080/...` with no word on whether the change was made. A transport failure of `marketplace-mcp/.../rest/RestApiClient` is logged as WARN with method and path, and the tool answers an error without the internal address: the API could not be reached; for a change, it may or may not have been made, so read before repeating it. No retry (a write is not repeatable). Unit tests for a read and a write.

**7.2b done (2026-12-07).** Applied by a Haiku agent: the failure is a 502 answer, so every tool reports it the usual way. CI `ci-20261207T193750Z-262685-1388231712` with 7.2a and 7.2b passed: unit 1379, integration 1547, e2e 80 of 80, API flows 155 and 1 skipped, quality gate PASSED, 0 issues. Not tried on a running application: a real transport failure.

**7.2c (approved): a readable page for a refused sign-in request, and `none` in the metadata.** Executor: Haiku agent, then the main thread checks the diff and runs the tests.

Read from the code: the library answers a request whose client or redirect address it cannot trust with `sendError(400, <OAuth error>)`, which ends on the "Whitelabel Error Page" and is logged at trace level only. A refusal that can be sent back to the client is a redirect and stays as it is.

1. New `marketplace-app/.../ui/auth/RefusedSignInViewResolver implements ErrorViewResolver`, a component under `@ConditionalOnProperty(prefix = "marketplace.auth.server", name = "enabled", havingValue = "true")`. It answers only when the status is 400 and the request attribute `jakarta.servlet.error.request_uri` ends with `/oauth2/authorize`: view `auth/refused`, status 400, and one WARN `Sign-in request refused: {error message attribute} (client_id {parameter})`. Otherwise `null`. The library's error handler is not replaced.
2. New `templates/auth/refused.html`, the shape of `unknown-client.html`: heading `auth.refused.title`, alert `auth.refused.text`. Neither the OAuth error nor any request parameter is shown.
3. Texts: en `auth.refused.title=Sign-in refused`, `auth.refused.text=The application sent a sign-in request that cannot be accepted. Nothing was shared with it. Return to the application and try again.`; uk `auth.refused.title=Вхід відхилено`, `auth.refused.text=Застосунок надіслав запит на вхід, який неможливо прийняти. Жодних даних йому не передано. Поверніться до застосунку та спробуйте ще раз.`
4. `AuthorizationServerConfig`: both metadata documents add the token endpoint authentication method `none` (`authorizationServerMetadataCustomizer`, and `oidc` → `providerConfigurationEndpoint` → `providerConfigurationCustomizer`).
5. Tests: `RefusedSignInViewResolverTest` (the authorize address with 400; another address; another status); `AuthorizationServerScenarioTest.metadataShowsRegistrationUrlClientsAndPkce` asserts `none` in both documents; one Playwright test in `02-marketplace-authentication-flow.spec.js`: an authorize request with an unknown `client_id` shows the page in en and uk, status 400, no "Whitelabel".
6. `.claude/rules/marketplace-app.md` `ui/auth/` line names the resolver.
- Verify: full CI, then a screenshot of the page at 360 px.

**7.2c done (2026-12-07).** Applied by a Haiku agent. CI `ci-20261207T201052Z-301474-588230938` passed: unit 1383, integration 1547, e2e 81 of 81, quality gate PASSED, 0 issues. Deployed: a request with a foreign redirect address shows the page (uk, 360 px, no horizontal scroll), the log has the WARN with the reason, both metadata documents list `none`.
- After the check, a needless type test of the request attribute was removed (Haiku agent); its unit test passed 4 of 4, the full CI was not repeated.

---

### Phase 8 — Documentation and close

**8.1** Executor: sonnet. Rule files `.claude/rules/auth-spring-boot-starter.md` (server, tables, refresh design, CIMD guard),
`user-spring-boot-starter.md:38-39` (five ports), `marketplace-app.md`, `marketplace-rest-api.md:77-89,116-127`,
`marketplace-mcp.md`, `platform-commons.md:95` (port list), module READMEs per `module-readme-standards`, `INFRASTRUCTURE.md`
"Environment Variables" (`AUTH_ISSUER`, `AUTH_SIGNING_KEY`, `AUTH_SIGNING_KEY_ID`, `AUTH_SITE_CLIENT_SECRET`). Current state only,
no task or ADR numbers.
**8.2** Main thread: check that ADR-078, 087 and 092 were changed in their commits; `/sync-docs` full diff of the task; `/check-architecture-map`;
review; `bash scripts/ci.sh`; close the task per `.claude/rules/backlog-tasks.md`.

### Phase 8 plan (2026-12-08, awaiting approval; extends 8.1 and 8.2 above)

Checked on 2026-12-08: ADR-078, 087 and 092 were changed with their phases; `INFRASTRUCTURE.md` already lists the `AUTH_*` variables.

1. **8.A, blocker found while planning: the cluster layer passes no `AUTH_*` value.** `scripts/k8s` runs the `prod` profile, where `AUTH_ISSUER`, `AUTH_SIGNING_KEY`, `AUTH_SIGNING_KEY_ID` and `AUTH_SITE_CLIENT_SECRET` have no default, and its ConfigMap and Secrets hold none of them. By configuration the application cannot start in the cluster on this branch; not run. Fix: issuer and internal address in the cluster settings, key, key id and client secret in a Secret from `.env`. Verify with `/k8s deploy` and one sign-in through the ingress. Executor: main thread (the two addresses are a design choice).
2. **8.B, browser coverage of the sign-in bugs** (rule "Test Coverage After Bug Fixes"): one Playwright test: a client registered with `http://localhost/callback` asks with another port and no `scope`, the consent page shows the permission, Allow returns a code to that port. Executor: Haiku.
3. **8.C, a comma in a redirect address** is refused at registration and for URL clients (`ClientSettingsPolicy`), with a test. Executor: Haiku.
4. **8.D, decision record:** `/record-decision` changes ADR-105 in place: own code also covers the `localhost` port rule and the default scope.
5. **8.E, documents:** `/sync-docs task 261` (the new test classes are not yet named in the rules and README of `integration-tests`).
6. **8.F, review** of the phase 7 and 8 changes: `/code-review` and `/deep-review`, in path scopes of about 15 to 20 files.
7. **8.G, close:** `/check-architecture-map` (the two regenerated map files are unstaged), full CI, then the task lifecycle of `.claude/rules/backlog-tasks.md`.

**8.A, state (2026-12-08).** Settings added (`AUTH_ISSUER` per overlay, `http://localhost:8091` locally; `AUTH_INTERNAL_BASE_URL`; the three secrets in the Secret `app`) and a sign-in check in `scripts/k8s/run.sh`. First deployment stopped at the migration Job: `relation "api_key" already exists`, the cluster database predates the auth change log (D7, one reset). The running application was not changed. Waiting for the owner's approval to recreate the cluster database schema.

**8.A done (2026-12-08).** The owner approved the reset; the cluster database schema was recreated and `bash scripts/k8s.sh` passed every step, the new check included. `02-marketplace-authentication-flow` against the cluster: 15 of 15. An anonymous write to `/mcp` gets 401 naming the metadata. Three pods (the autoscaler added one) each stored the site client without an error; a simultaneous first start on an empty database was not forced. Not tried: an assistant's sign-in against the cluster.

**8.B done (2026-12-08).** One test in `02-marketplace-authentication-flow.spec.js` (written by a Haiku agent): a client registered with `http://localhost/callback`, a request on another port with no `scope`, consent, Allow, a code on that port. Its first version failed because `page.route` does not intercept the target of a server redirect; it now reads the redirect request. Lint and the spec in the isolated stack: 16 of 16. The full CI follows at 8.G.

**8.C done (2026-12-08).** `ClientSettingsPolicy` refuses a redirect address holding a comma, for registered and URL clients (written by a Haiku agent). The policy, sign-in server, URL client and web chat test classes: 63 of 63. The full CI follows at 8.G.

**8.D done (2026-12-08).** ADR-105 changed in place with `/record-decision`: the `localhost` port rule and the default scope, the library constraint, two rejected alternatives, a `History` line. The ADR index regenerates with the same lines in another order, so it is not changed.

**Decided by the owner (2026-12-08):** the shared failure counters are a separate phase of this task: phase 9 below ("running in several instances"). Its item 2 is covered by 8.A. 8.G (closing) follows it.

**Closes unfixed unless the owner says otherwise:** a sign-in from `/ads/<id>` returns to `/`; the settings are read seven times in one page load; `SiteSignInUrl` repeats a path literal; whether API keys keep full rights; `/mcp` forwards no client address (improvement-262); the old Sonar token is valid until revoked; one e2e sign-in failure and one `Broken pipe` stay unexplained; no web chat was tried (needs a public HTTPS address).

---

## Decisions D1 to D11 (accepted 2026-11-23)

Options, recommendation and reason of each decision; the owner accepted the recommendations. A step that says "if D1 = A1" or "option U1" is the written alternative, not the plan.

| # | Question | Options | Recommendation and reason |
|---|---|---|---|
| D1 | CIMD: library or own code | **A1**: `mcp-authorization-server` 0.1.14 pinned, wired only inside `RegisteredClientRepositoryConfig` behind `RegisteredClientRepository`, plain artifact without its auto-configuration (#126 backs off anyway), the configurer given an explicit security matcher (#125), token settings stamped by our `ClientSettingsPolicy` (#127), and the request validator registered through Spring's `authorizationEndpoint(...)` (the #134 workaround). **A2**: own `CimdDocumentFetcher`/`CimdClientResolver`/`CimdRegisteredClientRepository`, about 200–300 lines adapted from the MIT sample | **A2.** DCR is built into Spring Security 7.1 and the audience customizer is own code in both options (the two-audience rule), so the library would bring only the CIMD resolver. In exchange it would put classes in `org.springframework.security.*` packages (split-package risk on any Spring upgrade), have one active maintainer, not be endorsed by Spring, and already break a security hook on Boot 4.2 (#134, validators silently skipped). ADR-078 rejected its sibling for the same reasons. Either way, the 3.7 regression test (unlisted `redirect_uri`, foreign `resource` → error) fails on a Boot upgrade that skips the validator. |
| D2 | How pass rights reach the decisions | (a) new forwarder `CredentialScopeHook` plus a marker authority, changing `isAdmin`/`isModerator` only; (b) a method on `CurrentUserHook`; (c) URL rules in `ApiSecurityConfig` only | **(a).** It is one interface, two small classes and two changed methods, and it covers every path (REST, MCP via REST). (b) creates the bean cycle AuthorizationService → hook → `AuthContextService` → `UserProfileService` → AuthorizationService, and that hook is empty for REST today. (c) cannot cover owner-or-moderator rules (`canOperate`). |
| D3 | U2 or a shared form-login session (U1) | **U2** (phase 4 as written). **U1**: the Vaadin chain and the server share one context key; 4.3 shrinks to `SecurityConfig.formLogin(loginPage("/login"))` reading the same `SPRING_SECURITY_CONTEXT`, the login principal becomes the actor id as in 2.2 (not the subject; the customizer 3.5 then sets `sub` from the mapping), no site client, no `SiteOidcUserService`, no second context key, no `ui_locales` hand-over (the `lang` parameter suffices), and 4.1 is not needed | **U2, not clearly worse.** It costs about 1.5–2 more days: a second context key, a hand-built client registration (the discovery trap), an internal token URL, `SiteOidcUserService` and `ui_locales`. It meets the owner's Keycloak rule ("only pages and users change"); under U1 a move would also rewrite the site's sign-in. Every site login also exercises the authorization flow, which is a continuous regression check. U1 becomes the choice if proof 4.1 fails (a)–(c). |
| D4 | Principal shape and the UI's current user | (a) fresh lookup by id on every call; (b) the same with a per-request memo; (c) keep a `UserDto` snapshot in the principal and keep the refresh path | **(b).** It removes the type branching and the refresh path (security code in the user starter), and a deleted or demoted user loses UI rights at once, as on REST. Cost: one primary-key read per HTTP request, measured in 2.2. |
| D5 | Reuse detection needs a fourth table | (a) `oauth2_refresh_token_use` claim-on-use table; (b) a history column inside `oauth2_authorization` | **(a).** The unique key makes a race and a reuse the same event, and Spring's own tables stay untouched. The owner said "three tables", so this adds one. |
| D6 | Phase order | 0,1,2,**5**,3,4,6,7,8 or the task's 0–8 | **Move 5 before 3**, so no pass can be issued while it still carries admin rights. |
| D7 | Moving the keys' change log | (a) move the file with `logicalFilePath`; (b) keep the old path; (c) rewrite in place | **(c).** The application is not in production, so no identity of an existing change set is preserved: the log moves into the new starter, all tables of this task go into the `01` file of their starter, and the dev and CI databases are reset once (0.1). |
| D8 | Package root | `org.ost.auth.apikey.*` + `org.ost.auth.server.*`, or keep `org.ost.apikey` | **`org.ost.auth`.** The starter-package discovery in `ArchitectureRulesTest` (`:60-66`) needs one root per module. |
| D9 | Principal stored by the server | the subject string (3.5) or `UserPrincipal` | **Subject string.** `sub` then needs no customizer, and no custom class enters the JDBC JSON allowlist. |
| D10 | Refresh grace window | 0 s or a few seconds | **0 s**, documented. A client that races its own refresh signs in again. |
| D11 | CIMD clients after a restart | upsert into `oauth2_registered_client` on resolution, or re-fetch on every cache miss | **Upsert.** The token endpoint and refresh do not depend on the document host being up; authorization requests always use a fresh document (≤5 min). |

## Differences from the code and the recorded decisions

- `marketplace-app/DECISIONS.md:785` ADR-078 ("long-lived bearer API-key, not OAuth2"; it rejects the community `mcp-server-security`). Untrue from phase 3; changed in place there. A1 would contradict its rejection reasoning (D1).
- `marketplace-app/DECISIONS.md:255` ADR-087 (the bearer chain "keeps the bearer-key filter", the custom Bearer challenge). Changed in 2.3.
- `marketplace-app/DECISIONS.md:114` ADR-092 (`/mcp` `permitAll`, the forwarded key checked by REST). Changed in 6.3.
- `marketplace-app/DECISIONS.md:237` ADR-088 `**Also affects:** apikey-spring-boot-starter`. Changed in 1.2.
- `.claude/rules/apikey-spring-boot-starter.md:42-47`: "keys authenticate only `marketplace-rest-api` ... never a Vaadin session". The new starter hosts the server the site signs in through; rewritten in 1.2 and 8.1.
- `.claude/rules/marketplace-mcp.md:19-20,44-45,52-53` (`/mcp` permits all; forwards and holds no credential). Forwarding stays, `permitAll` goes.
- `.claude/rules/marketplace-rest-api.md:84-89,116-127` (`ApiKeyAuthenticationFilter`, `BearerChallengeEntryPoint`, the bearer-key-only chain). Both classes are deleted in 2.3.
- `.claude/rules/java-no-type-branching.md:7` against `AuthContextService.java:48,51,67` (`instanceof`). Removed in 2.2.
- `.claude/rules/marketplace-orchestrator.md:212` (`CurrentUserHook` = "full `UserDto` + locale" from the principal). Becomes a lookup by id (2.2), and a new forwarder row is added (5.1).
- `marketplace-app/src/test/java/org/ost/marketplace/architecture/ArchitectureRulesTest.java:111` (hard-coded `org.ost.apikey..`), `:126-127` (hook allow-list) and `:216-227` (no streams in `*HookImpl`, hence `CredentialScopeReader`).
- `.claude/rules/user-spring-boot-starter.md:38-44` ("split into 4 narrow ports"). This adds a fifth, `UserIdentityPort` (a separate concern with separate callers, per the evidence rule in `platform-commons.md:95`). The refresh method of `UserAccountPort` is removed.
- 3.5 needs one constant shared by the starter (3.2) and the app (the context key). It lives in `platform-commons` (`org.ost.platform.core.AuthServerSessionKeys`): the application sees the starters only at run time, so a starter's own package could not be imported there.
- `CLAUDE.md` guideline 7 / the starters' "no UI code": met. The starter holds security configuration only, and the pages stay in the app. `user-spring-boot-starter` already carries Spring Security, which is the precedent.

## Cost

Estimates, not measurements.

| Executor | Steps | Tokens (estimate) |
|---|---|---|
| haiku | 1.1, 1.2 | 0.2–0.4 M |
| sonnet | 0.3*, 2.1, 2.2, 2.3, 5.1, 5.2, 3.1, 3.5, 3.6, 3.7, 4.2, 4.3, 4.4, 6.1, 6.3, 7.1, 8.1 | 5–8 M (about 0.3–0.5 M each) |
| opus | 3.2, 3.3, 3.4, 4.1, 6.2 | 3–4.5 M (about 0.6–0.9 M each) |
| reviews and sync per phase (9 gates, deep at 3, 4, 5) | main thread + agents | 3–5 M |
| **Total** | 25 steps | **about 11–18 M tokens; 11–15 working days** including the full CI per phase (U1 instead of U2: about 1.5–2 days and 1 M tokens less; A1 instead of A2: about 1 day less) |

*0.3 only if D1 = A1.

## Verified on 2026-11-23 against sources

Read in the 7.1.2 sources of Spring Security from Maven Central, the 4.1.2 sources of Spring Boot, the 25.3.5 sources of Vaadin, the 5.5.1 sources of Apache HttpClient and the GitHub issue lists:

- `OAuth2ClientRegistrationAuthenticationProvider.setOpenRegistrationAllowed(boolean)` (`:195`), `OAuth2AuthorizationCodeRequestAuthenticationProvider.setAuthenticationValidator(...)` (`:382`) and `OAuth2AuthorizationServerConfigurer.getEndpointsMatcher()` (in `spring-security-config`, `:332`) exist.
- The authorization-code provider does not handle the RFC 8707 `resource` parameter (only the token-exchange converter mentions it); the audience is own code, as planned.
- `AbstractAuthenticationToken.getName()` returns `principal.toString()` for a `Long` principal (`:94`); `OAuth2AuthenticationToken` inherits it and the principal's `getName()` is used for an `AuthenticatedPrincipal`.
- Public clients get no refresh token on the authorization-code grant (`OAuth2RefreshTokenGenerator.java:55,76-82`); `reuseRefreshTokens` defaults to `true` (`TokenSettings.java:142`); there is no reuse detection.
- `JdbcOAuth2AuthorizationService` supports Jackson 3 (`tools.jackson` and `SecurityJacksonModules` imports); the runtime serialization of the stored attributes is still to be tested.
- Boot's `issuer-uri` calls `ClientRegistrations.fromIssuerLocation(...)` at startup (`OAuth2ClientPropertiesMapper.java:87`); `OidcIdTokenValidator` compares `iss` only when the registration's `issuerUri` is set (`:78-81`).
- Vaadin 25.3.5: `VaadinSecurityConfigurer.oauth2LoginPage(String, String)` exists; `AuthenticationContext.getAuthenticatedUser(Class)` casts the principal, `getPrincipalName()` uses `Principal.getName`, `logout()` invalidates the session and notifies the handlers; an OIDC logout success handler is built when only a post-logout redirect URI is set (`VaadinSecurityConfigurer.java:779-782,815-818`).
- Apache HttpClient 5.5.1 has `DnsResolver` and `setDnsResolver(...)` on its pooling connection-manager builders; that a filter there closes DNS rebinding is not yet shown.
- `mcp-security` has 48 open issues (the full list was read): none about SSRF on the server side; relevant: #100 and #85 (refresh for public clients not shipped), #112 (audience escalation on refresh), #32 (`resource` on refresh), #134 and #135 (validator skipped on newer Spring), #125 to #127 and #130.
- The maintainers' thread spring-authorization-server#1430 (closed 2023) shows that the stock providers reject a public client's refresh; it is not a drop-in recipe.
- `UserAuthorizationPortImpl` only delegates to `RoleChecker` and `OwnershipChecker`.

## Unverified

- Vaadin 25.3.5 at run time inside one process: the principal in views, the logout with `oauth2Login`, and the OIDC logout through `end_session_endpoint` (proof 4.1).
- That an Apache HttpClient 5 `DnsResolver` filter closes DNS rebinding for HTTPS with the right SNI and certificate checks (a test in 3.3).
- The Jackson 3 serialization of the stored principal and attributes by `JdbcOAuth2AuthorizationService` at run time (D9 lowers the risk).
- The concurrent-refresh race in Spring (issue 20018, page gone). The claim table makes the plan independent of it.
- Whether web chats accept `/mcp` as the resource address, and Gemini's callback behaviour (first research; step 7.2 with a real client).
- The number of user lookups per page after D4 (measured in 2.2).
- The token and day estimates.

## Sources

The links the research used (link, what was taken); the evidence for each claim of this task.

- https://spring.io/blog/2025/09/11/spring-authorization-server-moving-to-spring-security-7-0 - Spring Authorization Server moved into Spring Security 7.0; same artifact org.springframework.security:spring-security-oauth2-authorization-server, version follows Spring Security
- https://docs.spring.io/spring-security/reference/7.0/whats-new.html - 7.0: Authorization Server part of Spring Security, PKCE on by default, OAuth 2.0 Dynamic Registration Protocol added, MFA added, password grant removed
- https://docs.spring.io/spring-security/reference/7.1/servlet/oauth2/authorization-server/protocol-endpoints.html - 7.1: OAuth2 (RFC 7591) client registration endpoint disabled by default; needs client.create token unless OAuth2ClientRegistrationAuthenticationProvider.setOpenRegistrationAllowed(true); consentPage(uri) for a custom consent page; no mention of the RFC 8707 resource parameter
- https://modelcontextprotocol.io/specification/2026-07-28/basic/authorization - MCP 2026-07-28: AS SHOULD support CIMD, MAY support DCR (deprecated, kept for compatibility); MCP server MUST serve RFC 9728 metadata, MUST validate token audience (RFC 8707), MUST NOT accept or transit other tokens; 401 with resource_metadata, 403 insufficient_scope; AS SHOULD send iss (RFC 9207)
- https://docs.spring.io/spring-security/reference/7.1/servlet/oauth2/resource-server/protected-resource-metadata.html - Resource server serves RFC 9728 metadata through oauth2ResourceServer().protectedResourceMetadata(...) with a customizer (OAuth2ProtectedResourceMetadataFilter); the page does not say whether the 401 challenge carries resource_metadata
- https://github.com/spring-projects/spring-security/issues/16605 - RFC 8707 resource indicators are an open request on the Spring client side; no built-in handling of the resource parameter found for the authorization server
- https://github.com/lukas-grigis/spring-oauth2-mcp-cimd - Sample (MIT, created 2026-07-24, last push 2026-11-10, 1 star, Boot 4.1.0, Java 25): CIMD through mcp-authorization-server-spring-boot 0.1.14 (ClientIdMetadataDocumentRegisteredClientRepository + DelegatingRegisteredClientRepository with JdbcRegisteredClientRepository), SSRF-guarded RestClient (Boot InetAddressFilter, no redirects, non-200 is an error), JDBC authorization and consent services, OAuth2TokenCustomizer setting aud from the resource parameter; human login federated to Keycloak
- https://github.com/spring-ai-community/mcp-security/releases - mcp-security: CIMD support added in v0.1.11 (2026-05-20) for both authorization server and client; v0.1.14 (2026-08-06) tested with Boot 4.1.0, Spring AI 2.0.0, MCP SDK 2.0.0; dynamicClientRegistrationValidator in 0.1.12
- https://github.com/spring-ai-community/mcp-security/pull/71 - PR 'Add CIMD support' (merged 2026-05-20): CIMD for the MCP authorization server and the MCP client, without auto-configuration
- https://github.com/spring-ai-community/mcp-security - README: mcp-authorization-server adds DCR (on by default) and resource indicators to Spring's authorization server; CIMD enabled with mcp.cimd(true) plus a ClientIdMetadataDocumentRegisteredClientRepository bean, no Boot property; 0.1.x only for Spring AI 2.0.x; community project, not endorsed by Spring AI or MCP; mcp-server-security validates aud only when validateAudienceClaim(true)
- https://www.keycloak.org/securing-apps/mcp-authz-server - Keycloak MCP guide (selector 26.6.4-26.8.2): CIMD experimental (--features=cimd), may break; resource indicators experimental (--features=resource-indicators), otherwise an audience mapper; DCR supported with anonymous policies and trusted hosts; MCP 2025-06-18 onward experimental; 'Keycloak does not support ChatGPT's Client ID Metadata Document'
- https://www.keycloak.org/2026/04/keycloak-2660-released - Keycloak 26.6.0 release (April 2026) introduces experimental CIMD
- https://github.com/vymalo/keycloak-bcrypt - Community bcrypt hash provider for Keycloak is archived; author recommends a user storage SPI calling an external service; no native bcrypt in Keycloak mentioned
- https://forum.keycloak.org/t/how-to-import-users-from-another-system-or-idm/22257 - Importing bcrypt hashes into Keycloak needs a bcrypt password-hash provider jar; new passwords need a hashing policy
- https://www.keycloak.org/docs-api/26.7.3/javadocs/org/keycloak/credential/hash/package-summary.html - Keycloak 26.7 built-in hash providers: Argon2 (default since 25) and PBKDF2 variants; no bcrypt provider listed
- https://github.com/inventage/keycloak-password-hashprovider-extension - Third-party Keycloak extension that verifies Argon2 and bcrypt hashes for migration
- https://www.ory.com/docs/hydra/guides/oauth2-clients - Ory Hydra: OpenID DCR (oidc.dynamic_client_registration.enabled); CIMD (draft-02, oauth2.client_id_metadata_document.mode) only on the Enterprise plan / Ory Enterprise License; resource parameter matched to a configured audience; headless (login and consent UI provided by the application)
- https://zitadel.com/docs/guides/integrate/dynamic-client-registration - Zitadel implements RFC 7591 DCR and RFC 7592; no CIMD found in its documentation
- https://clerk.com/changelog/2026-09-17-client-id-metadata-documents-ga - Clerk: CIMD generally available 2026-09-17 (managed service)
- https://www.ory.com/docs/hydra/concepts/login - Hydra has no end-user database; the login endpoint is written by the application, which accepts or rejects the login_challenge
- https://auth0.com/docs/manage-users/user-migration/bulk-user-import-database-schema-and-examples - Auth0 bulk import accepts bcrypt hashes (password_hash a/b, or custom_password_hash with algorithm bcrypt); so a move to a managed service keeps passwords
- https://auth0.com/blog/cimd-vs-dcr-mcp-registration/ - CIMD risks: SSRF on the fetch (block internal and loopback, short timeout, size cap), localhost redirect ambiguity, domain proof is not trust; DCR risks: unbounded client growth, registration flooding, name spoofing
- https://raw.githubusercontent.com/spring-projects/spring-security/7.1.2/oauth2/oauth2-authorization-server/src/main/resources/org/springframework/security/oauth2/server/authorization/oauth2-authorization-schema.sql - Spring Security 7.1.2 ships oauth2-authorization-schema.sql, oauth2-authorization-consent-schema.sql and client/oauth2-registered-client-schema.sql; for PostgreSQL every blob becomes text and timestamp becomes timestamptz
- https://docs.spring.io/spring-security/reference/7.1/servlet/oauth2/authorization-server/core-model-components.html - JdbcRegisteredClientRepository, JdbcOAuth2AuthorizationService, JdbcOAuth2AuthorizationConsentService persist clients, authorizations and consents; in-memory defaults are for development only; OAuth2TokenCustomizer<JwtEncodingContext> shapes access-token claims
- https://docs.spring.io/spring-security/reference/7.1/servlet/authentication/passkeys.html - Passkeys: webAuthn(...) DSL with spring-security-webauthn; in-memory by default; JdbcPublicKeyCredentialUserEntityRepository and JdbcUserCredentialRepository beans for persistence
- https://vaadin.com/docs/v25/flow/integrations/spring/oauth2 - Vaadin 25: VaadinSecurityConfigurer.oauth2LoginPage(...) for OAuth2 login; no documented recipe found for a non-Vaadin form login page with the configurer
- https://www.ory.com/blog/secure-account-linking-iam-sso-oidc-saml - Never auto-link on a matching e-mail alone; require current proof of ownership (password or second factor) at link time; automatic linking only for providers meeting strict requirements
- https://workos.com/blog/oauth-auto-link-email-account-takeover - An absent or false email_verified never links; do not assume a provider's e-mail is verified; auto-link enables account takeover
- https://supertokens.com/docs/post-authentication/account-linking/security-considerations - Pre-account hijacking: an existing account whose e-mail was never verified is not linkable; require an e-mail proof step before linking
- https://docs.spring.io/spring-security/reference/7.1/servlet/exploits/csrf.html - Thymeleaf forms get the CSRF token automatically (RequestDataValueProcessor); FreeMarker and Mustache are not listed and need the token added by hand
- https://docs.spring.io/spring-boot/reference/web/servlet.html - Boot auto-configures FreeMarker, Groovy, Thymeleaf and Mustache; templates from src/main/resources/templates; avoid JSP
- https://github.com/spring-projects/spring-security/issues/18375 - Spring Security issue 'Support for OAuth Client ID Metadata Document' still open on 2026-11-23, no milestone: CIMD is not built into Spring Security
- https://github.com/spring-projects/spring-security/issues/18793 - Refresh tokens for public clients: not issued by default; maintainer says enable via customization (duplicate of spring-authorization-server#1430)
- https://github.com/spring-attic/spring-authorization-server/issues/1430 - Recipe for public-client refresh: a custom refresh-token generator plus an AuthenticationConverter returning an authenticated OAuth2ClientAuthenticationToken for the refresh grant, matching client_id to the token
- https://docs.spring.io/spring-authorization-server/reference/guides/how-to-pkce.html - Spring Authorization Server does not issue refresh tokens to public clients (1.x guide; no 7.x reversal found); PKCE required by default
- https://github.com/spring-ai-community/mcp-security/blob/main/mcp-authorization-server/src/main/java/org/springaicommunity/mcp/security/authorizationserver/config/McpAuthorizationServerConfigurer.java - mcp-authorization-server configurer (268 lines): open DCR via the built-in openRegistrationAllowed(true), empty-scope registration converter, client_id_metadata_document_supported metadata claim, aud from the resource parameter (ResourceIdentifierAudienceTokenCustomizer), skips consent for scopeless requests (McpNoScopeClientConsentNotRequired), default OAuth2RefreshTokenGenerator (no public-client refresh); several classes live in org.springframework.security.* packages
- https://raw.githubusercontent.com/spring-projects/spring-security/7.1.2/oauth2/oauth2-authorization-server/src/main/java/org/springframework/security/oauth2/server/authorization/token/OAuth2RefreshTokenGenerator.java - 7.1.2 source: OAuth2RefreshTokenGenerator returns null for a public client on the authorization-code grant ('Do not issue refresh token to public client')
- https://raw.githubusercontent.com/spring-projects/spring-security/7.1.2/oauth2/oauth2-resource-server/src/main/java/org/springframework/security/oauth2/server/resource/web/BearerTokenAuthenticationEntryPoint.java - 7.1.2 source: BearerTokenAuthenticationEntryPoint puts resource_metadata (default /.well-known/oauth-protected-resource) into the WWW-Authenticate challenge
- https://modelcontextprotocol.io/specification/2026-07-28/basic/transports/streamable-http - MCP 2026-07-28 Streamable HTTP: Mcp-Method and Mcp-Name headers REQUIRED for clients and must match the body; Origin must be validated; sessions removed
- https://docs.spring.io/spring-security/reference/7.1/servlet/oauth2/login/core.html - CommonOAuth2Provider pre-defines Google, GitHub, Facebook, X and Okta; social login is oauth2Login on the same login page chain

## Phase 9: running in several instances in the Kubernetes cluster (moved here from improvement-267, step 5.3, 2026-12-02)

Runs after the sign-in server is written, as the counters sit behind its sign-in filter. The local cluster of [improvement-267](../completed/tasks/improvement-267-use-kubernetes-for-the-project.md) runs two or more instances; until this phase every instance counts failed attempts on its own, so with two instances a limit is up to twice as high.

1. Shared failure counters. Decision of the user (2026-11-27): the counters live in the database, switched on by a setting and in memory by default; preferably in an existing starter, no new module; the cleanups get no run marker. Every current and planned limit uses `FailureRateLimiter` (improvement-262 adds one more the same way), so only the storage behind it changes, once, after the new sign-in filter exists; the owner of the table is chosen then, between the `auth` starter and the user starter. This fit comes from the plan of this task, not from code.
2. Cluster settings the sign-in server needs: the `AUTH_*` values as a Secret and settings (the signing key is read from the settings and passes and consents are kept in the database, which suits several instances); sticky sessions, as the login pages use the HTTP session; whether several instances may register the site's client at start-up at once (to be checked); one public sign-in address, while the cluster answers on `http://localhost:8091` (browser tests) and `https://localhost:8443`, so sign-in will most likely work on one of them only and one is chosen.
3. Overlaps when the branches met (resolved 2026-12-02): the decision record of this task became ADR-105 (the cluster branch keeps ADR-097 to ADR-104), the small-fixes task of this branch became improvement-269 (improvement-267 is the cluster task), and the starter rename was carried into the new base class of the MCP end-to-end test; still to watch: both branches change `SecurityConfig` (actuator rules in the cluster branch, the sign-in chains here).

### Phase 9 plan: shared failure counters (2026-12-08, groomed with the owner; each step still waits for its own approval)

Items 2 and 3 above are done (8.A, the branch merge). This plan is item 1.

**Goal and measure.** With several instances each limit equals its setting. Today it is that many times the number of instances. Measured in the cluster: wrong Basic passwords for one address, sent without cookies so they spread over the pods, give exactly 5 refusals as wrong and then 429.

**Kept from the owner's decision of 2026-11-27:** the database, switched on by a setting, in memory by default; no new module; the cleanups get no run marker (ADR-099).

**Ten limiters today** (class: what it counts): `LoginAttemptLimiter` (sign-in failures), `BasicLoginRateLimitFilter` (Basic failures), `UserService` (failed registrations per 15 min; registrations per hour), `FeedbackService` (reviews per day; replies per day), `ContactRevealService` (reveals), `ApiWriteRateLimitFilter` (writes per account), `OpenEntranceLimitFilter` (client registrations per hour; URL-client requests per minute). Each gets a fixed name, as one address is a key in several.

**A trap found while planning, which the design must avoid.** `UserService.register` is one transaction that takes a lock shared by all registrations, and the pool has the default 10 connections. A counter write in a transaction of its own would need a second connection while the lock is held: with 10 registrations waiting for the lock, the holder gets none and all stall. So a counter write **joins the caller's transaction**, and the one write that must survive a rollback is made outside it.

**Design.**
- `platform-commons`, `core`: `AttemptCounter` (read the count, add one, add one unless the count reached a maximum, clear); `InMemoryAttemptCounter` holds today's Caffeine behaviour; `core.spi.AttemptCounterPort` gives the counter of a named limiter and window. One static factory picks the port's counter when a `ComponentFactory<AttemptCounterPort>` has one, else the in-memory one, so no consumer repeats the choice.
- `FailureRateLimiter` takes the counter. New `acquire(key, message)`, one atomic step, replaces the pair check-then-record where both happen at once (reveals, API writes, the two open entrances). Reviews and replies count only a saved entry and keep the pair; sign-in failures keep it too.
- **A new module `counter-spring-boot-starter`** (the owner, 2026-12-08, "for now"; changes the decision of 2026-11-27 "preferably no new module"). It owns the table, the database counter, the cleanup and the setting. It depends on `platform-commons` only, takes the same Maven ban on sibling starters as every starter, is added to `marketplace-orchestrator` with runtime scope, and no consumer knows it exists. Why not `auth`: shared review and registration limits would depend on the sign-in module, which they have nothing to do with; `audit` is the precedent of a cross-cutting starter.
- Table `rate_limit_counter` (`limiter_name`, `key_hash`, `attempts`, `expires_at`; primary key the first two; index on `expires_at`; `remarks` on each). A **new** change file, so no database needs another reset. The window stays fixed from the first count, on the database clock, which every instance shares.
- The key is stored hashed (SHA-256 with the JDK, in the new module: the hasher of `auth` is a sibling starter's class): it holds e-mail and client addresses.
- Setting `marketplace.rate-limit.shared`, `false` by default; the port bean exists only when `true`. **With `true` and no module that provides the port the application does not start** and says what is missing, so nobody believes a limit is shared when it is not. The check sits in `marketplace-app`, which assembles the modules: an absent module cannot check for itself.
- **A counter that cannot be read or written fails the request**; nothing passes a limit because the database did not answer. Expired rows are deleted on the `app.cleanup` schedule.
- `UserService.register`: the transaction moves into a `TransactionTemplate`; a duplicate e-mail is counted after the rollback. A registration that rolls back no longer uses up the hourly quota. The implementation checks that no caller wraps it in a transaction.
- Cluster overlays set the setting to `true`; Docker Compose keeps the default.

**Steps, one commit each.**
- **9.1** contract, in-memory counter and the declaration record of a limit (name, default maximum and window, bounds); the ten limiters declare themselves and use the counter; no change of behaviour. Executor: main thread for the contract, Haiku for the consumers and their tests. Verify: unit and integration tests, unchanged expectations.
- **9.2a** the module skeleton and every place that names a starter (15 files, measured on `promotion`, `contact` and `feedback`; checked against the rules and the recorded decisions on 2026-12-09, before it is shown). The pom has only `platform-commons`, `spring-boot-starter` and Lombok (the database, Liquibase and PostgreSQL dependencies arrive in 9.2b with the code that uses them). The rules file of the module has `What it owns` and no `Key constraints` (the baseline of a starter is stated once in `CLAUDE.md`; a section may hold only what is specific to the module). The texts say only what exists: the auto-configuration registers no beans, so the layout line in `CLAUDE.md` names no `CounterPortImpl` yet. The generator writes the pointer-only `DECISIONS.md`, and the module is listed in the note of `CLAUDE.md` about modules without a file of their own until the record of 9.5 gives it one. Executor: Haiku. **Done 2026-12-09, not committed:** the module with the empty auto-configuration, its rules file and the 13 shared places; the generator wrote the pointer-only `DECISIONS.md`; the whole reactor builds, 28 architecture tests, 19 `OptionalStarterAbsenceTest` and 12 `ApiAuthenticationChainScenarioTest` passed, the three navigation checks and the map freshness check are green.
- **9.2b** is split in three steps, each compiled and tested before the next, each with its own approval (the first is a change of the contract, the second the database module, the third the start-up check and the wiring proof; checked against the code, the rules and the recorded decisions on 2026-12-09, before it is shown). Corrections to this plan found by that check: the refusal to start sits in `marketplace-orchestrator`, not in `marketplace-app` (the application may not see `*.spi`, and the orchestrator already holds the one `ComponentFactory<CounterPort>`); the switch name is a constant in `platform-commons` (`RateLimitSwitch`, as `AuthServerSwitch` is for the sign-in server), read by the module and by the orchestrator; the table is created whenever the module is on the classpath, the port, the database counter and the cleanup exist only when `marketplace.rate-limit.shared` is `true`; the counters of the shared mode must not be switched on in the cluster before 9.3, because `UserService.register` counts a failed registration inside the transaction that rolls back.
  - **9.2b1** the atomic step, in memory, no database. `Counter` gets `boolean tryIncrement(@NonNull String key, int maximum)`: adds one and returns true while the count is below the maximum, returns false and adds nothing once it reached it. `InMemoryCounter` implements it atomically (`updateAndGet` on the key's `AtomicInteger`). `RateLimiter.acquire(@NonNull String key, @NonNull String message)` throws `TooManyAttemptsException(message, window)` when `tryIncrement` is refused; `checkAllowed`/`recordFailure`/`recordAttempt`/`clear` stay for the callers that count only what happened (sign-in and Basic failures, failed registrations, registrations under the registration lock, reviews, replies). `RateLimitDefinition` refuses a maximum or a window that is not positive. The four callers that check and record in two consecutive calls take `acquire`: `ContactRevealService`, `ApiWriteRateLimitFilter`, `OpenEntranceLimitFilter`, `CimdRegisteredClientRepository` (the same message and the same 429/exception). Tests: `InMemoryCounterTest` and `RateLimiterTest` gain `tryIncrement` and `acquire` cases (refused at the maximum, nothing added when refused, a counter that throws makes `acquire` throw) and a test where many threads call `acquire` at once and exactly the maximum succeed; `RateLimitDefinitionTest` gains the refused values; the four callers' tests keep their expectations. Executor: the contract by the main thread, the four callers and their tests by Haiku. Checked again on 2026-12-09 against the code and the decisions: the four pairs are the only places where a check is followed at once by a record (the pairs of `UserService` and `FeedbackService` count after the work on purpose and stay), `Counter` has no implementer besides `InMemoryCounter` and the stub in `RateLimiterTest`, and no environment or document sets a limit to zero, so refusing a definition that is not positive changes no setting. Documents of this step: the write-limit record says "check-then-count is not atomic, so a burst or a window edge can let through up to about twice the budget", which stops being true; that is a change of what the record decides, so it is changed in place with `Changed` and a `History` line through `/record-decision change` (with its own approval; the in-memory part of the same sentence waits for 9.5), and item 10 of `improvement-268` is updated in both places where it stands, "Current state" and "Approach" (the write limit, the contact reveals and the open entrances are atomic now; the daily limits of reviews and replies keep the pair because they count only a saved entry, so the item stays open for them, with the choice between keeping the pair and taking the step before the save with a way to give the attempt back). The new sentence of the record says that the count and the check are one atomic step "within one window" (without those words it would contradict the window-edge sentence beside it). The rows of `InMemoryCounterTest`, `RateLimiterTest` and `RateLimitDefinitionTest` in the `integration-tests` README name the new cases (`tryIncrement`, `acquire`, the refused values). Verify: the changed classes' tests, `ArchitectureRulesTest`, `ContactScenarioTest`, `AuthorizationServerLimitsTest`, `ApiAuthenticationChainScenarioTest`. **Done 2026-12-09, not committed (the decision record of the write limit is changed in place with `Changed` 2026-12-09 and a `History` line, item 10 of `improvement-268` is updated in both places and the three rows of the `integration-tests` README name the new cases; the ADR index is regenerated):** `tryIncrement`, `acquire` and the refused definitions are in; the four callers take `acquire`; 6 `InMemoryCounterTest` (with 32 threads: exactly the maximum succeed), 11 `RateLimiterTest`, 3 `RateLimitDefinitionTest`, the four callers' tests, 28 architecture tests, 10 `ContactScenarioTest`, 19 `ContactMatrixScenarioTest`, 4 `AuthorizationServerLimitsTest`, 12 `ApiAuthenticationChainScenarioTest` and 19 `OptionalStarterAbsenceTest` passed.
  - **9.2b2** the database module (checked against the code, the rules and the recorded decisions on 2026-12-09, before it is shown). `platform-commons`: `core/RateLimitSwitch` (`SHARED_PROPERTY = "marketplace.rate-limit.shared"`, as `AuthServerSwitch`). `counter-spring-boot-starter`: pom gets `spring-boot-starter-data-jdbc`, `spring-boot-liquibase` and `postgresql` (runtime); `db/counter-changelog/counter-changelog-master.xml` and the one change file `changes/01-counter-schema.xml` (not in production: the schema of a starter lives in its one 01 file and is edited in place, never a second file; a database that applied an older checksum is reset) with table `rate_limit_counter`: `limiter_name VARCHAR(100)`, `key_hash VARCHAR(64)` (SHA-256 in hex of the key; the key holds e-mail and addresses and is never stored in clear; an unkeyed hash does not stop someone who can read the table from trying every address, which a key setting would, and is left to the security review of 9.5), `attempts INTEGER`, `expires_at TIMESTAMP WITH TIME ZONE` (the end of the window on the database clock, which every instance shares); primary key `(limiter_name, key_hash)`; index `idx_rate_limit_counter_expires_at`; `remarks` on the table and every column; no foreign key. `config/CounterAutoConfiguration`: the Liquibase bean `counterLiquibase` always; `config/SharedCounterConfig` (`@ConditionalOnRateLimitShared`, a meta-annotation on `@ConditionalOnProperty` of the switch, as `ConditionalOnAuthorizationServer`) scans `spi`, `services`, `repository`, enables scheduling and registers the `SchedulingConfigurer` of the cleanup on the `app.cleanup` cron and zone (a delete of expired rows is safe in every instance at once, no lock). `repository/CounterRepository` (`@Repository`, `JdbcClient`, no `CrudRepository`: no trivial save or find): `count` (rows with `expires_at > now()`), `tryIncrement` as the one statement `INSERT ... VALUES (..., 1, now() + window) ON CONFLICT (limiter_name, key_hash) DO UPDATE SET attempts = CASE WHEN expired THEN 1 ELSE attempts + 1 END, expires_at = CASE WHEN expired THEN now() + window ELSE expires_at END WHERE expires_at <= now() OR attempts < :maximum` (one row changed: added; none: refused; no `SELECT`, so the second of two overlapping transactions waits on the row and then reads the committed one; no advisory lock is needed for this form), `increment` (the same upsert without the maximum and with `RETURNING attempts`), `clear`, `deleteExpired`. `services/CounterService` (hashes the key, hands out one `DatabaseCounter` per definition and refuses a second counter of one name with `IllegalStateException`, so two limiters cannot share a counter by accident), `services/DatabaseCounter implements Counter`, `services/CounterCleanupService`, `spi/CounterPortImpl` (pure delegation to the service; no `@Transactional`: the counter's calls run later in the caller's transaction, or alone when there is none, and never open a connection of their own beside it). Tests, all in `integration-tests`: `CounterContractTest` (abstract) run by `InMemoryCounterContractTest` and `DatabaseCounterContractTest` (zero for an unknown key, `increment` counts, `tryIncrement` up to the maximum then refuses without adding, keys independent, `clear` forgets one key); `DatabaseCounterTest` (two services on one database share a limit; 32 threads give exactly the maximum; `OverlappingTransactions`: a transaction that added the last allowed attempt blocks the second, which is refused after the commit; no key in clear; an expired window starts again, the row back-dated by SQL, no waiting; a second counter of one name is refused); a case in `ConcurrentCleanupTest` (two runs at once delete only expired rows); `TestDataCleaner` clears the new table. Found by the second check (2026-12-09): the decision on invariants that a statement snapshot cannot protect says in its Decision that such a rule takes a transaction-scoped advisory lock first, and also that a transaction takes one such lock only; the counter writes join the caller's transaction (registration already holds its lock), so a lock per counter would break that second sentence, while the single statement has no snapshot to be stale (the condition is read from the locked row), so the plan keeps the statement and the decision is amended in 9.5 (see there). A counter write inside a long transaction holds its row until the commit; only `UserService.register` does that and it is serialized by its own lock. The module's rules file states both as its key constraints. Executor: the code and the tests by the main thread; the documents of the module (README, rules, layout line, `integration-tests` README rows, `platform-commons` README) by Haiku after the code is green. **Code and tests done 2026-12-09, not committed (the documents of the module still wait):** all of the above as written; the hash lives in `DatabaseCounter` through `KeyHash`, not in `CounterService`; `CounterAutoConfiguration` also carries `@EnableJdbcRepositories` for its package, as every starter does (the test allow-list of Spring Data JDBC fails without it); 5 `InMemoryCounterContractTest`, 5 `DatabaseCounterContractTest`, 6 `DatabaseCounterTest` (two services share a limit, 8 threads give exactly the maximum, `OverlappingTransactions` blocked then refused, no key in clear, an expired window starts again, a second counter of one name refused), 6 `ConcurrentCleanupTest` (the new case included), 28 architecture tests, and `OptionalStarterAbsenceTest`, `ApiAuthenticationChainScenarioTest`, `ContactScenarioTest`, `UserServiceTest`, `UserRegistrationRaceTest`, `AuthorizationServerLimitsTest`, `RateLimiterTest`, `InMemoryCounterTest` passed with the module on the classpath; the architecture model was regenerated. Documents of this step (checked against the rules on 2026-12-09, before they are shown): the columns and the window are explained once, in the `remarks` of the change file, so the README says "one table" and links the change file and the rules file keeps only the path and the table name (the rule on schema documentation forbids a second explanation in markdown); the key is never stored is stated as a constraint of the rules file and as a step of the data flow, not as a third copy of the column description; the rules file names no class of a sibling module (the registration lock is not mentioned: the constraint is stated as the module never taking a connection beside the caller's); the new rows of the `integration-tests` README go after the `level1/core` rows, where `counter` sorts, not before them; the first line of the rules file does not repeat the switch, which `Key constraints` states. **The sync of this step found an older gap, fixed in this step (2026-12-09):** seven jobs are scheduled (advertisement, attachment, audit, sign-in server, contact, counter, user in the orchestrator) and `ConcurrentCleanupTest` held a case for six; the sign-in server's cleanup had none, against the decision that every cleanup gets a case there. The case seeds an expired and a live authorization (`created_at` set as the repository test does), builds `AuthorizationServerCleanupService` by hand with `AuthServerTestFixtures.properties()`, and needs the `oauth2_*` tables, which only the auth Liquibase creates, so the test context gains `AuthAutoConfiguration` (the repository test of the same service loads it alone); if the combined context does not start, the case goes to a class of its own with that minimal context and the sentence of the decision is amended in 9.5 to say where the cases live. The four deletes of the service run in one fixed order, so two overlapping runs cannot deadlock. **Done:** the combined context started with `AuthAutoConfiguration`, so no separate class was needed; `ConcurrentCleanupTest` now has 7 cases and passed with the 4 of `AuthorizationServerCleanupRepositoryTest`.
  - **9.2b3** the start-up check and the proof (checked against the code, the rules and the recorded decisions on 2026-12-10, before it is shown). Places the check of 9.2a missed, because they list the starters by class or package and not by name: `RestApiTestStack` (the stack of "every starter" imports each configuration by class; without `CounterAutoConfiguration` no REST test runs with the module), `OptionalStarterAbsenceTest` (its `isModuleUnderTest` filter and its list of starters) and `OptionalStarterRestAbsenceTest` (its list of starters); `AbstractOrchestratorTransactionTest` lists only the starters of the delete tests and stays. In `marketplace-orchestrator`: `config/SharedCounterRequirement implements SmartInitializingSingleton` (one field `ComponentFactory<CounterPort>`, declared by the existing factory bean), registered by a bean method of `OrchestratorAutoConfiguration` under `@ConditionalOnProperty` on `RateLimitSwitch.SHARED_PROPERTY`; after all singletons exist it throws `IllegalStateException` naming `counter-spring-boot-starter` and the switch when no `CounterPort` is installed, so the application does not start; with the switch off nothing is checked (deployment neutrality). Tests: `OptionalStarterAbsenceTest` gains the starter `counter` (absent with the switch off: starts, the port is not there) and one case where the switch is on and the module is left out (the context fails with that message); the REST absence test gains `counter`; a new `SharedCountersWiringTest extends AbstractAuthorizationServerTest` with the switch on and `@MockitoSpyBean CounterPort`: the names the port is asked for are exactly the nine limits of this context (`api-writes`, `basic-failures`, `contact-reveals`, `registration-failures`, `registrations`, `reviews`, `replies`, `client-registrations`, `url-client-fetches`), none twice (the tenth, `login-failures`, lives in `marketplace-app`, which no integration context loads; `LoginAttemptLimiterTest` asserts with a recording port that it asks for exactly that name; the duplicate guard of `CounterService` covers all ten at start-up); `ApiWriteRateLimitFilterTest` gains a case where the counter throws: the request is not passed on and the exception reaches the caller. Documents (Haiku): the orchestrator rules (the check as a key constraint), the `integration-tests` README rows. Executor: the check and the tests by the main thread, the documents by Haiku. **Code and tests done 2026-12-10, not committed (the documents still wait):** as written, with `COUNTER` as a starter of `OptionalStarterAbsenceTest` that has no port in the plain cases (its port exists only with the switch on, which two new cases cover: without the module the context fails naming `counter-spring-boot-starter`, with it the context starts and the port is there); 23 `OptionalStarterAbsenceTest`, 13 `OptionalStarterRestAbsenceTest`, 1 `SharedCountersWiringTest` (the nine names, none twice), 8 `ApiWriteRateLimitFilterTest`, 6 `LoginAttemptLimiterTest`, 28 architecture tests, 4 `AuthorizationServerLimitsTest` and 12 `ApiAuthenticationChainScenarioTest` passed.
- **9.3** the registration transaction (the check of the callers made in the review of 9.2b2, 2026-12-09: `ContactRevealService`, `SubjectAuthenticationProvider`, `LoginAttemptLimiter`, the client lookup of the sign-in server and the REST controllers run in no transaction; `UserService.register` is the only caller that counts inside one, and a counter call joins the caller's transaction, so its failed attempt must be counted outside it). Executor: main thread. Tests: the failed attempt is counted although the registration rolled back; with a pool of 2 connections, concurrent registrations all finish. **Checked against the code, the rules and the recorded decisions on 2026-12-10, before it is shown:** the transaction of a registration is not opened by `UserService.register` but by `UserAccountPortImpl.register` (`@Transactional`, whose class is `readOnly`), so moving the boundary into a `TransactionTemplate` inside `UserService` alone would join that outer transaction and the failed attempt would still be written inside it. The plan therefore has three parts. (1) `UserAccountPortImpl.register` gets `@Transactional(propagation = Propagation.NEVER)`: the method-level setting overrides the read-only class setting, and it doubles as the check that no caller wraps the registration, because a caller's transaction makes it throw (the only callers are `UserProfileService`, the sign-up dialog and the REST controller, none transactional). (2) `UserService.register` loses `@Transactional` and takes a `PlatformTransactionManager` (a new last constructor parameter; the three `new UserService(...)` calls of `UserServiceTest` and the other callers get it) to build a `TransactionTemplate`, as the sign-in server already does: the failed-attempt check, the log line and the password hash (so no connection is held while hashing) stay before the transaction; `createAccount` (the registration lock, the hourly check, the save, the hourly count, the default preferences, the audit capture) runs in `executeWithoutResult`; a `DuplicateKeyException` is caught outside it and counted with `recordFailure` once the transaction has rolled back and released its connection, then rethrown. (3) The hourly count stays inside the transaction and the lock, because the check and the count must be one critical section; with the database counter it rolls back with a registration that fails, with the memory counter it still counts such a registration as before. The rule of the lock (one advisory lock per transaction, taken where the rule is owned) is not touched. Tests, in `integration-tests`: a new class with `CounterAutoConfiguration` and the switch on: five registrations of an e-mail that already exists end in `DuplicateKeyException` and the sixth in `TooManyAttemptsException` (this fails when the count rolls back with the transaction); the same context with `spring.datasource.hikari.maximum-pool-size=2` and eight concurrent registrations from distinct addresses all finish and create eight accounts; `UserServiceTest` and `UserRegistrationRaceTest` keep their expectations. Documents: the rules and README of `user-spring-boot-starter` (who owns the transaction, when a failure is counted). **Code and tests done 2026-12-10, not committed (the documents still wait):** as written; the new `SharedRegistrationTest` (2 cases) passes and, with the failed attempt counted again inside the transaction, its first case fails at the sixth attempt (checked once by hand and the service restored); `UserServiceTest` (18, the transaction manager a mock), `UserRegistrationRaceTest` (2), `OptionalStarterAbsenceTest` (23), `ApiAuthenticationChainScenarioTest` (12), `ConcurrentCleanupTest` (7) and 28 architecture tests passed. Documents of this step (checked on 2026-12-10): the rules file of the starter states the fact as a constraint (`register` keeps its own transaction and its port method stays `NEVER`, because a transaction around it would roll the counted failure back), not as a second copy of the fact, which lives in the Javadoc of `register` and in the data flow of the README; the same paragraph is corrected where it calls the registration lock a critical section "per instance" (an advisory lock of the database is shared by every instance); the class-level read-only setting that every `*PortImpl` carries stays, `register` is the one method that opts out.
- **9.4** cluster setting, `INFRASTRUCTURE.md`, module rules, and the measure of what the shared counter costs a request (every limited request does one round trip to the database; `api-writes` runs on every write of the REST API): the latency of a write with the switch off and on, in the cluster. Executor: Haiku. Verify: `bash scripts/k8s.sh` and the measure above.
- **9.5** `/record-decision`: a new record for the shared counters; the decision on invariants guarded by an advisory lock is changed in place (`Changed`, `History`): a rule that one statement decides atomically, an upsert whose condition is read from the locked row, needs no advisory lock, and its race test still holds one transaction open until the second is seen blocked (the counter module is added to its `Also affects`); the in-memory statements of the sign-in limit record and of the write-limit record change in place. The record of the two security chains (counts failed Basic logins; its text no longer says "in-memory") is read again for the mode of shared counters. Then `/security-review` of the phase.

**Terms of this phase (written for the owner, 2026-12-09).** *Instance of the application*: one running pod of the application in the cluster. *Limit*: a rule "no more than N actions per period", for example 5 failed sign-ins in 15 minutes. *Counter*: the number that counts the actions of one key (an address or an account) within the period. Today every instance keeps its own counters in its own memory, so with several instances a limit is as many times higher as there are instances (measured in the cluster). *Module*: a part of the project with its own `pom.xml`. *Starter*: a module that the application picks up automatically (`auth`, `user`, `feedback`). *Port*: an interface in `platform-commons` through which one module asks for a service without knowing who provides it. *Consumer*: a class that uses a counter (`LoginAttemptLimiter`, `UserService`).

**9.1 in detail (design A, decided by the owner on 2026-12-09: "A, for now; less code and a more stable implementation"; every fact below was read from the code, the rules or the decision records; awaits approval of each step).**

*Terms:* see the glossary above.

*Decision and its price.* The in-memory counter and the limiter stay in `platform-commons` as the fallback; the shared counter is added by the new module `counter-spring-boot-starter` through `CounterPort` (9.2). Why: a starter must compile and run standalone without a sibling (rules of `integration-tests`); the library route fails the admission criterion of `html-sanitizer-lib` (Caffeine is already a dependency of the kernel); the rule file of `platform-commons` allows utility classes used by two or more modules. **Price, recorded so nobody meets it later:** (1) the kernel holds two small classes with logic, `InMemoryCounter` and `RateLimiter`, beyond contracts, so a change of the limiting logic reaches six modules at once and is guarded only by the tests; (2) the sentence "contains only contracts" of the shared-kernel decision is corrected in 9.5 (it already disagrees with the rule file, `YoutubeUtil` and `CleanupProperties`; wording fixed and `Verified` stamped, no `Changed`); (3) four modules declare their own `ComponentFactory<CounterPort>` (the three starters and the orchestrator), as the factory decision asks; (4) two code paths for one logic (memory and database), held together by one contract test in 9.2b; (5) the kernel's Caffeine is inherited by every module (already true today); (6) the rename `FailureRateLimiter` to `RateLimiter` touches 13 classes. **Considered and rejected:** design H (the implementations in the orchestrator, the starters requiring a `RateLimitHook`): starters would no longer start without the application layer, the tests would need a mechanism against a duplicate hook bean, and the hook would hand out a service, which stretches the hook definition; everything in the new module: starters would lose their limits or not start without it; a framework-free library: fails the admission criterion; counters in the orchestrator alone: three consumers are starters, which cannot import it (the orchestrator depends on every starter and none depends on it).

*The contract and the fallback (`platform-commons`).*
- `org.ost.platform.counter`: record `CounterDefinition(@NonNull String name, @NonNull Duration window)`; interface `Counter` (`int count(String key)`, `int increment(String key)` returning the new count, `void clear(String key)`); class `InMemoryCounter(CounterDefinition)`: today's Caffeine behaviour (`expireAfterWrite(window)`, at most 10 000 keys, an `AtomicInteger` per key, window fixed from the first count); `counter.spi.CounterPort` (`Counter counter(@NonNull CounterDefinition definition)`), implemented by the new module in 9.2.
- `org.ost.platform.core`: record `RateLimitDefinition(@NonNull String name, int maxAttempts, @NonNull Duration window)` with `counterDefinition()`; `FailureRateLimiter` is renamed `RateLimiter`: constructor `(RateLimitDefinition, Counter)`, static `of(RateLimitDefinition, ComponentFactory<CounterPort>)` (the port's counter when installed, else `InMemoryCounter`), static `inMemory(RateLimitDefinition)`; `checkAllowed`, `recordFailure`, `recordAttempt`, `clear` keep their signatures and behaviour (`checkAllowed` throws `TooManyAttemptsException(message, window)` when `count(key) >= maxAttempts`).

*The consumers; each keeps today's numbers and gets its fixed name as a constant `RateLimitDefinition` of its own class, never in a shared list.*
- Starters call `RateLimiter.of(definition, counterPortFactory)`: `user-spring-boot-starter` `UserService` (`registration-failures` 5 per 15 min; `registrations`, `registrationProperties.maxPerHour()` per hour); `feedback-spring-boot-starter` `FeedbackService` (`reviews` 10 per day; `replies` 30 per day; the field initialisers move into the constructor); `auth-spring-boot-starter` `OpenEntranceLimitFilter` (`client-registrations`, `limits.registrationsPerHour()` per hour) and `RegisteredClientRepositoryConfig` (`url-client-fetches`, `limits.urlClientFetchesPerMinute()` per minute, passed to `CimdRegisteredClientRepository`; its type becomes `RateLimiter`). Each of the three declares `@Bean @ConditionalOnMissingBean ComponentFactory<CounterPort>` in `UserAutoConfiguration`, `FeedbackAutoConfiguration`, `AuthAutoConfiguration`.
- The orchestrator: new `services/RateLimiterFactory` (`RateLimiter create(@NonNull RateLimitDefinition definition)` calls `RateLimiter.of` with its own `ComponentFactory<CounterPort>`; one port, the two-port limit holds); the bean in `OrchestratorAutoConfiguration`; `ContactRevealService` (`contact-reveals`, 30 per 15 min) uses it.
- `marketplace-app` and `marketplace-rest-api` may not depend on any `*.spi` package (architecture test, generic arguments included), so they use `RateLimiterFactory`: `LoginAttemptLimiter` (`login-failures`, 5 per 15 min), `BasicLoginRateLimitFilter` (`basic-failures`), `ApiWriteRateLimitFilter` (`api-writes`, `ApiWriteLimitProperties`); both filters are built with `new` in `ApiSecurityConfig`, which gets the factory. They import `RateLimiterFactory`, `RateLimiter` and `RateLimitDefinition`, never a `*.spi` class.

*Rules and decisions checked (2026-12-09).* Conforms: one package per domain and the `*Port` suffix (a port that starters call exists: the audit port); the starter layout `config` / `repository` / `services` and `<name>AutoConfiguration`; the repository pattern; own changelog with `remarks` and no foreign key; one hand-written `ComponentFactory` bean per holder; cleanup in every instance without a lock, with a case in `ConcurrentCleanupTest`; one mechanism beside the old limiter and no new library (write-limit decision); failures only (failure-counting decision); deployment neutrality (default stays in memory); migrations in a Job before the application (a new change file is the allowed kind); the race test uses `OverlappingTransactions` and the atomic step is one `INSERT ... ON CONFLICT DO UPDATE ... WHERE attempts < max` without a `SELECT` (lock decision); `TransactionTemplate` inside a starter has a precedent (`AuthorizationServerConfig`); the registration limit stays under the cluster-wide advisory lock `lockRegistrations`; `@NonNull` on public parameters; a class-level Javadoc on every new class and a purpose paragraph on every `*.spi` interface; comments one line, no decision number in comments or markdown. Where the rule file and the shared-kernel decision disagree literally (utilities allowed against "contracts only"), the plan follows the rule file, which is what the code does.

*9.1a, first, one change of behaviour.* `ApiWriteRateLimitFilter` counts only a signed-in caller, decided with `AuthenticationTrustResolver`; test first in the existing `ApiWriteRateLimitFilterTest`: a POST with an `AnonymousAuthenticationToken` in the context is not counted (fails today, counted as `anonymousUser`); change: a static `AuthenticationTrustResolverImpl` and `.filter(authentication -> !TRUST_RESOLVER.isAnonymous(authentication))` in `writingAccount`.

*Steps of 9.1, each compiles and is tested before the next; each needs its own approval; Haiku executes with the exact text given, the main thread verifies each result.*
- **9.1a** as above. **Done 2026-12-09, not committed:** the new test failed on the old filter (`expected: 200`), then all 7 filter tests and the 13 tests of the two REST scenario classes passed.
- **9.1b** the contract and the fallback beside the old class (which stays until 9.1f), new files only. In `platform-commons`: `counter/CounterDefinition`, `counter/Counter` (an interface in the package root, not `*.spi`: only the port is an extension point, so the application and REST adapters never see an `*.spi` type through the limiter), `counter/InMemoryCounter`, `counter/spi/CounterPort` (its Javadoc names no implementation: none exists before 9.2), `core/RateLimitDefinition`, `core/RateLimiter`; `RateLimiter.of` reads the port with `ComponentFactory.findIfAvailable()`. Tests in `integration-tests/.../level1/core/`, because `platform-commons` tests add no Sonar coverage: `InMemoryCounterTest` (an unknown key counts 0 and creates no entry, increments are per key, `clear` forgets one key), `RateLimiterTest` (the five cases of the old test, the port's counter used when installed with the definition's name and window passed, memory when not; no test of a window ending, as the old tests have none and a clock cannot be injected), `RateLimitDefinitionTest` (`counterDefinition()` carries name and window). Haiku, exact code given. **Done 2026-12-09, not committed:** six new classes and three new test classes (12 tests); they could not fail before the classes existed; all 12 new tests, the old `FailureRateLimiterCheckTest` and the 28 architecture tests passed.
- **9.1c** the orchestrator: new `services/RateLimiterFactory` (`@Service`, holds `ComponentFactory<CounterPort>`, `create(RateLimitDefinition)` calls `RateLimiter.of`); the `@Bean @ConditionalOnMissingBean ComponentFactory<CounterPort> counterPortFactory(ObjectProvider<CounterPort> p)` in `OrchestratorAutoConfiguration`, after `contactPortFactory` (the ports are in alphabetical order); `ContactRevealService` gets a written constructor `(RateLimiterFactory, ContactAccessService, EntityExistenceService)` instead of `@RequiredArgsConstructor` because the limiter is built from the factory (`contact-reveals`, 30 per 15 min, as a `RateLimitDefinition` constant of the class). Tests in `marketplace-orchestrator/src/test`: new `RateLimiterFactoryTest` and the factory's own Javadoc, which says only what exists today ("over the counter of the installed `CounterPort`, else over the memory of the instance"; no module is named before 9.2), every new test class with a one-line class Javadoc (without a port the limit works in memory; with a mocked port its counter is used and asked for the definition's name and window), `ContactRevealServiceTest` builds the service over a real factory with an empty port provider. Verify: those two tests, `ArchitectureRulesTest`, `OptionalStarterAbsenceTest`, `ContactScenarioTest`, `ContactMatrixScenarioTest`. Haiku. **Done 2026-12-09, not committed:** `RateLimiterFactory`, its port factory bean and the new constructor of `ContactRevealService`; 2 new tests, the 10 existing `ContactRevealServiceTest` tests unchanged and green, 28 architecture tests, 19 `OptionalStarterAbsenceTest`, 10 `ContactScenarioTest` and 19 `ContactMatrixScenarioTest` passed.
- **9.1d** the three starters (checked against the code and the rules on 2026-12-09, before it is shown). `UserService` (a written constructor already; gets `@NonNull ComponentFactory<CounterPort> counterPorts` as its last parameter; `registerLimiter` becomes `RateLimiter.of(REGISTRATION_FAILURES, counterPorts)` with the constant `new RateLimitDefinition("registration-failures", 5, Duration.ofMinutes(15))` replacing `MAX_REGISTER_ATTEMPTS`; `registrationLimiter` becomes `RateLimiter.of(new RateLimitDefinition("registrations", registrationProperties.maxPerHour(), Duration.ofHours(1)), counterPorts)`; `register` is untouched, so the check under `lockRegistrations` stays as it is). `FeedbackService` loses `@RequiredArgsConstructor` for a written constructor `(FeedbackRepository, ComponentFactory<UserPort>, ComponentFactory<CounterPort>)`, because the limiters are built from the factory (`REVIEWS` = `reviews`, 10 per day; `REPLIES` = `replies`, 30 per day; the constants `MAX_FEEDBACK_PER_DAY` and `MAX_COMMENTS_PER_DAY` are used nowhere else). `OpenEntranceLimitFilter` gets a third constructor parameter and builds `client-registrations` (`limits.registrationsPerHour()` per hour); `AuthorizationServerConfig` passes the factory to the filter, so its `SecurityFilterChain` bean method gets the parameter. `RegisteredClientRepositoryConfig.registeredClientRepository` gets the parameter and builds `url-client-fetches` with `RateLimiter.of`; `CimdRegisteredClientRepository` changes only the type of its limiter (`FailureRateLimiter` to `RateLimiter`, constructor and field). Each of `UserAutoConfiguration`, `FeedbackAutoConfiguration` and `AuthAutoConfiguration` declares `@Bean @ConditionalOnMissingBean ComponentFactory<CounterPort> counterPortFactory(ObjectProvider<CounterPort> p)` (`AuthAutoConfiguration` imports both auth configs, so it serves them; no test imports those two configs on its own). New `integration-tests/.../support/CounterPorts` with `static ComponentFactory<CounterPort> none()` (a factory over an empty bean factory) so the tests do not repeat it. Tests adjusted: `UserServiceTest` (three `new UserService(...)` calls), `FeedbackServiceAuthorLookupTest` (one), `CimdRegisteredClientRepositoryTest` (the helper `limitedRepository` builds `RateLimiter.inMemory(new RateLimitDefinition("test-fetches", n, Duration.ofMinutes(1)))`). Verify: those three tests, `UserRegistrationRaceTest`, `FeedbackServiceTest`, `AuthorizationServerLimitsTest`, `OptionalStarterAbsenceTest`, `ArchitectureRulesTest`. Haiku. **Done 2026-12-09, not committed:** the three starters and their factory beans, the helper `CounterPorts`; 116 integration tests of the seven classes (18 `UserServiceTest`, 55 `FeedbackServiceTest`, 17 `CimdRegisteredClientRepositoryTest`, 4 `AuthorizationServerLimitsTest`, 19 `OptionalStarterAbsenceTest` and others) and 29 architecture tests passed, expectations unchanged.
- **9.1e** application and REST: `LoginAttemptLimiter`, `BasicLoginRateLimitFilter`, `ApiWriteRateLimitFilter`, `ApiSecurityConfig`; `LoginAttemptLimiterTest`, `SubjectAuthenticationProviderTest`, `BasicLoginRateLimitFilterTest`, `ApiWriteRateLimitFilterTest` adjusted (checked against the code and the rules on 2026-12-09, before it is shown). Details: `LoginAttemptLimiter` gets a written constructor `(@NonNull RateLimiterFactory)` and the definition `login-failures` built from its constant `MAX_LOGIN_ATTEMPTS`; `BasicLoginRateLimitFilter` gets a constructor and `basic-failures` built from its constants `MAX_FAILURES` and `WINDOW_MINUTES` (so its `{@value}` Javadoc stays true); `ApiWriteRateLimitFilter` builds `api-writes` from `ApiWriteLimitProperties`; `ApiSecurityConfig` gets the field `RateLimiterFactory` (its `@RequiredArgsConstructor` injects it; no test builds it by hand). Tests build the factory without a port through one package-private helper `InMemoryRateLimiters` per module, placed in the package of the two tests that use it (`marketplace-app/.../services/auth`, `marketplace-rest-api/.../config`), not in `fixture`, which holds the ArchUnit fixtures. Verify: the four tests, `ArchitectureRulesTest`, `ApiAuthenticationChainScenarioTest`, `OptionalStarterAbsenceTest`. Haiku. **Done 2026-12-09, not committed:** the last three limiters and the two test helpers; 5 `LoginAttemptLimiterTest`, 6 `SubjectAuthenticationProviderTest`, 7 `ApiWriteRateLimitFilterTest`, 8 `BasicLoginRateLimitFilterTest`, 28 architecture tests, 12 `ApiAuthenticationChainScenarioTest` and 19 `OptionalStarterAbsenceTest` passed, expectations unchanged. Only `FailureRateLimiter` itself and its two tests still name the old class in Java; `.claude/rules/marketplace-app.md` still says the sign-in and registration limiters use an in-memory Caffeine cache (for 9.1f).
- **9.1f** (checked against the code, the rules and the recorded decisions on 2026-12-09, before it is shown) `FailureRateLimiter` and its two tests are deleted, not renamed: `RateLimiterTest` repeats the five cases of `FailureRateLimiterTest` (message and retry-after window included) and adds `recordAttempt`, and `InMemoryCounterTest` holds the no-entry case of `FailureRateLimiterCheckTest`. Documents corrected: `.claude/rules/feedback-spring-boot-starter.md` (the class name; the alias remark goes), `.claude/rules/marketplace-app.md` (worded so that it stays true once a counter port is installed: counted through `RateLimiterFactory`, in memory unless a counter port is installed), `.claude/rules/marketplace-orchestrator.md` (new `RateLimiterFactory` bullet), the `platform-commons` README (new `counter.*` bullet, `RateLimiter` and `RateLimitDefinition` under `core.*`, Caffeine now for `InMemoryCounter`, and its intro sentence "No business logic lives here" widened to name the few small utilities several modules share, as the rules file of `platform-commons` allows), the `integration-tests` README (the removed row, three new test rows, one `support/CounterPorts` row), the `Decision` and `Rejected alternatives` of the write-limit record and the `Context` of the failure-counting record in `marketplace-app/DECISIONS.md` (name drift only; Haiku edits the names, the main thread confirms each record against the code and stamps `Verified`, then regenerates the ADR index), item 10 of `improvement-268` (the class name). Left alone on purpose: `improvement-142` (a description of an old state), `backlog/completed/**`, generated reports; the architecture map is regenerated by the sync-docs step. Then `/sync-docs task improvement-261`, the full unit and integration run and the full CI, each with its own approval. **Done 2026-12-09, not committed:** the old class and its two tests are deleted, the listed documents are corrected; in the write-limit record the word "shared" is dropped (it would now read as shared between instances); the two-chain record named the old class too (found by the executor, fixed by the main thread); the three records carry `Verified: 2026-12-09` after the lines about limits, chains and sign-in pages were checked against the code. Compile of the whole reactor, 8 `RateLimiterTest`, 3 `InMemoryCounterTest`, 1 `RateLimitDefinitionTest` and 28 architecture tests passed; no current document names the old class any more.
- After each of a to f: the tests of the touched modules; after f: all unit and integration tests, the architecture tests, then the full CI.

*Later steps affected.* 9.2b: the refusal to start when `marketplace.rate-limit.shared` is `true` and no `CounterPort` exists sits in the orchestrator's configuration (the layer that assembles the limiters); `CounterPortImpl` delegates to one service method, the SQL lives in a repository, the cleanup uses `CleanupProperties` and a `SchedulingConfigurer`. 9.5: the write-limit and failure-counting decisions are changed in place with a `History` line; the shared-kernel decision gets its drifted sentence corrected and `Verified` stamped.

**Decided in grooming (2026-12-08):** all ten limits move to the new module; the setting stays; limits configurable by an administrator are investigated below. The module is named `counter-spring-boot-starter`. The administrator's page is a task of its own, [improvement-270](improvement-270-an-administrator-configures-the-rate-limits-on-a-page.md). **Open:** measuring the added database write per REST write.

**Not in this phase:** a sliding window (an edge can still let up to twice the budget through); making the sign-in check and its count one step; the assistant's own limit (improvement-262, which takes a new name on the same counter).

### Decoupling check (2026-12-08, before phase 9)

**Holds:** every starter depends on `platform-commons` and the two libraries only; `marketplace-orchestrator` takes the starters with runtime scope; no production module refers to a class of a starter implementation (`integration-tests` does, as allowed); no split package; no foreign key and no SQL across modules (25 tables; the adapters hold no SQL); Maven bans and the architecture tests passed (41 tests).

**Couplings the compiler does not see, from this task:**
1. `marketplace-app` repeats the sign-in server's addresses that `auth-spring-boot-starter` also holds or relies on: `/oauth2/consent`, `/login` (both modules), `/oauth2/authorize` (twice in the application, one added in 7.2c), `/oauth2/jwks`. A change on one side breaks the other at run time only.
2. The scope `marketplace.own` is a literal in `auth`, `marketplace-app`, `marketplace-rest-api` and `marketplace-mcp`. The first three can share a constant in `platform-commons`; `marketplace-mcp` may depend on no project module, so its copy stays.
3. The tool texts of `marketplace-mcp` (7.1a) restate what a pass may do, which the REST chain and `AuthorizationService` decide; no test ties them together.
4. `marketplace-mcp` copies the REST pass rules (recorded in ADR-092, deliberate).

**Fixed (2026-12-08).** 1 and 2: `AuthServerAddresses` and `AuthServerScopes` in `platform-commons` (Haiku agent); the sign-in server sets its addresses from them; the copy in `marketplace-mcp` stays. 3: `McpToolRightsTest` holds the 15 tools whose text says a pass is refused to that, with an administrator's pass and key; the "only what is your own" texts are not covered. 4 stays. CI `ci-20261208T102857Z-389001-2874516327`: unit 1383, integration 1560, e2e 82 of 82, API flows 155 and 1 skipped, quality gate PASSED, 0 issues.

### Limits an administrator configures

Investigated on 2026-12-08; the owner chose a task of its own: [improvement-270](improvement-270-an-administrator-configures-the-rate-limits-on-a-page.md). Phase 9 only prepares it (the declaration of each limit).

### 8.F review of the work after phase 6a (2026-12-08, range `09d56ce7..65ed3256`), nothing fixed yet

**`/code-review` (high effort, no verification pass):** (1) `RefusedSignInViewResolver` logs the raw `client_id` of an anonymous request: forged log lines, unbounded length; (2) the e2e stage can hand back an older `app.log` or none when it fails early; (3) the refused page ignores `ui_locales` and `lang`; (4) a request with no scope looks a URL client up twice; (5) the tests of `WebChatScenarioTest` depend on the first one.

**`/deep-review` A (auth, platform-commons, REST; verified):** `AuthServerProperties.internalBaseUrl` is read by nothing in the starter. **B (application, scripts; confirmed, needs judgment):** the `@ConditionalOnProperty` switch of the sign-in pages is written three times; the header of `scripts/ci/run.sh` says a failed copy of two metrics files fails the sync, and it does not.

**`/deep-review` C (MCP): INCOMPLETE, no result.** Seven candidates handed back unverified: paged-result sentence repeated six times; media rule sentence repeated three times; hand-built error result in `uploadAdvertisementMedia`; missing visibility sentence of `getAdvertisementHistorySnapshot` and `getUserHistorySnapshot`; the three own-content refusals not stated for review and flag tools; the edit window not stated for `deleteFeedbackReply`.

**Verification (2026-12-08, three read-only agents).** All confirmed by reading code and bytecode, nothing run.
- **New, security:** `OpenEntranceLimitFilter` charges only authorize and token requests with a `client_id` parameter. A URL client id in a `Basic` header, or posted to `/oauth2/revoke` or `/oauth2/introspect`, is still looked up and its document fetched: an anonymous caller can start unlimited outbound fetches and keep the 8 fetch permits busy. A failed fetch is not remembered, and a request with no scope looks the client up 2 or 3 times.
- Log forging in `RefusedSignInViewResolver`: confirmed (the pattern escapes nothing, CR and LF pass the firewall; a POST allows up to the form limit).
- Language: the refused page ignores `ui_locales` and `lang`; by the bytecode the consent page normally ignores them too (to be shown by a test).
- Stale `app.log`: confirmed when `ci-pw-runner` is absent or the e2e stage is off; `run.log` and the report share it.
- MCP texts: missing visibility sentence of the advertisement, user and **my-settings** snapshot tools; the three own-content refusals; the edit window of `deleteFeedbackReply`; a hidden review or reply cannot be edited or deleted and neither MCP nor REST says so; "404 when unknown" holds only for privileged callers (others get 403).
- MCP duplication: paged-result sentence (six times, older than this task), media rule (three times), a hand-built error twice (needs a new `ToolResults.error(String)`).
- `WebChatScenarioTest` 3 and 4 need no state of test 1; 2 does (the restart).

**Fix plan, in this order** (approved 2026-12-08; F1b awaits approval).
- **F1, security:** the open-entrance limit covers every endpoint that authenticates a client, the `Basic` header included; an unreachable document is remembered briefly and the stored client still serves. A `null` in `redirect_uris` of a URL client's document refuses the client instead of answering 500. Tests show the bypass and the `null` first. Executor: main thread. `/security-review` after.
  - **Done 2026-12-08** (not committed): tests failed first, then 152 sign-in tests and 13 client repository tests passed; full CI not run. `/security-review`: no HIGH or MEDIUM; four smaller defects, two of them made by this fix (a `Basic` header such as `Kzp4` answers 500 on every endpoint of the server; a wait for a pooled connection is remembered as unreachable), two older (the consent page fetches without being counted; a document `null` answers 500).
- **F1b, the limit moves to the fetch** (approved and done 2026-12-08, not committed; 167 sign-in tests passed; the new tests of the `null` document, the consent page and the connection pool were seen failing without their fixes, the first pool test passed without it and was replaced). Root cause: the filter guesses from the shape of a request what will cause a fetch, while every fetch happens in one place, `CimdRegisteredClientRepository`.
  - `auth-spring-boot-starter/.../server/cimd/CimdRegisteredClientRepository.java`: each real fetch (inside the cache loader) is charged to the caller's address; over the limit a client with a stored copy is served from it and an unknown one is refused with 429. The address comes from `RequestContextHolder` (precedent: `CurrentUserMemo`), handed to the constructor by `RegisteredClientRepositoryConfig` as a `Supplier<String>`.
  - `.../server/limits/OpenEntranceLimitFilter.java`: keeps the registration limit and the 429 answer; the parameter and `Basic` reading go.
  - `.../server/services/SignInClientService.java`: the pending authorization by `state` and user first, then `findById`; the consent page fetches nothing.
  - `.../server/cimd/CimdDocumentFetcher.java`: connections per host equal `MAX_CONCURRENT_FETCHES`. `.../server/cimd/CimdClientResolver.java`: a `null` document is refused. Both Haiku, with their tests.
  - `.../server/config/AuthLimitProperties.java`: `urlClientRequestsPerMinute` becomes `urlClientFetchesPerMinute`, 60 as before. `.claude/rules/auth-spring-boot-starter.md` says the new rule.
  - Replaces the design of step 3a.2 (count at the endpoints). ADR-026 (marketplace-app) concerns the sign-in and registration limiters only. Phase 9 moves this counter with the others.
  - To prove by tests first: the address is available where the fetch happens, and the refusal reaches the filter as 429, not 500. If not, stop and report.
  - Then `/security-review` of these changes. **Result 2026-12-08:** one MEDIUM, made by F1b: over the limit the stored copy of a withdrawn or refused URL client is served, and the caller decides when it is over its limit. Not executed, read from the code.
- **F1c, a withdrawn client stays withdrawn** (approved and done 2026-12-08, not committed; the three tests of the finding failed on the code before the fix, which also confirms the finding; then 170 sign-in tests passed; no review of F1c yet). Root cause: a refusal lives only in a 60 s memory entry, the stored copy knows nothing about it.
  - `CimdRegisteredClientRepository`: over the limit the `TooManyAttemptsException` is passed on (429), never the stored copy.
  - On a gone or invalid document the stored client, if any, is saved with a client setting marking it withdrawn; no stored-copy fallback (busy, unreachable) returns a marked client; the next successful read saves the client without the mark. `findById` is unchanged, existing authorizations still read.
  - Tests first: over the limit a known client is refused; after a 404 and then a 503 a restarted repository refuses the client; a document that is back serves again. The rules file says the new behaviour.
- **F2:** the refused page's log value is cleaned of control characters and cut. Haiku. **Done 2026-12-08, not committed:** control, format and line-separator characters become `_`, the value is cut at 200; the two tests of it failed on the code before, then all 7 tests of the class passed.
- **F3:** the refused and consent pages keep the language the sign-in request asked for; a test shows the consent case first. Main thread. **Done 2026-12-08, not committed**, as planned: the two browser checks failed on the code before the fix (refused and consent pages English), after it the 16 sign-in browser tests, the sign-in page unit tests and `SignInClientPortImplTest` passed. **Plan:**
  - Cause, read from the code: the language is read from the saved request, which is gone by the time of the consent page; the refused page is drawn on `/error`, which the language resolver does not treat as a sign-in page.
  - Test first: a browser test in `playwright/e2e/02-marketplace-authentication-flow.spec.js` asks with `ui_locales=uk` in an English browser and expects the Ukrainian consent page and refused page; run on the isolated CI stack before the fix, to fail.
  - Consent: the language comes from the pending authorization itself (`ui_locales` among its stored request parameters), not from the session, so two tabs do not mix. `SignInClientDto` gets a nullable `uiLocales`, `SignInClientService.describe` fills it, `AuthPagesController.consent` hands it to `AuthPageLocaleResolver` as a request attribute.
  - Refused page: the resolver also treats the error dispatch of `/oauth2/authorize` as a sign-in page and reads that request's own `ui_locales`.
  - Order of choice: the request's own language (those two), saved request, `lang`, `Accept-Language`, platform default. Only supported languages are taken, as today.
  - Tests with it: `AuthPageLocaleResolverTest`, `AuthPagesControllerTest`, `SignInClientPortImplTest`.
- **F4:** the CI clears the old logs at the start of a run, writes `app.log` without the Playwright container, removes the host copy before the sync; `sync_source_into` returns the failure of its `mkdir`. Haiku.
  - **Done 2026-12-08, not committed**; the diff and the shell syntax are checked and the workflow file validates, but no CI run has exercised it yet. **Detail:** `scripts/ci/dagu/ci.yaml`, `build` step: empties `playwright`, `playwright-log` and `sonar` of the reports volume through a throwaway `alpine` container; `e2e` teardown writes `app.log` into the volume the same way. `scripts/ci/run.sh`, `sync_artifacts`: removes the host `scripts/logs/playwright/app.log` before the copy. `scripts/utils/sync-source.sh`: a failed `mkdir` prints an error and returns 1. Headers say what changed. Checked by the full CI at the end.
- **F5:** the MCP and REST texts say the rules above; the three repeats move to `ToolDescriptions` and `ToolResults`. Haiku.
  - **Done 2026-12-08, not committed:** the new MCP test failed without the 403 change, then 1390 unit and 1576 integration tests passed. **Detail (checked against the code):** Facts: `AuditQueryService.getSnapshotContent` refuses a non-privileged caller **before** looking the snapshot up, so such a caller gets 403 for a non-existing one too, and 404 reaches only administrators and moderators (all snapshot texts of MCP and REST say otherwise). An unknown advertisement is 404 for everyone (`AdvertisementMediaService` looks it up first), so the media texts are right. `ToolResults` drops the server's message on 403 and talks about sign-in passes, which misleads on "cannot review/flag your own" (new, found while preparing).
    - `ToolDescriptions`: `SNAPSHOT_VISIBILITY` = `SIGNED_IN` + "Administrators and moderators calling with an API key can read any snapshot and get HTTP 404 for one the history does not have. Other callers can read only the snapshots in their own visible history; for any other, a non-existing one included, they get HTTP 403. " New: `PAGED_RESULT` = "The result has items, totalCount, page, returned, hasMore and nextPage; when hasMore is true call again with page = nextPage to continue. "; `HIDDEN_IS_FROZEN` = "A hidden review or reply cannot be changed or deleted (HTTP 409). "; `MEDIA_WRITERS` = the media permission sentence + `OWN_OR_ROLE`.
    - Five snapshot tools (advertisement, user, my settings, provider profile, taxon): use `SNAPSHOT_VISIBILITY`, their own 403/404 or "answers an error" sentences leave. Six paged tools use `PAGED_RESULT`; three media tools use `MEDIA_WRITERS`.
    - `FeedbackTools`: `createProviderProfileFeedback` says own profile 403, second review 409, 10 a day 429; `flagFeedback`/`flagFeedbackReply` say own content 403, already hidden 409; `updateFeedback`, `updateFeedbackReply`, `deleteFeedbackReply` use `HIDDEN_IS_FROZEN`; `deleteFeedbackReply` says only within the edit window, 409 afterwards.
    - `ToolResults`: new `error(String)` replaces the two hand-built results of `AdvertisementMediaTools`; the 403 text ends with "Server message: ..." when the answer carries one.
    - `ActivityHistorySupport.SNAPSHOT_REFUSALS` = "Administrators and moderators get 404 for a snapshot the history does not have; anyone else gets 403 for every snapshot outside their own visible history, a non-existing one included." replaces the "403 when ... 404 when unknown" words in the ten snapshot and restore descriptions of the four controllers.
    - `FeedbackApiController`: update and delete operations say a hidden one is refused, with `ApiResponse` 409 (hidden or window closed) and, for the reply ones, 403; the two flag operations get 409 (already hidden).
    - Tests: first, in `McpToolRightsTest`, reviewing one's own profile answers 403 carrying the server's message (fails today); and in `AdvertisementMatrixScenarioTest`, a non-privileged caller gets 403 for a non-existing snapshot (pins the fact the texts state, passes today). Then the MCP and REST test sets.
- **F6:** one composed annotation for the sign-in pages' switch; `internalBaseUrl` leaves `AuthServerProperties`; the `scripts/ci/run.sh` header says what it does; tests 3 and 4 of `WebChatScenarioTest` stand alone. Haiku.
  - **Applied 2026-12-08, not committed.** Web chat tests 3 and 4 failed without test 1 before and pass now; 1576 integration tests passed; one unit test failed (`UiLocaleHookImplTest.insideAUiThread_returnsTheUiProvidersLocale`): it held its `UI` only through Vaadin's weak reference; reproduced with a forced cleanup, fixed by keeping the object in the test, then all unit tests passed. Two faults of the first pass fixed: a CI line that `sh` could not run, a lost space in a tool text. **Detail:**
    - Switch (rechecked at the owner's request): the property condition is written four times (the starter's `ConditionalOnAuthorizationServer` and three classes of the application). `platform-commons` `core` gets only a name, `AuthServerSwitch.ENABLED_PROPERTY = "marketplace.auth.server.enabled"` (not "Settings": Spring's `AuthorizationServerSettings` is used beside it). The starter's annotation uses it; a new `org.ost.marketplace.ui.auth.ConditionalOnSignInPages` uses it and replaces the three copies (in `ui.auth`, not `config.auth`: no main class of `ui` imports `config` today, while `config.auth` already imports `ui.auth`). Rejected: the annotation in `platform-commons` (a first Spring condition in the shared kernel). Conditions unchanged; `.claude/rules/marketplace-app.md` names it under `ui/auth`. New `ConditionalOnSignInPagesTest` (true, false, absent).
    - `internalBaseUrl`: leaves `AuthServerProperties` with its default; `AuthServerPropertiesTest` and `AuthServerTestFixtures` drop the argument and its assertions; `marketplace-mcp/README.md` stops saying the sign-in server reads it. The setting `marketplace.auth.internal-base-url` itself stays: the site, REST and MCP read it.
    - `scripts/ci/run.sh`: the code is right (the two metrics files exist only when their stage ran), the header is wrong: the two files move out of the list whose failed copy fails the sync, and are named best-effort.
    - `WebChatScenarioTest`: tests 3 and 4 register and sign in their own user; the static `signedInUserId`/`signedInSubject` leave. Test 2 keeps depending on test 1 (it is the restart). First shown: tests 3 and 4 fail when run without test 1.
    - **Found by rechecking F3 to F5 (my own work), same step:**
      - `ui_locales` is a literal in three classes of two modules, the third added by F3: `platform-commons` `core` `AuthServerParameters.UI_LOCALES`, used by `SignInClientService`, `SiteAuthorizationRequestResolver`, `AuthPageLocaleResolver`.
      - F3 copied the "refused authorize request" check: one package method `RefusedSignInViewResolver.isOfAuthorizeRequest(request)`, used by both; the cast of an `Object` in `AuthPageLocaleResolver.resolveLocale` goes away.
      - Comments against the comment rules: `SignInClientDto` Javadoc becomes one line; the comment above `callerAddress` in `RegisteredClientRepositoryConfig` says what the method returns.
      - `scripts/ci/dagu/ci.yaml` `build` step pulls `alpine` through `docker_pull_missing_retry` before F4's containers need it.
      - `createProviderProfileFeedback` of MCP says a daily limit applies (HTTP 429), without the number: phase 9 and improvement-270 make limits changeable.
    - Verify: all unit and integration tests; CI at the end covers the script.
- **F7:** a deleted account's session at the sign-in server must not sign anyone in. Test first. Main thread. **Done 2026-12-08, not committed:** the browser test failed on the code before the fix (the log said "No account is linked to this subject"), after it all 17 sign-in browser tests and all unit tests passed. **Plan:**
  - Cause, reproduced: a person signed in at the sign-in server only (the consent page of an assistant, no site session) keeps that session after the account is deleted. The server still treats it as signed in: "Log In" on the site fails silently each time, and another client's sign-in goes on without a password. `InactiveAccountSessionFilter` guards the site session only.
  - Fix at the source, the same pattern as that filter: new `marketplace-app` `config/auth/InactiveAccountServerSessionFilter` removes the session attribute `AuthServerSessionKeys.CONTEXT_KEY` when its subject no longer resolves (`ActorIdentityService.findActorId`, then `ActorLookupService.findActiveById`, as `SiteOidcUserService` does). Registered in `AuthServerLoginConfig` for `AuthServerAddresses.AUTHORIZE` and `CONSENT_PAGE` only, just before Spring Security; no bean of its own; no change in the starter, which knows no accounts.
  - Changed from the first idea (end the session after the failed site sign-in): that removes the symptom on the site only, after a first silent failure.
  - Tests: first a browser step in `02-marketplace-authentication-flow`: sign in on the way to a client's consent page, an administrator deletes the account, "Log In" on the site must show the password form (fails today); a unit test of the filter (deleted account: attribute removed; active account: kept; no session: no lookup; other address: skipped). `.claude/rules/marketplace-app.md` names the filter.
- Verify all with the full CI. **Run 2026-12-08, `ci-20261208T172002Z-581426-2999123085`:** every stage passed; unit 1398, integration 1576, e2e 81 passed and 2 flaky, API flows 155 passed and 1 skipped, quality gate PASSED with 0 issues. The two flaky tests (`03-marketplace-promotion-flow` `:244` and `:407`) were in flight when the machine stood still from 17:28:55 to 22:48:56 (application log), and passed on retry; none of the 127 earlier kept e2e logs had them fail.

**8.E documentation check (`/sync-docs task improvement-261`, done 2026-12-09, not committed; the corrections were approved and applied, then unit 1398, integration 1576, lint, shellcheck, manifest check and the map regeneration passed).** 25 commits and the uncommitted changes name the task: 354 files, 346 present, 8 deleted (no current document names a deleted class except dated History lines of decision records). Eight read-only Haiku audits wrote 49 non-valid lines; each was checked against the code.
- **To correct (documents):** `auth-spring-boot-starter/README.md` limits bullet (the filter counts only registrations; fetches are counted where they happen; a withdrawn client stays withdrawn) and consent-data bullet (also the host of a URL client id and the requested languages); the same consent sentence in `.claude/rules/auth-spring-boot-starter.md`; `CimdStubServer` in `.claude/rules/integration-tests.md`; rows for the tests of this task (`CimdClientResolverTest`, `CimdDocumentFetcherTest`, `CimdRegisteredClientRepositoryTest`, `SignInClientPortImplTest`, `AuthServerPropertiesTest`, `WebChatScenarioTest`, `AuthorizationServerLimitsTest`, `McpToolRightsTest`) in `integration-tests/README.md`; `config/auth` and `ui/auth` rows of `marketplace-app/README.md`; `AuthServerSwitch` and `AuthServerParameters` in `platform-commons/README.md`.
- **To correct (comments and headers):** Javadoc of `AuthorizationServerCleanupService`, `AuthContextService`, `LoginAttemptLimiterTest`, `AuthorizationServiceTest`, `UserDeleteServiceTest`; the comment above `assertForbidden` in `DelegatedPassRightsTest`; the `<description>` of `auth-spring-boot-starter/pom.xml`; the placement of one comment in `application-dev.yml`; the three multi-line Javadocs (`TaxonApiController` twice, `RestApiAuthProperties`) and the two-line comment in `integration-tests/pom.xml` become one line; `build.sh` (`build-info.txt` is written to `$LOGS_DIR`), `clean.bat` (`--integration` also empties `scripts\logs\integration-tests`), `.env` (PROJECT_LABEL is read by `project-label.sh`), `.gitattributes` (a one-line comment per group), `sync-source.sh` (history sentence out, per-function block in), `session-id.sh` (per-function block), and the five-field function blocks of `auth.flow.js`, `entity-activity.flow.js`, `signup.flow.js` and `createMcpClient`.
- **Checked and rejected:** `scripts/ci/DECISIONS.md:139` (the copy of `adr-index.md` exists, `run.sh:200`); the two index columns of the changelog (the attribute is not valid there); `run-local.bat` default run (the default profile is dev, nothing contradicts it).
- **Old violations, fixed at the owner's request ("if it is easy, fix the old ones too"):** the multi-line comment blocks of `build.sh`, `clean.bat`, `build-and-test/run.sh` and `collect-code.bat` (each is one line now; `build.sh` also had a header line naming `$REPORTS_DIR/logs/` for `$LOGS_DIR`); the long `Description` of `scripts/k8s/run.sh`, `kustomization.yaml` and the specs 02 and 07 (detail moved to `Outputs`, a `Checks` list and a `Timeouts` line; the `kustomization.yaml` words "Tomcat session metrics" now name the real setting); the pointers to `DECISIONS.md` in `build-and-test/run.sh` and `sonar/run.sh` (now the index); the standalone Neon command of `docker-compose.app.yml` (its `depends_on` block must be deleted first); the `.gitignore` comment (the three other outputs of `collect-code.bat` are ignored now); a test title of spec 02 that named an actor id the test does not check; the `Outputs` line of spec 02 (it also registers OAuth clients and deletes an account).
- **Left, found by the same sweep:** other multi-line comments may remain in scripts outside this task's files; `ensure-sonar-token.sh` and the other utils were not swept line by line.
- **Not covered by the audits:** 23 integration test files (bodies not read), 12 MCP tool classes (the tool descriptions were sampled; the snapshot and feedback ones were checked by hand in F5), 4 resource files of the application, 17 infrastructure files (script bodies), the four large decision files (term search only).

**From external review notes (2026-12-08, read from the code):** F1, F4 and F7 above carry three of them; `ApiWriteRateLimitFilter` relies on the filter order to leave anonymous requests out (**into step 9.1**); the edit button of the user grid shows to a person who cannot edit (**to check first** whether it is a moderator's only way to view an account). Already tracked in improvement-268: the compose build context (item 1) and old settings snapshots (item 9); its item 10 is closed by phase 9. Not changed: change sets edited in place before production (the project's practice), a renamed category keeping its row's place (recorded).

## Related

- [improvement-257](../completed/tasks/improvement-257-mcp-tool-layer-duplicates-the-rest-api-find-the-simplest-way-to-remove-it.md): the web-chat scenario. Its sign-in decisions 5 to 8 are handled here.
- [improvement-262](improvement-262-assistant-created-content-is-limited-marked-and-reviewable-spam-and-abuse-protection.md): needs the client identity and the restricted rights of the pass; blocked on this task.
- [improvement-259](improvement-259-generic-openapi-mcp-engine-no-per-operation-code-serves-several-rest-apis.md) and [improvement-260](improvement-260-rest-api-describes-itself-completely-and-writes-its-catalog-file-at-build.md): the tool-layer and REST description lines that run next to this task.
- [improvement-258](improvement-258-mcp-prompts-and-resources-carry-the-site-filters-and-the-creation-checklists-pilot.md): which actions the assistant sees, and "Testing locally" with Claude Code.
- [improvement-100](improvement-100-forgot-password-flow-missing.md): password recovery; social login and e-mail infrastructure come later and touch it.
- [`.claude/rules/marketplace-mcp.md`](../../.claude/rules/marketplace-mcp.md), [`.claude/rules/marketplace-rest-api.md`](../../.claude/rules/marketplace-rest-api.md), [`.claude/rules/marketplace-app.md`](../../.claude/rules/marketplace-app.md), [`.claude/rules/auth-spring-boot-starter.md`](../../.claude/rules/auth-spring-boot-starter.md).

## Operational notes
- token_cost_review: 2434650
- token_cost_research: 918355
- token_cost_verification: n/a
- review_signal_ratio: n/a
- context_loading_task_type: Architectural change
- context_loading_consulted: yes
- context_loading_matched: yes
- flows_situation: phase gate: review, documentation sync, map check, full CI
- flows_chosen: /code-review, /sync-docs, /check-architecture-map, scripts/ci.sh
- flows_matched: yes
- haiku_decomposition_used: yes
- haiku_decomposition_dispatch_count: 21
- haiku_decomposition_rework_needed: 4 / 21
- adrs_referenced: ADR-078 (marketplace-app), ADR-087 (marketplace-app), ADR-088 (marketplace-app), ADR-092 (marketplace-app), ADR-105 (marketplace-app), ADR-003 (platform-commons), ADR-016 (marketplace-app), ADR-070 (marketplace-app), ADR-001 (platform-commons), ADR-026 (platform-commons), ADR-091 (marketplace-app), ADR-071 (marketplace-app), ADR-090 (marketplace-app)

### Agent calls
- deep research of the sign-in design and the plan | subagent_type=deep-researcher | tokens=253236 | tool_uses=108 | duration_s=5902 | mode=background | batch=solo
- facts about the API key starter (read only) | subagent_type=general-purpose (haiku) | tokens=93307 | tool_uses=10 | duration_s=92 | mode=background | batch=readers
- facts about the site's sign-in (read only) | subagent_type=general-purpose (haiku) | tokens=123513 | tool_uses=21 | duration_s=221 | mode=background | batch=readers
- facts about the authorization rules (read only) | subagent_type=general-purpose (haiku) | tokens=127599 | tool_uses=20 | duration_s=217 | mode=background | batch=readers
- web check of four open points | subagent_type=general-purpose (sonnet) | tokens=88395 | tool_uses=40 | duration_s=371 | mode=background | batch=readers
- machine plan rewrite against the code | subagent_type=general-purpose (fable) | tokens=232305 | tool_uses=36 | duration_s=697 | mode=background | batch=solo
- step 1.2 documentation of the rename | subagent_type=general-purpose (haiku) | tokens=79281 | tool_uses=21 | duration_s=78 | mode=background | batch=solo
- phase 1 gate code review | subagent_type=code-review (forked skill) | tokens=175004 | tool_uses=26 | duration_s=140 | mode=background | batch=solo
- phase 1 review fixes (changed nothing, asked for approval) | subagent_type=general-purpose (haiku) | tokens=87836 | tool_uses=4 | duration_s=34 | mode=background | batch=solo
- phase 1 review fixes, retry | subagent_type=general-purpose (haiku) | tokens=82492 | tool_uses=9 | duration_s=114 | mode=background | batch=solo
- sync-docs check: ApiKeyPort | subagent_type=general-purpose (haiku) | tokens=103414 | tool_uses=10 | duration_s=96 | mode=background | batch=sync-docs
- sync-docs check: architecture test | subagent_type=general-purpose (haiku) | tokens=105253 | tool_uses=7 | duration_s=117 | mode=background | batch=sync-docs
- sync-docs check: orchestrator | subagent_type=general-purpose (haiku) | tokens=99803 | tool_uses=10 | duration_s=113 | mode=background | batch=sync-docs
- sync-docs check: integration-tests | subagent_type=general-purpose (haiku) | tokens=144298 | tool_uses=21 | duration_s=186 | mode=background | batch=sync-docs
- sync-docs check: auth starter | subagent_type=general-purpose (haiku) | tokens=99186 | tool_uses=8 | duration_s=137 | mode=background | batch=sync-docs
- sync-docs check: build and tooling | subagent_type=general-purpose (haiku) | tokens=203873 | tool_uses=28 | duration_s=290 | mode=background | batch=sync-docs
- phase 2 gate code review | subagent_type=code-review (forked skill) | tokens=197520 | tool_uses=27 | duration_s=245 | mode=background | batch=phase2-review
- phase 2 gate deep review (orchestrator only; its subagents are not counted) | subagent_type=deep-review-orchestrator | tokens=147741 | tool_uses=36 | duration_s=3578 | mode=background | batch=phase2-review
- phase 2 documentation corrections | subagent_type=general-purpose (haiku) | tokens=124905 | tool_uses=37 | duration_s=156 | mode=background | batch=solo
- step 2.4 code and tests | subagent_type=general-purpose (sonnet) | tokens=259447 | tool_uses=49 | duration_s=1500 | mode=background | batch=solo
- sync-docs check: rest-api (phase 2) | subagent_type=general-purpose (haiku) | tokens=122889 | tool_uses=27 | duration_s=191 | mode=background | batch=sync-docs-2
- sync-docs check: user and platform (phase 2) | subagent_type=general-purpose (haiku) | tokens=148113 | tool_uses=16 | duration_s=220 | mode=background | batch=sync-docs-2
- sync-docs check: app and orchestrator (phase 2) | subagent_type=general-purpose (haiku) | tokens=132580 | tool_uses=23 | duration_s=231 | mode=background | batch=sync-docs-2
- sync-docs check: tests and tooling (phase 2) | subagent_type=general-purpose (haiku) | tokens=159351 | tool_uses=26 | duration_s=232 | mode=background | batch=sync-docs-2
- phase 5 gate code review | subagent_type=code-review (forked skill) | tokens=161951 | tool_uses=21 | duration_s=n/a (the reported duration includes an idle night) | mode=background | batch=phase5-review
- phase 5 gate deep review | subagent_type=deep-review-orchestrator | tokens=n/a (not reported) | tool_uses=n/a | duration_s=n/a | mode=background | batch=phase5-review
- sync-docs check: orchestrator (phase 5) | subagent_type=general-purpose (haiku) | tokens=102256 | tool_uses=9 | duration_s=135 | mode=background | batch=sync-docs-5
- sync-docs check: rest and app (phase 5) | subagent_type=general-purpose (haiku) | tokens=124763 | tool_uses=35 | duration_s=243 | mode=background | batch=sync-docs-5
- sync-docs check: integration tests (phase 5) | subagent_type=general-purpose (haiku) | tokens=125291 | tool_uses=33 | duration_s=249 | mode=background | batch=sync-docs-5
- phase 5 documentation corrections | subagent_type=general-purpose (haiku) | tokens=103455 | tool_uses=26 | duration_s=107 | mode=background | batch=solo
- phase 5 review fixes | subagent_type=general-purpose (haiku) | tokens=110544 | tool_uses=21 | duration_s=87 | mode=background | batch=solo
- step 5.1 pass rights | subagent_type=general-purpose (sonnet) | tokens=193387 | tool_uses=25 | duration_s=189 | mode=background | batch=phase5
- step 5.2 HTTP scenarios | subagent_type=general-purpose (sonnet) | tokens=217842 | tool_uses=27 | duration_s=211 | mode=background | batch=phase5
- step 2.3 code and tests | subagent_type=general-purpose (sonnet) | tokens=310107 | tool_uses=46 | duration_s=872 | mode=background | batch=solo
- step 2.2 code and tests | subagent_type=general-purpose (sonnet) | tokens=322266 | tool_uses=45 | duration_s=340 | mode=background | batch=solo
- step 2.1 code and tests | subagent_type=general-purpose (sonnet) | tokens=154781 | tool_uses=16 | duration_s=176 | mode=background | batch=solo
- phase 1 documentation corrections | subagent_type=general-purpose (haiku) | tokens=95648 | tool_uses=8 | duration_s=87 | mode=background | batch=solo
- phase 3 gate deep review of the tracked changes | subagent_type=deep-review-orchestrator | tokens=69363 | tool_uses=15 | duration_s=2790 | mode=background | batch=phase3-review
- phase 3 gate deep review of the server package | subagent_type=deep-review-orchestrator | tokens=55223 | tool_uses=10 | duration_s=3044 | mode=background | batch=phase3-review
- phase 3 gate code review | subagent_type=code-review (forked skill) | tokens=119846 | tool_uses=15 | duration_s=211 | mode=background | batch=phase3-review
- sync-docs check: auth starter (phase 3) | subagent_type=general-purpose (haiku) | tokens=132424 | tool_uses=43 | duration_s=172 | mode=background | batch=sync-docs-3
- sync-docs check: rest api (phase 3) | subagent_type=general-purpose (haiku) | tokens=129526 | tool_uses=32 | duration_s=272 | mode=background | batch=sync-docs-3
- sync-docs check: marketplace app (phase 3) | subagent_type=general-purpose (haiku) | tokens=130173 | tool_uses=24 | duration_s=272 | mode=background | batch=sync-docs-3
- sync-docs check: orchestrator, user, commons (phase 3) | subagent_type=general-purpose (haiku) | tokens=147692 | tool_uses=31 | duration_s=269 | mode=background | batch=sync-docs-3
- sync-docs check: integration tests (phase 3) | subagent_type=general-purpose (haiku) | tokens=281250 | tool_uses=60 | duration_s=280 | mode=background | batch=sync-docs-3
- sync-docs check: infra and tooling (phase 3) | subagent_type=general-purpose (haiku) | tokens=205465 | tool_uses=26 | duration_s=376 | mode=background | batch=sync-docs-3
- CI failure logs (integration, docs, sonar) | subagent_type=dagu-analyst | tokens=94438 | tool_uses=18 | duration_s=n/a | mode=background | batch=ci-3
- step 3.2 to 3.6 test writers (eleven test classes) | subagent_type=general-purpose (haiku) | tokens=n/a (about 80000 each) | tool_uses=n/a | duration_s=n/a | mode=background | batch=phase3
- step 3.2 to 3.5 edits refused (three agents, the Approval Rule) | subagent_type=general-purpose (haiku) | tokens=203999 | tool_uses=5 | duration_s=n/a | mode=background | batch=phase3
- step 3b edits of five scripts, .gitignore and README | subagent_type=general-purpose (haiku) | tokens=121309 | tool_uses=34 | duration_s=129 | mode=background | batch=phase3b
- step 3b sync-docs header audit | subagent_type=general-purpose (haiku) | tokens=137716 | tool_uses=14 | duration_s=185 | mode=background | batch=phase3b
- phase 4 step 4.1 proof (opus executor) | subagent_type=general-purpose (opus) | tokens=293510 | tool_uses=117 | duration_s=1780 | mode=background | batch=phase4
- phase 4 step 4.2 pages (sonnet executor) | subagent_type=general-purpose (sonnet) | tokens=244183 | tool_uses=70 | duration_s=2144 | mode=background | batch=phase4
- phase 4 step 4.3 site wiring (sonnet executor) | subagent_type=general-purpose (sonnet) | tokens=205935 | tool_uses=48 | duration_s=1279 | mode=background | batch=phase4
- phase 4 step 4.4 Playwright and clean-up (sonnet executor) | subagent_type=general-purpose (sonnet) | tokens=169871 | tool_uses=70 | duration_s=464 | mode=background | batch=phase4
- phase 4 gate deep review of all changes (no result) | subagent_type=deep-review-orchestrator | tokens=48209 | tool_uses=7 | duration_s=118 | mode=background | batch=phase4-review
- phase 4 gate deep review of the security core | subagent_type=deep-review-orchestrator | tokens=51839 | tool_uses=9 | duration_s=615 | mode=background | batch=phase4-review
- phase 4 gate deep review of main sources | subagent_type=deep-review-orchestrator | tokens=47761 | tool_uses=8 | duration_s=136 | mode=background | batch=phase4-review
- phase 4 gate deep review of tests and specs | subagent_type=deep-review-orchestrator | tokens=47715 | tool_uses=8 | duration_s=141 | mode=background | batch=phase4-review
- sync-docs check: starters and commons (phase 4) | subagent_type=general-purpose (haiku) | tokens=133792 | tool_uses=22 | duration_s=129 | mode=background | batch=sync-docs-4
- sync-docs check: infra and Playwright (phase 4) | subagent_type=general-purpose (haiku) | tokens=150350 | tool_uses=19 | duration_s=200 | mode=background | batch=sync-docs-4
- sync-docs check: marketplace-app (phase 4) | subagent_type=general-purpose (haiku) | tokens=180730 | tool_uses=42 | duration_s=221 | mode=background | batch=sync-docs-4
- phase 6 step 6.1 (sonnet executor) | subagent_type=general-purpose (sonnet) | tokens=224148 | tool_uses=49 | duration_s=1520 | mode=background | batch=phase6
- phase 6 step 6.2 (opus executor) | subagent_type=general-purpose (opus) | tokens=255518 | tool_uses=71 | duration_s=1435 | mode=background | batch=phase6
- phase 6 gate deep review of main sources | subagent_type=deep-review-orchestrator | tokens=47046 | tool_uses=7 | duration_s=105 | mode=background | batch=phase6-review
- phase 6 gate deep review of tests | subagent_type=deep-review-orchestrator | tokens=63961 | tool_uses=15 | duration_s=1395 | mode=background | batch=phase6-review
- sync-docs check: marketplace-mcp (phase 6) | subagent_type=general-purpose (haiku) | tokens=156197 | tool_uses=n/a | duration_s=n/a | mode=background | batch=sync-docs-6
- sync-docs check: integration tests (phase 6) | subagent_type=general-purpose (haiku) | tokens=125459 | tool_uses=n/a | duration_s=n/a | mode=background | batch=sync-docs-6
- sync-docs check: documents (phase 6) | subagent_type=general-purpose (haiku) | tokens=173260 | tool_uses=n/a | duration_s=n/a | mode=background | batch=sync-docs-6
- phase 6 step 6.2b challenge follows REST (sonnet executor) | subagent_type=general-purpose (sonnet) | tokens=266482 | tool_uses=59 | duration_s=1450 | mode=background | batch=phase6
- security review identification pass | subagent_type=general-purpose | tokens=217106 | tool_uses=22 | duration_s=225 | mode=background | batch=security-review
- security review false-positive check | subagent_type=general-purpose | tokens=101314 | tool_uses=17 | duration_s=109 | mode=background | batch=security-review
- security review of the limit fix F1 | subagent_type=general-purpose | tokens=151985 | tool_uses=18 | duration_s=386 | mode=background | batch=solo
- F1b pool size and null document (haiku executor) | subagent_type=general-purpose (haiku) | tokens=95840 | tool_uses=10 | duration_s=n/a | mode=background | batch=solo
- F1b deterministic pool test (haiku executor) | subagent_type=general-purpose (haiku) | tokens=72044 | tool_uses=6 | duration_s=32 | mode=background | batch=solo
- security review of the fetch limit F1b | subagent_type=general-purpose | tokens=128607 | tool_uses=13 | duration_s=255 | mode=background | batch=solo
- F1c withdrawn client (haiku executor) | subagent_type=general-purpose (haiku) | tokens=85749 | tool_uses=8 | duration_s=123 | mode=background | batch=solo
- F2 edit refused (the Approval Rule) | subagent_type=general-purpose (haiku) | tokens=69943 | tool_uses=2 | duration_s=31 | mode=background | batch=solo
- F2 clean the logged client id (haiku executor, retry) | subagent_type=general-purpose (haiku) | tokens=72363 | tool_uses=9 | duration_s=445 | mode=background | batch=solo
- F2 comment above forLog (haiku executor) | subagent_type=general-purpose (haiku) | tokens=66181 | tool_uses=2 | duration_s=24 | mode=background | batch=solo
- F4 CI logs and sync failure (haiku executor) | subagent_type=general-purpose (haiku) | tokens=113506 | tool_uses=15 | duration_s=60 | mode=background | batch=solo
- F5 MCP and REST texts (haiku executor) | subagent_type=general-purpose (haiku) | tokens=214394 | tool_uses=66 | duration_s=207 | mode=background | batch=solo
- F5 three small corrections (haiku executor) | subagent_type=general-purpose (haiku) | tokens=78284 | tool_uses=17 | duration_s=47 | mode=background | batch=solo
- F6 cleanup and corrections of F3 to F5 (haiku executor) | subagent_type=general-purpose (haiku) | tokens=169287 | tool_uses=67 | duration_s=167 | mode=background | batch=solo
- F6 CI line and tool text fixes (haiku executor) | subagent_type=general-purpose (haiku) | tokens=72963 | tool_uses=4 | duration_s=23 | mode=background | batch=solo
- sync-docs audit: auth starter | subagent_type=general-purpose (haiku) | tokens=168640 | tool_uses=18 | duration_s=237 | mode=background | batch=sync-docs-8e
- sync-docs audit: marketplace-app | subagent_type=general-purpose (haiku) | tokens=211545 | tool_uses=58 | duration_s=323 | mode=background | batch=sync-docs-8e
- sync-docs audit: marketplace-mcp | subagent_type=general-purpose (haiku) | tokens=150934 | tool_uses=30 | duration_s=314 | mode=background | batch=sync-docs-8e
- sync-docs audit: marketplace-rest-api | subagent_type=general-purpose (haiku) | tokens=152082 | tool_uses=20 | duration_s=291 | mode=background | batch=sync-docs-8e
- sync-docs audit: integration tests | subagent_type=general-purpose (haiku) | tokens=142542 | tool_uses=18 | duration_s=311 | mode=background | batch=sync-docs-8e
- sync-docs audit: orchestrator, commons, user | subagent_type=general-purpose (haiku) | tokens=153878 | tool_uses=40 | duration_s=299 | mode=background | batch=sync-docs-8e
- sync-docs audit: infra and tooling | subagent_type=general-purpose (haiku) | tokens=276441 | tool_uses=38 | duration_s=618 | mode=background | batch=sync-docs-8e
- sync-docs audit: documents | subagent_type=general-purpose (haiku) | tokens=164617 | tool_uses=37 | duration_s=431 | mode=background | batch=sync-docs-8e
- sync-docs fixes: documents | subagent_type=general-purpose (haiku) | tokens=145320 | tool_uses=23 | duration_s=180 | mode=background | batch=sync-docs-8e-fix
- sync-docs fixes: Java comments | subagent_type=general-purpose (haiku) | tokens=109758 | tool_uses=27 | duration_s=115 | mode=background | batch=sync-docs-8e-fix
- sync-docs fixes: infra headers | subagent_type=general-purpose (haiku) | tokens=134574 | tool_uses=40 | duration_s=169 | mode=background | batch=sync-docs-8e-fix
- sync-docs fixes: old header violations | subagent_type=general-purpose (haiku) | tokens=161798 | tool_uses=31 | duration_s=223 | mode=background | batch=sync-docs-8e-fix
- step 9.1a signed-in writers only (haiku executor) | subagent_type=general-purpose (haiku) | tokens=65841 | tool_uses=7 | duration_s=27 | mode=background | batch=solo
- step 9.1b counter contract and fallback (haiku executor) | subagent_type=general-purpose (haiku) | tokens=83290 | tool_uses=14 | duration_s=58 | mode=background | batch=solo
- step 9.1c orchestrator rate limiter factory (haiku executor) | subagent_type=general-purpose (haiku) | tokens=83423 | tool_uses=11 | duration_s=39 | mode=background | batch=solo
- step 9.1d three starters on RateLimiter (haiku executor) | subagent_type=general-purpose (haiku) | tokens=150875 | tool_uses=53 | duration_s=118 | mode=background | batch=solo
- step 9.1e app and REST limiters on the factory (haiku executor) | subagent_type=general-purpose (haiku) | tokens=98898 | tool_uses=25 | duration_s=62 | mode=background | batch=solo
- step 9.1f delete the old limiter, correct the documents (haiku executor) | subagent_type=general-purpose (haiku) | tokens=103317 | tool_uses=24 | duration_s=69 | mode=background | batch=solo
- sync-docs audit of Javadoc, six agents (platform-commons, integration-tests, rest-api, orchestrator, app, starters) | subagent_type=general-purpose (haiku) | tokens=591960 | tool_uses=69 | duration_s=111 | mode=background | batch=parallel-sync-docs-9.1
- /deep-review of the uncommitted changes of 9.1 (orchestrator with its reviewer lenses and Haiku verifiers) | subagent_type=deep-review-orchestrator | tokens=161044 | tool_uses=60 | duration_s=n/a | mode=background | batch=parallel-review-9.1
- /code-review of the staged changes of 9.1 (forked skill agent) | subagent_type=code-review | tokens=99872 | tool_uses=6 | duration_s=113 | mode=background | batch=parallel-review-9.1
- remove the unused Caffeine dependency of the user starter (haiku executor) | subagent_type=general-purpose (haiku) | tokens=61819 | tool_uses=5 | duration_s=24 | mode=background | batch=solo
- step 9.2a counter module skeleton and wiring (haiku executor) | subagent_type=general-purpose (haiku) | tokens=82307 | tool_uses=9 | duration_s=86 | mode=background | batch=solo
- step 9.2b1 four callers take acquire (haiku executor) | subagent_type=general-purpose (haiku) | tokens=85582 | tool_uses=9 | duration_s=29 | mode=background | batch=solo
- step 9.2b2 documents of the counter module (haiku executor) | subagent_type=general-purpose (haiku) | tokens=77090 | tool_uses=9 | duration_s=33 | mode=background | batch=solo
- step 9.2b3 documents of the start-up check (haiku executor) | subagent_type=general-purpose (haiku) | tokens=70429 | tool_uses=10 | duration_s=39 | mode=background | batch=solo
- sync-docs audit of Javadoc for 9.2b3, two agents (integration-tests; orchestrator, rest-api, app) | subagent_type=general-purpose (haiku) | tokens=200823 | tool_uses=16 | duration_s=122 | mode=background | batch=parallel-sync-docs-9.2b3
- documents of the registration transaction (haiku executor) | subagent_type=general-purpose (haiku) | tokens=59284 | tool_uses=5 | duration_s=27 | mode=background | batch=solo
- sync-docs audit of Javadoc for 9.3 (user module and its tests) | subagent_type=general-purpose (haiku) | tokens=70000 | tool_uses=8 | duration_s=60 | mode=background | batch=solo
- /deep-review of the uncommitted changes of 9.3 (orchestrator with its reviewer lenses) | subagent_type=deep-review-orchestrator | tokens=45161 | tool_uses=7 | duration_s=116 | mode=background | batch=parallel-review-9.3
- /code-review of the staged changes of 9.3 (forked skill agent) | subagent_type=code-review | tokens=65421 | tool_uses=4 | duration_s=62 | mode=background | batch=parallel-review-9.3
- /deep-review of the uncommitted changes of 9.2b3 (orchestrator with its reviewer lenses; resumed once after returning early) | subagent_type=deep-review-orchestrator | tokens=117967 | tool_uses=16 | duration_s=n/a | mode=background | batch=parallel-review-9.2b3
- /code-review of the staged changes of 9.2b3 (forked skill agent) | subagent_type=code-review | tokens=69948 | tool_uses=5 | duration_s=89 | mode=background | batch=parallel-review-9.2b3
- /deep-review of the uncommitted changes of 9.2b2 (orchestrator with its reviewer lenses) | subagent_type=deep-review-orchestrator | tokens=55010 | tool_uses=12 | duration_s=316 | mode=background | batch=parallel-review-9.2b2
- /code-review of the staged changes of 9.2b2 (forked skill agent) | subagent_type=code-review | tokens=78972 | tool_uses=8 | duration_s=131 | mode=background | batch=parallel-review-9.2b2
- sync-docs audit of Javadoc, pom and changelog for 9.2b2, three agents (platform-commons, counter module, integration-tests) | subagent_type=general-purpose (haiku) | tokens=258000 | tool_uses=34 | duration_s=63 | mode=background | batch=parallel-sync-docs-9.2b2
- sync-docs audit of Javadoc for 9.2b1, three agents (platform-commons, integration-tests, callers in three modules) | subagent_type=general-purpose (haiku) | tokens=256449 | tool_uses=20 | duration_s=1021 | mode=background | batch=parallel-sync-docs-9.2b1
- security review of the uncommitted changes after F7 | subagent_type=general-purpose (opus) | tokens=131423 | tool_uses=13 | duration_s=194 | mode=background | batch=solo
- phase 6a consent page fix (sonnet executor) | subagent_type=general-purpose (sonnet) | tokens=230657 | tool_uses=41 | duration_s=1365 | mode=background | batch=phase6a
- keep the application log of the e2e stage in CI | subagent_type=general-purpose (haiku) | tokens=78348 | tool_uses=8 | duration_s=37 | mode=background | batch=solo
- log and answer REST transport failures in marketplace-mcp | subagent_type=general-purpose (haiku) | tokens=77406 | tool_uses=15 | duration_s=102 | mode=background | batch=solo
- refused sign-in page and the none method in the metadata | subagent_type=general-purpose (haiku) | tokens=102825 | tool_uses=18 | duration_s=109 | mode=background | batch=solo
- drop the type check of the refused-page resolver | subagent_type=general-purpose (haiku) | tokens=66693 | tool_uses=3 | duration_s=26 | mode=background | batch=solo
- browser test for the sign-in bugs (with two follow-ups) | subagent_type=general-purpose (haiku) | tokens=107388 | tool_uses=15 | duration_s=98 | mode=background | batch=solo
- refuse a comma in a redirect address | subagent_type=general-purpose (haiku) | tokens=76872 | tool_uses=7 | duration_s=30 | mode=background | batch=solo
- share the sign-in addresses and scope as constants | subagent_type=general-purpose (haiku) | tokens=183748 | tool_uses=75 | duration_s=356 | mode=background | batch=solo
- CRLF line endings for the batch files (the owner reported collect-code.bat failing) | subagent_type=general-purpose (haiku) | tokens=58369 | tool_uses=3 | duration_s=49 | mode=background | batch=solo
- verify MCP tool text claims | subagent_type=general-purpose (sonnet) | tokens=127933 | tool_uses=11 | duration_s=72 | mode=background | batch=review-verify
- verify MCP duplication claims | subagent_type=general-purpose (sonnet) | tokens=78706 | tool_uses=6 | duration_s=54 | mode=background | batch=review-verify
- verify code-review findings | subagent_type=general-purpose (sonnet) | tokens=n/a | tool_uses=n/a | duration_s=n/a | mode=background | batch=review-verify

### Script/command runs
- scripts/build-and-test.sh --unit-test ArchitectureRulesTest --no-integration | duration_s=158 | mode=background | result=pass
- docs/architecture/scripts/generate-architecture-model.sh (twice) | duration_s=n/a | mode=foreground | result=pass
- scripts/build-and-test.sh --unit --integration --sandbox (step 2.1) | duration_s=667 | mode=background | result=pass
- scripts/ci.sh --unit --integration --e2e --foreground (step 2.2) | duration_s=1263 | mode=background | result=pass
- scripts/deploy-and-run.sh (step 2.2 measurement) | duration_s=170 | mode=background | result=fail
- scripts/deploy-and-run.sh --reset-only-db | duration_s=115 | mode=background | result=pass
- scripts/build-and-test.sh --unit --integration --sandbox (step 2.3) | duration_s=511 | mode=background | result=pass
- scripts/build-and-test.sh --unit --integration --sandbox (step 2.3, key fetch timeout) | duration_s=503 | mode=background | result=pass
- scripts/build-and-test.sh --unit --integration --sandbox --archunit-metrics (step 2.4) | duration_s=528 | mode=background | result=pass
- scripts/ci.sh --foreground (phase 2 gate) | duration_s=n/a | mode=background | result=fail (E2E, 1 of 73)
- scripts/ci.sh --foreground (phase 2 gate, after the sign-out fix) | duration_s=1363 | mode=background | result=pass
- scripts/build-and-test.sh --unit --integration --sandbox --archunit-metrics (phase 5) | duration_s=545 | mode=background | result=pass
- scripts/ci.sh --foreground (phase 5 gate) | duration_s=5480 (includes a pause of the machine) | mode=background | result=pass
- scripts/ci.sh --foreground | duration_s=4789 (the compile stage includes a jump of the machine clock of about 56 minutes) | mode=background | result=pass
- scripts/build-and-test.sh --unit --integration --sandbox --archunit-metrics | duration_s=742 | mode=background | result=pass
- scripts/build-and-test.sh --no-unit --integration-test <auth classes> (phase 3, about twenty runs) | duration_s=n/a | mode=background | result=pass
- scripts/ci.sh (phase 3 gate, first run) | duration_s=1208 | mode=background | result=partial (integration, sonar and docs failed)
- scripts/ci.sh (phase 3 gate, after the switch of the server) | duration_s=1348 | mode=background | result=pass
- docs/architecture/scripts/check-architecture-model-freshness.sh | duration_s=n/a | mode=background | result=pass
- scripts/sonar.sh --no-gate (phase 3b, no token file) | duration_s=n/a | mode=background | result=fail (run.sh edited while it ran)
- scripts/sonar.sh --no-gate (phase 3b, token file present) | duration_s=n/a | mode=background | result=pass
- scripts/deploy-and-run.sh --dev-tools (4.1, first deploy) | duration_s=1530 | mode=background | result=pass
- scripts/playwright.sh site-oidc-proof --ux (4.1, signed out after the round trip: token endpoint 500) | duration_s=85 | mode=background | result=fail
- scripts/deploy-and-run.sh --dev-tools (4.1, sign-in failures logged) | duration_s=150 | mode=background | result=pass
- scripts/build-and-test.sh --unit-test SubjectAuthenticationProviderTest --no-integration (4.1) | duration_s=150 | mode=foreground | result=pass
- scripts/deploy-and-run.sh --dev-tools (4.1, password factor fix) | duration_s=150 | mode=foreground | result=pass
- scripts/playwright.sh site-oidc-proof --ux (4.1, overlay locator wrong) | duration_s=73 | mode=foreground | result=fail
- scripts/playwright.sh site-oidc-proof --ux (4.1) | duration_s=49 | mode=foreground | result=pass
- scripts/build-and-test.sh --no-unit --integration-test AuthorizationServer* auth tests (4.1) | duration_s=233 | mode=background | result=pass
- scripts/ci.sh (phase 4 gate) | duration_s=1352 | mode=background | result=pass
- scripts/deploy-and-run.sh --dev-tools (phase 4, about ten runs by the executors and the owner's checks) | duration_s=n/a | mode=background | result=pass
- scripts/playwright.sh e2e --full --ux (phase 4 step 4.4, two runs of 80 tests) | duration_s=n/a | mode=background | result=pass
- scripts/ci.sh (phase 6 gate, first run) | duration_s=1403 | mode=background | result=fail (api_flows and e2e)
- scripts/ci.sh (phase 6 gate, after step 6.2b) | duration_s=1302 | mode=background | result=pass
- scripts/build-and-test.sh --no-unit --integration-test SignInClientPortImplTest (6a, attack test on the unfixed code, twice) | duration_s=150 | mode=foreground | result=fail (expected)
- scripts/build-and-test.sh --unit --integration --sandbox (6a) | duration_s=565 | mode=background | result=pass
- scripts/deploy-and-run.sh --dev-tools (6a) | duration_s=128 | mode=background | result=pass
- scripts/playwright.sh 02-marketplace-authentication-flow --ux (6a) | duration_s=94 | mode=foreground | result=pass
- scripts/ci.sh (after phase 6a, clock jumped) | duration_s=n/a | mode=background | result=fail (sonar and e2e)
- scripts/ci.sh (after phase 6a, rerun) | duration_s=1383 | mode=background | result=pass
- scripts/build-and-test.sh --no-unit --integration-test 'Mcp*Test,WebChatScenarioTest' | duration_s=231 | mode=background | result=pass
- scripts/ci.sh --foreground | duration_s=n/a | mode=background | result=fail (every stage passed, artifact copy of report.html failed)
- scripts/ci.sh --sync-artifacts | duration_s=n/a | mode=background | result=pass
- scripts/ci.sh --foreground | duration_s=n/a | mode=background | result=fail (sonar processing task failed; every other stage passed)
- scripts/ci.sh --unit --integration --sonar --foreground (lint, shellcheck, manifests, docs, archunit off) | duration_s=1328 | mode=background | result=pass
- scripts/build-and-test.sh --unit-test RefusedSignInViewResolverTest --no-integration (F2, on the unfixed code) | duration_s=n/a | mode=foreground | result=fail (expected)
- scripts/build-and-test.sh --unit-test RefusedSignInViewResolverTest --no-integration (F2) | duration_s=n/a | mode=foreground | result=pass
- scripts/ci.sh --e2e --playwright-args "02-marketplace-authentication-flow --ux" --foreground (F3, on the unfixed code) | duration_s=n/a (the machine clock jumped) | mode=background | result=fail (expected, 2 of 16)
- scripts/build-and-test.sh --unit-test 'Auth*Test,RefusedSignInViewResolverTest' --integration-test SignInClientPortImplTest (F3) | duration_s=n/a | mode=foreground | result=pass
- scripts/ci.sh --e2e --playwright-args "02-marketplace-authentication-flow --ux" --foreground (F3) | duration_s=500 | mode=background | result=pass
- scripts/build-and-test.sh --no-unit --integration-test McpToolRightsTest (F5, without the 403 change) | duration_s=n/a | mode=foreground | result=fail (expected)
- scripts/build-and-test.sh --unit --integration --sandbox (F5) | duration_s=605 | mode=background | result=pass
- scripts/build-and-test.sh --unit --no-integration (F5 corrections) | duration_s=n/a | mode=foreground | result=pass
- scripts/build-and-test.sh --no-unit --integration-test 'McpToolRightsTest,AdvertisementMatrixScenarioTest' (F5 corrections) | duration_s=n/a | mode=foreground | result=pass
- scripts/build-and-test.sh --no-unit --integration-test WebChatScenarioTest tests 3 and 4 (F6, before) | duration_s=n/a | mode=foreground | result=fail (expected)
- scripts/build-and-test.sh --no-unit --integration-test WebChatScenarioTest tests 3 and 4 (F6) | duration_s=n/a | mode=foreground | result=pass
- scripts/build-and-test.sh --unit --integration --sandbox (F6) | duration_s=500 | mode=background | result=fail (one unit test; the machine clock jumped)
- scripts/build-and-test.sh --unit-test UiLocaleHookImplTest --no-integration (forced cleanup, before the fix) | duration_s=n/a | mode=foreground | result=fail (expected)
- scripts/build-and-test.sh --unit-test UiLocaleHookImplTest --no-integration (forced cleanup, after the fix) | duration_s=n/a | mode=foreground | result=pass
- scripts/build-and-test.sh --unit --no-integration (F6) | duration_s=n/a | mode=foreground | result=pass
- scripts/ci.sh --e2e --playwright-args "02-marketplace-authentication-flow --ux" --foreground (F7, on the unfixed code) | duration_s=538 | mode=background | result=fail (expected, 1 of 17)
- scripts/build-and-test.sh --unit --no-integration (F7) | duration_s=n/a | mode=foreground | result=pass
- scripts/ci.sh --e2e --playwright-args "02-marketplace-authentication-flow --ux" --foreground (F7) | duration_s=n/a (the machine clock jumped) | mode=background | result=pass
- scripts/ci.sh --foreground (after F1 to F7) | duration_s=n/a (the machine stood still for about 5 h 20 min) | mode=background | result=pass (2 flaky e2e)
- scripts/ci.sh --e2e --playwright-args "03-marketplace-promotion-flow --repeat-each 2 --ux" --foreground (the two flaky tests again) | duration_s=960 | mode=background | result=pass (both tests passed twice)
- scripts/ci.sh --unit --integration --foreground (after the 8.E corrections; lint, shellcheck, manifests, archunit, docs on) | duration_s=1278 | mode=background | result=pass
- docs/architecture/scripts/check-architecture-model-freshness.sh (after 8.E) | duration_s=n/a | mode=foreground | result=pass
- scripts/build-and-test.sh --unit-test ApiWriteRateLimitFilterTest --no-integration (9.1a, on the unfixed filter) | duration_s=n/a | mode=foreground | result=fail (expected)
- scripts/build-and-test.sh --unit-test ApiWriteRateLimitFilterTest --no-integration (9.1a) | duration_s=n/a | mode=foreground | result=pass
- scripts/build-and-test.sh --no-unit --integration-test 'ApiWriteRateLimitScenarioTest,ApiAuthenticationChainScenarioTest' (9.1a) | duration_s=n/a | mode=foreground | result=pass
- scripts/build-and-test.sh --unit-test ArchitectureRulesTest --integration-test 'InMemoryCounterTest,RateLimiterTest,RateLimitDefinitionTest,FailureRateLimiterCheckTest' (9.1b) | duration_s=n/a | mode=foreground | result=pass
- scripts/build-and-test.sh --unit-test 'RateLimiterFactoryTest,ContactRevealServiceTest,ArchitectureRulesTest' --integration-test 'OptionalStarterAbsenceTest,ContactScenarioTest,ContactMatrixScenarioTest' (9.1c) | duration_s=n/a | mode=foreground | result=pass
- scripts/build-and-test.sh --unit-test ArchitectureRulesTest --integration-test 'UserServiceTest,FeedbackServiceAuthorLookupTest,CimdRegisteredClientRepositoryTest,UserRegistrationRaceTest,FeedbackServiceTest,AuthorizationServerLimitsTest,OptionalStarterAbsenceTest' (9.1d) | duration_s=n/a | mode=foreground | result=pass
- scripts/build-and-test.sh --unit-test 'LoginAttemptLimiterTest,SubjectAuthenticationProviderTest,BasicLoginRateLimitFilterTest,ApiWriteRateLimitFilterTest,ArchitectureRulesTest' --integration-test 'ApiAuthenticationChainScenarioTest,OptionalStarterAbsenceTest' (9.1e) | duration_s=n/a | mode=foreground | result=pass
- scripts/build-and-test.sh --unit-test ArchitectureRulesTest --integration-test 'RateLimiterTest,InMemoryCounterTest,RateLimitDefinitionTest' (9.1f) | duration_s=n/a | mode=foreground | result=pass
- scripts/build-and-test.sh --unit-test ArchitectureRulesTest --integration-test 'UserServiceTest,UserRegistrationRaceTest,OptionalStarterAbsenceTest' (user starter without its own Caffeine dependency) | duration_s=n/a | mode=foreground | result=pass
- scripts/build-and-test.sh --unit --integration --sandbox (full run after 9.1f, 1396 unit tests of 8 modules and 1586 integration tests) | duration_s=n/a | mode=background | result=pass
- scripts/ci.sh --foreground (full CI after 9.1f: compile, lint, manifests, shellcheck, unit, integration, e2e, API flows, Sonar with the quality gate, ArchUnit metrics, docs freshness) | duration_s=723 | mode=background | result=pass
- scripts/build-and-test.sh --unit-test ArchitectureRulesTest --integration-test 'OptionalStarterAbsenceTest,ApiAuthenticationChainScenarioTest' (9.2a) | duration_s=n/a | mode=foreground | result=pass
- scripts/build-and-test.sh --unit-test 'ArchitectureRulesTest,ContactRevealServiceTest,RateLimiterFactoryTest,ApiWriteRateLimitFilterTest,BasicLoginRateLimitFilterTest,LoginAttemptLimiterTest' --integration-test 'InMemoryCounterTest,RateLimiterTest,RateLimitDefinitionTest,CimdRegisteredClientRepositoryTest,ContactScenarioTest,ContactMatrixScenarioTest,AuthorizationServerLimitsTest,ApiAuthenticationChainScenarioTest,OptionalStarterAbsenceTest' (9.2b1) | duration_s=n/a | mode=foreground | result=pass
- scripts/build-and-test.sh --unit-test ArchitectureRulesTest --integration-test 'InMemoryCounterContractTest,DatabaseCounterContractTest,DatabaseCounterTest,ConcurrentCleanupTest' (9.2b2; the first run failed to load the Spring context for a missing @EnableJdbcRepositories, the second passed) | duration_s=n/a | mode=foreground | result=pass
- scripts/build-and-test.sh --no-unit --integration-test 'ApiAuthenticationChainScenarioTest,OptionalStarterAbsenceTest,ContactScenarioTest,UserServiceTest,UserRegistrationRaceTest,RateLimiterTest,InMemoryCounterTest,AuthorizationServerLimitsTest' (9.2b2) | duration_s=n/a | mode=foreground | result=pass
- scripts/build-and-test.sh --unit --integration --sandbox (full run with the finished counter module: 1396 unit tests of 8 modules and 1611 integration tests) | duration_s=n/a | mode=background | result=pass
- scripts/build-and-test.sh --unit-test ArchitectureRulesTest --integration-test 'DatabaseCounterTest,DatabaseCounterContractTest,ConcurrentCleanupTest,InMemoryCounterContractTest' (9.2b2 review corrections) | duration_s=n/a | mode=foreground | result=pass
- scripts/build-and-test.sh --no-unit --integration-test 'ConcurrentCleanupTest,AuthorizationServerCleanupRepositoryTest' (9.2b2 sign-in server cleanup case) | duration_s=n/a | mode=foreground | result=pass
- scripts/build-and-test.sh --unit-test 'ArchitectureRulesTest,LoginAttemptLimiterTest,ApiWriteRateLimitFilterTest' --integration-test 'OptionalStarterAbsenceTest,OptionalStarterRestAbsenceTest,SharedCountersWiringTest,AuthorizationServerLimitsTest,ApiAuthenticationChainScenarioTest' (9.2b3) | duration_s=n/a | mode=foreground | result=pass
- scripts/build-and-test.sh --unit --integration --sandbox (full run with 9.2b3: 1398 unit tests of 8 modules and 1619 integration tests) | duration_s=n/a | mode=background | result=pass
- scripts/build-and-test.sh --no-unit --integration-test 'SharedRegistrationTest' (9.3, with the guard test of the port) | duration_s=n/a | mode=foreground | result=pass
- scripts/build-and-test.sh --unit --integration --sandbox (full run with 9.3: 1398 unit tests of 8 modules and 1622 integration tests; this run took 55 minutes against about 10 for the earlier ones) | duration_s=3291 | mode=background | result=pass

### Commands used
- /code-review | uses=4 | failed=0 | note=found an architecture rule that stopped covering a renamed starter, two bugs of a deleted account's session and, in phase 3, a stale-copy hole, unthrottled lookups and gaps of the address blocklist
- /deep-review | uses=10 | failed=2 | note=the phase 2 run was cut short before its cross-checks; the phase 3 runs found nothing, because its lenses look at structure and not at behaviour (the bugs of phase 3 came from the tests); the phase 4 gate: the first run on all 63 files handed back with no result (its lens agents were never collected), the same review on three smaller path scopes of 18, 16 and 16 files completed and found one duplicated language list; the phase 6 gate: two path scopes (15 main files, 17 test files), two test findings fixed; the orchestrator states that its lenses check structure, not security
- /sync-docs | uses=8 | failed=0 | note=two of the phase 3 checker findings (a script and a config file said to be missing) were wrong and were rejected after verification; the phase 3b run found stale header lines in four scripts that the token change touched; the phase 4 run found stale text in two ADR contexts, four rule files, four READMEs and ten comments or headers, and rejected two audit findings after checking the code and the live server; the phase 6 run corrected six statements and rejected eight audit findings; the three audit agents were cut off by a session restart and resumed; the 8.E run (2026-12-09): eight audit agents gave 49 findings, 3 rejected after reading the code, 36 documents and comments corrected, the old violations the owner asked about fixed as well
- /record-decision | uses=7 | failed=0 | note=name drift fixed in place with Verified stamps; five records changed with History lines; the sign-in server needed no new record
- /check-architecture-map | uses=7 | failed=1 | note=the first call came back as rejected although the user rejected nothing; the phase 4 call passed at once (exit 0); phase 6: both calls passed; after 8.E: passed at once (exit 0)
- /security-review | uses=2 | failed=0 | note=on the F1 fix found two defects the fix itself made; earlier found the consent page naming the first registered redirect host instead of the requested one, which no other review of the task had found
- /ci | uses=8 | failed=3 | note=the first run failed on the integration stage (the server started without a key where an external issuer was meant), sonar and docs failed as its consequences; the second run passed in full; phase 4: a maximum run with cold caches (the CI cache reset first failed on a stopped container that held the volume, fixed in phase 3c), a run cut short by a Docker restart, then green runs; the phase 4 gate run passed in full; the first phase 6 run failed on api_flows and e2e: the MCP collection and the MCP page expected the old answer to an anonymous call, which no unit or integration test covered; the rerun passed in full; after phase 6a one run failed because the machine clock jumped backwards (Sonar refused an analysis older than the stored one; e2e had one failed and two flaky tests), the rerun passed in full

### Coverage
- sync-docs | scope=task improvement-261 (25 commits and the uncommitted changes, 2026-12-09) | in_scope=354 | covered=266 | not_covered=61 | not_covered_list=23 integration test files (bodies not read); 12 MCP tool classes (descriptions only sampled); 4 application resource files (values not read); 17 infrastructure files (script bodies, JS flow bodies); 4 large decision files (term search only); 1 imports file (no standard); 8 deleted files (verified by search that no current document names them) | confirmed=n/a | rejected=3 | corrected=36 | level=n/a
- review | scope=git diff HEAD -- . ':!docs/architecture' ':!backlog' (security, after F7) | in_scope=63 | covered=41 | not_covered=22 | not_covered_list=integration-tests sources and fixtures, 13 files (test-only); marketplace-app src/test, 6 files (tests); playwright spec (test); two rules files and marketplace-mcp README (documentation); .gitattributes (no runtime effect) | confirmed=0 | rejected=1 | corrected=0 | level=n/a
- sync-docs | scope=phase 2 diff (83feddf5 and the uncommitted step 2.4) | in_scope=91 | covered=86 | not_covered=18 | not_covered_list=test method comments of the changed REST tests; method bodies of several changed app and orchestrator classes and tests; claims needing a build or a dependency tree; support classes without README rows | confirmed=n/a | rejected=n/a | corrected=14 | level=n/a
- sync-docs | scope=phase 5 diff (uncommitted) | in_scope=31 | covered=49 | not_covered=14 | not_covered_list=parts of the orchestrator rules inventory and of module READMEs outside passes, roles and configuration; record details without code yet; some assertions of changed tests; architecture test bodies | confirmed=n/a | rejected=n/a | corrected=7 | level=n/a
- review | scope=current (phase 5) | in_scope=24 | covered=22 | not_covered=2 | not_covered_list=docs/architecture/architecture-map.html (too large for the reviewers); docs/architecture/data/architecture-model.json (too large for the reviewers) | confirmed=1 | rejected=0 | corrected=0 | level=default
- review | scope=83feddf5..4a816e47 | in_scope=75 | covered=73 | not_covered=2 | not_covered_list=docs/architecture/architecture-map.html (not read whole); docs/architecture/data/architecture-model.json (one long line seen only through search) | confirmed=5 | rejected=0 | corrected=0 | level=n/a
- sync-docs | scope=task 261 | in_scope=56 | covered=92 | not_covered=20 | not_covered_list=DECISIONS.md of the changed modules (searched for the old names only); README and rule sections unrelated to the task; INFRASTRUCTURE.md claims unrelated to the auth starter and the manifests stage | confirmed=n/a | rejected=n/a | corrected=16 | level=n/a
- review | scope=uncommitted changes (phase 3, tracked files only) | in_scope=16 | covered=14 | not_covered=2 | not_covered_list=.env (secrets file); the task file (not code) | confirmed=0 | rejected=0 | corrected=0 | level=default
- review | scope=path auth-spring-boot-starter/src/main/java/org/ost/auth/server | in_scope=26 | covered=26 | not_covered=0 | not_covered_list=none | confirmed=0 | rejected=0 | corrected=0 | level=default
- sync-docs | scope=task improvement-261 (phase 3) | in_scope=215 | covered=178 | not_covered=37 | not_covered_list=five rules files, five READMEs, eight DECISIONS.md, eight other backlog files, two navigation files, three generated map files and six more documents (not checked claim by claim in diff mode) | confirmed=n/a | rejected=n/a | corrected=25 | level=n/a
- sync-docs | scope=uncommitted changes (phase 3b) | in_scope=10 | covered=10 | not_covered=0 | not_covered_list=generate-architecture-model.sh header lines about unrelated options were not checked claim by claim | confirmed=n/a | rejected=n/a | corrected=5 | level=n/a
- review | scope=paths (phase 4 security core) | in_scope=18 | covered=18 | not_covered=0 | not_covered_list=none | confirmed=1 | rejected=0 | corrected=1 | level=default
- review | scope=paths (phase 4 main sources) | in_scope=16 | covered=16 | not_covered=0 | not_covered_list=none | confirmed=0 | rejected=0 | corrected=0 | level=default
- review | scope=paths (phase 4 tests and specs) | in_scope=16 | covered=16 | not_covered=0 | not_covered_list=none | confirmed=0 | rejected=0 | corrected=0 | level=default
- sync-docs | scope=uncommitted changes (phase 4) | in_scope=63 | covered=60 | not_covered=3 | not_covered_list=the task file itself; the rule file of marketplace-app (a target, edited); the deleted LoginDialog (no current document names it) | confirmed=n/a | rejected=n/a | corrected=19 | level=n/a
- review | scope=paths (phase 6 main sources) | in_scope=15 | covered=15 | not_covered=0 | not_covered_list=none | confirmed=0 | rejected=0 | corrected=0 | level=default
- review | scope=paths (phase 6 tests) | in_scope=17 | covered=17 | not_covered=0 | not_covered_list=none | confirmed=2 | rejected=1 | corrected=2 | level=default
- sync-docs | scope=uncommitted changes (phase 6) | in_scope=46 | covered=42 | not_covered=4 | not_covered_list=the task file; the adr index and the two generated map files (regenerated, not read claim by claim) | confirmed=n/a | rejected=n/a | corrected=6 | level=n/a
- review | scope=security review of the task's production code | in_scope=n/a | covered=n/a | not_covered=n/a | not_covered_list=sign-up and header dialogs; REST controllers other than user and API key; API-key code and auth schema; scripts | confirmed=1 | rejected=0 | corrected=1 | level=default
- review | scope=security review of the uncommitted changes | in_scope=n/a | covered=n/a | not_covered=n/a | not_covered_list=earlier commits of the branch; test and markdown files; content of app.log; library consent predicate and consent POST provider; unchanged SSRF guard | confirmed=0 | rejected=0 | corrected=0 | level=n/a
- review | scope=security review of the localhost redirect rule | in_scope=2 | covered=2 | not_covered=0 | not_covered_list=none | confirmed=0 | rejected=0 | corrected=0 | level=n/a
- review | scope=security review of the F1b fetch limit (staged main sources of the auth starter) | in_scope=n/a | covered=n/a | not_covered=n/a | not_covered_list=tests; docs; other staged files; nothing built or run | confirmed=1 | rejected=0 | corrected=1 | level=n/a
- review | scope=09d56ce7..HEAD (/code-review) | in_scope=n/a | covered=n/a | not_covered=n/a | not_covered_list=uncommitted changes; no verification pass | confirmed=n/a | rejected=n/a | corrected=0 | level=high
- review | scope=paths (15 files, auth, platform-commons, REST) | in_scope=15 | covered=15 | not_covered=0 | not_covered_list=none | confirmed=1 | rejected=5 | corrected=0 | level=default
- review | scope=paths (16 listed files, application and scripts) | in_scope=16 | covered=16 | not_covered=0 | not_covered_list=none | confirmed=2 | rejected=0 | corrected=0 | level=n/a
- review | scope=paths (15 marketplace-mcp files) | in_scope=15 | covered=15 | not_covered=0 | not_covered_list=verification of all 7 candidates, cross-check, backlog check | confirmed=0 | rejected=0 | corrected=0 | level=default
- sync-docs | scope=uncommitted changes after c5e82cbf (phase 9, steps 9.1a to 9.1f) | in_scope=50 | covered=37 | not_covered=0 | not_covered_list=none | confirmed=n/a | rejected=n/a | corrected=4 | level=n/a
- review | scope=current uncommitted changes excluding docs/architecture and backlog (/deep-review, phase 9 steps 9.1a to 9.1f) | in_scope=47 | covered=47 | not_covered=0 | not_covered_list=none | confirmed=2 | rejected=0 | corrected=2 | level=default
- review | scope=staged working-tree files of phase 9 steps 9.1a to 9.1f (/code-review) | in_scope=55 | covered=55 | not_covered=0 | not_covered_list=the committed sign-in server work, the changelogs and the documents (outside the staged files) | confirmed=2 | rejected=6 | corrected=0 | level=default
- sync-docs | scope=uncommitted changes after c2ff9511 (phase 9 step 9.2b1) | in_scope=15 | covered=15 | not_covered=0 | not_covered_list=none | confirmed=n/a | rejected=n/a | corrected=2 | level=n/a
- review | scope=current uncommitted changes excluding docs/architecture and backlog (/deep-review, phase 9 step 9.2b2) | in_scope=24 | covered=24 | not_covered=0 | not_covered_list=none | confirmed=0 | rejected=0 | corrected=0 | level=default
- review | scope=staged working-tree files of phase 9 step 9.2b2 (/code-review) | in_scope=24 | covered=24 | not_covered=0 | not_covered_list=none | confirmed=3 | rejected=3 | corrected=3 | level=default
- sync-docs | scope=uncommitted changes after 80eeb45a (phase 9 step 9.2b2) | in_scope=28 | covered=21 | not_covered=1 | not_covered_list=counter-spring-boot-starter AutoConfiguration.imports (outside the checklist of the audit agent, one line naming the auto-configuration class) | confirmed=n/a | rejected=n/a | corrected=1 | level=n/a
- sync-docs | scope=uncommitted changes after 7d68e5fd (phase 9 step 9.2b3) | in_scope=14 | covered=12 | not_covered=0 | not_covered_list=none | confirmed=n/a | rejected=n/a | corrected=3 | level=n/a
- sync-docs | scope=uncommitted changes after 1448503e (phase 9 step 9.3) | in_scope=9 | covered=9 | not_covered=0 | not_covered_list=none | confirmed=n/a | rejected=n/a | corrected=0 | level=n/a
- review | scope=current uncommitted changes excluding docs/architecture and backlog (/deep-review, phase 9 step 9.3) | in_scope=6 | covered=6 | not_covered=0 | not_covered_list=none | confirmed=0 | rejected=0 | corrected=0 | level=default
- review | scope=staged working-tree files of phase 9 step 9.3 (/code-review) | in_scope=9 | covered=9 | not_covered=0 | not_covered_list=none | confirmed=1 | rejected=2 | corrected=1 | level=default
- review | scope=current uncommitted changes excluding docs/architecture and backlog (/deep-review, phase 9 step 9.2b3) | in_scope=11 | covered=11 | not_covered=0 | not_covered_list=none | confirmed=0 | rejected=0 | corrected=0 | level=default
- review | scope=staged working-tree files of phase 9 step 9.2b3 (/code-review) | in_scope=14 | covered=14 | not_covered=0 | not_covered_list=SharedCounterConfig and the other counter-module classes (not part of this diff) | confirmed=1 | rejected=2 | corrected=1 | level=default
