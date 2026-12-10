# auth-spring-boot-starter — Decisions (generated index)

This module has no `DECISIONS.md` of its own — decisions about it are recorded in
other modules' files and cross-listed here via their own `**Also affects:**` tag.
Do not hand-edit this file — add `**Also affects:** auth-spring-boot-starter` to the real ADR in its
home file instead, then regenerate via `bash docs/architecture/scripts/generate-architecture-model.sh`.

- [ADR-001 (counter-spring-boot-starter)](../counter-spring-boot-starter/DECISIONS.md) — The limits count in the database when shared counters are switched on, in a module of their own
- [ADR-105 (marketplace-app)](../marketplace-app/DECISIONS.md) — The sign-in server lives inside the application and issues standard passes, so people, the REST API and assistants share one login and the issuer can be replaced
- [ADR-088 (marketplace-app)](../marketplace-app/DECISIONS.md) — API keys tab in the account overlay — own keys only, revoked keys behind a toggle, revoke behind a confirmation, no audit entry
