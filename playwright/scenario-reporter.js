/* ── Header ──────────────────────────────────────────────────────────────────
 * Description: Custom Playwright reporter -- writes one scenarios.html page with three levels: a banner
 *   per spec file (test count and passed/failed/flaky/skipped totals, describe blocks as sub-headings),
 *   a collapsible card per test (failed and flaky ones open) and, in a card, numbered rows for its
 *   test.step blocks that no other test.step encloses (also those inside a fixture or hook), with
 *   thumbnails of the images attached in that step or its nested steps.
 *   A test title is split at its first " — " into a headline and a list of the comma-separated checks.
 *   Images outside those steps get "Preparation and other actions" rows at their place in the step tree,
 *   consecutive ones share a row and images no step lists come last; a test without test.step gets one row
 *   with all its images. A test whose picture count differs from its image attachments is warned about. A thumbnail opens an enlarged view of all its test's pictures.
 *   The last attempt of a test wins for steps and pictures; a flaky test is marked flaky, never passed.
 *   Pictures are never copied: the page links to the files the HTML reporter stores as data/<sha1>.<ext>,
 *   so it must be listed after the html reporter, which clears the folder before it writes.
 *   The page has two tabs at its top, "Scenarios" (this page) and "Playwright report" (index.html), and every test card
 *   holds a "Native report" link to index.html#?testId=<test id> that opens that test in the native Playwright HTML report.
 *   The testId link format is not a documented interface of Playwright and is tied to the version pinned in run.sh; re-check it on an upgrade.
 * Usage: listed in the `reporter` array of playwright.config.js; option outputFolder.
 * Uses: Node's fs, path and crypto modules; the Playwright Reporter API.
 * Env: None.
 * Input: the test results Playwright passes in, and the attachment files a result points to by path.
 * Outputs: <outputFolder>/scenarios.html (default /reports/playwright); errors and warnings go to stderr.
 * Returns: N/A -- exports the reporter class.
 * ──────────────────────────────────────────────────────────────────────────── */
const fs = require('fs');
const path = require('path');
const crypto = require('crypto');

const MIME_EXTENSIONS = { 'image/png': 'png', 'image/jpeg': 'jpeg', 'image/gif': 'gif', 'image/webp': 'webp', 'image/svg+xml': 'svg' };
const STATUS_LABELS = { expected: 'passed', unexpected: 'failed', flaky: 'flaky', skipped: 'skipped' };

