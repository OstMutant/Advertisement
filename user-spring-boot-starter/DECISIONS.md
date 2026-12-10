# user-spring-boot-starter — Decisions (generated index)

This module has no `DECISIONS.md` of its own — decisions about it are recorded in
other modules' files and cross-listed here via their own `**Also affects:**` tag.
Do not hand-edit this file — add `**Also affects:** user-spring-boot-starter` to the real ADR in its
home file instead, then regenerate via `bash docs/architecture/scripts/generate-architecture-model.sh`.

- [ADR-001 (counter-spring-boot-starter)](../counter-spring-boot-starter/DECISIONS.md) — The limits count in the database when shared counters are switched on, in a module of their own
- [ADR-105 (marketplace-app)](../marketplace-app/DECISIONS.md) — The sign-in server lives inside the application and issues standard passes, so people, the REST API and assistants share one login and the issuer can be replaced
- [ADR-096 (marketplace-app)](../marketplace-app/DECISIONS.md) — The administrator is created once by the user changelog from a configured address and password hash, and registration always creates a plain user
- [ADR-095 (marketplace-app)](../marketplace-app/DECISIONS.md) — An invariant that a statement snapshot cannot protect is guarded by a transaction-scoped advisory lock taken before the statement that reads it
- [ADR-094 (marketplace-app)](../marketplace-app/DECISIONS.md) — User emails are stored and compared in lower case
- [ADR-071 (marketplace-app)](../marketplace-app/DECISIONS.md) — `UserDto.locale` removed, `UserProfileUpdate` renamed, `UserPort` split
- [ADR-026 (platform-commons)](../platform-commons/DECISIONS.md) — One starter, multiple `*Port` interfaces — `UserPort` split into 4
