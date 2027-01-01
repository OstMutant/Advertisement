package org.ost.marketplace.ui.views.main.header;

import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.spring.annotation.SpringComponent;
import com.vaadin.flow.spring.annotation.UIScope;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;
import org.ost.marketplace.services.i18n.I18nService;
import org.ost.marketplace.services.i18n.LocaleProvider;
import org.ost.marketplace.services.auth.AuthContextService;
import org.ost.orchestrator.services.UserProfileService;

import java.util.List;
import java.util.Locale;

import static org.ost.marketplace.services.i18n.I18nKey.LOCALE_ENGLISH;
import static org.ost.marketplace.services.i18n.I18nKey.LOCALE_SELECTOR_LABEL;
import static org.ost.marketplace.services.i18n.I18nKey.LOCALE_UKRAINIAN;

/** UI-scoped language picker; a logged-in user's locale choice is persisted to their profile. */
@SpringComponent
@UIScope
@RequiredArgsConstructor
public class LocaleSelectorComponent extends HorizontalLayout {

    private final transient UserProfileService userProfileService;
    private final transient I18nService i18n;
    private final transient LocaleProvider localeProvider;
    private final transient AuthContextService authContextService;

    @PostConstruct
    protected void init() {
        addClassName("locale-selector");
        add(initLocaleSelect());
    }

    private ComboBox<LocaleWrapper> initLocaleSelect() {
        ComboBox<LocaleWrapper> localeSelect = new ComboBox<>();
        localeSelect.addClassName("locale-combobox");
        localeSelect.setAriaLabel(i18n.get(LOCALE_SELECTOR_LABEL));

        List<LocaleWrapper> locales = getAvailableLocales();
        localeSelect.setItems(locales);
        localeSelect.setItemLabelGenerator(LocaleWrapper::label);

        setCurrentLocale(localeSelect, locales);

        localeSelect.addValueChangeListener(event -> {
            LocaleWrapper newValue = event.getValue();
            if (newValue != null) {
                handleLocaleChange(newValue.locale());
            }
        });

        return localeSelect;
    }

    private List<LocaleWrapper> getAvailableLocales() {
        return List.of(
                new LocaleWrapper(i18n.get(LOCALE_ENGLISH), Locale.of("en")),
                new LocaleWrapper(i18n.get(LOCALE_UKRAINIAN), Locale.of("uk"))
        );
    }

    private void setCurrentLocale(ComboBox<LocaleWrapper> localeSelect, List<LocaleWrapper> locales) {
        Locale current = localeProvider.getCurrentLocale();
        locales.stream()
                .filter(wrapper -> wrapper.locale().getLanguage().equals(current.getLanguage()))
                .findFirst()
                .ifPresentOrElse(localeSelect::setValue, () -> localeSelect.setValue(locales.getFirst()));
    }

    private void handleLocaleChange(Locale newLocale) {
        authContextService.getCurrentUser().ifPresentOrElse(
                currentUser -> userProfileService.updateLocale(currentUser.id(), newLocale.toLanguageTag()),
                () -> {
                    UI ui = UI.getCurrent();
                    if (ui != null && ui.getSession() != null) {
                        ui.getSession().setLocale(newLocale);
                    }
                });
        localeProvider.refreshCurrentLocale();
        getUI().ifPresent(ui -> ui.getPage().reload());
    }

    /** ComboBox item pairing a display label with its Locale; the combo shows the label, not the Locale. */
    private record LocaleWrapper(String label, Locale locale) {
        @NotNull
        @Override
        public String toString() {
            return label;
        }
    }
}
