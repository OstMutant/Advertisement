package org.ost.advertisement.services;

import jakarta.validation.Valid;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.ost.advertisement.entity.Advertisement;
import org.ost.advertisement.repository.AdvertisementRepository;
import org.ost.platform.advertisement.dto.AdvertisementFilterDto;
import org.ost.platform.advertisement.dto.AdvertisementInfoDto;
import org.ost.platform.advertisement.dto.AdvertisementSaveDto;
import org.ost.platform.advertisement.dto.DeletedAdvertisementDto;
import org.ost.platform.core.ComponentFactory;
import org.ost.platform.core.model.CreationChannel;
import org.ost.platform.core.model.EntityType;
import org.ost.platform.core.model.SqlPredicate;
import org.ost.platform.taxon.spi.TaxonPort;
import org.ost.sanitizer.HtmlSanitizer;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/** CRUD + query/filter for {@code advertisement} -- does not write category/city assignments or enrich display fields. */
@Slf4j
@Service
@RequiredArgsConstructor
@Validated
public class AdvertisementService {

    private final AdvertisementRepository          repository;
    private final ComponentFactory<TaxonPort>      taxonPortFactory;

    // ── Query & filter ───────────────────────────────────────────────────────

    public List<AdvertisementInfoDto> getFiltered(@Valid @NonNull AdvertisementFilterDto filter, int page, int size, @NonNull Sort sort) {
        return repository.findByFilter(filter, PageRequest.of(page, size, sort), resolveTaxonPredicate(filter).orElse(null));
    }

    public int count(@Valid @NonNull AdvertisementFilterDto filter) {
        return repository.countByFilter(filter, resolveTaxonPredicate(filter).orElse(null)).intValue();
    }

    private Optional<SqlPredicate> resolveTaxonPredicate(AdvertisementFilterDto filter) {
        if (filter.getCategoryIds() == null && filter.getCityTaxonId() == null) {
            return Optional.empty();
        }
        return taxonPortFactory.get()
                .categoryAndCityPredicate(EntityType.ADVERTISEMENT, AdvertisementRepository.ID, filter.getCategoryIds(), filter.getCityTaxonId());
    }

    // ── CRUD ─────────────────────────────────────────────────────────────────

    @Transactional
    public Long save(@NonNull @Valid AdvertisementSaveDto dto) {
        log.info("Advertisement save: id={}, isNew={}", dto.id(), dto.id() == null);
        Optional<Advertisement> before = dto.id() == null ? Optional.empty() : repository.findById(dto.id());
        Advertisement ad = buildEntity(dto, before.orElse(null));
        return repository.save(ad).getId();
    }

    public Optional<AdvertisementInfoDto> findById(@NonNull Long id) {
        return repository.findAdvertisementById(id);
    }

    public Set<Long> findExistingIds(@NonNull Set<Long> ids) {
        return Set.copyOf(repository.findExistingIds(ids.toArray(new Long[0])));
    }

    public List<AdvertisementInfoDto> findByCreator(@NonNull Long userId) {
        return repository.findByCreator(userId);
    }

    public Set<Long> findOwnerIds(@NonNull Set<Long> userIds) {
        return repository.findOwnerIds(userIds);
    }

    @Transactional
    public void clearActorReferences(@NonNull Set<Long> userIds) {
        repository.clearActorReferences(userIds);
    }

    @Transactional
    public void recordCreationChannel(@NonNull Long id, @NonNull CreationChannel channel) {
        repository.updateCreationChannel(id, channel);
    }

    public Optional<CreationChannel> findCreationChannel(@NonNull Long id) {
        return repository.findCreationChannel(id);
    }

    public void delete(@NonNull Long id, @NonNull Long actingUserId, Long version) {
        log.info("Advertisement delete: id={}", id);
        repository.softDelete(id, actingUserId, version);
    }

    @Transactional
    public Optional<DeletedAdvertisementDto> restore(@NonNull Long id) {
        log.info("Advertisement restore: id={}", id);
        return repository.restore(id);
    }

    @Transactional
    public void cleanup(int retentionDays) {
        log.info("Advertisement cleanup started: retentionDays={}", retentionDays);
        int deleted = repository.deleteOlderThan(retentionDays);
        log.info("Advertisement cleanup finished: deletedRows={}", deleted);
    }

    private static Advertisement buildEntity(@NonNull AdvertisementSaveDto dto, Advertisement before) {
        return Advertisement.builder()
                .id(dto.id())
                .title(dto.title())
                .description(HtmlSanitizer.sanitizeRequired(dto.description(), AdvertisementSaveDto.DESCRIPTION_MAX_LENGTH))
                .adKind(dto.adKind())
                .createdAt(before != null ? before.getCreatedAt() : null)
                .createdBy(before != null ? before.getCreatedBy() : null)
                .version(dto.version())
                .build();
    }
}
