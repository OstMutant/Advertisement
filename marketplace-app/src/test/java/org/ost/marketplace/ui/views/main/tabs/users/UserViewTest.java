package org.ost.marketplace.ui.views.main.tabs.users;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ost.marketplace.services.i18n.I18nService;
import org.ost.marketplace.services.security.AccessEvaluator;
import org.ost.marketplace.ui.core.UiComponentFactory;
import org.ost.marketplace.ui.query.QueryStatusBar;
import org.ost.marketplace.ui.views.components.PaginationBar;
import org.ost.marketplace.ui.views.main.header.account.AccountOverlay;
import org.ost.marketplace.ui.views.services.NotificationService;
import org.ost.marketplace.ui.views.services.pagination.SettingsPaginationBinding;
import org.ost.orchestrator.services.UserDeleteService;
import org.ost.orchestrator.services.UserProfileService;
import org.ost.platform.user.dto.UserFilterDto;
import org.springframework.test.util.ReflectionTestUtils;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** The view is built for every session, so a caller who may not view users gets an empty list and no query. */
@ExtendWith(MockitoExtension.class)
class UserViewTest {

    @Mock private UserProfileService userProfileService;
    @Mock private UserDeleteService userDeleteService;
    @Mock private AccessEvaluator access;
    @Mock private I18nService i18n;
    @Mock private NotificationService notificationService;
    @Mock private QueryStatusBar<UserFilterDto> queryStatusBar;
    @Mock private UiComponentFactory<UserGridConfigurator, UserGridConfigurator.Parameters> gridConfiguratorFactory;
    @Mock private AccountOverlay overlay;
    @Mock private PaginationBar paginationBar;
    @Mock private SettingsPaginationBinding settingsPaginationBinding;

    @Test
    void refresh_callerWhoMayNotViewUsers_neverQueriesAndShowsAnEmptyPage() {
        when(access.canView()).thenReturn(false);
        UserView view = new UserView(userProfileService, userDeleteService, access, i18n, notificationService, queryStatusBar,
                gridConfiguratorFactory, overlay, paginationBar, settingsPaginationBinding);

        ReflectionTestUtils.invokeMethod(view, "refresh");

        verifyNoInteractions(userProfileService, queryStatusBar);
        verify(paginationBar).setTotalCount(0);
    }
}
