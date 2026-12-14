package org.ost.marketplace.ui.views.utils;

import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.NonNull;
import org.ost.platform.taxon.dto.TaxonDto;
import org.ost.platform.taxon.model.TaxonType;

import java.util.List;

/** Builds the labelled row of taxon chips shared by every overlay that lists a record's categories or city; a deleted taxon gets the chip's {@code --deleted} class. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class TaxonChipRowUtil {

    private static final String DELETED_SUFFIX = "--deleted";

    /** Adds a row of chips for the taxons of {@code type} to {@code card}; adds nothing when there are none. */
    public static void buildChipRow(@NonNull Div card, @NonNull List<TaxonDto> taxons, @NonNull TaxonType type,
                                    @NonNull String rowCssClass, @NonNull String chipCssClass, @NonNull String ariaLabel) {
        List<TaxonDto> matching = taxons.stream().filter(t -> t.getType() == type).toList();
        if (matching.isEmpty()) return;
        Div row = new Div();
        row.addClassName(rowCssClass);
        row.getElement().setAttribute("role", "list");
        row.getElement().setAttribute("aria-label", ariaLabel);
        Span label = new Span(ariaLabel + ":");
        label.addClassName("overlay-chips-label");
        row.add(label);
        matching.forEach(taxon -> {
            Span chip = new Span(taxon.getName());
            chip.addClassName(chipCssClass);
            if (taxon.isDeleted()) chip.addClassName(chipCssClass + DELETED_SUFFIX);
            chip.getElement().setAttribute("role", "listitem");
            row.add(chip);
        });
        card.add(row);
    }
}
