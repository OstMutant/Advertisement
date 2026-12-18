package org.ost.integrationtests.level1.attachment;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.ost.attachment.services.S3StorageService;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.CopyObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import java.io.ByteArrayInputStream;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/** Pure unit test for {@link S3StorageService}: no Spring context, no Testcontainers. */
class S3StorageServiceTest {

    private static final String KEY_PREFIX = "folder/[0-9a-f-]{36}";

    private final S3Client s3Client = mock(S3Client.class);
    private final S3StorageService storage = new S3StorageService(s3Client, "bucket", "http://storage.test/bucket");

    @ParameterizedTest
    @CsvSource({
            "photo.png, .png",
            "archive.tar.gz, .gz",
            "a.abcdefghij, .abcdefghij",
            "a.abcdefghijk, ''",
            "a./x/y, ''",
            "a.p?g, ''",
            "a.p%2Fg, ''",
            "a., ''",
            "noextension, ''"
    })
    void upload_filename_keepsOnlySafeExtension(String filename, String expectedExtension) {
        storage.upload("folder", filename, new ByteArrayInputStream(new byte[0]), 0, "image/png");

        ArgumentCaptor<PutObjectRequest> captor = ArgumentCaptor.forClass(PutObjectRequest.class);
        verify(s3Client).putObject(captor.capture(), any(RequestBody.class));
        assertThat(captor.getValue().key()).matches(KEY_PREFIX + Pattern.quote(expectedExtension));
    }

    @Test
    void upload_nullFilename_keyHasNoExtension() {
        storage.upload("folder", null, new ByteArrayInputStream(new byte[0]), 0, "image/png");

        ArgumentCaptor<PutObjectRequest> captor = ArgumentCaptor.forClass(PutObjectRequest.class);
        verify(s3Client).putObject(captor.capture(), any(RequestBody.class));
        assertThat(captor.getValue().key()).matches(KEY_PREFIX);
    }

    @Test
    void copy_unsafeFilename_destinationKeyHasNoExtension() {
        storage.copy("http://storage.test/bucket/temp/x.png", "folder", "a./x/y");

        ArgumentCaptor<CopyObjectRequest> captor = ArgumentCaptor.forClass(CopyObjectRequest.class);
        verify(s3Client).copyObject(captor.capture());
        assertThat(captor.getValue().destinationKey()).matches(KEY_PREFIX);
    }
}
