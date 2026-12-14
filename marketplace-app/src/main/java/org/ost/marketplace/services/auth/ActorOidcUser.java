package org.ost.marketplace.services.auth;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Delegate;
import org.springframework.security.core.AuthenticatedPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;

import java.io.Serial;
import java.io.Serializable;

/** A person signed in to the site through the sign-in server, named by the local actor id like every other site principal. */
@RequiredArgsConstructor
public class ActorOidcUser implements OidcUser, Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Delegate(types = OidcUser.class, excludes = AuthenticatedPrincipal.class)
    @NonNull private final OidcUser user;
    @NonNull private final Long actorId;

    @Override
    public String getName() {
        return actorId.toString();
    }
}
