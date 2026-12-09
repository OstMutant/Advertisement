package org.ost.restapi.config;

import org.ost.platform.core.AuthServerAddresses;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.List;

/** Binds the {@code marketplace.auth.*} keys the REST API reads; an unset {@code internal-base-url}, {@code jwk-set-uri} and {@code audiences} take values derived from {@code issuer}. */
@ConfigurationProperties(prefix = "marketplace.auth")
public record RestApiAuthProperties(String issuer, String internalBaseUrl, List<String> audiences, String jwkSetUri) {

    public RestApiAuthProperties {
        if (!StringUtils.hasText(internalBaseUrl)) {
            internalBaseUrl = issuer;
        }
        if (!StringUtils.hasText(jwkSetUri) && StringUtils.hasText(internalBaseUrl)) {
            jwkSetUri = UriComponentsBuilder.fromUriString(internalBaseUrl).path(AuthServerAddresses.JWKS).toUriString();
        }
        if (audiences == null || audiences.isEmpty()) {
            audiences = StringUtils.hasText(issuer) ? defaultAudiences(issuer) : List.of();
        }
    }

    public boolean acceptsPasses() {
        return StringUtils.hasText(issuer);
    }

    private static List<String> defaultAudiences(String issuer) {
        String base = StringUtils.trimTrailingCharacter(issuer, '/');
        return List.of(base + "/api", base + AuthServerAddresses.MCP_RESOURCE);
    }
}
