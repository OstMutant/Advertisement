package org.ost.integrationtests.level1.taxon;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ost.platform.core.model.EntityType;
import org.ost.platform.taxon.model.TaxonType;
import org.ost.taxon.entities.TaxonAssignment;
import org.ost.taxon.repository.TaxonAssignmentRepository;
import org.ost.taxon.repository.TaxonRepository;
import org.ost.taxon.services.TaxonAssignmentService;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Replacing the assignments of an entity refuses an unknown taxon id and an id of another type than claimed before writing anything, and applies the whole union when every id is as claimed. */
@ExtendWith(MockitoExtension.class)
class TaxonAssignmentServiceTest {

    private static final Long ENTITY_ID = 7L;
    private static final String ENTITY_TYPE = EntityType.ADVERTISEMENT.name();

    @Mock private TaxonAssignmentRepository assignmentRepository;
    @Mock private TaxonRepository taxonRepository;

    private TaxonAssignmentService service() {
        return new TaxonAssignmentService(assignmentRepository, taxonRepository);
    }

    private void verifyNothingWritten() {
        verify(assignmentRepository, never()).assign(anyString(), anyLong(), anyLong());
        verify(assignmentRepository, never()).unassign(anyString(), anyLong(), anyLong());
    }

    @Test
    void replaceAssignments_unknownTaxonId_isRefusedAndAssignsNothing() {
        when(taxonRepository.findTypesByIds(Set.of(1L, 999L))).thenReturn(Map.of(1L, TaxonType.CATEGORY));

        assertThatThrownBy(() -> service().replaceAssignments(EntityType.ADVERTISEMENT, ENTITY_ID,
                Map.of(TaxonType.CATEGORY, Set.of(1L, 999L), TaxonType.CITY, Set.of())))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("999");

        verifyNothingWritten();
    }

    @Test
    void replaceAssignments_cityIdClaimedAsCategory_isRefusedAndAssignsNothing() {
        when(taxonRepository.findTypesByIds(Set.of(1L, 2L))).thenReturn(Map.of(1L, TaxonType.CATEGORY, 2L, TaxonType.CITY));

        assertThatThrownBy(() -> service().replaceAssignments(EntityType.ADVERTISEMENT, ENTITY_ID,
                Map.of(TaxonType.CATEGORY, Set.of(1L, 2L), TaxonType.CITY, Set.of())))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("[2]")
                .hasMessageContaining("CATEGORY");

        verifyNothingWritten();
    }

    @Test
    void replaceAssignments_categoryIdClaimedAsCity_isRefusedAndAssignsNothing() {
        when(taxonRepository.findTypesByIds(Set.of(1L))).thenReturn(Map.of(1L, TaxonType.CATEGORY));

        assertThatThrownBy(() -> service().replaceAssignments(EntityType.ADVERTISEMENT, ENTITY_ID,
                Map.of(TaxonType.CATEGORY, Set.of(), TaxonType.CITY, Set.of(1L))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("[1]")
                .hasMessageContaining("CITY");

        verifyNothingWritten();
    }

    @Test
    void replaceAssignments_everyIdAsClaimed_assignsEachNewOne() {
        when(assignmentRepository.findAllByEntity(ENTITY_TYPE, ENTITY_ID)).thenReturn(List.of());
        when(taxonRepository.findTypesByIds(Set.of(1L, 2L, 3L)))
                .thenReturn(Map.of(1L, TaxonType.CATEGORY, 2L, TaxonType.CATEGORY, 3L, TaxonType.CITY));

        service().replaceAssignments(EntityType.ADVERTISEMENT, ENTITY_ID,
                Map.of(TaxonType.CATEGORY, Set.of(1L, 2L), TaxonType.CITY, Set.of(3L)));

        verify(assignmentRepository).assign(ENTITY_TYPE, ENTITY_ID, 1L);
        verify(assignmentRepository).assign(ENTITY_TYPE, ENTITY_ID, 2L);
        verify(assignmentRepository).assign(ENTITY_TYPE, ENTITY_ID, 3L);
    }

    @Test
    void replaceAssignments_aTypeAbsentFromTheMap_removesTheAssignmentsOfThatType() {
        TaxonAssignment keptCategory = TaxonAssignment.builder().entityType(ENTITY_TYPE).entityId(ENTITY_ID).taxonId(1L).build();
        TaxonAssignment oldCity = TaxonAssignment.builder().entityType(ENTITY_TYPE).entityId(ENTITY_ID).taxonId(3L).build();
        when(assignmentRepository.findAllByEntity(ENTITY_TYPE, ENTITY_ID)).thenReturn(List.of(keptCategory, oldCity));
        when(taxonRepository.findTypesByIds(Set.of(1L))).thenReturn(Map.of(1L, TaxonType.CATEGORY));

        service().replaceAssignments(EntityType.ADVERTISEMENT, ENTITY_ID, Map.of(TaxonType.CATEGORY, Set.of(1L)));

        verify(assignmentRepository).unassign(ENTITY_TYPE, ENTITY_ID, 3L);
        verify(assignmentRepository, never()).unassign(ENTITY_TYPE, ENTITY_ID, 1L);
        verify(assignmentRepository, never()).assign(anyString(), anyLong(), anyLong());
    }

    @Test
    void replaceAssignments_emptyMap_removesEveryCurrentAssignmentWithoutRefusal() {
        TaxonAssignment current = TaxonAssignment.builder().entityType(ENTITY_TYPE).entityId(ENTITY_ID).taxonId(1L).build();
        when(assignmentRepository.findAllByEntity(ENTITY_TYPE, ENTITY_ID)).thenReturn(List.of(current));
        when(taxonRepository.findTypesByIds(Set.of())).thenReturn(Map.of());

        assertThatCode(() -> service().replaceAssignments(EntityType.ADVERTISEMENT, ENTITY_ID, Map.of()))
                .doesNotThrowAnyException();

        verify(assignmentRepository).unassign(ENTITY_TYPE, ENTITY_ID, 1L);
        verify(assignmentRepository, never()).assign(anyString(), anyLong(), anyLong());
    }
}
