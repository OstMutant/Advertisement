/* ── Header ─────────────────────────────────────────────────────────────────────────────
 * Description: The Tooling & Pipelines screen: its groups, the folder trees with each file's header and README, and the
 *   local service cards.
 * Usage: None, a fragment of the page's one script, joined in the order of order.txt.
 * Uses: helpers of the other fragments.
 * Env: None.
 * Input: the script-folder, command, skill and agent nodes, MODEL.services, rootInfrastructure, ciPipelineMetrics.
 * Outputs: HTML in the content area.
 * Returns: N/A.
 * ──────────────────────────────────────────────────────────────────────────────────── */
// ── Tooling & Pipelines screen ───────────────────────────────────────────────────────────────
// Real link to a source file, relative to this file's own location (two levels above the repo
// root) -- opens the actual file, "resolve to source, never restate it" rule.
function sourceLink(relPath) {
  return `<a href="../../${esc(relPath)}" target="_blank"><code class="path">${esc(relPath)}</code></a>`;
}

// Link to a generated report file, relative to this file's location, opened in a new tab.
function reportLink(relPath, label) {
  return `<a href="../../${esc(relPath)}" target="_blank">${esc(label)}</a>`;
}

function renderScriptGroupSection(n) {
  // Only chip files that DON'T already get their own full block in the "Script headers" list
  // below -- a file with a real parsed header would otherwise appear twice on the same card (a
  // bare chip up here, the real thing right after), the exact kind of duplicate this generator's
  // "one fact, one canonical home" discipline exists to avoid.
  const headeredFiles = new Set((n.headers || []).map(h => h.file.split("/").pop()));
  const chipFiles = (n.files || []).filter(f => !headeredFiles.has(f));
  let html = "";
  // The file links are the last resort, for a folder with no README of its own.
  if (!n.readme && chipFiles.length) {
    html += `<div class="table-chip-row">` + chipFiles.map(f => sourceLink(`${n.id}/${f}`)).join(" ") + `</div>`;
  }
  // Last Dagu-backed CI run's per-step status/duration (scripts/ci only) -- opt-in
  // (--with-ci-metrics), passively read from whatever scripts/ci/reports/pipeline-metrics.json
  // already contains; no live query against Dagu itself, same reasoning as Sonar/ArchUnit above.
  // Renders nothing at all (not even the heading) until real data exists -- an empty placeholder
  // box is dead-weight noise on a screen someone is browsing for real content.
  if (n.id === "scripts/ci" && MODEL.ciPipelineMetrics) {
    const ci = MODEL.ciPipelineMetrics;
    html += `<section class="block"><h3>Last CI run</h3>
      <div class="empty-hint">Source: Dagu run <code>${esc(ci.dagRunId || "unknown")}</code>, finished ${esc(ci.generatedAt || "unknown")}.</div>
        <table class="simple"><thead><tr><th>Step</th><th>Status</th><th>Duration</th></tr></thead><tbody>` +
        (ci.steps || []).map(s => `<tr><td>${esc(s.name || "?")}</td><td>${esc(s.status || "?")}</td><td>${s.durationSeconds != null ? esc(s.durationSeconds.toFixed(0) + "s") : "-"}</td></tr>`).join("") +
        `</tbody></table></section>`;
  }
  // Each file's own header, one block per file in the order of n.files.
  if (n.headers && n.headers.length) {
    html += `<section class="block"><h3>Script headers</h3>`;
    n.headers.forEach(h => {
      html += `<div class="header-entry"><div class="header-entry-file">${sourceLink(h.file)}</div>`;
      [["Description", h.description], ["Usage", h.usage], ["Uses", h.uses], ["Env", h.env],
       ["Input", h.input], ["Outputs", h.outputs], ["Returns", h.returns]].forEach(([label, value]) => {
        if (value) html += `<div class="header-entry-field"><strong>${esc(label)}:</strong> ${esc(value)}</div>`;
      });
      html += `</div>`;
    });
    html += `</section>`;
  }
  // The dir's own README.md (if any) -- the flow *between* files, not each file's own behavior
  // again (that's n.headers above) -- rendered as its own block right after.
  if (n.readme) {
    html += `<section class="block">${mdBlockToHtml(n.readme, n.id)}<div class="empty-hint">Source: ${sourceLink(`${n.id}/README.md`)}</div></section>`;
  }
  return html;
}

