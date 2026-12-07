package org.ost.mcp.config;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Checks the pass switch, the defaults and the three derived addresses of {@link McpAuthProperties}. */
class McpAuthPropertiesTest {

    @Test
    void unsetIssuer_acceptsNoPasses() {
        assertThat(new McpAuthProperties(null, null).acceptsPasses()).isFalse();
        assertThat(new McpAuthProperties(" ", null).acceptsPasses()).isFalse();
    }

    @Test
    void setIssuer_acceptsPasses() {
        assertThat(new McpAuthProperties("https://example.test", null).acceptsPasses()).isTrue();
    }

    @Test
    void internalBaseUrl_defaultsToTheIssuer() {
        assertThat(new McpAuthProperties("https://example.test", null).internalBaseUrl()).isEqualTo("https://example.test");
        assertThat(new McpAuthProperties("https://example.test", "").internalBaseUrl()).isEqualTo("https://example.test");
    }

    @Test
    void derivedAddresses_followTheIssuerAndTheInternalBaseUrl() {
        McpAuthProperties properties = new McpAuthProperties("https://example.test", "http://localhost:9000");

        assertThat(properties.resourceUri()).isEqualTo("https://example.test/mcp");
        assertThat(properties.resourceMetadataUri()).isEqualTo("https://example.test/.well-known/oauth-protected-resource/mcp");
        assertThat(properties.jwkSetUri()).isEqualTo("http://localhost:9000/oauth2/jwks");
    }

    @Test
    void trailingSlashes_areDroppedFromTheDerivedAddresses() {
        McpAuthProperties properties = new McpAuthProperties("https://example.test/", null);

        assertThat(properties.resourceUri()).isEqualTo("https://example.test/mcp");
        assertThat(properties.jwkSetUri()).isEqualTo("https://example.test/oauth2/jwks");
    }
}
