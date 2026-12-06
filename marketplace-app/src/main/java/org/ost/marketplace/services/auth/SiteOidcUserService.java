package org.ost.marketplace.services.auth;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.ost.orchestrator.services.ActorIdentityService;
import org.ost.orchestrator.services.ActorLookupService;
import org.ost.platform.user.dto.UserDto;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.oidc.IdTokenClaimNames;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Service;

import java.util.List;

/** Maps the signed-in person's (iss, sub) to the local active account and names the principal by its actor id, with that account's role; an unknown subject or an inactive account fails the sign-in. */
@Service
@RequiredArgsConstructor
public class SiteOidcUserService extends OidcUserService {

    private static final String UNKNOWN_ACCOUNT = "unknown_account";

    private final ActorIdentityService identities;
    private final ActorLookupService actors;

    @Override
    public OidcUser loadUser(@NonNull OidcUserRequest userRequest) {
        OidcUser signedIn = super.loadUser(userRequest);
        Long actorId = identities.findActorId(signedIn.getIdToken().getIssuer().toString(), signedIn.getSubject())
                .orElseThrow(() -> unknownAccount("No account is linked to this subject"));
        UserDto account = actors.findActiveById(actorId)
                .orElseThrow(() -> unknownAccount("The account is not active"));
        DefaultOidcUser withRole = new DefaultOidcUser(
                List.of(new SimpleGrantedAuthority("ROLE_" + account.role().name())),
                signedIn.getIdToken(), signedIn.getUserInfo(), IdTokenClaimNames.SUB);
        return new ActorOidcUser(withRole, actorId);
    }

    private static OAuth2AuthenticationException unknownAccount(String description) {
        return new OAuth2AuthenticationException(new OAuth2Error(UNKNOWN_ACCOUNT, description, null));
    }
}
