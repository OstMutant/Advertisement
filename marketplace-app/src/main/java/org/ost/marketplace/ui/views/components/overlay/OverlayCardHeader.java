package org.ost.marketplace.ui.views.components.overlay;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import lombok.NonNull;

/** Heading of an overlay card: an icon and the section label, a div with a heading role because the theme's heading styles override the card's. */
public class OverlayCardHeader extends Div {

    private OverlayCardHeader(Component icon, String label, String cssClass) {
        add(icon, new Span(label));
        addClassName(cssClass);
        getElement().setAttribute("role", "heading");
        getElement().setAttribute("aria-level", "3");
    }

    public static OverlayCardHeader view(@NonNull Component icon, @NonNull String label) {
        return new OverlayCardHeader(icon, label, "overlay__view-card-header");
    }

    public static OverlayCardHeader form(@NonNull Component icon, @NonNull String label) {
        return new OverlayCardHeader(icon, label, "overlay__form-card-header");
    }
}
