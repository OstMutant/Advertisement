# improvement-288: Protection before the public launch: limits, sign-in, privacy, REST and MCP, database

**Type:** improvement
**Module:** `marketplace-mcp/`, `marketplace-rest-api/`, `marketplace-orchestrator/`, `marketplace-app/`,
`platform-commons/`, `auth-spring-boot-starter/`, `user-spring-boot-starter/`, `advertisement-spring-boot-starter/`,
`provider-profile-spring-boot-starter/`, `feedback-spring-boot-starter/`, `promotion-spring-boot-starter/`,
`attachment-spring-boot-starter/`, `audit-spring-boot-starter/`, `contact-spring-boot-starter/`,
`taxon-spring-boot-starter/`, `query-lib/`, `html-sanitizer-lib/`, `integration-tests/`, `pom.xml`
**Priority:** Top
**When:** independent; planned after improvement-286 (library upgrades)

## Current state

A full-project review found 99 problems in 14 groups that matter once strangers can reach the application. The
owner decided to fix every group; one finding (7.6) stays as it is. Nothing is fixed yet. The findings were
checked by reading code; none was reproduced by running.

- REST and MCP: an MCP write can repeat by itself, anonymous callers share or avoid limits, some valid-looking
  input ends in 500, parts of the contract are missing.
- Accounts and sign-in: deleting an account races with other writes and leaves grants and keys behind; the sign-in
  server has robustness and address-check gaps.
- Privacy and rights: the public provider read gives out sign-in e-mails, personal data reaches the log, some
  screens do not re-check the viewer's role.
- Tests and database: several security guards no test proves, missing indexes and constraints.
- REST errors use the project's own format, and new passwords are hashed with bcrypt.

## Why change

Today the application has no public users. After the launch anonymous callers reach the site, the REST API and
`/mcp`, so these gaps become ways to block others, remove bad ratings, keep access after deletion or read personal
data. The error format and the password hash are cheaper to change before anyone depends on them.

## Expected benefit

- One caller cannot block, flood or stall the others.
- A deleted account keeps nothing that works, and deletion does not leave public content behind.
- Sign-in e-mails and other personal data stay out of public answers and the log.
- Every security guard has a test that fails when the guard breaks.
- Bad input gets a 400 with a clear message, in a standard format, and lookups use indexes.

## Approach

1. One group is one step, in the order of "Structure and status"; steps 15 and 16 are the owner's two additions.
   Each step gets its own plan and approval before anything is edited.
