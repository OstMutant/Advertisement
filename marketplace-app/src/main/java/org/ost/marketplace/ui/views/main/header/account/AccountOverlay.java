package org.ost.marketplace.ui.views.main.header.account;

import com.vaadin.flow.component.tabs.Tab;
import com.vaadin.flow.component.tabs.Tabs;
import com.vaadin.flow.spring.annotation.SpringComponent;
import com.vaadin.flow.spring.annotation.UIScope;
import lombok.Getter;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.ost.marketplace.services.i18n.I18nKey;
import org.ost.marketplace.ui.views.components.overlay.OverlayModeHandler;
import org.ost.marketplace.services.security.AccessEvaluator;
import org.ost.orchestrator.services.ApiKeyManagementService;
import org.ost.orchestrator.services.ProviderProfileSaveService;
import org.ost.marketplace.ui.views.components.overlay.AbstractEntityOverlay;
import org.ost.marketplace.ui.views.components.overlay.AbstractFormOverlayModeHandler;
import org.ost.marketplace.ui.views.components.overlay.BreadcrumbStep;
import org.ost.marketplace.ui.views.components.overlay.EntityOverlaySupport;
import org.ost.marketplace.ui.core.UiComponentFactory;
import org.ost.marketplace.ui.views.main.header.settings.SettingsFormModeHandler;
import org.ost.platform.user.dto.UserDto;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static org.ost.marketplace.services.i18n.I18nKey.*;

/** Account overlay for Name, Settings, Provider Profile and API keys; the API keys tab appears only on the signed-in user's own account. */
@SpringComponent
@UIScope
@RequiredArgsConstructor
@SuppressWarnings({"java:S110", "java:S2065"})
public class AccountOverlay extends AbstractEntityOverlay<AbstractFormOverlayModeHandler<?>> {

    /** Account overlay tabs; OverlaySession keeps one active section and the view/edit mode of the NAME and PROVIDER_PROFILE sections. */
    private enum Section {NAME, SETTINGS, PROVIDER_PROFILE, API_KEYS}
    /** Whether the NAME section shows its read-only view or its edit form. */
    private enum NameMode {VIEW, EDIT}
    /** Whether the PROVIDER_PROFILE section shows its read-only view or its edit form. */
    private enum ProviderProfileMode {VIEW, EDIT}

    /** Immutable account overlay state; each transition method returns a new session, and enteredFromView records whether an edit began from a view. */
    private record OverlaySession(Section section, NameMode nameMode, ProviderProfileMode providerProfileMode,
                                   boolean enteredFromView, Long targetUserId,
                                   Consumer<UserDto> onUpdated, Runnable onClosed) {
        OverlaySession withSection(Section s) {
            return new OverlaySession(s, NameMode.VIEW, ProviderProfileMode.VIEW, false, targetUserId, onUpdated, onClosed);
        }
        OverlaySession toNameEdit() {
            return new OverlaySession(Section.NAME, NameMode.EDIT, providerProfileMode, true, targetUserId, onUpdated, onClosed);
        }
        OverlaySession toNameView() {
            return new OverlaySession(Section.NAME, NameMode.VIEW, providerProfileMode, false, targetUserId, onUpdated, onClosed);
        }
        OverlaySession toProviderProfileEdit() {
            return new OverlaySession(Section.PROVIDER_PROFILE, nameMode, ProviderProfileMode.EDIT, true, targetUserId, onUpdated, onClosed);
        }
        OverlaySession toProviderProfileView() {
            return new OverlaySession(Section.PROVIDER_PROFILE, nameMode, ProviderProfileMode.VIEW, false, targetUserId, onUpdated, onClosed);
        }
    }

    @Getter private final transient EntityOverlaySupport support;
    private final transient UiComponentFactory<AccountNameViewModeHandler, AccountNameViewModeHandler.Parameters>             nameViewHandlerFactory;
    private final transient UiComponentFactory<AccountNameFormModeHandler, AccountNameFormModeHandler.Parameters>             nameFormHandlerFactory;
    private final transient UiComponentFactory<SettingsFormModeHandler, SettingsFormModeHandler.Parameters>                settingsHandlerFactory;
    private final transient UiComponentFactory<ProviderProfileViewModeHandler, ProviderProfileViewModeHandler.Parameters>         providerProfileViewHandlerFactory;
    private final transient UiComponentFactory<ProviderProfileFormOverlayModeHandler, ProviderProfileFormOverlayModeHandler.Parameters>  providerProfileHandlerFactory;
    private final transient UiComponentFactory<ApiKeysViewModeHandler, ApiKeysViewModeHandler.Parameters>                 apiKeysViewHandlerFactory;
    private final transient ProviderProfileSaveService                                 providerProfileSaveService;
    private final transient ApiKeyManagementService                                    apiKeyManagementService;
    private final transient AccessEvaluator                                            access;

    private OverlaySession session;

    @Override protected String  getOverlayCssClass()   { return "account-overlay"; }
    @Override protected I18nKey getBreadcrumbLabelKey() { return HEADER_HOME; }

