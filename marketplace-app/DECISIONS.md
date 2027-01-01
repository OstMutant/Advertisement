# Architecture & Technical Decisions — marketplace-app

---

## ADR-109: Own `media-viewer` web component on a native `<dialog>` for the attachment viewer

**Status:** Accepted
**Applied:** 1
**Also affects:** attachment-spring-boot-starter

**Context:** The card and the gallery had two different hand-built viewers. The keyboard left the
card viewer from inside the YouTube player, and media was switched by JavaScript strings sent from
the server.

**Decision:** One viewer for every entry point: the `media-viewer` element (`media-viewer.js`) with
its Java class `MediaViewer`, the pattern of ADR-021, with no new library. It uses the browser's
modal `<dialog>` and scroll-snap swipe, and shows an embedded clip as a preview until it is clicked.
Tab is kept inside the dialog. The browser itself returns the focus to the opener; the element adds
no focus call, which would run on the later `close` event and take the focus back.

**Consequences:** Escape pressed while the focus is inside a cross-origin frame does not reach the
viewer (measured in Chromium only); Tab leaves the frame to the viewer's controls, so there is no
keyboard trap. No automated test checks that an uploaded video is paused when the slide changes.

**Rejected alternatives:**
- One viewer tidied up on Vaadin components only: keeps the JavaScript strings, no swipe, a server
  round trip per item.
- PhotoSwipe: needs the width and height of every photo in advance, which are not stored; video and
  YouTube are hand-made anyway.
- GLightbox: loads its video player from an outside site at run time.
- Splide add-on for Vaadin: a carousel, not a viewer; its library had no release since 2022.
- Vaadin 25.4 Video: a player for uploaded videos only.
- lightGallery, Fancybox: paid or GPL licence.
- No embedded player: sends people away from the site.
- An explicit focus call after closing: steals the focus from where it has moved.

---

## ADR-108: A deleted advertisement is restored by a moderator from the history, with its photos found by the moment of deletion

**Status:** Accepted

**Changed:** 2026-12-22

**Applied:** 3

**Also affects:** marketplace-orchestrator, advertisement-spring-boot-starter, attachment-spring-boot-starter, platform-commons

**Context:** A deleted advertisement stays in the table for the retention period, but nobody could bring it back; an assistant acting for a person can delete advertisements, within a daily limit. Deleting also removes the category and city assignments and soft-deletes the photos, and the gallery snapshots are erased by their own age, so a restore cannot rely on them.

**Decision:** A moderator or an administrator restores it with a button on a deleted advertisement's `Deleted` row of the history tab, offered only on the `Deleted` row that is the newest history entry of the advertisement, the check the server makes by the id of the entry; a pass never can. `AdvertisementRestoreService` does it in one transaction: it clears the deletion mark, returning the owner and the exact deletion moment; it undeletes the photos that were deleted at that same moment, which the delete writes in one transaction with the advertisement; it assigns the categories and city of the clicked deletion entry, refusing an entry that is not the newest one; it captures a new gallery snapshot and records a restore entry. It is refused when the owner's account is deleted or the advertisement is not deleted; the button does not check the owner, so the moderator learns of a deleted owner from the refusal message. This is a server action, like the restore of a deleted category, and not the loading of an older version into a form.

**Consequences:** Photos removed before the deletion stay removed. A person whose advertisement was deleted asks a moderator; there is no restore in the REST API or in the person's own screens. A restore only works while the row and its history entry exist, the retention period. Every advertisement of a deleted user is deleted with them, so its `Deleted` row shows the button and the click is refused with a message; an owner deleted between the list and the click gets the same message. A restore does not give the assistant's daily deletion count back. The restored advertisement keeps its old update date and its last updater, so it does not move up in a list sorted by the date. The row forgets who deleted it; that stays in its `Deleted` history entry, and who restored it is kept only in its `Restored` entry, so a restore needs the audit starter and is never offered without it. Without the audit starter `updated_by` and `deleted_by` of the row are the only trace of who changed or deleted it. The owner sees only the history entries they authored, so the entry of the restore is visible to moderators and administrators only.

**Rejected alternatives:** A list of the person's deleted advertisements (the main screens would change and the deleted rows would need their own access rule); restoring photos from the gallery snapshot (erased by age); a restore operation in the REST API for assistants (a pass could undo a moderator's removal).

**History:**
- 2026-12-11: was a button on every deleted row and no word on the count, the update date and who sees the restore entry; now the button only where the server would accept the restore, and those three consequences stated; reason: the server refuses a row whose content differs from the newest entry.
- 2026-12-12: was no word on the last updater, on who deleted and who restored, and on a restore without the audit starter; now stated; reason: the restore reads its snapshot from the audit starter and clears the deletion mark of the row.
- 2026-12-12: was a restore accepted from any `Deleted` row whose content equals the newest history entry; now only from the newest history entry, compared by id; reason: after a delete, a restore and a second delete with no edit two `Deleted` rows hold equal content, and a restore from the older one wrote a second restore entry on it.
- 2026-12-22: was stated to offer the button only where the server would accept the restore; now the owner is the one condition the button does not check, and the click is refused with a message; reason: the button is decided by the newest history entry alone and the server refuses a deleted owner on the click.

---

## ADR-107: How an entry was created is stored beside the entity and shown only to moderators and administrators

**Status:** Accepted

**Applied:** 1

**Also affects:** marketplace-orchestrator, marketplace-rest-api, advertisement-spring-boot-starter, provider-profile-spring-boot-starter, platform-commons

**Context:** Assistants and scripts create advertisements and provider profiles through the REST API, and a moderator could not tell such an entry from one made by a person on the site. The read objects of both are returned by public REST operations.

**Decision:** The tables `advertisement` and `provider_profile` carry a nullable column `created_via` (`SITE` or `API`, `API` meaning a delegated pass or an API key; empty when unknown). It is written once, by `CreationChannelService`, in the transaction that creates the entry. It is not a property of the entity, so an ordinary save cannot change or erase it, and not a field of any read object, so no public answer carries it. The same service answers it only to a moderator or an administrator, which excludes every pass; the site shows it as a badge on the view screens.

**Consequences:** Entries made before the column have no value and no badge. The value is not in REST or MCP answers; adding it there needs a response of its own for privileged callers. When API keys are removed, `API` means a delegated pass only.

**Rejected alternatives:** A field of the read object (public REST would return it to everyone); an entity property passed through the save (every save signature and request object would change, and an update that forgot to carry it would erase it); deriving it from the audit trail (the trail does not record the credential and is erased after the retention period).

---

## ADR-106: A delegated access pass creates and deletes only a limited number of advertisements and provider profiles per account a day

**Status:** Accepted

**Changed:** 2026-12-12

**Applied:** 1

**Also affects:** marketplace-orchestrator, marketplace-rest-api, marketplace-mcp

**Context:** An assistant acts with the person's pass, and the request limit of 60 writes a minute lets one account create thousands of advertisements an hour. A person may ask for it, or text pasted into the chat may carry a hidden instruction to create or delete in bulk. A deleted advertisement cannot be brought back by its owner. A provider profile is one per account, yet an assistant could create and delete it in a loop without bound.

**Decision:** A delegated pass may create 20 and delete 10 advertisements and create 5 and delete 5 provider profiles per account a day (`marketplace.assistant-limits.*`). `AssistantWriteLimits` in `marketplace-orchestrator` counts them through the shared limiter, inside the save and delete transaction: a creation after the row is written and before the gallery commit, a deletion after it succeeded; a profile is counted the same way, in its save and delete transaction. The budget belongs to the account, so all its passes and clients share it. The site UI is not limited. API keys are not counted, because they are to be removed.

**Consequences:** A save that fails after the count gives it back, because the counter joins the save transaction; the window edge can let through up to twice the number. A profile is one per account, so its budget bounds only the create-and-delete loop, not the number of profiles at one time. Many accounts mean many budgets. Until API keys are gone, a caller with a key is not bound by these limits.

**Rejected alternatives:** Counting requests in the REST write filter (a refused request would cost an attempt, and it cannot tell an advertisement from any other write); a budget per client (a new client registers itself for free); a budget per pass (a pass lives 15 minutes); limiting the MCP module (a pass can call the REST API directly); relying on the chat client to ask for confirmation (tool annotations are hints a client may ignore).

**History:**
- 2026-12-12: was a failed save after the count using one attempt without shared counters; now the count is given back; reason: the counter joins the save transaction.
- 2026-12-12: was the limit on advertisements only; now also on creating and deleting a provider profile; reason: one profile per account does not bound a loop of creating and deleting it.

---

## ADR-105: The sign-in server lives inside the application and issues standard passes, so people, the REST API and assistants share one login and the issuer can be replaced

**Status:** Accepted

**Changed:** 2026-12-08

**Verified:** 2026-12-03

**Applied:** 1

**Also affects:** user-spring-boot-starter, auth-spring-boot-starter, marketplace-rest-api, marketplace-mcp

**Context:** There were three ways in: the Vaadin session, an API key issued through HTTP Basic, and the same key forwarded by the MCP module. Web-chat assistants accept only a standard OAuth sign-in, so serving them as they were would add a fourth way, with failure limits, sessions, passwords and rights spread over four places. An API key is long-lived and carries every right of its owner.

**Decision:** An authorization server built on Spring Security (OAuth 2.1 and OpenID Connect) runs inside the application, in a starter made from the API-key starter; its login and consent pages are server-rendered outside Vaadin, and the site signs in as an OIDC client of the same server. An assistant receives a 15-minute pass for this site only, limited to the person's own content and never allowed an administrator or moderator operation, the deletion of an account, or the management of API keys; its renewal pass lasts 30 days and is rotated on each use with reuse detection. Clients register by dynamic client registration or by client ID metadata documents (own resolver with an SSRF guard). For a redirect address on `http://localhost`, as for a loopback IP, the port may differ from the registered one; scheme, host, path and query must match, and user info or a fragment is refused. An authorization request that names no scope is given the own-content scope when its client may have it, and the person still approves it on the consent page. The REST API and the MCP module only validate standard tokens, with the issuer and every other setting taken from one group `marketplace.auth.*` driven by `AUTH_*` variables. One table maps an issuer and a subject to the local user id, and the security context carries that id, so the domain code sees only the local id. API keys keep working beside passes; their fate is decided separately.

**Consequences:** ADR-078, ADR-087 and ADR-092 change in place in the commits that make them untrue. The starter owns four tables (clients, issued passes, consents, use of renewal passes) and the signing key comes from configuration, so a restart disconnects nobody. Renewal passes for public clients are own code (Spring issues none and has no reuse detection) and need their own tests; open registration needs cleanup of unused clients. The port rule for `localhost` and the default scope are own code too: the port rule is one of the request validators set on the library's authorization-code provider, which the library reads only from a provider of its own class; the default scope is added where the request is read. A later move to Keycloak or another issuer replaces the server, the pages and the migration of users and nothing past the mapping table.

