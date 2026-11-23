package org.ost.marketplace.services.i18n;

import java.util.Locale;

/** Supplies the current locale and re-resolves it on demand. */
public interface LocaleProvider {
    Locale getCurrentLocale();
    void refreshCurrentLocale();
}
