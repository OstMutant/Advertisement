package org.ost.orchestrator.services;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.ost.platform.advertisement.dto.AdvertisementInfoDto;
import org.ost.platform.advertisement.spi.AdvertisementPort;
import org.ost.platform.apikey.spi.ApiKeyPort;
import org.ost.platform.core.ComponentFactory;
import org.ost.platform.user.spi.UserAccountPort;
import org.springframework.stereotype.Service;

/** Cascade-deletes a user's advertisements, provider profile and API keys, then the account, after an authorization check. */
@Service
@RequiredArgsConstructor
public class UserDeleteService {

    private final ComponentFactory<AdvertisementPort>   advertisementPortFactory;
    private final ComponentFactory<ApiKeyPort>           apiKeyPortFactory;
    private final AdvertisementSaveService              advertisementSaveService;
    private final ProviderProfileSaveService             providerProfileSaveService;
    private final UserAccountPort                       accountPort;
    private final AuthorizationService                  authorizationService;

    // Deletes the user's advertisements, provider profile and API keys before the account row.
    public void delete(@NonNull Long userId, @NonNull Long actingUserId) {
        authorizationService.requireCanDeleteAccount(actingUserId, userId);
        advertisementPortFactory.ifAvailable(port -> {
            for (AdvertisementInfoDto ad : port.findByCreator(userId)) {
                advertisementSaveService.delete(ad.getId(), actingUserId, ad.getVersion());
            }
        });
        if (providerProfileSaveService.isAvailable()) {
            providerProfileSaveService.findByActorId(userId)
                    .ifPresent(profile -> providerProfileSaveService.delete(profile.getId(), actingUserId, profile.getVersion()));
        }
        apiKeyPortFactory.ifAvailable(port -> port.deleteAllForActor(userId));
        accountPort.delete(userId, actingUserId);
    }
}