    @Override protected boolean isEditMode() {
        return (session.section() == Section.NAME && session.nameMode() == NameMode.EDIT)
                || (session.section() == Section.PROVIDER_PROFILE && session.providerProfileMode() == ProviderProfileMode.EDIT);
    }

    @Override protected boolean enteredFromView() { return session.enteredFromView(); }

    @Override
    protected SaveConfig saveConfig() {
        return switch (session.section()) {
            case NAME -> new SaveConfig(
                    USER_DIALOG_NOTIFICATION_SUCCESS, USER_DIALOG_NOTIFICATION_VALIDATION_FAILED,
                    USER_DIALOG_NOTIFICATION_SAVE_ERROR, USER_DIALOG_NOTIFICATION_CONFLICT);
            case SETTINGS -> new SaveConfig(
                    SETTINGS_SAVED_SUCCESS, SETTINGS_NOTIFICATION_VALIDATION_FAILED,
                    SETTINGS_NOTIFICATION_SAVE_ERROR, SETTINGS_NOTIFICATION_CONFLICT);
            case PROVIDER_PROFILE -> new SaveConfig(
                    PROVIDER_PROFILE_OVERLAY_NOTIFICATION_SUCCESS, PROVIDER_PROFILE_OVERLAY_NOTIFICATION_VALIDATION_FAILED,
                    PROVIDER_PROFILE_OVERLAY_NOTIFICATION_SAVE_ERROR, PROVIDER_PROFILE_OVERLAY_NOTIFICATION_CONFLICT);
            case API_KEYS -> throw new IllegalStateException("The API keys section has no save");
        };
    }

    @Override
    protected void proceed() {
        // Name and Settings stay open after save; there is nothing to close.
        if (session.section() == Section.NAME && session.nameMode() == NameMode.EDIT) {
            UserDto fresh = ((AccountNameFormModeHandler) currentFormHandler).getSavedUser();
            if (fresh != null) session.onUpdated().accept(fresh);
        } else if (session.section() == Section.PROVIDER_PROFILE && session.providerProfileMode() == ProviderProfileMode.EDIT) {
            // Provider Profile switches to View after save -- its own Tabs entry never re-fires a click on an already-selected tab.
            session = session.toProviderProfileView();
            switchTo();
        }
    }

    @Override
    protected void afterDiscard() {
        if (session.section() == Section.NAME && session.nameMode() == NameMode.EDIT && session.enteredFromView()) {
            session = session.toNameView();
            switchTo();
        } else if (session.section() == Section.PROVIDER_PROFILE && session.providerProfileMode() == ProviderProfileMode.EDIT) {
            session = session.toProviderProfileView();
            switchTo();
        } else {
            closeToList();
        }
    }

    /** Opens the Name section in View mode, storing onUpdated and onClosed in the session. */
    public void openFor(Long targetUserId, Consumer<UserDto> onUpdated, Runnable onClosed) {
        ensureInitialized();
        session = new OverlaySession(Section.NAME, NameMode.VIEW, ProviderProfileMode.VIEW, false, targetUserId, onUpdated, onClosed);
        launchSession(this::switchTo);
    }

    /** Opens the Name section directly in Edit mode, storing onUpdated and onClosed in the session. */
    public void openForEdit(Long targetUserId, Consumer<UserDto> onUpdated, Runnable onClosed) {
        ensureInitialized();
        session = new OverlaySession(Section.NAME, NameMode.EDIT, ProviderProfileMode.VIEW, false, targetUserId, onUpdated, onClosed);
        launchSession(this::switchTo);
    }

    /** Opens the Settings section directly, storing onClosed in the session. */
    public void openForSettings(Long targetUserId, @NonNull Runnable onClosed) {
        ensureInitialized();
        session = new OverlaySession(Section.SETTINGS, NameMode.VIEW, ProviderProfileMode.VIEW, false, targetUserId, _ -> { }, onClosed);
        launchSession(this::switchTo);
    }

    @Override
    protected void closeToList() {
        session.onClosed().run();
        super.closeToList();
    }

    private void switchToNameEdit() {
        session = session.toNameEdit();
        switchTo();
    }

    private void switchToProviderProfileEdit() {
        session = session.toProviderProfileEdit();
        switchTo();
    }

