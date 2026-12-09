package org.ost.feedback.services;

import jakarta.validation.Valid;
import lombok.NonNull;
import lombok.extern.slf4j.Slf4j;
import org.ost.feedback.entity.Feedback;
import org.ost.feedback.entity.FeedbackComment;
import org.ost.feedback.entity.FeedbackContent;
import org.ost.feedback.repository.FeedbackRepository;
import org.ost.feedback.repository.FeedbackRepository.FeedbackCommentView;
import org.ost.feedback.repository.FeedbackRepository.FeedbackView;
import org.ost.platform.core.ComponentFactory;
import org.ost.platform.core.EditWindowClosedException;
import org.ost.platform.core.RateLimitDefinition;
import org.ost.platform.core.RateLimiter;
import org.ost.platform.core.SelfActionNotAllowedException;
import org.ost.platform.counter.spi.CounterPort;
import org.ost.platform.feedback.model.FeedbackHiddenException;
import org.ost.platform.feedback.model.FeedbackNotFlaggableException;
import org.ost.platform.feedback.model.FeedbackNotModeratableException;
import org.ost.platform.core.model.EntityType;
import org.ost.platform.core.model.SqlPredicate;
import org.ost.platform.feedback.dto.FeedbackAggregateDto;
import org.ost.platform.feedback.dto.FeedbackCommentDto;
import org.ost.platform.feedback.dto.FeedbackCommentSaveDto;
import org.ost.platform.feedback.dto.FeedbackDto;
import org.ost.platform.feedback.dto.FeedbackSaveDto;
import org.ost.platform.feedback.dto.ModerationQueueFilterDto;
import org.ost.platform.feedback.dto.ModerationQueueItemDto;
import org.ost.platform.feedback.model.FeedbackEditPolicy;
import org.ost.platform.feedback.model.FeedbackModerationStatus;
import org.ost.platform.feedback.model.ModerationQueueItemType;
import org.ost.platform.user.spi.UserPort;
import org.ost.sanitizer.HtmlSanitizer;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Feedback entries and their single reply: sanitization, edit window, per-day rate limits, aggregate upkeep, and flag/approve/confirm/reject moderation with its queue. */
@Slf4j
@Service
@Validated
public class FeedbackService {

    private static final RateLimitDefinition REVIEWS = new RateLimitDefinition("reviews", 10, Duration.ofDays(1));
    private static final RateLimitDefinition REPLIES = new RateLimitDefinition("replies", 30, Duration.ofDays(1));

    private final FeedbackRepository repository;
    private final ComponentFactory<UserPort> userPortFactory;
    private final RateLimiter feedbackRateLimiter;
    private final RateLimiter commentRateLimiter;

    public FeedbackService(@NonNull FeedbackRepository repository, @NonNull ComponentFactory<UserPort> userPortFactory,
                           @NonNull ComponentFactory<CounterPort> counterPorts) {
        this.repository = repository;
        this.userPortFactory = userPortFactory;
        this.feedbackRateLimiter = RateLimiter.of(REVIEWS, counterPorts);
        this.commentRateLimiter = RateLimiter.of(REPLIES, counterPorts);
    }

    private static final String FEEDBACK_PREFIX = "Feedback ";
    private static final String FEEDBACK_COMMENT_PREFIX = "FeedbackComment ";
    private static final String NOT_FOUND_SUFFIX = " not found";

    // ── Feedback ─────────────────────────────────────────────────────────────

    public List<FeedbackDto> findForEntity(@NonNull EntityType entityType, @NonNull Long entityId, int page, int size) {
        Pageable pageable = PageRequest.of(page, size);
        return toDtoPage(repository.findByEntity(entityType, entityId, pageable), FeedbackService::toDto);
    }

    public int count(@NonNull EntityType entityType, @NonNull Long entityId) {
        return repository.count(entityType, entityId);
    }

    public boolean existsByAuthor(@NonNull Long authorId, @NonNull EntityType entityType, @NonNull Long entityId) {
        return repository.findByAuthorAndEntity(authorId, entityType, entityId).isPresent();
    }

