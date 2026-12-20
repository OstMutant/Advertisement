package org.ost.marketplace.ui.views.main.tabs.referencedata.overlay.modes;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.FieldSet;
import org.ost.marketplace.ui.views.components.overlay.OverlayFormCard;
import org.ost.marketplace.ui.views.utils.TaxonLocaleGroupUtil;
import com.vaadin.flow.data.binder.Setter;
import com.vaadin.flow.data.validator.StringLengthValidator;
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.function.ValueProvider;
import org.ost.marketplace.ui.dto.EditDto;
import org.ost.marketplace.ui.views.components.fields.UiTextArea;
import org.ost.marketplace.ui.views.components.fields.UiTextField;
import org.ost.marketplace.ui.views.components.overlay.OverlayFormBinder;
import org.ost.platform.core.model.SupportedLocales;
import org.ost.platform.taxon.dto.TaxonSnapshotDto;
import org.ost.platform.taxon.dto.TaxonTranslationDto;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Shared EN/UK locale-form mechanics reused by {@code CategoryFormOverlayModeHandler} and
 * {@code CityFormOverlayModeHandler} -- composition, not inheritance, since the two handlers
 * differ in DTO type, save-path {@code TaxonType}, and audit/history wiring beyond what this
 * class covers.
 */
class LocaleTranslationForm<T extends EditDto> {

    // Nested records are static and cannot use the enclosing T, so each declares its own, as OverlayFormBinder.Parameters<T> does.
    /** One locale's bound widgets and accessors; the form holds two, index 0 for the EN field and index 1 for the UK field. */
    record Field<T>(UiTextField nameField, UiTextArea descriptionField,
            ValueProvider<T, String> getName, Setter<T, String> setName,
            ValueProvider<T, String> getDescription, Setter<T, String> setDescription,
            ValueProvider<TaxonSnapshotDto, String> getSnapshotName, ValueProvider<TaxonSnapshotDto, String> getSnapshotDescription) {}

    /** Per-locale property accessors for a taxon DTO and its snapshot, passed to the form constructor as EN and UK pairs. */
    record Accessors<T>(ValueProvider<T, String> getName, Setter<T, String> setName,
            ValueProvider<T, String> getDescription, Setter<T, String> setDescription,
            ValueProvider<TaxonSnapshotDto, String> getSnapshotName, ValueProvider<TaxonSnapshotDto, String> getSnapshotDescription) {}

    /** Translated UI strings for the EN/UK form: field captions, placeholders and validation messages. */
    record Labels(String fieldName, String fieldNamePlaceholder,
            String fieldDescription, String fieldDescriptionPlaceholder,
            String validationNameRequired, String validationNameLength,
            String validationDescriptionRequired, String validationDescriptionLength,
            String localeTabEn, String localeTabUk) {}

    private final List<Field<T>> fields;
    private final Labels         labels;

    LocaleTranslationForm(String fieldNameTestId, String fieldDescriptionTestId, Labels labels,
                           Accessors<T> en, Accessors<T> uk) {
        this.labels = labels;
        UiTextField nameEn = new UiTextField(labels.fieldName(), labels.fieldNamePlaceholder(), TaxonTranslationDto.NAME_MAX_LENGTH, true, fieldNameTestId);
        UiTextArea  descEn = new UiTextArea(labels.fieldDescription(), labels.fieldDescriptionPlaceholder(), TaxonTranslationDto.DESCRIPTION_MAX_LENGTH, true, fieldDescriptionTestId);
        UiTextField nameUk = new UiTextField(labels.fieldName(), labels.fieldNamePlaceholder(), TaxonTranslationDto.NAME_MAX_LENGTH, true, fieldNameTestId);
        UiTextArea  descUk = new UiTextArea(labels.fieldDescription(), labels.fieldDescriptionPlaceholder(), TaxonTranslationDto.DESCRIPTION_MAX_LENGTH, true, fieldDescriptionTestId);
        this.fields = List.of(
                new Field<>(nameEn, descEn, en.getName(), en.setName(), en.getDescription(), en.setDescription(),
                        en.getSnapshotName(), en.getSnapshotDescription()),
                new Field<>(nameUk, descUk, uk.getName(), uk.setName(), uk.getDescription(), uk.setDescription(),
                        uk.getSnapshotName(), uk.getSnapshotDescription())
        );
    }

