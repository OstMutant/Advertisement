# marketplace-mcp — Decisions (generated index)

This module has no `DECISIONS.md` of its own — decisions about it are recorded in
other modules' files and cross-listed here via their own `**Also affects:**` tag.
Do not hand-edit this file — add `**Also affects:** marketplace-mcp` to the real ADR in its
home file instead, then regenerate via `bash docs/architecture/scripts/generate-architecture-model.sh`.

- [ADR-004 (docs/api-collections)](../docs/api-collections/DECISIONS.md) — MCP flows are a separate Postman collection run by the shared runner, cover every tool of the server, and log in as the default administrator the application creates at start, and skip the flows that need an administrator when the account is not one
- [ADR-003 (docs/api-collections)](../docs/api-collections/DECISIONS.md) — The flow runner page is served only behind a property, from the REST module's classpath, and is never switched on by a file a real deployment reuses
- [ADR-106 (marketplace-app)](../marketplace-app/DECISIONS.md) — A delegated access pass creates and deletes only a limited number of advertisements and provider profiles per account a day
- [ADR-105 (marketplace-app)](../marketplace-app/DECISIONS.md) — The sign-in server lives inside the application and issues standard passes, so people, the REST API and assistants share one login and the issuer can be replaced
- [ADR-102 (marketplace-app)](../marketplace-app/DECISIONS.md) — In a cluster the MCP server runs without sessions
- [ADR-093 (marketplace-app)](../marketplace-app/DECISIONS.md) — External REST API carries no hypermedia — no per-resource links, no action list; agents learn the caller from `getMe` and the operations from the MCP tool list
- [ADR-092 (marketplace-app)](../marketplace-app/DECISIONS.md) — The MCP server is a separate module with no project dependencies that wraps the REST API over HTTP
- [ADR-080 (marketplace-app)](../marketplace-app/DECISIONS.md) — External REST API list endpoints — filter/sort bind onto the existing domain DTOs, pagination uses RFC 8288 `Link` + `X-Total-Count` headers, never an envelope or Spring HATEOAS
- [ADR-078 (marketplace-app)](../marketplace-app/DECISIONS.md) — External REST API authentication — a long-lived bearer API key for scripting, beside signed passes from the sign-in server
- [ADR-035 (platform-commons)](../platform-commons/DECISIONS.md) — Promotion placement is its own starter keyed by entity type, id and reason; each reason has one writer
