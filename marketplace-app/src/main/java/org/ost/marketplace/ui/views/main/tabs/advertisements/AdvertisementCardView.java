package org.ost.marketplace.ui.views.main.tabs.advertisements;

import lombok.extern.slf4j.Slf4j;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.html.NativeButton;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.Icon;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.spring.annotation.SpringComponent;
import jakarta.annotation.PostConstruct;
import lombok.*;
import org.ost.marketplace.ui.views.utils.ChipRowUtil;
import org.ost.marketplace.ui.views.utils.HtmlExcerptUtil;
import org.ost.marketplace.ui.views.utils.ShareUtil;
import org.ost.platform.advertisement.dto.AdvertisementInfoDto;
import org.ost.orchestrator.services.AdvertisementSaveService;
import org.ost.marketplace.services.security.AccessEvaluator;
import org.ost.marketplace.services.i18n.I18nService;
import org.ost.marketplace.ui.views.services.AppLinkService;
import org.ost.marketplace.ui.views.services.NotificationService;
import org.ost.platform.core.ComponentFactory;
import org.ost.marketplace.ui.core.UiComponentFactory;
import org.ost.marketplace.ui.core.Configurable;
import org.ost.marketplace.ui.views.rules.I18nParams;
import org.ost.marketplace.ui.core.Initialization;
import org.ost.marketplace.ui.views.components.EntityMetaPanel;
import org.ost.marketplace.ui.views.main.tabs.advertisements.overlay.AdvertisementOverlay;
import org.ost.marketplace.ui.views.components.buttons.action.DeleteActionButton;
import org.ost.marketplace.ui.views.components.buttons.action.EditActionButton;
import org.ost.marketplace.ui.views.components.buttons.action.ShareActionButton;
import org.ost.marketplace.ui.views.components.dialogs.ConfirmActionDialog;

import org.ost.orchestrator.services.AttachmentMediaService;
import org.ost.platform.attachment.model.AttachmentMediaContentType;
import org.ost.marketplace.ui.views.components.attachment.AttachmentGalleryService;
import org.ost.platform.core.model.EntityRef;
import org.ost.platform.core.model.EntityType;
import org.springframework.context.annotation.Scope;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

import static org.ost.marketplace.services.i18n.I18nKey.*;

