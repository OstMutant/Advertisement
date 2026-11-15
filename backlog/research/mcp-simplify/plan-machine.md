# Plan for executors: mcp-simplify

Purpose: the result for the AI that executes it, with the detail each step's executor model needs
(exact content for a weaker model, exact files and behavior for a stronger one).

Scope: part A implements option A of `plan-human.md` (tool list built at startup from the live OpenAPI
document). Part B (web-chat sign-in) runs only after the person has answered decisions 5-8 of
`plan-human.md`; until then it is an outline for an Opus design step. Nothing here is executed before
the person approves it (project Approval Rule in `.claude/rules.md`). Every step re-reads
`/app/CLAUDE.md`, `.claude/rules.md` and `.claude/rules/marketplace-mcp.md` first; scripts are run
through the project scripts as `.claude/rules.md` "Scripts" requires.

Sources referenced by short name (full links in `sources.md`):
- [SPRING-AI-MCP] https://docs.spring.io/spring-ai/reference/api/mcp/mcp-server-boot-starter-docs.html
- [SPRING-AI-HTTP] https://docs.spring.io/spring-ai/reference/api/mcp/mcp-streamable-http-server-boot-starter-docs.html
- [SPRING-AI-DYN] https://spring.io/blog/2025/05/04/spring-ai-dynamic-tool-updates-with-mcp/
- [SPRINGDOC-SRC] https://github.com/springdoc/springdoc-openapi/blob/v3.2.0/springdoc-openapi-starter-common-mcp/src/main/java/org/springdoc/ai/mcp/OpenApiToolCallback.java
- [INFOBIP-SRC] https://github.com/infobip/infobip-openapi-mcp/blob/main/infobip-openapi-mcp-core/src/main/java/com/infobip/openapi/mcp/openapi/tool/ToolHandler.java
- [MCP-AUTH] https://modelcontextprotocol.io/specification/2025-11-25/basic/authorization
- [CLAUDE-AUTH] https://claude.com/docs/connectors/building/authentication.md
- [CLAUDE-LAZY] https://claude.com/docs/connectors/building/lazy-authentication.md
- [OPENAI-AUTH] https://developers.openai.com/apps-sdk/build/auth
- [GEMINI-APPS] https://support.google.com/gemini/answer/17209137
- [SPRING-AS] https://docs.spring.io/spring-security/reference/servlet/oauth2/authorization-server/protocol-endpoints.html
- [SPRING-CIMD] https://github.com/spring-projects/spring-security/issues/18375

Facts verified in the installed jars (read-only, `~/.m2`, 2026-11-15): Spring AI 2.0.2
`McpServerAutoConfiguration.mcpSyncServer(...)` takes `ObjectProvider<List<McpServerFeatures.SyncToolSpecification>>`
(also resources and prompts); MCP SDK 2.1.0 `McpSyncServer` has `addTool(SyncToolSpecification)`,
`removeTool(String)`, `notifyToolsListChanged()`; `McpSchema.Tool.Builder.inputSchema(Map<String,Object>)`
exists; `McpServerProperties` has `instructions`.

---

## Part A: tool list from the live OpenAPI document

### Step A1: record how the live OpenAPI document looks

- **Depends on:** nothing.
- **Executor:** sonnet.
- **Files:** new `marketplace-mcp/src/test/resources/openapi/api-docs.json` (fixture for the unit tests of
  step A4).
- **Input:** a running application (`bash scripts/deploy-and-run.sh`, backgrounded through
  `scripts/activity-monitor.sh` as `.claude/rules.md` "Scripts" requires; read `scripts/CLAUDE.md` first),
  then `curl -s http://localhost:8080/v3/api-docs`.
