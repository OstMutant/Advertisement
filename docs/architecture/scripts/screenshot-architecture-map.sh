#!/usr/bin/env bash
# ── Header ──────────────────────────────────────────────────────────
# Description: Screenshots each screen of architecture-map.html in a headless Playwright browser (reusable
#   container arch-map-shot), and runs the structural checks a picture cannot show, such as ERD and module
#   arrow targets, flowchart edge counts and JavaScript errors. Standalone tool, not part of the e2e suite.
# Usage: None -- always run with no arguments.
# Uses: bash, docker (Playwright version read from playwright/run.sh), node and
#   playwright inside that container, scripts/utils/docker-pull-retry.sh's docker_pull_missing_retry,
#   scripts/utils/project-label.sh.
# Env: None.
# Input: docs/architecture/architecture-map.html (must already exist and be current) and the
#   docs/architecture/vendor/ folder it loads its libraries from.
# Outputs: docs/architecture/scripts/architecture-map-screenshots/{01-system,02-diagrams-list,
#   03-diagram-module-deps,04-module-detail,04b-back-to-diagram-via-breadcrumb,05-diagram-spi,
#   06-diagram-spi-zoomed,07-pipelines,07b-scripts,07c-api-collections,07d-flow-runner-page,07e-build-architecture-page,07f-architecture-page,08-backlog,09-diagram-erd,09b-erd-graph,10-readme-flow-system,
#   11-readme-flow-tooling,11b-flow-block}.png (gitignored, ephemeral verification artifacts; every
#   run first deletes the existing PNGs in that folder); the Playwright driver
#   /tmp/arch-map-shot.js on the host; the arch-map-shot container carries the project label (one without it
#   is recreated) and is stopped, not removed, on every exit.
# Returns: 0 when every screen was captured and every check held; 1 when the map file is missing, a
#   check failed or the page raised a JavaScript error.
# ─────────────────────────────────────────────────────────────────
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../../.." && pwd)"
source "$REPO_ROOT/scripts/utils/docker-pull-retry.sh"
source "$REPO_ROOT/scripts/utils/project-label.sh"
HTML="$REPO_ROOT/docs/architecture/architecture-map.html"
OUT_DIR="$REPO_ROOT/docs/architecture/scripts/architecture-map-screenshots"
CONTAINER="arch-map-shot"
PLAYWRIGHT_VERSION="$(sed -n 's/^PLAYWRIGHT_VERSION="\(.*\)"/\1/p' "$REPO_ROOT/playwright/run.sh")"
[ -n "$PLAYWRIGHT_VERSION" ] || { echo "ERROR: Playwright version not found in playwright/run.sh" >&2; exit 1; }
PLAYWRIGHT_IMAGE="mcr.microsoft.com/playwright:v${PLAYWRIGHT_VERSION}-jammy"

[ -f "$HTML" ] || { echo "ERROR: $HTML does not exist -- run generate-architecture-model.sh first."; exit 1; }
mkdir -p "$OUT_DIR"

# ── Reuse a warm container across runs (same pattern as playwright/run.sh's pw-runner) ─────────
# A kept container without the project label would survive every cleanup by label.
if docker inspect "$CONTAINER" &>/dev/null \
  && [ -z "$(docker ps -aq --filter "name=^${CONTAINER}$" --filter "label=$PROJECT_LABEL")" ]; then
  docker rm -f "$CONTAINER" >/dev/null
fi
if ! docker inspect "$CONTAINER" &>/dev/null; then
  echo "Starting $CONTAINER ($PLAYWRIGHT_IMAGE)..."
  docker_pull_missing_retry "$PLAYWRIGHT_IMAGE"
  docker run -d --name "$CONTAINER" --label "$PROJECT_LABEL" "$PLAYWRIGHT_IMAGE" sleep infinity >/dev/null
fi
STATUS=$(docker inspect -f '{{.State.Status}}' "$CONTAINER" 2>/dev/null)
if [ "$STATUS" != "running" ]; then
  docker start "$CONTAINER" >/dev/null
fi
trap 'docker stop "$CONTAINER" >/dev/null' EXIT

# Install the playwright npm package once per container lifetime, not on every run.
if ! docker exec "$CONTAINER" test -d /tmp/shot/node_modules/playwright; then
  echo "Installing playwright@$PLAYWRIGHT_VERSION in $CONTAINER (first run only)..."
  docker exec "$CONTAINER" sh -c "mkdir -p /tmp/shot && cd /tmp/shot && npm init -y >/dev/null 2>&1 && npm install playwright@$PLAYWRIGHT_VERSION --no-save >/dev/null 2>&1"
fi

docker cp "$HTML" "$CONTAINER:/tmp/shot/architecture-map.html"
docker exec "$CONTAINER" rm -rf /tmp/shot/vendor
docker cp "$REPO_ROOT/docs/architecture/vendor" "$CONTAINER:/tmp/shot/vendor"

cat > /tmp/arch-map-shot.js <<'JS_EOF'
const { chromium } = require('playwright');

