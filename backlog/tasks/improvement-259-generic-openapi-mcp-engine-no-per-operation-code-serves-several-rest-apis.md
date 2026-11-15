# improvement-259: Generic OpenAPI-driven MCP engine with no per-operation code, able to serve several REST APIs

**Type:** improvement (investigation done, plan ready; implementation waits for the user's decisions)
**Module:** `marketplace-mcp/src/main/java/org/ost/mcp/`, `marketplace-rest-api/src/main/java/org/ost/restapi/` (the OpenAPI declaration in `config/`, the paging headers in `api/paging/`), `marketplace-rest-api/pom.xml`, `marketplace-mcp/pom.xml`, `marketplace-app/pom.xml`
**Priority:** medium-high
**When:** the investigation is done and the plan is ready; implementation waits for the decisions below. The REST part (improvement-260, steps 1-6 of the execution plan) comes first, then the MCP part (steps 7-16). The sign-in task (improvement-261) is independent. It refines line A of [improvement-257](../completed/tasks/improvement-257-mcp-tool-layer-duplicates-the-rest-api-find-the-simplest-way-to-remove-it.md) (the web-chat sign-in and the model measurement stay in improvement-257) and builds on the earlier research plan in [`backlog/research/mcp-simplify/plan-human.md`](../research/mcp-simplify/plan-human.md).

## Current state

- The MCP module has 71 hand-written tools in 12 classes, about 1810 lines of Java.
- Each tool repeats the REST operation's name, its parameters and their types, and carries wording written for agents.
- The MCP module depends on no project module and calls the REST API over HTTP at the configurable `marketplace.mcp.rest-base-url`.
- The REST API already declares paging by standard means. `PagedResponseBuilder` (in `marketplace-rest-api`) sends `X-Total-Count` and, when applicable, a `Link` header (RFC 8288) built from the request URI. Items are protected by `ETag` and `If-Match`.
- The MCP tool turns those headers into `{items, totalCount, page, returned, hasMore, nextPage}`.
- The REST API publishes its OpenAPI document at `/v3/api-docs` through springdoc. No build step produces that document today: checked on 2026-11-15, no test and no plugin writes it.
- The first research (`backlog/research/mcp-simplify/`) compared options. It found that springdoc's MCP module and Infobip's `openapi-mcp` drop the paging and ETag headers. It recommended building the tool list from the OpenAPI document with generic code.

## Why change

- The name, parameters, types and required flags of an operation exist twice: once in the controller and once in the tool.
- Every REST change needs a manual MCP change, and the wording drifts from the real behaviour.
- The same engine could serve other REST APIs, but only if it knew nothing about this site.

## Expected benefit

- A REST change reaches the agents without an MCP change.
- Far less hand-written code in the MCP module.
- One engine that can run as several MCP processes, each serving one REST API.
- Measured by: lines of tool code, places to change per REST operation, and the number of REST APIs one engine serves.

## Plan

Goal: replace the 71 hand-written MCP tools with one generic engine. The engine builds its tool list from the REST API's own OpenAPI document, with no code per operation, and can run as several separate MCP processes, one per REST API. The research ran on 2026-11-15 (`backlog/research/mcp-generic-engine/`, removed after this plan was filed); everything not checked is marked UNVERIFIED.

### Decisions already taken (2026-11-15)

- Each module is for itself. The REST module knows nothing about AI or MCP. The MCP module depends on no project module, neither in code nor in its `pom.xml`.
- Wording lives in the REST descriptions, written to be true for any reader. The MCP side adds only sentences derived by a rule (result shape, safety hints from the HTTP method). No MCP-side wording file, no list of exceptions.
- The engine is API-agnostic: description source, REST base address, caller-key header and tool-name prefix are settings.
- Paging, ETag and errors follow the standard mechanisms the REST API already uses. A change of a REST response body needs the user's approval.
- A missing catalog never crashes the application: it logs the file name and the remedy, and an agent sees "catalog unavailable".
- The documentation describes how the system works.

### The problem this solves

- Each REST operation is written twice: once in a controller, once as a tool (12 classes, 1515 lines of tool code, 1810 lines in the module, about 2900 lines of tests for single tools).
- A new REST operation means 5 changes by hand. The wording in the tools drifts away from the API.
- The tool layer only works for this site. It cannot serve a second REST API.

### Answers to the seven questions

All measurements were made on 2026-11-15 against the OpenAPI document served by the running application (started 2026-11-14; the REST controller signatures have not changed since). Scripts ran read-only in a temporary folder.

**1. Does the document declare the headers?** Partly.
- `If-Match`: declared on all 17 operations that read it. Nothing to do.
- `ETag`: declared on 6 reads. Two writes also send it (`updateUser`, `restoreUserFromSnapshot`) but do not declare it.
- `Link` and `X-Total-Count`: declared on no operation. The 6 paged lists send both, and `listTaxons` sends `X-Total-Count`.
- Three more defects: the 5 list filters appear as one object parameter named `filter`, not as the separate fields the server reads; 16 writes have no success response in the document, because their extra "429" note pushes it out; "401" is declared nowhere.
- One place can fix most of it: a springdoc customizer in the REST module (the class exists in the installed springdoc 3.2.0). The rule "a GET with a `page` parameter is paged" matches exactly the 6 paged operations, so the customizer can add `Link` and `X-Total-Count`. It can also add 401 and 429 centrally. The flattened filters need `@ParameterObject` on the 5 filter parameters.
- `ETag` cannot follow a safe rule ("has a version field" would also mark 7 history reads that send no ETag), so it stays declared on each method as today: 2 more lines.
- None of this mentions AI.

**2. How is the document produced in the build, without a database or the whole application?**

| Way | Starts the app / needs a database | Speed | Verdict |
|---|---|---|---|
| springdoc Maven plugin | yes / yes | app start-up (tens of seconds), plus a database | Excluded by the brief; the maintainers refuse a mode without starting the app |
| kbuntrock plugin 1.35.0 | no / no | fast (part of compilation) | Rejected: another generator, writes OpenAPI 3.0.3 (the live one is 3.1.0), cannot declare response headers, ignores the springdoc customizer |
| **A small Spring context in the REST build** (controllers + springdoc + the REST OpenAPI settings, the services replaced by stand-ins) that asks for `/v3/api-docs` and writes the file into the REST jar | no / no | estimated 4-8 s (UNVERIFIED; similar context tests take 3-4 s) | **Proposed**: same generator and same customizer as production, so the file should equal the live document |
| A copy saved in the repository by a script | no / no | none in the build | Becomes out of date until someone reruns the script |
| Read the live address when the MCP side starts | - | none in the build | Kept as the fallback setting |

- A catch in the project's own build: the deploy build runs `mvnw package -DskipTests`, so a file written by an ordinary test would be missing from the deployed jar. The file step must be a separate build step that "skip tests" does not switch off (a value set directly in the build file wins over the command-line switch; to be confirmed by building once with `-DskipTests`). The other way is to let the deployed application read the live address. This is decision 2.
- `springdoc-openapi-javadoc` (descriptions from Javadoc into the springdoc document) has had no release since 12 March 2024; support of springdoc 3 is not confirmed. Not used by the plan.

**3. How does the generic handler shape answers, and how many tools change?**
- The rules are taken from the document:
  - a write gives `{status, item, location, etag}`;
  - a read that declares `Link` gives `{items, totalCount, page, returned, hasMore, nextPage}`: `hasMore` means a `next` link exists, and `nextPage` is the page number inside that link;
  - a read of a list gives `{items, totalCount}`;
  - a read that declares `ETag` gives `{item, etag}`;
  - a text read gives `{status, body}`;
  - any other read returns the object as it is;
  - an error gives the same readable texts as today.
- Arguments: the `If-Match` header becomes `etag`, a merge-patch body becomes `patch`, and every other body field becomes its own argument. A file field becomes a list of `{fileName, contentType, contentBase64}`, so the photo upload needs no hand-written tool either.
- Measured against today's 71 tools, once the REST fixes of question 1 are in:
  - 69 keep exactly the same argument names and required flags. `listAdvertisements` and `listProviderProfiles` gain 4 optional date filters that the API already accepts.
  - Result shape changes on 2 tools: `getMySettings` returns `item` instead of `settings`, and `getProviderProfileContactViews` returns `{items, totalCount}` instead of a bare list (a correction: the MCP standard says a structured result is an object).
  - Safety hints change on 10 POST tools: 7 restores and 2 approvals lose "idempotent", and 2 "confirm violation" tools lose "destructive" and "idempotent". These hints now come from the HTTP method.
  - In total, 14 tools show a change beyond the wording. The wording changes on all 70, because it now comes from the REST descriptions.
  - Without the REST fixes, 6 paged lists would lose their paging fields. That is why the REST part comes first.

**4. Packaging for several REST APIs.**
- The engine reads four settings: where the description is (a classpath file, a file or an address), the REST base address, the name of the header that carries the caller's key, and a tool-name prefix.
- Inside this site nothing changes: the engine stays inside the main application and reads the file from the REST jar.
- For another API, the same module can also be built as a runnable jar (a supported Spring Boot packaging option), started once per API with its own settings. A separate small module is the other way. Decision 3.
- Tool names: inside one process, names come from the operation ids, which OpenAPI makes unique; the prefix keeps them apart for clients that merge several servers. A name the MCP standard does not allow stops the loading of that operation with a clear log line.
- The module's architecture rule stays. The runnable entry point lives in its own package, and the rule is extended to cover it.

**5. What the REST descriptions must say, and how the text moves.**
- Today the tools carry 70 descriptions (287 sentences) and 172 parameter texts (90 different ones). The live document has 16 of 102 parameter texts and 0 of 199 field texts.
- 67 of the tool sentences only describe the MCP result and are dropped, because the engine adds them by rule. 2 sentences mention an agent or a tool and must be reworded.
- The rest must say, true for any reader: what the operation does; who may call it; what each error means (403, 404, 409, 412); where an id comes from ("as listed by listTaxons"; the developer MCP page relies on the words "listed by" and "for example"); formats and allowed values.
- Of the 172 parameter texts, 141 land in REST-owned code. 31 belong to classes in the shared kernel (`platform-commons`: the five list filters and the sign-up form). This is decision 1.
- A tested script lists, for every operation, the current REST text next to the tool text and where it belongs. An editor then writes the annotations controller by controller. Rewriting the Java files directly with a script was judged too fragile.

**6. Documentation and decision records.**
- MCP module rules file and README: where the description comes from, how the file is made and read, what happens when it is missing, and what to do when a REST operation is added (nothing in MCP; only the REST descriptions and the MCP Postman flow).
- REST module rules file and README: the customizer, the file step and how to write descriptions.
- The module list in `CLAUDE.md` gets a new line for the MCP module, and the architecture map is checked.
- The MCP Postman flow changes one check (`settings` becomes `item`).
- Decision record "The MCP server is a separate module ...": two of its rejected options become the decision ("tools generated from the OpenAPI document" and "run as a separate service"), and its consequence "a REST change is an MCP change" reverses. It is changed through `/record-decision`.
- A new record covers how the REST API declares its headers and writes its file.

**7. The plan** is below, compared with option A of the first research.

### The means needed

- The REST module: one customizer, `@ParameterObject` on 5 parameters, 2 `ETag` declarations, the file step, and the descriptions (about 70 operation texts and 170 parameter texts).
- The MCP module: about four new classes in place of 12 tool classes. No new library is needed: Spring AI 2.0.2 can add tools at runtime.
- One line in the main application's settings: where the file is.

### What the result will look like

- When the application starts, the MCP side reads the REST API's description from the file inside the REST jar, or from the address set in the settings, and offers one tool per operation, named after the operation.
- If the file is missing, the application still starts. The log names the file and what to do, and an agent sees "catalog unavailable".
- A new REST operation appears as a tool with no MCP change. The places to change by hand go from 5 to 2: the controller with its descriptions, and the MCP Postman flow.
- Lines in the MCP module: 1810 now, about 900 after (estimate, UNVERIFIED). Tests: about 3840 now, about 1100 after (estimate).
- The Swagger page becomes more useful for every reader.

### Steps in plain words, in order

1. **Make the REST build write its description file.** Without this, the engine has nothing to read in the deployed application. This comes first, so the file can be compared with today's live document.
2. **Fix the description in one place.** Declare the paging headers, 401 and 429, keep every success response, and show the filters as separate fields.
3. **List the wording to move.** A script prints, per operation, today's REST text next to the tool text. Mechanical and cheap.
4. **Write the REST descriptions**, controller by controller, true for any reader. The largest step; it needs judgment.
5. **Add REST tests**: the file exists and lists every operation, every paged operation declares its headers, every input has a description, no description names MCP, tools or agents.
6. **Update the REST documentation.**
7. **Make the engine's settings API-agnostic**: description source, base address, key header, name prefix.
8. **Build the engine**: read the description, build the tools by rule, call the API, shape the answers, handle a missing file.
9. **Test the engine** on a small, made-up description that covers every rule.
10. **Remove the 12 tool classes and their tests**: about 1500 lines of code and 2900 of tests.
11. **Point the main application at the file**: one settings line.
12. **Update the MCP Postman flow** for the one changed result key.
13. **Add the runnable packaging** for other APIs (if decision 3 says so).
14. **Update the MCP documentation**, the module list and the architecture map.
15. **Record the decisions** with `/record-decision`.
16. **Check everything and measure**: the full test suite, the Postman flows, the file compared with the live document, the line counts and the build time added.

### Compared with option A of the first research

| | Option A (first research) | This plan |
|---|---|---|
| Where the tool list comes from | the live document, read at start-up; start-up fails if it cannot be read | a file written by the REST build; the live address is the fallback; never crashes |
| Where the agent wording lives | a text file in the MCP module, with 13 override lines | the REST descriptions, true for any reader; no override lines |
| Hand-written tools left | 1 (photo upload) | 0 (upload by rule) |
| Serves other REST APIs | no | yes, by settings, as separate processes |
| REST changes needed | none | header declarations, flattened filters, success responses, descriptions |
| Visible changes for agents | kept small through overrides | 14 tools (measured) plus new wording |
| Effort | about 1 day | about 3-4 days, most of it the REST wording |

### Cost

Estimates, not measurements. The tokens cover the whole step list. INCOMPLETE: they do not include the REST-owned request and response classes with their mapping (decisions 1 and 10); step 0 counts them and the figures are corrected after it.

| Work | Effort | Tokens with the planned mix (Sonnet for code and wording, Haiku for 4 mechanical steps, main thread for the decision records) | All on Opus | All on Haiku |
|---|---|---|---|---|
| REST part (steps 1-6) | 1.5-2 days | 2.0-3.0 million | about the same tokens at the highest price | Not advised: steps 1, 2 and 4 need judgment |
| MCP part (steps 7-16) | 1.5-2 days | 2.0-3.5 million | the same | Not advised: step 8 needs judgment on edge cases |
| Total | 3-4 days | 4-6.5 million | 4-6.5 million at the highest price | - |

After the change, a new operation needs only its REST descriptions and its Postman flow. The engine changes only when the REST API introduces a new kind of answer.

### Risks

- The small Spring context may need more stand-ins than counted (about 22 service types). The step proves it works before anything relies on it.
- The file and the live document could differ if the generation context misses a setting. The final check compares them, and the end-to-end test checks the tool names against the live document.
- If someone builds with `-Dmaven.test.skip=true`, which also skips compiling the tests, there is no file. The engine then reports "catalog unavailable" and the log says what to do.
- Flattening the filters may also flatten another parameter type (springdoc flattens any complex non-body parameter it is told to). `@ParameterObject` on the 5 parameters only, and comparing the documents, guards this.
- The 14 visible changes may confuse an agent that learned the old shape or hints. They are listed above.
- The REST wording step changes the published Swagger text, not the contract.

### Where the project's practice differs from best practice

1. **Shared-kernel classes carrying documentation text.** 31 parameter texts describe fields of `platform-commons` classes. That module has JSON and validation annotations but no Swagger annotations. Options: add the Swagger annotations library there; fill these descriptions from the REST customizer by parameter name; REST-owned copies of the filter classes. Decision 1.
2. **Tests are skipped in the deploy build.** Generating the description inside a test is the usual way found on the web, but the project builds the deployed jar with tests skipped. Decision 2.
3. **"Declare once" versus the ETag reality.** Paging, 401 and 429 fit a rule, but `ETag` does not, so it stays declared on each method, the project's current style. Decision 5.
4. **The accepted decision record** "The MCP server is a separate module ..." rejects generating tools from the OpenAPI document and running as a separate service. The brief takes both on, so the record changes. Decision 7.
5. **Site names on an API-agnostic engine.** The module is called `marketplace-mcp` and its settings start with `marketplace.mcp`; these settings are set in no settings file today (defaults only), so a rename would be cheap. The plan keeps the names. Decision 8.
6. **The REST rules file mentions MCP tool names** as a reason for stable operation ids. The plan rewords it to "generated clients and other consumers" (part of the REST documentation step).

## Decisions waiting for the user

Decisions 1 and 10 are closed by the user (2026-11-15). The others follow from the project's rules and are confirmed by the user when work starts.

1. **Where the 31 texts of `platform-commons` fields live.** CLOSED by the user (2026-11-15).
   - Decision: the REST module owns its request classes (the five list filters and the sign-up form) with the descriptions on their fields, and maps each strictly into the matching `platform-commons` type at the boundary. No Swagger annotation is added to `platform-commons`.
   - Reason: the shared kernel must not know about the REST documentation channel; the public REST contract and the internal kernel types change independently. The mapping is the layer between them, not duplication.
   - Options not taken: Swagger annotations in `platform-commons`; descriptions filled by the customizer by parameter name (the text sits apart from the field and is lost silently when a field is renamed).
2. **How the deployed jar gets its file.**
   - Options: a separate build step that "skip tests" does not switch off; or the deployed application reads the live address and the file is used only in normal builds.
   - Researcher's proposal: the separate build step.
   - Quality review (2026-11-15, proposal, not yet confirmed by the user): A separate build step that skipping tests does not switch off; reading the live address as the main way would make the MCP side depend on a running REST API, against the decoupling agreed.
3. **Packaging for other APIs.**
   - Options: the same module also builds a runnable jar; a separate thin module; nothing until a second API exists (the settings are ready either way).
   - Researcher's proposal: the same module also builds a runnable jar.
   - Quality review (2026-11-15, proposal, not yet confirmed by the user): Nothing until a second API exists: the settings already make several processes possible, and a runnable jar or a separate module now would be speculative.
4. **How an agent learns "catalog unavailable".**
   - Options: one placeholder tool with that message; or the server's instructions text (not shown by every client).
   - Researcher's proposal: the placeholder tool.
   - Quality review (2026-11-15, proposal, not yet confirmed by the user): A placeholder tool with the message: it works in every client, while instructions text is not shown by every client; a missing catalog must not crash.
5. **ETag declarations.**
   - Options: on each method as today (2 more); or a small marker the customizer reads.
   - Researcher's proposal: on each method.
   - Quality review (2026-11-15, proposal, not yet confirmed by the user): On each method: a marker rule would be a rule with exceptions, and two lines are plainer.
6. **The 429 note that hides success responses.**
   - Options: declare 429 once in the customizer and remove the 33 per-method notes; or add an explicit success response on each of the 16 methods.
   - Researcher's proposal: declare 429 once and remove the 33 notes.
   - Quality review (2026-11-15, proposal, not yet confirmed by the user): Declare 429 once in the customizer and remove the 33 notes: this fixes the cause (the notes push out the success response); explicit success responses on 16 methods would treat the symptom.
7. **The MCP decision record.**
   - Options: change it in place with a history line (its core, a separate module with no dependencies over HTTP, still holds); or write a new record that supersedes it.
   - Researcher's proposal: change it in place.
   - Quality review (2026-11-15, proposal, not yet confirmed by the user): Change the record in place with a History line: its core (a separate module with no project dependencies over HTTP) still holds, and the record policy (`.claude/rules/adr.md`) says a partly replaced mechanism is changed in place, not superseded.
8. **Module and setting names.**
   - Options: keep `marketplace-mcp` and `marketplace.mcp`; or rename them to neutral names now.
   - Researcher's proposal: keep the names.
   - Quality review (2026-11-15, proposal, not yet confirmed by the user): Keep the names until the engine is separated into its own module (decision 3): no consumer of the rename exists before that.
9. **Accept the 14 measured changes** (2 result shapes, 10 safety hints, 2 tools with new optional filters).
   - Options: accept; or keep individual tools unchanged through special cases (against the agreed "no exceptions" rule).
   - Researcher's proposal: accept (the brief accepts them after measurement; this confirms it).
   - Quality review (2026-11-15, proposal, not yet confirmed by the user): Accept: the two result shapes (object required by the MCP standard), the date filters and the safety hints follow the HTTP method; check before implementing that the two "confirm violation" tools are moderator operations that the assistant's pass never reaches (improvement-261 allows only the person's own content), so losing the "destructive" hint there changes nothing for assistants.

