package org.ost.marketplace.ui.views.main;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.dependency.Uses;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.icon.Icon;
import com.vaadin.flow.component.icon.SvgIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.tabs.Tab;
import com.vaadin.flow.component.tabs.Tabs;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.timepicker.TimePicker;
import com.vaadin.flow.router.Route;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.ost.marketplace.services.security.AccessEvaluator;
import org.ost.marketplace.services.i18n.I18nService;
import org.ost.marketplace.ui.query.elements.fields.QueryDateTimeField;
import org.ost.marketplace.ui.query.elements.fields.QueryLongField;
import org.ost.marketplace.ui.views.main.header.HeaderBar;
import org.ost.marketplace.ui.views.main.tabs.advertisements.AdvertisementsView;
import org.ost.marketplace.ui.views.main.tabs.moderation.ModerationView;
import org.ost.marketplace.ui.views.main.tabs.providers.ProvidersView;
import org.ost.marketplace.ui.views.main.tabs.referencedata.ReferenceDataView;
import org.ost.marketplace.ui.views.main.tabs.timeline.TimelineView;
import org.ost.marketplace.ui.views.main.tabs.users.UserView;
import org.ost.marketplace.ui.views.services.NotificationService;
import org.ost.marketplace.ui.query.utils.TimeZoneUtil;
import org.ost.orchestrator.services.FeedbackAccessService;
import org.ost.orchestrator.services.ProviderProfileReadService;
import org.ost.orchestrator.services.TaxonCatalogService;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

import static org.ost.marketplace.services.i18n.I18nKey.MAIN_TAB_ADVERTISEMENTS;
import static org.ost.marketplace.services.i18n.I18nKey.MAIN_TAB_MODERATION;
import static org.ost.marketplace.services.i18n.I18nKey.MAIN_TAB_PROVIDERS;
import static org.ost.marketplace.services.i18n.I18nKey.MAIN_TAB_REFERENCE_DATA;
import static org.ost.marketplace.services.i18n.I18nKey.MAIN_TAB_TIMELINE;
import static org.ost.marketplace.services.i18n.I18nKey.MAIN_TAB_USERS;
import static org.ost.marketplace.services.i18n.I18nKey.MODERATION_NOTIFICATION_PROFILE_NOT_FOUND;

/** The app's single root route ({@code @Route("")}), assembling the top-level tab layout. */
@Route("")
@RequiredArgsConstructor
@Uses(Notification.class)
@Uses(Icon.class)
@Uses(SvgIcon.class)
@Uses(DatePicker.class)
@Uses(TimePicker.class)
@Uses(QueryDateTimeField.class)
@Uses(QueryLongField.class)
@Uses(IntegerField.class)
public class MainView extends VerticalLayout {

    private final transient HeaderBar headerBar;
    private final transient AdvertisementsView advertisementsView;
    private final transient ProvidersView providersView;
    private final transient UserView usersView;
    private final transient TimelineView timelineView;
    private final transient ReferenceDataView referenceDataView;
    private final transient ModerationView moderationView;
    private final transient AccessEvaluator access;
    private final transient I18nService i18n;
    private final transient FeedbackAccessService feedbackAccessService;
    private final transient TaxonCatalogService taxonCatalogService;
    private final transient ProviderProfileReadService providerProfileReadService;
    private final transient NotificationService notificationService;