/** Advertisement list card: the title is a button stretched over the whole card to open the ad overlay; the thumbnail and the action buttons are separate buttons above it. */
@Slf4j
@SpringComponent
@Scope("prototype")
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public class AdvertisementCardView extends HorizontalLayout
        implements Configurable<AdvertisementCardView, AdvertisementCardView.Parameters>, I18nParams, Initialization<AdvertisementCardView> {

    /** Every field is @NonNull: the card cannot be built without its advertisement or the callbacks it fires on update and list change. */
    @Value @lombok.Builder
    public static class Parameters {
        @NonNull AdvertisementInfoDto             ad;
        @NonNull Consumer<AdvertisementInfoDto>   onUpdated;
        @NonNull Runnable                         onListChanged;
        @NonNull Runnable                         onClosed;
    }

    @Getter
    private final transient I18nService                               i18nService;
    private final transient NotificationService                       notificationService;
    private final transient AdvertisementSaveService                    advertisementSaveService;
    private final transient AttachmentMediaService                       attachmentMediaService;
    private final transient ComponentFactory<AttachmentGalleryService> galleryServiceFactory;
    private final transient UiComponentFactory<EntityMetaPanel, EntityMetaPanel.Parameters>        metaPanelFactory;
    private final transient AccessEvaluator                            access;
    private final transient AdvertisementOverlay                       overlay;
    private final transient AppLinkService                             appLinkService;

    @Override
    @PostConstruct
    public AdvertisementCardView init() {
        addClassName("advertisement-card");
        setTestId("advertisement-card");
        return this;
    }

    @Override
    public AdvertisementCardView configure(Parameters p) {
        AdvertisementInfoDto           ad            = p.getAd();
        Consumer<AdvertisementInfoDto> onUpdated     = p.getOnUpdated();
        Runnable                       onListChanged = p.getOnListChanged();
        Runnable                       onClosed      = p.getOnClosed();

        getElement().setAttribute("data-ad-id", String.valueOf(ad.getId()));
        addClassName("advertisement-card--" + ad.getAdKind().name().toLowerCase());

        NativeButton thumbnail = createThumbnail(ad);
        if (thumbnail != null) add(thumbnail);
        add(createContent(ad, onUpdated, onListChanged, onClosed));

        return this;
    }

    private NativeButton createThumbnail(AdvertisementInfoDto ad) {
        if (ad.getMediaUrl() == null) {
            return null;
        }
        NativeButton wrapper = new NativeButton();
        wrapper.addClassName("advertisement-thumbnail-wrapper");
        wrapper.getElement().setAttribute("aria-label", getValue(ADVERTISEMENT_CARD_THUMBNAIL_OPEN));

        if (AttachmentMediaContentType.isUploadedVideo(ad.getMediaContentType())) {
            wrapper.addClassName("advertisement-thumbnail-wrapper--video");
            Icon playIcon = VaadinIcon.PLAY_CIRCLE_O.create();
            playIcon.addClassName("advertisement-thumbnail-play");
            wrapper.add(playIcon);
        } else {
            Image img = new Image(ad.getMediaUrl(), ad.getTitle());
            img.addClassName("advertisement-thumbnail");
            img.getElement().setAttribute("loading", "lazy");
            img.getElement().setAttribute("decoding", "async");
            wrapper.add(img);
        }

        if (ad.getMediaCount() != null && ad.getMediaCount() > 1) {
            Icon cameraIcon = VaadinIcon.CAMERA.create();
            cameraIcon.getElement().setAttribute("aria-hidden", "true");
            Span visibleCount = new Span(String.valueOf(ad.getMediaCount()));
            visibleCount.getElement().setAttribute("aria-hidden", "true");
            Span hiddenCount = new Span(getValue(ADVERTISEMENT_CARD_THUMBNAIL_COUNT, ad.getMediaCount()));
            hiddenCount.addClassName("visually-hidden-text");
            String badgeId = "advertisement-thumbnail-badge-" + ad.getId();
            hiddenCount.setId(badgeId);
            Span badge = new Span(cameraIcon, visibleCount, hiddenCount);
            badge.addClassName("advertisement-thumbnail-badge");
            wrapper.add(badge);
            wrapper.getElement().setAttribute("aria-describedby", badgeId);
        }
        wrapper.addClickListener(_ -> {
            if (attachmentMediaService.isAvailable()) {
                galleryServiceFactory.get().openMediaViewer(new EntityRef(EntityType.ADVERTISEMENT, ad.getId()));
            } else {
                notificationService.error(ADVERTISEMENT_CARD_NOTIFICATION_MEDIA_UNAVAILABLE);
            }
        });
        return wrapper;
    }

    private VerticalLayout createContent(AdvertisementInfoDto ad, Consumer<AdvertisementInfoDto> onUpdated,
                                          Runnable onListChanged, Runnable onClosed) {
        Span spacer = new Span();

        HorizontalLayout bottom = new HorizontalLayout(
                createMetaPanel(ad),
                createActions(ad, onUpdated, onListChanged, onClosed)
        );
        bottom.setWidthFull();
        bottom.setAlignItems(Alignment.END);
        bottom.setJustifyContentMode(JustifyContentMode.BETWEEN);

        VerticalLayout content = new VerticalLayout(createTitle(ad, onUpdated, onClosed), createDescription(ad), spacer);
        content.addClassName("advertisement-content");
        content.setPadding(false);
        content.setSpacing(false);
        content.setFlexGrow(1, spacer);

        Div categoriesLine = createCategoriesLine(ad);
        if (categoriesLine != null) content.add(categoriesLine);
        Div cityLine = createCityLine(ad);
        if (cityLine != null) content.add(cityLine);
        content.add(createAdKindBadge(ad));
        content.add(bottom);
        return content;
    }

    private Div createCategoriesLine(AdvertisementInfoDto ad) {
        if (ad.getCategoryNames() == null || ad.getCategoryNames().isEmpty()) return null;
        return ChipRowUtil.labelled(getValue(ADVERTISEMENT_CARD_CATEGORIES), ad.getCategoryNames(),
                "advertisement-card-chip-row", "advertisement-category-chip");
    }

    private Div createCityLine(AdvertisementInfoDto ad) {
        if (ad.getCityName() == null) return null;
        return ChipRowUtil.labelled(getValue(ADVERTISEMENT_CARD_CITY), List.of(ad.getCityName()),
                "advertisement-card-chip-row", "advertisement-city-chip");
    }

    private Span createAdKindBadge(AdvertisementInfoDto ad) {
        Span badge = new Span(getValue(forAdKind(ad.getAdKind())));
        badge.addClassName("advertisement-ad-kind-badge");
        badge.addClassName("advertisement-ad-kind-badge--" + ad.getAdKind().name().toLowerCase());
        return badge;
    }

    private H3 createTitle(AdvertisementInfoDto ad, Consumer<AdvertisementInfoDto> onUpdated, Runnable onClosed) {
        NativeButton open = new NativeButton(ad.getTitle(), _ -> overlay.openForView(ad, onUpdated, onClosed));
        open.addClassName("advertisement-title-button");
        H3 title = new H3(open);
        title.addClassName("advertisement-title");
        return title;
    }

    private Div createDescription(AdvertisementInfoDto ad) {
        String text = HtmlExcerptUtil.plainText(ad.getDescription());
        if (text.isBlank()) return new Div();

        Div description = new Div();
        description.addClassName("advertisement-description");
        description.addClassName("advertisement-description--truncated");
        description.setTestId("advertisement-card-description");
        description.setText(text);

        Div wrapper = new Div(description);
        wrapper.addClassName("advertisement-description-wrapper");
        return wrapper;
    }

    private EntityMetaPanel createMetaPanel(AdvertisementInfoDto ad) {
        return metaPanelFactory.build(EntityMetaPanel.Parameters.card(
                Objects.requireNonNullElse(ad.getCreatedByUserName(), "—"),
                ad.getCreatedByUserEmail(), ad.getCreatedAt(), ad.getUpdatedAt()));
    }

    private HorizontalLayout createActions(AdvertisementInfoDto ad, Consumer<AdvertisementInfoDto> onUpdated,
                                            Runnable onListChanged, Runnable onClosed) {
        boolean canOperate = access.canOperate(ad.getOwnerUserId());

        Button edit   = createEditButton(ad, onUpdated, onClosed, canOperate);
        Button delete = createDeleteButton(ad, onListChanged, canOperate);
        Button share  = createShareButton(ad);

        HorizontalLayout actions = new HorizontalLayout(edit, delete, share);
        actions.addClassName("advertisement-actions");
        return actions;
    }

    private Button createShareButton(AdvertisementInfoDto ad) {
        return new ShareActionButton(getValue(ADVERTISEMENT_CARD_BUTTON_SHARE),
                () -> ShareUtil.share(this, appLinkService.advertisementUrl(ad.getId()), ad.getTitle(),
                        () -> notificationService.success(ADVERTISEMENT_CARD_NOTIFICATION_LINK_COPIED)),
                "advertisement-share", true);
    }

    private Button createEditButton(AdvertisementInfoDto ad, Consumer<AdvertisementInfoDto> onUpdated,
                                     Runnable onClosed, boolean visible) {
        Button edit = new EditActionButton(getValue(ADVERTISEMENT_CARD_BUTTON_EDIT),
                () -> overlay.openForEdit(ad, onUpdated, onClosed), "advertisement-edit", true);
        edit.setVisible(visible);
        return edit;
    }

    private Button createDeleteButton(AdvertisementInfoDto ad, Runnable onListChanged, boolean visible) {
        Button delete = new DeleteActionButton(getValue(ADVERTISEMENT_CARD_BUTTON_DELETE),
                () -> confirmAndDelete(ad, onListChanged), "advertisement-delete", true);
        delete.setVisible(visible);
        return delete;
    }

    private void confirmAndDelete(AdvertisementInfoDto ad, Runnable onListChanged) {
        new ConfirmActionDialog(
                getValue(ADVERTISEMENT_VIEW_CONFIRM_DELETE_TITLE),
                getValue(ADVERTISEMENT_VIEW_CONFIRM_DELETE_TEXT, ad.getTitle(), ad.getId()),
                getValue(ADVERTISEMENT_VIEW_CONFIRM_DELETE_BUTTON),
                getValue(ADVERTISEMENT_VIEW_CONFIRM_CANCEL_BUTTON),
                () -> {
                    try {
                        advertisementSaveService.delete(ad.getId(), access.getCurrentUserId(), ad.getVersion());
                        notificationService.success(ADVERTISEMENT_VIEW_NOTIFICATION_DELETED);
                        onListChanged.run();
                    } catch (Exception e) {
                        log.error("Failed to delete advertisement", e);
                        notificationService.failure(ADVERTISEMENT_VIEW_NOTIFICATION_DELETE_ERROR, e);
                    }
                }
        ).open();
    }
}
