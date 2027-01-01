package org.ost.marketplace.ui.views.components.attachment;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.Tag;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.dependency.JsModule;
import com.vaadin.flow.spring.annotation.SpringComponent;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.ost.marketplace.services.i18n.I18nService;
import org.ost.marketplace.ui.views.utils.MediaItemUtil;
import org.ost.platform.attachment.dto.AttachmentItemDto;
import org.ost.platform.attachment.model.AttachmentMediaContentType;
import org.ost.platform.attachment.util.YoutubeUtil;
import org.springframework.context.annotation.Scope;

import java.util.List;
import java.util.Objects;
import java.util.stream.IntStream;

import static org.ost.marketplace.services.i18n.I18nKey.*;

/** Full-screen client-side viewer over a list of attachments; it attaches itself to the UI on open and detaches when the browser closes it. */
@Tag("media-viewer")
@JsModule("./media-viewer.js")
@SpringComponent
@Scope("prototype")
@RequiredArgsConstructor
public class MediaViewer extends Component {

    private static final String KIND_IMAGE = "image";
    private static final String KIND_VIDEO = "video";
    private static final String KIND_EMBED = "embed";

    /** One slide as the browser element reads it; the embed fields are null for an image or an uploaded video. */
    public record Item(String kind, String src, String thumb, String label, String position,
                       String embedSrc, String sandbox, String externalUrl, String playLabel, boolean ownPoster) {
    }

    private final transient I18nService i18nService;

    public void open(@NonNull List<AttachmentItemDto> items, int startIndex) {
        Objects.checkIndex(startIndex, items.size());
        List<Item> slides = IntStream.range(0, items.size())
                .mapToObj(i -> toItem(items.get(i), i + 1, items.size()))
                .toList();
        getElement().setPropertyList("items", slides);
        getElement().setProperty("viewerLabel", i18nService.get(ATTACHMENT_LIGHTBOX_TITLE));
        getElement().setProperty("closeLabel", i18nService.get(ATTACHMENT_LIGHTBOX_CLOSE_TOOLTIP));
        getElement().setProperty("previousLabel", i18nService.get(ATTACHMENT_LIGHTBOX_PREV_TOOLTIP));
        getElement().setProperty("nextLabel", i18nService.get(ATTACHMENT_LIGHTBOX_NEXT_TOOLTIP));
        getElement().setProperty("stripLabel", i18nService.get(ATTACHMENT_LIGHTBOX_STRIP_LABEL));
        getElement().setProperty("openExternalLabel", i18nService.get(ATTACHMENT_LIGHTBOX_OPEN_EXTERNAL));
        getElement().setProperty("loadErrorLabel", i18nService.get(ATTACHMENT_LIGHTBOX_LOAD_ERROR));
        getElement().addEventListener("close", _ -> removeFromParent());
        Objects.requireNonNull(UI.getCurrent(), "MediaViewer.open needs a current UI").add(this);
        getElement().callJsFunction("open", startIndex);
    }

    private Item toItem(AttachmentItemDto a, int number, int count) {
        String position = i18nService.get(ATTACHMENT_LIGHTBOX_POSITION, number, count);
        String thumb = MediaItemUtil.resolveThumbnailSrc(a.contentType(), a.url());
        boolean ownPoster = MediaItemUtil.hasOwnPoster(a.contentType());
        if (AttachmentMediaContentType.isEmbedded(a.contentType())) {
            boolean youtube = MediaItemUtil.isYoutube(a);
            String externalUrl = youtube ? YoutubeUtil.watchUrl(YoutubeUtil.extractId(a.url())) : a.url();
            return new Item(KIND_EMBED, a.url(), thumb, a.filename(), position,
                    MediaItemUtil.resolveEmbedUrl(a), MediaItemUtil.embedSandbox(youtube), externalUrl,
                    i18nService.get(ATTACHMENT_LIGHTBOX_PLAY, a.filename()), ownPoster);
        }
        String kind = AttachmentMediaContentType.isUploadedVideo(a.contentType()) ? KIND_VIDEO : KIND_IMAGE;
        return new Item(kind, a.url(), thumb, a.filename(), position, null, null, null, null, ownPoster);
    }
}