const escapeHtml = (value) => String(value).replace(/[&<>"']/g, (c) => `&#${c.charCodeAt(0)};`);
const formatDuration = (ms) => (ms < 1000 ? `${Math.round(ms)} ms` : `${(ms / 1000).toFixed(1)} s`);

// Mirrors the file naming of the HTML reporter: content sha1, then the extension of the path, or of the name or content type.
function dataLink(attachment) {
  let content = attachment.body;
  let extension;
  if (attachment.path) {
    content = fs.readFileSync(attachment.path);
    extension = path.extname(attachment.path);
  } else {
    const fromName = path.extname(attachment.name).replace(/^\./, '').replace(/[\x00-\x2C\x2E-\x2F\x3A-\x40\x5B-\x60\x7B-\x7F]+/g, '-');
    extension = `.${fromName || MIME_EXTENSIONS[attachment.contentType] || 'dat'}`;
  }
  return `data/${crypto.createHash('sha1').update(content).digest('hex')}${extension}`;
}

const isImage = (attachment) => attachment.contentType.startsWith('image/') && Boolean(attachment.path || attachment.body);

// A step's own images and those of its nested steps, in step order.
function stepImages(step) {
  return step.attachments.filter(isImage).concat(...step.steps.map(stepImages));
}

function toPictures(attachments) {
  return attachments.flatMap((attachment) => {
    try {
      return [{ src: dataLink(attachment), caption: attachment.name.replace(/-/g, ' ') }];
    } catch (error) {
      console.error(`scenario-reporter: cannot read attachment ${attachment.name}:`, error);
      return [];
    }
  });
}

function toRows(result) {
  const rows = [];
  const reached = new Set();
  let number = 0;
  const take = (images) => images.filter((a) => !reached.has(a) && reached.add(a));
  const prepare = (images) => {
    if (images.length === 0) return;
    const last = rows[rows.length - 1];
    if (last && !last.number) last.images.push(...images);
    else rows.push({ title: 'Preparation and other actions', images });
  };
  const walk = (step) => {
    if (step.category === 'test.step') {
      number += 1;
      rows.push({ number, title: step.title, failed: Boolean(step.error), duration: step.duration, images: take(stepImages(step)) });
      return;
    }
    prepare(take(step.attachments.filter(isImage)));
    step.steps.forEach(walk);
  };
  result.steps.forEach(walk);
  const all = result.attachments.filter(isImage);
  // Images no step lists, such as the automatic failure screenshot, come last.
  prepare(take(all));
  if (number === 0) rows.splice(0, rows.length, { title: 'No steps recorded', images: all });
  return rows.map(({ images, ...row }) => ({ ...row, pictures: toPictures(images) }));
}

// Splits on commas that are outside brackets and quotes; an apostrophe inside a word is not a quote.
function splitChecks(text) {
  const parts = [''];
  let depth = 0;
  let quote = '';
  [...text].forEach((char, index, chars) => {
    const wordBefore = /[\p{L}\p{N}]/u.test(chars[index - 1] || '');
    const wordAfter = /[\p{L}\p{N}]/u.test(chars[index + 1] || '');
    if (quote) {
      if (char === quote && !(char === "'" && wordAfter)) quote = '';
    } else if (char === '"' || char === '`' || (char === "'" && !wordBefore)) {
      quote = char;
    } else if (char === '“') {
      quote = '”';
    } else if ('([{'.includes(char)) {
      depth += 1;
    } else if (')]}'.includes(char)) {
      depth -= 1;
    } else if (char === ',' && depth === 0) {
      parts.push('');
      return;
    }
    parts[parts.length - 1] += char;
  });
  return parts.map((part) => part.trim()).filter(Boolean);
}

function parseTitle(title) {
  const separator = ' — ';
  const at = title.indexOf(separator);
  if (at < 0) return { headline: title, checks: [] };
  return { headline: title.slice(0, at), checks: splitChecks(title.slice(at + separator.length)) };
}

function renderRow(row) {
  const label = row.number ? `Step ${row.number}: ${row.title}` : row.title;
  const number = row.number ? `<div class="number">Step ${row.number}</div>` : '';
  const outcome = row.failed === undefined ? ''
    : `<div class="meta"><span class="${row.failed ? 'unexpected' : 'expected'}">${row.failed ? 'failed' : 'passed'}</span> ${formatDuration(row.duration)}</div>`;
  const pictures = row.pictures.map((p) =>
    `<figure><button type="button" data-step="${escapeHtml(label)}"><img src="${escapeHtml(p.src)}" alt="${escapeHtml(p.caption)}" loading="lazy"></button><figcaption>${escapeHtml(p.caption)}</figcaption></figure>`);
  return `<tr><td>${number}${escapeHtml(row.title)}${outcome}</td><td><div class="pictures">${pictures.join('') || '&mdash;'}</div></td></tr>`;
}

function renderTest({ test, duration, rows }) {
  const outcome = test.outcome();
  const { headline, checks } = parseTitle(test.title);
  const open = outcome === 'unexpected' || outcome === 'flaky' ? ' open' : '';
  const list = checks.length === 0 ? '' : `<ul class="checks">${checks.map((check) => `<li>${escapeHtml(check)}</li>`).join('')}</ul>\n`;
  const native = `<p class="native"><a href="index.html#?testId=${encodeURIComponent(test.id)}">Native report</a></p>\n`;
  return `<details class="test"${open}><summary><span class="badge ${outcome}">${STATUS_LABELS[outcome]}</span> <span class="headline">${escapeHtml(headline)}</span> <span class="meta">${formatDuration(duration)}</span></summary>
${native}${list}<table><tbody>${rows.map(renderRow).join('\n')}</tbody></table></details>`;
}

function renderGroup([file, records]) {
  const totals = Object.entries(STATUS_LABELS).map(([outcome, label]) => {
    const count = records.filter((record) => record.test.outcome() === outcome).length;
    return `<span class="${count ? outcome : 'skipped'}">${count} ${label}</span>`;
  });
  let current = '';
  const cards = records.map((record) => {
    // titlePath is root, project, file, describe blocks, test title.
    const describes = record.test.titlePath().slice(3, -1).join(' › ');
    const heading = describes && describes !== current ? `<h3>${escapeHtml(describes)}</h3>\n` : '';
    current = describes;
    return heading + renderTest(record);
  });
  return `<section><h2><span class="kind">Test group</span> ${escapeHtml(file)} <span class="totals">${records.length} ${records.length === 1 ? 'test' : 'tests'}: ${totals.join(' · ')}</span></h2>
${cards.join('\n')}</section>`;
}

function renderPage(records) {
  const sorted = [...records].sort((a, b) => a.test.location.file.localeCompare(b.test.location.file)
    || a.test.location.line - b.test.location.line || a.test.location.column - b.test.location.column);
  const files = new Map();
  for (const record of sorted) {
    const file = path.basename(record.test.location.file);
    if (!files.has(file)) files.set(file, []);
    files.get(file).push(record);
  }
  return `<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>Test scenarios</title>
<style>
:root { color-scheme: light dark; --line: #d0d7de; --muted: #57606a; --banner: #eaeef2; --accent: #0969da; --passed: #1a7f37; --failed: #cf222e; --flaky: #9a6700; }
@media (prefers-color-scheme: dark) { :root { --line: #30363d; --muted: #8b949e; --banner: #21262d; --accent: #58a6ff; --passed: #3fb950; --failed: #f85149; --flaky: #d29922; } }
body { font-family: system-ui, sans-serif; margin: 1.5rem; line-height: 1.45; }
section { margin-top: 2.5rem; }
.tabs { display: flex; gap: .25rem; border-bottom: 1px solid var(--line); margin-bottom: 1rem; }
.tabs a { padding: .4rem 1rem; border: 1px solid transparent; border-bottom: 0; border-radius: .4rem .4rem 0 0; color: var(--muted); text-decoration: none; }
.tabs a[aria-current="page"] { border-color: var(--line); background: var(--banner); color: inherit; font-weight: 600; }
.native { margin: .5rem 0 0; font-size: .85rem; }
h2 { background: var(--banner); border-left: .4rem solid var(--accent); padding: .75rem 1rem; font-size: 1.25rem; }
.kind { display: block; color: var(--muted); font-size: .75rem; text-transform: uppercase; letter-spacing: .08em; }
.totals { display: block; font-size: .9rem; font-weight: normal; }
h3 { font-size: 1rem; border-bottom: 1px solid var(--line); padding-bottom: .25rem; }
.test { border: 1px solid var(--line); border-radius: .5rem; margin: .75rem 0 .75rem 1rem; padding: .6rem .9rem; }
summary { cursor: pointer; }
.headline { font-weight: 600; }
.checks { margin: .5rem 0 .75rem; }
table { width: 100%; border-collapse: collapse; table-layout: fixed; margin-top: .5rem; }
td { border: 1px solid var(--line); padding: .5rem; vertical-align: top; }
td:first-child { width: 30%; overflow-wrap: anywhere; }
.number { font-weight: 600; color: var(--accent); }
.meta { color: var(--muted); font-size: .85rem; font-weight: normal; }
.expected { color: var(--passed); }
.unexpected { color: var(--failed); }
.flaky { color: var(--flaky); }
.skipped { color: var(--muted); }
.badge { border: 1px solid currentColor; border-radius: .25rem; padding: 0 .35rem; font-size: .8rem; text-transform: uppercase; }
.pictures { display: flex; flex-wrap: wrap; gap: .75rem; }
figure { margin: 0; width: 220px; }
figure button { padding: 0; border: 1px solid var(--line); background: none; cursor: zoom-in; }
figure img { display: block; width: 218px; height: auto; }
figcaption { color: var(--muted); font-size: .8rem; overflow-wrap: anywhere; }
dialog { box-sizing: border-box; width: 100%; height: 100%; max-width: 100%; max-height: 100%; margin: 0; padding: 1rem; border: 0; background: rgba(0, 0, 0, .9); color: #fff; }
dialog[open] { display: flex; flex-direction: column; align-items: center; gap: .5rem; }
dialog p { margin: 0; text-align: center; }
.stage { flex: 1; min-height: 0; align-self: stretch; display: flex; align-items: center; justify-content: center; }
.stage img { max-width: 100%; max-height: 100%; }
nav { display: flex; align-items: center; gap: 1rem; }
nav button { font: inherit; padding: .35rem 1rem; cursor: pointer; }
nav button:disabled { cursor: default; }
</style>
</head>
<body>
<div class="tabs"><a href="scenarios.html" aria-current="page">Scenarios</a><a href="index.html">Playwright report</a></div>
<h1>Test scenarios</h1>
${[...files].map(renderGroup).join('\n')}
<dialog aria-labelledby="view-test">
<p id="view-test" class="headline"></p>
<p id="view-step"></p>
<div class="stage"><img alt=""></div>
<p id="view-caption"></p>
<nav><button type="button" id="previous">&larr; Previous</button><span id="view-position"></span><button type="button" id="next">Next &rarr;</button></nav>
</dialog>
<script>
const view = document.querySelector('dialog');
const large = view.querySelector('img');
const previous = document.getElementById('previous');
const next = document.getElementById('next');
const setText = (id, text) => { document.getElementById(id).textContent = text; };
let buttons = [];
let current = 0;
function show(index) {
  if (index < 0 || index >= buttons.length) return;
  current = index;
  const thumbnail = buttons[current].querySelector('img');
  large.src = thumbnail.src;
  large.alt = thumbnail.alt;
  setText('view-step', buttons[current].dataset.step);
  setText('view-caption', thumbnail.alt);
  setText('view-position', (current + 1) + ' of ' + buttons.length);
  previous.disabled = current === 0;
  next.disabled = current === buttons.length - 1;
}
document.addEventListener('click', (event) => {
  const button = event.target.closest('figure button');
  if (!button) return;
  const card = button.closest('details');
  buttons = [...card.querySelectorAll('figure button')];
  setText('view-test', card.querySelector('.headline').textContent);
  view.showModal();
  show(buttons.indexOf(button));
});
previous.addEventListener('click', () => show(current - 1));
next.addEventListener('click', () => show(current + 1));
view.addEventListener('click', (event) => {
  if (event.target === view || event.target.classList.contains('stage')) view.close();
});
document.addEventListener('keydown', (event) => {
  if (!view.open) return;
  if (event.key === 'ArrowLeft') show(current - 1);
  else if (event.key === 'ArrowRight') show(current + 1);
  else if (event.key === 'Escape') view.close();
  else return;
  event.preventDefault();
});
</script>
</body>
</html>
`;
}

class ScenarioReporter {
  constructor(options = {}) {
    this.outputFolder = options.outputFolder || '/reports/playwright';
    this.records = new Map();
  }

  printsToStdio() {
    return false;
  }

  // Playwright swallows reporter errors, so both hooks log their own.
  onTestEnd(test, result) {
    try {
      const rows = toRows(result);
      const placed = rows.reduce((sum, row) => sum + row.pictures.length, 0);
      const attached = result.attachments.filter(isImage).length;
      if (placed !== attached) console.warn(`scenario-reporter: ${test.title}: ${placed} pictures placed, ${attached} image attachments`);
      this.records.set(test.id, { test, duration: result.duration, rows });
    } catch (error) {
      console.error('scenario-reporter: onTestEnd failed:', error);
    }
  }

  onEnd() {
    try {
      fs.mkdirSync(this.outputFolder, { recursive: true });
      fs.writeFileSync(path.join(this.outputFolder, 'scenarios.html'), renderPage(this.records.values()));
    } catch (error) {
      console.error('scenario-reporter: onEnd failed:', error);
    }
  }
}

module.exports = ScenarioReporter;
