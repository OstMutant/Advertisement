package org.ost.marketplace.ui.core;

/** Structural one-time setup of a prototype UI component, run before configure(). */
public interface Initialization<T> {
    T init();
}
