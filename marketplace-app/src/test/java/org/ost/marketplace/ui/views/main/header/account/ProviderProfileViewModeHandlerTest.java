package org.ost.marketplace.ui.views.main.header.account;

import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.dom.Element;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Answers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ost.marketplace.services.i18n.I18nService;
import org.ost.marketplace.services.i18n.LocaleProvider;
import org.ost.marketplace.services.security.AccessEvaluator;
import org.ost.marketplace.ui.core.UiComponentFactory;
import org.ost.marketplace.ui.views.components.EntityMetaPanel;
import org.ost.marketplace.ui.views.components.audit.EntityActivityOverlay;
import org.ost.marketplace.ui.views.services.NotificationService;
import org.ost.orchestrator.services.AuditQueryService;
import org.ost.orchestrator.services.ContactAccessService;
import org.ost.orchestrator.services.CreationChannelService;
import org.ost.orchestrator.services.ProviderProfileReadService;
import org.ost.orchestrator.services.ProviderProfileSaveService;
import org.ost.orchestrator.services.TaxonLookupService;
import org.ost.platform.core.model.EntityType;
import org.ost.platform.providerprofile.dto.ProviderProfileDto;
import org.ost.platform.providerprofile.model.ProviderKind;
import org.ost.platform.taxon.dto.TaxonDto;
import org.ost.platform.taxon.model.TaxonType;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** The account view reads the profile plain and loads its taxon assignments once, for the chips. */
@ExtendWith(MockitoExtension.class)
class ProviderProfileViewModeHandlerTest {

    private static final Long USER_ID = 5L;
    private static final Long PROFILE_ID = 7L;
    private static final String CATEGORY_CHIP = "provider-profile-category-chip";
    private static final String CITY_CHIP = "provider-profile-city-chip";

    @Mock private ProviderProfileSaveService saveService;
    @Mock private ProviderProfileReadService readService;
    @Mock private AccessEvaluator access;
    @Mock private NotificationService notificationService;
    @Mock private UiComponentFactory<EntityMetaPanel, EntityMetaPanel.Parameters> metaPanelFactory;
    @Mock private ContactAccessService contactService;
    @Mock private AuditQueryService auditQueryService;
    @Mock private EntityActivityOverlay entityActivityOverlay;
    @Mock private TaxonLookupService taxonLookupService;
    @Mock private CreationChannelService creationChannelService;
    @Mock private LocaleProvider localeProvider;
    @Mock(answer = Answers.RETURNS_SMART_NULLS) private I18nService i18n;

    private ProviderProfileViewModeHandler handler;

    @BeforeEach
    void setUp() {
        handler = new ProviderProfileViewModeHandler(saveService, readService, access, notificationService, metaPanelFactory,
                contactService, auditQueryService, entityActivityOverlay, taxonLookupService, creationChannelService,
                localeProvider, i18n);
        lenient().when(localeProvider.getCurrentLocale()).thenReturn(Locale.ENGLISH);
        lenient().when(metaPanelFactory.build(any())).thenReturn(new EntityMetaPanel(i18n));
    }

    private static ProviderProfileDto profile() {
        return ProviderProfileDto.builder().id(PROFILE_ID).actorId(USER_ID).kind(ProviderKind.SHOP).about("<p>About</p>")
                .createdAt(Instant.parse("2026-01-01T00:00:00Z")).updatedAt(Instant.parse("2026-01-02T00:00:00Z")).version(3L).build();
    }

    private static TaxonDto taxon(TaxonType type, String name, boolean deleted) {
        return TaxonDto.builder().id(1L).type(type).name(name).description("").deleted(deleted).build();
    }

    private ProviderProfileViewModeHandler.Parameters params() {
        return ProviderProfileViewModeHandler.Parameters.builder().targetUserId(USER_ID).onEdit(() -> { }).onDeleted(() -> { })
                .onClose(() -> { }).tabBar(new Div()).breadcrumbSteps(List.of()).build();
    }

    private static Stream<Element> descendants(Element element) {
        return Stream.concat(Stream.of(element), element.getChildren().flatMap(ProviderProfileViewModeHandlerTest::descendants));
    }

    private static List<Element> withClass(Div body, String cssClass) {
        return descendants(body.getElement()).filter(e -> e.getClassList().contains(cssClass)).toList();
    }

    @Test
    void buildPrimaryContent_readsThePlainProfileAndLoadsTheAssignmentsOnce() {
        when(readService.findByActorId(USER_ID)).thenReturn(Optional.of(profile()));
        when(taxonLookupService.getForEntity(EntityType.PROVIDER_PROFILE, PROFILE_ID, Locale.ENGLISH))
                .thenReturn(List.of(taxon(TaxonType.CATEGORY, "Electronics", true), taxon(TaxonType.CITY, "Lviv", false)));

        Div body = handler.configure(params()).buildPrimaryContent();

        verify(taxonLookupService, times(1)).getForEntity(any(), any(), any());
        verifyNoInteractions(saveService);
        assertThat(withClass(body, CATEGORY_CHIP)).singleElement()
                .satisfies(chip -> assertThat(chip.getClassList()).contains(CATEGORY_CHIP + "--deleted"));
        assertThat(withClass(body, CITY_CHIP)).singleElement()
                .satisfies(chip -> assertThat(chip.getClassList()).doesNotContain(CITY_CHIP + "--deleted"));
    }

    @Test
    void buildPrimaryContent_profileWithoutAssignments_showsNoChipRows() {
        when(readService.findByActorId(USER_ID)).thenReturn(Optional.of(profile()));
        when(taxonLookupService.getForEntity(EntityType.PROVIDER_PROFILE, PROFILE_ID, Locale.ENGLISH)).thenReturn(List.of());

        Div body = handler.configure(params()).buildPrimaryContent();

        assertThat(withClass(body, "provider-profile-categories-chips")).isEmpty();
        assertThat(withClass(body, "provider-profile-city-chips")).isEmpty();
    }

    @Test
    void buildPrimaryContent_noProfile_showsTheEmptyStateWithoutAnyLookup() {
        when(readService.findByActorId(USER_ID)).thenReturn(Optional.empty());

        Div body = handler.configure(params()).buildPrimaryContent();

        assertThat(withClass(body, "provider-profile-view-empty-text")).hasSize(1);
        verifyNoInteractions(taxonLookupService, saveService);
    }
}
