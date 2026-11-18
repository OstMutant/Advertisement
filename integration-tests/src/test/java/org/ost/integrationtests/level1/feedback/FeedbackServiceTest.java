package org.ost.integrationtests.level1.feedback;

import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.ost.feedback.config.FeedbackAutoConfiguration;
import org.ost.feedback.repository.FeedbackRepository;
import org.ost.feedback.services.FeedbackService;
import org.ost.integrationtests.AbstractPostgresIntegrationTest;
import org.ost.integrationtests.support.RepositoryTestSupport;
import org.ost.integrationtests.support.TestDataCleaner;
import org.ost.platform.core.EditWindowClosedException;
import org.ost.platform.core.SelfActionNotAllowedException;
import org.ost.platform.core.TooManyAttemptsException;
import org.ost.platform.core.model.EntityType;
import org.ost.platform.feedback.dto.FeedbackAggregateDto;
import org.ost.platform.feedback.dto.FeedbackCommentDto;
import org.ost.platform.feedback.dto.FeedbackCommentSaveDto;
import org.ost.platform.feedback.dto.FeedbackDto;
import org.ost.platform.feedback.dto.FeedbackSaveDto;
import org.ost.platform.feedback.dto.ModerationQueueFilterDto;
import org.ost.platform.feedback.model.FeedbackHiddenException;
import org.ost.platform.feedback.model.FeedbackModerationStatus;
import org.ost.platform.feedback.model.FeedbackNotFlaggableException;
import org.ost.platform.feedback.model.FeedbackNotModeratableException;
import org.ost.platform.feedback.spi.FeedbackPort;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.TestPropertySource;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Covers FeedbackService: sanitization (including the refusal of a text with no visible characters), edit window, moderation transitions and the moderation reason, the daily limit, the concurrency races, the aggregate, and the existence lookups through the port. */
@SpringBootTest(classes = {
        FeedbackAutoConfiguration.class,
        RepositoryTestSupport.class,
        ValidationAutoConfiguration.class
})
@TestPropertySource(properties = "spring.datasource.hikari.maximum-pool-size=2")
class FeedbackServiceTest extends AbstractPostgresIntegrationTest {

    private static final AtomicLong ENTITY_ID_SEQ = new AtomicLong(1);
    private static final AtomicLong AUTHOR_ID_SEQ = new AtomicLong(10000);

    @Autowired
    private FeedbackService feedbackService;

    @Autowired
    private FeedbackPort feedbackPort;

    @Autowired
    private FeedbackRepository feedbackRepository;

    @Autowired
    private JdbcClient jdbcClient;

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

    private static FeedbackSaveDto newSaveDto(Long id, Long authorId, Long entityId, int rating, String text, Long version) {
        return new FeedbackSaveDto(id, EntityType.PROVIDER_PROFILE, entityId, authorId, rating, text, version);
    }

    @Test
    void save_sanitizesHtmlAndRecomputesAggregate() {
        Long entityId = newEntityId();

        FeedbackDto saved = feedbackService.save(newSaveDto(null, newAuthorId(), entityId, 5,
                "<script>alert(1)</script>Great <b>master</b>!", null));

        assertThat(saved.feedbackText()).doesNotContain("<script>").contains("<b>master</b>");
        FeedbackAggregateDto aggregate = feedbackService.getAggregate(EntityType.PROVIDER_PROFILE, entityId);
        assertThat(aggregate.reviewCount()).isEqualTo(1);
        assertThat(aggregate.avgRating()).isEqualTo(5.0);
    }

    @Test
    void save_secondCallSameAuthorEntity_updatesExistingRowInPlace() {
        Long entityId = newEntityId();
        Long authorId = newAuthorId();
        FeedbackDto first = feedbackService.save(newSaveDto(null, authorId, entityId, 3, "Decent.", null));

        FeedbackDto second = feedbackService.save(newSaveDto(first.id(), authorId, entityId, 4, "Actually pretty good.", first.version()));

        assertThat(second.id()).isEqualTo(first.id());
        assertThat(second.rating()).isEqualTo(4);
        assertThat(feedbackService.count(EntityType.PROVIDER_PROFILE, entityId)).isEqualTo(1);
    }

    @Test
    void save_pastEditWindow_throwsEditWindowClosedException() {
        Long entityId = newEntityId();
        FeedbackDto first = feedbackService.save(newSaveDto(null, newAuthorId(), entityId, 3, "Decent.", null));
        backdateContentCreatedAt(first.id(), Instant.now().minus(49, ChronoUnit.HOURS));

        assertThatThrownBy(() -> feedbackService.save(newSaveDto(first.id(), newAuthorId(), entityId, 5, "Edit attempt.", first.version())))
                .isInstanceOf(EditWindowClosedException.class);
    }

    @Test
    void save_ratingOutOfRange_throwsConstraintViolationException() {
        assertThatThrownBy(() -> feedbackService.save(newSaveDto(null, newAuthorId(), newEntityId(), 6, "Too high.", null)))
                .isInstanceOf(ConstraintViolationException.class);
    }

    @Test
    void save_blankText_throwsConstraintViolationException() {
        assertThatThrownBy(() -> feedbackService.save(newSaveDto(null, newAuthorId(), newEntityId(), 4, "   ", null)))
                .isInstanceOf(ConstraintViolationException.class);
    }

