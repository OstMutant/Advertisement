package org.ost.marketplace.ui.views.components.overlay;

import org.ost.marketplace.ui.dto.EditDto;
import org.ost.marketplace.ui.views.components.buttons.UiPrimaryButton;

/** Form-mode handler; wireSaveGuard disables the save button on click before running the save. */
public abstract class AbstractFormOverlayModeHandler<D extends EditDto> implements OverlayModeHandler {

    protected OverlayFormBinder<D> binder;

    public boolean hasChanges() {
        return binder != null && binder.hasChanges();
    }

    public abstract boolean save();
    public abstract void afterSave(boolean success);
    public abstract void discardChanges();

    protected static void wireSaveGuard(UiPrimaryButton saveBtn, Runnable onSave) {
        saveBtn.addClickListener(_ -> {
            saveBtn.setEnabled(false);
            onSave.run();
        });
    }
}
