# improvement-282: One place for text normalization: the HTML sanitizer and the e-mail rule in the orchestrator, and the sanitizer module removed

**Type:** improvement
**Module:** `html-sanitizer-lib` (the module), `advertisement-spring-boot-starter`, `feedback-spring-boot-starter`, `provider-profile-spring-boot-starter` (the callers of the sanitizer), `user-spring-boot-starter` and `platform-commons` (`EmailAddress`), `marketplace-orchestrator` (the target), the root `pom.xml`, `CLAUDE.md`, `README.md` and the rules and navigation files that name the module
**Priority:** medium
**When:** independent, no blockers; improvement-280 node 1.13 comes first (it puts the stripping of single-line text into the orchestrator)

## Current state

Text that a person types is normalized in three different places:

- **HTML text:** the module `html-sanitizer-lib` (168 lines, with two test classes) holds the HTML sanitizer and the cap on the visible text length. Three starters depend on it and call it at the entry of their services: the description of an advertisement, the text of a review and of a reply, the `about` text of a provider profile. The orchestrator does not depend on it.
- **E-mail:** `EmailAddress` in `platform-commons` strips and lower-cases the address when it is built. It is built in five places of four layers: the sign-up dialog (`marketplace-app`), the login limiter (`marketplace-orchestrator`), the REST user controller (`marketplace-rest-api`), the user starter at registration, and the user starter at start-up (the address of the bootstrap administrator in `RegistrationProperties`, and the user lookup of the sign-in in `UserAutoConfiguration`). The port `UserPort.findByEmail` takes the type, and the schema has a check that the stored address is lower case.
- **Single-line text:** after improvement-280 node 1.13 the stripping of a name, a title, a label and a pasted address is one utility in the orchestrator, called by the orchestrator services.

Every write of these values reaches the domain through a service of the orchestrator (the application and the REST adapter hold no write port of a domain); only the start-up of the user starter and the tests call a starter directly.

## Why change

The same kind of rule lives in three places and three layers. The orchestrator is already the one place where the policy of the application sits (the checks of rights were placed there for the same reason), and a separate module of 168 lines exists only to carry the sanitizer to three starters.

## Expected benefit

One place for the policy of how text is stored, one module less (its `pom.xml`, its rules file, its entries in the module list, the documents and the architecture map), and a sanitizer that the orchestrator tests with its own unit tests.

## Approach

Research and a decision with the owner first; each part is a separate step.

- **The HTML sanitizer into the orchestrator.** The code of the module moves into `org.ost.orchestrator.util` (or a package of its own), the orchestrator `pom.xml` takes the two libraries it needs (the OWASP HTML sanitizer and Jsoup), the three starters stop depending on the module and their calls move to the orchestrator services (`AdvertisementSaveService`, the feedback write service, `ProviderProfileSaveService`), the module leaves the root `pom.xml`. Risks to weigh: the cleaning of HTML is a protection against injected markup, so a path that does not pass the orchestrator (another adapter, a test, an import) would store unclean HTML, the same residual gap that was accepted for the checks of rights; the test of the starter that checks the sanitizing with a database becomes a unit test on mocks in the orchestrator.
- **E-mail.** What can move is the building of `EmailAddress` on the request paths. What cannot move is the start-up (the bootstrap administrator is built before any request) and the lookup in the sign-in configuration of the user starter, and the schema check and the type in the port are the recorded decision on how e-mail is stored; a change of it changes that record and the signature of the port in `platform-commons`. The research decides whether any part is worth moving or the type stays as it is.
- **The module and its documents.** If the sanitizer moves, the module is removed with its mentions: the root `pom.xml`, `CLAUDE.md`, `README.md`, its rules file, the rules-loading navigation, the rules of the advertisement and provider profile starters, the README of the advertisement starter, the generated architecture map and model.

## Structure and status

```text
282 One place for text normalization
├─ 1. Research and decision with the owner (sanitizer, e-mail, module), the decision recorded with the decision command   ⬜
├─ 2. The HTML sanitizer into the orchestrator (code, dependencies, calls in three services, tests)   ⬜
├─ 3. E-mail: the part that moves, if any, and the change of the recorded decision   ⬜
├─ 4. The module removed with its mentions in the poms, the documents, the rules and the generated files   ⬜
└─ 5. Closing the task (Operational notes, full suite, move to completed, BACKLOG row, archive, counters)   ⬜
```

## Related

- [improvement-280](../completed/tasks/improvement-280-outside-review-remarks-tab-switch-deleted-author-og-cache-restore-privilege-check.md) node 1.13: the utility for single-line text in the orchestrator, the place chosen there.
- [improvement-111](../completed/tasks/improvement-111-authorization-enforced-in-ui-only-not-at-service-boundary.md): why the checks of rights sit in the orchestrator, the choke point every write passes through, and the residual gap that was accepted.
- [improvement-175](../completed/tasks/improvement-175-shared-sanitizer-stale-id-delete-race.md): why the sanitizer is one shared module.
- Decision records: how user e-mails are stored (lower case, the schema check, the type in the port), and where the checks of rights live.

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
