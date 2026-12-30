# marketplace-app

The main Vaadin application — all UI lives here.

## Responsibilities

- All Vaadin views, panels, overlays, and UI components
- Authentication flow (signup, logout, and the site's sign-in through the sign-in server's own login and consent pages)
- Advertisement, User, Timeline, and Reference Data (taxon) views
- Audit history and activity feed rendering
- Attachment gallery and media viewer UI
- I18n (English + Ukrainian) via `I18nKey` enum and `I18nService`
- Security access evaluation (`AccessEvaluator`, in `marketplace-app`) plus role/ownership checks
  (`RoleChecker`, `OwnershipChecker` — these live in `user-spring-boot-starter`, not here)

## Key packages

Which package a new class goes into: "Package structure" in
[`.claude/rules/marketplace-app.md`](../.claude/rules/marketplace-app.md).

## UI patterns

Prototype beans use `Configurable<T, Parameters>` + `UiComponentFactory`. See [`.claude/rules/marketplace-app.md`](../.claude/rules/marketplace-app.md) for full pattern rules.

## Dependencies

- `marketplace-orchestrator` — the application/BFF layer; pulls in every domain starter and
  composes cross-domain use cases, so marketplace-app never depends on a starter directly
- `platform-commons` — SPI contracts and DTOs
- `marketplace-rest-api` — the external REST API adapter, bundled into the application
- `marketplace-mcp` — the MCP server adapter, bundled together with the REST API
- Vaadin, Spring Boot, Spring Security, Spring Boot Actuator (versions in the root [`pom.xml`](../pom.xml))
