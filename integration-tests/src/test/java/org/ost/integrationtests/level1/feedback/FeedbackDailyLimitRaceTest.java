package org.ost.integrationtests.level1.feedback;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.ost.counter.config.CounterAutoConfiguration;
import org.ost.feedback.config.FeedbackAutoConfiguration;
import org.ost.feedback.services.FeedbackService;
import org.ost.integrationtests.AbstractPostgresIntegrationTest;
import org.ost.integrationtests.support.OverlappingTransactions;
import org.ost.integrationtests.support.OverlappingTransactions.Outcome;
import org.ost.integrationtests.support.RepositoryTestSupport;
import org.ost.integrationtests.support.TestDataCleaner;
import org.ost.platform.core.TooManyAttemptsException;
import org.ost.platform.core.model.EntityType;
import org.ost.platform.feedback.dto.FeedbackCommentSaveDto;
import org.ost.platform.feedback.dto.FeedbackDto;
import org.ost.platform.feedback.dto.FeedbackSaveDto;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;

import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** With the database counter the daily review and reply limits hold when two writes of one author overlap, and a refused write is not counted. */
@SpringBootTest(classes = {
        CounterAutoConfiguration.class,
        FeedbackAutoConfiguration.class,
        RepositoryTestSupport.class,
        ValidationAutoConfiguration.class
}, properties = "marketplace.rate-limit.shared=true")
class FeedbackDailyLimitRaceTest extends AbstractPostgresIntegrationTest {

    private static final int DAILY_REVIEWS = 10;
    private static final int DAILY_REPLIES = 30;
    private static final AtomicLong ENTITY_ID_SEQ = new AtomicLong(900_000);
    private static final AtomicLong AUTHOR_ID_SEQ = new AtomicLong(900_000);

    @Autowired private FeedbackService feedbackService;
    @Autowired private JdbcClient jdbcClient;
    @Autowired private PlatformTransactionManager transactionManager;

    @BeforeEach
    void cleanDatabase() {
        TestDataCleaner.cleanAll(jdbcClient);
    }

    private FeedbackDto review(Long authorId, Long entityId) {
        return feedbackService.save(new FeedbackSaveDto(null, EntityType.PROVIDER_PROFILE, entityId, authorId, 5, "Review text.", null), null);
    }

    private void reply(Long authorId) {
        Long feedbackId = review(AUTHOR_ID_SEQ.incrementAndGet(), ENTITY_ID_SEQ.incrementAndGet()).id();
        feedbackService.saveComment(new FeedbackCommentSaveDto(null, feedbackId, authorId, "Reply text.", null), null);
    }

    private long rowsOf(String table, Long authorId) {
        return jdbcClient.sql("SELECT count(*) FROM " + table + " WHERE author_id = :authorId")
                .param("authorId", authorId).query(Long.class).single();
    }

    @Test
    void twoOverlappingReviews_forTheLastFreePlace_saveOnlyOne() {
        Long authorId = AUTHOR_ID_SEQ.incrementAndGet();
        for (int i = 1; i < DAILY_REVIEWS; i++) {
            review(authorId, ENTITY_ID_SEQ.incrementAndGet());
        }

        Outcome outcome = OverlappingTransactions.run(transactionManager, jdbcClient,
                () -> review(authorId, ENTITY_ID_SEQ.incrementAndGet()),
                () -> review(authorId, ENTITY_ID_SEQ.incrementAndGet()));

        assertThat(outcome.first()).isNull();
        assertThat(outcome.second()).isInstanceOf(TooManyAttemptsException.class);
        assertThat(outcome.secondWasBlocked()).isTrue();
        assertThat(rowsOf("feedback", authorId)).isEqualTo(DAILY_REVIEWS);
    }

    @Test
    void twoOverlappingReplies_forTheLastFreePlace_saveOnlyOne() {
        Long authorId = AUTHOR_ID_SEQ.incrementAndGet();
        for (int i = 1; i < DAILY_REPLIES; i++) {
            reply(authorId);
        }

        Outcome outcome = OverlappingTransactions.run(transactionManager, jdbcClient, () -> reply(authorId), () -> reply(authorId));

        assertThat(outcome.first()).isNull();
        assertThat(outcome.second()).isInstanceOf(TooManyAttemptsException.class);
        assertThat(outcome.secondWasBlocked()).isTrue();
        assertThat(rowsOf("feedback_comment", authorId)).isEqualTo(DAILY_REPLIES);
    }

    @Test
    void aRefusedSecondReviewOfOneEntity_doesNotUseUpTheLimit() {
        Long authorId = AUTHOR_ID_SEQ.incrementAndGet();
        Long reviewed = ENTITY_ID_SEQ.incrementAndGet();
        review(authorId, reviewed);

        for (int i = 0; i < DAILY_REVIEWS; i++) {
            assertThatThrownBy(() -> review(authorId, reviewed)).isInstanceOf(DuplicateKeyException.class);
        }

        assertThatCode(() -> review(authorId, ENTITY_ID_SEQ.incrementAndGet())).doesNotThrowAnyException();
    }
}
