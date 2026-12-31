package org.ost.audit.services;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.ost.audit.repository.AuditLogProjection;
import org.ost.audit.repository.AuditLogRepository;
import org.ost.platform.audit.api.AuditableSnapshot;
import org.ost.platform.audit.dto.AuditTimelineFilterDto;
import org.ost.platform.audit.dto.AuditTimelineItemDto;
import org.ost.platform.audit.dto.AuditActivityItemDto;
import org.ost.platform.audit.spi.AuditActivityEnrichHook;
import org.ost.platform.core.model.EntityRef;
import org.ost.platform.core.model.EntityType;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Read-side query service assembling entity activity history and cross-entity timeline pages from
 * {@link AuditLogRepository} rows, applying {@link AuditActivityEnrichHook} enrichment before returning.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuditReadService {

    // Older rows beyond this cap are silently truncated -- no "more..." affordance yet.
    private static final int ENTITY_ACTIVITY_MAX_ROWS = 100;

    private final AuditLogRepository                   repository;
    @SuppressWarnings("rawtypes")
    private final List<AuditActivityEnrichHook>        activityEnrichHooks;

    // ── History ───────────────────────────────────────────────────────────────

    @SuppressWarnings({"unchecked", "rawtypes"})
    public List<AuditActivityItemDto<? extends AuditableSnapshot>> getEntityActivity(@NonNull EntityType entityType, @NonNull Long entityId,
                                                      @NonNull Long currentUserId, boolean showAll) {
        List<AuditLogProjection> rows = withSameTypePrevSnapshot(
                repository.findRows(entityType, entityId, showAll ? null : currentUserId, ENTITY_ACTIVITY_MAX_ROWS));
        List items = rows.stream().map(this::toActivityItem).toList();
        for (AuditActivityEnrichHook hook : activityEnrichHooks) {
            if (hook.entityType() == entityType) {
                items = hook.enrichActivity(items);
            }
        }
        return items;
    }

    public Optional<AuditableSnapshot> getLastSnapshot(@NonNull EntityType entityType, @NonNull Long entityId) {
        return repository.getLastSnapshot(entityType, entityId);
    }

    public Map<Long, Long> getLastSnapshotIds(@NonNull EntityType entityType, @NonNull Set<Long> entityIds) {
        return repository.getLastSnapshotIds(entityType, entityIds);
    }

    // ── Activity ──────────────────────────────────────────────────────────────

    @SuppressWarnings({"unchecked", "rawtypes"})
    public List<AuditTimelineItemDto<AuditableSnapshot>> getTimelinePage(@NonNull AuditTimelineFilterDto filter, @NonNull Sort sort, int page, int size) {
        List items = repository.findTimeline(filter, sort, page, size).stream().map(this::toTimelineItem).toList();
        for (AuditActivityEnrichHook hook : activityEnrichHooks) {
            items = hook.merge(items);
        }
        return items;
    }

    public int countTimeline(@NonNull AuditTimelineFilterDto filter) {
        return repository.countTimeline(filter);
    }

    // ── Mapping ───────────────────────────────────────────────────────────────

    private AuditActivityItemDto<? extends AuditableSnapshot> toActivityItem(AuditLogProjection row) {
        if (row.snapshot() == null) {
            warnNullSnapshot(row);
            return new AuditActivityItemDto<>(row.id(), row.version(), row.actionType(), row.actorId(), row.createdAt(),
                    List.of(), row.prevId(), null, row.prevSnapshot());
        }
        return new AuditActivityItemDto<>(
                row.id(), row.version(), row.actionType(), row.actorId(), row.createdAt(),
                row.snapshot().diff(row.prevSnapshot()), row.prevId(), row.snapshot(), row.prevSnapshot());
    }

    private AuditTimelineItemDto<AuditableSnapshot> toTimelineItem(AuditLogProjection row) {
        EntityRef ref = new EntityRef(row.entityType(), row.entityId());
        if (row.snapshot() == null) {
            warnNullSnapshot(row);
            return new AuditTimelineItemDto<>(row.id(), ref, row.actionType(), row.createdAt(),
                    List.of(), row.actorId(), null, row.prevSnapshot());
        }
        return new AuditTimelineItemDto<>(
                row.id(), ref, row.actionType(), row.createdAt(),
                row.snapshot().diff(row.prevSnapshot()), row.actorId(), row.snapshot(), row.prevSnapshot());
    }

    /** Gives each row, as its previous snapshot, the one of the nearest older row of the same class within the given list. */
    private List<AuditLogProjection> withSameTypePrevSnapshot(List<AuditLogProjection> rows) {
        Map<Class<?>, AuditableSnapshot> lastByType = new HashMap<>();
        List<AuditLogProjection> result = new ArrayList<>(rows.size());
        for (int i = rows.size() - 1; i >= 0; i--) {
            AuditLogProjection row = rows.get(i);
            AuditableSnapshot snap = row.snapshot();
            AuditableSnapshot prevSameType = snap != null ? lastByType.get(snap.getClass()) : null;
            if (snap != null) lastByType.put(snap.getClass(), snap);
            result.addFirst(new AuditLogProjection(row.id(), row.entityType(), row.entityId(), row.actionType(),
                    snap, row.actorId(), row.createdAt(), row.version(), row.prevId(), prevSameType));
        }
        return result;
    }

    private void warnNullSnapshot(AuditLogProjection row) {
        log.warn("Audit row id={} has null snapshot, rendering with empty changes", row.id());
    }
}
