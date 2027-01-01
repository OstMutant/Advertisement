package org.ost.marketplace.ui.views.main.tabs.users;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.grid.ColumnTextAlign;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.data.renderer.ComponentRenderer;
import com.vaadin.flow.spring.annotation.SpringComponent;
import lombok.*;
import org.ost.platform.user.dto.UserDto;
import org.ost.marketplace.services.i18n.I18nService;
import org.ost.marketplace.ui.query.utils.TimeZoneUtil;
import org.ost.marketplace.ui.core.Configurable;
import org.ost.marketplace.ui.views.rules.I18nParams;
import org.ost.marketplace.ui.views.components.buttons.action.DeleteActionButton;
import org.ost.marketplace.ui.views.components.buttons.action.EditActionButton;
import org.springframework.context.annotation.Scope;

import java.util.function.Consumer;
import java.util.function.Predicate;

import static com.vaadin.flow.component.orderedlayout.FlexComponent.Alignment.CENTER;
import static org.ost.marketplace.services.i18n.I18nKey.*;

/** Builds the user grid columns and row actions; the delete button per row is shown only when canDelete accepts the user. */
@SpringComponent
@Scope("prototype")
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public class UserGridConfigurator implements Configurable<UserGridConfigurator, UserGridConfigurator.Parameters>, I18nParams {

    /** The grid plus the view and edit consumers the configurator wires into each row; all five fields are @NonNull. */
    @Value
    @lombok.Builder
    public static class Parameters {
        @NonNull Grid<UserDto>     grid;
        @NonNull Consumer<UserDto> onView;
        @NonNull Consumer<UserDto> onEdit;
        @NonNull Consumer<UserDto> onDelete;
        @NonNull Predicate<UserDto> canDelete;
    }

    @Getter
    private final I18nService                             i18nService;

    @Override
    public UserGridConfigurator configure(Parameters p) {
        Grid<UserDto> grid = p.getGrid();

        grid.setSizeFull();
        grid.addItemClickListener(e -> p.getOnView().accept(e.getItem()));

        grid.addColumn(UserDto::id)
                .setAutoWidth(true).setFlexGrow(0).setTextAlign(ColumnTextAlign.END)
                .setHeader(getHeader(getValue(USER_VIEW_HEADER_ID)));

        grid.addColumn(new ComponentRenderer<>(user -> {
                    Span nameSpan = new Span(user.name());
                    nameSpan.addClassName("user-grid-name");
                    nameSpan.setTestId("user-grid-name");
                    Span emailSpan = new Span(user.email());
                    emailSpan.addClassName("user-grid-email");
                    emailSpan.setTestId("user-grid-email");
                    VerticalLayout layout = new VerticalLayout(nameSpan, emailSpan);
                    layout.setSpacing(false);
                    layout.setPadding(false);
                    layout.setMargin(false);
                    return layout;
                }))
                .setFlexGrow(1)
                .setHeader(getDualHeader(getValue(USER_VIEW_HEADER_NAME), getValue(USER_VIEW_HEADER_EMAIL)));

        grid.addColumn(new ComponentRenderer<>(user -> {
                    Span badge = new Span(user.role().name());
                    badge.addClassName("user-role-badge");
                    badge.setTestId("user-grid-role");
                    badge.addClassName("user-role-" + user.role().name().toLowerCase());
                    return badge;
                }))
                .setAutoWidth(true).setFlexGrow(0)
                .setHeader(getHeader(getValue(USER_VIEW_HEADER_ROLE)));

        grid.addColumn(user -> TimeZoneUtil.formatInstantHuman(user.createdAt()))
                .setAutoWidth(true).setFlexGrow(0)
                .setHeader(getHeader(getValue(USER_VIEW_HEADER_CREATED)));

        grid.addColumn(user -> TimeZoneUtil.formatInstantHuman(user.updatedAt()))
                .setAutoWidth(true).setFlexGrow(0)
                .setHeader(getHeader(getValue(USER_VIEW_HEADER_UPDATED)));

        grid.addColumn(new ComponentRenderer<>(user -> {
                    Button edit = new EditActionButton(getValue(USER_VIEW_BUTTON_EDIT), () -> p.getOnEdit().accept(user));
                    Button delete = new DeleteActionButton(getValue(USER_VIEW_BUTTON_DELETE), () -> p.getOnDelete().accept(user));
                    delete.setVisible(p.getCanDelete().test(user));
                    HorizontalLayout layout = new HorizontalLayout(edit, delete);
                    layout.addClassName("user-grid-actions");
                    layout.setTestId("user-grid-actions");
                    return layout;
                }))
                .setHeader(getHeader(getValue(USER_VIEW_HEADER_ACTIONS)))
                .setAutoWidth(true)
                .setFlexGrow(0).setTextAlign(ColumnTextAlign.CENTER);

        return this;
    }

    private static Component getHeader(String label) {
        Span span = new Span(label);
        span.addClassName("user-grid-header");
        return span;
    }

    private static Component getDualHeader(String label1, String label2) {
        HorizontalLayout layout = new HorizontalLayout(new Span(label1), new Span(" / "), new Span(label2));
        layout.setAlignItems(CENTER);
        layout.addClassName("user-grid-header");
        return layout;
    }
}
