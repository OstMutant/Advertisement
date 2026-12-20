package org.ost.marketplace.ui.views.main.tabs.timeline;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ost.marketplace.services.i18n.I18nService;
import org.ost.marketplace.services.security.AccessEvaluator;
import org.ost.marketplace.ui.query.QueryStatusBar;
import org.ost.marketplace.ui.views.components.PaginationBar;
import org.ost.marketplace.ui.views.components.audit.AuditTimelineListRenderer;
import org.ost.marketplace.ui.views.services.NotificationService;
import org.ost.marketplace.ui.views.services.pagination.SettingsPaginationBinding;
import org.ost.orchestrator.services.AdvertisementRestoreService;
import org.ost.orchestrator.services.AuditQueryService;
import org.ost.platform.audit.dto.AuditTimelineFilterDto;
import org.ost.platform.core.ComponentFactory;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Verifies a caller who cannot view the timeline gets an empty feed and no audit query, even with a resolved actor id. */
@ExtendWith(MockitoExtension.class)
class TimelineViewTest {

    @Mock private AuditQueryService auditQueryService;
    @Mock private AccessEvaluator access;
    @Mock private QueryStatusBar<AuditTimelineFilterDto> queryStatusBar;
    @Mock private ComponentFactory<AuditTimelineListRenderer> rendererFactory;
    @Mock private PaginationBar paginationBar;
    @Mock private SettingsPaginationBinding settingsPaginationBinding;
    @Mock private AdvertisementRestoreService advertisementRestoreService;
    @Mock private NotificationService notificationService;
    @Mock private I18nService i18n;

    private TimelineView view;

    @BeforeEach
    void setUp() {
        view = new TimelineView(auditQueryService, access, queryStatusBar, rendererFactory, paginationBar, settingsPaginationBinding,
                advertisementRestoreService, notificationService, i18n);
    }

    @Test
    void refresh_callerWhoCannotViewTheTimeline_rendersEmptyAndNeverQueriesEvenWithAResolvedActorId() {
        when(auditQueryService.isAvailable()).thenReturn(true);
        when(access.canView()).thenReturn(false);
        lenient().when(access.getCurrentUserId()).thenReturn(7L);

        view.refreshOnTabSelect();

        verify(auditQueryService, never()).getTimelinePage(any(), any(), any(), anyInt(), anyInt());
        verify(auditQueryService, never()).countTimeline(any(), any());
        verify(paginationBar).setTotalCount(0);
    }
}