    void wireValueChangeListeners(Runnable onChange) {
        for (Field<T> f : fields) {
            f.nameField().setValueChangeMode(ValueChangeMode.EAGER);
            f.descriptionField().setValueChangeMode(ValueChangeMode.EAGER);
            f.nameField().addValueChangeListener(_ -> onChange.run());
            f.descriptionField().addValueChangeListener(_ -> onChange.run());
        }
    }

    void bindValidation(OverlayFormBinder<T> binder) {
        for (Field<T> f : fields) {
            binder.getBinder().forField(f.nameField())
                    .asRequired(labels.validationNameRequired())
                    .withValidator(value -> !value.isBlank(), labels.validationNameRequired())
                    .withValidator(new StringLengthValidator(labels.validationNameLength(), 1, TaxonTranslationDto.NAME_MAX_LENGTH))
                    .bind(f.getName(), f.setName());
            binder.getBinder().forField(f.descriptionField())
                    .asRequired(labels.validationDescriptionRequired())
                    .withValidator(value -> !value.isBlank(), labels.validationDescriptionRequired())
                    .withValidator(new StringLengthValidator(labels.validationDescriptionLength(), 1, TaxonTranslationDto.DESCRIPTION_MAX_LENGTH))
                    .bind(f.getDescription(), f.setDescription());
        }
    }

    void copyLocaleFields(T src, T tgt) {
        for (Field<T> f : fields) {
            f.setName().accept(tgt, f.getName().apply(src));
            f.setDescription().accept(tgt, f.getDescription().apply(src));
        }
    }

    void restoreFromSnapshot(TaxonSnapshotDto snapshot, T dto) {
        for (Field<T> f : fields) {
            f.setName().accept(dto, f.getSnapshotName().apply(snapshot));
            f.setDescription().accept(dto, f.getSnapshotDescription().apply(snapshot));
        }
    }

    Map<Locale, TaxonTranslationDto> extractTranslations(T dto) {
        Field<T> en = fields.get(0);
        Field<T> uk = fields.get(1);
        return Map.of(
                Locale.forLanguageTag(SupportedLocales.ENGLISH_TAG), TaxonTranslationDto.builder().locale(SupportedLocales.ENGLISH_TAG)
                        .name(en.getName().apply(dto)).description(en.getDescription().apply(dto)).build(),
                Locale.forLanguageTag(SupportedLocales.UKRAINIAN_TAG), TaxonTranslationDto.builder().locale(SupportedLocales.UKRAINIAN_TAG)
                        .name(uk.getName().apply(dto)).description(uk.getDescription().apply(dto)).build()
        );
    }

    void applyTranslations(T dto, List<TaxonTranslationDto> translations) {
        for (TaxonTranslationDto t : translations) {
            if ("en".equals(t.getLocale())) {
                fields.get(0).setName().accept(dto, t.getName());
                fields.get(0).setDescription().accept(dto, t.getDescription());
            } else if ("uk".equals(t.getLocale())) {
                fields.get(1).setName().accept(dto, t.getName());
                fields.get(1).setDescription().accept(dto, t.getDescription());
            }
        }
    }

    Div buildFieldsCard(Component sectionIcon, String sectionLabel) {
        FieldSet enContent = TaxonLocaleGroupUtil.of(labels.localeTabEn(), fields.get(0).nameField(), fields.get(0).descriptionField());
        FieldSet ukContent = TaxonLocaleGroupUtil.of(labels.localeTabUk(), fields.get(1).nameField(), fields.get(1).descriptionField());

        return new OverlayFormCard(sectionIcon, sectionLabel, enContent, ukContent);
    }
}
