package org.ost.orchestrator.services;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.ost.orchestrator.spi.UiLabelHook;
import org.ost.platform.advertisement.dto.AdvertisementSnapshotDto;
import org.ost.platform.advertisement.model.AdKind;
import org.ost.platform.audit.dto.AuditActivityItemDto;
import org.ost.platform.audit.dto.AuditTimelineItemDto;
import org.ost.platform.core.model.ChangeEntry;
import org.ost.platform.core.model.EntityRef;
import org.ost.platform.core.model.EntityType;
import org.ost.platform.taxon.dto.TaxonDto;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import static org.ost.platform.audit.api.AuditableSnapshot.field;

/** Resolves category/city ids and {@code AdKind} into display labels and merges attachment media changes into advertisement audit timeline and activity entries. */
@Service
@RequiredArgsConstructor
public class AdvertisementAuditEnrichService {

    private final AttachmentMediaService attachmentMediaService;
    private final TaxonLookupService      taxonLookupService;
    private final CurrentLocaleService    currentLocaleService;
    private final UiLabelHook       uiLabelHook;

    public List<AuditTimelineItemDto<AdvertisementSnapshotDto>> mergeMediaChanges(
            List<AuditTimelineItemDto<AdvertisementSnapshotDto>> items) {

        Map<Long, ChangeEntry.ListChange.Item> itemById = resolveItems(collectTimelineTaxonIds(items));
        return items.stream().map(item -> mergeTimelineItem(item, itemById)).toList();
    }

    public List<AuditActivityItemDto<AdvertisementSnapshotDto>> enrichActivityItems(
            @NonNull List<AuditActivityItemDto<AdvertisementSnapshotDto>> items) {

        Map<Long, ChangeEntry.ListChange.Item> itemById = resolveItems(collectActivityTaxonIds(items));
        return items.stream().map(item -> mergeActivityItem(item, itemById)).toList();
    }

    public String getMediaStateForSnapshot(EntityRef ref, Long attachmentSnapshotId) {
        if (attachmentSnapshotId == null) return null;
        return attachmentMediaService.getMediaStateForSnapshot(ref, attachmentSnapshotId);
    }

    // ── Timeline tab ─────────────────────────────────────────────────────────────────────────

    private static Set<Long> collectTimelineTaxonIds(List<AuditTimelineItemDto<AdvertisementSnapshotDto>> items) {
        Set<Long> ids = new HashSet<>();
        for (AuditTimelineItemDto<AdvertisementSnapshotDto> item : items) {
            if (item.entityRef().entityType() != EntityType.ADVERTISEMENT) continue;
            addTaxonIds(ids, item.snapshotData());
            addTaxonIds(ids, item.prevSnapshotData());
        }
        return ids;
    }

    private AuditTimelineItemDto<AdvertisementSnapshotDto> mergeTimelineItem(
            AuditTimelineItemDto<AdvertisementSnapshotDto> item, Map<Long, ChangeEntry.ListChange.Item> itemById) {
        if (item.entityRef().entityType() != EntityType.ADVERTISEMENT) return item;
        AdvertisementSnapshotDto snapshot = item.snapshotData();
        if (snapshot == null) return item;

        List<ChangeEntry> merged = mergeChanges(item.changes(), snapshot, item.prevSnapshotData(), itemById, false);
        return item.withChanges(merged);
    }

    // ── Activity tab ─────────────────────────────────────────────────────────────────────────

    private static Set<Long> collectActivityTaxonIds(List<AuditActivityItemDto<AdvertisementSnapshotDto>> items) {
        Set<Long> ids = new HashSet<>();
        for (AuditActivityItemDto<AdvertisementSnapshotDto> item : items) {
            addTaxonIds(ids, item.snapshotData());
            addTaxonIds(ids, item.prevSnapshotData());
        }
        return ids;
    }

    private AuditActivityItemDto<AdvertisementSnapshotDto> mergeActivityItem(
            AuditActivityItemDto<AdvertisementSnapshotDto> item, Map<Long, ChangeEntry.ListChange.Item> itemById) {
        AdvertisementSnapshotDto snapshot = item.snapshotData();
        if (snapshot == null) return item;

        List<ChangeEntry> merged = mergeChanges(item.changes(), snapshot, item.prevSnapshotData(), itemById, true);
        return merged == item.changes() ? item : item.withChanges(merged);
    }

    // ── Shared ───────────────────────────────────────────────────────────────────────────────

    // skipMediaMergeIfUnchanged: Activity skips an unchanged media entry; Timeline always merges it.
    private List<ChangeEntry> mergeChanges(List<ChangeEntry> changes, AdvertisementSnapshotDto snapshot,
                                            AdvertisementSnapshotDto prev, Map<Long, ChangeEntry.ListChange.Item> itemById,
                                            boolean skipMediaMergeIfUnchanged) {
        List<ChangeEntry> resolved = resolveAdKind(
                resolveCity(resolveCategories(changes, snapshot, prev, itemById), snapshot, prev, itemById),
                snapshot, prev);

        Long attachId     = snapshot.attachmentSnapshotId();
        Long prevAttachId = prev != null ? prev.attachmentSnapshotId() : null;
        if (skipMediaMergeIfUnchanged && attachId != null && Objects.equals(attachId, prevAttachId)) {
            return resolved;
        }
        List<ChangeEntry> mediaChanges = mediaChangesFor(attachId);
        List<ChangeEntry> merged = new ArrayList<>(mediaChanges);
        merged.addAll(resolved);
        return merged;
    }

