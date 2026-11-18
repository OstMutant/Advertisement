package org.ost.taxon.services;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.ost.platform.core.model.EntityType;
import org.ost.platform.core.model.SqlColumn;
import org.ost.platform.core.model.SqlPredicate;
import org.ost.taxon.entities.TaxonAssignment;
import org.ost.taxon.repository.TaxonAssignmentRepository;
import org.ost.taxon.repository.TaxonRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/** Assignment-side operations: which taxon ids are attached to a given {@code (EntityType, entityId)} pair, kept separate from {@link TaxonService}'s catalog-side lifecycle since the two are independent write paths. */
@Slf4j
@Service
@RequiredArgsConstructor
public class TaxonAssignmentService {

    private final TaxonAssignmentRepository assignmentRepository;
    private final TaxonRepository           taxonRepository;

    @Transactional
    public void replaceAssignments(@NonNull EntityType entityType, @NonNull Long entityId,
                                   @NonNull Set<Long> newTaxonIds) {
        Set<Long> current = assignmentRepository
                .findAllByEntity(entityType.name(), entityId)
                .stream()
                .map(TaxonAssignment::getTaxonId)
                .collect(Collectors.toSet());

        Set<Long> toAdd    = newTaxonIds.stream().filter(id -> !current.contains(id)).collect(Collectors.toSet());
        Set<Long> toRemove = current.stream().filter(id -> !newTaxonIds.contains(id)).collect(Collectors.toSet());

        // A soft-deleted taxon still exists, so a snapshot restore may assign it again; only an id with no row is refused.
        Set<Long> unknown = new HashSet<>(toAdd);
        unknown.removeAll(taxonRepository.findExistingIds(toAdd));
        if (!unknown.isEmpty()) {
            throw new IllegalArgumentException("Unknown taxon id(s): " + new TreeSet<>(unknown));
        }

        log.info("Taxon assignments replace: entityType={}, entityId={}, added={}, removed={}",
                entityType, entityId, toAdd.size(), toRemove.size());

        for (Long taxonId : toRemove) {
            assignmentRepository.unassign(entityType.name(), entityId, taxonId);
        }
        for (Long taxonId : toAdd) {
            assignmentRepository.assign(entityType.name(), entityId, taxonId);
        }
    }

    public List<TaxonAssignment> getForEntity(@NonNull EntityType entityType, @NonNull Long entityId) {
        return assignmentRepository.findAllByEntity(entityType.name(), entityId);
    }

    public Map<Long, List<TaxonAssignment>> getForEntities(@NonNull EntityType entityType,
                                                            @NonNull Set<Long> entityIds) {
        return assignmentRepository.findAllByEntities(entityType.name(), entityIds)
                .stream()
                .collect(Collectors.groupingBy(TaxonAssignment::getEntityId));
    }

    public Optional<SqlPredicate> categoryAndCityPredicate(@NonNull EntityType entityType, @NonNull SqlColumn entityId,
                                                            Set<Long> categoryIds, Long cityTaxonId) {
        return assignmentRepository.categoryAndCityPredicate(entityType.name(), entityId, categoryIds, cityTaxonId);
    }

    public Map<Long, Long> countByTaxonIds(@NonNull Set<Long> taxonIds) {
        return assignmentRepository.countByTaxonIds(taxonIds);
    }
}
