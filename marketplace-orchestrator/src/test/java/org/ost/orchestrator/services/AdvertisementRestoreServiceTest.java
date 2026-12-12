package org.ost.orchestrator.services;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ost.platform.advertisement.dto.AdvertisementSnapshotDto;
import org.ost.platform.advertisement.spi.AdvertisementPort;
import org.ost.platform.audit.api.AuditableSnapshot;
import org.ost.platform.audit.dto.AuditTimelineItemDto;
import org.ost.platform.audit.spi.AuditPort;
import org.ost.platform.core.ComponentFactory;
import org.ost.platform.core.model.ActionType;
import org.ost.platform.core.model.EntityRef;
import org.ost.platform.core.model.EntityType;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

/** A deleted advertisement is restorable only from its newest history entry. */
@ExtendWith(MockitoExtension.class)
class AdvertisementRestoreServiceTest {

    private static final Long ADVERTISEMENT_ID = 5L;
    private static final Long NEWEST_ENTRY_ID = 10L;
    private static final Long OLDER_ENTRY_ID = 9L;

    @Mock private TransactionTemplate tx;
    @Mock private ComponentFactory<AdvertisementPort> advertisementPortFactory;
    @Mock private ComponentFactory<AuditPort> auditPortFactory;
    @Mock private AuthorizationService authorizationService;
    @Mock private ActorLookupService actorLookupService;
    @Mock private AttachmentSoftDeleteService attachmentSoftDeleteService;
    @Mock private AttachmentMediaService attachmentMediaService;
    @Mock private TaxonAssignmentWriteService taxonAssignmentWriteService;
    @Mock private SitemapService sitemapService;
    @Mock private AuditPort auditPort;

    private AdvertisementRestoreService service;

    @BeforeEach
    void setUp() {
        service = new AdvertisementRestoreService(tx, advertisementPortFactory, auditPortFactory, authorizationService,
                actorLookupService, attachmentSoftDeleteService, attachmentMediaService, taxonAssignmentWriteService,
                sitemapService);
        when(auditPortFactory.get()).thenReturn(auditPort);
    }

    @Test
    void isRestorable_returnsTrue_whenTheEntryIsTheNewestOne() {
        when(auditPort.getLastSnapshotIds(EntityType.ADVERTISEMENT, Set.of(ADVERTISEMENT_ID)))
                .thenReturn(Map.of(ADVERTISEMENT_ID, NEWEST_ENTRY_ID));

        assertThat(service.isRestorable(ADVERTISEMENT_ID, NEWEST_ENTRY_ID)).isTrue();
    }

    @Test
    void isRestorable_returnsFalse_whenTheNewestEntryIsDifferent() {
        when(auditPort.getLastSnapshotIds(EntityType.ADVERTISEMENT, Set.of(ADVERTISEMENT_ID)))
                .thenReturn(Map.of(ADVERTISEMENT_ID, NEWEST_ENTRY_ID));

        assertThat(service.isRestorable(ADVERTISEMENT_ID, OLDER_ENTRY_ID)).isFalse();
    }

    @Test
    void isRestorable_returnsFalse_whenTheAdvertisementHasNoEntry() {
        when(auditPort.getLastSnapshotIds(EntityType.ADVERTISEMENT, Set.of(ADVERTISEMENT_ID))).thenReturn(Map.of());

        assertThat(service.isRestorable(ADVERTISEMENT_ID, NEWEST_ENTRY_ID)).isFalse();
    }

    @Test
    void restorableSnapshotIds_returnsTheRowsEntryId_whenItIsTheNewestOne() {
        when(auditPort.getLastSnapshotIds(EntityType.ADVERTISEMENT, Set.of(ADVERTISEMENT_ID)))
                .thenReturn(Map.of(ADVERTISEMENT_ID, NEWEST_ENTRY_ID));

        assertThat(service.restorableSnapshotIds(List.of(deletedRow(NEWEST_ENTRY_ID, snapshot("Newest title")))))
                .containsExactly(NEWEST_ENTRY_ID);
    }

    @Test
    void restorableSnapshotIds_omitsTheRow_whenItIsNotTheNewestOne() {
        when(auditPort.getLastSnapshotIds(EntityType.ADVERTISEMENT, Set.of(ADVERTISEMENT_ID)))
                .thenReturn(Map.of(ADVERTISEMENT_ID, NEWEST_ENTRY_ID));

        assertThat(service.restorableSnapshotIds(List.of(deletedRow(OLDER_ENTRY_ID, snapshot("Old title"))))).isEmpty();
    }

    @Test
    void restorableSnapshotIds_omitsTheRow_whenItHasNoSnapshotData() {
        when(auditPort.getLastSnapshotIds(EntityType.ADVERTISEMENT, Set.of(ADVERTISEMENT_ID)))
                .thenReturn(Map.of(ADVERTISEMENT_ID, NEWEST_ENTRY_ID));

        assertThat(service.restorableSnapshotIds(List.of(deletedRow(NEWEST_ENTRY_ID, null)))).isEmpty();
    }

    private static AuditTimelineItemDto<AuditableSnapshot> deletedRow(long snapshotId, AuditableSnapshot snapshot) {
        return new AuditTimelineItemDto<>(snapshotId, new EntityRef(EntityType.ADVERTISEMENT, ADVERTISEMENT_ID), ActionType.DELETED,
                Instant.parse("2026-01-01T00:00:00Z"), List.of(), 7L, snapshot, null);
    }

    private static AuditableSnapshot snapshot(String title) {
        return new AdvertisementSnapshotDto(title, null, null, List.of(), null, null, AdvertisementSnapshotDto.SCHEMA_VERSION);
    }
}
