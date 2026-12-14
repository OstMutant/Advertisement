package org.ost.auth.server.token;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.ost.auth.apikey.security.ApiKeyHasher;
import org.ost.auth.server.repository.RefreshTokenUseRepository;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.server.authorization.OAuth2Authorization;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2RefreshTokenAuthenticationToken;
import org.springframework.transaction.support.TransactionOperations;

import java.util.Optional;

/** Lets each refresh token be exchanged once; a second presentation revokes the whole authorization the token belonged to. */
@Slf4j
@RequiredArgsConstructor
public class RefreshTokenReuseGuard implements AuthenticationProvider {

    private final AuthenticationProvider delegate;
    private final OAuth2AuthorizationService authorizations;
    private final RefreshTokenUseRepository uses;
    private final ApiKeyHasher hasher;
    private final TransactionOperations transactions;

    @Override
    public Authentication authenticate(@NonNull Authentication authentication) {
        OAuth2RefreshTokenAuthenticationToken request = (OAuth2RefreshTokenAuthenticationToken) authentication;
        String tokenHash = hasher.hash(request.getRefreshToken());
        Optional<Authentication> result = transactions.execute(_ -> exchangeOnce(request, tokenHash));
        return result.orElseThrow(() -> new OAuth2AuthenticationException(OAuth2ErrorCodes.INVALID_GRANT));
    }

    @Override
    public boolean supports(@NonNull Class<?> authentication) {
        return OAuth2RefreshTokenAuthenticationToken.class.isAssignableFrom(authentication);
    }

    private Optional<Authentication> exchangeOnce(OAuth2RefreshTokenAuthenticationToken request, String tokenHash) {
        OAuth2Authorization authorization = authorizations.findByToken(request.getRefreshToken(), OAuth2TokenType.REFRESH_TOKEN);
        if (authorization == null) {
            return revokeIfUsedBefore(tokenHash) ? Optional.empty() : Optional.of(delegate.authenticate(request));
        }
        if (!uses.claim(tokenHash, authorization.getId())) {
            revoke(authorization);
            return Optional.empty();
        }
        return Optional.of(delegate.authenticate(request));
    }

    private boolean revokeIfUsedBefore(String tokenHash) {
        Optional<String> usedAuthorizationId = uses.findAuthorizationId(tokenHash);
        usedAuthorizationId.map(authorizations::findById).ifPresent(this::revoke);
        return usedAuthorizationId.isPresent();
    }

    private void revoke(OAuth2Authorization authorization) {
        authorizations.remove(authorization);
        log.warn("Refresh token reuse detected; authorization {} of client {} was revoked", authorization.getId(), authorization.getRegisteredClientId());
    }
}
