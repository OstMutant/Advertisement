# improvement-262: Content created by assistants is limited, marked and reviewable (protection against spam and abuse)

**Type:** improvement
**Module:** `marketplace-orchestrator` (the limits and the source of an entry), `advertisement-spring-boot-starter`, `provider-profile-spring-boot-starter` (a source column each), `platform-commons` (DTOs), `marketplace-rest-api`, `marketplace-app` (the mark for moderators), `marketplace-mcp` (tool descriptions)
**Priority:** medium-high
**When:** independent; the sign-in system and the assistant's pass of [improvement-261](../completed/tasks/improvement-261-one-sign-in-system-for-the-site-ui-the-rest-api-and-web-chat-assistants.md) exist

## Current state (checked on 2026-12-11)

- One write limit per account covers keys and passes together: 60 `POST`/`PUT`/`PATCH`/`DELETE` a minute (`ApiWriteRateLimitFilter`), so one account can create 3600 advertisements an hour.
- A pass is limited to the person's own content, holds no administrator or moderator right, deletes no account and manages no API key. It lasts 15 minutes and carries the claim `client_id` (`ResourceAudienceTokenCustomizer`).
- An API key carries every right of its owner. The MCP module forwards it unchanged, so an assistant connected with a key is not bound by any pass rule.
- One account has at most one provider profile (unique index on `actor_id`), so mass creation concerns advertisements. Reviews (10 a day) and replies (30 a day) are limited already, counted in the service after the row is written (`FeedbackService`).
- Clients register themselves; client registration is limited per address, so a limit keyed by `client_id` can be passed by registering a new client.
- A deleted advertisement is soft-deleted and erased after 90 days (`app.cleanup.retention-days`). The REST API has no operation that restores it; the UI was not checked.
- No field says how an advertisement or a provider profile was created.
- The moderation queue covers feedback only; advertisements and profiles appear immediately.
- The MCP write tools carry the annotations such as `destructiveHint`; whether a chat client then asks the person to confirm is not tested.

## Why change

- The person says "make 500 advertisements", or text they pasted hides such an instruction, and the assistant does it.
- The same hidden instruction can make the assistant delete the person's advertisements, and the person cannot get them back through the API.
- Nothing shows a moderator that an assistant created an entry.

## Expected benefit

- One account creates at most the daily number of advertisements with a pass, instead of 3600 an hour.
- A hidden instruction deletes at most the daily number of advertisements.
- A moderator sees which entries came through an assistant.

## Design (approved by the owner on 2026-12-11)

| Question | Decision | Reason |
|---|---|---|
| What is counted | Advertisements actually created, and separately advertisements deleted | A refused request costs nothing, as for reviews |
| Keyed by | The account | A pass lives 15 minutes; a new `client_id` is free to register |
| Which callers | Passes only. The site UI is not limited; API keys are not covered, they are removed by improvement-271 | No work spent on a credential that is going away |
| Creation limit | 20 a day | No industry number exists; reviews here are 10 a day |
| Deletion limit | 10 a day | Bounds the damage until restore exists |
| Where it lives | `marketplace-orchestrator`, in the advertisement save and delete, in the same transaction, through `RateLimiterFactory` | Shared counters work across instances; the REST filter counts requests, not entries |
| Configurable | A setting for each, raised in the local stack and in CI for seeding | Same as the existing write limit; improvement-270 lists them |
| Answer over the limit | HTTP 429 with `Retry-After` | Existing handling; the MCP module already shows it to the agent |
| The mark | A column (`SITE`, `API`, empty for older rows) set on creation of an advertisement and a profile; the starters receive the value and know nothing about passes | Shows whether an entry came from outside the site |
| Who sees the mark | Moderators and administrators only | It is a moderation signal |
| Confirmation in the chat client | Not counted as protection | Tool annotations are hints a client may ignore |

Accepted limits of the design:
- Until improvement-271 removes API keys, a caller with a key is not counted; its entries are still marked `API`.
- A fixed window lets up to twice the number through at its edge.
- Many accounts mean many budgets; the registration limit is the only bound.
- A bad entry appears before any review and is removed afterwards.

