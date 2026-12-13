package org.ost.integrationtests.level1.taxon;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.ost.integrationtests.AbstractPostgresIntegrationTest;
import org.ost.integrationtests.support.RepositoryTestSupport;
import org.ost.integrationtests.support.TestDataCleaner;
import org.ost.platform.core.model.EntityType;
import org.ost.platform.taxon.dto.TaxonDto;
import org.ost.platform.taxon.dto.TaxonFilterDto;
import org.ost.platform.taxon.model.TaxonType;
import org.ost.platform.taxon.spi.TaxonPort;
import org.ost.taxon.config.TaxonAutoConfiguration;
import org.ost.taxon.entities.Taxon;
import org.ost.taxon.entities.TaxonTranslation;
import org.ost.taxon.repository.TaxonRepository;
import org.ost.taxon.repository.TaxonTranslationRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** Verifies the management reads of {@code TaxonPort}: a filtered page with its translations and times, the matching count, and usage counts of the given ids only. */
@SpringBootTest(classes = {
        TaxonAutoConfiguration.class,
        RepositoryTestSupport.class
})
class TaxonPortManagementPageTest extends AbstractPostgresIntegrationTest {

    @Autowired
    private TaxonPort taxonPort;

    @Autowired
    private TaxonRepository taxonRepository;

    @Autowired
    private TaxonTranslationRepository translationRepository;

    @Autowired
    private JdbcClient jdbcClient;

    @BeforeEach
    void cleanDatabase() {
        TestDataCleaner.cleanAll(jdbcClient);
    }

    private Long city(String english, String ukrainian) {
        Taxon taxon = taxonRepository.save(Taxon.builder().type(TaxonType.CITY).build());
        translationRepository.saveAll(taxon.getId(), List.of(
                TaxonTranslation.builder().locale("en").name(english).description("").build(),
                TaxonTranslation.builder().locale("uk").name(ukrainian).description("").build()));
        return taxon.getId();
    }

    @Test
    void getPageByType_andCountByType_agreeOnTheFilter_andReturnLocalisedEntriesWithTimes() {
        city("Lviv", "Львів");
        city("Kyiv", "Київ");
        city("Odesa", "Одеса");
        TaxonFilterDto filter = TaxonFilterDto.builder().name("iv").build();

        List<TaxonDto> page = taxonPort.getPageByType(TaxonType.CITY, Locale.forLanguageTag("uk"), filter,
                PageRequest.of(0, 1, Sort.by(TaxonDto.Fields.name)));

        assertThat(taxonPort.countByType(TaxonType.CITY, filter)).isEqualTo(2);
        assertThat(page).singleElement().satisfies(entry -> {
            assertThat(entry.getName()).isEqualTo("Київ");
            assertThat(entry.getCreatedAt()).isNotNull();
            assertThat(entry.getUpdatedAt()).isNotNull();
        });
    }

    @Test
    void getPageByType_sortedByName_showsAndOrdersTheNamesOfTheRequestedLocale() {
        city("Apple", "Яблуко");
        city("Zebra", "Авто");
        PageRequest byName = PageRequest.of(0, 10, Sort.by(TaxonDto.Fields.name));

        List<TaxonDto> english = taxonPort.getPageByType(TaxonType.CITY, Locale.ENGLISH, TaxonFilterDto.empty(), byName);
        List<TaxonDto> ukrainian = taxonPort.getPageByType(TaxonType.CITY, Locale.forLanguageTag("uk"), TaxonFilterDto.empty(), byName);

        assertThat(english).extracting(TaxonDto::getName).containsExactly("Apple", "Zebra");
        assertThat(ukrainian).extracting(TaxonDto::getName).containsExactly("Авто", "Яблуко");
    }

    @Test
    void getUsageCounts_countsOnlyTheGivenIds() {
        Long used = city("Used", "Використане");
        Long other = city("Other", "Інше");
        taxonPort.replaceAssignments(EntityType.ADVERTISEMENT, 1L, Map.of(TaxonType.CITY, Set.of(used)));
        taxonPort.replaceAssignments(EntityType.ADVERTISEMENT, 2L, Map.of(TaxonType.CITY, Set.of(other)));

        assertThat(taxonPort.getUsageCounts(Set.of(used))).containsExactly(Map.entry(used, 1L));
    }
}
