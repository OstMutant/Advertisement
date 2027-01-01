# audit-spring-boot-starter

Auto-configures the audit trail: the changes callers record are kept as snapshots and served back as history.

## What it provides

- An immutable entry for each create, update, delete or restore that a caller records.
- The history of one entity, a filtered, sorted and paged timeline across entities, and the stored snapshots for
  restore.
- Scheduled removal of entries past the retention window.
- **SPI implementation:** `AuditPort` (`platform-commons`), consumed by `marketplace-orchestrator` and by the
  starters that record their own changes.

## Data flow

An `AuditPort` call goes to `DefaultAuditPort`:

- A write goes to `AuditLogRepository`, which inserts into `audit_log`.
- The history of an entity and the timeline go to `AuditReadService`, then `AuditLogRepository`, and the result then
  passes the `AuditActivityEnrichHook` implementations; a count, the last snapshot and the newest entry ids stop
  before them.
- A snapshot for restore goes to `AuditLogRepository`, then `AuditDomainHook`.

The cleanup starts without the port: the scheduler of `AuditAutoConfiguration` → `AuditCleanupService` →
`AuditLogRepository` → `audit_log`.

The starter does not enable scheduling itself: the task runs only where another module or the application does.

## Dependencies

- `platform-commons` — `AuditPort`, the hooks the starter calls, `AuditableSnapshot` and the audit DTOs,
  `CleanupProperties`.
- `query-lib` — the filter and sort of the timeline.
- No Maven dependency on any sibling starter (enforced by this module's own `maven-enforcer-plugin` rule): what only
  a domain knows comes through the hooks, implemented by `marketplace-orchestrator`; an `AuditDomainHook` bean is
  required for the starter to start, the enrich hooks are optional.
