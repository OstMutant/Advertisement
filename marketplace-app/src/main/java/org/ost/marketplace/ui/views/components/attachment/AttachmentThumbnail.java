package org.ost.marketplace.ui.views.components.attachment;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.html.ListItem;
import com.vaadin.flow.component.html.NativeButton;
import com.vaadin.flow.component.icon.Icon;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.spring.annotation.SpringComponent;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.ost.marketplace.services.i18n.I18nService;
import org.ost.marketplace.ui.views.components.buttons.UiIconButton;
import org.ost.marketplace.ui.views.utils.MediaItemUtil;
import org.ost.platform.attachment.dto.AttachmentItemDto;
import org.ost.platform.attachment.dto.TempAttachmentDto;
import org.ost.platform.attachment.model.AttachmentMediaContentType;
import org.springframework.context.annotation.Scope;

import static org.ost.marketplace.services.i18n.I18nKey.*;

/** Thumbnail list item with an open button (view) or a delete button that removes it from its parent (edit). */
@SpringComponent
@Scope("prototype")
@RequiredArgsConstructor
public class AttachmentThumbnail extends ListItem {

    private final transient I18nService i18nService;

    @PostConstruct
    void init() {
        addClassName("attachment-gallery__item");
    }

    AttachmentThumbnail configureForView(AttachmentItemDto a, Runnable onOpen) {
        add(openButton(a.filename(), a.contentType(), a.url(), onOpen));
        return this;
    }

    AttachmentThumbnail configureForEdit(AttachmentItemDto a, Runnable onOpen, Runnable onDelete) {
        add(openButton(a.filename(), a.contentType(), a.url(), onOpen), deleteButton(a.filename(), onDelete));
        return this;
    }

    AttachmentThumbnail configureForTemp(TempAttachmentDto temp, Runnable onOpen, Runnable onDelete) {
        add(openButton(temp.filename(), temp.contentType(), temp.tempUrl(), onOpen), deleteButton(temp.filename(), onDelete));
        return this;
    }

    private static NativeButton openButton(String filename, String contentType, String url, Runnable onOpen) {
        NativeButton open = new NativeButton();
        open.addClassName("attachment-gallery__open");
        open.getElement().setAttribute("aria-label", filename);
        open.add(buildImage(contentType, url, ""));
        if (AttachmentMediaContentType.isVideo(contentType) && MediaItemUtil.hasOwnPoster(contentType)) open.add(playIcon());
        open.addClickListener(_ -> onOpen.run());
        return open;
    }

    private static Image buildImage(String contentType, String url, String alt) {
        Image img = new Image(MediaItemUtil.resolveThumbnailSrc(contentType, url), alt);
        img.addClassName("attachment-gallery__image");
        return img;
    }

    private Button deleteButton(String filename, Runnable onDelete) {
        UiIconButton btn = new UiIconButton(i18nService.get(ATTACHMENT_GALLERY_REMOVE_TOOLTIP, filename), VaadinIcon.CLOSE_SMALL.create());
        btn.addThemeVariants(ButtonVariant.LUMO_ERROR);
        btn.addClassName("attachment-gallery__delete-btn");
        btn.addClickListener(_ -> {
            this.removeFromParent();
            onDelete.run();
        });
        return btn;
    }

    private static Icon playIcon() {
        Icon i = VaadinIcon.PLAY_CIRCLE_O.create();
        i.addClassName("attachment-gallery__play-icon");
        return i;
    }
}
