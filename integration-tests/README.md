# Integration Tests

Testcontainers-based repository tests (real Postgres, real Liquibase schema, real SQL) and plain
unit tests for pure logic (`diff()`, sanitizers, translation resolvers) that would otherwise have
no home — the fast inner test loop for this project. All Testcontainers-based tests for **every**
domain starter live here; domain starters themselves carry zero test code for this purpose. See [`.claude/rules/integration-tests.md`](../.claude/rules/integration-tests.md) for the architecture rationale and [`DECISIONS.md`](DECISIONS.md) for the decisions behind it.

This does **not** replace Playwright ([`playwright/`](../playwright/)) — it's an addition to the safety net for
a different, cheaper-to-verify class of bug (SQL correctness, pure-logic regressions), not a
substitute for the full e2e run before any deploy.

## Requirements

- A reachable Docker daemon (Testcontainers starts a real ephemeral Postgres container per `mvn
  test` reactor run — the singleton-container pattern, see [`.claude/nav/adr-index.md`](../.claude/nav/adr-index.md))
- Nothing else needs to be running first — unlike Playwright, this does not need the app itself,
  SeaweedFS, or the persistent dev Postgres container

## Running

### Linux / WSL

```bash
bash integration-tests/run.sh                             # all tests
bash integration-tests/run.sh smoke                       # just PostgresContainerSmokeTest
bash integration-tests/run.sh AdvertisementRepositoryTest # one class by name
bash integration-tests/run.sh --sandbox smoke             # + this sandbox's Docker workarounds
bash integration-tests/run.sh --no-check TaxonRepositoryTest  # skip the staleness check below
```

[`run.sh`](run.sh) rebuilds the modules the tests compile against only when something they are built from
changed, so no manual flag is needed; `--no-check` skips that check and tests against whatever is already in
`~/.m2`, only for reproducing the behavior of an older build. A named test that ran no test fails the run.
See [`.claude/rules/integration-tests.md`](../.claude/rules/integration-tests.md) for the full rule.

### Windows

```bat
wsl bash integration-tests/run.sh
wsl bash integration-tests/run.sh AdvertisementRepositoryTest
```

The Windows entry point `scripts\build-and-test.bat` runs the unit and integration stages through `scripts\clean.bat --unit --integration`; it takes no single-class argument.

### Direct Maven (no script, no reports folder)

```bash
mvn -pl integration-tests -am test
```

`-am` also builds the starters `integration-tests` depends on from source; without it, Maven uses the starter JARs already installed in `~/.m2`.

### From an IDE (IntelliJ)

Run any `*Test` class directly via the gutter icon — no script needed. `SharedEnvConfig` resolves
the repo-root `.env` correctly even when IntelliJ sets the module directory (not the reactor root)
as the working directory (see [`.claude/nav/adr-index.md`](../.claude/nav/adr-index.md)). On a normal developer machine, no env
vars are required — the sandbox-only `--sandbox` workarounds (also documented there) do not apply.

## What `run.sh` does

1. Applies `--sandbox` workarounds if passed (`TESTCONTAINERS_RYUK_DISABLED=true`,
   `INTEGRATION_TESTS_POSTGRES_FIXED_PORT=25436` unless the caller set a port) — omit on a normal developer
   machine. Since Ryuk is disabled, also removes a Testcontainers container leaked on that port by a prior
   crashed run; containers on other ports belong to other runs and stay.
2. Installs the modules the tests compile against when their fingerprint differs from the last install.
3. Runs `./mvnw -pl integration-tests test` (those JARs come from `~/.m2`, no `-am`), optionally scoped to
   named test classes via `-Dtest=<ClassName> -Dsurefire.failIfNoSpecifiedTests=false`, and fails a named
   class that ran no test.
4. Streams full Maven/Testcontainers output live.
5. Writes `scripts/logs/integration-tests/run.log` (full output) and
   `integration-tests/reports/surefire/` (one `.txt`/`.xml` report per test class of this run).

---

## Test classes (`src/test/java/org/ost/integrationtests/`)

Paths are relative to that package; the `levelN/` prefix is the test level. Classes without a `levelN/` prefix are scaffolding.

