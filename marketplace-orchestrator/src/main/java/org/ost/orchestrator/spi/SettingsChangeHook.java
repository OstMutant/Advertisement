package org.ost.orchestrator.spi;

import lombok.NonNull;
import org.ost.platform.user.dto.UserSettingsDto;

/** Receives a user's settings changes, so the UI can apply the new page size to that user's open pagination bars. */
@FunctionalInterface
public interface SettingsChangeHook {
    void onSettingsChanged(@NonNull Long userId, @NonNull UserSettingsDto settings);
}
