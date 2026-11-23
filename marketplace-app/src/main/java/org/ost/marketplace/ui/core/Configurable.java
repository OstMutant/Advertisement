package org.ost.marketplace.ui.core;

/** Binds a prototype UI component to its parameters and returns the configured instance. */
public interface Configurable<T, P> {
    T configure(P params);
}
