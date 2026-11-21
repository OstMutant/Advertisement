package org.ost.user.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Registration settings under marketplace.registration; an empty bootstrapAdminEmail makes the first registered account the administrator, a set one makes only that address the administrator; maxPerHour caps successful registrations per client address per hour. */
@ConfigurationProperties(prefix = "marketplace.registration")
public record RegistrationProperties(
        @DefaultValue("")   String bootstrapAdminEmail,
        @DefaultValue("10") int    maxPerHour
) {}
