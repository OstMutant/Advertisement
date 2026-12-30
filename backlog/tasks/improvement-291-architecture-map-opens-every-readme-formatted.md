# improvement-291: The architecture map opens every README formatted

**Type:** improvement of the architecture map
**Module:** `docs/architecture/scripts/` (the generator of the map), `docs/architecture/page/` (the map's page code),
`docs/architecture/vendor/` (the page's libraries)
**Priority:** low
**When:** independent, no blockers

## Current state

- A module page and a script-folder page of the map show their README, formatted by the page's own partial renderer
  (`mdBlockToHtml()` in `docs/architecture/page/system.js`).
- A link to a README opens the file itself in a new tab, so a browser shows the raw text.
- The texts of 54 of the 60 README files are in the map. The map is 1.2 MB, its libraries 0.75 MB, and the map and
  its data file are tracked in git.
- Inside a shown README some links lead nowhere: `mdInlineToHtml()` treats any link with a `/` as relative to the
  repository root, so `../...` and `src/...` of a module README are wrong. An in-page `#` link and a `---` separator
  print as raw Markdown.

## Why change

Someone who gets the code opens the map to see how the project is built. A README that opens as raw text is hard to
read, and the same file on GitHub is formatted.

## Expected benefit

The reader opens the map as a file and reads every README, formatted and with working links, without leaving the map
and without installing or running anything.

## Approach

1. **README files, decided by the owner.** Every README stays in the map as text, and that copy is accepted. A click
   on a README shows it inside the map, formatted. The map is opened locally as a file, and reading it needs no
   server, Docker, plugin or other installation. The map is built completely, not with a selected part of its data.
   No class list is added to the map.
   - Not decided: the map's own renderer is extended, or a library is added (the GitHub look of
     `github-markdown-css` with the parser `marked`, both MIT, about 0.1 MB in `vendor/`). `marked` was rejected once
     (ADR-037 of `docs/architecture/scripts`), so a library changes that decision; it does not sanitize its output.
   - Diagrams stay drawn by the map's own renderer (ADR-036), so they differ from GitHub.
   - Looked at and not chosen: a link to GitHub, a local server or launch command, a browser extension.
2. **Git, decided by the owner.** The map stays in git: the changes there are expected to be small.

## Structure and status

1. Every README is read in the map as on GitHub ⬜
   1.1 All 60 README texts are in the map (6 are missing) ⬜
   1.2 A link to a README leads to its view in the map ⬜
   1.3 It is formatted: the renderer is chosen (Approach item 1) and built ⬜
   1.4 Links inside a README resolve from its own folder; anchors and separators work ⬜

## Related

- [improvement-289](improvement-289-missing-tests-test-map-and-development-tools.md), finding 20.321: in-page anchor
  links of the root README print as raw Markdown on the map.
- Decisions: ADR-037 (`docs/architecture/scripts`), what the map shows of a README and why no Markdown library;
  ADR-036 (`docs/architecture/scripts`), no Mermaid library.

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

### Commands used
- /new-task | uses=1 | failed=0 | note=n/a
