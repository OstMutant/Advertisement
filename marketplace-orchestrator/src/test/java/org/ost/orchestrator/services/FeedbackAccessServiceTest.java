package org.ost.orchestrator.services;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ost.platform.audit.spi.AuditPort;
import org.ost.platform.core.ComponentFactory;
import org.ost.platform.core.OptionalComponentUnavailableException;
import org.ost.platform.core.model.EntityType;
import org.ost.platform.core.model.SqlPredicate;
import org.ost.platform.feedback.dto.FeedbackDto;
import org.ost.platform.feedback.dto.FeedbackSaveDto;
import org.ost.platform.feedback.dto.ModerationQueueFilterDto;
import org.ost.platform.feedback.dto.ModerationQueueItemDto;
import org.ost.platform.feedback.model.ModerationQueueItemType;
import org.ost.platform.feedback.spi.FeedbackPort;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Unit tests for {@link FeedbackAccessService}: without the feedback starter a read falls back to an empty result and a write lookup fails as unavailable. */
@ExtendWith(MockitoExtension.class)
class FeedbackAccessServiceTest {

    private static final Long PROFILE_ID = 7L;

    @Mock private TransactionTemplate tx;
    @Mock private ComponentFactory<FeedbackPort> feedbackPortFactory;
    @Mock private ComponentFactory<AuditPort> auditPortFactory;
    @Mock private UserActorNameService userActorNameService;
    @Mock private AuthorizationService authorizationService;
    @Mock private FeedbackPort feedbackPort;
    @Mock private PromotionRefreshService promotionRefreshService;

    private FeedbackAccessService service;

    @BeforeEach
    void setUp() {
        service = new FeedbackAccessService(tx, feedbackPortFactory, auditPortFactory, userActorNameService, authorizationService, promotionRefreshService);
    }

    @Test
    void deleteByEntity_portPresent_delegatesToPort() {
        doAnswer(inv -> {
            Consumer<FeedbackPort> consumer = inv.getArgument(0);
            consumer.accept(feedbackPort);
            return null;
        }).when(feedbackPortFactory).ifAvailable(any());

        service.deleteByEntity(EntityType.PROVIDER_PROFILE, PROFILE_ID);

        verify(feedbackPort).deleteByEntity(EntityType.PROVIDER_PROFILE, PROFILE_ID);
    }

    @Test
    void deleteByEntity_portAbsent_doesNothing() {
        service.deleteByEntity(EntityType.PROVIDER_PROFILE, PROFILE_ID);

        verify(feedbackPort, never()).deleteByEntity(any(), any());
    }

    @Test
    void count_portPresent_returnsPortCount() {
        when(feedbackPortFactory.findIfAvailable()).thenReturn(Optional.of(feedbackPort));
        when(feedbackPort.count(EntityType.PROVIDER_PROFILE, PROFILE_ID)).thenReturn(3);

        assertThat(service.count(EntityType.PROVIDER_PROFILE, PROFILE_ID)).isEqualTo(3);
    }

    @Test
    void count_portAbsent_returnsZero() {
        when(feedbackPortFactory.findIfAvailable()).thenReturn(Optional.empty());

        assertThat(service.count(EntityType.PROVIDER_PROFILE, PROFILE_ID)).isZero();
    }

    @Test
    void save_passesTheExistencePredicateThroughAndReportsTheChangeToPromotion() {
        FeedbackSaveDto dto = new FeedbackSaveDto(null, EntityType.PROVIDER_PROFILE, PROFILE_ID, 10L, 5, "Great", null);
        SqlPredicate entityExists = new SqlPredicate("EXISTS (SELECT 1 FROM provider_profile pp WHERE pp.id = f.entity_id FOR SHARE)", Map.of());
        FeedbackDto saved = org.mockito.Mockito.mock(FeedbackDto.class);
        when(saved.entityType()).thenReturn(EntityType.PROVIDER_PROFILE);
        when(saved.entityId()).thenReturn(PROFILE_ID);
        when(feedbackPortFactory.get()).thenReturn(feedbackPort);
        when(feedbackPort.save(dto, entityExists)).thenReturn(saved);

        assertThat(service.save(dto, entityExists)).isSameAs(saved);

        verify(promotionRefreshService).entityChanged(EntityType.PROVIDER_PROFILE, PROFILE_ID);
    }

    @Test
    void flagFeedback_reportsTheChangeOfTheReviewedEntityToPromotion() {
        Long feedbackId = 99L;
        FeedbackDto feedback = org.mockito.Mockito.mock(FeedbackDto.class);
        when(feedback.entityType()).thenReturn(EntityType.PROVIDER_PROFILE);
        when(feedback.entityId()).thenReturn(PROFILE_ID);
        when(feedbackPortFactory.get()).thenReturn(feedbackPort);
        when(feedbackPort.findFeedbackById(feedbackId)).thenReturn(Optional.of(feedback));

        service.flagFeedback(feedbackId, 10L, "Spam");

        verify(promotionRefreshService).entityChanged(EntityType.PROVIDER_PROFILE, PROFILE_ID);
    }

    @Test
    void findModerationQueue_authorWithoutResolvedName_keepsNullAuthorName() {
        Long authorId = 11L;
        ModerationQueueItemDto item = ModerationQueueItemDto.builder()
                .type(ModerationQueueItemType.FEEDBACK).id(99L).authorId(authorId).build();
        when(feedbackPortFactory.findIfAvailable()).thenReturn(Optional.of(feedbackPort));
        when(feedbackPort.findModerationQueue(any(), any(), anyInt(), anyInt())).thenReturn(List.of(item));
        when(userActorNameService.resolveNames(Set.of(authorId))).thenReturn(Map.of());
        when(feedbackPort.countModerationQueue(any())).thenReturn(1);

        FeedbackAccessService.ModerationQueuePage page = service.findModerationQueue(10L, ModerationQueueFilterDto.empty(), Sort.unsorted(), 0, 20);

        assertThat(page.items()).singleElement().extracting(ModerationQueueItemDto::getAuthorName).isNull();
    }
    @Test
    void writeLookups_portAbsent_failAsUnavailable() {
        when(feedbackPortFactory.get()).thenThrow(OptionalComponentUnavailableException.class);

        assertThatThrownBy(() -> service.findFeedbackByIdForWrite(1L)).isInstanceOf(OptionalComponentUnavailableException.class);
        assertThatThrownBy(() -> service.findCommentByIdForWrite(1L)).isInstanceOf(OptionalComponentUnavailableException.class);
        assertThatThrownBy(() -> service.findCommentByFeedbackForWrite(1L)).isInstanceOf(OptionalComponentUnavailableException.class);
    }
}
