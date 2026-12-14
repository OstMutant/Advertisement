package org.ost.marketplace.ui.query.elements.fields;

import com.vaadin.flow.component.combobox.ComboBox;

import static org.ost.marketplace.ui.query.utils.HighlighterUtil.setDefaultBorder;

/** Single-select combo box with the query-field border, placeholder and a clear button; empty means no choice. */
public class QueryComboField<T> extends ComboBox<T> {

    public QueryComboField(String placeholder, T[] items) {
        addClassName("query-combo");
        setDefaultBorder(this);
        setPlaceholder(placeholder);
        setClearButtonVisible(true);
        setItems(items);
    }
}
