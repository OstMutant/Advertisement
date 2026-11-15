package org.ost.marketplace.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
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

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Proves that JacksonConfig registers every AuditableSnapshot implementor so its serialized form reads back as the same type. */
class JacksonConfigTest {

    private ObjectMapper mapper;

    @BeforeEach
    void registerSubtypes() throws Exception {
        mapper = new ObjectMapper();
        new JacksonConfig(mapper).registerAuditSnapshotSubtypes();
    }

    private void assertRoundTrip(AuditableSnapshot sample) throws Exception {
        String json = mapper.writerFor(AuditableSnapshot.class).writeValueAsString(sample);
        AuditableSnapshot read = mapper.readValue(json, AuditableSnapshot.class);
        assertThat(read).isNotNull().isInstanceOf(sample.getClass());
    }

    @Test
    void advertisementSnapshot_roundTripsAsItsOwnType() throws Exception {
        assertRoundTrip(new AdvertisementSnapshotDto("t", "d", AdKind.OFFER, List.of(2L, 1L), 3L, 4L));
    }

    @Test
    void userSnapshot_roundTripsAsItsOwnType() throws Exception {
        assertRoundTrip(new UserSnapshotDto("n", "e@x.com", "USER"));
    }

    @Test
    void settingsSnapshot_roundTripsAsItsOwnType() throws Exception {
        assertRoundTrip(new SettingsSnapshotDto(10, 20, 30, 40, 50, 60));
    }

    @Test
    void taxonSnapshot_roundTripsAsItsOwnType() throws Exception {
        assertRoundTrip(new TaxonSnapshotDto("nEn", "dEn", "nUk", "dUk"));
    }

    @Test
    void providerProfileSnapshot_roundTripsAsItsOwnType() throws Exception {
        assertRoundTrip(new ProviderProfileSnapshotDto(ProviderKind.MASTER, "about", List.of(1L), 2L, "1", "t", "v"));
    }

    @Test
    void feedbackSnapshot_roundTripsAsItsOwnType() throws Exception {
        assertRoundTrip(new FeedbackSnapshotDto(FeedbackModerationStatus.HIDDEN, "x"));
    }

    @Test
    void feedbackCommentSnapshot_roundTripsAsItsOwnType() throws Exception {
        assertRoundTrip(new FeedbackCommentSnapshotDto(FeedbackModerationStatus.HIDDEN, "x"));
    }

    @Test
    void feedbackLiteralJson_resolvesTheFeedbackSubtypeName() throws Exception {
        AuditableSnapshot read = mapper.readValue(
                "{\"@type\":\"feedback\",\"moderationStatus\":\"HIDDEN\",\"moderationReason\":\"x\",\"schemaVersion\":1}",
                AuditableSnapshot.class);
        assertThat(read).isEqualTo(new FeedbackSnapshotDto(FeedbackModerationStatus.HIDDEN, "x"));
    }
}
