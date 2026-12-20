package org.ost.marketplace.ui.views.main.tabs.users;

import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.icon.VaadinIcon;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Answers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ost.marketplace.services.i18n.I18nService;
import org.ost.marketplace.services.security.AccessEvaluator;
import org.ost.marketplace.ui.core.UiComponentFactory;
import org.ost.marketplace.ui.query.QueryBlock;
import org.ost.marketplace.ui.query.QueryStatusBar;
import org.ost.marketplace.ui.views.components.PaginationBar;
import org.ost.marketplace.ui.views.components.buttons.UiIconButton;
import org.ost.marketplace.ui.views.main.header.account.AccountOverlay;
import org.ost.marketplace.ui.views.services.NotificationService;
import org.ost.marketplace.ui.views.services.pagination.SettingsPaginationBinding;
import org.ost.orchestrator.services.UserDeleteService;
import org.ost.orchestrator.services.UserProfileService;
import org.ost.platform.user.dto.UserDto;
import org.ost.platform.user.dto.UserFilterDto;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.times;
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
    @Mock(answer = Answers.RETURNS_DEEP_STUBS) private QueryBlock<UserFilterDto> queryBlock;

    @Test
    void refresh_callerWhoMayNotViewUsers_neverQueriesAndEmptiesTheRowsShownBefore() {
        when(access.canView()).thenReturn(false);
        UserView view = new UserView(userProfileService, userDeleteService, access, i18n, notificationService, queryStatusBar,
                gridConfiguratorFactory, overlay, paginationBar, settingsPaginationBinding);
        Grid<UserDto> grid = new Grid<>(UserDto.class, false);
        grid.setItems(List.of(new UserDto(1L, "Shown before", "shown@example.com", null, null, null, 0L)));
        UiIconButton refreshButton = new UiIconButton("refresh", VaadinIcon.REFRESH.create());
        refreshButton.setVisible(true);
        ReflectionTestUtils.setField(view, "grid", grid);
        ReflectionTestUtils.setField(view, "refreshButton", refreshButton);

        ReflectionTestUtils.invokeMethod(view, "refresh");

        verifyNoInteractions(userProfileService, queryStatusBar);
        assertThat(grid.getListDataView().getItemCount()).isZero();
        assertThat(refreshButton.isVisible()).isFalse();
        verify(paginationBar).setTotalCount(0);
    }

    @Test
    void refreshOnTabSelect_calledTwice_queriesTwice() {
        when(access.canView()).thenReturn(true);
        when(queryStatusBar.getQueryBlock()).thenReturn(queryBlock);
        UserView view = new UserView(userProfileService, userDeleteService, access, i18n, notificationService, queryStatusBar,
                gridConfiguratorFactory, overlay, paginationBar, settingsPaginationBinding);
        ReflectionTestUtils.setField(view, "grid", new Grid<>(UserDto.class, false));
        ReflectionTestUtils.setField(view, "refreshButton", new UiIconButton("refresh", VaadinIcon.REFRESH.create()));

        view.refreshOnTabSelect();
        view.refreshOnTabSelect();

        verify(userProfileService, times(2)).count(any());
    }
}