    @Transactional
    public FeedbackDto save(@NonNull @Valid FeedbackSaveDto dto, SqlPredicate entityExists) {
        String sanitizedText = HtmlSanitizer.sanitizeRequired(dto.feedbackText(), FeedbackSaveDto.TEXT_MAX_LENGTH);
        Feedback saved;
        Long contentId;
        EntityType effectiveEntityType;
        Long effectiveEntityId;
        if (dto.id() != null) {
            FeedbackView existing = repository.findViewById(dto.id())
                    .orElseThrow(() -> new NoSuchElementException(FEEDBACK_PREFIX + dto.id() + NOT_FOUND_SUFFIX));
            requireNotHidden(existing.moderationStatus(), FEEDBACK_PREFIX + existing.id());
            checkWithinEditWindow(existing.createdAt());
            FeedbackContent content = repository.saveContent(FeedbackContent.builder()
                    .id(existing.contentId())
                    .contentText(sanitizedText)
                    .moderationStatus(existing.moderationStatus())
                    .moderationReason(existing.moderationReason())
                    .createdAt(existing.createdAt())
                    .version(dto.version())
                    .build());
            contentId = content.getId();
            effectiveEntityType = existing.entityType();
            effectiveEntityId = existing.entityId();
            saved = Feedback.builder()
                    .id(existing.id())
                    .entityType(existing.entityType())
                    .entityId(existing.entityId())
                    .authorId(existing.authorId())
                    .contentId(contentId)
                    .build();
        } else {
            feedbackRateLimiter.checkAllowed(dto.authorId().toString(), "Too many feedback entries submitted today, try again tomorrow");
            FeedbackContent content = repository.saveContent(FeedbackContent.builder()
                    .contentText(sanitizedText)
                    .moderationStatus(FeedbackModerationStatus.NEW)
                    .build());
            contentId = content.getId();
            effectiveEntityType = dto.entityType();
            effectiveEntityId = dto.entityId();
            Feedback link = Feedback.builder()
                    .entityType(dto.entityType())
                    .entityId(dto.entityId())
                    .authorId(dto.authorId())
                    .contentId(contentId)
                    .build();
            saved = entityExists == null
                    ? repository.saveLink(link)
                    : repository.saveLinkIfEntityExists(link, entityExists)
                            .orElseThrow(() -> new NoSuchElementException(dto.entityType() + " " + dto.entityId() + NOT_FOUND_SUFFIX));
            feedbackRateLimiter.recordAttempt(dto.authorId().toString());
        }
        repository.upsertRating(saved.getId(), dto.rating());
        repository.upsertAggregate(effectiveEntityType, effectiveEntityId);
        return toDto(repository.findViewById(saved.getId())
                .orElseThrow(() -> new IllegalStateException(FEEDBACK_PREFIX + saved.getId() + NOT_FOUND_SUFFIX + " after save")));
    }

    public FeedbackAggregateDto getAggregate(@NonNull EntityType entityType, @NonNull Long entityId) {
        return repository.getAggregate(entityType, entityId)
                .map(a -> new FeedbackAggregateDto(a.getEntityType(), a.getEntityId(), a.getAvgRating(), a.getReviewCount()))
                .orElseGet(() -> new FeedbackAggregateDto(entityType, entityId, 0, 0));
    }

    public Set<Long> findEntityIdsWithRatingAtLeast(@NonNull EntityType entityType, double minAverage, int minReviews) {
        return repository.findEntityIdsWithRatingAtLeast(entityType, minAverage, minReviews);
    }

    public Optional<FeedbackDto> findFeedbackById(@NonNull Long feedbackId) {
        return repository.findViewById(feedbackId).map(FeedbackService::toDto);
    }

    // ── Comment (single reply) ──────────────────────────────────────────────

    public Optional<FeedbackCommentDto> findCommentByFeedback(@NonNull Long feedbackId) {
        return repository.findCommentByFeedback(feedbackId).map(FeedbackService::toCommentDto);
    }

