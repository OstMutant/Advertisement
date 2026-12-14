# marketplace-rest-api

The external, non-Vaadin REST API adapter — a sibling to `marketplace-app` rather than a domain
starter, since it delivers the same `marketplace-orchestrator` use cases over plain HTTP instead of
Vaadin's server-push UI. No persistence, no Vaadin dependency, same shape as
`marketplace-orchestrator` itself.

## What it provides

- Full CRUD over advertisements and provider profiles, category/city catalog management, plus user
  self-registration (the response says which role the caller got), admin/moderator-only user listing,
  administrator account management (change a name or role, delete an account) and a caller's own
  language switch — the same `marketplace-orchestrator`
  services `marketplace-app`'s own Vaadin forms call, so a REST write and a UI write go through
  identical validation/authorization/audit behavior.
- Promoted provider profiles inside the one list: the list and the single read carry `promoted`,
  `promotionReason`; `promoted=true`
  keeps only promoted profiles, and the default order lists them first (`sort=promoted,asc` last).
- Bearer authentication for every write: an API key (issuance gated by HTTP Basic) or, when an issuer is configured, a signed pass; reads are public
  (mirroring the existing public Vaadin browsing experience) except the history, which needs a key, and the contact view counts, which need authentication. The caller's own key list hides revoked
  keys unless `includeRevoked=true` is passed, which returns them with a non-null `revokedAt`.
- Optimistic concurrency over HTTP's own mechanism: every `GET .../{id}` returns an `ETag` response
  header carrying the resource's version; every write reads the expected version back from an
  `If-Match` request header — `id`/`version` are never caller-writable body fields.
  Advertisements and provider profiles also take `PATCH` with a JSON Merge Patch body (RFC 7396):
  only the fields sent change, `null` clears an optional field, and the result goes through the
  same validation, permission check and history entry as `PUT`, which stays a full replace.
  `PATCH /api/users/me/settings` changes a caller's own saved pagination-size preferences the same
  way.
- Read-only audit history: a global timeline for administrators and moderators
  (`GET /api/audit/timeline`, filtered and paged), and a `/history` sub-collection on advertisements,
  provider profiles, taxons, users and a caller's own settings, newest first. Administrators and
  moderators see every entry, anyone else only the entries they authored. Each entry can be read as a
  snapshot (`.../history/{snapshotId}`) carrying the recorded state and its version. `POST
  .../history/{snapshotId}/restore` (with `If-Match`) returns the resource to that state through the
  normal save path; a snapshot outside the caller's visible activity is `403`. A soft-deleted taxon
  is restored with `POST /api/taxons/{id}/restore`, which answers `409` when the taxon is not deleted.
- Contacts: a public list of which channels (phone, Telegram, Viber) an advertisement or provider
  profile has, and a public reveal of one channel that records the view and, for Telegram and Viber,
  returns a deep link that opens the chat; reveals are rate-limited per client address and viewer. The channel list of an unknown advertisement or profile answers `404`.
  View counts per channel for the current month are readable by the owner, administrators and
  moderators.
- Advertisement gallery: a public list of an advertisement's photos and video links, and bearer-authenticated upload of photos (JPEG, PNG, WebP, GIF, MP4, WebM; at most 50 MB per file), addition of a YouTube or Vimeo link, and removal of one item. At most 10 items per advertisement. Only the owner, administrators and moderators may change it, and every change is recorded on the advertisement's history.
- Provider-profile feedback: a public, paged list (newest first) and rating summary, one review per user and profile, edits by the author within the edit window, one reply per review written by the profile's owner, and flags that hide a review or reply pending moderation. A hidden review or reply is returned without its text (and a hidden review without its rating).
- Moderation: administrators and moderators can list the queue of flagged reviews and replies
  (`GET /api/moderation/queue`, with full text, filtered, sorted and paged), approve a flagged or
  confirmed entry back to visible, or confirm a flagged entry as a violation that stays hidden. No
  deletion.
- A developer-only flow runner page at `/dev-tools/api-flows/` that runs the Postman collection's
  flows against the running app in the browser. It is served only when `marketplace.dev-tools.enabled`
  is `true` (on in the `dev` profile, switched on for the local Docker stack by
  `deploy-and-run.sh --dev-tools`); with the property off the path is not registered at all and answers
  404. The page files and the collection live in `docs/api-collections` and are packed into this
  module's classpath by the build (`pom.xml` resources), so the page is same-origin with the API.
