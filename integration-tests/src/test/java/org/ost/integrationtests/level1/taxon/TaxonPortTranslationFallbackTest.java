package org.ost.integrationtests.level1.taxon;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.ost.integrationtests.AbstractPostgresIntegrationTest;
import org.ost.integrationtests.support.RepositoryTestSupport;
import org.ost.integrationtests.support.TestDataCleaner;
import org.ost.platform.taxon.dto.TaxonDto;
import org.ost.platform.taxon.model.TaxonType;
import org.ost.platform.taxon.spi.TaxonPort;
import org.ost.taxon.config.TaxonAutoConfiguration;
import org.ost.taxon.entities.Taxon;
import org.ost.taxon.entities.TaxonTranslation;
import org.ost.taxon.repository.TaxonRepository;
import org.ost.taxon.repository.TaxonTranslationRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** The translation {@code TaxonPort} returns for a taxon; the fixtures go through the repositories, since TaxonService refuses an incomplete translation set. */
@SpringBootTest(classes = {
        TaxonAutoConfiguration.class,
        RepositoryTestSupport.class
})
class TaxonPortTranslationFallbackTest extends AbstractPostgresIntegrationTest {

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

    private Long createTaxonWithTranslations(TaxonTranslation... translations) {
        Taxon taxon = taxonRepository.save(Taxon.builder().type(TaxonType.CATEGORY).build());
        translationRepository.saveAll(taxon.getId(), List.of(translations));
        return taxon.getId();
    }

    private static TaxonTranslation translation(String locale, String name) {
        return TaxonTranslation.builder().locale(locale).name(name).description(name + " description").build();
    }

    @Test
    void findById_requestedLocaleAvailable_returnsRequestedTranslation() {
        Long id = createTaxonWithTranslations(
                translation("en", "Electronics"),
                translation("uk", "Електроніка"));

        Optional<TaxonDto> result = taxonPort.findById(id, Locale.forLanguageTag("uk"));

        assertThat(result).isPresent();
        assertThat(result.get().getName()).isEqualTo("Електроніка");
    }

    @Test
    void findById_requestedLocaleMissing_fallsBackToConfiguredDefaultLocale() {
        // TaxonProperties.defaultLocale() defaults to "en" when not overridden.
        Long id = createTaxonWithTranslations(translation("en", "Electronics"));

        Optional<TaxonDto> result = taxonPort.findById(id, Locale.forLanguageTag("uk"));

        assertThat(result).isPresent();
        assertThat(result.get().getName()).isEqualTo("Electronics");
    }

    @Test
    void findById_requestedAndDefaultLocaleMissing_fallsBackToFirstAvailableTranslation() {
        Long id = createTaxonWithTranslations(translation("fr", "Électronique"));

        Optional<TaxonDto> result = taxonPort.findById(id, Locale.forLanguageTag("uk"));

        assertThat(result).isPresent();
        assertThat(result.get().getName()).isEqualTo("Électronique");
    }

    @Test
    void findById_noTranslationsAtAll_returnsBlankNameNotError() {
        Long id = createTaxonWithTranslations();

        Optional<TaxonDto> result = taxonPort.findById(id, Locale.forLanguageTag("uk"));

        assertThat(result).isPresent();
        assertThat(result.get().getName()).isEmpty();
    }

    /** Verifies a region-qualified request (uk-UA) matches the exact-language translation on tier 1, not the default-locale tier. */
    @Test
    void findById_regionQualifiedRequestedLocale_stillMatchesExactLanguageOnTier1() {
        Long id = createTaxonWithTranslations(
                translation("en", "Electronics"),
                translation("uk", "Електроніка"));

        Optional<TaxonDto> result = taxonPort.findById(id, Locale.forLanguageTag("uk-UA"));

        assertThat(result).isPresent();
        assertThat(result.get().getName()).isEqualTo("Електроніка");
    }

    @Test
    void findByIds_resolvesTranslationsForMultipleTaxonsInOneCall() {
        Long electronics = createTaxonWithTranslations(
                translation("en", "Electronics"),
                translation("uk", "Електроніка"));
        Long vehicles = createTaxonWithTranslations(
                translation("en", "Vehicles"),
                translation("uk", "Транспорт"));

        Map<Long, TaxonDto> result = taxonPort.findByIds(Set.of(electronics, vehicles), Locale.ENGLISH);

        assertThat(result).hasSize(2);
        assertThat(result.get(electronics).getName()).isEqualTo("Electronics");
        assertThat(result.get(vehicles).getName()).isEqualTo("Vehicles");
    }
}
