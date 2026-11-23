package org.ost.orchestrator.spi;

import lombok.NonNull;
import org.ost.platform.user.dto.UserSettingsDto;

/**
 * Receives user settings changes forwarded by UserSettingsChangedHookImpl, so the UI can apply the new page size
 * to the affected user's open pagination bars. Implemented by marketplace-app's SettingsPaginationService.
 */
@FunctionalInterface
public interface SettingsChangeHook {
    void onSettingsChanged(@NonNull Long userId, @NonNull UserSettingsDto settings);
}
