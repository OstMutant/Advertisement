---
paths: ["integration-tests/**"]
---

## integration-tests

Sole home for every Testcontainers-based test that needs a real Postgres, across three levels —
domain starters never carry any of this, and neither do `marketplace-orchestrator`/
`marketplace-rest-api`. Owns both the shared scaffolding (container lifecycle, `.env` config) and
the actual test classes themselves.

Java package root: `org.ost.integrationtests`

**Level structure, one top-level package per level so the package itself signals which layer a test exercises:**
- **Level 1** — `org.ost.integrationtests.level1.<domain>` (e.g. `.advertisement`, `.user`) —
  repository tests against a single domain starter, the module's original and still primary
  purpose.
- **Level 2** — `org.ost.integrationtests.level2.orchestrator` — `marketplace-orchestrator`-level
  integration tests, composing multiple domain starters through a real use-case service instead of
  one starter's own repository.
  `OptionalStarterAbsenceTest` is the level 2 test of the start-up itself: it starts the orchestrator and the starters
  once per optional starter with that starter's configuration left out (a filtered class loader is not used: it breaks
  the proxies of the Spring Data repositories) and asserts the context starts and the ports and services of the missing starter
  report unavailable; with every starter present they report available.
  `level2.restapi.OptionalStarterRestAbsenceTest` does the same with the REST adapter and security in the context and calls
  every REST operation: none may end in a server fault or refuse the signed-in administrator, and the operations that need the
  missing starter must answer 503. It also creates, changes and deletes an advertisement, a provider profile and a category with
  valid requests and deletes a second user; a new write that calls several modules is added to these life cycles. A
  write that looks its target up first (review and reply changes, history restores, a gallery delete) has its own case
  with its starter left out; a new one is added there.
  `level1.<domain>.<Domain>StarterIndependenceTest` hides `user_information` inside a rolled-back transaction and calls every
  read of the starter's port; a new read of that port is added there.
  `ProviderProfileDeleteTransactionTest` pins that deleting a provider profile is one all-or-nothing unit: a stale version or a failing
  last step leaves the profile, its contact, its reviews, replies and rating summary in place; `UserDeleteTransactionTest` pins the same for deleting a user
  (a failing account delete leaves the provider profile). Both extend `AbstractOrchestratorTransactionTest`, which holds their shared context.
- **Level 3** — `org.ost.integrationtests.level3.restapi` — HTTP-level scenario tests against
  `marketplace-rest-api`'s controllers, real `MockMvc` bound to the real `WebApplicationContext`
  (`MockMvcBuilders.webAppContextSetup(...)`, real security filter chain included) driving real
  requests through the full stack (REST → orchestrator → starters → Postgres) end to end — no
  mocks anywhere in the chain. The REST stack class list has one home, `RestApiTestStack` (`support/`), shared by `@Level3ScenarioTest`, the signed-pass tests (which mint passes through `PassIssuerStub`) and the MCP end-to-end test. `RestApiTestAutoConfig` (`support/`) supplies the web/security/JSON
  autoconfiguration layer on top of `RepositoryTestAutoConfig`'s DB list.