| Class | Kind | What it covers |
|---|---|---|
| `PostgresContainerSmokeTest` | Testcontainers, no Spring context | The shared Postgres container starts and a Liquibase changelog applies to it |
| `SharedEnvConfigTest` | Plain JUnit | `SharedEnvConfig` walks up from a start directory to find the repo-root `.env`, using isolated temp directories |
| `level1/advertisement/AdvertisementRepositoryTest` | Testcontainers + Spring | `AdvertisementRepository`'s dynamic SQL (filter, sort, pagination, optimistic locking) against real production SQL |
| `level1/advertisement/AdvertisementRestoreRaceTest` | Testcontainers + Spring | Two restores of one deleted advertisement that overlap in time: exactly one brings it back and the version rises once |
| `level1/advertisement/AdvertisementServiceCategoryFilterTest` | Plain JUnit + Mockito | `AdvertisementService`'s query and count pass the taxon predicate from `TaxonPort` to the repository, including the no-restriction cases |
| `level1/advertisement/AdvertisementServiceHtmlSanitizationTest` | Plain JUnit + Mockito | The HTML sanitization policy and both description length limits of `AdvertisementService.save`, with a mocked repository |
| `level1/advertisement/AdvertisementSnapshotDtoTest` | Plain JUnit | `AdvertisementSnapshotDto.diff`, with no Spring context and no database |
| `level1/advertisement/AdvertisementStarterIndependenceTest` | Testcontainers + Spring | The advertisement starter starts, creates its own table without foreign keys and answers every read of its port without the user starter or its table |
| `level1/advertisement/AdvertisementTitleSearchIndexTest` | Testcontainers + Spring | The trigram index serves the advertisement title `ILIKE` search at 5000 rows |
| `level1/auth/ApiKeyHasherTest` | Plain JUnit | `ApiKeyHasher`, pure unit logic |
| `level1/auth/ApiKeyRepositoryTest` | Testcontainers + Spring | `ApiKeyRepository` lookups, per-owner scoping, revocation, the once-a-minute `last_used_at` touch and bulk deletion against real Postgres |
| `level1/auth/ApiKeyServiceTest` | Testcontainers + Spring | `ApiKeyService` create, resolve, list, revoke (including the not-found, already-revoked and concurrent-revoke cases) and delete-for-actor against real Postgres |
| `level1/auth/AuthServerPropertiesTest` | Plain JUnit | `AuthServerProperties` defaults the token lifetimes and audiences from the issuer, refuses audiences without the `/mcp` address and blank required values, and reads the signing key only as a Base64 PKCS#8 RSA key matching its public key |
| `level1/auth/CimdClientResolverTest` | Plain JUnit | `CimdClientResolver` reads a URL client's metadata document from a loopback stub: a valid document becomes a public PKCE client, and a document with a foreign scope, a confidential method, an unsafe or fragmented redirect address, a client id other than its own address, or a body that is not JSON is refused |
| `level1/auth/CimdDocumentFetcherTest` | Plain JUnit | `CimdDocumentFetcher` against a loopback stub: a 200 body is returned whole up to the size limit and one byte more fails, redirects are not followed, a 404 or 410 is reported as gone, another non-200 status fails, a slow server fails within the deadline, a blocked address is refused, and the fetches beyond the permits are reported as busy |
| `level1/auth/CimdRegisteredClientRepositoryTest` | Testcontainers + Spring | `CimdRegisteredClientRepository` against real Postgres and a loopback document server: a fresh read is stored and cached, the stored copy stands in while a document is unreachable, a refused or unreachable document is not fetched again within its window, the per-address fetch limit refuses further fetches, and a client whose document was gone or invalid stays refused |
| `level1/auth/SignInClientPortImplTest` | Testcontainers + Spring | `SignInClientPortImpl` against real Postgres: a pending authorization names the host of its redirect address (the scheme alone for an app address), the host of a URL client id and the requested languages, and describes nothing for an unknown state or a state of another client or person |
| `level1/attachment/AttachmentCleanupServiceTest` | Plain JUnit + Mockito | `AttachmentCleanupService.cleanup` deletes DB rows before storage objects and commits them independently of storage deletes |
| `level1/attachment/AttachmentRepositoryTest` | Testcontainers + Spring | `AttachmentRepository` dynamic SQL: soft-delete visibility, restore flow, retention cleanup selection and the `loadMediaStats` window query |
| `level1/attachment/AttachmentServiceTest` | Plain JUnit + Mockito | `commitTempUploadsQuiet` cleans up already-moved files when a mid-batch storage move fails |
| `level1/attachment/AttachmentServiceTransactionTest` | Testcontainers + Spring | A failing `captureMediaChanges` rolls back the `save` in `AttachmentService.upload` on a real Postgres transaction |
| `level1/attachment/AttachmentSnapshotRepositoryTest` | Testcontainers + Spring | The snapshot URL-history round-trip, the `findChanges` schema-version envelope and `deleteOlderThan` retention cutoff |
| `level1/attachment/AttachmentSnapshotServiceTest` | Plain JUnit + Mockito | `AttachmentSnapshotService` filename resolution: the real filename versus the URL-segment fallback, and duplicate original filenames resolved independently |
| `level1/audit/AuditLogRepositoryTest` | Testcontainers + Spring | The `version`-numbering subqueries of `findTimeline()` and `getSnapshotContent()` break `created_at` ties by `id`, and `getSnapshotContent()` returns a snapshot only for its own entity id and type |
| `level1/contact/ContactInfoDtoTest` | Plain JUnit | `ContactInfoDto.presentChannels`, pure field inspection |
| `level1/contact/ContactRepositoryTest` | Testcontainers + Spring | `ContactRepository` against real Postgres; entity ids are synthetic longs because the contact tables carry no FK |
| `level1/contact/ContactServiceTest` | Testcontainers + Spring | The `ContactService.save` upsert, which looks up an existing row by `(entityType, entityId)` itself |
| `level1/core/ChangeEntryTest` | Plain JUnit | `ChangeEntry`'s field-name query, renaming, replacing and plain-text flattening for each variant, with no Spring context and no database |
| `level1/core/InMemoryCounterTest` | Plain JUnit | A count reads a key without creating an entry, an increment is per key, an increment below a maximum adds one only while the count is under it (and exactly the maximum succeed when many threads try at once), and clear forgets only that key |
| `level1/core/RateLimitDefinitionTest` | Plain JUnit | A limit hands its name and window to the counter that holds its counts and refuses a maximum or a window that is not positive |
| `level1/core/RateLimiterTest` | Plain JUnit | The threshold, per-key isolation, the retry-after window, `acquire` (counts and refuses at the maximum, adds nothing when refused, fails when the counter fails), clear and `recordAttempt`; a limiter uses the counter of the installed port, else counts in memory |
| `level1/core/SqlColumnTest` | Plain JUnit | `SqlColumn` writes `alias.column` and refuses any alias or column that is not a lower-case identifier |
| `level1/counter/CounterContract` | Test helper (not a test) | The promises every counter keeps, run by the in-memory and the database counter |
| `level1/counter/DatabaseCounterContractTest` | Testcontainers + Spring | The counter of the installed `CounterPort`, kept in Postgres, keeps the promises of `CounterContract`: an unknown key counts zero, an increment counts, `tryIncrement` adds up to the maximum and then refuses without adding, keys are independent, clear forgets one key |
| `level1/counter/DatabaseCounterTest` | Testcontainers + Spring | Two services on one database share a limit, many threads give exactly the maximum, a transaction that holds the last attempt blocks the second until it commits and the second is refused, no key is stored in clear, an expired window starts again, a limit name issued twice is refused |
| `level1/counter/InMemoryCounterContractTest` | Plain JUnit | The in-memory counter keeps the same promises of `CounterContract` |
| `level1/feedback/FeedbackCommentSnapshotDtoTest` | Plain JUnit | `FeedbackCommentSnapshotDto.diff`, pure field comparison |
| `level1/feedback/FeedbackEditableTest` | Plain JUnit | An entry is editable only while it is inside the edit window and not hidden by moderation, with no Spring context and no database |
| `level1/feedback/FeedbackModerationStatusTest` | Plain JUnit | `FeedbackModerationStatus.isHidden`, a pure predicate over the enum constants |
| `level1/feedback/FeedbackRepositoryTest` | Testcontainers + Spring | `FeedbackRepository` against real Postgres; entity ids are synthetic longs because the polymorphic `entity_id` columns carry no FK |
| `level1/feedback/FeedbackServiceAuthorLookupTest` | Plain JUnit + Mockito | The author search of the moderation queue filters by the ids the user port returns for that name, deleted accounts included |
| `level1/feedback/FeedbackAggregateRaceTest` | Testcontainers + Spring | Two feedback writes of one entity that overlap (two creations, an edit with a creation, a flag with a creation) leave an aggregate equal to the stored reviews, and a write for another entity does not wait for the open transaction; uses `OverlappingTransactions` from `support/` |
| `level1/feedback/FeedbackServiceTest` | Testcontainers + Spring | Sanitization, edit-window enforcement and the aggregate recompute in `FeedbackService.save`, `saveComment` and `deleteComment` |
| `level1/feedback/FeedbackSnapshotDtoTest` | Plain JUnit | `FeedbackSnapshotDto.diff`, pure field comparison |
| `level1/promotion/PromotionPlacementRepositoryTest` | Testcontainers + Spring | `PromotionPlacementService` and `PromotionPlacementRepository` against real Postgres; ids are synthetic longs because `promotion_placement` has no FK |
| `level1/promotion/PromotionReasonTest` | Plain JUnit | The ranks that order promoted entries, and the scope that restricts and pins nothing |
| `level1/providerprofile/ProviderProfileRepositoryTest` | Testcontainers + Spring | `ProviderProfileRepository` against real Postgres, booting the user starter for the real user rows it creates as profile owners |
| `level1/providerprofile/ProviderProfileServiceTest` | Plain JUnit + Mockito | SUPPORT-privilege authorization, HTML sanitization and `TaxonPort` filter resolution in `ProviderProfileService` |
| `level1/providerprofile/ProviderProfileSnapshotDtoTest` | Plain JUnit | `ProviderProfileSnapshotDto.diff`, plus a Jackson polymorphic (de)serialization round-trip |
| `level1/providerprofile/ProviderProfileStarterIndependenceTest` | Testcontainers + Spring | The provider profile starter starts, creates its own table without foreign keys and answers every read of its port without the user starter or its table |
| `level1/query/EndOfDayBindTest` | Testcontainers, no Spring context | How Postgres binds the last instant of a day: nanoseconds round up to the next midnight, microseconds stay in the day |
| `level1/taxon/SqlPredicateTest` | Plain JUnit | `SqlPredicate` refuses text and parameter names that could carry a value or a second statement, and wraps itself as an AND clause |
| `level1/taxon/TaxonAssignmentRepositoryTest` | Testcontainers + Spring | `TaxonAssignmentRepository` on real PostgreSQL: idempotent `assign`, `unassign`, the entity lookups and `countByTaxonIds` |
| `level1/taxon/TaxonAssignmentServiceTest` | Plain JUnit + Mockito | `TaxonAssignmentService.replaceAssignments` refuses an unknown taxon id and an id of another type than listed and assigns nothing, assigns each new id when all are as listed, and clears the type absent from the map |
| `level1/taxon/TaxonCategoryAndCityPredicateTest` | Testcontainers + Spring | The predicate `Taxon` builds for a consumer's statement, run against a table the test owns, the way a consumer appends it |
| `level1/taxon/TaxonPortManagementPageTest` | Testcontainers + Spring | `TaxonPort.getPageByType` and `countByType` agree on a filter and return localised entries with their times, the name sort and the name filter work in either language, `getAllByType` follows the alphabet of the requested locale; `getUsageCounts` counts only the given ids |
| `level1/taxon/TaxonPortTranslationFallbackTest` | Testcontainers + Spring | The translation fallback of `TaxonPort.findById` (requested locale, default locale, first available, blank), tested through the public port |
| `level1/taxon/TaxonRepositoryTest` | Testcontainers + Spring | `TaxonRepository`: the bulk lookups include soft-deleted rows, the stale-version save, soft delete and restore, and the page and count of `findAllByType` with its sort and its name, state and period filters |
| `level1/taxon/TaxonRestoreConcurrencyTest` | Testcontainers + Spring | Two sessions restoring the same deleted taxon at once: the one that waits for the row changes nothing and the version grows once |
| `level1/taxon/TaxonServiceRestoreRaceTest` | Plain JUnit + Mockito | A restore that loses the race fails and records no audit entry |
| `level1/taxon/TaxonServiceTest` | Testcontainers + Spring | `TaxonService.update` keeps `deleted_by` on an already soft-deleted taxon |
| `level1/taxon/TaxonSnapshotDtoTest` | Plain JUnit | `TaxonSnapshotDto.diff`, with no Spring context and no database |
| `level1/user/EmailAddressTest` | Plain JUnit | `EmailAddress` is held trimmed and lower-cased, so every spelling of one address is equal, and a null value is refused |
| `level1/user/SettingsSnapshotDtoTest` | Plain JUnit | `SettingsSnapshotDto.diff`, pure field comparison |
| `level1/user/PasswordSignInTest` | Testcontainers + Spring | A password sign-in over `UserAutoConfiguration` returns the decimal user id as the principal name |
| `level1/user/UserExternalIdentityRepositoryTest` | Testcontainers + Spring | External identities: lookup, one subject per account and issuer under concurrency, duplicate links refused, a deleted account resolving to nobody, rows removed on soft delete and purge |
| `level1/user/UserPreferencesRepositoryTest` | Testcontainers + Spring | `UserPreferencesRepository`: optimistic locking embedded in the `settings` JSONB `version` field, and locale persistence |
| `level1/user/AdministratorSetRaceTest` | Testcontainers + Spring | The last active administrator cannot be deleted or demoted, also when two administrators delete or demote each other at the same time (exactly one succeeds); a non-administrator can always be deleted and a role change that keeps an administrator is allowed |
| `level1/user/UserRegistrationRaceTest` | Testcontainers + Spring | Sign-ups are serialized: a registration waits while another one holds the registration lock, and concurrent sign-ups from one address never exceed the hourly cap |
| `level1/user/BootstrapAdministratorChangelogTest` | Testcontainers | The one-time administrator changeset of the user changelog, on a database of its own: it creates the account once with its preferences row and a password that authenticates, creates nothing when no administrator is configured, and a second run with another address changes nothing |
| `level1/user/RegistrationPropertiesTest` | Plain JUnit | The bootstrap administrator settings: address and bcrypt hash set together or not at all, a non-bcrypt hash is invalid, the changelog parameters carry the normalized address |
| `level1/user/UserRepositoryTest` | Testcontainers + Spring | `UserRepository.updateProfile` applies optimistic locking and cannot change `email` or `passwordHash`; the lookup of ids by name keeps soft-deleted accounts |
| `level1/user/UserServiceTest` | Plain JUnit + Mockito | The registration rate-limit counter in `UserService.register`: keyed on the client IP, counts only `DuplicateKeyException` failures, throws `TooManyAttemptsException` at the threshold; the hourly cap of successful registrations per address; `delete` and `save` refuse a soft-deleted user; `delete` soft-deletes with a pre-delete snapshot; `purge` removes each id's preferences and row |
| `level1/user/UserSettingsDtoTest` | Plain JUnit | Builder-based deserialization applies the `@Builder.Default` page sizes when a JSON payload omits the key, and keeps the values it carries |
| `level2/orchestrator/AbstractOrchestratorTransactionTest` | Testcontainers + Spring (abstract base) | The shared context of the all-or-nothing delete tests: the orchestrator over the user, taxon, provider profile, contact, feedback and promotion starters, the shell's hooks mocked, and an empty database before every test |
| `level2/orchestrator/ConcurrentCleanupTest` | Testcontainers + Spring | Every scheduled cleanup run twice with overlapping transactions: neither run fails, expired rows are gone, recent ones stay |
| `level2/orchestrator/FeedbackAccessServiceTest` | Testcontainers + Spring | `FeedbackAccessService`'s merged moderation queue (filter, sort, status transitions) across real starters |
| `level2/orchestrator/FeedbackCommentWriteServiceTest` | Testcontainers + Spring | The owner check of `FeedbackCommentWriteService`, composed through real domain starters |
| `level2/orchestrator/OptionalStarterAbsenceTest` | Testcontainers + Spring | The orchestrator and domain starters start against real Postgres with each optional starter's configuration left out, and its ports and services report unavailable (available with every starter present); without the counter module limits are counted in the memory of the instance |
| `level2/orchestrator/ProviderProfileDeleteTransactionTest` | Testcontainers + Spring | Deleting a provider profile is all-or-nothing: a rejected or failing delete leaves the profile, its contact, reviews, replies and rating summary in place |
| `level2/orchestrator/ProviderProfileFeedbackCreateVsDeleteTest` | Testcontainers + Spring | A review written while its provider profile is being deleted is either refused or removed with the profile, never left behind |
| `level2/orchestrator/ProviderProfileReplyVsDeleteTest` | Testcontainers + Spring | A reply written while its provider profile is being deleted is either refused or removed with the profile, never left behind |
| `level2/orchestrator/UserDeleteTransactionTest` | Testcontainers + Spring | Deleting a user is all-or-nothing: a failing account delete leaves the provider profile in place, and a deleted administrator holds no rights (shares its context with the profile delete test through `AbstractOrchestratorTransactionTest`) |
| `level2/restapi/DevToolsConfigTest` | Spring MockMvc (full stack) | The REST and MCP flow runner pages and their Postman collections are served only when `marketplace.dev-tools.enabled` is true |
| `level2/restapi/DelegatedPassRightsTest` | Spring MockMvc (full stack) | Every role decision refuses a pass of an administrator or moderator while their API key keeps its rights; with a pass the own content is allowed and no account can be deleted |
| `level2/restapi/RestAdvertisementRestoreTest` | Spring MockMvc (full stack) | Restoring a deleted advertisement through the real REST stack: what comes back, and what a refused restore leaves untouched |
| `level2/restapi/RestAssistantLimitTest` | Spring MockMvc (full stack) | The daily limits of a delegated pass over the real REST chain and the counters in the database: three advertisements created and two deleted per account, two provider profiles created and five deleted; of two overlapping creations at the limit one passes (that case calls the save service) |
| `level2/restapi/RestCreationChannelTest` | Spring MockMvc (full stack) | The creation channel of advertisements and provider profiles: API for a pass or key request, SITE for a direct save, kept by edits and restores and never exposed by the REST API |
| `level2/restapi/RestJwtAuthenticationTest` | Spring MockMvc (full stack) | Signed passes against a stub key address: accepted ones read and write own content; every wrong claim or signature and a deleted account are refused; an unreachable key address answers 503 while API keys still work; a pass for the MCP audience is accepted, and start-up does not call the key address; scope, credential management and the write limit |
| `support/PassIssuerStub` | Test helper (not a test) | Signs passes with its own RSA key and publishes that key at a loopback stub address for the signed-pass tests |
| `support/CounterPorts` | Test helper (not a test) | A counter port factory with no port installed, so the limiters count in memory |
| `support/TestImages` | Test helper (not a test) | A minimal valid PNG for tests that upload a photo |
| `level2/restapi/OptionalStarterRestAbsenceTest` | Spring MockMvc (full stack) | With each optional starter left out every REST operation answers without a server fault or a refusal of the signed-in administrator, the operations that need it answer 503, and an advertisement, a provider profile and a category are created, changed and deleted; review and reply changes, history restores and a gallery delete answer 503 without their starter |
| `level3/auth/AuthorizationServerLimitsTest` | Testcontainers + Spring | The sign-in server's per-address limits over real HTTP: registrations over the limit get 429, fetches of URL client documents over the limit get 429, a fetch caused by a Basic header or by any client endpoint counts against the same limit, and requests that cause no fetch count nothing |
| `level3/auth/SharedCountersWiringTest` | Testcontainers + Spring | The limits of the REST stack and the sign-in server take their counters from the installed port, each under its own name |
| `level3/auth/WebChatScenarioTest` | Testcontainers + Spring | An assistant's whole path with the real sign-in server, `/mcp` and REST in one context: it reads anonymously, finds the sign-in server from the refusal of its first write, signs in, writes, recovers from a validation error and keeps writing after a restart; an assistant that names no scope is granted the own-content scope, and a pass without that scope reads but cannot write |
| `level3/mcp/AbstractMcpEndToEndTest` | Testcontainers + Spring | The MCP endpoint over real HTTP with JSON-RPC: `tools/list` matches the live OpenAPI operation ids, and a subset of tools is invoked through the loopback REST call |
| `level3/mcp/McpEndToEndTest` | Testcontainers + Spring | Those checks in the default server mode, with a session |
| `level3/mcp/McpStatelessEndToEndTest` | Testcontainers + Spring | Those checks in the stateless server mode the cluster uses |
| `level3/mcp/McpPassAuthenticationTest` | Testcontainers + Spring | The MCP end-to-end checks with an issuer set: the protected-resource metadata, 401 with `resource_metadata` for a bad, expired or foreign-audience pass, a valid pass reaching a tool through REST, the API key path unchanged and an anonymous call of a tool that is not a public operation asked to sign in |
| `level3/mcp/McpLazySignInTest` | Testcontainers + Spring | The MCP end-to-end checks with an issuer set plus the lazy sign-in: the public tools equal the operations without a security requirement in the live OpenAPI, an anonymous read, registration and contact reveal reach REST, an anonymous secured write or oversized body gets 401 with `resource_metadata` and `scope`, and a write with an API key or a valid pass reaches REST |
| `level3/mcp/McpToolRightsTest` | Testcontainers + Spring | The MCP tool descriptions against REST: tools described as role-only or key-only refuse an administrator's sign-in pass and do not refuse that administrator's API key, and a refused review of one's own provider profile carries the server's reason |
| `level3/restapi/OperationCoverageTest` | Plain JUnit | Fails the build when an HTTP-mapped REST operation is neither reached by a scenario nor listed, with a reason, in the allow-list |
| `level3/restapi/AdvertisementAuthorizationScenarioTest` | Spring MockMvc (full stack) | Cross-user ownership checks and an optimistic-locking conflict, against persisted rows |
| `level3/restapi/AdvertisementMatrixScenarioTest` | Spring MockMvc (full stack) | Every advertisement operation across the anonymous, owner, stranger, moderator and administrator roles, with validation and precondition edges |
| `level3/restapi/AdvertisementMediaMatrixScenarioTest` | Spring MockMvc (full stack) | Every advertisement media operation (gallery list, upload, video link, item delete) across four roles, with validation edges |
| `level3/restapi/AdvertisementMediaScenarioTest` | Spring MockMvc (full stack) | An advertisement's photo and video gallery through its media endpoints, with the gallery's history and restore |
| `level3/restapi/AdvertisementPaginationScenarioTest` | Spring MockMvc (full stack) | The filter, sort and pagination requests of `GET /api/advertisements` against real data, for every field the UI query bar exposes |
| `level3/restapi/ApiAuthenticationChainScenarioTest` | Spring MockMvc (full stack) | Which credential each endpoint accepts on the real security chains, the failed-login limit on API-key issuance, that a password with edge spaces is kept as typed, and that the bearer token filter and the write limit filter are no servlet filter beans outside those chains |
| `level3/restapi/ApiKeyMatrixScenarioTest` | Spring MockMvc (full stack) | API-key issuance, listing and revocation across the anonymous, bearer and basic credential shapes |
| `level3/restapi/ApiWriteRateLimitScenarioTest` | Spring MockMvc (full stack) | The per-account write limit on the bearer chain: 429 on the 61st write in a minute, while reads and other accounts pass |
| `level3/restapi/AuditHistoryScenarioTest` | Spring MockMvc (full stack) | Who may read per-entity history, the global timeline and a snapshot, and restoring a snapshot through a normal update |
| `level3/restapi/AuditTimelineMatrixScenarioTest` | Spring MockMvc (full stack) | The global audit timeline across the anonymous, moderator and administrator roles, with its sort, filter and paging validation |
| `level3/restapi/ContactMatrixScenarioTest` | Spring MockMvc (full stack) | Every contact operation (channel lists, reveals, view counts) across four roles, with validation and rate-limit edges |
| `level3/restapi/ContactScenarioTest` | Spring MockMvc (full stack) | Public contact channels and rate-limited reveals, owner-only view counts, and an advertisement showing its owner's profile contact |
| `level3/restapi/FeedbackMatrixScenarioTest` | Spring MockMvc (full stack) | Every feedback operation across the anonymous, owner, reviewer, moderator, stranger and administrator roles, with validation and precondition edges |
| `level3/restapi/FeedbackScenarioTest` | Spring MockMvc (full stack) | Provider-profile reviews: public list and aggregate, one review per user, owner-only replies, author-only edits, flags and the daily review limit |
| `level3/restapi/ModerationMatrixScenarioTest` | Spring MockMvc (full stack) | Every moderation operation across five roles, with filter validation and decision edges |
| `level3/restapi/ModerationScenarioTest` | Spring MockMvc (full stack) | The moderation queue of flagged reviews and replies, approve and confirm-violation decisions, and the access rules around them |
| `level3/restapi/MyAccountMatrixScenarioTest` | Spring MockMvc (full stack) | The caller's own account operations (language switch, page-size settings) with validation, precondition and authentication edges |
| `level3/restapi/PromotedProviderProfileScenarioTest` | Spring MockMvc (full stack) | Promoted provider profiles inside the ordinary list: badge fields, default order, filter and sort, and the reaction to review changes and deletion |
| `level3/restapi/ProviderProfileAuthorizationScenarioTest` | Spring MockMvc (full stack) | Provider-profile ownership rules: non-owners are forbidden from writes, the owner and an administrator may update, and a non-owner cannot restore a snapshot |
| `level3/restapi/ProviderProfileMatrixScenarioTest` | Spring MockMvc (full stack) | Every provider-profile operation across the anonymous, owner, stranger, moderator and administrator roles |
| `level3/restapi/ProviderProfilePaginationScenarioTest` | Spring MockMvc (full stack) | Filter, sort and pagination of `GET /api/provider-profiles` against real data, one profile per actor |
| `level3/restapi/ProviderProfileScenarioTest` | Spring MockMvc (full stack) | Creating a provider profile with real taxon category and city ids, and the category and city names resolving from real taxon data |
| `level3/restapi/PublicEndpointsScenarioTest` | Spring MockMvc (full stack) | Unauthenticated infrastructure endpoints: the health probe and the sitemap |
| `level3/restapi/RequestValidationScenarioTest` | Spring MockMvc (full stack) | An unknown category or city id on an advertisement or provider profile and a missing `If-Match` header are a 400 in the error format, never a server error |
| `level3/restapi/SnapshotRestoreScenarioTest` | Spring MockMvc (full stack) | Restoring advertisements, taxons and users to a recorded snapshot through their REST restore endpoints, and that a snapshot of another advertisement answers 404 and leaves the target unchanged |
| `level3/restapi/TaxonAdminScenarioTest` | Spring MockMvc (full stack) | Privilege checks on taxon writes, and locale fallback to English for an unrequested locale |
| `level3/restapi/TaxonCatalogScenarioTest` | Spring MockMvc (full stack) | The taxon catalog over REST: public listing by type and locale, admin and moderator updates with optimistic locking, history and snapshot restore |
| `level3/restapi/TaxonMatrixScenarioTest` | Spring MockMvc (full stack) | Every taxon operation across the anonymous, plain, moderator and administrator roles, with validation and precondition edges |
| `level3/restapi/UserAdminScenarioTest` | Spring MockMvc (full stack) | Role rules on user management: who may change a role, delete an account, and switch language |
| `level3/restapi/UserApiKeyAdvertisementScenarioTest` | Spring MockMvc (full stack) | Create user, issue an API key, create several advertisements, end to end |
| `level3/restapi/UserMatrixScenarioTest` | Spring MockMvc (full stack) | Every user operation across five roles, with validation, precondition and rate-limit edges |
| `level3/restapi/UserPaginationScenarioTest` | Spring MockMvc (full stack) | The full filter, sort and pagination spectrum of the users endpoint, for every field the UI query bar exposes |
| `level3/restapi/UserRegistrationScenarioTest` | Spring MockMvc (full stack) | Registering the same email twice against a real unique index, and the `DuplicateKeyException` mapping end to end |
| `level3/restapi/UserSettingsScenarioTest` | Spring MockMvc (full stack) | The caller's paginated-list settings over REST: ETag read, optimistic-locked save and snapshot restore (each answer carries the ETag of the state it returns), per-user history |

