package org.ost.marketplace.ui.views.utils;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.html.FieldSet;
import com.vaadin.flow.component.html.H4;
import lombok.NoArgsConstructor;
import lombok.NonNull;

import static lombok.AccessLevel.PRIVATE;

/** Builds the labelled group of one language tab of a taxon form or view: a fieldset whose legend holds the heading. */
@NoArgsConstructor(access = PRIVATE)
public final class TaxonLocaleGroupUtil {

    public static FieldSet of(@NonNull String label, @NonNull Component... content) {
        H4 heading = new H4(label);
        heading.addClassName("taxon-locale-label");
        FieldSet.Legend legend = new FieldSet.Legend();
        legend.add(heading);
        FieldSet group = new FieldSet(legend);
        group.add(content);
        group.addClassName("taxon-locale-content");
        return group;
    }
}
