package org.ost.auth.server.config;

import org.ost.platform.core.AuthServerAddresses;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;

import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.time.Duration;
import java.util.Base64;
import java.util.List;

/** Binds the marketplace.auth.* keys the sign-in server reads; signingKey is the Base64 of the PKCS#8 RSA private key. */
@ConfigurationProperties(prefix = "marketplace.auth")
public record AuthServerProperties(String issuer, String internalBaseUrl, String signingKey, String signingKeyId,
                                   Duration accessTokenTtl, Duration refreshTokenTtl, List<String> audiences) {

    public AuthServerProperties {
        Assert.hasText(issuer, "marketplace.auth.issuer must be set");
        Assert.hasText(signingKey, "marketplace.auth.signing-key must be set");
        Assert.hasText(signingKeyId, "marketplace.auth.signing-key-id must be set");
        issuer = StringUtils.trimTrailingCharacter(issuer, '/');
        if (!StringUtils.hasText(internalBaseUrl)) {
            internalBaseUrl = issuer;
        }
        if (accessTokenTtl == null) {
            accessTokenTtl = Duration.ofMinutes(15);
        }
        if (refreshTokenTtl == null) {
            refreshTokenTtl = Duration.ofDays(30);
        }
        if (audiences == null || audiences.isEmpty()) {
            audiences = List.of(issuer + "/api", issuer + AuthServerAddresses.MCP_RESOURCE);
        }
        Assert.isTrue(audiences.contains(issuer + AuthServerAddresses.MCP_RESOURCE), "marketplace.auth.audiences must contain the /mcp address, the audience of a pass without a resource");
    }

    public RSAPrivateCrtKey privateKey() {
        try {
            byte[] bytes = Base64.getDecoder().decode(signingKey);
            return (RSAPrivateCrtKey) KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(bytes));
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new IllegalStateException("marketplace.auth.signing-key is not a Base64 PKCS#8 RSA private key", e);
        }
    }

    public RSAPublicKey publicKey() {
        RSAPrivateCrtKey privateKey = privateKey();
        try {
            return (RSAPublicKey) KeyFactory.getInstance("RSA")
                    .generatePublic(new RSAPublicKeySpec(privateKey.getModulus(), privateKey.getPublicExponent()));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("The public key of marketplace.auth.signing-key cannot be derived", e);
        }
    }
}
