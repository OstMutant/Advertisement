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

Research done on 2026-12-22 (the `deep-researcher` agent, 25 sources; the working folder is removed with the owner's approval). The plan below is its result with the owner's decisions and two additions.

### The problem this solves

- **Two viewers instead of one.** The card opens a Vaadin dialog with arrows and thumbnails; a
  thumbnail in the opened advertisement opens a second, hand-made viewer that shows one item with no
  way to move to the next. They look and behave differently and are maintained twice.
- **The keyboard escapes the viewer (measured).** In the hand-made viewer the YouTube player is the
  last thing in it, so Tab from inside the player jumps to the page behind. The project's focus trap
  cannot see key presses inside YouTube's frame.
- **The edit form has no preview.** Tiles in the form cannot be opened; files cannot be dropped onto
  the gallery; the empty state is built by hand instead of the shared one.
- **Fragile plumbing.** Switching media in the card viewer goes through JavaScript strings sent from
  Java (an ADR-009 workaround, element ids, `about:blank`), spread over six classes.

### The means needed

**Proposal: one small viewer element of our own, with no new library.** It follows the pattern the
project already uses for the rich-text editor (ADR-021: a Java class plus one JavaScript file), and it
is built from what browsers now do by themselves:

- the browser's own modal window (`<dialog>`): it greys out and blocks the page behind, closes with
  Esc, and is announced as a dialog by screen readers, with no trap code of ours;
- the browser's own swipe (CSS scroll snapping): a finger or a trackpad moves between items, with
  arrow buttons and the keyboard arrows doing the same;
- a YouTube preview first, the player only on a click (the "facade" pattern, as in Google's
  lite-youtube-embed): fast to open, nothing from YouTube loads until the user wants it;
- in the edit form, Vaadin's own upload parts that the project already has in version 25.3.5:
  a drop zone over the whole gallery, an add button and a built-in progress and error list.

Why this one and not a ready-made library (checked at the source, details in `notes.md`):

| Way | What decided it |
|---|---|
| **Our small element (proposed)** | All three media kinds, swipe, keyboard; no dependency; about 300 lines and 6 classes less than today (10 classes become 4) |
| Tidy up on Vaadin only (runner-up) | Fixes the defects and removes the second viewer (about 150 lines less), keeps the JavaScript-string plumbing, no swipe, a server round trip per item |
| PhotoSwipe (MIT) | The best zoom and gestures, but it must know every photo's width and height in advance (we do not store them), and video and YouTube are hand-made anyway |
| GLightbox (MIT) | Fetches its video player from an outside site at run time; YouTube is still the same frame |
| Splide add-on for Vaadin | Its library has not been released since 2022; accessibility not stated; a carousel, not a viewer |
| Vaadin 25.4 Video | Only the player for uploaded videos; needs an upgrade; nothing for YouTube or the viewer |
| No YouTube player at all | Removes the focus problem, but sends people away from the site; the facade gives the same safety |
| lightGallery, Fancybox | Paid or GPL licences: excluded |

What would make another way better: the runner-up, if you want no new JavaScript in the project;
PhotoSwipe, if pinch-zoom on photos becomes a must and we start storing photo sizes.

### What the result will look like

**Card.** The card keeps its cover picture and the "camera 5" badge. A click opens the viewer at the
first item.

**The full-screen viewer** (one for every entry point):
- a dark, slightly blurred backdrop; the photo fills the screen without cropping; a thin top bar with
  "2 / 5" on the left and a round close button on the right;
- swipe left and right on a phone or a trackpad; round arrow buttons on the sides on desktop; the
  keyboard arrows, Home and End work too; a row of small thumbnails at the bottom with the current one
  outlined;
- an uploaded video plays in the browser's own player; it stops when you move to another item;
- a YouTube or Vimeo item first shows its picture with a large play button; one click starts the player
  in place; under it a small "Open in a new tab" link; moving away stops the clip;
- the neighbours are loaded in advance, so swiping never shows an empty frame; a picture that fails to
  load shows a short message in its place;
- Esc, the close button or a click on the backdrop closes it, and the keyboard returns to the thumbnail
  that opened it; Esc closes only the viewer, never the advertisement behind it;
- with the keyboard, Tab goes round the controls of the viewer only, on every kind of media, including
  from inside the YouTube player;
- for people who ask their system for less motion, there is no animation.

What makes it feel good without weight: native swipe with momentum, instant open (no server
round trip between items), a short fade-and-grow when it opens, preloaded neighbours, and a
YouTube preview instead of a heavy player.

**Opened advertisement.** The gallery is a tidy grid of square tiles that wraps on a narrow screen
(this also covers the gallery part of improvement-096 phase 2, see the decisions). Any tile opens the
viewer at that item, with arrows to the others (today it shows one item only).

**Edit form.**
- The same grid, with a count in the title: "Gallery 3 / 10".
- The last tile is a dashed "+ Add photos or video" tile. Files can also be dropped anywhere on the
  gallery; the gallery is highlighted while a file is dragged over it.
- While a file uploads, Vaadin's own list under the grid shows its progress; a file that is too large
  or of the wrong type shows the reason there; a failed upload shows the error notification as today.
- Every tile opens the same viewer as a preview, new and not yet saved files included.
- A round remove button in the tile's corner, always visible on touch screens and visible on hover or
  keyboard focus elsewhere; its name says which file it removes.
- The YouTube or Vimeo link field stays under the grid; Enter adds the link.
- At ten items the add tile and the drop zone switch off, and the title shows "10 / 10".
- When the gallery is empty: the shared empty-state block with a picture icon, "Gallery is empty" and
  "Drop photos or a video here, or add a YouTube or Vimeo link".
- Reordering and choosing the cover are not included; see the decisions.

**Acceptance checks** (all measured by Playwright, details in the machine plan):
1. Tab and Shift+Tab keep the focus inside the viewer for a photo, an uploaded video and a YouTube
   clip, from the card and from the opened advertisement.
2. The reproduction step (YouTube replaced by a page with one button, focus put on that button, Tab)
   now passes; today it fails with `outside: BODY`.
3. Esc in the viewer opened from the advertisement closes only the viewer.
4. The existing advertisement flows pass, with the locator changes listed in the machine plan.
5. Line count of the gallery, viewer and styles: 1,330 lines today (949 Java in the attachment folder,
   44 in `LightboxUtil`, 337 CSS); target about 1,000 or fewer, and 4 classes in the folder instead of 10.

### Cost

Estimates, not measurements.

| Part | Executor | Effort | Tokens (estimate) |
|---|---|---|---|
| Viewer element and its first use from the card (a prototype checked against the risks below) | opus | half a day | 200-300k |
| Gallery and edit form on the new parts, styles | sonnet | half a day | 250-400k |
| Removing the old classes, texts, imports | haiku | an hour | 30-60k |
| Playwright changes and new steps | sonnet | 2-3 hours | 150-250k |
| Decision records, rules, full test runs | main thread | 2-3 hours | 100-150k |
| **Total** | | **about 2 days** | **about 0.7-1.2 M** |

Reordering, if you choose it: another day (database column, domain method, form buttons, tests).

### Risks

- **YouTube start after the preview click** (not measured): the player is inside a restricted frame
  (ADR-008); the prototype checks that one click is enough to play. If not, the click opens the player
  and a second click plays it.
- **Esc closing two layers**: the advertisement window listens for Esc too; the element stops Esc
  from reaching it, and a Playwright step proves it.
- **Notifications over the viewer**: a notification shown while the viewer is open may not be
  clickable (browser top-layer rules, not measured). The viewer makes no server calls, so this is
  unlikely; noted for the prototype.
- **More JavaScript of our own**: about 170 lines in one file, like the rich-text editor. It is
  covered by the same Playwright flows, not by Java unit tests.
- **Test churn**: four Playwright files change (locators and three new steps).

### Where the project's practice differs from best practice

1. **Tab at the edge of a dialog.** The project's test (and the WAI-ARIA pattern) wants Tab to go round
   inside the viewer. The HTML standard's discussion closed in 2023 with the opposite view, backed by
   the W3C accessibility group: a browser modal window should let Tab reach the browser's own address
   bar, and no custom trap is needed. The plan keeps the project's way (it holds with the browser
   window too); the other way removes about 15 lines and changes the test.
2. **"If simple Java code works, use it" (guideline 1).** The proposed viewer moves item switching,
   swipe and keys to the browser. There is a precedent (ADR-021), but it is a choice; the runner-up keeps
   everything in Java.
3. **Decision records.** ADR-009 (sending the iframe address through JavaScript) no longer applies and
   would be retired; ADR-008 (restricted frame flags) stays, but its text names a method that goes away,
   so it is changed in place. ADR-021 is followed, not changed.
4. **Where the JavaScript file lives.** Vaadin's guide puts local modules of add-on jars under
   `src/main/resources/META-INF/frontend`; the project, an application, keeps them in
   `src/main/frontend` (ADR-021). The plan keeps the project's place.

Facts in the brief that the code does not match (no effect on the plan): the videos can also be Vimeo
links, not only YouTube; the file addresses are built from a public storage address
(`storage.s3.public-url`), not served through the application.

### Decisions taken (owner, 2026-12-22)

All five proposed answers were taken: (1) our small viewer element; (2) Tab goes round inside the viewer; (3) YouTube plays in place after a preview click, with an "Open in a new tab" link; (4) no reordering and no cover choice; (5) the gallery grid wrap and the viewer fit to the screen of improvement-096 phase 2 are part of this task.

### Added after the owner's review of every place the media is shown (2026-12-22)

