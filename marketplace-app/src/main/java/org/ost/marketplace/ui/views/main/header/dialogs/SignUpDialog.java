package org.ost.marketplace.ui.views.main.header.dialogs;

import org.springframework.dao.DuplicateKeyException;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.data.binder.BeanValidationBinder;
import com.vaadin.flow.spring.annotation.SpringComponent;
import jakarta.annotation.PostConstruct;
import jakarta.servlet.http.HttpServletRequest;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.ost.platform.core.TooManyAttemptsException;
import org.ost.platform.user.dto.SignUpDto;
import org.ost.marketplace.services.i18n.I18nService;
import org.ost.marketplace.services.i18n.LocaleProvider;
import org.ost.marketplace.ui.views.main.header.SiteSignInUrl;
import org.ost.orchestrator.services.UserProfileService;
import org.ost.marketplace.ui.views.services.NotificationService;
import org.ost.marketplace.ui.views.rules.I18nParams;
import org.ost.marketplace.ui.views.components.dialogs.BaseDialog;
import org.ost.marketplace.ui.views.components.dialogs.DialogLayout;
import org.ost.marketplace.ui.views.components.fields.UiEmailField;
import org.ost.marketplace.ui.views.components.fields.UiPasswordField;
import org.ost.marketplace.ui.views.components.buttons.UiPrimaryButton;
import org.ost.marketplace.ui.views.components.buttons.UiTertiaryButton;
import org.ost.marketplace.ui.views.components.fields.UiTextField;
import org.ost.platform.user.model.EmailAddress;
import org.springframework.context.annotation.Scope;

import static org.ost.marketplace.services.i18n.I18nKey.*;

/** Sign-up dialog with name, email and password fields bound to SignUpDto through a BeanValidationBinder. */
@Slf4j
@SpringComponent
@Scope("prototype")
@RequiredArgsConstructor
public class SignUpDialog extends BaseDialog implements I18nParams {

    private final transient UserProfileService                      userProfileService;
    @Getter
    private final transient I18nService                             i18nService;
    private final transient NotificationService                     notificationService;
    private final transient HttpServletRequest                      request;
    private final transient LocaleProvider                          localeProvider;
    private final           DialogLayout                            layout = new DialogLayout();

    private UiTextField     nameField;
    private UiEmailField    emailField;
    private UiPasswordField passwordField;

    private final BeanValidationBinder<SignUpDto> binder = new BeanValidationBinder<>(SignUpDto.class);
    private final transient SignUpDto dto    = new SignUpDto();

    @Override
    @PostConstruct
    protected void buildLayout() {
        super.buildLayout(layout);
        addThemeName("signup-dialog");

        nameField = new UiTextField(getValue(SIGNUP_NAME_LABEL), getValue(SIGNUP_NAME_LABEL),
                SignUpDto.NAME_MAX_LENGTH, true, SIGNUP_NAME_LABEL.toTestId());
        emailField = new UiEmailField(getValue(SIGNUP_EMAIL_LABEL), getValue(SIGNUP_EMAIL_LABEL),
                true, SIGNUP_EMAIL_LABEL.toTestId());
        emailField.setMaxLength(SignUpDto.EMAIL_MAX_LENGTH);
        passwordField = new UiPasswordField(getValue(SIGNUP_PASSWORD_LABEL), getValue(SIGNUP_PASSWORD_LABEL),
                true, SIGNUP_PASSWORD_LABEL.toTestId());

        setTitle();
        addContent();
        bindFields();
        addActions();
    }

    private void setTitle() {
        setHeaderTitle(getValue(SIGNUP_HEADER_TITLE));
    }

    private void addContent() {
        layout.addFormContent(nameField, emailField, passwordField);
    }

    private void addActions() {
        UiPrimaryButton registerButton = new UiPrimaryButton(getValue(SIGNUP_BUTTON_SUBMIT));
        UiTertiaryButton cancelButton = new UiTertiaryButton(getValue(SIGNUP_BUTTON_CANCEL));

        cancelButton.addClickListener(_ -> close());
        registerButton.addClickListener(_ -> handleRegistration());

        getFooter().add(registerButton, cancelButton);
    }

    private void bindFields() {
        binder.setBean(dto);

        binder.forField(nameField).bind(SignUpDto::getName, SignUpDto::setName);

        binder.forField(emailField)
                .withValidator(email -> {
                    try {
                        return email != null && userProfileService.findByEmail(new EmailAddress(email)).isEmpty();
                    } catch (Exception e) {
                        log.warn("Failed to check email uniqueness", e);
                        // Registration itself reports the failure, and the unique index still refuses a taken e-mail.
                        return email != null;
                    }
                }, getValue(SIGNUP_ERROR_EMAIL_EXISTS))
                .bind(SignUpDto::getEmail, SignUpDto::setEmail);

        binder.forField(passwordField).bind(SignUpDto::getPassword, SignUpDto::setPassword);
    }

    private void handleRegistration() {
        if (!binder.validate().isOk()) {
            return;
        }
        try {
            binder.writeBean(dto);
            userProfileService.register(dto, request.getRemoteAddr());
            notificationService.success(SIGNUP_SUCCESS);
            close();
            SiteSignInUrl.open(UI.getCurrent(), localeProvider.getCurrentLocale());
        } catch (TooManyAttemptsException _) {
            notificationService.error(SIGNUP_ERROR_TOO_MANY_ATTEMPTS);
        } catch (DuplicateKeyException _) {
            notificationService.error(SIGNUP_ERROR_EMAIL_EXISTS);
        } catch (Exception ex) {
            log.error("Registration failed unexpectedly", ex);
            notificationService.failure(SIGNUP_ERROR_UNAVAILABLE, ex);
        }
    }
}
