package org.ost.orchestrator.services;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ost.orchestrator.exception.AccessDeniedException;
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
import org.ost.platform.core.model.ActionType;
import org.ost.platform.core.model.EntityRef;
import org.ost.platform.core.model.EntityType;
import org.ost.platform.user.dto.UserDto;
import org.ost.platform.user.model.Role;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** A deleted advertisement is restorable only from its newest history entry, and only by a privileged actor checked inside the transaction. */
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
    @Mock private AdvertisementPort advertisementPort;
    @Mock private OgMetadataCache<AdvertisementInfoDto> advertisementOgCache;

    private AdvertisementRestoreService service;

    @BeforeEach
    void setUp() {
        service = new AdvertisementRestoreService(tx, advertisementPortFactory, auditPortFactory, authorizationService,
                actorLookupService, attachmentSoftDeleteService, attachmentMediaService, taxonAssignmentWriteService,
                sitemapService, advertisementOgCache);
        lenient().when(auditPortFactory.get()).thenReturn(auditPort);
    }

    @Test
    @SuppressWarnings("unchecked")
    void restore_byPrivilegedActor_restoresTheRowAndResetsOgMetadata() {
        Long actingUserId = 7L;
        Long ownerId = 8L;
        Instant deletedAt = Instant.parse("2026-01-01T00:00:00Z");
        doAnswer(inv -> {
            ((Consumer<TransactionStatus>) inv.getArgument(0)).accept(null);
            return null;
        }).when(tx).executeWithoutResult(any());
        when(advertisementPortFactory.get()).thenReturn(advertisementPort);
        when(auditPort.getSnapshotContent(EntityType.ADVERTISEMENT, ADVERTISEMENT_ID, NEWEST_ENTRY_ID, AdvertisementSnapshotDto.class))
                .thenReturn(Optional.of(new AuditSnapshotContentDto<>(
                        new AdvertisementSnapshotDto("Title", null, null, List.of(), null, null, AdvertisementSnapshotDto.SCHEMA_VERSION), 1)));
        when(auditPort.getLastSnapshotIds(EntityType.ADVERTISEMENT, Set.of(ADVERTISEMENT_ID)))
                .thenReturn(Map.of(ADVERTISEMENT_ID, NEWEST_ENTRY_ID));
        when(advertisementPort.restore(ADVERTISEMENT_ID)).thenReturn(Optional.of(new DeletedAdvertisementDto(ownerId, deletedAt)));
        when(actorLookupService.findActiveById(ownerId)).thenReturn(Optional.of(new UserDto(ownerId, "Name", "email@example.com", Role.USER, null, null, 1L)));

        service.restore(ADVERTISEMENT_ID, NEWEST_ENTRY_ID, actingUserId);

        verify(auditPort).captureRestore(eq(ADVERTISEMENT_ID), any(AdvertisementSnapshotDto.class), eq(actingUserId));
        verify(advertisementOgCache).invalidate(ADVERTISEMENT_ID);
    }

    @Test
    @SuppressWarnings("unchecked")
    void restore_checksThePrivilegeInsideTheTransaction_andTouchesNothingWhenRefused() {
        Long actingUserId = 7L;
        doAnswer(inv -> {
            ((Consumer<TransactionStatus>) inv.getArgument(0)).accept(null);
            return null;
        }).when(tx).executeWithoutResult(any());
        doThrow(new AccessDeniedException("not privileged")).when(authorizationService).requireIsPrivileged(actingUserId);

        assertThatThrownBy(() -> service.restore(ADVERTISEMENT_ID, NEWEST_ENTRY_ID, actingUserId))
                .isInstanceOf(AccessDeniedException.class);

        InOrder order = inOrder(tx, authorizationService);
        order.verify(tx).executeWithoutResult(any());
        order.verify(authorizationService).requireIsPrivileged(actingUserId);
        verifyNoInteractions(advertisementPortFactory, auditPort, sitemapService, advertisementOgCache);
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
