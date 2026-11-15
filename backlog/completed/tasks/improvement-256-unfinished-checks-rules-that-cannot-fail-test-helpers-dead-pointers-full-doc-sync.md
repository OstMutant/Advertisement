# improvement-256: Four ArchUnit rules that cannot fail, duplicated REST test helpers, dead pointers to module CLAUDE.md files, and a full documentation sync

**Type:** bug (the ArchUnit rules), cleanup (the helpers, the pointers, the pulled documentation entries) and a full documentation audit
**Module:** `marketplace-app` (`ArchitectureRulesTest`), `integration-tests` (level 3 REST scenario tests, `TestDataCleaner`, level 2 tests, `pom.xml`), documents and Javadoc across every module (the dead pointers), `docs/architecture/scripts/DECISIONS.md`, `.claude/commands/sync-docs.md` (run, not changed)
**Priority:** 🟡 high — at the top by the user's request; the first item is a safety net that does not work
**When:** independent, no blockers; it performs item 5 of [improvement-248](../../tasks/improvement-248-ai-instructions-tighten-and-doc-sync-remaining.md) (the same `/sync-docs --full-audit`) and that item is marked done there when this task is closed

## Current state

Found on 2026-11-13 and 2026-11-14 during [improvement-250](improvement-250-query-predicate-port-for-unbounded-cross-module-filters.md), checked against the code:

- `ArchitectureRulesTest` has four rules written as `noClasses().should(new ArchCondition…)` whose condition adds `SimpleConditionEvent.violated(...)`: `no_optional_method_parameters`, `starters_must_not_import_sibling_starters`, `starters_must_route_taxon_assignment_writes_through_orchestrator`, `orchestrator_classes_depend_on_at_most_two_domain_ports`. `noClasses()` negates the condition, which turns a violated event into a satisfied one. Proven on one rule of the same shape: the same condition code passed under `noClasses().should(...)` and failed under `classes().should(...)` against a deliberate violation. Not probed for these four.
- `createCategory` is written three times (`AdvertisementPaginationScenarioTest`, `ProviderProfilePaginationScenarioTest`, `PromotedProviderProfileScenarioTest`) and `createCity` twice (the first two); no shared base provides them (found by `/deep-review`).
- Module `CLAUDE.md` files do not exist; only the root `CLAUDE.md` does. Pointers to them: `marketplace-app` 11, `platform-commons` 10, `marketplace-orchestrator` 10, `integration-tests` 10, `user-spring-boot-starter` 8, `scripts` 7, `playwright` 6, `taxon-spring-boot-starter` 3, `attachment-spring-boot-starter` 3, `provider-profile-spring-boot-starter` 1, in Javadoc, `README.md`, rules files and `DECISIONS.md` (`git grep` of `*.java`/`*.md`, backlog and generated files excluded).
- Entry 13 of [improvement-133](../../tasks/improvement-133-deferred-oversized-review-findings.md) is the same dead-pointer finding, found earlier with a narrower list; it is closed by item 3.
- Entries 9, 15, 21, 36 and 37 of improvement-133 are documentation or comment work that the audit of item 4 covers or that follows from it.
- Entry 9: the System screen of the architecture map has 6 cards, the decision on it says 3.
- No full documentation audit has run since the diff-mode runs; item 5 of improvement-248 is still open.

## Why change

A rule that cannot fail gives false confidence about the architecture; duplicated helpers drift; a pointer to a missing file sends a reader nowhere; documents that were never audited as a whole hold an unknown number of stale claims.

## Expected benefit

Every ArchUnit rule fails on a deliberate violation; the REST scenario tests share one taxon helper; no document or Javadoc points to a missing file; a full audit shows what is stale and what was not checked.

## Approach

