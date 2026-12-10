package org.ost.platform.core;

import lombok.experimental.UtilityClass;

/** The property that switches the database counters of the limits on. */
@UtilityClass
public class RateLimitSwitch {

    public static final String SHARED_PROPERTY = "marketplace.rate-limit.shared";
}
