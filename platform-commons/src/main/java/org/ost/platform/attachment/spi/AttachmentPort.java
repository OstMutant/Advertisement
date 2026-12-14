package org.ost.platform.attachment.spi;

import lombok.NonNull;
import org.ost.platform.attachment.dto.AttachmentItemDto;
import org.ost.platform.attachment.dto.AttachmentMediaSummaryDto;
import org.ost.platform.attachment.dto.TempAttachmentDto;
import org.ost.platform.core.model.EntityRef;
import org.ost.platform.core.model.EntityType;

import java.io.InputStream;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Upload, delete, query, and restore attachments for any entity type; manage temp-upload staging
 * and point-in-time snapshots. Implementation lives in attachment-spring-boot-starter.
 * Injected via {@code ObjectProvider} — UI degrades gracefully when the starter is absent.
 */
public interface AttachmentPort {

    // ── domain lifecycle ──────────────────────────────────────────────────────

    void softDeleteAll(@NonNull EntityRef entity, @NonNull Long actorId);

    /** Undeletes the attachments of the entity that were deleted at exactly that moment; ones deleted earlier stay deleted. */
    void restoreDeletedAt(@NonNull EntityRef entity, @NonNull Instant deletedAt);

    Map<Long, AttachmentMediaSummaryDto> getMediaSummaries(@NonNull EntityType entityType, @NonNull Set<Long> entityIds);

    // ── gallery queries ───────────────────────────────────────────────────────

    List<AttachmentItemDto> getByEntityId(@NonNull EntityType entityType, @NonNull Long entityId);

    List<AttachmentItemDto> getByEntityAndUrls(@NonNull EntityType entityType, @NonNull Long entityId,
                                               @NonNull String[] urls);

    Optional<String[]> getUrlsBySnapshotId(@NonNull EntityType entityType, @NonNull Long entityId, @NonNull Long snapshotId);

    Long getLatestSnapshotId(@NonNull EntityType entityType, @NonNull Long entityId);

    // ── gallery upload commands ───────────────────────────────────────────────

    TempAttachmentDto uploadTemp(@NonNull String tempSessionId, @NonNull String filename,
                                 @NonNull InputStream inputStream, long contentLength,
                                 @NonNull String contentType);

    AttachmentItemDto upload(@NonNull EntityType entityType, @NonNull Long entityId,
                             @NonNull String filename, @NonNull InputStream inputStream,
                             long contentLength, @NonNull String contentType);

    /** Stores one file like {@link #upload} but records no gallery snapshot; a batch caller records one for the whole batch through {@link #captureSnapshot}. */
    AttachmentItemDto uploadWithoutSnapshot(@NonNull EntityType entityType, @NonNull Long entityId,
                                            @NonNull String filename, @NonNull InputStream inputStream,
                                            long contentLength, @NonNull String contentType);

    TempAttachmentDto addVideoTemp(@NonNull String url);

    AttachmentItemDto addVideo(@NonNull EntityType entityType, @NonNull Long entityId,
                               @NonNull String url);

    // ── gallery commit/discard ────────────────────────────────────────────────

    void delete(@NonNull Long attachmentId);

    void commitTempUploads(@NonNull EntityType entityType, @NonNull Long entityId,
                           @NonNull List<TempAttachmentDto> temps);

    void captureSnapshot(@NonNull EntityType entityType, @NonNull Long entityId);

    void discardTempUploads(@NonNull List<TempAttachmentDto> temps);

    void restoreToUrls(@NonNull EntityType entityType, @NonNull Long entityId,
                       @NonNull String[] targetUrls);
}
