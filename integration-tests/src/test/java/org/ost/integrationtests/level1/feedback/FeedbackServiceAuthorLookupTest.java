package org.ost.integrationtests.level1.feedback;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ost.feedback.repository.FeedbackRepository;
import org.ost.feedback.services.FeedbackService;
import org.ost.integrationtests.support.CounterPorts;
import org.ost.platform.core.ComponentFactory;
import org.ost.platform.feedback.dto.ModerationQueueFilterDto;
import org.ost.platform.user.spi.UserPort;
import org.springframework.data.domain.Sort;

import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The author search of the moderation queue asks the user port for the ids of every account of that name, deleted ones included. */
@ExtendWith(MockitoExtension.class)
class FeedbackServiceAuthorLookupTest {

    @Mock private FeedbackRepository repository;
    @Mock private ComponentFactory<UserPort> userPortFactory;
    @Mock private UserPort userPort;

    private FeedbackService service;

    @BeforeEach
    void setUp() {
        when(userPortFactory.findIfAvailable()).thenReturn(Optional.of(userPort));
        service = new FeedbackService(repository, userPortFactory, CounterPorts.none());
    }

    @Test
    void findModerationQueue_authorName_filtersByTheIdsTheUserPortReturnsForThatName() {
        when(userPort.findIdsByName("anyone")).thenReturn(Set.of(1L, 2L, 3L));
        ModerationQueueFilterDto filter = ModerationQueueFilterDto.builder().authorName("anyone").build();

        service.findModerationQueue(filter, Sort.by("createdAt"), 0, 20);

        ArgumentCaptor<Set<Long>> authorIds = ArgumentCaptor.captor();
        verify(repository).findModerationQueuePage(any(), any(), any(), authorIds.capture());
        assertThat(authorIds.getValue()).containsExactlyInAnyOrder(1L, 2L, 3L);
    }
}
