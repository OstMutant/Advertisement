package org.ost.marketplace.ui.views.main.tabs.referencedata;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.html.ListItem;
import com.vaadin.flow.component.html.UnorderedList;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Answers;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ost.marketplace.services.i18n.I18nKey;
import org.ost.marketplace.services.i18n.I18nService;
import org.ost.marketplace.services.i18n.LocaleProvider;
import org.ost.marketplace.services.security.AccessEvaluator;
import org.ost.marketplace.ui.query.QueryBlock;
import org.ost.marketplace.ui.query.QueryStatusBar;
import org.ost.marketplace.ui.query.sort.CustomSort;
import org.ost.marketplace.ui.views.components.PaginationBar;
import org.ost.marketplace.ui.views.components.buttons.UiIconButton;
import org.ost.marketplace.ui.views.components.overlay.EntityOverlaySupport;
import org.ost.marketplace.ui.views.main.tabs.referencedata.overlay.CategoryOverlay;
import org.ost.marketplace.ui.views.services.pagination.SettingsPaginationBinding;
import org.ost.orchestrator.services.TaxonCatalogService;
import org.ost.platform.taxon.dto.TaxonFilterDto;
import org.ost.platform.taxon.model.TaxonStateFilter;
import org.ost.platform.taxon.model.TaxonType;
import org.springframework.data.domain.Sort;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** The category screen asks only for the page it shows, offers a refresh when the total changed, names why a list is empty, and queries nothing for a caller who may not view it. */
@ExtendWith(MockitoExtension.class)
class CategoryManagementViewTest {

    @Mock private TaxonCatalogService taxonCatalogService;
    @Mock private EntityOverlaySupport support;
    @Mock private AccessEvaluator access;
    @Mock private CategoryOverlay overlay;
    @Mock(answer = Answers.RETURNS_DEEP_STUBS) private QueryStatusBar<TaxonFilterDto> queryStatusBar;
    @Mock(answer = Answers.RETURNS_DEEP_STUBS) private QueryBlock<TaxonFilterDto> queryBlock;
    @Mock private PaginationBar paginationBar;
    @Mock private SettingsPaginationBinding settingsPaginationBinding;
    @Mock private I18nService i18n;
    @Mock private LocaleProvider localeProvider;

    @Mock private UiIconButton refreshButton;

    private final UnorderedList listContainer = new UnorderedList(new ListItem());

    private CategoryManagementView view() {
        CategoryManagementView view = new CategoryManagementView(taxonCatalogService, support, access, overlay,
                queryStatusBar, paginationBar, settingsPaginationBinding, localeProvider);
        ReflectionTestUtils.setField(view, "listContainer", listContainer);
        ReflectionTestUtils.setField(view, "refreshButton", refreshButton);
        return view;
    }

    private void refreshWith(TaxonFilterDto filter) {
        when(access.canView()).thenReturn(true);
        when(queryStatusBar.getQueryBlock()).thenReturn(queryBlock);
        when(queryBlock.getFilterProcessor().getOriginalFilter()).thenReturn(filter);
        ReflectionTestUtils.invokeMethod(view(), "refresh");
    }

    private String shownText() {
        return listContainer.getChildren().map(Component::getElement).map(element -> element.getText()).findFirst().orElseThrow();
    }

    @Test
    void refresh_callerWhoMayNotViewTheScreen_neverQueriesAndOffersNoControls() {
        when(access.canView()).thenReturn(false);

        ReflectionTestUtils.invokeMethod(view(), "refresh");

        verifyNoInteractions(taxonCatalogService);
        assertThat(listContainer.getChildren()).isEmpty();
        verify(paginationBar).setTotalCount(0);
    }

    @Test
    void refresh_emptyDictionary_saysThereAreNoEntries_andAsksForNoPage() {
        when(support.getI18n()).thenReturn(i18n);
        when(i18n.get(I18nKey.CATEGORY_VIEW_EMPTY)).thenReturn("empty");

        refreshWith(TaxonFilterDto.empty());

        assertThat(listContainer.getChildren()).singleElement().isInstanceOf(ListItem.class);
        assertThat(shownText()).isEqualTo("empty");
        verify(taxonCatalogService, never()).getPageByType(any(), any(), any(), any());
    }

