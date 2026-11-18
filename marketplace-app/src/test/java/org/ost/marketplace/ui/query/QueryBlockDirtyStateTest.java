package org.ost.marketplace.ui.query;

import com.vaadin.flow.component.textfield.TextField;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ost.marketplace.ui.query.elements.action.QueryActionBlock;
import org.ost.marketplace.ui.query.elements.action.QueryActionBlockHandler;
import org.ost.marketplace.ui.query.filter.FilterFieldMeta;
import org.ost.marketplace.ui.query.filter.FilterProcessor;
import org.ost.marketplace.ui.query.sort.SortProcessor;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;

/** The apply button stays highlighted while either the filter or the sort differs from the applied one, for every combination reported through the shared handler. */
@ExtendWith(MockitoExtension.class)
class QueryBlockDirtyStateTest {

    @Mock private FilterProcessor<String> filterProcessor;
    @Mock private SortProcessor sortProcessor;
    @Mock private QueryActionBlock actionBlock;
    @Mock private FilterFieldMeta<String, String, ?> filterMeta;

    private QueryBlock<String> block;

    @BeforeEach
    void setUp() {
        block = new QueryBlock<>() {
            @Override public FilterProcessor<String> getFilterProcessor() { return filterProcessor; }
            @Override public SortProcessor getSortProcessor() { return sortProcessor; }
            @Override public QueryActionBlock getQueryActionBlock() { return actionBlock; }
        };
    }

    @ParameterizedTest(name = "filter changed {0}, sort changed {1} -> highlighted {2}")
    @CsvSource({"true,false,true", "false,true,true", "true,true,true", "false,false,false"})
    void aReportFromOneSide_highlightsWhenEitherSideDiffers(boolean filterChanged, boolean sortChanged, boolean expected) {
        lenient().when(filterProcessor.isFilterChanged()).thenReturn(filterChanged);
        lenient().when(sortProcessor.isSortingChanged()).thenReturn(sortChanged);
        block.filterRow("Title", new TextField(), filterMeta);
        ArgumentCaptor<QueryActionBlockHandler> handler = ArgumentCaptor.forClass(QueryActionBlockHandler.class);
        verify(filterProcessor).register(any(), any(), handler.capture());

        handler.getValue().updateDirtyState(false);

        verify(actionBlock).updateDirtyState(expected);
    }
}
