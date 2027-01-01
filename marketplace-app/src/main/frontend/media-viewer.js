/* ── Header ─────────────────────────────────────────────────────────────
 * Description: The media-viewer custom element, a full-screen modal viewer over a list of images, uploaded videos and embedded clips, built on the native dialog with scroll-snap swipe, arrow and thumbnail navigation, a click-to-play facade for embeds and a Tab cycle kept inside the dialog.
 * Usage: None -- a browser module, loaded by the MediaViewer Java component through @JsModule.
 * Uses: the DOM custom-elements, dialog and scroll event APIs.
 * Env: None.
 * Input: the items property (kind, src, thumb, label, position, ownPoster (false: the facade draws no picture), and for embeds embedSrc, sandbox, externalUrl, playLabel) and the viewerLabel, closeLabel, previousLabel, nextLabel, stripLabel, openExternalLabel and loadErrorLabel properties set by the Java side; open(index) called by the Java side.
 * Outputs: renders the dialog into the element (light DOM, styled by the theme); dispatches a close event once the dialog has closed; the browser itself returns the focus to the element that opened it.
 * Returns: N/A
 * ───────────────────────────────────────────────────────────────────────── */

const FOCUSABLE = 'button, a[href], iframe, video[controls], [tabindex]:not([tabindex="-1"])';
const EMBED_ALLOW = 'accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture';
const SVG_NS = 'http://www.w3.org/2000/svg';
const ICON_PATHS = {
  close: 'M6 6l12 12M18 6L6 18',
  previous: 'M15 5l-7 7 7 7',
  next: 'M9 5l7 7-7 7',
};

function element(tag, attributes = {}, children = []) {
  const node = document.createElement(tag);
  Object.entries(attributes).forEach(([name, value]) => node.setAttribute(name, value));
  node.append(...children);
  return node;
}

function icon(name) {
  const svg = document.createElementNS(SVG_NS, 'svg');
  svg.setAttribute('viewBox', '0 0 24 24');
  svg.setAttribute('aria-hidden', 'true');
  const path = document.createElementNS(SVG_NS, 'path');
  path.setAttribute('d', ICON_PATHS[name]);
  svg.append(path);
  return svg;
}

function withAutoplay(url) {
  const address = new URL(url, document.baseURI);
  address.search = address.search ? `${address.search}&autoplay=1` : 'autoplay=1';
  return address.toString();
}

class MediaViewerElement extends HTMLElement {

  open(index) {
    this.__items = this.items || [];
    this.__current = index;
    this.__target = null;
    this.__render();
    this.__dialog.showModal();
    this.__scrollTo(index, 'instant');
    this.__showCurrent();
    this.__closeButton.focus();
  }

