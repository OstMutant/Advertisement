# docs/architecture/

[`architecture-map.html`](architecture-map.html) is the live, generated architecture control plane for
this repo — every diagram and data table lives there, rendered from real repo state, not
hand-maintained markdown. This directory holds the tool's two entry-point scripts
([`architecture-doc.sh`](architecture-doc.sh)/[`.bat`](architecture-doc.bat)) and the generated
[`architecture-map.html`](architecture-map.html) itself; the generation logic lives in
[`scripts/`](scripts/) (its own [`README.md`](scripts/README.md)), the generated/hand-written data
files it reads and writes in [`data/`](data/) (its own [`README.md`](data/README.md)). The page loads its browser libraries (cytoscape, dagre, cytoscape-dagre, minisearch) from [`vendor/`](vendor/) next to it, so it opens without a network as long as that folder stays beside the page. The page's own CSS and JavaScript are the files in [`page/`](page/), joined into the HTML by the generator.

## What's in `architecture-map.html`

- **Module Dependencies** — Maven dependency graph, rendered live from [`pom.xml`](../../pom.xml), domain-colored,
  click a node to open its module page. Includes a live "Architecture Checks" section (real grep-
  based coupling verification), Largest Java Files, Constructor Injection, and Largest Packages
  tables.
- **SPI Map** — which Ports and Hooks live in `platform-commons` and who implements them, rendered
  live from real Java source, grouped by subsystem, click a node to open its real `.java` file.
- **Database ERD** — tables with columns, types, constraints, indexes, and foreign keys, rendered
  live from the real Liquibase changelogs; each column's/table's own `remarks=` attribute is the
  single source of truth for what it means (see root [`CLAUDE.md`](../../CLAUDE.md)'s "Database Changes" guideline).
- **Bounded Contexts** — domain grouping (entities/services/tables/SPI ports per domain) and
  cross-domain relationships, both derived live from real code signals (real `@Table`/`*Service`
  classes, real SPI `implements` relationships, real Hook `entityType()` declarations).
- **Module page** (per module) — tables owned, entities, key services, contracts, dependencies, and the module's own `README.md`.

## How to use it

1. Open [`architecture-map.html`](architecture-map.html) in a browser.
2. **System** screen — entry points to Tooling & Pipelines, Backlog, Diagrams, ADRs, and Code
   Quality, plus the project README inline at the bottom.
3. **Diagrams → Module Dependencies** — start here for module structure and the live coupling
   checks.
4. **Diagrams → SPI Map** — all Ports/Hooks and their implementations.
5. **Diagrams → Database ERD** — full schema.
6. **Diagrams → Bounded Contexts** — domain boundaries and cross-domain relationships.
7. Click any module to see its own page — tables, entities, key services, contracts,
   dependencies, and the module's own `README.md`.
8. Use the search box in the header to find a module, ADR, backlog task, database table, or the text of a README (module, script folder, command, skill, agent or rule folder).

## Generated from

- Project root: `/app`
- Analyzed source directories: `query-lib`, `platform-commons`, every `*-spring-boot-starter`,
  `marketplace-orchestrator`, `marketplace-app`.
- Analyzed schemas: every Liquibase migration under `*/src/main/resources/db/*/changes/`.
- [`pom.xml`](../../pom.xml) files for every module listed in the root `pom.xml`'s `<modules>` block.
- A running SonarQube server (`localhost:9099`) for code-quality metrics, and the last
  `bash scripts/build-and-test.sh --archunit-metrics` run's `ArchitectureMetricsExport` output for
  coupling metrics — both optional; the tool degrades gracefully when either is unavailable.

## Flow

Entry points: [`architecture-doc.sh`](architecture-doc.sh) (Linux/WSL) and [`architecture-doc.bat`](architecture-doc.bat) (Windows, delegates to
`architecture-doc.sh` via WSL).

```bash
bash docs/architecture/architecture-doc.sh                    # regenerate, screenshot
bash docs/architecture/architecture-doc.sh --no-screenshot     # skip screenshotting
bash docs/architecture/architecture-doc.sh --rebuild-image     # force-rebuild the generation image
```

Both flags default to running the full pipeline. `--no-screenshot` skips the screenshot decision
at the end; `--rebuild-image` sends the image-current decision straight to the rebuild branch even
when the image already exists.

```mermaid
flowchart TD
    A1[architecture-doc.sh] --> T["generate-command-tables.sh, generate-entry-point-table.sh<br/>rewrite the README tables on the host"]
    T --> B{arch-doc-tools image current?}
    A2[architecture-doc.bat] --> A1
    B -->|no| C[build/rebuild image]
    B -->|yes| D[start container, upload repo source]
    C --> D
    D --> E["generate-architecture-model.sh<br/>writes architecture-model.json + architecture-map.html"]
    E --> H[copy results back to host, chmod 644]
    H --> I{--no-screenshot?}
    I -->|no| J["screenshot-architecture-map.sh<br/>own separate Playwright container"]
    I -->|yes| K[done]
    J --> K
```

See [`scripts/README.md`](scripts/README.md) for the generation scripts' own file-to-file detail.
