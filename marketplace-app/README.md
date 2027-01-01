# marketplace-app

The main application: the Vaadin UI and the only Spring Boot entry point.

## Responsibilities

- The public catalogs of advertisements and provider profiles, account and settings pages, and the pages of
  moderators and administrators.
- Sign-in, sign-up and sign-out, and the login and consent pages of the sign-in server.
- The interface texts in English and Ukrainian.
- Application configuration: security, health, search-engine metadata, database.

## Data flow

A view or overlay calls a `marketplace-orchestrator` service, which reaches the domain starters; the view shows the
DTOs it gets back. The orchestrator's forwarder interfaces for translations, locale and session are implemented here.

Package placement and UI patterns: [`.claude/rules/marketplace-app.md`](../.claude/rules/marketplace-app.md).

## Dependencies

- `marketplace-orchestrator` — the application/BFF layer; pulls in every domain starter and
  composes cross-domain use cases, so marketplace-app never depends on a starter directly
- `platform-commons` — DTOs and shared types; never its `*Port` and `*Hook` interfaces (enforced by the architecture
  tests).
- `marketplace-rest-api` — the external REST API adapter, bundled into the application
- `marketplace-mcp` — the MCP server adapter, bundled together with the REST API
