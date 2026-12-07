package org.ost.integrationtests.support;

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
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/** A pass issuer for tests: signs passes with its own key and publishes that key at a stub address on loopback. */
public final class PassIssuerStub {

    public static final String ISSUER = "https://passes.example.test";
    public static final String API_AUDIENCE = ISSUER + "/api";
    public static final String MCP_AUDIENCE = ISSUER + "/mcp";
    public static final String OWN_SCOPE = "marketplace.own";

    private final RSAKey signingKey = newKey("test-key");
    private final AtomicInteger keyRequests = new AtomicInteger();
    private final AtomicBoolean keyAddressDown = new AtomicBoolean();
    private final HttpServer keyServer = startKeyServer();

    public void registerSettings(DynamicPropertyRegistry registry) {
        registry.add("marketplace.auth.issuer", () -> ISSUER);
        registry.add("marketplace.auth.internal-base-url", () -> "http://localhost:" + keyServer.getAddress().getPort());
    }

    public void stop() {
        keyServer.stop(0);
    }

    public RSAKey signingKey() {
        return signingKey;
    }

    public int keyRequests() {
        return keyRequests.get();
    }

    public void keyAddressDown(boolean down) {
        keyAddressDown.set(down);
    }

    /** The claims of a valid pass with the own-content scope for the given subject. */
    public JWTClaimsSet.Builder claims(String subject) {
        Instant now = Instant.now();
        return new JWTClaimsSet.Builder()
                .issuer(ISSUER)
                .subject(subject)
                .audience(API_AUDIENCE)
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plus(5, ChronoUnit.MINUTES)))
                .claim("scope", OWN_SCOPE);
    }

    public String sign(JWTClaimsSet claims) throws JOSEException {
        return signed(signingKey, JWSAlgorithm.RS256, claims);
    }

    public static String signed(RSAKey key, JWSAlgorithm algorithm, JWTClaimsSet claims) throws JOSEException {
        SignedJWT pass = new SignedJWT(new JWSHeader.Builder(algorithm).keyID(key.getKeyID()).build(), claims);
        pass.sign(new RSASSASigner(key));
        return pass.serialize();
    }

    public static RSAKey newKey(String keyId) {
        try {
            return new RSAKeyGenerator(2048).keyID(keyId).generate();
        } catch (JOSEException e) {
            throw new IllegalStateException("No test key", e);
        }
    }

    private HttpServer startKeyServer() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            byte[] keys = new JWKSet(signingKey.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
            server.createContext("/oauth2/jwks", exchange -> {
                keyRequests.incrementAndGet();
                if (keyAddressDown.get()) {
                    exchange.sendResponseHeaders(503, -1);
                } else {
                    exchange.getResponseHeaders().add(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE);
                    exchange.sendResponseHeaders(200, keys.length);
                    exchange.getResponseBody().write(keys);
                }
                exchange.close();
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException("No stub key address", e);
        }
    }
}
