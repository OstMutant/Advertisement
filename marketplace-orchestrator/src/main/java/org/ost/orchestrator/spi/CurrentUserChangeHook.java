package org.ost.orchestrator.spi;

import lombok.NonNull;

/**
 * Told by UserProfileService that an account's name, role or saved language was written, so the UI shell reads
 * again whatever it remembered about that account. Implemented by marketplace-app's CurrentUserMemo.
 */
@FunctionalInterface
public interface CurrentUserChangeHook {
    void onUserChanged(@NonNull Long userId);
}
