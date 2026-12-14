package org.ost.integrationtests.level1.advertisement;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ost.advertisement.repository.AdvertisementRepository;
import org.ost.advertisement.services.AdvertisementService;
import org.ost.integrationtests.support.AdvertisementServiceTestSupport;
import org.ost.platform.advertisement.dto.AdvertisementFilterDto;
import org.ost.platform.core.ComponentFactory;
import org.ost.platform.core.OptionalComponentUnavailableException;
import org.ost.platform.core.model.EntityType;
import org.ost.platform.core.model.SqlPredicate;
import org.ost.platform.taxon.spi.TaxonPort;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Covers the delegation of {@link AdvertisementService}'s query and count to {@link TaxonPort#categoryAndCityPredicate}, including the no-restriction and starter-absent cases. */
@ExtendWith(MockitoExtension.class)
class AdvertisementServiceCategoryFilterTest {

    @Mock
    private AdvertisementRepository repository;
    @Mock
    private ComponentFactory<TaxonPort> taxonPortFactory;
    @Mock
    private TaxonPort taxonPort;

    private AdvertisementService newService() {
        return AdvertisementServiceTestSupport.newService(repository, taxonPortFactory);
    }

    @Test
    void getFiltered_taxonPredicateResolved_passesPredicateToRepository() {
        AdvertisementFilterDto filter = AdvertisementFilterDto.builder().categoryIds(Set.of(1L)).build();
        SqlPredicate predicate = new SqlPredicate("a.id = :_one", Map.of("_one", 100L));
        when(taxonPortFactory.get()).thenReturn(taxonPort);
        when(taxonPort.categoryAndCityPredicate(EntityType.ADVERTISEMENT, AdvertisementRepository.ID, Set.of(1L), null)).thenReturn(Optional.of(predicate));

        newService().getFiltered(filter, 0, 10, Sort.unsorted());

        verify(repository).findByFilter(eq(filter), any(Pageable.class), eq(predicate));
    }

    @Test
    void getFiltered_cityAndCategoriesRequested_passesBothToThePort() {
        AdvertisementFilterDto filter = AdvertisementFilterDto.builder().categoryIds(Set.of(1L)).cityTaxonId(7L).build();
        SqlPredicate predicate = new SqlPredicate("a.id = :_one", Map.of("_one", 100L));
        when(taxonPortFactory.get()).thenReturn(taxonPort);
        when(taxonPort.categoryAndCityPredicate(EntityType.ADVERTISEMENT, AdvertisementRepository.ID, Set.of(1L), 7L)).thenReturn(Optional.of(predicate));

        newService().getFiltered(filter, 0, 10, Sort.unsorted());

        verify(repository).findByFilter(eq(filter), any(Pageable.class), eq(predicate));
    }

    @Test
    void getFiltered_taxonStarterAbsentAndCategoriesRequested_throwsUnavailableAndQueriesNothing() {
        AdvertisementFilterDto filter = AdvertisementFilterDto.builder().categoryIds(Set.of(1L)).build();
        when(taxonPortFactory.get()).thenThrow(new OptionalComponentUnavailableException(TaxonPort.class, new RuntimeException()));
        AdvertisementService service = newService();

        assertThatThrownBy(() -> service.getFiltered(filter, 0, 10, Sort.unsorted()))
                .isInstanceOf(OptionalComponentUnavailableException.class);

        verifyNoInteractions(repository);
    }

    @Test
    void getFiltered_taxonStarterAbsentAndCityRequested_throwsUnavailableAndQueriesNothing() {
        AdvertisementFilterDto filter = AdvertisementFilterDto.builder().cityTaxonId(7L).build();
        when(taxonPortFactory.get()).thenThrow(new OptionalComponentUnavailableException(TaxonPort.class, new RuntimeException()));
        AdvertisementService service = newService();

        assertThatThrownBy(() -> service.getFiltered(filter, 0, 10, Sort.unsorted()))
                .isInstanceOf(OptionalComponentUnavailableException.class);

        verifyNoInteractions(repository);
    }

    @Test
    void getFiltered_noTaxonFilterRequested_passesNullPredicateWithoutTouchingTheTaxonPort() {
        AdvertisementFilterDto filter = AdvertisementFilterDto.builder().categoryIds(null).build();

        newService().getFiltered(filter, 0, 10, Sort.unsorted());

        verify(repository).findByFilter(eq(filter), any(Pageable.class), isNull());
        verifyNoInteractions(taxonPortFactory);
    }

    @Test
    void count_taxonPredicateResolved_passesPredicateToRepository() {
        AdvertisementFilterDto filter = AdvertisementFilterDto.builder().categoryIds(Set.of(1L)).build();
        SqlPredicate predicate = new SqlPredicate("a.id = :_one", Map.of("_one", 100L));
        when(taxonPortFactory.get()).thenReturn(taxonPort);
        when(taxonPort.categoryAndCityPredicate(EntityType.ADVERTISEMENT, AdvertisementRepository.ID, Set.of(1L), null)).thenReturn(Optional.of(predicate));

        newService().count(filter);

        verify(repository).countByFilter(eq(filter), eq(predicate));
    }

    @Test
    void count_taxonStarterAbsentAndCategoriesRequested_throwsUnavailableAndQueriesNothing() {
        AdvertisementFilterDto filter = AdvertisementFilterDto.builder().categoryIds(Set.of(1L)).build();
        when(taxonPortFactory.get()).thenThrow(new OptionalComponentUnavailableException(TaxonPort.class, new RuntimeException()));
        AdvertisementService service = newService();

        assertThatThrownBy(() -> service.count(filter))
                .isInstanceOf(OptionalComponentUnavailableException.class);

        verifyNoInteractions(repository);
    }

    @Test
    void count_noTaxonFilterRequested_passesNullPredicateWithoutTouchingTheTaxonPort() {
        AdvertisementFilterDto filter = AdvertisementFilterDto.builder().categoryIds(null).build();

        newService().count(filter);

        verify(repository).countByFilter(eq(filter), isNull());
        verifyNoInteractions(taxonPortFactory);
    }
}
