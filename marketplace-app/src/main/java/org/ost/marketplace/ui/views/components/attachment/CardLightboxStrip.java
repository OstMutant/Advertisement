package org.ost.marketplace.ui.views.components.attachment;

import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.html.NativeButton;
import lombok.NonNull;
import org.ost.marketplace.ui.views.utils.LightboxUtil;
import org.ost.platform.attachment.dto.AttachmentItemDto;

import java.util.List;
import java.util.function.IntConsumer;
import java.util.stream.IntStream;

/** Group of thumbnail buttons for the card lightbox, with the current item's button marked as current. */
class CardLightboxStrip extends Div {

    private static final String ARIA_CURRENT = "aria-current";

    private final List<NativeButton> thumbs;

    CardLightboxStrip(@NonNull List<AttachmentItemDto> attachments, @NonNull String label) {
        addClassName("card-lightbox__strip");
        getElement().setAttribute("role", "group");
        getElement().setAttribute("aria-label", label);
        thumbs = attachments.stream().map(CardLightboxStrip::thumbButton).toList();
        thumbs.forEach(this::add);
    }

    void onSelect(@NonNull IntConsumer handler) {
        IntStream.range(0, thumbs.size()).forEach(i -> thumbs.get(i).addClickListener(_ -> handler.accept(i)));
    }

    void setActive(int idx) {
        thumbs.forEach(t -> t.getElement().removeAttribute(ARIA_CURRENT));
        thumbs.get(idx).getElement().setAttribute(ARIA_CURRENT, "true");
    }

    private static NativeButton thumbButton(AttachmentItemDto a) {
        NativeButton button = new NativeButton();
        button.addClassName("card-lightbox__thumb");
        button.getElement().setAttribute("aria-label", a.filename());
        button.add(new Image(LightboxUtil.resolveThumbnailSrc(a.contentType(), a.url()), ""));
        return button;
    }
}