- **Exact change:** save the document pretty-printed as the fixture file. JSON has no comment syntax, so add
  nothing inside it. Then report (in the task file of the implementation task, not in code) these facts,
  each with the operationId it was read from:
  1. the `openapi` version string;
  2. how the filter object of `listAdvertisements` (`@ModelAttribute AdvertisementFilterDto`) appears: as
     separate query parameters (`title`, `categoryIds`, `cityTaxonId`, `adKinds`) or as one object-typed
     query parameter;
  3. the same for `listProviderProfiles`, `getAuditTimeline`, `getModerationQueue`, `listUsers`;
  4. every operation that declares a header parameter, and its name (expected: only `If-Match`);
  5. every operation whose 200 response declares an `ETag` header;
  6. the response content types of `getHealth` and `getSitemap`;
  7. every operation whose request body offers `application/merge-patch+json`, and every one with
     `multipart/form-data`;
  8. any operation where a body property name equals a path or query parameter name;
  9. whether `/v3/api-docs` answers without an `Authorization` header (status code).
- **Verification:** the fixture parses as JSON and contains exactly 71 distinct `operationId` values
  (`node -e` or `python3 -I -c` count); the nine facts are written down.
- **Sources:** [SPRINGDOC-SRC] (how springdoc renders parameters is UNVERIFIED until this step).

### Step A2: extract the agent-facing text into one properties file

- **Depends on:** nothing (can run in parallel with A1).
- **Executor:** haiku.
- **Files:** new `marketplace-mcp/src/main/resources/org/ost/mcp/tools/tool-descriptions.properties`.
- **Input:** the current `marketplace-mcp/src/main/java/org/ost/mcp/tools/*Tools.java` and
  `ToolDescriptions.java`.
- **Exact change:**
  1. Write this script to `<scratchpad>/extract_tool_text.py` (scratchpad = the session scratchpad
     directory; never inside the repository):

```python
"""Extracts the agent-facing text of every @McpTool in marketplace-mcp into one .properties file.

Usage: python3 -I extract_tool_text.py <tools-dir> <output.properties> [skip-name ...]
Writes <op>.title, <op>.description and <op>.param.<name> for every tool, except the skipped names.
"""
import re
import sys
from pathlib import Path

tools_dir = Path(sys.argv[1])
out_path = Path(sys.argv[2])
skip = set(sys.argv[3:])

constants = {}
desc_src = (tools_dir / "ToolDescriptions.java").read_text(encoding="utf-8")
for name, value in re.findall(r'public static final String (\w+) = "((?:[^"\\]|\\.)*)";', desc_src):
    constants["ToolDescriptions." + name] = value


def java_concat(expr):
    """Evaluates a Java string expression made of literals, '+' and known constants."""
    result = []
    for literal, const in re.findall(r'"((?:[^"\\]|\\.)*)"|(ToolDescriptions\.\w+)', expr):
        if const:
            result.append(constants[const])
        else:
            result.append(bytes(literal, "utf-8").decode("unicode_escape"))
    return "".join(result)


def prop_escape(text):
    return text.replace("\\", "\\\\").replace("\n", "\\n").replace("=", "\\=").replace(":", "\\:")


lines = ["# Agent-facing text of the MCP tools, keyed by REST operationId; read by the tool registry."]
count = 0
for java in sorted(tools_dir.glob("*Tools.java")):
    source = java.read_text(encoding="utf-8")
    for block in re.split(r'@McpTool\(name = "', source)[1:]:
        name = block.split('"', 1)[0]
        if name in skip:
            continue
        body = block.split("@McpTool(", 1)[0]
        desc = re.search(r'description = ((?:"(?:[^"\\]|\\.)*"|\s|\+|ToolDescriptions\.\w+)+),\s*annotations', body, re.S)
        title = re.search(r'title = "((?:[^"\\]|\\.)*)"', body)
        lines.append("")
        lines.append(f"{name}.title={prop_escape(title.group(1))}")
        lines.append(f"{name}.description={prop_escape(java_concat(desc.group(1)))}")
        signature = re.split(r"\)\s*\{\s*\n", body, maxsplit=1)[0] + ")"
        for pdesc, pname in re.findall(r'@McpToolParam\([^)]*?description = "((?:[^"\\]|\\.)*)"\)(?:\s*@NonNull)?\s*[\w<>, ?]+\s+(\w+)[,)]', signature):
            lines.append(f"{name}.param.{pname}={prop_escape(bytes(pdesc, 'utf-8').decode('unicode_escape'))}")
        count += 1

out_path.write_text("\n".join(lines) + "\n", encoding="utf-8")
print(f"tools written: {count}")
```

  2. Run: `python3 -I <scratchpad>/extract_tool_text.py /app/marketplace-mcp/src/main/java/org/ost/mcp/tools /app/marketplace-mcp/src/main/resources/org/ost/mcp/tools/tool-descriptions.properties uploadAdvertisementMedia`
  3. Append these exact lines at the end of the generated file (hint overrides for the 10 POST operations
     whose hand-written hints differ from the method rule of step A3, and the one result key that
     differs):

