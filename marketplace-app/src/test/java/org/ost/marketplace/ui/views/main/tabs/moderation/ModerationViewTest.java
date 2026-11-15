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
import org.ost.marketplace.ui.query.QueryStatusBar;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The view is built for every session, so a caller who cannot moderate must get an empty list and no query, not an error; a card shows the reported date in the human format and the text as HTML. */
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
        verify(notificationService, never()).error(any(), any());
        verify(paginationBar).setTotalCount(0);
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

        Div card = ReflectionTestUtils.invokeMethod(view, "buildCard", item);

        String text = card.getElement().getTextRecursively();
        assertThat(text).contains(TimeZoneUtil.formatInstantHuman(createdAt)).doesNotContain(createdAt.toString());
    }
}
