package org.ost.marketplace.ui.query;

import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.Shortcuts;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import lombok.Getter;
import org.ost.marketplace.services.i18n.I18nService;
import org.ost.marketplace.services.i18n.I18nKey;
import org.springframework.data.domain.Sort.Direction;

import java.util.List;
import java.util.function.BiFunction;

/** Status line summarising active filters and sort; a click toggles the query block's visibility. */
public class QueryStatusBar<T> extends VerticalLayout {

    /** I18n keys for each status-line fragment; defaults() maps them to the QUERY_STATUS_* keys, except the sort directions, which use SORT_DIRECTION_ASC and SORT_DIRECTION_DESC. */
    public record Labels(
            I18nKey filtersNone,
            I18nKey filtersPrefix,
            I18nKey sortNone,
            I18nKey sortPrefix,
            I18nKey sortAsc,
            I18nKey sortDesc) {

        public static Labels defaults() {
            return new Labels(I18nKey.QUERY_STATUS_FILTERS_NONE, I18nKey.QUERY_STATUS_FILTERS_PREFIX,
                    I18nKey.QUERY_STATUS_SORT_NONE, I18nKey.QUERY_STATUS_SORT_PREFIX,
                    I18nKey.SORT_DIRECTION_ASC, I18nKey.SORT_DIRECTION_DESC);
        }
    }

    private final Span filterInfo = span("query-status-bar-filter-info");
    private final Span sortInfo   = span("query-status-bar-sort-info");
    private final Span separator  = spanWithText("|", "query-status-bar-separator");
    private final Span toggleIcon = spanWithText("▸", "query-status-bar-toggle-icon");

    private final transient I18nService   i18n;
    private final transient Labels        labels;
    @Getter
    private final transient QueryBlock<T> queryBlock;

    public QueryStatusBar(I18nService i18n, QueryBlock<T> queryBlock, Labels labels) {
        this.i18n       = i18n;
        this.labels     = labels;
        this.queryBlock = queryBlock;

        addClassName("query-status-bar");
        getElement().setAttribute("role", "button");
        getElement().setAttribute("tabindex", "0");
        setPadding(false);
        setSpacing(false);

        HorizontalLayout row = new HorizontalLayout(toggleIcon, filterInfo, separator, sortInfo);
        row.setAlignItems(FlexComponent.Alignment.BASELINE);
        row.addClassName("query-status-bar-row");
        add(row);

        update();
        syncExpanded();

        getElement().addEventListener("click", _ -> toggleVisibility());
        Shortcuts.addShortcutListener(this, this::toggleVisibility, Key.ENTER).listenOn(this);
        Shortcuts.addShortcutListener(this, this::toggleVisibility, Key.SPACE).listenOn(this);
    }

    public void update() {
        List<String> filters = queryBlock.getFilterProcessor().getActiveFilterDescriptions();
        filterInfo.setText(buildStatusText(filters, labels.filtersNone(), labels.filtersPrefix()));

        List<String> sorts = queryBlock.getSortProcessor().loopSortDescriptions(getSortDescriptionFunction());
        sortInfo.setText(buildStatusText(sorts, labels.sortNone(), labels.sortPrefix()));

        separator.setVisible(!filters.isEmpty() || !sorts.isEmpty());
    }

    public void toggleVisibility() {
        queryBlock.toggleVisibility();
        syncExpanded();
    }

    private void syncExpanded() {
        boolean open = queryBlock.isVisible();
        toggleIcon.setText(open ? "▾" : "▸");
        getElement().setAttribute("aria-expanded", String.valueOf(open));
    }

    private String buildStatusText(List<String> items, I18nKey noneKey, I18nKey prefixKey) {
        return items.isEmpty() ? i18n.get(noneKey) : i18n.get(prefixKey) + " " + String.join(", ", items);
    }

    private BiFunction<I18nKey, Direction, String> getSortDescriptionFunction() {
        return (i18nKey, direction) -> {
            String label          = i18n.get(i18nKey);
            String directionLabel = switch (direction) {
                case Direction.ASC  -> i18n.get(labels.sortAsc());
                case Direction.DESC -> i18n.get(labels.sortDesc());
            };
            return label + " (" + directionLabel + ")";
        };
    }

    private static Span span(String cssClass) {
        Span s = new Span();
        s.addClassName(cssClass);
        return s;
    }

    private static Span spanWithText(String text, String cssClass) {
        Span s = span(cssClass);
        s.setText(text);
        return s;
    }
}
