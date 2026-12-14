# marketplace-mcp

The MCP (Model Context Protocol) server adapter of the marketplace — a sibling to
`marketplace-rest-api` that lets AI agents work with the marketplace through the same public REST
API every other client uses, instead of a second path into the domain. It is a pure HTTP client of
that API: no persistence, no Vaadin, and no project dependency at all.

## What it provides

- An auto-configured MCP server over Spring MVC (Streamable HTTP), registered through Spring Boot's
  auto-configuration import file, so any application that puts this module on its classpath exposes
  the endpoint without extra wiring.
- Its own stateless security chain for `/mcp` and for its protected-resource metadata document: no CSRF protection and every request
  permitted, because the endpoint is authenticated by the forwarded API key or signed pass, which `marketplace-rest-api` checks, never by a cookie.
  When `marketplace.auth.issuer` is set the chain also validates a signed pass itself and answers a bad one with 401 and a challenge naming the
  metadata document; a bearer value without a dot (an API key) is never checked here.
- Sign-in only where the REST API would refuse: with an issuer set, an anonymous JSON-RPC call of a tool that is not a public operation is answered with
  401 and a challenge naming the metadata document and the `marketplace.own` scope, so an MCP client starts the sign-in only when it needs it; the public
  operations are the tools marked `@PublicOperation`, and the end-to-end test compares them with the operations without a security requirement in the
  live OpenAPI.
- One tool per operation of the REST API, reading and changing, each named after the REST `operationId` it wraps and
  grouped in `*Tools` classes in the tools package. The set of names is guarded by
  [`ToolNamesTest`](src/test/java/org/ost/mcp/tools/ToolNamesTest.java) and by the end-to-end test that compares it with
  the live OpenAPI ([`AbstractMcpEndToEndTest`](../integration-tests/src/test/java/org/ost/integrationtests/level3/mcp/AbstractMcpEndToEndTest.java)).
- A request check on the `Origin` header (`McpOriginFilter`): a request without `Origin` passes, one whose
  `Origin` is not in `marketplace.mcp.allowed-origins` is answered with 403 before a session opens. The
  allowed origins are never derived from the request's `Host`.
- The `marketplace.auth.issuer` setting, which the REST adapter and the sign-in server read, and `marketplace.auth.internal-base-url`, which the REST adapter and this module read.
- Two settings: `marketplace.mcp.rest-base-url`, naming where the REST API it wraps is reachable, and
  `marketplace.mcp.allowed-origins`, the browser origins allowed to call `/mcp` (default `http://localhost:*`
  and `http://127.0.0.1:*`; a `*` after the colon matches any port).

To try the tools in a browser, see [The MCP page](../docs/api-collections/README.md#the-mcp-page).

To use the tools from Claude Code, create an API key (`POST /api/api-keys`), put it in the environment variable
`MARKETPLACE_MCP_KEY` (for example under `env` in the git-ignored `.claude/settings.local.json`) and approve the
`marketplace` server from the project's `.mcp.json` on the first start; `/mcp` shows whether it is connected.
`claude mcp add` is not suitable: the entry it writes to the user configuration can be lost when the session ends.

## Data flow

An AI agent connects to the MCP endpoint and sends its own API key or signed pass in the `Authorization` header.
When the agent calls a tool, a `*Tools` class asks `RestPath` for the REST path, and `RestApiClient`
issues the request to `marketplace.mcp.rest-base-url` (a GET, or a write with an optional body and `If-Match`,
or a multipart upload), forwarding the header `CallerAuthorization` took
from the current request unchanged, so authentication, permissions, validation and audit are decided by
`marketplace-rest-api` exactly as for any direct REST caller. The REST response (or error) is wrapped
in a `RestAnswer`, which `ToolResults` turns into the tool result returned to the agent — paging
headers become `totalCount`, `hasMore` and `nextPage`, and a REST error becomes a readable tool error.
The module holds no credentials of its own and never reaches the database or any domain service.

## Dependencies

- No project module: no `platform-commons`, `marketplace-orchestrator`, `marketplace-rest-api`,
  domain starter, `marketplace-app` or Vaadin. Classes of this module may depend on no other package of the
  project, enforced by `ArchitectureTest`.
- Spring AI (MCP server starter for Spring MVC) — the MCP protocol implementation and tool registry.
- Spring Security with its OAuth 2.0 resource server — the filter chain that exempts `/mcp` from CSRF protection, validates a signed pass and serves the protected-resource metadata.
- `nimbus-jose-jwt` — builds the rate-limited source of the keys that sign passes.
- Spring Boot web — the HTTP server that hosts the MCP endpoint.
- Spring Boot REST client starter — the `RestClient` the module calls the REST API with.
- Jackson — serializes the tool payload to the text content of a tool result.
