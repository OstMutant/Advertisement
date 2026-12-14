# improvement-260: The REST API describes itself completely and writes its catalog file during its own build

**Type:** improvement
**Module:** `marketplace-rest-api/src/main/java/org/ost/restapi/config/OpenApiConfig.java`, `marketplace-rest-api/src/main/java/org/ost/restapi/api/paging/PagedResponseBuilder.java`, the controllers in `marketplace-rest-api/src/main/java/org/ost/restapi/api/`, `marketplace-rest-api/pom.xml`
**Priority:** medium-high
**When:** the description work can start now; the way to write the catalog file during the build is proposed by the investigation of [improvement-259](improvement-259-generic-openapi-mcp-engine-no-per-operation-code-serves-several-rest-apis.md) (a small Spring context in the REST build, run as its own build step that skipping tests does not switch off); the user's confirmation of that proposal is still waiting. Supports [improvement-257](../completed/tasks/improvement-257-mcp-tool-layer-duplicates-the-rest-api-find-the-simplest-way-to-remove-it.md).

## Current state

- The REST API sends paging with the headers `X-Total-Count` and `Link` (the `Link` header is built from the request URI in `PagedResponseBuilder`).
- Items are protected by `ETag` and `If-Match`.
- The OpenAPI document is published live at `/v3/api-docs` through springdoc.
- No build step writes that document: checked on 2026-11-15, no test and no plugin does.
- Checked on 2026-11-15 (improvement-259): `If-Match` is declared on all 17 operations that read it; `ETag` on 6 of 8; `Link` on none of the 6 paged lists and `X-Total-Count` on none of 7; the 5 list filters appear as one object parameter; 16 writes have no success response in the document; 401 is declared nowhere. Parameter texts: 16 of 102; field texts: 0 of 199.
- The wording that helps an assistant today lives in the hand-written tool classes of `marketplace-mcp`, not in the REST API.

## Why change

- A generic engine (improvement-259) can build tools from the OpenAPI document only if the document states everything the engine needs: which operations are paged, which carry an ETag and require `If-Match`, and what each operation and parameter means.
- The descriptions must be true for any reader, so the REST API stays free of any mention of AI or MCP, and each module stays self-contained.

## Expected benefit

- The REST API's own document is complete and becomes the single source for names, parameters, types, headers and descriptions.
- The Swagger page becomes more useful for every reader, not only for the MCP side.
- The catalog file the MCP side reads is produced by the same build that owns the controllers.
- Measured by: the share of operations whose document entry declares the headers it uses (target: all of them), the number of operation and parameter descriptions written, and whether the build fails when the file cannot be produced.

## Approach

1. Declare the response headers `Link` and `X-Total-Count` on paged operations, `ETag` on item responses, and the request header `If-Match` on writes. Declare the shape of the error body once, in one place (a springdoc customizer), not per controller.
1a. The REST module owns the classes of the filters, the sign-up form and the request and response bodies, with the descriptions on their fields, and maps them strictly to and from the `platform-commons` types at the boundary; `platform-commons` gets no Swagger annotation (decisions 1 and 10 of improvement-259). Before this, a read-only step counts the classes and the fields; until then the size of this work is unknown.
2. Write complete descriptions for operations and parameters, true for any reader: what the operation does, who may call it, what a parameter means, where to find an id (for example "from listTaxons with type CATEGORY"), what a stale `If-Match` returns (HTTP 412), and where the page size comes from. Text that already sits in the tool classes and is true about the REST API moves here by a script. Text about the MCP result shape does not move; the MCP side derives it by rule. No word about AI, tools, agents or MCP.
3. A step of the REST build writes the catalog file (the name agreed with the MCP side, for example `api-catalog.json`) and places it in the module's jar. The proposed method, from the investigation of improvement-259, is a small Spring context in the REST build that asks for `/v3/api-docs` and writes the file, as its own build step that skipping tests does not switch off; it waits for the user's confirmation. A failed generation fails the build.
4. Tests: the file is created and lists every operation; every paged operation declares its headers; no description contains the words MCP, tool or agent.
5. Documentation: the module README and `.claude/rules/marketplace-rest-api.md` describe how the document is built, where the catalog file comes from and where it goes, and what to write when a REST operation is added.

Out of scope: any change of the REST response body or contract; the MCP-side code (improvement-259); the sign-in for web chats (improvement-257).

## Related

- [improvement-259](improvement-259-generic-openapi-mcp-engine-no-per-operation-code-serves-several-rest-apis.md): the investigation that proposes how the catalog file is produced; its execution plan holds the steps of this task (1-6).
- [improvement-257](../completed/tasks/improvement-257-mcp-tool-layer-duplicates-the-rest-api-find-the-simplest-way-to-remove-it.md): the parent task; the web-chat sign-in and the model measurement stay there.
- [`backlog/research/mcp-simplify/plan-human.md`](../research/mcp-simplify/plan-human.md): the earlier research plan.
- [`.claude/rules/marketplace-rest-api.md`](../../.claude/rules/marketplace-rest-api.md).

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
