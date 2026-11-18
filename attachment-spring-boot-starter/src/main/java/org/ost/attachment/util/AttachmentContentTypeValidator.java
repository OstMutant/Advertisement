package org.ost.attachment.util;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.tika.Tika;
import org.apache.tika.io.TikaInputStream;
import org.ost.platform.attachment.model.AttachmentAllowedContentTypes;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;

/** Rejects an attachment upload whose declared or magic-byte-detected content type falls outside the allowed whitelist and reports the detected type as the one to store. */
@Slf4j
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AttachmentContentTypeValidator {

    private static final Tika TIKA = new Tika();

    /** The inspected stream and the content type detected from its bytes, which is the one to store. */
    public record Validated(InputStream stream, String contentType) {}

    public static Validated validate(InputStream inputStream, String filename, String declaredContentType) {
        if (!AttachmentAllowedContentTypes.VALUES.contains(declaredContentType)) {
            closeQuietly(inputStream);
            throw new IllegalArgumentException("Unsupported attachment content type: " + declaredContentType);
        }
        TikaInputStream tikaStream = TikaInputStream.get(inputStream);
        String detectedContentType;
        try {
            // Filename disambiguates: Tika's mp4/webm magic alone is ambiguous with quicktime/matroska.
            detectedContentType = TIKA.detect(tikaStream, filename);
            if (!AttachmentAllowedContentTypes.VALUES.contains(detectedContentType)) {
                throw new IllegalArgumentException("Attachment content is not an allowed type: " + detectedContentType);
            }
        } catch (IOException e) {
            closeQuietly(tikaStream);
            throw new UncheckedIOException("Failed to inspect attachment content", e);
        } catch (IllegalArgumentException e) {
            closeQuietly(tikaStream);
            throw e;
        }
        return new Validated(tikaStream, detectedContentType);
    }

    private static void closeQuietly(InputStream inputStream) {
        try {
            inputStream.close();
        } catch (IOException e) {
            log.warn("Failed to close rejected attachment upload input stream", e);
        }
    }
}
