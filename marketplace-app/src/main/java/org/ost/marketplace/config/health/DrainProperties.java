package org.ost.marketplace.config.health;

import lombok.NonNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** The file whose presence marks this instance as draining; an empty path means it never drains. */
@ConfigurationProperties(prefix = "marketplace.drain")
public record DrainProperties(@NonNull @DefaultValue("") String markerFile) {
}
