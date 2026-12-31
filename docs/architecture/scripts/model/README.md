# docs/architecture/scripts/model/

Fragments of the model builder that [`generate-architecture-model.sh`](../generate-architecture-model.sh)
sources at top level, one after another. They are slices of one script, not entry points: each uses the
variables and functions of the fragments sourced before it, so the order in the generator matters.

A fragment is never sourced from inside a function, because `declare` would then make its tables local.
Under `set -e` a fragment must not end on a command that can fail; a fragment that needs it ends with
`return 0`, never `|| true`.

## What the model finds by itself

- **Module roles.** Each module's own `pom.xml` declares its role in the `architecture.boundedContext` property: `starter`, `shared`, `orchestrator`, `ui`, `rest-api`, `mcp`, `library` or `testing`. A module without the property, or with another value, stops the run and is named in the error. A `starter` module becomes a domain box of its own.
- **Module descriptions.** Each module's text on the map is the `Description:` header line of its own `pom.xml`. A module without the line stops the run and is named in the error.
- **Embedded excerpts.** Every `<!-- #arch-embed:KEY -->` block of every `CLAUDE.md` and `.claude/rules/*.md` is read; a key is lower-case letters, digits and hyphens, and a key found in two files stops the run.
- **Source roots.** The `spi` package directories of the `ui` and `orchestrator` modules and the source root of every `starter` module are found from those roles, never from module names.
- **Relationship payloads.** The "What crosses" text of a hook callback is the method signatures of its `*Hook` interface; for `audited via` and `can have` it names the `AuditPort` and `AttachmentPort` methods that carry the type. An interface whose methods cannot be read stops the run.
- **Entity types.** An `EntityType` value belongs to the longest starter domain its name starts with; a value with none stops the run.
- **Folder trees.** Every folder under a tree root is a node; with `--with-adr-details` a node folder's hand-written `DECISIONS.md` is embedded. A folder lists `run.sh` first, then its files by name.
