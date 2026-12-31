# marketplace-orchestrator

The application/BFF composition layer between the two UI-shell adapters (`marketplace-app`'s
Vaadin UI, `marketplace-rest-api`'s external REST API) and the domain starters. Owns cross-domain
use-case orchestration a single starter must not perform itself; neither adapter calls a domain `*Port` at all.

## What it provides

- Saving and deleting advertisements and provider profiles together with their assignments and audit record, and the
  advertisement's gallery.
- The category and city catalog, accounts and settings, API keys, contacts, reviews with moderation, history and the
  timeline, for both adapters.
- The rules of who may do what.
- Promotion: which provider profiles are promoted, kept in step with reviews.
- The sitemap and the Open Graph data, cached; a change of an advertisement, a provider profile or a user's profile
  drops what it makes stale.
- The implementations of the hooks the starters call.
- **No `*Port` implementation of its own** — it composes the starters' ports.

## Data flow

A call from `marketplace-app` or `marketplace-rest-api` goes to a service of `services`, which reaches each domain
through its `*Port` and returns the composed result. Saving or deleting an advertisement or a provider profile checks
the caller's rights and runs its domain writes and the audit record in one transaction, then tells the public content
caches which entity changed. Starters call back through the `*Hook` implementations of `spi`. What only an adapter
knows (translations, the locale, the session, the credential of the request) is asked through a forwarder interface of
`spi` that the adapter implements.

Two flows start with no adapter call: the scheduled purge of deleted accounts (`UserCleanupService`) and the recount of
promotions when the application is ready (`PromotionRefreshService`).

## Dependencies

- `platform-commons` — the ports, hooks and DTOs it composes.
- Every domain starter, at `runtime` scope, so the compiler never offers a starter class; this module puts the
  starters on the application's classpath.
- No `JdbcClient` or repository access (enforced by the architecture tests) and no Vaadin dependency.
