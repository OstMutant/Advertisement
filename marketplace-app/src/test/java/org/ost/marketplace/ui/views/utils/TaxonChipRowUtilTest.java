package org.ost.marketplace.ui.views.utils;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.html.Div;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.ost.platform.taxon.dto.TaxonDto;
import org.ost.platform.taxon.model.TaxonType;

import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;

/** A chip row lists the taxons of one type, and only a deleted taxon carries the chip's deleted class. */
class TaxonChipRowUtilTest {

    private static final String ROW = "row-class";
    private static final String CHIP = "chip-class";
    private static final String LABEL = "Categories";

    private static TaxonDto taxon(TaxonType type, String name, boolean deleted) {
        return TaxonDto.builder().id(1L).type(type).name(name).description("").deleted(deleted).build();
    }

    static Stream<Arguments> chips() {
        return Stream.of(
                arguments(TaxonType.CATEGORY, false),
                arguments(TaxonType.CATEGORY, true),
                arguments(TaxonType.CITY, false),
                arguments(TaxonType.CITY, true));
    }

    @ParameterizedTest
    @MethodSource("chips")
    void buildChipRow_chipCarriesTheDeletedClassOnlyWhenTheTaxonIsDeleted(TaxonType type, boolean deleted) {
        Div card = new Div();

        TaxonChipRowUtil.buildChipRow(card, List.of(taxon(type, "Name", deleted)), type, ROW, CHIP, LABEL);

        Component row = card.getChildren().findFirst().orElseThrow();
        assertThat(row.getElement().getClassList()).contains(ROW);
        assertThat(row.getElement().getAttribute("aria-label")).isEqualTo(LABEL);
        Component chip = row.getChildren().filter(c -> c.getElement().getClassList().contains(CHIP)).findFirst().orElseThrow();
        assertThat(chip.getElement().getText()).isEqualTo("Name");
        assertThat(chip.getElement().getClassList().contains(CHIP + "--deleted")).isEqualTo(deleted);
    }

    @Test
    void buildChipRow_onlyTheRequestedTypeIsListed() {
        Div card = new Div();

        TaxonChipRowUtil.buildChipRow(card,
                List.of(taxon(TaxonType.CATEGORY, "Electronics", false), taxon(TaxonType.CITY, "Lviv", false)),
                TaxonType.CITY, ROW, CHIP, LABEL);

        assertThat(card.getElement().getTextRecursively()).contains("Lviv").doesNotContain("Electronics");
    }

    @Test
    void buildChipRow_noTaxonOfTheType_addsNoRow() {
        Div card = new Div();

        TaxonChipRowUtil.buildChipRow(card, List.of(taxon(TaxonType.CITY, "Lviv", false)), TaxonType.CATEGORY, ROW, CHIP, LABEL);

        assertThat(card.getChildren().count()).isZero();
    }
}
