# improvement-281: Replace the custom attachment gallery and lightbox with a maintained component, or drop the embedded iframe

**Type:** improvement
**Module:** `marketplace-app/src/main/java/org/ost/marketplace/ui/views/components/attachment/` (gallery, lightbox, card lightbox, video), `marketplace-app/src/main/java/org/ost/marketplace/ui/views/utils/LightboxUtil.java` and `FocusTrapUtil.java`, `marketplace-app/src/main/frontend/themes/my-app/attachment-gallery.css` and `card-lightbox.css`, `playwright/e2e/` (lightbox flows)
**Priority:** high
**When:** independent, no blockers

## Current state

The attachment gallery and the lightbox are custom Vaadin code: 10 classes in `ui/views/components/attachment/` (949 lines), `LightboxUtil` (44 lines) and two stylesheets (337 lines); 7 source files refer to the lightbox classes and 4 Playwright files drive it. The lightbox is a `Div` with `role="dialog"` and `aria-modal="true"`; a YouTube clip is an embedded cross-origin iframe.

- **Focus gap (measured):** a Playwright step puts focus on a button inside the embedded page and presses Tab; focus leaves the lightbox and `document.activeElement` becomes `BODY`. The step failed on both attempts. The cause: `FocusTrapUtil` listens for `keydown` on the lightbox element, and key presses inside a cross-origin iframe never reach the page. The same trap serves `BaseOverlay`. The video lightbox (uploaded WebM) keeps the focus inside.
- **Empty state:** `AttachmentGallery` builds its empty state by hand with a `Span` (line 105 at the time of writing) instead of the shared empty-state view.

## Why change

The gallery and the lightbox keep producing problems of their own (focus, video, iframe handling) and every fix adds custom JavaScript or CSS to code the project maintains alone. A maintained component, or a design without the embedded iframe, could remove the class of problems instead of patching one at a time.

## Expected benefit

Less custom code to maintain in the gallery and the lightbox, keyboard use with the focus kept inside the viewer on every media type, and decisions taken from measured candidates instead of one fix after another.

## Approach

Research first (`/deep-research`), then a decision with the owner, then the implementation in this task. Candidates, each to be measured against the criteria, not assumed:

- **Vaadin 25.4 `Video` and `Audio` components** for uploaded video: browser players, files that are not public, play and end events; the release does not mention YouTube or embedded players, nor a carousel, gallery or lightbox. The project is on 25.3.5 now.
- **Splide Add-on 2.0.0:** images and videos (YouTube, Vimeo, HTML), full screen; its page states no license, keyboard use or accessibility.
- **A JavaScript lightbox wrapped for Vaadin** (GLightbox, PhotoSwipe; MIT per search results only, lightGallery is GPLv3 or commercial, Fancybox is paid for production): the licenses are to be checked at the source.
- **No embedded iframe:** a preview with a link that opens the clip on YouTube. It removes the cause of the focus gap and changes the product behaviour.

Criteria: compatibility with the Vaadin version of the project, license, images and uploaded video and YouTube, keyboard use with the focus kept inside (also over an iframe), maintenance state, amount of work, effect on the existing tests.

If the lightbox stays an iframe viewer, the focus gap has options that were put to the owner and reviewed: focus guards in `FocusTrapUtil` (two guard elements with `tabindex="0"` made through the Element API as the first and last child of the root, a `focusin` listener that moves the focus to the last or the first real element, the guards excluded from the tabbable selector, no `aria-hidden`, hidden visually only, installed once the root has its children); a `focusin` listener on the document (does not fire when the focus goes to `BODY`); an inert background or a native `<dialog>` with `showModal()` (the focus still goes to the browser interface and does not cycle; not measured); the iframe taken out of the tab order (rejected: a keyboard user cannot operate the video). The recommendation was the focus guards, and an inert background to be measured first by a temporary test change.

The reproduction, taken out of spec 05 so that the suite stays green, is the acceptance step of the focus gap (node 3.3). In the step that opens the YouTube lightbox of the advertisement test, with the helper `expectTabFocusStaysInLightbox(page)` that already serves the video lightbox:

