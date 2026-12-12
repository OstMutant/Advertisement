package org.ost.marketplace.ui.views.services;

import com.vaadin.flow.component.html.Div;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ost.marketplace.services.i18n.I18nKey;
import org.ost.marketplace.services.i18n.I18nService;
import org.ost.marketplace.services.security.AccessEvaluator;
import org.ost.orchestrator.services.CreationChannelService;
import org.ost.platform.core.model.CreationChannel;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Unit tests for {@link CreationChannelBadgeService}: the badge appears only for privileged viewers of an API-created entry. */
@ExtendWith(MockitoExtension.class)
class CreationChannelBadgeServiceTest {

    private static final long USER_ID = 7L;
    private static final long ENTITY_ID = 42L;
    private static final String BADGE_LABEL = "Created via API";
    private static final String BADGE_CLASS = "creation-channel-badge";

    @Mock
    private AccessEvaluator access;

    @Mock
    private CreationChannelService creationChannelService;

    @Mock
    private I18nService i18nService;

    private CreationChannelBadgeService service;
    private Div card;

    @BeforeEach
    void setUp() {
        service = new CreationChannelBadgeService(access, creationChannelService, i18nService);
        card = new Div();
    }

    @Test
    void addForAdvertisement_addsNothing_whenNotPrivileged() {
        when(access.isPrivileged()).thenReturn(false);

        service.addForAdvertisement(card, ENTITY_ID);

        assertThat(card.getChildren()).isEmpty();
        verifyNoInteractions(creationChannelService);
    }

    @Test
    void addForAdvertisement_addsBadge_whenPrivilegedAndCreatedViaApi() {
        givenPrivilegedUser();
        when(creationChannelService.findForAdvertisement(USER_ID, ENTITY_ID)).thenReturn(Optional.of(CreationChannel.API));
        when(i18nService.get(I18nKey.ENTRY_CREATED_VIA_API)).thenReturn(BADGE_LABEL);

        service.addForAdvertisement(card, ENTITY_ID);

        assertThat(card.getChildren()).hasSize(1);
        assertThat(card.getChildren().findFirst().orElseThrow().getElement().getClassList()).contains(BADGE_CLASS);
    }

    @Test
    void addForAdvertisement_addsNothing_whenCreatedViaSite() {
        givenPrivilegedUser();
        when(creationChannelService.findForAdvertisement(USER_ID, ENTITY_ID)).thenReturn(Optional.of(CreationChannel.SITE));

        service.addForAdvertisement(card, ENTITY_ID);

        assertThat(card.getChildren()).isEmpty();
    }

    @Test
    void addForAdvertisement_addsNothing_whenChannelUnknown() {
        givenPrivilegedUser();
        when(creationChannelService.findForAdvertisement(USER_ID, ENTITY_ID)).thenReturn(Optional.empty());

        service.addForAdvertisement(card, ENTITY_ID);

        assertThat(card.getChildren()).isEmpty();
    }

    @Test
    void addForProviderProfile_looksUpProviderProfileChannel() {
        givenPrivilegedUser();
        when(creationChannelService.findForProviderProfile(USER_ID, ENTITY_ID)).thenReturn(Optional.of(CreationChannel.API));
        when(i18nService.get(I18nKey.ENTRY_CREATED_VIA_API)).thenReturn(BADGE_LABEL);

        service.addForProviderProfile(card, ENTITY_ID);

        verify(creationChannelService).findForProviderProfile(USER_ID, ENTITY_ID);
        assertThat(card.getChildren()).hasSize(1);
    }

    private void givenPrivilegedUser() {
        when(access.isPrivileged()).thenReturn(true);
        when(access.getCurrentUserId()).thenReturn(USER_ID);
    }
}
