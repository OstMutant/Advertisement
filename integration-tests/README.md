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

## Test classes and helpers (`org.ost.integrationtests`)

What a class does is its class comment, not restated here. From the repository root,
[`list-classes.sh`](../.claude/nav/scripts/list-classes.sh) prints them:

```bash
bash .claude/nav/scripts/list-classes.sh integration-tests --tests   # the test sources
bash .claude/nav/scripts/list-classes.sh integration-tests           # the shared support classes
```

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
6. Give the class a one-line comment saying what it checks: the listing above
   prints it.
