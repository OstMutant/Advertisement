package org.ost.orchestrator.spi;

import lombok.NonNull;

/** Told that an account's name, role or saved language was written, or that the account was deleted, so the UI shell reads again whatever it remembered about it. */
@FunctionalInterface
public interface CurrentUserChangeHook {
    void onUserChanged(@NonNull Long userId);
}
