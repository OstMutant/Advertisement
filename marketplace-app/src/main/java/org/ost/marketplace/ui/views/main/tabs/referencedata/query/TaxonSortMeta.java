package org.ost.marketplace.ui.views.main.tabs.referencedata.query;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.ost.marketplace.ui.query.sort.SortFieldMeta;
import org.ost.platform.taxon.dto.TaxonDto;

import static org.ost.marketplace.services.i18n.I18nKey.*;

/** Taxon sort fields; a list sorts by name, A to Z, until the user changes it. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class TaxonSortMeta {

    public static final SortFieldMeta NAME       = SortFieldMeta.of(TaxonDto.Fields.name,      TAXON_SORT_NAME);
    public static final SortFieldMeta CREATED_AT = SortFieldMeta.of(TaxonDto.Fields.createdAt, TAXON_SORT_CREATED);
    public static final SortFieldMeta UPDATED_AT = SortFieldMeta.of(TaxonDto.Fields.updatedAt, TAXON_SORT_UPDATED);
}
