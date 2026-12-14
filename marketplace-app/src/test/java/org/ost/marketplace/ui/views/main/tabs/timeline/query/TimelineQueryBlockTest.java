package org.ost.marketplace.ui.views.main.tabs.timeline.query;

import com.vaadin.flow.dom.Element;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ost.marketplace.services.i18n.I18nKey;
import org.ost.marketplace.services.i18n.I18nService;
import org.ost.marketplace.services.security.AccessEvaluator;
import org.ost.marketplace.ui.query.elements.action.QueryActionBlockHandler;
import org.ost.marketplace.ui.query.elements.fields.UserPickerField;
import org.ost.marketplace.ui.query.filter.FilterProcessor;
import org.ost.marketplace.ui.query.sort.SortProcessor;
import org.ost.platform.audit.dto.AuditTimelineFilterDto;
import org.ost.platform.core.ComponentFactory;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The actor picker row reports through the shared handler, so the apply button also reacts to a changed sort, not through the action block alone. */
@ExtendWith(MockitoExtension.class)
class TimelineQueryBlockTest {

    @Mock private FilterProcessor<AuditTimelineFilterDto> filterProcessor;
    @Mock private SortProcessor sortProcessor;
    @Mock private AccessEvaluator access;
    @Mock private I18nService i18nService;
    @Mock private ComponentFactory<UserPickerField> userPickerFactory;

    @Test
    void actorRow_isRegisteredWithTheSharedHandlerNotTheActionBlockItself() {
        lenient().when(i18nService.get(any(I18nKey.class))).thenReturn("label");
        when(access.canView()).thenReturn(true);
        UserPickerField picker = mock(UserPickerField.class);
        when(picker.getElement()).thenReturn(new Element("div"));
        when(userPickerFactory.get()).thenReturn(picker);
        TimelineQueryBlock block = new TimelineQueryBlock(filterProcessor, sortProcessor, access, i18nService, userPickerFactory);

        ReflectionTestUtils.invokeMethod(block, "initLayout");

        ArgumentCaptor<QueryActionBlockHandler> handler = ArgumentCaptor.forClass(QueryActionBlockHandler.class);
        verify(filterProcessor).register(eq(TimelineFilterMeta.ACTOR), any(UserPickerField.class), handler.capture());
        assertThat(handler.getValue()).isNotSameAs(block.getQueryActionBlock());
    }
}
