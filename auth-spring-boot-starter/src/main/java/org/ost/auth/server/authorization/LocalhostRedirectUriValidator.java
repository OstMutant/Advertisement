package org.ost.auth.server.authorization;

import lombok.NonNull;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2AuthorizationCodeRequestAuthenticationContext;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2AuthorizationCodeRequestAuthenticationToken;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2AuthorizationCodeRequestAuthenticationValidator;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;

/** Lets the port of an {@code http://localhost} redirect address differ from the registered one, as the library does for a loopback IP only: a native client opens whatever port is free. Every other address is judged by the library's rule. */
public class LocalhostRedirectUriValidator implements Consumer<OAuth2AuthorizationCodeRequestAuthenticationContext> {

    private static final String SCHEME = "http";
    private static final String HOST = "localhost";

    @Override
    public void accept(@NonNull OAuth2AuthorizationCodeRequestAuthenticationContext context) {
        OAuth2AuthorizationCodeRequestAuthenticationToken request = context.getAuthentication();
        boolean registered = Optional.ofNullable(request.getRedirectUri())
                .flatMap(LocalhostRedirectUriValidator::localhostAddress)
                .filter(requested -> context.getRegisteredClient().getRedirectUris().stream()
                        .map(LocalhostRedirectUriValidator::localhostAddress)
                        .flatMap(Optional::stream)
                        .anyMatch(requested::equals))
                .isPresent();
        if (!registered) {
            OAuth2AuthorizationCodeRequestAuthenticationValidator.DEFAULT_REDIRECT_URI_VALIDATOR.accept(context);
        }
    }

    // The address without its port, or empty when it is not a plain http://localhost one (no user part, no fragment).
    private static Optional<List<String>> localhostAddress(String value) {
        try {
            URI uri = new URI(value);
            boolean plain = SCHEME.equals(uri.getScheme()) && HOST.equals(uri.getHost())
                    && uri.getRawUserInfo() == null && uri.getRawFragment() == null;
            return plain
                    ? Optional.of(List.of(uri.getRawPath(), Objects.toString(uri.getRawQuery(), "")))
                    : Optional.empty();
        } catch (URISyntaxException e) {
            return Optional.empty();
        }
    }
}