    @Test
    void refresh_filterThatMatchesNothing_saysNothingWasFound() {
        when(support.getI18n()).thenReturn(i18n);
        when(i18n.get(I18nKey.REFERENCE_DATA_NOTHING_FOUND)).thenReturn("nothing found");

        refreshWith(TaxonFilterDto.of(TaxonStateFilter.DELETED));

        assertThat(shownText()).isEqualTo("nothing found");
    }

    @Test
    void refresh_setsTheTotalBeforeReadingThePageNumber_soAVanishedPageIsLeft() {
        TaxonFilterDto filter = TaxonFilterDto.empty();
        when(taxonCatalogService.countByType(TaxonType.CATEGORY, filter)).thenReturn(45L);
        when(paginationBar.getPageSize()).thenReturn(20);
        when(paginationBar.getCurrentPage()).thenReturn(2);
        CustomSort sort = new CustomSort(Sort.by("name"));
        when(queryBlock.getSortProcessor().getOriginalSort()).thenReturn(sort);

        refreshWith(filter);

        InOrder order = inOrder(paginationBar, taxonCatalogService);
        order.verify(paginationBar).setTotalCount(45);
        order.verify(paginationBar).getCurrentPage();
        order.verify(taxonCatalogService).getPageByType(any(), any(), any(), any());
        verify(taxonCatalogService, never()).getUsageCounts(any());
    }

    @Test
    void refresh_asksForThePageInTheLocaleOfTheUser() {
        Locale ukrainian = Locale.forLanguageTag("uk");
        TaxonFilterDto filter = TaxonFilterDto.empty();
        when(localeProvider.getCurrentLocale()).thenReturn(ukrainian);
        when(taxonCatalogService.countByType(TaxonType.CATEGORY, filter)).thenReturn(1L);
        when(paginationBar.getPageSize()).thenReturn(20);
        when(paginationBar.getCurrentPage()).thenReturn(0);
        when(queryBlock.getSortProcessor().getOriginalSort()).thenReturn(new CustomSort(Sort.by("name")));

        refreshWith(filter);

        verify(taxonCatalogService).getPageByType(eq(TaxonType.CATEGORY), eq(ukrainian), eq(filter), any());
    }

    private void closeFormWithTotal(long total) {
        when(queryStatusBar.getQueryBlock()).thenReturn(queryBlock);
        when(queryBlock.getFilterProcessor().getOriginalFilter()).thenReturn(TaxonFilterDto.empty());
        when(taxonCatalogService.countByType(TaxonType.CATEGORY, TaxonFilterDto.empty())).thenReturn(total);
        CategoryManagementView view = view();
        ReflectionTestUtils.setField(view, "lastKnownTotal", 3);
        ReflectionTestUtils.invokeMethod(view, "checkForChanges");
    }

    @Test
    void checkForChanges_totalChanged_offersARefresh() {
        closeFormWithTotal(4);

        verify(refreshButton).setVisible(true);
    }

    @Test
    void checkForChanges_totalUnchanged_offersNone() {
        closeFormWithTotal(3);

        verify(refreshButton).setVisible(false);
    }

    @Test
    void refreshOnTabSelect_calledTwice_queriesTwice() {
        TaxonFilterDto filter = TaxonFilterDto.empty();
        when(support.getI18n()).thenReturn(i18n);
        when(i18n.get(I18nKey.CATEGORY_VIEW_EMPTY)).thenReturn("empty");
        when(access.canView()).thenReturn(true);
        when(queryStatusBar.getQueryBlock()).thenReturn(queryBlock);
        when(queryBlock.getFilterProcessor().getOriginalFilter()).thenReturn(filter);
        when(taxonCatalogService.countByType(TaxonType.CATEGORY, filter)).thenReturn(0L);
        CategoryManagementView view = view();

        view.refreshOnTabSelect();
        view.refreshOnTabSelect();

        verify(taxonCatalogService, times(2)).countByType(TaxonType.CATEGORY, filter);
    }
}
