package org.ost.integrationtests.level2.orchestrator;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.ost.feedback.config.FeedbackAutoConfiguration;
import org.ost.integrationtests.AbstractPostgresIntegrationTest;
import org.ost.integrationtests.UserTestFixtures;
import org.ost.integrationtests.support.PromotionTestSupport;
import org.ost.integrationtests.support.RepositoryTestSupport;
import org.ost.integrationtests.support.TestDataCleaner;
import org.ost.platform.feedback.dto.ModerationQueueFilterDto;
import org.ost.platform.feedback.dto.ModerationQueueItemDto;
import org.ost.platform.feedback.model.ModerationQueueItemType;
import org.ost.orchestrator.services.AccessDeniedException;
import org.ost.orchestrator.services.ActorLookupService;
import org.ost.orchestrator.services.AuthorizationService;
import org.ost.orchestrator.services.FeedbackAccessService;
import org.ost.orchestrator.services.ProviderProfileReadService;
import org.ost.orchestrator.services.UserActorNameService;
import org.ost.orchestrator.spi.CredentialScopeHook;
import org.ost.orchestrator.spi.UiLabelHook;
import org.ost.platform.advertisement.model.AdKind;
import org.ost.platform.audit.spi.AuditPort;
import org.ost.platform.core.model.EntityType;
import org.ost.platform.feedback.dto.FeedbackAggregateDto;
import org.ost.platform.feedback.dto.FeedbackCommentDto;
import org.ost.platform.feedback.dto.FeedbackCommentSaveDto;
import org.ost.platform.feedback.dto.FeedbackDto;
import org.ost.platform.feedback.dto.FeedbackSaveDto;
import org.ost.platform.feedback.dto.FeedbackCommentSnapshotDto;
import org.ost.platform.feedback.dto.FeedbackSnapshotDto;
import org.ost.platform.feedback.model.FeedbackModerationStatus;
import org.ost.platform.feedback.model.FeedbackNotModeratableException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.ost.platform.providerprofile.model.ProviderKind;
import org.ost.platform.user.model.Role;
import org.ost.provider.config.ProviderProfileAutoConfiguration;
import org.ost.provider.entity.ProviderProfile;
import org.ost.provider.repository.ProviderProfileRepository;
import org.ost.user.config.UserAutoConfiguration;
import org.ost.user.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.TestPropertySource;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * Level 2: {@link FeedbackAccessService}'s own public API -- the merged moderation queue
 * (filter/sort/status transitions) is real cross-source business logic composed here, not a
 * thin pass-through, so it needs a real multi-starter Spring context to exercise, not a Level 1
 * repository test.
 */
@SpringBootTest(classes = {
        FeedbackAutoConfiguration.class,
        ProviderProfileAutoConfiguration.class,
        UserAutoConfiguration.class,
        RepositoryTestSupport.class,
        ValidationAutoConfiguration.class,
        ActorLookupService.class,
        AuthorizationService.class,
        UserActorNameService.class,
        ProviderProfileReadService.class,
        FeedbackAccessService.class,
        PromotionTestSupport.class,
        FeedbackAccessServiceTest.StubUiLabelHookConfig.class
})
@TestPropertySource(properties = "spring.datasource.hikari.maximum-pool-size=2")
class FeedbackAccessServiceTest extends AbstractPostgresIntegrationTest {

    /** {@link UiLabelHook} is only implemented in marketplace-app in production (not a dependency
     *  of integration-tests) -- this stub satisfies UserActorNameService's transitive dependency. */
    @TestConfiguration
    static class StubUiLabelHookConfig {
        @Bean
        UiLabelHook uiLabelHook() {
            return new UiLabelHook() {
                @Override
                public String translateActorDeletedSuffix(String actorName) {
                    return actorName;
                }

                @Override
                public String labelFor(AdKind kind) {
                    return kind.name();
                }

                @Override
                public String noMediaPlaceholder() {
                    return "";
                }
            };
        }
    }

