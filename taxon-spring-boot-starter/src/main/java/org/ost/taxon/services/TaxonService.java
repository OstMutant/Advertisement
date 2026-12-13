package org.ost.taxon.services;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.ost.platform.audit.spi.AuditPort;
import org.ost.platform.core.ComponentFactory;
import org.ost.platform.taxon.dto.TaxonSnapshotDto;
import org.ost.platform.taxon.model.TaxonDeletedException;
import org.ost.platform.taxon.model.TaxonNotDeletedException;
import org.ost.platform.taxon.dto.TaxonFilterDto;
import org.ost.platform.taxon.model.TaxonType;
import org.ost.taxon.config.TaxonProperties;
import org.ost.taxon.entities.Taxon;
import org.ost.taxon.entities.TaxonTranslation;
import org.ost.taxon.repository.TaxonRepository;
import org.ost.taxon.repository.TaxonTranslationRepository;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.Set;

/** Catalog-side operations: a taxon's own lifecycle (create/update/soft-delete/restore) and translations, with no awareness of what's assigned to it; captures an audit snapshot via {@link AuditPort} on every write when an actor id is known. */
@Slf4j
@Service
@RequiredArgsConstructor
public class TaxonService {

    private final TaxonRepository            taxonRepository;
    private final TaxonTranslationRepository translationRepository;
    private final TaxonProperties            properties;
    private final ComponentFactory<AuditPort> auditPortFactory;

    // ── Lifecycle & translations ─────────────────────────────────────────────

    @Transactional
    public Taxon create(@NonNull TaxonType type, String code,
                        @NonNull Map<Locale, TaxonTranslationData> translations,
                        Long actorId) {
        log.info("Taxon create: type={}, code={}", type, code);
        validateTranslations(translations);
        Taxon taxon = taxonRepository.save(Taxon.builder()
                .type(type)
                .code(code)
                .createdBy(actorId)
                .updatedBy(actorId)
                .build());
        translationRepository.saveAll(taxon.getId(), toEntities(taxon.getId(), translations));
        TaxonSnapshotDto snapshot = buildSnapshotFromData(translations);
        if (actorId != null) {
            auditPortFactory.ifAvailable(p -> p.captureCreation(taxon.getId(), snapshot, actorId));
        }
        return taxon;
    }

    @Transactional
    public Taxon update(@NonNull Long id, @NonNull Map<Locale, TaxonTranslationData> translations,
                        Long actorId, Long version) {
        log.info("Taxon update: id={}", id);
        validateTranslations(translations);
        Taxon existing = taxonRepository.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Taxon not found: " + id));
        if (existing.getDeletedAt() != null) {
            throw new TaxonDeletedException("Taxon " + id + " is deleted");
        }
        Taxon updated = Taxon.builder()
                .id(existing.getId())
                .type(existing.getType())
                .code(existing.getCode())
                .createdAt(existing.getCreatedAt())
                .createdBy(existing.getCreatedBy())
                .updatedBy(actorId)
                .version(version)
                .build();
        // Must return save()'s own result, not the pre-save "updated" object -- only save()'s return carries the auditing-refreshed updatedAt/version.
        Taxon saved = taxonRepository.save(updated);
        translationRepository.saveAll(id, toEntities(id, translations));
        TaxonSnapshotDto afterSnapshot = buildSnapshotFromData(translations);
        if (actorId != null) {
            auditPortFactory.ifAvailable(p -> p.captureUpdate(id, afterSnapshot, actorId));
        }
        return saved;
    }

    @Transactional
    public void softDelete(@NonNull Long id, Long actorId, Long version) {
        log.info("Taxon delete: id={}", id);
        List<TaxonTranslation> translations = translationRepository.findAllByTaxonId(id);
        TaxonSnapshotDto snapshot = buildSnapshotFromTranslations(translations);
        taxonRepository.softDelete(id, actorId, version);
        if (actorId != null) {
            auditPortFactory.ifAvailable(p -> p.captureDeletion(id, snapshot, actorId));
        }
    }

