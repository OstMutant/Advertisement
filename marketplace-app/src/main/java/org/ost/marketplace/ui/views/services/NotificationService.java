package org.ost.marketplace.ui.views.services;

import org.ost.orchestrator.exception.AccessDeniedException;
import org.ost.orchestrator.exception.AdvertisementOwnerDeletedException;
import org.ost.platform.taxon.model.TaxonNotDeletedException;
import org.ost.platform.taxon.model.TaxonDeletedException;
import org.ost.platform.feedback.model.FeedbackNotModeratableException;
import org.ost.platform.core.StaleWriteException;
import org.ost.platform.core.TooManyAttemptsException;
import org.ost.platform.core.LastAdministratorException;
import org.ost.marketplace.ui.views.utils.ValidationErrorUtil;
import jakarta.validation.ConstraintViolationException;
import com.vaadin.flow.component.Text;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.icon.Icon;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import lombok.Getter;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.ost.marketplace.services.i18n.I18nKey;
import org.ost.marketplace.services.i18n.I18nService;
import org.ost.marketplace.ui.views.components.buttons.UiIconButton;
import org.springframework.stereotype.Service;

import static org.ost.marketplace.services.i18n.I18nKey.NOTIFICATION_CLOSE_TOOLTIP;

/** Shows bottom-end toasts; with a current UI the toast is built through ui.access(), otherwise directly. */
@Service
@RequiredArgsConstructor
public class NotificationService {

    private final I18nService i18n;

    /** Shows a localized success notification. */
    public void success(@NonNull I18nKey key, Object... args) {
        show(NotificationType.SUCCESS, key, args);
    }

    /** Shows a localized error notification. */
    public void error(@NonNull I18nKey key) {
        show(NotificationType.ERROR, key);
    }

    /** Shows the localized heading followed by the violated constraints, which are written for the user. */
    public void validationFailed(@NonNull I18nKey heading, @NonNull ConstraintViolationException exception) {
        show(NotificationType.ERROR, i18n.get(heading) + "\n" + ValidationErrorUtil.buildMessage(exception));
    }

    /** Shows the localized reason of a known refusal, otherwise the fallback; an exception's own text is never shown. */
    public void failure(@NonNull I18nKey fallback, @NonNull Exception exception) {
        error(switch (exception) {
            case AccessDeniedException _           -> I18nKey.COMMON_NOTIFICATION_ACCESS_DENIED;
            case StaleWriteException _             -> I18nKey.COMMON_NOTIFICATION_STALE_WRITE;
            case LastAdministratorException _      -> I18nKey.COMMON_NOTIFICATION_LAST_ADMINISTRATOR;
            case TaxonDeletedException _           -> I18nKey.COMMON_NOTIFICATION_TAXON_DELETED;
            case TaxonNotDeletedException _        -> I18nKey.COMMON_NOTIFICATION_TAXON_NOT_DELETED;
            case FeedbackNotModeratableException _ -> I18nKey.COMMON_NOTIFICATION_NOT_AWAITING_MODERATION;
            case TooManyAttemptsException _        ->I18nKey.COMMON_NOTIFICATION_TOO_MANY_ATTEMPTS;
            case AdvertisementOwnerDeletedException _ -> I18nKey.COMMON_NOTIFICATION_ADVERTISEMENT_OWNER_DELETED;
            default                                -> fallback;
        });
    }

    /** Fixed localized error for a denied authorization check. */
    public void accessDenied() {
        error(I18nKey.COMMON_NOTIFICATION_ACCESS_DENIED);
    }

    private void show(NotificationType type, I18nKey key, Object... args) {
        show(type, i18n.get(key, args));
    }

    private void show(NotificationType type, String message) {
        UI ui = UI.getCurrent();
        if (ui != null) {
            ui.access(() -> buildAndOpen(type, message));
        } else {
            buildAndOpen(type, message);
        }
    }

    private void buildAndOpen(NotificationType type, String message) {
        Notification notification = createNotification(type, message);
        notification.open();
    }

    private Notification createNotification(NotificationType type, String message) {
        Notification notification = new Notification();
        notification.setDuration(type.getDuration());
        notification.setAssertive(type.isAssertive());
        notification.addThemeVariants(type.getVariant());
        notification.setPosition(Notification.Position.BOTTOM_END);
        notification.add(createLayout(type, message, notification));
        return notification;
    }

    private HorizontalLayout createLayout(NotificationType type, String message, Notification notification) {
        Icon icon = new Icon("lumo", type.getIconName());
        icon.addClassName("notification-icon");

        Div text = new Div(new Text(message));
        text.addClassName("notification-text");

        UiIconButton closeButton = new UiIconButton(i18n.get(NOTIFICATION_CLOSE_TOOLTIP), VaadinIcon.CLOSE_SMALL.create());
        closeButton.addClassName("notification-close-btn");
        closeButton.addClickListener(_ -> notification.close());

        HorizontalLayout layout = new HorizontalLayout(icon, text, closeButton);
        layout.setAlignItems(FlexComponent.Alignment.CENTER);
        layout.addClassName("notification-layout");
        layout.setTestId("notification-" + type.name().toLowerCase());
        return layout;
    }

    /** SUCCESS auto-closes after 5 seconds and is announced politely, while ERROR stays open until dismissed and is announced at once. */
    @Getter
    @RequiredArgsConstructor
    public enum NotificationType {
        SUCCESS(NotificationVariant.LUMO_SUCCESS, "check", 5000, false),
        ERROR(NotificationVariant.LUMO_ERROR, "exclamation-triangle", 0, true);

        private final NotificationVariant variant;
        private final String iconName;
        private final int duration;
        private final boolean assertive;
    }
}
