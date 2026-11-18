package org.ost.marketplace.ui.views.main.tabs.advertisements.overlay.modes;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ost.marketplace.services.i18n.I18nService;
import org.ost.marketplace.services.i18n.LocaleProvider;
import org.ost.marketplace.services.security.AccessEvaluator;
import org.ost.marketplace.ui.core.UiComponentFactory;
import org.ost.marketplace.ui.dto.AdvertisementEditDto;
import org.ost.marketplace.ui.mappers.AdvertisementMapper;
import org.ost.marketplace.ui.views.components.EntityMetaPanel;
import org.ost.marketplace.ui.views.components.attachment.AttachmentGalleryService;
import org.ost.marketplace.ui.views.components.audit.EntityActivityOverlay;
import org.ost.marketplace.ui.views.components.buttons.UiPrimaryButton;
import org.ost.marketplace.ui.views.components.buttons.UiTertiaryButton;
import org.ost.marketplace.ui.views.components.overlay.OverlayFormBinder;
import org.ost.marketplace.ui.views.services.NotificationService;
import org.ost.orchestrator.services.AdvertisementDisplayEnrichmentService;
import org.ost.orchestrator.services.AdvertisementReadService;
import org.ost.orchestrator.services.AdvertisementSaveService;
import org.ost.orchestrator.services.AttachmentMediaService;
import org.ost.orchestrator.services.AuditQueryService;
import org.ost.orchestrator.services.ContactAccessService;
import org.ost.orchestrator.services.ProviderProfileSaveService;
import org.ost.orchestrator.services.TaxonCatalogService;
import org.ost.platform.core.ComponentFactory;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

/** A changed gallery keeps the form dirty: Save stays enabled and hasChanges stays true even when every field is back to its saved value; a successful save or a discard clears it and a failed save keeps it. */
@ExtendWith(MockitoExtension.class)
class AdvertisementFormOverlayModeHandlerChangesTest {

    @Mock private AdvertisementReadService advertisementReadService;
    @Mock private AdvertisementSaveService advertisementSaveService;
    @Mock private AdvertisementMapper mapper;
    @Mock private AccessEvaluator access;
    @Mock private I18nService i18nService;
    @Mock private NotificationService notificationService;
    @Mock private AttachmentMediaService attachmentMediaService;
    @Mock private ComponentFactory<AttachmentGalleryService> galleryServiceFactory;
    @Mock private UiComponentFactory<OverlayFormBinder<AdvertisementEditDto>, OverlayFormBinder.Parameters<AdvertisementEditDto>> formBinderFactory;
    @Mock private AuditQueryService auditQueryService;
    @Mock private EntityActivityOverlay entityActivityOverlay;
    @Mock private UiComponentFactory<EntityMetaPanel, EntityMetaPanel.Parameters> metaPanelFactory;
    @Mock private TaxonCatalogService taxonCatalogService;
    @Mock private LocaleProvider localeProvider;
    @Mock private AdvertisementDisplayEnrichmentService enrichmentService;
    @Mock private ContactAccessService contactAccessService;
    @Mock private ProviderProfileSaveService providerProfileSaveService;
    @Mock private OverlayFormBinder<AdvertisementEditDto> binder;

    private AdvertisementFormOverlayModeHandler handler;
    private UiPrimaryButton saveButton;
    private UiTertiaryButton discardButton;

    @BeforeEach
    void setUp() {
        handler = new AdvertisementFormOverlayModeHandler(advertisementReadService, advertisementSaveService, mapper, access, i18nService,
                notificationService, attachmentMediaService, galleryServiceFactory, formBinderFactory, auditQueryService,
                entityActivityOverlay, metaPanelFactory, taxonCatalogService, localeProvider, enrichmentService, contactAccessService,
                providerProfileSaveService);
        saveButton = new UiPrimaryButton("Save");
        discardButton = new UiTertiaryButton("Discard");
        ReflectionTestUtils.setField(handler, "binder", binder);
        ReflectionTestUtils.setField(handler, "saveButton", saveButton);
        ReflectionTestUtils.setField(handler, "discardButton", discardButton);
        when(binder.hasChanges()).thenReturn(false);
    }

    @Test
    void hasChanges_untouchedForm_isFalse() {
        assertThat(handler.hasChanges()).isFalse();
    }

    @Test
    void onGalleryChanged_formFieldsAtTheirSavedValues_stillHasChangesAndEnablesSave() {
        handler.onGalleryChanged();

        assertThat(handler.hasChanges()).isTrue();
        assertThat(saveButton.isEnabled()).isTrue();
        assertThat(discardButton.isEnabled()).isTrue();
    }

    @Test
    void afterSave_success_clearsTheGalleryChange() {
        handler.onGalleryChanged();

        handler.afterSave(true);

        assertThat(handler.hasChanges()).isFalse();
        assertThat(saveButton.isEnabled()).isFalse();
    }

    @Test
    void afterSave_failure_keepsTheGalleryChange() {
        handler.onGalleryChanged();

        handler.afterSave(false);

        assertThat(handler.hasChanges()).isTrue();
        assertThat(saveButton.isEnabled()).isTrue();
    }

    @Test
    void discardChanges_ofACreateForm_clearsTheGalleryChange() {
        handler.configure(AdvertisementFormOverlayModeHandler.Parameters.builder()
                .onSave(() -> { }).onCancel(() -> { }).breadcrumbSteps(List.of()).build());
        handler.onGalleryChanged();

        handler.discardChanges();

        assertThat(handler.hasChanges()).isFalse();
        assertThat(saveButton.isEnabled()).isFalse();
    }
}
