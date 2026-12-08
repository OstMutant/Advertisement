package org.ost.auth.server.resource;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.ost.auth.server.config.AuthServerProperties;
import org.ost.platform.core.AuthServerAddresses;
import org.springframework.core.convert.support.DefaultConversionService;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/** The resource indicators a pass may be issued for: the configured audiences, with the {@code /mcp} address as the default. */
@RequiredArgsConstructor
public class AllowedResources {

    public static final String RESOURCE_PARAMETER = "resource";
    public static final String INVALID_TARGET = "invalid_target";

    private final AuthServerProperties properties;

    /** Returns the single requested resource, empty when none was sent; throws when several or a foreign one was sent. */
    public Optional<String> resolve(Object parameter) {
        List<String> values = Optional.ofNullable(DefaultConversionService.getSharedInstance().convert(parameter, String[].class))
                .map(Arrays::asList)
                .orElse(List.of());
        if (values.size() > 1) {
            throw new InvalidResourceException("Exactly one resource may be requested");
        }
        values.forEach(this::requireAllowed);
        return values.stream().findFirst();
    }

    public String defaultAudience() {
        return properties.issuer() + AuthServerAddresses.MCP_RESOURCE;
    }

    private void requireAllowed(@NonNull String resource) {
        if (!properties.audiences().contains(resource)) {
            throw new InvalidResourceException("The requested resource is not served by this server");
        }
    }
}