    @PostConstruct
    public void init() {
        TimeZoneUtil.detectTimeZone();

        addClassName("main-view-root");
        setSizeFull();

        Map<Tab, Component> tabsToPages = new HashMap<>();
        Map<Tab, Supplier<Boolean>> pendingDeepLinkCheckers = new HashMap<>();
        Map<Tab, Runnable> onSelect = new HashMap<>();

        Tab advertisementTab = new Tab(i18n.get(MAIN_TAB_ADVERTISEMENTS));
        Tabs tabs = buildTabs(advertisementTab);
        Div pages = buildPages();

        tabsToPages.put(advertisementTab, advertisementsView);
        pendingDeepLinkCheckers.put(advertisementTab, advertisementsView::openPendingDeepLinkIfAny);

        Tab providersTab = null;
        if (providerProfileReadService.isAvailable()) {
            providersTab = new Tab(i18n.get(MAIN_TAB_PROVIDERS));
            tabs.add(providersTab);
            pages.add(providersView);
            tabsToPages.put(providersTab, providersView);
            pendingDeepLinkCheckers.put(providersTab, providersView::openPendingDeepLinkIfAny);
            onSelect.put(providersTab, providersView::refreshOnTabSelect);
            providersView.setVisible(false);
        }
        final Tab providersTabForModeration = providersTab;

        if (access.canView()) {
            Tab usersTab = new Tab(i18n.get(MAIN_TAB_USERS));
            tabs.add(usersTab);
            pages.add(usersView);
            tabsToPages.put(usersTab, usersView);
            onSelect.put(usersTab, usersView::refreshOnTabSelect);
            usersView.setVisible(false);

            Tab timelineTab = new Tab(i18n.get(MAIN_TAB_TIMELINE));
            tabs.add(timelineTab);
            pages.add(timelineView);
            tabsToPages.put(timelineTab, timelineView);
            onSelect.put(timelineTab, timelineView::refreshOnTabSelect);
            timelineView.setVisible(false);

            if (feedbackAccessService.isAvailable()) {
                Tab moderationTab = new Tab(i18n.get(MAIN_TAB_MODERATION));
                tabs.add(moderationTab);
                pages.add(moderationView);
                tabsToPages.put(moderationTab, moderationView);
                onSelect.put(moderationTab, moderationView::refreshOnTabSelect);
                moderationView.setVisible(false);

                if (providersTabForModeration != null) {
                    Tab finalProvidersTab = providersTabForModeration;
                    moderationView.setOnOpenProviderProfile(providerId -> {
                        Tab previousTab = tabs.getSelectedTab();
                        if (providersView.openProfileOverlay(providerId, () -> tabs.setSelectedTab(previousTab))) {
                            tabs.setSelectedTab(finalProvidersTab);
                        } else {
                            notificationService.error(MODERATION_NOTIFICATION_PROFILE_NOT_FOUND);
                        }
                    });
                }
            }

            if (taxonCatalogService.isAvailable()) {
                Tab refDataTab = new Tab(i18n.get(MAIN_TAB_REFERENCE_DATA));
                tabs.add(refDataTab);
                pages.add(referenceDataView);
                tabsToPages.put(refDataTab, referenceDataView);
                onSelect.put(refDataTab, referenceDataView::refreshOnTabSelect);
                referenceDataView.setVisible(false);
            }
        }

        tabs.addSelectedChangeListener(_ -> {
            tabsToPages.values().forEach(page -> page.setVisible(false));
            Component selected = tabsToPages.get(tabs.getSelectedTab());
            selected.setVisible(true);
            onSelect.getOrDefault(tabs.getSelectedTab(), () -> {}).run();
        });

        // Settings is a modal overlay, not a tab -- closing it never fires tabs' own selection-change event.
        headerBar.setOnSettingsClosed(() -> {
            if (tabsToPages.get(tabs.getSelectedTab()) == providersView) providersView.refreshOnTabSelect();
        });

        headerBar.addClassName("main-header");
        add(headerBar, tabs, pages);

        pendingDeepLinkCheckers.entrySet().stream()
                .filter(e -> e.getValue().get())
                .findFirst()
                .ifPresent(e -> tabs.setSelectedTab(e.getKey()));
    }

    private Tabs buildTabs(Tab initialTab) {
        Tabs tabs = new Tabs(initialTab);
        tabs.setSelectedTab(initialTab);
        tabs.addClassName("main-tabs");
        return tabs;
    }

    private Div buildPages() {
        Div pages = new Div(advertisementsView);
        pages.setSizeFull();
        pages.addClassName("main-pages");
        advertisementsView.setVisible(true);
        return pages;
    }
}