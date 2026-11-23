package org.ost.integrationtests.level1.feedback;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.ost.feedback.config.FeedbackAutoConfiguration;
import org.ost.feedback.services.FeedbackService;
import org.ost.integrationtests.AbstractPostgresIntegrationTest;
import org.ost.integrationtests.support.OverlappingTransactions;
import org.ost.integrationtests.support.OverlappingTransactions.Outcome;
import org.ost.integrationtests.support.RepositoryTestSupport;
import org.ost.integrationtests.support.TestDataCleaner;
import org.ost.platform.core.model.EntityType;
import org.ost.platform.feedback.dto.FeedbackAggregateDto;
import org.ost.platform.feedback.dto.FeedbackDto;
import org.ost.platform.feedback.dto.FeedbackSaveDto;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;

import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;

/** Two feedback writes of one entity that overlap in time leave an aggregate equal to the stored reviews, and writes of different entities never wait for each other. */
@SpringBootTest(classes = {
        FeedbackAutoConfiguration.class,
        RepositoryTestSupport.class,
        ValidationAutoConfiguration.class
})
class FeedbackAggregateRaceTest extends AbstractPostgresIntegrationTest {

    private static final AtomicLong ENTITY_ID_SEQ = new AtomicLong(500);
    private static final AtomicLong AUTHOR_ID_SEQ = new AtomicLong(50_000);

    @Autowired private FeedbackService feedbackService;
    @Autowired private JdbcClient jdbcClient;
    @Autowired private PlatformTransactionManager transactionManager;

    @BeforeEach
    void cleanDatabase() {
        TestDataCleaner.cleanAll(jdbcClient);
    }

    private static Long newEntityId() {
        return ENTITY_ID_SEQ.incrementAndGet();
    }

    private static Long newAuthorId() {
        return AUTHOR_ID_SEQ.incrementAndGet();
    }

    private FeedbackDto create(Long authorId, Long entityId, int rating) {
        return feedbackService.save(new FeedbackSaveDto(null, EntityType.PROVIDER_PROFILE, entityId, authorId, rating, "Review text.", null), null);
    }

    private Outcome overlap(Runnable first, Runnable second) {
        return OverlappingTransactions.run(transactionManager, jdbcClient, first, second);
    }

    private void assertAggregate(Long entityId, int reviewCount, double avgRating) {
        FeedbackAggregateDto aggregate = feedbackService.getAggregate(EntityType.PROVIDER_PROFILE, entityId);
        assertThat(aggregate.reviewCount()).isEqualTo(reviewCount);
        assertThat(aggregate.avgRating()).isEqualTo(avgRating);
    }

    @Test
    void twoOverlappingCreations_countBothReviews() {
        Long entityId = newEntityId();

        Outcome outcome = overlap(() -> create(newAuthorId(), entityId, 4), () -> create(newAuthorId(), entityId, 2));

        assertThat(outcome.first()).isNull();
        assertThat(outcome.second()).isNull();
        assertAggregate(entityId, 2, 3.0);
    }

    @Test
    void aRatingEditOverlappingACreation_keepsBothChanges() {
        Long entityId = newEntityId();
        FeedbackDto existing = create(newAuthorId(), entityId, 5);

        Outcome outcome = overlap(
                () -> feedbackService.save(new FeedbackSaveDto(existing.id(), EntityType.PROVIDER_PROFILE, entityId, existing.authorId(), 1, "Edited review.", existing.version()), null),
                () -> create(newAuthorId(), entityId, 3));

        assertThat(outcome.first()).isNull();
        assertThat(outcome.second()).isNull();
        assertAggregate(entityId, 2, 2.0);
    }

    @Test
    void aFlagOverlappingACreation_keepsBothChanges() {
        Long entityId = newEntityId();
        FeedbackDto existing = create(newAuthorId(), entityId, 5);

        Outcome outcome = overlap(
                () -> feedbackService.flagFeedback(existing.id(), newAuthorId(), "spam"),
                () -> create(newAuthorId(), entityId, 3));

        assertThat(outcome.first()).isNull();
        assertThat(outcome.second()).isNull();
        assertAggregate(entityId, 1, 3.0);
    }

    @Test
    void aWriteForAnotherEntity_doesNotWaitForTheOpenTransaction() {
        Long firstEntityId = newEntityId();
        Long otherEntityId = newEntityId();

        Outcome outcome = overlap(() -> create(newAuthorId(), firstEntityId, 4), () -> create(newAuthorId(), otherEntityId, 2));

        assertThat(outcome.first()).isNull();
        assertThat(outcome.second()).isNull();
        assertThat(outcome.secondWasBlocked()).isFalse();
        assertAggregate(firstEntityId, 1, 4.0);
        assertAggregate(otherEntityId, 1, 2.0);
    }
}
