---
paths: ["**/*.md", "**/*.java", "**/pom.xml"]
---

# Comments and documentation: what a method comment states, no ticket or ADR numbers, real files named only when needed, documentation routing

> ## ⛔ A comment above a method states what that method's own body does
> A one-line comment above a method describes what that method actually does, verified by reading
> its body — never a narrative about which other class/method calls it or is called by it, and
> never written from the method name/tag alone without checking the code. If the comment claims to
> summarize the whole method, it must cover every real branch, not just the first path.

> ## ⛔ No task/ticket numbers or dated "resolved" narrative in current-state documentation
> The same "no ticket numbers" principle above extends to every file that describes the system's
> *current* state — `CLAUDE.md`, `README.md`, `docs/architecture/*.md`, `.claude/nav/*.md`, skill/
> command `.md` files, and shell-script comments. None of these may cite an
> `improvement-NNN`/`goal-NNN`/`feature-NNN` reference, and none may carry a dated
> "resolved"/"as of \<date\>" narrative describing a past state that no longer holds. If a fact
> changes, delete the old fact — don't mark it resolved in place; a file describing "what is"
> should read as if it always looked this way. `DECISIONS.md` follows `.claude/rules/adr.md` (a
> record is edited in place, with a `History` line) and drops the task-number citation the same way —
> an ADR records the decision and why, never which ticket produced it.
>
> **Why:** a ticket citation is a forward-link that only ever goes stale — tasks get renumbered,
> merged, or archived, while the file citing them keeps being read as live guidance long after the
> ticket closes. A "resolved" note left in place reads as current information to a reader with no
> way to tell it stopped mattering.
>
> **How to apply:** history lives only in `backlog/completed/tasks/*.md` (full detail) and
> `backlog/completed/BACKLOG-ARCHIVE.md` (searchable one-line index) — keep those naming the real
> classes/modules/concepts touched, not just "cleanup pass," so a keyword grep finds them. The
> reverse link — which ticket produced a given current line — is `git blame`/`git log`, already
> free via this repo's `feat(improvement-NNN): ...` commit convention; do not build or maintain a
> new index for this purpose.

> ## ⛔ Comments, README, and other markdown files never cite a specific ADR number
> A code comment, `README.md`, or any other markdown file may say "see `.claude/nav/adr-index.md`" but
> must never cite a specific `ADR-NNN` number directly. The index is searchable by module/status/
> title, so a reader finds the relevant row by the fact in question, not by following a numbered
> pointer planted somewhere else; once the index narrows the search to one or a few ADR ids,
> `node .claude/nav/scripts/md-to-decisions-json.js --extract <module> <ADR-NNN>[,...]` pulls
> the actual decision text without opening the whole `DECISIONS.md` file.
>
> **Why:** an ADR number planted in a comment/README is a forward-link like a ticket number — it
> goes stale the moment ADRs get renumbered, split, or superseded, and it invites casually citing
> a number "just in case" rather than actually stating the fact that matters. Traceability should
> flow from the decision record outward (the ADR says what it governs), not from scattered
> pointers inward. Pointing at the generated index instead of `DECISIONS.md` directly also
> decouples the reference from which of the 16 files physically holds the entry.
>
> **How to apply:** going forward only — existing `ADR-NNN` citations and `DECISIONS.md` pointers
> already in the repo are not retroactively scrubbed by this rule; it governs new/edited content
> from here on.

## Documentation Standards
Before writing or editing a Java source file's Javadoc/comments or a `pom.xml`'s dependency
comments, consult `.claude/skills/module-doc-standards/SKILL.md`. Before writing or editing a Java
module's own `README.md`, consult `.claude/skills/module-readme-standards/SKILL.md`. Before
writing or editing root `README.md` or root `INFRASTRUCTURE.md`, consult
`.claude/skills/app-readme-standards/SKILL.md`. Root `CLAUDE.md` and `.claude/rules/*.md` are not
yet covered by a dedicated skill.

Whenever a markdown file governed by any of this repo's doc/README-standards skills (the ones
listed above, plus `infra-doc-standards`/`infra-readme-standards`) references a real file in the
repo, that reference is a markdown link to the file (`` [`path`](path) ``), never plain
`` `backtick` `` text — every rendering surface these documents pass through (GitHub, this repo's
own `architecture-map.html`) turns a real link into something a reader can click, at no extra cost
over inert backtick text.
