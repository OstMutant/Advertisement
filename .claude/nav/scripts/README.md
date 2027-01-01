# .claude/nav/scripts/

The code of the navigation layer: what builds and checks its files and the generated tables of the commands and scripts READMEs. What the files are and how
they are used:
[`.claude/nav/README.md`](../README.md).

## Flow

Real entry points, independently invocable:

```bash
bash .claude/nav/scripts/generate-adr-index.sh
bash .claude/nav/scripts/check-flows-completeness.sh
bash .claude/nav/scripts/check-hardcoded-counts.sh
bash .claude/nav/scripts/check-module-lists.sh
bash .claude/nav/scripts/generate-command-tables.sh [--check]
bash .claude/nav/scripts/generate-entry-point-table.sh [--check]
node .claude/nav/scripts/md-to-decisions-json.js <module> [<module> ...]
node .claude/nav/scripts/md-to-decisions-json.js --stdout <module>
node .claude/nav/scripts/md-to-decisions-json.js --extract <module> <ADR-NNN>[,<ADR-NNN>...]
```

`generate-adr-index.sh` is run by the `docs` stage in `scripts/ci/dagu/ci.yaml` (via
`docs/architecture/scripts/generate-architecture-model.sh`, which regenerates the index in place
before building the model that reads it), by `/record-decision`, and by a standing
`.claude/rules/adr.md` rule requiring it after any `DECISIONS.md` edit. The `docs` stage no longer
diffs the committed index against a fresh regeneration — it regenerates it and `scripts/ci/run.sh`
copies the result back to the host, so a run just leaves the fresh file to commit.
`check-flows-completeness.sh`, `check-hardcoded-counts.sh` and `check-module-lists.sh` are the `docs`
stage's read-only verifiers.

`generate-command-tables.sh` writes the command tables of [`.claude/commands/README.md`](../../commands/README.md):
`docs/architecture/architecture-doc.sh` runs it before it builds the map, closing a task runs it, and the `docs`
stage runs it with `--check`.

[`generate-entry-point-table.sh`](generate-entry-point-table.sh) writes the entry-point table of [`scripts/README.md`](../../../scripts/README.md); it
runs where the command tables are written, except at task closing.

`md-to-decisions-json.js` has two distinct real callers, not one flow: its `--stdout` mode is
called by `docs/architecture/scripts/generate-architecture-model.sh` (a script in a different
script-group directory) only when `--with-adr-details` is passed; its `--extract` mode is invoked
directly, on demand, per `.claude/nav/README.md`'s own guidance, not from any other script.

```mermaid
flowchart TD
    CI[scripts/ci/dagu/ci.yaml docs stage] --> FL[check-flows-completeness.sh]
    CI --> H[check-hardcoded-counts.sh]
    CI --> ML[check-module-lists.sh]
    CI --> GAM
    GAM["docs/architecture/scripts/generate-architecture-model.sh"] --> G[generate-adr-index.sh]
    RD["/record-decision command"] --> G
    G --> L["docs/architecture/scripts/generated-files.sh"]
    GAM -->|--with-adr-details| M["md-to-decisions-json.js --stdout"]
    AD["docs/architecture/architecture-doc.sh"] --> CT[generate-command-tables.sh]
    AD --> ET[generate-entry-point-table.sh]
    CI -->|--check| CT
    CI -->|--check| ET
```
