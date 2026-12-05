package org.ost.integrationtests.level1.auth;

import org.junit.jupiter.api.Test;
import org.ost.auth.server.config.AuthServerProperties;
import org.ost.integrationtests.support.AuthServerTestFixtures;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Pure unit test for {@link AuthServerProperties}: no Spring context, no database. */
class AuthServerPropertiesTest {

    @Test
    void defaults_fillBaseUrlTtlsAndAudiences_fromIssuer() {
        AuthServerProperties properties = new AuthServerProperties(
                "https://id.example.com/", null, AuthServerTestFixtures.generateSigningKey(), "kid-1", null, null, null);

        assertThat(properties.issuer()).isEqualTo("https://id.example.com");
        assertThat(properties.internalBaseUrl()).isEqualTo("https://id.example.com");
        assertThat(properties.accessTokenTtl()).isEqualTo(Duration.ofMinutes(15));
        assertThat(properties.refreshTokenTtl()).isEqualTo(Duration.ofDays(30));
        assertThat(properties.audiences()).containsExactly("https://id.example.com/api", "https://id.example.com/mcp");
    }

    @Test
    void explicitValues_areKept() {
        AuthServerProperties properties = new AuthServerProperties(
                "https://id.example.com", "http://localhost:8080", AuthServerTestFixtures.generateSigningKey(), "kid-1",
                Duration.ofMinutes(5), Duration.ofDays(1), List.of("https://id.example.com/mcp"));

        assertThat(properties.internalBaseUrl()).isEqualTo("http://localhost:8080");
        assertThat(properties.accessTokenTtl()).isEqualTo(Duration.ofMinutes(5));
        assertThat(properties.refreshTokenTtl()).isEqualTo(Duration.ofDays(1));
        assertThat(properties.audiences()).containsExactly("https://id.example.com/mcp");
    }

    @Test
    void audiencesWithoutTheMcpAddress_throwIllegalArgumentException() {
        String key = AuthServerTestFixtures.generateSigningKey();

        assertThatThrownBy(() -> new AuthServerProperties(
                "https://id.example.com", null, key, "kid-1", null, null, List.of("https://id.example.com/api")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void blankRequiredValues_throwIllegalArgumentException() {
        String key = AuthServerTestFixtures.generateSigningKey();

        assertThatThrownBy(() -> new AuthServerProperties(" ", null, key, "kid-1", null, null, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AuthServerProperties("https://id.example.com", null, " ", "kid-1", null, null, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AuthServerProperties("https://id.example.com", null, key, " ", null, null, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void privateKey_ofGeneratedKey_hasRsa2048Modulus() {
        AuthServerProperties properties = new AuthServerProperties(
                "https://id.example.com", null, AuthServerTestFixtures.generateSigningKey(), "kid-1", null, null, null);

        assertThat(properties.privateKey().getModulus().bitLength()).isEqualTo(2048);
    }

    @Test
    void privateKey_notBase64Pkcs8_throwsIllegalStateException() {
        AuthServerProperties properties = new AuthServerProperties(
                "https://id.example.com", null, "not-base64-key", "kid-1", null, null, null);

        assertThatThrownBy(properties::privateKey).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void publicKey_matchesPrivateKey() {
        AuthServerProperties properties = AuthServerTestFixtures.properties();

        assertThat(properties.publicKey().getModulus()).isEqualTo(properties.privateKey().getModulus());
        assertThat(properties.publicKey().getPublicExponent()).isEqualTo(properties.privateKey().getPublicExponent());
    }
}
