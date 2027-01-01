---
paths: ["**/DECISIONS.md"]
---

## Decision records (ADRs): lifecycle and format

One canonical home for how a `DECISIONS.md` entry is created, changed, superseded and retired. [`.claude/commands/record-decision.md`](../commands/record-decision.md) holds the procedure; [`.claude/nav/adr-index.md`](../nav/adr-index.md) is the generated index.

### When a record is written
- Write one only if reversing the decision would be expensive (several modules, a public contract, a schema, a build-time dependency), or it constrains future decisions (a pattern or rule other code must follow), or someone is likely to propose an approach already tried and rejected here.
- Not for a bug fix, a layout or sort-order change, or anything self-evident from the code change; a commit message is enough. When unsure, do not write it.
- One record per decision, not per session or batch: progress on a decision already on file edits that record.

### Changing a record
- A name, path, version or count drifted but the decision did not change: fix it in the main text and stamp `**Verified:**` with the day it was confirmed against the code. No `Changed`, no `History`.
- The content of the decision changed (what is decided, a rejected alternative, a consequence): rewrite the main text to the current decision, set `**Changed:** YYYY-MM-DD`, and append a line to `**History:**`: `- YYYY-MM-DD: was <old>; now <new>; reason: <why>`. State the reason only when the entry, the code or a commit message states it; never invent one.
- Never append an `Update`, `Correction` or `Amendment` section, and never leave a stale name in the main text.
- A different record takes the decision over: set the old record's `Status` to `Superseded by ADR-NNN` (a clean pointer, no restated rationale); when the replacing record is in another module's `DECISIONS.md`, name that module: `Superseded by ADR-NNN (module)`; the new record is self-contained.

### Retiring a record
A record whose subject is gone or that nobody needs (settled, a low `Applied` count, nothing depends on it) is removed only in a dedicated review the user approves. Its number is never reused or renumbered; a gap in the numbering means "removed in a review". The removal is listed in that commit's message.

### Entry shape
Heading `## ADR-NNN: <title>`, then `**Status:**` (`Accepted`, `Superseded by ADR-NNN` or `Deprecated`), then the optional lines `**Changed:**`, `**Verified:**`, `**Applied:**`, `**Also affects:**`, then Context, Decision, Consequences, Rejected alternatives (when any) and `**History:**` (when the content changed). Dates live in `Changed`, `Verified` and `History`, not in `Status`; an existing dated `Status` is rewritten to this shape when its entry is next touched. `.claude/nav/scripts/generate-adr-index.sh` parses this shape, so a differently shaped entry does not appear in the index.

### Open goals
A record may track work not yet done. When a change realizes such a goal, mark it done with the date in the same change.

### Fields maintained elsewhere
- `Applied` is counted when a task closes: [`.claude/rules/backlog-tasks.md`](backlog-tasks.md).
- Regenerating the index after any `DECISIONS.md` edit and stamping `Verified` when you happen to confirm an entry against the code: the two sections below.
- Never cite a specific `ADR-NNN` in a comment or in markdown other than a `DECISIONS.md`: [`.claude/rules/comments-and-docs.md`](comments-and-docs.md).

> ## ⛔ Any `DECISIONS.md` edit regenerates the ADR index in the same operation
> Whenever any `DECISIONS.md` file is created, edited, or has an ADR added/changed — by any
> workflow, command, or skill, not only `/record-decision` — run
> `bash .claude/nav/scripts/generate-adr-index.sh` and include the resulting `.claude/nav/adr-index.md` diff in
> the same change before considering it complete. This applies even to direct edits made outside
> any specific skill's own steps; the index going stale is not a lesser concern just because the
> edit didn't go through the one command that happens to mention it. A hook runs it after Write or
> Edit; run it yourself after any other change.

> ## ⛔ Stamp an ADR's `Verified:` date whenever you happen to confirm it against real code
> Every `DECISIONS.md` entry may carry an optional `**Verified:** YYYY-MM-DD` line right after
> `**Status:**` — today's date, the last time anyone actually checked that entry's claim still
> matches the real code. Whenever a task (any task, not an ADR-focused one) happens to touch code
> an existing KEEP/REWRITE-shaped ADR describes, and its claim still holds, stamp it before moving
> on. This is opportunistic, not a dedicated audit — never go looking for ADRs to verify as a task
> of its own; only stamp ones you've already confirmed as a side effect of other work. A blank
> `Verified` field is not itself a problem, just "not independently re-confirmed since written."
>
> **Why:** a one-time exhaustive audit of every ADR against current code is expensive and goes
> stale again the moment it finishes; a lazily-stamped date, accumulated for free across ordinary
> work over time, gives the same staleness signal without the recurring cost.
> The full record lifecycle and entry shape: the sections above.
