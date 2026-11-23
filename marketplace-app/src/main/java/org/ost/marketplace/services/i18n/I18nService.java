package org.ost.marketplace.services.i18n;

/** Resolves message keys to localized text; the I18nKey overload delegates to the string key. */
public interface I18nService {
    String get(String key, Object... args);

    default String get(I18nKey key, Object... args) {
        return get(key.key(), args);
    }
}