    @MockitoBean
    private AuditPort auditPort;

    @MockitoBean
    private CredentialScopeHook credentialScopeHook;

    @Autowired
    private FeedbackAccessService feedbackAccessService;

    @Autowired
    private ProviderProfileRepository providerProfileRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JdbcClient jdbcClient;

    @BeforeEach
    void cleanDatabase() {
        TestDataCleaner.cleanAll(jdbcClient);
    }

    private Long newUser(String name) {
        return UserTestFixtures.createTestUser(userRepository, name, name.toLowerCase() + "-" + UUID.randomUUID() + "@example.com").getId();
    }

    private Long newModerator(String name) {
        return UserTestFixtures.createTestUser(userRepository, name, name.toLowerCase() + "-" + UUID.randomUUID() + "@example.com", Role.MODERATOR).getId();
    }

    private Long newProviderProfile(Long ownerId) {
        return providerProfileRepository.save(ProviderProfile.builder()
                .actorId(ownerId)
                .kind(ProviderKind.MASTER)
                .about("About")
                .build()).getId();
    }

    @Test
    void isAvailable_returnsTrueWhenFeedbackStarterPresent() {
        assertThat(feedbackAccessService.isAvailable()).isTrue();
    }

    @Test
    void save_findForEntity_getAggregate_findFeedbackById() {
        Long authorId = newUser("Author");
        Long profileId = newProviderProfile(newUser("Owner"));

        FeedbackDto saved = feedbackAccessService.save(new FeedbackSaveDto(null, EntityType.PROVIDER_PROFILE, profileId, authorId, 4, "Nice!", null), null);
        assertThat(saved.id()).isNotNull();

        assertThat(feedbackAccessService.findForEntity(EntityType.PROVIDER_PROFILE, profileId, 0, 20))
                .extracting(FeedbackDto::id).contains(saved.id());

        FeedbackAggregateDto agg = feedbackAccessService.getAggregate(EntityType.PROVIDER_PROFILE, profileId);
        assertThat(agg.reviewCount()).isEqualTo(1);

        assertThat(feedbackAccessService.findFeedbackById(saved.id())).isPresent();
    }

    @Test
    void hasFeedbackBy_isTrueOnlyForTheAuthorWhoReviewedThatEntity() {
        Long authorId = newUser("Reviewer");
        Long otherUserId = newUser("Bystander");
        Long profileId = newProviderProfile(newUser("Owner"));
        Long otherProfileId = newProviderProfile(newUser("OtherOwner"));
        feedbackAccessService.save(new FeedbackSaveDto(null, EntityType.PROVIDER_PROFILE, profileId, newUser("First"), 3, "Fine", null), null);
        feedbackAccessService.save(new FeedbackSaveDto(null, EntityType.PROVIDER_PROFILE, profileId, authorId, 4, "Nice!", null), null);

        assertThat(feedbackAccessService.hasFeedbackBy(authorId, EntityType.PROVIDER_PROFILE, profileId)).isTrue();
        assertThat(feedbackAccessService.hasFeedbackBy(otherUserId, EntityType.PROVIDER_PROFILE, profileId)).isFalse();
        assertThat(feedbackAccessService.hasFeedbackBy(authorId, EntityType.PROVIDER_PROFILE, otherProfileId)).isFalse();
    }

    @Test
    void getAggregate_noFeedback_returnsZeroDefault() {
        FeedbackAggregateDto agg = feedbackAccessService.getAggregate(EntityType.PROVIDER_PROFILE, 999999L);
        assertThat(agg.reviewCount()).isEqualTo(0);
    }

