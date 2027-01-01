# CLAUDE.md

What holds for the whole project in every session: the stack, the architecture and coding rules, and where the detailed guidance lives.

@.claude/rules.md

---

## Core Stack
- Java 25 (use modern features: Records, Pattern Matching, Switch expressions).
- Spring Boot and Vaadin (versions in the root `pom.xml`).
- Pure SQL via `JdbcClient` (no JPA, no Hibernate).
- Liquibase for all schema changes (guideline 6).
- **Lombok first:** if a Lombok annotation can replace manual boilerplate (constructors, getters, builders, etc.), it must be used; hand-written boilerplate is not acceptable when a Lombok equivalent exists. Field name constants: `.claude/rules/java-class-patterns.md` "DTO Field Name Constants".

---

## Module Layout

The modules are listed in the root `pom.xml`; each module's `pom.xml` header says what it is.

- `integration-tests` is the only home of Testcontainers-based repository tests and their fixtures; domain starters never carry test code for this purpose.
- `integration-tests` may depend on whichever modules it tests only because it is never shipped or deployed. It needs a reachable Docker daemon and never runs inside the Docker build stage of `scripts/deploy-and-run.sh`.
- `platform-commons` contracts: one package per domain under `platform-commons/src/main/java/org/ost/platform/`, shared ones under `core`.
- Field-name-to-label mapping of the audit timeline lives in `marketplace-app`'s `AuditTimelineRowRenderer`, not in a per-domain hook.

Each module's rules file in `.claude/rules/` loads when a matching file is read, written or edited (`.claude/nav/rules-loading.md`).

---

## Architecture Guidelines

1. **Explicit over implicit:** Avoid hidden framework magic. If simple Java code works, use it.
2. **Three layers, not two:** `marketplace-app` (UI adapter: Vaadin, auth, locale; application-shell concerns only) → `marketplace-orchestrator` (application/BFF layer: cross-domain use-case composition) → domain starters (each owns its own bounded context).
   - A domain starter must not orchestrate another domain.
   - `marketplace-app` calls no domain `*Port` (`ArchitectureRulesTest`): every domain call, composed or single, goes through `marketplace-orchestrator`.
   - Vaadin exists only in `marketplace-app`, and all Vaadin UI code lives there; within `marketplace-app`, UI components may freely reference each other (no ports, no hooks, no indirection needed between UI classes).
   - No single class in `marketplace-orchestrator` may depend on more than two domain `*Port` interfaces via `ComponentFactory`; split it into smaller, composed use-case services (`.claude/rules/marketplace-orchestrator.md`).
   - `marketplace-orchestrator` never touches `JdbcClient`, any `*Repository` or any `*CrudRepository`; it composes results from domain Ports only.
3. **Strict Boundaries:** The UI layer must not call Repositories directly; it reaches a domain as guideline 2 says.
4. **Modular Storage:** `StorageService` and its implementations live in `attachment-spring-boot-starter` (`org.ost.attachment.services`). UI components must degrade gracefully via `ObjectProvider.ifAvailable()` when the attachment starter is absent from the classpath.
5. **Validation:** Use declarative validation rules in DTOs.
6. **Database Changes:** Schema must only be modified via Liquibase scripts in the owning starter's `db/<name>-changelog/changes` (guideline 7).
   - Every `<column>`/`<createTable>` must carry a `remarks="..."` attribute with the business meaning (why the column/table exists, cross-references to the ADR that decided its shape).
   - These `remarks` are the single source of truth: the Database ERD page of `docs/architecture/scripts/generate-architecture-model.sh` parses them live. Do not duplicate the explanation in a separate markdown file; when the meaning changes, edit the `remarks` attribute in the changelog.
7. **Starter independence:** No starter has a Vaadin dependency and no starter contains UI code (guideline 2).
   - Each starter owns its own Liquibase changelog under its own `db/*-changelog/` directory; changelogs are never merged into a shared file across starters.
   - Every starter rules file's "Key constraints"/"Schema" section states only what is specific to that module beyond this baseline.

