# improvement-261: One sign-in system for the site's own UI, the REST API and web-chat assistants

**Type:** improvement
**Module:** `marketplace-app/src/main/java/org/ost/marketplace/config/SecurityConfig.java`, `marketplace-app/src/main/java/org/ost/marketplace/services/auth/AuthService.java`, `marketplace-app/src/main/java/org/ost/marketplace/ui/views/main/header/dialogs/LoginDialog.java`, `marketplace-rest-api/src/main/java/org/ost/restapi/config/ApiSecurityConfig.java`, `marketplace-rest-api/src/main/java/org/ost/restapi/api/ApiKeyController.java`, `marketplace-mcp/src/main/java/org/ost/mcp/config/McpSecurityConfig.java`, `user-spring-boot-starter`
**Priority:** high
**When:** the design starts now; web-chat access in [improvement-257](../completed/tasks/improvement-257-mcp-tool-layer-duplicates-the-rest-api-find-the-simplest-way-to-remove-it.md) depends on it (its sign-in decisions 5 to 8 of the first research are handled here)

## Current state (checked on 2026-11-15)

- The site's UI signs in through its own code: `AuthService.login()` runs behind a Vaadin dialog (`LoginDialog`). Spring's form login is disabled.
- The server keeps a session. Failed sign-ins are limited per IP address and per e-mail (5 attempts in 15 minutes). The session id is rotated after a successful sign-in.
- The REST API has two security chains. The first accepts HTTP Basic and is used to issue an API key. The others accept the bearer API key.
- An API key is long-lived and carries all rights of its owner.
- The MCP module has no sign-in of its own. It forwards the caller's API key unchanged.
- No OAuth authorization server is set up in the project. This is taken from the first research (`backlog/research/mcp-simplify/plan-human.md`); the investigation of this task confirms it.

## Why change

- There are three separate ways in today: the UI session, the API key issued through HTTP Basic, and the API key forwarded by the MCP module.
- Web-chat assistants (Claude, ChatGPT and Gemini in a browser) accept only a standard sign-in flow (OAuth). Supporting them as they are would add a fourth way in.
- Then the same rules (failure limits, sessions, passwords, rights) would live in four places and could drift apart.
- One sign-in system keeps those rules in one place.

## Expected benefit

- One login page and one consent page, used by the site's UI and by web-chat assistants.
- Short-lived passes with limited rights for assistants, instead of a long-lived key with all rights.
- The rules for failed sign-ins, sessions and rights are written once.
- Measured by the number of places that check credentials (today three security chains; the target is one authorization server plus the resource checks of the REST API) and by whether the scenario of improvement-257 works in a web chat.

## Approach

The following proposals come from the conversation of 2026-11-15. The investigation confirms or rejects each one.

Agreed with the user on 2026-11-15: (a) how the person lets the assistant in: sign-in works like a "log in with ..." button: the person pastes the site's address in the chat, the chat opens the site's login page, the person signs in and presses allow; public reading works without signing in and sign-in is asked at the first write; the site's own UI signs in through the same system, so there is one login for people and assistants (decision 5, with the user's addition about the UI); (b) the assistant carries a short-lived pass issued for this site only, not the person's permanent key; if it is stolen the harm is small because it expires quickly, and the REST API learns to accept such passes (decision 7); (c) for a start the pass allows only what the person can do with their own content: create, change and delete their own profile and advertisements and read; no administrator or moderator operation even if the person is an administrator; the list may be widened later (decision 6). Still proposals, not yet confirmed: where the passes are issued (the main application, stored in the database; decision 8). Which actions the assistant sees (decision 4) is tracked in [improvement-258](improvement-258-mcp-prompts-and-resources-carry-the-site-filters-and-the-creation-checklists-pilot.md).

Recorded with their details on 2026-11-15 as the working direction; the user decided to write everything here and to correct what turns out wrong as the work goes on (decision 8 of the first research):
- Decision 8, where passes are issued: the main application (`marketplace-app`), because it already has the users, the passwords and the login page, which the "allow" page needs. The REST API and the MCP module only check the passes. The list of connected chat applications and of issued passes is kept in the database, otherwise every restart would disconnect all people and they would have to connect again. Cost: a few tables and a migration. The alternative (issuing passes from the REST module or from a separate service) would give that service its own login and users, which duplicates what exists.

These three, together with the unconfirmed parts of decision 8, are confirmed or corrected while the work goes on.

