package org.ost.platform.taxon.spi;

import lombok.NonNull;
import org.ost.platform.core.model.EntityType;
import org.ost.platform.core.model.SqlColumn;
import org.ost.platform.core.model.SqlPredicate;
import org.ost.platform.taxon.dto.TaxonDto;
import org.ost.platform.taxon.dto.TaxonFilterDto;
import org.ost.platform.taxon.dto.TaxonTranslationDto;
import org.ost.platform.taxon.model.TaxonType;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Taxon catalog, assignment and filter-predicate contract; injected via {@code ObjectProvider} and degrades gracefully
 * when the starter is absent.
 */
public interface TaxonPort {

    /** Replaces an entity's taxon assignments in one transaction; an unknown id or one listed under another type throws {@code IllegalArgumentException} and changes nothing, a soft-deleted id is accepted, and a type absent from the map means none. */
    void replaceAssignments(@NonNull EntityType entityType, @NonNull Long entityId,
                            @NonNull Map<TaxonType, Set<Long>> idsByType);

    /** Taxon entries currently assigned to an entity, soft-deleted ones included, localised to the given locale. */
    List<TaxonDto> getForEntity(@NonNull EntityType entityType, @NonNull Long entityId,
                                @NonNull Locale locale);

    /** Batched variant of {@link #getForEntity}: the active assigned entries of many entities in one call. */
    Map<Long, List<TaxonDto>> getForEntities(@NonNull EntityType entityType,
                                             @NonNull Set<Long> entityIds,
                                             @NonNull Locale locale);

    /** All active entries of a given taxon type, localised and ordered by name as the locale reads it (the ICU collation of Ukrainian, the root ICU collation of any other language, the entry id breaking ties). */
    List<TaxonDto> getAllByType(@NonNull TaxonType type, @NonNull Locale locale);

    /** Resolves a specific entry by id, soft-deleted entries included. */
    Optional<TaxonDto> findById(@NonNull Long taxonId, @NonNull Locale locale);

    /**
     * Batched variant of {@link #findById}: resolves many entries by id in one call, soft-deleted ones included;
     * an empty input set gives an empty result.
     */
    Map<Long, TaxonDto> findByIds(@NonNull Set<Long> taxonIds, @NonNull Locale locale);

    /**
     * A predicate restricting a consumer's statement to the entities carrying one of the given categories and the given city,
     * built over the consumer's own key column and appended to its page and count statements; empty when neither filter is
     * requested, and matching nothing for a present but empty {@code categoryIds}.
     */
    Optional<SqlPredicate> categoryAndCityPredicate(@NonNull EntityType entityType, @NonNull SqlColumn entityId,
                                                    Set<Long> categoryIds, Long cityTaxonId);

    // ── Management operations ───────────────────────────────────────────────

    /** One page of the entries of a type matching the filter, localised in {@code locale} and sorted as the page asks; a sort by name orders the names as {@code locale} shows them. */
    List<TaxonDto> getPageByType(@NonNull TaxonType type, @NonNull Locale locale, @NonNull TaxonFilterDto filter,
                                 @NonNull Pageable pageable);

    /** How many entries of a type match the filter. */
    long countByType(@NonNull TaxonType type, @NonNull TaxonFilterDto filter);

    /** All locale translations for a given taxon entry. */
    List<TaxonTranslationDto> getTranslations(@NonNull Long taxonId);

    /** Assignment count per taxon id, for the given ids; an id without assignments is absent. */
    Map<Long, Long> getUsageCounts(@NonNull Set<Long> taxonIds);

    /** Creates a taxon entry with the given translations and returns its id. */
    Long create(@NonNull TaxonType type, @NonNull Map<Locale, TaxonTranslationDto> translations, Long actorId);

    /** Updates all translations of the entry; an incomplete translation throws {@code IllegalArgumentException}, an
     *  unknown id {@code NoSuchElementException}, a soft-deleted entry {@code TaxonDeletedException} and a
     *  {@code version} other than the one last read {@link org.ost.platform.core.StaleWriteException}. */
    void update(@NonNull Long id, @NonNull Map<Locale, TaxonTranslationDto> translations, Long actorId, Long version);

    /** Soft-deletes the entry and, with an actor id and the audit starter present, records it; a stale {@code version},
     *  an unknown id or an already deleted entry throws {@link org.ost.platform.core.StaleWriteException}. */
    void softDelete(@NonNull Long id, Long actorId, Long version);

    /** Restores a soft-deleted taxon entry and, when an actor id is given and the audit starter is present, records the
     *  restore in the audit log; an unknown id throws {@code NoSuchElementException}, an entry that is not deleted
     *  {@code TaxonNotDeletedException}. */
    void restore(@NonNull Long id, Long actorId);

    /** Returns the subset of the given ids that exist in the taxon table. */
    Set<Long> findExistingIds(@NonNull Set<Long> ids);
}
