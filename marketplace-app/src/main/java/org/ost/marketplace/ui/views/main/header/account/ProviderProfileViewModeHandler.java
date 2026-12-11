package org.ost.marketplace.ui.views.main.header.account;

import lombok.extern.slf4j.Slf4j;
import com.vaadin.flow.component.Component;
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
import org.ost.marketplace.ui.views.components.EntityMetaPanel;
import org.ost.marketplace.ui.views.components.audit.EntityActivityOverlay;
import org.ost.marketplace.ui.views.components.buttons.UiIconButton;
import org.ost.marketplace.ui.views.components.buttons.UiPrimaryButton;
import org.ost.marketplace.ui.views.components.overlay.AbstractViewOverlayModeHandler;
import org.ost.marketplace.ui.views.components.overlay.BreadcrumbStep;
import org.ost.marketplace.ui.views.components.dialogs.ConfirmActionDialog;
import org.ost.marketplace.ui.views.rules.I18nParams;
import org.ost.marketplace.ui.views.services.NotificationService;
import org.ost.marketplace.ui.views.utils.CreationChannelBadgeUtil;
import org.ost.marketplace.ui.views.utils.TaxonChipRowUtil;
import org.ost.orchestrator.services.AuditQueryService;
import org.ost.orchestrator.services.ContactAccessService;
import org.ost.orchestrator.services.CreationChannelService;
import org.ost.orchestrator.services.ProviderProfileReadService;
import org.ost.orchestrator.services.ProviderProfileSaveService;
import org.ost.orchestrator.services.TaxonLookupService;
import org.ost.platform.contact.dto.ContactInfoDto;
import org.ost.platform.contact.dto.ContactViewCountDto;
import org.ost.platform.contact.model.ContactChannel;
import org.ost.platform.core.model.CreationChannel;
import org.ost.platform.core.model.EntityRef;
import org.ost.platform.core.model.EntityType;
import org.ost.platform.providerprofile.dto.ProviderProfileDto;
import org.ost.platform.taxon.model.TaxonType;
import org.springframework.context.annotation.Scope;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.ost.marketplace.services.i18n.I18nKey.*;

