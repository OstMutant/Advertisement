# Integration Tests

Testcontainers-based tests (real Postgres, real Liquibase schema, real SQL) of the domain starters, the orchestrator
and the REST and MCP adapters, and plain unit tests for pure logic that would otherwise have no home — the fast inner
test loop for this project. Domain starters themselves carry no Testcontainers test. See
[`.claude/rules/integration-tests.md`](../.claude/rules/integration-tests.md) for the architecture rationale and
[`DECISIONS.md`](DECISIONS.md) for the decisions behind it.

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
bash integration-tests/run.sh
```

What it does and which arguments it takes: the header of [`run.sh`](run.sh).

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
6. Give the class a one-line comment saying what it checks.
