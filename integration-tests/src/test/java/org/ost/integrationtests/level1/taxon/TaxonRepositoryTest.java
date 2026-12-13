package org.ost.integrationtests.level1.taxon;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.ost.integrationtests.AbstractPostgresIntegrationTest;
import org.ost.integrationtests.support.RepositoryTestSupport;
import org.ost.integrationtests.support.TestDataCleaner;
import org.ost.platform.core.StaleWriteException;
import org.ost.platform.taxon.dto.TaxonDto;
import org.ost.platform.taxon.dto.TaxonFilterDto;
import org.ost.platform.taxon.model.TaxonStateFilter;
import org.ost.platform.taxon.model.TaxonType;
import org.ost.taxon.config.TaxonAutoConfiguration;
import org.ost.taxon.entities.Taxon;
import org.ost.taxon.repository.TaxonRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Verifies {@code TaxonRepository} against real PostgreSQL: bulk lookups that include soft-deleted rows, the stale-version save, soft delete and restore, and the page and count of {@code findAllByType} with its sort and its name, state and period filters. */
@SpringBootTest(classes = {
        TaxonAutoConfiguration.class,
        RepositoryTestSupport.class
})
class TaxonRepositoryTest extends AbstractPostgresIntegrationTest {

    @Autowired
    private TaxonRepository taxonRepository;

    @Autowired
    private JdbcClient jdbcClient;

    @BeforeEach
    void cleanDatabase() {
        TestDataCleaner.cleanAll(jdbcClient);
    }

    private Taxon save(String code) {
        return taxonRepository.save(Taxon.builder().type(TaxonType.CATEGORY).code(code).build());
    }

    @Test
    void save_staleVersion_throwsStaleWriteException() {
        Taxon saved = save("original-code");
        taxonRepository.save(Taxon.builder()
                .id(saved.getId())
                .type(saved.getType())
                .code("first-update")
                .createdAt(saved.getCreatedAt())
                .createdBy(saved.getCreatedBy())
                .version(saved.getVersion())
                .build());

        Taxon staleUpdate = Taxon.builder()
                .id(saved.getId())
                .type(saved.getType())
                .code("stale-update")
                .createdAt(saved.getCreatedAt())
                .createdBy(saved.getCreatedBy())
                .version(saved.getVersion())
                .build();

        assertThatThrownBy(() -> taxonRepository.save(staleUpdate))
                .isInstanceOf(StaleWriteException.class);
    }

    @Test
    void findByIds_includesSoftDeletedRows() {
        Taxon active = save("active-category");
        Taxon deleted = save("deleted-category");
        taxonRepository.softDelete(deleted.getId(), null, deleted.getVersion());

        var result = taxonRepository.findByIds(Set.of(active.getId(), deleted.getId()));

        assertThat(result).extracting(Taxon::getId).containsExactlyInAnyOrder(active.getId(), deleted.getId());
    }

    @Test
    void restore_deletedTaxon_changesOneRowAndAnImmediateSecondRestoreChangesNone() {
        Taxon deleted = save("restore-once");
        taxonRepository.softDelete(deleted.getId(), null, deleted.getVersion());
        long versionAfterDelete = taxonRepository.findById(deleted.getId()).orElseThrow().getVersion();

        assertThat(taxonRepository.restore(deleted.getId())).isEqualTo(1);
        assertThat(taxonRepository.findById(deleted.getId()).orElseThrow().getVersion()).isEqualTo(versionAfterDelete + 1);
        assertThat(taxonRepository.restore(deleted.getId())).isZero();
        assertThat(taxonRepository.findById(deleted.getId()).orElseThrow().getVersion()).isEqualTo(versionAfterDelete + 1);
    }

    @Test
    void softDelete_alreadyDeletedTaxon_withItsCurrentVersion_isRefusedAndKeepsTheFirstDeleter() {
        Taxon taxon = save("deleted-twice");
        taxonRepository.softDelete(taxon.getId(), 11L, taxon.getVersion());
        long versionAfterDelete = taxonRepository.findById(taxon.getId()).orElseThrow().getVersion();

        assertThatThrownBy(() -> taxonRepository.softDelete(taxon.getId(), 22L, versionAfterDelete))
                .isInstanceOf(StaleWriteException.class);

        assertThat(taxonRepository.findById(taxon.getId()).orElseThrow().getDeletedBy()).isEqualTo(11L);
    }

