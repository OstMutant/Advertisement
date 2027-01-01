package org.ost.marketplace.ui.views.components.buttons;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import lombok.NonNull;

/** Tertiary-variant text button with no icon. */
public class UiTertiaryButton extends Button {

    public UiTertiaryButton(@NonNull String label) {
        this(label, false);
    }

    // inline: LUMO_TERTIARY_INLINE for a button that reads as a link inside a line of text, no padding.
    public UiTertiaryButton(@NonNull String label, boolean inline) {
        addThemeVariants(inline ? ButtonVariant.LUMO_TERTIARY_INLINE : ButtonVariant.LUMO_TERTIARY);
        addClassName("tertiary-button");
        setText(label);
    }
}
