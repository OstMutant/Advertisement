# marketplace-mcp

The MCP (Model Context Protocol) server adapter of the marketplace: AI agents work with it through its public REST
API, not through a second path into the domain. A pure HTTP client of that API: no persistence, no Vaadin, no project
dependency.

## What it provides

- An MCP server over Streamable HTTP at `/mcp`, auto-configured in any application that has this module on its
  classpath.
- One tool for each operation of the REST API, named after the operation.
- Its own security chain for `/mcp`: the `Origin` of a browser is checked, and with `marketplace.auth.issuer` set a
  signed pass is validated here and an anonymous call of a tool whose operation is not public is asked to sign in.

To try the tools in a browser, see [The MCP page](../docs/api-collections/README.md#the-mcp-page).

To use the tools from Claude Code, create an API key (`POST /api/api-keys`), put it in the environment variable
`MARKETPLACE_MCP_KEY` (for example under `env` in the git-ignored `.claude/settings.local.json`) and approve the
`marketplace` server from the project's [`.mcp.json`](../.mcp.json) on the first start; `/mcp` shows whether it is connected.
`claude mcp add` is not suitable: the entry it writes to the user configuration can be lost when the session ends.

## Data flow

A request to `/mcp` passes `McpOriginFilter`; with an issuer set, a signed pass is then validated and
`McpLazySignInFilter` asks an anonymous caller of a non-public tool to sign in. The called `*Tools` class passes the
path, built with `RestPath` where it has parameters, to `RestApiClient`, which sends it to the REST API with the
caller's `Authorization` header (`CallerAuthorization`), and `ToolResults` turns the `RestAnswer` into the tool result.
Permissions and audit are decided by `marketplace-rest-api`, as for any REST caller; this module holds no credential.

## Dependencies

- No project module (enforced by this module's [`ArchitectureTest`](src/test/java/org/ost/mcp/ArchitectureTest.java)):
  the only link to the rest of the system is HTTP.