1. **ArchUnit.** For each of the four rules, add a probe class that violates it and see the rule fail; change the wrapper to `classes().should(...)`; run `ArchitectureRulesTest`. A rule that then fails on real code has found a real violation: fix the code or record it, case by case. Options for keeping the mistake from returning: a source-level test forbidding `noClasses().should(new ArchCondition`, or one helper that builds such rules correctly; choose after reading the file. Done 2026-11-15.
2. **Helpers.** Move `createCategory` and `createCity` to one shared place in the level 3 test support (a base-class method or a static support class, whichever matches the neighbouring helpers); the three tests call it. Done 2026-11-15.
3. **Dead pointers.** Per kind: a comment or Javadoc drops the pointer or names the real home (the rules file of the module, or `.claude/nav/adr-index.md`); `README.md` and rules files get the same; old `DECISIONS.md` text is history, so a one-line note naming the real home, not a rewrite. Decide the rule for each kind with the user before editing. Closes entry 13 of improvement-133. Done 2026-11-15.
4. **Full audit.** `/sync-docs --full-audit`: every `README.md`, `DECISIONS.md`, `CLAUDE.md`, rules file, `*.java` Javadoc and infrastructure header against the code, including the prompt audit (about $1.1); one yes for all corrections; report in the command's format; `/check-architecture-map` after. It also covers the part of entry 15 that checks the headers of `pom.xml` and the class Javadoc (the header shape of a single Liquibase change file stays undesigned). Done 2026-11-15.
5. **Pulled from improvement-133**, each marked done there with the date when finished:
   - entry 9: annotate the two layout decisions as superseded or merge them, as the audit classifies them;
   - entry 21: one decision record for the two trimmed rationales (the cleanup ordering, the array bind for an unbounded id set), only if it passes the worthiness gate of `/record-decision`;
   - entry 36: the wording of `FeedbackPort` and of the feedback rules file follows the code (approve moves a confirmed violation back to visible); a change of the moderation behaviour is not part of this task;
   - entry 37: the multi-line comments of `TestDataCleaner`, `FeedbackAccessServiceTest`, `FeedbackCommentWriteServiceTest` and `integration-tests/pom.xml` become one line each, their rationale first routed to the module rules file or the README. Done 2026-11-15.
6. **Close.** Item 5 of improvement-248, entries 9, 13, 21, 36, 37 and the covered part of 15 of improvement-133, and this task, by the lifecycle rules. Done 2026-11-15.

## Plan: one policy for decision records (ADRs)

Status: done 2026-11-15.

Decided with the user: a decision record is edited in place to the current truth, its history is kept in a dated `History` list, a new record exists only for a genuinely new decision, and a record nobody needs any more may be retired. No layered `Update`/`Correction` notes.

**Conflict found:** the record-decision command forbids appending an `Update` section, the sync-docs command lets a stale entry be "annotated", and 77 `**Update:**` notes were added in this task on that basis. Dates exist today but with no common form (`Status` suffixes such as `(done 2026-06-26)`, `Update (2026-07-25)`, and the optional `Verified` line).

**Policy (the content of the one canonical section):**
1. **When to write** a record: the worthiness gate (moved from the command, unchanged); one record per decision, not per session or batch.
2. **A name, path, version or count drifted** (the decision itself did not change): fix it in the main text and stamp `**Verified:**` with the day it was confirmed against the code. No `Changed`, no `History`.
3. **The content of the decision changed** (what is decided, a rejected alternative, a consequence): rewrite the main text to the current decision, set `**Changed:** YYYY-MM-DD`, append a dated line to `**History:**` (`- YYYY-MM-DD: was <old>; now <new>; reason: <why, only when the entry, the code or the commit message states it, never invented>`).
4. **A different record takes over:** `Status` becomes `Superseded by ADR-NNN` (a clean pointer, no restated rationale); the new record is self-contained.
5. **Retiring:** a record whose subject is gone, or that nobody needs (settled, low `Applied`, nothing depends on it), is removed only in a dedicated review the user approves; its number is never reused or renumbered; a gap in numbering means "removed in a review"; the removal is listed in the commit message.
6. **Entry shape:** heading, `Status` (`Accepted` / `Superseded by ADR-NNN` / `Deprecated`), then the optional lines `Changed`, `Verified`, `Applied`, `Also affects`, then Context, Decision, Consequences, Rejected alternatives, History. Dates live in `Changed`/`Verified`/`History`, no longer in `Status`; existing dated `Status` lines are migrated when an entry is next touched.
7. **Open goals** stay in the entry; a realized goal is marked done with the date in the same change.

