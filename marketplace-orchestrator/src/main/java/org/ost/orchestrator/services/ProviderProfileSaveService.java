package org.ost.orchestrator.services;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.ost.orchestrator.cache.PublicContentCacheInvalidator;
import org.ost.orchestrator.exception.AccessDeniedException;
import org.ost.platform.audit.spi.AuditPort;
import org.ost.platform.contact.dto.ContactInfoDto;
import org.ost.platform.core.ComponentFactory;
import org.ost.platform.core.StaleWriteException;
import org.ost.platform.core.model.EntityRef;
import org.ost.platform.core.model.EntityType;
import org.ost.platform.providerprofile.dto.ProviderProfileDto;
import org.ost.platform.providerprofile.dto.ProviderProfileSaveDto;
import org.ost.platform.providerprofile.dto.ProviderProfileSnapshotDto;
import org.ost.platform.providerprofile.spi.ProviderProfilePort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Saves or deletes a provider profile in one transaction: assignments, contact info, audit capture, owner-or-privileged authorization and the delete cascade. */
@Slf4j
@Service
@RequiredArgsConstructor
public class ProviderProfileSaveService {

    private final TransactionTemplate                    tx;
    private final ComponentFactory<ProviderProfilePort>  providerProfilePortFactory;
    private final ComponentFactory<AuditPort>             auditPortFactory;
    private final TaxonAssignmentWriteService              taxonAssignmentWriteService;
    private final ContactAccessService                     contactAccessService;
    private final FeedbackAccessService                    feedbackAccessService;
    private final ProviderProfileDisplayEnrichmentService  displayEnrichmentService;
    private final CurrentLocaleService                     currentLocaleService;
    private final AuthorizationService                     authorizationService;
    private final PromotionRefreshService                  promotionRefreshService;
    private final CreationChannelService                   creationChannelService;
    private final AssistantWriteLimits                     assistantWriteLimits;
    private final PublicContentCacheInvalidator            publicContentCacheInvalidator;

    /** Creates or updates a profile as {@code actorId}; {@code targetUserId} names the owner of a new one only and differs from the actor when an administrator saves another user's profile. */
    public Long save(@NonNull ProviderProfileSaveDto dto, @NonNull Long targetUserId, @NonNull Long actorId) {
        Long savedId = tx.execute(status -> {
            boolean isNew = dto.id() == null;
            ProviderProfileDto existing = isNew ? null : loadForEdit(dto.id());
            // An edit is authorized against the profile's real owner, never against the owner the caller names.
            authorizationService.requireCanEditAccount(actorId, isNew ? targetUserId : existing.getActorId());

            Long id = saveThroughPort(dto, targetUserId, actorId);
            if (isNew) {
                creationChannelService.recordProviderProfile(id);
                assistantWriteLimits.countProfileCreation(actorId);
            }

            Set<Long> catIds = dto.categoryIds() != null ? dto.categoryIds() : Set.of();
            taxonAssignmentWriteService.replace(EntityType.PROVIDER_PROFILE, id, catIds, dto.cityTaxonId());

            ContactInfoDto contact = saveContact(id, dto);

            captureAudit(isNew, id, snapshotAfterSave(findById(id).orElseThrow(), contact), actorId);
            log.info("ProviderProfile save transaction complete: id={}, isNew={}, categories={}",
                    id, isNew, catIds.size());
            return id;
        });
        publicContentCacheInvalidator.changed(new EntityRef(EntityType.PROVIDER_PROFILE, savedId));
        return savedId;
    }

    private ProviderProfileDto loadForEdit(Long id) {
        ProviderProfileDto existing = fetchEnriched(id);
        if (existing == null) {
            throw new StaleWriteException("Provider profile " + id + " was deleted before this edit could be saved");
        }
        return existing;
    }

    private Long saveThroughPort(ProviderProfileSaveDto dto, Long targetUserId, Long actorId) {
        boolean privileged = authorizationService.isPrivileged(actorId);
        try {
            return providerProfilePortFactory.get().save(dto, targetUserId, actorId, privileged);
        } catch (IllegalStateException ex) {
            // Starter's invariant check reads as authorization to any caller -- translate to 403 here.
            throw new AccessDeniedException(ex.getMessage());
        }
    }