    @Test
    void saveComment_findCommentByFeedback_findCommentById_deleteComment() {
        Long authorId = newUser("Author");
        Long ownerId = newUser("Owner");
        Long profileId = newProviderProfile(ownerId);
        FeedbackDto feedback = feedbackAccessService.save(new FeedbackSaveDto(null, EntityType.PROVIDER_PROFILE, profileId, authorId, 5, "Great", null), null);

        FeedbackCommentDto comment = feedbackAccessService.saveComment(new FeedbackCommentSaveDto(null, feedback.id(), ownerId, "Thanks", null), null);
        assertThat(feedbackAccessService.findCommentByFeedback(feedback.id())).isPresent();
        assertThat(feedbackAccessService.findCommentById(comment.id())).isPresent();

        feedbackAccessService.deleteComment(comment.id());
        assertThat(feedbackAccessService.findCommentByFeedback(feedback.id())).isEmpty();
    }

    @Test
    void findCommentsByFeedbackIds_returnsTheRepliesOfTheRepliedEntriesOnly() {
        Long ownerId = newUser("Owner16");
        Long profileId = newProviderProfile(ownerId);
        FeedbackDto replied = feedbackAccessService.save(new FeedbackSaveDto(null, EntityType.PROVIDER_PROFILE, profileId, newUser("Author16"), 5, "Great", null), null);
        FeedbackDto unanswered = feedbackAccessService.save(new FeedbackSaveDto(null, EntityType.PROVIDER_PROFILE, profileId, newUser("Author17"), 4, "Good", null), null);
        FeedbackCommentDto reply = feedbackAccessService.saveComment(new FeedbackCommentSaveDto(null, replied.id(), ownerId, "Thanks", null), null);

        Map<Long, FeedbackCommentDto> replies = feedbackAccessService.findCommentsByFeedbackIds(List.of(replied.id(), unanswered.id()));

        assertThat(replies).containsOnlyKeys(replied.id());
        assertThat(replies.get(replied.id()).id()).isEqualTo(reply.id());
        assertThat(replies.get(replied.id()).commentText()).isEqualTo(reply.commentText());
    }

    @Test
    void deleteByEntity_removesEveryReviewReplyAndTheAggregateOfThatEntityOnly() {
        Long ownerId = newUser("Owner14");
        Long firstProfileId = newProviderProfile(ownerId);
        Long secondProfileId = newProviderProfile(newUser("Owner15"));
        FeedbackDto firstReview = feedbackAccessService.save(new FeedbackSaveDto(null, EntityType.PROVIDER_PROFILE, firstProfileId, newUser("Author14"), 4, "Nice!", null), null);
        feedbackAccessService.saveComment(new FeedbackCommentSaveDto(null, firstReview.id(), ownerId, "Thanks", null), null);
        feedbackAccessService.save(new FeedbackSaveDto(null, EntityType.PROVIDER_PROFILE, firstProfileId, newUser("Author15"), 2, "Meh", null), null);
        feedbackAccessService.save(new FeedbackSaveDto(null, EntityType.PROVIDER_PROFILE, secondProfileId, newUser("Author16"), 5, "Great", null), null);

        feedbackAccessService.deleteByEntity(EntityType.PROVIDER_PROFILE, firstProfileId);

        assertThat(feedbackAccessService.count(EntityType.PROVIDER_PROFILE, firstProfileId)).isZero();
        assertThat(feedbackAccessService.findForEntity(EntityType.PROVIDER_PROFILE, firstProfileId, 0, 20)).isEmpty();
        assertThat(feedbackAccessService.findFeedbackById(firstReview.id())).isEmpty();
        assertThat(feedbackAccessService.findCommentByFeedback(firstReview.id())).isEmpty();
        FeedbackAggregateDto firstAgg = feedbackAccessService.getAggregate(EntityType.PROVIDER_PROFILE, firstProfileId);
        assertThat(firstAgg.reviewCount()).isZero();
        assertThat(firstAgg.avgRating()).isZero();

        assertThat(feedbackAccessService.count(EntityType.PROVIDER_PROFILE, secondProfileId)).isEqualTo(1);
        FeedbackAggregateDto secondAgg = feedbackAccessService.getAggregate(EntityType.PROVIDER_PROFILE, secondProfileId);
        assertThat(secondAgg.reviewCount()).isEqualTo(1);
        assertThat(secondAgg.avgRating()).isEqualTo(5.0);
    }

