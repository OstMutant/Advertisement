package org.ost.provider.fixture;

import org.ost.platform.core.model.EntityType;
import org.ost.platform.taxon.model.TaxonType;
import org.ost.platform.taxon.spi.TaxonPort;

import java.util.Map;
import java.util.Set;

/** Fixture in a starter package that calls the taxon assignment write directly. */
public class TaxonAssignmentWriteViolatingFixture {

    public void write(TaxonPort taxonPort, EntityType entityType, Long entityId, Map<TaxonType, Set<Long>> idsByType) {
        taxonPort.replaceAssignments(entityType, entityId, idsByType);
    }
}
