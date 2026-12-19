package org.ost.marketplace.ui.views.main.tabs.moderation;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.server.VaadinSession;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ost.marketplace.services.i18n.I18nKey;
import org.ost.marketplace.services.i18n.I18nService;
import org.ost.marketplace.services.security.AccessEvaluator;
import org.ost.marketplace.ui.query.QueryBlock;
import org.ost.marketplace.ui.query.QueryStatusBar;
import org.ost.platform.providerprofile.dto.ProviderProfileDto;
import org.ost.marketplace.ui.query.utils.TimeZoneUtil;
import org.ost.marketplace.ui.views.components.PaginationBar;
import org.ost.marketplace.ui.views.services.NotificationService;
import org.ost.marketplace.ui.views.services.pagination.SettingsPaginationBinding;
import org.ost.orchestrator.services.FeedbackAccessService;
import org.ost.orchestrator.services.ProviderProfileDisplayEnrichmentService;
import org.ost.orchestrator.services.ProviderProfileReadService;
import org.ost.platform.feedback.dto.ModerationQueueFilterDto;
import org.ost.platform.feedback.dto.ModerationQueueItemDto;
import org.ost.platform.feedback.model.FeedbackModerationStatus;
import org.ost.platform.feedback.model.ModerationQueueItemType;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** A caller who cannot moderate gets an empty list and no query rather than an error, and a card shows the reported date in the human format and the text as HTML. */
@ExtendWith(MockitoExtension.class)
class ModerationViewTest {

    @Mock private FeedbackAccessService feedbackAccessService;
    @Mock private AccessEvaluator access;
    @Mock private I18nService i18n;
    @Mock private NotificationService notificationService;
    @Mock private ProviderProfileReadService providerProfileReadService;
    @Mock private ProviderProfileDisplayEnrichmentService enrichmentService;
    @Mock private PaginationBar paginationBar;
    @Mock private QueryStatusBar<ModerationQueueFilterDto> queryStatusBar;
    @Mock private SettingsPaginationBinding settingsPaginationBinding;

    private ModerationView view;

    @BeforeEach
    void setUp() {
        view = new ModerationView(feedbackAccessService, access, i18n, notificationService, providerProfileReadService,
                enrichmentService, paginationBar, queryStatusBar, settingsPaginationBinding);
        ReflectionTestUtils.setField(view, "listContainer", new Div());
        ReflectionTestUtils.setField(view, "emptyStateLabel", new Span());
    }

    @AfterEach
    void clearVaadinSession() {
        VaadinSession.setCurrent(null);
    }

    @Test
    void refresh_callerWhoCannotModerate_emptiesTheListAndNeverQueriesOrReportsAnError() {
        when(access.canView()).thenReturn(false);

        view.refreshOnTabSelect();

        verify(feedbackAccessService, never()).findModerationQueue(any(), any(), any(), anyInt(), anyInt());
        verifyNoInteractions(notificationService);
        verify(paginationBar).setTotalCount(0);
    }

    @Test
    void destroy_unregistersThePaginationBarSoNoSessionKeepsTheViewAlive() {
        view.destroy();

        verify(settingsPaginationBinding).unregister();
    }

    @Test
    void buildContentValue_feedbackText_isRenderedAsHtmlAndTheStarsStaySeparatePlainText() {
        ModerationQueueItemDto item = ModerationQueueItemDto.builder()
                .type(ModerationQueueItemType.FEEDBACK).rating(3).contentText("It&#39;s fine &amp; <b>good</b>").build();

        Div value = ReflectionTestUtils.invokeMethod(view, "buildContentValue", item);

        List<Component> parts = value.getChildren().toList();
        assertThat(parts).hasSize(2);
        assertThat(parts.get(0).getElement().getText()).isEqualTo("★★★");
        assertThat(parts.get(1).getElement().getProperty("innerHTML")).isEqualTo("It&#39;s fine &amp; <b>good</b>");
    }

    @Test
    void buildContentValue_replyText_hasNoStarsAndIsRenderedAsHtml() {
        ModerationQueueItemDto item = ModerationQueueItemDto.builder()
                .type(ModerationQueueItemType.COMMENT).contentText("Thanks &amp; welcome").build();

        Div value = ReflectionTestUtils.invokeMethod(view, "buildContentValue", item);

        List<Component> parts = value.getChildren().toList();
        assertThat(parts).hasSize(1);
        assertThat(parts.get(0).getElement().getProperty("innerHTML")).isEqualTo("Thanks &amp; welcome");
    }