    @Test
    void restore_activeTaxon_changesNoRow() {
        Taxon active = save("restore-active");

        assertThat(taxonRepository.restore(active.getId())).isZero();
    }

    @Test
    void findTypesByIds_returnsEachTypeIncludingSoftDeletedAndLeavesOutUnknownIds() {
        Taxon category = save("type-category");
        Taxon city = taxonRepository.save(Taxon.builder().type(TaxonType.CITY).code("type-city").build());
        Taxon deleted = save("type-deleted");
        taxonRepository.softDelete(deleted.getId(), null, deleted.getVersion());

        Map<Long, TaxonType> types = taxonRepository.findTypesByIds(Set.of(category.getId(), city.getId(), deleted.getId(), deleted.getId() + 1000));

        assertThat(types).containsExactlyInAnyOrderEntriesOf(Map.of(
                category.getId(), TaxonType.CATEGORY, city.getId(), TaxonType.CITY, deleted.getId(), TaxonType.CATEGORY));
    }

    @Test
    void findExistingIds_includesSoftDeletedTaxaAndLeavesOutUnknownIds() {
        Taxon active = save("exists-active");
        Taxon deleted = save("exists-deleted");
        taxonRepository.softDelete(deleted.getId(), null, deleted.getVersion());

        Set<Long> existing = taxonRepository.findExistingIds(Set.of(active.getId(), deleted.getId(), deleted.getId() + 1000));

        assertThat(existing).containsExactlyInAnyOrder(active.getId(), deleted.getId());
    }

    @Test
    void findByIds_returnsActiveRows() {
        Taxon a = save("category-a");
        Taxon b = save("category-b");

        var result = taxonRepository.findByIds(Set.of(a.getId(), b.getId()));

        assertThat(result).extracting(Taxon::getId).containsExactlyInAnyOrder(a.getId(), b.getId());
    }

    @Test
    void findAllByType_appliesPageSizeAndSort() {
        List<Long> ids = List.of(save("a").getId(), save("b").getId(), save("c").getId(), save("d").getId(), save("e").getId());

        var firstPage = taxonRepository.findAllByType(TaxonType.CATEGORY, TaxonFilterDto.empty(),
                PageRequest.of(0, 2, Sort.by(Sort.Direction.ASC, "id")), Locale.ENGLISH, Locale.ENGLISH);
        var secondPage = taxonRepository.findAllByType(TaxonType.CATEGORY, TaxonFilterDto.empty(),
                PageRequest.of(1, 2, Sort.by(Sort.Direction.ASC, "id")), Locale.ENGLISH, Locale.ENGLISH);

        assertThat(firstPage).extracting(Taxon::getId).containsExactly(ids.get(0), ids.get(1));
        assertThat(secondPage).extracting(Taxon::getId).containsExactly(ids.get(2), ids.get(3));
    }

    @Test
    void findAllByType_unpaged_returnsEveryRow() {
        List<Long> ids = List.of(save("x").getId(), save("y").getId(), save("z").getId());

        var result = taxonRepository.findAllByType(TaxonType.CATEGORY, TaxonFilterDto.empty(), org.springframework.data.domain.Pageable.unpaged(), Locale.ENGLISH, Locale.ENGLISH);

        assertThat(result).extracting(Taxon::getId).containsExactlyInAnyOrderElementsOf(ids);
    }

    @Test
    void findAllByType_sortByCreatedAt_tiedRows_usesIdAsStableTiebreaker() {
        Taxon first = save("tied-created-a");
        Taxon second = save("tied-created-b");
        jdbcClient.sql("UPDATE taxon SET created_at = :ts WHERE id = ANY(:ids)")
                .paramSource(new MapSqlParameterSource()
                        .addValue("ts", OffsetDateTime.now(ZoneOffset.UTC))
                        .addValue("ids", new Long[]{first.getId(), second.getId()}))
                .update();

        var result = taxonRepository.findAllByType(TaxonType.CATEGORY, TaxonFilterDto.empty(),
                PageRequest.of(0, 10, Sort.by(Sort.Order.asc(Taxon.Fields.createdAt))), Locale.ENGLISH, Locale.ENGLISH);

        assertThat(result).extracting(Taxon::getId).containsExactly(second.getId(), first.getId());
    }

