# Brief: mcp-simplify

Purpose: what the planner is asked to find out and plan; written by the main thread, read by the planner.

## Goal

Find the simplest way to remove the duplication between the marketplace REST API and the MCP tool layer that wraps it, and plan its introduction. "Simplest" is measured by what gets removed: lines of tool code, and the places that must change by hand when a REST operation changes. Every option is judged from the point of view of simplification, not of protection: a check that only detects drift does not remove the duplication and is a fallback, never the answer.

A second goal of the same research: the product wants non-technical visitors to connect their own web chat assistant (Claude, ChatGPT or Gemini in a browser) to the site's MCP endpoint through an instruction or ready prompt published on the site, so that the assistant fills the catalogue on their behalf instead of the person typing it in. Find the lowest-friction way for such a client to connect and sign in, and what that costs compared with the current static API key.

## Task

[improvement-257](../../completed/tasks/improvement-257-mcp-tool-layer-duplicates-the-rest-api-find-the-simplest-way-to-remove-it.md) line A (the MCP part). Line B of that task (measuring model tiers) is not for the planner.

## Context

The project is a Java 25 / Spring Boot 4.1.2 marketplace (modules in the root `pom.xml`). The REST API (`marketplace-rest-api`, package `org.ost.restapi`) publishes its OpenAPI document live at `/v3/api-docs` through springdoc-openapi. The MCP server is the separate module `marketplace-mcp` (package `org.ost.mcp`), built on Spring AI's servlet MCP starter (annotation style `@McpTool` / `@McpToolParam`, Streamable HTTP, endpoint `/mcp`).

How the module is built today:
- 71 tools in 12 classes under `marketplace-mcp/src/main/java/org/ost/mcp/tools/`, about 1800 lines in the module. Each tool is a hand-written wrapper: its name equals the REST `operationId`; an agent-facing description; a parameter list with a description per parameter; one call to the REST API through `RestApiClient` (`marketplace-mcp/src/main/java/org/ost/mcp/rest/`), which sends the CALLER's own bearer API key read off the current request, never a shared key; and result shaping in `ToolResults`.
- Result shaping: list results become `{items, totalCount, page, hasMore, nextPage}` from the paging response headers; a single item carries its `etag`; a write returns status plus the item; a REST 401, 412 or 429 reaches the agent as a readable tool error. A write with optimistic locking takes an `etag` argument and sends it as `If-Match`.
- The module depends on no project module (no `platform-commons`, no orchestrator, no starter, no Vaadin); an ArchUnit test in the module enforces this. It reaches the REST API over HTTP at `marketplace.mcp.rest-base-url`. It has its own stateless security chain for `/mcp` with an `Origin` check.
- Example of one tool to read: `AdvertisementTools.updateAdvertisement` and `patchAdvertisement` in `AdvertisementTools.java`.

The decision record "The MCP server is a separate module with no project dependencies that wraps the REST API over HTTP" (in `marketplace-app/DECISIONS.md`) rejected these alternatives, with these reasons: tools generated from the OpenAPI specification (no generator reads springdoc output specifically, and generated tools cannot carry the paging and error shaping an agent needs); a module on top of `marketplace-orchestrator` (repeats authorization and rate limiting that the REST API already enforces, and ties the agent channel to internal services instead of the public contract); running the module as a separate service (a second deployable for no gain). Its recorded consequence is that a REST contract change is an MCP change.

Drift already seen between the REST API and the tool descriptions: five descriptions had two sentences glued without a space (fixed); and descriptions state REST behaviour nobody verified (what `deleteUser` cascades, the feedback edit window, which 401 an API-key call returns).

A quick read-only check on 2026-11-15, estimates not measured, parts UNVERIFIED (verify them, do not trust them): springdoc has an MCP module (`springdoc-openapi-starter-webmvc-mcp` 3.2.0, released 2026-10-24) that scans controllers rather than the OpenAPI document, with tool names in snake_case of the operationId; whether it calls over HTTP, forwards the caller's key and maps errors is unknown. Infobip `openapi-mcp` (MIT, Spring Boot 4.1 and Spring AI 2.0; 1.1.1 released 2026-11-09, so under two weeks old, 1.1.0 from 2026-10-14) reads a live OpenAPI URL and forwards the inbound `Authorization` header and can use the `operationId` as the tool name; its README does not cover `If-Match` from a tool argument, 429/412 mapping or list reshaping, or coexistence with `@McpTool`. Spring AI's own documentation has no OpenAPI or REST-to-tool support. A hybrid (generate name, parameters, types and required flags from the OpenAPI at startup through Spring AI's programmatic tool registration, keep descriptions and result shaping in a small table) was estimated to remove only 15 to 25 percent of the lines. A contract test comparing every tool with `/v3/api-docs` was estimated at 100 to 200 lines.

Product intent (stated by the user on 2026-11-15): publish on the site recommendations and ready prompts for web-chat users so that AI assistants fill the database directly from their chats, because there is no reason for people to fill forms by hand. Web-chat clients run in the vendor's cloud: the server must be reachable from the internet over HTTPS, and such clients expect OAuth (with dynamic client registration) for a remote MCP server; this module accepts only a static bearer API key in a header, which suits Claude Code and scripts. Whether the web clients accept a custom header as a fallback is UNVERIFIED. Support of a custom MCP connector in the consumer Gemini web app is UNVERIFIED (only an enterprise connector registered by an administrator was found). The module may already serve a bundled MCP page (the module's decision record mentions it): check what it holds.

