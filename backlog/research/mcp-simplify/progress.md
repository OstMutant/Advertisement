# Progress: mcp-simplify

Purpose: one line per step of the planner, written with log-progress.sh and read with show-status.sh.

## 2026-11-15

- 12:38 [read] 0 sources (+0 new), choice unchanged: Read the brief, task 257, the MCP rules, ADR-092/078, docs/api-collections ADR-003 and the module code; 71 tools, 1515 lines in tools/, 1810 in main; REST operations carry summary+description but few parameter descriptions
- 12:39 [read] 4 sources (+4 new), choice unchanged: Read springdoc MCP docs and source: loopback HTTP with header forwarding works, but results lose status and paging headers, list query params and multipart are not handled; usable only behind a hand-written decorator
- 12:41 [read] 7 sources (+3 new), choice unchanged: Read Infobip openapi-mcp README and ToolHandler: forwards the key and supports prompts/resources/OAuth metadata, but drops response headers, so paging and etag shaping need code it cannot host; leaning toward an own generic tool registry built from the in-process OpenAPI
- 12:42 [read] 10 sources (+3 new), choice unchanged: Confirmed Spring AI registers programmatic tool specifications next to @McpTool and can add tools at runtime: an own generic registry fed by the live OpenAPI needs no new dependency
- 12:42 [read] 11 sources (+1 new), choice unchanged: Read the MCP authorization spec 2025-11-25: CIMD preferred, DCR optional, RFC 9728 metadata mandatory, token passthrough forbidden - a conflict with the module's forward-unchanged design, flagged early in notes
- 12:42 [read] 12 sources (+1 new), choice unchanged: Claude connectors: per-person sign-in needs OAuth (DCR or CIMD); a pasted header is an org-owner beta and not per person; lazy auth lets public reads work before sign-in
- 12:42 [read] 13 sources (+1 new), choice unchanged: Claude web: one pasted URL plus one OAuth consent is the path for a non-technical user, also on the Free plan
- 12:43 [read] 14 sources (+1 new), choice unchanged: ChatGPT: no API keys at all, OAuth (CIMD/DCR) or noauth only - confirms OAuth is the only per-person route for web chats
- 12:43 [read] 15 sources (+1 new), choice unchanged: ChatGPT developer mode: custom MCP server with OAuth/none/mixed, reads server instructions, prompts/resources not mentioned; plan limits for writes on Plus/Pro unverified
- 12:44 [read] 17 sources (+2 new), choice unchanged: Gemini consumer now has custom MCP apps (US/18+/personal/English), DCR or typed client credentials, no header route; so DCR is the one registration method all three web clients accept
- 12:44 [search] 19 sources (+2 new), choice unchanged: Server cards and well-known discovery are drafts with competing paths and no client reads them; the instruction page with the pasted address stays the realistic route
- 12:44 [read] 21 sources (+2 new), choice unchanged: Draft spec deprecates DCR while Gemini documents only DCR: the authorization server needs both; next check Spring Authorization Server support for RFC 7591 and CIMD
- 12:45 [read] 24 sources (+3 new), choice unchanged: Spring Security 7 has a DCR endpoint (opt-in) but no CIMD (open issue); refresh for public clients needs customization; api_key has no expiry or scope
- 12:46 [read] 25 sources (+1 new), choice unchanged: Recorded a best-practice conflict: Anthropic advises against 1:1 endpoint-wrapping tools, the brief requires names equal to operationId; highlighted for the person, generation keeps the 1:1 rule
- 12:48 [compare] 27 sources (+1 new), choice CHANGED: Leading choice set: an own tool registry built at startup from the live /v3/api-docs (arguments, names, annotations and result shape derived by rule, descriptions in one text table, multipart upload kept hand-written); springdoc MCP second (list-param bug, headers lost, new dependency)
- 12:50 [compare] 27 sources (+0 new), choice unchanged: Wrote the comparison of eight variants with line and place-count estimates; A (live OpenAPI registry) ranked first, A' snapshot variant as a decision for the person
- 12:50 [compare] 27 sources (+0 new), choice unchanged: Recorded the web-chat routes, the prompts/resources assessment and two more differences from the project (ADR-092 superseded in part; transport-level 401 gate for OAuth clients)
- 13:00 [draft] 27 sources (+0 new), choice unchanged: Wrote plan-human.md (8 options, ranking, web-chat routes per client, prompts/resources, 9 decisions) and plan-machine.md (part A steps A1-A8 with executors, part B outline after decisions); extraction script verified read-only: 70 tools, 172 parameters
- 13:00 [done] 27 sources (+0 new), choice unchanged: Plans written: plan-human.md and plan-machine.md complete; stop rule met (new sources no longer changed the choice)
