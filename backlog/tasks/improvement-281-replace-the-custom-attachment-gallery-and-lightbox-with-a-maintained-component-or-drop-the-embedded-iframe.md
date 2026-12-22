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
│   ├─ 3.1 Step 1: the `media-viewer` element and its Java class, prototype on the card path, checked against the four unmeasured risks   ⬜
│   ├─ 3.2 Step 2: the gallery (view and edit) on the new viewer and Vaadin's modular upload   ⬜
│   ├─ 3.3 Step 2b: the card cover (reserved space, lazy images, no video load up front, named badge)   ⬜
│   ├─ 3.4 Step 2c: restore of an older version into the form works on the new tiles and viewer   ⬜
│   ├─ 3.5 Steps 3 and 4: the call site checked, the old classes, styles and iframe handling removed   ⬜
│   ├─ 3.6 Step 5: Playwright flows and the acceptance steps (Tab focus on every media type, the one-button embed step, Escape closes only the viewer)   ⬜
│   ├─ 3.7 Step 6: decision records, rules and documentation (ADR-008 changed, ADR-009 retired, a new record for the viewer)   ⬜
│   ├─ 3.8 Taken in from the UI template consistency audit: the empty state built by hand in the gallery (done by 3.2)   ⬜
│   ├─ 3.9 Taken in from improvement-280 node 2.12: the focus gap of the YouTube lightbox (closed by 3.1, accepted by 3.6)   ⬜
│   └─ 3.10 Taken in from improvement-096 phase 2: the gallery grid wrap and the viewer fit to the screen (done by 3.2 and 3.1)   ⬜
└─ 4. Closing the task (Operational notes, full suite, move to completed with the mockup page, BACKLOG row, archive, counters)   ⬜
```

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
    - renders a `<dialog class="media-viewer" aria-label=title>`; `open(index)` stores
      `document.activeElement`, calls `showModal()`, scrolls the track to `index` without animation,
      focuses the close button; on `close` it restores focus to the stored element and dispatches `close`.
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
- **Sources:** https://developer.mozilla.org/en-US/docs/Web/HTML/Reference/Elements/dialog ,
  https://www.w3.org/WAI/ARIA/apg/patterns/dialog-modal/ , https://www.w3.org/WAI/ARIA/apg/patterns/carousel/ ,
  https://github.com/paulirish/lite-youtube-embed , https://vaadin.com/docs/latest/flow/create-ui/web-components ,
  https://developer.chrome.com/blog/carousels-with-css , https://developer.mozilla.org/en-US/docs/Web/CSS/CSS_scroll_snap

### Step 2. The gallery (view and edit) on the new viewer and Vaadin's modular upload

- **Depends on:** 1.
- **Files:** `ATT/AttachmentGallery.java`, `ATT/AttachmentThumbnail.java`, `ATT/AttachmentGalleryService.java`
  (no API change), `THEME/attachment-gallery.css`, `APP/services/i18n/I18nKey.java`, both message files.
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
    change the texts to `Remove: {0}` / `Видалити: {0}`.
  - Upload: replace `AttachmentUploadButton` (class deleted in step 4) by one `UploadManager`
    configured with the same handler, `setAcceptedMimeTypes(AttachmentAllowedContentTypes.VALUES...)`,
    `setMaxFiles`, `setMaxFileSize(AttachmentLimits.MAX_FILE_SIZE)`; an `UploadButton` with
    `ATTACHMENT_GALLERY_ADD` rendered as the last tile of the grid (a `ListItem` holding the button);
    an `UploadDropZone` whose content is the whole gallery body in edit mode; an `UploadFileList` under
    the grid for progress and per-file errors. `updateUploadLimit()` keeps its formula on the manager;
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
  `FormHandle`, unchanged); manual Playwright run of spec 05 after step 5.
- **Sources:** https://cdn.vaadin.com/vaadin-web-components/25.1.0/elements/vaadin-upload-drop-zone/ ,
  https://www.w3.org/WAI/ARIA/apg/patterns/carousel/

### Step 2b. The card cover

- **Depends on:** none (independent of step 1; the click still calls `AttachmentGalleryService.openMediaLightbox`).
- **Files:** `APP/ui/views/main/tabs/advertisements/AdvertisementCardView.java` (`createThumbnail`), `THEME/advertisement-card.css`, `APP/services/i18n/I18nKey.java`, both message files.
- **Executor:** sonnet.
- **Input:** `createThumbnail` builds a `NativeButton` wrapper 200x150 with an `Image` or a `<video preload="metadata" muted>`, a play icon for video, and a camera badge when `getMediaCount() > 1`; the CSS classes are `advertisement-thumbnail-wrapper`, `advertisement-thumbnail`, `advertisement-thumbnail-play`, `advertisement-thumbnail-badge`.
- **Exact behavior:**
  - Cover image: `loading="lazy"` and `decoding="async"` attributes; the wrapper keeps its width and gets `aspect-ratio: 4 / 3` instead of the fixed height, so the space is reserved before the file arrives.
  - Video cover: stop loading the metadata of every video up front (`preload="none"`) and show a neutral dark box with the play icon until the viewer opens; if that looks empty, show the first frame instead (`#t=0.1` on the address with `preload="metadata"`) and report which was chosen and why.
  - Badge: an accessible name with the count, new key `ADVERTISEMENT_CARD_THUMBNAIL_COUNT` (en `{0} media files`, uk `{0} медіафайлів`), set as `aria-label` on the badge; the badge text stays the number.
  - Keep: the hover zoom, the focus outline and the click that opens the viewer.
