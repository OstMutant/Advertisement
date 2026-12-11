package org.ost.marketplace.ui.views.main.tabs.providers.overlay;

import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.spring.annotation.SpringComponent;
import lombok.Getter;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.ost.marketplace.services.i18n.I18nService;
import org.ost.marketplace.services.i18n.LocaleProvider;
import org.ost.marketplace.services.security.AccessEvaluator;
import org.ost.marketplace.ui.core.Configurable;
import org.ost.marketplace.ui.core.UiComponentFactory;
import org.ost.marketplace.ui.views.components.ContactRevealPanel;
import org.ost.marketplace.ui.views.components.EntityMetaPanel;
import org.ost.marketplace.ui.views.components.FeedbackPanel;
import org.ost.marketplace.ui.views.components.buttons.UiIconButton;
import org.ost.marketplace.ui.views.components.overlay.AbstractViewOverlayModeHandler;
import org.ost.marketplace.ui.views.main.tabs.providers.ProviderProfileDeleteUtil;
import org.ost.marketplace.ui.views.rules.I18nParams;
import org.ost.marketplace.ui.views.services.AppLinkService;
import org.ost.marketplace.ui.views.services.NotificationService;
import org.ost.marketplace.ui.views.utils.CreationChannelBadgeUtil;
import org.ost.marketplace.ui.views.utils.HtmlExcerptUtil;
import org.ost.marketplace.ui.views.utils.ShareUtil;
import org.ost.marketplace.ui.views.utils.TaxonChipRowUtil;
import org.ost.orchestrator.services.CreationChannelService;
import org.ost.orchestrator.services.ProviderProfileSaveService;
import org.ost.orchestrator.services.TaxonLookupService;
import org.ost.platform.core.model.CreationChannel;
import org.ost.platform.core.model.EntityRef;
import org.ost.platform.core.model.EntityType;
import org.ost.platform.providerprofile.dto.ProviderProfileDto;
import org.ost.platform.taxon.model.TaxonType;
import org.springframework.context.annotation.Scope;

import static org.ost.marketplace.services.i18n.I18nKey.*;

