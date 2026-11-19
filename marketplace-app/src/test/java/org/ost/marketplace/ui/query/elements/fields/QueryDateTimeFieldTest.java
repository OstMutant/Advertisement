package org.ost.marketplace.ui.query.elements.fields;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** The end of a day the date filter uses must be representable in the database, which keeps microseconds. */
class QueryDateTimeFieldTest {

    @Test
    void endOfDay_hasMicrosecondPrecisionAndStaysInTheDay() {
        assertThat(QueryDateTimeField.END_OF_DAY.getNano() % 1000).isZero();
        assertThat(QueryDateTimeField.END_OF_DAY.getHour()).isEqualTo(23);
        assertThat(QueryDateTimeField.END_OF_DAY.getNano()).isEqualTo(999_999_000);
    }
}
