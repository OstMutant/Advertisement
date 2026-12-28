# `.claude/rules/` — path-scoped rule files

Each file in `.claude/rules/` loads into context only when a tool call reads, writes or edits a
file matching that file's own `paths:` frontmatter glob. This is a different mechanism from root
`CLAUDE.md`'s `@import` lines (and `.claude/rules.md`, which root `CLAUDE.md` also `@`-imports): an
`@import` is unconditional — the whole file loads every session regardless of which module the task
touches. A path-scoped file there loads conditionally — only the module(s) actually relevant to the
current task pay their own cost, instead of every module's full guidance loading on every session
regardless of relevance.

This file describes the mechanism and lives in `.claude/nav/` on purpose: a file in `.claude/rules/`
without a `paths:` line loads in every session, so a plain document placed there would cost context
every time.

## Format

```
---
paths: ["<module-directory>/**"]
---

<the module's own guidance>
```

## What lives in `.claude/rules/` today

One file per module or topic. Guidance loads only once a file it covers is actually touched, so it
does not load eagerly. Root `CLAUDE.md` keeps a one-line, always-loaded pointer to each file.

- [`adr.md`](../rules/adr.md) — `**/DECISIONS.md`
- [`advertisement-spring-boot-starter.md`](../rules/advertisement-spring-boot-starter.md) — `advertisement-spring-boot-starter/**`
- [`auth-spring-boot-starter.md`](../rules/auth-spring-boot-starter.md) — `auth-spring-boot-starter/**`
- [`attachment-spring-boot-starter.md`](../rules/attachment-spring-boot-starter.md) — `attachment-spring-boot-starter/**`
- [`audit-spring-boot-starter.md`](../rules/audit-spring-boot-starter.md) — `audit-spring-boot-starter/**`
- [`backlog-tasks.md`](../rules/backlog-tasks.md) — `backlog/tasks/**`, `backlog/completed/tasks/**`, `backlog/BACKLOG.md`, `backlog/completed/BACKLOG-ARCHIVE.md`
- [`contact-spring-boot-starter.md`](../rules/contact-spring-boot-starter.md) — `contact-spring-boot-starter/**`
- [`counter-spring-boot-starter.md`](../rules/counter-spring-boot-starter.md) — `counter-spring-boot-starter/**`
- [`feedback-spring-boot-starter.md`](../rules/feedback-spring-boot-starter.md) — `feedback-spring-boot-starter/**`
- [`html-sanitizer-lib.md`](../rules/html-sanitizer-lib.md) — `html-sanitizer-lib/**`
- [`integration-tests.md`](../rules/integration-tests.md) — `integration-tests/**`
- [`marketplace-app.md`](../rules/marketplace-app.md) — `marketplace-app/**`
- [`marketplace-mcp.md`](../rules/marketplace-mcp.md) — `marketplace-mcp/**`
- [`marketplace-orchestrator.md`](../rules/marketplace-orchestrator.md) — `marketplace-orchestrator/**`
- [`marketplace-rest-api.md`](../rules/marketplace-rest-api.md) — `marketplace-rest-api/**`
- [`platform-commons.md`](../rules/platform-commons.md) — `platform-commons/**`
- [`playwright.md`](../rules/playwright.md) — `playwright/**`
- [`provider-profile-spring-boot-starter.md`](../rules/provider-profile-spring-boot-starter.md) — `provider-profile-spring-boot-starter/**`
- [`promotion-spring-boot-starter.md`](../rules/promotion-spring-boot-starter.md) — `promotion-spring-boot-starter/**`
- [`query-lib.md`](../rules/query-lib.md) — `query-lib/**`
- [`scripts.md`](../rules/scripts.md) — `scripts/**` (see "Important" below — the glob matches more broadly than just the top-level `scripts/` directory)
- [`taxon-spring-boot-starter.md`](../rules/taxon-spring-boot-starter.md) — `taxon-spring-boot-starter/**`
- [`user-spring-boot-starter.md`](../rules/user-spring-boot-starter.md) — `user-spring-boot-starter/**`

## Important — glob matching is not anchored to the repo root

A `paths:` glob like `"scripts/**"` matches **any path containing that segment anywhere**, not
only a path starting with `scripts/` at the repo root. Confirmed directly: reading
`docs/architecture/scripts/generate-architecture-model.sh` loaded `scripts.md`'s content, even
though that file lives under `docs/architecture/scripts/`, nested two levels deep — not the
top-level `scripts/` directory `scripts.md` was actually written for. Write globs narrow enough
that an unrelated directory elsewhere in the repo sharing the same path segment can't trigger an
unintended load.

A full mechanical sweep (`bash .claude/nav/scripts/check-rule-path-globs.sh`) confirmed this isn't
an isolated case — several rule files here have at least one unintended match today:
`scripts.md` also matches `.claude/nav/scripts/`, `docs/api-collections/scripts/` and
`backlog/research/tools/scripts/` (besides the `docs/architecture/scripts/` instance above); `attachment-spring-boot-starter.md`,
`html-sanitizer-lib.md`, `integration-tests.md`, `marketplace-app.md`, `marketplace-mcp.md`,
`marketplace-orchestrator.md`, `marketplace-rest-api.md`, `platform-commons.md`, `playwright.md`,
and `query-lib.md` all also match their own module-named subdirectories under
`scripts/build-and-test/reports/**/surefire/` (per-module Surefire report output) and, for
`integration-tests`/`playwright`, under `scripts/logs/` too. No
anchored-glob syntax to avoid this is currently known to exist for the `paths:` field — the
official docs' own examples (e.g. `src/**/*` described as "all files under `src/`") imply
root-relative matching is the intent, but the actually-observed behavior in this installed version
matches anywhere in the tree, and no alternate anchoring prefix is documented. Treat every instance
above as low-severity (a matching path is a generated report or log folder, or another scripts
folder — the cost is an unnecessary extra rule file loading into context, not a correctness
bug) rather than attempting an unverified glob-syntax workaround. Re-run the checker script
periodically (e.g. whenever a new `.claude/rules/*.md` file is added) rather than assuming this
list stays complete by hand.

Re-checked with a live test: a new file written under `docs/html-sanitizer-lib/` loaded
`html-sanitizer-lib.md` (glob `html-sanitizer-lib/**`), so the unanchored behavior holds in the
installed build even though the current documentation describes each pattern as relative to the
directory that holds `.claude`.

## Important — path-scoped rules load on Read, Write and Edit

Per Claude Code's own documentation, a path-scoped rule loads when Claude uses the Read, Write or
Edit tool on a matching file, and when it views a single matching file with a Bash command such as
`cat` or `head`. Confirmed with a live test: a brand-new file written with `Write` in `query-lib/`,
with no earlier read in that module, delivered `rules/query-lib.md` right after the write. So a new
file in a module does get that module's rule, and no sibling file has to be read first. A rule
file loads once per session; a second matching access does not repeat it. A script run
(`bash scripts/<name>.sh`) is not a read of a matching file and loads nothing, which is why the
hooks of `.claude/settings.json` require the scripts rules to be read before a script runs.
