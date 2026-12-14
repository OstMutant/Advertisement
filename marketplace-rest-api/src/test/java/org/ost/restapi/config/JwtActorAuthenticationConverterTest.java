package org.ost.restapi.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ost.orchestrator.services.ActorIdentityService;
import org.ost.orchestrator.spi.CredentialScopeHook;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

/** {@link JwtActorAuthenticationConverter} names the local account and marks the request as a delegated pass. */
@ExtendWith(MockitoExtension.class)
class JwtActorAuthenticationConverterTest {

    private static final String ISSUER = "https://issuer.example.test";

    @Mock private ActorIdentityService actorIdentityService;
    @InjectMocks private JwtActorAuthenticationConverter converter;

    @Test
    void knownSubject_authenticatesTheActorWithScopesAndTheMarker() {
        when(actorIdentityService.findActorId(ISSUER, "subject-1")).thenReturn(Optional.of(42L));

        Authentication result = converter.convert(pass("openid marketplace.own"));

        assertThat(result.isAuthenticated()).isTrue();
        assertThat(result.getName()).isEqualTo("42");
        assertThat(result.getAuthorities()).extracting(GrantedAuthority::getAuthority)
                .containsExactlyInAnyOrder("SCOPE_openid", "SCOPE_marketplace.own", CredentialScopeHook.DELEGATED_PASS_AUTHORITY);
    }

    @Test
    void unknownSubject_isAnInvalidBearerToken() {
        when(actorIdentityService.findActorId(ISSUER, "subject-1")).thenReturn(Optional.empty());
        Jwt pass = pass("marketplace.own");

        assertThatThrownBy(() -> converter.convert(pass)).isInstanceOf(InvalidBearerTokenException.class);
    }

    private static Jwt pass(String scope) {
        return Jwt.withTokenValue("token").header("alg", "RS256")
                .claim("iss", ISSUER).subject("subject-1").claim("scope", scope).build();
    }
}
