# improvement-283: E2E suite and scenario page: bugs and improvements found while checking them (collector)

**Type:** improvement (a collector: bugs and improvements found in the e2e suite, the scenario page and what the tests show of the application)
**Module:** `playwright/e2e/` (specs, `_flows/`, `_helpers.js`), `playwright/scenario-reporter.js`, `playwright/pw-report/`, `.claude/rules/playwright.md`, and `marketplace-app` where a finding concerns the application itself (the description field of the advertisement form)
**Priority:** medium-high
**When:** independent, no blockers

## Current state

The findings below were seen while the scenario page (`playwright/pw-report/scenarios.html`) was built and read; the closed task [improvement-279](../completed/tasks/improvement-279-e2e-test-refactoring-and-selective-runs.md) listed them as side findings and decided none. Each is stated as seen, with what is not verified.
- After "Discard changes" on a new advertisement the description is empty, but the counter under it still shows "33 / 2000", the length of the text typed before. Seen in the picture `form-after-discard` of the step at `playwright/e2e/_flows/advertisement.flow.js` line 409; the step asserts that the title is empty and the editor text is blank, never the counter. The counter is drawn by `marketplace-app/src/main/frontend/quill-editor.js`, whose `set value` puts the new text in silently and does not update the counter (finding X1 of the full-project review; read in code, not run); the picture may also be taken before the counter updates.
- The scenario page has not been seen in a CI run; CI copies the whole report folder, so it should be there.
- 37 repeated pictures are left on the page of the last full run (most are a screen that returns to an earlier look, or the same action in a later step); which of them are mistakes was not decided.
- `.claude/rules/playwright.md` (the `--full` flag) says spec 06 takes about 2 minutes to seed; the logical analysis of the closed task found its 214 s are UI round trips, so the sentence is probably stale.
- `--ux` costs about 141 s (11%) of a full run: 941 screenshots.
- `playwright/pw-report/` holds 64 MB on disk against 800 KB in the container after the last run; the copy merges into the folder; not examined.
- From the full-project review (gaps P7 and P9, both low): no test checks that demoting a signed-in user takes the extra rights away from the open session, and none asserts that a user without the right sees no Moderation tab. The role is read again on each request and the server refuses the queue.

## Why change

A possible application bug is hidden in a picture, and two of the pictures on the page do not show what their caption says. The rest are stale text and unexamined costs. Without a place that collects them they are found again by the next person who reads the page.

## Expected benefit

The counter bug is confirmed or ruled out; the pictures of the page show what they say; the rules file states what is true; the cost of `--ux` and of the report folder is known before anyone decides about it.

## Approach

Each finding is checked first, then fixed or dropped; new findings are added as new nodes, each with its source.
- The counter: reproduce by hand (type a description, press "Discard changes", read the counter); if it stays, update the counter in `set value` of `quill-editor.js` as a separate change, and add the counter to the assertions of that step; if it does not stay, the picture was taken too early, so wait for the counter before the shot.
- The demoted user and the Moderation tab: add each check at the lowest level that can see it.
- The CI check: read the scenarios page of the next CI run; no code unless it is missing.
- The 37 repeats: list them with the page of the next full run, decide per case (error, or by design) and remove the cause of each error.
- The stale sentence: measure the seeding of spec 06 and rewrite the sentence with the measured number.
- `--ux` cost and the report folder size: measure and write the result here; decide only if a number is a problem.

## Structure and status

```text
283 E2E suite and scenario page: bugs and improvements found while checking them
├─ 1. Counter "33 / 2000" after "Discard changes" on a new advertisement (possible application bug)   ⬜
├─ 2. The second picture of the large view in spec 05 was an empty frame equal to the first   ✅ 2026-12-23 `large-view-second-item` waits for the slide in view and shows the image
├─ 3. The scenarios page in a CI run   ⬜
├─ 4. The 37 repeated pictures left: error or by design, per case   ⬜
├─ 5. The sentence that spec 06 takes about 2 minutes to seed in `playwright.md`   ⬜
├─ 6. The cost of `--ux` (about 11% of a full run)   ⬜
├─ 7. The size of `playwright/pw-report/` on disk (64 MB against 800 KB in the container)   ⬜
├─ 8. `runCrossUserMediaReplaceFlow` (`advertisement.flow.js`) removes its temp images only when its steps pass; a failed step leaves them in `/tmp`   ⬜
├─ 9. The header shifts when the logo arrives: the image has no reserved size (`HeaderBar.java:57`); seen on a slowed page load, to consider   ⬜
├─ 10. A demoted user's open site session loses the extra rights: checked by no test   ⬜
└─ 11. A user without the right sees no Moderation tab: asserted by no test   ⬜
```

## Related

- [improvement-279](../completed/tasks/improvement-279-e2e-test-refactoring-and-selective-runs.md): the task that built the scenario page and listed these as side findings.
- The decision record of the scenario reporter and the one of the `--ux` flag in `playwright/DECISIONS.md` (find them through `.claude/nav/adr-index.md`).
- `.claude/rules/playwright.md`, "Step naming pattern" and "Test naming pattern".
- [review report](../completed/tasks/improvement-284-full-project-review-and-documentation-audit.md): findings X1, P7 and P9.

## Operational notes
- token_cost_review: n/a
- token_cost_research: n/a
- token_cost_verification: n/a
- review_signal_ratio: n/a
- context_loading_task_type: n/a
- context_loading_consulted: n/a
- context_loading_matched: n/a
- flows_situation: n/a
- flows_chosen: n/a
- flows_matched: n/a
- haiku_decomposition_used: n/a
- haiku_decomposition_dispatch_count: n/a
- haiku_decomposition_rework_needed: n/a
- adrs_referenced: none
