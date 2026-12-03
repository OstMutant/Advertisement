package org.ost.restapi.config;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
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
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

/** {@link PassDecoderFactory}'s decoder calls the key address only for a pass, and an unreachable one is not reported as a bad pass. */
class PassDecoderFactoryTest {

    private static final String ISSUER = "https://issuer.example.test";

    @Test
    void buildingTheDecoder_doesNotCallTheKeyAddress() throws IOException {
        AtomicInteger calls = new AtomicInteger();
        HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            calls.incrementAndGet();
            exchange.sendResponseHeaders(500, -1);
            exchange.close();
        });
        server.start();
        try {
            PassDecoderFactory.create(new RestApiAuthProperties(ISSUER, "http://localhost:" + server.getAddress().getPort(), null));

            assertThat(calls).hasValue(0);
        } finally {
            server.stop(0);
        }
    }

    @Test
    void unreachableKeyAddress_isAFailureToCheck_notABadPass() throws IOException, JOSEException {
        HttpServer closed = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        int port = closed.getAddress().getPort();
        closed.stop(0);
        JwtDecoder decoder = PassDecoderFactory.create(new RestApiAuthProperties(ISSUER, "http://localhost:" + port, null));
        String pass = signedPass();

        assertThatThrownBy(() -> decoder.decode(pass))
                .isInstanceOf(JwtException.class)
                .isNotInstanceOf(BadJwtException.class);
    }

    @Test
    void hangingKeyAddress_isGivenUpWithinTheTimeout() throws IOException, JOSEException {
        // The socket accepts the connection and never answers.
        try (ServerSocket silent = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            JwtDecoder decoder = PassDecoderFactory.create(new RestApiAuthProperties(ISSUER, "http://localhost:" + silent.getLocalPort(), null));
            String pass = signedPass();

            assertTimeoutPreemptively(Duration.ofSeconds(10), () -> assertThatThrownBy(() -> decoder.decode(pass))
                    .isInstanceOf(JwtException.class)
                    .isNotInstanceOf(BadJwtException.class));
        }
    }

    private static String signedPass() throws JOSEException {
        SignedJWT pass = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID("k").build(),
                new JWTClaimsSet.Builder().issuer(ISSUER).subject("s").build());
        pass.sign(new RSASSASigner(new RSAKeyGenerator(2048).keyID("k").generate()));
        return pass.serialize();
    }
}
