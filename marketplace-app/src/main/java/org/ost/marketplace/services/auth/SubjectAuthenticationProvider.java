package org.ost.marketplace.services.auth;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.ost.orchestrator.services.ActorIdentityService;
import org.ost.platform.core.TooManyAttemptsException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.authority.FactorGrantedAuthority;
import org.springframework.security.web.authentication.WebAuthenticationDetails;

import java.util.List;
import java.util.Optional;

/** Checks a password with the user module and signs the person in under their stable subject, holding only the password factor (its time is the ID token's auth_time) and no role, so that name becomes the {@code sub} of every pass. */
@RequiredArgsConstructor
public class SubjectAuthenticationProvider implements AuthenticationProvider {

    private static final String UNKNOWN_ADDRESS = "unknown";

    private final AuthenticationManager passwordCheck;
    private final ActorIdentityService identities;
    private final LoginAttemptLimiter limiter;
    private final String issuer;

    @Override
    public Authentication authenticate(@NonNull Authentication authentication) {
        String key = attemptKey(authentication);
        try {
            limiter.checkAllowed(key);
        } catch (TooManyAttemptsException e) {
            throw new LockedException(e.getMessage(), e);
        }
        try {
            Authentication checked = passwordCheck.authenticate(
                    new UsernamePasswordAuthenticationToken(authentication.getName(), authentication.getCredentials()));
            limiter.clear(key);
            UsernamePasswordAuthenticationToken signedIn = UsernamePasswordAuthenticationToken.authenticated(
                    identities.subjectFor(issuer, Long.valueOf(checked.getName())), null,
                    List.of(FactorGrantedAuthority.fromAuthority(FactorGrantedAuthority.PASSWORD_AUTHORITY)));
            signedIn.setDetails(authentication.getDetails());
            return signedIn;
        } catch (AuthenticationException e) {
            limiter.recordFailure(key);
            throw e;
        }
    }

    @Override
    public boolean supports(@NonNull Class<?> authentication) {
        return UsernamePasswordAuthenticationToken.class.isAssignableFrom(authentication);
    }

    private String attemptKey(Authentication authentication) {
        String remoteAddress = Optional.ofNullable(authentication.getDetails())
                .map(WebAuthenticationDetails.class::cast)
                .map(WebAuthenticationDetails::getRemoteAddress)
                .orElse(UNKNOWN_ADDRESS);
        return limiter.key(remoteAddress, authentication.getName());
    }
}
