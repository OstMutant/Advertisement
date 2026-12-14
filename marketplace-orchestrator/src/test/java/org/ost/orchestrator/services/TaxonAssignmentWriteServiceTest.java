package org.ost.orchestrator.services;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ost.platform.core.ComponentFactory;
import org.ost.platform.core.model.EntityType;
import org.ost.platform.taxon.model.TaxonType;
import org.ost.platform.taxon.spi.TaxonPort;

import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;

/** {@link TaxonAssignmentWriteService#replace} hands the port the categories and the city each under its own type, and {@code clear} hands it nothing under either. */
@ExtendWith(MockitoExtension.class)
class TaxonAssignmentWriteServiceTest {

    @Mock private ComponentFactory<TaxonPort> taxonPortFactory;
    @Mock private TaxonPort taxonPort;

    private TaxonAssignmentWriteService service() {
        doAnswer(invocation -> {
            invocation.<Consumer<TaxonPort>>getArgument(0).accept(taxonPort);
            return null;
        }).when(taxonPortFactory).ifAvailable(any());
        return new TaxonAssignmentWriteService(taxonPortFactory);
    }

    @Test
    void replace_categoriesAndCity_areListedUnderTheirOwnTypes() {
        service().replace(EntityType.ADVERTISEMENT, 7L, Set.of(1L, 2L), 5L);

        verify(taxonPort).replaceAssignments(EntityType.ADVERTISEMENT, 7L,
                Map.of(TaxonType.CATEGORY, Set.of(1L, 2L), TaxonType.CITY, Set.of(5L)));
    }

    @Test
    void replace_noCity_listsNoCity() {
        service().replace(EntityType.PROVIDER_PROFILE, 7L, Set.of(1L), null);

        verify(taxonPort).replaceAssignments(EntityType.PROVIDER_PROFILE, 7L,
                Map.of(TaxonType.CATEGORY, Set.of(1L), TaxonType.CITY, Set.of()));
    }

    @Test
    void clear_listsNothingUnderEitherType() {
        service().clear(EntityType.ADVERTISEMENT, 7L);

        verify(taxonPort).replaceAssignments(EntityType.ADVERTISEMENT, 7L,
                Map.of(TaxonType.CATEGORY, Set.of(), TaxonType.CITY, Set.of()));
    }
}
