package org.ost.attachment.services;

import lombok.RequiredArgsConstructor;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.CopyObjectRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.paginators.ListObjectsV2Iterable;

import java.io.InputStream;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

/** {@link StorageService} implementation backed by an S3-compatible bucket via the AWS SDK. */
@RequiredArgsConstructor
public class S3StorageService implements StorageService {

    private static final Pattern SAFE_EXTENSION = Pattern.compile("\\.[A-Za-z0-9]{1,10}");

    private final S3Client s3Client;
    private final String   bucket;
    private final String   publicUrl;

    @Override
    public String upload(String folder, String originalFilename, InputStream inputStream, long contentLength, String contentType) {
        String key = "%s/%s%s".formatted(folder, UUID.randomUUID(), extractExtension(originalFilename));
        s3Client.putObject(
                PutObjectRequest.builder().bucket(bucket).key(key).contentType(contentType).contentLength(contentLength).build(),
                RequestBody.fromInputStream(inputStream, contentLength)
        );
        return buildUrl(key);
    }

    @Override
    public String copy(String fromUrl, String toFolder, String originalFilename) {
        String fromKey = extractKey(fromUrl);
        String toKey = "%s/%s%s".formatted(toFolder, UUID.randomUUID(), extractExtension(originalFilename));
        s3Client.copyObject(CopyObjectRequest.builder().sourceBucket(bucket).sourceKey(fromKey).destinationBucket(bucket).destinationKey(toKey).build());
        return buildUrl(toKey);
    }

    @Override
    public void delete(String url) {
        String key = extractKey(url);
        s3Client.deleteObject(DeleteObjectRequest.builder().bucket(bucket).key(key).build());
    }

    @Override
    public List<String> listByPrefix(String prefix, Instant uploadedBefore) {
        ListObjectsV2Iterable pages = s3Client.listObjectsV2Paginator(
                ListObjectsV2Request.builder().bucket(bucket).prefix(prefix).build());
        List<String> result = new ArrayList<>();
        pages.contents().stream()
                .filter(obj -> obj.lastModified().isBefore(uploadedBefore))
                .forEach(obj -> result.add(buildUrl(obj.key())));
        return result;
    }

    private String buildUrl(String key) {
        String base = publicUrl.endsWith("/") ? publicUrl : "%s/".formatted(publicUrl);
        return base + key;
    }

    private String extractKey(String url) {
        String prefix = publicUrl.endsWith("/") ? publicUrl : publicUrl + "/";
        if (url.startsWith(prefix)) {
            return url.substring(prefix.length());
        }
        return url;
    }

    private String extractExtension(String filename) {
        if (filename == null) return "";
        int dot = filename.lastIndexOf('.');
        if (dot < 0) return "";
        String extension = filename.substring(dot);
        return SAFE_EXTENSION.matcher(extension).matches() ? extension : "";
    }
}
