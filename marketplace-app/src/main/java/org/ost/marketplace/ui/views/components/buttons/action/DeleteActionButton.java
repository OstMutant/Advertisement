package org.ost.marketplace.ui.views.components.buttons.action;

import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.icon.VaadinIcon;
import lombok.NonNull;

/** Trash-icon action button in the error colour; click propagation is stopped by BaseActionButton. */
public class DeleteActionButton extends BaseActionButton {

    public DeleteActionButton(@NonNull String tooltip, @NonNull Runnable onClick) {
        this(tooltip, onClick, null, false);
    }

    public DeleteActionButton(@NonNull String tooltip, @NonNull Runnable onClick, String cssClassName, boolean small) {
        setIcon(VaadinIcon.TRASH.create());
        addThemeVariants(small
                ? new ButtonVariant[]{ButtonVariant.LUMO_TERTIARY_INLINE, ButtonVariant.LUMO_ERROR, ButtonVariant.LUMO_SMALL}
                : new ButtonVariant[]{ButtonVariant.LUMO_TERTIARY_INLINE, ButtonVariant.LUMO_ERROR});
        applyConfig(tooltip, onClick, cssClassName);
    }
}