10. **Request and response bodies.** CLOSED by the user (2026-11-15), by the same principle as decision 1.
    - Decision: the REST module owns the classes of the bodies it accepts and returns, with their field descriptions, and maps them strictly to and from the `platform-commons` types. Today the REST module has no such classes of its own and 15 of its files import `org.ost.platform` types directly; the live document describes 0 of 199 body fields.
    - Not measured: how many classes and fields this covers and how large the mapping is (UNVERIFIED). Step 0 of the REST side counts them; until then the cost and the day estimates of this task are incomplete.

## Execution plan

- Size: 16 steps plus a read-only step 0 (count the classes to own). Steps 1-6 are the REST side (filed as improvement-260); steps 7-16 are the MCP side (this task).
- Order: strictly 1 to 16, with these dependencies: step 8 needs step 2 merged (without the `Link` declarations six paged tools lose their paging shape); step 4 needs decision 1; steps 1 and 11 need decision 2; step 13 needs decision 3; steps 7 and 11 need decision 8; step 8 needs decision 4; step 15 needs decision 7. Where the user chooses differently from the proposal, the step follows the user's choice.
- Executor model per step: sonnet for steps 1, 2, 4, 5, 6, 7, 8, 9, 13, 14 and 16; haiku for the four mechanical steps 3, 10, 11 and 12; the main thread through `/record-decision` for step 15.
- Estimated cost: 4-6.5 million tokens with that mix, 3-4 days of effort (REST part 1.5-2 days, MCP part 1.5-2 days).
- Ground rules for every step: the Approval Rule applies per step; before acting re-read the root `CLAUDE.md`, `.claude/rules.md` and the module rules file touched (and `.claude/rules/scripts.md` before any script); scripts run through the project scripts, backgrounded through `scripts/activity-monitor.sh`, never raw `mvn` or `docker`; `lombok.NonNull` on public parameters, no `Optional` parameters, one-line comments or none with no task or record numbers, one-line class Javadoc, no new Maven dependency unless a step says so; stage changes after each edit and never make a repository save without the user's request.

