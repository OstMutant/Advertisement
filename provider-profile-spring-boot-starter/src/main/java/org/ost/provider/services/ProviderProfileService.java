package org.ost.provider.services;

import jakarta.validation.Valid;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.ost.platform.core.ComponentFactory;
import org.ost.platform.core.model.CreationChannel;
import org.ost.platform.core.model.EntityType;
import org.ost.platform.core.model.SqlColumn;
import org.ost.platform.core.model.SqlPredicate;
import org.ost.platform.providerprofile.dto.ProviderProfileDto;
import org.ost.platform.providerprofile.dto.ProviderProfileFilterDto;
import org.ost.platform.providerprofile.dto.ProviderProfileSaveDto;
import org.ost.platform.providerprofile.dto.ProviderProfileScope;
import org.ost.platform.providerprofile.model.ProviderKind;
import org.ost.platform.taxon.spi.TaxonPort;
import org.ost.provider.entity.ProviderProfile;
import org.ost.provider.repository.ProviderProfileRepository;
import org.ost.sanitizer.HtmlSanitizer;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Query/filter and CRUD for {@code provider_profile}; resolves category/city filters via TaxonPort and never writes assignments. */
@Slf4j
@Service
@RequiredArgsConstructor
@Validated
public class ProviderProfileService {

    private final ProviderProfileRepository        repository;
    private final ComponentFactory<TaxonPort>      taxonPortFactory;

    // ── Query & filter ───────────────────────────────────────────────────────

    public List<ProviderProfileDto> getFiltered(@Valid @NonNull ProviderProfileFilterDto filter, int page, int size, @NonNull Sort sort, @NonNull ProviderProfileScope scope) {
        return repository.findByFilter(filter, PageRequest.of(page, size, sort), scope, resolveTaxonPredicate(filter).orElse(null));
    }

    public int count(@Valid @NonNull ProviderProfileFilterDto filter, @NonNull ProviderProfileScope scope) {
        return repository.countByFilter(filter, scope, resolveTaxonPredicate(filter).orElse(null)).intValue();
    }

    private Optional<SqlPredicate> resolveTaxonPredicate(ProviderProfileFilterDto filter) {
        if (filter.getCategoryIds() == null && filter.getCityTaxonId() == null) {
            return Optional.empty();
        }
        return taxonPortFactory.get()
                .categoryAndCityPredicate(EntityType.PROVIDER_PROFILE, ProviderProfileRepository.ID, filter.getCategoryIds(), filter.getCityTaxonId());
    }

    // ── CRUD ─────────────────────────────────────────────────────────────────

    @Transactional
    public Long save(@NonNull @Valid ProviderProfileSaveDto dto, @NonNull Long targetUserId, @NonNull Long actingUserId, boolean actingUserIsPrivileged) {
        Optional<ProviderProfile> before = dto.id() == null ? Optional.empty() : repository.findById(dto.id());
        boolean alreadySupport = before.map(p -> p.getKind() == ProviderKind.SUPPORT).orElse(false);
        if (dto.kind() == ProviderKind.SUPPORT && !actingUserIsPrivileged && !alreadySupport) {
            throw new IllegalStateException("Only a privileged actor may set kind=SUPPORT");
        }
        log.info("ProviderProfile save: id={}, targetUserId={}, actingUserId={}, isNew={}", dto.id(), targetUserId, actingUserId, dto.id() == null);
        ProviderProfile entity = buildEntity(dto, targetUserId, before.orElse(null));
        return repository.save(entity).getId();
    }

    public Optional<ProviderProfileDto> findById(@NonNull Long id) {
        return repository.findProviderProfileById(id);
    }

    public Optional<ProviderProfileDto> findByActorId(@NonNull Long actorId) {
        return repository.findByActorId(actorId);
    }

    public Map<Long, ProviderProfileDto> findByIds(@NonNull Set<Long> ids) {
        return repository.findProviderProfilesByIds(ids.toArray(new Long[0])).stream()
                .collect(Collectors.toMap(ProviderProfileDto::getId, Function.identity()));
    }

    public Map<Long, ProviderProfileDto> findByActorIds(@NonNull Set<Long> actorIds) {
        return repository.findProviderProfilesByActorIds(actorIds.toArray(new Long[0])).stream()
                .collect(Collectors.toMap(ProviderProfileDto::getActorId, Function.identity()));
    }

    public Set<Long> findExistingIds(@NonNull Set<Long> ids) {
        return Set.copyOf(repository.findExistingIds(ids.toArray(new Long[0])));
    }

    public Set<Long> findOwnerIds(@NonNull Set<Long> userIds) {
        return repository.findOwnerIds(userIds);
    }

    /** Builds, without running it, the restriction that locks the profile row FOR SHARE until the caller's transaction ends. */
    public SqlPredicate existsPredicate(@NonNull SqlColumn profileId) {
        return repository.existsPredicate(profileId);
    }

    @Transactional
    public void recordCreationChannel(@NonNull Long id, @NonNull CreationChannel channel) {
        repository.updateCreationChannel(id, channel);
    }

    public Optional<CreationChannel> findCreationChannel(@NonNull Long id) {
        return repository.findCreationChannel(id);
    }

    @Transactional
    public void delete(@NonNull Long id, Long version) {
        log.info("ProviderProfile delete: id={}", id);
        repository.delete(id, version);
    }

    private static ProviderProfile buildEntity(@NonNull ProviderProfileSaveDto dto, Long targetUserId, ProviderProfile before) {
        return ProviderProfile.builder()
                .id(dto.id())
                .actorId(before != null ? before.getActorId() : targetUserId)
                .kind(dto.kind())
                .about(HtmlSanitizer.sanitize(dto.about(), ProviderProfileSaveDto.ABOUT_MAX_LENGTH))
                .createdAt(before != null ? before.getCreatedAt() : null)
                .version(dto.version())
                .build();
    }
}