### `PostgresContainerSmokeTest`

| Test | Verifies |
|---|---|
| container starts, changelog applies, verification query succeeds | Testcontainers container lifecycle + Liquibase mechanics work end-to-end — the load-bearing assumption every other test class in this module depends on |

### `level1/advertisement/AdvertisementRepositoryTest`

Boots both `advertisement-spring-boot-starter` and `user-spring-boot-starter`'s real
autoconfiguration in one Spring context, since the test creates real user rows as advertisement owners (`advertisement.created_by` → `user_information.id` has no SQL-level FK, and the advertisement starter does not depend on the user starter). Uses `RepositoryTestSupport` + `TestDataCleaner` (see [`.claude/rules/integration-tests.md`](../.claude/rules/integration-tests.md) "Reusable test support (steps/blocks)").

| Test | Verifies |
|---|---|
| `save_and_findAdvertisementById_returnsPersistedRow` | Save + find-by-id round-trip, including `createdBy`/`version` populated correctly |
| `save_staleVersion_throwsStaleWriteException` | Optimistic locking rejects a `save()` update carrying a stale `version` (native Spring Data JDBC `@Version` check on `AdvertisementCrudRepository.save()`, caught and rethrown as `StaleWriteException`) |
| `findByFilter_titleFilter_returnsOnlyMatchingRows` | `SqlFilterBuilder`'s title `ILIKE` filter matches only the intended rows |
| `findByFilter_emptyFilter_returnsAllRows` | An empty filter returns every non-deleted row, no accidental narrowing |
| `findByFilter_sortByTitle_ordersAscending` | `OrderByBuilder` produces a correct `ORDER BY` for a title sort |
| `findByFilter_pagination_respectsLimitAndOffset` | `PaginationSqlBuilder`'s `LIMIT`/`OFFSET` clause slices correctly across pages |
| `softDelete_staleVersion_throwsStaleWriteException` | Optimistic locking rejects a `softDelete()` call with a stale `version` |
| `softDelete_currentVersion_succeedsAndExcludesRowFromFilter` | A correct-version `softDelete()` succeeds and the row disappears from subsequent filtered queries |

