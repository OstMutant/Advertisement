package org.ost.integrationtests.level1.advertisement;

import org.junit.jupiter.api.Test;
import org.ost.platform.advertisement.dto.AdvertisementSnapshotDto;
import org.ost.platform.advertisement.model.AdKind;
import org.ost.platform.core.model.ChangeEntry;
import org.ost.platform.core.model.ChangeEntry.FieldChange;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Plain unit test of {@code AdvertisementSnapshotDto}'s diff, expandWithChanges and constructor, with no Spring context and no database. */
class AdvertisementSnapshotDtoTest {

    @Test
    void diff_noPrevious_returnsChangesForAllSetFields() {
        AdvertisementSnapshotDto current = new AdvertisementSnapshotDto(
                "Title", "Description", AdKind.OFFER, List.of(1L, 2L), null, null);

        List<ChangeEntry> changes = current.diff(null);

        assertThat(changes).containsExactlyInAnyOrder(
                new FieldChange(AdvertisementSnapshotDto.Fields.title, null, "Title"),
                new FieldChange(AdvertisementSnapshotDto.Fields.description, null, "Description"),
                new FieldChange(AdvertisementSnapshotDto.Fields.adKind, "", "OFFER"),
                new FieldChange(AdvertisementSnapshotDto.Fields.categoryIds, "", "1, 2"));
    }

    @Test
    void diff_identicalSnapshots_returnsNoChanges() {
        AdvertisementSnapshotDto previous = new AdvertisementSnapshotDto(
                "Title", "Description", AdKind.OFFER, List.of(1L, 2L), null, null);
        AdvertisementSnapshotDto current = new AdvertisementSnapshotDto(
                "Title", "Description", AdKind.OFFER, List.of(1L, 2L), null, null);

        List<ChangeEntry> changes = current.diff(previous);

        assertThat(changes).isEmpty();
    }

    @Test
    void diff_titleChanged_returnsSingleFieldChange() {
        AdvertisementSnapshotDto previous = new AdvertisementSnapshotDto(
                "Old title", "Description", AdKind.OFFER, List.of(), null, null);
        AdvertisementSnapshotDto current = new AdvertisementSnapshotDto(
                "New title", "Description", AdKind.OFFER, List.of(), null, null);

        List<ChangeEntry> changes = current.diff(previous);

        assertThat(changes).containsExactly(
                new FieldChange(AdvertisementSnapshotDto.Fields.title, "Old title", "New title"));
    }

    @Test
    void diff_descriptionChanged_returnsSingleFieldChange() {
        AdvertisementSnapshotDto previous = new AdvertisementSnapshotDto(
                "Title", "Old description", AdKind.OFFER, List.of(), null, null);
        AdvertisementSnapshotDto current = new AdvertisementSnapshotDto(
                "Title", "New description", AdKind.OFFER, List.of(), null, null);

        List<ChangeEntry> changes = current.diff(previous);

        assertThat(changes).containsExactly(
                new FieldChange(AdvertisementSnapshotDto.Fields.description, "Old description", "New description"));
    }

    @Test
    void diff_categoryIdsChanged_returnsSortedJoinedStrings() {
        AdvertisementSnapshotDto previous = new AdvertisementSnapshotDto(
                "Title", "Description", AdKind.OFFER, List.of(3L, 1L), null, null);
        AdvertisementSnapshotDto current = new AdvertisementSnapshotDto(
                "Title", "Description", AdKind.OFFER, List.of(2L, 5L), null, null);

        List<ChangeEntry> changes = current.diff(previous);

        assertThat(changes).containsExactly(
                new FieldChange(AdvertisementSnapshotDto.Fields.categoryIds, "1, 3", "2, 5"));
    }

    @Test
    void diff_cityTaxonIdChanged_returnsSingleFieldChange() {
        AdvertisementSnapshotDto previous = new AdvertisementSnapshotDto(
                "Title", "Description", AdKind.OFFER, List.of(), 1L, null);
        AdvertisementSnapshotDto current = new AdvertisementSnapshotDto(
                "Title", "Description", AdKind.OFFER, List.of(), 2L, null);

        List<ChangeEntry> changes = current.diff(previous);

        assertThat(changes).containsExactly(
                new FieldChange(AdvertisementSnapshotDto.Fields.cityTaxonId, "1", "2"));
    }

    @Test
    void diff_cityTaxonIdAddedFromNull_fromIsEmptyString() {
        AdvertisementSnapshotDto previous = new AdvertisementSnapshotDto(
                "Title", "Description", AdKind.OFFER, List.of(), null, null);
        AdvertisementSnapshotDto current = new AdvertisementSnapshotDto(
                "Title", "Description", AdKind.OFFER, List.of(), 1L, null);

        List<ChangeEntry> changes = current.diff(previous);

        assertThat(changes).containsExactly(
                new FieldChange(AdvertisementSnapshotDto.Fields.cityTaxonId, "", "1"));
    }

