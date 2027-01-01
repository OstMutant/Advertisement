package org.ost.marketplace.ui.views.main.tabs.referencedata;

import java.util.stream.Collectors;
import java.util.Set;
import org.springframework.data.domain.PageRequest;
import org.ost.platform.user.dto.UserSettingsDto;
import org.ost.platform.taxon.dto.TaxonFilterDto;
import org.ost.marketplace.ui.views.services.pagination.SettingsPaginationBinding;
import org.ost.marketplace.ui.views.components.PaginationBar;
import org.ost.marketplace.ui.query.QueryStatusBar;
import org.ost.marketplace.ui.query.QueryBlock;
import jakarta.validation.ConstraintViolationException;
import jakarta.annotation.PreDestroy;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.ListItem;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.html.UnorderedList;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.ost.marketplace.services.i18n.I18nKey;
import org.ost.marketplace.services.i18n.LocaleProvider;
import org.ost.marketplace.services.security.AccessEvaluator;
import org.ost.marketplace.ui.views.components.buttons.UiIconButton;
import org.ost.marketplace.ui.views.components.buttons.UiPrimaryButton;
import org.ost.marketplace.ui.views.components.buttons.UiTertiaryButton;
import org.ost.marketplace.ui.views.components.dialogs.ConfirmActionDialog;
import org.ost.marketplace.ui.views.components.overlay.EntityOverlaySupport;
import org.ost.marketplace.ui.views.main.tabs.referencedata.overlay.TaxonManagementOverlay;
import org.ost.orchestrator.exception.AccessDeniedException;
import org.ost.orchestrator.services.TaxonCatalogService;
import org.ost.platform.taxon.dto.TaxonDto;
import org.ost.platform.taxon.model.TaxonType;

import java.util.List;
import java.util.Map;

import static org.ost.marketplace.services.i18n.I18nKey.REFERENCE_DATA_LOAD_ERROR;
import static org.ost.marketplace.services.i18n.I18nKey.REFERENCE_DATA_NOTHING_FOUND;
import static org.ost.marketplace.services.i18n.I18nKey.REFERENCE_DATA_BUTTON_ADD;
import static org.ost.marketplace.services.i18n.I18nKey.REFERENCE_DATA_TOOLTIP_REFRESH_AVAILABLE;
import static org.ost.marketplace.services.i18n.I18nKey.REFERENCE_DATA_USAGE_COUNT;
import static org.ost.marketplace.services.i18n.I18nKey.REFERENCE_DATA_VALIDATION_FAILED;

/** Shared list/row/delete/restore logic for a {@link TaxonType}-backed management screen, parameterized by the concrete City/Category subclass's labels, CSS prefix, and overlay. */
@Slf4j
public abstract class AbstractTaxonManagementView extends Div {

    /** The domain-specific i18n keys this view needs -- everything else is shared across every {@link TaxonType}. */
    public record Labels(
            I18nKey empty, I18nKey deletedLabel,
            I18nKey tooltipRestore, I18nKey tooltipEdit, I18nKey tooltipDelete,
            I18nKey confirmDeleteTitle, I18nKey confirmDeleteText, I18nKey confirmDeleteButton, I18nKey confirmCancelButton,
            I18nKey notificationDeleteError, I18nKey notificationDeleted, I18nKey notificationRestored,
            I18nKey listLabel) {}

    protected abstract TaxonCatalogService  getTaxonCatalogService();
    protected abstract EntityOverlaySupport getSupport();
    protected abstract AccessEvaluator      getAccess();
    protected abstract <O extends Div & TaxonManagementOverlay> O getOverlay();
    protected abstract TaxonType            getTaxonType();
    protected abstract String               getCssPrefix();
    protected abstract Labels               getLabels();
    protected abstract QueryStatusBar<TaxonFilterDto> getQueryStatusBar();
    protected abstract PaginationBar                  getPaginationBar();
    protected abstract SettingsPaginationBinding      getSettingsPaginationBinding();
    protected abstract LocaleProvider                 getLocaleProvider();

    private UnorderedList listContainer;
    private UiIconButton refreshButton;
    private int          lastKnownTotal = 0;

