package org.ost.attachment.services;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.ost.attachment.entities.Attachment;
import org.ost.attachment.repository.AttachmentRepository;
import org.ost.platform.attachment.dto.AttachmentItemDto;
import org.ost.platform.attachment.dto.AttachmentMediaSummaryDto;
import org.ost.platform.attachment.dto.TempAttachmentDto;
import org.ost.attachment.util.AttachmentContentTypeValidator;
import org.ost.attachment.util.AttachmentVideoUtil;
import org.ost.platform.attachment.model.AttachmentMediaContentType;
import org.ost.platform.core.model.EntityType;
import org.ost.platform.core.spi.CurrentActorHook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Uploads, deletes, restores and lists attachments; snapshots are captured on upload, video add, temp commit and explicit capture, not by `uploadWithoutSnapshot` or `commitTempUploadsQuiet`. */
@Slf4j
@Service
@RequiredArgsConstructor
public class AttachmentService {

    private final StorageService              storageService;
    private final AttachmentRepository        attachmentRepository;
    private final AttachmentSnapshotService   attachmentSnapshotService;
    private final CurrentActorHook            currentActorHook;

    // ── Query ────────────────────────────────────────────────────────────────

    public List<AttachmentItemDto> getByEntityId(@NonNull EntityType entityType, @NonNull Long entityId) {
        return attachmentRepository.getByEntityId(entityType, entityId).stream().map(Attachment::toDto).toList();
    }

