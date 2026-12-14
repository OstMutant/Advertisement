package org.ost.marketplace.ui.views.main.tabs.referencedata.query;

import lombok.RequiredArgsConstructor;
import org.ost.marketplace.services.i18n.I18nService;
import org.ost.marketplace.ui.mappers.TaxonFilterMapper;
import org.ost.marketplace.ui.query.QueryStatusBar;
import org.ost.marketplace.ui.query.filter.FilterProcessor;
import org.ost.marketplace.ui.query.filter.ValidationService;
import org.ost.marketplace.ui.query.sort.CustomSort;
import org.ost.marketplace.ui.query.sort.SortProcessor;
import org.ost.platform.taxon.dto.TaxonDto;
import org.ost.platform.taxon.dto.TaxonFilterDto;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Scope;
import org.springframework.data.domain.Sort;

/** Wires the taxon filter, sort and status-bar beans, one set per screen; the default sort is the name, A to Z. */
@Configuration
@RequiredArgsConstructor
public class TaxonQueryConfig {

    private final TaxonFilterMapper filterMapper;
    private final ValidationService<TaxonFilterDto> validationService;
    private final I18nService i18nService;

    @Bean
    @Scope("prototype")
    public FilterProcessor<TaxonFilterDto> taxonFilterProcessor() {
        return new FilterProcessor<>(filterMapper, validationService, TaxonFilterDto.empty());
    }

    @Bean("taxonSortProcessor")
    @Scope("prototype")
    public SortProcessor taxonSortProcessor() {
        return new SortProcessor(new CustomSort(Sort.by(Sort.Order.asc(TaxonDto.Fields.name))));
    }

    @Bean
    @Scope("prototype")
    public QueryStatusBar<TaxonFilterDto> taxonQueryStatusBar(TaxonQueryBlock queryBlock) {
        return new QueryStatusBar<>(i18nService, queryBlock, QueryStatusBar.Labels.defaults());
    }
}
