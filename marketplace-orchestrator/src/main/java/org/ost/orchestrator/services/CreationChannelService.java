package org.ost.orchestrator.services;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.ost.orchestrator.spi.CredentialScopeHook;
import org.ost.platform.advertisement.spi.AdvertisementPort;
import org.ost.platform.core.ComponentFactory;
import org.ost.platform.core.model.CreationChannel;
import org.ost.platform.providerprofile.spi.ProviderProfilePort;
import org.springframework.stereotype.Service;

import java.util.Optional;

/** Records how an advertisement or provider profile was created and tells it only to a moderator or an administrator. */
@Service
@RequiredArgsConstructor
public class CreationChannelService {

    private final ComponentFactory<AdvertisementPort> advertisementPortFactory;
    private final ComponentFactory<ProviderProfilePort> providerProfilePortFactory;
    private final CredentialScopeHook credentialScopeHook;
    private final AuthorizationService authorizationService;

    public void recordAdvertisement(@NonNull Long id) {
        advertisementPortFactory.get().recordCreationChannel(id, current());
    }

    public void recordProviderProfile(@NonNull Long id) {
        providerProfilePortFactory.get().recordCreationChannel(id, current());
    }

    public Optional<CreationChannel> findForAdvertisement(@NonNull Long actingUserId, @NonNull Long id) {
        if (!authorizationService.isPrivileged(actingUserId)) {
            return Optional.empty();
        }
        return advertisementPortFactory.findIfAvailable().flatMap(port -> port.findCreationChannel(id));
    }

    public Optional<CreationChannel> findForProviderProfile(@NonNull Long actingUserId, @NonNull Long id) {
        if (!authorizationService.isPrivileged(actingUserId)) {
            return Optional.empty();
        }
        return providerProfilePortFactory.findIfAvailable().flatMap(port -> port.findCreationChannel(id));
    }

    private CreationChannel current() {
        return credentialScopeHook.isApiRequest() ? CreationChannel.API : CreationChannel.SITE;
    }
}
