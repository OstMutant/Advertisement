package org.ost.marketplace.ui.query.elements.fields;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.datepicker.DatePicker;
import org.junit.jupiter.api.Test;

import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/** The end of a day the date filter uses must be representable in the database, which keeps microseconds; the date picker carries the given test id. */
class QueryDateTimeFieldTest {

    @Test
    void endOfDay_hasMicrosecondPrecisionAndStaysInTheDay() {
        assertThat(QueryDateTimeField.END_OF_DAY.getNano() % 1000).isZero();
        assertThat(QueryDateTimeField.END_OF_DAY.getHour()).isEqualTo(23);
        assertThat(QueryDateTimeField.END_OF_DAY.getNano()).isEqualTo(999_999_000);
    }

    @Test
    void constructor_setsTheTestIdOnTheDatePickerOnly() {
        QueryDateTimeField field = new QueryDateTimeField("date", "time", false, "query-created-start");

        assertThat(descendants(field).filter(DatePicker.class::isInstance)
                .map(c -> c.getElement().getAttribute("data-testid")))
                .containsExactly("query-created-start");
    }

    private static Stream<Component> descendants(Component root) {
        return root.getChildren().flatMap(child -> Stream.concat(Stream.of(child), descendants(child)));
    }
}
