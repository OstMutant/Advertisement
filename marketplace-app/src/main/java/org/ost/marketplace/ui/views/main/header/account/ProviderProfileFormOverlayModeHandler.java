package org.ost.marketplace.ui.views.main.header.account;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.combobox.MultiSelectComboBox;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.radiobutton.RadioButtonGroup;
import com.vaadin.flow.spring.annotation.SpringComponent;
import lombok.Getter;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.ost.orchestrator.services.AuditQueryService;
import org.ost.orchestrator.services.ContactAccessService;
import org.ost.orchestrator.services.ProviderProfileSaveService;
import org.ost.orchestrator.services.TaxonCatalogService;
import org.ost.platform.audit.dto.AuditSnapshotContentDto;
import org.ost.platform.contact.dto.ContactInfoDto;
import org.ost.platform.providerprofile.dto.ProviderProfileDto;
import org.ost.platform.providerprofile.dto.ProviderProfileSaveDto;
import org.ost.platform.providerprofile.dto.ProviderProfileSnapshotDto;
import org.ost.platform.providerprofile.model.ProviderKind;
import org.ost.marketplace.services.security.AccessEvaluator;
import org.ost.marketplace.services.i18n.I18nService;
import org.ost.marketplace.services.i18n.LocaleProvider;
import org.ost.marketplace.ui.dto.ProviderProfileEditDto;
import org.ost.marketplace.ui.mappers.ProviderProfileMapper;
import org.ost.marketplace.ui.views.components.overlay.OverlayCardHeader;
import org.ost.marketplace.ui.views.components.audit.EntityActivityOverlay;
import org.ost.marketplace.ui.views.components.buttons.UiIconButton;
import org.ost.marketplace.ui.views.components.buttons.UiPrimaryButton;
import org.ost.marketplace.ui.views.components.buttons.UiTertiaryButton;
import org.ost.marketplace.ui.views.components.fields.QuillEditor;
import org.ost.marketplace.ui.views.components.fields.UiTextField;
import org.ost.marketplace.ui.views.components.overlay.AbstractFormOverlayModeHandler;
import org.ost.marketplace.ui.views.components.overlay.BreadcrumbStep;
import org.ost.marketplace.ui.views.components.overlay.OverlayFormBinder;
import org.ost.marketplace.ui.views.components.overlay.OverlayLayout;
import org.ost.marketplace.ui.views.services.NotificationService;
import org.ost.marketplace.ui.views.utils.BeforeUnloadUtil;
import org.ost.marketplace.ui.views.utils.HtmlExcerptUtil;
import org.ost.platform.core.model.EntityRef;
import org.ost.platform.core.model.EntityType;
import org.ost.marketplace.ui.core.UiComponentFactory;
import org.ost.marketplace.ui.core.Configurable;
import org.ost.platform.taxon.dto.TaxonDto;
import org.ost.platform.taxon.model.TaxonType;
import org.ost.marketplace.ui.views.rules.I18nParams;
import org.springframework.context.annotation.Scope;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.ost.marketplace.services.i18n.I18nKey.*;