Out of scope: a moderation queue for advertisements and profiles; removing API keys (improvement-271).

## Phases (checked against the code, rules and decisions on 2026-12-11; phases 1 and 2 implemented)

Order: limits (no schema, no UI change), then the mark (schema, one small UI element), then restore (the largest). Each step is approved on its own. A phase is done when `bash scripts/build-and-test.sh --unit --integration --sandbox` and the full Playwright run are green; the next phase starts only then.

### What must not break (checked in every phase)

- The site UI is never limited: both limits act only for a delegated pass.
- `AdvertisementSaveDto`, `ProviderProfileSaveDto` and `AdvertisementFilterDto` do not change, so the forms, the filters, the snapshot mapper and the public REST list stay as they are. A deleted-state field in the public filter would let anyone request deleted rows.
- The public advertisements list, its query bar, cards and deep links do not change.
- No existing REST field changes or disappears.
- Existing Playwright specs pass unchanged; `05` (advertisements), `07` (delete) and `04` (provider profiles) cover the touched flows.

### Findings that shape the plan

1. `CrudRepository.save` writes every column, so a new source column must be carried over from the existing row on update, in both `buildEntity` methods, or the first edit erases it.
2. `AdvertisementInfoDto` and `ProviderProfileDto` are returned by public REST operations, so the source must not be a field of them.
3. The attachment cleanup erases gallery snapshots by their own age (90 days), not by the deletion date. An advertisement deleted today may already have lost the snapshot of its photos.
4. The history tab is visible to moderators and administrators only.
5. Deleting an advertisement removes its category and city assignments; only the audit deletion entry keeps them.
6. A soft-deleted category or city can be assigned again, so restore needs no special case for it.
7. The gallery commit moves files in storage and is the last step of a save: a limit refusal must come before it.
8. In-memory counters do not roll back with the transaction; shared counters do.

### Verified in the existing code (second pass, 2026-12-11)

- All writes of a delete run in one transaction of one transaction manager, with no `REQUIRES_NEW`; both `deleted_at` columns are `TIMESTAMP WITH TIME ZONE`.
- `getLastSnapshot` returns the newest history entry, which after a delete is the deletion entry.
- The `Advertisement` entity has no `deletedAt` field, so an update never touches the deletion mark.
- `TooManyAttemptsException` already answers 429 with `Retry-After`.
- A new dependency of `AdvertisementSaveService` has to be wired into `AdvertisementSaveServiceTest`, `AbstractOrchestratorTransactionTest` and `OptionalStarterAbsenceTest`; their mocked hook answers "not a pass".
- Tests that create advertisements with a pass: `RestJwtAuthenticationTest`, `WebChatScenarioTest`, `McpLazySignInTest`; to confirm by a run that none passes the daily numbers.
- The badge of phase 2 goes into `AdvertisementViewOverlayModeHandler`, `ProviderProfileViewModeHandler` and `ProviderProfileCatalogViewModeHandler`.

### Phase 1: daily limits for passes (done 2026-12-11)

| Step | What | Where |
|---|---|---|
| 1.1 | Done 2026-12-11. A settings record `marketplace.assistant-limits` (`created-per-day` 20, `deleted-per-day` 10) and a component `AssistantWriteLimits` with two limiters from `RateLimiterFactory`; it counts only when `CredentialScopeHook.isDelegatedPass()` | `marketplace-orchestrator/src/main/java/org/ost/orchestrator/config`, `marketplace-orchestrator/src/main/java/org/ost/orchestrator/services` |
| 1.2 | Done 2026-12-11. `AdvertisementSaveService.save`: for a new advertisement, count after the row is written and before the gallery commit | `marketplace-orchestrator/src/main/java/org/ost/orchestrator/services/AdvertisementSaveService.java` |
| 1.3 | Done 2026-12-11. `AdvertisementSaveService.delete`: count after the port delete succeeded, so a stale version costs nothing | same |
| 1.4 | Done 2026-12-11. The create and delete tool and operation descriptions name the daily limit | `marketplace-mcp`, `marketplace-rest-api` |
| 1.5 | Done 2026-12-11. Tests | below |
| 1.6 | Done 2026-12-11. Rules text (the hook now has a second caller), `/record-decision` for the limits | `.claude/rules/marketplace-orchestrator.md`, the hook's Javadoc |

