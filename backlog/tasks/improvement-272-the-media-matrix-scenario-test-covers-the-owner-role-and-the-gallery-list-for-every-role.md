# improvement-272: The media matrix scenario test covers the owner role and the gallery list for every role

**Type:** improvement — test coverage of an existing REST area, no production change.
**Module:** `integration-tests` (`src/test/java/org/ost/integrationtests/level3/restapi/AdvertisementMediaMatrixScenarioTest.java`).
**Priority:** 🟢 cheap, low-impact in effort (one test class), placed at the top of the open list by the owner.
**When:** independent, no blockers.

## Current state

`AdvertisementMediaMatrixScenarioTest` covers the REST operations of an advertisement's gallery
(`GET`, upload, video link, item delete under `/api/advertisements/{id}/media`) with: an unknown
advertisement for list, upload and video link; a missing file part; a blank and a too long video
URL; the anonymous caller for video link and item delete; the administrator and the moderator for
upload, video link and item delete. It has no test of the owner (the regular user who owns the
advertisement) and none of another regular user, and the gallery list is read only for an unknown
advertisement. `AdvertisementMediaScenarioTest` covers the owner's whole path and one stranger, but
as a scenario, not per operation and role.

## Why change

`.claude/rules/integration-tests.md` says the `*MatrixScenarioTest` classes cover, per operation,
the roles, validation, `If-Match`, unknown id, conflict and rate-limit cases; the other nine
matrix classes of this folder (advertisement, provider profile, feedback, taxon, user and others)
do so. The class Javadoc used to claim "across the anonymous, owner, moderator and administrator
roles" and was narrowed to the real coverage when the gap was found while syncing the documents of
improvement-262.

## Expected benefit

The role rules of the media operations (who may upload, link and delete, who may list) are pinned
per operation, so a change of the authorization of the gallery fails a matrix test instead of
passing unseen; the Javadoc can say again what the rule says of a matrix class.

## Approach

Add to the existing class, in its style and with its helpers: for list, upload, video link and item
delete, the cases owner, another regular user (forbidden), anonymous (unauthorized where the
operation requires a caller) and the listing for every role (a public read). Check each expected
status against the controller (`AdvertisementMediaApiController`) and the authorization it calls,
and add each case only where the status is a real rule. Option: a parameterized test over the
roles per operation to keep the class short. Update the class Javadoc to what is then covered.

## Related

- improvement-262 (found while syncing its documents; the Javadoc was narrowed there).
- `.claude/rules/integration-tests.md` (matrix classes), `AdvertisementMediaScenarioTest` (owner scenario).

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