```properties

# Overrides of the method-based hints and result keys
restoreMySettingsFromSnapshot.idempotent=true
restoreAdvertisementFromSnapshot.idempotent=true
restoreProviderProfileFromSnapshot.idempotent=true
restoreTaxon.idempotent=true
restoreTaxonFromSnapshot.idempotent=true
restoreUserFromSnapshot.idempotent=true
approveFeedback.idempotent=true
approveFeedbackReply.idempotent=true
confirmFeedbackViolation.idempotent=true
confirmFeedbackViolation.destructive=true
confirmFeedbackReplyViolation.idempotent=true
confirmFeedbackReplyViolation.destructive=true
getMySettings.itemKey=settings
```

  4. `git add` the new file. Do not commit.
- **Verification:** the script prints `tools written: 70`; `grep -c '\.param\.' <file>` prints `172`;
  `grep -cE '^[A-Za-z]+\.description=' <file>` prints `70`. (The script was run read-only against the module on
  2026-11-15 by the planner and produced exactly these counts.)
- **Sources:** none outside the repository.

### Step A3: the generic tool registry

- **Depends on:** A1 (facts), A2 (properties file).
- **Executor:** sonnet.
- **Files:** new classes in `marketplace-mcp/src/main/java/org/ost/mcp/tools/` (at most three: one that
  turns the OpenAPI JSON into tool definitions, one generic call handler, one registrar; names follow the
  module's existing `*Tools`/`ToolResults` naming pattern, for example `OpenApiToolCatalog`,
  `OpenApiToolHandler`, `OpenApiToolRegistrar`); edits in `ToolResults.java` only if a shape needs a new
  entry point; `RestApiClient.java` unchanged unless A1 shows a need.
- **Input:** the fixture and facts from A1; `RestApiClient`, `RestPath`, `JsonBody`, `RestAnswer`,
  `ToolResults`, `CallerAuthorization`, `McpProperties`; the properties file from A2.