    @Transactional
    public void restore(@NonNull Long id, Long actorId) {
        log.info("Taxon restore: id={}", id);
        taxonRepository.findByIds(Set.of(id)).stream().findFirst()
                .orElseThrow(() -> new NoSuchElementException("Taxon " + id + " not found"));
        if (taxonRepository.restore(id) == 0) {
            throw new TaxonNotDeletedException("Taxon " + id + " is not deleted");
        }
        if (actorId != null) {
            List<TaxonTranslation> translations = translationRepository.findAllByTaxonId(id);
            TaxonSnapshotDto snapshot = buildSnapshotFromTranslations(translations);
            auditPortFactory.ifAvailable(p -> p.captureRestore(id, snapshot, actorId));
        }
    }

    // ── Query ────────────────────────────────────────────────────────────────

    public List<Taxon> listByType(@NonNull TaxonType type, @NonNull TaxonFilterDto filter, @NonNull Pageable pageable,
                                  @NonNull Locale locale, @NonNull Locale fallbackLocale) {
        return taxonRepository.findAllByType(type, filter, pageable, locale, fallbackLocale);
    }

    public long countByType(@NonNull TaxonType type, @NonNull TaxonFilterDto filter) {
        return taxonRepository.countByType(type, filter);
    }

    public Optional<Taxon> findById(@NonNull Long id) {
        return taxonRepository.findById(id);
    }

    public List<Taxon> findByIds(@NonNull Set<Long> ids) {
        return taxonRepository.findByIds(ids);
    }

    public List<TaxonTranslation> getTranslations(@NonNull Long taxonId) {
        return translationRepository.findAllByTaxonId(taxonId);
    }

    public List<TaxonTranslation> getTranslationsForMany(@NonNull List<Long> taxonIds) {
        return translationRepository.findAllByTaxonIds(taxonIds);
    }

    public Set<Long> findExistingIds(@NonNull Set<Long> ids) {
        return taxonRepository.findExistingIds(ids);
    }

    // ── Helpers ──────────────────────────────────────────────────────────────

    private void validateTranslations(@NonNull Map<Locale, TaxonTranslationData> translations) {
        for (Locale locale : properties.supportedLocales()) {
            TaxonTranslationData data = translations.get(locale);
            if (data == null || data.name().isBlank() || data.description().isBlank()) {
                throw new IllegalArgumentException(
                        "Translation for locale '%s' is missing or incomplete".formatted(locale));
            }
        }
    }

    private List<TaxonTranslation> toEntities(Long taxonId, Map<Locale, TaxonTranslationData> translations) {
        return translations.entrySet().stream()
                .map(e -> TaxonTranslation.builder()
                        .taxonId(taxonId)
                        .locale(e.getKey().toLanguageTag())
                        .name(e.getValue().name())
                        .description(e.getValue().description())
                        .build())
                .toList();
    }

    // hardcoded en/uk, not a supportedLocales() loop -- TaxonSnapshotDto has a fixed 4-field shape
    private TaxonSnapshotDto buildSnapshotFromData(Map<Locale, TaxonTranslationData> translations) {
        TaxonTranslationData en = translations.get(Locale.ENGLISH);
        TaxonTranslationData uk = translations.get(Locale.forLanguageTag("uk"));
        return new TaxonSnapshotDto(
                en != null ? en.name()        : null,
                en != null ? en.description() : null,
                uk != null ? uk.name()        : null,
                uk != null ? uk.description() : null);
    }

    // hardcoded en/uk, not a supportedLocales() loop -- TaxonSnapshotDto has a fixed 4-field shape
    private TaxonSnapshotDto buildSnapshotFromTranslations(List<TaxonTranslation> translations) {
        String nameEn = null;
        String descEn = null;
        String nameUk = null;
        String descUk = null;
        for (TaxonTranslation t : translations) {
            if ("en".equals(t.getLocale()))       { nameEn = t.getName(); descEn = t.getDescription(); }
            else if ("uk".equals(t.getLocale()))  { nameUk = t.getName(); descUk = t.getDescription(); }
        }
        return new TaxonSnapshotDto(nameEn, descEn, nameUk, descUk);
    }
}
