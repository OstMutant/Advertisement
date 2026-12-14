---
paths: ["marketplace-mcp/**"]
---

## marketplace-mcp

MCP server adapter that wraps the marketplace REST API for AI agents over plain HTTP, with the caller's own API key or signed pass.

Java package root: `org.ost.mcp`

---

## What it owns

- `org.ost.mcp.config` — `McpAutoConfiguration` (`@ComponentScan("org.ost.mcp")`, registered in
  `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`) and
  `McpProperties` (`marketplace.mcp.rest-base-url`, default `http://localhost:8080`;
  `marketplace.mcp.allowed-origins`, default `http://localhost:*` and `http://127.0.0.1:*`),
  `McpAuthProperties` (`marketplace.auth.issuer` and `internal-base-url`; passes are checked only when `issuer` is set; derives the
  resource address `<issuer>/mcp` and the key address `<internal-base-url>/oauth2/jwks`), `McpPassDecoderFactory` (the pass decoder),
  `McpBearerTokenResolver` (resolves a bearer value as a pass only when it contains a dot, so an API key is left to the REST API),
  `McpChallengeEntryPoint` (the one place that writes the 401 Bearer challenge of `/mcp`: `resource_metadata` plus `scope="marketplace.own"`),
  `McpPublicOperations` (the tool names whose methods carry both `@McpTool` and `@PublicOperation`, collected once after the singletons are created),
  `McpLazySignInFilter` (with an issuer set, placed after the bearer-token filter: challenges an anonymous `POST /mcp` whose JSON-RPC body calls a tool
  outside the public operations; a `Mcp-Method`/`Mcp-Name` header that differs from the body is a 400),
  `McpSecurityConfig` — the module's own `@Order(3)` `SecurityFilterChain` for `/mcp` and for the metadata document
  `/.well-known/oauth-protected-resource/mcp` (stateless, no CSRF, permits all; with an issuer set a pass is validated and a bad one gets
  401 with a Bearer challenge naming `resource_metadata`, the document served by Spring's resource-server DSL) — and `McpOriginFilter`, added to that
  chain before `CsrfFilter`: no `Origin` passes, a disallowed `Origin` gets 403 (SDK
  `DefaultServerTransportSecurityValidator`); never derive the allowed origin from `Host`.
- `org.ost.mcp.rest` — `RestApiClient` (GET, POST, PUT, PATCH and DELETE against `marketplace.mcp.rest-base-url` through a
  `RestClient`: an optional JSON body, an optional `If-Match`, a multipart upload and a plain-text GET; it never throws on a non-2xx answer, and turns a transport failure into a logged 502 answer without retrying),
  `CallerAuthorization` (reads the caller's `Authorization` header off the current request), `RestPath` (builds a REST path with its
  query string), `JsonBody` (serializes a request body and names the accepted content types), `FilePart` (one file of a multipart upload)
  and `RestAnswer` (status, body and headers of one REST response).
- `org.ost.mcp.tools` — one tool for every operation of the REST API, grouped in one class per REST controller, with
  these exceptions: `AccountTools` and `UserTools` both wrap `UserApiController`, `InfrastructureTools` wraps
  `HealthController` and `SitemapController`, and `listAdvertisementMedia` sits in `AdvertisementTools` although it wraps
  `AdvertisementMediaApiController`. The classes are `AccountTools`, `AdvertisementMediaTools`, `AdvertisementTools`, `ApiKeyTools`,
  `AuditTools`, `ContactTools`, `FeedbackTools`, `InfrastructureTools`, `ModerationTools`, `ProviderProfileTools`, `TaxonTools` and
  `UserTools`; `PublicOperation`, the marker of a tool an anonymous caller may run; `ToolDescriptions`, the sentences shared by tool descriptions; and `ToolResults`, which turns a
  `RestAnswer` into a tool result (paging fields, one item with its etag, a list, the parsed body, the outcome of a write, plain text,
  or a readable error).

---

## Key constraints

- No project dependency at all: no `platform-commons`, `marketplace-orchestrator`,
  `marketplace-rest-api`, starter, `marketplace-app` or Vaadin. The module talks to the REST API over HTTP only.
  Classes of this module may depend on no other package of the project, enforced by `ArchitectureTest`.
- Forwards the caller's `Authorization` header to the REST API unchanged (an API key or a valid pass); it holds no credential
  of its own and never authenticates on the caller's behalf. A request with an API key stays allowed by this chain; with an issuer set, a request
  without credentials stays allowed except a call of a tool that is not a public operation, which is asked to sign in.
- `McpPassDecoderFactory` stays equal in its pass rules to the REST adapter's `PassDecoderFactory`, the audiences apart; `PassParityTest` of `integration-tests` sends the same passes to `/api` and `/mcp` and fails when they decide differently.
- The public operations have one source, `@PublicOperation` on the tool method: a REST operation that needs no authentication, whatever its HTTP
  method, gets the annotation on its tool, and no other tool does; guarded by the end-to-end test that compares the set with the operations
  without a security requirement in the live OpenAPI.
- `McpLazySignInFilter` never reads the body of a request that carries any `Authorization` header, reads at most 64 KiB of an anonymous body (more is
  challenged), parses with duplicate keys forbidden (a body with duplicate keys is challenged) and passes on a body the MCP server cannot parse either;
  the tool decision is made on the body, never on the `Mcp-Method`/`Mcp-Name` headers.
- The pass rules of `McpPassDecoderFactory` (RS256, issuer, the `/mcp` audience, required expiry and subject, no key-bound `cnf` pass, keys fetched
  lazily at a limited rate with bounded timeouts) are a deliberate copy of the REST adapter's, because this module may depend on no project module:
  a change to one is made in both.
- `/mcp` is secured by this module's own chain, never by an exemption in `marketplace-app`; it must stay
  disjoint from the REST API's `/api/**` chains and the application's catch-all chain, and its well-known path must not be matched by an earlier chain.
- A tool is named after the REST operation's `operationId` it wraps — those names are stable by
  contract in `marketplace-rest-api`.
- A tool does what the REST operation does, with the same body, headers and rules (maximum symmetry): a new REST operation gets a
  tool of the same name, and the tool names are guarded two ways, `ToolNamesTest` (the set of names) and the end-to-end test in
  `integration-tests` (the tools are exactly the operation ids of the live OpenAPI). The tool forwards the caller's `Authorization`
  header unchanged, so `issueApiKey` works on a connection made with Basic authentication and answers HTTP 401 on a Bearer key, as REST does.
