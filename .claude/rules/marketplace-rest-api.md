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

- `HealthController`, `SitemapController` (top-level `org.ost.restapi`) — trivial, unauthenticated
  endpoints
- `org.ost.restapi.api` — the authenticated external-API family: `ApiKeyController` (its key list hides revoked keys unless `includeRevoked=true`),
  `UserApiController`, `AdvertisementApiController`, `AdvertisementMediaApiController`, `ProviderProfileApiController`,
  `TaxonApiController`, `AuditApiController`, `ContactApiController`, `FeedbackApiController`, `ModerationApiController`. Each controller's own request/response records that no
  other class needs are nested as public static records inside that controller (e.g.
  `ApiKeyController.ApiKeyCreateRequest`/`ApiKeyCreatedResponse`,
  `TaxonApiController.TaxonCreateRequest`/`TaxonUpdateRequest`/`TaxonTranslationRequest`,
  `UserApiController.UserCreatedResponse`/`UserSettingsWriteRequest`/`UserUpdateRequest`/
  `LocaleWriteRequest`,
  `AdvertisementApiController.AdvertisementWriteRequest`,
  `ProviderProfileApiController.ProviderProfileWriteRequest` — the two `*WriteRequest` shapes carry
  no `id`/`version` field at all, server-managed via the path variable / `If-Match` header instead)
  rather than living as separate top-level files. Snapshot restore endpoints live in the same
  controllers: `POST …/history/{snapshotId}/restore` on advertisements, provider profiles, taxons and
  users, `POST /api/users/me/settings/history/{snapshotId}/restore` for the caller's own settings,
  and `POST /api/taxons/{id}/restore` for a soft-deleted taxon. Every snapshot restore requires
  `If-Match` (the current version); the restore itself is delegated to `SnapshotRestoreService`
  in `marketplace-orchestrator`.
- `AdvertisementMediaApiController` (`/api/advertisements/{id}/media`) — `GET` list (public),
  multipart `POST` upload (`files` field, `201` with the created items), `POST /videos` (YouTube or
  Vimeo link only, `400` for any other host), and `DELETE /{attachmentId}` (`404` when the item does
  not belong to the advertisement). Limits: 10 items per advertisement, 50 MB per file, types JPEG,
  PNG, WebP, GIF, MP4 and WebM. Delegates to `AdvertisementMediaService` in `marketplace-orchestrator`.
- `org.ost.restapi.api.error` — `ApiExceptionHandler` (`@RestControllerAdvice`) plus its two
  response records, `ErrorResponse`/`ValidationErrorResponse` — kept in their own package rather
  than nested, since the advice maps exceptions from every controller in this module, not owned by
  any single one. `TooManyAttemptsException` maps to 429, with `Retry-After` taken from the
  exception's window when it carries one; `OptionalComponentUnavailableException` (a write to a feature
  whose starter is not installed) maps to 503.
- `org.ost.restapi.api.concurrency` — `ETagUtil`, the sole conversion point between a resource's
  `version` and the HTTP `ETag`/`If-Match` header representation: `withVersion()` sets a response's
  `ETag` (skipped when the version is null), `parseIfMatch()` reads the expected version back off an
  incoming `If-Match` request header. Used by every controller's read (`ETag`) and write
  (`If-Match`) endpoints in `org.ost.restapi.api` — `id`/`version` are never caller-writable body
  fields, only path variable / header.
- `org.ost.restapi.api.paging` — shared list-endpoint plumbing, reused by
  the paginated `list()` methods of `AdvertisementApiController`, `ProviderProfileApiController`,
  `AuditApiController`, `FeedbackApiController`, `ModerationApiController` and `UserApiController`: `SortQueryParser`
  (parses `?sort=field,dir` against a per-controller allow-list built from that domain's own
  response DTO's `Fields.*` constants — an unknown field throws `IllegalArgumentException`, mapped
  to 400 by `ApiExceptionHandler`), `PageLinkHeaderBuilder` (builds the RFC 8288 `Link` header),
  `PagedResponseBuilder` (assembles the final `ResponseEntity` — body plus `X-Total-Count` and
  `Link`). `TaxonApiController.list()` is reference data only — always the full matching set, no
  filter/sort/pagination query params, no dependency on this package.
