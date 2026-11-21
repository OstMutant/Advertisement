package org.ost.integrationtests.level1.attachment;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ost.attachment.entities.Attachment;
import org.ost.attachment.repository.AttachmentRepository;
import org.ost.attachment.services.AttachmentService;
import org.ost.attachment.services.AttachmentSnapshotService;
import org.ost.attachment.services.StorageService;
import org.ost.platform.attachment.dto.AttachmentItemDto;
import org.ost.platform.attachment.dto.TempAttachmentDto;
import org.ost.platform.core.model.EntityType;
import org.ost.platform.core.spi.CurrentActorHook;

import java.io.ByteArrayInputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Verifies {@code AttachmentService} upload, temp-upload and snapshot behaviour, including cleanup of already-copied files when a mid-batch storage copy or the row save fails, that temp objects are deleted only after the rows are saved and a failed temp delete does not fail the commit, and that {@code uploadWithoutSnapshot} captures no snapshot. */
@ExtendWith(MockitoExtension.class)
class AttachmentServiceTest {

    @Mock
    private StorageService storageService;
    @Mock
    private AttachmentRepository attachmentRepository;
    @Mock
    private AttachmentSnapshotService attachmentSnapshotService;
    @Mock
    private CurrentActorHook currentActorHook;

    private AttachmentService service;

