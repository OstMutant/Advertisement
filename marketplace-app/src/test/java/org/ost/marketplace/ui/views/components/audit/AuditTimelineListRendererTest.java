package org.ost.marketplace.ui.views.components.audit;

import com.vaadin.flow.component.html.ListItem;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.ost.marketplace.services.i18n.I18nKey;
import org.ost.marketplace.services.i18n.I18nService;
import org.ost.marketplace.services.i18n.InstantFormatter;
import org.ost.orchestrator.services.AdvertisementRestoreService;
import org.ost.orchestrator.services.AuditQueryService;
import org.ost.orchestrator.services.EntityExistenceService;
import org.ost.orchestrator.services.UserActorNameService;
import org.ost.platform.advertisement.dto.AdvertisementSnapshotDto;
import org.ost.platform.audit.api.AuditableSnapshot;
import org.ost.platform.audit.dto.AuditTimelineItemDto;
import org.ost.platform.core.ComponentFactory;
import org.ost.platform.core.model.ActionType;
import org.ost.platform.core.model.EntityRef;
import org.ost.platform.core.model.EntityType;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.ost.marketplace.ui.support.ElementTree.withClass;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** A deleted advertisement row gets the restore button only when it carries a snapshot and the orchestrator says it is restorable. */
class AuditTimelineListRendererTest {

    private static final long ADVERTISEMENT_ID = 42L;

    private AdvertisementRestoreService restoreService;
    private AuditTimelineListRenderer listRenderer;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        I18nService i18n = mock(I18nService.class);
        when(i18n.get(any(I18nKey.class))).thenAnswer(inv -> inv.<I18nKey>getArgument(0).name());
        InstantFormatter formatter = mock(InstantFormatter.class);
        when(formatter.formatInstantHuman(any())).thenReturn("now");
        AuditTimelineRowRenderer rowRenderer =
                new AuditTimelineRowRenderer(i18n, formatter, new AuditChangeFormatter(i18n), mock(AuditQueryService.class));
        ComponentFactory<AuditTimelineRowRenderer> rowRendererFactory = mock(ComponentFactory.class);
        when(rowRendererFactory.get()).thenReturn(rowRenderer);
        restoreService = mock(AdvertisementRestoreService.class);
        when(restoreService.isAvailable()).thenReturn(true);
        listRenderer = new AuditTimelineListRenderer(mock(UserActorNameService.class), mock(EntityExistenceService.class),
                restoreService, rowRendererFactory);
    }

    @Test
    void buildRows_deletedAdvertisementWithoutSnapshot_hasNoButtonAndIsNotAsked() {
        List<ListItem> rows = listRenderer.buildRows(List.of(deletedAdvertisement(null)), _ -> {});

        assertThat(withClass(rows.getFirst().getElement(), "activity-feed-restore-btn")).isEmpty();
        verify(restoreService, never()).restorableSnapshotIds(any());
    }

    @Test
    void buildRows_deletedAdvertisementTheOrchestratorAccepts_hasTheButton() {
        when(restoreService.restorableSnapshotIds(any())).thenReturn(Set.of(1L));

        List<ListItem> rows = listRenderer.buildRows(List.of(deletedAdvertisement(snapshot())), _ -> {});

        assertThat(withClass(rows.getFirst().getElement(), "activity-feed-restore-btn")).hasSize(1);
    }

    @Test
    void buildRows_deletedAdvertisementTheOrchestratorRefuses_hasNoButton() {
        when(restoreService.restorableSnapshotIds(any())).thenReturn(Set.of());

        List<ListItem> rows = listRenderer.buildRows(List.of(deletedAdvertisement(snapshot())), _ -> {});

        assertThat(withClass(rows.getFirst().getElement(), "activity-feed-restore-btn")).isEmpty();
    }

    @Test
    void buildRows_twoDeletedAdvertisements_asksTheOrchestratorOnceWithBothRows() {
        when(restoreService.restorableSnapshotIds(any())).thenReturn(Set.of());

        listRenderer.buildRows(List.of(deletedAdvertisement(1L, 42L, snapshot()), deletedAdvertisement(2L, 43L, snapshot())), _ -> {});

        verify(restoreService, times(1)).restorableSnapshotIds(argThat(rows ->
                rows.stream().map(row -> row.entityRef().entityId()).toList().equals(List.of(42L, 43L))));
    }

    private static AuditableSnapshot snapshot() {
        return new AdvertisementSnapshotDto("Title", "Description", null, List.of(), null, null);
    }

    private static AuditTimelineItemDto<AuditableSnapshot> deletedAdvertisement(AuditableSnapshot snapshot) {
        return deletedAdvertisement(1L, ADVERTISEMENT_ID, snapshot);
    }

    private static AuditTimelineItemDto<AuditableSnapshot> deletedAdvertisement(long snapshotId, long advertisementId, AuditableSnapshot snapshot) {
        return new AuditTimelineItemDto<>(snapshotId, new EntityRef(EntityType.ADVERTISEMENT, advertisementId), ActionType.DELETED,
                Instant.parse("2026-01-01T00:00:00Z"), List.of(), 7L, snapshot, null);
    }

}
