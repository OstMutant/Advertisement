package org.ost.orchestrator.services;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.ost.orchestrator.util.TextNormalizationUtil;
import org.ost.platform.core.ComponentFactory;
import org.ost.platform.taxon.dto.TaxonDto;
import org.ost.platform.taxon.dto.TaxonFilterDto;
import org.ost.platform.taxon.dto.TaxonTranslationDto;
import org.ost.platform.taxon.model.TaxonType;
import org.ost.platform.taxon.spi.TaxonPort;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Catalog-management lookups and privileged-only category/city writes over {@link TaxonPort}; distinct from {@link TaxonLookupService}. */
@Service
@RequiredArgsConstructor
public class TaxonCatalogService {

    private final ComponentFactory<TaxonPort> taxonPortFactory;
    private final AuthorizationService        authorizationService;

    public List<TaxonDto> getAllByType(@NonNull TaxonType type, @NonNull Locale locale) {
        return taxonPortFactory.findIfAvailable()
                .map(p -> p.getAllByType(type, locale))
                .orElse(List.of());
    }

    public List<TaxonDto> getPageByType(@NonNull TaxonType type, @NonNull Locale locale, @NonNull TaxonFilterDto filter,
                                        @NonNull Pageable pageable) {
        return taxonPortFactory.findIfAvailable()
                .map(p -> p.getPageByType(type, locale, filter, pageable))
                .orElse(List.of());
    }

    public long countByType(@NonNull TaxonType type, @NonNull TaxonFilterDto filter) {
        return taxonPortFactory.findIfAvailable()
                .map(p -> p.countByType(type, filter))
                .orElse(0L);
    }

    public Map<Long, Long> getUsageCounts(@NonNull Set<Long> taxonIds) {
        return taxonPortFactory.findIfAvailable()
                .map(p -> p.getUsageCounts(taxonIds))
                .orElse(Map.of());
    }

    public Long create(@NonNull TaxonType type, @NonNull Map<Locale, TaxonTranslationDto> translations, Long actorId) {
        authorizationService.requireIsPrivileged(actorId);
        return taxonPortFactory.get().create(type, withStrippedNames(translations), actorId);
    }

    public void update(@NonNull Long id, @NonNull Map<Locale, TaxonTranslationDto> translations, Long actorId, Long version) {
        authorizationService.requireIsPrivileged(actorId);
        taxonPortFactory.get().update(id, withStrippedNames(translations), actorId, version);
    }

    public void softDelete(@NonNull Long id, Long actorId, Long version) {
        authorizationService.requireIsPrivileged(actorId);
        taxonPortFactory.get().softDelete(id, actorId, version);
    }

    public void restore(@NonNull Long id, Long actorId) {
        authorizationService.requireIsPrivileged(actorId);
        taxonPortFactory.get().restore(id, actorId);
    }

    public Optional<TaxonDto> findById(@NonNull Long taxonId, @NonNull Locale locale) {
        return taxonPortFactory.findIfAvailable().flatMap(p -> p.findById(taxonId, locale));
    }

    public List<TaxonTranslationDto> getTranslations(@NonNull Long taxonId) {
        return taxonPortFactory.findIfAvailable()
                .map(p -> p.getTranslations(taxonId))
                .orElse(List.of());
    }

    public boolean isAvailable() {
        return taxonPortFactory.findIfAvailable().isPresent();
    }

    private static Map<Locale, TaxonTranslationDto> withStrippedNames(Map<Locale, TaxonTranslationDto> translations) {
        Map<Locale, TaxonTranslationDto> result = new HashMap<>();
        translations.forEach((locale, t) -> result.put(locale, TaxonTranslationDto.builder()
                .locale(t.getLocale())
                .name(TextNormalizationUtil.stripEdges(t.getName()))
                .description(t.getDescription())
                .build()));
        return result;
    }
}
