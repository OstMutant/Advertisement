package org.ost.marketplace.ui.views.components.audit;
import org.ost.marketplace.services.i18n.I18nKey;

import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.dom.Element;
import com.vaadin.flow.spring.annotation.SpringComponent;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.ost.platform.core.model.ChangeEntry;
import org.ost.marketplace.services.i18n.I18nService;
import org.ost.marketplace.ui.views.components.buttons.UiTertiaryButton;

import java.util.List;

/** Renders audit change entries as text; values over 150 characters collapse behind a show-more toggle and are truncated at 600. */
@SpringComponent
@RequiredArgsConstructor
public class AuditChangeFormatter {

    private static final String BULLET             = "• ";
    private static final String ARROW              = " → ";
    private static final String LIST_SEPARATOR     = ", ";
    private static final String EMPTY_VALUE        = "—";
    private static final String CSS_SUFFIX_COLLAPSIBLE = "-value--collapsible";

    private final I18nService i18n;

    static final int VALUE_COLLAPSE_THRESHOLD = 150;

    public Span buildEditorBadge(Long changedByActorId, String changedByName) {
        if (changedByActorId == null || changedByActorId == 0) {
            return null;
        }
        Span badge = new Span(i18n.get(I18nKey.AUDIT_CHANGES_EDITOR, changedByName));
        badge.addClassName("activity-feed-editor");
        badge.setTestId("activity-feed-editor");
        return badge;
    }

    public Div buildChangesList(@NonNull List<ChangeEntry> changes, @NonNull String cssClass) {
        Div container = newContainer(cssClass);
        if (changes.isEmpty()) return container;
        for (ChangeEntry entry : changes) {
            buildEntryInto(container, entry, cssClass, false);
        }
        return container;
    }

    void buildEntryInto(@NonNull Div container, @NonNull ChangeEntry entry, @NonNull String cssClass, boolean unchanged) {
        switch (entry) {
            case ChangeEntry.FieldChange(var field, var from, var to) -> {
                Div item = newItem(cssClass, unchanged);
                item.add(new Span(BULLET + field + ": "));
                if (entry.hasPrevious()) {
                    addValueSection(item, cssClass, from);
                    item.add(new Span(ARROW));
                }
                addValueSection(item, cssClass, to);
                container.add(item);
            }
            case ChangeEntry.ListChange(var field, var from, var to) -> {
                Div item = newItem(cssClass, unchanged);
                item.add(new Span(BULLET + field + ": "));
                if (entry.hasPrevious()) {
                    addItemsSection(item, cssClass, from);
                    item.add(new Span(ARROW));
                }
                addItemsSection(item, cssClass, to);
                container.add(item);
            }
            case ChangeEntry.MediaChange(var before, var after) -> {
                Div item = newItem(cssClass, false);
                item.setText(i18n.get(I18nKey.AUDIT_CHANGES_BULLET, mediaText(before, after)));
                container.add(item);
            }
        }
    }

    static Div newContainer(String cssClass) {
        Div container = new Div();
        container.addClassName(cssClass);
        container.setTestId(cssClass);
        return container;
    }

    static Div newItem(String cssClass, boolean unchanged) {
        Div item = new Div();
        item.addClassName(cssClass + "-item");
        if (unchanged) item.addClassName(cssClass + "-item--unchanged");
        item.setTestId(cssClass + (unchanged ? "-item-unchanged" : "-item"));
        return item;
    }

    private String mediaText(String before, String after) {
        String label = i18n.get(I18nKey.AUDIT_CHANGES_MEDIA);
        if (before == null || before.isBlank()) {
            return i18n.get(I18nKey.AUDIT_CHANGES_SET, label, after);
        }
        return i18n.get(I18nKey.AUDIT_CHANGES_MEDIA_CHANGED, label, before, after);
    }

    private void addValueSection(@NonNull Div parent, @NonNull String cssClass, String value) {
        String rendered = trunc(value);
        boolean isLong  = value != null && !value.isBlank() && value.length() > VALUE_COLLAPSE_THRESHOLD;
        if (isLong) {
            Div valueDiv = new Div();
            valueDiv.addClassName(cssClass + CSS_SUFFIX_COLLAPSIBLE);
            valueDiv.setText(rendered);
            UiTertiaryButton toggle = buildValueToggle(valueDiv, cssClass);
            parent.add(valueDiv);
            parent.add(toggle);
            valueDiv.addAttachListener(_ ->
                valueDiv.getElement().executeJs(
                    "requestAnimationFrame(() => { if (this.scrollHeight > this.clientHeight) $0.style.display = 'inline-flex'; })",
                    toggle.getElement()
                )
            );
        } else {
            Span valueSpan = new Span(rendered);
            valueSpan.addClassName(cssClass + "-value");
            parent.add(valueSpan);
        }
    }

    // A deleted element is drawn struck through; its text is never read as markup.
    private void addItemsSection(@NonNull Div parent, @NonNull String cssClass, @NonNull List<ChangeEntry.ListChange.Item> items) {
        Span valueSpan = new Span();
        valueSpan.addClassName(cssClass + "-value");
        if (items.isEmpty()) {
            valueSpan.setText(EMPTY_VALUE);
        }
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) valueSpan.getElement().appendChild(Element.createText(LIST_SEPARATOR));
            ChangeEntry.ListChange.Item item = items.get(i);
            valueSpan.getElement().appendChild(item.deleted() ? new Element("del").setText(item.text()) : Element.createText(item.text()));
        }
        parent.add(valueSpan);
    }

    private UiTertiaryButton buildValueToggle(@NonNull Div valueDiv, @NonNull String cssClass) {
        UiTertiaryButton toggle = new UiTertiaryButton(i18n.get(I18nKey.AUDIT_CHANGES_VALUE_TOGGLE));
        toggle.addThemeVariants(ButtonVariant.LUMO_SMALL);
        toggle.setIcon(VaadinIcon.ANGLE_DOWN.create());
        toggle.setIconAfterText(true);
        toggle.addClassName(cssClass + "-value-toggle");
        toggle.getElement().setAttribute("aria-expanded", "false");
        boolean[] collapsed = {true};
        toggle.addClickListener(_ -> {
            if (collapsed[0]) {
                valueDiv.removeClassName(cssClass + CSS_SUFFIX_COLLAPSIBLE);
                toggle.setIcon(VaadinIcon.ANGLE_UP.create());
            } else {
                valueDiv.addClassName(cssClass + CSS_SUFFIX_COLLAPSIBLE);
                toggle.setIcon(VaadinIcon.ANGLE_DOWN.create());
            }
            collapsed[0] = !collapsed[0];
            toggle.getElement().setAttribute("aria-expanded", String.valueOf(!collapsed[0]));
        });
        return toggle;
    }

    private String trunc(String s) {
        if (s == null || s.isBlank()) return EMPTY_VALUE;
        if (s.length() <= 600) return s;
        return i18n.get(I18nKey.AUDIT_VALUE_TRUNCATED, s.substring(0, 600));
    }
}
