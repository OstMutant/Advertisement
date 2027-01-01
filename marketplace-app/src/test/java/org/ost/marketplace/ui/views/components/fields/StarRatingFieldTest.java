package org.ost.marketplace.ui.views.components.fields;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

/** Arrow-key steps wrap around the five stars, and the first step from no rating starts at the matching end. */
class StarRatingFieldTest {

    @ParameterizedTest(name = "value [{0}] step {1} -> star {2}")
    @CsvSource(value = {
            ",1,1",
            ",-1,5",
            "3,1,4",
            "3,-1,2",
            "5,1,1",
            "1,-1,5"
    })
    void nextRating_movesOneStarAndWrapsAround(Integer value, int step, int expected) {
        assertThat(StarRatingField.nextRating(value, step)).isEqualTo(expected);
    }
}
