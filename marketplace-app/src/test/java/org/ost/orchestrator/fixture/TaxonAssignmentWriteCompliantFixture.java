package org.ost.orchestrator.fixture;

import org.ost.platform.core.model.EntityType;
import org.ost.platform.taxon.model.TaxonType;
import org.ost.platform.taxon.spi.TaxonPort;

import java.util.Map;
import java.util.Set;

/** Fixture in the orchestrator package that makes the taxon assignment write the rule allows. */
public class TaxonAssignmentWriteCompliantFixture {

    public void write(TaxonPort taxonPort, EntityType entityType, Long entityId, Map<TaxonType, Set<Long>> idsByType) {
        taxonPort.replaceAssignments(entityType, entityId, idsByType);
    }
}
