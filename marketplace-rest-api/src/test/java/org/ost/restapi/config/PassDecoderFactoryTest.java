package org.ost.restapi.config;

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
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

/** {@link PassDecoderFactory}'s decoder calls the key address only for a pass and at a limited rate, picks up a new key, and does not report an unreachable address as a bad pass. */
class PassDecoderFactoryTest {

    private static final String ISSUER = "https://issuer.example.test";

    @Test
    void buildingTheDecoder_doesNotCallTheKeyAddress() throws IOException, JOSEException {
        try (KeyAddress address = new KeyAddress(newKey("k"))) {
            PassDecoderFactory.create(properties(address.port()));

            assertThat(address.calls).hasValue(0);
        }
    }

    @Test
    void manyUnknownKeyIds_areBadPasses_andDoNotEachFetchTheKeys() throws IOException, JOSEException {
        RSAKey published = newKey("k");
        try (KeyAddress address = new KeyAddress(published)) {
            JwtDecoder decoder = PassDecoderFactory.create(properties(address.port()));
            assertThat(decoder.decode(signedPass(published)).getSubject()).isEqualTo("s");
            RSAKey unpublished = newKey("unpublished");

            for (int attempt = 0; attempt < 20; attempt++) {
                String pass = signedPass(new RSAKey.Builder(unpublished).keyID("unknown-" + attempt).build());
                assertThatThrownBy(() -> decoder.decode(pass)).isInstanceOf(BadJwtException.class);
            }

            assertThat(address.calls).hasValue(2);
            assertThat(decoder.decode(signedPass(published)).getSubject()).isEqualTo("s");
        }
    }

    @Test
    void rotatedKey_isPickedUpOnceTheFetchIntervalHasPassed() throws IOException, JOSEException {
        RSAKey old = newKey("old");
        RSAKey rotated = newKey("rotated");
        try (KeyAddress address = new KeyAddress(old)) {
            JwtDecoder decoder = PassDecoderFactory.create(properties(address.port()), Duration.ofSeconds(2));
            String pass = signedPass(rotated);
            decoder.decode(signedPass(old));
            // This unknown key id uses up the second fetch of the interval.
            assertThatThrownBy(() -> decoder.decode(pass)).isInstanceOf(BadJwtException.class);
            address.publish(rotated);
            assertThatThrownBy(() -> decoder.decode(pass)).isInstanceOf(BadJwtException.class);

            await().atMost(Duration.ofSeconds(10))
                    .ignoreExceptionsInstanceOf(BadJwtException.class)
                    .untilAsserted(() -> assertThat(decoder.decode(pass).getSubject()).isEqualTo("s"));
            assertThat(address.calls).hasValue(3);
        }
    }

    @Test
    void keyAddressGoingDown_leavesAnUnknownKeyIdUnchecked_evenOverTheRateLimit() throws IOException, JOSEException {
        RSAKey published = newKey("k");
        try (KeyAddress address = new KeyAddress(published)) {
            JwtDecoder decoder = PassDecoderFactory.create(properties(address.port()));
            decoder.decode(signedPass(published));
            address.down.set(true);
            String unknown = signedPass(newKey("unknown"));

            for (int attempt = 0; attempt < 3; attempt++) {
                assertCannotBeChecked(decoder, unknown);
            }
            assertThat(address.calls).hasValue(2);
            assertThat(decoder.decode(signedPass(published)).getSubject()).isEqualTo("s");
        }
    }

    @Test
    void unreachableKeyAddress_isAFailureToCheck_notABadPass() throws IOException, JOSEException {
        HttpServer closed = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        int port = closed.getAddress().getPort();
        closed.stop(0);
        JwtDecoder decoder = PassDecoderFactory.create(properties(port));
        String pass = signedPass(newKey("k"));

        // The third attempt is over the rate limit and must read the same.
        for (int attempt = 0; attempt < 3; attempt++) {
            assertCannotBeChecked(decoder, pass);
        }
    }

    @Test
    void hangingKeyAddress_isGivenUpWithinTheTimeout() throws IOException, JOSEException {
        // The socket accepts the connection and never answers.
        try (ServerSocket silent = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            JwtDecoder decoder = PassDecoderFactory.create(properties(silent.getLocalPort()));
            String pass = signedPass(newKey("k"));

            assertTimeoutPreemptively(Duration.ofSeconds(10), () -> assertCannotBeChecked(decoder, pass));
        }
    }

    @Test
    void passWithoutAudience_isABadPass_notAnError() throws IOException, JOSEException {
        RSAKey key = newKey("k");
        try (KeyAddress address = new KeyAddress(key)) {
            JwtDecoder decoder = PassDecoderFactory.create(properties(address.port()));
            SignedJWT pass = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.getKeyID()).build(),
                    new JWTClaimsSet.Builder().issuer(ISSUER).subject("s")
                            .expirationTime(Date.from(Instant.now().plusSeconds(300))).build());
            pass.sign(new RSASSASigner(key));

            assertThatThrownBy(() -> decoder.decode(pass.serialize())).isInstanceOf(BadJwtException.class);
        }
    }

    private static void assertCannotBeChecked(JwtDecoder decoder, String pass) {
        assertThatThrownBy(() -> decoder.decode(pass))
                .isInstanceOf(JwtException.class)
                .isNotInstanceOf(BadJwtException.class);
    }

    private static RestApiAuthProperties properties(int port) {
        return new RestApiAuthProperties(ISSUER, "http://localhost:" + port, null, null);
    }

    private static RSAKey newKey(String keyId) throws JOSEException {
        return new RSAKeyGenerator(2048).keyID(keyId).generate();
    }

    private static String signedPass(RSAKey key) throws JOSEException {
        SignedJWT pass = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.getKeyID()).build(),
                new JWTClaimsSet.Builder().issuer(ISSUER).subject("s").audience(ISSUER + "/api")
                        .expirationTime(Date.from(Instant.now().plusSeconds(300))).build());
        pass.sign(new RSASSASigner(key));
        return pass.serialize();
    }

    /** A stub key address on loopback that counts its calls, publishes one key and can be switched off. */
    private static final class KeyAddress implements AutoCloseable {

        private final AtomicInteger calls = new AtomicInteger();
        private final AtomicBoolean down = new AtomicBoolean();
        private final AtomicReference<byte[]> keys = new AtomicReference<>();
        private final HttpServer server;

        private KeyAddress(RSAKey key) throws IOException {
            publish(key);
            server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            server.createContext("/oauth2/jwks", exchange -> {
                calls.incrementAndGet();
                if (down.get()) {
                    exchange.sendResponseHeaders(503, -1);
                } else {
                    byte[] body = keys.get();
                    exchange.sendResponseHeaders(200, body.length);
                    exchange.getResponseBody().write(body);
                }
                exchange.close();
            });
            server.start();
        }

        private void publish(RSAKey key) {
            keys.set(new JWKSet(key.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8));
        }

        private int port() {
            return server.getAddress().getPort();
        }

        @Override
        public void close() {
            server.stop(0);
        }
    }
}
