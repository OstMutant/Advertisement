# `.claude/rules/` — path-scoped rule files

Each file in `.claude/rules/` loads into context only when a tool call reads, writes or edits a
file matching that file's own `paths:` frontmatter glob; a file without a `paths:` line (`plan-approval.md`) loads in every session instead. This is a different mechanism from root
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

One file per module or topic; the `paths:` frontmatter of each file names what loads it. Guidance loads only once a
file it covers is actually touched, so it does not load eagerly. A file without a `paths:` line (`plan-approval.md`) is the exception: it loads in every session; the statements above apply to files that have `paths:`.

## Important — glob matching is not anchored to the repo root

A `paths:` glob like `"scripts/**"` matches **any path containing that segment anywhere**, not
only a path starting with `scripts/` at the repo root. Confirmed directly: reading
`docs/architecture/scripts/generate-architecture-model.sh` loaded `scripts.md`'s content, even
though that file lives under `docs/architecture/scripts/`, nested two levels deep — not the
top-level `scripts/` directory `scripts.md` was actually written for. Write globs narrow enough
that an unrelated directory elsewhere in the repo sharing the same path segment can't trigger an
unintended load.

`bash .claude/nav/scripts/check-rule-path-globs.sh` lists the unintended matches among tracked and
new files, and a hook runs it for a rule file after Write or Edit. Report and log folders are
ignored by git, so the check leaves them out, although a module-named folder there loads that
module's rule too. No
anchored-glob syntax to avoid this is currently known to exist for the `paths:` field — the
official docs' own examples (e.g. `src/**/*` described as "all files under `src/`") imply
root-relative matching is the intent, but the actually-observed behavior in this installed version
matches anywhere in the tree, and no alternate anchoring prefix is documented. Treat an unintended
match as low-severity (the cost is an unnecessary extra rule file loading into context, not a
correctness bug) rather than attempting an unverified glob-syntax workaround.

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
