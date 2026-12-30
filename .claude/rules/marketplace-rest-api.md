---
paths: ["marketplace-rest-api/**"]
---

## marketplace-rest-api

External REST API adapter — a non-Vaadin HTTP delivery channel over `marketplace-orchestrator`,
sibling to `marketplace-app` rather than a domain starter. No persistence, no Vaadin dependency —
same shape as `marketplace-orchestrator`. `marketplace-app` depends on it as a mandatory
compile-scope dependency (same pattern as its `marketplace-orchestrator` dependency) and stays the
sole `@SpringBootApplication` entry point — one deployable jar, no runtime/deployment split.

Java package root: `org.ost.restapi`

---

## What it owns

What each class does is its class comment; no list of classes is kept here. Before adding a class or looking for
one, print the list from the code:

    bash .claude/nav/scripts/list-classes.sh marketplace-rest-api

Without a shell, search this module's sources for the class comments.

**OpenAPI/Swagger:** `springdoc-openapi-starter-webmvc-ui` generates the spec live from these
controllers/DTOs — `GET /v3/api-docs` (spec JSON), `GET /swagger-ui/index.html` (interactive UI).
Every authenticated endpoint carries `@SecurityRequirement(name = "bearerKey")` or `"basicAuth"`
(key-issuance only) so Swagger UI's own "Authorize" flow matches the real auth model per-endpoint. Swagger UI persists the entered authorization in the browser (`springdoc.swagger-ui.persist-authorization`).

---

## Key constraints

- Zero direct `*Port`/`*Hook` usage from `platform-commons` — cross-domain composition routes
  through `marketplace-orchestrator` only, same rule `marketplace-app` follows. Enforced by
  `ArchitectureRulesTest.marketplace_app_must_not_depend_on_platform_commons_spi_directly`, scoped
  to also cover `org.ost.restapi..`.
- Must not import a starter's internal `util`/`services`/`repository` package — only
  `platform-commons` contracts. Enforced by
  `ArchitectureRulesTest.marketplace_must_not_import_starter_internals`, scoped to also cover
  `org.ost.restapi..`.
- A bearer value that cannot be authenticated is answered 401 on every path, public reads included; it is never served as anonymous.
- Signing keys are fetched with short timeouts and at a limited rate, so within one window a pass with an unknown key id is refused without a new fetch.
- A pass is accepted only with an expiry, a subject, a configured audience and issuer and an RS256 signature; a key-bound (`cnf`) pass is refused.
- A pass holds no administrator or moderator right and deletes no account, the person's own included.
- A pass writes only with the `marketplace.own` scope and never reaches `/api/api-keys/**`. A new endpoint that manages credentials gets the same refusal.
- `ApiSecurityConfig` creates the rate limit filters and the bearer providers with `new`; none is a Spring component, so none joins the global
  servlet chain outside the `/api/**` security chains.
- HTTP Basic is accepted only by the key-issuance chain: `POST /api/api-keys` takes the
  `Authentication` and reads the actor id from its name (HTTP Basic) while every other authenticated
  endpoint takes `@AuthenticationPrincipal Long actorId` (API key or pass). A Basic header anywhere else
  is ignored and the request is answered 401; a Bearer header on the key endpoint is answered 401
  with a Basic challenge. Never re-enable `httpBasic` on the general `/api/**` chain — a Basic
  principal there reaches bearer-only methods as a null id.
- Hidden feedback (a review or a reply whose moderation status is hidden) is returned without its
  text, and a hidden review also without its rating, for every caller including its author -- the
  same censored placeholder the Vaadin feedback panel shows.
- Every method with an HTTP mapping carries `@Operation(operationId = ...)`: verb + entity in camelCase, unique across the whole API, never changed unless the operation's meaning changes (springdoc's derived names shift as controllers are added, which silently breaks collections, generated clients and MCP tool names). Enforced by `ArchitectureRulesTest.rest_api_operations_must_declare_an_explicit_operation_id` and `rest_api_operation_ids_must_be_unique`.
- Any new endpoint under a prefix that the general chain makes public for GET (advertisements,
  provider-profiles, taxons) must get its own `authenticated()` rule ahead of the public one, because
  a public match leaves the controller without a user id.
- A request or response record that no other class needs is a public static record inside its controller; the error
  bodies live in `org.ost.restapi.api.error`, because the advice there serves every controller.
- `ETagUtil` is the only place that turns a `version` into an `ETag` or reads it from `If-Match`; `id` and `version` are
  never body fields a caller writes, only the path and the header.
- A snapshot restore requires `If-Match` and is delegated to `SnapshotRestoreService` of `marketplace-orchestrator`.
- A paged list endpoint builds its response with `org.ost.restapi.api.paging`, and a `?sort=` allow-list holds `Fields.*`
  constants of the DTO the list query returns. The taxon list is reference data: it returns the whole set, with no paging.
- A `/history` endpoint answers through `ActivityHistorySupport`, so no resource controller maps history itself; every
  response with audit changes, the global timeline included, passes them through its `plainChanges`, so only field and
  media entries go out.
- A `PATCH` endpoint applies the merge patch to its write record with `MergePatchSupport` and saves the merged record
  through the same path as `PUT` where the resource has one.
