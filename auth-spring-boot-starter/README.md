# auth-spring-boot-starter

Auto-configures the credential domain: the API-key credential domain — issuance, resolution, listing, and revocation of
per-user bearer API keys, which authenticate callers of the external
`marketplace-rest-api` module; issuing a key itself uses HTTP Basic (see [`marketplace-app/DECISIONS.md`](../marketplace-app/DECISIONS.md) for why a long-lived bearer key
was chosen for scripting) — and the sign-in server, an OAuth 2.0 authorization server that issues signed
passes to the site, web-chat assistants and the REST API (only in a servlet application with `marketplace.auth.server.enabled` true; an `issuer` alone names an external issuer that the REST API trusts).

## What it provides

- Key issuance (`create`) — generates a high-entropy raw key, stores only its SHA-256 hash, and
  returns the raw value exactly once (never retrievable again).
- Key resolution (`resolveActorId`) — hashes an incoming raw key and looks up its owner, used on
  every bearer-authenticated request; best-effort `last_used_at` touch on a successful resolve, written at most once a minute.
- Listing (`listForActor`), revocation (`revoke`), and bulk cleanup (`deleteAllForActor`, called by
  `UserDeleteService` when the owning account is deleted), all scoped to a single actor's own keys.
  `revoke` fails with not-found for an unknown or foreign key, and with an already-revoked error
  (`ApiKeyAlreadyRevokedException`) for a key that is already revoked.
- **SPI implementation:** `SignInClientPort` (called by `marketplace-orchestrator`'s `SignInClientLookupService`) and `ApiKeyPort` (called by `marketplace-orchestrator`'s
  `ApiKeyManagementService`/`UserDeleteService`, which `marketplace-rest-api`'s `ApiKeyController`/
  `ApiKeyAuthenticationProvider` and `marketplace-app`'s account API keys tab go through — this starter
  is never imported directly by any of them).

### Sign-in server (`org.ost.auth.server`)

- **Protocol** (`config/AuthorizationServerConfig`): authorization code with PKCE and consent, token, key set, metadata,
  open dynamic client registration; the chain runs before every other chain and matches only these endpoints.
- **Clients** (`client/`): every self-registered client becomes a public client — authentication method none, PKCE and
  consent required, scope `marketplace.own`, the configured token lifetimes (`ClientSettingsPolicy`). A client whose id is a URL
  is read from its metadata document (`cimd/`): https only, no redirects, 3 s timeouts, 64 KiB at most, blocked
  internal addresses, a 5-minute cache, the stored copy standing in while the document cannot be reached and a 404 or 410
  refusing the client.
- **Passes** (`token/`): the audience is the requested `resource` (default `/mcp`) and `client_id` is added, no role;
  a public client refreshes by `client_id` alone, each refresh token once — a second use revokes the whole grant
  (`RefreshTokenReuseGuard`).
- **Limits** (`limits/OpenEntranceLimitFilter`, `cimd/CimdRegisteredClientRepository`, `cimd/CimdDocumentFetcher`): per client address, the filter counts registrations and each fetch of a client metadata document is counted where it happens, both answered 429 over the limit (`marketplace.auth.limits.*`); at most 8 documents are fetched at once, a refused or unreachable document is remembered for a minute, and a client whose document was found gone or invalid stays withdrawn in the store.
- **The site's own client** (`services/SiteClientRegistrar`, `config/SiteClientProperties`): at start the confidential client `marketplace-site` (id in `platform-commons`' `AuthServerClients`) is stored with its secret hashed, so the site signs in through the server it runs.
- **Consent data** (`services/SignInClientService`, `spi/SignInClientPortImpl`): from the client repository and the pending authorization, the client's name and where that authorization sends the access, the host of a URL client id and the languages the request asked for, for the consent page of `marketplace-app`.
- **Clean-up** (`services/AuthorizationServerCleanupService`, on the shared `app.cleanup` schedule): expired authorizations,
  clients no authorization refers to (never the site client), consents of missing clients and used-token records.

## Data flow

Every operation enters through `ApiKeyPortImpl`, the sole implementation of `ApiKeyPort` — it
delegates every call, unchanged, straight to `ApiKeyService`.

- **Issuance:** `ApiKeyPort.create(actorId, label)` → `ApiKeyService.create` calls
  `ApiKeyHasher.generate()` for a raw 32-byte `SecureRandom` key, hashes it (`ApiKeyHasher.hash`),
  and persists an `ApiKey` row (hash, prefix, label, actor id) via `ApiKeyRepository.save` — the
  raw key is returned to the caller and never stored or logged.
- **Resolution:** `ApiKeyPort.resolveActorId(rawKey)` → `ApiKeyService.resolveActorId` hashes the
  incoming raw key, looks it up via `ApiKeyRepository.findActiveByKeyHash`, and on a hit fires a
  best-effort `ApiKeyRepository.touchLastUsed` before returning the owning actor id.
- **Listing/revocation/cleanup:** `ApiKeyPort.listForActor`/`revoke`/`deleteAllForActor` →
  `ApiKeyService` → the matching `ApiKeyRepository` query, each scoped to the calling actor id;
  `ApiKey.toSummaryDto()` shapes each row into the caller-facing `ApiKeySummaryDto` (never exposes
  the hash or raw key).

## Schema

Liquibase changelog: [`db/auth-changelog/`](src/main/resources/db/auth-changelog/). Table: `api_key` — `actor_id` with **no FK**
(matches this codebase's actor-reference-column convention; a deleted actor's key rows are removed
via `ApiKeyPort.deleteAllForActor`, an application-level cascade, not a DB-level one), `key_hash`
(unique), `key_prefix` (first ~10 chars in the clear, for a human-readable list without ever
re-showing the secret), `label`, `created_at`, `last_used_at`, `revoked_at`.

The sign-in server adds `oauth2_registered_client`, `oauth2_authorization` (with `created_at`),
`oauth2_authorization_consent` and `oauth2_refresh_token_use` (token hash and authorization id of every refresh token
already exchanged) in the same change set, all without FKs. Spring's own schema is followed, with `blob` as `TEXT`, `timestamp` as
`TIMESTAMPTZ` and client id columns 2048 wide because a client's id can be its URL.

## Dependencies

- `platform-commons` — `ApiKeyPort`/`ApiKeySummaryDto`, in their own `apikey.spi`/`apikey.dto`
  packages, and `ApiKeyAlreadyRevokedException` in `apikey.model`, matching every other domain with
  its own Maven starter module.
- No dependency on `user-spring-boot-starter` — `api_key.actor_id` carries no FK, so this
  starter's own Liquibase changelog can run against a database that has never seen
  `user-spring-boot-starter` at all.
- Spring Security's OAuth 2.0 authorization server, Apache HttpClient 5 (reads client metadata documents), Jackson 3 and
  Caffeine for the sign-in server; `platform-commons` also holds `AuthServerSessionKeys`, the session attribute the
  application's login chain shares with the server's own chain.
- Called only by `marketplace-orchestrator`, through `ApiKeyPort` — no Vaadin flow authenticates
  with an API key, which is why this stayed its own starter rather than folding into
  `user-spring-boot-starter` despite the natural credential-domain fit.