    // Real magic bytes -- AttachmentContentTypeValidator now sniffs actual content via Tika.
    private static final byte[] JPEG_BYTES = {
            (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00, 0x10, 'J', 'F', 'I', 'F', 0x00
    };
    private static final byte[] MP4_BYTES = {
            0x00, 0x00, 0x00, 0x20, 'f', 't', 'y', 'p', 'i', 's', 'o', 'm', 0x00, 0x00, 0x02, 0x00,
            'i', 's', 'o', 'm', 'i', 's', 'o', '2', 'a', 'v', 'c', '1', 'm', 'p', '4', '1'
    };

    /** Input stream that records whether close() was called. */
    private static final class TrackingInputStream extends FilterInputStream {
        private boolean closed = false;

        private TrackingInputStream(byte[] bytes) {
            super(new ByteArrayInputStream(bytes));
        }

        @Override
        public void close() throws IOException {
            closed = true;
            super.close();
        }
    }

    @BeforeEach
    void setUp() {
        service = new AttachmentService(storageService, attachmentRepository,
                attachmentSnapshotService, currentActorHook);
    }

    @Test
    void getByEntityAndUrls_mapsRepositoryResultsToDtos() {
        Attachment a = Attachment.builder()
                .id(1L).entityType(EntityType.ADVERTISEMENT).entityId(1L)
                .url("final/1.jpg").filename("1.jpg").contentType("image/jpeg").size(100L)
                .build();
        when(attachmentRepository.findByEntityAndUrls(EntityType.ADVERTISEMENT, 1L, new String[]{"final/1.jpg"}))
                .thenReturn(List.of(a));

        List<AttachmentItemDto> result = service.getByEntityAndUrls(EntityType.ADVERTISEMENT, 1L, new String[]{"final/1.jpg"});

        assertThat(result).hasSize(1);
        assertThat(result.getFirst().url()).isEqualTo("final/1.jpg");
    }

    @Test
    void commitTempUploadsQuiet_copyFailsMidBatch_deletesCopiedFinalsAndKeepsTemps() {
        TempAttachmentDto temp1 = new TempAttachmentDto("temp/1.jpg", "1.jpg", "image/jpeg", 100);
        TempAttachmentDto temp2 = new TempAttachmentDto("temp/2.jpg", "2.jpg", "image/jpeg", 100);
        TempAttachmentDto temp3 = new TempAttachmentDto("temp/3.jpg", "3.jpg", "image/jpeg", 100);

        when(storageService.copy(eq("temp/1.jpg"), anyString(), eq("1.jpg"))).thenReturn("final/1.jpg");
        when(storageService.copy(eq("temp/2.jpg"), anyString(), eq("2.jpg"))).thenReturn("final/2.jpg");
        when(storageService.copy(eq("temp/3.jpg"), anyString(), eq("3.jpg")))
                .thenThrow(new RuntimeException("storage failure on file 3"));

        assertThatThrownBy(() ->
                service.commitTempUploadsQuiet(EntityType.ADVERTISEMENT, 1L, List.of(temp1, temp2, temp3)))
                .isInstanceOf(RuntimeException.class)
                .hasMessage("storage failure on file 3");

        // files 1 and 2 physically copied before file 3 failed -- must be cleaned up
        verify(storageService).delete("final/1.jpg");
        verify(storageService).delete("final/2.jpg");
        // file 3 never copied, nothing to delete for it
        verify(storageService, never()).delete("temp/3.jpg");
        // the temps stay untouched when the batch fails
        verify(storageService, never()).delete("temp/1.jpg");
        verify(storageService, never()).delete("temp/2.jpg");
        // the batch never reached the DB save step
        verify(attachmentRepository, never()).saveAll(any());
    }

    @Test
    void commitTempUploadsQuiet_allCopiesSucceed_deletesTempsOnlyAfterTheRowsAreSaved() {
        TempAttachmentDto temp1 = new TempAttachmentDto("temp/1.jpg", "1.jpg", "image/jpeg", 100);
        TempAttachmentDto temp2 = new TempAttachmentDto("temp/2.jpg", "2.jpg", "image/jpeg", 100);

        when(storageService.copy(eq("temp/1.jpg"), anyString(), eq("1.jpg"))).thenReturn("final/1.jpg");
        when(storageService.copy(eq("temp/2.jpg"), anyString(), eq("2.jpg"))).thenReturn("final/2.jpg");

        service.commitTempUploadsQuiet(EntityType.ADVERTISEMENT, 1L, List.of(temp1, temp2));

        InOrder order = inOrder(attachmentRepository, storageService);
        order.verify(attachmentRepository).saveAll(any());
        order.verify(storageService).delete("temp/1.jpg");
        order.verify(storageService).delete("temp/2.jpg");
        verify(storageService, never()).delete("final/1.jpg");
        verify(storageService, never()).delete("final/2.jpg");
    }

    @Test
    void commitTempUploadsQuiet_saveAllFails_deletesCopiedFinalsAndKeepsTemps() {
        TempAttachmentDto temp1 = new TempAttachmentDto("temp/1.jpg", "1.jpg", "image/jpeg", 100);
        TempAttachmentDto temp2 = new TempAttachmentDto("temp/2.jpg", "2.jpg", "image/jpeg", 100);

        when(storageService.copy(eq("temp/1.jpg"), anyString(), eq("1.jpg"))).thenReturn("final/1.jpg");
        when(storageService.copy(eq("temp/2.jpg"), anyString(), eq("2.jpg"))).thenReturn("final/2.jpg");
        when(attachmentRepository.saveAll(any())).thenThrow(new RuntimeException("db down"));

        assertThatThrownBy(() ->
                service.commitTempUploadsQuiet(EntityType.ADVERTISEMENT, 1L, List.of(temp1, temp2)))
                .hasMessage("db down");

        verify(storageService).delete("final/1.jpg");
        verify(storageService).delete("final/2.jpg");
        verify(storageService, never()).delete("temp/1.jpg");
        verify(storageService, never()).delete("temp/2.jpg");
    }

    @Test
    void commitTempUploadsQuiet_tempDeleteFailsAfterSave_doesNotFailTheCommit() {
        TempAttachmentDto temp1 = new TempAttachmentDto("temp/1.jpg", "1.jpg", "image/jpeg", 100);
        TempAttachmentDto temp2 = new TempAttachmentDto("temp/2.jpg", "2.jpg", "image/jpeg", 100);

        when(storageService.copy(eq("temp/1.jpg"), anyString(), eq("1.jpg"))).thenReturn("final/1.jpg");
        when(storageService.copy(eq("temp/2.jpg"), anyString(), eq("2.jpg"))).thenReturn("final/2.jpg");
        doThrow(new RuntimeException("storage down")).when(storageService).delete("temp/1.jpg");

        service.commitTempUploadsQuiet(EntityType.ADVERTISEMENT, 1L, List.of(temp1, temp2));

        verify(attachmentRepository, times(1)).saveAll(any());
        verify(storageService).delete("temp/2.jpg");
    }

    @Test
    void upload_closesInputStreamAfterS3UploadSucceeds() throws IOException {
        TrackingInputStream stream = new TrackingInputStream(JPEG_BYTES);
        when(storageService.upload(anyString(), eq("photo.jpg"), any(InputStream.class), eq((long) JPEG_BYTES.length), eq("image/jpeg")))
                .thenReturn("final/photo.jpg");
        when(attachmentRepository.save(any())).thenReturn(Attachment.builder()
                .id(1L).entityType(EntityType.ADVERTISEMENT).entityId(1L)
                .url("final/photo.jpg").filename("photo.jpg").contentType("image/jpeg").size((long) JPEG_BYTES.length)
                .build());
        when(currentActorHook.getCurrentActorId()).thenReturn(Optional.of(1L));

        service.upload(EntityType.ADVERTISEMENT, 1L, "photo.jpg", stream, JPEG_BYTES.length, "image/jpeg");

        assertThat(stream.closed).isTrue();
    }

    @Test
    void upload_closesInputStreamWhenTheS3UploadThrows() {
        TrackingInputStream stream = new TrackingInputStream(JPEG_BYTES);
        when(storageService.upload(anyString(), eq("photo.jpg"), any(InputStream.class), eq((long) JPEG_BYTES.length), eq("image/jpeg")))
                .thenThrow(new RuntimeException("storage down"));

        assertThatThrownBy(() -> service.upload(EntityType.ADVERTISEMENT, 1L, "photo.jpg", stream, JPEG_BYTES.length, "image/jpeg"))
                .hasMessageContaining("storage down");

        assertThat(stream.closed).isTrue();
    }

    @Test
    void upload_declaredTypeDiffersFromTheContent_storesAndSavesTheDetectedType() {
        when(storageService.upload(anyString(), eq("photo.jpg"), any(InputStream.class), eq((long) JPEG_BYTES.length), eq("image/jpeg")))
                .thenReturn("final/photo.jpg");
        when(attachmentRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(currentActorHook.getCurrentActorId()).thenReturn(Optional.of(1L));

        AttachmentItemDto stored = service.upload(EntityType.ADVERTISEMENT, 1L, "photo.jpg",
                new ByteArrayInputStream(JPEG_BYTES), JPEG_BYTES.length, "image/png");

        verify(storageService).upload(anyString(), eq("photo.jpg"), any(InputStream.class), eq((long) JPEG_BYTES.length), eq("image/jpeg"));
        assertThat(stored.contentType()).isEqualTo("image/jpeg");
    }

    @Test
    void uploadTemp_closesInputStreamWhenTheS3UploadThrows() {
        TrackingInputStream stream = new TrackingInputStream(MP4_BYTES);
        when(storageService.upload(anyString(), eq("clip.mp4"), any(InputStream.class), eq((long) MP4_BYTES.length), eq("video/mp4")))
                .thenThrow(new RuntimeException("storage down"));

        assertThatThrownBy(() -> service.uploadTemp("session-1", "clip.mp4", stream, MP4_BYTES.length, "video/mp4"))
                .hasMessageContaining("storage down");

        assertThat(stream.closed).isTrue();
    }

    @Test
    void uploadWithoutSnapshot_storesTheFileAndCapturesNoSnapshot() {
        when(storageService.upload(anyString(), eq("photo.jpg"), any(InputStream.class), eq((long) JPEG_BYTES.length), eq("image/jpeg")))
                .thenReturn("final/photo.jpg");
        when(attachmentRepository.save(any())).thenReturn(Attachment.builder()
                .id(1L).entityType(EntityType.ADVERTISEMENT).entityId(1L)
                .url("final/photo.jpg").filename("photo.jpg").contentType("image/jpeg").size((long) JPEG_BYTES.length)
                .build());

        AttachmentItemDto saved = service.uploadWithoutSnapshot(EntityType.ADVERTISEMENT, 1L, "photo.jpg",
                new TrackingInputStream(JPEG_BYTES), JPEG_BYTES.length, "image/jpeg");

        assertThat(saved.url()).isEqualTo("final/photo.jpg");
        verify(attachmentSnapshotService, never()).capture(any(), any(), any());
    }

    @Test
    void upload_capturesOneSnapshotForTheFile() {
        when(storageService.upload(anyString(), eq("photo.jpg"), any(InputStream.class), eq((long) JPEG_BYTES.length), eq("image/jpeg")))
                .thenReturn("final/photo.jpg");
        when(attachmentRepository.save(any())).thenReturn(Attachment.builder()
                .id(1L).entityType(EntityType.ADVERTISEMENT).entityId(1L)
                .url("final/photo.jpg").filename("photo.jpg").contentType("image/jpeg").size((long) JPEG_BYTES.length)
                .build());
        when(currentActorHook.getCurrentActorId()).thenReturn(Optional.of(7L));

        service.upload(EntityType.ADVERTISEMENT, 1L, "photo.jpg", new TrackingInputStream(JPEG_BYTES), JPEG_BYTES.length, "image/jpeg");

        verify(attachmentSnapshotService, times(1)).capture(EntityType.ADVERTISEMENT, 1L, 7L);
    }

    @Test
    void upload_noCurrentActor_throwsInsteadOfSilentlySkippingSnapshot() {
        TrackingInputStream stream = new TrackingInputStream(JPEG_BYTES);
        when(storageService.upload(anyString(), eq("photo.jpg"), any(InputStream.class), eq((long) JPEG_BYTES.length), eq("image/jpeg")))
                .thenReturn("final/photo.jpg");
        when(attachmentRepository.save(any())).thenReturn(Attachment.builder()
                .id(1L).entityType(EntityType.ADVERTISEMENT).entityId(1L)
                .url("final/photo.jpg").filename("photo.jpg").contentType("image/jpeg").size((long) JPEG_BYTES.length)
                .build());
        when(currentActorHook.getCurrentActorId()).thenReturn(Optional.empty());

        assertThatThrownBy(() ->
                service.upload(EntityType.ADVERTISEMENT, 1L, "photo.jpg", stream, JPEG_BYTES.length, "image/jpeg"))
                .isInstanceOf(NoSuchElementException.class);
    }

    @Test
    void uploadTemp_closesInputStreamAfterS3UploadSucceeds() throws IOException {
        TrackingInputStream stream = new TrackingInputStream(MP4_BYTES);
        when(storageService.upload(anyString(), eq("clip.mp4"), any(InputStream.class), eq((long) MP4_BYTES.length), eq("video/mp4")))
                .thenReturn("temp/session-1/clip.mp4");

        service.uploadTemp("session-1", "clip.mp4", stream, MP4_BYTES.length, "video/mp4");

        assertThat(stream.closed).isTrue();
    }

    @Test
    void discardTempUploads_deletesNonEmbeddedAndSkipsEmbedded() {
        TempAttachmentDto uploaded = new TempAttachmentDto("temp/clip.mp4", "clip.mp4", "video/mp4", 200);
        TempAttachmentDto embedded = new TempAttachmentDto("https://youtube.com/watch?v=1", "video.mp4", "video/youtube", 0);

        service.discardTempUploads(List.of(uploaded, embedded));

        verify(storageService).delete("temp/clip.mp4");
        verify(storageService, never()).delete("https://youtube.com/watch?v=1");
    }

    @Test
    void captureSnapshot_capturesUsingCurrentActor() {
        when(currentActorHook.getCurrentActorId()).thenReturn(Optional.of(1L));

        service.captureSnapshot(EntityType.ADVERTISEMENT, 1L);

        verify(attachmentSnapshotService).capture(EntityType.ADVERTISEMENT, 1L, 1L);
    }

    @Test
    void addVideoTemp_javascriptScheme_throws() {
        assertThatThrownBy(() -> service.addVideoTemp("javascript:alert(1)"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void addVideoTemp_disallowedHost_throws() {
        assertThatThrownBy(() -> service.addVideoTemp("https://attacker.example/embed"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void addVideoTemp_allowedVimeoHost_succeeds() {
        TempAttachmentDto temp = service.addVideoTemp("https://player.vimeo.com/video/12345");

        assertThat(temp.tempUrl()).isEqualTo("https://player.vimeo.com/video/12345");
    }
}
