package org.ost.integrationtests.level1.feedback;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ost.feedback.repository.FeedbackRepository;
import org.ost.feedback.services.FeedbackService;
import org.ost.platform.core.ComponentFactory;
import org.ost.platform.feedback.dto.ModerationQueueFilterDto;
import org.ost.platform.user.dto.UserDto;
import org.ost.platform.user.dto.UserFilterDto;
import org.ost.platform.user.model.Role;
import org.ost.platform.user.spi.UserPort;
import org.springframework.data.domain.Sort;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.LongStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The author lookup of the moderation queue pages through every matching user in a stable id order. */
@ExtendWith(MockitoExtension.class)
class FeedbackServiceAuthorLookupTest {

    private static final int PAGE_SIZE = 500;

    @Mock private FeedbackRepository repository;
    @Mock private ComponentFactory<UserPort> userPortFactory;
    @Mock private UserPort userPort;

    private FeedbackService service;

    @BeforeEach
    void setUp() {
        when(userPortFactory.findIfAvailable()).thenReturn(Optional.of(userPort));
        service = new FeedbackService(repository, userPortFactory);
    }

    private static List<UserDto> users(long fromId, long count) {
        return LongStream.range(fromId, fromId + count)
                .mapToObj(id -> new UserDto(id, "name " + id, "mail" + id + "@example.com", Role.USER, null, null, 1L))
                .toList();
    }

    @Test
    void findModerationQueue_authorName_asksForEveryPageSortedByUserId() {
        when(userPort.getFiltered(any(UserFilterDto.class), eq(0), eq(PAGE_SIZE), any(Sort.class))).thenReturn(users(1, PAGE_SIZE));
        when(userPort.getFiltered(any(UserFilterDto.class), eq(1), eq(PAGE_SIZE), any(Sort.class))).thenReturn(users(PAGE_SIZE + 1, 1));
        ModerationQueueFilterDto filter = ModerationQueueFilterDto.builder().authorName("anyone").build();

        service.findModerationQueue(filter, Sort.by("createdAt"), 0, 20);

        ArgumentCaptor<Sort> sort = ArgumentCaptor.forClass(Sort.class);
        verify(userPort, times(2)).getFiltered(any(UserFilterDto.class), anyInt(), eq(PAGE_SIZE), sort.capture());
        assertThat(sort.getAllValues()).containsOnly(Sort.by(Sort.Order.asc(UserDto.Fields.id)));
        ArgumentCaptor<Set<Long>> authorIds = ArgumentCaptor.captor();
        verify(repository).findModerationQueuePage(any(), any(), any(), authorIds.capture());
        assertThat(authorIds.getValue()).hasSize(PAGE_SIZE + 1).contains(1L, (long) PAGE_SIZE, PAGE_SIZE + 1L);
    }
}
