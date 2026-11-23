# docs/architecture/scripts/model/

Fragments of the model builder that [`generate-architecture-model.sh`](../generate-architecture-model.sh)
sources at top level, one after another. They are slices of one script, not entry points: each uses the
variables and functions of the fragments sourced before it, so the order in the generator matters.

A fragment is never sourced from inside a function, because `declare` would then make its tables local.
Under `set -e` a fragment must not end on a command that can fail; a fragment that needs it ends with
`return 0`, never `|| true`.

## What the model finds by itself

- **Module roles.** Each module's own `pom.xml` declares its role in the `architecture.boundedContext` property: `starter`, `shared`, `orchestrator`, `ui`, `rest-api`, `mcp`, `library` or `testing`. A module without the property, or with another value, stops the run and is named in the error. A `starter` module becomes a domain box of its own.
- **Embedded excerpts.** Every `<!-- #arch-embed:KEY -->` block of every `CLAUDE.md` and `.claude/rules/*.md` is read; a key is lower-case letters, digits and hyphens, and a key found in two files stops the run.
- **Source roots.** The `spi` package directories of the `ui` and `orchestrator` modules and the source root of every `starter` module are found from those roles, never from module names.
