package org.ost.marketplace.ui.views.components.fields;

import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.Shortcuts;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.icon.Icon;
import com.vaadin.flow.component.icon.VaadinIcon;
import lombok.NonNull;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;

/** 1-5 star rating selector, a radio group: each star is a radio with its own name, the arrow keys move and select, Space selects. */
public class StarRatingField extends Div {

    private static final int STAR_COUNT = 5;

    private final List<Div>  stars = new ArrayList<>();
    private final List<Icon> icons = new ArrayList<>();
    private Integer value;

    public StarRatingField(@NonNull String groupLabel, @NonNull IntFunction<String> starLabel) {
        addClassName("star-rating-field");
        getElement().setAttribute("role", "radiogroup");
        getElement().setAttribute("aria-label", groupLabel);
        for (int n = 1; n <= STAR_COUNT; n++) {
            int rating = n;
            Icon icon = new Icon(VaadinIcon.STAR_O);
            icon.addClassName("star-rating-field-star");
            Div star = new Div(icon);
            star.addClassName("star-rating-field-radio");
            star.getElement().setAttribute("role", "radio");
            star.getElement().setAttribute("aria-label", starLabel.apply(rating));
            star.addClickListener(_ -> setValue(rating));
            icons.add(icon);
            stars.add(star);
            add(star);
        }
        Shortcuts.addShortcutListener(this, () -> move(1), Key.ARROW_RIGHT).listenOn(this);
        Shortcuts.addShortcutListener(this, () -> move(1), Key.ARROW_DOWN).listenOn(this);
        Shortcuts.addShortcutListener(this, () -> move(-1), Key.ARROW_LEFT).listenOn(this);
        Shortcuts.addShortcutListener(this, () -> move(-1), Key.ARROW_UP).listenOn(this);
        Shortcuts.addShortcutListener(this, () -> setValue(focusedRating()), Key.SPACE).listenOn(this);
        render();
    }

    public Integer getValue() {
        return value;
    }

    public void setValue(Integer value) {
        this.value = value;
        render();
    }

    private int focusedRating() {
        return value != null ? value : 1;
    }

    /** Star selected by an arrow key step; with no rating the first step lands on star 1 (forward) or star 5 (backward). */
    static int nextRating(Integer value, int step) {
        int from = value != null ? value : (step > 0 ? 0 : STAR_COUNT + 1);
        return Math.floorMod(from - 1 + step, STAR_COUNT) + 1;
    }

    private void move(int step) {
        int target = nextRating(value, step);
        setValue(target);
        stars.get(target - 1).getElement().callJsFunction("focus");
    }

    private void render() {
        for (int i = 0; i < STAR_COUNT; i++) {
            int rating = i + 1;
            icons.get(i).setIcon(value != null && rating <= value ? VaadinIcon.STAR : VaadinIcon.STAR_O);
            Div star = stars.get(i);
            star.getElement().setAttribute("aria-checked", String.valueOf(value != null && rating == value));
            star.getElement().setAttribute("tabindex", rating == focusedRating() ? "0" : "-1");
        }
    }
}
