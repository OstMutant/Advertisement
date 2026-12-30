---
paths: ["marketplace-mcp/**"]
---

## marketplace-mcp

MCP server adapter that wraps the marketplace REST API for AI agents over plain HTTP, with the caller's own API key or signed pass.

Java package root: `org.ost.mcp`

---

## What it owns

What each class does is its class comment; no list of classes is kept here. Before adding a class or looking for
one, print the list from the code:

    bash .claude/nav/scripts/list-classes.sh marketplace-mcp

Without a shell, search this module's sources for the class comments.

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
  contract in `marketplace-rest-api`. Tools are grouped in one class per REST controller; a class that departs from this
  says so in its comment.
- A tool does what the REST operation does, with the same body, headers and rules (maximum symmetry): a new REST operation gets a
  tool of the same name, and the tool names are guarded two ways, `ToolNamesTest` (the set of names) and the end-to-end test in
  `integration-tests` (the tools are exactly the operation ids of the live OpenAPI). The tool forwards the caller's `Authorization`
  header unchanged, so `issueApiKey` works on a connection made with Basic authentication and answers HTTP 401 on a Bearer key, as REST does.
- The allowed origins of `/mcp` come from `marketplace.mcp.allowed-origins`; never derive one from the request's `Host`.
- `RestApiClient` never retries a call: after a transport failure a change may already have been made.
