package org.ost.marketplace.ui.views.components.fields;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

/** A blank submit flags the field invalid until the next input; a field with text is never flagged. */
class UiTextAreaTest {

    private static UiTextArea field() {
        return new UiTextArea("Text", null, 100, true, "test-field");
    }

    @ParameterizedTest(name = "value [{0}] -> blank {1}")
    @CsvSource(value = {"'',true", "'   ',true", "hello,false"})
    void flagIfBlank_marksTheFieldInvalidOnlyWhenItHoldsNoText(String value, boolean blank) {
        UiTextArea field = field();
        field.setValue(value);

        assertThat(field.flagIfBlank()).isEqualTo(blank);

        assertThat(field.isInvalid()).isEqualTo(blank);
    }

    @Test
    void flagIfBlank_theNextInputClearsTheMark() {
        UiTextArea field = field();
        field.flagIfBlank();

        field.setValue("now there is text");

        assertThat(field.isInvalid()).isFalse();
    }

    @Test
    void flagIfBlank_aSecondEmptySubmitMarksTheFieldAgain() {
        UiTextArea field = field();
        field.flagIfBlank();
        field.setValue("text");

        field.setValue("");
        field.flagIfBlank();

        assertThat(field.isInvalid()).isTrue();
    }
}