    @Test
    void findAllByType_sortByUpdatedAt_tiedRows_usesIdAsStableTiebreaker() {
        Taxon first = save("tied-updated-a");
        Taxon second = save("tied-updated-b");
        jdbcClient.sql("UPDATE taxon SET updated_at = :ts WHERE id = ANY(:ids)")
                .paramSource(new MapSqlParameterSource()
                        .addValue("ts", OffsetDateTime.now(ZoneOffset.UTC))
                        .addValue("ids", new Long[]{first.getId(), second.getId()}))
                .update();

        var result = taxonRepository.findAllByType(TaxonType.CATEGORY, TaxonFilterDto.empty(),
                PageRequest.of(0, 10, Sort.by(Sort.Order.asc(Taxon.Fields.updatedAt))), Locale.ENGLISH, Locale.ENGLISH);

        assertThat(result).extracting(Taxon::getId).containsExactly(second.getId(), first.getId());
    }

    private Taxon named(String code, String english, String ukrainian) {
        Taxon taxon = save(code);
        insertTranslation(taxon.getId(), "en", english);
        insertTranslation(taxon.getId(), "uk", ukrainian);
        return taxon;
    }

    private void insertTranslation(Long taxonId, String locale, String name) {
        jdbcClient.sql("INSERT INTO taxon_translation (taxon_id, locale, name, description) VALUES (:id, :locale, :name, '')")
                .paramSource(new MapSqlParameterSource()
                        .addValue("id", taxonId)
                        .addValue("locale", locale)
                        .addValue("name", name))
                .update();
    }

    private List<Long> idsMatching(TaxonFilterDto filter) {
        return taxonRepository.findAllByType(TaxonType.CATEGORY, filter, PageRequest.of(0, 10, Sort.by("id")), Locale.ENGLISH, Locale.ENGLISH)
                .stream().map(Taxon::getId).toList();
    }

    @Test
    void findAllByType_andCount_filterBySoftDeleteState() {
        Taxon active = named("state-active", "Active", "Активна");
        Taxon deleted = named("state-deleted", "Deleted", "Видалена");
        taxonRepository.softDelete(deleted.getId(), 1L, deleted.getVersion());

        assertThat(idsMatching(TaxonFilterDto.empty())).containsExactly(active.getId());
        assertThat(idsMatching(TaxonFilterDto.of(TaxonStateFilter.DELETED))).containsExactly(deleted.getId());
        assertThat(idsMatching(TaxonFilterDto.of(TaxonStateFilter.ALL))).containsExactly(active.getId(), deleted.getId());
        assertThat(taxonRepository.countByType(TaxonType.CATEGORY, TaxonFilterDto.of(TaxonStateFilter.ALL))).isEqualTo(2);
        assertThat(taxonRepository.countByType(TaxonType.CITY, TaxonFilterDto.of(TaxonStateFilter.ALL))).isZero();
    }

    @Test
    void findAllByType_nameFilter_matchesAPartOfTheNameInAnyLanguage_ignoringCase() {
        Taxon vehicles = named("name-vehicles", "Vehicles", "Транспорт");
        named("name-tools", "Tools", "Інструменти");

        assertThat(idsMatching(TaxonFilterDto.builder().name("EHIC").build())).containsExactly(vehicles.getId());
        assertThat(idsMatching(TaxonFilterDto.builder().name("трансп").build())).containsExactly(vehicles.getId());
        assertThat(taxonRepository.countByType(TaxonType.CATEGORY, TaxonFilterDto.builder().name("o").build())).isEqualTo(1);
    }

    @Test
    void findAllByType_nameFilter_treatsLikeCharactersAsText() {
        Taxon percent = named("like-percent", "100% cotton", "бавовна");
        named("like-other", "1000 cotton", "інша");

        assertThat(idsMatching(TaxonFilterDto.builder().name("0%").build())).containsExactly(percent.getId());
        assertThat(idsMatching(TaxonFilterDto.builder().name("_").build())).isEmpty();
    }