    @Override
    protected void switchTo() {
        currentFormHandler = null;
        List<BreadcrumbStep> breadcrumbSteps = buildBreadcrumbSteps();
        layout.setBreadcrumbLinks(buildBreadcrumbLinks(breadcrumbSteps));

        Tabs tabs = buildTabs();
        OverlayModeHandler handler = switch (session.section()) {
            case NAME -> switch (session.nameMode()) {
                case VIEW -> nameViewHandlerFactory.build(
                        AccountNameViewModeHandler.Parameters.builder()
                                .targetUserId(session.targetUserId())
                                .onEdit(this::switchToNameEdit)
                                .onClose(this::closeToList)
                                .tabBar(tabs)
                                .build());
                case EDIT -> {
                    currentFormHandler = nameFormHandlerFactory.build(
                            AccountNameFormModeHandler.Parameters.builder()
                                    .targetUserId(session.targetUserId())
                                    .onSave(this::handleSave)
                                    .onCancel(this::handleCancel)
                                    .breadcrumbSteps(breadcrumbSteps)
                                    .tabBar(tabs)
                                    .build());
                    yield currentFormHandler;
                }
            };
            case SETTINGS -> {
                currentFormHandler = settingsHandlerFactory.build(
                        SettingsFormModeHandler.Parameters.builder()
                                .userId(session.targetUserId())
                                .onSave(this::handleSave)
                                .onCancel(this::handleCancel)
                                .breadcrumbSteps(breadcrumbSteps)
                                .tabBar(tabs)
                                .build());
                yield currentFormHandler;
            }
            case PROVIDER_PROFILE -> switch (session.providerProfileMode()) {
                case VIEW -> providerProfileViewHandlerFactory.build(
                        ProviderProfileViewModeHandler.Parameters.builder()
                                .targetUserId(session.targetUserId())
                                .onEdit(this::switchToProviderProfileEdit)
                                .onDeleted(this::switchTo)
                                .onClose(this::closeToList)
                                .tabBar(tabs)
                                .breadcrumbSteps(breadcrumbSteps)
                                .build());
                case EDIT -> {
                    currentFormHandler = providerProfileHandlerFactory.build(
                            ProviderProfileFormOverlayModeHandler.Parameters.builder()
                                    .targetUserId(session.targetUserId())
                                    .onSave(this::handleSave)
                                    .onCancel(this::handleCancel)
                                    .breadcrumbSteps(breadcrumbSteps)
                                    .tabBar(tabs)
                                    .build());
                    yield currentFormHandler;
                }
            };
            case API_KEYS -> apiKeysViewHandlerFactory.build(
                    ApiKeysViewModeHandler.Parameters.builder()
                            .onClose(this::closeToList)
                            .tabBar(tabs)
                            .build());
        };

        handler.activate(layout);
        layout.getBreadcrumbCurrent().setText(i18n().get(sectionLabelKey(session.section())));
    }

    private I18nKey sectionLabelKey(Section section) {
        return switch (section) {
            case NAME -> ACCOUNT_OVERLAY_TAB_NAME;
            case SETTINGS -> ACCOUNT_OVERLAY_TAB_SETTINGS;
            case PROVIDER_PROFILE -> ACCOUNT_OVERLAY_TAB_PROVIDER_PROFILE;
            case API_KEYS -> ACCOUNT_OVERLAY_TAB_API_KEYS;
        };
    }

    /** Rebuilds the section Tabs on every switchTo(); selecting another tab with unsaved changes asks first. */
    private Tabs buildTabs() {
        Tab nameTab = new Tab(i18n().get(ACCOUNT_OVERLAY_TAB_NAME));
        Tab settingsTab = new Tab(i18n().get(ACCOUNT_OVERLAY_TAB_SETTINGS));
        List<Tab> tabList = new ArrayList<>(List.of(nameTab, settingsTab));
        Tab providerProfileTab = providerProfileSaveService.isAvailable()
                ? new Tab(i18n().get(ACCOUNT_OVERLAY_TAB_PROVIDER_PROFILE)) : null;
        Tab apiKeysTab = showApiKeysTab() ? new Tab(i18n().get(ACCOUNT_OVERLAY_TAB_API_KEYS)) : null;
        if (providerProfileTab != null) tabList.add(providerProfileTab);
        if (apiKeysTab != null) tabList.add(apiKeysTab);

        Tabs tabs = new Tabs(tabList.toArray(new Tab[0]));
        tabs.addClassName("account-overlay-tabs");
        tabs.setSelectedTab(switch (session.section()) {
            case NAME -> nameTab;
            case SETTINGS -> settingsTab;
            case PROVIDER_PROFILE -> providerProfileTab;
            case API_KEYS -> apiKeysTab;
        });

        tabs.addSelectedChangeListener(e -> {
            Section newSection;
            if (e.getSelectedTab() == nameTab) newSection = Section.NAME;
            else if (e.getSelectedTab() == settingsTab) newSection = Section.SETTINGS;
            else if (e.getSelectedTab() == providerProfileTab) newSection = Section.PROVIDER_PROFILE;
            else if (e.getSelectedTab() == apiKeysTab) newSection = Section.API_KEYS;
            else return;
            if (newSection == session.section()) return;
            // The revert fires this listener again and ends at the equal-section check above.
            if (hasUnsavedChanges()) tabs.setSelectedTab(e.getPreviousTab());
            getSupport().handleCancel(hasUnsavedChanges(), () -> openSection(newSection));
        });
        return tabs;
    }

    private void openSection(Section section) {
        if (currentFormHandler != null) currentFormHandler.discardChanges();
        session = session.withSection(section);
        switchTo();
    }

    private boolean showApiKeysTab() {
        return apiKeyManagementService.isAvailable() && session.targetUserId().equals(access.getCurrentUserId());
    }
}
