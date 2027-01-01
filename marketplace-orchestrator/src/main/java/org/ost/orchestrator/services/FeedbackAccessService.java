package org.ost.orchestrator.services;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.ost.platform.audit.spi.AuditPort;
import org.ost.platform.core.ComponentFactory;
import org.ost.platform.core.model.EntityType;
import org.ost.platform.core.model.SqlPredicate;
import org.ost.platform.feedback.dto.FeedbackAggregateDto;
import org.ost.platform.feedback.dto.FeedbackCommentDto;
import org.ost.platform.feedback.dto.FeedbackCommentSaveDto;
import org.ost.platform.feedback.dto.FeedbackCommentSnapshotDto;
import org.ost.platform.feedback.dto.FeedbackDto;
import org.ost.platform.feedback.dto.FeedbackSaveDto;
import org.ost.platform.feedback.dto.FeedbackSnapshotDto;
import org.ost.platform.feedback.dto.ModerationQueueFilterDto;
import org.ost.platform.feedback.dto.ModerationQueueItemDto;
import org.ost.platform.feedback.model.ModerationQueueItemType;
import org.ost.platform.feedback.model.FeedbackModerationStatus;
import org.ost.platform.feedback.spi.FeedbackPort;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** Wraps {@link FeedbackPort} for the UI and REST adapters; reads degrade gracefully when feedback-spring-boot-starter is absent, writes require it. */
@Service
@RequiredArgsConstructor
public class FeedbackAccessService {

    private static final String FEEDBACK_PREFIX = "Feedback ";
    private static final String FEEDBACK_COMMENT_PREFIX = "FeedbackComment ";
    private static final String NOT_FOUND_SUFFIX = " not found";

    private final TransactionTemplate            tx;
    private final ComponentFactory<FeedbackPort> feedbackPortFactory;
    private final ComponentFactory<AuditPort>    auditPortFactory;
    private final UserActorNameService           userActorNameService;
    private final AuthorizationService           authorizationService;
    private final PromotionRefreshService        promotionRefreshService;

    public List<FeedbackDto> findForEntity(@NonNull EntityType entityType, @NonNull Long entityId, int page, int size) {
        return feedbackPortFactory.findIfAvailable()
                .map(port -> port.findByEntity(entityType, entityId, page, size))
                .orElse(List.of());
    }

    public int count(@NonNull EntityType entityType, @NonNull Long entityId) {
        return feedbackPortFactory.findIfAvailable()
                .map(port -> port.count(entityType, entityId))
                .orElse(0);
    }

    public boolean hasFeedbackBy(@NonNull Long authorId, @NonNull EntityType entityType, @NonNull Long entityId) {
        return feedbackPortFactory.findIfAvailable()
                .map(port -> port.existsByAuthor(authorId, entityType, entityId))
                .orElse(false);
    }

    public FeedbackAggregateDto getAggregate(@NonNull EntityType entityType, @NonNull Long entityId) {
        return feedbackPortFactory.findIfAvailable()
                .map(port -> port.getAggregate(entityType, entityId))
                .orElse(new FeedbackAggregateDto(entityType, entityId, 0, 0));
    }

    public FeedbackDto save(@NonNull FeedbackSaveDto dto, SqlPredicate entityExists) {
        FeedbackDto saved = feedbackPortFactory.get().save(dto, entityExists);
        promotionRefreshService.entityChanged(saved.entityType(), saved.entityId());
        return saved;
    }

    public boolean isAvailable() {
        return feedbackPortFactory.findIfAvailable().isPresent();
    }

    public Optional<FeedbackDto> findFeedbackById(@NonNull Long feedbackId) {
        return feedbackPortFactory.findIfAvailable().flatMap(port -> port.findFeedbackById(feedbackId));
    }

    /** The lookup of a write path: without the feedback starter it fails as unavailable instead of answering empty. */
    public Optional<FeedbackDto> findFeedbackByIdForWrite(@NonNull Long feedbackId) {
        return feedbackPortFactory.get().findFeedbackById(feedbackId);
    }

    public Optional<FeedbackCommentDto> findCommentByFeedback(@NonNull Long feedbackId) {
        return feedbackPortFactory.findIfAvailable().flatMap(port -> port.findCommentByFeedback(feedbackId));
    }

    /** The lookup of a write path: without the feedback starter it fails as unavailable instead of answering empty. */
    public Optional<FeedbackCommentDto> findCommentByFeedbackForWrite(@NonNull Long feedbackId) {
        return feedbackPortFactory.get().findCommentByFeedback(feedbackId);
    }