    @PostConstruct
    protected void init() {
        addClassName(getCssPrefix() + "-management-view");
        setTestId(getCssPrefix() + "-management-view");

        listContainer = new UnorderedList();
        listContainer.addClassName("taxon-list-container");
        // list-style: none drops the list role in Safari/VoiceOver, so the role is stated explicitly
        listContainer.getElement().setAttribute("role", "list");
        listContainer.getElement().setAttribute("aria-label", getSupport().getI18n().get(getLabels().listLabel()));
        getPaginationBar().addClassName("taxon-pagination");

        UiPrimaryButton addButton = new UiPrimaryButton(getSupport().getI18n().get(REFERENCE_DATA_BUTTON_ADD), VaadinIcon.PLUS.create());
        addButton.addClassName(getCssPrefix() + "-add-button");
        addButton.addClickListener(_ -> getOverlay().openForCreate(this::refresh, this::checkForChanges));
        addButton.setVisible(getAccess().canView());

        refreshButton = buildRefreshButton();
        HorizontalLayout actionsBar = new HorizontalLayout(addButton, refreshButton);
        actionsBar.addClassName("taxon-actions-bar");
        actionsBar.setAlignItems(HorizontalLayout.Alignment.CENTER);

        QueryBlock<TaxonFilterDto> queryBlock = getQueryStatusBar().getQueryBlock();
        queryBlock.setTestId(getCssPrefix() + "-query-block");
        add(getQueryStatusBar(), queryBlock, actionsBar, listContainer, getPaginationBar(), getOverlay());

        getPaginationBar().setPageChangeListener(_ -> refresh());
        queryBlock.addEventListener(() -> {
            getPaginationBar().setTotalCount(0);
            refresh();
        });
        getSettingsPaginationBinding().register(getPaginationBar(), UserSettingsDto::getTaxonPageSize, this::refresh);
    }

    @PreDestroy
    public void destroy() {
        getSettingsPaginationBinding().unregister();
    }

    public void refreshOnTabSelect() {
        refresh();
    }

    private UiIconButton buildRefreshButton() {
        UiIconButton button = new UiIconButton(getSupport().getI18n().get(REFERENCE_DATA_TOOLTIP_REFRESH_AVAILABLE), VaadinIcon.REFRESH.create());
        button.addClassName("taxon-refresh-button");
        button.setVisible(false);
        button.addClickListener(_ -> {
            getPaginationBar().resetToFirstPage();
            refresh();
        });
        return button;
    }

    private void checkForChanges() {
        TaxonFilterDto filter = getQueryStatusBar().getQueryBlock().getFilterProcessor().getOriginalFilter();
        long currentTotal;
        try {
            currentTotal = getTaxonCatalogService().countByType(getTaxonType(), filter);
        } catch (Exception _) {
            return;
        }
        refreshButton.setVisible(currentTotal != lastKnownTotal);
    }

    private void refresh() {
        listContainer.removeAll();
        refreshButton.setVisible(false);
        if (!getAccess().canView()) {
            getPaginationBar().setTotalCount(0);
            return;
        }
        QueryBlock<TaxonFilterDto> queryBlock = getQueryStatusBar().getQueryBlock();
        TaxonFilterDto filter = queryBlock.getFilterProcessor().getOriginalFilter();
        try {
            int total = Math.toIntExact(getTaxonCatalogService().countByType(getTaxonType(), filter));
            // Setting the total first moves back from a page that no longer exists.
            getPaginationBar().setTotalCount(total);
            lastKnownTotal = total;
            if (total == 0) {
                I18nKey message = filter.equals(TaxonFilterDto.empty()) ? getLabels().empty() : REFERENCE_DATA_NOTHING_FOUND;
                ListItem empty = new ListItem(getSupport().getI18n().get(message));
                empty.addClassName("taxon-empty-state");
                listContainer.add(empty);
                return;
            }
            PageRequest page = PageRequest.of(getPaginationBar().getCurrentPage(), getPaginationBar().getPageSize(),
                    queryBlock.getSortProcessor().getOriginalSort().getSort());
            List<TaxonDto> items = getTaxonCatalogService().getPageByType(getTaxonType(), getLocaleProvider().getCurrentLocale(), filter, page);
            Map<Long, Long> counts = items.isEmpty() ? Map.of() : getTaxonCatalogService()
                    .getUsageCounts(items.stream().map(TaxonDto::getId).collect(Collectors.toSet()));
            items.forEach(t -> listContainer.add(buildRow(t, counts.getOrDefault(t.getId(), 0L), t.isDeleted())));
        } catch (ConstraintViolationException ex) {
            log.warn("Validation error while fetching {}: {}", getTaxonType(), ex.getMessage(), ex);
            getSupport().getNotification().validationFailed(REFERENCE_DATA_VALIDATION_FAILED, ex);
            getPaginationBar().setTotalCount(0);
        } catch (Exception ex) {
            log.error("Failed to refresh {} list", getTaxonType(), ex);
            getSupport().getNotification().failure(REFERENCE_DATA_LOAD_ERROR, ex);
            listContainer.removeAll();
            getPaginationBar().setTotalCount(0);
        } finally {
            getQueryStatusBar().update();
        }
    }