Facts measured at planning time (document of the running application, OpenAPI 3.1.0, 71 operations): `If-Match` declared 17/17; `ETag` 6/8 (missing on `updateUser`, `restoreUserFromSnapshot`); `Link` 0/6 and `X-Total-Count` 0/7 (6 paged plus `listTaxons`); 5 filters rendered as one object query parameter `filter`; 16 writes without a 2xx response; 401 nowhere; no recursive schema; no argument-name clash; `/v3/api-docs` answers without a key.

### REST side (improvement-260)

0. **Count the classes to own** (sonnet, read-only). List every `platform-commons` class that the REST controllers accept or return directly (the five list filters, the sign-up form and the request and response bodies), with its field count, and estimate the size of the mapping; report the counts and a corrected cost. Nothing is written in this step.

1. **The REST build writes its catalog file** (sonnet). A test-scope class in `marketplace-rest-api/src/test/java/org/ost/restapi/catalog/` starts a Spring web context with no database (every controller of `org.ost.restapi`, the OpenAPI config, the exception handler, Spring MVC, Jackson, method-argument support for the signed-in user, the springdoc auto-configurations; about 22 service types replaced by mocks, listed from the controller constructors), requests `GET /v3/api-docs` through `MockMvc` with pretty printing, and writes it to `${project.build.outputDirectory}/openapi/marketplace-rest-api.json` (the directory passed from the POM as a system property). A failed generation fails the build. It runs in a dedicated `maven-surefire-plugin` execution bound to `prepare-package` with a literal `<skipTests>false</skipTests>`, so `-DskipTests` does not switch it off. No Testcontainers, no Docker, no new dependency outside test scope; not the springdoc Maven plugin, not the kbuntrock plugin. If decision 2 chose the live address, this step stays without the dedicated execution. Checks: after the reactor install, the jar contains the file; the generated file equals a saved live document (compare script below); report the time the execution adds.
2. **Description declared once, filters flattened, every success response kept** (sonnet). One springdoc customizer: for a GET with a `page` query parameter add `Link` and `X-Total-Count` headers to 200; for operations with a security requirement add a 401 with the error schema; add a 429 (error schema, text of the write limit read from the rate-limit filter and its properties) to every POST, PUT, PATCH and DELETE. Add `@ParameterObject` to the 5 filter parameters (not the global flatten setting). Remove the 33 per-method 429 notes where the customizer covers them; keep the ones whose text differs (reveal limit, daily review and reply limits) and add an explicit success response on those methods. Add the 2 missing `ETag` declarations and `X-Total-Count` on `listTaxons`. No change of any body, status or header actually sent. Checks: the catalog check script reports no missing-header, no-2xx or object-parameter finding; the compare script shows only the intended differences; unit tests stay green.
3. **Wording worklist** (haiku). A tested script (tested at planning: 71 operations, 71 tools matched, 166 inputs without REST text) prints, per operation and input, the current REST text next to the hand-written tool text, with result-shape sentences removed and the home where the text belongs; it flags sentences naming a tool or agent. Output goes to the scratchpad, not the repository.
4. **The REST descriptions** (sonnet, one controller per pass). For the 14 controllers plus health and sitemap, and their request records: operation description (what it does, who may call it, what each error status means, where the page size comes from), parameter and field descriptions (value, format, allowed values, where an id comes from, keeping "listed by" and "for example"), no sentence about the MCP result, no word MCP, AI, tool or agent, short summaries. For decision 1 as proposed, the 5 filter DTOs and the sign-up form in `platform-commons` get Swagger annotations and the annotations-only dependency is added to its POM. Annotations and text only. Checks: every input has a description and no description names MCP, tools or agents; unit tests green.
5. **REST tests for the catalog** (sonnet). Tests in the same `catalog` package pin: the file exists and its operation ids equal those found on the controllers by reflection; every paged GET declares `Link` and `X-Total-Count`; every operation that reads `If-Match` declares it; every operation has a 2xx response; no object-typed query parameter; every parameter and body property has a description; no summary or description names MCP, tools or agents.
6. **REST documentation** (sonnet). The REST rules file, the module README and the new classes' Javadoc describe the customizer, the catalog file (which execution writes it, why it runs under `-DskipTests`, its path in the jar), how to write descriptions, and what to do when an operation is added; the rule on stable operation ids is reworded to "generated clients and other consumers".

