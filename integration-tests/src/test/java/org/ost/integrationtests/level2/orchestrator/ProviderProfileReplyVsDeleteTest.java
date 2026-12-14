package org.ost.integrationtests.level2.orchestrator;

import org.junit.jupiter.api.Test;
import org.ost.integrationtests.support.OverlappingTransactions;
import org.ost.integrationtests.support.OverlappingTransactions.Outcome;
import org.ost.orchestrator.services.FeedbackCommentWriteService;
import org.ost.orchestrator.services.FeedbackWriteService;
import org.ost.platform.feedback.dto.FeedbackCommentSaveDto;
import org.ost.platform.providerprofile.model.ProviderKind;
import org.ost.provider.entity.ProviderProfile;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;

import java.util.NoSuchElementException;

import static org.assertj.core.api.Assertions.assertThat;

/** Level 2: a reply written while its provider profile is being deleted is either refused or removed with the profile, never left behind. */
class ProviderProfileReplyVsDeleteTest extends AbstractOrchestratorTransactionTest {

    @Autowired private FeedbackWriteService feedbackWriteService;
    @Autowired private FeedbackCommentWriteService feedbackCommentWriteService;
    @Autowired private PlatformTransactionManager transactionManager;
    @Autowired private JdbcClient jdbcClient;

    /** Identifies a test provider profile with one review: the owner id, profile id, version and the review id. */
    private record ReviewedProfile(Long ownerId, Long id, Long version, Long feedbackId) {
    }

    private ReviewedProfile newReviewedProfile() {
        Long ownerId = newUser("Owner");
        ProviderProfile saved = providerProfileRepository.save(ProviderProfile.builder()
                .actorId(ownerId)
                .kind(ProviderKind.MASTER)
                .about("About")
                .build());
        Long feedbackId = feedbackWriteService.create(newUser("Reviewer"), saved.getId(), 4, "Nice!").id();
        return new ReviewedProfile(ownerId, saved.getId(), saved.getVersion(), feedbackId);
    }

    private void assertNoReplyOrReviewRowsOf(ReviewedProfile profile) {
        assertThat(jdbcClient.sql("SELECT COUNT(*) FROM feedback_comment WHERE feedback_id = :id")
                .param("id", profile.feedbackId())
                .query(Long.class)
                .single()).isZero();
        assertThat(jdbcClient.sql("SELECT COUNT(*) FROM feedback WHERE entity_type = 'PROVIDER_PROFILE' AND entity_id = :id")
                .param("id", profile.id())
                .query(Long.class)
                .single()).isZero();
    }

    @Test
    void replyCreatedFirst_isRemovedWhenTheDeleteCommits() {
        ReviewedProfile profile = newReviewedProfile();

        Outcome outcome = OverlappingTransactions.run(transactionManager, jdbcClient,
                () -> feedbackCommentWriteService.saveComment(new FeedbackCommentSaveDto(null, profile.feedbackId(), profile.ownerId(), "Thanks", null)),
                () -> providerProfileSaveService.delete(profile.id(), profile.ownerId(), profile.version()));

        assertThat(outcome.first()).isNull();
        assertThat(outcome.second()).isNull();
        assertThat(outcome.secondWasBlocked()).isTrue();
        assertThat(providerProfileSaveService.findById(profile.id())).isEmpty();
        assertNoReplyOrReviewRowsOf(profile);
    }

    @Test
    void deleteCommittedFirst_refusesTheReply() {
        ReviewedProfile profile = newReviewedProfile();

        Outcome outcome = OverlappingTransactions.run(transactionManager, jdbcClient,
                () -> providerProfileSaveService.delete(profile.id(), profile.ownerId(), profile.version()),
                () -> feedbackCommentWriteService.saveComment(new FeedbackCommentSaveDto(null, profile.feedbackId(), profile.ownerId(), "Thanks", null)));

        assertThat(outcome.first()).isNull();
        assertThat(outcome.second()).isInstanceOf(NoSuchElementException.class);
        assertThat(outcome.secondWasBlocked()).isTrue();
        assertThat(providerProfileSaveService.findById(profile.id())).isEmpty();
        assertNoReplyOrReviewRowsOf(profile);
    }
}