**Where it lives (one canonical home):** a new path-scoped rules file `.claude/rules/adr.md` with `paths: ["**/DECISIONS.md"]`; it loads when any `DECISIONS.md` is read or edited. Run `bash .claude/nav/scripts/check-rule-path-globs.sh` after adding the glob.

**Files to change (each keeps only a pointer or its own mechanics, no restated policy):**
- new `.claude/rules/adr.md` (the policy above) and its row in `.claude/rules/README.md`;
- `.claude/commands/record-decision.md`: procedure only; the three paragraphs about the gate, one record per decision and "supersede, don't append" become a pointer; add the modes `new`, `change` (edit in place plus `Changed`/`History`) and `retire`; the entry template gains `Changed` and `History`;
- `.claude/commands/sync-docs.md`: the `DECISIONS.md` bullet of step 3 and step A4 item 2 follow points 2 to 4; the status vocabulary line in step A2 drops "with dates where useful";
- `.claude/rules.md`: the two always-loaded triggers stay short (regenerate the index after any edit; stamp `Verified` when confirmed against code) and point to the new file; the Definition of Done bullet is reworded ("a new decision, or an in-place change with a `History` line");
- `CLAUDE.md` "Architectural Decisions Log": the rule bullets about superseding and annotating become one pointer; the facts about where decisions live stay;
- `.claude/skills/module-doc-standards/SKILL.md` (the worthiness-gate pointer), `.claude/nav/README.md`, `.claude/nav/flows.md` and `.claude/commands/README.md` (the `/record-decision` description);
- `.claude/nav/scripts/generate-adr-index.sh`: recognise the optional `**Changed:**` line without breaking the `Applied` and `Also affects` parsing; whether the index gets a `Changed` column is decided after checking the consumers of the table in the architecture map generator;
- `.claude/DECISIONS.md`: one record of this policy through `/record-decision`.

**Migration of the 77 notes added in this task (a second, separately approved step):** a note about a drifted name, path, version or count is folded into the main text and the note is removed, `Verified` stamped; a note about a changed decision becomes a rewritten main text plus `Changed` and a `History` line, note removed; older pre-existing `Update (date)` notes stay until their entry is next touched.

**Checks:** the index regenerates with no warning; `check-rule-path-globs.sh` reports nothing unintended for the new glob; a search for `Correction`, `Amendment`, `Update` and `annotate` in the commands, rules and skills finds no remaining conflicting instruction; the architecture map generator runs clean.

## Related

