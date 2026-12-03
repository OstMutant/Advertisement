package org.ost.restapi.config;

import lombok.NonNull;
import lombok.experimental.UtilityClass;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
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
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.time.Duration;
import java.util.Collection;
import java.util.List;

/** Builds the decoder of signed passes: RS256 under a key from the configured key address (first fetched when a pass arrives), the configured issuer, one of the configured audiences, a required expiry and subject, and no key-bound pass. */
@UtilityClass
class PassDecoderFactory {

    private static final String KEY_SET_PATH = "/oauth2/jwks";
    private static final String CONFIRMATION_CLAIM = "cnf";
    private static final Duration KEY_FETCH_TIMEOUT = Duration.ofSeconds(2);

    JwtDecoder create(@NonNull RestApiAuthProperties properties) {
        String keySetUri = UriComponentsBuilder.fromUriString(properties.internalBaseUrl()).path(KEY_SET_PATH).toUriString();
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(keySetUri)
                .jwsAlgorithm(SignatureAlgorithm.RS256)
                .restOperations(boundedClient())
                .build();
        JwtTimestampValidator timestamps = new JwtTimestampValidator();
        timestamps.setAllowEmptyExpiryClaim(false);
        OAuth2TokenValidator<Jwt> audience = new JwtClaimValidator<Collection<String>>(JwtClaimNames.AUD,
                values -> values.stream().anyMatch(properties.audiences()::contains));
        OAuth2TokenValidator<Jwt> subject = new JwtClaimValidator<String>(JwtClaimNames.SUB, StringUtils::hasText);
        List<OAuth2TokenValidator<Jwt>> validators = List.of(
                timestamps, new JwtIssuerValidator(properties.issuer()), audience, subject, PassDecoderFactory::refuseKeyBound);
        decoder.setJwtValidator(JwtValidators.createDefaultWithValidators(validators));
        return decoder;
    }

    // A hanging key address must not hold request threads for the library's long default.
    private RestTemplate boundedClient() {
        SimpleClientHttpRequestFactory requests = new SimpleClientHttpRequestFactory();
        requests.setConnectTimeout(KEY_FETCH_TIMEOUT);
        requests.setReadTimeout(KEY_FETCH_TIMEOUT);
        return new RestTemplate(requests);
    }

    // A key-bound pass is only good together with a proof of the key, which a plain bearer request does not carry.
    private OAuth2TokenValidatorResult refuseKeyBound(Jwt jwt) {
        return jwt.hasClaim(CONFIRMATION_CLAIM)
                ? OAuth2TokenValidatorResult.failure(new OAuth2Error(OAuth2ErrorCodes.INVALID_TOKEN, "Key-bound passes are not accepted", null))
                : OAuth2TokenValidatorResult.success();
    }
}
