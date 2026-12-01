package org.ost.marketplace.ui.mappers;

import org.mapstruct.Mapper;
import org.mapstruct.MappingTarget;
import org.ost.marketplace.ui.query.filter.FilterMapper;
import org.ost.platform.taxon.dto.TaxonFilterDto;

/** MapStruct mapper that copies and updates taxon filter state. */
@Mapper(componentModel = "spring")
public interface TaxonFilterMapper extends FilterMapper<TaxonFilterDto> {

    void update(@MappingTarget TaxonFilterDto target, TaxonFilterDto source);

    TaxonFilterDto copy(TaxonFilterDto source);
}
