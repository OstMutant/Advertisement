package org.ost.marketplace.config.health;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.Path;

/** Health component "drain": out of service while the marker file exists, so traffic can be moved away before a stop. */
@Component
@RequiredArgsConstructor
@EnableConfigurationProperties(DrainProperties.class)
public class DrainHealthIndicator implements HealthIndicator {

    private final DrainProperties properties;

    @Override
    public Health health() {
        boolean draining = !properties.markerFile().isBlank() && Files.exists(Path.of(properties.markerFile()));
        return draining ? Health.outOfService().build() : Health.up().build();
    }
}
