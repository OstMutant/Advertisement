package org.ost.marketplace.ui.views.components.fields;

import com.vaadin.flow.component.textfield.TextArea;
import lombok.NonNull;

/** Full-width text area; maxLength is applied only when positive, and a blank submit can be flagged until the next input. */
public class UiTextArea extends TextArea {

    public UiTextArea(@NonNull String label, String placeholder, int maxLength, boolean required, @NonNull String testId) {
        setWidthFull();
        addClassName("text-area");
        setLabel(label);
        setPlaceholder(placeholder);
        if (maxLength > 0) setMaxLength(maxLength);
        setRequired(required);
        getElement().setAttribute("data-testid", testId);
        addValueChangeListener(_ -> setInvalid(false));
    }

    /** Marks the field invalid when it holds no text and returns whether it was blank. */
    public boolean flagIfBlank() {
        boolean blank = getValue() == null || getValue().isBlank();
        setInvalid(blank);
        return blank;
    }
}