### MCP side (this task)

7. **API-agnostic settings and key forwarding** (sonnet). The properties class gains a catalog location (any Spring resource location; empty means not configured), a caller header (default `Authorization`) and a tool prefix (default empty), and keeps the REST base address and allowed origins. The caller-authorization class reads the header named by the setting and the REST client sends it under the same name. Existing tests adapted, one case with a custom header name added.
8. **The generic engine** (sonnet; at most four new classes in the MCP module's tools package plus changes to the result-shaping class). On application ready, read the catalog through Spring's resource loader and register one tool per operation with the server. Missing or unreadable catalog: one ERROR log line with the location and the remedy, one `catalogUnavailable` tool (with the prefix) whose result says "catalog unavailable", never an exception out of the listener. An operation that cannot be mapped (unsupported body, argument-name clash, invalid tool name) is skipped with an ERROR line and the rest load. Title is the summary; description is the REST description plus one derived sentence for the result shape and one for the etag argument. Safety hints follow the HTTP method (GET read-only and idempotent; PUT and PATCH idempotent; DELETE destructive and idempotent; POST none). Arguments: path and query parameters by name, the `If-Match` header as `etag`, a merge-patch body as `patch`, other JSON body fields as arguments, a non-object body as `body`, multipart file fields as lists of `{fileName, contentType, contentBase64}`; every schema reference inlined. Result shaping as in question 3 of the plan above; the 401 text names no site and no key type. No Maven dependency added; the module's architecture test still passes.
9. **Engine tests** (sonnet). A small made-up OpenAPI 3.1 fixture (generic paths, nothing from this site) with one operation per rule (paged GET with `Link`, list GET, item GET with `ETag`, object GET, text GET, POST with JSON body, PATCH with merge-patch and `If-Match`, DELETE, multipart upload). Tests pin names with and without prefix, titles and derived sentences, hints per method, input schemas, the request sent for each kind, each result shape including `nextPage` from `Link`, the 401, 412 and 429 texts, caller header forwarding and a custom header name, the missing catalog (context starts, one `catalogUnavailable` tool, the ERROR line), and that an unmappable operation is skipped.
10. **Remove the hand-written tools** (haiku). Delete the 12 tool classes and the tool description constants class in the MCP module's tools package, their 12 test classes and the tool-names test; keep the result-shaping class, its test and the abstract tool test base. Checks: no `@McpTool(` or description-constants reference remains in the MCP sources; unit tests green.
11. **Point the application at the catalog** (haiku). Append to the main application's `application.yml` (it ends without a newline) the nested keys `marketplace.mcp.catalog-location: classpath:openapi/marketplace-rest-api.json` (two-space indent); with decision 2 on the live address use `http://localhost:${server.port}/v3/api-docs` instead; with decision 8 renaming, use the new prefix. Check: the diff shows only these lines.
12. **The MCP Postman flow** (haiku). In `docs/api-collections/postman/marketplace-mcp.postman_collection.json` replace the one check on `structuredContent.settings` with the same check on `structuredContent.item`; nothing else changes.
13. **Runnable packaging for other APIs** (sonnet; skipped when decision 3 says nothing until a second API exists). A `repackage` execution with the `exec` classifier so the plain jar stays the main artifact, one `@SpringBootApplication` main class in a package outside `org.ost.mcp` (so the main application's component scan never picks it up), and the architecture test extended to that package. Checks: both jars build; the exec jar started with another API's catalog location and a prefix lists 71 prefixed tools, and with a wrong location lists only the `catalogUnavailable` tool.
14. **MCP documentation, module list, architecture map** (sonnet). The MCP rules file, the module README (pointing to the engine classes' Javadoc as the home of the shaping, hint and argument rules), the `CLAUDE.md` module line, the POM description comment; current state only: where the description comes from, how the file is made and read, what happens when it is missing, the settings, running as a separate process, what to do when a REST operation is added, and the guards (engine tests, end-to-end test). Every mention of the deleted classes removed; then `/check-architecture-map`.
15. **Decision records** (main thread through `/record-decision`, never hand-written). Change the record "The MCP server is a separate module with no project dependencies that wraps the REST API over HTTP" in place with a history line (tools built at runtime from the REST catalog by one generic engine, embedded and runnable separately; the two alternatives leave the rejected list; the consequence "a REST change is an MCP change" reverses; the 14 visible changes stated); with decision 7 as "new record", supersede it instead. Add a record for the REST module (cross-listed to the MCP module): paging, 401 and 429 declared once in a customizer, `ETag` per method, filters flattened with `@ParameterObject`, the catalog file written by a dedicated execution that also runs under `-DskipTests`, descriptions true for any reader; rejected: the springdoc Maven plugin, the kbuntrock plugin, an ordinary unit test, a committed snapshot. Stamp the verified date on the list-endpoint paging record if the paging code was confirmed unchanged.
16. **Verification of the whole and measurements** (sonnet). Run the full unit and integration suites through the project script (`McpEndToEndTest` must pass unchanged); deploy with the dev-tools option (the deploy build skips tests) and confirm no catalog ERROR line, that the catalog file in the deployed jar equals the saved live document (compare script) and that the catalog check script reports no finding; run the MCP Postman flows; measure and write into the task files: lines of the MCP module's main and test Java (before: 1810 and about 3843), the seconds the catalog execution adds to the build, the share of operations declaring the headers they send (target Link 6/6, X-Total-Count 7/7, ETag 8/8, If-Match 17/17), inputs with a description, the number of tools with a visible change against the planner's list (2 shapes, 10 hints, 2 tools with new optional arguments), and the places to change for a new REST operation (expected: the controller with its descriptions, and an MCP Postman flow).

Whole-plan checks: unit plus integration suites green; the deploy build ships the catalog; the application starts with the catalog removed from the classpath (log names the file and the remedy, `tools/list` shows only `catalogUnavailable`); no `@McpTool(` remains in the MCP module; the architecture test passes; the MCP Postman flows are green.

Helper scripts (run from the scratchpad, never added to the repository; the full texts are in the section "Appendix: helper scripts" below):
- wording worklist (step 3): per operation, the REST text next to the tool text with result-shape sentences removed (full text in the appendix);
- compare script (steps 1, 2, 16): compares two OpenAPI JSON documents ignoring the `servers` list, prints every differing path, exit code 0 when equal;
- catalog check script (steps 2, 4, 16): prints operations without a 2xx response, paged GETs without `Link` or `X-Total-Count`, object-typed query parameters, inputs without a description and descriptions naming MCP, tools or agents, then the counts.

## Sources

All read on 2026-11-15. Level 0 sources were read directly; the two Maven sources marked "followed" were reached by following references when sources conflicted.

springdoc (document generation, flattening, build-time generation):
- [springdoc.org](https://springdoc.org/): the properties table (`default-flat-param-object` defaults to false, default produces type `*/*`), `@ParameterObject` flattening a POJO into separate query parameters, customizers as beans, and the Maven plugin needing a started application.
- [DelegatingMethodParameter.java, springdoc 3.2.0](https://raw.githubusercontent.com/springdoc/springdoc-openapi/v3.2.0/springdoc-openapi-starter-common/src/main/java/org/springdoc/core/extractor/DelegatingMethodParameter.java): shows that with the global flatten setting every non-simple parameter without a body annotation is flattened, `@ModelAttribute` included, which is why only `@ParameterObject` on the 5 filters is planned.
- [AbstractRequestService.java, springdoc 3.2.0](https://raw.githubusercontent.com/springdoc/springdoc-openapi/v3.2.0/springdoc-openapi-starter-common/src/main/java/org/springdoc/core/service/AbstractRequestService.java): shows where the flatten setting is read and that flattened properties default to query parameters.
- [springdoc-openapi-maven-plugin issue 66](https://github.com/springdoc/springdoc-openapi-maven-plugin/issues/66): a request for build-time generation without starting the application, closed as wontfix, with the community pointing to other plugins.
- [springdoc-openapi-maven-plugin issue 55](https://github.com/springdoc/springdoc-openapi-maven-plugin/issues/55): the maintainer states there are no plans for generation without a running server.
- [springdoc-openapi issue 1844](https://github.com/springdoc/springdoc-openapi/issues/1844): the maintainer again says there are no plans for static generation without starting the application.

kbuntrock openapi-maven-plugin (the build-time alternative that was rejected):
- [plugin project page](https://kbuntrock.github.io/openapi-maven-plugin/docs/project): establishes that it analyses classes and source code without a running application and writes OpenAPI 3.0.3; this page says JDK 8-21.
- [plugin README](https://github.com/kbuntrock/openapi-maven-plugin): says JDK 8 to 25 (conflicts with the project page), OpenAPI 3.0.3 only, partial Swagger annotation support.
- [plugin releases](https://api.github.com/repos/kbuntrock/openapi-maven-plugin/releases?per_page=5): establishes that 1.35.0 (2026-11-02) is current and recently maintained.
- [supported Swagger annotations](https://kbuntrock.github.io/openapi-maven-plugin/docs/advanced_topics/swagger_annotations): establishes that `@Header` and `ApiResponse.headers` are not supported, so the response headers could not reach its output.
- [quick start](https://kbuntrock.github.io/openapi-maven-plugin/docs/quick_start): establishes that its goal is bound to the compile phase by default.

Maven build behaviour (followed, level 1):
- [SUREFIRE-682](https://issues.apache.org/jira/browse/SUREFIRE-682): a literal `skipTests` value in the POM wins over `-DskipTests`, so a dedicated execution can still run under the deploy build; to be confirmed by a real build.
- [Maven guide to configuring plugins](https://maven.apache.org/guides/mini/guide-configuring-plugins.html): a property expression is how a mojo is set from the command line; the page does not state precedence against explicit POM configuration, so the first source is the only evidence.

Standards and packaging:
- [MCP specification, tools (2025-11-25)](https://modelcontextprotocol.io/specification/2025-11-25/server/tools): tool name rules (1-128 characters, `A-Z a-z 0-9 _ - .`, unique per server), structured content is a JSON object, annotations are untrusted hints, API failures are tool errors with actionable text.
- [OpenAPI 3.1.0 specification](https://spec.openapis.org/oas/v3.1.0.html): the 3.1 schema object is a superset of JSON Schema 2020-12, the dialect MCP input schemas default to, so schemas can be copied into tool input schemas.
- [Spring Boot Maven plugin, packaging](https://docs.spring.io/spring-boot/maven-plugin/packaging.html): `repackage` with a classifier keeps the plain jar as the main artifact and attaches an executable jar, the basis of the runnable packaging option.

## Measurements

Facts and numbers of the research that the Plan section above does not already state. All were measured on 2026-11-15; what was not checked is marked UNVERIFIED.

The live document:
- Source: the running application on host port 8081, image built 2026-11-14, REST signatures unchanged since; saved to the planning session's scratchpad (127857 bytes). OpenAPI 3.1.0, 71 operations, 71 distinct operation ids, `/v3/api-docs` answers without a key, no recursive schema, no argument-name clash.
- `If-Match` is declared as a required header on all 17 operations that read it (springdoc derives it from `@RequestHeader`).
- `ETag` is declared on the 200 response of 6 GETs: `getAdvertisement`, `getProviderProfile`, `getTaxon`, `getMe`, `getUser`, `getMySettings` (hand-written `@ApiResponse`/`@Header`). The code also sends it on `updateUser` and `restoreUserFromSnapshot`, undeclared.
- Correction of an earlier note: `PagedResponseBuilder` is called by 6 operations (`listAdvertisements`, `listProviderProfiles`, `listUsers`, `getAuditTimeline`, `getModerationQueue`, `listProviderProfileFeedback`). So `Link` is undeclared on 6 operations and `X-Total-Count` on 7 (the six plus `listTaxons`, which sets it by hand). An earlier note said 7 paged operations.
- `components.headers` is empty.
- The 5 `@ModelAttribute` filters belong to `listAdvertisements`, `listProviderProfiles`, `listUsers`, `getAuditTimeline`, `getModerationQueue`; each appears as one required object query parameter `filter` with a `$ref`.
- The 16 writes without a 2xx response carry an explicit `@ApiResponse(429)`; their success schema is attached to the 429 response. 33 `@ApiResponse(429)` annotations exist on controller methods.
- 401 is declared nowhere. Error bodies `ErrorResponse{message}` and `ValidationErrorResponse{fieldErrors}` are declared on 69 operations for 400, 403, 404, 409, 412, 500 and 503 (from the `@ControllerAdvice`), content type `*/*`.
- Content types: all 2xx responses are `*/*` except `getSitemap` (`application/xml`). Request bodies: 19 `application/json`, 3 merge-patch plus json, 1 multipart.
- Security: 54 operations `bearerKey`, 1 `basicAuth`, 16 none.
- Description coverage: 71 of 71 operations have summary and description; 16 of 102 parameters have a description; 0 of 199 schema properties have one (no `@Schema(description)` on DTO fields).

Shape rules measured against today's tools (two scratchpad scripts, run on the saved document and the current tool classes; the scripts were not kept, the figures are the evidence):
- With the document as served today the shape rule differs from today's tools on 8 tools: the 6 paged lists fall back to a plain list because `Link` is undeclared, `getMySettings` changes key `settings` to `item`, and `getProviderProfileContactViews` changes object to list.
- Once `Link` is declared on the 6 paged operations, 2 shape changes remain: `getMySettings` returns `{item, etag}` instead of `{settings, etag}`, and `getProviderProfileContactViews` returns `{items, totalCount}` instead of the bare array.
- `getProviderProfileContactViews` returns a JSON array as structured content today; the MCP specification says structured content is an object, so the list rule fixes this and one of the two shape changes is a specification correction.
- Method-based hints differ on 10 POST tools: 7 `restore*` tools and `approveFeedback`/`approveFeedbackReply` lose `idempotent`; `confirmFeedbackViolation`/`confirmFeedbackReplyViolation` lose `destructive` and `idempotent`.
- Arguments: with the filters flattened, 69 of 71 tools get exactly today's argument names and required flags (`etag`, `patch` and `files` included). `listAdvertisements` and `listProviderProfiles` gain 4 optional date-range arguments (`createdAtStart`, `createdAtEnd`, `updatedAtStart`, `updatedAtEnd`) that the REST API already accepts.
- Titles and descriptions change on all 70 tools because the text moves to the REST document. Tools with a visible change beyond wording: 14 (2 shape, 10 hints, 2 new optional arguments).
- Multipart: `uploadAdvertisementMedia` declares `files` as an array of string/binary, required. One generic rule (a binary property becomes an array of `{fileName, contentType, contentBase64}`, decoded and sent as multipart parts) keeps today's argument exactly, so the last hand-written tool can go too; it is one rule, not per-operation code.
- Rules checked against the document: "GET with a `page` query parameter" matches exactly the 6 paged operations. An `ETag` rule ("GET returning an object with a version property") would also mark the 7 history-snapshot reads, which send no ETag, so `ETag` stays per method (6 present, 2 writes to add). `listTaxons` sends `X-Total-Count` without paging, so it is declared per method.

Deploy build:
- The root `Dockerfile` builds with `./mvnw package -DskipTests -pl marketplace-app -am` and `build-and-test.sh` installs with `-DskipTests`, so a catalog written by an ordinary unit test would be missing from the deployed jar. The generation must be its own build execution with a literal `skipTests=false` (the POM value wins, per the Surefire issue). To be confirmed by building with `-DskipTests` and listing the jar.

Wording measured (extraction by a read-only script of the first research run):
- Tool descriptions: 70 descriptions, 287 sentences, 22836 characters; 67 sentences describe the MCP result shape (dropped, the engine derives them); 2 sentences name an agent or a list tool (reworded).
- Parameter texts: 172 (90 distinct, 8530 characters); 87 of them point to the operation that lists an id ("as listed by `listAdvertisements`", "from `listTaxons` with type CITY").
- Homes in REST: 60 path parameters, 19 query parameters and 17 `If-Match` headers in controller `@Parameter` (15 `If-Match` already described); 42 body properties in REST-owned request records (`@Schema`); 3 merge-patch bodies (request body description); 31 texts belong to `platform-commons` classes (28 properties of the five filter DTOs and 3 of the sign-up form).
- The developer MCP page (`docs/api-collections/flow-runner/page/js/mcp-catalog.js`) reads the phrases "listed by <name>" (pick buttons) and "for example <v>" (prefill) from tool descriptions; the moved REST wording must keep them.
- Wording worklist script run on today's document: 166 inputs have no REST text and 2 sentences need rewording. After the filters are flattened the inputs count is higher than 166.

Settings and decision records:
- The setting prefix `marketplace.mcp` is set in no yml file (defaults only), so renaming it is cheap; `.mcp.json` only carries the client key.
- The decision record of the MCP module rejects "Running the module as a separate service" and "Tools generated from the OpenAPI specification". The brief overturns both and reverses its consequence "A REST contract change is an MCP change": a content change through `/record-decision` (Changed plus History) or a new superseding record.

Variants of the catalog production:
- springdoc Maven plugin: starts the whole application (database, storage); the maintainers refuse a mode without it; excluded by the brief.
- kbuntrock plugin 1.35.0 (2026-11-02; previous releases 0.0.34 on 2026-07-15 and 0.0.33 on 2026-06-21, no breaking changes): no application start, bound to compile, but writes OpenAPI 3.0.3 (springdoc serves 3.1.0), supports a subset of Swagger annotations without `@Header`/`ApiResponse.headers`, never runs springdoc customizers or properties. Two generators would give two truths. Its own pages conflict on JDK support (8-21 against 8-25). Rejected.
- A minimal Spring context in the REST build (controllers, springdoc, the REST OpenAPI config and error advice, about 22 service types mocked, no database), `GET /v3/api-docs` through MockMvc, file written into `target/classes` so it lands in the REST jar. Same generator and customizer as production. Estimated 4-8 s per build (UNVERIFIED; the MCP module's Spring-context tests take 3-4 s each in the last report). Must be a dedicated execution that `-DskipTests` does not switch off. Leading variant, with the live address as the fallback setting.
- A committed snapshot regenerated by a script from a running application: no build step, stale until someone runs it.
- The live address read at startup: no file at all; kept as the fallback setting.

Variants of the packaging:
- A new thin module with only a main class and settings, depending on the engine: clearest, but brings a rules file, README, architecture-map entry and ArchUnit rule.
- The engine module also publishes an executable jar through `spring-boot-maven-plugin` `repackage` with classifier `exec`, main class in a package outside the engine's component scan: no new module, one plugin execution. Proposed.
- Several engines in one process: excluded by the brief (separate processes).
- Embedded use in the main application stays as today in both module variants.

Against option A of the first research:
- Same generic handler idea. Differs in the source (a catalog file built by REST, live address only as fallback; option A fails startup when the live read fails), the wording home (REST descriptions instead of an MCP properties file with 13 override lines), no hand-written tool left (option A kept `uploadAdvertisementMedia`), API-agnostic settings (option A was site-bound), and it needs REST document fixes that option A did not. Effort about 2.5-4 days against about 1 day, most of it the REST wording.

Estimates (not measured):
- Catalog execution time 4-8 s per build (UNVERIFIED).
- MCP module lines: before 1810 main and about 3843 test (measured with `find ... -name '*.java' | xargs wc -l`); after about 900 and about 1100 (estimate, UNVERIFIED).
- Effort and token ranges are in the Cost table of the Plan section.

Differences from the project's practice, with the measured basis:
- 31 of the 172 parameter texts describe fields of `platform-commons` classes, which has Jackson and validation annotations but no Swagger annotations. Decided by the user in the decisions above.
- Declaring 429 once in the same customizer that declares the headers removes the 33 per-method annotations; declaring a 200 per method keeps the per-method style. Both change the document, not the contract.

## Appendix: helper scripts

Three Python scripts, to be written to the executing session's scratchpad (never added to the repository) and run with `python3 -I`. The saved copy of the live document is not part of this appendix: it is regenerated from the running application on its documented address (`/v3/api-docs`).

Wording worklist (step 3): builds, per REST operation and input, the current OpenAPI text next to the hand-written tool text with result-shape sentences removed and the home where the text belongs. Tested at planning on the live document: `operations: 71, tools matched: 71, inputs without REST text: 166`. Runs in the scratchpad.

```python
"""Builds the wording worklist: for every REST operation and input, the current OpenAPI text next to the hand-written MCP tool text, with the result-shape sentences removed and the home where the text belongs.

Usage: python3 -I wording_worklist.py <tools-dir> <api-docs.json> <output.md>
"""
import json
import re
import sys
from pathlib import Path

tools_dir, doc_path, out_path = Path(sys.argv[1]), Path(sys.argv[2]), Path(sys.argv[3])
doc = json.loads(doc_path.read_text(encoding="utf-8"))
schemas = doc["components"]["schemas"]
SHAPE = re.compile(r"result (has|is)|call again|nextPage|hasMore|structured", re.I)
NAMES_AI = re.compile(r"\b(tools?|agents?|MCP|AI)\b")
STRING = r'"((?:[^"\\]|\\.)*)"'

constants = dict(re.findall(r'public static final String (\w+) = ' + STRING + ';', (tools_dir / "ToolDescriptions.java").read_text(encoding="utf-8")))


def java_text(expr):
    parts = re.findall(STRING + r'|ToolDescriptions\.(\w+)', expr)
    return "".join(constants[c] if c else bytes(s, "utf-8").decode("unicode_escape") for s, c in parts)


tools = {}
for java in sorted(tools_dir.glob("*Tools.java")):
    for block in re.split(r'@McpTool\(name = "', java.read_text(encoding="utf-8"))[1:]:
        name = block.split('"', 1)[0]
        body = block.split("@McpTool(", 1)[0]
        desc = re.search(r'description = ((?:' + STRING + r'|\s|\+|ToolDescriptions\.\w+)+),\s*annotations', body, re.S)
        sig = re.split(r"\)\s*\{\s*\n", body, maxsplit=1)[0] + ")"
        params = {p: java_text('"' + d + '"') for d, p in re.findall(
            r'@McpToolParam\((?:[^()"]|"(?:[^"\\]|\\.)*")*?description = ' + STRING + r'\)(?:\s*@NonNull)?\s*[\w<>, ?]+\s+(\w+)[,)]', sig)}
        tools[name] = (java_text(desc.group(1)), params)


def ref_name(schema):
    return schema.get("$ref", "").split("/")[-1]


def keep(text):
    sentences = [s for s in re.split(r"(?<=\.)\s+", text) if s]
    kept = [s for s in sentences if not SHAPE.search(s)]
    flagged = [s for s in kept if NAMES_AI.search(s)]
    return " ".join(kept), flagged


lines = ["# Wording worklist", "", "Generated from " + doc_path.name + "; one section per operation.", ""]
missing_rest = 0
for path, item in doc["paths"].items():
    for method, op in item.items():
        oid = op["operationId"]
        tool_desc, tool_params = tools.get(oid, ("", {}))
        kept, flagged = keep(tool_desc)
        lines += [f"## {oid} ({method.upper()} {path})", "",
                  f"- REST summary: {op.get('summary', '')}",
                  f"- REST description: {op.get('description', '')}",
                  f"- Tool text without result-shape sentences: {kept}"]
        lines += [f"- REWORD (names a tool/agent): {s}" for s in flagged]
        inputs = []
        for prm in op.get("parameters", []):
            if prm["in"] == "query" and ref_name(prm.get("schema", {})):
                dto = ref_name(prm["schema"])
                inputs += [(k, f"field of {dto} (query object)", v.get("description", "")) for k, v in schemas[dto]["properties"].items()]
            elif prm["in"] == "header":
                inputs.append(("etag", f"@Parameter on the {prm['name']} header", prm.get("description", "")))
            else:
                inputs.append((prm["name"], f"@Parameter ({prm['in']})", prm.get("description", "")))
        content = op.get("requestBody", {}).get("content", {})
        if "application/merge-patch+json" in content:
            inputs.append(("patch", "request body description", op["requestBody"].get("description", "")))
        elif content:
            schema = next(iter(content.values()))["schema"]
            dto = ref_name(schema) or "inline body"
            props = (schemas[dto] if dto in schemas else schema).get("properties", {})
            inputs += [(k, f"field of {dto} (request body)", v.get("description", "")) for k, v in props.items()]
        for name, home, rest_text in inputs:
            tool_text = tool_params.get(name, "")
            missing_rest += not rest_text
            lines.append(f"  - `{name}` -> {home} | REST: {rest_text or '(none)'} | tool: {tool_text or '(none)'}")
        lines.append("")
out_path.write_text("\n".join(lines) + "\n", encoding="utf-8")
print(f"operations: {sum(len([m for m in i if m in ('get','put','post','patch','delete')]) for i in doc['paths'].values())}, tools matched: {len(set(tools) & {o['operationId'] for i in doc['paths'].values() for o in i.values()})}, inputs without REST text: {missing_rest}")
```
```

Compare script (steps 1, 2, 16): compares two OpenAPI JSON documents ignoring the `servers` list and prints every differing path; exit code 0 when equal. Tested by the planner on 2026-11-15 (no figures recorded beyond that). Runs in the scratchpad.

```python
"""Compares two OpenAPI JSON documents, ignoring the generated servers list, and prints every differing JSON path.

Usage: python3 -I compare_openapi.py <a.json> <b.json>
Exit code 0 when equal, 1 when they differ.
"""
import json
import sys


def diff(a, b, path, out):
    if isinstance(a, dict) and isinstance(b, dict):
        for key in sorted(set(a) | set(b)):
            if key not in a or key not in b:
                out.append(f"{path}/{key}: only in {'first' if key in a else 'second'}")
            else:
                diff(a[key], b[key], f"{path}/{key}", out)
    elif isinstance(a, list) and isinstance(b, list) and len(a) == len(b):
        for index, (x, y) in enumerate(zip(a, b)):
            diff(x, y, f"{path}[{index}]", out)
    elif a != b:
        out.append(f"{path}: {json.dumps(a)[:80]} != {json.dumps(b)[:80]}")


first, second = (json.load(open(name, encoding="utf-8")) for name in sys.argv[1:3])
for document in (first, second):
    document.pop("servers", None)
differences = []
diff(first, second, "", differences)
print("\n".join(differences) or "equal")
print(f"differences: {len(differences)}")
sys.exit(1 if differences else 0)
```

Catalog check script (steps 2, 4, 16): prints operations without a 2xx response, paged GETs without `Link` or `X-Total-Count`, object-typed query parameters, inputs without a description and descriptions naming MCP, tools or agents, then the counts. Tested by the planner on 2026-11-15 (no figures recorded beyond that). Runs in the scratchpad.

```python
"""Checks an OpenAPI catalog for what the generic MCP engine needs and prints one line per finding.

Usage: python3 -I check_catalog.py <catalog.json>
Reports: operations, paged GETs (page query parameter) without Link or X-Total-Count on 200, operations without a 2xx
response, object-typed query parameters, inputs without a description, descriptions naming MCP, tools or agents.
"""
import json
import re
import sys

doc = json.load(open(sys.argv[1], encoding="utf-8"))
schemas = doc["components"]["schemas"]
banned = re.compile(r"\b(MCP|tools?|agents?|AI)\b")
findings, operations, inputs, described = [], 0, 0, 0
for path, item in doc["paths"].items():
    for method, op in item.items():
        if method not in ("get", "put", "post", "patch", "delete"):
            continue
        operations += 1
        oid = op["operationId"]
        ok = [code for code in op["responses"] if code.startswith("2")]
        if not ok:
            findings.append(f"{oid}: no 2xx response")
        params = op.get("parameters", [])
        if method == "get" and any(p["in"] == "query" and p["name"] == "page" for p in params):
            headers = op["responses"].get("200", {}).get("headers", {})
            for name in ("Link", "X-Total-Count"):
                if name not in headers:
                    findings.append(f"{oid}: paged but {name} not declared")
        texts = [op.get("summary", ""), op.get("description", "")]
        for p in params:
            if p["in"] == "query" and "$ref" in p.get("schema", {}):
                findings.append(f"{oid}: object query parameter {p['name']}")
            inputs += 1
            described += bool(p.get("description"))
            texts.append(p.get("description", ""))
        for content in op.get("requestBody", {}).get("content", {}).values():
            ref = content["schema"].get("$ref", "").split("/")[-1]
            for name, prop in (schemas[ref] if ref in schemas else content["schema"]).get("properties", {}).items():
                inputs += 1
                described += bool(prop.get("description"))
                texts.append(prop.get("description", ""))
            break
        findings += [f"{oid}: names MCP/tool/agent: {t[:80]}" for t in texts if banned.search(t)]
print("\n".join(findings))
print(f"operations: {operations}, inputs: {inputs}, inputs with a description: {described}, findings: {len(findings)}")
```

## Related

- [improvement-257](../completed/tasks/improvement-257-mcp-tool-layer-duplicates-the-rest-api-find-the-simplest-way-to-remove-it.md): line A of that task is the parent question; the web-chat sign-in and the model measurement stay there.
- [improvement-260](improvement-260-rest-api-describes-itself-completely-and-writes-its-catalog-file-at-build.md): the REST-side changes are filed as improvement-260.
- [`backlog/research/mcp-simplify/plan-human.md`](../research/mcp-simplify/plan-human.md): the earlier research plan.
- Decision record "The MCP server is a separate module with no project dependencies that wraps the REST API over HTTP" in [`marketplace-app/DECISIONS.md`](../../marketplace-app/DECISIONS.md).
- [`.claude/rules/marketplace-mcp.md`](../../.claude/rules/marketplace-mcp.md) and [`.claude/rules/marketplace-rest-api.md`](../../.claude/rules/marketplace-rest-api.md).

## Operational notes
- token_cost_review: n/a
- token_cost_research: 252179 (mcp-generic-engine research run)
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

### Agent calls
- research mcp-generic-engine | subagent_type=deep-researcher | tokens=252179 | tool_uses=102 | duration_s=1479 | mode=background | batch=solo

### Commands used
- deep-research | uses=1 | failed=0 | note=PLAN READY after one run; one leading choice changed on a build fact
