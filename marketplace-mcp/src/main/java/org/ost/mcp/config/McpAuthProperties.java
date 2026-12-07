package org.ost.mcp.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Binds the {@code marketplace.auth.*} keys {@code /mcp} reads: passes are accepted only when {@code issuer} is set;
 * an unset {@code internal-base-url} is the issuer, and the signing keys are fetched from {@code /oauth2/jwks} under it.
 */
@ConfigurationProperties(prefix = "marketplace.auth")
public record McpAuthProperties(String issuer, String internalBaseUrl) {

    private static final String RESOURCE_PATH = "/mcp";
    private static final String KEY_SET_PATH = "/oauth2/jwks";

    public McpAuthProperties {
        if (!StringUtils.hasText(internalBaseUrl)) {
            internalBaseUrl = issuer;
        }
    }

    public boolean acceptsPasses() {
        return StringUtils.hasText(issuer);
    }

    /** The address of {@code /mcp} under the issuer, the one audience a pass must name. */
    public String resourceUri() {
        return StringUtils.trimTrailingCharacter(issuer, '/') + RESOURCE_PATH;
    }

    /** The address of the document that describes {@code /mcp} as a protected resource. */
    public String resourceMetadataUri() {
        return StringUtils.trimTrailingCharacter(issuer, '/') + McpSecurityConfig.METADATA_PATH;
    }

    /** The address the signing keys are fetched from. */
    public String jwkSetUri() {
        return UriComponentsBuilder.fromUriString(internalBaseUrl).path(KEY_SET_PATH).toUriString();
    }
}