2. A finding marked "needs a run" is reproduced before it is fixed. If it cannot be reproduced, say so.
3. Each fix gets a test at the lowest level that can see it (the owner's decision); a new test of a guard fails
   when the guard is removed.
4. Schema changes go through the owning starter's Liquibase changelog with `remarks`.
5. A change to a recorded decision goes through `/record-decision`, edited in place (steps 4, 5, 6, 15 and 16 are
   the likely ones).
6. Choices the owner already made (2026-12-26):
   - G7: "fix: after an approval one flag does not hide the entry again until its text changes (2026-12-26)".
   - G8: "fix: no sign-in e-mail in the public provider list, a ceiling per address on contact reveals, 7.6 stays
     (2026-12-26)".
   - G20: "fix, 16.2 with the rule sentence changed (2026-12-26)".
   - All other groups: fix.
   - REST error answers move to RFC 9457 before the API is open to everyone.
   - Passwords move to Argon2id (needs the BouncyCastle library); existing bcrypt passwords keep working.
   - The shared window base is not done (decided earlier).
7. The full test run (unit, integration, Playwright) and one code review close the task.

## Structure and status

```
1   G26  MCP calls repeat by themselves and never time out                         2 findings   ⬜
2   G6   Limits and body size at the anonymous edge (MCP, REST)                    4 findings   ⬜
3   G7   Moderation can be abused or undone by a race                              3 findings   ⬜
4   G9   Sign-in server robustness                                                10 findings   ⬜
5   G12  Races on deletion, editing and promotion                                 12 findings   ⬜
6   G8   Privacy and access rules                                      12 findings, 11 to fix   ⬜
7   G52  Personal data and caller text in the log, file names, classification      5 findings   ⬜
8   G35  Security guards that no test proves                                      15 findings   ⬜
9   G28  Valid-looking input ends in 500                                           7 findings   ⬜
10  G32  REST and MCP contract gaps                                                5 findings   ⬜
11  G20  Duplication in orchestrator, REST and MCP                                15 findings   ⬜
12  G29  Missing database indexes                                                  5 findings   ⬜
13  G30  Schema constraints and leftover rows                                      2 findings   ⬜
14  G54  Needless database reads                                                   2 findings   ⬜
15  (a)  REST error answers move to RFC 9457                                                    ⬜
16  (b)  Passwords move to Argon2id                                                             ⬜
```

## Findings

### Step 1: MCP calls repeat by themselves and never time out (G26)

Decision: fix (2026-12-26)
Recorded decisions to watch: the MCP server is a separate module that wraps the REST API over HTTP; a failed call
is answered as an error without a retry, and a REST 429 reaches the agent as a readable tool error.
Related open task: none

| ID | Severity | Where | What to do |
|---|---|---|---|
| 8.25 | high | `mcp/.../RestApiClient.java:33` | A call answered 429 sleeps for the whole `Retry-After` (up to a day) and sends the write again by itself. Turn the client's own retry off and return the 429 to the agent (needs a run). |
| 8.26 | medium | `mcp/.../RestApiClient.java:33` | No response timeout and only 5 parallel REST connections for all MCP users. Set timeouts and size the connection pool (needs a run). |

### Step 2: Limits and body size at the anonymous edge (G6)

Decision: fix (2026-12-26)
Recorded decisions to watch: a successful attempt never stays counted against a rate limit; the forwarded-headers
setting makes limits see the real client address; in a cluster the MCP server runs without sessions.
Related open task: 270 (near: a page where an administrator sees the rate limits)

| ID | Severity | Where | What to do |
|---|---|---|---|
| 7.1 | medium | `mcp/.../RestApiClient.java:69` | All MCP callers reach REST from the loopback address, so anonymous callers share one registration and reveal limit. Hand the caller's address to REST in a form REST trusts only from the MCP server. |
| 7.3 | medium | `mcp/.../McpLazySignInFilter.java:58` | Any `Authorization` header skips the 64 KiB body limit. Cap every `/mcp` body; the MCP rules say this filter never reads such a body, so cap it elsewhere or change that rule with the owner's yes (memory effect needs a run; re-check after 286). |
| 7.4 | medium | `marketplace-app/src/main/resources/application.yml:32` | Anonymous MCP sessions are not evicted when idle; at the default cap new clients get 503. Set idle eviction (the cluster already runs without sessions). Library defaults were not verified; re-check after 286. |
| 7.7 | low | every `getRemoteAddr()` key | Limits use the full IPv6 address, so one /64 network avoids them. Key every address limit on the /64 in one shared way (sign-in, registration, reveals, client registration and fetch). Matters only if reachable over IPv6. |

### Step 3: Moderation can be abused or undone by a race (G7)

Decision: fix: after an approval one flag does not hide the entry again until its text changes (2026-12-26)
Recorded decisions to watch: hiding on one flag is intended; a rule that concurrent transactions can break takes a
transaction-scoped advisory lock before the statement that reads (for the race).
Related open task: none

| ID | Severity | Where | What to do |
|---|---|---|---|
| 7.2 | medium | `feedback/.../FeedbackService.java:245` | Any signed-in user, the reviewed owner included, hides a review or reply with one flag, again after approval. Remember the approval: one flag then does not hide the entry until its text changes. |
| 8.3 | medium | `feedback/.../FeedbackService.java:107`, `:198` | An edit overlapping a report writes the old status back and cancels the report. The edit must not overwrite a newer status. |
| 19.205 | low | `ReportReasonDialog.java:21`; `FeedbackAccessService.java:163`, `:171` | The server stores a report reason of any length. Put `@Size`/`@NotBlank` on `reason` of `FeedbackService.flagFeedback`/`flagComment` (on the port nothing enforces it), one constant in `platform-commons`, 2000 as REST has today (site path needs a run). |

### Step 4: Sign-in server robustness (G9)

Decision: fix (2026-12-26)
Recorded decisions to watch: the sign-in server decision promises rotation of renewal passes with reuse detection
and says nothing about account deletion; closed task 261.
Related open task: 133 (entry 53, near: the client lookup caches refusals)

| ID | Severity | Where | What to do |
|---|---|---|---|
| 8.9 | medium | `auth/.../CimdRegisteredClientRepository.java:119` | A client document with long values answers 500 on every sign-in and refresh. Check the lengths and refuse the document with a normal error. |
| 8.11 | low | `auth/.../ResourceAudienceTokenCustomizer.java:43` | A resource named only at the token request is lost on refresh. Keep it with the grant so a refreshed pass has the same audience. |
| 8.14 | low | `auth/.../AuthorizationServerCleanupRepository.java:26` | The nightly cleanup can delete a client that is still cached, breaking a sign-in. Do not delete such a client, or drop it from the cache. |
| 8.15 | low | `auth/.../CimdRegisteredClientRepository.java:119-123` | With two replicas the first use of a client can answer 500 when the other commits between the find and the uniqueness count. Treat that refusal as "already stored". |
| 7.13 | low | `auth/.../cimd/CimdClientResolver.java:27` | Redirect schemes are only deny-listed, so plain `http://` to any address is accepted. Allow `http` only for `localhost` and loopback addresses. |
| 17.42 | medium | `auth/server/token/RefreshTokenReuseGuard.java:44-53`, `:63` | A refresh beside a reuse revocation writes the revoked grant back. Lock the grant row (`FOR UPDATE`) before claim and revocation, `invalid_grant` when gone; put `/oauth2/revoke` under the same lock (needs a run). |
| 17.43 | low | `orch/UserDeleteService.java:31-43`, `RefreshTokenReuseGuard.java:44` | Grants survive account deletion and refresh without end. Delete the subject's grants and consents with the account (new `auth.spi` port, a collaborator service, a read of the subject by account) and make the guard refuse and revoke when `findActorId` is empty. Closes 13.12. |
| 19.106 | low | `app/.../SubjectAuthenticationProvider.java:44` | The client IP address is stored in clear with each grant. Set details without an address, or clear them after the manager returns (`ProviderManager` copies them back), and change `SubjectAuthenticationProviderTest.java:81`. |
| 19.107 | low | `auth/.../AuthorizationServerBeans.java:47-49` | Refresh, access and ID tokens are stored in clear. No small fix exists: an own authorization service that hashes, or column encryption; choose at this step. |
| 19.301 | low | `auth/.../cimd/CimdAddressPolicy.java:62` | An AAAA answer `::ffff:<private IPv4>` passes the address check. Unwrap the mapped form, block all of `64:ff9b:1::/48`, test with `Inet6Address.getByAddress("h", bytes, -1)`, update Javadoc and auth rules (the connection needs a run). |

### Step 5: Races on deletion, editing and promotion (G12)

Decision: fix (2026-12-26)
Recorded decisions to watch: one advisory lock per transaction, and no row lock where the row may not exist (the
shared fix locks the account row, so this record needs an edit); a deleted account holds no rights; restore is
refused for a deleted owner; cleanups run in every instance without a lock; a recount at start-up heals anything
missed in the "top rated" badge.
Related open task: 133 (entry 40, near), 271 (near 17.40: it removes API keys; if done first, the key part of 17.40
goes away)

| ID | Severity | Where | What to do |
|---|---|---|---|
| 8.12 | low | `orch/.../AdvertisementSaveService.java:52` | An advertisement created during account deletion stays public and blocks the purge. Use the shared account lock below. |
| 8.13 | low | `orch/.../PromotionRefreshService.java:58` | Overlapping review changes leave a wrong "top rated" placement. Same fix as 19.401. |
| 8.23 | low | `ProviderProfileSaveService.java:50`, `UserDeleteService.java` | A provider profile created during account deletion stays public and blocks the purge. Use the shared account lock. |
| 8.24 | low | `AdvertisementSaveService.java:136`, `ProviderProfileSaveService.java:133` | Delete and edit at once can deadlock (opposite row order, when the edit changes assignments or gallery). Use one order; an administrator's edit locks the owner's row too. |
| 13.9 | low | `UserRepository.java:158` | A just-deleted account can still be edited by a racing administrator, with no audit row. The update matches live rows only, or the soft delete raises the version. |
| 17.40 | medium | `auth/apikey/services/ApiKeyService.java:30`, `orch/ApiKeyManagementService.java`, `orch/UserDeleteService.java:41` | A key issued during the deletion survives it and the purge and works for good. Take the account lock when creating; `ApiKeyAuthenticationProvider` also refuses a key of an inactive account. |
| 17.41 | low | `orch/FeedbackAccessService.java:163`, `:171`; `orch/UserProfileService.java:68`, `updateLocale` | Report, settings and language never check that the caller is active. Call `requireActive` first (this covers the settings restore). |
| 17.44 | low | `orch/AdvertisementRestoreService.java:79-82` | A restore during the owner's deletion leaves a public advertisement of a deleted owner. Take the owner's `FOR SHARE` lock in place of `findActiveById`. |
| 17.45 | low | `orch/ProviderProfileSaveService.java:50` | An administrator can create a profile for an already deleted account (an open form is enough). Take the account lock on the target when creating. |
| 17.46 | low | `user/services/UserService.java:145-151` | The purge in two instances can deadlock, because each deletes in its own order. Delete in sorted id order (needs a run). |
| 17.48 | low | `UserIdentityService.java:24-26`, `SubjectAuthenticationProvider.java:42` | A sign-in during deletion can fail with `NoSuchElementException` or leave an identity row. Lock the account in `subjectFor`; "not active" is a normal failed sign-in (needs a run). |
| 19.401 | low | `orch/.../PromotionRefreshService.java:39-50`, `PromotionPlacementService.java:26-31` | The start-up recount can overwrite a newer badge. One transaction around lock, read and write (start-up and single apply); lock from a new promotion port method; `entityRemoved` takes it before its delete; update the lock record. |

Shared account lock (8.12, 8.23, 17.40, 17.44, 17.45, 17.48):

- Writers call a port method (for example `UserPort.lockActive(id)`, `FOR SHARE` on the live account row) first in
  each transaction that creates something owned by an account. It runs in the caller's read-write transaction
  (`Propagation.MANDATORY`; the user port is read-only by class).
- The deletion takes `FOR UPDATE` first, before it lists the advertisements. Lock order: administrators lock,
  account row, owned rows; account deletions then run one at a time.
- `FOR KEY SHARE` or a foreign key does not work, because the soft delete does not conflict with it.
- The report's section on the account lifecycle races proposes the two-transaction tests.

### Step 6: Privacy and access rules (G8)

Decision: fix: no sign-in e-mail in the public provider list, a ceiling per address on contact reveals, 7.6 stays
(2026-12-26)
Recorded decisions to watch: 7.6 is a recorded trade-off; only health and metrics of the actuator are exposed, only
health is public, the rest is for administrators; a REST list carries the fields the site shows every visitor (the
advertisement author's e-mail is public by design).
Related open task: none

| ID | Severity | Where | What to do |
|---|---|---|---|
| 7.5 | low | `orch/.../ProviderProfileDisplayEnrichmentService.java:71` | Anonymous `GET /api/provider-profiles` returns every provider's sign-in e-mail; the site shows none. Remove it. The public `GET /api/provider-profiles/{id}` returns it too (`ProviderProfileApiController.java:128-132`, `:214-216`): confirm with the owner that it goes there as well. |
| 7.8 | low | `orch/.../ContactRevealService.java:53` | The reveal limit is keyed on address plus viewer, so it multiplies with accounts. Add a ceiling per address, with the address key of 7.7. |
| 7.9 | low | `app/.../dialogs/SignUpDialog.java:100` | The sign-up form tells whether an e-mail is registered without counting an attempt. Count the check, or leave the answer to `register`; the limiter's record describes this check. |
| 7.12 | low | `app/.../config/SecurityConfig.java:62` | A demoted administrator keeps actuator access until the session ends. Check the current role on each request. |
| 7.14 | low | `rest-api/.../error/ApiExceptionHandler.java:134` | A 500 returns the raw `IllegalStateException` message. Answer a fixed text and log the cause. |
| 1.16 | medium | `ProviderProfileSaveService.java:80` | The SUPPORT role rule is enforced by catching any `IllegalStateException`. Catch or check something specific. |
| 1.17 | medium | `UserApiController.java:107`, `UserProfileService.java:105` | The user-list rights check sits in the controller and the service checks nothing. Move it into the service (with 19.202). |
| 19.201 | low | `AccountOverlay.java:130`, `:137`; `orch/UserProfileService.java:39`, `:63` | The account overlay opens any account for a viewer who lost the role. Check `canViewUserAccount` in `openFor`/`openForEdit` before `launchSession` and in `openSection` (inside `switchTo` is too late); an acting user in the read is stronger (needs a run). |
| 19.202 | low | `UserPickerField.java:152`; `TimelineQueryBlock.java:82`; `orch/UserProfileService.java:109`, `:113` | The Timeline user picker keeps listing all accounts after the role is lost. `requireIsPrivileged(actingUserId)` inside the list and count methods (needs a run). |
| 19.203 | low | `SettingsFormModeHandler.java:150`; `orch/AuditQueryService.java:36` | Settings history is requested in the name of the viewed account. Pass the current user id. |
| 19.204 | low | `FeedbackReplyPanel.java:123`; `orch/FeedbackCommentWriteService.java:39`, `:62` | On a reply edit the author check compares the author with itself. Always pass the current user id. |

Rejected, not to be done: 7.6 (a recorded trade-off; the owner decided it stays)

### Step 7: Personal data and caller text in the log, file names, no data classification (G52)

Decision: fix (2026-12-26)
Recorded decisions to watch: the log line form `<Entity> <action>: id={}`; closed task 261 cleans the client id
before logging; closed task 281 builds the viewer caption from the file name.
Related open task: none

| ID | Severity | Where | What to do |
|---|---|---|---|
| 19.103 | low | `marketplace-app/src/main/resources/application.yml:70-74`; whole repository | No classification of data and no rule for what is logged, kept or read. One table (level, retention, may be logged), one rule for log statements, a retention setting where the log is kept. |
| 19.104 | low | `user/.../UserService.java:158` | Registration attempts write the e-mail to the log, refused ones too. Log `User register: id={}` after the save. |
| 19.105 | low | `audit/.../AuditLogRepository.java:236` | An unreadable snapshot logs its first 120 characters (name, e-mail). Log the row id and the exception class; pass the id into `parseSnapshot`. |
| 19.110 | low | `attachment/.../AttachmentService.java:79`, `AttachmentGallery.java:351`, `AdvertisementMediaApiController.java:107` | The caller's file name is logged (REST, MCP and failed UI uploads) and shown to visitors. Drop it from the log, or log after the save (no id exists at the line). The file name stays visible to visitors as the viewer caption (owner, 2026-12-26); only the log changes. |
| 19.302 | low | `attachment/.../AttachmentService.java:79` | A file name with an encoded line break forges log lines. Same line as 19.110: drop the name, or replace control characters as `RefusedSignInViewResolver.forLog` does (the starter cannot import it). Needs a run. |

### Step 8: Security guards that no test proves (G35)

Decision: fix (2026-12-26)
Recorded decisions to watch: the sanitizer module sanitizes on every write; the sign-in server decision forbids a
pass to manage API keys and asks for own tests of renewal passes; closed task 261.
Related open task: 271 (near T6: it removes API keys)

| ID | Severity | Where | What to do |
|---|---|---|---|
| V1 | high | `html-sanitizer-lib/.../HtmlSanitizerTest.java:14` | Only script tags are tried. Add event-handler attributes and `javascript:` links (guard `HtmlSanitizer.java:13-16`). |
| V28 | medium | `integration-tests/.../level1/auth/CimdDocumentFetcherTest.java:170` | The response timeout alone satisfies it, so a broken overall deadline passes. Test with a trickling server (`CimdDocumentFetcher.java:75`). |
| V39 | medium | `integration-tests/.../level1/auth/ResourceAudienceTokenCustomizerTest.java:80` | The default audience on refresh is untested. Do a refresh and check the audience (`ResourceAudienceTokenCustomizer.java:42-43`). |
| T6 | - | `RestJwtAuthenticationTest.java:149` | No test that a delegated pass cannot issue an API key. Post a signed pass to `POST /api/api-keys`, which has its own chain. |
| P17 | medium | `consent.html:37-41` | Consent "Deny" is never submitted. Submit it and check that no code is issued and the client gets a proper refusal. |
| V78 | low | `integration-tests/.../level1/auth/CimdRegisteredClientRepositoryTest.java:105` | Cache and refusal expiry are never reached. Make time injectable and advance it. |
| V80 | low | `integration-tests/.../level1/auth/RefreshRotationIntegrationTest.java:188` | Overlap of two refreshes is not forced. Hold one until the other has run. |
| V100 | low | `integration-tests/.../level3/auth/AuthorizationServerLimitsTest.java:39` | A limit shared by all addresses passes. Use up one address and show a second still passes (registration and fetch). |
| V108 | low | `marketplace-app/.../services/auth/SubjectAuthenticationProviderTest.java:153` | A non-atomic attempt limiter could pass. Force the parallel calls to overlap. |
| V110 | low | `marketplace-app/.../tabs/moderation/ModerationViewTest.java:79` | Cards could stay after rights are lost. Fill the list first, then revoke and refresh. |
| V111 | low | `marketplace-app/.../tabs/timeline/TimelineViewTest.java:50` | Audit rows could stay after access is lost. Fill the feed first. |
| V114 | low | `marketplace-orchestrator/.../ProviderProfileSaveServiceTest.java:231` | Clearing every contact field of an existing contact is untested, so removed numbers could stay public. Add the case. |
| V121 | low | `marketplace-orchestrator/.../AssistantWriteLimitsTest.java:39` | The length of the daily window is never asserted. Assert one day. |
| V123 | low | `marketplace-orchestrator/.../LoginAttemptLimiterTest.java:84` | A non-atomic check-then-count could pass. Force the overlap, not only a latch. |
| V134 | low | `marketplace-rest-api/.../ContactApiControllerTest.java:88` | No test uses two addresses against one reveal limit, so a fixed client address would pass. Add one. |

### Step 9: Valid-looking input ends in 500 (G28)

Decision: fix (2026-12-26)
Recorded decisions to watch: none
Related open task: 282 (near 13.6: one place for text normalization, the sanitizer moves)

| ID | Severity | Where | What to do |
|---|---|---|---|
| 8.20 | medium | `user/.../UserService.java:159`, `SignUpDto.java:15` | A password over 72 bytes passes validation (limit 255) and registration then always fails. Refuse it with a field error; step 16 removes the 72-byte limit, so decide there whether the check stays (needs a run). |
| 8.21 | medium | `TaxonAssignmentService.java:61`, `TaxonApiController.java:180` | A null element in `categoryIds` or `translations` answers 500. Refuse it by validation. |
| 8.32 | low | `RestApiClient.java:58`, `AdvertisementMediaTools.java:49` | A malformed `contentType` throws past the tool error handling (the framework still makes an error result). Answer the tool's own readable error. |
| 13.6 | medium | `HtmlSanitizer.java:18` | Sanitized text can outgrow `VARCHAR(20000)` and the save answers 500. Check the length after sanitizing and answer a field error. |
| 13.7 | low | `TaxonApiController.java:198`, `AdvertisementMediaApiController` | A long locale or file name answers 500, and an unsupported locale is stored for good. Validate length and supported locale. |
| 13.8 | low | `SqlCondition.java:28-35` (`like()`), `TextNormalizationUtil` | A NUL character probably answers 500, also to anonymous callers. Not confirmed: needs a run against PostgreSQL first. |
| 19.303 | low | `query-lib/.../filter/SqlCondition.java:46`, `:50` | A date filter outside PostgreSQL's range answers 500 to an anonymous caller. Declare a minimum and a maximum on the filter DTOs, with 13.8 (needs a run). |

### Step 10: REST and MCP contract gaps (G32)

Decision: fix (2026-12-26)
Recorded decisions to watch: in a partial update `null` clears an optional field, and a bad value answers with the
same field errors as `PUT` (X5 does not).
Related open task: 260 (near: the REST API describes itself completely)

| ID | Severity | Where | What to do |
|---|---|---|---|
| 8.22 | low | `TaxonAssignmentRepository.java:98` | An empty `categoryIds=` returns nothing instead of everything. Treat it as no filter, at the caller. |
| 8.28 | medium | `ETagUtil.java:12` | The ETag is only the row version while the body carries media and names, so a conditional GET answers 304 with old data. Let the cache check cover the body and keep `If-Match` working (needs a run). |
| 8.30 | low | `SortQueryParser.java:24` | An unknown sort direction is silently ascending. Answer 400. |
| 8.31 | low | MCP `AdvertisementTools.java`, `ProviderProfileTools.java`, `TaxonTools.java` | MCP lists lack REST's date filters (taxons have none) and MCP write tools lack `locale`. Add them. |
| X5 | low | `MergePatchSupport` | `{"adsPageSize": null}` answers the general 400 instead of the field error. Answer the field error. |

### Step 11: Duplication in orchestrator, REST and MCP (G20)

Decision: fix, 16.2 with the rule sentence changed (2026-12-26)
Recorded decisions to watch: MCP stays a separate module without project dependencies; the REST API carries no
hypermedia; the REST write limit is documented with `@ApiResponse` (still true with 16.2);
`.claude/rules/marketplace-rest-api.md` asks for the security annotation on every endpoint (the sentence changes).
Related open task: 260 (near)

| ID | Severity | Where | What to do |
|---|---|---|---|
| 1.9 | medium | `AdvertisementsView.java:240`, `ProvidersView.java:165`, two REST controllers | Each adapter composes the list enrichment. Add list and provider `enrich` to the orchestrator. |
| 1.13 | medium | `ApiExceptionHandler.java:46`, `:71` | Nine handlers with two bodies. One `@ExceptionHandler` per status with a class list. |
| 1.14 | medium | `DelegatedWriteAuthorizationManager.java:17` | Own code for what `AuthorizationManagers.allOf/anyOf/not` provide. Use them; it is a security rule, keep every test case. |
| 1.15 | medium | `ActorLookupService.java:21`, `UserProfileService.java:32` | A mandatory port treated as optional, and two services for the same user reads. Merge. |
| 1.27 | low | `UserProfileService.java:75` | Six copies of one page-size rule. Keep one. |
| 1.28 | low | REST controllers | "Load, enrich, set ETag" repeated. One method. |
| 1.29 | low | at least eight places in orchestrator and REST | "Provider profile or not found" written each time, wording differs. One place. |
| 1.30 | low | `mcp/.../ToolResults.java:84` | Write results carry an always empty `location` that tool texts apologise for. Remove both. |
| 1.31 | low | `RestApiClient.java:48` | Positional nulls at the call sites. Give the calls clear forms. |
| 1.32 | low | MCP `*Tools.java` | Shared sentences copied about 15 times. Use `ToolDescriptions`. |
| 1.33 | low | `SitemapService.java:43`, `:65` | Two entry builders and paging loops. Keep one (same file as 13.13). |
| 1.34 | low | `ProviderProfileSaveService.java:90`, `:153` | The profile snapshot is built two ways, with `orElse(null)` in intermediate code. Build it once. |
| 1.35 | low | `AuditApiController.java:54`, `ModerationApiController.java:59` | Default sort applied by hand. Use the `SortQueryParser` overload. |
| 1.36 | low | `ETagUtil.java:16` | Parser and its only production caller can be one method; `ETagUtilTest.java:13-19` calls the parser, so the test changes. |
| 16.2 | - | the eight controllers of `marketplace-rest-api` | 30 writes repeat the 429 "Write limit reached" and the key requirement. One annotation carries both; leave the operations with another 429 text; compare `/v3/api-docs` before and after; change the rule sentence. |

### Step 12: Missing database indexes (G29)

Decision: fix (2026-12-26)
Recorded decisions to watch: the moderation queue filters, sorts and pages in SQL; audit window functions order by
id, not by `created_at`.
Related open task: 003 (deferred performance), 021 (its item A, a unique snapshot version, is meant to join any
change of the attachment schema)

| ID | Severity | Where | What to do |
|---|---|---|---|
| 13.3 | medium | `01-auth-schema.xml:75` | No index for any token lookup; every refresh scans the table. Add them. |
| 13.4 | medium | `01-audit-schema.xml:35`, `01-attachment-schema.xml:71` | "Newest or previous by id" queries do not match indexes ordered by `created_at`. Index by id. |
| 13.5 | low | `FeedbackRepository.java:154` | The moderation queue reads all reviews and replies; no index on the status. Add it. |
| 13.11 | low | `contact_view`, `attachment_snapshot`, `oauth2_refresh_token_use`, `fk_user_deleted_by` | Nightly purges and the user self-reference have no index. Add them. |
| 13.13 | low | `SitemapService.java:65` | The site map loads full descriptions with OFFSET paging. Load only what the map needs and page without OFFSET. |

### Step 13: Schema constraints and leftover rows (G30)

Decision: fix (2026-12-26)
Recorded decisions to watch: none
Related open task: none

| ID | Severity | Where | What to do |
|---|---|---|---|
| 13.10 | low | feedback, advertisement and provider profile changelogs | Enum values and the 1-5 rating have no CHECK. Add the constraints. |
| 13.12 | low | `AuthorizationServerCleanupRepository.java:35` | Consent rows of deleted users are never removed. Step 4 (17.43) closes it; verify here. |

### Step 14: Needless database reads (G54)

Decision: fix (2026-12-26)
Recorded decisions to watch: the audit decision resolves names outside the projections and rejects per-row
secondary queries.
Related open task: none

| ID | Severity | Where | What to do |
|---|---|---|---|
| 19.501 | low | `AuditTimelineRowRenderer.java:165`, `:262`; `AdvertisementAuditEnrichService.java:109`, `:122` | History reads the same photo state for every row with an unchanged gallery (about 199 queries at 100 entries). Read once per snapshot id, add a batch `findChangesByIds` to the attachment audit port, keep it in the per-list row context; this covers REST and MCP. |
| 19.504 | low | `user/.../UserRepository.java:87`, `:91`, `:108`, `:148`, `:210` | The password hash is read on almost every account read, then dropped. Reads ending in `UserDto` or a snapshot select no hash (`findById` gets its own query); only the sign-in's `findByEmail` keeps it. Do with 1.69 (task 290). |

### Step 15: REST error answers move to RFC 9457 (a)

Owner's choice (2026-12-26): move before the API is open to everyone.

- Today: `ErrorResponse(message)` and `ValidationErrorResponse(fieldErrors)` in `marketplace-rest-api`, written by
  `ApiExceptionHandler`, and by the security filters and handlers in `config` (for example `FilterErrorResponse`).
- Answer `application/problem+json` with `type`, `title`, `status`, `detail`; keep the field errors as an extra
  member; no implementation details in any answer (see 7.14). Spring's `ProblemDetail` is the ready type.
- MCP reads `message` from the body (`ToolResults.java:130`) and writes its own fallback bodies with it
  (`RestApiClient.java:24-25`); change both, without a project dependency.
- Update the API description, the tests that read `message` or `fieldErrors` (REST unit tests, integration
  scenarios), any reader in `docs/api-collections/` and Playwright, and the REST rules that name the two records.
- Record the decision.

### Step 16: Passwords move to Argon2id (b)

Owner's choice (2026-12-26): move to Argon2id; existing bcrypt passwords must keep working.

- Today: `UserAutoConfiguration.java:70` uses the delegating encoder, so hashes are stored as `{bcrypt}...`; the
  bootstrap administrator's hash from configuration is bcrypt too.
- Keep the delegating encoder and make Argon2id the one for new hashes; `{bcrypt}` hashes still verify.
- Add the BouncyCastle library (version and `pom.xml` comment by the project's conventions).
- The sign-in server uses the encoder too (`AuthorizationServerBeans.java:116`, `SiteClientRegistrar`): check what
  Argon2id does there.
- Test that an existing bcrypt account and the bootstrap administrator still sign in, and that a new account gets
  an Argon2id hash. Update the user starter rules and record the decision.
- Not decided: whether an old hash is rewritten at the next sign-in.

## Related

- [review report](../completed/tasks/improvement-284-full-project-review-and-documentation-audit.md): the full
  evidence of every finding ID is there.
- Open tasks near these steps: [improvement-003](improvement-003-deferred-performance.md),
  [improvement-021](improvement-021-attachment-concurrency-and-batching.md),
  [improvement-133](improvement-133-deferred-oversized-review-findings.md),
  [improvement-260](improvement-260-rest-api-describes-itself-completely-and-writes-its-catalog-file-at-build.md),
  [improvement-270](improvement-270-an-administrator-configures-the-rate-limits-on-a-page.md),
  [improvement-271](improvement-271-rest-swagger-postman-and-the-runner-page-sign-in-with-passes-instead-of-api-keys.md),
  [improvement-282](improvement-282-one-place-for-text-normalization-sanitizer-and-e-mail-in-the-orchestrator-and-the-sanitizer-module-removed.md).
- Neighbour tasks of this series: 285 (scripts, tests, AI rules), 286 (libraries and infrastructure; its Spring AI
  upgrade covers library advisories for the same weaknesses as 7.3 and 7.4), 287 (photos, forms, history), 289
  (missing tests and tools), 290 (cleanup).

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
