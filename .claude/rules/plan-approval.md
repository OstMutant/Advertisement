# The plan shown for approval: its form, how to fill it, what counts as a yes

For a multi-step change, first write the complete current plan into its `backlog/tasks/` file (a new one through
`/new-task`), never only in chat; update it whenever the plan changes; then present a short summary from that
file, not the whole task told again. Marking work done follows `.claude/rules/backlog-tasks.md` "Task structure
tree".

## The form

Present exactly this, in this order, every field labeled exactly:

```
**Plain-language:** <why, and what comes out>

- **Topic:** <what is done and where, full path>
- **Agent:** <yes | no>
- **Model:** <model, effort level | —>

| As it was | As it will be |
|---|---|
| **1.** <the file or place, what it holds, how it is now> | <the same file or place, what changes, the benefit> |
| | ↳ ✅ <what was checked and what it showed> |
| | ↳ ⚠️ **NOT CHECKED:** <what>. **Impact <high or low>:** <why> |

**Whole plan:**
- ✅ <source or review: what it showed>

Do you approve <what exactly>?
```

## Filling the form

- **Plain-language:** words a non-technical reader can follow; no file paths or method signatures.
- **Topic:** one line; the file or place in plain words, with its full path.
- **Agent:** whether the action is dispatched to an `Agent` call at all.
- **Model:** when Agent is yes, the model name and the effort level the call is made with (e.g. `haiku, effort low`),
  otherwise `—`. Default to yes and `haiku` with `low` effort whenever the Haiku rule of `.claude/rules.md` is
  satisfied; a higher effort names its reason; direct execution only under that rule's exception, never because the
  change feels small or its content is already in context.
- **As it was** and **As it will be:** one table. Each item is one numbered row: in As it was the file or place by its
  full path, what it holds and how things are now (a side effect or follow-up step is named here); in As it will be
  the same file or place, what changes, in the order of As it was, and the benefit. An exact new text, value, method
  signature or SQL that does not fit a cell follows under the table.
- **Every cell and line** is coherent, concrete and short, in words a non-technical person can follow: a term is
  explained where it appears, with an example where it helps, and a thing is named in full each time, with the words
  that say which one it is ("the quotes in the database container's name", not "the quotes"), even when an earlier
  cell has named it.
- **Checks:** one row per source directly under the item it concerns, the first cell empty, the second starting with
  `↳`: `✅` what was checked and what it showed or changed, or `⚠️ **NOT CHECKED:**` what was not, then
  `**Impact high**` or `**Impact low**` and why. A check of no single item, such as a review, goes into the "Whole
  plan" list with the same marks. Both hold the author's own checks and the findings of a review the owner asked for.
  - Before a plan, patch or proposal is put up, check it against the module rules and `.claude/rules.md`, the decision
    records (through the ADR index), the project's best practices and, where the topic has established external
    guidance, named external sources; fix what fails.
  - Investigate every point marked unknown until it is answered before the plan is put up; one only the owner can
    answer is named, with why.
  - List only sources read or searched in this work, never from memory; leave out one that does not apply; state a
    check that could not be done as not done. Applying an already approved and checked patch needs no new checks.

## Example

> **Plain-language:** The activity tab shows the wrong reviewer, so admins can't tell who approved a change.
> The correct name will show.
>
> **Topic:** In `/full/path/File.java`, the method that loads the media activity gets a new name and one more input.
> **Agent:** yes
> **Model:** haiku, effort low
>
> | As it was | As it will be |
> |---|---|
> | **1.** The file `/full/path/File.java` builds the activity tab, the page that lists who did what. Its method (a named piece of code) `getMediaActivity` takes only the user's id, so it cannot see the entries already on the activity tab and the tab shows the wrong reviewer. | In the file `/full/path/File.java` the method `getMediaActivity` is renamed to `merge` and also takes the entries already on the activity tab, so the tab shows the reviewer who really approved the change. |
> | | ↳ ✅ The file `/full/path/File.java` was read: the method `getMediaActivity` takes only the user's id. |
> | | ↳ ⚠️ **NOT CHECKED:** the activity tab was not opened in a browser. **Impact low:** a test of the method covers the reviewer's name. |
>
> New signature: `merge(Long userId, List<ActivityItemDto> baseItems)`
>
> **Whole plan:**
> - ✅ The index of decision records: no decision about the activity tab's method.
>
> Do you approve renaming the method?

## What counts as approval

- Only a direct answer to a direct question you literally asked; never inferred from tone, detail or
  instructiveness. Without a question and a "yes" to it, approval is not granted.
- A message that confirms understanding, clarifies scope or explains why is not approval, however specific or
  directive.
- A directive ("do X", "make it like Y") in reply to your question is not a "yes": ask it again if needed.
- A broad approved task does not approve its sub-changes: each needs its own plan (exact file, method, behavior) and
  its own question.
- Confirming a result (a test passed, a fix looks right) approves that fact only, never the follow-up step
  (bookkeeping, moving a file, updating an index): ask separately.
- The approval hook of `.claude/settings.json` only skips a re-prompt; it changes no rule here.

## Plan review on request

- A plan is shown with the question whether the owner approves it; a literal "yes" approves it as it stands.
- When the owner asks for a review ("do the review", `/review-plan`; the request approves the dispatch), the
  `plan-approval-reviewer` agent gets the request and the plan, not the author's conclusions.
- Its report has a work table with evidence (a quoted line or file line, or the web query and URLs): spot-check
  the quoted lines and show the table.
- Fix the plan by the findings, show them under the items they concern or in the "Whole plan" list (a rejected
  one with its reason), then the corrected plan and one question: whether the owner approves it.
- A materially changed plan is reviewed again only when the owner asks.