    public Map<Long, AttachmentMediaSummaryDto> getMediaSummaries(@NonNull EntityType entityType, @NonNull Set<Long> entityIds) {
        return attachmentRepository.loadMediaStats(entityType, entityIds).entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, e -> {
                    AttachmentRepository.MediaStats stats = e.getValue();
                    return new AttachmentMediaSummaryDto(
                            AttachmentVideoUtil.resolveDisplayUrl(stats.mainUrl(), stats.mainContentType()),
                            stats.mainContentType(),
                            stats.count());
                }));
    }

    public List<AttachmentItemDto> getByEntityAndUrls(@NonNull EntityType entityType, @NonNull Long entityId,
                                                       @NonNull String[] urls) {
        return attachmentRepository.findByEntityAndUrls(entityType, entityId, urls).stream().map(Attachment::toDto).toList();
    }

    // ── Permanent attachments ───────────────────────────────────────────────────

    @Transactional
    public AttachmentItemDto upload(@NonNull EntityType entityType, @NonNull Long entityId, @NonNull String filename,
                                    @NonNull InputStream inputStream, long contentLength, @NonNull String contentType) {
        return store(entityType, entityId, filename, inputStream, contentLength, contentType, true);
    }

    @Transactional
    public AttachmentItemDto uploadWithoutSnapshot(@NonNull EntityType entityType, @NonNull Long entityId, @NonNull String filename,
                                                   @NonNull InputStream inputStream, long contentLength, @NonNull String contentType) {
        return store(entityType, entityId, filename, inputStream, contentLength, contentType, false);
    }

    private AttachmentItemDto store(EntityType entityType, Long entityId, String filename, InputStream inputStream,
                                    long contentLength, String contentType, boolean captureSnapshot) {
        log.info("Attachment upload: entityType={}, entityId={}, filename={}, size={}",
                entityType, entityId, filename, contentLength);
        AttachmentContentTypeValidator.Validated validated = AttachmentContentTypeValidator.validate(inputStream, filename, contentType);
        String storedType = validated.contentType();
        String url = uploadAndClose(folder(entityType, entityId), filename, validated, contentLength, storedType);
        try {
            Attachment saved = attachmentRepository.save(Attachment.builder()
                    .entityType(entityType)
                    .entityId(entityId)
                    .url(url)
                    .filename(filename)
                    .contentType(storedType)
                    .size(contentLength)
                    .build());
            if (captureSnapshot) {
                captureMediaChanges(entityType, entityId);
            }
            return saved.toDto();
        } catch (Exception e) {
            storageService.delete(url);
            throw e;
        }
    }

    @Transactional
    public void delete(@NonNull Long attachmentId) {
        attachmentRepository.findById(attachmentId).ifPresent(attachment -> {
            Long actorId = currentActorHook.getCurrentActorId().orElseThrow();
            attachmentRepository.softDelete(attachmentId, actorId);
        });
    }

    // ── Video ────────────────────────────────────────────────────────────────

    public TempAttachmentDto addVideoTemp(@NonNull String url) {
        AttachmentVideoUtil.VideoDescriptor d = AttachmentVideoUtil.resolveVideoDescriptor(url);
        return new TempAttachmentDto(d.url(), d.filename(), d.contentType(), 0L);
    }

    @Transactional
    public AttachmentItemDto addVideo(@NonNull EntityType entityType, @NonNull Long entityId, @NonNull String url) {
        log.info("Attachment add video: entityType={}, entityId={}", entityType, entityId);
        AttachmentVideoUtil.VideoDescriptor d = AttachmentVideoUtil.resolveVideoDescriptor(url);
        Attachment saved = attachmentRepository.save(Attachment.builder()
                .entityType(entityType).entityId(entityId)
                .url(d.url()).filename(d.filename())
                .contentType(d.contentType()).size(0L).build());
        captureMediaChanges(entityType, entityId);
        return saved.toDto();
    }

    // ── Temp upload session ─────────────────────────────────────────────────────

    public TempAttachmentDto uploadTemp(@NonNull String tempSessionId, @NonNull String filename,
                                        @NonNull InputStream inputStream, long contentLength,
                                        @NonNull String contentType) {
        AttachmentContentTypeValidator.Validated validated = AttachmentContentTypeValidator.validate(inputStream, filename, contentType);
        String storedType = validated.contentType();
        String tempUrl = uploadAndClose("temp/%s".formatted(tempSessionId), filename, validated, contentLength, storedType);
        return new TempAttachmentDto(tempUrl, filename, storedType, contentLength);
    }

    public void commitTempUploads(@NonNull EntityType entityType, @NonNull Long entityId,
                                  @NonNull List<TempAttachmentDto> temps) {
        commitTempUploadsQuiet(entityType, entityId, temps);
        captureMediaChanges(entityType, entityId);
    }

    /** Copies the temp files into the entity's folder and saves their rows; the temp objects go after the surrounding transaction commits (at once without one), so a rolled-back save leaves them for a retry. */
    public void commitTempUploadsQuiet(@NonNull EntityType entityType, @NonNull Long entityId,
                                       @NonNull List<TempAttachmentDto> temps) {
        String folder = folder(entityType, entityId);
        List<Attachment> toSave = new ArrayList<>();
        try {
            for (TempAttachmentDto t : temps) {
                String finalUrl = AttachmentMediaContentType.isEmbedded(t.contentType())
                        ? t.tempUrl()
                        : storageService.copy(t.tempUrl(), folder, t.filename());
                toSave.add(Attachment.builder()
                        .entityType(entityType)
                        .entityId(entityId)
                        .url(finalUrl)
                        .filename(t.filename())
                        .contentType(t.contentType())
                        .size(t.size())
                        .build());
            }
            attachmentRepository.saveAll(toSave);
        } catch (Exception e) {
            toSave.stream()
                    .filter(a -> !AttachmentMediaContentType.isEmbedded(a.getContentType()))
                    .forEach(a -> storageService.delete(a.getUrl()));
            throw e;
        }
        Runnable deleteTemps = () -> temps.stream()
                .filter(t -> !AttachmentMediaContentType.isEmbedded(t.contentType()))
                .forEach(t -> {
                    try {
                        storageService.delete(t.tempUrl());
                    } catch (Exception e) {
                        log.warn("Failed to delete temp upload {}", t.tempUrl(), e);
                    }
                });
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    deleteTemps.run();
                }
            });
        } else {
            deleteTemps.run();
        }
    }

    public void discardTempUploads(@NonNull List<TempAttachmentDto> temps) {
        temps.stream()
             .filter(t -> !AttachmentMediaContentType.isEmbedded(t.contentType()))
             .forEach(t -> storageService.delete(t.tempUrl()));
    }

    public void captureSnapshot(@NonNull EntityType entityType, @NonNull Long entityId) {
        captureMediaChanges(entityType, entityId);
    }

    // ── Lifecycle / restore ─────────────────────────────────────────────────────

    @Transactional
    public void restoreToUrls(@NonNull EntityType entityType, @NonNull Long entityId,
                              @NonNull String[] targetUrls) {
        Long actorId = currentActorHook.getCurrentActorId().orElseThrow();
        restoreToUrls(entityType, entityId, targetUrls, actorId);
    }

    private void restoreToUrls(EntityType entityType, Long entityId, String[] targetUrls, Long actorId) {
        if (targetUrls.length == 0) {
            attachmentRepository.softDeleteAll(entityType, entityId, actorId);
            return;
        }
        attachmentRepository.restoreUndelete(entityType, entityId, targetUrls);
        attachmentRepository.restoreMarkDeleted(entityType, entityId, actorId, targetUrls);
    }

    @Transactional
    public void softDeleteAll(@NonNull EntityType entityType, @NonNull Long entityId, @NonNull Long actorId) {
        log.info("Attachment delete all: entityType={}, entityId={}", entityType, entityId);
        attachmentRepository.softDeleteAll(entityType, entityId, actorId);
    }

    @Transactional
    public void restoreDeletedAt(@NonNull EntityType entityType, @NonNull Long entityId, @NonNull Instant deletedAt) {
        log.info("Attachment restore deleted at: entityType={}, entityId={}, deletedAt={}", entityType, entityId, deletedAt);
        attachmentRepository.restoreDeletedAt(entityType, entityId, deletedAt);
    }

    // ── internals ────────────────────────────────────────────────────────────

    // Uploads the validated stream and closes it whether or not the upload succeeds.
    private String uploadAndClose(String folder, String filename, AttachmentContentTypeValidator.Validated validated,
                                  long contentLength, String storedType) {
        try {
            return storageService.upload(folder, filename, validated.stream(), contentLength, storedType);
        } finally {
            closeQuietly(validated.stream());
        }
    }

    // Logged, not thrown -- a close failure shouldn't turn a successful upload into a reported one.
    private static void closeQuietly(InputStream inputStream) {
        try {
            inputStream.close();
        } catch (IOException e) {
            log.warn("Failed to close attachment upload input stream", e);
        }
    }

    private static String folder(EntityType entityType, Long entityId) {
        return "%s/%d".formatted(entityType.name().toLowerCase(), entityId);
    }

    private void captureMediaChanges(EntityType entityType, Long entityId) {
        Long actorId = currentActorHook.getCurrentActorId().orElseThrow();
        attachmentSnapshotService.capture(entityType, entityId, actorId);
    }
}