    private List<ChangeEntry> mediaChangesFor(Long attachmentSnapshotId) {
        if (attachmentSnapshotId == null) {
            return List.of(new ChangeEntry.MediaChange(null, uiLabelHook.noMediaPlaceholder()));
        }
        return attachmentMediaService.getChangesBySnapshotId(attachmentSnapshotId);
    }

    private static void addTaxonIds(Set<Long> ids, AdvertisementSnapshotDto snapshot) {
        if (snapshot == null) return;
        ids.addAll(snapshot.categoryIds());
        if (snapshot.cityTaxonId() != null) ids.add(snapshot.cityTaxonId());
    }

    private static List<ChangeEntry> resolveCategories(List<ChangeEntry> changes,
                                                        AdvertisementSnapshotDto snapshot,
                                                        AdvertisementSnapshotDto prev,
                                                        Map<Long, ChangeEntry.ListChange.Item> itemById) {
        if (itemById.isEmpty()) return changes;
        List<Long> currIds = snapshot.categoryIds();
        List<Long> prevIds = prev != null ? prev.categoryIds() : List.of();
        return resolveListField(changes, AdvertisementSnapshotDto.Fields.categoryIds,
                !currIds.isEmpty() || !prevIds.isEmpty(),
                idsToItems(prevIds, itemById), idsToItems(currIds, itemById));
    }

    private static List<ChangeEntry> resolveCity(List<ChangeEntry> changes,
                                                  AdvertisementSnapshotDto snapshot,
                                                  AdvertisementSnapshotDto prev,
                                                  Map<Long, ChangeEntry.ListChange.Item> itemById) {
        if (itemById.isEmpty()) return changes;
        Long currId = snapshot.cityTaxonId();
        Long prevId = prev != null ? prev.cityTaxonId() : null;
        return resolveListField(changes, AdvertisementSnapshotDto.Fields.cityTaxonId,
                currId != null || prevId != null,
                idToItems(prevId, itemById), idToItems(currId, itemById));
    }

    // Replaces the field's change entry with a list change of resolved items; a field with a value but no entry gets one with no previous items, so it is drawn as an unchanged value.
    private static List<ChangeEntry> resolveListField(List<ChangeEntry> changes, String field, boolean hasValue,
                                                       List<ChangeEntry.ListChange.Item> prevItems,
                                                       List<ChangeEntry.ListChange.Item> currItems) {
        ChangeEntry.ListChange resolved = new ChangeEntry.ListChange(field, prevItems, currItems);
        boolean hasEntry = changes.stream().anyMatch(e -> e.touchesField(field));
        if (hasEntry) {
            return changes.stream().map(e -> e.touchesField(field) ? (ChangeEntry) resolved : e).toList();
        }
        if (!hasValue) return changes;
        List<ChangeEntry> withEntry = new ArrayList<>(changes);
        withEntry.add(new ChangeEntry.ListChange(field, List.of(), currItems));
        return withEntry;
    }

    // Relabels an existing adKind entry with its display label (empty for a null kind); never creates an entry.
    private List<ChangeEntry> resolveAdKind(List<ChangeEntry> changes, AdvertisementSnapshotDto snapshot, AdvertisementSnapshotDto prev) {
        boolean hasEntry = changes.stream().anyMatch(e -> e.touchesField(AdvertisementSnapshotDto.Fields.adKind));
        if (!hasEntry) return changes;

        return changes.stream()
                .map(entry -> entry.replaceIfField(AdvertisementSnapshotDto.Fields.adKind,
                        _ -> labelFor(field(prev, AdvertisementSnapshotDto::adKind)), _ -> labelFor(snapshot.adKind())))
                .toList();
    }

    private String labelFor(AdKind kind) {
        return kind == null ? "" : uiLabelHook.labelFor(kind);
    }

    private static List<ChangeEntry.ListChange.Item> idsToItems(List<Long> ids, Map<Long, ChangeEntry.ListChange.Item> itemById) {
        return ids.stream()
                .map(id -> itemById.getOrDefault(id, new ChangeEntry.ListChange.Item(String.valueOf(id), false)))
                .toList();
    }

    private static List<ChangeEntry.ListChange.Item> idToItems(Long id, Map<Long, ChangeEntry.ListChange.Item> itemById) {
        return id == null ? List.of() : idsToItems(List.of(id), itemById);
    }

    private Map<Long, ChangeEntry.ListChange.Item> resolveItems(Set<Long> ids) {
        if (ids.isEmpty()) return Map.of();
        return taxonLookupService.findByIds(ids, currentLocaleService.getCurrentLocale())
                .entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, e -> toItem(e.getValue())));
    }

    private static ChangeEntry.ListChange.Item toItem(TaxonDto taxon) {
        return new ChangeEntry.ListChange.Item(taxon.getName(), taxon.isDeleted());
    }
}