    @Test
    void resolveAuthorNames_returnsRealNames() {
        Long userId = newUser("Namey");
        Map<Long, String> names = feedbackAccessService.resolveAuthorNames(Set.of(userId));
        assertThat(names).containsKey(userId);
    }

    @Test
    void moderationQueue_flagApproveConfirmReject_fullLifecycle() {
        Long authorId = newUser("Author2");
        Long ownerId = newUser("Owner2");
        Long profileId = newProviderProfile(ownerId);
        Long actorId = newModerator("Moderator2");

        FeedbackDto feedback = feedbackAccessService.save(new FeedbackSaveDto(null, EntityType.PROVIDER_PROFILE, profileId, authorId, 1, "Bad", null), null);
        FeedbackCommentDto comment = feedbackAccessService.saveComment(new FeedbackCommentSaveDto(null, feedback.id(), ownerId, "Reply", null), null);

        feedbackAccessService.flagFeedback(feedback.id(), actorId, "Spam");
        feedbackAccessService.flagComment(comment.id(), actorId, "Rude");

        assertThat(feedbackAccessService.findHiddenFeedback(actorId, PageRequest.of(0, 10))).extracting(FeedbackDto::id).contains(feedback.id());
        assertThat(feedbackAccessService.findHiddenComments(actorId, PageRequest.of(0, 10))).extracting(FeedbackCommentDto::id).contains(comment.id());

        FeedbackAccessService.ModerationQueuePage page = feedbackAccessService.findModerationQueue(
                actorId,
                ModerationQueueFilterDto.empty(), Sort.by(Sort.Order.desc(ModerationQueueItemDto.Fields.createdAt)), 0, 20);
        assertThat(page.totalCount()).isEqualTo(2);
        assertThat(page.items()).extracting(ModerationQueueItemDto::getType)
                .contains(ModerationQueueItemType.FEEDBACK, ModerationQueueItemType.COMMENT);

        FeedbackAccessService.ModerationQueuePage commentOnly = feedbackAccessService.findModerationQueue(
                actorId,
                ModerationQueueFilterDto.builder().types(Set.of(ModerationQueueItemType.COMMENT)).build(),
                Sort.by(Sort.Order.desc(ModerationQueueItemDto.Fields.createdAt)), 0, 20);
        assertThat(commentOnly.totalCount()).isEqualTo(1);

        FeedbackAccessService.ModerationQueuePage sortedByType = feedbackAccessService.findModerationQueue(
                actorId,
                ModerationQueueFilterDto.empty(), Sort.by(Sort.Order.asc(ModerationQueueItemDto.Fields.type)), 0, 20);
        assertThat(sortedByType.items()).hasSize(2);

        feedbackAccessService.confirmFeedbackViolation(feedback.id(), actorId);
        FeedbackAccessService.ModerationQueuePage afterConfirm = feedbackAccessService.findModerationQueue(
                actorId,
                ModerationQueueFilterDto.empty(), Sort.by(Sort.Order.desc(ModerationQueueItemDto.Fields.createdAt)), 0, 20);
        assertThat(afterConfirm.totalCount()).isEqualTo(1);

        assertThat(feedbackAccessService.findConfirmedViolationFeedback(actorId, PageRequest.of(0, 10))).extracting(FeedbackDto::id).contains(feedback.id());

        FeedbackAccessService.ModerationQueuePage withConfirmed = feedbackAccessService.findModerationQueue(
                actorId,
                ModerationQueueFilterDto.builder().statuses(Set.of(FeedbackModerationStatus.CONFIRMED_HIDDEN)).build(),
                Sort.by(Sort.Order.desc(ModerationQueueItemDto.Fields.createdAt)), 0, 20);
        assertThat(withConfirmed.totalCount()).isEqualTo(1);

        feedbackAccessService.confirmCommentViolation(comment.id(), actorId);
        assertThat(feedbackAccessService.findConfirmedViolationComments(actorId, PageRequest.of(0, 10))).extracting(FeedbackCommentDto::id).contains(comment.id());

        feedbackAccessService.approveFeedback(feedback.id(), actorId);
        feedbackAccessService.approveComment(comment.id(), actorId);
        FeedbackAccessService.ModerationQueuePage afterApprove = feedbackAccessService.findModerationQueue(
                actorId,
                ModerationQueueFilterDto.empty(), Sort.by(Sort.Order.desc(ModerationQueueItemDto.Fields.createdAt)), 0, 20);
        assertThat(afterApprove.totalCount()).isEqualTo(0);
    }

