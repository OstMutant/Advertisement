package org.ost.marketplace.ui.views.components.audit;
import org.ost.marketplace.services.i18n.I18nKey;

import com.vaadin.flow.component.html.ListItem;
import com.vaadin.flow.component.html.UnorderedList;
import com.vaadin.flow.spring.annotation.SpringComponent;
import jakarta.annotation.PostConstruct;
import lombok.NonNull;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.ost.orchestrator.services.AuditQueryService;
import org.ost.platform.audit.api.AuditableSnapshot;
import org.ost.platform.audit.dto.AuditActivityItemDto;
import org.ost.marketplace.services.i18n.I18nService;
import org.ost.platform.core.model.EntityRef;
import org.ost.platform.core.ComponentFactory;
import org.ost.marketplace.ui.core.Configurable;
import org.ost.marketplace.ui.core.Initialization;
import org.springframework.context.annotation.Scope;

import java.util.List;
import java.util.function.LongConsumer;

/** Entity activity list that renders the audit history, or an empty-state label when there is none. */
@SpringComponent
@Scope("prototype")
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public class AuditActivityPanel extends UnorderedList
        implements Configurable<AuditActivityPanel, AuditActivityPanel.Parameters>,
                   Initialization<AuditActivityPanel> {

    /** Activity scope for one entity; canOperate gates restore, and onRestoreRequested receives the id of the snapshot to restore. */
    @lombok.Value
    @lombok.Builder
    public static class Parameters {
        EntityRef                            entityRef;
        Long                                 userId;
        boolean                              canOperate;
        LongConsumer onRestoreRequested;
    }

    private final transient I18nService                                i18n;
    private final transient AuditQueryService                           auditQueryService;
    private final transient ComponentFactory<AuditActivityListRenderer> listRendererFactory;

    @Override
    @PostConstruct
    public AuditActivityPanel init() {
        addClassName("entity-activity-list");
        // list-style: none drops the list role in Safari/VoiceOver, so the role is stated explicitly
        getElement().setAttribute("role", "list");
        return this;
    }

    @Override
    public AuditActivityPanel configure(@NonNull Parameters p) {
        AuditableSnapshot currentSnapshot = auditQueryService
                .getLastSnapshot(p.getEntityRef().entityType(), p.getEntityRef().entityId())
                .orElse(null);
        List<AuditActivityItemDto<? extends AuditableSnapshot>> items = auditQueryService
                .getEntityActivity(p.getUserId(), p.getEntityRef().entityType(), p.getEntityRef().entityId());
        if (items.isEmpty()) {
            add(emptyState());
            return this;
        }
        AuditActivityRowRenderer.RenderConfig cfg = new AuditActivityRowRenderer.RenderConfig(
                p.getEntityRef(), currentSnapshot,
                items.size(), p.isCanOperate(), p.getOnRestoreRequested());
        listRendererFactory.get()
                .buildRows(items, cfg)
                .forEach(this::add);
        return this;
    }

    private ListItem emptyState() {
        ListItem item = new ListItem(i18n.get(I18nKey.AUDIT_HISTORY_EMPTY));
        item.addClassName("entity-activity-empty");
        return item;
    }
}