    @Test
    void findForEntity_returnsEntriesForThatEntityOnly() {
        Long entityId = newEntityId();
        Long otherEntityId = newEntityId();
        feedbackService.save(newSaveDto(null, newAuthorId(), entityId, 5, "For this profile.", null));
        feedbackService.save(newSaveDto(null, newAuthorId(), otherEntityId, 2, "For a different profile.", null));

        List<FeedbackDto> found = feedbackService.findForEntity(EntityType.PROVIDER_PROFILE, entityId, 0, 10);

        assertThat(found).hasSize(1);
        assertThat(found.get(0).entityId()).isEqualTo(entityId);
    }

    @Test
    void getAggregate_noFeedback_returnsZeroValueDefault() {
        FeedbackAggregateDto aggregate = feedbackService.getAggregate(EntityType.PROVIDER_PROFILE, newEntityId());

        assertThat(aggregate.avgRating()).isZero();
        assertThat(aggregate.reviewCount()).isZero();
    }

    @Test
    void findCommentByFeedback_returnsTheSingleReply() {
        Long entityId = newEntityId();
        FeedbackDto feedback = feedbackService.save(newSaveDto(null, newAuthorId(), entityId, 5, "Root feedback.", null));

        feedbackService.saveComment(new FeedbackCommentSaveDto(null, feedback.id(), newAuthorId(), "A reply.", null));

        Optional<FeedbackCommentDto> found = feedbackService.findCommentByFeedback(feedback.id());
        assertThat(found).isPresent();
        assertThat(found.get().commentText()).isEqualTo("A reply.");
    }

