package org.ost.orchestrator.fixture;

import org.ost.platform.core.model.EntityType;
import org.ost.platform.taxon.spi.TaxonPort;

import java.util.Set;

/** Fixture in the orchestrator package that makes the taxon assignment write the rule allows. */
public class TaxonAssignmentWriteCompliantFixture {

    public void write(TaxonPort taxonPort, EntityType entityType, Long entityId, Set<Long> taxonIds) {
        taxonPort.replaceAssignments(entityType, entityId, taxonIds);
    }
}