- A live OpenAPI 3 spec and Swagger UI, generated from these same controllers/DTOs, with
  per-operation descriptions and request examples. The key entered through Authorize is kept in the
  browser across page reloads (persistent authorization), so one issued key can be reused.

## Data flow

Every request enters through one of two `ApiSecurityConfig` filter chains. `POST /api/api-keys` has
its own chain, the only one that accepts HTTP Basic, where `BasicLoginRateLimitFilter` first applies
the sign-in limit it shares with the sign-in page (`LoginAttemptLimiter`). Every other `/api/**` request goes
through the second chain: Spring's bearer token filter reads the `Authorization: Bearer` value and
authenticates it either as an API key (`ApiKeyAuthenticationProvider`) or, when an issuer is
configured and the value is a signed pass, through the pass decoder and
`JwtActorAuthenticationConverter`; both yield the local user id. A Basic header is ignored, and a
request without a valid value is answered 401 with a Bearer challenge. Right after it, `ApiWriteRateLimitFilter` answers 429 with `Retry-After` once one
account has sent more POST/PUT/PATCH/DELETE requests than `ApiWriteLimitProperties` allows
(`marketplace.rest-api.write-limit.*`, 60 per minute by default). A delegated access pass may also create only a limited number of advertisements per account a day (20 by default) and delete only a limited number (10 by default), and, in the same way, create only 5 and delete only 5 provider profiles, set by `marketplace.assistant-limits.created-per-day`, `marketplace.assistant-limits.deleted-per-day`, `marketplace.assistant-limits.profiles-created-per-day` and `marketplace.assistant-limits.profiles-deleted-per-day`; over any of these limits the answer is HTTP 429 with `Retry-After`. API keys and the site UI are not limited by these four. A write carried by a signed pass also needs the `marketplace.own` scope (`DelegatedWriteAuthorizationManager`), and a pass is refused on `/api/api-keys`. From there, each per-resource controller
(`AdvertisementApiController`, `AdvertisementMediaApiController`, `ProviderProfileApiController`,
`TaxonApiController`, `UserApiController`, `ApiKeyController`, `ContactApiController`,
`FeedbackApiController`, `ModerationApiController`) calls straight into the same `marketplace-orchestrator`
service its Vaadin-side counterpart already uses — no intermediate service layer of its own.
`DevToolsConfig` (`config`) serves the flow runner page's static files from the classpath, only under
the property above, outside the `/api/**` chains. `AuditApiController` serves the global timeline, and the `/history` methods of the four resource
controllers read through `ActivityHistorySupport` (`api.audit`) instead of mapping audit data
themselves. A write endpoint builds its save DTO from a nested request record carrying no `id`/`version` field at all
(`id` from the path variable on update, `version` parsed from the `If-Match` header via
`concurrency.ETagUtil`); a read endpoint, and a write endpoint that returns the resource, attaches
the resource's version as an `ETag` response header the same way. Any exception a controller or the orchestrator service throws is caught
centrally by `ApiExceptionHandler` (`api.error`, `@RestControllerAdvice` scoped to
`org.ost.restapi.api`) and mapped to the matching HTTP status. `OpenApiConfig` declares the two auth
schemes Swagger UI's "Authorize" button offers, matching `ApiSecurityConfig`'s real dual-auth shape;
springdoc itself generates the rest of the spec live from the controllers/DTOs, no hand-written copy
to keep in sync.

## Dependencies

- `marketplace-orchestrator` — every controller composes results from this module's services only,
  never a domain `*Port` directly.
- `platform-commons` — the shared DTOs and contracts (`org.ost.platform`) that the controllers and their responses are built from.
- `spring-boot-starter-validation` — the Bean Validation (`jakarta.validation`) constraints on request bodies, checked by the controllers' `@Valid` parameters.
- `spring-boot-starter-security-oauth2-resource-server` — the bearer token filter and the validation of signed passes.
- `nimbus-jose-jwt` — the rate-limited source of the keys that signed passes are checked with.
- `springdoc-openapi-starter-webmvc-ui` — generates `/v3/api-docs`/`/swagger-ui/index.html` live
  from the controllers/DTOs already here; no hand-written endpoint descriptions to keep in sync.
- No dependency on any starter's internal `util`/`services`/`repository` package — enforced by
  ArchUnit the same way as `marketplace-app` (`marketplace_must_not_import_starter_internals`,
  `marketplace_app_must_not_depend_on_platform_commons_spi_directly`, both scoped to also cover
  this module's own `org.ost.restapi..` packages).
