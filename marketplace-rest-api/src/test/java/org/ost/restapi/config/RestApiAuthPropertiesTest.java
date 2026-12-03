package org.ost.restapi.config;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Defaults of {@link RestApiAuthProperties} and when passes are accepted. */
class RestApiAuthPropertiesTest {

    private static final String ISSUER = "https://issuer.example.test";

    @Test
    void unsetOrBlankIssuer_acceptsNoPasses() {
        assertThat(new RestApiAuthProperties(null, null, null, null).acceptsPasses()).isFalse();
        assertThat(new RestApiAuthProperties(" ", "http://localhost:1", List.of("a"), null).acceptsPasses()).isFalse();
    }

    @Test
    void issuerAlone_givesTheKeyAddressAndBothAudiences() {
        RestApiAuthProperties properties = new RestApiAuthProperties(ISSUER, null, null, null);

        assertThat(properties.acceptsPasses()).isTrue();
        assertThat(properties.internalBaseUrl()).isEqualTo(ISSUER);
        assertThat(properties.jwkSetUri()).isEqualTo(ISSUER + "/oauth2/jwks");
        assertThat(properties.audiences()).containsExactly(ISSUER + "/api", ISSUER + "/mcp");
    }

    @Test
    void explicitValues_areKept() {
        RestApiAuthProperties properties = new RestApiAuthProperties(ISSUER, "http://localhost:8080", List.of("only"), "http://localhost:9000/keys");

        assertThat(properties.internalBaseUrl()).isEqualTo("http://localhost:8080");
        assertThat(properties.audiences()).containsExactly("only");
        assertThat(properties.jwkSetUri()).isEqualTo("http://localhost:9000/keys");
    }

    @Test
    void unsetKeyAddress_isUnderTheInternalBaseAddress() {
        assertThat(new RestApiAuthProperties(ISSUER, "http://localhost:8080/", null, null).jwkSetUri())
                .isEqualTo("http://localhost:8080/oauth2/jwks");
    }

    @Test
    void issuerWithATrailingSlash_isKept_andTheDefaultAudiencesDoNotDoubleIt() {
        RestApiAuthProperties properties = new RestApiAuthProperties(ISSUER + "/", null, null, null);

        assertThat(properties.issuer()).isEqualTo(ISSUER + "/");
        assertThat(properties.audiences()).containsExactly(ISSUER + "/api", ISSUER + "/mcp");
    }
}
