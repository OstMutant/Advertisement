# auth-spring-boot-starter

Auto-configures the credential domain: the API keys of `marketplace-rest-api` callers, and the sign-in server, an
OAuth 2.0 authorization server that issues signed passes to the site, web-chat assistants and the REST API.

## What it provides

- API keys of an account: issue (the raw key is returned once; only its hash and its first characters are kept), resolve
  a raw key to its account, list, revoke and delete all.
- The sign-in server (`org.ost.auth.server`), on in a servlet application when `marketplace.auth.server.enabled` is
  true: authorization code, with PKCE and consent for every self-registered or URL client, open registration of clients
  and client metadata documents, signed passes, which those clients refresh.
- The site's own confidential client, so the site signs in through the server it runs.
- What the consent page shows about a pending authorization.
- Limits per client address on client registrations and metadata-document fetches.
- Scheduled removal of stale sign-in rows.
- **SPI implementations:** `ApiKeyPort`, `SignInClientPort` (`platform-commons`), consumed by
  `marketplace-orchestrator`.

## Data flow

API keys: an `ApiKeyPort` call goes to `ApiKeyPortImpl`, then `ApiKeyService` with `ApiKeyHasher`, then
`ApiKeyRepository` and `api_key`.

Sign-in server: a protocol request enters the chain of `AuthorizationServerConfig`, behind `OpenEntranceLimitFilter`.

- The client is found by `CimdRegisteredClientRepository`: an id that is a URL, when no cached answer covers it, goes
  through `CimdClientResolver`, `CimdDocumentFetcher` (with `CimdDnsResolver` and `CimdAddressPolicy`) and
  `ClientSettingsPolicy`; any other id comes from the stored table.
- A registration passes `ClientSettingsPolicy`.
- An authorization request is read by `DefaultScopeAuthorizationRequestConverter` and checked by
  `LocalhostRedirectUriValidator` and `AuthorizationRequestValidator` (`AllowedResources`).
- A token is made with `ResourceAudienceTokenCustomizer` and `PublicClientRefreshTokenGenerator`; a refresh goes
  through `PublicClientRefreshAuthenticationProvider` and `RefreshTokenReuseGuard`, which records the used token
  through `RefreshTokenUseRepository`.

Without a protocol request: the consent page's `SignInClientPort` call goes to `SignInClientPortImpl` and
`SignInClientService`; at start the site's client goes through `SiteClientRegistrar` to the stored clients; the scheduler of
`AuthorizationServerCleanupConfig` → `AuthorizationServerCleanupService` → `AuthorizationServerCleanupRepository`.

## Dependencies

- `platform-commons` — `ApiKeyPort` and `SignInClientPort` with their types, `AuthServerSessionKeys` (shared with the
  application's login chain), `RateLimiter` (counted through `CounterPort` when a counter starter is installed, in
  memory otherwise) and `CleanupProperties`.
- No Maven dependency on any sibling starter (enforced by this module's own `maven-enforcer-plugin` rule).