- **Operation coverage (Level 3)** — `OperationCoverageTest` (runs last through `junit-platform.properties`' `ClassOrderer$OrderAnnotation`) fails the build when an HTTP-mapped operation of `org.ost.restapi` was never reached by a `@Level3ScenarioTest`, and logs the statuses seen per operation. `AbstractRestApiScenarioTest` records every request that reached a handler (method, path pattern, status) in `ExercisedOperations` (`support/`). A deliberate gap goes into `level3/operation-coverage-allowlist.txt` as `METHOD /path # reason`; an entry for an operation that is now covered or gone also fails the build. The test is skipped unless every Level 3 class ran, so a single-class `-Dtest` run stays green. Only a `@Level3ScenarioTest` class counts toward that coverage, also when a test of another level extends `AbstractRestApiScenarioTest`. The `*MatrixScenarioTest` classes cover, per operation, the roles, validation, `If-Match` (missing 400, stale 412), unknown id, conflict and rate-limit cases; every write with optimistic locking requires `If-Match`, and a missing header is a 400.

Levels 2 and 3 depend on `marketplace-orchestrator`/`marketplace-rest-api` as real compile-scope
dependencies (`integration-tests/pom.xml`) — this is the one place in the repo those two modules'
own code is imported by something other than `marketplace-app`, justified the same way Level 1's
starter dependencies already are: this module is never shipped or deployed, so it doesn't
participate in the production dependency graph the "no direct imports between sibling modules"
rule protects.

---

## Architecture decision: why this module exists

**Domain starters (`advertisement-spring-boot-starter`, `user-spring-boot-starter`, etc.) must
stay 100% free of test code for this purpose — no `src/test/java` additions to them, ever, for
Testcontainers repository tests or their fixtures.** All of it — the actual `*RepositoryTest`
classes, and any shared fixture utility a test needs (e.g. `UserTestFixtures`, creating a test
user row whose id fills a `NOT NULL` actor column) — lives here instead, in one dedicated module.

**Why this doesn't violate "starters must not depend on each other"** (`.claude/rules.md`
"Module Import Rules"): that rule governs production runtime composability — a starter must
compile and run standalone when a sibling starter isn't on the classpath, because `ObjectProvider`
-based optional wiring depends on it. `integration-tests` is never shipped, never deployed, never
a runtime dependency of anything — it exists only to run `mvn test` against real starters through
a real Postgres. It can freely depend on `advertisement-spring-boot-starter`,
`user-spring-boot-starter`, `platform-commons`, and any future starter it needs to test
(`compile` scope, since this module's own `src/main`/`src/test` need those classes directly), all
without those starters ever becoming aware of each other or of this module.

**Why not scatter tests into each starter's own `src/test/java` instead:** a repository test that
needs a real user row (e.g. `AdvertisementRepository` — `advertisement.created_by` is `NOT NULL`
and holds a real actor id, with no foreign key) would otherwise force each starter needing this to
either (a) depend on `user-spring-boot-starter` itself (a real, if test-scoped, starter-to-starter
coupling that ArchUnit/Enforcer would eventually need to special-case), or
(b) reinvent its own fixture/stub logic independently, duplicating it across every starter that
needs a test actor row (advertisement, audit, attachment, taxon). Centralizing
in `integration-tests` gives one canonical fixture, reused everywhere, with zero coupling leaking
into any domain starter's own dependency graph.

**Rejected alternative — a test-only stub schema instead of the real one:** an earlier draft of
this design considered giving `advertisement-spring-boot-starter`'s test a hand-rolled minimal
`user_information` stub table (just enough columns for an actor row) instead of depending on
`user-spring-boot-starter` at all. Rejected: a stub schema can silently drift from the real one
(the same class of risk `POSTGRES_IMAGE` deliberately closes, see the class comment of `SharedEnvConfig`) and
would mask real cross-module schema-compatibility regressions that a test against the real
`user-spring-boot-starter` schema would actually catch.

---

## What it owns

What each class does is its class comment; no list of classes is kept here. Before adding a class or looking for
one, print the list from the code, the shared scaffolding by the first line and the test classes by the second:

    bash .claude/nav/scripts/list-classes.sh integration-tests
    bash .claude/nav/scripts/list-classes.sh integration-tests --tests

Without a shell, search this module's sources for the class comments.

---

## Reusable test support (steps/blocks)

Mirrors the Playwright convention: extract to a shared file only once two or more consumers need the same
helper, keep spec/test-specific logic local otherwise. Shared support lives under `src/main/java`, so tests import
it without a test-jar dependency.

- A Spring test names its auto-configurations: `@SpringBootTest(classes = ...)` starts none by itself. A
  `*RepositoryTest` or `*TransactionTest` with its own `TestConfig` applies `@RepositoryTestAutoConfig`, never a copy
  of the list.
- A test that needs an optional port `RepositoryTestSupport` has no bean for declares its own `ComponentFactory` bean.
- A `*RepositoryTest` cleans with `TestDataCleaner.cleanAll`, never `cleanTables`: every class shares one container, so
  rows of another domain stay otherwise. A new domain's tables go into `cleanAll` in FK-safe position.

Usage in `AdvertisementRepositoryTest`:
```java
@SpringBootTest(classes = {
        AdvertisementAutoConfiguration.class,
        UserAutoConfiguration.class,
        RepositoryTestSupport.class
})
class AdvertisementRepositoryTest extends AbstractPostgresIntegrationTest {

    @Autowired private RepositoryTestSupport.MutableAuditorAware auditorAware;
    @Autowired private JdbcClient jdbcClient;

    @BeforeEach
    void cleanDatabaseAndCreateActor() {
        TestDataCleaner.cleanAll(jdbcClient);
        User actor = UserTestFixtures.createTestUser(userRepository, "Test Actor", "actor-" + UUID.randomUUID() + "@example.com");
        auditorAware.setCurrentUserId(actor.getId());
    }
}
```

---

## Key constraints

- Requires a reachable Docker daemon at test time — see `.claude/rules/scripts.md` "Why `INTEGRATION_TESTS_POSTGRES_FIXED_PORT` / `TESTCONTAINERS_RYUK_DISABLED` are needed"
  for the Docker-in-Docker constraint (never inside the image build of `deploy-and-run.sh --from-scratch`,
  only through `scripts/build-and-test.sh` or `integration-tests/run.sh`).
- The Postgres image tag is sourced from the repo-root `.env` (`POSTGRES_IMAGE`), the same value
  `scripts/deploy-and-run/docker-compose.db.yml` reads natively — no hardcoded duplication, though the two
  are never the same running container (Testcontainers always starts its own ephemeral instance,
  never reuses the persistent dev one).
- Data isolation across `*RepositoryTest` classes sharing the one physical container: each
  applies its own starter's real Liquibase changelog against the shared container/database:
  Postgres allows multiple independent tables per database, so distinct starters' schemas
  coexist without collision as long as table names don't clash (they don't, today).
