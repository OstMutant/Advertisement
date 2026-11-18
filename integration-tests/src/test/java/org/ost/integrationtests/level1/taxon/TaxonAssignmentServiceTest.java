package org.ost.integrationtests.level1.taxon;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ost.platform.core.model.EntityType;
import org.ost.taxon.repository.TaxonAssignmentRepository;
import org.ost.taxon.repository.TaxonRepository;
import org.ost.taxon.services.TaxonAssignmentService;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Replacing the assignments of an entity refuses a taxon id that does not exist and assigns nothing, and assigns each new id when all of them exist. */
@ExtendWith(MockitoExtension.class)
class TaxonAssignmentServiceTest {

    private static final Long ENTITY_ID = 7L;

    @Mock private TaxonAssignmentRepository assignmentRepository;
    @Mock private TaxonRepository taxonRepository;

    @Test
    void replaceAssignments_unknownTaxonId_isRefusedAndAssignsNothing() {
        when(assignmentRepository.findAllByEntity(EntityType.ADVERTISEMENT.name(), ENTITY_ID)).thenReturn(List.of());
        when(taxonRepository.findExistingIds(Set.of(1L, 999L))).thenReturn(Set.of(1L));
        TaxonAssignmentService service = new TaxonAssignmentService(assignmentRepository, taxonRepository);

        assertThatThrownBy(() -> service.replaceAssignments(EntityType.ADVERTISEMENT, ENTITY_ID, Set.of(1L, 999L)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("999");

        verify(assignmentRepository, never()).assign(anyString(), anyLong(), anyLong());
        verify(assignmentRepository, never()).unassign(anyString(), anyLong(), anyLong());
    }

    @Test
    void replaceAssignments_existingTaxonIds_assignsEachNewOne() {
        when(assignmentRepository.findAllByEntity(EntityType.ADVERTISEMENT.name(), ENTITY_ID)).thenReturn(List.of());
        when(taxonRepository.findExistingIds(Set.of(1L, 2L))).thenReturn(Set.of(1L, 2L));
        TaxonAssignmentService service = new TaxonAssignmentService(assignmentRepository, taxonRepository);

        service.replaceAssignments(EntityType.ADVERTISEMENT, ENTITY_ID, Set.of(1L, 2L));

        verify(assignmentRepository).assign(EntityType.ADVERTISEMENT.name(), ENTITY_ID, 1L);
        verify(assignmentRepository).assign(EntityType.ADVERTISEMENT.name(), ENTITY_ID, 2L);
    }
}
