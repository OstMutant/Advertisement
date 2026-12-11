package org.ost.marketplace.ui.query.sort;

import org.ost.marketplace.services.i18n.I18nKey;

/** Maps a sortable DTO property to the I18n key of its label; a pinned field is always described first. */
public record SortFieldMeta(
        String property,
        I18nKey i18nKey,
        boolean pinnedFirst) {

    public static SortFieldMeta of(
            String property,
            I18nKey i18nKey) {
        return new SortFieldMeta(property, i18nKey, false);
    }

    public static SortFieldMeta pinned(
            String property,
            I18nKey i18nKey) {
        return new SortFieldMeta(property, i18nKey, true);
    }
}

