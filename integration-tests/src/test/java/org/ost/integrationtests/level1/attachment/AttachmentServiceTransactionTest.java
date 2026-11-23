package org.ost.integrationtests.level1.attachment;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.ost.attachment.config.AttachmentAutoConfiguration;
import org.ost.attachment.entities.Attachment;
import org.ost.attachment.repository.AttachmentRepository;
import org.ost.attachment.services.AttachmentService;
import org.ost.attachment.services.AttachmentSnapshotService;
import org.ost.attachment.services.StorageService;
import org.ost.integrationtests.AbstractPostgresIntegrationTest;
import org.ost.integrationtests.support.RepositoryTestAutoConfig;
import org.ost.integrationtests.support.TestDataCleaner;
import org.ost.platform.attachment.dto.AttachmentItemDto;
import org.ost.platform.attachment.dto.TempAttachmentDto;
import org.ost.platform.core.model.EntityType;
import org.ost.platform.core.spi.CurrentActorHook;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.data.jdbc.repository.config.EnableJdbcAuditing;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import software.amazon.awssdk.services.s3.S3Client;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/** Verifies a failing {@code captureMediaChanges} rolls back the {@code save} in {@code AttachmentService.upload} on a real Postgres transaction. */
@SpringBootTest(classes = {
        AttachmentAutoConfiguration.class,
        AttachmentServiceTransactionTest.TestConfig.class
})
class AttachmentServiceTransactionTest extends AbstractPostgresIntegrationTest {

    // Real JPEG magic bytes -- AttachmentContentTypeValidator now rejects a fake placeholder payload.
    private static final byte[] JPEG_BYTES = {
            (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00, 0x10, 'J', 'F', 'I', 'F', 0x00
    };

    /** Context whose current actor is the fixed id 1, so service calls inside a transaction have an actor; own config because RepositoryTestSupport's attachmentPortFactory clashes with AttachmentAutoConfiguration's. */
    @TestConfiguration
    @RepositoryTestAutoConfig
    @EnableJdbcAuditing
    static class TestConfig {

        @Bean
        CurrentActorHook currentActorHook() {
            return () -> Optional.of(1L);
        }
    }

    // @MockitoBean replaces the S3 beans, which TestConfig @Bean methods cannot reliably override.
    @MockitoBean
    private S3Client s3Client;

    @MockitoBean
    private StorageService storageService;

    @MockitoBean
    private AttachmentSnapshotService attachmentSnapshotService;

    @Autowired
    private AttachmentService attachmentService;

    @Autowired
    private AttachmentRepository attachmentRepository;

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @BeforeEach
    void cleanDatabase() {
        TestDataCleaner.cleanAll(jdbcClient);
        lenient().when(storageService.upload(anyString(), anyString(), any(InputStream.class), anyLong(), anyString()))
                .thenReturn("uploaded/file.jpg");
    }

    @Test
    void upload_captureMediaChangesThrows_rollsBackAttachmentRow() {
        // upload is @Transactional so the saved row rolls back; its catch block only deletes the stored file
        doThrow(new RuntimeException("audit capture failed"))
                .when(attachmentSnapshotService).capture(any(), any(), any());

        assertThatThrownBy(() -> attachmentService.upload(EntityType.ADVERTISEMENT, 1L, "file.jpg",
                new ByteArrayInputStream(JPEG_BYTES), JPEG_BYTES.length, "image/jpeg"))
                .isInstanceOf(RuntimeException.class)
                .hasMessage("audit capture failed");

        List<Attachment> rows = attachmentRepository.getByEntityId(EntityType.ADVERTISEMENT, 1L);
        assertThat(rows).isEmpty();
    }

    @Test
    void commitTempUploads_outerTransactionRollsBack_keepsTheTempObjectForARetry() {
        TempAttachmentDto temp = new TempAttachmentDto("temp/session/file.jpg", "file.jpg", "image/jpeg", JPEG_BYTES.length);
        lenient().when(storageService.copy(anyString(), anyString(), anyString())).thenReturn("final/file.jpg");

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            attachmentService.commitTempUploadsQuiet(EntityType.ADVERTISEMENT, 3L, List.of(temp));
            status.setRollbackOnly();
        });

        verify(storageService, never()).delete("temp/session/file.jpg");
        assertThat(attachmentRepository.getByEntityId(EntityType.ADVERTISEMENT, 3L)).isEmpty();
    }

    @Test
    void commitTempUploads_outerTransactionCommits_deletesTheTempObjectAfterwards() {
        TempAttachmentDto temp = new TempAttachmentDto("temp/session/file.jpg", "file.jpg", "image/jpeg", JPEG_BYTES.length);
        lenient().when(storageService.copy(anyString(), anyString(), anyString())).thenReturn("final/file.jpg");

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            attachmentService.commitTempUploadsQuiet(EntityType.ADVERTISEMENT, 4L, List.of(temp));
            verify(storageService, never()).delete("temp/session/file.jpg");
        });

        verify(storageService).delete("temp/session/file.jpg");
        assertThat(attachmentRepository.getByEntityId(EntityType.ADVERTISEMENT, 4L)).hasSize(1);
    }

    @Test
    void commitTempUploads_withoutAnOuterTransaction_deletesTheTempObjectAtOnce() {
        TempAttachmentDto temp = new TempAttachmentDto("temp/session/file.jpg", "file.jpg", "image/jpeg", JPEG_BYTES.length);
        lenient().when(storageService.copy(anyString(), anyString(), anyString())).thenReturn("final/file.jpg");

        attachmentService.commitTempUploadsQuiet(EntityType.ADVERTISEMENT, 5L, List.of(temp));

        verify(storageService).delete("temp/session/file.jpg");
    }

    @Test
    void upload_success_persistsAttachmentRow() {
        AttachmentItemDto saved = attachmentService.upload(EntityType.ADVERTISEMENT, 2L, "file.jpg",
                new ByteArrayInputStream(JPEG_BYTES), JPEG_BYTES.length, "image/jpeg");

        assertThat(saved.id()).isNotNull();
        List<Attachment> rows = attachmentRepository.getByEntityId(EntityType.ADVERTISEMENT, 2L);
        assertThat(rows).hasSize(1);
    }
}
