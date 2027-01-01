package org.ost.marketplace.ui.views.utils;

import com.vaadin.flow.component.Component;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.NonNull;

/** Keeps Tab focus inside a modal element: Tab on its last tabbable element goes to the first, Shift+Tab on the first goes to the last. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class FocusTrapUtil {

    private static final String FOCUSABLE_SELECTOR =
            "input, textarea, select, button, a[href], iframe, video[controls], [tabindex]:not([tabindex='-1'])";

    public static void install(@NonNull Component root) {
        root.getElement().executeJs(
                "var root = this, sel = $0;" +
                "root.__focusTrap = function(e) {" +
                "  if (e.key !== 'Tab') return;" +
                "  var f = Array.from(root.querySelectorAll(sel)).filter(function(x) { return x.offsetParent !== null; });" +
                "  if (!f.length) return;" +
                "  var first = f[0], last = f[f.length - 1], a = document.activeElement;" +
                "  if (e.shiftKey && a === first) { e.preventDefault(); last.focus(); }" +
                "  else if (!e.shiftKey && a === last) { e.preventDefault(); first.focus(); }" +
                "};" +
                "root.addEventListener('keydown', root.__focusTrap);",
                FOCUSABLE_SELECTOR);
    }

    public static void remove(@NonNull Component root) {
        root.getElement().executeJs(
                "if (this.__focusTrap) { this.removeEventListener('keydown', this.__focusTrap); this.__focusTrap = null; }");
    }
}
