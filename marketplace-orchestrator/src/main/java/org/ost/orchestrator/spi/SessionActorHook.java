package org.ost.orchestrator.spi;

import java.util.Optional;

/**
 * Returns the ID of the actor performing the current request, read from the UI shell's session.
 * Implemented by marketplace-app's SessionActorHookImpl and called by CurrentActorHookImpl.
 */
@FunctionalInterface
public interface SessionActorHook {
    Optional<Long> getCurrentActorId();
}
