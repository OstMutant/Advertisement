# improvement-262: Content created by assistants is limited, marked and reviewable (protection against spam and abuse)

**Type:** improvement
**Module:** `marketplace-rest-api/src/main/java/org/ost/restapi/config/ApiWriteRateLimitFilter.java`, `marketplace-rest-api/src/main/java/org/ost/restapi/config/ApiWriteLimitProperties.java`, `marketplace-mcp`, `advertisement-spring-boot-starter`, `provider-profile-spring-boot-starter`, `html-sanitizer-lib`
**Priority:** medium-high
**When:** independent; the sign-in system and the assistant's short-lived pass of [improvement-261](../completed/tasks/improvement-261-one-sign-in-system-for-the-site-ui-the-rest-api-and-web-chat-assistants.md) exist, and measures 1 and 3 below build on them (the pass limits the rights, and the client in the pass tells where an entry came from)

## Current state (checked on 2026-11-15)

- The REST API limits write requests per account: `ApiWriteRateLimitFilter` answers HTTP 429 once one account has sent `maxRequests` POST, PUT, PATCH or DELETE requests within `window`. Defaults of `ApiWriteLimitProperties` (prefix `marketplace.rest-api.write-limit`): 60 requests per 1 minute. Reads and anonymous requests are not counted. The limit counts requests, not created entries, and it is the same for a person and for an assistant.
- The MCP module forwards the caller's API key unchanged and shows a 429 as a readable tool error.
- `AdvertisementService` and `ProviderProfileService` run the description and the "about" text through `HtmlSanitizer.sanitize(...)` with a maximum length before saving (`html-sanitizer-lib`).
- No field in the advertisement or provider profile records says how an entry was created: a search of `advertisement-spring-boot-starter`, `provider-profile-spring-boot-starter` and `auth-spring-boot-starter` for "assistant", "created via" and "created through" found nothing.
- The moderation queue covers feedback only; advertisements and profiles appear immediately.
- Whether Claude, ChatGPT and Gemini always ask the person to confirm a write action: UNVERIFIED (the first research read their documentation; it was not tried with real clients).
- `/mcp` forwards no client address to REST, so every assistant shares the per-address limits on registration and contact reveal.
- API keys keep every right of their owner and are not bound by the limits of an assistant's pass (own content only, 15 minutes, no administrator operation, no key management); whether they stay for scripts or are issued through the sign-in server is undecided.

## Why change

- Web-chat assistants will create content for people ([improvement-257](../completed/tasks/improvement-257-mcp-tool-layer-duplicates-the-rest-api-find-the-simplest-way-to-remove-it.md)). Two things can go wrong:
  - The person says "make 500 advertisements" and the assistant does it.
  - Text the person pasted into the chat hides an instruction, and the assistant follows it.
- The current write limit of 60 per minute allows 3600 entries per hour from one account, and nothing shows a moderator that an assistant created an entry.

## Expected benefit

- A person cannot fill the catalogue through an assistant faster than a set number per hour.
- A moderator sees which entries were created through an assistant.
- Measured by: the number of entries one assistant pass can create per hour (today 3600 at the default limit), and whether an entry carries its source.

## Approach

Carried over from decision 9 of the first research (`backlog/research/mcp-simplify/plan-human.md`), recorded on 2026-11-15 as the working direction. The investigation confirms or corrects each measure.

Measures:

1. The pass reaches only the person's own content: create, change and delete their own profile and advertisements, and read; no administrator or moderator operation even if the person is an administrator. This is decision 6 of the first research, handled in [improvement-261](../completed/tasks/improvement-261-one-sign-in-system-for-the-site-ui-the-rest-api-and-web-chat-assistants.md).
2. A separate, stricter limit on how many things a pass issued to an assistant may create per hour. Today there is one write limit per account answered with HTTP 429 (see Current state); the number for the assistant limit is not decided, and whether it counts created entries or requests is open.
3. Every entry created through an assistant carries the mark "created through an assistant", so moderators see the source. This needs a source field in the advertisement and profile records (a Liquibase change in each owning starter) and the client in the pass (UNVERIFIED until the pass of improvement-261 exists).
4. The chat clients ask the person to confirm write actions by default, according to the Claude, ChatGPT and Gemini documentation (UNVERIFIED that this is always so; not tried with real clients).
5. The site's HTML check already exists (see Current state).

Not solved by design: a bad entry appears immediately, before any review, and can only be removed afterwards. This is the accepted cost of not adding a moderation queue now.

Options to weigh during the investigation (nothing here is decided):
- Where the stricter limit lives: in `ApiWriteRateLimitFilter` keyed by the client in the pass, or in the MCP module. The MCP module must stay free of project dependencies, so the REST API is the natural place.
- Whether the mark is shown to moderators only or to everyone.

Out of scope: the sign-in system and the short-lived pass ([improvement-261](../completed/tasks/improvement-261-one-sign-in-system-for-the-site-ui-the-rest-api-and-web-chat-assistants.md)); a moderation queue for advertisements and profiles (not planned).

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
- adrs_referenced: none