- `PostgresContainerSmokeTest` proves only the container-starts +
  changelog-applies mechanics, using the plain `liquibase.Liquibase` API directly — not
  `@SpringBootTest`, since it only needs the container and Liquibase, not a Spring context.
- `INTEGRATION_TESTS_POSTGRES_FIXED_PORT` / `TESTCONTAINERS_RYUK_DISABLED` env vars: workarounds for Testcontainers running nested inside another container (the `build-and-test.sh` build container mounts the host's `docker.sock`), where dynamically published ports and Ryuk are unreachable. `build-and-test.sh` applies them by default (`--no-sandbox` turns them off); `integration-tests/run.sh` applies them only with `--sandbox`; a direct `mvn` run on a developer machine needs neither. See `.claude/rules/scripts.md`.
- **`run.sh` reinstalls the dependencies when anything they are built from changed — no manual flag needed.**
  `integration-tests` compiles against `org.ost` modules as installed JARs from `~/.m2`, not as source.
  `run.sh` derives those modules from `integration-tests/pom.xml` and from their own `org.ost` dependencies
  in turn (no hand-kept list), and takes a fingerprint of the root `pom.xml`, `lombok.config`, `.mvn`, each
  module's `pom.xml`, `src/main` and any resource folder outside the module that its `pom.xml` names, and the
  installed JARs. A fingerprint that differs from the one in
  `~/.m2/integration-tests.fingerprint` runs `mvn clean install -DskipTests` for those modules first; the
  tests then run with `mvn -pl integration-tests test` (no `-am`). `run.sh --no-check` bypasses the check
  (test against whatever is in `~/.m2`, only to reproduce the behavior of an older build). See
  `.claude/nav/adr-index.md`.
- A test named to `run.sh` or `build-and-test.sh` that ran no test fails the run
  (`scripts/utils/require-tests-ran.sh`).
- The repo-root `.env` is committed and holds only non-secret, dev-only values; production secrets come from the CI or
  deploy environment.
- A unit test of pure logic that has no other home (for example of a `platform-commons` DTO) lives here too.
