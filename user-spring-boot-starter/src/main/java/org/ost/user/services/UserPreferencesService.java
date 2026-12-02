package org.ost.user.services;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.ost.platform.audit.spi.AuditPort;
import org.ost.platform.core.ComponentFactory;
import org.ost.platform.user.dto.SettingsSnapshotDto;
import org.ost.platform.user.dto.UserSettingsDto;
import org.ost.platform.user.spi.UserSettingsChangedHook;
import org.ost.user.repository.UserPreferencesRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Loads, saves, and mutates per-actor settings/locale, firing {@link UserSettingsChangedHook} and
 * capturing an audit snapshot on save.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserPreferencesService {

    private final UserPreferencesRepository             repository;
    private final ComponentFactory<UserSettingsChangedHook> hookFactory;
    private final ComponentFactory<AuditPort>           auditPortFactory;

    public UserSettingsDto load(@NonNull Long userId) {
        return repository.loadSettings(userId);
    }

    @Transactional
    public void save(@NonNull Long userId, @NonNull UserSettingsDto settings) {
        log.info("User settings save: userId={}", userId);
        repository.saveSettings(userId, settings);
        hookFactory.ifAvailable(hook -> hook.onSettingsChanged(userId, settings));
        auditPortFactory.ifAvailable(p -> p.captureUpdate(userId,
                toSettingsSnapshot(settings),
                userId));
    }

    public SettingsSnapshotDto toSettingsSnapshot(@NonNull UserSettingsDto settings) {
        return new SettingsSnapshotDto(settings.getAdsPageSize(), settings.getUsersPageSize(),
                settings.getTimelinePageSize(), settings.getProviderProfilesPageSize(), settings.getFeedbackPageSize(),
                settings.getModerationPageSize(), settings.getTaxonPageSize());
    }

    @Transactional
    public void updateLocale(@NonNull Long userId, @NonNull String locale) {
        repository.updateLocale(userId, locale);
    }

    public String findLocale(@NonNull Long userId) {
        return repository.findLocaleByActorId(userId);
    }
}
