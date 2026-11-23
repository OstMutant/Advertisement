package org.ost.marketplace.ui.views.main.tabs.referencedata;

import com.vaadin.flow.component.html.Div;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ost.marketplace.services.security.AccessEvaluator;
import org.ost.marketplace.ui.views.components.overlay.EntityOverlaySupport;
import org.ost.marketplace.ui.views.main.tabs.referencedata.overlay.CategoryOverlay;
import org.ost.orchestrator.services.TaxonCatalogService;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** The view is built for every session, so a caller who may not view the admin screens gets an empty list and no query. */
@ExtendWith(MockitoExtension.class)
class CategoryManagementViewTest {

    @Mock private TaxonCatalogService taxonCatalogService;
    @Mock private EntityOverlaySupport support;
    @Mock private AccessEvaluator access;
    @Mock private CategoryOverlay overlay;

    @Test
    void refresh_callerWhoMayNotViewTheScreen_neverQueriesAndOffersNoControls() {
        when(access.canView()).thenReturn(false);
        CategoryManagementView view = new CategoryManagementView(taxonCatalogService, support, access, overlay);
        Div listContainer = new Div(new Div());
        ReflectionTestUtils.setField(view, "listContainer", listContainer);

        ReflectionTestUtils.invokeMethod(view, "refresh");

        verifyNoInteractions(taxonCatalogService);
        assertThat(listContainer.getChildren()).isEmpty();
    }
}