    @Test
    void moderationQueue_authorAndReasonAndDateFilters() {
        Long authorId = newUser("VerySpecialAuthorName");
        Long ownerId = newUser("Owner3");
        Long profileId = newProviderProfile(ownerId);
        Long actorId = newModerator("Moderator3");
        FeedbackDto feedback = feedbackAccessService.save(new FeedbackSaveDto(null, EntityType.PROVIDER_PROFILE, profileId, authorId, 1, "Bad", null), null);
        feedbackAccessService.flagFeedback(feedback.id(), actorId, "VerySpecificReasonText");

        FeedbackAccessService.ModerationQueuePage byAuthor = feedbackAccessService.findModerationQueue(
                actorId,
                ModerationQueueFilterDto.builder().authorName("VerySpecialAuthorName").build(),
                Sort.by(Sort.Order.desc(ModerationQueueItemDto.Fields.createdAt)), 0, 20);
        assertThat(byAuthor.totalCount()).isEqualTo(1);

        FeedbackAccessService.ModerationQueuePage byReason = feedbackAccessService.findModerationQueue(
                actorId,
                ModerationQueueFilterDto.builder().reasonText("VerySpecificReason").build(),
                Sort.by(Sort.Order.desc(ModerationQueueItemDto.Fields.createdAt)), 0, 20);
        assertThat(byReason.totalCount()).isEqualTo(1);

        FeedbackAccessService.ModerationQueuePage byDateRange = feedbackAccessService.findModerationQueue(
                actorId,
                ModerationQueueFilterDto.builder().createdAtStart(Instant.now().minus(1, ChronoUnit.HOURS)).build(),
                Sort.by(Sort.Order.desc(ModerationQueueItemDto.Fields.createdAt)), 0, 20);
        assertThat(byDateRange.totalCount()).isEqualTo(1);

        FeedbackAccessService.ModerationQueuePage byDateRangeExcluding = feedbackAccessService.findModerationQueue(
                actorId,
                ModerationQueueFilterDto.builder().createdAtEnd(Instant.now().minus(1, ChronoUnit.HOURS)).build(),
                Sort.by(Sort.Order.desc(ModerationQueueItemDto.Fields.createdAt)), 0, 20);
        assertThat(byDateRangeExcluding.totalCount()).isEqualTo(0);
    }

    @Test
    void rejectFeedback_and_rejectComment_permanentlyRemove() {
        Long authorId = newUser("Author4");
        Long ownerId = newUser("Owner4");
        Long profileId = newProviderProfile(ownerId);
        Long actorId = newModerator("Moderator4");
        FeedbackDto feedback = feedbackAccessService.save(new FeedbackSaveDto(null, EntityType.PROVIDER_PROFILE, profileId, authorId, 1, "Bad", null), null);
        FeedbackCommentDto comment = feedbackAccessService.saveComment(new FeedbackCommentSaveDto(null, feedback.id(), ownerId, "Reply", null), null);

        feedbackAccessService.rejectComment(comment.id(), actorId);
        assertThat(feedbackAccessService.findCommentById(comment.id())).isEmpty();

        feedbackAccessService.rejectFeedback(feedback.id(), actorId);
        assertThat(feedbackAccessService.findFeedbackById(feedback.id())).isEmpty();
    }

