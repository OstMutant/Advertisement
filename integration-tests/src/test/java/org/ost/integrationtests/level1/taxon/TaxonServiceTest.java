package org.ost.integrationtests.level1.taxon;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.ost.integrationtests.AbstractPostgresIntegrationTest;
import org.ost.integrationtests.support.RepositoryTestSupport;
import org.ost.integrationtests.support.TestDataCleaner;
import org.ost.platform.taxon.model.TaxonNotDeletedException;
import org.ost.platform.taxon.model.TaxonType;
import org.ost.taxon.config.TaxonAutoConfiguration;
import org.ost.taxon.entities.Taxon;
import org.ost.taxon.repository.TaxonRepository;
import org.ost.taxon.services.TaxonService;
import org.ost.taxon.services.TaxonTranslationData;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.NoSuchElementException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/** Verifies {@code TaxonService.update} keeps {@code deleted_by} on an already soft-deleted taxon. */
@SpringBootTest(classes = {
        TaxonAutoConfiguration.class,
        RepositoryTestSupport.class
})
class TaxonServiceTest extends AbstractPostgresIntegrationTest {

    @Autowired
    private TaxonService taxonService;

    @Autowired
    private TaxonRepository taxonRepository;

    @Autowired
    private JdbcClient jdbcClient;

    @BeforeEach
    void cleanDatabase() {
        TestDataCleaner.cleanAll(jdbcClient);
    }

    private static Map<Locale, TaxonTranslationData> validTranslations() {
        return Map.of(
                Locale.forLanguageTag("uk"), new TaxonTranslationData("Назва", "Опис"),
                Locale.ENGLISH, new TaxonTranslationData("Name", "Description"));
    }

    @Test
    void update_onSoftDeletedTaxon_preservesDeletedBy() {
        Taxon taxon = taxonRepository.save(Taxon.builder()
                .type(TaxonType.CATEGORY).code("preserve-deleted-by").build());
        Long deleterId = 42L;
        taxonRepository.softDelete(taxon.getId(), deleterId, taxon.getVersion());
        Taxon deleted = taxonRepository.findById(taxon.getId()).orElseThrow();
        assertThat(deleted.getDeletedBy()).isEqualTo(deleterId);

        Taxon updated = taxonService.update(taxon.getId(), validTranslations(), 99L, deleted.getVersion());

        assertThat(updated.getDeletedBy()).isEqualTo(deleterId);
        Taxon afterUpdate = taxonRepository.findById(taxon.getId()).orElseThrow();
        assertThat(afterUpdate.getDeletedBy()).isEqualTo(deleterId);
        assertThat(afterUpdate.getDeletedAt()).isEqualTo(deleted.getDeletedAt());
    }

    @Test
    void update_onActiveTaxon_deletedByStaysNull() {
        Taxon taxon = taxonRepository.save(Taxon.builder()
                .type(TaxonType.CATEGORY).code("active-taxon").build());

        Taxon updated = taxonService.update(taxon.getId(), validTranslations(), 99L, taxon.getVersion());

        assertThat(updated.getDeletedBy()).isNull();
        assertThat(updated.getDeletedAt()).isNull();
    }

    // update() must return save()'s auditing-refreshed updatedAt, not the stale pre-save object.
    @Test
    void update_returnsAuditingRefreshedUpdatedAt_notTheStalePreSaveValue() {
        Taxon taxon = taxonRepository.save(Taxon.builder()
                .type(TaxonType.CATEGORY).code("auditing-refreshed-updated-at").build());
        Instant insertedAt = taxon.getUpdatedAt();
        assertThat(insertedAt).isNotNull();

        Taxon updated = taxonService.update(taxon.getId(), validTranslations(), 99L, taxon.getVersion());

        assertThat(updated.getUpdatedAt()).isNotNull().isNotEqualTo(insertedAt);
        Taxon afterUpdate = taxonRepository.findById(taxon.getId()).orElseThrow();
        // Timestamps round-trip through the driver with sub-microsecond jitter, so compare within a tolerance.
        assertThat(afterUpdate.getUpdatedAt())
                .isCloseTo(updated.getUpdatedAt(), within(1, java.time.temporal.ChronoUnit.MILLIS));
    }

    // ── restore ──────────────────────────────────────────────────────────────────

    @Test
    void restore_unknownTaxon_throwsNotFound() {
        assertThatThrownBy(() -> taxonService.restore(999_999L, 99L))
                .isInstanceOf(NoSuchElementException.class);
    }

    @Test
    void restore_taxonNotDeleted_throwsConflictType() {
        Taxon taxon = taxonRepository.save(Taxon.builder()
                .type(TaxonType.CATEGORY).code("restore-not-deleted").build());

        assertThatThrownBy(() -> taxonService.restore(taxon.getId(), 99L))
                .isInstanceOf(TaxonNotDeletedException.class);
    }

    @Test
    void restore_deletedTaxon_clearsDeletedAt() {
        Taxon taxon = taxonRepository.save(Taxon.builder()
                .type(TaxonType.CATEGORY).code("restore-clears-deleted-at").build());
        taxonRepository.softDelete(taxon.getId(), 42L, taxon.getVersion());
        assertThat(taxonRepository.findById(taxon.getId()).orElseThrow().getDeletedAt()).isNotNull();

        // restore clears only deleted_at, so deleted_by keeps who soft-deleted the taxon
        taxonService.restore(taxon.getId(), 99L);

        assertThat(taxonRepository.findById(taxon.getId()).orElseThrow().getDeletedAt()).isNull();
    }

    // ── validateTranslations (via create) ──────────────────────────────────────────

    @Test
    void create_missingSupportedLocale_throws() {
        Map<Locale, TaxonTranslationData> onlyEnglish = Map.of(Locale.ENGLISH, new TaxonTranslationData("Name", "Description"));

        assertThatThrownBy(() -> taxonService.create(TaxonType.CATEGORY, "missing-locale", onlyEnglish, 99L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("uk");
    }

    @Test
    void create_blankName_throws() {
        Map<Locale, TaxonTranslationData> blankName = Map.of(
                Locale.forLanguageTag("uk"), new TaxonTranslationData("", "Опис"),
                Locale.ENGLISH, new TaxonTranslationData("Name", "Description"));

        assertThatThrownBy(() -> taxonService.create(TaxonType.CATEGORY, "blank-name", blankName, 99L))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void create_blankDescription_throws() {
        Map<Locale, TaxonTranslationData> blankDescription = Map.of(
                Locale.forLanguageTag("uk"), new TaxonTranslationData("Назва", ""),
                Locale.ENGLISH, new TaxonTranslationData("Name", "Description"));

        assertThatThrownBy(() -> taxonService.create(TaxonType.CATEGORY, "blank-description", blankDescription, 99L))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void create_allSupportedLocalesPresent_succeeds() {
        Taxon created = taxonService.create(TaxonType.CATEGORY, "all-locales-present", validTranslations(), 99L);

        assertThat(created.getId()).isNotNull();
    }
}
