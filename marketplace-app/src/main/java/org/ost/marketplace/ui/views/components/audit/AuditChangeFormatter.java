package org.ost.marketplace.ui.views.components.audit;
import org.ost.marketplace.services.i18n.I18nKey;

import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.spring.annotation.SpringComponent;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.ost.platform.core.model.ChangeEntry;
import org.ost.marketplace.services.i18n.I18nService;

import java.util.List;

/** Renders audit change entries; values over 150 characters collapse behind a show-more toggle and are truncated at 600. */
@SpringComponent
@RequiredArgsConstructor
public class AuditChangeFormatter {

    private static final String BULLET             = "• ";
    private static final String ARROW              = " → ";
    private static final String EMPTY_VALUE        = "—";
    private static final String PROP_INNER_HTML     = "innerHTML";
    private static final String CSS_SUFFIX_COLLAPSIBLE = "-value--collapsible";

    private final I18nService i18n;

    static final int VALUE_COLLAPSE_THRESHOLD = 150;

    public Span buildEditorBadge(Long changedByActorId, String changedByName) {
        if (changedByActorId == null || changedByActorId == 0) {
            return null;
        }
        Span badge = new Span(i18n.get(I18nKey.AUDIT_CHANGES_EDITOR, changedByName));
        badge.addClassName("activity-feed-editor");
        return badge;
    }

    public Div buildChangesList(@NonNull List<ChangeEntry> changes, @NonNull String cssClass) {
        Div container = new Div();
        container.addClassName(cssClass);
        if (changes.isEmpty()) return container;
        for (ChangeEntry entry : changes) {
            buildEntryInto(container, entry, cssClass, false);
        }
        return container;
    }

    void buildEntryInto(@NonNull Div container, @NonNull ChangeEntry entry, @NonNull String cssClass, boolean unchanged) {
        switch (entry) {
            case ChangeEntry.FieldChange(var field, var from, var to) -> {
                Div item = new Div();
                item.addClassName(cssClass + "-item");
                if (unchanged) item.addClassName(cssClass + "-item--unchanged");
                if (from == null || from.isBlank()) {
                    item.add(new Span(BULLET + field + ": "));
                    addValueSection(item, cssClass, to);
                } else {
                    item.add(new Span(BULLET + field + ": "));
                    addValueSection(item, cssClass, from);
                    item.add(new Span(ARROW));
                    addValueSection(item, cssClass, to);
                }
                container.add(item);
            }
            case ChangeEntry.MediaChange _ -> {
                String text = format(entry);
                if (text == null || text.isBlank()) return;
                Div item = new Div();
                item.addClassName(cssClass + "-item");
                item.getElement().setProperty(PROP_INNER_HTML, i18n.get(I18nKey.AUDIT_CHANGES_BULLET, text));
                container.add(item);
            }
        }
    }

    private void addValueSection(@NonNull Div parent, @NonNull String cssClass, String value) {
        String rendered = trunc(value);
        boolean isLong  = value != null && !value.isBlank() && value.length() > VALUE_COLLAPSE_THRESHOLD;
        if (isLong) {
            Div valueDiv = new Div();
            valueDiv.addClassName(cssClass + CSS_SUFFIX_COLLAPSIBLE);
            valueDiv.getElement().setProperty(PROP_INNER_HTML, rendered);
            Span toggle = buildValueToggle(valueDiv, cssClass);
            parent.add(valueDiv);
            parent.add(toggle);
            valueDiv.addAttachListener(_ ->
                valueDiv.getElement().executeJs(
                    "requestAnimationFrame(() => { if (this.scrollHeight > this.clientHeight) $0.style.display = 'block'; })",
                    toggle.getElement()
                )
            );
        } else {
            Span valueSpan = new Span();
            valueSpan.addClassName(cssClass + "-value");
            valueSpan.getElement().setProperty(PROP_INNER_HTML, rendered);
            parent.add(valueSpan);
        }
    }

    private Span buildValueToggle(@NonNull Div valueDiv, @NonNull String cssClass) {
        Span toggle = new Span(i18n.get(I18nKey.AUDIT_CHANGES_SHOW_MORE));
        toggle.addClassName(cssClass + "-value-toggle");
        boolean[] collapsed = {true};
        toggle.addClickListener(e -> {
            if (collapsed[0]) {
                valueDiv.removeClassName(cssClass + CSS_SUFFIX_COLLAPSIBLE);
                toggle.setText(i18n.get(I18nKey.AUDIT_CHANGES_SHOW_LESS));
            } else {
                valueDiv.addClassName(cssClass + CSS_SUFFIX_COLLAPSIBLE);
                toggle.setText(i18n.get(I18nKey.AUDIT_CHANGES_SHOW_MORE));
            }
            collapsed[0] = !collapsed[0];
        });
        return toggle;
    }

    public String format(@NonNull ChangeEntry entry) {
        return switch (entry) {
            case ChangeEntry.FieldChange(var field, var from, var to) -> {
                if (from == null || from.isBlank()) {
                    yield i18n.get(I18nKey.AUDIT_CHANGES_SET, field, trunc(to));
                }
                yield i18n.get(I18nKey.AUDIT_CHANGES_FIELD_CHANGED, field, trunc(from), trunc(to));
            }
            case ChangeEntry.MediaChange(var before, var after) -> {
                String label = i18n.get(I18nKey.AUDIT_CHANGES_MEDIA);
                if (before == null || before.isBlank()) {
                    yield i18n.get(I18nKey.AUDIT_CHANGES_SET, label, after);
                }
                yield i18n.get(I18nKey.AUDIT_CHANGES_MEDIA_CHANGED, label, before, after);
            }
        };
    }

    private String trunc(String s) {
        if (s == null || s.isBlank()) return EMPTY_VALUE;
        if (s.length() <= 600) return s;
        return i18n.get(I18nKey.AUDIT_VALUE_TRUNCATED, s.substring(0, 600));
    }
}
