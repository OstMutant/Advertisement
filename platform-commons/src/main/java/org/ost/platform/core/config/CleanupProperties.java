package org.ost.platform.core.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Settings for the scheduled cleanup job under app.cleanup; defaults keep 90 days and run daily at 02:00 Europe/Kyiv. */
@ConfigurationProperties(prefix = "app.cleanup")
public record CleanupProperties(
        @DefaultValue("90")             int    retentionDays,
        @DefaultValue("0 0 2 * * *")    String cronExpression,
        @DefaultValue("Europe/Kyiv")    String timezone
) {}
