package org.ost.integrationtests.level2.orchestrator;

import org.junit.jupiter.api.Test;
import org.ost.integrationtests.support.OverlappingTransactions;
import org.ost.integrationtests.support.OverlappingTransactions.Outcome;
import org.ost.orchestrator.services.FeedbackWriteService;
import org.ost.platform.providerprofile.model.ProviderKind;
import org.ost.provider.entity.ProviderProfile;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;

import java.util.NoSuchElementException;

import static org.assertj.core.api.Assertions.assertThat;

/** Level 2: a review written while its provider profile is being deleted is either refused or removed with the profile, never left behind. */
class ProviderProfileFeedbackCreateVsDeleteTest extends AbstractOrchestratorTransactionTest {

    @Autowired private FeedbackWriteService feedbackWriteService;
    @Autowired private PlatformTransactionManager transactionManager;
    @Autowired private JdbcClient jdbcClient;

    /** Identifies a test provider profile by its owner id, profile id and version. */
    private record Profile(Long ownerId, Long id, Long version) {
    }

    private Profile newProfile() {
        Long ownerId = newUser("Owner");
        ProviderProfile saved = providerProfileRepository.save(ProviderProfile.builder()
                .actorId(ownerId)
                .kind(ProviderKind.MASTER)
                .about("About")
                .build());
        return new Profile(ownerId, saved.getId(), saved.getVersion());
    }

    private void assertNoFeedbackRowsOf(Long profileId) {
        assertThat(jdbcClient.sql("SELECT COUNT(*) FROM feedback WHERE entity_type = 'PROVIDER_PROFILE' AND entity_id = :id")
                .param("id", profileId)
                .query(Long.class)
                .single()).isZero();
        assertThat(jdbcClient.sql("SELECT COUNT(*) FROM feedback_aggregate WHERE entity_type = 'PROVIDER_PROFILE' AND entity_id = :id")
                .param("id", profileId)
                .query(Long.class)
                .single()).isZero();
    }

    @Test
    void reviewCreatedFirst_isRemovedWhenTheDeleteCommits() {
        Profile profile = newProfile();
        Long reviewerId = newUser("Reviewer");

        Outcome outcome = OverlappingTransactions.run(transactionManager, jdbcClient,
                () -> feedbackWriteService.create(reviewerId, profile.id(), 4, "Nice!"),
                () -> providerProfileSaveService.delete(profile.id(), profile.ownerId(), profile.version()));

        assertThat(outcome.first()).isNull();
        assertThat(outcome.second()).isNull();
        assertThat(outcome.secondWasBlocked()).isTrue();
        assertThat(providerProfileSaveService.findById(profile.id())).isEmpty();
        assertNoFeedbackRowsOf(profile.id());
    }

    @Test
    void deleteCommittedFirst_refusesTheReview() {
        Profile profile = newProfile();
        Long reviewerId = newUser("Reviewer");

        Outcome outcome = OverlappingTransactions.run(transactionManager, jdbcClient,
                () -> providerProfileSaveService.delete(profile.id(), profile.ownerId(), profile.version()),
                () -> feedbackWriteService.create(reviewerId, profile.id(), 4, "Nice!"));

        assertThat(outcome.first()).isNull();
        assertThat(outcome.second()).isInstanceOf(NoSuchElementException.class);
        assertThat(outcome.secondWasBlocked()).isTrue();
        assertThat(providerProfileSaveService.findById(profile.id())).isEmpty();
        assertNoFeedbackRowsOf(profile.id());
    }
}
