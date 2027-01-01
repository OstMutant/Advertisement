package org.ost.marketplace.ui.views.main.tabs.referencedata;

import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.tabs.Tab;
import com.vaadin.flow.component.tabs.Tabs;
import com.vaadin.flow.spring.annotation.SpringComponent;
import com.vaadin.flow.spring.annotation.UIScope;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.ost.marketplace.services.i18n.I18nService;

import java.util.HashMap;
import java.util.Map;

import static org.ost.marketplace.services.i18n.I18nKey.REFERENCE_DATA_TAB_CATEGORIES;
import static org.ost.marketplace.services.i18n.I18nKey.REFERENCE_DATA_TAB_CITIES;

/** Hosts the categories and cities management pages as sub-tabs; the cities page stays hidden until its tab is selected. */
@SpringComponent
@UIScope
@RequiredArgsConstructor
public class ReferenceDataView extends VerticalLayout {

    private final I18nService i18n;
    private final CategoryManagementView categoryManagementView;
    private final CityManagementView cityManagementView;

    private final Map<Tab, AbstractTaxonManagementView> subTabPages = new HashMap<>();
    private Tabs subTabs;

    @PostConstruct
    protected void init() {
        addClassName("reference-data-view");
        setSizeFull();
        setPadding(false);
        setSpacing(false);

        Tab categoriesTab = new Tab(i18n.get(REFERENCE_DATA_TAB_CATEGORIES));
        Tab citiesTab = new Tab(i18n.get(REFERENCE_DATA_TAB_CITIES));
        subTabs = new Tabs(categoriesTab, citiesTab);
        subTabs.addClassName("reference-data-sub-tabs");

        subTabPages.put(categoriesTab, categoryManagementView);
        subTabPages.put(citiesTab, cityManagementView);

        cityManagementView.setVisible(false);

        Div pages = new Div(categoryManagementView, cityManagementView);
        pages.setSizeFull();
        pages.addClassName("reference-data-pages");

        subTabs.addSelectedChangeListener(_ -> {
            subTabPages.values().forEach(page -> page.setVisible(false));
            subTabPages.get(subTabs.getSelectedTab()).setVisible(true);
            refreshOnTabSelect();
        });

        add(subTabs, pages);
    }

    public void refreshOnTabSelect() {
        subTabPages.get(subTabs.getSelectedTab()).refreshOnTabSelect();
    }
}