    /** The six guarded moderation operations, each invoked by the parameterized test through FeedbackAccessService. */
    private enum GuardedModerationOperation {
        APPROVE_FEEDBACK, APPROVE_COMMENT, CONFIRM_FEEDBACK_VIOLATION, CONFIRM_COMMENT_VIOLATION, REJECT_FEEDBACK, REJECT_COMMENT
    }

    private static Stream<GuardedModerationOperation> guardedModerationOperations() {
        return Stream.of(GuardedModerationOperation.values());
    }

    private void invokeGuardedOperation(GuardedModerationOperation operation, Long feedbackId, Long commentId, Long actorId) {
        switch (operation) {
            case APPROVE_FEEDBACK -> feedbackAccessService.approveFeedback(feedbackId, actorId);
            case APPROVE_COMMENT -> feedbackAccessService.approveComment(commentId, actorId);
            case CONFIRM_FEEDBACK_VIOLATION -> feedbackAccessService.confirmFeedbackViolation(feedbackId, actorId);
            case CONFIRM_COMMENT_VIOLATION -> feedbackAccessService.confirmCommentViolation(commentId, actorId);
            case REJECT_FEEDBACK -> feedbackAccessService.rejectFeedback(feedbackId, actorId);
            case REJECT_COMMENT -> feedbackAccessService.rejectComment(commentId, actorId);
        }
    }

    @ParameterizedTest
    @MethodSource("guardedModerationOperations")
    void guardedModerationMethod_actorNotPrivileged_throwsAccessDeniedException_stateUnchanged(GuardedModerationOperation operation) {
        Long authorId = newUser("Author5");
        Long ownerId = newUser("Owner5");
        Long profileId = newProviderProfile(ownerId);
        Long nonPrivilegedActorId = newUser("NonPrivileged");
        FeedbackDto feedback = feedbackAccessService.save(new FeedbackSaveDto(null, EntityType.PROVIDER_PROFILE, profileId, authorId, 1, "Bad", null), null);
        FeedbackCommentDto comment = feedbackAccessService.saveComment(new FeedbackCommentSaveDto(null, feedback.id(), ownerId, "Reply", null), null);
        feedbackAccessService.flagFeedback(feedback.id(), nonPrivilegedActorId, "Spam");
        feedbackAccessService.flagComment(comment.id(), nonPrivilegedActorId, "Rude");

        FeedbackModerationStatus feedbackStatusBefore = feedbackAccessService.findFeedbackById(feedback.id()).orElseThrow().moderationStatus();
        FeedbackModerationStatus commentStatusBefore = feedbackAccessService.findCommentById(comment.id()).orElseThrow().moderationStatus();

        assertThatThrownBy(() -> invokeGuardedOperation(operation, feedback.id(), comment.id(), nonPrivilegedActorId))
                .isInstanceOf(AccessDeniedException.class);

        assertThat(feedbackAccessService.findFeedbackById(feedback.id())).isPresent();
        assertThat(feedbackAccessService.findFeedbackById(feedback.id()).orElseThrow().moderationStatus()).isEqualTo(feedbackStatusBefore);
        assertThat(feedbackAccessService.findCommentById(comment.id())).isPresent();
        assertThat(feedbackAccessService.findCommentById(comment.id()).orElseThrow().moderationStatus()).isEqualTo(commentStatusBefore);
    }

