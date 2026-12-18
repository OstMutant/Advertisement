package org.ost.marketplace.ui.views.main.tabs.timeline;

import com.vaadin.flow.component.html.UnorderedList;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.spring.annotation.SpringComponent;
import com.vaadin.flow.spring.annotation.UIScope;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.ost.orchestrator.exception.AccessDeniedException;
import org.ost.orchestrator.exception.AdvertisementOwnerDeletedException;
import org.ost.platform.core.ComponentFactory;
import org.ost.platform.core.StaleWriteException;
import org.ost.orchestrator.services.AdvertisementRestoreService;
import org.ost.orchestrator.services.AuditQueryService;
import org.ost.platform.audit.api.AuditableSnapshot;
import org.ost.platform.audit.dto.AuditTimelineFilterDto;
import org.ost.platform.audit.dto.AuditTimelineItemDto;
import org.ost.platform.user.dto.UserSettingsDto;
import org.ost.marketplace.services.i18n.I18nKey;
import org.ost.marketplace.services.i18n.I18nService;
import org.ost.marketplace.services.security.AccessEvaluator;
import org.ost.marketplace.ui.query.QueryStatusBar;
import org.ost.marketplace.ui.views.components.PaginationBar;
import org.ost.marketplace.ui.views.components.audit.AuditTimelineListRenderer;
import org.ost.marketplace.ui.views.components.dialogs.ConfirmActionDialog;
import org.ost.marketplace.ui.views.main.tabs.timeline.query.TimelineQueryBlock;
import org.ost.marketplace.ui.views.services.NotificationService;
import org.ost.marketplace.ui.views.services.pagination.SettingsPaginationBinding;

import java.util.List;

/** Paged audit timeline feed with a query bar; renders nothing for a caller who cannot view it (fail closed) or when the audit starter is absent. */
@Slf4j
@SpringComponent
@UIScope
@RequiredArgsConstructor
public class TimelineView extends VerticalLayout {

    private final transient AuditQueryService                               auditQueryService;
    private final transient AccessEvaluator                                access;
    private final QueryStatusBar<AuditTimelineFilterDto>                   queryStatusBar;
    private final transient ComponentFactory<AuditTimelineListRenderer>  rendererFactory;
    private final PaginationBar                                            paginationBar;
    private final transient SettingsPaginationBinding                      settingsPaginationBinding;
    private final transient AdvertisementRestoreService                    advertisementRestoreService;
    private final transient NotificationService                            notificationService;
    private final transient I18nService                                    i18n;

    private final UnorderedList feed = new UnorderedList();

    @PostConstruct
    protected void init() {
        addClassName("timeline-layout");
        setWidthFull();

        feed.addClassName("activity-feed");
        // list-style: none drops the list role in Safari/VoiceOver, so the role is stated explicitly
        feed.getElement().setAttribute("role", "list");
        feed.getElement().setAttribute("aria-label", i18n.get(I18nKey.MAIN_TAB_TIMELINE));
        feed.setWidthFull();

        paginationBar.addClassName("timeline-pagination");

        VerticalLayout contentWrapper = new VerticalLayout(
                queryStatusBar, queryStatusBar.getQueryBlock(), feed, paginationBar);
        contentWrapper.setPadding(false);
        contentWrapper.setSpacing(false);
        contentWrapper.setWidthFull();

        add(contentWrapper);

        paginationBar.setPageChangeListener(_ -> refresh());
        queryStatusBar.getQueryBlock().addEventListener(() -> {
            paginationBar.setTotalCount(0);
            refresh();
        });

        settingsPaginationBinding.register(paginationBar, UserSettingsDto::getTimelinePageSize, this::refresh);
        refresh();
    }

    @PreDestroy
    public void destroy() {
        settingsPaginationBinding.unregister();
    }

    @Override
    public void setVisible(boolean visible) {
        super.setVisible(visible);
        if (visible) refresh();
    }

    private void refresh() {
        if (!auditQueryService.isAvailable()) {
            feed.removeAll();
            paginationBar.setTotalCount(0);
            return;
        }

        if (!access.canView()) {
            // fail closed -- this view is built for every session, but only a moderator may read the timeline
            feed.removeAll();
            paginationBar.setTotalCount(0);
            return;
        }

        Long currentUserId = access.getCurrentUserId();

        int page = paginationBar.getCurrentPage();
        int size = paginationBar.getPageSize();

        TimelineQueryBlock queryBlock = (TimelineQueryBlock) queryStatusBar.getQueryBlock();
        AuditTimelineFilterDto filter = queryBlock.getFilterProcessor().getOriginalFilter();

        // single-tier by design: AuditPort's timeline methods carry no @Valid, so no ConstraintViolationException reaches here
        try {
            List<AuditTimelineItemDto<AuditableSnapshot>> items = auditQueryService.getTimelinePage(
                    currentUserId, filter, queryBlock.getSortProcessor().getOriginalSort().getSort(), page, size);
            paginationBar.setTotalCount(auditQueryService.countTimeline(currentUserId, filter));
            renderFeed(items);
        } catch (Exception ex) {
            log.error("Failed to load timeline page", ex);
            feed.removeAll();
            paginationBar.setTotalCount(0);
        } finally {
            queryStatusBar.update();
        }
    }

    private void renderFeed(List<AuditTimelineItemDto<AuditableSnapshot>> items) {
        feed.removeAll();
        rendererFactory.get().buildRows(items, this::confirmRestore).forEach(feed::add);
    }

    private void confirmRestore(AuditTimelineItemDto<AuditableSnapshot> item) {
        new ConfirmActionDialog(
                i18n.get(I18nKey.TIMELINE_RESTORE_CONFIRM_TITLE),
                i18n.get(I18nKey.TIMELINE_RESTORE_CONFIRM_TEXT),
                i18n.get(I18nKey.AUDIT_HISTORY_RESTORE),
                i18n.get(I18nKey.ADVERTISEMENT_VIEW_CONFIRM_CANCEL_BUTTON),
                () -> restore(item)).open();
    }

    private void restore(AuditTimelineItemDto<AuditableSnapshot> item) {
        try {
            advertisementRestoreService.restore(item.entityRef().entityId(), item.snapshotId(), access.getCurrentUserId());
            notificationService.success(I18nKey.TIMELINE_RESTORE_SUCCESS);
        } catch (AccessDeniedException | StaleWriteException | AdvertisementOwnerDeletedException ex) {
            log.warn("Restore of advertisement id={} snapshotId={} refused: {}", item.entityRef().entityId(), item.snapshotId(), ex.getMessage());
            notificationService.failure(I18nKey.TIMELINE_RESTORE_ERROR, ex);
        } catch (Exception ex) {
            log.error("Failed to restore advertisement id={} snapshotId={}", item.entityRef().entityId(), item.snapshotId(), ex);
            notificationService.failure(I18nKey.TIMELINE_RESTORE_ERROR, ex);
        } finally {
            refresh();
        }
    }
}