- **Exact behavior:**
  1. **When:** on `ApplicationReadyEvent`, fetch `/v3/api-docs` through `RestApiClient.get` (base URL
     `marketplace.mcp.rest-base-url`, so the module stays an HTTP client of the REST API). A non-2xx
     answer or unparsable JSON throws, so the application fails to start (fail fast; no retry loop).
     Register every tool with the injected `McpSyncServer.addTool(...)`.
  2. **Which operations:** every operation with an `operationId`, except those whose request body is
     `multipart/form-data` (served by the hand-written `uploadAdvertisementMedia`). Fail at startup when
     an `operationId` repeats or clashes with a hand-written `@McpTool` name.
  3. **Tool name:** the `operationId`, unchanged.
  4. **Title:** `<op>.title` from the properties file, else the OpenAPI `summary`.
  5. **Description:** `<op>.description` from the properties file, else `summary` and `description`
     joined with `". "` (exactly one space after the period; this is the class of drift already seen).
  6. **Hints (annotations):** GET: readOnly true, destructive false, idempotent true; PUT and PATCH: readOnly
     false, destructive false, idempotent true; DELETE: readOnly false, destructive true, idempotent true;
     POST: readOnly false, destructive false, idempotent false; openWorld false always. `<op>.idempotent`
     and `<op>.destructive` in the properties file override.
  7. **Arguments and input schema** (one JSON Schema object, self-contained: no reference into OpenAPI
     `components`; inline or copy referenced schemas so a client needs nothing else):
     - each path parameter: an argument of the same name, required;
     - each query parameter: an argument of the same name with its schema, required as the OpenAPI says;
       if A1 shows an object-typed query parameter, each of its properties becomes an argument instead
       (OpenAPI default for query objects is form style, exploded);
     - header `If-Match`: an argument named `etag`, required as the header is; any other header parameter
       found in A1 fails the startup until handled;
     - request body offering `application/merge-patch+json`: one object argument named `patch`, required;
       sent with content type `application/merge-patch+json` (as `JsonBody.MERGE_PATCH`);
     - other JSON request body whose schema is an object: each property becomes an argument, required as
       the schema's `required` list says; sent as `application/json`;
     - any other JSON body: one argument named `body`;
     - a name clash between a body property and a parameter fails the startup;
     - each argument's `description` is `<op>.param.<name>` from the properties file, else the OpenAPI
       parameter or property description, else none.
  8. **Call:** the handler builds the path with `RestPath` (path variables in order of the template,
     query values through `RestPath.param`, collections as today: one comma-joined value), and calls
     `RestApiClient.send(method, path, body, contentType, etag)` for JSON operations or
     `RestApiClient.getText(path)` for a GET whose 200 response offers no `application/json`. The
     caller's `Authorization` header is forwarded by `RestApiClient` exactly as today; the handler never
     reads or sets it. Missing required arguments answer a readable tool error (isError) without a REST
     call.
  9. **Result shape** (reusing `ToolResults`, so 401/403/404/412/429 texts stay exactly as today):
     - not a GET: `ToolResults.written`;
     - GET without JSON (step 8): `ToolResults.text`;
     - GET with a `page` query parameter: `ToolResults.paged(answer, page)` with `page` defaulting to 0;
     - GET whose JSON body is an array: `ToolResults.list`;
     - GET whose answer carries an `ETag` header, or whose operation declares one in A1: 
       `ToolResults.single(<op>.itemKey or "item", answer)`;
     - any other GET: `ToolResults.object`;
     - an error answer: `ToolResults.error`, whatever the operation.
  10. **Constraints:** no dependency on any project module (the module's `ArchitectureTest` must still
      pass); no new Maven dependency; `lombok.NonNull` on public parameters; one-line comments or none;
      Javadoc one line per class; no `Optional` parameters; read the properties file with
      `java.util.Properties.load(Reader)` in UTF-8.
- **Verification:** `bash scripts/build-and-test.sh` compiles the reactor; the module's existing
  `ArchitectureTest` passes.
- **Sources:** [SPRING-AI-MCP], [SPRING-AI-HTTP], [SPRING-AI-DYN]; [SPRINGDOC-SRC] and [INFOBIP-SRC] as
  the two designs not taken (header loss, list-parameter serialization).

### Step A4: tests for the registry

- **Depends on:** A1, A3.
- **Executor:** sonnet.
- **Files:** new tests in `marketplace-mcp/src/test/java/org/ost/mcp/tools/` that read the fixture
  `openapi/api-docs.json`; reuse `AbstractToolTest` (mock REST server behind a real `RestApiClient`).
- **Exact behavior to pin:**
  1. the set of generated names plus the hand-written `uploadAdvertisementMedia` equals the 71
     `operationId`s of the fixture (this replaces `ToolNamesTest`);
  2. `listAdvertisements` with `categoryIds [1,2]`, `adKinds [OFFER]`, `page 1` sends
     `/api/advertisements?page=1&categoryIds=1,2&adKinds=OFFER` (or the order RestPath produces) and returns
     `{items, totalCount, page, returned, hasMore, nextPage}` from `X-Total-Count` and `Link`;
  3. `getAdvertisement` returns `{item, etag}`; `getMySettings` returns `{settings, etag}`;
  4. `updateAdvertisement` sends `If-Match` from `etag`, a JSON body of the fields, and returns the
     written shape; `patchAdvertisement` sends `application/merge-patch+json`;
  5. 401, 412 and 429 (with `Retry-After`) produce exactly the texts of `ToolResults`;
  6. the caller's `Authorization` header from the request context reaches the REST call; without one,
     none is sent;
  7. hints: one GET, one DELETE, one POST with an override;
  8. a description from the properties file wins over the OpenAPI text; an operation without an entry
     gets `summary. description` with one space;
  9. a missing required argument gives a tool error and no REST call.
- **Verification:** `bash scripts/build-and-test.sh --unit --sandbox` (flags per `scripts/CLAUDE.md`) green;
  report the test count.
- **Sources:** none outside the repository.