    @Test
    void findAllByType_sortByName_ordersByTheEnglishName_ignoringCase() {
        Taxon beta = named("sort-beta", "beta", "а");
        Taxon alpha = named("sort-alpha", "Alpha", "я");
        Taxon gamma = named("sort-gamma", "Gamma", "б");

        var result = taxonRepository.findAllByType(TaxonType.CATEGORY, TaxonFilterDto.empty(),
                PageRequest.of(0, 10, Sort.by(Sort.Order.asc(TaxonDto.Fields.name))), Locale.ENGLISH, Locale.ENGLISH);

        assertThat(result).extracting(Taxon::getId).containsExactly(alpha.getId(), beta.getId(), gamma.getId());
    }

    private static final Locale UKRAINIAN = Locale.forLanguageTag("uk");

    private List<Long> idsByName(Locale locale, Sort.Order order) {
        return taxonRepository.findAllByType(TaxonType.CATEGORY, TaxonFilterDto.empty(),
                        PageRequest.of(0, 20, Sort.by(order)), locale, Locale.ENGLISH)
                .stream().map(Taxon::getId).toList();
    }

    private static List<Long> ids(Taxon... taxa) {
        return Arrays.stream(taxa).map(Taxon::getId).toList();
    }

    private Taxon onlyIn(String code, String locale, String name) {
        Taxon taxon = save(code);
        insertTranslation(taxon.getId(), locale, name);
        return taxon;
    }

    /** Seven entries created in a shuffled order and returned in the order of the Ukrainian alphabet. */
    private List<Taxon> ukrainianAlphabet() {
        Taxon apple = named("abc-apple", "Apple", "Яблуко");
        Taxon food = named("abc-food", "Food", "Їжа");
        Taxon garden = named("abc-garden", "Garden", "Ґанок");
        Taxon auto = named("abc-auto", "Auto", "Авто");
        Taxon tools = named("abc-tools", "Tools", "Інструменти");
        Taxon unicorn = named("abc-unicorn", "Unicorn", "Єдиноріг");
        Taxon garage = named("abc-garage", "Garage", "Гараж");
        return List.of(auto, garage, garden, unicorn, tools, food, apple);
    }

    /** The English alphabet order of {@link #ukrainianAlphabet()} by index: Apple, Auto, Food, Garage, Garden, Tools, Unicorn. */
    private static List<Long> inEnglishOrder(List<Taxon> ukrainianOrder) {
        return ids(ukrainianOrder.get(6), ukrainianOrder.get(0), ukrainianOrder.get(5), ukrainianOrder.get(1),
                ukrainianOrder.get(2), ukrainianOrder.get(4), ukrainianOrder.get(3));
    }

    @Test
    void findAllByType_sortByName_followsTheAlphabetOfTheRequestedLocale() {
        List<Taxon> ukrainianOrder = ukrainianAlphabet();

        assertThat(idsByName(UKRAINIAN, Sort.Order.asc(TaxonDto.Fields.name))).containsExactlyElementsOf(ukrainianOrder.stream().map(Taxon::getId).toList());
        assertThat(idsByName(Locale.ENGLISH, Sort.Order.asc(TaxonDto.Fields.name))).containsExactlyElementsOf(inEnglishOrder(ukrainianOrder));
    }

    @Test
    void findAllByType_sortByName_descending_reversesTheOrder() {
        List<Taxon> ukrainianOrder = ukrainianAlphabet();

        assertThat(idsByName(UKRAINIAN, Sort.Order.desc(TaxonDto.Fields.name)))
                .containsExactlyElementsOf(ukrainianOrder.reversed().stream().map(Taxon::getId).toList());
    }

    @Test
    void findAllByType_sortByName_regionLocale_isTheSameAsItsLanguage() {
        ukrainianAlphabet();

        assertThat(idsByName(Locale.forLanguageTag("uk-UA"), Sort.Order.asc(TaxonDto.Fields.name)))
                .containsExactlyElementsOf(idsByName(UKRAINIAN, Sort.Order.asc(TaxonDto.Fields.name)));
    }

    @Test
    void findAllByType_sortByName_languageWithoutOwnCollation_usesTheFallbackNamesInTheRootOrder() {
        List<Taxon> ukrainianOrder = ukrainianAlphabet();

        assertThat(idsByName(Locale.GERMAN, Sort.Order.asc(TaxonDto.Fields.name))).containsExactlyElementsOf(inEnglishOrder(ukrainianOrder));
        assertThat(idsByName(Locale.ROOT, Sort.Order.asc(TaxonDto.Fields.name))).containsExactlyElementsOf(inEnglishOrder(ukrainianOrder));
    }