/** Provider Profile section in Edit mode; re-checks canEditUserAccount itself rather than relying on the View gate. */
@SpringComponent
@Scope("prototype")
@RequiredArgsConstructor
public class ProviderProfileFormOverlayModeHandler extends AbstractFormOverlayModeHandler<ProviderProfileEditDto>
        implements Configurable<ProviderProfileFormOverlayModeHandler, ProviderProfileFormOverlayModeHandler.Parameters>, I18nParams {

    /** All three inputs are @NonNull, so the form cannot be configured without a target user or its save and cancel callbacks. */
    @Value
    @lombok.Builder
    public static class Parameters {
        @NonNull Long targetUserId;
        @NonNull Runnable onSave;
        @NonNull Runnable onCancel;
        @NonNull List<BreadcrumbStep> breadcrumbSteps;
        @NonNull Component tabBar;
    }

    private final ProviderProfileSaveService                                providerProfileSaveService;
    private final ProviderProfileMapper                                     mapper;
    private final AccessEvaluator                                           access;
    @Getter
    private final I18nService                                               i18nService;
    private final LocaleProvider                                            localeProvider;
    private final NotificationService                                       notificationService;
    private final UiComponentFactory<OverlayFormBinder<ProviderProfileEditDto>, OverlayFormBinder.Parameters<ProviderProfileEditDto>> formBinderFactory;
    private final AuditQueryService                                         auditQueryService;
    private final EntityActivityOverlay                                     entityActivityOverlay;
    private final TaxonCatalogService                                       taxonCatalogService;
    private final ContactAccessService                                      contactService;

    private Parameters params;
    private ProviderProfileDto currentProfile;
    private RadioButtonGroup<ProviderKind> kindField;
    private QuillEditor                    aboutField;
    private MultiSelectComboBox<TaxonDto>  categoryComboBox;
    private ComboBox<TaxonDto>             cityComboBox;
    private UiTextField phoneField;
    private UiTextField telegramField;
    private UiTextField viberField;
    private UiPrimaryButton  saveButton;
    private UiTertiaryButton discardButton;

    @Override
    public ProviderProfileFormOverlayModeHandler configure(Parameters p) {
        this.params = p;
        return this;
    }

    @Override
    public void activate(OverlayLayout layout) {
        currentProfile = providerProfileSaveService.findByActorId(params.getTargetUserId()).orElse(null);
        boolean canEdit = access.canEditUserAccount(params.getTargetUserId());
        boolean canSetSupport = access.isPrivileged();
        boolean alreadySupport = currentProfile != null && currentProfile.getKind() == ProviderKind.SUPPORT;

        kindField = new RadioButtonGroup<>();
        kindField.setLabel(getValue(PROVIDER_PROFILE_OVERLAY_FIELD_KIND));
        kindField.setItems(canSetSupport || alreadySupport ? Arrays.asList(ProviderKind.values())
                : Arrays.stream(ProviderKind.values()).filter(k -> k != ProviderKind.SUPPORT).toList());
        if (!canSetSupport) {
            kindField.setItemEnabledProvider(k -> k != ProviderKind.SUPPORT);
        }

        aboutField = new QuillEditor();
        aboutField.setLabel(getValue(PROVIDER_PROFILE_OVERLAY_FIELD_ABOUT));
        aboutField.setMaxLength(ProviderProfileSaveDto.ABOUT_MAX_LENGTH);
        aboutField.addClassName("overlay__description-rich-editor");

        boolean taxonAvailable = taxonCatalogService.isAvailable();
        List<TaxonDto> availableCategories = taxonCatalogService.getAllByType(TaxonType.CATEGORY, localeProvider.getCurrentLocale());
        List<TaxonDto> availableCities = taxonCatalogService.getAllByType(TaxonType.CITY, localeProvider.getCurrentLocale());
        categoryComboBox = taxonAvailable && !availableCategories.isEmpty() ? buildCategoryComboBox(availableCategories) : null;
        cityComboBox = taxonAvailable && !availableCities.isEmpty() ? buildCityComboBox(availableCities) : null;

        phoneField = new UiTextField(getValue(PROVIDER_PROFILE_OVERLAY_FIELD_PHONE), "+380 XX XXX XX XX", 32, false, "provider-profile-phone-field");
        telegramField = new UiTextField(getValue(PROVIDER_PROFILE_OVERLAY_FIELD_TELEGRAM), "username", 64, false, "provider-profile-telegram-field");
        viberField = new UiTextField(getValue(PROVIDER_PROFILE_OVERLAY_FIELD_VIBER), "+380 XX XXX XX XX", 32, false, "provider-profile-viber-field");

        ProviderProfileEditDto dto = currentProfile != null
                ? mapper.toProviderProfileEdit(currentProfile)
                : ProviderProfileEditDto.builder().kind(ProviderKind.MASTER).build();
        if (currentProfile != null) {
            applyContactFields(dto, currentProfile.getId());
        }
        buildBinder(dto, availableCategories, availableCities);

        kindField.setReadOnly(!canEdit);
        aboutField.setReadOnly(!canEdit);
        if (categoryComboBox != null) {
            categoryComboBox.setReadOnly(!canEdit);
        }
        if (cityComboBox != null) {
            cityComboBox.setReadOnly(!canEdit);
        }
        phoneField.setReadOnly(!canEdit);
        telegramField.setReadOnly(!canEdit);
        viberField.setReadOnly(!canEdit);

        kindField.addValueChangeListener(_ -> updateButtons(binder.hasChanges()));
        aboutField.addValueChangeListener(_ -> updateButtons(binder.hasChanges()));
        if (categoryComboBox != null) {
            categoryComboBox.addValueChangeListener(_ -> updateButtons(binder.hasChanges()));
        }
        if (cityComboBox != null) {
            cityComboBox.addValueChangeListener(_ -> updateButtons(binder.hasChanges()));
        }
        phoneField.addValueChangeListener(_ -> updateButtons(binder.hasChanges()));
        telegramField.addValueChangeListener(_ -> updateButtons(binder.hasChanges()));
        viberField.addValueChangeListener(_ -> updateButtons(binder.hasChanges()));

        OverlayCardHeader cardHeader = OverlayCardHeader.form(VaadinIcon.BRIEFCASE.create(), getValue(PROVIDER_PROFILE_OVERLAY_SECTION_LABEL));

        Div fieldsCard = new Div(cardHeader, kindField, aboutField);
        if (categoryComboBox != null) {
            fieldsCard.add(categoryComboBox);
        }
        if (cityComboBox != null) {
            fieldsCard.add(cityComboBox);
        }
        fieldsCard.addClassName("overlay__form-fields-card");
        fieldsCard.setTestId("overlay-form-card");

        Div contactsCard = new Div(OverlayCardHeader.form(VaadinIcon.PHONE.create(), getValue(CONTACT_SECTION_LABEL)), phoneField, telegramField, viberField);
        contactsCard.addClassName("overlay__form-fields-card");
        contactsCard.setTestId("overlay-form-card");

        layout.setContent(new Div(params.getTabBar(), fieldsCard, contactsCard));

        saveButton = new UiPrimaryButton(getValue(PROVIDER_PROFILE_OVERLAY_BUTTON_SAVE));
        discardButton = new UiTertiaryButton(getValue(FORM_DISCARD_CHANGES));
        UiIconButton closeBtn = new UiIconButton(getValue(PROVIDER_PROFILE_OVERLAY_BUTTON_CANCEL), VaadinIcon.CLOSE.create());
        saveButton.setVisible(canEdit);
        discardButton.setVisible(canEdit);

        wireSaveGuard(saveButton, params.getOnSave());
        discardButton.addClickListener(_ -> discardChanges());
        closeBtn.addClickListener(_ -> params.getOnCancel().run());

        Div headerActions = new Div(saveButton, discardButton);
        if (currentProfile != null && auditQueryService.isAvailable()) {
            headerActions.add(buildHistoryButton());
        }
        headerActions.add(closeBtn);
        layout.setHeaderActions(headerActions);
        updateButtons(false);
    }

    private MultiSelectComboBox<TaxonDto> buildCategoryComboBox(List<TaxonDto> availableCategories) {
        MultiSelectComboBox<TaxonDto> comboBox = new MultiSelectComboBox<>();
        comboBox.setLabel(getValue(PROVIDER_PROFILE_OVERLAY_FIELD_CATEGORIES));
        comboBox.setItemLabelGenerator(TaxonDto::getName);
        comboBox.setItems(availableCategories);
        comboBox.setTestId("provider-profile-categories-field");
        return comboBox;
    }

    private ComboBox<TaxonDto> buildCityComboBox(List<TaxonDto> availableCities) {
        ComboBox<TaxonDto> comboBox = new ComboBox<>();
        comboBox.setLabel(getValue(PROVIDER_PROFILE_OVERLAY_FIELD_CITY));
        comboBox.setItemLabelGenerator(TaxonDto::getName);
        comboBox.setItems(availableCities);
        comboBox.setClearButtonVisible(true);
        return comboBox;
    }

    private UiIconButton buildHistoryButton() {
        UiIconButton historyBtn = new UiIconButton(getValue(PROVIDER_PROFILE_ACTIVITY_BUTTON), VaadinIcon.CLOCK.create());
        historyBtn.addClassName("provider-profile-history-button");
        historyBtn.addClickListener(_ -> entityActivityOverlay.openFor(EntityActivityOverlay.Parameters.builder()
                .entityRef(new EntityRef(EntityType.PROVIDER_PROFILE, currentProfile.getId()))
                .userId(access.getCurrentUserId())
                .canOperate(access.canEditUserAccount(params.getTargetUserId()))
                .parentSteps(params.getBreadcrumbSteps())
                .parentFormLabel(getValue(PROVIDER_PROFILE_OVERLAY_SECTION_LABEL))
                .currentLabelKey(PROVIDER_PROFILE_ACTIVITY_BUTTON)
                .onRestoreRequested(this::handleRestoreFromActivity)
                .build()));
        return historyBtn;
    }

    @Override
    public boolean save() {
        return binder.save(dto -> {
            if (!providerProfileSaveService.isAvailable()) return;
            Long id = providerProfileSaveService.save(
                    new ProviderProfileSaveDto(dto.getId(), dto.getKind(), dto.getAbout(),
                            dto.getCategoryIds(), dto.getCityTaxonId(),
                            dto.getPhone(), dto.getTelegram(), dto.getViber(), dto.getVersion()),
                    params.getTargetUserId(), access.getCurrentUserId());
            providerProfileSaveService.findById(id).ifPresentOrElse(saved -> {
                currentProfile = saved;
                dto.setId(saved.getId());
                dto.setVersion(saved.getVersion());
            }, () -> {
                // Refetch raced a concurrent delete -- block further saves instead of risking a stale id/version.
                notificationService.error(OVERLAY_POST_SAVE_REFRESH_FAILED);
                saveButton.setVisible(false);
                discardButton.setVisible(false);
            });
        });
    }

    public void loadRestored(@NonNull ProviderProfileEditDto restoredDto) {
        binder.loadRestored(restoredDto, this::copyEditFields);
        notificationService.success(FORM_RESTORE_BANNER);
        updateButtons(true);
    }

    private void handleRestoreFromActivity(Long snapshotId) {
        auditQueryService.getSnapshotContent(access.getCurrentUserId(), EntityType.PROVIDER_PROFILE, currentProfile.getId(), snapshotId, ProviderProfileSnapshotDto.class)
                .map(AuditSnapshotContentDto::snapshotData)
                .ifPresent(snapshot -> loadRestored(mapper.fromSnapshot(snapshot, currentProfile.getId(), currentProfile.getVersion())));
    }

    @Override
    public void discardChanges() {
        if (currentProfile == null) {
            binder.reload(ProviderProfileEditDto.builder().kind(ProviderKind.MASTER).build(), this::copyEditFields);
            updateButtons(false);
            return;
        }
        providerProfileSaveService.findById(currentProfile.getId()).ifPresent(fresh -> {
            ProviderProfileEditDto dto = mapper.toProviderProfileEdit(fresh);
            applyContactFields(dto, fresh.getId());
            binder.reload(dto, this::copyEditFields);
            updateButtons(false);
        });
    }

    private void applyContactFields(ProviderProfileEditDto dto, Long profileId) {
        contactService.find(EntityType.PROVIDER_PROFILE, profileId).ifPresent(contact -> {
            dto.setPhone(contact.phone());
            dto.setTelegram(contact.telegram());
            dto.setViber(contact.viber());
        });
    }

    private void copyEditFields(ProviderProfileEditDto src, ProviderProfileEditDto tgt) {
        tgt.setKind(src.getKind());
        tgt.setAbout(src.getAbout());
        tgt.setCategoryIds(src.getCategoryIds());
        tgt.setCityTaxonId(src.getCityTaxonId());
        tgt.setPhone(src.getPhone());
        tgt.setTelegram(src.getTelegram());
        tgt.setViber(src.getViber());
    }

    @Override
    public void afterSave(boolean success) {
        updateButtons(!success);
    }

    private void updateButtons(boolean hasChanges) {
        saveButton.setEnabled(hasChanges);
        discardButton.setEnabled(hasChanges);
        BeforeUnloadUtil.sync(hasChanges);
    }

    private void buildBinder(ProviderProfileEditDto dto, List<TaxonDto> availableCategories, List<TaxonDto> availableCities) {
        binder = formBinderFactory.build(
                OverlayFormBinder.Parameters.<ProviderProfileEditDto>builder()
                        .clazz(ProviderProfileEditDto.class)
                        .dto(dto)
                        .build());
        binder.getBinder().forField(kindField)
                .asRequired(getValue(PROVIDER_PROFILE_OVERLAY_VALIDATION_KIND_REQUIRED))
                .bind(ProviderProfileEditDto::getKind, ProviderProfileEditDto::setKind);
        binder.getBinder().forField(aboutField)
                .withValidator(
                        html -> html == null || HtmlExcerptUtil.plainText(html).length() <= ProviderProfileSaveDto.ABOUT_MAX_LENGTH,
                        getValue(PROVIDER_PROFILE_OVERLAY_VALIDATION_ABOUT_LENGTH))
                .bind(ProviderProfileEditDto::getAbout, ProviderProfileEditDto::setAbout);
        if (categoryComboBox != null) {
            binder.getBinder().forField(categoryComboBox)
                    .withConverter(
                            selected -> selected.stream().map(TaxonDto::getId).collect(Collectors.toSet()),
                            ids -> ids == null ? Set.of() : availableCategories.stream()
                                    .filter(t -> ids.contains(t.getId()))
                                    .collect(Collectors.toSet()))
                    .bind(ProviderProfileEditDto::getCategoryIds, ProviderProfileEditDto::setCategoryIds);
        }
        if (cityComboBox != null) {
            binder.getBinder().forField(cityComboBox)
                    .withConverter(
                            selected -> selected == null ? null : selected.getId(),
                            id -> id == null ? null : availableCities.stream()
                                    .filter(t -> t.getId().equals(id))
                                    .findFirst().orElse(null))
                    .bind(ProviderProfileEditDto::getCityTaxonId, ProviderProfileEditDto::setCityTaxonId);
        }
        binder.getBinder().forField(phoneField)
                .withNullRepresentation("")
                .withValidator(v -> v == null || v.matches(ContactInfoDto.PHONE_PATTERN), getValue(PROVIDER_PROFILE_OVERLAY_VALIDATION_PHONE_FORMAT))
                .bind(ProviderProfileEditDto::getPhone, ProviderProfileEditDto::setPhone);
        binder.getBinder().forField(telegramField)
                .withNullRepresentation("")
                .withValidator(v -> v == null || v.matches(ContactInfoDto.TELEGRAM_PATTERN), getValue(PROVIDER_PROFILE_OVERLAY_VALIDATION_TELEGRAM_FORMAT))
                .bind(ProviderProfileEditDto::getTelegram, ProviderProfileEditDto::setTelegram);
        binder.getBinder().forField(viberField)
                .withNullRepresentation("")
                .withValidator(v -> v == null || v.matches(ContactInfoDto.PHONE_PATTERN), getValue(PROVIDER_PROFILE_OVERLAY_VALIDATION_VIBER_FORMAT))
                .bind(ProviderProfileEditDto::getViber, ProviderProfileEditDto::setViber);
        binder.readInitialValues();
    }
}
