package org.ost.auth.server.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Limits per client address on what a caller can make the sign-in server do without signing in, under marketplace.auth.limits. */
@ConfigurationProperties(prefix = "marketplace.auth.limits")
public record AuthLimitProperties(
        @DefaultValue("20") int registrationsPerHour,
        @DefaultValue("60") int urlClientFetchesPerMinute
) {
}
