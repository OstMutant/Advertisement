package org.ost.marketplace.ui.views.components;

import lombok.extern.slf4j.Slf4j;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.NonNull;
import org.ost.marketplace.ui.views.services.NotificationService;
import org.ost.platform.core.EditWindowClosedException;
import org.ost.platform.core.SelfActionNotAllowedException;
import org.ost.platform.core.StaleWriteException;
import org.ost.platform.core.TooManyAttemptsException;
import org.ost.platform.feedback.model.FeedbackHiddenException;
import org.ost.platform.feedback.model.FeedbackNotFlaggableException;

import static org.ost.marketplace.services.i18n.I18nKey.FEEDBACK_NOTIFICATION_EDIT_WINDOW_CLOSED;
import static org.ost.marketplace.services.i18n.I18nKey.FEEDBACK_NOTIFICATION_HIDDEN;
import static org.ost.marketplace.services.i18n.I18nKey.FEEDBACK_NOTIFICATION_NOT_FLAGGABLE;
import static org.ost.marketplace.services.i18n.I18nKey.FEEDBACK_NOTIFICATION_SAVE_ERROR;
import static org.ost.marketplace.services.i18n.I18nKey.FEEDBACK_NOTIFICATION_SELF_ACTION_NOT_ALLOWED;
import static org.ost.marketplace.services.i18n.I18nKey.FEEDBACK_NOTIFICATION_STALE_WRITE;

/** Maps feedback write failures to notifications for click-listener actions; shared by FeedbackPanel and FeedbackReplyPanel. */
@Slf4j
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class FeedbackErrorHandlingUtil {

    public static void runCatchingFeedbackErrors(@NonNull NotificationService notificationService, @NonNull Runnable action) {
        try {
            action.run();
        } catch (EditWindowClosedException _) {
            notificationService.error(FEEDBACK_NOTIFICATION_EDIT_WINDOW_CLOSED);
        } catch (FeedbackHiddenException _) {
            notificationService.error(FEEDBACK_NOTIFICATION_HIDDEN);
        } catch (FeedbackNotFlaggableException _) {
            notificationService.error(FEEDBACK_NOTIFICATION_NOT_FLAGGABLE);
        } catch (StaleWriteException _) {
            notificationService.error(FEEDBACK_NOTIFICATION_STALE_WRITE);
        } catch (SelfActionNotAllowedException _) {
            notificationService.error(FEEDBACK_NOTIFICATION_SELF_ACTION_NOT_ALLOWED);
        } catch (TooManyAttemptsException e) {
            log.warn("Feedback limit reached: {}", e.getMessage());
            notificationService.failure(FEEDBACK_NOTIFICATION_SAVE_ERROR, e);
        } catch (Exception e) {
            log.error("Feedback action failed", e);
            notificationService.failure(FEEDBACK_NOTIFICATION_SAVE_ERROR, e);
        }
    }
}