    public Map<Long, FeedbackCommentDto> findCommentsByFeedbackIds(@NonNull Collection<Long> feedbackIds) {
        return feedbackPortFactory.findIfAvailable().map(port -> port.findCommentsByFeedbackIds(feedbackIds)).orElse(Map.of());
    }

    public Optional<FeedbackCommentDto> findCommentById(@NonNull Long commentId) {
        return feedbackPortFactory.findIfAvailable().flatMap(port -> port.findCommentById(commentId));
    }

    /** The lookup of a write path: without the feedback starter it fails as unavailable instead of answering empty. */
    public Optional<FeedbackCommentDto> findCommentByIdForWrite(@NonNull Long commentId) {
        return feedbackPortFactory.get().findCommentById(commentId);
    }

    public FeedbackCommentDto saveComment(@NonNull FeedbackCommentSaveDto dto, SqlPredicate entityExists) {
        return feedbackPortFactory.get().saveComment(dto, entityExists);
    }

    public void deleteComment(@NonNull Long commentId) {
        feedbackPortFactory.get().deleteComment(commentId);
    }

    /** Removes the entity's reviews, replies, ratings and rating summary without touching its promotion placements -- the caller removes those. */
    public void deleteByEntity(@NonNull EntityType entityType, @NonNull Long entityId) {
        feedbackPortFactory.ifAvailable(port -> port.deleteByEntity(entityType, entityId));
    }

    public Map<Long, String> resolveAuthorNames(@NonNull Set<Long> authorIds) {
        return userActorNameService.resolveNames(authorIds);
    }

    public List<FeedbackDto> findHiddenFeedback(@NonNull Long actingUserId, @NonNull Pageable pageable) {
        authorizationService.requireIsPrivileged(actingUserId);
        return feedbackPortFactory.findIfAvailable()
                .map(port -> port.findHiddenFeedback(pageable))
                .orElse(List.of());
    }

    public List<FeedbackCommentDto> findHiddenComments(@NonNull Long actingUserId, @NonNull Pageable pageable) {
        authorizationService.requireIsPrivileged(actingUserId);
        return feedbackPortFactory.findIfAvailable()
                .map(port -> port.findHiddenComments(pageable))
                .orElse(List.of());
    }

    public List<FeedbackDto> findConfirmedViolationFeedback(@NonNull Long actingUserId, @NonNull Pageable pageable) {
        authorizationService.requireIsPrivileged(actingUserId);
        return feedbackPortFactory.findIfAvailable()
                .map(port -> port.findConfirmedViolationFeedback(pageable))
                .orElse(List.of());
    }

    public List<FeedbackCommentDto> findConfirmedViolationComments(@NonNull Long actingUserId, @NonNull Pageable pageable) {
        authorizationService.requireIsPrivileged(actingUserId);
        return feedbackPortFactory.findIfAvailable()
                .map(port -> port.findConfirmedViolationComments(pageable))
                .orElse(List.of());
    }

    /** One page of the merged moderation queue, filtered/sorted/paged entirely in SQL by the feedback starter -- author names resolved here for just this page's authors (display composition stays in this layer, not the starter). */
    public record ModerationQueuePage(List<ModerationQueueItemDto> items, int totalCount) {}

    public ModerationQueuePage findModerationQueue(@NonNull Long actingUserId, @NonNull ModerationQueueFilterDto filter, @NonNull Sort sort, int page, int size) {
        authorizationService.requireIsPrivileged(actingUserId);
        List<ModerationQueueItemDto> items = feedbackPortFactory.findIfAvailable()
                .map(port -> port.findModerationQueue(filter, sort, page, size))
                .orElse(List.of());
        Set<Long> authorIds = items.stream().map(ModerationQueueItemDto::getAuthorId).collect(Collectors.toSet());
        Map<Long, String> names = authorIds.isEmpty() ? Map.of() : resolveAuthorNames(authorIds);
        List<ModerationQueueItemDto> enriched = items.stream()
                .map(item -> item.toBuilder().authorName(names.get(item.getAuthorId())).build())
                .toList();
        int total = feedbackPortFactory.findIfAvailable().map(port -> port.countModerationQueue(filter)).orElse(0);
        return new ModerationQueuePage(enriched, total);
    }

    public void flagFeedback(@NonNull Long feedbackId, @NonNull Long actorId, @NonNull String reason) {
        tx.executeWithoutResult(status -> {
            feedbackPortFactory.get().flagFeedback(feedbackId, actorId, reason);
            auditPortFactory.ifAvailable(p -> p.captureUpdate(feedbackId, new FeedbackSnapshotDto(FeedbackModerationStatus.HIDDEN, reason), actorId));
        });
        refreshPromotionOf(feedbackId);
    }