**Pattern-first:** Before introducing a new abstraction or naming a class, scan the existing codebase for how similar things are already done. Symmetry with existing code is a first-class goal.

**Design by contract — no defensive empty checks:** Methods trust their inputs.
- If a parameter is not `Optional`, the caller must pass a non-null value; `null` → fail fast (`@NonNull` or `Objects.requireNonNull`).
- Empty collections are the caller's responsibility: a caller with nothing to pass skips the call. Methods must not have defensive `if (collection.isEmpty()) return emptyResult` guards; that logic belongs at the call site.

**No `Optional` parameters:** `Optional` must never be used as a method parameter type. Callers resolve the `Optional` before calling (via `.map()` / `.flatMap()`).

**`@NonNull` on parameters:** Every public method parameter that must not be null must be annotated with `lombok.NonNull` (fail fast, no silent NPE), in all layers: repositories, services, hooks, ports, UI components.

**Functional `Optional` style:**
- Prefer `.ifPresent()`, `.ifPresentOrElse()`, `.map()`, `.flatMap()`, `.or()` over imperative `orElse(null)` + null check.
- Use `orElse(null)` only when the downstream API explicitly accepts a nullable value (e.g. SQL parameters).
- When a method must return a nullable value, return `optional.orElse(null)` at the boundary, not in intermediate code.
- Early exit with `Optional` in complex methods: `Optional<User> maybeUser = ...; if (maybeUser.isEmpty()) return; user = maybeUser.get();`

**No `@Primary` on `ObjectMapper` beans:** when the context has multiple `ObjectMapper` beans, every injection site must use an explicit `@Qualifier("...")`; never mark one bean `@Primary` to resolve the ambiguity implicitly.

### Repository pattern

The repository pattern (CRUD repositories, bespoke `JdbcClient` SQL, filter and sort builders) is in `.claude/rules/java-class-patterns.md`, loaded when a repository, service or DTO file is read or written.

---

## Spring Profiles
- `dev` (default): local PostgreSQL and SeaweedFS, see `marketplace-app/src/main/resources/application-dev.yml`.
- `prod`: configured by environment variables, see `marketplace-app/src/main/resources/application-prod.yml` and `INFRASTRUCTURE.md` "Environment Variables".

Local infrastructure only (IDE dev mode):
```bash
docker-compose -f scripts/deploy-and-run/docker-compose.db.yml -f scripts/deploy-and-run/docker-compose.seaweedfs.yml up -d
```

---

## Tooling

Project commands and agents, with their arguments and when to use each: `.claude/commands/README.md` and `.claude/nav/flows.md`.
- Run manually, not triggered automatically: `/check-architecture-map` before saving changes that can touch the architecture map; `/docker-clean` to remove the project's containers. `/sync-docs` runs after significant changes (new module, new SPI, schema changes), by hand or by `/autopilot`.
- `/reduce-code` (in development) is not in the command list Claude Code loads itself; its file is `.claude/commands/reduce-code.md`.
- The `deep-review-orchestrator` agent never writes code and never calls `ReportFindings`; the main thread calls it.

---

## Architectural Decisions Log

Significant decisions are recorded in the `<folder>/DECISIONS.md` of the module or tooling folder they concern; `.claude/nav/adr-index.md` is the generated index of every decision (navigation layer: `.claude/nav/README.md`).

A module with no `DECISIONS.md` of its own has a generated, pointer-only one (`.claude/nav/adr-index.md` "Pointer-only files"), never hand-edited: a decision about such a module goes into the file it belongs to, with an `**Also affects:**` line that names the module.

**Rules:**
- Record any new substantial architectural or technical decision there immediately, before the conversation ends, via `/record-decision`; never hand-write a `DECISIONS.md` entry directly (its worthiness gate and format checks are the point).
- How a record is written, changed, superseded and retired, including open goals: `.claude/rules/adr.md`.
