# improvement-271: The REST API, Swagger UI, the Postman collection and the collection runner page sign in with short-lived passes instead of API keys

**Type:** improvement (decision task, nothing agreed yet)
**Module:** `marketplace-rest-api/src/main/java/org/ost/restapi/config/` (`ApiSecurityConfig`, `OpenApiConfig`), `auth-spring-boot-starter`, `docs/api-collections/` (`postman/`, `flow-runner/page/js/runner.js`, `scripts/run-flows.mjs`)
**Priority:** medium
**When:** independent; related to [improvement-262](improvement-262-assistant-created-content-is-limited-marked-and-reviewable-spam-and-abuse-protection.md), which notes the same open question about API keys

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

Open, to be decided with the owner:
1. Manual paths first: Swagger declares an OAuth scheme, Postman uses its OAuth 2.0 type, the runner page asks for a browser sign-in once when a run needs a pass. Keys stay for headless runs (`run-flows.mjs`, CI) and administrator requests.
2. An administrator scope granted only to pre-registered clients (Swagger, Postman, the runner page), never to self-registered ones. It changes the recorded rule that a pass never does administrator operations and goes through `/record-decision`.
3. A headless way to a pass without a browser (for example an own endpoint taking e-mail and password, non-standard). Open: whether it is wanted at all.
4. Only after 2 and 3 are settled: remove API keys (REST, the MCP README, the collection, the runner, the tests of `integration-tests`).

To verify before any work: whether the sign-in module accepts the redirect addresses of Postman and of Swagger.

## Related

- [improvement-261](../completed/tasks/improvement-261-one-sign-in-system-for-the-site-ui-the-rest-api-and-web-chat-assistants.md), the sign-in module; [improvement-262](improvement-262-assistant-created-content-is-limited-marked-and-reviewable-spam-and-abuse-protection.md)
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