// One service of the Local Services table as a card that opens its page in a new tab.
function serviceCard(s) {
  return `<a class="card link-card" href="${esc(s.url)}" target="_blank" rel="noopener">
    <div class="card-title">${esc(s.name)}</div>
    <div class="card-desc">${esc(s.solves).replace(/`([^`]+)`/g, "<code>$1</code>")}</div>
    <div class="card-desc"><code class="path">${esc(s.label)}</code> · ${esc(s.container)}</div>
  </a>`;
}

// Same list-then-drill-in shape as renderDiagrams() (no view.groupId -> card grid of tools;
// view.groupId set -> that one tool's content only).
function renderPipelines() {
  if (!view.groupId) {
    let html = backButtonHtml();
    html += `<h2 class="screen-title">Tooling &amp; Pipelines</h2>
      <div class="screen-desc">Slash commands, skills, custom subagents, and scripts available in this repo, read from the repository's own files. Click a card to see its content.</div>`;

    html += `<div class="card-grid">`;
    PIPELINE_GROUP_ORDER.forEach(id => {
      const g = PIPELINE_GROUPS[id];
      html += `<div class="card" onclick="navigate({screen:'pipelines',groupId:'${id}'})">
        <div class="card-title">${g.icon} ${esc(g.label)}</div>
        <div class="card-desc">${esc(g.desc)}</div>
      </div>`;
    });
    html += `</div>`;

    html += `<h3 class="section-title">Services</h3>
      <div class="screen-desc">Local web pages from the Local Services table of ${sourceLink("INFRASTRUCTURE.md")}; each opens in a new tab.</div>`;
    [...new Set(MODEL.services.map(service => service.group))].forEach(group => {
      html += `<h4 class="section-title">${esc(group)}</h4>
        <div class="card-grid">${MODEL.services.filter(service => service.group === group).map(serviceCard).join("")}</div>`;
    });

    // Root INFRASTRUCTURE.md, rendered inline at the bottom of this same page -- not its own
    // card/drill-down, the same way README.md renders inline at the bottom of the System page.
    html += `<section class="block">${mdBlockToHtml(MODEL.rootInfrastructure || "", "")}<div class="empty-hint">Source: ${sourceLink("INFRASTRUCTURE.md")}</div></section>`;

    document.getElementById("content").innerHTML = html;
    renderFlowBlocks();
    return;
  }

  const g = PIPELINE_GROUPS[view.groupId];
  if (!g) { navigate({ screen: "pipelines" }); return; }

  // Every group is a folder tree; groupId says which roots drive it.
  renderScriptTree(g, view.groupId);
}

// The node a path leads to: a first segment naming a root starts there, any other is a child of the first root; null when it no longer resolves.
function scriptTreeNodeAt(pathSegs, roots) {
  if (!pathSegs.length) return null;
  let node = roots.includes(pathSegs[0]) ? scriptGroupNodes.find(n => n.id === pathSegs[0]) : null;
  if (!node) {
    const primaryRoot = scriptGroupNodes.find(n => n.id === roots[0]);
    node = primaryRoot ? (primaryRoot.children || []).find(c => c.id.split("/").pop() === pathSegs[0]) : null;
  }
  for (let i = 1; node && i < pathSegs.length; i++) {
    node = (node.children || []).find(c => c.id.split("/").pop() === pathSegs[i]);
  }
  return node || null;
}

// One folder level of a group's tree: cards for the child folders (at the root also the further roots), then the level's files.
function renderScriptTree(g, groupId) {
  const roots = TREE_ROOTS[groupId];
  const path = view.path || [];
  let html = backButtonHtml();
  // Depth suffix (matches the breadcrumb's own " › " join) so the title itself shows current
  // depth at a glance, not just the breadcrumb above it.
  const titleSuffix = path.length ? ` — ${path.join(" › ")}` : "";
  html += `<h2 class="screen-title">${g.icon} ${esc(g.label)}${esc(titleSuffix)}</h2>`;
  // Root-only -- the whole-tree description doesn't apply any more specifically once drilled into
  // a subfolder, and repeating identical text at every depth is exactly the kind of duplication
  // "One fact, one canonical home" already governs elsewhere on this page.
  if (!path.length) html += `<div class="screen-desc">${esc(g.desc)}</div>`;

  let node;
  let children;
  if (!path.length) {
    // Root view: no separate primary-root click-through -- show the primary root's own children
    // and files directly, with any further TREE_ROOTS entries inserted as sibling folder-cards
    // (even though structurally separate top-level nodes, not literally the primary root's own
    // children).
    node = scriptGroupNodes.find(n => n.id === roots[0]);
    const primaryChildren = node ? (node.children || []).map(c => ({ label: c.id.split("/").pop(), path: [c.id.split("/").pop()] })) : [];
    const siblingCards = roots.slice(1)
      .filter(r => scriptGroupNodes.find(n => n.id === r))
      .map(r => ({ label: r.split("/").pop(), path: [r] }));
    children = primaryChildren.concat(siblingCards);
  } else {
    node = scriptTreeNodeAt(path, roots);
    if (!node) { navigate({ screen: "pipelines", groupId, path: [] }); return; }
    children = (node.children || []).map(c => ({ label: c.id.split("/").pop(), path: path.concat([c.id.split("/").pop()]) }));
  }

  // Folder-cards first: every child directory of the current level, clickable to extend the path
  // one segment deeper. Cards are folders only -- a file never navigates, it only ever renders as
  // a plain row inside renderScriptGroupSection() below.
  if (children.length) {
    html += `<div class="card-grid">`;
    children.forEach(c => {
      const p = JSON.stringify(c.path);
      html += `<div class="card" onclick='navigate({screen:"pipelines",groupId:"${groupId}",path:${p}})'>
        <div class="card-title">📁 ${esc(c.label)}</div>
      </div>`;
    });
    html += `</div>`;
  }

  // File headers and README of the current level, below the folder cards.
  if (node) html += renderScriptGroupSection(node);

  document.getElementById("content").innerHTML = html;
  renderFlowBlocks();
}