    @Test
    void findAllByType_sortByName_withoutTheRequestedTranslation_usesTheFallbackNameThenAnyName() {
        Taxon onlyEnglish = onlyIn("fb-zebra", "en", "Zebra");
        Taxon both = named("fb-both", "Alpha", "Бета");
        Taxon onlyUkrainian = onlyIn("fb-wolf", "uk", "Вовк");

        assertThat(idsByName(UKRAINIAN, Sort.Order.asc(TaxonDto.Fields.name))).containsExactlyElementsOf(ids(both, onlyUkrainian, onlyEnglish));
        assertThat(idsByName(Locale.ENGLISH, Sort.Order.asc(TaxonDto.Fields.name))).containsExactlyElementsOf(ids(both, onlyEnglish, onlyUkrainian));
    }

    @Test
    void findAllByType_sortByName_withoutAnyTranslation_isLastInBothDirections() {
        Taxon alpha = named("nt-alpha", "Alpha", "Альфа");
        Taxon beta = named("nt-beta", "Beta", "Бета");
        Taxon unnamed = save("nt-none");

        assertThat(idsByName(UKRAINIAN, Sort.Order.asc(TaxonDto.Fields.name))).containsExactlyElementsOf(ids(alpha, beta, unnamed));
        assertThat(idsByName(UKRAINIAN, Sort.Order.desc(TaxonDto.Fields.name))).containsExactlyElementsOf(ids(beta, alpha, unnamed));
    }

    @Test
    void findAllByType_sortByName_inUkrainian_ignoresCase() {
        Taxon garage = named("ci-garage", "Garage", "гараж");
        Taxon auto = named("ci-auto", "Auto", "Авто");
        Taxon garden = named("ci-garden", "Garden", "Ґанок");

        assertThat(idsByName(UKRAINIAN, Sort.Order.asc(TaxonDto.Fields.name))).containsExactlyElementsOf(ids(auto, garage, garden));
    }

    @Test
    void findAllByType_sortByName_equalNames_areOrderedByIdNewestFirst() {
        Taxon first = named("eq-first", "Same", "Однакова");
        Taxon second = named("eq-second", "Same", "Однакова");

        assertThat(idsByName(UKRAINIAN, Sort.Order.asc(TaxonDto.Fields.name))).containsExactlyElementsOf(ids(second, first));
    }

    private Taxon dated(String code, String createdAt, String updatedAt) {
        Taxon taxon = save(code);
        jdbcClient.sql("UPDATE taxon SET created_at = :created, updated_at = :updated WHERE id = :id")
                .paramSource(new MapSqlParameterSource()
                        .addValue("created", OffsetDateTime.parse(createdAt))
                        .addValue("updated", OffsetDateTime.parse(updatedAt))
                        .addValue("id", taxon.getId()))
                .update();
        return taxon;
    }

    @Test
    void findAllByType_andCount_filterByCreatedAndUpdatedPeriods_boundsIncluded() {
        Taxon early = dated("period-early", "2026-01-10T00:00:00Z", "2026-03-10T00:00:00Z");
        Taxon late = dated("period-late", "2026-02-10T00:00:00Z", "2026-04-10T00:00:00Z");
        Instant boundary = Instant.parse("2026-02-10T00:00:00Z");

        assertThat(idsMatching(TaxonFilterDto.builder().createdAtStart(boundary).build())).containsExactly(late.getId());
        assertThat(idsMatching(TaxonFilterDto.builder().createdAtEnd(boundary).build()))
                .containsExactly(early.getId(), late.getId());
        assertThat(idsMatching(TaxonFilterDto.builder().updatedAtEnd(Instant.parse("2026-03-10T00:00:00Z")).build()))
                .containsExactly(early.getId());
        TaxonFilterDto nothing = TaxonFilterDto.builder().updatedAtStart(Instant.parse("2026-05-01T00:00:00Z")).build();
        assertThat(idsMatching(nothing)).isEmpty();
        assertThat(taxonRepository.countByType(TaxonType.CATEGORY, nothing)).isZero();
    }

}