```js
await page.route('https://www.youtube.com/embed/**', route => route.fulfill({ status: 200, contentType: 'text/html', body: '<!doctype html><html><body><button>play</button></body></html>' }));
// ... open the YouTube lightbox ...
await expect(lightboxIframe(page)).toBeVisible();
await lightboxIframe(page).contentFrame().getByRole('button', { name: 'play' }).focus();
await expectTabFocusStaysInLightbox(page);
```

Measured result: `focus after Tab`, expected `inside`, received `outside: BODY`, on both attempts. An empty embed page has nothing to focus, so the route with one button is needed; with focus inside a cross-origin iframe the parent's `document.activeElement` is the iframe element, which is inside the lightbox, so the failure shows at the Tab that leaves the iframe.

## Structure and status

```text
281 Replace the gallery and lightbox
├─ 1. Research (`/deep-research`: candidates, criteria, plans)   ⬜
├─ 2. Decision with the owner, recorded with the decision command   ⬜
├─ 3. Implementation of the chosen way   ⬜
│   ├─ 3.1 A prototype on one flow, checked against the criteria   ⬜
│   ├─ 3.2 The gallery and the lightbox on the chosen component or without the iframe   ⬜
│   ├─ 3.3 Playwright lightbox flows and helpers follow, including Tab focus on every media type (the embedded page with one button is the acceptance step of the focus gap)   ⬜
│   ├─ 3.4 The old classes, styles and iframe handling removed   ⬜
│   ├─ 3.5 Documentation, rules and the affected decision records updated   ⬜
│   ├─ 3.6 Taken in from the UI template consistency audit: the empty state built by hand in the gallery, and the template outlier of the lightbox class if it still holds   ⬜
│   └─ 3.7 Taken in from improvement-280 node 2.12: the focus gap of the YouTube lightbox is closed by the chosen component, or by the focus guards if the iframe stays   ⬜
└─ 4. Closing the task (Operational notes, full suite, move to completed, BACKLOG row, archive, counters)   ⬜
```

## Related

- [improvement-280](../completed/tasks/improvement-280-outside-review-remarks-tab-switch-deleted-author-og-cache-restore-privilege-check.md) node 2.12: the focus gap of the YouTube lightbox, reproduced there, moved here.
- [improvement-055](improvement-055-ui-vaadin-template-consistency-audit.md): the source of the empty-state and lightbox template items taken in (3.6). Two other gallery items of its July findings no longer hold: the direct notification call is gone and no Facebook text was found in the video input hint.
- [improvement-096](improvement-096-responsive-mobile-adaptation-pass.md): phase 2 covers the gallery grid wrap and the lightbox fit to the viewport; the gallery styles change here, so the two are to be agreed.
- [improvement-129](improvement-129-marketplace-feed-modernization.md): the in-card image carousel is an idea of the feed modernization.
- [improvement-277](../completed/tasks/improvement-277-e2e-test-ids-and-test-code-refactoring.md) and [improvement-279](improvement-279-e2e-test-refactoring-and-selective-runs.md): the Playwright lightbox flows it touches.
- Decision records of the attachment starter on the iframe sandbox attribute and the patching of the iframe address; they change if the iframe goes.
- Sources read: [Vaadin 25.4 release](https://vaadin.com/blog/vaadin-25-4-release), [Splide Add-on](https://vaadin.com/directory/component/splide-addon), [focus-trap demo](https://focus-trap.github.io/focus-trap) (a focusable element before and after an iframe), [WAI-ARIA APG modal dialog](https://www.w3.org/WAI/ARIA/apg/patterns/dialog-modal/), [WCAG No Keyboard Trap](https://www.w3.org/TR/UNDERSTANDING-WCAG20/keyboard-operation-trapping.html), [axe aria-hidden-focus](https://dequeuniversity.com/rules/axe/html/4.10/aria-hidden-focus).
- Pointers from a search, not read at the source: [lightbox libraries compared](https://npm-compare.com/glightbox,lightbox2,lightgallery,magnific-popup,photoswipe,viewerjs), [Vaadin Add-on Directory](https://vaadin.com/directory-help).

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
