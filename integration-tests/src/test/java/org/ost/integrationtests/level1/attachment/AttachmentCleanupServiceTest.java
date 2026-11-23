package org.ost.integrationtests.level1.attachment;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ost.attachment.repository.AttachmentRepository;
import org.ost.attachment.repository.AttachmentSnapshotRepository;
import org.ost.attachment.services.AttachmentCleanupService;
import org.ost.attachment.services.StorageService;
import org.ost.platform.core.config.CleanupProperties;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import static org.ost.attachment.repository.AttachmentRepository.DeletableAttachment;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Verifies {@code AttachmentCleanupService.cleanup} deletes DB rows before storage objects and commits them independently of storage deletes. */
@ExtendWith(MockitoExtension.class)
class AttachmentCleanupServiceTest {

    @Mock
    private AttachmentRepository attachmentRepository;
    @Mock
    private AttachmentSnapshotRepository attachmentSnapshotRepository;
    @Mock
    private StorageService storageService;

    private AttachmentCleanupService service;

    @BeforeEach
    void setUp() {
        CleanupProperties cleanupProperties = new CleanupProperties(90, "0 0 2 * * *", "Europe/Kyiv");
        service = new AttachmentCleanupService(attachmentRepository, attachmentSnapshotRepository, storageService, cleanupProperties);
        when(storageService.listByPrefix(anyString(), org.mockito.ArgumentMatchers.any(Instant.class)))
                .thenReturn(List.of());
        when(attachmentRepository.findUrlsDeletedOlderThan(anyInt())).thenReturn(List.of());
    }

    @Test
    void cleanup_deletesDbRowsBeforeS3Objects() {
        List<DeletableAttachment> candidates = List.of(
                new DeletableAttachment(1L, "attachment/1.jpg", "image/jpeg"),
                new DeletableAttachment(2L, "attachment/2.jpg", "image/jpeg"));
        List<String> allUrls = List.of("attachment/1.jpg", "attachment/2.jpg");
        when(attachmentRepository.findUrlsDeletedOlderThan(anyInt())).thenReturn(candidates);
        when(attachmentRepository.deleteByIds(anyList(), anyInt())).thenReturn(allUrls);

        service.cleanup();

        InOrder order = inOrder(attachmentRepository, storageService);
        order.verify(attachmentRepository).deleteByIds(List.of(1L, 2L), 90);
        order.verify(storageService).delete("attachment/1.jpg");
        order.verify(storageService).delete("attachment/2.jpg");
    }

    @Test
    void cleanup_s3DeleteFails_dbRowsAlreadyDeletedRegardless() {
        List<DeletableAttachment> candidates = List.of(
                new DeletableAttachment(1L, "attachment/1.jpg", "image/jpeg"),
                new DeletableAttachment(2L, "attachment/2.jpg", "image/jpeg"));
        List<String> allUrls = List.of("attachment/1.jpg", "attachment/2.jpg");
        when(attachmentRepository.findUrlsDeletedOlderThan(anyInt())).thenReturn(candidates);
        when(attachmentRepository.deleteByIds(anyList(), anyInt())).thenReturn(allUrls);
        doThrow(new RuntimeException("S3 unavailable")).when(storageService).delete("attachment/1.jpg");

        service.cleanup();

        // the DB delete already happened and committed before the S3 loop even started -- a
        // storage failure afterward cannot un-delete those rows or prevent the call from having
        // happened
        verify(attachmentRepository).deleteByIds(List.of(1L, 2L), 90);
    }

    @Test
    void cleanup_deleteByIdsReturnsFewerThanRequested_onlyDeletesStorageForActuallyRemovedRows() {
        List<DeletableAttachment> candidates = List.of(
                new DeletableAttachment(1L, "restored.jpg", "image/jpeg"),
                new DeletableAttachment(2L, "purged.jpg", "image/jpeg"));
        when(attachmentRepository.findUrlsDeletedOlderThan(anyInt())).thenReturn(candidates);
        // simulate restored.jpg having been un-deleted concurrently -- deleteByIds skips it
        when(attachmentRepository.deleteByIds(anyList(), anyInt())).thenReturn(List.of("purged.jpg"));

        service.cleanup();

        verify(storageService).delete("purged.jpg");
        verify(storageService, never()).delete("restored.jpg");
    }

    @Test
    void cleanup_videoRowAmongDeleted_dbRowRemovedButNoS3DeleteAttempted() {
        List<DeletableAttachment> candidates = List.of(
                new DeletableAttachment(3L, "https://youtube.com/watch?v=abc", "video/youtube"),
                new DeletableAttachment(4L, "photo.jpg", "image/jpeg"));
        List<String> allUrls = List.of("https://youtube.com/watch?v=abc", "photo.jpg");
        when(attachmentRepository.findUrlsDeletedOlderThan(anyInt())).thenReturn(candidates);
        when(attachmentRepository.deleteByIds(anyList(), anyInt())).thenReturn(allUrls);

        service.cleanup();

        verify(attachmentRepository).deleteByIds(List.of(3L, 4L), 90);
        verify(storageService).delete("photo.jpg");
        verify(storageService, never()).delete("https://youtube.com/watch?v=abc");
    }

    @Test
    void cleanup_purgesStaleAttachmentSnapshots() {
        service.cleanup();

        verify(attachmentSnapshotRepository).deleteOlderThan(90);
    }

    @Test
    void cleanup_orphanedEntityFileWithNoDbRow_getsDeleted() {
        when(attachmentRepository.findUrlsDeletedOlderThan(anyInt())).thenReturn(List.of());
        String orphanUrl = "https://s3.example/advertisement/1/orphan.jpg";
        when(storageService.listByPrefix(eq("advertisement/"), any(Instant.class)))
                .thenReturn(List.of(orphanUrl));
        when(attachmentRepository.findExistingUrls(anyCollection())).thenReturn(Set.of());

        service.cleanup();

        verify(storageService).delete(orphanUrl);
    }

    @Test
    void cleanup_entityFileWithMatchingDbRow_isNotDeleted() {
        when(attachmentRepository.findUrlsDeletedOlderThan(anyInt())).thenReturn(List.of());
        String trackedUrl = "https://s3.example/advertisement/1/tracked.jpg";
        when(storageService.listByPrefix(eq("advertisement/"), any(Instant.class)))
                .thenReturn(List.of(trackedUrl));
        when(attachmentRepository.findExistingUrls(anyCollection())).thenReturn(Set.of(trackedUrl));

        service.cleanup();

        verify(storageService, never()).delete(trackedUrl);
    }
}
