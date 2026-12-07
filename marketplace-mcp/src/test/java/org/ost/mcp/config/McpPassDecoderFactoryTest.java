package org.ost.mcp.config;

import com.nimbusds.jwt.JWTClaimsSet;
import org.junit.jupiter.api.Test;
import org.ost.mcptest.TestPassIssuer;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Checks the claim, key-binding and signature rules of the pass decoder against a locally signed pass and a loopback key address. */
class McpPassDecoderFactoryTest {

    private final TestPassIssuer issuer = TestPassIssuer.shared();
    private final JwtDecoder decoder = McpPassDecoderFactory.create(
            new McpAuthProperties(TestPassIssuer.ISSUER, issuer.internalBaseUrl()));

    @Test
    void validPass_isAccepted() throws Exception {
        Jwt jwt = decoder.decode(issuer.sign(issuer.claims().build()));

        assertThat(jwt.getSubject()).isEqualTo("42");
        assertThat(jwt.getAudience()).containsExactly(TestPassIssuer.RESOURCE);
    }

    @Test
    void expiredPass_isRefused() throws Exception {
        JWTClaimsSet claims = issuer.claims().expirationTime(Date.from(Instant.now().minus(1, ChronoUnit.HOURS))).build();

        assertRefused(issuer.sign(claims));
    }

    @Test
    void passWithoutExpiry_isRefused() throws Exception {
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer(TestPassIssuer.ISSUER).subject("42").audience(TestPassIssuer.RESOURCE).build();

        assertRefused(issuer.sign(claims));
    }

    @Test
    void foreignIssuer_isRefused() throws Exception {
        assertRefused(issuer.sign(issuer.claims().issuer("https://other.example.test").build()));
    }

    @Test
    void foreignAudience_isRefused() throws Exception {
        assertRefused(issuer.sign(issuer.claims().audience("https://passes.example.test/api").build()));
    }

    @Test
    void emptySubject_isRefused() throws Exception {
        assertRefused(issuer.sign(issuer.claims().subject("").build()));
    }

    @Test
    void keyBoundPass_isRefused() throws Exception {
        assertRefused(issuer.sign(issuer.claims().claim("cnf", Map.of("jkt", "thumbprint")).build()));
    }

    @Test
    void passSignedWithAnotherKey_isRefused() throws Exception {
        assertRefused(TestPassIssuer.sign(TestPassIssuer.newKey(), issuer.claims().build()));
    }

    @Test
    void audienceListContainingTheResource_isAccepted() throws Exception {
        JWTClaimsSet claims = issuer.claims().audience(List.of("https://passes.example.test/api", TestPassIssuer.RESOURCE)).build();

        assertThat(decoder.decode(issuer.sign(claims)).getSubject()).isEqualTo("42");
    }

    private void assertRefused(String pass) {
        assertThatThrownBy(() -> decoder.decode(pass)).isInstanceOf(JwtException.class);
    }
}