async function shot(page, name) {
  await page.screenshot({ path: `/tmp/shot/${name}.png`, fullPage: true });
}
async function goSystem(page) {
  await page.locator('#breadcrumb a', { hasText: 'System' }).first().click();
  await page.waitForTimeout(300);
}

(async () => {
  const browser = await chromium.launch();
  const page = await browser.newPage({ viewport: { width: 1400, height: 1000 } });
  const jsErrors = [];
  page.on('pageerror', e => jsErrors.push(String(e)));
  await page.goto('file:///tmp/shot/architecture-map.html');
  await page.waitForTimeout(500);
  await shot(page, '01-system'); // must show only 3 cards -- no map, no domain-grouped module list

  await page.locator('.special-card:has-text("Diagrams")').click();
  await page.waitForTimeout(300);
  await shot(page, '02-diagrams-list'); // Module Dependencies group should carry the "draggable" badge

  // Module Dependencies: the domain-colored, click-navigable graph drawn by renderModuleDependencyGraph().
  await page.locator('.domain-group .card .card-title', { hasText: /^Dependency Graph$/ }).click();
  await page.waitForTimeout(1500); // cytoscape layout settle
  await shot(page, '03-diagram-module-deps');

  // The module detail page is opened through navigate(), not a canvas click, because dagre node positions are not stable.
  const depArrows = await page.evaluate(() => ({ edges: diagramCy.edges().length, withoutRow: diagramCy.edges().filter(e => !document.getElementById('dep-row-' + e.data('target'))).length }));
  console.log('Module Dependencies arrows/without table row:', JSON.stringify(depArrows));
  if (depArrows.withoutRow) jsErrors.push(depArrows.withoutRow + ' Module Dependencies arrows point at no table row');
  await page.evaluate(() => navigate({ screen: 'module', id: 'platform-commons' }));
  await page.waitForTimeout(300);
  await shot(page, '04-module-detail');

  // The breadcrumb's "Module Dependencies" crumb must lead back to the graph, not only to System.
  await page.locator('#breadcrumb a', { hasText: 'Module Dependencies' }).click();
  await page.waitForTimeout(800);
  await shot(page, '04b-back-to-diagram-via-breadcrumb');

  await goSystem(page);
  await page.locator('.special-card:has-text("Diagrams")').click();
  await page.waitForTimeout(300);
  // SPI map has one card per subsystem; Advertisement is one of the densest, so it is the zoom check target.
  await page.locator('.domain-group .card', { hasText: 'Advertisement Subsystem' }).click();
  await page.waitForTimeout(1200); // cytoscape layout settle
  await shot(page, '05-diagram-spi');
  await page.locator('.zoom-controls button', { hasText: '+' }).click();
  await page.locator('.zoom-controls button', { hasText: '+' }).click();
  await page.waitForTimeout(200);
  await shot(page, '06-diagram-spi-zoomed');

  await goSystem(page);
  await page.locator('.special-card:has-text("Tooling")').click();
  await page.waitForTimeout(300);
  await shot(page, '07-pipelines');

  await goSystem(page);
  await page.locator('.special-card:has-text("Backlog")').click();
  await page.waitForTimeout(300);
  await shot(page, '08-backlog');

  // Database ERD -- Cytoscape tables-and-relationships graph; every table must be a node.
  await goSystem(page);
  await page.locator('.special-card:has-text("Diagrams")').click();
  await page.waitForTimeout(300);
  await page.locator('.domain-group .card .card-title', { hasText: /^Entity Relationship Diagram$/ }).click();
  await page.waitForTimeout(1500);
  await shot(page, '09-diagram-erd');
  await page.locator('#diagram-cy-wrap').screenshot({ path: '/tmp/shot/09b-erd-graph.png' });
  const erd = await page.evaluate(() => ({
    nodes: diagramCy.nodes(':childless').length, frames: diagramCy.nodes(':parent').length,
    orphans: diagramCy.nodes(':childless').filter(n => n.parent().empty()).length,
    edges: diagramCy.edges().length, tables: MODEL.dbErd.tables.length,
    edgesWithoutRow: diagramCy.edges().filter(e => !document.getElementById(e.data('rowId'))).length
  }));
  console.log('ERD tables/nodes/module frames/orphans/edges:', JSON.stringify(erd));
  if (erd.edgesWithoutRow) jsErrors.push(erd.edgesWithoutRow + ' ERD arrows point at no schema row');
  if (erd.nodes !== erd.tables || erd.orphans) jsErrors.push('ERD graph has ' + erd.nodes + ' table nodes (' + erd.orphans + ' outside a module frame) for ' + erd.tables + ' tables');

  // Links column of the table schemas: every link leads to an existing row and a real click flashes it.
  const links = await page.evaluate(() => ({
    anchors: document.querySelectorAll('[data-jump]').length,
    expected: MODEL.dbErd.conceptualRelationships.length * 2,
    dangling: [...document.querySelectorAll('[data-jump]')].filter(a => !document.getElementById(a.dataset.jump)).length,
    standaloneSection: [...document.querySelectorAll('h3')].some(h => h.textContent.startsWith('Relationships not backed by a real foreign key'))
  }));
  console.log('ERD Links anchors/expected/dangling/standalone section:', JSON.stringify(links));
  if (links.anchors !== links.expected) jsErrors.push('ERD has ' + links.anchors + ' Links links, expected ' + links.expected);
  if (links.dangling) jsErrors.push(links.dangling + ' ERD Links links point at no schema row');
  if (links.standaloneSection) jsErrors.push('ERD still shows the standalone relationships section');
  const jumpIds = await page.evaluate(() => [...document.querySelectorAll('[data-jump]')].map(a => a.dataset.jump));
  let notFlashed = 0;
  for (let i = 0; i < jumpIds.length; i++) {
    await page.evaluate(id => document.getElementById(id).classList.remove('row-flash'), jumpIds[i]);
    await page.locator('[data-jump]').nth(i).click();
    if (!(await page.evaluate(id => document.getElementById(id).classList.contains('row-flash'), jumpIds[i]))) notFlashed++;
  }
  if (notFlashed) jsErrors.push(notFlashed + ' clicks on ERD Links links did not flash their target row');

  // Every README flow fence on the System and Tooling pages must be drawn, none left as raw Mermaid text.
  for (const screen of ['System', 'Tooling']) {
    await goSystem(page);
    if (screen === 'Tooling') { await page.locator('.special-card:has-text("Tooling")').click(); await page.waitForTimeout(300); }
    const flow = await page.evaluate(() => ({
      blocks: document.querySelectorAll('.flow-block').length,
      drawn: document.querySelectorAll('.flow-block[data-drawn]').length,
      canvases: document.querySelectorAll('.flow-block canvas').length,
      rawMermaid: document.querySelectorAll('pre.mermaid').length,
      edgeMismatches: [...document.querySelectorAll('.flow-block .flow-src')].filter(p => parseFlowchart(p.textContent).edges.length !== (p.textContent.match(/-->|-\.->/g) || []).length).length
    }));
    console.log(screen + ' flow blocks:', JSON.stringify(flow));
    if (flow.blocks !== flow.drawn || flow.rawMermaid || flow.edgeMismatches) jsErrors.push(screen + ': flow blocks not all drawn ' + JSON.stringify(flow));
    await shot(page, screen === 'System' ? '10-readme-flow-system' : '11-readme-flow-tooling');
    if (screen === 'Tooling') await page.locator('.flow-block').first().screenshot({ path: '/tmp/shot/11b-flow-block.png' });
  }

  // Every folder node opens at the path the search uses for it.
  await goSystem(page);
  const unopened = await page.evaluate(() => {
    const failed = [];
    const walk = n => {
      const loc = treeLocation(n.id);
      navigate({ screen: 'pipelines', groupId: loc.groupId, path: loc.path });
      const roots = TREE_ROOTS[loc.groupId];
      const reached = loc.path.length ? scriptTreeNodeAt(loc.path, roots) : byId[roots[0]];
      if (!reached || reached.id !== n.id) failed.push(n.id);
      (n.children || []).forEach(walk);
    };
    Object.values(TREE_ROOTS).flat().forEach(r => walk(byId[r]));
    return failed;
  });
  if (unopened.length) jsErrors.push('folders that do not open: ' + unopened.join(', '));

  // Folder cards: the tree roots and the new folders.
  for (const [name, groupId, path] of [
    ['07b-scripts', 'scripts-tree', []],
    ['07c-api-collections', 'scripts-tree', ['docs/api-collections']],
    ['07d-flow-runner-page', 'scripts-tree', ['docs/api-collections', 'flow-runner', 'page']],
    ['07e-build-architecture-page', 'build-architecture-page', []],
    ['07f-architecture-page', 'build-architecture-page', ['page']]]) {
    await page.evaluate(([groupId, path]) => navigate({ screen: 'pipelines', groupId, path }), [groupId, path]);
    await page.waitForTimeout(300);
    await shot(page, name);
  }

  await browser.close();
  if (jsErrors.length) { console.error('JS errors during run:\n' + jsErrors.join('\n')); process.exit(1); }
  console.log('done');
})().catch(e => { console.error(e); process.exit(1); });
JS_EOF

docker cp /tmp/arch-map-shot.js "$CONTAINER:/tmp/shot/shot.js"
docker exec "$CONTAINER" sh -c "cd /tmp/shot && node shot.js"

SHOT_NAMES=(01-system 02-diagrams-list 03-diagram-module-deps 04-module-detail 04b-back-to-diagram-via-breadcrumb 05-diagram-spi 06-diagram-spi-zoomed 07-pipelines 07b-scripts 07c-api-collections 07d-flow-runner-page 07e-build-architecture-page 07f-architecture-page 08-backlog 09-diagram-erd 09b-erd-graph 10-readme-flow-system 11-readme-flow-tooling 11b-flow-block)
rm -f "$OUT_DIR"/*.png
for f in "${SHOT_NAMES[@]}"; do
  docker cp "$CONTAINER:/tmp/shot/$f.png" "$OUT_DIR/$f.png"
done

echo "Wrote ${#SHOT_NAMES[@]} screenshots to $OUT_DIR"
echo "Container '$CONTAINER' will be stopped on exit and kept for the next run -- remove it with: docker rm -f $CONTAINER"
