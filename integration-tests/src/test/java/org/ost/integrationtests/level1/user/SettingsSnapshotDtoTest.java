package org.ost.integrationtests.level1.user;

import org.junit.jupiter.api.Test;
import org.ost.platform.core.model.ChangeEntry;
import org.ost.platform.core.model.ChangeEntry.FieldChange;
import org.ost.platform.user.dto.SettingsSnapshotDto;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Plain unit test (no Spring context, no DB) — {@link SettingsSnapshotDto#diff} and {@code allFields} are pure field comparisons. */
class SettingsSnapshotDtoTest {

    @Test
    void diff_noPrevious_returnsChangesForAllFields() {
        SettingsSnapshotDto current = new SettingsSnapshotDto(10, 20, 30, 40, 50, 60, 20);

        List<ChangeEntry> changes = current.diff(null);

        assertThat(changes).containsExactlyInAnyOrder(
                new FieldChange(SettingsSnapshotDto.Fields.adsPageSize, null, "10"),
                new FieldChange(SettingsSnapshotDto.Fields.usersPageSize, null, "20"),
                new FieldChange(SettingsSnapshotDto.Fields.timelinePageSize, null, "30"),
                new FieldChange(SettingsSnapshotDto.Fields.providerProfilesPageSize, null, "40"),
                new FieldChange(SettingsSnapshotDto.Fields.feedbackPageSize, null, "50"),
                new FieldChange(SettingsSnapshotDto.Fields.moderationPageSize, null, "60"),
                new FieldChange(SettingsSnapshotDto.Fields.taxonPageSize, null, "20"));
    }

    @Test
    void diff_identicalSnapshots_returnsNoChanges() {
        SettingsSnapshotDto previous = new SettingsSnapshotDto(10, 20, 30, 40, 50, 60, 20);
        SettingsSnapshotDto current = new SettingsSnapshotDto(10, 20, 30, 40, 50, 60, 20);

        List<ChangeEntry> changes = current.diff(previous);

        assertThat(changes).isEmpty();
    }

    @Test
    void diff_adsPageSizeChanged_returnsSingleFieldChange() {
        SettingsSnapshotDto previous = new SettingsSnapshotDto(10, 20, 30, 40, 50, 60, 20);
        SettingsSnapshotDto current = new SettingsSnapshotDto(15, 20, 30, 40, 50, 60, 20);

        List<ChangeEntry> changes = current.diff(previous);

        assertThat(changes).containsExactly(
                new FieldChange(SettingsSnapshotDto.Fields.adsPageSize, "10", "15"));
    }

    @Test
    void diff_usersPageSizeChanged_returnsSingleFieldChange() {
        SettingsSnapshotDto previous = new SettingsSnapshotDto(10, 20, 30, 40, 50, 60, 20);
        SettingsSnapshotDto current = new SettingsSnapshotDto(10, 25, 30, 40, 50, 60, 20);

        List<ChangeEntry> changes = current.diff(previous);

        assertThat(changes).containsExactly(
                new FieldChange(SettingsSnapshotDto.Fields.usersPageSize, "20", "25"));
    }

    @Test
    void diff_timelinePageSizeChanged_returnsSingleFieldChange() {
        SettingsSnapshotDto previous = new SettingsSnapshotDto(10, 20, 30, 40, 50, 60, 20);
        SettingsSnapshotDto current = new SettingsSnapshotDto(10, 20, 35, 40, 50, 60, 20);

        List<ChangeEntry> changes = current.diff(previous);

        assertThat(changes).containsExactly(
                new FieldChange(SettingsSnapshotDto.Fields.timelinePageSize, "30", "35"));
    }

    @Test
    void diff_providerProfilesPageSizeChanged_returnsSingleFieldChange() {
        SettingsSnapshotDto previous = new SettingsSnapshotDto(10, 20, 30, 40, 50, 60, 20);
        SettingsSnapshotDto current = new SettingsSnapshotDto(10, 20, 30, 45, 50, 60, 20);

        List<ChangeEntry> changes = current.diff(previous);

        assertThat(changes).containsExactly(
                new FieldChange(SettingsSnapshotDto.Fields.providerProfilesPageSize, "40", "45"));
    }

    @Test
    void diff_feedbackPageSizeChanged_returnsSingleFieldChange() {
        SettingsSnapshotDto previous = new SettingsSnapshotDto(10, 20, 30, 40, 50, 60, 20);
        SettingsSnapshotDto current = new SettingsSnapshotDto(10, 20, 30, 40, 55, 60, 20);

        List<ChangeEntry> changes = current.diff(previous);

        assertThat(changes).containsExactly(
                new FieldChange(SettingsSnapshotDto.Fields.feedbackPageSize, "50", "55"));
    }

    @Test
    void diff_moderationPageSizeChanged_returnsSingleFieldChange() {
        SettingsSnapshotDto previous = new SettingsSnapshotDto(10, 20, 30, 40, 50, 60, 20);
        SettingsSnapshotDto current = new SettingsSnapshotDto(10, 20, 30, 40, 50, 65, 20);

        List<ChangeEntry> changes = current.diff(previous);

        assertThat(changes).containsExactly(
                new FieldChange(SettingsSnapshotDto.Fields.moderationPageSize, "60", "65"));
    }

    @Test
    void diff_allFieldsChanged_returnsAllChangedFields() {
        SettingsSnapshotDto previous = new SettingsSnapshotDto(10, 20, 30, 40, 50, 60, 20);
        SettingsSnapshotDto current = new SettingsSnapshotDto(11, 21, 31, 41, 51, 61, 20);

        List<ChangeEntry> changes = current.diff(previous);

        assertThat(changes).containsExactlyInAnyOrder(
                new FieldChange(SettingsSnapshotDto.Fields.adsPageSize, "10", "11"),
                new FieldChange(SettingsSnapshotDto.Fields.usersPageSize, "20", "21"),
                new FieldChange(SettingsSnapshotDto.Fields.timelinePageSize, "30", "31"),
                new FieldChange(SettingsSnapshotDto.Fields.providerProfilesPageSize, "40", "41"),
                new FieldChange(SettingsSnapshotDto.Fields.feedbackPageSize, "50", "51"),
                new FieldChange(SettingsSnapshotDto.Fields.moderationPageSize, "60", "61"));
    }

    @Test
    void allFields_returnsEveryFieldWithNullOldValue() {
        SettingsSnapshotDto current = new SettingsSnapshotDto(10, 20, 30, 40, 50, 60, 20);

        List<FieldChange> fields = current.allFields();

        assertThat(fields).containsExactlyInAnyOrder(
                new FieldChange(SettingsSnapshotDto.Fields.adsPageSize, null, "10"),
                new FieldChange(SettingsSnapshotDto.Fields.usersPageSize, null, "20"),
                new FieldChange(SettingsSnapshotDto.Fields.timelinePageSize, null, "30"),
                new FieldChange(SettingsSnapshotDto.Fields.providerProfilesPageSize, null, "40"),
                new FieldChange(SettingsSnapshotDto.Fields.feedbackPageSize, null, "50"),
                new FieldChange(SettingsSnapshotDto.Fields.moderationPageSize, null, "60"),
                new FieldChange(SettingsSnapshotDto.Fields.taxonPageSize, null, "20"));
    }
}
