package org.ost.marketplace.services.i18n;

import java.time.Instant;

/** Formats an Instant as human-readable text for display. */
public interface InstantFormatter {
    String formatInstantHuman(Instant instant);
}