Tests: the 20th creation passes and the 21st gets 429 with `Retry-After`, leaving no row and no stored file; the same for the 10th and 11th deletion; an edit, a stale delete and a rolled back save (shared counters) are not counted; the site UI and an API key are not limited; two clients of one account share the budget, another account has its own; parallel creations never exceed it (shared counters); the MCP tool returns a readable error.

Verification, 2026-12-11: 1421 unit and 1636 integration tests passed; full Playwright run 79 passed, 1 flaky (a provider profile deep link not shown within 10 s, passed on retry), 6 skipped.

### Phase 2: the source mark (done 2026-12-11)

The column is not a property of the entities and no save signature or DTO changes: an update through `CrudRepository.save` writes only mapped properties, so it cannot erase the mark (this replaces finding 1), and `ProviderProfilePort.save` already has four parameters. The owner decided to add the column to the existing `01` change file of each starter, as the project is not in production: an existing database fails the checksum and is recreated (`--reset-only-db`).

| Step | What | Where | Who |
|---|---|---|---|
| 2.1 | Done 2026-12-11. Nullable column `created_via VARCHAR(10)` with `remarks` on `advertisement` and `provider_profile`; older rows stay empty | `01-advertisement-schema.xml`, `01-provider-profile-schema.xml` | Haiku |
| 2.2 | Done 2026-12-11. Enum `CreationChannel { SITE, API }`; both ports get `recordCreationChannel(id, channel)` and `Optional<CreationChannel> findCreationChannel(id)`; repository statements | `platform-commons`, both starters | Haiku |
| 2.3 | Done 2026-12-11. `CredentialScopeHook.isApiRequest()`: true for a pass or an API key; the key provider grants a marker authority `API_KEY` | `CredentialScopeHook`, `DelegatedPassCredentialScope`, `ApiKeyAuthenticationProvider` | main thread |
| 2.4 | Done 2026-12-11. Both save services record the channel on a create, in the same transaction; new `CreationChannelService` answers only a moderator or an administrator, one method per domain | `marketplace-orchestrator` | main thread |
| 2.5 | Done 2026-12-11. A badge "Created through the API" for moderators and administrators, English and Ukrainian | `AdvertisementViewOverlayModeHandler`, `ProviderProfileViewModeHandler`, `ProviderProfileCatalogViewModeHandler` | Haiku |
| 2.6 | Done 2026-12-11. Tests (below) | | Haiku from this list |
| 2.7 | Done 2026-12-11. Module rules, `/sync-docs`, full test run and Playwright | | main thread |

Not added to REST or MCP answers; `/record-decision` is not needed unless the design changes.

Tests: a create in the UI records `SITE`, with a pass and with a key `API`; an edit through the other way and a snapshot restore keep the value; an older row has none; `CreationChannelService` answers a moderator and an administrator and nobody else, a moderator's pass included; no public REST answer contains the field; Playwright, as steps of existing scenarios: spec 05 (a moderator sees the badge on an advertisement created with a key, its owner and an anonymous visitor do not, an advertisement created in the UI has none) and spec 04 (the badge on both provider profile screens, the account view and the catalog overlay).

Verification, 2026-12-11: 1440 unit and 1645 integration tests passed; full Playwright run 80 passed, 6 skipped.

### Phase 3: restore a deleted advertisement

Decided by the owner (2026-12-11): a "Restore" button in the history (Timeline) tab, for moderators and administrators only. No new window, no list of deleted rows, no REST or MCP operation. A person whose advertisement was deleted asks a moderator.

The moderator's path, checked against the code:

| Risk | Fact | What the step does |
|---|---|---|
| The photos are gone | Photo rows are soft-deleted and kept 90 days from the deletion; the storage sweep keeps files that still have a row | Nothing to protect |
| Which photos to bring back (finding 3: the gallery snapshot may be erased) | The delete marks the advertisement and its photos with `NOW()` in one transaction, so their `deleted_at` are equal | Restore the photos whose `deleted_at` equals the advertisement's; no snapshot needed, older deletions work too |
| Categories and city are lost | The assignments are removed; the audit deletion entry keeps their ids; categories and cities are never erased | Assign them from that entry |
| The text is lost | A soft delete does not touch the row | Nothing to restore |
| The owner's account was deleted too | Deleting an account deletes its advertisements | Refuse with a message |
| The button on a row already restored or erased | The Timeline already knows which entities exist | Show it only on a `DELETED` advertisement row whose advertisement does not exist now |
| Two moderators click at once | | The second gets "already restored" |
| The audit starter is absent | There is no history tab | Nothing to do |
| The advertisement starter is absent | The existence check then answers "nothing exists", so every row looks deleted | No button without the starter |

| Step | What | Where |
|---|---|---|
| 3.1 | Port and repository: clear the deletion mark of a deleted advertisement and return its `deleted_at` | advertisement starter, `AdvertisementPort` |
| 3.2 | Port and repository: undelete the photos of an entity deleted at that moment | attachment starter, `AttachmentPort` |
| 3.3 | `AdvertisementRestoreService`, one transaction: moderator or administrator only, active owner, 3.1, 3.2, categories and city from the deletion entry, audit `RESTORED`, refresh the sitemap | `marketplace-orchestrator` |
| 3.4 | The button with a confirmation and a result message, English and Ukrainian; the feed refreshes | `AuditTimelineRowRenderer`, `TimelineView` |
| 3.5 | Tests, module rules, `/record-decision`, `/sync-docs` | |

Tests: restore brings back text, categories, city and exactly the photos present at deletion (a photo removed earlier stays removed), also when the gallery had not changed for more than 90 days; the advertisement is public and in the sitemap; the history shows `RESTORED`. A regular user and a pass of a moderator are refused; a deleted owner, a second restore and an unknown id are refused without a change; a failure rolls everything back. Playwright: a moderator deletes, restores from the history and sees the photos; the button disappears; other history rows are unchanged.

## Sources (read on 2026-12-11)

- OWASP, Excessive Agency (https://genai.owasp.org/llm2026/llm032026-excessive-agency/): thresholds on tool use, human approval for irreversible actions, authorization in the downstream system, logging.
- OWASP API6, Unrestricted Access to Sensitive Business Flows (https://api-security.owasp.org/editions/2023/en/0xa6-unrestricted-access-to-sensitive-business-flows): name the flows that hurt when overused, content creation among them, and limit them.
- GitHub REST rate limits (https://docs.github.com/en/rest/using-the-rest-api/rate-limits-for-the-rest-api): a separate limit for content creation (80 a minute, 500 an hour), one budget for app and personal tokens, `Retry-After`.
- MCP blog, Tool Annotations (https://blog.modelcontextprotocol.io/posts/2026-03-16-tool-annotations/): annotations are hints, not enforcement.

## Related

- [improvement-261](../completed/tasks/improvement-261-one-sign-in-system-for-the-site-ui-the-rest-api-and-web-chat-assistants.md): introduces the assistant's short-lived pass and its limited rights (decision 6).
- [improvement-257](../completed/tasks/improvement-257-mcp-tool-layer-duplicates-the-rest-api-find-the-simplest-way-to-remove-it.md): the web-chat scenario; the umbrella task.
- Decision record "The MCP server is a separate module with no project dependencies that wraps the REST API over HTTP" in [`marketplace-app/DECISIONS.md`](../../marketplace-app/DECISIONS.md).
- [`backlog/research/mcp-simplify/plan-human.md`](../research/mcp-simplify/plan-human.md): the first research plan.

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
- adrs_referenced: ADR-106 (marketplace-app), ADR-107 (marketplace-app)