    private ListItem buildRow(TaxonDto entity, long usageCount, boolean isDeleted) {
        Component name = buildName(entity, isDeleted);

        Span deletedBadge = new Span(getSupport().getI18n().get(getLabels().deletedLabel()));
        deletedBadge.addClassName("taxon-deleted-badge");
        deletedBadge.setVisible(isDeleted);

        Span countSpan = new Span(getSupport().getI18n().get(REFERENCE_DATA_USAGE_COUNT, usageCount));
        countSpan.addClassName("taxon-row-count");

        Div actions = buildRowActions(entity, isDeleted);

        HorizontalLayout row = new HorizontalLayout(name, deletedBadge, countSpan, actions);
        row.addClassName("taxon-row");
        row.setAlignItems(HorizontalLayout.Alignment.CENTER);

        ListItem wrapper = new ListItem(row);
        wrapper.addClassName("taxon-row-wrapper");
        wrapper.getElement().setAttribute("data-taxon-id", String.valueOf(entity.getId()));

        return wrapper;
    }

    private Component buildName(TaxonDto entity, boolean isDeleted) {
        if (isDeleted) {
            Span deletedName = new Span(entity.getName());
            deletedName.addClassNames("taxon-row-name", "taxon-row-deleted");
            return deletedName;
        }
        UiTertiaryButton openButton = new UiTertiaryButton(entity.getName(), true);
        openButton.addClassName("taxon-row-name");
        openButton.addClickListener(_ -> getOverlay().openForView(entity, this::updateRowInPlace, this::checkForChanges));
        return openButton;
    }

    private void updateRowInPlace(TaxonDto fresh) {
        String id = String.valueOf(fresh.getId());
        listContainer.getChildren()
                .filter(c -> id.equals(c.getElement().getAttribute("data-taxon-id")))
                .findFirst()
                .ifPresent(old -> {
                    int index = listContainer.getElement().indexOfChild(old.getElement());
                    long usageCount = getTaxonCatalogService().getUsageCounts(Set.of(fresh.getId())).getOrDefault(fresh.getId(), 0L);
                    ListItem updated = buildRow(fresh, usageCount, fresh.isDeleted());
                    listContainer.remove(old);
                    listContainer.getElement().insertChild(index, updated.getElement());
                });
    }

    private Div buildRowActions(TaxonDto entity, boolean isDeleted) {
        Div actions = new Div();
        actions.addClassName("taxon-row-actions");

        if (isDeleted) {
            UiIconButton restoreBtn = new UiIconButton(getSupport().getI18n().get(getLabels().tooltipRestore()), VaadinIcon.ARROW_BACKWARD.create());
            restoreBtn.addClickListener(e -> doRestore(entity));
            actions.add(restoreBtn);
        } else {
            UiIconButton editBtn = new UiIconButton(getSupport().getI18n().get(getLabels().tooltipEdit()), VaadinIcon.PENCIL.create());
            editBtn.addClickListener(e -> getOverlay().openForEdit(entity, this::updateRowInPlace, this::checkForChanges));

            UiIconButton deleteBtn = new UiIconButton(getSupport().getI18n().get(getLabels().tooltipDelete()), VaadinIcon.TRASH.create());
            deleteBtn.addClickListener(e -> confirmAndDelete(entity));

            actions.add(editBtn, deleteBtn);
        }
        return actions;
    }

    private void confirmAndDelete(TaxonDto entity) {
        new ConfirmActionDialog(
                getSupport().getI18n().get(getLabels().confirmDeleteTitle()),
                getSupport().getI18n().get(getLabels().confirmDeleteText(), entity.getName()),
                getSupport().getI18n().get(getLabels().confirmDeleteButton()),
                getSupport().getI18n().get(getLabels().confirmCancelButton()),
                () -> {
                    try {
                        getTaxonCatalogService().softDelete(entity.getId(), getAccess().getCurrentUserId(), entity.getVersion());
                        getSupport().getNotification().success(getLabels().notificationDeleted());
                        refresh();
                    } catch (AccessDeniedException e) {
                        log.warn("Access denied deleting {} id={}: {}", getTaxonType(), entity.getId(), e.getMessage());
                        getSupport().getNotification().accessDenied();
                    } catch (Exception e) {
                        log.error("Error deleting {} id={}", getTaxonType(), entity.getId(), e);
                        getSupport().getNotification().failure(getLabels().notificationDeleteError(), e);
                    }
                }
        ).open();
    }

    private void doRestore(TaxonDto entity) {
        try {
            getTaxonCatalogService().restore(entity.getId(), getAccess().getCurrentUserId());
            getSupport().getNotification().success(getLabels().notificationRestored());
            refresh();
        } catch (AccessDeniedException e) {
            log.warn("Access denied restoring {} id={}: {}", getTaxonType(), entity.getId(), e.getMessage());
            getSupport().getNotification().accessDenied();
        } catch (Exception e) {
            log.error("Error restoring {} id={}", getTaxonType(), entity.getId(), e);
            getSupport().getNotification().failure(getLabels().notificationDeleteError(), e);
        }
    }
}