    @Test
    void flagFeedback_byPlainUser_succeeds() {
        Long authorId = newUser("Author6");
        Long ownerId = newUser("Owner6");
        Long profileId = newProviderProfile(ownerId);
        Long plainUserId = newUser("PlainFlagger");
        FeedbackDto feedback = feedbackAccessService.save(new FeedbackSaveDto(null, EntityType.PROVIDER_PROFILE, profileId, authorId, 1, "Bad", null), null);

        feedbackAccessService.flagFeedback(feedback.id(), plainUserId, "Spam");

        assertThat(feedbackAccessService.findFeedbackById(feedback.id())).isPresent();
        assertThat(feedbackAccessService.findFeedbackById(feedback.id()).orElseThrow().moderationStatus()).isEqualTo(FeedbackModerationStatus.HIDDEN);
    }

    @Test
    void approveFeedback_auditCaptureThrows_rollsBackModerationStatus() {
        Long authorId = newUser("Author7");
        Long ownerId = newUser("Owner7");
        Long profileId = newProviderProfile(ownerId);
        Long actorId = newModerator("Moderator7");
        FeedbackDto feedback = feedbackAccessService.save(new FeedbackSaveDto(null, EntityType.PROVIDER_PROFILE, profileId, authorId, 1, "Bad", null), null);
        feedbackAccessService.flagFeedback(feedback.id(), actorId, "Spam");

        doThrow(new RuntimeException("audit capture failed")).when(auditPort).captureUpdate(any(), any(), any());

        assertThatThrownBy(() -> feedbackAccessService.approveFeedback(feedback.id(), actorId))
                .isInstanceOf(RuntimeException.class)
                .hasMessage("audit capture failed");

        FeedbackDto reread = feedbackAccessService.findFeedbackById(feedback.id()).orElseThrow();
        assertThat(reread.moderationStatus()).isEqualTo(FeedbackModerationStatus.HIDDEN);
    }

    @Test
    void approveFeedback_newEntry_throwsNotModeratable() {
        Long authorId = newUser("Author9");
        Long profileId = newProviderProfile(newUser("Owner9"));
        Long actorId = newModerator("Moderator9");
        FeedbackDto feedback = feedbackAccessService.save(new FeedbackSaveDto(null, EntityType.PROVIDER_PROFILE, profileId, authorId, 1, "Bad", null), null);

        assertThatThrownBy(() -> feedbackAccessService.approveFeedback(feedback.id(), actorId))
                .isInstanceOf(FeedbackNotModeratableException.class);
        assertThat(feedbackAccessService.findFeedbackById(feedback.id()).orElseThrow().moderationStatus()).isEqualTo(FeedbackModerationStatus.NEW);
    }

    @Test
    void approveFeedback_newEntry_recordsNoAuditCapture() {
        Long authorId = newUser("Author13");
        Long profileId = newProviderProfile(newUser("Owner13"));
        Long actorId = newModerator("Moderator13");
        FeedbackDto feedback = feedbackAccessService.save(new FeedbackSaveDto(null, EntityType.PROVIDER_PROFILE, profileId, authorId, 1, "Bad", null), null);

        assertThatThrownBy(() -> feedbackAccessService.approveFeedback(feedback.id(), actorId))
                .isInstanceOf(FeedbackNotModeratableException.class);

        verify(auditPort, never()).captureUpdate(any(), any(), any());
    }

    @Test
    void confirmViolation_auditSnapshotKeepsTheReasonThatStaysStored() {
        Long authorId = newUser("Author14");
        Long ownerId = newUser("Owner14");
        Long profileId = newProviderProfile(ownerId);
        Long actorId = newModerator("Moderator14");
        FeedbackDto feedback = feedbackAccessService.save(new FeedbackSaveDto(null, EntityType.PROVIDER_PROFILE, profileId, authorId, 1, "Bad", null), null);
        FeedbackCommentDto comment = feedbackAccessService.saveComment(new FeedbackCommentSaveDto(null, feedback.id(), ownerId, "Reply", null), null);
        feedbackAccessService.flagFeedback(feedback.id(), actorId, "Spam");
        feedbackAccessService.flagComment(comment.id(), actorId, "Rude");

        feedbackAccessService.confirmFeedbackViolation(feedback.id(), actorId);
        feedbackAccessService.confirmCommentViolation(comment.id(), actorId);

        verify(auditPort).captureUpdate(feedback.id(), new FeedbackSnapshotDto(FeedbackModerationStatus.CONFIRMED_HIDDEN, "Spam"), actorId);
        verify(auditPort).captureUpdate(comment.id(), new FeedbackCommentSnapshotDto(FeedbackModerationStatus.CONFIRMED_HIDDEN, "Rude"), actorId);
        assertThat(feedbackAccessService.findFeedbackById(feedback.id()).orElseThrow().moderationReason()).isEqualTo("Spam");
    }

