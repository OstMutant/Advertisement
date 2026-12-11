package org.ost.orchestrator.services;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ost.orchestrator.spi.CredentialScopeHook;
import org.ost.platform.advertisement.spi.AdvertisementPort;
import org.ost.platform.core.ComponentFactory;
import org.ost.platform.core.model.CreationChannel;
import org.ost.platform.providerprofile.spi.ProviderProfilePort;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

/** {@link CreationChannelService} records the channel by the request's credential and answers the channel only to a privileged caller. */
@ExtendWith(MockitoExtension.class)
class CreationChannelServiceTest {

    private static final Long ACTOR_ID = 10L;
    private static final Long ENTRY_ID = 42L;

    @Mock private ComponentFactory<AdvertisementPort> advertisementPortFactory;
    @Mock private ComponentFactory<ProviderProfilePort> providerProfilePortFactory;
    @Mock private AdvertisementPort advertisementPort;
    @Mock private ProviderProfilePort providerProfilePort;
    @Mock private CredentialScopeHook credentialScopeHook;
    @Mock private AuthorizationService authorizationService;

    private CreationChannelService service;

    @BeforeEach
    void setUp() {
        service = new CreationChannelService(advertisementPortFactory, providerProfilePortFactory,
                credentialScopeHook, authorizationService);
    }

    @Test
    void recordAdvertisement_apiRequest_recordsApi() {
        when(credentialScopeHook.isApiRequest()).thenReturn(true);
        when(advertisementPortFactory.get()).thenReturn(advertisementPort);

        service.recordAdvertisement(ENTRY_ID);

        verify(advertisementPort).recordCreationChannel(ENTRY_ID, CreationChannel.API);
    }

    @Test
    void recordAdvertisement_siteRequest_recordsSite() {
        when(credentialScopeHook.isApiRequest()).thenReturn(false);
        when(advertisementPortFactory.get()).thenReturn(advertisementPort);

        service.recordAdvertisement(ENTRY_ID);

        verify(advertisementPort).recordCreationChannel(ENTRY_ID, CreationChannel.SITE);
    }

    @Test
    void recordProviderProfile_apiRequest_recordsApi() {
        when(credentialScopeHook.isApiRequest()).thenReturn(true);
        when(providerProfilePortFactory.get()).thenReturn(providerProfilePort);

        service.recordProviderProfile(ENTRY_ID);

        verify(providerProfilePort).recordCreationChannel(ENTRY_ID, CreationChannel.API);
    }

    @Test
    void recordProviderProfile_siteRequest_recordsSite() {
        when(credentialScopeHook.isApiRequest()).thenReturn(false);
        when(providerProfilePortFactory.get()).thenReturn(providerProfilePort);

        service.recordProviderProfile(ENTRY_ID);

        verify(providerProfilePort).recordCreationChannel(ENTRY_ID, CreationChannel.SITE);
    }

    @Test
    void findForAdvertisement_privilegedUser_returnsStoredChannel() {
        when(authorizationService.isPrivileged(ACTOR_ID)).thenReturn(true);
        when(advertisementPortFactory.findIfAvailable()).thenReturn(Optional.of(advertisementPort));
        when(advertisementPort.findCreationChannel(ENTRY_ID)).thenReturn(Optional.of(CreationChannel.API));

        assertThat(service.findForAdvertisement(ACTOR_ID, ENTRY_ID)).contains(CreationChannel.API);
    }

    @Test
    void findForAdvertisement_nonPrivilegedUser_returnsEmptyAndNeverAsksThePort() {
        when(authorizationService.isPrivileged(ACTOR_ID)).thenReturn(false);

        assertThat(service.findForAdvertisement(ACTOR_ID, ENTRY_ID)).isEmpty();

        verifyNoInteractions(advertisementPortFactory, advertisementPort);
    }

    @Test
    void findForAdvertisement_starterAbsent_returnsEmptyForPrivilegedUser() {
        when(authorizationService.isPrivileged(ACTOR_ID)).thenReturn(true);
        when(advertisementPortFactory.findIfAvailable()).thenReturn(Optional.empty());

        assertThat(service.findForAdvertisement(ACTOR_ID, ENTRY_ID)).isEmpty();
    }

    @Test
    void findForProviderProfile_privilegedUser_returnsStoredChannel() {
        when(authorizationService.isPrivileged(ACTOR_ID)).thenReturn(true);
        when(providerProfilePortFactory.findIfAvailable()).thenReturn(Optional.of(providerProfilePort));
        when(providerProfilePort.findCreationChannel(ENTRY_ID)).thenReturn(Optional.of(CreationChannel.SITE));

        assertThat(service.findForProviderProfile(ACTOR_ID, ENTRY_ID)).contains(CreationChannel.SITE);
    }

    @Test
    void findForProviderProfile_nonPrivilegedUser_returnsEmptyAndNeverAsksThePort() {
        when(authorizationService.isPrivileged(ACTOR_ID)).thenReturn(false);

        assertThat(service.findForProviderProfile(ACTOR_ID, ENTRY_ID)).isEmpty();

        verifyNoInteractions(providerProfilePortFactory, providerProfilePort);
    }

    @Test
    void findForProviderProfile_starterAbsent_returnsEmptyForPrivilegedUser() {
        when(authorizationService.isPrivileged(ACTOR_ID)).thenReturn(true);
        when(providerProfilePortFactory.findIfAvailable()).thenReturn(Optional.empty());

        assertThat(service.findForProviderProfile(ACTOR_ID, ENTRY_ID)).isEmpty();
    }
}
