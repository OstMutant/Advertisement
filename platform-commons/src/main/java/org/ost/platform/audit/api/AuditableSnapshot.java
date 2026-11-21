package org.ost.platform.audit.api;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import org.ost.platform.advertisement.dto.AdvertisementSnapshotDto;
import org.ost.platform.core.model.ChangeEntry;
import org.ost.platform.core.model.EntityType;
import org.ost.platform.feedback.dto.FeedbackCommentSnapshotDto;
import org.ost.platform.feedback.dto.FeedbackSnapshotDto;
import org.ost.platform.providerprofile.dto.ProviderProfileSnapshotDto;
import org.ost.platform.taxon.dto.TaxonSnapshotDto;
import org.ost.platform.user.dto.SettingsSnapshotDto;
import org.ost.platform.user.dto.UserSnapshotDto;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

/** Audited state of a marketplace entity; diff() yields the changes against the previous snapshot. */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "@type")
@JsonSubTypes({
        @JsonSubTypes.Type(value = AdvertisementSnapshotDto.class, name = "advertisement"),
        @JsonSubTypes.Type(value = UserSnapshotDto.class, name = "user"),
        @JsonSubTypes.Type(value = SettingsSnapshotDto.class, name = "user_settings"),
        @JsonSubTypes.Type(value = TaxonSnapshotDto.class, name = "taxon_state"),
        @JsonSubTypes.Type(value = ProviderProfileSnapshotDto.class, name = "provider_profile"),
        @JsonSubTypes.Type(value = FeedbackSnapshotDto.class, name = "feedback"),
        @JsonSubTypes.Type(value = FeedbackCommentSnapshotDto.class, name = "feedbackComment")
})
public interface AuditableSnapshot {
    EntityType entityType();
    Optional<String> displayName();
    List<ChangeEntry> diff(AuditableSnapshot previous);
    List<ChangeEntry.FieldChange> allFields();
    int schemaVersion();

    /** Returns every field from {@link #allFields()}, not only the ones present in {@code changes} — unchanged fields pass through unmarked. */
    default List<ChangeEntry> expandWithChanges(List<ChangeEntry> changes) {
        return allFields().stream()
                .<ChangeEntry>map(f -> changes.stream().filter(c -> c.touchesField(f.field())).findFirst().orElse(f))
                .toList();
    }

    static <S extends AuditableSnapshot, T> T field(S snapshot, Function<S, T> getter) {
        return snapshot != null ? getter.apply(snapshot) : null;
    }

    static void diffField(List<ChangeEntry> changes, String key, String prev, String curr) {
        if (!Objects.equals(prev, curr)) changes.add(new ChangeEntry.FieldChange(key, prev, curr));
    }

    static void diffField(List<ChangeEntry> changes, String key, Integer prev, int curr) {
        if (prev == null || prev != curr)
            changes.add(new ChangeEntry.FieldChange(key, prev == null ? null : String.valueOf(prev), String.valueOf(curr)));
    }

    static void diffField(List<ChangeEntry> changes, String key, Enum<?> prev, Enum<?> curr) {
        diffField(changes, key, enumName(prev), enumName(curr));
    }

    static String enumName(Enum<?> e) {
        return e == null ? "" : e.name();
    }
}