- [improvement-250](improvement-250-query-predicate-port-for-unbounded-cross-module-filters.md) (where the ArchUnit and helper findings came up), [improvement-248](../../tasks/improvement-248-ai-instructions-tighten-and-doc-sync-remaining.md) (item 5 is this task's item 4), [improvement-133](../../tasks/improvement-133-deferred-oversized-review-findings.md) (entries 9, 13, 15, 21, 36, 37).

## Operational notes
- token_cost_review: n/a
- token_cost_research: n/a
- token_cost_verification: 5028124
- review_signal_ratio: n/a
- context_loading_task_type: Architectural change (new SPI, new `*Port`/`*Hook`, schema change touching ownership/FKs)
- context_loading_consulted: yes
- context_loading_matched: yes
- flows_situation: repo-wide documentation audit and sync, ArchUnit rule repair, one policy for decision records
- flows_chosen: /sync-docs --full-audit
- flows_matched: yes
- haiku_decomposition_used: yes
- haiku_decomposition_dispatch_count: 70
- haiku_decomposition_rework_needed: 8 / 70
- adrs_referenced: ADR-006 (.claude)

### Agent calls
- Align rules docs with the code | subagent_type=general-purpose (haiku) | tokens=86537 | tool_uses=20 | duration_s=63 | mode=background | batch=wave
- Audit CI ADRs | subagent_type=general-purpose (haiku) | tokens=173162 | tool_uses=13 | duration_s=379 | mode=background | batch=wave
- Audit app ADRs part 1 | subagent_type=general-purpose (haiku) | tokens=203138 | tool_uses=35 | duration_s=1272 | mode=background | batch=wave
- Audit app ADRs part 2 | subagent_type=general-purpose (haiku) | tokens=209770 | tool_uses=24 | duration_s=904 | mode=background | batch=wave
- Audit app ADRs part 3 | subagent_type=general-purpose (haiku) | tokens=178574 | tool_uses=24 | duration_s=819 | mode=background | batch=wave
- Audit app ADRs part 4 | subagent_type=general-purpose (haiku) | tokens=155474 | tool_uses=25 | duration_s=1063 | mode=background | batch=wave
- Audit app Javadoc part 1 | subagent_type=general-purpose (haiku) | tokens=156345 | tool_uses=22 | duration_s=388 | mode=background | batch=wave
- Audit app Javadoc part 2 | subagent_type=general-purpose (haiku) | tokens=186891 | tool_uses=22 | duration_s=665 | mode=background | batch=wave
- Audit app Javadoc part 3 | subagent_type=general-purpose (haiku) | tokens=142737 | tool_uses=22 | duration_s=485 | mode=background | batch=wave
- Audit infra headers part 1 | subagent_type=general-purpose (haiku) | tokens=189808 | tool_uses=25 | duration_s=791 | mode=background | batch=wave
- Audit infra headers part 2 | subagent_type=general-purpose (haiku) | tokens=139742 | tool_uses=22 | duration_s=301 | mode=background | batch=wave
- Audit integration-tests Javadoc | subagent_type=general-purpose (haiku) | tokens=193966 | tool_uses=28 | duration_s=661 | mode=background | batch=wave
- Audit libs and root pom | subagent_type=general-purpose (haiku) | tokens=132885 | tool_uses=29 | duration_s=736 | mode=background | batch=wave
- Audit mcp Javadoc | subagent_type=general-purpose (haiku) | tokens=240861 | tool_uses=69 | duration_s=1285 | mode=background | batch=wave
- Audit module READMEs | subagent_type=general-purpose (haiku) | tokens=288905 | tool_uses=54 | duration_s=986 | mode=background | batch=wave
- Audit orchestrator Javadoc | subagent_type=general-purpose (haiku) | tokens=168646 | tool_uses=23 | duration_s=437 | mode=background | batch=wave
- Audit orchestrator and audit ADRs | subagent_type=general-purpose (haiku) | tokens=208631 | tool_uses=19 | duration_s=885 | mode=background | batch=wave
- Audit platform-commons ADRs | subagent_type=general-purpose (haiku) | tokens=205483 | tool_uses=23 | duration_s=930 | mode=background | batch=wave
- Audit platform-commons Javadoc | subagent_type=general-purpose (haiku) | tokens=224646 | tool_uses=25 | duration_s=571 | mode=background | batch=wave
- Audit remaining ADR files | subagent_type=general-purpose (haiku) | tokens=134842 | tool_uses=21 | duration_s=373 | mode=background | batch=wave
- Audit rest-api Javadoc | subagent_type=general-purpose (haiku) | tokens=151074 | tool_uses=31 | duration_s=523 | mode=background | batch=wave
- Audit rules and CLAUDE.md | subagent_type=general-purpose (haiku) | tokens=333416 | tool_uses=74 | duration_s=1763 | mode=background | batch=wave
- Audit scripts ADRs | subagent_type=general-purpose (haiku) | tokens=143394 | tool_uses=22 | duration_s=622 | mode=background | batch=wave
- Audit starters A Javadoc | subagent_type=general-purpose (haiku) | tokens=238914 | tool_uses=44 | duration_s=901 | mode=background | batch=wave
- Audit starters B Javadoc | subagent_type=general-purpose (haiku) | tokens=222188 | tool_uses=75 | duration_s=1285 | mode=background | batch=wave
- Audit tooling ADRs | subagent_type=general-purpose (haiku) | tokens=188214 | tool_uses=24 | duration_s=740 | mode=background | batch=wave
- Audit tooling READMEs | subagent_type=general-purpose (haiku) | tokens=216418 | tool_uses=33 | duration_s=1030 | mode=background | batch=wave
- Create ADR policy rules file and pointers | subagent_type=general-purpose (haiku) | tokens=113735 | tool_uses=18 | duration_s=59 | mode=background | batch=wave
- Create task 256 file and rank it at the top of the backlog | subagent_type=general-purpose (haiku) | tokens=82491 | tool_uses=7 | duration_s=42 | mode=background | batch=wave
- Disambiguate Superseded pointer and add the rule | subagent_type=general-purpose (haiku) | tokens=61549 | tool_uses=7 | duration_s=26 | mode=background | batch=wave
- Fix ADR snapshot registration note | subagent_type=general-purpose (haiku) | tokens=60613 | tool_uses=4 | duration_s=17 | mode=background | batch=wave
- Fix CI ADRs | subagent_type=general-purpose (haiku) | tokens=123903 | tool_uses=23 | duration_s=324 | mode=background | batch=wave
- Fix McpTool text and move principal | subagent_type=general-purpose (haiku) | tokens=122199 | tool_uses=40 | duration_s=246 | mode=background | batch=wave
- Fix app ADRs part A | subagent_type=general-purpose (haiku) | tokens=158364 | tool_uses=75 | duration_s=4375 | mode=background | batch=wave
- Fix app ADRs part B | subagent_type=general-purpose (haiku) | tokens=185939 | tool_uses=100 | duration_s=4605 | mode=background | batch=wave
- Fix app Javadoc slice 1 | subagent_type=general-purpose (haiku) | tokens=188487 | tool_uses=148 | duration_s=4919 | mode=background | batch=wave
- Fix app Javadoc slice 2 | subagent_type=general-purpose (haiku) | tokens=201250 | tool_uses=90 | duration_s=4724 | mode=background | batch=wave
- Fix app Javadoc slice 3 | subagent_type=general-purpose (haiku) | tokens=164918 | tool_uses=85 | duration_s=4651 | mode=background | batch=wave
- Fix infra headers part 1 | subagent_type=general-purpose (haiku) | tokens=201168 | tool_uses=112 | duration_s=4405 | mode=background | batch=wave
- Fix infra headers part 2 | subagent_type=general-purpose (haiku) | tokens=125055 | tool_uses=31 | duration_s=3630 | mode=background | batch=wave
- Fix integration-tests docs | subagent_type=general-purpose (haiku) | tokens=166783 | tool_uses=32 | duration_s=450 | mode=background | batch=wave
- Fix libs and root pom docs | subagent_type=general-purpose (haiku) | tokens=88505 | tool_uses=28 | duration_s=4103 | mode=background | batch=wave
- Fix module READMEs | subagent_type=general-purpose (haiku) | tokens=208043 | tool_uses=42 | duration_s=586 | mode=background | batch=wave
- Fix orchestrator audit attachment ADRs | subagent_type=general-purpose (haiku) | tokens=146444 | tool_uses=37 | duration_s=4136 | mode=background | batch=wave
- Fix orchestrator docs | subagent_type=general-purpose (haiku) | tokens=155327 | tool_uses=79 | duration_s=4595 | mode=background | batch=wave
- Fix platform-commons ADRs | subagent_type=general-purpose (haiku) | tokens=143876 | tool_uses=34 | duration_s=3922 | mode=background | batch=wave
- Fix platform-commons docs | subagent_type=general-purpose (haiku) | tokens=159478 | tool_uses=69 | duration_s=4615 | mode=background | batch=wave
- Fix rest-api docs | subagent_type=general-purpose (haiku) | tokens=79921 | tool_uses=21 | duration_s=478 | mode=background | batch=wave
- Fix rules and CLAUDE.md | subagent_type=general-purpose (haiku) | tokens=163527 | tool_uses=79 | duration_s=4404 | mode=background | batch=wave
- Fix scripts ADRs | subagent_type=general-purpose (haiku) | tokens=104013 | tool_uses=18 | duration_s=269 | mode=background | batch=wave
- Fix small-module ADRs | subagent_type=general-purpose (haiku) | tokens=81940 | tool_uses=16 | duration_s=279 | mode=background | batch=wave
- Fix stage graph paragraph in CI ADR | subagent_type=general-purpose (sonnet) | tokens=82240 | tool_uses=11 | duration_s=58 | mode=background | batch=wave
- Fix starters A docs | subagent_type=general-purpose (haiku) | tokens=98260 | tool_uses=26 | duration_s=701 | mode=background | batch=wave
- Fix starters B docs | subagent_type=general-purpose (haiku) | tokens=120845 | tool_uses=37 | duration_s=3921 | mode=background | batch=wave
- Fix the wrapper of four ArchUnit rules | subagent_type=general-purpose (haiku) | tokens=80501 | tool_uses=7 | duration_s=32 | mode=background | batch=wave
- Fix tooling ADRs | subagent_type=general-purpose (haiku) | tokens=133464 | tool_uses=26 | duration_s=627 | mode=background | batch=wave
- Fix tooling READMEs | subagent_type=general-purpose (haiku) | tokens=141619 | tool_uses=37 | duration_s=3776 | mode=background | batch=wave
- Fix two inaccurate Javadoc lines | subagent_type=general-purpose (haiku) | tokens=73746 | tool_uses=7 | duration_s=30 | mode=background | batch=wave
- Migrate CI ADR notes | subagent_type=general-purpose (sonnet) | tokens=111969 | tool_uses=19 | duration_s=187 | mode=background | batch=wave
- Migrate audit starter ADR notes | subagent_type=general-purpose (sonnet) | tokens=89503 | tool_uses=10 | duration_s=129 | mode=background | batch=wave
- Migrate integration-tests ADR notes | subagent_type=general-purpose (sonnet) | tokens=75031 | tool_uses=9 | duration_s=71 | mode=background | batch=wave
- Migrate marketplace-app ADR notes | subagent_type=general-purpose (sonnet) | tokens=243127 | tool_uses=81 | duration_s=1069 | mode=background | batch=wave
- Migrate orchestrator ADR notes | subagent_type=general-purpose (sonnet) | tokens=95837 | tool_uses=23 | duration_s=202 | mode=background | batch=wave
- Migrate platform-commons ADR notes | subagent_type=general-purpose (sonnet) | tokens=125508 | tool_uses=13 | duration_s=180 | mode=background | batch=wave
- Migrate scripts ADR notes | subagent_type=general-purpose (sonnet) | tokens=96813 | tool_uses=20 | duration_s=150 | mode=background | batch=wave
- Migrate small tooling ADR notes | subagent_type=general-purpose (sonnet) | tokens=92661 | tool_uses=22 | duration_s=184 | mode=background | batch=wave
- Move taxon helpers to base class | subagent_type=general-purpose (haiku) | tokens=124295 | tool_uses=23 | duration_s=462 | mode=background | batch=wave
- Nested Javadoc app slice 1 | subagent_type=general-purpose (haiku) | tokens=143594 | tool_uses=55 | duration_s=390 | mode=background | batch=wave
- Nested Javadoc app slice 2 | subagent_type=general-purpose (haiku) | tokens=124381 | tool_uses=59 | duration_s=342 | mode=background | batch=wave
- Nested Javadoc other modules | subagent_type=general-purpose (haiku) | tokens=121054 | tool_uses=45 | duration_s=305 | mode=background | batch=wave
- Record the ADR policy decision | subagent_type=general-purpose (haiku) | tokens=67954 | tool_uses=7 | duration_s=22 | mode=background | batch=wave
- Register feedback snapshot subtypes | subagent_type=general-purpose (haiku) | tokens=82974 | tool_uses=13 | duration_s=46 | mode=background | batch=wave
- Remove duplicated ADR policy from commands | subagent_type=general-purpose (haiku) | tokens=85310 | tool_uses=17 | duration_s=66 | mode=background | batch=wave
- Remove last duplicated lines in change procedure | subagent_type=general-purpose (haiku) | tokens=61834 | tool_uses=6 | duration_s=19 | mode=background | batch=wave
- Remove stale allow-list mention in README | subagent_type=general-purpose (haiku) | tokens=64082 | tool_uses=4 | duration_s=19 | mode=background | batch=wave
- Replace Optional-parameter helper | subagent_type=general-purpose (haiku) | tokens=82693 | tool_uses=11 | duration_s=61 | mode=background | batch=wave
- Restore attachment entity_id remarks | subagent_type=general-purpose (haiku) | tokens=60563 | tool_uses=5 | duration_s=27 | mode=background | batch=wave
- Restore verified test rationale comments | subagent_type=general-purpose (haiku) | tokens=105174 | tool_uses=22 | duration_s=125 | mode=background | batch=wave
- Rewrite record-decision and sync-docs for ADR policy | subagent_type=general-purpose (sonnet) | tokens=77869 | tool_uses=13 | duration_s=138 | mode=background | batch=wave
- Small documentation fixes group 1 | subagent_type=general-purpose (haiku) | tokens=125218 | tool_uses=34 | duration_s=123 | mode=background | batch=wave
- Snapshot registration test and rule | subagent_type=general-purpose (sonnet) | tokens=85332 | tool_uses=8 | duration_s=88 | mode=background | batch=wave
- Teach the ADR index script the Changed line | subagent_type=general-purpose (sonnet) | tokens=75908 | tool_uses=4 | duration_s=32 | mode=background | batch=wave
- Write the meta-test that proves each ArchUnit rule can fail | subagent_type=general-purpose (sonnet) | tokens=85978 | tool_uses=6 | duration_s=66 | mode=background | batch=wave

### Script/command runs
- scripts/build-and-test.sh --unit-test marketplace-app --no-integration | duration_s=255 | mode=background | result=pass
- scripts/build-and-test.sh --no-unit --integration --sandbox | duration_s=474 | mode=background | result=pass
- scripts/build-and-test.sh --unit --integration --sandbox | duration_s=678 | mode=background | result=pass
- scripts/build-and-test.sh --unit --integration --sandbox | duration_s=570 | mode=background | result=pass
- scripts/build-and-test.sh --unit --integration --sandbox | duration_s=573 | mode=background | result=pass
- scripts/build-and-test.sh --unit --integration --sandbox | duration_s=585 | mode=background | result=pass
- scripts/ci.sh --foreground | duration_s=1611 | mode=background | result=pass
- scripts/ci.sh --foreground | duration_s=1587 | mode=background | result=pass

### Commands used
- /sync-docs | uses=1 | failed=0 | note=--full-audit over 26 agents found about 1020 findings; six fix agents were cut off by a usage limit and resumed; one generator error showed an agent's changelog edit broke the architecture map generator
- /ci | uses=2 | failed=0 | note=both full runs green; one began while a DECISIONS.md edit was in flight, so the rule about finishing ADR edits before triggering it was not met that time
- /doctor prompt-audit | uses=1 | failed=0 | note=11 findings over .claude/rules; the rewrite items were applied and three contradictions were resolved with the user
