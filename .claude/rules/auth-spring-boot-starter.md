---
paths: ["auth-spring-boot-starter/**"]
---

## auth-spring-boot-starter

Auto-configures the credential domain: API keys, and the sign-in server (an OAuth 2.0 authorization server for the site, web-chat assistants and the REST API). The API keys are active whenever the jar is on the classpath; the sign-in server only in a servlet application with `marketplace.auth.server.enabled` true (an `issuer` alone names an external issuer that the REST API trusts).

Java package root: `org.ost.auth`

---

## What it owns

What each class does is its class comment; no list of classes is kept here. Before adding a class or looking for
one, print the list from the code:

    bash .claude/nav/scripts/list-classes.sh auth-spring-boot-starter

Without a shell, search this module's sources for the class comments.

**Autoconfiguration entry point:** `AuthAutoConfiguration` (`org.ost.auth.config`)

---

## Schema

Liquibase changelog: `db/auth-changelog/auth-changelog-master.xml`
Tables: `api_key`, `oauth2_registered_client`, `oauth2_authorization`, `oauth2_authorization_consent`, `oauth2_refresh_token_use`

---

## Key constraints

- `ApiKeyPort`/`ApiKeySummaryDto` live in `platform-commons`'s own `apikey.spi`/`apikey.dto`
  packages, and `ApiKeyAlreadyRevokedException` in `apikey.model` — matching every other domain
  with its own Maven starter module.
- Not folded into `user-spring-boot-starter` despite the natural credential-domain fit: its keys
  authenticate only `marketplace-rest-api` (the external REST API's only auth mechanism), never a
  Vaadin session (`marketplace-app` only lists and revokes the signed-in user's own keys through
  `marketplace-orchestrator`) — a real starter is still the only shape that adds zero
  exceptions to the persistence-stays-in-starters invariant (`marketplace-orchestrator`'s
  `orchestrator_has_no_persistence_access` ArchUnit rule).
- `authLiquibase` bean has no `@DependsOn` on `userLiquibase` — `api_key.actor_id` carries
  no FK, so this starter's own changelog can run against a database that has never seen
  `user-spring-boot-starter` at all.
- `ApiKeyPortImpl` is pure delegation — no business logic inside the port.
- What the consent page names as the receiver comes from the redirect address of the pending authorization (looked up by its consent `state`, for the same client and person), never from the client's registered list or name: registration is open, so both are the client's own claim.
- `touchLastUsed()` is deliberately best-effort: it catches and logs any failure rather than
  propagating, since a failure to update `last_used_at` must never break the request the key is
  authenticating.
- `ProviderManager` tries the next provider after a refusal, so the authorization-request, registration and
  refresh providers are put in place of the stock ones (`AuthorizationServerConfig.replacing`); a stock provider
  left beside them would accept what ours refused.
- The server's bean names `oauth2AuthorizationService`, `oauth2AuthorizationConsentService` and
  `authorizationServerJwtDecoder` are explicit: `authorizationService` is the name of the orchestrator's own service.
- `aud` is written with `Collections.singletonList`: a `List.of` value cannot be read back from the stored claims
  (Spring's JSON type allow-list).
- An authorization request naming no `scope` is given `marketplace.own` when its client may have it, at the point the request is read (`DefaultScopeAuthorizationRequestConverter`): the consent page takes its scopes from the request as read, and with none it can only refuse.
- The authorization-code request provider stays an instance of the library's own class, never a wrapper: the library takes the request validators from it only by that class, and without them the `resource` check silently stops.
- The port of an `http://localhost` redirect address is not compared (`LocalhostRedirectUriValidator`): native clients register it with no port and listen on a free one. Nothing else about any redirect address is relaxed.
- The registration validator accepts any `scope` (`SIMPLE_SCOPE_VALIDATOR`) and `ClientSettingsPolicy` is the one
  place that limits scopes, grants and the authentication method, for registered and URL clients alike. It also refuses a redirect address holding a comma, which the client store would read back as two.
- `RefreshTokenReuseGuard` runs in one transaction, so two uses of one token give one success and one revoked grant,
  and commits the revocation before answering `invalid_grant`.
- The session key of the server's own login session is `AuthServerSessionKeys.CONTEXT_KEY` in `platform-commons`
  (`core`): the application, which sees this starter only at run time, signs people in under it.
- A URL client whose document was found gone or invalid is marked withdrawn in the store; no stored-copy fallback returns a marked client, so a new fallback goes through the same check, and only a successful read clears the mark.
- What a caller can make the server do without signing in is limited per client address, 429 over the limit: registrations per hour by `OpenEntranceLimitFilter`, and document fetches per minute where the fetch happens, in `CimdRegisteredClientRepository` (never by guessing from the shape of a request; over the limit nothing stands in for the fetch, because the caller decides when it is over its limit). A client is looked up by its URL id only during a request, and a page that can use the stored id (`findById`) does, an address that could not be reached is not asked again for a minute, a document fetch takes one of 8 permits (the stored copy stands in when none is free) and a refused document is not fetched again for a minute; `CimdAddressPolicy` also blocks an IPv4 address carried inside a NAT64, 6to4 or IPv4-compatible address.
- The cleanup removes expired authorizations, clients no authorization refers to after `app.cleanup.retention-days`
  (URL clients too, they are stored again when next used; never the site client), consents of missing clients and used-token records older
  than the refresh token lifetime.
