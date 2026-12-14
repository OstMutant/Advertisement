package org.ost.marketplace.ui.views.components.audit;

import com.vaadin.flow.component.html.Div;
import org.junit.jupiter.api.Test;
import org.ost.marketplace.services.i18n.I18nService;
import org.ost.platform.core.model.ChangeEntry;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/** A list change with no previous items is drawn as a plain value, one with previous items as a change with an arrow. */
class AuditChangeFormatterTest {

    private static final String CSS = "activity-feed-changes";
    private static final String ARROW = "→";

    private final AuditChangeFormatter formatter = new AuditChangeFormatter(mock(I18nService.class));

    @Test
    void listChangeWithoutPreviousItemsIsDrawnWithoutArrow() {
        Div container = new Div();
        formatter.buildEntryInto(container, new ChangeEntry.ListChange("cityTaxonId", List.of(),
                List.of(new ChangeEntry.ListChange.Item("Lviv", false))), CSS, false);

        assertThat(container.getElement().getTextRecursively()).contains("Lviv").doesNotContain(ARROW);
    }

    @Test
    void listChangeWithPreviousItemsIsDrawnWithArrow() {
        Div container = new Div();
        formatter.buildEntryInto(container, new ChangeEntry.ListChange("cityTaxonId",
                List.of(new ChangeEntry.ListChange.Item("Kyiv", false)),
                List.of(new ChangeEntry.ListChange.Item("Lviv", false))), CSS, false);

        assertThat(container.getElement().getTextRecursively()).contains("Kyiv", "Lviv", ARROW);
    }
}
