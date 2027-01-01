# marketplace-rest-api

The external REST API of the marketplace: the `marketplace-orchestrator` use cases over plain HTTP, beside the Vaadin
UI. No persistence and no Vaadin.

## What it provides

- Advertisements and provider profiles: reads and writes, partial update, history and restore; promoted profiles are
  marked, and the default order lists them first.
- Advertisement galleries.
- The category and city catalog.
- Accounts: self-registration, the caller's own account, settings and language, account management by an
  administrator.
- API keys of the caller.
- Contact channels, revealing one, and view counts.
- Reviews of provider profiles, their replies, reports and the moderation queue.
- The global audit timeline.
- Bearer authentication by API key or, when an issuer is configured, a signed pass; reading advertisements, provider
  profiles and the category and city catalog needs none, except their history and contact view counts.
- Optimistic concurrency through `ETag` and `If-Match`.
- `/health` and `/sitemap.xml`.
- An OpenAPI specification and Swagger UI built from the controllers; the rules of each operation are described there.
- A developer-only page that runs the Postman flows of [`docs/api-collections`](../docs/api-collections) against the
  running application, served only when `marketplace.dev-tools.enabled` is true.

## Data flow

A request under `/api` passes one of the security chains of `ApiSecurityConfig`:

- `POST /api/api-keys` takes HTTP Basic, behind `BasicLoginRateLimitFilter`.
- Every other request takes a bearer value, checked by `ApiKeyAuthenticationProvider` (an API key) or by the pass
  decoder and `JwtActorAuthenticationConverter` (a signed pass), or none where the operation is public; an
  authenticated write also passes `ApiWriteRateLimitFilter`, and one that is not open to everyone is authorized by
  `DelegatedWriteAuthorizationManager`.

The controller of the resource then calls its `marketplace-orchestrator` service and answers with the result; a
failure there goes through `ApiExceptionHandler`, while the chains answer their own refusals.

`/health`, `/sitemap.xml` and the flow runner pages that `DevToolsConfig` serves are outside these chains.

## Dependencies

- `marketplace-orchestrator` — every controller that reads or changes data goes through its services, never a domain
  port.
- `platform-commons` — the DTOs and shared types the requests and responses are built from.
- No compile dependency on any starter: they arrive only at `runtime` scope through `marketplace-orchestrator`.
