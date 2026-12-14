package org.ost.mcp.config;

import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.jwk.source.JWKSourceBuilder;
import com.nimbusds.jose.jwk.source.RateLimitReachedException;
import com.nimbusds.jose.proc.SecurityContext;
import com.nimbusds.jose.util.DefaultResourceRetriever;
import com.nimbusds.jose.util.health.HealthStatus;
import lombok.NonNull;
import lombok.experimental.UtilityClass;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.util.StringUtils;

import java.net.MalformedURLException;
import java.net.URI;
import java.net.URL;
import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/** Builds the decoder of signed passes for {@code /mcp}, a deliberate copy of the REST adapter's rules (RS256 under a key fetched lazily at a limited rate, the issuer, the {@code /mcp} audience, a required expiry and subject, no key-bound pass) because this module may depend on no project module. */
@UtilityClass
public class McpPassDecoderFactory {

    private static final String CONFIRMATION_CLAIM = "cnf";
    private static final Duration KEY_FETCH_TIMEOUT = Duration.ofSeconds(2);
    private static final Duration KEY_FETCH_INTERVAL = Duration.ofMillis(JWKSourceBuilder.DEFAULT_RATE_LIMIT_MIN_INTERVAL);

    public JwtDecoder create(@NonNull McpAuthProperties properties) {
        return create(properties, KEY_FETCH_INTERVAL);
    }

    public JwtDecoder create(@NonNull McpAuthProperties properties, @NonNull Duration keyFetchInterval) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSource(keySource(properties.jwkSetUri(), keyFetchInterval))
                .jwsAlgorithm(SignatureAlgorithm.RS256)
                .build();
        JwtTimestampValidator timestamps = new JwtTimestampValidator();
        timestamps.setAllowEmptyExpiryClaim(false);
        OAuth2TokenValidator<Jwt> audience = new JwtClaimValidator<Collection<String>>(JwtClaimNames.AUD,
                values -> values != null && values.contains(properties.resourceUri()));
        OAuth2TokenValidator<Jwt> subject = new JwtClaimValidator<String>(JwtClaimNames.SUB, StringUtils::hasText);
        List<OAuth2TokenValidator<Jwt>> validators = List.of(
                timestamps, new JwtIssuerValidator(properties.issuer()), audience, subject, McpPassDecoderFactory::refuseKeyBound);
        decoder.setJwtValidator(JwtValidators.createDefaultWithValidators(validators));
        return decoder;
    }

    // At most two fetches per interval, so passes naming unknown key ids cannot flood the key address.
    private JWKSource<SecurityContext> keySource(String address, Duration fetchInterval) {
        AtomicBoolean lastFetchSucceeded = new AtomicBoolean();
        JWKSource<SecurityContext> limited = JWKSourceBuilder.<SecurityContext>create(url(address), boundedRetriever())
                .refreshAheadCache(false)
                .rateLimited(fetchInterval.toMillis())
                .healthReporting(report -> lastFetchSucceeded.set(report.getHealthStatus() == HealthStatus.HEALTHY))
                .build();
        return (selector, context) -> {
            try {
                return limited.get(selector, context);
            } catch (RateLimitReachedException ex) {
                // After a good fetch an unknown key id is a bad pass; after a failed one the pass cannot be checked.
                if (lastFetchSucceeded.get()) {
                    return List.of();
                }
                throw ex;
            }
        };
    }

    private URL url(String address) {
        try {
            return URI.create(address).toURL();
        } catch (MalformedURLException ex) {
            throw new IllegalArgumentException("Not a key address: " + address, ex);
        }
    }

    // Builds a retriever whose connect and read time out after two seconds, so a hanging key address cannot hold a request thread.
    private DefaultResourceRetriever boundedRetriever() {
        int timeout = Math.toIntExact(KEY_FETCH_TIMEOUT.toMillis());
        return new DefaultResourceRetriever(timeout, timeout, JWKSourceBuilder.DEFAULT_HTTP_SIZE_LIMIT);
    }

    // Refuses a pass that carries a key-bound claim, as a plain bearer request cannot prove the key.
    private OAuth2TokenValidatorResult refuseKeyBound(Jwt jwt) {
        return jwt.hasClaim(CONFIRMATION_CLAIM)
                ? OAuth2TokenValidatorResult.failure(new OAuth2Error(OAuth2ErrorCodes.INVALID_TOKEN, "Key-bound passes are not accepted", null))
                : OAuth2TokenValidatorResult.success();
    }
}
