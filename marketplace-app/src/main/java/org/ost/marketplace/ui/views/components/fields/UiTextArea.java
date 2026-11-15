package org.ost.marketplace.ui.views.components.fields;

import com.vaadin.flow.component.textfield.TextArea;
import lombok.NonNull;

/** Full-width text area; maxLength is applied only when positive. */
public class UiTextArea extends TextArea {

    public UiTextArea(@NonNull String label, String placeholder, int maxLength, boolean required, @NonNull String testId) {
        setWidthFull();
        addClassName("text-area");
        setLabel(label);
        setPlaceholder(placeholder);
        if (maxLength > 0) setMaxLength(maxLength);
        setRequired(required);
        getElement().setAttribute("data-testid", testId);
    }
}
