package org.ost.mcptest;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import lombok.NonNull;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;

/** Signs passes with a locally generated RSA key and publishes the public key at {@code /oauth2/jwks} of a loopback server that lives as long as the test JVM. */
public final class TestPassIssuer {

    public static final String ISSUER = "https://passes.example.test";
    public static final String RESOURCE = ISSUER + "/mcp";

    private static final TestPassIssuer INSTANCE = new TestPassIssuer();

    private final RSAKey key = newKey();
    private final HttpServer server = startKeyServer(key);

    private TestPassIssuer() {
    }

    public static TestPassIssuer shared() {
        return INSTANCE;
    }

    public String internalBaseUrl() {
        return "http://localhost:" + server.getAddress().getPort();
    }

    public RSAKey key() {
        return key;
    }

    /** The claims of a valid pass for {@code /mcp}. */
    public JWTClaimsSet.Builder claims() {
        Instant now = Instant.now();
        return new JWTClaimsSet.Builder()
                .issuer(ISSUER)
                .subject("42")
                .audience(RESOURCE)
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plus(5, ChronoUnit.MINUTES)))
                .claim("scope", "marketplace.own");
    }

    public String sign(@NonNull JWTClaimsSet claims) throws JOSEException {
        return sign(key, claims);
    }

    public static String sign(@NonNull RSAKey signingKey, @NonNull JWTClaimsSet claims) throws JOSEException {
        SignedJWT pass = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(signingKey.getKeyID()).build(), claims);
        pass.sign(new RSASSASigner(signingKey));
        return pass.serialize();
    }

    public static RSAKey newKey() {
        try {
            return new RSAKeyGenerator(2048).keyID("test-key").generate();
        } catch (JOSEException e) {
            throw new IllegalStateException("No test key", e);
        }
    }

    private static HttpServer startKeyServer(RSAKey key) {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            byte[] keys = new JWKSet(key.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
            server.createContext("/oauth2/jwks", exchange -> {
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, keys.length);
                exchange.getResponseBody().write(keys);
                exchange.close();
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException("No stub key address", e);
        }
    }
}
