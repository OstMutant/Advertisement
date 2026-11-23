package org.ost.feedback.spi;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.ost.feedback.services.FeedbackService;
import org.ost.platform.core.model.EntityType;
import org.ost.platform.core.model.SqlPredicate;
import org.ost.platform.feedback.dto.FeedbackAggregateDto;
import org.ost.platform.feedback.dto.FeedbackCommentDto;
import org.ost.platform.feedback.dto.FeedbackCommentSaveDto;
import org.ost.platform.feedback.dto.FeedbackDto;
import org.ost.platform.feedback.dto.FeedbackSaveDto;
import org.ost.platform.feedback.dto.ModerationQueueFilterDto;
import org.ost.platform.feedback.dto.ModerationQueueItemDto;
import org.ost.platform.feedback.spi.FeedbackPort;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Pure delegation to {@link FeedbackService} -- no business logic of its own, per this project's {@code *PortImpl} convention. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FeedbackPortImpl implements FeedbackPort {

    private final FeedbackService service;

    @Override
    public List<FeedbackDto> findByEntity(@NonNull EntityType entityType, @NonNull Long entityId, int page, int size) {
        return service.findForEntity(entityType, entityId, page, size);
    }

    @Override
    public int count(@NonNull EntityType entityType, @NonNull Long entityId) {
        return service.count(entityType, entityId);
    }

    @Override
    public boolean existsByAuthor(@NonNull Long authorId, @NonNull EntityType entityType, @NonNull Long entityId) {
        return service.existsByAuthor(authorId, entityType, entityId);
    }

    @Override
    @Transactional
    public FeedbackDto save(@NonNull FeedbackSaveDto dto, SqlPredicate entityExists) {
        return service.save(dto, entityExists);
    }

    @Override
    public FeedbackAggregateDto getAggregate(@NonNull EntityType entityType, @NonNull Long entityId) {
        return service.getAggregate(entityType, entityId);
    }

    @Override
    public Set<Long> findEntityIdsWithRatingAtLeast(@NonNull EntityType entityType, double minAverage, int minReviews) {
        return service.findEntityIdsWithRatingAtLeast(entityType, minAverage, minReviews);
    }

    @Override
    public Optional<FeedbackCommentDto> findCommentByFeedback(@NonNull Long feedbackId) {
        return service.findCommentByFeedback(feedbackId);
    }

    @Override
    public Map<Long, FeedbackCommentDto> findCommentsByFeedbackIds(@NonNull Collection<Long> feedbackIds) {
        return service.findCommentsByFeedbackIds(feedbackIds);
    }

    @Override
    @Transactional
    public FeedbackCommentDto saveComment(@NonNull FeedbackCommentSaveDto dto, SqlPredicate entityExists) {
        return service.saveComment(dto, entityExists);
    }

    @Override
    @Transactional
    public void deleteComment(@NonNull Long commentId) {
        service.deleteComment(commentId);
    }

    @Override
    @Transactional
    public void flagFeedback(@NonNull Long feedbackId, @NonNull Long actorId, @NonNull String reason) {
        service.flagFeedback(feedbackId, actorId, reason);
    }

    @Override
    @Transactional
    public void flagComment(@NonNull Long commentId, @NonNull Long actorId, @NonNull String reason) {
        service.flagComment(commentId, actorId, reason);
    }

    @Override
    @Transactional
    public void approveFeedback(@NonNull Long feedbackId) {
        service.approveFeedback(feedbackId);
    }

    @Override
    @Transactional
    public void approveComment(@NonNull Long commentId) {
        service.approveComment(commentId);
    }

    @Override
    @Transactional
    public void confirmFeedbackViolation(@NonNull Long feedbackId) {
        service.confirmFeedbackViolation(feedbackId);
    }

    @Override
    @Transactional
    public void confirmCommentViolation(@NonNull Long commentId) {
        service.confirmCommentViolation(commentId);
    }

    @Override
    @Transactional
    public void rejectFeedback(@NonNull Long feedbackId) {
        service.rejectFeedback(feedbackId);
    }

    @Override
    @Transactional
    public void rejectComment(@NonNull Long commentId) {
        service.rejectComment(commentId);
    }

    @Override
    @Transactional
    public void deleteByEntity(@NonNull EntityType entityType, @NonNull Long entityId) {
        service.deleteByEntity(entityType, entityId);
    }

    @Override
    public List<FeedbackDto> findHiddenFeedback(@NonNull Pageable pageable) {
        return service.findHiddenFeedback(pageable);
    }

    @Override
    public List<FeedbackCommentDto> findHiddenComments(@NonNull Pageable pageable) {
        return service.findHiddenComments(pageable);
    }

    @Override
    public List<FeedbackDto> findConfirmedViolationFeedback(@NonNull Pageable pageable) {
        return service.findConfirmedViolationFeedback(pageable);
    }

    @Override
    public List<FeedbackCommentDto> findConfirmedViolationComments(@NonNull Pageable pageable) {
        return service.findConfirmedViolationComments(pageable);
    }

    @Override
    public Optional<FeedbackDto> findFeedbackById(@NonNull Long feedbackId) {
        return service.findFeedbackById(feedbackId);
    }

    @Override
    public Optional<FeedbackCommentDto> findCommentById(@NonNull Long commentId) {
        return service.findCommentById(commentId);
    }

    @Override
    public List<ModerationQueueItemDto> findModerationQueue(@NonNull ModerationQueueFilterDto filter, @NonNull Sort sort, int page, int size) {
        return service.findModerationQueue(filter, sort, page, size);
    }

    @Override
    public int countModerationQueue(@NonNull ModerationQueueFilterDto filter) {
        return service.countModerationQueue(filter);
    }

    @Override
    public Set<Long> findExistingFeedbackIds(@NonNull Set<Long> ids) {
        return service.findExistingFeedbackIds(ids);
    }

    @Override
    public Set<Long> findExistingCommentIds(@NonNull Set<Long> ids) {
        return service.findExistingCommentIds(ids);
    }
}