### `level1/advertisement/AdvertisementSnapshotDtoTest`

No Spring context, no DB — `AdvertisementSnapshotDto.diff()` is pure `Objects.equals()` field
comparison building `ChangeEntry.FieldChange` records.

| Test | Verifies |
|---|---|
| `diff_noPrevious_returnsChangesForAllSetFields` | `diff(null)` treats a missing previous snapshot as "everything just got created" — a `FieldChange` per set field with `from=null`, not an empty list (the shape used for the creation-time diff) |
| `diff_identicalSnapshots_returnsNoChanges` | No spurious changes when nothing actually changed |
| `diff_titleChanged_returnsSingleFieldChange` | Title-only change produces exactly one `FieldChange` |
| `diff_descriptionChanged_returnsSingleFieldChange` | Description-only change produces exactly one `FieldChange` |
| `diff_categoryIdsChanged_returnsSortedJoinedStrings` | Category-id list changes render as sorted, comma-joined strings (not insertion order) |
| `diff_multipleFieldsChanged_returnsAllChangedFields` | Multiple simultaneous field changes all surface in one `diff()` call |
| `diff_categoryIdsAddedFromEmpty_fromIsEmptyString` | Going from no categories to some categories renders `from=""`, not `from=null` |
| `expandWithChanges_listChangeForCategoryIds_replacesTheRawCategoryRow` | A list change of the category field replaces that field's raw row in the expanded list, and the other rows stay |
| `constructor_categoryIdsAlwaysSorted_regardlessOfInputOrder` | The record's compact constructor normalizes `categoryIds` ordering regardless of insertion order |
| `constructor_nullCategoryIds_defaultsToEmptyList` | A `null` `categoryIds` argument never leaks a `null` into the record — defaults to `List.of()` |

