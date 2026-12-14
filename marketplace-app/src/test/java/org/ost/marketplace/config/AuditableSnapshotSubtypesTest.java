package org.ost.marketplace.config;

import org.junit.jupiter.api.Test;
import org.ost.platform.advertisement.dto.AdvertisementSnapshotDto;
import org.ost.platform.advertisement.model.AdKind;
import org.ost.platform.audit.api.AuditableSnapshot;
import org.ost.platform.feedback.dto.FeedbackCommentSnapshotDto;
import org.ost.platform.feedback.dto.FeedbackSnapshotDto;
import org.ost.platform.feedback.model.FeedbackModerationStatus;
import org.ost.platform.providerprofile.dto.ProviderProfileSnapshotDto;
import org.ost.platform.providerprofile.model.ProviderKind;
import org.ost.platform.taxon.dto.TaxonSnapshotDto;
import org.ost.platform.user.dto.SettingsSnapshotDto;
import org.ost.platform.user.dto.UserSnapshotDto;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Each AuditableSnapshot sample serializes and reads back as its own type; a new implementor needs its sample added here. */
class AuditableSnapshotSubtypesTest {

    private final ObjectMapper mapper = JsonMapper.builder().build();

    private void assertRoundTrip(AuditableSnapshot sample) {
        String json = mapper.writerFor(AuditableSnapshot.class).writeValueAsString(sample);
        AuditableSnapshot read = mapper.readValue(json, AuditableSnapshot.class);
        assertThat(read).isNotNull().isInstanceOf(sample.getClass());
    }

    @Test
    void advertisementSnapshot_roundTripsAsItsOwnType() {
        assertRoundTrip(new AdvertisementSnapshotDto("t", "d", AdKind.OFFER, List.of(2L, 1L), 3L, 4L));
    }

    @Test
    void userSnapshot_roundTripsAsItsOwnType() {
        assertRoundTrip(new UserSnapshotDto("n", "e@x.com", "USER"));
    }

    @Test
    void settingsSnapshot_roundTripsAsItsOwnType() {
        assertRoundTrip(new SettingsSnapshotDto(10, 20, 30, 40, 50, 60, 20));
    }

    @Test
    void settingsSnapshotWithoutLaterSettings_readsTheirDefaults() {
        ObjectMapper lenient = JsonMapper.builder().disable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES).build();
        AuditableSnapshot read = lenient.readValue(
                "{\"@type\":\"user_settings\",\"adsPageSize\":10,\"usersPageSize\":15,\"schemaVersion\":1}",
                AuditableSnapshot.class);
        assertThat(read).isEqualTo(new SettingsSnapshotDto(10, 15, 20, 20, 20, 20, 20));
    }

    @Test
    void taxonSnapshot_roundTripsAsItsOwnType() {
        assertRoundTrip(new TaxonSnapshotDto("nEn", "dEn", "nUk", "dUk"));
    }

    @Test
    void providerProfileSnapshot_roundTripsAsItsOwnType() {
        assertRoundTrip(new ProviderProfileSnapshotDto(ProviderKind.MASTER, "about", List.of(1L), 2L, "1", "t", "v"));
    }

    @Test
    void feedbackSnapshot_roundTripsAsItsOwnType() {
        assertRoundTrip(new FeedbackSnapshotDto(FeedbackModerationStatus.HIDDEN, "x"));
    }

    @Test
    void feedbackCommentSnapshot_roundTripsAsItsOwnType() {
        assertRoundTrip(new FeedbackCommentSnapshotDto(FeedbackModerationStatus.HIDDEN, "x"));
    }

    @Test
    void feedbackLiteralJson_resolvesTheFeedbackSubtypeName() {
        AuditableSnapshot read = mapper.readValue(
                "{\"@type\":\"feedback\",\"moderationStatus\":\"HIDDEN\",\"moderationReason\":\"x\",\"schemaVersion\":1}",
                AuditableSnapshot.class);
        assertThat(read).isEqualTo(new FeedbackSnapshotDto(FeedbackModerationStatus.HIDDEN, "x"));
    }
}