The research covered the viewer and the gallery; a pass over the whole UI found two more places, and the card cover needs its own step. The places: the cover on the list card (`AdvertisementCardView.createThumbnail`), the viewer opened from the card, the gallery in the opened advertisement, the gallery in the create and edit form, the restore of an older version from the history into the form (`handleRestoreFromActivity` calls `loadFromSnapshotId`; missed by the research), and the history feed (shows the media only as text and stays so). The logo of the header and the provider card carry no gallery.
- **Card cover (new step 2b):** the cover loads the full-size file into a 200x150 box (the attachment starter stores no thumbnails and no image sizes), the list can jump while images load, a video cover loads its metadata per card. The step reserves the space (fixed 4:3 ratio), sets `loading="lazy"` and `decoding="async"` on the cover image, stops loading every video cover up front, and gives the count badge a readable name. Real thumbnails made on the server are a separate, larger piece of work and are not part of this task.
- **Restore from the history into the form (new step 2c):** the new tiles and the viewer must work for items loaded from a snapshot exactly as for saved ones.
- Sources for the cover step: [web.dev Key performance issues](https://web.dev/learn/images/performance-issues), [web.dev image gallery](https://web.dev/articles/baseline-in-action-image-gallery), [web.dev Video performance](https://web.dev/learn/performance/video-performance), [Baymard image gallery UI](https://baymard.com/guidelines/2884-thumbnails-in-image-galleries-on-mobile).
- The picture of the result: [`improvement-281-gallery-mockup.html`](improvement-281-gallery-mockup.html) (static, before and after side by side; moves to `completed/tasks/` with the task).

## Structure and status

```text
281 Replace the gallery and lightbox
├─ 1. Research (`/deep-research`: candidates, criteria, plans)   ✅ 2026-12-22 plan ready: our small viewer element, no new library; gaps found afterwards added (card cover, restore from history)
├─ 2. Decision with the owner   ✅ 2026-12-22 the five proposed answers taken; the decision records are written at 3.7
├─ 3. Implementation (steps of the Execution plan below)   ⬜
│   ├─ 3.1 Step 1: the `media-viewer` element and its Java class, prototype on the card path, checked against the four unmeasured risks   ◐ 2026-12-22 written, compiled, unit tests green; browser checks: 3 passed (focus stays inside on the photo and in the YouTube frame, Escape closes only the viewer and returns focus to the cover, element fields), 1 reported (notification over the viewer), 1 not done (autoplay on the real YouTube)
│   ├─ 3.2 Step 2: the gallery (view and edit) on the new viewer and Vaadin's modular upload   ◐ 2026-12-23 parts 2.1 and 2.2 written, compiled, unit tests green (355); not seen in a browser, selectors `[dragover]` and `[disabled]` unconfirmed
│   ├─ 3.3 Step 2b: the card cover (reserved space, lazy images, no video load up front, named badge)   ◐ 2026-12-23 written, compiled, unit tests green (355); not seen in a browser, Playwright after step 5
│   ├─ 3.4 Step 2c: restore of an older version into the form works on the new tiles and viewer   ✅ 2026-12-23 no production change: `loadFromSnapshotId` already goes through the new tile helpers; one test added (`AttachmentGalleryTest`, 17 tests green, 356 in the module); the browser check is in step 5
│   ├─ 3.5 Steps 3 and 4: the call site checked, the old classes, styles and iframe handling removed   ✅ 2026-12-23 step 3: one caller, signature unchanged; step 4: 7 old classes, `card-lightbox.css`, 3 beans and the iframe method removed, `LightboxUtil` became `MediaItemUtil`, `openMediaLightbox` became `openMediaViewer`; unit tests green (356); stale names in rules, decision records and the map are left to step 6
│   ├─ 3.6 Step 5: Playwright flows and the acceptance steps (Tab focus on every media type, the one-button embed step, Escape closes only the viewer)   ◐ 2026-12-23 5.1, 5.2 done; spec 05 third run after the upload-limit fix: 14 passed, 2 failed (the two longest-values tests, step add button returns at nine); open: the file list is not cleared after a batch of six files, see "Where the work stopped"; 5.4 screenshots not started
│   ├─ 3.7 Step 6: decision records, rules and documentation (ADR-008 changed, ADR-009 retired, a new record for the viewer)   ⬜
│   ├─ 3.8 Taken in from the UI template consistency audit: the empty state built by hand in the gallery (done by 3.2)   ⬜
│   ├─ 3.9 Taken in from improvement-280 node 2.12: the focus gap of the YouTube lightbox (closed by 3.1, accepted by 3.6)   ⬜
│   └─ 3.10 Taken in from improvement-096 phase 2: the gallery grid wrap and the viewer fit to the screen (done by 3.2 and 3.1)   ⬜
└─ 4. Closing the task (Operational notes, full suite, move to completed with the mockup page, BACKLOG row, archive, counters)   ⬜
```

## Where the work stopped (2026-12-23, for the next session)

Read this first in a new session. Re-read `.claude/rules.md`, `/app/CLAUDE.md`, `.claude/rules/scripts.md` and `.claude/rules/playwright.md` before acting; every action needs its own plan and a literal question (Approval Rule); plan review before each plan, ONE code review when the whole task is done; never commit without "зроби коміт"; reply to the owner in Ukrainian.

**State of the tree.** Nothing is committed since the last commit of the gallery research. Everything is staged (`git status --short`). No temporary probe file exists (`playwright/e2e/zz-*` must stay absent and never be added). The stand (`marketplace-app` container) runs the code with the upload-limit fix, database reset at 15:22. Build and unit tests with the fix: 359 tests, 0 failures (`AttachmentGalleryTest`: 20).

**What the upload-limit fix is (option A, decided after a plan review).** Tiles are the only record of the gallery; the rows of Vaadin's `UploadFileList` are transient progress. In `AttachmentGallery`: `tempFileSet` removed, `maxFiles = max(0, 10 - totalItemCount())`, `onAllFinished()` clears the list when `!uploadManager.isUploading()`, `onFileRejected(reason)` notifies by reason (new keys `ATTACHMENT_GALLERY_FILE_TOO_LARGE`, `ATTACHMENT_GALLERY_FILE_TYPE`), the silent over-limit discard notifies, the `clearFileList()` of the error branch is gone. The branch `else if (entityId != null)` of `handleUploadRequest` (with `changedInPlace`) looks unreachable and was deliberately left; the owner has not decided about it.

**Result of the third run of spec 05 (`--full --ux`, 15:26-15:32): 14 passed, 2 failed** (the English and the Ukrainian "longest values" tests, line 949: `uploadButton(overlay)` not visible after one tile is removed from ten). The failure screenshots show: the rows of the three PNG files are gone (the clearing works for single-file uploads), but the six rows `vid1.webm` ... `vid6.webm` stay after the batch of six videos (the test uploads them in one `setInputFiles` call, spec line ~937), so the manager still counts nine rows and the add button stays disabled and hidden.

**The open question (not measured yet).** After a batch of several files either (1) `AllFinishedEvent` does not fire, or (2) it fires while `uploadManager.isUploading()` still returns true, so the guard skips the clearing. The fix depends on which. Do not guess; do not tune the test.

**Measured (temporary probe, deleted).** A batch of six files that leaves the gallery at eight tiles is cleared (the server answers `all-finished` with `clearFileList`); a batch that fills the gallery to ten is not (no `clearFileList` in the answer, two rows stay). So the batch size is not the cause, the full gallery is. Bytecode of `UploadManager` 25.3.5: the `all-finished` listener sits on the connector element with the default disabled-update mode, and `setEnabled(false)` disables that same element, so Flow drops the event once `updateUploadLimit()` has disabled the manager. The same holds for `file-reject` and `file-remove`.

**Fix chosen after a plan review (variant F).** Never call `uploadManager.setEnabled`. Never call server `setEnabled` on the drop zone: it wraps the body with the tiles, so every tile button would be disabled and the gallery locked at ten. `updateUploadLimit()`: `uploadButton.setEnabled(!full)`, `dropZone.getElement().setProperty("disabled", full)` (browser only), `setMaxFiles(max(0, 10 - total))` only when `!uploadManager.isUploading()` (shrinking it mid-batch makes `startUpload` throw); `onAllFinished()` when idle calls `clearFileList()` and `updateUploadLimit()`. The button is kept in a field and nulled in `removeEditControlsIfPresent()`. The unit test proves with real components that tile buttons stay enabled at ten. To check in a browser at ten items: a drop is ignored, remove works, the add button returns. The server-side discard of an over-limit upload stays the real guard (`maxFiles` 0 means unlimited). Rejected: listener on the internal connector element (needs package-private internals); clearing the list from another place (drops queued files); no limit on the drop zone (uploads files only to discard them); drop zone around the add tile only (loses drop anywhere).

**Result of variant F (verified).** Build and unit tests: 361, 0 failures. Stand rebuilt, spec 05 `--full --ux`: 16 passed, lint 0 errors and 1 allowed warning. The upload-limit defect is closed. Seen on the screenshots, open: (1) the label of the add tile is cut to "Add photo…"; (2) the screenshots of slides 2 and 3 of the large view show the slide off centre, probably taken mid-scroll, the final position is not verified; (3) a video tile without a poster shows two play icons over each other (the overlay icon existed before this task, the placeholder was not compared). Next-steps item 1 and 2 below (probe and fix) are done.

**Polish plan (done 2026-12-23).** (1) Label: `.attachment-gallery__add vaadin-upload-button { --vaadin-button-label-wrap: normal; text-align: center; }` (the Vaadin property the project already uses, not `::part`). (2) Double play icon in two places: one predicate `MediaItemUtil.hasOwnPoster(contentType)` (images and YouTube; false for uploaded and Vimeo video, which get the placeholder with its own triangle); the tile adds the overlay icon only for a video with its own poster; `MediaViewer.Item` gets `ownPoster`, and the facade of a clip without one draws no image (black background and the play button), the strip keeps the placeholder. Test in `AttachmentGalleryTest`: overlay icon for YouTube only among YouTube, Vimeo and MP4, and `ownPoster` of the viewer items. (3) Spec: `lightboxSlide(page, n)` in `attachment.flow.js` (role `group`, name `n of N` / `n з N`; the file header updated) and `expect(...).toBeInViewport({ ratio: 0.99 })` on the SLIDE before every large-view screenshot (spec `05` and `openLightboxAndNavigate`, first item included); plus a check that the add button's label part is not cut (`scrollWidth <= clientWidth` through `evaluate` on the role locator, no raw locator). If the slide check fails, it is a real defect with its own plan.

**After the polish.** 363 unit tests, 0 failures; spec 05 `--full --ux`: 15 passed, 1 flaky (passed on retry). The label wraps, a video tile has one icon, the slides are centred. Open: the flaky step "gallery focus frame" got outline-width 3px (an unfocused button) while the failure screenshot shows the frame on the third tile, the one the viewer was opened from. Hypothesis, not proven: the `close` event of the dialog arrives after the test has moved focus and `__onClose` calls `opener.focus()` unconditionally (`media-viewer.js:261`), stealing it back. Next: a temporary probe logging focus events with call stacks around closing the viewer, then a plan; no change to the test.

**Focus defect proven (temporary probe, deleted): 1 bad run of 40.** The native dialog already returns focus to the opener synchronously inside `dialog.close()`; the `close` event follows later (about 44 ms in the baseline) and `__onClose` then calls `opener.focus()` again, stealing focus that has moved in between. **Focus fix done 2026-12-23.** The browser's own focus return is kept, the second one is removed. Rejected: keeping the call behind a "focus is lost" guard (does nothing after a native return, cannot help where the native one fails) and changing the test (hides the defect). Haiku edits two files:

- `media-viewer.js`: delete `this.__opener = document.activeElement;` in `open()` and `if (this.__opener && this.__opener.isConnected) this.__opener.focus();` in `__onClose()`; the header line "Outputs" ends: "dispatches a close event once the dialog has closed; the browser itself returns the focus to the element that opened it."
- Spec 05, the close in the video step (`lightboxClose(page).click()` after `expectTabFocusStaysInLightbox`) becomes: inside one `evaluate` on the close button add a one-time `close` listener on `media-viewer`, click, focus the first `.attachment-gallery__open`, resolve on the event; then `await expect(galleryOpenButton(galleryItem(page).nth(0))).toBeFocused();`, keeping the `toBeHidden` check.
- Spec 05, focus returns to the opener: after the close in the arrow-key step `await expect(galleryOpenButton(galleryItem(page).nth(1))).toBeFocused();`; after Escape in the large-media-view test `await expect(cardThumbnail(cardByTitle(page, title).first())).toBeFocused();`; after Escape in the longest-values form step `await expect(galleryOpenButton(galleryItem(overlay).nth(0))).toBeFocused();`.
- Spec 05 titles: the three tests and four steps that gain checks name them.

Order: spec 05 `--full --ux` on the stand still running the old code (the video-step check must fail), then `deploy-and-run.sh --reset-only-db`, spec 05 again, lint (one warning allowed, one already used). Safari does not focus a button on a mouse click, so after a mouse open neither the old nor the new code returns focus there; not tested in Safari. Step 6 also fixes "the card lightbox" in `playwright/DECISIONS.md`.

Measured: on the old stand spec 05 failed only at the new video-step focus check, on both attempts (15 passed); after the rebuild 16 passed, no flaky; lint 0 errors, 1 warning that was there before.

**Next steps, each with its own plan and approval.**
1. Probe (temporary spec `playwright/e2e/zz-upload-batch-check.spec.js`, a Sonnet agent, deleted afterwards, never `git add`ed): on one edit form upload a single file, then a batch of six videos; after each print the number of rows in the file list, `max-files-reached` of the add button and drop zone, and whether `all-finished`/`upload-success` reach the client (a listener through `page.evaluate`). Run with `bash scripts/activity-monitor.sh -- scripts/playwright.sh zz-upload-batch-check --ux` in the background; the app code is not changed by the probe.
2. Plan (with plan review) for the fix by what the probe shows; then build and unit tests (`bash scripts/build-and-test.sh --unit --no-integration --sandbox`), stand rebuild (`bash scripts/deploy-and-run.sh --reset-only-db`), spec 05 `--full --ux` (expected 16 passed), lint (`scripts/playwright.sh --lint`, one warning is allowed and is not ours).
3. Part 5.4: read the screenshots of the viewer states and the edit grid with `/screenshots` (own plan); no-shift check of the card cover on a throttled network.
4. Step 6: decision records through `/record-decision` (change the attachment decision on the embed handling, retire the one on the old lightbox viewer, a new record for the viewer including the limit that Escape pressed inside a cross-origin frame does not reach the page, measured in Chromium only, and that `__stopMedia` is no longer covered by e2e), fix the stale names listed in Step 6, `/sync-docs`, the architecture map generator once at the end.
5. Definition of Done: `build-and-test --unit --integration --sandbox`, `e2e --full --ux`, then ONE code review, then close the task (counters, archive, completed folder).

### Fix plan for the two reviews (2026-12-23, reviewed, awaiting approval)

Deep review and code review of the uncommitted changes: 9 findings, 1 important, 8 small; the stale class names in documents stay in step 6. No new task files. No second code review. The plan review found that the first draft broke the spec (a second embed gives a second play button, `inert` does not hide it from role queries) and that a guard on the observer could leave the wrong slide current (an ignored crossing is never reported again); both are fixed below.

1. `media-viewer.js`, smooth scroll overwrites the current slide (read in code, not yet reproduced). The `IntersectionObserver` is replaced by the scroll position. Rejected: a guard on the observer; choosing the slide only on `scrollend` (counter lags during a swipe, missing in Safari before 26.2).
   - `open()`: add `this.__target = null;` before `__render()`, remove `this.__observeSlides();`. `__onClose()`: remove `this.__observer.disconnect();`. Delete `__observeSlides()`.
   - `__render()`, after the track is created: `this.__track.addEventListener('scroll', () => this.__onScroll(), { passive: true });`, the same for `'scrollend'`, and `for (const type of ['pointerdown', 'wheel', 'touchstart']) this.__track.addEventListener(type, () => { this.__target = null; }, { passive: true });`
   - `__goTo()`, before scrolling: `if (index !== this.__current) this.__target = index;`
   - new method, comment `// The slide in view becomes current; while a chosen slide is on its way, the ones passed are ignored.`:
     `__onScroll() { const index = Math.round(this.__track.scrollLeft / this.__track.clientWidth); if (this.__target !== null && index !== this.__target) return; this.__target = null; this.__select(index); }` (one statement per line in the file)
   - the file header's "Uses" line names scroll events instead of IntersectionObserver.
2. `media-viewer.js`, `withAutoplay` puts the parameter inside a `#` fragment: `const address = new URL(url, document.baseURI); address.search = address.search ? `${address.search}&autoplay=1` : 'autoplay=1'; return address.toString();`
3. `messages_uk.properties`: `advertisement.card.thumbnail.count=Медіафайлів: {0}`; the two spec regexes become `/3 media files|Медіафайлів: 3/` and `/10 media files|Медіафайлів: 10/`.
4. `_flows/attachment.flow.js`: `lightboxPlay = (page, n) => lightboxSlide(page, n).getByRole(...)` (declared after `lightboxSlide`, same name pattern); spec calls become `lightboxPlay(page, 1)`. The comment above `lightboxSlide` says: hidden slides are inert but still found by role, so a control is looked up inside its slide. Header: delete the sentence about a second viewer of a single attachment.
5. Spec 05, test "large media view": `const VIMEO_URL = 'https://player.vimeo.com/video/1#t=30s';`, route `https://player.vimeo.com/video/**` fulfilled with an empty page; in the create step `addGalleryVideo(ov, VIMEO_URL)` after the WebM, `galleryItem(ov).nth(3).waitFor()`, screenshot `lightbox-form-four-media`; strip count 4, the texts "three thumbnails", the strip comment and the file header lines name the fourth item; title adds "jumping and pressing the arrows mark no thumbnail passed on the way, a second clip starts with its time mark kept". New steps right after the viewer opens, ending on the first thumbnail:
   - jump: a `MutationObserver` on the dialog (`subtree`, `attributeFilter: ['aria-current']`) pushes the `aria-label` of each button set to `'true'` into `window.__marked`; click thumbnail 4; slide 4 in viewport (ratio 0.99); `__marked` equals [label 4]; `lightboxPlay(page, 4)` click; iframe `src` equals `https://player.vimeo.com/video/1?autoplay=1#t=30s`.
   - arrows: click thumbnail 1, slide 1 in viewport, empty `__marked`, press `ArrowRight` twice; slide 3 in viewport; `__marked` equals [label 2, label 3].
   - interrupted jump: click thumbnail 1, slide 1 in viewport; `lightboxSlide(page, 1).evaluate` in one task: click thumbnail 4 (remembered before via `lightboxThumb(page, 3).evaluate`), dispatch `pointerdown` (bubbling) on the slide, `slide.parentElement.scrollTo({ left: slide.offsetWidth * 2, behavior: 'instant' })`; slide 3 in viewport and thumbnail 3 `aria-current="true"`; then click thumbnail 1.
6. Spec 05, video step of the first test: before the viewer opens, `await galleryOpenButton(galleryItem(page).nth(0)).evaluate(el => { window.__otherTile = el; });`, and the close evaluate calls `window.__otherTile.focus()` instead of the raw selector.
7. `AttachmentGalleryTest`: delete `deletingTheLastSavedItem_showsTheEmptyState`.
8. This file (main thread): a new tree node 3.11 for the review fixes; node 3.6 shows the current state; `adrs_referenced: ADR-021 (marketplace-app), ADR-008 (attachment-spring-boot-starter), ADR-001 (playwright)`; Coverage lines, Agent calls, signal ratio and angle yield of the two reviews and of the plan reviews.

Executor: Haiku for 1-7. Order: spec and flow edits, spec 05 on the stand with the old code (the jump step must fail), then code edits, `build-and-test --unit`, `deploy-and-run.sh --reset-only-db`, spec 05 `--full --ux`, lint.

### Documentation sync and closing (2026-12-23, reviewed, awaiting approval)

`/sync-docs task improvement-281`: the changed files of the three commits that name the task, three Haiku
audits, a search for removed class names, one plan review (10 findings; each checked against the code).
Dropped after the check: the `LocaleTranslationForm` and `embedSandbox` comments (both already allowed),
the five `UserProfileService` cross-references (accurate), the spec 03 `settings.flow` and flow line 705 lines.

#### A. Comments and headers (Haiku)

- `MarketplaceUiConfiguration` Javadoc: "Registers the UI component factories for audit, attachment and query components, and the query ValidationService."
- `AttachmentGallery`, above `uploadButton.setEnabled(!full);`: `// The manager stays enabled: Flow drops all-finished of a disabled one and the file list is never cleared`
- `AttachmentMediaService` class Javadoc ends after `({@link AttachmentAuditPort}).`; the divider becomes `gallery commit, discard, delete, snapshot and restore`.
- `TextNormalizationUtilTest` Javadoc: "Tests that TextNormalizationUtil strips the whitespace at both ends of a text, keeps the inner whitespace, and keeps an absent optional text absent."
- Spec 03 header `Input`: fixtures add `runId`, `moderatorAccount`; `_helpers` add `accountOverlay`, `breadcrumbBack`, `dismissNotification`.
- Spec 05 header: `_helpers` add `cancelButton`, `overlayCardHeader`, `categoryChips`, `cityChips`, `assertInSitemap`; flows add `./_flows/filter.flow`; "JSON-LD" removed from both places (no test checks it); the create test names the keyboard focus checks (Tab stays in the large view, Escape closes only it, focus returns to the opened picture); the large-view test reads "a wrong video address shows an error, the YouTube clip starts only after its play button, switching to the picture removes the clip, the video leaves the view, Escape returns focus to the card cover, a second (Vimeo) clip, no thumbnail passed on the way is marked, an interrupted jump keeps the thumbnail of the slide in view"; the long-description test reads "activity diff shows all fields with a collapsible value, truncated card, collapsible value in the timeline".
- `advertisement.flow.js`: `Uses` adds `breadcrumbBack`, `cancelButton`, `overlayCardHeader`; `Input` adds `advertisementOverlay` (03), `advertisementOverlay` and `contactPhoneButton` (04), and for 05 `runEditAdvertisementFieldsFlow`, `cardThumbnail`, `galleryItem`, `galleryOpenButton`, `uploadButton`, `addGalleryVideo`, `advertisementOverlay`, `quillEditor`, `adKindBadge`; `saveAndWaitForIdle` adds "then takes a screenshot named with the prefix"; the create flow ends "and a single history entry with no restore button"; the fields flow reads "Adds a category and removes it again, then sets the city and the listing type, each as a saved edit with its own activity-diff assertion, then verifies the view overlay and the card reflect the city and listing type."; the cross-user flow ends "Removes its two temp image files once the steps pass; a failed step leaves them."

#### B. Documents (main thread)

- `.claude/rules/attachment-spring-boot-starter.md`: `CardMediaLightbox` becomes `MediaViewer`.
- `.claude/rules/playwright.md`: the `IFrame.setSrc()` line is deleted (no `IFrame` is left in the application).
- `.claude/rules/marketplace-orchestrator.md`: "`UserProfileService` (the name, at profile save and at sign-up)".
- `marketplace-orchestrator/README.md` "What it provides": "Plain utilities (`org.ost.orchestrator.util`) and the exception types the services throw (`org.ost.orchestrator.exception`)."
- `marketplace-app/README.md`: "Attachment gallery and media viewer UI".
- `playwright/DECISIONS.md:188`: the parenthesis names only the confirm dialog, plus "The media viewer is a native dialog with a box and is checked on the dialog itself."; `Verified` stamp.
- Drift with a `Verified` stamp: attachment ADR-008 ("set by `media-viewer.js` from the string `MediaItemUtil.embedSandbox` returns"), ADR-001 ("the attachment UI components moved"), ADR-015 ("the upload button's client-side `accept`"), platform-commons `DECISIONS.md:121` ("the client-side upload picker (marketplace-app)").
- `marketplace-app/DECISIONS.md:2722`: the obsolete bullet about the lightbox beans is removed, with `Changed` and a `History` line. Lines 735 and 2789 stay: they are past evidence of their records.
- Tasks 017 and 021: the constants are in `AttachmentLimits`. Task 055: the findings about deleted classes, the direct `Notification.show` and the Facebook hint are removed, the empty-state count corrected. Task 129: names the media viewer, the `.card-lightbox__*` lines go. Task 283 node 2: the pictures are now `large-view-*`; closed only after looking at the new picture.

#### C. Records through `/record-decision`, each draft shown first

- attachment ADR-009 retired (the commit message lists it);
- new record in `marketplace-app/DECISIONS.md`: own viewer on a native `<dialog>`, the rejected candidates, Tab kept inside, focus returned by the browser, Escape inside a cross-origin frame does not reach the viewer (measured in Chromium only), video pause on slide change not covered by e2e.

#### D. Last

Architecture map generator and ADR index once. Temp-file leak of `runCrossUserMediaReplaceFlow`: added to
improvement-283 as a new node (needs the owner's yes).

#### E. Closing (each step with its own approval)

This file brought up to date (node statuses, node 3.11, "Where the work stopped", operational notes with
Coverage, Commands used, `adrs_referenced`); the no-shift check of the card cover; `build-and-test --unit
--integration --sandbox` and `e2e --full --ux`; move the task and the mockup to completed, BACKLOG row,
archive line, `Applied` and command counters, links in tasks 096, 055 and 284; commit on request.

Not checked: CSS headers (no header shape for CSS); the bodies of specs 03 and 05 were spot-checked only.

**Operational notes still to add** to "Agent calls": probe-writing agent (Sonnet, 68523 tokens, 4 tool uses, 68 s); plan review of the upload-limit fix options (plan-approval-reviewer, 128318 tokens, 24 tool uses, 289 s); upload-limit fix (Sonnet, 87131 tokens, 6 tool uses, 68 s); the plan review before the probe; focus-probe run (Sonnet); plan review of the focus fix (plan-approval-reviewer, 208747 tokens, 46 tool uses, 190 s); focus fix edits (Haiku, 80990 tokens, 21 tool uses, 69 s).

**Session note.** The session that wrote this ran an older Claude Code binary (the container auto-updated at 15:34, the running process did not follow). A new session gives the current model alias; `claude --resume` in a new process is enough.

## Execution plan

Preconditions: the owner took the proposed answers of the five decisions on 2026-12-22 (variant B "custom element", Tab wraps inside, YouTube plays in place after a facade click, no reordering, improvement-096 phase 2 gallery items taken in). Step R is not part of this task. Steps 2b and 2c were added after the research.

Paths below are relative to `/app`. `APP` = `marketplace-app/src/main/java/org/ost/marketplace`,
`ATT` = `APP/ui/views/components/attachment`, `THEME` = `marketplace-app/src/main/frontend/themes/my-app`.

Project rules every step keeps (from `CLAUDE.md`, `.claude/rules.md`, `.claude/rules/marketplace-app.md`,
`.claude/rules/playwright.md`): Lombok first; `@NonNull` on public parameters; no defensive empty
guards; code comments one line or none, no task or ADR numbers; all text in English; Vaadin only in
`marketplace-app`; `git add` after each file change, never commit.

Baseline measured before any change (for the final line-count check):
`wc -l ATT/*.java APP/ui/views/utils/LightboxUtil.java THEME/attachment-gallery.css THEME/card-lightbox.css`
= 949 + 44 + 201 + 136 = **1,330** lines; 10 classes in `ATT`.

### Step 1. The `media-viewer` element and its Java class (prototype on the card path)

- **Depends on:** the owner's decisions.
- **Files:** new `marketplace-app/src/main/frontend/media-viewer.js`; new `ATT/MediaViewer.java`;
  new `THEME/media-viewer.css` and its `@import` in `THEME/styles.css` (next to `attachment-gallery.css`);
  `ATT/AttachmentGalleryService.java` (`openMediaLightbox`); `APP/ui/views/utils/LightboxUtil.java`;
  `APP/config/MarketplaceUiConfiguration.java` (factory bean for `MediaViewer`);
  `APP/services/i18n/I18nKey.java`, `marketplace-app/src/main/resources/i18n/messages_en.properties`,
  `messages_uk.properties`.
- **Executor:** opus (design judgment in the JS element; the interaction details below are fixed, the
  code structure is open).
- **Input:** the current `CardMediaLightbox`, `CardLightboxViewer`, `CardLightboxStrip`,
  `CardLightboxDialog`, `AttachmentLightbox`, `LightboxUtil`; ADR-021 (`QuillEditor` +
  `quill-editor.js`, the header format of a frontend module); ADR-008 (sandbox flags).
- **Goal:** one client-side viewer for a list of attachments that opens at a given index.
- **Fixed constraints:**
  - Java: `MediaViewer` is a `@Tag("media-viewer") @JsModule("./media-viewer.js")` component, a
    prototype `@SpringComponent` made through a `ComponentFactory<MediaViewer>` bean (same pattern as
    the other attachment factories). Public method `open(@NonNull List<AttachmentItemDto> items, int startIndex)`:
    builds one item record per attachment, sets them with `getElement().setPropertyList("items", ...)`
    (exists in flow-server 25.3.7; serialization of records to be confirmed in this step), sets the
    viewer labels (title, close, previous, next, strip label) as properties, appends itself to the UI
    root element (as `AttachmentGallery.openLightbox` does today) and calls
    `getElement().callJsFunction("open", startIndex)`. It removes itself from the UI when the element
    fires its `close` event. No `executeJs` strings.
  - Item record (nested in `MediaViewer`): `kind` (`image` | `video` | `embed`), `src`, `thumb`,
    `label` (filename), `position` (`i18n.get(ATTACHMENT_LIGHTBOX_POSITION, i + 1, n)`), and for
    `embed` only: `embedSrc` (`LightboxUtil.resolveEmbedUrl`), `sandbox` (`LightboxUtil.embedSandbox(isYoutube)`),
    `externalUrl` (YouTube: `YoutubeUtil.watchUrl(id)`; generic embed: the stored url),
    `playLabel` (`i18n.get(ATTACHMENT_LIGHTBOX_PLAY, filename)`). The sandbox policy stays in
    `LightboxUtil` (ADR-008 centralisation); JS only applies the string.
  - `LightboxUtil`: remove `applyEmbedIframeAttributes` and the `IFrame` import once nothing uses it
    (step 4 removes the last users); keep `resolveEmbedUrl`, `isYoutube`, `resolveThumbnailSrc`, `embedSandbox`.
  - JS element, light DOM (theme CSS styles it), header block like `quill-editor.js`:
    - renders a `<dialog class="media-viewer" aria-label=title>`; `open(index)` calls
      `showModal()`, scrolls the track to `index` without animation, focuses the close button; the
      browser returns focus to the opener on close, and the element dispatches `close`.
    - layout and tab order inside the dialog: top bar (counter "i / n" as visible text,
      `aria-hidden` since each slide carries its name; close button) → track → previous / next buttons →
      caption row (filename; for embeds an `<a target="_blank" rel="noopener">` with the external
      link text) → thumbnail strip (`role="group"` named by the strip label, buttons named by the
      filename, `aria-current="true"` on the current one). Single item: no arrows, no strip, no counter.
      This order guarantees an in-dialog tabbable element before (close) and after (caption link)
      any iframe.
    - track: `<ul>` with `overflow-x: auto; scroll-snap-type: x mandatory`, each slide an `<li>` with
      `role="group" aria-roledescription="slide" aria-label=position` (APG carousel); current index
      from an `IntersectionObserver` (threshold 0.6); slide change: pause every `<video>`, replace every
      live iframe by its facade again, update counter, strip and arrow state.
    - image slide: `<img src alt=label decoding="async">`, `loading="lazy"` except the start slide and
      its two neighbours; `error` event replaces the image with a short text (reuse the existing
      `attachment.gallery.upload.error`? no: add `ATTACHMENT_LIGHTBOX_LOAD_ERROR`, below).
    - uploaded video slide: `<video controls preload="metadata" src data-testid="lightbox-video">`.
    - embed slide: facade `<button class="media-viewer__play" aria-label=playLabel>` with the thumb
      image and a play icon; click replaces it with `<iframe data-testid="lightbox-iframe" sandbox=item.sandbox
      allow="accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture"
      allowfullscreen src=embedSrc + autoplay=1>` (append `?autoplay=1` or `&autoplay=1`), then focuses the iframe.
    - keys on the dialog: ArrowLeft/ArrowRight/Home/End move slides (not while focus is in a text
      control or the video's own controls need them: ignore when `event.target` is a `video`);
      Tab/Shift+Tab wrap between the first and last tabbable elements of the dialog (owner decision 2);
      Escape: `stopPropagation()` so the UI-level Esc shortcut of `BaseOverlay` never fires, let the
      native `cancel` close the dialog. Click on the dialog element itself (the backdrop area) closes it.
    - opening animation: a 150 ms fade and scale from 0.98 through `@starting-style` or a CSS
      transition on `[open]`; none under `prefers-reduced-motion: reduce`.
    - while open, the page behind does not scroll: `html:has(dialog.media-viewer[open]) { overflow: hidden; }`.
  - CSS `THEME/media-viewer.css` in `@layer components`: reuse the visual language of `card-lightbox.css`
    (0.92 black backdrop via `::backdrop` with `backdrop-filter: blur(4px)`, 44 px round
    translucent buttons, white outline on `:focus-visible`, 64 px strip thumbs); media sized with
    `max-width: 100%; max-height: calc(100dvh - <bars>); object-fit: contain`, so it fits every viewport
    (improvement-096 phase 2 "lightbox fit"); arrows hidden under `@media (hover: none)` (swipe there).
  - i18n keys to add (enum entry in `I18nKey` after `ATTACHMENT_GALLERY_REMOVE_TOOLTIP`, then both files
    after `attachment.gallery.remove.tooltip`):
    | key | en | uk |
    |---|---|---|
    | `ATTACHMENT_LIGHTBOX_POSITION("attachment.lightbox.position")` | `{0} of {1}` | `{0} з {1}` |
    | `ATTACHMENT_LIGHTBOX_PLAY("attachment.lightbox.play")` | `Play video: {0}` | `Відтворити відео: {0}` |
    | `ATTACHMENT_LIGHTBOX_OPEN_EXTERNAL("attachment.lightbox.open.external")` | `Open in a new tab` | `Відкрити в новій вкладці` |
    | `ATTACHMENT_LIGHTBOX_LOAD_ERROR("attachment.lightbox.load.error")` | `This file could not be shown.` | `Не вдалося показати цей файл.` |
  - Wire only the card path in this step: `AttachmentGalleryService.openMediaLightbox` uses
    `ComponentFactory<MediaViewer>` instead of `CardMediaLightbox`; the old classes stay until step 4.
- **Open decisions for the executor:** internal structure of the JS (one class, private methods);
  exact CSS values within the constraints.
- **Verification (prototype checks; report each result, stop and report on any failure):**
  1. `bash scripts/build-and-test.sh --unit --sandbox` green (read `.claude/rules/scripts.md` first).
  2. Deploy and run spec 05's card-lightbox test with a temporary local step (not kept): route
     `https://www.youtube.com/embed/**` to a page with one `<button>play</button>`, open the card viewer
     on the YouTube item, click the facade, focus the button inside the frame, run
     `expectTabFocusStaysInLightbox(page)` → passes.
  3. Autoplay: with the real YouTube (if reachable) one facade click starts playback; if it does not,
     drop `autoplay=1` and report (risk in `plan-human.md`).
  4. `setPropertyList` delivers the records with the field names above (inspect `el.items` in the browser).
  5. A notification raised while the viewer is open: is it visible and clickable? Report only.
- **Verification run of the written step 1 (plan after a plan review, 2026-12-22):**
  - Build: `bash scripts/activity-monitor.sh -- bash scripts/build-and-test.sh --unit --no-integration --sandbox` (the default also runs the integration tests; the first real compile of the new Java is here).
  - Deploy: `bash scripts/activity-monitor.sh -- bash scripts/deploy-and-run.sh` without `--dev-tools` (nothing here uses the developer pages; the frontend change needs a redeploy). The database is kept; no `--reset-db-schema`.
  - Temporary spec `playwright/e2e/zz-viewer-check.spec.js`, written by a Sonnet agent, never staged and never committed, deleted at the end; while it exists no `--lint`, no `e2e` run and no `scripts/ci.sh`, because they glob `**/*.spec.js` and `git ls-files`. It builds its advertisement with a YouTube item as the card-lightbox test of spec 05 does (copy that setup, lines 619-658), opens the viewer by the card cover, and uses its own local copies of `expectTabFocusStaysInLightbox` (it is local to spec 05) and of the facade locator (role button named `Play video: <filename>`), the shared locators `lightbox`, `lightboxIframe`, `lightboxClose` from `_flows/attachment.flow.js`, its own `page.route('https://www.youtube.com/embed/**', ...)` with the one-button page registered after `stubYoutubeEmbed`, and no `waitForTimeout`.
  - Checks: (1) the build; (2) Tab focus stays inside on the YouTube slide after the facade click, Esc closes only the viewer, the focus returns to the card, the element is gone after close; (3) autoplay only if the real YouTube is reachable, otherwise reported as not done; (4) `items` property field names; (5) notification over the viewer: no on-demand trigger exists in the app, so a `vaadin-notification` is injected by `page.evaluate` and the report says it tests the browser stacking only.
  - Run: `bash scripts/activity-monitor.sh -- bash scripts/playwright.sh 05-marketplace-advertisement-flow zz-viewer-check --ux` (spec 05 too, to list the old card-lightbox assertions that break by design: the `src` check, `about:blank`, `card-lightbox-video-wrapper`; they are fixed in step 5). The single run replaces the previous HTML report and the scenario page of the last full run.
  - Node 3.1 of the tree is marked `◐` with the count of checks passed out of five; the full suite of the Definition of Done is run at node 4, not here.
- **Sources:** https://developer.mozilla.org/en-US/docs/Web/HTML/Reference/Elements/dialog ,
  https://www.w3.org/WAI/ARIA/apg/patterns/dialog-modal/ , https://www.w3.org/WAI/ARIA/apg/patterns/carousel/ ,
  https://github.com/paulirish/lite-youtube-embed , https://vaadin.com/docs/latest/flow/create-ui/web-components ,
  https://developer.chrome.com/blog/carousels-with-css , https://developer.mozilla.org/en-US/docs/Web/CSS/CSS_scroll_snap

### Step 2. The gallery (view and edit) on the new viewer and Vaadin's modular upload

- **Depends on:** 1.
- **Files:** `ATT/AttachmentGallery.java`, `ATT/AttachmentThumbnail.java`, `ATT/AttachmentGalleryService.java`
  (no API change), `THEME/attachment-gallery.css`, `APP/services/i18n/I18nKey.java`, both message files,
  `marketplace-app/src/test/java/org/ost/marketplace/ui/views/components/attachment/AttachmentGalleryTest.java`
  (its constructor call passes `lightboxFactory`; it takes the `ComponentFactory<MediaViewer>` instead, and a new
  test covers the list the viewer opens over).
- **Two parts, each built and checked on its own:** 2.1 viewer on every tile, grid, remove label, empty
  state, Enter on the link field; 2.2 the upload parts (button tile, drop zone, file list, limit, error path).
  The gallery constructor takes `ComponentFactory<MediaViewer>` in 2.1 (`AttachmentLightbox` and its bean stay
  until step 4).
- **Executor:** sonnet.
- **Input:** the files as they are; `EmptyStateView` (`APP/ui/views/components/EmptyStateView.java`);
  Vaadin 25.3.5 classes `UploadManager(Component, UploadHandler)`, `UploadButton(String, UploadManager)`,
  `UploadDropZone(Component content, UploadManager)`, `UploadFileList` (all in
  `com.vaadin.flow.component.upload`, confirmed with `javap` in vaadin-upload-flow-25.3.5.jar).
- **Exact behavior:**
  - View mode: a thumbnail's open button calls `mediaViewer.open(currentAttachments, index)` (index of
    that attachment); `AttachmentLightbox` and its factory are no longer used by the gallery.
  - Edit and create mode: every tile (saved and temp) also gets the open button (one
    `configure...` path builds the open button for all modes; edit and temp add the remove button on
    top). Preview opens the viewer over the list shown in the form, in order: saved items not pending
    deletion, then temp items (a temp item maps to `AttachmentItemDto(null, tempUrl, filename, contentType)`).
  - Remove button: accessible name and tooltip `i18n.get(ATTACHMENT_GALLERY_REMOVE_TOOLTIP, filename)`;
    change the texts to `Remove: {0}` / `Видалити: {0}`; `AttachmentThumbnail.deleteButton` becomes
    `deleteButton(String filename, Runnable)` and `configureForEdit` / `configureForTemp` pass the filename.
  - Upload: replace `AttachmentUploadButton` (class deleted in step 4) by one `UploadManager`
    configured with the same handler, `setAcceptedMimeTypes(AttachmentAllowedContentTypes.VALUES...)`,
    `setMaxFiles`, `setMaxFileSize(AttachmentLimits.MAX_FILE_SIZE)`; an `UploadButton` with
    `ATTACHMENT_GALLERY_ADD` rendered as the last tile of the grid (a `ListItem` holding the button);
    an `UploadDropZone` whose content is the whole gallery body in edit mode; an `UploadFileList` under
    the grid for progress and per-file errors. `updateUploadLimit()` keeps its formula on the manager;
    the add tile is one permanent last child of `thumbnailsRow`: the empty state is decided by
    `totalItemCount() == 0` (not by the child count), new tiles are inserted before the add tile, and the
    three `thumbnailsRow.removeAll()` calls become one helper that removes only the item tiles;
    the manager's owner is the gallery itself (uploads stop when the owner is detached or disabled);
    `removeEditControlsIfPresent()` tears down the manager, drop zone, file list and add tile and puts the body
    (grid and empty state) back into the gallery, so a repeated configure builds them once; in edit and create
    mode the manager and the add tile are built before the first `refresh()`; the item-tile helper appends at the
    end when no add tile exists (view mode and `loadFromSnapshotId`);
    expected selectors from the component docs: `vaadin-upload-drop-zone[dragover]` and
    `vaadin-upload-button[disabled]` (the button and zone also disable themselves on `max-files-reached`), a
    browser run confirms them and that `setEnabled` at the limit is needed and `setMaxFiles(0)` means no more files;
    at the limit the manager is disabled (`setEnabled(false)`), which hides the add tile via CSS on the
    disabled state and switches off the drop zone. The upload error path keeps the notification and
    calls `manager.clearFileList()`; the `executeJs` that clears the file input goes away if the new
    button no longer needs it (check: choose the same file again after a failure → it uploads).
  - Title: `Gallery` in view mode; in edit mode `ATTACHMENT_GALLERY_COUNT` with the item count and
    `AttachmentLimits.MAX_FILES`, updated in `notifyChanged()`.
  - Empty state (edit and create mode): `new EmptyStateView(VaadinIcon.PICTURE, i18n.get(ATTACHMENT_GALLERY_EMPTY), i18n.get(ATTACHMENT_GALLERY_EMPTY_HINT))`
    instead of the `Span`; view mode keeps hiding the whole gallery when empty.
  - Video link field: `addBtn.addClickShortcut(Key.ENTER)` scoped to the field (or a key listener on
    the field), so Enter adds the link.
  - i18n keys to add (same placement rule as step 1):
    | key | en | uk |
    |---|---|---|
    | `ATTACHMENT_GALLERY_EMPTY_HINT("attachment.gallery.empty.hint")` | `Drop photos or a video here, or add a YouTube or Vimeo link` | `Перетягніть сюди фото чи відео або додайте посилання на YouTube чи Vimeo` |
    | `ATTACHMENT_GALLERY_ADD("attachment.gallery.add")` | `Add photos or video` | `Додати фото або відео` |
    | `ATTACHMENT_GALLERY_COUNT("attachment.gallery.count")` | `Gallery {0} / {1}` | `Галерея {0} / {1}` |
  - CSS `attachment-gallery.css`: thumbnails as `display: grid; grid-template-columns: repeat(auto-fill, minmax(112px, 1fr))`,
    tiles `aspect-ratio: 1` (replaces the fixed 160 px, covers improvement-096 phase 2 "grid wrap");
    add tile with the dashed style of today's upload button; remove button visible on
    `:hover`, `:focus-within` and always under `@media (hover: none)`; drop-zone highlight on the
    drop zone's drag-over state (attribute name to be read from the `vaadin-upload-drop-zone` element);
    delete the `/* lightbox */` section (lines 160-199 today) and the `.attachment-gallery__empty` rule.
- **Verification:** unit tests green (`AdvertisementFormOverlayModeHandlerChangesTest` uses only
  `FormHandle`, unchanged); new tests in `AttachmentGalleryTest`: the list the viewer opens over, the empty
  state after the last item is removed, the title count after add and remove, `updateUploadLimit` on the
  manager. The Playwright flows are broken between this step and step 5 (button names change), so the
  check of step 2 is unit tests only; the e2e run is after step 5.
- **Sources:** https://cdn.vaadin.com/vaadin-web-components/25.1.0/elements/vaadin-upload-drop-zone/ ,
  https://www.w3.org/WAI/ARIA/apg/patterns/carousel/

### Step 2b. The card cover

- **Depends on:** none (independent of step 1; the click still calls `AttachmentGalleryService.openMediaLightbox`).
- **Files:** `APP/ui/views/main/tabs/advertisements/AdvertisementCardView.java` (`createThumbnail`), `THEME/advertisement-card.css`, `APP/services/i18n/I18nKey.java`, both message files.
- **Executor:** sonnet.
- **Input:** `createThumbnail` builds a `NativeButton` wrapper 200x150 with an `Image` or a `<video preload="metadata" muted>`, a play icon for video, and a camera badge when `getMediaCount() > 1`; the CSS classes are `advertisement-thumbnail-wrapper`, `advertisement-thumbnail`, `advertisement-thumbnail-play`, `advertisement-thumbnail-badge`.
- **Exact behavior:**
  - Cover image: `loading="lazy"` and `decoding="async"` attributes; the wrapper keeps its width and gets `aspect-ratio: 4 / 3` instead of the fixed height, so the space is reserved before the file arrives.
  - Video cover: no `<video>` element in the list at all: the wrapper gets the class `advertisement-thumbnail-wrapper--video` (dark background `#1a1a1f`) and keeps the play icon, so no video byte is requested until the viewer opens; the alternative (first frame through `#t=0.1`, `preload="metadata"`) costs one request per video card and is not chosen.
  - Badge: `aria-label` on a plain `<span>` is not allowed (the generic role cannot be named), and the button's own `aria-label` ("Open media") replaces its content as its name. So the visible number gets `aria-hidden="true"` and the badge holds one visually hidden `<span id="advertisement-thumbnail-badge-<adId>">` with the text of the new key `ADVERTISEMENT_CARD_THUMBNAIL_COUNT` (en `{0} media files`, uk `{0} медіафайлів`); the wrapper button gets `aria-describedby` with that id, so the count is its accessible description. The visually hidden rule is a CSS class in `advertisement-card.css`. The badge gets no `role="img"` (`verifyCardInList`, `advertisement.flow.js:244`, and spec 05 line 933 find the cover with `getByRole('img')`); `getByText('10', { exact: true })` (spec 05 line 932) still finds the visible number.
  - Space reservation: `.advertisement-thumbnail-wrapper` loses `height: 150px` and gets `aspect-ratio: 4 / 3; align-self: flex-start` (the card is `display: flex; flex-direction: row`, so without it the wrapper would stretch to the height of the text column and ignore the ratio); the width stays 200 px.
  - Keep: the hover zoom, the focus outline and the click that opens the viewer.
- **Verification:** this step: build and unit tests only. The Playwright run of spec 05, the screenshot of the list with an image card, a video card and a card with several files (`/screenshots`) and the no-shift check with a throttled network run after step 5, which changes the flows; step 5 also gives `verifyCardInList` a branch for a video cover (it has no `img`) or confirms its test data is image-first only.
- **Sources:** https://web.dev/learn/images/performance-issues , https://web.dev/learn/performance/video-performance

### Step 2c. Restore of an older version into the form

- **Depends on:** 2.
- **Files:** `ATT/AttachmentGallery.java` (`loadFromSnapshotId`), `ATT/AttachmentGalleryService.java` (`FormHandle.loadFromSnapshotId`), `APP/ui/views/main/tabs/advertisements/overlay/modes/AdvertisementFormOverlayModeHandler.java` (`handleRestoreFromActivity`, read only unless the contract changes).
- **Executor:** sonnet.
- **Input:** `handleRestoreFromActivity` loads the text fields from the snapshot and calls `activeHandle.loadFromSnapshotId(snapshot.attachmentSnapshotId())`, which fills the gallery with the items of that snapshot.
- **Exact behavior:** read `loadFromSnapshotId` first and keep its contract. After the step 2 rewrite, the tiles built from a snapshot must behave as saved tiles: each opens the viewer over the list shown in the form, the title counter counts them, the remove button marks them as today, the add tile and the limit use the same total. If a snapshot item has no file any more, it is shown as today (report what today does).
- **Unit test (the only change expected):** `loadFromSnapshotId_restoredItems_areShownAsSavedOnes` in `AttachmentGalleryTest`. Set-up, as the existing tests do it: `ReflectionTestUtils.setField(gallery, "editMode", true)`; `AttachmentThumbnail thumbnail = mock(AttachmentThumbnail.class, RETURNS_SELF)` with `when(thumbnailFactory.get()).thenReturn(thumbnail)`; `i18n.get(ATTACHMENT_GALLERY_COUNT, 2, AttachmentLimits.MAX_FILES)` stubbed to `Gallery 2 / 10`; `getUrlsBySnapshotId` and `getByEntityAndUrls` mocked to return two items. Asserts: `viewerItems()` equals the two items in order; the title shows `Gallery 2 / 10`; the first `Runnable` captured from `thumbnail.configureForEdit(...)` opens the viewer over the two items at index 0 (`mediaViewerFactory.get()` returns a `MediaViewer` mock, `verify(viewer).open(items, 0)`). Not covered by unit tests, left to step 5: the remove button marking (existing test `commitTempUploads_itemRemovedAfterLoadingTheSnapshot_restoresExactlyTheRemainingUrls` covers the commit side) and the upload limit after a restore (its formula is covered by the `updateUploadLimit` test). If a production defect shows up the executor stops and reports; the fix gets its own plan. When the test is green node 3.4 is marked in the same operation, the result recorded as "no production change", and the agent call and the unit-test run are added to Operational notes.
- **Verification:** the spec that restores a version from the history into the form (find it with `git grep -n "restore" -- playwright/e2e`) gets a step: after the restore the gallery tiles are visible, a tile opens the viewer and Escape closes only the viewer. Unit tests stay green.

### Step 3. Check the call site of the card click

- **Depends on:** 1.
- **Files:** `APP/ui/views/main/tabs/advertisements/AdvertisementCardView.java` (read only; step 2b edits the cover of the same file).
- **Executor:** haiku.
- **Change:** none expected: the card calls `AttachmentGalleryService.openMediaLightbox(EntityRef)`,
  whose signature does not change. Confirm with
  `git grep -n "openMediaLightbox" -- marketplace-app/src/main/java` that the only caller is line 141 of
  this file and report. Checked 2026-12-23: one caller (`AdvertisementCardView.java:141`), signature unchanged.
- **Verification:** the grep output.

### Step 4. Delete the old viewer classes, factories, stylesheet and dead code

- **Depends on:** 1, 2.
- **Files and exact changes:**
  - Delete files: `ATT/AttachmentLightbox.java`, `ATT/CardMediaLightbox.java`, `ATT/CardLightboxDialog.java`,
    `ATT/CardLightboxStrip.java`, `ATT/CardLightboxViewer.java`, `ATT/LightboxVideo.java`,
    `ATT/AttachmentUploadButton.java`, `THEME/card-lightbox.css` (`git rm`).
  - `THEME/styles.css`: delete the line `@import url("./card-lightbox.css");`.
  - `APP/config/MarketplaceUiConfiguration.java`: delete the three bean methods
    `cardMediaLightboxFactory`, `cardLightboxViewerFactory`, `attachmentLightboxFactory` and the imports
    of `AttachmentLightbox`, `CardMediaLightbox` and `CardLightboxViewer` (and `UiComponentFactory` if no
    other bean in the file uses it: check with grep in the file before deleting the import).
  - `ATT/AttachmentGalleryService.java` and its caller `AdvertisementCardView.java:141`: rename
    `openMediaLightbox` to `openMediaViewer` and fix the class Javadoc ("opens the media lightbox").
  - `APP/ui/views/utils/LightboxUtil.java`: delete the method `applyEmbedIframeAttributes` and the import
    `com.vaadin.flow.component.html.IFrame`; rename the class to `MediaItemUtil` (`git mv`, class name, Javadoc
    "for lightbox media" becomes "for media items") and update its two callers `ATT/AttachmentThumbnail.java:62` and
    `ATT/MediaViewer.java` (lines 62, 64, 67); no test uses it.
  - `AttachmentGalleryService.openMediaViewer`: keep the `if (!attachments.isEmpty())` guard: the cover is built only when
    the advertisement has media, but the attachments can be removed after the list was loaded.
  - i18n: keep every existing key that is still used; run
    `git grep -n "ATTACHMENT_LIGHTBOX_STRIP_LABEL\|ATTACHMENT_LIGHTBOX_PREV_TOOLTIP\|ATTACHMENT_LIGHTBOX_NEXT_TOOLTIP" -- marketplace-app/src/main/java`
    and keep those keys only if `MediaViewer` uses them (it does, as labels).
- **Executor:** haiku.
- **Verification:** `git grep -n "CardMediaLightbox\|CardLightbox\|AttachmentLightbox\|LightboxVideo\|AttachmentUploadButton\|card-lightbox" -- marketplace-app playwright`
  returns nothing except Playwright test ids handled in step 5 (the e2e flows are red after step 4 until step 5: `attachment.flow.js:74` still names `card-lightbox-video-wrapper`) and the documents handled in step 6 (`git grep` over `.claude` and `*/DECISIONS.md` shows only those); `bash scripts/build-and-test.sh --unit --sandbox` green.

### Step 5. Playwright flows and the new acceptance steps

- **Depends on:** 1, 2, 4.
- **Files:** `playwright/e2e/_flows/attachment.flow.js`, `playwright/e2e/_flows/advertisement.flow.js`,
  `playwright/e2e/05-marketplace-advertisement-flow.spec.js`, `playwright/e2e/_helpers.js`.
- **Executor:** sonnet, in three parts, each with its own plan: 5.1 the flow files (`attachment.flow.js`,
  `advertisement.flow.js`), 5.2 the edits of spec 05, 5.3 redeploy, run, screenshots and fixes of what the run shows.
- **Found while planning:** `galleryItem(scope)` (`advertisement.flow.js:966`) is every `listitem` of the list named
  `Gallery|Галерея`, and the add tile is a `listitem` of the same list, so every count (`toHaveCount(3)`, `(10)`, `(0)`)
  and every `.nth(i)` would be off by one in the edit form. 5.1 narrows `galleryItem` to the tiles that are not
  the add tile: `.filter({ hasNot: scope.getByRole('button', { name: ADD_NAME }) })`. A tile in the edit form has two
  buttons (open, named by the file name, and `Remove: <file>`), so spec lines 146, 158-159 and 170 that call
  `.getByRole('button')` on a tile become a helper `galleryOpenButton(item)` whose name excludes the remove button.
  The inner locator of `hasNot` is queried inside each list item, so it must not carry the selector prefix of
  `scope`: build it from the page (`const root = typeof scope.page === 'function' ? scope.page() : scope`,
  `root.getByRole('button', { name: ADD_NAME })`) and keep the add-button name in one constant shared with
  `uploadButton`. 5.1 also drops `lightboxVideoWrapper` from the `require` at `advertisement.flow.js:31` and adds
  `galleryOpenButton` to `module.exports` (line 1024) and the header outputs (line 25). Spec 05 is red between
  5.1 and 5.2 (it imports `lightboxVideoWrapper`, line 67, and uses it at lines 640 and 648). 5.3 adds a check on an
  edit form that the count equals the number of media tiles, which proves the add tile is excluded.
- **Input:** `.claude/rules/playwright.md` (locator order, test and step naming, extend an existing test).
- **Exact behavior changes:**
  - `attachment.flow.js`: keep `lightbox` (dialog named `Media viewer|Перегляд медіа`), `lightboxClose`,
    `lightboxNext`, `lightboxThumbs`, `lightboxThumb`, `lightboxIframe`, `lightboxVideo`; delete
    `lightboxVideoWrapper`; add `lightboxPlay(page)` = `lightbox(page).getByRole('button', { name: /^(Play video|Відтворити відео): / })`
    and `lightboxSlide(page, index)` if a test needs the current slide; update the header (Description,
    Input, Outputs). The "dialog host has no box" sentence goes: a native dialog has a box, so
    `toBeVisible()` on `lightbox(page)` works.
  - `advertisement.flow.js` (lines 290-305): `lightboxVideoWrapper` assertions become
    `expect(lightboxVideo(page)).toBeInViewport()`; update its header's import list.
    `deleteAllGalleryItems` (line 264) and the second remove click (line 936): name regex `/^(remove|видалити): /i`;
    `uploadButton(overlay)` (line 250, also the anchor of the gallery screenshots) and `setUploadFiles` (line 157):
    the new add button name `/^(add photos or video|додати фото або відео)$/i`.
  - Spec 05, test "English user creates an advertisement …":
    - step "Open the YouTube clip …": after opening, `lightboxPlay(page).click()`, then the iframe is
      visible; then the acceptance step of the focus gap (kept now, no longer taken out): route
      `https://www.youtube.com/embed/**` to the one-button page (as in the task file), focus the
      button inside `lightboxIframe(page).contentFrame()`, `expectTabFocusStaysInLightbox(page)`;
      then press Escape → the viewer is hidden and the advertisement overlay is still visible
      (Esc closes only the viewer). Step titles per the naming pattern; update the test title to list
      "Tab focus stays in the large view on the YouTube clip" and "Escape closes only the large view".
    - add a step with a photo: open the image tile → `expectTabFocusStaysInLightbox(page)`, ArrowRight
      moves to the next slide (strip `aria-current` moves).
  - Spec 05, card-lightbox test (lines 619-658):
    - "Open the media from the card": the YouTube slide shows the facade (`lightboxPlay` visible,
      `lightboxIframe` count 0) instead of `toHaveAttribute('src', /youtube\.com\/embed/)`; click it →
      the iframe has `src` matching `/youtube\.com\/embed/`.
    - "Switch from the YouTube clip to the picture": instead of `src` `about:blank`, expect
      `lightboxIframe(page)` to have count 0 (the player is removed).
    - "Switch … video …": `lightboxVideoWrapper` → `lightboxVideo(page)` in viewport; "back to the
      picture": the video is paused (`evaluate(v => v.paused)` is `true`) instead of the empty `src`.
  - Edit-form steps in the "longest values" test or the create test (whichever already has the form
    open): an empty gallery shows `Gallery is empty|Галерея порожня`; a tile in the form opens the
    viewer (preview) and Escape closes only it; the title shows `Gallery 3 / 10` after three items.
  - `_helpers.js` `stubYoutubeEmbed`: unchanged (its page is empty, so it has no button to focus). The focus-gap
    step overrides the route inside the spec with `page.route('https://www.youtube.com/embed/**', ...)` returning
    a page with one button (a later route wins), only in that test.
  - Review of 5.2, accepted: (1) "back to the picture" starts the video first (`lightboxVideo(page).evaluate(v => v.play())`),
    then `expect.poll(() => lightboxVideo(page).evaluate(v => v.paused)).toBe(true)` and
    `expect(lightboxVideo(page)).not.toBeInViewport()`; if the minimal WebM cannot play in 5.3 the paused check is
    dropped, never kept as an empty check. (2) The titles of the "large media view" test and its steps list the
    facade, removal of the clip and the paused video. (3) The photo step goes before the YouTube step (which ends
    with `closeOverlay`). (4) Card cover: the ten-file test of "longest values" gets
    `toHaveAccessibleDescription(/10 media files|10 медіафайлів/)` next to its existing `getByRole('img')` check; the first
    test (3 files) gets `/3 media files|3 медіафайлів/`; the deep-link test (one uploaded video, line 775) checks the video
    cover: the cover button is visible and has no `img` inside (`cardThumbnail(card).getByRole('img')` count 0).
    Risk kept for 5.3: Escape pressed with the focus inside the cross-origin iframe may not reach the dialog; if
    the viewer stays open the fix is in `media-viewer.js`, with its own plan. The lint run within `PW_LINT_MAX_WARNINGS` is named in 5.3.
  - Review of 5.3, accepted: run through `bash scripts/activity-monitor.sh -- scripts/playwright.sh ...` (tree in
    `/tmp/activity-monitor/playwright.sh/tree.txt`), never raw `playwright/run.sh`; spec 05 runs with `--full --ux`
    because the "longest values" tests (ten files, `Gallery 10 / 10`, disabled add button, cover description)
    are in the `PW_FULL` block and are skipped otherwise; the expected count is read from the run list, not
    fixed in advance. The edit-form `toHaveCount(3)` and `(10)` already hold the add tile, so they prove it is not
    counted. `verifyCardInList` needs no video branch: every caller (lines 472, 890, spec 07 line 204) has the clip first,
    so its cover is an image, and the video cover has its own check in the deep-link test. The viewer-state
    screenshots, the edit grid, the list-card screenshots and the throttled no-shift check are separate parts
    (5.4) with their own plans; the Definition of Done runs (unit, integration, `e2e --full --ux`) come at the end of the task.
  - Result of the first run of spec 05 (`--full --ux`, 2026-12-23): 5 failed, 11 passed. Causes: (1) Escape pressed with the
    focus inside the cross-origin YouTube frame does not close the viewer (measured); (2) `v.play()` on `MINIMAL_WEBM`
    throws `NotSupportedError` (no playable source); (3) the deep-link step added `filterAdsByTag` although the filter
    was still applied, the click closed the panel (screenshot: the card with a dark video cover is already listed);
    (4, 5) at ten items the add tile is hidden on purpose (`attachment-gallery.css:139-141`, `display: none` when the
    button is `[disabled]`, confirmed in the screenshot: `GALLERY 10 / 10`, ten tiles, no add tile), so the add button is
    absent from the accessibility tree and `toBeDisabled()` finds nothing.
  - Escape inside the frame, options compared by quality. A: accept the browser limit (a cross-origin frame
    receives its own key presses; no page script, Vaadin focus trap or `closewatcher` sees them); the keyboard user leaves
    the frame with Tab or Shift+Tab (already pinned by the focus-cycle step), and from the viewer controls Escape works;
    the limit goes into the decision record of the viewer; the test presses Escape on the close button. B1: make
    Escape work from inside the frame: impossible without the frame's cooperation. B2: after Play keep the focus on a
    container of the viewer instead of the frame: Escape works only until the user tabs into the player, so the limit
    stays; and the control that was activated (the Play button) is replaced by the frame, so focus moving into the
    replacing content is the expected behaviour (APG focus management), while a non-interactive container announces
    nothing and costs extra code. A is chosen: the only one without code that only moves the problem, and it
    agrees with the W3C advice kept in the research (native dialog behaviour, Tab to the browser UI as the way out).
  - Fixes after the first run (spec 05 only, Haiku): (a) the Escape step presses Escape on the close button
    (`lightboxClose(page).focus()` first); (b) the "longest values" tests expect `uploadButton(overlay)` `toHaveCount(0)` at ten
    items (the add tile is hidden at the limit); (c) the "large media view" test drops `v.play()` and the `paused` poll and
    keeps `not.toBeInViewport()`; (d) the deep-link step loses the extra `filterAdsByTag`; (e) the first test's title loses
    the duplicated tail ", Tab focus stays in the large view". Then spec 05 `--full --ux` and the lint run again.
  - Review of the fixes, accepted: option A confirmed best (WCAG 2.1.2 No Keyboard Trap: Tab and Shift+Tab are standard
    exits, no hint required; APG modal dialog page lists Escape without any word about frames); a visible hint and a
    second close button after the frame add cost and no value (the close button is already first in the focus cycle,
    `__cycleFocus` wraps to it); that no page script or `CloseWatcher` sees keys inside a cross-origin frame is
    measured in Chromium, not sourced, and the decision record of the viewer (step 6) says so and cites the WCAG page.
    Exact edits: (a) in the YouTube step insert `await lightboxClose(page).focus();` AFTER `expectTabFocusStaysInLightbox(page);`
    (line 190) and before the Escape press, so the focus-cycle step still tests the frame; the step is renamed
    "Open the YouTube clip, start it and press Escape on the close button — the keyboard leaves the clip with Tab and Escape closes only the large view";
    (b) ten items: `toHaveCount(0)` for `uploadButton(overlay)`, plus `toBeVisible()` for it at three items (step "Open a tile in the form"),
    plus a new check after the ten-item assertions and before saving: remove the last tile, 9 tiles, the add button visible again,
    text `Gallery 9 / 10`, then `addGalleryVideo(overlay, YT_URL)` back to ten; (c) lines 669-673: drop `v.play()` and the paused poll, the
    step title becomes "Switch from the video back to the picture — the video is out of sight"; (d) the `filterAdsByTag(page, title)` removed is the
    one right after `closeOverlay(page)` in the step that starts "Open the direct link and add a video" (line 812; lines 774 and 833 stay);
    (e) title tail. `__stopMedia` (pause on slide change) has no e2e check now; the decision record names it.
  - Second run of spec 05 (`--full --ux`, 2026-12-23): 14 passed, 2 failed (the two "longest values" tests, EN and UK) on the new check that the
    add button returns after one tile is removed from ten (`toBeVisible()` finds nothing); lint 0 errors, 1 warning (`category.flow.js:106`, limit 1).
    Screenshot of the failure: `GALLERY 9 / 10`, nine tiles, no add tile, and the file list below still shows nine rows including `vid6.webm`,
    the file whose tile was just removed. Code reading: no `FileRemovedEvent` listener and no per-file removal exist (`AttachmentGallery.java`,
    only `clearFileList()` on an upload error); edit mode also goes through temp uploads (`configureForEdit` sets `tempSessionId`, line 163), so `tempFileSet` holds the uploads; the manager
    list keeps one row per upload even after its tile is removed. Hypothesis to measure: the web component disables the add button when its own file count reaches `maxFiles`
    (here 9 rows, `maxFiles` 1), so `setEnabled(true)` does not bring it back. Open contradiction: six videos were accepted in one go with
    three image rows already in the list, which a plain "rows >= maxFiles" rule would have refused. Candidate root fix (after the measurement, own plan):
    clear the file list after each finished upload, because the tiles are the record and the stale rows also mislead.
  - Measured (temporary probe, deleted): at ten items the add button carries `disabled` and `max-files-reached`, the file list has nine rows; after a tile
    is removed the button keeps both attributes and the list still has nine rows (the row of the removed file stays); after one ROW is removed with its ×
    the attributes go and the button is back. Cause: the upload formula `maxFiles = 10 - total + tempFileSet.size()` assumes the number of rows in the
    manager equals `tempFileSet.size()`; a removed tile leaves its row, so rows (9) reach `maxFiles` (9). The tiles and the rows are two records of the same
    uploads that drift apart; the × of a row removes only the row, never the file. Fix options (own plan, with plan review): A rows are only transient
    (clear them on `AllFinishedEvent`, report a `FileRejectedEvent` through a notification, `maxFiles = 10 - total`), B keep the rows and track their count
    through the listeners (`maxFiles = rows + free slots`), C remove the row from the page with a script (rejected: the workaround the old code had).
  - Review of the fix options (the reviewer got the facts and the options without the author's choice): A is chosen. Ranking by quality: A (tiles are the only
    record; `maxFiles = 10 - totalItemCount()`; `tempFileSet` and its seven write sites go; rows are transient), then E (no client limit, server check only: uploads files that are
    then thrown away), then B (a third copy of the count), then C (rejected). Details of A to verify in a browser before they are relied on: `AllFinishedEvent`
    fires after each batch, including rejected and failed files; `clearFileList()` does not abort uploads in flight (guard with `uploadManager.isUploading()`);
    a Vaadin `Notification` is announced by a screen reader (else a `role=status` element beside the add tile). A also needs: a `FileRejectedEvent` listener that reports
    by notification (`FileRejectionReason` has TOO_MANY_FILES, FILE_TOO_LARGE, INCORRECT_FILE_TYPE, UNKNOWN; keys in `I18nKey` and both `.properties` files, never the
    exception's own text); the silent discard of an over-limit upload (`handleUploadRequest`, lines 329-332) reports `ATTACHMENT_GALLERY_MAX_ITEMS`; the `clearFileList()` in the
    error branch (line 353) becomes the notification alone. Adjacent finding: the branch `else if (entityId != null)` of the handler (lines 339-349, with `changedInPlace`)
    looks unreachable because both `configureFor*` methods set `tempSessionId`. The unit test `updateUploadLimit_...` (`AttachmentGalleryTest.java:294-306`) passes unchanged
    but gets a case for temp uploads; spec 05 keeps the "add button returns" step and gets a step for a rejected file.
  - Found while planning 5.2: spec lines 146, 158-159 and 170 click `.getByRole('button')` on a tile of the
    view overlay, where a tile has one button, so they stay; `galleryOpenButton` is used in the edit-form steps.
    `uploadButton` is not exported yet: export it (and list it in the header) for the step "the add button is
    disabled at ten files" in the "longest values" test, where the eleventh video link is already refused with
    "Gallery is full". The restore flow (`advertisement.flow.js:856`, three tiles in the form after restore)
    already checks the step 2c case, so no new restore step.
  - Create form: a file added but not yet saved shows a tile; the tile opens the viewer as a preview and Escape closes only the viewer, with the advertisement overlay still open.
  - Restore from the history (step 2c): the step named there, in the spec that restores a version.
  - Card cover (step 2b): the image cover and the video cover are visible on the list card and the cover button has the count in its accessible description (`toHaveAccessibleDescription(/5 media files|5 медіафайлів/)`, never by CSS class).
- **Verification:** `bash /app/playwright/run.sh 05-marketplace-advertisement-flow --ux` green; the
  lint run within `PW_LINT_MAX_WARNINGS`; screenshots of the viewer (photo, video, facade, player),
  the edit grid and the empty state checked with `/screenshots`.

### Step 6. Decision records, rules and documentation (main thread)

- **Depends on:** 5.
- **Files:** through `/record-decision` only: `attachment-spring-boot-starter/DECISIONS.md` (ADR-008 changed
  in place: the flags now come from `LightboxUtil.embedSandbox` and are applied by the viewer element;
  ADR-009 retired, the server no longer patches iframe addresses), `marketplace-app/DECISIONS.md` (new:
  the media viewer as a custom element on a native modal dialog, scroll snap and a video facade; the
  rejected candidates and why, from `notes.md`; the Tab-wrap choice). Then by hand per their skills:
  `.claude/rules/marketplace-app.md` package line for `ui/views/components/` if it names the lightbox;
  `.claude/rules/playwright.md` line "`IFrame.setSrc()` … use `Page.executeJs()`" (keep only if another
  iframe remains; `git grep -n "IFrame" -- marketplace-app/src/main/java` decides);
  the task file 281 (nodes 3.x, 3.6 empty state, 3.7 focus gap) and improvement-096 phase 2 note.
  Stale names left by step 4, fixed here: `.claude/rules/attachment-spring-boot-starter.md:33`
  (`CardMediaLightbox` becomes `MediaViewer`); `attachment-spring-boot-starter/DECISIONS.md` ADR-008
  (`LightboxUtil` becomes `MediaItemUtil`, `applyEmbedIframeAttributes` gone), ADR-009 (names
  `CardLightboxViewer`), line 14 (`AttachmentUploadButton`); `platform-commons/DECISIONS.md:121`
  (`AttachmentUploadButton`); `marketplace-app/DECISIONS.md:2722` and `:2789` judged by
  `.claude/rules/adr.md` (historical or in-place fix). Grep for the old names over `.claude`,
  `*/DECISIONS.md`, `docs` (not the generated map) must be empty at the end of step 6.
- **Executor:** the main thread (the command owns the format); haiku for the rule-file one-liners once
  the exact text is decided.
- **Verification:** `bash docs/architecture/scripts/generate-architecture-model.sh` once at the end of this step (the map still lists the deleted classes until then); `.claude/nav/adr-index.md` regenerated by the command.

### Step R (only if the owner chooses reordering)

- **Depends on:** 2.
- **Files:** `attachment-spring-boot-starter/src/main/resources/db/*/changes/01-attachment-schema.xml`
  (edited in place: `position INT` with `remarks`), `AttachmentRepository` (ORDER BY position, id; the
  cover query `ROW_NUMBER() OVER (… ORDER BY position, id)`), the attachment port and
  `AttachmentMediaService` (one `reorder(entityType, entityId, List<Long> ids)` method), snapshot
  capture and restore keeping array order, `AttachmentGallery` (pending order applied in
  `commitTempUploads`), tile buttons "Move earlier / Move later / Make cover", integration tests in
  `integration-tests`, Playwright step.
- **Executor:** opus (domain and snapshot design across two modules).
- **Verification:** integration tests for the new order and the restored snapshot order; Playwright step
  reorders two tiles, saves, the card cover changes.

### Step A (only if the owner chooses the Vaadin-only variant instead of steps 1-2)

- **Executor:** sonnet. Keep `CardMediaLightbox` as the one viewer; `AttachmentGallery` opens it at the
  clicked index; delete `AttachmentLightbox`; add the caption row with the "Open in a new tab" link
  after the iframe in `CardLightboxViewer` so a tabbable element always follows the iframe; ArrowLeft and
  ArrowRight as dialog-scoped shortcuts; steps 2 (edit-form part), 4 (reduced list) and 5 (the
  facade parts dropped) apply.

### Verification of the whole

1. `bash scripts/build-and-test.sh --unit --integration --sandbox` green (counts reported).
2. `bash /app/playwright/run.sh e2e --full --ux` green, including the one-button embed focus step in
   both viewer entry points, Tab on photo, uploaded video and YouTube, and Escape closing only the viewer.
3. Line count: `wc -l ATT/*.java APP/ui/views/utils/LightboxUtil.java THEME/attachment-gallery.css THEME/media-viewer.css marketplace-app/src/main/frontend/media-viewer.js`
   ≤ about 1,050 (baseline 1,330 for the same role) and `ls ATT/*.java | wc -l` = 4
   (`AttachmentGallery`, `AttachmentGalleryService`, `AttachmentThumbnail`, `MediaViewer`) — 4 instead of 10 (7 deleted, 1 added).
4. `git grep -n "executeJs" -- ATT` returns nothing.
5. Manual check on a 390 px wide viewport (Playwright mobile project or a resized page): swipe moves
   slides, the grid wraps to three columns, media fits the screen.
6. The list card does not shift while its images load, and a video cover loads nothing before the click (network panel or a Playwright request count).
7. Restore of an older version into the form: the gallery tiles of the snapshot open the viewer.

## Research result (2026-12-22)

The working records of the research run (the `deep-researcher` agent, topic folder since removed): its notes and the sources it read. The plan itself is in Approach and Execution plan.

### Notes

#### Findings

- Two different viewers exist today: CardMediaLightbox (Vaadin Dialog, many items, prev/next and strip, opened from the card thumbnail) and AttachmentLightbox (hand-made Div role=dialog, one item, no navigation, opened from a gallery thumbnail in the view overlay). The measured focus gap is in AttachmentLightbox (spec 05 step 'Open the YouTube clip'); there the iframe is the last child after the close button, so Tab out of the iframe goes to the page behind.
- Edit-mode thumbnails are not clickable: there is no preview in the form. Upload has nodrop (no drag and drop). Empty state is a hand-made Span (AttachmentGallery line 105) instead of EmptyStateView.
- No order column in the attachment table; lists are ORDER BY created_at, id; the card cover is ROW_NUMBER rn=1 by created_at. Reordering or 'set as cover' needs a schema column and a port method in attachment-spring-boot-starter: outside the UI-only frame of the brief, so it is a decision for the owner.
- Project precedent for a JS library as a web component: ADR-021 QuillEditor (@Tag, @NpmPackage quill 2.0.3, @JsModule ./quill-editor.js in src/main/frontend). A small custom element for the viewer follows that same shape.
- ADR-009 (iframe src patched via Page.executeJs) and the id-per-instance code in CardLightboxViewer exist only because the server switches one iframe between items; a client-side viewer that creates the iframe on demand makes ADR-009 obsolete. ADR-008 (sandbox flags) stays: the flags move into the element.
- Vaadin 25.3.5 (the project's version) already ships the modular upload: UploadManager, UploadButton, UploadDropZone, UploadFileList (checked in vaadin-upload-flow-25.3.5.jar with javap). A drop zone over the whole gallery and a built-in progress/error list need no upgrade and no custom code.
- Media kinds in code: image, uploaded video, YouTube (video/youtube) and a generic embed (video/embed, Vimeo hosts only per AttachmentVideoUtil.ALLOWED_EMBED_HOSTS). The brief names YouTube only; the plan covers both embeds.
- Attachment URLs are built from storage.s3.public-url in S3StorageService; the brief says files are not public. No effect on the plan: <img>/<video> use the same URLs as today.
- Esc risk: BaseOverlay registers Esc as a UI-level Vaadin shortcut; a viewer opened from the view overlay must stop Escape from reaching it, or one Esc closes both. How today's AttachmentLightbox avoids a double close was not verified.
- Focus-gap mechanics: Tab out of a cross-origin iframe moves to the next tabbable element in the parent document. If the viewer has an in-dialog control after the iframe (an 'Open on YouTube' link) and the close button before it, focus lands inside; with showModal the rest of the page is inert, so the worst case is the browser UI, never the page behind.

#### Variants and comparison

- A Vaadin-only tidy-up (one viewer on Vaadin Dialog, AttachmentLightbox removed, link after the iframe): about -150 lines, fixes the gap, keeps ADR-009 executeJs patching, server round trip per slide, no swipe without extra JS. Runner-up.
- B Custom element media-viewer (native dialog, scroll-snap swipe, YouTube facade, no dependency; QuillEditor precedent): about -300 lines and -6 classes, all three media kinds, swipe and arrows client-side, ADR-009 retired. Chosen.
- C PhotoSwipe 5.4.4 (MIT, ~23 kB gz): best zoom and gestures, but needs every image's width/height up front (not stored), video and YouTube are hand-made custom slides, last release 2024-05, v6 pending.
- D GLightbox 3.3.1 (MIT, ~18 kB gz): video through Plyr fetched from cdn.plyr.io at run time (third-party request, CSP), YouTube still a cross-origin iframe, last release 2025-01.
- E Splide Add-on 2.0.0 (Apache-2.0 at source, 5 stars): Splide core last published 2022-11, video extension 2022 with @vimeo/player, a11y not stated; a carousel, not a viewer. F Vaadin 25.4 Video: only the uploaded-video player, needs an upgrade, nothing for YouTube or the viewer. G No iframe: removes the gap but sends users away; the facade plus an 'Open on YouTube' link gives the same safety and keeps play-in-place. lightGallery (GPL/commercial) and Fancybox (commercial) excluded.

#### Differences from the project

- Reorder in the edit form is asked by the goal but needs a schema change in the attachment starter (brief says a schema change is unlikely): highlighted, not decided.
- CONFLICT (early): the project's test expectTabFocusStaysInLightbox and APG require Tab to wrap inside the dialog; WHATWG #8339 and the W3C APA group say a native showModal dialog should let Tab reach the browser UI and needs no custom trap. The plan keeps the project's wrap (bracketing the iframe with in-dialog controls makes both hold) and puts the choice to the owner.
- Guideline 1 ('if simple Java code works, use it') vs a client-side viewer: the viewer's slide switching, swipe and keyboard move into ~170 lines of JS. Precedent ADR-021 exists; still a decision for the owner (variant A keeps everything in Java).
- ADR-009 (iframe src patching) becomes obsolete and ADR-008's text names LightboxUtil.applyEmbedIframeAttributes: both change through /record-decision; ADR-021 is followed, not changed.
- Vaadin docs place local modules of add-on jars in src/main/resources/META-INF/frontend; the project (an application) keeps them in src/main/frontend per ADR-021. Kept the project's place.

### Sources

Purpose: every source the planner used, written with add-source.sh.
Level: 0 is a direct source, 1 and 2 are reached by following references when sources conflict.

| link | taken | confirms or contradicts | date | type | level | confidence |
|---|---|---|---|---|---|---|
| https://github.com/dimsemenov/PhotoSwipe | MIT; v5 current, v6 in development | neutral | 2026-12-22 | official-doc | 0 | high |
| https://photoswipe.com/getting-started/ | PhotoSwipe requires predefined width and height of every image; video only through custom content | contradicts | 2026-12-22 | official-doc | 0 | high |
| https://registry.npmjs.org/photoswipe | photoswipe 5.4.4 MIT, last publish 2024-05-24; measured 4.5+16.4 kB gz JS + 2.4 kB CSS | neutral | 2026-12-22 | other | 0 | high |
| https://github.com/biati-digital/glightbox | MIT; YouTube/video through Plyr; keyboard on by default | neutral | 2026-12-22 | official-doc | 0 | medium |
| https://registry.npmjs.org/glightbox | glightbox 3.3.1 MIT, last publish 2025-01-21; measured 15.3 kB gz JS; the bundle loads Plyr 3.6.12 from cdn.plyr.io at run time | contradicts | 2026-12-22 | other | 0 | high |
| https://vaadin.com/directory/component/splide-addon | Splide Add-on 2.0.0 for Vaadin 25; no license, keyboard or a11y on the page | contradicts | 2026-12-22 | official-doc | 0 | high |
| https://github.com/vaadin-component-factory/vcf-splide-flow | Apache-2.0, 43 commits, 5 stars; video mechanism and a11y not stated | contradicts | 2026-12-22 | official-doc | 0 | high |
| https://registry.npmjs.org/@splidejs/splide | Splide 4.1.4 MIT, last publish 2022-11-09 (stale); video extension 0.8.0 from 2022 pulls @vimeo/player | contradicts | 2026-12-22 | other | 0 | high |
| https://registry.npmjs.org/lightgallery | lightgallery 3.0.0 GPL-3.0-only OR commercial: excluded | contradicts | 2026-12-22 | other | 0 | high |
| https://registry.npmjs.org/@fancyapps/ui | Fancybox @fancyapps/ui 6.1.15 'SEE LICENSE IN LICENSE.md' (commercial for production per task file): excluded | contradicts | 2026-12-22 | other | 0 | medium |
| https://registry.npmjs.org/lite-youtube-embed | lite-youtube-embed 0.4.0 Apache-2.0, 2026-11-16; the facade pattern (thumbnail first, iframe on click) | confirms | 2026-12-22 | other | 0 | high |
| https://github.com/paulirish/lite-youtube-embed | Facade renders like the real player, iframe made on click; youtube-nocookie by default; no sandbox mentioned | confirms | 2026-12-22 | official-doc | 0 | medium |
| https://www.w3.org/WAI/ARIA/apg/patterns/dialog-modal/ | Modal dialog: Tab/Shift+Tab wrap inside, Esc closes, focus into the dialog on open and back to the opener on close, aria-modal and a name | confirms | 2026-12-22 | official-doc | 0 | high |
| https://developer.mozilla.org/en-US/docs/Web/HTML/Reference/Elements/dialog | showModal: top layer, rest of the page inert, implicit aria-modal, Esc closes (cancel event), ::backdrop, autofocus for initial focus | confirms | 2026-12-22 | official-doc | 0 | high |
| https://github.com/whatwg/html/issues/8339 | Closed 2023: native modal dialog keeps letting Tab reach the browser UI; no custom trap needed; iframes no longer a problem for the background | contradicts | 2026-12-22 | official-doc | 1 | high |
| https://github.com/w3c/a11y-review/issues/138 | APA WG: keep native dialog behaviour, Tab to browser UI is an escape route | contradicts | 2026-12-22 | official-doc | 2 | high |
| https://raw.githubusercontent.com/vaadin/web-components/main/packages/a11y-base/src/focus-trap-controller.js | Vaadin focus trap listens for keydown on document: same blind spot over a cross-origin iframe | neutral | 2026-12-22 | official-doc | 0 | high |
| https://raw.githubusercontent.com/vaadin/web-components/main/packages/overlay/src/vaadin-overlay-mixin.js | Vaadin overlays use popover=manual and showPopover (top layer) | neutral | 2026-12-22 | official-doc | 0 | high |
| https://vaadin.com/blog/vaadin-25-4-release | 25.4 (2026-12-15) adds Video/Audio with browser players and non-public files; nothing on YouTube, carousel, gallery, lightbox | neutral | 2026-12-22 | official-doc | 0 | high |
| https://www.w3.org/WAI/ARIA/apg/patterns/carousel/ | Carousel: group with aria-roledescription carousel/slide, slide named '3 of 10', prev/next do not move focus | confirms | 2026-12-22 | official-doc | 0 | high |
| https://developer.chrome.com/blog/carousels-with-css | ::scroll-button/::scroll-marker Chrome 135 only; scroll snap itself works without them | neutral | 2026-12-22 | official-doc | 0 | high |
| https://cdn.vaadin.com/vaadin-web-components/25.1.0/elements/vaadin-upload-drop-zone/ | Vaadin 25.1+ modular upload: UploadManager, UploadButton, UploadDropZone, UploadFileList (confirmed in vaadin-upload-flow-25.3.5.jar) | confirms | 2026-12-22 | official-doc | 0 | high |
| https://developer.mozilla.org/en-US/docs/Web/API/Document/startViewTransition | startViewTransition Baseline 2025 (newly available since October 2025) | confirms | 2026-12-22 | official-doc | 0 | high |
| https://developer.mozilla.org/en-US/docs/Web/CSS/CSS_scroll_snap | scroll snap; scrollsnapchange events exist (support not confirmed on page) | neutral | 2026-12-22 | official-doc | 0 | medium |
| https://vaadin.com/docs/latest/flow/create-ui/web-components | @Tag + @NpmPackage + @JsModule integrate a web component; local modules imported by relative path | confirms | 2026-12-22 | official-doc | 0 | high |

## Related

- [`improvement-281-gallery-mockup.html`](improvement-281-gallery-mockup.html) — the picture of the result, before and after.

- [improvement-280](../completed/tasks/improvement-280-outside-review-remarks-tab-switch-deleted-author-og-cache-restore-privilege-check.md) node 2.12: the focus gap of the YouTube lightbox, reproduced there, moved here.
- [improvement-055](improvement-055-ui-vaadin-template-consistency-audit.md): the source of the empty-state and lightbox template items taken in (3.6). Two other gallery items of its July findings no longer hold: the direct notification call is gone and no Facebook text was found in the video input hint.
- [improvement-096](improvement-096-responsive-mobile-adaptation-pass.md): phase 2 covers the gallery grid wrap and the lightbox fit to the viewport; the gallery styles change here, so the two are to be agreed.
- [improvement-129](improvement-129-marketplace-feed-modernization.md): the in-card image carousel is an idea of the feed modernization.
- [improvement-277](../completed/tasks/improvement-277-e2e-test-ids-and-test-code-refactoring.md) and [improvement-279](improvement-279-e2e-test-refactoring-and-selective-runs.md): the Playwright lightbox flows it touches.
- Decision records of the attachment starter on the iframe sandbox attribute and the patching of the iframe address; they change if the iframe goes.
- Sources read: [Vaadin 25.4 release](https://vaadin.com/blog/vaadin-25-4-release), [Splide Add-on](https://vaadin.com/directory/component/splide-addon), [focus-trap demo](https://focus-trap.github.io/focus-trap) (a focusable element before and after an iframe), [WAI-ARIA APG modal dialog](https://www.w3.org/WAI/ARIA/apg/patterns/dialog-modal/), [WCAG No Keyboard Trap](https://www.w3.org/TR/UNDERSTANDING-WCAG20/keyboard-operation-trapping.html), [axe aria-hidden-focus](https://dequeuniversity.com/rules/axe/html/4.10/aria-hidden-focus).
- Pointers from a search, not read at the source: [lightbox libraries compared](https://npm-compare.com/glightbox,lightbox2,lightgallery,magnific-popup,photoswipe,viewerjs), [Vaadin Add-on Directory](https://vaadin.com/directory-help).

## Operational notes
- token_cost_review: 1182884
- token_cost_research: 173601
- token_cost_verification: n/a
- review_signal_ratio: n/a
- context_loading_task_type: n/a
- context_loading_consulted: n/a
- context_loading_matched: n/a
- flows_situation: n/a
- flows_chosen: n/a
- flows_matched: n/a
- haiku_decomposition_used: yes
- haiku_decomposition_dispatch_count: 4
- haiku_decomposition_rework_needed: 0
- adrs_referenced: ADR-021 (marketplace-app), ADR-008 (attachment-spring-boot-starter), ADR-001 (playwright), ADR-109 (marketplace-app)

### Agent calls
- deep research of the gallery and the viewer | subagent_type=deep-researcher | tokens=173601 | tool_uses=61 | duration_s=n/a | mode=background | batch=solo
- before and after mockup page | subagent_type=general (model sonnet) | tokens=66143 | tool_uses=3 | duration_s=94 | mode=background | batch=solo
- plan review of step 2 | subagent_type=plan-approval-reviewer | tokens=144796 | tool_uses=33 | duration_s=123 | mode=background | batch=solo
- gallery part 2.1 | subagent_type=general-purpose (model sonnet) | tokens=74749 | tool_uses=9 | duration_s=80 | mode=background | batch=solo
- fix of the compile errors in the gallery test | subagent_type=general-purpose (model haiku) | tokens=66893 | tool_uses=8 | duration_s=32 | mode=background | batch=solo
- plan review of part 2.2 | subagent_type=plan-approval-reviewer | tokens=146542 | tool_uses=26 | duration_s=146 | mode=background | batch=solo
- gallery part 2.2 | subagent_type=general-purpose (model sonnet) | tokens=86351 | tool_uses=12 | duration_s=118 | mode=background | batch=solo
- fix of two upload tests | subagent_type=general-purpose (model haiku) | tokens=69082 | tool_uses=4 | duration_s=33 | mode=background | batch=solo
- plan review of step 2b | subagent_type=plan-approval-reviewer | tokens=119687 | tool_uses=23 | duration_s=88 | mode=background | batch=solo
- plan review of step 4 | subagent_type=plan-approval-reviewer | tokens=114885 | tool_uses=22 | duration_s=102 | mode=background | batch=solo
- removal of the old lightbox, step 4 | subagent_type=general-purpose (model haiku) | tokens=84786 | tool_uses=28 | duration_s=100 | mode=background | batch=solo
- plan review of step 5.1 | subagent_type=plan-approval-reviewer | tokens=137064 | tool_uses=22 | duration_s=n/a | mode=background | batch=solo
- flow files, step 5.1 | subagent_type=general-purpose (model sonnet) | tokens=81520 | tool_uses=6 | duration_s=46 | mode=background | batch=solo
- plan review of step 5.2 | subagent_type=plan-approval-reviewer | tokens=171471 | tool_uses=40 | duration_s=197 | mode=background | batch=solo
- spec 05 edits, step 5.2 | subagent_type=general-purpose (model sonnet) | tokens=91178 | tool_uses=10 | duration_s=76 | mode=background | batch=solo
- plan review of the fixes after the first run of spec 05 | subagent_type=plan-approval-reviewer | tokens=137580 | tool_uses=29 | duration_s=137 | mode=background | batch=solo
- fixes of spec 05 after the first run | subagent_type=general-purpose (model haiku) | tokens=68202 | tool_uses=16 | duration_s=48 | mode=background | batch=solo
- card cover, step 2b | subagent_type=general-purpose (model sonnet) | tokens=78921 | tool_uses=6 | duration_s=44 | mode=background | batch=solo
- upload-limit probe, ten items | subagent_type=general-purpose (model sonnet) | tokens=68523 | tool_uses=4 | duration_s=68 | mode=background | batch=solo
- plan review of the upload-limit fix options | subagent_type=plan-approval-reviewer | tokens=128318 | tool_uses=24 | duration_s=289 | mode=background | batch=solo
- upload-limit fix | subagent_type=general-purpose (model sonnet) | tokens=87131 | tool_uses=6 | duration_s=68 | mode=background | batch=solo
- upload batch probe | subagent_type=general-purpose (model sonnet) | tokens=128866 | tool_uses=18 | duration_s=903 | mode=background | batch=solo
- plan review of the disable-manager fix | subagent_type=plan-approval-reviewer | tokens=259318 | tool_uses=41 | duration_s=317 | mode=background | batch=solo
- upload-limit fix, variant F | subagent_type=general-purpose (model sonnet) | tokens=85944 | tool_uses=7 | duration_s=80 | mode=background | batch=solo
- UI context in the gallery test | subagent_type=general-purpose (model haiku) | tokens=54988 | tool_uses=3 | duration_s=31 | mode=background | batch=solo
- plan review of the polish plan | subagent_type=plan-approval-reviewer | tokens=182446 | tool_uses=65 | duration_s=226 | mode=background | batch=solo
- polish: label, icons, slide checks | subagent_type=general-purpose (model sonnet) | tokens=124608 | tool_uses=21 | duration_s=201 | mode=background | batch=solo
- viewer focus probe | subagent_type=general-purpose (model sonnet) | tokens=96674 | tool_uses=7 | duration_s=67 | mode=background | batch=solo
- plan review of step 2c | subagent_type=plan-approval-reviewer | tokens=119681 | tool_uses=15 | duration_s=82 | mode=background | batch=solo
- snapshot test, step 2c | subagent_type=general-purpose (model sonnet) | tokens=70588 | tool_uses=6 | duration_s=44 | mode=background | batch=solo

### Commands used
- /deep-research | uses=1 | failed=0 | note=found that a small own viewer on the native dialog beats the libraries; missed the restore of an older version into the form and the card cover, found afterwards by reading the whole UI