**Rejected alternatives:** Keycloak now (a second service with its own database, CIMD experimental and unusable with one major chat client, no bcrypt import without an extension; kept as a later move); a managed service (users and login pages at a vendor, a per-user cost); Ory Hydra (CIMD only in the enterprise licence, a second service for the same hand-written pages); the community library for client ID metadata documents (a security hook skipped on a newer Spring Boot, classes inside Spring's own package names, one active maintainer, not endorsed); a shared form-login session for the site (two paths in for people and assistants; the written fallback only if the first proof on the real Vaadin version fails); wrapping the library's authorization-code provider to add the default scope (the library no longer found the request validators, so the `resource` check silently stopped, and the consent page still got no scope); refusing a request that names no scope (a client that omits it could then never sign in).

**History:**
- 2026-12-03: was the role restriction alone; now account deletion and API keys are refused too; reason: neither is the content of the person.
- 2026-12-08: was the library's redirect and scope rules; now a variable port for `http://localhost` and the own-content scope for a request that names none; reason: a command-line assistant registers `localhost` with no port and could not sign in, and a request with no scope ended on a consent page that could only refuse.

---

## ADR-104: A user sees only translated error messages, never an exception's own text

**Status:** Accepted

**Applied:** 2

**Context:** failure notifications showed exception messages, so an outage put database and storage addresses and library texts on screen, and some failures were reported as a wrong password or a taken e-mail.

**Decision:** `NotificationService` offers no way to show free text: an error is a translation key, a validation failure lists its constraints under a translated heading, and `failure` shows the translated reason of a known refusal or the caller's fallback. The catch logs the exception.

**Rejected alternatives:** passing the exception message into a translated template (leaks internals, untranslated); one generic message for every failure (hides refusals the user can act on).

---

## ADR-103: In a cluster a pod turns not ready before it stops, and pods are replaced one at a time

**Status:** Accepted

**Applied:** 1

**Also affects:** scripts

**Context:** The ingress keeps a user held to a pod while the pod counts as serving, also while it is terminating; a pod that stopped accepting requests before it counted as not serving failed those users' requests.

**Decision:** A stopping pod first creates a marker file; the health component `drain`, part of the readiness group, then reports it not ready while it still serves, and the application is told to stop only after a wait longer than the readiness failure threshold. The local overlay replaces pods one at a time without an extra pod. Accepted: the users of a replaced pod sign in again, a replacement takes longer, and old and new versions run side by side, so a schema change must suit both once a production database exists.

**Rejected alternatives:** retrying failed requests in the ingress (hides the cause, unsafe for writes); lower readiness thresholds (a short database outage would take every pod out); an extra pod during a replacement (memory).

---

## ADR-102: In a cluster the MCP server runs without sessions

**Status:** Accepted

**Applied:** 1

**Also affects:** marketplace-mcp, scripts

**Context:** With a session-keeping protocol the MCP session lives in one instance's memory, and a command-line client keeps no instance cookie, so its next call can reach another instance.

**Decision:** The cluster settings run the MCP server in the stateless mode (`SPRING_AI_MCP_SERVER_PROTOCOL=STATELESS`), so any instance answers any call; outside the cluster the application's default stays. An MCP tool must not rely on a server session.

**Rejected alternatives:** the session-keeping protocol with the ingress's sticky cookie (a client that keeps no cookie is not held to one instance).

---

## ADR-101: In a cluster the database migrations run in a Job before the application

**Status:** Accepted

**Applied:** 2

**Also affects:** scripts

**Context:** Two instances starting at once on an empty database fail while creating the migration tables, as a test showed.

**Decision:** A Job runs the application image with `spring.context.exit=onRefresh` before the application is changed; the application has `LIQUIBASE_SHOULD_RUN=false` and the Job `LIQUIBASE_SHOULD_RUN=true`. Outside a cluster migrations run at start. Until the first production database the schema files are edited in place and databases are recreated; from then on only new change sets compatible with the previous version.

**Consequences:** Applying the manifests without the deployment script starts the application without waiting for the migrations.

**Rejected alternatives:** Relying on restarts; an own lock around the migrations; a migration container in every pod; a separate Liquibase image (a second list of change logs).

---

## ADR-100: In a cluster a user's session stays in one instance

**Status:** Accepted

**Verified:** 2026-11-29

**Applied:** 1

**Context:** Vaadin keeps the session in the instance's memory.

**Decision:** The ingress sends a user to the same instance (sticky sessions); sessions are not replicated. A stopped or scaled-down instance signs its users out, and a settings change does not refresh screens open through another instance. Goal done 2026-11-29: the ingress setting.

**Rejected alternatives:** Session replication to an external store (serialising Vaadin sessions, one more service).

---

## ADR-099: Scheduled cleanups run in every instance, without a lock

**Status:** Accepted

**Applied:** 2

**Also affects:** advertisement-spring-boot-starter, attachment-spring-boot-starter, audit-spring-boot-starter, contact-spring-boot-starter, marketplace-orchestrator

**Context:** With several instances every scheduled cleanup starts in each of them at the same time. Each cleanup deletes or updates by a condition, and a test runs every one of them twice with overlapping transactions.

**Decision:** No distributed lock: every instance runs the cleanups. A cleanup must stay safe to run concurrently, and a new one gets its case in that test.

**Rejected alternatives:** A lock library with a new starter for its table, and database advisory locks (more parts to maintain against duplicated work once a day with no harm found); Kubernetes CronJobs (the application would need a run-and-exit mode).

---

## ADR-098: Actuator serves health and metrics; only health is public, and a cluster moves it to its own port

**Status:** Accepted

**Applied:** 1

**Context:** The application had no metrics and its only health check answered `ok` with the database down. A cluster needs probes and metrics, and the application must keep working without one. Every actuator endpoint was already marked as exposed in the configuration.

**Decision:** Spring Boot Actuator with only `health` and `metrics` exposed by default; health shows its status to everyone and details to `ADMIN`; every other exposed endpoint needs `ADMIN`. By configuration a cluster adds a management port with Prometheus (public only there, and no route from outside reaches the port), `/livez` and `/readyz` on the application port, and the database in readiness; liveness checks no external system. `GET /health` stays.

**Rejected alternatives:** A hand-written readiness endpoint (no metrics); the database in liveness (an outage would restart every instance); replacing `GET /health` (its existing clients would break); a separate login for metrics (a second authentication mechanism).

---

## ADR-097: The application stays deployment-neutral: it runs with and without Kubernetes

**Status:** Accepted

**Changed:** 2026-12-12

**Applied:** 3

**Also affects:** scripts

**Context:** The application runs with Docker Compose and as a plain jar; no hosting provider is the target. Kubernetes is added for load measurement, CPU spread and readiness for a possible cluster. Behaviour that only a cluster needs (a shared session store, scheduler locks, readiness checks) would tie the application to a cluster if it were always on.

**Decision:** Kubernetes is an optional layer. The application runs unchanged without it and with it. Every cluster-oriented behaviour is switched on by configuration and the default is today's single-instance behaviour. Manifests are added next to the existing setup and replace nothing. The three existing test levels run without a cluster.

**Rejected alternatives:** Making the application cluster-only; keeping it single-instance only.

**History:**
- 2026-12-12: was shared failure counters listed among the cluster-only behaviours; now they are not; reason: the counters count in the database in every deployment.

---

## ADR-096: The administrator is created once by the user changelog from a configured address and password hash, and registration always creates a plain user

**Status:** Accepted

**Applied:** 1

**Also affects:** user-spring-boot-starter

**Context:** Registration made the first account on an empty database the administrator, so on a public instance whoever registered first owned it, and every test, script and collection that needed an administrator relied on being first. A secret typed into the sign-up form was tried and rejected: it burdened every sign-up for something one operator does once, and the refusal showed which address is the administrator's.

**Decision:** Changeset `02-bootstrap-administrator` in `01-user-schema.xml` inserts the administrator and its preferences once, when the properties `marketplace.registration.bootstrap-admin-email` and `bootstrap-admin-password-hash` are set and the user table is empty (otherwise it is recorded as run and creates nothing); it is `runOnChange`, so a changed address or hash re-checks the table without a checksum error. The hash is a bcrypt hash set together with the address and validated by `RegistrationProperties`. The `prod` profile requires `ADMIN_EMAIL` and `ADMIN_PASSWORD_HASH` with no default; development has the same pair in `application-dev.yml` and `.env`. `UserService.register` always saves a `USER`; a further administrator is made by an administrator, and the last active one cannot be removed.

**Consequences:** A database reset must recreate the schema, because truncating the tables leaves the changeset marked as run; `reset-clean.sql` drops and recreates `public`. The seeded account has no audit record (SQL cannot call the audit port). Scenario tests need an administrator after the per-test table clean, so they promote an account through SQL. The Postman collections, the flow runner and Playwright log in as the seeded administrator and register none. The hash in `.env` is single-quoted, because Dagu expands `$` in an unquoted value.

**Rejected alternatives:** Promoting the first registrant (capturable on a public instance); a secret on the sign-up form (see Context); a start-up runner instead of a changeset (a check on every start for something done once, with the same configuration); a new changelog file (the application is not in production, the existing change file was edited).

---

## ADR-095: An invariant that a statement snapshot cannot protect is guarded by a transaction-scoped advisory lock taken before the statement that reads it

**Status:** Accepted

**Changed:** 2026-12-10

**Applied:** 3

**Also affects:** user-spring-boot-starter, feedback-spring-boot-starter, counter-spring-boot-starter

**Context:** Under READ COMMITTED a statement reads the data as it was when the statement started, so two overlapping transactions each see the state before the other commits. A check or recount computed from that state, or an `INSERT ... SELECT ... ON CONFLICT` whose snapshot is taken before the conflict wait, is lost or violated when the second transaction commits. Three places met this: two sign-ups on an empty table both became administrators, two writes to one entity's feedback overwrote each other's aggregate, and two administrators could remove each other and leave none.

**Decision:** A rule over data that several transactions can change at once takes `pg_advisory_xact_lock` as its own statement first and reads or recounts in a later statement, so the later statement's snapshot is taken after every earlier holder of the lock has committed. The lock is as narrow as the invariant: one key per owning entity for the feedback aggregate, one key for the set of administrators, one for registrations. A transaction takes one such lock only, so no lock order can cycle. The lock is taken in the repository or service method that owns the rule, never in a caller, and a test proves it by holding one transaction open until the second is seen blocked. A rule that one statement decides atomically, an `INSERT ... ON CONFLICT DO UPDATE ... WHERE` whose condition is read from the row the statement has locked, needs no such lock, since no earlier snapshot can make the condition stale; the counters of the limits are such a rule, and their race test also holds one transaction open until the second is seen blocked.

**Consequences:** The aggregate always equals the stored reviews, the last active administrator cannot be deleted or demoted (`LastAdministratorException`, REST 409), and registrations stay serialized. Writers of the guarded data wait for each other briefly. A new rule of this kind adds its own key and its own race test.

**Rejected alternatives:** `SERIALIZABLE` isolation: every caller needs retries and the failure reaches the user as an error. A row lock on the aggregate row: the row may not exist yet, and the stale snapshot is taken before the row lock is waited on. A trigger or constraint: it cannot express "at least one administrator remains" across rows without the same lock.

**History:**
- 2026-12-10: was every rule over data that several transactions change at once takes the advisory lock; now a rule that one statement decides atomically (an upsert whose condition is read from the locked row) needs none; reason: a counter call joins the caller's transaction, and the registration, which already holds its lock, may take one such lock only.

---

## ADR-094: User emails are stored and compared in lower case

**Status:** Accepted

**Applied:** 1

**Also affects:** user-spring-boot-starter, marketplace-rest-api

**Context:** The email column had a plain unique constraint and the lookup compared exactly, so two spellings of one address made two accounts and a user could not sign in with another letter case. The REST login limiter already trimmed and lower-cased the email for its key while the interactive one did not, so a changed letter case gave a fresh counter.

**Decision:** An email is one value type, `EmailAddress` in `platform-commons`, that trims and lower-cases its text when it is built; registration builds one for the stored text, and `UserPort.findByEmail` takes one, so a lookup cannot receive an unnormalized string. The user schema carries a check constraint that forbids ASCII capital letters in the stored email, so the plain unique constraint is case-insensitive for them and a writer that skips the normalization fails loudly; other scripts are not compared there, because their case rules differ between Java and the database. Both login limiters (the interactive one and the REST one) build their key from an `EmailAddress`, so the rule is written once.

**Consequences:** An address typed in any letter case reaches the same account at registration, sign-in and every lookup. The schema is changed in its first change file, not in a new one, because no database holds data to migrate.

**Rejected alternatives:** A unique index on `LOWER(email)` with the typed case kept: the stored address would differ from the one looked up and every comparison would need `LOWER`. A case-insensitive column type (`citext`): an extension the schema does not otherwise depend on. A separate change file that lower-cases stored rows: there is no stored data to convert before a first release.

---

## ADR-093: External REST API carries no hypermedia — no per-resource links, no action list; agents learn the caller from `getMe` and the operations from the MCP tool list

**Status:** Accepted

**Applied:** 1

**Also affects:** marketplace-rest-api, marketplace-mcp

**Context:** Single-resource responses of the external REST API are flat DTOs with no links or
action hints, and "REST hypermedia" stood as a planned direction. The question was whether
consumers need `_links`, an action list, or both. The MCP trial named four gaps for an agent: who
the caller is, whether edit and delete exist, whether `totalCount` counts every match, and why the
page size is fixed. Since then `GET /api/users/me` (`getMe`) returns the caller's `id` and `role`,
the MCP server exposes one tool per REST operation named by its `operationId`, and tool
descriptions state who may call and how paging works. No consumer reads links: Swagger UI reads the
OpenAPI document, the API flow runner and the Postman collections send scripted request sequences
and take the role from `getMe`, and the MCP server reads only `rel="next"` of the paging `Link`
header. Published guidance points the same way: a production rule set (Zalando) lists hypermedia as
optional and advises against it, the MCP specification builds agent discovery on the tool list,
tool descriptions and readable tool errors, and the one measured agent study traces failures to
parameters, descriptions and vague errors, not to missing links; the sources arguing for hypermedia
for agents are opinion or theory without measurement.

**Decision:** Responses carry no hypermedia: no `_links`, no per-caller capability flags, and no
endpoint listing the caller's actions. The permission rule of each operation is stated in its REST
`@Operation` description and in its MCP tool description, and must match the rule the orchestrator
enforces. A denied attempt is a 403, which the MCP server returns as a readable tool error. Paging
stays as decided for list endpoints (RFC 8288 `Link` + `X-Total-Count`). Reopen only when a
consumer needs a per-resource answer, for example when observed agent runs repeatedly hit 403 by
guessing. The design to use then is a per-caller capability object of booleans in the
single-resource body (the pattern of GitHub's repository `permissions`), each flag computed by the
same `AuthorizationService` check that the service's `requireCan...` call uses, and tested by
extending the level-3 role-matrix scenario tests so that for every role the flag is true exactly
when the operation does not answer 403.

**Rejected alternatives:**
- **An action list by role on a `me` endpoint** — repeats OpenAPI plus the role `getMe` already
  returns, cannot express ownership of one resource (the only question left), and is a second
  hand-kept copy of the authorization rules.
- **Hand-built HAL `_links` per actor** — a HAL link carries no HTTP method, so `edit` cannot say
  PUT or PATCH; `delete` is not a registered link relation; HAL is an expired individual draft; the
  Swagger UI add-on `swagger-hal-navigator` is an unreleased two-commit snapshot; links would mirror
  about five distinct authorization rules and add a REST-only response shape per resource, for no
  consumer.
- **Spring HATEOAS with HAL-FORMS affordances** — the only mature option that carries methods, but a
  library the list-endpoint decision already rejected, and again with no consumer.

**Consequences:** The permission sentence in REST and MCP descriptions is the only action hint, so
a wrong sentence misleads agents; nothing tests it automatically. Known conflict with outside
practice, not acted on: Zalando forbids `Link` headers with JSON bodies, which the list-endpoint
decision chose deliberately. By Fielding's definition the API is an HTTP API described by OpenAPI,
not hypermedia-driven REST.

---

## ADR-092: The MCP server is a separate module with no project dependencies that wraps the REST API over HTTP

**Status:** Accepted

**Changed:** 2026-12-07

**Verified:** 2026-12-07

**Applied:** 3

**Also affects:** marketplace-mcp

**Context:** AI agents need to work with the marketplace through MCP. A trial run showed that a thin
wrapper calling the REST API with the caller's key works: the endpoint runs on Spring Boot 4.1 with
Spring AI's servlet starter, the bearer key reaches the REST call from inside a tool, paging headers
can be copied into the tool result, and REST operation ids are valid tool names. The open question
was where the code lives and what it may depend on. The Spring AI auto-configuration builds the
Streamable HTTP provider without a transport security validator, so the SDK's origin check does not
run by default.

**Decision:** `marketplace-mcp` is a sibling of `marketplace-rest-api`, plugged into
`marketplace-app` the same way. It depends on no project module (no `platform-commons`,
`marketplace-orchestrator`, starter or Vaadin) and reaches the REST API over HTTP at
`marketplace.mcp.rest-base-url`; `ArchitectureTest` in the module enforces this. `/mcp` has its own
stateless `@Order(3)` chain (no CSRF) kept disjoint from the REST `/api/**` chains and the application's catch-all
chain, and serving the protected-resource metadata at `/.well-known/oauth-protected-resource/mcp`. The forwarded
`Authorization` header is checked by the REST API; the chain itself checks only a signed pass: with an issuer set it
validates it with its own decoder (a deliberate copy of the REST adapter's rules, because the module may depend on no
project module, so a change to one is made in both), and a bad pass gets 401 with `resource_metadata`. A value with no dot
is an API key and is left to REST, and anonymous requests pass. The challenge follows REST: the tools marked
`@PublicOperation` are the operations that need no authentication (one source, guarded by a test against the live
OpenAPI), and an anonymous `tools/call` of anything else gets 401 with `resource_metadata` and `scope`, which makes a web
chat client sign in at its first call REST would refuse; that filter reads at most 64 KiB of the body, refuses a body with duplicate keys, and never
reads the body of a request that carries an `Authorization` header. The REST API accepts by default exactly the
audiences `<issuer>/api` and `<issuer>/mcp` (`marketplace.auth.audiences` overrides them). A tool is
named after the REST `operationId` it wraps and returns paging as `{items, totalCount, page,
hasMore, nextPage}`; a REST 429 or 401 reaches the agent as a readable tool error. The same chain
checks the `Origin` header with the MCP SDK's `DefaultServerTransportSecurityValidator`
(`McpOriginFilter`, added before `CsrfFilter`): a request without `Origin` passes (non-browser
agents), one whose `Origin` is not in `marketplace.mcp.allowed-origins` gets 403 before any session
opens. The default list is `http://localhost:*` and `http://127.0.0.1:*`; the allowed origins are
never derived from the request's `Host`. The tool surface is 71 tools, read and write.

**Consequences:** A REST contract change is an MCP change. Tool names are stable by contract.
Extending the module with write tools or an admin page does not change this shape.

**Rejected alternatives:**
- **Tools generated from the OpenAPI specification** — no generator reads springdoc output
  specifically, and generated tools cannot carry the paging and error shaping an agent needs.
- **A module on top of `marketplace-orchestrator`** — repeats authorization and rate limiting that
  the REST API already enforces, and ties the agent channel to internal services instead of the
  public contract.
- **Running the module as a separate service** — a second deployable for no gain at this size; the
  base address is a property, so it can still be split out later.
- **An own transport provider bean carrying the validator** — replaces the auto-configured provider
  and its session handling just to switch one check on; a servlet filter in the module's own chain
  does it without that.
- **An empty default list** — the module would answer 403 to the bundled MCP page and to local tools
  until every deployment configures it; a local-only default is safe and works out of the box.
- **Validating `Host`, or deriving the allowed origin from it** — an attacker controls `Host` in a
  DNS-rebinding attack, so deriving the allowed origin from it lets the attack through.

**History:**
- 2026-11-15: was a read-only first release of 11 tools with writes planned for a later wave; now 71 tools including write tools
- 2026-12-06: was a `permitAll` chain whose forwarded key only REST checked; now the chain validates signed passes, serves the protected-resource metadata and challenges the first anonymous write; reason: web chat clients sign in through the sign-in server and need a 401 with the metadata address to start it
- 2026-12-07: was a public read set of the GET operations only; now every public operation; reason: registration needs no account to exist and a contact reveal is part of reading the catalogue (the owner's decision, found by the CI `api_flows` stage)

---

## ADR-091: External REST API limits write requests per account in a bearer-chain filter

**Status:** Accepted

**Changed:** 2026-12-12

**Verified:** 2026-12-09

**Applied:** 4

**Also affects:** marketplace-rest-api

**Context:** Any account holder can issue themselves an API key (`POST /api/api-keys`, no approval), after which every create/update/delete endpoint accepted unlimited request volume. Each write costs a database write and an audit row, and media uploads cost storage. The host (Render) leaves application-level abuse to the owner and offers no route-level limit; Cloudflare Free/Pro rules count only by client IP, per-key counting is Enterprise-only. The existing limiters (failed logins, failed registrations, contact reveals, feedback writes) are per address or per viewer and do not bound what an authenticated account writes.

**Decision:** `ApiWriteRateLimitFilter` sits in the `@Order(2)` bearer chain right after `BearerTokenAuthenticationFilter`. It counts every `POST`/`PUT`/`PATCH`/`DELETE` of an authenticated account (keyed by `Authentication.getName()`, so the keys and passes of one account share a budget) in the `RateLimiter` `api-writes`, before the handler runs and whatever its outcome, and answers 429 with `Retry-After` once the budget is used. Reads, public requests and key issuance (its own chain) are not counted. The numbers are configuration, `marketplace.rest-api.write-limit.max-requests` (60) and `.window` (1 minute) in `ApiWriteLimitProperties`; the `dev` profile and the local Docker stack raise `max-requests` so e2e seeding and API flows never provoke the limiter. `TooManyRequestsResponse` writes the 429 for this filter and `BasicLoginRateLimitFilter`, because exceptions thrown in a filter never reach `ApiExceptionHandler`. Each counted endpoint documents the 429 with `@ApiResponse`. This is a per-account volume quota, the same kind `ContactRevealService` and `FeedbackService` use; it does not conflict with the rule that the login and registration limiters count only real failures, which is about address-keyed abuse of authentication.

**Rejected alternatives:** A proxy or Cloudflare rule: no route-level limit on Render, IP-only counting on Free/Pro. Bucket4j: a new dependency and a second mechanism beside `RateLimiter`. Resilience4j: not keyed per caller. A `HandlerInterceptor`: Spring warns against interceptors as a security layer, and multipart is parsed before `preHandle`. A stricter budget for media upload: the real cost is stored bytes, a per-account storage cap fits better. Counting key issuance: an earlier decision deferred a per-user key cap, which fits better than a rate. The draft `RateLimit` headers: still a draft, only `Retry-After` is sent.

**Consequences:** Every instance counts in one table of the database, so the limit holds across instances. The window is fixed from the first request, so a window edge can let through up to about twice the budget; the count and the check are one atomic step, so concurrent requests of one account never pass more than the budget within one window. Unlimited successful registration lets someone get around a per-account limit with many accounts; a registration volume cap, a per-user key cap and a storage cap remain open. A signed-in contact reveal also counts toward the write budget.

**History:**
- 2026-12-03: was after `ApiKeyAuthenticationFilter`, counting by the `Long` id a key resolved to; now after the bearer token filter, counting by the authentication name; reason: signed passes share the chain.
- 2026-12-09: was a check of the count followed by a separate count, so a burst of concurrent requests could pass the check together and exceed the budget; now one atomic step; reason: the record's own consequences named that burst.
- 2026-12-10: was the counter in memory, so N instances gave N times the setting and one instance was assumed; now the counter is in memory only without the shared switch and in one table of the database with it; reason: the shared counters of the cluster.
- 2026-12-12: was the counter in memory without the shared switch and in the database with it; now always in the database while the counter module is present; reason: the decision of the counter module puts every limit there.

---

## ADR-090: An administrator cannot delete their own account; a delegated pass deletes none

**Status:** Accepted

**Changed:** 2026-12-03

**Verified:** 2026-12-03

**Applied:** 2

**Also affects:** marketplace-orchestrator, marketplace-rest-api

**Context:** An administrator may not change their own role, but could delete their own account. The only administrator could therefore remove themselves; the database then held users and no administrator, and nobody could become one again because the first-account rule counts non-deleted users.

**Decision:** Deleting an account follows the same rule as changing a role: an administrator never deletes their own account. It is a plain authorization rule, `AuthorizationService.canDeleteAccount` (the account-edit rule, and not an administrator acting on their own id), required first by `UserDeleteService.delete`. The user list hides the delete button on the administrator's own row and the delete confirmation checks the rule again; the REST delete answers 403. Any other administrator can still delete that account. A delegated access pass deletes no account, the person's own included: `canDeleteAccount` refuses every pass, because the rule above restricts a role holder and a pass hides the role.

**Rejected alternatives:** a "last administrator" guard that only counts active administrators before a delete, without a lock: two requests at the same moment can both pass.

**Consequences:** Two administrators acting at the same moment cannot remove each other either: deleting or demoting the last active administrator is refused with `LastAdministratorException` (REST 409), under a lock taken before the count (see `.claude/nav/adr-index.md` for the lock rule). A test that deletes or demotes an administrator does so only to one it created itself.

**History:**
- 2026-11-19: was a plain self-delete rule with the same-moment removal of two administrators accepted as a limit; now `UserService.delete` and `UserService.save` also refuse to remove the last active administrator under an advisory lock; reason: two administrators removing each other at once could leave none.
- 2026-12-03: was a rule about roles only; now a pass is refused outright; reason: hiding the role from a pass would have let the pass of an administrator delete that administrator.

---

## ADR-089: External REST API partial updates use JSON Merge Patch applied over the PUT write record

**Status:** Accepted

**Applied:** 1

**Also affects:** marketplace-rest-api, marketplace-orchestrator

**Context:** A `PUT` on an advertisement or a provider profile is a full replace, and its optional fields (`categoryIds`, `cityTaxonId`; for a profile also `about`, `phone`, `telegram`, `viber`) are cleared when the caller leaves them out, with no warning. The one existing `PATCH` (own settings) was a full replace under a `PATCH` verb and reset two of six settings on every call. A caller who wants to change one field needs a real partial update, and the way it is built becomes the pattern for every later `PATCH`.

**Decision:** `PATCH` takes a JSON Merge Patch (RFC 7396). A controller reads the resource's current state in the shape the history records (`findCurrentSnapshot` in the orchestrator), maps it to its own `PUT` write record, and `MergePatchSupport` lays the patch over that record: a field left out keeps its value, `null` clears an optional field, a list is replaced whole. A member that is not a field of the record is a 400. The merged record is validated with that record's own constraints (`PatchValidationException`, a 400 with the same `fieldErrors` body as a failed `PUT`) and saved through the same path as `PUT`, so permissions, `If-Match` (412), the history entry and the transaction stay in one place. Both `application/merge-patch+json` and `application/json` are accepted; the Swagger body points at the existing write record; a response mirrors what that resource's `PUT` returns. `PUT` stays a full replace. Only resources with an optional field need a `PATCH`: advertisements, provider profiles and own settings.

**Rejected alternatives:** `JsonNullable` fields (a 0.x dependency and a second request record per resource with field-by-field merging); JSON Patch, RFC 6902 (no library for the Jackson version in use, poor fit for flat resources, harder for agents); documenting "GET, then PUT" only (leaves the silent wipe); a 422 for an invalid result as RFC 5789 suggests (the API answers every validation failure with a 400, so `PATCH` would differ from `PUT` for the same mistake); ignoring unknown members (a typo would look like a change that was made).

**Consequences:** A new resource with an optional field gets its `PATCH` by building its current write record and calling `MergePatchSupport`; a resource whose `PUT` has only required fields gets none. Sending `null` clears a field, so a caller who sends `null` meaning "unknown" loses it; the operation description says so.

---

## ADR-088: API keys tab in the account overlay — own keys only, revoked keys behind a toggle, revoke behind a confirmation, no audit entry

**Status:** Accepted

**Applied:** 2

**Also affects:** auth-spring-boot-starter

**Context:** API keys could be issued, listed and revoked only through the REST API. A user who issued keys through Swagger or a script could not see which keys exist, which are still used, or remove forgotten ones without calling REST by hand. `AccountOverlay` (ADR-074) already carries per-account sections, and ADR-087 deferred an audit log of key issuance and failures.

**Decision:** `AccountOverlay` gets a fourth section, "API keys" (`ApiKeysViewModeHandler`), built like the Provider Profile section.
- Own keys only: the tab exists only on the signed-in user's own account (not when an administrator or moderator opens someone else's) and only when the API-key module is present (`ApiKeyManagementService.isAvailable()`). The handler never takes a user id from outside; it always uses `AccessEvaluator.getCurrentUserId()`, and the revoke query is limited to the owner in the database.
- The list shows label (or "Unnamed key"), the first 10 characters of the key and "...", created, last used, status and a revoke button; newest first, created and last used sortable, no paging, fixed height with scrolling. No key value or hash ever reaches the UI.
- Revoked keys are hidden until "Show revoked keys" is ticked; a revoked row has no revoke button.
- Revoking asks first through `ConfirmActionDialog`: the text names the key, says that clients get 401 Unauthorized from their next request and that it cannot be undone. A key already revoked or deleted meanwhile gives a message and a reload.
- No audit entry (a revoke over REST writes none either). One INFO log line in `ApiKeyService.revoke` (actor id and key id, never the key, its hash or its prefix) covers REST and the app; it is a log line, not the audit log ADR-087 deferred.
- Issuing a key in the UI stays out of scope.

**Rejected alternatives:** A main tab or a separate header button and overlay: main tabs are catalogs and admin lists, and a separate overlay needs more classes for one list. An administrator read-only list or an administrator revoke: needs a new permission rule and a port change. Always showing revoked keys: revoked rows are never deleted, so the list would only grow. Paging: the service returns the whole list with no count and a user has few keys. A typed confirmation: meant for deleting a whole account, too heavy for one key. A full audit timeline entry: a new entity type, deferred with the rest of the key audit log.

**Consequences:** The REST API is unchanged (no new endpoint, port or schema). The level 3 test that a foreign key cannot be revoked also checks that the owner's key keeps working. The API-key module's rules and README no longer say it is never touched by the UI.

---

## ADR-087: External REST API accepts HTTP Basic only on API-key issuance, in its own security chain, with a failed-login limit

**Status:** Accepted

**Changed:** 2026-12-10

**Verified:** 2026-12-09

**Applied:** 7

**Also affects:** marketplace-rest-api

**Context:** The external REST API had one security chain for `/api/**` with HTTP Basic enabled everywhere. Basic authenticates the request with an `AuthenticatedPrincipal`, while every bearer-only controller method takes `@AuthenticationPrincipal Long actorId`, so a Basic request to such an endpoint reached the controller with a null id and ended as a 500 instead of a 401. In the other direction a Bearer request to the key-issuance endpoint left its `AuthenticatedPrincipal` null. Each 401 also carried a Basic challenge, which makes browsers open their login prompt and keep sending the credentials (seen in Swagger UI). No test sent the wrong kind of credential to an endpoint, and guessing passwords at the Basic key-issuance endpoint was not limited, unlike the UI login.

**Decision:** Two chains in `ApiSecurityConfig`. The first, `@Order(1)`, matches only `POST /api/api-keys`, accepts HTTP Basic, and keeps the Basic challenge. The second, `@Order(2)`, matches `/api/**`, has no Basic and reads a bearer value: an API key, or, when `marketplace.auth.issuer` is set, a signed pass. It keeps the public read rules and answers an unauthenticated request with 401 and a Bearer challenge (`realm="api"`, plus `error="invalid_token"` when a bearer header was sent but failed, per RFC 6750). A value that cannot be authenticated is answered 401 on every path, public reads included; signing keys are cached and fetched at a limited rate, so within one window a pass with an unknown key id is answered 401 without a new fetch, and keys that cannot be fetched answer 503; the key address is the optional `marketplace.auth.jwk-set-uri`; a pass writes only with the `marketplace.own` scope (403 `insufficient_scope`) and never manages API keys. A Basic header on those endpoints is ignored, so the request is anonymous and answered 401. In front of Basic on the key-issuance chain, `BasicLoginRateLimitFilter` applies the sign-in limit of `LoginAttemptLimiter`, the same counter the sign-in page uses (ADR-026): an accepted password clears it, and a blocked caller gets 429 with `Retry-After` before the credentials are checked. A lockout caused at one entrance holds at the other.

**Rejected alternatives:** One chain with Basic kept and a custom entry point: Basic would still authenticate every path, so the principal-type mismatch would remain. A request-rate library (Bucket4j, Resilience4j, Guava): a new dependency beside the limiter that already counts and clears. Three counters (address and email, email, address): more moving parts than this size needs; the accepted limits are that a changed address gives a fresh counter and that any lockout can delay a victim's key issuance, never their bearer-key requests. A 401 without any challenge header: HTTP requires a challenge on 401.

**Consequences:** Deferred, not decided here: equal response time for an unknown email and a wrong password, an audit log of key issuance and failures, HTTPS on the key endpoint, trusted-proxy configuration for the client address once a reverse proxy exists, progressive lockout, and API-key hygiene (expiry, per-user cap; last use is tracked in `ApiKey.lastUsedAt`).

**History:**
- 2026-12-03: was a bearer-key filter on the second chain that left a bad key on a public read anonymous; now the bearer filter of Spring with API keys and signed passes; reason: passes beside keys, and a client must learn that its credential expired.
- 2026-12-03: was a key fetch for every unknown key id at a fixed address; now a cached, rate-limited fetch from a configurable address; reason: anonymous callers could force a fetch per request, and another issuer serves its keys elsewhere.
- 2026-12-10: was a counter of its own (`basic-failures`); now the sign-in limit shared with the sign-in page; reason: a separate counter doubled the attempts against one password.

---

## ADR-086: `AbstractEntityOverlay.onPostSaveRefetchMissing` — defined fallback for a post-save refetch that races a concurrent delete; skip the refetch where a caller doesn't need fresh data

**Status:** Accepted

**Changed:** 2026-11-18

**Context:** Three save-flow call sites (`AbstractTaxonOverlay.proceed()`, `AdvertisementOverlay.proceed()`'s
EDIT branch, `ProviderProfileFormOverlayModeHandler.save()`) each re-read the just-saved entity by
id purely to hand fresh data to a caller (splice into a parent row, or track the DB-assigned
`version` for the next save's optimistic-lock check), with no defined behavior when that re-read
comes back empty — reachable via a narrow but real race (the row deleted by someone else between
commit and this synchronous re-read). Found during review:
`AbstractTaxonOverlay`'s case left the overlay silently frozen on a stale, button-disabled form
after a "success" toast — the user sees "Saved" but the overlay never closes, the list never
refreshes, and the only way out is the overlay's own Close button. `AdvertisementOverlay`'s EDIT
branch had the identical silent no-op. `ProviderProfileFormOverlayModeHandler`'s case was worse — a
stale locally-tracked `version`/`id` causes a false-positive "someone else changed this" conflict
(or a duplicate profile row for a brand-new profile) on the *next* save, with no visible symptom at
the time of the original save at all.

**Decision:**
1. New `AbstractEntityOverlay.onPostSaveRefetchMissing(Runnable onMissing)` — the caller resolves the
   refetch `Optional` with `ifPresentOrElse`, runs its fresh-data branch when the refetch succeeded and
   calls this method otherwise; it logs a warning, shows a
   generic `OVERLAY_POST_SAVE_REFRESH_FAILED` notification ("Saved, but the latest state couldn't
   be reloaded — please reload the page"), and runs `onMissing` as the defined fallback, instead of
   silently doing nothing. Used by `AbstractTaxonOverlay.proceed()`'s EDIT branch and
   `AdvertisementOverlay.proceed()`'s EDIT branch, both falling back to `closeToList()` — the user
   sees the warning and the overlay closes to the list instead of staying stuck.
2. `AbstractTaxonOverlay.proceed()`'s CREATE branch refreshes the list through
   `session.onListChanged().run()` (which re-queries the whole list from the DB) and keeps the form
   open on the created entity: it takes the entity the form handler read once after its save and
   moves the session and the form to EDIT mode, so a second save updates instead of creating a
   duplicate; when the handler read nothing the CREATE session stays unchanged.
3. `ProviderProfileFormOverlayModeHandler.save()` — no `AbstractEntityOverlay` fallback available
   here (this class isn't one; `AccountOverlay`'s own `proceed()` has no branch for this section by
   design, since the overlay intentionally stays open after any save). On an empty refetch: shows
   the same notification and permanently hides Save/Discard for this form instance, rather than
   letting it silently proceed with a stale `id`/`version` — the user must close and reopen to get a
   fresh copy before editing again.

**Rejected alternatives:** Fixing only `AdvertisementOverlay`'s CREATE-vs-EDIT inconsistency in
isolation — rejected because the same root cause (undefined empty-refetch behavior) existed in 2
other classes with 2 different failure shapes; a single shared helper plus the skip-when-unneeded
insight covers all 3 without three divergent one-off fixes. Extending the refetch itself to be
atomic with the save (e.g. having the `*Port.save()` call return the fresh entity directly) — out
of scope, a larger `*Port` contract change affecting every domain, not just this narrow race's
fallback behavior.

**History:**
- 2026-11-18: was a second `findById` in the overlay after the form handler had already read the saved entity; now the overlay takes the handler's entity through `getSavedEntity()`, so a save reads the taxon once; reason: a duplicate query for the same row.
- 2026-11-18: was a CREATE branch that skipped the refetch and left the form in CREATE mode; now it refetches the created entity and moves the session and form to EDIT; reason: a second save on the still-open form created a duplicate.
- 2026-11-15: was a helper `applyFreshOrFallback(Optional<T>, Consumer<T>, Runnable)` that also ran the fresh-data branch; now `onPostSaveRefetchMissing(Runnable)`, with the caller resolving the `Optional` itself

---

## ADR-085: `AbstractTaxonManagementView`/`AbstractTaxonOverlay`/`AbstractTaxonViewOverlayModeHandler`/`AbstractTaxonFormOverlayModeHandler` — shared City/Category admin-screen logic behind still-separate bean classes; `TaxonOverlay`/`TaxonManagementView`/`TaxonViewOverlayModeHandler`/`TaxonFormOverlayModeHandler`/`TaxonEditDto` renamed to `Category*`

**Status:** Accepted

**Verified:** 2026-11-18

**Context:** `CityManagementView`/`TaxonManagementView`, `CityOverlay`/`TaxonOverlay`,
`CityViewOverlayModeHandler`/`TaxonViewOverlayModeHandler`, and
`CityFormOverlayModeHandler`/`TaxonFormOverlayModeHandler` were four near-identical class pairs
(~500+ duplicated lines total), differing only in `TaxonType.CATEGORY` vs `TaxonType.CITY`,
i18n keys, and CSS class prefixes — the largest single duplication in the codebase (see
the duplication entries in the backlog archive). This entry covers all four steps: the management-view pair, the overlay
pair, the view-mode-handler pair, and the form-mode-handler pair.

**Decision:**
1. New `AbstractTaxonManagementView` (`ui/views/main/tabs/referencedata/`) holds
   `refresh()`/`buildRow()`/`updateRowInPlace()`/`buildRowActions()`/`confirmAndDelete()`/
   `doRestore()`, following the same abstract-getter shape as the existing `AbstractEntityOverlay`
   precedent (no constructor-injected fields on the abstract class itself, to avoid the Lombok
   `@RequiredArgsConstructor` super-call conflict): `getTaxonCatalogService()`, `getSupport()`
   (reuses `EntityOverlaySupport`, the same i18n+notification bundle `AbstractEntityOverlay`
   already uses), `getAccess()`, `getTaxonType()`, `getCssPrefix()`, `getLabels()` (a `Labels`
   record bundling the 12 i18n keys that actually differ per `TaxonType`, mirroring
   `LocaleTranslationForm.Labels`'s existing shape), and
   `<O extends Div & TaxonManagementOverlay> O getOverlay()` — an intersection-type generic method
   chosen deliberately over a cast, matching this project's own established preference (see
   ADR-082's "zero casts, zero `@SuppressWarnings("unchecked")`" and the `Div`-over-`FlexLayout`
   choice earlier in this file, both explicitly picking a type that already satisfies the needed
   interface over introducing a cast).
2. New `TaxonManagementOverlay` interface (`ui/views/main/tabs/referencedata/overlay/`) —
   `openForView`/`openForCreate`/`openForEdit` — the contract `CityOverlay`/`CategoryOverlay`
   already had identically-shaped public methods for; both now `implements` it so the abstract
   base can call through it without depending on either concrete overlay class.
3. **Does not reopen ADR-065's rejection of a single parameterized `TaxonManagementView(TaxonType)`
   bean** — `CategoryManagementView`/`CityManagementView` remain two distinct
   `@SpringComponent @UIScope` singleton bean classes (each still hardcodes its own `TaxonType` via
   `getTaxonType()`), matching ADR-065's own stated reason (two simultaneous tabs need two distinct
   instances). This step only removes compile-time code duplication between those two still-separate
   beans, a different axis from the rejected runtime-sharing alternative.
4. **Renamed the concrete Category-specific classes** (`TaxonOverlay`, `TaxonManagementView`,
   `TaxonViewOverlayModeHandler`, `TaxonFormOverlayModeHandler`, `TaxonEditDto` — each hardcoded to
   `TaxonType.CATEGORY` since Category was the only taxon type before ADR-065 added City by analogy)
   to `Category*`, reserving the bare "Taxon" name exclusively for the genuinely-generic shared
   classes (`AbstractTaxonManagementView`, `TaxonManagementOverlay`) and the domain-level types that
   correctly stay generic (`TaxonType`, `TaxonDto`, `TaxonCatalogService`, `EntityType.TAXON`).
   Cascaded through: 33 `I18nKey` enum constants + their string values, both
   `messages_en.properties`/`messages_uk.properties` (key names only, translated text unchanged),
   the category-specific CSS classes in `taxon-view.css` (`category-overlay`,
   `category-management-view`, `category-add-button`, `category-history-button` — the genuinely-
   shared `taxon-locale-content`/`taxon-row-wrapper`/etc. CSS classes deliberately left unchanged,
   per ADR-065's own reasoning for why City/Category need visually-identical-but-selector-distinct
   classes), `ComponentFactoryConfig`'s bean method names, and Playwright selectors in
   `03-marketplace-promotion-flow.spec.js`/`category.flow.js`. Internal variable/field/method names
   still referencing `taxon` (`params.getTaxon()`, `getSavedTaxonId()`, the `OverlaySession`'s
   `taxon` field) were deliberately left as-is — they correctly reference the underlying `TaxonDto`
   domain type, the same reasoning City's own class already applies to its `city`-named fields for
   the same `TaxonDto` type.
5. **Step 2:** new `AbstractTaxonOverlay<H extends AbstractFormOverlayModeHandler<?>> extends
   AbstractEntityOverlay<H>` (`ui/views/main/tabs/referencedata/overlay/`) absorbs
   `CityOverlay`/`CategoryOverlay`'s entire open/switch/save-proceed lifecycle: the `Mode` enum and
   `OverlaySession` record (its entity field renamed `city`/`taxon` → generic `entity`),
   `openForView`/`openForCreate`/`openForEdit`/`openSession`, `isEditMode()`/`enteredFromView()`/
   `afterDiscard()`/`switchToEdit()`, and the `proceed()`/`switchTo()` bodies — moved over verbatim
   apart from routing through new abstract methods for what genuinely differs:
   `getSavedEntityId()` (delegates to each form handler's own
   differently-named accessor), `buildViewHandler(TaxonDto, Runnable, Runnable)`,
   `buildFormHandler(TaxonDto, Mode, List<BreadcrumbStep>)`, `getTitleEdit()`, `getTitleNew()`.
   `TaxonManagementOverlay` is now `implements`ed once on `AbstractTaxonOverlay` itself instead of
   separately on each leaf. `CityOverlay`/`CategoryOverlay` shrink to ~60 lines each (was ~155).
6. **Step 3:** new `AbstractTaxonViewOverlayModeHandler extends AbstractViewOverlayModeHandler
   implements I18nParams` (`ui/views/main/tabs/referencedata/overlay/modes/`) absorbs
   `buildPrimaryContent()`/`buildLocaleContent()`/`buildHeaderActions()` from
   `CityViewOverlayModeHandler`/`CategoryViewOverlayModeHandler` — moved over verbatim apart from a
   `Labels` record (`sectionLabel`/`localeTabEn`/`localeTabUk`/`viewButtonEdit`/
   `overlayButtonCancel`, mirroring the same `Labels`-record shape already used in step 1's
   `AbstractTaxonManagementView` and the pre-existing `LocaleTranslationForm`) plus abstract getters
   for the other per-subclass pieces: `getTaxonCatalogService()`, `getAccess()`, `getEntityId()`,
   `getOnEdit()`, `getOnClose()`. Each leaf's `Configurable<T,P>`/`Parameters` stays per-subclass
   (differs only by the `city`/`taxon` field name) — deliberately not unified at this step, same
   reasoning ADR-065 already gave for keeping City/Category as separate concrete types.
   `CityViewOverlayModeHandler`/`CategoryViewOverlayModeHandler` shrink to ~50 lines each (was
   ~110).
7. **Step 4 (final):** new `AbstractTaxonFormOverlayModeHandler<T extends EditDto> extends
   AbstractFormOverlayModeHandler<T> implements I18nParams` absorbs the richest remaining piece —
   `activate()`/`save()`/`discardChanges()`/`afterSave()`/`handleRestoreFromActivity()`/
   `loadRestored()`/`buildDto()`/`buildBinder()`/`updateButtons()` — from
   `CityFormOverlayModeHandler`/`CategoryFormOverlayModeHandler`. `Parameters` (a plain record, not
   the earlier `@Value`/`@Builder` shape) and a `Mode` enum (`CREATE`/`EDIT`, distinct from
   `AbstractTaxonOverlay`'s own 3-value `Mode`) both moved onto the abstract base itself, same move
   as step 2's `OverlaySession` — `entity` field genericized from `city`/`taxon`, both now `public`
   since `CityOverlay`/`CategoryOverlay` (a different package, not a subclass) construct `Parameters`
   directly. Twelve abstract methods cover what genuinely differs: 7 injected-service getters,
   `getTaxonType()`, `getDtoClass()` (needed for `OverlayFormBinder.Parameters.clazz()` — generic
   type erasure means `T.class` isn't otherwise reachable), `newDto()`, `buildLocaleForm()` (stays
   per-leaf — `CityEditDto::getNameEn`/`CategoryEditDto::getNameEn` are genuinely different method
   references), `getCssPrefix()` (mirrors step 1's identically-named method), `getLabels()` (a
   5-key record: `sectionLabel`/`buttonSave`/`buttonCancel`/`titleEdit`/`activityButton` — the other
   10 form-field keys stay inside each leaf's own `buildLocaleForm()`, already covered by
   `LocaleTranslationForm.Labels`). `EditDto` gained `void setId(Long id);` (previously only
   `getId()` via `Identifiable`) — confirmed safe, all 6 real implementers already have a
   class-level Lombok `@Setter`. `LocaleTranslationForm<T>` (pre-existing) gained two generic
   methods, `extractTranslations(T)`/`applyTranslations(T, List<TaxonTranslationDto>)`, so the
   shared `save()`/`buildDto()` bodies read/write EN/UK name+description via `T`'s own accessor
   lambdas already captured there, instead of concrete-DTO-typed calls. Connected simplification to
   already-committed step 2 code: `AbstractTaxonOverlay<H>`'s bound narrowed from `H extends
   AbstractFormOverlayModeHandler<?>` to `H extends AbstractTaxonFormOverlayModeHandler<?>`, and its
   own `getSavedEntityId()` abstract method (each leaf delegating to a differently-named
   `getSavedCityId()`/`getSavedTaxonId()`) deleted entirely — `proceed()` now calls
   `currentFormHandler.getSavedEntity()` directly, since both leaves now share one uniformly-named
   implementation. `CityFormOverlayModeHandler`/`CategoryFormOverlayModeHandler` shrink to ~55 lines
   each (was ~226).

**Consequences:**
- `CityManagementView`/`CategoryManagementView` each now ~35 lines (was ~184);
  `CityOverlay`/`CategoryOverlay` each now ~55 lines (was ~155);
  `CityViewOverlayModeHandler`/`CategoryViewOverlayModeHandler` each now ~50 lines (was ~110);
  `CityFormOverlayModeHandler`/`CategoryFormOverlayModeHandler` each now ~55 lines (was ~226).
  ~700 duplicated lines removed across the whole vertical.
- Verified end-to-end: full reactor compiles; full Playwright `e2e --ux` suite (50/50, spec 06
  skipped by design) passed seven times across the four steps plus the rename — including
  the City/Category create/edit/delete/restore/discard scenarios in spec 03. One step-3 run hit an
  infra-level SIGKILL (exit 137, `pw-runner` container itself exited 0, no OOM) unrelated to the
  code — confirmed via a clean retry.
- `/deep-review` (`deep-review-orchestrator`) found no SOLID violations across all four steps and
  confirmed no missed or incorrect renames; one KISS finding (the intersection-type generic
  `getOverlay()` signature, step 1) reviewed and kept as-is, consistent with ADR-082's own
  cast-avoidance precedent. Step 2's review surfaced one pre-existing, unrelated finding
  (`proceed()`'s silent no-op when the post-save refetch returns empty) — confirmed pre-existing via
  `git show` before this refactor, not introduced by it; tracked separately,
  not fixed here. Step 4's review surfaced one small duplication (the `Mode`-translation ternary
  still repeated in `CityOverlay`/`CategoryOverlay`'s `buildFormHandler()`) — fixed directly via a
  shared `AbstractTaxonOverlay.toHandlerMode()` helper.
  Step 3's review found nothing to report.

## ADR-084: Verifying CSS on Vaadin Shadow DOM components — `getComputedStyle` is unreliable for paint properties, real diagnostic color swaps are required

**Status:** Accepted

**Context:** A `!important` reduction pass (42 of 43 pre-existing
declarations removed, 1 confirmed necessary and kept) needed to verify, per declaration, whether
removing it changed real rendering. For plain elements (`html`/`body`, generic `<div>`s)
`getComputedStyle` was fully reliable. For CSS applied directly to Vaadin custom elements (Shadow
DOM web components: `vaadin-button`, `vaadin-text-field`, `vaadin-date-picker`), the same technique
gave a false negative: a permanent computed-style check on `.card-lightbox__nav`'s
`backgroundColor` failed identically whether `!important` was present, absent, or the whole file
was fully unlayered — proving the check was structurally blind to this rule's real effect, not that
a regression existed. Confirmed via a real diagnostic: forcing the same property to a bright,
unmistakable value (`red`) with no `!important` produced a byte-identical cropped screenshot to the
original translucent-white value — `background-color` set on this component's host never reaches
whatever paints its actual visual, regardless of value. The same technique on `color` (an inherited
property) showed the opposite: forcing it to `lime` produced a visibly green icon, confirming
`color` does cross the shadow boundary. A different component (`vaadin-text-field`/`QueryTextField`)
behaved differently again — `getComputedStyle` correctly reflected diagnostic `background-color`/
`outline` changes made with no `!important` (an initial screenshot mismatch turned out to be a
CSS-transition timing artifact, not a real discrepancy, confirmed by reading the value mid-transition).

**Decision:**
1. Never trust a plain `getComputedStyle` check alone to prove or disprove that a CSS rule visually
   applies to a Vaadin custom element's host — it can return the CSS-cascade-correct value while the
   component's shadow root paints something else entirely, independent of it.
2. Before removing `!important` (or making any other cascade-order change) on a rule targeting a
   Vaadin component's host, verify with a real diagnostic: temporarily force the property to an
   unmistakable, high-contrast value with no `!important`, deploy, and check either (a) a precise
   computed-style read, or (b) a cropped element screenshot taken after any CSS `transition` has
   settled, comparing content or visually.
3. `outline` is always safe to verify via `getComputedStyle` regardless of shadow DOM, since the CSS
   spec draws it outside any element's own box, unaffected by shadow content painted inside. `color`
   (inherited) reliably crosses the shadow boundary unless the component's own shadow template
   overrides it internally. `background-color`/`box-shadow` painted on the host are the ones that
   can silently fail to reach the real render — verify these per-component, never assume from
   category alone.

**Consequences:**
- Two permanent Playwright assertions now exist as a byproduct in `01-marketplace-empty-flow.spec.js`
  (body font-family; a query-block's `border-top-color` and a highlighted `QueryTextField`/
  `QueryDateTimeField`'s class/outline state) — cheap regression coverage for properties that had
  none before.
- Any future CSS cleanup pass touching a Vaadin component's own class-based styling should budget
  for this diagnostic-swap verification step, not assume a whole-suite pass (which only catches
  functional/locator regressions, not silent visual no-ops) is sufficient.

## ADR-083: Accent-color derivation via CSS Relative Color Syntax (`oklch(from ...)`/`rgb(from ...)`), not `color-mix()`

**Status:** Accepted

**Context:** The goal was deriving `--app-accent-primary`'s 9 dependent
tokens (plus its `-rgb` channel helper) from the one seed value, instead of 10 independently
hand-picked hex values — the same class of drift risk ADR-038 already hit once
for `--app-text-muted`. `color-mix(in srgb|oklab, var(--app-accent-primary) P%, black|white)` was
tried first and checked against real math (both plain sRGB and perceptual OKLab space): it fits 7
of the 9 tokens closely (error 0-12 out of 255 per channel), but cannot reproduce `-strong`
(`#1d4ed8`) or `-bold` (`#2563eb`) at all (error 27-37) — both carry a genuine hue shift, not just a
lightness change, and mixing toward an achromatic color (black/white) cannot express a hue shift.

**Decision:**
1. Every derived token uses CSS Relative Color Syntax against the base instead:
   `oklch(from var(--app-accent-primary) calc(l + ΔL) calc(c + ΔC) calc(h + ΔH))`, with `ΔL`/`ΔC`/`ΔH`
   computed per token to exactly reproduce today's hex value. One mechanism for all 9 tokens, no
   hand-picked exceptions.
2. `--app-accent-primary-rgb` (a literal channel-triplet helper for `rgba(var(...), alpha)` call
   sites) is removed entirely; its 7 call sites across 6 CSS files now use
   `rgb(from var(--app-accent-primary) r g b / alpha)` — the same Relative Color Syntax mechanism.
3. Browser support confirmed directly (caniuse, not assumed): 92.29% global, full support in
   Chrome/Edge 131+, Safari 18+, Firefox 133+ since late 2024/early 2025 — same tier already
   accepted for `color-mix()`/`oklch()`/`light-dark()` elsewhere in this task.
4. Since the derivation is an exact fit by construction, no visual change resulted — confirmed via
   the full Playwright `e2e --full --ux` suite (63/63) after fixing one pre-existing test literal
   (`ROLE_COLOR.admin` in `playwright/e2e/_flows/user-management.flow.js`) that asserted the old
   `rgb(29, 78, 216)` string; the browser now legitimately serializes the same color as
   `oklch(0.488166 0.217197 264.381)` since that's the color function the token is declared in.

**Consequences:**
- Rebasing `--app-accent-primary` to a different hue/lightness in the future shifts the whole
  9-token ladder relative to the new base automatically, instead of requiring 9 manual re-picks.
- Any Playwright assertion on a computed color derived from an `oklch(from ...)`/`rgb(from ...)`
  token must expect the browser's own serialization of that color function, not assume `rgb(...)`.
- The gallery/violet accent groups are deliberately **not** touched by this decision — revisited
  later based on this result.

**Rejected alternatives:**
- `color-mix(in srgb|oklab, ..., black|white)` — cannot express the hue shift `-strong`/`-bold`
  need, would force 2 of 9 tokens to stay hand-picked exceptions, defeating the "one mechanism"
  goal.

---

## ADR-082: `UiComponentFactory<T>` gains a second type parameter `P`, closing the last unchecked cast ADR-058 left open

**Status:** Accepted

**Context:** ADR-058 bounded `UiComponentFactory<T extends Configurable<T, ?>>` but explicitly left
one cast unavoidable: `build(P params)` still cast `get()` to `Configurable<T, P>`, since
`Configurable<T, ?>`'s own second type parameter is existential and can't be linked to the
caller-supplied `P`. An external SOLID/DRY review flagged this remaining
cast; verified it was real and genuinely not already closed by ADR-058, which only addressed the
`T` bound.

**Decision:**
1. `UiComponentFactory<T extends Configurable<T, P>, P> extends ComponentFactory<T>` — a second
   class-level type parameter `P`, linked to `T`'s own `Configurable<T, P>` bound. `build(P params)`
   is now `return get().configure(params);` — zero casts, zero `@SuppressWarnings("unchecked")`.
2. All 54 real declaration sites across 23 files in `marketplace-app` updated to the two-argument
   form (`UiComponentFactory<Xxx, Xxx.Parameters>`), each verified against that class's own actual
   `implements Configurable<T, P>` signature rather than assumed uniform — including the
   `OverlayFormBinder<X>` generic case, which needs `OverlayFormBinder.Parameters<X>` (itself a
   generic nested type), not the simple `Xxx.Parameters` pattern every other consumer uses.
3. Confirmed via a real `--unit` build (`BUILD SUCCESS`, `ArchitectureRulesTest` passing) that this
   change crosses no ArchUnit boundary rule.

**Consequences:**
- ADR-058's own recorded decision (item 1) is superseded by this entry — see ADR-058's own
  `Status:` update.
- Any future `Configurable<T, P>` consumer now declares `UiComponentFactory<T, P>` with both type
  arguments explicit; a single-argument declaration no longer compiles.

## ADR-081: `GET /api/taxons` returns the complete list; filter, sort and pages exist only for the management screen

**Status:** Accepted

**Applied:** 2

**Changed:** 2026-12-01

**Verified:** 2026-12-01

**Also affects:** marketplace-rest-api, taxon-spring-boot-starter, platform-commons

**Context:** a REST list endpoint takes filter, sort and pagination only when a real caller needs them.
The category and city screens show their entries by pages, with a name, state and period filter and a sort; API
and MCP callers need the whole dictionary to resolve ids and names.

**Decision:** `TaxonApiController.list()` takes no filter or sort parameters and returns every active
taxon of the type. `TaxonPort.getPageByType` and `countByType` with `TaxonFilterDto` serve the
management screen.

**History:**
- 2026-12-01: was no filter, sort or pagination for taxons in any layer; now the port offers them to the
  management screens and the REST list is unchanged; reason: the screens got pages, a filter and a sort.

---

## ADR-080: External REST API list endpoints — filter/sort bind onto the existing domain DTOs, pagination uses RFC 8288 `Link` + `X-Total-Count` headers, never an envelope or Spring HATEOAS

**Status:** Accepted (Taxon-specific portion reversed by ADR-081; Advertisement/ProviderProfile portions remain Accepted)

**Verified:** 2026-12-20

**Applied:** 3

**Also affects:** marketplace-rest-api, taxon-spring-boot-starter, marketplace-mcp

**Context:** `GET /api/advertisements`/`GET /api/provider-profiles`/`GET /api/taxons` (shipped as part
of the REST API infrastructure work) hardcoded an empty filter and unsorted results — no filter or
sort query parameter was exposed at all, despite the exact same capability already working in the
Vaadin UI and the orchestrator service layer underneath (`AdvertisementReadService.getFiltered`/
`.count`, same for `ProviderProfileReadService`). `TaxonPort` had no pagination/count capability at
any layer at all (`getAllByType`/`listAllByType` always returned the full unpaginated list) — the
repository (`TaxonRepository.findAllByType`) already had filter (`TaxonFilter`, matched by name)
and sort infrastructure (`SqlFilterBuilder`/`OrderByBuilder`), just no `LIMIT`/`OFFSET` or count.

Three real design questions needed resolving, each grounded in this codebase's own existing
precedent and industry practice (researched directly, not assumed):
1. **Where does filter/sort/pagination logic belong?** `query-lib/DECISIONS.md` ADR-003 explicitly
   freezes that library's SQL-DSL scope, rejecting "generic pagination abstractions" beyond the
   already-narrow `PaginationSqlBuilder.pageLimit`. `marketplace-orchestrator` must stay
   transport-agnostic (root `CLAUDE.md`'s 3-layer principle) — it already exposes `getFiltered`/
   `count`, but HTTP-specific concerns (query-param parsing, response headers) don't belong there
   either. `marketplace-rest-api` cannot import the UI's `AdvertisementFilterMeta`/
   `AdvertisementSortMeta` (wrong dependency direction — `marketplace-app` depends on
   `marketplace-rest-api`, not the reverse), so both sides independently reference the same
   `*Dto.Fields.*` constants instead of one sharing the other's class.
2. **How should filter validation stay in sync with the UI's own validation?** Already solved by
   construction: `AdvertisementFilterDto`/`ProviderProfileFilterDto` are the same DTOs the UI's own
   Binder validates (`@Size`, `@ValidRange` — real Jakarta Bean Validation constraints in
   `platform-commons`, not duplicated logic). Binding REST query parameters directly onto these DTOs
   via `@ModelAttribute @Valid` makes the identical constraints apply to REST for free, through the
   `ApiExceptionHandler`'s per-field 400 answer, whether Spring raises `MethodArgumentNotValidException`
   or, for a handler method that also constrains a plain parameter, `HandlerMethodValidationException`.
3. **How should pagination expose "next page" navigation?** Compared three real options: a
   hand-rolled `PageResponse<T>` envelope (breaks the existing plain-array response shape), Spring
   HATEOAS (`PagedModel`/`PagedResourcesAssembler` — a new dependency, more framework machinery than
   this project's own "explicit over implicit" principle favors), and an RFC 8288 `Link` response
   header (`rel="next"/"prev"/"first"/"last"`) plus `X-Total-Count` — the convention GitHub's and
   GitLab's own REST APIs already use. Chose the `Link`-header approach: no new dependency, no
   breaking change to the existing array response body, genuinely navigable pagination.

**Decision:**
1. Each list endpoint binds `GET` query parameters directly onto its existing `<Domain>FilterDto`
   via `@ModelAttribute @Valid` — no parallel REST-only filter DTO, except for `TaxonFilterDto`
   (new, `platform-commons`), needed because `TaxonPort` never had a filter DTO of its own at any
   layer before this (only an internal `TaxonFilter` inside `taxon-spring-boot-starter`, unreachable
   across the module boundary) — `TaxonFilterDto` mirrors that internal type's own one real field
   (`name`); its internal-only `showDeleted` field is not exposed, staying an admin-only concern
   already handled by the separate `listAllByType(includeDeleted)` method.
2. A `?sort=field,dir` query parameter, parsed by a new shared `SortQueryParser`
   (`marketplace-rest-api`, `org.ost.restapi.api.paging`) and validated against an explicit
   allow-list per controller, built from that domain's own response DTO's `@FieldNameConstants`
   `Fields.*` constants (`AdvertisementInfoDto`, `ProviderProfileDto`, `TaxonDto` — the latter
   gained `@FieldNameConstants` for this) — an unknown field is a 400
   (`ApiExceptionHandler` gained an `IllegalArgumentException` → 400 mapping for this). Taxon's own
   allow-list is deliberately narrower (`id` only) than what the repository's `SORT_FIELDS` list
   technically supports (`id`/`createdAt`/`updatedAt`) — `TaxonDto` itself carries no
   `createdAt`/`updatedAt` field, so exposing them as sort keys would let a caller sort by a field
   it can never see in the response body.
3. Pagination: a new shared `PageLinkHeaderBuilder`/`PagedResponseBuilder` pair
   (`marketplace-rest-api`, same package) builds the RFC 8288 `Link` header and sets
   `X-Total-Count`, reused identically by all three list endpoints. Response bodies stay plain
   `List<T>`, unchanged shape.
4. `TaxonPort` gained `getPageByType(type, locale, filter, page, size, sort)` + `count(type,
   filter)`, mirroring `AdvertisementPort`/`ProviderProfilePort`'s already-established
   `(FilterDto, page, size, Sort)`/`count(FilterDto)` shape exactly — not a new pattern, a third
   application of an already-twice-proven one. `TaxonRepository.findAllByType`/
   `TaxonService.listByType`'s `Sort` parameter became `Pageable` (carries `Sort` via
   `Pageable.getSort()`, plus page/size for `PaginationSqlBuilder.pageLimit`); the three pre-existing
   unpaginated callers (`getAllByType`, `listAllByType`, `getUsageCounts`) now pass
   `Pageable.unpaged(sort)`/`Pageable.unpaged()` — no behavior change for them.

**Rejected alternative — `PageResponse<T>` envelope:** rejected because it would have changed every
list endpoint's response body shape (a breaking change for the array-shaped responses already
shipped), for a benefit the header-based approach already delivers.

**Rejected alternative — Spring HATEOAS:** rejected as more framework machinery than this specific
need justifies — a hand-built RFC 8288 header string is a handful of lines
(`PageLinkHeaderBuilder`), not a new library dependency, matching root `CLAUDE.md`'s "explicit over
implicit" principle.

**Consequences:**
- A future new REST list endpoint follows this same three-part shape: bind query params onto the
  existing domain `FilterDto`, validate sort against that domain's own response-DTO `Fields.*`,
  delegate response assembly to `PagedResponseBuilder`.
- A list response carries the same DTO fields the Vaadin UI already shows to every visitor, anonymous
  ones included, so `AdvertisementInfoDto.createdByUserEmail` (the author tooltip on the card) is
  public over REST by design; hiding it would need a REST-only projection and is not done.
- Verified directly: unit 255/255 (`marketplace-rest-api` 49, up from 27 — new `SortQueryParser`/
  `PageLinkHeaderBuilder`/`PagedResponseBuilder` unit tests plus extended controller tests),
  integration 186/186 (3 new `TaxonRepository` pagination/count tests against real Postgres),
  `ArchitectureRulesTest` 20/20 unaffected.
- A `/deep-review` pass (`deep-review-orchestrator`) found and fixed one real DRY violation during this
  same implementation: the three controllers' `list()` methods duplicated the same 7-statement
  response-assembly sequence verbatim — extracted into `PagedResponseBuilder` before this ADR was
  written, so the shape described above already reflects the deduplicated version, not the
  as-first-written one.

---

## ADR-079: Build-enforced ArchUnit rule blocks direct `TaxonPort.replaceAssignments()` calls from starters; the diagram category it superseded is removed

**Status:** Accepted

**Also affects:** docs/architecture/scripts

**Context:** The Bounded Contexts diagram's "Cross-Starter Exceptions" tab existed to document a
specific, real historical bug class: a starter (`provider-profile`/`advertisement`) calling
`TaxonPort.replaceAssignments()` directly instead of routing the write through
`marketplace-orchestrator`'s `TaxonAssignmentWriteService`. Both known instances of this bug were
already fixed by the time this ADR was written — the tab's own regex-based regression guard
(`generate-architecture-model.sh`) had found nothing for a while — but nothing actually *prevented*
the bug from being reintroduced: `starters_must_not_import_sibling_starters`
(`ArchitectureRulesTest`) only blocks a starter importing another starter's own package; it does
not catch a starter injecting `ComponentFactory<TaxonPort>` (a `platform-commons` type, always
importable) and calling a write method on it directly. The diagram category was therefore a
documentation-time detector, not a build gate — a reintroduced bypass would only surface at the
next architecture-doc regeneration, not at PR time.

**Decision:**
1. New `@ArchTest` in `ArchitectureRulesTest.java`:
   `starters_must_route_taxon_assignment_writes_through_orchestrator` — fails the build if any class
   outside `org.ost.orchestrator..`/`org.ost.marketplace..`/`org.ost.restapi..`/`org.ost.taxon..`
   calls `TaxonPort.replaceAssignments()` directly (scanned via `getMethodCallsFromSelf()` +
   `getTarget().getOwner().isAssignableTo(TaxonPort.class)`, same custom-`ArchCondition` style as
   the existing `starters_must_not_import_sibling_starters` rule).
2. The "Cross-Starter Exceptions" diagram category (`docs/architecture/scripts/generate-architecture-model.sh`:
   `BC_CATEGORY_ORDER`/`BC_CATEGORY_LABEL`/`BC_CATEGORY_DESC`/`BC_LABEL_CATEGORY`'s `exceptions`
   entries, the `"category assignment via"` label and its regex-based extraction loop) is removed
   outright, along with its client-side JS mirrors (`BC_LABEL_MEANING`/`BC_CATEGORY_LABEL_JS`). It
   was the one category whose entire membership (a single label) is now guaranteed empty by a
   failing build rather than merely "currently empty" — permanently-empty documentation for
   something a build gate already guarantees is not worth the tab.

**Rejected alternative — keep the diagram category alongside the new rule:** rejected because the
two mechanisms had identical scope (both keyed on the same one method,
`TaxonPort.replaceAssignments()`) — keeping the diagram category bought no additional detection
coverage over the ArchUnit rule, only a strictly weaker, slower one (documentation-regeneration-time
instead of build-time).

**Consequences:**
- Verified directly: `ArchitectureRulesTest` passes (20/20, was 19/19 before this rule) against the
  current, already-clean codebase — the new rule is a regression guard, not a fix for a live
  violation.
- A future genuinely new class of starter-to-starter Port-write bypass (a different Port, a
  different method) is not automatically caught by this rule — it is scoped to the one concrete,
  historically-observed case, matching this file's own established precedent of narrowly-scoped
  custom `ArchCondition` rules rather than one generic "any write bypass" rule.

---

## ADR-078: External REST API authentication — a long-lived bearer API key for scripting, beside signed passes from the sign-in server

**Status:** Accepted

**Changed:** 2026-12-04

**Verified:** 2026-12-04

**Applied:** 2

**Also affects:** marketplace-mcp

**Context:** Building an external, Postman/Swagger-testable REST API (`marketplace-rest-api`) needed
a real authentication mechanism beyond the existing Vaadin session login. The API serves
programmatic/script access to a user's own account (external integrations, Playwright test
seeding). Considered reshaping the credential-issuance endpoint into a genuine OAuth2
client-credentials flow, since that is what Postman natively auto-refreshes without a custom script,
and OpenAPI models declaratively via `securitySchemes: oauth2`. People and web-chat assistants,
which a key cannot serve (it is long-lived and carries every right of its owner), come in with a pass
of the sign-in server instead.

**Decision:** For scripting the simpler, already-implemented pattern stays: a per-user, long-lived,
revocable bearer API key (`POST /api/api-keys` issues it behind HTTP Basic auth; `Authorization: Bearer
<key>` authenticates every other call, resolved via `ApiKeyAuthenticationProvider` →
`ApiKeyManagementService`). This is the same pattern Stripe, GitHub, OpenAI, and Anthropic's own
API use for exactly this use case (a user scripting against their own account) — a legitimate,
standard pattern in its own right, not a simplified OAuth2. Key hashing is SHA-256 of a 32-byte
`SecureRandom` value, not bcrypt/`PasswordEncoder` — bcrypt's deliberate slowness defends a
low-entropy human password against offline brute-force; it buys nothing for an already-random
256-bit token and would add real latency to every authenticated request.

Beside the key, a signed pass of the sign-in server is accepted: `PassDecoderFactory` checks the signature
(the signing keys are fetched from the issuer at a limited rate), the issuer, the audience (`<issuer>/api` or
`<issuer>/mcp`) and the expiry, and refuses key-bound passes; the person is the local user the subject maps to.
A pass holds no administrator or moderator right, cannot manage API keys or delete an account, and a write needs
the scope `marketplace.own`.

The MCP server (`marketplace-mcp`) reuses these credentials unchanged: an agent's connection carries
the person's own key or pass, the module forwards the `Authorization` header to the REST API as received,
holds no credential of its own and never authenticates on the caller's behalf, so every tool call
is authorized, rate-limited and audited as that account.

**Rejected alternatives:**
- **A service key held by the MCP module** — every agent would act as one shared account, losing
  per-person ownership, limits and audit.
- **`mcp-server-security` (community project)** — OAuth2 with JWT only, a basic API-key mode, not
  endorsed by Spring AI, and no stated Spring Boot 4 compatibility; the forwarded key needs none
  of it.
- **OAuth2 client-credentials flow as the scripting key** — the natural fit for Postman/Swagger's native
  no-script auto-auth, but solves a different problem: delegated third-party authorization, multiple
  registered clients, short-lived token rotation. None apply to a person scripting their own account (one
  "client" = the account owner); third-party clients are served by the sign-in server, not by reshaping the
  key. Doing it for the key would need a refresh-token mechanism, a client-registration concept, and
  scopes, purely so Postman's UI doesn't need a 5-line pre-request script. Rejected as disproportionate
  complexity (YAGNI) for the actual requirement.
- **bcrypt/`PasswordEncoder` for key hashing** — no benefit for an already-high-entropy random
  token; only adds latency.

**History:**
- 2026-12-04: was the API key as the only credential of the REST API, OAuth2 rejected; now a signed pass of the sign-in server is accepted beside the key, the key staying for scripting; reason: web-chat assistants accept only a standard sign-in and a key is long-lived and carries every right of its owner.

---

## ADR-001: All Vaadin UI consolidated in marketplace-app
**Status:** Accepted

**Changed:** 2026-11-15

**Verified:** 2026-11-15

**Context:** Two phases — (1) UI extracted from individual starters into a short-lived
`marketplace-ui` module; (2) `marketplace-ui` merged back into `marketplace-app` (no second
consumer existed, Maven module boundary added cost with no benefit) and domain logic moved to
dedicated starters.

**Decision:** All Vaadin UI lives in `marketplace-app` (`org.ost.marketplace.ui.*`). No starter
contains UI code. `marketplace-app` imports starters only via platform-commons contracts
(`UserPort`, `AdvertisementPort`, `AuditPort`, `AttachmentPort`, `UserDto`, etc.).
The audit and activity `*HookImpl` implementations live in `marketplace-orchestrator`; `marketplace-app`'s `spi/` holds only `SessionActorHookImpl` and `UiLabelHookImpl`.

**Consequences:** CSS rule: all CSS lives in `marketplace-app/src/main/frontend/themes/my-app/`
— Vaadin 25 Vite build does not include CSS from `@CssImport` in JAR starters.

**History:**
- 2026-11-15: was `*HookImpl` and `*PortImpl` orchestrators living in `marketplace-app`; now the audit and activity hook implementations live in `marketplace-orchestrator` and `marketplace-app` keeps only `SessionActorHookImpl` and `UiLabelHookImpl`

---

## ADR-002: No JPA / no Hibernate — JdbcClient + inline SQL
**Status:** Accepted

**Context:** JPA/Hibernate introduces hidden lazy-loading bugs, N+1 queries, and magic that
conflicts with the "explicit over implicit" architecture principle.

**Decision:** All database access via `JdbcClient` with SQL inlined directly in repository methods.
`CrudRepository<T, Long>` only for trivial `save`/`findById`/`deleteById` — never for custom queries.

**Consequences:** Rejected: Spring Data JPA — too much hidden magic.

---

## ADR-003: Inline SQL repository style — no descriptor layer
**Status:** Accepted

**Changed:** 2026-11-15

**Verified:** 2026-11-15

**Applied:** 1

**Context:** A prior `SqlEntityDescriptor` / `SqlCommand` descriptor layer required jumping to
constants classes to read any query.

**Decision:** SQL inline per method — text block `"""..."""` for multi-line, single-line string
otherwise. No `TABLE`, `ALIAS`, `SOURCE`, or single-use SQL string constants.
- `@SuppressWarnings("java:S1192")` on every repository class.
- `MapSqlParameterSource` constructed inline per method.
- Dynamic SQL assembled with `.formatted()`, never `+` concatenation.
- `SqlFilterBuilder.build(params, filter, prefix)` — prefix is part of the call.
- No `WHERE 1=1`: `WHERE` is written only when at least one condition exists; the prefix passed to
  `SqlFilterBuilder.build` is `" WHERE "` or `" AND "`, and several optional conditions are collected
  in a list and joined with `" AND "`.
- `OrderByBuilder.build(sort, fields)` (the second parameter is a `List<SortField>`) returns `" ORDER BY ..."` with leading space.

**Consequences:** The Descriptor layer (`SqlEntityDescriptor`, `SqlCommand`, `SqlDescriptorField`,
`SqlEntityProjection`, `SqlFixedQuery`, `RepositoryCustom`) fully removed from the codebase.
When adding a new repository method, write the full SQL inline. Never extract a SQL fragment to
a constant unless genuinely reused across 2+ methods.

**History:**
- 2026-11-15: was a fragment becoming a constant when shared across 3+ methods and genuinely non-trivial; now when genuinely reused across 2+ methods

---

## ADR-005: Modular storage — contract in attachment-starter, not marketplace
**Status:** Accepted

**Context:** Storage only exists to serve attachments — no use case for storage without attachments.

**Decision:** `StorageService` interface and implementations live in `attachment-spring-boot-starter`
(`org.ost.attachment.services` — moved from the originally accepted `org.ost.attachment.storage`
package at some point, decision itself unaffected). UI components use `ObjectProvider.ifAvailable()`
to degrade gracefully when the attachment starter is absent.

**Consequences:** Rejected: keeping `storage-s3-spring-boot-starter` as a separate module —
two modules with a mandatory one-way dependency and no realistic decoupling scenario.

---

## ADR-006: Audit subsystem in audit-spring-boot-starter; domain calls via AuditPort
**Status:** Accepted

**Context:** Audit is infrastructure, not domain. Domain services calling audit internals directly
would couple business logic to audit infrastructure.

**Decision:** The full audit subsystem (write + read sides) lives in `audit-spring-boot-starter`.
All Vaadin audit UI lives in `marketplace-app`. Domain services call `AuditPort` (contract interface).
The starter contains zero advertisement-specific knowledge — all domain coupling expressed through
SPIs (`AuditDomainHook`, `AuditActivityEnrichHook`), both now implemented in
`marketplace-orchestrator` (`org.ost.orchestrator.spi`) — see `.claude/rules/marketplace-orchestrator.md`'s
"Forwarder SPI pattern" for why the two implementations that still need a UI-shell resource go
through a forwarder SPI instead of living directly in `marketplace-app`.

**Consequences:** Rejected: conditional Spring annotations in `platform-commons` — contracts must
be Spring-free pure Java.

---

## ADR-007: @EnableMethodSecurity active; @PreAuthorize not at class level on services
**Status:** Accepted

**Context:** Vaadin view beans are initialized on the first HTTP request — before the user
authenticates. Class-level `@PreAuthorize` on services breaks this initialization with
`AuthorizationDeniedException`.

**Decision:** `@EnableMethodSecurity` added to `SecurityConfig`. `@PreAuthorize("isAuthenticated()")`
NOT applied at class level on services. `/health` endpoint is intentionally public.
Future non-public REST endpoints use `@PreAuthorize` at method level on the controller.

**Consequences:** Rejected: class-level `@PreAuthorize` on `AdvertisementService`,
`AuditReadService`, `UserSettingsService` — confirmed broken via smoke tests.

---

## ADR-008: Double-click guard on save buttons via setEnabled
**Status:** Accepted, mechanism superseded by ADR-020 (2026-07-01, corrected 2026-07-16)

**Context:** Rapid double-click submits the form twice, causing duplicate saves.

**Decision:** Save buttons are disabled on click to prevent a double submit.

**Consequences (updated 2026-07-16 — verified against current code, original text was stale):**
The guard no longer lives in each handler's `activate()` with a `finally` block re-enable, as
originally described here. It now lives in shared
`AbstractFormOverlayModeHandler.wireSaveGuard()` (`saveBtn.setEnabled(false)` on click, no
`finally` block anywhere in this flow) — re-enabling happens instead via `afterSave(boolean)` →
`updateButtons()` in each concrete handler (e.g. `AdvertisementFormOverlayModeHandler
.afterSave()`), called unconditionally from every branch of `AbstractEntityOverlay.handleSave()`.
This is ADR-020's later, more general lifecycle mechanism — this entry should have been marked
Superseded when ADR-020 landed and wasn't; corrected here instead of duplicating ADR-020's fuller
description.

---

## ADR-009: ValidRange.List without @Constraint; ValidRangeValidator caches field lookups
**Status:** Accepted

**Context:** Jakarta Bean Validation 3.0 spec says container annotations should carry
`@Constraint(validatedBy = {})`, but Hibernate Validator (confirmed on Spring Boot 4.0.6) does NOT support
this for class-level (`ElementType.TYPE`) constraints — adding it causes `HV000030: No validator
could be found` at runtime.

**Decision:** The inner `@List` annotation on `@ValidRange` intentionally omits
`@Constraint(validatedBy = {})`. `ValidRangeValidator` caches reflected fields in a static
`ConcurrentHashMap` keyed by `FieldKey(class, start, end)`.

**Consequences:** Rejected: adding `@Constraint(validatedBy = {})` to `ValidRange.List` —
confirmed broken at runtime via smoke tests.

---

## ADR-010: Restore semantics — restore TO snapshot, not BEFORE snapshot
**Status:** Accepted

**Verified:** 2026-11-19

**Context:** The previous behavior restored to the state *before* a change, not *to* that
snapshot — inverting the UX expectation.

**Decision:** Clicking a restore button restores the entity to the state captured in the clicked
entry's snapshot, via `AuditPort.getSnapshotContent(entityType, entityId, snapshotId, targetClass)`. Diff display works
directly from snapshot pairs, with no separate "previous snapshot" lookup. Every restore entry
point — `handleRestoreFromActivity` in `AdvertisementFormOverlayModeHandler`,
`AccountNameFormModeHandler`, `ProviderProfileFormOverlayModeHandler` and `SettingsFormModeHandler`, and the
restore flow of `AbstractTaxonFormOverlayModeHandler` (shared by `CategoryFormOverlayModeHandler` and
`CityFormOverlayModeHandler`) — maps the
snapshot directly into its own `*EditDto` and calls `loadRestored(dto)`; the actual persistence
happens only once the user explicitly saves the form.

**Consequences:** There is no dedicated `*.restoreToSnapshot()` server-side method anywhere in the
codebase — restoring is client-side form population only, going through each domain's normal
`save()` path.

---

## ADR-012: No shared UI module — plain-class pattern for future sharing
**Status:** Accepted

**Context:** No actual cross-module UI duplication exists as of 2026-05-26. `PaginationBar` and
`EmptyStateView` exist only in `marketplace-app`. Multiplying modules has real cost.

**Decision:** No new UI module (`advertisement-ui-core` or similar). If cross-module sharing ever
becomes real, move the component to `platform-commons` as a plain class (no `@SpringComponent`,
no `@Scope`). Each consuming module declares its own `@Bean @Scope("prototype")` in a local
`@Configuration`.

**Consequences:** Rejected: separate `advertisement-ui-core` module.
Rejected: making `platform-commons` a starter — commons has no Vaadin dependency.
Prerequisite for any component moved to commons: remove all marketplace-specific imports
(`I18nKey`, `I18nParams`, `PaginationDefaults`) — pass as constructor parameters instead.
`AuditUiPort` (an earlier SPI indirection layer between marketplace UI and the audit snapshot
binder) was removed for the same reason — no second consumer ever existed — leaving
`OverlayFormBinder` used directly by marketplace-app UI components; do not re-introduce it.

---

## ADR-013: AbstractViewOverlayModeHandler — template method for view overlays; tab machinery has since moved to AbstractFormOverlayModeHandler
**Status:** Superseded by current code, corrected 2026-07-27 (see ADR-057, which already removed
this class's secondary/tertiary-tab machinery — this entry hadn't been updated to match)

**Changed:** 2026-11-15

**Context:** `AdvertisementViewOverlayModeHandler` and `UserViewOverlayModeHandler` had identical
tab-switching and lazy-loading boilerplate (~15 lines each).

**Original decision (no longer current):** all "view mode" overlay handlers extended
`AbstractViewOverlayModeHandler`, which provided the tab-switching machinery described below
(`SecondaryTabDef`/`TertiaryTabDef` records, `buildSecondaryTab()`/`buildTertiaryTab()` hooks).

**Current reality:** `AbstractViewOverlayModeHandler` now has exactly two abstract methods —
`buildPrimaryContent()` and `buildHeaderActions()` — and no tab machinery at all (confirmed by
reading the class directly; this shrinking is ADR-057's doing, "dead since the Timeline-tab
extraction"). The tabbed-content pattern this ADR originally described no longer exists: it moved to
`AbstractFormOverlayModeHandler.buildTabbedContent(Tabs, Tab, Div, Supplier<Component>)` (a different base class,
used by *form* handlers, the Edit/Activity tab pair) and was later removed (see
`.claude/rules/marketplace-app.md`, "History access").

**Consequences:** Rejected (still applies): `TabbedOverlayContent` as a Spring `@Prototype`
`Configurable` bean — passing live UI components as `Parameters` violates the convention that
Parameters carry data/config, not pre-built component trees.

**History:**
- 2026-11-15: was a tabbed-content pattern living on `AbstractFormOverlayModeHandler.buildTabbedContent`; now removed from the code

---

## ADR-014: Audit writes belong in the service layer, not the UI
**Status:** Accepted

**Verified:** 2026-11-15

**Context:** `AccountOverlay.handleSave()` was calling `auditPortFactory.captureUpdate(...)`
directly — the only place in the entire UI layer that fired an audit write. All other entities
correctly placed audit calls inside the service.

**Decision:** `AuditPort.captureUpdate` / `captureCreation` / `captureDeletion` must only be
called from `*Service` classes — never from UI overlays, view components, or `*HookImpl` classes.
`UserPreferencesService.save()` now loads old settings, saves, publishes the domain event, and
captures the audit entry.

**Consequences:** When a save/update/delete operation needs to be audited, put the `AuditPort`
call at the end of the corresponding `*Service.save()` / `*Service.delete()` method. The UI
layer calls the service; the service handles persistence + audit atomically.

---

## ADR-015: *HookImpl — no snapshot inspection, pure delegation
**Status:** Accepted

**Verified:** 2026-11-15

**Context:** A display-name resolution method of `AuditDomainHookImpl` (now `resolveNames`, `findExisting` and `castIfKnown` in `marketplace-orchestrator`) was directly accessing `ad.title()` and
`u.name()` from snapshot DTOs and applying a null guard — business logic embedded in a hook.

**Decision:** `*HookImpl` methods must not access fields of snapshot DTOs or apply any
formatting/resolution logic. Each switch branch must contain exactly one service call.
Entity-type routing (a `switch` over `EntityType`) is the only permitted logic in a `*HookImpl`.

**Consequences:** If a `*HookImpl` method needs entity-specific data, add a method to the
corresponding `*Service` and delegate.

---

## ADR-016: Full user decoupling — marketplace no longer imports org.ost.user.* internals
**Status:** Accepted

**Applied:** 1

**Changed:** 2026-12-03

**Verified:** 2026-12-03

**Context:** marketplace-app previously imported `User` entity, `UserService`, `UserSettingsService`,
and `UserPrincipal` directly — violating the module import rule.

**Decision:**
- A password sign-in yields the decimal actor id as the principal; on every chain `Authentication.getName()` is that id, and
  `AuthContextService` reads the account and the saved language by it, once per request (`CurrentUserMemo`, dropped through
  `CurrentUserChangeHook` by the profile write path and by account deletion). The site's security chain ends the session of an
  account that is no longer active.
- `UserAccountPort` (split out of `UserPort`) has `save(UserProfileDto, Long actingUserId)`; no starter writes the security context.
- All 22 files now use `UserDto`/`UserPort` from platform-commons exclusively.

**Consequences:** `UserSortMeta` and `UserQueryConfig`: `User.Fields.*` replaced with string
literals (field names are stable). `UserMapper` maps `UserDto → UserEditDto`.

**History:**
- 2026-12-03: was an `AuthenticatedPrincipal` contract with a principal refresh through `UserAccountPort`; now the id as the principal and a read by id; reason: one principal shape for every sign-in path, without type branching, and no stale name after a rename.
- 2026-12-03: was a request memo dropped by profile writes only, with a deleted account keeping its site session; now deletion drops it too and the session is ended; reason: saving a form failed and the language could not be changed in such a session.

---

## ADR-018: Top-level Timeline tab
**Status:** Accepted

**Applied:** 1

**Changed:** 2026-12-20

**Context:** Per-overlay timeline queried by `actor_id` only. A top-level tab with proper filters
gives full audit context without navigating into individual overlays.

**Decision:** Added a dedicated **Timeline** navigation tab (alongside Listings and Users) with
filter, sort, and pagination. Inline timeline tabs removed from `UserOverlay` and `SettingsOverlay`.

Components: `TimelineView` (`@UIScope`), `TimelineQueryBlock`, `AuditTimelineListRenderer`,
`AuditTimelineRowRenderer`, `PaginationBar`. Visibility gated by `access.canView()`.
USER role: only own activity (actor filter forced server-side by `AccessEvaluator`).

**Consequences:** Tab switching uses `setVisible()`, not detach and attach, so a view built once would show stale data after mutations: the owner of the tabs calls `TimelineView.refreshOnTabSelect()` on each selection, and `init()` loads nothing.

**History:**
- 2026-12-20: was `TimelineView` overriding `setVisible(boolean)` to reload; now the main view calls `refreshOnTabSelect()` on each selection and `init()` loads nothing; reason: a view behind a tab loaded its data when the page was built

---

---

## ADR-019: Taxon/Category domain extracted as standalone starter
**Status:** Accepted (done 2026-06-26)

**Verified:** 2026-12-31

**Changed:** 2026-11-15

**Context:** Advertisement categories (and future tags) are a classification taxonomy that:
- spans multiple entity types (`ADVERTISEMENT`, potentially `USER`, etc.)
- requires soft-delete + restore (same as advertisement/user)
- needs multilingual translations (locale-keyed)
- must be audited (category assignments recorded in audit_log)

Embedding this inside `advertisement-spring-boot-starter` would couple two distinct domains and
prevent reuse across other entity types.

**Decision:** New `taxon-spring-boot-starter` module owns:
- `taxon`, `taxon_translation`, `taxon_assignment` tables (Liquibase changelog at `db/taxon-changelog/`)
- `Taxon`, `TaxonTranslation`, `TaxonAssignment` entities
- `TaxonService`, `TaxonAssignmentService` — business logic
- `DefaultTaxonPort` — coordination layer (not pure delegation: it resolves translations and builds DTOs)
- `TaxonProperties` — configurable `defaultLocale` for translation fallback

SPI contracts in `platform-commons`:
- `TaxonPort` (caller → starter) — CRUD, assignment management, batched queries

Marketplace-app additions:
- `AbstractTaxonManagementView` (with `CategoryManagementView` and `CityManagementView`) + `AbstractTaxonOverlay` + `AbstractTaxonFormOverlayModeHandler` + `AbstractTaxonViewOverlayModeHandler`
- `ReferenceDataView` — tab container for taxon management (nested sub-tabs)
- **Resolved 2026-07-17:** this ADR originally required a dedicated
  `TaxonAuditHook` → `TaxonAuditHookImpl` → `TaxonActivityService` chain recording category
  assignment changes to the audit log independently. That chain was never built (`TaxonAuditHook`
  had zero implementations; `TaxonActivityService` never existed). Investigation found the
  underlying need was already met differently: every taxon assignment change in this codebase
  happens exclusively inside an advertisement save/delete (`AdvertisementSaveService`/
  `AdvertisementService`, both via `TaxonPort.replaceAssignments()`), which already produces its
  own audit snapshot capturing the before/after category set
  (`AdvertisementSnapshotDto.categoryIds`). The actual, narrower bug was that the Timeline tab
  rendered raw taxon ids instead of resolved names in that diff (the Activity tab already resolved
  them) — fixed in `AdvertisementAuditEnrichService`. `TaxonAuditHook` was removed entirely rather than
  implemented, along with the unused `TaxonPort.assign()`/`unassign()`/`findByCode()` methods
  (zero callers).

`TaxonType` enum (in `platform-commons`) — was a closed set of just `CATEGORY` when this ADR was
written; **`CITY` was added since (F-02, ADR-065)**, confirming the "release-level change" this
paragraph warned about did happen, with UI/audit/seed-entry work exactly as anticipated.

Advertisement filtering by category: `AdvertisementRepository` appends the `SqlPredicate` built by
`TaxonPort.categoryAndCityPredicate(...)` to its own statement — no `taxon_assignment` SQL in
advertisement code.

**Consequences:**
- `EntityType.TAXON` added to `platform-commons` for audit records of taxon entity changes.
- `ReferenceDataView` added as a new top-level navigation tab with sub-tabs per taxon type.
- `DefaultTaxonPort` is permitted to contain coordination logic (translation fallback chain,
  DTO assembly) because the alternative would require exposing TaxonTranslation internals
  to marketplace-app — that would be a worse boundary violation.

**History:**
- 2026-11-15: was category filtering translating taxon ids into entity ids through `TaxonPort.findEntityIdsWithAnyTaxon()`; now `AdvertisementRepository` appends the `SqlPredicate` from `TaxonPort.categoryAndCityPredicate(...)`

---

---

## ADR-020: AbstractEntityOverlay<H> — currentFormHandler and save/cancel lifecycle in base class
**Status:** Accepted (done 2026-07-01)

**Verified:** 2026-11-15

**Context:** Concrete overlay classes (`AdvertisementOverlay`, `AccountOverlay` — then the separate `UserOverlay`
and `SettingsOverlay` — and `AbstractTaxonOverlay` — then `TaxonOverlay`) each duplicated the same `currentFormHandler` field, `handleSave()` try/catch
block, `doCancel()` dispatch, and `hasUnsavedChanges()` check. Any fix in one overlay had to be
applied to all others.

**Decision:** `AbstractEntityOverlay<H extends AbstractFormOverlayModeHandler<?>>` now owns:
- `protected H currentFormHandler` — typed field for the active form handler
- `protected final handleSave()` — shared save lifecycle (try/catch, `afterSave(bool)`, `proceed()`)
- `protected final doCancel()` — calls `currentFormHandler.discardChanges()`, then `afterDiscard()`
- `protected final hasUnsavedChanges()` — null-safe check via `currentFormHandler.hasChanges()`

Concrete overlays implement abstract hooks: `saveConfig()`, `proceed()`, `afterDiscard()`.

**Consequences:**
- `switchTo()` must reset `currentFormHandler = null` before the switch expression — without this,
  after `VIEW → EDIT → VIEW` the handler remains non-null and `hasUnsavedChanges()` returns `true`.
- `SaveConfig` record `(I18nKey success, I18nKey validFailed, I18nKey saveError, I18nKey conflict)`
  declares error key mapping per overlay type — `conflict` added by ADR-029 (optimistic-locking
  UI) after this ADR was written; noted here 2026-07-13 since this ADR's body was never amended.

---

## ADR-021: QuillEditor — custom Vaadin web component for rich-text editing
**Status:** Accepted
**Applied:** 1

**Changed:** 2026-07-04

**Verified:** 2026-11-15

**Context:** Advertisement descriptions require rich-text formatting (bold, italic, links, paragraph
blocks). Vaadin's built-in `TextArea` is plain-text only; embedding Quill as a web component
gives native Vaadin field integration with value binding.

**Decision:** `QuillEditor` extends `AbstractSinglePropertyField<QuillEditor, String>`, registered
via `@Tag("quill-editor")`, `@NpmPackage(value="quill", version="2.0.3")`, and `@JsModule("./quill-editor.js")`.
Implements `HasSize` and `HasLabel` for standard Vaadin field behavior. The custom element handles
Quill initialization and bidirectional value sync.

**Consequences:**
- `quill-editor.js` lives in `marketplace-app/src/main/frontend/` (Vaadin Vite entry).
- HTML output is sanitized server-side in `AdvertisementService` through `HtmlSanitizer.sanitize(...)` (`html-sanitizer-lib`) using OWASP HTML Sanitizer
  (`Sanitizers.FORMATTING.and(LINKS).and(BLOCKS)`) — server never trusts raw HTML from the client.
- Used in `AdvertisementFormOverlayModeHandler` and `ProviderProfileFormOverlayModeHandler` for description fields.
- All programmatic content loads (`connectedCallback()` initial load, `set value()`) go through
  `quill.setContents(delta, 'silent')`, so a stored value never dispatches a spurious `value-changed`
  that `Binder` (which has no `fromClient`-aware guard) would take as an edit. The `text-change`
  listener needs no source filter: anything reaching it is a genuine change, including an external
  `quill.setContents(delta)` call, which Quill tags `'api'`, not `'user'`.

**History:**
- 2026-07-04: was content loaded by direct `this.__quill.root.innerHTML = ...` assignment, which Quill treats as a `'user'` change and re-serializes differently, firing a spurious `value-changed` that `Binder` took as an edit (Save/Discard active on open); now every programmatic load goes through `quill.setContents(delta, 'silent')`; reason: Quill's `'silent'` source never fires `text-change`, so there is no echo to filter

---

## ADR-022: isCurrentState — criteria for "Current state" badge vs Restore button
**Status:** Accepted

**Context:** The audit activity panel shows a "Current state" badge on historical versions that
match the current entity state, and a "Restore" button on versions that differ. The criteria for
equality must cover all user-visible fields so that the badge only appears when restoring would
have no effect.

**Decision:** A historical snapshot is considered "current state" when its full
`AdvertisementSnapshotDto` record equals the current one via `Objects.equals` — covering `title`,
`description`, `categoryIds`, and `attachmentSnapshotId` (a soft reference to the attachment
gallery's current snapshot id). Media is compared as part of the same single record-equality
check as every other field, since `attachmentSnapshotId` lives directly on the record — no
separate hook call. `AuditActivityRowRenderer` computes the badge with exactly one line:
`Objects.equals(h.snapshotData(), cfg.currentSnapshot())`. If any field differs, the "Restore"
button is shown; if all are identical, the badge is shown.

`AdvertisementSnapshotDto` stores `categoryIds` as a `List<Long>` of numeric category ids, sorted
at construction time, compared and diffed via `Objects.equals`/`FieldChange` — the diff display
formats ids to a comma-separated string only for the UI, the stored/compared value itself is
numeric ids. `CategoryChangeSnapshotDto` and the `AuditableSnapshot.isVisible()` mechanism do not
exist — category-change information rides in the main `AdvertisementSnapshotDto` diff; there is no
row-hiding machinery.

---

## ADR-023: TransactionTemplate orchestrator — preferred pattern for multi-step backend operations
**Status:** Accepted

**Changed:** 2026-11-15

**Verified:** 2026-11-15

**Context:** Some save flows require calling multiple ports in a specific order within one
transaction. The canonical example: `advertisementPort.save()` → `captureSnapshot` →
`taxonPort.replaceAssignments()`. With `@Transactional` on service methods, the order is
controlled by implementation details buried inside each starter's service — invisible to the
caller. Self-invocation tricks (inner `@Component`, self-injection) work but obscure intent.

**Decision:** Use `TransactionTemplate` in a dedicated `*SaveService` (or `*Orchestrator`) class
in `marketplace-orchestrator` whenever a save flow requires:
- calling two or more ports in a controlled order, AND/OR
- mixing non-transactional work (S3, external calls) with transactional DB writes

Pattern:
```java
@Service
@RequiredArgsConstructor
class FooSaveService {
    private final TransactionTemplate tx;

    public Long save(FooSaveDto dto, Long actorId,
                     Runnable preCommitExternal,  // S3, external — outside TX
                     Runnable captureSnapshot) {  // DB only — inside TX
        preCommitExternal.run();                  // outside transaction

        return tx.execute(status -> {
            Long savedId = fooPort.get().save(dto, actorId);
            captureSnapshot.run();                // before side-effects that shift audit window
            barPort.ifAvailable(p -> p.doSideEffect(savedId, dto));
            return savedId;
        });
    }
}
```

`TransactionTemplate` is auto-configured by Spring Boot from `PlatformTransactionManager` —
inject directly, no `@Bean` declaration needed. Inner port `@Transactional` methods join the
existing TX via default `REQUIRED` propagation.

**Consequences:**
- Transaction boundary is explicit and visible in code — not hidden behind `@Transactional` on a
  deeply nested service method.
- Non-transactional work (S3) is clearly separated from DB work by position in the method.
- Order of operations is enforced structurally, not by convention.
- Rejected: inner `@Component` static class — workaround that obscures why the extra class exists.
- Rejected: self-injection (`@Lazy @Autowired FooService self`) — same workaround category.
- Rejected: two separate `@Transactional` service classes — atomicity not guaranteed across calls.

**History:**
- 2026-11-15: was the `*SaveService` living in `marketplace-app`; now it lives in `marketplace-orchestrator`

---

## ADR-024: Jsoup-based, defense-in-depth description length validation
**Status:** Accepted (done 2026-07-04)

**Changed:** 2026-11-15

**Also affects:** advertisement-spring-boot-starter

**Context:** `AdvertisementSaveDto.DESCRIPTION_MAX_LENGTH = 2000` existed as a constant but was
enforced only by a client-reachable, regex-based binder validator
(`html.replaceAll("<[^>]+>", "")` + length check) that tag-spam could bypass — formatting tags
like `<b></b>` survive the OWASP sanitizer (it preserves allowed tags), so thousands of empty
ones pass the stripped-text check while still bloating the stored HTML
(`backlog/completed/tasks/issue-description-length-tag-spam.md`). No server-side length
guard existed at all — a direct port call bypassing the UI could persist an unbounded
description.

**Decision:** three-layer validation, none of them removable without reopening a gap:
1. **Raw-size cap** — `@Size(max = DESCRIPTION_RAW_MAX_LENGTH = 20_000)` on
   `AdvertisementSaveDto.description` (`platform-commons`) — plain Bean Validation, no new
   dependency, bounds worst-case payload size before any parsing.
2. **UI content check** — `AdvertisementFormOverlayModeHandler`'s binder validator replaced
   the regex with `Jsoup.parse(html).text().length() <= DESCRIPTION_MAX_LENGTH`.
3. **Service-level guard** — `AdvertisementService` calls `HtmlSanitizer.sanitize(html, DESCRIPTION_MAX_LENGTH)`
   (`html-sanitizer-lib`), which applies the same Jsoup check to the *sanitized* HTML, throwing
   `IllegalArgumentException` on overflow. No new exception-handling plumbing was needed:
   `AbstractEntityOverlay.handleSave()` already has a generic `catch (Exception e)` that shows
   `e.getMessage()` via `NotificationService`.

`org.jsoup:jsoup:${jsoup.version}` (`1.24.1`, a root-pom property, same pattern as
`aws-s3-sdk.version`) is declared in `marketplace-app` and `html-sanitizer-lib` — **not** in
`platform-commons`, keeping the shared kernel
dependency-free per its governance rules. The one-line Jsoup check is intentionally duplicated
in both layers (UI binder for fast feedback, `HtmlSanitizer` for real enforcement) rather than
factored into a shared utility called from the UI — a single line of logic does not justify a
cross-module abstraction.

**Consequences:**
- The Quill UI character counter and `advertisement.description` DB column limit were unblocked
  by this ADR and have since been added.
- Any future field with the same "rich HTML but bounded visible text" shape should follow the
  same three-layer pattern rather than reaching for `@Size` directly on the HTML string.

**History:**
- 2026-11-15: was a service-level guard in `AdvertisementService.sanitizeHtml()` calling a new `validateDescriptionLength()`, with jsoup added to `advertisement-spring-boot-starter`; now `HtmlSanitizer.sanitize(...)` in `html-sanitizer-lib` carries the check and jsoup is declared in `marketplace-app` and `html-sanitizer-lib`

---

## ADR-025: Deny-by-default at the Spring Security URL layer is incompatible with this app's Vaadin routing model

**Status:** Accepted

**Applied:** 1

**Context:** Hardening `SecurityConfig` from `anyRequest().permitAll()`
to `anyRequest().denyAll()` (permitting only `vaadinInternalRequestMatcher` and `/health`), to
guard against future public REST endpoints being accidentally exposed, was proposed and tried.
Deployed and tested via
the full Playwright e2e suite: **0/46 tests passed** — the root page itself never rendered.

Root cause, confirmed via `HandlerHelper.isFrameworkInternalRequest`'s actual implementation:
it matches only Vaadin's internal AJAX/RPC traffic (UIDL, heartbeat, push, upload, dynamic
resource requests) — **not** the root page bootstrap (`GET /`) that serves the application shell.
Since `MainView` is the sole `@Route("")` and the entire app is one Vaadin SPA behind that single
route, `anyRequest().denyAll()` blocks the application shell itself, not just hypothetical future
REST endpoints.

This is consistent with ADR-007: access control for Vaadin views in this app is enforced *inside*
the view (`AccessEvaluator`, hidden tabs), not via Spring Security URL matching — a direct
consequence of Vaadin initializing view beans before authentication completes.

**Decision:** Reverted to `anyRequest().permitAll()`. Deny-by-default at the URL layer does not
apply to a monolithic Vaadin SPA; instead, each future non-Vaadin REST controller (webhooks,
sitemap, etc.) must declare its own explicit `requestMatchers(...)` rule ahead of the Vaadin
catch-all, as a discipline/process rule rather than a global switch.

**Consequences:**
- `SecurityConfig` keeps `anyRequest().permitAll()`; only `/health` and the Vaadin internal
  matcher get explicit rules.
- Any new REST controller added later must add its own security rule *before* the catch-all —
  reviewers should treat a missing explicit rule on a new controller as a blocker.

---

## ADR-026: A successful attempt never stays counted against a rate limit

**Status:** Accepted

**Changed:** 2026-12-10

**Verified:** 2026-12-12

**Applied:** 4

**Context:** Rate limiting (`RateLimiter` in `platform-commons`, over a counter in the database, or over an in-memory counter only when the counter module is absent) guards the sign-in
password check (`LoginAttemptLimiter` in `marketplace-orchestrator`) and `UserService.register()` (`org.ost.user.services`).
The first version incremented the attempt counter on *every* call
regardless of outcome. This broke the Playwright e2e suite:
all signups run from the same client IP (the test-runner container), and the 6th successful
signup within the 15-minute window was rejected as "too many attempts" — the generic
`catch (Exception ex)` in `SignUpDialog` then misreported it as "email already registered",
masking the real cause.

**Decision:** A successful attempt never stays counted:
- the sign-in password check (`LoginAttemptLimiter` in `marketplace-orchestrator`, used by the sign-in page and the REST key
  issuance) — the attempt is counted in one atomic step before the password is checked and a success clears the count, so
  attempts sent at once cannot pass the limit; a key over the limit is refused before the check. An attempt that ends in a
  server error stays counted, and more than five sign-ins of one key arriving at once are refused even with the right password.
- `UserService.register()` — counts only a taken e-mail (a soft-deleted account's too). The check of the limit, the lookup of
  the e-mail and the count run under the registration lock, so attempts sent at once cannot pass the limit. The sign-up dialog
  rejects the e-mail of an active account before `register()` is called, so from there this path is rare; the e-mail of a
  soft-deleted account passes the dialog, and the REST registration reaches the path directly. Successful registrations never
  count toward the limit.

The sign-in page shows a blocked key as its own text (`/login?error=too_many`, message `login.error.too.many.attempts`), and
`SignUpDialog` catches `TooManyAttemptsException` (`platform-commons`, thrown when the limit is exceeded) separately from the
generic exception handler, showing a dedicated "too many attempts, try again later" notification
(`SIGNUP_ERROR_TOO_MANY_ATTEMPTS`) instead of a misleading generic error.

**Consequences:**
- e2e coverage: `02-marketplace-authentication-flow.spec.js` — `rateLimitUser exceeds login
  attempts` test signs up a dedicated throwaway user and drives 5 wrong-password attempts + a
  6th blocked attempt, to avoid locking out shared `TEST_USERS` accounts used by later specs.
- e2e coverage of the registration limit: `02-marketplace-authentication-flow.spec.js` sends parallel REST registrations of a
  taken e-mail from an address of its own.

**History:**
- 2026-12-06: was the limiter inside `AuthService.login()`, counting `BadCredentialsException`, with a dialog notification; now `LoginAttemptLimiter` behind `SubjectAuthenticationProvider`, counting every authentication failure except a lock, shown on the sign-in page; reason: the site signs in through the sign-in server's own page and one counter is shared by every entrance that checks a password (stated in `LoginAttemptLimiter`'s own Javadoc).
- 2026-12-10: was the count taken after a failed check, with the REST Basic login counting apart; now one limit counted before the check and cleared by a success; reason: two counters gave one address twice the attempts, and parallel requests all passed before any failure was counted.
- 2026-12-10: was titled for counting only real failures and silent about simultaneous sign-ins; now the title states what holds for both limits and the refusal of more than five at once is recorded; reason: the sign-in attempt is counted before its outcome is known.
- 2026-12-10: was a registration failure counted after `save` threw and its transaction rolled back; now a taken e-mail is found and counted under the registration lock; reason: parallel attempts all passed the check before any failure was recorded.

---

## ADR-027: forward-headers-strategy so registration rate limiting sees the real client IP

**Status:** Accepted

**Applied:** 1

**Changed:** 2026-11-29

**Verified:** 2026-11-29

**Context:** An external audit pass (round 7) found that `UserService.register()`'s rate
limiter (ADR-026) keys solely on `clientIp` (`request.getRemoteAddr()` from
`SignUpDialog`), with no email component (unlike the login limiter, which keys on
`remoteAddr + "|" + email` and stays scoped to one target account even if `remoteAddr`
collapses). Behind a reverse proxy, a load balancer or an Ingress — as on essentially all PaaS providers
and clusters — the connection ends at the proxy, which forwards to the app instance over an
internal network. `server.forward-headers-strategy` was not configured
anywhere, so `request.getRemoteAddr()` returned the proxy's internal address for every
user, not the real client IP. This collapsed the registration limiter into one shared bucket
for the entire platform: 5 failed registrations from anyone (even organic
`DuplicateKeyException` races) would lock out registration for everyone for 15 minutes.

**Decision:** `application-prod.yml` sets `server.forward-headers-strategy: native`: Tomcat takes the
client address and the scheme from the `X-Forwarded-*` headers only when the request comes from an
internal address, so the registration limiter sees the real client and an HTTPS request gets a `Secure`
session cookie. A proxy with a public address needs `server.tomcat.remoteip.internal-proxies`, and the
`Forwarded` header is not read. That the proxy in front sends these headers is an assumption that cannot
be verified from this development environment.

A coarser global (IP-independent) backstop limiter was considered and rejected: registration
failures don't have a natural key to count against the way login does (a login failure is
always a guess against one specific existing account; a registration failure is a random
collision with whatever email happened to already be taken, essentially never the same email
retried), so a second counter added complexity without a clean justification for this
codebase's actual threat model. Fixing the IP resolution itself is the real fix.

**Consequences:**
- The login limiter (`AuthService`) was not touched — its compound key already scopes lockout
  to one target account even under a fully collapsed `remoteAddr`.

**History:**
- 2026-11-29: was `server.forward-headers-strategy: framework` (Spring's `ForwardedHeaderFilter`); now `native`; reason: with `framework` the session cookie of an HTTPS request had no `Secure` attribute, and the headers were taken from any client.

---

## ADR-028: SettingsPaginationService — per-user ownership on bindings, detach-based cleanup

**Status:** Accepted

**Context:** `SettingsPaginationService` is a singleton `@Component` holding a
`CopyOnWriteArrayList<BindingEntry>` shared across every user's UI session. Two problems found
via external audit + internal verification:
1. **Cross-session bleed (bug):** `onSettingsChanged(userId, settings)` only checked whether
   the *current thread's* user matched `userId`, then pushed the new page size to **every**
   registered `PaginationBar` across **all** sessions — so when user X changed their page size,
   users Y and Z had their live grids silently resized to X's value until they next reloaded
   the view. Invisible in single-user e2e (only one logged-in user drives each test).
2. **UI-reference leak risk:** the singleton held strong references to `PaginationBar` (→ the
   whole UI subtree) with cleanup relying entirely on views calling `unregister()` from
   `@PreDestroy`; any path that skips that callback pins a dead UI tree in the service forever.

**Decision:** `BindingEntry` now carries the owning `userId` (captured from
`AuthContextService` at `register()` time). `onSettingsChanged` filters `entries` by
`entry.userId().equals(userId)` instead of gating on the current thread's user — this fixes the
bleed regardless of which thread fires the hook, and drops the now-redundant
`authContextService.getCurrentUser()` pre-filter entirely. `register()` also adds
`bar.addDetachListener(_ -> unregister(bar))`, so cleanup no longer depends solely on
`@PreDestroy` being called correctly on every path; `unregister()` remains for the explicit
call.

**Consequences:**
- `SettingsPaginationBinding` and the three call sites (`AdvertisementsView`, `TimelineView`,
  `UserView`) are unchanged — same `register`/`unregister` signatures.
- e2e coverage: extended `06-seed-filter-sort-pagination.spec.js` — `adminEn changes page
  sizes...` test now opens a second browser context logged in as `userEn` right after `adminEn`
  changes their own page size, and asserts `userEn`'s Advertisements grid still shows the
  default page size (unaffected).

---

## ADR-029: Optimistic locking via a stored version column — no auto-reload on conflict

**Status:** Accepted

**Changed:** 2026-07-14

**Verified:** 2026-11-15

**Context:** No entity carried a version field; two concurrent edits of the same advertisement,
user, or taxon resulted in silent last-write-wins — the second save overwrote the first with no
error, audit anomaly, or warning to either editor. With the planned community
migration (24k members, moderators/owners editing shared listings) this stops being a rare
accident. Several alternatives were discussed and rejected before settling on this design:
- Computing a "version" on the fly from `audit_log` (the way the audit timeline already does via
  a `ROW_NUMBER()`/`COUNT(*)` window function, see audit-spring-boot-starter ADR-020) — rejected:
  audit is optional (`ComponentFactory<AuditPort>.ifAvailable()`), so core save correctness can't
  depend on it, and not every bespoke UPDATE writes an audit row.
- Comparing `updated_at` instead of adding a column — rejected: equality on a high-precision
  timestamp across a DB → Java `Instant` → JSON/DTO round trip is fragile (rounding, truncation);
  an integer counter never has that class of bug, which is why every mainstream ORM (Rails
  `lock_version`, Hibernate/JPA `@Version`, EF Core `rowversion`) uses one.
- A full-row compare (`WHERE title = :old AND description = :old ...`) — avoids a new column and
  isn't precision-fragile, but flags a conflict on *any* field touched by someone else, even one
  the current editor never looked at. Rejected in favor of the simpler, standard column.

**Decision:** `version BIGINT NOT NULL DEFAULT 0` added directly to the existing
`01-advertisement-schema.xml`, `01-user-schema.xml`, and `001-taxon.xml` changesets (DB not yet
in production — no new migration file, per the same rationale as the `taxon.deleted_by` column;
requires `deploy-and-run.sh --reset` locally). `@Version private Long version;` added to `Advertisement`,
`User`, `Taxon`.

For `Advertisement` and `Taxon`, saves go through `CrudRepository.save()`, so Spring Data JDBC's
`@Version` handling applies natively — it appends `WHERE version = ?` and throws
`OptimisticLockingFailureException` on a mismatch. Two places rebuild the entity via `Builder`
before saving and were missed on the first pass because they don't automatically carry the field
forward: `AdvertisementService.buildEntity()` and `TaxonService.update()` — both now explicitly
forward the version from the incoming DTO / port parameter (the value the caller last read),
**not** a version re-fetched inside the same save method (which would just match itself and
detect nothing).

`User`'s edit path (`UserService.save()` → `UserRepository.updateProfile()`) also goes through a
native `CrudRepository.save()`, via a second, narrower entity, `UserEditableFields` (`id`, `name`,
`role`, `updatedAt`, `version` — deliberately excludes `email`/`passwordHash`), mapped to the same
`user_information` table through its own `UserEditableFieldsCrudRepository`; `updateProfile()`
translates an `OptimisticLockingFailureException` into `StaleWriteException`. This was chosen over
mirroring `AdvertisementService.buildEntity()`/`TaxonService.update()` (rebuild the full entity via
`Builder`, forwarding every unedited field from `before`) precisely because that pattern's known
failure mode — forgetting to forward a field — is far more dangerous for `User` than for
`Advertisement`/`Taxon`: dropping `passwordHash` or `email` silently breaks login or notifications,
not just a lock-check regression. Since `passwordHash`/`email` are not mapped properties on
`UserEditableFields`, the generated `UPDATE` cannot reference them regardless of builder mistakes —
the risk is closed at the type level, not by discipline. See
`.claude/rules/user-spring-boot-starter.md`.

`softDelete` on `Advertisement` and `Taxon` also got the same manual guard (an admin/owner
deleting a listing while someone else is mid-edit should not silently win); `updateMedia`,
`updateLocale`, and `TaxonRepository.restore()` were left unguarded — none of them represent a
user-authored edit that competes with a live form.

The version travels end-to-end: `AdvertisementInfoDto`/`UserDto`/`TaxonDto` (read side, RowMapper
+ SELECT column added where hand-rolled) → `AdvertisementEditDto`/`UserEditDto` (MapStruct maps
the field by name automatically) → `AdvertisementSaveDto`/`UserProfileDto` (write side) →
`TaxonPort.update()`/`softDelete()` and `AdvertisementPort.delete()` gained a trailing `version`
parameter since they had no DTO to carry it (see platform-commons ADR-019).

`AbstractEntityOverlay.handleSave()` gained a `catch (OptimisticLockingFailureException)` before
the generic `catch (Exception)`, showing a dedicated conflict notification
(`*_NOTIFICATION_CONFLICT` i18n keys, one per domain) instead of the generic save-error message.
`SaveConfig` record gained a fourth `conflict` component; `AccountOverlay` (which has no version
field) passes `null` for it, same as its existing `null` validation/save-error keys.

**Deliberately not done:** no automatic form reload on conflict. Silently replacing the editor's
in-progress form with fresh server data would destroy their unsaved changes without them
noticing — a different flavor of the same "silent data loss" bug this feature exists to fix. The
user sees the conflict notification and must manually cancel/reopen to get a fresh version and
retry — safer than a clever auto-merge for a first version of this feature.

**Consequences:**
- e2e coverage: new test in `05-marketplace-advertisement-flow.spec.js` — two browser contexts
  (`userEn`, `moderatorEn`) open the same advertisement for edit before either saves; the first
  save succeeds, the second (stale) save shows the conflict notification instead of overwriting.

**History:**
- 2026-07-14: was `User`'s `UserRepository.updateProfile()` a hand-written `UPDATE ... WHERE id = :id AND version = :version` throwing `OptimisticLockingFailureException` manually when zero rows match; now `updateProfile()` saves a narrower `UserEditableFields` entity through `CrudRepository.save()` and Spring Data JDBC's native `@Version` handling does the check; reason: a full-entity rebuild risks silently dropping `passwordHash`/`email`, which the narrower entity cannot reference

---

## ADR-032: Request correlation id via SLF4J MDC, plus closing silent-service logging gaps

**Status:** Accepted

**Context:** Log lines from a single HTTP request/UI action carried no shared identifier —
reconstructing "everything that happened for one save click" across threads meant matching on
timestamps and guessing. `Advertisement.version`/`User.version`/`Taxon.version`
were considered and rejected as a substitute: a version is unique only within
one row, many requests touch zero or several entities, and a failed/conflicting request has no
version to log against at all.

Separately, a review of `log.` coverage across all services found several completely silent
classes — mutating operations with no log line at all, which would leave the new correlation id
with nothing to correlate: `TaxonService` (create/update/softDelete/restore), `AuthService`
(login/logout — a security-relevant gap), `AttachmentService` (upload/delete/addVideo/
softDeleteAll), `TaxonAssignmentService` (assign/unassign/replaceAssignments),
`AttachmentSnapshotService` (captureAndGetId), `UserSettingsService` (save),
`AdvertisementSaveService` (the marketplace-app-level save transaction, distinct from
`AdvertisementService.save()` which already logged), and both cleanup services
(`AuditCleanupService`/`AdvertisementService.cleanup()`, which discarded the deleted-row count).
The former login dialog also lacked the generic catch-all exception log that `SignUpDialog` already had.

**Decision:**
1. `RequestCorrelationFilter` (`marketplace-app/config`, extends `OncePerRequestFilter`) puts a
   fresh `UUID.randomUUID()` in MDC under key `requestId` at the start of every HTTP request,
   removed in a `finally` block. Auto-registered by Spring Boot (any `Filter` bean); no
   `SecurityConfig` changes needed.
2. `application.yml`'s console logging pattern gained `%.8X{requestId}` (first 8 hex chars —
   enough to eyeball-correlate without cluttering the console with a full UUID).
3. Alternative considered: `micrometer-tracing` (auto-configured MDC insertion, full
   distributed-tracing spans) — rejected as heavier than needed for a single-instance monolith
   with no downstream services to trace across; revisit if the app ever splits into multiple
   services.
4. Added `log.info`/`log.warn` to every silent mutating method listed above, following the
   existing convention (`"<Entity> <action>: id={}"`). `deleteOlderThan()` in both
   `AuditLogRepository` and `AdvertisementRepository` changed from `void` to `int` (returns the
   JDBC update count) so cleanup services can log how many rows were actually deleted, not just
   that cleanup ran.

**Vaadin-specific caveat:** a single Vaadin UI session spans many HTTP requests (one per server
round-trip), so `requestId` correlates *one round-trip* (e.g. one save-click), not "the whole
time the user had the form open" — that's expected and matches the actual unit anyone wants to
correlate.

**Consequences:**
- Purely additive: no schema changes, no port/hook signature changes except the two
  `deleteOlderThan()` return-type widenings (both had exactly one caller each, both updated).
- Verified end-to-end: `docker logs` shows a distinct `requestId` per login request during the
  e2e run (e.g. `[d96a341c]`, `[121b21da]`, one per HTTP round-trip).
- Full e2e suite 48/48 green.

---

---

## ADR-033: Optional UI beans are obtained through `ComponentFactory<T>`, never `@ConditionalOnBean` on the component class

**Status:** Accepted

**Changed:** 2026-11-15

**Verified:** 2026-12-28

**Applied:** 1

**Context:** `AttachmentGalleryService`, `AttachmentGallery`, and `AuditActivityPanel` inject
`AttachmentPort`/`AuditPort` directly as hard constructor parameters. In a genuinely optional
future starter (payment-, telegram-, ai-spring-boot-starter per the roadmap), this would crash
Spring bean construction the moment the starter is removed from the classpath. Adding
`@ConditionalOnBean(AttachmentPort.class)` / `@ConditionalOnBean(AuditPort.class)`
directly on these three `@SpringComponent` classes so the bean definition itself would not exist
when the port is unavailable ("Option A/C") was proposed.

This was implemented, deployed, and **empirically broke the app** even with every starter present
and every port genuinely available: the full Playwright e2e suite went from 48/48 to 5 failed / 35
skipped. Root cause, confirmed via container logs and source inspection: `@ConditionalOnBean` on a
`@ComponentScan`-discovered class evaluates during regular bean-definition registration, which
happens *before* `@AutoConfiguration` classes register their beans (`AuditPort`'s real
implementation, `DefaultAuditPort`, is registered by `AuditAutoConfiguration`, an autoconfiguration
class). At the point Spring evaluates the condition for `AuditActivityPanel`, `AuditPort`'s bean
definition does not exist yet — the condition fails, `AuditActivityPanel` is silently never
registered, and `SettingsFormModeHandler.activate()`'s `auditActivityPanelFactory.findIfAvailable()`
guard (line 119) silently omits the Activity tab with no exception. The very first e2e test
(admin sign-up, settings check) failed on that missing tab; because that spec file runs in serial
mode, every later test in the file was skipped, and several e2e users were never created — causing
a cascade of unrelated-looking "Invalid email or password" failures in later spec files that
merely tried to log in as those never-created users. One bug looked like five.

**Decision:** `@ConditionalOnBean` must never be used on a `@ComponentScan`-discovered UI component
class (marketplace-app) that depends on a bean registered by a starter's `@AutoConfiguration`
class — the ordering is not guaranteed and the failure mode is silent (no exception, just an
absent tab/feature). Reverted all three `@ConditionalOnBean` additions. Instead, applied the
already-established pattern from `.claude/rules/marketplace-app.md` ("Use `ComponentFactory<T>` for
an optional bean"):
- `AuditActivityPanel` holds no `AuditPort` field; it injects `ComponentFactory<AuditActivityListRenderer>
  listRendererFactory`.
- `AttachmentGalleryService` / `AttachmentGallery` reference no `AttachmentPort` at all.
  `ObjectProvider<T>` (which `ComponentFactory<T>` wraps) is always injectable regardless of
  whether a `T` bean exists — Spring never fails constructor injection on it, deferring the
  "is it actually there" check to whenever `.get()`/`.ifAvailable()`/`.findIfAvailable()` is
  actually called.
- The *availability gate* moved up one level, from checking the wrapping UI component's factory to
  checking the **port's own** `ComponentFactory` — because once the component classes above no
  longer carry `@ConditionalOnBean`, their own `UiComponentFactory<X>.findIfAvailable()` would
  always resolve non-empty regardless of whether the port truly exists, silently defeating
  graceful degradation. No `ComponentFactory<AttachmentPort>` or `ComponentFactory<AuditPort>` gate remains in
  `marketplace-app/src/main/java`: the form and view handlers no longer reference those ports directly.

**Consequences:**
- No `@ConditionalOnBean` remains on any marketplace-app UI component class targeting a
  starter-provided port — establishes the pattern for future genuinely-optional starters.
- Two pre-existing instances of the *same* wrong-level gate (`auditActivityPanelFactory
  .findIfAvailable()` instead of `auditPortFactory.findIfAvailable()`) were found and fixed in
  the Taxon and User form mode handlers (classes since renamed or replaced) during this pass — they had not
  yet caused a visible failure only because `AuditActivityPanel` had never carried a conditional
  annotation before, so `findIfAvailable()` on it always happened to resolve
  correctly by accident, not by design.
- Full e2e suite verified 48/48 green after the corrected fix (was 8/48 with the
  `@ConditionalOnBean` approach).

**History:**
- 2026-11-15: was `AuditActivityPanel`, `AttachmentGallery` and `AttachmentGalleryService` holding `ComponentFactory<AuditPort>`/`ComponentFactory<AttachmentPort>` fields, with the form and view handlers gating the Activity tab and the gallery on them; now none of these classes references those ports and no such gate remains

---

## ADR-034: No raw cross-starter SQL joins — bulk-lookup port + service-level enrichment; actor-reference columns follow Taxon's naming convention

**Status:** Accepted

**Verified:** 2026-11-15

**Applied:** 2

**Also affects:** advertisement-spring-boot-starter

**Context:** `AdvertisementRepository.findAdvertisementById()`/`findByFilter()` did
`FROM advertisement a LEFT JOIN user_information u ON a.created_by_user_id = u.id`, hardcoding
`user-spring-boot-starter`'s table and column names (`user_information`, `u.name`, `u.email`)
inside `advertisement-spring-boot-starter`. This is a stronger violation of "starters must not
depend on each other" (`.claude/rules.md`) than a Java import: there is no class-level
dependency for ArchUnit to detect, only a raw SQL string — a rename in
`user-spring-boot-starter` would break `advertisement-spring-boot-starter` at runtime with zero
compile-time warning. Separately, `advertisement`'s actor-reference columns
(`created_by_user_id`/`last_modified_by_user_id`/`deleted_by_user_id`) embedded the word "user"
for no functional reason, unlike `taxon`'s already-established `created_by`/`updated_by`/
`deleted_by` convention (same kind of value — an opaque `User.id` populated via
`AuditorAware<Long>`).

**Decision:** Mirrors the already-completed `TaxonPort.findByIds()` pattern, applied to `UserPort`:
- `UserPort.findByIds(Set<Long>) -> Map<Long, UserDto>` added to `platform-commons`;
  `UserPortImpl.findByIds()` is pure delegation to `UserService.findByIds()`, which calls a new
  `UserRepository.findByIds(Long[])` (`SELECT ... WHERE id = ANY(:ids)`, same shape as the
  existing `findActorNames()`/`findExistingIds()` bulk lookups).
- `AdvertisementRepository` no longer joins `user_information` at all — `findAdvertisementById()`
  and `findByFilter()` select only `advertisement.created_by` (the FK id, still present as a
  plain column). The three dead `ORDER BY` alias entries for `u.id`/`u.name`/`u.email` were
  removed together with the join — verified dead: `AdvertisementSortMeta` only exposes
  `TITLE`/`CREATED_AT`/`UPDATED_AT`, so no UI path ever built a `Sort` reaching those aliases.
- `AdvertisementService.enrichWithActorInfo(ads)` (new at the time, mirroring
  `enrichWithCategories()`) merges `createdByUserName`/`createdByUserEmail` into
  `AdvertisementInfoDto` after the repository call, in `getFiltered()` and `findById()`.
  `UserPortImpl`/`AdvertisementPortImpl` stay pure delegation — the merge logic lives only in the
  service, per `.claude/rules/platform-commons.md`'s `*PortImpl` rule. **Later relocated:** this
  enrichment step now lives in `marketplace-orchestrator`'s
  `AdvertisementDisplayEnrichmentService.enrichWithActorInfo()` — see
  `.claude/rules/marketplace-orchestrator.md`; `advertisement-spring-boot-starter`'s own
  `AdvertisementService` no longer performs display enrichment at all.
- Renamed `advertisement`'s actor-reference columns to match `taxon`: `created_by_user_id` →
  `created_by`, `last_modified_by_user_id` → `updated_by`, `deleted_by_user_id` → `deleted_by`
  (direct edit of `01-advertisement-schema.xml` — DB not yet in production, same practice as
  every prior schema edit — requires `deploy-and-run.sh --reset` for the Liquibase checksum). Matching
  Java field renames: `Advertisement.createdByUserId`→`createdBy` (`@CreatedBy`),
  `.lastModifiedByUserId`→`updatedBy` (`@LastModifiedBy`); `AdvertisementInfoDto.createdByUserId`
  (platform-commons) and `AdvertisementEditDto.createdByUserId`/`.lastModifiedByUserId`
  (marketplace-app) renamed to match — `createdByUserName`/`createdByUserEmail` keep their names
  since they describe enrichment output, not a `_user_id`-suffixed column.

**Sort-by-author, if ever requested:** do not reintroduce a JOIN (recreates this exact violation)
and do not sort in memory after `enrichWithActorInfo()` (pagination `LIMIT`/`OFFSET` runs in SQL
*before* enrichment, so an in-memory sort would only order the current page, silently wrong for
any page beyond the first). The correct fix is the same pattern already used for
`media_url`/`media_content_type`: denormalize `created_by_user_name` onto `advertisement`, synced
via a typed hook fired on user name changes — not a query-time join.

**Explicitly not touched:** the FK constraints in `01-advertisement-schema.xml`
(`referencedTableName="user_information"`) referenced the other starter's table by name when this ADR was written (they have since been removed) —
this is a deeper, separate schema-level coupling (referential integrity inherently requires
knowing the referenced table) that this ADR does not attempt to resolve.

**Consequences:**
- Full e2e suite must stay green — the advertisement card's author-email display
  (`AdvertisementCardView`, `ad.getCreatedByUserEmail()`) and the owner-only edit/delete
  button visibility (`getOwnerUserId()`, used in `AdvertisementCardView`,
  `AdvertisementFormOverlayModeHandler`, `AdvertisementViewOverlayModeHandler`) are the concrete
  regression detectors.

---

## ADR-035: `advertisement` stores no denormalized attachment columns — media summary enriched at read time via a bulk `AttachmentPort` lookup

**Status:** Accepted

**Changed:** 2026-07-22

**Verified:** 2026-11-15

**Context:** `advertisement` had three columns — `media_url`, `media_content_type`, `media_count`
— caching a summary of the entity's attachments, written by
`AdvertisementRepository.updateMedia()`, triggered by `MediaChangeHookImpl.onMediaChanged()`
whenever `AttachmentService` fired `AttachmentMediaChangeHook`. An earlier pass on this review
dismissed these columns as "fine as-is" because the sync mechanism (a hook) was clean — that
answered "is the sync mechanism clean?" (yes) instead of "does the coupling exist?" (also yes,
independently of the mechanism): three columns named with attachment-domain vocabulary, living on
`advertisement`'s own row, in a different starter's schema. `backlog/entity-extensions/SPEC.md`
(deleted 2026-07-13) had already named this exact coupling as a motivating problem; its proposed
fix (genericize into a `media JSONB` column) was rejected — re-encoding the same data on the same
row removes type safety without removing the coupling itself.

**Decision:** Same shape as ADR-034 (User) and the completed Taxon equivalent: a bulk
lookup replaces the denormalized cache.
- `AttachmentPort.getMediaSummaries(EntityType, Set<Long>) -> Map<Long, AttachmentMediaSummaryDto>`
  added to `platform-commons`, alongside the existing single-entity `getMediaSummary(EntityRef)`.
  `DefaultAttachmentPort` stays pure delegation to a new `AttachmentService.getMediaSummaries()`,
  which calls a new `AttachmentRepository.loadMediaStats(EntityType, Set<Long>)` — one SQL query
  using `ROW_NUMBER() OVER (PARTITION BY entity_id ORDER BY created_at ASC)` to pick each entity's
  earliest attachment as its "main" one, plus `COUNT(*) OVER (PARTITION BY entity_id)`, matching
  the existing single-entity method's semantics exactly (`loadMediaStats(EntityType, Long)`,
  unchanged, still used by the single-entity path). **Later removed:** the port-level single-entity
  `getMediaSummary(EntityRef)` was dropped once every real caller was confirmed to use the bulk
  variant — `AttachmentRepository.loadMediaStats(EntityType, Long)` itself stays, since it has its
  own direct repository-level test coverage. See `.claude/rules/attachment-spring-boot-starter.md`.
- `AdvertisementService.enrichWithMediaSummary(ads)` (new at the time, same shape as
  `enrichWithCategories()`/`enrichWithActorInfo()`) merges `mediaUrl`/`mediaContentType`/
  `mediaCount` into `AdvertisementInfoDto` at read time in `getFiltered()`/`findById()`, using the
  already-existing `ComponentFactory<AttachmentPort> attachmentPortFactory` field. Entities with
  zero attachments fall back to `AttachmentMediaSummaryDto.empty()`. **Later relocated:** this
  enrichment step now lives in `marketplace-orchestrator`'s
  `AdvertisementDisplayEnrichmentService` — see `.claude/rules/marketplace-orchestrator.md`;
  `advertisement-spring-boot-starter`'s own `AdvertisementService` no longer performs display
  enrichment at all.
- The three columns were removed from `advertisement` (`01-advertisement-schema.xml`, direct
  edit — DB not yet in production, `deploy-and-run.sh --reset` required), along with
  `AdvertisementRepository.updateMedia()` and the three dead `ORDER BY` sort-alias entries for
  them (confirmed unreachable — `AdvertisementSortMeta` never exposed a media-related sort).
- **The write-triggered sync path was deleted entirely, not just emptied**: `MediaChangeHookImpl`
  (the only implementation of `AttachmentMediaChangeHook`), `AdvertisementService
  .onMediaChanged(Long)`, and `AdvertisementPort.onMediaChanged(Long)` (confirmed unused by any
  marketplace-app call site) are all gone — there is nothing left to update once no column caches
  the data. `AttachmentMediaChangeHook` itself (the interface, the `ObjectProvider` field and all 7
  `notifyMediaChanged()` call sites in `AttachmentService`) is removed too: a permanently
  unimplemented hook with no named future consumer breaks `platform-commons`'s rule against
  abstractions without at least two cross-module consumers and costs comprehension on every read
  of `AttachmentService`. Git history preserves its shape if a real consumer ever appears.

**Tradeoff accepted explicitly:** one more bulk `AttachmentPort` query per advertisement list
render — the same cost class already accepted twice (Taxon categories, User author info) for the
same real decoupling benefit.

**Consequences:**
- Full e2e suite must stay green — `AdvertisementCardView.java`'s media thumbnail/badge rendering
  (reads `ad.getMediaUrl()`/`getMediaContentType()`/`getMediaCount()`) is the concrete regression
  detector; behavior is unchanged since `AdvertisementInfoDto` still carries these fields, just
  populated by enrichment instead of a stored column.

**History:**
- 2026-07-22: was `AttachmentMediaChangeHook` kept in `platform-commons` and fired by `AttachmentService` with zero listeners; now the hook and its call sites are removed; reason: it broke `platform-commons`'s rule against abstractions without at least two cross-module consumers and had no concrete future consumer

---

## ADR-036: `AdvertisementRepository.buildIdClause()` binds a plain array, not a `Set`, for the category-filter id list

**Status:** Superseded by ADR-006 (taxon-spring-boot-starter)

**Verified:** 2026-11-15

**Context:** `AdvertisementService.resolveCategoryFilter()` called
`TaxonPort.findEntityIdsWithAnyTaxon()` to get the set of advertisement ids matching the selected
categories — the bulk-lookup pattern ADR-034 already established. One level down,
`AdvertisementRepository.buildIdClause()` bound that `Set<Long>` directly to
`WHERE a.id IN (:allowedIds)`. Spring's `NamedParameterJdbcTemplate` expands a `Collection`-typed
bind value into one `?` placeholder per element for an `IN` clause — unbounded for a popular
category's advertisement count, and the SQL text itself changes shape (different placeholder
count) for every differently-sized result, defeating Postgres's query-plan cache on top of the
parameter-count risk.

**Decision:** Bind a plain `Long[]` array instead of the `Set<Long>`, and compare with
`= ANY(:allowedIds)` instead of `IN (:allowedIds)`:
```java
params.addValue("allowedIds", ids.toArray(new Long[0]));
return " AND a.id = ANY(:allowedIds)";
```
Spring only expands `Collection`-typed values into multiple placeholders — a native array is
passed through as a single bind parameter, and the PostgreSQL JDBC driver binds it natively as one
`bigint[]` value. Not a new pattern: `AdvertisementRepository.findExistingIds(Long[] ids)` already
does exactly this (`WHERE id = ANY(:ids)`) a few lines below `buildIdClause()` — the fix applies
the class's own existing, already-proven convention consistently.

Rejected alternatives: leaving the `IN` clause as-is (no evidence this app's real category sizes
approach the risk zone today, but not worth carrying the parameter-count risk forward);
defensively capping `allowedIds` size (silently wrong results, doesn't fix the scaling problem);
joining to `taxon_assignment` directly (reverses ADR-034's no-raw-cross-starter-SQL-joins
decision for no compelling reason); `unnest()` (an equally valid single-array-bind alternative,
not chosen only because `= ANY()` was already an established, tested pattern in this class).
`= ANY()` is Postgres-specific syntax, consistent with this codebase's existing commitment to
Postgres-specific features elsewhere (`JSONB` columns, `ROW_NUMBER() OVER (PARTITION BY ...)`,
tuple comparisons) — portability to another RDBMS has never been a goal. Binding a native array
also removes the parameter-count limit entirely; the remaining limit (PostgreSQL's per-value
TOAST cap, ~1 GB) allows tens of millions of `bigint` elements before it would matter.

**Consequences:**
- `AdvertisementRepository.findByFilter()`/`countByFilter()` — the only two callers of
  `buildIdClause()` — are otherwise unchanged.
- New regression coverage: `AdvertisementRepositoryTest
  .findByFilter_allowedIdsRestrictsToMatchingRows` /
  `.countByFilter_allowedIdsRestrictsCount` — the existing test class had zero coverage of the
  non-null `allowedIds` path before this (every prior test passed `null`).

---

## ADR-039: Maven Enforcer — dependency hygiene enforced at build time, starter-to-starter ban activated per-starter not at the root

**Status:** Accepted

**Verified:** 2026-11-15

**Context:** Several dependency-hygiene rules were convention-only, checked by human review: no
direct starter→starter Maven dependencies (the module import rule from `.claude/rules.md`), no
guard against conflicting transitive dependency versions across the reactor, no enforced minimum
Java/Maven version at build time.

**Decision:**
- Root `pom.xml`: `maven-enforcer-plugin` added to an active `<build><plugins>` block (inherited by
  every module) with `dependencyConvergence`, `requireJavaVersion` (`[25,)`), and
  `requireMavenVersion` (`[3.9,)`).
- The starter→starter ban (`bannedDependencies`) is **not** in the root's active plugins — a
  project-wide ban would also apply to `marketplace-app`/`integration-tests`, which legitimately
  depend on starters. Instead, each of the 5 starter poms
  (`audit-`/`attachment-`/`user-`/`advertisement-`/`taxon-spring-boot-starter`) activates the same
  rule individually in its own `<build><plugins>`, banning the other 4 starter artifacts.

**Found and fixed while turning this on (not just theoretical):**
1. `advertisement-spring-boot-starter/pom.xml` declared `audit-spring-boot-starter` and
   `attachment-spring-boot-starter` as `<optional>true</optional>` Maven dependencies with **zero**
   Java source anywhere in the module importing from either (`org.ost.audit.*`/`org.ost.attachment.*`
   — confirmed via full-module grep before removing). Vestigial cruft, removed; all real
   cross-starter wiring already went through `platform-commons`' SPI types via `ComponentFactory<T>`,
   which needed no Maven dependency at all.
2. `dependencyConvergence` immediately caught a real, previously invisible conflict:
   `liquibase-core:5.0.2` depends on `commons-text:1.15.0` directly, and also on
   `opencsv:5.12.0` → `commons-text:1.13.1` transitively — two versions of the same artifact
   resolving inconsistently depending on classpath order. Pinned to `1.15.0` (matching
   liquibase-core's own direct requirement) in the root `dependencyManagement`.

**Follow-up (2026-07-16):** the same rule caught a second, equivalent
`commons-io` conflict once something actually ran `mvn -pl integration-tests test` for the first
time (`testcontainers`'s transitive `2.20.0` vs. `liquibase-core`'s transitive `2.21.0`) —
`liquibase-core` bumped to `5.0.3` (from `5.0.2` above) and `commons-io` pinned to `2.22.0` to
match. Full rationale in `scripts/ci/DECISIONS.md` ADR-001.

**Consequences:**
- A future starter→starter Maven dependency (optional or not) now fails the build immediately,
  not just a code-review catch.
- Verified via full `scripts/deploy-and-run.sh --no-cache` (all 5 starters + marketplace-app rebuild from empty
  cache, exercising every enforcer rule) + `bash scripts/playwright.sh e2e --full --ux`, 48/48.

---

## ADR-041: ArchUnit codifies cross-module architecture rules — lives in `marketplace-app/src/test`, not a new module

**Status:** Accepted

**Verified:** 2026-11-15

**Context:** Every cross-module and intra-module architecture rule in this project (module import
restrictions, no-Vaadin-in-starters, Port/Hook placement, `@PreAuthorize` placement, `Optional`-
parameter ban, `config` vs `configuration` naming, `*PortImpl`/`*HookImpl` delegation-only) lived
as prose in `CLAUDE.md`/`rules.md`, checked by human review only. Two real violations
(an unguarded port injection, and a view deviating from its own
`refresh()` pattern) reached working code before being caught by manual audit rather than a build
failure.

**Decision:** Added ArchUnit (`com.tngtech.archunit:archunit-junit5:1.5.1`, test-scope) directly to
`marketplace-app`'s existing test tree — `marketplace-app/src/test/java/org/ost/marketplace/
architecture/ArchitectureRulesTest.java` — rather than a new dedicated module. `marketplace-app`
depended on every starter + `platform-commons` + `query-lib` at the time (confirmed directly), so
its test classpath already had every compiled class ArchUnit needs to check cross-module rules
(e.g. "no Vaadin in starters" needs starter classes; "UI must not call repositories directly"
needs marketplace-app's own `ui` package) — no new module, no new dependency wiring. Still true
today even though `marketplace-app` no longer declares starter/`query-lib` dependencies directly:
`marketplace-orchestrator` (a mandatory `marketplace-app` dependency) now pulls every starter onto
the classpath instead, and `marketplace-app`'s test classpath still sees those classes
transitively. This also means these checks run automatically as part of the existing
`scripts/build-and-test.sh --unit`/`scripts/ci.sh --unit` stage, with zero new script/CI plumbing.

Seven rules implemented first, mapping directly to the seven prose rules identified earlier (the test class now holds 26 `@ArchTest` members):
UI-must-not-call-repositories, no-Vaadin-in-starters, Ports/Hooks-live-only-in-platform-commons
(split into two separate rules, one per suffix, rather than one combined `.or()` rule — simpler
and less error-prone than chaining ArchUnit's fluent predicate combinators), no-class-level-
`@PreAuthorize`-on-services, no-`Optional`-method-parameters (a custom `ArchCondition` — ArchUnit
has no built-in predicate for this), no-`configuration`-packages, and `*PortImpl`/`*HookImpl`-
delegation-only (no `java.util.stream`/Jackson dependencies).

**The delegation-only rule needed no explicit exception list for `DefaultTaxonPort`/
`DefaultAuditPort`/`DefaultAttachmentPort`** (all three are documented, deliberate
coordination-layer exceptions — see e.g. `taxon-spring-boot-starter/CLAUDE.md`, and `DefaultTaxonPort`
does genuinely import `java.util.stream.Collectors`) — the rule only targets the `*PortImpl`/
`*HookImpl` simple-name suffix, and none of the three `Default*Port`-named classes match that
suffix. The existing `Default*Port` vs. `*PortImpl` naming convention
(`platform-commons/CLAUDE.md` "Hook and Port Implementation Rules") already draws exactly the
line this rule needs, for free.

**Consequences:**
- All 7 rules (8 `@ArchTest` fields — Port/Hook split into two) passed cleanly against the current
  codebase on first run — the rules describe discipline already actually followed, now enforced by
  a build failure instead of a code-review judgment call. Verified via the unit-test script of the time (`ArchitectureRulesTest`, 8/8 passed) and a full unit-test run (all suites still
  green; now `scripts/build-and-test.sh --unit`) to confirm the new test-scope dependency didn't disturb anything else.

---

## ADR-042: `UserPickerField` gains an offset-based lookup (`OffsetPageable`) instead of deriving a page number from Vaadin's raw offset

**Status:** Accepted

**Verified:** 2026-11-15

**Context:** `UserPickerField` is the only place in `marketplace-app` using Vaadin's native lazy
`CallbackDataProvider`/`DataProvider.fromFilteringCallbacks` — every other grid uses the app's own
`PaginationBar` with explicit page-state tracking. Its data provider derived a page number from
Vaadin's raw row offset via `query.getOffset() / query.getLimit()`, which is only correct when the
offset happens to be an exact multiple of the limit — not guaranteed by Vaadin's `Grid`/
`DataCommunicator` under fast/jump scrolling. A non-page-aligned fetch (e.g. `offset=137,
limit=50`) silently computed the wrong page, returning duplicated, skipped, or wrong rows. Went
untriggered by existing Playwright coverage because the seed spec used exactly 50 users, matching
Vaadin `Grid`'s default page size — the entire result set fit in one always-aligned fetch
(`offset=0`). Tracked alongside a related, smaller gap: the picker's inline
search button used a raw `Button` instead of `UiIconButton`, since `UiIconButton` had no variant
for Vaadin's `LUMO_TERTIARY_INLINE` (the suffix/prefix-slot button treatment).

**Decision:**
- Added `OffsetPageable` (`query-lib/src/main/java/org/ost/query/sort/OffsetPageable.java`) — a
  `record` implementing Spring Data's `Pageable` directly, carrying an arbitrary raw `offset`
  instead of deriving `offset = page * size` the way `PageRequest.of(page, size)` always does.
  Chosen over reworking `UserPort.getFiltered()`'s existing page-based contract (used by every
  `PaginationBar`-style caller) — introducing a second, offset-shaped `Pageable` implementation
  is additive and keeps the page-based contract untouched for its existing callers.
- Added `UserPort.getFilteredByOffset(filter, offset, limit, sort)`, delegating through
  `UserPortImpl` → `UserService.getFilteredByOffset()` → `UserRepository.findByFilter(filter, new
  OffsetPageable(offset, limit, sort))`. The repository itself needed **no changes** — its SQL
  already used `pageable.getOffset()` (via `PaginationSqlBuilder.pageLimit()` →
  `LIMIT :limit OFFSET :offset`), so it was already offset-correct; only the `Pageable` it
  received was wrong.
- `UserPickerField`'s data provider now calls `userPort.getFilteredByOffset(filter,
  query.getOffset(), query.getLimit(), sort)` directly — no more `offset/limit` division.
- `UiIconButton.Parameters` gained a `boolean inline` field (default `false`); `configure()` now
  applies `LUMO_TERTIARY_INLINE` instead of `LUMO_TERTIARY` when `inline` is set, moved out of
  `init()` (which previously hardcoded the non-inline variant unconditionally). The picker's
  search button now goes through `UiIconButton` with `inline(true)`.

**Verification:** the existing Playwright seed volume (50 users) could never have exercised the
bug (see Context) — bumped `06-seed-filter-sort-pagination.spec.js`'s `SEED_COUNT` from 50 to 60
specifically so the picker's underlying grid needs a second Vaadin-internal data-provider page,
and retargeted the timeline actor-filter test to pick a name-sorted user past the first page
(`'Seed User 60'` instead of `adminEn`, who previously sorted within the first page and never
exercised the bug either). `fillActorPicker` in `timeline.flow.js` gained a grid-scroll step
(`grid.scrollToIndex(...)`) to actually reach that row. Full `bash scripts/playwright.sh e2e --full
--ux` run: 48/48 passed, confirming both the fix and that the seed-count bump didn't regress any
existing pagination assertion (`verifyPagination()`'s hardcoded 3-page structure, `1-20`/`21-40`/
`41-{total}`, holds for 60 exactly as cleanly as for 50 — 60 divides evenly into three full pages
of 20 rather than 50's partial third page of 10).

**Consequences:**
- `OffsetPageable` is a new, general-purpose `query-lib` type available to any future caller that
  needs to pass a Vaadin-native (or otherwise raw) offset through to a `Pageable`-based repository
  method without page-number derivation.

---

## ADR-044: `UserSettingsRepository` optimistic-locking version lives inside the `settings` JSONB blob, not a new SQL column

**Status:** Superseded by ADR-070 — `locale`/`settings` moved off `user_information` into their own
`user_preferences` table; the repository is now `UserPreferencesRepository`, not
`UserSettingsRepository`. The version-inside-JSONB mechanism this ADR decided is otherwise still
current — see `.claude/rules/user-spring-boot-starter.md`.

**Verified:** 2026-11-15

**Context:** `UserSettingsRepository.save()` had no conflict detection at all — a bare
`UPDATE user_information SET settings = :settings::jsonb WHERE id = :userId`, unlike every other
mutable entity in this codebase (`Advertisement`, `Taxon`, `user_information` name/role via
`UserEditableFields` — all `@Version`-column optimistic locking per ADR-029). Two browser tabs of
the same user editing settings would silently clobber each other: the second tab's save overwrites
the *entire* JSONB blob with its own stale copy, discarding whatever the first tab's save had just
written, with no error and no conflict notification. Traced the full call chain
(`SettingsOverlay` → `AuthContextService.getCurrentUser()`) and confirmed there is exactly one
write path (the current user's own settings, via the header settings icon) — no admin-edits-
another-user's-settings path, no background writer — so the only realistic conflict is the same
user's own concurrent tabs.

**Decision:**
- `UserSettingsDto` (`platform-commons`) gained a `long version` field. `UserSettingsRepository`
  already serializes/deserializes the *entire* DTO directly into/from the `settings` JSONB column
  (`mapper.writeValueAsString`/`readValue`), so the version travels for free through the same
  round-trip — no new SQL column, no entity restructuring.
- `save()` increments `version` on the DTO being written and adds
  `AND (settings->>'version')::bigint = :expectedVersion` to the `UPDATE`'s `WHERE` clause (Postgres
  JSONB `->>` operator extracts the field as text, cast to `bigint` for the comparison); 0 affected
  rows throws `OptimisticLockingFailureException` — same exception type and UI conflict-handling
  path ADR-029 already standardized on, so no new UI code was needed for the failure case itself.
- UI (`SettingsEditDto`, `SettingsFormModeHandler`) threads `version` through every lifecycle path
  (`activate`, `save`, `discardChanges`, `handleRestoreFromActivity`, `loadRestored`) so it is never
  silently re-derived from a stale read mid-flow — the same discipline ADR-029 requires for
  `Advertisement.buildEntity()`/`Taxon.update()`. `handleRestoreFromActivity()` is the one
  deliberate exception: it fetches the *current* DB version via `userPort.loadSettings()` rather
  than trusting the audit snapshot (which predates this field and carries no version), since a
  restore only stages values into the form — the eventual save still has to check against whatever
  is actually current in the row, not what the snapshot happened to hold.
- Schema default (`01-user-schema.xml`'s `settings` column) updated to
  `{"adsPageSize":20,"usersPageSize":20,"timelinePageSize":20,"version":0}` so freshly-registered
  users start at version 0 rather than a missing JSON key (which would make
  `(settings->>'version')::bigint` never match any expected value on a user's first save).

**Rejected alternatives:**
- **A dedicated new SQL column** (e.g. `settings_version BIGINT`), matching the shape of a real
  `@Version` field. Rejected as unnecessary ceremony: it would require restructuring
  `UserSettingsRepository` to read/write the column separately from the JSONB blob, when the whole
  point of that repository is that it treats `settings` as one opaque serialized DTO.
- **Reusing the row's existing `user_information.version`** (the one `UserProfileUpdate`/
  `UserProfileCrudRepository` already uses for name/role edits). Rejected: it would couple two
  functionally independent parts of the same row — a settings save in one tab and a profile-name
  edit in another tab would spuriously conflict with each other, which is not a real data race
  (they touch disjoint columns) and would surface confusing, unwarranted conflict errors.
- **A formal new Liquibase changeset** (`02-user-settings-default-version`) to fix the live dev
  database's column default, mirroring how every other schema change in this codebase is applied.
  Explicitly skipped per direct instruction, since this application is not yet in production — the
  dev DB's actual column default was fixed directly via a one-off `ALTER TABLE ... ALTER COLUMN
  settings SET DEFAULT ...`. **A proper Liquibase changeset is still required before any real
  deploy** — editing `01-user-schema.xml`'s `defaultValue` (even with `validCheckSum ANY`) has no
  effect on an already-migrated database; Liquibase does not re-execute a changeset once applied,
  it only suppresses the checksum-mismatch error on future runs.

**Consequences:**
- No new SQL column, no new Liquibase changeset (see rejected alternative above — a real gap, not
  an oversight, tracked for whenever this app approaches a production deploy).
- `integration-tests/.../user/UserPreferencesRepositoryTest` covers fresh-user version-0 start,
  stale-version save throwing `OptimisticLockingFailureException`, and current-version save
  succeeding + incrementing — verified against real Postgres.

---

## ADR-046: `AbstractFormOverlayModeHandler.buildContentWithActivity()` unifies the Edit/Activity tab choreography across Advertisement/Taxon/User form handlers; fixes `UserFormOverlayModeHandler`'s viewer/subject `userId` bug

**Status:** Superseded by ADR-067

**Context:** `AdvertisementFormOverlayModeHandler`, `TaxonFormOverlayModeHandler`, and
`UserFormOverlayModeHandler` each independently built the same "Edit tab + lazily-loaded Activity
tab wrapping an `AuditActivityPanel`" structure — same `Tabs`/`Tab` construction, same
`ComponentFactory<AuditPort>.findIfAvailable()` degrade-gracefully guard, same
`tabbedSecondaryContent` CSS wiring. Verifying the proposed dedup surfaced a real, independently
traced bug: `UserFormOverlayModeHandler.buildActivityContent()` passed
`.userId(params.getUser().id())` (the profile subject) into `AuditActivityPanel.Parameters`, while
Advertisement and Taxon both correctly pass `.userId(access.getCurrentUserId())` (the acting
viewer). Tracing `AuditPort.getEntityActivity(entityType, entityId, userId, isPrivileged)` →
`AuditLogRepository.findRows()` confirms `userId` becomes `filterActorId`, applied as `WHERE
CAST(:filterActorId AS BIGINT) IS NULL OR actor_id = :filterActorId` for non-privileged viewers —
i.e. it must always be the viewer's id, never the subject's. The bug was masked because
`canOperate` for `User` entities only allows self-view (`owner == viewer` always coincide in the
only reachable path today) or privileged viewers (whose filter short-circuits to `null`
regardless).

**Decision:** Extracted the shared choreography into
`AbstractFormOverlayModeHandler.buildContentWithActivity(ActivityTabParams)` — a new nested
`@Value @lombok.Builder` parameter class (9 fields: `canOperate`, `isCreateMode`, `editTabLabel`,
`activityTabLabel`, `tabsCssClass`, `secondaryContentCssClass`, `editContent`, `auditPortFactory`,
`activityContentLoader`) per the "5+ fields → Builder" convention. `formTabs`/`editTab` moved up
from being redeclared as private fields in each subclass to `protected` fields on the base class
(subclasses still reference them by the same names in `afterSave()`/`loadRestored()`; Taxon's
previously differently-named `topTabs` was renamed to `formTabs` to match). All three call sites
now delegate to this one method; Taxon's own near-identical private `buildContentWithActivity(Div)`
helper (which predates this ADR and only existed in `TaxonFormOverlayModeHandler`) was deleted
outright, superseded by the base-class version. Domain-specific pieces (`AuditActivityPanel`
parameter construction — `entityRef`, `canOperate`, `onRestoreRequested`) stay local to each
subclass's own `buildActivityContent()`, since those genuinely differ per domain; only the
tab-building shell was shared. `UserFormOverlayModeHandler` was fixed to
`.userId(access.getCurrentUserId())`, matching Advertisement/Taxon.

**Consequences:**
- Any future domain form handler adding an Activity tab has one call site to follow, not three
  slightly-different examples to copy from (and potentially re-introduce this class of bug from).
- `TaxonFormOverlayModeHandler`'s `canOperate` is passed as a literal `true` — preserves its
  pre-existing behavior exactly (it never filtered by ownership, unlike Advertisement/User, since
  taxon management is already privileged-only at the view level); not a behavior change.
- Covered by a new `UserFormOverlayModeHandlerTest` (marketplace-app, plain Mockito unit test, no
  Spring context) that constructs the handler with a viewer id and profile-subject id deliberately
  different, invokes the private `buildActivityContent()` via reflection, and asserts the captured
  `AuditActivityPanel.Parameters.userId` equals the viewer's id — fails under the pre-fix code,
  passes under the fix. No Playwright coverage added: the buggy path (subject id ≠ viewer id while
  `canOperate` is true) isn't reachable through any real UI flow today (see masking note above), so
  an e2e test couldn't exercise it either way — matches the originating issue's own "Playwright
  scenario OR unit test" framing. Full e2e suite (specs 01-06, `--ux`, non-`--full`) re-run after
  the change: 35/35 non-skipped tests green, including the User/Advertisement/Taxon activity-tab
  flows this refactor directly touches.

---

## ADR-047: `AdvertisementSaveService.save()` moves the attachment-gallery commit to just before the transaction's own commit; logs loudly if it rolls back after the S3 move anyway

**Status:** Accepted — `AdvertisementSaveService` itself later relocated to
`marketplace-orchestrator` (see ADR-073); this decision's reasoning still applies to that class in
its new location.

**Context:** `save()`'s `tx.execute(...)` block called `commitGallery.apply(...)` (which triggers
`AttachmentService.commitTempUploadsQuiet()`'s non-transactional, physical S3 file move) right
after the initial `advertisementPortFactory.get().save(dto, actorId)`, with category reassignment
(`taxonPortFactory...replaceAssignments()`) and audit capture both still running *after* it,
inside the same transaction. Any failure in either of those (or the transaction's own commit)
rolled the DB back while the S3 files stayed physically moved — an orphan invisible to every
existing cleanup pass (`attachment-spring-boot-starter`'s own `AttachmentCleanupService` closes the
gap on the other side, with a DB-cross-checked orphan sweep that finds exactly these).

**Decision:** Two changes, both defense-in-depth on top of that orphan sweep (which alone is
sufficient to eventually clean up any orphan, but only on its next nightly run):
1. Reordered `save()` so `replaceAssignments()` runs *before* `commitGallery.apply()` — the S3
   move is now the last mutation before this transaction's own commit, so it only has to survive
   the commit itself, not also category reassignment and audit capture. `commitGallery`'s return
   value (`gallerySnapshotId`) is still needed immediately after for `attachmentSnapshotId`/`after`
   snapshot construction, so those stay in their original relative order right after the call.
2. `registerOrphanWarningOnRollback(entityRef, gallerySnapshotId)` — guarded by both
   `gallerySnapshotId != null` (skip if the gallery wasn't actually touched this save) and
   `TransactionSynchronizationManager.isSynchronizationActive()` (skip outside a real Spring
   -managed transaction — required, not optional: `registerSynchronization()` itself throws
   `IllegalStateException` otherwise, which is exactly the shape `AdvertisementSaveServiceTest`'s
   mocked `TransactionTemplate` exercises, since `tx.execute()` there just invokes the callback
   directly with no real transaction ever starting). Registers a `TransactionSynchronization`
   whose `afterCompletion()` logs `ERROR` if `status == STATUS_ROLLED_BACK`, naming the
   `EntityRef` — turns a silent orphan into an immediately discoverable one via logs/alerting,
   without waiting for ADR-011's nightly sweep.

**Consequences:**
- Does not eliminate the gap entirely — a failure between the S3 move and the transaction's own
  commit is still structurally possible, just a much smaller window than before (previously had to
  survive two more steps). ADR-011's sweep is what actually guarantees eventual cleanup regardless
  of this window's size.
- No behavior change to the four existing `AdvertisementSaveServiceTest` cases (none assert
  ordering between `taxonPortFactory` and the `commitGallery` lambda) — reordering is safe against
  them as-is; the `isSynchronizationActive()` guard is what keeps the new rollback-logging code
  from breaking them (confirmed: without the guard, `save_galleryTouched_...` throws
  `IllegalStateException` since its mocked `tx` never activates real transaction synchronization).
- Verified via `bash scripts/build-and-test.sh --unit` (`AdvertisementSaveServiceTest` 5/5)
  and a full Playwright e2e pass (specs 01-06, `--ux`): 35/35 non-skipped green, including every
  advertisement create/edit/restore flow that exercises the gallery commit path.

---

## ADR-049: `I18nKey` stays one consolidated enum — domain-split considered and rejected

**Status:** Accepted (rejection of a proposed change)

**Context:** An external review (2026-07-19) suggested splitting the ~300-key, ~400-line
`I18nKey` enum into per-domain enums (`AuditI18nKey`, `AdI18nKey`, `TaxonI18nKey`, ...) to ease
navigation and reduce Git merge conflicts.

**Decision:** Keep the single consolidated `I18nKey` enum (`services/i18n/I18nKey.java`), as
already codified in `.claude/rules/marketplace-app.md` ("I18n" section).

**Why the split loses on inspection:**
- A split requires a common type for `I18nService.get(...)` — a `sealed interface I18nKey
  permits AuditI18nKey, ...` — which trades the enum's flat simplicity for a new failure mode
  that does not exist today: two enums can silently declare the same message-properties key, so
  key uniqueness would need a runtime startup check instead of being structurally impossible.
- `I18nKey.forAction(ActionType)` and similar exhaustive mappings are simplest against one enum.
- The Git-conflict argument assumes parallel team edits; this is a single-developer repo.
- Navigation inside one sectioned enum is an IDE structure-view away; 400 lines is large but
  cohesive.

**Revisit trigger:** a new large domain landing (which would push the enum well past its current
size), or i18n infrastructure appearing in starters — currently explicitly excluded ("Starters
have no i18n infrastructure of their own", `.claude/rules/marketplace-app.md`). If revisited, the
sealed-interface design above is the starting point, with a startup-time uniqueness check over
all member enums' keys as a hard requirement.

## ADR-051: User deletion — soft-delete, cascade to the user's own ads, retention purge, actor-name annotation

**Status:** Accepted — `UserDeleteService`, `UserActorNameService`, and `AuditDomainHookImpl`
(described below as living in `marketplace-app`) all later relocated to `marketplace-orchestrator`
(see ADR-073 and `.claude/rules/marketplace-orchestrator.md`); this decision's reasoning still applies to
those classes in their new location.

**Changed:** 2026-11-15

**Verified:** 2026-11-15

**Applied:** 1

**Context:** `UserService.delete()` was a hard `DELETE`, the only hard-delete lifecycle mutation in the system
and the only one with no audit capture. User picked Option A: soft-delete, aligning with
advertisement/taxon.

**Decision:**
- `user_information` gets `deleted_at`/`deleted_by` columns, added directly to the existing
  `01-user-schema` Liquibase changeset (not a new one — this app has no production deployment
  yet, so in-place edits to an unreleased changeset are acceptable; `<validCheckSum>ANY</validCheckSum>`
  already present on it).
- `UserService.delete(userId, actingUserId)` soft-deletes and calls `captureDeletion`. `findByEmail`
  (the login lookup) and the user list (`findByFilter`/`countByFilter`) exclude soft-deleted rows;
  `findById`/`findActorNames`/`findByIds` stay unfiltered, matching `TaxonRepository.findById`'s
  precedent (not `AdvertisementRepository`'s stricter one) — those three are used for internal
  lookups and historical audit-name resolution, where a deleted user must still resolve.
- **Cascade discovered mid-design:** `advertisement.created_by` has `ON DELETE RESTRICT`. A user
  who ever posted a still-active ad would block their own row's eventual retention purge forever
  once that ad's cleanup never fires (advertisement cleanup only purges *already* soft-deleted
  ads). Fix: new marketplace-app `UserDeleteService` cascades — soft-deletes the user's own ads
  first (each via `AdvertisementSaveService.delete()`, so each gets its own audit capture too),
  then soft-deletes the user. Lives in marketplace-app, not in `UserService` (the starter), because
  `AdvertisementSaveService` (where advertisement audit capture lives) isn't reachable from a
  starter.
- **Retention purge job:** `UserCleanupService.cleanup(retentionDays)` in `marketplace-orchestrator`,
  scheduled through a `SchedulingConfigurer` bean in `OrchestratorAutoConfiguration` with the shared
  `CleanupProperties`. It clears advertisement actor references, asks `UserPurgeEligibilityService`
  which candidates are still referenced (owners of an advertisement or provider profile) and purges the
  rest through `UserAccountPort.purge`; a row skipped as still referenced is retried the next run
  instead of aborting the batch.
- **Actor-name annotation:** historical audit rows must still show a deleted actor's name (not a
  raw unresolved id), but visibly marked. New marketplace-app `UserActorNameService` combines
  `UserPort.findActorNames()` + a new `UserPort.findDeletedIds()`, appending an i18n suffix
  (`I18nKey.AUDIT_ACTOR_DELETED_NAME`, `"{0} (deleted)"`) for deleted actors. `AuditDomainHookImpl
  .resolveNames()` delegates to this service instead of doing the combining itself, keeping the
  `*HookImpl` pure-delegation rule intact.

**Consequences:**
- `UserPort.delete()` signature gained `actingUserId` — the only caller (`UserView`) already had
  it via `AccessEvaluator.getCurrentUserId()`.
- New `AdvertisementPort.findByCreator(userId)` — needed so the cascade can find a user's ads
  without a starter-to-starter dependency.
- No "restore a deleted user" UI was added — out of scope for this issue; the soft-delete only
  exists to preserve the audit trail and support the cascade/cleanup ordering above.

**History:**
- 2026-11-15: was `UserService.cleanup(retentionDays)` plus a `SchedulingConfigurer` in `UserAutoConfiguration`, looping per id with a `DataIntegrityViolationException` catch; now `UserCleanupService` in `marketplace-orchestrator` with `UserPurgeEligibilityService` deciding which ids are still referenced

---

## ADR-052: Leaf UI components converted from `@SpringComponent` prototype beans to plain classes

**Status:** Accepted
**Changed:** 2026-12-23

**Context:** Many leaf UI components (`UiPrimaryButton`, `UiTertiaryButton`, `UiIconButton`,
`DeleteActionButton`, `EditActionButton`, `OverlayBreadcrumbBackButton`, `UiTextField`,
`UiTextArea`, `UiEmailField`, `UiPasswordField`, `UiComboBox<T>`, `UiLabeledField`,
`EmptyStateView`, `DialogLayout`, `OverlayLayout`, `ConfirmActionDialog`, and the entire
`ui/query/elements/*` tree — `SvgIcon`, `SortIcon`, `QueryActionButton`, `QueryActionBlock`,
`QueryInlineRow`, `QueryTextField`, `QueryLongField`, `QueryDateTimeField`,
`QueryMultiSelectComboField<T>`) were `@SpringComponent @Scope("prototype")` beans implementing
`Configurable`/`Initialization`, even though their only real dependency was `I18nService`, used
solely to resolve a label/tooltip string at construction time — exactly the case
`.claude/rules/marketplace-app.md`'s "When NOT to use Configurable" rule already calls out. Every parent
`ModeHandler`/`View`/`QueryBlock` had to constructor-inject a `UiComponentFactory<T>` per widget
just for this, and `MarketplaceUiConfiguration`/`ComponentFactoryConfig` carried a matching
now-pointless `@Bean` for each one.

**Decision:** Converted every leaf component listed above to a plain class with a constructor
taking already-resolved `String`/`Icon`/`Runnable` values; i18n resolution moved to the call site
(`i18n.get(key)` before constructing). Removed every now-empty `UiComponentFactory<T>` `@Bean`
declaration these types previously needed. Two components with a real dependency (`data-testid`
computation, dynamic re-resolution) needed a small variant of the same pattern instead of a bare
value constructor:
- **Fields carrying `data-testid`** (`UiTextField`, `UiTextArea`, `UiEmailField`,
  `UiPasswordField`, `UiComboBox<T>`, `UiLabeledField`) — the test id (`I18nKey.toTestId()`) is
  computed at the call site and passed as an explicit `String testId` constructor parameter,
  keeping every existing Playwright selector byte-identical.
- **`SortIcon`** — the one real exception to the "resolve once, pass a `String`" template: it
  re-resolves its tooltip *dynamically* every time the sort direction cycles
  (NEUTRAL→ASC→DESC), not just once at construction, so a single pre-resolved `String` can't
  represent it. `SortIcon(I18nService i18nService)` keeps `i18nService` as a plain field and
  calls `.get()` internally whenever direction changes — a plain object holding a reference to
  an already-existing singleton bean; nothing requires `SortIcon` itself to remain Spring-managed.

`PaginationBar` was deliberately **kept a `@SpringComponent @Scope("prototype")` bean
permanently, not converted**: it is read from a separately-invoked `refresh()` method in three
different `View` classes (`AdvertisementsView`/`TimelineView`/`UserView`), and `TimelineViewTest`
already mocks it as an injected collaborator through the constructor — converting it would force
every consuming `View` to gain a new `I18nService` constructor parameter purely to build its own
`PaginationBar` internally, and would require rewriting existing tests to swap a mock in via
reflection post-construction, a materially bigger and riskier change than the "leaf without
dependencies" case this decision otherwise covers.

Handlers whose leaf-component fields were previously constructor-injected Spring beans, read
again later from `activate()`/`buildBinder()` (e.g. `saveButton`/`discardButton` pairs,
`titleField`, `nameField`/`roleComboBox`), keep them as plain mutable fields constructed once in
`activate()`. `BaseActionButton.applyConfig(BaseConfig)` (used only by
`DeleteActionButton`/`EditActionButton`) simplified to a plain
`applyConfig(String tooltip, Runnable onClick, String cssClassName)`. `BaseDialog.buildLayout()`
(the niladic lifecycle hook, previously `abstract`) became a no-op default method —
`SignUpDialog` still overrides and `@PostConstruct`-annotates it (it remains a Spring
bean, holding real dependencies like `UserPort`), but `ConfirmActionDialog` calls
`buildLayout(layout)` inline in its own constructor instead. Dead code found and removed along the
way: `QueryComboField<T>` and `QueryNumberField` had zero real construction sites anywhere in the
app.

**Consequences:**
- `MarketplaceUiConfiguration`/`ComponentFactoryConfig` no longer carry a `@Bean` for any of the
  converted types; `userPickerFieldFactory` stays (`UserPickerField` is a `CustomField` with a
  real dialog/grid dependency, not a leaf widget, and stayed out of scope).
- Verified after each conversion batch with unit-tests, integration-tests, and a full Playwright
  `e2e --full --ux` run — every batch green, including two pre-existing bugs found and fixed along
  the way and unrelated to the conversion itself: a `LogoutDialog` locale-refresh-after-session-
  invalidation ordering bug, and a `fillActorPicker()` Playwright helper race missing a
  post-search-click Vaadin round-trip wait.

**History:**
- 2026-12-23: the note on turning the lightbox beans back into plain classes removed; two of those classes were deleted and `AttachmentThumbnail` builds its button itself.

---

## ADR-057: `AbstractViewOverlayModeHandler`'s secondary/tertiary-tab machinery removed — dead since the Timeline-tab extraction

**Status:** Accepted

**Context:** A dead-code cleanup pass found `AbstractViewOverlayModeHandler.buildSecondaryTab()`/`buildTertiaryTab()`
always return `null` — none of its three subclasses (`AdvertisementViewOverlayModeHandler`,
`TaxonViewOverlayModeHandler`, `UserViewOverlayModeHandler`) override either. Tracing `activate()`'s
logic further: since `secondary`/`tertiary` are always `null`, the `if (secondary == null &&
tertiary == null)` branch is unconditionally taken, meaning the `else` branch — the one that
actually builds a `Tabs` component from `buildPrimaryTab()`/`tabsCssClass()` — was **already
unreachable**, not merely unused. `UserViewOverlayModeHandler` did override `buildPrimaryTab()`
(returning a "Profile" tab labeled via `ACTIVITY_PROFILE_TAB`) and `tabsCssClass()`, but neither
override had any rendering effect today — confirmed by the same reachability argument, not
guessed. This matches this project's known history: the tab-per-mode-handler approach was the
pre-Timeline-tab design for showing activity/history data inline inside an overlay, superseded by
the dedicated top-level Timeline tab; this was the leftover scaffolding from that migration that
never got removed.

**Decision:** Collapsed `AbstractViewOverlayModeHandler` to what `activate()` actually executes:
```java
public abstract class AbstractViewOverlayModeHandler implements OverlayModeHandler {
    @Override
    public final void activate(OverlayLayout layout) {
        layout.setContent(buildPrimaryContent());
        layout.setHeaderActions(buildHeaderActions());
    }
    protected abstract Div buildPrimaryContent();
    protected abstract Div buildHeaderActions();
}
```
Removed `SecondaryTabDef`/`TertiaryTabDef` records, `buildSecondaryTab()`/`buildTertiaryTab()`,
`buildPrimaryTab()`/`tabsCssClass()` (both now with zero overriders), and the private
`assembleTabbedContent()` tab-switching-listener logic. Removed `UserViewOverlayModeHandler`'s now-
unreachable `buildPrimaryTab()`/`tabsCssClass()` overrides and the orphaned `ACTIVITY_PROFILE_TAB`
i18n key (both locales).

**Consequences:**
- No behavior change for end users — the "Profile" tab label was never actually rendered, so its
  removal doesn't remove anything currently visible; this is a pure code simplification, not a
  UI change.
- If per-mode secondary/tertiary tabbed content inside a *view* overlay is ever wanted again
  (distinct from the Form-side `buildTabbedContent()` pattern in `AbstractFormOverlayModeHandler`,
  which is unrelated and unaffected), re-add it then against a concrete need rather than restoring
  this dead scaffolding.

## ADR-058: `UiComponentFactory<T>` bounded to `T extends Configurable<T, ?>`; non-`Configurable` consumers migrated to plain `ComponentFactory<T>`

**Status:** Superseded by ADR-082 (item 1's "cast unavoidable" claim only; items 2-3 — ten-consumer migration, OverlayFormBinder four-beans split — remain current)

**Verified:** 2026-11-15

**Context:** `UiComponentFactory<T>.build(params)` cast `get()` to `Configurable<T, P>` under
`@SuppressWarnings("unchecked")` because `UiComponentFactory<T>` had no compile-time guarantee `T`
was actually `Configurable`. Ten beans in `ComponentFactoryConfig` (`AuditActivityListRenderer`,
`AuditHistoryListRenderer`, `AuditHistoryRowRenderer`, `AuditActivityRowRenderer`,
`AttachmentGalleryService`, `AttachmentGallery`'s own `thumbnailFactory` field, `CardMediaLightbox`'s
`viewerFactory`, `AttachmentThumbnail`, `UserPickerField`, and `AdvertisementCardView`'s/
`AdvertisementFormOverlayModeHandler`'s/`AdvertisementViewOverlayModeHandler`'s `galleryServiceFactory`)
were declared `UiComponentFactory<X>` and used only via the inherited `.get()` — none of those `X`
types implement `Configurable`, contradicting the `UiComponentFactory` vs `ComponentFactory` rule in `.claude/rules/marketplace-app.md`.

**Decision:**
1. `UiComponentFactory<T extends Configurable<T, ?>> extends ComponentFactory<T>` — the bound is
   now enforced at compile time; `build(P params)` no longer needs `@SuppressWarnings("unchecked")`
   on the cast to `Configurable<T, P>` itself being sound-by-construction for `T`, only the
   `Configurable<T, P>`-vs-caller's-`P` cast remains (unavoidable — `Configurable<T, ?>`'s own `P`
   is existential, same shape as `AuditDomainHook.castIfKnown()` before ADR-023).
2. All ten non-`Configurable` consumers above migrated from `UiComponentFactory<X>` to
   `ComponentFactory<X>` in both their `@Bean` declaration (`ComponentFactoryConfig`/
   `MarketplaceUiConfiguration`) and every injection site — matching the pre-existing documented
   rule exactly, not a new pattern.
3. `OverlayFormBinder<T extends EditDto>` (a genuine `Configurable` implementor, self-bound generic)
   could not keep its single shared raw-typed `overlayFormBinderFactory` bean once the
   `Configurable<T, ?>` bound was added — verified directly that **neither the raw type
   `OverlayFormBinder` nor the wildcard `OverlayFormBinder<?>`** satisfies
   `T extends Configurable<T, ?>` (both fail with "type argument ... is not within bounds of
   type-variable T" — a self-bound recursive generic (`OverlayFormBinder<T> implements
   Configurable<OverlayFormBinder<T>, ...>`) cannot be named as `OverlayFormBinder<?>` and still
   satisfy `Configurable<OverlayFormBinder<?>, ?>`, since `OverlayFormBinder<?> != OverlayFormBinder<CAP#1>`
   from the bound-checker's perspective). Split the one shared bean into four concrete beans in
   `ComponentFactoryConfig` — `advertisementFormBinderFactory`, `userFormBinderFactory`,
   `categoryFormBinderFactory`, `settingsFormBinderFactory` — one per `EditDto` subtype actually
   consumed (`AdvertisementEditDto`, `UserEditDto`, `CategoryEditDto`, `SettingsEditDto`), each properly
   bounded. The four existing consumer fields (in `AdvertisementFormOverlayModeHandler`, the user
   form handler, the category form handler and `SettingsFormModeHandler`) already
   declared their own concrete `UiComponentFactory<OverlayFormBinder<XEditDto>>` type and needed no
   change — Spring resolves each to its matching new bean by exact generic type.

**Consequences:**
- The `UiComponentFactory<T>` vs `ComponentFactory<T>` usage rule in `.claude/rules/marketplace-app.md` is now
  actually enforced by the compiler, not just documentation — a future consumer that mistakenly
  injects `UiComponentFactory<X>` for a non-`Configurable` `X` fails to compile instead of silently
  working via the old unbounded generic.
- A single shared factory bean for a self-bound generic `Configurable` type serving multiple
  concrete type parameters (the `OverlayFormBinder` shape) is no longer possible once
  `UiComponentFactory` is bounded — any *future* domain adding its own `OverlayFormBinder<NewEditDto>`
  consumer needs its own dedicated `@Bean` method in `ComponentFactoryConfig`, following the same
  four-beans precedent, not a fifth raw-typed shared one.

## ADR-059: F-01 deep links + Open Graph meta tags, Share button, sitemap.xml, and browser History sync

**Status:** Accepted

**Changed:** 2026-12-20

**Verified:** 2026-11-16
**Applied:** 3

**Context:** The app was a pure single-route Vaadin SPA (`MainView` at `@Route("")`); opening an
advertisement was entirely session-state-driven
(`AdvertisementOverlay.openForView(AdvertisementInfoDto, ...)`, no URL involved). The F-01 feature
needs a stable, shareable URL per advertisement that (a) opens the right overlay for a real
browser user, (b) renders a rich preview card when the same URL is posted into
Facebook/Telegram/Viber (crawlers never execute the SPA's JS, so meta tags must be present in the
server's raw HTML response), (c) is reachable via a "Share" affordance and discoverable by search
engines, and (d) keeps the browser's own URL bar / Back-Forward navigation in sync with the
overlay's open/closed state.

**Decision:**
1. **Real-browser navigation:** `AdvertisementDeepLinkView` (`@Route("ads")`, implements
   `HasUrlParameter<Long>`) — a trivial, dependency-free view that, on `/ads/{id}`, stores a
   `PendingAdvertisementDeepLink(Long adId)` record in `VaadinSession` and calls
   `event.forwardTo("")` (same-navigation-cycle reroute, not a client-side redirect — the
   `AdvertisementDeepLinkView` itself is never actually rendered). `MainView.init()` runs its
   `pendingDeepLinkCheckers` map after building tabs (the advertisement tab's entry is
   `AdvertisementsView.openPendingDeepLinkIfAny()`), which reads and clears the
   session attribute and opens the overlay via the existing `AdvertisementReadService.findById()` +
   `AdvertisementOverlay.openForView()` path — no new opening mechanism, reuses what card-click
   already does.
2. **Crawler preview:** `OgMetaRequestListener` (`config/seo/`) implements both
   `VaadinServiceInitListener` (registers itself via `event.addIndexHtmlRequestListener(this)` —
   Spring-Vaadin auto-detects `VaadinServiceInitListener` beans, no manual wiring) and
   `IndexHtmlRequestListener` (the standard, Vaadin-documented way to inject server-side `<head>`
   content per request path, since crawlers only ever read the initial HTML). Matches
   `^/ads/(\d+)$` against `VaadinRequest.getPathInfo()`, looks up the ad through
   `PublicContentCache<K, V>` (`marketplace-orchestrator`,
   package `cache`: a Caffeine cache whose lifetime, size and reset rule are given at creation;
   `PublicContentCacheConfig` declares `advertisementOgCache` and `providerProfileOgCache`, 5 minutes
   and 500 entries each), and appends `og:title`/`og:description`/`og:url`/
   `og:type`/`twitter:card`/`og:image` (when present) directly onto the Jsoup `Document` Vaadin
   already builds for the index page. `twitter:card` uses `attr("name", ...)` via a dedicated
   `addTwitterMeta()` helper, distinct from `addMeta()`'s `attr("property", ...)` used for `og:*`
   tags — Twitter's crawler specifically requires the `name=` attribute, unlike Open Graph's
   `property=`; Twitter's own spec falls back to `og:title`/`og:description`/`og:image` for
   anything not `twitter:`-prefixed, so no other `twitter:*` tags are needed. `og:image` carries a
   cache-busting `?v=<updatedAt-epoch-second>` suffix (`versionedImageUrl(ad)`, appends `&v=...`
   if the URL already has a query string; no `og:image` at all when the lead media is an uploaded
   video file, and no suffix when `updatedAt` is unknown) — editing an ad's photo changes `updatedAt`, changes the
   query string, and FB/Telegram's per-URL preview cache treats it as a new image, with no manual
   cache-buster step needed after an edit. A `<script type="application/ld+json">` `Product` block
   (`@context`, `@type`, `name`, `description`, `url`, `image`) is appended alongside the meta
   tags, built via a local `private static final ObjectMapper JSON = new ObjectMapper()` (not a
   Spring-managed bean — this project's named `auditObjectMapper`/`userSettingsObjectMapper` beans
   would need an explicit `@Qualifier` per this project's "no `@Primary`" convention, unnecessary
   overhead for this narrow, dependency-free use), serialized via `@SneakyThrows` over
   `writeValueAsString(Map<String,Object>)` and written as a raw `org.jsoup.nodes.DataNode` (not
   `.text(...)`, since Jsoup only skips HTML-entity-escaping for `<script>`/`<style>` content via
   `DataNode` — plain `.text()` would corrupt the JSON by escaping its quotes).
   A service that changes an advertisement, its gallery or a provider profile, and the user profile
   save, call `PublicContentCacheInvalidator.changed(EntityRef)`; the caches are told after the commit,
   and each applies its own rule: a preview drops the entry of a changed id of its own type, and every
   provider profile preview is dropped after a user profile save.
3. `HtmlExcerptUtil.plainText(String html)` (`ui/views/utils/`) extracted from
   `AdvertisementCardView.createDescription()`'s inline Jsoup call — a second real consumer (the
   OG listener needs the same HTML→plain-text excerpt for `og:description`), following this
   project's "shared file only once two or more consumers need it" rule.
4. `app.public-base-url` (config key; `application.yml` defaults it to `http://localhost:8080` for
   the `dev` profile, `application-prod.yml` has no default and the production start fails without
   `APP_PUBLIC_URL`) — the absolute base every `/ads/{id}` URL is
   built from. `scripts/deploy-and-run/run.sh` passes `-e APP_PUBLIC_URL="http://localhost:$APP_PORT"` to the
   app container (mirroring the existing `S3_PUBLIC_URL` pattern), since the app container's
   internal port 8080 is published to host port 8081 by default (`APP_PORT`, 8080 reserved for
   local IntelliJ dev server). Any real deployment (Render, etc.) needs its own `APP_PUBLIC_URL`
   pointing at the actual public domain.
5. **Share button:** `AppLinkService.advertisementUrl(Long id)` (`ui/views/services/`) is the
   single place that builds the `{app.public-base-url}/ads/{id}` shape. `ShareUtil.share(Component,
   String url, String title, Runnable onCopied)` (`ui/views/utils/`) tries
   `navigator.share({title, url})` first (mobile — native OS share sheet), falls back to
   `navigator.clipboard.writeText(url)` on desktop, and calls `onCopied` (server-side) only once
   the clipboard-copy path resolves, via Vaadin's `PendingJavaScriptResult.then()` callback — no
   `@ClientCallable` needed. `ShareActionButton` (`ui/views/components/buttons/action/`), a
   sibling to `EditActionButton`/`DeleteActionButton`, sits on `AdvertisementCardView`'s action
   row; the view overlay (`AdvertisementViewOverlayModeHandler`) uses a plain `UiIconButton`
   instead (icon-only header action, matching its existing edit/close buttons), calling the same
   `ShareUtil.share()`.
6. **`sitemap.xml`:** `SitemapController` (`marketplace-rest-api`) — `@GetMapping("/sitemap.xml")`, `produces =
   MediaType.APPLICATION_XML_VALUE`, delegating to `SitemapService` (`marketplace-orchestrator`), which builds the standard sitemaps.org `<urlset>` XML by paging
   advertisements and provider profiles through the read services, each page from `getFiltered()` (empty filter, `Sort.by(Fields.id)` —
   registered as a valid sort alias at the repository level even though not exposed in the UI's
   `AdvertisementSortMeta`, giving a stable, gap-free pagination key) until an empty page is
   returned — no new `AdvertisementPort` method needed. Result cached whole in `sitemapCache` (15 minutes, one
   entry), dropped by its key after a change of an advertisement, its gallery included, or of a provider
   profile. `SecurityConfig` gained `requestMatchers("/sitemap.xml").permitAll()` ahead of
   the catch-all, per the `HealthController` precedent — this is a genuine new REST endpoint,
   unlike `OgMetaRequestListener` (a listener decorating an existing Vaadin-served response, which
   needed no `SecurityConfig` change — `/ads/**` is already covered by the existing
   `anyRequest().permitAll()`).
7. **History API sync:** `AdvertisementOverlay.openForView()` calls
   `BrowserHistoryUtil.pushStateWithBaseSync("ads/" + id)`; `closeToList()` is
   overridden to push the list path through the same call before delegating to `BaseOverlay`'s real close logic (this
   correctly intercepts every path that closes the overlay, including the breadcrumb back button,
   which is wired via `this::closeToList` and resolves virtually to the override). Browser
   Back/Forward is handled via a handler registered through the shared `OverlayNavigationRegistry`
   (see ADR-076): if the new location isn't under `ads/` and the overlay is currently open in VIEW
   mode, it closes without re-pushing history (`super.closeToList()` directly).

**Known limitation, resolved by ADR-076:** Vaadin's `History` API is a single-handler slot
(`setHistoryStateChangeHandler`, not an `addListener`-style multi-registration) —
`AdvertisementOverlay` registering its own handler directly would silently overwrite any other
overlay's handler on the same `UI`. Left unaddressed here since no other domain had a deep-link
route yet; once a second one did, ADR-076 introduced the shared per-UI history dispatcher this note
predicted would be needed.

**Consequences:**
- The app is no longer a pure single-route SPA at the Vaadin router level
  (`AdvertisementDeepLinkView` is a second registered route), though it remains one functionally
  for every real user — the deep-link route immediately forwards, never rendering its own content.
  A future domain adding its own deep-link route follows the same shape.
- Verified end-to-end via Playwright: direct navigation to `/ads/:id` opens the correct overlay; a
  raw `page.request.get('/ads/:id')` (no browser JS — the actual crawler-facing HTML) asserts
  `twitter:card` uses `name=` and a `Product` JSON-LD block is present; the Share button's
  clipboard-copy fallback (headless Chromium has no `navigator.share`) shows a "Link copied"
  notification; `GET /sitemap.xml` returns valid XML containing a just-created test
  advertisement's link; a card click followed by `page.goBack()` asserts the URL updates to
  `/ads/:id` and back-navigation closes the overlay and returns to `/`.
- Sharing a real `/ads/:id` link into an actual Facebook post or Telegram chat is the one item
  that was never automatable — it needs a public URL this sandbox doesn't have, and remains a
  manual check for whoever deploys this.
- The caches live in the memory of one instance: a change resets only the instance that made it, the
  others catch up when the entries expire (5 minutes for a preview, 15 minutes for the sitemap).
- A save made while the sitemap is being built waits for that build before it returns.

**Rejected alternatives:**
- Spring cache annotations (`@Cacheable`, `@CacheEvict`): a reset works only on a call that goes
  through the proxy and is not visible in the method body.

**History:**
- 2026-11-15: was history sync through `UI.getCurrent().getPage().getHistory().pushState(...)` and `SitemapController` in `marketplace-app`; now `BrowserHistoryUtil.pushStateWithBaseSync(...)` and `SitemapController` in `marketplace-rest-api` over `SitemapService` in `marketplace-orchestrator`
- 2026-11-20: was app.public-base-url defaulting to http://localhost:8080 in every profile, so a production start without APP_PUBLIC_URL ran with localhost links; now the prod profile has no default and refuses to start without it; reason: links, Open Graph tags and the sitemap must never carry localhost in production.
- 2026-12-19: was the Open Graph lookup Caffeine-cached for 5 minutes inside the application; now `OgMetadataCache<T>` in `marketplace-orchestrator` with two named instances, reset after every change of the entry
- 2026-12-20: was `OgMetadataCache<T>` and a separate Caffeine field in `SitemapService`, each reset by name from the changing services; now `PublicContentCache` instances and one `PublicContentCacheInvalidator` that tells them after the commit; reason: one place for caching public content, a changing service knows no cache, and nothing is read back before the change is written

## ADR-063: List stability after edit — splice-in-place instead of full refresh (Advertisement, User, Taxon)

**Status:** Accepted

**Applied:** 1

**Changed:** 2026-12-01

**Verified:** 2026-12-01

**Context:** `AdvertisementsView`/`UserView` both sort `updatedAt DESC, createdAt DESC` and paginate with plain
OFFSET. Editing a row on page 2+ changes its `updatedAt`, so the next `refresh()` (fired
immediately on save, while the overlay is often still open) would move that row to page 1 under
the *current* page's OFFSET — the row the user was just looking at silently vanishes from view,
with the page number left unchanged. Verified directly against `AdvertisementQueryConfig`/
`UserQueryConfig`'s sort and `AbstractEntityOverlay.handleSave()`'s refresh-before-close ordering,
not assumed. External research into keyset/cursor pagination and dashboard "live/paused" UX
patterns confirmed keyset pagination is the industry-standard fix for OFFSET instability under
concurrent inserts/deletes generally, but for the narrower "I edited a row and it moved" case a
much cheaper client-side fix exists: don't refetch the whole page at all, just patch the one row
that changed.

**Decision:** Replaced each overlay's single `Runnable onSaved`/`onChanged` callback with three
purpose-specific callbacks, so the caller (the view) can react precisely instead of always doing a
full-list rebuild:
- `Consumer<T> onUpdated` — fired after an EDIT save; splices the fresh entity into its existing
  position in the currently-rendered list/grid, without touching row count or order.
- `Runnable onListChanged` — fired after a CREATE save; row count genuinely changes, so this still
  does a full `refresh()`.
- `Runnable onClosed` — fired on every overlay close; triggers a cheap `count()`-only query compared against the count captured at the last
  `refresh()`, showing a refresh button if they differ. The button is one `UiIconButton` (`VaadinIcon.REFRESH`) whose
  `title`/`aria-label` (a static `*_TOOLTIP_REFRESH_AVAILABLE` string) carries the explanation; a click calls
  `PaginationBar.resetToFirstPage()` and then `refresh()`. No continuous polling — this is the only place a
  stale-count check happens.

Per-domain implementation:
- **Advertisement** (`AdvertisementOverlay`, `AdvertisementCardView`, `AdvertisementsView`):
  `updateCardInPlace(AdvertisementInfoDto)` finds the existing card in the `FlexLayout` container
  by a `data-ad-id` element attribute, rebuilds just that one `AdvertisementCardView`, and
  reinserts it at the same index via `com.vaadin.flow.component.HasOrderedComponents.indexOf()`/
  `.addComponentAtIndex()` — note the correct import is `com.vaadin.flow.component
  .HasOrderedComponents`, not `com.vaadin.flow.component.orderedlayout.HasOrderedComponents` (the
  latter package has no such type; `FlexLayout` gets the interface via `FlexComponent`).
  Deprecated-for-removal in this Vaadin version but still fully functional — not addressed here,
  same as the existing `@Theme` deprecation tracked separately in the backlog.
- **User** (`AccountOverlay`, `UserView`): a local `List<UserDto> currentItems` field tracks the
  currently-rendered page; `updateRowInPlace(UserDto)` replaces the matching entry by `id()` and
  re-calls `grid.setItems(currentItems)` — no ordering API needed since `Grid`/`ListDataProvider`
  render directly from the list's own order.
- **Taxon** (`AbstractTaxonOverlay`, `AbstractTaxonManagementView`): an edit keeps the row's place on the
  page. `updateRowInPlace(TaxonDto)` finds the row `Div`
  by a `data-taxon-id` attribute and replaces it via `Div`'s own `HasOrderedComponents`
  implementation (unlike `FlexLayout`, `Div` implements the interface directly — no cast needed).
  `onClosed` and the refresh button work for Taxon as for the other two.
- Delete/restore (all three domains) still call a full `refresh()` directly — row count or
  active/deleted section membership changes there regardless, so splicing doesn't apply.

**Corrected mid-implementation:** the first `AbstractTaxonOverlay.proceed()` pass had CREATE call
`closeToList()` immediately after save, mirroring Advertisement's CREATE behavior. This broke 3
Playwright tests (`03-marketplace-promotion-flow.spec.js`'s category-create/discard-after-save
test, plus two tests cascading from the missing "Electronics" category) — Taxon's CREATE overlay
is expected to **stay open** after save (its own `createCategory()` test helper explicitly clicks
the close (X) button afterward, and a separate test step verifies "modify after save → discard
reverts to the saved values, not empty" while the form is still open). Fixed by removing the
auto-close: `proceed()` now only calls `onUpdated`/`onListChanged` and never `closeToList()`,
matching the pre-existing (and correct) behavior of never auto-closing after any Taxon save.

**Consequences:**
- Editing a row on any page no longer moves or hides it — the currently-rendered page is a
  "frozen" working set until the user takes an action that does a real refresh (page/filter
  change, or clicking the refresh button).
- If other users create/delete rows while someone is browsing, that browser's view goes stale
  silently until the on-close count check fires — deliberately not
  continuously polled; deeper OFFSET-under-concurrent-mutation instability (unrelated rows
  shifting pages due to someone else's insert/delete, not this user's own edit) remains a known,
  unaddressed gap, tracked as a keyset-pagination follow-up in the backlog.
- Verified via `bash scripts/unit-tests.sh marketplace-app` (73/73, including ArchUnit boundary
  checks) and a full Playwright re-run after the Taxon fix above: `e2e --full --ux`, 50/50.

**History:**
- 2026-12-01: was no close check and no refresh button for Taxon; now it has both; reason: its lists got pages.

## ADR-064: `advertisement` → `user_information` hard FK coupling removed — last one between starters

**Status:** Accepted

**Changed:** 2026-11-15

**Verified:** 2026-11-15

**Also affects:** advertisement-spring-boot-starter

**Context:** `01-advertisement-schema.xml` had three physical `addForeignKeyConstraint` blocks from
`advertisement` to `user_information` (`created_by` `ON DELETE RESTRICT`, `updated_by`/`deleted_by`
`ON DELETE SET NULL`) — confirmed the sole such constraint anywhere in the codebase; `taxon`,
`audit`, and `attachment` all store actor references as plain `BIGINT` with no DB-level FK, exactly
matching the Java-level decoupling `.claude/rules/advertisement-spring-boot-starter.md` already documents
(`AdvertisementRepository` never joins `user_information`). Found during F-02 planning review, not
originally sought out.

Traced both real consumers before touching anything, since the constraint turned out to be
load-bearing, not dead weight: `UserDeleteService.delete()` (interactive admin delete) already
cascades correctly and never hits the FK. the retention-purge `@Scheduled` job (at the time
`UserService.cleanup(retentionDays)`, now `UserCleanupService` in `marketplace-orchestrator`) did a genuine hard `deleteById()` and was the one path actually relying on the
constraint — catching `DataIntegrityViolationException` to skip a user still referenced by an
`advertisement` row, since `AdvertisementService.cleanup()` is a *separate*, independently-scheduled
job in a different starter with no cross-starter ordering guarantee.

**Decision:**
1. Removed all three FK constraints from `01-advertisement-schema.xml` directly (edited the
   existing changeset in place, not a new incremental one — the DB has never been released, so
   there is no deployed changelog history to preserve). `idx_advertisement_created_by` kept as a
   plain index, matching `taxon`'s existing pattern for its own actor columns.
2. `AdvertisementPort` gained two methods, split by the two constraints' different semantics rather
   than one generic existence check: `findOwnerIds(Set<Long> userIds)` (subset that created at
   least one advertisement, including soft-deleted rows — mirrors the old RESTRICT, blocks purge)
   and `clearActorReferences(Set<Long> userIds)` (nulls `updated_by`/`deleted_by` — mirrors the old
   SET NULL). Both pure-delegation through `AdvertisementService`/`AdvertisementPortImpl`, per the
   project's `*PortImpl` convention.
3. `UserCleanupService` (`marketplace-orchestrator`) calls `UserPurgeEligibilityService.clearAdvertisementReferences()`
   unconditionally first, then purges only ids not in `findStillReferencedIds()`'s result (built on `findOwnerIds()`) — same observable retry-next-cycle
   behavior as before, no longer dependent on a DB constraint to enforce it.
4. **Verified no UI regression, not assumed** — confirmed `AdvertisementInfoDto` has no
   `updatedBy`/`deletedBy` fields at all and `AdvertisementMapper` doesn't map them, so nulling those
   columns is invisible to every screen. Activity/Timeline actor-name resolution
   (`UserActorNameService`) is a completely separate mechanism keyed on `audit_log.actor_id`, which
   never had a DB constraint either — a purged/unresolvable actor id already fell back to a blank
   name before this change, same as after. `created_by` (the only actor reference actually surfaced
   in the UI, via `createdByUserName`) is *more* protected now than before, since `findOwnerIds()`
   checks it unconditionally regardless of soft-delete state.

**Consequences:**
- `user-spring-boot-starter` can now run its own Liquibase changelog against a database that has
  never seen `advertisement-spring-boot-starter` at all — the concrete thing the old FK made
  impossible.
- `integration-tests/support/RepositoryTestSupport.java` gained a third empty
  `ComponentFactory<AdvertisementPort>` bean (alongside the existing `AuditPort`/`AttachmentPort`
  ones), `@ConditionalOnMissingBean`-guarded since `AdvertisementRepositoryTest` itself already
  provides the real one via `AdvertisementAutoConfiguration` — omitting that annotation causes a
  `BeanDefinitionOverrideException` the moment a test combines both, confirmed by hitting it
  directly during verification.
- Local dev DBs that already had the old changeset applied fail Liquibase's checksum validation on
  the next deploy — expected and handled by the auto-recovery in `scripts/deploy-and-run/run.sh` (see
  `.claude/nav/adr-index.md`), not a regression in this change itself.
- Verified: unit-tests 74/74 (cascades through the full reactor since `AdvertisementPort` is a
  `platform-commons` interface change), integration-tests 126/126 (full suite, not just the
  touched classes), Playwright `e2e --full --ux` 50/50 (twice, including a final check after the
  `deploy.sh` auto-recovery fix landed).

**History:**
- 2026-11-15: was `UserService.cleanup()` in the user starter clearing actor references and skipping ids still in `findOwnerIds()`; now `UserCleanupService` and `UserPurgeEligibilityService` in `marketplace-orchestrator` do the same

---

## ADR-065: F-02 city dictionary + geo filter — `TaxonType.CITY` reusing the existing taxon assignment mechanism, no schema change

**Status:** Accepted — item 5's "no parameterized `Taxon*`" rejection still holds; see ADR-085 for a
later, narrower change (shared base class behind two still-separate bean classes) that does not
reopen it.

**Applied:** 1

**Verified:** 2026-12-13

**Context:** Local service listings are geo-first ("плиточник у Луцьку" is a real query shape); without a city
facet the catalog is unfilterable past one city. The issue's own research (see its `## Suggested
fix`) had already ruled out two tempting shortcuts: a `city_taxon_id BIGINT REFERENCES taxon(id)`
FK column on `advertisement` (would recreate the exact starter-to-starter hard coupling ADR-064
just removed, this time within the same session), and a Liquibase `<insert>` seed changeset for
city rows (no such changeset exists anywhere in this project — categories aren't seeded that way
either, only ever created through the running admin UI).

**Decision:**
1. Added `CITY` to `TaxonType` (`platform-commons`, alongside `CATEGORY`) — no schema change
   anywhere. A city assignment is just another `taxon_assignment` row
   (`entity_type='ADVERTISEMENT', taxon_id=<city id>`), the exact same mechanism categories already
   use via `TaxonPort.replaceAssignments()`/`getForEntity(s)`.
2. `AdvertisementInfoDto`/`AdvertisementFilterDto`/`AdvertisementSaveDto`/`AdvertisementSnapshotDto`
   each gained a `cityTaxonId`/`cityName` field, mirroring `categoryIds`'s shape exactly (`diff()`
   and `allFields()` updated the same way).
3. **Critical correctness hazard, caught by reading `TaxonAssignmentService.replaceAssignments()`'s
   actual source before writing any save-path code, not assumed:** it does a full diff-replace
   across *all* taxon types assigned to an entity in one call. `AdvertisementSaveService.save()`
   therefore unions category ids and the city id into one `Set<Long>` before the single
   `replaceAssignments()` call — two separate calls would have silently wiped whichever ran first.
   The same file's `buildCurrentSnapshot()`, `AdvertisementDisplayEnrichmentService.enrichWithCategoriesAndCity()` (originally
   `AdvertisementService.enrichWithTaxons()`, renamed from `enrichWithCategories()`), and
   `AdvertisementAuditEnrichService`'s audit-diff resolution all had to
   split `getForEntity(s)`'s *type-unfiltered* result by `TaxonDto.getType()` client-side for the
   same reason — none of these port methods take a `TaxonType` parameter.
4. **Same expandWithChanges() raw-id fallback bug pre-empted for city from the start** (the bug
   this session already root-caused and fixed for categories earlier): `AdvertisementAuditEnrichService
   .resolveCity()` always appends a resolved `cityTaxonId` entry when the enriched snapshot has one
   to show — mirroring `resolveCategories()`'s shape exactly. Caught immediately in unit tests
   (below) that BOTH `resolveCity()` and the pre-existing `resolveCategories()` were appending a
   synthetic empty entry even when that specific field had nothing to show (`nameById` non-empty
   because the *other* field's ids resolved) — fixed by guarding the append on `currId != null ||
   prevId != null` (city) / non-empty `currIds`/`prevIds` (categories), not just "did we already
   attach an entry".
5. **New `City*` classes by analogy, not a parameterized `Taxon*`** — matches the issue's explicit
   rejection of a generalized `CategoryManagementView(TaxonType)` (then `TaxonManagementView`): `CategoryOverlay` (then `TaxonOverlay`) is a `@UIScope`
   singleton, so two simultaneous tabs (Categories, Cities) need two distinct bean instances, not
   one shared parameterized instance. Added `CityEditDto`, `CityManagementView`, `CityOverlay`,
   `CityFormOverlayModeHandler`, `CityViewOverlayModeHandler` (same packages as their `Category*`
   counterparts), each hardcoded to `TaxonType.CITY`. `ReferenceDataView` gained a second
   `Tab`/page pair ("Cities"). CSS classes deliberately reused where the shape is identical
   (`taxon-locale-content`, `taxon-row-wrapper`, `taxon-list-container`, ...) and deliberately
   distinct where the two screens must render simultaneously in the DOM
   (`city-management-view`/`city-overlay`/`city-add-button` vs. `taxon-management-view`/
   `taxon-overlay`/`taxon-add-button`) — reusing a class name across two concurrently-mounted trees
   would make CSS-scoped Playwright selectors ambiguous.
6. Advertisement UI: single-select `ComboBox<TaxonDto>` (categories use `MultiSelectComboBox` — no
   existing single-select precedent in this codebase before this change) in the query block, form,
   view overlay (chip) and card (badge below the categories line) — mirroring the existing category
   rendering shape exactly, new `advertisement-city-chip`/`advertisement-city` CSS classes.
7. Initial city list entered by hand through `CityManagementView` after deploy, same as categories
   — no Liquibase seed.

**Consequences:**
- Zero schema changes anywhere in this feature — verified no new Liquibase changeset was needed in
  any of the three starters it touches.
- A **real, unrelated bug was found as a side effect**: the management screens read taxons through
  `getPageByType()` and `findById()` with a hardcoded `Locale.ENGLISH` instead of the current UI locale;
  it was not introduced by this change and is fixed since: `AbstractTaxonManagementView` and
  `AbstractTaxonFormOverlayModeHandler` pass `LocaleProvider.getCurrentLocale()`, and the name sort follows
  the shown name (ADR-007 of `taxon-spring-boot-starter`).
- Playwright: extended existing tests rather than adding new spec files, per explicit instruction —
  city admin creation/edit folded into spec 03's existing category-admin tests (`city.flow.js` new
  shared flow file, mirroring `category.flow.js`'s shape only where the UI shape actually matches
  single- vs. multi-select), a `city`/`cityToSet` param added to
  `runCreateAdvertisementFlow`/`runEditAdvertisementFlow` (spec 05), and a city filter folded into
  spec 06's existing seed/filter test (`fillCity()` in `filter.flow.js`, `SEED_CITIES`/`CITIES`
  constants, distinct city names from spec 03's Lviv/Kyiv to avoid dupes in full-suite mode).
- **Second real bug found via the Playwright run itself, not by inspection:** `openReferenceDataTab()`
  (and the spec-local `openRefDataTab()` it had at the time) only clicked the top-level "Reference Data" tab and assumed
  the "Categories" sub-tab was showing — but Vaadin's `Tabs` component retains its last selection
  across visibility toggles, so once a test visited the new "Cities" sub-tab, every later call to
  these helpers left `.taxon-management-view` hidden. Fixed by having both helpers explicitly
  reselect "Categories" every time, making them deterministic regardless of prior sub-tab state.
- Verified: unit-tests 75/75 (including two new tests that pinned down the resolveCity/
  resolveCategories noise bug above), integration-tests 128/128 (two new `AdvertisementSnapshotDto`
  `cityTaxonId` diff tests), Playwright `e2e --full --ux` 50/50 (after fixing the sub-tab-selection
  bug and one activity-version off-by-one caused by the new `cityToSet` step adding an extra save
  to an existing edit-lifecycle test).
- The city field has its own audit-timeline label (`CHANGES_FIELD_CITY`, resolved in
  `AuditTimelineRowRenderer`'s `labelFor`), so the Activity diff never shows the raw `cityTaxonId`
  key; `AdvertisementAuditEnrichService.resolveField()` is the one helper shared by
  `resolveCategories()`/`resolveCity()`, and `AdvertisementViewOverlayModeHandler.buildChipRow()`
  renders the category and city chip rows.

## ADR-066: F-03 listing types (Offer/Request/Product) — new `ad_kind` column, `RadioButtonGroup` (first use in this codebase), multi-select filter

**Status:** Accepted

**Changed:** 2026-07-27

**Verified:** 2026-11-15

**Context:** The catalog had no way to distinguish "I'm offering X" from "I'm looking for X" from "selling a
physical product X", collapsing three different user intents into one undifferentiated list.
Unlike F-02's city facet (ADR-065), this is a **mandatory, always-present** classification with a
small closed set of values — not a natural fit for the taxon/taxon_assignment mechanism (no
translations, no soft-delete, no admin-managed dictionary), so it's modeled as a genuine new
column instead.

**Decision:**
1. New `AdKind` enum (`platform-commons`, `org.ost.platform.advertisement.model`, alongside
   `taxon.model`/`user.model`/`attachment.model`) — `OFFER`, `REQUEST`, `PRODUCT`.
2. New `advertisement.ad_kind VARCHAR(20) NOT NULL DEFAULT 'OFFER'` column, added to the
   *existing* `01-advertisement-schema.xml` changeset (never released, per the project's
   edit-in-place convention — ADR-064's precedent) plus a plain (non-unique) index. Direct
   `EnumType` field on the `Advertisement` entity — Spring Data JDBC maps it to `VARCHAR` natively
   (same as `User.role`), no custom converter.
3. `AdvertisementInfoDto`/`SaveDto`/`FilterDto`/`SnapshotDto` each gained a `adKind` /
   `adKinds` (filter, `Set<AdKind>`) field, mirroring the existing field shapes;
   `SnapshotDto.diff()`/`allFields()` updated the same way as every other field; `diff()` compares
   `adKind` through the shared `field()`/`diffField()` helpers like `title`/`description`, and
   the null case it guards is a historical snapshot recorded before this column existed. The
   field displays after City on the card, the edit form and the view overlay.
4. **UI: `RadioButtonGroup<AdKind>` — first use of this Vaadin component in the codebase**
   (confirmed via grep before use), chosen over `ComboBox`/`MultiSelectComboBox` because this field
   is mandatory, always-visible, and has exactly one value from a small fixed set — the "pick
   exactly one, always shown" shape neither existing pattern fits. Filter uses
   `MultiSelectComboBox<AdKind>` (mirrors `categoryIds`'s shape — filtering can match any of
   several types at once).
5. **Binder default-value hazard, caught by reasoning about `readInitialValues()` before writing
   the code, not discovered by a failing test:** calling `.setValue(AdKind.OFFER)` directly on
   the widget in `activate()` would be silently overwritten the moment `binder.readInitialValues()`
   reads the (null) DTO value back into the field. Fixed by setting the default on
   `AdvertisementEditDto` itself (`.builder().adKind(AdKind.OFFER).build()`) for CREATE
   mode, not on the widget.
6. **Activity diff localization, the one real bug this feature's own Playwright run surfaced:**
   `AdvertisementSnapshotDto.diff()` stores the raw enum name (`"OFFER"`, `"PRODUCT"`) as the
   `FieldChange` value — correct for a stable, diffable representation, but wrong to show a user
   directly. `AdvertisementAuditEnrichService` gained `resolveAdKind()`, mirroring
   `resolveCategories()`/`resolveCity()`'s shape but *not* reusing their shared `resolveField()`
   helper: those two manufacture a synthetic entry whenever the field currently has a value, even
   if `diff()` didn't include one for that specific update (deliberate, since category/city are
   optional — showing them gives full current-classification context). Listing type is *never*
   absent, so the same manufacture-if-missing behavior would inject a "Listing type: Offer" line
   into every single activity/timeline row regardless of what actually changed. `resolveAdKind()`
   instead only relabels an entry `diff()`/`allFields()` already produced (via
   `ChangeEntry.replaceIfField()` directly), leaving the list untouched — same size, same reference
   identity — when no such entry exists.
7. Playwright: extended existing tests rather than adding new spec files, per established
   convention — `adKind`/`adKindToSet` params added to
   `runCreateAdvertisementFlow`/`runEditAdvertisementFlow` (spec 05), a listing-type filter folded
   into spec 06's existing seed/filter test, `selectAdKind()` and the AdKind assertions added to
   `advertisement.flow.js`; those assertions use the shared `assertCardHasText`/`assertOverlayHasText`
   helpers in `playwright/e2e/_helpers.js`, while `assertCardHasCity`/`assertViewOverlayHasCity`
   stay defined in `playwright/e2e/_flows/city.flow.js`.

**Consequences:**
- **Playwright selector collision, caught by reasoning about existing selector scope before
  running any test:** adding a second `MultiSelectComboBox` (listing type) to
  `AdvertisementQueryBlock` would silently break `fillCategory()`'s pre-existing bare-tag-name
  selector. Fixed proactively with `data-testid` on both combos.
- **Second, related bug the Playwright run itself did surface:** `data-testid` scoping the *input*
  wasn't enough — `fillCategory()`/`fillAdKind()` also waited on a bare
  `vaadin-multi-select-combo-box-overlay` locator's `.first()` for visibility. Once a second
  multi-select combo exists on the same page, its own (by-then-hidden, from an earlier use)
  overlay element can still be the one `.first()` resolves to, so the wait never sees the *actual*
  newly-opened overlay become visible. Fixed by waiting on the specific combo element's own
  `opened` property via `page.waitForFunction()` instead of any shared overlay-tag locator.
- **Third bug the Playwright run surfaced:** the default-listing-type assertion
  (`adKind || 'Offer'`) hardcoded the English label regardless of the logged-in test user's
  UI locale — failed for `userUk` (real per-account persisted Ukrainian locale, switched earlier in
  the suite) whose card correctly rendered "Пропозиція". Fixed with a `locale` param +
  `DEFAULT_AD_KIND_LABEL` map in `advertisement.flow.js`. Note this is distinct from
  `maxUk`/`maxEn` in spec 04's boundary tests — those names describe the *ad content's* language
  only; neither account's UI locale is ever actually switched in that describe block, so both
  correctly assert the English default.
- **Fourth bug (test-only, not production): spec 06's exact per-type filter count.** Unlike
  category/city (optional — a pre-existing test ad with no category/city never pollutes an
  exact-match filter count), every advertisement always has *some* listing type, so non-seed ads
  left behind by earlier specs always land in one of the three buckets and inflate whichever count
  is checked. Fixed by asserting `>= SEED_COUNT / AD_KINDS.length` (same `getTotalCount()` +
  `toBeGreaterThanOrEqual` idiom `verifyDateRangeFilters()` already used for this exact class of
  problem) instead of an exact match.
- Verified: unit-tests 77/77 (including two new `AdvertisementEnrichServiceTest` cases pinning the
  localize-only-if-present behavior above), integration-tests unaffected (schema/repository change
  only — `AdvertisementRepositoryTest`'s shared `save()` fixture needed `.adKind(OFFER)` added
  to satisfy the new `NOT NULL` column), Playwright `e2e --full --ux` 50/50.

**History:**
- 2026-07-27: was `ListingType`/`listing_type` shown right after Description; now `AdKind`/`ad_kind` shown after City; reason: `ListingType listingType` read as an awkward stutter and the name did not convey the concept well

---

## ADR-067: Activity/restore moved from an "Activity" tab to a stacked nested overlay

**Status:** Accepted

**Changed:** 2026-07-29

**Verified:** 2026-11-15

**Context:** Every entity overlay paired its one content tab with an "Activity" tab showing snapshot
history with per-row Restore. While planning a unified "My Account" overlay (3 content tabs
spanning 2 backing entities) for provider profiles, this 1-tab-content + 1-tab-activity pairing
was found not to generalize — naively extending it would mean either 6 tabs or awkward asymmetric
pairing.

**Decision:** History/restore does not live in a tab. It is one shared, generic overlay,
`EntityActivityOverlay` (`ui/views/components/audit/`, `@SpringComponent @UIScope`, registered once in
`HeaderBar` since it must be reachable regardless of which routed View is showing), that visually
stacks on top of the already-open form overlay — the form is never closed underneath, just covered.
Every `*FormOverlayModeHandler` calls `layout.setContent(...)` unconditionally and adds a history
icon button (`.{domain}-history-button`) to `headerActions`, guarded by the same
`auditPortFactory.findIfAvailable()` + `canOperate`/`!isCreateMode` condition. `AbstractFormOverlayModeHandler`
has no tab machinery. The overlay is parameterized through a `Parameters` builder (`entityRef`,
`userId`, `canOperate`, `parentSteps`, `parentFormLabel`, `currentLabelKey`, `onRestoreRequested`).

**X always means "go back to whatever screen opened this overlay" — not "exit to Home".** The
nested history overlay's X (and ESC) closes only the nested overlay (`closeToParent()` →
`closeNested()`), revealing the form overlay beneath. Restoring a snapshot closes back to that form
too, since the point of restoring is to review and save it there.

**The breadcrumb is a growing stack, never a fixed back-link.** Going deeper never rewrites
existing segments, only appends one:
- List→View: `List(link) > View(current)`.
- List→View→Edit: `List(link) > View(link) > Edit(current)`.
- List→Edit (direct, no View): `List(link) > Edit(current)` — the View segment never appears.
- ...→Edit→History: the form's own current-page label becomes a link too, and the history label
  becomes the new current — extending the same chain, not recomputing it.

`BreadcrumbStep(String label, Runnable onClick)` (`ui/views/components/overlay/`) carries an
already-resolved label (so it also fits dynamic labels such as a user name).
`AbstractEntityOverlay.buildBreadcrumbSteps()` returns the list-tab step (`closeToList`) plus, when
`isEditMode() && enteredFromView()`, a "View" step (`OVERLAY_BREADCRUMB_VIEW`, action `handleCancel`);
`buildBreadcrumbLinks(steps)` renders steps as links. Each overlay's `switchTo()` calls
`layout.setBreadcrumbLinks(buildBreadcrumbLinks(steps))`; `launchSession()` creates the layout with an
empty link list, so an overlay that skips this call loses its breadcrumb. View mode's
breadcrumb-current text is `OVERLAY_BREADCRUMB_VIEW`, so every mode always has a non-empty label.
`OverlayLayout.setBreadcrumbLinks(List<Component>)` renders the chain with the `›` separator only
*between* links, and `.overlay__breadcrumb-back-slot` is a flex container with the same `gap: 4px`
as its parent so every segment gap is uniform.

The form handler's `Parameters.breadcrumbSteps` carries the calling overlay's own
`buildBreadcrumbSteps()` output into `EntityActivityOverlay.Parameters.parentSteps`; `parentFormLabel`
is the form's own current-page label. `openFor()` renders every parent step as a link
(`.entity-activity-breadcrumb-step`) whose click runs `closeNested()` and then the step's own
`onClick()` — so the list step closes all the way out in one click regardless of chain length, and
the View step reverts the underlying Edit overlay to View — then appends one link for
`parentFormLabel` (`.entity-activity-breadcrumb-parent`, action `closeNested()` alone). The current
label is `currentLabelKey`, the domain's `*_ACTIVITY_BUTTON` key.

**`BaseOverlay.openNested()` / `closeNested()`.** `open()`/`closeToList()` couple CSS-class
visibility toggling with **page-level** scroll-lock + focus-trap JS and a `ui`-level ESC `Shortcuts`
registration; stacking a second `BaseOverlay` and calling them would let the inner overlay's close
release the page scroll lock the outer overlay still needs, and both overlays would react to
Escape. `openNested()`/`closeNested()` toggle only the `overlay--visible` class and the overlay's
own ESC listener, skipping the `document.body` scroll/focus-trap JS (owned solely by whichever
overlay opened first via `open()`). CSS: `.entity-activity-overlay.overlay--visible { z-index: 101; }`
— one higher than the shared `.base-overlay`'s `z-index: 100` — so the nested overlay reliably
paints above the form rather than relying on DOM insertion order.

**`EntityActivityOverlay` is a plain `BaseOverlay`, not an `AbstractEntityOverlay`** — the latter
carries Save/Discard/`OverlaySession`/form-handler machinery this read-only history panel does not
need; it needs only the breadcrumb + layout + close-button shell every overlay shares via
`EntityOverlaySupport`.

**Consequences:**
- The `*_ACTIVITY_TAB`/`*_TAB_ACTIVITY` i18n keys became `*_ACTIVITY_BUTTON` (they label an icon
  button and the nested overlay's breadcrumb-current text, not a tab); the `*_OVERLAY_TAB_EDIT`
  keys and the tab-pane wrapper CSS rules are gone.
- Playwright uses the shared `_flows/entity-activity.flow.js` helpers (`openEntityActivity`,
  `closeEntityActivity(page, via)` with `'parent'`/`'x'`/`'outer'`, `restoreFromEntityActivity`);
  `closeEntityActivity` is deliberately idempotent (no-op when the overlay is not open), since many
  verification helpers must leave it closed regardless of what the calling test does next.
- A rename of a shared CSS contract needs an explicit search for stale class references; a CSS
  class typo does not fail a build.
- The per-subclass `buildBreadcrumbSteps()` overrides collapsed into the two overridable
  predicates `isEditMode()` / `enteredFromView()` plus the shared base method; a generic
  `OverlaySession`/`Mode` type removing those overrides was considered and rejected.

**History:**
- 2026-07-28: was X on the history overlay closing all the way to Home, with a trailing `›` after every link and uneven segment spacing; now X returns to the opening screen, separators sit only between links and the link slot uses a uniform gap
- 2026-07-28: was a Settings-only `SettingsActivityOverlay` with Home / Settings / Activity labels and tab machinery still in the other domains; now one shared `EntityActivityOverlay` for every domain, with the tab machinery deleted
- 2026-07-28: was the outer breadcrumb link wired to the form handler's `onCancel` (which reverts to View, not the list); now an unconditional close to the list, itself replaced by `parentSteps` on 2026-07-29
- 2026-07-28: was one fixed list link on the Edit overlay's breadcrumb; now a "View" link appears when the session was entered via View
- 2026-07-29: was a fixed two-segment chain (`outerLabelKey`/`parentLabelKey`/`onCloseToOuter`) on the history overlay and a hardcoded View link on Edit; now a growing `BreadcrumbStep` stack passed as `parentSteps`, with the View step built in the shared base class

---

## ADR-068: `findById()` locale fix + `AdvertisementEnrichmentService` extraction

**Status:** Accepted — two later changes moved past what's described below: `AdvertisementPort
.findById()`'s `Locale` parameter was subsequently removed again (category/city enrichment moved
to read-time display composition in `marketplace-orchestrator`, which resolves locale itself); and
`AdvertisementEnrichmentService` was renamed/relocated to `marketplace-orchestrator`'s
`AdvertisementDisplayEnrichmentService` (see ADR-073). This entry's own reasoning for extracting
enrichment out of `AdvertisementService` still holds — only the exact signature/location changed.

**Applied:** 1

**Context:** `/deep-review full` (2026-07-29) found
`AdvertisementService.findById()` hardcoded `Locale.ENGLISH` for category/city enrichment, while
`getFiltered()` (the list view's path) correctly used the caller's real locale. The only UI path
that actually surfaces this to a user is `AdvertisementsView.openPendingDeepLinkIfAny()` — opening
`/ads/:id` directly (e.g. a shared link) — since a normal card click passes the already
list-enriched DTO straight into the view overlay without re-fetching by id.

**Decision:** `AdvertisementPort.findById()` / `AdvertisementPortImpl` / `AdvertisementService
.findById()` all take a `Locale` parameter now. `OgMetaRequestListener` and
`AdvertisementSaveService` (2 call sites, audit-snapshot building) pass `Locale.ENGLISH` explicitly
— no user session exists at OG-meta-injection time, and snapshots only need title/description/
adKind, not category names — matching `SitemapController`'s existing convention.
`AdvertisementsView.openPendingDeepLinkIfAny()` (the actual bug site) and
`AdvertisementFormOverlayModeHandler` (2 call sites) pass `localeProvider.getCurrentLocale()`.

Alongside the fix, `AdvertisementService`'s `enrichWith*`/`apply*Data` methods (category/city,
actor, media — 9 methods) were extracted into a new `AdvertisementEnrichmentService` bean in the
same package, mirroring the precedent of `AttachmentSnapshotService` being split out of
`AttachmentService`. `AdvertisementService` keeps query/filter, CRUD, and HTML-sanitization
concerns; `AdvertisementEnrichmentService` owns both the bulk (`getFiltered()`) and single-item
(`findById()`) enrichment shapes, with each single-item method querying its port directly
(`TaxonPort.getForEntity()`, `UserPort.findById()`) rather than wrapping the DTO in a
`List.of(dto)` to reuse the bulk method and unwrapping via `.getFirst()` — except media, where
`AttachmentPort` has no single-entity `getMediaSummary()` (removed as dead API surface,
see `.claude/rules/attachment-spring-boot-starter.md`), so `enrichWithMedia()` calls the bulk `getMediaSummaries()` with
`Set.of(ad.getId())` instead.

Renamed in the same pass for clarity (no remaining references to the old names):
- `AdvertisementService.enrichWithTaxons()`/`resolveTaxonFilter()` →
  `enrichWithCategoriesAndCity()`/`resolveCategoryAndCityFilter()` — the old names said "Taxon"
  (the DB/port-level umbrella term covering both `CATEGORY` and `CITY` `TaxonType` values) when the
  methods actually always handle category and city together; the new names say what's enriched.
- marketplace-app's existing `AdvertisementEnrichService` (audit-diff category-name resolution for
  Timeline/Activity tabs) → `AdvertisementAuditEnrichService`, to avoid confusion with the new
  starter-side `AdvertisementEnrichmentService` — near-identical names in different packages
  otherwise.

New `.claude/rules.md` convention adopted in the same pass: **Service Class Section Headers** — a
one-line `// ── Section Name ──...` comment above the first method of each logically distinct
block in a service class with 2+ concerns (e.g. `AdvertisementService`'s Query & filter / CRUD /
HTML sanitization; `AdvertisementEnrichmentService`'s Category & city / Actor / Media).

**Consequence:** `AdvertisementInfoDto`'s locale-dependent fields (`categoryNames`, `cityName`) are
now correct for `findById()` callers, matching `getFiltered()`. Any future split of a growing
`*Service` (flagged for `AttachmentService`) now has this as a second
concrete precedent alongside `AttachmentSnapshotService`.

## ADR-070: F-04 — `locale`/`settings` split out of `user_information` into `user_preferences`

**Status:** Accepted

**Applied:** 1

**Changed:** 2026-12-03

**Verified:** 2026-12-03

**Context:** F-04 (provider profiles) originally planned to merge `locale`/
`settings` together with the new provider-facing fields into one `actor_profile` table/module.
Discussed with the user before implementation: the provider-facing half behaves like a public
catalog entity (OG/sitemap, categories, portfolio, future reviews) — closer in shape to
`Advertisement` than to `User` — while `locale`/`settings` are private, auth-adjacent preferences
with no such need for independent module toggling. Decision: 3 tables, 2 modules, not 1-and-1.
This ADR covers only the first slice — preferences split out of `user_information`,
still inside `user-spring-boot-starter`. The provider-facing half (new `provider-profile-spring-
boot-starter` module) is tracked separately in the backlog.

**Decision:**
- New `user_preferences` table (same module, second entity/repository — mirrors the existing
  `UserProfileUpdate`-on-`user_information` precedent) holds `locale` and `settings` (JSONB),
  keyed by `actor_id` (`BIGINT UNIQUE`, **no FK** — matches this codebase's existing no-FK
  actor-reference-column convention, e.g. `advertisement.created_by`, ADR-034 — even though this
  table lives in the same module as `user_information`; deliberate, not an oversight).
- Schema written "from scratch," not migrated: the app is pre-production, so `01-user-schema.xml`
  (which already carries `<validCheckSum>ANY</validCheckSum>`, this repo's established pattern for
  editing changeset 01 in place pre-launch) was edited directly — `locale`/`settings` columns
  removed from `user_information`'s `createTable`, a new changeSet added in the same file for
  `user_preferences`. No data-migration changeset, no backfill for pre-existing rows.
- `UserPreferencesRepository` (replaces `UserSettingsRepository`) owns both concerns since they
  share one table row: `insertDefault()` (called from `UserService.register()`, same transaction
  as the `user_information` insert — every actor gets a preferences row eagerly, same as before),
  `findLocaleByActorId`, `updateLocale`, `deleteByActorId`
  (called from `UserService.purge()`, the retention purge's per-id delete — no FK/cascade, so this call is the only
  thing preventing an orphaned row on hard-delete), `loadSettings`/`saveSettings` (unchanged
  JSONB-embedded-version optimistic lock, ADR-044 — this batch relocates the table, it does not
  change locking semantics).
- `User.toDto()` (ADR-069) stays zero-arg — the entity no longer carries `locale` at all and
  `UserDto` carries none; the one place that reads the locale is the single-actor
  `UserPreferencesRepository.findLocaleByActorId` lookup.
  The principal carries no locale; the saved language is read by actor id through
  `UserPreferencesRepository.findLocaleByActorId`.
- `UserPort`'s external contract (`updateLocale`, `loadSettings`/`saveSettings`)
  is unchanged — marketplace-app (`VaadinLocaleProvider`, `LocaleSelectorComponent`) needed zero
  changes.

**Bugs found and fixed during `/code-review`'s 8-angle pass, before this landed:**
- `UserPreferencesRepository.updateLocale()` did a blind UPDATE with no rows-affected check —
  silently no-oped (no error, no persisted change) for any actor without a `user_preferences` row.
  Now throws `IllegalStateException` on 0 rows affected.
- The retention purge's hard delete removed the `user_information` row but left the
  `user_preferences` row permanently orphaned (no FK/cascade, since this table is deliberately
  FK-less) — a genuine storage leak on every scheduled retention run. Now calls
  `preferencesRepository.deleteByActorId()` first.
- `findLocalesByActorIds`'s row mapper (a bulk method since removed) used `Map.entry(k, v)`, which throws `NullPointerException`
  on a null value (Java stdlib behavior) — `locale` is null until a user sets one, so this NPE'd on
  every freshly-registered actor. Fixed by accumulating into a plain `HashMap` instead (a second,
  related NPE from `Collectors.toMap()` — which *also* rejects null values internally — surfaced
  once the first was fixed, from the same root cause).
- `UserTestFixtures.createTestUser()` (the shared FK-fixture used by every other domain's
  `*RepositoryTest`) never created a matching `user_preferences` row, unlike real registration —
  latent for now (nothing currently reads locale/settings off a fixture-created actor) but a
  landmine for future tests. Added `UserTestFixtures.createTestUserWithPreferences()` as an
  additive overload; existing callers untouched.
- Test coverage for the Liquibase column default's exact JSON shape (no `schemaVersion` key) was
  dropped when `UserSettingsRepositoryTest` was renamed to `UserPreferencesRepositoryTest` — every
  new test created its row via `insertDefault()` (full Jackson serialization, always includes
  `schemaVersion`), never exercising the raw-SQL-default shape. Restored as
  `loadSettings_legacyRowWithNoSchemaVersionKey_stillLoadsCorrectly`.

**Consequence:** `user_information` now holds only auth data (email, password hash, role, name).
Provider-profile work attaches to its own table/module, never to this one.

**History:**
- 2026-11-15: was a bulk `findLocalesByActorIds`, `User.toDto(String locale)` and `UserService` helpers `toDto(User)`/`enrichWithLocale`, with the retention purge in `UserService.cleanup()`; now only `findLocaleByActorId`, a zero-arg `User.toDto()`, no composition helpers, and the per-id delete in `UserService.purge()`; reason: `UserDto` no longer carries `locale`
- 2026-12-03: was a `locale` component of `UserPrincipal`; now read by actor id; reason: the principal is the id alone.

## ADR-071: `UserDto.locale` removed, `UserProfileUpdate` renamed, `UserPort` split

**Status:** Accepted

**Applied:** 1

**Changed:** 2026-12-03

**Verified:** 2026-12-03

**Also affects:** user-spring-boot-starter

**Context:** Reviewing the first slice's diff, the user flagged that `UserDto` still carried `locale`
after the `user_information`/`user_preferences` table split — forcing every `UserDto` construction
(`getFiltered`/`getFilteredByOffset`/`findByIds`/`findDtoByEmail`, used by the Users grid,
`AdvertisementEnrichmentService`'s actor-name enrichment, `UserActorNameService`'s audit-actor
resolution) to pay for a `user_preferences` lookup that only one real consumer
(`VaadinLocaleProvider`, resolving the current session's UI locale) ever reads. The same session
also flagged `UserProfileUpdate`'s name as misleading (reads as "the profile," about to collide
with F-04's incoming Provider Profile concept) and `UserPort`'s 19-method surface as too wide —
grep against every real consumer confirmed most inject only one of 4 clusters (query / account
mutation / authorization / preferences). See `platform-commons/DECISIONS.md` ADR-026 for the
starter-module-level rationale for the port split itself.

**Decision:**
- `UserDto` (platform-commons) loses `locale`. The current user's saved locale is read by actor id through
  `AuthContextService.getCurrentUserLocale()` and remembered for one request; the principal carries no locale.
  `VaadinLocaleProvider` reads it there. `User.toDto()` is a plain no-arg method;
  `UserService`'s `enrichWithLocale()`/private `toDto(User)` composition helpers (added in the first slice)
  are deleted entirely — `getFiltered`/`getFilteredByOffset`/`findById`/`findDtoByEmail`/`findByIds`
  all use a plain `User::toDto` method reference, touching `user_preferences` not at all.
  `UserPreferencesRepository.findLocalesByActorIds()` (the bulk lookup added in the first slice) is deleted as
  dead code; the single-actor lookup `findLocaleByActorId` is the only locale read.
- `UserProfileUpdate` → `UserEditableFields` (`user-spring-boot-starter` only — internal rename,
  `UserProfileDto`, the platform-commons DTO, is unchanged). `UserProfileCrudRepository` →
  `UserEditableFieldsCrudRepository`.
- `UserPort` split into 4 platform-commons interfaces — see ADR-026 for the full rationale and the
  per-port method list. `UserSettingsService` renamed to `UserPreferencesService`, gained
  `updateLocale()`/`findLocale()` (both thin delegations to `UserPreferencesRepository`, matching
  its existing `load()`/`save()` shape) — `UserPreferencesPortImpl` calls this service directly,
  never through `UserService`, closing the "middleman doing nothing" gap `UserService.updateLocale()`
  had before this batch (it forwarded to `UserPreferencesRepository` with zero added logic).
  Every real consumer (`AccessEvaluator`, `UserDeleteService`, `UserPickerField`, `UserView`,
  `SettingsFormModeHandler`, `SettingsPaginationService`, `LocaleSelectorComponent`, `SignUpDialog`,
  `UserFormOverlayModeHandler`, `AdvertisementEnrichmentService`, `UserActorNameService`,
  `AuditDomainHookImpl`, plus their test files) repointed to inject only the port(s) it actually
  calls, verified against the live codebase via grep before editing, not assumed.

**Found and fixed during `/code-review`'s 8-angle pass:** Two of the three new port-impl classes (`UserAccountPortImpl`, `UserPreferencesPortImpl`)
initially omitted the class-level `@Transactional(readOnly = true)` the pre-split `UserPortImpl`
and every other established `*PortImpl` in this codebase carries — added for consistency. A stale
`{@link UserPort}` Javadoc reference survived in `AccessEvaluatorTest` after its field was renamed
to `UserAuthorizationPort` — corrected.

**Consequence:** `UserDto` is now a pure identity/auth view — no field on it exists for the benefit
of exactly one consumer. Any future addition to `UserDto` should clear the same bar: is this read
by more than the one place asking for it, or does it belong behind a narrower lookup instead.

**History:**
- 2026-12-03: was the session locale read from `AuthenticatedPrincipal.locale()` without a database call; now read by actor id, once per request; reason: the principal is the id alone.

## ADR-073: `AdvertisementSaveService`/`UserDeleteService` move to `marketplace-orchestrator`; `AdvertisementAuditEnrichService` stays
**Status:** Accepted — the "`AdvertisementAuditEnrichService` stays in `marketplace-app`" call below
was itself reversed shortly after, see `marketplace-orchestrator/DECISIONS.md` ADR-005: its two
real UI-shell touchpoints (current locale, an `AdKind` label) turned out to be single-value lookups
rather than the HTML-diff formatting itself, so both moved behind the `UiLocaleHook`/
`UiLabelHook` forwarder-SPI pair and `AdvertisementAuditEnrichService` now lives in
`marketplace-orchestrator` too, not `marketplace-app`.

**Changed:** 2026-11-15

**Verified:** 2026-11-15

**Context:** `AdvertisementSaveService` and `UserDeleteService` lived in `marketplace-app` but
performed cross-domain application-level orchestration (multi-Port composition for one atomic use
case) — exactly the concern a new `marketplace-orchestrator` module was extracted to own. See
`marketplace-orchestrator/DECISIONS.md` ADR-001 for the full extraction rationale.

**Decision:** Both classes moved to `org.ost.orchestrator.services` (the module's flat services
package — not a per-domain sub-package), unchanged in behavior. `AdvertisementAuditEnrichService`
(audit-diff display-string resolution for the Timeline/Activity tabs) was evaluated for the same
move and rejected at the time: it field-injected `LocaleProvider`/`I18nService`
(`marketplace-app/services/i18n`), an application-shell/UI-formatting concern this repo's
Architecture Guidelines explicitly keep in `marketplace-app`, not the orchestrator. It stayed here,
simplified to depend on `marketplace-orchestrator`'s `TaxonLookupService` collaborator instead of
its own `ComponentFactory<TaxonPort>` field — see the Status line above for how this was later
reversed.

**Consequences:** `AdvertisementFormOverlayModeHandler`/`AdvertisementCardView`/`AdvertisementsView`
now inject `AdvertisementSaveService`/`AdvertisementDisplayEnrichmentService` from
`org.ost.orchestrator.*` instead of composing `AdvertisementPort`/`TaxonPort`/`UserPort`/
`AttachmentPort` directly for display data — `AdvertisementPort.getFiltered()`/`findById()` now
return raw (unenriched) data; the calling UI code enriches explicitly via the orchestrator service.
`UserView` injects `UserDeleteService` from the same new package. The retention purge
(`UserCleanupService`, with `UserPurgeEligibilityService`, in `marketplace-orchestrator`) gained a `ProviderProfilePort.findOwnerIds()` purge-guard check
alongside its existing `AdvertisementPort` one — found while designing `UserDeleteService`'s target
shape, not previously wired despite `.claude/rules/provider-profile-spring-boot-starter.md` documenting
the intent.

**History:**
- 2026-11-15: was the `ProviderProfilePort.findOwnerIds()` purge guard in `UserService.cleanup()` of `user-spring-boot-starter`; now in `UserCleanupService` and `UserPurgeEligibilityService` in `marketplace-orchestrator`

---

## ADR-074: `SettingsOverlay`/`UserOverlay` unified into `AccountOverlay`; Provider Profile gains a View/Edit split

**Status:** Accepted

**Verified:** 2026-11-16

**Applied:** 1

**Context:** ADR-067 anticipated this batch as "the future Account overlay" while designing the
stacked-history-overlay mechanism it now reuses. Separately, once Name/Settings/Provider Profile
sections were planned to live side by side in one overlay, an inconsistency became visible: only
Settings had its own Activity/history entry point, and only the Name section had a View/Edit mode
split — Settings and the then-new Provider Profile section opened directly into an editable form
with no read-only view first.

**Decision:** `SettingsOverlay` and `UserOverlay` are replaced by one `AccountOverlay`, opened from
both the header (self-service) and the Users grid (an administrator editing another user), with
three tabs: Name, Settings, Provider Profile. Provider Profile gains the same View/Edit split
Advertisement/Taxon/City already have (`ProviderProfileViewModeHandler`/
`ProviderProfileFormOverlayModeHandler`), so all three tabs — and every other domain overlay in the
app — now follow the same View-first, Edit-on-request shape. History/restore for each tab reuses
ADR-067's shared `EntityActivityOverlay` stacked-overlay mechanism, opened via a
`.{domain}-history-button` icon button rather than a tab.

`AccountNameFormModeHandler` gained a defensive `AccessEvaluator.canEditUserAccount()` re-check
inside `activate()` — the Users grid's Edit action reaches a form handler directly, bypassing the
View mode's own Edit-button gate (which only blocks navigating *into* Edit, not the form's own
field/button state once already there). `SettingsFormModeHandler` has no View mode to gate at all
and re-checks `AccessEvaluator.isStrictOwner()` instead, since page-size settings are personal and
the service refuses every other actor; the restore of a past revision follows the same rule.

**Consequences:** the old `UserFormOverlayModeHandler`/`UserViewOverlayModeHandler` classes are
gone, replaced by `AccountNameFormModeHandler`/`AccountNameViewModeHandler`. Landed in the same
session as ADR-030 (`platform-commons/DECISIONS.md`), which moved provider-profile write ownership
to `marketplace-orchestrator` and fixed the `targetUserId`/`actingUserId` conflation this batch's
admin-edits-another-user path surfaced during manual testing. Playwright gained
`04-provider-profile-flow.spec.js` (create/edit provider profile, moderator read-only view, admin
editing another user's profile end-to-end); spec files 04-07 renumbered to 05-08 to make room.

---

## ADR-075: Providers public catalog — OG/sitemap/deep-link pattern applied to a second domain, view-only catalog overlay

**Status:** Accepted

**Also affects:** provider-profile-spring-boot-starter, marketplace-orchestrator

**Context:** `provider-profile-spring-boot-starter`/`ProviderProfilePort` (ADR-027) and the
self-service `AccountOverlay` Provider Profile tab (ADR-074) already let an actor create/edit their
own provider profile, but nothing surfaced a profile outside its owner's own account — no public
listing, no shareable link with a rich preview, no search-engine visibility. ADR-059 already
established the public-catalog/OG-meta/sitemap/deep-link pattern for the Advertisement domain; this
batch is that same pattern applied to Provider Profile, not a new design.

**Decision:**
- New `ui/views/main/tabs/providers/` package mirrors the Advertisement domain's own public-facing
  structure field-for-field: `ProvidersView` (catalog listing, mirrors `AdvertisementsView` minus
  the add-button/keyboard-shortcut/refresh-polling machinery, since creation only ever happens via
  `AccountOverlay`), `ProviderProfileCardView` (catalog card, text-only — kind badge, `about`
  excerpt, city/category info lines — no photo, since `ProviderProfileDto` carries no media field
  and portfolio support is out of scope), `query/ProviderProfileFilterMeta`/`SortMeta`/
  `QueryBlock`/`QueryConfig` (mirrors the Advertisement query-layer trio, using the already-existing
  `ProviderProfileFilterDto`'s `kinds`/`categoryIds`/`cityTaxonId` fields — no new filter fields
  added, no title/date-range rows since that DTO has none of those).
- `ProviderProfileCatalogOverlay` extends `BaseOverlay` directly, **not**
  `AbstractEntityOverlay<H>` — a deliberate deviation from `AdvertisementOverlay`'s shape. This
  catalog overlay is view-only and never enters an edit mode: editing a provider profile already
  has its own dedicated, self-service path (`AccountOverlay`'s Provider Profile tab). Forcing it
  through `AbstractEntityOverlay`'s form-handler-typed generic bound would mean carrying unused
  `saveConfig()`/`proceed()`/`afterDiscard()` overrides and a phantom form-handler type for a mode
  that structurally cannot exist here. Consequently `ProviderProfileCatalogViewModeHandler` has no
  Edit button and no history button — history/restore has only ever been a form/edit-mode concern
  in this codebase (see `.claude/rules.md`'s Form Handler Pattern), and a view-only overlay
  correctly has nothing to attach it to.
- New `ProviderProfileReadService` (`marketplace-orchestrator`) mirrors `AdvertisementReadService`
  — wraps `ComponentFactory<ProviderProfilePort>`'s `getFiltered`/`count`/`findById`/`isAvailable`,
  since the existing `ProviderProfileSaveService` only exposed the write/single-lookup methods a
  self-service form needs, not the paginated listing a public catalog needs.
- `OgMetaRequestListener` gains a `PROVIDER_PATH = Pattern.compile("^/providers/(\\d+)$")`
  alongside `AD_PATH`, injects `ProviderProfileReadService`, and reuses the existing
  `og:title`/`og:description`/`og:url`/JSON-LD shape. `og:type` is `"profile"` (not `"product"`,
  which stays Advertisement-only) and the JSON-LD `@type` is `"ProfilePage"` — a provider profile
  represents a person/business entity page, not a purchasable listing; `"profile"` is the closest
  standard Open Graph type for that shape. Injection is skipped entirely when no profile is found
  for the id (same early-return shape as the advertisement path).
- The sitemap builder gains a parallel `allProviderProfiles()` page-walk (same
  `Stream.iterate`+`takeWhile`+`flatMap` shape as `allAdvertisements()`) appended to the same
  `/sitemap.xml` response, and `AppLinkService` gains `providerProfileUrl(Long id)` mirroring
  `advertisementUrl()` (see ADR-076 for where the sitemap builder itself ended up living).
- `ProviderProfileDeepLinkView` (`@Route("providers")`) mirrors `AdvertisementDeepLinkView`'s
  session-attribute pending-deep-link pattern, but takes `HasUrlParameter<String>` rather than
  `<Long>` — the optional slug in `/providers/42-ivan-plytochnyk` needs the leading numeric id
  parsed out of the path segment manually (`AdvertisementDeepLinkView` has no slug support at all
  today, so there was no existing `Long`-based precedent to copy for this part).
- Delete button added in two places, both calling the existing `ProviderProfileSaveService.delete()`
  (already wired end-to-end, only missing a UI trigger): `ProviderProfileCatalogViewModeHandler`
  (public catalog) and `ProviderProfileViewModeHandler` (`AccountOverlay`'s own tab) — both visible
  only under `AccessEvaluator.canEditUserAccount()`. The shared confirm-dialog-plus-delete-call
  logic is factored into one `ProviderProfileDeleteUtil.confirmAndDelete()` static helper
  (`ui/views/utils`-style, reused by both call sites) rather than duplicated, found and fixed during
  this batch's own `/deep-review` pass.
- `MainView`'s new Providers tab is gated on `providerProfileReadService.isAvailable()`, matching
  the existing Reference Data tab's `taxonCatalogService.isAvailable()` gate for the same kind of
  optional-starter (`provider-profile-spring-boot-starter` is `<scope>runtime</scope>`) —
  found and fixed during this batch's own `/deep-review` pass; the tab would otherwise render
  permanently empty instead of disappearing if the starter is ever excluded from the classpath.

**Consequences:** Playwright's `04-provider-profile-flow.spec.js` gained public-catalog coverage
(anonymous browsing/filtering by kind/category/city, deep-link navigation + sitemap.xml + crawler
meta tags, delete-from-catalog, `SUPPORT`-kind disabled-not-removed for a non-privileged actor
already holding that kind) alongside its existing `AccountOverlay` tab coverage — no new spec file,
per this repo's "extend before adding a new one" Playwright convention. This closes the last open
batch of provider-profile work (public Providers catalog). The `SitemapController`/browser-History
mechanics this ADR describes were both revised shortly after by ADR-076 — see that entry for the
current shape.

---

## ADR-076: `OverlayNavigationRegistry` fans out browser History to every deep-linkable overlay; `SitemapController` thins to a `marketplace-orchestrator` `SitemapService`

**Status:** Accepted

**Applied:** 1

**Changed:** 2026-12-20

**Verified:** 2026-11-15

**Context:** Verifying the Providers catalog against real running code (not just
the plan) surfaced two real bugs, both directly caused by the pattern ADR-059/ADR-075 established
for Advertisement being copied as-is for a second domain:
1. ADR-059's own "Known limitation, deliberately not addressed" already predicted this: Vaadin's
   `History.setHistoryStateChangeHandler(...)` is a single-handler slot, not an `addListener`-style
   multi-registration. `AdvertisementOverlay` and the new `ProviderProfileCatalogOverlay` were each
   calling it directly in their own `@PostConstruct`, so whichever overlay's bean initialized last
   silently owned the only working browser-back/forward handler — the other domain's deep link
   would open the overlay via `pushState` but back/forward navigation would go straight past it.
2. `SitemapController`'s single-entry, 15-minute Caffeine cache lived in `marketplace-app` and had
   no invalidation hook. A newly-added Playwright test for the provider-profile deep link
   (`04-provider-profile-flow.spec.js`, running before the advertisement spec) pre-warmed that
   cache with stale data, which the pre-existing advertisement sitemap test then observed as a
   silent regression — passing or failing depending on run order, not on the code under test.

**Decision:**
- New `ui/views/services/OverlayNavigationRegistry` (`@SpringComponent @UIScope`) registers itself
  as the *only* caller of `setHistoryStateChangeHandler` (once, in its own `@PostConstruct`) and
  fans every incoming `HistoryStateChangeEvent` out to a `List<History.HistoryStateChangeHandler>`
  built via `register(...)`. `AdvertisementOverlay` and `ProviderProfileCatalogOverlay` both now
  call `navigationRegistry.register(...)` instead of touching `UI.getCurrent().getPage().getHistory()`
  directly — this is the shared per-UI history dispatcher ADR-059 said the next domain would need,
  now built rather than deferred again for a third domain.
- `SitemapController` (`marketplace-rest-api`) is now a thin adapter over a new
  `marketplace-orchestrator` service, `SitemapService`, which builds the XML over
  `AdvertisementReadService` and `ProviderProfileReadService`, in the module that already owns
  cross-domain read composition. Its cache and its reset are described in ADR-059.

**Consequences:** Any future domain adding its own deep-linkable overlay registers into
`OverlayNavigationRegistry` instead of calling `setHistoryStateChangeHandler` directly; any future
domain needing sitemap entries adds its own page-walk method to `SitemapService`, adds its entity
type to the rule of the sitemap cache in `PublicContentCacheConfig` and calls `changed(EntityRef)`
from its save service.

**History:**
- 2026-12-20: was `SitemapService` holding its own cache with an `invalidate()` called by the save services; now a `PublicContentCache` reset through `PublicContentCacheInvalidator`; reason: one place for caching public content

---

## ADR-077: Provider Profile catalog gains real date-range filters, mirroring Advertisement's exact mechanism

**Status:** Accepted

**Context:** `ProviderProfileQueryBlock` attached its only sort control (`updatedAt`) to the Kind
filter row's own `filterRow(...)` call — a field the Kind row has no relationship to.
`ProviderProfileSortMeta.CREATED_AT` was defined but completely unreferenced. The real root cause
was not UI placement: `ProviderProfileFilterDto` had no date-range filter fields at all, unlike
`AdvertisementFilterDto`, which offers `createdAtStart/End`/`updatedAtStart/End` range filters
paired with sort. The sort icon was bolted onto an unrelated row as a workaround for a missing
filter capability, rather than the gap being closed. Separately, `provider-profile-card.css` had
the card's Share button (`.provider-profile-share`) sharing the same `opacity: 0` hover/focus-reveal
rule as Delete, diverging from Advertisement's own Share button, which is always visible — an
unintentional divergence from mirroring the Edit/Delete hover-reveal pattern, not a deliberate
choice.

**Decision:** `ProviderProfileFilterDto` gains `createdAtStart`/`createdAtEnd`/`updatedAtStart`/
`updatedAtEnd` fields plus the same `@ValidRange` annotations `AdvertisementFilterDto` carries,
field-for-field. `ProviderProfileRepository` gains 4 matching `SqlBoundFilter` date-range entries;
`ProviderProfileFilterMeta` gains 4 matching `FilterFieldMeta` constants. `ProviderProfileQueryBlock`
reverts the Kind row to the plain 3-arg `filterRow(...)` and adds Created/Updated rows using the
*existing* 4-arg `filterRow(...)` overload — the same one `AdvertisementQueryBlock` already uses —
with no new shared-infrastructure method. `provider-profile-card.css` drops `.provider-profile-share`
from the opacity/hover/focus-reveal selectors, leaving only `.provider-profile-delete` gated.

**Rejected alternatives:** A novel `QueryBlock<T>.sortOnlyRow()` method for a row with no filter
field was considered and rejected — it would have fixed the Kind-row attachment but left Providers
and Advertisement with two different sort/filter mechanisms, trading one asymmetry for another. The
chosen approach makes the two domains genuinely symmetric instead: same filter capability, same UI
mechanism, reusing existing infrastructure rather than inventing a new one-off shape for a single
domain.

**Consequences:** Providers become filterable/sortable by when they joined or were last active, the
same capability Advertisement already offered. Any future domain needing date-range filter/sort
follows this exact field-for-field pattern rather than a per-domain variant.