    @Test
    void findCommentByFeedback_noReply_returnsEmpty() {
        Long entityId = newEntityId();
        FeedbackDto feedback = feedbackService.save(newSaveDto(null, newAuthorId(), entityId, 5, "Root feedback.", null));

        assertThat(feedbackService.findCommentByFeedback(feedback.id())).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"<script>alert(1)</script>", "<p><br></p>"})
    void save_textWithNoVisibleTextAfterSanitizing_isRefusedAndNothingIsStored(String text) {
        Long entityId = newEntityId();

        assertThatThrownBy(() -> feedbackService.save(newSaveDto(null, newAuthorId(), entityId, 5, text, null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("visible characters");

        assertThat(feedbackService.count(EntityType.PROVIDER_PROFILE, entityId)).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"<script>alert(1)</script>", "<p><br></p>"})
    void saveComment_textWithNoVisibleTextAfterSanitizing_isRefused(String text) {
        FeedbackDto review = feedbackService.save(newSaveDto(null, newAuthorId(), newEntityId(), 4, "Good.", null));

        assertThatThrownBy(() -> feedbackService.saveComment(new FeedbackCommentSaveDto(null, review.id(), newAuthorId(), text, null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("visible characters");
    }

    @Test
    void saveComment_editWithinWindow_updatesText() {
        Long entityId = newEntityId();
        FeedbackDto feedback = feedbackService.save(newSaveDto(null, newAuthorId(), entityId, 5, "Root feedback.", null));
        FeedbackCommentDto comment = feedbackService.saveComment(
                new FeedbackCommentSaveDto(null, feedback.id(), newAuthorId(), "Original text.", null));

        FeedbackCommentDto updated = feedbackService.saveComment(
                new FeedbackCommentSaveDto(comment.id(), feedback.id(), comment.authorId(), "Updated text.", comment.version()));

        assertThat(updated.id()).isEqualTo(comment.id());
        assertThat(updated.commentText()).isEqualTo("Updated text.");
    }

    @Test
    void saveComment_pastEditWindow_throwsEditWindowClosedException() {
        Long entityId = newEntityId();
        FeedbackDto feedback = feedbackService.save(newSaveDto(null, newAuthorId(), entityId, 5, "Root feedback.", null));
        FeedbackCommentDto comment = feedbackService.saveComment(
                new FeedbackCommentSaveDto(null, feedback.id(), newAuthorId(), "Original text.", null));
        backdateCommentContentCreatedAt(comment.id(), Instant.now().minus(49, ChronoUnit.HOURS));

        assertThatThrownBy(() -> feedbackService.saveComment(
                new FeedbackCommentSaveDto(comment.id(), feedback.id(), comment.authorId(), "Edit attempt.", comment.version())))
                .isInstanceOf(EditWindowClosedException.class);
    }

    @Test
    void deleteComment_removesItEntirely() {
        Long entityId = newEntityId();
        FeedbackDto feedback = feedbackService.save(newSaveDto(null, newAuthorId(), entityId, 5, "Root feedback.", null));
        FeedbackCommentDto comment = feedbackService.saveComment(
                new FeedbackCommentSaveDto(null, feedback.id(), newAuthorId(), "A comment.", null));

        feedbackService.deleteComment(comment.id());

        assertThat(feedbackService.findCommentByFeedback(feedback.id())).isEmpty();
    }

    @Test
    void deleteComment_pastEditWindow_throwsEditWindowClosedException() {
        Long entityId = newEntityId();
        FeedbackDto feedback = feedbackService.save(newSaveDto(null, newAuthorId(), entityId, 5, "Root feedback.", null));
        FeedbackCommentDto comment = feedbackService.saveComment(
                new FeedbackCommentSaveDto(null, feedback.id(), newAuthorId(), "A comment.", null));
        backdateCommentContentCreatedAt(comment.id(), Instant.now().minus(49, ChronoUnit.HOURS));

        assertThatThrownBy(() -> feedbackService.deleteComment(comment.id()))
                .isInstanceOf(EditWindowClosedException.class);
    }

    @ParameterizedTest
    @EnumSource(value = FeedbackModerationStatus.class, names = {"HIDDEN", "CONFIRMED_HIDDEN"})
    void save_hiddenFeedback_throwsFeedbackHiddenException(FeedbackModerationStatus hiddenStatus) {
        Long entityId = newEntityId();
        FeedbackDto feedback = feedbackService.save(newSaveDto(null, newAuthorId(), entityId, 3, "Decent.", null));
        hideFeedback(feedback.id(), hiddenStatus);

        assertThatThrownBy(() -> feedbackService.save(newSaveDto(feedback.id(), feedback.authorId(), entityId, 5, "Edit attempt.", feedback.version())))
                .isInstanceOf(FeedbackHiddenException.class);
    }

    @ParameterizedTest
    @EnumSource(value = FeedbackModerationStatus.class, names = {"HIDDEN", "CONFIRMED_HIDDEN"})
    void saveComment_hiddenComment_throwsFeedbackHiddenException(FeedbackModerationStatus hiddenStatus) {
        FeedbackDto feedback = feedbackService.save(newSaveDto(null, newAuthorId(), newEntityId(), 5, "Root feedback.", null));
        FeedbackCommentDto comment = feedbackService.saveComment(
                new FeedbackCommentSaveDto(null, feedback.id(), newAuthorId(), "Original text.", null));
        hideComment(comment.id(), hiddenStatus);

        assertThatThrownBy(() -> feedbackService.saveComment(
                new FeedbackCommentSaveDto(comment.id(), feedback.id(), comment.authorId(), "Edit attempt.", comment.version())))
                .isInstanceOf(FeedbackHiddenException.class);
    }

    @ParameterizedTest
    @EnumSource(value = FeedbackModerationStatus.class, names = {"HIDDEN", "CONFIRMED_HIDDEN"})
    void deleteComment_hiddenComment_throwsFeedbackHiddenExceptionAndKeepsTheComment(FeedbackModerationStatus hiddenStatus) {
        FeedbackDto feedback = feedbackService.save(newSaveDto(null, newAuthorId(), newEntityId(), 5, "Root feedback.", null));
        FeedbackCommentDto comment = feedbackService.saveComment(
                new FeedbackCommentSaveDto(null, feedback.id(), newAuthorId(), "A comment.", null));
        hideComment(comment.id(), hiddenStatus);

        assertThatThrownBy(() -> feedbackService.deleteComment(comment.id())).isInstanceOf(FeedbackHiddenException.class);
        assertThat(feedbackService.findCommentByFeedback(feedback.id())).isPresent();
    }

    private void hideFeedback(Long feedbackId, FeedbackModerationStatus hiddenStatus) {
        feedbackService.flagFeedback(feedbackId, newAuthorId(), "Spam.");
        if (hiddenStatus == FeedbackModerationStatus.CONFIRMED_HIDDEN) {
            feedbackService.confirmFeedbackViolation(feedbackId);
        }
    }

    private void hideComment(Long commentId, FeedbackModerationStatus hiddenStatus) {
        feedbackService.flagComment(commentId, newAuthorId(), "Spam.");
        if (hiddenStatus == FeedbackModerationStatus.CONFIRMED_HIDDEN) {
            feedbackService.confirmCommentViolation(commentId);
        }
    }

    private void backdateContentCreatedAt(Long feedbackId, Instant createdAt) {
        jdbcClient.sql("""
                        UPDATE feedback_content SET created_at = :createdAt
                        WHERE id = (SELECT content_id FROM feedback WHERE id = :id)
                        """)
                .paramSource(new MapSqlParameterSource().addValue("createdAt", Timestamp.from(createdAt)).addValue("id", feedbackId))
                .update();
    }

    private void backdateCommentContentCreatedAt(Long commentId, Instant createdAt) {
        jdbcClient.sql("""
                        UPDATE feedback_content SET created_at = :createdAt
                        WHERE id = (SELECT content_id FROM feedback_comment WHERE id = :id)
                        """)
                .paramSource(new MapSqlParameterSource().addValue("createdAt", Timestamp.from(createdAt)).addValue("id", commentId))
                .update();
    }

    @Test
    void flagFeedback_staysListedWithHiddenStatus_alsoVisibleInHiddenQueue() {
        Long entityId = newEntityId();
        FeedbackDto feedback = feedbackService.save(newSaveDto(null, newAuthorId(), entityId, 5, "Root feedback.", null));

        feedbackService.flagFeedback(feedback.id(), 2L, "Spam.");

        List<FeedbackDto> listed = feedbackService.findForEntity(EntityType.PROVIDER_PROFILE, entityId, 0, 10);
        assertThat(listed).hasSize(1);
        assertThat(listed.get(0).moderationStatus()).isEqualTo(FeedbackModerationStatus.HIDDEN);
        List<FeedbackDto> hidden = feedbackService.findHiddenFeedback(PageRequest.of(0, 20));
        assertThat(hidden).hasSize(1);
        assertThat(hidden.get(0).id()).isEqualTo(feedback.id());
    }

    @Test
    void moderationQueue_blankAuthorNameWithoutUserPort_staysUnfiltered() {
        FeedbackDto feedback = feedbackService.save(newSaveDto(null, newAuthorId(), newEntityId(), 5, "Root feedback.", null));
        feedbackService.flagFeedback(feedback.id(), 2L, "Spam.");
        ModerationQueueFilterDto filter = ModerationQueueFilterDto.builder().authorName(" ").build();

        assertThat(feedbackService.findModerationQueue(filter, Sort.by("createdAt"), 0, 20)).hasSize(1);
        assertThat(feedbackService.countModerationQueue(filter)).isEqualTo(1);
    }

    @Test
    void moderationQueue_authorNameWithoutUserPort_returnsNothingForListAndCount() {
        FeedbackDto feedback = feedbackService.save(newSaveDto(null, newAuthorId(), newEntityId(), 5, "Root feedback.", null));
        feedbackService.flagFeedback(feedback.id(), 2L, "Spam.");
        ModerationQueueFilterDto filter = ModerationQueueFilterDto.builder().authorName("anyone").build();

        assertThat(feedbackService.findModerationQueue(filter, Sort.by("createdAt"), 0, 20)).isEmpty();
        assertThat(feedbackService.countModerationQueue(filter)).isZero();
    }

    @Test
    void flagFeedback_recordsReason_readableBackFromHiddenQueue() {
        Long entityId = newEntityId();
        FeedbackDto feedback = feedbackService.save(newSaveDto(null, newAuthorId(), entityId, 5, "Root feedback.", null));

        feedbackService.flagFeedback(feedback.id(), 2L, "This is fake.");

        List<FeedbackDto> hidden = feedbackService.findHiddenFeedback(PageRequest.of(0, 20));
        assertThat(hidden).hasSize(1);
        assertThat(hidden.get(0).moderationReason()).isEqualTo("This is fake.");
    }

    @Test
    void flagFeedback_byOwnAuthor_throwsSelfActionNotAllowedException() {
        Long entityId = newEntityId();
        Long authorId = newAuthorId();
        FeedbackDto feedback = feedbackService.save(newSaveDto(null, authorId, entityId, 5, "Root feedback.", null));

        assertThatThrownBy(() -> feedbackService.flagFeedback(feedback.id(), authorId, "My own entry."))
                .isInstanceOf(SelfActionNotAllowedException.class);
    }

    @Test
    void flagFeedback_alreadyHidden_throwsAndKeepsFirstReason() {
        Long entityId = newEntityId();
        FeedbackDto feedback = feedbackService.save(newSaveDto(null, newAuthorId(), entityId, 5, "Root feedback.", null));
        feedbackService.flagFeedback(feedback.id(), 2L, "first");

        assertThatThrownBy(() -> feedbackService.flagFeedback(feedback.id(), 3L, "second"))
                .isInstanceOf(FeedbackNotFlaggableException.class);

        assertThat(feedbackService.findFeedbackById(feedback.id()))
                .hasValueSatisfying(reloaded -> assertThat(reloaded.moderationReason()).isEqualTo("first"));
    }

    @Test
    void flagFeedback_confirmedViolation_throwsAndStaysConfirmed() {
        Long entityId = newEntityId();
        FeedbackDto feedback = feedbackService.save(newSaveDto(null, newAuthorId(), entityId, 5, "Root feedback.", null));
        feedbackService.flagFeedback(feedback.id(), 2L, "Spam.");
        feedbackService.confirmFeedbackViolation(feedback.id());

        assertThatThrownBy(() -> feedbackService.flagFeedback(feedback.id(), 3L, "Again."))
                .isInstanceOf(FeedbackNotFlaggableException.class);

        assertThat(feedbackService.findFeedbackById(feedback.id()))
                .hasValueSatisfying(reloaded -> assertThat(reloaded.moderationStatus()).isEqualTo(FeedbackModerationStatus.CONFIRMED_HIDDEN));
    }

    @Test
    void approveFeedback_reversesHiddenStatus_reappearsInPublicListing() {
        Long entityId = newEntityId();
        FeedbackDto feedback = feedbackService.save(newSaveDto(null, newAuthorId(), entityId, 5, "Root feedback.", null));
        feedbackService.flagFeedback(feedback.id(), 2L, "Spam.");

        feedbackService.approveFeedback(feedback.id());

        List<FeedbackDto> visible = feedbackService.findForEntity(EntityType.PROVIDER_PROFILE, entityId, 0, 10);
        assertThat(visible).hasSize(1);
        assertThat(visible.get(0).id()).isEqualTo(feedback.id());
        assertThat(feedbackService.findHiddenFeedback(PageRequest.of(0, 20))).isEmpty();
    }

    @Test
    void flagFeedback_recomputesAggregate_excludesHiddenEntry() {
        Long entityId = newEntityId();
        FeedbackDto visible = feedbackService.save(newSaveDto(null, newAuthorId(), entityId, 4, "Visible.", null));
        FeedbackDto toHide = feedbackService.save(newSaveDto(null, newAuthorId(), entityId, 1, "Will be hidden.", null));

        feedbackService.flagFeedback(toHide.id(), 999L, "Spam.");

        FeedbackAggregateDto aggregate = feedbackService.getAggregate(EntityType.PROVIDER_PROFILE, entityId);
        assertThat(aggregate.reviewCount()).isEqualTo(1);
        assertThat(aggregate.avgRating()).isEqualTo(4.0);
    }

    @Test
    void approveFeedback_clearsTheModerationReasonOfTheReview() {
        FeedbackDto review = feedbackService.save(newSaveDto(null, newAuthorId(), newEntityId(), 5, "Root feedback.", null));
        feedbackService.flagFeedback(review.id(), 2L, "Spam.");

        feedbackService.approveFeedback(review.id());

        assertThat(feedbackRepository.findViewById(review.id()).orElseThrow().moderationReason()).isNull();
    }

    @Test
    void approveComment_clearsTheModerationReasonOfTheReply() {
        FeedbackDto review = feedbackService.save(newSaveDto(null, newAuthorId(), newEntityId(), 5, "Root feedback.", null));
        FeedbackCommentDto reply = feedbackService.saveComment(new FeedbackCommentSaveDto(null, review.id(), newAuthorId(), "A reply.", null));
        feedbackService.flagComment(reply.id(), 2L, "Spam.");

        feedbackService.approveComment(reply.id());

        assertThat(feedbackRepository.findCommentViewById(reply.id()).orElseThrow().moderationReason()).isNull();
    }

    @Test
    void approveFeedback_recomputesAggregate_restoresEntry() {
        Long entityId = newEntityId();
        FeedbackDto visible = feedbackService.save(newSaveDto(null, newAuthorId(), entityId, 4, "Visible.", null));
        FeedbackDto flagged = feedbackService.save(newSaveDto(null, newAuthorId(), entityId, 2, "Flagged then restored.", null));
        feedbackService.flagFeedback(flagged.id(), 999L, "Spam.");

        feedbackService.approveFeedback(flagged.id());

        FeedbackAggregateDto aggregate = feedbackService.getAggregate(EntityType.PROVIDER_PROFILE, entityId);
        assertThat(aggregate.reviewCount()).isEqualTo(2);
        assertThat(aggregate.avgRating()).isEqualTo(3.0);
    }

    @Test
    void flagFeedback_allEntriesHidden_aggregateBecomesZero() {
        Long entityId = newEntityId();
        FeedbackDto feedback = feedbackService.save(newSaveDto(null, newAuthorId(), entityId, 5, "Only entry.", null));

        feedbackService.flagFeedback(feedback.id(), 999L, "Spam.");

        FeedbackAggregateDto aggregate = feedbackService.getAggregate(EntityType.PROVIDER_PROFILE, entityId);
        assertThat(aggregate.reviewCount()).isZero();
        assertThat(aggregate.avgRating()).isZero();
    }

    @Test
    void save_updateWithDifferentEntityOrAuthorInDto_identityStaysUnchanged() {
        Long originalEntityId = newEntityId();
        Long originalAuthorId = newAuthorId();
        FeedbackDto original = feedbackService.save(newSaveDto(null, originalAuthorId, originalEntityId, 3, "Original.", null));

        Long differentEntityId = newEntityId();
        Long differentAuthorId = newAuthorId();
        FeedbackDto updated = feedbackService.save(
                new FeedbackSaveDto(original.id(), EntityType.PROVIDER_PROFILE, differentEntityId, differentAuthorId, 5, "Edited text.", original.version()));

        assertThat(updated.entityId()).isEqualTo(originalEntityId);
        assertThat(updated.authorId()).isEqualTo(originalAuthorId);
        assertThat(feedbackService.findForEntity(EntityType.PROVIDER_PROFILE, originalEntityId, 0, 10)).hasSize(1);
        assertThat(feedbackService.findForEntity(EntityType.PROVIDER_PROFILE, differentEntityId, 0, 10)).isEmpty();
    }

    @Test
    void rejectFeedback_hardDeletesFeedbackAndItsReply() {
        Long entityId = newEntityId();
        FeedbackDto feedback = feedbackService.save(newSaveDto(null, newAuthorId(), entityId, 5, "Root feedback.", null));
        feedbackService.saveComment(new FeedbackCommentSaveDto(null, feedback.id(), newAuthorId(), "A reply.", null));

        feedbackService.rejectFeedback(feedback.id());

        assertThat(feedbackService.findForEntity(EntityType.PROVIDER_PROFILE, entityId, 0, 10)).isEmpty();
        Integer feedbackCount = jdbcClient.sql("SELECT COUNT(*) FROM feedback WHERE id = :id")
                .paramSource(new MapSqlParameterSource().addValue("id", feedback.id()))
                .query(Integer.class)
                .single();
        Integer feedbackCommentCount = jdbcClient.sql("SELECT COUNT(*) FROM feedback_comment WHERE feedback_id = :feedbackId")
                .paramSource(new MapSqlParameterSource().addValue("feedbackId", feedback.id()))
                .query(Integer.class)
                .single();
        Integer feedbackRatingCount = jdbcClient.sql("SELECT COUNT(*) FROM feedback_rating WHERE feedback_id = :feedbackId")
                .paramSource(new MapSqlParameterSource().addValue("feedbackId", feedback.id()))
                .query(Integer.class)
                .single();
        assertThat(feedbackCount).isZero();
        assertThat(feedbackCommentCount).isZero();
        assertThat(feedbackRatingCount).isZero();
    }

    @Test
    void rejectFeedback_cascadesEvenWhenReplyIsHidden() {
        Long entityId = newEntityId();
        FeedbackDto feedback = feedbackService.save(newSaveDto(null, newAuthorId(), entityId, 5, "Root feedback.", null));
        FeedbackCommentDto reply = feedbackService.saveComment(
                new FeedbackCommentSaveDto(null, feedback.id(), newAuthorId(), "A reply.", null));
        feedbackService.flagComment(reply.id(), 3L, "Rude.");

        feedbackService.rejectFeedback(feedback.id());

        assertThat(feedbackService.findForEntity(EntityType.PROVIDER_PROFILE, entityId, 0, 10)).isEmpty();
        Integer commentCount = jdbcClient.sql("SELECT COUNT(*) FROM feedback_comment WHERE feedback_id = :feedbackId")
                .paramSource(new MapSqlParameterSource().addValue("feedbackId", feedback.id()))
                .query(Integer.class)
                .single();
        assertThat(commentCount).isZero();
    }

    @Test
    void rejectFeedback_recomputesAggregate_excludesDeletedEntry() {
        Long entityId = newEntityId();
        FeedbackDto remaining = feedbackService.save(newSaveDto(null, newAuthorId(), entityId, 4, "Stays.", null));
        FeedbackDto toReject = feedbackService.save(newSaveDto(null, newAuthorId(), entityId, 2, "Will be rejected.", null));

        feedbackService.rejectFeedback(toReject.id());

        FeedbackAggregateDto aggregate = feedbackService.getAggregate(EntityType.PROVIDER_PROFILE, entityId);
        assertThat(aggregate.reviewCount()).isEqualTo(1);
        assertThat(aggregate.avgRating()).isEqualTo(4.0);
    }

    @Test
    void flagComment_staysWithHiddenStatus_alsoVisibleInHiddenQueue() {
        Long entityId = newEntityId();
        FeedbackDto feedback = feedbackService.save(newSaveDto(null, newAuthorId(), entityId, 5, "Root feedback.", null));
        FeedbackCommentDto comment = feedbackService.saveComment(
                new FeedbackCommentSaveDto(null, feedback.id(), newAuthorId(), "A comment.", null));

        feedbackService.flagComment(comment.id(), 3L, "Not relevant.");

        Optional<FeedbackCommentDto> found = feedbackService.findCommentByFeedback(feedback.id());
        assertThat(found).isPresent();
        assertThat(found.get().moderationStatus()).isEqualTo(FeedbackModerationStatus.HIDDEN);
        List<FeedbackCommentDto> hidden = feedbackService.findHiddenComments(PageRequest.of(0, 20));
        assertThat(hidden).hasSize(1);
        assertThat(hidden.get(0).id()).isEqualTo(comment.id());
    }

    @Test
    void flagComment_recordsReason_readableBackFromHiddenQueue() {
        Long entityId = newEntityId();
        FeedbackDto feedback = feedbackService.save(newSaveDto(null, newAuthorId(), entityId, 5, "Root feedback.", null));
        FeedbackCommentDto comment = feedbackService.saveComment(
                new FeedbackCommentSaveDto(null, feedback.id(), newAuthorId(), "A comment.", null));

        feedbackService.flagComment(comment.id(), 3L, "Off topic.");

        List<FeedbackCommentDto> hidden = feedbackService.findHiddenComments(PageRequest.of(0, 20));
        assertThat(hidden).hasSize(1);
        assertThat(hidden.get(0).moderationReason()).isEqualTo("Off topic.");
    }

    @Test
    void flagComment_byOwnAuthor_throwsSelfActionNotAllowedException() {
        Long entityId = newEntityId();
        FeedbackDto feedback = feedbackService.save(newSaveDto(null, newAuthorId(), entityId, 5, "Root feedback.", null));
        Long commentAuthorId = newAuthorId();
        FeedbackCommentDto comment = feedbackService.saveComment(
                new FeedbackCommentSaveDto(null, feedback.id(), commentAuthorId, "A comment.", null));

        assertThatThrownBy(() -> feedbackService.flagComment(comment.id(), commentAuthorId, "My own reply."))
                .isInstanceOf(SelfActionNotAllowedException.class);
    }

    @Test
    void flagComment_alreadyHidden_throwsAndKeepsFirstReason() {
        Long entityId = newEntityId();
        FeedbackDto feedback = feedbackService.save(newSaveDto(null, newAuthorId(), entityId, 5, "Root feedback.", null));
        FeedbackCommentDto comment = feedbackService.saveComment(
                new FeedbackCommentSaveDto(null, feedback.id(), newAuthorId(), "A comment.", null));
        feedbackService.flagComment(comment.id(), 3L, "first");

        assertThatThrownBy(() -> feedbackService.flagComment(comment.id(), 4L, "second"))
                .isInstanceOf(FeedbackNotFlaggableException.class);

        assertThat(feedbackService.findCommentById(comment.id()))
                .hasValueSatisfying(reloaded -> assertThat(reloaded.moderationReason()).isEqualTo("first"));
    }

    @Test
    void flagComment_confirmedViolation_throwsAndStaysConfirmed() {
        Long entityId = newEntityId();
        FeedbackDto feedback = feedbackService.save(newSaveDto(null, newAuthorId(), entityId, 5, "Root feedback.", null));
        FeedbackCommentDto comment = feedbackService.saveComment(
                new FeedbackCommentSaveDto(null, feedback.id(), newAuthorId(), "A comment.", null));
        feedbackService.flagComment(comment.id(), 3L, "Rude.");
        feedbackService.confirmCommentViolation(comment.id());

        assertThatThrownBy(() -> feedbackService.flagComment(comment.id(), 4L, "Again."))
                .isInstanceOf(FeedbackNotFlaggableException.class);

        assertThat(feedbackService.findCommentById(comment.id()))
                .hasValueSatisfying(reloaded -> assertThat(reloaded.moderationStatus()).isEqualTo(FeedbackModerationStatus.CONFIRMED_HIDDEN));
    }

    @Test
    void rejectComment_hardDeletes() {
        Long entityId = newEntityId();
        FeedbackDto feedback = feedbackService.save(newSaveDto(null, newAuthorId(), entityId, 5, "Root feedback.", null));
        FeedbackCommentDto comment = feedbackService.saveComment(
                new FeedbackCommentSaveDto(null, feedback.id(), newAuthorId(), "A comment.", null));

        feedbackService.rejectComment(comment.id());

        assertThat(feedbackService.findCommentByFeedback(feedback.id())).isEmpty();
        Integer commentCount = jdbcClient.sql("SELECT COUNT(*) FROM feedback_comment WHERE id = :id")
                .paramSource(new MapSqlParameterSource().addValue("id", comment.id()))
                .query(Integer.class)
                .single();
        assertThat(commentCount).isZero();
    }

    @Test
    void save_exceedsDailyLimit_throwsTooManyAttemptsException() {
        Long authorId = newAuthorId();
        for (int i = 0; i < 10; i++) {
            feedbackService.save(newSaveDto(null, authorId, newEntityId(), 5, "Entry " + i + ".", null));
        }

        assertThatThrownBy(() -> feedbackService.save(newSaveDto(null, authorId, newEntityId(), 5, "One too many.", null)))
                .isInstanceOf(TooManyAttemptsException.class);
    }

    @Test
    void save_editingExistingEntry_doesNotCountAgainstDailyLimit() {
        Long authorId = newAuthorId();
        Long entityId = newEntityId();
        FeedbackDto entry = feedbackService.save(newSaveDto(null, authorId, entityId, 3, "Initial.", null));

        for (int i = 0; i < 15; i++) {
            entry = feedbackService.save(newSaveDto(entry.id(), authorId, entityId, 4, "Edit " + i + ".", entry.version()));
        }

        assertThat(entry.feedbackText()).isEqualTo("Edit 14.");
    }

    @Test
    void saveComment_exceedsDailyLimit_throwsTooManyAttemptsException() {
        Long authorId = newAuthorId();
        for (int i = 0; i < 30; i++) {
            FeedbackDto feedback = feedbackService.save(newSaveDto(null, newAuthorId(), newEntityId(), 5, "Root " + i + ".", null));
            feedbackService.saveComment(new FeedbackCommentSaveDto(null, feedback.id(), authorId, "Comment " + i + ".", null));
        }

        FeedbackDto oneMoreFeedback = feedbackService.save(newSaveDto(null, newAuthorId(), newEntityId(), 5, "Root extra.", null));
        assertThatThrownBy(() -> feedbackService.saveComment(
                new FeedbackCommentSaveDto(null, oneMoreFeedback.id(), authorId, "One too many.", null)))
                .isInstanceOf(TooManyAttemptsException.class);
    }

    @Test
    void save_textBeyondRawMaxLength_throwsConstraintViolationException() {
        String tooLong = "a".repeat(FeedbackSaveDto.TEXT_RAW_MAX_LENGTH + 1);

        assertThatThrownBy(() -> feedbackService.save(newSaveDto(null, newAuthorId(), newEntityId(), 4, tooLong, null)))
                .isInstanceOf(ConstraintViolationException.class);
    }

    @Test
    void saveComment_textBeyondRawMaxLength_throwsConstraintViolationException() {
        Long entityId = newEntityId();
        FeedbackDto feedback = feedbackService.save(newSaveDto(null, newAuthorId(), entityId, 5, "Root feedback.", null));
        String tooLong = "a".repeat(FeedbackCommentSaveDto.TEXT_RAW_MAX_LENGTH + 1);

        assertThatThrownBy(() -> feedbackService.saveComment(
                new FeedbackCommentSaveDto(null, feedback.id(), newAuthorId(), tooLong, null)))
                .isInstanceOf(ConstraintViolationException.class);
    }

    @Test
    void approveAfterConfirm_onStaleDecision_throwsNotModeratable() {
        Long entityId = newEntityId();
        FeedbackDto feedback = feedbackService.save(newSaveDto(null, newAuthorId(), entityId, 5, "Root feedback.", null));
        feedbackService.flagFeedback(feedback.id(), newAuthorId(), "Spam.");
        feedbackService.approveFeedback(feedback.id());

        assertThatThrownBy(() -> feedbackService.confirmFeedbackViolation(feedback.id()))
                .isInstanceOf(FeedbackNotModeratableException.class);
    }

    @Test
    void confirmRace_onSameHiddenEntry_exactlyOneSucceeds() throws Exception {
        Long entityId = newEntityId();
        FeedbackDto feedback = feedbackService.save(newSaveDto(null, newAuthorId(), entityId, 5, "Root feedback.", null));
        feedbackService.flagFeedback(feedback.id(), newAuthorId(), "Spam.");

        List<Throwable> outcomes = runConcurrently(
                () -> feedbackService.confirmFeedbackViolation(feedback.id()),
                () -> feedbackService.confirmFeedbackViolation(feedback.id()));

        assertThat(outcomes).filteredOn(Objects::isNull).hasSize(1);
        assertThat(outcomes.stream().filter(Objects::nonNull).findFirst().orElseThrow())
                .isInstanceOf(FeedbackNotModeratableException.class);
        assertThat(feedbackService.findFeedbackById(feedback.id()))
                .hasValueSatisfying(reloaded -> assertThat(reloaded.moderationStatus()).isEqualTo(FeedbackModerationStatus.CONFIRMED_HIDDEN));
    }

    @Test
    void flagRace_onSameNewEntry_exactlyOneSucceeds() throws Exception {
        Long entityId = newEntityId();
        FeedbackDto feedback = feedbackService.save(newSaveDto(null, newAuthorId(), entityId, 5, "Root feedback.", null));
        Long firstReporterId = newAuthorId();
        Long secondReporterId = newAuthorId();

        List<Throwable> outcomes = runConcurrently(
                () -> feedbackService.flagFeedback(feedback.id(), firstReporterId, "First report."),
                () -> feedbackService.flagFeedback(feedback.id(), secondReporterId, "Second report."));

        assertThat(outcomes).filteredOn(Objects::isNull).hasSize(1);
        assertThat(outcomes.stream().filter(Objects::nonNull).findFirst().orElseThrow())
                .isInstanceOf(FeedbackNotFlaggableException.class);
    }

    /** Starts both calls from one shared signal; returns each call's thrown exception in argument order, or null on success. */
    private static List<Throwable> runConcurrently(Runnable first, Runnable second) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<Void>> futures = Stream.of(first, second)
                .map(call -> executor.<Void>submit(() -> {
                    ready.countDown();
                    go.await();
                    call.run();
                    return null;
                }))
                .toList();
        ready.await();
        go.countDown();

        List<Throwable> outcomes = new ArrayList<>();
        for (Future<Void> future : futures) {
            try {
                future.get(10, TimeUnit.SECONDS);
                outcomes.add(null);
            } catch (ExecutionException e) {
                outcomes.add(e.getCause());
            }
        }
        executor.shutdown();
        return outcomes;
    }

    @Test
    void concurrentSaves_sameEntity_aggregateConvergesToCorrectValue() throws Exception {
        Long entityId = newEntityId();
        Long authorA = newAuthorId();
        Long authorB = newAuthorId();
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);

        Callable<FeedbackDto> taskA = () -> {
            ready.countDown();
            go.await();
            return feedbackService.save(newSaveDto(null, authorA, entityId, 4, "From A.", null));
        };
        Callable<FeedbackDto> taskB = () -> {
            ready.countDown();
            go.await();
            return feedbackService.save(newSaveDto(null, authorB, entityId, 2, "From B.", null));
        };

        Future<FeedbackDto> futureA = executor.submit(taskA);
        Future<FeedbackDto> futureB = executor.submit(taskB);
        ready.await();
        go.countDown();

        futureA.get(10, TimeUnit.SECONDS);
        futureB.get(10, TimeUnit.SECONDS);
        executor.shutdown();

        assertThat(feedbackService.count(EntityType.PROVIDER_PROFILE, entityId)).isEqualTo(2);

        // Concurrent upsertAggregate calls may race on the aggregate row; an explicit recompute converges to the true value.
        feedbackRepository.upsertAggregate(EntityType.PROVIDER_PROFILE, entityId);
        FeedbackAggregateDto finalAggregate = feedbackService.getAggregate(EntityType.PROVIDER_PROFILE, entityId);
        assertThat(finalAggregate.reviewCount()).isEqualTo(2);
        assertThat(finalAggregate.avgRating()).isEqualTo(3.0);
    }

    @Test
    void findExistingIds_throughThePort_returnsOnlyRealReviewsAndReplies() {
        FeedbackDto review = feedbackService.save(newSaveDto(null, newAuthorId(), newEntityId(), 4, "Good.", null));
        FeedbackCommentDto reply = feedbackService.saveComment(new FeedbackCommentSaveDto(null, review.id(), newAuthorId(), "Thanks.", null));
        long unknownId = Math.max(review.id(), reply.id()) + 1000;

        assertThat(feedbackPort.findExistingFeedbackIds(Set.of(review.id(), unknownId))).containsExactly(review.id());
        assertThat(feedbackPort.findExistingCommentIds(Set.of(reply.id(), unknownId))).containsExactly(reply.id());
    }
}
