package org.ost.orchestrator.spi;

import lombok.NonNull;

/**
 * Told by UserProfileService that an account's name, role or saved language was written, and by UserDeleteService
 * that an account was deleted, so the UI shell reads again whatever it remembered about that account. Implemented
 * by marketplace-app's CurrentUserMemo.
 */
@FunctionalInterface
public interface CurrentUserChangeHook {
    void onUserChanged(@NonNull Long userId);
}