- `org.ost.restapi.api.audit` — `ActivityHistorySupport`, a Spring component over `AuditQueryService`
  that is the shared read side of every resource's history; its nested records `HistoryEntryResponse`
  and `SnapshotResponse` are the history response shapes; its `plainChanges` turns a list-valued
  change into plain text, so the history and timeline responses carry only field and media entries,
  as their schema declares. Reused by the `/history` methods of
  `AdvertisementApiController`, `ProviderProfileApiController`, `TaxonApiController` and
  `UserApiController` (including `/me/settings/history`), so no resource maps audit data itself.
- `org.ost.restapi.api.patch` — `MergePatchSupport`, a Spring component that applies a JSON Merge
  Patch (RFC 7396) to a controller's own write request record built from the resource's current
  state, rejects a member that is not a field of that record, and validates the result with the
  record's own constraints (`PatchValidationException`, mapped to 400 by `ApiExceptionHandler`).
  Used by `PATCH /api/advertisements/{id}`, `PATCH /api/provider-profiles/{id}` and
  `PATCH /api/users/me/settings`; the merged record then goes through the same save path as `PUT`.
- `org.ost.restapi.config` — `ApiSecurityConfig` (two `SecurityFilterChain`s: `@Order(1)` matching
  `POST /api/api-keys` only, the one chain with HTTP Basic, and `@Order(2)` for the rest of
  `/api/**`, bearer-only (an API key, or a signed pass when `marketplace.auth.issuer` is set), which also requires authentication for `*/history` and `*/history/*` under
  advertisements, provider-profiles and taxons ahead of their public GET rules, lets `POST …/contact/reveals` through publicly, requires authentication for `GET …/provider-profiles/*/contact/views`, refuses a pass on `/api/api-keys/**` and sends every other write through `DelegatedWriteAuthorizationManager`; both coexist with
  `marketplace-app`'s own Vaadin security chain via Spring Security's ordered multi-chain matching), `BasicLoginRateLimitFilter` (on the key-issuance chain, puts the
  orchestrator's `LoginAttemptLimiter` in front of Basic and answers 429 over its limit),
  `ApiWriteRateLimitFilter` (on the bearer chain, answers 429 once one account sends more POST/PUT/PATCH/DELETE requests than `ApiWriteLimitProperties` allows, `marketplace.rest-api.write-limit.*`, 60 per minute by default), `TooManyRequestsResponse` (writes the 429 for both filters, since a filter's exceptions never reach `ApiExceptionHandler`),
  `BearerChallengeEntryPoint` (answers an unauthenticated `/api/**` request with 401 and a Bearer
  challenge), `BearerAuthenticationFailureHandler` (503 when the signing keys cannot be fetched), `InsufficientScopeAccessDeniedHandler`
  (403 `insufficient_scope`), `ApiKeyAuthenticationProvider` (resolves a bearer API key into
  a `PreAuthenticatedAuthenticationToken` carrying a plain `Long` user id and the API key authority — the standard Spring
  Security type for an identity already verified by an external mechanism), `PassDecoderFactory` and
  `JwtActorAuthenticationConverter` (validate a signed pass and turn it into the same token for the local account its issuer and subject name, with its scopes and the delegated-pass authority),
  `DelegatedPassCredentialScope` (implements the orchestrator's `CredentialScopeHook` from the marker authorities, answering both "is a delegated pass" and "is an API request"), `RestApiAuthProperties` (`marketplace.auth.*`, the optional `jwk-set-uri` included), `FilterErrorResponse` (the JSON error body of every refusal decided in the filters), `OpenApiConfig`
  (declares the `bearerKey`/`basicAuth` `@SecurityScheme`s springdoc renders in Swagger UI, matching
  the two chains' real authentication)

- `DevToolsConfig` (`org.ost.restapi.config`) — `@ConditionalOnProperty("marketplace.dev-tools.enabled")`
  `WebMvcConfigurer` that serves the developer-only API flow runner pages (REST and MCP) under `/dev-tools/api-flows/`
  from the classpath (resource handler plus a view controller forwarding the folder to `index.html`);
  with the property off the path is not registered (404). The pages and the Postman collections are
  copied into the classpath by this module's `pom.xml` resources from `docs/api-collections`.

**Autoconfiguration entry point:** `RestApiAutoConfiguration` (`@ComponentScan("org.ost.restapi")`)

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
