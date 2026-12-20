package org.ost.orchestrator.services;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.ost.orchestrator.util.OgMetadataCache;
import org.ost.orchestrator.util.TextNormalizationUtil;
import org.ost.platform.advertisement.dto.AdvertisementInfoDto;
import org.ost.platform.advertisement.dto.AdvertisementSaveDto;
import org.ost.platform.advertisement.dto.AdvertisementSnapshotDto;
import org.ost.platform.advertisement.spi.AdvertisementPort;
import org.ost.platform.audit.spi.AuditPort;
import org.ost.platform.core.ComponentFactory;
import org.ost.platform.core.StaleWriteException;
import org.ost.platform.core.model.EntityRef;
import org.ost.platform.core.model.EntityType;
import org.ost.platform.taxon.dto.TaxonDto;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.Locale;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

/** Saves or deletes an advertisement in one transaction: assignments, gallery commit, audit capture, owner-or-privileged authorization and the daily limits of a delegated pass. */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdvertisementSaveService {

    private final TransactionTemplate                  tx;
    private final ComponentFactory<AdvertisementPort>  advertisementPortFactory;
    private final ComponentFactory<AuditPort>          auditPortFactory;
    private final TaxonLookupService                    taxonLookupService;
    private final TaxonAssignmentWriteService            taxonAssignmentWriteService;
    private final AttachmentSnapshotReaderService        attachmentSnapshotReaderService;
    private final AttachmentSoftDeleteService            attachmentSoftDeleteService;
    private final SitemapService                        sitemapService;
    private final AuthorizationService                  authorizationService;
    private final ActorLookupService                    actorLookupService;
    private final StorageOrphanWarning                  storageOrphanWarning;
    private final AssistantWriteLimits                  assistantWriteLimits;
    private final CreationChannelService                creationChannelService;
    private final OgMetadataCache<AdvertisementInfoDto> advertisementOgCache;

    @SuppressWarnings("java:S4276")
    public Long save(@NonNull AdvertisementSaveDto dto, @NonNull Long actorId,
                     @NonNull Function<EntityRef, Long> commitGallery) {
        AdvertisementSaveDto clean = new AdvertisementSaveDto(dto.id(), TextNormalizationUtil.stripEdges(dto.title()), dto.description(), dto.adKind(), dto.categoryIds(), dto.cityTaxonId(), dto.version());
        if (dto.id() == null) {
            actorLookupService.requireActive(actorId);
        }
        Long savedId = tx.execute(status -> {
            boolean isNew = dto.id() == null;
            AdvertisementInfoDto existing = isNew ? null : advertisementPortFactory.get().findById(dto.id()).orElse(null);
            if (!isNew && existing == null) {
                throw new StaleWriteException(
                        "Advertisement " + dto.id() + " was deleted before this edit could be saved");
            }
            if (!isNew) {
                authorizationService.requireCanOperate(actorId, existing.getOwnerUserId());
            }
            AdvertisementSnapshotDto before = isNew ? null : buildCurrentSnapshot(existing);

            Long id = advertisementPortFactory.get().save(clean);
            // Before the gallery commit, so a refusal never leaves moved files behind.
            if (isNew) {
                assistantWriteLimits.countCreation(actorId);
                creationChannelService.recordAdvertisement(id);
            }

            Set<Long> catIds = dto.categoryIds() != null ? dto.categoryIds() : Set.of();
            Long cityId = dto.cityTaxonId();
            taxonAssignmentWriteService.replace(EntityType.ADVERTISEMENT, id, catIds, cityId);

            // Commits the gallery after the other advertisement writes, to shrink the window in which a rollback orphans moved files.
            EntityRef entityRef = new EntityRef(EntityType.ADVERTISEMENT, id);
            Long gallerySnapshotId = commitGallery.apply(entityRef);
            Long attachmentSnapshotId = resolveAttachmentSnapshotId(gallerySnapshotId, before);
            if (gallerySnapshotId != null) {
                storageOrphanWarning.registerOnRollback(entityRef);
            }

            AdvertisementInfoDto saved = advertisementPortFactory.get().findById(id).orElseThrow();
            List<Long> sortedCatIds = catIds.stream().sorted().toList();
            AdvertisementSnapshotDto after = new AdvertisementSnapshotDto(
                    saved.getTitle(), saved.getDescription(), saved.getAdKind(), sortedCatIds, cityId, attachmentSnapshotId);

            captureAudit(isNew, id, after, actorId);
            log.info("Advertisement save transaction complete: id={}, isNew={}, categories={}",
                    id, isNew, catIds.size());
            return id;
        });
        sitemapService.invalidate();
        advertisementOgCache.invalidate(savedId);
        return savedId;
    }

    private static Long resolveAttachmentSnapshotId(Long gallerySnapshotId, AdvertisementSnapshotDto before) {
        if (gallerySnapshotId != null) return gallerySnapshotId;
        return before != null ? before.attachmentSnapshotId() : null;
    }

    private void captureAudit(boolean isNew, Long savedId, AdvertisementSnapshotDto after, Long actorId) {
        if (isNew) {
            auditPortFactory.ifAvailable(p -> p.captureCreation(savedId, after, actorId));
        } else {
            auditPortFactory.ifAvailable(p -> p.captureUpdate(savedId, after, actorId));
        }
    }

    /** Records an update on the advertisement's audit trail after its gallery changed outside a form save, carrying the gallery's current snapshot id. */
    public void recordMediaChange(@NonNull Long adId, @NonNull Long actorId) {
        AdvertisementInfoDto ad = advertisementPortFactory.get().findById(adId)
                .orElseThrow(() -> new NoSuchElementException("Advertisement " + adId + " not found"));
        AdvertisementSnapshotDto snapshot = buildCurrentSnapshot(ad);
        auditPortFactory.ifAvailable(p -> p.captureUpdate(adId, snapshot, actorId));
    }

    public boolean isAvailable() {
        return advertisementPortFactory.findIfAvailable().isPresent();
    }

    /** Returns the advertisement's current editable state in its history-snapshot shape, empty when the id is unknown. */
    public Optional<AdvertisementSnapshotDto> findCurrentSnapshot(@NonNull Long id) {
        return advertisementPortFactory.get().findById(id).map(this::buildCurrentSnapshot);
    }

    public void delete(@NonNull Long id, @NonNull Long actorId, Long version) {
        tx.executeWithoutResult(status -> {
            AdvertisementInfoDto existing = advertisementPortFactory.get().findById(id).orElse(null);
            AdvertisementSnapshotDto snapshot = existing == null ? null : buildCurrentSnapshot(existing);
            if (snapshot != null) {
                authorizationService.requireCanOperate(actorId, existing.getOwnerUserId());
                taxonAssignmentWriteService.clear(EntityType.ADVERTISEMENT, id);
                attachmentSoftDeleteService.softDeleteAll(new EntityRef(EntityType.ADVERTISEMENT, id), actorId);
            }
            advertisementPortFactory.get().delete(id, actorId, version);
            if (snapshot != null) {
                assistantWriteLimits.countDeletion(actorId);
                auditPortFactory.ifAvailable(p -> p.captureDeletion(id, snapshot, actorId));
            }
        });
        sitemapService.invalidate();
        advertisementOgCache.invalidate(id);
    }

    // Builds the editable snapshot of the given row: its category ids, city id and latest attachment snapshot id included.
    private AdvertisementSnapshotDto buildCurrentSnapshot(@NonNull AdvertisementInfoDto ad) {
        List<TaxonDto> assignments = taxonLookupService.getForEntity(EntityType.ADVERTISEMENT, ad.getId(), Locale.ENGLISH);
        CategoryAndCitySplit split = CategoryAndCitySplit.of(assignments);
        List<Long> catIds = split.categoryIds().stream().sorted().toList();
        Long attachmentSnapshotId = attachmentSnapshotReaderService.getLatestSnapshotId(EntityType.ADVERTISEMENT, ad.getId());
        return new AdvertisementSnapshotDto(ad.getTitle(), ad.getDescription(), ad.getAdKind(), catIds, split.cityTaxonId(), attachmentSnapshotId);
    }
}
