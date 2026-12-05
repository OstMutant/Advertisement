package org.ost.integrationtests.support;

import lombok.experimental.UtilityClass;
import org.ost.auth.server.config.AuthServerProperties;

import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.util.Base64;

/** Shared sign-in server settings and a freshly generated RSA signing key for unit tests. */
@UtilityClass
public class AuthServerTestFixtures {

    public static final String ISSUER = "https://id.example.com";

    public static String generateSigningKey() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            KeyPair pair = generator.generateKeyPair();
            return Base64.getEncoder().encodeToString(pair.getPrivate().getEncoded());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("RSA key generation failed", e);
        }
    }

    public static AuthServerProperties properties() {
        return new AuthServerProperties(ISSUER, null, generateSigningKey(), "kid-1", null, null, null);
    }
}
