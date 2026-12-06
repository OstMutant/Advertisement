package org.ost.marketplace.ui.views.main.header;

import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.spring.annotation.SpringComponent;
import com.vaadin.flow.spring.annotation.UIScope;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.ost.marketplace.services.i18n.I18nService;
import org.ost.marketplace.services.i18n.LocaleProvider;
import org.ost.marketplace.services.auth.AuthContextService;
import org.ost.marketplace.ui.views.components.buttons.UiPrimaryButton;
import org.ost.marketplace.ui.views.main.header.dialogs.LogoutDialog;
import org.ost.marketplace.ui.views.main.header.dialogs.SignUpDialog;
import org.ost.marketplace.ui.views.components.audit.EntityActivityOverlay;
import org.ost.marketplace.ui.views.main.header.account.AccountOverlay;

import static org.ost.marketplace.services.i18n.I18nKey.*;

/** The app's top header bar -- locale switch, login/logout, {@link AccountOverlay} entry point. */
@SpringComponent
@UIScope
@RequiredArgsConstructor
public class HeaderBar extends HorizontalLayout {

    private final LocaleSelectorComponent localeSelectorComponent;
    private final LogoutDialog            logoutDialog;
    private final SignUpDialog            signUpDialog;
    private final AccountOverlay          accountOverlay;
    private final EntityActivityOverlay   entityActivityOverlay;
    private final transient I18nService          i18n;
    private final transient AuthContextService   authContextService;
    private final transient LocaleProvider       localeProvider;

    @SuppressWarnings("java:S1450")
    private Runnable onSettingsClosed = () -> { };

    public void setOnSettingsClosed(Runnable onSettingsClosed) {
        this.onSettingsClosed = onSettingsClosed;
    }

    @PostConstruct
    protected void init() {
        addClassName("header-bar");
        add(accountOverlay);
        add(entityActivityOverlay);
        add(buildLogo());
        add(initAuthBlock());
    }

    private Div buildLogo() {
        Image icon = new Image("icons/logo.svg", "Logo");
        icon.addClassName("header-logo-icon");

        Div logo = new Div(icon);
        logo.addClassName("header-logo");
        return logo;
    }

    private VerticalLayout initAuthBlock() {
        VerticalLayout authBlock = new VerticalLayout();
        authBlock.addClassName("header-auth-block");

        authBlock.add(initLocaleRow(), initUserInfoRow());
        return authBlock;
    }

    private HorizontalLayout initLocaleRow() {
        HorizontalLayout localeRow = new HorizontalLayout(localeSelectorComponent);
        localeRow.addClassName("header-locale-row");
        return localeRow;
    }

    private HorizontalLayout initUserInfoRow() {
        HorizontalLayout authRow = new HorizontalLayout();
        authRow.addClassName("header-auth-row");

        Span userInfo = new Span();
        authContextService.getCurrentUser().ifPresentOrElse(
                currentUser -> {
                    userInfo.setText(i18n.get(HEADER_SIGNED_IN, currentUser.email()));
                    authRow.add(userInfo, createSettingsButton(currentUser.id()), createLogoutButton());
                },
                () -> {
                    userInfo.setText(i18n.get(HEADER_NOT_SIGNED_IN));
                    authRow.add(userInfo, createLoginButton(), createSignUpButton());
                });

        return authRow;
    }

    private UiPrimaryButton createSettingsButton(Long userId) {
        UiPrimaryButton button = new UiPrimaryButton(i18n.get(HEADER_SETTINGS), VaadinIcon.COG.create());
        button.addClickListener(_ -> accountOverlay.openForSettings(userId, onSettingsClosed));
        button.addClassName("header-settings-button");
        return button;
    }

    private UiPrimaryButton createLoginButton() {
        UiPrimaryButton loginButton = new UiPrimaryButton(i18n.get(HEADER_LOGIN), VaadinIcon.SIGN_IN.create());
        loginButton.addClickListener(_ -> SiteSignInUrl.open(UI.getCurrent(), localeProvider.getCurrentLocale()));
        loginButton.addClassName("header-login-button");
        return loginButton;
    }

    private UiPrimaryButton createSignUpButton() {
        UiPrimaryButton signUpButton = new UiPrimaryButton(i18n.get(HEADER_SIGNUP), VaadinIcon.USER.create());
        signUpButton.addClickListener(_ -> signUpDialog.open());
        signUpButton.addClassName("header-signup-button");
        return signUpButton;
    }

    private UiPrimaryButton createLogoutButton() {
        UiPrimaryButton logoutButton = new UiPrimaryButton(i18n.get(HEADER_LOGOUT), VaadinIcon.SIGN_OUT.create());
        logoutButton.addClickListener(_ -> logoutDialog.open());
        logoutButton.addClassName("header-logout-button");
        return logoutButton;
    }
}