### `level1/taxon/TaxonRepositoryTest`

| Test | Verifies |
|---|---|
| `save_staleVersion_throwsStaleWriteException` | Optimistic locking rejects a `save()` update carrying a stale `version` (native Spring Data JDBC `@Version` check on `TaxonCrudRepository.save()`, caught and rethrown as `StaleWriteException`) |
| `findByIds_includesSoftDeletedRows` | A soft-deleted taxon id is deliberately still returned by the bulk lookup — `findByIds()` has no `deleted_at` filter, by design (its only caller, `DefaultTaxonPort.indexById()`, needs deleted taxons visible; see [`.claude/rules/taxon-spring-boot-starter.md`](../.claude/rules/taxon-spring-boot-starter.md)) |
| `findByIds_returnsActiveRows` | Non-deleted rows come back correctly alongside the deleted ones |
| `restore_deletedTaxon_changesOneRowAndAnImmediateSecondRestoreChangesNone` | `restore` is a conditional update: it changes one row and raises the version once, and an immediate second restore changes none |
| `restore_activeTaxon_changesNoRow` | `restore` of a taxon that is not deleted changes no row |
| `softDelete_alreadyDeletedTaxon_withItsCurrentVersion_isRefusedAndKeepsTheFirstDeleter` | A repeated delete of a deleted taxon is refused even with its current version and keeps the first deleter |
| `findTypesByIds_returnsEachTypeIncludingSoftDeletedAndLeavesOutUnknownIds` | The type lookup lists each known id, soft-deleted ones included, and leaves unknown ids out |
| `findExistingIds_includesSoftDeletedTaxaAndLeavesOutUnknownIds` | The existence check counts soft-deleted taxa and leaves unknown ids out |
| `findAllByType_appliesPageSizeAndSort` | A page of `findAllByType` has the requested size and offset in the requested sort |
| `findAllByType_unpaged_returnsEveryRow` | An unpaged call returns every row of the type |
| `findAllByType_sortByCreatedAt_tiedRows_usesIdAsStableTiebreaker` | Rows with the same creation time keep a stable order by id |
| `findAllByType_sortByUpdatedAt_tiedRows_usesIdAsStableTiebreaker` | Rows with the same update time keep a stable order by id |
| `findAllByType_andCount_filterBySoftDeleteState` | The state filter (active, deleted, all) narrows the page and the count alike |
| `findAllByType_nameFilter_matchesAPartOfTheNameInAnyLanguage_ignoringCase` | The name filter matches a part of a name in any language, ignoring case |
| `findAllByType_nameFilter_treatsLikeCharactersAsText` | `%` and `_` in the name filter are matched as text |
| `findAllByType_sortByName_ordersByTheEnglishName_ignoringCase` | The name sort orders by the English name, ignoring case |
| `findAllByType_sortByName_followsTheAlphabetOfTheRequestedLocale` | Seven entries created out of order come back in the Ukrainian alphabet for `uk` and in the English one for `en` |
| `findAllByType_sortByName_descending_reversesTheOrder` | A descending name sort reverses the Ukrainian order |
| `findAllByType_sortByName_regionLocale_isTheSameAsItsLanguage` | `uk-UA` sorts as `uk` |
| `findAllByType_sortByName_languageWithoutOwnCollation_usesTheFallbackNamesInTheRootOrder` | A language without its own collation (German, the root locale) sorts the fallback names in the root order |
| `findAllByType_sortByName_withoutTheRequestedTranslation_usesTheFallbackNameThenAnyName` | An entry without the requested translation sorts by the fallback name, then by any name |
| `findAllByType_sortByName_withoutAnyTranslation_isLastInBothDirections` | An entry with no translation at all comes last in both directions |
| `findAllByType_sortByName_inUkrainian_ignoresCase` | The Ukrainian sort ignores case |
| `findAllByType_sortByName_equalNames_areOrderedByIdNewestFirst` | Equal names are ordered by id, newest first |
| `findAllByType_andCount_filterByCreatedAndUpdatedPeriods_boundsIncluded` | The created and updated period filters include their bounds and narrow the page and the count alike |

