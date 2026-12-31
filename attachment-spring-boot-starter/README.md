# attachment-spring-boot-starter

Auto-configures attachments — files and video links of any entity — with S3-compatible storage.

## What it provides

- Upload of files and of YouTube or allow-listed Vimeo links, also into a temporary batch that is committed or
  discarded.
- Soft delete, and restore of an entity's attachments to an earlier set.
- The main attachment and the count of each entity, for lists, computed on demand.
- A history of each entity's attachment URLs and file-name changes, for restore and the audit timeline.
- Scheduled removal of abandoned uploads, expired rows and stored objects that have no row.
- **SPI implementations:** `AttachmentPort`, `AttachmentAuditPort` (`platform-commons`), consumed by
  `marketplace-orchestrator`.

## Data flow

A port call goes to `DefaultAttachmentPort` or `AttachmentAuditPortImpl`, then `AttachmentService` or
`AttachmentSnapshotService`:

- A file upload goes through `AttachmentContentTypeValidator`, `StorageService` (`S3StorageService`) and
  `AttachmentRepository` to `attachment`; a video link takes `AttachmentVideoUtil` instead of the storage. A temporary
  file stays under `temp/` in the storage with no row until it is committed; a temporary video link is stored
  nowhere until then.
- The history goes from `AttachmentSnapshotService` through `AttachmentSnapshotRepository` to `attachment_snapshot`;
  which calls of `AttachmentService` take a snapshot is said in its class comment.
- Delete and restore change `attachment` rows only.

The cleanup starts without the port: the scheduler of `AttachmentAutoConfiguration` → `AttachmentCleanupService` →
`AttachmentRepository`, `AttachmentSnapshotRepository` and `StorageService`.

The starter does not enable scheduling itself: the task runs only where another module or the application does.

## Dependencies

- `platform-commons` — the attachment ports, their DTOs and the allowed content types (`attachment.*`);
  `CurrentActorHook`, `CleanupProperties` and the entity types of `core`.
- No Maven dependency on any sibling starter (enforced by this module's own `maven-enforcer-plugin` rule).