    public void flagComment(@NonNull Long commentId, @NonNull Long actorId, @NonNull String reason) {
        tx.executeWithoutResult(status -> {
            feedbackPortFactory.get().flagComment(commentId, actorId, reason);
            auditPortFactory.ifAvailable(p -> p.captureUpdate(commentId, new FeedbackCommentSnapshotDto(FeedbackModerationStatus.HIDDEN, reason), actorId));
        });
    }

    public void approveFeedback(@NonNull Long feedbackId, @NonNull Long actorId) {
        authorizationService.requireIsPrivileged(actorId);
        tx.executeWithoutResult(status -> {
            feedbackPortFactory.get().approveFeedback(feedbackId);
            auditPortFactory.ifAvailable(p -> p.captureUpdate(feedbackId, new FeedbackSnapshotDto(FeedbackModerationStatus.NEW, null), actorId));
        });
        refreshPromotionOf(feedbackId);
    }

    public void approveComment(@NonNull Long commentId, @NonNull Long actorId) {
        authorizationService.requireIsPrivileged(actorId);
        tx.executeWithoutResult(status -> {
            feedbackPortFactory.get().approveComment(commentId);
            auditPortFactory.ifAvailable(p -> p.captureUpdate(commentId, new FeedbackCommentSnapshotDto(FeedbackModerationStatus.NEW, null), actorId));
        });
    }

    public void confirmFeedbackViolation(@NonNull Long feedbackId, @NonNull Long actorId) {
        authorizationService.requireIsPrivileged(actorId);
        tx.executeWithoutResult(status -> {
            feedbackPortFactory.get().confirmFeedbackViolation(feedbackId);
            String reason = feedbackPortFactory.get().findFeedbackById(feedbackId).map(FeedbackDto::moderationReason).orElse(null);
            auditPortFactory.ifAvailable(p -> p.captureUpdate(feedbackId, new FeedbackSnapshotDto(FeedbackModerationStatus.CONFIRMED_HIDDEN, reason), actorId));
        });
        refreshPromotionOf(feedbackId);
    }

    public void confirmCommentViolation(@NonNull Long commentId, @NonNull Long actorId) {
        authorizationService.requireIsPrivileged(actorId);
        tx.executeWithoutResult(status -> {
            feedbackPortFactory.get().confirmCommentViolation(commentId);
            String reason = feedbackPortFactory.get().findCommentById(commentId).map(FeedbackCommentDto::moderationReason).orElse(null);
            auditPortFactory.ifAvailable(p -> p.captureUpdate(commentId, new FeedbackCommentSnapshotDto(FeedbackModerationStatus.CONFIRMED_HIDDEN, reason), actorId));
        });
    }

    public void rejectFeedback(@NonNull Long feedbackId, @NonNull Long actorId) {
        authorizationService.requireIsPrivileged(actorId);
        FeedbackDto rejected = tx.execute(status -> {
            FeedbackDto existing = feedbackPortFactory.get().findFeedbackById(feedbackId)
                    .orElseThrow(() -> new NoSuchElementException(FEEDBACK_PREFIX + feedbackId + NOT_FOUND_SUFFIX));
            FeedbackSnapshotDto snapshot = new FeedbackSnapshotDto(existing.moderationStatus(), existing.moderationReason());
            feedbackPortFactory.get().rejectFeedback(feedbackId);
            auditPortFactory.ifAvailable(p -> p.captureDeletion(feedbackId, snapshot, actorId));
            return existing;
        });
        promotionRefreshService.entityChanged(rejected.entityType(), rejected.entityId());
    }

    public void rejectComment(@NonNull Long commentId, @NonNull Long actorId) {
        authorizationService.requireIsPrivileged(actorId);
        tx.executeWithoutResult(status -> {
            FeedbackCommentDto existing = feedbackPortFactory.get().findCommentById(commentId)
                    .orElseThrow(() -> new NoSuchElementException(FEEDBACK_COMMENT_PREFIX + commentId + NOT_FOUND_SUFFIX));
            FeedbackCommentSnapshotDto snapshot = new FeedbackCommentSnapshotDto(existing.moderationStatus(), existing.moderationReason());
            feedbackPortFactory.get().rejectComment(commentId);
            auditPortFactory.ifAvailable(p -> p.captureDeletion(commentId, snapshot, actorId));
        });
    }

    private void refreshPromotionOf(Long feedbackId) {
        feedbackPortFactory.get().findFeedbackById(feedbackId)
                .ifPresent(feedback -> promotionRefreshService.entityChanged(feedback.entityType(), feedback.entityId()));
    }
}
