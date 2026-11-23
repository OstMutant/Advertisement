package org.ost.marketplace.ui.views.services;

import org.ost.marketplace.services.i18n.InstantFormatter;
import org.ost.marketplace.ui.query.utils.TimeZoneUtil;
import org.springframework.stereotype.Service;

import java.time.Instant;

/** InstantFormatter implementation that delegates to TimeZoneUtil.formatInstantHuman. */
@Service
public class VaadinInstantFormatter implements InstantFormatter {

    @Override
    public String formatInstantHuman(Instant instant) {
        return TimeZoneUtil.formatInstantHuman(instant);
    }

}
