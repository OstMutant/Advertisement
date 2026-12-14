# improvement-258: Pilot MCP prompts and resources that carry the site's filters and the creation checklists

**Type:** improvement (a pilot: add MCP prompts and one resource, measure them against plain tool calls, keep only what the measurement supports)
**Module:** `marketplace-mcp/src/main/java/org/ost/mcp/` (prompts, resource, guard test), `marketplace-rest-api` (read only: the endpoints the resource reads)
**Priority:** low
**When:** independent, no blockers. It follows [improvement-257](../completed/tasks/improvement-257-mcp-tool-layer-duplicates-the-rest-api-find-the-simplest-way-to-remove-it.md) in spirit (the MCP layer must not get heavier) and does not wait for it; the connection route for web chats is decided there.

## Current state

- The MCP module offers 71 tools and no prompts and no resources (checked on 2026-11-15).
- A list tool such as `listAdvertisements` takes the site's filters as parameters (`title`, `categoryIds`, `cityTaxonId`, `adKinds`, `sort`, `locale`, `page`) and returns `{items, totalCount, page, returned, hasMore, nextPage}`. The assistant renders the list itself as chat text.
- Categories and cities are filtered by number, so the assistant first calls `listTaxons` to find the numbers, then the list tool: two or three calls, and a risk that it picks the wrong number.
- The creation tools (`createProviderProfile`, `createAdvertisement`) report missing or invalid fields only after the call, as an HTTP 400 turned into a readable tool error.
- MCP also defines prompts (named templates with parameters that the user starts) and resources (data the client can read, such as a list of categories and cities). Spring AI's MCP server supports both through annotations. Client support differs; web chat clients are UNVERIFIED.

## Why change

- Filters by number cost extra calls and errors.
- The assistant has to guess the order of steps.
- Validation rules for creation are discovered only by failing.
- The site wants to publish ready instructions for web chat users, and the same text can serve as a prompt.

## Expected benefit

- Fewer tool calls and fewer wrong filters for the two usual flows: find advertisements by city, category and kind; create a provider profile or an advertisement.
- A single source for the instruction text that the site can also publish as a page.
- A measured answer whether prompts and resources are worth keeping.

Measured by tool calls per scenario, success rate of the first attempt, and tokens per scenario, with and without the prompt.

## Approach

A pilot; keep only what the measurement supports.

1. Add three prompts in `marketplace-mcp`:
   - find advertisements (parameters `city`, `category`, `kind`): the text names the tools and the order: resolve numbers with `listTaxons`, call the list tool with the filters, present title, category, city and a contact hint, continue with `nextPage`;
   - create a provider profile: a checklist of required fields and validation limits, what to ask the user, how to read a 400 and retry;
   - create an advertisement: the same, plus the kinds and the media tools.
   One text file per prompt, kept in one place. The prompts mention tool names only and carry no REST logic.
2. Add one resource that lists categories and cities, so the assistant need not call `listTaxons` every time. Decide whether it is read through the REST API with a short cache.
3. A cheap guard: a test that every tool name mentioned in a prompt exists in the tool set.
4. Find out what each client does with prompts and resources: Claude Code (as slash commands), Claude web and desktop, ChatGPT, Gemini (all but the first UNVERIFIED). Where a client ignores them, publish the same text as an instruction page on the site for the user to paste.
5. Measure the two scenarios with and without the prompt on at least one client, and decide: keep, drop, or keep only the checklists. Measure on Claude Code against a local app first (see Testing locally); web clients are measured only after improvement-257 decides the connection route.

Do not grow the tool set. Tools stay the only thing that touches the REST API.

## Decision carried over from the first research: which actions the assistant sees

Working direction recorded on 2026-11-15, not yet confirmed by the user and corrected as the pilot goes on. Today there are 71 small actions (find, create, change, delete, lists of categories and cities). For "create an advertisement: plumber in Lviv" the assistant finds the category number, finds the city number, then creates the advertisement with those numbers; the prompts of this pilot tell it the order. Start with the small actions and the prompts, measure how many steps and mistakes assistants make, and add a larger "do everything in one step" action only where they really get lost. Each such action is written by hand and duplicates logic, so it must earn its place; if one is needed, it becomes its own task and is taken into account by [improvement-259](improvement-259-generic-openapi-mcp-engine-no-per-operation-code-serves-several-rest-apis.md), because an engine with no code per operation does not produce it.

## Testing locally

What can be tried on a developer machine (checked on 2026-11-15):
- The repository's `.mcp.json` registers the `marketplace` MCP server at `http://localhost:8081/mcp` with a bearer API key header, so Claude Code connects to a locally running app and shows its tools as `mcp__marketplace__*`. Start the app on port 8081 (for example `bash scripts/deploy-and-run.sh --dev-tools`) and the whole pilot can be driven from Claude Code: the three prompts as slash commands, the resource, the two scenarios with and without a prompt, and one validation error with a retry.
- Without any AI client: the developer page `mcp.html` (served with `--dev-tools`), the MCP Postman collection and `McpEndToEndTest` (level 3 of `integration-tests`) exercise the server; the official MCP Inspector (`npx @modelcontextprotocol/inspector`, a separate tool, not part of the project) lists tools, prompts and resources and calls them by hand.
- Web chat assistants (Claude web, ChatGPT, Gemini) cannot be tried locally: they run in the vendor's cloud and cannot reach `localhost`. They need a public HTTPS address (a tunnel to the local app exposes the developer instance) and a sign-in route the web chat accepts (OAuth; the module accepts only a static bearer key). That part waits for the result of improvement-257.

## Related

- [improvement-257](../completed/tasks/improvement-257-mcp-tool-layer-duplicates-the-rest-api-find-the-simplest-way-to-remove-it.md): simplification of the MCP tool layer and the web-chat access route.
- Decision record "The MCP server is a separate module with no project dependencies that wraps the REST API over HTTP" in [`marketplace-app/DECISIONS.md`](../../marketplace-app/DECISIONS.md).
- [`.claude/rules/marketplace-mcp.md`](../../.claude/rules/marketplace-mcp.md).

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
