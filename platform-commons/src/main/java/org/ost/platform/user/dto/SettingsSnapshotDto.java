package org.ost.platform.user.dto;

import com.fasterxml.jackson.annotation.JsonTypeName;
import lombok.experimental.FieldNameConstants;
import org.ost.platform.audit.api.AuditableSnapshot;
import org.ost.platform.core.model.ChangeEntry;
import org.ost.platform.core.model.EntityType;
import org.ost.platform.user.model.PageSizeLimits;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.ost.platform.audit.api.AuditableSnapshot.diffField;
import static org.ost.platform.audit.api.AuditableSnapshot.field;
import static org.ost.platform.core.model.ChangeEntry.FieldChange;

/** Audit snapshot for user settings, capturing changes to all page-size preferences. */
@JsonTypeName("user_settings")
@FieldNameConstants
public record SettingsSnapshotDto(
        int adsPageSize,
        int usersPageSize,
        int timelinePageSize,
        int providerProfilesPageSize,
        int feedbackPageSize,
        int moderationPageSize,
        int taxonPageSize,
        int schemaVersion
) implements AuditableSnapshot {

    public static final int SCHEMA_VERSION = 1;

    public SettingsSnapshotDto(int adsPageSize, int usersPageSize, int timelinePageSize, int providerProfilesPageSize, int feedbackPageSize, int moderationPageSize,
                               int taxonPageSize) {
        this(adsPageSize, usersPageSize, timelinePageSize, providerProfilesPageSize, feedbackPageSize, moderationPageSize, taxonPageSize, SCHEMA_VERSION);
    }

    // A snapshot recorded before a setting existed reads it as 0.
    public SettingsSnapshotDto {
        timelinePageSize         = orDefault(timelinePageSize);
        providerProfilesPageSize = orDefault(providerProfilesPageSize);
        feedbackPageSize         = orDefault(feedbackPageSize);
        moderationPageSize       = orDefault(moderationPageSize);
        taxonPageSize            = orDefault(taxonPageSize);
    }

    private static int orDefault(int pageSize) {
        return pageSize == 0 ? PageSizeLimits.DEFAULT_PAGE_SIZE : pageSize;
    }

    @Override
    public EntityType entityType() { return EntityType.USER_SETTINGS; }

    @Override
    public Optional<String> displayName() { return Optional.empty(); }

    @Override
    public List<ChangeEntry> diff(AuditableSnapshot previous) {
        SettingsSnapshotDto prev = previous instanceof SettingsSnapshotDto p ? p : null;
        List<ChangeEntry> changes = new ArrayList<>();
        diffField(changes, Fields.adsPageSize,              field(prev, SettingsSnapshotDto::adsPageSize),              adsPageSize());
        diffField(changes, Fields.usersPageSize,            field(prev, SettingsSnapshotDto::usersPageSize),            usersPageSize());
        diffField(changes, Fields.timelinePageSize,         field(prev, SettingsSnapshotDto::timelinePageSize),         timelinePageSize());
        diffField(changes, Fields.providerProfilesPageSize, field(prev, SettingsSnapshotDto::providerProfilesPageSize), providerProfilesPageSize());
        diffField(changes, Fields.feedbackPageSize,         field(prev, SettingsSnapshotDto::feedbackPageSize),         feedbackPageSize());
        diffField(changes, Fields.moderationPageSize,       field(prev, SettingsSnapshotDto::moderationPageSize),       moderationPageSize());
        diffField(changes, Fields.taxonPageSize,            field(prev, SettingsSnapshotDto::taxonPageSize),            taxonPageSize());
        return changes;
    }

    @Override
    public List<FieldChange> allFields() {
        return List.of(
                new FieldChange(Fields.adsPageSize,              null, String.valueOf(adsPageSize())),
                new FieldChange(Fields.usersPageSize,            null, String.valueOf(usersPageSize())),
                new FieldChange(Fields.timelinePageSize,         null, String.valueOf(timelinePageSize())),
                new FieldChange(Fields.providerProfilesPageSize, null, String.valueOf(providerProfilesPageSize())),
                new FieldChange(Fields.feedbackPageSize,         null, String.valueOf(feedbackPageSize())),
                new FieldChange(Fields.moderationPageSize,       null, String.valueOf(moderationPageSize())),
                new FieldChange(Fields.taxonPageSize,            null, String.valueOf(taxonPageSize())));
    }
}