  __render() {
    const multiple = this.__items.length > 1;
    this.__counter = element('span', { class: 'media-viewer__counter', 'aria-hidden': 'true' });
    this.__closeButton = this.__iconButton('media-viewer__close', this.closeLabel, 'close');
    this.__closeButton.addEventListener('click', () => this.__dialog.close());
    const bar = element('div', { class: 'media-viewer__bar' }, multiple ? [this.__counter, this.__closeButton] : [this.__closeButton]);

    this.__slides = this.__items.map((item, i) => this.__slide(item, i));
    this.__track = element('ul', { class: 'media-viewer__track', tabindex: '-1' }, this.__slides);
    this.__track.addEventListener('scroll', () => this.__onScroll(), { passive: true });
    this.__track.addEventListener('scrollend', () => this.__onScroll(), { passive: true });
    for (const type of ['pointerdown', 'wheel', 'touchstart']) {
      this.__track.addEventListener(type, () => { this.__target = null; }, { passive: true });
    }

    this.__filename = element('span', { class: 'media-viewer__filename' });
    this.__external = element('a', { class: 'media-viewer__external', target: '_blank', rel: 'noopener', hidden: '' });
    this.__external.textContent = this.openExternalLabel || '';
    const caption = element('div', { class: 'media-viewer__caption' }, [this.__filename, this.__external]);

    const parts = [bar, this.__track];
    this.__thumbs = [];
    if (multiple) {
      const previous = this.__iconButton('media-viewer__nav media-viewer__nav--previous', this.previousLabel, 'previous');
      const next = this.__iconButton('media-viewer__nav media-viewer__nav--next', this.nextLabel, 'next');
      previous.addEventListener('click', () => this.__step(-1));
      next.addEventListener('click', () => this.__step(1));
      this.__thumbs = this.__items.map((item, i) => this.__thumb(item, i));
      const strip = element('div', { class: 'media-viewer__strip', role: 'group', 'aria-label': this.stripLabel || '' }, this.__thumbs);
      parts.push(previous, next, caption, strip);
    } else {
      parts.push(caption);
    }

    this.__dialog = element('dialog', { class: 'media-viewer', 'aria-label': this.viewerLabel || '' }, parts);
    this.__dialog.addEventListener('keydown', (event) => this.__onKeyDown(event));
    this.__dialog.addEventListener('click', (event) => this.__onClick(event));
    this.__dialog.addEventListener('close', () => this.__onClose());
    this.replaceChildren(this.__dialog);
  }

  __iconButton(className, label, iconName) {
    return element('button', { type: 'button', class: className, 'aria-label': label || '' }, [icon(iconName)]);
  }

  __slide(item, i) {
    const slide = element('li', {
      class: 'media-viewer__slide', role: 'group', 'aria-roledescription': 'slide', 'aria-label': item.position,
    });
    slide.dataset.index = String(i);
    if (item.kind === 'embed') {
      this.__showFacade(slide, item);
    } else if (item.kind === 'video') {
      slide.append(element('video', {
        class: 'media-viewer__media', controls: '', preload: 'metadata', src: item.src, 'data-testid': 'lightbox-video',
      }));
    } else {
      const near = Math.abs(i - this.__current) <= 1;
      const image = element('img', {
        class: 'media-viewer__media', src: item.src, alt: item.label, decoding: 'async', loading: near ? 'eager' : 'lazy',
      });
      image.addEventListener('error', () => image.replaceWith(this.__loadError()));
      slide.append(image);
    }
    return slide;
  }

  __loadError() {
    const message = element('p', { class: 'media-viewer__error' });
    message.textContent = this.loadErrorLabel || '';
    return message;
  }

  __showFacade(slide, item) {
    const poster = item.ownPoster ? [element('img', { src: item.thumb, alt: '', decoding: 'async' })] : [];
    const play = element('button', { type: 'button', class: 'media-viewer__play', 'aria-label': item.playLabel }, [
      ...poster,
      element('span', { class: 'media-viewer__play-icon', 'aria-hidden': 'true' }),
    ]);
    play.addEventListener('click', () => this.__startEmbed(slide, item));
    slide.replaceChildren(play);
  }

  // The sandbox attribute is set before src so it applies to the first navigation.
  __startEmbed(slide, item) {
    const frame = document.createElement('iframe');
    frame.className = 'media-viewer__frame';
    frame.setAttribute('data-testid', 'lightbox-iframe');
    frame.setAttribute('sandbox', item.sandbox);
    frame.setAttribute('allow', EMBED_ALLOW);
    frame.setAttribute('allowfullscreen', '');
    frame.setAttribute('title', item.label);
    frame.src = withAutoplay(item.embedSrc);
    slide.replaceChildren(frame);
    frame.focus();
  }

  __thumb(item, i) {
    const thumb = element('button', { type: 'button', class: 'media-viewer__thumb', 'aria-label': item.label }, [
      element('img', { src: item.thumb, alt: '', loading: 'lazy', decoding: 'async' }),
    ]);
    thumb.addEventListener('click', () => this.__goTo(i));
    return thumb;
  }