### Step A5: remove the hand-written tool classes and their tests

- **Depends on:** A3, A4 green.
- **Executor:** haiku.
- **Files and exact change:**
  1. `git rm` these files:
     `marketplace-mcp/src/main/java/org/ost/mcp/tools/AccountTools.java`,
     `AdvertisementTools.java`, `ApiKeyTools.java`, `AuditTools.java`, `ContactTools.java`,
     `FeedbackTools.java`, `InfrastructureTools.java`, `ModerationTools.java`,
     `ProviderProfileTools.java`, `TaxonTools.java`, `UserTools.java`, `ToolDescriptions.java`
     (all in that package), and in `marketplace-mcp/src/test/java/org/ost/mcp/tools/`:
     `AccountToolsTest.java`, `AdvertisementToolsTest.java`, `ApiKeyToolsTest.java`, `AuditToolsTest.java`,
     `ContactToolsTest.java`, `FeedbackToolsTest.java`, `InfrastructureToolsTest.java`,
     `ModerationToolsTest.java`, `ProviderProfileToolsTest.java`, `TaxonToolsTest.java`,
     `UserToolsTest.java`, `ToolNamesTest.java`.
  2. In `marketplace-mcp/src/main/java/org/ost/mcp/tools/AdvertisementMediaTools.java` delete the two
     methods annotated `@McpTool(name = "addAdvertisementVideo"` and `@McpTool(name = "deleteAdvertisementMedia"`
     with their annotations, and any import or constant that becomes unused; keep
     `uploadAdvertisementMedia` and the `MediaFile` record unchanged.
  3. In `marketplace-mcp/src/test/java/org/ost/mcp/tools/AdvertisementMediaToolsTest.java` delete every
     test method that calls `addAdvertisementVideo` or `deleteAdvertisementMedia`.
- **Verification:** `bash scripts/build-and-test.sh --unit --sandbox` green; `grep -rn "ToolDescriptions" marketplace-mcp/src`
  prints nothing.
- **Sources:** none.

### Step A6: documentation of the module

- **Depends on:** A5.
- **Executor:** sonnet.
- **Files:** `.claude/rules/marketplace-mcp.md` ("What it owns", "Key constraints"), `marketplace-mcp/README.md`
  ("What it provides", "Data flow"), the class Javadoc of the new classes.
- **Exact behavior:** describe the current state only (no before/after, no task or ADR numbers, per
  `.claude/rules.md`): tools are built at startup from the REST API's own OpenAPI document; names equal
  `operationId`s; the agent-facing text lives in `tool-descriptions.properties`; the one hand-written tool
  and why (multipart from base64); the guard is the end-to-end test against the live OpenAPI and the
  registry tests against the fixture. Follow `.claude/skills/module-readme-standards/SKILL.md` and
  `.claude/skills/module-doc-standards/SKILL.md`; references to repo files as markdown links.
- **Verification:** `/check-architecture-map` if the map is touched; `bash .claude/nav/scripts/check-rule-path-globs.sh`
  is not needed (no `paths:` change).
- **Sources:** none.

### Step A7: the decision record

- **Depends on:** the person's decision 1 and 2.
- **Executor:** main thread via `/record-decision` (never hand-written; it regenerates
  `.claude/nav/adr-index.md`).
- **Exact behavior:** record that MCP tools are built at startup from the REST API's OpenAPI document with
  one generic handler, and annotate the existing record "The MCP server is a separate module with no
  project dependencies that wraps the REST API over HTTP": its rejected alternative "Tools generated from
  the OpenAPI specification" no longer holds, and its consequence "A REST contract change is an MCP
  change" becomes "a REST contract change reaches MCP without an MCP change, except the optional text".
- **Verification:** the command's own checks; `adr-index.md` diff included.
- **Sources:** [SPRING-AI-DYN], [SPRINGDOC-SRC], [INFOBIP-SRC].

### Step A8: verification of the whole and measured gain

