package org.ost.restapi.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;

import java.util.List;

/**
 * Binds the {@code marketplace.auth.*} keys the REST API reads: passes are accepted only when {@code issuer} is set;
 * an unset {@code internal-base-url} (where the signing keys are fetched) is the issuer, and unset {@code audiences}
 * are the issuer's {@code /api} and {@code /mcp} addresses.
 */
@ConfigurationProperties(prefix = "marketplace.auth")
public record RestApiAuthProperties(String issuer, String internalBaseUrl, List<String> audiences) {

    public RestApiAuthProperties {
        if (!StringUtils.hasText(internalBaseUrl)) {
            internalBaseUrl = issuer;
        }
        if (audiences == null || audiences.isEmpty()) {
            audiences = StringUtils.hasText(issuer) ? List.of(issuer + "/api", issuer + "/mcp") : List.of();
        }
    }

    public boolean acceptsPasses() {
        return StringUtils.hasText(issuer);
    }
}