    @Test
    void diff_adKindChanged_returnsSingleFieldChange() {
        AdvertisementSnapshotDto previous = new AdvertisementSnapshotDto(
                "Title", "Description", AdKind.OFFER, List.of(), null, null);
        AdvertisementSnapshotDto current = new AdvertisementSnapshotDto(
                "Title", "Description", AdKind.REQUEST, List.of(), null, null);

        List<ChangeEntry> changes = current.diff(previous);

        assertThat(changes).containsExactly(
                new FieldChange(AdvertisementSnapshotDto.Fields.adKind, "OFFER", "REQUEST"));
    }

    @Test
    void diff_adKindAddedFromNull_fromIsEmptyString() {
        AdvertisementSnapshotDto previous = new AdvertisementSnapshotDto(
                "Title", "Description", null, List.of(), null, null);
        AdvertisementSnapshotDto current = new AdvertisementSnapshotDto(
                "Title", "Description", AdKind.PRODUCT, List.of(), null, null);

        List<ChangeEntry> changes = current.diff(previous);

        assertThat(changes).containsExactly(
                new FieldChange(AdvertisementSnapshotDto.Fields.adKind, "", "PRODUCT"));
    }

    @Test
    void diff_multipleFieldsChanged_returnsAllChangedFields() {
        AdvertisementSnapshotDto previous = new AdvertisementSnapshotDto(
                "Old title", "Old description", AdKind.OFFER, List.of(1L), null, null);
        AdvertisementSnapshotDto current = new AdvertisementSnapshotDto(
                "New title", "New description", AdKind.OFFER, List.of(2L), null, null);

        List<ChangeEntry> changes = current.diff(previous);

        assertThat(changes).containsExactlyInAnyOrder(
                new FieldChange(AdvertisementSnapshotDto.Fields.title, "Old title", "New title"),
                new FieldChange(AdvertisementSnapshotDto.Fields.description, "Old description", "New description"),
                new FieldChange(AdvertisementSnapshotDto.Fields.categoryIds, "1", "2"));
    }

    @Test
    void diff_categoryIdsAddedFromEmpty_fromIsEmptyString() {
        AdvertisementSnapshotDto previous = new AdvertisementSnapshotDto(
                "Title", "Description", AdKind.OFFER, List.of(), null, null);
        AdvertisementSnapshotDto current = new AdvertisementSnapshotDto(
                "Title", "Description", AdKind.OFFER, List.of(1L), null, null);

        List<ChangeEntry> changes = current.diff(previous);

        assertThat(changes).containsExactly(
                new FieldChange(AdvertisementSnapshotDto.Fields.categoryIds, "", "1"));
    }

    @Test
    void expandWithChanges_listChangeForCategoryIds_replacesTheRawCategoryRow() {
        AdvertisementSnapshotDto snapshot = new AdvertisementSnapshotDto(
                "Title", "Desc", AdKind.OFFER, List.of(1L, 2L), null, null);
        ChangeEntry.ListChange listChange = new ChangeEntry.ListChange(
                AdvertisementSnapshotDto.Fields.categoryIds,
                List.of(),
                List.of(new ChangeEntry.ListChange.Item("A", false), new ChangeEntry.ListChange.Item("B", true)));

        List<ChangeEntry> expanded = snapshot.expandWithChanges(List.of(listChange));

        assertThat(expanded).contains(listChange);
        assertThat(expanded)
                .noneMatch(c -> c instanceof FieldChange fc && AdvertisementSnapshotDto.Fields.categoryIds.equals(fc.field()));
        assertThat(expanded).anyMatch(c -> c instanceof FieldChange fc && AdvertisementSnapshotDto.Fields.title.equals(fc.field()));
    }

    @Test
    void constructor_categoryIdsAlwaysSorted_regardlessOfInputOrder() {
        AdvertisementSnapshotDto dto = new AdvertisementSnapshotDto(
                "Title", "Description", AdKind.OFFER, List.of(5L, 1L, 3L), null, null);

        assertThat(dto.categoryIds()).containsExactly(1L, 3L, 5L);
    }

    @Test
    void constructor_nullCategoryIds_defaultsToEmptyList() {
        AdvertisementSnapshotDto dto = new AdvertisementSnapshotDto(
                "Title", "Description", AdKind.OFFER, null, null, null);

        assertThat(dto.categoryIds()).isEmpty();
    }
}
