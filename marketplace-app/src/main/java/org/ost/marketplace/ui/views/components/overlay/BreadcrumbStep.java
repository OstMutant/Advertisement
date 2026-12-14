package org.ost.marketplace.ui.views.components.overlay;

/** One breadcrumb segment: an already-resolved label and the action that navigates back to it. */
public record BreadcrumbStep(String label, Runnable onClick) {}
