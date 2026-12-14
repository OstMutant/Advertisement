package org.ost.marketplace.ui.views.components;

import org.junit.jupiter.api.Test;
import org.ost.marketplace.ui.views.services.NotificationService;
import org.ost.platform.core.EditWindowClosedException;
import org.ost.platform.core.SelfActionNotAllowedException;
import org.ost.platform.core.StaleWriteException;
import org.ost.platform.core.TooManyAttemptsException;
import org.ost.platform.feedback.model.FeedbackHiddenException;
import org.ost.platform.feedback.model.FeedbackNotFlaggableException;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.any;
import static org.ost.marketplace.services.i18n.I18nKey.FEEDBACK_NOTIFICATION_EDIT_WINDOW_CLOSED;
import static org.ost.marketplace.services.i18n.I18nKey.FEEDBACK_NOTIFICATION_HIDDEN;
import static org.ost.marketplace.services.i18n.I18nKey.FEEDBACK_NOTIFICATION_NOT_FLAGGABLE;
import static org.ost.marketplace.services.i18n.I18nKey.FEEDBACK_NOTIFICATION_SAVE_ERROR;
import static org.ost.marketplace.services.i18n.I18nKey.FEEDBACK_NOTIFICATION_SELF_ACTION_NOT_ALLOWED;
import static org.ost.marketplace.services.i18n.I18nKey.FEEDBACK_NOTIFICATION_STALE_WRITE;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/** Maps each feedback write failure to its own notification key and falls back to the generic save error for anything else. */
class FeedbackErrorHandlingUtilTest {

    @Test
    void normalRun_showsNoNotification() {
        NotificationService notificationService = mock(NotificationService.class);

        FeedbackErrorHandlingUtil.runCatchingFeedbackErrors(notificationService, () -> { });

        verifyNoInteractions(notificationService);
    }

    @Test
    void editWindowClosed_showsEditWindowClosedKey() {
        NotificationService notificationService = mock(NotificationService.class);

        FeedbackErrorHandlingUtil.runCatchingFeedbackErrors(notificationService,
                () -> { throw new EditWindowClosedException("closed"); });

        verify(notificationService).error(FEEDBACK_NOTIFICATION_EDIT_WINDOW_CLOSED);
    }

    @Test
    void feedbackHidden_showsHiddenKey() {
        NotificationService notificationService = mock(NotificationService.class);

        FeedbackErrorHandlingUtil.runCatchingFeedbackErrors(notificationService,
                () -> { throw new FeedbackHiddenException("hidden"); });

        verify(notificationService).error(FEEDBACK_NOTIFICATION_HIDDEN);
    }

    @Test
    void feedbackNotFlaggable_showsNotFlaggableKey() {
        NotificationService notificationService = mock(NotificationService.class);

        FeedbackErrorHandlingUtil.runCatchingFeedbackErrors(notificationService,
                () -> { throw new FeedbackNotFlaggableException("not flaggable"); });

        verify(notificationService).error(FEEDBACK_NOTIFICATION_NOT_FLAGGABLE);
    }

    @Test
    void staleWrite_showsStaleWriteKey() {
        NotificationService notificationService = mock(NotificationService.class);

        FeedbackErrorHandlingUtil.runCatchingFeedbackErrors(notificationService,
                () -> { throw new StaleWriteException("stale"); });

        verify(notificationService).error(FEEDBACK_NOTIFICATION_STALE_WRITE);
    }

    @Test
    void selfActionNotAllowed_showsSelfActionNotAllowedKey() {
        NotificationService notificationService = mock(NotificationService.class);

        FeedbackErrorHandlingUtil.runCatchingFeedbackErrors(notificationService,
                () -> { throw new SelfActionNotAllowedException("self"); });

        verify(notificationService).error(FEEDBACK_NOTIFICATION_SELF_ACTION_NOT_ALLOWED);
    }

    @Test
    void unexpectedException_showsGenericSaveError() {
        NotificationService notificationService = mock(NotificationService.class);

        FeedbackErrorHandlingUtil.runCatchingFeedbackErrors(notificationService,
                () -> { throw new IllegalStateException("boom"); });

        verify(notificationService).failure(eq(FEEDBACK_NOTIFICATION_SAVE_ERROR), any(Exception.class));
    }

    @Test
    void tooManyAttempts_isPassedToFailureForItsOwnMessage() {
        NotificationService notificationService = mock(NotificationService.class);

        FeedbackErrorHandlingUtil.runCatchingFeedbackErrors(notificationService,
                () -> { throw new TooManyAttemptsException("limit"); });

        verify(notificationService).failure(eq(FEEDBACK_NOTIFICATION_SAVE_ERROR), any(TooManyAttemptsException.class));
    }
}