### `level1/taxon/TaxonPortManagementPageTest`

| Test | Verifies |
|---|---|
| `getPageByType_andCountByType_agreeOnTheFilter_andReturnLocalisedEntriesWithTimes` | The page and the count apply the same filter, and an entry carries its name in the requested locale and its creation and update times |
| `getPageByType_sortedByName_showsAndOrdersTheNamesOfTheRequestedLocale` | A page sorted by name shows the names of the requested locale and orders them by it |
| `getAllByType_ordersTheNamesOfTheRequestedLocaleAsItsAlphabetReadsThem` | `getAllByType` returns seven entries created out of order in the Ukrainian alphabet for `uk` and in the English one for `en` |
| `getPageByType_nameFilterInEitherLanguage_showsTheNamesAndOrderOfTheRequestedLocale` | A name filter written in either language finds the entry, which is shown with the name and in the order of the requested locale, and the count agrees |
| `getUsageCounts_countsOnlyTheGivenIds` | Usage counts cover only the ids asked for |

### `level1/taxon/TaxonPortTranslationFallbackTest`

Fixture setup uses `TaxonRepository`/`TaxonTranslationRepository` directly (bypassing
`TaxonService.create()`'s validation) to reach incomplete-translation states the public API alone
can't produce.

| Test | Verifies |
|---|---|
| `findById_requestedLocaleAvailable_returnsRequestedTranslation` | Exact-match tier: requested locale's own translation wins |
| `findById_requestedLocaleMissing_fallsBackToConfiguredDefaultLocale` | Missing requested locale falls back to `TaxonProperties.defaultLocale` |
| `findById_requestedAndDefaultLocaleMissing_fallsBackToFirstAvailableTranslation` | Both missing falls back to whichever translation exists |
| `findById_noTranslationsAtAll_returnsBlankNameNotError` | Zero translations is a blank name, not an exception |

### `level1/user/UserRepositoryTest`

| Test | Verifies |
|---|---|
| `save_staleVersion_throwsStaleWriteException` | Optimistic locking rejects a `save()` update carrying a stale `version` (native Spring Data JDBC `@Version` check on `UserCrudRepository.save()`, caught and rethrown as `StaleWriteException`) |
| `updateProfile_staleVersion_throwsStaleWriteException` | Optimistic locking rejects a stale-`version` profile update |
| `updateProfile_currentVersion_succeedsAndUpdatesNameAndRole` | Correct-version update succeeds |
| `updateProfile_cannotAlterEmailOrPasswordHash` | `UserProfileUpdate`'s narrower entity (no `email`/`passwordHash` mapped properties) structurally cannot touch those columns, even if attempted — see [`.claude/rules/user-spring-boot-starter.md`](../.claude/rules/user-spring-boot-starter.md) |

### `level1/user/UserServiceTest`

| Test | Verifies |
|---|---|
| `register_success_savesUser` | Baseline: a normal registration succeeds |
| `register_duplicateEmail_incrementsAttemptsAndPropagatesException` | A duplicate-key failure counts toward the rate-limit bucket and still propagates |
| `register_thresholdReached_throwsTooManyAttemptsException_beforeAttemptingSave` | Once the threshold is hit, the save is never attempted — fails fast |
| `register_successAfterDuplicateKeyFailures_doesNotResetAttempts` | The register/login rate-limit asymmetry: unlike login, a successful registration does **not** reset the IP's attempt counter |
| `register_differentIpsTrackedSeparately` | Two different IPs never share a rate-limit bucket |
| `register_passwordWithEdgeSpaces_isHashedAsTyped` | The password reaches the encoder exactly as typed, edge spaces included |
| `register_hourlyLimitReached_refusesAndSavesNothingMore` | Once the hourly cap of successful registrations is reached, a further sign-up from that address is refused and nothing more is saved |
| `register_hourlyLimitReached_otherAddressIsNotRefused` | The hourly cap is per address: another address still registers |
| `delete_userAlreadySoftDeleted_throwsNotFoundAndWritesNothing` | Deleting an already soft-deleted user is refused without a soft delete or an audit entry |
| `save_softDeletedUser_throwsNotFoundAndUpdatesNothing` | Saving a soft-deleted user is refused and updates nothing |
| `delete_softDeletesAndCapturesDeletionWithPreDeleteSnapshot` | Delete is a soft delete, and the audit entry captures the snapshot taken before it |
| `purge_deletesEachIdsPreferencesAndRow` | Purge removes each given id's preferences and then its row |

### `level1/user/SettingsSnapshotDtoTest`

No Spring context, no DB — direct analogy with `AdvertisementSnapshotDtoTest`.

| Test | Verifies |
|---|---|
| `diff_noPrevious_returnsChangesForAllFields` | `diff(null)` reports all 7 page-size fields as changed |
| `diff_identicalSnapshots_returnsNoChanges` | No spurious changes when nothing actually changed |
| `diff_adsPageSizeChanged_returnsSingleFieldChange` | Only `adsPageSize` changing produces exactly one `FieldChange` |
| `diff_usersPageSizeChanged_returnsSingleFieldChange` | Only `usersPageSize` changing produces exactly one `FieldChange` |
| `diff_timelinePageSizeChanged_returnsSingleFieldChange` | Only `timelinePageSize` changing produces exactly one `FieldChange` |
| `diff_providerProfilesPageSizeChanged_returnsSingleFieldChange` | Only `providerProfilesPageSize` changing produces exactly one `FieldChange` |
| `diff_feedbackPageSizeChanged_returnsSingleFieldChange` | Only `feedbackPageSize` changing produces exactly one `FieldChange` |
| `diff_moderationPageSizeChanged_returnsSingleFieldChange` | Only `moderationPageSize` changing produces exactly one `FieldChange` |
| `diff_allFieldsChanged_returnsAllChangedFields` | Six fields changing (all but `taxonPageSize`) surface in one `diff()` call |
| `allFields_returnsEveryFieldWithNullOldValue` | `allFields()` lists every field with a `null` old value |

### `level1/user/UserSettingsDtoTest`

No Spring context, no DB.

| Test | Verifies |
|---|---|
| `deserialize_missingTimelinePageSizeKey_fallsBackToBuilderDefault` | A payload without `timelinePageSize` gets the builder default |
| `deserialize_missingProviderProfilesPageSizeKey_fallsBackToBuilderDefault` | A payload without `providerProfilesPageSize` gets the builder default |
| `deserialize_missingTaxonPageSizeKey_fallsBackToBuilderDefault` | A payload without `taxonPageSize` gets the builder default |
| `deserialize_allKeysPresent_usesProvidedValues` | Values the payload carries are kept |

### `level1/advertisement/AdvertisementServiceCategoryFilterTest`

Plain JUnit + Mockito, no Spring, no DB.

| Test | Verifies |
|---|---|
| `getFiltered_taxonPredicateResolved_passesPredicateToRepository` | A resolved taxon predicate is passed to the repository query |
| `getFiltered_taxonStarterAbsent_passesNullPredicateToRepository` | No taxon predicate reaches the repository when the taxon starter is absent |
| `getFiltered_noTaxonFilterRequested_passesNullPredicateToRepository` | No taxon predicate when the request has no category or city filter |
| `count_taxonPredicateResolved_passesPredicateToRepository` | Same delegation for `count()` |
| `count_taxonStarterAbsent_passesNullPredicateToRepository` | Same degradation for `count()` when the taxon starter is absent |
| `count_noTaxonFilterRequested_passesNullPredicateToRepository` | Same no-restriction behavior for `count()` |

### `level1/attachment/AttachmentSnapshotRepositoryTest`

Testcontainers + `@SpringBootTest` + `@MockitoBean`.

| Test | Verifies |
|---|---|
| `insert_and_getPrevUrls_roundTripsMultipleUrlsInOrder` | Multiple URLs in one snapshot round-trip in insertion order |
| `insert_and_getUrlsById_roundTripsUrls` | Lookup by entity and snapshot id returns the same URLs that were inserted |
| `getUrlsById_anotherEntityAnotherTypeOrMissingId_returnsEmpty` | A snapshot is not readable through another entity id, another entity type or a missing id |
| `getPrevUrls_noSnapshotExists_returnsEmpty` | No prior snapshot returns an empty result, not an exception |
| `deleteOlderThan_removesOnlyRowsOlderThanTheGivenDays` | Retention cleanup only removes rows past the cutoff, leaves recent ones |

### `level1/attachment/AttachmentSnapshotServiceTest`

Plain JUnit + Mockito, no Spring, no DB.

| Test | Verifies |
|---|---|
| `captureAndGetId_firstSnapshot_usesRealFilenameNotUuidKey` | A first snapshot resolves to the attachment's real filename, not its storage UUID key |
| `captureAndGetId_noMatchingAttachmentRow_fallsBackToUrlSegment` | No matching attachment row falls back to the URL's own filename segment |
| `getMediaStateForSnapshot_resolvesRealFilename` | Media-state lookup for a snapshot resolves the real filename the same way |
| `captureAndGetId_duplicateOriginalFilenamesAcrossUrls_bothResolveIndependently` | Two URLs sharing the same original filename resolve independently, no collision |

### `SharedEnvConfigTest`

Plain JUnit, no Spring, no DB.

| Test | Verifies |
|---|---|
| `require_envInStartDirectory_returnsValue` | `.env` found directly in the starting directory resolves the requested key |
| `require_envInParentDirectory_walksUpAndReturnsValue` | `.env` found by walking up parent directories still resolves |
| `require_noEnvFileWithinSearchRange_throwsIllegalStateException` | No `.env` anywhere in range fails fast |
| `require_envFilePresentButKeyMissing_throwsIllegalStateExceptionMentioningKey` | An `.env` that exists but lacks the requested key fails fast, naming the missing key |

### `level1/user/UserPreferencesRepositoryTest`

Testcontainers + `@SpringBootTest`.

| Test | Verifies |
|---|---|
| `saveSettings_freshActor_startsAtVersionZeroAndSucceeds` | A fresh actor's settings row starts at `version` 0 |
| `saveSettings_staleVersion_throwsStaleWriteException` | A stale `version` embedded in the `settings` JSONB column is rejected |
| `saveSettings_currentVersion_succeedsAndIncrementsVersion` | A correct `version` succeeds and increments — same optimistic-locking shape as `User.version`, but scoped to the JSONB column, not a SQL column |

---

## Adding a new scenario

1. Decide the kind: Testcontainers repository test (needs real SQL correctness) or plain unit test
   (pure logic, no DB).
2. Testcontainers: extend `AbstractPostgresIntegrationTest`, add the starter(s) you're testing as
   new `compile`-scope dependencies of `integration-tests/pom.xml` if not already present (never
   touch the starter's own pom), reuse `RepositoryTestSupport` + `TestDataCleaner` from
   `support/` if your test needs actor-row auditing or optional-port stubbing (see [`.claude/rules/integration-tests.md`](../.claude/rules/integration-tests.md) "Reusable test support (steps/blocks)" for the exact shape).
3. Plain unit test: just a normal JUnit 5 test class, no base class needed.
4. Place it in `src/test/java/org/ost/integrationtests/level<N>/<domain>/` (the level package says which layer it exercises).
5. Run with `bash integration-tests/run.sh <ClassName> --sandbox` (drop `--sandbox` on a
   normal developer machine).
6. Update the table above.
