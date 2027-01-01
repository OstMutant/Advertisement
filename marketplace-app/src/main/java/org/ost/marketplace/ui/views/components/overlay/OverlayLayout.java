package org.ost.marketplace.ui.views.components.overlay;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Nav;
import com.vaadin.flow.component.html.Span;
import lombok.Getter;
import lombok.NonNull;

import java.util.List;
import java.util.UUID;

/** Overlay frame, a modal dialog named by its current-page title, with a breadcrumb row, header actions and a body. */
public class OverlayLayout extends Div {

    @Getter
    private final Span breadcrumbCurrent = new Span();

    private final Div breadcrumbSlot = new Div();
    private final Div headerActions  = new Div();
    private final Div body           = new Div();

    public OverlayLayout(@NonNull String breadcrumbLabel) {
        addClassName("overlay__inner");

        String titleId = "overlay-title-" + UUID.randomUUID();
        breadcrumbCurrent.setId(titleId);
        breadcrumbCurrent.getElement().setAttribute("aria-current", "page");
        getElement().setAttribute("role", "dialog");
        getElement().setAttribute("aria-modal", "true");
        getElement().setAttribute("aria-labelledby", titleId);

        breadcrumbSlot.addClassName("overlay__breadcrumb-back-slot");
        headerActions.addClassName("overlay__header-actions");
        headerActions.setTestId("overlay-header-actions");
        breadcrumbCurrent.addClassName("overlay__breadcrumb-current");
        body.addClassName("overlay__content");
        body.setTestId("overlay-content");

        Nav breadcrumb = new Nav(breadcrumbSlot, createSeparator(), breadcrumbCurrent);
        breadcrumb.addClassName("overlay__breadcrumb");
        breadcrumb.getElement().setAttribute("aria-label", breadcrumbLabel);

        Div header = new Div(breadcrumb, headerActions);
        header.addClassName("overlay__header");

        add(header, body);
    }

    // Ordered chain of clickable links before the current-page label, e.g. Home / Settings / Activity.
    public void setBreadcrumbLinks(List<Component> links) {
        breadcrumbSlot.removeAll();
        for (int i = 0; i < links.size(); i++) {
            breadcrumbSlot.add(links.get(i));
            if (i < links.size() - 1) {
                breadcrumbSlot.add(createSeparator());
            }
        }
    }

    public void setHeaderActions(Div actions) {
        headerActions.removeAll();
        headerActions.add(actions);
    }

    public void setContent(Div content) {
        body.removeAll();
        body.add(content);
    }

    private static Span createSeparator() {
        Span separator = new Span("›");
        separator.addClassName("overlay__breadcrumb-sep");
        separator.getElement().setAttribute("aria-hidden", "true");
        return separator;
    }
}