  // The slide in view becomes current; while a chosen slide is on its way, the ones passed are ignored.
  __onScroll() {
    const index = Math.round(this.__track.scrollLeft / this.__track.clientWidth);
    if (this.__target !== null && index !== this.__target) return;
    this.__target = null;
    this.__select(index);
  }

  __step(delta) {
    const count = this.__items.length;
    this.__goTo((this.__current + delta + count) % count);
  }

  __goTo(index) {
    const reduce = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
    if (index !== this.__current) this.__target = index;
    this.__scrollTo(index, reduce ? 'instant' : 'smooth');
    this.__select(index);
  }

  __scrollTo(index, behavior) {
    this.__track.scrollTo({ left: this.__slides[index].offsetLeft, behavior });
  }

  __select(index) {
    if (index === this.__current) return;
    this.__current = index;
    this.__stopMedia();
    this.__showCurrent();
  }

  __stopMedia() {
    this.__dialog.querySelectorAll('video').forEach((video) => video.pause());
    this.__slides
      .filter((slide) => slide.querySelector('iframe'))
      .forEach((slide) => this.__showFacade(slide, this.__items[Number(slide.dataset.index)]));
  }

  // Updates counter, caption, strip, the inert state of hidden slides and preloads the neighbours.
  __showCurrent() {
    const item = this.__items[this.__current];
    this.__counter.textContent = `${this.__current + 1} / ${this.__items.length}`;
    this.__filename.textContent = item.label;
    this.__external.hidden = item.kind !== 'embed';
    if (item.kind === 'embed') this.__external.href = item.externalUrl;
    else this.__external.removeAttribute('href');
    const focused = document.activeElement;
    this.__slides.forEach((slide, i) => {
      slide.inert = i !== this.__current;
      if (Math.abs(i - this.__current) <= 1) slide.querySelectorAll('img[loading="lazy"]').forEach((img) => { img.loading = 'eager'; });
    });
    if (focused && focused.closest('[inert]')) this.__track.focus({ preventScroll: true });
    this.__thumbs.forEach((thumb, i) => {
      if (i === this.__current) {
        thumb.setAttribute('aria-current', 'true');
        thumb.scrollIntoView({ block: 'nearest', inline: 'nearest' });
      } else {
        thumb.removeAttribute('aria-current');
      }
    });
  }

  __onKeyDown(event) {
    if (event.key === 'Escape') {
      event.stopPropagation();
      return;
    }
    if (event.key === 'Tab') {
      this.__cycleFocus(event);
      return;
    }
    const moves = { ArrowLeft: () => this.__step(-1), ArrowRight: () => this.__step(1),
      Home: () => this.__goTo(0), End: () => this.__goTo(this.__items.length - 1) };
    if (!moves[event.key] || this.__items.length < 2 || this.__ownsKeys(event.target)) return;
    event.preventDefault();
    moves[event.key]();
  }

  __ownsKeys(target) {
    return target.matches('video, input, textarea, select') || target.isContentEditable;
  }

  __cycleFocus(event) {
    const focusable = [...this.__dialog.querySelectorAll(FOCUSABLE)]
      .filter((node) => !node.disabled && !node.closest('[inert]') && node.checkVisibility());
    const first = focusable[0];
    const last = focusable[focusable.length - 1];
    if (event.shiftKey && document.activeElement === first) {
      event.preventDefault();
      last.focus();
    } else if (!event.shiftKey && document.activeElement === last) {
      event.preventDefault();
      first.focus();
    }
  }

  // A click that lands on the dialog, the track or an empty slide area is a click on the backdrop.
  __onClick(event) {
    if (event.target === this.__dialog || event.target === this.__track || this.__slides.includes(event.target)) {
      this.__dialog.close();
    }
  }

  __onClose() {
    this.__stopMedia();
    this.dispatchEvent(new CustomEvent('close'));
  }
}

customElements.define('media-viewer', MediaViewerElement);