    @Test
    void buildCard_reportedDate_isShownInTheHumanFormat() {
        Instant createdAt = Instant.parse("2026-11-15T10:15:30Z");
        ModerationQueueItemDto item = ModerationQueueItemDto.builder()
                .type(ModerationQueueItemType.FEEDBACK).moderationStatus(FeedbackModerationStatus.HIDDEN)
                .id(1L).entityId(2L).authorId(3L).authorName("Author").rating(5).contentText("text")
                .moderationReason("reason").createdAt(createdAt).build();
        lenient().when(i18n.get(any(I18nKey.class))).thenReturn("label");
        VaadinSession.setCurrent(mock(VaadinSession.class));

        Div card = ReflectionTestUtils.invokeMethod(view, "buildCard", item, Map.of(), Map.of());

        String text = card.getElement().getTextRecursively();
        assertThat(text).contains(TimeZoneUtil.formatInstantHuman(createdAt)).doesNotContain(createdAt.toString());
    }

    @Test
    void buildAuthorValue_nullAuthorNameWithoutProfile_showsTheUnknownUserLabel() {
        ModerationQueueItemDto item = ModerationQueueItemDto.builder()
                .type(ModerationQueueItemType.FEEDBACK).authorId(3L).authorName(null).build();
        when(i18n.get(I18nKey.FEEDBACK_AUTHOR_UNKNOWN)).thenReturn("Unknown user");

        Component value = ReflectionTestUtils.invokeMethod(view, "buildAuthorValue", item, Map.of());

        assertThat(value.getElement().getText()).isEqualTo("Unknown user");
    }

    @Test
    void refresh_pageOfCards_readsTheProfilesOncePerPageWhateverTheCardCount() {
        QueryBlock<ModerationQueueFilterDto> queryBlock = mock(QueryBlock.class, RETURNS_DEEP_STUBS);
        when(queryStatusBar.getQueryBlock()).thenReturn(queryBlock);
        when(access.canView()).thenReturn(true);
        when(access.getCurrentUserId()).thenReturn(1L);
        lenient().when(i18n.get(any(I18nKey.class))).thenReturn("label");
        VaadinSession.setCurrent(mock(VaadinSession.class));
        List<ModerationQueueItemDto> items = List.of(card(10L, 20L), card(11L, 21L), card(12L, 22L));
        when(feedbackAccessService.findModerationQueue(any(), any(), any(), anyInt(), anyInt()))
                .thenReturn(new FeedbackAccessService.ModerationQueuePage(items, 3));
        ProviderProfileDto reported = ProviderProfileDto.builder().id(10L).actorId(100L).build();
        when(providerProfileReadService.findByIds(Set.of(10L, 11L, 12L))).thenReturn(Map.of(10L, reported));
        when(enrichmentService.enrichWithActorInfo(List.of(reported)))
                .thenReturn(List.of(reported.toBuilder().actorName("Reported Actor").build()));
        when(providerProfileReadService.findByActorIds(Set.of(20L, 21L, 22L))).thenReturn(Map.of());

        view.refreshOnTabSelect();

        verify(providerProfileReadService, times(1)).findByIds(Set.of(10L, 11L, 12L));
        verify(providerProfileReadService, times(1)).findByActorIds(Set.of(20L, 21L, 22L));
        verify(providerProfileReadService, never()).findById(any());
        verify(providerProfileReadService, never()).findByActorId(any());
        Div listContainer = (Div) ReflectionTestUtils.getField(view, "listContainer");
        assertThat(listContainer.getChildren().count()).isEqualTo(3);
        assertThat(listContainer.getElement().getTextRecursively()).contains("Reported Actor");
    }

    private static ModerationQueueItemDto card(Long entityId, Long authorId) {
        return ModerationQueueItemDto.builder()
                .type(ModerationQueueItemType.FEEDBACK).moderationStatus(FeedbackModerationStatus.HIDDEN)
                .id(entityId).entityId(entityId).authorId(authorId).authorName("Author " + authorId).rating(5)
                .contentText("text").moderationReason("reason").createdAt(Instant.parse("2026-11-15T10:15:30Z")).build();
    }
}
