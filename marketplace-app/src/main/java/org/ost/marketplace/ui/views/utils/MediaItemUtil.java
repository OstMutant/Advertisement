package org.ost.marketplace.ui.views.utils;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.NonNull;
import org.ost.platform.attachment.dto.AttachmentItemDto;
import org.ost.platform.attachment.model.AttachmentMediaContentType;
import org.ost.platform.attachment.util.YoutubeUtil;

/** Resolves embed URLs, thumbnails and sandbox flags for media items; only YouTube URLs are rebuilt from their id. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class MediaItemUtil {

    public static String resolveEmbedUrl(AttachmentItemDto attachment) {
        if (AttachmentMediaContentType.YOUTUBE.getValue().equals(attachment.contentType()))
            return YoutubeUtil.embedUrl(YoutubeUtil.extractId(attachment.url()));
        return attachment.url();
    }

    public static boolean isYoutube(AttachmentItemDto attachment) {
        return AttachmentMediaContentType.YOUTUBE.getValue().equals(attachment.contentType());
    }

    /** True when the item has a picture of its own; other videos are shown with the generic video placeholder. */
    public static boolean hasOwnPoster(@NonNull String contentType) {
        return AttachmentMediaContentType.YOUTUBE.getValue().equals(contentType) || !AttachmentMediaContentType.isVideo(contentType);
    }

    public static String resolveThumbnailSrc(@NonNull String contentType, @NonNull String url) {
        if (!hasOwnPoster(contentType))
            return AttachmentMediaContentType.VIDEO_THUMBNAIL;
        if (AttachmentMediaContentType.YOUTUBE.getValue().equals(contentType))
            return YoutubeUtil.thumbnailUrl(YoutubeUtil.extractId(url));
        return url;
    }

    // YouTube's player needs Cache Storage (allow-same-origin) to bootstrap; safe only for YouTube since we build that URL ourselves.
    public static String embedSandbox(boolean allowSameOrigin) {
        return allowSameOrigin ? "allow-scripts allow-same-origin allow-presentation" : "allow-scripts allow-presentation";
    }
}