- **Verification:** `bash /app/playwright/run.sh 05-marketplace-advertisement-flow --ux`; a screenshot of the list with an image card, a video card and a card with several files, checked with `/screenshots`; the list does not shift while the images load (check by throttling the network in one run).
- **Sources:** https://web.dev/learn/images/performance-issues , https://web.dev/learn/performance/video-performance

### Step 2c. Restore of an older version into the form

- **Depends on:** 2.
- **Files:** `ATT/AttachmentGallery.java` (`loadFromSnapshotId`), `ATT/AttachmentGalleryService.java` (`FormHandle.loadFromSnapshotId`), `APP/ui/views/main/tabs/advertisements/overlay/modes/AdvertisementFormOverlayModeHandler.java` (`handleRestoreFromActivity`, read only unless the contract changes).
- **Executor:** sonnet.
- **Input:** `handleRestoreFromActivity` loads the text fields from the snapshot and calls `activeHandle.loadFromSnapshotId(snapshot.attachmentSnapshotId())`, which fills the gallery with the items of that snapshot.
- **Exact behavior:** read `loadFromSnapshotId` first and keep its contract. After the step 2 rewrite, the tiles built from a snapshot must behave as saved tiles: each opens the viewer over the list shown in the form, the title counter counts them, the remove button marks them as today, the add tile and the limit use the same total. If a snapshot item has no file any more, it is shown as today (report what today does).
- **Verification:** the spec that restores a version from the history into the form (find it with `git grep -n "restore" -- playwright/e2e`) gets a step: after the restore the gallery tiles are visible, a tile opens the viewer and Escape closes only the viewer. Unit tests stay green.

### Step 3. Check the call site of the card click

- **Depends on:** 1.
- **Files:** `APP/ui/views/main/tabs/advertisements/AdvertisementCardView.java` (read only; step 2b edits the cover of the same file).
- **Executor:** haiku.
- **Change:** none expected: the card calls `AttachmentGalleryService.openMediaLightbox(EntityRef)`,
  whose signature does not change. Confirm with
  `git grep -n "openMediaLightbox" -- marketplace-app/src/main/java` that the only caller is line 135 of
  this file and report.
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
  - `APP/ui/views/utils/LightboxUtil.java`: delete the method `applyEmbedIframeAttributes` and the import
    `com.vaadin.flow.component.html.IFrame`.
  - i18n: keep every existing key that is still used; run
    `git grep -n "ATTACHMENT_LIGHTBOX_STRIP_LABEL\|ATTACHMENT_LIGHTBOX_PREV_TOOLTIP\|ATTACHMENT_LIGHTBOX_NEXT_TOOLTIP" -- marketplace-app/src/main/java`
    and keep those keys only if `MediaViewer` uses them (it does, as labels).
- **Executor:** haiku.
- **Verification:** `git grep -n "CardMediaLightbox\|CardLightbox\|AttachmentLightbox\|LightboxVideo\|AttachmentUploadButton\|card-lightbox" -- marketplace-app playwright`
  returns nothing except Playwright test ids handled in step 5; `bash scripts/build-and-test.sh --unit --sandbox` green.

### Step 5. Playwright flows and the new acceptance steps

- **Depends on:** 1, 2, 4.
- **Files:** `playwright/e2e/_flows/attachment.flow.js`, `playwright/e2e/_flows/advertisement.flow.js`,
  `playwright/e2e/05-marketplace-advertisement-flow.spec.js`, `playwright/e2e/_helpers.js`.
- **Executor:** sonnet.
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
    `deleteAllGalleryItems`: name regex `/^(remove|видалити): /i`.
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
  - `_helpers.js` `stubYoutubeEmbed`: unchanged.
  - Create form: a file added but not yet saved shows a tile; the tile opens the viewer as a preview and Escape closes only the viewer, with the advertisement overlay still open.
  - Restore from the history (step 2c): the step named there, in the spec that restores a version.
  - Card cover (step 2b): the image cover and the video cover are visible on the list card and the badge has the count in its name (`Badge 5` is read by role and name, never by CSS class).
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
- **Executor:** the main thread (the command owns the format); haiku for the rule-file one-liners once
  the exact text is decided.
- **Verification:** `/check-architecture-map`; `.claude/nav/adr-index.md` regenerated by the command.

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
- token_cost_review: n/a
- token_cost_research: 173601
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

### Agent calls
- deep research of the gallery and the viewer | subagent_type=deep-researcher | tokens=173601 | tool_uses=61 | duration_s=n/a | mode=background | batch=solo
- before and after mockup page | subagent_type=general (model sonnet) | tokens=66143 | tool_uses=3 | duration_s=94 | mode=background | batch=solo

### Commands used
- /deep-research | uses=1 | failed=0 | note=found that a small own viewer on the native dialog beats the libraries; missed the restore of an older version into the form and the card cover, found afterwards by reading the whole UI