1. One authorization server inside the application that already owns the users and the login (`marketplace-app`), with one login page and one consent page.
2. The site's own UI signs in through that same server, using a standard browser login flow. People and assistants then share one login.
3. Assistants receive a short-lived pass issued for this site only. The REST API accepts such passes. The pass allows only what a person can do with their own content: create, change and delete their own provider profile and advertisements, and read. It never allows administrator or moderator operations. The MCP module no longer forwards a long-lived key as the sign-in.
4. Reading the public catalogue works without signing in. Sign-in is asked at the first write ("lazy sign-in"). Both ways for a client to register itself are supported: dynamic client registration (DCR) and client ID metadata documents (CIMD). A protected call without a pass gets HTTP 401 before the MCP layer is reached.
5. Clients and passes are stored in the database, so a restart of the application does not disconnect people.

The investigation must answer these questions:

1. How the Vaadin UI signs in through the same server, and what happens to `LoginDialog`, the failure limits, the session rotation and the locale handling.
2. What happens to existing users, passwords and sessions.
3. What happens to API keys: keep them for scripts and Claude Code, or issue them through the same system.
4. Which Spring Security parts exist for an authorization server, and what must be written by hand. The first research found that dynamic client registration is opt-in and that CIMD is not supported yet.
5. Which database tables are needed for clients, passes and consent.
6. The rights model (scopes) and how the REST API checks them.
7. Tests, rollout in stages, and the risk to the site's front door (the normal sign-in of people).
8. A plan in plain words: steps, the model that executes each step, the order, and the estimated cost. The task is complete when the target scenario has been walked through with at least one real web-chat client: connect, sign in, create a provider profile, create an advertisement, hit one validation error and recover (locally only Claude Code against a local app can be driven; see "Testing locally" in [improvement-258](improvement-258-mcp-prompts-and-resources-carry-the-site-filters-and-the-creation-checklists-pilot.md)).

Out of scope: protection against spam and abuse ([improvement-262](improvement-262-assistant-created-content-is-limited-marked-and-reviewable-spam-and-abuse-protection.md)); the generic MCP engine ([improvement-259](improvement-259-generic-openapi-mcp-engine-no-per-operation-code-serves-several-rest-apis.md)); the self-description of the REST API ([improvement-260](improvement-260-rest-api-describes-itself-completely-and-writes-its-catalog-file-at-build.md)).

## Phase: running in several instances in the Kubernetes cluster (moved here from improvement-267, step 5.3, 2026-12-02)

Runs after the sign-in server is written, as the counters sit behind its sign-in filter. The local cluster of [improvement-267](../completed/tasks/improvement-267-use-kubernetes-for-the-project.md) runs two or more instances; until this phase every instance counts failed attempts on its own, so with two instances a limit is up to twice as high.

1. Shared failure counters. Decision of the user (2026-11-27): the counters live in the database, switched on by a setting and in memory by default; preferably in an existing starter, no new module; the cleanups get no run marker. Every current and planned limit uses `FailureRateLimiter` (improvement-262 adds one more the same way), so only the storage behind it changes, once, after the new sign-in filter exists; the owner of the table is chosen then, between the `auth` starter and the user starter. This fit comes from the plan of this task, not from code.
2. Cluster settings the sign-in server needs: the `AUTH_*` values as a Secret and settings (the signing key is read from the settings and passes and consents are kept in the database, which suits several instances); sticky sessions, as the login pages use the HTTP session; whether several instances may register the site's client at start-up at once (to be checked); one public sign-in address, while the cluster answers on `http://localhost:8091` (browser tests) and `https://localhost:8443`, so sign-in will most likely work on one of them only and one is chosen.
3. Overlaps when the branches meet: both have an `ADR-097` in `marketplace-app/DECISIONS.md` with different content (the branch merged second renumbers its record); `BACKLOG.md`, the decision index, the architecture map and `marketplace-app/DECISIONS.md` are changed on both; both change `SecurityConfig` (actuator rules in the cluster branch, the sign-in chains here).

## Related

- [improvement-257](../completed/tasks/improvement-257-mcp-tool-layer-duplicates-the-rest-api-find-the-simplest-way-to-remove-it.md): the web-chat scenario. Its sign-in decisions 5 to 8 are handled here.
- [improvement-259](improvement-259-generic-openapi-mcp-engine-no-per-operation-code-serves-several-rest-apis.md) and [improvement-260](improvement-260-rest-api-describes-itself-completely-and-writes-its-catalog-file-at-build.md): the tool-layer and REST description lines that run next to this task.
- [`backlog/research/mcp-simplify/plan-human.md`](../research/mcp-simplify/plan-human.md): the web-chat section of the first research plan.
- [`.claude/rules/marketplace-mcp.md`](../../.claude/rules/marketplace-mcp.md), [`.claude/rules/marketplace-rest-api.md`](../../.claude/rules/marketplace-rest-api.md) and [`.claude/rules/marketplace-app.md`](../../.claude/rules/marketplace-app.md).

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