    public Map<Long, FeedbackCommentDto> findCommentsByFeedbackIds(@NonNull Collection<Long> feedbackIds) {
        return repository.findCommentsByFeedbackIds(feedbackIds).entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, entry -> toCommentDto(entry.getValue())));
    }

    public Optional<FeedbackCommentDto> findCommentById(@NonNull Long commentId) {
        return repository.findCommentViewById(commentId).map(FeedbackService::toCommentDto);
    }

    public Set<Long> findExistingFeedbackIds(@NonNull Set<Long> ids) {
        return Set.copyOf(repository.findExistingFeedbackIds(ids.toArray(new Long[0])));
    }

    public Set<Long> findExistingCommentIds(@NonNull Set<Long> ids) {
        return Set.copyOf(repository.findExistingCommentIds(ids.toArray(new Long[0])));
    }

    @Transactional
    public FeedbackCommentDto saveComment(@NonNull @Valid FeedbackCommentSaveDto dto, SqlPredicate entityExists) {
        String sanitizedText = HtmlSanitizer.sanitizeRequired(dto.commentText(), FeedbackCommentSaveDto.TEXT_MAX_LENGTH);
        FeedbackComment saved;
        if (dto.id() != null) {
            FeedbackCommentView existing = repository.findCommentViewById(dto.id())
                    .orElseThrow(() -> new NoSuchElementException(FEEDBACK_COMMENT_PREFIX + dto.id() + NOT_FOUND_SUFFIX));
            requireNotHidden(existing.moderationStatus(), FEEDBACK_COMMENT_PREFIX + existing.id());
            checkWithinEditWindow(existing.createdAt());
            repository.saveContent(FeedbackContent.builder()
                    .id(existing.contentId())
                    .contentText(sanitizedText)
                    .moderationStatus(existing.moderationStatus())
                    .moderationReason(existing.moderationReason())
                    .createdAt(existing.createdAt())
                    .version(dto.version())
                    .build());
            saved = FeedbackComment.builder()
                    .id(existing.id())
                    .contentId(existing.contentId())
                    .authorId(existing.authorId())
                    .feedbackId(existing.feedbackId())
                    .build();
        } else {
            commentRateLimiter.checkAllowed(dto.authorId().toString(), "Too many comments submitted today, try again tomorrow");
            FeedbackContent content = repository.saveContent(FeedbackContent.builder()
                    .contentText(sanitizedText)
                    .moderationStatus(FeedbackModerationStatus.NEW)
                    .build());
            FeedbackComment link = FeedbackComment.builder()
                    .contentId(content.getId())
                    .authorId(dto.authorId())
                    .feedbackId(dto.feedbackId())
                    .build();
            saved = entityExists == null
                    ? repository.saveCommentLink(link)
                    : repository.saveCommentLinkIfEntityExists(link, entityExists)
                            .orElseThrow(() -> new NoSuchElementException(FEEDBACK_PREFIX + dto.feedbackId() + NOT_FOUND_SUFFIX));
            commentRateLimiter.recordAttempt(dto.authorId().toString());
        }
        FeedbackCommentView savedView = repository.findCommentViewById(saved.getId())
                .orElseThrow(() -> new IllegalStateException(FEEDBACK_COMMENT_PREFIX + saved.getId() + NOT_FOUND_SUFFIX + " after save"));
        return toCommentDto(savedView);
    }

    @Transactional
    public void deleteComment(@NonNull Long commentId) {
        FeedbackCommentView existing = repository.findCommentViewById(commentId)
                .orElseThrow(() -> new NoSuchElementException(FEEDBACK_COMMENT_PREFIX + commentId + NOT_FOUND_SUFFIX));
        requireNotHidden(existing.moderationStatus(), FEEDBACK_COMMENT_PREFIX + existing.id());
        checkWithinEditWindow(existing.createdAt());
        repository.deleteCommentHard(commentId, existing.contentId());
    }

    // ── Moderation ───────────────────────────────────────────────────────────

    @Transactional
    public void flagFeedback(@NonNull Long feedbackId, @NonNull Long actorId, @NonNull String reason) {
        FeedbackView existing = repository.findViewById(feedbackId)
                .orElseThrow(() -> new NoSuchElementException(FEEDBACK_PREFIX + feedbackId + NOT_FOUND_SUFFIX));
        if (existing.authorId().equals(actorId)) {
            throw new SelfActionNotAllowedException("Cannot flag your own feedback entry");
        }
        if (repository.flagContent(existing.contentId(), reason) == 0) {
            throw new FeedbackNotFlaggableException(FEEDBACK_PREFIX + feedbackId + " is already hidden or reviewed");
        }
        repository.upsertAggregate(existing.entityType(), existing.entityId());
    }

    @Transactional
    public void flagComment(@NonNull Long commentId, @NonNull Long actorId, @NonNull String reason) {
        FeedbackCommentView existing = repository.findCommentViewById(commentId)
                .orElseThrow(() -> new NoSuchElementException(FEEDBACK_COMMENT_PREFIX + commentId + NOT_FOUND_SUFFIX));
        if (existing.authorId().equals(actorId)) {
            throw new SelfActionNotAllowedException("Cannot flag your own comment");
        }
        if (repository.flagContent(existing.contentId(), reason) == 0) {
            throw new FeedbackNotFlaggableException("Comment " + commentId + " is already hidden or reviewed");
        }
    }

    @Transactional
    public void approveFeedback(@NonNull Long feedbackId) {
        FeedbackView existing = repository.findViewById(feedbackId)
                .orElseThrow(() -> new NoSuchElementException(FEEDBACK_PREFIX + feedbackId + NOT_FOUND_SUFFIX));
        if (repository.transitionModerationStatus(existing.contentId(),
                EnumSet.of(FeedbackModerationStatus.HIDDEN, FeedbackModerationStatus.CONFIRMED_HIDDEN),
                FeedbackModerationStatus.NEW) == 0) {
            throw new FeedbackNotModeratableException(FEEDBACK_PREFIX + feedbackId + " is not awaiting a moderation decision");
        }
        repository.upsertAggregate(existing.entityType(), existing.entityId());
    }

    @Transactional
    public void approveComment(@NonNull Long commentId) {
        FeedbackCommentView existing = repository.findCommentViewById(commentId)
                .orElseThrow(() -> new NoSuchElementException(FEEDBACK_COMMENT_PREFIX + commentId + NOT_FOUND_SUFFIX));
        if (repository.transitionModerationStatus(existing.contentId(),
                EnumSet.of(FeedbackModerationStatus.HIDDEN, FeedbackModerationStatus.CONFIRMED_HIDDEN),
                FeedbackModerationStatus.NEW) == 0) {
            throw new FeedbackNotModeratableException("Comment " + commentId + " is not awaiting a moderation decision");
        }
    }

    @Transactional
    public void confirmFeedbackViolation(@NonNull Long feedbackId) {
        FeedbackView existing = repository.findViewById(feedbackId)
                .orElseThrow(() -> new NoSuchElementException(FEEDBACK_PREFIX + feedbackId + NOT_FOUND_SUFFIX));
        if (repository.transitionModerationStatus(existing.contentId(),
                EnumSet.of(FeedbackModerationStatus.HIDDEN),
                FeedbackModerationStatus.CONFIRMED_HIDDEN) == 0) {
            throw new FeedbackNotModeratableException(FEEDBACK_PREFIX + feedbackId + " is not awaiting a moderation decision");
        }
    }

    @Transactional
    public void confirmCommentViolation(@NonNull Long commentId) {
        FeedbackCommentView existing = repository.findCommentViewById(commentId)
                .orElseThrow(() -> new NoSuchElementException(FEEDBACK_COMMENT_PREFIX + commentId + NOT_FOUND_SUFFIX));
        if (repository.transitionModerationStatus(existing.contentId(),
                EnumSet.of(FeedbackModerationStatus.HIDDEN),
                FeedbackModerationStatus.CONFIRMED_HIDDEN) == 0) {
            throw new FeedbackNotModeratableException("Comment " + commentId + " is not awaiting a moderation decision");
        }
    }

    @Transactional
    public void rejectFeedback(@NonNull Long feedbackId) {
        FeedbackView existing = repository.findViewById(feedbackId)
                .orElseThrow(() -> new NoSuchElementException(FEEDBACK_PREFIX + feedbackId + NOT_FOUND_SUFFIX));
        repository.deleteFeedbackHard(feedbackId, existing.contentId());
        repository.upsertAggregate(existing.entityType(), existing.entityId());
    }

    /** Admin reject bypasses the edit window {@link #deleteComment} enforces. */
    @Transactional
    public void rejectComment(@NonNull Long commentId) {
        FeedbackCommentView existing = repository.findCommentViewById(commentId)
                .orElseThrow(() -> new NoSuchElementException(FEEDBACK_COMMENT_PREFIX + commentId + NOT_FOUND_SUFFIX));
        repository.deleteCommentHard(commentId, existing.contentId());
    }

    @Transactional
    public void deleteByEntity(@NonNull EntityType entityType, @NonNull Long entityId) {
        repository.deleteByEntity(entityType, entityId);
    }

    @Transactional(readOnly = true)
    public List<FeedbackDto> findHiddenFeedback(@NonNull Pageable pageable) {
        return toDtoPage(repository.findHiddenFeedback(pageable), FeedbackService::toDto);
    }

    @Transactional(readOnly = true)
    public List<FeedbackCommentDto> findHiddenComments(@NonNull Pageable pageable) {
        return toDtoPage(repository.findHiddenComments(pageable), FeedbackService::toCommentDto);
    }

    @Transactional(readOnly = true)
    public List<FeedbackDto> findConfirmedViolationFeedback(@NonNull Pageable pageable) {
        return toDtoPage(repository.findConfirmedViolationFeedback(pageable), FeedbackService::toDto);
    }

    @Transactional(readOnly = true)
    public List<FeedbackCommentDto> findConfirmedViolationComments(@NonNull Pageable pageable) {
        return toDtoPage(repository.findConfirmedViolationComments(pageable), FeedbackService::toCommentDto);
    }

    public List<ModerationQueueItemDto> findModerationQueue(@NonNull ModerationQueueFilterDto filter, @NonNull Sort sort, int page, int size) {
        Optional<Set<Long>> authorIdsFilter = resolveAuthorIdsFilter(filter.getAuthorName());
        if (authorIdsFilter.filter(Set::isEmpty).isPresent()) {
            return List.of();
        }
        return repository.findModerationQueuePage(filter, sort, PageRequest.of(page, size, sort), authorIdsFilter.orElse(null))
                .stream().map(FeedbackService::toQueueItemDto).toList();
    }

    public int countModerationQueue(@NonNull ModerationQueueFilterDto filter) {
        Optional<Set<Long>> authorIdsFilter = resolveAuthorIdsFilter(filter.getAuthorName());
        if (authorIdsFilter.filter(Set::isEmpty).isPresent()) {
            return 0;
        }
        return (int) repository.countModerationQueue(filter, authorIdsFilter.orElse(null));
    }

    /** Empty Optional means no author restriction (blank name); a present Set holds the id of every account whose name matches, deleted accounts included, and is empty when no user starter is present. */
    private Optional<Set<Long>> resolveAuthorIdsFilter(String authorName) {
        if (authorName == null || authorName.isBlank()) return Optional.empty();
        return Optional.of(userPortFactory.findIfAvailable()
                .map(p -> p.findIdsByName(authorName))
                .orElseGet(Set::of));
    }

    private static ModerationQueueItemDto toQueueItemDto(FeedbackRepository.ModerationQueueRow row) {
        return ModerationQueueItemDto.builder()
                .type(ModerationQueueItemType.valueOf(row.itemType()))
                .id(row.id())
                .entityId(row.entityId())
                .contentText(row.contentText())
                .rating(row.rating())
                .moderationReason(row.moderationReason())
                .authorId(row.authorId())
                .authorName(null)
                .createdAt(row.createdAt())
                .moderationStatus(row.moderationStatus())
                .build();
    }

    private static <R, D> List<D> toDtoPage(List<R> rows, Function<R, D> mapper) {
        return rows.stream().map(mapper).toList();
    }

    // ── Shared helpers ───────────────────────────────────────────────────────

    private static void requireNotHidden(FeedbackModerationStatus status, String subject) {
        if (status.isHidden()) {
            throw new FeedbackHiddenException(subject + " is hidden and cannot be changed");
        }
    }

    private static void checkWithinEditWindow(Instant createdAt) {
        if (createdAt != null && Instant.now().isAfter(createdAt.plus(FeedbackEditPolicy.MAX_EDIT_AGE))) {
            throw new EditWindowClosedException("Edit window has closed");
        }
    }

    private static FeedbackDto toDto(FeedbackView view) {
        return new FeedbackDto(view.id(), view.entityType(), view.entityId(), view.authorId(),
                view.rating(), view.feedbackText(), view.moderationStatus(), view.moderationReason(),
                view.createdAt(), view.updatedAt(), view.version());
    }

    private static FeedbackCommentDto toCommentDto(FeedbackCommentView view) {
        return new FeedbackCommentDto(view.id(), view.feedbackId(), view.authorId(),
                view.commentText(), view.moderationStatus(), view.moderationReason(),
                view.createdAt(), view.updatedAt(), view.version());
    }
}
