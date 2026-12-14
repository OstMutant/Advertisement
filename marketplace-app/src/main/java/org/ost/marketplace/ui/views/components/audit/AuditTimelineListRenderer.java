package org.ost.marketplace.ui.views.components.audit;

import com.vaadin.flow.component.html.ListItem;
import com.vaadin.flow.spring.annotation.SpringComponent;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.ost.orchestrator.services.AdvertisementRestoreService;
import org.ost.orchestrator.services.EntityExistenceService;
import org.ost.orchestrator.services.UserActorNameService;
import org.ost.platform.core.ComponentFactory;
import org.ost.platform.audit.api.AuditableSnapshot;
import org.ost.platform.audit.dto.AuditTimelineItemDto;
import org.ost.platform.core.model.ActionType;
import org.ost.platform.core.model.EntityRef;
import org.ost.platform.core.model.EntityType;
import org.springframework.context.annotation.Scope;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/** Resolves actor names and entity existence once per list, then builds every row of the list with one fresh row renderer. */
@SpringComponent
@Scope("prototype")
@RequiredArgsConstructor
public class AuditTimelineListRenderer {

    private final UserActorNameService                        userActorNameService;
    private final EntityExistenceService                      entityExistenceService;
    private final AdvertisementRestoreService                 advertisementRestoreService;
    private final ComponentFactory<AuditTimelineRowRenderer>  rowRendererFactory;

    public List<ListItem> buildRows(List<AuditTimelineItemDto<AuditableSnapshot>> items,
                               @NonNull Consumer<AuditTimelineItemDto<AuditableSnapshot>> onRestore) {
        AuditTimelineRowRenderer.RowContext ctx = buildRowContext(items, onRestore);
        AuditTimelineRowRenderer renderer = rowRendererFactory.get();

        List<ListItem> rows = new ArrayList<>(items.size());
        for (AuditTimelineItemDto<AuditableSnapshot> item : items) {
            rows.add(renderer.buildRow(item, ctx));
        }
        return rows;
    }

    private AuditTimelineRowRenderer.RowContext buildRowContext(List<AuditTimelineItemDto<AuditableSnapshot>> items,
                                                                Consumer<AuditTimelineItemDto<AuditableSnapshot>> onRestore) {
        Set<Long> actorIds = new HashSet<>();
        Map<EntityType, Set<Long>> byType = new EnumMap<>(EntityType.class);

        for (AuditTimelineItemDto<AuditableSnapshot> item : items) {
            if (item.changedByActorId() != null) actorIds.add(item.changedByActorId());
            byType.computeIfAbsent(item.entityRef().entityType(), _ -> new HashSet<>()).add(item.entityRef().entityId());
        }

        Map<Long, String> actorNames = actorIds.isEmpty() ? Map.of() : userActorNameService.resolveNames(actorIds);

        Set<EntityRef> existingRefs = new HashSet<>();
        byType.forEach((type, ids) ->
                entityExistenceService.findExisting(type, ids).forEach(id -> existingRefs.add(new EntityRef(type, id))));

        Set<Long> restorableSnapshotIds = new HashSet<>();
        if (advertisementRestoreService.isAvailable()) {
            List<AuditTimelineItemDto<AuditableSnapshot>> deletedRows = new ArrayList<>();
            for (AuditTimelineItemDto<AuditableSnapshot> item : items) {
                if (item.actionType() == ActionType.DELETED
                        && item.entityRef().entityType() == EntityType.ADVERTISEMENT
                        && !existingRefs.contains(item.entityRef())
                        && item.snapshotData() != null) {
                    deletedRows.add(item);
                }
            }
            if (!deletedRows.isEmpty()) {
                restorableSnapshotIds = new HashSet<>(advertisementRestoreService.restorableSnapshotIds(deletedRows));
            }
        }

        return new AuditTimelineRowRenderer.RowContext(actorNames, existingRefs, restorableSnapshotIds, onRestore);
    }
}
