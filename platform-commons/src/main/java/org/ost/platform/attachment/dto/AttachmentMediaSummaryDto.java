package org.ost.platform.attachment.dto;

/** Display-ready summary of an entity's attachment state; displayUrl is null for generic embedded video. */
public record AttachmentMediaSummaryDto(String displayUrl, String contentType, int count) {

    public static AttachmentMediaSummaryDto empty() {
        return new AttachmentMediaSummaryDto(null, null, 0);
    }
}
