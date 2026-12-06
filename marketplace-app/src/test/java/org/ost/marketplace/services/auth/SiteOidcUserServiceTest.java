package org.ost.marketplace.services.auth;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ost.orchestrator.services.ActorIdentityService;
import org.ost.orchestrator.services.ActorLookupService;
import org.ost.platform.user.dto.UserDto;
import org.ost.platform.user.model.Role;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

/** Tests that the signed-in (issuer, subject) becomes the local actor id with the account's role, and that an unknown subject or an inactive account fails the sign-in. */
@ExtendWith(MockitoExtension.class)
class SiteOidcUserServiceTest {

    private static final String ISSUER = "https://id.example.com";
    private static final String SUBJECT = "subject-42";

    @Mock
    private ActorIdentityService identities;

    @Mock
    private ActorLookupService actors;

    private static OidcUserRequest signInOf(String subject) {
        ClientRegistration registration = ClientRegistration.withRegistrationId("site")
                .clientId("marketplace-site")
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("https://id.example.com/login/oauth2/code/site")
                .authorizationUri(ISSUER + "/oauth2/authorize")
                .tokenUri(ISSUER + "/oauth2/token")
                .userNameAttributeName("sub")
                .build();
        Instant now = Instant.now();
        OAuth2AccessToken accessToken = new OAuth2AccessToken(
                OAuth2AccessToken.TokenType.BEARER, "access", now, now.plusSeconds(60));
        OidcIdToken idToken = OidcIdToken.withTokenValue("id")
                .issuer(ISSUER).subject(subject).issuedAt(now).expiresAt(now.plusSeconds(60)).build();
        return new OidcUserRequest(registration, accessToken, idToken);
    }

    private static UserDto account(Role role) {
        return new UserDto(7L, "Name", "user@example.com", role, null, null, 1L);
    }

    @Test
    void knownSubjectIsNamedByTheActorIdAndHoldsTheRoleOfTheAccount() {
        when(identities.findActorId(ISSUER, SUBJECT)).thenReturn(Optional.of(7L));
        when(actors.findActiveById(7L)).thenReturn(Optional.of(account(Role.MODERATOR)));

        OidcUser user = new SiteOidcUserService(identities, actors).loadUser(signInOf(SUBJECT));

        assertThat(user.getName()).isEqualTo("7");
        assertThat(user.getSubject()).isEqualTo(SUBJECT);
        assertThat(user.getAuthorities()).extracting(GrantedAuthority::getAuthority).containsExactly("ROLE_MODERATOR");
    }

    @Test
    void unknownSubjectFailsTheSignIn() {
        when(identities.findActorId(ISSUER, SUBJECT)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> new SiteOidcUserService(identities, actors).loadUser(signInOf(SUBJECT)))
                .isInstanceOf(OAuth2AuthenticationException.class)
                .extracting(error -> ((OAuth2AuthenticationException) error).getError().getErrorCode())
                .isEqualTo("unknown_account");
    }

    @Test
    void inactiveAccountFailsTheSignIn() {
        when(identities.findActorId(ISSUER, SUBJECT)).thenReturn(Optional.of(7L));
        when(actors.findActiveById(7L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> new SiteOidcUserService(identities, actors).loadUser(signInOf(SUBJECT)))
                .isInstanceOf(OAuth2AuthenticationException.class);
    }
}
