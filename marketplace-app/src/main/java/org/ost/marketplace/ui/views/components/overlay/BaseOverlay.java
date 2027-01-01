package org.ost.marketplace.ui.views.components.overlay;

import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.ShortcutRegistration;
import com.vaadin.flow.component.Shortcuts;
import com.vaadin.flow.component.html.Div;
import org.ost.marketplace.ui.views.utils.FocusTrapUtil;

/** Overlay base that locks body scroll, traps Tab focus while open and closes on Esc. */
public abstract class BaseOverlay extends Div {

    private ShortcutRegistration escShortcut;
    private boolean              initialized = false;

    protected abstract void buildContent();

    protected abstract void onEsc();

    protected void ensureInitialized() {
        if (initialized) return;
        initialized = true;
        addClassName("base-overlay");
        buildContent();
    }

    private static final String VISIBLE_CLASS = "overlay--visible";

    protected void open() {
        getUI().ifPresent(ui -> ui.getPage().executeJs(
                "var el = $0;" +
                        "var y  = Math.round(window.scrollY);" +
                        "el.dataset.savedScroll       = y;" +
                        "document.body.style.position = 'fixed';" +
                        "document.body.style.top      = '-' + y + 'px';" +
                        "document.body.style.width    = '100%';" +
                        "el.__prevFocus = document.activeElement;",
                getElement()
        ));
        FocusTrapUtil.install(this);
        addClassName(VISIBLE_CLASS);
        getUI().ifPresent(ui -> escShortcut = Shortcuts.addShortcutListener(ui, this::onEsc, Key.ESCAPE));
    }

    protected void closeToList() {
        FocusTrapUtil.remove(this);
        removeClassName(VISIBLE_CLASS);
        unregisterEsc();
        getUI().ifPresent(ui -> ui.getPage().executeJs(
                "var y = parseInt($0.dataset.savedScroll || '0', 10);" +
                        "document.body.style.position = '';" +
                        "document.body.style.top      = '';" +
                        "document.body.style.width    = '';" +
                        "window.scrollTo(0, y);" +
                        "if ($0.__prevFocus) { $0.__prevFocus.focus(); $0.__prevFocus = null; }",
                getElement()
        ));
    }

    private void unregisterEsc() {
        if (escShortcut != null) {
            escShortcut.remove();
            escShortcut = null;
        }
    }

    protected void openNested() {
        addClassName(VISIBLE_CLASS);
        getUI().ifPresent(ui -> escShortcut = Shortcuts.addShortcutListener(ui, this::onEsc, Key.ESCAPE));
    }

    protected void closeNested() {
        removeClassName(VISIBLE_CLASS);
        unregisterEsc();
    }
}