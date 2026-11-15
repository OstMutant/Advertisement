package org.ost.orchestrator.spi;

import java.util.Locale;
import java.util.Optional;

/**
 * Returns the language of the Vaadin UI session on a UI thread, and empty on any other thread such as REST API calls.
 * Implemented by marketplace-app's UiLocaleHookImpl and called by CurrentLocaleService.
 */
@FunctionalInterface
public interface UiLocaleHook {
    Optional<Locale> currentUiLocale();
}