    private static ProviderProfileSnapshotDto snapshotAfterSave(ProviderProfileDto saved, ContactInfoDto contact) {
        return new ProviderProfileSnapshotDto(
                saved.getKind(), saved.getAbout(), sortedList(saved.getCategoryIds()), saved.getCityTaxonId(),
                contact != null ? contact.phone() : null,
                contact != null ? contact.telegram() : null,
                contact != null ? contact.viber() : null);
    }

    private void captureAudit(boolean isNew, Long savedId, ProviderProfileSnapshotDto after, Long actorId) {
        if (isNew) {
            auditPortFactory.ifAvailable(p -> p.captureCreation(savedId, after, actorId));
        } else {
            auditPortFactory.ifAvailable(p -> p.captureUpdate(savedId, after, actorId));
        }
    }

    public boolean isAvailable() {
        return providerProfilePortFactory.findIfAvailable().isPresent();
    }

    /** Returns the profile's current editable state, contact channels included, in its history-snapshot shape; empty when the id is unknown. */
    public Optional<ProviderProfileSnapshotDto> findCurrentSnapshot(@NonNull Long id) {
        return findById(id).map(this::toSnapshot);
    }

    private ProviderProfileDto enrich(ProviderProfileDto p) {
        return displayEnrichmentService.enrichWithCategoryAndCity(p, currentLocaleService.getCurrentLocale());
    }

    public Optional<ProviderProfileDto> findById(@NonNull Long id) {
        return providerProfilePortFactory.get().findById(id).map(this::enrich);
    }

    public Optional<ProviderProfileDto> findByActorId(@NonNull Long actorId) {
        return providerProfilePortFactory.get().findByActorId(actorId).map(this::enrich);
    }

    public void delete(@NonNull Long id, @NonNull Long actorId, Long version) {
        tx.executeWithoutResult(status -> {
            ProviderProfileDto existing = fetchEnriched(id);
            ProviderProfileSnapshotDto snapshot = existing == null ? null : toSnapshot(existing);
            if (snapshot != null) {
                authorizationService.requireCanEditAccount(actorId, existing.getActorId());
                taxonAssignmentWriteService.clear(EntityType.PROVIDER_PROFILE, id);
            }
            providerProfilePortFactory.get().delete(id, version);
            if (snapshot != null) {
                assistantWriteLimits.countProfileDeletion(actorId);
            }
            contactAccessService.delete(EntityType.PROVIDER_PROFILE, id);
            feedbackAccessService.deleteByEntity(EntityType.PROVIDER_PROFILE, id);
            promotionRefreshService.entityRemoved(EntityType.PROVIDER_PROFILE, id);
            if (snapshot != null) {
                auditPortFactory.ifAvailable(p -> p.captureDeletion(id, snapshot, actorId));
            }
        });
        publicContentCacheInvalidator.changed(new EntityRef(EntityType.PROVIDER_PROFILE, id));
    }

    private ProviderProfileDto fetchEnriched(@NonNull Long entityId) {
        return findById(entityId).orElse(null);
    }

    private ProviderProfileSnapshotDto toSnapshot(@NonNull ProviderProfileDto p) {
        Optional<ContactInfoDto> contact = contactAccessService.find(EntityType.PROVIDER_PROFILE, p.getId());
        return new ProviderProfileSnapshotDto(p.getKind(), p.getAbout(), sortedList(p.getCategoryIds()), p.getCityTaxonId(),
                contact.map(ContactInfoDto::phone).orElse(null),
                contact.map(ContactInfoDto::telegram).orElse(null),
                contact.map(ContactInfoDto::viber).orElse(null));
    }

    /** Upserts contact_info as part of the same transaction, reusing the existing row's id and version -- returns null (skips the write) when neither an existing row nor any new field value exists. */
    private ContactInfoDto saveContact(@NonNull Long profileId, @NonNull ProviderProfileSaveDto dto) {
        Optional<ContactInfoDto> existing = contactAccessService.find(EntityType.PROVIDER_PROFILE, profileId);
        boolean anyFieldSet = dto.phone() != null || dto.telegram() != null || dto.viber() != null;
        if (existing.isEmpty() && !anyFieldSet) return null;
        return contactAccessService.save(new ContactInfoDto(
                existing.map(ContactInfoDto::id).orElse(null),
                EntityType.PROVIDER_PROFILE, profileId,
                dto.phone(), dto.telegram(), dto.viber(),
                null, existing.map(ContactInfoDto::version).orElse(null)));
    }

    private static List<Long> sortedList(Set<Long> ids) {
        return ids != null ? ids.stream().sorted().toList() : List.of();
    }
}
