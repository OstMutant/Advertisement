---
metadata:
  good_for: 'Decisions that are expensive to reverse or constrain later work.'
  not_good_for: 'Bug fixes, layout tweaks and self-evident changes; a commit message suffices.'
---

Create, change or retire a decision record in the appropriate DECISIONS.md file.

Usage: /record-decision [new|change|retire] <module> — <title, or ADR-NNN and what changed>
Default mode: `new`.
Example: /record-decision platform-commons — Split audit.api from audit.spi
Example: /record-decision change platform-commons — ADR-NNN now splits audit.api from audit.spi by contract

The `DECISIONS.md` of the module or tooling folder concerned: list them with `find . -maxdepth 4 -iname DECISIONS.md -not -path '*/node_modules/*' -not -path '*/target/*'`; modules without their own file are listed under "Pointer-only files" in `.claude/nav/adr-index.md`.

## Before writing

Read `.claude/rules/adr.md` first: the worthiness gate, one record per decision, in-place change
with `Changed` and `History`, superseding, retiring and the entry shape all live there. If the
gate fails, stop and tell the user a commit message is enough.

## Procedure `new`

1. Parse module and title from $ARGUMENTS; if missing, ask the user
2. Read the target DECISIONS.md to understand existing style and entries; find the highest
   `## ADR-NNN:` already in the file and increment for the new entry's number (numbers are
   permanent, see `.claude/rules/adr.md`)
3. Draft a new entry in the shape of `.claude/rules/adr.md` "Entry shape": `## ADR-NNN: <title>`,
   `**Status:** Accepted`, `**Applied:** 1` (the creating task is the first to apply it),
   `**Context:**`, `**Decision:**`, optionally `**Rejected alternatives:**`; no `**Changed:**`
   (a new record has none; `**History:**` appears only after a later content change);
   `.claude/nav/scripts/generate-adr-index.sh` parses this shape, and a differently-shaped entry
   will not appear in `.claude/nav/adr-index.md`
4. Present the draft and wait for confirmation before writing
5. Insert the new entry at the top of the file, after the `# ...` heading, before existing entries
6. Append the new `ADR-NNN (module)` key, followed by the word `new`, to the `adrs_referenced:` line of the current
   task's `## Operational notes` (replace `none`; skip only when no task file is in play)
7. Regenerate `.claude/nav/adr-index.md`: `bash .claude/nav/scripts/generate-adr-index.sh` — mandatory, same
   change, not a follow-up (see `.claude/nav/README.md`)

## Procedure `change`

1. Parse module, ADR-NNN and what changed from $ARGUMENTS; if missing, ask the user
2. Read the target entry in its DECISIONS.md
3. Decide with the user which case this is, as `.claude/rules/adr.md` "Changing a record" defines; drift needs no further step of this command (fix in place, stamp `Verified`), a change of the decision continues below.
4. Content change: present the old main text, the new main text and the `History` line, and wait
   for confirmation
5. After confirmation rewrite the main text in place, set `Changed` to today, append the `History`
   line
6. Append the key to the `adrs_referenced:` line, without `new`, unless the line holds it already
7. Regenerate `.claude/nav/adr-index.md`: `bash .claude/nav/scripts/generate-adr-index.sh` — mandatory

## Procedure `retire`

1. Parse module and ADR-NNN from $ARGUMENTS; if missing, ask the user
2. Read the target entry, then grep all `*.md` files and `.claude/nav/adr-index.md` for the number
   to confirm that no other record or document depends on it
3. Present the removal with the grep result and wait for confirmation
4. After confirmation remove the entry without renumbering; list it for the commit message
5. Regenerate `.claude/nav/adr-index.md`: `bash .claude/nav/scripts/generate-adr-index.sh` — mandatory
