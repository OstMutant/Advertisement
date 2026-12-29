---
paths: [".claude/rules/**", ".claude/commands/**", ".claude/skills/**", ".claude/agents/**", ".claude/hooks/**", ".claude/settings.json", ".claude/rules.md", "CLAUDE.md"]
---

# Writing the AI instruction files: rules, commands, skills, agents and CLAUDE.md

> ## ⛔ Rules in `.claude/rules.md` must state the abstract principle, not a case study
> When adding or editing a rule, write the general principle a reader can apply to an unrelated
> future situation. Do not embed a specific incident's class/method/table names, task numbers, or
> a blow-by-blow retelling of what happened — that belongs in a commit message or `DECISIONS.md`,
> not in the rule. A rule padded with one incident's specifics reads as "this is about X," making it
> harder to recognize the same principle applies somewhere unrelated to X.

> ## ⛔ A new or edited `.claude/rules/*.md` `paths:` glob gets re-checked in the same operation
> Whenever a `.claude/rules/*.md` file's `paths:` frontmatter is added, edited, or a new such file
> is created, run `bash .claude/nav/scripts/check-rule-path-globs.sh` and address (or explicitly
> accept, with a one-line reason) whatever it reports for that file before considering the change
> complete. Path-scoped rule matching is not anchored to the repo root — a bare `<name>/**` glob
> matches `<name>` appearing as a path segment anywhere in the tree, not only at the top level (see
> `.claude/nav/rules-loading.md`'s "Important" sections for the confirmed mechanism and known
> instances) — so a newly-added glob can silently pick up an unintended match the same way the
> existing ones already do. A hook runs the check for that file after Write or Edit; run it
> yourself after any other change.

> ## ⛔ A new project-local command/skill file adds its own navigation row in the same operation
> Whenever a new `.claude/commands/*.md` or `.claude/skills/*/SKILL.md` file is added to this repo,
> add its row to `.claude/nav/flows.md`'s "Project commands & skills" table in the same change.
> A command file also carries `metadata.good_for` and `metadata.not_good_for` in its frontmatter; after adding it, or changing a command's description or these comments, run `bash .claude/nav/scripts/generate-command-tables.sh`. An
> undocumented operational mechanism is exactly the kind of adjacent quality gap the standing
> "surface it unprompted" rule already covers — don't wait for a later audit to catch it.

> ## ⛔ Skills, commands, rules, and README files name a real repo file only when unavoidable
> `SKILL.md`, `.claude/commands/*.md`, `.claude/rules.md`, and any `README.md` stay maximally
> abstract, lean units. Illustrating a convention with an example is fine — but naming a specific
> real file in this repo as that example's reference point is not, unless there is genuinely no way
> to make the point without it, or the user explicitly asks for the concrete reference to stay.
> Prefer a generic or placeholder name (invented content, or a pattern like `<sibling>.sh`) over a
> real path.
>
> **Why:** a named real file is a forward-link exactly like a ticket or ADR number — it goes stale
> the moment that file is renamed, moved, split, or removed, and nobody remembers every markdown
> file that quietly depends on the old name until something breaks. Finding and fixing every stale
> reference afterward means grepping the whole repo for a name that no longer exists — real effort
> spent on upkeep the rule itself exists to prevent.
>
> **How to apply:** going forward only — existing real-file references already in the repo are not
> retroactively scrubbed by this rule; it governs new/edited content from here on. When an example
> genuinely needs to be traceable to real, already-applied behavior (proving a convention was
> actually followed, not just described), naming the real file is the unavoidable case this rule
> already carves out — keep it, and say so, rather than leaving an untraceable abstract mockup in
> its place.

> ## ⛔ Files that govern Claude's own behavior state the target only — never a before/after
> `CLAUDE.md`, a skill's `SKILL.md`, `.claude/commands/*.md`, and `.claude/rules.md` itself describe
> the convention/standard to follow, directly — never as an "as-is today" vs. "target" comparison.
> State only what should be done; do not narrate what a file currently looks like before the
> convention is applied.
>
> **Why:** these files are read as standing instruction, not as a changelog — a reader (human or
> Claude) consulting one mid-task needs the rule itself, not a reconstruction of what preceded it.
> A before/after pair doubles the content for no operational benefit and reads as unfinished
> migration notes left in place.
>
> **How to apply:** a before/after comparison is fine *in chat*, while proposing a change for
> approval — that's exactly what it's for. Once approved and written into the control file, only
> the target state goes in. Concrete examples illustrating the target are still welcome (e.g. a
> real file's header rewritten to the new convention) — just don't pair each one with what it used
> to look like.

> ## ⛔ A hook change takes effect in a new session, so it is verified in one
> `.claude/settings.json` hook definitions are read once when a session starts; an edit made
> mid-session changes nothing for that session, and a synthetic-input test of the hook command
> does not prove the live behaviour. Verify a changed hook in a fresh session before relying on it.
> A script a hook calls is read on every run, so its edit applies at once to a session already wired
> to it: test it before saving over the live file.