- **Depends on:** A1-A7.
- **Executor:** sonnet.
- **Exact behavior:**
  1. `bash scripts/build-and-test.sh --unit --integration --sandbox` (Definition of Done; check flags in
     `scripts/CLAUDE.md`); `McpEndToEndTest` must pass unchanged (tools = live operation ids, a subset of
     tools invoked over real HTTP).
  2. Run the MCP Postman flows as `docs/api-collections/README.md` describes, against a deployment with
     `--dev-tools`; any argument-name change shows up here.
  3. Measure and write into the task file: lines of `marketplace-mcp/src/main/java` and `src/test/java`
     before (1810 main) and after (`find ... -name '*.java' | xargs wc -l`), lines of the properties file,
     and the places to change for a new REST operation (expected: controller, MCP Postman flow,
     optional description line).
- **Verification:** all green, counts reported.
- **Sources:** none.

---

## Part B: web-chat sign-in (only after decisions 5-8)

### Step B1: design

- **Depends on:** the person's decisions 5, 6, 7, 8.
- **Executor:** opus.
- **Files:** a design section in the implementation task file (no code).
- **Goal:** a non-technical user pastes one address into Claude, ChatGPT or Gemini, clicks Connect, logs in
  on the site, approves, and the assistant acts as that user; public reads work before sign-in.
- **Constraints (from sources):** RFC 9728 protected-resource metadata at
  `/.well-known/oauth-protected-resource/mcp` and `/.well-known/oauth-protected-resource`, `resource`
  equal to the public MCP URL [CLAUDE-LAZY]; authorization-server metadata with
  `code_challenge_methods_supported: ["S256"]`, `token_endpoint_auth_methods_supported` containing
  `none`, `client_id_metadata_document_supported: true`, and a `registration_endpoint` (Gemini documents
  DCR only) [MCP-AUTH] [CLAUDE-AUTH] [GEMINI-APPS]; redirect URIs `https://claude.ai/api/mcp/auth_callback`,
  `https://chatgpt.com/connector_platform_oauth_redirect` (or the callback-id form), Gemini's as
  registered by DCR, loopback for Claude Code with port-agnostic match [CLAUDE-AUTH] [OPENAI-AUTH];
  token endpoint accepts form-urlencoded and answers within 10 s, `invalid_grant` on a dead refresh token,
  refresh-token rotation for public clients [CLAUDE-AUTH]; a protected `tools/call` without a bearer token
  is answered HTTP 401 with `WWW-Authenticate: Bearer resource_metadata="..."` by a servlet filter in the
  module's own `/mcp` chain before the MCP library runs (a 200 tool error does not start sign-in)
  [CLAUDE-LAZY]; "protected" is derived from the OpenAPI security requirement already read in A3; a call
  that carries a key keeps today's readable 401 tool error.
- **Open decisions for the design (resolved by the person's answers):** where the authorization server
  lives; the access-token kind (an API key issued per consent, revocable in the existing key list, or a
  short-lived token the REST API also accepts); limits on the credential's rights; in-memory versus JDBC
  storage of registered clients; CIMD through an own client repository (Spring Security has none yet
  [SPRING-CIMD]) with SSRF protection; DCR through Spring Security's opt-in endpoint [SPRING-AS].
- **Verification:** the design names every endpoint, every changed module and the tests; the person
  approves it.
- **Sources:** all Part B sources above.

### Steps B2-B5 (outline; detailed by B1)

- B2 (sonnet): authorization server, consent page, DCR, metadata endpoint.
- B3 (sonnet): CIMD client repository with an allow-list or SSRF guard; refresh tokens for public clients.
- B4 (sonnet): the `/mcp` 401 gate filter and the protected-resource metadata endpoint in
  `marketplace-mcp`, plus unit tests in the style of `McpOriginFilterTest`.
- B5 (sonnet + the person): acceptance with at least one real web client over public HTTPS (task line A5:
  connect, sign in, create a profile, create an advertisement, hit one validation error and recover).

---

## Verification of the whole

- Part A: `bash scripts/build-and-test.sh --unit --integration --sandbox` green; the MCP Postman flows
  green; `McpEndToEndTest` unchanged and green; a new REST operation needs no MCP code (check by reading
  the registry: no per-operation Java); measured lines and places recorded in the task file.
- Part B: the acceptance walk of B5 with a real client; `curl` checks of the 401 gate as
  [CLAUDE-LAZY] "Test the lazy-auth path" describes.
