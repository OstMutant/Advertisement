# feedback-spring-boot-starter — Decisions (generated index)

This module has no `DECISIONS.md` of its own — decisions about it are recorded in
other modules' files and cross-listed here via their own `**Also affects:**` tag.
Do not hand-edit this file — add `**Also affects:** feedback-spring-boot-starter` to the real ADR in its
home file instead, then regenerate via `bash docs/architecture/scripts/generate-architecture-model.sh`.

- [ADR-001 (counter-spring-boot-starter)](../counter-spring-boot-starter/DECISIONS.md) — The limits count in the database when shared counters are switched on, in a module of their own
- [ADR-095 (marketplace-app)](../marketplace-app/DECISIONS.md) — An invariant that a statement snapshot cannot protect is guarded by a transaction-scoped advisory lock taken before the statement that reads it
- [ADR-035 (platform-commons)](../platform-commons/DECISIONS.md) — Promotion placement is its own starter keyed by entity type, id and reason; each reason has one writer
