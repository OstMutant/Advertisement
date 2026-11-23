package org.ost.orchestrator.services;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.ost.platform.core.ComponentFactory;
import org.ost.platform.core.model.EntityType;
import org.ost.platform.taxon.model.TaxonType;
import org.ost.platform.taxon.spi.TaxonPort;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.Set;

/** Shared {@link TaxonPort#replaceAssignments} write, reused by every domain's save/delete path. */
@Service
@RequiredArgsConstructor
public class TaxonAssignmentWriteService {

    private final ComponentFactory<TaxonPort> taxonPortFactory;

    /** Replaces the entity's categories and city; an absent city ({@code null}) leaves it without one. */
    public void replace(@NonNull EntityType entityType, @NonNull Long entityId, @NonNull Set<Long> categoryIds, Long cityId) {
        Map<TaxonType, Set<Long>> idsByType = Map.of(
                TaxonType.CATEGORY, categoryIds,
                TaxonType.CITY, cityId == null ? Set.of() : Set.of(cityId));
        taxonPortFactory.ifAvailable(p -> p.replaceAssignments(entityType, entityId, idsByType));
    }

    public void clear(@NonNull EntityType entityType, @NonNull Long entityId) {
        replace(entityType, entityId, Set.of(), null);
    }
}