/** Provider Profile section in View mode, the default entry point; shows an empty state with Create when no profile exists. */
@Slf4j
@SpringComponent
@Scope("prototype")
@RequiredArgsConstructor
public class ProviderProfileViewModeHandler extends AbstractViewOverlayModeHandler
        implements Configurable<ProviderProfileViewModeHandler, ProviderProfileViewModeHandler.Parameters>, I18nParams {

    /** Carries an edit and a deleted callback instead of save and cancel, since this view mode never saves. */
    @Value
    @lombok.Builder
    public static class Parameters {
        @NonNull Long targetUserId;
        @NonNull Runnable onEdit;
        @NonNull Runnable onDeleted;
        @NonNull Runnable onClose;
        @NonNull Component tabBar;
        @NonNull List<BreadcrumbStep> breadcrumbSteps;
    }

    private final ProviderProfileSaveService providerProfileSaveService;
    private final ProviderProfileReadService providerProfileReadService;
    private final AccessEvaluator            access;
    private final NotificationService        notificationService;
    private final UiComponentFactory<EntityMetaPanel, EntityMetaPanel.Parameters> metaPanelFactory;
    private final ContactAccessService       contactService;
    private final AuditQueryService          auditQueryService;
    private final EntityActivityOverlay      entityActivityOverlay;
    private final TaxonLookupService         taxonLookupService;
    private final CreationChannelService     creationChannelService;
    private final LocaleProvider             localeProvider;
    @Getter
    private final I18nService                i18nService;

    private Parameters params;
    private ProviderProfileDto profile;

    @Override
    public ProviderProfileViewModeHandler configure(Parameters p) {
        this.params = p;
        return this;
    }

    @Override
    protected Div buildPrimaryContent() {
        profile = providerProfileReadService.findByActorId(params.getTargetUserId()).orElse(null);

        Div cardHeader = new Div(VaadinIcon.BRIEFCASE.create(), new Span(getValue(PROVIDER_PROFILE_OVERLAY_SECTION_LABEL)));
        cardHeader.addClassName("overlay__view-card-header");

        Div card = profile == null ? buildEmptyCard(cardHeader) : buildProfileCard(cardHeader, profile);
        card.addClassName("overlay__view-card");

        Div body = new Div(params.getTabBar(), card);
        body.addClassName("overlay__view-body");
        if (profile != null && contactService.isAvailable()) {
            Div contactCard = buildContactViewsBlock(profile.getId());
            contactCard.addClassName("overlay__view-card");
            body.add(contactCard);
        }
        return body;
    }

    private Div buildEmptyCard(Div cardHeader) {
        Span emptyText = new Span(getValue(PROVIDER_PROFILE_VIEW_EMPTY_TEXT));
        emptyText.addClassName("provider-profile-view-empty-text");
        return new Div(cardHeader, emptyText);
    }

    private Div buildProfileCard(Div cardHeader, ProviderProfileDto profile) {
        Span kindBadge = new Span(getValue(forProviderKind(profile.getKind())));
        kindBadge.addClassName("provider-profile-kind-badge");
        kindBadge.addClassName("provider-profile-kind-badge--" + profile.getKind().name().toLowerCase());

        Div about = new Div();
        about.addClassName("overlay__view-description");
        about.getElement().setProperty("innerHTML", profile.getAbout() != null ? profile.getAbout() : "");

        Div card = new Div(cardHeader, about);
        var taxons = taxonLookupService.getForEntity(EntityType.PROVIDER_PROFILE, profile.getId(), localeProvider.getCurrentLocale());
        TaxonChipRowUtil.buildChipRow(card, taxons, TaxonType.CATEGORY, "provider-profile-categories-chips",
                "provider-profile-category-chip", getValue(PROVIDER_PROFILE_OVERLAY_FIELD_CATEGORIES));
        TaxonChipRowUtil.buildChipRow(card, taxons, TaxonType.CITY, "provider-profile-city-chips",
                "provider-profile-city-chip", getValue(PROVIDER_PROFILE_OVERLAY_FIELD_CITY));
        card.add(kindBadge);
        if (access.isPrivileged()) {
            creationChannelService.findForProviderProfile(access.getCurrentUserId(), profile.getId())
                    .filter(CreationChannel.API::equals)
                    .ifPresent(_ -> card.add(CreationChannelBadgeUtil.build(getValue(ENTRY_CREATED_VIA_API))));
        }
        card.add(metaPanelFactory.build(EntityMetaPanel.Parameters.overlay(profile.getCreatedAt(), profile.getUpdatedAt())));
        return card;
    }

    private Div buildContactViewsBlock(Long profileId) {
        Map<ContactChannel, Long> counts = contactService.countViewsThisMonth(access.getCurrentUserId(), EntityType.PROVIDER_PROFILE, profileId, params.getTargetUserId()).stream()
                .collect(Collectors.toMap(ContactViewCountDto::channel, ContactViewCountDto::count));
        ContactInfoDto contact = contactService.find(EntityType.PROVIDER_PROFILE, profileId).orElse(null);

        Div block = new Div();
        block.addClassName("provider-profile-contact-views");
        Div header = new Div(VaadinIcon.PHONE.create(), new Span(getValue(CONTACT_SECTION_LABEL)));
        header.addClassName("overlay__view-card-header");
        block.add(header);
        Span label = new Span(getValue(PROVIDER_PROFILE_VIEW_CONTACT_VIEWS_LABEL));
        label.addClassName("provider-profile-contact-views-label");
        block.add(label);
        if (contact != null) {
            for (var entry : contact.presentChannels()) {
                ContactChannel channel = entry.getKey();
                String value = entry.getValue();
                switch (channel) {
                    case PHONE -> block.add(buildContactViewRow("provider-profile-contact-views-phone", getValue(PROVIDER_PROFILE_VIEW_CONTACT_VIEWS_PHONE), value, counts.getOrDefault(channel, 0L)));
                    case TELEGRAM -> block.add(buildContactViewRow("provider-profile-contact-views-telegram", getValue(PROVIDER_PROFILE_VIEW_CONTACT_VIEWS_TELEGRAM), value, counts.getOrDefault(channel, 0L)));
                    case VIBER -> block.add(buildContactViewRow("provider-profile-contact-views-viber", getValue(PROVIDER_PROFILE_VIEW_CONTACT_VIEWS_VIBER), value, counts.getOrDefault(channel, 0L)));
                }
            }
        }
        return block;
    }

    private static Div buildContactViewRow(String cssClass, String label, String value, long count) {
        Div row = new Div();
        row.addClassName(cssClass);
        row.add(new Span(label + ": " + value + " (" + count + ")"));
        return row;
    }

    @Override
    protected Div buildHeaderActions() {
        boolean canEdit = access.canEditUserAccount(params.getTargetUserId());

        UiPrimaryButton editButton = new UiPrimaryButton(getValue(profile == null
                ? PROVIDER_PROFILE_VIEW_BUTTON_CREATE : PROVIDER_PROFILE_VIEW_BUTTON_EDIT));
        editButton.addClickListener(_ -> params.getOnEdit().run());
        editButton.setVisible(canEdit);

        UiIconButton closeButton = new UiIconButton(getValue(HEADER_HOME), VaadinIcon.CLOSE.create());
        closeButton.addClickListener(_ -> params.getOnClose().run());

        Div actions = new Div(editButton);
        if (profile != null) {
            if (auditQueryService.isAvailable()) {
                actions.add(buildHistoryButton());
            }
            UiIconButton deleteButton = new UiIconButton(getValue(PROVIDER_PROFILE_VIEW_BUTTON_DELETE), VaadinIcon.TRASH.create());
            deleteButton.addClassName("provider-profile-delete-button");
            deleteButton.addClickListener(_ -> confirmAndDelete(profile));
            deleteButton.setVisible(canEdit);
            actions.add(deleteButton);
        }
        actions.add(closeButton);
        return actions;
    }

    // Opens the read-only history of the profile.
    private UiIconButton buildHistoryButton() {
        UiIconButton historyBtn = new UiIconButton(getValue(PROVIDER_PROFILE_ACTIVITY_BUTTON), VaadinIcon.CLOCK.create());
        historyBtn.addClassName("provider-profile-history-button");
        historyBtn.addClickListener(_ -> entityActivityOverlay.openFor(EntityActivityOverlay.Parameters.builder()
                .entityRef(new EntityRef(EntityType.PROVIDER_PROFILE, profile.getId()))
                .userId(access.getCurrentUserId())
                .canOperate(false)
                .parentSteps(params.getBreadcrumbSteps())
                .parentFormLabel(getValue(PROVIDER_PROFILE_OVERLAY_SECTION_LABEL))
                .currentLabelKey(PROVIDER_PROFILE_ACTIVITY_BUTTON)
                .onRestoreRequested(_ -> { })
                .build()));
        return historyBtn;
    }

    private void confirmAndDelete(ProviderProfileDto profile) {
        new ConfirmActionDialog(
                getValue(PROVIDER_PROFILE_VIEW_CONFIRM_DELETE_TITLE),
                getValue(PROVIDER_PROFILE_VIEW_CONFIRM_DELETE_TEXT),
                getValue(PROVIDER_PROFILE_VIEW_CONFIRM_DELETE_BUTTON),
                getValue(PROVIDER_PROFILE_VIEW_CONFIRM_CANCEL_BUTTON),
                () -> {
                    try {
                        providerProfileSaveService.delete(profile.getId(), access.getCurrentUserId(), profile.getVersion());
                        notificationService.success(PROVIDER_PROFILE_VIEW_NOTIFICATION_DELETED);
                        params.getOnDeleted().run();
                    } catch (Exception e) {
                        log.error("Failed to delete provider profile", e);
                        notificationService.failure(PROVIDER_PROFILE_VIEW_NOTIFICATION_DELETE_ERROR, e);
                    }
                }
        ).open();
    }
}
