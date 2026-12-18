package org.ost.marketplace.ui.views.components.attachment;

import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.spring.annotation.SpringComponent;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.ost.marketplace.services.i18n.I18nService;
import org.ost.platform.core.ComponentFactory;
import org.ost.marketplace.ui.views.components.buttons.UiIconButton;
import org.ost.platform.attachment.dto.AttachmentItemDto;
import org.springframework.context.annotation.Scope;

import java.util.List;

import static org.ost.marketplace.services.i18n.I18nKey.*;

/** Card-style lightbox dialog over a list of attachments, with prev/next and thumbnail navigation. */
@SpringComponent
@Scope("prototype")
@RequiredArgsConstructor
public class CardMediaLightbox {

    private final I18nService i18nService;
    private final ComponentFactory<CardLightboxViewer> viewerFactory;

    public void open(@NonNull List<AttachmentItemDto> attachments, int startIndex) {
        int[] idx = {startIndex};

        CardLightboxViewer viewer = viewerFactory.get();
        CardLightboxStrip  strip  = new CardLightboxStrip(attachments, i18nService.get(ATTACHMENT_LIGHTBOX_STRIP_LABEL));
        strip.onSelect(fi -> { idx[0] = fi; navigate(viewer, strip, attachments, fi); });

        viewer.onPrev(() -> { idx[0] = (idx[0] - 1 + attachments.size()) % attachments.size(); navigate(viewer, strip, attachments, idx[0]); });
        viewer.onNext(() -> { idx[0] = (idx[0] + 1) % attachments.size();                      navigate(viewer, strip, attachments, idx[0]); });
        viewer.setNavVisible(attachments.size() > 1);

        VerticalLayout content = new VerticalLayout(viewer, strip);
        content.addClassName("card-lightbox__content");
        content.setPadding(false);
        content.setAlignItems(FlexComponent.Alignment.CENTER);

        CardLightboxDialog dialog = new CardLightboxDialog(i18nService.get(ATTACHMENT_LIGHTBOX_TITLE));
        UiIconButton closeBtn = new UiIconButton(i18nService.get(ATTACHMENT_LIGHTBOX_CLOSE_TOOLTIP), VaadinIcon.CLOSE.create());
        closeBtn.addClickListener(_ -> dialog.close());
        closeBtn.addClassName("card-lightbox__close");
        dialog.add(closeBtn, content);

        navigate(viewer, strip, attachments, idx[0]);
        dialog.open();
    }

    private static void navigate(CardLightboxViewer viewer, CardLightboxStrip strip,
                                  List<AttachmentItemDto> attachments, int idx) {
        viewer.update(attachments.get(idx));
        strip.setActive(idx);
    }
}
