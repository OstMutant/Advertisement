package org.ost.marketplace.ui.views.components;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.NonNull;
import org.ost.marketplace.ui.views.services.NotificationService;
import org.ost.platform.core.EditWindowClosedException;

import static org.ost.marketplace.services.i18n.I18nKey.FEEDBACK_NOTIFICATION_EDIT_WINDOW_CLOSED;
import static org.ost.marketplace.services.i18n.I18nKey.FEEDBACK_NOTIFICATION_SAVE_ERROR;

/** Maps feedback write failures to notifications for click-listener actions; shared by FeedbackPanel and FeedbackReplyPanel. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class FeedbackErrorHandlingUtil {

    public static void runCatchingFeedbackErrors(@NonNull NotificationService notificationService, @NonNull Runnable action) {
        try {
            action.run();
        } catch (EditWindowClosedException _) {
            notificationService.error(FEEDBACK_NOTIFICATION_EDIT_WINDOW_CLOSED);
        } catch (Exception _) {
            notificationService.error(FEEDBACK_NOTIFICATION_SAVE_ERROR);
        }
    }
}
