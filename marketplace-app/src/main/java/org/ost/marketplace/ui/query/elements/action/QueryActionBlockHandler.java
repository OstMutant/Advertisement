package org.ost.marketplace.ui.query.elements.action;


/** Callback that updates the apply button's dirty highlight. */
@FunctionalInterface
public interface QueryActionBlockHandler {

    void updateDirtyState(boolean dirty);
}
