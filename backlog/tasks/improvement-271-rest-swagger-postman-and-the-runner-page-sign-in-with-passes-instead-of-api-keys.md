# improvement-271: The REST API, Swagger UI, the Postman collection and the collection runner page sign in with short-lived passes instead of API keys

**Type:** improvement
**Module:** `marketplace-rest-api/src/main/java/org/ost/restapi/config/` (`ApiSecurityConfig`, `OpenApiConfig`), `auth-spring-boot-starter`, `docs/api-collections/` (`postman/`, `flow-runner/page/js/runner.js`, `scripts/run-flows.mjs`)
**Priority:** medium
**When:** independent; related to [improvement-262](../completed/tasks/improvement-262-assistant-created-content-is-limited-marked-and-reviewable-spam-and-abuse-protection.md), which notes the same open question about API keys

## Current state

- One chain of `ApiSecurityConfig` takes `Authorization: Bearer`: a value with a dot is a signed pass, any other value is looked up as an API key. API keys are issued by `POST /api/api-keys` with HTTP Basic (account e-mail and password) on a chain of its own. The recorded sign-in decision leaves the fate of API keys open.
- A pass lives 15 minutes, comes with a renewal pass that lasts 30 days and is rotated on each use, and carries the marker `DELEGATED_PASS_AUTHORITY`: with it the code refuses administrator and moderator operations, deletion of an account and management of API keys.
- Swagger UI declares two schemes in `OpenApiConfig`: `bearerKey` (a key or a pass pasted by hand) and `basicAuth` (only to issue a key). It has no OAuth scheme.
- The Postman REST collection has 161 requests: 135 use a bearer variable (`adminKey`, `moderatorKey`, per-user keys), 7 `issueApiKey` requests use Basic with the default administrator variables `email` and `password`, the rest use none.
- The runner page and `run-flows.mjs` share `runner.js`, which knows only `basic` and `bearer` step authorisation; the page has fields for the administrator's e-mail and password, empty means the default. The role of a flow is derived from the key variable it uses.
- The sign-in module allows open client registration; every client is public with PKCE and consent. A redirect address on `http://localhost` may differ in port; any other address must match exactly. The callback address of Postman has not been tried.
- The sign-in module has no way to give a pass for an e-mail and password without a browser; the password grant is not part of current OAuth.

## Why change

- A key is long-lived, carries every right of its owner and is a second way in beside the passes, so every new rule (limit, forbidden action, audit) must be written for two kinds of caller.
- Swagger and Postman users paste a key by hand; a pass could be taken through their built-in OAuth sign-in and renewed without copying.

## Expected benefit

- One way in for people, assistants, Swagger and Postman, and no long-lived full-rights credential.

## Approach

Decided by the owner (2026-12-11): API keys are removed; every caller outside the site UI signs in with a pass. A program without a browser uses the standard OAuth client credentials grant, not an own e-mail and password endpoint.

Order, because tests, CI and scripts depend on keys today:
1. Client credentials in the sign-in module, with each such client bound to one local account (not enabled today: only the authorization code and refresh token grants are used). To verify first: how the bound account maps through the issuer and subject table.
2. An administrator scope granted only to pre-registered clients (Swagger, Postman, the runner page, CI), never to self-registered ones.
3. Move the callers: Swagger UI declares an OAuth scheme, Postman uses its OAuth 2.0 type, the runner page signs in through the browser, `run-flows.mjs`, CI, the tests of `integration-tests`, the Playwright specs that issue keys and the local `.mcp.json` connection use passes.
4. Remove API keys: the REST operations and their MCP tools, the HTTP Basic chain, the API keys tab of the account overlay, the table (a Liquibase change in the owning starter), the MCP README, the `API_KEY` authority of the key requests (`CredentialScopeHook.isApiRequest` then equals `isDelegatedPass`, so one of the two goes).

Decision records to change with `/record-decision`, in the commits that make them untrue: the API key authentication decision (it keeps keys for scripting and rejects client credentials), the sign-in decision (it leaves the fate of keys open and refuses administrator operations to every pass), the HTTP Basic decision and the API keys tab decision.

Still open:
- Whether any pass may delete an account (today none may).

To verify before any work: whether the sign-in module accepts the redirect addresses of Postman and of Swagger.

## Market (searched on 2026-12-11, mostly secondary sources)

- Removing keys is a known practice, not a universal one: Zendesk switches its API tokens off on 2027-04-30, Airtable did so in February 2024, Google Cloud advises short-lived credentials; OpenAI still uses API keys. [Zendesk](https://support.zendesk.com/hc/en-us/articles/10851263566234), [Airtable](https://community.airtable.com/announcements-6/new-api-capabilities-now-in-ga-and-upcoming-api-keys-deprecation-period-1465), [Google Cloud](https://docs.cloud.google.com/docs/authentication/api-keys-best-practices), [OpenAI](https://developers.openai.com/api/docs/guides/api-keys)
- Long-lived tokens are being tightened: GitHub requires expiring user tokens for new apps from 2027-01-05, Atlassian revokes personal tokens unused for 90 days from 2027-03-01, npm caps write tokens at 90 days. [GitHub](https://vinish.dev/github-apps-oauth-apps-require-expiring-user-tokens), [Atlassian](https://developer.atlassian.com/cloud/admin/changelog/), [npm](https://nhimg.org/npm-token-changes-and-trusted-publishing-guide)
- Remote MCP servers (7973 measured, May 2026): 30% OAuth, 29% static keys, 41% no authentication; other samples show far more keys. [study](https://arxiv.org/html/2605.22333), [HostedMCP](https://hostedmcp.org/learn/state-of-mcp-november-2026)
- 28.65 million new secrets reached public GitHub in 2025, 34% more than in 2024. [GitGuardian](https://blog.gitguardian.com/the-state-of-secrets-sprawl-2026/)
- For a program without a browser, client credentials is the usual choice; the device grant needs a person to approve. The client secret is itself long-lived: the gain is short-lived passes, limited rights and one set of rules. [ZITADEL](https://help.zitadel.com/securing-cli-and-ci/cd-flows-with-zitadel), [MCP extension](https://modelcontextprotocol.io/extensions/auth/oauth-client-credentials)

## Related

- [improvement-261](../completed/tasks/improvement-261-one-sign-in-system-for-the-site-ui-the-rest-api-and-web-chat-assistants.md), the sign-in module; [improvement-262](../completed/tasks/improvement-262-assistant-created-content-is-limited-marked-and-reviewable-spam-and-abuse-protection.md)
- Decisions: the sign-in decision and the account-deletion decision of `marketplace-app`, the decisions of `docs/api-collections` (see `.claude/nav/adr-index.md`).

## Operational notes
- token_cost_review: n/a
- token_cost_research: n/a
- token_cost_verification: n/a
- review_signal_ratio: n/a
- context_loading_task_type: n/a
- context_loading_consulted: n/a
- context_loading_matched: n/a
- flows_situation: n/a
- flows_chosen: n/a
- flows_matched: n/a
- haiku_decomposition_used: n/a
- haiku_decomposition_dispatch_count: n/a
- haiku_decomposition_rework_needed: n/a
- adrs_referenced: none
