package org.ost.marketplace.ui.views.services;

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

/** Shows bottom-end toasts; calls from outside the UI thread are marshalled onto it via ui.access(). */
@Service
@RequiredArgsConstructor
public class NotificationService {

    private final I18nService i18n;

    /** Shows a localized success notification. */
    public void success(@NonNull I18nKey key, Object... args) {
        show(NotificationType.SUCCESS, key, args);
    }

    /** Shows a localized error notification. */
    public void error(@NonNull I18nKey key, Object... args) {
        show(NotificationType.ERROR, key, args);
    }

    public void error(@NonNull String message) {
        show(NotificationType.ERROR, message);
    }

    /** Fixed localized error for a denied authorization check; never shows the raw exception message, which carries internal ids. */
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
        return layout;
    }

    /** SUCCESS auto-closes after 5 seconds, while ERROR uses duration 0 and stays open until dismissed. */
    @Getter
    @RequiredArgsConstructor
    public enum NotificationType {
        SUCCESS(NotificationVariant.LUMO_SUCCESS, "check", 5000),
        ERROR(NotificationVariant.LUMO_ERROR, "exclamation-triangle", 0);

        private final NotificationVariant variant;
        private final String iconName;
        private final int duration;
    }
}