/** Read-only provider profile view in the public catalog; onEdit switches the owning overlay to Edit mode and renders no form itself. */
@SpringComponent
@Scope("prototype")
@RequiredArgsConstructor
public class ProviderProfileCatalogViewModeHandler extends AbstractViewOverlayModeHandler
        implements Configurable<ProviderProfileCatalogViewModeHandler, ProviderProfileCatalogViewModeHandler.Parameters>, I18nParams {

    private static final String OVERLAY_VIEW_CARD = "overlay__view-card";

    /** All fields are @NonNull; the view carries an edit and a deleted callback and no save or cancel, since it never writes. */
    @Value
    @lombok.Builder
    public static class Parameters {
        @NonNull ProviderProfileDto profile;
        @NonNull Runnable           onEdit;
        @NonNull Runnable           onDeleted;
        @NonNull Runnable           onClose;
    }

    private final AccessEvaluator            access;
    @Getter
    private final I18nService                i18nService;
    private final ProviderProfileSaveService providerProfileSaveService;
    private final TaxonLookupService         taxonLookupService;
    private final CreationChannelService     creationChannelService;
    private final LocaleProvider             localeProvider;
    private final AppLinkService             appLinkService;
    private final NotificationService        notificationService;
    private final UiComponentFactory<EntityMetaPanel, EntityMetaPanel.Parameters> metaPanelFactory;
    private final UiComponentFactory<ContactRevealPanel, ContactRevealPanel.Parameters> contactRevealPanelFactory;
    private final UiComponentFactory<FeedbackPanel, FeedbackPanel.Parameters> feedbackPanelFactory;

    private Parameters params;

    @Override
    public ProviderProfileCatalogViewModeHandler configure(Parameters p) {
        this.params = p;
        return this;
    }

    @Override
    protected Div buildPrimaryContent() {
        ProviderProfileDto profile = params.getProfile();

        Span kindBadge = new Span(getValue(forProviderKind(profile.getKind())));
        kindBadge.addClassName("provider-profile-kind-badge");
        kindBadge.addClassName("provider-profile-kind-badge--" + profile.getKind().name().toLowerCase());

        Div cardHeader = new Div(VaadinIcon.BRIEFCASE.create(), new Span(getValue(PROVIDER_PROFILE_OVERLAY_SECTION_LABEL)));
        cardHeader.addClassName("overlay__view-card-header");

        Div about = new Div();
        about.addClassName("overlay__view-description");
        about.getElement().setProperty("innerHTML", profile.getAbout() != null ? profile.getAbout() : "");

        Div textCard = new Div(cardHeader, about);
        textCard.addClassName(OVERLAY_VIEW_CARD);

        var taxons = taxonLookupService.getForEntity(EntityType.PROVIDER_PROFILE, profile.getId(), localeProvider.getCurrentLocale());
        TaxonChipRowUtil.buildChipRow(textCard, taxons, TaxonType.CATEGORY, "provider-profile-categories-chips",
                "provider-profile-category-chip", getValue(PROVIDER_PROFILE_OVERLAY_FIELD_CATEGORIES));
        TaxonChipRowUtil.buildChipRow(textCard, taxons, TaxonType.CITY, "provider-profile-city-chips",
                "provider-profile-city-chip", getValue(PROVIDER_PROFILE_OVERLAY_FIELD_CITY));
        textCard.add(kindBadge);
        if (access.isPrivileged()) {
            creationChannelService.findForProviderProfile(access.getCurrentUserId(), profile.getId())
                    .filter(CreationChannel.API::equals)
                    .ifPresent(_ -> textCard.add(CreationChannelBadgeUtil.build(getValue(ENTRY_CREATED_VIA_API))));
        }

        ContactRevealPanel contactPanel = contactRevealPanelFactory.build(ContactRevealPanel.Parameters.builder()
                .entityRef(new EntityRef(EntityType.PROVIDER_PROFILE, profile.getId()))
                .build());
        contactPanel.addClassName(OVERLAY_VIEW_CARD);

        FeedbackPanel feedbackPanel = feedbackPanelFactory.build(FeedbackPanel.Parameters.builder()
                .entityRef(new EntityRef(EntityType.PROVIDER_PROFILE, profile.getId()))
                .ownerUserId(profile.getActorId())
                .build());
        feedbackPanel.addClassName(OVERLAY_VIEW_CARD);

        Div viewBody = new Div(textCard, contactPanel, feedbackPanel,
                metaPanelFactory.build(EntityMetaPanel.Parameters.overlay(profile.getCreatedAt(), profile.getUpdatedAt())));
        viewBody.addClassName("overlay__view-body");
        return viewBody;
    }

    @Override
    protected Div buildHeaderActions() {
        ProviderProfileDto profile = params.getProfile();

        UiIconButton shareButton = new UiIconButton(getValue(PROVIDERS_CATALOG_OVERLAY_SHARE), VaadinIcon.SHARE.create());
        shareButton.addClassName("overlay__view-share");
        shareButton.addClickListener(_ -> ShareUtil.share(shareButton, appLinkService.providerProfileUrl(profile.getId()),
                HtmlExcerptUtil.plainText(profile.getAbout()), () -> notificationService.success(PROVIDERS_CARD_NOTIFICATION_LINK_COPIED)));

        UiIconButton editButton = new UiIconButton(getValue(PROVIDER_PROFILE_VIEW_BUTTON_EDIT), VaadinIcon.EDIT.create());
        editButton.addClassName("overlay__view-edit");
        editButton.addClickListener(_ -> params.getOnEdit().run());
        editButton.setVisible(access.canEditUserAccount(profile.getActorId()));

        UiIconButton deleteButton = new UiIconButton(getValue(PROVIDERS_CATALOG_OVERLAY_DELETE), VaadinIcon.TRASH.create());
        deleteButton.addClassName("overlay__view-delete");
        deleteButton.addClickListener(_ -> confirmAndDelete(profile));
        deleteButton.setVisible(access.canEditUserAccount(profile.getActorId()));

        UiIconButton closeButton = new UiIconButton(getValue(MAIN_TAB_PROVIDERS), VaadinIcon.CLOSE.create());
        closeButton.addClickListener(_ -> params.getOnClose().run());

        return new Div(shareButton, editButton, deleteButton, closeButton);
    }

    private void confirmAndDelete(ProviderProfileDto profile) {
        ProviderProfileDeleteUtil.confirmAndDelete(i18nService, notificationService, providerProfileSaveService, access, profile, params.getOnDeleted());
    }
}