How a list reaches the user: a tool such as `listAdvertisements` returns data (`{items, totalCount, page, returned, hasMore, nextPage}`) and the assistant itself renders it as chat text, a list or a table; the site shows no interface there. The site's filters (title text, `categoryIds`, `cityTaxonId`, `adKinds`, `sort`, `locale`, `page`) are already tool parameters, but categories and cities are filtered by number, so the assistant first calls `listTaxons` and then the list tool. The module offers 71 tools and no MCP prompts and no MCP resources (checked on 2026-11-15).

## Where to look in the project

`marketplace-mcp/` (all of `src/main`, and `src/test` for what the tests pin: `ToolNamesTest`, the cross-module `McpEndToEndTest` in `integration-tests/src/test/java/org/ost/integrationtests/level3/mcp/`), `marketplace-rest-api/src/main/java/org/ost/restapi/api/` (the controllers), `.claude/rules/marketplace-mcp.md` and `.claude/rules/marketplace-rest-api.md`, `marketplace-app/DECISIONS.md` (the MCP record and neighbours), `docs/api-collections/DECISIONS.md` (cross-listed MCP decisions), `marketplace-mcp/pom.xml`, `marketplace-rest-api/pom.xml`.

## Completion criterion

A comparison table of options, each with: what it removes (lines, places to change per REST change), the cost of the first implementation and of upkeep, the risks, and how each of the requirements below is met or what hand-written code remains; a ranking by simplification; for the top option a concrete plan with steps, the executor model per step and an estimated cost; the evidence for every claim (links, versions, dates, `UNVERIFIED` where it could not be checked). For web-chat clients also a table of connection routes per client with the effort for the user and for the site, and a recommendation.

Requirements every option must meet: the caller's own API key is forwarded (no shared service key); the etag from a tool argument is sent as `If-Match`; the paging result shape stays; 401, 412 and 429 reach the agent as readable errors; tool names equal the REST `operationId`; no dependency on project modules unless the research states the cost and the benefit of changing that.

Requirements for web-chat access, separate from the above: a non-technical user can connect without copying a key by hand; the credential reaches only that user's own content; the site can publish the instruction or prompt that makes the assistant fill the catalogue.

## Decisions already taken

- The agent channel stays an MCP server over HTTP with the caller's own key; the REST contract is not changed for the sake of the MCP layer.
- The goal is simplification; a drift-detecting contract test is a fallback and is described only as such.
- Search for options in these directions and for any other the research finds: (1) not going through REST at all (calling the services in process) and whether the earlier rejections still hold, since the requirements may have changed; (2) anything standard that avoids the duplication (the springdoc MCP module, Infobip `openapi-mcp`, Spring AI features, others); (3) regeneration instead of checking: a script or build step that regenerates the tool code or the tool metadata from the OpenAPI document, descriptions and result shaping kept in one small hand-written table, with its cost; (4) every other option. (5) web-chat access: the ways a web assistant can connect and sign in (OAuth with a login and consent screen on the site and dynamic client registration; a key pasted by the user; a custom header; a hosted instruction page with ready prompts), per client (Claude web, ChatGPT, Gemini), with the effort for the user and for the site, the cost and the risks of each; and the safety of letting assistants write (the credential limited to that user's own content, rate limits, moderation of what assistants create, prompt injection, abuse). Also auto-discovery from the site address alone: a server card under /.well-known (the draft standard for MCP server cards; the path name still differs between sources), a domain-level AI catalog, a DNS TXT record draft, an instruction page; which of these the web clients (Claude web, ChatGPT, Gemini) actually read to add a connector without the user typing the address is UNVERIFIED; adding a connector is a user-approved action in the client, so one pasted address plus one consent is the realistic limit to compare every route against. Also assess MCP prompts (named templates with parameters that the user starts) and MCP resources (data a client can read, for example a list of categories and cities) as carriers of the site's filters and of the creation checklists (required fields, validation limits, what to ask, how to read a 400 and retry): what they can do, what each client (Claude Code, Claude web and desktop, ChatGPT, Gemini) actually does with them (UNVERIFIED for the web clients), the cost of keeping them next to the REST API, and a fallback of the same text published as an instruction page. A small pilot is filed as its own task (improvement-258); this research only assesses it and must not plan the pilot. Always look toward simplification.
- Web searches stay generic: no project name, no user data, no e-mail address in any request.

## What the planner may decide

Nothing beyond the goal. A conflict with best practice or with the project's practice is highlighted for the user, not decided. The ranking is a recommendation.

## Available executor models

haiku, sonnet, opus
