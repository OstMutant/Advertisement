package org.ost.marketplace.ui.views.main.tabs.advertisements.query;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.ost.platform.advertisement.dto.AdvertisementInfoDto;
import org.ost.marketplace.ui.query.sort.SortFieldMeta;

import static org.ost.marketplace.services.i18n.I18nKey.*;

/** Sort field metadata for advertisements; each entry binds a typed Fields.* constant to its i18n key. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class AdvertisementSortMeta {

    public static final SortFieldMeta TITLE      = SortFieldMeta.of(AdvertisementInfoDto.Fields.title,     ADVERTISEMENT_SORT_TITLE);
    public static final SortFieldMeta CREATED_AT = SortFieldMeta.of(AdvertisementInfoDto.Fields.createdAt, ADVERTISEMENT_SORT_CREATED_AT);
    public static final SortFieldMeta UPDATED_AT = SortFieldMeta.of(AdvertisementInfoDto.Fields.updatedAt, ADVERTISEMENT_SORT_UPDATED_AT);
}