    @Test
    void confirmFeedbackViolation_alreadyConfirmed_throwsNotModeratable() {
        Long authorId = newUser("Author10");
        Long profileId = newProviderProfile(newUser("Owner10"));
        Long actorId = newModerator("Moderator10");
        FeedbackDto feedback = feedbackAccessService.save(new FeedbackSaveDto(null, EntityType.PROVIDER_PROFILE, profileId, authorId, 1, "Bad", null), null);
        feedbackAccessService.flagFeedback(feedback.id(), actorId, "Spam");
        feedbackAccessService.confirmFeedbackViolation(feedback.id(), actorId);

        assertThatThrownBy(() -> feedbackAccessService.confirmFeedbackViolation(feedback.id(), actorId))
                .isInstanceOf(FeedbackNotModeratableException.class);
        assertThat(feedbackAccessService.findFeedbackById(feedback.id()).orElseThrow().moderationStatus())
                .isEqualTo(FeedbackModerationStatus.CONFIRMED_HIDDEN);
    }

    @Test
    void approveFeedback_confirmedHidden_isAllowed() {
        Long authorId = newUser("Author11");
        Long profileId = newProviderProfile(newUser("Owner11"));
        Long actorId = newModerator("Moderator11");
        FeedbackDto feedback = feedbackAccessService.save(new FeedbackSaveDto(null, EntityType.PROVIDER_PROFILE, profileId, authorId, 1, "Bad", null), null);
        feedbackAccessService.flagFeedback(feedback.id(), actorId, "Spam");
        feedbackAccessService.confirmFeedbackViolation(feedback.id(), actorId);

        feedbackAccessService.approveFeedback(feedback.id(), actorId);

        assertThat(feedbackAccessService.findFeedbackById(feedback.id()).orElseThrow().moderationStatus()).isEqualTo(FeedbackModerationStatus.NEW);
    }

    @Test
    void findModerationQueue_nonPrivileged_isDenied() {
        Long plainUserId = newUser("PlainQueueReader");

        assertThatThrownBy(() -> feedbackAccessService.findModerationQueue(
                plainUserId, ModerationQueueFilterDto.empty(), Sort.unsorted(), 0, 20))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void approveFeedback_unknownId_throwsNotFound() {
        Long actorId = newModerator("Moderator12");

        assertThatThrownBy(() -> feedbackAccessService.approveFeedback(999999L, actorId))
                .isInstanceOf(NoSuchElementException.class);
    }

    @Test
    void rejectFeedback_auditCaptureThrows_rollsBackDeletion() {
        Long authorId = newUser("Author8");
        Long ownerId = newUser("Owner8");
        Long profileId = newProviderProfile(ownerId);
        Long actorId = newModerator("Moderator8");
        FeedbackDto feedback = feedbackAccessService.save(new FeedbackSaveDto(null, EntityType.PROVIDER_PROFILE, profileId, authorId, 1, "Bad", null), null);

        doThrow(new RuntimeException("audit capture failed")).when(auditPort).captureDeletion(any(), any(), any());

        assertThatThrownBy(() -> feedbackAccessService.rejectFeedback(feedback.id(), actorId))
                .isInstanceOf(RuntimeException.class)
                .hasMessage("audit capture failed");

        assertThat(feedbackAccessService.findFeedbackById(feedback.id())).isPresent();
    }
}
