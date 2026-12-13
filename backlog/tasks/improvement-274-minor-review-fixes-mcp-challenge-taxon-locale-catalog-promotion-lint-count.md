# improvement-274: Minor review fixes: MCP sign-in challenge, taxon locale, catalog promotion, Playwright lint count

**Type:** improvement — small fixes found by reviews, no new feature.
**Module:** `marketplace-mcp` (`McpLazySignInFilter`, `McpBearerTokenResolver`), `marketplace-app` (`AbstractTaxonManagementView`, `AbstractTaxonFormOverlayModeHandler`, `ProviderProfileCatalogOverlay`), `marketplace-rest-api` and `marketplace-mcp` (`PassDecoderFactory`, `McpPassDecoderFactory`), `playwright/e2e/`, `.env`.
**Priority:** medium — placed at the top of the open list by the owner.
**When:** independent, no blockers.

## Current state

Checked against the code on 2026-12-12:

1. **MCP sign-in challenge.** `McpLazySignInFilter.shouldNotFilter` skips a request that has an `Authorization` header, and `McpBearerTokenResolver.resolve` returns `null` for a header that is not a Bearer token or a Bearer token without a dot. So `Authorization: Basic …` or a Bearer token without a dot on `POST /mcp` reaches the tool and the call goes on to the REST API. The answer the MCP client then gets is expected to be a tool error with HTTP 200 instead of an HTTP 401 challenge; this is not run yet. Security is not affected, the REST API refuses the call.
2. **Taxon locale.** `AbstractTaxonManagementView.refresh` (`getPageByType`) and `AbstractTaxonFormOverlayModeHandler.save` (`findById`) pass `Locale.ENGLISH`, while the advertisement and provider profile query blocks use the current locale. No comment or decision says whether the English names in the management table are intended.
3. **Catalog promotion.** `ProviderProfileCatalogOverlay.proceed` reloads the profile and calls `enrichWithActor` only; `ProviderProfileApiController` also calls `enrichWithPromotion`. `ProviderProfileCatalogViewModeHandler` shows no promotion badge today, so nothing is visible yet.
4. **The CI run failed on the Playwright lint count.** The run `ci-20261212T195210Z-6211-3062012826` of 2026-12-12 (27 minutes) ended `partially_succeeded`: eleven steps passed (`build`, `unit`, `integration`, `e2e`, `api_flows`, `sonar`, `archunit_metrics`, `shellcheck`, `manifests`, `pipeline_metrics`, `docs`) and only `lint` failed, with "ESLint found too many warnings (maximum: 870)": 893 warnings, all `playwright/no-raw-locators`, against the limit `PW_LINT_MAX_WARNINGS=870` in `.env` (set 2026-11-22). Which edits added the 23 is not yet known.
5. **Two copies to keep equal.** `PassDecoderFactory` (REST) and `McpPassDecoderFactory` (MCP) are a deliberate copy of the pass rules because the MCP module may depend on no project module; they differ only in package, visibility and the settings type.
6. **One lookup per card.** `CreationChannelBadgeService.addIfCreatedViaApi` calls `CreationChannelService` once per advertisement or provider profile card, for moderators and administrators only, so one page costs up to a page size of single-row queries; the badge has no batch call.
7. **The advertisement list is not refreshed when its tab is shown again.** `MainView` (the tab selection listener) calls `refreshOnTabSelect()` for the providers and the moderation tab only; `AdvertisementsView` has no such method, and its own change check (`checkForChanges`) runs only after its own overlays close. After a delete and a restore in the Timeline the advertisements tab still shows the old content, and the restore brings the total back to the value the view last saw, so even the refresh button does not appear.

## Why change

Each item is a small gap that stays harmless only while nobody relies on it: an MCP client cannot tell a missing sign-in from a tool failure, the management screens show English names whatever the interface language is, a later promotion badge in the catalog would be wrong after an edit, the CI is red, and the two pass decoders can drift apart.

## Expected benefit

A green lint step, an MCP answer a client can act on, one locale rule for the taxon screens, a promotion status that survives an edit, and a test that fails when the two pass decoders differ, and one creation-channel query per page instead of one per card.

## Approach

1. **Lint first (the CI run failed on it; every other step passed).** Run `bash playwright/run.sh --lint` on the commit before the work of improvement-262 and on the current one, compare the warnings per file, replace the new raw locators with `getByRole`/`getByText`; the limit is not raised unless the owner decides so.
2. **MCP challenge.** Write the test that shows the real answer for `Basic` and for a Bearer token without a dot on a protected tool; if it is not a 401 challenge, let the filter answer 401 with the same challenge it uses for a missing header, keeping `issueApiKey` and API keys working.
3. **Taxon locale.** Ask whether English is intended; if not, take `localeProvider.getCurrentLocale()` in both places.
4. **Catalog promotion.** Add `enrichWithPromotion` to `ProviderProfileCatalogOverlay.proceed` with a test, or record that the badge is out of scope there.
5. **Decoder parity.** A test that builds both decoders from the same settings and checks the same accept and refuse cases.
6. **Badge lookups in one call.** Give the creation-channel read a batch form (ids in, a map out, the pattern of the audit batch methods) and let the card lists ask once per page; or, as the cheaper option, skip the lookup for a viewer who is not privileged, which is already done, and accept one query per card for the privileged ones. Decide by the measured cost of one page.
7. **Refresh the advertisements tab when it is selected (to be decided, not yet safe to assume).** The precedent is `ProvidersView.refreshOnTabSelect()`, a plain `refresh()` that keeps the page and the filter. Add the same method to `AdvertisementsView` and call it from the selection listener of `MainView`. Open questions before doing it: an extra query on every tab switch; the scroll position and the opened cards are lost; the refresh button and `lastKnownTotal` must stay consistent; check that nothing breaks while an overlay is open or a deep link is pending. Prove it with a Playwright step: delete in the list, restore in the Timeline, return to the advertisements tab, the card is there without a manual refresh.

Not in this task: the inline SeaweedFS setup in the compose file next to `scripts/utils/seaweedfs-*.sh` (the stated reason is not confirmed) and the size of the Docker/WSL2 tooling (an opinion, not a defect).

## Related

- [improvement-262](../completed/tasks/improvement-262-assistant-created-content-is-limited-marked-and-reviewable-spam-and-abuse-protection.md) — the work after which the lint count was found over its limit.
- [improvement-271](improvement-271-rest-swagger-postman-and-the-runner-page-sign-in-with-passes-instead-of-api-keys.md) — sign-in with passes instead of API keys, touches the same MCP and REST authentication.

## Operational notes
- token_cost_review: n/a
- token_cost_research: n/a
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
