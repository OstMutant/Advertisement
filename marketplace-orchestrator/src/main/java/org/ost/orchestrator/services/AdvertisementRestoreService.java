package org.ost.orchestrator.services;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.ost.orchestrator.exception.AdvertisementOwnerDeletedException;
import org.ost.orchestrator.util.OgMetadataCache;
import org.ost.platform.advertisement.dto.AdvertisementInfoDto;
import org.ost.platform.advertisement.dto.AdvertisementSnapshotDto;
import org.ost.platform.advertisement.dto.DeletedAdvertisementDto;
import org.ost.platform.advertisement.spi.AdvertisementPort;
import org.ost.platform.audit.api.AuditableSnapshot;
import org.ost.platform.audit.dto.AuditSnapshotContentDto;
import org.ost.platform.audit.dto.AuditTimelineItemDto;
import org.ost.platform.audit.spi.AuditPort;
import org.ost.platform.core.ComponentFactory;
import org.ost.platform.core.StaleWriteException;
import org.ost.platform.core.model.EntityRef;
import org.ost.platform.core.model.EntityType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.stream.Collectors;

/** Restores a deleted advertisement with its photos, categories and city in one transaction, for a moderator or an administrator. */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdvertisementRestoreService {

    private final TransactionTemplate                 tx;
    private final ComponentFactory<AdvertisementPort> advertisementPortFactory;
    private final ComponentFactory<AuditPort>         auditPortFactory;
    private final AuthorizationService                authorizationService;
    private final ActorLookupService                  actorLookupService;
    private final AttachmentSoftDeleteService         attachmentSoftDeleteService;
    private final AttachmentMediaService              attachmentMediaService;
    private final TaxonAssignmentWriteService         taxonAssignmentWriteService;
    private final SitemapService                      sitemapService;
    private final OgMetadataCache<AdvertisementInfoDto> advertisementOgCache;

    public void restore(@NonNull Long advertisementId, @NonNull Long snapshotId, @NonNull Long actingUserId) {
        tx.executeWithoutResult(status -> restoreInTransaction(advertisementId, snapshotId, actingUserId));
        sitemapService.invalidate();
        advertisementOgCache.invalidate(advertisementId);
    }

    public boolean isAvailable() {
        return advertisementPortFactory.findIfAvailable().isPresent() && auditPortFactory.findIfAvailable().isPresent();
    }

    /** Tells whether the history entry is the newest one of the advertisement, the only entry a restore is accepted from. */
    public boolean isRestorable(@NonNull Long advertisementId, @NonNull Long snapshotId) {
        return snapshotId.equals(auditPortFactory.get().getLastSnapshotIds(EntityType.ADVERTISEMENT, Set.of(advertisementId)).get(advertisementId));
    }

    /** The history entry ids of the given deleted-advertisement rows that are the newest history entry of their advertisement, read in one audit call. */
    public Set<Long> restorableSnapshotIds(@NonNull List<AuditTimelineItemDto<AuditableSnapshot>> deletedRows) {
        Set<Long> advertisementIds = deletedRows.stream().map(row -> row.entityRef().entityId()).collect(Collectors.toSet());
        Map<Long, Long> newest = auditPortFactory.get().getLastSnapshotIds(EntityType.ADVERTISEMENT, advertisementIds);
        return deletedRows.stream()
                .filter(row -> row.snapshotData() != null && row.snapshotId().equals(newest.get(row.entityRef().entityId())))
                .map(AuditTimelineItemDto::snapshotId)
                .collect(Collectors.toSet());
    }

    private void restoreInTransaction(Long advertisementId, Long snapshotId, Long actingUserId) {
        authorizationService.requireIsPrivileged(actingUserId);
        AdvertisementSnapshotDto snapshot = auditPortFactory.get()
                .getSnapshotContent(EntityType.ADVERTISEMENT, advertisementId, snapshotId, AdvertisementSnapshotDto.class)
                .map(AuditSnapshotContentDto::snapshotData)
                .orElseThrow(() -> new NoSuchElementException("Snapshot " + snapshotId + " not found"));
        if (!isRestorable(advertisementId, snapshotId)) {
            throw new StaleWriteException("Advertisement " + advertisementId + " has a newer history entry");
        }

        DeletedAdvertisementDto deleted = advertisementPortFactory.get().restore(advertisementId)
                .orElseThrow(() -> new StaleWriteException("Advertisement " + advertisementId + " is not deleted"));
        actorLookupService.findActiveById(deleted.ownerId())
                .orElseThrow(() -> new AdvertisementOwnerDeletedException("The owner of advertisement " + advertisementId + " is deleted"));

        EntityRef ref = new EntityRef(EntityType.ADVERTISEMENT, advertisementId);
        attachmentSoftDeleteService.restoreDeletedAt(ref, deleted.deletedAt());
        taxonAssignmentWriteService.replace(EntityType.ADVERTISEMENT, advertisementId, new HashSet<>(snapshot.categoryIds()), snapshot.cityTaxonId());

        Long gallerySnapshotId = snapshot.attachmentSnapshotId();
        if (attachmentMediaService.isAvailable()) {
            attachmentMediaService.captureSnapshot(ref.entityType(), ref.entityId());
            gallerySnapshotId = attachmentMediaService.getLatestSnapshotId(ref.entityType(), ref.entityId());
        }

        auditPortFactory.get().captureRestore(advertisementId,
                new AdvertisementSnapshotDto(snapshot.title(), snapshot.description(), snapshot.adKind(),
                        snapshot.categoryIds(), snapshot.cityTaxonId(), gallerySnapshotId),
                actingUserId);
        log.info("Advertisement restore transaction complete: id={}, snapshotId={}", advertisementId, snapshotId);
    }
}
