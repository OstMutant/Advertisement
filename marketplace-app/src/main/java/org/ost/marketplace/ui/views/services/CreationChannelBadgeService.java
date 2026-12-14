package org.ost.marketplace.ui.views.services;

import com.vaadin.flow.component.HasComponents;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.ost.marketplace.services.i18n.I18nKey;
import org.ost.marketplace.services.i18n.I18nService;
import org.ost.marketplace.services.security.AccessEvaluator;
import org.ost.marketplace.ui.views.utils.CreationChannelBadgeUtil;
import org.ost.orchestrator.services.CreationChannelService;
import org.ost.platform.core.model.CreationChannel;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.function.Supplier;

/** Adds the badge of an entry created through the REST API to a card, for moderators and administrators only. */
@Service
@RequiredArgsConstructor
public class CreationChannelBadgeService {

    private final AccessEvaluator access;
    private final CreationChannelService creationChannelService;
    private final I18nService i18nService;

    public void addForAdvertisement(@NonNull HasComponents card, @NonNull Long advertisementId) {
        addIfCreatedViaApi(card, () -> creationChannelService.findForAdvertisement(access.getCurrentUserId(), advertisementId));
    }

    public void addForProviderProfile(@NonNull HasComponents card, @NonNull Long profileId) {
        addIfCreatedViaApi(card, () -> creationChannelService.findForProviderProfile(access.getCurrentUserId(), profileId));
    }

    private void addIfCreatedViaApi(HasComponents card, Supplier<Optional<CreationChannel>> lookup) {
        if (!access.isPrivileged()) {
            return;
        }
        lookup.get()
                .filter(CreationChannel.API::equals)
                .ifPresent(_ -> card.add(CreationChannelBadgeUtil.build(i18nService.get(I18nKey.ENTRY_CREATED_VIA_API))));
    }
}
