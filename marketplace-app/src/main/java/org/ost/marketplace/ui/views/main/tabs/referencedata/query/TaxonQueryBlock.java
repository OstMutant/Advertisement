package org.ost.marketplace.ui.views.main.tabs.referencedata.query;

import com.vaadin.flow.spring.annotation.SpringComponent;
import jakarta.annotation.PostConstruct;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.ost.marketplace.services.i18n.I18nService;
import org.ost.marketplace.ui.query.QueryBlock;
import org.ost.marketplace.ui.query.elements.action.QueryActionBlock;
import org.ost.marketplace.ui.query.elements.fields.QueryComboField;
import org.ost.marketplace.ui.query.elements.fields.QueryDateTimeField;
import org.ost.marketplace.ui.query.elements.fields.QueryTextField;
import org.ost.marketplace.ui.query.filter.FilterProcessor;
import org.ost.marketplace.ui.query.sort.SortProcessor;
import org.ost.platform.taxon.dto.TaxonFilterDto;
import org.ost.platform.taxon.model.TaxonStateFilter;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Scope;

import static org.ost.marketplace.services.i18n.I18nKey.*;

/** Category and city list query bar; every screen gets its own instance with its own filter and sort. */
@SpringComponent
@Scope("prototype")
@RequiredArgsConstructor
@SuppressWarnings("java:S2065") // Vaadin Component is Serializable; transient excludes non-serializable Spring proxies
public class TaxonQueryBlock extends QueryBlock<TaxonFilterDto> {

    @Getter
    private final transient FilterProcessor<TaxonFilterDto> filterProcessor;
    @Getter
    @Qualifier("taxonSortProcessor")
    private final transient SortProcessor                   sortProcessor;

    private final transient I18nService                     i18nService;

    @Getter
    private QueryActionBlock queryActionBlock;

    @PostConstruct
    private void initLayout() {
        queryActionBlock = new QueryActionBlock(i18nService);
        addClassName("taxon-query-block");
        setVisible(false);

        QueryTextField nameField = new QueryTextField(i18nService.get(TAXON_FILTER_NAME_PLACEHOLDER));
        filterRow(i18nService, i18nService.get(TAXON_SORT_NAME), nameField, TaxonSortMeta.NAME, TaxonFilterMeta.NAME);

        QueryComboField<TaxonStateFilter> stateField = new QueryComboField<>(i18nService.get(TAXON_FILTER_STATE_ACTIVE),
                new TaxonStateFilter[]{TaxonStateFilter.DELETED, TaxonStateFilter.ALL});
        stateField.setItemLabelGenerator(state -> i18nService.get(
                state == TaxonStateFilter.DELETED ? TAXON_FILTER_STATE_DELETED : TAXON_FILTER_STATE_ALL));
        filterRow(i18nService.get(TAXON_FILTER_STATE_LABEL), stateField, TaxonFilterMeta.STATE);

        QueryDateTimeField createdStart = new QueryDateTimeField(
                i18nService.get(TAXON_FILTER_DATE_CREATED_START), i18nService.get(TAXON_FILTER_TIME_CREATED_START), false, "query-created-start");
        QueryDateTimeField createdEnd = new QueryDateTimeField(
                i18nService.get(TAXON_FILTER_DATE_CREATED_END), i18nService.get(TAXON_FILTER_TIME_CREATED_END), true, "query-created-end");
        filterRow(i18nService, i18nService.get(TAXON_SORT_CREATED), createdStart, createdEnd,
                TaxonSortMeta.CREATED_AT, TaxonFilterMeta.CREATED_AT_START, TaxonFilterMeta.CREATED_AT_END);

        QueryDateTimeField updatedStart = new QueryDateTimeField(
                i18nService.get(TAXON_FILTER_DATE_UPDATED_START), i18nService.get(TAXON_FILTER_TIME_UPDATED_START), false, "query-updated-start");
        QueryDateTimeField updatedEnd = new QueryDateTimeField(
                i18nService.get(TAXON_FILTER_DATE_UPDATED_END), i18nService.get(TAXON_FILTER_TIME_UPDATED_END), true, "query-updated-end");
        filterRow(i18nService, i18nService.get(TAXON_SORT_UPDATED), updatedStart, updatedEnd,
                TaxonSortMeta.UPDATED_AT, TaxonFilterMeta.UPDATED_AT_START, TaxonFilterMeta.UPDATED_AT_END);

        add(queryActionBlock);
    }
}
