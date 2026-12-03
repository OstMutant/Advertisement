package org.ost.restapi.config;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.ost.orchestrator.services.ActorIdentityService;
import org.ost.orchestrator.spi.CredentialScopeHook;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.authentication.preauth.PreAuthenticatedAuthenticationToken;

import java.util.ArrayList;
import java.util.List;

/** Turns a validated pass into the local account its issuer and subject name, with the pass's scopes and the delegated-pass marker; a pass that names no live account fails the request. */
@RequiredArgsConstructor
public class JwtActorAuthenticationConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    private final JwtGrantedAuthoritiesConverter scopeAuthorities = new JwtGrantedAuthoritiesConverter();
    private final ActorIdentityService actorIdentityService;

    @Override
    public AbstractAuthenticationToken convert(@NonNull Jwt jwt) {
        Long actorId = actorIdentityService.findActorId(jwt.getClaimAsString("iss"), jwt.getSubject())
                .orElseThrow(() -> new InvalidBearerTokenException("The pass names no account"));
        List<GrantedAuthority> authorities = new ArrayList<>(scopeAuthorities.convert(jwt));
        authorities.add(new SimpleGrantedAuthority(CredentialScopeHook.DELEGATED_PASS_AUTHORITY));
        return new PreAuthenticatedAuthenticationToken(actorId, jwt, authorities);
    }
}
