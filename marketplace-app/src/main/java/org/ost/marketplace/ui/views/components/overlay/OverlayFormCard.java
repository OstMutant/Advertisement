package org.ost.marketplace.ui.views.components.overlay;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.html.Div;
import lombok.NonNull;

/** Form card of an overlay: a named group headed by its section label. */
public class OverlayFormCard extends Div {

    public OverlayFormCard(@NonNull Component icon, @NonNull String label, @NonNull Component... content) {
        add(OverlayCardHeader.form(icon, label));
        add(content);
        addClassName("overlay__form-fields-card");
        getElement().setAttribute("role", "group");
        getElement().setAttribute("aria-label", label);
    }
}
